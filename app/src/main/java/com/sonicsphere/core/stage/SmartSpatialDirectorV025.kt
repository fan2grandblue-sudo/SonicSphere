package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.smart.AnalysisMetrics
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * v0.25 — immutable directive produced by [SmartSpatialDirectorV025] on the control thread and
 * applied to the music by [MusicSpatialStageV025] on the audio thread. No added sound: every
 * field describes a transformation of the music signal itself.
 */
data class SpatialDirectiveV025(
    val style: AtmosphereStyle = AtmosphereStyle.DIRECTOR,
    /** True when the music spatial stage must run (SMART Immersive active and signal usable). */
    val active: Boolean = false,
    /** Signed stereo width: -1 narrows, 0 neutral, +1 widens (side above 180 Hz only). */
    val width: Float = 0f,
    /** Simulated depth 0..1: early reflections, air absorption, distance, shared reverb. */
    val depth: Float = 0f,
    /** Lateral focus -1..+1 (equal-power pan of the above-bass part or of the high band, +-4.5 dB max). */
    val focusX: Float = 0f,
    /** True when the focus is applied to the high band only (> 2.5 kHz, Focus Engine level 2). */
    val focusBand: Boolean = false,
    /** Spherical opening 0..1 (extra high-band width + reflections + reverb). */
    val spherical: Float = 0f,
    /** Bass Intelligence gain in dB (-1.5..+1.5), applied to the band < 180 Hz (mid only). */
    val bassGainDb: Float = 0f,
    /** Shared reverb wet amount 0..0.16. */
    val reverb: Float = 0f,
    /** Vocal protection flag (stage enforces the same limits even if the director misses one). */
    val protectVoice: Boolean = false,
    /** Bit mask of the components that must be applied (A/B bench: global only, focus only, bass only). */
    val components: Int = COMPONENT_ALL,
    /** True when the stage must stay / return to a neutral (transparent) treatment. */
    val neutral: Boolean = false,
    /** True when the guardian veto (hard violation, or 3 soft ticks) forced the neutral treatment. */
    val guardianVeto: Boolean = false,
    /** Soft guardian flags (GUARD_FOCUS / GUARD_WIDTH / GUARD_BASS). */
    val guardianFlags: Int = 0,
    // ---- diagnostics (never read by the audio thread except the fields above)
    val focusElement: FocusElement = FocusElement.NONE,
    val focusLevel: Int = 1,
    val focusConfidence: Float = 0f,
    val focusReason: String = "",
    val bassReason: String = "",
    val bassHeavy: Boolean = false,
    val moment: String = "",
    val momentConfidence: Float = 0f,
    val section: String = "",
    val event: StageEvent = StageEvent.NONE,
    val eventConfidence: Float = 0f,
    val movement: String = "",
    val reason: String = "",
    val profile: String = "",
    val profileConfidence: Float = 0f,
    val guardianChecks: String = "",
    val truePeakDb: Float = -120f,
    val timestampMs: Long = 0L,
) {
    companion object {
        const val COMPONENT_GLOBAL = 1
        const val COMPONENT_FOCUS = 2
        const val COMPONENT_BASS = 4
        const val COMPONENT_ALL = 7
        const val GUARD_FOCUS = 1
        const val GUARD_WIDTH = 2
        const val GUARD_BASS = 4
    }

    /** Keeps only [componentMask] components (A/B bench: spatialisation globale seule, focus, basses). */
    fun only(componentMask: Int): SpatialDirectiveV025 = copy(components = components and componentMask)
}

/** Musical moment estimated from the detector events, the sections and the music context. */
enum class SpatialMomentV025(val label: String) {
    CALM("Passage calme / silence"),
    INTRO("Introduction"),
    VERSE("Couplet"),
    BUILD("Montée"),
    DROP("Drop / climax"),
    CHORUS("Refrain"),
    BREAK("Break"),
    RESUME("Reprise"),
    INSTRUMENTAL("Passage instrumental"),
    PHRASE_END("Fin de phrase"),
    TRANSITION("Transition"),
    UNKNOWN("Indéterminé"),
}

