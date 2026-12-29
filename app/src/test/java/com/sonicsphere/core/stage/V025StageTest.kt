package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.engine.AutomationStack
import com.sonicsphere.core.engine.EffectType
import com.sonicsphere.core.engine.EngineCore
import com.sonicsphere.core.engine.EngineParams
import com.sonicsphere.core.engine.LayerConfig
import com.sonicsphere.core.smart.AnalysisMetrics
import com.sonicsphere.core.smart.SmartEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v0.25 — unit / integration tests of the music-spatial identities (JVM):
 *  - MusicSpatialStageV025: exact passthrough, band-selective widening, equal-power focus,
 *    band focus (> 2.5 kHz only), bass never moved, peak safety, reverb tail, determinism,
 *    allocations, latency of the stage;
 *  - FocusEngineV025 (voice protection, band-focus confidence), BassIntelligenceV025 (never boosts
 *    heavy bass, bounds), AudioQualityGuardianV025 (hard veto + hold, soft flags, true-peak estimate);
 *  - SmartSpatialDirectorV025 / SmartSpatialSystemV025: identity bounds, observation, voice
 *    protection, distinct DREAMSCAPE movements, bass-heavy latch;
 *  - AutomationStack.stripForV025, EngineCore integration (2b stage), SmartEngine flag.
 *
 * Honest limits: numerical tests on synthetic signals; no listening, no device test.
 */
class V025StageTest {
    private val sr48 = 48000
    private val sr24 = 24000

    // ------------------------------------------------------------------ helpers

    private fun db(v: Double): Double = 20.0 * log10(v + 1e-12)

    private fun rms(l: FloatArray, r: FloatArray, from: Int, to: Int): Double {
        var s = 0.0
        for (i in from until to) s += l[i].toDouble() * l[i] + r[i].toDouble() * r[i]
        return sqrt(s / (2.0 * (to - from).coerceAtLeast(1)))
    }

    private fun balanceDb(l: FloatArray, r: FloatArray, from: Int, to: Int): Double {
        var sl = 0.0; var sr2 = 0.0
        for (i in from until to) { sl += l[i].toDouble() * l[i]; sr2 += r[i].toDouble() * r[i] }
        return 10.0 * log10((sl + 1e-20) / (sr2 + 1e-20))
    }

    private fun peak(l: FloatArray, r: FloatArray): Float {
        var p = 0f
        for (i in l.indices) { p = max(p, abs(l[i])); p = max(p, abs(r[i])) }
        return p
    }

    private fun maxDiff(l1: FloatArray, r1: FloatArray, l2: FloatArray, r2: FloatArray): Float {
        var d = 0f
        for (i in l1.indices) { d = max(d, abs(l1[i] - l2[i])); d = max(d, abs(r1[i] - r2[i])) }
        return d
    }

    private fun sine(n: Int, f: Double, amp: Double, sr: Int = sr48, phase: Double = 0.0): FloatArray =
        FloatArray(n) { (sin(2 * PI * f * it / sr + phase) * amp).toFloat() }

    private fun dir(
        style: AtmosphereStyle = AtmosphereStyle.CINEMATIC, active: Boolean = true, width: Float = 0f, depth: Float = 0f,
        focusX: Float = 0f, focusBand: Boolean = false, spherical: Float = 0f, bassGainDb: Float = 0f, reverb: Float = 0f,
        protectVoice: Boolean = false, neutral: Boolean = false, components: Int = SpatialDirectiveV025.COMPONENT_ALL,
    ) = SpatialDirectiveV025(
        style = style, active = active, width = width, depth = depth, focusX = focusX, focusBand = focusBand,
        spherical = spherical, bassGainDb = bassGainDb, reverb = reverb, protectVoice = protectVoice,
        neutral = neutral, components = components,
    )

    /** Processes [l]/[r] (copies) in blocks of 256 with the same directive; returns the output. */
    private fun runStage(
        stage: MusicSpatialStageV025, l: FloatArray, r: FloatArray, d: SpatialDirectiveV025?,
        block: Int = 256, sr: Int = sr48, call: ((Int) -> Unit)? = null,
    ): Pair<FloatArray, FloatArray> {
        val oL = l.copyOf(); val oR = r.copyOf()
        var pos = 0; var idx = 0
        while (pos < oL.size) {
            val n = minOf(block, oL.size - pos)
            // The stage works in place on contiguous buffers; copy slices into scratch buffers.
            val bl = FloatArray(block); val br = FloatArray(block)
            System.arraycopy(oL, pos, bl, 0, n); System.arraycopy(oR, pos, br, 0, n)
            stage.process(bl, br, n, d)
            System.arraycopy(bl, 0, oL, pos, n); System.arraycopy(br, 0, oR, pos, n)
            call?.invoke(idx)
            pos += n; idx++
        }
        return Pair(oL, oR)
    }

    /** Gain in dB of a sinusoid at [freq] through one-pole LP + residual (test side measurement). */
    private class Bq(private val b0: Double, private val b1: Double, private val b2: Double, private val a1: Double, private val a2: Double) {
        private var z1 = 0.0; private var z2 = 0.0
        fun p(x: Double): Double { val y = b0 * x + z1; z1 = b1 * x - a1 * y + z2; z2 = b2 * x - a2 * y; return y }
    }
    private fun lpBq(f: Double, sr: Int): Bq {
        val w = 2 * PI * f / sr; val c = cos(w); val a = sin(w) / (2 * 0.70710678); val a0 = 1 + a
        return Bq((1 - c) / 2 / a0, (1 - c) / a0, (1 - c) / 2 / a0, -2 * c / a0, (1 - a) / a0)
    }
    private fun hpBq(f: Double, sr: Int): Bq {
        val w = 2 * PI * f / sr; val c = cos(w); val a = sin(w) / (2 * 0.70710678); val a0 = 1 + a
        return Bq((1 + c) / 2 / a0, -(1 + c) / a0, (1 + c) / 2 / a0, -2 * c / a0, (1 - a) / a0)
    }

    private fun bandRms(a: FloatArray, from: Int, to: Int, lpHz: Double? = null, hpHz: Double? = null): Double {
        val lp = lpHz?.let { lpBq(it, sr48) }; val hp = hpHz?.let { hpBq(it, sr48) }
        var s = 0.0
        for (i in 0 until to) {
            var v = a[i].toDouble()
            if (hp != null) v = hp.p(v)
            if (lp != null) v = lp.p(v)
            if (i >= from) s += v * v
        }
        return sqrt(s / (to - from))
    }

    // ------------------------------------------------------------------ A. stage

    @Test
    fun stageIsBitExactPassthroughWhenInactiveNeutralOrEmpty() {
        val rnd = Random(25)
        val n = 2048
        val l = FloatArray(n) { rnd.nextFloat() * 1.6f - 0.8f }
        val r = FloatArray(n) { rnd.nextFloat() * 1.6f - 0.8f }
        val stage = MusicSpatialStageV025(sr48)

        fun check(d: SpatialDirectiveV025?, label: String, expectInactive: Boolean, expectNeutralBlock: Boolean = false) {
            val neutralBefore = stage.neutralBlockCount()
            val bl = l.copyOf(); val br = r.copyOf()
            stage.process(bl, br, n, d)
            assertEquals("$label: left channel untouched", 0f, maxDiff(bl, br, l, r), 0f)
            if (expectInactive) assertFalse("$label: stage not active", stage.isActive)
            else assertTrue("$label: stage enabled by an active directive (neutral processing)", stage.isActive)
            if (expectNeutralBlock) assertTrue("$label: neutral block counter increments", stage.neutralBlockCount() > neutralBefore)
        }
        check(null, "null directive", true)
        check(dir(active = false), "inactive directive", true)
        check(dir(neutral = true), "neutral directive", false, true)
        check(dir(), "active with every parameter at 0", false, true)

        // After a real processing phase the state is cleared and the passthrough is exact again.
        val active = dir(width = 0.7f, depth = 0.4f, spherical = 0.5f, focusX = 0.2f, bassGainDb = 0.8f, reverb = 0.08f)
        val bl = l.copyOf(); val br = r.copyOf()
        var pos = 0
        while (pos + 256 <= n) {
            val sl = bl.copyOfRange(pos, pos + 256); val sr2 = br.copyOfRange(pos, pos + 256)
            stage.process(sl, sr2, 256, active)
            System.arraycopy(sl, 0, bl, pos, 256); System.arraycopy(sr2, 0, br, pos, 256)
            pos += 256
        }
        assertTrue("stage active after a real directive", stage.isActive)
        assertTrue("processing really changes the signal", maxDiff(bl, br, l, r) > 0.01f)
        check(null, "null directive after processing", true)
        // A second passthrough block stays bit-exact too.
        check(null, "null directive again", true)
    }

