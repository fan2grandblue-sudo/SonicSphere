package com.sonicsphere.core.atmosphere

import kotlin.math.exp
import kotlin.math.max

/** One texture target of an atmosphere plan (level is a linear mix target, 0..maxBedLevel). */
data class TextureTarget(val id: String, val name: String, val level: Float)

/** Full representation of one sound-direction decision (v0.19, control thread / UI). */
data class TextureDecision(
    val id: String,
    val name: String,
    val category: TextureCategory,
    /** Wall-clock timestamp of the decision that introduced this texture. */
    val entryAtMs: Long,
    /** 0 = sustained until the director changes the set; events use their real duration. */
    val durationMs: Long,
    /** Requested intensity 0..1 relative to the style ceiling. */
    val intensity: Float,
    /** Linear FS target (before the mixer crossfade). */
    val targetLevel: Float,
    /** -1 = left, 0 = centre, +1 = right (slow motion is symmetric over time). */
    val spatialPosition: Float,
    val spatialMotionHz: Float,
    val filter: String,
    val envelopeAttackMs: Int,
    val envelopeReleaseMs: Int,
    val transition: String,
    val confidence: Float,
    val reason: String,
)

/** Full representation of one one-shot event decision. */
data class EventDecision(
    val kind: AtmosphereEventKind,
    val atMs: Long,
    val durationMs: Long,
    val intensity: Float,
    val spatialPosition: Float,
    val confidence: Float,
    val reason: String,
)

/** v0.21 decision of one spherical propagation bloom (control thread / UI). */
data class SphereDecision(
    val kind: SpatialBloomKind,
    val atMs: Long,
    val durationMs: Long,
    val intensity: Float,
    val confidence: Float,
    val reason: String,
)

/** Honest direction status shown by the UI. */
enum class DirectionStatus(val label: String) {
    ANALYZING("Analyse en cours"),
    APPLIED("Direction sonore appliquée"),
    LOCAL_FALLBACK("Mode local de secours utilisé"),
    NO_OP("Aucun enrichissement nécessaire"),
    STOPPED("Traitement arrêté"),
    DISABLED("Ambiance désactivée"),
}

/**
 * Read-only summary of the atmosphere plan computed by [AtmosphereConductor] or by the v0.19
 * SmartImmersiveSystem. [appliedToAudio] is set by SmartEngine from the real user setting and the
 * presence of targets; the UI never claims a direction is applied when this flag is false.
 */
data class AtmospherePlanSummary(
    val timestampMs: Long,
    val style: AtmosphereStyle,
    /** Active textures, strongest first (at most style.maxTextures). */
    val targets: List<TextureTarget>,
    /** Strongest target level (linear). */
    val peakLevel: Float,
    val confidence: Float,
    /** "abstention", "montee", "transition", "retrait", "maintien", "arret". */
    val phase: String,
    val reason: String,
    val eventPending: Boolean = false,
    val appliedToAudio: Boolean = false,
    val maxBedLevel: Float = style.maxBedLevel,
    // ---- v0.19 SMART Immersive 2.0 details (defaults keep old conductors compatible).
    val status: DirectionStatus = DirectionStatus.ANALYZING,
    /** Human-readable analysis source: local DSP fallback or real CLAP2-M + emotion42 model. */
    val source: String = "Analyse locale légère (DSP)",
    val usesLocalFallback: Boolean = true,
    val analysisConfidence: Float = confidence,
    val sourceIsModel: Boolean = false,
    val section: String = "UNKNOWN",
    val sectionConfidence: Float = 0f,
    val bpm: Float = 0f,
    val energy: Float = 0f,
    val richness: Float = 0f,
    val noOp: Boolean = false,
    val textures: List<TextureDecision> = emptyList(),
    val events: List<EventDecision> = emptyList(),
    /** Explicit event requested for the audio thread (-1 = none). */
    val eventKind: Int = -1,
    val eventIntensity: Float = 0f,
    val eventReason: String = "",
    val justification: String = "",
    // ---- v0.21 musical intelligence, scene direction and spherical propagation.
    /** Musical context estimated by the local heuristics (never a claimed perfect emotion). */
    val character: MusicalContext = MusicalContext.NEUTRAL,
    val characterConfidence: Float = 0f,
    val characterReason: String = "",
    /** Current scene label ("Repos artistique" during an artistic rest, "" if none). */
    val scene: String = "",
    /** End timestamp of the current scene, or 0 when no scene is scheduled. */
    val sceneEndsAtMs: Long = 0L,
    /** True during an artistic rest: nothing is added, the music stays intact. */
    val rest: Boolean = false,
    val restRemainingMs: Long = 0L,
    /** Explicit spherical propagation bloom requested for the audio thread. */
    val spherePending: Boolean = false,
    val sphereKind: Int = -1,
    val sphereIntensity: Float = 0f,
    val sphereReason: String = "",
    val spheres: List<SphereDecision> = emptyList(),
)

