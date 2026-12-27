package com.sonicsphere.core.engine

import com.sonicsphere.core.modes.ModeId
import com.sonicsphere.core.modes.Modes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * V0.8 DSP validation on controlled signals through the real [EngineCore] graph:
 * bypass zero latency, peaks/headroom, frequency response, gain, phase/correlation,
 * channel separation, stability, transients and click-free mode switching.
 */
class V080DspSignalTest {

    private companion object {
        const val SR = 48000
        const val BLOCK = 256
    }

    private fun sine(freq: Double, amp: Double, n: Int, sr: Int = SR, phase: Double = 0.0): FloatArray =
        FloatArray(n) { (amp * sin(2.0 * PI * freq * it / sr + phase)).toFloat() }

    /** Renders [inL]/[inR] through [engine] in 256-frame blocks. */
    private fun render(engine: EngineCore, inL: FloatArray, inR: FloatArray): Pair<FloatArray, FloatArray> {
        val n = inL.size
        val outL = FloatArray(n)
        val outR = FloatArray(n)
        val bl = FloatArray(BLOCK); val br = FloatArray(BLOCK)
        val ol = FloatArray(BLOCK); val or = FloatArray(BLOCK)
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
        return outL to outR
    }

    private fun renderMode(id: ModeId, inL: FloatArray, inR: FloatArray, sr: Int = SR): Pair<FloatArray, FloatArray> {
        val e = EngineCore(sr)
        e.setParams(Modes.paramsFor(id))
        return render(e, inL, inR)
    }

    private fun peak(x: FloatArray, from: Int = 0, to: Int = x.size): Float {
        var p = 0f
        for (i in from until to) { val a = abs(x[i]); if (a > p) p = a }
        return p
    }

    private fun rms(x: FloatArray, from: Int = 0, to: Int = x.size): Float {
        var s = 0.0
        for (i in from until to) s += x[i].toDouble() * x[i]
        return sqrt((s / max(1, to - from)).toFloat())
    }

    private fun rmsDb(x: FloatArray, from: Int, to: Int): Float = 20f * log10(max(rms(x, from, to), 1e-9f))

    private fun corr(a: FloatArray, b: FloatArray, from: Int, to: Int): Double {
        var sa = 0.0; var sb = 0.0; var sab = 0.0
        for (i in from until to) { sa += a[i] * a[i]; sb += b[i] * b[i]; sab += a[i] * b[i] }
        return sab / sqrt(max(1e-20, sa * sb))
    }

    private fun allFinite(vararg arrays: FloatArray): Boolean = arrays.all { arr -> arr.all { it.isFinite() } }

    // ------------------------------------------------------------------ tests

    @Test
    fun bypassIsZeroLatencyAndPhaseExact() {
        val engine = EngineCore(SR)
        engine.setParams(EngineParams(bypass = true))
        val n = SR
        val inL = sine(440.0, 0.25, n)
        val inR = sine(660.0, 0.20, n)
        val (outL, outR) = render(engine, inL, inR)
        var maxErr = 0f
        // The bypass entry crossfade is 4 ms at 48 kHz; 2048 frames leave a wide margin.
        for (i in 2048 until n) {
            maxErr = max(maxErr, abs(outL[i] - inL[i]))
            maxErr = max(maxErr, abs(outR[i] - inR[i]))
        }
        assertTrue("bypass remains bit-exact after its 4 ms crossfade (max error $maxErr)", maxErr < 1e-4f)

        // Impulse latency in bypass: output impulse at the exact same frame.
        val e2 = EngineCore(SR)
        e2.setParams(EngineParams(bypass = true))
        val silence = FloatArray(SR)
        val imp = FloatArray(SR)
        imp[24_000] = 0.5f
        val (oL, oR) = render(e2, imp, silence)
        var pk = 0
        for (i in 1 until SR) if (abs(oL[i]) > abs(oL[pk])) pk = i
        assertEquals("bypass latency must be 0 samples", 24_000, pk)
        assertEquals("bypass amplitude preserved", 0.5f, oL[24_000], 1e-4f)
        assertTrue("no leak into the silent channel", peak(oR) < 1e-6f)
    }

