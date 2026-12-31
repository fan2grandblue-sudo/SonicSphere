package com.sonicsphere.core.stage

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v0.33 — shared helpers for the V033 bench: materials, signal-level stereo/spatial measures
 * (computed on the FINAL rendered signal, not on directives), a 4× oversampled true-peak
 * estimator (ITU-R BS.1770-style polyphase FIR, approximation) and the balance / spatial test
 * signals required by the mission. No listening claim.
 */
object V033TestSupport {
    const val SR = 48000

    data class BandStats(val rmsDb: Double, val peakDb: Double, val crestDb: Double)

    fun bandStats(l: FloatArray, r: FloatArray, lo: Double, hi: Double): BandStats {
        val bl = V029TestSupport.band(l, lo, hi)
        val br = V029TestSupport.band(r, lo, hi)
        val n = min(bl.size, br.size)
        var s = 0.0; var p = 0.0
        for (i in 0 until n) {
            val a = bl[i].toDouble(); val b = br[i].toDouble()
            s += a * a + b * b
            val pa = abs(a); val pb = abs(b)
            if (pa > p) p = pa
            if (pb > p) p = pb
        }
        val rms = sqrt(s / (2.0 * n.coerceAtLeast(1)))
        val rmsDb = 20.0 * log10(rms + 1e-12)
        val peakDb = 20.0 * log10(p + 1e-12)
        return BandStats(rmsDb, peakDb, peakDb - rmsDb)
    }

    fun crestDb(l: FloatArray, r: FloatArray): Double {
        val n = min(l.size, r.size)
        var s = 0.0; var p = 0.0
        for (i in 0 until n) {
            val a = l[i].toDouble(); val b = r[i].toDouble()
            s += a * a + b * b
            val pa = abs(a); val pb = abs(b)
            if (pa > p) p = pa
            if (pb > p) p = pb
        }
        val rms = sqrt(s / (2.0 * n.coerceAtLeast(1)))
        return 20.0 * log10((p + 1e-12) / (rms + 1e-12))
    }

    val materials = V032TestSupport.materials

    fun material(name: String): Pair<FloatArray, FloatArray> = V032TestSupport.material(name)

    // ------------------------------------------------------------------ true peak (4× oversampling)

    private const val TP_TAPS = 12
    private const val TP_HALF = 5
    /** 3 interpolated phases (1/4, 2/4, 3/4) of a windowed-sinc interpolator, DC-normalised. */
    private val tpCoef: Array<DoubleArray> = Array(3) { p ->
        val d = (p + 1) / 4.0
        val c = DoubleArray(TP_TAPS)
        var sum = 0.0
        for (k in 0 until TP_TAPS) {
            val t = (k - TP_HALF) - d
            val sinc = if (abs(t) < 1e-9) 1.0 else sin(PI * t) / (PI * t)
            // Blackman window over |t| <= TP_TAPS/2
            val w = 0.42 + 0.5 * cos(PI * t / 6.0) + 0.08 * cos(2.0 * PI * t / 6.0)
            val v = sinc * w
            c[k] = v; sum += v
        }
        for (k in 0 until TP_TAPS) c[k] /= sum
        c
    }

    /**
     * Approximate true peak (linear) of a stereo signal: 4× oversampling by a 12-tap windowed-sinc
     * polyphase interpolator (DC-normalised) + max |x|. This follows the BS.1770 idea (4×
     * oversampling + low-pass) with a lightweight FIR; it is an estimator, not a certified meter.
     */
    fun truePeak(l: FloatArray, r: FloatArray): Double {
        val n = min(l.size, r.size)
        var peak = 0.0
        for (i in 0 until n) {
            val a = abs(l[i].toDouble()); val b = abs(r[i].toDouble())
            if (a > peak) peak = a
            if (b > peak) peak = b
        }
        for (p in 0 until 3) {
            val c = tpCoef[p]
            for (i in 0 until n) {
                // centred tap window i-TP_HALF+1 .. i+TP_HALF ; inside bounds only (edges negligible)
                val base = i - (TP_HALF - 1)
                if (base < 0 || base + TP_TAPS > n) continue
                var al = 0.0; var ar = 0.0
                for (k in 0 until TP_TAPS) {
                    val ck = c[k]
                    al += l[base + k] * ck
                    ar += r[base + k] * ck
                }
                if (al < 0) al = -al
                if (ar < 0) ar = -ar
                if (al > peak) peak = al
                if (ar > peak) peak = ar
            }
        }
        return peak
    }

    // ------------------------------------------------------------------ signal-level stereo metrics

