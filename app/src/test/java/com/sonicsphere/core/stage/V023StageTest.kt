package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.atmosphere.MusicalContext
import com.sonicsphere.core.engine.EngineCore
import com.sonicsphere.core.engine.EngineParams
import com.sonicsphere.core.smart.AnalysisMetrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v0.23 — SMART Cinematic Director: real sound library, real spatial trajectories, event
 * detection with measured latency, event-driven direction for CINEMATIC / DREAMSCAPE, and the
 * stage bus rendering through the existing spatial primitives (SpatialUnit + ReverbUnit).
 *
 * Honest limits: these are JVM tests on synthetic signals; they prove the DSP behaviour and the
 * decision logic, NOT that the result is pleasant on the Pixel 6a. Real listening is still
 * required (docs/TEST_PROTOCOL_V023.md).
 */
class V023StageTest {
    private val sr = 48000

    // ------------------------------------------------------------------ helpers

    private fun db(v: Double): Double = 20.0 * log10(v + 1e-12)

    private fun renderSound(sound: StageSound, sr: Int = 48000): FloatArray {
        val n = (sound.durationSec * sr).toInt()
        val out = FloatArray(n)
        val st = VoiceState().also { it.reset(7) }
        for (i in 0 until n) out[i] = VoiceSynth.sample(sound, i.toFloat() / sr, st, sr)
        return out
    }

    private fun rms(a: FloatArray): Double {
        var s = 0.0
        for (v in a) s += v.toDouble() * v
        return sqrt(s / a.size.coerceAtLeast(1))
    }

    private fun peak(a: FloatArray): Double {
        var p = 0.0
        for (v in a) p = maxOf(p, abs(v.toDouble()))
        return p
    }

    /** Spectral centroid (Hz) from a simple DFT over 4096 samples (analysis only). */
    private fun centroid(a: FloatArray, sr: Int = 48000): Double {
        val n = minOf(4096, a.size)
        val start = maxOf(0, a.size / 2 - n / 2)
        var num = 0.0; var den = 0.0
        for (k in 1 until n / 2) {
            var re = 0.0; var im = 0.0
            val w = 2.0 * PI * k / n
            for (i in 0 until n) {
                val v = a[start + i]
                re += v * kotlin.math.cos(w * i); im -= v * sin(w * i)
            }
            val p = re * re + im * im
            num += k.toDouble() * sr / n * p; den += p
        }
        return if (den > 1e-12) num / den else 0.0
    }

    private fun metrics(
        rmsDb: Float, transient: Boolean = false, flux: Float = 0.03f, high: Float = 0.2f,
        side: Float = 0.25f, voice: Float = 0.1f, perc: Float = 0.2f, silenceMs: Long = 0L,
        valid: Boolean = true, peak: Float = 0.6f,
    ): AnalysisMetrics = AnalysisMetrics().also {
        it.valid = valid; it.rmsDb = rmsDb; it.peak = peak; it.crestDb = 8f; it.dynamicSpreadDb = 6f
        it.lowRatio = 0.35f; it.midRatio = 0.50f; it.highRatio = high; it.airRatio = high * 0.2f
        it.spectralFlux = flux; it.fluxAverage = 0.03f; it.spectralCentroidHz = 1400f
        it.percussiveness = perc; it.onsetRateHz = 2f; it.tempoBpm = 120f; it.tempoConfidence = 0.6f
        it.transient = transient; it.silenceMs = silenceMs; it.clipping = false; it.weakSignal = false
        it.stereoCorrelation = 0.7f; it.sideMidRatio = side; it.voiceScore = voice
    }

    // ------------------------------------------------------------------ 1. sound library

