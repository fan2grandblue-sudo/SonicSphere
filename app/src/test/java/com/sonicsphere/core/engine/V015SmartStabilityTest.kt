package com.sonicsphere.core.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sin

/**
 * v0.15 stress and regression tests for continuous SMART Immersive adaptation.
 *
 * Measures on the JVM (48 kHz, 512-frame blocks): stream continuity (max sample step),
 * silence, limiter resets, swap fades, plan swaps and render time. These are lab results,
 * not device measurements. Physical validation on the Pixel 6a is still required.
 */
class V015SmartStabilityTest {
    private val sr = 48000
    private val block = 512

    // Two-tone stereo signal with real side content: L = 0.30 sin(220) + 0.12 sin(1760),
    // R = 0.30 sin(330) + 0.12 sin(1320). Natural sample step stays below ~0.05 FS.
    private fun fillSignal(inL: FloatArray, inR: FloatArray, startSample: Long, frames: Int) {
        for (i in 0 until frames) {
            val t = (startSample + i).toDouble() / sr
            inL[i] = (0.30 * sin(2.0 * Math.PI * 220.0 * t) + 0.12 * sin(2.0 * Math.PI * 1760.0 * t)).toFloat()
            inR[i] = (0.30 * sin(2.0 * Math.PI * 330.0 * t) + 0.12 * sin(2.0 * Math.PI * 1320.0 * t)).toFloat()
        }
    }

    private fun motion(mix: Float = 0.45f, keep: Float = 0.2f) = LayerConfig(
        "art_motion", EffectType.ORBIT_8D, enabled = true, mix = mix,
        params = mapOf("speed" to 0.10f, "radius" to 0.6f, "depth" to 0.3f, "hrtf" to 0.65f, "stereoKeep" to keep, "wobble" to 0.1f)
    )

    private fun space(mix: Float = 0.45f, keep: Float = 0.95f, focus: Float = 0.8f) = LayerConfig(
        "art_space", EffectType.SPATIAL_3D, enabled = true, mix = mix,
        params = mapOf("focus" to focus, "width" to 0.6f, "depth" to 0.4f, "hrtf" to 0.45f, "stereoKeep" to keep)
    )

    private fun binaural(mix: Float = 0.35f) = LayerConfig(
        "binaural", EffectType.BINAURAL, enabled = true, mix = mix,
        params = mapOf("distance" to 0.3f, "focus" to 0.3f, "stereoKeep" to 0.8f, "hrtf" to 1f, "elevation" to 0.1f)
    )

    private fun orbit4(mix: Float = 0.30f) = LayerConfig(
        "orbit4", EffectType.ORBIT_4D, enabled = true, mix = mix,
        params = mapOf("speed" to 0.08f, "radius" to 0.7f, "depth" to 0.3f, "hrtf" to 0.5f, "stereoKeep" to 0.6f)
    )

    private fun layer16(mix: Float = 0.20f) = LayerConfig(
        "layer16", EffectType.LAYER_16D, enabled = true, mix = mix,
        params = mapOf("speed" to 0.05f, "radius" to 0.5f, "depth" to 0.25f, "hrtf" to 0.4f, "stereoKeep" to 0.55f, "phase" to 0.25f)
    )

    private fun envelop(mix: Float = 0.22f, width: Float = 0.7f, air: Float = 0.4f, refl: Float = 0.5f) = LayerConfig(
        "art_envelop", EffectType.IMMERSIVE, enabled = true, mix = mix,
        params = mapOf("width" to width, "air" to air, "reflections" to refl)
    )

    private fun ambience(mix: Float = 0.10f, room: Float = 0.5f, damp: Float = 0.7f, pre: Float = 24f) = LayerConfig(
        "art_ambience", EffectType.REVERB, enabled = true, mix = mix,
        params = mapOf("room" to room, "damping" to damp, "width" to 0.8f, "preDelay" to pre)
    )

    private fun relief(mix: Float = 0.12f, delay: Float = 12f) = LayerConfig(
        "art_relief", EffectType.HAAS_SPACE, enabled = true, mix = mix,
        params = mapOf("mix" to 0.45f, "delay" to delay)
    )

    private fun widener(mix: Float = 0.15f, width: Float = 1.6f) = LayerConfig(
        "widener", EffectType.STEREO_WIDENING, enabled = true, mix = mix,
        params = mapOf("width" to width, "bassMono" to 140f, "protectMono" to 1f)
    )

    private fun crossfeed(mix: Float = 0.12f, level: Float = 0.4f) = LayerConfig(
        "crossfeed", EffectType.CROSSFEED, enabled = true, mix = mix,
        params = mapOf("level" to level)
    )

