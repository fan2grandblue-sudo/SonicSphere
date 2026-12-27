package com.sonicsphere.core.dsp

import com.sonicsphere.core.engine.EngineCore
import com.sonicsphere.core.engine.EngineParams
import com.sonicsphere.core.modes.ModeId
import com.sonicsphere.core.modes.Modes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** v0.7.2 independent software volume: gain law, >100 % protection, smoothing, mute, independence. */
class VolumeControlTest {

    private val sr = 48000

    private fun sine(peak: Float, freq: Float = 1000f, frames: Int = sr / 2, phase: Double = 0.0): FloatArray =
        FloatArray(frames) { (peak * sin(2.0 * PI * freq * it / sr + phase)).toFloat() }

    private fun render(engine: EngineCore, inL: FloatArray, inR: FloatArray = inL.copyOf()): Pair<FloatArray, FloatArray> {
        val n = inL.size
        val outL = FloatArray(n); val outR = FloatArray(n)
        val block = 256
        var pos = 0
        while (pos < n) {
            val bn = minOf(block, n - pos)
            val bl = inL.copyOfRange(pos, pos + bn); val br = inR.copyOfRange(pos, pos + bn)
            val ol = FloatArray(bn); val or = FloatArray(bn)
            engine.render(bl, br, ol, or, bn)
            System.arraycopy(ol, 0, outL, pos, bn)
            System.arraycopy(or, 0, outR, pos, bn)
            pos += bn
        }
        return Pair(outL, outR)
    }

    private fun settledGain(percent: Int, muted: Boolean = false, bypass: Boolean = true, params: EngineParams = EngineParams(bypass = bypass)): Pair<Float, EngineCore> {
        val e = EngineCore(sr)
        e.setParams(params)
        e.setVolume(percent, muted)
        val amp = 0.1f
        val (l, _) = render(e, sine(amp))
        val tail = (l.size - 4800 until l.size).maxOf { abs(l[it]) }
        val expected = if (muted) 0f else amp * percent / 100f
        return tail / amp to e
    }

    @Test
    fun volumeDownHalvesTheSignal() {
        val (g, e) = settledGain(50)
        assertEquals(0.5f, g, 0.01f)
        assertEquals(-6.02f, e.telemetry.volumeGainDb, 0.15f)
        assertTrue(e.telemetry.bypassThroughLimiter)
    }

    @Test
    fun volumeUpAbove100PercentAmplifiesLinearly() {
        val (g, e) = settledGain(150)
        assertEquals(1.5f, g, 0.015f)
        assertEquals(3.52f, e.telemetry.volumeGainDb, 0.15f)
    }

    @Test
    fun volumeZeroSilencesOutput() {
        val (g, _) = settledGain(0)
        assertEquals(0f, g, 1e-5f)
    }

    @Test
    fun muteSilencesWithoutLosingPercentage() {
        val (g, e) = settledGain(120, muted = true)
        assertEquals(0f, g, 1e-4f)
        assertEquals(-120f, e.telemetry.volumeGainDb, 0.5f)
        // Unmute restores the selected 120 %.
        e.setVolume(120, false)
        val (l, _) = render(e, sine(0.1f))
        val tail = (l.size - 4800 until l.size).maxOf { abs(l[it]) }
        assertEquals(0.12f, tail, 0.01f)
    }

    @Test
    fun boostAbove100PercentNeverClips() {
        val e = EngineCore(sr)
        e.setParams(EngineParams(bypass = false, masterGainDb = 0f, masterIntensity = 1f, sourceLabel = "test"))
        e.setVolume(150, false)
        // 0.9 peak × 1.5 = 1.35 without protection; the limiter must cap the output.
        val (l, r) = render(e, sine(0.9f, freq = 440f))
        val peak = maxOf(l.maxOf { abs(it) }, r.maxOf { abs(it) })
        assertTrue("peak must stay under the 0.97 ceiling ($peak)", peak <= 0.98f)
        assertTrue("limiter must be active for a 1.35 pre-limiter level", e.telemetry.limiterGrDb >= 0f)
        assertTrue(l.all { it.isFinite() } && r.all { it.isFinite() })
    }

