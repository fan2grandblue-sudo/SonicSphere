package com.sonicsphere.core.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * v0.16 SMART Immersive stability regressions (JVM lab, 48 kHz, 512-frame blocks).
 *
 * Complements V015SmartStabilityTest with the cases listed by the v0.16 mission: extreme
 * parameter steps on the same active layers (stereoKeep, HRTF, immersion, reverb, Haas, widener,
 * crossfeed, bass), silence -> full-scale burst -> silence, clipping-level signal, transient
 * impulse train. These are JVM measurements, NOT a Pixel 6a listening validation.
 */
class V016SmartStabilityTest {
    private val sr = 48000
    private val block = 512

    private fun tone(inL: FloatArray, inR: FloatArray, start: Long, frames: Int, gain: Float = 1f) {
        for (i in 0 until frames) {
            val t = (start + i).toDouble() / sr
            inL[i] = (gain * (0.30 * sin(2.0 * PI * 220.0 * t) + 0.12 * sin(2.0 * PI * 1760.0 * t))).toFloat()
            inR[i] = (gain * (0.30 * sin(2.0 * PI * 330.0 * t) + 0.12 * sin(2.0 * PI * 1320.0 * t))).toFloat()
        }
    }

    private class Stats {
        var maxStep = 0f
        var peak = 0f
        var nonFinite = 0
        var silent = 0
        var prevL = 0f
        var prevR = 0f
    }

    private fun measure(outL: FloatArray, outR: FloatArray, st: Stats) {
        var peak = 0f
        for (i in 0 until block) {
            val l = outL[i]; val r = outR[i]
            if (!l.isFinite() || !r.isFinite()) { st.nonFinite++; continue }
            val d = maxOf(abs(l - st.prevL), abs(r - st.prevR))
            if (d > st.maxStep) st.maxStep = d
            st.prevL = l; st.prevR = r
            peak = maxOf(peak, abs(l), abs(r))
        }
        if (peak > st.peak) st.peak = peak
        if (peak < 0.005f) st.silent++
    }

    // Minimal, max and mixed parameter sets sharing the same layer ids.
    private fun space(keep: Float, hrtf: Float, width: Float, depth: Float) = LayerConfig(
        "art_space", EffectType.SPATIAL_3D, enabled = true, mix = 0.40f,
        params = mapOf("focus" to 0f, "width" to width, "depth" to depth, "elevation" to 0.2f, "hrtf" to hrtf, "stereoKeep" to keep),
    )
    private fun orbit(keep: Float, hrtf: Float, speed: Float) = LayerConfig(
        "art_motion", EffectType.ORBIT_4D, enabled = true, mix = 0.30f,
        params = mapOf("speed" to speed, "radius" to 0.5f, "depth" to 0.3f, "elevation" to 0.1f, "distance" to 0.4f, "stereoKeep" to keep, "hrtf" to hrtf, "wobble" to 0.05f, "rhythm" to 0f),
    )
    private fun envelop(width: Float, air: Float, refl: Float) = LayerConfig(
        "art_envelop", EffectType.IMMERSIVE, enabled = true, mix = 0.24f,
        params = mapOf("width" to width, "air" to air, "reflections" to refl),
    )
    private fun reverb(room: Float, damp: Float, width: Float, pre: Float) = LayerConfig(
        "art_ambience", EffectType.REVERB, enabled = true, mix = 0.09f,
        params = mapOf("room" to room, "damping" to damp, "width" to width, "preDelay" to pre),
    )
    private fun haas(mix: Float, delay: Float) = LayerConfig(
        "art_relief", EffectType.HAAS_SPACE, enabled = true, mix = 0.16f,
        params = mapOf("mix" to mix, "delay" to delay),
    )
    private fun widener(width: Float, bassMono: Float) = LayerConfig(
        "art_widen", EffectType.STEREO_WIDENING, enabled = true, mix = 0.18f,
        params = mapOf("width" to width, "bassMono" to bassMono, "protectMono" to 1f),
    )
    private fun crossfeed(level: Float) = LayerConfig(
        "art_proximity", EffectType.CROSSFEED, enabled = true, mix = 0.22f,
        params = mapOf("level" to level),
    )
    private fun bass(boost: Float, harmonics: Float) = LayerConfig(
        "art_warmth", EffectType.BASS_ENHANCE, enabled = true, mix = 0.40f,
        params = mapOf("boost" to boost, "harmonics" to harmonics),
    )

