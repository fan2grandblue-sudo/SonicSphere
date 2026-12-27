package com.sonicsphere.core.dsp

import com.sonicsphere.core.engine.EngineCore
import com.sonicsphere.core.engine.EngineParams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/** v0.7.2 loudness normalisation: EBU R128 analysis, modes, peaks, seeds and persistence. */
class LoudnessNormalizationTest {

    private val sr = 48000

    private fun sine(freq: Float, peak: Float, seconds: Float, phase: Double = 0.0): FloatArray {
        val n = (sr * seconds).roundToInt()
        return FloatArray(n) { (peak * sin(2.0 * PI * freq * it / sr + phase)).toFloat() }
    }

    private fun measure(peak: Float, seconds: Float = 4f, freq: Float = 1000f): Float {
        val l = sine(freq, peak, seconds)
        val r = l.copyOf()
        val n = LoudnessNormalizer(sr)
        n.configure(LoudnessSettings(mode = LoudnessMode.TRACK))
        var pos = 0
        while (pos < l.size) {
            val bn = minOf(2048, l.size - pos)
            n.process(l.copyOfRange(pos, pos + bn), r.copyOfRange(pos, pos + bn), bn)
            pos += bn
        }
        return n.integratedLufs
    }

    @Test
    fun integratedLoudnessFollowsProgrammeLevel() {
        val loud = measure(0.5f)
        val quiet = measure(0.05f)
        assertTrue("loud must be measured ($loud)", loud.isFinite())
        assertTrue("quiet must be measured ($quiet)", quiet.isFinite())
        assertEquals("20 dB level difference must give ~20 LU difference", 20f, loud - quiet, 1.0f)
        // 1 kHz stereo sine, both channels: -0.691 + 10log10(2 * peak² / 2) ≈ peak level − 0.69 LUFS.
        assertEquals(-6.7f, loud, 1.2f)
    }

    @Test
    fun gatingIgnoresSilence() {
        val pure = measure(0.1f, seconds = 4f)
        // 4 s of silence followed by 4 s of the same tone: gated loudness must ignore the silence.
        val tone = sine(1000f, 0.1f, 4f)
        val l = FloatArray(tone.size * 2)
        System.arraycopy(tone, 0, l, tone.size, tone.size)
        val r = l.copyOf()
        val n = LoudnessNormalizer(sr)
        n.configure(LoudnessSettings(mode = LoudnessMode.TRACK))
        var pos = 0
        while (pos < l.size) {
            val bn = minOf(2048, l.size - pos)
            n.process(l.copyOfRange(pos, pos + bn), r.copyOfRange(pos, pos + bn), bn)
            pos += bn
        }
        assertEquals("gated loudness must equal the tone-only loudness", pure, n.integratedLufs, 0.8f)
    }

    @Test
    fun truePeakDetectsInterSamplePeak() {
        // fs/4 sine with 45° phase: every sample is ±0.707·A while the real peak is A.
        val a = 0.8f
        val n = LoudnessNormalizer(sr)
        n.configure(LoudnessSettings(mode = LoudnessMode.TRACK, peakProtection = true))
        val l = sine(sr / 4f, a, 0.2f, phase = PI / 4.0)
        val r = l.copyOf()
        var pos = 0
        while (pos < l.size) {
            val bn = minOf(1024, l.size - pos)
            n.process(l.copyOfRange(pos, pos + bn), r.copyOfRange(pos, pos + bn), bn)
            pos += bn
        }
        assertTrue("sample peak should be ~0.566", abs(n.samplePeakLinear - 0.566f) < 0.03f)
        assertTrue("true peak must exceed sample peak (${n.truePeakLinear})", n.truePeakLinear > n.samplePeakLinear + 0.05f)
        assertTrue("true peak must stay close to 0.8 (${n.truePeakLinear})", n.truePeakLinear <= 0.95f)
    }

    @Test
    fun offModeNeverAppliesGain() {
        val n = LoudnessNormalizer(sr)
        n.configure(LoudnessSettings(mode = LoudnessMode.OFF, targetLufs = -10f))
        val l = sine(1000f, 0.1f, 2f)
        n.process(l, l.copyOf(), l.size)
        assertEquals(0f, n.targetGainDb, 1e-6f)
        assertEquals(1f, n.gainLinear, 1e-6f)
        assertEquals("", n.sourceLabel)
    }