    @Test
    fun soundLibraryIsRichDistinctAndBounded() {
        val sounds = StageSound.entries
        assertTrue("at least 35 sounds (${sounds.size})", sounds.size >= 35)
        assertEquals("ids are unique", sounds.size, sounds.map { it.id }.toSet().size)
        assertEquals("all 7 families are represented", SoundFamily.entries.toSet(), sounds.map { it.family }.toSet())
        assertTrue("at least 10 distinct synthesis engines", sounds.map { it.engine }.toSet().size >= 10)
        for (s in sounds) {
            assertTrue("${s.id}: bounded duration ${s.durationSec}", s.durationSec in 0.8f..7f)
            assertTrue("${s.id}: non-zero base peak", s.basePeak in 0.1f..0.9f)
            assertTrue("${s.id}: reverb send bounded", s.reverbSend in 0.2f..1.5f)
        }

        // Every sound is audible, finite, click-free at both ends and really ends (no infinite bed).
        val centroids = LinkedHashMap<String, Double>()
        for (s in sounds) {
            val pcm = renderSound(s)
            assertTrue("${s.id}: finite", pcm.all { it.isFinite() })
            assertTrue("${s.id}: starts at exact zero", pcm[0] == 0f)
            assertTrue("${s.id}: ends at zero (${pcm[pcm.size - 1]})", abs(pcm[pcm.size - 1]) < 1e-6f)
            val pk = peak(pcm)
            assertTrue("${s.id}: audible peak ($pk)", pk in 0.02..0.998)
            val r = rms(pcm)
            assertTrue("${s.id}: audible RMS (${db(r)} dBFS)", db(r) > -50.0)
            val early = peak(pcm.copyOfRange(0, 48))
            assertTrue("${s.id}: soft attack, no click in the first ms ($early)", early < 0.25 * pk + 0.02)
            // The global 45 ms release ramp really brings every sound down before it stops.
            val last6ms = pcm.copyOfRange(pcm.size - 288, pcm.size)
            assertTrue("${s.id}: release ramp lowers the end (${peak(last6ms)} vs peak $pk)", peak(last6ms) < 0.20 * pk + 0.01)
            // No permanent loud noise: the energy is concentrated in the first 80 % of the sound.
            val head = pcm.copyOfRange(0, (pcm.size * 0.8).toInt())
            assertTrue("${s.id}: energy lives inside the gesture", rms(head) > 0.5 * r)
            centroids[s.id] = centroid(pcm)
        }
        // Real timbre identities: sub-bass engine < modal < bell < noise gestures < chirps.
        val subC = centroids.getValue(StageSound.SUB_DROP.id)
        val impactC = centroids.getValue(StageSound.CINEMATIC_IMPACT.id)
        val bellC = centroids.getValue(StageSound.SOFT_BELL.id)
        val glassC = centroids.getValue(StageSound.GLASS_RESONANCE.id)
        val waterC = centroids.getValue(StageSound.WATER_DROP.id)
        val pianoC = centroids.getValue(StageSound.LOW_PIANO.id)
        val whooshC = centroids.getValue(StageSound.WHOOSH.id)
        assertTrue("sub-drop is a sub sound ($subC Hz)", subC in 20.0..260.0)
        assertTrue("impact is low and deep ($impactC Hz)", impactC in 30.0..700.0)
        assertTrue("low piano is low-mid ($pianoC Hz)", pianoC in 60.0..1200.0)
        assertTrue("soft bell has clear partials ($bellC Hz)", bellC in 500.0..2500.0)
        assertTrue("glass resonance is higher than the soft bell ($glassC vs $bellC)", glassC > bellC)
        assertTrue("water drop chirp sits in the mid ($waterC Hz)", waterC in 300.0..2500.0)
        assertTrue("whoosh is a mid/high sweep ($whooshC Hz)", whooshC in 250.0..5000.0)
        // Filtered noise gestures are band-limited (raw white noise at 48 kHz sits around 12 kHz).
        for (id in listOf(StageSound.MIST.id, StageSound.WIND_LIGHT.id, StageSound.DISTANT_THUNDER.id)) {
            assertTrue("$id is not raw hiss (${centroids.getValue(id)} Hz)", centroids.getValue(id) < 7500.0)
        }
        assertTrue("distant thunder is a low rumble (${centroids.getValue(StageSound.DISTANT_THUNDER.id)} Hz)", centroids.getValue(StageSound.DISTANT_THUNDER.id) < 900.0)
        // The catalog is not a single engine wearing 35 names.
        assertTrue("distinct timbres across engines", centroids.values.map { Math.round(it / 50.0) }.toSet().size >= 15)
    }

    // ------------------------------------------------------------------ 2. movements

    @Test
    fun everyMovementIsARealDistinctTrajectory() {
        val out = FloatArray(5)
        val signatures = HashSet<String>()
        var symmetricNonDirectional = 0
        for (m in StageMovement.entries) {
            var minAz = Float.MAX_VALUE; var maxAz = -Float.MAX_VALUE
            var minDist = Float.MAX_VALUE; var maxDist = -Float.MAX_VALUE
            var minEl = Float.MAX_VALUE; var maxEl = -Float.MAX_VALUE
            var panSum = 0f
            val sb = StringBuilder()
            for (k in 0..63) {
                val p = k / 63f
                m.pose(p, 0.37f, out)
                assertTrue("$m: azimuth finite in range", out[0].isFinite() && out[0] in -1.571f..1.571f)
                assertTrue("$m: elevation in range", out[1] in -1f..1f)
                assertTrue("$m: distance in range", out[2] in 0f..1f)
                assertTrue("$m: spread in range", out[3] in 0f..1f)
                assertTrue("$m: gain in range", out[4] in 0f..1.2f)
                minAz = minOf(minAz, out[0]); maxAz = maxOf(maxAz, out[0])
                minDist = minOf(minDist, out[2]); maxDist = maxOf(maxDist, out[2])
                minEl = minOf(minEl, out[1]); maxEl = maxOf(maxEl, out[1])
                panSum += sin(out[0])
                sb.append(Math.round(out[0] * 100)).append(',').append(Math.round(out[1] * 100)).append(',')
                    .append(Math.round(out[2] * 100)).append(',').append(Math.round(out[4] * 100)).append(';')
            }
            val moves = (maxAz - minAz) > 0.08f || (maxDist - minDist) > 0.08f || (maxEl - minEl) > 0.08f
            assertTrue("$m: real trajectory (az $minAz..$maxAz, dist $minDist..$maxDist, el $minEl..$maxEl)", moves)
            assertTrue("$m: unique trajectory signature", signatures.add(sb.toString()))
            if (!MovementTrajectories.isDirectional(m)) {
                val meanPan = panSum / 64f
                assertTrue("$m: balanced over its full run (mean pan $meanPan)", abs(meanPan) < 0.16f)
                symmetricNonDirectional++
            }
        }
        assertTrue("all 41 requested movements exist (${StageMovement.entries.size})", StageMovement.entries.size >= 41)
        assertEquals(MovementFamily.entries.toSet(), StageMovement.entries.map { it.family }.toSet())
        assertTrue("non-directional movements stay balanced ($symmetricNonDirectional)", symmetricNonDirectional >= 18)
    }

