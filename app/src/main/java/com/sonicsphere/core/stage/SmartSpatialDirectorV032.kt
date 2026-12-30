package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.smart.AnalysisMetrics
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * v0.30 — immutable directive from [SmartSpatialDirectorV032] (control thread) to
 * [MusicSpatialStageV030] (audio thread). No added sound.
 */
data class SpatialDirectiveV032(
    val style: AtmosphereStyle = AtmosphereStyle.DIRECTOR,
    val active: Boolean = false,
    val orbitMix: Float = 0f,
    val wideMix: Float = 0f,
    /** Third high-band "air" layer weight (0..0.4). */
    val airMix: Float = 0f,
    val azimuth: Float = 0f,
    val azimuthHigh: Float = 0f,
    /** Counter-phase azimuth of the air layer. */
    val azimuthAir: Float = 0f,
    val distance: Float = 0f,
    val elevation: Float = 0f,
    val width: Float = 0f,
    val air: Float = 0f,
    val reflections: Float = 0f,
    /** Reverb request in dB relative to the bass-free send; -60 = room OFF. */
    val reverbDb: Float = -60f,
    /** Always 0 dB in v0.30: the bass is never trimmed to hide a problem. */
    val bassTrimDb: Float = 0f,
    val sideBoostDb: Float = 0f,
    val protectVoice: Boolean = false,
    val components: Int = COMPONENT_ALL,
    val neutral: Boolean = false,
    val guardianVeto: Boolean = false,
    val guardianFlags: Int = 0,
    val rawOrbitMix: Float = 0f,
    val rawWideMix: Float = 0f,
    val rawAzimuth: Float = 0f,
    val rawAzimuthHigh: Float = 0f,
    val trimFactor: Float = 1f,
    val ceilingLimited: Boolean = false,
    // ---- v0.30 musical intelligence
    val sectionV030: String = "",
    val sectionLabel: String = "",
    val sectionProbability: Float = 0f,
    val sectionConfident: Boolean = false,
    val sectionMargin: Float = 0f,
    val runnerUp: String = "",
    val transitionV030: String = "",
    val transitionProbability: Float = 0f,
    val emotionDominant: String = "",
    val emotionConfidence: Float = 0f,
    val emotion: MusicEmotionV030 = MusicEmotionV030(),
    val instruments: MusicInstrumentsV030 = MusicInstrumentsV030(),
    val density: Float = 0f,
    val tempoBpm: Float = 0f,
    val tempoConfidence: Float = 0f,
    val dropAnticipation: Float = 0f,
    val gesture: String = "",
    val gestureKind: String = "",
    val gestureProgress: Float = 0f,
    val gestureChanges: Long = 0L,
    val musicState: String = "",
    val roomPolicy: String = "",
    // ---- Spatial Score follower (advisory)
    val scoreLoaded: Boolean = false,
    val scoreInSync: Boolean = false,
    val scoreSource: String = "realtime",
    val scoreSection: String = "",
    val scoreSyncConfidence: Float = 0f,
    val upcomingDropMs: Long = -1L,
    val scoreReason: String = "",
    // ---- compatibility diagnostics (EngineHub panel)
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
    // ---- v0.31 immersion / voice-first / saturation diagnostics
    val modeProfile: String = "",
    val spatialIntensity: Float = 0f,
    val wetGuardDb: Float = 0f,
    val bassGuardDb: Float = 0f,
    val saturationStatus: String = "OK",
    val voiceAction: String = "",
    // ---- v0.32 coordination / voice-first recovery
    val coordOwner: String = "aucun",
    val coordStatus: String = "OK",
    val coordAction: String = "aucune",
    val voiceConfidence: Float = 0f,
    val midWetScale: Float = 1f,
    val timestampMs: Long = 0L,
) {
    companion object {
        const val COMPONENT_LATERAL = 1
        const val COMPONENT_WIDE = 2
        const val COMPONENT_DEPTH = 4
        const val COMPONENT_ORBIT = 8
        const val COMPONENT_BASS = 16
        const val COMPONENT_WIDTH = 32
        const val COMPONENT_AIR = 64
        const val COMPONENT_ROOM = 128
        const val COMPONENT_ALL = 255
        const val GUARD_WIDTH = AudioQualityGuardianV032.FLAG_WIDTH
        const val GUARD_DRIFT = AudioQualityGuardianV032.FLAG_DRIFT
        const val GUARD_DYNAMICS = AudioQualityGuardianV032.FLAG_DYNAMICS
        const val GUARD_BODY = AudioQualityGuardianV032.FLAG_BODY
        const val GUARD_BASS = AudioQualityGuardianV032.FLAG_BASS
        const val GUARD_CUT = AudioQualityGuardianV032.FLAG_CUT
        const val GUARD_EMERGENCY = AudioQualityGuardianV032.FLAG_EMERGENCY
    }

    fun only(componentMask: Int): SpatialDirectiveV032 = copy(components = components and componentMask)
    fun withoutRoom(): SpatialDirectiveV032 = copy(components = components and COMPONENT_ROOM.inv())
    fun withoutAir(): SpatialDirectiveV032 = copy(components = components and COMPONENT_AIR.inv())
}

/** v0.30 — spatial gesture vocabulary. */
enum class GestureKindV032(val label: String) {
    HOLD("maintien"),
    SWEEP_LR("balayage gauche → droite"),
    SWEEP_RL("balayage droite → gauche"),
    ARC("arc"),
    ORBIT_CW("cercle horaire"),
    ORBIT_CCW("cercle antihoraire"),
    SPIRAL("spirale"),
    FIGURE8("huit"),
    CONVERGE("convergence"),
    DIVERGE("divergence"),
    GATHER("rassemblement"),
    DISPERSION("dispersion"),
    DEPTH("voyage en profondeur"),
    ORIENTATION("changement d'orientation"),
    ALTERNATE("alternance rapide gauche ↔ droite"),
    ORBIT_FULL("orbite complète autour de l'auditeur"),
    ELLIPSE("orbite elliptique"),
    SPIRAL_UP("spirale ascendante"),
    SPIRAL_DOWN("spirale descendante"),
    FRONT_BACK("voyage avant ↔ arrière"),
}

/** Normalised, zero-centred gesture modulation (all channels are 0 at p=0 and p=1). */
private data class GestureSampleV032(
    val body: Float = 0f, val high: Float = 0f, val air: Float = 0f,
    val dist: Float = 0f, val elev: Float = 0f, val side: Float = 0f,
    val width: Float = 0f, val airDelta: Float = 0f, val refl: Float = 0f,
)

/**
 * v0.30 — Artistic Director (control thread only, deterministic, no added sound).
 *
 * Fixes the v0.29 regression (docs/AUDIT_V030.md):
 *  - EVERY gesture is zero-centred and mean-balanced: starts at 0, ends at 0, zero mean over
 *    its cycle, and the idle state is centre. No gesture leaves the scene on one side at its end,
 *    and gestures are symmetric (sweeps alternate L→R / R→L, circles CW / CCW). No opposite-channel
 *    compensation is used anywhere: balance comes from the shape of the motion itself.
 *  - The spatial scene is no longer trimmed down on ordinary musical variation: only real
 *    technical faults move the guardian trim (floor 0.70); the gate never drops below 0.65.
 *  - Distinct vocabularies, amplitudes, timings and reverb policies per identity:
 *      DIRECTOR  — natural, moderate: slow sweeps/arcs/circles, 4.8–7.8 s, body az ≤ 0.26,
 *                  wide ≤ 0.42, no fast alternation, room only in chorus/climax/drop/outro;
 *      CINEMATIC — staged: wider/deeper, 2.8–4.8 s, body az ≤ 0.78, air layer, converges before
 *                  drops, fast alternation on drops/climax, room only in high moments;
 *      DREAMSCAPE — organic: spirals, figure-eights, orbits, depth journeys, 3.4–6.2 s, body
 *                  az ≤ 0.92, strongest air layer, room in choruses/instrumentals/transitions but
 *                  OFF in dry sung verses and breaks.
 *  - Reverb Room is a controlled artistic choice, never permanently imposed: its request is
 *    switched off (-60 dB) whenever the policy says so; the stage fades it in 150 ms / out 1.0 s
 *    and holds the tail at pause, so switching never cuts the tail.
 *  - Third high-band air layer (counter-phase to the body) restores envelopment beyond simple L/R.
 *  - Temporal memory comes from [MusicAnalysisEngineV030] (sections, transitions, emotion vector,
 *    instruments, drop anticipation) plus the optional [ScoreHintV030] from the Spatial Score
 *    follower. A score hint can only anticipate a gesture when the live state is uncertain or
 *    agrees with it; live audio observation always wins on conflict.
 *
 * The bass band (< 180 Hz) stays out of the orbit, width, air and room. Its trim is 0 dB.
 */