    private fun warmth(mix: Float = 0.30f, boost: Float = 2.5f) = LayerConfig(
        "art_warmth", EffectType.BASS_ENHANCE, enabled = true, mix = mix,
        params = mapOf("boost" to boost, "harmonics" to 0.18f)
    )

    private fun air(mix: Float = 0.25f, presence: Float = 0.4f, airDb: Float = 2.5f) = LayerConfig(
        "art_air", EffectType.TREBLE_DETAIL, enabled = true, mix = mix,
        params = mapOf("presence" to presence, "air" to airDb)
    )

    private class RunResult(
        var maxStep: Float = 0f,
        var silentBlocks: Int = 0,
        var nonFinite: Int = 0,
        var peak: Float = 0f,
        var peakAtSwapBlock: Float = 0f,
    )

    private fun renderBlocks(
        engine: EngineCore,
        blocks: Int,
        startSample: Long,
        inL: FloatArray,
        inR: FloatArray,
        outL: FloatArray,
        outR: FloatArray,
        prev: FloatArray,
        res: RunResult,
        markSwap: Boolean = false,
    ): Long {
        var s = startSample
        for (b in 0 until blocks) {
            fillSignal(inL, inR, s, block)
            s += block
            engine.render(inL, inR, outL, outR, block)
            var peak = 0f
            for (i in 0 until block) {
                val l = outL[i]; val r = outR[i]
                if (!l.isFinite() || !r.isFinite()) res.nonFinite++
                val dl = abs(l - prev[0]); val dr = abs(r - prev[1])
                if (dl > res.maxStep) res.maxStep = dl
                if (dr > res.maxStep) res.maxStep = dr
                prev[0] = l; prev[1] = r
                peak = maxOf(peak, abs(l), abs(r))
            }
            if (peak > res.peak) res.peak = peak
            if (markSwap && b < 3 && peak > res.peakAtSwapBlock) res.peakAtSwapBlock = peak
            if (peak < 0.005f) res.silentBlocks++
        }
        return s
    }

    /** Residual v0.14 risk: a new spatial type must fade in while the old type fades out with its state. */
    @Test
    fun spatialTypeReplacementCrossfadesInsteadOfJumping() {
        val engine = EngineCore(sr)
        val inL = FloatArray(block); val inR = FloatArray(block)
        val outL = FloatArray(block); val outR = FloatArray(block)
        val prev = floatArrayOf(0f, 0f)
        val res = RunResult()
        engine.setParams(EngineParams(layers = listOf(motion(mix = 0.5f, keep = 0.2f)), bypass = false))
        var s = renderBlocks(engine, 60, 0L, inL, inR, outL, outR, prev, res)
        // Type change at the same spatial position: ORBIT_8D -> SPATIAL_3D with very different
        // stereoKeep (0.2 vs 0.95) and focus (0.1 vs 0.8).
        engine.setParams(EngineParams(layers = listOf(space(mix = 0.5f, keep = 0.95f, focus = 0.8f)), bypass = false))
        val before = engine.telemetry.limiterResets
        s = renderBlocks(engine, 60, s, inL, inR, outL, outR, prev, res)
        engine.setParams(EngineParams(layers = listOf(motion(mix = 0.5f, keep = 0.2f)), bypass = false))
        s = renderBlocks(engine, 60, s, inL, inR, outL, outR, prev, res)
        println("V015 spatial-type-swap maxStep=${res.maxStep} peak=${res.peak} planSwaps=${engine.telemetry.planSwaps}")
        assertEquals("no limiter reset on mix/type change", before, engine.telemetry.limiterResets)
        assertEquals("no swap fade on mix/type change", 0L, engine.telemetry.swapFades)
        assertEquals("no silent block during type crossfade", 0, res.silentBlocks)
        assertEquals("all samples finite", 0, res.nonFinite)
        assertTrue("no click on type crossfade (maxStep=${res.maxStep})", res.maxStep < 0.06f)
        assertTrue("no saturation (peak=${res.peak})", res.peak <= 1.0f)
    }