/**
 * Artistic Atmosphere evolution layer (v0.16), on top of the v0.15 [AtmosphereDirector].
 *
 * The v0.15 director decides WHICH textures are appropriate (candidates, hysteresis, style caps,
 * voice protection). This conductor adds the temporal quality of the direction:
 *  - progressive rise (98 % of the target in ~10 s) and progressive removal (~12 s) of every texture;
 *  - multi-layer transitions (one texture rises while another fades);
 *  - explicit abstention when the model has no fresh, confident prediction (candidates = 0, active
 *    layers fade out instead of being cut or replaced by a guess);
 *  - immediate stop on silence, clipping or unavailable analysis (arrêt immédiat).
 *
 * Control thread only, never touches the audio thread. [update] allocates only its small summary.
 */
class AtmosphereConductor(
    private val minConfidence: Float = 0.25f,
    holdMs: Long = 12_000L,
    /** Rise time constant in seconds (63 % of the target after 2.5 s, 98 % after ~10 s). */
    private val attackTauSec: Float = 2.5f,
    /** Release time constant in seconds (63 % removed after 3 s; full removal in ~12 s). */
    private val releaseTauSec: Float = 3.0f,
) {
    private val director = AtmosphereDirector(minConfidence, holdMs)
    private val candidate = FloatArray(AtmosphereLibrary.SIZE)
    private val current = FloatArray(AtmosphereLibrary.SIZE)
    private var lastMs = 0L
    private var lastSummary: AtmospherePlanSummary? = null

    /** Latest summary (never null after the first update). */
    val summary: AtmospherePlanSummary? get() = lastSummary

    /** Current smoothed level of texture [index] (0..1 linear, before style ceiling). */
    fun level(index: Int): Float = current.getOrElse(index) { 0f }

    /** Copy of the smoothed levels (control thread only). */
    fun levels(): FloatArray = current.copyOf()

    fun reset() {
        director.reset()
        current.fill(0f)
        candidate.fill(0f)
        lastMs = 0L
        lastSummary = null
    }

    /**
     * Advances the plan from [cue] under [style]. Never applies anything to audio.
     * Must be called on the control thread (SMART tick).
     */
    fun update(cue: AtmosphereCue, style: AtmosphereStyle = AtmosphereStyle.DIRECTOR): AtmospherePlanSummary {
        val dt = if (lastMs == 0L || cue.timestampMs <= lastMs) 0.05f
        else ((cue.timestampMs - lastMs) / 1000f).coerceIn(0.01f, 0.5f)
        lastMs = cue.timestampMs

        // 1. Immediate stop: silence, clipping or explicit stop requests cut everything now.
        if (cue.silence || cue.clipping) {
            current.fill(0f)
            candidate.fill(0f)
            director.reset()
            return publish(cue, style, "arret",
                if (cue.silence) "Arrêt immédiat : silence ou pause" else "Arrêt immédiat : signal saturé")
        }

        // 2. Abstention: no fresh real model result (or confidence under the director threshold).
        //    Nothing is proposed; any active layer is removed progressively (never replaced by a guess).
        if (!cue.valence.isFinite() || !cue.arousal.isFinite() || cue.confidence < minConfidence) {
            candidate.fill(0f)
            for (i in 0 until AtmosphereLibrary.SIZE) current[i] = release(current[i], 0f, dt)
            val phase = if (current.any { it > 0f }) "retrait" else "abstention"
            return publish(cue, style, phase,
                if (phase == "retrait") "Retrait progressif : confiance insuffisante, le directeur s'abstient"
                else "Abstention : aucun ajout jugé approprié (pas de prédiction IA fraîche)")
        }

        // 3. Candidates from the v0.15 director (hold hysteresis, style caps, voice protection).
        val cand = director.plan(cue, style)
        var rising = false
        var falling = false
        for (i in 0 until AtmosphereLibrary.SIZE) {
            val c = cand[i].coerceAtLeast(0f)
            candidate[i] = c
            val cur = current[i]
            val next = when {
                c > cur -> { rising = true; rise(cur, c, dt) }
                c < cur -> { falling = true; release(cur, c, dt) }
                else -> cur
            }
            current[i] = next
        }
        val any = current.any { it > 0f }
        val phase = when {
            !any -> "abstention"
            rising && falling -> "transition"
            rising -> "montee"
            falling -> "retrait"
            else -> "maintien"
        }
        val reason = when (phase) {
            "abstention" -> "Abstention : aucun ajout jugé approprié"
            "transition" -> "Transition : une texture monte pendant qu'une autre se retire"
            "montee" -> "Montée progressive de ${primaryName(style)}"
            "retrait" -> "Retrait progressif (le directeur ne propose plus cette texture)"
            else -> "Maintien de ${primaryName(style)}"
        }
        return publish(cue, style, phase, reason)
    }

    /** Exponential rise toward [target]; snaps to the target once within 2 % (or 1e-4). */
    private fun rise(cur: Float, target: Float, dt: Float): Float {
        val next = cur + (target - cur) * (1f - exp(-dt / attackTauSec))
        val eps = max(1e-4f, 0.02f * target)
        return if (target - next <= eps) target else next
    }

    /** Exponential release; snaps to zero below 1e-3 (progressive removal, never an abrupt cut). */
    private fun release(cur: Float, target: Float, dt: Float): Float {
        if (cur <= 0f) return 0f
        val next = cur + (target - cur) * (1f - exp(-dt / releaseTauSec))
        return if (target <= 0f && next < 1e-3f) 0f else if (cur - next <= 1e-4f) target else next
    }

    /** Explicit stop for an unavailable analysis (e.g. SMART signal invalid): immediate silence. */
    fun stop(nowMs: Long, reason: String = "Analyse indisponible"): AtmospherePlanSummary {
        director.reset()
        current.fill(0f)
        candidate.fill(0f)
        lastMs = nowMs
        val summary = AtmospherePlanSummary(
            timestampMs = nowMs, style = AtmosphereStyle.DIRECTOR, targets = emptyList(), peakLevel = 0f,
            confidence = 0f, phase = "arret", reason = "$reason : arrêt du plan d'ambiance",
        )
        lastSummary = summary
        return summary
    }

    private fun primaryName(style: AtmosphereStyle): String {
        var best = -1; var bestV = 0f
        for (i in 0 until AtmosphereLibrary.SIZE) if (current[i] > bestV) { bestV = current[i]; best = i }
        return if (best >= 0) AtmosphereLibrary.textures[best].name.lowercase() else "l'ambiance"
    }

    private fun publish(
        cue: AtmosphereCue, style: AtmosphereStyle, phase: String, reason: String,
    ): AtmospherePlanSummary {
        // Active textures sorted by smoothed level (the v0.15 director caps the candidates to
        // style.maxTextures; the cap is applied again here for safety during style changes).
        val idx = (0 until AtmosphereLibrary.SIZE).filter { current[it] > 1e-4f }
            .sortedByDescending { current[it] }
        val limited = idx.take(style.maxTextures)
        val targets = limited.map { i ->
            TextureTarget(AtmosphereLibrary.textures[i].id, AtmosphereLibrary.textures[i].name, current[i])
        }
        var peak = 0f
        for (i in 0 until AtmosphereLibrary.SIZE) peak = max(peak, current[i])
        val summary = AtmospherePlanSummary(
            timestampMs = cue.timestampMs,
            style = style,
            targets = targets,
            peakLevel = peak,
            confidence = cue.confidence.coerceIn(0f, 1f),
            phase = phase,
            reason = reason,
            eventPending = director.eventPending,
            appliedToAudio = false,
            maxBedLevel = style.maxBedLevel,
        )
        lastSummary = summary
        return summary
    }
}