class SmartSpatialDirectorV032(private val sampleRate: Int = 48000, seed: Long = 0x53303033L) {
    private fun modeProfileName(style: AtmosphereStyle): String = when (style) {
        AtmosphereStyle.DIRECTOR -> "DIRECTOR_PRECISION"
        AtmosphereStyle.CINEMATIC -> "CINEMATIC_AMPLITUDE"
        else -> "DREAMSCAPE_ORGANIC"
    }

    companion object {
        const val OBSERVATION_MS = 700L
        const val OBSERVATION_FLOOR = 0.65f
        const val VOICE_BODY_SCALE = 0.45f
        const val VOICE_HIGH_SCALE = 0.84f
        const val VOICE_ORBIT_SCALE = 0.93f
        const val VOICE_WIDE_SCALE = 0.92f
        const val WIDE_SOURCE_THRESHOLD = 0.78f
        const val WIDE_SIDE_FULL = 0.45f
        const val WIDE_SCALE_MIN = 0.12f
        // Maxima per identity (applied, before gesture modulation).
        const val DIRECTOR_MAX_ORBIT = 0.68f
        const val DIRECTOR_MAX_WIDE = 0.48f
        const val DIRECTOR_MAX_AIRMIX = 0.14f
        const val DIRECTOR_MAX_AZ_BODY = 0.52f
        const val DIRECTOR_MAX_AZ_HIGH = 0.78f
        const val DIRECTOR_MAX_AZ_AIR = 0.86f
        const val DIRECTOR_MAX_ELEV = 0.18f
        const val CINE_MAX_ORBIT = 0.90f
        const val CINE_MAX_WIDE = 0.56f
        const val CINE_MAX_AIRMIX = 0.34f
        const val CINE_MAX_AZ_BODY = 1.00f
        const val CINE_MAX_AZ_HIGH = 1.00f
        const val CINE_MAX_AZ_AIR = 1.00f
        const val CINE_MAX_ELEV = 0.42f
        const val DREAM_MAX_ORBIT = 0.86f
        const val DREAM_MAX_WIDE = 0.50f
        const val DREAM_MAX_AIRMIX = 0.42f
        const val DREAM_MAX_AZ_BODY = 0.94f
        const val DREAM_MAX_AZ_HIGH = 1.00f
        const val DREAM_MAX_AZ_AIR = 1.00f
        const val DREAM_MAX_ELEV = 0.36f
        // Slew rates per 50 ms tick.
        const val SLEW_ORBIT = 0.055f
        const val SLEW_WIDE = 0.055f
        const val SLEW_AIRMIX = 0.040f
        const val SLEW_AZIMUTH = 0.240f
        const val SLEW_AZIMUTH_HIGH = 0.260f
        const val SLEW_DISTANCE = 0.060f
        const val SLEW_ELEVATION = 0.070f
        const val SLEW_WIDTH = 0.060f
        const val SLEW_AIR = 0.055f
        const val SLEW_REFLECTIONS = 0.055f
        const val SLEW_REVERB_DB = 3.00f
        const val SLEW_SIDE_DB = 0.80f
        const val REVERB_OFF_DB = -60f
        const val REVERB_MIN_DB = -22f
        const val REVERB_MAX_DB = -6f
        const val PRIORITY_COOLDOWN_MS = 1_400L
        const val SCORE_COOLDOWN_MS = 1_800L
        const val GESTURE_BLEND_MS = 220f
        const val SIDE_MAX_DB = 7.5f
    }

    val intelligence = MusicAnalysisEngineV030()
    val guardian = AudioQualityGuardianV032(sampleRate)
    val voiceFirst = VoiceFirstProtectionV032()
    val saturationGuard = SaturationGuardV032()
    val coordinator = ProtectionCoordinatorV032(guardian, voiceFirst, saturationGuard)
    private val rng = Random(seed)

    // Raw (unslewed) outputs kept for tests/diagnostics.
    private var rawOrbit = 0f
    private var rawWide = 0f
    private var rawAz = 0f
    private var rawAzHigh = 0f
    private var rawAirMix = 0f
    private var rawAzAir = 0f
    private var rawDist = 0f
    private var rawElev = 0f
    private var rawWidth = 0f
    private var rawAir = 0f
    private var rawRefl = 0f
    private var rawRev = REVERB_OFF_DB
    private var rawSide = 0f
    // Slewed outputs.
    private var orbitMix = 0f
    private var wideMix = 0f
    private var airMix = 0f
    private var azimuth = 0f
    private var azimuthHigh = 0f
    private var azimuthAir = 0f
    private var distance = 0f
    private var elevation = 0f
    private var width = 0f
    private var air = 0f
    private var reflections = 0f
    private var reverbDb = REVERB_OFF_DB
    private var sideBoostDb = 0f

    // Gesture scheduler state.
    private var gestureKind = GestureKindV032.HOLD
    private var gestureStartMs = 0L
    private var gestureDurMs = 0L
    private var gestureSerial = 0L
    private var gestureChanges = 0L
    private val gestureCounts = HashMap<GestureKindV032, Long>()
    private var lastPriorityAtMs = Long.MIN_VALUE / 4
    private var lastScoreTriggerAtMs = Long.MIN_VALUE / 4
    private var lastNormalWasLeftSweep: Boolean? = null
    private var buildArmed = true
    private var scoreDropArmed = true
    private var lastSeenSection = MusicSectionV030.UNKNOWN
    private var lastSeenTransition = MusicTransitionV030.NONE
    private var sectionTriggerArmed = false

    var lastDirective: SpatialDirectiveV032 = SpatialDirectiveV032()
        private set
    val gestureChangesCount: Long get() = gestureChanges
    fun gestureHistogram(): Map<GestureKindV032, Long> = HashMap(gestureCounts)
    fun lastGestureKind(): GestureKindV032 = gestureKind

    fun reset() {
        intelligence.reset(); coordinator.reset()
        rawOrbit = 0f; rawWide = 0f; rawAz = 0f; rawAzHigh = 0f; rawAirMix = 0f; rawAzAir = 0f
        rawDist = 0f; rawElev = 0f; rawWidth = 0f; rawAir = 0f; rawRefl = 0f; rawRev = REVERB_OFF_DB; rawSide = 0f
        orbitMix = 0f; wideMix = 0f; airMix = 0f; azimuth = 0f; azimuthHigh = 0f; azimuthAir = 0f
        distance = 0f; elevation = 0f; width = 0f; air = 0f; reflections = 0f; reverbDb = REVERB_OFF_DB; sideBoostDb = 0f
        gestureKind = GestureKindV032.HOLD; gestureStartMs = 0L; gestureDurMs = 0L; gestureSerial = 0L
        gestureChanges = 0L; gestureCounts.clear()
        lastPriorityAtMs = Long.MIN_VALUE / 4; lastScoreTriggerAtMs = Long.MIN_VALUE / 4
        lastNormalWasLeftSweep = null; buildArmed = true; scoreDropArmed = true
        lastSeenSection = MusicSectionV030.UNKNOWN; lastSeenTransition = MusicTransitionV030.NONE; sectionTriggerArmed = false
        // Deterministic reset of the RNG stream.
        rngReset()
        lastDirective = SpatialDirectiveV032()
    }

    private var rngState = 0x53303033L
    init { rngState = seed }
    private fun rngReset() { rngState = 0x53303033L }
    private fun nextRand(): Float {
        // xorshift64* — deterministic, allocation-free.
        var x = rngState
        x = x xor (x ushr 12); x = x xor (x shl 25); x = x xor (x ushr 27)
        rngState = x
        val v = (x * 2685821657736338717L) ushr 40
        return (v and 0xFFFFFFL).toFloat() / 16777216f
    }
    private fun randRange(a: Float, b: Float): Float = a + (b - a) * nextRand()

    fun stop(nowMs: Long, style: AtmosphereStyle, reason: String): SpatialDirectiveV032 {
        gestureKind = GestureKindV032.HOLD; gestureDurMs = 0L
        sectionTriggerArmed = false
        val d = SpatialDirectiveV032(style = style, active = false, neutral = true,
            sectionV030 = "", reason = reason, timestampMs = nowMs)
        lastDirective = d
        return d
    }

    fun loadScore(score: SpatialScoreV030?, expectedTrackKey: String? = null) {
        // The follower lives in SmartSpatialSystemV032; this helper is kept for a stable API.
    }

