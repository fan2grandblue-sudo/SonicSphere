package com.sonicsphere.core.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sin

/**
 * v0.14 stability regression: SMART Immersive adds and removes artistic layers many times per
 * second. Before v0.14 every layer change triggered a fade to silence + limiter reset
 * (`needsSwapFade`), which produced the repeated cuts/glitches heard on device. This test checks
 * that layer add/remove stays continuous: no swap fade, no limiter reset, no silence and small
 * sample steps.
 */
class V014SmartStabilityTest {
    private val sr = 48000

    private fun layers(vararg ids: String): List<LayerConfig> = ids.map { id ->
        when (id) {
            "space" -> LayerConfig("art_space", EffectType.SPATIAL_3D, enabled = true, mix = 0.25f,
                params = mapOf("focus" to 0f, "width" to 0.6f, "depth" to 0.4f, "hrtf" to 0.35f, "stereoKeep" to 0.7f))
            "envelop" -> LayerConfig("art_envelop", EffectType.IMMERSIVE, enabled = true, mix = 0.20f,
                params = mapOf("width" to 0.7f, "air" to 0.4f, "reflections" to 0.5f))
            "motion" -> LayerConfig("art_motion", EffectType.ORBIT_4D, enabled = true, mix = 0.10f,
                params = mapOf("speed" to 0.06f, "radius" to 0.5f, "depth" to 0.3f, "hrtf" to 0.38f, "stereoKeep" to 0.72f))
            "ambience" -> LayerConfig("art_ambience", EffectType.REVERB, enabled = true, mix = 0.07f,
                params = mapOf("room" to 0.5f, "damping" to 0.7f, "width" to 0.8f, "preDelay" to 24f))
            "relief" -> LayerConfig("art_relief", EffectType.HAAS_SPACE, enabled = true, mix = 0.12f,
                params = mapOf("mix" to 0.45f, "delay" to 12f))
            "warmth" -> LayerConfig("art_warmth", EffectType.BASS_ENHANCE, enabled = true, mix = 0.30f,
                params = mapOf("boost" to 2.5f, "harmonics" to 0.18f))
            "air" -> LayerConfig("art_air", EffectType.TREBLE_DETAIL, enabled = true, mix = 0.25f,
                params = mapOf("presence" to 0.4f, "air" to 2.5f))
            else -> error("unknown layer $id")
        }
    }

    @Test
    fun smartImmersiveLayerTogglingNeverCutsOrResetsTheLimiter() {
        val engine = EngineCore(sr)
        val inL = FloatArray(512); val inR = FloatArray(512)
        val outL = FloatArray(512); val outR = FloatArray(512)
        var phase = 0.0
        var prevL = 0f; var prevR = 0f
        var maxStep = 0f
        var silentBlocks = 0
        var rendered = 0L

        val plans = listOf(
            layers("space"),
            layers("space", "envelop"),
            layers("space", "envelop", "ambience"),
            layers("envelop", "ambience", "motion"),
            layers("space", "ambience", "relief"),
            layers("space", "air", "warmth"),
            layers("envelop"),
            layers("space", "envelop", "motion", "ambience", "relief", "air", "warmth"),
            emptyList(),
        )
        engine.setParams(EngineParams(layers = plans[0], bypass = false))
        // 300 blocks (~3.2 s): one plan change every 4 blocks (~43 ms), like SMART Immersive adaptation.
        for (b in 0 until 300) {
            if (b > 0 && b % 4 == 0) {
                engine.setParams(EngineParams(layers = plans[(b / 4) % plans.size], bypass = false))
            }
            for (i in 0 until 512) {
                val v = (0.35 * sin(phase)).toFloat()
                phase += 2.0 * Math.PI * 220.0 / sr
                inL[i] = v; inR[i] = v
            }
            engine.render(inL, inR, outL, outR, 512)
            var peak = 0f
            for (i in 0 until 512) {
                peak = maxOf(peak, abs(outL[i]), abs(outR[i]))
                val dl = abs(outL[i] - prevL); val dr = abs(outR[i] - prevR)
                if (dl > maxStep) maxStep = dl
                if (dr > maxStep) maxStep = dr
                prevL = outL[i]; prevR = outR[i]
            }
            if (peak < 0.01f) silentBlocks++
            rendered++
        }

        assertEquals(300L, rendered)
        assertEquals("layer add/remove must not trigger output-path swap fades", 0L, engine.telemetry.swapFades)
        assertEquals("no limiter reset during continuous adaptation", 0L, engine.telemetry.limiterResets)
        assertTrue("plan changes must still be applied (${engine.telemetry.planSwaps})", engine.telemetry.planSwaps >= 50L)
        assertEquals("no silent block during adaptation", 0, silentBlocks)
        assertTrue("sample steps must stay continuous (${maxStep} FS)", maxStep < 0.06)
        assertTrue("output stays audible", abs(prevL) > 0f || abs(prevR) > 0f)
    }

    @Test
    fun bypassSwitchStillFadesAndResetCountersWork() {
        val engine = EngineCore(48000)
        val inL = FloatArray(512) { (0.3 * sin(it * 2.0 * Math.PI * 220.0 / 48000.0)).toFloat() }
        val inR = inL.copyOf()
        val outL = FloatArray(512); val outR = FloatArray(512)
        engine.setParams(EngineParams(layers = layers("space", "ambience"), bypass = false))
        engine.render(inL, inR, outL, outR, 512)
        engine.setParams(EngineParams(layers = layers("space", "ambience"), bypass = true))
        repeat(40) { engine.render(inL, inR, outL, outR, 512) }
        assertTrue("bypass remains a protected output-path change", engine.telemetry.swapFades >= 1L)
        assertTrue("limiter reset happens only for the bypass swap", engine.telemetry.limiterResets >= 1L)
    }
}
