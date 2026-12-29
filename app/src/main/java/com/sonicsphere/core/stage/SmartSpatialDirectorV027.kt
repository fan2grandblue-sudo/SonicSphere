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
 * v0.27 — immutable directive produced by [SmartSpatialDirectorV027] on the control thread and
 * applied to the music by [MusicSpatialStageV027] on the audio thread. No added sound: every
 * field describes a transformation of the music signal itself through the EXISTING spatial
 * engines (SpatialUnit, ImmersiveUnit, ReverbUnit).
 *
 * Field meanings:
 *  - [orbitMix] / [wideMix]: wet weights of the orbit layers (SpatialUnit body + high bands) and
 *    of the wide layer (ImmersiveUnit). dry gain = max(0, 1 − orbitMix − wideMix), as in the old
 *    spatial modes' parallel blend;
 *  - [azimuth] / [azimuthHigh]: normalised orbit azimuth (-1..1) of the body/voice band and of
 *    the high band (> 1.4 kHz); 0 = centre;
 *  - [distance] (0..1) / [elevation] (-1..1): SpatialUnit distance (attenuation + air absorption)
 *    and elevation cue (high-band tilt);
 *  - [width] / [air] / [reflections]: ImmersiveUnit controls;
 *  - [reverbDb]: ReverbUnit wet level in dB relative to the bass-free send (-60 = off);
 *  - [bassTrimDb]: always <= 0 (Bass Intelligence common, never a boost).
 */
data class SpatialDirectiveV027(
    val style: AtmosphereStyle = AtmosphereStyle.DIRECTOR,
    /** True when the music spatial stage must run (SMART Immersive active and signal usable). */
    val active: Boolean = false,
    val orbitMix: Float = 0f,
    val wideMix: Float = 0f,
    val azimuth: Float = 0f,
    val azimuthHigh: Float = 0f,
    val distance: Float = 0f,
    val elevation: Float = 0f,
    val width: Float = 0f,
    val air: Float = 0f,
    val reflections: Float = 0f,
    val reverbDb: Float = -60f,
    val bassTrimDb: Float = 0f,
    /** Vocal protection: only scales the movement of the body/voice band; never a neutral fallback. */
    val protectVoice: Boolean = false,
    /** Bit mask of the components to apply (A/B bench: orbit only, wide only, depth only, bass only). */
    val components: Int = COMPONENT_ALL,
    /** True when the stage must stay / return to a neutral (transparent) treatment. */
    val neutral: Boolean = false,
    /** True when the guardian veto (hard violation) forced the neutral treatment. */
    val guardianVeto: Boolean = false,
    /** Soft guardian flags (GUARD_FOCUS / GUARD_WIDTH / GUARD_BASS). */
    val guardianFlags: Int = 0,
    // ---- audit chain: raw request (after confidence gate) -> accepted (this directive) -> applied (stage telemetry)
    /** Orbit wet requested before ceilings and guardian trim. */
    val rawOrbitMix: Float = 0f,
    /** Wide wet requested before ceilings and guardian trim. */
    val rawWideMix: Float = 0f,
    val rawAzimuth: Float = 0f,
    val rawAzimuthHigh: Float = 0f,
    /** Adaptive trim applied to the scene by soft guardian flags (1 = none). */
    val trimFactor: Float = 1f,
    /** True when the identity ceiling reduced the raw request. */
    val ceilingLimited: Boolean = false,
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
        /** Lateral motion (azimuth / azimuthHigh) of the orbit layers. */
        const val COMPONENT_LATERAL = 1
        /** Wide layer (ImmersiveUnit: width, air). */
        const val COMPONENT_WIDE = 2
        /** Depth (distance, reflections, reverb, bass-free room). */
        const val COMPONENT_DEPTH = 4
        /** Orbit layers wet (SpatialUnit on body + high bands). */
        const val COMPONENT_ORBIT = 8
        /** Bass Intelligence trim (<= 0 dB). */
        const val COMPONENT_BASS = 16
        const val COMPONENT_ALL = 31
        const val GUARD_FOCUS = 1
        const val GUARD_WIDTH = 2
        const val GUARD_BASS = 4
    }

    /** Keeps only [componentMask] components (A/B bench: orbit only, wide only, depth only, bass only). */
    fun only(componentMask: Int): SpatialDirectiveV027 = copy(components = components and componentMask)
}

