package com.sonicsphere.core.engine

import com.sonicsphere.core.dsp.Biquad
import com.sonicsphere.core.dsp.FilterType
import com.sonicsphere.core.modes.ModeId
import com.sonicsphere.core.modes.Modes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

private const val SR = 48000
private const val BLOCK = 256
private const val N = SR * 3
private const val FROM = SR          // analyse from t = 1 s (skip start-up transients)
private const val WIN = SR / 10      // 100 ms windows

/** Renders [l]/[r] through [engine] in 256-frame blocks. */
private fun renderThrough(engine: EngineCore, l: FloatArray, r: FloatArray): Pair<FloatArray, FloatArray> {
    val n = l.size
    val outL = FloatArray(n)
    val outR = FloatArray(n)
    val inL = FloatArray(BLOCK)
    val inR = FloatArray(BLOCK)
    val oL = FloatArray(BLOCK)
    val oR = FloatArray(BLOCK)
    var pos = 0
    while (pos < n) {
        val bn = minOf(BLOCK, n - pos)
        System.arraycopy(l, pos, inL, 0, bn)
        System.arraycopy(r, pos, inR, 0, bn)
        engine.render(inL, inR, oL, oR, bn)
        System.arraycopy(oL, 0, outL, pos, bn)
        System.arraycopy(oR, 0, outR, pos, bn)
        pos += bn
    }
    return Pair(outL, outR)
}

/** Deterministic 3 s stereo test signal: distinct tones per side, shared bass, air and noise. */
private fun buildTestSignal(): Pair<FloatArray, FloatArray> {
    val rnd = Random(2026)
    val left = FloatArray(N) { i ->
        val t = i.toDouble() / SR
        (0.30 * sin(2 * PI * 330 * t) + 0.14 * sin(2 * PI * 100 * t) + 0.10 * sin(2 * PI * 1400 * t) +
            0.05 * sin(2 * PI * 9000 * t) + 0.02 * (rnd.nextDouble() * 2 - 1)).toFloat()
    }
    val right = FloatArray(N) { i ->
        val t = i.toDouble() / SR
        (0.28 * sin(2 * PI * 550 * t + 0.6) + 0.14 * sin(2 * PI * 100 * t) + 0.10 * sin(2 * PI * 1400 * t + 0.3) +
            0.05 * sin(2 * PI * 9000 * t + 0.2) + 0.02 * (rnd.nextDouble() * 2 - 1)).toFloat()
    }
    return Pair(left, right)
}

/**
 * Measures that the 29 catalogue modes are not cosmetic variations: each mode
 * is rendered offline through a fresh [EngineCore] and compared with measurable
 * descriptors (L/R balance motion, side/mid width, band energy, distance from
 * the bypass reference).
 */
class ModeDistinctnessTest {

    companion object {
        private val signal: Pair<FloatArray, FloatArray> by lazy { buildTestSignal() }

        /** Bypass reference rendered through an [EngineCore] configured with bypass=true. */
        private val bypassRef: Pair<FloatArray, FloatArray> by lazy {
            val e = EngineCore(SR)
            e.setParams(EngineParams(bypass = true))
            renderThrough(e, signal.first, signal.second)
        }

        /** Every catalogue mode rendered once (3 s each) and cached for all tests. */
        private val rendered: Map<ModeId, Pair<FloatArray, FloatArray>> by lazy {
            val map = LinkedHashMap<ModeId, Pair<FloatArray, FloatArray>>()
            for (spec in Modes.all) {
                val e = EngineCore(SR)
                e.setParams(Modes.paramsFor(spec.id))
                map[spec.id] = renderThrough(e, signal.first, signal.second)
            }
            map
        }

        private fun out(id: ModeId): Pair<FloatArray, FloatArray> = rendered.getValue(id)
        private fun bypass(): Pair<FloatArray, FloatArray> = bypassRef
        private fun sig(): Pair<FloatArray, FloatArray> = signal
    }

    private fun renderWith(id: ModeId, l: FloatArray, r: FloatArray): Pair<FloatArray, FloatArray> {
        val e = EngineCore(SR)
        e.setParams(Modes.paramsFor(id))
        return renderThrough(e, l, r)
    }

    // ------------------------------------------------------------------ descriptors