    @Test
    fun trackModeBoostsQuietTrackAndCutsLoudTrack() {
        val quiet = LoudnessNormalizer(sr)
        quiet.configure(LoudnessSettings(mode = LoudnessMode.TRACK, targetLufs = -16f))
        val q = sine(1000f, 0.05f, 3f)
        quiet.process(q, q.copyOf(), q.size)
        assertTrue("quiet track must be boosted (${quiet.targetGainDb} dB)", quiet.targetGainDb > 4f)
        assertEquals(LoudnessMode.TRACK, quiet.mode)
        assertEquals("measured", quiet.sourceLabel)

        val loud = LoudnessNormalizer(sr)
        loud.configure(LoudnessSettings(mode = LoudnessMode.TRACK, targetLufs = -20f))
        val s = sine(1000f, 0.8f, 3f)
        loud.process(s, s.copyOf(), s.size)
        assertTrue("loud track must be cut (${loud.targetGainDb} dB)", loud.targetGainDb < -2f)
        // Cut is not limited by the peak ceiling; boost is.
        assertEquals(-LoudnessSettings.DEFAULT_MAX_CUT_DB, loud.targetGainDb, 0.01f)
    }

    @Test
    fun peakProtectionCapsBoostUnderCeiling() {
        // A quiet track with a very high crest factor: the peak ceiling limits the boost.
        val n = LoudnessNormalizer(sr)
        n.configure(LoudnessSettings(mode = LoudnessMode.TRACK, targetLufs = -12f, peakProtection = true))
        val l = FloatArray(sr * 3)
        for (i in l.indices) l[i] = (0.8f * sin(2.0 * PI * 40.0 * i / sr)).toFloat()
        n.process(l, l.copyOf(), l.size)
        val peak = maxOf(n.truePeakLinear, n.samplePeakLinear)
        assertTrue("boost must be capped by peak protection", n.targetGainDb <= 20f * kotlin.math.log10(LoudnessSettings.PEAK_CEILING / peak) + 0.05f)
        assertTrue("capped gain must stay below max boost", n.targetGainDb < LoudnessSettings.DEFAULT_MAX_BOOST_DB)
    }

    @Test
    fun smartModeAdaptsFromShortTermLevel() {
        val n = LoudnessNormalizer(sr)
        n.configure(LoudnessSettings(mode = LoudnessMode.SMART, targetLufs = -16f))
        val l = sine(1000f, 0.05f, 4f)
        var pos = 0
        var firstGain = 0f
        while (pos < l.size) {
            val bn = minOf(2048, l.size - pos)
            n.process(l.copyOfRange(pos, pos + bn), l.copyOfRange(pos, pos + bn), bn)
            if (firstGain == 0f && n.measuredSubBlocks >= 10) firstGain = n.targetGainDb
            pos += bn
        }
        assertTrue("SMART must raise a quiet track (${n.targetGainDb} dB)", n.targetGainDb > 2f)
        assertTrue("SMART must use short-term analysis", n.measuredSubBlocks >= 10)
        assertTrue("SMART must not jump at t=0", firstGain == 0f || abs(firstGain) <= abs(n.targetGainDb) + 0.01f)
    }

    @Test
    fun intensityAndTargetAffectGain() {
        val n = LoudnessNormalizer(sr)
        n.configure(LoudnessSettings(mode = LoudnessMode.TRACK, targetLufs = -16f, intensity = 1f))
        n.reset(seedLufs = -22f, seedPeakLinear = 0.2f, seedLabel = "metadata")
        val full = n.targetGainDb
        assertEquals(6f, full, 0.01f)
        assertNotNull(n.sourceLabel.ifEmpty { null })
        n.configure(LoudnessSettings(mode = LoudnessMode.TRACK, targetLufs = -16f, intensity = 0.5f))
        assertEquals(3f, n.targetGainDb, 0.01f)
        n.configure(LoudnessSettings(mode = LoudnessMode.TRACK, targetLufs = -14f, intensity = 1f))
        assertEquals(8f, n.targetGainDb, 0.01f)
    }

    @Test
    fun invalidSeedAndSettingsAreIgnoredAndSanitized() {
        val n = LoudnessNormalizer(sr)
        n.configure(LoudnessSettings(mode = LoudnessMode.TRACK, targetLufs = Float.NaN, intensity = Float.NaN, maxBoostDb = Float.POSITIVE_INFINITY))
        n.reset(seedLufs = Float.NaN, seedPeakLinear = -5f, seedLabel = "bad")
        assertEquals(LoudnessSettings.DEFAULT_TARGET_LUFS, n.targetLufs, 0.001f)
        assertEquals(1f, n.intensity, 0.001f)
        assertEquals(0f, n.targetGainDb, 0.001f)
        assertEquals("", n.sourceLabel)
        assertFalse(n.integratedLufs.isFinite())
        val clamped = LoudnessSettings(targetLufs = 99f, intensity = 9f, transitionMs = 1, maxBoostDb = 99f, maxCutDb = 99f).sanitized()
        assertEquals(LoudnessSettings.MAX_TARGET_LUFS, clamped.targetLufs, 0.001f)
        assertEquals(1f, clamped.intensity, 0.001f)
        assertEquals(LoudnessSettings.MIN_TRANSITION_MS, clamped.transitionMs)
        assertEquals(LoudnessSettings.MAX_BOOST_LIMIT_DB, clamped.maxBoostDb, 0.001f)
        assertEquals(LoudnessSettings.MAX_CUT_LIMIT_DB, clamped.maxCutDb, 0.001f)
    }

