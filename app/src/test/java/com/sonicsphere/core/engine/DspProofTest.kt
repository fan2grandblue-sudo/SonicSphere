package com.sonicsphere.core.engine

import com.sonicsphere.core.modes.ModeId
import com.sonicsphere.core.modes.Modes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v0.4 measurable DSP proofs: frequency response, bypass, clipping safety and
 * differentiation of the five spatial modes exposed by the Plasma HTML pages.
 * Everything is measured on the real [EngineCore] output, not on parameters.
 */
class DspProofTest {

    private val sr = 48000
    private val block = 256

    private fun eq(vararg bands: Pair<Int, Float>) = LayerConfig(
        id = "eq", type = EffectType.CUSTOM_EQ, mix = 1f, enabled = true,
        params = bands.associate { "band${it.first}" to it.second },
    )

    /** Renders a mono sine through [layers] and returns the measured stereo gain in dB. */
    private fun sineGainDb(layers: List<LayerConfig>, freq: Float, amp: Float = 0.05f): Float {
        val engine = EngineCore(sr)
        engine.setParams(EngineParams(layers = layers, bypass = false))
        val inL = FloatArray(block); val inR = FloatArray(block); val outL = FloatArray(block); val outR = FloatArray(block)
        var phase = 0.0
        var inE = 0.0
        var outE = 0.0
        val warm = 90
        val measure = 140
        for (b in 0 until warm + measure) {
            for (i in 0 until block) {
                val v = (amp * sin(phase)).toFloat()
                phase += 2.0 * PI * freq / sr
                inL[i] = v; inR[i] = v
            }
            engine.render(inL, inR, outL, outR, block)
            if (b >= warm) for (i in 0 until block) {
                assertTrue("non-finite output at $freq Hz", outL[i].isFinite() && outR[i].isFinite())
                inE += inL[i].toDouble() * inL[i]
                outE += outL[i].toDouble() * outL[i] + outR[i].toDouble() * outR[i]
            }
        }
        // With unity gain each output channel equals the mono input: total output energy = 2 * input energy.
        return (10.0 * log10((outE / 2.0) / inE)).toFloat()
    }

    @Test
    fun graphicEqBoostIsMeasurableAtItsBandAndNeutralElsewhere() {
        val layers = listOf(eq(1 to 6f))
        val g62 = sineGainDb(layers, 62f)
        val g1k = sineGainDb(layers, 1000f)
        assertTrue("62 Hz boost should be ≈ +6 dB (measured $g62 dB)", g62 in 4.0f..8.0f)
        assertTrue("1 kHz must stay near unity (measured $g1k dB)", abs(g1k) < 1.2f)
        val cut = sineGainDb(listOf(eq(1 to -6f)), 62f)
        assertTrue("62 Hz cut should be ≈ -6 dB (measured $cut dB)", cut in -8.0f..-4.0f)
    }

    @Test
    fun subHarmonicBassRaisesLowEndWithoutBoostingHighs() {
        val layers = listOf(
            LayerConfig(id = "bass", type = EffectType.BASS_ENHANCE, mix = 1f, params = mapOf("boost" to 6f, "harmonics" to 0.3f)),
        )
        val low = sineGainDb(layers, 55f)
        val high = sineGainDb(layers, 5000f)
        assertTrue("55 Hz must be boosted (measured $low dB)", low > 2.0f)
        assertTrue("5 kHz must stay near unity (measured $high dB)", abs(high) < 1.5f)
        assertTrue("low-end gain must exceed high gain by ≥ 2 dB", low - high > 2.0f)
    }

    @Test
    fun vocalClarityRaisesPresenceMoreThanBass() {
        val layers = listOf(
            LayerConfig(id = "clarity", type = EffectType.VOCAL_CLARITY, mix = 1f, params = mapOf("presence" to 6f, "warmth" to 0f, "deharsh" to 0.6f)),
        )
        val presence = sineGainDb(layers, 2800f)
        val bass = sineGainDb(layers, 80f)
        assertTrue("2.8 kHz presence must rise (measured $presence dB)", presence > 1.5f)
        assertTrue("80 Hz must not be lifted (measured $bass dB)", bass < 1.5f)
        assertTrue("presence must exceed bass by ≥ 1.5 dB", presence - bass > 1.5f)
    }

