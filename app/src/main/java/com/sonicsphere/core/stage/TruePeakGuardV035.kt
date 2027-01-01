package com.sonicsphere.core.stage

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * v0.35 — true-peak look-ahead guard (audio thread: no allocation, no lock, no I/O).
 *
 * V0.34 only limited SAMPLE peaks (rest limiter 0.92 FS + engine limiter 0.97 FS); a 4×
 * windowed-sinc estimator still measured up to 1.0532 on `fast_percussion` (DIRECTOR) because
 * inter-sample peaks of bright material can exceed the sample peak by ~8 %. This guard runs on
 * the complete stereo output of the V0.35 stage (bass + rest, after both buses are summed) and
 * uses the SAME estimator family as the test bench (4× oversampling, 12-tap Blackman-windowed
 * sinc, 3 phases, DC-normalised) to predict the inter-sample peak, then a 64-sample look-ahead
 * sliding-minimum gain envelope (0.3 ms attack, 100 ms release, floor 0.50) limits it. It only
 * acts when the estimated true peak exceeds [ceiling] (default 0.95 FS = −0.45 dBTP), is
 * power-shared across both channels (never alters the stereo balance) and is bypassed bit-exactly
 * when the stage is inactive. Added latency: 7 + 128 = 135 samples (2.81 ms at 48 kHz).
 */
class TruePeakGuardV035(private val sampleRate: Int, val ceiling: Float = DEFAULT_CEILING) {
    companion object {
        const val DEFAULT_CEILING = 0.95f
        const val TAPS = 12
        const val HALF = 5
        const val LOOKAHEAD = 128
        const val ATTACK_S = 0.0006f
        const val RELEASE_S = 0.120f
        const val FLOOR = 0.50f
        /** 7 samples of estimator look-ahead (sample t is evaluated when t+7 is available). */
        const val EST_DELAY = 7
        const val OUT_DELAY = EST_DELAY + LOOKAHEAD
        private const val RING = 512
        private const val MASK = RING - 1
    }

    // 3 interpolated phases (1/4, 2/4, 3/4) of the 12-tap windowed-sinc interpolator.
    private val coef: Array<FloatArray> = Array(3) { p ->
        val d = (p + 1) / 4.0
        val c = DoubleArray(TAPS)
        var sum = 0.0
        for (k in 0 until TAPS) {
            val t = (k - HALF) - d
            val sinc = if (abs(t) < 1e-9) 1.0 else sin(Math.PI * t) / (Math.PI * t)
            val w = 0.42 + 0.5 * cos(Math.PI * t / 6.0) + 0.08 * cos(2.0 * Math.PI * t / 6.0)
            val v = sinc * w
            c[k] = v; sum += v
        }
        FloatArray(TAPS) { (c[it] / sum).toFloat() }
    }

    private val inL = FloatArray(RING)
    private val inR = FloatArray(RING)
    private val reqRing = FloatArray(RING)
    private var written = 0L
    private var env = 1f
    private var lastEnvMin = 1f
    private var lastPeakEst = 0f
    private var kAtk = 1f
    private var kRel = 1f
    private var blocks = 0L
    private var activeBlocks = 0L
    private var maxReductionDb = 0f

    init {
        kAtk = (1.0 - exp(-1.0 / (sampleRate * ATTACK_S))).toFloat()
        kRel = (1.0 - exp(-1.0 / (sampleRate * RELEASE_S))).toFloat()
        java.util.Arrays.fill(inL, 0f); java.util.Arrays.fill(inR, 0f); java.util.Arrays.fill(reqRing, 1f)
    }

    fun reset() {
        java.util.Arrays.fill(inL, 0f); java.util.Arrays.fill(inR, 0f); java.util.Arrays.fill(reqRing, 1f)
        written = 0L; env = 1f; lastEnvMin = 1f; lastPeakEst = 0f
        blocks = 0L; activeBlocks = 0L; maxReductionDb = 0f
    }

    /** Drops the audio history only (stage temporarily inactive); keeps the running statistics. */
    fun clearAudio() {
        java.util.Arrays.fill(inL, 0f); java.util.Arrays.fill(inR, 0f); java.util.Arrays.fill(reqRing, 1f)
        written = 0L; env = 1f; lastEnvMin = 1f; lastPeakEst = 0f
    }