    @Suppress("LongMethod", "CyclomaticComplexMethod")
    fun update(
        snap: DetectorSnapshot,
        m: AnalysisMetrics,
        ctx: MusicalContextV024,
        voiceAnchor: Boolean,
        engineSection: String,
        style: AtmosphereStyle,
        telemetry: StageTelemetryV032?,
        nowMs: Long,
        scoreHint: ScoreHintV030? = null,
    ): SpatialDirectiveV032 {
        val st = intelligence.update(m, snap, ctx, voiceAnchor, engineSection, nowMs)
        // v0.32: one coordinated evaluation per tick. Each guard owns a disjoint problem; only
        // the technical guardian can trim/neutralise, the saturation and voice guards are
        // enforced in the audio-thread stage and reported here without a second correction.
        val voiceRequested0 = voiceAnchor || st.voicePresence > 0.42f
        val coord = coordinator.evaluate(telemetry, voiceRequested0, st.voicePresence, nowMs)
        val report = coord.guardianReport
        val emergency = coordinator.guardian.emergencyActive(nowMs) || coord.emergency || report.emergency

        if (!st.usable) {
            resetMotion()
            return stop(nowMs, style, "Analyse indisponible : musique d'origine, aucun traitement")
        }
        if (emergency && !st.silence) {
            // Technical emergency only (out of range before limiter): neutral request, 450 ms.
            val d = neutralDirective(style, st, snap, report, nowMs, emergency = true,
                reason = "Sécurité audio : sortie hors plage avant limiteur (neutralité temporaire)")
            lastDirective = d
            return d
        }
        if (st.silence) {
            resetMotion()
            val d = neutralDirective(style, st, snap, report, nowMs, emergency = false,
                reason = "Silence musical : scène au repos, queue de réverbération laissée décroître")
            lastDirective = d
            return d
        }

        val scoreTrusted = scoreHint != null && scoreHint.loaded && scoreHint.inSync &&
            (st.section == MusicSectionV030.UNKNOWN || st.sectionProbability < 0.45f ||
                (scoreHint.scoreSection.isNotEmpty() && scoreHint.scoreSection == st.section.name))
        val stageSection: MusicSectionV030 = if (scoreTrusted && st.sectionProbability < 0.45f && scoreHint?.scoreSection?.isNotEmpty() == true) {
            runCatching { MusicSectionV030.valueOf(scoreHint.scoreSection) }.getOrDefault(st.section)
        } else st.section

        // ---------- scheduler: transitions / sections / anticipation / score hints
        var priority: GestureKindV032? = null
        val cooldownOk = nowMs - lastPriorityAtMs >= PRIORITY_COOLDOWN_MS

        val transChanged = st.transition != lastSeenTransition
        if (transChanged) {
            lastSeenTransition = st.transition
            if (st.transition != MusicTransitionV030.NONE) lastPriorityAtMs = Long.MIN_VALUE / 4 // new event may answer at once
        }
        val sectionChanged = st.section != lastSeenSection
        if (sectionChanged) {
            lastSeenSection = st.section
            if (st.section != MusicSectionV030.UNKNOWN) sectionTriggerArmed = true
        }
        if (st.dropAnticipation < 0.25f) buildArmed = true

        if (cooldownOk && transChanged && st.transition != MusicTransitionV030.NONE) {
            priority = when (st.transition) {
                MusicTransitionV030.DROP -> when (style) {
                    AtmosphereStyle.CINEMATIC -> GestureKindV032.ALTERNATE
                    AtmosphereStyle.DREAMSCAPE -> GestureKindV032.SPIRAL
                    else -> if (nextRand() < 0.5f) GestureKindV032.SWEEP_LR else GestureKindV032.SWEEP_RL
                }
                MusicTransitionV030.BUILD_UP -> when (style) {
                    AtmosphereStyle.CINEMATIC -> GestureKindV032.GATHER
                    AtmosphereStyle.DREAMSCAPE -> GestureKindV032.DEPTH
                    else -> GestureKindV032.ARC
                }
                MusicTransitionV030.BREAK -> when (style) {
                    AtmosphereStyle.CINEMATIC -> GestureKindV032.GATHER
                    AtmosphereStyle.DREAMSCAPE -> GestureKindV032.DEPTH
                    else -> GestureKindV032.HOLD
                }
                MusicTransitionV030.RELEASE -> when (style) {
                    AtmosphereStyle.CINEMATIC -> GestureKindV032.ORIENTATION
                    AtmosphereStyle.DREAMSCAPE -> GestureKindV032.FIGURE8
                    else -> if (nextSweepIsLeft()) GestureKindV032.SWEEP_LR else GestureKindV032.SWEEP_RL
                }
                MusicTransitionV030.STYLE_CHANGE, MusicTransitionV030.RHYTHM_CHANGE -> when (style) {
                    AtmosphereStyle.CINEMATIC -> GestureKindV032.ALTERNATE
                    AtmosphereStyle.DREAMSCAPE -> GestureKindV032.SPIRAL
                    else -> if (nextSweepIsLeft()) GestureKindV032.SWEEP_LR else GestureKindV032.SWEEP_RL
                }
                MusicTransitionV030.LAYER_CHANGE -> when (style) {
                    AtmosphereStyle.CINEMATIC -> GestureKindV032.DIVERGE
                    AtmosphereStyle.DREAMSCAPE -> GestureKindV032.ORBIT_CW
                    else -> GestureKindV032.ARC
                }
                else -> null
            }
        }
        if (priority == null && cooldownOk && sectionTriggerArmed && sectionChanged) {
            priority = gestureForSection(st.section, style)
        }
        // Build anticipation (no transition yet): converge / arc before the drop.
        if (priority == null && cooldownOk && buildArmed && st.dropAnticipation >= 0.62f && st.energyTrendDb > 0.5f) {
            priority = when (style) {
                AtmosphereStyle.CINEMATIC -> GestureKindV032.GATHER
                AtmosphereStyle.DREAMSCAPE -> GestureKindV032.SPIRAL
                else -> GestureKindV032.ARC
            }
            buildArmed = false
        }
        // Score anticipation: a pre-analysed drop in the next 1.8 s can prepare the gesture only
        // if the live state is uncertain or agrees with the score.
        if (scoreHint == null || !scoreHint.inSync || scoreHint.upcomingDropMs < 0L) scoreDropArmed = true
        if (priority == null && scoreTrusted && scoreDropArmed && scoreHint != null &&
            scoreHint.upcomingDropMs in 0..1_800L && nowMs - lastScoreTriggerAtMs >= SCORE_COOLDOWN_MS) {
            priority = when (style) {
                AtmosphereStyle.CINEMATIC -> GestureKindV032.GATHER
                AtmosphereStyle.DREAMSCAPE -> GestureKindV032.GATHER
                else -> GestureKindV032.ARC
            }
            scoreDropArmed = false
            lastScoreTriggerAtMs = nowMs
        }
        // Score gesture hint only when the live section is uncertain.
        if (priority == null && scoreTrusted && scoreHint != null && scoreHint.gesture.isNotEmpty() &&
            st.section == MusicSectionV030.UNKNOWN && nowMs - lastScoreTriggerAtMs >= SCORE_COOLDOWN_MS) {
            priority = mapScoreGesture(scoreHint.gesture, style)
            if (priority != null) lastScoreTriggerAtMs = nowMs
        }

        if (priority != null) {
            startGesture(priority, priorityDuration(style), nowMs)
            sectionTriggerArmed = false
            lastPriorityAtMs = nowMs
        } else if (gestureDurMs <= 0L || nowMs - gestureStartMs >= gestureDurMs) {
            val next = pickNormalGesture(style, st)
            startGesture(next, normalDuration(style, next), nowMs)
        }
        val progress = if (gestureDurMs <= 0L) 0f else ((nowMs - gestureStartMs).toFloat() / gestureDurMs).coerceIn(0f, 1f)
        // Per-identity gesture amplitude: DIRECTOR stays controlled, CINEMATIC is ample,
        // DREAMSCAPE combines strong but slower organic excursions.
        val gScale = when (style) {
            AtmosphereStyle.DIRECTOR -> 0.76f
            AtmosphereStyle.CINEMATIC -> 1.14f
            else -> 0.96f
        }
        // Voice-first: when voice protection is active, shorten all gesture excursions a little
        // (CINEMATIC/DREAMSCAPE keep their identity ratios; only the forced move is tempered).
        val voiceMoveScale = when {
            !(voiceAnchor || st.voicePresence > 0.42f) -> 1f
            style == AtmosphereStyle.DIRECTOR -> 0.88f
            else -> 0.82f
        }
        val g = scaleGesture(gestureShape(gestureKind, progress), gScale * voiceMoveScale)

        // ---------- mode base values, gating, voice protection
        val mode = style
        val voiceProtect = voiceAnchor || st.voicePresence > 0.42f
        val settled = st.settledMs
        val obsGate = if (settled < OBSERVATION_MS) OBSERVATION_FLOOR + (1f - OBSERVATION_FLOOR) * (settled.toFloat() / OBSERVATION_MS).coerceIn(0f, 1f) else 1f
        val trim = coord.trimTarget.coerceIn(AudioQualityGuardianV032.TRIM_FLOOR, 1f)
        val gate = obsGate * trim
        val saturationReport = coord.saturationReport
        val voiceReport = coord.voiceReport
        val protectVoiceEffective = voiceProtect || coord.protectVoice
        val side = m.sideMidRatio.coerceIn(0f, 2f)
        val corr = m.stereoCorrelation.coerceIn(-1f, 1f)
        // Width / side boost are scaled DOWN on sources that are already very wide or
        // decorrelated (mono-compatibility caution), and kept full on centred or moderately wide
        // sources. Orbit and air keep working in all cases (they do not add raw side energy).
        val wideExcess = if (side > WIDE_SIDE_FULL || corr < WIDE_SOURCE_THRESHOLD) {
            val a = ((side - WIDE_SIDE_FULL) / 0.35f).coerceIn(0f, 1f)
            val b = ((WIDE_SOURCE_THRESHOLD - corr) / 0.60f).coerceIn(0f, 1f)
            max(a, b)
        } else 0f
        val wideScale = (1f - (1f - WIDE_SCALE_MIN) * wideExcess).coerceIn(WIDE_SCALE_MIN, 1f)

        val chorusLike = stageSection == MusicSectionV030.CHORUS
        val dropLike = stageSection == MusicSectionV030.DROP || st.transition == MusicTransitionV030.DROP
        val climaxLike = stageSection == MusicSectionV030.CLIMAX
        val breakLike = stageSection == MusicSectionV030.BREAK
        val bridgeLike = stageSection == MusicSectionV030.BRIDGE
        val instrumental = stageSection == MusicSectionV030.INSTRUMENTAL
        val buildLike = stageSection == MusicSectionV030.BUILD || stageSection == MusicSectionV030.PRECHORUS

        val maxOrbit: Float; val maxWide: Float; val maxAirMix: Float; val maxBody: Float; val maxHigh: Float; val maxAirAz: Float; val maxElev: Float
        var baseOrbit: Float; var baseWide: Float; var baseAirMix: Float; var baseDist: Float; var baseWidth: Float; var baseAir: Float; var baseRefl: Float; var baseSide: Float
        when (mode) {
            AtmosphereStyle.DIRECTOR -> {
                maxOrbit = DIRECTOR_MAX_ORBIT; maxWide = DIRECTOR_MAX_WIDE; maxAirMix = DIRECTOR_MAX_AIRMIX
                maxBody = DIRECTOR_MAX_AZ_BODY; maxHigh = DIRECTOR_MAX_AZ_HIGH; maxAirAz = DIRECTOR_MAX_AZ_AIR; maxElev = DIRECTOR_MAX_ELEV
                baseOrbit = 0.62f; baseWide = 0.44f; baseAirMix = 0.11f; baseDist = 0.42f
                baseWidth = 0.82f; baseAir = 0.52f; baseRefl = 0.54f; baseSide = 3.0f
                if (chorusLike || dropLike) { baseOrbit += 0.03f; baseWide += 0.02f; baseDist += 0.03f }
                if (breakLike) { baseOrbit -= 0.05f; baseSide -= 0.3f }
                if (bridgeLike) { baseOrbit -= 0.06f; baseSide -= 0.4f }
            }
            AtmosphereStyle.CINEMATIC -> {
                maxOrbit = CINE_MAX_ORBIT; maxWide = CINE_MAX_WIDE; maxAirMix = CINE_MAX_AIRMIX
                maxBody = CINE_MAX_AZ_BODY; maxHigh = CINE_MAX_AZ_HIGH; maxAirAz = CINE_MAX_AZ_AIR; maxElev = CINE_MAX_ELEV
                baseOrbit = 0.82f; baseWide = 0.50f; baseAirMix = 0.25f; baseDist = 0.60f
                baseWidth = 0.95f; baseAir = 0.76f; baseRefl = 0.80f; baseSide = 5.0f
                if (chorusLike) { baseOrbit += 0.04f; baseSide += 0.3f; baseDist += 0.04f }
                if (dropLike) { baseOrbit += 0.06f; baseSide += 0.5f; baseDist += 0.08f }
                if (climaxLike) { baseOrbit += 0.05f; baseSide += 0.5f; baseDist += 0.10f }
                if (breakLike || bridgeLike) { baseOrbit -= 0.08f; baseSide -= 0.7f; baseDist -= 0.06f }
                if (buildLike) { baseOrbit -= 0.02f; baseDist += 0.05f }
            }
            else -> {
                maxOrbit = DREAM_MAX_ORBIT; maxWide = DREAM_MAX_WIDE; maxAirMix = DREAM_MAX_AIRMIX
                maxBody = DREAM_MAX_AZ_BODY; maxHigh = DREAM_MAX_AZ_HIGH; maxAirAz = DREAM_MAX_AZ_AIR; maxElev = DREAM_MAX_ELEV
                baseOrbit = 0.78f; baseWide = 0.46f; baseAirMix = 0.33f; baseDist = 0.66f
                baseWidth = 0.88f; baseAir = 0.70f; baseRefl = 0.76f; baseSide = 5.3f
                if (chorusLike || instrumental) { baseOrbit += 0.04f; baseAirMix += 0.04f; baseSide += 0.3f; baseDist += 0.03f }
                if (dropLike || climaxLike) { baseOrbit += 0.05f; baseDist += 0.06f; baseSide += 0.4f }
                if (bridgeLike) { baseOrbit -= 0.04f; baseDist += 0.08f; baseWidth -= 0.04f }
                if (breakLike) { baseOrbit -= 0.10f; baseSide -= 0.9f; baseDist += 0.05f }
            }
        }
        val vOrbit = if (voiceProtect) VOICE_ORBIT_SCALE else 1f
        val vWide = if (voiceProtect) VOICE_WIDE_SCALE else 1f
        val vBody = if (voiceProtect) VOICE_BODY_SCALE else 1f
        val vHigh = if (voiceProtect) VOICE_HIGH_SCALE else 1f

        val tOrbit = (baseOrbit * gate * vOrbit).coerceIn(0f, maxOrbit)
        val tWide = (baseWide * wideScale * gate * vWide).coerceIn(0f, maxWide)
        val tAirMix = (baseAirMix * wideScale * gate).coerceIn(0f, maxAirMix)
        val tBody = (maxBody * g.body * gate * vBody).coerceIn(-1f, 1f)
        val tHigh = (maxHigh * g.high * gate * vHigh).coerceIn(-1f, 1f)
        val tAirAz = (maxAirAz * g.air * gate).coerceIn(-1f, 1f)
        val effDistBias = 0.30f * max(abs(tBody), max(abs(tHigh), abs(tAirAz)))
        val tDist = (baseDist + g.dist * gate + effDistBias).coerceIn(0.12f, 0.90f)
        val tElev = (maxElev * g.elev * gate).coerceIn(-0.45f, 0.45f)
        val tWidth = (baseWidth + g.width * gate).coerceIn(0.30f, 1f)
        val tAir = (baseAir + g.airDelta * gate).coerceIn(0f, 1f)
        val tRefl = (baseRefl + g.refl * gate).coerceIn(0f, 1f)
        val tSide = ((baseSide + g.side * 1.2f * gate) * wideScale * gate).coerceIn(0f, SIDE_MAX_DB)
        val roomDepth = roomDepthFor(mode, stageSection, st, voiceProtect)
        val tRoomDb = if (roomDepth <= 0.01f) REVERB_OFF_DB else (REVERB_MIN_DB + (REVERB_MAX_DB - REVERB_MIN_DB) * roomDepth).coerceIn(REVERB_MIN_DB, REVERB_MAX_DB)

        rawOrbit = tOrbit; rawWide = tWide; rawAz = tBody; rawAzHigh = tHigh; rawAirMix = tAirMix; rawAzAir = tAirAz
        rawDist = tDist; rawElev = tElev; rawWidth = tWidth; rawAir = tAir; rawRefl = tRefl; rawRev = tRoomDb; rawSide = tSide

        // Slew (control rate 50 ms; the stage smooths again at 150 ms).
        orbitMix = slew(orbitMix, tOrbit, SLEW_ORBIT)
        wideMix = slew(wideMix, tWide, SLEW_WIDE)
        airMix = slew(airMix, tAirMix, SLEW_AIRMIX)
        azimuth = slew(azimuth, tBody, SLEW_AZIMUTH)
        azimuthHigh = slew(azimuthHigh, tHigh, SLEW_AZIMUTH_HIGH)
        azimuthAir = slew(azimuthAir, tAirAz, SLEW_AZIMUTH)
        distance = slew(distance, tDist, SLEW_DISTANCE)
        elevation = slew(elevation, tElev, SLEW_ELEVATION)
        width = slew(width, tWidth, SLEW_WIDTH)
        air = slew(air, tAir, SLEW_AIR)
        reflections = slew(reflections, tRefl, SLEW_REFLECTIONS)
        sideBoostDb = slew(sideBoostDb, tSide, SLEW_SIDE_DB)
        reverbDb = if (tRoomDb <= REVERB_OFF_DB + 0.5f && reverbDb <= REVERB_OFF_DB + 0.5f) REVERB_OFF_DB
        else slew(reverbDb, tRoomDb, SLEW_REVERB_DB)

        // Focus diagnostics (no independent source treatment: band-based cautious strategy only).
        val focus = when {
            voiceProtect -> FocusElement.VOICE
            st.bassPresence > 0.48f -> FocusElement.BASS
            st.percussiveness > 0.50f -> FocusElement.DRUMS
            st.instruments.electronic?.reliable == true -> FocusElement.AMBIENCE
            else -> FocusElement.NONE
        }
        val roomText = when {
            tRoomDb <= REVERB_OFF_DB + 0.5f -> "off"
            mode == AtmosphereStyle.DIRECTOR -> "discret (%.0f dB)".format(java.util.Locale.ROOT, tRoomDb)
            mode == AtmosphereStyle.CINEMATIC -> "artistique (%.0f dB)".format(java.util.Locale.ROOT, tRoomDb)
            else -> "enveloppant (%.0f dB)".format(java.util.Locale.ROOT, tRoomDb)
        }
        val reason = "Section %s (%d %%)%s · mode %s · geste %s (%.0f %%) · scène %.2f/%.2f/air %.2f · az corps %.2f aigu %.2f air %.2f · salle %s%s".format(
            java.util.Locale.ROOT, stageSection.label, (st.sectionProbability * 100).toInt(),
            if (st.section == MusicSectionV030.UNKNOWN) " [indéterminé]" else "",
            when (mode) { AtmosphereStyle.DIRECTOR -> "DIRECTOR"; AtmosphereStyle.CINEMATIC -> "CINEMATIC"; else -> "DREAMSCAPE" },
            gestureKind.name, progress * 100f, orbitMix, wideMix, airMix, azimuth, azimuthHigh, azimuthAir, roomText,
            if (scoreTrusted) " · score suivi (${scoreHint?.source ?: "preanalysis"})" else "",
        )
        val d = SpatialDirectiveV032(
            style = style, active = true,
            orbitMix = orbitMix, wideMix = wideMix, airMix = airMix,
            azimuth = azimuth, azimuthHigh = azimuthHigh, azimuthAir = azimuthAir,
            distance = distance, elevation = elevation, width = width, air = air, reflections = reflections,
            reverbDb = reverbDb, bassTrimDb = 0f, sideBoostDb = sideBoostDb, protectVoice = protectVoiceEffective,
            components = SpatialDirectiveV032.COMPONENT_ALL, neutral = false, guardianVeto = false,
            guardianFlags = report.diagFlags, rawOrbitMix = rawOrbit, rawWideMix = rawWide,
            rawAzimuth = rawAz, rawAzimuthHigh = rawAzHigh, trimFactor = trim, ceilingLimited = emergency,
            sectionV030 = st.section.name, sectionLabel = stageSection.label, sectionProbability = st.sectionProbability,
            sectionConfident = st.sectionConfident, sectionMargin = st.sectionMargin, runnerUp = st.runnerUp.name,
            transitionV030 = st.transition.name, transitionProbability = st.transitionProbability,
            emotionDominant = st.emotion.dominant.name, emotionConfidence = st.emotion.confidence, emotion = st.emotion,
            instruments = st.instruments, density = st.density, tempoBpm = st.tempoBpm, tempoConfidence = st.tempoConfidence,
            dropAnticipation = st.dropAnticipation, gesture = gestureKind.name, gestureKind = gestureKind.label,
            gestureProgress = progress, gestureChanges = gestureChanges, musicState = st.reason, roomPolicy = roomText,
            scoreLoaded = scoreHint?.loaded ?: false, scoreInSync = scoreHint?.inSync ?: false,
            scoreSource = scoreHint?.source ?: "realtime", scoreSection = scoreHint?.scoreSection ?: "",
            scoreSyncConfidence = scoreHint?.syncConfidence ?: 0f, upcomingDropMs = scoreHint?.upcomingDropMs ?: -1L,
            scoreReason = scoreHint?.reason ?: "aucun score chargé",
            focusElement = focus, focusLevel = if (focus == FocusElement.VOICE) 2 else 1,
            focusConfidence = st.emotion.confidence, focusReason = "stratégie prudente par bandes (pas de séparation de sources)",
            bassReason = "basses hors scène spatiale, 0 dB (aucune atténuation)", bassHeavy = st.bassPresence > 0.45f,
            moment = st.section.label, momentConfidence = st.sectionProbability, section = stageSection.label,
            event = snap.event, eventConfidence = snap.eventConfidence, movement = gestureKind.name,
            reason = reason, profile = st.emotion.dominant.label, profileConfidence = st.emotion.confidence,
            guardianChecks = report.checks, truePeakDb = report.truePeakDb,
            modeProfile = modeProfileName(style),
            spatialIntensity = (orbitMix * 0.45f + wideMix * 0.25f + airMix * 0.30f +
                0.5f * max(abs(azimuth), abs(azimuthHigh))).coerceIn(0f, 1f),
            wetGuardDb = telemetry?.wetGuardGainDb ?: 0f,
            bassGuardDb = if (telemetry != null && telemetry.bassGuardGainDb > 1e-6f) 20f * kotlin.math.log10(telemetry.bassGuardGainDb) else 0f,
            saturationStatus = saturationReport.status,
            voiceAction = voiceReport.action,
            coordOwner = coord.owner, coordStatus = coord.status, coordAction = coord.action,
            voiceConfidence = telemetry?.voiceConfidence ?: 0f,
            midWetScale = telemetry?.midWetScale ?: 1f,
            timestampMs = nowMs,
        )
        lastDirective = d
        return d
    }

