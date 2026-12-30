package com.sonicsphere.core.stage

import kotlin.math.abs

/**
 * v0.31 — Voice-First Protection report (control thread, diagnostic + direction only).
 *
 * Hierarchy enforced by [MusicSpatialStageV031]: voice (dry core + band 180–1400 Hz) > bass
 * (low band, transient tamer only) > rest of mix > spatial wet effects (orbit, wide, air, reverb),
 * which are the first variable reduced when the pre-limiter headroom shrinks.
 *
 * This class does NOT separate sources. It reads conservative band energies and the stage's own
 * wet/bass guard telemetry. No claim of real source separation is made.
 */
data class VoiceReportV031(
    val evaluated: Boolean = false,
    /** True when the conservative voice-band indicator is active (band 180–1400 Hz significant). */
    val voiceDetected: Boolean = false,
    /** Confidence 0..1 of the band-based indicator (not a source-separation confidence). */
    val voiceConfidence: Float = 0f,
    /** Whole-render voice-band change (dB) reported by the stage. */
    val voiceBandDeltaDb: Float = 0f,
    /** Minimum wet spatial gain applied by the stage guard while voice protection was requested (dB). */
    val wetGuardDb: Float = 0f,
    /** Transient tamer gain applied to the bass band (dB). */
    val bassGuardDb: Float = 0f,
    val voiceSafe: Boolean = true,
    val bassSafe: Boolean = true,
    val action: String = "aucune",
    val reason: String = "",
)

class VoiceFirstProtectionV031 {
    companion object {
        const val VOICE_BAND_MIN_RATIO = 0.16f
        const val VOICE_SAFE_FLOOR_DB = -1.5f
        const val VOICE_SAFE_STEP_DB = 4.5f
        const val BASS_SAFE_FLOOR_DB = -2.0f
        const val WET_DUCK_ALERT_DB = -1.5f
    }

    var lastReport: VoiceReportV031 = VoiceReportV031()
        private set
    private var detectedTicks = 0L
    private var totalTicks = 0L

    fun reset() {
        lastReport = VoiceReportV031(); detectedTicks = 0L; totalTicks = 0L
    }

    /**
     * @param voiceRequested the director's voice protection flag (voice anchor or voice presence)
     * @param voiceBandRatio share of input energy in the body band 180–1400 Hz (0..1)
     */
    fun evaluate(t: StageTelemetryV031?, voiceRequested: Boolean, voiceBandRatio: Float, voiceStepMaxDb: Float = 0f): VoiceReportV031 {
        if (t == null || !t.active) {
            val r = VoiceReportV031(evaluated = false, reason = "étage inactif")
            lastReport = r
            return r
        }
        totalTicks++
        val ratio = voiceBandRatio.coerceIn(0f, 1f)
        val detected = voiceRequested || ratio >= VOICE_BAND_MIN_RATIO
        if (detected) detectedTicks++
        val conf = (ratio / 0.45f).coerceIn(0f, 1f).let { if (voiceRequested) maxOf(it, 0.60f) else it }
        val wetDb = t.wetGuardGainDb
        val bassDb = t.bassGuardGainDb.let { if (it > 1e-6f) 20f * kotlin.math.log10(it) else -120f }
        val voiceDelta = t.bodyDeltaDb
        val voiceSafe = voiceDelta >= VOICE_SAFE_FLOOR_DB && abs(voiceDelta) <= 2.5f && voiceStepMaxDb <= VOICE_SAFE_STEP_DB
        val bassSafe = bassDb >= BASS_SAFE_FLOOR_DB
        val action = when {
            wetDb <= WET_DUCK_ALERT_DB -> "réduction prioritaire du wet spatial (%.2f dB)".format(java.util.Locale.ROOT, wetDb)
            bassDb <= -0.3f -> "tassement local des transitoires de basses (%.2f dB)".format(java.util.Locale.ROOT, bassDb)
            else -> "aucune"
        }
        val reason = when {
            !voiceSafe -> "bande voix en dehors de la zone cible (Δ %.2f dB, pas %.2f dB)".format(java.util.Locale.ROOT, voiceDelta, voiceStepMaxDb)
            action != "aucune" -> "protection active : $action"
            else -> "voix et basses dans la zone cible"
        }
        val r = VoiceReportV031(
            evaluated = true, voiceDetected = detected, voiceConfidence = conf,
            voiceBandDeltaDb = voiceDelta, wetGuardDb = wetDb, bassGuardDb = bassDb,
            voiceSafe = voiceSafe, bassSafe = bassSafe, action = action, reason = reason,
        )
        lastReport = r
        return r
    }

    fun detectedPct(): Float = if (totalTicks == 0L) 0f else 100f * detectedTicks / totalTicks
}
