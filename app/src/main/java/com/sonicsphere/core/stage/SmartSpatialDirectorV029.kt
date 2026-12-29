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
 * v0.29 — immutable directive produced by [SmartSpatialDirectorV029] on the control thread and
 * applied to the music by [MusicSpatialStageV029] on the audio thread. No added sound.
 *
 * Same physical quantities as v0.28 (orbit / wide weights, azimuts, side-boost dB, distance,
 * elevation, ImmersiveUnit width/air/reflections, reverb dB relative to the bass-free send, bass
 * trim <= 0) plus the v0.29 musical intelligence diagnostics (probabilistic section, transition,
 * density, gesture) and the new guardian trim (bounded, never a neutral fallback).
 */
data class SpatialDirectiveV029(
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
    val sideBoostDb: Float = 0f,
    val protectVoice: Boolean = false,
    val components: Int = COMPONENT_ALL,
    /** True only for a real silence / pause or a guardian emergency (out-of-range output). */
    val neutral: Boolean = false,
    /** True only for the guardian emergency (out-of-range output before the engine limiter). */
    val guardianVeto: Boolean = false,
    /** Guardian trim flags (GUARD_* constants) and effective multiplier applied by the director. */
    val guardianFlags: Int = 0,
    val rawOrbitMix: Float = 0f,
    val rawWideMix: Float = 0f,
    val rawAzimuth: Float = 0f,
    val rawAzimuthHigh: Float = 0f,
    val trimFactor: Float = 1f,
    val ceilingLimited: Boolean = false,
    // ---- v0.29 musical intelligence (probabilistic, diagnostics + direction)
    val sectionV029: String = "",
    val sectionProbability: Float = 0f,
    val transitionV029: String = "",
    val transitionProbability: Float = 0f,
    val density: Float = 0f,
    val gesture: String = "",
    val gestureProgress: Float = 0f,
    val musicState: String = "",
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
        const val COMPONENT_LATERAL = 1
        const val COMPONENT_WIDE = 2
        const val COMPONENT_DEPTH = 4
        const val COMPONENT_ORBIT = 8
        const val COMPONENT_BASS = 16
        const val COMPONENT_WIDTH = 32
        const val COMPONENT_ALL = 63
        /** Guardian flags (aligned with [AudioQualityGuardianV029]). */
        const val GUARD_WIDTH = AudioQualityGuardianV029.FLAG_WIDTH
        const val GUARD_DRIFT = AudioQualityGuardianV029.FLAG_DRIFT
        const val GUARD_DYNAMICS = AudioQualityGuardianV029.FLAG_DYNAMICS
        const val GUARD_BODY = AudioQualityGuardianV029.FLAG_BODY
        const val GUARD_BASS = AudioQualityGuardianV029.FLAG_BASS
        const val GUARD_CUT = AudioQualityGuardianV029.FLAG_CUT
        const val GUARD_EMERGENCY = AudioQualityGuardianV029.FLAG_EMERGENCY
    }

    /** Keeps only [componentMask] components (A/B bench: orbit only, wide only, depth only, bass only). */
    fun only(componentMask: Int): SpatialDirectiveV029 = copy(components = components and componentMask)
}

/**
 * v0.29 — musical spatial director of the three SMART identities (control thread only,
 * deterministic, no added sound).
 *
 * Built on v0.28 (same engines, same engines' gain limits, same mode baselines) with two changes:
 *
 *  1. STABILITY (docs/AUDIT_V029.md). The director no longer switches to neutral on low confidence,
 *     observation, clipping sources or guardian flags: the gate has a floor, the observation ramp
 *     applies ONCE per track (0.55 → 1 over 800 ms), hot / clipped masters keep the full treatment
 *     (the audio is still analysed), the guardian only trims the request smoothly (floor 0.45), and
 *     the reverb request never drops to -60 dB except for a real silence (600 ms below -68 dBFS).
 *     On pause / silence the stage holds the wet gain so the room decays naturally.
 *  2. ARTISTIC DIRECTION (docs/ARTISTIC_DIRECTION_V029.md). The azimuth / distance / side / width /
 *     elevation trajectories come from a gesture scheduler driven by the v0.29 musical state
 *     ([MusicAnalysisEngineV029]): HOLD, SWEEP_LR/RL, ARC, CONVERGE, DIVERGE, DEPTH, ORIENTATION,
 *     SPIRAL, FIGURE8. Gestures last 3.5–11 s (mode-dependent), blend over 350 ms, start and end
 *     smoothly, and are synchronized with detected transitions (build → convergence, drop/climax →
 *     divergence/spiral, break → convergence/deep, section change → orientation change), with a
 *     1.8 s cooldown so a detection never triggers a jitter.
 *
 *  - DIRECTOR — natural and balanced: gentle sweeps / arcs, one convergence or divergence now and
 *    then, amplitude ×0.78, dwell 6–11 s, side +2.8 dB, reverb −18…−11 dB.
 *  - CINEMATIC — staged and changing perspective: wide sweeps, expressive convergences
 *    (build/break) and divergences (drop/climax), orientation flips on section changes,
 *    amplitude ×1.0, dwell 3.5–7 s, side +4.2 dB, reverb −16…−7.5 dB.
 *  - DREAMSCAPE — free, organic, immersive: figure-eight, spiral, depth journeys, arcs; no pure
 *    hold; amplitude ×1.0, dwell 4–9 s, side +4.6 dB, stable Reverb Room (never cut by the
 *    director except real silence).
 *
 * The bass band (< 180 Hz) stays outside the orbit, the width stage and the room; only the common
 * Bass Intelligence cut is applied (0 dB or ≤ −1.2 dB, never a boost).
 */