/**
 * v0.25 — artistic director of the three SMART identities (control thread only, deterministic).
 *
 * It reuses the existing pieces (MusicEventDetectorV023 events, MusicProfileAnalyzerV024 context,
 * SectionType sections, FocusEngineV025, BassIntelligenceV025, AudioQualityGuardianV025) and
 * outputs a [SpatialDirectiveV025] for the music spatial stage. It NEVER triggers a sound, a cue,
 * a bell, a drop or a texture: CINEMATIC's "spatial impact" is an expansion of the music itself.
 *
 * Strategies:
 *  - DIRECTOR: restrained — width adapted to the passage (+0.14 refrain / instrumental when the
 *    mix is not already wide, -0.10 calm, 0 under voice), depth <= 0.10, reverb <= 0.03, focus
 *    always 0 (no artificial motion), bass +-0.4 dB max;
 *  - CINEMATIC: spatial expansion — progressive build, open chorus, concentrated break, impact on
 *    drop (expansion + depth + brief focus, no added sound), slow depth breathing driven by the
 *    music activity (not by a timer when quiet), voice kept centred while instruments spread;
 *  - DREAMSCAPE: evolving focus — Spherical Focus (centre -> sphere -> sides -> depth -> centre),
 *    Focus Rotation, Instrument Journey (level 2: band > 2.5 kHz only, honest limit), Perspective
 *    Shifting, Organic Motion (phase advanced by musical activity, direction reversed on cuts,
 *    amplitude modulated by energy / brightness; frozen in calm / unknown / low confidence).
 *
 * Prudence: an observation window (1.2 s) and a confidence gate scale every effect toward neutral
 * when the moment confidence is low. The guardian can veto everything (neutral fallback).
 */
class SmartSpatialDirectorV025(private val sampleRate: Int = 48000) {
    companion object {
        const val OBSERVATION_MS = 1_200L
        const val DROP_TAU_S = 2.4f
        const val BREAK_TAU_S = 1.4f
        const val PHRASE_TAU_S = 1.6f
        const val RESUME_TAU_S = 1.6f
        const val DREAM_RATE_HZ = 0.055f
        const val CINE_DEPTH_RATE_HZ = 0.045f
        const val DIRECTOR_MAX_WIDTH = 0.16f
        const val DIRECTOR_MAX_DEPTH = 0.10f
        const val DIRECTOR_MAX_SPHERICAL = 0.08f
        const val DIRECTOR_MAX_REVERB = 0.03f
        const val CINE_MAX_FOCUS = 0.22f
        const val DREAM_MAX_FOCUS = 0.62f
        const val VOICE_FOCUS_SCALE = 0.35f
        private const val TWO_PI = (2.0 * PI).toFloat()
    }

    val focusEngine = FocusEngineV025()
    val bass = BassIntelligenceV025()
    val guardian = AudioQualityGuardianV025(sampleRate)

    private var style: AtmosphereStyle? = null
    private var firstValidAtMs = -1L
    private var lastMs = -1L
    private var lastEventSerial = 0L
    private var dropAtMs = -1L
    private var breakAtMs = -1L
    private var resumeAtMs = -1L
    private var phraseAtMs = -1L
    private var cutDir = 1f
    private var dropDir = 1f
    private var dreamPhase = 0f
    private var dreamDir = 1f
    private var cinePhase = 0f
    private var buildState = 0f
    private val seedPhase = 0.37f
    // Output slew limiter (per 50 ms tick): requests change progressively, the stage smooths further.
    private var sw = 0f
    private var sd = 0f
    private var sfx = 0f
    private var ssph = 0f
    private var srev = 0f
    private var sbass = 0f

    var lastDirective: SpatialDirectiveV025 = SpatialDirectiveV025()
        private set

    fun reset() {
        style = null; firstValidAtMs = -1L; lastMs = -1L; lastEventSerial = 0L
        dropAtMs = -1L; breakAtMs = -1L; resumeAtMs = -1L; phraseAtMs = -1L
        cutDir = 1f; dropDir = 1f; dreamPhase = 0f; dreamDir = 1f; cinePhase = 0f; buildState = 0f
        sw = 0f; sd = 0f; sfx = 0f; ssph = 0f; srev = 0f; sbass = 0f
        focusEngine.reset(); bass.reset(); guardian.reset()
        lastDirective = SpatialDirectiveV025()
    }

