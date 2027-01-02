package com.sonicsphere.core.stage

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10

/**
 * v0.42 — single engine-bias compensator (V0.41 DSP reused; the V0.41 azimuth mean-subtraction that inverted residual pans was removed in the stage) (audio thread: no allocation, no lock).
 *
 * Design change from v0.40: the wet-only counter-weight was removed. v0.40 stacked two balance
 * actuators (wet counter-weight + final per-band servo) while the dry core was itself widened by
 * an M/S side boost, so stationary and moving pans were corrected twice, slowly, and movement
 * (C) leaked into the learned bias (B). v0.41 makes the signal path balance-neutral at the source
 * (dry core exact, wet source side kept, side boost faded out on panned sources) and leaves ONE
 * slow per-band trim here for the residual stationary bias.
 *
 * Observer rules:
 *  - A (original pan) cancels in (out − in) and is never recentred.
 *  - B (engine bias) is the residual (out − in − applied correction), learned per band only
 *    while SMART is at rest (motion envelope low).
 *  - C (intentional SMART movement) is never learned: during and just after a gesture the bias
 *    estimate is frozen and the correction is held (no inverse movement, no pumping).
 *  - The correction is power-neutral per band (gainL × gainR = 1), bounded ±[FINAL_MAX_DB] dB,
 *    slew limited to [FINAL_SLEW_DB_S] dB/s, and relaxed to 0 on silence.
 */
class StereoBalanceV042(private val sampleRate: Int) {
    companion object {
        const val QUIET_PAN = 0.30f
        const val EST_TAU_S = 1.20f
        const val CORR_TAU_S = 0.25f
        const val WET_MAX_DB = 0.0f
        const val WET_SLEW_DB_S = 0.0f
        const val FINAL_MAX_DB = 2.4f
        const val FINAL_SLEW_DB_S = 1.50f
        const val BIAS_TAU_S = 0.80f
        const val BIAS_TAU_MOVE_S = 0.80f
        const val MOVE_GATE_LO = 0.10f
        const val MOVE_GATE_HI = 0.50f
        /** Time constant of the recent-movement envelope (freezes learning just after a gesture). */
        const val MOTION_TAU_S = 0.35f
        const val PAN_CENTER_DB = 3.00f
        const val SMOOTH_TAU_S = 0.40f
        const val PAN_GATE_WIDTH = 1.00f
        const val RELAX_TAU_S = 2.0f
        const val BAND_MIN_SHARE = 0.02
    }

    // ---- wet observation only (telemetry; no actuator in v0.41)
    var wetBalanceDb: Float = 0f; private set
    var wetCorrectionDb: Float = 0f; private set
    var lastWetBalDb: Float = 0f; private set
    var quietBlocks: Long = 0L; private set
    var totalBlocks: Long = 0L; private set
    var activeBlocks: Long = 0L; private set
    var maxWetCorrectionDb: Float = 0f; private set

    // ---- final-bus per-band engine-bias trim
    var biasLowDb: Float = 0f; private set
    var biasHighDb: Float = 0f; private set
    var corrLowDb: Float = 0f; private set
    var corrHighDb: Float = 0f; private set
    var lastInLowBalDb: Float = 0f; private set
    var lastInHighBalDb: Float = 0f; private set
    var lastOutLowBalDb: Float = 0f; private set
    var lastOutHighBalDb: Float = 0f; private set
    var lastFinalBalDb: Float = 0f; private set
    var maxCorrLowDb: Float = 0f; private set
    var maxCorrHighDb: Float = 0f; private set
    var finalQuietBlocks: Long = 0L; private set
    var finalActiveBlocks: Long = 0L; private set
    var finalBlocks: Long = 0L; private set
    var bandUpdatesLow: Long = 0L; private set
    var bandUpdatesHigh: Long = 0L; private set
    var residualLowDb: Float = 0f; private set
    var residualHighDb: Float = 0f; private set
    var lastGate: Float = 1f; private set
    var lastBiasMove: Float = 0f; private set
    /** v0.41 diagnostic: fraction of the learning rate really applied (0 = frozen gesture). */
    var lastLearnWeight: Float = 1f; private set
    var frozenBlocks: Long = 0L; private set
    private var motionEnv = 0f
    private var inLowL2s = 0.0; private var inLowR2s = 0.0; private var inHighL2s = 0.0; private var inHighR2s = 0.0
    private var outLowL2s = 0.0; private var outLowR2s = 0.0; private var outHighL2s = 0.0; private var outHighR2s = 0.0
    private var outL2s = 0.0; private var outR2s = 0.0
    private var smoothedInit = false

