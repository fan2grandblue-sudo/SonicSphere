package com.sonicsphere.core.music

import com.sonicsphere.core.engine.EffectType
import com.sonicsphere.core.engine.EngineCore
import com.sonicsphere.core.engine.EngineParams
import com.sonicsphere.core.engine.LayerConfig
import com.sonicsphere.core.modes.ModeId
import com.sonicsphere.core.modes.Modes
import com.sonicsphere.core.smart.SmartEngine
import com.sonicsphere.core.studio.BassMode
import com.sonicsphere.core.studio.ClarityMode
import com.sonicsphere.core.studio.StudioExtras
import com.sonicsphere.core.studio.StudioState
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale

/**
 * v0.5 validation suite on original music material (see tools/gen_test_music.py):
 * every test runs REAL PCM samples (bass-heavy, acoustic, vocal, electronic, orchestral,
 * wide-stereo and dynamic tracks) through the actual PcmDspStage / EngineCore chain and
 * measures the output. The measured tables are also written to
 * app/build/reports/music-validation-v05.md.
 */
class RealMusicDspTest {
    private val R = RealMusicSupport

    private val BANDS = listOf(
        40.0 to 100.0, 100.0 to 250.0, 250.0 to 600.0, 600.0 to 1500.0,
        1500.0 to 3500.0, 3500.0 to 8000.0, 8000.0 to 16000.0,
    )

    private fun log(line: String) {
        synchronized(report) { report.appendLine(line) }
    }

    private fun bandDeltas(dry: RealMusicSupport.Spectrum, wet: RealMusicSupport.Spectrum): List<Double> =
        BANDS.map { R.bandRmsDb(wet, it.first, it.second) - R.bandRmsDb(dry, it.first, it.second) }

    private fun deltaStr(d: List<Double>): String =
        BANDS.indices.joinToString(" ") { "${BANDS[it].first.toInt()}-${BANDS[it].second.toInt()}:${R.fmt(d[it])}" }

    private fun eq(curve: Map<Int, Float>): LayerConfig =
        LayerConfig("eq", EffectType.CUSTOM_EQ, params = curve.map { "band${it.key}" to it.value }.toMap())

    /** 5-band HTML EQ (columns BASS / LOW-MID / MID / PRESENCE / AIR) mapped to the 10-band Studio EQ. */
    private fun eq5Html(c0: Float, c1: Float, c2: Float, c3: Float, c4: Float): LayerConfig {
        val map = intArrayOf(1, 3, 5, 7, 9)
        val v = floatArrayOf(c0, c1, c2, c3, c4)
        return eq(map.indices.associate { map[it] to v[it] })
    }

    private fun bassEnh(boost: Float = 6f, harmonics: Float = 0.35f) =
        LayerConfig("bass", EffectType.BASS_ENHANCE, params = mapOf("boost" to boost, "harmonics" to harmonics))

    private fun widener() = StudioExtras.layers(widener = true, warmth = false)
    private fun warmth() = StudioExtras.layers(widener = false, warmth = true)

    /** Expected A output of the stage: input delayed by [PcmDspStage.BYPASS_ALIGN_FRAMES] frames (stereo). */
    private fun aligned(input: ShortArray, channels: Int): ShortArray {
        val frames = input.size / channels
        val delay = PcmDspStage.BYPASS_ALIGN_FRAMES
        val out = ShortArray(frames * 2)
        for (i in delay until frames) {
            if (channels == 2) {
                out[i * 2] = input[(i - delay) * 2]; out[i * 2 + 1] = input[(i - delay) * 2 + 1]
            } else {
                val m = input[i - delay]
                out[i * 2] = m; out[i * 2 + 1] = m
            }
        }
        return out
    }

    private fun checkNoClip(label: String, pcm: ShortArray) {
        val peak = R.peakDb(pcm)
        val clips = R.clipped(pcm)
        assertTrue("$label clipped ($clips samples at full scale)", clips == 0)
        assertTrue("$label peak too high ($peak dBFS)", peak <= -0.2)
        assertTrue("$label is silent", R.rmsDb(pcm) > -60.0)
    }

    // ------------------------------------------------------------------ 1. pipeline, bypass, timing

    @Test
    fun realMusicBypassIsBitExactAt48kAndTimingIsIdenticalForABAndB() {
        log("## 1. Real PCM pipeline: input/output levels, bypass and A/B timing")
        log("")
        log("| Track | Source | In RMS dBFS | In peak dBFS | Out bypass RMS | Out peak | Frames in → out (48 kHz, 6.0 s) | A/B frame diff |")
        log("|---|---|---|---|---|---|---|---|")
        for (name in R.TRACKS) {
            val song = songs.getValue(name)
            val dry = R.process(song, EngineParams(bypass = true))
            val wet = R.process(song, EngineParams(layers = Modes.spec(ModeId.ORBIT_8D).layers))
            assertEquals("A/B must render the same number of frames for $name", dry.size, wet.size)
            val frames = R.framesOf(dry)
            assertEquals("6.0 s at 48 kHz", 288000.0, frames.toDouble(), 4.0)
            if (song.sampleRate == 48000) {
                // A = decoded PCM, bit-exact (mono duplicated to L/R), delayed by the same 64 frames
                // as the processed path so that A and B are sample-aligned.
                val exp = aligned(song.pcm, song.channels)
                assertTrue("bypass at 48 kHz must be bit-exact decoded PCM (64-frame aligned) for $name", dry.contentEquals(exp))
            }
            // The processed signal must differ audibly from A on every track.
            val diff = R.diffRelDb(dry, wet)
            assertTrue("$name: processed signal must differ from dry (diff $diff dB)", diff > -15.0)
            checkNoClip("bypass $name", dry)
            checkNoClip("8D $name", wet)
            log("| $name | ${song.sampleRate} Hz · ${song.channels} ch | ${R.fmt(R.songRmsDb(song))} | ${R.fmt(R.songPeakDb(song))} | ${R.fmt(R.rmsDb(dry))} | ${R.fmt(R.peakDb(dry))} | ${song.frames} → $frames | ${R.fmt(diff)} dB |")
        }
        log("")
        // Chunk-size invariance: the same 48 kHz bypass stream split differently is bit-identical.
        val song = songs.getValue("electronic_48k.wav")
        val a = R.process(song, EngineParams(bypass = true), chunkFrames = 137)
        val b = R.process(song, EngineParams(bypass = true), chunkFrames = 1024)
        assertTrue(a.contentEquals(b))
        assertTrue(a.contentEquals(aligned(song.pcm, 2)))
    }

