package com.sonicsphere.core.smart

import com.sonicsphere.core.modes.ModeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin

/**
 * JVM unit tests for SMART (local signal analyzer, rule engine, hysteresis,
 * lock, history). Synthetic signals only, pure Kotlin, no Android, no sleeps.
 */
class SmartEngineTest {

    private companion object {
        const val SR = 48000
        val TWO_PI = 2.0 * PI
    }

    // ------------------------------------------------------------------ helpers

    /** Feeds stereo signals into the engine in 256-frame blocks (like the playback loop). */
    private fun feed(engine: SmartEngine, l: FloatArray, r: FloatArray) {
        val bl = FloatArray(256)
        val br = FloatArray(256)
        var off = 0
        while (off < l.size) {
            val n = minOf(256, l.size - off)
            System.arraycopy(l, off, bl, 0, n)
            System.arraycopy(r, off, br, 0, n)
            engine.analyze(bl, br, n)
            off += n
        }
    }

    private fun silence(seconds: Double): Pair<FloatArray, FloatArray> {
        val n = (seconds * SR).toInt()
        return FloatArray(n) to FloatArray(n)
    }

    /** Steady sine wave with the given amplitude. */
    private fun sine(seconds: Double, freq: Double, amp: Double): Pair<FloatArray, FloatArray> {
        val n = (seconds * SR).toInt()
        val l = FloatArray(n)
        val r = FloatArray(n)
        for (i in 0 until n) {
            val v = (amp * sin(TWO_PI * freq * i / SR)).toFloat()
            l[i] = v
            r[i] = v
        }
        return l to r
    }