class SmartSpatialDirectorV029(private val sampleRate: Int = 48000) {
    companion object {
        const val OBSERVATION_MS = 800L
        const val DROP_TAU_S = 2.2f
        const val BREAK_TAU_S = 1.4f
        const val PHRASE_TAU_S = 1.4f
        const val RESUME_TAU_S = 1.6f
        const val ORBIT_HZ = 0.125f
        const val PERSPECTIVE_HZ = 0.034f
        const val CINE_BREATH_HZ = 0.050f
        const val CINE_PERSP_HZ = 0.068f
        const val DIR_HZ = 0.060f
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
        const val VOICE_AZ_HIGH_SCALE = 0.88f
        const val VOICE_AZ_DIRECTOR = 0.70f
        const val VOICE_ORBIT_SCALE = 0.97f
        const val VOICE_WIDE_SCALE = 0.95f
        const val WIDE_SOURCE_THRESHOLD = 0.70f
        const val WIDE_SIDE_FULL = 0.45f
        const val WIDE_SIDE_ZERO = 1.30f
        const val WIDE_SCALE_MIN = 0.22f
        const val SLEW_ORBIT = 0.055f
        const val SLEW_WIDE = 0.055f
        const val SLEW_AZIMUTH = 0.060f
        const val SLEW_AZIMUTH_HIGH = 0.060f
        const val SLEW_DISTANCE = 0.045f
        const val SLEW_ELEVATION = 0.040f
        const val SLEW_WIDTH = 0.060f
        const val SLEW_AIR = 0.050f
        const val SLEW_REFLECTIONS = 0.050f
        const val SLEW_REVERB_DB = 2.50f
        const val SLEW_SIDE_DB = 0.60f
        const val REVERB_OFF_DB = -60f
        const val REVERB_MIN_DB = -22f
        const val REVERB_MAX_DB = -6f
        const val SILENCE_HOP_DB = -68f
        const val SILENCE_HOLD_MS = 600L
        /** Gesture amplitudes (per mode) and blend time between two gestures. */
        const val DIRECTOR_GESTURE_AMP = 0.78f
        const val GESTURE_BLEND_MS = 350f
        const val PRIORITY_COOLDOWN_MS = 1800L
        const val GESTURE_MIN_MS = 3200L
        const val DIRECTOR_REVERB_MAX_DB = -11.0f
        const val CINE_REVERB_MAX_DB = -7.5f
        const val DREAM_REVERB_MAX_DB = -7.3f
        const val REVERB_FLOOR_DB = -18.0f
        fun reverbDbForDepth(depth: Float): Float =
            if (depth < 0.03f) REVERB_OFF_DB else (REVERB_MIN_DB + (REVERB_MAX_DB - REVERB_MIN_DB) * depth.coerceIn(0f, 1f))
        private const val TWO_PI = (2.0 * PI).toFloat()
    }

    /** Internal gesture grammar: each episode has a shape and a duration. */
    enum class GestureKindV029(val label: String) {
        HOLD("tenue"),
        SWEEP_LR("balayage gauche → droite"),
        SWEEP_RL("balayage droite → gauche"),
        ARC("arc"),
        CONVERGE("convergence"),
        DIVERGE("divergence"),
        DEPTH("voyage de profondeur"),
        ORIENTATION("changement d'orientation"),
        SPIRAL("spirale"),
        FIGURE8("huit"),
    }

    private class GestureOut(val body: Float, val high: Float, val dist: Float, val side: Float, val width: Float, val elev: Float)

    val focusEngine = FocusEngineV026()
    val bass = BassIntelligenceV026()
    val guardian = AudioQualityGuardianV029(sampleRate)
    val intelligence = MusicAnalysisEngineV029()

    private var guardTrim = 1f
    private var style: AtmosphereStyle? = null
    private var firstValidAtMs = -1L
    private var observedOnce = false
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
    private var revAfterSilence = false
    private val seedPhase = 0.37f

    // Gesture scheduler state.
    private var gKind = GestureKindV029.HOLD
    private var gStartMs = 0L
    private var gDurMs = 0L
    private var gNextMs = 0L
    private var gSeq = 0x2545F4914F6CDD1DL
    private var gEv = 1f
    private var gBodyPrev = 0f
    private var gHighPrev = 0f
    private var gDistPrev = 0f
    private var gSidePrev = 0f
    private var gWidthPrev = 0f
    private var gElevPrev = 0f
    private var gOutBody = 0f
    private var gOutHigh = 0f
    private var gOutDist = 0f
    private var gOutSide = 0f
    private var gOutWidth = 0f
    private var gOutElev = 0f
    private var lastPriorityMs = Long.MIN_VALUE / 4
    private var lastPriorityKind = GestureKindV029.HOLD
    private var lastSectionSeen = MusicSectionV029.UNKNOWN
    private var lastTransitionSeen = MusicTransitionV029.NONE

    // Output slew limiter (per tick).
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

    var lastDirective: SpatialDirectiveV029 = SpatialDirectiveV029()
        private set