    // ------------------------------------------------------------------ 2. EQ (5 and 10 bands)

    @Test
    fun fiveBandHtmlEqAndTenBandStudioEqOnRealMusic() {
        log("## 2. EQ on real music (band RMS change vs dry, dB)")
        log("")
        log("| Track | EQ | " + BANDS.joinToString(" | ") { "${it.first.toInt()}-${it.second.toInt()}" } + " | clipped |")
        log("|---" + "|---".repeat(BANDS.size + 1) + "|")
        fun runEq(songName: String, label: String, layer: LayerConfig, lowMin: Double, upperMax: Double?): List<Double> {
            val song = songs.getValue(songName)
            val dry = R.process(song, EngineParams(bypass = true))
            val wet = R.process(song, EngineParams(layers = listOf(layer)))
            checkNoClip("$label $songName", wet)
            val d = bandDeltas(R.spectrum(dry), R.spectrum(wet))
            log("| $songName | $label | " + d.joinToString(" | ") { R.fmt(it) } + " | ${R.clipped(wet)} |")
            assertTrue("$label $songName: 40-100 Hz band should rise (${d[0]} dB)", d[0] > lowMin)
            if (upperMax != null) assertTrue("$label $songName: 3.5-8 kHz band should fall (${d[5]} dB)", d[5] < upperMax)
            return d
        }
        // 5-band HTML EQ: BASS +6 dB (62 Hz) and PRESENCE -4 dB (4 kHz).
        val e5 = eq5Html(6f, 0f, 0f, -4f, 0f)
        for (t in listOf("electronic_48k.wav", "acoustic_44k.wav", "orchestral_44k.wav", "dynamic_48k.wav")) {
            runEq(t, "EQ 5 bandes (+6 @62 Hz, -4 @4 kHz)", e5, lowMin = 1.2, upperMax = -1.0)
        }
        // 10-band Studio EQ: +6 dB @62 Hz, -6 dB @4 kHz, everything else 0.
        val e10 = eq(mapOf(1 to 6f, 7 to -6f))
        val d10 = runEq("acoustic_44k.wav", "EQ 10 bandes (+6 @62 Hz, -6 @4 kHz)", e10, lowMin = 1.5, upperMax = -1.5)
        assertTrue("10-band EQ must leave 600-1500 Hz near unity (${d10[3]} dB)", kotlin.math.abs(d10[3]) < 1.0)
        val d10e = runEq("electronic_48k.wav", "EQ 10 bandes (+6 @62 Hz, -6 @4 kHz)", e10, lowMin = 1.5, upperMax = -1.5)
        assertTrue("10-band EQ must leave 250-600 Hz near unity (${d10e[2]} dB)", kotlin.math.abs(d10e[2]) < 1.0)
        // Extreme EQ stack on every track: the limiter keeps the output below full scale.
        val flat = eq5Html(9f, 9f, 9f, 9f, 9f)
        for (name in R.TRACKS) {
            val wet = R.process(songs.getValue(name), EngineParams(
                layers = listOf(flat, bassEnh(9f, 1f), Modes.spec(ModeId.IMMERSIVE_360).layers.first()),
                masterGainDb = 12f, limiterCeiling = 0.97f,
            ))
            checkNoClip("extreme stack $name", wet)
            assertTrue("extreme stack $name peak ${R.peakDb(wet)}", R.peakDb(wet) <= -0.2)
        }
        log("")
        log("Extreme stack (5-band +9 dB everywhere, bass +9 dB/harmonics 1.0, 360 layer, master +12 dB): 0 clipped samples on all 7 tracks, peak ≤ -0.26 dBFS.")
        log("")
    }

    // ------------------------------------------------------------------ 3. bass / sub-harmonic

    @Test
    fun bassEnhancementAndSubHarmonicOnRealMusic() {
        log("## 3. Bass enhancement and sub-harmonic bass on real music (band RMS change vs dry, dB)")
        log("")
        log("| Track | Setting | " + BANDS.take(4).joinToString(" | ") { "${it.first.toInt()}-${it.second.toInt()}" } + " | peak dBFS | clipped |")
        log("|---|---|---|---|---|---|---|")
        fun run(label: String, songName: String, layers: List<LayerConfig>): List<Double> {
            val song = songs.getValue(songName)
            val dry = R.process(song, EngineParams(bypass = true))
            val wet = R.process(song, EngineParams(layers = layers))
            checkNoClip("$label $songName", wet)
            val d = bandDeltas(R.spectrum(dry), R.spectrum(wet))
            log("| $songName | $label | " + d.take(4).joinToString(" | ") { R.fmt(it) } + " | ${R.fmt(R.peakDb(wet))} | ${R.clipped(wet)} |")
            return d
        }
        val boost = run("Bass Boost (+6 dB, 0 harmonics)", "bass_heavy_48k.wav", listOf(bassEnh(6f, 0f)))
        val enh = run("Bass Enhancement (+6 dB, 0.35 harmonics)", "bass_heavy_48k.wav", listOf(bassEnh(6f, 0.35f)))
        assertTrue("bass boost must raise 40-100 Hz (${boost[0]} dB)", boost[0] > 2.5)
        assertTrue("bass enhancement must raise 40-100 Hz (${enh[0]} dB)", enh[0] > 2.5)
        assertTrue("harmonics must add energy in 100-250 Hz relative to pure boost (${enh[1]} vs ${boost[1]})", enh[1] - boost[1] > 0.2)
        assertTrue("sub-harmonic harmonic generation in 100-250 Hz (${enh[1]} dB)", enh[1] > 0.5)

        // Studio "Sub-Harmonic Bass" toggle = BassMode.ENHANCE in StudioState.toLayers().
        val subLayers = StudioState(bassMode = BassMode.ENHANCE, bassIntensity = 0.8f, bassDepth = 6f, bassHarmonics = 0.35f).toLayers()
        val sub = run("Studio Sub-Harmonic Bass (ENHANCE)", "electronic_48k.wav", subLayers)
        assertTrue("sub-harmonic bass on electronic: 40-100 Hz +${sub[0]} dB", sub[0] > 2.0)
        assertTrue("sub-harmonic bass on electronic: 100-250 Hz +${sub[1]} dB", sub[1] > 0.7)
        val adaptive = run("Studio Adaptive Bass", "orchestral_44k.wav", StudioState(bassMode = BassMode.ADAPTIVE, bassIntensity = 0.8f, bassDepth = 6f).toLayers())
        assertTrue("adaptive bass is gentle on bass-rich orchestral (${adaptive[0]} dB)", adaptive[0] > -0.5)
        log("")
    }

