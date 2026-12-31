package com.sonicsphere.core.stage

import kotlin.math.abs

/**
 * v0.33 — Voice-First Protection report (control thread; explicit hierarchy and coordination).
 *
 * Hierarchy enforced by [MusicSpatialStageV033] and supervised here:
 *  1. voice (dry core + 180–1400 Hz carrier + 300–3400 Hz band);
 *  2. bass (transient-only protection, never a static cut);
 *  3. rest of the mix (slow trim, bounded makeup/rider);
 *  4. spatial wet effects (orbit, wide, air, reverb) — first variable reduced for headroom.
 *
 * v0.33 changes vs v0.31: the stage protects the voice carrier inside the spatial unit (gentle
 * shadow, no distance/air loss, power matching, shortened ITD) and reports its confidence and
 * applied mid wet scale. The control-thread monitor verifies the 300–3400 Hz band and the body
 * band, flags any overshoot, and names the single action. It never claims source separation: the
 * "voice" indicators are band measurements and the director's conservative voice anchor only.
 */
data class VoiceReportV033(
    val evaluated: Boolean = false,
    /** True when the conservative voice indicator is active (anchor or significant band energy). */
    val voiceDetected: Boolean = false,
    /** Confidence 0..1 of the band-based indicator (not a source-separation confidence). */
    val voiceConfidence: Float = 0f,
    /** Whole-render voice-band change (180–1400 Hz) reported by the stage (dB). */
    val voiceBandDeltaDb: Float = 0f,
    /** Whole-render 300–3400 Hz voice band gain reported by the stage (dB). */
    val voiceRawDeltaDb: Float = 0f,
    /** Minimum wet spatial gain applied by the stage guard (dB). */
    val wetGuardDb: Float = 0f,
    /** Transient bass tamer gain applied to the bass band (dB). */
    val bassGuardDb: Float = 0f,
    /** Mid-layer wet scale applied by the stage voice protection (1 = full, 0.70 = reduced). */
    val midWetScale: Float = 1f,
    val voiceSafe: Boolean = true,
    val bassSafe: Boolean = true,
    /** True when the stage voice-first protection had to adapt the carrier (mid scale or guard). */
    val protectionActive: Boolean = false,
    val action: String = "aucune",
    val reason: String = "",
)

class VoiceFirstProtectionV033 {
    companion object {
        const val VOICE_BAND_MIN_RATIO = 0.16f
        /** Safe floor for the 300–3400 Hz and 180–1400 Hz band changes (dB). */
        const val VOICE_SAFE_FLOOR_DB = -1.2f
        const val VOICE_SAFE_STEP_DB = 4.0f
        const val VOICE_RAW_ABS_LIMIT_DB = 2.5f
        const val BASS_SAFE_FLOOR_DB = -2.0f
        const val WET_DUCK_ALERT_DB = -1.5f
        const val MID_SCALE_ALERT = 0.90f
    }

    var lastReport: VoiceReportV033 = VoiceReportV033()
        private set
    private var detectedTicks = 0L
    private var totalTicks = 0L
    private var protectedTicks = 0L

    fun reset() {
        lastReport = VoiceReportV033(); detectedTicks = 0L; totalTicks = 0L; protectedTicks = 0L
    }

    /**
     * @param voiceRequested the director's voice protection flag (voice anchor or voice presence)
     * @param voiceBandRatio share of input energy in the body band 180–1400 Hz (0..1)
     */
    fun evaluate(
        t: StageTelemetryV033?,
        voiceRequested: Boolean,
        voiceBandRatio: Float,
        voiceStepMaxDb: Float = 0f,
    ): VoiceReportV033 {
        if (t == null || !t.active) {
            val r = VoiceReportV033(evaluated = false, reason = "étage inactif")
            lastReport = r
            return r
        }
        totalTicks++
        val ratio = voiceBandRatio.coerceIn(0f, 1f)
        val stageConf = t.voiceConfidence.coerceIn(0f, 1f)
        val detected = voiceRequested || ratio >= VOICE_BAND_MIN_RATIO || stageConf >= 0.35f
        if (detected) detectedTicks++
        val conf = maxOf(
            if (voiceRequested) 0.60f else 0f,
            (ratio / 0.45f).coerceIn(0f, 1f),
            stageConf,
        )
        val wetDb = t.wetGuardGainDb
        val bassDb = t.bassGuardGainDb.let { if (it > 1e-6f) 20f * kotlin.math.log10(it) else -120f }
        val voiceDelta = t.bodyDeltaDb
        val voiceRaw = t.voiceBandRawDeltaDb
        val midScale = t.midWetScale
        val voiceSafe = voiceDelta >= VOICE_SAFE_FLOOR_DB && abs(voiceRaw) <= VOICE_RAW_ABS_LIMIT_DB &&
            (voiceRequested.not() || voiceDelta >= VOICE_SAFE_FLOOR_DB) && voiceStepMaxDb <= VOICE_SAFE_STEP_DB
        val bassSafe = bassDb >= BASS_SAFE_FLOOR_DB
        val protectionActive = midScale < 0.995f || wetDb < -0.05f || stageConf >= 0.35f
        if (protectionActive) protectedTicks++
        val action = when {
            midScale < MID_SCALE_ALERT ->
                "protection du porteur voix : wet médian ×%.2f, ITD et distance du corps réduits ; wet spatial ${"%+.2f".format(java.util.Locale.ROOT, wetDb)} dB".format(java.util.Locale.ROOT, midScale)
            wetDb <= WET_DUCK_ALERT_DB -> "réduction ciblée du wet spatial (%.2f dB), couches texture d'abord, porteur voix protégé".format(java.util.Locale.ROOT, wetDb)
            bassDb <= -0.3f -> "tassement local des transitoires de basses (%.2f dB)".format(java.util.Locale.ROOT, bassDb)
            else -> "aucune"
        }
        val reason = when {
            !voiceSafe -> "bande voix en dehors de la zone cible (corps %.2f dB, voix 300–3400 %.2f dB, pas %.2f dB)".format(java.util.Locale.ROOT, voiceDelta, voiceRaw, voiceStepMaxDb)
            action != "aucune" -> "protection active : $action"
            else -> "voix et basses dans la zone cible"
        }
        val r = VoiceReportV033(
            evaluated = true, voiceDetected = detected, voiceConfidence = conf,
            voiceBandDeltaDb = voiceDelta, voiceRawDeltaDb = voiceRaw, wetGuardDb = wetDb, bassGuardDb = bassDb,
            midWetScale = midScale, voiceSafe = voiceSafe, bassSafe = bassSafe,
            protectionActive = protectionActive, action = action, reason = reason,
        )
        lastReport = r
        return r
    }

    fun detectedPct(): Float = if (totalTicks == 0L) 0f else 100f * detectedTicks / totalTicks
    fun protectedPct(): Float = if (totalTicks == 0L) 0f else 100f * protectedTicks / totalTicks
}