    private fun neutralDirective(
        style: AtmosphereStyle, st: MusicStateV030, snap: DetectorSnapshot, report: GuardianReportV032,
        nowMs: Long, emergency: Boolean, reason: String,
    ): SpatialDirectiveV032 = SpatialDirectiveV032(
        style = style, active = true, neutral = true, guardianVeto = emergency, ceilingLimited = emergency,
        guardianFlags = report.diagFlags, trimFactor = if (emergency) 0f else report.trimTarget,
        reverbDb = REVERB_OFF_DB, bassTrimDb = 0f, components = SpatialDirectiveV032.COMPONENT_ALL,
        sectionV030 = st.section.name, sectionLabel = st.section.label, sectionProbability = st.sectionProbability,
        sectionConfident = st.sectionConfident, transitionV030 = st.transition.name,
        emotionDominant = st.emotion.dominant.name, emotion = st.emotion, instruments = st.instruments,
        density = st.density, tempoBpm = st.tempoBpm, tempoConfidence = st.tempoConfidence,
        dropAnticipation = st.dropAnticipation, gesture = GestureKindV032.HOLD.name, gestureKind = GestureKindV032.HOLD.label,
        musicState = st.reason, moment = st.section.label, momentConfidence = st.sectionProbability,
        section = st.section.label, event = snap.event, eventConfidence = snap.eventConfidence,
        movement = GestureKindV032.HOLD.name, reason = reason, guardianChecks = report.checks,
        truePeakDb = report.truePeakDb, coordOwner = "sécurité technique (gardien)",
        coordStatus = "ALERTE",
        coordAction = if (emergency) "neutralité d'urgence de la scène (sortie hors plage avant limiteur)" else "silence musical : scène au repos",
        timestampMs = nowMs,
    )