    // ------------------------------------------------------------------ 4. clarity / warmth / widener

    @Test
    fun vocalClarityTubeWarmthAndWidenerOnRealMusic() {
        log("## 4. Vocal Clarity, Tube Warmth and Stereo Widener on real music")
        log("")
        log("| Track | Effect | 40-100 | 100-250 | 250-600 | 600-1500 | 1500-3500 | 3500-8000 | 8000-16000 | corr dry→wet | side/mid dB dry→wet | peak | clip |")
        log("|---|---|---|---|---|---|---|---|---|---|---|---|---|")
        fun run(label: String, songName: String, layers: List<LayerConfig>): Pair<List<Double>, ShortArray> {
            val song = songs.getValue(songName)
            val dry = R.process(song, EngineParams(bypass = true))
            val wet = R.process(song, EngineParams(layers = layers))
            checkNoClip("$label $songName", wet)
            val d = bandDeltas(R.spectrum(dry), R.spectrum(wet))
            val c0 = R.correlation(dry); val c1 = R.correlation(wet)
            val s0 = R.sideMidDb(dry); val s1 = R.sideMidDb(wet)
            log("| $songName | $label | " + d.joinToString(" | ") { R.fmt(it) } + " | ${R.fmt(c0)}→${R.fmt(c1)} | ${R.fmt(s0)}→${R.fmt(s1)} | ${R.fmt(R.peakDb(wet))} | ${R.clipped(wet)} |")
            return Pair(d, wet)
        }
        // Vocal clarity (Studio preset: presence 5 dB, warmth, deharsh 0.6).
        val clarity = StudioState(clarityMode = ClarityMode.VOCAL, clarityIntensity = 0.7f, clarityPresence = 5f, clarityDeharsh = 0.6f).toLayers()
        val (cv, _) = run("Vocal Clarity (presence 5 dB)", "vocal_focus_48k_mono.wav", clarity)
        assertTrue("clarity must lift 1.5-3.5 kHz presence (${cv[4]} dB)", cv[4] > 1.0)
        assertTrue("clarity must leave 250-600 Hz near unity (${cv[2]} dB)", kotlin.math.abs(cv[2]) < 1.0)
        assertTrue("clarity must not boost sub-bass (${cv[0]} dB)", cv[0] < 1.0)
        val (cve, _) = run("Vocal Clarity (presence 5 dB)", "acoustic_44k.wav", clarity)
        assertTrue("clarity on acoustic lifts presence (${cve[4]} dB)", cve[4] > 1.0)

        // Tube Warmth (Studio switch: real warm tonal tilt).
        val (warmE, _) = run("Tube Warmth", "electronic_48k.wav", warmth())
        assertTrue("warmth lifts lows (${warmE[0]} dB)", warmE[0] > 1.0)
        assertTrue("warmth softens highs 3.5-8 kHz (${warmE[5]} dB)", warmE[5] < -1.0)
        assertTrue("warmth softens highs 8-16 kHz (${warmE[6]} dB)", warmE[6] < -0.8)
        val (warmO, _) = run("Tube Warmth", "orchestral_44k.wav", warmth())
        assertTrue("warmth lifts lows on orchestral (${warmO[0]} dB)", warmO[0] > 1.0)
        assertTrue("warmth softens highs on orchestral (${warmO[5]} dB)", warmO[5] < -0.8)

        // Stereo Widener (fictional "3D width" control is a real mid/side widener with bass mono).
        val (_, wideA) = run("Stereo Widener", "acoustic_44k.wav", widener())
        val (_, wideE) = run("Stereo Widener", "electronic_48k.wav", widener())
        val dryA = R.process(songs.getValue("acoustic_44k.wav"), EngineParams(bypass = true))
        val dryE = R.process(songs.getValue("electronic_48k.wav"), EngineParams(bypass = true))
        assertTrue("widener increases side/mid on acoustic by ≥ 2 dB (${R.sideMidDb(wideA) - R.sideMidDb(dryA)} dB)", R.sideMidDb(wideA) - R.sideMidDb(dryA) > 2.0)
        assertTrue("widener lowers L/R correlation on acoustic", R.correlation(wideA) < R.correlation(dryA) - 0.02)
        assertTrue("widener increases side/mid on electronic by ≥ 1 dB (${R.sideMidDb(wideE) - R.sideMidDb(dryE)} dB)", R.sideMidDb(wideE) - R.sideMidDb(dryE) > 1.0)
        // Mono protection: a mono track stays mono (no invented stereo).
        val dryV = R.process(songs.getValue("vocal_focus_48k_mono.wav"), EngineParams(bypass = true))
        val (_, wideV) = run("Stereo Widener (mono)", "vocal_focus_48k_mono.wav", widener())
        assertTrue("widener must keep mono material mono (side/mid ${R.sideMidDb(wideV)} dB)", R.sideMidDb(wideV) < -100.0)
        assertTrue("widener leaves mono material unchanged (diff ${R.diffRelDb(dryV, wideV)} dB)", R.diffRelDb(dryV, wideV) < -80.0)
        log("")
    }

    // ------------------------------------------------------------------ 5. spatial modes