    /** Variance of the left/(left+right) RMS balance over 100 ms windows (motion indicator). */
    private fun balanceVariance(l: FloatArray, r: FloatArray, from: Int = FROM, to: Int = N): Double {
        val ratios = ArrayList<Double>()
        var pos = from
        while (pos + WIN <= to) {
            var sl = 0.0
            var sr = 0.0
            for (i in pos until pos + WIN) {
                sl += l[i].toDouble() * l[i]
                sr += r[i].toDouble() * r[i]
            }
            val rl = sqrt(sl)
            val rr = sqrt(sr)
            ratios.add(rl / (rl + rr + 1e-12))
            pos += WIN
        }
        val mean = ratios.average()
        return ratios.sumOf { (it - mean) * (it - mean) } / ratios.size
    }

    private fun sideMidRatio(l: FloatArray, r: FloatArray, from: Int = FROM, to: Int = N): Double {
        var side = 0.0
        var mid = 0.0
        for (i in from until to) {
            val m = 0.5 * (l[i] + r[i])
            val s = 0.5 * (l[i] - r[i])
            mid += m * m
            side += s * s
        }
        return sqrt(side / maxOf(mid, 1e-18))
    }

    private fun rmsOf(l: FloatArray, r: FloatArray, from: Int = FROM, to: Int = N): Double {
        var acc = 0.0
        for (i in from until to) acc += l[i].toDouble() * l[i] + r[i].toDouble() * r[i]
        return sqrt(acc / (2.0 * (to - from)))
    }

    private fun meanAbsDiff(l1: FloatArray, r1: FloatArray, l2: FloatArray, r2: FloatArray, from: Int = FROM, to: Int = N): Double {
        var acc = 0.0
        for (i in from until to) acc += abs(l1[i] - l2[i]) + abs(r1[i] - r2[i])
        return acc / (2.0 * (to - from))
    }

    private fun rmsDiff(l1: FloatArray, r1: FloatArray, l2: FloatArray, r2: FloatArray, from: Int = FROM, to: Int = N): Double {
        var acc = 0.0
        for (i in from until to) {
            val dl = (l1[i] - l2[i]).toDouble()
            val dr = (r1[i] - r2[i]).toDouble()
            acc += dl * dl + dr * dr
        }
        return sqrt(acc / (2.0 * (to - from)))
    }

    private fun bandEnergy(l: FloatArray, r: FloatArray, type: FilterType, freq: Float, from: Int, to: Int): Double {
        val fl = Biquad()
        fl.set(type, SR, freq, 0.7071f, 0f)
        val fr = Biquad()
        fr.set(type, SR, freq, 0.7071f, 0f)
        var acc = 0.0
        for (i in 0 until to) {
            val yl = fl.process(l[i]).toDouble()
            val yr = fr.process(r[i]).toDouble()
            if (i >= from) acc += yl * yl + yr * yr
        }
        return acc
    }

    // ------------------------------------------------------------------ motion: 3D vs 4D vs 8D vs 16D

    @Test
    fun motionModesHaveMeasurablyIncreasingBalanceMotion() {
        val (l3, r3) = out(ModeId.SPATIAL_3D)
        val (l4, r4) = out(ModeId.MOTION_4D)
        val (l8, r8) = out(ModeId.ORBIT_8D)
        val (l16, r16) = out(ModeId.MULTILAYER_16D)

        val v3 = balanceVariance(l3, r3)
        val v4 = balanceVariance(l4, r4)
        val v8 = balanceVariance(l8, r8)
        val v16 = balanceVariance(l16, r16)
        println("[distinct] balance variance: 3D=$v3 4D=$v4 8D=$v8 16D=$v16")

        assertTrue("4D MOTION (v=$v4) must move the stereo balance more than 3D SPATIAL (v=$v3)", v4 > v3 * 2.0 + 1e-5)
        assertTrue("8D ORBIT (v=$v8) must move the stereo balance more than 3D SPATIAL (v=$v3)", v8 > v3 * 4.0 + 1e-5)
        assertTrue("8D ORBIT (v=$v8) must move the balance more than 4D MOTION (v=$v4)", v8 > v4 * 1.3)
        assertTrue("16D MULTILAYER (v=$v16) must move the balance more than 3D SPATIAL (v=$v3)", v16 > v3 * 2.0 + 1e-5)

        val diff16vs8 = meanAbsDiff(l16, r16, l8, r8)
        val varRelDiff = abs(v16 - v8) / maxOf(v16, v8, 1e-9)
        println("[distinct] 16D vs 8D: meanAbsDiff=$diff16vs8, relative variance difference=$varRelDiff")
        assertTrue(
            "16D MULTILAYER must be measurably different from 8D ORBIT (meanAbsDiff=$diff16vs8, relVarDiff=$varRelDiff)",
            diff16vs8 > 0.01 || varRelDiff > 0.1,
        )
    }

