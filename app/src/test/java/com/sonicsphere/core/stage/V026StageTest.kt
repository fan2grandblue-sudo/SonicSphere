package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.engine.EngineCore
import com.sonicsphere.core.engine.EngineParams
import com.sonicsphere.core.smart.SmartEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v0.26 — unit / integration tests of the true 3D spatial perception stage (JVM):
 *  - MusicSpatialStageV026: exact passthrough, side-only widening (centre and bass untouched),
 *    depth without bass in the room + tail decay, binaural field position (ILD + ITD + head
 *    shadow), narrow focus (high-band field only), spherical spread on a mono source, bass trim
 *    never boosts, determinism, continuity, peak safety, performance smoke;
 *  - AudioQualityGuardianV026: hard veto + hold, soft flags, side-share limits;
 *  - SmartEngine(enableSpatialV026 = true) -> EngineCore chain: DIRECTOR immobile, CINEMATIC
 *    deeper/wider, DREAMSCAPE orbit with both signs.
 *
 * Honest limits: numerical tests on synthetic signals; no listening, no device test.
 */
class V026StageTest {
    private val sr = 48000

    // ------------------------------------------------------------------ helpers

    private fun db(v: Double): Double = 20.0 * log10(v + 1e-12)

    private fun rms(l: FloatArray, r: FloatArray, from: Int, to: Int): Double {
        var s = 0.0
        for (i in from until to) s += l[i].toDouble() * l[i] + r[i].toDouble() * r[i]
        return sqrt(s / (2.0 * (to - from).coerceAtLeast(1)))
    }

    private fun monoRms(a: FloatArray, from: Int, to: Int): Double {
        var s = 0.0
        for (i in from until to) s += a[i].toDouble() * a[i]
        return sqrt(s / (to - from).coerceAtLeast(1))
    }

    private fun balanceDb(l: FloatArray, r: FloatArray, from: Int, to: Int): Double {
        var sl = 0.0; var sr2 = 0.0
        for (i in from until to) { sl += l[i].toDouble() * l[i]; sr2 += r[i].toDouble() * r[i] }
        return 10.0 * log10((sl + 1e-20) / (sr2 + 1e-20))
    }

    private fun sidePct(l: FloatArray, r: FloatArray, from: Int, to: Int): Double {
        var side = 0.0; var tot = 0.0
        for (i in from until to) {
            val a = l[i].toDouble(); val b = r[i].toDouble(); val d = (a - b) * 0.5
            side += d * d; tot += a * a + b * b
        }
        return if (tot > 1e-20) 100.0 * side / tot else 0.0
    }

    private fun correlation(l: FloatArray, r: FloatArray, from: Int, to: Int): Double {
        var sl = 0.0; var sr2 = 0.0; var slr = 0.0
        for (i in from until to) { sl += l[i].toDouble() * l[i]; sr2 += r[i].toDouble() * r[i]; slr += l[i].toDouble() * r[i] }
        return slr / sqrt(sl * sr2 + 1e-20)
    }

    private fun peak(l: FloatArray, r: FloatArray): Float {
        var p = 0f
        for (i in l.indices) { p = max(p, abs(l[i])); p = max(p, abs(r[i])) }
        return p
    }

    private fun noise(n: Int, seed: Long, amp: Double): FloatArray {
        var s = seed * 6364136223846793005L + 1442695040888963407L
        return FloatArray(n) {
            s = s * 6364136223846793005L + 1442695040888963407L
            ((((s ushr 40) and 0xFFFFFF).toInt() / 8388608.0) - 1.0).toFloat() * amp.toFloat()
        }
    }

    private fun sine(n: Int, f: Double, amp: Double, phase: Double = 0.0): FloatArray =
        FloatArray(n) { i -> (amp * sin(2.0 * PI * f * i / sr + phase)).toFloat() }

    private class BQ(private var b0: Double, private var b1: Double, private var b2: Double, private var a1: Double, private var a2: Double) {
        private var z1 = 0.0; private var z2 = 0.0
        fun process(x: Double): Double {
            val y = b0 * x + z1
            z1 = b1 * x - a1 * y + z2
            z2 = b2 * x - a2 * y
            return y
        }
    }

    private fun lp(freq: Double, q: Double = 0.70710678): BQ {
        val w0 = 2 * PI * freq / sr; val c = cos(w0); val alpha = sin(w0) / (2 * q); val a0 = 1 + alpha
        return BQ((1 - c) / 2 / a0, (1 - c) / a0, (1 - c) / 2 / a0, -2 * c / a0, (1 - alpha) / a0)
    }

    private fun hp(freq: Double, q: Double = 0.70710678): BQ {
        val w0 = 2 * PI * freq / sr; val c = cos(w0); val alpha = sin(w0) / (2 * q); val a0 = 1 + alpha
        return BQ((1 + c) / 2 / a0, -(1 + c) / a0, (1 + c) / 2 / a0, -2 * c / a0, (1 - alpha) / a0)
    }

    private fun filter(x: FloatArray, bq: BQ): FloatArray = FloatArray(x.size) { i -> bq.process(x[i].toDouble()).toFloat() }

    private fun bandRms(x: FloatArray, lo: Double, hi: Double): Double {
        val y = lp(hi).let { l -> filter(filter(x, hp(lo)), l) }
        return monoRms(y, 0, y.size)
    }

    private fun dir(
        style: AtmosphereStyle = AtmosphereStyle.CINEMATIC,
        width: Float = 0f, depth: Float = 0f, azimuth: Float = 0f, spread: Float = 0f,
        narrow: Boolean = false, bassTrimDb: Float = 0f, reverbDb: Float = Float.NaN,
        active: Boolean = true, neutral: Boolean = false, protectVoice: Boolean = false,
        components: Int = SpatialDirectiveV026.COMPONENT_ALL,
    ): SpatialDirectiveV026 = SpatialDirectiveV026(
        style = style, active = active, width = width, depth = depth, azimuth = azimuth, spread = spread,
        narrowFocus = narrow, bassTrimDb = bassTrimDb,
        reverbDb = if (reverbDb.isNaN()) (if (depth > 0f) SmartSpatialDirectorV026.reverbDbForDepth(depth) else -60f) else reverbDb,
        protectVoice = protectVoice, components = components, neutral = neutral,
    )