    @Test
    fun metadataSeedIsUsedBeforeEnoughMeasurementAndReplacedAfter() {
        val n = LoudnessNormalizer(sr)
        n.configure(LoudnessSettings(mode = LoudnessMode.TRACK, targetLufs = -16f))
        n.reset(seedLufs = -20f, seedPeakLinear = 0.3f, seedLabel = "metadata")
        assertEquals(4f, n.targetGainDb, 0.01f)
        assertEquals("metadata", n.sourceLabel)
        // A tiny buffer (< 400 ms blocks) must not replace the seed yet.
        val tiny = FloatArray(1000) { 0.05f }
        n.process(tiny, tiny, tiny.size)
        assertEquals("metadata", n.sourceLabel)
        assertEquals(4f, n.targetGainDb, 0.01f)
        // After 2 s of real audio, the live measurement takes over.
        val tone = sine(1000f, 0.05f, 2.2f)
        var pos = 0
        while (pos < tone.size) {
            val bn = minOf(2048, tone.size - pos)
            n.process(tone.copyOfRange(pos, pos + bn), tone.copyOfRange(pos, pos + bn), bn)
            pos += bn
        }
        assertEquals("measured", n.sourceLabel)
        assertTrue(n.measuredBlocks >= LoudnessNormalizer.MIN_BLOCKS_MEASURED)
    }

    @Test
    fun silentAndEmptyBuffersAreSafe() {
        val n = LoudnessNormalizer(sr)
        n.configure(LoudnessSettings(mode = LoudnessMode.SMART))
        val z = FloatArray(4800)
        n.process(z, z, z.size)
        n.process(FloatArray(0), FloatArray(0), 0)
        assertTrue(n.targetGainDb.isFinite())
        assertFalse(n.integratedLufs.isFinite())
    }

    @Test
    fun outputSettingsCodecRoundTripsAndRejectsCorruption() {
        val s = OutputSettings(125, true, LoudnessSettings(LoudnessMode.SMART, -14f, 0.6f, 1500, false, 6f, 9f))
        val json = OutputSettingsCodec.encode(s)
        val decoded = OutputSettingsCodec.decode(json)
        assertEquals(s, decoded)
        assertEquals(1.25f, s.copy(muted = false).volumeGainLinear(), 1e-6f)
        assertEquals(0f, s.copy(muted = true).volumeGainLinear(), 1e-6f)
        assertEquals(-120f, s.copy(muted = true).volumeGainDb(), 0.01f)
        assertNull(OutputSettingsCodec.decode("not json"))
        assertNull(OutputSettingsCodec.decode("{\"format\":\"other\",\"formatVersion\":1}"))
        assertNull(OutputSettingsCodec.decode("{\"format\":\"sonicsphere.output-state\",\"formatVersion\":99}"))
        assertNull(OutputSettingsCodec.decode(null))
        // Out-of-range persisted values are sanitized on decode.
        val sloppy = "{\"format\":\"sonicsphere.output-state\",\"formatVersion\":1,\"volumePercent\":999,\"muted\":false,\"normalization\":{\"mode\":\"TRACK\",\"targetLufs\":-99,\"intensity\":5,\"transitionMs\":1}}"
        val d = OutputSettingsCodec.decode(sloppy)
        assertNotNull(d)
        assertEquals(150, d!!.volumePercent)
        assertEquals(LoudnessSettings.MIN_TARGET_LUFS, d.loudness.targetLufs, 0.001f)
        assertEquals(1f, d.loudness.intensity, 0.001f)
        assertEquals(LoudnessSettings.MIN_TRANSITION_MS, d.loudness.transitionMs)
        assertEquals(LoudnessMode.TRACK, d.loudness.mode)
    }