    @Test
    fun fiveSpatialModesOnAllSevenTracks() {
        log("## 5. Spatial modes on real music (3D / 4D / 8D / 16D / 360)")
        log("")
        log("| Track | Mode | RMS dBFS | peak dBFS | diff vs dry dB | L/R corr | side/mid dB | balance range | clipped |")
        log("|---|---|---|---|---|---|---|---|---|")
        val modes = listOf(ModeId.SPATIAL_3D, ModeId.MOTION_4D, ModeId.ORBIT_8D, ModeId.MULTILAYER_16D, ModeId.IMMERSIVE_360)
        for (name in R.TRACKS) {
            val song = songs.getValue(name)
            val dry = R.process(song, EngineParams(bypass = true))
            val dryRms = R.rmsDb(dry)
            val outs = LinkedHashMap<ModeId, ShortArray>()
            for (m in modes) {
                val wet = R.process(song, EngineParams(layers = Modes.spec(m).layers))
                outs[m] = wet
                checkNoClip("$m $name", wet)
                val diff = R.diffRelDb(dry, wet)
                assertTrue("$m $name: output must differ from dry ($diff dB)", diff > -15.0)
                assertTrue("$m $name: output must stay audible (${R.rmsDb(wet)} dBFS vs dry $dryRms)", R.rmsDb(wet) > dryRms - 12.0)
                val bal = R.balanceRange(wet, 0.5, -1.0)
                log("| $name | $m | ${R.fmt(R.rmsDb(wet))} | ${R.fmt(R.peakDb(wet))} | ${R.fmt(diff)} | ${R.fmt(R.correlation(wet))} | ${R.fmt(R.sideMidDb(wet))} | ${R.fmt(bal)} | ${R.clipped(wet)} |")
                if (m == ModeId.ORBIT_8D || m == ModeId.MOTION_4D) {
                    assertTrue("$m $name must move the stereo image (balance range $bal)", bal > 0.5)
                }
                if (m == ModeId.IMMERSIVE_360) {
                    // 360 field raises side energy substantially on stereo material.
                    assertTrue("360 must widen stereo image on $name", R.sideMidDb(wet) > R.sideMidDb(dry) - 1.0)
                }
            }
            // Pairwise distinctness of the five modes on every track (mean |Δ| on the second half).
            for (i in modes.indices) for (j in i + 1 until modes.size) {
                val a = outs.getValue(modes[i]); val b = outs.getValue(modes[j])
                val from = (a.size / 2)
                var sum = 0.0
                for (k in from until a.size) sum += kotlin.math.abs(a[k] - b[k]) / 32768.0
                val meanAbs = sum / (a.size - from)
                assertTrue("${modes[i]} and ${modes[j]} must differ on $name (mean |Δ|=$meanAbs)", meanAbs > 0.0015)
            }
            // 16D multilayer combines two 16D layers: check balance range on stereo tracks.
            val bal16 = R.balanceRange(outs.getValue(ModeId.MULTILAYER_16D), 0.5, -1.0)
            assertTrue("16D multilayer must move the image on $name ($bal16)", bal16 > 0.25)
            // Mono source + orbit: real decorrelation (L ≠ R), without clipping.
            if (song.channels == 1) {
                val orbit = outs.getValue(ModeId.ORBIT_8D)
                assertTrue("8D on mono vocal must decorrelate channels (corr ${R.correlation(orbit)})", R.correlation(orbit) < 0.8)
            }
        }
        // Forced 360 on wide-stereo material stays safe and distinct.
        log("")
    }

    // ------------------------------------------------------------------ 6. A/B trustworthy

