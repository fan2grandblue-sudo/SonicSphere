package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.atmosphere.MusicalContext
import com.sonicsphere.core.smart.AnalysisMetrics

/**
 * v0.24 — contextual event-driven staging director.
 *
 * Same principles as v0.23 (control thread only, deterministic, the music dictates the staging,
 * bounded scenes separated by explicit rests) with three additions:
 *
 *  1. Contextual sound selection: every cue slot lists several candidate sounds with a role bonus;
 *     [SoundSelectorV024] applies the artistic metadata ([SoundMetadataV024]) and the compatibility
 *     rules ([SoundSelectionRulesV024]) to the detected musical profile. An incompatible candidate
 *     is refused with a reason; if no candidate passes the threshold, the slot stays SILENT
 *     (a refused cue never gets replaced by a forced sound). Bells are never generic phrase-end
 *     effects: they are refused at phrase ends outside calm / melancholic / ambient profiles.
 *  2. Real spatial gain: every cue carries an explicit requested spatial amount (0..1), scaled by
 *     the style strength in [SpatialStageV024] (CINEMATIC 0.92, DREAMSCAPE 1.0); the telemetry
 *     reports requested vs really applied gain (never the request alone).
 *  3. New v0.24 gestures: stone-in-calm-water (centre → expansion → propagation → receding →
 *     dissolution) with [StageMovement.STONE_IN_WATER], circular propagation, surround sweep and
 *     convergence spiral, plus the 20 new sounds of the library.
 *
 * DIRECTOR is not handled here: EngineHub keeps the unchanged v0.22 reference path.
 */
class CinematicDirectorV024 {
    private data class At(
        val offsetMs: Long,
        val candidates: List<SoundCandidateV024>,
        val movement: StageMovement,
        val gain: Float,
        /** Requested spatial gain (0..1) for this cue (before the style strength). */
        val spatial: Float,
    )

    private val selector = SoundSelectorV024()
    private val cooldownUntil = LongArray(StageSound.entries.size) { Long.MIN_VALUE / 4 }

    private var style: AtmosphereStyle? = null
    private var firstValidAtMs = -1L
    private var lastHandledSerial = 0L
    private var buildActive = false
    private var buildStartMs = 0L
    private var riserDone = false
    private var cutFlip = 0
    private var cutSide = 0
    private var seedCounter = 1

    private var sceneLabel = ""
    private var sceneStartMs = 0L
    private var sceneEndsMs = 0L
    private var sceneIsAmbient = false
    private var restUntilMs = 0L
    private var restLabel = ""
    private var lastCueAtMs = Long.MIN_VALUE / 4
    private var lastDropAtMs = Long.MIN_VALUE / 4
    private var lastEventAtMs = Long.MIN_VALUE / 4
    private var lastEventSerialHandled = 0L
    private var lastTransitionCueAtMs = Long.MIN_VALUE / 4
    private var lastAccentCueAtMs = Long.MIN_VALUE / 4
    private val cueTimes = ArrayDeque<Long>()
    private var activeSound: StageSound? = null
    private var activeMovement: StageMovement? = null
    private var lastSceneEndedAtMs = Long.MIN_VALUE / 4

    // Last detector event carried for diagnostics.
    private var diagEvent = StageEvent.NONE
    private var diagEventConf = 0f
    private var diagEventAtMs = 0L
    private var diagEventLatency = -1
    private var diagEventReason = ""

    // Last contextual selection carried for diagnostics.
    private var lastReqSpatial = 0f
    private var lastSpatialApplied = 0f
    private var lastCompatibility = 0f
    private var lastSoundReason = ""
    private var lastRefusalReason = ""
    private var tickRefusals = 0
    private var totalRefusals = 0
    private var refusedSounds = HashMap<String, Int>()

    fun reset() {
        style = null; firstValidAtMs = -1L; lastHandledSerial = 0L
        buildActive = false; buildStartMs = 0L; riserDone = false
        cutFlip = 0; cutSide = 0; seedCounter = 1
        sceneLabel = ""; sceneStartMs = 0L; sceneEndsMs = 0L; sceneIsAmbient = false
        restUntilMs = 0L; restLabel = ""
        lastCueAtMs = Long.MIN_VALUE / 4; lastDropAtMs = Long.MIN_VALUE / 4; lastEventAtMs = Long.MIN_VALUE / 4
        lastEventSerialHandled = 0L
        lastTransitionCueAtMs = Long.MIN_VALUE / 4; lastAccentCueAtMs = Long.MIN_VALUE / 4
        cooldownUntil.fill(Long.MIN_VALUE / 4)
        selector.reset()
        cueTimes.clear()
        activeSound = null; activeMovement = null
        lastSceneEndedAtMs = Long.MIN_VALUE / 4
        diagEvent = StageEvent.NONE; diagEventConf = 0f; diagEventAtMs = 0L; diagEventLatency = -1; diagEventReason = ""
        lastReqSpatial = 0f; lastSpatialApplied = 0f; lastCompatibility = 0f; lastSoundReason = ""; lastRefusalReason = ""
        tickRefusals = 0; totalRefusals = 0; refusedSounds.clear()
    }

    fun cuesInWindow(): Int = cueTimes.size
    fun refusedTotal(): Int = totalRefusals
    fun refusedBySound(): Map<String, Int> = refusedSounds.toMap()

    fun disabled(nowMs: Long, style: AtmosphereStyle, reason: String): StagePlan = StagePlan(
        timestampMs = nowMs, style = style, enabled = false, noOp = true,
        scene = "", rest = false, reason = reason, character = "", spatialEngine = "v0.24 (aucun bus actif)",
    )

    fun disabledWithContext(nowMs: Long, style: AtmosphereStyle, reason: String, ctx: MusicalContextV024): StagePlan =
        disabled(nowMs, style, reason).copy(
            profile = ctx.profile.label, profileConfidence = ctx.confidence, profileReason = ctx.reason,
            context = contextText(ctx), voicePresent = ctx.voice, bassHeavy = ctx.bassHeavy,
        )

    fun stop(nowMs: Long, planStyle: AtmosphereStyle, ctx: MusicalContextV024): StagePlan {
        reset()
        style = planStyle
        return StagePlan(
            timestampMs = nowMs, style = planStyle, enabled = true, noOp = true, scene = "",
            rest = false, reason = "Arrêt du moteur de mise en scène : aucun ajout, le morceau reste intact",
            profile = ctx.profile.label, profileConfidence = ctx.confidence, profileReason = ctx.reason,
            context = contextText(ctx), voicePresent = ctx.voice, bassHeavy = ctx.bassHeavy,
            spatialEngine = spatialEngineLabel(planStyle),
        )
    }

