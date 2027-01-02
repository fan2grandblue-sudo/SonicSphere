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
 * v0.34 — Predictive Artistic Director (control thread only, deterministic, no added sound).
 *
 * Evolution of SmartSpatialDirectorV033 (docs/AUDIT_V034.md):
 *  - 10 new gesture shapes: RAPID_LR / RAPID_RL (fast passes, 3 half-cycles), SPIRAL_IN /
 *    SPIRAL_OUT (spiral with approach / recede), ORGANIC (irregular but zero-mean multi-sine),
 *    CONVERGE_OPEN (gather then open), DEPTH_PUSH / DEPTH_PULL (approach / recede with depth
 *    cues), ELEVATE / DESCEND (pinna-cue arcs). All still start at 0, end at 0 and have a zero
 *    mean (sin(2πk·p)·env basis), so no gesture leaves a residual pan.
 *  - stronger mode identities (gScale 0.60 / 1.12 / 0.98, baseSide 3.4 / 6.6 / 6.4 dB, faster
 *    CINEMATIC cycles, longer DREAMSCAPE organic gestures, more depth and elevation in CINEMATIC
 *    and DREAMSCAPE).
 *  - musical anticipation driven by the v0.34 lookahead (pre-analysed file timeline OR buffered
 *    future samples from [LookaheadBufferV034]) with explicit confidence gating and continuity:
 *    a BUILD prepares a progressive expansion, a DROP triggers an opening gesture early so the
 *    scene opens at the drop, a fall/calm brings the scene back to a natural size.
 *  - v0.34 music understanding (role + content estimates with confidence / UNKNOWN) reported
 *    in the directive; it does not replace the v0.30 section engine.
 *
 * Kept from v0.30–v0.33:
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
 *
 * v0.39: reset()/resetAnticipation()/startupDirective() clear accentUntilMs, so a pending
 * accent scale cannot leak across a reset, seek or track change (V0.38 left it stale).
 *
 * v0.40: musical-context gesture grammar. DIRECTOR punctual accents use PING_PONG (distinct
 * from its long background sweeps); CINEMATIC biases GATHER/CONVERGE before builds and
 * DIVERGE/DISPERSION in high-energy sections; DREAMSCAPE alternates expansion and approach
 * (depth/width polarity) and reinforces depth/width cues on convergent/divergent shapes.
 * All shapes keep the zero-mean, zero-start/end m1/m2 basis (no residual pan, no added sound).
 */
class SmartSpatialDirectorV040(private val sampleRate: Int = 48000, seed: Long = 0x53303033L) {
    private fun modeProfileName(style: AtmosphereStyle): String = when (style) {
        AtmosphereStyle.DIRECTOR -> "DIRECTOR_PRECISION"
        AtmosphereStyle.CINEMATIC -> "CINEMATIC_AMPLITUDE"
        else -> "DREAMSCAPE_ORGANIC"
    }

    companion object {
        /** v0.37: no 700 ms reduced-observation gate any more; SMART is active from the first block. */
        const val OBSERVATION_MS = 0L
        const val OBSERVATION_FLOOR = 1f
        /** v0.33: voice protection no longer shrinks the spatial excursion; the level-stable
         *  voice carrier and the fixed dry core protect the voice while the movement stays ample. */
        const val VOICE_BODY_SCALE = 0.93f
        const val VOICE_HIGH_SCALE = 0.62f
        const val VOICE_AIR_SCALE = 0.72f
        const val VOICE_ORBIT_SCALE = 0.98f
        const val VOICE_WIDE_SCALE = 0.96f
        const val WIDE_SOURCE_THRESHOLD = 0.78f
        const val WIDE_SIDE_FULL = 0.45f
        const val WIDE_SCALE_MIN = 0.12f
        // Maxima per identity (applied, before gesture modulation).
        const val DIRECTOR_MAX_ORBIT = 0.70f
        const val DIRECTOR_MAX_WIDE = 0.50f
        const val DIRECTOR_MAX_AIRMIX = 0.14f
        const val DIRECTOR_MAX_AZ_BODY = 0.62f
        const val DIRECTOR_MAX_AZ_HIGH = 0.88f
        const val DIRECTOR_MAX_AZ_AIR = 0.90f
        const val DIRECTOR_MAX_ELEV = 0.24f
        const val CINE_MAX_ORBIT = 0.98f
        const val CINE_MAX_WIDE = 0.60f
        const val CINE_MAX_AIRMIX = 0.38f
        const val CINE_MAX_AZ_BODY = 1.00f
        const val CINE_MAX_AZ_HIGH = 1.00f
        const val CINE_MAX_AZ_AIR = 1.00f
        const val CINE_MAX_ELEV = 0.56f
        const val DREAM_MAX_ORBIT = 0.94f
        const val DREAM_MAX_WIDE = 0.56f
        const val DREAM_MAX_AIRMIX = 0.48f
        const val DREAM_MAX_AZ_BODY = 0.98f
        const val DREAM_MAX_AZ_HIGH = 1.00f
        const val DREAM_MAX_AZ_AIR = 1.00f
        const val DREAM_MAX_ELEV = 0.50f
        // Slew rates per 50 ms tick.
        const val SLEW_ORBIT = 0.055f
        const val SLEW_WIDE = 0.070f
        const val SLEW_AIRMIX = 0.050f
        /** v0.33: faster azimuth slew so the double-rate gestures (ALTERNATE, spirals, figure-8)
         *  reach their full excursion instead of being ramped down by the slew limiter. */
        const val SLEW_AZIMUTH = 0.460f
        const val SLEW_AZIMUTH_HIGH = 0.480f
        const val SLEW_DISTANCE = 0.100f
        const val SLEW_ELEVATION = 0.120f
        const val SLEW_WIDTH = 0.090f
        const val SLEW_AIR = 0.065f
        const val SLEW_REFLECTIONS = 0.065f
        const val SLEW_REVERB_DB = 3.00f
        const val SLEW_SIDE_DB = 1.20f
        const val REVERB_OFF_DB = -60f
        const val REVERB_MIN_DB = -22f
        const val REVERB_MAX_DB = -6f
        const val PRIORITY_COOLDOWN_MS = 1_400L
        const val SCORE_COOLDOWN_MS = 1_800L
        const val GESTURE_BLEND_MS = 220f
        const val SIDE_MAX_DB = 9.0f
        // ---- v0.34 anticipation (confidence-gated, bounded)
        const val CUE_MIN_CONF = 0.42f
        const val CUE_DROP_CONF = 0.48f
        const val CUE_DROP_HORIZON_MS = 1_150
        const val CUE_BUILD_HORIZON_MS = 1_600
        const val CUE_GESTURE_COOLDOWN_MS = 850L
        const val ANT_EXPAND_TAU_S = 0.45f
        const val ANT_OPEN_TAU_S = 0.90f
        const val ANT_CALM_TAU_S = 0.80f
        const val ANT_DENSE_TAU_S = 0.60f
    }

    val intelligence = MusicAnalysisEngineV030()
    val understanding = MusicUnderstandingV035()
    val guardian = AudioQualityGuardianV033(sampleRate)
    val voiceFirst = VoiceFirstProtectionV033()
    val saturationGuard = SaturationGuardV033()
    val coordinator = ProtectionCoordinatorV035(guardian, voiceFirst, saturationGuard)
    // v0.34 anticipation state.
    private var expansionRamp = 0f
    private var openBurst = 0f
    private var calmRamp = 0f
    private var denseRamp = 0f
    private var lastCueGestureAtMs = Long.MIN_VALUE / 4
    private var lastDropBurstAtMs = Long.MIN_VALUE / 4
    private var lastUpdateMs = Long.MIN_VALUE
    private var cueSource = "none"
    private var cueEvent = "NONE"
    private var cueTimeMs = 0
    private var cueConf = 0f
    private var cueLookaheadMs = 0
    private var anticipationLevel = 0f
    private var anticipationActive = false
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
    private var gestureKind = GestureKindV035.HOLD
    private var gestureStartMs = 0L
    private var gestureDurMs = 0L
    private var gestureSerial = 0L
    private var gestureChanges = 0L
    private val gestureCounts = HashMap<GestureKindV035, Long>()
    private var lastPriorityAtMs = Long.MIN_VALUE / 4
    private var lastScoreTriggerAtMs = Long.MIN_VALUE / 4
    private var lastNormalWasLeftSweep: Boolean? = null
    private var lastPolarity: Int = 0
    private var buildArmed = true
    private var scoreDropArmed = true
    private var lastSeenSection = MusicSectionV030.UNKNOWN
    private var lastSeenTransition = MusicTransitionV030.NONE
    private var sectionTriggerArmed = false
    // v0.38 punctual accents + breathing state.
    private var lastAccentAtMs = Long.MIN_VALUE / 4
    private var lastSeenEventSerial = -1L
    private var movesSinceBreath = 0
    private var accentUntilMs = 0L // v0.38: end time of the current ACCENT gesture

    var lastDirective: SpatialDirectiveV035 = SpatialDirectiveV035()
        private set
    val gestureChangesCount: Long get() = gestureChanges
    fun gestureHistogram(): Map<GestureKindV035, Long> = HashMap(gestureCounts)
    fun lastGestureKind(): GestureKindV035 = gestureKind

