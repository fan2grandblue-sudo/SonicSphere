package com.sonicsphere.core.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** v0.3 engine tests: head-tracking pose, real output waveform export, bypass safety. */
class EngineCoreV03Test {

    private val sr = 48000
    private val block = 256

    private fun spatialParams(focus: Float = 0f) = EngineParams(
        layers = listOf(
            LayerConfig(
                id = "s3d", type = EffectType.SPATIAL_3D, mix = 1f,
                params = mapOf(
                    "focus" to focus, "width" to 0.3f, "depth" to 0.2f,
                    "elevation" to 0f, "hrtf" to 0f, "stereoKeep" to 0f,
                ),
            ),
        ),
    )

    /** Renders 1.2 s of a 333 Hz sine (identical L/R) after warm-up and returns (energyL, energyR). */
    private fun renderEnergies(engine: EngineCore, headYawDeg: Float?, headPitchDeg: Float = 0f): Pair<Float, Float> {
        if (headYawDeg != null) engine.setHeadPose(headYawDeg, headPitchDeg)
        val inL = FloatArray(block)
        val inR = FloatArray(block)
        val outL = FloatArray(block)
        val outR = FloatArray(block)
        var eL = 0.0
        var eR = 0.0
        var phase = 0.0
        val warm = 60
        val measured = 160
        for (b in 0 until warm + measured) {
            for (i in 0 until block) {
                val v = (0.25 * sin(phase)).toFloat()
                phase += 2.0 * PI * 333.0 / sr
                inL[i] = v; inR[i] = v
            }
            engine.render(inL, inR, outL, outR, block)
            if (b >= warm) {
                for (i in 0 until block) {
                    assertTrue("non-finite output", outL[i].isFinite() && outR[i].isFinite())
                    eL += outL[i].toDouble() * outL[i]
                    eR += outR[i].toDouble() * outR[i]
                }
            }
        }
        return Pair(eL.toFloat(), eR.toFloat())
    }

    @Test
    fun centeredStaticSourceIsBalancedWithoutHeadPose() {
        val engine = EngineCore(sr)
        engine.setParams(spatialParams(0f))
        val (l, r) = renderEnergies(engine, null)
        assertTrue("signal must be present", l > 0.1f && r > 0.1f)
        val ratio = r / l
        assertEquals("centered source must be balanced", 1f, ratio, 0.12f)
    }

    @Test
    fun positiveHeadYawMovesTheSceneToTheRightEar() {
        val engine = EngineCore(sr)
        engine.setParams(spatialParams(0f))
        val (l, r) = renderEnergies(engine, 60f)
        assertTrue("right ear must dominate when the listener turns left (R=$r, L=$l)", r > l * 1.35f)
    }

    @Test
    fun negativeHeadYawMovesTheSceneToTheLeftEar() {
        val engine = EngineCore(sr)
        engine.setParams(spatialParams(0f))
        val (l, r) = renderEnergies(engine, -60f)
        assertTrue("left ear must dominate when the listener turns right (L=$l, R=$r)", l > r * 1.35f)
    }

    @Test
    fun headPoseIsClampedAndNeverProducesInvalidOutput() {
        val engine = EngineCore(sr)
        engine.setParams(spatialParams(1f))
        val (l, r) = renderEnergies(engine, 5000f, 5000f)
        assertTrue(l.isFinite() && r.isFinite() && l > 0f && r > 0f)
        val extreme = renderEnergies(EngineCore(sr).also { it.setParams(spatialParams(1f)) }, 90f, 45f)
        assertEquals("clamped pose must match the 90° limit", extreme.first, l, l * 0.05f + 0.001f)
    }

    @Test
    fun headPoseDoesNotAlterTrueBypass() {
        val engine = EngineCore(sr)
        engine.setParams(EngineParams(bypass = true))
        engine.setHeadPose(70f, 30f)
        val inL = FloatArray(block) { (0.2 * sin(it * 0.05)).toFloat() }
        val inR = FloatArray(block) { (0.15 * sin(it * 0.07)).toFloat() }
        val outL = FloatArray(block)
        val outR = FloatArray(block)
        repeat(40) { engine.render(inL, inR, outL, outR, block) }
        for (i in 0 until block) {
            assertEquals(inL[i], outL[i], 1e-6f)
            assertEquals(inR[i], outR[i], 1e-6f)
        }
    }

    @Test
    fun waveformBufferStaysSilentBeforeAnyRender() {
        val engine = EngineCore(sr)
        val dest = FloatArray(EngineCore.WAVE_POINTS) { 9f }
        engine.copyWaveform(dest)
        assertTrue(dest.all { it == 0f })
        assertEquals(0L, engine.waveSeq)
    }

    @Test
    fun waveformBufferPublishesRealDecimatedOutput() {
        val engine = EngineCore(sr)
        engine.setParams(EngineParams(bypass = true))
        val inL = FloatArray(block)
        val inR = FloatArray(block)
        val outL = FloatArray(block)
        val outR = FloatArray(block)
        var phase = 0.0
        repeat(400) { // ~2.1 s → about 5 complete 256-point waveform frames at 800 Hz
            for (i in 0 until block) {
                val v = (0.4 * sin(phase)).toFloat()
                phase += 2.0 * PI * 220.0 / sr
                inL[i] = v; inR[i] = v
            }
            engine.render(inL, inR, outL, outR, block)
        }
        val dest = FloatArray(EngineCore.WAVE_POINTS)
        engine.copyWaveform(dest)
        assertTrue("waveform must be published", engine.waveSeq >= 4L)
        assertTrue("waveform must contain real signal", dest.maxOf { abs(it) } > 0.2f)
        assertTrue("waveform must be bounded", dest.all { it in -1f..1f })
    }

    @Test
    fun smallDestinationBuffersAreSafe() {
        val engine = EngineCore(sr)
        engine.setParams(spatialParams())
        val inL = FloatArray(block) { 0.1f }
        val outL = FloatArray(block)
        val outR = FloatArray(block)
        repeat(300) { engine.render(inL, inL, outL, outR, block) }
        val tiny = FloatArray(8)
        engine.copyWaveform(tiny)
        assertTrue(tiny.all { it.isFinite() })
        val tinySpec = FloatArray(5)
        engine.copySpectrum(tinySpec)
        assertTrue(tinySpec.all { it in 0f..1f })
    }
}