    /**
     * Windowed L/R balance trace (dB, 10 log10(L²/R²), positive = left louder). Window 50 ms,
     * hop 25 ms. Windows below -50 dBFS are skipped (not counted).
     */
    fun balanceTraceDb(l: FloatArray, r: FloatArray, skipS: Double = 0.5, winS: Double = 0.05, hopS: Double = 0.025): DoubleArray {
        val n = min(l.size, r.size)
        val w = (winS * SR).toInt(); val h = (hopS * SR).toInt()
        val start = (skipS * SR).toInt()
        val out = ArrayList<Double>()
        var i = start
        while (i + w <= n) {
            var sl = 0.0; var sr = 0.0
            for (k in i until i + w) { sl += l[k].toDouble() * l[k]; sr += r[k].toDouble() * r[k] }
            if (sl + sr > 1e-6) out.add(10.0 * log10((sl + 1e-12) / (sr + 1e-12)))
            i += h
        }
        return out.toDoubleArray()
    }

    /** 1-second window balance series (same convention as V030TestSupport.balanceStats). */
    fun balanceSeconds(l: FloatArray, r: FloatArray, skipS: Double = 1.0, windowS: Double = 1.0): DoubleArray {
        val n = min(l.size, r.size)
        val w = (windowS * SR).toInt()
        val out = ArrayList<Double>()
        var i = (skipS * SR).toInt()
        while (i + w <= n) {
            var sl = 0.0; var sr = 0.0
            for (k in i until i + w) { sl += l[k].toDouble() * l[k]; sr += r[k].toDouble() * r[k] }
            if (sl + sr > 1e-6) out.add(10.0 * log10((sl + 1e-12) / (sr + 1e-12)))
            i += w
        }
        return out.toDoubleArray()
    }

    data class PanSignal(
        val meanDb: Double, val meanAbsDb: Double, val stdDb: Double,
        val p05Db: Double, val p95Db: Double, val excursionDb: Double,
        val speedDbS: Double, val signChanges: Int, val frames: Int,
    )

    private fun pct(sorted: DoubleArray, p: Double): Double {
        if (sorted.isEmpty()) return 0.0
        val x = p.coerceIn(0.0, 1.0) * (sorted.size - 1)
        val lo = x.toInt(); val hi = min(lo + 1, sorted.size - 1)
        return sorted[lo] + (sorted[hi] - sorted[lo]) * (x - lo)
    }

    /** Metrics of a final rendered signal's moving L/R balance (50 ms windows, 25 ms hop). */
    fun panSignal(l: FloatArray, r: FloatArray, skipS: Double = 0.75, winS: Double = 0.05, hopS: Double = 0.025): PanSignal {
        val tr = balanceTraceDb(l, r, skipS, winS, hopS)
        if (tr.isEmpty()) return PanSignal(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0, 0)
        val mean = tr.average()
        var meanAbs = 0.0; var varSum = 0.0
        for (v in tr) { meanAbs += abs(v); val d = v - mean; varSum += d * d }
        val sorted = tr.sortedArray()
        val p05 = pct(sorted, 0.05); val p95 = pct(sorted, 0.95)
        var ds = 0.0
        for (i in 1 until tr.size) { val d = tr[i] - tr[i - 1]; ds += d * d }
        val speed = if (tr.size > 1) sqrt(ds / (tr.size - 1)) / hopS else 0.0
        var changes = 0; var lastSign = 0
        for (v in tr) {
            val s = if (v > 0.75) 1 else if (v < -0.75) -1 else 0
            if (s != 0) { if (lastSign != 0 && s != lastSign) changes++; lastSign = s }
        }
        return PanSignal(mean, meanAbs / tr.size, sqrt(varSum / tr.size), p05, p95, p95 - p05, speed, changes, tr.size)
    }

    data class WidthSignal(
        val sideMeanPct: Double, val sideExcursionPct: Double, val sideSpeedPctS: Double,
        val corrMean: Double, val corrMin: Double, val corrMax: Double, val widthModulation: Double,
    )