    @Suppress("LongMethod", "CyclomaticComplexMethod")
    fun decide(
        snap: DetectorSnapshot,
        m: AnalysisMetrics,
        section: String,
        character: MusicalContext,
        characterConfidence: Float,
        analysisConfidence: Float,
        voiceAnchor: Boolean,
        newStyle: AtmosphereStyle,
        nowMs: Long,
        ctx: MusicalContextV024,
    ): StagePlan {
        if (style != newStyle) {
            val keepFirstValid = firstValidAtMs
            val keepHandled = lastEventSerialHandled
            reset()
            firstValidAtMs = keepFirstValid
            lastEventSerialHandled = keepHandled
            style = newStyle
        }
        val cues = ArrayList<StageCueSpec>(4)
        val st = newStyle
        var handledEvent: StageEvent? = null
        tickRefusals = 0
        lastRefusalReason = ""

        // -------- invalid signal: immediate stop, nothing is scheduled
        if (!snap.valid) {
            buildActive = false; riserDone = false
            sceneLabel = ""; sceneEndsMs = 0L; sceneIsAmbient = false
            activeSound = null; activeMovement = null
            if (snap.silence) {
                diagEvent = StageEvent.SILENCE; diagEventConf = snap.eventConfidence; diagEventAtMs = snap.eventAtMs
                diagEventLatency = snap.eventLatencyMs; diagEventReason = snap.eventReason
            }
            return StagePlan(
                timestampMs = nowMs, style = st, enabled = true, event = diagEvent, eventConfidence = diagEventConf,
                eventLatencyMs = diagEventLatency, eventReason = diagEventReason, scene = "", noOp = true,
                rest = false, reason = if (snap.clipping) "Signal saturé : arrêt immédiat du traitement" else "Silence ou pause : arrêt immédiat, aucun ajout",
                character = character.label, cuesInWindow = cueTimes.size, voicesBudget = voiceBudget(st),
                profile = ctx.profile.label, profileConfidence = ctx.confidence, profileReason = ctx.reason,
                context = contextText(ctx), voicePresent = ctx.voice, bassHeavy = ctx.bassHeavy,
                spatialEngine = spatialEngineLabel(st),
            )
        }
        if (firstValidAtMs < 0L) firstValidAtMs = nowMs

        // -------- observation window: let the song (and the profile) establish before any scene
        val observationMs = if (st == AtmosphereStyle.DREAMSCAPE) 700L else 1_500L
        val observing = nowMs - firstValidAtMs < observationMs

        // -------- new detector event?
        val eventIsNew = snap.eventSerial > 0L && snap.eventSerial != lastEventSerialHandled && snap.event != StageEvent.NONE
        if (eventIsNew) {
            lastEventSerialHandled = snap.eventSerial
            diagEvent = snap.event; diagEventConf = snap.eventConfidence; diagEventAtMs = snap.eventAtMs
            diagEventLatency = snap.eventLatencyMs; diagEventReason = snap.eventReason
            if (snap.event != StageEvent.SILENCE && snap.event != StageEvent.NONE) lastEventAtMs = nowMs
            handledEvent = snap.event
        } else if (nowMs - diagEventAtMs > 4_000L && diagEvent != StageEvent.NONE) {
            diagEvent = StageEvent.NONE; diagEventConf = 0f; diagEventLatency = -1; diagEventReason = ""
        }

        // -------- scene lifetime
        if (sceneEndsMs > 0L && nowMs >= sceneEndsMs) {
            if (sceneLabel.isNotEmpty() && sceneIsAmbient) {
                lastSceneEndedAtMs = nowMs
                restUntilMs = maxOf(restUntilMs, nowMs + restAfterSceneMs(st))
                restLabel = "Repos artistique"
            }
            sceneLabel = ""; sceneEndsMs = 0L; sceneIsAmbient = false
            activeSound = null; activeMovement = null
        }

        // -------- build continuation: the riser only appears when the rise is really sustained
        if (buildActive) {
            if (!snap.rising && nowMs - buildStartMs > 0L && snap.shortDb < snap.baseDb + 0.4f) {
                if (!riserDone) { buildActive = false; riserDone = false }
            }
            if (buildActive && !riserDone && snap.rising && nowMs - buildStartMs >= 2_200L && nowMs - lastEventAtMs < 5_000L) {
                val at = nowMs
                val ok = if (st == AtmosphereStyle.DREAMSCAPE) {
                    emitSeq(cues, at, listOf(
                        At(0L, listOf(
                            c(StageSound.HARMONIC_WAVES, SoundIntent.RISE_CRESCENDO, 0.26f),
                            c(StageSound.CINEMATIC_SWELL, SoundIntent.RISE_CRESCENDO, 0.20f),
                            c(StageSound.RISER, SoundIntent.RISE_CRESCENDO, 0.16f),
                            c(StageSound.ATMOSPHERIC_VEIL, SoundIntent.RISE_CRESCENDO, 0.14f),
                            c(StageSound.DEEP_RESONANCE, SoundIntent.RISE_CRESCENDO, 0.12f),
                        ), StageMovement.HELIX, 0.60f, 0.95f),
                    ), st, ctx, voiceAnchor, analysisConfidence, true)
                } else {
                    emitSeq(cues, at, listOf(
                        At(0L, listOf(
                            c(StageSound.RISER, SoundIntent.RISE_CRESCENDO, 0.28f),
                            c(StageSound.CINEMATIC_SWELL, SoundIntent.RISE_CRESCENDO, 0.24f),
                            c(StageSound.BOWED_STRINGS, SoundIntent.RISE_CRESCENDO, 0.18f),
                            c(StageSound.REVERSE_RISE, SoundIntent.RISE_CRESCENDO, 0.12f),
                        ), StageMovement.SURROUND_SWEEP, 0.72f, 0.95f),
                    ), st, ctx, voiceAnchor, analysisConfidence, true)
                }
                if (ok > 0) {
                    sceneLabel = if (st == AtmosphereStyle.DREAMSCAPE) "Montée onirique : spirale" else "Montée : souffle ascendant"
                    sceneStartMs = nowMs; sceneEndsMs = nowMs + 5_200L; sceneIsAmbient = false
                    riserDone = true
                }
            }
        }

        // -------- nothing new: ambient scenes may start when the director is free and rested.
        val activeContext = character == MusicalContext.EPIC || character == MusicalContext.INTENSE ||
            character == MusicalContext.BUILD || character == MusicalContext.TRANSITION
        if (!eventIsNew && handledEvent == null && !observing) {
            val free = sceneLabel.isEmpty() && nowMs >= restUntilMs && nowMs - lastEventAtMs >= 1_600L &&
                nowMs - lastCueAtMs >= 1_200L && !snap.rising && nowMs - firstValidAtMs >= 3_000L
            if (free) maybeStartAmbientScene(cues, st, character, ctx, voiceAnchor, analysisConfidence, nowMs)
        }

        if (eventIsNew) {
            when (snap.event) {
                StageEvent.DROP -> {
                    if (nowMs - lastDropAtMs >= 1_500L) {
                        val at = nowMs
                        if (st == AtmosphereStyle.DREAMSCAPE) {
                            emitSeq(cues, at, listOf(
                                At(0L, listOf(
                                    c(StageSound.WATER_DROP, SoundIntent.SCENE_OPEN, 0.34f),
                                    c(StageSound.WATER_PLOP_DEEP, SoundIntent.SCENE_OPEN, 0.26f),
                                    c(StageSound.SPHERICAL_PROPAGATION, SoundIntent.SCENE_OPEN, 0.14f),
                                ), StageMovement.CENTER_BURST, 0.92f, 0.95f),
                                At(340L, listOf(
                                    c(StageSound.CRYSTAL_DROP, SoundIntent.SCENE_BODY, 0.30f),
                                    c(StageSound.WATER_RIPPLE, SoundIntent.SCENE_BODY, 0.24f),
                                    c(StageSound.CRYSTAL_NOTES, SoundIntent.SCENE_BODY, 0.12f),
                                ), StageMovement.EXPANDING_RING, 0.78f, 1.0f),
                                At(900L, listOf(
                                    c(StageSound.GENTLE_WAVES, SoundIntent.SCENE_BODY, 0.30f),
                                    c(StageSound.SPHERICAL_PROPAGATION, SoundIntent.SCENE_BODY, 0.22f),
                                    c(StageSound.WATER_RIPPLE, SoundIntent.SCENE_BODY, 0.20f),
                                    c(StageSound.BOWED_STRINGS, SoundIntent.SCENE_BODY, 0.12f),
                                ), StageMovement.STONE_IN_WATER, 0.72f, 1.0f),
                                At(3_300L, listOf(
                                    c(StageSound.ETHEREAL_NOTES, SoundIntent.SCENE_BODY, 0.26f),
                                    c(StageSound.GLASS_HARP, SoundIntent.SCENE_BODY, 0.22f),
                                    c(StageSound.ORBITAL_RESONANCE, SoundIntent.SCENE_BODY, 0.22f),
                                    c(StageSound.CELESTIAL_TEXTURE, SoundIntent.SCENE_BODY, 0.18f),
                                ), StageMovement.SPIRAL_OUT, 0.62f, 1.0f),
                                At(4_800L, listOf(
                                    c(StageSound.MIST, SoundIntent.BREAK_DISPERS, 0.26f),
                                    c(StageSound.DIFFUSE_CLOUD, SoundIntent.BREAK_DISPERS, 0.26f),
                                    c(StageSound.ETHEREAL_HALO, SoundIntent.BREAK_DISPERS, 0.18f),
                                ), StageMovement.RADIAL_DIFFUSION, 0.52f, 0.9f),
                            ), st, ctx, voiceAnchor, analysisConfidence, true)
                            if (cues.isNotEmpty()) setScene("Drop : pierre dans l'eau", nowMs, nowMs + 8_400L, false)
                            restUntilMs = maxOf(restUntilMs, nowMs + 8_400L + 13_000L); lastSceneEndedAtMs = nowMs + 8_400L
                        } else {
                            emitSeq(cues, at, listOf(
                                At(0L, listOf(
                                    c(StageSound.CINEMATIC_IMPACT, SoundIntent.SCENE_OPEN, 0.34f),
                                    c(StageSound.REVERSE_IMPACT, SoundIntent.SCENE_OPEN, 0.20f),
                                    c(StageSound.WHOOSH, SoundIntent.SCENE_OPEN, 0.06f),
                                ), StageMovement.CENTER_BURST, 0.95f, 0.95f),
                                At(40L, listOf(
                                    c(StageSound.SUB_DROP, SoundIntent.SCENE_OPEN, 0.34f),
                                    c(StageSound.CINEMATIC_IMPACT, SoundIntent.SCENE_OPEN, 0.14f),
                                    c(StageSound.REVERSE_IMPACT, SoundIntent.SCENE_OPEN, 0.14f),
                                ), StageMovement.SPHERICAL_FADE, 0.82f, 1.0f),
                                At(140L, listOf(
                                    c(StageSound.ATMOSPHERIC_VEIL, SoundIntent.SCENE_BODY, 0.28f),
                                    c(StageSound.ETHEREAL_HALO, SoundIntent.SCENE_BODY, 0.22f),
                                    c(StageSound.HALO, SoundIntent.SCENE_BODY, 0.20f),
                                    c(StageSound.AIR_VEIL, SoundIntent.SCENE_BODY, 0.18f),
                                ), StageMovement.EXPANDING_RING, 0.62f, 1.0f),
                                At(1_600L, listOf(
                                    c(StageSound.DEEP_RESONANCE, SoundIntent.SCENE_BODY, 0.22f),
                                    c(StageSound.BOWED_STRINGS, SoundIntent.SCENE_BODY, 0.20f),
                                    c(StageSound.CINEMATIC_SWELL, SoundIntent.SCENE_BODY, 0.18f),
                                ), StageMovement.SURROUND_SWEEP, 0.58f, 1.0f),
                            ), st, ctx, voiceAnchor, analysisConfidence, true)
                            if (cues.isNotEmpty()) setScene("Impact cinématique : expansion", nowMs, nowMs + 7_500L, false)
                            restUntilMs = maxOf(restUntilMs, nowMs + 7_500L + 12_000L); lastSceneEndedAtMs = nowMs + 7_500L
                        }
                        lastDropAtMs = nowMs
                        buildActive = false; riserDone = false
                    }
                }
                StageEvent.BREAK -> {
                    val at = nowMs
                    if (st == AtmosphereStyle.DREAMSCAPE) {
                        emitSeq(cues, at, listOf(
                            At(0L, listOf(
                                c(StageSound.WATER_DROP, SoundIntent.BREAK_DISPERS, 0.26f),
                                c(StageSound.WATER_RIPPLE, SoundIntent.BREAK_DISPERS, 0.28f),
                                c(StageSound.GENTLE_WAVES, SoundIntent.BREAK_DISPERS, 0.22f),
                                c(StageSound.SPHERICAL_PROPAGATION, SoundIntent.BREAK_DISPERS, 0.20f),
                            ), StageMovement.SPHERICAL_FADE, 0.70f, 0.95f),
                            At(300L, listOf(
                                c(StageSound.ETHEREAL_BREATH, SoundIntent.BREAK_DISPERS, 0.26f),
                                c(StageSound.AIR_VEIL, SoundIntent.BREAK_DISPERS, 0.22f),
                                c(StageSound.WIND_LIGHT, SoundIntent.BREAK_DISPERS, 0.16f),
                            ), StageMovement.RADIAL_DIFFUSION, 0.62f, 1.0f),
                            At(950L, listOf(
                                c(StageSound.MIST, SoundIntent.BREAK_DISPERS, 0.22f),
                                c(StageSound.DIFFUSE_CLOUD, SoundIntent.BREAK_DISPERS, 0.26f),
                                c(StageSound.WIND_IN_LEAVES, SoundIntent.BREAK_DISPERS, 0.18f),
                            ), StageMovement.SPHERICAL_FADE, 0.55f, 0.9f),
                        ), st, ctx, voiceAnchor, analysisConfidence, true)
                        if (cues.isNotEmpty()) setScene("Dispersion onirique (break)", nowMs, nowMs + 5_400L, false)
                    } else {
                        emitSeq(cues, at, listOf(
                            At(0L, listOf(
                                c(StageSound.MIST, SoundIntent.BREAK_DISPERS, 0.30f),
                                c(StageSound.ATMOSPHERIC_VEIL, SoundIntent.BREAK_DISPERS, 0.20f),
                                c(StageSound.AIR_VEIL, SoundIntent.BREAK_DISPERS, 0.18f),
                                c(StageSound.GENTLE_WAVES, SoundIntent.BREAK_DISPERS, 0.16f),
                            ), StageMovement.RADIAL_DIFFUSION, 0.78f, 0.95f),
                            At(300L, listOf(
                                c(StageSound.GLASS_RESONANCE, SoundIntent.BREAK_DISPERS, 0.22f),
                                c(StageSound.DEEP_RESONANCE, SoundIntent.BREAK_DISPERS, 0.20f),
                                c(StageSound.ATMOSPHERIC_SYNTH, SoundIntent.BREAK_DISPERS, 0.16f),
                            ), StageMovement.RECEDING_ECHO, 0.52f, 0.9f),
                            At(1_300L, listOf(
                                c(StageSound.WIND_LIGHT, SoundIntent.BREAK_DISPERS, 0.20f),
                                c(StageSound.WIND_IN_LEAVES, SoundIntent.BREAK_DISPERS, 0.16f),
                                c(StageSound.ETHEREAL_BREATH, SoundIntent.BREAK_DISPERS, 0.14f),
                                c(StageSound.DIFFUSE_CLOUD, SoundIntent.BREAK_DISPERS, 0.16f),
                            ), StageMovement.SPHERICAL_FADE, 0.46f, 0.85f),
                        ), st, ctx, voiceAnchor, analysisConfidence, true)
                        if (cues.isNotEmpty()) setScene("Respiration : dispersion (break)", nowMs, nowMs + 4_600L, false)
                    }
                    restUntilMs = 0L
                    buildActive = false; riserDone = false
                }
                StageEvent.RESUME -> {
                    val at = nowMs
                    if (st == AtmosphereStyle.DREAMSCAPE) {
                        emitSeq(cues, at, listOf(
                            At(0L, listOf(
                                c(StageSound.CRYSTAL_DROP, SoundIntent.RESUME_CONVERGE, 0.30f),
                                c(StageSound.WATER_RIPPLE, SoundIntent.RESUME_CONVERGE, 0.22f),
                                c(StageSound.CRYSTAL_NOTES, SoundIntent.RESUME_CONVERGE, 0.16f),
                            ), StageMovement.SPHERE_BACK_TO_FRONT, 0.78f, 1.0f),
                            At(240L, listOf(
                                c(StageSound.GLASS_RESONANCE, SoundIntent.RESUME_CONVERGE, 0.26f),
                                c(StageSound.ORBITAL_RESONANCE, SoundIntent.RESUME_CONVERGE, 0.22f),
                                c(StageSound.SUSPENDED_RESONANCE, SoundIntent.RESUME_CONVERGE, 0.18f),
                            ), StageMovement.CONVERGENCE_SPIRAL, 0.68f, 1.0f),
                            At(950L, listOf(
                                c(StageSound.ETHEREAL_BREATH, SoundIntent.RESUME_CONVERGE, 0.24f),
                                c(StageSound.AIR_VEIL, SoundIntent.RESUME_CONVERGE, 0.20f),
                                c(StageSound.ETHEREAL_HALO, SoundIntent.RESUME_CONVERGE, 0.16f),
                            ), StageMovement.SPIRAL_IN, 0.54f, 0.9f),
                        ), st, ctx, voiceAnchor, analysisConfidence, true)
                        if (cues.isNotEmpty()) setScene("Retour de l'eau (reprise)", nowMs, nowMs + 5_200L, false)
                        restUntilMs = maxOf(restUntilMs, nowMs + 5_200L + 11_000L); lastSceneEndedAtMs = nowMs + 5_200L
                    } else {
                        emitSeq(cues, at, listOf(
                            At(0L, listOf(
                                c(StageSound.REVERSE_RISE, SoundIntent.RESUME_CONVERGE, 0.26f),
                                c(StageSound.REVERSE_IMPACT, SoundIntent.RESUME_CONVERGE, 0.14f),
                                c(StageSound.CINEMATIC_SWELL, SoundIntent.RESUME_CONVERGE, 0.16f),
                                c(StageSound.RISER, SoundIntent.RESUME_CONVERGE, 0.12f),
                            ), StageMovement.SPHERE_BACK_TO_FRONT, 0.80f, 1.0f),
                            At(160L, listOf(
                                c(StageSound.CINEMATIC_SWELL, SoundIntent.RESUME_CONVERGE, 0.28f),
                                c(StageSound.BOWED_STRINGS, SoundIntent.RESUME_CONVERGE, 0.22f),
                                c(StageSound.DEEP_RESONANCE, SoundIntent.RESUME_CONVERGE, 0.18f),
                            ), StageMovement.CONVERGENCE_SPIRAL, 0.62f, 1.0f),
                            At(1_500L, listOf(
                                c(StageSound.DEEP_RESONANCE, SoundIntent.RESUME_CONVERGE, 0.22f),
                                c(StageSound.BOWED_STRINGS, SoundIntent.RESUME_CONVERGE, 0.18f),
                                c(StageSound.CINEMATIC_SWELL, SoundIntent.RESUME_CONVERGE, 0.16f),
                            ), StageMovement.CENTER_BURST, 0.54f, 0.9f),
                        ), st, ctx, voiceAnchor, analysisConfidence, true)
                        if (cues.isNotEmpty()) setScene("Retour : convergence (reprise)", nowMs, nowMs + 4_600L, false)
                        restUntilMs = maxOf(restUntilMs, nowMs + 4_600L + 10_000L); lastSceneEndedAtMs = nowMs + 4_600L
                    }
                }
                StageEvent.CUT -> {
                    cutFlip++
                    val at = nowMs
                    if (st == AtmosphereStyle.DREAMSCAPE) {
                        val mv = if (cutFlip % 2 == 1) StageMovement.PASSING_SPHERE else StageMovement.DOUBLE_ORBIT
                        if (cutFlip % 3 == 0) {
                            emitSeq(cues, at, listOf(At(0L, listOf(
                                c(StageSound.DIGITAL_SPARKLES, SoundIntent.CUT_CROSS, 0.28f),
                                c(StageSound.CRYSTAL_DROP, SoundIntent.CUT_CROSS, 0.22f),
                                c(StageSound.WATER_RIPPLE, SoundIntent.CUT_CROSS, 0.16f),
                            ), StageMovement.CROSS_ORBIT, 0.52f, 0.95f)), st, ctx, voiceAnchor, analysisConfidence, true)
                            if (cues.isNotEmpty()) setScene("Traversée cristalline (cut)", nowMs, nowMs + 1_500L, false)
                        } else {
                            emitSeq(cues, at, listOf(At(0L, listOf(
                                c(StageSound.CRYSTAL_DROP, SoundIntent.CUT_CROSS, 0.28f),
                                c(StageSound.WATER_RIPPLE, SoundIntent.CUT_CROSS, 0.22f),
                                c(StageSound.CRYSTAL_NOTES, SoundIntent.CUT_CROSS, 0.16f),
                            ), mv, 0.72f, 1.0f)), st, ctx, voiceAnchor, analysisConfidence, true)
                            if (cues.isNotEmpty()) setScene("Traversée cristalline (cut)", nowMs, nowMs + 1_300L, false)
                        }
                    } else {
                        if (cutFlip % 4 == 0) {
                            emitSeq(cues, at, listOf(At(0L, listOf(
                                c(StageSound.REVERSE_IMPACT, SoundIntent.CUT_CROSS, 0.28f),
                                c(StageSound.WHOOSH, SoundIntent.CUT_CROSS, 0.14f),
                                c(StageSound.SUBTLE_GLITCH, SoundIntent.CUT_CROSS, 0.12f),
                            ), StageMovement.SPHERICAL_ORBIT, 0.66f, 0.95f)), st, ctx, voiceAnchor, analysisConfidence, true)
                            if (cues.isNotEmpty()) setScene("Traversée rapide (cut)", nowMs, nowMs + 1_000L, false)
                        } else {
                            // Lateral crossings strictly alternate L->R / R->L; the side only advances
                            // when the crossing is really scheduled.
                            val mv = if (cutSide % 2 == 0) StageMovement.LEFT_TO_RIGHT else StageMovement.RIGHT_TO_LEFT
                            val ok = emitSeq(cues, at, listOf(At(0L, listOf(
                                c(StageSound.WHOOSH, SoundIntent.CUT_CROSS, 0.34f),
                                c(StageSound.SUBTLE_GLITCH, SoundIntent.CUT_CROSS, 0.14f),
                                c(StageSound.REVERSE_IMPACT, SoundIntent.CUT_CROSS, 0.08f),
                            ), mv, 0.78f, 1.0f)), st, ctx, voiceAnchor, analysisConfidence, true)
                            if (ok > 0) { cutSide++; setScene("Traversée rapide (cut)", nowMs, nowMs + 1_000L, false) }
                        }
                    }
                    restUntilMs = 0L
                }
                StageEvent.RISE -> {
                    buildActive = true; buildStartMs = snap.risingStartMs.coerceAtLeast(nowMs - snap.risingForMs); riserDone = false
                    val at = nowMs
                    if (st == AtmosphereStyle.DREAMSCAPE) {
                        emitSeq(cues, at, listOf(At(0L, listOf(
                            c(StageSound.BOWED_STRINGS, SoundIntent.RISE_BUILD, 0.24f),
                            c(StageSound.DEEP_RESONANCE, SoundIntent.RISE_BUILD, 0.16f),
                            c(StageSound.ATMOSPHERIC_SYNTH, SoundIntent.RISE_BUILD, 0.14f),
                            c(StageSound.WATER_PLOP_DEEP, SoundIntent.RISE_BUILD, 0.12f),
                        ), StageMovement.SPIRAL_IN, 0.62f, 0.95f)), st, ctx, voiceAnchor, analysisConfidence, true)
                        if (cues.isNotEmpty()) setScene("Montée intérieure (build)", nowMs, nowMs + 6_000L, false)
                    } else {
                        emitSeq(cues, at, listOf(At(0L, listOf(
                            c(StageSound.ATMOSPHERIC_VEIL, SoundIntent.RISE_BUILD, 0.26f),
                            c(StageSound.CINEMATIC_SWELL, SoundIntent.RISE_BUILD, 0.20f),
                            c(StageSound.BOWED_STRINGS, SoundIntent.RISE_BUILD, 0.18f),
                            c(StageSound.ATMOSPHERIC_SYNTH, SoundIntent.RISE_BUILD, 0.12f),
                        ), StageMovement.SPIRAL_OUT, 0.60f, 0.9f)), st, ctx, voiceAnchor, analysisConfidence, true)
                        if (cues.isNotEmpty()) setScene("Montée : voile et expansion (build)", nowMs, nowMs + 6_000L, false)
                    }
                    restUntilMs = 0L
                }
                StageEvent.PHRASE_END -> {
                    // Phrase-end dissolution is staged in active passages only; a calm passage rests.
                    // A bell is proposed first in CINEMATIC, but it is REFUSED outside calm /
                    // melancholic / ambient profiles (never a generic phrase-end effect).
                    if (activeContext) {
                        val at = nowMs
                        if (st == AtmosphereStyle.DREAMSCAPE) {
                            emitSeq(cues, at, listOf(At(0L, listOf(
                                c(StageSound.GLASS_RESONANCE, SoundIntent.PHRASE_END, 0.28f),
                                c(StageSound.ORBITAL_RESONANCE, SoundIntent.PHRASE_END, 0.24f),
                                c(StageSound.SUSPENDED_RESONANCE, SoundIntent.PHRASE_END, 0.20f),
                                c(StageSound.SOFT_BELL, SoundIntent.PHRASE_END, 0.20f),
                            ), StageMovement.RECEDING_ECHO, 0.66f, 0.95f)), st, ctx, voiceAnchor, analysisConfidence, true)
                            if (cues.isNotEmpty()) setScene("Résolution de phrase : verre qui s'éloigne", nowMs, nowMs + 4_200L, false)
                            restUntilMs = maxOf(restUntilMs, nowMs + 4_200L + 9_000L); lastSceneEndedAtMs = nowMs + 4_200L
                        } else {
                            emitSeq(cues, at, listOf(At(0L, listOf(
                                c(StageSound.SOFT_BELL, SoundIntent.PHRASE_END, 0.34f),
                                c(StageSound.CINEMATIC_END, SoundIntent.PHRASE_END, 0.26f),
                                c(StageSound.DEEP_RESONANCE, SoundIntent.PHRASE_END, 0.22f),
                                c(StageSound.BOWED_STRINGS, SoundIntent.PHRASE_END, 0.16f),
                            ), StageMovement.RECEDING_ECHO, 0.68f, 0.9f)), st, ctx, voiceAnchor, analysisConfidence, true)
                            if (cues.isNotEmpty()) setScene("Résolution de phrase : fin suspendue", nowMs, nowMs + 3_600L, false)
                            restUntilMs = maxOf(restUntilMs, nowMs + 3_600L + 8_000L); lastSceneEndedAtMs = nowMs + 3_600L
                        }
                    }
                }
                StageEvent.TRANSITION -> {
                    if (nowMs - lastTransitionCueAtMs >= 6_000L && sceneLabel.isEmpty()) {
                        val at = nowMs
                        if (st == AtmosphereStyle.DREAMSCAPE) {
                            emitSeq(cues, at, listOf(At(0L, listOf(
                                c(StageSound.WATER_RIPPLE, SoundIntent.TRANSITION, 0.26f),
                                c(StageSound.ATMOSPHERIC_ARP, SoundIntent.TRANSITION, 0.22f),
                                c(StageSound.PLUCKED_STRING, SoundIntent.TRANSITION, 0.20f),
                                c(StageSound.SUSPENDED_RESONANCE, SoundIntent.TRANSITION, 0.18f),
                            ), StageMovement.WAVE_SPIRAL, 0.55f, 0.9f)), st, ctx, voiceAnchor, analysisConfidence, true)
                            if (cues.isNotEmpty()) setScene("Transition : corde qui tourne", nowMs, nowMs + 3_000L, false)
                        } else {
                            emitSeq(cues, at, listOf(At(0L, listOf(
                                c(StageSound.LOW_PIANO, SoundIntent.TRANSITION, 0.26f),
                                c(StageSound.PLUCKED_STRING, SoundIntent.TRANSITION, 0.22f),
                                c(StageSound.BOWED_STRINGS, SoundIntent.TRANSITION, 0.18f),
                                c(StageSound.ATMOSPHERIC_SYNTH, SoundIntent.TRANSITION, 0.18f),
                                c(StageSound.ETHEREAL_PIANO, SoundIntent.TRANSITION, 0.14f),
                            ), StageMovement.NEAR_TO_FAR, 0.52f, 0.85f)), st, ctx, voiceAnchor, analysisConfidence, true)
                            if (cues.isNotEmpty()) setScene("Transition : piano qui s'éloigne", nowMs, nowMs + 4_600L, false)
                        }
                        lastTransitionCueAtMs = nowMs
                    }
                }
                StageEvent.ACCENT -> {
                    if (activeContext && nowMs - lastAccentCueAtMs >= 3_000L && sceneLabel.isEmpty() && nowMs >= restUntilMs) {
                        val at = nowMs
                        val ok = if (st == AtmosphereStyle.DREAMSCAPE) {
                            emitSeq(cues, at, listOf(At(0L, listOf(
                                c(StageSound.CIRCULAR_RESONANCE, SoundIntent.ACCENT, 0.24f),
                                c(StageSound.WATER_RIPPLE, SoundIntent.ACCENT, 0.22f),
                                c(StageSound.SOFT_PULSES, SoundIntent.ACCENT, 0.20f),
                                c(StageSound.GLASS_RESONANCE, SoundIntent.ACCENT, 0.18f),
                            ), StageMovement.EXPANDING_RING, 0.44f, 0.9f)), st, ctx, voiceAnchor, analysisConfidence, false)
                        } else {
                            emitSeq(cues, at, listOf(At(0L, listOf(
                                c(StageSound.SOFT_PERCUSSION, SoundIntent.ACCENT, 0.24f),
                                c(StageSound.WOOD_RESONANCE, SoundIntent.ACCENT, 0.20f),
                                c(StageSound.SUBTLE_GLITCH, SoundIntent.ACCENT, 0.26f),
                                c(StageSound.SOFT_PULSES, SoundIntent.ACCENT, 0.20f),
                                c(StageSound.DIGITAL_SPARKLES, SoundIntent.ACCENT, 0.16f),
                            ), StageMovement.PASSING_SPHERE, 0.46f, 0.9f)), st, ctx, voiceAnchor, analysisConfidence, false)
                        }
                        if (ok > 0) lastAccentCueAtMs = nowMs
                    }
                }
                StageEvent.VOICE_IN, StageEvent.VOICE_OUT, StageEvent.WIDTH_CHANGE -> Unit
                StageEvent.SILENCE, StageEvent.NONE -> Unit
            }
        }

        // -------- build state reporting / reason
        val inScene = sceneLabel.isNotEmpty() && nowMs < sceneEndsMs
        val resting = !inScene && nowMs < restUntilMs
        val noOpNow = cues.isEmpty() && !inScene && !resting
        val remainingRest = (restUntilMs - nowMs).coerceAtLeast(0L)
        val reason = when {
            cues.isNotEmpty() -> buildString {
                append("Événement « ").append(diagEvent.label).append(" »")
                if (diagEventConf > 0f) append(" (confiance ").append((diagEventConf * 100).toInt()).append(" %)")
                append(" · profil ").append(ctx.profile.label)
                append(" → ").append(cues.size).append(if (cues.size > 1) " cues programmées : " else " cue programmée : ")
                append(cues.joinToString(", ") { it.sound.label + " / " + it.movement.label })
                if (tickRefusals > 0) append(" · ").append(tickRefusals).append(" candidat(s) refusé(s) : ").append(lastRefusalReason)
            }
            inScene -> "Scène « $sceneLabel » en cours : " +
                (activeSound?.let { "dernier son ${it.label.lowercase()}" } ?: "texte") + " · " +
                (activeMovement?.let { "mouvement ${it.label}" } ?: "aucun mouvement")
            resting -> "Repos artistique : aucun ajout pendant encore ${(remainingRest + 999) / 1000} s — le morceau reste seul (silence choisi)"
            tickRefusals > 0 -> "Événement « ${diagEvent.label} » : aucun son compatible retenu — silence préféré ($lastRefusalReason)"
            observing -> "Observation initiale : le morceau et le profil s'installent, aucune intervention"
            else -> "Aucun événement musical à mettre en scène : NO_OP, le morceau reste intact"
        }
        return StagePlan(
            timestampMs = nowMs, style = st, enabled = true,
            event = diagEvent, eventConfidence = diagEventConf,
            eventLatencyMs = if (diagEventLatency >= 0) diagEventLatency else -1,
            eventReason = diagEventReason,
            scene = when {
                inScene -> sceneLabel
                resting -> restLabel.ifEmpty { "Repos artistique" }
                else -> ""
            },
            sceneStartedAtMs = if (inScene) sceneStartMs else 0L,
            sceneEndsAtMs = if (inScene) sceneEndsMs else if (resting) restUntilMs else 0L,
            rest = resting,
            restRemainingMs = if (resting) remainingRest else 0L,
            noOp = noOpNow,
            sound = activeSound,
            movement = activeMovement,
            cues = cues,
            reason = reason,
            character = character.label,
            cuesInWindow = cueTimes.size,
            voicesBudget = voiceBudget(st),
            profile = ctx.profile.label,
            profileConfidence = ctx.confidence,
            profileReason = ctx.reason,
            context = contextText(ctx),
            voicePresent = ctx.voice,
            bassHeavy = ctx.bassHeavy,
            soundCompatibility = lastCompatibility,
            soundReason = lastSoundReason,
            refusalReason = if (tickRefusals > 0) lastRefusalReason else "",
            refusals = totalRefusals,
            spatialGainRequested = lastReqSpatial,
            spatialGainApplied = lastSpatialApplied,
            spatialEngine = spatialEngineLabel(st),
        )
    }