    /**
     * Click track at 120 BPM: 1 kHz decaying bursts (0.45, 25 ms, tau 6 ms) every
     * 0.5 s over a continuous 80 Hz bass bed (0.28).
     */
    private fun clickTrack(seconds: Double): Pair<FloatArray, FloatArray> {
        val n = (seconds * SR).toInt()
        val l = FloatArray(n)
        val r = FloatArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / SR
            var v = 0.28 * sin(TWO_PI * 80.0 * t)
            val ph = t % 0.5
            if (ph < 0.025) v += 0.45 * sin(TWO_PI * 1000.0 * ph) * exp(-ph / 0.006)
            val f = v.toFloat()
            l[i] = f
            r[i] = f
        }
        return l to r
    }

    /**
     * Speech-like signal: five formant-ish partials (500–2400 Hz) amplitude
     * modulated by a 4 Hz half-wave rectified syllabic envelope with short gaps.
     */
    private fun speechLike(seconds: Double): Pair<FloatArray, FloatArray> {
        val n = (seconds * SR).toInt()
        val l = FloatArray(n)
        val r = FloatArray(n)
        val freqs = doubleArrayOf(500.0, 800.0, 1200.0, 1800.0, 2400.0)
        val amps = doubleArrayOf(0.07, 0.08, 0.06, 0.05, 0.04)
        for (i in 0 until n) {
            val t = i.toDouble() / SR
            var s = 0.0
            for (k in freqs.indices) s += amps[k] * sin(TWO_PI * freqs[k] * t + k * 0.7)
            val env = 0.05 + 0.95 * max(0.0, sin(TWO_PI * 4.0 * t))
            val v = (s * env).toFloat()
            l[i] = v
            r[i] = v * 0.98f
        }
        return l to r
    }

    /** Builds synthetic metrics for direct rule-engine tests. */
    @Suppress("LongParameterList")
    private fun metrics(
        valid: Boolean = true,
        rmsDb: Float = -20f,
        peak: Float = 0.2f,
        crestDb: Float = 8f,
        spreadDb: Float = 1f,
        fluxAvg: Float = 0.02f,
        low: Float = 0.2f,
        mid: Float = 0.6f,
        high: Float = 0.05f,
        voiceBand: Float = 0.5f,
        voiceScore: Float = 0f,
        syllable: Float = 4f,
        tempoBpm: Float = 0f,
        tempoConf: Float = 0f,
        silenceMs: Long = 0L,
        clipping: Boolean = false,
        weak: Boolean = false,
    ): AnalysisMetrics {
        val m = AnalysisMetrics()
        m.valid = valid
        m.rmsDb = rmsDb
        m.peak = peak
        m.crestDb = crestDb
        m.dynamicSpreadDb = spreadDb
        m.spectralCentroidHz = 1000f
        m.spectralFlux = 0.02f
        m.fluxAverage = fluxAvg
        m.lowRatio = low
        m.midRatio = mid
        m.highRatio = high
        m.voiceBandRatio = voiceBand
        m.voiceScore = voiceScore
        m.syllableRateHz = syllable
        m.tempoBpm = tempoBpm
        m.tempoConfidence = tempoConf
        m.transient = false
        m.silenceMs = silenceMs
        m.clipping = clipping
        m.weakSignal = weak
        m.updatedAtMs = 0L
        return m
    }

    // ------------------------------------------------------------------ tests

    @Test
    fun neutralDecisionBeforeAnyTick() {
        val engine = SmartEngine()
        val d = engine.current()
        assertTrue(d.reason.contains("Analyse en cours"))
        assertEquals(0f, d.confidence, 0f)
        assertEquals(ContentClass.UNKNOWN, d.content)
        assertEquals(ModeId.SPATIAL_3D, d.profile)
        assertEquals(0.5f, d.intensity, 0f)
        assertFalse(d.clippingWarning)
        assertFalse(d.freezeMotion)
    }

    @Test
    fun audioThreadAnalysisResetKeepsDecisionAndMarksMetricsInvalid() {
        val engine = SmartEngine()
        val (l, r) = clickTrack(8.0)
        feed(engine, l, r)
        val first = engine.tick(0L)
        assertTrue("analyzer must be valid before the reset", engine.analyzer.current().valid)
        val historyBefore = engine.history.size

        // PcmDspStage.reset() calls this from the audio thread on seek / track change / format change.
        engine.resetAnalysis()
        assertFalse("the measurement window must be invalid right after a reset", engine.analyzer.current().valid)

        // While the window is invalid SMART holds its previous decision and history (no flapping on seek).
        val held = engine.tick(1_000L)
        assertEquals(first.profile, held.profile)
        assertEquals(first.content, held.content)
        assertEquals("the decision history must survive a seek", historyBefore, engine.history.size)

        // Fresh audio makes the analyzer valid again.
        val (l2, r2) = clickTrack(3.0)
        feed(engine, l2, r2)
        assertTrue("new audio must publish fresh measurements", engine.analyzer.current().valid)
        engine.tick(2_000L)
    }

    @Test
    fun concurrentAnalysisAndResetRequestsNeverThrow() {
        val engine = SmartEngine()
        val (l, r) = clickTrack(2.0)
        val error = AtomicReference<Throwable?>(null)
        val audio = Thread {
            try {
                val bl = FloatArray(256); val br = FloatArray(256)
                var off = 0
                while (off + 256 <= l.size) {
                    System.arraycopy(l, off, bl, 0, 256)
                    System.arraycopy(r, off, br, 0, 256)
                    engine.analyze(bl, br, 256)
                    off += 256
                }
            } catch (t: Throwable) {
                error.set(t)
            }
        }
        val control = Thread {
            try {
                for (i in 0 until 200) {
                    engine.resetAnalysis()
                    engine.tick(i * 10L)
                }
            } catch (t: Throwable) {
                error.set(t)
            }
        }
        audio.start(); control.start()
        audio.join(); control.join()
        assertNull("concurrent analysis and reset requests must never throw: ${error.get()}", error.get())
        val (l2, r2) = clickTrack(1.0)
        feed(engine, l2, r2)
        assertTrue("analysis must still work after concurrent resets", engine.analyzer.current().valid)
    }

    @Test
    fun silenceProducesFreezeDecision() {
        val engine = SmartEngine()
        val (l, r) = silence(3.0)
        feed(engine, l, r)
        val m = engine.analyzer.current()
        assertTrue("analyzer must be valid after 3 s of audio", m.valid)
        assertTrue("silenceMs=${m.silenceMs}", m.silenceMs >= 1500L)

        val d = engine.tick(0)
        assertEquals(ContentClass.SILENCE, d.content)
        assertTrue("silence must freeze motion", d.freezeMotion)
        assertTrue(d.profile in SmartConfig.DEFAULT_PROFILES)
        assertTrue(d.reason.lowercase().contains("silence"))
        assertTrue(d.confidence in 0f..1f)
        assertEquals(0.35f, d.intensity, 1e-4f)
        assertTrue("first decision is recorded in history", engine.history.isNotEmpty())
        assertTrue(engine.history.all { it.reason.isNotBlank() })
    }

    @Test
    fun clickTrackEstimatesTempoAndRhythmicContent() {
        val engine = SmartEngine()
        val (l, r) = clickTrack(8.0)
        feed(engine, l, r)
        val m = engine.analyzer.current()
        assertTrue(m.valid)
        assertTrue("tempoBpm=${m.tempoBpm} (attendu ~117–120)", m.tempoBpm in 108f..132f)
        assertTrue("tempoConfidence=${m.tempoConfidence}", m.tempoConfidence > 0.35f)

        val d = engine.evaluate(m, 1_000L)
        assertTrue("content=${d.content}", d.content == ContentClass.RHYTHMIC || d.content == ContentClass.ENERGETIC)
        assertTrue("profile=${d.profile}", d.profile in setOf(ModeId.MOTION_4D, ModeId.ORBIT_8D, ModeId.CONCERT))
        assertTrue("intensity=${d.intensity}", d.intensity >= 0.7f)
        assertTrue(d.reason.isNotBlank())
        assertTrue(d.confidence in 0f..1f)

        // Same decision through the state machine (first commit).
        val ticked = engine.tick(1_100L)
        assertEquals(d.profile, ticked.profile)
        assertEquals(d.content, ticked.content)
    }

    @Test
    fun speechLikeSignalIsRecognisedAsVoice() {
        val engine = SmartEngine()
        val (l, r) = speechLike(4.10)
        feed(engine, l, r)
        val m = engine.analyzer.current()
        assertTrue("analyzer valid", m.valid)
        assertTrue("voiceScore=${m.voiceScore}", m.voiceScore > 0.5f)
        assertTrue("voiceBandRatio=${m.voiceBandRatio}", m.voiceBandRatio > 0.5f)
        assertTrue("dynamicSpread=${m.dynamicSpreadDb}", m.dynamicSpreadDb > 3f)

        val d = engine.evaluate(m, 0L)
        assertEquals(ContentClass.SPEECH, d.content)
        assertTrue("profile=${d.profile}", d.profile == ModeId.VOCAL || d.profile == ModeId.DIALOGUE)
        assertTrue(d.reason.lowercase().contains("voix"))
        assertTrue(d.confidence >= 0.45f)

        val ticked = engine.tick(10L)
        assertEquals(ContentClass.SPEECH, ticked.content)
        assertTrue(ticked.profile == ModeId.VOCAL || ticked.profile == ModeId.DIALOGUE)
    }

    @Test
    fun clippingSignalProducesWarningAndLoweredIntensity() {
        val engine = SmartEngine()
        val (l, r) = sine(2.0, 440.0, 1.0)
        feed(engine, l, r)
        val m = engine.analyzer.current()
        assertTrue(m.valid)
        assertTrue("clipping=${m.clipping} peak=${m.peak}", m.clipping || m.peak >= 0.99f)
        assertTrue(m.clipping)

        val d = engine.evaluate(m, 0L)
        assertTrue(d.clippingWarning)
        assertTrue("intensity=${d.intensity}", d.intensity <= 0.45f)
        assertTrue("reason=${d.reason}", d.reason.lowercase().contains("satur"))
        assertEquals(ModeId.NIGHT, d.profile)
        assertTrue(d.confidence in 0.8f..1f)

        val ticked = engine.tick(5L)
        assertTrue(ticked.clippingWarning)
        assertEquals(ModeId.NIGHT, ticked.profile)
    }

    @Test
    fun hysteresisDelaysProfileSwitchUntilHoldAndDwellAreSatisfied() {
        val engine = SmartEngine()
        engine.updateConfig(SmartConfig(holdMs = 400L, minDwellMs = 500L, minConfidence = 0.2f))

        // 1. Calm signal -> first decision commits immediately.
        val (cl, cr) = sine(2.5, 440.0, 0.1)
        feed(engine, cl, cr)
        val first = engine.tick(0L)
        assertEquals(ModeId.SPATIAL_3D, first.profile)
        assertEquals(ContentClass.CALM_MUSIC, first.content)
        assertEquals(1, engine.history.size)

        // 2. Speech-like signal -> candidate differs, but the switch must wait for holdMs.
        val (sl, sr) = speechLike(4.10)
        feed(engine, sl, sr)

        val t1000 = engine.tick(1_000L) // candidate registered at 1000 ms
        assertEquals("no immediate switch", ModeId.SPATIAL_3D, t1000.profile)
        assertTrue("pending change is explained: ${t1000.reason}", t1000.reason.contains("évolution possible"))
        assertEquals("history must not record a switch yet", 1, engine.history.size)

        val t1200 = engine.tick(1_200L) // stable for 200 ms < 400 ms
        assertEquals(ModeId.SPATIAL_3D, t1200.profile)

        val t1350 = engine.tick(1_350L) // stable for 350 ms < 400 ms
        assertEquals(ModeId.SPATIAL_3D, t1350.profile)

        val t1400 = engine.tick(1_400L) // stable for 400 ms, dwell 1400 ms >= 500 ms
        assertNotEquals(ModeId.SPATIAL_3D, t1400.profile)
        assertTrue("profile=${t1400.profile}", t1400.profile == ModeId.VOCAL || t1400.profile == ModeId.DIALOGUE)
        assertEquals(ContentClass.SPEECH, t1400.content)
        assertEquals(1_400L, t1400.timestampMs)
        assertTrue("history records the switch", engine.history.size >= 2)
        assertTrue(engine.history.all { it.reason.isNotBlank() })
        val lastEvent = engine.history.last()
        assertEquals(t1400.profile, lastEvent.profile)
        assertTrue(lastEvent.reason.startsWith("Changement de profil"))
    }

    @Test
    fun minimumDwellTimePreventsRapidSwitching() {
        val engine = SmartEngine()
        engine.updateConfig(SmartConfig(holdMs = 100L, minDwellMs = 5_000L, minConfidence = 0.2f))

        val (cl, cr) = sine(2.0, 440.0, 0.1)
        feed(engine, cl, cr)
        assertEquals(ModeId.SPATIAL_3D, engine.tick(0L).profile)

        // Speech is a normal (non-urgent) candidate: fast hold (100 ms) but the 5 s dwell applies.
        val (sl, sr) = speechLike(4.10)
        feed(engine, sl, sr)
        assertEquals(ModeId.SPATIAL_3D, engine.tick(500L).profile) // candidate registered at 500 ms
        val early = engine.tick(900L)                              // stable 400 ms, but dwell 900 ms < 5000 ms
        assertEquals(ModeId.SPATIAL_3D, early.profile)
        assertEquals(ContentClass.CALM_MUSIC, early.content)
        val stillOld = engine.tick(2_000L)                         // dwell 2000 ms < 5000 ms
        assertEquals(ModeId.SPATIAL_3D, stillOld.profile)
        val switched = engine.tick(5_100L)                         // dwell 5100 ms >= 5000 ms, hold ok, confident
        assertNotEquals(ModeId.SPATIAL_3D, switched.profile)
        assertTrue(switched.profile == ModeId.VOCAL || switched.profile == ModeId.DIALOGUE)
        assertEquals(ContentClass.SPEECH, switched.content)

        // Safety path: clipping is urgent and only needs 250 ms of stability, even inside the dwell window.
        val urgent = SmartEngine()
        urgent.updateConfig(SmartConfig(holdMs = 100L, minDwellMs = 5_000L, minConfidence = 0.2f))
        feed(urgent, cl, cr)
        assertEquals(ModeId.SPATIAL_3D, urgent.tick(0L).profile)
        val (hl, hr) = sine(1.0, 440.0, 1.0)
        feed(urgent, hl, hr)
        assertEquals(ModeId.SPATIAL_3D, urgent.tick(1_000L).profile) // candidate registered at 1000 ms
        assertEquals(ModeId.SPATIAL_3D, urgent.tick(1_200L).profile) // stable 200 ms < 250 ms
        val fast = urgent.tick(1_300L)                              // stable 300 ms >= 250 ms -> urgent commit
        assertEquals(ModeId.NIGHT, fast.profile)
        assertTrue(fast.clippingWarning)
    }

    @Test
    fun lockedConfigKeepsManualProfileAndStillExplainsSignal() {
        val engine = SmartEngine()
        engine.updateConfig(SmartConfig(locked = true, lockedProfile = ModeId.NIGHT))

        val (cl, cr) = sine(2.0, 440.0, 0.1)
        feed(engine, cl, cr)
        val first = engine.tick(0L)
        // First tick commits the evaluated decision; the lock applies from the next tick.
        assertEquals(ModeId.SPATIAL_3D, first.profile)
        val locked = engine.tick(100L)
        assertEquals(ModeId.NIGHT, locked.profile)
        assertTrue("reason=${locked.reason}", locked.reason.contains("verrouillé"))
        assertEquals(ContentClass.CALM_MUSIC, locked.content)

        // Even a clipping signal must not change the locked profile, but intensity is reduced.
        val (hl, hr) = sine(1.0, 440.0, 1.0)
        feed(engine, hl, hr)
        val afterHot = engine.tick(1_500L)
        assertEquals(ModeId.NIGHT, afterHot.profile)
        assertTrue(afterHot.clippingWarning)
        assertTrue("intensity=${afterHot.intensity}", afterHot.intensity <= 0.45f)
        assertTrue(afterHot.reason.contains("verrouillé"))
    }

    @Test
    fun lockedWithoutManualProfileKeepsCurrentDecision() {
        val engine = SmartEngine()
        engine.updateConfig(SmartConfig(locked = true, lockedProfile = null))
        val (sl, sr) = speechLike(4.10)
        feed(engine, sl, sr)
        val first = engine.tick(0L)
        assertTrue(first.profile == ModeId.VOCAL || first.profile == ModeId.DIALOGUE)
        val (hl, hr) = sine(1.0, 440.0, 1.0)
        feed(engine, hl, hr)
        val locked = engine.tick(2_000L)
        assertEquals(first.profile, locked.profile)
        assertTrue(locked.clippingWarning)
        assertTrue(locked.reason.contains("verrouillé"))
    }

    @Test
    fun evaluateRespectsEnabledProfiles() {
        val engine = SmartEngine()
        engine.updateConfig(SmartConfig(enabledProfiles = setOf(ModeId.NIGHT)))
        val variants = listOf(
            metrics(silenceMs = 2500L, rmsDb = -70f),
            metrics(clipping = true, rmsDb = -3f, peak = 1f),
            metrics(voiceScore = 0.9f, tempoConf = 0.1f, low = 0.1f, spreadDb = 4.5f, crestDb = 10f),
            metrics(voiceScore = 0.9f, tempoConf = 0.1f, low = 0.1f, spreadDb = 10f, crestDb = 16f),
            metrics(rmsDb = -47f),
            metrics(rmsDb = -10f, crestDb = 8f, low = 0.3f, tempoBpm = 120f, tempoConf = 0.8f),
            metrics(rmsDb = -20f, crestDb = 14f, low = 0.3f, tempoBpm = 118f, tempoConf = 0.7f),
            metrics(rmsDb = -20f, crestDb = 14f, spreadDb = 12f, low = 0.2f, mid = 0.55f, high = 0.12f, tempoConf = 0.2f),
            metrics(rmsDb = -22f),
        )
        for ((i, m) in variants.withIndex()) {
            assertEquals("variant $i", ModeId.NIGHT, engine.evaluate(m, 100L * i).profile)
        }

        // With only VOCAL enabled, the speech branch falls back to VOCAL for both steady and expressive speech.
        engine.updateConfig(SmartConfig(enabledProfiles = setOf(ModeId.VOCAL)))
        val steady = engine.evaluate(metrics(voiceScore = 0.9f, tempoConf = 0.1f, low = 0.1f, spreadDb = 4.5f, crestDb = 10f), 0L)
        val expressive = engine.evaluate(metrics(voiceScore = 0.9f, tempoConf = 0.1f, low = 0.1f, spreadDb = 10f, crestDb = 16f), 0L)
        assertEquals(ModeId.VOCAL, steady.profile)
        assertEquals(ContentClass.SPEECH, steady.content)
        assertEquals(ModeId.VOCAL, expressive.profile)
        assertEquals(ContentClass.SPEECH, expressive.content)
    }

    @Test
    fun sensitivityMovesTheVoiceThreshold() {
        // voiceScore 0.48 sits between the thresholds for sensitivity 1.0 (0.47) and 0.0 (0.63).
        val m = metrics(voiceScore = 0.48f, tempoConf = 0.1f, low = 0.1f, spreadDb = 5f, crestDb = 10f)

        val high = SmartEngine()
        high.updateConfig(SmartConfig(sensitivity = 1.0f))
        val dHigh = high.evaluate(m, 0L)
        assertEquals(ContentClass.SPEECH, dHigh.content)
        assertEquals(ModeId.DIALOGUE, dHigh.profile)

        val low = SmartEngine()
        low.updateConfig(SmartConfig(sensitivity = 0.0f))
        val dLow = low.evaluate(m, 0L)
        assertNotEquals(ContentClass.SPEECH, dLow.content)
        assertEquals(ContentClass.CALM_MUSIC, dLow.content)
        assertEquals(ModeId.SPATIAL_3D, dLow.profile)
    }

    @Test
    fun everyRuleBranchExplainsItselfWithBoundedConfidence() {
        val engine = SmartEngine()

        val cases = listOf(
            "invalid" to (metrics(valid = false) to ContentClass.UNKNOWN),
            "silence" to (metrics(silenceMs = 2000L, rmsDb = -60f) to ContentClass.SILENCE),
            "clipping" to (metrics(clipping = true, rmsDb = -3f, peak = 1f) to ContentClass.UNKNOWN),
            "speechSteady" to (metrics(voiceScore = 0.9f, tempoConf = 0.1f, low = 0.1f, spreadDb = 4.5f, crestDb = 10f) to ContentClass.SPEECH),
            "speechExpressive" to (metrics(voiceScore = 0.9f, tempoConf = 0.1f, low = 0.1f, spreadDb = 10f, crestDb = 16f) to ContentClass.SPEECH),
            "weak" to (metrics(rmsDb = -47f) to ContentClass.CALM_MUSIC),
            "energetic" to (metrics(rmsDb = -10f, crestDb = 8f, low = 0.3f, tempoBpm = 120f, tempoConf = 0.8f) to ContentClass.ENERGETIC),
            "rhythmic" to (metrics(rmsDb = -20f, crestDb = 14f, low = 0.3f, tempoBpm = 118f, tempoConf = 0.7f) to ContentClass.RHYTHMIC),
            "orchestral" to (metrics(rmsDb = -20f, crestDb = 14f, spreadDb = 12f, low = 0.2f, mid = 0.55f, high = 0.12f, tempoConf = 0.2f) to ContentClass.ORCHESTRAL),
            "calm" to (metrics(rmsDb = -22f) to ContentClass.CALM_MUSIC),
        )
        for ((name, pair) in cases) {
            val (m, expectedContent) = pair
            val d = engine.evaluate(m, 0L)
            assertEquals("content for $name", expectedContent, d.content)
            assertTrue("$name: reason blank", d.reason.isNotBlank())
            assertTrue("$name: confidence=${d.confidence}", d.confidence in 0f..1f)
            assertTrue("$name: intensity=${d.intensity}", d.intensity in 0.2f..1f)
            assertTrue("$name: profile must be an allowed default profile (${d.profile})", d.profile in SmartConfig.DEFAULT_PROFILES)
            assertFalse("$name: profile must not be CUSTOM", d.profile == ModeId.CUSTOM)
        }

        // Spot checks on the rule decisions themselves.
        val invalid = engine.evaluate(metrics(valid = false), 0L)
        assertEquals(0f, invalid.confidence, 0f)
        assertTrue(invalid.reason.contains("Analyse en cours"))

        val silence = engine.evaluate(metrics(silenceMs = 2000L, rmsDb = -60f), 0L)
        assertTrue(silence.freezeMotion)
        assertEquals(ModeId.SPATIAL_3D, silence.profile)

        val clipping = engine.evaluate(metrics(clipping = true, rmsDb = -3f, peak = 1f), 0L)
        assertTrue(clipping.clippingWarning)
        assertTrue(clipping.intensity <= 0.45f)
        assertTrue(clipping.reason.lowercase().contains("satur"))
        assertEquals(ModeId.NIGHT, clipping.profile)

        val steady = engine.evaluate(metrics(voiceScore = 0.9f, tempoConf = 0.1f, low = 0.1f, spreadDb = 4.5f, crestDb = 10f), 0L)
        assertEquals(ModeId.DIALOGUE, steady.profile)
        assertTrue(steady.reason.contains("dialogue"))

        val expressive = engine.evaluate(metrics(voiceScore = 0.9f, tempoConf = 0.1f, low = 0.1f, spreadDb = 10f, crestDb = 16f), 0L)
        assertEquals(ModeId.VOCAL, expressive.profile)
        assertTrue(expressive.reason.contains("Voix dominante"))

        val weak = engine.evaluate(metrics(rmsDb = -47f), 0L)
        assertTrue(weak.weakSignal)
        assertEquals(ModeId.LOUDNESS, weak.profile)
        assertTrue(weak.reason.contains("Signal faible"))

        val energetic = engine.evaluate(metrics(rmsDb = -10f, crestDb = 8f, low = 0.3f, tempoBpm = 120f, tempoConf = 0.8f), 0L)
        assertEquals(ModeId.ORBIT_8D, energetic.profile)
        assertEquals(0.85f, energetic.intensity, 1e-4f)
        assertTrue(energetic.reason.contains("énergique"))

        val rhythmic = engine.evaluate(metrics(rmsDb = -20f, crestDb = 14f, low = 0.3f, tempoBpm = 118f, tempoConf = 0.7f), 0L)
        assertEquals(ModeId.MOTION_4D, rhythmic.profile)
        assertEquals(0.75f, rhythmic.intensity, 1e-4f)
        assertTrue(rhythmic.reason.contains("BPM"))

        val orchestral = engine.evaluate(metrics(rmsDb = -20f, crestDb = 14f, spreadDb = 12f, low = 0.2f, mid = 0.55f, high = 0.12f, tempoConf = 0.2f), 0L)
        assertEquals(ModeId.IMMERSIVE_360, orchestral.profile)
        assertTrue(orchestral.reason.contains("immersives"))

        val calm = engine.evaluate(metrics(rmsDb = -22f), 0L)
        assertEquals(ModeId.SPATIAL_3D, calm.profile)
        assertTrue(calm.reason.contains("3D"))
    }

    @Test
    fun historyIsBoundedByConfiguredLimit() {
        val engine = SmartEngine()
        engine.updateConfig(SmartConfig(holdMs = 100L, minDwellMs = 100L, minConfidence = 0.1f, historyLimit = 3))

        val (cl, cr) = sine(2.0, 440.0, 0.1)
        feed(engine, cl, cr)
        engine.tick(0L) // calm -> SPATIAL_3D
        val (hl, hr) = sine(1.0, 440.0, 1.0)
        feed(engine, hl, hr)
        engine.tick(500L) // candidate NIGHT registered (urgent: stable 250 ms)
        val switched = engine.tick(800L) // 300 ms stable -> committed
        assertEquals(ModeId.NIGHT, switched.profile)
        assertTrue("history=${engine.history.map { it.reason }}", engine.history.size <= 3)
        assertTrue(engine.history.isNotEmpty())
        assertTrue(engine.history.all { it.reason.isNotBlank() && it.confidence in 0f..1f })

        engine.clearHistory()
        assertTrue(engine.history.isEmpty())
        engine.reset()
        assertTrue(engine.history.isEmpty())
        assertFalse(engine.analyzer.current().valid)
    }

    @Test
    fun sensitivityHighKeepsConfidenceBoundedForAllBranches() {
        // Extra guard: evaluating every branch at both sensitivity extremes never yields out-of-range values.
        for (sens in floatArrayOf(0f, 0.5f, 1f)) {
            val engine = SmartEngine()
            engine.updateConfig(SmartConfig(sensitivity = sens))
            val samples = listOf(
                metrics(valid = false),
                metrics(silenceMs = 2500L, rmsDb = -70f),
                metrics(clipping = true, rmsDb = -3f, peak = 1f),
                metrics(voiceScore = 0.9f, tempoConf = 0.1f, low = 0.1f, spreadDb = 4.5f, crestDb = 10f),
                metrics(voiceScore = 0.7f, tempoConf = 0.6f, low = 0.3f, spreadDb = 10f, crestDb = 16f, tempoBpm = 128f),
                metrics(rmsDb = -42f),
                metrics(rmsDb = -13f, crestDb = 10f, low = 0.25f, tempoBpm = 100f, tempoConf = 0.55f),
                metrics(rmsDb = -30f, spreadDb = 15f, low = 0.25f, mid = 0.5f, high = 0.2f, crestDb = 18f),
                metrics(rmsDb = -60f),
                metrics(rmsDb = -20f, fluxAvg = 0.001f),
            )
            for (m in samples) {
                val d = engine.evaluate(m, 0L)
                assertTrue("sens=$sens confidence=${d.confidence}", d.confidence in 0f..1f && !d.confidence.isNaN())
                assertTrue("sens=$sens intensity=${d.intensity}", d.intensity in 0.2f..1f)
                assertTrue("sens=$sens reason blank", d.reason.isNotBlank())
                assertTrue("sens=$sens profile=${d.profile}", d.profile in SmartConfig.DEFAULT_PROFILES)
                assertTrue(abs(d.intensity - d.intensity) < 1e-6f)
            }
        }
    }
}
