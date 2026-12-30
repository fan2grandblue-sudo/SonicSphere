package com.sonicsphere.core.stage

import kotlin.math.abs
import kotlin.math.max

/**
 * v0.31 — Saturation & distortion guard report (control thread). Evaluated from the V031 stage
 * telemetry and the engine limiter gain reduction reported by the bench/host.
 */
data class SaturationReportV031(
    val evaluated: Boolean = false,
    val ok: Boolean = true,
    /** Pre-limiter sample peak and conservative inter-sample estimate (linear midpoint). */
    val preLimiterPeak: Float = 0f,
    val estimatedPeak: Float = 0f,
    /** Blocks where the stage headroom guard had to duck the spatial wet layer. */
    val wetDuckActivePct: Float = 0f,
    val wetDuckMaxDb: Float = 0f,
    /** Blocks where the bass transient tamer acted. */
    val bassTamerActivePct: Float = 0f,
    val bassTamerMaxDb: Float = 0f,
    val limiterGrDb: Float = 0f,
    val voiceBandDeltaDb: Float = 0f,
    val bassBandDeltaDb: Float = 0f,
    val responsible: String = "aucun",
    val status: String = "OK",
)

/**
 * v0.31 — Saturation and distortion monitor.
 *
 * Design thresholds (justified in docs/SATURATION_GUARD_V031.md):
 *  - stage headroom target 0.94 FS (~-0.54 dBFS) gives 0.03 FS of margin below the engine safety
 *    limiter ceiling (0.97) for inter-sample overshoot and limiter attack transients;
 *  - inter-sample estimate warn > 0.99 FS, hard > 1.02 FS;
 *  - engine limiter GR: warn > 3.0 dB, hard > 5.0 dB (normal music peaks need < 1–2 dB; a hotter
 *    GR means the source is already saturated or the staging is over-calibrated);
 *  - voice band delta warn < -1.5 dB, hard < -3.0 dB;
 *  - bass band delta warn < -1.5 dB, hard < -3.0 dB.
 * These thresholds are diagnostic: the audio-thread stage already applies the corrective action
 * (wet spatial duck first, bass transient tamer second, slow rest trim, engine limiter last).
 */
class SaturationGuardV031 {
    companion object {
        const val HEADROOM_TARGET = 0.94f
        const val INTERSAMPLE_WARN = 0.99f
        const val INTERSAMPLE_HARD = 1.02f
        const val LIMITER_GR_WARN_DB = 3.0f
        const val LIMITER_GR_HARD_DB = 5.0f
        const val VOICE_WARN_DB = -1.5f
        const val VOICE_HARD_DB = -3.0f
        const val BASS_WARN_DB = -1.5f
        const val BASS_HARD_DB = -3.0f
    }

    var lastReport: SaturationReportV031 = SaturationReportV031()
        private set
    var warnTicks: Long = 0L
        private set
    var alertTicks: Long = 0L
        private set
    var totalTicks: Long = 0L
        private set

    fun reset() {
        lastReport = SaturationReportV031(); warnTicks = 0L; alertTicks = 0L; totalTicks = 0L
    }

    fun evaluate(t: StageTelemetryV031?, limiterGrDb: Float = 0f): SaturationReportV031 {
        if (t == null || !t.active || t.blocks <= 0L) {
            val r = SaturationReportV031(evaluated = false, status = "étage inactif")
            lastReport = r
            return r
        }
        totalTicks++
        val blocks = t.blocks.coerceAtLeast(1L).toFloat()
        val wetPct = 100f * t.wetGuardActiveBlocks / blocks
        val bassPct = 100f * t.bassGuardActiveBlocks / blocks
        val est = max(t.estimatedPeak, t.preLimiterPeak)
        val gr = limiterGrDb
        val hard = est > INTERSAMPLE_HARD || gr > LIMITER_GR_HARD_DB ||
            t.bodyDeltaDb < VOICE_HARD_DB || t.bassBandDeltaDb < BASS_HARD_DB
        val warn = !hard && (est > INTERSAMPLE_WARN || gr > LIMITER_GR_WARN_DB ||
            t.wetGuardMaxReductionDb < -1.5f || t.bodyDeltaDb < VOICE_WARN_DB || t.bassBandDeltaDb < BASS_WARN_DB)
        if (hard) alertTicks++ else if (warn) warnTicks++
        val responsible = when {
            est > INTERSAMPLE_WARN || t.wetGuardMaxReductionDb < -0.1f -> "wet spatial (orbite/largeur/air/reverb) + crêtes du mix"
            t.bassGuardMaxReductionDb < -0.1f -> "transitoires de basses"
            gr > LIMITER_GR_WARN_DB -> "limiteur moteur (source déjà chaude)"
            else -> "aucun"
        }
        val status = when {
            hard -> "ALERTE"
            warn -> "VIGILANCE"
            else -> "OK"
        }
        val r = SaturationReportV031(
            evaluated = true, ok = !hard, preLimiterPeak = t.preLimiterPeak, estimatedPeak = est,
            wetDuckActivePct = wetPct, wetDuckMaxDb = t.wetGuardMaxReductionDb,
            bassTamerActivePct = bassPct, bassTamerMaxDb = t.bassGuardMaxReductionDb,
            limiterGrDb = gr, voiceBandDeltaDb = t.bodyDeltaDb, bassBandDeltaDb = t.bassBandDeltaDb,
            responsible = responsible, status = status,
        )
        lastReport = r
        return r
    }

    fun warnPct(): Float = if (totalTicks == 0L) 0f else 100f * warnTicks / totalTicks
    fun alertPct(): Float = if (totalTicks == 0L) 0f else 100f * alertTicks / totalTicks
}