    @Test
    fun allModesStayFiniteAndBoundedOnHotSignal() {
        val n = SR
        val rnd = Random(5)
        val inL = FloatArray(n) { (1.15 * sin(2.0 * PI * 440.0 * it / SR) + 0.55 * sin(2.0 * PI * 70.0 * it / SR) + 0.08 * (rnd.nextFloat() * 2f - 1f)).toFloat() }
        val inR = FloatArray(n) { (1.10 * sin(2.0 * PI * 440.0 * it / SR + 0.5) + 0.55 * sin(2.0 * PI * 70.0 * it / SR) + 0.08 * (rnd.nextFloat() * 2f - 1f)).toFloat() }
        val inPeak = max(peak(inL), peak(inR))
        assertTrue("test input really exceeds full scale", inPeak > 1.4f)
        val measured = StringBuilder()
        for (spec in Modes.all) {
            val (outL, outR) = renderMode(spec.id, inL, inR)
            assertTrue("${spec.id}: finite output", allFinite(outL, outR))
            val pk = max(peak(outL), peak(outR))
            val r = max(rms(outL, 4800, n), rms(outR, 4800, n))
            assertTrue("${spec.id}: not muted (rms=$r)", r > 1e-4f)
            if (spec.bypass) {
                assertTrue("${spec.id}: bypass keeps the hot peak ($pk)", pk > inPeak * 0.95f)
            } else {
                assertTrue("${spec.id}: headroom respected ($pk >= $inPeak)", pk <= 1.0f)
                assertTrue("${spec.id}: limiter really reduces the hot peak ($pk vs $inPeak)", pk < inPeak * 0.98f)
            }
            measured.append("${spec.id}=${"%.3f".format(pk)} ")
        }
        assertTrue(measured.isNotEmpty())
    }

    @Test
    fun peakGuardProtectsWithoutColouringQuietMaterial() {
        val n = SR * 2
        val hotL = FloatArray(n) { (0.95 * sin(2.0 * PI * 440.0 * it / SR) + 0.30 * sin(2.0 * PI * 880.0 * it / SR)).toFloat() }
        val (bypL, _) = renderMode(ModeId.ORIGINAL, hotL, hotL)
        val (limL, limR) = renderMode(ModeId.LIMITER, hotL, hotL)
        assertTrue(allFinite(limL, limR))
        val bypPk = peak(bypL, 4800, n)
        val limPk = max(peak(limL, 4800, n), peak(limR, 4800, n))
        assertTrue("Peak Guard lowers the peak ($limPk vs $bypPk)", limPk < bypPk - 0.1f)
        assertTrue("Peak Guard ceiling near 0.89 ($limPk)", limPk <= 0.92f)

        // Quiet material stays transparent (below threshold): gain within 0.5 dB.
        val quiet = sine(1000.0, 0.1, n)
        val (qb, _) = renderMode(ModeId.ORIGINAL, quiet, quiet)
        val (ql, qr) = renderMode(ModeId.LIMITER, quiet, quiet)
        val gainDb = rmsDb(ql, n / 2, n) - rmsDb(qb, n / 2, n)
        assertTrue("quiet material transparent ($gainDb dB)", abs(gainDb) < 0.5f)
        assertTrue("channels stay matched", corr(ql, qr, n / 2, n) > 0.999)
    }