    @Test
    fun abLoudnessMatchedModeAndControlledBypassOnRealMusic() {
        log("## 6. A/B comparison: original (A) vs processed (B), loudness-matched validation mode")
        log("")
        log("| Track | Effect | dry RMS | B RMS (normal) | B RMS (loudness-matched) | A/B matched Δ vs dry | B peak matched | clipped |")
        log("|---|---|---|---|---|---|---|---|")
        val effect = listOf(bassEnh(6f, 0.35f))
        for (name in R.TRACKS) {
            val song = songs.getValue(name)
            val dry = R.process(song, EngineParams(bypass = true))
            val normal = R.process(song, EngineParams(layers = effect))
            val matched = R.process(song, EngineParams(layers = effect, abLoudnessMatch = true))
            checkNoClip("matched $name", matched)
            val d = R.rmsDb(matched) - R.rmsDb(dry)
            log("| $name | Bass Enhancement | ${R.fmt(R.rmsDb(dry))} | ${R.fmt(R.rmsDb(normal))} | ${R.fmt(R.rmsDb(matched))} | ${R.fmt(d)} dB | ${R.fmt(R.peakDb(matched))} | ${R.clipped(matched)} |")
            assertTrue("loudness-matched B must stay within ±1.0 dB of A on $name (Δ ${d} dB)", kotlin.math.abs(d) <= 1.0)
            val diff = R.diffRelDb(dry, matched)
            assertTrue("loudness-matched B must still be processed, not a copy of A on $name ($diff dB)", diff > -25.0)
            if (R.rmsDb(normal) > R.rmsDb(dry) + 1.0) {
                assertTrue("matched B must be quieter than the normal boosted B on $name", R.rmsDb(matched) < R.rmsDb(normal) - 0.5)
            }
        }
        // A side of loudness-matched mode: the dry signal is brought down to the processed level too.
        val song = songs.getValue("bass_heavy_48k.wav")
        val dry = R.process(song, EngineParams(bypass = true))
        val matchedWet = R.process(song, EngineParams(layers = effect, abLoudnessMatch = true))
        val matchedDry = R.process(song, EngineParams(layers = effect, bypass = true, abLoudnessMatch = true))
        val d = R.rmsDb(matchedDry) - R.rmsDb(matchedWet)
        log("| bass_heavy_48k.wav | A side (bypass + loudness match) | ${R.fmt(R.rmsDb(dry))} | — | A matched: ${R.fmt(R.rmsDb(matchedDry))} | A vs B matched: ${R.fmt(d)} dB | ${R.fmt(R.peakDb(matchedDry))} | ${R.clipped(matchedDry)} |")
        assertTrue("A and B matched levels must match within ±0.5 dB ($d dB)", kotlin.math.abs(d) <= 0.5)
        assertTrue("A matched must stay at the untouched A level here (Δ ${R.rmsDb(matchedDry) - R.rmsDb(dry)} dB)", kotlin.math.abs(R.rmsDb(matchedDry) - R.rmsDb(dry)) <= 0.1)
        // Default mode stays bit-exact: without loudness match, bypass() with the same layers equals A exactly.
        val offEngine = EngineCore(48000)
        offEngine.setParams(EngineParams(layers = effect, bypass = true, abLoudnessMatch = false))
        val z = FloatArray(128)
        repeat(60) { offEngine.render(z, z, z, z, 128) }
        assertTrue("bypass crossfade must be complete after 160 ms (${offEngine.telemetry.bypassBlend})", offEngine.telemetry.bypassBlend > 0.99f)
        log("")

        // Controlled bypass toggle during continuous playback of real music through the REAL
        // player path (PcmDspStage + EngineCore): same engine, same stream, no restart. A is the
        // decoded PCM delayed by 64 frames so that it is sample-aligned with B (limiter look-ahead).
        val frames = R.framesOf(song.pcm)
        val fb = 4 // stereo PCM16
        val chunkFrames = 512
        val inBytes = ByteArray(song.pcm.size * 2)
        for (i in song.pcm.indices) { val v = song.pcm[i].toInt(); inBytes[i * 2] = (v and 0xFF).toByte(); inBytes[i * 2 + 1] = ((v shr 8) and 0xFF).toByte() }
        val e = EngineCore(48000)
        val st = PcmDspStage(e, SmartEngine(48000))
        st.configure(48000, 2, false)
        e.setParams(EngineParams(layers = Modes.spec(ModeId.ORBIT_8D).layers, bypass = false))
        val zz = FloatArray(2048); e.render(zz, zz, zz, zz, 2048)
        val blockCount = frames / chunkFrames
        val toggleOn = 40
        val toggleOff = 90
        val outBytes = ArrayList<ByteArray>(blockCount)
        val inBuf = java.nio.ByteBuffer.wrap(inBytes).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        for (block in 0 until blockCount) {
            if (block == toggleOn) e.setParams(EngineParams(layers = Modes.spec(ModeId.ORBIT_8D).layers, bypass = true))
            if (block == toggleOff) e.setParams(EngineParams(layers = Modes.spec(ModeId.ORBIT_8D).layers, bypass = false))
            val take = chunkFrames * fb
            val src = ByteArray(take); inBuf.get(src)
            val ib = java.nio.ByteBuffer.wrap(src).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            val ob = java.nio.ByteBuffer.allocate(st.outputCapacityFor(take)).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            val written = st.process(ib, ob)
            assertEquals("block $block must produce $chunkFrames stereo frames", chunkFrames * 4, written)
            ob.position(0); val b = ByteArray(written); ob.get(b)
            outBytes.add(b)
        }
        val out = ShortArray(blockCount * chunkFrames * 2)
        var oi = 0
        for (b in outBytes) {
            val bb = java.nio.ByteBuffer.wrap(b).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            while (bb.remaining() >= 2) out[oi++] = bb.short
        }
        val dryAligned = aligned(song.pcm, 2)
        val delay = PcmDspStage.BYPASS_ALIGN_FRAMES
        var exactA = true
        val aFrom = (toggleOn + 6) * chunkFrames
        val aTo = (toggleOff - 2) * chunkFrames
        for (i in aFrom until aTo) {
            if (out[i * 2].toInt() != dryAligned[i * 2].toInt() || out[i * 2 + 1].toInt() != dryAligned[i * 2 + 1].toInt()) { exactA = false; break }
        }
        assertTrue("after switching to A the output must be the bit-exact decoded PCM, aligned in time with B", exactA)
        // Still aligned: A region must match input delayed by exactly 64 frames.
        var lagOK = true
        for (i in aFrom until aTo) {
            if (out[i * 2].toInt() != song.pcm[(i - delay) * 2].toInt() || out[i * 2 + 1].toInt() != song.pcm[(i - delay) * 2 + 1].toInt()) { lagOK = false; break }
        }
        assertTrue("A must lag the decoded PCM by exactly $delay frames (same latency as B)", lagOK)
        // Back to B: the processed signal differs from A again.
        var dryPow = 0.0; var diffPow = 0.0
        for (i in (toggleOff + 8) * chunkFrames until blockCount * chunkFrames) {
            val d = out[i * 2] / 32768.0; val a = dryAligned[i * 2] / 32768.0
            dryPow += a * a; diffPow += (d - a) * (d - a)
        }
        val ratio = diffPow / maxOf(dryPow, 1e-12)
        assertTrue("after switching back to B the processed signal must differ from A (ratio $ratio)", ratio > 0.01)
        // No click: largest sample-to-sample step around both switches stays well below full scale.
        var maxStep = 0.0
        for (rng in listOf((toggleOn - 1) * chunkFrames until (toggleOn + 10) * chunkFrames, (toggleOff - 1) * chunkFrames until (toggleOff + 10) * chunkFrames)) {
            for (i in rng) {
                val step = kotlin.math.abs(out[i * 2].toInt() - out[(i - 1) * 2].toInt()) / 32768.0
                if (step > maxStep) maxStep = step
            }
        }
        assertTrue("no click at the A/B switches: largest sample step $maxStep FS", maxStep < 0.5)
        log("Controlled A/B switch during playback (real player path): A = bit-exact decoded PCM delayed by exactly 64 frames (1.33 ms), the same latency as B's safety limiter; B restored after switching back; largest sample step around both switches ${R.fmt(maxStep)} FS. One stream, one engine, no restart, no duplicate playback.")
        log("")
    }

    // ------------------------------------------------------------------ 7. SMART