    /** v0.35: drop anticipation bursts/ramps (seek / flush) without losing the score or timeline. */
    fun resetAnticipation() {
        expansionRamp = 0f; openBurst = 0f; calmRamp = 0f; denseRamp = 0f
        lastCueGestureAtMs = Long.MIN_VALUE / 4; lastDropBurstAtMs = Long.MIN_VALUE / 4
        lastAccentAtMs = Long.MIN_VALUE / 4; accentUntilMs = 0L
        anticipationLevel = 0f; anticipationActive = false
        cueSource = "none"; cueEvent = "NONE"; cueTimeMs = 0; cueConf = 0f; cueLookaheadMs = 0
    }

    fun reset() {
        intelligence.reset(); understanding.reset(); coordinator.reset()
        expansionRamp = 0f; openBurst = 0f; calmRamp = 0f; denseRamp = 0f
        lastCueGestureAtMs = Long.MIN_VALUE / 4; lastDropBurstAtMs = Long.MIN_VALUE / 4; lastUpdateMs = Long.MIN_VALUE
        cueSource = "none"; cueEvent = "NONE"; cueTimeMs = 0; cueConf = 0f; cueLookaheadMs = 0
        anticipationLevel = 0f; anticipationActive = false
        rawOrbit = 0f; rawWide = 0f; rawAz = 0f; rawAzHigh = 0f; rawAirMix = 0f; rawAzAir = 0f
        rawDist = 0f; rawElev = 0f; rawWidth = 0f; rawAir = 0f; rawRefl = 0f; rawRev = REVERB_OFF_DB; rawSide = 0f
        orbitMix = 0f; wideMix = 0f; airMix = 0f; azimuth = 0f; azimuthHigh = 0f; azimuthAir = 0f
        distance = 0f; elevation = 0f; width = 0f; air = 0f; reflections = 0f; reverbDb = REVERB_OFF_DB; sideBoostDb = 0f
        gestureKind = GestureKindV035.HOLD; gestureStartMs = 0L; gestureDurMs = 0L; gestureSerial = 0L
        gestureChanges = 0L; gestureCounts.clear()
        lastPriorityAtMs = Long.MIN_VALUE / 4; lastScoreTriggerAtMs = Long.MIN_VALUE / 4
        lastNormalWasLeftSweep = null; buildArmed = true; scoreDropArmed = true
        lastSeenSection = MusicSectionV030.UNKNOWN; lastSeenTransition = MusicTransitionV030.NONE; sectionTriggerArmed = false
        lastAccentAtMs = Long.MIN_VALUE / 4; lastSeenEventSerial = -1L; movesSinceBreath = 0; accentUntilMs = 0L
        lastPolarity = 0
        // Deterministic reset of the RNG stream.
        rngReset()
        startupActive = false
        lastDirective = SpatialDirectiveV035()
    }

    /**
     * v0.37: immediate active SAFE scene for SMART activated before / during playback.
     * Values are the per-mode base values (no gesture yet, no room), so the very first audio
     * block is already processed by SMART and the transition to analysed values is continuous.
     */
    fun startupDirective(
        style: AtmosphereStyle, nowMs: Long,
        reason: String = "Démarrage SMART : scène active immédiatement (paramètres sûrs, sans attente d'analyse)",
    ): SpatialDirectiveV035 {
        val orbitV: Float; val wideV: Float; val airV0: Float; val distV: Float; val widthV: Float
        val airV: Float; val reflV: Float; val sideV: Float
        when (style) {
            AtmosphereStyle.DIRECTOR -> { orbitV = 0.50f; wideV = 0.30f; airV0 = 0.06f; distV = 0.34f; widthV = 0.80f; airV = 0.42f; reflV = 0.40f; sideV = 3.0f }
            AtmosphereStyle.CINEMATIC -> { orbitV = 0.86f; wideV = 0.52f; airV0 = 0.28f; distV = 0.55f; widthV = 0.96f; airV = 0.80f; reflV = 0.80f; sideV = 6.8f }
            else -> { orbitV = 0.80f; wideV = 0.46f; airV0 = 0.32f; distV = 0.60f; widthV = 0.90f; airV = 0.74f; reflV = 0.78f; sideV = 6.2f }
        }
        rawOrbit = orbitV; rawWide = wideV; rawAirMix = airV0; rawDist = distV; rawWidth = widthV
        rawAir = airV; rawRefl = reflV; rawRev = REVERB_OFF_DB; rawSide = sideV
        rawAz = 0f; rawAzHigh = 0f; rawAzAir = 0f; rawElev = 0f
        orbitMix = orbitV; wideMix = wideV; airMix = airV0; azimuth = 0f; azimuthHigh = 0f; azimuthAir = 0f
        distance = distV; elevation = 0f; width = widthV; air = airV; reflections = reflV
        reverbDb = REVERB_OFF_DB; sideBoostDb = sideV
        gestureKind = GestureKindV035.HOLD; gestureStartMs = nowMs; gestureDurMs = 0L
        movesSinceBreath = 0; lastSeenEventSerial = -1L; accentUntilMs = 0L
        startupActive = true
        val d = SpatialDirectiveV035(
            style = style, active = true, orbitMix = orbitMix, wideMix = wideMix, airMix = airMix,
            azimuth = 0f, azimuthHigh = 0f, azimuthAir = 0f, distance = distV, elevation = 0f,
            width = widthV, air = airV, reflections = reflV, reverbDb = REVERB_OFF_DB, bassTrimDb = 0f,
            sideBoostDb = sideV, protectVoice = true, components = SpatialDirectiveV035.COMPONENT_ALL,
            neutral = false, guardianVeto = false, guardianFlags = 0, rawOrbitMix = orbitV, rawWideMix = wideV,
            rawAzimuth = 0f, rawAzimuthHigh = 0f, trimFactor = 1f, ceilingLimited = false,
            gesture = GestureKindV035.HOLD.name, gestureKind = GestureKindV035.HOLD.label,
            movement = GestureKindV035.HOLD.name, modeProfile = modeProfileName(style),
            spatialIntensity = (orbitV * 0.45f + wideV * 0.25f + airV0 * 0.30f).coerceIn(0f, 1f),
            reason = reason, moment = "Démarrage", section = "Démarrage", timestampMs = nowMs,
        )
        lastDirective = d
        return d
    }

    private var rngState = 0x53303033L
    // v0.37: SMART pre-activated — a safe active scene is applied immediately instead of waiting
    // for the analyzer to become usable (no neutral start, no 700 ms observation delay).
    private var startupActive = false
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

    fun stop(nowMs: Long, style: AtmosphereStyle, reason: String): SpatialDirectiveV035 {
        gestureKind = GestureKindV035.HOLD; gestureDurMs = 0L
        sectionTriggerArmed = false
        val d = SpatialDirectiveV035(style = style, active = false, neutral = true,
            sectionV030 = "", reason = reason, timestampMs = nowMs)
        lastDirective = d
        return d
    }

    fun loadScore(score: SpatialScoreV030?, expectedTrackKey: String? = null) {
        // The follower lives in SmartSpatialSystemV040; this helper is kept for a stable API.
    }

