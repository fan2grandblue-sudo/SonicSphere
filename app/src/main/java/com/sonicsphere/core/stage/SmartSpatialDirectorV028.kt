package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.smart.AnalysisMetrics
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * v0.28 — immutable directive produced by [SmartSpatialDirectorV028] on the control thread and
 * applied to the music by [MusicSpatialStageV028] on the audio thread. No added sound: every
 * field describes a transformation of the music signal itself through the existing spatial
 * engines.
 *
 * Field meanings:
 *  - [orbitMix] / [wideMix]: wet weights of the orbit layers (SpatialUnit body + high bands) and
 *    of the wide layer (ImmersiveUnit). dry gain = max(0, 1 − orbitMix − wideMix), as in the old
 *    spatial modes' parallel blend;
 *  - [azimuth] / [azimuthHigh]: normalised orbit azimuth (-1..1) of the body/voice band and of
 *    the high band (> 1.4 kHz); 0 = centre;
 *  - [sideBoostDb]: v0.28 linear gain in dB on the side (L−R)/2 of the bass-free scene after the
 *    mix and before the bass is added back (0..+9 dB; 0 = no width boost);
 *  - [distance] (0..1) / [elevation] (-1..1): SpatialUnit distance (attenuation + air absorption)
 *    and elevation cue (high-band tilt);
 *  - [width] / [air] / [reflections]: ImmersiveUnit controls;
 *  - [reverbDb]: ReverbUnit wet level in dB relative to the bass-free send (-60 = off);
 *  - [bassTrimDb]: always <= 0 (Bass Intelligence common, never a boost).
 */
data class SpatialDirectiveV028(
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
    /** v0.28: side (L-R)/2 gain of the bass-free scene in dB (width stage, 0..+9 dB). */
    val sideBoostDb: Float = 0f,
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
        /** v0.28 side-boost width stage (bass-free scene only). */
        const val COMPONENT_WIDTH = 32
        const val COMPONENT_ALL = 63
        const val GUARD_FOCUS = 1
        const val GUARD_WIDTH = 2
        const val GUARD_BASS = 4
    }

    /** Keeps only [componentMask] components (A/B bench: orbit only, wide only, depth only, bass only). */
    fun only(componentMask: Int): SpatialDirectiveV028 = copy(components = components and componentMask)
}

/**
 * v0.28 — musical spatial director of the three SMART identities (control thread only,
 * deterministic, no added sound).
 *
 * Audit of v0.27 (docs/AUDIT_V028.md): every request of v0.27 was actually applied, but the
 * result stayed far behind the old 4D/8D modes: DIRECTOR was static, CINEMATIC's body azimuth was
 * capped at ±0.32 (and ±0.19 with a voice), DREAMSCAPE's body path peaked at ±0.95 at a slow
 * 0.085 Hz on a 60 %-HRTF engine, and the ImmersiveUnit wide layer only added 1–2 dB of side.
 * v0.28 keeps the v0.27 analysis (events v0.23, profile v0.24, Focus Engine, Bass Intelligence)
 * and the same protection architecture, but drives the stage with clearly stronger, clearly
 * different requests:
 *
 *  - DIRECTOR — natural, clearly spatial and gently mobile: orbit wet 0.46–0.56 + wide wet
 *    0.44–0.50 (dry share 0–10 %), width 0.80–1.0, air 0.48–0.66, reflections 0.52–0.72, reverb
 *    −18…−11 dB, side boost +3.2 dB. A slow lateral breathing at 0.060 Hz moves the body/voice
 *    band up to ±0.15 with voice (±0.22 without) and the high band up to ±0.42, with a small
 *    distance/elevation breathing: present, never spectacular.
 *  - CINEMATIC — intense immersion and changing perspective: orbit wet 0.66–0.92 + wide wet
 *    0.60–0.82 (dry 0), side boost +5.2 dB, reverb depth 0.48–0.96 (−16…−6.5 dB). A slow
 *    perspective sway (0.068 Hz, ~13 s period) swings the body/voice band up to ±0.44–0.80
 *    (±0.24–0.44 with voice), the high band up to ±0.68–1.0 plus a small faster shimmer, with
 *    a depth breathing and moment-driven transitions (build opens and closes in, drop opens
 *    wide and swings hard, break recentres). ITD up to ~0.33 ms body / 0.41 ms high.
 *  - DREAMSCAPE — full orbit and spatial exploration: orbit wet 0.70–0.94 + wide wet 0.56–0.68,
 *    side boost +5.6 dB, an organic two-sine body orbit at 0.125 Hz (up to ±1.0; ×0.55 under
 *    vocal protection = ±0.55, so the voice still travels without being thrown around), a
 *    golden-ratio high-band path up to ±0.90–1.0 = Focus Rotation, distance journey
 *    0.38–0.68 × (0.76 + 0.16 s2 + 0.08 cos), elevation drift ±0.20.
 *
 * The bass band (< 180 Hz) is never in the orbit, never widened and never sent to the room: it
 * stays dry at its original L/R balance and only receives the common Bass Intelligence cut
 * (0 dB or up to −1.2 dB when heavy, never a boost).
 *
 * Prudence: 0.8 s observation window, confidence gate, all requests slew-limited per tick; the
 * guardian can veto everything (short neutral hold) or trim the scene slowly (including the side
 * boost, which is reduced in dB with the same trim factor).
 */