    // ------------------------------------------------------------------ width: Immersive vs 3D

    @Test
    fun immersiveModeWidensMoreThan3dSpatial() {
        val (l3, r3) = out(ModeId.SPATIAL_3D)
        val (li, ri) = out(ModeId.IMMERSIVE_360)
        val ratio3d = sideMidRatio(l3, r3)
        val ratioImm = sideMidRatio(li, ri)
        println("[distinct] side/mid: 3D=$ratio3d IMMERSIVE_360=$ratioImm")
        assertTrue("IMMERSIVE_360 must carry more side energy than 3D SPATIAL ($ratioImm vs $ratio3d)", ratioImm > 0.3)
        assertTrue("IMMERSIVE_360 side/mid ($ratioImm) must exceed 3D SPATIAL side/mid ($ratio3d) by 10 %", ratioImm > ratio3d * 1.10)
    }

    /**
     * BUG (see report): SpatialUnit collapses the stereo side signal into a single
     * panned point source, so at azimuth 0 the spatial stage outputs L == R no matter
     * what "stereoKeep" / "width" is. 3D SPATIAL (focus 0, width 0.6) therefore
     * renders the stereo test signal as mono (side/mid = 0). The mode promises
     * "largeur / ouvre l'image stéréo": this test fails until SpatialUnit keeps the
     * side component after panning (outL = panned + side*keep, outR = panned - side*keep).
     */
    @Test
    fun spatial3dModePreservesStereoWidth() {
        val (l3, r3) = out(ModeId.SPATIAL_3D)
        val ratio = sideMidRatio(l3, r3)
        val inRatio = sideMidRatio(sig().first, sig().second)
        println("[distinct] 3D SPATIAL side/mid=$ratio (input side/mid=$inRatio)")
        assertTrue("3D SPATIAL must keep a stereo image (side/mid=$ratio, input side/mid=$inRatio)", ratio > 0.2)
    }

    @Test
    fun binauralModeDiffersFrom3dSpatial() {
        val (l3, r3) = out(ModeId.SPATIAL_3D)
        val (lb, rb) = out(ModeId.BINAURAL)
        val diff = rmsDiff(l3, r3, lb, rb)
        val rms3 = rmsOf(l3, r3)
        println("[distinct] BINAURAL vs 3D SPATIAL: rmsDiff=$diff (3D rms=$rms3)")
        assertTrue("BINAURAL output must differ from 3D SPATIAL (rms difference=$diff)", diff > 0.01)
        assertTrue("BINAURAL output must be audible (rms=${rmsOf(lb, rb)})", rmsOf(lb, rb) > 0.05)
    }

    // ------------------------------------------------------------------ tonal modes: BASS vs EQ, TREBLE vs ORIGINAL

    @Test
    fun bassModeBoostsLowBandMoreThanEqualizer() {
        val n = SR * 2
        val rndL = Random(77)
        val rndR = Random(78)
        val l = FloatArray(n) { i ->
            (0.35 * sin(2.0 * PI * 80 * i / SR) + 0.10 * sin(2.0 * PI * 2000 * i / SR) + 0.04 * (rndL.nextDouble() * 2 - 1)).toFloat()
        }
        val r = FloatArray(n) { i ->
            (0.35 * sin(2.0 * PI * 80 * i / SR) + 0.10 * sin(2.0 * PI * 2100 * i / SR + 0.7) + 0.04 * (rndR.nextDouble() * 2 - 1)).toFloat()
        }
        val (bassL, bassR) = renderWith(ModeId.BASS, l, r)
        val (eqL, eqR) = renderWith(ModeId.EQUALIZER, l, r)
        val eBass = bandEnergy(bassL, bassR, FilterType.LOWPASS, 150f, SR, n)
        val eEq = bandEnergy(eqL, eqR, FilterType.LOWPASS, 150f, SR, n)
        println("[distinct] low-band energy (<150 Hz): BASS=$eBass EQUALIZER=$eEq ratio=${eBass / eEq}")
        assertTrue("BASS mode must carry clearly more low-band energy than EQUALIZER (ratio=${eBass / eEq})", eBass > eEq * 1.25)
    }