    @Suppress("LongMethod", "CyclomaticComplexMethod")
    fun update(
        snap: DetectorSnapshot,
        m: AnalysisMetrics,
        ctx: MusicalContextV024,
        voiceAnchor: Boolean,
        engineSection: String,
        style: AtmosphereStyle,
        telemetry: StageTelemetryV035?,
        nowMs: Long,
        scoreHint: ScoreHintV030? = null,
        lookahead: LookaheadCueV035? = null,
        playbackPositionMs: Long = -1L,
    ): SpatialDirectiveV035 {
        val st = intelligence.update(m, snap, ctx, voiceAnchor, engineSection, nowMs)
        val und = understanding.update(m, st, voiceAnchor, nowMs)
        // v0.34 lookahead cue (merged by SmartSpatialSystemV040: file pre-analysis timeline when
        // trusted, otherwise buffered-future stream cue, otherwise none).
        val dtMs = if (lastUpdateMs == Long.MIN_VALUE) 50L else (nowMs - lastUpdateMs).coerceIn(10L, 300L)
        lastUpdateMs = nowMs
        val dtS = dtMs / 1000f
        val lh = lookahead ?: LookaheadCueV035()
        cueSource = lh.source; cueEvent = lh.event; cueTimeMs = lh.timeToEventMs; cueConf = lh.confidence; cueLookaheadMs = lh.lookaheadMs
        val lhUsable = lh.source != "none" && lh.stable
        val buildCue = lhUsable && lh.confidence >= CUE_MIN_CONF && lh.event in setOf("BUILD", "ENERGY_RISE")
        val dropCue = lhUsable && lh.confidence >= CUE_DROP_CONF && lh.event == "DROP"
        val calmCue = lhUsable && lh.confidence >= CUE_MIN_CONF && lh.event in setOf("ENERGY_FALL", "CALM")
        val denseCue = lhUsable && lh.confidence >= CUE_MIN_CONF && lh.event in setOf("DENSE", "HIGH_ENERGY", "VOICE_ENTRY")
        val kExpand = (1f - exp(-dtS / ANT_EXPAND_TAU_S)).toFloat()
        val kOpen = (1f - exp(-dtS / ANT_OPEN_TAU_S)).toFloat()
        val kCalm = (1f - exp(-dtS / ANT_CALM_TAU_S)).toFloat()
        val kDense = (1f - exp(-dtS / ANT_DENSE_TAU_S)).toFloat()
        // A drop "now" (inside the gesture horizon) opens the scene; confidence gates every target:
        // a low-confidence cue changes nothing. The burst decays over ~0.9 s.
        val dropImminent = dropCue && lh.timeToEventMs <= CUE_DROP_HORIZON_MS
        if (dropImminent && nowMs - lastDropBurstAtMs >= 700L) { openBurst = 1f; lastDropBurstAtMs = nowMs }
        else openBurst += (0f - openBurst) * kOpen
        expansionRamp += ((if (buildCue && lh.timeToEventMs <= CUE_BUILD_HORIZON_MS) lh.confidence else 0f) - expansionRamp) * kExpand
        calmRamp += ((if (calmCue) lh.confidence else 0f) - calmRamp) * kCalm
        denseRamp += ((if (denseCue) lh.confidence else 0f) - denseRamp) * kDense
        anticipationLevel = maxOf(expansionRamp * 0.8f, openBurst, denseRamp * 0.5f, calmRamp * 0.5f).coerceIn(0f, 1f)
        anticipationActive = expansionRamp > 0.08f || openBurst > 0.12f || calmRamp > 0.12f || denseRamp > 0.12f
        // v0.33: one coordinated evaluation per tick. Each guard owns a disjoint problem; only
        // the technical guardian can trim/neutralise, the saturation and voice guards are
        // enforced in the audio-thread stage and reported here without a second correction.
        val voiceRequested0 = voiceAnchor || st.voicePresence > 0.42f
        val coord = coordinator.evaluate(telemetry, voiceRequested0, st.voicePresence, nowMs, lookahead = lh)
        val report = coord.v33.guardianReport
        val emergency = coordinator.guardian.emergencyActive(nowMs) || coord.emergency || report.emergency

        if (!st.usable) {
            // v0.37: SMART is enabled — stay active with the safe startup scene while the
            // analyzer warms up instead of passing through neutral audio.
            if (!startupActive) return startupDirective(style, nowMs)
            // Keep the startup scene while analysis is momentarily unavailable (no neutral gap).
            val d = SpatialDirectiveV035(
                style = style, active = true, orbitMix = orbitMix, wideMix = wideMix, airMix = airMix,
                azimuth = 0f, azimuthHigh = 0f, azimuthAir = 0f, distance = distance, elevation = 0f,
                width = width, air = air, reflections = reflections, reverbDb = REVERB_OFF_DB, bassTrimDb = 0f,
                sideBoostDb = sideBoostDb, protectVoice = true, components = SpatialDirectiveV035.COMPONENT_ALL,
                neutral = false, guardianVeto = false, trimFactor = 1f,
                gesture = GestureKindV035.HOLD.name, gestureKind = GestureKindV035.HOLD.label,
                movement = GestureKindV035.HOLD.name, modeProfile = modeProfileName(style),
                reason = "Démarrage SMART : scène active (analyse en cours)",
                moment = "Démarrage", section = "Démarrage", timestampMs = nowMs,
            )
            lastDirective = d
            return d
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
        var priority: GestureKindV035? = null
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
                    AtmosphereStyle.CINEMATIC -> GestureKindV035.ALTERNATE
                    AtmosphereStyle.DREAMSCAPE -> GestureKindV035.SPIRAL
                    else -> if (nextRand() < 0.5f) GestureKindV035.SWEEP_LR else GestureKindV035.SWEEP_RL
                }
                MusicTransitionV030.BUILD_UP -> when (style) {
                    AtmosphereStyle.CINEMATIC -> GestureKindV035.GATHER
                    AtmosphereStyle.DREAMSCAPE -> GestureKindV035.DEPTH
                    else -> GestureKindV035.ARC
                }
                MusicTransitionV030.BREAK -> when (style) {
                    AtmosphereStyle.CINEMATIC -> GestureKindV035.GATHER
                    AtmosphereStyle.DREAMSCAPE -> GestureKindV035.DEPTH
                    else -> GestureKindV035.HOLD
                }
                MusicTransitionV030.RELEASE -> when (style) {
                    AtmosphereStyle.CINEMATIC -> GestureKindV035.ORIENTATION
                    AtmosphereStyle.DREAMSCAPE -> GestureKindV035.FIGURE8
                    else -> if (nextSweepIsLeft()) GestureKindV035.SWEEP_LR else GestureKindV035.SWEEP_RL
                }
                MusicTransitionV030.STYLE_CHANGE, MusicTransitionV030.RHYTHM_CHANGE -> when (style) {
                    AtmosphereStyle.CINEMATIC -> GestureKindV035.ALTERNATE
                    AtmosphereStyle.DREAMSCAPE -> GestureKindV035.SPIRAL
                    else -> if (nextSweepIsLeft()) GestureKindV035.SWEEP_LR else GestureKindV035.SWEEP_RL
                }
                MusicTransitionV030.LAYER_CHANGE -> when (style) {
                    AtmosphereStyle.CINEMATIC -> GestureKindV035.DIVERGE
                    AtmosphereStyle.DREAMSCAPE -> GestureKindV035.ORBIT_CW
                    else -> GestureKindV035.ARC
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
                AtmosphereStyle.CINEMATIC -> GestureKindV035.GATHER
                AtmosphereStyle.DREAMSCAPE -> GestureKindV035.SPIRAL
                else -> GestureKindV035.ARC
            }
            buildArmed = false
        }
        // v0.34 lookahead anticipation (confidence-gated, continuity-aware): the scene prepares a
        // gesture BEFORE the event. A DROP starts an opening gesture up to 1.15 s early (or at once
        // when the buffered future reaches it), a BUILD prepares a gather/expansion gesture.
        val cueCooldownOk = nowMs - lastCueGestureAtMs >= CUE_GESTURE_COOLDOWN_MS
        if (priority == null && cooldownOk && cueCooldownOk && dropImminent) {
            priority = when (style) {
                AtmosphereStyle.CINEMATIC -> if (nextRand() < 0.5f) GestureKindV035.ALTERNATE else GestureKindV035.DIVERGE
                AtmosphereStyle.DREAMSCAPE -> if (nextRand() < 0.5f) GestureKindV035.SPIRAL_OUT else GestureKindV035.CONVERGE_OPEN
                else -> GestureKindV035.DIVERGE
            }
            lastCueGestureAtMs = nowMs
            lastDropBurstAtMs = nowMs
            openBurst = 1f
        } else if (priority == null && cooldownOk && cueCooldownOk && buildCue && lh.timeToEventMs <= CUE_BUILD_HORIZON_MS) {
            priority = when (style) {
                AtmosphereStyle.CINEMATIC -> GestureKindV035.GATHER
                AtmosphereStyle.DREAMSCAPE -> GestureKindV035.SPIRAL_IN
                else -> GestureKindV035.ARC
            }
            lastCueGestureAtMs = nowMs
        }
        // Score anticipation: a pre-analysed drop in the next 1.8 s can prepare the gesture only
        // if the live state is uncertain or agrees with the score.
        if (scoreHint == null || !scoreHint.inSync || scoreHint.upcomingDropMs < 0L) scoreDropArmed = true
        if (priority == null && scoreTrusted && scoreDropArmed && scoreHint != null &&
            scoreHint.upcomingDropMs in 0..1_800L && nowMs - lastScoreTriggerAtMs >= SCORE_COOLDOWN_MS) {
            priority = when (style) {
                AtmosphereStyle.CINEMATIC -> GestureKindV035.GATHER
                AtmosphereStyle.DREAMSCAPE -> GestureKindV035.GATHER
                else -> GestureKindV035.ARC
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

        // v0.38: isolated rhythmic ACCENT → short punctual gesture aligned with the music.
        // v0.38 measured trade-off: accents/breathing kept in DIRECTOR and CINEMATIC; disabled in
        // DREAMSCAPE where they raised the static balance residual (errAbs 1.456 vs 1.234 dB) and
        // voice-step (+0.080 dB on the 16-material bench). DREAMSCAPE keeps its V0.37 organic
        // vocabulary and HOLD gestures (see docs/AUDIT_V039.md).
        val accentNow = style != AtmosphereStyle.DREAMSCAPE && snap.event == StageEvent.ACCENT &&
            snap.eventSerial != lastSeenEventSerial && snap.eventConfidence >= 0.40f
        lastSeenEventSerial = snap.eventSerial
        var priorityDur = priorityDuration(style)
        if (priority == null && cooldownOk && accentNow && nowMs - lastAccentAtMs >= 1_300L) {
            priority = accentGestureFor(style)
            priorityDur = accentDuration(style)
            lastAccentAtMs = nowMs
            accentUntilMs = nowMs + priorityDur
        }
        if (priority != null) {
            startGesture(priority, priorityDur, nowMs)
            sectionTriggerArmed = false
            lastPriorityAtMs = nowMs
        } else if (gestureDurMs <= 0L || nowMs - gestureStartMs >= gestureDurMs) {
            // v0.38 breathing: after two background gestures, an explicit HOLD restores focus
            // and lets the scene settle before the next movement.
            if (style != AtmosphereStyle.DREAMSCAPE && gestureKind != GestureKindV035.HOLD && movesSinceBreath >= 2) {
                startGesture(GestureKindV035.HOLD, breathDuration(style), nowMs)
                movesSinceBreath = 0
            } else {
                val next = pickNormalGesture(style, st)
                startGesture(next, normalDuration(style, next), nowMs)
                movesSinceBreath = if (next == GestureKindV035.HOLD) 0 else movesSinceBreath + 1
            }
        }
        val progress = if (gestureDurMs <= 0L) 0f else ((nowMs - gestureStartMs).toFloat() / gestureDurMs).coerceIn(0f, 1f)
        // Per-identity gesture amplitude: DIRECTOR stays controlled, CINEMATIC is ample,
        // DREAMSCAPE combines strong but slower organic excursions.
        // Punctual accents are kept slightly softer (-15 %) than background gestures so a short
        // accent stays musical and does not modulate the voice band more than a normal gesture.
        val accentScale = if (nowMs < accentUntilMs) 0.85f else 1f
        val gScale = when (style) {
            AtmosphereStyle.DIRECTOR -> 0.80f
            AtmosphereStyle.CINEMATIC -> 1.26f
            else -> 1.12f
        } * accentScale
        // Voice-first v0.33: the movement is no longer shrunk when voice is present (v0.32 cut it
        // to 0.82 in CINEMATIC/DREAMSCAPE). Level stability comes from the power-matched voice
        // carrier and the fixed dry core in the stage; only a light 6-8 % caution is kept.
        val voiceMoveScale = when {
            !(voiceAnchor || st.voicePresence > 0.42f) -> 1f
            style == AtmosphereStyle.DIRECTOR -> 0.98f
            style == AtmosphereStyle.CINEMATIC -> 0.96f
            else -> 0.95f
        }
        val g = scaleGesture(gestureShape(gestureKind, progress), gScale * voiceMoveScale)

        // ---------- mode base values, gating, voice protection
        val mode = style
        val voiceProtect = voiceAnchor || st.voicePresence > 0.42f
        val settled = st.settledMs
        val obsGate = if (settled < OBSERVATION_MS) OBSERVATION_FLOOR + (1f - OBSERVATION_FLOOR) * (settled.toFloat() / OBSERVATION_MS).coerceIn(0f, 1f) else 1f
        val trim = coord.trimTarget.coerceIn(AudioQualityGuardianV033.TRIM_FLOOR, 1f)
        val gate = obsGate * trim
        val saturationReport = coord.v33.saturationReport
        val voiceReport = coord.v33.voiceReport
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
                baseOrbit = 0.675f; baseWide = 0.47f; baseAirMix = 0.10f; baseDist = 0.42f
                baseWidth = 0.84f; baseAir = 0.54f; baseRefl = 0.55f; baseSide = 4.1f
                if (chorusLike || dropLike) { baseOrbit += 0.03f; baseWide += 0.02f; baseDist += 0.03f }
                if (breakLike) { baseOrbit -= 0.05f; baseSide -= 0.3f }
                if (bridgeLike) { baseOrbit -= 0.06f; baseSide -= 0.4f }
            }
            AtmosphereStyle.CINEMATIC -> {
                maxOrbit = CINE_MAX_ORBIT; maxWide = CINE_MAX_WIDE; maxAirMix = CINE_MAX_AIRMIX
                maxBody = CINE_MAX_AZ_BODY; maxHigh = CINE_MAX_AZ_HIGH; maxAirAz = CINE_MAX_AZ_AIR; maxElev = CINE_MAX_ELEV
                baseOrbit = 0.96f; baseWide = 0.58f; baseAirMix = 0.32f; baseDist = 0.60f
                baseWidth = 0.98f; baseAir = 0.82f; baseRefl = 0.86f; baseSide = 8.6f
                if (chorusLike) { baseOrbit += 0.04f; baseSide += 0.3f; baseDist += 0.04f }
                if (dropLike) { baseOrbit += 0.06f; baseSide += 0.5f; baseDist += 0.08f }
                if (climaxLike) { baseOrbit += 0.05f; baseSide += 0.5f; baseDist += 0.10f }
                if (breakLike || bridgeLike) { baseOrbit -= 0.08f; baseSide -= 0.7f; baseDist -= 0.06f }
                if (buildLike) { baseOrbit -= 0.02f; baseDist += 0.05f }
            }
            else -> {
                maxOrbit = DREAM_MAX_ORBIT; maxWide = DREAM_MAX_WIDE; maxAirMix = DREAM_MAX_AIRMIX
                maxBody = DREAM_MAX_AZ_BODY; maxHigh = DREAM_MAX_AZ_HIGH; maxAirAz = DREAM_MAX_AZ_AIR; maxElev = DREAM_MAX_ELEV
                baseOrbit = 0.90f; baseWide = 0.52f; baseAirMix = 0.24f; baseDist = 0.66f
                baseWidth = 0.92f; baseAir = 0.76f; baseRefl = 0.84f; baseSide = 8.10f
                if (chorusLike || instrumental) { baseOrbit += 0.04f; baseAirMix += 0.04f; baseSide += 0.3f; baseDist += 0.03f }
                if (dropLike || climaxLike) { baseOrbit += 0.05f; baseDist += 0.06f; baseSide += 0.4f }
                if (bridgeLike) { baseOrbit -= 0.04f; baseDist += 0.08f; baseWidth -= 0.04f }
                if (breakLike) { baseOrbit -= 0.10f; baseSide -= 0.9f; baseDist += 0.05f }
            }
        }
        // v0.34 anticipation offsets (bounded; zero when no confident cue is held).
        if (anticipationActive) {
            baseOrbit = (baseOrbit + 0.05f * expansionRamp + 0.05f * openBurst + 0.03f * denseRamp - 0.06f * calmRamp).coerceIn(0f, 1f)
            baseWide = (baseWide + 0.03f * expansionRamp + 0.04f * openBurst - 0.03f * calmRamp).coerceIn(0f, 1f)
            baseDist = (baseDist + 0.05f * expansionRamp + 0.05f * openBurst - 0.04f * calmRamp).coerceIn(0.05f, 0.92f)
            baseAirMix = (baseAirMix + 0.04f * openBurst + 0.02f * expansionRamp).coerceIn(0f, 1f)
            baseSide = (baseSide + 0.6f * openBurst + 0.3f * expansionRamp - 0.4f * calmRamp).coerceIn(0f, SIDE_MAX_DB)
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
        val vAir = if (voiceProtect) VOICE_AIR_SCALE else 1f
        val tAirAz = (maxAirAz * g.air * gate * vAir).coerceIn(-1f, 1f)
        val effDistBias = 0.30f * max(abs(tBody), max(abs(tHigh), abs(tAirAz)))
        val tDist = (baseDist + g.dist * gate + effDistBias).coerceIn(0.12f, 0.90f)
        val tElev = (maxElev * g.elev * gate).coerceIn(-0.45f, 0.45f)
        val tWidth = (baseWidth + g.width * gate).coerceIn(0.30f, 1f)
        val tAir = (baseAir + g.airDelta * gate).coerceIn(0f, 1f)
        val tRefl = (baseRefl + g.refl * gate).coerceIn(0f, 1f)
        val tSide = ((baseSide + g.side * 1.3f * gate) * wideScale * gate).coerceIn(0f, SIDE_MAX_DB)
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
        val d = SpatialDirectiveV035(
            style = style, active = true,
            orbitMix = orbitMix, wideMix = wideMix, airMix = airMix,
            azimuth = azimuth, azimuthHigh = azimuthHigh, azimuthAir = azimuthAir,
            distance = distance, elevation = elevation, width = width, air = air, reflections = reflections,
            reverbDb = reverbDb, bassTrimDb = 0f, sideBoostDb = sideBoostDb, protectVoice = protectVoiceEffective,
            components = SpatialDirectiveV035.COMPONENT_ALL, neutral = false, guardianVeto = false,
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
            wetGuardDb = telemetry?.base?.wetGuardGainDb ?: 0f,
            bassGuardDb = if (telemetry != null && telemetry.base.bassGuardGainDb > 1e-6f) 20f * kotlin.math.log10(telemetry.base.bassGuardGainDb) else 0f,
            saturationStatus = saturationReport.status,
            voiceAction = voiceReport.action,
            coordOwner = coord.owner, coordStatus = coord.status, coordAction = coord.action,
            voiceConfidence = telemetry?.base?.voiceConfidence ?: 0f,
            midWetScale = telemetry?.base?.midWetScale ?: 1f,
            roleV034 = und.role.name, roleLabelV034 = und.role.label, roleConfidenceV034 = und.roleConfidence,
            densityChange = und.densityChange, rhythmChange = und.rhythmChange, ambienceChange = und.ambienceChange,
            lookaheadSource = cueSource, lookaheadMs = cueLookaheadMs, upcomingEvent = cueEvent,
            upcomingEventMs = cueTimeMs, upcomingConfidence = cueConf,
            anticipation = anticipationLevel, anticipationActive = anticipationActive,
            command = SpatialCommandsV035.spatialCommandFor(und.role), trajectory = gestureKind.name,
            timestampMs = nowMs,
        )
        lastDirective = d
        return d
    }