/**
 * v0.27 — musical spatial director of the three SMART identities (control thread only,
 * deterministic, no added sound).
 *
 * Audit of v0.26 (docs/AUDIT_V027.md): technical activity was real but the effect stayed almost
 * inaudible because only the side "field" moved around a frozen dry centre, with 1.2 dB ILD and
 * no wet replacement of the dry signal. v0.27 keeps the v0.26 analysis (events v0.23, musical
 * profile v0.24, Focus Engine, Bass Intelligence) and drives the EXISTING spatial engines on the
 * whole bass-free music with a real wet/dry mix:
 *
 *  - DIRECTOR — natural, clearly perceptible, immobile: static scene (azimuth 0), orbit wet
 *    0.40–0.50, wide wet 0.44–0.56 (dry share 0–16 %), moderate width / air / reflections,
 *    reverb −17…−14 dB, distance adapted to the content (0.22–0.30). The voice stays centred
 *    (no lateral motion) while the whole music gets a real room and depth.
 *  - CINEMATIC — intense immersion and changing perspective: orbit wet 0.68–0.88 + wide wet
 *    0.62–0.86 (dry share 0), width up to 0.92, air up to 0.66, reflections up to 0.72, reverb
 *    −12.5…−7 dB; slow perspective breathing (0.040 Hz) of distance / elevation / width /
 *    reflections driven by the musical activity, moment-driven transitions (build opens, drop
 *    widens and deepens, break concentrates) AND a slow lateral perspective sway (0.045 Hz,
 *    ~22 s period, sinusoidal so no mechanical left/right alternation): the high band (front
 *    plane) leans up to ±0.63–0.75 azimuth and the body/voice layer follows gently up to
 *    ±0.28–0.32 (×0.60 under vocal protection), with the matching SpatialUnit ITD (up to
 *    ~0.20 ms high, ~75 µs body). Amplitudes scale with the musical energy and fall to a subtle
 *    movement in calm passages.
 *  - DREAMSCAPE — mobility and spatial exploration: orbit wet 0.78–0.90 + wide wet 0.56–0.66,
 *    full-music binaural orbit (SpatialUnit: ILD up to ~12 dB + ITD 0.27 ms + head shadow) at
 *    ~0.085 Hz with an organic 0.72/0.28 two-sine path, a SECOND path for the high band
 *    (> 1.4 kHz, golden-ratio related speed) = Focus Rotation without any source separation,
 *    depth journey and radial breathing, elevation drift. Under vocal protection the body/voice
 *    band azimuth is scaled ×0.58 and the high band ×0.85: the voice still moves, moderately,
 *    and is never muted or locked to the centre.
 *
 * The bass band (< 180 Hz) is never in the orbit: it stays dry, at its original L/R balance, and
 * only receives the common Bass Intelligence cut (0 dB or −1.2 dB when heavy, never a boost).
 *
 * Prudence: 0.8 s observation window, confidence gate, all requests slew-limited per tick; the
 * guardian can veto everything (short neutral hold) or trim the scene slowly.
 */
