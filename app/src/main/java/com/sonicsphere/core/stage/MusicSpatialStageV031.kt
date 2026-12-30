package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.dsp.Biquad
import com.sonicsphere.core.dsp.DspMath
import com.sonicsphere.core.dsp.FilterType
import com.sonicsphere.core.dsp.ReverbUnit
import com.sonicsphere.core.spatial.ImmersiveUnit
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * v0.30 — Spatial Restoration stage (audio thread: no allocation, no lock, no I/O).
 *
 * Same spatial engine as [MusicSpatialStageV028] (LR4 180 Hz bass split, HP4 1.4 kHz high split,
 * power mix, rest auto-level, exact RMS rider, side-boost stage, bass cut only) with the stability
 * defects found by the v0.29 audit fixed (docs/AUDIT_V029.md, docs/AUDIO_STABILITY_V029.md):
 *
 *  1. NO hard clamp and NO whole-mix peak trim inside the stage. v0.28 clamped the output at ±1.0
 *     and, when the bass alone was hot (lowPeak >= 0.978), skipped its own hard ceiling: on hot
 *     bass-heavy masters every kick either crushed the spatial (voice) layer down to 0.30 (-10.5 dB,
 *     6 ms attack) or hard-clipped the sum → crackles + voice/bass alternation. The stage now
 *     sends a clean float mix; EngineCore's mandatory look-ahead limiter (ceiling 0.97) handles
 *     peaks transparently. No sample of the stage output is ever clamped.
 *  2. One slow level control per layer: rest auto-level to the scene RMS (0.3..3.0, τ 120 ms) and
 *     the exact RMS rider, tightened to 0.80..1.30 with τ 0.40 s (v0.28: 0.65..1.45, τ 0.25 s,
 *     fighting the peak guard). The audio-thread peak-excess guard (`guardScale`, -0.05/block)
 *     is removed: it modulated the whole scene at block rate.
 *  3. Reverb tail preservation: the wet gain follows the requested room level upward in 150 ms,
 *     but when the room is switched off while the input is silent (pause, real silence) the wet
 *     gain is HELD and the existing tail decays naturally inside [ReverbUnit]; it is reset only
 *     once the tail has fallen below -94 dBFS. v0.28 muted the tail in ~150 ms (probe: -61.7 dB
 *     instead of -37.0 dB 0.3 s after stop).
 *  4. No neutral early-return while the directive is active: the stage always renders
 *     `low + g·rest`, so entering / leaving a neutral request (silence, pause) is a continuous
 *     gain ramp, never a switch between two processing paths. Exact bit-for-bit passthrough is
 *     kept only when the directive is null / inactive (SMART off, stop).
 *  5. Reverb room parameters are applied when the room starts from silence, never in the middle
 *     of an active tail (no pre-delay pointer jump).
 */
class MusicSpatialStageV031(private val sampleRate: Int, private val maxFrames: Int = 2048) {
    companion object {
        const val SNAP_SIZE = 256
        const val BASS_SPLIT_HZ = 180f
        const val HIGH_SPLIT_HZ = 1400f
        const val AZ_TO_RAD = 1.5707964f
        const val STEREO_KEEP_MID = 0.70f
        const val STEREO_KEEP_HIGH = 0.68f
        /** Third high-band "air" spatial unit (counter-phase envelope, v0.30): wider and stronger HRTF. */
        const val STEREO_KEEP_AIR = 0.82f
        const val HRTF_MID = 1.00f
        const val HRTF_HIGH = 1.00f
        const val HRTF_AIR = 0.96f
        const val ITD_MAX_MS = 0.65f
        const val REVERB_UNIT_DIRECTOR_DB = 0.9f
        const val REVERB_UNIT_CINE_DB = 2.6f
        const val REVERB_UNIT_DREAM_DB = 2.9f
        const val REVERB_MIN_DB = -60f
        const val REVERB_MAX_DB = -6f
        /** Spatial-layer peak trim: the bass-free layer peaks are kept under this level (linear). */
        /** v0.30: the spatial-layer peak guard is slow and gentle (no fast voice/bass pumping). */
        const val REST_PEAK_CEIL = 0.86f
        const val REST_TRIM_FLOOR = 0.55f
        const val REST_TRIM_ATTACK_S = 0.020f
        const val REST_TRIM_RELEASE_S = 0.500f
        const val BASS_MEASURE_HZ = 100f
        const val PARAM_TAU_S = 0.090f
        const val RMS_TAU_S = 0.500f
        /** Slow RMS rider bounds (v0.30): −1.3 / +1.6 dB, τ 0.50 s — a level trim, not a pumper. */
        const val RMS_MIN_GAIN = 0.86f
        const val RMS_MAX_GAIN = 1.05f
        const val RMS_DELTA_TAU_S = 0.400f
        const val STAT_TAU_S = 0.350f
        const val DRIFT_TAU_S = 1.500f
        const val DRIFT_AZ_WINDOW = 0.12f
        const val SIDE_BOOST_MAX_DB = 9.0f
        const val MAKEUP_MIN = 0.70f
        const val MAKEUP_MAX = 1.10f
        const val MAKEUP_TAU_S = 0.800f
        /** Long-term (1.5 s) RMS memory for the spatial layer auto-level: ignores kick-rate energy. */
        const val MAKEUP_SLOW_TAU_S = 1.500f
        /** Reverb wet gain: rise 150 ms; fall 1.0 s when the room is turned off while music plays. */
        const val REV_RISE_TAU_S = 0.150f
        const val REV_FALL_TAU_S = 1.000f
        /** Wet gain below this is considered silent (-80 dB). */
        const val REV_TAIL_FLOOR = 1e-4f
        /** Input block RMS under which a reverb-off request holds the wet gain (natural tail decay). */
        const val SILENCE_SEND_RMS = 5e-4f
        /** Dry reverb output RMS under which the room state may be reset (about -94 dBFS). */
        const val REV_RESET_RMS = 2e-5f
        /** A room that has been off and is silent for 400 ms releases its state (after the 1 s fade). */
        const val REV_OFF_RELEASE_BLOCKS = 12

        // ---- v0.31 voice-first / saturation guard
        /** Pre-limiter headroom target: 0.94 FS leaves 0.03 FS below the engine limiter ceiling. */
        const val STAGE_HEADROOM = 1.03f
        /** Spatial wet layer is the first variable ducked when the mix headroom shrinks; it can
         * be fully muted in an extreme peak so the dry voice core is never the first target. */
        const val SPACE_TRIM_FLOOR = 0.5f
        const val SPACE_TRIM_ATTACK_S = 0.004f
        const val SPACE_TRIM_RELEASE_S = 0.120f
        /** Last-resort trim of the bass-free layer (voice core included) once the wet is at 0:
         * bounded to -3.1 dB, fast attack, slow release, only on peaks above 0.94 FS. */
        const val CORE_GUARD_FLOOR = 1.0f
        const val CORE_GUARD_ATTACK_S = 0.004f
        const val CORE_GUARD_RELEASE_S = 0.150f
        /** Bass transient tamer: only peaks above 0.80 FS, floor 0.78 (-2.2 dB), slow release. */
        const val BASS_TAMER_CEIL = 0.88f
        const val BASS_TAMER_FLOOR = 0.80f
        const val BASS_TAMER_ATTACK_S = 0.0025f
        const val BASS_TAMER_RELEASE_S = 0.120f
    }

