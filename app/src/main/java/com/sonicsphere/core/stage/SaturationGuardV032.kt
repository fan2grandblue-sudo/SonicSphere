package com.sonicsphere.core.stage

import kotlin.math.max

/**
 * v0.32 — Saturation & distortion guard report (control thread). Evaluated from the V032 stage
 * telemetry and the engine limiter gain reduction reported by the host.
 */
data class SaturationReportV032(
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
    val voiceRawDeltaDb: Float = 0f,
    val bassBandDeltaDb: Float = 0f,
    val lowPeak: Float = 0f,
    val restPeak: Float = 0f,
    val responsible: String = "aucun",
    val status: String = "OK",
)

/**
 * v0.32 — Saturation and distortion monitor (control thread). The corrective actions live in
 * the audio thread of [MusicSpatialStageV032] and are hierarchical:
 *
 *  1. targeted spatial wet duck (texture wide + air + reverb first to 0.55, high orbit to 0.90,
 *     voice-carrier mid orbit to 0.88 only; trigger 1.06 FS, 10 ms attack, 180 ms release); the
 *     dry voice core is never trimmed by the guard and never raised to compensate;
 *  2. rest-bus look-ahead peak protector (0.84 FS ceiling, 32 samples look-ahead, 30 ms release,
 *     bass bus untouched, shared stereo gain);
 *  3. bass transient tamer, transient-selective (only peaks above the recent sustained bass
 *     envelope), bounded to −1.72 dB (floor 0.82), release 20 ms, never a static cut;
 *  4. slow rest trim (ceiling 0.86 FS, floor 0.55), makeup ≤ 1.05, rider ≤ 1.03;
 *  5. engine look-ahead limiter (0.97) — last resort.
 *
 * Design thresholds: wet guard trigger 1.06 FS, rest protector ceiling 0.84 FS, inter-sample
 * estimate warn > 0.99 FS / hard > 1.03 FS, engine limiter GR warn > 2.5 dB / hard > 4.5 dB,
 * voice band warn < −1.2 dB / hard < −2.5 dB, bass band warn < −1.5 dB / hard < −3.0 dB.
 */
class SaturationGuardV032 {
    companion object {
        const val HEADROOM_TARGET = 0.98f
        const val INTERSAMPLE_WARN = 0.99f
        const val INTERSAMPLE_HARD = 1.03f
        const val LIMITER_GR_WARN_DB = 2.5f
        const val LIMITER_GR_HARD_DB = 4.5f
        const val VOICE_WARN_DB = -1.2f
        const val VOICE_HARD_DB = -2.5f
        const val BASS_WARN_DB = -1.5f
        const val BASS_HARD_DB = -3.0f
        const val WET_DUCK_ALERT_DB = -1.5f
        const val BASS_TAMER_ALERT_DB = -0.5f
    }

    var lastReport: SaturationReportV032 = SaturationReportV032()
        private set
    var warnTicks: Long = 0L
        private set
    var alertTicks: Long = 0L
        private set
    var totalTicks: Long = 0L
        private set

    fun reset() {
        lastReport = SaturationReportV032(); warnTicks = 0L; alertTicks = 0L; totalTicks = 0L
    }

    fun evaluate(t: StageTelemetryV032?, limiterGrDb: Float = 0f): SaturationReportV032 {
        if (t == null || !t.active || t.blocks <= 0L) {
            val r = SaturationReportV032(evaluated = false, status = "étage inactif")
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
            t.bodyDeltaDb < VOICE_HARD_DB || t.voiceBandRawDeltaDb < VOICE_HARD_DB || t.bassBandDeltaDb < BASS_HARD_DB
        val warn = !hard && (est > INTERSAMPLE_WARN || gr > LIMITER_GR_WARN_DB ||
            t.wetGuardMaxReductionDb < WET_DUCK_ALERT_DB || t.bassGuardMaxReductionDb < BASS_TAMER_ALERT_DB ||
            t.bodyDeltaDb < VOICE_WARN_DB || t.voiceBandRawDeltaDb < VOICE_WARN_DB || t.bassBandDeltaDb < BASS_WARN_DB)
        if (hard) alertTicks++ else if (warn) warnTicks++
        val responsible = when {
            t.wetGuardMaxReductionDb < -0.1f -> "wet spatial (orbite/largeur/air/reverb) — réduction bornée ${"%.2f".format(java.util.Locale.ROOT, t.wetGuardMaxReductionDb)} dB"
            t.bassGuardMaxReductionDb < -0.1f -> "transitoires de basses — tassement local ${"%.2f".format(java.util.Locale.ROOT, t.bassGuardMaxReductionDb)} dB"
            est > INTERSAMPLE_WARN -> "crêtes du mix (basses + reste) avant limiteur"
            gr > LIMITER_GR_WARN_DB -> "limiteur moteur (source déjà chaude)"
            else -> "aucun"
        }
        val status = when {
            hard -> "ALERTE"
            warn -> "VIGILANCE"
            else -> "OK"
        }
        val r = SaturationReportV032(
            evaluated = true, ok = !hard, preLimiterPeak = t.preLimiterPeak, estimatedPeak = est,
            wetDuckActivePct = wetPct, wetDuckMaxDb = t.wetGuardMaxReductionDb,
            bassTamerActivePct = bassPct, bassTamerMaxDb = t.bassGuardMaxReductionDb,
            limiterGrDb = gr, voiceBandDeltaDb = t.bodyDeltaDb, voiceRawDeltaDb = t.voiceBandRawDeltaDb,
            bassBandDeltaDb = t.bassBandDeltaDb, lowPeak = t.preLimiterLowPeak, restPeak = t.preLimiterRestPeak,
            responsible = responsible, status = status,
        )
        lastReport = r
        return r
    }

    fun warnPct(): Float = if (totalTicks == 0L) 0f else 100f * warnTicks / totalTicks
    fun alertPct(): Float = if (totalTicks == 0L) 0f else 100f * alertTicks / totalTicks
}