    /** Windowed stereo width (side energy %) and correlation of the final rendered signal. */
    fun widthSignal(l: FloatArray, r: FloatArray, skipS: Double = 0.75, winS: Double = 0.05, hopS: Double = 0.025): WidthSignal {
        val n = min(l.size, r.size)
        val w = (winS * SR).toInt(); val h = (hopS * SR).toInt()
        val side = ArrayList<Double>(); val corr = ArrayList<Double>()
        var i = (skipS * SR).toInt()
        while (i + w <= n) {
            var m2 = 0.0; var s2 = 0.0; var lr = 0.0; var l2 = 0.0; var r2 = 0.0
            for (k in i until i + w) {
                val a = l[k].toDouble(); val b = r[k].toDouble()
                val m = (a + b) * 0.5; val s = (a - b) * 0.5
                m2 += m * m; s2 += s * s; lr += a * b; l2 += a * a; r2 += b * b
            }
            if (m2 + s2 > 1e-6) {
                side.add(100.0 * s2 / (m2 + s2))
                corr.add((lr / sqrt((l2 + 1e-15) * (r2 + 1e-15))).coerceIn(-1.0, 1.0))
            }
            i += h
        }
        if (side.isEmpty()) return WidthSignal(0.0, 0.0, 0.0, 1.0, 1.0, 1.0, 0.0)
        val sortD = side.toDoubleArray().sortedArray()
        val p05 = pct(sortD, 0.05); val p95 = pct(sortD, 0.95)
        var ds = 0.0
        for (k in 1 until side.size) { val d = side[k] - side[k - 1]; ds += d * d }
        val speed = if (side.size > 1) sqrt(ds / (side.size - 1)) / hopS else 0.0
        val cs = corr.toDoubleArray().sortedArray()
        val mean = side.average()
        var vsum = 0.0
        for (v in side) { val d = v - mean; vsum += d * d }
        return WidthSignal(mean, p95 - p05, speed, corr.average(), cs.first(), cs.last(), sqrt(vsum / side.size))
    }

    /** Pearson correlation of two equal-length traces (0 when undefined). */
    fun traceCorrelation(a: DoubleArray, b: DoubleArray): Double {
        val n = min(a.size, b.size)
        if (n < 3) return 0.0
        val ma = a.copyOf(n).average(); val mb = b.copyOf(n).average()
        var num = 0.0; var da = 0.0; var db = 0.0
        for (i in 0 until n) { val x = a[i] - ma; val y = b[i] - mb; num += x * y; da += x * x; db += y * y }
        return num / sqrt(da * db + 1e-15)
    }

    /** Mean of (out window balance − in window balance) and its absolute value over 1-s windows. */
    data class BalanceError(val meanDb: Double, val meanAbsDb: Double, val maxAbsDb: Double, val windows: Int)
    fun balanceError(inL: FloatArray, inR: FloatArray, outL: FloatArray, outR: FloatArray, skipS: Double = 1.0, windowS: Double = 1.0): BalanceError {
        val a = balanceSeconds(inL, inR, skipS, windowS)
        val b = balanceSeconds(outL, outR, skipS, windowS)
        val n = min(a.size, b.size)
        if (n == 0) return BalanceError(0.0, 0.0, 0.0, 0)
        var s = 0.0; var sa = 0.0; var mx = 0.0
        for (i in 0 until n) { val d = b[i] - a[i]; s += d; sa += abs(d); if (abs(d) > mx) mx = abs(d) }
        return BalanceError(s / n, sa / n, mx, n)
    }

    // ------------------------------------------------------------------ balance test signals

    private class Lcg(var s: Long) {
        fun next(): Double { s = s * 6364136223846793005L + 1442695040888963407L; return ((s ushr 11).toDouble() / (1L shl 53).toDouble()) * 2.0 - 1.0 }
    }

    private fun normalizePeak(l: FloatArray, r: FloatArray, peak: Double) {
        var p = 1e-9
        for (i in l.indices) { p = max(p, abs(l[i].toDouble())); p = max(p, abs(r[i].toDouble())) }
        val g = (peak / p).toFloat()
        for (i in l.indices) { l[i] *= g; r[i] *= g }
    }

    /** Stereo multi-tone "music-like" source used for balance signals (deterministic, centred). */
    private fun centredMusic(seconds: Double): FloatArray {
        val n = (seconds * SR).toInt(); val x = FloatArray(n); val rng = Lcg(77)
        val freqs = doubleArrayOf(110.0, 220.0, 329.63, 440.0, 659.25, 880.0, 1318.5, 1760.0, 2637.0)
        for (i in 0 until n) {
            val t = i.toDouble() / SR
            var s = 0.0
            for ((k, f) in freqs.withIndex()) {
                val am = 0.55 + 0.45 * sin(2.0 * PI * (0.11 + 0.037 * k) * t + k)
                s += (0.30 / (1.0 + 0.25 * k)) * am * sin(2.0 * PI * f * t + 0.4 * k)
            }
            s += 0.02 * rng.next()
            x[i] = s.toFloat()
        }
        var p = 1e-9
        for (v in x) p = max(p, abs(v.toDouble()))
        val g = (0.62 / p).toFloat()
        for (i in 0 until n) x[i] *= g
        return x
    }