    fun stop(nowMs: Long, st: AtmosphereStyle, reason: String): SpatialDirectiveV025 {
        reset()
        style = st
        val d = SpatialDirectiveV025(
            style = st, active = false, neutral = true, reason = reason, moment = SpatialMomentV025.CALM.name,
            timestampMs = nowMs,
        )
        lastDirective = d
        return d
    }

    @Suppress("LongMethod", "CyclomaticComplexMethod")
    fun update(
        snap: DetectorSnapshot,
        m: AnalysisMetrics,
        ctx: MusicalContextV024,
        voiceAnchor: Boolean,
        section: String,
        st: AtmosphereStyle,
        telemetry: StageTelemetryV025?,
        nowMs: Long,
    ): SpatialDirectiveV025 {
        if (style != st) {
            val keepFirst = firstValidAtMs
            val keepSerial = lastEventSerial
            reset()
            firstValidAtMs = keepFirst
            lastEventSerial = keepSerial
            style = st
        }
        val dtMs = if (lastMs >= 0L && nowMs > lastMs) min(nowMs - lastMs, 250L) else 0L
        lastMs = nowMs

        val focus = focusEngine.update(m, ctx, voiceAnchor, nowMs)
        val ba = bass.update(m, ctx, nowMs)
        val rep = guardian.evaluate(telemetry, nowMs)

        // -------- events -> envelopes / direction (never a timer: every reaction is caused by music)
        var handledEvent: StageEvent? = null
        if (snap.eventSerial > 0L && snap.eventSerial != lastEventSerial && snap.event != StageEvent.NONE) {
            lastEventSerial = snap.eventSerial
            handledEvent = snap.event
            when (snap.event) {
                StageEvent.DROP -> { dropAtMs = nowMs; dropDir = if (cutDir >= 0f) 1f else -1f }
                StageEvent.BREAK -> breakAtMs = nowMs
                StageEvent.RESUME -> resumeAtMs = nowMs
                StageEvent.PHRASE_END -> phraseAtMs = nowMs
                StageEvent.CUT, StageEvent.TRANSITION -> cutDir = -cutDir
                else -> Unit
            }
        }
        fun env(atMs: Long, tau: Float): Float =
            if (atMs < 0L) 0f else exp(-((nowMs - atMs).coerceAtLeast(0L) / 1000f) / tau).coerceIn(0f, 1f)
        val dropEnv = env(dropAtMs, DROP_TAU_S)
        val breakEnv = env(breakAtMs, BREAK_TAU_S)
        val resumeEnv = env(resumeAtMs, RESUME_TAU_S)
        val phraseEnv = env(phraseAtMs, PHRASE_TAU_S)

        val buildTarget = if (snap.valid && snap.rising) (0.35f + 0.65f * (snap.risingForMs / 4000f).coerceIn(0f, 1f)) else 0f
        val kBuild = 1f - exp(-dtMs / 900f)
        buildState += (buildTarget - buildState) * kBuild
        if (handledEvent == StageEvent.DROP) buildState *= 0.25f

        val valid = snap.valid && m.valid
        val silence = !valid && (snap.silence || m.silenceMs >= 1500L || m.rmsDb < -55f)
        val energy = ((m.rmsDb + 42f) / 32f).coerceIn(0f, 1f)
        if (valid && firstValidAtMs < 0L) firstValidAtMs = nowMs
        val observing = valid && (firstValidAtMs < 0L || nowMs - firstValidAtMs < OBSERVATION_MS)

        // -------- structure moment (prudent: low confidence never forces an effect)
        var moment = SpatialMomentV025.UNKNOWN
        var momConf = 0.30f
        if (!valid) {
            moment = SpatialMomentV025.CALM
            momConf = if (silence) 0.80f else 0.45f
        } else if (snap.inBreak) {
            moment = SpatialMomentV025.BREAK
            momConf = if (snap.breakForMs >= 1_200L) 0.80f else 0.62f
        } else if (dropEnv > 0.50f) {
            moment = SpatialMomentV025.DROP
            momConf = 0.80f
        } else if (snap.rising || buildState > 0.30f) {
            moment = SpatialMomentV025.BUILD
            momConf = (0.55f + 0.35f * buildState).coerceIn(0f, 0.95f)
        } else if (ctx.calm && energy < 0.48f) {
            moment = SpatialMomentV025.CALM
            momConf = 0.64f
        } else if (section.equals("CHORUS", true) || section.equals("CLIMAX", true)) {
            moment = SpatialMomentV025.CHORUS
            momConf = 0.60f + 0.20f * energy
        } else if (breakEnv > 0.60f) {
            moment = SpatialMomentV025.BREAK
            momConf = 0.58f
        } else if (resumeEnv > 0.50f) {
            moment = SpatialMomentV025.RESUME
            momConf = 0.62f
        } else if (!ctx.voice && energy >= 0.38f) {
            moment = SpatialMomentV025.INSTRUMENTAL
            momConf = 0.50f + 0.18f * energy
        } else if (section.equals("INTRO", true) && firstValidAtMs >= 0L && nowMs - firstValidAtMs < 12_000L) {
            moment = SpatialMomentV025.INTRO
            momConf = 0.50f
        } else if (section.equals("VERSE", true)) {
            moment = SpatialMomentV025.VERSE
            momConf = 0.50f
        } else if (section.equals("BUILD", true)) {
            moment = SpatialMomentV025.BUILD
            momConf = 0.55f + 0.20f * energy
        } else if (section.equals("BREAK", true)) {
            moment = SpatialMomentV025.BREAK
            momConf = 0.50f
        } else if (phraseEnv > 0.40f) {
            moment = SpatialMomentV025.PHRASE_END
            momConf = 0.52f
        } else if (energy >= 0.45f) {
            moment = SpatialMomentV025.CHORUS
            momConf = 0.45f
        }

        val voiceProtect = ctx.voice || voiceAnchor || m.voiceScore >= 0.62f
        val instrumental = !voiceProtect
        val gate = ((momConf - 0.32f) / 0.28f).coerceIn(0f, 1f) *
            if (observing) ((nowMs - firstValidAtMs).toFloat() / OBSERVATION_MS).coerceIn(0f, 1f) else 1f

        if (silence) {
            val d = SpatialDirectiveV025(
                style = st, active = true, neutral = true, protectVoice = voiceProtect,
                focusElement = focus.primary, focusLevel = focus.level, focusConfidence = focus.confidence,
                focusReason = focus.reason, bassReason = ba.reason, bassHeavy = ba.heavy,
                moment = moment.name, momentConfidence = momConf, section = section,
                event = if (snap.event == StageEvent.NONE) StageEvent.SILENCE else snap.event,
                eventConfidence = snap.eventConfidence, movement = "Aucun mouvement (silence / pause)",
                reason = "Silence ou pause : aucun traitement spatial, la musique reste telle quelle",
                profile = ctx.profile.label, profileConfidence = ctx.confidence,
                guardianChecks = rep.checks, truePeakDb = rep.truePeakDb, timestampMs = nowMs,
            )
            lastDirective = d
            return d
        }

        // -------- motion phases (advanced by musical activity, frozen when calm / unknown)
        val dreamActivity = when (moment) {
            SpatialMomentV025.CHORUS, SpatialMomentV025.INSTRUMENTAL -> 1.0f
            SpatialMomentV025.BUILD, SpatialMomentV025.DROP -> 1.25f
            SpatialMomentV025.VERSE, SpatialMomentV025.RESUME -> 0.60f
            SpatialMomentV025.BREAK, SpatialMomentV025.PHRASE_END -> 0.35f
            SpatialMomentV025.INTRO, SpatialMomentV025.TRANSITION -> 0.40f
            else -> 0.0f
        }
        if (dtMs > 0L) {
            val rateDream = DREAM_RATE_HZ * (0.70f + 0.60f * energy) * dreamActivity * dreamDir
            dreamPhase += (dtMs / 1000f) * rateDream
            if (dreamPhase > 512f) dreamPhase -= 512f
            if (dreamPhase < -512f) dreamPhase += 512f
            val cineActivity = when (moment) {
                SpatialMomentV025.VERSE, SpatialMomentV025.CHORUS, SpatialMomentV025.INSTRUMENTAL,
                SpatialMomentV025.RESUME, SpatialMomentV025.INTRO -> 1.0f
                SpatialMomentV025.BUILD -> 0.5f
                else -> 0.0f
            }
            cinePhase += (dtMs / 1000f) * CINE_DEPTH_RATE_HZ * (0.70f + 0.60f * energy) * cineActivity
        }
        val u = dreamPhase - floor(dreamPhase)
        val u2 = (dreamPhase * 0.6180339f + seedPhase) - floor(dreamPhase * 0.6180339f + seedPhase)
        val cyc = sin(PI * u).toFloat()
        val radiusMod = 0.80f + 0.20f * sin(TWO_PI * u2 * 1.7f)
        val breath = 0.5f + 0.5f * sin(TWO_PI * cinePhase)

        // -------- strategy per identity
        var w = 0f; var d = 0.06f; var sph = 0f; var rev = 0.03f; var fx = 0f
        var bandFocus = false
        var movement = "Image stable (aucun mouvement)"
        when (st) {
            AtmosphereStyle.DIRECTOR -> {
                val wideSource = m.sideMidRatio >= 0.80f
                val chorusLike = moment == SpatialMomentV025.CHORUS || (energy >= 0.55f && instrumental)
                when {
                    moment == SpatialMomentV025.CALM -> {
                        w = -0.10f; d = 0.04f; sph = 0f; rev = 0.015f
                        movement = "Recentrage (calme)"
                    }
                    voiceProtect -> {
                        w = 0f; d = 0.06f; sph = 0f; rev = 0.02f
                        movement = "Image stable (voix protégée)"
                    }
                    chorusLike && !wideSource -> {
                        w = 0.14f; d = 0.10f; sph = 0.06f; rev = 0.03f
                        movement = "Ouverture subtile (refrain / passage fort)"
                    }
                    moment == SpatialMomentV025.INSTRUMENTAL -> {
                        w = 0.10f; d = 0.08f; sph = 0.03f; rev = 0.025f
                        movement = "Largeur adaptée (passage instrumental)"
                    }
                    else -> {
                        w = 0f; d = 0.06f; sph = 0f; rev = 0.02f
                        movement = "Image stable (aucun mouvement)"
                    }
                }
                if (ctx.dense && wideSource) w = min(w, 0.04f)
                fx = 0f
            }
            AtmosphereStyle.CINEMATIC -> {
                when (moment) {
                    SpatialMomentV025.BUILD -> {
                        val e = buildState.coerceIn(0f, 1f)
                        w = 0.20f + 0.45f * e; d = 0.15f + 0.30f * e + 0.08f * breath
                        sph = 0.15f + 0.55f * e; rev = 0.04f + 0.06f * e
                        movement = "Expansion progressive (montée)"
                    }
                    SpatialMomentV025.DROP -> {
                        val e = dropEnv
                        w = 0.62f + 0.18f * e; d = 0.36f + 0.10f * e
                        sph = 0.50f + 0.30f * e; rev = 0.10f + 0.03f * e
                        fx = CINE_MAX_FOCUS * e * dropDir
                        movement = "Impact spatial (expansion, sans son ajouté)"
                    }
                    SpatialMomentV025.CHORUS -> {
                        w = 0.55f; d = 0.34f + 0.12f * breath; sph = 0.55f; rev = 0.10f
                        movement = "Ouverture (refrain)"
                    }
                    SpatialMomentV025.INSTRUMENTAL -> {
                        w = 0.45f; d = 0.28f + 0.10f * breath; sph = 0.42f; rev = 0.08f
                        movement = "Scène large (passage instrumental)"
                    }
                    SpatialMomentV025.VERSE -> {
                        w = 0.30f; d = 0.22f + 0.10f * breath; sph = 0.26f; rev = 0.06f
                        movement = "Respiration de profondeur (couplet)"
                    }
                    SpatialMomentV025.RESUME -> {
                        w = 0.36f; d = 0.28f; sph = 0.32f; rev = 0.07f
                        movement = "Retour progressif (reprise)"
                    }
                    SpatialMomentV025.BREAK -> {
                        w = 0.05f; d = 0.10f; sph = 0.04f; rev = 0.03f
                        movement = "Recentrage (break)"
                    }
                    SpatialMomentV025.CALM -> {
                        w = 0.08f; d = 0.12f; sph = 0.06f; rev = 0.025f
                        movement = "Image concentrée (calme)"
                    }
                    SpatialMomentV025.PHRASE_END -> {
                        w = 0.28f; d = 0.22f + 0.06f * phraseEnv; sph = 0.26f; rev = 0.06f
                        movement = "Transition douce (fin de phrase)"
                    }
                    SpatialMomentV025.INTRO, SpatialMomentV025.TRANSITION -> {
                        w = 0.22f; d = 0.18f; sph = 0.16f; rev = 0.05f
                        movement = "Ouverture mesurée"
                    }
                    SpatialMomentV025.UNKNOWN -> {
                        w = 0.18f; d = 0.15f; sph = 0.12f; rev = 0.04f
                    }
                }
                if (voiceProtect) {
                    w = min(w, 0.38f); d = min(d, 0.26f); sph = min(sph, 0.28f); rev = min(rev, 0.06f)
                    fx *= 0.25f
                    if (movement.startsWith("Impact spatial")) movement = "Impact spatial (voix centrée, instruments autour)"
                }
            }
            AtmosphereStyle.DREAMSCAPE -> {
                when (moment) {
                    SpatialMomentV025.CHORUS, SpatialMomentV025.INSTRUMENTAL -> {
                        val r = cyc.coerceIn(0f, 1f).pow(0.8f)
                        val th = 2f * TWO_PI * u + seedPhase * TWO_PI
                        fx = sin(th) * r * 0.60f * radiusMod
                        w = 0.08f + 0.37f * cyc
                        d = 0.12f + 0.38f * cyc
                        sph = 0.10f + 0.60f * cyc
                        rev = 0.03f + 0.10f * cyc
                        movement = "Spherical Focus (centre → sphère → côtés → retour)"
                    }
                    SpatialMomentV025.VERSE, SpatialMomentV025.RESUME, SpatialMomentV025.INTRO -> {
                        fx = sin(TWO_PI * u + seedPhase * TWO_PI) * 0.55f * (0.85f + 0.15f * radiusMod)
                        w = 0.24f; d = 0.20f + 0.08f * sin(TWO_PI * u2); sph = 0.20f; rev = 0.055f
                        movement = "Focus Rotation (gauche ↔ droite)"
                    }
                    SpatialMomentV025.BUILD -> {
                        val e = buildState.coerceIn(0f, 1f)
                        fx = sin(TWO_PI * u) * (0.30f + 0.28f * e)
                        w = 0.20f + 0.35f * e; d = 0.18f + 0.25f * e; sph = 0.18f + 0.35f * e; rev = 0.05f + 0.05f * e
                        movement = "Focus Rotation en expansion (montée)"
                    }
                    SpatialMomentV025.DROP -> {
                        val e = dropEnv
                        fx = sin(TWO_PI * u + seedPhase) * 0.55f
                        w = 0.40f + 0.20f * e; d = 0.30f + 0.15f * e; sph = 0.40f + 0.30f * e; rev = 0.09f + 0.04f * e
                        movement = "Spherical Focus (impact, sans son ajouté)"
                    }
                    SpatialMomentV025.BREAK, SpatialMomentV025.PHRASE_END -> {
                        val s = 0.5f - 0.5f * cos(TWO_PI * u)
                        w = 0.04f + 0.26f * s; d = 0.10f + 0.34f * s; sph = 0.05f + 0.35f * s; rev = 0.03f + 0.07f * s
                        fx = 0.18f * sin(TWO_PI * u2) * s
                        movement = "Perspective Shifting (proche ↔ profond)"
                    }
                    else -> {
                        w = -0.05f; d = 0.10f; sph = 0.04f; rev = 0.02f; fx = 0f
                        movement = "Recentrage (calme)"
                    }
                }
                // Focus Engine level 2: only when confident, outside voice, on supporting moments.
                if (focus.bandFocusAllowed && !voiceProtect && abs(fx) > 0.05f &&
                    (moment == SpatialMomentV025.VERSE || moment == SpatialMomentV025.RESUME ||
                        moment == SpatialMomentV025.INSTRUMENTAL)
                ) {
                    bandFocus = true
                    movement = "Instrument Journey (bande > 2,5 kHz, niveau 2 — pas une séparation de source)"
                }
                if (voiceProtect) {
                    fx *= VOICE_FOCUS_SCALE
                    bandFocus = false
                    w = min(w, 0.30f); d = min(d, 0.30f); sph = min(sph, 0.28f); rev = min(rev, 0.07f)
                }
            }
        }

        // -------- prudence gate + voice protection + style ceilings
        w *= gate; d *= gate; sph *= gate; rev *= gate; fx *= gate
        if (voiceProtect) {
            w = if (w > 0f) min(w, if (st == AtmosphereStyle.DIRECTOR) 0.05f else 0.38f) else w
            d = min(d, if (st == AtmosphereStyle.DIRECTOR) 0.06f else 0.26f)
            rev = min(rev, 0.06f)
            if (st == AtmosphereStyle.DIRECTOR) { fx = 0f; bandFocus = false; sph = min(sph, 0.06f) }
        }
        when (st) {
            AtmosphereStyle.DIRECTOR -> {
                w = w.coerceIn(-0.15f, DIRECTOR_MAX_WIDTH); d = d.coerceIn(0f, DIRECTOR_MAX_DEPTH)
                sph = sph.coerceIn(0f, DIRECTOR_MAX_SPHERICAL); rev = rev.coerceIn(0f, DIRECTOR_MAX_REVERB)
                fx = 0f; bandFocus = false
            }
            AtmosphereStyle.CINEMATIC -> {
                w = w.coerceIn(-0.20f, 0.82f); d = d.coerceIn(0f, 0.60f)
                sph = sph.coerceIn(0f, 0.82f); rev = rev.coerceIn(0f, 0.14f)
                fx = fx.coerceIn(-CINE_MAX_FOCUS, CINE_MAX_FOCUS)
            }
            AtmosphereStyle.DREAMSCAPE -> {
                w = w.coerceIn(-0.20f, 0.60f); d = d.coerceIn(0f, 0.55f)
                sph = sph.coerceIn(0f, 0.72f); rev = rev.coerceIn(0f, 0.14f)
                fx = fx.coerceIn(-DREAM_MAX_FOCUS, DREAM_MAX_FOCUS)
            }
        }

        // -------- Bass Intelligence
        val bassFocus = focus.primary == FocusElement.BASS && focus.confidence >= 0.45f
        var bassGain = bass.targetGainDb(st, ba, voiceProtect, instrumental, bassFocus, dreamPhase)
        if (voiceProtect && bassGain > 0.3f) bassGain = 0.3f
        val bassReason = bass.reason(st, ba, bassGain)

        // -------- Audio Quality Guardian flags / veto
        var neutral = false
        var veto = rep.veto
        var guardFlags = 0
        if (rep.vetoWidth) { guardFlags = guardFlags or SpatialDirectiveV025.GUARD_WIDTH; if (w > 0f) w = 0f; rev = min(rev, 0.04f) }
        if (rep.vetoFocus) { guardFlags = guardFlags or SpatialDirectiveV025.GUARD_FOCUS; fx = 0f; bandFocus = false }
        if (rep.vetoBass) { guardFlags = guardFlags or SpatialDirectiveV025.GUARD_BASS; bassGain = 0f }
        if (veto) {
            neutral = true
            w = 0f; d = 0f; fx = 0f; sph = 0f; rev = 0f; bassGain = 0f; bandFocus = false
        }
        if (gate <= 0.01f || ((abs(w) < 0.005f && d < 0.005f && abs(fx) < 0.005f && sph < 0.005f && abs(bassGain) < 0.05f && rev < 0.003f))) {
            neutral = true
        }
        // -------- request shaping: neutral / veto drop to zero at once, voice protection applies at once,
        // normal requests move by at most 0.025 per tick (width, depth, focus, spherical), 0.006 reverb, 0.08 dB bass.
        if (veto || neutral) {
            sw = 0f; sd = 0f; sfx = 0f; ssph = 0f; srev = 0f; sbass = 0f
        } else if (voiceProtect) {
            sw = w; sd = d; sfx = fx; ssph = sph; srev = rev; sbass = bassGain
        } else {
            sw = sway(sw, w, 0.025f); sd = sway(sd, d, 0.025f); sfx = sway(sfx, fx, 0.025f)
            ssph = sway(ssph, sph, 0.025f); srev = sway(srev, rev, 0.006f); sbass = sway(sbass, bassGain, 0.08f)
            w = sw; d = sd; fx = sfx; sph = ssph; rev = srev; bassGain = sbass
        }
        val reason = when {
            neutral && veto -> rep.reason
            observing -> "Observation initiale : le morceau s'installe, aucun traitement spatial"
            neutral -> "Moment peu confiant (${(momConf * 100).toInt()} %) : traitement neutre préféré"
            st == AtmosphereStyle.DIRECTOR -> "DIRECTOR · $movement · largeur %+.2f · profondeur %.2f · réverb %.3f · %s".format(
                w, d, rev, if (voiceProtect) "voix protégée (image stable, focus 0)" else "image naturelle",
            )
            st == AtmosphereStyle.CINEMATIC -> "CINEMATIC · $movement · largeur %+.2f · profondeur %.2f · sphérique %.2f · focus %+.2f · réverb %.3f".format(
                w, d, sph, fx, rev,
            )
            else -> "DREAMSCAPE · $movement · focus %+.2f%s · largeur %+.2f · profondeur %.2f · sphérique %.2f · réverb %.3f".format(
                fx, if (bandFocus) " (bande > 2,5 kHz)" else " (global)", w, d, sph, rev,
            )
        }
        val dOut = SpatialDirectiveV025(
            style = st, active = true, width = w, depth = d, focusX = fx, focusBand = bandFocus,
            spherical = sph, bassGainDb = bassGain, reverb = rev, protectVoice = voiceProtect,
            components = SpatialDirectiveV025.COMPONENT_ALL, neutral = neutral, guardianVeto = veto,
            guardianFlags = guardFlags, focusElement = focus.primary, focusLevel = focus.level,
            focusConfidence = focus.confidence, focusReason = focus.reason, bassReason = bassReason,
            bassHeavy = ba.heavy, moment = moment.name, momentConfidence = momConf, section = section,
            event = handledEvent ?: if (snap.event != StageEvent.NONE) snap.event else StageEvent.NONE,
            eventConfidence = snap.eventConfidence, movement = if (neutral) "Aucun mouvement (neutre)" else movement,
            reason = reason, profile = ctx.profile.label, profileConfidence = ctx.confidence,
            guardianChecks = rep.checks, truePeakDb = rep.truePeakDb, timestampMs = nowMs,
        )
        lastDirective = dOut
        return dOut
    }

