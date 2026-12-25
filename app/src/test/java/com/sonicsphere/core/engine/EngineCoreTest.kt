package com.sonicsphere.core.engine

import com.sonicsphere.core.modes.ModeId
import com.sonicsphere.core.modes.Modes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * JVM unit tests for the complete DSP graph ([EngineCore]): zero-latency
 * bypass, click-free bypass switching, mandatory master limiter, NaN/Inf
 * sanitisation, limiter layer ceiling, global intensity, mode safety,
 * 44.1 kHz support and a generous real-time benchmark.
 */
class EngineCoreTest {

    companion object {
        const val SR = 48000
        const val BLOCK = 256
    }

    private fun sine(freq: Float, amp: Float, frames: Int, sampleRate: Int = SR, phase: Double = 0.0): FloatArray =
        FloatArray(frames) { (amp * sin(2.0 * PI * freq * it / sampleRate + phase)).toFloat() }

    /** Renders [inL]/[inR] through [engine] in 256-frame blocks. */
    private fun render(engine: EngineCore, inL: FloatArray, inR: FloatArray): Pair<FloatArray, FloatArray> {
        val n = inL.size
        val outL = FloatArray(n)
        val outR = FloatArray(n)
        val bl = FloatArray(BLOCK)
        val br = FloatArray(BLOCK)
        val ol = FloatArray(BLOCK)
        val or = FloatArray(BLOCK)
        var pos = 0
        while (pos < n) {
            val bn = minOf(BLOCK, n - pos)
            System.arraycopy(inL, pos, bl, 0, bn)
            System.arraycopy(inR, pos, br, 0, bn)
            engine.render(bl, br, ol, or, bn)
            System.arraycopy(ol, 0, outL, pos, bn)
            System.arraycopy(or, 0, outR, pos, bn)
            pos += bn
        }
        return Pair(outL, outR)
    }

    @Test
    fun bypassReturnsExactInputAfterCrossfade() {
        val engine = EngineCore(SR)
        engine.setParams(EngineParams(bypass = true))
        val n = SR / 2
        val inL = sine(330f, 0.3f, n)
        val inR = sine(550f, 0.25f, n, phase = 0.4)
        val (outL, outR) = render(engine, inL, inR)

        // Bypass enters through a 4 ms click-free crossfade, then skips the whole graph
        // (true bypass, no limiter delay, no gain).
        val warm = 2048
        for (i in warm until n) {
            assertEquals("bypass left must equal input at sample $i", inL[i], outL[i], 1e-6f)
            assertEquals("bypass right must equal input at sample $i", inR[i], outR[i], 1e-6f)
        }
        assertTrue(outL.all { it.isFinite() } && outR.all { it.isFinite() })
        assertTrue("bypass crossfade must be complete (blend=${engine.telemetry.bypassBlend})", engine.telemetry.bypassBlend >= 0.995f)
        assertEquals("bypass output peak must equal input peak", 0.3f, engine.telemetry.outPeak, 1e-3f)
    }

    @Test
    fun bypassSwitchingIsClickFreeAndFinite() {
        val engine = EngineCore(SR)
        engine.setParams(Modes.paramsFor(ModeId.ORBIT_8D))
        val n = SR
        val inL = sine(440f, 0.3f, n)
        val inR = inL.copyOf()
        val outL = FloatArray(n)
        val outR = FloatArray(n)

        val bl = FloatArray(BLOCK)
        val br = FloatArray(BLOCK)
        val ol = FloatArray(BLOCK)
        val or = FloatArray(BLOCK)
        var bypassOn = false
        var bypassOff = false
        var pos = 0
        while (pos < n) {
            if (!bypassOn && pos >= SR / 2) {
                engine.setParams(EngineParams(bypass = true))
                bypassOn = true
            }
            if (!bypassOff && pos >= (SR * 3) / 4) {
                engine.setParams(Modes.paramsFor(ModeId.ORBIT_8D))
                bypassOff = true
            }
            val bn = minOf(BLOCK, n - pos)
            System.arraycopy(inL, pos, bl, 0, bn)
            System.arraycopy(inR, pos, br, 0, bn)
            engine.render(bl, br, ol, or, bn)
            System.arraycopy(ol, 0, outL, pos, bn)
            System.arraycopy(or, 0, outR, pos, bn)
            pos += bn
        }
        assertTrue("both bypass switches must have happened", bypassOn && bypassOff)

        var maxStep = 0f
        var prevL = 0f
        var prevR = 0f
        for (i in 0 until n) {
            assertTrue("outL[$i] must be finite", outL[i].isFinite())
            assertTrue("outR[$i] must be finite", outR[i].isFinite())
            if (i > 0) {
                val dl = abs(outL[i] - prevL)
                val dr = abs(outR[i] - prevR)
                if (dl > maxStep) maxStep = dl
                if (dr > maxStep) maxStep = dr
            }
            prevL = outL[i]
            prevR = outR[i]
        }
        assertTrue("toggling bypass must not click (max sample step=$maxStep, expected < 0.4)", maxStep < 0.4f)
        // In the bypass phase the output must be the raw input again (no delay).
        val mid = (SR * 5) / 8
        assertEquals("bypass phase must output dry signal", inL[mid], outL[mid], 1e-5f)
    }