class SmartSpatialDirectorV027(private val sampleRate: Int = 48000) {
    companion object {
        const val OBSERVATION_MS = 800L
        const val DROP_TAU_S = 2.2f
        const val BREAK_TAU_S = 1.4f
        const val PHRASE_TAU_S = 1.4f
        const val RESUME_TAU_S = 1.6f
        const val ORBIT_HZ = 0.085f
        const val PERSPECTIVE_HZ = 0.029f
        const val CINE_BREATH_HZ = 0.040f
        /** Slow lateral perspective sway of CINEMATIC (body/voice small, high band larger), ~22 s period. */
        const val CINE_PERSP_HZ = 0.045f
        // Maxima reellement demandes (apres portes et attenuation master large).
        const val DIRECTOR_MAX_ORBIT = 0.50f
        const val DIRECTOR_MAX_WIDE = 0.58f
        const val CINE_MAX_ORBIT = 0.88f
        const val CINE_MAX_WIDE = 0.86f
        const val CINE_MAX_AZ_BODY = 0.32f
        const val CINE_MAX_AZ_HIGH = 0.75f
        const val DREAM_MAX_ORBIT = 0.90f
        const val DREAM_MAX_WIDE = 0.66f
        const val DREAM_MAX_AZIMUTH = 0.95f
        const val VOICE_AZ_BODY_SCALE = 0.58f
        const val VOICE_AZ_HIGH_SCALE = 0.85f
        const val VOICE_ORBIT_SCALE = 0.95f
        const val VOICE_WIDE_SCALE = 0.94f
        const val WIDE_SOURCE_THRESHOLD = 0.70f
        /** sideMidRatio = sqrt(side/mid energy): 0.45 ~ 17 % side energy, 1.30 ~ 43 % side energy. */
        const val WIDE_SIDE_FULL = 0.45f
        const val WIDE_SIDE_ZERO = 1.30f
        const val WIDE_SCALE_MIN = 0.22f
        /** Request slews per 50 ms tick. */
        const val SLEW_ORBIT = 0.055f
        const val SLEW_WIDE = 0.055f
        const val SLEW_AZIMUTH = 0.050f
        const val SLEW_AZIMUTH_HIGH = 0.050f
        const val SLEW_DISTANCE = 0.045f
        const val SLEW_ELEVATION = 0.040f
        const val SLEW_WIDTH = 0.060f
        const val SLEW_AIR = 0.050f
        const val SLEW_REFLECTIONS = 0.050f
        const val SLEW_REVERB_DB = 1.30f
        const val REVERB_OFF_DB = -60f
        const val REVERB_MIN_DB = -20f
        const val REVERB_MAX_DB = -7f
        /** Reverb wet level (dB relative to the bass-free send) requested for a given depth 0..1. */
        fun reverbDbForDepth(depth: Float): Float =
            if (depth < 0.03f) REVERB_OFF_DB else (REVERB_MIN_DB + (REVERB_MAX_DB - REVERB_MIN_DB) * depth.coerceIn(0f, 1f))
        private const val TWO_PI = (2.0 * PI).toFloat()
    }

    val focusEngine = FocusEngineV026()
    val bass = BassIntelligenceV026()
    val guardian = AudioQualityGuardianV027(sampleRate)

    private var softSceneTrim = 1f
    private var softSceneNextMs = 0L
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
    private var cinePerspPhase = 0f
    private var buildState = 0f
    private val seedPhase = 0.37f
    // Output slew limiter (per tick): requests change progressively, the stage smooths further.
    private var swO = 0f
    private var swW = 0f
    private var saz = 0f
    private var sazH = 0f
    private var sdist = 0f
    private var selev = 0f
    private var swidth = 0f
    private var sair = 0f
    private var srefl = 0f
    private var srev = REVERB_OFF_DB

    var lastDirective: SpatialDirectiveV027 = SpatialDirectiveV027()
        private set

    fun reset() {
        style = null; firstValidAtMs = -1L; lastMs = -1L; lastEventSerial = 0L
        dropAtMs = -1L; breakAtMs = -1L; resumeAtMs = -1L; phraseAtMs = -1L
        dreamPhase = 0f; perspPhase = 0f; cinePhase = 0f; cinePerspPhase = 0f; buildState = 0f
        swO = 0f; swW = 0f; saz = 0f; sazH = 0f; sdist = 0f; selev = 0f
        swidth = 0f; sair = 0f; srefl = 0f; srev = REVERB_OFF_DB
        softSceneTrim = 1f; softSceneNextMs = 0L
        focusEngine.reset(); bass.reset(); guardian.reset()
        lastDirective = SpatialDirectiveV027()
    }

