package com.sonicsphere.core.stage

/**
 * v0.34 — telemetry of [MusicSpatialStageV034] (control-thread copy once per tick).
 *
 * [base] carries every v0.33 measure unchanged (guards, voice bands, limiter, layers) so the
 * v0.33 guardians can be reused as-is. The additional fields expose the four-point balance
 * measurement: input balance, final output balance, per-band input/output balances (low-mid
 * < 1.4 kHz, high > 1.4 kHz), the slow engine-induced bias estimates, the applied per-band
 * corrections and the slow voice-motion guard factor.
 */
data class StageTelemetryV034(
    val base: StageTelemetryV033 = StageTelemetryV033(),
    /** Final output balance (10 log10(L²/R²), positive = left louder), after limiter. */
    val finalBalanceDb: Float = 0f,
    /** Original input balance (10 log10(L²/R²)). */
    val inputBalanceDb: Float = 0f,
    val inLowBalDb: Float = 0f,
    val inHighBalDb: Float = 0f,
    val outLowBalDb: Float = 0f,
    val outHighBalDb: Float = 0f,
    /** Slow engine-induced (out − in) bias per band (dB). */
    val biasLowDb: Float = 0f,
    val biasHighDb: Float = 0f,
    /** Applied final-bus corrections per band (dB, positive = raise L / lower R). */
    val corrLowDb: Float = 0f,
    val corrHighDb: Float = 0f,
    val finalCorrectionActivePct: Float = 0f,
    val finalQuietPct: Float = 0f,
    /** Slow mid-layer azimuth scale from the voice-motion guard (1 = full movement). */
    val voiceMotionScale: Float = 1f,
)

/**
 * v0.34 — protection coordination (control thread).
 *
 * Reuses the v0.33 guardians and their disjoint-owner logic (technical guardian, saturation
 * guard, voice-first guard) through the `base` view of [StageTelemetryV034], and adds:
 *  - the slow voice-motion guard trace (mid azimuth scale) to the voice decision;
 *  - lookahead-aware saturation anticipation: when the future analyzer predicts a DROP / BUILD
 *    with confidence ≥ 0.5, the wet guard headroom target is reported so the director can keep
 *    the scene a little calmer BEFORE the peak (preventive, bounded to the director trim only
 *    when a real technical flag exists — no speculative gain reduction is applied to the audio).
 */
data class CoordinationDecisionV034(
    val evaluated: Boolean = false,
    val emergency: Boolean = false,
    val trimTarget: Float = 1f,
    val protectVoice: Boolean = false,
    val owner: String = "aucun",
    val deferred: List<String> = emptyList(),
    val status: String = "OK",
    val action: String = "aucune",
    val reason: String = "",
    val voiceMotionScale: Float = 1f,
    val predictiveWatch: Boolean = false,
    val v33: CoordinationDecisionV033 = CoordinationDecisionV033(),
)

class ProtectionCoordinatorV034(
    val guardian: AudioQualityGuardianV033 = AudioQualityGuardianV033(),
    val voice: VoiceFirstProtectionV033 = VoiceFirstProtectionV033(),
    val saturation: SaturationGuardV033 = SaturationGuardV033(),
) {
    private val v33 = ProtectionCoordinatorV033(guardian, voice, saturation)
    var lastDecision: CoordinationDecisionV034 = CoordinationDecisionV034(); private set

    fun reset() { v33.reset(); lastDecision = CoordinationDecisionV034() }
    fun ownerSwitchCount(): Long = v33.ownerSwitchCount()

    fun evaluate(
        t: StageTelemetryV034?,
        voiceRequested: Boolean,
        voiceBandRatio: Float,
        nowMs: Long,
        limiterGrDb: Float = 0f,
        voiceStepMaxDb: Float = 0f,
        lookahead: LookaheadCueV034? = null,
    ): CoordinationDecisionV034 {
        val d33 = v33.evaluate(t?.base, voiceRequested, voiceBandRatio, nowMs, limiterGrDb, voiceStepMaxDb)
        val active = t != null && t.base.active
        val predictive = active && lookahead != null && lookahead.stable &&
            lookahead.event in setOf("DROP", "BUILD", "DENSE", "HIGH_ENERGY") && lookahead.confidence >= 0.5f
        val vms = if (t != null && active) t.voiceMotionScale.coerceIn(0.5f, 1f) else 1f
        val action = when {
            !active -> d33.action
            d33.owner != "aucun" -> d33.action
            d33.protectVoice && vms < 0.999f ->
                "porteur voix stabilisé + garde de mouvement voix (azimut médian ×%.2f) ; wet voix/aigu intacts".format(java.util.Locale.ROOT, vms)
            else -> d33.action
        }
        val d = CoordinationDecisionV034(
            evaluated = d33.evaluated, emergency = d33.emergency, trimTarget = d33.trimTarget,
            protectVoice = d33.protectVoice, owner = d33.owner, deferred = d33.deferred,
            status = d33.status, action = action, reason = d33.reason,
            voiceMotionScale = vms, predictiveWatch = predictive, v33 = d33,
        )
        lastDecision = d
        return d
    }
}