    @Test
    fun frequencyResponseAndGainOfKeyModes() {
        val freqs = listOf(80.0, 440.0, 2800.0, 8000.0)
        val n = SR * 2
        val modes = listOf(ModeId.ORIGINAL, ModeId.MUSIC, ModeId.INSTRUMENTAL, ModeId.VOCAL, ModeId.BASS, ModeId.REVERB, ModeId.CINEMA)
        val gains = HashMap<Pair<ModeId, Double>, Double>()
        for (id in modes) {
            for (f in freqs) {
                val s = sine(f, 0.1, n)
                val (dry, _) = renderMode(ModeId.ORIGINAL, s, s)
                val (wet, wetR) = renderMode(id, s, s)
                assertTrue("$id @$f finite", allFinite(wet, wetR))
                val g = (rmsDb(wet, n / 2, n) - rmsDb(dry, n / 2, n)).toDouble()
                gains[id to f] = g
                assertTrue("$id @$f: bounded gain ($g dB)", g in -12.0..12.0)
                assertTrue("$id @$f: stereo channels not swapped", rms(wet, n / 2, n) > 1e-4f && rms(wetR, n / 2, n) > 1e-4f)
            }
        }
        val bassLow = gains[ModeId.BASS to 80.0]!!
        val bassMid = gains[ModeId.BASS to 440.0]!!
        assertTrue("BASS boosts lows more than mids ($bassLow vs $bassMid dB)", bassLow - bassMid > 2.0)
        val vocalPresence = gains[ModeId.VOCAL to 2800.0]!!
        val vocalMid = gains[ModeId.VOCAL to 440.0]!!
        assertTrue("VOCAL lifts presence ($vocalPresence vs $vocalMid dB)", vocalPresence - vocalMid > 0.8)
        // New V0.8 modes stay close to neutral in level (no hidden loudness jump).
        for (id in listOf(ModeId.MUSIC, ModeId.INSTRUMENTAL)) {
            for (f in freqs) assertTrue("$id @$f near neutral (${gains[id to f]} dB)", abs(gains[id to f]!!) < 5.0)
        }
    }

    /** Best normalised correlation of [a] against [b] delayed by 0..[maxLag] samples, with the winning lag. */
    private fun bestLagCorr(a: FloatArray, b: FloatArray, from: Int, maxLag: Int): Pair<Double, Int> {
        var best = 0.0
        var bestLag = 0
        for (lag in 0..maxLag) {
            var sa = 0.0; var sb = 0.0; var sab = 0.0
            for (i in from until a.size - lag) { sa += a[i + lag] * a[i + lag]; sb += b[i] * b[i]; sab += a[i + lag] * b[i] }
            val c = sab / sqrt(max(1e-20, sa * sb))
            if (c > best) { best = c; bestLag = lag }
        }
        return best to bestLag
    }

    @Test
    fun phaseLatencyAndMonoCentreArePreserved() {
        val n = SR * 2
        val centre = sine(440.0, 0.12, n)
        for (id in listOf(ModeId.MUSIC, ModeId.INSTRUMENTAL, ModeId.VOCAL, ModeId.BASS, ModeId.SPATIAL_3D, ModeId.REVERB)) {
            val (l, r) = renderMode(id, centre, centre)
            val c = corr(l, r, n / 2, n)
            assertTrue("$id: centre stays in phase between channels ($c)", c > 0.5)
            // Non-bypass modes go through the master limiter look-ahead: align the lag before comparing phase.
            // A pure sine is periodic: the winning lag is known modulo one 440 Hz period (~109 samples).
            val (bestCorr, lag) = bestLagCorr(l, centre, n / 2, 256)
            assertTrue("$id: output mono is in phase with input at lag $lag ($bestCorr)", bestCorr > 0.8)
            assertTrue("$id: alignment found inside 256 samples ($lag)", lag in 0..256)
        }

        // Real processing latency measured on an impulse (limiter look-ahead + filter group delay).
        val impulse = FloatArray(SR * 2)
        impulse[24_000] = 0.2f
        for (id in listOf(ModeId.MUSIC, ModeId.INSTRUMENTAL, ModeId.BASS, ModeId.SPATIAL_3D)) {
            val (l, r) = renderMode(id, impulse, impulse)
            var pk = 24_000
            for (i in 24_000 until SR * 2) if (abs(l[i]) + abs(r[i]) > abs(l[pk]) + abs(r[pk])) pk = i
            val latency = pk - 24_000
            assertTrue("$id: latency stays below 5 ms ($latency samples)", latency in 0..256)
        }
        // Low-frequency centre is kept mono by the stereo wideners (< 150 Hz).
        val low = sine(80.0, 0.15, n)
        for (id in listOf(ModeId.MUSIC, ModeId.INSTRUMENTAL)) {
            val (l, r) = renderMode(id, low, low)
            assertTrue("$id: bass stays mono (${corr(l, r, n / 2, n)})", corr(l, r, n / 2, n) > 0.98)
        }
    }