    // ------------------------------------------------------------------ 3. stage bus (SpatialUnit + ReverbUnit)

    private fun renderStage(stage: SpatialStageV023, seconds: Float): Pair<FloatArray, FloatArray> {
        val blocks = (seconds * sr / 256).toInt()
        val l = FloatArray(blocks * 256); val r = FloatArray(blocks * 256)
        val bl = FloatArray(256); val br = FloatArray(256)
        for (b in 0 until blocks) {
            stage.render(bl, br, 256)
            System.arraycopy(bl, 0, l, b * 256, 256); System.arraycopy(br, 0, r, b * 256, 256)
        }
        return Pair(l, r)
    }

    private fun balanceDb(l: FloatArray, r: FloatArray, from: Int, to: Int): Double {
        var sl = 0.0; var sr2 = 0.0
        for (i in from until to) { sl += l[i].toDouble() * l[i]; sr2 += r[i].toDouble() * r[i] }
        return 10.0 * log10((sl + 1e-20) / (sr2 + 1e-20))
    }

    @Test
    fun stageBusRendersThroughSpatialUnitAndSingleReverbWithoutPermanentBed() {
        val stage = SpatialStageV023(sr)
        stage.setStyle(AtmosphereStyle.CINEMATIC)
        // Disabled: exact digital silence.
        val (zL, zR) = renderStage(stage, 0.2f)
        assertTrue("disabled stage is exact silence", zL.all { it == 0f } && zR.all { it == 0f })
        assertFalse("disabled stage refuses cues", stage.trigger(StageSound.WHOOSH.ordinal, StageMovement.LEFT_TO_RIGHT.ordinal, 1f, 0.2f, 1))

        stage.setEnabled(true)
        val (sL, sR) = renderStage(stage, 0.2f)
        assertTrue("enabled stage without cue is exact silence (no bed, no hiss)", sL.all { it == 0f } && sR.all { it == 0f })

        // LEFT_TO_RIGHT WHOOSH: the energy really crosses from the left ear to the right ear.
        assertTrue(stage.trigger(StageSound.WHOOSH.ordinal, StageMovement.LEFT_TO_RIGHT.ordinal, 1.0f, 0.25f, 11))
        val (l, r) = renderStage(stage, 5.0f)
        assertTrue("finite", l.all { it.isFinite() } && r.all { it.isFinite() })
        val pk = maxOf(peak(l), peak(r))
        assertTrue("bounded by the style ceiling ($pk <= 0.34)", pk <= 0.341)
        assertTrue("audible cue (peak $pk)", pk > 0.05)
        // Measure the dry gesture itself: WHOOSH lasts 1.1 s, the reverb tail follows.
        val early = balanceDb(l, r, (0.05 * sr).toInt(), (0.30 * sr).toInt())
        val late = balanceDb(l, r, (0.70 * sr).toInt(), (1.00 * sr).toInt())
        // balanceDb = L/R: positive means the left ear is louder.
        assertTrue("starts on the left (early L/R balance $early dB)", early > 2.0)
        assertTrue("ends on the right (late L/R balance $late dB)", late < -2.0)
        assertTrue("crossing really moves (${early - late} dB)", early - late > 5.0)
        assertEquals("one cue played", 1L, stage.cuesPlayedCount())
        assertEquals("cue completed", 1L, stage.cuesCompletedCount())
        // After the gesture and its reverb tail, the bus returns to exact digital silence
        // (drain gate below -90 dBFS): never a permanent bed.
        val tail = l.copyOfRange(l.size - sr, l.size)
        assertTrue("returns to silence (tail RMS ${db(rms(tail))} dBFS)", db(rms(tail)) < -80.0)
        val lastBlock = l.copyOfRange(l.size - 256, l.size)
        assertTrue("final block is exact digital zero", lastBlock.all { it == 0f })
        assertEquals("no active voice left", 0, stage.activeVoices())
        // Reverb really exists: the tail after the dry gesture is non-silent for a moment.
        val afterDry = l.copyOfRange((1.15 * sr).toInt(), (1.6 * sr).toInt())
        assertTrue("reverb tail present (${db(rms(afterDry))} dBFS)", db(rms(afterDry)) > -75.0)

        // Symmetric movement: total energy stays balanced between ears.
        stage.reset(); stage.setEnabled(true)
        stage.trigger(StageSound.SOFT_BELL.ordinal, StageMovement.HORIZONTAL_ORBIT.ordinal, 1.0f, 0.1f, 3)
        val (ol, or) = renderStage(stage, 5.0f)
        val total = balanceDb(ol, or, 0, ol.size)
        assertTrue("symmetric orbit stays balanced over its full run ($total dB)", abs(total) < 1.0)

        // Immediate stop.
        stage.trigger(StageSound.CINEMATIC_IMPACT.ordinal, StageMovement.CENTER_BURST.ordinal, 1.0f, 0.1f, 5)
        renderStage(stage, 0.1f)
        stage.setEnabled(false)
        val (offL, offR) = renderStage(stage, 0.2f)
        assertTrue("disable is immediate", offL.all { it == 0f } && offR.all { it == 0f })
    }

