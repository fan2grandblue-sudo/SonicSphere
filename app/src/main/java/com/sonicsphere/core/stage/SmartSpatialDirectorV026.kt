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
 * v0.26 — immutable directive produced by [SmartSpatialDirectorV026] on the control thread and
 * applied to the music by [MusicSpatialStageV026] on the audio thread. No added sound: every
 * field describes a transformation of the music signal itself.
 */
data class SpatialDirectiveV026(
    val style: AtmosphereStyle = AtmosphereStyle.DIRECTOR,
    /** True when the music spatial stage must run (SMART Immersive active and signal usable). */
    val active: Boolean = false,
    /** Field opening 0..1: side gains on the low-mid / high bands of the side (never the mid, never the bass). */
    val width: Float = 0f,
    /** Depth 0..1: early reflections, bass-free reverb, air absorption on the field. */
    val depth: Float = 0f,
    /** Binaural position of the spatial field, -1 (left) .. +1 (right): ITD + ILD + head shadow. */
    val azimuth: Float = 0f,
    /** Spherical spread 0..1: magnitude-flat decorrelated copy of the mid high band added to the field. */
    val spread: Float = 0f,
    /** Focus Engine level 2: only the high-band field (> 1.4 kHz) is positioned. */
    val narrowFocus: Boolean = false,
    /** Requested bass trim in dB: always <= 0 (Bass Intelligence common, never a boost). */
    val bassTrimDb: Float = 0f,
    /** Requested reverb wet level in dB relative to the bass-free send (-60 = off). */
    val reverbDb: Float = -60f,
    /** Vocal protection (the stage only reduces pseudo-spread and the mid part of the room send). */
    val protectVoice: Boolean = false,
    /** Bit mask of the components to apply (A/B bench: width only, depth only, position only, bass only). */
    val components: Int = COMPONENT_ALL,
    /** True when the stage must stay / return to a neutral (transparent) treatment. */
    val neutral: Boolean = false,
    /** True when the guardian veto (hard violation, or 3 soft ticks) forced the neutral treatment. */
    val guardianVeto: Boolean = false,
    /** Soft guardian flags (GUARD_FOCUS / GUARD_WIDTH / GUARD_BASS). */
    val guardianFlags: Int = 0,
    // ---- diagnostics (never read by the audio thread)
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
        const val COMPONENT_WIDTH = 1
        const val COMPONENT_DEPTH = 2
        const val COMPONENT_POSITION = 4
        const val COMPONENT_BASS = 8
        const val COMPONENT_ALL = 15
        const val GUARD_FOCUS = 1
        const val GUARD_WIDTH = 2
        const val GUARD_BASS = 4
    }

    /** Keeps only [componentMask] components (A/B bench: largeur seule, profondeur seule, position seule, basses seules). */
    fun only(componentMask: Int): SpatialDirectiveV026 = copy(components = components and componentMask)
}