    fun reset() {
        wetBalanceDb = 0f; wetCorrectionDb = 0f; lastWetBalDb = 0f
        quietBlocks = 0L; totalBlocks = 0L; activeBlocks = 0L; maxWetCorrectionDb = 0f
        biasLowDb = 0f; biasHighDb = 0f; corrLowDb = 0f; corrHighDb = 0f
        lastInLowBalDb = 0f; lastInHighBalDb = 0f; lastOutLowBalDb = 0f; lastOutHighBalDb = 0f; lastFinalBalDb = 0f
        maxCorrLowDb = 0f; maxCorrHighDb = 0f
        finalQuietBlocks = 0L; finalActiveBlocks = 0L; finalBlocks = 0L; bandUpdatesLow = 0L; bandUpdatesHigh = 0L
        residualLowDb = 0f; residualHighDb = 0f; lastGate = 1f; lastBiasMove = 0f; lastLearnWeight = 1f
        frozenBlocks = 0L; motionEnv = 0f
        inLowL2s = 0.0; inLowR2s = 0.0; inHighL2s = 0.0; inHighR2s = 0.0
        outLowL2s = 0.0; outLowR2s = 0.0; outHighL2s = 0.0; outHighR2s = 0.0; outL2s = 0.0; outR2s = 0.0
        smoothedInit = false
    }

    fun correctionDb(): Float = 0f
    fun gainL(): Float = 1f
    fun gainR(): Float = 1f
    fun finalLowGainL(): Float = Math.pow(10.0, corrLowDb / 40.0).toFloat()
    fun finalLowGainR(): Float = Math.pow(10.0, -corrLowDb / 40.0).toFloat()
    fun finalHighGainL(): Float = Math.pow(10.0, corrHighDb / 40.0).toFloat()
    fun finalHighGainR(): Float = Math.pow(10.0, -corrHighDb / 40.0).toFloat()

    /** Observe the wet bus balance for telemetry only. No gain is applied to the wet layer. */
    fun observeWet(n: Int, wetL2: Double, wetR2: Double, wetPresent: Boolean) {
        totalBlocks++
        val eps = 1e-18
        val bal = if (wetL2 > eps && wetR2 > eps) (10.0 * log10(wetL2 / wetR2)).toFloat().coerceIn(-30f, 30f) else 0f
        lastWetBalDb = bal
        if (!wetPresent) return
        val k = (1f - exp(-n.toDouble() / (sampleRate * EST_TAU_S))).toFloat()
        wetBalanceDb += (bal - wetBalanceDb) * k
    }