    fun reset() {
        style = null; firstValidAtMs = -1L; observedOnce = false; lastMs = -1L; lastEventSerial = 0L
        dropAtMs = -1L; breakAtMs = -1L; resumeAtMs = -1L; phraseAtMs = -1L
        dreamPhase = 0f; perspPhase = 0f; cinePhase = 0f; cinePerspPhase = 0f; dirPhase = 0f; buildState = 0f; revAfterSilence = false
        swO = 0f; swW = 0f; saz = 0f; sazH = 0f; sdist = 0f; selev = 0f
        swidth = 0f; sair = 0f; srefl = 0f; srev = REVERB_OFF_DB; sside = 0f
        guardTrim = 1f
        resetGestures()
        lastSectionSeen = MusicSectionV029.UNKNOWN; lastTransitionSeen = MusicTransitionV029.NONE
        focusEngine.reset(); bass.reset(); guardian.reset(); intelligence.reset()
        lastDirective = SpatialDirectiveV029()
    }

    private fun resetGestures() {
        gKind = GestureKindV029.HOLD; gStartMs = 0L; gDurMs = 0L; gNextMs = 0L; gEv = 1f
        gBodyPrev = 0f; gHighPrev = 0f; gDistPrev = 0f; gSidePrev = 0f; gWidthPrev = 0f; gElevPrev = 0f
        gOutBody = 0f; gOutHigh = 0f; gOutDist = 0f; gOutSide = 0f; gOutWidth = 0f; gOutElev = 0f
        lastPriorityMs = Long.MIN_VALUE / 4; lastPriorityKind = GestureKindV029.HOLD
    }

    /** Stop / analysis unavailable: the stage stays active with a neutral (dry) request so the tail decays. */
    fun stop(nowMs: Long, st: AtmosphereStyle, reason: String): SpatialDirectiveV029 {
        reset()
        style = st
        val d = SpatialDirectiveV029(
            style = st, active = true, neutral = true, reason = reason, moment = SpatialMomentV026.CALM.name,
            timestampMs = nowMs,
        )
        lastDirective = d
        return d
    }

    // ------------------------------------------------------------------ gesture grammar

    private fun smooth01(x: Float): Float { val c = x.coerceIn(0f, 1f); return c * c * (3f - 2f * c) }

    private fun nextRand(): Float {
        gSeq = gSeq * 6364136223846793005L + 1442695040888963407L
        return ((gSeq ushr 33).toInt() and 0x7FFFFFFF) / 2147483647f
    }

    private fun chooseGesture(st: AtmosphereStyle, ms: MusicStateV029, nowMs: Long) {
        val kinds: Array<GestureKindV029>
        val weights: FloatArray
        var dMin = 4000f; var dMax = 9000f
        when (st) {
            AtmosphereStyle.DIRECTOR -> {
                kinds = arrayOf(GestureKindV029.HOLD, GestureKindV029.SWEEP_LR, GestureKindV029.SWEEP_RL, GestureKindV029.ARC, GestureKindV029.CONVERGE, GestureKindV029.DIVERGE)
                weights = floatArrayOf(0.16f, 0.24f, 0.24f, 0.16f, 0.12f, 0.08f)
                dMin = 6000f; dMax = 11000f
            }
            AtmosphereStyle.CINEMATIC -> {
                kinds = arrayOf(GestureKindV029.HOLD, GestureKindV029.SWEEP_LR, GestureKindV029.SWEEP_RL, GestureKindV029.ARC, GestureKindV029.CONVERGE, GestureKindV029.DIVERGE, GestureKindV029.ORIENTATION)
                weights = floatArrayOf(0.04f, 0.17f, 0.17f, 0.10f, 0.19f, 0.23f, 0.10f)
                dMin = 3500f; dMax = 7000f
            }
            else -> {
                if (ms.calm) {
                    kinds = arrayOf(GestureKindV029.ARC, GestureKindV029.DEPTH, GestureKindV029.SWEEP_LR, GestureKindV029.SPIRAL)
                    weights = floatArrayOf(0.35f, 0.30f, 0.15f, 0.20f)
                } else {
                    kinds = arrayOf(GestureKindV029.SWEEP_LR, GestureKindV029.SWEEP_RL, GestureKindV029.ARC, GestureKindV029.FIGURE8, GestureKindV029.SPIRAL, GestureKindV029.DEPTH, GestureKindV029.DIVERGE)
                    weights = floatArrayOf(0.09f, 0.09f, 0.16f, 0.23f, 0.19f, 0.16f, 0.08f)
                }
                dMin = 4000f; dMax = 9000f
            }
        }
        val r = nextRand(); val r2 = nextRand()
        var acc = 0f; var chosen = kinds[0]
        for (i in kinds.indices) { acc += weights[i]; if (r <= acc) { chosen = kinds[i]; break } }
        startGesture(chosen, nowMs, (dMin + r2 * (dMax - dMin)).toLong())
    }

    private fun startGesture(kind: GestureKindV029, nowMs: Long, durMs: Long) {
        // Carry the current output as the blend origin (no jump at a gesture boundary).
        gBodyPrev = gOutBody; gHighPrev = gOutHigh; gDistPrev = gOutDist; gSidePrev = gOutSide; gWidthPrev = gOutWidth; gElevPrev = gOutElev
        gKind = kind
        gStartMs = nowMs
        gDurMs = durMs.coerceAtLeast(GESTURE_MIN_MS)
        gNextMs = nowMs + gDurMs
        gEv = when (kind) {
            GestureKindV029.CONVERGE, GestureKindV029.ORIENTATION -> if (abs(gBodyPrev) > 0.05f) (if (gBodyPrev > 0f) 1f else -1f) else 1f
            GestureKindV029.DIVERGE -> if (nextRand() < 0.5f) -1f else 1f
            else -> 1f
        }
    }