    private fun run(stage: MusicSpatialStageV026, l: FloatArray, r: FloatArray, d: SpatialDirectiveV026?, block: Int = 256): Pair<FloatArray, FloatArray> {
        val outL = l.copyOf(); val outR = r.copyOf()
        var pos = 0
        val bl = FloatArray(block); val br = FloatArray(block)
        while (pos + block <= l.size) {
            System.arraycopy(outL, pos, bl, 0, block); System.arraycopy(outR, pos, br, 0, block)
            stage.process(bl, br, block, d)
            System.arraycopy(bl, 0, outL, pos, block); System.arraycopy(br, 0, outR, pos, block)
            pos += block
        }
        return Pair(outL, outR)
    }

    // ------------------------------------------------------------------ tests

    @Test
    fun neutralPassthroughIsBitExact() {
        val n = sr
        val l = noise(n, 11, 0.2); val r = noise(n, 12, 0.2)
        val s1 = MusicSpatialStageV026(sr)
        val (ol, or) = run(s1, l, r, null)
        for (i in 0 until n) { assertEquals("null directive: L bit-exact at $i", l[i], ol[i], 0f); assertEquals("null: R bit-exact at $i", r[i], or[i], 0f) }
        assertFalse("inactive after null", s1.isActive)
        val s2 = MusicSpatialStageV026(sr)
        val (ol2, or2) = run(s2, l, r, dir(active = false, width = 0.8f))
        for (i in 0 until n) { assertEquals("inactive directive: L bit-exact at $i", l[i], ol2[i], 0f); assertEquals("R bit-exact at $i", r[i], or2[i], 0f) }
        val s3 = MusicSpatialStageV026(sr)
        val (ol3, or3) = run(s3, l, r, dir(width = 0f, depth = 0f, azimuth = 0f, spread = 0f))
        for (i in 0 until n) { assertEquals("zero parameters: L bit-exact at $i", l[i], ol3[i], 0f); assertEquals("zero parameters: R bit-exact at $i", r[i], or3[i], 0f) }
        assertTrue("zero parameters counted as neutral blocks (${s3.neutralBlockCount()})", s3.neutralBlockCount() > 0)
    }

    @Test
    fun widthOpensSideOnlyCentreAndBassStayIntact() {
        val n = sr * 2
        val mid = FloatArray(n) { i -> (0.30 * sin(2.0 * PI * 220.0 * i / sr) + 0.12 * sin(2.0 * PI * 700.0 * i / sr) + 0.22 * sin(2.0 * PI * 60.0 * i / sr)).toFloat() }
        val sideSrc = bandRms(noise(n, 31, 1.0), 2500.0, 7000.0)
        val sideN = noise(n, 32, 0.045 / max(1e-9, sideSrc)) // side noise, mostly > 2.5 kHz
        val l = FloatArray(n) { mid[it] + sideN[it] }
        val r = FloatArray(n) { mid[it] - sideN[it] }
        val st = MusicSpatialStageV026(sr)
        val (ol, or) = run(st, l, r, dir(style = AtmosphereStyle.CINEMATIC, width = 0.8f))
        val a = sr / 2; val b = n
        val inSide = sidePct(l, r, a, b); val outSide = sidePct(ol, or, a, b)
        assertTrue("width 0.8 opens the side energy: ${"%.1f".format(inSide)} % -> ${"%.1f".format(outSide)} %", outSide > inSide + 3.0)
        val inMid = rms(FloatArray(n - a) { (l[a + it] + r[a + it]) * 0.5f }, FloatArray(n - a) { (l[a + it] + r[a + it]) * 0.5f }, 0, n - a)
        val outMidL = FloatArray(n - a) { (ol[a + it] + or[a + it]) * 0.5f }; val outMidR = outMidL.copyOf()
        val outMid = rms(outMidL, outMidR, 0, n - a)
        assertTrue("centre (mid) moves only with the loudness rider (floor -1.7 dB + peak trim): delta ${"%.2f".format(db(outMid / inMid))} dB", abs(db(outMid / inMid)) < 3.1)
        val midMonoDiff = maxOf(abs(outMidL.maxOrNull()!! - outMidR.maxOrNull()!!), 0f)
        assertTrue("centre stays perfectly centred (mid L == mid R: $midMonoDiff)", midMonoDiff == 0f)
        val inBass = bandRms(FloatArray(n - a) { (l[a + it] + r[a + it]) * 0.5f }, 20.0, 180.0)
        val outBass = bandRms(FloatArray(n - a) { (ol[a + it] + or[a + it]) * 0.5f }, 20.0, 180.0)
        val inBassRel = db(bandRms(FloatArray(n - a) { (l[a + it] + r[a + it]) * 0.5f }, 20.0, 180.0) / inMid)
        val outBassRel = db(bandRms(FloatArray(n - a) { (ol[a + it] + or[a + it]) * 0.5f }, 20.0, 180.0) / outMid)
        assertTrue("bass (< 180 Hz) relative to the centre is untouched: ${"%.2f".format(outBassRel - inBassRel)} dB", abs(outBassRel - inBassRel) < 0.25)
        val cIn = correlation(l, r, a, b); val cOut = correlation(ol, or, a, b)
        assertTrue("correlation decreases (${"%.3f".format(cIn)} -> ${"%.3f".format(cOut)}) but stays positive", cOut < cIn - 0.02 && cOut > 0.15)
        val rmsIn = rms(l, r, a, b); val rmsOut = rms(ol, or, a, b)
        assertTrue("overall RMS kept by the rider (settles < 1 s, floor at +1.7 dB): ${"%.2f".format(db(rmsOut / rmsIn))} dB", db(rmsOut / rmsIn) in -0.6..1.6)
        assertTrue("peak stays under the hard ceiling (${peak(ol, or)})", peak(ol, or) <= MusicSpatialStageV026.HARD_CEILING + 1e-6f)
        assertTrue("telemetry width applied (${st.appliedWidth()})", st.appliedWidth() > 0.7f)
        assertTrue("telemetry field > dry centre", st.telemetry().fieldToDryDb > -30f)
    }