    @Test
    fun tubeWarmthTiltIsLowTiltedAndHighSoftened() {
        val curve = floatArrayOf(2f, 2.5f, 2.5f, 2f, 1f, 0.5f, -0.5f, -1f, -1.5f, -2f)
        val layers = listOf(
            LayerConfig(id = "warmth", type = EffectType.CUSTOM_EQ, mix = 1f, params = curve.mapIndexed { i, v -> "band$i" to v }.toMap()),
        )
        val low = sineGainDb(layers, 62f)
        val high = sineGainDb(layers, 16000f)
        assertTrue("62 Hz should be lifted (measured $low dB)", low > 0.8f)
        assertTrue("16 kHz should be lowered (measured $high dB)", high < -0.5f)
        assertTrue("low tilt must exceed high tilt by ≥ 1.5 dB", low - high > 1.5f)
    }

    @Test
    fun studioWidenerIncreasesStereoWidth() {
        fun sideToMid(layers: List<LayerConfig>): Float {
            val engine = EngineCore(sr)
            engine.setParams(EngineParams(layers = layers, bypass = false))
            val inL = FloatArray(block); val inR = FloatArray(block); val outL = FloatArray(block); val outR = FloatArray(block)
            var ph1 = 0.0
            var ph2 = 0.0
            var side = 0.0
            var mid = 0.0
            for (b in 0 until 220) {
                for (i in 0 until block) {
                    // Narrow (strongly correlated) stereo image: the case the widener is designed for.
                    inL[i] = (0.08 * sin(ph1)).toFloat()
                    inR[i] = (0.076 * sin(ph1) + 0.006 * sin(ph2)).toFloat()
                    ph1 += 2.0 * PI * 440.0 / sr
                    ph2 += 2.0 * PI * 660.0 / sr
                }
                engine.render(inL, inR, outL, outR, block)
                if (b >= 80) for (i in 0 until block) {
                    val m = (outL[i] + outR[i]) * 0.5
                    val s = (outL[i] - outR[i]) * 0.5
                    mid += m.toDouble() * m
                    side += s.toDouble() * s
                }
            }
            assertTrue("non-finite widener output", side.isFinite() && mid.isFinite())
            return (side / maxOf(mid, 1e-12)).toFloat()
        }
        val dry = sideToMid(emptyList())
        val wide = sideToMid(
            listOf(
                LayerConfig(
                    id = "widener", type = EffectType.STEREO_WIDENING, mix = 0.88f,
                    params = mapOf("width" to 1.9f, "bassMono" to 140f, "protectMono" to 1f),
                ),
            ),
        )
        assertTrue("widener must increase the side/mid ratio (dry=$dry, wide=$wide)", wide > dry * 1.05f)
    }

    @Test
    fun bypassIsBitExactWhateverTheLayersAndMasterGain() {
        val engine = EngineCore(sr)
        val heavy = Modes.spec(ModeId.IMMERSIVE_360).layers + Modes.spec(ModeId.ORBIT_8D).layers + Modes.spec(ModeId.MULTILAYER_16D).layers
        engine.setParams(EngineParams(layers = heavy, bypass = true, masterGainDb = 12f))
        val inL = FloatArray(block); val inR = FloatArray(block); val outL = FloatArray(block); val outR = FloatArray(block)
        var state = 123456789L
        for (b in 0 until 40) {
            for (i in 0 until block) {
                state = state * 6364136223846793005L + 1442695040888963407L
                inL[i] = ((state shr 40).toInt() / 8388608f) * 0.4f
                state = state * 6364136223846793005L + 1442695040888963407L
                inR[i] = ((state shr 40).toInt() / 8388608f) * 0.4f
            }
            engine.render(inL, inR, outL, outR, block)
            if (b >= 10) for (i in 0 until block) {
                assertEquals("bypass must be bit-exact on L", inL[i], outL[i], 0f)
                assertEquals("bypass must be bit-exact on R", inR[i], outR[i], 0f)
            }
        }
    }