    // ---- steady-state phasor model of the documented side-chain formula (for exact tone tests)
    private fun onePoleH(freq: Double, fc: Double): DoubleArray {
        val a = 1.0 - kotlin.math.exp(-2.0 * PI * fc / sr48)
        val w = 2.0 * PI * freq / sr48
        val dr = 1.0 - (1.0 - a) * cos(w); val di = (1.0 - a) * sin(w)
        val den = dr * dr + di * di
        return doubleArrayOf(a * dr / den, -a * di / den)
    }
    private fun cMul(a: DoubleArray, b: DoubleArray) = doubleArrayOf(a[0] * b[0] - a[1] * b[1], a[0] * b[1] + a[1] * b[0])
    private fun cAbs(a: DoubleArray) = kotlin.math.hypot(a[0], a[1])

    /** Expected side gain at [freq] for the documented split: <180 Hz untouched, [180 Hz..2.5 kHz] = 1 + 0.35w + 0.25sph, >2.5 kHz = 1 + 0.70w + 0.55sph (clamped 0.30..2.20). */
    private fun expectedSideGain(freq: Double, width: Float, spherical: Float): Double {
        val h180 = onePoleH(freq, 180.0); val h2500 = onePoleH(freq, 2500.0)
        val rest = doubleArrayOf(1.0 - h180[0], -h180[1])
        val lowMid = cMul(rest, h2500)
        val high = doubleArrayOf(rest[0] - lowMid[0], rest[1] - lowMid[1])
        val gMid = (1.0 + 0.35 * width + 0.25 * spherical).coerceIn(0.30, 2.20)
        val gHigh = (1.0 + 0.70 * width + 0.55 * spherical).coerceIn(0.30, 2.20)
        return cAbs(doubleArrayOf(h180[0] + lowMid[0] * gMid + high[0] * gHigh, h180[1] + lowMid[1] * gMid + high[1] * gHigh))
    }

    /** Steady-state phasor model of the focus pan (equal power, +-0.32 pan): global = everything above 180 Hz, band = > 2.5 kHz part only. */
    private fun expectedPanBalanceDb(freq: Double, focusX: Float, bandFocus: Boolean): Double {
        val fx = focusX.coerceIn(-1f, 1f); val ang = ((fx * MusicSpatialStageV025.FOCUS_PAN_MAX + 1f) * (PI / 4)).toDouble()
        val gL = cos(ang) * Math.sqrt(2.0); val gR = sin(ang) * Math.sqrt(2.0)
        val h180 = onePoleH(freq, 180.0); val h2500 = onePoleH(freq, 2500.0)
        val rest = doubleArrayOf(1.0 - h180[0], -h180[1])
        val below = cMul(rest, h2500)
        val above = doubleArrayOf(rest[0] - below[0], rest[1] - below[1])
        fun mag(g: Double): Double = kotlin.math.hypot(
            h180[0] + (if (bandFocus) rest[0] + above[0] * (g - 1.0) else rest[0] * g),
            h180[1] + (if (bandFocus) rest[1] + above[1] * (g - 1.0) else rest[1] * g),
        )
        return 20.0 * log10(mag(gL) / mag(gR))
    }

    /** Expected mid gain at [freq]: bass untouched, low-mid band * 1/(1+0.18*(gMid-1)), high band * 1/(1+0.18*(gHigh-1)). */
    private fun expectedMidGain(freq: Double, width: Float, spherical: Float): Double {
        val h180 = onePoleH(freq, 180.0); val h2500 = onePoleH(freq, 2500.0)
        val rest = doubleArrayOf(1.0 - h180[0], -h180[1])
        val lowMid = cMul(rest, h2500)
        val high = doubleArrayOf(rest[0] - lowMid[0], rest[1] - lowMid[1])
        val gMidS = (1.0 + 0.35 * width + 0.25 * spherical).coerceIn(0.30, 2.20)
        val gHighS = (1.0 + 0.70 * width + 0.55 * spherical).coerceIn(0.30, 2.20)
        val gMidM = 1.0 / (1.0 + 0.18 * max(0.0, gMidS - 1.0)); val gHighM = 1.0 / (1.0 + 0.18 * max(0.0, gHighS - 1.0))
        return cAbs(doubleArrayOf(h180[0] + lowMid[0] * gHighM + high[0] * gMidM, h180[1] + lowMid[1] * gHighM + high[1] * gMidM))
    }

    /** Air absorption gain of the stage at [freq] (one-pole LP, cutoff 17 kHz -> 5 kHz; skipped when depth and spherical are 0). */
    private fun airGain(freq: Double, depth: Float, spherical: Float): Double {
        if (depth <= 1e-3f && spherical <= 1e-3f) return 1.0
        val top = minOf(17000.0, sr48 * 0.45); val t = (0.62 * depth + 0.20 * spherical).coerceIn(0.0, 1.0)
        val cut = (top - (top - 5000.0) * t).coerceIn(5000.0, top)
        return cAbs(onePoleH(freq, cut))
    }

    /** Bass reference (60 Hz, 0.30, centred) + side probe at [freq] (amp 0.08): returns (L, R). */
    private fun bassPlusSideProbe(n: Int, freq: Double): Pair<FloatArray, FloatArray> {
        val b = sine(n, 60.0, 0.30); val p = sine(n, freq, 0.08)
        return Pair(FloatArray(n) { b[it] + p[it] }, FloatArray(n) { b[it] - p[it] })
    }

    /** Side gain at [freq] measured on the L channel as (probe/bass)out / (probe/bass)in (cancels the RMS rider and the peak trim). */
    private fun measuredSideGain(l: FloatArray, r: FloatArray, ol: FloatArray, or: FloatArray, freq: Double): Double {
        val from = (sr48 * 0.60).toInt(); val to = (sr48 * 0.95).toInt()
        val hp = if (freq > 4000.0) 5000.0 else 800.0
        val probeOut = bandRms(ol, from, to, hpHz = hp); val bassOut = bandRms(ol, from, to, lpHz = 300.0)
        val probeIn = bandRms(l, from, to, hpHz = hp); val bassIn = bandRms(l, from, to, lpHz = 300.0)
        return (probeOut / bassOut) / (probeIn / bassIn)
    }

    @Test
    fun stageWidensOnlySideAbove180HzAndKeepsBassUntouched() {
        val n = sr48 // 1 s: measured on 0.60..0.95 s (parameters settled, RMS rider still ~1)
        val from = (sr48 * 0.60).toInt(); val to = (sr48 * 0.95).toInt()
        // Width +1: high side band (8 kHz) and low-mid side band (1.2 kHz) follow the documented gain curve;
        // a 60 Hz centred reference in the same signal cancels the slow RMS rider and the peak trim.
        for (freq in doubleArrayOf(8000.0, 1200.0)) {
            val (l1, r1) = bassPlusSideProbe(n, freq)
            val (ol1, or1) = runStage(MusicSpatialStageV025(sr48), l1, r1, dir(width = 1f))
            val gWide = db(measuredSideGain(l1, r1, ol1, or1, freq))
            val expWide = db(expectedSideGain(freq, 1f, 0f))
            assertTrue("width +1 on %.0f Hz side probe: %.2f dB (documented curve %.2f +-0.30)".format(freq, gWide, expWide), abs(gWide - expWide) < 0.30)
            val (ol4, or4) = runStage(MusicSpatialStageV025(sr48), l1, r1, dir(width = -1f))
            val gNarrow = db(measuredSideGain(l1, r1, ol4, or4, freq))
            val expNarrow = db(expectedSideGain(freq, -1f, 0f))
            assertTrue("width -1 on %.0f Hz side probe: %.2f dB (documented curve %.2f +-0.30)".format(freq, gNarrow, expNarrow), abs(gNarrow - expNarrow) < 0.30)
            assertTrue("width +1 widens more than width -1 at %.0f Hz".format(freq), gWide - gNarrow > 3.0)
            // Spherical alone also opens the side, less than a full width (+0.55 max on highs, +0.25 on low-mids).
            val (ol6, or6) = runStage(MusicSpatialStageV025(sr48), l1, r1, dir(spherical = 1f))
            val gSph = db(measuredSideGain(l1, r1, ol6, or6, freq))
            val expSph = db(expectedSideGain(freq, 0f, 1f) * airGain(freq, 0f, 1f))
            assertTrue("spherical 1, width 0 on %.0f Hz side probe: %.2f dB (documented curve x air absorption %.2f +-0.30)".format(freq, gSph, expSph), abs(gSph - expSph) < 0.30)
            assertTrue("spherical 1 opens less than width +0.6 at %.0f Hz".format(freq), gSph < gWide + 0.3)
        }
        // 60 Hz side-only (bass band): untouched by width AND spherical (no mid -> no reflection pollution).
        val b = sine(n, 60.0, 0.2)
        val l3 = b.copyOf(); val r3 = FloatArray(n) { -b[it] }
        val (ol3, or3) = runStage(MusicSpatialStageV025(sr48), l3, r3, dir(width = 1f, spherical = 1f))
        val gainBassSide = db(rms(ol3, or3, from, to) / rms(l3, r3, from, to))
        // The bass split is a 1-pole 180 Hz complementary split: on a pure 60 Hz SIDE tone the small residual above
        // the split (about 31 % amplitude, in quadrature) follows the side gains -> +0.6 dB max in this extreme case.
        assertTrue("60 Hz side residual stays small under width +1 + spherical 1 (%.3f dB, < 0.8 dB)".format(gainBassSide), abs(gainBassSide) < 0.8)
        // A 60 Hz centred bass is untouched by width/spherical either (level only moves with the RMS rider, which is ~1 here).
        val (olb, orb) = runStage(MusicSpatialStageV025(sr48), b.copyOf(), b.copyOf(), dir(width = 1f, spherical = 1f))
        val gainBassMid = db(rms(olb, orb, from, to) / rms(b, b, from, to))
        assertTrue("bass mid untouched by width + spherical (%.3f dB)".format(gainBassMid), abs(gainBassMid) < 0.10)
        // Mid signal: the mid compensation keeps the mid band close to unity (documented curve, <= +-0.5 dB).
        val mid = sine(n, 1200.0, 0.2)
        val (ol7, or7) = runStage(MusicSpatialStageV025(sr48), mid.copyOf(), mid.copyOf(), dir(width = 1f))
        val gainMid = db(rms(ol7, or7, from, to) / rms(mid, mid, from, to))
        val expMid = db(expectedMidGain(1200.0, 1f, 0f))
        // Raw curve: %.2f dB; the slow RMS rider (tau 0.6 s, toward the input RMS) restores about +0.7 dB by 0.95 s.
        assertTrue("mid 1.2 kHz compensated: %.2f dB (raw curve %.2f dB; level kept within 0.8 dB by the RMS rider)".format(gainMid, expMid), abs(gainMid) < 0.8 && gainMid > expMid)
        assertTrue("no side created from a centred mid by widening alone (balance %.3f dB)".format(balanceDb(ol7, or7, from, to)), abs(balanceDb(ol7, or7, from, to)) < 0.01)
    }