    // ------------------------------------------------------------------ helpers

    private fun c(s: StageSound, intent: SoundIntent, bonus: Float): SoundCandidateV024 = SoundCandidateV024(s, intent, bonus)

    private fun contextText(ctx: MusicalContextV024): String = buildString {
        append("profil=").append(ctx.profile.label)
        append(" · voix=").append(if (ctx.voice) "oui" else "non")
        append(" · basses chargées=").append(if (ctx.bassHeavy) "oui" else "non")
        append(" · dense=").append(if (ctx.dense) "oui" else "non")
        append(" · calme=").append(if (ctx.calm) "oui" else "non")
        append(" · lumineux=").append(if (ctx.bright) "oui" else "non")
    }

    private fun spatialEngineLabel(st: AtmosphereStyle): String = when (st) {
        AtmosphereStyle.CINEMATIC -> "SpatialStageV024 · panner v0.24 (HRTF-lite) · force 0.92"
        AtmosphereStyle.DREAMSCAPE -> "SpatialStageV024 · panner v0.24 (HRTF-lite) · force 1.00"
        else -> "SpatialStageV024 · panner v0.24 (HRTF-lite) · force 0.85"
    }

    private fun voiceBudget(st: AtmosphereStyle): Int = if (st == AtmosphereStyle.DREAMSCAPE) 3 else 2