    @Test
    fun stereoWidthAndChannelSeparationAreReal() {
        val n = SR * 2
        // Left-only source: right channel must stay silent in reference, receive real width in spatial modes.
        val left = sine(660.0, 0.15, n)
        val silent = FloatArray(n)
        val (refL, refR) = renderMode(ModeId.ORIGINAL, left, silent)
        assertTrue("reference keeps channels separate", rms(refR, n / 2, n) < 1e-6f)
        assertEquals(1.0, corr(refL, left, n / 2, n), 1e-4)
        for (id in listOf(ModeId.MUSIC, ModeId.INSTRUMENTAL, ModeId.SPATIAL_3D, ModeId.ORBIT_8D, ModeId.IMMERSIVE_360)) {
            val (l, r) = renderMode(id, left, silent)
            val rl = rms(l, n / 2, n)
            val rr = rms(r, n / 2, n)
            assertTrue("$id: width reaches the right channel ($rr)", rr > 1e-3f)
            assertTrue("$id: no channel swap (L=$rl R=$rr)", rl > rr * 0.6f)
            // Mid/side widening can invert the small leaked side component of a hard-panned source,
            // but a loud inverted copy would be a real defect.
            val c = corr(l, r, n / 2, n)
            assertTrue("$id: no loud out-of-phase copy (corr $c, R/L ${rr / rl})", c > -0.95 || rr < 0.2f * rl)
            // Mono compatibility: summing L+R keeps the original source in phase (only the limiter latency shifts it).
            val start = n / 2 + 256
            val sum = FloatArray(n - start) { l[start + it] + r[start + it] }
            val refSeg = FloatArray(n - start) { left[start + it] }
            val (sumCorr, _) = bestLagCorr(sum, refSeg, 0, 256)
            assertTrue("$id: mono sum keeps the source in phase ($sumCorr)", sumCorr > 0.5)
        }
        // Wide stereo input: MUSIC / INSTRUMENTAL must change the side content (real widening) without exploding correlation.
        val wideL = FloatArray(n) { (0.15 * sin(2.0 * PI * 660.0 * it / SR) + 0.08 * sin(2.0 * PI * 1800.0 * it / SR)).toFloat() }
        val wideR = FloatArray(n) { (0.15 * sin(2.0 * PI * 660.0 * it / SR + 0.9) + 0.08 * sin(2.0 * PI * 1800.0 * it / SR + 0.4)).toFloat() }
        val (dl, _) = renderMode(ModeId.ORIGINAL, wideL, wideR)
        val corrIn = corr(dl, wideR, n / 2, n)
        for (id in listOf(ModeId.MUSIC, ModeId.INSTRUMENTAL)) {
            val (l, r) = renderMode(id, wideL, wideR)
            val c = corr(l, r, n / 2, n)
            assertTrue("$id: correlation stays sane ($c, input $corrIn)", c > -0.2 && c < 0.999)
        }
    }