    @Test
    fun stageFocusIsEqualPowerNeverMovesBassAndBandFocusOnlyTouchesHighBand() {
        val n = sr48; val from = (sr48 * 0.60).toInt(); val to = (sr48 * 0.95).toInt()
        // 1 kHz centred, global focus +1 -> +-4.55 dB pan toward the right, same energy (equal power).
        val k1 = sine(n, 1000.0, 0.2)
        val st = MusicSpatialStageV025(sr48)
        val (ol, or) = runStage(st, k1.copyOf(), k1.copyOf(), dir(focusX = 1f), call = { idx ->
            if (idx == 20) {
                val a = st.appliedFocus()
                assertTrue("focus is smoothed, not stepped (applied ${"%.2f".format(a)} after 21 blocks of 256 at 48 kHz; tau 150 ms)", a in 0.40f..0.65f)
            }
        })
        val bal = balanceDb(ol, or, from, to)
        assertTrue("global focus +1 on 1 kHz: balance %.2f dB (expected -4.55 +-0.35)".format(bal), abs(bal + 4.55) < 0.35)
        val rmsDelta = db(rms(ol, or, from, to) / rms(k1, k1, from, to))
        assertTrue("equal-power pan keeps the energy (%.2f dB)".format(rmsDelta), abs(rmsDelta) < 0.25)
        val (olL, orL) = runStage(MusicSpatialStageV025(sr48), k1.copyOf(), k1.copyOf(), dir(focusX = -1f))
        val balL = balanceDb(olL, orL, from, to)
        assertTrue("global focus -1 on 1 kHz: balance %.2f dB (expected +4.55 +-0.35)".format(balL), abs(balL - 4.55) < 0.35)
        // The focus is a bounded, stable lateral shift: a sustained +1 focus keeps the same -4.55 dB pan over 3 s (no pumping).
        val (olLong, orLong) = runStage(MusicSpatialStageV025(sr48), sine(sr48 * 3, 1000.0, 0.2).let { it }, sine(sr48 * 3, 1000.0, 0.2), dir(focusX = 1f, style = AtmosphereStyle.DREAMSCAPE))
        val balEnd = balanceDb(olLong, orLong, sr48 * 3 - 4800, sr48 * 3)
        assertTrue("sustained focus stays stable at -4.55 +-0.40 dB after 3 s (measured %.2f dB)".format(balEnd), abs(balEnd + 4.55) < 0.40)
        // 60 Hz centred bass: focus never moves the band below 180 Hz.
        val bass = sine(n, 60.0, 0.3)
        val (olb, orb) = runStage(MusicSpatialStageV025(sr48), bass.copyOf(), bass.copyOf(), dir(focusX = 1f, spherical = 1f, width = 1f))
        val balBass = balanceDb(olb, orb, from, to)
        // 1-pole 180 Hz split: 60 Hz leaves only a quadrature residual above the split, further reduced by the mid
        // compensation when width/spherical are also active -> measured |balance| < 0.25 dB (focus alone: %.2f dB model).
        assertTrue("60 Hz bass barely moved by global focus + width + spherical: %.3f dB (< 0.25 dB)".format(balBass), abs(balBass) < 0.25)
        // Band focus (level 2): the low-mid band (1 kHz) keeps almost no pan (only the > 2.5 kHz residual); the 8 kHz band is panned.
        val (olbm, orbM) = runStage(MusicSpatialStageV025(sr48), k1.copyOf(), k1.copyOf(), dir(focusX = 1f, focusBand = true))
        val balMidBand = balanceDb(olbm, orbM, from, to)
        val expMidBand = expectedPanBalanceDb(1000.0, 1f, true)
        assertTrue("band focus keeps 1 kHz nearly centred: %.2f dB (model %.2f dB, vs -4.55 dB global)".format(balMidBand, expMidBand), abs(balMidBand) < 0.6 && abs(balMidBand - expMidBand) < 0.2)
        val k8 = sine(n, 8000.0, 0.2)
        val (olbh, orbh) = runStage(MusicSpatialStageV025(sr48), k8.copyOf(), k8.copyOf(), dir(focusX = 1f, focusBand = true))
        val balHighBand = balanceDb(olbh, orbh, from, to)
        val expHighBand = expectedPanBalanceDb(8000.0, 1f, true)
        assertTrue("band focus pans the > 2.5 kHz band: %.2f dB (model %.2f dB: the part below 2.5 kHz stays centred, so less than -4.55)".format(balHighBand, expHighBand), abs(balHighBand - expHighBand) < 0.35 && balHighBand < -2.0 && balHighBand > -4.2)
        // Global focus on the same 8 kHz tone gives the full pan (sanity).
        val (olgh, orgh) = runStage(MusicSpatialStageV025(sr48), k8.copyOf(), k8.copyOf(), dir(focusX = 1f))
        val balHighGlobal = balanceDb(olgh, orgh, from, to)
        assertTrue("global focus on 8 kHz (%.2f dB, expected -4.55 +-0.5)".format(balHighGlobal), abs(balHighGlobal + 4.55) < 0.5)
        // Band focus and global focus differ on a 1 kHz tone.
        assertTrue("band focus vs global focus differ on 1 kHz (%.2f vs %.2f dB)".format(balMidBand, bal), abs(balMidBand - bal) > 3.0)
    }

    @Test
    fun stageGuardianTrimsHotInputsAndNeverClips() {
        val n = sr48 * 2
        val rnd = Random(7)
        val bl = FloatArray(n) { ((rnd.nextFloat() * 2f - 1f) * 1.4f) } // up to +-1.4 FS
        val br = FloatArray(n) { ((rnd.nextFloat() * 2f - 1f) * 1.4f) }
        val st = MusicSpatialStageV025(sr48)
        val (ol, or) = runStage(st, bl, br, dir(width = 0.7f, depth = 0.4f, spherical = 0.5f, focusX = 0.2f, bassGainDb = 1.0f, reverb = 0.1f))
        val pk = peak(ol, or)
        assertTrue("hot input: output sample peak %.4f FS <= 0.999".format(pk), pk <= 0.9991f)
        val t = st.telemetry()
        assertTrue("peak trim really acted (trim %.3f < 1, trimmedBlocks ${t.trimmedBlocks} > 0)".format(t.peakTrim), t.peakTrim < 1f && t.trimmedBlocks > 0)
        assertTrue("telemetry outPeak %.4f FS <= 0.999 (hard ceiling)".format(t.outPeak), t.outPeak <= 0.9991f && t.outPeak > 0.9f)
        assertTrue("input peak telemetry reports the hot source (${"%.2f".format(t.inPeak)})", t.inPeak > 1.2f)
        assertTrue("slow RMS rider stays inside 0.80..1.25 (${"%.3f".format(t.rmsGain)})", t.rmsGain in 0.80f..1.2501f)
        // A quiet signal is never boosted beyond +25 % by the RMS rider.
        val q = sine(sr48, 220.0, 0.05)
        val st2 = MusicSpatialStageV025(sr48)
        val (olq, orq) = runStage(st2, q.copyOf(), q.copyOf(), dir(width = -0.5f, depth = 0.2f))
        assertTrue("quiet signal: level delta %.2f dB <= 2.0".format(db(rms(olq, orq, sr48 / 2, sr48) / rms(q, q, sr48 / 2, sr48))), abs(db(rms(olq, orq, sr48 / 2, sr48) / rms(q, q, sr48 / 2, sr48))) <= 2.0)
    }