    /** Voice-like formant source (300–3400 Hz dominated), centred, mono content. */
    private fun voiceContent(seconds: Double): FloatArray {
        val n = (seconds * SR).toInt(); val x = FloatArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / SR
            val phrase = 0.6 + 0.4 * sin(2.0 * PI * 0.27 * t)
            val vib = 1.0 + 0.012 * sin(2.0 * PI * 5.3 * t)
            val f0 = 208.0 * vib
            var s = 0.0
            for (h in 1..7) {
                val f = f0 * h
                val amp = 1.0 / (1.0 + h * 0.55) * (0.6 + 0.8 * kotlin.math.exp(-((f - 750.0) / 800.0).let { it * it }))
                s += amp * sin(2.0 * PI * f * t + 0.25 * h)
            }
            x[i] = (s * 0.24 * phrase).toFloat()
        }
        var p = 1e-9
        for (v in x) p = max(p, abs(v.toDouble()))
        val g = (0.55 / p).toFloat()
        for (i in 0 until n) x[i] *= g
        return x
    }

    /**
     * Mission §2.3 balance signals: centred, hard/soft panned L/R, centred voice with off-centre
     * instruments, original stereo movement, mono, strongly correlated and phase-different.
     * Returns name → L/R arrays (6 s, 48 kHz).
     */
    fun balanceSignals(): LinkedHashMap<String, Pair<FloatArray, FloatArray>> {
        val out = LinkedHashMap<String, Pair<FloatArray, FloatArray>>()
        val sec = 6.0; val n = (sec * SR).toInt()
        // 1. perfectly centred
        val c = centredMusic(sec)
        out["centered"] = c.copyOf() to c.copyOf()
        // 2. hard left
        val z = FloatArray(n)
        out["pan_left_hard"] = c.copyOf() to z.copyOf()
        // 3. hard right
        out["pan_right_hard"] = z.copyOf() to c.copyOf()
        // 4. intentional soft left pan (≈ −8.9 dB for a centre-panned balance)
        val softL = FloatArray(n); val softR = FloatArray(n)
        for (i in 0 until n) { softL[i] = c[i]; softR[i] = c[i] * 0.36f }
        out["pan_left_soft"] = softL to softR
        // 5. centred voice + off-centre instruments
        val v = voiceContent(sec)
        val vl = FloatArray(n); val vr = FloatArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / SR
            val guitar = 0.22 * sin(2.0 * PI * 196.0 * t) + 0.10 * sin(2.0 * PI * 392.0 * t)
            val shakerEnv = max(0.0, sin(2.0 * PI * 2.4 * t)).pow(8.0)
            val shaker = 0.10 * shakerEnv * sin(2.0 * PI * 5200.0 * t)
            vl[i] = (v[i] + guitar).toFloat()
            vr[i] = (v[i] + 0.06 * guitar + shaker).toFloat()
        }
        out["voice_center_inst_off"] = vl to vr
        // 6. original intentional stereo movement (pan ±0.75, 0.3 Hz)
        val mvL = FloatArray(n); val mvR = FloatArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / SR
            val pan = 0.75 * sin(2.0 * PI * 0.30 * t)
            val ang = (pan + 1.0) * (PI / 4.0)
            mvL[i] = (c[i] * cos(ang) * 1.41421356).toFloat()
            mvR[i] = (c[i] * sin(ang) * 1.41421356).toFloat()
        }
        out["stereo_movement"] = mvL to mvR
        // 7. mono mix of a real bench material
        val mat = V032TestSupport.material("structured_track")
        val nm = min(n, min(mat.first.size, mat.second.size))
        val monL = FloatArray(nm); val monR = FloatArray(nm)
        for (i in 0 until nm) { val m = (mat.first[i] + mat.second[i]) * 0.5f; monL[i] = m; monR[i] = m }
        out["mono_music"] = monL to monR
        // 8. strongly correlated (near-mono)
        val corL = FloatArray(n); val corR = FloatArray(n)
        for (i in 0 until n) { corL[i] = c[i]; corR[i] = c[i] * 0.97f }
        out["correlated_strong"] = corL to corR
        // 9. phase-different channels (quadrature tones)
        val phL = FloatArray(n); val phR = FloatArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / SR
            phL[i] = (0.30 * sin(2.0 * PI * 440.0 * t) + 0.18 * sin(2.0 * PI * 700.0 * t)).toFloat()
            phR[i] = (0.30 * sin(2.0 * PI * 440.0 * t + PI / 2.0) + 0.18 * sin(2.0 * PI * 700.0 * t + PI / 2.0)).toFloat()
        }
        out["phase_diff"] = phL to phR
        // 10. centred voice with right-panned hats + left-panned bass (asymmetric instruments)
        val ol = FloatArray(n); val or = FloatArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / SR
            val bass = 0.26 * sin(2.0 * PI * 82.4 * t)
            val hatEnv = max(0.0, sin(2.0 * PI * 3.0 * t)).pow(10.0)
            val hat = 0.09 * hatEnv * sin(2.0 * PI * 6400.0 * t)
            ol[i] = (v[i] + bass).toFloat()
            or[i] = (v[i] + 0.10 * bass + hat).toFloat()
        }
        out["voice_offcenter_instruments"] = ol to or
        return out
    }
}