    private fun neutralDirective(
        style: AtmosphereStyle, st: MusicStateV030, snap: DetectorSnapshot, report: GuardianReportV033,
        nowMs: Long, emergency: Boolean, reason: String,
    ): SpatialDirectiveV035 = SpatialDirectiveV035(
        style = style, active = true, neutral = true, guardianVeto = emergency, ceilingLimited = emergency,
        guardianFlags = report.diagFlags, trimFactor = if (emergency) 0f else report.trimTarget,
        reverbDb = REVERB_OFF_DB, bassTrimDb = 0f, components = SpatialDirectiveV035.COMPONENT_ALL,
        sectionV030 = st.section.name, sectionLabel = st.section.label, sectionProbability = st.sectionProbability,
        sectionConfident = st.sectionConfident, transitionV030 = st.transition.name,
        emotionDominant = st.emotion.dominant.name, emotion = st.emotion, instruments = st.instruments,
        density = st.density, tempoBpm = st.tempoBpm, tempoConfidence = st.tempoConfidence,
        dropAnticipation = st.dropAnticipation, gesture = GestureKindV035.HOLD.name, gestureKind = GestureKindV035.HOLD.label,
        musicState = st.reason, moment = st.section.label, momentConfidence = st.sectionProbability,
        section = st.section.label, event = snap.event, eventConfidence = snap.eventConfidence,
        movement = GestureKindV035.HOLD.name, reason = reason, guardianChecks = report.checks,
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
        gestureKind = GestureKindV035.HOLD; gestureDurMs = 0L
    }