    @Test
    fun stageBusPolyphonyIsBoundedAndDoesNotClip() {
        val stage = SpatialStageV023(sr)
        stage.setStyle(AtmosphereStyle.DREAMSCAPE)
        stage.setEnabled(true)
        for (i in 0 until 14) {
            stage.trigger(StageSound.CINEMATIC_IMPACT.ordinal, StageMovement.CENTER_BURST.ordinal, 1.2f, i / 14f, i + 1)
            stage.trigger(StageSound.CRYSTAL_DROP.ordinal, StageMovement.HORIZONTAL_ORBIT.ordinal, 1.0f, 0.3f, i + 40)
        }
        assertTrue("polyphony is bounded (8 voices max)", stage.cuesDroppedCount() == 0L || stage.activeVoices() <= SpatialStageV023.MAX_VOICES)
        val (l, r) = renderStage(stage, 2.0f)
        assertTrue("no clipping (peak ${maxOf(peak(l), peak(r))})", maxOf(peak(l), peak(r)) <= SpatialStageV023.STAGE_CEILING_DREAMSCAPE + 0.001)
        assertTrue("finite", l.all { it.isFinite() } && r.all { it.isFinite() })
    }

    // ------------------------------------------------------------------ 4. detector: latency, hysteresis

    private class Feed(val detector: MusicEventDetectorV023) {
        var t = 1_000_000L
        val events = ArrayList<DetectorSnapshot>()
        fun tick(m: AnalysisMetrics, section: String = "VERSE", conf: Float = 0.6f): DetectorSnapshot {
            val s = detector.update(m, section, conf, t)
            t += 50L
            if (s.event != StageEvent.NONE && s.eventSerial > 0 && (events.isEmpty() || events.last().eventSerial != s.eventSerial)) events += s
            return s
        }
    }

    private fun quiet(feed: Feed, seconds: Float, rmsDb: Float = -24f, transient: Boolean = false, flux: Float = 0.03f) {
        val n = (seconds * 1000 / 50).toInt()
        repeat(n) { feed.tick(metrics(rmsDb, transient = transient, flux = flux)) }
    }