    private fun restAfterSceneMs(st: AtmosphereStyle): Long = if (st == AtmosphereStyle.DREAMSCAPE) 11_000L else 10_000L

    private fun setScene(label: String, startMs: Long, endMs: Long, ambient: Boolean) {
        sceneLabel = label; sceneStartMs = startMs; sceneEndsMs = endMs; sceneIsAmbient = ambient
    }

    private fun maybeStartAmbientScene(
        cues: MutableList<StageCueSpec>, st: AtmosphereStyle, character: MusicalContext,
        ctx: MusicalContextV024, voiceAnchor: Boolean, analysisConfidence: Float, nowMs: Long,
    ) {
        if (nowMs - lastSceneEndedAtMs < 0L) return
        val at = nowMs
        if (st == AtmosphereStyle.DREAMSCAPE) {
            when (character) {
                MusicalContext.EPIC, MusicalContext.INTENSE -> {
                    emitSeq(cues, at, listOf(
                        At(0L, listOf(
                            c(StageSound.WATER_PLOP_DEEP, SoundIntent.AMBIENT_DROP, 0.28f),
                            c(StageSound.WATER_DROP, SoundIntent.AMBIENT_DROP, 0.22f),
                            c(StageSound.SPHERICAL_PROPAGATION, SoundIntent.AMBIENT_DROP, 0.14f),
                        ), StageMovement.CENTER_BURST, 0.86f, 0.95f),
                        At(420L, listOf(
                            c(StageSound.BOWED_STRINGS, SoundIntent.AMBIENT_BODY, 0.26f),
                            c(StageSound.DEEP_RESONANCE, SoundIntent.AMBIENT_BODY, 0.18f),
                            c(StageSound.CINEMATIC_SWELL, SoundIntent.AMBIENT_BODY, 0.12f),
                        ), StageMovement.SPIRAL_IN, 0.66f, 0.9f),
                        At(2_100L, listOf(
                            c(StageSound.GLASS_RESONANCE, SoundIntent.AMBIENT_BODY, 0.26f),
                            c(StageSound.ORBITAL_RESONANCE, SoundIntent.AMBIENT_BODY, 0.22f),
                            c(StageSound.SUSPENDED_RESONANCE, SoundIntent.AMBIENT_BODY, 0.20f),
                        ), StageMovement.DOUBLE_ORBIT, 0.62f, 1.0f),
                        At(3_900L, listOf(
                            c(StageSound.HARMONIC_WAVES, SoundIntent.AMBIENT_BODY, 0.22f),
                            c(StageSound.ATMOSPHERIC_VEIL, SoundIntent.AMBIENT_BODY, 0.16f),
                            c(StageSound.CELESTIAL_TEXTURE, SoundIntent.AMBIENT_BODY, 0.18f),
                        ), StageMovement.SPHERICAL_ORBIT, 0.54f, 1.0f),
                        At(5_600L, listOf(
                            c(StageSound.GENTLE_WAVES, SoundIntent.BREAK_DISPERS, 0.24f),
                            c(StageSound.WATER_RIPPLE, SoundIntent.BREAK_DISPERS, 0.20f),
                            c(StageSound.DIFFUSE_CLOUD, SoundIntent.BREAK_DISPERS, 0.16f),
                        ), StageMovement.STONE_IN_WATER, 0.52f, 0.95f),
                    ), st, ctx, voiceAnchor, analysisConfidence, true)
                    if (cues.isNotEmpty()) {
                        setScene("Œil du cyclone", nowMs, nowMs + 9_800L, true)
                        restUntilMs = maxOf(restUntilMs, nowMs + 9_800L + 12_000L)
                    }
                }
                MusicalContext.BUILD, MusicalContext.TRANSITION -> Unit
                else -> {
                    // Stone in calm water: centre drop → expanding ring → propagation around the
                    // listener → orbit → receding → dissolve. Nothing is forced: a refused slot
                    // simply stays silent and the scene keeps its remaining compatible cues.
                    emitSeq(cues, at, listOf(
                        At(0L, listOf(
                            c(StageSound.WATER_DROP, SoundIntent.AMBIENT_DROP, 0.32f),
                            c(StageSound.WATER_PLOP_DEEP, SoundIntent.AMBIENT_DROP, 0.26f),
                            c(StageSound.SPHERICAL_PROPAGATION, SoundIntent.AMBIENT_DROP, 0.16f),
                        ), StageMovement.CENTER_BURST, 0.84f, 0.95f),
                        At(360L, listOf(
                            c(StageSound.CRYSTAL_DROP, SoundIntent.AMBIENT_BODY, 0.30f),
                            c(StageSound.WATER_RIPPLE, SoundIntent.AMBIENT_BODY, 0.24f),
                            c(StageSound.CRYSTAL_NOTES, SoundIntent.AMBIENT_BODY, 0.12f),
                        ), StageMovement.EXPANDING_RING, 0.68f, 1.0f),
                        At(1_100L, listOf(
                            c(StageSound.GENTLE_WAVES, SoundIntent.AMBIENT_BODY, 0.30f),
                            c(StageSound.WATER_RIPPLE, SoundIntent.AMBIENT_BODY, 0.24f),
                            c(StageSound.SPHERICAL_PROPAGATION, SoundIntent.AMBIENT_BODY, 0.22f),
                            c(StageSound.BOWED_STRINGS, SoundIntent.AMBIENT_BODY, 0.12f),
                        ), StageMovement.STONE_IN_WATER, 0.64f, 1.0f),
                        At(3_000L, listOf(
                            c(StageSound.GLASS_RESONANCE, SoundIntent.AMBIENT_BODY, 0.26f),
                            c(StageSound.ORBITAL_RESONANCE, SoundIntent.AMBIENT_BODY, 0.22f),
                            c(StageSound.GLASS_HARP, SoundIntent.AMBIENT_BODY, 0.18f),
                            c(StageSound.SUSPENDED_RESONANCE, SoundIntent.AMBIENT_BODY, 0.16f),
                        ), StageMovement.SPHERICAL_ORBIT, 0.58f, 1.0f),
                        At(4_900L, listOf(
                            c(StageSound.ETHEREAL_BREATH, SoundIntent.AMBIENT_BODY, 0.24f),
                            c(StageSound.AIR_VEIL, SoundIntent.AMBIENT_BODY, 0.20f),
                            c(StageSound.ETHEREAL_HALO, SoundIntent.AMBIENT_BODY, 0.18f),
                            c(StageSound.WIND_LIGHT, SoundIntent.AMBIENT_BODY, 0.14f),
                        ), StageMovement.CIRCULAR_PROPAGATION, 0.52f, 0.95f),
                        At(6_900L, listOf(
                            c(StageSound.MIST, SoundIntent.AMBIENT_BODY, 0.22f),
                            c(StageSound.RAIN_ON_LEAVES, SoundIntent.AMBIENT_BODY, 0.18f),
                            c(StageSound.WIND_IN_LEAVES, SoundIntent.AMBIENT_BODY, 0.18f),
                            c(StageSound.DIFFUSE_CLOUD, SoundIntent.AMBIENT_BODY, 0.20f),
                            c(StageSound.CELESTIAL_TEXTURE, SoundIntent.AMBIENT_BODY, 0.16f),
                        ), StageMovement.RADIAL_DIFFUSION, 0.50f, 0.9f),
                        At(8_600L, listOf(
                            c(StageSound.ETHEREAL_HALO, SoundIntent.AMBIENT_BODY, 0.24f),
                            c(StageSound.DIFFUSE_CLOUD, SoundIntent.AMBIENT_BODY, 0.22f),
                            c(StageSound.CELESTIAL_TEXTURE, SoundIntent.AMBIENT_BODY, 0.18f),
                            c(StageSound.SUSPENDED_RESONANCE, SoundIntent.AMBIENT_BODY, 0.14f),
                        ), StageMovement.SPHERICAL_FADE, 0.42f, 0.85f),
                    ), st, ctx, voiceAnchor, analysisConfidence, true)
                    if (cues.isNotEmpty()) {
                        setScene("Pierre dans l'eau calme", nowMs, nowMs + 12_000L, true)
                        restUntilMs = maxOf(restUntilMs, nowMs + 12_000L + 11_000L)
                    }
                }
            }
        } else {
            if (character == MusicalContext.EPIC || character == MusicalContext.INTENSE) {
                emitSeq(cues, at, listOf(
                    At(0L, listOf(
                        c(StageSound.CINEMATIC_SWELL, SoundIntent.SCENE_OPEN, 0.28f),
                        c(StageSound.BOWED_STRINGS, SoundIntent.SCENE_OPEN, 0.22f),
                        c(StageSound.ATMOSPHERIC_VEIL, SoundIntent.SCENE_OPEN, 0.18f),
                    ), StageMovement.EXPANDING_RING, 0.68f, 0.9f),
                    At(1_600L, listOf(
                        c(StageSound.LOW_PIANO, SoundIntent.AMBIENT_BODY, 0.24f),
                        c(StageSound.DEEP_RESONANCE, SoundIntent.AMBIENT_BODY, 0.22f),
                        c(StageSound.ETHEREAL_PIANO, SoundIntent.AMBIENT_BODY, 0.18f),
                        c(StageSound.BOWED_STRINGS, SoundIntent.AMBIENT_BODY, 0.14f),
                    ), StageMovement.CENTER_BURST, 0.54f, 0.9f),
                    At(3_200L, listOf(
                        c(StageSound.DEEP_RESONANCE, SoundIntent.AMBIENT_BODY, 0.22f),
                        c(StageSound.BOWED_STRINGS, SoundIntent.AMBIENT_BODY, 0.20f),
                        c(StageSound.CINEMATIC_SWELL, SoundIntent.AMBIENT_BODY, 0.18f),
                    ), StageMovement.SURROUND_SWEEP, 0.52f, 0.95f),
                ), st, ctx, voiceAnchor, analysisConfidence, true)
                if (cues.isNotEmpty()) {
                    setScene("Ouverture cinématographique", nowMs, nowMs + 6_200L, true)
                    restUntilMs = maxOf(restUntilMs, nowMs + 6_200L + 11_000L)
                }
            }
            // Calm / neutral / melancholic / break / build: CINEMATIC adds nothing without an event.
        }
    }