    private fun slew(cur: Float, target: Float, maxStep: Float): Float {
        if (!target.isFinite()) return cur
        val d = target - cur
        return if (abs(d) <= maxStep) target else cur + maxStep * if (d > 0f) 1f else -1f
    }

    /** +1 = expansion/recede, -1 = approach/gather, 0 = neutral or mixed shape. */
    private fun polarityOf(kind: GestureKindV035): Int = when (kind) {
        GestureKindV035.DIVERGE, GestureKindV035.DISPERSION, GestureKindV035.SPIRAL_OUT,
        GestureKindV035.DEPTH_PULL, GestureKindV035.DEPTH -> 1
        GestureKindV035.GATHER, GestureKindV035.CONVERGE, GestureKindV035.SPIRAL_IN,
        GestureKindV035.DEPTH_PUSH -> -1
        else -> 0
    }

    private fun startGesture(kind: GestureKindV035, durMs: Long, nowMs: Long) {
        if (kind != gestureKind) gestureChanges++
        val pol = polarityOf(kind)
        if (pol != 0) lastPolarity = pol
        gestureKind = kind
        gestureStartMs = nowMs
        gestureDurMs = durMs
        gestureSerial++
        gestureCounts[kind] = (gestureCounts[kind] ?: 0L) + 1L
        if (kind == GestureKindV035.SWEEP_LR) lastNormalWasLeftSweep = true
        else if (kind == GestureKindV035.SWEEP_RL) lastNormalWasLeftSweep = false
    }

    private fun nextSweepIsLeft(): Boolean = lastNormalWasLeftSweep != true

    // ---- v0.38 punctual accents / breathing helpers
    private fun accentGestureFor(style: AtmosphereStyle): GestureKindV035 = when (style) {
        // v0.40: DIRECTOR punctual accents are PING_PONG (short out-and-back point gesture),
        // clearly different from its long directional background sweeps (SWEEP_LR/RL, ARC).
        AtmosphereStyle.DIRECTOR -> GestureKindV035.PING_PONG
        AtmosphereStyle.CINEMATIC -> if (nextRand() < 0.5f) GestureKindV035.PING_PONG else GestureKindV035.ALTERNATE
        else -> if (nextRand() < 0.5f) GestureKindV035.FIGURE8 else GestureKindV035.SPIRAL
    }

    // DREAMSCAPE accents/breathing are disabled (D7); 0L is an unreachable safety fallback.
    private fun accentDuration(style: AtmosphereStyle): Long = when (style) {
        AtmosphereStyle.DIRECTOR -> 700L + (nextRand() * 250f).toLong()
        AtmosphereStyle.CINEMATIC -> 600L + (nextRand() * 250f).toLong()
        else -> 0L
    }

    private fun breathDuration(style: AtmosphereStyle): Long = when (style) {
        AtmosphereStyle.DIRECTOR -> 1_100L + (nextRand() * 700f).toLong()
        AtmosphereStyle.CINEMATIC -> 650L + (nextRand() * 500f).toLong()
        else -> 0L
    }

    private fun priorityDuration(style: AtmosphereStyle): Long = when (style) {
        AtmosphereStyle.DIRECTOR -> 1_900L + (nextRand() * 700f).toLong()
        AtmosphereStyle.CINEMATIC -> 900L + (nextRand() * 500f).toLong()
        AtmosphereStyle.DREAMSCAPE -> 1_300L + (nextRand() * 700f).toLong()
    }

    /** v0.33: shorter cycles → more executed gestures per minute in every mode, with distinct
     *  tempos: DIRECTOR slow and controlled, CINEMATIC dynamic, DREAMSCAPE organic. */
    private fun normalDuration(style: AtmosphereStyle, kind: GestureKindV035): Long {
        if (kind == GestureKindV035.HOLD) return when (style) {
            AtmosphereStyle.DIRECTOR -> 1_500L + (nextRand() * 800f).toLong()
            AtmosphereStyle.CINEMATIC -> 700L + (nextRand() * 450f).toLong()
            else -> 900L + (nextRand() * 600f).toLong()
        }
        return when (style) {
            AtmosphereStyle.DIRECTOR -> 3_000L + (nextRand() * 1_800f).toLong()
            AtmosphereStyle.CINEMATIC -> 950L + (nextRand() * 750f).toLong()
            else -> 1_550L + (nextRand() * 1_300f).toLong()
        }
    }

    private fun gestureForSection(section: MusicSectionV030, style: AtmosphereStyle): GestureKindV035? = when (section) {
        MusicSectionV030.CHORUS -> when (style) {
            AtmosphereStyle.DIRECTOR -> GestureKindV035.ARC
            AtmosphereStyle.CINEMATIC -> GestureKindV035.DISPERSION
            else -> if (nextRand() < 0.5f) GestureKindV035.ORBIT_FULL else GestureKindV035.ELLIPSE
        }
        MusicSectionV030.DROP -> when (style) {
            AtmosphereStyle.CINEMATIC -> GestureKindV035.ALTERNATE
            AtmosphereStyle.DREAMSCAPE -> GestureKindV035.CONVERGE_OPEN
            else -> GestureKindV035.DIVERGE
        }
        MusicSectionV030.CLIMAX -> when (style) {
            AtmosphereStyle.CINEMATIC -> if (nextRand() < 0.5f) GestureKindV035.ALTERNATE else GestureKindV035.RAPID_LR
            AtmosphereStyle.DREAMSCAPE -> if (nextRand() < 0.5f) GestureKindV035.FIGURE8 else GestureKindV035.SPIRAL_OUT
            else -> GestureKindV035.ARC
        }
        MusicSectionV030.BREAK -> when (style) {
            AtmosphereStyle.DIRECTOR -> GestureKindV035.HOLD
            AtmosphereStyle.CINEMATIC -> GestureKindV035.GATHER
            else -> GestureKindV035.DEPTH_PULL
        }
        MusicSectionV030.BUILD, MusicSectionV030.PRECHORUS -> when (style) {
            AtmosphereStyle.CINEMATIC -> GestureKindV035.GATHER
            AtmosphereStyle.DREAMSCAPE -> GestureKindV035.SPIRAL_IN
            else -> GestureKindV035.ARC
        }
        MusicSectionV030.BRIDGE -> when (style) {
            AtmosphereStyle.DIRECTOR -> GestureKindV035.HOLD
            AtmosphereStyle.CINEMATIC -> GestureKindV035.CONVERGE
            else -> GestureKindV035.SPIRAL
        }
        MusicSectionV030.INSTRUMENTAL -> when (style) {
            AtmosphereStyle.DIRECTOR -> GestureKindV035.ORBIT_CW
            AtmosphereStyle.CINEMATIC -> GestureKindV035.FIGURE8
            else -> if (nextRand() < 0.45f) GestureKindV035.ORGANIC else if (nextRand() < 0.5f) GestureKindV035.HELIX else GestureKindV035.ORBIT_FULL
        }
        MusicSectionV030.INTRO -> GestureKindV035.ARC
        MusicSectionV030.OUTRO -> GestureKindV035.DEPTH_PULL
        MusicSectionV030.TRANSITION -> when (style) {
            AtmosphereStyle.CINEMATIC -> GestureKindV035.ORIENTATION
            AtmosphereStyle.DREAMSCAPE -> GestureKindV035.SPIRAL_OUT
            else -> GestureKindV035.ARC
        }
        else -> null
    }

