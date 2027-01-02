package com.sonicsphere.core.stage

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10

/**
 * v0.38 — always-active unbiased stereo balance servo (audio thread: no allocation).
 *
 * Measures the input balance and the real final-bus balance (low < 1.4 kHz, high > 1.4 kHz) and
 * drives a power-neutral correction bounded to ±[FINAL_MAX_DB] dB, slew [FINAL_SLEW_DB_S] dB/s,
 * bias τ [BIAS_TAU_S], correlation τ [CORR_TAU_S]. The estimated engine bias is
 * (out − in) − applied correction, so an intentional pan/movement (in = out) is never corrected.
 * The v0.37 "quiet gate" was reclassified as dead (D2): the servo ignores it; [lastGate] is kept
 * as a diagnostic only. v0.40: the wet counter-weight ([update], targetWetBalDb) now follows
 * the source pan instead of forcing 0 dB; the final-bus servo (updateFinal) is unchanged.
 */
class StereoBalanceV040(private val sampleRate: Int) { // v0.38: always-active unbiased final servo
    companion object {
        const val QUIET_PAN = 0.30f
        const val EST_TAU_S = 1.20f
        const val EST_TAU_PAN_S = 2.00f
        const val CORR_TAU_S = 0.25f
        const val WET_MAX_DB = 2.0f
        const val WET_SLEW_DB_S = 0.80f
        /** Bound of the final-bus band correction (±dB). */
        const val FINAL_MAX_DB = 2.4f
        /** Slow slew of the final-bus correction (dB/s): progressive, reversible. */
        const val FINAL_SLEW_DB_S = 1.50f
        /** Time constant of the slow out−in bias estimate per band, at rest. */
        const val BIAS_TAU_S = 0.80f
        /** v0.40: compromise biasτ during centred deliberate gestures (v0.38 = 0.80 s,
         *  v0.39 = 3.00 s). 1.80 s keeps the DREAMSCAPE errAbs gain without the -0.695 dB
         *  signed residual of the 3 s setting (measured by V040BalanceTest). */
        const val BIAS_TAU_MOVE_S = 1.80f
        /** v0.39: azimuth movement window that blends rest τ to gesture τ. */
        const val MOVE_GATE_LO = 0.15f
        const val MOVE_GATE_HI = 0.85f
        /** v0.39: input pan magnitude (dB) above which the estimator keeps the V0.38 speed. */
        const val PAN_CENTER_DB = 3.00f
        /** Smoothing of band energies before computing balance (stable estimate). */
        const val SMOOTH_TAU_S = 0.40f
        /** v0.36: width of the continuous pan gate used for the final-bus estimate. */
        const val PAN_GATE_WIDTH = 1.00f
        const val RELAX_TAU_S = 2.0f
        /** Minimum band energy (relative to total) for a band estimate to be updated. */
        const val BAND_MIN_SHARE = 0.02
    }

    // ---- wet counter-weight (V0.33 logic kept)
    var wetBalanceDb: Float = 0f; private set
    var wetCorrectionDb: Float = 0f; private set
    var lastWetBalDb: Float = 0f; private set
    var quietBlocks: Long = 0L; private set
    var totalBlocks: Long = 0L; private set
    var activeBlocks: Long = 0L; private set
    var maxWetCorrectionDb: Float = 0f; private set