    @Test
    fun defaultLimiterGuardsHotInputAcrossModes() {
        val modes = listOf(
            ModeId.MOTION_4D, ModeId.ORBIT_8D, ModeId.MULTILAYER_16D, ModeId.IMMERSIVE_360,
            ModeId.BASS, ModeId.CINEMA, ModeId.NIGHT, ModeId.CONCERT, ModeId.AMBISONICS,
            ModeId.REVERB, ModeId.EQUALIZER, ModeId.HEADPHONE_ADAPT,
        )
        val n = SR / 2
        // Hot signal: 220 Hz + 3.3 kHz, 0.8 amplitude each -> peak up to 1.6 (well above full scale).
        val inL = FloatArray(n) { (0.8 * sin(2.0 * PI * 220 * it / SR) + 0.8 * sin(2.0 * PI * 3300 * it / SR)).toFloat() }
        val inR = FloatArray(n) { (0.8 * sin(2.0 * PI * 220 * it / SR + 0.5) + 0.8 * sin(2.0 * PI * 3300 * it / SR + 0.3)).toFloat() }

        for (mode in modes) {
            val params = Modes.paramsFor(mode)
            val engine = EngineCore(SR)
            engine.setParams(params)
            val (outL, outR) = render(engine, inL, inR)
            var peak = 0f
            for (i in 0 until n) {
                assertTrue("$mode outL[$i] must be finite", outL[i].isFinite())
                assertTrue("$mode outR[$i] must be finite", outR[i].isFinite())
                val a = maxOf(abs(outL[i]), abs(outR[i]))
                if (a > peak) peak = a
            }
            assertTrue("$mode peak ($peak) must never exceed its limiter ceiling (${params.limiterCeiling})", peak <= params.limiterCeiling + 1e-4f)
            assertTrue("$mode must still produce audio with a hot input (peak=$peak)", peak > 0.01f)
        }
    }

    @Test
    fun nanAndInfiniteInputIsSanitized() {
        val engine = EngineCore(SR)
        engine.setParams(Modes.paramsFor(ModeId.ORBIT_8D))
        val n = 4096
        val inL = FloatArray(n) {
            when (it % 5) {
                0 -> Float.NaN
                1 -> Float.POSITIVE_INFINITY
                2 -> Float.NEGATIVE_INFINITY
                else -> (0.2 * sin(it * 0.05)).toFloat()
            }
        }
        val inR = FloatArray(n) {
            when (it % 7) {
                0 -> Float.NaN
                1 -> Float.NEGATIVE_INFINITY
                2 -> Float.POSITIVE_INFINITY
                else -> (0.2 * sin(it * 0.07)).toFloat()
            }
        }
        val (outL, outR) = render(engine, inL, inR)
        for (i in 0 until n) {
            assertTrue("outL[$i] must be finite", outL[i].isFinite())
            assertTrue("outR[$i] must be finite", outR[i].isFinite())
            assertTrue("|outL[$i]| must stay under the default ceiling", abs(outL[i]) <= 0.97f + 1e-4f)
            assertTrue("|outR[$i]| must stay under the default ceiling", abs(outR[i]) <= 0.97f + 1e-4f)
        }
    }

    @Test
    fun limiterLayerCeilingIsRespected() {
        val engine = EngineCore(SR)
        val layer = LayerConfig(
            id = "lim", type = EffectType.LIMITER, enabled = true, mix = 1f, gainDb = 0f,
            params = mapOf("ceiling" to 0.8f, "release" to 120f),
        )
        engine.setParams(EngineParams(layers = listOf(layer), limiterCeiling = 0.97f))
        val n = SR / 2
        val inL = sine(330f, 1.4f, n)
        val inR = sine(330f, 1.4f, n, phase = 0.2)
        val (outL, outR) = render(engine, inL, inR)
        var peak = 0f
        for (i in 0 until n) {
            assertTrue("outL[$i] finite", outL[i].isFinite())
            assertTrue("outR[$i] finite", outR[i].isFinite())
            peak = maxOf(peak, abs(outL[i]), abs(outR[i]))
            assertTrue("limiter layer ceiling 0.8 must hold (|outL[$i]|=${abs(outL[i])})", abs(outL[i]) <= 0.8f + 1e-4f)
            assertTrue("limiter layer ceiling 0.8 must hold (|outR[$i]|=${abs(outR[i])})", abs(outR[i]) <= 0.8f + 1e-4f)
        }
        assertTrue("the limiter must actually be engaged (peak=$peak)", peak > 0.75f)
    }