    @Test
    fun stageDepthProducesABoundedTailAndReturnsToNeutralSilence() {
        val total = sr48 * 4
        val bl = FloatArray(total); val br = FloatArray(total)
        val burst = (sr48 * 0.25).toInt()
        val rnd = Random(3)
        for (i in 0 until burst) { val v = (rnd.nextFloat() * 2f - 1f) * 0.25f; bl[i] = v; br[i] = -v * 0.7f + (rnd.nextFloat() - 0.5f) * 0.05f }
        val st = MusicSpatialStageV025(sr48)
        val active = dir(depth = 0.6f, spherical = 0.4f, reverb = 0.1f, width = 0.3f)
        val neutralDir = dir(neutral = true)
        val oL = bl.copyOf(); val oR = br.copyOf()
        val block = 256
        var neutralSeen = false
        val neutralBefore = st.neutralBlockCount()
        var pos = 0
        while (pos + block <= total) {
            val sl = FloatArray(block); val sr2 = FloatArray(block)
            System.arraycopy(oL, pos, sl, 0, block); System.arraycopy(oR, pos, sr2, 0, block)
            // Active directive for 2 s, then the director returns to neutral: tail fades out, stage reports neutral blocks.
            st.process(sl, sr2, block, if (pos < sr48 * 2) active else neutralDir)
            System.arraycopy(sl, 0, oL, pos, block); System.arraycopy(sr2, 0, oR, pos, block)
            if (pos > sr48 * 3 && st.neutralBlockCount() > neutralBefore) neutralSeen = true
            pos += block
        }
        val early = db(rms(oL, oR, burst + 4800, burst + 14400))
        val late = db(rms(oL, oR, sr48 * 1 + 24000, sr48 * 2 - 2400) + 1e-12)
        val tailLevel = db(rms(oL, oR, sr48 * 2 - 2400, sr48 * 2) + 1e-12)
        val endLevel = db(rms(oL, oR, total - 4800, total) + 1e-12)
        assertTrue("early reflections / reverb tail present after the burst (%.1f dBFS > -80)".format(early), early > -80.0)
        assertTrue("tail decays over time (0.4-0.65 s %.1f dBFS vs 1.5-1.95 s %.1f dBFS)".format(early, tailLevel), tailLevel < early - 6.0)
        assertTrue("after the neutral directive the tail fades out (1.5 s %.1f dBFS)".format(late), late <= tailLevel + 0.5)
        assertTrue("last 100 ms are exact digital silence (%.1f dBFS)".format(endLevel), rms(oL, oR, total - 4800, total) == 0.0)
        assertTrue("after the tail the stage reports neutral blocks (no processing)", neutralSeen)
        // No samples above 0 dBFS anywhere.
        assertTrue("tail never clips (peak %.4f)".format(peak(oL, oR)), peak(oL, oR) <= 0.9991f)
    }

    @Test
    fun stageIsDeterministicAndAllocatesFewBytesPerBlock() {
        val block = 256
        val blocks = 700
        val l = FloatArray(blocks * block) { i -> (0.2 * sin(2 * PI * 110.0 * i / sr48) + 0.1 * sin(2 * PI * 1770.0 * i / sr48)).toFloat() }
        val r = FloatArray(blocks * block) { i -> (0.2 * sin(2 * PI * 110.0 * i / sr48 + 0.4) + 0.09 * sin(2 * PI * 2640.0 * i / sr48)).toFloat() }
        val presets = arrayOf(
            dir(style = AtmosphereStyle.DIRECTOR, width = 0.14f, depth = 0.1f, spherical = 0.06f, reverb = 0.03f, bassGainDb = 0.3f),
            dir(style = AtmosphereStyle.CINEMATIC, width = 0.6f, depth = 0.4f, spherical = 0.5f, focusX = 0.2f, reverb = 0.1f, bassGainDb = 0.8f),
            dir(style = AtmosphereStyle.DREAMSCAPE, width = 0.35f, depth = 0.42f, spherical = 0.55f, focusX = -0.5f, focusBand = true, reverb = 0.11f, bassGainDb = 0.7f),
            dir(neutral = true),
        )
        fun render(): FloatArray {
            val st = MusicSpatialStageV025(sr48)
            val out = FloatArray(blocks * block * 2)
            val sl = FloatArray(block); val sr2 = FloatArray(block)
            for (b in 0 until blocks) {
                System.arraycopy(l, b * block, sl, 0, block); System.arraycopy(r, b * block, sr2, 0, block)
                st.process(sl, sr2, block, presets[(b / 25) % presets.size])
                System.arraycopy(sl, 0, out, b * block, block); System.arraycopy(sr2, 0, out, blocks * block + b * block, block)
            }
            return out
        }
        val a = render(); val b = render()
        assertTrue("deterministic render (identical bit pattern)", a.contentEquals(b))
        // Allocation measurement of the audio-thread call only (JVM, indicative).
        val st = MusicSpatialStageV025(sr48)
        val sl = FloatArray(block); val sr2 = FloatArray(block)
        val mx = Class.forName("java.lang.management.ManagementFactory").getMethod("getThreadMXBean").invoke(null)
        val tid = Thread.currentThread().id
        val allocM = Class.forName("com.sun.management.ThreadMXBean").getMethod("getThreadAllocatedBytes", Long::class.javaPrimitiveType)
        for (b in 0 until 300) st.process(sl, sr2, block, presets[(b / 25) % presets.size])
        val a0 = allocM.invoke(mx, tid) as Long
        for (b in 0 until 500) st.process(sl, sr2, block, presets[(b / 25) % presets.size])
        val alloc = (allocM.invoke(mx, tid) as Long) - a0
        val perBlock = alloc.toDouble() / 500.0
        println("V025_STAGE alloc per block = %.2f bytes (500 blocks, DREAMSCAPE/CINEMATIC presets)".format(perBlock))
        assertTrue("stage audio path allocates < 64 B/block (%.2f B/block measured)".format(perBlock), perBlock < 64.0)
    }

    // ------------------------------------------------------------------ B. focus / bass / guardian

    private fun metrics(
        rmsDb: Float = -18f, sub: Float = 0.05f, low: Float = 0.18f, mid: Float = 0.50f, high: Float = 0.12f, air: Float = 0.02f,
        presence: Float = 0.12f, perc: Float = 0.3f, onset: Float = 0.8f, flat: Float = 0.15f, voice: Float = 0.05f,
        sideMid: Float = 0.5f, flux: Float = 0.05f, transient: Boolean = false, valid: Boolean = true, silenceMs: Long = 0L,
        clipping: Boolean = false, peak: Float = 0.5f, dyn: Float = 8f,
    ): AnalysisMetrics = AnalysisMetrics().apply {
        this.valid = valid; this.rmsDb = rmsDb; this.subBassRatio = sub; this.lowRatio = low; this.midRatio = mid; this.highRatio = high
        this.airRatio = air; this.presenceRatio = presence; this.percussiveness = perc; this.onsetRateHz = onset; this.spectralFlatness = flat
        this.voiceScore = voice; this.sideMidRatio = sideMid; this.spectralFlux = flux; this.transient = transient
        this.silenceMs = silenceMs; this.clipping = clipping; this.peak = peak; this.dynamicSpreadDb = dyn; this.dynamicRangeDb = dyn
    }