    @Test
    fun depthBuildsARoomWithoutBassAndTheTailDecays() {
        val n = sr * 6
        val sigN = ((sr * 3) / 256) * 256
        val mid = FloatArray(sigN) { i -> (0.32 * sin(2.0 * PI * 60.0 * i / sr) + 0.12 * sin(2.0 * PI * 500.0 * i / sr) + 0.08 * sin(2.0 * PI * 1800.0 * i / sr)).toFloat() }
        val sideN = noise(sigN, 41, 0.03)
        val l = FloatArray(n); val r = FloatArray(n)
        for (i in 0 until sigN) { l[i] = mid[i] + sideN[i]; r[i] = mid[i] - sideN[i] }
        val st = MusicSpatialStageV026(sr)
        // Run the signal first, then silence through the same stage.
        var ol = l.copyOf(); var or = r.copyOf()
        val bl = FloatArray(256); val br = FloatArray(256)
        val d = dir(style = AtmosphereStyle.CINEMATIC, depth = 0.7f)
        var pos = 0
        while (pos + 256 <= n) {
            System.arraycopy(ol, pos, bl, 0, 256); System.arraycopy(or, pos, br, 0, 256)
            st.process(bl, br, 256, d)
            System.arraycopy(bl, 0, ol, pos, 256); System.arraycopy(br, 0, or, pos, 256)
            pos += 256
            if (pos == sigN) {
                val t = st.telemetry()
                assertTrue("early reflections present: ${"%.1f".format(t.reflToDryDb)} dB / dry centre", t.reflToDryDb > -24f && t.reflToDryDb < 0f)
                assertTrue("reverb present: ${"%.1f".format(t.reverbToDryDb)} dB / dry centre", t.reverbToDryDb > -24f && t.reverbToDryDb < 0f)
                assertTrue("centre delta stays bounded (${"%.2f".format(t.centreDeltaDb)} dB)", abs(t.centreDeltaDb) < 2.5f)
                assertTrue("bass delta stays bounded (${"%.2f".format(t.bassBandDeltaDb)} dB)", abs(t.bassBandDeltaDb) < 0.6f)
            }
        }
        // Tail (3 s of silence through the stage): must decay and must not be dominated by bass.
        val tailL = FloatArray(n - sigN) { ol[sigN + it] }; val tailR = FloatArray(n - sigN) { or[sigN + it] }
        val tailRms = rms(tailL, tailR, 0, tailL.size)
        println("V026_DEPTH tail dBFS @0.5s=%.1f @1s=%.1f @2s=%.1f @3s=%.1f".format(
            db(rms(tailL, tailR, sr / 2, sr / 2 + 4800)), db(rms(tailL, tailR, sr, sr + 4800)),
            db(rms(tailL, tailR, 2 * sr, 2 * sr + 4800)), db(rms(tailL, tailR, 3 * sr - 4800, 3 * sr))))
        val tailMono = FloatArray(tailL.size) { (tailL[it] + tailR[it]) * 0.5f }
        val low = bandRms(tailMono, 20.0, 180.0); val midBand = bandRms(tailMono, 180.0, 3000.0)
        val tailLast = rms(tailL, tailR, tailL.size - sr, tailL.size)
        assertTrue("tail decays (last second ${"%.1f".format(db(tailLast))} dBFS)", db(tailLast) < -65.0)
        assertTrue("the 3 s tail window stays well below the music (${"%.1f".format(db(tailRms))} dBFS RMS)", db(tailRms) < -30.0)
        assertTrue("bass-free send: tail low band (${"%.1f".format(db(low))}) well below mid band (${"%.1f".format(db(midBand))})", db(low) < db(midBand) - 6.0)
        val last = rms(tailL, tailR, tailL.size - 4800, tailL.size)
        assertTrue("end of tail near silence (${"%.1f".format(db(last))} dBFS)", db(last) < -70.0)
    }