    private fun setA(min: Boolean): List<LayerConfig> = if (min) listOf(
        space(keep = 0.05f, hrtf = 0f, width = 0f, depth = 0f),
        orbit(keep = 0.05f, hrtf = 0f, speed = 0.02f),
        envelop(width = 0f, air = 0f, refl = 0f),
        reverb(room = 0.3f, damp = 0.9f, width = 0.3f, pre = 8f),
        haas(mix = 0.05f, delay = 6f),
        widener(width = 1.0f, bassMono = 60f),
        crossfeed(level = 0f),
        bass(boost = 0f, harmonics = 0f),
    ) else listOf(
        space(keep = 1.0f, hrtf = 1f, width = 0.9f, depth = 0.9f),
        orbit(keep = 1.0f, hrtf = 1f, speed = 0.10f),
        envelop(width = 1.0f, air = 1.0f, refl = 1.0f),
        reverb(room = 0.9f, damp = 0.3f, width = 1.0f, pre = 60f),
        haas(mix = 0.6f, delay = 34f),
        widener(width = 2.4f, bassMono = 300f),
        crossfeed(level = 1.0f),
        bass(boost = 6f, harmonics = 0.8f),
    )

    @Test
    fun extremeParameterStepsOnSameLayersStayClickFree() {
        val engine = EngineCore(sr)
        val inL = FloatArray(block); val inR = FloatArray(block)
        val outL = FloatArray(block); val outR = FloatArray(block)
        val st = Stats()
        engine.setParams(EngineParams(layers = setA(min = true), bypass = false))
        var s = 0L
        repeat(20) { tone(inL, inR, s, block); s += block; engine.render(inL, inR, outL, outR, block) }
        st.prevL = outL[block - 1]; st.prevR = outR[block - 1]
        val resetsBefore = engine.telemetry.limiterResets
        val swapsBefore = engine.telemetry.swapFades
        // Extreme step every block: min <-> max parameters on the same 8 active layers, 240 blocks (~2.6 s).
        for (b in 0 until 240) {
            engine.setParams(EngineParams(layers = setA(min = (b % 2) == 0), bypass = false))
            tone(inL, inR, s, block); s += block
            engine.render(inL, inR, outL, outR, block)
            measure(outL, outR, st)
        }
        println("V016 extreme-steps maxStep=${st.maxStep} peak=${st.peak} silent=${st.silent} swFades=${engine.telemetry.swapFades - swapsBefore} limResets=${engine.telemetry.limiterResets - resetsBefore}")
        assertEquals("aucun échantillon non fini", 0, st.nonFinite)
        assertEquals("pas de fondu de swap (mêmes couches)", 0L, engine.telemetry.swapFades - swapsBefore)
        assertEquals("pas de reset du limiteur", 0L, engine.telemetry.limiterResets - resetsBefore)
        assertEquals("aucun bloc silencieux", 0, st.silent)
        assertTrue("pas de clic sur les sauts extrêmes (maxStep=${st.maxStep})", st.maxStep < 0.08f)
        assertTrue("sortie bornée (peak=${st.peak})", st.peak <= 1.0f)
    }