    @Test
    fun gainChangesAreSmoothedWithoutClicks() {
        val e = EngineCore(sr)
        e.setParams(EngineParams(bypass = true))
        e.setVolume(20, false)
        val warm = sine(0.1f)
        render(e, warm)
        // Jump from 20 % to 150 %: the 30 ms smoothing must spread the transition over many samples.
        e.setVolume(150, false)
        val (l, _) = render(e, warm)
        val start = maxOf(abs(l[0]), abs(l[1]))
        assertTrue("first sample must not jump to the 150 % level (${abs(l[0])})", abs(l[0]) < 0.03f)
        var maxStep = 0f
        for (i in 1 until 4800) maxStep = maxOf(maxStep, abs(l[i] - l[i - 1]))
        assertTrue("transition must be click-free (max step $maxStep)", maxStep < 0.03f)
        val tail = (l.size - 4800 until l.size).maxOf { abs(l[it]) }
        assertEquals(0.15f, tail, 0.015f)
        assertTrue(start < 0.15f)
    }

    @Test
    fun volumeIsIndependentFromEqAndModes() {
        // Same volume percentage with bypass, 3D Spatial and ORBIT_8D (different EQ/effects).
        val eBypass = EngineCore(sr); eBypass.setParams(EngineParams(bypass = true)); eBypass.setVolume(80, false)
        val eEq = EngineCore(sr); eEq.setParams(Modes.paramsFor(ModeId.SPATIAL_3D)); eEq.setVolume(80, false)
        val eEqFull = EngineCore(sr); eEqFull.setParams(Modes.paramsFor(ModeId.SPATIAL_3D)); eEqFull.setVolume(100, false)
        val n = sr / 2
        val tests = FloatArray(n * 2)
        for (i in tests.indices) tests[i] = (0.1f * sin(2.0 * PI * 1000.0 * i / sr)).toFloat()
        val inL = tests.copyOfRange(0, n); val inR = tests.copyOfRange(n, n * 2)
        val (b, _) = render(eBypass, inL, inR)
        val (w, _) = render(eEq, inL, inR)
        val (wFull, _) = render(eEqFull, inL, inR)
        val tail = n - 4800
        val gainB = (tail until n).maxOf { abs(b[it]) } / 0.1f
        assertEquals("bypass applies the 80 % volume", 0.8f, gainB, 0.01f)
        val peakW = (tail until n).maxOf { abs(w[it]) }
        val peakFull = (tail until n).maxOf { abs(wFull[it]) }
        assertTrue("processed path must carry signal", peakFull > 0.01f)
        // The same spatial mode at 80 % and 100 %: the ratio is exactly the software volume.
        assertEquals("processed path applies the same 80 % volume ratio", 0.8f, peakW / peakFull, 0.015f)
    }

    @Test
    fun volumeWorksWhenEffectsAndNormalisationAreBothOff() {
        // Default settings (volume 100 %, normalisation OFF) keep the exact bypass fast path.
        val e = EngineCore(sr)
        e.setParams(EngineParams(bypass = true))
        val inL = sine(0.3f)
        val (l, _) = render(e, inL)
        for (i in 2048 until inL.size) assertEquals(inL[i], l[i], 1e-6f)
        assertTrue(!e.telemetry.bypassThroughLimiter)
        // Lower volume: bypass still reacts, through the limiter.
        e.setVolume(50, false)
        val (l2, _) = render(e, inL)
        assertEquals(0.15f, (l2.size - 4800 until l2.size).maxOf { abs(l2[it]) }, 0.01f)
    }

    @Test
    fun normalisationAndVolumeComposeIndependently() {
        val e = EngineCore(sr)
        e.setParams(EngineParams(bypass = true))
        e.setLoudness(LoudnessSettings(mode = LoudnessMode.TRACK, targetLufs = -16f, transitionMs = 100))
        e.setTrackSeed(lufs = -20f, peakLinear = 0.1f, source = "metadata") // +4 dB
        e.setVolume(50, false) // -6 dB
        val (l, _) = render(e, sine(0.1f, frames = sr))
        val tail = (l.size - 4800 until l.size).maxOf { abs(l[it]) }
        // +4 dB (≈1.585×) then ×0.5 ≈ 0.0793 on a 0.1 peak.
        assertEquals(0.0793f, tail, 0.006f)
        assertEquals(4f, e.telemetry.loudnessGainDb, 0.25f)
        assertEquals(-6.02f, e.telemetry.volumeGainDb, 0.15f)
    }
}