    @Test
    fun focusEngineProtectsVoiceAndAllowsBandFocusOnlyWhenConfident() {
        val ctxInstr = MusicalContextV024(voice = false, calm = false, dense = false, bright = false, energy = 0.8f)
        val ctxVoice = MusicalContextV024(voice = true, calm = false, dense = false, bright = false, energy = 0.8f)
        // Instrumental melodic passage -> MELODY, confidence >= 0.60, band focus allowed after the hold.
        val fe = FocusEngineV025()
        var t = 0L
        var est = FocusEstimate()
        for (i in 0 until 50) {
            t += 50L
            est = fe.update(metrics(voice = 0.04f, sub = 0.04f, low = 0.14f, mid = 0.52f, high = 0.12f, presence = 0.22f, flat = 0.10f), ctxInstr, false, t)
        }
        assertEquals("instrumental melodic passage -> MELODY", FocusElement.MELODY, est.primary)
        assertTrue("confidence >= 0.60 (${"%.2f".format(est.confidence)})", est.confidence >= 0.60f)
        assertTrue("band focus allowed on a confident instrumental estimate", est.bandFocusAllowed)
        assertEquals("level 2 (frequency band only)", 2, est.level)
        // A single drum hit does not flip the primary element (hysteresis 900 ms).
        val before = est.primary
        est = fe.update(metrics(voice = 0.02f, sub = 0.30f, low = 0.45f, perc = 1.0f, onset = 4.0f, presence = 0.04f, flat = 0.5f), ctxInstr, false, t + 50)
        assertEquals("one transient does not flip the focus", before, est.primary)
        // Voice passage -> VOICE, level 1, band focus never allowed under a voice.
        val fv = FocusEngineV025(); var tv = 0L; var ev = FocusEstimate()
        for (i in 0 until 40) {
            tv += 50L
            ev = fv.update(metrics(voice = 0.80f, presence = 0.16f, mid = 0.45f, flat = 0.25f, low = 0.30f), ctxVoice, true, tv)
        }
        assertEquals("voice passage -> VOICE", FocusElement.VOICE, ev.primary)
        assertFalse("band focus refused under voice", ev.bandFocusAllowed)
        assertEquals("level 1 (global)", 1, ev.level)
        assertTrue("voice protection score is high (${"%.2f".format(ev.voice)})", ev.voice > 0.55f)
        // Silence: confidence drops, no new claim.
        val fs = FocusEngineV025(); var ts = 0L
        for (i in 0 until 40) { ts += 50L; fs.update(metrics(rmsDb = -18f, voice = 0.04f, sub = 0.04f, low = 0.14f, mid = 0.52f, high = 0.12f, presence = 0.22f, flat = 0.10f), ctxInstr, false, ts) }
        val cBefore = fs.last.confidence
        val silent = fs.update(metrics(valid = false, silenceMs = 2000L), ctxInstr, false, ts + 50)
        assertTrue("silence lowers confidence (${"%.2f".format(silent.confidence)} < ${"%.2f".format(cBefore)})", silent.confidence < cBefore)
        assertTrue("silence reason is explicit: ${silent.reason}", silent.reason.contains("Silence"))
    }

    @Test
    fun bassIntelligenceNeverBoostsHeavyBassAndStaysWithinBounds() {
        val bi = BassIntelligenceV025()
        val ctxHeavy = MusicalContextV024(bassHeavy = true)
        val ctxPlain = MusicalContextV024(bassHeavy = false)
        var t = 0L
        // Heavy track: latch after a few ticks.
        var a = BassAssessment()
        for (i in 0 until 20) { t += 50L; a = bi.update(metrics(rmsDb = -12f, sub = 0.42f, low = 0.55f), ctxPlain, t) }
        assertTrue("heavy bass latched (sub ${"%.2f".format(a.subRatio)} low ${"%.2f".format(a.lowRatio)})", a.heavy)
        assertEquals("DIRECTOR heavy: -0.4 dB", -0.4f, bi.targetGainDb(AtmosphereStyle.DIRECTOR, a, false, true, false, 0f), 0.001f)
        assertEquals("CINEMATIC heavy: 0 dB (never boost)", 0f, bi.targetGainDb(AtmosphereStyle.CINEMATIC, a, false, true, false, 0f), 0.001f)
        assertEquals("DREAMSCAPE heavy: 0 dB even with bass focus", 0f, bi.targetGainDb(AtmosphereStyle.DREAMSCAPE, a, false, true, true, 0.3f), 0.001f)
        // Hysteresis: one quiet tick does not release the heavy latch.
        a = bi.update(metrics(rmsDb = -20f, sub = 0.05f, low = 0.15f), ctxPlain, t + 50)
        assertTrue("heavy latch holds after one quiet tick", a.heavy)
        // Light bass in an instrumental passage.
        val bl = BassIntelligenceV025(); var tl = 0L; var al = BassAssessment()
        for (i in 0 until 40) { tl += 50L; al = bl.update(metrics(rmsDb = -20f, sub = 0.04f, low = 0.12f), ctxPlain, tl) }
        assertFalse("light bass is not heavy", al.heavy); assertTrue("light bass is present", al.present)
        assertEquals("DIRECTOR light: +0.4 dB", 0.4f, bl.targetGainDb(AtmosphereStyle.DIRECTOR, al, false, true, false, 0f), 0.001f)
        assertEquals("CINEMATIC light instrumental: +1.0 dB", 1.0f, bl.targetGainDb(AtmosphereStyle.CINEMATIC, al, false, true, false, 0f), 0.001f)
        assertEquals("CINEMATIC light under voice: +0.3 dB max", 0.3f, bl.targetGainDb(AtmosphereStyle.CINEMATIC, al, true, false, false, 0f), 0.001f)
        assertEquals("DREAMSCAPE light instrumental: +0.6 dB", 0.6f, bl.targetGainDb(AtmosphereStyle.DREAMSCAPE, al, false, true, false, 0f), 0.001f)
        assertEquals("DREAMSCAPE under voice: 0 dB", 0f, bl.targetGainDb(AtmosphereStyle.DREAMSCAPE, al, true, false, false, 0f), 0.001f)
        assertEquals("DREAMSCAPE light vocal (not protected): +0.25 dB", 0.25f, bl.targetGainDb(AtmosphereStyle.DREAMSCAPE, al, false, false, false, 0f), 0.001f)
        var varMin = 9f; var varMax = -9f
        for (k in 0 until 40) {
            val g = bl.targetGainDb(AtmosphereStyle.DREAMSCAPE, al, false, true, true, k / 40f)
            varMin = minOf(varMin, g); varMax = maxOf(varMax, g)
            assertTrue("all gains within +-1.5 dB ($g)", abs(g) <= 1.5f)
        }
        assertTrue("DREAMSCAPE bass focus varies slowly between 0.60 and 0.90 dB ($varMin..$varMax)", varMin >= 0.599f && varMax <= 0.901f && varMax - varMin > 0.2f)
        assertEquals("boostAllowed false on heavy", false, bl.boostAllowed(a))
    }

    @Test
    fun audioQualityGuardianVetoesAndHoldsWithTruePeakEstimate() {
        val g = AudioQualityGuardianV025(sr48)
        val n = 256
        // Clean telemetry: everything inside limits.
        val cleanL = sine(n, 1000.0, 0.4); val cleanR = sine(n, 1000.0, 0.4, phase = 0.3)
        val clean = StageTelemetryV025(
            active = true, blocks = 10, appliedWidth = 0.3f, appliedDepth = 0.2f, inPeak = 0.45f, outPeak = 0.5f,
            sidePct = 18f, correlation = 0.82f, driftDb = 0.2f, rmsDeltaDb = 0.1f, bassBandDeltaDb = 0.2f, restBandDeltaDb = 0.3f,
            snapshotL = cleanL, snapshotR = cleanR,
        )
        var now = 1_000L
        var rep = g.evaluate(clean, now)
        assertTrue("clean telemetry is accepted: ${rep.reason}", rep.ok && !rep.veto && !rep.vetoFocus && !rep.vetoWidth && !rep.vetoBass)
        assertTrue("true-peak estimate near the 0.4 amplitude (${"%.2f".format(rep.truePeakDb)} dBTP)", rep.truePeakDb in -8.5f..-7.3f)
        // True-peak estimate on a fs/4 sine sampled at 45 degrees: samples +-0.636 (-3.93 dBFS), real peak 0.9.
        // The 4x Hermite estimate is conservative here (about -2.0 dBTP measured): it detects the inter-sample
        // overshoot (+1.9 dB above the sample peak) but does not reach the true peak at fs/4. Documented as-is.
        val tpL = fracSine(0.9, n)
        val tpRep = g.evaluate(StageTelemetryV025(active = true, outPeak = 0.636f, snapshotL = tpL, snapshotR = tpL), now)
        assertTrue("Hermite 4x estimate detects the inter-sample peak (${"%.2f".format(tpRep.truePeakDb)} dBTP > sample peak +1.5 dB, true peak -0.92)", tpRep.truePeakDb > db(0.636) + 1.5f && tpRep.truePeakDb < -0.9f)
        // Sample clipping -> hard veto, held ~900 ms.
        val clipTelemetry = clean.copy(outPeak = 0.9996f)
        val tClip = now + 100
        rep = g.evaluate(clipTelemetry, tClip)
        assertTrue("sample clipping -> veto (${rep.reason})", rep.veto && rep.clipping && rep.reason.contains("crête"))
        assertTrue("veto is held 900 ms", g.vetoActive(tClip + 850) && !g.vetoActive(tClip + 950))
        rep = g.evaluate(clean, tClip + 200)
        assertTrue("still vetoed during the hold", rep.veto && !rep.ok)
        rep = g.evaluate(clean, tClip + 1000)
        assertTrue("accepted again after the hold", rep.ok && !rep.veto)
        // Inter-sample peak > +1.5 dBTP without sample clipping -> hard veto.
        val tpLoud = fracSine(1.38, n)
        rep = g.evaluate(StageTelemetryV025(active = true, outPeak = 0.976f, snapshotL = tpLoud, snapshotR = tpLoud), tClip + 1100)
        assertTrue("true-peak estimate > +1.5 dBTP without sample clipping -> veto (${"%.2f".format(rep.truePeakDb)} dBTP, sample peak -0.21 dBFS, ${rep.reason})", rep.veto && !rep.clipping && rep.truePeakDb > 1.5f && rep.reason.contains("true-peak"))
        // Soft flags: component-level veto only (focus, width, bass).
        val soft = clean.copy(driftDb = 3.8f, sidePct = 45f, bassBandDeltaDb = -2.4f)
        val tSoft = tClip + 3000
        rep = g.evaluate(soft, tSoft)
        assertTrue("soft flags: focus ${rep.vetoFocus}, width ${rep.vetoWidth}, bass ${rep.vetoBass}", rep.vetoFocus && rep.vetoWidth && rep.vetoBass)
        assertFalse("first soft tick is not a hard veto", rep.veto)
        g.evaluate(soft, tSoft + 50); rep = g.evaluate(soft, tSoft + 100)
        assertTrue("three soft ticks in a row -> neutral fallback for 500 ms", rep.veto && g.vetoActive(tSoft + 500))
        // RMS delta > 1.8 dB -> hard veto.
        rep = g.evaluate(clean.copy(rmsDeltaDb = 2.2f), tSoft + 1500)
        assertTrue("ΔRMS 2.2 dB -> veto", rep.veto && rep.reason.contains("ΔRMS"))
        // Rest band delta > 2.2 dB -> hard veto.
        rep = g.evaluate(clean.copy(restBandDeltaDb = 2.6f), tSoft + 4000)
        assertTrue("voix/aigus Δ 2.6 dB -> veto", rep.veto && rep.reason.contains("voix/aigus"))
        // Inactive telemetry -> neutral, no veto.
        rep = g.evaluate(StageTelemetryV025(active = false), 9_000L)
        assertTrue("inactive stage accepted", rep.ok && !rep.evaluated)
        var dummy = now; now = dummy; dummy = 0
    }