    private fun resetMotion() {
        rawOrbit = 0f; rawWide = 0f; rawAirMix = 0f; rawAz = 0f; rawAzHigh = 0f; rawAzAir = 0f
        rawDist = 0f; rawElev = 0f; rawWidth = 0f; rawAir = 0f; rawRefl = 0f; rawRev = REVERB_OFF_DB; rawSide = 0f
        orbitMix = 0f; wideMix = 0f; airMix = 0f; azimuth = 0f; azimuthHigh = 0f; azimuthAir = 0f
        distance = 0f; elevation = 0f; width = 0f; air = 0f; reflections = 0f; reverbDb = REVERB_OFF_DB; sideBoostDb = 0f
        gestureKind = GestureKindV032.HOLD; gestureDurMs = 0L
    }

    private fun slew(cur: Float, target: Float, maxStep: Float): Float {
        if (!target.isFinite()) return cur
        val d = target - cur
        return if (abs(d) <= maxStep) target else cur + maxStep * if (d > 0f) 1f else -1f
    }

    private fun startGesture(kind: GestureKindV032, durMs: Long, nowMs: Long) {
        if (kind != gestureKind) gestureChanges++
        gestureKind = kind
        gestureStartMs = nowMs
        gestureDurMs = durMs
        gestureSerial++
        gestureCounts[kind] = (gestureCounts[kind] ?: 0L) + 1L
        if (kind == GestureKindV032.SWEEP_LR) lastNormalWasLeftSweep = true
        else if (kind == GestureKindV032.SWEEP_RL) lastNormalWasLeftSweep = false
    }

