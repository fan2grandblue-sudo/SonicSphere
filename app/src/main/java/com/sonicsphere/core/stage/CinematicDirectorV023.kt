package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.atmosphere.MusicalContext
import com.sonicsphere.core.smart.AnalysisMetrics

/**
 * v0.23 — event-driven staging director ("la musique dicte la mise en scène").
 *
 * Control thread only, deterministic, no clock-driven effect: the director only reacts to the
 * events produced by [MusicEventDetectorV023] and to the musical context, then writes the
 * sound / movement / timing of every cue. It never creates audio itself.
 *
 * Style identities:
 *  - CINEMATIC: film-score gestures (veil + riser on a build, impact + sub-drop + opening at a
 *    drop, mist dispersion on a break, reverse swell on the resume, alternating whoosh crossings
 *    on cuts, bell dissolution at phrase ends). No effect at all in calm passages (rest).
 *  - DREAMSCAPE: evolving "stone in calm water" scenes (centre drop → expanding ring → glass
 *    orbit → depth orbit → radial mist → vanish), glass/bowed/ambient palette, more complex
 *    trajectories, longer tails. Bounded scenes separated by explicit rests.
 *  - DIRECTOR is NOT handled here: EngineHub keeps the unchanged v0.22 reference path.
 */
class CinematicDirectorV023 {
    private data class At(val offsetMs: Long, val sound: StageSound, val movement: StageMovement, val gain: Float)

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

    private val soundCooldownUntil = LongArray(StageSound.entries.size) { Long.MIN_VALUE / 4 }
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

    fun reset() {
        style = null; firstValidAtMs = -1L; lastHandledSerial = 0L
        buildActive = false; buildStartMs = 0L; riserDone = false
        cutFlip = 0; cutSide = 0; seedCounter = 1
        sceneLabel = ""; sceneStartMs = 0L; sceneEndsMs = 0L; sceneIsAmbient = false
        restUntilMs = 0L; restLabel = ""
        lastCueAtMs = Long.MIN_VALUE / 4; lastDropAtMs = Long.MIN_VALUE / 4; lastEventAtMs = Long.MIN_VALUE / 4
        lastEventSerialHandled = 0L
        lastTransitionCueAtMs = Long.MIN_VALUE / 4; lastAccentCueAtMs = Long.MIN_VALUE / 4
        soundCooldownUntil.fill(Long.MIN_VALUE / 4)
        cueTimes.clear()
        activeSound = null; activeMovement = null
        lastSceneEndedAtMs = Long.MIN_VALUE / 4
        diagEvent = StageEvent.NONE; diagEventConf = 0f; diagEventAtMs = 0L; diagEventLatency = -1; diagEventReason = ""
    }

    fun disabled(nowMs: Long, style: AtmosphereStyle, reason: String): StagePlan = StagePlan(
        timestampMs = nowMs, style = style, enabled = false, noOp = true,
        scene = "", rest = false, reason = reason, character = "",
    )