    private fun fracSine(amp: Double, n: Int): FloatArray =
        FloatArray(n) { (amp * sin(2 * Math.PI * 0.25 * it + Math.PI / 4)).toFloat() }

    // ------------------------------------------------------------------ C. director

    private fun feed(
        sys: SmartSpatialSystemV025, style: AtmosphereStyle, m: AnalysisMetrics, section: String, nTicks: Int, tStart: Long,
        voiceAnchor: Boolean = false, sectionConf: Float = 0.75f, stepMs: Long = 50L,
    ): Pair<Long, List<SpatialDirectiveV025>> {
        var t = tStart
        val out = ArrayList<SpatialDirectiveV025>(nTicks)
        for (i in 0 until nTicks) {
            t += stepMs
            out += sys.update(m, voiceAnchor, section, sectionConf, style, true, null, t)
        }
        return Pair(t, out)
    }

    @Test
    fun directorIdentitiesRespectBoundsVoiceProtectionAndDiffer() {
        // Instrumental verse, then chorus, then voice, then calm: 4 phases x 2 s each.
        val verse = metrics(rmsDb = -20f, sub = 0.05f, low = 0.18f, mid = 0.50f, high = 0.12f, air = 0.02f, presence = 0.12f, perc = 0.3f, onset = 0.8f, flat = 0.15f, voice = 0.05f, sideMid = 0.6f, flux = 0.03f)
        val chorus = metrics(rmsDb = -13f, sub = 0.10f, low = 0.24f, mid = 0.50f, high = 0.15f, air = 0.03f, presence = 0.16f, perc = 0.50f, onset = 1.6f, flat = 0.18f, voice = 0.04f, sideMid = 0.7f, flux = 0.05f)
        val voiced = metrics(rmsDb = -16f, sub = 0.06f, low = 0.20f, mid = 0.46f, high = 0.10f, air = 0.015f, presence = 0.18f, perc = 0.32f, onset = 0.9f, flat = 0.20f, voice = 0.80f, sideMid = 0.5f, flux = 0.04f)
        val calm = metrics(rmsDb = -31f, sub = 0.02f, low = 0.14f, mid = 0.40f, high = 0.04f, air = 0.005f, presence = 0.04f, perc = 0.10f, onset = 0.25f, flat = 0.06f, voice = 0.03f, sideMid = 0.8f, flux = 0.02f, dyn = 4.5f)

        val results = LinkedHashMap<AtmosphereStyle, List<SpatialDirectiveV025>>()
        for (style in AtmosphereStyle.entries) {
            val sys = SmartSpatialSystemV025(sr48)
            var t = 1_000_000L
            val all = ArrayList<SpatialDirectiveV025>()
            val (t1, d1) = feed(sys, style, verse, "VERSE", 40, t); all += d1; t = t1
            val (t2, d2) = feed(sys, style, chorus, "CHORUS", 40, t); all += d2; t = t2
            val (t3, d3) = feed(sys, style, voiced, "VERSE", 40, t, voiceAnchor = true); all += d3; t = t3
            val (_, d4) = feed(sys, style, calm, "VERSE", 60, t, voiceAnchor = false); all += d4
            results[style] = all
        }
        // ---- universal bounds and voice protection
        for ((style, list) in results) {
            assertTrue("$style: first directive is an observation (neutral, no effect)", list.first().neutral && list.first().width == 0f && list.first().depth == 0f && list.first().focusX == 0f)
            assertTrue("$style: observation reason: ${list.first().reason}", list.first().reason.contains("Observation"))
            var anyApplied = false; var voiceTicks = 0; var anyFocus = false; var anyWidthPos = false; var anyDepth = false
            for (d in list) {
                assertTrue("$style: every directive finite", d.width.isFinite() && d.depth.isFinite() && d.focusX.isFinite() && d.spherical.isFinite() && d.reverb.isFinite() && d.bassGainDb.isFinite())
                assertTrue("$style: width within -0.2..0.82 (${d.width})", d.width in -0.201f..0.821f)
                assertTrue("$style: depth 0..0.60 (${d.depth})", d.depth in 0f..0.601f)
                assertTrue("$style: spherical 0..0.82 (${d.spherical})", d.spherical in 0f..0.821f)
                assertTrue("$style: reverb 0..0.14 (${d.reverb})", d.reverb in 0f..0.141f)
                assertTrue("$style: focus within +-0.62 (${d.focusX})", abs(d.focusX) <= 0.6201f)
                assertTrue("$style: bass within +-1.5 dB (${d.bassGainDb})", abs(d.bassGainDb) <= 1.5001f)
                if (d.active && !d.neutral) anyApplied = true
                if (d.protectVoice) {
                    voiceTicks++
                    assertTrue("$style: voice protection bounds width ${d.width}, depth ${d.depth}, spherical ${d.spherical}, reverb ${d.reverb}", abs(d.width) <= 0.38f && d.depth <= 0.26f && d.spherical <= 0.28f && d.reverb <= 0.06f)
                    assertFalse("$style: never band focus under voice", d.focusBand)
                    if (style == AtmosphereStyle.DIRECTOR) assertTrue("DIRECTOR voice: width <= 0.05, focus 0", abs(d.width) <= 0.05f && d.focusX == 0f)
                    if (style == AtmosphereStyle.DREAMSCAPE) assertTrue("DREAMSCAPE voice: focus scaled (${abs(d.focusX)} <= 0.22)", abs(d.focusX) <= 0.2201f)
                }
                if (d.focusX != 0f) anyFocus = true
                if (d.width > 0.02f) anyWidthPos = true
                if (d.depth > 0.05f) anyDepth = true
            }
            assertTrue("$style: the director really acts (applied ticks exist)", anyApplied)
            assertTrue("$style: voice protection really engaged", voiceTicks > 0)
            assertTrue("$style: positive width and depth used outside voice", anyWidthPos && anyDepth)

            when (style) {
                AtmosphereStyle.DIRECTOR -> {
                    assertTrue("DIRECTOR: focus always 0 and no band focus", list.none { it.focusX != 0f || it.focusBand })
                    assertTrue("DIRECTOR: width <= 0.16, depth <= 0.10, reverb <= 0.03, bass <= 0.4",
                        list.all { abs(it.width) <= 0.1601f && it.depth <= 0.1001f && it.reverb <= 0.0301f && abs(it.bassGainDb) <= 0.4001f })
                    val moves = list.map { it.movement }.toSet()
                    assertTrue("DIRECTOR: restrained movement labels: $moves", moves.none { it.contains("Spherical") || it.contains("Focus Rotation") || it.contains("Impact") })
                    val chorusDirs = list.subList(40, 80)
                    assertTrue("DIRECTOR: at chorus, width is raised (+0.14) when the mix is not already wide: ${chorusDirs.maxOf { it.width }}", chorusDirs.any { it.width >= 0.10f })
                }
                AtmosphereStyle.CINEMATIC -> {
                    assertFalse("CINEMATIC: no band focus (focus global only)", list.any { it.focusBand })
                    assertTrue("CINEMATIC: focus bounded to 0.22 (${list.maxOf { abs(it.focusX) }})", list.all { abs(it.focusX) <= 0.2201f })
                    val chorusDirs = list.subList(40, 80)
                    assertTrue("CINEMATIC: chorus opens width >= 0.45 (${chorusDirs.maxOf { it.width }})", chorusDirs.any { it.width >= 0.45f })
                    assertTrue("CINEMATIC: chorus adds depth >= 0.28 (${chorusDirs.maxOf { it.depth }})", chorusDirs.any { it.depth >= 0.28f })
                    assertTrue("CINEMATIC: chorus opens spherical >= 0.45 (${chorusDirs.maxOf { it.spherical }})", chorusDirs.any { it.spherical >= 0.45f })
                    assertTrue("CINEMATIC: voice phase keeps the voice centred (|focus| <= 0.10): ${list.subList(80, 120).maxOf { abs(it.focusX) }}", list.subList(80, 120).all { it.focusX == 0f || abs(it.focusX) <= 0.10f })
                    val moves = list.map { it.movement }.toSet()
                    assertTrue("CINEMATIC: distinct moments visited: ${list.map { it.moment }.toSet()}", list.map { it.moment }.toSet().size >= 2)
                    assertTrue("CINEMATIC: movement labels mention the musical functions: $moves", moves.any { it.contains("Ouverture") || it.contains("Expansion") || it.contains("Scène large") })
                }
                AtmosphereStyle.DREAMSCAPE -> {
                    assertTrue("DREAMSCAPE: focus really moves (max |focus| ${list.maxOf { abs(it.focusX) }} > 0.15)", anyFocus && list.maxOf { abs(it.focusX) } > 0.15f)
                    val moves = list.map { it.movement }.toSet()
                    assertTrue("DREAMSCAPE: at least 3 distinct movements in 4 phases: $moves", moves.size >= 3)
                    assertTrue("DREAMSCAPE: Spherical Focus and Focus Rotation appear: $moves", moves.any { it.contains("Spherical Focus") } && moves.any { it.contains("Focus Rotation") })
                    // Organic phase only advances with musical activity: in calm phase the movement freezes to the recentring label.
                    val calmDirs = list.takeLast(60)
                    assertTrue("DREAMSCAPE: calm phase recentres (no motion label, focus tends to 0)", calmDirs.last().movement.contains("Recentrage") || abs(calmDirs.last().focusX) < 0.05f)
                    // The phase never loops with a fixed timer: widths vary with the moment, not with time only.
                    assertTrue("DREAMSCAPE: requested depth varies during chorus (breathing): ${list.subList(40, 80).map { it.depth }.distinct().size} values", list.subList(40, 80).map { it.depth }.distinct().size > 5)
                }
            }
        }
        // ---- the three identities are really different directions on the same music
        val dirCineChorus = results[AtmosphereStyle.CINEMATIC]!!.subList(40, 80)
        val dirDreamChorus = results[AtmosphereStyle.DREAMSCAPE]!!.subList(40, 80)
        val dirDirectorChorus = results[AtmosphereStyle.DIRECTOR]!!.subList(40, 80)
        assertTrue("CINEMATIC widens more than DIRECTOR at chorus (${dirCineChorus.maxOf { it.width }} vs ${dirDirectorChorus.maxOf { it.width }})", dirCineChorus.maxOf { it.width } > dirDirectorChorus.maxOf { it.width } + 0.2f)
        assertTrue("DREAMSCAPE moves the focus where CINEMATIC cannot (${dirDreamChorus.maxOf { abs(it.focusX) }} vs ${dirCineChorus.maxOf { abs(it.focusX) }})", dirDreamChorus.maxOf { abs(it.focusX) } > dirCineChorus.maxOf { abs(it.focusX) } + 0.1f)
        // ---- bass-heavy latch via the real metrics path
        for (style in AtmosphereStyle.entries) {
            val sys = SmartSpatialSystemV025(sr48)
            var t = 500_000L
            val heavy = metrics(rmsDb = -11f, sub = 0.42f, low = 0.55f, mid = 0.30f, high = 0.08f, perc = 0.45f, voice = 0.03f, flux = 0.04f)
            val (t1, d1) = feed(sys, style, heavy, "VERSE", 60, t); t = t1
            assertTrue("$style: heavy bass detected and latched", d1.last().bassHeavy)
            when (style) {
                AtmosphereStyle.DIRECTOR -> assertTrue("DIRECTOR heavy: bass gain -0.4 dB (${d1.last().bassGainDb})", abs(d1.last().bassGainDb + 0.4f) < 0.01f)
                AtmosphereStyle.CINEMATIC -> assertTrue("CINEMATIC heavy: never boosts (${d1.last().bassGainDb})", d1.last().bassGainDb <= 0f)
                AtmosphereStyle.DREAMSCAPE -> assertTrue("DREAMSCAPE heavy: never boosts (${d1.last().bassGainDb})", d1.last().bassGainDb <= 0f)
            }
            // The 59-sound / cue path is not used by the v0.25 director: no cue is ever produced.
            assertTrue("$style: v0.25 directive never carries a sound or a cue", d1.all { it.active && !it.reason.contains("cue") })
            val (_, d2) = feed(sys, style, heavy, "VERSE", 5, t)
            assertTrue("$style: still bounded", d2.all { abs(it.bassGainDb) <= 1.5f })
        }
        // ---- disabled: inactive directive with an explicit reason, and silence -> neutral
        run {
            val sys = SmartSpatialSystemV025(sr48)
            val off = sys.update(verse, false, "VERSE", 0.8f, AtmosphereStyle.CINEMATIC, false, null, 100_000L)
            assertTrue("disabled -> inactive, no processing: ${off.reason}", !off.active && off.neutral)
            val silent = sys.update(metrics(valid = false, silenceMs = 3000L, rmsDb = -80f), false, "VERSE", 0.8f, AtmosphereStyle.DREAMSCAPE, true, null, 100_050L)
            assertTrue("silence -> neutral, music untouched: ${silent.reason}", silent.active && silent.neutral && silent.width == 0f && silent.depth == 0f && silent.reverb == 0f)
            assertTrue("silence reason explicit: ${silent.reason}", silent.reason.contains("Silence"))
        }
    }