    // LR4 180 Hz crossover: scene = HP (2 biquads), low = LP (2 biquads), flat magnitude sum.
    private val bassHp1L = Biquad(); private val bassHp2L = Biquad()
    private val bassHp1R = Biquad(); private val bassHp2R = Biquad()
    private val bassLpL = Biquad(); private val bassLpR = Biquad()
    private val bassLo1L = Biquad(); private val bassLo2L = Biquad()
    private val bassLo1R = Biquad(); private val bassLo2R = Biquad()
    private val outBassLpL = Biquad(); private val outBassLpR = Biquad()
    private val highHp1L = Biquad(); private val highHp2L = Biquad()
    private val highHp1R = Biquad(); private val highHp2R = Biquad()
    private val bodyHpL = Biquad(); private val bodyHpR = Biquad()
    private val bodyLpL = Biquad(); private val bodyLpR = Biquad()
    private val inBodyHpL = Biquad(); private val inBodyHpR = Biquad()
    private val inBodyLpL = Biquad(); private val inBodyLpR = Biquad()

    private val orbitMid = BinauralExpansionUnitV031(sampleRate)
    private val orbitHigh = BinauralExpansionUnitV031(sampleRate)
    private val orbitAir = BinauralExpansionUnitV031(sampleRate)
    private val wide = ImmersiveUnit(sampleRate)
    private val reverb = ReverbUnit(sampleRate, maxFrames)

    private val sceneL = FloatArray(maxFrames); private val sceneR = FloatArray(maxFrames)
    private val lowOutL = FloatArray(maxFrames); private val lowOutR = FloatArray(maxFrames)
    private val midBandsL = FloatArray(maxFrames); private val midBandsR = FloatArray(maxFrames)
    private val highL = FloatArray(maxFrames); private val highR = FloatArray(maxFrames)
    private val orbML = FloatArray(maxFrames); private val orbMR = FloatArray(maxFrames)
    private val orbHL = FloatArray(maxFrames); private val orbHR = FloatArray(maxFrames)
    private val orbAL = FloatArray(maxFrames); private val orbAR = FloatArray(maxFrames)
    private val wideL = FloatArray(maxFrames); private val wideR = FloatArray(maxFrames)
    private val wetL = FloatArray(maxFrames); private val wetR = FloatArray(maxFrames)
    private val dryRestL = FloatArray(maxFrames); private val dryRestR = FloatArray(maxFrames)
    private val wetRestL = FloatArray(maxFrames); private val wetRestR = FloatArray(maxFrames)

    // Smoothed parameters really applied (reported by telemetry).
    private var curOrbitMix = 0f
    private var curWideMix = 0f
    private var curAirMix = 0f
    private var curAz = 0f
    private var curAzHigh = 0f
    private var curAzAir = 0f
    private var curDist = 0f
    private var curElev = 0f
    private var curWidth = 0f
    private var curAir = 0f
    private var curRefl = 0f
    private var curRevDb = REVERB_MIN_DB
    private var curBassDb = 0f
    private var curSideDb = 0f
    private var curStyle = AtmosphereStyle.DIRECTOR

    // Audio-thread state.
    private var rmsGain = 1f
    private var driftDb = 0f
    private var rmsDeltaSmoothDb = 0f
    private var bassDeltaSmoothDb = 0f
    private var bodyDeltaSmoothDb = 0f
    private var restMakeup = 1f
    private var restTrim = 1f
    private var spaceTrim = 1f
    private var coreGuard = 1f
    private var lowGuardGain = 1f
    private var wetGuardActiveBlocks = 0L
    private var wetGuardMaxReductionDb = 0f
    private var bassGuardActiveBlocks = 0L
    private var bassGuardMaxReductionDb = 0f
    private var sceneSlow2 = 0.0
    private var restSlow2 = 0.0
    private var inRmsEnv = 0f
    private var prevInL = 0f
    private var prevInR = 0f
    private var wasActive = false

    // Reverb wet gain / tail state.
    private var revWetGain = 0f
    private var revTailHeld = false
    private var revOffBlocks = 0
    private var reverbParamsValid = false
    private var reverbParamsStyle = AtmosphereStyle.DIRECTOR

    // Telemetry (volatile, read by the control thread).
    @Volatile private var activeFlag = false
    @Volatile private var blocks = 0L
    @Volatile private var peakOverUnityBlocks = 0L
    @Volatile private var neutralBlocks = 0L
    @Volatile private var inputClipping = false
    @Volatile private var tOrbitMix = 0f
    @Volatile private var tWideMix = 0f
    @Volatile private var tAirMix = 0f
    @Volatile private var tDryGain = 1f
    @Volatile private var tAz = 0f
    @Volatile private var tAzHigh = 0f
    @Volatile private var tAzAir = 0f
    @Volatile private var tDist = 0f
    @Volatile private var tElev = 0f
    @Volatile private var tWidth = 0f
    @Volatile private var tAir = 0f
    @Volatile private var tRefl = 0f
    @Volatile private var tBassDb = 0f
    @Volatile private var tSideDb = 0f
    @Volatile private var tReverbDb = REVERB_MIN_DB
    @Volatile private var tRevWetDb = -120f
    @Volatile private var tRevHeld = false
    @Volatile private var tMakeup = 1f
    @Volatile private var tInPeak = 0f
    @Volatile private var tOutPeak = 0f
    @Volatile private var tInRms = 0f
    @Volatile private var tOutRms = 0f
    @Volatile private var tSidePct = 0f
    @Volatile private var tBalanceDb = 0f
    @Volatile private var tCorrelation = 1f
    @Volatile private var tInSidePct = 0f
    @Volatile private var tInCorrelation = 1f
    @Volatile private var tRmsDeltaDb = 0f
    @Volatile private var tBassDeltaDb = 0f
    @Volatile private var tBodyDeltaDb = 0f
    @Volatile private var tDriftDb = 0f
    @Volatile private var tRmsGain = 1f
    @Volatile private var tItdUs = 0f
    @Volatile private var tItdHighUs = 0f
    @Volatile private var tItdAirUs = 0f
    @Volatile private var tReverbActive = false
    @Volatile private var tInJump = 0f
    @Volatile private var tWetGuardDb = 0f
    @Volatile private var tCoreGuardGain = 1f
    @Volatile private var tBassGuardGain = 1f
    @Volatile private var tPreLimiterPeak = 0f
    @Volatile private var tEstimatedPeak = 0f
    private var stOutTot = 0.0; private var stOutSide2 = 0.0; private var stOutL2 = 0.0; private var stOutR2 = 0.0; private var stOutLR = 0.0
    private var stInSide2 = 0.0; private var stInL2 = 0.0; private var stInR2 = 0.0; private var stInLR = 0.0
    private val snapL = FloatArray(SNAP_SIZE)
    private val snapR = FloatArray(SNAP_SIZE)
    @Volatile private var snapCount = 0