    @Test
    fun zeroMasterIntensityDisablesAllLayers() {
        val engine = EngineCore(SR)
        engine.setParams(Modes.paramsFor(ModeId.ORBIT_8D, intensity = 0f))
        val n = SR / 2
        val inL = sine(440f, 0.3f, n)
        val inR = sine(660f, 0.25f, n)
        val (outL, outR) = render(engine, inL, inR)
        // With intensity 0 no layer is active: the graph is dry + the mandatory look-ahead
        // limiter, which delays the signal by exactly `lookahead` = 64 samples.
        val warm = 1024
        for (i in warm + 64 until n) {
            assertEquals("processed path with intensity 0 must be dry (latency 64) L[$i]", inL[i - 64], outL[i], 1e-4f)
            assertEquals("processed path with intensity 0 must be dry (latency 64) R[$i]", inR[i - 64], outR[i], 1e-4f)
        }
    }

    @Test
    fun allModesRenderFiniteOutputWithoutOverflow() {
        val n = SR / 2
        val rnd = Random(5)
        val inL = FloatArray(n) { (0.35 * sin(2.0 * PI * 440 * it / SR) + 0.2 * sin(2.0 * PI * 110 * it / SR) + 0.06 * (rnd.nextFloat() * 2f - 1f)).toFloat() }
        val inR = FloatArray(n) { (0.35 * sin(2.0 * PI * 440 * it / SR + 0.4) + 0.2 * sin(2.0 * PI * 110 * it / SR) + 0.06 * (rnd.nextFloat() * 2f - 1f)).toFloat() }

        assertEquals("the catalogue must contain 29 static modes", 29, Modes.all.size)
        for (spec in Modes.all) {
            val params = Modes.paramsFor(spec.id)
            val engine = EngineCore(SR)
            engine.setParams(params)
            val (outL, outR) = render(engine, inL, inR)
            var peak = 0f
            for (i in 0 until n) {
                assertTrue("${spec.id} outL[$i] must be finite", outL[i].isFinite())
                assertTrue("${spec.id} outR[$i] must be finite", outR[i].isFinite())
                val a = maxOf(abs(outL[i]), abs(outR[i]))
                if (a > peak) peak = a
                assertTrue("${spec.id} |out| must stay <= 0.98 (got $a at sample $i)", a <= 0.98f + 1e-4f)
            }
            assertTrue("${spec.id} must produce audible output (peak=$peak)", peak > 0.01f)
        }
    }

    @Test
    fun engineWorksAt44100Hz() {
        val sr = 44100
        val engine = EngineCore(sr)
        engine.setParams(Modes.paramsFor(ModeId.ORBIT_8D))
        val n = sr / 2
        val inL = FloatArray(n) { (0.3 * sin(2.0 * PI * 440 * it / sr)).toFloat() }
        val inR = FloatArray(n) { (0.3 * sin(2.0 * PI * 550 * it / sr)).toFloat() }
        val outL = FloatArray(n)
        val outR = FloatArray(n)
        val ol = FloatArray(BLOCK)
        val or = FloatArray(BLOCK)
        var pos = 0
        while (pos < n) {
            val bn = minOf(BLOCK, n - pos)
            val bl = inL.copyOfRange(pos, pos + bn)
            val br = inR.copyOfRange(pos, pos + bn)
            engine.render(bl, br, ol, or, bn)
            System.arraycopy(ol, 0, outL, pos, bn)
            System.arraycopy(or, 0, outR, pos, bn)
            pos += bn
        }
        assertTrue("44.1 kHz output must be finite", outL.all { it.isFinite() } && outR.all { it.isFinite() })
        assertTrue("44.1 kHz output must be audible", outL.any { abs(it) > 0.01f } && outR.any { abs(it) > 0.01f })
        assertTrue("44.1 kHz output must stay under the ceiling", outL.all { abs(it) <= 0.97f + 1e-4f } && outR.all { abs(it) <= 0.97f + 1e-4f })
    }

    @Test
    fun processingIsFasterThanRealtimeForHeavyModes() {
        val seconds = 2
        val total = SR * seconds
        val inL = sine(440f, 0.3f, total)
        val inR = sine(550f, 0.3f, total, phase = 0.5)
        val warmCount = SR / 2

        for (mode in listOf(ModeId.ORBIT_8D, ModeId.MULTILAYER_16D, ModeId.AMBISONICS)) {
            val engine = EngineCore(SR)
            engine.setParams(Modes.paramsFor(mode))
            // Warm up the JIT with 0.5 s of audio.
            render(engine, inL.copyOfRange(0, warmCount), inR.copyOfRange(0, warmCount))

            val t0 = System.nanoTime()
            val (outL, outR) = render(engine, inL, inR)
            val elapsedNs = System.nanoTime() - t0
            val elapsedMs = elapsedNs / 1_000_000.0
            val realtimeFactor = elapsedMs / (seconds * 1000.0)
            println("[benchmark] $mode: 2 s of audio rendered in ${"%.1f".format(elapsedMs)} ms -> realtime factor ${"%.3f".format(realtimeFactor)} (${"%.1f".format(seconds * 1000.0 / elapsedMs)}x realtime)")
            assertTrue("$mode output finite", outL.all { it.isFinite() } && outR.all { it.isFinite() })
            assertTrue("$mode realtime factor $realtimeFactor must stay under 3.0", realtimeFactor < 3.0)
        }
    }
}