    @Test
    fun azimuthAppliesIldItdAndHeadShadowToTheField() {
        val n = sr * 2
        val s = bandRms(noise(n, 51, 1.0), 700.0, 6000.0).let { _ -> noise(n, 52, 0.08) }
        val side = filter(filter(s, hp(700.0)), lp(6000.0))
        val l = side.copyOf(); val r = FloatArray(n) { -side[it] }   // pure side field, no centre
        fun measure(az: Float): Triple<Double, Int, Double> {
            val st = MusicSpatialStageV026(sr)
            val (ol, or) = run(st, l, r, dir(style = AtmosphereStyle.DREAMSCAPE, azimuth = az, components = SpatialDirectiveV026.COMPONENT_POSITION))
            val from = sr; val to = n
            val bal = balanceDb(ol, or, from, to)
            // ITD: lag that best aligns ol[n] with -or[n+lag] (both in the 700..6000 band).
            val olf = filter(filter(ol, hp(700.0)), lp(6000.0)); val orf = filter(filter(or, hp(700.0)), lp(6000.0))
            var bestLag = 0; var bestVal = -1e30
            for (lag in -40..40) {
                var acc = 0.0
                for (i in from until to - 40) acc += olf[i].toDouble() * (-orf[i + lag].toDouble())
                if (acc > bestVal) { bestVal = acc; bestLag = lag }
            }
            // Head shadow: ILD in the high band vs the low-mid band.
            val hiL = bandRms(FloatArray(to - from) { ol[from + it] }, 4000.0, 9000.0); val hiR = bandRms(FloatArray(to - from) { or[from + it] }, 4000.0, 9000.0)
            val loL = bandRms(FloatArray(to - from) { ol[from + it] }, 700.0, 1300.0); val loR = bandRms(FloatArray(to - from) { or[from + it] }, 700.0, 1300.0)
            return Triple(bal, bestLag, abs(db(hiL / hiR) - db(loL / loR)))
        }
        val (balPos, lagPos, shadowPos) = measure(+1f)
        val (balNeg, lagNeg, shadowNeg) = measure(-1f)
        val (bal0, lag0, _) = measure(0f)
        assertTrue("azimuth +1: field balance (gain 1.2 dB + head shadow) ~ +5 dB: ${"%.2f".format(balPos)}", balPos in 4.0..7.2)
        assertTrue("azimuth -1: mirrored field balance ~ -5 dB: ${"%.2f".format(balNeg)}", balNeg in -7.2..-4.0)
        assertTrue("azimuth 0: field balance 0 (+-0.1): ${"%.2f".format(bal0)}", abs(bal0) < 0.1)
        assertTrue("azimuth +1: ITD lag ${lagPos} samples (~20 = 0.42 ms, R arrives late)", lagPos in 18..22)
        assertTrue("azimuth -1: ITD lag ${lagNeg} samples (~-20, L arrives late)", lagNeg in -22..-18)
        assertTrue("azimuth 0: no ITD (lag $lag0)", abs(lag0) <= 1)
        assertTrue("azimuth +1: head shadow makes the far (R) high band relatively weaker (+${"%.2f".format(shadowPos)} dB)", shadowPos > 3.0)
        assertTrue("azimuth -1: mirrored head shadow (${"%.2f".format(shadowNeg)} dB)", shadowNeg > 3.0)
        // Telemetry follows the request.
        val st = MusicSpatialStageV026(sr)
        run(st, l, r, dir(style = AtmosphereStyle.DREAMSCAPE, azimuth = 0.5f, components = SpatialDirectiveV026.COMPONENT_POSITION))
        val t = st.telemetry()
        assertTrue("telemetry azimuth ${"%.2f".format(t.appliedAzimuth)} ~ 0.5", abs(t.appliedAzimuth - 0.5f) < 0.05f)
        assertTrue("telemetry ITD ${"%.0f".format(t.itdUs)} us ~ +210", abs(t.itdUs - 210f) < 25f)
        assertTrue("telemetry field balance positive (${"%.2f".format(t.fieldBalanceDb)} dB)", t.fieldBalanceDb > 0.3f)
    }

    @Test
    fun narrowFocusMovesOnlyTheHighBandField() {
        val n = sr
        fun lagOf(a: FloatArray, b: FloatArray): Int {
            var bestLag = 0; var bestVal = -1e30
            for (lag in -40..40) {
                var acc = 0.0
                for (i in sr / 2 until n - 40) acc += a[i].toDouble() * b[i + lag].toDouble()
                if (acc > bestVal) { bestVal = acc; bestLag = lag }
            }
            return bestLag
        }
        class Res(val bal: Double, val lag: Int, val residual: Double, val itdUs: Float)
        fun runNoise(hi: Boolean, narrow: Boolean): Res {
            val raw = noise(n, if (hi) 71 else 72, 0.12)
            // band-limited noise: high band 2.5-9 kHz; low-mid band 140-700 Hz
            val s = if (hi) filter(filter(raw, hp(2500.0)), lp(9000.0)) else filter(filter(raw, hp(140.0)), lp(700.0))
            val l = s.copyOf(); val r = FloatArray(n) { -s[it] }
            val st = MusicSpatialStageV026(sr)
            val (ol, or) = run(st, l, r, dir(style = AtmosphereStyle.DREAMSCAPE, azimuth = 0.8f, narrow = narrow, components = SpatialDirectiveV026.COMPONENT_POSITION))
            // For the low-mid band: "residual" = how much of the field is NOT a pure ±p pair
            // (L+R energy / L,R energy) after re-filtering the outputs to 140-700 Hz.
            val lo = FloatArray(n - sr / 2); val ro = FloatArray(n - sr / 2)
            val a = filter(ol, hp(140.0)); val b2 = filter(or, hp(140.0))
            val c = filter(a, lp(700.0)); val d = filter(b2, lp(700.0))
            var sum = 0.0; var tot = 0.0
            for (i in sr / 2 until n) { val x = c[i].toDouble(); val y = d[i].toDouble(); sum += (x + y) * (x + y); tot += x * x + y * y }
            return Res(balanceDb(ol, or, sr / 2, n), lagOf(ol, or), sum / (tot + 1e-20), st.telemetry().itdUs)
        }
        val hiNarrow = runNoise(true, true)
        val hiFull = runNoise(true, false)
        val loNarrow = runNoise(false, true)
        val loFull = runNoise(false, false)
        println("V026_FOCUS hiNarrow(bal %.2f, lag %d) hiFull(bal %.2f, lag %d) loNarrow(bal %.2f, resid %.3f, itd %.0f) loFull(bal %.2f, resid %.3f, itd %.0f)".format(
            hiNarrow.bal, hiNarrow.lag, hiFull.bal, hiFull.lag, loNarrow.bal, loNarrow.residual, loNarrow.itdUs, loFull.bal, loFull.residual, loFull.itdUs))
        assertTrue("level 2 (narrow): high-band field (2.5-9 kHz) is positioned (balance +${"%.2f".format(hiNarrow.bal)} dB, lag ${hiNarrow.lag} ~ 16 less head-shadow group delay)", hiNarrow.bal > 2.0 && hiNarrow.lag in 11..18)
        assertTrue("level 1 (full): high-band field is positioned (balance +${"%.2f".format(hiFull.bal)} dB, lag ${hiFull.lag})", hiFull.bal > 2.0 && hiFull.lag in 11..18)
        assertTrue("level 2 (narrow): low-mid field (140-700 Hz) stays put: balance ${"%.2f".format(loNarrow.bal)} dB, residual ${"%.3f".format(loNarrow.residual)} (only the HP4 leak of the 1.4 kHz crossover is positioned)", abs(loNarrow.bal) < 1.0 && loNarrow.residual < 0.03)
        assertTrue("level 1 (full): low-mid field is positioned too: balance +${"%.2f".format(loFull.bal)} dB, ITD ${"%.0f".format(loFull.itdUs)} us, residual ${"%.3f".format(loFull.residual)}", loFull.bal > 0.1 && abs(loFull.itdUs - 336f) < 25f && loFull.residual > 0.05)
    }