    /**
     * Schedules a sequence of cues starting at [baseMs]; returns the number of cues really added.
     * Each slot goes through the contextual selector: a refused slot is skipped and counted
     * (never replaced by a forced sound). Budget, cooldown and contextual refusal all apply.
     */
    private fun emitSeq(
        out: MutableList<StageCueSpec>, baseMs: Long, seq: List<At>, st: AtmosphereStyle,
        ctx: MusicalContextV024, voiceAnchor: Boolean, analysisConfidence: Float, sceneCue: Boolean,
    ): Int {
        var added = 0
        val confScale = 0.80f + 0.20f * analysisConfidence.coerceIn(0f, 1f)
        val styleStrength = when (st) {
            AtmosphereStyle.CINEMATIC -> SpatialStageV024.SPATIAL_CINEMATIC
            AtmosphereStyle.DREAMSCAPE -> SpatialStageV024.SPATIAL_DREAMSCAPE
            else -> SpatialStageV024.SPATIAL_DEFAULT
        }
        for (a in seq) {
            val at = baseMs + a.offsetMs
            if (!budgetAllows(at, st)) continue
            val choice = selector.choose(a.candidates, ctx, at, cooldownUntil)
            // A refusal is recorded and explained even when another candidate is chosen for the slot
            // (e.g. SOFT_BELL refused at phrase end on electronic dense → CINEMATIC_END chosen).
            if (choice.refusalReason.isNotEmpty()) {
                tickRefusals++
                totalRefusals++
                lastRefusalReason = choice.refusalReason
                val key = a.candidates.first().sound.id
                refusedSounds[key] = (refusedSounds[key] ?: 0) + 1
            }
            val s = choice.sound
            if (s == null) continue
            var g = a.gain * confScale
            if (voiceAnchor && s.voiceSensitive) g *= 0.55f
            if (voiceAnchor && s.engine == SoundEngine.PAD) g *= 0.80f
            g = g.coerceIn(0.20f, 1.0f)
            val sg = a.spatial.coerceIn(0f, 1f)
            out += StageCueSpec(at, s, a.movement, g, seedCounter++, sceneCue, sg)
            selector.markUsed(s, at)
            cooldownUntil[s.ordinal] = at + cooldownMs(s)
            cueTimes.addLast(at)
            lastCueAtMs = maxOf(lastCueAtMs, at)
            activeSound = s
            activeMovement = a.movement
            lastCompatibility = choice.compatibility
            lastSoundReason = choice.reason
            lastReqSpatial = sg
            lastSpatialApplied = sg * styleStrength
            added++
        }
        return added
    }