    fun stop(nowMs: Long, planStyle: AtmosphereStyle): StagePlan {
        reset()
        style = planStyle
        return StagePlan(
            timestampMs = nowMs, style = planStyle, enabled = true, noOp = true, scene = "",
            rest = false, reason = "Arrêt du moteur de mise en scène : aucun ajout, le morceau reste intact",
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
    ): StagePlan {
        if (style != newStyle) {
            // Style change: drop the current scene so the new identity starts its own gesture.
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
            )
        }
        if (firstValidAtMs < 0L) firstValidAtMs = nowMs

        // -------- observation window: let the song establish before any scene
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
                    emitSeq(cues, at, listOf(At(0L, StageSound.HARMONIC_WAVES, StageMovement.HELIX, 0.60f)), st, voiceAnchor, analysisConfidence, true)
                } else {
                    emitSeq(cues, at, listOf(At(0L, StageSound.RISER, StageMovement.ASCENDING, 0.72f)), st, voiceAnchor, analysisConfidence, true)
                }
                if (ok > 0) {
                    sceneLabel = if (st == AtmosphereStyle.DREAMSCAPE) "Montée onirique : spirale" else "Montée : souffle ascendant"
                    sceneStartMs = nowMs; sceneEndsMs = nowMs + 5_200L; sceneIsAmbient = false
                    riserDone = true
                }
            }
        }

        // -------- react to the new event
        if (!eventIsNew && handledEvent == null && !observing) {
            // Nothing new: ambient scenes may start when the director is free and rested.
            // DREAMSCAPE opens with an explicit rest: no ambient scene before 3 s of valid observation.
            val free = sceneLabel.isEmpty() && nowMs >= restUntilMs && nowMs - lastEventAtMs >= 1_600L &&
                nowMs - lastCueAtMs >= 1_200L && !snap.rising && nowMs - firstValidAtMs >= 3_000L
            if (free) maybeStartAmbientScene(cues, st, character, characterConfidence, analysisConfidence, voiceAnchor, nowMs)
        }

        if (eventIsNew) {
            // Active musical contexts only: calm / melancholic / neutral / break passages stay untouched (artistic rest).
            val activeContext = character == MusicalContext.EPIC || character == MusicalContext.INTENSE ||
                character == MusicalContext.BUILD || character == MusicalContext.TRANSITION
            when (snap.event) {
                StageEvent.DROP -> {
                    if (nowMs - lastDropAtMs >= 1_500L) {
                        val at = nowMs
                        if (st == AtmosphereStyle.DREAMSCAPE) {
                            emitSeq(cues, at, listOf(
                                At(0L, StageSound.WATER_DROP, StageMovement.CENTER_BURST, 0.92f),
                                At(330L, StageSound.CRYSTAL_DROP, StageMovement.EXPANDING_RING, 0.78f),
                                At(1_250L, StageSound.ETHEREAL_NOTES, StageMovement.SPIRAL_OUT, 0.64f),
                                At(3_300L, StageSound.MIST, StageMovement.RADIAL_DIFFUSION, 0.52f),
                            ), st, voiceAnchor, analysisConfidence, true)
                            setScene("Drop : pierre dans l'eau", nowMs, nowMs + 8_200L, false)
                            restUntilMs = maxOf(restUntilMs, nowMs + 8_200L + 13_000L); lastSceneEndedAtMs = nowMs + 8_200L
                        } else {
                            emitSeq(cues, at, listOf(
                                At(0L, StageSound.CINEMATIC_IMPACT, StageMovement.CENTER_BURST, 0.95f),
                                At(40L, StageSound.SUB_DROP, StageMovement.SPHERICAL_FADE, 0.82f),
                                At(130L, StageSound.ATMOSPHERIC_VEIL, StageMovement.EXPANDING_RING, 0.62f),
                            ), st, voiceAnchor, analysisConfidence, true)
                            setScene("Impact cinématique : expansion", nowMs, nowMs + 7_500L, false)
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
                            At(0L, StageSound.WATER_DROP, StageMovement.SPHERICAL_FADE, 0.70f),
                            At(300L, StageSound.ETHEREAL_BREATH, StageMovement.RADIAL_DIFFUSION, 0.62f),
                            At(950L, StageSound.MIST, StageMovement.SPHERICAL_FADE, 0.55f),
                        ), st, voiceAnchor, analysisConfidence, true)
                        setScene("Dispersion onirique (break)", nowMs, nowMs + 5_400L, false)
                    } else {
                        emitSeq(cues, at, listOf(
                            At(0L, StageSound.MIST, StageMovement.RADIAL_DIFFUSION, 0.78f),
                            At(280L, StageSound.GLASS_RESONANCE, StageMovement.RECEDING_ECHO, 0.52f),
                        ), st, voiceAnchor, analysisConfidence, true)
                        setScene("Respiration : dispersion (break)", nowMs, nowMs + 4_600L, false)
                    }
                    restUntilMs = 0L
                    buildActive = false; riserDone = false
                }
                StageEvent.RESUME -> {
                    val at = nowMs
                    if (st == AtmosphereStyle.DREAMSCAPE) {
                        emitSeq(cues, at, listOf(
                            At(0L, StageSound.CRYSTAL_DROP, StageMovement.FAR_TO_NEAR, 0.78f),
                            At(220L, StageSound.GLASS_RESONANCE, StageMovement.SPHERICAL_WAVE, 0.68f),
                            At(900L, StageSound.ETHEREAL_BREATH, StageMovement.SPIRAL_IN, 0.54f),
                        ), st, voiceAnchor, analysisConfidence, true)
                        setScene("Retour de l'eau (reprise)", nowMs, nowMs + 5_200L, false)
                        restUntilMs = maxOf(restUntilMs, nowMs + 5_200L + 11_000L); lastSceneEndedAtMs = nowMs + 5_200L
                    } else {
                        emitSeq(cues, at, listOf(
                            At(0L, StageSound.REVERSE_RISE, StageMovement.FAR_TO_NEAR, 0.80f),
                            At(140L, StageSound.CINEMATIC_SWELL, StageMovement.EXPANDING_RING, 0.62f),
                        ), st, voiceAnchor, analysisConfidence, true)
                        setScene("Retour : convergence (reprise)", nowMs, nowMs + 4_400L, false)
                        restUntilMs = maxOf(restUntilMs, nowMs + 4_400L + 10_000L); lastSceneEndedAtMs = nowMs + 4_400L
                    }
                }
                StageEvent.CUT -> {
                    cutFlip++
                    val at = nowMs
                    if (st == AtmosphereStyle.DREAMSCAPE) {
                        val mv = if (cutFlip % 2 == 1) StageMovement.PASSING_SPHERE else StageMovement.DOUBLE_ORBIT
                        if (cutFlip % 3 == 0) {
                            emitSeq(cues, at, listOf(At(0L, StageSound.DIGITAL_SPARKLES, StageMovement.CROSS_ORBIT, 0.52f)), st, voiceAnchor, analysisConfidence, true)
                            setScene("Traversée cristalline (cut)", nowMs, nowMs + 1_500L, false)
                        } else {
                            emitSeq(cues, at, listOf(At(0L, StageSound.CRYSTAL_DROP, mv, 0.72f)), st, voiceAnchor, analysisConfidence, true)
                            setScene("Traversée cristalline (cut)", nowMs, nowMs + 1_300L, false)
                        }
                    } else {
                        if (cutFlip % 4 == 0) {
                            emitSeq(cues, at, listOf(At(0L, StageSound.REVERSE_IMPACT, StageMovement.SPHERICAL_ORBIT, 0.66f)), st, voiceAnchor, analysisConfidence, true)
                        } else {
                            // Lateral crossings strictly alternate L->R / R->L, even when a reverse impact interrupts the series
                            // (the side only advances when the crossing is really scheduled).
                            val mv = if (cutSide % 2 == 0) StageMovement.LEFT_TO_RIGHT else StageMovement.RIGHT_TO_LEFT
                            if (emitSeq(cues, at, listOf(At(0L, StageSound.WHOOSH, mv, 0.78f)), st, voiceAnchor, analysisConfidence, true) > 0) cutSide++
                        }
                        setScene("Traversée rapide (cut)", nowMs, nowMs + 1_000L, false)
                    }
                    restUntilMs = 0L
                }
                StageEvent.RISE -> {
                    buildActive = true; buildStartMs = snap.risingStartMs.coerceAtLeast(nowMs - snap.risingForMs); riserDone = false
                    val at = nowMs
                    if (st == AtmosphereStyle.DREAMSCAPE) {
                        emitSeq(cues, at, listOf(At(0L, StageSound.BOWED_STRINGS, StageMovement.SPIRAL_IN, 0.62f)), st, voiceAnchor, analysisConfidence, true)
                        setScene("Montée intérieure (build)", nowMs, nowMs + 6_000L, false)
                    } else {
                        emitSeq(cues, at, listOf(At(0L, StageSound.ATMOSPHERIC_VEIL, StageMovement.SPIRAL_OUT, 0.60f)), st, voiceAnchor, analysisConfidence, true)
                        setScene("Montée : voile et expansion (build)", nowMs, nowMs + 6_000L, false)
                    }
                    restUntilMs = 0L
                }
                StageEvent.PHRASE_END -> {
                    // Phrase-end dissolution is staged in active passages only; a calm passage rests.
                    if (activeContext) {
                    val at = nowMs
                    if (st == AtmosphereStyle.DREAMSCAPE) {
                        emitSeq(cues, at, listOf(At(0L, StageSound.GLASS_RESONANCE, StageMovement.RECEDING_ECHO, 0.66f)), st, voiceAnchor, analysisConfidence, true)
                        setScene("Résolution de phrase : verre qui s'éloigne", nowMs, nowMs + 4_200L, false)
                        restUntilMs = maxOf(restUntilMs, nowMs + 4_200L + 9_000L); lastSceneEndedAtMs = nowMs + 4_200L
                    } else {
                        emitSeq(cues, at, listOf(At(0L, StageSound.SOFT_BELL, StageMovement.RECEDING_ECHO, 0.70f)), st, voiceAnchor, analysisConfidence, true)
                        setScene("Résolution de phrase : cloche qui se dissout", nowMs, nowMs + 3_600L, false)
                        restUntilMs = maxOf(restUntilMs, nowMs + 3_600L + 8_000L); lastSceneEndedAtMs = nowMs + 3_600L
                    }
                    }
                }
                StageEvent.TRANSITION -> {
                    if (nowMs - lastTransitionCueAtMs >= 6_000L && sceneLabel.isEmpty()) {
                        val at = nowMs
                        if (st == AtmosphereStyle.DREAMSCAPE) {
                            emitSeq(cues, at, listOf(At(0L, StageSound.PLUCKED_STRING, StageMovement.WAVE_SPIRAL, 0.55f)), st, voiceAnchor, analysisConfidence, true)
                            setScene("Transition : corde qui tourne", nowMs, nowMs + 3_000L, false)
                        } else {
                            emitSeq(cues, at, listOf(At(0L, StageSound.LOW_PIANO, StageMovement.NEAR_TO_FAR, 0.52f)), st, voiceAnchor, analysisConfidence, true)
                            setScene("Transition : piano qui s'éloigne", nowMs, nowMs + 4_600L, false)
                        }
                        lastTransitionCueAtMs = nowMs
                    }
                }
                StageEvent.ACCENT -> {
                    if (activeContext && nowMs - lastAccentCueAtMs >= 3_000L && sceneLabel.isEmpty() && nowMs >= restUntilMs) {
                        val at = nowMs
                        val ok = if (st == AtmosphereStyle.DREAMSCAPE) {
                            emitSeq(cues, at, listOf(At(0L, StageSound.CIRCULAR_RESONANCE, StageMovement.EXPANDING_RING, 0.44f)), st, voiceAnchor, analysisConfidence, false)
                        } else {
                            emitSeq(cues, at, listOf(At(0L, StageSound.SOFT_PERCUSSION, StageMovement.PASSING_SPHERE, 0.46f)), st, voiceAnchor, analysisConfidence, false)
                        }
                        if (ok > 0) lastAccentCueAtMs = nowMs
                    }
                }
                StageEvent.VOICE_IN, StageEvent.VOICE_OUT, StageEvent.WIDTH_CHANGE -> {
                    // Information only: the voice protection is applied to every cue gain below.
                }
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
                append(" → ").append(cues.size).append(cues.size.takeIf { it > 1 }?.let { " cues" } ?: " cue")
                append(" programmée").append(if (cues.size > 1) "s" else "").append(" : ")
                append(cues.joinToString(", ") { it.sound.label + " / " + it.movement.label })
            }
            inScene -> "Scène « $sceneLabel » en cours : " +
                (activeSound?.let { "dernier son ${it.label.lowercase()}" } ?: "texte") + " · " +
                (activeMovement?.let { "mouvement ${it.label}" } ?: "aucun mouvement")
            resting -> "Repos artistique : aucun ajout pendant encore ${(remainingRest + 999) / 1000} s — le morceau reste seul (silence choisi)"
            observing -> "Observation initiale : le morceau s'installe, aucune intervention"
            else -> "Aucun événement musical à mettre en scène : NO_OP, le morceau reste intact"
        }
        val plan = StagePlan(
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
        )
        return plan
    }

    // ------------------------------------------------------------------ helpers

    private fun voiceBudget(st: AtmosphereStyle): Int = if (st == AtmosphereStyle.DREAMSCAPE) 3 else 2

    private fun restAfterSceneMs(st: AtmosphereStyle): Long = if (st == AtmosphereStyle.DREAMSCAPE) 11_000L else 10_000L

    private fun setScene(label: String, startMs: Long, endMs: Long, ambient: Boolean) {
        sceneLabel = label; sceneStartMs = startMs; sceneEndsMs = endMs; sceneIsAmbient = ambient
    }

    private fun maybeStartAmbientScene(
        cues: MutableList<StageCueSpec>, st: AtmosphereStyle, character: MusicalContext,
        characterConf: Float, analysisConfidence: Float, voiceAnchor: Boolean, nowMs: Long,
    ) {
        if (nowMs - lastSceneEndedAtMs < 0L) return
        val at = nowMs
        if (st == AtmosphereStyle.DREAMSCAPE) {
            when (character) {
                MusicalContext.EPIC, MusicalContext.INTENSE -> {
                    val ok = emitSeq(cues, at, listOf(
                        At(0L, StageSound.LOW_PIANO, StageMovement.CENTER_BURST, 0.78f),
                        At(450L, StageSound.BOWED_STRINGS, StageMovement.SPIRAL_IN, 0.64f),
                        At(2_100L, StageSound.GLASS_RESONANCE, StageMovement.DOUBLE_ORBIT, 0.58f),
                        At(4_300L, StageSound.HARMONIC_WAVES, StageMovement.SPHERICAL_ORBIT, 0.50f),
                    ), st, voiceAnchor, analysisConfidence, true)
                    if (ok > 0) {
                        setScene("Œil du cyclone", nowMs, nowMs + 9_500L, true)
                        restUntilMs = maxOf(restUntilMs, nowMs + 9_500L + 12_000L)
                    }
                }
                MusicalContext.BUILD, MusicalContext.TRANSITION -> Unit
                else -> {
                    val ok = emitSeq(cues, at, listOf(
                        At(0L, StageSound.WATER_DROP, StageMovement.CENTER_BURST, 0.80f),
                        At(380L, StageSound.CRYSTAL_DROP, StageMovement.EXPANDING_RING, 0.66f),
                        At(1_250L, StageSound.GLASS_RESONANCE, StageMovement.SPIRAL_OUT, 0.62f),
                        At(2_900L, StageSound.ETHEREAL_BREATH, StageMovement.DEPTH_ORBIT, 0.56f),
                    ), st, voiceAnchor, analysisConfidence, true)
                    if (ok > 0) {
                        setScene("Pierre dans l'eau calme", nowMs, nowMs + 8_600L, true)
                        restUntilMs = maxOf(restUntilMs, nowMs + 8_600L + 11_000L)
                    }
                }
            }
        } else {
            if (character == MusicalContext.EPIC || character == MusicalContext.INTENSE) {
                val ok = emitSeq(cues, at, listOf(
                    At(0L, StageSound.CINEMATIC_SWELL, StageMovement.EXPANDING_RING, 0.68f),
                    At(1_600L, StageSound.LOW_PIANO, StageMovement.CENTER_BURST, 0.52f),
                ), st, voiceAnchor, analysisConfidence, true)
                if (ok > 0) {
                    setScene("Ouverture cinématographique", nowMs, nowMs + 6_000L, true)
                    restUntilMs = maxOf(restUntilMs, nowMs + 6_000L + 11_000L)
                }
            }
            // Calm / neutral / melancholic / break / build: CINEMATIC adds nothing without an event.
        }
    }

    /**
     * Schedules a sequence of cues starting at [baseMs]; returns the number of cues really added
     * (budget and per-sound cooldown rules may drop some). Updates diagnostics sound/movement.
     */
    private fun emitSeq(
        out: MutableList<StageCueSpec>, baseMs: Long, seq: List<At>, st: AtmosphereStyle,
        voiceAnchor: Boolean, analysisConfidence: Float, sceneCue: Boolean,
    ): Int {
        var added = 0
        val confScale = 0.80f + 0.20f * analysisConfidence.coerceIn(0f, 1f)
        for (a in seq) {
            val at = baseMs + a.offsetMs
            if (at < soundCooldownUntil[a.sound.ordinal]) continue
            if (!budgetAllows(at, st)) continue
            var g = a.gain * confScale
            if (voiceAnchor && a.sound.voiceSensitive) g *= 0.55f
            if (voiceAnchor && a.sound.engine == SoundEngine.PAD) g *= 0.80f
            g = g.coerceIn(0.20f, 1.0f)
            out += StageCueSpec(at, a.sound, a.movement, g, seedCounter++, sceneCue)
            soundCooldownUntil[a.sound.ordinal] = at + cooldownMs(a.sound)
            cueTimes.addLast(at)
            lastCueAtMs = maxOf(lastCueAtMs, at)
            activeSound = a.sound
            activeMovement = a.movement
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
        StageSound.CRYSTAL_DROP -> 180L
        StageSound.WATER_DROP -> 700L
        StageSound.SUB_DROP -> 1_200L
        StageSound.CINEMATIC_IMPACT -> 2_000L
        StageSound.REVERSE_IMPACT -> 1_200L
        StageSound.REVERSE_RISE -> 1_200L
        StageSound.SOFT_BELL, StageSound.GLASS_RESONANCE -> 1_200L
        StageSound.MIST -> 1_000L
        StageSound.ATMOSPHERIC_VEIL, StageSound.CINEMATIC_SWELL, StageSound.BOWED_STRINGS -> 2_500L
        StageSound.RISER, StageSound.HARMONIC_WAVES -> 3_000L
        StageSound.LOW_PIANO -> 1_500L
        StageSound.ETHEREAL_BREATH -> 1_800L
        StageSound.ETHEREAL_NOTES -> 1_500L
        StageSound.SOFT_PERCUSSION -> 1_500L
        StageSound.DIGITAL_SPARKLES -> 1_000L
        StageSound.CIRCULAR_RESONANCE -> 1_500L
        StageSound.PLUCKED_STRING -> 2_000L
        else -> 900L
    }

    /** Number of cues proposed so far in the rolling 20 s window (diagnostics/tests). */
    fun cuesInWindow(): Int = cueTimes.size
}