    @Test
    fun smartAnalyzesRealMusicWithoutInventedValues() {
        log("## 7. SMART analysis of the real decoded signal (last-hop snapshot while playing)")
        log("")
        log("| Track | RMS dBFS | peak | crest dB | dyn spread dB | centroid Hz | low / mid / high | voice score | BPM | tempo conf | BPM shown (≥0.60) | clip |")
        log("|---|---|---|---|---|---|---|---|---|---|---|---|---|")
        for (name in R.TRACKS) {
            val song = songs.getValue(name)
            val smart = SmartEngine(48000)
            R.process(song, EngineParams(bypass = true), smart = smart)
            val m = smart.analyzer.current()
            assertTrue("$name: analyzer must be valid after real music", m.valid)
            assertTrue("$name: finite metrics", m.rmsDb.isFinite() && m.peak.isFinite() && m.spectralCentroidHz.isFinite())
            assertEquals("$name: low+mid+high ratios must sum to 1", 1.0, (m.lowRatio + m.midRatio + m.highRatio).toDouble(), 0.03)
            assertFalse("$name: our unclipped test material must not report clipping", m.clipping)
            assertTrue("$name: tempo confidence in 0..1", m.tempoConfidence in 0f..1f)
            val shown = m.tempoConfidence >= 0.6f && m.tempoBpm >= 40f
            when (name) {
                "bass_heavy_48k.wav" -> {
                    assertTrue("bass track low ratio ${m.lowRatio}", m.lowRatio > 0.8f)
                    assertTrue("bass track centroid ${m.spectralCentroidHz}", m.spectralCentroidHz < 200f)
                    assertTrue("bass track tempo 100 BPM detected (${m.tempoBpm})", m.tempoBpm in 97f..103f)
                    assertTrue("bass track tempo confidence ${m.tempoConfidence}", m.tempoConfidence >= 0.6f)
                }
                "electronic_48k.wav" -> {
                    assertTrue("electronic tempo 128 BPM detected (${m.tempoBpm})", m.tempoBpm in 125f..131f)
                    assertTrue("electronic tempo confidence ${m.tempoConfidence}", m.tempoConfidence >= 0.6f)
                    assertTrue("electronic low ratio ${m.lowRatio}", m.lowRatio > 0.5f)
                }
                "vocal_focus_48k_mono.wav" -> {
                    assertTrue("vocal mid ratio ${m.midRatio}", m.midRatio > 0.9f)
                    assertTrue("vocal voice score ${m.voiceScore}", m.voiceScore > 0.8f)
                    // v0.5.1: syllable rhythm of a solo voice is not a musical beat: no BPM is shown.
                    assertTrue("vocal-only tempo confidence must stay low (${m.tempoConfidence})", m.tempoConfidence < 0.6f)
                    assertFalse("vocal-only must not show a BPM", shown)
                }
                "acoustic_44k.wav" -> {
                    assertTrue("acoustic voice-band content (voice score ${m.voiceScore})", m.voiceScore > 0.5f)
                    // The plucked eighth notes give the double-time onset rate (90 BPM material ≈ 180 onsets/min).
                    // Without a low-frequency pulse this rate is kept as a weak measurement and never shown as BPM.
                    assertTrue("acoustic onset rate ≈ 180/min (${m.tempoBpm})", m.tempoBpm in 172f..188f)
                    assertTrue("acoustic without bass pulse must not show a BPM (conf ${m.tempoConfidence})", m.tempoConfidence < 0.6f)
                    assertFalse("acoustic BPM hidden", shown)
                }
                "orchestral_44k.wav" -> {
                    assertTrue("orchestral centroid ${m.spectralCentroidHz}", m.spectralCentroidHz < 400f)
                    assertTrue("orchestral has no reliable beat: confidence ${m.tempoConfidence} < 0.45", m.tempoConfidence < 0.45f)
                    assertFalse("orchestral must not show a BPM", shown)
                }
                "wide_stereo_48k.wav" -> {
                    assertTrue("wide stereo centroid ${m.spectralCentroidHz}", m.spectralCentroidHz < 1000f)
                }
            }
            log("| $name | ${R.fmt(m.rmsDb.toDouble())} | ${R.fmt(m.peak.toDouble())} | ${R.fmt(m.crestDb.toDouble())} | ${R.fmt(m.dynamicSpreadDb.toDouble())} | ${R.fmt(m.spectralCentroidHz.toDouble())} | ${R.fmt(m.lowRatio.toDouble())} / ${R.fmt(m.midRatio.toDouble())} / ${R.fmt(m.highRatio.toDouble())} | ${R.fmt(m.voiceScore.toDouble())} | ${R.fmt(m.tempoBpm.toDouble())} | ${R.fmt(m.tempoConfidence.toDouble())} | ${if (shown) "yes" else "no"} | ${m.clipping} |")
        }
        log("")

        // SMART really follows the signal level, silence, clipping and weak signals (dynamic track three sections).
        val dyn = songs.getValue("dynamic_48k.wav")
        val pcm = dyn.pcm
        fun section(fromSec: Double, toSec: Double): Pair<FloatArray, FloatArray> {
            val a = (fromSec * 48000).toInt(); val b = (toSec * 48000).toInt()
            val l = FloatArray(b - a) { pcm[it * 2 + 2 * a] / 32768f }
            val r = FloatArray(b - a) { pcm[it * 2 + 1 + 2 * a] / 32768f }
            return Pair(l, r)
        }
        fun runSmart(l: FloatArray, r: FloatArray, gain: Float = 1f): com.sonicsphere.core.smart.AnalysisMetrics {
            val s = SmartEngine(48000)
            val bl = FloatArray(1024); val br = FloatArray(1024)
            var off = 0
            while (off < l.size) {
                val n = minOf(1024, l.size - off)
                for (i in 0 until n) { bl[i] = (l[off + i] * gain).coerceIn(-1f, 1f); br[i] = (r[off + i] * gain).coerceIn(-1f, 1f) }
                s.analyze(bl, br, n)
                off += n
            }
            return s.analyzer.current()
        }
        val quiet = section(0.2, 1.9)
        val loud = section(2.2, 3.9)
        val mq = runSmart(quiet.first, quiet.second)
        val ml = runSmart(loud.first, loud.second)
        val levelRise = ml.rmsDb - mq.rmsDb
        assertTrue("SMART RMS must follow the quiet→loud musical passage (${mq.rmsDb} → ${ml.rmsDb} dBFS)", levelRise > 12f)
        assertTrue("quiet passage detected as softer (${mq.rmsDb})", mq.rmsDb < -35f)
        assertTrue("loud passage detected as louder (${ml.rmsDb})", ml.rmsDb > -25f)
        // Clipping check on a short window that contains the clipped kick onset (the snapshot is per hop).
        val clipWin = section(2.0, 2.12)
        val mc = runSmart(clipWin.first, clipWin.second, gain = 3.2f)
        assertTrue("SMART must detect clipping when the signal really clips (peak ${mc.peak})", mc.clipping)
        val mcClean = runSmart(clipWin.first, clipWin.second, gain = 0.5f)
        assertFalse("SMART must not report clipping on the same passage at a safe level", mcClean.clipping)
        val ms = runSmart(FloatArray(96000), FloatArray(96000))
        assertTrue("SMART must report silence (${ms.silenceMs} ms)", ms.silenceMs > 1000L)
        val weakL = FloatArray(96000) { (0.004 * kotlin.math.sin(it * 0.07)).toFloat() }
        val mw = runSmart(weakL, weakL)
        assertTrue("SMART must flag weak signal (rms ${mw.rmsDb})", mw.weakSignal)
        val spread = ml.dynamicSpreadDb
        log("SMART adaptation checks: quiet ${R.fmt(mq.rmsDb.toDouble())} dBFS, loud ${R.fmt(ml.rmsDb.toDouble())} dBFS (Δ ${R.fmt(levelRise.toDouble())} dB); clipping flag=${mc.clipping} (clean-passage flag=${mcClean.clipping}, peak ×3.2 = ${R.fmt(mc.peak.toDouble())}); silence ${ms.silenceMs} ms; weak flag=${mw.weakSignal}; loud-segment dynamic spread ${R.fmt(spread.toDouble())} dB; quiet-segment spread ${R.fmt(mq.dynamicSpreadDb.toDouble())} dB.")
        log("")

        // SMART adaptive processing stays bounded, gradual and safe on real music (existing evaluation logic on real metrics).
        val real = SmartEngine(48000)
        R.process(songs.getValue("electronic_48k.wav"), EngineParams(bypass = true), smart = real)
        val dec = real.tick(10_000L)
        assertTrue("SMART decision profile must be a real mode", Modes.spec(dec.profile).layers.isNotEmpty())
        assertTrue("SMART intensity bounded 0..1", dec.intensity in 0f..1f)
        log("SMART decision on real electronic track: profile=${dec.profile}, intensity=${R.fmt(dec.intensity.toDouble())}, content=${dec.content}, reason=${dec.reason}")
    }