    @Test
    fun engineAppliesNormalisationGainSmoothlyWithoutClipping() {
        val e = EngineCore(sr)
        e.setParams(EngineParams(bypass = true))
        e.setLoudness(LoudnessSettings(mode = LoudnessMode.TRACK, targetLufs = -16f, transitionMs = 200))
        e.setTrackSeed(lufs = -22f, peakLinear = 0.2f, source = "metadata")
        // 1.5 s lets the 200 ms time constant reach the +6 dB target within 0.3 dB.
        val n = sr * 3 / 2
        // 0.08 peak = about -21.9 LUFS, matching the -22 LUFS seed so the measured target
        // stays +6 dB and the tail check isolates the smoothing and limiter behaviour.
        val inL = sine(1000f, 0.08f, 1.5f)
        val inR = inL.copyOf()
        val outL = FloatArray(n)
        val outR = FloatArray(n)
        val block = 256
        var pos = 0
        var maxStep = 0f
        var prev = 0f
        while (pos < n) {
            val bn = minOf(block, n - pos)
            val bl = FloatArray(bn) { inL[pos + it] }
            val br = FloatArray(bn) { inR[pos + it] }
            val ol = FloatArray(bn); val or = FloatArray(bn)
            e.render(bl, br, ol, or, bn)
            for (i in 0 until bn) {
                outL[pos + i] = ol[i]; outR[pos + i] = or[i]
                if (pos + i > 0) maxStep = maxOf(maxStep, abs(ol[i] - prev))
                prev = ol[i]
            }
            pos += bn
        }
        val settled = e.telemetry.loudnessGainDb
        assertEquals(6f, settled, 0.3f)
        val tailPeak = (n - 4800 until n).maxOf { abs(outL[it]) }
        assertEquals("settled 6 dB boost on 0.08 peak → 0.16", 0.16f, tailPeak, 0.03f)
        assertTrue("gain transition must be smooth (max sample step $maxStep)", maxStep < 0.05f)
        assertTrue(outL.all { it.isFinite() } && outR.all { it.isFinite() })
        assertTrue("output must stay under ceiling", outL.all { abs(it) <= 0.975f })
        assertEquals("measured", e.telemetry.normalizationSource)
    }

    @Test
    fun engineModeToggleAndSeedChangeAreSmoothedMidPlayback() {
        val e = EngineCore(sr)
        e.setParams(EngineParams(bypass = true))
        val block = 256
        val inL = sine(1000f, 0.1f, 0.8f)
        val inR = inL.copyOf()
        fun renderBlocks(count: Int): List<Float> {
            val gains = ArrayList<Float>(count)
            for (b in 0 until count) {
                val base = (b * block) % (inL.size - block)
                val bl = inL.copyOfRange(base, base + block)
                val br = inR.copyOfRange(base, base + block)
                val ol = FloatArray(block); val or = FloatArray(block)
                e.render(bl, br, ol, or, block)
                assertTrue(ol.all { it.isFinite() } && or.all { it.isFinite() })
                assertTrue("output must stay under ceiling", ol.all { abs(it) <= 0.975f })
                gains.add(e.telemetry.loudnessGainDb)
            }
            return gains
        }
        // Start in OFF: unity gain, output bit-exact.
        renderBlocks(40)
        assertEquals(0f, e.telemetry.loudnessGainDb, 0.001f)

        // Turn TRACK on mid-playback with a +6 dB seed: the very first block must not jump.
        e.setLoudness(LoudnessSettings(mode = LoudnessMode.TRACK, targetLufs = -16f, transitionMs = 200))
        e.setTrackSeed(lufs = -22f, peakLinear = 0.2f, source = "metadata")
        val rampUp = renderBlocks(140)
        assertTrue("first block after OFF->TRACK must stay gradual (${rampUp.first()} dB)", rampUp.first() < 1.0f)
        for (i in 1 until rampUp.size) assertTrue("ramp must not jump", rampUp[i] - rampUp[i - 1] < 0.6f)
        assertTrue("gain must reach roughly +6 dB (${rampUp.last()} dB)", rampUp.last() > 5.5f)

        // New track seed mid-playback (-12 LUFS -> about -4 dB cut): smooth, no hard jump.
        e.setTrackSeed(lufs = -12f, peakLinear = 0.8f, source = "metadata")
        val rampDown = renderBlocks(140)
        assertTrue("first block after seed change must stay gradual (${rampDown.first()} dB)", rampDown.first() > 4.0f)
        for (i in 1 until rampDown.size) assertTrue("cut must not jump", rampDown[i - 1] - rampDown[i] < 0.6f)
        assertTrue("cut must converge near -4 dB (${rampDown.last()} dB)", rampDown.last() < -3.5f)
    }
}