/**
 * Orchestration of the v0.23 layers: event detection → event-driven direction. Control thread
 * only. [update] returns a [StagePlan]; the host (EngineHub / A/B bench) schedules the plan cues
 * with the same tiny queue and sends them to [SpatialStageV023] on the audio thread.
 */
class CinematicStageSystem {
    val detector = MusicEventDetectorV023()
    private val director = CinematicDirectorV023()
    private var wasActive = false
    /** Last detector snapshot (control thread, diagnostics / bench). */
    var lastSnapshot: DetectorSnapshot? = null
        private set

    fun reset() {
        detector.reset(); director.reset(); wasActive = false
    }

    /** Called when the stage path is not used (DIRECTOR or ambience off). */
    fun inactive(nowMs: Long, style: AtmosphereStyle, reason: String): StagePlan {
        if (wasActive) {
            // Leaving the stage path: drop the history so a later activation cannot replay old events.
            detector.reset(); director.reset(); wasActive = false; lastSnapshot = null
        }
        return director.disabled(nowMs, style, reason)
    }

    fun stop(nowMs: Long, style: AtmosphereStyle): StagePlan {
        wasActive = false
        return director.stop(nowMs, style)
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
        @Suppress("UNUSED_VARIABLE") val cc = characterConfidence
        return director.decide(snap, m, section, character, characterConfidence, analysisConfidence, voiceAnchor, style, nowMs)
    }
}