/** Musical moment estimated from the detector events, the sections and the music context. */
enum class SpatialMomentV026(val label: String) {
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
 * v0.26 — artistic director of the three SMART identities (control thread only, deterministic).
 *
 * Audit of v0.25 and the resulting v0.26 rules:
 *  - v0.25's stage clamped EVERYTHING under voice protection (width <= 0.08, depth <= 0.08,
 *    spherical <= 0.06, focus x 0.25) while vocal pop/rock triggered that protection 60-96 % of
 *    the time -> the three modes collapsed to the same micro-treatment (measured +0.05..+0.4 dB
 *    of width on vocal items). v0.26 separates the roles: the dry centre (voice, lead) never
 *    moves nor widens (stage architecture), and the director only SCALES the scene around it
 *    under voice (width x 0.62, depth x 0.72, orbit x 0.55): never a collapse.
 *  - v0.25 magnitudes were below perception (+0.4 dB width, focus +-0.6..1.5 dB on a broadband
 *    balance; the A/B bench measured +0.02..+0.6 dB balance). v0.26 drives the field with
 *    measurable targets (side energy +6..+14 points, reverb/send -10..-15 dB, orbit +-3..4.5 dB
 *    ILD and +-0.3..0.42 ms ITD at ~0.1 Hz).
 *  - Bass Intelligence is common and only cuts: the three modes never differ by a bass level.
 *
 * Strategies:
 *  - DIRECTOR: natural reference. Width 0.05..0.16, depth 0.06..0.14, no spread, no motion
 *    (azimuth always 0), light reverb (-26..-22 dB), near-transparent on wide/dense material.
 *  - CINEMATIC: scale and immersion. Field opening up to 0.85, depth up to 0.80, spherical spread
 *    on narrow masters, slow depth breathing (0.04 Hz) driven by the music activity; opens on
 *    chorus / instrumental / build / drop, concentrates on break / calm. No position motion.
 *  - DREAMSCAPE: perspective and moving focus. Binaural orbit of the field at ~0.095 Hz (period
 *    ~10 s, modulation by energy), depth journey and radial breathing on golden-ratio phases,
 *    perspective shifting between concentrated and wide/deep; Focus Engine level 2 (high-band
 *    field only) when confident and outside voice. The dry centre never moves.
 *
 * Prudence: 0.8 s observation window, confidence gate, all requests slew-limited per tick; the
 * guardian can veto everything (neutral fallback).
 */
class SmartSpatialDirectorV026(private val sampleRate: Int = 48000) {
    companion object {
        const val OBSERVATION_MS = 800L
        const val DROP_TAU_S = 2.2f
        const val BREAK_TAU_S = 1.4f
        const val PHRASE_TAU_S = 1.4f
        const val RESUME_TAU_S = 1.6f
        const val ORBIT_HZ = 0.095f
        const val PERSPECTIVE_HZ = 0.031f
        const val CINE_BREATH_HZ = 0.040f
        const val DIRECTOR_MAX_WIDTH = 0.16f
        const val DIRECTOR_MAX_DEPTH = 0.14f
        const val CINE_MAX_WIDTH = 0.85f
        const val CINE_MAX_DEPTH = 0.80f
        const val CINE_MAX_SPREAD = 0.45f
        const val DREAM_MAX_WIDTH = 0.78f
        const val DREAM_MAX_DEPTH = 0.80f
        const val DREAM_MAX_SPREAD = 0.45f
        const val DREAM_MAX_AZIMUTH = 0.85f
        const val VOICE_WIDTH_SCALE = 0.62f
        const val VOICE_DEPTH_SCALE = 0.72f
        const val VOICE_AZIMUTH_SCALE = 0.55f
        const val VOICE_SPREAD_SCALE = 0.35f
        // v0.26: the stage keeps the voice/centre untouched by construction (dry centre never moves,
        // never widens, never feeds the room), so CINEMATIC/DREAMSCAPE keep a wide field around a
        // protected voice instead of shrinking the whole scene.
        const val CINE_VOICE_WIDTH_SCALE = 0.80f
        const val CINE_VOICE_DEPTH_SCALE = 0.86f
        const val CINE_VOICE_SPREAD_SCALE = 0.50f
        const val DREAM_VOICE_WIDTH_SCALE = 0.72f
        const val DREAM_VOICE_DEPTH_SCALE = 0.82f
        const val WIDE_SOURCE_THRESHOLD = 0.70f
        // sideMidRatio = sqrt(side/mid energy): 0.45 ~ 17 % side energy, 1.30 ~ 43 % side energy.
        // Full width up to ~17 % side, then tapering to x0.22 on extremely wide masters (the
        // guardian's relative limits finish the job).
        const val WIDE_SIDE_FULL = 0.45f
        const val WIDE_SIDE_ZERO = 1.30f
        const val WIDE_SCALE_MIN = 0.22f
        /** Request slews per 50 ms tick. */
        const val SLEW_WIDTH = 0.040f
        const val SLEW_DEPTH = 0.040f
        const val SLEW_SPREAD = 0.030f
        const val SLEW_AZIMUTH = 0.045f
        const val SLEW_REVERB_DB = 1.25f
        const val REVERB_OFF_DB = -60f
        /** Reverb wet level (dB relative to the bass-free send) requested for a given depth. */
        fun reverbDbForDepth(depth: Float): Float = if (depth < 0.02f) REVERB_OFF_DB else -31f + 26f * depth
        private const val TWO_PI = (2.0 * PI).toFloat()
    }