    private fun budgetAllows(atMs: Long, st: AtmosphereStyle): Boolean {
        while (cueTimes.isNotEmpty() && atMs - cueTimes.first() > 20_000L) cueTimes.removeFirst()
        val cap = if (st == AtmosphereStyle.DREAMSCAPE) 14 else 12
        return cueTimes.size < cap
    }

    private fun cooldownMs(s: StageSound): Long = when (s) {
        StageSound.WHOOSH -> 200L
        StageSound.CRYSTAL_DROP, StageSound.WATER_RIPPLE -> 180L
        StageSound.WATER_DROP -> 700L
        StageSound.SUB_DROP -> 1_200L
        StageSound.CINEMATIC_IMPACT -> 2_000L
        StageSound.REVERSE_IMPACT, StageSound.REVERSE_RISE -> 1_200L
        StageSound.SOFT_BELL, StageSound.GLASS_RESONANCE, StageSound.ORBITAL_RESONANCE -> 1_200L
        StageSound.MIST -> 1_000L
        StageSound.ATMOSPHERIC_VEIL, StageSound.CINEMATIC_SWELL, StageSound.BOWED_STRINGS -> 2_500L
        StageSound.RISER, StageSound.HARMONIC_WAVES -> 3_000L
        StageSound.LOW_PIANO, StageSound.ETHEREAL_PIANO -> 1_500L
        StageSound.ETHEREAL_BREATH -> 1_800L
        StageSound.ETHEREAL_NOTES, StageSound.CELESTIAL_TEXTURE, StageSound.DIFFUSE_CLOUD -> 1_500L
        StageSound.SOFT_PERCUSSION -> 1_500L
        StageSound.DIGITAL_SPARKLES, StageSound.SUBTLE_GLITCH -> 1_000L
        StageSound.CIRCULAR_RESONANCE -> 1_500L
        StageSound.PLUCKED_STRING -> 2_000L
        StageSound.GENTLE_WAVES -> 1_600L
        else -> 900L
    }
}