    private fun shape(kind: GestureKindV029, p: Float, ev: Float): GestureOut {
        val s = sin(PI * p).toFloat()
        return when (kind) {
            GestureKindV029.HOLD -> GestureOut(0f, 0f, 0f, 0f, 0f, 0f)
            GestureKindV029.SWEEP_LR -> {
                val b = -cos(PI * p).toFloat()
                GestureOut(b, -cos(PI * (p * 0.94f + 0.06f)).toFloat(), 0f, 0f, 0f, 0f)
            }
            GestureKindV029.SWEEP_RL -> {
                val b = cos(PI * p).toFloat()
                GestureOut(b, cos(PI * (p * 0.94f + 0.06f)).toFloat(), 0f, 0f, 0f, 0f)
            }
            GestureKindV029.ARC -> GestureOut(s, -s, 0.06f * s, 0.5f * s, 0.05f * s, 0.04f * s)
            GestureKindV029.CONVERGE -> {
                val k = 1f - smooth01(p)
                GestureOut(ev * k, -ev * 0.85f * k, -0.16f * s, -1.4f * s, -0.12f * s, 0.05f * s)
            }
            GestureKindV029.DIVERGE -> {
                val k = smooth01(p)
                GestureOut(ev * k, -ev * 0.85f * k, 0.18f * s, 1.5f * s, 0.10f * s, -0.04f * s)
            }
            GestureKindV029.ORIENTATION -> {
                val k = ev * (1f - 2f * smooth01(p))
                GestureOut(k, k, 0f, 0f, 0f, 0f)
            }
            GestureKindV029.SPIRAL -> {
                val a = 0.55f + 0.45f * (1f - p)
                GestureOut(sin(3f * PI * p).toFloat() * a, -cos(3f * PI * p).toFloat() * a * 0.9f, 0.08f * sin(2f * PI * p).toFloat(), 0.4f * sin(2f * PI * p).toFloat(), 0.04f * sin(3f * PI * p).toFloat(), 0.08f * cos(3f * PI * p).toFloat() * (1f - p))
            }
            GestureKindV029.FIGURE8 -> GestureOut(sin(2f * PI * p).toFloat(), sin(4f * PI * p).toFloat() * 0.8f, 0.06f * sin(2f * PI * p + 0.5f).toFloat(), 0.3f * sin(4f * PI * p).toFloat(), 0.04f * sin(4f * PI * p).toFloat(), 0.07f * sin(2f * PI * p).toFloat())
            GestureKindV029.DEPTH -> GestureOut(0.35f * sin(2f * PI * p).toFloat(), -0.35f * sin(2f * PI * p).toFloat(), 0.22f * sin(2f * PI * p).toFloat(), 0.5f * (0.5f - 0.5f * cos(2f * PI * p).toFloat()), 0.06f * s, 0.08f * sin(2f * PI * p).toFloat())
        }
    }

    private fun updateGesture(st: AtmosphereStyle, ms: MusicStateV029, nowMs: Long, dtMs: Long) {
        val transChanged = ms.transition != lastTransitionSeen
        val sectionChanged = ms.section != lastSectionSeen && ms.section != MusicSectionV029.UNKNOWN && ms.sectionAgeMs <= dtMs + 120L
        lastSectionSeen = ms.section
        lastTransitionSeen = ms.transition
        // Priority gestures synchronized with musical transitions (cooldown 1.8 s, and never less
        // than 1.2 s after the current gesture started: a gesture is never cut short by a detection).
        if (ms.usable && !ms.silence && nowMs - lastPriorityMs >= PRIORITY_COOLDOWN_MS && nowMs - gStartMs >= 1200L) {
            val want: GestureKindV029? = when {
                (ms.transition == MusicTransitionV029.DROP && ms.transitionProbability >= 0.55f) || ms.section == MusicSectionV029.DROP ->
                    when (st) { AtmosphereStyle.CINEMATIC -> GestureKindV029.DIVERGE; AtmosphereStyle.DIRECTOR -> GestureKindV029.DIVERGE; else -> GestureKindV029.SPIRAL }
                ms.transition == MusicTransitionV029.BUILD_UP && ms.transitionProbability >= 0.45f ->
                    when (st) { AtmosphereStyle.CINEMATIC -> GestureKindV029.CONVERGE; AtmosphereStyle.DIRECTOR -> GestureKindV029.CONVERGE; else -> GestureKindV029.DEPTH }
                ms.transition == MusicTransitionV029.BREAK || ms.section == MusicSectionV029.BREAK ->
                    when (st) { AtmosphereStyle.CINEMATIC -> GestureKindV029.CONVERGE; AtmosphereStyle.DIRECTOR -> GestureKindV029.HOLD; else -> GestureKindV029.DEPTH }
                ms.transition == MusicTransitionV029.RELEASE ->
                    when (st) { AtmosphereStyle.CINEMATIC -> GestureKindV029.ORIENTATION; AtmosphereStyle.DIRECTOR -> GestureKindV029.DIVERGE; else -> GestureKindV029.ARC }
                (sectionChanged || transChanged) && ms.transition == MusicTransitionV029.NONE ->
                    when (st) { AtmosphereStyle.CINEMATIC -> GestureKindV029.ORIENTATION; AtmosphereStyle.DIRECTOR -> if (nextRand() < 0.5f) GestureKindV029.SWEEP_LR else GestureKindV029.SWEEP_RL; else -> GestureKindV029.FIGURE8 }
                else -> null
            }
            if (want != null) {
                val dur = when (st) {
                    AtmosphereStyle.DIRECTOR -> 3400L
                    AtmosphereStyle.CINEMATIC -> if (want == GestureKindV029.DIVERGE) 4200L else 3800L
                    else -> if (want == GestureKindV029.SPIRAL) 4600L else 4200L
                }
                startGesture(want, nowMs, dur)
                lastPriorityMs = nowMs; lastPriorityKind = want
            }
        }
        if (nowMs >= gNextMs) chooseGesture(st, ms, nowMs)
        val p = ((nowMs - gStartMs).toFloat() / max(1L, gDurMs)).coerceIn(0f, 1f)
        val raw = shape(gKind, p, gEv)
        val mix = smooth01((nowMs - gStartMs).toFloat() / GESTURE_BLEND_MS)
        gOutBody = gBodyPrev + (raw.body - gBodyPrev) * mix
        gOutHigh = gHighPrev + (raw.high - gHighPrev) * mix
        gOutDist = gDistPrev + (raw.dist - gDistPrev) * mix
        gOutSide = gSidePrev + (raw.side - gSidePrev) * mix
        gOutWidth = gWidthPrev + (raw.width - gWidthPrev) * mix
        gOutElev = gElevPrev + (raw.elev - gElevPrev) * mix
    }