    val focusEngine = FocusEngineV026()
    val bass = BassIntelligenceV026()
    val guardian = AudioQualityGuardianV026(sampleRate)

    private var softWidthTrim = 1f
    private var softWidthNextMs = 0L
    private var style: AtmosphereStyle? = null
    private var firstValidAtMs = -1L
    private var lastMs = -1L
    private var lastEventSerial = 0L
    private var dropAtMs = -1L
    private var breakAtMs = -1L
    private var resumeAtMs = -1L
    private var phraseAtMs = -1L
    private var dreamPhase = 0f
    private var perspPhase = 0f
    private var cinePhase = 0f
    private var buildState = 0f
    private val seedPhase = 0.37f
    // Output slew limiter (per tick): requests change progressively, the stage smooths further.
    private var sw = 0f
    private var sd = 0f
    private var saz = 0f
    private var ssp = 0f
    private var srev = REVERB_OFF_DB

    var lastDirective: SpatialDirectiveV026 = SpatialDirectiveV026()
        private set

    fun reset() {
        style = null; firstValidAtMs = -1L; lastMs = -1L; lastEventSerial = 0L
        dropAtMs = -1L; breakAtMs = -1L; resumeAtMs = -1L; phraseAtMs = -1L
        dreamPhase = 0f; perspPhase = 0f; cinePhase = 0f; buildState = 0f
        sw = 0f; sd = 0f; saz = 0f; ssp = 0f; srev = REVERB_OFF_DB
        softWidthTrim = 1f; softWidthNextMs = 0L
        focusEngine.reset(); bass.reset(); guardian.reset()
        lastDirective = SpatialDirectiveV026()
    }