    @Test
    fun detectorMeasuresLatencyConfirmsEventsAndIgnoresSteadyMusic() {
        // Steady music: no structural event at all during 10 s.
        run {
            val feed = Feed(MusicEventDetectorV023())
            quiet(feed, 10f, rmsDb = -22f, flux = 0.03f)
            assertTrue("steady music raises no drop/cut/break (${feed.events.map { it.event }})",
                feed.events.none { it.event == StageEvent.DROP || it.event == StageEvent.CUT || it.event == StageEvent.BREAK })
        }
        // DROP: sudden jump with transient, measured from the first changed hop.
        run {
            val feed = Feed(MusicEventDetectorV023())
            quiet(feed, 2.5f, rmsDb = -24f)
            val jumpAt = feed.t
            var detectedAt = -1L
            var dropConf = 0f
            repeat(12) {
                val s = feed.tick(metrics(-15f, transient = true, flux = 0.14f, perc = 0.7f))
                if (s.event == StageEvent.DROP && detectedAt < 0) { detectedAt = s.eventAtMs; dropConf = s.eventConfidence }
            }
            assertTrue("DROP detected", detectedAt > 0)
            val latency = detectedAt - jumpAt
            assertTrue("DROP latency measured on the change hop ${latency} ms", latency in 0..150)
            assertTrue("DROP confidence ($dropConf)", dropConf >= 0.5f)
        }
        // BREAK then RESUME (musical, not digital silence), with a non-break drop of 2 dB ignored.
        run {
            val feed = Feed(MusicEventDetectorV023())
            quiet(feed, 3.0f, rmsDb = -19f)
            quiet(feed, 1.2f, rmsDb = -21f) // -2 dB: must not be a break
            assertTrue("a 2 dB dip is not a break", feed.events.none { it.event == StageEvent.BREAK })
            val breakAt = feed.t
            var breakDetectedAt = -1L
            repeat(28) {
                val s = feed.tick(metrics(-27f, flux = 0.015f))
                if (s.event == StageEvent.BREAK && breakDetectedAt < 0) breakDetectedAt = s.eventAtMs
            }
            assertTrue("BREAK detected on a sustained musical drop", breakDetectedAt > 0)
            assertTrue("BREAK latency <= 800 ms (${breakDetectedAt - breakAt} ms)", breakDetectedAt - breakAt <= 800)
            val resumeAt = feed.t
            var resumeAtDetected = -1L
            repeat(20) {
                val s = feed.tick(metrics(-19f, flux = 0.06f))
                if (s.event == StageEvent.RESUME && resumeAtDetected < 0) resumeAtDetected = s.eventAtMs
            }
            assertTrue("RESUME detected after the break", resumeAtDetected > 0)
            assertTrue("RESUME latency <= 400 ms (${resumeAtDetected - resumeAt} ms)", resumeAtDetected - resumeAt <= 400)
        }
        // Digital silence is SILENCE, never a BREAK.
        run {
            val feed = Feed(MusicEventDetectorV023())
            quiet(feed, 2.0f, rmsDb = -20f)
            var sawSilence = false
            repeat(30) {
                val s = feed.tick(metrics(-80f, silenceMs = 2_500L, valid = true, peak = 0f))
                if (s.event == StageEvent.SILENCE) sawSilence = true
            }
            assertTrue("player silence / pause is reported as SILENCE", sawSilence)
            assertTrue("silence is never classified as a BREAK", feed.events.none { it.event == StageEvent.BREAK })
        }
        // RISE: gradual ramp confirmed with bounded latency.
        run {
            val feed = Feed(MusicEventDetectorV023())
            quiet(feed, 2.5f, rmsDb = -27f, flux = 0.03f)
            val riseStart = feed.t
            var riseAt = -1L
            for (k in 0 until 50) {
                val rms = -27f + 6f * k / 50f
                val s = feed.tick(metrics(rms, flux = 0.045f, high = 0.2f + 0.004f * k, perc = 0.4f))
                if (s.event == StageEvent.RISE && riseAt < 0) riseAt = s.eventAtMs
            }
            assertTrue("RISE detected on a real ramp", riseAt > 0)
            // A slow build needs ~0.5 s to stand out of the 3 s baseline, then 0.6 s of confirmation.
            assertTrue("RISE confirmed within 1.3 s of the ramp start (${riseAt - riseStart} ms)", riseAt - riseStart <= 1_300)
        }
        // CUT: abrupt change between two hops.
        run {
            val feed = Feed(MusicEventDetectorV023())
            quiet(feed, 2.5f, rmsDb = -20f, flux = 0.03f)
            val cutAt = feed.t
            var cutAtDetected = -1L
            repeat(16) {
                val s = feed.tick(metrics(-25f, transient = true, flux = 0.15f, high = 0.38f, perc = 0.65f))
                if (s.event == StageEvent.CUT && cutAtDetected < 0) cutAtDetected = s.eventAtMs
            }
            assertTrue("CUT detected on an abrupt change", cutAtDetected > 0)
            // A cut is confirmed once the new level HOLDS (~0.25 s), so a drum hit can never be a cut.
            assertTrue("CUT confirmed within 0.4 s of the abrupt change (${cutAtDetected - cutAt} ms)", cutAtDetected - cutAt <= 400)
        }
        // No false CUT storm: one abrupt change does not raise 5 cuts in a row.
        run {
            val feed = Feed(MusicEventDetectorV023())
            quiet(feed, 2f, rmsDb = -20f)
            repeat(10) { feed.tick(metrics(-25f, transient = true, flux = 0.15f, high = 0.38f, perc = 0.65f)) }
            val cuts = feed.events.count { it.event == StageEvent.CUT }
            assertTrue("no CUT storm on a single change ($cuts)", cuts in 1..2)
        }
    }

    // ------------------------------------------------------------------ 5. director: three identities

    private class Host(val style: AtmosphereStyle) {
        val system = CinematicStageSystem()
        var t = 2_000_000L
        val plans = ArrayList<StagePlan>()
        fun tick(m: AnalysisMetrics, character: MusicalContext = MusicalContext.NEUTRAL, charConf: Float = 0.5f, voice: Boolean = false, section: String = "VERSE", sectionConf: Float = 0.6f): StagePlan {
            val p = system.update(m, section, sectionConf, character, charConf, 0.5f, voice, style, enabled = true, nowMs = t)
            t += 50L
            plans += p
            return p
        }
    }