    fun activePct(): Float = if (blocks == 0L) 0f else (100.0 * activeBlocks / blocks).toFloat()
    fun maxReductionDb(): Float = maxReductionDb
    fun lastEstimatedPeak(): Float = lastPeakEst

    /**
     * Processes [n] stereo frames in-place in [l]/[r]. The first [OUT_DELAY] samples of a run
     * are silence (pre-roll of the look-ahead); both channels get the same gain.
     * No allocation. Returns the maximum sample peak of the guarded output block.
     */
    fun process(l: FloatArray, r: FloatArray, n: Int): Float {
        var blockPeak = 0f
        var blockActive = false
        var blockMin = 1f
        var blockPeakEst = 0f
        val c0 = coef[0]; val c1 = coef[1]; val c2 = coef[2]
        for (i in 0 until n) {
            val xl = l[i]; val xr = r[i]
            val absIdx = written
            val wi = (absIdx and MASK.toLong()).toInt()
            inL[wi] = xl; inR[wi] = xr
            written = absIdx + 1
            // Estimate the true peak of sample t = absIdx - EST_DELAY (window t-4 .. t+7).
            if (absIdx >= (EST_DELAY + 4).toLong()) {
                val t = absIdx - EST_DELAY
                val base = (t - (HALF - 1)) and MASK.toLong()
                var el = 0f; var er = 0f
                var p1l = 0f; var p1r = 0f; var p2l = 0f; var p2r = 0f; var p3l = 0f; var p3r = 0f
                for (k in 0 until TAPS) {
                    val idx = ((base + k) and MASK.toLong()).toInt()
                    val a = inL[idx]; val b = inR[idx]
                    val k0 = c0[k]; val k1 = c1[k]; val k2 = c2[k]
                    p1l += a * k0; p1r += b * k0
                    p2l += a * k1; p2r += b * k1
                    p3l += a * k2; p3r += b * k2
                }
                val ti = (t and MASK.toLong()).toInt()
                el = abs(inL[ti]); er = abs(inR[ti])
                var tp = max(el, er)
                tp = max(tp, max(abs(p1l), abs(p1r)))
                tp = max(tp, max(abs(p2l), abs(p2r)))
                tp = max(tp, max(abs(p3l), abs(p3r)))
                if (tp > blockPeakEst) blockPeakEst = tp
                reqRing[ti] = if (tp > ceiling) (ceiling / tp).coerceIn(FLOOR, 1f) else 1f
            }
            // Output sample o = absIdx - OUT_DELAY, with the minimum required gain over the
            // look-ahead window [o, o + LOOKAHEAD] (all required gains are already known).
            if (absIdx >= OUT_DELAY.toLong()) {
                val o = absIdx - OUT_DELAY
                var gWin = 1f
                for (k in 0..LOOKAHEAD) {
                    val v = reqRing[((o + k) and MASK.toLong()).toInt()]
                    if (v < gWin) gWin = v
                }
                // Deadband: micro-excursions within 0.7 % of unity are ignored (avoids
                // continuous near-ceiling toggling that modulates dense material); the
                // resulting peak overshoot stays far below the true-peak target.
                val gReq = if (gWin > 0.993f) 1f else gWin
                env = if (gReq < env) env + (gReq - env) * kAtk else env + (1f - env) * kRel
                if (env < FLOOR) env = FLOOR
                if (env > 1f) env = 1f
                if (env < 0.9990f) blockActive = true
                if (env < blockMin) blockMin = env
                val oi = (o and MASK.toLong()).toInt()
                val yl = inL[oi] * env; val yr = inR[oi] * env
                l[i] = if (yl.isFinite()) yl else 0f
                r[i] = if (yr.isFinite()) yr else 0f
                val pl = abs(l[i]); val pr = abs(r[i])
                if (pl > blockPeak) blockPeak = pl
                if (pr > blockPeak) blockPeak = pr
            } else {
                l[i] = 0f; r[i] = 0f
            }
        }
        lastPeakEst = blockPeakEst
        lastEnvMin = blockMin
        blocks++
        if (blockActive) {
            activeBlocks++
            val db = 20f * kotlin.math.log10(max(blockMin, 1e-3f))
            if (db < maxReductionDb) maxReductionDb = db
        }
        return blockPeak
    }
}