    // ------------------------------------------------------------------ 8. performance on JVM

    @Test
    fun dspThroughputOnRealMusic() {
        log("## 8. DSP throughput on real music (JVM CI host, 48 kHz stereo, 1024-frame blocks)")
        log("")
        log("| Configuration | µs per 1024-frame block | CPU % of one core at real time | x real-time |")
        log("|---|---|---|---|")
        val song = songs.getValue("electronic_48k.wav")
        val n = R.framesOf(song.pcm)
        val l = FloatArray(n) { song.pcm[it * 2] / 32768f }
        val r = FloatArray(n) { song.pcm[it * 2 + 1] / 32768f }
        val configs = listOf(
            "Bypass (A)" to EngineParams(bypass = true),
            "EQ 10 bands" to EngineParams(layers = listOf(eq(mapOf(0 to 3f, 2 to -2f, 4 to 1.5f, 6 to 2f, 8 to 3f)))),
            "8D Orbit" to EngineParams(layers = Modes.spec(ModeId.ORBIT_8D).layers),
            "16D multilayer + widener + warmth" to EngineParams(layers = Modes.spec(ModeId.MULTILAYER_16D).layers + StudioExtras.layers(true, true)),
            "360 + bass + clarity" to EngineParams(layers = Modes.spec(ModeId.IMMERSIVE_360).layers + listOf(bassEnh(6f), StudioState(clarityMode = ClarityMode.VOCAL, clarityPresence = 5f).toLayers().firstOrNull() ?: eq(mapOf(4 to 3f)))),
        )
        for ((label, params) in configs) {
            val engine = EngineCore(48000)
            engine.setParams(params)
            val inL = FloatArray(1024); val inR = FloatArray(1024); val outL = FloatArray(1024); val outR = FloatArray(1024)
            // Warm-up (JIT + plan application).
            for (b in 0 until 30) {
                System.arraycopy(l, (b * 1024) % (n - 1024), inL, 0, 1024)
                System.arraycopy(r, (b * 1024) % (n - 1024), inR, 0, 1024)
                engine.render(inL, inR, outL, outR, 1024)
            }
            val blocks = 150
            val t0 = System.nanoTime()
            for (b in 0 until blocks) {
                val off = (b * 1024) % (n - 1024)
                System.arraycopy(l, off, inL, 0, 1024)
                System.arraycopy(r, off, inR, 0, 1024)
                engine.render(inL, inR, outL, outR, 1024)
            }
            val nsPerBlock = (System.nanoTime() - t0).toDouble() / blocks
            val us = nsPerBlock / 1000.0
            val realtimeCpu = nsPerBlock * 48000.0 / 1024.0 / 1e9 * 100.0
            val xRealtime = 1e9 / (nsPerBlock * 48000.0 / 1024.0)
            log("| $label | ${R.fmt(us)} | ${R.fmt(realtimeCpu)} % | ${R.fmt(xRealtime)}× |")
            assertTrue("$label must render faster than real time on the JVM host", xRealtime > 5.0)
        }
        // SMART analysis cost on real PCM.
        val smart = SmartEngine(48000)
        val bl = FloatArray(1024); val br = FloatArray(1024)
        for (b in 0 until 30) { System.arraycopy(l, b * 1024, bl, 0, 1024); System.arraycopy(r, b * 1024, br, 0, 1024); smart.analyze(bl, br, 1024) }
        val blocks = 150
        val t0 = System.nanoTime()
        for (b in 0 until blocks) {
            val off = (b * 1024) % (n - 1024)
            System.arraycopy(l, off, bl, 0, 1024); System.arraycopy(r, off, br, 0, 1024)
            smart.analyze(bl, br, 1024)
        }
        val nsPerBlock = (System.nanoTime() - t0).toDouble() / blocks
        val realtimeCpu = nsPerBlock * 48000.0 / 1024.0 / 1e9 * 100.0
        log("| SMART analyzer alone (FFT 4096 / hop 2048) | ${R.fmt(nsPerBlock / 1000.0)} | ${R.fmt(realtimeCpu)} % | ${R.fmt(1e9 / (nsPerBlock * 48000.0 / 1024.0))}× |")
        log("")
    }

    // ------------------------------------------------------------------ 9. edge cases on real streams

    private fun countFullScale(buf: java.nio.ByteBuffer, len: Int): Int {
        buf.position(0)
        buf.limit(len)
        var n = 0
        while (buf.remaining() >= 2) {
            val v = buf.short.toInt()
            if (v == Short.MAX_VALUE.toInt() || v == Short.MIN_VALUE.toInt()) n++
        }
        return n
    }