    private fun nextSweepIsLeft(): Boolean = lastNormalWasLeftSweep != true

    private fun priorityDuration(style: AtmosphereStyle): Long = when (style) {
        AtmosphereStyle.DIRECTOR -> 2_600L + (nextRand() * 1_100f).toLong()
        AtmosphereStyle.CINEMATIC -> 1_300L + (nextRand() * 850f).toLong()
        AtmosphereStyle.DREAMSCAPE -> 1_800L + (nextRand() * 1_050f).toLong()
    }

    private fun normalDuration(style: AtmosphereStyle, kind: GestureKindV032): Long {
        if (kind == GestureKindV032.HOLD) return when (style) {
            AtmosphereStyle.DIRECTOR -> 1_900L + (nextRand() * 1_000f).toLong()
            AtmosphereStyle.CINEMATIC -> 850L + (nextRand() * 550f).toLong()
            else -> 1_050L + (nextRand() * 700f).toLong()
        }
        return when (style) {
            AtmosphereStyle.DIRECTOR -> 3_800L + (nextRand() * 2_300f).toLong()
            AtmosphereStyle.CINEMATIC -> 1_700L + (nextRand() * 1_450f).toLong()
            else -> 2_300L + (nextRand() * 2_050f).toLong()
        }
    }

    private fun gestureForSection(section: MusicSectionV030, style: AtmosphereStyle): GestureKindV032? = when (section) {
        MusicSectionV030.CHORUS -> when (style) {
            AtmosphereStyle.DIRECTOR -> GestureKindV032.ARC
            AtmosphereStyle.CINEMATIC -> GestureKindV032.DISPERSION
            else -> if (nextRand() < 0.5f) GestureKindV032.ORBIT_FULL else GestureKindV032.ELLIPSE
        }
        MusicSectionV030.DROP -> when (style) {
            AtmosphereStyle.CINEMATIC -> GestureKindV032.ALTERNATE
            AtmosphereStyle.DREAMSCAPE -> GestureKindV032.SPIRAL_UP
            else -> if (nextSweepIsLeft()) GestureKindV032.SWEEP_LR else GestureKindV032.SWEEP_RL
        }
        MusicSectionV030.CLIMAX -> when (style) {
            AtmosphereStyle.CINEMATIC -> GestureKindV032.ALTERNATE
            AtmosphereStyle.DREAMSCAPE -> GestureKindV032.FIGURE8
            else -> GestureKindV032.ARC
        }
        MusicSectionV030.BREAK -> when (style) {
            AtmosphereStyle.DIRECTOR -> GestureKindV032.HOLD
            AtmosphereStyle.CINEMATIC -> GestureKindV032.GATHER
            else -> GestureKindV032.DEPTH
        }
        MusicSectionV030.BUILD, MusicSectionV030.PRECHORUS -> when (style) {
            AtmosphereStyle.CINEMATIC -> GestureKindV032.GATHER
            AtmosphereStyle.DREAMSCAPE -> GestureKindV032.DEPTH
            else -> GestureKindV032.ARC
        }
        MusicSectionV030.BRIDGE -> when (style) {
            AtmosphereStyle.DIRECTOR -> GestureKindV032.HOLD
            AtmosphereStyle.CINEMATIC -> GestureKindV032.CONVERGE
            else -> GestureKindV032.SPIRAL
        }
        MusicSectionV030.INSTRUMENTAL -> when (style) {
            AtmosphereStyle.DIRECTOR -> GestureKindV032.ORBIT_CW
            AtmosphereStyle.CINEMATIC -> GestureKindV032.FIGURE8
            else -> if (nextRand() < 0.5f) GestureKindV032.FIGURE8 else GestureKindV032.ELLIPSE
        }
        MusicSectionV030.INTRO -> GestureKindV032.ARC
        MusicSectionV030.OUTRO -> GestureKindV032.DEPTH
        MusicSectionV030.TRANSITION -> when (style) {
            AtmosphereStyle.CINEMATIC -> GestureKindV032.ORIENTATION
            AtmosphereStyle.DREAMSCAPE -> GestureKindV032.SPIRAL_UP
            else -> GestureKindV032.ARC
        }
        else -> null
    }

    private fun mapScoreGesture(g: String, style: AtmosphereStyle): GestureKindV032? = when (g.uppercase()) {
        "ALTERNATE" -> if (style == AtmosphereStyle.DIRECTOR) GestureKindV032.ARC else GestureKindV032.ALTERNATE
        "SPIRAL" -> GestureKindV032.SPIRAL
        "FIGURE8" -> GestureKindV032.FIGURE8
        "ORBIT" -> if (nextRand() < 0.5f) GestureKindV032.ORBIT_CW else GestureKindV032.ORBIT_CCW
        "GATHER" -> GestureKindV032.GATHER
        "HOLD" -> GestureKindV032.HOLD
        "SWEEP" -> if (nextSweepIsLeft()) GestureKindV032.SWEEP_LR else GestureKindV032.SWEEP_RL
        "ARC" -> GestureKindV032.ARC
        "DEPTH", "TAIL_DEPTH", "ENTER" -> GestureKindV032.DEPTH
        "WIDE_OPEN" -> if (style == AtmosphereStyle.DIRECTOR) GestureKindV032.ARC else GestureKindV032.DIVERGE
        "ORIENTATION_SHIFT" -> GestureKindV032.ORIENTATION
        "ORBIT_FULL" -> if (style == AtmosphereStyle.DIRECTOR) GestureKindV032.ORBIT_CW else GestureKindV032.ORBIT_FULL
        "ELLIPSE" -> if (style == AtmosphereStyle.DIRECTOR) GestureKindV032.ELLIPSE else GestureKindV032.ELLIPSE
        "SPIRAL_UP" -> if (style == AtmosphereStyle.DIRECTOR) GestureKindV032.SPIRAL else GestureKindV032.SPIRAL_UP
        "SPIRAL_DOWN" -> if (style == AtmosphereStyle.DIRECTOR) GestureKindV032.SPIRAL else GestureKindV032.SPIRAL_DOWN
        "FRONT_BACK" -> if (style == AtmosphereStyle.DIRECTOR) GestureKindV032.DEPTH else GestureKindV032.FRONT_BACK
        else -> null
    }