    private fun mapScoreGesture(g: String, style: AtmosphereStyle): GestureKindV035? = when (g.uppercase()) {
        "ALTERNATE" -> if (style == AtmosphereStyle.DIRECTOR) GestureKindV035.ARC else GestureKindV035.ALTERNATE
        "SPIRAL" -> GestureKindV035.SPIRAL
        "FIGURE8" -> GestureKindV035.FIGURE8
        "ORBIT" -> if (nextRand() < 0.5f) GestureKindV035.ORBIT_CW else GestureKindV035.ORBIT_CCW
        "GATHER" -> GestureKindV035.GATHER
        "HOLD" -> GestureKindV035.HOLD
        "SWEEP" -> if (nextSweepIsLeft()) GestureKindV035.SWEEP_LR else GestureKindV035.SWEEP_RL
        "ARC" -> GestureKindV035.ARC
        "DEPTH", "TAIL_DEPTH", "ENTER" -> if (style == AtmosphereStyle.DIRECTOR) GestureKindV035.DEPTH else GestureKindV035.DEPTH_PUSH
        "WIDE_OPEN" -> if (style == AtmosphereStyle.DIRECTOR) GestureKindV035.ARC else GestureKindV035.DIVERGE
        "ORIENTATION_SHIFT" -> GestureKindV035.ORIENTATION
        "ORBIT_FULL" -> if (style == AtmosphereStyle.DIRECTOR) GestureKindV035.ORBIT_CW else GestureKindV035.ORBIT_FULL
        "ELLIPSE" -> GestureKindV035.ELLIPSE
        "SPIRAL_UP" -> if (style == AtmosphereStyle.DIRECTOR) GestureKindV035.SPIRAL else GestureKindV035.SPIRAL_OUT
        "SPIRAL_DOWN" -> if (style == AtmosphereStyle.DIRECTOR) GestureKindV035.SPIRAL else GestureKindV035.SPIRAL_IN
        "FRONT_BACK" -> if (style == AtmosphereStyle.DIRECTOR) GestureKindV035.DEPTH else GestureKindV035.FRONT_BACK
        "OPEN_ALTERNATE" -> when (style) {
            AtmosphereStyle.DIRECTOR -> GestureKindV035.DIVERGE
            AtmosphereStyle.CINEMATIC -> GestureKindV035.ALTERNATE
            else -> GestureKindV035.CONVERGE_OPEN
        }
        "DIVERGE_DEEP" -> GestureKindV035.DIVERGE
        "ORGANIC" -> GestureKindV035.ORGANIC
        "SPIRAL_IN" -> GestureKindV035.SPIRAL_IN
        "SPIRAL_OUT" -> GestureKindV035.SPIRAL_OUT
        "CONVERGE_OPEN" -> GestureKindV035.CONVERGE_OPEN
        "RAPID" -> if (nextSweepIsLeft()) GestureKindV035.RAPID_LR else GestureKindV035.RAPID_RL
        "ELEVATE" -> GestureKindV035.ELEVATE
        "HELIX" -> GestureKindV035.HELIX
        "PING_PONG" -> GestureKindV035.PING_PONG
        else -> null
    }