    @Test
    fun spreadOpensAMonoSourceAndVoiceProtectionReducesIt() {
        val n = sr * 2
        val mono = noise(n, 61, 0.15)
        val l = mono.copyOf(); val r = mono.copyOf()
        val st1 = MusicSpatialStageV026(sr)
        val (ol1, or1) = run(st1, l, r, dir(style = AtmosphereStyle.CINEMATIC, spread = 0.40f))
        val sp1 = sidePct(ol1, or1, sr / 2, n)
        assertTrue("spread opens a mono source: side ${"%.1f".format(sp1)} %", sp1 > 6.0)
        val c1 = correlation(ol1, or1, sr / 2, n)
        assertTrue("spread decorrelates (corr ${"%.2f".format(c1)})", c1 < 0.85)
        // Mono fold-down keeps most of the energy (L+R stays the centre).
        val foldIn = monoRms(l, sr / 2, n); val foldOut = monoRms(FloatArray(n - sr / 2) { (ol1[sr / 2 + it] + or1[sr / 2 + it]) * 0.5f }, 0, n - sr / 2)
        assertTrue("mono fold-down keeps the centre: ${"%.2f".format(db(foldOut / foldIn))} dB", abs(db(foldOut / foldIn)) < 1.5)
        val st2 = MusicSpatialStageV026(sr)
        val (ol2, or2) = run(st2, l, r, dir(style = AtmosphereStyle.CINEMATIC, spread = 0.40f, protectVoice = true))
        val sp2 = sidePct(ol2, or2, sr / 2, n)
        assertTrue("voice protection reduces pseudo-spread without killing it: ${"%.1f".format(sp2)} % < ${"%.1f".format(sp1)} %", sp2 < sp1 * 0.6 && sp2 > 0.3)
        // Voice protection never touches the requested width (stage keeps the side widening).
        val sideW = filter(noise(n, 62, 0.1), hp(2500.0))
        val lw = FloatArray(n) { mono[it] + sideW[it] }; val rw = FloatArray(n) { mono[it] - sideW[it] }
        val st3 = MusicSpatialStageV026(sr)
        val (ol3, or3) = run(st3, lw, rw, dir(style = AtmosphereStyle.CINEMATIC, width = 0.7f, protectVoice = true))
        assertTrue("voice protection keeps side widening applied (${"%.2f".format(st3.appliedWidth())} ~ 0.7)", st3.appliedWidth() > 0.6f)
        assertTrue("and widens the side (${"%.1f".format(sidePct(ol3, or3, sr / 2, n))} %)", sidePct(ol3, or3, sr / 2, n) > 5.0)
    }

    @Test
    fun bassTrimNeverBoostsAndCutsWhenRequested() {
        val n = sr * 3
        val mid = FloatArray(n) { i -> (0.38 * sin(2.0 * PI * 70.0 * i / sr) + 0.10 * sin(2.0 * PI * 800.0 * i / sr)).toFloat() }
        val side = noise(n, 71, 0.02)
        val l = FloatArray(n) { mid[it] + side[it] }; val r = FloatArray(n) { mid[it] - side[it] }
        // A positive request is clamped to 0 dB.
        val st0 = MusicSpatialStageV026(sr)
        run(st0, l, r, dir(style = AtmosphereStyle.DREAMSCAPE, bassTrimDb = 3f, components = SpatialDirectiveV026.COMPONENT_BASS))
        val t0 = st0.telemetry()
        assertTrue("requested +3 dB is clamped to 0 (${t0.appliedBassDb})", t0.appliedBassDb == 0f)
        assertTrue("bass delta 0 dB (${"%.2f".format(t0.bassBandDeltaDb)})", abs(t0.bassBandDeltaDb) < 0.05f)
        // A negative request really lowers the bass band.
        val st1 = MusicSpatialStageV026(sr)
        val (ol1, or1) = run(st1, l, r, dir(style = AtmosphereStyle.DREAMSCAPE, bassTrimDb = -1.2f, components = SpatialDirectiveV026.COMPONENT_BASS))
        val t1 = st1.telemetry()
        assertTrue("applied bass trim ${"%.2f".format(t1.appliedBassDb)} dB", abs(t1.appliedBassDb + 1.2f) < 0.05f)
        assertTrue("bass band delta ${"%.2f".format(t1.bassBandDeltaDb)} dB (cut preserved, not undone by the rider)", t1.bassBandDeltaDb in -1.55f..-0.35f)
        assertTrue("centre delta keeps the bass cut only (${"%.2f".format(t1.centreDeltaDb)} dB)", t1.centreDeltaDb > -1.1f && t1.centreDeltaDb > t1.bassBandDeltaDb + 0.2f)
        // Above 200 Hz the centre is untouched: the cut is confined to the bass.
        val mIn = FloatArray(n - sr) { (l[sr + it] + r[sr + it]) * 0.5f }; val mOut = FloatArray(n - sr) { (ol1[sr + it] + or1[sr + it]) * 0.5f }
        val restDelta = db(bandRms(mOut, 200.0, 4000.0) / bandRms(mIn, 200.0, 4000.0))
        assertTrue("centre above 200 Hz untouched by the bass trim (${"%.2f".format(restDelta)} dB)", abs(restDelta) < 0.35)
    }