    private fun pickNormalGesture(style: AtmosphereStyle, st: MusicStateV030): GestureKindV032 {
        // Weighted vocabulary with anti-repetition and symmetric sweep alternation.
        val weights: List<Pair<GestureKindV032, Float>> = when (style) {
            AtmosphereStyle.DIRECTOR -> {
                val slow = if (st.calm || st.section == MusicSectionV030.BREAK) 0.60f else 1f
                listOf(
                    GestureKindV032.SWEEP_LR to 0.13f * slow, GestureKindV032.SWEEP_RL to 0.13f * slow,
                    GestureKindV032.ARC to 0.18f * slow, GestureKindV032.ORBIT_CW to 0.11f * slow,
                    GestureKindV032.ORBIT_CCW to 0.11f * slow, GestureKindV032.CONVERGE to 0.06f,
                    GestureKindV032.DIVERGE to 0.05f, GestureKindV032.DEPTH to 0.08f,
                    GestureKindV032.ELLIPSE to 0.05f, GestureKindV032.HOLD to 0.10f,
                )
            }
            AtmosphereStyle.CINEMATIC -> listOf(
                GestureKindV032.SWEEP_LR to 0.09f, GestureKindV032.SWEEP_RL to 0.09f,
                GestureKindV032.ARC to 0.09f, GestureKindV032.CONVERGE to 0.10f, GestureKindV032.DIVERGE to 0.12f,
                GestureKindV032.GATHER to 0.07f, GestureKindV032.DISPERSION to 0.12f,
                GestureKindV032.DEPTH to 0.03f, GestureKindV032.FRONT_BACK to 0.03f,
                GestureKindV032.ORIENTATION to 0.06f, GestureKindV032.ALTERNATE to 0.12f,
                GestureKindV032.ORBIT_FULL to 0.08f, GestureKindV032.FIGURE8 to 0.05f,
                GestureKindV032.SPIRAL_UP to 0.05f,
            )
            else -> listOf(
                GestureKindV032.ORBIT_CW to 0.07f, GestureKindV032.ORBIT_CCW to 0.07f,
                GestureKindV032.ORBIT_FULL to 0.10f, GestureKindV032.ELLIPSE to 0.11f,
                GestureKindV032.SPIRAL to 0.11f, GestureKindV032.SPIRAL_UP to 0.11f, GestureKindV032.SPIRAL_DOWN to 0.11f,
                GestureKindV032.FIGURE8 to 0.13f, GestureKindV032.FRONT_BACK to 0.08f,
                GestureKindV032.DEPTH to 0.08f, GestureKindV032.DISPERSION to 0.05f,
            )
        }
        val adjusted = ArrayList<Pair<GestureKindV032, Float>>(weights.size)
        for ((kind, w) in weights) {
            var ww = w
            if (kind == gestureKind) ww *= 0.20f
            if (kind == GestureKindV032.SWEEP_LR && lastNormalWasLeftSweep == true) ww *= 0.15f
            if (kind == GestureKindV032.SWEEP_RL && lastNormalWasLeftSweep == false) ww *= 0.15f
            if (kind == GestureKindV032.ORBIT_CW && gestureKind == GestureKindV032.ORBIT_CCW) ww *= 1.25f
            if (kind == GestureKindV032.ORBIT_CCW && gestureKind == GestureKindV032.ORBIT_CW) ww *= 1.25f
            adjusted += kind to ww
        }
        var total = 0f
        for ((_, w) in adjusted) total += w
        var r = nextRand() * total
        for ((kind, w) in adjusted) {
            r -= w
            if (r <= 0f) return kind
        }
        return adjusted.last().first
    }

    private fun scaleGesture(g: GestureSampleV032, s: Float): GestureSampleV032 = GestureSampleV032(
        body = g.body * s, high = g.high * s, air = g.air * s, dist = g.dist * s, elev = g.elev * s,
        side = g.side * s, width = g.width * s, airDelta = g.airDelta * s, refl = g.refl * s,
    )

    /** All shapes start at 0, end at 0 (env = sin²(πp)) and have zero mean over the cycle. */
    private fun gestureShape(kind: GestureKindV032, p: Float): GestureSampleV032 {
        val pc = p.coerceIn(0f, 1f)
        val env = sin(PI * pc).let { (it * it).toFloat() }
        if (env <= 1e-6f || kind == GestureKindV032.HOLD) return GestureSampleV032()
        val s1 = sin(2.0 * PI * pc).toFloat()
        val s2 = sin(4.0 * PI * pc).toFloat()
        val c1 = sin(2.0 * PI * pc + PI / 2.0).toFloat()
        val lag1 = sin(2.0 * PI * pc - 0.7).toFloat()
        val lag1b = sin(2.0 * PI * pc + 0.6).toFloat()
        return when (kind) {
            GestureKindV032.HOLD -> GestureSampleV032()
            GestureKindV032.SWEEP_LR -> GestureSampleV032(
                body = s1 * env, high = sin(2.0 * PI * (pc * 0.94 + 0.03) - 0.35).toFloat() * env * 0.85f,
                air = -sin(2.0 * PI * pc + 0.4).toFloat() * env * 0.8f, dist = 0.05f * lag1b * env,
                elev = 0.05f * s1 * env, side = 0.4f * s1 * env, width = 0.03f * env,
            )
            GestureKindV032.SWEEP_RL -> {
                val base = gestureShape(GestureKindV032.SWEEP_LR, pc)
                base.copy(body = -base.body, high = -base.high, air = -base.air, dist = base.dist, elev = -base.elev, side = -base.side)
            }
            GestureKindV032.ARC -> GestureSampleV032(
                body = 0.82f * s1 * env, high = 0.90f * lag1 * env, air = -0.85f * lag1b * env,
                dist = 0.10f * env, elev = 0.12f * sin(2.0 * PI * pc + 0.9).toFloat() * env,
                side = 0.55f * s1 * env, width = 0.04f * env,
            )
            GestureKindV032.ORBIT_CW -> GestureSampleV032(
                body = s1 * env, high = 0.92f * sin(2.0 * PI * pc + 1.0).toFloat() * env,
                air = 0.88f * sin(2.0 * PI * pc + 2.0).toFloat() * env,
                dist = 0.14f * c1 * env, elev = 0.14f * s1 * env, side = 0.40f * c1 * env,
            )
            GestureKindV032.ORBIT_CCW -> GestureSampleV032(
                body = -s1 * env, high = 0.92f * sin(2.0 * PI * pc - 1.0).toFloat() * env,
                air = 0.88f * sin(2.0 * PI * pc - 2.0).toFloat() * env,
                dist = 0.14f * c1 * env, elev = -0.14f * s1 * env, side = 0.40f * c1 * env,
            )
            GestureKindV032.SPIRAL -> GestureSampleV032(
                body = s2 * env, high = 0.86f * sin(4.0 * PI * pc + 1.0).toFloat() * env,
                air = 0.86f * sin(4.0 * PI * pc + 2.0).toFloat() * env,
                dist = 0.10f * s1 * env, elev = 0.12f * sin(4.0 * PI * pc + 1.0).toFloat() * env,
                side = 0.70f * s1 * env, width = 0.03f * env, airDelta = 0.03f * env,
            )
            GestureKindV032.FIGURE8 -> GestureSampleV032(
                body = 0.80f * s1 * env, high = 0.92f * s2 * env, air = 0.82f * sin(4.0 * PI * pc + 1.0).toFloat() * env,
                dist = 0.08f * sin(2.0 * PI * pc + 0.5).toFloat() * env, elev = 0.09f * s1 * env,
                side = 0.60f * s2 * env, width = 0.03f * env,
            )
            GestureKindV032.CONVERGE -> GestureSampleV032(
                body = 0.80f * s1 * env, high = -0.90f * s1 * env, air = -0.90f * sin(2.0 * PI * pc + 0.3).toFloat() * env,
                dist = -0.10f * env, side = -1.5f * env, width = -0.10f * env,
            )
            GestureKindV032.DIVERGE, GestureKindV032.DISPERSION -> GestureSampleV032(
                body = 0.80f * s1 * env, high = -0.90f * s1 * env, air = 0.80f * sin(2.0 * PI * pc + 0.2).toFloat() * env,
                dist = 0.10f * env, side = 1.4f * env, width = 0.10f * env, airDelta = 0.04f * env,
            )
            GestureKindV032.GATHER -> GestureSampleV032(
                body = 0.80f * s1 * env, high = -0.85f * s1 * env, air = -0.60f * s1 * env,
                dist = -0.08f * env, side = -1.3f * env, width = -0.08f * env,
            )
            GestureKindV032.DEPTH -> GestureSampleV032(
                body = 0.35f * s1 * env, high = -0.45f * s1 * env, air = 0.60f * lag1b * env,
                dist = 0.24f * env, elev = 0.08f * s1 * env, side = 0.30f * s1 * env,
                refl = 0.12f * env,
            )
            GestureKindV032.ORIENTATION -> GestureSampleV032(
                body = 0.68f * s1 * env, high = 0.85f * s2 * env, air = -0.82f * sin(4.0 * PI * pc + 0.5).toFloat() * env,
                dist = 0.06f * lag1b * env, elev = 0.08f * s1 * env, side = 0.50f * s1 * env,
                width = 0.03f * env,
            )
            GestureKindV032.ALTERNATE -> GestureSampleV032(
                body = 0.55f * s2 * env, high = -0.80f * s2 * env, air = 0.75f * sin(4.0 * PI * pc + 0.6).toFloat() * env,
                dist = 0.05f * sin(4.0 * PI * pc + 0.4).toFloat() * env, elev = 0.05f * s2 * env,
                side = 0.80f * s2 * env, width = 0.04f * env,
            )
            GestureKindV032.ORBIT_FULL -> GestureSampleV032(
                body = s1 * env, high = sin(2.0 * PI * pc + 2.0 * PI / 3.0).toFloat() * env,
                air = sin(2.0 * PI * pc + 4.0 * PI / 3.0).toFloat() * env,
                dist = 0.14f * c1 * env, elev = 0.18f * sin(2.0 * PI * pc + 1.2).toFloat() * env,
                side = 0.55f * c1 * env, width = 0.04f * env,
            )
            GestureKindV032.ELLIPSE -> GestureSampleV032(
                body = 0.94f * s1 * env, high = -0.72f * s1 * env, air = 0.92f * c1 * env,
                dist = 0.13f * c1 * env, elev = 0.16f * s1 * env,
                side = 0.65f * c1 * env, width = 0.04f * env,
            )
            GestureKindV032.SPIRAL_UP -> GestureSampleV032(
                body = 0.90f * s2 * env, high = 0.86f * sin(4.0 * PI * pc + 1.0).toFloat() * env,
                air = 0.86f * sin(4.0 * PI * pc + 2.0).toFloat() * env,
                dist = 0.14f * s1 * env, elev = 0.22f * s1 * env,
                side = 0.60f * s1 * env, width = 0.04f * env, refl = 0.08f * env,
            )
            GestureKindV032.SPIRAL_DOWN -> GestureSampleV032(
                body = -0.90f * s2 * env, high = 0.86f * sin(4.0 * PI * pc - 1.0).toFloat() * env,
                air = 0.86f * sin(4.0 * PI * pc - 2.0).toFloat() * env,
                dist = -0.14f * s1 * env, elev = -0.22f * s1 * env,
                side = -0.60f * s1 * env, width = 0.04f * env, refl = -0.06f * env,
            )
            GestureKindV032.FRONT_BACK -> GestureSampleV032(
                body = 0.58f * s1 * env, high = -0.55f * s1 * env, air = 0.60f * lag1b * env,
                dist = 0.26f * s1 * env, elev = 0.10f * s1 * env, side = 0.34f * s1 * env,
                refl = 0.16f * s2 * env,
            )
        }
    }