    init {
        bassHp1L.set(FilterType.HIGHPASS, sampleRate, BASS_SPLIT_HZ); bassHp2L.set(FilterType.HIGHPASS, sampleRate, BASS_SPLIT_HZ)
        bassHp1R.set(FilterType.HIGHPASS, sampleRate, BASS_SPLIT_HZ); bassHp2R.set(FilterType.HIGHPASS, sampleRate, BASS_SPLIT_HZ)
        bassLpL.set(FilterType.LOWPASS, sampleRate, BASS_MEASURE_HZ); bassLpR.set(FilterType.LOWPASS, sampleRate, BASS_MEASURE_HZ)
        bassLo1L.set(FilterType.LOWPASS, sampleRate, BASS_SPLIT_HZ); bassLo2L.set(FilterType.LOWPASS, sampleRate, BASS_SPLIT_HZ)
        bassLo1R.set(FilterType.LOWPASS, sampleRate, BASS_SPLIT_HZ); bassLo2R.set(FilterType.LOWPASS, sampleRate, BASS_SPLIT_HZ)
        highHp1L.set(FilterType.HIGHPASS, sampleRate, HIGH_SPLIT_HZ); highHp2L.set(FilterType.HIGHPASS, sampleRate, HIGH_SPLIT_HZ)
        highHp1R.set(FilterType.HIGHPASS, sampleRate, HIGH_SPLIT_HZ); highHp2R.set(FilterType.HIGHPASS, sampleRate, HIGH_SPLIT_HZ)
        bodyHpL.set(FilterType.HIGHPASS, sampleRate, BASS_SPLIT_HZ); bodyHpR.set(FilterType.HIGHPASS, sampleRate, BASS_SPLIT_HZ)
        bodyLpL.set(FilterType.LOWPASS, sampleRate, HIGH_SPLIT_HZ); bodyLpR.set(FilterType.LOWPASS, sampleRate, HIGH_SPLIT_HZ)
        outBassLpL.set(FilterType.LOWPASS, sampleRate, BASS_MEASURE_HZ); outBassLpR.set(FilterType.LOWPASS, sampleRate, BASS_MEASURE_HZ)
        inBodyHpL.set(FilterType.HIGHPASS, sampleRate, BASS_SPLIT_HZ); inBodyHpR.set(FilterType.HIGHPASS, sampleRate, BASS_SPLIT_HZ)
        inBodyLpL.set(FilterType.LOWPASS, sampleRate, HIGH_SPLIT_HZ); inBodyLpR.set(FilterType.LOWPASS, sampleRate, HIGH_SPLIT_HZ)
    }

    /** True when the stage is enabled by the current directive (active flag, not "effect audible"). */
    val isActive: Boolean get() = activeFlag

    /** Exact passthrough and state clear (bypass, pause, SMART off, track change). */
    fun clear() {
        if (!wasActive && !activeFlag) return
        clearProcessing()
        wasActive = false
        activeFlag = false
        publishNeutral()
    }

    fun reset() {
        clearProcessing()
        blocks = 0L; peakOverUnityBlocks = 0L; neutralBlocks = 0L
        activeFlag = false; inputClipping = false
        tInPeak = 0f; tOutPeak = 0f; tInRms = 0f; tOutRms = 0f; tSidePct = 0f; tBalanceDb = 0f
        tCorrelation = 1f; tInSidePct = 0f; tInCorrelation = 1f
        tRmsDeltaDb = 0f; tBassDeltaDb = 0f; tBodyDeltaDb = 0f; tDriftDb = 0f
        tRmsGain = 1f; tItdUs = 0f; tItdHighUs = 0f; tItdAirUs = 0f; tSideDb = 0f; tInJump = 0f; snapCount = 0
        tReverbActive = false; tAirMix = 0f; tAzAir = 0f
        tRevWetDb = -120f; tRevHeld = false; tMakeup = 1f
        tWetGuardDb = 0f; tCoreGuardGain = 1f; tBassGuardGain = 1f; tPreLimiterPeak = 0f; tEstimatedPeak = 0f
        wetGuardActiveBlocks = 0L; wetGuardMaxReductionDb = 0f
        bassGuardActiveBlocks = 0L; bassGuardMaxReductionDb = 0f
        publishNeutral()
    }

    private fun publishNeutral() {
        tOrbitMix = 0f; tWideMix = 0f; tAirMix = 0f; tDryGain = 1f; tAz = 0f; tAzHigh = 0f; tAzAir = 0f; tDist = 0f; tElev = 0f
        tWidth = 0f; tAir = 0f; tRefl = 0f; tBassDb = 0f; tSideDb = 0f; tReverbDb = REVERB_MIN_DB
        tRevWetDb = -120f; tRevHeld = false; tReverbActive = false; tItdUs = 0f; tItdHighUs = 0f; tItdAirUs = 0f
        tWetGuardDb = 0f; tCoreGuardGain = 1f; tBassGuardGain = 1f; tPreLimiterPeak = 0f; tEstimatedPeak = 0f
    }

    private fun clearProcessing() {
        bassHp1L.reset(); bassHp2L.reset(); bassHp1R.reset(); bassHp2R.reset()
        bassLpL.reset(); bassLpR.reset()
        bassLo1L.reset(); bassLo2L.reset(); bassLo1R.reset(); bassLo2R.reset()
        highHp1L.reset(); highHp2L.reset(); highHp1R.reset(); highHp2R.reset()
        bodyHpL.reset(); bodyHpR.reset(); bodyLpL.reset(); bodyLpR.reset()
        outBassLpL.reset(); outBassLpR.reset()
        inBodyHpL.reset(); inBodyHpR.reset(); inBodyLpL.reset(); inBodyLpR.reset()
        orbitMid.reset(); orbitHigh.reset(); orbitAir.reset()
        wide.reset()
        reverb.reset(); reverbParamsValid = false; reverbParamsStyle = AtmosphereStyle.DIRECTOR; revOffBlocks = 0
        java.util.Arrays.fill(sceneL, 0f); java.util.Arrays.fill(sceneR, 0f)
        java.util.Arrays.fill(lowOutL, 0f); java.util.Arrays.fill(lowOutR, 0f)
        java.util.Arrays.fill(midBandsL, 0f); java.util.Arrays.fill(midBandsR, 0f)
        java.util.Arrays.fill(highL, 0f); java.util.Arrays.fill(highR, 0f)
        java.util.Arrays.fill(orbML, 0f); java.util.Arrays.fill(orbMR, 0f)
        java.util.Arrays.fill(orbHL, 0f); java.util.Arrays.fill(orbHR, 0f)
        java.util.Arrays.fill(orbAL, 0f); java.util.Arrays.fill(orbAR, 0f)
        java.util.Arrays.fill(wideL, 0f); java.util.Arrays.fill(wideR, 0f)
        java.util.Arrays.fill(wetL, 0f); java.util.Arrays.fill(wetR, 0f)
        java.util.Arrays.fill(dryRestL, 0f); java.util.Arrays.fill(dryRestR, 0f)
        java.util.Arrays.fill(wetRestL, 0f); java.util.Arrays.fill(wetRestR, 0f)
        curOrbitMix = 0f; curWideMix = 0f; curAirMix = 0f; curAz = 0f; curAzHigh = 0f; curAzAir = 0f; curDist = 0f; curElev = 0f
        curWidth = 0f; curAir = 0f; curRefl = 0f; curRevDb = REVERB_MIN_DB; curBassDb = 0f; curSideDb = 0f
        rmsGain = 1f; driftDb = 0f
        rmsDeltaSmoothDb = 0f; bassDeltaSmoothDb = 0f; bodyDeltaSmoothDb = 0f
        inRmsEnv = 0f; restMakeup = 1f; restTrim = 1f; spaceTrim = 1f; coreGuard = 1f; lowGuardGain = 1f
        wetGuardActiveBlocks = 0L; wetGuardMaxReductionDb = 0f; bassGuardActiveBlocks = 0L; bassGuardMaxReductionDb = 0f
        sceneSlow2 = 0.0; restSlow2 = 0.0; prevInL = 0f; prevInR = 0f; tInJump = 0f
        revWetGain = 0f; revTailHeld = false
        stOutTot = 0.0; stOutSide2 = 0.0; stOutL2 = 0.0; stOutR2 = 0.0; stOutLR = 0.0
        stInSide2 = 0.0; stInL2 = 0.0; stInR2 = 0.0; stInLR = 0.0
    }