    /**
     * Final-bus per-band update. Band powers are L/R powers (linear) of the ORIGINAL input and of
     * the pre-guard rendered output. [quiet] = azimuth commands inside [QUIET_PAN]; [azMove] =
     * largest absolute azimuth command (drives the movement envelope that freezes learning).
     * No allocation.
     */
    fun updateFinal(
        n: Int, quiet: Boolean, programme: Boolean,
        inLowL2: Double, inLowR2: Double, inHighL2: Double, inHighR2: Double,
        outLowL2: Double, outLowR2: Double, outHighL2: Double, outHighR2: Double,
        outL2: Double, outR2: Double,
        quietGate: Float = if (quiet) 1f else 0f,
        azMove: Float = 0f,
    ) {
        finalBlocks++
        lastGate = quietGate.coerceIn(0f, 1f)
        if (quiet) finalQuietBlocks++
        val eps = 1e-18
        val kS = (1f - exp(-n.toDouble() / (sampleRate * SMOOTH_TAU_S))).toFloat()
        if (!smoothedInit && outL2 + outR2 > eps) {
            inLowL2s = inLowL2; inLowR2s = inLowR2; inHighL2s = inHighL2; inHighR2s = inHighR2
            outLowL2s = outLowL2; outLowR2s = outLowR2; outHighL2s = outHighL2; outHighR2s = outHighR2
            outL2s = outL2; outR2s = outR2; smoothedInit = true
        } else {
            inLowL2s += (inLowL2 - inLowL2s) * kS; inLowR2s += (inLowR2 - inLowR2s) * kS
            inHighL2s += (inHighL2 - inHighL2s) * kS; inHighR2s += (inHighR2 - inHighR2s) * kS
            outLowL2s += (outLowL2 - outLowL2s) * kS; outLowR2s += (outLowR2 - outLowR2s) * kS
            outHighL2s += (outHighL2 - outHighL2s) * kS; outHighR2s += (outHighR2 - outHighR2s) * kS
            outL2s += (outL2 - outL2s) * kS; outR2s += (outR2 - outR2s) * kS
        }
        lastInLowBalDb = balDb(inLowL2s, inLowR2s)
        lastInHighBalDb = balDb(inHighL2s, inHighR2s)
        lastOutLowBalDb = balDb(outLowL2s, outLowR2s)
        lastOutHighBalDb = balDb(outHighL2s, outHighR2s)
        lastFinalBalDb = balDb(outL2s, outR2s)
        if (!programme || outL2 + outR2 < eps) {
            val k = (1f - exp(-n.toDouble() / (sampleRate * RELAX_TAU_S))).toFloat()
            corrLowDb += (0f - corrLowDb) * k
            corrHighDb += (0f - corrHighDb) * k
            return
        }
        // Movement envelope: rises at once with the azimuth command, decays with MOTION_TAU_S.
        val kM = (1f - exp(-n.toDouble() / (sampleRate * MOTION_TAU_S))).toFloat()
        motionEnv += (azMove.coerceAtLeast(0f) - motionEnv) * kM
        val moveAmt = ((motionEnv - MOVE_GATE_LO) / (MOVE_GATE_HI - MOVE_GATE_LO)).coerceIn(0f, 1f)
        lastBiasMove = moveAmt
        val learn = 1f - moveAmt
        lastLearnWeight = learn
        val resLow = (lastOutLowBalDb - lastInLowBalDb - corrLowDb).coerceIn(-8f, 8f)
        val resHigh = (lastOutHighBalDb - lastInHighBalDb - corrHighDb).coerceIn(-8f, 8f)
        residualLowDb = resLow; residualHighDb = resHigh
        val inLowTot = inLowL2s + inLowR2s; val inHighTot = inHighL2s + inHighR2s
        val outLowTot = outLowL2s + outLowR2s; val outHighTot = outHighL2s + outHighR2s
        val outTot = outL2s + outR2s
        if (learn <= 0.001f) {
            frozenBlocks++
        } else {
            val kb = (1f - exp(-n.toDouble() / (sampleRate * BIAS_TAU_S))).toFloat() * learn
            if (inLowTot > BAND_MIN_SHARE * outTot && outLowTot > 1e-15) {
                biasLowDb = (biasLowDb + (resLow - biasLowDb) * kb).coerceIn(-6f, 6f)
                bandUpdatesLow++
            }
            if (inHighTot > BAND_MIN_SHARE * outTot && outHighTot > 1e-15) {
                biasHighDb = (biasHighDb + (resHigh - biasHighDb) * kb).coerceIn(-6f, 6f)
                bandUpdatesHigh++
            }
        }
        val kc = (1f - exp(-n.toDouble() / (sampleRate * CORR_TAU_S))).toFloat()
        val maxStep = FINAL_SLEW_DB_S * n / sampleRate
        corrLowDb = slewTo(corrLowDb, (-biasLowDb).coerceIn(-FINAL_MAX_DB, FINAL_MAX_DB), kc, maxStep)
        corrHighDb = slewTo(corrHighDb, (-biasHighDb).coerceIn(-FINAL_MAX_DB, FINAL_MAX_DB), kc, maxStep)
        if (abs(corrLowDb) > 0.02f || abs(corrHighDb) > 0.02f) finalActiveBlocks++
        if (abs(corrLowDb) > maxCorrLowDb) maxCorrLowDb = abs(corrLowDb)
        if (abs(corrHighDb) > maxCorrHighDb) maxCorrHighDb = abs(corrHighDb)
    }

    private fun slewTo(cur: Float, target: Float, k: Float, maxStep: Float): Float {
        var next = cur + (target - cur) * k
        val d = next - cur
        if (d > maxStep) next = cur + maxStep else if (d < -maxStep) next = cur - maxStep
        return next.coerceIn(-FINAL_MAX_DB, FINAL_MAX_DB)
    }

    private fun balDb(l2: Double, r2: Double): Float =
        if (l2 > 1e-18 && r2 > 1e-18) (10.0 * log10(l2 / r2)).toFloat().coerceIn(-30f, 30f) else 0f

    fun quietPct(): Float = finalQuietPct()
    fun activePct(): Float = finalActivePct()
    fun residualLow(): Float = residualLowDb
    fun residualHigh(): Float = residualHighDb
    fun finalQuietPct(): Float = if (finalBlocks == 0L) 0f else 100f * finalQuietBlocks / finalBlocks
    fun finalActivePct(): Float = if (finalBlocks == 0L) 0f else 100f * finalActiveBlocks / finalBlocks
}