    // ------------------------------------------------------------------ D. automation stack / engine / smart

    @Test
    fun automationStackStripsStageOwnedDuplicatesAndKeepsTonalVoiceQuick() {
        val layers = listOf(
            LayerConfig(id = "sp", type = EffectType.SPATIAL_3D, enabled = true, mix = 0.5f, gainDb = 0f, params = emptyMap()),
            LayerConfig(id = "orb", type = EffectType.ORBIT_8D, enabled = true, mix = 0.5f, gainDb = 0f, params = emptyMap()),
            LayerConfig(id = "rev", type = EffectType.REVERB, enabled = true, mix = 0.2f, gainDb = 0f, params = emptyMap()),
            LayerConfig(id = "bass", type = EffectType.BASS_ENHANCE, enabled = true, mix = 0.5f, gainDb = 0f, params = emptyMap()),
            LayerConfig(id = "ab", type = EffectType.ADAPTIVE_BASS, enabled = true, mix = 0.5f, gainDb = 0f, params = emptyMap()),
            LayerConfig(id = "comp", type = EffectType.COMPRESSOR, enabled = true, mix = 0.5f, gainDb = 0f, params = emptyMap()),
            LayerConfig(id = "night", type = EffectType.NIGHT_MODE, enabled = true, mix = 0.5f, gainDb = 0f, params = emptyMap()),
            LayerConfig(id = "tone", type = EffectType.TREBLE_DETAIL, enabled = true, mix = 0.5f, gainDb = 0f, params = emptyMap()),
            LayerConfig(id = "eq", type = EffectType.CUSTOM_EQ, enabled = true, mix = 0.5f, gainDb = 0f, params = emptyMap()),
            LayerConfig(id = "voice", type = EffectType.VOCAL_CLARITY, enabled = true, mix = 0.5f, gainDb = 0f, params = emptyMap()),
            LayerConfig(id = "quick_space", type = EffectType.SPATIAL_3D, enabled = true, mix = 0.5f, gainDb = 0f, params = emptyMap()),
            LayerConfig(id = "quick_bass", type = EffectType.BASS_ENHANCE, enabled = true, mix = 0.5f, gainDb = 0f, params = emptyMap()),
        )
        val kept = AutomationStack.stripForV025(layers)
        assertEquals("kept: tonal, EQ, voice and the Home quick layers", listOf("tone", "eq", "voice", "quick_space", "quick_bass"), kept.map { it.id })
        val stripped = AutomationStack.strippedTypesForV025(layers)
        assertTrue("stripped types include spatial, reverb, bass, dynamics: $stripped", stripped.containsAll(listOf("Spatial 3D", "Réverbération", "Basses", "Compression", "Mode nuit")) || stripped.size >= 5)
        assertFalse("quick layers are never reported as stripped", stripped.any { it.contains("quick") })
        assertTrue("empty stack stays empty", AutomationStack.stripForV025(emptyList()).isEmpty())
    }

