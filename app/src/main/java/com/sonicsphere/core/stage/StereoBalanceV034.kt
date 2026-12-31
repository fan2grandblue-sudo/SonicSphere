package com.sonicsphere.core.stage

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10

/**
 * v0.34 — multi-point adaptive stereo balance controller (audio thread: no allocation).
 *
 * V0.33 only balanced the WET sum, and its A/B bench still showed a residual engine-induced
 * imbalance: the side boost was applied to the dry core as well (M/S widening raises the
 * dominant channel of an asymmetric mix), the wet layers then added their own share, and a
 * DREAMSCAPE centred piece kept a 1.50 dB bias on the final signal (docs/AUDIT_V034.md).
 *
 * V0.34 measures FOUR things separately:
 *  1. the ORIGINAL input balance (left/right power of the incoming music);
 *  2. the WET balance (spatial layers, after side boost) — slow counter-weight inherited from
 *     V0.33 (power-neutral, ±2 dB, only while the pan command is quiet);
 *  3. the ENGINE-INDUCED bias on the FINAL rest bus, per band: (out − in) balance in the
 *     low-mid band (< 1.4 kHz, measured on the actual output) and in the high band (> 1.4 kHz);
 *  4. the FINAL output balance (what is really sent to the limiter).
 *
 * The correction of the final bus is a power-neutral pair of gains per band (L × 10^(+c/40),
 * R × 10^(−c/40), so L×R power product stays 1) bounded to ±[FINAL_MAX_DB] dB, slew-limited to
 * [FINAL_SLEW_DB_S] dB/s, smoothed with τ 0.35 s, updated only while the pan command is quiet
 * (|az| < QUIET_PAN) and the programme is audible. It targets the *difference* between output
 * and input, never the absolute output balance: an intentionally panned mix stays panned
 * (in = out → error 0 → no correction). During an active gesture the estimate is frozen and
 * the correction is held (the movement is not cancelled); without programme it relaxes to 0.
 * The dry core keeps a symmetric widening (power 0.90 of the wet boost): the image stays wide
 * and dynamic while the balance servo removes any engine-induced centre shift on the final bus.
 */
class StereoBalanceV034(private val sampleRate: Int) {
    companion object {
        const val QUIET_PAN = 0.30f
        const val EST_TAU_S = 1.20f
        const val EST_TAU_PAN_S = 2.00f
        const val CORR_TAU_S = 0.35f
        const val WET_MAX_DB = 2.0f
        const val WET_SLEW_DB_S = 0.80f
        /** Bound of the final-bus band correction (±dB). */
        const val FINAL_MAX_DB = 2.4f
        /** Slow slew of the final-bus correction (dB/s): progressive, reversible. */
        const val FINAL_SLEW_DB_S = 0.60f
        /** Time constant of the slow out−in bias estimate per band. */
        const val BIAS_TAU_S = 1.00f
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

    fun reset() {
        wetBalanceDb = 0f; wetCorrectionDb = 0f; lastWetBalDb = 0f
        quietBlocks = 0L; totalBlocks = 0L; activeBlocks = 0L; maxWetCorrectionDb = 0f
        biasLowDb = 0f; biasHighDb = 0f; corrLowDb = 0f; corrHighDb = 0f
        lastInLowBalDb = 0f; lastInHighBalDb = 0f; lastOutLowBalDb = 0f; lastOutHighBalDb = 0f; lastFinalBalDb = 0f
        maxCorrLowDb = 0f; maxCorrHighDb = 0f
        finalQuietBlocks = 0L; finalActiveBlocks = 0L; finalBlocks = 0L; bandUpdatesLow = 0L; bandUpdatesHigh = 0L
    }

    fun correctionDb(): Float = wetCorrectionDb
    fun gainL(): Float = Math.pow(10.0, wetCorrectionDb / 40.0).toFloat()
    fun gainR(): Float = Math.pow(10.0, -wetCorrectionDb / 40.0).toFloat()
    fun finalLowGainL(): Float = Math.pow(10.0, corrLowDb / 40.0).toFloat()
    fun finalLowGainR(): Float = Math.pow(10.0, -corrLowDb / 40.0).toFloat()
    fun finalHighGainL(): Float = Math.pow(10.0, corrHighDb / 40.0).toFloat()
    fun finalHighGainR(): Float = Math.pow(10.0, -corrHighDb / 40.0).toFloat()

    /** Wet counter-weight update (same behaviour as V0.33). */
    fun update(n: Int, wetL2: Double, wetR2: Double, quiet: Boolean, wetPresent: Boolean) {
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
        val target = (-wetBalanceDb).coerceIn(-WET_MAX_DB, WET_MAX_DB)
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
    ) {
        finalBlocks++
        if (quiet) finalQuietBlocks++
        lastInLowBalDb = balDb(inLowL2, inLowR2)
        lastInHighBalDb = balDb(inHighL2, inHighR2)
        lastOutLowBalDb = balDb(outLowL2, outLowR2)
        lastOutHighBalDb = balDb(outHighL2, outHighR2)
        lastFinalBalDb = balDb(outL2, outR2)
        val eps = 1e-18
        if (!programme || outL2 + outR2 < eps) {
            // No audible programme: relax the correction slowly toward 0 (reversible).
            val k = (1f - exp(-n.toDouble() / (sampleRate * RELAX_TAU_S))).toFloat()
            corrLowDb += (0f - corrLowDb) * k
            corrHighDb += (0f - corrHighDb) * k
            return
        }
        val inLowTot = inLowL2 + inLowR2; val inHighTot = inHighL2 + inHighR2
        val outLowTot = outLowL2 + outLowR2; val outHighTot = outHighL2 + outHighR2
        val outTot = outL2 + outR2
        if (quiet) {
            val kb = (1f - exp(-n.toDouble() / (sampleRate * BIAS_TAU_S))).toFloat()
            if (inLowTot > BAND_MIN_SHARE * outTot && outLowTot > 1e-15) {
                val err = (lastOutLowBalDb - lastInLowBalDb).coerceIn(-12f, 12f)
                biasLowDb += (err - biasLowDb) * kb
                bandUpdatesLow++
            }
            if (inHighTot > BAND_MIN_SHARE * outTot && outHighTot > 1e-15) {
                val err = (lastOutHighBalDb - lastInHighBalDb).coerceIn(-12f, 12f)
                biasHighDb += (err - biasHighDb) * kb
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

    fun quietPct(): Float = if (totalBlocks == 0L) 0f else 100f * quietBlocks / totalBlocks
    fun activePct(): Float = if (totalBlocks == 0L) 0f else 100f * activeBlocks / totalBlocks
    fun finalQuietPct(): Float = if (finalBlocks == 0L) 0f else 100f * finalQuietBlocks / finalBlocks
    fun finalActivePct(): Float = if (finalBlocks == 0L) 0f else 100f * finalActiveBlocks / finalBlocks
}