    // ---- final-bus per-band servo (V0.34)
    /** Slow engine-induced bias estimates (out − in), positive = engine adds left energy. */
    var biasLowDb: Float = 0f; private set
    var biasHighDb: Float = 0f; private set
    /** Applied final-bus corrections (positive = raise L / lower R). */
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
    /** v0.36: last residual out−in balance error AFTER removing the applied correction (dB). */
    var residualLowDb: Float = 0f; private set
    var residualHighDb: Float = 0f; private set
    /** v0.38: last movement-aware gate really used by the final-bus servo (1 = rest, 0.10 = gesture). */
    var lastGate: Float = 1f; private set
    /** v0.39 diagnostic: blended movement amount of the bias estimate (0 = rest, 1 = gesture). */
    var lastBiasMove: Float = 0f; private set
    // v0.36: smoothed band energies (τ 0.20 s) used for the bias estimate and telemetry.
    // Per-block (5 ms) band balances swing by tens of dB when one channel has little energy in a
    // band; estimating the bias from smoothed energies keeps the integrator stable and unbiased.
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
        residualLowDb = 0f; residualHighDb = 0f; lastGate = 1f; lastBiasMove = 0f
        inLowL2s = 0.0; inLowR2s = 0.0; inHighL2s = 0.0; inHighR2s = 0.0
        outLowL2s = 0.0; outLowR2s = 0.0; outHighL2s = 0.0; outHighR2s = 0.0; outL2s = 0.0; outR2s = 0.0
        smoothedInit = false
    }

    fun correctionDb(): Float = wetCorrectionDb
    fun gainL(): Float = Math.pow(10.0, wetCorrectionDb / 40.0).toFloat()
    fun gainR(): Float = Math.pow(10.0, -wetCorrectionDb / 40.0).toFloat()
    fun finalLowGainL(): Float = Math.pow(10.0, corrLowDb / 40.0).toFloat()
    fun finalLowGainR(): Float = Math.pow(10.0, -corrLowDb / 40.0).toFloat()
    fun finalHighGainL(): Float = Math.pow(10.0, corrHighDb / 40.0).toFloat()
    fun finalHighGainR(): Float = Math.pow(10.0, -corrHighDb / 40.0).toFloat()

    /**
     * Wet counter-weight update. V0.40: the wet layer is balanced to the SOURCE pan
     * ([targetWetBalDb], the dry input balance), not forcibly to 0 dB. A centred source keeps
     * the V0.33 behaviour; a deliberately panned source keeps its pan in the wet layer while the
     * engine-induced wet bias is still removed (no recentring of intentional pans).
     */
    fun update(n: Int, wetL2: Double, wetR2: Double, quiet: Boolean, wetPresent: Boolean, targetWetBalDb: Float = 0f) {
        totalBlocks++
        val eps = 1e-18
        val bal = if (wetL2 > eps && wetR2 > eps) (10.0 * log10(wetL2 / wetR2)).toFloat().coerceIn(-30f, 30f) else 0f
        lastWetBalDb = bal
        if (!wetPresent) {
            val k = (1f - exp(-n.toDouble() / (sampleRate * RELAX_TAU_S))).toFloat()
            wetCorrectionDb += (0f - wetCorrectionDb) * k
            return
        }
        if (quiet) quietBlocks++
        val tau = if (quiet) EST_TAU_S else EST_TAU_PAN_S
        val k = (1f - exp(-n.toDouble() / (sampleRate * tau))).toFloat()
        wetBalanceDb += (bal - wetBalanceDb) * k
        val target = (targetWetBalDb.coerceIn(-18f, 18f) - wetBalanceDb).coerceIn(-WET_MAX_DB, WET_MAX_DB)
        val kc = (1f - exp(-n.toDouble() / (sampleRate * CORR_TAU_S))).toFloat()
        var next = wetCorrectionDb + (target - wetCorrectionDb) * kc
        val maxStep = WET_SLEW_DB_S * n / sampleRate
        val d = next - wetCorrectionDb
        if (d > maxStep) next = wetCorrectionDb + maxStep else if (d < -maxStep) next = wetCorrectionDb - maxStep
        wetCorrectionDb = next.coerceIn(-WET_MAX_DB, WET_MAX_DB)
        if (abs(wetCorrectionDb) > 0.02f) activeBlocks++
        if (abs(wetCorrectionDb) > maxWetCorrectionDb) maxWetCorrectionDb = abs(wetCorrectionDb)
    }

    /**
     * Final-bus per-band update. Band powers are L/R powers (linear) of the ORIGINAL input and of
     * the FINAL rendered rest (corrected, before limiter). [quiet] = every azimuth command is
     * inside [QUIET_PAN]; [programme] = the block carries audible programme material.
     * Also stores the last measured balances for telemetry. No allocation.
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
            // No audible programme: relax the correction slowly toward 0 (reversible).
            val k = (1f - exp(-n.toDouble() / (sampleRate * RELAX_TAU_S))).toFloat()
            corrLowDb += (0f - corrLowDb) * k
            corrHighDb += (0f - corrHighDb) * k
            return
        }
        val inLowTot = inLowL2s + inLowR2s; val inHighTot = inHighL2s + inHighR2s
        val outLowTot = outLowL2s + outLowR2s; val outHighTot = outHighL2s + outHighR2s
        val outTot = outL2s + outR2s
        // v0.37 FIX: V0.34 targeted -bias while the error still CONTAINED the applied correction,
        // so the closed loop converged to -engineBias/2 (residual ~0.88 dB in DREAMSCAPE) and even
        // less on the low band (the correction only reached the rest bus, not the bass bus).
        // From v0.36 the correction is applied uniformly to the whole low band (bass + rest low)
        // and to the high band, so the applied balance shift equals corrLowDb / corrHighDb dB.
        // The estimated ENGINE bias is therefore (out - in) - applied correction. The loop is now
        // an unbiased integrator: a steady engine bias converges fully; an intentional pan never
        // creates an error (in = out, correction 0) and stays untouched.
        // v0.38 (D2): quietGate is diagnostic only; the servo is always active.
        val resLow = (lastOutLowBalDb - lastInLowBalDb - corrLowDb).coerceIn(-8f, 8f)
        val resHigh = (lastOutHighBalDb - lastInHighBalDb - corrHighDb).coerceIn(-8f, 8f)
        residualLowDb = resLow; residualHighDb = resHigh
        // v0.39: movement-aware bias time constant, gated to centred sources. At rest, or when
        // the source is deliberately panned (> PAN_CENTER_DB), the estimate keeps the V0.38
        // speed so a real engine bias on a panned source is corrected as before. When the source
        // is centred AND a deliberate pan gesture is active, the bias estimate slows to
        // τ BIAS_TAU_MOVE_S = 1.80 s (v0.38 was 0.80 s, v0.39 3.00 s) so gesture-synced balance
        // swings are not learned as engine bias and over-corrected (v0.38 DREAMSCAPE errAbs
        // 1.372 dB). The estimator never freezes: it keeps converging.
        val moveAmt = ((azMove - MOVE_GATE_LO) / (MOVE_GATE_HI - MOVE_GATE_LO)).coerceIn(0f, 1f)
        val inBalNow = balDb(inLowL2s + inHighL2s, inLowR2s + inHighR2s)
        val centerAmt = (1f - abs(inBalNow) / PAN_CENTER_DB).coerceIn(0f, 1f)
        val slowAmt = moveAmt * centerAmt
        lastBiasMove = slowAmt
        val tauBias = BIAS_TAU_S + (BIAS_TAU_MOVE_S - BIAS_TAU_S) * slowAmt
        val kb = (1f - exp(-n.toDouble() / (sampleRate * tauBias))).toFloat()
        if (inLowTot > BAND_MIN_SHARE * outTot && outLowTot > 1e-15) {
            biasLowDb = (biasLowDb + (resLow - biasLowDb) * kb).coerceIn(-6f, 6f)
            bandUpdatesLow++
        }
        if (inHighTot > BAND_MIN_SHARE * outTot && outHighTot > 1e-15) {
            biasHighDb = (biasHighDb + (resHigh - biasHighDb) * kb).coerceIn(-6f, 6f)
            bandUpdatesHigh++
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

    fun quietPct(): Float = if (totalBlocks == 0L) 0f else 100f * quietBlocks / totalBlocks
    fun activePct(): Float = if (totalBlocks == 0L) 0f else 100f * activeBlocks / totalBlocks
    fun residualLow(): Float = residualLowDb
    fun residualHigh(): Float = residualHighDb
    fun finalQuietPct(): Float = if (finalBlocks == 0L) 0f else 100f * finalQuietBlocks / finalBlocks
    fun finalActivePct(): Float = if (finalBlocks == 0L) 0f else 100f * finalActiveBlocks / finalBlocks
}
