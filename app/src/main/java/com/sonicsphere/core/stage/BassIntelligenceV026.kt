package com.sonicsphere.core.stage

import com.sonicsphere.core.smart.AnalysisMetrics

/** v0.26 — bass assessment computed on the control thread from the existing analysis metrics. */
data class BassAssessmentV026(
    val valid: Boolean = false,
    val lowRatio: Float = 0f,
    val subRatio: Float = 0f,
    val energy: Float = 0f,
    val heavy: Boolean = false,
    val present: Boolean = false,
    val reason: String = "Analyse en cours",
)

/**
 * v0.26 Bass Intelligence — common to the three modes, CORRECTION ONLY (control thread only).
 *
 * Audit of v0.25: the v0.25 class added up to +1.0 dB (CINEMATIC) / +0.75 dB (DREAMSCAPE) of bass
 * gain when the low band was not flagged "heavy", and the shared reverb was fed by the FULL mid
 * (bass included), so the room added low-frequency energy. On « Hikaru Nara » (Your Lie in April OP1) this was heard as
 * "DREAMSCAPE adds bass" — a bass boost, not a spatial effect.
 *
 * v0.26 rules (identical for DIRECTOR, CINEMATIC and DREAMSCAPE — the modes never differ by a
 * bass level):
 *  - the target is ALWAYS 0 dB: no automatic boost, ever; the original bass signature, punch and
 *    dynamics are preserved;
 *  - the only intervention is a gentle cut (-1.2 dB max, below 180 Hz, mid only, smoothed over
 *    several seconds) when the analysis proves a heavy low band (latched with hysteresis:
 *    sub-bass >= 0.30 or low >= 0.42; released below 0.22 / 0.34) — a headroom / resonance
 *    protection, never a sound modification;
 *  - the stage never boosts, never widens, never pans, never reflects and never reverberates
 *    the bass band (see [MusicSpatialStageV026]).
 *
 * Honest limit: energy-based low-band rider on the existing metrics; it cannot detect a
 * resonance by frequency and makes no claim to "fix" the bass of a track.
 */
class BassIntelligenceV026 {
    companion object {
        const val EMA = 0.12f
        const val MAX_CUT_DB = -1.2f
        const val SUB_HEAVY_ON = 0.30f
        const val LOW_HEAVY_ON = 0.42f
        const val SUB_HEAVY_OFF = 0.22f
        const val LOW_HEAVY_OFF = 0.34f
        /** Per-tick (50 ms) smoothing of the correction: full cut reached in ~3.5 s. */
        const val CUT_SLEW_PER_TICK = 0.014f
    }

    private var low = 0f
    private var sub = 0f
    private var ticks = 0
    private var heavy = false
    private var cutMix = 0f

    var last: BassAssessmentV026 = BassAssessmentV026()
        private set

    fun reset() {
        low = 0f; sub = 0f; ticks = 0; heavy = false; cutMix = 0f
        last = BassAssessmentV026()
    }

    fun update(m: AnalysisMetrics, ctx: MusicalContextV024, nowMs: Long): BassAssessmentV026 {
        @Suppress("UNUSED_VARIABLE") val t = nowMs
        if (!m.valid || m.silenceMs > 1_200L) {
            cutMix += (0f - cutMix) * 0.05f
            last = last.copy(valid = false, reason = "Silence ou pause : basses laissées telles quelles")
            return last
        }
        ticks++
        if (ticks == 1) {
            low = m.lowRatio.coerceIn(0f, 1f); sub = m.subBassRatio.coerceIn(0f, 1f)
        } else {
            low += (m.lowRatio.coerceIn(0f, 1f) - low) * EMA
            sub += (m.subBassRatio.coerceIn(0f, 1f) - sub) * EMA
        }
        if (!heavy && (sub >= SUB_HEAVY_ON || low >= LOW_HEAVY_ON || ctx.bassHeavy)) heavy = true
        else if (heavy && sub < SUB_HEAVY_OFF && low < LOW_HEAVY_OFF && !ctx.bassHeavy) heavy = false
        cutMix += ((if (heavy) 1f else 0f) - cutMix) * CUT_SLEW_PER_TICK
        val energy = ((m.rmsDb + 50f) / 34f).coerceIn(0f, 1f)
        val present = low >= 0.08f && energy >= 0.15f
        val fresh = BassAssessmentV026(
            valid = true, lowRatio = low, subRatio = sub, energy = energy, heavy = heavy, present = present,
            reason = "graves < 250 Hz %.2f · sub < 120 Hz %.2f · énergie %.2f → %s".format(
                low, sub, energy,
                if (heavy) "passage chargé en basses : correction prudente (max %.1f dB, jamais de boost)".format(MAX_CUT_DB)
                else "basses laissées telles quelles (0 dB, aucun boost automatique)",
            ),
        )
        last = fresh
        return last
    }

    /** Requested bass trim in dB: 0 dB or a gentle negative correction when heavy. */
    fun targetGainDb(a: BassAssessmentV026): Float {
        if (!a.valid) return 0f
        return (MAX_CUT_DB * cutMix).coerceIn(MAX_CUT_DB, 0f)
    }

    /** Bass correction in dB for this tick; [a] is the assessment just returned by [update]. Identical for all modes. */
    fun gainDb(a: BassAssessmentV026): Float = targetGainDb(a)

    fun reason(a: BassAssessmentV026, gainDb: Float): String =
        "Bass Intelligence commune (identique dans les 3 modes) · %+.1f dB · %s".format(gainDb, a.reason)

    /** True when a boost would be allowed at all: never in v0.26. */
    fun boostAllowed(a: BassAssessmentV026): Boolean = false

    fun maxAbsGain(): Float = -MAX_CUT_DB
}