class SmartSpatialDirectorV028(private val sampleRate: Int = 48000) {
    companion object {
        const val OBSERVATION_MS = 800L
        const val DROP_TAU_S = 2.2f
        const val BREAK_TAU_S = 1.4f
        const val PHRASE_TAU_S = 1.4f
        const val RESUME_TAU_S = 1.6f
        const val ORBIT_HZ = 0.125f
        const val PERSPECTIVE_HZ = 0.034f
        const val CINE_BREATH_HZ = 0.050f
        /** Lateral perspective sway of CINEMATIC (whole body band + high band), ~13 s period at full energy. */
        const val CINE_PERSP_HZ = 0.068f
        /** Gentle lateral breathing of DIRECTOR (~17 s period): subtle but real mobility. */
        const val DIR_HZ = 0.060f
        // Maxima reellement demandes (apres portes et attenuation master large).
        const val DIRECTOR_MAX_ORBIT = 0.62f
        const val DIRECTOR_MAX_WIDE = 0.46f
        const val DIRECTOR_MAX_AZ_BODY = 0.24f
        const val DIRECTOR_MAX_AZ_HIGH = 0.46f
        const val CINE_MAX_ORBIT = 0.68f
        const val CINE_MAX_WIDE = 0.46f
        const val CINE_MAX_AZ_BODY = 0.80f
        const val CINE_MAX_AZ_HIGH = 1.00f
        const val DREAM_MAX_ORBIT = 0.72f
        const val DREAM_MAX_WIDE = 0.46f
        const val DREAM_MAX_AZIMUTH = 1.00f
        const val VOICE_AZ_BODY_SCALE = 0.55f
        const val VOICE_AZ_HIGH_SCALE = 0.90f
        const val VOICE_ORBIT_SCALE = 0.97f
        const val VOICE_WIDE_SCALE = 0.95f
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
        const val SLEW_SIDE_DB = 0.60f
        const val REVERB_OFF_DB = -60f
        const val REVERB_MIN_DB = -22f
        const val REVERB_MAX_DB = -6f
        /** v0.28 silence gate: only a real near-digital pause (< -68 dBFS for 0.6 s) turns the stage neutral. */
        const val SILENCE_HOP_DB = -68f
        const val SILENCE_HOLD_MS = 600L
        /** Reverb wet level (dB relative to the bass-free send) requested for a given depth 0..1. */
        fun reverbDbForDepth(depth: Float): Float =
            if (depth < 0.03f) REVERB_OFF_DB else (REVERB_MIN_DB + (REVERB_MAX_DB - REVERB_MIN_DB) * depth.coerceIn(0f, 1f))
        private const val TWO_PI = (2.0 * PI).toFloat()
    }