    fun stop(nowMs: Long, st: AtmosphereStyle, reason: String): SpatialDirectiveV027 {
        reset()
        style = st
        val d = SpatialDirectiveV027(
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
        telemetry: StageTelemetryV027?,
        nowMs: Long,
    ): SpatialDirectiveV027 {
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
        // Continuous scaling by source width: 1.0 up to side/mid 0.45, down to 0.22 at 1.30.
        val wideScale = ((WIDE_SIDE_ZERO - m.sideMidRatio) / (WIDE_SIDE_ZERO - WIDE_SIDE_FULL)).coerceIn(WIDE_SCALE_MIN, 1f)
        val orbitAtten = 0.72f + 0.28f * wideScale
        val wideAtten = 0.55f + 0.45f * wideScale

        if (silence) {
            swO = 0f; swW = 0f; saz = 0f; sazH = 0f; sdist = 0f; selev = 0f; swidth = 0f; sair = 0f; srefl = 0f; srev = REVERB_OFF_DB
            val d = SpatialDirectiveV027(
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
            SpatialMomentV026.BREAK, SpatialMomentV026.PHRASE_END -> 0.50f
            SpatialMomentV026.CALM -> 0.30f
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
            if (perspPhase < 0f) perspPhase += 1024f
            val cineActivity = when (moment) {
                SpatialMomentV026.VERSE, SpatialMomentV026.CHORUS, SpatialMomentV026.INSTRUMENTAL,
                SpatialMomentV026.RESUME, SpatialMomentV026.INTRO -> 1.0f
                SpatialMomentV026.BUILD -> 0.7f
                else -> 0.3f
            }
            cinePhase += (dtMs / 1000f) * CINE_BREATH_HZ * (0.70f + 0.60f * energy) * cineActivity
            if (cinePhase > 1024f) cinePhase -= 1024f
            cinePerspPhase += (dtMs / 1000f) * CINE_PERSP_HZ * (0.70f + 0.60f * energy) * max(0.45f, dreamActivity)
            if (cinePerspPhase > 1024f) cinePerspPhase -= 1024f
            if (cinePerspPhase < 0f) cinePerspPhase += 1024f
        }
        val u = dreamPhase - floor(dreamPhase)
        val u2 = perspPhase - floor(perspPhase)
        val u3 = (dreamPhase * 0.6180339f + seedPhase) - floor(dreamPhase * 0.6180339f + seedPhase)
        val s1 = sin(TWO_PI * u)
        val s2 = sin(TWO_PI * u2)
        val s3 = sin(TWO_PI * u3)
        val breath = 0.5f + 0.5f * sin(TWO_PI * cinePhase)
        val breathS = sin(TWO_PI * cinePhase)
        val cs = sin(TWO_PI * (cinePerspPhase - floor(cinePerspPhase)))

        // -------- strategy per identity (targets before gate / ceilings)
        var orbit = 0f; var wide = 0f; var az = 0f; var azH = 0f
        var dist = 0.25f; var elev = 0f; var width = 0.7f; var air = 0.4f; var refl = 0.5f
        var depth = 0.4f
        var movement = "Image stable (aucun mouvement)"
        when (st) {
            AtmosphereStyle.DIRECTOR -> {
                val chorusLike = moment == SpatialMomentV026.CHORUS || (energy >= 0.55f && instrumental)
                when {
                    moment == SpatialMomentV026.CALM -> {
                        orbit = 0.40f; wide = 0.46f; dist = 0.20f; width = 0.78f; air = 0.46f; refl = 0.50f; depth = 0.30f
                        movement = "Scène naturelle (calme) : pièce plus intime"
                    }
                    voiceProtect -> {
                        orbit = 0.44f; wide = 0.52f; dist = 0.24f; width = 0.86f; air = 0.52f; refl = 0.58f; depth = 0.42f
                        movement = "Image naturelle stable · voix au centre, scène autour"
                    }
                    chorusLike && !wideSource -> {
                        orbit = 0.50f; wide = 0.58f; dist = 0.30f; width = 0.96f; air = 0.62f; refl = 0.68f; depth = 0.62f
                        movement = "Ouverture naturelle (refrain / passage fort)"
                    }
                    moment == SpatialMomentV026.INSTRUMENTAL -> {
                        orbit = 0.48f; wide = 0.56f; dist = 0.28f; width = 0.92f; air = 0.58f; refl = 0.64f; depth = 0.54f
                        movement = "Largeur et profondeur adaptées (passage instrumental)"
                    }
                    else -> {
                        orbit = 0.46f; wide = 0.54f; dist = 0.26f; width = 0.90f; air = 0.56f; refl = 0.62f; depth = 0.46f
                        movement = "Image naturelle stable (aucun mouvement latéral)"
                    }
                }
                if (ctx.dense && wideSource) { orbit = min(orbit, 0.42f); wide = min(wide, 0.48f) }
                orbit *= orbitAtten; wide *= wideAtten
                az = 0f; azH = 0f; elev = 0f
            }
            AtmosphereStyle.CINEMATIC -> {
                val e = buildState.coerceIn(0f, 1f)
                var azBodyMax = 0.10f; var azHighMax = 0.28f
                when (moment) {
                    SpatialMomentV026.BUILD -> {
                        orbit = 0.58f + 0.24f * e; wide = 0.56f + 0.28f * e; dist = 0.46f - 0.22f * e; elev = 0.04f + 0.10f * e
                        width = 0.76f + 0.18f * e; air = 0.48f + 0.20f * e; refl = 0.50f + 0.24f * e; depth = 0.40f + 0.40f * e
                        azBodyMax = 0.10f + 0.16f * e; azHighMax = 0.22f + 0.36f * e
                        movement = "Expansion progressive (montée) : scène qui s'ouvre, se rapproche et bascule vers une nouvelle perspective"
                    }
                    SpatialMomentV026.DROP -> {
                        orbit = 0.88f; wide = 0.86f; dist = 0.62f; elev = 0.16f; width = 0.96f; air = 0.70f; refl = 0.76f; depth = 0.95f
                        azBodyMax = 0.30f; azHighMax = 0.72f
                        movement = "Ouverture large et profonde (drop / climax) · perspective élargie"
                    }
                    SpatialMomentV026.CHORUS -> {
                        orbit = 0.82f; wide = 0.82f; dist = 0.50f + 0.10f * breathS; elev = 0.10f * breathS
                        width = 0.92f; air = 0.64f; refl = 0.68f + 0.06f * breath; depth = 0.82f
                        azBodyMax = 0.24f; azHighMax = 0.60f
                        movement = "Ouverture (refrain) · respiration de profondeur · l'horizon aigu bascule lentement"
                    }
                    SpatialMomentV026.INSTRUMENTAL -> {
                        orbit = 0.78f; wide = 0.76f; dist = 0.46f + 0.08f * breathS; elev = 0.08f * breathS
                        width = 0.88f; air = 0.60f; refl = 0.64f; depth = 0.76f
                        azBodyMax = 0.28f; azHighMax = 0.64f
                        movement = "Scène large et profonde (passage instrumental) · respiration · horizon aigu mobile"
                    }
                    SpatialMomentV026.VERSE -> {
                        orbit = 0.68f; wide = 0.68f; dist = 0.38f + 0.08f * breathS; elev = 0.07f * breathS
                        width = 0.82f; air = 0.54f; refl = 0.58f; depth = 0.66f
                        azBodyMax = 0.16f; azHighMax = 0.40f
                        movement = "Scène ample (couplet) · respiration de profondeur · léger basculement de perspective"
                    }
                    SpatialMomentV026.RESUME -> {
                        orbit = 0.72f; wide = 0.72f; dist = 0.42f; elev = 0.06f; width = 0.84f; air = 0.56f; refl = 0.60f; depth = 0.70f
                        azBodyMax = 0.18f; azHighMax = 0.44f
                        movement = "Retour progressif (reprise) · perspective qui se réinstalle"
                    }
                    SpatialMomentV026.BREAK -> {
                        orbit = 0.36f; wide = 0.40f; dist = 0.24f; elev = 0f; width = 0.66f; air = 0.42f; refl = 0.44f; depth = 0.34f
                        azBodyMax = 0.08f; azHighMax = 0.18f
                        movement = "Recentrage (break) : scène concentrée"
                    }
                    SpatialMomentV026.CALM -> {
                        orbit = 0.46f; wide = 0.50f; dist = 0.28f; elev = 0f; width = 0.72f; air = 0.46f; refl = 0.50f; depth = 0.38f
                        azBodyMax = 0.08f; azHighMax = 0.16f
                        movement = "Image concentrée mais déjà ample (calme)"
                    }
                    SpatialMomentV026.PHRASE_END -> {
                        orbit = 0.62f; wide = 0.62f; dist = 0.40f; elev = 0f; width = 0.78f; air = 0.50f; refl = 0.56f; depth = 0.60f
                        azBodyMax = 0.12f; azHighMax = 0.34f
                        movement = "Transition douce (fin de phrase) : la perspective glisse"
                    }
                    SpatialMomentV026.INTRO, SpatialMomentV026.TRANSITION -> {
                        orbit = 0.54f; wide = 0.56f; dist = 0.36f; elev = 0.03f; width = 0.74f; air = 0.46f; refl = 0.52f; depth = 0.50f
                        azBodyMax = 0.10f; azHighMax = 0.28f
                        movement = "Ouverture mesurée"
                    }
                    else -> {
                        orbit = 0.52f; wide = 0.54f; dist = 0.34f; elev = 0f; width = 0.72f; air = 0.44f; refl = 0.50f; depth = 0.46f
                        azBodyMax = 0.10f; azHighMax = 0.28f
                    }
                }
                if (voiceProtect) {
                    orbit *= 0.90f; wide *= 0.92f; azBodyMax *= 0.60f; azHighMax *= 0.85f
                    movement += " · voix présente : basculement du corps très modéré, horizon aigu plus libre"
                }
                orbit *= orbitAtten; wide *= wideAtten
                val perspAtten = 0.78f + 0.22f * wideScale
                az = azBodyMax * cs * perspAtten
                azH = azHighMax * cs * perspAtten
            }
            AtmosphereStyle.DREAMSCAPE -> {
                val e = buildState.coerceIn(0f, 1f)
                var azMax = 0.45f
                when (moment) {
                    SpatialMomentV026.CHORUS, SpatialMomentV026.INSTRUMENTAL -> {
                        azMax = 0.95f; orbit = 0.88f; wide = 0.62f; dist = 0.55f; width = 0.86f; air = 0.52f; refl = 0.56f; depth = 0.82f
                        movement = "Orbite binaurale du morceau (gauche ↔ droite) · Depth Journey · Focus Rotation (aigu décalé)"
                    }
                    SpatialMomentV026.VERSE, SpatialMomentV026.RESUME, SpatialMomentV026.INTRO -> {
                        azMax = 0.72f; orbit = 0.78f; wide = 0.56f; dist = 0.42f; width = 0.76f; air = 0.46f; refl = 0.50f; depth = 0.68f
                        movement = "Orbite lente + Focus Rotation (bande aiguë décalée) · Perspective Shifting"
                    }
                    SpatialMomentV026.BUILD -> {
                        azMax = 0.58f + 0.34f * e; orbit = 0.62f + 0.24f * e; wide = 0.50f + 0.16f * e
                        dist = 0.36f + 0.24f * e; width = 0.70f + 0.14f * e; air = 0.42f + 0.12f * e; refl = 0.46f + 0.14f * e; depth = 0.48f + 0.34f * e
                        movement = "Orbite du morceau en expansion (montée)"
                    }
                    SpatialMomentV026.DROP -> {
                        azMax = 0.92f; orbit = 0.90f; wide = 0.66f; dist = 0.62f; width = 0.90f; air = 0.58f; refl = 0.62f; depth = 0.95f
                        movement = "Sphère large en mouvement (climax)"
                    }
                    SpatialMomentV026.BREAK, SpatialMomentV026.PHRASE_END -> {
                        azMax = 0.55f; orbit = 0.62f; wide = 0.52f; dist = 0.48f; width = 0.68f; air = 0.42f; refl = 0.46f; depth = 0.58f
                        movement = "Perspective Shifting (proche ↔ profond) · orbite ralentie"
                    }
                    SpatialMomentV026.CALM -> {
                        azMax = 0.30f; orbit = 0.48f; wide = 0.44f; dist = 0.30f; width = 0.60f; air = 0.34f; refl = 0.38f; depth = 0.38f
                        movement = "Recentrage lent (calme) · respiration d'orbite"
                    }
                    else -> {
                        movement = "Orbite binaurale du morceau (gauche ↔ droite) · Focus Rotation"
                    }
                }
                if (voiceProtect) {
                    orbit *= VOICE_ORBIT_SCALE; wide *= VOICE_WIDE_SCALE
                    movement += " · voix présente : mobilité modérée (bande voix ×%.2f), jamais verrouillée au centre".format(VOICE_AZ_BODY_SCALE)
                }
                orbit *= orbitAtten; wide *= wideAtten
                azMax *= (0.78f + 0.22f * wideScale)
                val azHighScale = if (voiceProtect) VOICE_AZ_HIGH_SCALE else 1f
                // Main orbit (body/voice band): organic two-sine path. High band: golden-ratio path
                // (different speed and phase) = Focus Rotation without any source separation.
                az = azMax * (0.72f * s1 + 0.28f * s2)
                azH = azMax * (0.58f * s3 + 0.42f * s2) * azHighScale
                dist = dist * (0.78f + 0.14f * s2 + 0.08f * cos(TWO_PI * u + 0.6f))
                elev = 0.16f * s3
                width = width * (0.86f + 0.14f * s3)
                air = air * (0.86f - 0.14f * s2)
                refl = refl * (0.86f + 0.14f * s1)
                depth = (depth + 0.06f * s2).coerceIn(0f, 1f)
            }
        }

        // -------- prudence gate + ceilings
        val g = gate
        orbit *= g; wide *= g; az *= g; azH *= g
        val depthEff = depth * g
        val rawOrbit = orbit; val rawWide = wide; val rawAz = az; val rawAzH = azH
        when (st) {
            AtmosphereStyle.DIRECTOR -> {
                orbit = orbit.coerceIn(0f, DIRECTOR_MAX_ORBIT); wide = wide.coerceIn(0f, DIRECTOR_MAX_WIDE)
                az = 0f; azH = 0f; elev = 0f
            }
            AtmosphereStyle.CINEMATIC -> {
                orbit = orbit.coerceIn(0f, CINE_MAX_ORBIT); wide = wide.coerceIn(0f, CINE_MAX_WIDE)
                az = az.coerceIn(-CINE_MAX_AZ_BODY, CINE_MAX_AZ_BODY); azH = azH.coerceIn(-CINE_MAX_AZ_HIGH, CINE_MAX_AZ_HIGH)
            }
            AtmosphereStyle.DREAMSCAPE -> {
                orbit = orbit.coerceIn(0f, DREAM_MAX_ORBIT); wide = wide.coerceIn(0f, DREAM_MAX_WIDE)
                az = az.coerceIn(-DREAM_MAX_AZIMUTH, DREAM_MAX_AZIMUTH); azH = azH.coerceIn(-DREAM_MAX_AZIMUTH, DREAM_MAX_AZIMUTH)
            }
        }
        dist = dist.coerceIn(0f, 0.90f); elev = elev.coerceIn(-0.30f, 0.30f)
        val ceilingLimited = rawOrbit > orbit + 0.002f || rawWide > wide + 0.002f || abs(rawAz) > abs(az) + 0.002f || abs(rawAzH) > abs(azH) + 0.002f
        width = width.coerceIn(0f, 1f); air = air.coerceIn(0f, 1f); refl = refl.coerceIn(0f, 1f)

        // -------- Bass Intelligence (common, correction only: 0 dB or gentle cut, never a boost)
        var bassGain = bass.gainDb(ba)
        val bassReason = bass.reason(ba, bassGain)

        // -------- Audio Quality Guardian flags / veto
        var neutral = false
        val veto = rep.veto
        var guardFlags = 0
        if (rep.vetoSide || rep.vetoScene) {
            if (rep.vetoSide) guardFlags = guardFlags or SpatialDirectiveV027.GUARD_WIDTH
            if (rep.vetoScene) guardFlags = guardFlags or SpatialDirectiveV027.GUARD_FOCUS
            if (!veto) {
                // Soft flag: slow adaptive trim of the scene (×0.86 every 350 ms), never per tick and
                // never a neutral fallback, so the stage settles at the strongest setting inside limits.
                if (nowMs >= softSceneNextMs) {
                    softSceneTrim = max(0.35f, softSceneTrim * 0.86f)
                    softSceneNextMs = nowMs + 350L
                }
                orbit *= softSceneTrim; wide *= (0.5f + 0.5f * softSceneTrim)
                az *= (0.5f + 0.5f * softSceneTrim); azH *= (0.5f + 0.5f * softSceneTrim)
            }
        } else if (nowMs >= softSceneNextMs) {
            if (softSceneTrim < 1f) softSceneTrim = min(1f, softSceneTrim + 0.015f)
            softSceneNextMs = nowMs + 350L
        }
        if (rep.vetoBass) { guardFlags = guardFlags or SpatialDirectiveV027.GUARD_BASS; bassGain = 0f }
        if (veto) {
            neutral = true
            orbit = 0f; wide = 0f; az = 0f; azH = 0f; bassGain = 0f
        }
        if (gate <= 0.01f || (orbit < 0.005f && wide < 0.005f && abs(az) < 0.005f && abs(azH) < 0.005f && abs(bassGain) < 0.05f)) {
            neutral = true
        }

        // -------- request shaping: neutral / veto drop to zero at once; normal requests slew per tick.
        var revDb = if (neutral || veto) REVERB_OFF_DB else reverbDbForDepth(depthEff)
        if (veto || neutral) {
            swO = 0f; swW = 0f; saz = 0f; sazH = 0f; sdist = 0f; selev = 0f
            swidth = 0f; sair = 0f; srefl = 0f; srev = REVERB_OFF_DB
            orbit = 0f; wide = 0f; az = 0f; azH = 0f; elev = 0f; revDb = REVERB_OFF_DB
            if (neutral && st != AtmosphereStyle.DIRECTOR) {
                // keep a neutral, well-defined state; no scene request survives a neutral tick
            }
        } else {
            swO = sway(swO, orbit, SLEW_ORBIT); swW = sway(swW, wide, SLEW_WIDE)
            saz = sway(saz, az, SLEW_AZIMUTH); sazH = sway(sazH, azH, SLEW_AZIMUTH_HIGH)
            sdist = sway(sdist, dist, SLEW_DISTANCE); selev = sway(selev, elev, SLEW_ELEVATION)
            swidth = sway(swidth, width, SLEW_WIDTH); sair = sway(sair, air, SLEW_AIR); srefl = sway(srefl, refl, SLEW_REFLECTIONS)
            srev = sway(srev, revDb, SLEW_REVERB_DB)
            orbit = swO; wide = swW; az = saz; azH = sazH; dist = sdist; elev = selev
            width = swidth; air = sair; refl = srefl; revDb = srev
            if (depthEff < 0.03f && revDb < -55f) revDb = REVERB_OFF_DB
        }
        val reason = when {
            neutral && veto -> rep.reason
            observing -> "Observation initiale : le morceau s'installe, aucun traitement spatial"
            neutral -> "Moment peu confiant (${(momConf * 100).toInt()} %) : traitement neutre préféré"
            st == AtmosphereStyle.DIRECTOR -> "DIRECTOR · $movement · orbite %.2f · largeur %.2f · distance %.2f · réverb %.1f dB · %s".format(
                orbit, wide, dist, revDb, if (voiceProtect) "voix au centre (aucun mouvement latéral)" else "image naturelle",
            )
            st == AtmosphereStyle.CINEMATIC -> "CINEMATIC · $movement · orbite %.2f · largeur %.2f · distance %.2f · élévation %+.2f · réverb %.1f dB".format(
                orbit, wide, dist, elev, revDb,
            )
            else -> "DREAMSCAPE · $movement · azimut %+.2f (corps/voix) / %+.2f (aigu) · orbite %.2f · largeur %.2f · distance %.2f · élévation %+.2f · réverb %.1f dB".format(
                az, azH, orbit, wide, dist, elev, revDb,
            )
        }
        val dOut = SpatialDirectiveV027(
            style = st, active = true, orbitMix = orbit, wideMix = wide, azimuth = az, azimuthHigh = azH,
            distance = dist, elevation = elev, width = width, air = air, reflections = refl,
            reverbDb = revDb, bassTrimDb = bassGain, protectVoice = voiceProtect,
            components = SpatialDirectiveV027.COMPONENT_ALL, neutral = neutral, guardianVeto = veto,
            guardianFlags = guardFlags, rawOrbitMix = rawOrbit, rawWideMix = rawWide, rawAzimuth = rawAz,
            rawAzimuthHigh = rawAzH, trimFactor = softSceneTrim, ceilingLimited = ceilingLimited, focusElement = focus.primary, focusLevel = focus.level,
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
 * v0.27 — control-thread system: event detector (v0.23, reused), profile analyzer (v0.24, reused)
 * and the v0.27 spatial director. Mirrors [SmartSpatialSystemV026] without any cue: it never
 * produces a sound, only a [SpatialDirectiveV027]. No sound from the 59-sound library can be
 * triggered from this path.
 */
class SmartSpatialSystemV027(private val sampleRate: Int = 48000) {
    val detector = MusicEventDetectorV023()
    val analyzer = MusicProfileAnalyzerV024()
    val director = SmartSpatialDirectorV027(sampleRate)
    var lastSnapshot: DetectorSnapshot? = null
        private set
    var lastContext: MusicalContextV024 = MusicalContextV024()
        private set
    var lastDirective: SpatialDirectiveV027 = SpatialDirectiveV027()
        private set
    private var wasActive = false

    fun reset() {
        detector.reset(); analyzer.reset(); director.reset()
        lastSnapshot = null; lastContext = MusicalContextV024(); lastDirective = SpatialDirectiveV027()
        wasActive = false
    }

    fun stop(nowMs: Long, style: AtmosphereStyle, reason: String): SpatialDirectiveV027 {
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
        telemetry: StageTelemetryV027?,
        nowMs: Long,
    ): SpatialDirectiveV027 {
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