/**
 * Orchestration of the v0.24 layers: event detection (same detector as v0.23) → profile analysis →
 * contextual direction. Control thread only. [update] returns a [StagePlan]; the host (EngineHub /
 * A/B bench) schedules the plan cues and sends them to [SpatialStageV024] on the audio thread with
 * their requested spatial gain.
 */
class CinematicStageSystemV024 {
    val detector = MusicEventDetectorV023()
    val analyzer = MusicProfileAnalyzerV024()
    private val director = CinematicDirectorV024()
    private var wasActive = false
    /** Last detector snapshot (control thread, diagnostics / bench). */
    var lastSnapshot: DetectorSnapshot? = null
        private set
    /** Last profile context computed by [analyzer] (control thread). */
    var lastContext: MusicalContextV024 = MusicalContextV024()
        private set

    fun reset() {
        detector.reset(); analyzer.reset(); director.reset(); wasActive = false; lastSnapshot = null; lastContext = MusicalContextV024()
    }

    fun refusedTotal(): Int = director.refusedTotal()
    fun refusedBySound(): Map<String, Int> = director.refusedBySound()

    /** Called when the stage path is not used (DIRECTOR or ambience off). */
    fun inactive(nowMs: Long, style: AtmosphereStyle, reason: String): StagePlan {
        if (wasActive) {
            detector.reset(); director.reset(); wasActive = false; lastSnapshot = null
        }
        val ctx = analyzer.context
        return director.disabledWithContext(nowMs, style, reason, ctx)
    }