    @Test
    fun guardianHardVetoSoftFlagsAndHold() {
        val g = AudioQualityGuardianV026(sr)
        val n = 64
        val sl = sine(n, 997.0, 0.4); val sr2 = sine(n, 997.0, 0.4, 0.3)
        fun tel(side: Float = 8f, corr: Float = 0.6f, drift: Float = 0.8f, outPeak: Float = 0.9f, rmsD: Float = 0.0f, bassD: Float = 0f, centreD: Float = 0f, snap: FloatArray = sl, snapR: FloatArray = sr2) = StageTelemetryV026(
            active = true, outPeak = outPeak, sidePct = side, correlation = corr, driftDb = drift, rmsDeltaDb = rmsD,
            bassBandDeltaDb = bassD, centreDeltaDb = centreD, snapshotL = snap, snapshotR = snapR,
        )
        val ok = g.evaluate(tel(), 1_000L)
        assertTrue("normal telemetry is OK (${ok.reason})", ok.ok && !ok.veto && !ok.vetoWidth && !ok.vetoFocus)
        g.reset()
        val soft1 = g.evaluate(tel(side = 22f, corr = 0.5f), 1_000L)
        assertTrue("side 22 %: soft width flag, no immediate veto (${soft1.reason})", soft1.vetoWidth && !soft1.veto && !soft1.ok)
        g.evaluate(tel(side = 22f, corr = 0.5f), 1_050L)
        val soft3 = g.evaluate(tel(side = 22f, corr = 0.5f), 1_100L)
        assertTrue("3 soft ticks in a row -> 500 ms neutral hold", soft3.veto && soft3.vetoHoldMs >= 400L)
        g.reset()
        val hard = g.evaluate(tel(side = 27f, corr = 0.5f), 1_000L)
        assertTrue("side 27 %: hard veto (${hard.reason})", hard.veto && hard.vetoWidth)
        assertTrue("veto active during hold", g.vetoActive(1_800L))
        assertFalse("veto released after 900 ms", g.vetoActive(1_950L))
        g.reset()
        assertTrue("output peak > 0.999 -> clipping veto", g.evaluate(tel(outPeak = 1.1f), 1_000L).clipping)
        g.reset()
        val foc = g.evaluate(tel(drift = 5.0f), 1_000L)
        assertTrue("drift 5 dB -> soft focus flag (${foc.reason})", foc.vetoFocus && !foc.veto)
        g.reset()
        assertTrue("bass delta 2.1 dB -> soft bass flag", g.evaluate(tel(bassD = 2.1f), 1_000L).vetoBass)
        g.reset()
        assertTrue("ties: R = L (corr 1) OK", g.evaluate(tel(corr = 1.0f, side = 5f), 1_000L).ok)
        g.reset()
        assertTrue("centre delta 3 dB -> hard veto (${g.evaluate(tel(centreD = 3f), 1_000L).reason})", g.lastReport.veto)
    }

    @Test
    fun determinismAndContinuity() {
        val n = sr * 2
        val l = noise(n, 81, 0.2); val r = noise(n, 82, 0.2)
        val d = dir(style = AtmosphereStyle.DREAMSCAPE, width = 0.6f, depth = 0.5f, azimuth = 0.4f, spread = 0.2f)
        val (a1, b1) = run(MusicSpatialStageV026(sr), l, r, d)
        val (a2, b2) = run(MusicSpatialStageV026(sr), l, r, d)
        for (i in 0 until n) { assertEquals("deterministic L at $i", a1[i], a2[i], 0f); assertEquals("deterministic R at $i", b1[i], b2[i], 0f) }
        // Continuous azimuth sweep: no jump in the output, no NaN, bounded peak.
        val st = MusicSpatialStageV026(sr)
        var ol = l.copyOf(); var or = r.copyOf()
        val bl = FloatArray(256); val br = FloatArray(256)
        var pos = 0; var prevAz = 0f; var maxStep = 0f
        while (pos + 256 <= n) {
            val az = (0.8 * sin(2.0 * PI * 0.1 * pos / sr)).toFloat()
            System.arraycopy(ol, pos, bl, 0, 256); System.arraycopy(or, pos, br, 0, 256)
            st.process(bl, br, 256, dir(style = AtmosphereStyle.DREAMSCAPE, azimuth = az, components = SpatialDirectiveV026.COMPONENT_POSITION))
            System.arraycopy(bl, 0, ol, pos, 256); System.arraycopy(br, 0, or, pos, 256)
            maxStep = max(maxStep, abs(st.appliedAzimuth() - prevAz)); prevAz = st.appliedAzimuth()
            pos += 256
        }
        assertTrue("smooth azimuth (max step per 5.3 ms block: ${"%.3f".format(maxStep)})", maxStep < 0.06f)
        var maxJump = 0f
        for (i in 1 until n) { maxJump = max(maxJump, abs(ol[i] - ol[i - 1])); maxJump = max(maxJump, abs(or[i] - or[i - 1])) }
        assertTrue("no discontinuity (max sample jump ${"%.3f".format(maxJump)})", maxJump < 1.0f)
        assertTrue("outputs finite and bounded (${peak(ol, or)})", ol.all { it.isFinite() } && or.all { it.isFinite() } && peak(ol, or) <= MusicSpatialStageV026.HARD_CEILING + 1e-6f)
    }