    /** Extreme repeated layer churn: 5 spatial types + reverb/haas/widener/crossfeed/bass/tone. */
    @Test
    fun rapidAndRepeatedLayerChurnStaysContinuousAndFast() {
        val engine = EngineCore(sr)
        val inL = FloatArray(block); val inR = FloatArray(block)
        val outL = FloatArray(block); val outR = FloatArray(block)
        val prev = floatArrayOf(0f, 0f)
        val res = RunResult()
        val plans = listOf(
            listOf(motion()),
            listOf(space()),
            listOf(binaural(), orbit4()),
            listOf(layer16(), orbit4(), space()),
            listOf(motion(mix = 0.6f, keep = 0.9f), ambience(mix = 0.18f, room = 0.85f, pre = 8f), relief(delay = 30f)),
            listOf(space(mix = 0.2f, keep = 0.3f), envelop(width = 0.2f, air = 0.1f, refl = 0.9f), widener(width = 2.3f)),
            listOf(envelop(width = 0.95f, air = 0.9f, refl = 0.1f), ambience(mix = 0.3f, room = 0.3f, damp = 0.2f, pre = 60f), haas2()),
            listOf(binaural(), layer16(), crossfeed(level = 0.9f), warmth(boost = 6f), air(airDb = 6f)),
            listOf(space(), binaural(), orbit4(), motion(), layer16(), crossfeed(level = 0.05f), warmth(boost = 0.5f)),
            emptyList(),
        )
        engine.setParams(EngineParams(layers = plans[0], bypass = false))
        res.silentBlocks = 0 // first block fades in from reset: measured after warm-up below
        var s = renderBlocks(engine, 8, 0L, inL, inR, outL, outR, prev, res)
        res.silentBlocks = 0
        res.maxStep = 0f
        val nBlocks = 2400
        val nanos = LongArray(nBlocks)
        var mark = false
        for (b in 0 until nBlocks) {
            // Rapid: one plan change every block, cycling through the extreme set.
            val p = plans[(b + 1) % plans.size]
            engine.setParams(EngineParams(layers = p, bypass = false))
            s = renderBlocks(engine, 1, s, inL, inR, outL, outR, prev, res, markSwap = mark)
            nanos[b] = engine.telemetry.lastBlockNanos
        }
        java.util.Arrays.sort(nanos)
        val p50 = nanos[nBlocks / 2] / 1e6f
        val p99 = nanos[(nBlocks * 99) / 100] / 1e6f
        val maxMs = nanos[nBlocks - 1] / 1e6f
        val blockMs = block * 1000f / sr
        println("V015 churn: maxStep=${res.maxStep} peak=${res.peak} silent=${res.silentBlocks} " +
            "planSwaps=${engine.telemetry.planSwaps} swapFades=${engine.telemetry.swapFades} limiterResets=${engine.telemetry.limiterResets} " +
            "render p50=${p50}ms p99=${p99}ms max=${maxMs}ms (block=${blockMs}ms)")
        assertEquals("no swap fade during layer churn", 0L, engine.telemetry.swapFades)
        assertEquals("no limiter reset during layer churn", 0L, engine.telemetry.limiterResets)
        assertTrue("plans are applied (${engine.telemetry.planSwaps})", engine.telemetry.planSwaps >= nBlocks)
        assertEquals("no silent block during churn", 0, res.silentBlocks)
        assertEquals("all samples finite", 0, res.nonFinite)
        assertTrue("continuous output (maxStep=${res.maxStep})", res.maxStep < 0.08f)
        assertTrue("limiter keeps output bounded (peak=${res.peak})", res.peak <= 1.0f)
        assertTrue("average render time must stay far below real time (p50=$p50 ms, block=$blockMs ms)", p50 < blockMs * 0.5f)
    }

    private fun haas2() = LayerConfig(
        "haas2", EffectType.HAAS_SPACE, enabled = true, mix = 0.14f,
        params = mapOf("mix" to 0.5f, "delay" to 28f)
    )

    /** Loud near-clipping input with many layers: limiter must hold, no NaN, no reset. */
    @Test
    fun loudInputWithAllSpatialLayersStaysBounded() {
        val engine = EngineCore(sr)
        val inL = FloatArray(block); val inR = FloatArray(block)
        val outL = FloatArray(block); val outR = FloatArray(block)
        val prev = floatArrayOf(0f, 0f)
        val res = RunResult()
        val all = listOf(
            space(mix = 0.5f), binaural(mix = 0.45f), orbit4(mix = 0.4f), motion(mix = 0.4f), layer16(mix = 0.35f),
            envelop(mix = 0.3f), ambience(mix = 0.2f), relief(mix = 0.2f), widener(mix = 0.25f), warmth(mix = 0.4f, boost = 6f),
        )
        engine.setParams(EngineParams(layers = all, bypass = false, masterGainDb = 6f))
        var phase = 0.0
        for (b in 0 until 300) {
            for (i in 0 until block) {
                val v = (1.15 * sin(phase)).toFloat()
                phase += 2.0 * Math.PI * 97.0 / sr
                inL[i] = v; inR[i] = -v * 0.9f
            }
            engine.render(inL, inR, outL, outR, block)
            for (i in 0 until block) {
                val l = outL[i]; val r = outR[i]
                if (!l.isFinite() || !r.isFinite()) res.nonFinite++
                if (abs(l) > res.peak) res.peak = abs(l)
                if (abs(r) > res.peak) res.peak = abs(r)
                if (abs(l) > 1.0f || abs(r) > 1.0f) res.peakAtSwapBlock = maxOf(res.peakAtSwapBlock, maxOf(abs(l), abs(r)))
            }
        }
        println("V015 loud: peak=${res.peak} over1=${res.peakAtSwapBlock} limiterResets=${engine.telemetry.limiterResets}")
        assertEquals("no non-finite output", 0, res.nonFinite)
        assertEquals("no limiter reset without bypass", 0L, engine.telemetry.limiterResets)
        assertTrue("output stays bounded by the limiter (peak=${res.peak})", res.peak <= 1.0f)
    }

