package com.sonicsphere.core.stage

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10

/**
 * v0.33 — Adaptive stereo balance analyser + counter-weight (audio thread: no allocation).
 *
 * Why: the v0.32 A/B bench showed that the rendered image did not always keep the balance of the
 * original. On a perfectly centred voice (`voice_only`, input 0.00 dB) the engine produced a
 * slow right-leaning mean balance (−0.16 / −0.65 / −0.46 dB in DIRECTOR / CINEMATIC / DREAMSCAPE)
 * and the 1-s window balance drifted by up to +3.6 dB. The audit (docs/AUDIT_V033.md) traced it
 * to the spatial wet layers: v0.32 gesture shapes used phase-lagged sines on the high and air
 * azimuth channels, so a complete gesture had a non-zero mean pan, and partial gestures at the
 * start/end of a piece left a one-sided wet bias. The dry core itself keeps the input balance.
 *
 * What this class does:
 *  1. it measures the balance of the WET sum only (wet L power / wet R power). The dry core
 *     (which carries the original stereo image) is never touched, so intentional panning and
 *     mono compatibility of the original are preserved by construction;
 *  2. it integrates that wet balance error slowly (τ ≈ 1.2 s while the pan command is quiet,
 *     2 s while a gesture moves) and continuously while the wet plays: a moving gesture is not
 *     cancelled (the correction slews at ≤ 0.80 dB/s and is bounded to ±2 dB) but a systematic
 *     wet bias is removed;
 *  3. it returns a power-neutral pair of counter-gains (L × g, R ÷ g) bounded to ±[MAX_DB] dB,
 *     applied to the WET part AFTER the side boost (the wet balance is measured after the side
 *     boost too, so the estimate and the correction act on the same signal);
 *     smoothed and slew-limited (progressive, reversible, coherent in time): if the wet leans
 *     right the wet's right side is attenuated and its left side raised by the same dB, so the
 *     wet's total power is unchanged and no level/voice change is introduced;
 *  4. when the wet is silent or the estimate is no longer updated the correction relaxes back
 *     toward 0 dB.
 *
 * The class never recentres the original input: it only removes the slow bias of the wet layers
 * the engine adds. No source separation is claimed.
 */
class StereoBalanceV033(private val sampleRate: Int) {
    companion object {
        /** Only update the slow estimate while every pan command is inside this window. */
        const val QUIET_PAN = 0.30f
        /** Time constant of the slow wet-balance estimate while the pan is quiet. */
        const val EST_TAU_S = 1.20f
        /** Slower estimate while the pan is active (4 s): a moving gesture is not cancelled. */
        const val EST_TAU_PAN_S = 2.00f
        /** Time constant of the counter-gain smoothing. */
        const val CORR_TAU_S = 0.50f
        /** Maximum counter-weight (±dB, power-neutral split between L and R). */
        const val MAX_DB = 2.0f
        /** Maximum correction speed (dB/s). */
        const val MAX_SLEW_DB_S = 0.80f
        /** Relaxation time constant when the wet is silent. */
        const val RELAX_TAU_S = 2.0f
    }

    /** Slow wet balance estimate (dB, positive = wet is left-heavy). */
    var wetBalanceDb: Float = 0f
        private set
    /** Applied counter correction (dB applied to the wet: >0 = raise L / lower R). */
    var correctionDb: Float = 0f
        private set
    /** Last block wet L/R power (analysis only). */
    var lastWetBalDb: Float = 0f
        private set
    var quietBlocks: Long = 0L
        private set
    var totalBlocks: Long = 0L
        private set
    var activeBlocks: Long = 0L
        private set
    var maxCorrectionDb: Float = 0f
        private set

    fun reset() {
        wetBalanceDb = 0f; correctionDb = 0f; lastWetBalDb = 0f
        quietBlocks = 0L; totalBlocks = 0L; activeBlocks = 0L; maxCorrectionDb = 0f
    }

    /**
     * Linear gain to apply to the wet left channel of the NEXT block (power-neutral pair).
     * A total balance correction of [correctionDb] dB is split evenly: L × 10^(+c/2/20),
     * R × 10^(−c/2/20), so the L/R power ratio moves by exactly −correctionDb and the wet's
     * total power (gL × gR = 1) is unchanged.
     */
    fun gainL(): Float = Math.pow(10.0, correctionDb / 40.0).toFloat()
    fun gainR(): Float = Math.pow(10.0, -correctionDb / 40.0).toFloat()

    /**
     * Per-block update. [wetL2]/[wetR2] are the L/R powers of the rendered wet sum for this
     * block (already weighted by the applied layer trims). [quiet] is true when every azimuth
     * command (body, high, air) is inside [QUIET_PAN]. [wetPresent] is true when the wet has a
     * meaningful level relative to the input.
     */
    fun update(n: Int, wetL2: Double, wetR2: Double, quiet: Boolean, wetPresent: Boolean) {
        totalBlocks++
        val eps = 1e-18
        val bal = if (wetL2 > eps && wetR2 > eps) (10.0 * log10(wetL2 / wetR2)).toFloat().coerceIn(-30f, 30f) else 0f
        lastWetBalDb = bal
        if (!wetPresent) {
            // No wet energy: the bias is unobservable; relax the correction toward 0.
            val k = (1f - exp(-n.toDouble() / (sampleRate * RELAX_TAU_S))).toFloat()
            correctionDb += (0f - correctionDb) * k
            return
        }
        if (quiet) quietBlocks++
        val tau = if (quiet) EST_TAU_S else EST_TAU_PAN_S
        val k = (1f - exp(-n.toDouble() / (sampleRate * tau))).toFloat()
        wetBalanceDb += (bal - wetBalanceDb) * k
        val target = (-wetBalanceDb).coerceIn(-MAX_DB, MAX_DB)
        val kc = (1f - exp(-n.toDouble() / (sampleRate * CORR_TAU_S))).toFloat()
        var next = correctionDb + (target - correctionDb) * kc
        val maxStep = MAX_SLEW_DB_S * n / sampleRate
        val d = next - correctionDb
        if (d > maxStep) next = correctionDb + maxStep else if (d < -maxStep) next = correctionDb - maxStep
        correctionDb = next.coerceIn(-MAX_DB, MAX_DB)
        if (abs(correctionDb) > 0.02f) activeBlocks++
        if (abs(correctionDb) > maxCorrectionDb) maxCorrectionDb = abs(correctionDb)
    }

    fun quietPct(): Float = if (totalBlocks == 0L) 0f else 100f * quietBlocks / totalBlocks
    fun activePct(): Float = if (totalBlocks == 0L) 0f else 100f * activeBlocks / totalBlocks
}