    fun stop(nowMs: Long, st: AtmosphereStyle, reason: String): SpatialDirectiveV026 {
        reset()
        style = st
        val d = SpatialDirectiveV026(
            style = st, active = false, neutral = true, reason = reason, moment = SpatialMomentV026.CALM.name,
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
        telemetry: StageTelemetryV026?,
        nowMs: Long,
    ): SpatialDirectiveV026 {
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

        // -------- events -> envelopes (never a timer: every reaction is caused by music)
        var handledEvent: StageEvent? = null
        if (snap.eventSerial > 0L && snap.eventSerial != lastEventSerial && snap.event != StageEvent.NONE) {
            lastEventSerial = snap.eventSerial
            handledEvent = snap.event
            when (snap.event) {
                StageEvent.DROP -> dropAtMs = nowMs
                StageEvent.BREAK -> breakAtMs = nowMs
                StageEvent.RESUME -> resumeAtMs = nowMs
                StageEvent.PHRASE_END -> phraseAtMs = nowMs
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

        // -------- structure moment (prudent: low confidence lowers the gate, never forces an effect)
        var moment = SpatialMomentV026.UNKNOWN
        var momConf = 0.50f
        if (!valid) {
            moment = SpatialMomentV026.CALM
            momConf = if (silence) 0.80f else 0.50f
        } else if (snap.inBreak) {
            moment = SpatialMomentV026.BREAK
            momConf = if (snap.breakForMs >= 1_200L) 0.80f else 0.62f
        } else if (dropEnv > 0.50f) {
            moment = SpatialMomentV026.DROP
            momConf = 0.80f
        } else if (snap.rising || buildState > 0.30f) {
            moment = SpatialMomentV026.BUILD
            momConf = (0.62f + 0.30f * buildState).coerceIn(0f, 0.95f)
        } else if (ctx.calm && energy < 0.42f) {
            moment = SpatialMomentV026.CALM
            momConf = 0.70f
        } else if (section.equals("CHORUS", true) || section.equals("CLIMAX", true)) {
            moment = SpatialMomentV026.CHORUS
            momConf = 0.70f + 0.20f * energy
        } else if (breakEnv > 0.60f) {
            moment = SpatialMomentV026.BREAK
            momConf = 0.62f
        } else if (resumeEnv > 0.50f) {
            moment = SpatialMomentV026.RESUME
            momConf = 0.66f
        } else if (!ctx.voice && energy >= 0.35f) {
            moment = SpatialMomentV026.INSTRUMENTAL
            momConf = 0.60f + 0.15f * energy
        } else if (section.equals("INTRO", true) && firstValidAtMs >= 0L && nowMs - firstValidAtMs < 12_000L) {
            moment = SpatialMomentV026.INTRO
            momConf = 0.58f
        } else if (section.equals("VERSE", true)) {
            moment = SpatialMomentV026.VERSE
            momConf = 0.60f
        } else if (section.equals("BUILD", true)) {
            moment = SpatialMomentV026.BUILD
            momConf = 0.60f + 0.20f * energy
        } else if (section.equals("BREAK", true)) {
            moment = SpatialMomentV026.BREAK
            momConf = 0.60f
        } else if (phraseEnv > 0.40f) {
            moment = SpatialMomentV026.PHRASE_END
            momConf = 0.58f
        } else if (energy >= 0.42f) {
            moment = SpatialMomentV026.CHORUS
            momConf = 0.58f
        }

        val voiceProtect = ctx.voice || voiceAnchor || m.voiceScore >= 0.62f
        val instrumental = !voiceProtect
        val gate = ((momConf - 0.28f) / 0.27f).coerceIn(0f, 1f) *
            (if (observing) ((nowMs - firstValidAtMs).toFloat() / OBSERVATION_MS).coerceIn(0f, 1f) else 1f)
        val wideSource = m.sideMidRatio >= WIDE_SOURCE_THRESHOLD
        // Continuous width scaling by source width: 1.0 up to side/mid 0.45 (~17 % side energy), down to 0.22 at 1.30 (~43 %).
        val wideScale = ((WIDE_SIDE_ZERO - m.sideMidRatio) / (WIDE_SIDE_ZERO - WIDE_SIDE_FULL)).coerceIn(WIDE_SCALE_MIN, 1f)
        val narrowness = ((0.55f - m.sideMidRatio) / 0.45f).coerceIn(0.12f, 1f)

        if (silence) {
            sw = 0f; sd = 0f; saz = 0f; ssp = 0f; srev = REVERB_OFF_DB
            val d = SpatialDirectiveV026(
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

        // -------- motion phases (advanced by musical activity; slow, never frozen in valid music)
        val dreamActivity = when (moment) {
            SpatialMomentV026.CHORUS, SpatialMomentV026.INSTRUMENTAL -> 1.0f
            SpatialMomentV026.BUILD, SpatialMomentV026.DROP -> 1.15f
            SpatialMomentV026.VERSE, SpatialMomentV026.RESUME -> 0.80f
            SpatialMomentV026.INTRO, SpatialMomentV026.TRANSITION -> 0.60f
            SpatialMomentV026.BREAK, SpatialMomentV026.PHRASE_END -> 0.45f
            SpatialMomentV026.CALM -> 0.25f
            else -> 0.60f
        }
        if (dtMs > 0L) {
            val rateDream = ORBIT_HZ * (0.72f + 0.56f * energy) * dreamActivity
            dreamPhase += (dtMs / 1000f) * rateDream
            if (dreamPhase > 1024f) dreamPhase -= 1024f
            if (dreamPhase < 0f) dreamPhase += 1024f
            val ratePersp = PERSPECTIVE_HZ * (0.70f + 0.60f * energy) * max(0.40f, dreamActivity)
            perspPhase += (dtMs / 1000f) * ratePersp
            if (perspPhase > 1024f) perspPhase -= 1024f
            val cineActivity = when (moment) {
                SpatialMomentV026.VERSE, SpatialMomentV026.CHORUS, SpatialMomentV026.INSTRUMENTAL,
                SpatialMomentV026.RESUME, SpatialMomentV026.INTRO -> 1.0f
                SpatialMomentV026.BUILD -> 0.7f
                else -> 0.3f
            }
            cinePhase += (dtMs / 1000f) * CINE_BREATH_HZ * (0.70f + 0.60f * energy) * cineActivity
            if (cinePhase > 1024f) cinePhase -= 1024f
        }
        val u = dreamPhase - floor(dreamPhase)
        val u2 = perspPhase - floor(perspPhase)
        val u3 = (dreamPhase * 0.6180339f + seedPhase) - floor(dreamPhase * 0.6180339f + seedPhase)
        val s1 = sin(TWO_PI * u)
        val s2 = sin(TWO_PI * u2)
        val s3 = sin(TWO_PI * u3)
        val breath = 0.5f + 0.5f * sin(TWO_PI * cinePhase)

        // -------- strategy per identity
        var w = 0f; var d = 0.06f; var sp = 0f; var az = 0f
        var movement = "Image stable (aucun mouvement)"
        var narrow = false
        when (st) {
            AtmosphereStyle.DIRECTOR -> {
                val chorusLike = moment == SpatialMomentV026.CHORUS || (energy >= 0.55f && instrumental)
                when {
                    moment == SpatialMomentV026.CALM -> { w = 0.05f; d = 0.06f; movement = "Recentrage (calme)" }
                    voiceProtect -> { w = 0.06f; d = 0.06f; movement = "Image stable (voix protégée)" }
                    chorusLike && !wideSource -> { w = 0.16f; d = 0.12f; movement = "Ouverture subtile (refrain / passage fort)" }
                    moment == SpatialMomentV026.INSTRUMENTAL -> { w = 0.12f; d = 0.10f; movement = "Largeur adaptée (passage instrumental)" }
                    else -> { w = 0.09f; d = 0.08f; movement = "Image stable (aucun mouvement)" }
                }
                if (ctx.dense && wideSource) w = min(w, 0.05f)
                sp = 0f; az = 0f
            }
            AtmosphereStyle.CINEMATIC -> {
                val e = buildState.coerceIn(0f, 1f)
                when (moment) {
                    SpatialMomentV026.BUILD -> {
                        w = 0.40f + 0.42f * e; d = 0.34f + 0.40f * e + 0.05f * breath; sp = 0.20f + 0.20f * e
                        movement = "Expansion progressive (montée)"
                    }
                    SpatialMomentV026.DROP -> {
                        val ed = dropEnv
                        w = min(0.85f, 0.76f + 0.12f * ed); d = 0.74f + 0.08f * ed; sp = 0.45f
                        movement = "Ouverture large et profonde (drop / climax)"
                    }
                    SpatialMomentV026.CHORUS -> {
                        w = 0.84f; d = 0.68f + 0.10f * breath; sp = 0.42f
                        movement = "Ouverture (refrain) · respiration de profondeur"
                    }
                    SpatialMomentV026.INSTRUMENTAL -> {
                        w = 0.74f; d = 0.60f + 0.08f * breath; sp = 0.36f
                        movement = "Scène large et profonde (passage instrumental)"
                    }
                    SpatialMomentV026.VERSE -> {
                        w = 0.58f; d = 0.46f + 0.08f * breath; sp = 0.28f
                        movement = "Scène ample (couplet) · respiration de profondeur"
                    }
                    SpatialMomentV026.RESUME -> {
                        w = 0.64f; d = 0.52f; sp = 0.30f
                        movement = "Retour progressif (reprise)"
                    }
                    SpatialMomentV026.BREAK -> {
                        w = 0.16f; d = 0.24f; sp = 0.10f
                        movement = "Recentrage (break)"
                    }
                    SpatialMomentV026.CALM -> {
                        w = 0.22f; d = 0.30f; sp = 0.10f
                        movement = "Image concentrée mais déjà ample (calme)"
                    }
                    SpatialMomentV026.PHRASE_END -> {
                        w = 0.52f; d = 0.44f; sp = 0.24f
                        movement = "Transition douce (fin de phrase)"
                    }
                    SpatialMomentV026.INTRO, SpatialMomentV026.TRANSITION -> {
                        w = 0.42f; d = 0.34f; sp = 0.18f
                        movement = "Ouverture mesurée"
                    }
                    SpatialMomentV026.UNKNOWN -> {
                        w = 0.40f; d = 0.32f; sp = 0.16f
                    }
                }
                if (voiceProtect) {
                    w *= CINE_VOICE_WIDTH_SCALE; d *= CINE_VOICE_DEPTH_SCALE; sp *= CINE_VOICE_SPREAD_SCALE
                    movement += " · voix centrée, scène autour"
                }
                w *= wideScale
                sp *= narrowness
                az = 0f
            }
            AtmosphereStyle.DREAMSCAPE -> {
                val e = buildState.coerceIn(0f, 1f)
                var azMax = 0.32f; var wBase = 0.30f; var dBase = 0.30f; var spBase = 0.16f
                when (moment) {
                    SpatialMomentV026.CHORUS, SpatialMomentV026.INSTRUMENTAL -> {
                        azMax = 0.85f; wBase = 0.76f; dBase = 0.64f; spBase = 0.42f
                        movement = "Orbite binaurale du champ (gauche ↔ droite) · Depth Journey · respiration"
                    }
                    SpatialMomentV026.VERSE, SpatialMomentV026.RESUME, SpatialMomentV026.INTRO -> {
                        azMax = 0.62f; wBase = 0.60f; dBase = 0.48f; spBase = 0.28f
                        movement = "Focus Rotation (champ en mouvement lent) · Perspective Shifting"
                    }
                    SpatialMomentV026.BUILD -> {
                        azMax = 0.55f + 0.28f * e; wBase = 0.44f + 0.30f * e; dBase = 0.36f + 0.34f * e; spBase = 0.20f + 0.20f * e
                        movement = "Orbite du champ en expansion (montée)"
                    }
                    SpatialMomentV026.DROP -> {
                        var ed = dropEnv
                        azMax = 0.80f; wBase = 0.74f + 0.06f * ed; dBase = 0.70f + 0.06f * ed; spBase = 0.45f
                        movement = "Sphère large en mouvement (climax)"
                    }
                    SpatialMomentV026.BREAK, SpatialMomentV026.PHRASE_END -> {
                        azMax = 0.42f; wBase = 0.46f; dBase = 0.46f; spBase = 0.18f
                        movement = "Perspective Shifting (proche ↔ profond)"
                    }
                    SpatialMomentV026.CALM -> {
                        azMax = 0.18f; wBase = 0.28f; dBase = 0.28f; spBase = 0.08f
                        movement = "Recentrage lent (calme)"
                    }
                    else -> {
                        movement = "Orbite binaurale du champ (gauche ↔ droite)"
                    }
                }
                if (voiceProtect) {
                    azMax *= VOICE_AZIMUTH_SCALE; wBase *= DREAM_VOICE_WIDTH_SCALE
                    dBase *= DREAM_VOICE_DEPTH_SCALE; spBase *= VOICE_SPREAD_SCALE
                    movement += " · voix centrée, champ en mouvement autour"
                }
                wBase *= wideScale
                // Orbit (0.72 s1 + 0.28 s2), radial breathing synced to the orbit, depth journey.
                az = azMax * (0.72f * s1 + 0.28f * s2)
                w = wBase * (0.80f + 0.20f * s3) * (0.92f + 0.08f * cos(TWO_PI * u))
                d = dBase * (0.80f + 0.12f * s2 + 0.08f * cos(TWO_PI * u + 0.6f))
                sp = spBase * narrowness * (0.75f + 0.25f * (-s3))
                // Focus Engine level 2: high-band field only, when confident, outside voice, on supporting moments.
                if (focus.bandFocusAllowed && !voiceProtect && abs(az) > 0.05f &&
                    (moment == SpatialMomentV026.CHORUS || moment == SpatialMomentV026.INSTRUMENTAL ||
                        moment == SpatialMomentV026.VERSE || moment == SpatialMomentV026.RESUME)
                ) {
                    narrow = true
                    movement += " · Focus aigu (champ > 1,4 kHz, niveau 2 — pas une séparation de source)"
                }
            }
        }

        // -------- prudence gate + ceilings
        w *= gate; d *= gate; sp *= gate; az *= gate
        when (st) {
            AtmosphereStyle.DIRECTOR -> {
                w = w.coerceIn(0f, DIRECTOR_MAX_WIDTH); d = d.coerceIn(0f, DIRECTOR_MAX_DEPTH)
                sp = 0f; az = 0f; narrow = false
            }
            AtmosphereStyle.CINEMATIC -> {
                w = w.coerceIn(0f, CINE_MAX_WIDTH); d = d.coerceIn(0f, CINE_MAX_DEPTH); sp = sp.coerceIn(0f, CINE_MAX_SPREAD)
                az = 0f; narrow = false
            }
            AtmosphereStyle.DREAMSCAPE -> {
                w = w.coerceIn(0f, DREAM_MAX_WIDTH); d = d.coerceIn(0f, DREAM_MAX_DEPTH)
                sp = sp.coerceIn(0f, DREAM_MAX_SPREAD); az = az.coerceIn(-DREAM_MAX_AZIMUTH, DREAM_MAX_AZIMUTH)
            }
        }
        if (voiceProtect) { sp = min(sp, 0.16f); if (st != AtmosphereStyle.DREAMSCAPE) narrow = false }

        // -------- Bass Intelligence (common, correction only: 0 dB or gentle cut, never a boost)
        var bassGain = bass.gainDb(ba)
        val bassReason = bass.reason(ba, bassGain)

        // -------- Audio Quality Guardian flags / veto
        var neutral = false
        var veto = rep.veto
        var guardFlags = 0
        if (rep.vetoWidth) {
            guardFlags = guardFlags or SpatialDirectiveV026.GUARD_WIDTH
            if (!rep.veto) {
                // Soft width flag: adaptive trim updated at most every 350 ms (x0.82), never per
                // tick, so the stage settles at the widest setting that keeps the side share in
                // limits without pumping. Recovers slowly (+0.02) once the flag is gone.
                if (nowMs >= softWidthNextMs) {
                    softWidthTrim = max(0.30f, softWidthTrim * 0.82f)
                    softWidthNextMs = nowMs + 350L
                }
                w *= softWidthTrim; sp *= (0.5f + 0.5f * softWidthTrim)
            }
        } else if (nowMs >= softWidthNextMs) {
            if (softWidthTrim < 1f) softWidthTrim = min(1f, softWidthTrim + 0.02f)
            softWidthNextMs = nowMs + 350L
        }
        if (rep.vetoFocus) { guardFlags = guardFlags or SpatialDirectiveV026.GUARD_FOCUS; az *= 0.45f }
        if (rep.vetoBass) { guardFlags = guardFlags or SpatialDirectiveV026.GUARD_BASS; bassGain = 0f }
        if (veto) {
            neutral = true
            w = 0f; d = 0f; az = 0f; sp = 0f; bassGain = 0f; narrow = false
        }
        if (gate <= 0.01f || (w < 0.005f && d < 0.005f && abs(az) < 0.005f && sp < 0.005f && abs(bassGain) < 0.05f)) {
            neutral = true
        }
        // -------- request shaping: neutral / veto drop to zero at once; normal requests slew per tick.
        var revDb = if (neutral || veto) REVERB_OFF_DB else reverbDbForDepth(d)
        if (veto || neutral) {
            sw = 0f; sd = 0f; saz = 0f; ssp = 0f; srev = REVERB_OFF_DB
        } else {
            sw = sway(sw, w, SLEW_WIDTH); sd = sway(sd, d, SLEW_DEPTH); saz = sway(saz, az, SLEW_AZIMUTH)
            ssp = sway(ssp, sp, SLEW_SPREAD); srev = sway(srev, revDb, SLEW_REVERB_DB)
            w = sw; d = sd; az = saz; sp = ssp; revDb = srev
            if (d < 0.02f && revDb < -55f) revDb = REVERB_OFF_DB
        }
        val reason = when {
            neutral && veto -> rep.reason
            observing -> "Observation initiale : le morceau s'installe, aucun traitement spatial"
            neutral -> "Moment peu confiant (${(momConf * 100).toInt()} %) : traitement neutre préféré"
            st == AtmosphereStyle.DIRECTOR -> "DIRECTOR · $movement · largeur %.2f · profondeur %.2f · réverb %.1f dB · %s".format(
                w, d, revDb, if (voiceProtect) "voix protégée (centre intact, aucun mouvement)" else "image naturelle",
            )
            st == AtmosphereStyle.CINEMATIC -> "CINEMATIC · $movement · largeur %.2f · profondeur %.2f · sphère %.2f · réverb %.1f dB".format(
                w, d, sp, revDb,
            )
            else -> "DREAMSCAPE · $movement · azimut %+.2f%s · largeur %.2f · profondeur %.2f · sphère %.2f · réverb %.1f dB".format(
                az, if (narrow) " (champ aigu)" else " (champ complet)", w, d, sp, revDb,
            )
        }
        val dOut = SpatialDirectiveV026(
            style = st, active = true, width = w, depth = d, azimuth = az, spread = sp, narrowFocus = narrow,
            bassTrimDb = bassGain, reverbDb = revDb, protectVoice = voiceProtect,
            components = SpatialDirectiveV026.COMPONENT_ALL, neutral = neutral, guardianVeto = veto,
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
 * v0.26 — control-thread system: event detector (v0.23, reused), profile analyzer (v0.24, reused)
 * and the v0.26 music-spatial director. Mirrors [SmartSpatialSystemV025] without any cue: it never
 * produces a sound, only a [SpatialDirectiveV026]. No sound from the 59-sound library can be
 * triggered from this path.
 */
class SmartSpatialSystemV026(private val sampleRate: Int = 48000) {
    val detector = MusicEventDetectorV023()
    val analyzer = MusicProfileAnalyzerV024()
    val director = SmartSpatialDirectorV026(sampleRate)
    var lastSnapshot: DetectorSnapshot? = null
        private set
    var lastContext: MusicalContextV024 = MusicalContextV024()
        private set
    var lastDirective: SpatialDirectiveV026 = SpatialDirectiveV026()
        private set
    private var wasActive = false

    fun reset() {
        detector.reset(); analyzer.reset(); director.reset()
        lastSnapshot = null; lastContext = MusicalContextV024(); lastDirective = SpatialDirectiveV026()
        wasActive = false
    }

    fun stop(nowMs: Long, style: AtmosphereStyle, reason: String): SpatialDirectiveV026 {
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
        telemetry: StageTelemetryV026?,
        nowMs: Long,
    ): SpatialDirectiveV026 {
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