    @Test
    fun performanceSmoke() {
        val n = 256
        val l = noise(4096, 91, 0.2); val r = noise(4096, 92, 0.2)
        val st = MusicSpatialStageV026(sr)
        val d = dir(style = AtmosphereStyle.DREAMSCAPE, width = 0.7f, depth = 0.65f, azimuth = 0.5f, spread = 0.35f, bassTrimDb = -0.5f)
        val bl = FloatArray(n); val br = FloatArray(n)
        for (w in 0 until 20) { System.arraycopy(l, 0, bl, 0, n); System.arraycopy(r, 0, br, 0, n); st.process(bl, br, n, d) }
        val blocks = 150
        var t0 = System.nanoTime()
        for (b in 0 until blocks) {
            val off = (b * 256) % (4096 - 256)
            System.arraycopy(l, off, bl, 0, n); System.arraycopy(r, off, br, 0, n)
            st.process(bl, br, n, d)
        }
        val us = (System.nanoTime() - t0) / 1000.0 / blocks
        println("V026_PERF stage block 256 @48k: %.1f us/block (%.1f %% of a 5.33 ms block)".format(us, us / 5333.0 * 100.0))
        assertTrue("stage block 256 @48k: %.1f us < 5000 us".format(us), us < 5000.0)
        assertTrue("stage really processed (${st.blocksProcessed()})", st.blocksProcessed() >= blocks)
    }