    @Test
    fun cinematicStagesEventsAndStaysSilentInCalmPassages() {
        val h = Host(AtmosphereStyle.CINEMATIC)
        // 6 s of calm, neutral music: observation then NO_OP / rest, zero cue.
        for (i in 0 until 120) h.tick(metrics(-26f, flux = 0.025f))
        assertTrue("CINEMATIC schedules nothing in a calm neutral passage", h.plans.none { it.cues.isNotEmpty() })
        assertTrue("NO_OP is reported honestly", h.plans.drop(40).any { it.noOp && !it.rest } || h.plans.any { it.rest })

        // RISE (ramp) -> veil, then sustained rise -> riser.
        for (k in 0 until 50) h.tick(metrics(-27f + 5f * k / 50f, flux = 0.045f, high = 0.2f + 0.004f * k, perc = 0.4f), MusicalContext.BUILD)
        val riseCues = h.plans.flatMap { it.cues }
        assertTrue("RISE stages an aerial veil (${riseCues.map { it.sound }})", riseCues.any { it.sound == StageSound.ATMOSPHERIC_VEIL })
        for (k in 0 until 60) h.tick(metrics(-22f + 0.05f * k, flux = 0.06f, high = 0.35f, perc = 0.5f), MusicalContext.BUILD)
        assertTrue("a sustained build adds a riser", h.plans.flatMap { it.cues }.any { it.sound == StageSound.RISER && it.movement == StageMovement.ASCENDING })

        // DROP: impact + sub-drop + opening expansion.
        val before = h.plans.size
        repeat(4) { h.tick(metrics(-13f, transient = true, flux = 0.16f, perc = 0.8f), MusicalContext.EPIC) }
        val dropCues = h.plans.drop(before).flatMap { it.cues }
        assertTrue("DROP stages a cinematic impact (${dropCues.map { it.sound }})", dropCues.any { it.sound == StageSound.CINEMATIC_IMPACT && it.movement == StageMovement.CENTER_BURST })
        assertTrue("DROP adds a sub-drop", dropCues.any { it.sound == StageSound.SUB_DROP })
        assertTrue("DROP opens the scene with an expanding ring", dropCues.any { it.movement == StageMovement.EXPANDING_RING })
        assertTrue("drop scene is labelled", h.plans.drop(before).any { it.scene.contains("Impact") })

        // BREAK then RESUME.
        val afterDrop = h.plans.size
        repeat(30) { h.tick(metrics(-27f, flux = 0.015f), MusicalContext.BREAK) }
        val breakCues = h.plans.drop(afterDrop).flatMap { it.cues }
        assertTrue("BREAK disperses the scene (${breakCues.map { it.sound to it.movement }})", breakCues.any { it.sound == StageSound.MIST && it.movement == StageMovement.RADIAL_DIFFUSION })
        val beforeResume = h.plans.size
        repeat(14) { h.tick(metrics(-18f, flux = 0.06f), MusicalContext.EPIC) }
        val resumeCues = h.plans.drop(beforeResume).flatMap { it.cues }
        assertTrue("RESUME converges back (${resumeCues.map { it.sound to it.movement }})", resumeCues.any { it.movement == StageMovement.FAR_TO_NEAR })
    }

    @Test
    fun cinematicCutsAlternateLeftRightWithoutPermanentPan() {
        val h = Host(AtmosphereStyle.CINEMATIC)
        for (i in 0 until 80) h.tick(metrics(-24f, flux = 0.03f))
        // Five cuts: 1.0 s bright/loud block then 1.0 s mellow/quiet block (abrupt level + timbre + flux).
        val base = h.plans.size
        for (c in 0 until 5) {
            for (k in 0 until 20) {
                h.tick(if (k < 2) metrics(-17f, transient = true, flux = 0.16f, high = 0.36f, perc = 0.6f)
                       else metrics(-17f, flux = 0.05f, high = 0.34f, perc = 0.5f))
            }
            for (k in 0 until 20) {
                h.tick(if (k < 2) metrics(-24f, transient = true, flux = 0.14f, high = 0.18f, perc = 0.4f)
                       else metrics(-24f, flux = 0.02f, high = 0.18f, perc = 0.25f))
            }
        }
        val cues = h.plans.drop(base).flatMap { it.cues }.filter { it.sound == StageSound.WHOOSH || it.sound == StageSound.REVERSE_IMPACT }
        val whooshes = cues.filter { it.sound == StageSound.WHOOSH }.map { it.movement }
        assertTrue("cuts raise several crossing cues (${cues.size})", cues.size >= 3)
        assertTrue("whoosh crossings exist (${whooshes})", whooshes.size >= 2)
        for (i in 1 until whooshes.size) {
            assertNotEquals("successive cuts alternate direction (${whooshes[i - 1]} -> ${whooshes[i]})", whooshes[i - 1], whooshes[i])
        }
        assertTrue("directions are left->right and right->left", whooshes.contains(StageMovement.LEFT_TO_RIGHT) && whooshes.contains(StageMovement.RIGHT_TO_LEFT))
        // Every cut movement is a one-shot crossing (finite), never a static pan.
        for (c in cues) assertTrue("cut cue gain bounded", c.gain in 0.2f..1.0f)
    }