    private fun captureSnapshot(l: FloatArray, r: FloatArray, n: Int) {
        val count = min(n, SNAP_SIZE)
        val from = n - count
        for (i in 0 until count) { snapL[i] = l[from + i]; snapR[i] = r[from + i] }
        snapCount = count
    }

    /**
     * Processes [n] stereo frames of the music IN PLACE (allocates nothing).
     * [d] is the latest directive; null or inactive restores the exact passthrough.
     */
    @Suppress("LongMethod", "CyclomaticComplexMethod")
    fun process(l: FloatArray, r: FloatArray, nIn: Int, d: SpatialDirectiveV031?) {
        val n = min(nIn, maxFrames)
        if (n <= 0) return
        if (d == null || !d.active) {
            if (wasActive) { clearProcessing(); wasActive = false }
            activeFlag = false
            publishNeutral()
            captureSnapshot(l, r, n)
            return
        }
        wasActive = true
        activeFlag = true
        curStyle = d.style

        val comps = d.components
        val orbitOn = (comps and SpatialDirectiveV031.COMPONENT_ORBIT) != 0
        val wideOn = (comps and SpatialDirectiveV031.COMPONENT_WIDE) != 0
        val depthOn = (comps and SpatialDirectiveV031.COMPONENT_DEPTH) != 0
        val lateralOn = (comps and SpatialDirectiveV031.COMPONENT_LATERAL) != 0
        val bassOn = (comps and SpatialDirectiveV031.COMPONENT_BASS) != 0
        val sideOn = wideOn && (comps and SpatialDirectiveV031.COMPONENT_WIDTH) != 0
        val roomOn = (comps and SpatialDirectiveV031.COMPONENT_ROOM) != 0
        val airOn = orbitOn && (comps and SpatialDirectiveV031.COMPONENT_AIR) != 0

        var tgtOrbit = if (orbitOn) d.orbitMix.coerceIn(0f, 1f) else 0f
        var tgtWide = if (wideOn) d.wideMix.coerceIn(0f, 1f) else 0f
        var tgtAirMix = if (airOn) d.airMix.coerceIn(0f, 0.4f) else 0f
        var tgtAz = if (lateralOn && orbitOn) d.azimuth.coerceIn(-1f, 1f) else 0f
        var tgtAzH = if (lateralOn && orbitOn) d.azimuthHigh.coerceIn(-1f, 1f) else 0f
        var tgtAzAir = if (lateralOn && airOn) d.azimuthAir.coerceIn(-1f, 1f) else 0f
        var tgtDist = if (depthOn) d.distance.coerceIn(0f, 1f) else 0f
        var tgtElev = if (orbitOn) d.elevation.coerceIn(-1f, 1f) else 0f
        var tgtWidth = if (wideOn) d.width.coerceIn(0f, 1f) else 0f
        var tgtAir = if (wideOn) d.air.coerceIn(0f, 1f) else 0f
        var tgtRefl = if (depthOn) d.reflections.coerceIn(0f, 1f) else 0f
        var tgtRev = if (roomOn) d.reverbDb.coerceIn(REVERB_MIN_DB, REVERB_MAX_DB) else REVERB_MIN_DB
        var tgtBass = if (bassOn) d.bassTrimDb.coerceIn(-0.75f, 0f) else 0f
        var tgtSideDb = if (sideOn) d.sideBoostDb.coerceIn(0f, SIDE_BOOST_MAX_DB) else 0f
        if (d.neutral) {
            tgtOrbit = 0f; tgtWide = 0f; tgtAirMix = 0f; tgtAz = 0f; tgtAzH = 0f; tgtAzAir = 0f; tgtDist = 0f; tgtElev = 0f
            tgtWidth = 0f; tgtAir = 0f; tgtRefl = 0f; tgtRev = REVERB_MIN_DB; tgtBass = 0f; tgtSideDb = 0f
        }
        val k = (1f - exp(-n.toDouble() / (sampleRate * PARAM_TAU_S))).toFloat()
        curOrbitMix = smooth(curOrbitMix, tgtOrbit, k)
        curWideMix = smooth(curWideMix, tgtWide, k)
        curAirMix = smooth(curAirMix, tgtAirMix, k)
        curAz = smooth(curAz, tgtAz, k)
        curAzHigh = smooth(curAzHigh, tgtAzH, k)
        curAzAir = smooth(curAzAir, tgtAzAir, k)
        curDist = smooth(curDist, tgtDist, k)
        curElev = smooth(curElev, tgtElev, k)
        curWidth = smooth(curWidth, tgtWidth, k)
        curAir = smooth(curAir, tgtAir, k)
        curRefl = smooth(curRefl, tgtRefl, k)
        curBassDb = smooth(curBassDb, tgtBass, k)
        curSideDb = smooth(curSideDb, tgtSideDb, k)
        curRevDb = if (tgtRev <= REVERB_MIN_DB + 0.5f && curRevDb <= REVERB_MIN_DB + 0.5f) REVERB_MIN_DB else smooth(curRevDb, tgtRev, k)
        if (d.neutral) neutralBlocks++

        val wetP = curOrbitMix * curOrbitMix + curWideMix * curWideMix + curAirMix * curAirMix
        val wetNorm = if (wetP > 1f) 1f / sqrt(wetP) else 1f
        val appOrbit = curOrbitMix * wetNorm
        val appWide = curWideMix * wetNorm
        val appAir = curAirMix * wetNorm
        val effDist = (curDist + 0.35f * max(abs(curAz), max(abs(curAzHigh), abs(curAzAir)))).coerceIn(0f, 1f)
        val bassF = DspMath.dbToGain(curBassDb)
        val bassDelta = bassF - 1f
        val dryG = sqrt(max(0f, 1f - wetP))

        // ---------- Pass 1: split (flat-sum LR4 180 Hz) + band split + input measurements
        var inPeak = 0f
        var inJump = 0f
        var inL2 = 0.0; var inR2 = 0.0; var inSide2 = 0.0; var inLR = 0.0
        var inBass2 = 0.0; var inBody2 = 0.0
        for (i in 0 until n) {
            var lv = l[i]; var rv = r[i]
            if (!lv.isFinite()) lv = 0f
            if (!rv.isFinite()) rv = 0f
            val jl = abs(lv - prevInL); val jr = abs(rv - prevInR)
            if (jl > inJump) inJump = jl
            if (jr > inJump) inJump = jr
            prevInL = lv; prevInR = rv
            val al = abs(lv); val ar = abs(rv)
            if (al > inPeak) inPeak = al
            if (ar > inPeak) inPeak = ar
            val ll = lv.toDouble(); val rr = rv.toDouble()
            inL2 += ll * ll; inR2 += rr * rr
            val sd = (ll - rr) * 0.5; inSide2 += sd * sd; inLR += ll * rr

            val sl = bassHp2L.process(bassHp1L.process(lv))
            val sr2 = bassHp2R.process(bassHp1R.process(rv))
            sceneL[i] = sl; sceneR[i] = sr2
            val lpL = bassLpL.process(lv); val lpR = bassLpR.process(rv)
            val loL = bassLo2L.process(bassLo1L.process(lv))
            val loR = bassLo2R.process(bassLo1R.process(rv))
            lowOutL[i] = loL + bassDelta * lpL
            lowOutR[i] = loR + bassDelta * lpR
            val bl = lpL.toDouble(); val br = lpR.toDouble()
            inBass2 += bl * bl + br * br
            val ibL = inBodyLpL.process(inBodyHpL.process(lv)); val ibR = inBodyLpR.process(inBodyHpR.process(rv))
            inBody2 += ibL.toDouble() * ibL + ibR.toDouble() * ibR

            val hl = highHp2L.process(highHp1L.process(sl))
            val hr = highHp2R.process(highHp1R.process(sr2))
            highL[i] = hl; highR[i] = hr
            val ml = sl - hl; val mr = sr2 - hr
            midBandsL[i] = ml; midBandsR[i] = mr
            wideL[i] = sl; wideR[i] = sr2
        }
        val inRms = sqrt((inL2 + inR2) / (2.0 * n)).toFloat()

        // ---------- Pass 2: existing engines
        val azRad = curAz * AZ_TO_RAD
        val azHighRad = curAzHigh * AZ_TO_RAD
        val azAirRad = curAzAir * AZ_TO_RAD
        orbitMid.process(midBandsL, midBandsR, orbML, orbMR, 0, n, azRad, curElev, effDist, STEREO_KEEP_MID, HRTF_MID)
        orbitHigh.process(highL, highR, orbHL, orbHR, 0, n, azHighRad, curElev, effDist, STEREO_KEEP_HIGH, HRTF_HIGH)
        // Third "air" layer: high band, counter-phase azimuth, slightly farther, elevated opposite.
        if (curAirMix > 0.002f || appAir > 0.001f) {
            orbitAir.process(highL, highR, orbAL, orbAR, 0, n, azAirRad, -curElev * 0.8f,
                min(1f, effDist + 0.12f), STEREO_KEEP_AIR, HRTF_AIR)
        } else {
            java.util.Arrays.fill(orbAL, 0, n, 0f); java.util.Arrays.fill(orbAR, 0, n, 0f)
        }
        wide.width = curWidth
        wide.air = curAir
        wide.reflections = curRefl
        wide.process(wideL, wideR, n)

        var sceneRaw2 = 0.0
        for (i in 0 until n) {
            val a = sceneL[i].toDouble(); val b = sceneR[i].toDouble(); sceneRaw2 += a * a + b * b
        }

        // ---------- Reverb with tail preservation
        val wetGainTarget = if (curRevDb > REVERB_MIN_DB + 0.5f) DspMath.dbToGain(curRevDb - unitGainDbFor(curStyle)) else 0f
        val silentInput = inRms < SILENCE_SEND_RMS
        val revRequested = roomOn && tgtRev > REVERB_MIN_DB + 0.5f
        var doReverb = wetGainTarget > 0f || revWetGain > REV_TAIL_FLOOR
        if (doReverb) {
            if (!reverbParamsValid) {
                applyReverbParams(curStyle); reverbParamsValid = true; reverbParamsStyle = curStyle
            }
            reverb.processWet(sceneL, sceneR, wetL, wetR, n)
            var wetPre2 = 0.0
            for (i in 0 until n) { val a = wetL[i].toDouble(); val b = wetR[i].toDouble(); wetPre2 += a * a + b * b }
            val tailRms = sqrt(wetPre2 / (2.0 * n)).toFloat()
            if (silentInput && !revRequested && revWetGain >= REV_TAIL_FLOOR) {
                // Real silence / pause and the room is no longer requested: HOLD the wet gain at
                // its current value and let the existing tail decay naturally in ReverbUnit. The
                // curRevDb ramp does not fade it (v0.28 muted it in ~150 ms).
                revTailHeld = true
                revOffBlocks = 0
            } else if (revRequested || wetGainTarget > 0f) {
                val kUp = (1f - exp(-n.toDouble() / (sampleRate * REV_RISE_TAU_S))).toFloat()
                revWetGain = smooth(revWetGain, wetGainTarget, kUp)
                revTailHeld = false
                revOffBlocks = 0
            } else {
                val kDown = (1f - exp(-n.toDouble() / (sampleRate * REV_FALL_TAU_S))).toFloat()
                revWetGain = smooth(revWetGain, 0f, kDown)
                revTailHeld = false
                revOffBlocks++
            }
            if (revWetGain < REV_TAIL_FLOOR) revWetGain = 0f
            val offFaded = !revRequested && !silentInput && revOffBlocks >= REV_OFF_RELEASE_BLOCKS && revWetGain == 0f
            if (!revRequested && (tailRms < REV_RESET_RMS || offFaded)) {
                // Tail decayed, or switched-off room faded for >= 1 s with negligible wet gain:
                // park the room (no residual state, no CPU).
                reverb.reset(); revWetGain = 0f; revTailHeld = false; reverbParamsValid = false
                doReverb = false
            }
        } else { revOffBlocks = 0 }
        if (doReverb) {
            val wg = revWetGain
            for (i in 0 until n) { wetL[i] *= wg; wetR[i] *= wg }
        } else { revWetGain = 0f; revTailHeld = false }

        // ---------- Pass 3a: split the bass-free layer into dry core + spatial wet.
        // Voice-first hierarchy: the dry core (which carries the centre voice) is never ducked
        // before the spatial wet (orbit, wide, air, reverb). v0.31 keeps both parts separate until
        // the final mix so the saturation guard can reduce only the wet contribution first.
        val gSide = DspMath.dbToGain(curSideDb)
        var restRaw2 = 0.0
        var restPeak = 0f
        for (i in 0 until n) {
            val dL = dryG * sceneL[i]; val dR = dryG * sceneR[i]
            var sL = appOrbit * (orbML[i] + orbHL[i]) + appWide * wideL[i] + appAir * orbAL[i]
            var sR = appOrbit * (orbMR[i] + orbHR[i]) + appWide * wideR[i] + appAir * orbAR[i]
            if (doReverb) { sL += wetL[i]; sR += wetR[i] }
            if (!sL.isFinite()) sL = 0f
            if (!sR.isFinite()) sR = 0f
            dryRestL[i] = dL; dryRestR[i] = dR; wetRestL[i] = sL; wetRestR[i] = sR
            val restL = dL + sL; val restR = dR + sR
            val al = abs(restL); val ar = abs(restR)
            if (al > restPeak) restPeak = al
            if (ar > restPeak) restPeak = ar
            restRaw2 += restL.toDouble() * restL + restR.toDouble() * restR
        }

        // Slow peak trim on the bass-free layer only (never on the bass, never whole-mix clamp).
        val scaledPeak = restPeak * restMakeup
        val needTrim = if (scaledPeak > 1e-6f) (REST_PEAK_CEIL / scaledPeak).coerceIn(REST_TRIM_FLOOR, 1f) else 1f
        restTrim = if (needTrim < restTrim) {
            smooth(restTrim, needTrim, (1f - exp(-n.toDouble() / (sampleRate * REST_TRIM_ATTACK_S))).toFloat())
        } else {
            smooth(restTrim, needTrim, (1f - exp(-n.toDouble() / (sampleRate * REST_TRIM_RELEASE_S))).toFloat())
        }

        // Slow auto-level of the spatial layer to the scene RMS (long-term 1.5 s memories: ignores kicks).
        val kSlow = (1f - exp(-n.toDouble() / (sampleRate * MAKEUP_SLOW_TAU_S))).toFloat()
        val kMk = (1f - exp(-n.toDouble() / (sampleRate * MAKEUP_TAU_S))).toFloat()
        if (sceneRaw2 > 1e-12) sceneSlow2 += (sceneRaw2 - sceneSlow2) * kSlow
        if (restRaw2 > 1e-12) restSlow2 += (restRaw2 - restSlow2) * kSlow
        if (restRaw2 > 1e-12) {
            val want = if (sceneSlow2 > 1e-12 && restSlow2 > 1e-12)
                sqrt(sceneSlow2 / restSlow2).toFloat().coerceIn(MAKEUP_MIN, MAKEUP_MAX) else 1f
            restMakeup = smooth(restMakeup, want, kMk)
        } else if (sceneRaw2 <= 1e-12 && restMakeup != 1f) {
            restMakeup = smooth(restMakeup, 1f, kMk)
        }
        val mk = restMakeup * restTrim

        // Previous guard gains, used for a sample-linear ramp inside the block (no zipper/click).
        val prevLowGuardGain = lowGuardGain
        val prevSpaceTrim = spaceTrim
        val prevCoreGuard = coreGuard

        // ---------- v0.31 bass transient tamer (low band only, never a static bass cut)
        var lowPeakBlock = 0f
        for (i in 0 until n) {
            val al = abs(lowOutL[i]); val ar = abs(lowOutR[i])
            if (al > lowPeakBlock) lowPeakBlock = al
            if (ar > lowPeakBlock) lowPeakBlock = ar
        }
        val lowTarget = if (lowPeakBlock > BASS_TAMER_CEIL) (BASS_TAMER_CEIL / lowPeakBlock).coerceIn(BASS_TAMER_FLOOR, 1f) else 1f
        // Down-step is immediate: the block peak is already known and must be bounded in this
        // same block (slow attack would let the transient through). Release is smooth (120 ms).
        lowGuardGain = if (lowTarget < lowGuardGain) lowTarget else {
            smooth(lowGuardGain, lowTarget, (1f - exp(-n.toDouble() / (sampleRate * BASS_TAMER_RELEASE_S))).toFloat())
        }
        if (lowGuardGain < 0.9995f) {
            bassGuardActiveBlocks++
            val gdb = 20f * log10(max(lowGuardGain, 1e-3f))
            if (gdb < bassGuardMaxReductionDb) bassGuardMaxReductionDb = gdb
        }

        // ---------- v0.31 saturation guard: duck spatial wet BEFORE touching the voice core.
        val peakAtFullWet = mixPeakV031(n, 1f, lowGuardGain, mk, rmsGain, gSide, coreGuard)
        var spaceTarget = 1f
        if (peakAtFullWet > STAGE_HEADROOM) {
            val peakAtFloorWet = mixPeakV031(n, SPACE_TRIM_FLOOR, lowGuardGain, mk, rmsGain, gSide, coreGuard)
            spaceTarget = if (peakAtFloorWet > STAGE_HEADROOM) SPACE_TRIM_FLOOR else {
                var lo = SPACE_TRIM_FLOOR; var hi = 1f
                for (iter in 0 until 7) {
                    val mid = (lo + hi) * 0.5f
                    if (mixPeakV031(n, mid, lowGuardGain, mk, rmsGain, gSide, coreGuard) <= STAGE_HEADROOM) hi = mid else lo = mid
                }
                hi
            }
        }
        spaceTrim = if (spaceTarget < spaceTrim) spaceTarget else {
            smooth(spaceTrim, spaceTarget, (1f - exp(-n.toDouble() / (sampleRate * SPACE_TRIM_RELEASE_S))).toFloat())
        }
        if (spaceTrim < 0.9995f) {
            wetGuardActiveBlocks++
            val gdb = 20f * log10(max(spaceTrim, 1e-3f))
            if (gdb < wetGuardMaxReductionDb) wetGuardMaxReductionDb = gdb
        }
        // Hierarchy step 2: wet is exhausted and the mix still exceeds headroom -> gently trim
        // the bass-free layer (rest of mix, voice core included), bounded at -3.1 dB. Bass is
        // never used as the adjustment variable and the engine limiter remains the last resort.
        var coreTarget = 1f
        if (spaceTrim <= 0.02f) {
            val peakNoWet = mixPeakV031(n, 0f, lowGuardGain, mk, rmsGain, gSide, 1f)
            if (peakNoWet > STAGE_HEADROOM) {
                val peakAtFloor = mixPeakV031(n, 0f, lowGuardGain, mk, rmsGain, gSide, CORE_GUARD_FLOOR)
                coreTarget = if (peakAtFloor > STAGE_HEADROOM) CORE_GUARD_FLOOR else {
                    var lo = CORE_GUARD_FLOOR; var hi = 1f
                    for (iter in 0 until 6) {
                        val mid = (lo + hi) * 0.5f
                        if (mixPeakV031(n, 0f, lowGuardGain, mk, rmsGain, gSide, mid) <= STAGE_HEADROOM) hi = mid else lo = mid
                    }
                    hi
                }
            }
        }
        coreGuard = if (coreTarget < coreGuard) coreTarget else {
            smooth(coreGuard, coreTarget, (1f - exp(-n.toDouble() / (sampleRate * CORE_GUARD_RELEASE_S))).toFloat())
        }
        tWetGuardDb = 20f * log10(max(spaceTrim, 1e-3f))
        tCoreGuardGain = coreGuard
        tBassGuardGain = lowGuardGain

        // ---------- Slow exact RMS rider (output = low + g·rest; solve E(g) = input energy)
        var restTot = 0.0; var lowTot = 0.0; var crossTot = 0.0
        for (i in 0 until n) {
            val lw = lowOutL[i] * lowGuardGain; val lwR = lowOutR[i] * lowGuardGain
            var rl = dryRestL[i] * coreGuard + wetRestL[i] * spaceTrim
            var rr = dryRestR[i] * coreGuard + wetRestR[i] * spaceTrim
            if (gSide != 1f) {
                val mm = (rl + rr) * 0.5f; val ss = (rl - rr) * 0.5f * gSide
                rl = mm + ss; rr = mm - ss
            }
            val restL = rl * mk; val restR = rr * mk
            restTot += restL.toDouble() * restL + restR.toDouble() * restR
            lowTot += lw.toDouble() * lw + lwR.toDouble() * lwR
            crossTot += lw.toDouble() * restL + lwR.toDouble() * restR
        }
        val kEnv = (1f - exp(-n.toDouble() / (sampleRate * 8.0))).toFloat()
        inRmsEnv = max(inRms, inRmsEnv - inRmsEnv * kEnv)
        val blockAudible = !(inRms < 1e-3f || (inL2 + inR2) < 1e-9)
        val programme = blockAudible && inRms > 0.10f * inRmsEnv
        val inTot2 = inL2 + inR2
        val disc = crossTot * crossTot + restTot * (inTot2 - lowTot)
        val dest = if (restTot > 1e-12 && inTot2 > 1e-12 && disc >= 0.0) {
            ((-crossTot + sqrt(disc)) / restTot).toFloat().coerceIn(RMS_MIN_GAIN, RMS_MAX_GAIN)
        } else 1f
        val kRms = (1f - exp(-n.toDouble() / (sampleRate * RMS_TAU_S))).toFloat()
        if (programme) rmsGain += (dest - rmsGain) * kRms
        val g = rmsGain

        // ---------- Final output: clean float mix, NO clamp (the engine look-ahead limiter follows)
        var finTot = 0.0; var finSide2 = 0.0; var finL2 = 0.0; var finR2 = 0.0; var finLR = 0.0
        var outBass2 = 0.0; var outBody2 = 0.0
        var outPeak = 0f; var estPeak = 0f
        var prevA = 0f; var prevB = 0f
        for (i in 0 until n) {
            val fr = (i + 1).toFloat() / n
            val cg = prevCoreGuard + (coreGuard - prevCoreGuard) * fr
            val sp = prevSpaceTrim + (spaceTrim - prevSpaceTrim) * fr
            val lg = prevLowGuardGain + (lowGuardGain - prevLowGuardGain) * fr
            var rl = dryRestL[i] * cg + wetRestL[i] * sp
            var rr = dryRestR[i] * cg + wetRestR[i] * sp
            if (gSide != 1f) {
                val mm = (rl + rr) * 0.5f; val ss = (rl - rr) * 0.5f * gSide
                rl = mm + ss; rr = mm - ss
            }
            var a = lowOutL[i] * lg + rl * mk * g
            var b = lowOutR[i] * lg + rr * mk * g
            if (!a.isFinite()) a = 0f
            if (!b.isFinite()) b = 0f
            l[i] = a; r[i] = b
            val aa = abs(a); val ab = abs(b)
            if (aa > outPeak) outPeak = aa
            if (ab > outPeak) outPeak = ab
            if (i > 0) {
                val ma = abs((prevA + a) * 0.5f); val mb = abs((prevB + b) * 0.5f)
                if (ma > estPeak) estPeak = ma
                if (mb > estPeak) estPeak = mb
            }
            if (aa > estPeak) estPeak = aa
            if (ab > estPeak) estPeak = ab
            prevA = a; prevB = b
            val x = a.toDouble(); val y = b.toDouble()
            val dd = (x - y) * 0.5
            finTot += x * x + y * y; finSide2 += dd * dd; finL2 += x * x; finR2 += y * y; finLR += x * y
            val obl = outBassLpL.process(a); val obr = outBassLpR.process(b)
            outBass2 += obl.toDouble() * obl + obr.toDouble() * obr
            val bhpL = bodyHpL.process(a); val bhpR = bodyHpR.process(b)
            val blpL = bodyLpL.process(bhpL); val blpR = bodyLpR.process(bhpR)
            outBody2 += blpL.toDouble() * blpL + blpR.toDouble() * blpR
        }
        val outSide2 = finSide2; val outL2 = finL2; val outR2 = finR2; val sumLR = finLR
        val outTot = finTot
        val outRms = sqrt(outTot / (2.0 * n)).toFloat()
        val inRmsD = inRms.toDouble()
        val inAll = inL2 + inR2
        val rmsDeltaInstDb = if (programme && outRms > 1e-9f) (20.0 * log10(outRms / inRmsD)).toFloat() else 0f
        val kRmsD = (1f - exp(-n.toDouble() / (sampleRate * RMS_DELTA_TAU_S))).toFloat()
        rmsDeltaSmoothDb += (rmsDeltaInstDb - rmsDeltaSmoothDb) * kRmsD
        val kStat = (1f - exp(-n.toDouble() / (sampleRate * STAT_TAU_S))).toFloat()
        if (stOutTot <= 0.0) {
            stOutTot = outTot; stOutSide2 = outSide2; stOutL2 = outL2; stOutR2 = outR2; stOutLR = sumLR
            stInSide2 = inSide2; stInL2 = inL2; stInR2 = inR2; stInLR = inLR
        } else {
            stOutTot += (outTot - stOutTot) * kStat; stOutSide2 += (outSide2 - stOutSide2) * kStat
            stOutL2 += (outL2 - stOutL2) * kStat; stOutR2 += (outR2 - stOutR2) * kStat; stOutLR += (sumLR - stOutLR) * kStat
            stInSide2 += (inSide2 - stInSide2) * kStat; stInL2 += (inL2 - stInL2) * kStat
            stInR2 += (inR2 - stInR2) * kStat; stInLR += (inLR - stInLR) * kStat
        }
        val sidePct = if (stOutTot > 1e-12) (100.0 * stOutSide2 / stOutTot).toFloat().coerceIn(0f, 100f) else 0f
        val corr = if (stOutL2 > 1e-15 && stOutR2 > 1e-15) (stOutLR / sqrt(stOutL2 * stOutR2)).toFloat().coerceIn(-1f, 1f) else 1f
        val inSidePct = if (stInL2 + stInR2 > 1e-12) (100.0 * stInSide2 / (stInL2 + stInR2)).toFloat().coerceIn(0f, 100f) else 0f
        val inCorr = if (stInL2 > 1e-15 && stInR2 > 1e-15) (stInLR / sqrt(stInL2 * stInR2)).toFloat().coerceIn(-1f, 1f) else 1f
        val outBal = if (outL2 > 1e-12 && outR2 > 1e-12) (10.0 * log10(outL2 / outR2)).toFloat() else 0f
        val inBal = if (inL2 > 1e-12 && inR2 > 1e-12) (10.0 * log10(inL2 / inR2)).toFloat() else 0f
        val kDrift = (1f - exp(-n.toDouble() / (sampleRate * DRIFT_TAU_S))).toFloat()
        val azQuiet = abs(curAz) <= DRIFT_AZ_WINDOW && abs(curAzHigh) <= DRIFT_AZ_WINDOW
        driftDb += ((if (azQuiet) (outBal - inBal) else 0f) - driftDb) * kDrift
        val bassDeltaInst = if (programme && inBass2 > 0.02 * inAll && outBass2 > 1e-15) (10.0 * log10(outBass2 / inBass2)).toFloat() else 0f
        val bodyDeltaInst = if (programme && inBody2 > 1e-12 && outBody2 > 1e-15) (10.0 * log10(outBody2 / inBody2)).toFloat() else 0f
        bassDeltaSmoothDb += (bassDeltaInst - bassDeltaSmoothDb) * kRmsD
        bodyDeltaSmoothDb += (bodyDeltaInst - bodyDeltaSmoothDb) * kRmsD
        val bassDeltaDb = bassDeltaSmoothDb
        val bodyDeltaDb = bodyDeltaSmoothDb

        if (outPeak > 1f) peakOverUnityBlocks++
        inputClipping = inPeak >= 0.999f

        // ---- publish telemetry
        tOrbitMix = appOrbit; tWideMix = appWide; tAirMix = appAir; tDryGain = dryG
        tAz = curAz; tAzHigh = curAzHigh; tAzAir = curAzAir; tDist = effDist; tElev = curElev
        tReverbActive = doReverb && revWetGain > REV_TAIL_FLOOR
        tWidth = curWidth; tAir = curAir; tRefl = curRefl; tBassDb = curBassDb; tSideDb = curSideDb; tReverbDb = curRevDb
        tRevWetDb = if (revWetGain > 0f) (20f * log10(revWetGain)).coerceAtLeast(-120f) else -120f
        tRevHeld = revTailHeld
        tMakeup = mk
        tInPeak = inPeak; tOutPeak = outPeak; tInRms = inRms; tOutRms = outRms
        tSidePct = sidePct; tCorrelation = corr; tInSidePct = inSidePct; tInCorrelation = inCorr; tBalanceDb = outBal
        tRmsDeltaDb = rmsDeltaSmoothDb; tBassDeltaDb = bassDeltaDb; tBodyDeltaDb = bodyDeltaDb
        tDriftDb = driftDb; tRmsGain = rmsGain
        tItdUs = curAz * ITD_MAX_MS * 1000f * HRTF_MID
        tItdHighUs = curAzHigh * ITD_MAX_MS * 1000f * HRTF_HIGH
        tItdAirUs = curAzAir * ITD_MAX_MS * 1000f * HRTF_AIR
        tInJump = inJump
        tPreLimiterPeak = outPeak
        tEstimatedPeak = estPeak
        captureSnapshot(l, r, n)
        blocks++
    }