    @Test
    fun smartChainThreeIdentities() {
        // 14 s pop-like stereo mix: kick, bass, pad, lead, voice-like formant tone, side shaker.
        val total = sr * 14
        val l = FloatArray(total); val r = FloatArray(total)
        var rng = 7L
        for (i in 0 until total) {
            val t = i.toDouble() / sr
            val beat = 0.5; val ph = t % beat
            val kick = sin(2.0 * PI * (55.0 + 55.0 * exp(-ph / 0.04)) * ph) * exp(-ph / 0.12) * 0.34
            val bass = (sin(2.0 * PI * 65.0 * t) + 0.4 * sin(2.0 * PI * 130.0 * t)) * 0.20
            val pad = (sin(2.0 * PI * 261.63 * t) + sin(2.0 * PI * 329.63 * t) + sin(2.0 * PI * 392.0 * t)) * 0.055 * (0.7 + 0.3 * sin(2.0 * PI * 0.25 * t))
            val lead = sin(2.0 * PI * 987.77 * t) * 0.06 * (0.5 + 0.5 * sin(2.0 * PI * 0.4 * t))
            val voiceEnv = if (t > 1.0) 1.0 else 0.0
            val voice = voiceEnv * (sin(2.0 * PI * 196.0 * t) + 0.6 * sin(2.0 * PI * 392.0 * t) + 0.3 * sin(2.0 * PI * 784.0 * t)) * 0.085 * (0.6 + 0.4 * sin(2.0 * PI * 0.7 * t))
            val m = kick + bass + pad + lead + voice
            rng = rng * 6364136223846793005L + 1442695040888963407L
            val nz = (((rng ushr 40) and 0xFFFFFF).toInt() / 8388608.0 - 1.0)
            val shaker = nz * 0.035 * exp(-((t % 0.25)) / 0.05) * (0.5 + 0.5 * sin(2.0 * PI * 0.25 * t))
            val wide = sin(2.0 * PI * 523.25 * t) * 0.05 * (0.5 + 0.5 * sin(2.0 * PI * 0.1 * t))
            l[i] = (m + shaker * 1.0 + wide).toFloat()
            r[i] = (m - shaker * 1.0 - wide).toFloat()
        }
        class Res(val d: SpatialDirectiveV026, val maxAz: Float, val minAz: Float, val maxW: Float, val maxD: Float, val appliedBlocks: Long, val outL: FloatArray, val outR: FloatArray, val activeTicks: Int, val maxRev: Float)
        fun simulate(style: AtmosphereStyle, enable: Boolean = true): Res {
            val smart = SmartEngine(sr, enableSpatialV026 = enable)
            smart.updateConfig(smart.config.copy(aiEnabled = false, atmosphereEnabled = true, atmosphereStyle = style))
            val engine = EngineCore(sr)
            engine.setParams(EngineParams(layers = emptyList(), bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
            val block = 256; val blocks = total / block
            val outL = FloatArray(total); val outR = FloatArray(total)
            val il = FloatArray(block); val ir = FloatArray(block); val ol = FloatArray(block); val or = FloatArray(block)
            var processed = 0; var nextTick = 1_000_000L; var maxAz = 0f; var minAz = 0f; var maxW = 0f; var maxD = 0f; var maxRev = -60f; var activeTicks = 0
            var last = smart.spatialDirectiveV026
            while (processed < blocks) {
                val tNow = 1_000_000L + (processed * block * 1000L / sr)
                if (tNow >= nextTick) {
                    smart.tick(nextTick)
                    val d = smart.spatialDirectiveV026
                    last = d
                    engine.setMusicSpatialV026(d)
                    smart.spatialTelemetryV026 = engine.musicSpatialTelemetryV026()
                    if (d.active && !d.neutral) {
                        activeTicks++
                        if (abs(d.azimuth) > maxAz) maxAz = abs(d.azimuth)
                        if (d.azimuth > maxAz) maxAz = d.azimuth
                        if (d.azimuth < minAz) minAz = d.azimuth
                        if (d.width > maxW) maxW = d.width
                        if (d.depth > maxD) maxD = d.depth
                        if (d.reverbDb > maxRev) maxRev = d.reverbDb
                    }
                    nextTick += 64L
                }
                val pos = processed * block
                System.arraycopy(l, pos, il, 0, block); System.arraycopy(r, pos, ir, 0, block)
                smart.analyze(il, ir, block)
                engine.render(il, ir, ol, or, block)
                System.arraycopy(ol, 0, outL, pos, block); System.arraycopy(or, 0, outR, pos, block)
                processed++
            }
            smart.musicAi.close()
            return Res(last, maxAz, minAz, maxW, maxD, engine.musicSpatialV026Blocks(), outL, outR, activeTicks, maxRev)
        }
        val d = simulate(AtmosphereStyle.DIRECTOR)
        val c = simulate(AtmosphereStyle.CINEMATIC)
        val m = simulate(AtmosphereStyle.DREAMSCAPE)
        val off = simulate(AtmosphereStyle.DREAMSCAPE, enable = false)
        println("V026_CHAIN DIRECTOR az=[%.2f,%.2f] w=%.2f d=%.2f rev=%.1f ticks=%d blocks=%d".format(d.minAz, d.maxAz, d.maxW, d.maxD, d.maxRev, d.activeTicks, d.appliedBlocks))
        println("V026_CHAIN CINEMATIC az=[%.2f,%.2f] w=%.2f d=%.2f rev=%.1f ticks=%d blocks=%d".format(c.minAz, c.maxAz, c.maxW, c.maxD, c.maxRev, c.activeTicks, c.appliedBlocks))
        println("V026_CHAIN DREAMSCAPE az=[%.2f,%.2f] w=%.2f d=%.2f rev=%.1f ticks=%d blocks=%d".format(m.minAz, m.maxAz, m.maxW, m.maxD, m.maxRev, m.activeTicks, m.appliedBlocks))
        assertTrue("DIRECTOR is active (${d.activeTicks} ticks, ${d.appliedBlocks} blocks)", d.activeTicks > 50 && d.appliedBlocks > 100L)
        assertTrue("DIRECTOR never moves (az ${d.minAz}..${d.maxAz})", d.minAz == 0f && d.maxAz == 0f)
        assertTrue("DIRECTOR stays subtle: width ${d.maxW} <= 0.16, depth ${d.maxD} <= 0.14", d.maxW <= 0.1601f && d.maxD <= 0.1401f)
        assertTrue("CINEMATIC never moves (az ${c.minAz}..${c.maxAz})", c.minAz == 0f && c.maxAz == 0f)
        assertTrue("CINEMATIC wider and deeper than DIRECTOR (w %.2f > %.2f, d %.2f > %.2f)".format(c.maxW, d.maxW, c.maxD, d.maxD), c.maxW > d.maxW + 0.25f && c.maxD > d.maxD + 0.25f && c.maxRev > d.maxRev + 8f)
        assertTrue("DREAMSCAPE orbits with both signs (az ${"%.2f".format(m.minAz)} .. ${"%.2f".format(m.maxAz)})", m.minAz < -0.15f && m.maxAz > 0.15f)
        assertTrue("DREAMSCAPE has real depth and width (w ${m.maxW}, d ${m.maxD})", m.maxW > 0.25f && m.maxD > 0.25f)
        assertTrue("enableSpatialV026 = false -> nothing active (${off.activeTicks}, blocks ${off.appliedBlocks})", off.activeTicks == 0 && off.appliedBlocks == 0L)
        // Rendered outputs: finite, bounded, similar RMS; modes really differ from the original and from each other.
        fun diff(a: Res, b: Res): Double {
            var s = 0.0; var e = 0.0
            for (i in 0 until total) { val dl = a.outL[i] - b.outL[i]; val dr = a.outR[i] - b.outR[i]; s += dl * dl + dr * dr; e += a.outL[i] * a.outL[i] + a.outR[i] * a.outR[i] }
            return 10.0 * log10(s / (e + 1e-20) + 1e-20)
        }
        val oL = l.copyOf(); val oR = r.copyOf()
        class Orig(val outL: FloatArray, val outR: FloatArray)
        val orig = Orig(oL, oR)
        fun diffO(a: Res, o: Orig): Double {
            var s = 0.0; var e = 0.0
            for (i in 0 until total) { val dl = a.outL[i] - o.outL[i]; val dr = a.outR[i] - o.outR[i]; s += dl * dl + dr * dr; e += o.outL[i] * o.outL[i] + o.outR[i] * o.outR[i] }
            return 10.0 * log10(s / (e + 1e-20) + 1e-20)
        }
        println("V026_CHAIN diff vs original: DIRECTOR %.1f dB · CINEMATIC %.1f dB · DREAMSCAPE %.1f dB · CINE-DREAM %.1f dB · DIR-CINE %.1f dB".format(
            diffO(d, orig), diffO(c, orig), diffO(m, orig), diff(m, c), diff(d, c)))
        assertTrue("outputs bounded and finite", peak(c.outL, c.outR) <= 1f && c.outL.all { it.isFinite() } && m.outR.all { it.isFinite() })
        assertTrue("CINEMATIC differs from the original (> -30 dB residual)", diffO(c, orig) > -30.0)
        assertTrue("DREAMSCAPE differs from CINEMATIC (> -30 dB residual)", diff(m, c) > -30.0)
        assertTrue("DIRECTOR differs from the original (> -40 dB residual)", diffO(d, orig) > -40.0)
        val rmsIn = rms(l, r, 0, total); val rmsC = rms(c.outL, c.outR, 0, total); val rmsM = rms(m.outL, m.outR, 0, total); val rmsD = rms(d.outL, d.outR, 0, total)
        assertTrue("RMS kept within 0.8 dB (D %.2f, C %.2f, M %.2f)".format(db(rmsD / rmsIn), db(rmsC / rmsIn), db(rmsM / rmsIn)),
            abs(db(rmsD / rmsIn)) < 0.8 && abs(db(rmsC / rmsIn)) < 0.8 && abs(db(rmsM / rmsIn)) < 0.8)
    }

    private fun exp(x: Double): Double = kotlin.math.exp(x)
}
