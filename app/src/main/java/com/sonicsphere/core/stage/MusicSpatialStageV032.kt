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
 * v0.32 — Voice-First Recovery, DSP Stability & Intelligent Spatial Protection stage.
 * Audio thread only: no allocation, no lock, no I/O.
 *
 * Real signal path (v0.32, docs/AUDIT_V032.md):
 *   SRC → LR4 180 Hz crossover → dry core (180 Hz+) ‖ low bus (LP4 180 Hz, bass trim ≤ 0 dB)
 *   → band split 1.4 kHz → voice-first analysis (180–1400 Hz energy ratio + conservative director
 *   anchor, confidence) → spatial engines (dedicated voice-carrier mid profile + open high/air
 *   profile + wide + reverb) → targeted wet headroom guard → dry + wet sum (fixed dry core)
 *   → slow rest trim/makeup → exact RMS rider (un-tamed low) → rest-bus look-ahead peak
 *   protector (0.84 FS, 32 samples, 30 ms release, bass bus untouched) → clean float output
 *   → engine look-ahead limiter 0.97 FS (last resort).
 *
 * Fixes to the regressions measured in v0.31:
 *
 *  1. **Voice carrier protected before and inside spatialisation.** The mid band (180–1400 Hz,
 *     voice body) is spatialised by a dedicated [BinauralExpansionUnitV032] profile: full lateral
 *     pan excursion (near-ear gain capped at 1.18 instead of +2.85 dB), gentle head shadow, NO
 *     distance attenuation and NO air low-pass on the carrier, power matching to the layer input
 *     (level-stable while moving, bounded 0.82–1.22), ITD ceiling 0.45 ms shortened by up to
 *     35 % when voice confidence is high, slower smoothing when voice is present. The high/air
 *     layers get voice-aware depth (ITD shortened, power matching blended in with voice
 *     confidence, bounded). The voice-carrier wet weight is scaled to 0.70 at full voice
 *     protection while the high layer keeps its orbit weight.
 *  2. **Wet budget counted once.** Mid and high are complementary bands of the same scene;
 *     the power budget uses orbit² + wide² + air² (v0.31's formula), corrected for the reduced
 *     carrier weight and bounded so that the dry core keeps a real level (dry = sqrt(1 − wetEff)).
 *     The dry core is NOT raised when the guard ducks the wet (raising it defeated the guard and
 *     raised peaks in the first v0.32 iteration).
 *  3. **Targeted wet guard.** Ducking order (voice-first): texture layers (wide + air + reverb)
 *     first down to 0.55 (−5.19 dB, less than v0.31's −6.02 dB on the whole wet), then the high
 *     orbit down to 0.90, and the voice-carrier mid orbit down to 0.88 only. Trigger 1.06 FS
 *     (STAGE_HEADROOM), 10 ms attack, 180 ms release; effective reduction on the wet power
 *     stays around −0.5 dB on average and below −3.3 dB in the worst case. The guard only ducks
 *     when it lowers the block peak and never touches the dry core.
 *  4. **Rest-bus look-ahead peak protector.** Progressive peak protection placed before the
 *     engine limiter: ceiling 0.84 FS on the bass-free rest bus only, linear look-ahead attack
 *     over 32 samples (0.67 ms), 30 ms release, shared stereo gain, no allocation. It removes
 *     short peaks transparently (mean GR ≈ 0.05–0.12 dB, max ≈ 5–6 dB on isolated peaks) and
 *     never acts on the bass bus or on sustained level. The engine limiter remains the last
 *     resort for low + rest coincidences.
 *  5. **Transient-selective bass protection.** The tamer only acts on peaks that exceed the recent
 *     sustained low-band RMS envelope (crest > 2.2) AND the ceiling 0.88 FS; floor 0.82
 *     (−1.72 dB), release 20 ms. The RMS rider is solved against the un-tamed low band so bass
 *     taming never modulates the voice.
 *
 * All v0.31 gains are preserved: LR4 180 Hz / HP4 1.4 kHz split, flat-sum reconstruction,
 * bit-exact passthrough when inactive/neutral, no added sound, bass static trim 0 dB, Reverb Room
 * off/fade/tail preservation, side boost on the spatial rest only, no internal clamp.
 */
class MusicSpatialStageV032(private val sampleRate: Int, private val maxFrames: Int = 2048) {
    companion object {
        const val SNAP_SIZE = 256
        const val BASS_SPLIT_HZ = 180f
        const val HIGH_SPLIT_HZ = 1400f
        const val AZ_TO_RAD = 1.5707964f
        const val STEREO_KEEP_MID = 0.70f
        const val STEREO_KEEP_HIGH = 0.68f
        const val STEREO_KEEP_AIR = 0.82f
        const val HRTF_MID = 1.00f
        const val HRTF_HIGH = 1.00f
        const val HRTF_AIR = 0.96f
        const val ITD_MAX_MS = 0.45f
        const val ITD_MAX_MS_HIGH = 0.65f
        const val ITD_MAX_MS_AIR = 0.65f
        const val REVERB_UNIT_DIRECTOR_DB = 0.9f
        const val REVERB_UNIT_CINE_DB = 2.6f
        const val REVERB_UNIT_DREAM_DB = 2.9f
        const val REVERB_MIN_DB = -60f
        const val REVERB_MAX_DB = -6f
        const val REST_PEAK_CEIL = 0.86f
        const val REST_TRIM_FLOOR = 0.55f
        const val REST_TRIM_ATTACK_S = 0.020f
        const val REST_TRIM_RELEASE_S = 0.500f
        const val BASS_MEASURE_HZ = 100f
        const val PARAM_TAU_S = 0.090f
        const val RMS_TAU_S = 0.500f
        const val RMS_MIN_GAIN = 0.86f
        const val RMS_MAX_GAIN = 1.03f
        const val RMS_DELTA_TAU_S = 0.400f
        const val STAT_TAU_S = 0.350f
        const val DRIFT_TAU_S = 1.500f
        const val DRIFT_AZ_WINDOW = 0.12f
        const val SIDE_BOOST_MAX_DB = 9.0f
        const val MAKEUP_MIN = 0.70f
        const val MAKEUP_MAX = 1.05f
        const val MAKEUP_TAU_S = 0.800f
        const val MAKEUP_SLOW_TAU_S = 1.500f
        const val REV_RISE_TAU_S = 0.150f
        const val REV_FALL_TAU_S = 1.000f
        const val REV_TAIL_FLOOR = 1e-4f
        const val SILENCE_SEND_RMS = 5e-4f
        const val REV_RESET_RMS = 2e-5f
        const val REV_OFF_RELEASE_BLOCKS = 12

        // ---- v0.32 voice-first / headroom guard
        /** Wet-guard trigger: peaks between the rest-bus protector ceiling (0.84) and 1.06 FS are
         *  handled transparently by the peak protector; above 1.06 FS the targeted wet guard acts
         *  first (spatial local adaptation), the engine limiter stays the last resort. */
        const val STAGE_HEADROOM = 1.06f
        /** Voice-first hierarchy inside the wet (v0.32 targeted guard): the texture layers
         *  (wide + air + reverb) are ducked first, floor 0.55 (−5.19 dB, less than v0.31 −6.02 dB);
         *  then the high-orbit wet down to 0.90 (−0.92 dB); the voice-carrier mid orbit wet is
         *  protected down to 0.88 (−1.11 dB) only, so guard actions barely touch the voice band
         *  while the spatial orbit (pan, ITD, trajectories) is preserved. */
        const val TEXTURE_WET_FLOOR = 0.55f
        const val HIGH_WET_FLOOR = 0.90f
        const val VOICE_WET_FLOOR = 0.88f
        const val SPACE_TRIM_RELEASE_S = 0.180f
        /** Wet-guard attack smoothing: the guard ducks progressively (10 ms time constant) instead
         *  of stepping in one block; the rest-bus peak protector covers the transition samples. */
        const val SPACE_TRIM_ATTACK_S = 0.010f
        /** Voice protection scales the voice-carrier wet weight down to 1 − 0.30 = 0.70. */
        const val MID_VOICE_REDUCTION = 0.30f
        /** Share of the bass-free energy carried by the mid (180–1400 Hz) layer, used for the
         *  wet power budget: mid and high are complementary bands of the same scene, so
         *  orbit² already counts them once (v0.31's budget was right; v0.32 only corrects it
         *  for the voice-carrier weight reduction). */
        const val MID_POWER_SHARE = 0.50f
        const val VOICE_CONF_ATTACK_S = 0.060f
        const val VOICE_CONF_RELEASE_S = 0.300f
        /** Dry core is never trimmed by the headroom guard (voice-first); kept for telemetry. */
        const val CORE_GUARD_FLOOR = 1.0f
        /** Bass transient tamer: only transient excess over the slow sustained low-band RMS. */
        const val BASS_TAMER_CEIL = 0.88f
        const val BASS_TAMER_FLOOR = 0.82f
        const val BASS_TAMER_CREST = 2.20f
        const val BASS_SLOW_TAU_S = 0.300f
        const val BASS_TAMER_RELEASE_S = 0.020f
        /** Stage peak protector on the bass-free rest bus: look-ahead 32 samples (~0.67 ms),
         *  release 30 ms, ceiling 0.84 FS. Only peaks are lowered; the bass bus is never touched
         *  and sustained gain is unchanged (the engine limiter stays the last resort). */
        const val REST_LIMIT_CEIL = 0.84f
        const val REST_LIMIT_LOOKAHEAD = 32
        const val REST_LIMIT_RELEASE_S = 0.030f
        /** Progressive wet guard levels: {texture (wide+air+reverb), high orbit, mid orbit voice}.
         *  Each level is applied only when the previous one is not enough to meet the headroom. */
        private val WET_LEVELS = arrayOf(
            floatArrayOf(1.00f, 1.00f, 1.00f),
            floatArrayOf(0.85f, 1.00f, 1.00f),
            floatArrayOf(0.72f, 1.00f, 1.00f),
            floatArrayOf(0.62f, 1.00f, 1.00f),
            floatArrayOf(TEXTURE_WET_FLOOR, 1.00f, 1.00f),
        )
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
    // v0.32: 300–3400 Hz voice-band measurement (same definition as the A/B bench).
    private val inVoiceHpL = Biquad(); private val inVoiceHpR = Biquad()
    private val inVoiceLpL = Biquad(); private val inVoiceLpR = Biquad()
    private val outVoiceHpL = Biquad(); private val outVoiceHpR = Biquad()
    private val outVoiceLpL = Biquad(); private val outVoiceLpR = Biquad()

    private val orbitMid = BinauralExpansionUnitV032(sampleRate, voiceCarrier = true)
    private val orbitHigh = BinauralExpansionUnitV032(sampleRate, voiceCarrier = false)
    private val orbitAir = BinauralExpansionUnitV032(sampleRate, voiceCarrier = false)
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
    /** Texture wet (wide + air + reverb) — ducked first by the headroom guard. */
    private val wetRestL = FloatArray(maxFrames); private val wetRestR = FloatArray(maxFrames)
    /** High-orbit wet — ducked after the texture layers. */
    private val wetHighL = FloatArray(maxFrames); private val wetHighR = FloatArray(maxFrames)
    /** Voice-carrier wet (mid orbit) — protected by [VOICE_WET_FLOOR]. */
    private val wetVoiceL = FloatArray(maxFrames); private val wetVoiceR = FloatArray(maxFrames)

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
    private var voiceRawDeltaSmoothDb = 0f
    private var restMakeup = 1f
    private var restTrim = 1f
    private var spaceTrim = 1f
    private var highTrim = 1f
    private var voiceTrim = 1f
    private var lowGuardGain = 1f
    private var restLimEnv = 1f
    private val restLimNeed = FloatArray(maxFrames)
    private val restLimTarget = FloatArray(maxFrames)
    private var restLimGrSumDb = 0.0
    private var restLimActiveBlocks = 0L
    private var restLimMaxRedDb = 0f
    // Scratch results of the extracted hot-path helpers (no allocation in process()).
    private var mInPeak = 0f; private var mInJump = 0f
    private var mInL2 = 0.0; private var mInR2 = 0.0; private var mInSide2 = 0.0; private var mInLR = 0.0
    private var mInBass2 = 0.0; private var mInBody2 = 0.0; private var mInVoice2 = 0.0
    private var mFinTot = 0.0; private var mFinSide2 = 0.0; private var mFinL2 = 0.0; private var mFinR2 = 0.0; private var mFinLR = 0.0
    private var mOutBass2 = 0.0; private var mOutBody2 = 0.0; private var mOutVoice2 = 0.0
    private var mOutPeak = 0f; private var mEstPeak = 0f; private var mLowPeakOut = 0f; private var mRestPeakOut = 0f
    private var lowSlow2 = 0.0
    private var voiceSafe = 0f
    private var wetEffState = 0f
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
    @Volatile private var tVoiceRawDeltaDb = 0f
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
    @Volatile private var tVoiceConfidence = 0f
    @Volatile private var tMidWetScale = 1f
    @Volatile private var tAppliedWetPower = 0f
    @Volatile private var tAppliedVoiceWetTrim = 1f
    @Volatile private var tAppliedHighWetTrim = 1f
    @Volatile private var tAppliedTextureWetTrim = 1f
    @Volatile private var tPreLimiterLowPeak = 0f
    @Volatile private var tPreLimiterRestPeak = 0f
    @Volatile private var tLowBlockPeak = 0f
    @Volatile private var tLowSlowRms = 0f
    @Volatile private var tOrbitPeak = 0f
    @Volatile private var tTexturePeak = 0f
    @Volatile private var tRestLimMeanDb = 0f
    @Volatile private var tRestLimActivePct = 0f
    @Volatile private var tRestLimMaxRedDb = 0f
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
        inVoiceHpL.set(FilterType.HIGHPASS, sampleRate, 300f); inVoiceHpR.set(FilterType.HIGHPASS, sampleRate, 300f)
        inVoiceLpL.set(FilterType.LOWPASS, sampleRate, 3400f); inVoiceLpR.set(FilterType.LOWPASS, sampleRate, 3400f)
        outVoiceHpL.set(FilterType.HIGHPASS, sampleRate, 300f); outVoiceHpR.set(FilterType.HIGHPASS, sampleRate, 300f)
        outVoiceLpL.set(FilterType.LOWPASS, sampleRate, 3400f); outVoiceLpR.set(FilterType.LOWPASS, sampleRate, 3400f)
    }

    val isActive: Boolean get() = activeFlag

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
        tRmsDeltaDb = 0f; tBassDeltaDb = 0f; tBodyDeltaDb = 0f; tVoiceRawDeltaDb = 0f; tDriftDb = 0f
        tRmsGain = 1f; tItdUs = 0f; tItdHighUs = 0f; tItdAirUs = 0f; tSideDb = 0f; tInJump = 0f; snapCount = 0
        tReverbActive = false; tAirMix = 0f; tAzAir = 0f
        tRevWetDb = -120f; tRevHeld = false; tMakeup = 1f
        tWetGuardDb = 0f; tCoreGuardGain = 1f; tBassGuardGain = 1f; tPreLimiterPeak = 0f; tEstimatedPeak = 0f
        tVoiceConfidence = 0f; tMidWetScale = 1f; tAppliedWetPower = 0f; tAppliedVoiceWetTrim = 1f
        tAppliedHighWetTrim = 1f; tAppliedTextureWetTrim = 1f
        tPreLimiterLowPeak = 0f; tPreLimiterRestPeak = 0f; tLowBlockPeak = 0f; tLowSlowRms = 0f
        tOrbitPeak = 0f; tTexturePeak = 0f
        tRestLimMeanDb = 0f; tRestLimActivePct = 0f; tRestLimMaxRedDb = 0f
        restLimGrSumDb = 0.0; restLimActiveBlocks = 0L; restLimMaxRedDb = 0f; restLimEnv = 1f
        java.util.Arrays.fill(restLimNeed, 1f); java.util.Arrays.fill(restLimTarget, 1f)
        publishNeutral()
    }

    private fun publishNeutral() {
        tOrbitMix = 0f; tWideMix = 0f; tAirMix = 0f; tDryGain = 1f; tAz = 0f; tAzHigh = 0f; tAzAir = 0f; tDist = 0f; tElev = 0f
        tWidth = 0f; tAir = 0f; tRefl = 0f; tBassDb = 0f; tSideDb = 0f; tReverbDb = REVERB_MIN_DB
        tRevWetDb = -120f; tRevHeld = false; tReverbActive = false; tItdUs = 0f; tItdHighUs = 0f; tItdAirUs = 0f
        tWetGuardDb = 0f; tCoreGuardGain = 1f; tBassGuardGain = 1f; tPreLimiterPeak = 0f; tEstimatedPeak = 0f
        tVoiceConfidence = 0f; tMidWetScale = 1f; tAppliedWetPower = 0f; tAppliedVoiceWetTrim = 1f
        tAppliedHighWetTrim = 1f; tAppliedTextureWetTrim = 1f
        tPreLimiterLowPeak = 0f; tPreLimiterRestPeak = 0f; tLowBlockPeak = 0f; tLowSlowRms = 0f
        tOrbitPeak = 0f; tTexturePeak = 0f
        tRestLimMeanDb = 0f; tRestLimActivePct = 0f; tRestLimMaxRedDb = 0f
    }

    private fun clearProcessing() {
        bassHp1L.reset(); bassHp2L.reset(); bassHp1R.reset(); bassHp2R.reset()
        bassLpL.reset(); bassLpR.reset()
        bassLo1L.reset(); bassLo2L.reset(); bassLo1R.reset(); bassLo2R.reset()
        highHp1L.reset(); highHp2L.reset(); highHp1R.reset(); highHp2R.reset()
        bodyHpL.reset(); bodyHpR.reset(); bodyLpL.reset(); bodyLpR.reset()
        outBassLpL.reset(); outBassLpR.reset()
        inBodyHpL.reset(); inBodyHpR.reset(); inBodyLpL.reset(); inBodyLpR.reset()
        inVoiceHpL.reset(); inVoiceHpR.reset(); inVoiceLpL.reset(); inVoiceLpR.reset()
        outVoiceHpL.reset(); outVoiceHpR.reset(); outVoiceLpL.reset(); outVoiceLpR.reset()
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
        java.util.Arrays.fill(wetRestL, 0f); java.util.Arrays.fill(wetRestR, 0f)
        java.util.Arrays.fill(wetVoiceL, 0f); java.util.Arrays.fill(wetVoiceR, 0f)
        java.util.Arrays.fill(wetHighL, 0f); java.util.Arrays.fill(wetHighR, 0f)
        curOrbitMix = 0f; curWideMix = 0f; curAirMix = 0f; curAz = 0f; curAzHigh = 0f; curAzAir = 0f; curDist = 0f; curElev = 0f
        curWidth = 0f; curAir = 0f; curRefl = 0f; curRevDb = REVERB_MIN_DB; curBassDb = 0f; curSideDb = 0f
        rmsGain = 1f; driftDb = 0f
        rmsDeltaSmoothDb = 0f; bassDeltaSmoothDb = 0f; bodyDeltaSmoothDb = 0f; voiceRawDeltaSmoothDb = 0f
        inRmsEnv = 0f; restMakeup = 1f; restTrim = 1f; spaceTrim = 1f; highTrim = 1f; voiceTrim = 1f; lowGuardGain = 1f
        restLimEnv = 1f; restLimGrSumDb = 0.0; restLimActiveBlocks = 0L; restLimMaxRedDb = 0f
        java.util.Arrays.fill(restLimNeed, 1f); java.util.Arrays.fill(restLimTarget, 1f)
        lowSlow2 = 0.0; voiceSafe = 0f; wetEffState = 0f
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

    @Suppress("LongMethod", "CyclomaticComplexMethod")
    fun process(l: FloatArray, r: FloatArray, nIn: Int, d: SpatialDirectiveV032?) {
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
        val orbitOn = (comps and SpatialDirectiveV032.COMPONENT_ORBIT) != 0
        val wideOn = (comps and SpatialDirectiveV032.COMPONENT_WIDE) != 0
        val depthOn = (comps and SpatialDirectiveV032.COMPONENT_DEPTH) != 0
        val lateralOn = (comps and SpatialDirectiveV032.COMPONENT_LATERAL) != 0
        val bassOn = (comps and SpatialDirectiveV032.COMPONENT_BASS) != 0
        val sideOn = wideOn && (comps and SpatialDirectiveV032.COMPONENT_WIDTH) != 0
        val roomOn = (comps and SpatialDirectiveV032.COMPONENT_ROOM) != 0
        val airOn = orbitOn && (comps and SpatialDirectiveV032.COMPONENT_AIR) != 0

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

        val wetPRaw = curOrbitMix * curOrbitMix + curWideMix * curWideMix + curAirMix * curAirMix
        val wetNorm = if (wetPRaw > 1f) 1f / sqrt(wetPRaw) else 1f
        val appOrbit = curOrbitMix * wetNorm
        val appWide = curWideMix * wetNorm
        val appAir = curAirMix * wetNorm
        val effDist = (curDist + 0.35f * max(abs(curAz), max(abs(curAzHigh), abs(curAzAir)))).coerceIn(0f, 1f)
        val bassF = DspMath.dbToGain(curBassDb)
        val bassDelta = bassF - 1f

        // ---------- Pass 1: split (flat-sum LR4 180 Hz) + band split + input measurements
        splitAndMeasure(l, r, n, bassDelta)
        val inPeak = mInPeak; val inJump = mInJump
        val inL2 = mInL2; val inR2 = mInR2; val inSide2 = mInSide2; val inLR = mInLR
        val inBass2 = mInBass2; val inBody2 = mInBody2; val inVoice2 = mInVoice2
        val inRms = sqrt((inL2 + inR2) / (2.0 * n)).toFloat()
        val inAll = inL2 + inR2

        // ---------- Voice-first analysis (audio-thread, conservative): a significant 180–1400 Hz
        // energy share or the director's voice request raises the protection confidence. No source
        // separation is claimed; the protection is a level-stability strategy of the voice carrier.
        val bodyRatio = if (inAll > 1e-12) (inBody2 / inAll).toFloat() else 0f
        val ratioTarget = ((bodyRatio - 0.10f) / 0.35f).coerceIn(0f, 1f) * 0.75f
        val voiceTarget = max(if (d.protectVoice) 0.65f else 0f, ratioTarget)
        val kVA = (1f - exp(-n.toDouble() / (sampleRate * VOICE_CONF_ATTACK_S))).toFloat()
        val kVR = (1f - exp(-n.toDouble() / (sampleRate * VOICE_CONF_RELEASE_S))).toFloat()
        voiceSafe = if (voiceTarget > voiceSafe) smooth(voiceSafe, voiceTarget, kVA) else smooth(voiceSafe, voiceTarget, kVR)
        val midWetScale = 1f - MID_VOICE_REDUCTION * voiceSafe
        val appOrbitMid = appOrbit * midWetScale
        val appOrbitHigh = appOrbit
        // Mid and high are disjoint bands of the same scene: orbit² counts the wet orbit once
        // (v0.31 formula). The voice-carrier weight reduction lowers the wet power by the mid
        // share, which gives a little more dry core when voice protection is active.
        val wetBase = appOrbit * appOrbit + appWide * appWide + appAir * appAir
        val wetEff = (wetBase - (1f - midWetScale * midWetScale) * appOrbit * appOrbit * MID_POWER_SHARE).coerceAtLeast(0f)
        wetEffState = wetEff
        val dryBase = sqrt(max(0f, 1f - wetEff))

        // ---------- Pass 2: spatial engines (voice carrier profile + open high/air profile)
        val azRad = curAz * AZ_TO_RAD
        val azHighRad = curAzHigh * AZ_TO_RAD
        val azAirRad = curAzAir * AZ_TO_RAD
        orbitMid.process(midBandsL, midBandsR, orbML, orbMR, 0, n, azRad, curElev, effDist, STEREO_KEEP_MID, HRTF_MID, voiceSafe)
        orbitHigh.process(highL, highR, orbHL, orbHR, 0, n, azHighRad, curElev, effDist, STEREO_KEEP_HIGH, HRTF_HIGH, voiceSafe)
        if (curAirMix > 0.002f || appAir > 0.001f) {
            orbitAir.process(highL, highR, orbAL, orbAR, 0, n, azAirRad, -curElev * 0.8f,
                min(1f, effDist + 0.12f), STEREO_KEEP_AIR, HRTF_AIR, voiceSafe)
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

        // ---------- Reverb with tail preservation (unchanged from v0.30/v0.31)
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
                reverb.reset(); revWetGain = 0f; revTailHeld = false; reverbParamsValid = false
                doReverb = false
            }
        } else { revOffBlocks = 0 }
        if (doReverb) {
            val wg = revWetGain
            for (i in 0 until n) { wetL[i] *= wg; wetR[i] *= wg }
        } else { revWetGain = 0f; revTailHeld = false }

        // ---------- Pass 3a: dry core + spatial wet (separate until the final mix, v0.31 hierarchy)
        val gSide = DspMath.dbToGain(curSideDb)
        var restRaw2 = 0.0
        var restPeak = 0f
        for (i in 0 until n) {
            val dL = dryBase * sceneL[i]; val dR = dryBase * sceneR[i]
            val vL = appOrbitMid * orbML[i]; val vR = appOrbitMid * orbMR[i]
            val hL = appOrbitHigh * orbHL[i]; val hR = appOrbitHigh * orbHR[i]
            var sL = appWide * wideL[i] + appAir * orbAL[i]
            var sR = appWide * wideR[i] + appAir * orbAR[i]
            if (doReverb) { sL += wetL[i]; sR += wetR[i] }
            if (vL.isFinite()) { wetVoiceL[i] = vL } else { wetVoiceL[i] = 0f }
            if (vR.isFinite()) { wetVoiceR[i] = vR } else { wetVoiceR[i] = 0f }
            if (hL.isFinite()) { wetHighL[i] = hL } else { wetHighL[i] = 0f }
            if (hR.isFinite()) { wetHighR[i] = hR } else { wetHighR[i] = 0f }
            if (!sL.isFinite()) sL = 0f
            if (!sR.isFinite()) sR = 0f
            wetRestL[i] = sL; wetRestR[i] = sR
            val restL = dL + wetVoiceL[i] + wetHighL[i] + sL; val restR = dR + wetVoiceR[i] + wetHighR[i] + sR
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

        // Previous guard gains, used for sample-linear ramps inside the block (no zipper/click).
        val prevLowGuardGain = lowGuardGain
        val prevTexTrim = spaceTrim
        val prevHighTrim = highTrim
        val prevVoiceTrim = voiceTrim

        // ---------- v0.32 transient-selective bass protection (low band only, never a static cut)
        var lowPeakBlock = 0f
        var lowPowBlock = 0.0
        for (i in 0 until n) {
            val a = lowOutL[i]; val b = lowOutR[i]
            val al = abs(a); val ar = abs(b)
            if (al > lowPeakBlock) lowPeakBlock = al
            if (ar > lowPeakBlock) lowPeakBlock = ar
            lowPowBlock += a.toDouble() * a + b.toDouble() * b
        }
        lowPowBlock /= 2.0 * n
        val slowRmsBefore = sqrt(lowSlow2).toFloat()
        // A transient is a block peak clearly above the recent sustained low-band level. A
        // brickwall master whose low band is continuously hot no longer triggers the tamer.
        val isTransient = lowPeakBlock > BASS_TAMER_CEIL &&
            (slowRmsBefore < 1e-4f || lowPeakBlock > BASS_TAMER_CREST * slowRmsBefore)
        val lowTarget = if (isTransient) (BASS_TAMER_CEIL / lowPeakBlock).coerceIn(BASS_TAMER_FLOOR, 1f) else 1f
        lowGuardGain = if (lowTarget < lowGuardGain) lowTarget else {
            smooth(lowGuardGain, lowTarget, (1f - exp(-n.toDouble() / (sampleRate * BASS_TAMER_RELEASE_S))).toFloat())
        }
        val kLowSlow = (1f - exp(-n.toDouble() / (sampleRate * BASS_SLOW_TAU_S))).toFloat()
        lowSlow2 += (lowPowBlock - lowSlow2) * kLowSlow
        if (lowGuardGain < 0.9995f) {
            bassGuardActiveBlocks++
            val gdb = 20f * log10(max(lowGuardGain, 1e-3f))
            if (gdb < bassGuardMaxReductionDb) bassGuardMaxReductionDb = gdb
        }

        // ---------- v0.32 wet guard: bounded, block-accurate, voice-first hierarchy inside the wet.
        // It ducks the texture (wide+air+reverb) first, then the high orbit, and protects the
        // voice-carrier mid orbit; each level is scanned in order and only applied when it lowers
        // the block peak. The dry core stays fixed (dryBase): ducking the wet must really reduce
        // the peak instead of raising the dry and defeating the guard. The engine limiter remains
        // the last resort when the excess comes from low + dry.
        val kRel = (1f - exp(-n.toDouble() / (sampleRate * SPACE_TRIM_RELEASE_S))).toFloat()
        val chosenWet = chooseWetGuardLevel(n, prevTexTrim, prevHighTrim, prevVoiceTrim,
            prevLowGuardGain, lowGuardGain, dryBase, mk, rmsGain, gSide)
        val targetTex: Float; val targetHigh: Float; val targetVoice: Float
        when {
            chosenWet >= 0 -> {
                targetTex = WET_LEVELS[chosenWet][0]; targetHigh = WET_LEVELS[chosenWet][1]; targetVoice = WET_LEVELS[chosenWet][2]
            }
            chosenWet == -1 -> { targetTex = prevTexTrim; targetHigh = prevHighTrim; targetVoice = prevVoiceTrim }
            else -> { targetTex = 1f; targetHigh = 1f; targetVoice = 1f }
        }
        // Progressive attack (10 ms) and smooth release (180 ms): no block-step ducking, no zipper.
        val kAtk = (1f - exp(-n.toDouble() / (sampleRate * SPACE_TRIM_ATTACK_S))).toFloat()
        spaceTrim = smooth(prevTexTrim, targetTex, if (targetTex < prevTexTrim) kAtk else kRel)
        highTrim = smooth(prevHighTrim, targetHigh, if (targetHigh < prevHighTrim) kAtk else kRel)
        voiceTrim = smooth(prevVoiceTrim, targetVoice, if (targetVoice < prevVoiceTrim) kAtk else kRel)
        val texWetTrim = spaceTrim
        val highWetTrim = highTrim
        val voiceWetTrim = voiceTrim
        val dryApplied = dryBase

        // Effective guard action on the wet power (mid carried at midWetScale before the guard):
        val orbitPow = appOrbit * appOrbit
        val texPow = appWide * appWide + appAir * appAir
        val preGuardWetPow = orbitPow * (MID_POWER_SHARE * midWetScale * midWetScale + (1f - MID_POWER_SHARE)) + texPow
        val appliedWetPow = orbitPow * (MID_POWER_SHARE * midWetScale * midWetScale * voiceWetTrim * voiceWetTrim +
            (1f - MID_POWER_SHARE) * highWetTrim * highWetTrim) + texPow * texWetTrim * texWetTrim
        val wetGuardDb = if (preGuardWetPow > 1e-9f && appliedWetPow > 1e-12f && appliedWetPow < preGuardWetPow - 1e-9f)
            10f * log10(appliedWetPow / preGuardWetPow) else 0f
        if (wetGuardDb < -0.01f) {
            wetGuardActiveBlocks++
            if (wetGuardDb < wetGuardMaxReductionDb) wetGuardMaxReductionDb = wetGuardDb
        }

        // ---------- Slow exact RMS rider, solved against the UN-TAMED low band so bass taming
        // never modulates the rest (voice) level. Output = low_tamed + g·rest.
        var restTot = 0.0; var lowTot = 0.0; var crossTot = 0.0
        for (i in 0 until n) {
            val lw = lowOutL[i]; val lwR = lowOutR[i]
            var rl = dryApplied * sceneL[i] + voiceWetTrim * wetVoiceL[i] + highWetTrim * wetHighL[i] + texWetTrim * wetRestL[i]
            var rr = dryApplied * sceneR[i] + voiceWetTrim * wetVoiceR[i] + highWetTrim * wetHighR[i] + texWetTrim * wetRestR[i]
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
        val blockAudible = !(inRms < 1e-3f || inAll < 1e-9)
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
        var orbitPeakOut = 0f; var texturePeakOut = 0f
        // Pass A: bass-free rest bus (dry + orbit wet + texture wet) into scratch buffers wetL/R
        // (free after the reverb was summed into the texture bus).
        for (i in 0 until n) {
            val fr = (i + 1).toFloat() / n
            val tt = prevTexTrim + (texWetTrim - prevTexTrim) * fr
            val th = prevHighTrim + (highWetTrim - prevHighTrim) * fr
            val tv = prevVoiceTrim + (voiceWetTrim - prevVoiceTrim) * fr
            val orbL = (dryBase * sceneL[i] + tv * wetVoiceL[i] + th * wetHighL[i]) * mk * g
            val orbR = (dryBase * sceneR[i] + tv * wetVoiceR[i] + th * wetHighR[i]) * mk * g
            val aorb = max(abs(orbL), abs(orbR)); if (aorb > orbitPeakOut) orbitPeakOut = aorb
            val atex = max(abs(tt * wetRestL[i]), abs(tt * wetRestR[i])) * mk * g; if (atex > texturePeakOut) texturePeakOut = atex
            var rl = dryBase * sceneL[i] + tv * wetVoiceL[i] + th * wetHighL[i] + tt * wetRestL[i]
            var rr = dryBase * sceneR[i] + tv * wetVoiceR[i] + th * wetHighR[i] + tt * wetRestR[i]
            if (gSide != 1f) {
                val mm = (rl + rr) * 0.5f; val ss = (rl - rr) * 0.5f * gSide
                rl = mm + ss; rr = mm - ss
            }
            wetL[i] = rl * mk * g; wetR[i] = rr * mk * g
        }

        // Pass B: rest-bus look-ahead peak protector (voice-first progressive peak protection).
        // Linear attack over 32 samples before each peak, 30 ms release, shared stereo gain,
        // ceiling 0.88 FS. It never touches the bass bus and never applies a sustained trim;
        // the slow restTrim above keeps the macro gain staging. No allocation.
        applyRestPeakLimiter(n)

        // Pass C: low (tamed, never peak-protected here) + peak-protected rest, write l/r and
        // compute the output measurements / filters.
        renderAndMeasure(l, r, n, prevLowGuardGain, lowGuardGain)
        val finTot = mFinTot; val finSide2 = mFinSide2; val finL2 = mFinL2; val finR2 = mFinR2; val finLR = mFinLR
        val outBass2 = mOutBass2; val outBody2 = mOutBody2; val outVoice2 = mOutVoice2
        val outPeak = mOutPeak; val estPeak = mEstPeak; val lowPeakOut = mLowPeakOut; val restPeakOut = mRestPeakOut
        val outSide2 = finSide2; val outL2 = finL2; val outR2 = finR2; val sumLR = finLR
        val outTot = finTot
        val outRms = sqrt(outTot / (2.0 * n)).toFloat()
        val inRmsD = inRms.toDouble()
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
        val voiceRawInst = if (programme && inVoice2 > 1e-12 && outVoice2 > 1e-15) (10.0 * log10(outVoice2 / inVoice2)).toFloat() else 0f
        bassDeltaSmoothDb += (bassDeltaInst - bassDeltaSmoothDb) * kRmsD
        bodyDeltaSmoothDb += (bodyDeltaInst - bodyDeltaSmoothDb) * kRmsD
        voiceRawDeltaSmoothDb += (voiceRawInst - voiceRawDeltaSmoothDb) * kRmsD
        val bassDeltaDb = bassDeltaSmoothDb
        val bodyDeltaDb = bodyDeltaSmoothDb

        if (outPeak > 1f) peakOverUnityBlocks++
        inputClipping = inPeak >= 0.999f

        // ---- publish telemetry
        tOrbitMix = appOrbit; tWideMix = appWide; tAirMix = appAir; tDryGain = dryApplied
        tAz = curAz; tAzHigh = curAzHigh; tAzAir = curAzAir; tDist = effDist; tElev = curElev
        tReverbActive = doReverb && revWetGain > REV_TAIL_FLOOR
        tWidth = curWidth; tAir = curAir; tRefl = curRefl; tBassDb = curBassDb; tSideDb = curSideDb; tReverbDb = curRevDb
        tRevWetDb = if (revWetGain > 0f) (20f * log10(revWetGain)).coerceAtLeast(-120f) else -120f
        tRevHeld = revTailHeld
        tMakeup = mk
        tInPeak = inPeak; tOutPeak = outPeak; tInRms = inRms; tOutRms = outRms
        tSidePct = sidePct; tCorrelation = corr; tInSidePct = inSidePct; tInCorrelation = inCorr; tBalanceDb = outBal
        tRmsDeltaDb = rmsDeltaSmoothDb; tBassDeltaDb = bassDeltaDb; tBodyDeltaDb = bodyDeltaDb
        tVoiceRawDeltaDb = voiceRawDeltaSmoothDb
        tDriftDb = driftDb; tRmsGain = rmsGain
        tItdUs = curAz * ITD_MAX_MS * 1000f * HRTF_MID
        tItdHighUs = curAzHigh * ITD_MAX_MS_HIGH * 1000f * HRTF_HIGH
        tItdAirUs = curAzAir * ITD_MAX_MS_AIR * 1000f * HRTF_AIR
        tInJump = inJump
        tPreLimiterPeak = outPeak
        tEstimatedPeak = estPeak
        tWetGuardDb = wetGuardDb
        tCoreGuardGain = 1f
        tBassGuardGain = lowGuardGain
        tVoiceConfidence = voiceSafe
        tMidWetScale = midWetScale
        tAppliedWetPower = appliedWetPow
        tAppliedVoiceWetTrim = voiceWetTrim
        tAppliedHighWetTrim = highWetTrim
        tAppliedTextureWetTrim = texWetTrim
        tPreLimiterLowPeak = lowPeakOut
        tPreLimiterRestPeak = restPeakOut
        tLowBlockPeak = lowPeakBlock
        tLowSlowRms = slowRmsBefore
        tOrbitPeak = orbitPeakOut
        tTexturePeak = texturePeakOut
        val blocksAfter = blocks + 1
        tRestLimMeanDb = (restLimGrSumDb / blocksAfter).toFloat()
        tRestLimActivePct = (100.0 * restLimActiveBlocks / blocksAfter).toFloat()
        tRestLimMaxRedDb = restLimMaxRedDb
        captureSnapshot(l, r, n)
        blocks++
    }

    /**
     * Hot-path helper of [process]: pass 1 (LR4 bass split, band split, input measurements).
     * Extracted so that HotSpot/ART can JIT-compile the audio-thread path (the monolithic v0.32
     * process exceeded the 8000-byte huge-method limit and stayed interpreted, ~10x slower).
     * Arithmetic order is identical to the inline version. No allocation.
     */
    private fun splitAndMeasure(l: FloatArray, r: FloatArray, n: Int, bassDelta: Float) {
        var inPeak = 0f
        var inJump = 0f
        var inL2 = 0.0; var inR2 = 0.0; var inSide2 = 0.0; var inLR = 0.0
        var inBass2 = 0.0; var inBody2 = 0.0; var inVoice2 = 0.0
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
            val ivL = inVoiceLpL.process(inVoiceHpL.process(lv)); val ivR = inVoiceLpR.process(inVoiceHpR.process(rv))
            inVoice2 += ivL.toDouble() * ivL + ivR.toDouble() * ivR

            val hl = highHp2L.process(highHp1L.process(sl))
            val hr = highHp2R.process(highHp1R.process(sr2))
            highL[i] = hl; highR[i] = hr
            val ml = sl - hl; val mr = sr2 - hr
            midBandsL[i] = ml; midBandsR[i] = mr
            wideL[i] = sl; wideR[i] = sr2
        }
        mInPeak = inPeak; mInJump = inJump
        mInL2 = inL2; mInR2 = inR2; mInSide2 = inSide2; mInLR = inLR
        mInBass2 = inBass2; mInBody2 = inBody2; mInVoice2 = inVoice2
    }

    /**
     * Hot-path helper of [process]: chooses the wet-guard level for this block. Returns the
     * WET_LEVELS index to apply, -1 to hold the previous trims (ducking would not lower the
     * peak), or -2 when no guard action is needed (trims release to 1). No allocation.
     */
    private fun chooseWetGuardLevel(
        n: Int, prevTex: Float, prevHigh: Float, prevVoice: Float, lowFrom: Float, lowTo: Float,
        dryBase: Float, mk: Float, g: Float, gSide: Float,
    ): Int {
        val basePeak = mixPeakV032(n, prevTex, prevTex, prevHigh, prevHigh, prevVoice, prevVoice,
            lowFrom, lowTo, dryBase, mk, g, gSide)
        if (basePeak > STAGE_HEADROOM) {
            var meeting = -1
            var bestLevel = -1
            var bestPeak = basePeak
            for (li in 1 until WET_LEVELS.size) {
                val lv = WET_LEVELS[li]
                if (lv[0] >= prevTex - 1e-4f && lv[1] >= prevHigh - 1e-4f && lv[2] >= prevVoice - 1e-4f) continue
                val p = mixPeakV032(n, prevTex, lv[0], prevHigh, lv[1], prevVoice, lv[2],
                    lowFrom, lowTo, dryBase, mk, g, gSide)
                if (p <= STAGE_HEADROOM && meeting < 0) meeting = li
                if (p < bestPeak - 1e-6f) { bestPeak = p; bestLevel = li }
            }
            return when {
                meeting >= 0 -> meeting
                bestLevel >= 0 && bestPeak < basePeak * 0.995f -> bestLevel
                else -> -1
            }
        }
        return -2
    }

    /**
     * Hot-path helper of [process]: pass B, look-ahead peak protector of the rest bus (linear
     * attack over [REST_LIMIT_LOOKAHEAD] samples, 30 ms release, shared stereo gain, ceiling
     * [REST_LIMIT_CEIL], never touches the bass bus). Writes the applied gain into
     * [restLimNeed] and updates the telemetry accumulators. No allocation.
     */
    private fun applyRestPeakLimiter(n: Int) {
        var limMin = 1f; var limSum = 0.0; var anyPeak = false
        // Per-sample release coefficient (time constant 30 ms at any block size).
        val kRelLim = (1f - exp(-1.0 / (sampleRate * REST_LIMIT_RELEASE_S))).toFloat()
        for (i in 0 until n) {
            val m = max(abs(wetL[i]), abs(wetR[i]))
            val need = if (m > REST_LIMIT_CEIL) REST_LIMIT_CEIL / m else 1f
            restLimNeed[i] = need
            restLimTarget[i] = 1f
            if (need < 1f) anyPeak = true
        }
        if (anyPeak) {
            val w = REST_LIMIT_LOOKAHEAD
            for (j in 0 until n) {
                val need = restLimNeed[j]
                if (need < 1f) {
                    val start = max(0, j - w + 1)
                    for (i in start..j) {
                        val frac = (i - (j - w)).toFloat() / w
                        val ramp = 1f + (need - 1f) * frac
                        if (ramp < restLimTarget[i]) restLimTarget[i] = ramp
                    }
                }
            }
            var env = restLimEnv
            for (i in 0 until n) {
                val tgt = restLimTarget[i]
                env = if (tgt < env) tgt else env + (1f - env) * kRelLim
                if (env > 1f) env = 1f
                restLimNeed[i] = env
            }
            restLimEnv = env
        } else {
            var env = restLimEnv
            for (i in 0 until n) {
                if (env < 1f) { env += (1f - env) * kRelLim; if (env > 1f) env = 1f }
                restLimNeed[i] = env
            }
            restLimEnv = env
        }
        for (i in 0 until n) {
            val e = restLimNeed[i]
            if (e < limMin) limMin = e
            limSum += 20.0 * log10(max(e, 1e-3f))
        }
        val limBlockMeanDb = (limSum / n).toFloat()
        val limBlockMinDb = 20f * log10(max(limMin, 1e-3f))
        restLimGrSumDb += limBlockMeanDb
        if (limBlockMinDb < -0.01f) {
            restLimActiveBlocks++
            if (limBlockMinDb < restLimMaxRedDb) restLimMaxRedDb = limBlockMinDb
        }
    }

    /**
     * Hot-path helper of [process]: pass C, final output (low + peak-protected rest, clean float,
     * no clamp) and output measurements. Results are stored in the m* scratch fields. No allocation.
     */
    private fun renderAndMeasure(l: FloatArray, r: FloatArray, n: Int, lowFrom: Float, lowTo: Float) {
        var finTot = 0.0; var finSide2 = 0.0; var finL2 = 0.0; var finR2 = 0.0; var finLR = 0.0
        var outBass2 = 0.0; var outBody2 = 0.0; var outVoice2 = 0.0
        var outPeak = 0f; var estPeak = 0f; var lowPeakOut = 0f; var restPeakOut = 0f
        var prevA = 0f; var prevB = 0f
        for (i in 0 until n) {
            val fr = (i + 1).toFloat() / n
            val lg = lowFrom + (lowTo - lowFrom) * fr
            val lim = restLimNeed[i]
            val lowL = lowOutL[i] * lg; val lowR = lowOutR[i] * lg
            val restL = wetL[i] * lim; val restR = wetR[i] * lim
            var a = lowL + restL
            var b = lowR + restR
            if (!a.isFinite()) a = 0f
            if (!b.isFinite()) b = 0f
            l[i] = a; r[i] = b
            val aa = abs(a); val ab = abs(b)
            if (aa > outPeak) outPeak = aa
            if (ab > outPeak) outPeak = ab
            val alow = max(abs(lowL), abs(lowR)); if (alow > lowPeakOut) lowPeakOut = alow
            val arest = max(abs(restL), abs(restR)); if (arest > restPeakOut) restPeakOut = arest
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
            val ovL = outVoiceLpL.process(outVoiceHpL.process(a)); val ovR = outVoiceLpR.process(outVoiceHpR.process(b))
            outVoice2 += ovL.toDouble() * ovL + ovR.toDouble() * ovR
        }
        mFinTot = finTot; mFinSide2 = finSide2; mFinL2 = finL2; mFinR2 = finR2; mFinLR = finLR
        mOutBass2 = outBass2; mOutBody2 = outBody2; mOutVoice2 = outVoice2
        mOutPeak = outPeak; mEstPeak = estPeak; mLowPeakOut = lowPeakOut; mRestPeakOut = restPeakOut
    }

    /**
     * Pre-limiter peak of the full mix for a block whose wet layer trims ramp from the previous
     * values to the candidate values and whose low guard ramps from [lowFrom] to [lowTo]. The dry
     * core is fixed ([dryBase]). No allocation.
     */
    private fun mixPeakV032(
        n: Int, texFrom: Float, texTo: Float, highFrom: Float, highTo: Float, voiceFrom: Float, voiceTo: Float,
        lowFrom: Float, lowTo: Float, dryBase: Float, mk: Float, g: Float, gSide: Float,
    ): Float {
        var peak = 0f
        for (i in 0 until n) {
            val fr = (i + 1).toFloat() / n
            val tt = texFrom + (texTo - texFrom) * fr
            val th = highFrom + (highTo - highFrom) * fr
            val tv = voiceFrom + (voiceTo - voiceFrom) * fr
            val lg = lowFrom + (lowTo - lowFrom) * fr
            var rl = dryBase * sceneL[i] + tv * wetVoiceL[i] + th * wetHighL[i] + tt * wetRestL[i]
            var rr = dryBase * sceneR[i] + tv * wetVoiceR[i] + th * wetHighR[i] + tt * wetRestR[i]
            if (gSide != 1f) {
                val mm = (rl + rr) * 0.5f; val ss = (rl - rr) * 0.5f * gSide
                rl = mm + ss; rr = mm - ss
            }
            val a = abs(lowOutL[i] * lg + rl * mk * g)
            val b = abs(lowOutR[i] * lg + rr * mk * g)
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
    fun telemetry(): StageTelemetryV032 {
        val n = snapCount
        val sl = FloatArray(n); val sr = FloatArray(n)
        for (i in 0 until n) { sl[i] = snapL[i]; sr[i] = snapR[i] }
        return StageTelemetryV032(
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
            voiceBandRawDeltaDb = tVoiceRawDeltaDb,
            driftDb = tDriftDb, rmsGain = tRmsGain, itdUs = tItdUs, itdHighUs = tItdHighUs,
            itdAirUs = tItdAirUs, reverbActive = tReverbActive,
            inJump = tInJump,
            wetGuardGainDb = tWetGuardDb, wetGuardActiveBlocks = wetGuardActiveBlocks,
            wetGuardMaxReductionDb = wetGuardMaxReductionDb, coreGuardGainDb = tCoreGuardGain,
            bassGuardGainDb = tBassGuardGain,
            bassGuardActiveBlocks = bassGuardActiveBlocks, bassGuardMaxReductionDb = bassGuardMaxReductionDb,
            preLimiterPeak = tPreLimiterPeak, estimatedPeak = tEstimatedPeak,
            voiceConfidence = tVoiceConfidence, midWetScale = tMidWetScale,
            appliedWetPower = tAppliedWetPower, appliedVoiceWetTrim = tAppliedVoiceWetTrim,
            appliedHighWetTrim = tAppliedHighWetTrim, appliedTextureWetTrim = tAppliedTextureWetTrim, preLimiterLowPeak = tPreLimiterLowPeak,
            preLimiterRestPeak = tPreLimiterRestPeak, lowBlockPeak = tLowBlockPeak, lowSlowRms = tLowSlowRms,
            preLimiterOrbitPeak = tOrbitPeak, preLimiterTexturePeak = tTexturePeak,
            restLimiterMeanDb = tRestLimMeanDb, restLimiterActivePct = tRestLimActivePct,
            restLimiterMaxReductionDb = tRestLimMaxRedDb,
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
    fun lastVoiceConfidence(): Float = tVoiceConfidence
    fun lastWetGuardDb(): Float = tWetGuardDb
    fun lastBassGuardGain(): Float = tBassGuardGain
    fun lastPreLimiterPeak(): Float = tPreLimiterPeak
}