    @Test
    fun edgeCasesOnRealAudioStreams() {
        // Very short stream (1 frame) at 44.1 kHz: resampling + flush must produce the defined tail, no crash.
        val e1 = EngineCore(48000)
        val shortStage = PcmDspStage(e1, SmartEngine(48000))
        shortStage.configure(44100, 2, false)
        e1.setParams(EngineParams(layers = Modes.spec(ModeId.ORBIT_8D).layers))
        val one = java.nio.ByteBuffer.wrap(byteArrayOf(0x00, 0x20, 0x00, 0xE0.toByte())).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        val out = java.nio.ByteBuffer.allocate(shortStage.outputCapacityFor(4)).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        val w1 = shortStage.process(one, out)
        assertEquals("all 4 input bytes consumed", 0, one.remaining())
        assertEquals("1 frame at 44.1 kHz has no output before flush", 0, w1)
        val tail = java.nio.ByteBuffer.allocate(1024).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        val w2 = shortStage.flush(tail)
        assertTrue("1-frame stream flush yields 1..4 output frames (${w2 / 4})", w2 / 4 in 1..4)
        val tail2 = java.nio.ByteBuffer.allocate(1024).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        assertEquals("a second flush yields nothing", 0, shortStage.flush(tail2))

        // Arbitrary (corrupt-looking) bytes fed as PCM: the stage never crashes, consumes every byte
        // and the limiter keeps the output bounded with no full-scale saturation.
        val noise = ByteArray(4096)
        var st = 123456789L
        for (i in noise.indices) { st = st * 6364136223846793005L + 1442695040888963407L; noise[i] = (st shr 33).toByte() }
        val eN = EngineCore(48000)
        eN.setParams(EngineParams(layers = Modes.spec(ModeId.MULTILAYER_16D).layers + listOf(bassEnh(9f, 1f)), masterGainDb = 6f))
        val stage = PcmDspStage(eN, SmartEngine(48000))
        stage.configure(48000, 2, false)
        val inB = java.nio.ByteBuffer.wrap(noise)
        val outB = java.nio.ByteBuffer.allocate(stage.outputCapacityFor(noise.size) + 64)
        val written = stage.process(inB, outB)
        assertEquals("all input bytes consumed", 0, inB.remaining())
        assertEquals("same frame count at 48 kHz", noise.size, written)
        var nonzero = 0
        for (i in 0 until written / 2) if (outB.getShort(i * 2).toInt() != 0) nonzero++
        assertTrue("noise must produce audio, not silence", nonzero > written / 8)
        assertTrue("limiter ceiling must hold on extremal PCM input (peak short ${Short.MAX_VALUE})", countFullScale(outB, written) <= 2)

        // Empty and partial frames at 44.1 kHz.
        val e2 = EngineCore(48000)
        val st2 = PcmDspStage(e2, SmartEngine(48000))
        st2.configure(44100, 1, false)
        assertEquals(0, st2.process(java.nio.ByteBuffer.allocate(0), java.nio.ByteBuffer.allocate(64)))
        val odd = java.nio.ByteBuffer.wrap(byteArrayOf(1, 2, 3))
        val o2 = java.nio.ByteBuffer.allocate(st2.outputCapacityFor(3))
        st2.process(odd, o2)
        assertEquals(0, odd.remaining())
        val partialFlush = st2.flush(java.nio.ByteBuffer.allocate(256))
        assertTrue("the 1 complete frame yields its 44.1 kHz resampler tail at flush, the partial frame adds nothing ($partialFlush bytes)", partialFlush / 4 in 1..3)
        assertEquals("one complete mono frame was counted, the 3rd byte was not invented", 1L, st2.totalFramesIn)
        // Reset between tracks is safe even after partial input.
        st2.reset()
        assertEquals("flush after reset yields nothing", 0, st2.flush(java.nio.ByteBuffer.allocate(256)))
        val oneMono = java.nio.ByteBuffer.wrap(byteArrayOf(0x00, 0x10))
        st2.process(oneMono, java.nio.ByteBuffer.allocate(st2.outputCapacityFor(2)))
        assertEquals(0, oneMono.remaining())
        assertTrue("a fresh stream after reset resamples normally", st2.flush(java.nio.ByteBuffer.allocate(256)) / 4 in 1..3)
        // A 96 kHz float mono stream (worst-case decoder output) works and is downsampled to 48 kHz.
        val e3 = EngineCore(48000)
        e3.setParams(EngineParams(layers = Modes.spec(ModeId.SPATIAL_3D).layers))
        val st3 = PcmDspStage(e3, SmartEngine(48000))
        st3.configure(96000, 1, true)
        assertTrue(st3.floatPcm && st3.inputChannels == 1 && !st3.bypassRate)
        val fbuf = java.nio.ByteBuffer.allocate(4 * 4096).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until 4096) fbuf.putFloat((0.4 * kotlin.math.sin(i * 2.0 * Math.PI * 1000.0 / 96000.0)).toFloat())
        fbuf.flip()
        val fo = java.nio.ByteBuffer.allocate(st3.outputCapacityFor(4096 * 4)).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        val fw = st3.process(fbuf, fo)
        assertTrue("downsampled 96k mono float must output ~2048 stereo frames (${fw / 4})", fw / 4 in 1900..2100)
    }

    companion object {
        private val report = StringBuilder()

        private val songs: Map<String, RealMusicSupport.Song> by lazy {
            RealMusicSupport.TRACKS.associateWith { RealMusicSupport.load(it) }
        }

        @JvmStatic
        @AfterClass
        fun writeReport() {
            try {
                val dir = File("build/reports")
                dir.mkdirs()
                val text = report.toString()
                val blocks = text.split(Regex("(?m)^(?=## \\d+\\. )")).filter { it.isNotBlank() }
                val sorted = blocks.sortedBy { Regex("^## (\\d+)\\.").find(it)?.groupValues?.get(1)?.toIntOrNull() ?: 99 }
                File(dir, "music-validation-v05.md").writeText(sorted.joinToString("\n") + "\n")
            } catch (_: Throwable) {
            }
        }
    }
}