    /** Changing artistic parameters of the same layers must not click or reset anything. */
    @Test
    fun parameterSweepsOnSameLayersStayContinuous() {
        val engine = EngineCore(sr)
        val inL = FloatArray(block); val inR = FloatArray(block)
        val outL = FloatArray(block); val outR = FloatArray(block)
        val prev = floatArrayOf(0f, 0f)
        val res = RunResult()
        engine.setParams(EngineParams(layers = listOf(motion(keep = 0.2f), ambience(room = 0.3f, pre = 8f), envelop(width = 0.2f), relief(delay = 6f)), bypass = false))
        var s = renderBlocks(engine, 10, 0L, inL, inR, outL, outR, prev, res)
        res.silentBlocks = 0
        res.maxStep = 0f
        for (k in 0 until 120) {
            val f = k / 119f
            val layers = listOf(
                motion(mix = 0.3f + 0.3f * f, keep = 1f - 0.8f * f),
                ambience(mix = 0.05f + 0.25f * f, room = 0.3f + 0.6f * f, damp = 0.9f - 0.7f * f, pre = 8f + 82f * f),
                envelop(mix = 0.1f + 0.2f * (1f - f), width = 0.2f + 0.75f * f, air = 0.1f + 0.8f * (1f - f), refl = 0.9f - 0.8f * f),
                relief(delay = 6f + 28f * f),
            )
            engine.setParams(EngineParams(layers = layers, bypass = false))
            s = renderBlocks(engine, 2, s, inL, inR, outL, outR, prev, res)
        }
        println("V015 sweep: maxStep=${res.maxStep} peak=${res.peak}")
        assertEquals("no swap fade on parameter sweep", 0L, engine.telemetry.swapFades)
        assertEquals("no limiter reset on parameter sweep", 0L, engine.telemetry.limiterResets)
        assertEquals("no silent block on parameter sweep", 0, res.silentBlocks)
        assertTrue("no click on parameter sweep (maxStep=${res.maxStep})", res.maxStep < 0.06f)
    }

    /** Bypass remains the only protected path switch; it must still fade and never click. */
    @Test
    fun rapidBypassToggleIsFadedAndBounded() {
        val engine = EngineCore(sr)
        val inL = FloatArray(block); val inR = FloatArray(block)
        val outL = FloatArray(block); val outR = FloatArray(block)
        val prev = floatArrayOf(0f, 0f)
        val res = RunResult()
        engine.setParams(EngineParams(layers = listOf(space(), ambience(), warmth()), bypass = false))
        var s = renderBlocks(engine, 20, 0L, inL, inR, outL, outR, prev, res)
        res.maxStep = 0f; res.silentBlocks = 0
        for (b in 0 until 60) {
            engine.setParams(EngineParams(layers = listOf(space(), ambience(), warmth()), bypass = (b % 6) < 3))
            s = renderBlocks(engine, 2, s, inL, inR, outL, outR, prev, res)
        }
        println("V015 bypass: swapFades=${engine.telemetry.swapFades} limiterResets=${engine.telemetry.limiterResets} maxStep=${res.maxStep} silent=${res.silentBlocks}")
        assertTrue("bypass remains protected (${engine.telemetry.swapFades})", engine.telemetry.swapFades >= 1L)
        assertTrue("limiter reset only on bypass swap (${engine.telemetry.limiterResets})", engine.telemetry.limiterResets <= engine.telemetry.swapFades)
        assertEquals("0 non-finite samples", 0, res.nonFinite)
        assertTrue("bounded output (peak=${res.peak})", res.peak <= 1.0f)
    }
}