    /**
     * Reverb Room policy: returns 0 (room OFF) or a depth 0..1. The room is an artistic event
     * linked to section/mode, never a permanent background. DIRECTOR keeps it low and off most
     * of the time; CINEMATIC opens it in high moments; DREAMSCAPE uses it in wide/instrumental
     * passages but keeps dry sung verses and breaks dry.
     */
    private fun roomDepthFor(style: AtmosphereStyle, section: MusicSectionV030, st: MusicStateV030, voiceProtect: Boolean): Float {
        val drop = st.transition == MusicTransitionV030.DROP
        val chorus = section == MusicSectionV030.CHORUS
        return when (style) {
            AtmosphereStyle.DIRECTOR -> when {
                drop || section == MusicSectionV030.DROP -> 0.24f
                section == MusicSectionV030.CLIMAX -> 0.22f
                chorus -> 0.20f
                section == MusicSectionV030.BRIDGE -> 0.14f
                section == MusicSectionV030.OUTRO -> 0.12f
                section == MusicSectionV030.INSTRUMENTAL -> 0.08f
                else -> 0f
            }
            AtmosphereStyle.CINEMATIC -> when {
                drop || section == MusicSectionV030.DROP -> 0.78f
                section == MusicSectionV030.CLIMAX -> 0.74f
                chorus -> 0.56f
                section == MusicSectionV030.INSTRUMENTAL -> 0.48f
                section == MusicSectionV030.BRIDGE -> 0.44f
                st.transition == MusicTransitionV030.RELEASE -> 0.38f
                section == MusicSectionV030.BUILD || section == MusicSectionV030.PRECHORUS -> 0.30f
                section == MusicSectionV030.TRANSITION -> 0.22f
                section == MusicSectionV030.OUTRO -> 0.14f
                else -> 0f
            }
            else -> when {
                drop || section == MusicSectionV030.DROP -> 0.95f
                section == MusicSectionV030.CLIMAX -> 0.92f
                chorus -> 0.90f
                section == MusicSectionV030.INSTRUMENTAL -> 0.88f
                section == MusicSectionV030.BRIDGE -> 0.62f
                section == MusicSectionV030.BUILD -> 0.46f
                section == MusicSectionV030.PRECHORUS -> 0.34f
                st.transition == MusicTransitionV030.RELEASE -> 0.44f
                section == MusicSectionV030.TRANSITION -> 0.40f
                section == MusicSectionV030.OUTRO -> 0.28f
                section == MusicSectionV030.INTRO -> 0f
                section == MusicSectionV030.VERSE -> if (voiceProtect) 0f else 0.20f
                section == MusicSectionV030.BREAK -> 0f
                else -> 0f
            }
        }
    }
}

/** v0.30 — complete control-thread stack: event detector + profile + director + score follower. */
class SmartSpatialSystemV032(private val sampleRate: Int = 48000) {
    val detector = MusicEventDetectorV023()
    val analyzer = MusicProfileAnalyzerV024()
    val director = SmartSpatialDirectorV032(sampleRate)
    val follower = SpatialScoreFollowerV030()
    val intelligence: MusicAnalysisEngineV030 get() = director.intelligence
    val guardian: AudioQualityGuardianV032 get() = director.guardian
    var lastSnapshot: DetectorSnapshot? = null
        private set
    var lastContext: MusicalContextV024 = MusicalContextV024()
        private set
    var lastDirective: SpatialDirectiveV032 = SpatialDirectiveV032()
        private set
    var lastScoreHint: ScoreHintV030 = ScoreHintV030()
        private set
    private var wasActive = false
    private var lastTrackKey: String? = null

    fun reset() {
        detector.reset(); analyzer.reset(); director.reset(); follower.clear()
        lastSnapshot = null; lastContext = MusicalContextV024(); lastDirective = SpatialDirectiveV032(); lastScoreHint = ScoreHintV030()
        wasActive = false; lastTrackKey = null
    }

    /** Load a pre-analysed score for a local track; null clears it (track change / unsupported file). */
    fun loadScore(score: SpatialScoreV030?, expectedTrackKey: String? = null) {
        if (score == null) { follower.clear(); lastScoreHint = ScoreHintV030(); return }
        if (expectedTrackKey != null && score.trackKey != expectedTrackKey) { follower.clear(); return }
        follower.load(score, expectedTrackKey)
    }

    fun clearScore() { follower.clear() }

    /** Call before tick with the player position (or -1 when unavailable / external capture). */
    fun updatePlayback(positionMs: Long, playing: Boolean, nowMs: Long) {
        val live = director.intelligence.lastState
        lastScoreHint = follower.update(positionMs, playing, nowMs, live.section, live.sectionProbability)
    }

    fun stop(nowMs: Long, style: AtmosphereStyle, reason: String): SpatialDirectiveV032 {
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
        telemetry: StageTelemetryV032?,
        nowMs: Long,
        playbackPositionMs: Long = -1L,
        playing: Boolean = false,
    ): SpatialDirectiveV032 {
        if (!enabled) {
            return stop(nowMs, style, "SMART Immersive désactivé : musique d'origine, aucun traitement spatial")
        }
        wasActive = true
        val snap = detector.update(m, section, sectionConfidence, nowMs)
        lastSnapshot = snap
        analyzer.noteVoiceEvent(snap.event)
        val ctx = analyzer.update(m, voiceAnchor, nowMs)
        lastContext = ctx
        if (follower.isLoaded) {
            val live = director.intelligence.lastState
            lastScoreHint = follower.update(playbackPositionMs, playing, nowMs, live.section, live.sectionProbability)
        } else if (playbackPositionMs < 0L) {
            lastScoreHint = ScoreHintV030(reason = if (follower.isLoaded) "position indisponible" else "aucun score chargé")
        }
        lastDirective = director.update(snap, m, ctx, voiceAnchor, section, style, telemetry, nowMs, lastScoreHint)
        return lastDirective
    }
}