    private fun sway(cur: Float, target: Float, step: Float): Float {
        if (!target.isFinite()) return cur
        return cur + (target - cur).coerceIn(-step, step)
    }
}

/**
 * v0.25 — control-thread system: event detector (v0.23, reused), profile analyzer (v0.24, reused)
 * and the v0.25 music-spatial director. Mirrors [CinematicStageSystemV024] without any cue: it
 * never produces a sound, only a [SpatialDirectiveV025]. No sound from the 59-sound library can be
 * triggered from this path.
 */
class SmartSpatialSystemV025(private val sampleRate: Int = 48000) {
    val detector = MusicEventDetectorV023()
    val analyzer = MusicProfileAnalyzerV024()
    val director = SmartSpatialDirectorV025(sampleRate)
    var lastSnapshot: DetectorSnapshot? = null
        private set
    var lastContext: MusicalContextV024 = MusicalContextV024()
        private set
    var lastDirective: SpatialDirectiveV025 = SpatialDirectiveV025()
        private set
    private var wasActive = false

    fun reset() {
        detector.reset(); analyzer.reset(); director.reset()
        lastSnapshot = null; lastContext = MusicalContextV024(); lastDirective = SpatialDirectiveV025()
        wasActive = false
    }

    fun stop(nowMs: Long, style: AtmosphereStyle, reason: String): SpatialDirectiveV025 {
        if (wasActive) {
            detector.reset(); analyzer.reset(); wasActive = false; lastSnapshot = null
        }
        val d = director.stop(nowMs, style, reason)
        lastDirective = d
        return d
    }

    fun update(
        m: AnalysisMetrics,
        voiceAnchor: Boolean,
        section: String,
        sectionConfidence: Float,
        style: AtmosphereStyle,
        enabled: Boolean,
        telemetry: StageTelemetryV025?,
        nowMs: Long,
    ): SpatialDirectiveV025 {
        if (!enabled) {
            return stop(nowMs, style, "SMART Immersive désactivé : musique d'origine, aucun traitement spatial")
        }
        wasActive = true
        val snap = detector.update(m, section, sectionConfidence, nowMs)
        lastSnapshot = snap
        analyzer.noteVoiceEvent(snap.event)
        val ctx = analyzer.update(m, voiceAnchor, nowMs)
        lastContext = ctx
        lastDirective = director.update(snap, m, ctx, voiceAnchor, section, style, telemetry, nowMs)
        return lastDirective
    }
}