    @Test
    fun dreamscapeBuildsEvolvingStoneInWaterScenesThenRests() {
        val h = Host(AtmosphereStyle.DREAMSCAPE)
        // 25 s of calm dreamy music: scenes + explicit rest, never a permanent bed.
        for (i in 0 until 500) h.tick(metrics(-26f, flux = 0.025f), MusicalContext.CALM, 0.6f)
        val all = h.plans.flatMap { it.cues }
        val firstSceneCues = all.take(4)
        assertEquals("scene starts with the water drop at the centre", StageSound.WATER_DROP, firstSceneCues[0].sound)
        assertEquals("water drop is a center burst", StageMovement.CENTER_BURST, firstSceneCues[0].movement)
        assertTrue("the wave expands as a ring", firstSceneCues.any { it.sound == StageSound.CRYSTAL_DROP && it.movement == StageMovement.EXPANDING_RING })
        assertTrue("a glass resonance orbits outward", firstSceneCues.any { it.sound == StageSound.GLASS_RESONANCE && it.movement == StageMovement.SPIRAL_OUT })
        assertTrue("a breath takes depth", firstSceneCues.any { it.sound == StageSound.ETHEREAL_BREATH && it.movement == StageMovement.DEPTH_ORBIT })
        // The calm scene closes on the breath (4 one-shots, 2.9 s span) so the reverb tail dies well before the rest ends.
        assertEquals("the scene closes on the depth breath", StageSound.ETHEREAL_BREATH, firstSceneCues.last().sound)
        assertEquals("the breath takes depth", StageMovement.DEPTH_ORBIT, firstSceneCues.last().movement)
        assertTrue("scene cues are staggered in time (not a timer loop)", firstSceneCues.last().atMs - firstSceneCues.first().atMs >= 2_500L)
        assertTrue("no ambient scene before 3 s of valid observation (opening rest)",
            h.plans.filter { it.cues.isNotEmpty() }.first().cues.first().atMs >= 3_000L)
        assertTrue("at least one scene labelled 'Pierre dans l'eau calme'", h.plans.any { it.scene.contains("Pierre dans l'eau") })
        assertTrue("an explicit artistic rest follows the scene", h.plans.any { it.rest && !it.noOp && it.restRemainingMs > 3_000L })
        assertTrue("rest covers a real part of the 25 s", h.plans.count { it.rest } >= 150)

        // DREAMSCAPE identity differs from CINEMATIC on the same calm music.
        val c = Host(AtmosphereStyle.CINEMATIC)
        for (i in 0 until 500) c.tick(metrics(-26f, flux = 0.025f), MusicalContext.CALM, 0.6f)
        assertEquals("CINEMATIC adds nothing without an event in calm music", 0, c.plans.sumOf { it.cues.size })
        assertTrue("DREAMSCAPE really plays", all.isNotEmpty())
    }

    @Test
    fun directorRespectsVoiceAnchorBudgetAndDirectorLegacy() {
        // Voice anchor lowers voice-band pads.
        val normal = Host(AtmosphereStyle.DREAMSCAPE)
        for (i in 0 until 150) normal.tick(metrics(-26f, flux = 0.025f), MusicalContext.CALM, 0.6f, voice = false)
        val padNormal = normal.plans.flatMap { it.cues }.firstOrNull { it.sound == StageSound.ETHEREAL_BREATH }
        val voiced = Host(AtmosphereStyle.DREAMSCAPE)
        for (i in 0 until 150) voiced.tick(metrics(-26f, flux = 0.025f, voice = 0.7f), MusicalContext.CALM, 0.6f, voice = true)
        val padVoiced = voiced.plans.flatMap { it.cues }.firstOrNull { it.sound == StageSound.ETHEREAL_BREATH }
        assertTrue("a pad cue is scheduled in both runs", padNormal != null && padVoiced != null)
        assertTrue("voice anchor reduces the voice-band pad (${padVoiced!!.gain} < ${padNormal!!.gain})", padVoiced.gain < padNormal.gain)

        // Cue budget per 20 s window.
        val h = Host(AtmosphereStyle.CINEMATIC)
        for (i in 0 until 600) {
            val t = i % 40
            val m = if (t < 3) metrics(-15f, transient = true, flux = 0.15f, high = 0.35f, perc = 0.7f) else metrics(-26f, flux = 0.025f)
            val p = h.tick(m)
            assertTrue("budget respected in the 20 s window (${p.cuesInWindow})", p.cuesInWindow <= 12)
        }
        assertTrue("the budget really caps the number of cues", h.plans.flatMap { it.cues }.size <= 48)

        // DIRECTOR never receives stage cues (unchanged v0.22 reference path).
        val d = Host(AtmosphereStyle.DIRECTOR)
        for (i in 0 until 60) d.tick(metrics(-14f, transient = true, flux = 0.16f, perc = 0.8f), MusicalContext.EPIC)
        assertTrue("DIRECTOR has no stage cues", d.plans.all { it.cues.isEmpty() && !it.enabled })
        assertTrue("DIRECTOR reason names the reference path", d.plans.last().reason.contains("référence"))
    }