    fun stop(nowMs: Long, style: AtmosphereStyle): StagePlan {
        wasActive = false
        return director.stop(nowMs, style, analyzer.context)
    }

    fun update(
        m: AnalysisMetrics,
        section: String,
        sectionConfidence: Float,
        character: MusicalContext,
        characterConfidence: Float,
        analysisConfidence: Float,
        voiceAnchor: Boolean,
        style: AtmosphereStyle,
        enabled: Boolean,
        nowMs: Long,
    ): StagePlan {
        if (!enabled || style == AtmosphereStyle.DIRECTOR) {
            return inactive(
                nowMs, style,
                if (style == AtmosphereStyle.DIRECTOR) "Style DIRECTOR : chemin de référence v0.22 inchangé (bus d'ambiance discret, aucun cue cinématique)"
                else "SMART Immersive désactivé : aucun ajout rendu",
            )
        }
        wasActive = true
        val snap = detector.update(m, section, sectionConfidence, nowMs)
        lastSnapshot = snap
        analyzer.noteVoiceEvent(snap.event)
        val ctx = if (snap.valid || snap.silence) analyzer.update(m, voiceAnchor, nowMs) else analyzer.context
        lastContext = ctx
        @Suppress("UNUSED_VARIABLE") val cc = characterConfidence
        return director.decide(snap, m, section, character, characterConfidence, analysisConfidence, voiceAnchor, style, nowMs, ctx)
    }
}