    /** Pre-limiter peak of the full mix for a given spatial wet trim (no allocation). */
    private fun mixPeakV031(n: Int, wetTrim: Float, lowGuard: Float, mk: Float, g: Float, gSide: Float, core: Float = 1f): Float {
        var peak = 0f
        for (i in 0 until n) {
            var rl = dryRestL[i] * core + wetRestL[i] * wetTrim
            var rr = dryRestR[i] * core + wetRestR[i] * wetTrim
            if (gSide != 1f) {
                val mm = (rl + rr) * 0.5f; val ss = (rl - rr) * 0.5f * gSide
                rl = mm + ss; rr = mm - ss
            }
            val a = abs(lowOutL[i] * lowGuard + rl * mk * g)
            val b = abs(lowOutR[i] * lowGuard + rr * mk * g)
            if (a > peak) peak = a
            if (b > peak) peak = b
        }
        return peak
    }

    private fun applyReverbParams(style: AtmosphereStyle) {
        reverb.roomSize = when (style) {
            AtmosphereStyle.DREAMSCAPE -> 0.84f
            AtmosphereStyle.CINEMATIC -> 0.82f
            else -> 0.62f
        }
        reverb.damping = when (style) {
            AtmosphereStyle.DREAMSCAPE -> 0.34f
            AtmosphereStyle.CINEMATIC -> 0.36f
            else -> 0.50f
        }
        reverb.width = 1.0f
        reverb.preDelayMs = when (style) {
            AtmosphereStyle.DREAMSCAPE -> 34f
            AtmosphereStyle.CINEMATIC -> 26f
            else -> 16f
        }
    }