    @Test
    fun extremeStackAndMasterGainNeverClip() {
        val layers = listOf(
            eq(0 to 9f, 1 to 9f, 2 to 9f, 3 to 9f, 4 to 9f, 5 to 9f, 6 to 9f, 7 to 9f, 8 to 9f, 9 to 9f),
            LayerConfig(id = "bass", type = EffectType.BASS_ENHANCE, mix = 1f, params = mapOf("boost" to 9f, "harmonics" to 1f)),
            LayerConfig(id = "clarity", type = EffectType.VOCAL_CLARITY, mix = 1f, params = mapOf("presence" to 6f, "warmth" to 4f, "deharsh" to 0f)),
            LayerConfig(id = "wide", type = EffectType.STEREO_WIDENING, mix = 1f, params = mapOf("width" to 2.5f, "bassMono" to 140f, "protectMono" to 1f)),
            LayerConfig(id = "comp", type = EffectType.COMPRESSOR, mix = 1f, params = mapOf("threshold" to -40f, "ratio" to 12f, "attack" to 1f, "release" to 60f, "knee" to 0f, "makeup" to 12f)),
        )
        val engine = EngineCore(sr)
        engine.setParams(EngineParams(layers = layers, masterGainDb = 12f, masterIntensity = 1.5f, limiterCeiling = 0.97f, limiterReleaseMs = 140f))
        val inL = FloatArray(block); val inR = FloatArray(block); val outL = FloatArray(block); val outR = FloatArray(block)
        var peak = 0f
        var energy = 0.0
        var phase = 0.0
        var samples = 0
        for (b in 0 until 420) { // ~2.2 s, including a burst and a silent tail
            val gate = if (b in 200..260) 0f else 1f
            for (i in 0 until block) {
                val v = (0.5f * gate * (0.7 * sin(phase) + 0.3 * sin(phase * 2.01))).toFloat()
                phase += 2.0 * PI * 997.0 / sr
                inL[i] = v; inR[i] = (v * 0.9f)
            }
            engine.render(inL, inR, outL, outR, block)
            for (i in 0 until block) {
                assertTrue("non-finite output", outL[i].isFinite() && outR[i].isFinite())
                val a = maxOf(abs(outL[i]), abs(outR[i]))
                if (a > peak) peak = a
                if (b < 200) {
                    energy += outL[i].toDouble() * outL[i] + outR[i].toDouble() * outR[i]
                    samples += 2
                }
            }
        }
        val rms = sqrt(energy / maxOf(1, samples))
        assertTrue("output must stay within 0 dBFS (peak=$peak)", peak <= 1.0f)
        assertTrue("processed signal must remain audible (rms=$rms)", rms > 0.03)
        // After a long silent tail the limiter and compressor must have released: no sustained DC or oscillation.
        // The first blocks are excluded because the limiter look-ahead buffer still flushes the last samples.
        var tailPeak = 0f
        java.util.Arrays.fill(inL, 0f); java.util.Arrays.fill(inR, 0f)
        repeat(240) { b ->
            engine.render(inL, inR, outL, outR, block)
            if (b >= 80) for (i in 0 until block) {
                assertTrue("non-finite tail", outL[i].isFinite() && outR[i].isFinite())
                tailPeak = maxOf(tailPeak, abs(outL[i]), abs(outR[i]))
            }
        }
        assertTrue("output must fall silent after the zero-input tail (tailPeak=$tailPeak)", tailPeak < 0.001f)
    }