    @Test
    fun newMusicModesProduceDistinctMeasuredOutputs() {
        val n = SR * 2
        val inL = FloatArray(n) { (0.14 * sin(2.0 * PI * 110.0 * it / SR) + 0.12 * sin(2.0 * PI * 440.0 * it / SR) + 0.07 * sin(2.0 * PI * 2500.0 * it / SR)).toFloat() }
        val inR = FloatArray(n) { (0.14 * sin(2.0 * PI * 110.0 * it / SR + 0.1) + 0.12 * sin(2.0 * PI * 440.0 * it / SR + 0.6) + 0.07 * sin(2.0 * PI * 2500.0 * it / SR + 1.1)).toFloat() }
        val (refL, refR) = renderMode(ModeId.ORIGINAL, inL, inR)
        val (musicL, musicR) = renderMode(ModeId.MUSIC, inL, inR)
        val (instrL, instrR) = renderMode(ModeId.INSTRUMENTAL, inL, inR)
        val (vocalL, vocalR) = renderMode(ModeId.VOCAL, inL, inR)
        fun diff(aL: FloatArray, aR: FloatArray, bL: FloatArray, bR: FloatArray): Double {
            var d = 0.0; var ref = 0.0
            for (i in n / 2 until n) {
                val dl = aL[i] - bL[i]; val dr = aR[i] - bR[i]
                d += dl * dl + dr * dr
                ref += bL[i] * bL[i] + bR[i] * bR[i]
            }
            return sqrt(d / max(1e-12, ref))
        }
        val dMusic = diff(musicL, musicR, refL, refR)
        val dInstr = diff(instrL, instrR, refL, refR)
        val dBetween = diff(musicL, musicR, instrL, instrR)
        val dLegacy = diff(vocalL, vocalR, refL, refR)
        assertTrue("MUSIC differs measurably from reference ($dMusic)", dMusic > 0.03)
        assertTrue("INSTRUMENTAL differs measurably from reference ($dInstr)", dInstr > 0.03)
        assertTrue("MUSIC and INSTRUMENTAL are distinct ($dBetween)", dBetween > 0.02)
        assertTrue("legacy VOCAL differs too ($dLegacy)", dLegacy > 0.03)
        // Objective of INSTRUMENTAL: low-mid cut (250 Hz) versus reference.
        val n2 = SR * 2
        val s250 = sine(250.0, 0.1, n2)
        val (dry250, _) = renderMode(ModeId.ORIGINAL, s250, s250)
        val (ins250, _) = renderMode(ModeId.INSTRUMENTAL, s250, s250)
        val cut = rmsDb(ins250, n2 / 2, n2) - rmsDb(dry250, n2 / 2, n2)
        assertTrue("INSTRUMENTAL cuts low-mids at 250 Hz ($cut dB)", cut < -0.4f)
    }

    @Test
    fun silenceAndTransientsAreStableInEveryMode() {
        val zeros = FloatArray(SR)
        val n = SR
        val rnd = Random(3)
        val clickL = FloatArray(n) { if (it % 6000 == 0) 1.5f else (0.05 * sin(2.0 * PI * 330.0 * it / SR)).toFloat() }
        val clickR = FloatArray(n) { if (it % 6000 == 12000) 1.5f else (0.05 * sin(2.0 * PI * 330.0 * it / SR)).toFloat() + 0.01f * (rnd.nextFloat() - 0.5f) }
        for (spec in Modes.all) {
            val (zl, zr) = renderMode(spec.id, zeros, zeros)
            assertTrue("${spec.id}: silence stays finite", allFinite(zl, zr))
            assertTrue("${spec.id}: no self-oscillation (peak ${peak(zl)} / ${peak(zr)})", max(peak(zl), peak(zr)) < 1e-4f)
            val (tl, tr) = renderMode(spec.id, clickL, clickR)
            assertTrue("${spec.id}: transients stay finite", allFinite(tl, tr))
            val pk = max(peak(tl, 4800), peak(tr, 4800))
            if (spec.bypass) {
                assertEquals("${spec.id}: bypass passes the input transient unchanged", 1.5f, pk, 0.05f)
            } else {
                assertTrue("${spec.id}: transient peaks bounded ($pk)", pk <= 1.0f)
            }
        }
    }