    private fun gestureAmp(st: AtmosphereStyle, ms: MusicStateV029): Float {
        val base = if (st == AtmosphereStyle.DIRECTOR) DIRECTOR_GESTURE_AMP else 1f
        return if (ms.calm) base * 0.72f else base
    }

    // ------------------------------------------------------------------ main update

    @Suppress("LongMethod", "CyclomaticComplexMethod")
    fun update(
        snap: DetectorSnapshot,
        m: AnalysisMetrics,
        ctx: MusicalContextV024,
        voiceAnchor: Boolean,
        section: String,
        st: AtmosphereStyle,
        telemetry: StageTelemetryV029?,
        nowMs: Long,
    ): SpatialDirectiveV029 {
        if (style != st) {
            val keepFirst = firstValidAtMs
            val keepObserved = observedOnce
            val keepSerial = lastEventSerial
            reset()
            firstValidAtMs = keepFirst
            observedOnce = keepObserved
            lastEventSerial = keepSerial
            style = st
        }
        val dtMs = if (lastMs >= 0L && nowMs > lastMs) min(nowMs - lastMs, 250L) else 0L
        lastMs = nowMs

        // v0.29 musical intelligence (Level A) and existing focus / bass / guardian engines.
        val ms = intelligence.update(m, snap, ctx, voiceAnchor, section, nowMs)
        val focus = focusEngine.update(m, ctx, voiceAnchor, nowMs)
        val ba = bass.update(m, ctx, nowMs)
        val rep = guardian.evaluate(telemetry, nowMs)
        val silence = ms.silence
        val valid = ms.usable

        // events -> envelopes (every reaction is caused by music)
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

        val energy = ms.energy
        if (valid && firstValidAtMs < 0L) firstValidAtMs = nowMs
        if (valid) observedOnce = true
        val obsRamp = if (observedOnce && firstValidAtMs >= 0L) 0.55f + 0.45f * ((nowMs - firstValidAtMs).toFloat() / OBSERVATION_MS).coerceIn(0f, 1f) else 1f

        // -------- musical moment from the probabilistic state
        var moment = SpatialMomentV026.UNKNOWN
        var momConf = ms.sectionProbability.coerceIn(0.35f, 0.95f)
        when {
            !valid -> { moment = SpatialMomentV026.CALM; momConf = 0.50f }
            ms.section == MusicSectionV029.BREAK || snap.inBreak -> { moment = SpatialMomentV026.BREAK; momConf = max(0.55f, momConf) }
            ms.section == MusicSectionV029.DROP || ms.transition == MusicTransitionV029.DROP || dropEnv > 0.50f -> {
                moment = SpatialMomentV026.DROP; momConf = max(0.65f, max(ms.sectionProbability, ms.transitionProbability))
            }
            ms.section == MusicSectionV029.BUILD || ms.section == MusicSectionV029.PRECHORUS || ms.transition == MusicTransitionV029.BUILD_UP || snap.rising || buildState > 0.30f -> {
                moment = SpatialMomentV026.BUILD; momConf = max(0.55f, momConf)
            }
            ms.section == MusicSectionV029.INTRO -> { moment = SpatialMomentV026.INTRO; momConf = max(0.50f, momConf) }
            ms.section == MusicSectionV029.CHORUS || ms.section == MusicSectionV029.CLIMAX -> { moment = SpatialMomentV026.CHORUS; momConf = max(0.55f, momConf) }
            ms.section == MusicSectionV029.VERSE || ms.section == MusicSectionV029.VOCAL -> { moment = SpatialMomentV026.VERSE; momConf = max(0.50f, momConf) }
            ms.section == MusicSectionV029.INSTRUMENTAL || ms.section == MusicSectionV029.BRIDGE || ms.section == MusicSectionV029.OUTRO -> { moment = SpatialMomentV026.INSTRUMENTAL; momConf = max(0.50f, momConf) }
            ms.calm -> { moment = SpatialMomentV026.CALM; momConf = max(0.50f, momConf) }
            ms.transition == MusicTransitionV029.RELEASE || resumeEnv > 0.50f -> { moment = SpatialMomentV026.RESUME; momConf = 0.60f }
            phraseEnv > 0.40f -> { moment = SpatialMomentV026.PHRASE_END; momConf = 0.58f }
            energy >= 0.42f -> { moment = SpatialMomentV026.CHORUS; momConf = max(0.50f, momConf) }
            else -> { moment = SpatialMomentV026.CALM; momConf = 0.55f }
        }

        val voiceProtect = ctx.voice || voiceAnchor || m.voiceScore >= 0.62f
        val instrumental = !voiceProtect
        // Gate with a floor: it can lower the spatial amount but NEVER neutralise the stage.
        val gate = (0.50f + 0.50f * ((momConf - 0.30f) / 0.45f).coerceIn(0f, 1f)) * obsRamp
        val wideSource = m.sideMidRatio >= WIDE_SOURCE_THRESHOLD
        val wideScale = ((WIDE_SIDE_ZERO - m.sideMidRatio) / (WIDE_SIDE_ZERO - WIDE_SIDE_FULL)).coerceIn(WIDE_SCALE_MIN, 1f)
        val orbitAtten = 0.72f + 0.28f * wideScale
        val wideAtten = 0.55f + 0.45f * wideScale

        if (silence) {
            swO = 0f; swW = 0f; saz = 0f; sazH = 0f; sdist = 0f; selev = 0f; swidth = 0f; sair = 0f; srefl = 0f; srev = REVERB_OFF_DB; sside = 0f
            revAfterSilence = true
            lastSectionSeen = ms.section; lastTransitionSeen = ms.transition
            val d = SpatialDirectiveV029(
                style = st, active = true, neutral = true, protectVoice = voiceProtect,
                sectionV029 = ms.section.name, sectionProbability = ms.sectionProbability,
                musicState = ms.reason, gesture = "tenue",
                focusElement = focus.primary, focusLevel = focus.level, focusConfidence = focus.confidence,
                focusReason = focus.reason, bassReason = ba.reason, bassHeavy = ba.heavy,
                moment = moment.name, momentConfidence = momConf, section = section,
                event = if (snap.event == StageEvent.NONE) StageEvent.SILENCE else snap.event,
                eventConfidence = snap.eventConfidence, movement = "Aucun mouvement (silence / pause) — la queue de réverbération décroît naturellement",
                reason = "Silence réel ou pause (600 ms sous −68 dBFS) : la musique reste telle quelle, la réverbération existante finit sa décroissance",
                profile = ctx.profile.label, profileConfidence = ctx.confidence,
                guardianChecks = rep.checks, truePeakDb = rep.truePeakDb, timestampMs = nowMs,
            )
            lastDirective = d
            return d
        }

        // -------- motion phases (idle secondary motion, advanced by musical activity)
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

        // v0.29 gesture scheduler (one shared grammar, mode-specific weights and amplitude).
        updateGesture(st, ms, nowMs, dtMs)
        val gAmp = gestureAmp(st, ms)
        val gb = gOutBody * gAmp
        val gh = gOutHigh * gAmp
        val gd = gOutDist * gAmp
        val gs = gOutSide * gAmp
        val gw = gOutWidth * gAmp
        val ge = gOutElev * gAmp
        val gestureLabel = gKind.label

        // -------- strategy per identity: base amounts (v0.28) + v0.29 gesture trajectory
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
                        movement = "Image naturelle · voix présente, scène large et profonde autour d'elle"
                    }
                    chorusLike && !wideSource -> {
                        orbit = 0.60f; wide = 0.40f; dist = 0.38f; width = 1.0f; air = 0.66f; refl = 0.72f; depth = 0.72f
                        movement = "Ouverture naturelle (refrain / passage fort) · scène large et profonde"
                    }
                    moment == SpatialMomentV026.INSTRUMENTAL -> {
                        orbit = 0.58f; wide = 0.40f; dist = 0.36f; width = 0.96f; air = 0.62f; refl = 0.68f; depth = 0.64f
                        movement = "Largeur et profondeur adaptées (passage instrumental)"
                    }
                    else -> {
                        orbit = 0.56f; wide = 0.42f; dist = 0.33f; width = 0.92f; air = 0.58f; refl = 0.64f; depth = 0.56f
                        movement = "Image naturelle · scène large et profonde"
                    }
                }
                if (ctx.dense && wideSource) { orbit = min(orbit, 0.54f); wide = min(wide, 0.42f) }
                orbit *= orbitAtten; wide *= wideAtten
                val vBody = if (voiceProtect) VOICE_AZ_DIRECTOR else 1f
                // Idle breathing (0.060 Hz, 30 %) + gesture (70 %).
                az = (0.22f * ds * (0.75f + 0.25f * wideScale) * vBody) * 0.30f + DIRECTOR_MAX_AZ_BODY * gb * vBody
                azH = (0.42f * ds2 * (0.75f + 0.25f * wideScale)) * 0.30f + DIRECTOR_MAX_AZ_HIGH * gh
                dist = dist + 0.05f * ds2 + gd
                elev = 0.04f * ds + ge
                sideDb = 2.8f + gs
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
                        movement = "Ouverture (refrain) · grande bascule latérale lente · respiration de profondeur"
                    }
                    SpatialMomentV026.INSTRUMENTAL -> {
                        orbit = 0.64f; wide = 0.36f; dist = 0.54f + 0.10f * breathS; elev = 0.10f * breathS
                        width = 0.94f; air = 0.66f; refl = 0.70f; depth = 0.82f
                        azBodyMax = 0.68f; azHighMax = 0.92f
                        movement = "Scène large et profonde (passage instrumental) · bascule latérale lente"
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
                        movement = "Retour progressif (reprise) · la perspective se réinstalle"
                    }
                    SpatialMomentV026.PHRASE_END -> {
                        orbit = 0.58f; wide = 0.36f; dist = 0.46f; elev = 0.05f; width = 0.84f; air = 0.58f; refl = 0.62f; depth = 0.66f
                        azBodyMax = 0.36f; azHighMax = 0.58f
                        movement = "Transition douce (fin de phrase)"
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
                        movement = "Ouverture mesurée · la scène s'installe"
                    }
                    else -> {
                        orbit = 0.56f; wide = 0.38f; dist = 0.42f; elev = 0.04f; width = 0.80f; air = 0.50f; refl = 0.56f; depth = 0.56f
                        azBodyMax = 0.34f; azHighMax = 0.52f
                    }
                }
                val vBody = if (voiceProtect) VOICE_AZ_BODY_SCALE else 1f
                val vHigh = if (voiceProtect) VOICE_AZ_HIGH_SCALE else 1f
                if (voiceProtect) { orbit *= 0.92f; wide *= 0.94f }
                orbit *= orbitAtten; wide *= wideAtten
                val perspAtten = 0.80f + 0.20f * wideScale
                // Idle sway (0.068 Hz, 30 %) + gesture (70 %).
                az = (azBodyMax * cs * perspAtten * vBody) * 0.30f + azBodyMax * gb * vBody
                azH = ((azHighMax * cs + 0.12f * sin(TWO_PI * 2.0f * (cinePhase - floor(cinePhase)))) * perspAtten) * 0.30f + azHighMax * gh * vHigh
                dist = dist + gd
                elev = elev + ge
                sideDb = 4.2f + gs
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
                    else -> movement = "Orbite binaurale du morceau (gauche ↔ droite) · Focus Rotation"
                }
                if (voiceProtect) { orbit *= VOICE_ORBIT_SCALE; wide *= VOICE_WIDE_SCALE }
                orbit *= orbitAtten; wide *= wideAtten
                azMax *= (0.80f + 0.20f * wideScale)
                val vBody = if (voiceProtect) VOICE_AZ_BODY_SCALE else 1f
                val vHigh = if (voiceProtect) VOICE_AZ_HIGH_SCALE else 1f
                // Idle organic paths (30 %) + gesture (70 %): two independent bands (Focus Rotation).
                az = (azMax * (0.72f * s1 + 0.28f * s2) * vBody) * 0.30f + azMax * gb * vBody
                azH = (azMax * (0.58f * s3 + 0.42f * s2) * vHigh) * 0.30f + azMax * gh * vHigh
                dist = dist * (0.88f + 0.08f * s2 + 0.04f * cos(TWO_PI * u + 0.6f)) + gd
                elev = 0.16f * s3 + ge
                width = width * (0.90f + 0.10f * s3) + gw
                air = air * (0.86f - 0.14f * s2)
                refl = refl * (0.86f + 0.14f * s1)
                depth = (depth + 0.05f * s2).coerceIn(0f, 1f)
                sideDb = 4.6f + gs
            }
        }
        dist = (dist + 0f).coerceIn(0.05f, 0.90f)
        width = (width + if (st == AtmosphereStyle.DIRECTOR || st == AtmosphereStyle.CINEMATIC) gw else 0f).coerceIn(0f, 1f)
        elev = (elev + if (st == AtmosphereStyle.DREAMSCAPE) 0f else 0f).coerceIn(-0.30f, 0.30f)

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

        // -------- v0.29 guardian: smooth bounded trim, NEVER a neutral fallback
        var neutral = false
        guardTrim += (rep.trimTarget.coerceIn(0f, 1f) - guardTrim) * 0.25f
        if (guardTrim < 0.45f) guardTrim = 0.45f
        if (guardTrim < 0.999f) {
            orbit *= guardTrim; wide *= (0.5f + 0.5f * guardTrim)
            az *= (0.4f + 0.6f * guardTrim); azH *= (0.4f + 0.6f * guardTrim)
            sideDb *= guardTrim
        }
        if (rep.flags and AudioQualityGuardianV029.FLAG_BASS != 0) bassGain = 0f
        if (rep.emergency) {
            neutral = true
            orbit = 0f; wide = 0f; az = 0f; azH = 0f; bassGain = 0f; sideDb = 0f
        }

        // -------- request shaping (slew-limited per tick)
        var revDb = if (neutral || rep.emergency) REVERB_OFF_DB else reverbDbForDepth(depthEff)
        if (st == AtmosphereStyle.DIRECTOR && revDb > REVERB_OFF_DB + 1f) revDb = min(revDb, DIRECTOR_REVERB_MAX_DB)
        if (neutral) {
            swO = 0f; swW = 0f; saz = 0f; sazH = 0f; sdist = 0f; selev = 0f
            swidth = 0f; sair = 0f; srefl = 0f; srev = REVERB_OFF_DB; sside = 0f
            orbit = 0f; wide = 0f; az = 0f; azH = 0f; elev = 0f; revDb = REVERB_OFF_DB; sideDb = 0f
        } else {
            swO = sway(swO, orbit, SLEW_ORBIT); swW = sway(swW, wide, SLEW_WIDE)
            saz = sway(saz, az, SLEW_AZIMUTH); sazH = sway(sazH, azH, SLEW_AZIMUTH_HIGH)
            sdist = sway(sdist, dist, SLEW_DISTANCE); selev = sway(selev, elev, SLEW_ELEVATION)
            swidth = sway(swidth, width, SLEW_WIDTH); sair = sway(sair, air, SLEW_AIR); srefl = sway(srefl, refl, SLEW_REFLECTIONS)
            srev = if (revAfterSilence) revDb else sway(srev, revDb, SLEW_REVERB_DB)
            sside = sway(sside, sideDb, SLEW_SIDE_DB)
            revAfterSilence = false
            orbit = swO; wide = swW; az = saz; azH = sazH; dist = sdist; elev = selev
            width = swidth; air = sair; refl = srefl; revDb = srev; sideDb = sside
            if (depthEff < 0.03f && revDb < -55f) revDb = REVERB_OFF_DB
        }
        val gProgress = ((nowMs - gStartMs).toFloat() / max(1L, gDurMs)).coerceIn(0f, 1f)
        val reason = when {
            neutral && rep.emergency -> rep.reason
            st == AtmosphereStyle.DIRECTOR -> "DIRECTOR · $movement · geste : $gestureLabel · section %s (%.0f %%) · orbite %.2f · largeur %.2f · distance %.2f · réverb %.1f dB · azimut %+.2f/%+.2f · side %+.1f dB · %s".format(
                ms.section.label, ms.sectionProbability * 100f, orbit, wide, dist, revDb, az, azH, sideDb, if (voiceProtect) "balancement de la voix modéré" else "image naturelle",
            )
            st == AtmosphereStyle.CINEMATIC -> "CINEMATIC · $movement · geste : $gestureLabel · section %s (%.0f %%) · orbite %.2f · largeur %.2f · distance %.2f · élévation %+.2f · azimut %+.2f/%+.2f · side %+.1f dB · réverb %.1f dB".format(
                ms.section.label, ms.sectionProbability * 100f, orbit, wide, dist, elev, az, azH, sideDb, revDb,
            )
            else -> "DREAMSCAPE · $movement · geste : $gestureLabel · section %s (%.0f %%) · azimut %+.2f (corps/voix) / %+.2f (aigu) · orbite %.2f · largeur %.2f · distance %.2f · élévation %+.2f · side %+.1f dB · réverb %.1f dB".format(
                ms.section.label, ms.sectionProbability * 100f, az, azH, orbit, wide, dist, elev, sideDb, revDb,
            )
        }
        val dOut = SpatialDirectiveV029(
            style = st, active = true, orbitMix = orbit, wideMix = wide, azimuth = az, azimuthHigh = azH,
            distance = dist, elevation = elev, width = width, air = air, reflections = refl,
            reverbDb = revDb, bassTrimDb = bassGain, sideBoostDb = sideDb, protectVoice = voiceProtect,
            components = SpatialDirectiveV029.COMPONENT_ALL, neutral = neutral, guardianVeto = rep.emergency,
            guardianFlags = rep.flags, rawOrbitMix = rawOrbit, rawWideMix = rawWide, rawAzimuth = rawAz,
            rawAzimuthHigh = rawAzH, trimFactor = guardTrim, ceilingLimited = ceilingLimited,
            sectionV029 = ms.section.name, sectionProbability = ms.sectionProbability,
            transitionV029 = ms.transition.name, transitionProbability = ms.transitionProbability,
            density = ms.density, gesture = gestureLabel, gestureProgress = gProgress, musicState = ms.reason,
            focusElement = focus.primary, focusLevel = focus.level, focusConfidence = focus.confidence,
            focusReason = focus.reason, bassReason = bassReason, bassHeavy = ba.heavy,
            moment = moment.name, momentConfidence = momConf, section = section,
            event = handledEvent ?: if (snap.event != StageEvent.NONE) snap.event else StageEvent.NONE,
            eventConfidence = snap.eventConfidence,
            movement = if (neutral) "Aucun mouvement (neutre d'urgence)" else "$gestureLabel · $movement",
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
 * v0.29 — control-thread system: event detector (v0.23, reused), profile analyzer (v0.24, reused),
 * v0.29 musical analysis engine and spatial director. It never produces a sound, only a
 * [SpatialDirectiveV029].
 */
class SmartSpatialSystemV029(private val sampleRate: Int = 48000) {
    val detector = MusicEventDetectorV023()
    val analyzer = MusicProfileAnalyzerV024()
    val director = SmartSpatialDirectorV029(sampleRate)
    val intelligence: MusicAnalysisEngineV029 get() = director.intelligence
    var lastSnapshot: DetectorSnapshot? = null
        private set
    var lastContext: MusicalContextV024 = MusicalContextV024()
        private set
    var lastDirective: SpatialDirectiveV029 = SpatialDirectiveV029()
        private set
    private var wasActive = false

    fun reset() {
        detector.reset(); analyzer.reset(); director.reset()
        lastSnapshot = null; lastContext = MusicalContextV024(); lastDirective = SpatialDirectiveV029()
        wasActive = false
    }

    /** Analysis unavailable / disabled: neutral request, the stage stays active so the tail decays. */
    fun stop(nowMs: Long, style: AtmosphereStyle, reason: String): SpatialDirectiveV029 {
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
        telemetry: StageTelemetryV029?,
        nowMs: Long,
    ): SpatialDirectiveV029 {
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