    private fun pickNormalGesture(style: AtmosphereStyle, st: MusicStateV030): GestureKindV035 {
        // v0.34 weighted vocabulary: DIRECTOR stays natural and slow, CINEMATIC is dynamic with
        // fast passes / gather-open / depth pushes, DREAMSCAPE favours organic, spirals and orbits.
        val weights: List<Pair<GestureKindV035, Float>> = when (style) {
            AtmosphereStyle.DIRECTOR -> {
                val slow = if (st.calm || st.section == MusicSectionV030.BREAK) 0.60f else 1f
                listOf(
                    GestureKindV035.SWEEP_LR to 0.12f * slow, GestureKindV035.SWEEP_RL to 0.12f * slow,
                    GestureKindV035.ARC to 0.16f * slow, GestureKindV035.ORBIT_CW to 0.10f * slow,
                    GestureKindV035.ORBIT_CCW to 0.10f * slow, GestureKindV035.CONVERGE to 0.05f,
                    GestureKindV035.DIVERGE to 0.05f, GestureKindV035.DEPTH_PUSH to 0.04f,
                    GestureKindV035.DEPTH_PULL to 0.04f, GestureKindV035.ELLIPSE to 0.05f,
                    GestureKindV035.ELEVATE to 0.03f, GestureKindV035.HOLD to 0.10f,
                )
            }
            AtmosphereStyle.CINEMATIC -> listOf(
                GestureKindV035.SWEEP_LR to 0.07f, GestureKindV035.SWEEP_RL to 0.07f,
                GestureKindV035.ARC to 0.06f, GestureKindV035.CONVERGE to 0.09f, GestureKindV035.DIVERGE to 0.11f,
                GestureKindV035.GATHER to 0.07f, GestureKindV035.DISPERSION to 0.10f,
                GestureKindV035.DEPTH_PUSH to 0.04f, GestureKindV035.DEPTH_PULL to 0.04f,
                GestureKindV035.FRONT_BACK to 0.03f, GestureKindV035.ORIENTATION to 0.05f,
                GestureKindV035.ALTERNATE to 0.10f, GestureKindV035.RAPID_LR to 0.04f,
                GestureKindV035.RAPID_RL to 0.04f, GestureKindV035.ORBIT_FULL to 0.06f,
                GestureKindV035.CONVERGE_OPEN to 0.05f, GestureKindV035.SPIRAL_OUT to 0.05f,
                GestureKindV035.HELIX to 0.04f, GestureKindV035.PING_PONG to 0.06f,
            )
            else -> listOf(
                GestureKindV035.ORBIT_CW to 0.06f, GestureKindV035.ORBIT_CCW to 0.06f,
                GestureKindV035.ORBIT_FULL to 0.08f, GestureKindV035.ELLIPSE to 0.09f,
                GestureKindV035.SPIRAL to 0.08f, GestureKindV035.SPIRAL_IN to 0.08f, GestureKindV035.SPIRAL_OUT to 0.08f,
                GestureKindV035.FIGURE8 to 0.10f, GestureKindV035.ORGANIC to 0.12f,
                GestureKindV035.CONVERGE_OPEN to 0.06f, GestureKindV035.FRONT_BACK to 0.05f,
                GestureKindV035.DEPTH_PUSH to 0.05f, GestureKindV035.DEPTH_PULL to 0.05f,
                GestureKindV035.ELEVATE to 0.04f, GestureKindV035.HELIX to 0.09f, GestureKindV035.PING_PONG to 0.03f,
            )
        }
        // v0.40: musical-context and polarity bias (kept outside update() for JIT size).
        val highEnergy = st.section == MusicSectionV030.CHORUS || st.section == MusicSectionV030.DROP ||
            st.section == MusicSectionV030.CLIMAX || st.transition == MusicTransitionV030.DROP
        val gathering = st.section == MusicSectionV030.BUILD || st.section == MusicSectionV030.PRECHORUS ||
            st.section == MusicSectionV030.BREAK || st.transition == MusicTransitionV030.BUILD_UP
        val adjusted = ArrayList<Pair<GestureKindV035, Float>>(weights.size)
        for ((kind, w) in weights) {
            var ww = w
            if (kind == gestureKind) ww *= 0.20f
            if (kind == GestureKindV035.SWEEP_LR && lastNormalWasLeftSweep == true) ww *= 0.15f
            if (kind == GestureKindV035.SWEEP_RL && lastNormalWasLeftSweep == false) ww *= 0.15f
            if (kind == GestureKindV035.ORBIT_CW && gestureKind == GestureKindV035.ORBIT_CCW) ww *= 1.25f
            if (kind == GestureKindV035.ORBIT_CCW && gestureKind == GestureKindV035.ORBIT_CW) ww *= 1.25f
            val pol = polarityOf(kind)
            if (style == AtmosphereStyle.CINEMATIC) {
                if (highEnergy && pol > 0) ww *= 1.45f
                if (gathering && pol < 0) ww *= 1.45f
            } else if (style == AtmosphereStyle.DREAMSCAPE && pol != 0 && lastPolarity != 0) {
                // Alternate expansion (+1) and approach (-1) instead of repeating one direction.
                ww *= if (pol == -lastPolarity) 1.65f else 0.55f
            }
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

    private fun scaleGesture(g: GestureSampleV035, s: Float): GestureSampleV035 = GestureSampleV035(
        body = g.body * s, high = g.high * s, air = g.air * s, dist = g.dist * s, elev = g.elev * s,
        side = g.side * s, width = g.width * s, airDelta = g.airDelta * s, refl = g.refl * s,
    )

    /**
     * v0.33 gesture shapes. Every shape starts at 0, ends at 0 (env = sin²(πp)) and every L/R
     * orienting channel is built ONLY from m1 = 2·sin(2πp)·env (peak 1.0) and m2 = 4.5·sin(4πp)·env
     * (double rate, peak 1.0), both with EXACTLY zero mean over the cycle. v0.32 used phase-lagged
     * sines (lag1, lag1b, c1, 0.94·p+0.03 …) whose envelope-weighted mean is not zero: each
     * gesture therefore left a small residual pan on the high/air layers and the rendered image
     * drifted to one side. The zero-mean m1/m2 basis removes that structural bias at the source;
     * the stage's slow balance counter-weight only has to catch what partial gestures leave.
     */
    private fun gestureShape(kind: GestureKindV035, p: Float): GestureSampleV035 {
        val pc = p.coerceIn(0f, 1f)
        val env = sin(PI * pc).let { (it * it).toFloat() }
        if (env <= 1e-6f || kind == GestureKindV035.HOLD) return GestureSampleV035()
        val s1 = sin(2.0 * PI * pc).toFloat()
        val s2 = sin(4.0 * PI * pc).toFloat()
        val m1 = 2.0f * s1 * env
        val m2 = 4.5f * s2 * env
        return when (kind) {
            GestureKindV035.HOLD -> GestureSampleV035()
            GestureKindV035.SWEEP_LR -> GestureSampleV035(
                body = m1, high = 0.90f * m1, air = -0.85f * m1, dist = 0.05f * m2,
                elev = 0.05f * m1, side = 0.40f * m1, width = 0.04f * env,
            )
            GestureKindV035.SWEEP_RL -> GestureSampleV035(
                body = -m1, high = -0.90f * m1, air = 0.85f * m1, dist = 0.05f * m2,
                elev = -0.05f * m1, side = -0.40f * m1, width = 0.04f * env,
            )
            GestureKindV035.ARC -> GestureSampleV035(
                body = 0.92f * m1, high = 0.96f * m1, air = -0.90f * m1, dist = 0.10f * env,
                elev = 0.12f * m2, side = 0.55f * m1, width = 0.05f * env,
            )
            GestureKindV035.ORBIT_CW -> GestureSampleV035(
                body = m1, high = 0.92f * m2, air = -0.85f * m2,
                dist = 0.14f * m2, elev = 0.14f * m1, side = 0.40f * m1, width = 0.04f * env,
            )
            GestureKindV035.ORBIT_CCW -> GestureSampleV035(
                body = -m1, high = 0.92f * m2, air = 0.85f * m2,
                dist = 0.14f * m2, elev = -0.14f * m1, side = -0.40f * m1, width = 0.04f * env,
            )
            GestureKindV035.SPIRAL -> GestureSampleV035(
                body = m2, high = -0.86f * m2, air = 0.86f * m1,
                dist = 0.16f * m1, elev = 0.12f * m2, side = 0.80f * m1, width = 0.08f * env, airDelta = 0.06f * env,
            )
            GestureKindV035.FIGURE8 -> GestureSampleV035(
                body = 0.85f * m1, high = 0.92f * m2, air = -0.82f * m2,
                dist = 0.08f * m2, elev = 0.09f * m1, side = 0.60f * m2, width = 0.04f * env,
            )
            GestureKindV035.CONVERGE -> GestureSampleV035(
                body = 0.85f * m1, high = -0.92f * m1, air = -0.90f * m1,
                dist = -0.14f * env, side = -1.9f * env, width = -0.20f * env, airDelta = -0.06f * env,
            )
            GestureKindV035.DIVERGE, GestureKindV035.DISPERSION -> GestureSampleV035(
                body = 0.85f * m1, high = -0.92f * m1, air = 0.85f * m1,
                dist = 0.14f * env, side = 1.8f * env, width = 0.20f * env, airDelta = 0.07f * env,
            )
            GestureKindV035.GATHER -> GestureSampleV035(
                body = 0.85f * m1, high = -0.88f * m1, air = -0.65f * m1,
                dist = -0.12f * env, side = -1.6f * env, width = -0.16f * env, airDelta = -0.05f * env,
            )
            GestureKindV035.DEPTH -> GestureSampleV035(
                body = 0.35f * m1, high = -0.45f * m1, air = 0.60f * m1,
                dist = 0.24f * env, elev = 0.08f * m1, side = 0.30f * m1, refl = 0.12f * env,
            )
            GestureKindV035.ORIENTATION -> GestureSampleV035(
                body = 0.75f * m1, high = 0.88f * m2, air = -0.82f * m2,
                dist = 0.06f * m2, elev = 0.08f * m1, side = 0.50f * m1, width = 0.04f * env,
            )
            GestureKindV035.ALTERNATE -> GestureSampleV035(
                body = 0.70f * m2, high = -0.85f * m2, air = 0.75f * m2,
                dist = 0.05f * m2, elev = 0.05f * m2, side = 0.80f * m2, width = 0.06f * env,
            )
            GestureKindV035.ORBIT_FULL -> GestureSampleV035(
                body = m1, high = 0.90f * m2, air = -0.85f * m1,
                dist = 0.14f * m2, elev = 0.18f * m1, side = 0.55f * m1, width = 0.05f * env,
            )
            GestureKindV035.ELLIPSE -> GestureSampleV035(
                body = 0.96f * m1, high = -0.75f * m1, air = 0.92f * m2,
                dist = 0.16f * m2, elev = 0.16f * m1, side = 0.65f * m1, width = 0.06f * env,
            )
            GestureKindV035.SPIRAL_UP -> GestureSampleV035(
                body = 0.90f * m2, high = 0.86f * m2, air = -0.86f * m1,
                dist = 0.14f * m1, elev = 0.22f * m1, side = 0.60f * m1, width = 0.05f * env, refl = 0.08f * env,
            )
            GestureKindV035.SPIRAL_DOWN -> GestureSampleV035(
                body = -0.90f * m2, high = 0.86f * m2, air = -0.86f * m1,
                dist = -0.14f * m1, elev = -0.22f * m1, side = -0.60f * m1, width = 0.05f * env, refl = -0.06f * env,
            )
            GestureKindV035.FRONT_BACK -> GestureSampleV035(
                body = 0.60f * m1, high = -0.55f * m1, air = 0.60f * m1,
                dist = 0.26f * m1, elev = 0.10f * m1, side = 0.34f * m1, refl = 0.16f * m2,
            )
            // ---- v0.34 new trajectories (all zero at p=0/1 and zero mean; env is symmetric)
            GestureKindV035.RAPID_LR -> {
                val m3 = 3.2f * sin(6.0 * PI * pc).toFloat() * env
                GestureSampleV035(body = 0.88f * m3, high = -0.85f * m3, air = 0.80f * m3, dist = 0.06f * m2, side = 0.70f * m3, width = 0.05f * env, elev = 0.05f * m3)
            }
            GestureKindV035.RAPID_RL -> {
                val m3 = 3.2f * sin(6.0 * PI * pc).toFloat() * env
                GestureSampleV035(body = -0.88f * m3, high = 0.85f * m3, air = -0.80f * m3, dist = 0.06f * m2, side = -0.70f * m3, width = 0.05f * env, elev = -0.05f * m3)
            }
            GestureKindV035.SPIRAL_IN -> GestureSampleV035(
                body = m2, high = -0.86f * m2, air = 0.86f * m1, dist = -0.22f * env, elev = 0.10f * m1,
                side = 0.70f * m1, width = 0.06f * env, refl = -0.08f * env, airDelta = -0.04f * env,
            )
            GestureKindV035.SPIRAL_OUT -> GestureSampleV035(
                body = m2, high = -0.86f * m2, air = 0.86f * m1, dist = 0.22f * env, elev = 0.16f * m1,
                side = 0.75f * m1, width = 0.10f * env, refl = 0.10f * env, airDelta = 0.06f * env,
            )
            GestureKindV035.ORGANIC -> {
                val o1 = (0.80 * sin(4.0 * PI * pc) + 0.45 * sin(6.0 * PI * pc) + 0.30 * sin(10.0 * PI * pc)).toFloat() * env
                val o2 = (0.70 * sin(6.0 * PI * pc) - 0.50 * sin(4.0 * PI * pc) + 0.35 * sin(12.0 * PI * pc)).toFloat() * env
                val od = (0.80 * sin(4.0 * PI * pc) + 0.50 * sin(8.0 * PI * pc)).toFloat() * env
                val oe = (0.70 * sin(6.0 * PI * pc) + 0.40 * sin(10.0 * PI * pc)).toFloat() * env
                GestureSampleV035(body = o1, high = o2, air = -0.80f * o2, dist = 0.22f * od, elev = 0.24f * oe, side = 0.60f * o1, width = 0.08f * env, airDelta = 0.05f * env, refl = 0.08f * od)
            }
            GestureKindV035.CONVERGE_OPEN -> {
                // converge in the first half (side/width narrow, distance close), open in the second.
                val g1 = m1
                GestureSampleV035(body = 0.75f * m2, high = -0.85f * m2, air = 0.80f * m1, dist = -0.20f * g1,
                    elev = 0.10f * m2, side = -2.2f * g1, width = -0.18f * g1, airDelta = -0.04f * g1, refl = -0.12f * g1)
            }
            GestureKindV035.DEPTH_PUSH -> GestureSampleV035(
                body = 0.40f * m1, high = -0.55f * m1, air = 0.55f * m1, dist = -0.30f * env, elev = 0.06f * m1,
                side = 0.25f * m1, refl = -0.14f * env, airDelta = -0.06f * env,
            )
            GestureKindV035.DEPTH_PULL -> GestureSampleV035(
                body = -0.35f * m1, high = 0.50f * m1, air = -0.50f * m1, dist = 0.30f * env, elev = -0.05f * m1,
                side = -0.25f * m1, refl = 0.16f * env, airDelta = 0.08f * env,
            )
            GestureKindV035.HELIX -> GestureSampleV035(
                body = 0.95f * m1, high = 0.92f * m2, air = -0.88f * m2,
                dist = 0.22f * m1, elev = 0.30f * m2, side = 0.70f * m1, width = 0.07f * env,
                airDelta = 0.05f * env, refl = 0.10f * env,
            )
            GestureKindV035.PING_PONG -> GestureSampleV035(
                body = 0.92f * m2, high = -0.90f * m2, air = 0.88f * m2,
                dist = -0.20f * m2, elev = 0.08f * m2, side = 0.85f * m2, width = 0.08f * env,
                airDelta = 0.04f * env, refl = 0.08f * env,
            )
            GestureKindV035.ELEVATE -> {
                val arc = sin(PI * pc).let { (it * it * it).toFloat() }
                GestureSampleV035(body = 0.35f * m1, high = -0.40f * m1, air = 0.45f * m1, elev = 1.05f * arc,
                    dist = 0.10f * m1, side = 0.25f * m1, refl = 0.06f * env)
            }
            GestureKindV035.DESCEND -> {
                val arc = sin(PI * pc).let { (it * it * it).toFloat() }
                GestureSampleV035(body = -0.35f * m1, high = 0.40f * m1, air = -0.45f * m1, elev = -1.05f * arc,
                    dist = 0.10f * m1, side = -0.25f * m1, refl = 0.06f * env)
            }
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

/** v0.37 — complete control-thread stack: event detector + profile + director + score follower. */
class SmartSpatialSystemV040(private val sampleRate: Int = 48000) {
    val detector = MusicEventDetectorV023()
    val analyzer = MusicProfileAnalyzerV024()
    val director = SmartSpatialDirectorV040(sampleRate)
    val follower = SpatialScoreFollowerV030()
    val intelligence: MusicAnalysisEngineV030 get() = director.intelligence
    val guardian: AudioQualityGuardianV033 get() = director.guardian
    var lastSnapshot: DetectorSnapshot? = null
        private set
    var lastContext: MusicalContextV024 = MusicalContextV024()
        private set
    var lastDirective: SpatialDirectiveV035 = SpatialDirectiveV035()
        private set
    var lastScoreHint: ScoreHintV030 = ScoreHintV030()
        private set
    /** v0.34 pre-analysed predictive timeline (indexed on the track position). */
    var timeline: PredictiveTimelineV035? = null
        private set
    /** v0.34 lookahead cue actually used by the director on the last tick. */
    var lastLookahead: LookaheadCueV035 = LookaheadCueV035()
        private set
    private var lastTrackKey: String? = null
    private var wasActive = false

    fun reset() {
        detector.reset(); analyzer.reset(); director.reset(); follower.clear()
        lastSnapshot = null; lastContext = MusicalContextV024(); lastDirective = SpatialDirectiveV035(); lastScoreHint = ScoreHintV030()
        timeline = null; lastLookahead = LookaheadCueV035()
        wasActive = false; lastTrackKey = null
    }

    /** Load a v0.34 predictive timeline (file pre-analysis); null clears it. */
    fun loadTimeline(tl: PredictiveTimelineV035?, expectedTrackKey: String? = null) {
        if (tl == null) { timeline = null; return }
        if (expectedTrackKey != null && tl.trackKey != expectedTrackKey) { timeline = null; return }
        timeline = tl
    }

    /** Load a pre-analysed score for a local track; null clears it (track change / unsupported file). */
    fun loadScore(score: SpatialScoreV030?, expectedTrackKey: String? = null) {
        if (score == null) { follower.clear(); lastScoreHint = ScoreHintV030(); return }
        if (expectedTrackKey != null && score.trackKey != expectedTrackKey) {
            follower.clear(); lastScoreHint = ScoreHintV030(reason = "score ignoré : autre piste"); return
        }
        follower.load(score, expectedTrackKey)
    }

    fun clearScore() {
        // v0.38 FIX: V0.35/V0.37 left the previous `lastScoreHint` marked loaded after a clear,
        // so the UI and the director kept believing a score was active until the next update.
        follower.clear(); timeline = null
        lastScoreHint = ScoreHintV030(reason = "aucun score chargé")
        lastLookahead = LookaheadCueV035()
    }

    /** v0.35: seek / flush / fallback — stale anticipation commands are dropped at once. */
    fun seekReset() {
        director.resetAnticipation()
        lastLookahead = LookaheadCueV035()
        lastScoreHint = ScoreHintV030()
    }

    /** Call before tick with the player position (or -1 when unavailable / external capture). */
    fun updatePlayback(positionMs: Long, playing: Boolean, nowMs: Long) {
        val live = director.intelligence.lastState
        lastScoreHint = follower.update(positionMs, playing, nowMs, live.section, live.sectionProbability)
    }

    /**
     * v0.34 — builds the lookahead cue from the pre-analysed timeline at the player position.
     * Only future events within 1.8 s are considered; the first actionable one wins with a fixed
     * priority (drop cue > drop > build > chorus/climax > calm > energy). Confidence comes from
     * the pre-analyzer; a CUE ANTICIPATE_DROP placed ~1 s before the drop gives its exact target.
     */
    fun timelineCue(positionMs: Long, trusted: Boolean): LookaheadCueV035? {
        val tl = timeline ?: return null
        if (!trusted || positionMs < 0L) return null
        // Fixed priority, not first-in-time: a DROP preparation dominates a BUILD suggestion even
        // if the BUILD event starts earlier in the window. Among equal priorities the earliest wins.
        var best: LookaheadCueV035? = null
        var bestRank = Int.MAX_VALUE
        for (e in tl.window(positionMs, 1_800L)) {
            val target = if (e.kind == "CUE") Regex("targetAtMs=(\\d+)").find(e.params)?.groupValues?.get(1)?.toLongOrNull() ?: e.atMs else e.atMs
            val dt = (target - positionMs).coerceAtLeast(0L).toInt()
            val mapped: Pair<String, Float>? = when {
                e.kind == "CUE" && e.value == "ANTICIPATE_DROP" -> "DROP" to e.confidence
                e.kind == "TRANSITION" && e.value == "DROP" -> "DROP" to e.confidence
                e.kind == "SECTION" && e.value == "DROP" -> "DROP" to e.confidence
                e.kind == "TRANSITION" && e.value == "BUILD_UP" -> "BUILD" to e.confidence
                e.kind == "SECTION" && e.value == "BUILD" -> "BUILD" to e.confidence
                e.kind == "SECTION" && e.value == "PRECHORUS" -> "BUILD" to e.confidence * 0.8f
                e.kind == "SECTION" && e.value in setOf("CHORUS", "CLIMAX") -> "DENSE" to e.confidence * 0.8f
                e.kind == "SECTION" && e.value == "OUTRO" -> "CALM" to e.confidence * 0.8f
                e.kind == "TRANSITION" && e.value == "BREAK" -> "CALM" to e.confidence * 0.8f
                e.kind == "ENERGY" && e.value == "FALL" -> "ENERGY_FALL" to e.confidence * 0.8f
                e.kind == "ENERGY" && e.value == "RISE" -> "BUILD" to e.confidence * 0.8f
                else -> null
            }
            if (mapped != null) {
                val rank = when (mapped.first) { "DROP" -> 0; "BUILD" -> 1; "DENSE" -> 2; "CALM", "ENERGY_FALL" -> 3; else -> 4 }
                if (rank < bestRank || (rank == bestRank && best != null && dt < best.timeToEventMs)) {
                    bestRank = rank
                    best = LookaheadCueV035(
                        source = "preanalysis", lookaheadMs = dt, event = mapped.first, timeToEventMs = dt,
                        confidence = mapped.second.coerceIn(0f, 1f), stable = true,
                    )
                }
            }
        }
        return best
    }

    fun stop(nowMs: Long, style: AtmosphereStyle, reason: String): SpatialDirectiveV035 {
        if (wasActive) {
            detector.reset(); analyzer.reset(); wasActive = false; lastSnapshot = null
        }
        val d = director.stop(nowMs, style, reason)
        lastDirective = d
        return d
    }

    /** v0.37: active safe startup scene pushed before the first audio block (SMART pre-activated). */
    fun startupDirective(style: AtmosphereStyle, nowMs: Long): SpatialDirectiveV035 {
        wasActive = true
        val d = director.startupDirective(style, nowMs)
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
        telemetry: StageTelemetryV035?,
        nowMs: Long,
        playbackPositionMs: Long = -1L,
        playing: Boolean = false,
        lookaheadStream: LookaheadCueV035? = null,
    ): SpatialDirectiveV035 {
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
        // v0.34 lookahead merge.
        //  1. pre-analysed timeline is trusted when the follower is in sync (or no score is loaded);
        //  2. the live buffered-future cue (external sources) is used when no trusted file cue
        //     exists and its confidence is meaningful;
        //  3. a trusted score hint with an upcoming drop also produces a pre-analysis cue;
        //  4. otherwise no cue (real-time only): the director behaves like v0.33.
        val trusted = !lastScoreHint.loaded || lastScoreHint.inSync
        val tlCue = timelineCue(playbackPositionMs, trusted)
        val hintCue: LookaheadCueV035? = if (lastScoreHint.inSync && playbackPositionMs >= 0L && lastScoreHint.upcomingDropMs in 0..1_800L && timeline == null) {
            LookaheadCueV035(source = "preanalysis", lookaheadMs = lastScoreHint.upcomingDropMs.toInt(),
                event = "DROP", timeToEventMs = lastScoreHint.upcomingDropMs.toInt(),
                confidence = maxOf(0.55f, lastScoreHint.scoreSectionConfidence), stable = true)
        } else null
        val streamOk = lookaheadStream != null && lookaheadStream.source != "none" && lookaheadStream.stable &&
            (lookaheadStream.confidence >= 0.25f || lookaheadStream.event == "NONE")
        val merged: LookaheadCueV035 = when {
            tlCue != null -> tlCue
            hintCue != null -> hintCue
            streamOk && lookaheadStream != null -> lookaheadStream
            else -> LookaheadCueV035()
        }
        lastLookahead = merged
        lastDirective = director.update(snap, m, ctx, voiceAnchor, section, style, telemetry, nowMs, lastScoreHint, merged, playbackPositionMs)
        return lastDirective
    }
}