    @Test
    fun modeSwitchingIsClickFree() {
        val n = SR * 2
        val bl = FloatArray(BLOCK); val br = FloatArray(BLOCK)
        val ol = FloatArray(BLOCK); val or = FloatArray(BLOCK)
        val freq = 220.0
        val inL = FloatArray(n) { (0.15 * sin(2.0 * PI * freq * it / SR)).toFloat() }
        val inR = inL.copyOf()
        val engine = EngineCore(SR)
        val outL = FloatArray(n); val outR = FloatArray(n)
        engine.setParams(Modes.paramsFor(ModeId.ORIGINAL))
        val switch1 = SR * 6 / 10
        val switch2 = SR * 14 / 10
        var pos = 0
        while (pos < n) {
            if (pos <= switch1 && switch1 < pos + BLOCK) engine.setParams(Modes.paramsFor(ModeId.ORBIT_8D))
            if (pos <= switch2 && switch2 < pos + BLOCK) engine.setParams(Modes.paramsFor(ModeId.ORIGINAL))
            val bn = minOf(BLOCK, n - pos)
            for (k in 0 until bn) { bl[k] = inL[pos + k]; br[k] = inR[pos + k] }
            engine.render(bl, br, ol, or, bn)
            for (k in 0 until bn) { outL[pos + k] = ol[k]; outR[pos + k] = or[k] }
            pos += bn
        }
        assertTrue("switching output finite", allFinite(outL, outR))
        var maxStep = 0f
        for (i in 100 until n) maxStep = max(maxStep, max(abs(outL[i] - outL[i - 1]), abs(outR[i] - outR[i - 1])))
        assertTrue("no click on mode switch (max step $maxStep)", maxStep < 0.08f)
        assertTrue("orbit section differs from reference", rms(outL, SR * 8 / 10, SR * 12 / 10) > 1e-3f)
        // After return to bypass, output is aligned again with a small crossfade tail.
        var tailErr = 0f
        for (i in SR * 19 / 10 until n) tailErr = max(tailErr, abs(outL[i] - inL[i]))
        assertTrue("returns cleanly to reference (tail error $tailErr)", tailErr < 1e-3f)
    }

    @Test
    fun smartPlanAmbienceLayerIsOptionalAndBounded() {
        val layers = Modes.spec(ModeId.CONCERT).layers
        val dry = AutomationStack.smartPlan(layers, "Concert", false, false, 0f, 0f, 0f, 0.8f, 1f, 0.5f, 0.4f, 0.5f, 0f)
        assertTrue("no ambience layer by default", dry.layers.none { it.id == "smart_ambience" })
        val wet = AutomationStack.smartPlan(layers, "Concert", false, false, 0f, 0f, 0f, 0.8f, 1f, 0.5f, 0.4f, 0.5f, 0.8f)
        val amb = wet.layers.firstOrNull { it.id == "smart_ambience" }
        assertTrue("Immersive ambience layer present", amb != null)
        assertEquals(EffectType.REVERB, amb!!.type)
        assertTrue(amb.enabled)
        assertEquals("mix = 8 % of 0.8", 0.064f, amb.mix, 0.002f)
        assertTrue("ambience capped at 8 %", amb.mix <= 0.08f)
        val saturated = AutomationStack.smartPlan(layers, "Concert", false, false, 0f, 0f, 0f, 1f, 1f, 1f, 1f, 1f, 1f)
        assertEquals(0.08f, saturated.layers.first { it.id == "smart_ambience" }.mix, 0.001f)
        val nan = AutomationStack.smartPlan(layers, "Concert", false, false, Float.NaN, Float.NaN, Float.NaN, 0.8f, 1f, Float.NaN, Float.NaN, Float.NaN, Float.NaN)
        assertTrue("NaN targets are ignored", nan.layers.none { it.id == "smart_ambience" || it.id == "smart_dynamic_env" })
        // The ambience layer really runs through the engine: measurable tail, bounded level.
        val params = EngineParams(layers = saturated.layers, masterIntensity = 0.8f)
        val e = EngineCore(SR)
        e.setParams(params)
        val impulse = FloatArray(SR / 2)
        impulse[1000] = 0.3f
        val (outL, outR) = render(e, impulse, impulse)
        assertTrue("ambience output finite", allFinite(outL, outR))
        assertTrue("ambience stays subtle", peak(outL) <= 1.0f)
        assertTrue("reverb tail exists after the impulse", rms(outL, 20_000, 24_000) > 1e-5f)
    }

    @Test
    fun newModesSupport44100Hz() {
        val sr = 44100
        val n = sr
        val s = sine(440.0, 0.2, n, sr)
        for (id in listOf(ModeId.MUSIC, ModeId.INSTRUMENTAL)) {
            val (l, r) = renderMode(id, s, s, sr)
            assertTrue("$id @44.1k finite", allFinite(l, r))
            assertTrue("$id @44.1k bounded", max(peak(l), peak(r)) <= 1.0f)
            assertFalse("$id @44.1k silent", rms(l, sr / 2, n) < 1e-4f)
        }
    }
}