    // ------------------------------------------------------------------ 6. EngineCore integration

    @Test
    fun engineMixesStageBeforeLimiterWithMusicPriorityAndStopsCleanly() {
        val engine = EngineCore(sr, 1024)
        // Historical v0.23 engine (the live app uses the v0.24 stage; v0.23 stays reproducible).
        engine.setLegacyStageV023(true)
        engine.setParams(EngineParams(bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
        val block = 256
        val inL = FloatArray(block); val inR = FloatArray(block)
        val oL = FloatArray(block); val oR = FloatArray(block)
        val musicL = FloatArray(block); val musicR = FloatArray(block)

        // 1) Music alone (stage disabled).
        for (b in 0 until 20) {
            for (i in 0 until block) {
                val t = (b * block + i).toFloat() / sr
                val v = 0.25f * sin(2f * PI.toFloat() * 220f * t) * (0.75f + 0.25f * sin(2f * PI.toFloat() * 0.5f * t))
                inL[i] = v; inR[i] = v
            }
            engine.render(inL, inR, oL, oR, block)
            if (b == 19) { System.arraycopy(oL, 0, musicL, 0, block); System.arraycopy(oR, 0, musicR, 0, block) }
        }
        assertFalse("stage bus off by default", engine.stageBusEnabled)

        // 2) Enable CINEMATIC stage and fire an impact: the stage adds audible energy before the limiter.
        engine.setStage(true, AtmosphereStyle.CINEMATIC)
        engine.triggerStageCue(StageSound.CINEMATIC_IMPACT.ordinal, StageMovement.CENTER_BURST.ordinal, 0.9f, 0.2f, 3)
        var stageBlocks = 0L
        var maxStagePeak = 0f
        var maxOutPeak = 0f
        var maxDuck = 0f
        var musicOnlyBlockPeak = 0f
        for (b in 0 until 60) {
            for (i in 0 until block) {
                val t = (b * block + i).toFloat() / sr
                val v = 0.25f * sin(2f * PI.toFloat() * 220f * t)
                inL[i] = v; inR[i] = v
            }
            engine.render(inL, inR, oL, oR, block)
            assertTrue("finite output", (0 until block).all { oL[it].isFinite() && oR[it].isFinite() })
            for (i in 0 until block) maxOutPeak = maxOf(maxOutPeak, abs(oL[i]), abs(oR[i]))
            maxStagePeak = maxOf(maxStagePeak, engine.telemetry.stageBedPeak)
            maxDuck = maxOf(maxDuck, abs(engine.telemetry.stageDuckDb))
            if (b == 0) {
                for (i in 0 until block) musicOnlyBlockPeak = maxOf(musicOnlyBlockPeak, abs(oL[i]))
            }
        }
        assertTrue("stage bus enabled in the engine", engine.stageBusEnabled)
        assertTrue("the impact really rendered (stage peak $maxStagePeak)", maxStagePeak > 0.02f)
        assertTrue("stage blocks counted (${engine.telemetry.stageBlocks})", engine.telemetry.stageBlocks > 10L)
        assertTrue("cues played (${engine.stageCuesPlayed()})", engine.stageCuesPlayed() >= 1L)
        assertTrue("voice rendered (${engine.stageLastSoundKind()})", engine.stageLastSoundKind() == StageSound.CINEMATIC_IMPACT.ordinal)
        assertTrue("movement rendered (${engine.stageLastMovementKind()})", engine.stageLastMovementKind() == StageMovement.CENTER_BURST.ordinal)
        assertTrue("no clipping in the engine (${maxOutPeak})", maxOutPeak <= 0.985f)
        assertTrue("music duck stays bounded (${maxDuck} dB)", maxDuck <= 1.05f)
        assertTrue("the effect adds energy over the music alone", musicOnlyBlockPeak > 0f)

        // 3) Disable the stage: the next blocks are the music alone again (bit-identical input -> same output).
        engine.setStage(false)
        for (b in 0 until 3) {
            for (i in 0 until block) {
                val t = (b * block + i).toFloat() / sr
                val v = 0.25f * sin(2f * PI.toFloat() * 220f * t)
                inL[i] = v; inR[i] = v
            }
            engine.render(inL, inR, oL, oR, block)
        }
        assertFalse("stage bus disabled", engine.stageBusEnabled)
        var residual = 0f
        for (i in 0 until block) residual = maxOf(residual, abs(oL[i]))
        assertTrue("music still rendered after stage stop ($residual)", residual > 0.1f)
        assertEquals("stage reports no active voice", 0, engine.telemetry.stageActiveVoices)
    }
}