    private fun unitGainDbFor(style: AtmosphereStyle): Float = when (style) {
        AtmosphereStyle.CINEMATIC -> REVERB_UNIT_CINE_DB
        AtmosphereStyle.DREAMSCAPE -> REVERB_UNIT_DREAM_DB
        else -> REVERB_UNIT_DIRECTOR_DB
    }

    private fun smooth(cur: Float, target: Float, k: Float): Float {
        if (!target.isFinite()) return cur
        val next = cur + (target - cur) * k
        return if (abs(target - next) < 1e-4f) target else next
    }

    /** Copies the last rendered samples (both channels). Returns the number of frames copied. */
    fun copySnapshot(destL: FloatArray, destR: FloatArray): Int {
        val n = min(snapCount, min(destL.size, destR.size))
        for (i in 0 until n) { destL[i] = snapL[i]; destR[i] = snapR[i] }
        return n
    }

    /** Control-thread snapshot of the telemetry (allocates; never call on the audio thread). */
    fun telemetry(): StageTelemetryV031 {
        val n = snapCount
        val sl = FloatArray(n); val sr = FloatArray(n)
        for (i in 0 until n) { sl[i] = snapL[i]; sr[i] = snapR[i] }
        return StageTelemetryV031(
            active = activeFlag, blocks = blocks, peakOverUnityBlocks = peakOverUnityBlocks,
            neutralBlocks = neutralBlocks, inputClipping = inputClipping,
            appliedOrbitMix = tOrbitMix, appliedWideMix = tWideMix, appliedSideBoostDb = tSideDb, appliedDryGain = tDryGain,
            appliedAzimuth = tAz, appliedAzimuthHigh = tAzHigh, appliedAirMix = tAirMix, appliedAzimuthAir = tAzAir,
            appliedDistance = tDist, appliedElevation = tElev,
            appliedWidth = tWidth, appliedAir = tAir, appliedReflections = tRefl, appliedReverbDb = tReverbDb,
            appliedRevWetDb = tRevWetDb, revTailHeld = tRevHeld, appliedBassDb = tBassDb, restMakeup = tMakeup,
            inPeak = tInPeak, outPeak = tOutPeak, inRms = tInRms, outRms = tOutRms,
            sidePct = tSidePct, balanceDb = tBalanceDb, correlation = tCorrelation,
            inSidePct = tInSidePct, inCorrelation = tInCorrelation,
            rmsDeltaDb = tRmsDeltaDb, bassBandDeltaDb = tBassDeltaDb, bodyDeltaDb = tBodyDeltaDb,
            driftDb = tDriftDb, rmsGain = tRmsGain, itdUs = tItdUs, itdHighUs = tItdHighUs,
            itdAirUs = tItdAirUs, reverbActive = tReverbActive,
            inJump = tInJump,
            wetGuardGainDb = tWetGuardDb, wetGuardActiveBlocks = wetGuardActiveBlocks,
            wetGuardMaxReductionDb = wetGuardMaxReductionDb, coreGuardGainDb = tCoreGuardGain,
            bassGuardGainDb = tBassGuardGain,
            bassGuardActiveBlocks = bassGuardActiveBlocks, bassGuardMaxReductionDb = bassGuardMaxReductionDb,
            preLimiterPeak = tPreLimiterPeak, estimatedPeak = tEstimatedPeak,
            snapshotL = sl, snapshotR = sr,
        )
    }

    // Fast accessors used by EngineCore diagnostics / tests (no allocation).
    fun blocksProcessed(): Long = blocks
    fun peakOverUnityBlockCount(): Long = peakOverUnityBlocks
    fun neutralBlockCount(): Long = neutralBlocks
    fun lastOutPeak(): Float = tOutPeak
    fun lastInPeak(): Float = tInPeak
    fun lastRmsGain(): Float = tRmsGain
    fun lastRevWetDb(): Float = tRevWetDb
    fun lastRevTailHeld(): Boolean = tRevHeld
    fun lastRestMakeup(): Float = tMakeup
    fun lastAppliedReverbDb(): Float = tReverbDb
    fun lastAppliedAzimuth(): Float = tAz
    fun lastAppliedAzimuthHigh(): Float = tAzHigh
    fun lastAppliedAzimuthAir(): Float = tAzAir
    fun lastAppliedAirMix(): Float = tAirMix
    fun lastItdUs(): Float = tItdUs
    fun lastItdHighUs(): Float = tItdHighUs
    fun lastItdAirUs(): Float = tItdAirUs
}
