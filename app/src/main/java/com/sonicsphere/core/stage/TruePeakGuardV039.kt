package com.sonicsphere.core.stage

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin

/**
 * v0.38 — true-peak look-ahead guard (V0.37 DSP), with an honest activity metric.
 * Audio thread: no allocation, no lock, no I/O.
 *
 * v0.38 fix: V0.37 counted a block as "active" as soon as the gain fell below 0.999 (−0.009 dB),
 * which inflated the reported activity (16–18 % of blocks in A/B while the largest reduction was
 * only −0.1 dB). V0.38 counts a block active only when the guard reduces the peak by at least
 * 0.05 dB ([ACTIVE_REDUCTION_DB]); the legacy threshold is kept as [touchedPct] for audit.
 *
 * Original V0.37 description:
 *
 * Same 4x windowed-sinc estimator family as the V0.35 guard (12 taps, 3 inter-sample phases,
 * 0.95 FS ceiling, 128-sample look-ahead, 7-sample estimator look-ahead, 135 samples latency).
 * Three changes fix the V0.35 residual and CPU cost:
 *  1. the sliding minimum over the look-ahead window now uses a monotonic ring deque: O(1)
 *     amortised per sample instead of scanning 129 entries per sample (the dominant V0.35 CPU
 *     cost); identical gain requests produce the identical minimum;
 *  2. the gain release is 15 ms instead of 120 ms. A bass transient can no longer duck the
 *     whole spectrum (voice included) for >100 ms; the envelope recovers between kicks. The
 *     look-ahead window still guarantees every future peak has its gain ready before it arrives;
 *  3. the convolution is skipped when the 12-sample window is far below the ceiling (safe
 *     bound from the sum of absolute coefficients), saving work in quiet passages.
 * Output is stereo-linked (never alters balance), bit-exact passthrough when inactive.
 */
class TruePeakGuardV039(private val sampleRate: Int, val ceiling: Float = DEFAULT_CEILING) {
    companion object {
        const val DEFAULT_CEILING = 0.95f
        const val TAPS = 12
        const val HALF = 5
        const val LOOKAHEAD = 128
        const val ATTACK_S = 0.0006f
        /** v0.36: fast recovery (15 ms) removes the 120 ms voice/bass pumping of V0.35. */
        const val RELEASE_S = 0.015f
        const val FLOOR = 0.50f
        const val EST_DELAY = 7
        const val OUT_DELAY = EST_DELAY + LOOKAHEAD
        /** v0.38: minimum reduction for a block to count as really active (0.05 dB). */
        const val ACTIVE_REDUCTION_DB = 0.05f
        private const val ACTIVE_GAIN = 0.9942523f // 10^(-0.05/20)
        private const val RING = 512
        private const val MASK = RING - 1
        private const val WIN = LOOKAHEAD + 1
    }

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
    /** Safe upper bound: |true peak| <= max|sample| * maxPhase(sum|coef|). */
    private val boundFactor: Float = run {
        var m = 0f
        for (p in 0 until 3) {
            var s = 0f
            for (k in 0 until TAPS) s += abs(coef[p][k])
            if (s > m) m = s
        }
        m
    }
    private val skipThreshold: Float = ceiling / boundFactor

    private val inL = FloatArray(RING)
    private val inR = FloatArray(RING)
    // Monotonic deque of gain requests: indices increase, values non-decreasing.
    private val dqIdx = LongArray(RING)
    private val dqVal = FloatArray(RING)
    private var dqHead = 0
    private var dqTail = 0
    private var dqCount = 0
    private var written = 0L
    private var env = 1f
    private var lastEnvMin = 1f
    private var lastPeakEst = 0f
    private var kAtk = 1f
    private var kRel = 1f
    private var blocks = 0L
    private var activeBlocks = 0L
    private var touchedBlocks = 0L
    private var maxReductionDb = 0f
    private var bypassGain = false

    init {
        kAtk = (1.0 - exp(-1.0 / (sampleRate * ATTACK_S))).toFloat()
        kRel = (1.0 - exp(-1.0 / (sampleRate * RELEASE_S))).toFloat()
        java.util.Arrays.fill(inL, 0f); java.util.Arrays.fill(inR, 0f)
        java.util.Arrays.fill(dqVal, 1f)
    }

    private fun resetState() {
        java.util.Arrays.fill(inL, 0f); java.util.Arrays.fill(inR, 0f); java.util.Arrays.fill(dqVal, 1f)
        dqHead = 0; dqTail = 0; dqCount = 0
        written = 0L; env = 1f; lastEnvMin = 1f; lastPeakEst = 0f
    }

    fun reset() {
        resetState()
        blocks = 0L; activeBlocks = 0L; touchedBlocks = 0L; maxReductionDb = 0f; bypassGain = false
    }

    /** Test/A-B only: keep the 135-sample latency but apply unity gain (no peak reduction). */
    fun setBypassGain(on: Boolean) { bypassGain = on }

    fun clearAudio() = resetState()