    /** Renders 3 s of a stereo signal (330 Hz left, 550 Hz + 110 Hz right) and returns interleaved L/R. */
    private fun renderStereo(engine: EngineCore, seconds: Float): Pair<FloatArray, FloatArray> {
        val blocks = (seconds * sr / block).toInt()
        val total = blocks * block
        val outAllL = FloatArray(total)
        val outAllR = FloatArray(total)
        val inL = FloatArray(block); val inR = FloatArray(block); val outL = FloatArray(block); val outR = FloatArray(block)
        var p1 = 0.0; var p2 = 0.0; var p3 = 0.0
        for (b in 0 until blocks) {
            for (i in 0 until block) {
                inL[i] = (0.12 * sin(p1) + 0.03 * sin(p2)).toFloat()
                inR[i] = (0.10 * sin(p2) + 0.06 * sin(p3)).toFloat()
                p1 += 2.0 * PI * 330.0 / sr
                p2 += 2.0 * PI * 550.0 / sr
                p3 += 2.0 * PI * 110.0 / sr
            }
            engine.render(inL, inR, outL, outR, block)
            System.arraycopy(outL, 0, outAllL, b * block, block)
            System.arraycopy(outR, 0, outAllR, b * block, block)
        }
        return Pair(outAllL, outAllR)
    }

    @Test
    fun fivePlasmaSpatialModesAreDistinctAndOrbitMovesTheImage() {
        val ids = listOf(ModeId.SPATIAL_3D, ModeId.MOTION_4D, ModeId.ORBIT_8D, ModeId.MULTILAYER_16D, ModeId.IMMERSIVE_360)
        val outputs = LinkedHashMap<ModeId, FloatArray>()
        for (id in ids) {
            val engine = EngineCore(sr)
            engine.setParams(EngineParams(layers = Modes.spec(id).layers, bypass = false))
            val (l, r) = renderStereo(engine, 3.0f)
            // Stability + signal present.
            for (i in 0 until l.size) assertTrue("non-finite output for $id", l[i].isFinite() && r[i].isFinite())
            val rms = sqrt(l.fold(0.0) { a, v -> a + v * v } / l.size)
            assertTrue("$id produced silence (rms=$rms)", rms > 0.01)
            // Interleave L/R so the comparison sees both channels.
            val inter = FloatArray(l.size * 2)
            for (i in 0 until l.size) { inter[2 * i] = l[i]; inter[2 * i + 1] = r[i] }
            outputs[id] = inter
        }
        // Pairwise measurable difference on the second half (after warm-up).
        for (i in 0 until ids.size) for (j in i + 1 until ids.size) {
            val a = outputs.getValue(ids[i]); val b = outputs.getValue(ids[j])
            val from = a.size / 2
            var diff = 0.0
            for (k in from until a.size) diff += abs(a[k] - b[k])
            diff /= (a.size - from)
            assertTrue("${ids[i]} and ${ids[j]} must differ measurably (mean |Δ|=$diff)", diff > 0.002)
        }
        // ORBIT_8D must really move the stereo image over time (balance spread across 0.25 s windows).
        val orbitEngine = EngineCore(sr)
        orbitEngine.setParams(EngineParams(layers = Modes.spec(ModeId.ORBIT_8D).layers, bypass = false))
        val (ol, or) = renderStereo(orbitEngine, 3.0f)
        val win = (0.25f * sr).toInt()
        val start = ol.size / 3
        var minBal = Float.MAX_VALUE
        var maxBal = -Float.MAX_VALUE
        var w = start
        while (w + win <= ol.size) {
            var eL = 0.0
            var eR = 0.0
            for (k in w until w + win) { eL += ol[k].toDouble() * ol[k]; eR += or[k].toDouble() * or[k] }
            val bal = ((eR - eL) / maxOf(eL + eR, 1e-12)).toFloat()
            if (bal < minBal) minBal = bal
            if (bal > maxBal) maxBal = bal
            w += win
        }
        assertTrue("ORBIT_8D must move the image (balance range ${maxBal - minBal})", maxBal - minBal > 0.05f)
    }
}