    @Test
    fun silenceToFullScaleBurstAndBackIsHandledWithoutGlitch() {
        val engine = EngineCore(sr)
        val inL = FloatArray(block); val inR = FloatArray(block)
        val outL = FloatArray(block); val outR = FloatArray(block)
        val st = Stats()
        engine.setParams(EngineParams(layers = setA(min = false), bypass = false))
        var s = 0L
        // Warm-up with music.
        repeat(20) { tone(inL, inR, s, block); s += block; engine.render(inL, inR, outL, outR, block) }
        val resets = engine.telemetry.limiterResets
        // 40 blocks of digital silence.
        var silentIn = 0
        for (b in 0 until 40) {
            java.util.Arrays.fill(inL, 0f); java.util.Arrays.fill(inR, 0f)
            engine.render(inL, inR, outL, outR, block)
            for (i in 0 until block) {
                val l = outL[i]; val r = outR[i]
                if (!l.isFinite() || !r.isFinite()) st.nonFinite++
                if (!(abs(l) < 0.005f && abs(r) < 0.005f)) silentIn++
            }
        }
        // Full-scale burst (-0.5 dBFS peaks) with instant onset, then back to silence.
        st.prevL = 0f; st.prevR = 0f
        for (b in 0 until 60) {
            tone(inL, inR, s, block, gain = 2.6f)   // peaks around 0.85..1.0
            for (i in 0 until block) { inL[i] = inL[i].coerceIn(-0.94f, 0.94f); inR[i] = inR[i].coerceIn(-0.94f, 0.94f) }
            s += block
            engine.render(inL, inR, outL, outR, block)
            measure(outL, outR, st)
        }
        val burstStep = st.maxStep
        val burstPeak = st.peak
        // The source itself is cut abruptly here (last burst sample -> 0): the first two blocks
        // are only checked for finiteness/bounds; the engine's own decay must then be smooth.
        st.maxStep = 0f
        var tailPeak = 0f
        for (b in 0 until 160) {
            java.util.Arrays.fill(inL, 0f); java.util.Arrays.fill(inR, 0f)
            engine.render(inL, inR, outL, outR, block)
            if (b < 2) {
                for (i in 0 until block) {
                    val l = outL[i]; val r = outR[i]
                    if (!l.isFinite() || !r.isFinite()) st.nonFinite++
                    assertTrue("sortie bornée juste après la coupure source", abs(l) <= 1.0f && abs(r) <= 1.0f)
                }
                st.prevL = outL[block - 1]; st.prevR = outR[block - 1]
            } else {
                measure(outL, outR, st)
            }
            if (b == 159) {
                for (i in 0 until block) tailPeak = maxOf(tailPeak, abs(outL[i]), abs(outR[i]))
            }
        }
        println("V016 silence-burst silentTailSamples=$silentIn burstMaxStep=$burstStep tailMaxStep=${st.maxStep} peak=$burstPeak tailPeak=$tailPeak limResets=${engine.telemetry.limiterResets - resets}")
        assertEquals("aucune valeur non finie", 0, st.nonFinite)
        assertTrue("le burst pleine échelle reste borné (peak=$burstPeak)", burstPeak <= 1.0f)
        assertTrue("la queue de réverbération décroît sans discontinuité (maxStep=${st.maxStep})", st.maxStep < 0.02f)
        assertEquals("pas de reset du limiteur", 0L, engine.telemetry.limiterResets - resets)
        assertTrue("silence retrouvé après décroissance (tailPeak=$tailPeak)", tailPeak < 0.005f)
    }

    @Test
    fun clippedInputAndImpulseTransientsStayBoundedAndFinite() {
        val engine = EngineCore(sr)
        val inL = FloatArray(block); val inR = FloatArray(block)
        val outL = FloatArray(block); val outR = FloatArray(block)
        val st = Stats()
        engine.setParams(EngineParams(layers = setA(min = false), bypass = false, masterGainDb = 3f))
        var s = 0L
        repeat(20) { tone(inL, inR, s, block); s += block; engine.render(inL, inR, outL, outR, block) }
        val resets = engine.telemetry.limiterResets
        // Hard-clipped square wave (clipping at ±1.4 before the engine, like a saturated master) + impulses.
        for (b in 0 until 120) {
            for (i in 0 until block) {
                val idx = s + i
                val sq = if ((idx / 24) % 2 == 0L) 1.4f else -1.4f
                val imp = if (idx % 12000 == 0L) 2.0f else 0f
                inL[i] = (0.8f * sq).coerceIn(-1.6f, 1.6f) + imp
                inR[i] = (-0.7f * sq).coerceIn(-1.6f, 1.6f) + if (idx % 12000 == 600L) -imp else 0f
            }
            s += block
            engine.render(inL, inR, outL, outR, block)
            measure(outL, outR, st)
        }
        println("V016 clipping-impulses peak=${st.peak} maxStep=${st.maxStep} nonFinite=${st.nonFinite} limResets=${engine.telemetry.limiterResets - resets}")
        assertEquals("aucune valeur non finie", 0, st.nonFinite)
        assertTrue("le limiteur borne la sortie (peak=${st.peak})", st.peak <= 1.0f)
        assertEquals("pas de reset du limiteur", 0L, engine.telemetry.limiterResets - resets)
        // The output must still carry the signal (not muted by a stuck state).
        var energy = 0f
        for (i in 0 until block) energy += outL[i] * outL[i] + outR[i] * outR[i]
        assertTrue("la sortie reste active après saturation", energy > 1f)
    }
}
