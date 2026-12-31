package com.sonicsphere.core.stage

/**
 * v0.33 — explicit coordination of the three protection components (control thread).
 *
 * Responsibilities are disjoint and one single owner is selected per tick:
 *  - [AudioQualityGuardianV033] — technical safety only (non-finite/out-of-range output,
 *    output discontinuity, persistent L/R drift, programme RMS drift). It alone can trim or
 *    neutralise the scene.
 *  - [SaturationGuardV033] — monitors the pre-limiter headroom and the wet/bass stage guards.
 *    The correction itself is performed in the audio thread (wet duck first, bass transient
 *    tamer second); the control thread does NOT add a second trim for the same problem.
 *  - [VoiceFirstProtectionV033] — monitors the voice band and carrier protection. Its advice is
 *    carried to the stage through `protectVoice` (the stage adapts the voice carrier: mid wet
 *    scale, ITD, distance, power matching) and to the diagnostics through `voiceAction`.
 *
 * Priority of ownership: technical emergency > technical trim > saturation alert >
 * voice risk > saturation vigilance > none. Guards that would have acted on an already-owned
 * problem are recorded in `deferred` and apply no correction, so two guards can never correct
 * the same problem at once (no parameter oscillation, no contradictory decisions).
 */
data class CoordinationDecisionV033(
    val evaluated: Boolean = false,
    val emergency: Boolean = false,
    /** Scene trim applied by the director (technical guardian only; 1 = none). */
    val trimTarget: Float = 1f,
    /** Conservative voice protection request forwarded to the stage. */
    val protectVoice: Boolean = false,
    /** Owner of the current protection decision. */
    val owner: String = "aucun",
    /** Actions deferred to the owner (recorded, never applied twice). */
    val deferred: List<String> = emptyList(),
    val status: String = "OK",
    val action: String = "aucune",
    val reason: String = "",
    val guardianReport: GuardianReportV033 = GuardianReportV033(),
    val voiceReport: VoiceReportV033 = VoiceReportV033(),
    val saturationReport: SaturationReportV033 = SaturationReportV033(),
)

class ProtectionCoordinatorV033(
    val guardian: AudioQualityGuardianV033 = AudioQualityGuardianV033(),
    val voice: VoiceFirstProtectionV033 = VoiceFirstProtectionV033(),
    val saturation: SaturationGuardV033 = SaturationGuardV033(),
) {
    var lastDecision: CoordinationDecisionV033 = CoordinationDecisionV033()
        private set
    private var ownerSwitches = 0L
    private var lastOwner = "aucun"

    fun reset() {
        guardian.reset(); voice.reset(); saturation.reset()
        lastDecision = CoordinationDecisionV033(); ownerSwitches = 0L; lastOwner = "aucun"
    }

    fun ownerSwitchCount(): Long = ownerSwitches

    fun evaluate(
        t: StageTelemetryV033?,
        voiceRequested: Boolean,
        voiceBandRatio: Float,
        nowMs: Long,
        limiterGrDb: Float = 0f,
        voiceStepMaxDb: Float = 0f,
    ): CoordinationDecisionV033 {
        val gr = guardian.evaluate(t, nowMs)
        val vr = voice.evaluate(t, voiceRequested, voiceBandRatio, voiceStepMaxDb)
        val sr = saturation.evaluate(t, limiterGrDb)
        val active = t != null && t.active
        if (!active) {
            val d = CoordinationDecisionV033(
                evaluated = false, owner = "aucun", status = "OK", action = "étage inactif",
                reason = "étage inactif", guardianReport = gr, voiceReport = vr, saturationReport = sr,
            )
            lastDecision = d
            return d
        }
        val emergency = gr.emergency || guardian.emergencyActive(nowMs)
        val techTrim = gr.trimTarget.coerceIn(AudioQualityGuardianV033.TRIM_FLOOR, 1f)
        val techActive = gr.flags and (AudioQualityGuardianV033.FLAG_DRIFT or AudioQualityGuardianV033.FLAG_DYNAMICS or AudioQualityGuardianV033.FLAG_CUT) != 0
        val satAlert = sr.status == "ALERTE"
        val satWarn = sr.status == "VIGILANCE"
        val voiceRisk = vr.evaluated && (!vr.voiceSafe || vr.protectionActive && vr.wetGuardDb < -2.0f)
        val protectVoice = voiceRequested || (vr.evaluated && vr.voiceDetected && vr.voiceConfidence >= 0.45f)

        val deferred = ArrayList<String>(2)
        val owner: String
        val trim: Float
        val status: String
        val action: String
        val reason: String
        when {
            emergency -> {
                owner = "sécurité technique (gardien)"
                trim = 0f
                status = "ALERTE"
                action = "neutralité d'urgence de la scène (sortie hors plage avant limiteur)"
                reason = gr.reason
                if (sr.wetDuckMaxDb < -0.1f) deferred.add("garde-fou saturation (wet) : ignoré pendant l'urgence")
                if (voiceRisk) deferred.add("protection voix : ignorée pendant l'urgence")
            }
            techTrim < 0.999f || techActive -> {
                owner = "gardien technique"
                trim = techTrim
                status = if (satAlert) "ALERTE" else "VIGILANCE"
                action = "réduction de scène ×%.2f (faille technique : %s)".format(java.util.Locale.ROOT, trim, gr.reason)
                reason = gr.reason
                if (sr.wetDuckActivePct > 0f || sr.bassTamerActivePct > 0f) deferred.add("garde-fou saturation : corrige l'étage, pas de trim contrôle supplémentaire")
                if (voiceRisk) deferred.add("protection voix : portée par l'étage (wet médian/ITD), pas de trim contrôle")
            }
            satAlert -> {
                owner = "garde-fou saturation (étage)"
                trim = 1f
                status = "ALERTE"
                action = "correction locale déjà appliquée par l'étage (wet borné %.2f dB, tasseur basses %.2f dB) ; aucun trim contrôle ajouté".format(
                    java.util.Locale.ROOT, sr.wetDuckMaxDb, sr.bassTamerMaxDb,
                )
                reason = sr.responsible
                if (voiceRisk) deferred.add("protection voix : portée par l'étage (wet médian/ITD), pas de trim contrôle")
            }
            voiceRisk -> {
                owner = "protection voix"
                trim = 1f
                status = if (satWarn) "VIGILANCE" else "OK"
                action = if (vr.action != "aucune") vr.action else "porteur voix stabilisé (wet médian/ITD/distance adaptés par l'étage)"
                reason = vr.reason
            }
            satWarn -> {
                owner = "garde-fou saturation (surveillance)"
                trim = 1f
                status = "VIGILANCE"
                action = "surveillance : ${sr.responsible}"
                reason = sr.responsible
                if (vr.protectionActive) deferred.add("protection voix : active dans l'étage sans trim contrôle")
            }
            else -> {
                owner = "aucun"
                trim = 1f
                status = "OK"
                action = "aucune"
                reason = vr.reason
            }
        }
        if (owner != lastOwner) { ownerSwitches++; lastOwner = owner }
        val d = CoordinationDecisionV033(
            evaluated = true, emergency = emergency, trimTarget = trim, protectVoice = protectVoice,
            owner = owner, deferred = deferred, status = status, action = action, reason = reason,
            guardianReport = gr, voiceReport = vr, saturationReport = sr,
        )
        lastDecision = d
        return d
    }
}