    fun activePct(): Float = if (blocks == 0L) 0f else (100.0 * activeBlocks / blocks).toFloat()
    /** Legacy V0.37 threshold (gain < 0.999): kept for audit, not an audible-activity figure. */
    fun touchedPct(): Float = if (blocks == 0L) 0f else (100.0 * touchedBlocks / blocks).toFloat()
    fun maxReductionDb(): Float = maxReductionDb
    fun lastEstimatedPeak(): Float = lastPeakEst
    /** v0.39 diagnostic only: minimum gain applied during the last processed block. */
    fun lastBlockMinGain(): Float = lastEnvMin

    fun process(l: FloatArray, r: FloatArray, n: Int): Float {
        var blockPeak = 0f
        var blockActive = false
        var blockTouched = false
        var blockMin = 1f
        var blockPeakEst = 0f
        val c0 = coef[0]; val c1 = coef[1]; val c2 = coef[2]
        var head = dqHead; var tail = dqTail; var count = dqCount
        var envL = env
        var writtenL = written
        val skip = skipThreshold
        val ceil = ceiling
        for (i in 0 until n) {
            val xl = l[i]; val xr = r[i]
            val wi = (writtenL and MASK.toLong()).toInt()
            inL[wi] = xl; inR[wi] = xr
            writtenL++
            // Request for t = written-1 - EST_DELAY once its +HALF look-ahead is available.
            if (writtenL >= (EST_DELAY + HALF + 2).toLong()) {
                val t = writtenL - 1 - EST_DELAY
                val base = (t - (HALF - 1)) and MASK.toLong()
                // Peak of the 12 input samples in the window (cheap safety bound).
                var winMax = 0f
                for (k in 0 until TAPS) {
                    val idx = ((base + k) and MASK.toLong()).toInt()
                    val a = abs(inL[idx]); val b = abs(inR[idx])
                    if (a > winMax) winMax = a
                    if (b > winMax) winMax = b
                }
                val req: Float
                if (winMax <= skip) {
                    req = 1f
                } else {
                    var p1l = 0f; var p1r = 0f; var p2l = 0f; var p2r = 0f; var p3l = 0f; var p3r = 0f
                    for (k in 0 until TAPS) {
                        val idx = ((base + k) and MASK.toLong()).toInt()
                        val a = inL[idx]; val b = inR[idx]
                        val k0 = c0[k]; val k1 = c1[k]; val k2 = c2[k]
                        p1l += a * k0; p1r += b * k0
                        p2l += a * k1; p2r += b * k1
                        p3l += a * k2; p3r += b * k2
                    }
                    var tp = winMax
                    val a1 = abs(p1l); if (a1 > tp) tp = a1
                    val b1 = abs(p1r); if (b1 > tp) tp = b1
                    val a2 = abs(p2l); if (a2 > tp) tp = a2
                    val b2 = abs(p2r); if (b2 > tp) tp = b2
                    val a3 = abs(p3l); if (a3 > tp) tp = a3
                    val b3 = abs(p3r); if (b3 > tp) tp = b3
                    if (tp > blockPeakEst) blockPeakEst = tp
                    req = if (tp > ceil) (ceil / tp).coerceIn(FLOOR, 1f) else 1f
                }
                // Push into monotonic deque (pop values >= req).
                while (count > 0) {
                    val last = (tail - 1) and MASK
                    if (dqVal[last] < req) break
                    tail = last; count--
                }
                dqIdx[tail] = t; dqVal[tail] = req
                tail = (tail + 1) and MASK; count++
                // Expire requests older than the current output's look-ahead window.
                val minIdx = t - LOOKAHEAD
                while (count > 0 && dqIdx[head] < minIdx) {
                    head = (head + 1) and MASK; count--
                }
            }
            if (writtenL > OUT_DELAY.toLong()) {
                val o = writtenL - 1 - OUT_DELAY
                val gWin = if (count > 0) dqVal[head] else 1f
                val gReq = if (gWin > 0.993f || bypassGain) 1f else gWin
                envL = if (gReq < envL) envL + (gReq - envL) * kAtk else envL + (1f - envL) * kRel
                if (envL < FLOOR) envL = FLOOR
                if (envL > 1f) envL = 1f
                if (envL < 0.9990f) blockTouched = true
                if (envL <= ACTIVE_GAIN) blockActive = true
                if (envL < blockMin) blockMin = envL
                val oi = (o and MASK.toLong()).toInt()
                val yl = inL[oi] * envL; val yr = inR[oi] * envL
                val fl = if (yl.isFinite()) yl else 0f
                val fr = if (yr.isFinite()) yr else 0f
                l[i] = fl; r[i] = fr
                val pl = abs(fl); val pr = abs(fr)
                if (pl > blockPeak) blockPeak = pl
                if (pr > blockPeak) blockPeak = pr
            } else {
                l[i] = 0f; r[i] = 0f
            }
        }
        written = writtenL; env = envL
        dqHead = head; dqTail = tail; dqCount = count
        lastPeakEst = blockPeakEst
        lastEnvMin = blockMin
        blocks++
        if (blockTouched) touchedBlocks++
        if (blockActive) {
            activeBlocks++
            val db = 20f * kotlin.math.log10(max(blockMin, 1e-3f))
            if (db < maxReductionDb) maxReductionDb = db
        }
        return blockPeak
    }
}