    val focusEngine = FocusEngineV026()
    val bass = BassIntelligenceV026()
    val guardian = AudioQualityGuardianV028(sampleRate)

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
    private var dirPhase = 0f
    private var buildState = 0f
    private var quietMs = 0L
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
    private var sside = 0f

    var lastDirective: SpatialDirectiveV028 = SpatialDirectiveV028()
        private set

    fun reset() {
        style = null; firstValidAtMs = -1L; lastMs = -1L; lastEventSerial = 0L
        dropAtMs = -1L; breakAtMs = -1L; resumeAtMs = -1L; phraseAtMs = -1L
        dreamPhase = 0f; perspPhase = 0f; cinePhase = 0f; cinePerspPhase = 0f; dirPhase = 0f; buildState = 0f; quietMs = 0L
        swO = 0f; swW = 0f; saz = 0f; sazH = 0f; sdist = 0f; selev = 0f
        swidth = 0f; sair = 0f; srefl = 0f; srev = REVERB_OFF_DB; sside = 0f
        softSceneTrim = 1f; softSceneNextMs = 0L
        focusEngine.reset(); bass.reset(); guardian.reset()
        lastDirective = SpatialDirectiveV028()
    }

    fun stop(nowMs: Long, st: AtmosphereStyle, reason: String): SpatialDirectiveV028 {
        reset()
        style = st
        val d = SpatialDirectiveV028(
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
        telemetry: StageTelemetryV028?,
        nowMs: Long,
    ): SpatialDirectiveV028 {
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
        // v0.28 silence gate: only a real near-digital pause turns the stage neutral. The v0.27
        // rule (detector silence / m.silenceMs, built on -55 dBFS hops) switched to neutral inside
        // quiet passages and between percussive hits (bench: 29 % active on dynamic_transitions,
        // 48 % on orchestra_crescendo, 59 % on drums_perc, with ramps around the -55 dBFS threshold).
        if (m.rmsDb < SILENCE_HOP_DB) quietMs = min(4000L, quietMs + dtMs) else quietMs = 0L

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
        val silence = quietMs >= SILENCE_HOLD_MS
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
            swO = 0f; swW = 0f; saz = 0f; sazH = 0f; sdist = 0f; selev = 0f; swidth = 0f; sair = 0f; srefl = 0f; srev = REVERB_OFF_DB; sside = 0f
            val d = SpatialDirectiveV028(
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
            val dirActivity = when (moment) {
                SpatialMomentV026.BUILD, SpatialMomentV026.DROP, SpatialMomentV026.CHORUS, SpatialMomentV026.INSTRUMENTAL -> 1.0f
                SpatialMomentV026.CALM -> 0.55f
                else -> 0.80f
            }
            dirPhase += (dtMs / 1000f) * DIR_HZ * (0.75f + 0.45f * energy) * dirActivity
            if (dirPhase > 1024f) dirPhase -= 1024f
            if (dirPhase < 0f) dirPhase += 1024f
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
        val du = dirPhase - floor(dirPhase)
        val ds = sin(TWO_PI * du)
        val ds2 = sin(TWO_PI * ((dirPhase * 1.31f + 0.21f) - floor(dirPhase * 1.31f + 0.21f)))

        // -------- strategy per identity (targets before gate / ceilings)
        var orbit = 0f; var wide = 0f; var az = 0f; var azH = 0f
        var dist = 0.25f; var elev = 0f; var width = 0.7f; var air = 0.4f; var refl = 0.5f
        var depth = 0.4f
        var sideDb = 0f
        var movement = "Image stable (aucun mouvement)"
        when (st) {
            AtmosphereStyle.DIRECTOR -> {
                val chorusLike = moment == SpatialMomentV026.CHORUS || (energy >= 0.55f && instrumental)
                when {
                    moment == SpatialMomentV026.CALM -> {
                        orbit = 0.50f; wide = 0.42f; dist = 0.28f; width = 0.80f; air = 0.48f; refl = 0.52f; depth = 0.42f
                        movement = "Scène naturelle (calme) : pièce plus intime, léger balancement"
                    }
                    voiceProtect -> {
                        orbit = 0.55f; wide = 0.42f; dist = 0.32f; width = 0.88f; air = 0.54f; refl = 0.60f; depth = 0.52f
                        movement = "Image naturelle · voix présente, scène large et profonde autour d'elle, léger balancement"
                    }
                    chorusLike && !wideSource -> {
                        orbit = 0.60f; wide = 0.40f; dist = 0.38f; width = 1.0f; air = 0.66f; refl = 0.72f; depth = 0.72f
                        movement = "Ouverture naturelle (refrain / passage fort) · scène large, profonde, légèrement mobile"
                    }
                    moment == SpatialMomentV026.INSTRUMENTAL -> {
                        orbit = 0.58f; wide = 0.40f; dist = 0.36f; width = 0.96f; air = 0.62f; refl = 0.68f; depth = 0.64f
                        movement = "Largeur et profondeur adaptées (passage instrumental) · léger balancement"
                    }
                    else -> {
                        orbit = 0.56f; wide = 0.42f; dist = 0.33f; width = 0.92f; air = 0.58f; refl = 0.64f; depth = 0.56f
                        movement = "Image naturelle · scène large et profonde, léger balancement latéral"
                    }
                }
                if (ctx.dense && wideSource) { orbit = min(orbit, 0.54f); wide = min(wide, 0.42f) }
                orbit *= orbitAtten; wide *= wideAtten
                az = 0.22f * ds * (0.75f + 0.25f * wideScale)
                if (voiceProtect) az *= 0.70f
                azH = 0.42f * ds2 * (0.75f + 0.25f * wideScale)
                dist = dist + 0.07f * ds2
                elev = 0.05f * ds
                sideDb = 2.8f
            }

            AtmosphereStyle.CINEMATIC -> {
                val e = buildState.coerceIn(0f, 1f)
                var azBodyMax = 0.40f; var azHighMax = 0.62f
                when (moment) {
                    SpatialMomentV026.BUILD -> {
                        orbit = 0.58f + 0.08f * e; wide = 0.36f + 0.04f * e; dist = 0.50f - 0.16f * e; elev = 0.05f + 0.12f * e
                        width = 0.80f + 0.20f * e; air = 0.50f + 0.22f * e; refl = 0.52f + 0.26f * e; depth = 0.48f + 0.40f * e
                        azBodyMax = 0.34f + 0.40f * e; azHighMax = 0.58f + 0.42f * e
                        movement = "Expansion progressive (montée) : la scène s'ouvre, se rapproche et bascule vers une nouvelle perspective"
                    }
                    SpatialMomentV026.DROP -> {
                        orbit = 0.66f; wide = 0.34f; dist = 0.68f; elev = 0.18f; width = 0.98f; air = 0.72f; refl = 0.78f; depth = 0.96f
                        azBodyMax = 0.80f; azHighMax = 1.0f
                        movement = "Ouverture large et profonde (drop / climax) · la scène bascule franchement d'un côté à l'autre"
                    }
                    SpatialMomentV026.CHORUS -> {
                        orbit = 0.64f; wide = 0.36f; dist = 0.58f + 0.12f * breathS; elev = 0.12f * breathS
                        width = 0.96f; air = 0.68f; refl = 0.72f + 0.06f * breath; depth = 0.86f
                        azBodyMax = 0.62f; azHighMax = 0.88f
                        movement = "Ouverture (refrain) · grande bascule latérale lente · respiration de profondeur · l'horizon aigu suit et dépasse le corps"
                    }
                    SpatialMomentV026.INSTRUMENTAL -> {
                        orbit = 0.64f; wide = 0.36f; dist = 0.54f + 0.10f * breathS; elev = 0.10f * breathS
                        width = 0.94f; air = 0.66f; refl = 0.70f; depth = 0.82f
                        azBodyMax = 0.68f; azHighMax = 0.92f
                        movement = "Scène large et profonde (passage instrumental) · bascule latérale lente · respiration"
                    }
                    SpatialMomentV026.VERSE -> {
                        orbit = 0.60f; wide = 0.36f; dist = 0.46f + 0.10f * breathS; elev = 0.09f * breathS
                        width = 0.88f; air = 0.60f; refl = 0.64f; depth = 0.72f
                        azBodyMax = 0.44f; azHighMax = 0.68f
                        movement = "Scène ample (couplet) · bascule latérale lente · respiration de profondeur"
                    }
                    SpatialMomentV026.RESUME -> {
                        orbit = 0.62f; wide = 0.36f; dist = 0.50f; elev = 0.08f; width = 0.90f; air = 0.62f; refl = 0.66f; depth = 0.76f
                        azBodyMax = 0.48f; azHighMax = 0.72f
                        movement = "Retour progressif (reprise) · la perspective se réinstalle et bascule"
                    }
                    SpatialMomentV026.PHRASE_END -> {
                        orbit = 0.58f; wide = 0.36f; dist = 0.46f; elev = 0.05f; width = 0.84f; air = 0.58f; refl = 0.62f; depth = 0.66f
                        azBodyMax = 0.36f; azHighMax = 0.58f
                        movement = "Transition douce (fin de phrase) : la perspective glisse vers le côté"
                    }
                    SpatialMomentV026.BREAK -> {
                        orbit = 0.52f; wide = 0.44f; dist = 0.30f; elev = 0.02f; width = 0.72f; air = 0.46f; refl = 0.50f; depth = 0.40f
                        azBodyMax = 0.24f; azHighMax = 0.42f
                        movement = "Recentrage (break) : scène concentrée, mouvement ralenti"
                    }
                    SpatialMomentV026.CALM -> {
                        orbit = 0.52f; wide = 0.44f; dist = 0.34f; elev = 0.02f; width = 0.78f; air = 0.50f; refl = 0.54f; depth = 0.44f
                        azBodyMax = 0.24f; azHighMax = 0.40f
                        movement = "Image concentrée mais ample (calme) · lente bascule"
                    }
                    SpatialMomentV026.INTRO, SpatialMomentV026.TRANSITION -> {
                        orbit = 0.58f; wide = 0.38f; dist = 0.44f; elev = 0.05f; width = 0.80f; air = 0.50f; refl = 0.56f; depth = 0.58f
                        azBodyMax = 0.34f; azHighMax = 0.52f
                        movement = "Ouverture mesurée · la scène s'installe et bascule lentement"
                    }
                    else -> {
                        orbit = 0.56f; wide = 0.38f; dist = 0.42f; elev = 0.04f; width = 0.80f; air = 0.50f; refl = 0.56f; depth = 0.56f
                        azBodyMax = 0.34f; azHighMax = 0.52f
                    }
                }
                if (voiceProtect) {
                    orbit *= 0.92f; wide *= 0.94f; azBodyMax *= 0.55f; azHighMax *= 0.88f
                    movement += " · voix présente : basculement du corps modéré, horizon aigu plus libre"
                }
                orbit *= orbitAtten; wide *= wideAtten
                val perspAtten = 0.80f + 0.20f * wideScale
                az = azBodyMax * cs * perspAtten
                azH = (azHighMax * cs + 0.12f * sin(TWO_PI * 2.0f * (cinePhase - floor(cinePhase)))) * perspAtten
                sideDb = 4.2f
            }
            AtmosphereStyle.DREAMSCAPE -> {
                val e = buildState.coerceIn(0f, 1f)
                var azMax = 0.62f
                when (moment) {
                    SpatialMomentV026.CHORUS, SpatialMomentV026.INSTRUMENTAL -> {
                        azMax = 1.0f; orbit = 0.66f; wide = 0.34f; dist = 0.60f; width = 0.90f; air = 0.56f; refl = 0.60f; depth = 0.86f
                        movement = "Orbite binaurale complète du morceau (gauche ↔ droite) · Depth Journey · Focus Rotation (aigu décalé)"
                    }
                    SpatialMomentV026.VERSE, SpatialMomentV026.RESUME, SpatialMomentV026.INTRO -> {
                        azMax = 0.88f; orbit = 0.64f; wide = 0.34f; dist = 0.52f; width = 0.84f; air = 0.52f; refl = 0.56f; depth = 0.76f
                        movement = "Orbite binaurale + Focus Rotation (bande aiguë décalée) · Perspective Shifting"
                    }
                    SpatialMomentV026.BUILD -> {
                        azMax = 0.70f + 0.30f * e; orbit = 0.58f + 0.08f * e; wide = 0.34f + 0.04f * e
                        dist = 0.44f + 0.20f * e; width = 0.78f + 0.12f * e; air = 0.48f + 0.10f * e; refl = 0.50f + 0.12f * e; depth = 0.56f + 0.32f * e
                        movement = "Orbite du morceau en expansion (montée) : le mouvement s'installe"
                    }
                    SpatialMomentV026.DROP -> {
                        azMax = 0.98f; orbit = 0.68f; wide = 0.32f; dist = 0.68f; width = 0.94f; air = 0.60f; refl = 0.64f; depth = 0.96f
                        movement = "Sphère large en pleine rotation (climax) : orbite complète et profondeur maximale"
                    }
                    SpatialMomentV026.BREAK, SpatialMomentV026.PHRASE_END -> {
                        azMax = 0.72f; orbit = 0.56f; wide = 0.40f; dist = 0.54f; width = 0.76f; air = 0.48f; refl = 0.52f; depth = 0.66f
                        movement = "Perspective Shifting (proche ↔ profond) · orbite ralentie mais toujours présente"
                    }
                    SpatialMomentV026.CALM -> {
                        azMax = 0.46f; orbit = 0.52f; wide = 0.44f; dist = 0.38f; width = 0.68f; air = 0.40f; refl = 0.44f; depth = 0.48f
                        movement = "Orbite lente et ample (calme) · respiration d'orbite"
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
                azMax *= (0.80f + 0.20f * wideScale)
                val azHighScale = if (voiceProtect) VOICE_AZ_HIGH_SCALE else 1f
                // Main orbit (body/voice band): organic two-sine path (*0.55 under vocal protection so
                // the voice still travels, moderately, and is never locked to the centre). High band:
                // golden-ratio path (different speed and phase) = Focus Rotation, no source separation.
                az = azMax * (0.72f * s1 + 0.28f * s2) * (if (voiceProtect) VOICE_AZ_BODY_SCALE else 1f)
                azH = azMax * (0.58f * s3 + 0.42f * s2) * azHighScale
                dist = dist * (0.76f + 0.16f * s2 + 0.08f * cos(TWO_PI * u + 0.6f))
                elev = 0.20f * s3
                width = width * (0.86f + 0.14f * s3)
                air = air * (0.86f - 0.14f * s2)
                refl = refl * (0.86f + 0.14f * s1)
                depth = (depth + 0.06f * s2).coerceIn(0f, 1f)
                sideDb = 4.6f
            }
        }

        // -------- prudence gate + ceilings
        val g = gate
        orbit *= g; wide *= g; az *= g; azH *= g; sideDb *= g
        val depthEff = depth * g
        val rawOrbit = orbit; val rawWide = wide; val rawAz = az; val rawAzH = azH; val rawSideDb0 = sideDb
        when (st) {
            AtmosphereStyle.DIRECTOR -> {
                orbit = orbit.coerceIn(0f, DIRECTOR_MAX_ORBIT); wide = wide.coerceIn(0f, DIRECTOR_MAX_WIDE)
                az = az.coerceIn(-DIRECTOR_MAX_AZ_BODY, DIRECTOR_MAX_AZ_BODY); azH = azH.coerceIn(-DIRECTOR_MAX_AZ_HIGH, DIRECTOR_MAX_AZ_HIGH)
                sideDb = sideDb.coerceIn(0f, 3.4f)
            }
            AtmosphereStyle.CINEMATIC -> {
                orbit = orbit.coerceIn(0f, CINE_MAX_ORBIT); wide = wide.coerceIn(0f, CINE_MAX_WIDE)
                az = az.coerceIn(-CINE_MAX_AZ_BODY, CINE_MAX_AZ_BODY); azH = azH.coerceIn(-CINE_MAX_AZ_HIGH, CINE_MAX_AZ_HIGH)
                sideDb = sideDb.coerceIn(0f, 5.0f)
            }
            AtmosphereStyle.DREAMSCAPE -> {
                orbit = orbit.coerceIn(0f, DREAM_MAX_ORBIT); wide = wide.coerceIn(0f, DREAM_MAX_WIDE)
                az = az.coerceIn(-DREAM_MAX_AZIMUTH, DREAM_MAX_AZIMUTH); azH = azH.coerceIn(-DREAM_MAX_AZIMUTH, DREAM_MAX_AZIMUTH)
                sideDb = sideDb.coerceIn(0f, 5.2f)
            }
        }
        dist = dist.coerceIn(0f, 0.90f); elev = elev.coerceIn(-0.30f, 0.30f)
        val ceilingLimited = rawOrbit > orbit + 0.002f || rawWide > wide + 0.002f || abs(rawAz) > abs(az) + 0.002f || abs(rawAzH) > abs(azH) + 0.002f || rawSideDb0 > sideDb + 0.001f
        width = width.coerceIn(0f, 1f); air = air.coerceIn(0f, 1f); refl = refl.coerceIn(0f, 1f)

        // -------- Bass Intelligence (common, correction only: 0 dB or gentle cut, never a boost)
        var bassGain = bass.gainDb(ba)
        val bassReason = bass.reason(ba, bassGain)

        // -------- Audio Quality Guardian flags / veto
        var neutral = false
        val veto = rep.veto
        var guardFlags = 0
        if (rep.vetoSide || rep.vetoScene) {
            if (rep.vetoSide) guardFlags = guardFlags or SpatialDirectiveV028.GUARD_WIDTH
            if (rep.vetoScene) guardFlags = guardFlags or SpatialDirectiveV028.GUARD_FOCUS
            if (!veto) {
                // Soft flag: slow adaptive trim of the scene (×0.86 every 350 ms), never per tick and
                // never a neutral fallback, so the stage settles at the strongest setting inside limits.
                if (nowMs >= softSceneNextMs) {
                    softSceneTrim = max(0.35f, softSceneTrim * 0.86f)
                    softSceneNextMs = nowMs + 350L
                }
                orbit *= softSceneTrim; wide *= (0.5f + 0.5f * softSceneTrim)
                az *= (0.5f + 0.5f * softSceneTrim); azH *= (0.5f + 0.5f * softSceneTrim)
                sideDb = max(0f, sideDb + 20f * log10(softSceneTrim))
            }
        } else if (nowMs >= softSceneNextMs) {
            if (softSceneTrim < 1f) softSceneTrim = min(1f, softSceneTrim + 0.015f)
            softSceneNextMs = nowMs + 350L
        }
        if (rep.vetoBass) { guardFlags = guardFlags or SpatialDirectiveV028.GUARD_BASS; bassGain = 0f }
        if (veto) {
            neutral = true
            orbit = 0f; wide = 0f; az = 0f; azH = 0f; bassGain = 0f; sideDb = 0f
        }
        if (gate <= 0.01f || (orbit < 0.005f && wide < 0.005f && abs(az) < 0.005f && abs(azH) < 0.005f && abs(bassGain) < 0.05f)) {
            neutral = true
        }

        // -------- request shaping: neutral / veto drop to zero at once; normal requests slew per tick.
        var revDb = if (neutral || veto) REVERB_OFF_DB else reverbDbForDepth(depthEff)
        if (veto || neutral) {
            swO = 0f; swW = 0f; saz = 0f; sazH = 0f; sdist = 0f; selev = 0f
            swidth = 0f; sair = 0f; srefl = 0f; srev = REVERB_OFF_DB; sside = 0f
            orbit = 0f; wide = 0f; az = 0f; azH = 0f; elev = 0f; revDb = REVERB_OFF_DB; sideDb = 0f
            if (neutral && st != AtmosphereStyle.DIRECTOR) {
                // keep a neutral, well-defined state; no scene request survives a neutral tick
            }
        } else {
            swO = sway(swO, orbit, SLEW_ORBIT); swW = sway(swW, wide, SLEW_WIDE)
            saz = sway(saz, az, SLEW_AZIMUTH); sazH = sway(sazH, azH, SLEW_AZIMUTH_HIGH)
            sdist = sway(sdist, dist, SLEW_DISTANCE); selev = sway(selev, elev, SLEW_ELEVATION)
            swidth = sway(swidth, width, SLEW_WIDTH); sair = sway(sair, air, SLEW_AIR); srefl = sway(srefl, refl, SLEW_REFLECTIONS)
            srev = sway(srev, revDb, SLEW_REVERB_DB)
            sside = sway(sside, sideDb, SLEW_SIDE_DB)
            orbit = swO; wide = swW; az = saz; azH = sazH; dist = sdist; elev = selev
            width = swidth; air = sair; refl = srefl; revDb = srev; sideDb = sside
            if (depthEff < 0.03f && revDb < -55f) revDb = REVERB_OFF_DB
        }
        val reason = when {
            neutral && veto -> rep.reason
            observing -> "Observation initiale : le morceau s'installe, aucun traitement spatial"
            neutral -> "Moment peu confiant (${(momConf * 100).toInt()} %) : traitement neutre préféré"
            st == AtmosphereStyle.DIRECTOR -> "DIRECTOR · $movement · orbite %.2f · largeur %.2f · distance %.2f · réverb %.1f dB · azimut %+.2f/%+.2f · largeur side %+.1f dB · %s".format(
                orbit, wide, dist, revDb, az, azH, sideDb, if (voiceProtect) "balancement de la voix modéré" else "image naturelle",
            )
            st == AtmosphereStyle.CINEMATIC -> "CINEMATIC · $movement · orbite %.2f · largeur %.2f · distance %.2f · élévation %+.2f · azimut %+.2f/%+.2f · largeur side %+.1f dB · réverb %.1f dB".format(
                orbit, wide, dist, elev, az, azH, sideDb, revDb,
            )
            else -> "DREAMSCAPE · $movement · azimut %+.2f (corps/voix) / %+.2f (aigu) · orbite %.2f · largeur %.2f · distance %.2f · élévation %+.2f · largeur side %+.1f dB · réverb %.1f dB".format(
                az, azH, orbit, wide, dist, elev, sideDb, revDb,
            )
        }
        val dOut = SpatialDirectiveV028(
            style = st, active = true, orbitMix = orbit, wideMix = wide, azimuth = az, azimuthHigh = azH,
            distance = dist, elevation = elev, width = width, air = air, reflections = refl,
            reverbDb = revDb, bassTrimDb = bassGain, sideBoostDb = sideDb, protectVoice = voiceProtect,
            components = SpatialDirectiveV028.COMPONENT_ALL, neutral = neutral, guardianVeto = veto,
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
 * produces a sound, only a [SpatialDirectiveV028]. No sound from the 59-sound library can be
 * triggered from this path.
 */
class SmartSpatialSystemV028(private val sampleRate: Int = 48000) {
    val detector = MusicEventDetectorV023()
    val analyzer = MusicProfileAnalyzerV024()
    val director = SmartSpatialDirectorV028(sampleRate)
    var lastSnapshot: DetectorSnapshot? = null
        private set
    var lastContext: MusicalContextV024 = MusicalContextV024()
        private set
    var lastDirective: SpatialDirectiveV028 = SpatialDirectiveV028()
        private set
    private var wasActive = false

    fun reset() {
        detector.reset(); analyzer.reset(); director.reset()
        lastSnapshot = null; lastContext = MusicalContextV024(); lastDirective = SpatialDirectiveV028()
        wasActive = false
    }

    fun stop(nowMs: Long, style: AtmosphereStyle, reason: String): SpatialDirectiveV028 {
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
        telemetry: StageTelemetryV028?,
        nowMs: Long,
    ): SpatialDirectiveV028 {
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