    @Test
    fun trebleModeBoostsHighBandVersusOriginal() {
        val n = SR * 2
        val l = FloatArray(n) { i ->
            (0.2 * sin(2.0 * PI * 440 * i / SR) + 0.08 * sin(2.0 * PI * 9000 * i / SR) + 0.03 * sin(2.0 * PI * 6500 * i / SR)).toFloat()
        }
        val r = l.copyOf()
        val (origL, origR) = renderWith(ModeId.ORIGINAL, l, r)
        val (trebL, trebR) = renderWith(ModeId.TREBLE, l, r)
        val eOrig = bandEnergy(origL, origR, FilterType.HIGHPASS, 6000f, SR, n)
        val eTreb = bandEnergy(trebL, trebR, FilterType.HIGHPASS, 6000f, SR, n)
        println("[distinct] high-band energy (>6 kHz): ORIGINAL=$eOrig TREBLE=$eTreb ratio=${eTreb / eOrig}")
        assertTrue("TREBLE mode must carry clearly more high-band energy than ORIGINAL (ratio=${eTreb / eOrig})", eTreb > eOrig * 1.25)
    }

    // ------------------------------------------------------------------ every mode audible, every effect covered

    @Test
    fun everyModeProducesAudibleDifferenceFromBypass() {
        val (bl, br) = bypass()
        val failures = ArrayList<String>()
        for (spec in Modes.all) {
            if (spec.id == ModeId.ORIGINAL) continue
            val (l, r) = out(spec.id)
            val d = meanAbsDiff(l, r, bl, br)
            println("[distinct] ${spec.id}: meanAbsDiff vs bypass = $d")
            if (d <= 1e-4) failures.add("${spec.id} (diff=$d)")
        }
        assertTrue("Every non-bypass mode must differ audibly from bypass: $failures", failures.isEmpty())

        // ORIGINAL is the bypass reference: it must match the bypass render.
        val (ol, or) = out(ModeId.ORIGINAL)
        assertTrue("ORIGINAL mode must match the bypass reference", meanAbsDiff(ol, or, bl, br) < 1e-6)
    }

    @Test
    fun everyEffectTypeIsCoveredByTheCatalogue() {
        assertEquals("catalogue size", 29, Modes.all.size)
        val covered = Modes.all.flatMap { it.layers }.map { it.type }.toSet()
        val missing = EffectType.entries.filter { it !in covered }
        println("[distinct] EffectTypes used by the catalogue: ${covered.size}/${EffectType.entries.size}; missing=$missing")
        assertTrue("Every EffectType must be used by at least one built-in mode (missing: $missing)", missing.isEmpty())

        for (spec in Modes.all) {
            assertTrue("${spec.id} must have a name", spec.name.isNotBlank())
            assertTrue("${spec.id} must have a description", spec.description.isNotBlank())
            assertTrue("${spec.id} must document how it works", spec.howItWorks.isNotBlank())
            assertTrue("${spec.id} must document its limits", spec.limits.isNotBlank())
            if (spec.id != ModeId.ORIGINAL && spec.id != ModeId.CUSTOM) {
                assertTrue("${spec.id} must be built from real layers", spec.layers.isNotEmpty())
            }
            if (spec.id == ModeId.IMMERSIVE_360) {
                assertTrue("IMMERSIVE_360 must carry a non-Dolby disclaimer", !spec.disclaimer.isNullOrBlank() && spec.disclaimer!!.contains("Dolby"))
            }
        }
        assertEquals("ORIGINAL must be the only bypass mode", listOf(ModeId.ORIGINAL), Modes.all.filter { it.bypass }.map { it.id })
        assertEquals("ORIGINAL must have no layers", 0, Modes.spec(ModeId.ORIGINAL).layers.size)
        assertEquals("CUSTOM must have no hard-coded layers", 0, Modes.spec(ModeId.CUSTOM).layers.size)

        // CUSTOM + addLayer: layers can be added freely and processed by the engine.
        var custom = Modes.addLayer(emptyList(), EffectType.BASS_ENHANCE, 0.8f)
        custom = Modes.addLayer(custom, EffectType.STEREO_WIDENING, 0.5f)
        assertEquals("two custom layers", 2, custom.size)
        assertEquals("custom layer ids must be unique", 2, custom.map { it.id }.toSet().size)

        val engine = EngineCore(SR)
        engine.setParams(Modes.paramsFor(ModeId.CUSTOM, customLayers = custom))
        val (inL, inR) = sig()
        val (outL, outR) = renderThrough(engine, inL, inR)
        assertTrue("custom layers output must be finite", outL.all { it.isFinite() } && outR.all { it.isFinite() })
        assertTrue("custom layers output must stay under the ceiling", outL.all { abs(it) <= 0.98f + 1e-4f } && outR.all { abs(it) <= 0.98f + 1e-4f })
        val (bl, br) = bypass()
        assertTrue("custom layers must audibly change the signal", meanAbsDiff(outL, outR, bl, br) > 1e-4)
    }
}