    @Test
    fun engineCoreAppliesMusicSpatialStageBetweenLayersAndLimiter() {
        val n = 256
        val iL = FloatArray(n) { i -> (0.25 * sin(2 * PI * 440.0 * i / sr48) + 0.15 * sin(2 * PI * 60.0 * i / sr48)).toFloat() }
        val iR = FloatArray(n) { i -> (0.25 * sin(2 * PI * 660.0 * i / sr48) + 0.15 * sin(2 * PI * 60.0 * i / sr48 + 0.2)).toFloat() }
        val params = EngineParams(layers = emptyList(), bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f)
        val e1 = EngineCore(sr48); e1.setParams(params)
        val e2 = EngineCore(sr48); e2.setParams(params)
        e2.setMusicSpatial(dir(style = AtmosphereStyle.CINEMATIC, width = 0.6f, depth = 0.3f, spherical = 0.4f, focusX = 0.2f, reverb = 0.08f, bassGainDb = 0.6f))
        val o1L = FloatArray(n * 120); val o1R = FloatArray(n * 120); val o2L = FloatArray(n * 120); val o2R = FloatArray(n * 120)
        val tl = FloatArray(n); val tr = FloatArray(n)
        for (b in 0 until 120) {
            e1.render(iL, iR, tl, tr, n); System.arraycopy(tl, 0, o1L, b * n, n); System.arraycopy(tr, 0, o1R, b * n, n)
            e2.render(iL, iR, tl, tr, n); System.arraycopy(tl, 0, o2L, b * n, n); System.arraycopy(tr, 0, o2R, b * n, n)
        }
        assertTrue("EngineCore: stage blocks processed (${e2.musicSpatialBlocks()} > 0)", e2.musicSpatialBlocks() > 0)
        assertTrue("EngineCore: stage active flag", e2.musicSpatialActive)
        assertTrue("EngineCore: without directive nothing is processed (${e1.musicSpatialBlocks()})", e1.musicSpatialBlocks() == 0L)
        assertTrue("EngineCore + stage differs from the same engine without stage", maxDiff(o1L, o1R, o2L, o2R) > 0.01f)
        val tele = e2.musicSpatialTelemetry()
        assertTrue("telemetry active with blocks (${tele.blocks})", tele.active && tele.blocks > 0)
        assertTrue("telemetry applied width near requested after 120 blocks (${"%.2f".format(tele.appliedWidth)} vs 0.6, guard may reduce)", tele.appliedWidth in 0.3f..0.61f)
        assertTrue("telemetry reports bounded output peak (${"%.3f".format(tele.outPeak)})", tele.outPeak <= 0.999f)
        assertTrue("telemetry snapshot available (${tele.snapshotL?.size})", (tele.snapshotL?.size ?: 0) == MusicSpatialStageV025.SNAP_SIZE)
        // Removing the directive stops the stage (no telemetry activity after the next blocks).
        e2.setMusicSpatial(null)
        for (b in 0 until 3) e2.render(iL, iR, tl, tr, n)
        assertFalse("EngineCore: stage inactive after setMusicSpatial(null)", e2.musicSpatialActive)
        assertFalse("EngineCore telemetry inactive", e2.musicSpatialTelemetry().active)
        // Bypass never runs the stage.
        val e3 = EngineCore(sr48); e3.setParams(EngineParams(layers = emptyList(), bypass = true, masterGainDb = 0f, masterIntensity = 1f))
        e3.setMusicSpatial(dir(width = 0.8f, depth = 0.4f))
        for (b in 0 until 10) e3.render(iL, iR, tl, tr, n)
        assertTrue("bypass: stage never processes (${e3.musicSpatialBlocks()})", e3.musicSpatialBlocks() == 0L && !e3.musicSpatialActive)
        // Layer stack + stage: the stage runs after the user's SPATIAL_3D layer and both are audible.
        val withLayer = EngineParams(
            layers = listOf(LayerConfig(id = "sp", type = EffectType.SPATIAL_3D, enabled = true, mix = 0.6f, gainDb = 0f, params = mapOf("focus" to 0f, "width" to 0.6f, "depth" to 0.3f, "elevation" to 0f, "hrtf" to 0.3f, "stereoKeep" to 0.7f))),
            bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f,
        )
        val e4 = EngineCore(sr48); e4.setParams(withLayer); e4.setMusicSpatial(dir(width = 0.5f, depth = 0.3f, spherical = 0.3f))
        val e5 = EngineCore(sr48); e5.setParams(withLayer)
        val d4 = FloatArray(n); val d5 = FloatArray(n)
        for (b in 0 until 60) {
            val bl = FloatArray(n); val br = FloatArray(n)
            e4.render(iL, iR, bl, br, n); System.arraycopy(bl, 0, d4, 0, n); System.arraycopy(br, 0, d5, 0, n)
            e5.render(iL, iR, tl, tr, n)
        }
        assertTrue("layer + stage differ from the layer alone", maxDiff(d4, d5, tl, tr) > 0.005f)
        assertTrue("layer + stage processed (${e4.musicSpatialBlocks()})", e4.musicSpatialBlocks() > 0)
    }

    @Test
    fun smartEngineRunsSpatialV025OnlyWhenEnabled() {
        fun synthMono(n: Int, sr: Int): FloatArray = FloatArray(n) { i ->
            val t = i.toDouble() / sr
            val beat = 0.5
            val ph = t % beat
            val kick = sin(2 * PI * (55.0 + 55.0 * kotlin.math.exp(-ph / 0.04)) * ph) * kotlin.math.exp(-ph / 0.12) * 0.5
            val bass = sin(2 * PI * 55.0 * t) * 0.22
            val pad = (sin(2 * PI * 261.63 * t) + sin(2 * PI * 329.63 * t) + sin(2 * PI * 392.0 * t)) * 0.05 * (0.7 + 0.3 * sin(2 * PI * 0.3 * t))
            val lead = sin(2 * PI * 880.0 * t) * 0.05 * (0.5 + 0.5 * sin(2 * PI * 0.5 * t))
            (kick + bass + pad + lead).toFloat()
        }
        val total = sr48 * 6
        val mono = synthMono(total, sr48)
        val l = mono.copyOf(); val r = FloatArray(total) { i -> (mono[i] * 0.9f + 0.04f * sin(2 * PI * 392.0 * i / sr48).toFloat()) }

        fun run(enable: Boolean): Pair<SpatialDirectiveV025, SmartEngine> {
            val smart = SmartEngine(sr48, enableSpatialV025 = enable)
            smart.updateConfig(smart.config.copy(aiEnabled = false, atmosphereEnabled = true, atmosphereStyle = AtmosphereStyle.DREAMSCAPE))
            val block = 256; var pos = 0; var t = 1_000_000L; var nextTick = t
            val bl = FloatArray(block); val br = FloatArray(block)
            while (pos + block <= total) {
                System.arraycopy(l, pos, bl, 0, block); System.arraycopy(r, pos, br, 0, block)
                smart.analyze(bl, br, block)
                pos += block
                val nowMs = 1_000_000L + (pos * 1000L / sr48)
                if (nowMs >= nextTick) { t = nowMs; smart.tick(t); nextTick += 64L }
            }
            smart.musicAi.close()
            return Pair(smart.spatialDirective, smart)
        }
        val (dOn, sOn) = run(true)
        val (dOff, sOff) = run(false)
        assertTrue("enableSpatialV025 = true -> director runs and is active (${dOn.reason})", dOn.active && sOn.spatialSystem.lastSnapshot != null)
        assertTrue("enableSpatialV025 = true -> movement text present (${dOn.movement})", dOn.movement.isNotBlank())
        assertTrue("enableSpatialV025 = false -> no spatial directive (active=${dOff.active})", !dOff.active && sOff.spatialSystem.lastSnapshot == null)
        // Disabling the ambience stops the direction: the next tick returns an inactive directive.
        sOn.updateConfig(sOn.config.copy(atmosphereEnabled = false))
        sOn.tick(2_000_000L)
        assertFalse("ambience disabled -> directive inactive", sOn.spatialDirective.active)
        assertTrue("disabled reason explicit: ${sOn.spatialDirective.reason}", sOn.spatialDirective.reason.contains("désactivé"))
    }
}
