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
 * v0.34 — Predictive Spatial Engine stage (evolution of MusicSpatialStageV033).
 * Audio thread only: no allocation, no lock, no I/O.
 *
 * v0.34 changes vs v0.33 (docs/AUDIT_V034.md, docs/STEREO_BALANCE_V034.md,
 * docs/SPATIALIZATION_V034.md, docs/AUDIO_PROTECTION_V034.md):
 *  1. side boost is applied to the WET part only: the dry core keeps the original stereo image
 *     exactly (v0.33 widened the dry too, which increased the imbalance of asymmetric mixes);
 *  2. StereoBalanceV041: wet counter-weight kept + NEW final-bus per-band servo (low-mid < 1.4 kHz
 *     and high > 1.4 kHz) acting on the real output, power-neutral, ±2.4 dB, slew 1.50 dB/s,
 *     always active (v0.38 dead quiet gate removed), targeting (out − in) bias so that an
 *     intentional pan is never recentred;
 *  3. BinauralExpansionUnitV041: multi-cue depth (air absorption + far-ear shadow + decorrelating
 *     delay + gentler gain), pinna-like elevation cue, deeper symmetric pan law;
 *  4. slow voice-motion guard: the mid (voice-carrier) azimuth is reduced up to 18 % when a
 *     sustained voice presence is measured (0.45 s attack / 1.6 s release, no gain modulation);
 *  5. slower macro riders (RMS rider τ 1.4 s, makeup τ 1.8 s) to reduce voice-band steps;
 *     the look-ahead limiter, bass tamer, wet guard and reverb are unchanged from v0.33.
 *
 * Signal path:
 *   SRC → LR4 180 Hz crossover → dry core (180 Hz+) ‖ low bus (LP4 180 Hz)
 *   → band split 1.4 kHz → voice-band analysis (telemetry only, no dynamic voice weighting)
 *   → spatial engines (level-stable voice-carrier mid profile + open high/air profile + wide + reverb)
 *   → adaptive wet counter-weight (StereoBalanceV041, power-neutral, bounded ±2 dB, slow)
 *   → targeted wet headroom guard (unchanged hierarchy: texture, high orbit, voice orbit last)
 *   → dry + wet sum (fixed dry core sqrt(1 − wetEff)) → slow rest trim/makeup → exact RMS rider
 *   → look-ahead rest-bus peak limiter (0.90 FS ceiling, 64 samples = 1.33 ms look-ahead, 0.5 ms
 *     attack smoothing, 120 ms release, crest gate, shared stereo gain, bass bus untouched, floor
 *     −9.1 dB) → clean float output (stage latency 64 samples, both buses delayed equally)
 *   → engine look-ahead limiter 0.97 FS (last resort).
 *
 * v0.33 changes vs v0.32 (docs/AUDIT_V033.md):
 *  1. **Voice protection is static.** No `voiceSafe`-driven midWetScale (v0.32 moved it between
 *     0.70 and 1.0 with 60/300 ms time constants → voice-band level modulation). The mid carrier
 *     is always power-matched, gentle-shadow, no distance loss; the dry core is fixed.
 *  2. **Adaptive wet counter-weight.** Slow wet-only L/R bias estimate (updated only when the pan
 *     command is quiet), power-neutral bounded correction applied to the wet layers only. The dry
 *     core keeps the original pan exactly; intentional movements are not cancelled.
 *  3. **Deeper, symmetric spatial rendering.** BinauralExpansionUnitV041 (PAN_BED 0.03, caps
 *     1.22/1.34, static profiles) + STEREO_KEEP 0.84/0.84/0.90 (v0.30 values) restore lateral
 *     contrast lost in v0.32 (0.70/0.68/0.82).
 *  4. **Look-ahead rest limiter.** Replaces the v0.32 block-ramp protector (0.84 FS, 30 ms release)
 *     that produced THD −54.9 dB / IMD −45.1 dB on hot sustained tones and stayed active on 99 %
 *     of compressed_mix blocks. Ceiling 0.90 FS, 64-sample look-ahead, one-pole attack 0.5 ms,
 *     release 120 ms, crest gate (steady low-crest tones ≤ 0.99 FS are not processed), floor 0.35,
 *     shared stereo gain, bass never limited. Both buses are delayed by 64 samples (1.33 ms) so
 *     the look-ahead is exact across blocks and bass/rest stay phase-aligned.
 *  5. **Gentler macro level controls.** Rest trim ceiling 0.86 → 1.00 FS, makeup/rider slowed
 *     (τ 1.2 s / 0.8 s) and narrowed (makeup 0.80–1.04, rider 0.90–1.03) to stop the slow
 *     voice-band pumping measured in v0.32.
 *  6. **Bass tamer less eager** (crest 2.2 → 2.4, floor 0.82 → 0.84) — still transient-selective.
 *
 * All v0.30–v0.32 gains are kept: LR4 180 Hz / HP4 1.4 kHz flat-sum split, bass static trim 0 dB,
 * Reverb Room off/fade/tail preservation, side boost on the spatial rest only, no internal clamp,
 * bit-exact passthrough when inactive.
 */
/** v0.41 offline diagnostic capture (allocated only by tests/benches, never in normal playback). */
class StageCaptureV041(val block: Int, val blocks: Int) {
    val size: Int get() = block * blocks
    val inL = FloatArray(size); val inR = FloatArray(size)
    val lowSplitL = FloatArray(size); val lowSplitR = FloatArray(size)
    val dryL = FloatArray(size); val dryR = FloatArray(size)
    val wetL = FloatArray(size); val wetR = FloatArray(size)
    val spatialL = FloatArray(size); val spatialR = FloatArray(size)
    val restL = FloatArray(size); val restR = FloatArray(size)
    val lowPostLimL = FloatArray(size); val lowPostLimR = FloatArray(size)
    val restPostLimL = FloatArray(size); val restPostLimR = FloatArray(size)
    val preGuardL = FloatArray(size); val preGuardR = FloatArray(size)
    val finalL = FloatArray(size); val finalR = FloatArray(size)
    internal var cursor = 0
    fun framesWritten(): Int = minOf(cursor, blocks) * block
}

class MusicSpatialStageV041(
    private val sampleRate: Int,
    private val maxFrames: Int = 2048,
    tpCeiling: Float = STAGE_TP_CEILING,
    /** A/B audit switches only: the application always uses the default (full chain). */
    private val enableLowLimiter: Boolean = true,
    private val enableRestLimiter: Boolean = true,
    private val enableRider: Boolean = true,
    private val enableBalance: Boolean = true,
    private val enableTpGuard: Boolean = true,
    private val enableSpatial: Boolean = true,
    private val enableBassTamer: Boolean = true,
) {
    companion object {
        const val SNAP_SIZE = 256
        /** v0.37: 10 ms raised-cosine fade-in at stage activation (anti-click; V0.36 used 20 ms). */
        // v0.37: stage true-peak ceiling 0.975 (V0.36 guard ceiling was 0.950; the old comment
        // announced 0.968 — corrected in v0.38). The engine final limiter ceiling stays 0.97;
        // the 2.5 % margin under 1.0 lets the low-band limiter handle bass peaks instead of
        // triggering the full-band guard on every enhanced peak.
        const val STAGE_TP_CEILING = 0.975f
        const val STARTUP_FADE_SAMPLES = 480
        /** v0.37: 30 ms ramp-in of the wet spatial layers (V0.36 used 9600 samples = 200 ms at
         *  48 kHz, while its comment announced 60 ms — that mismatch delayed the audible SMART
         *  effect at playback start). */
        const val STARTUP_WET_SAMPLES = 1440
        const val BASS_SPLIT_HZ = 180f
        const val HIGH_SPLIT_HZ = 1400f
        const val AZ_TO_RAD = 1.5707964f
        /** v0.41: original stereo side is kept fully (1.0/1.0/1.0) in wet layers so the wet panner
         *  does not recentre a panned source at rest; spatial movement comes from azimuth panning. */
        const val STEREO_KEEP_MID = 1.00f
        const val STEREO_KEEP_HIGH = 1.00f
        const val STEREO_KEEP_AIR = 1.00f
        /** v0.33: wet power cap. wetEff ≤ 0.40 (40 % of the mix power) keeps the spatial wet
         *  layers from modulating the voice band; with [DRY_CORE_BOOST] the dry core stays at
         *  0.837 (−1.55 dB at most) instead of being buried. */
        const val WET_POWER_CAP = 0.40f
        /** v0.33: voice-first dry core floor. The equal-power dry/wet law is biased in favour of
         *  the original signal: dry² = 1 − wetEff + DRY_CORE_BOOST (clamped to 1). With the wet
         *  capped at 0.46 the dry core is 0.80 (−1.9 dB) instead of 0.735, while the wet layers
         *  keep their full absolute level (spatial movement is unchanged). Max total power +0.41 dB. */
        const val DRY_CORE_BOOST = 0.10f
        /** v0.33: slow azimuth bias tracker (source-side balance): the mean of the wet pan command
         *  is removed with τ = 2 s and bounded, so interrupted gestures cannot leave a one-sided
         *  wet pan. Full symmetric gestures have a zero mean and are untouched. */
        const val AZ_BIAS_TAU_S = 2.0f
        const val AZ_BIAS_MAX = 0.60f
        const val HRTF_MID = 1.00f
        const val HRTF_HIGH = 1.00f
        const val HRTF_AIR = 0.88f
        const val ITD_MAX_MS = 0.45f
        const val ITD_MAX_MS_HIGH = 0.65f
        const val ITD_MAX_MS_AIR = 0.65f
        const val REVERB_UNIT_DIRECTOR_DB = 0.9f
        const val REVERB_UNIT_CINE_DB = 2.6f
        const val REVERB_UNIT_DREAM_DB = 2.9f
        const val REVERB_MIN_DB = -60f
        const val REVERB_MAX_DB = -6f
        /** Slow macro rest trim: hot rest (> 0.90 FS peak) is trimmed slowly (v0.32: 0.86) so the
         *  engine limiter keeps a light job while the rest limiter only treats real peaks. */
        const val REST_PEAK_CEIL = 0.90f
        const val REST_TRIM_FLOOR = 0.55f
        const val REST_TRIM_ATTACK_S = 0.020f
        const val REST_TRIM_RELEASE_S = 0.500f
        const val BASS_MEASURE_HZ = 100f
        const val PARAM_TAU_S = 0.090f
        const val RMS_TAU_S = 1.400f
        const val RMS_MIN_GAIN = 0.90f
        const val RMS_MAX_GAIN = 1.03f
        const val RMS_DELTA_TAU_S = 0.800f
        const val STAT_TAU_S = 0.350f
        const val DRIFT_TAU_S = 1.500f
        const val DRIFT_AZ_WINDOW = 0.12f
        const val SIDE_BOOST_MAX_DB = 9.0f
        const val MAKEUP_MIN = 0.80f
        const val MAKEUP_MAX = 1.04f
        const val MAKEUP_TAU_S = 1.800f
        const val MAKEUP_SLOW_TAU_S = 2.000f
        const val REV_RISE_TAU_S = 0.150f
        const val REV_FALL_TAU_S = 1.000f
        const val REV_TAIL_FLOOR = 1e-4f
        const val SILENCE_SEND_RMS = 5e-4f
        const val REV_RESET_RMS = 2e-5f
        const val REV_OFF_RELEASE_BLOCKS = 12

        // ---- v0.33 targeted wet guard (voice-first hierarchy inside the wet, unchanged values)
        const val STAGE_HEADROOM = 1.03f
        const val TEXTURE_WET_FLOOR = 0.55f
        const val HIGH_WET_FLOOR = 0.90f
        const val VOICE_WET_FLOOR = 0.88f
        const val SPACE_TRIM_RELEASE_S = 0.180f
        const val SPACE_TRIM_ATTACK_S = 0.010f
        /** v0.33: the voice-carrier wet weight is static (1.0); v0.32's 0.70–1.0 modulation is removed. */
        const val MID_VOICE_REDUCTION = 0f
        const val MID_POWER_SHARE = 0.50f
        const val VOICE_CONF_ATTACK_S = 0.060f
        const val VOICE_CONF_RELEASE_S = 0.300f
        /** v0.34 slow voice-motion guard (mid azimuth only, no gain modulation). */
        const val VOICE_MOTION_TAU_S = 0.600f
        /** v0.37: voice azimuth narrowing reduced from 32 % to 14 % (restores perceived movement). */
        const val VOICE_MOTION_MAX_REDUCTION = 0.30f
        /** v0.34: slow time constant of the dry-core gain (voice stability: the dry voice must not
         *  follow each gesture's wet-mix change; the wet layers still move at full speed). */
        const val DRY_GAIN_TAU_S = 3.0f
        /** v0.37 wet-only side compensation: +1.12 restores part of the width lost in V0.36 (V0.36 = 1.00). */
        const val WET_SIDE_EXTRA_DB_V041 = 1.90f // v0.41: post-limiter EQUAL-POWER M/S width morph during deliberate SMART azimuth MOVEMENT
        const val AZ_VEL_FULL_RAD_S = 0.20f // applied azimuth velocity (rad/s) at which the morph reaches full depth
        const val WIDTH_MAX_SIDE_FRAC = 0.80f // cap: side never exceeds 80 % of instantaneous power
        const val WET_SIDE_GESTURE_GATE = 0.10f // rad: extra width ramps in with the applied spatial azimuth
        /** v0.37 dry-side widening exponent (V0.36 = 0.90, V0.35 = 1.00). */
        const val DRY_SIDE_POW = 0.00f
        /** v0.35 voice-band wet level stabiliser (wet voice-carrier layer only, no dry change). */
        const val VOICE_AGC_TAU_S = 0.600f
        const val VOICE_AGC_MIN = 0.92f
        const val VOICE_AGC_MAX = 1.08f
        const val VOICE_RATIO_TAU_S = 3.000f
        const val CORE_GUARD_FLOOR = 1.0f
        // ---- v0.33 transient-selective bass tamer (low band only)
        const val BASS_TAMER_CEIL = 0.88f
        const val BASS_TAMER_FLOOR = 0.84f
        const val BASS_TAMER_CREST = 2.40f
        const val BASS_SLOW_TAU_S = 0.300f
        const val BASS_TAMER_RELEASE_S = 0.020f
        // ---- v0.33 look-ahead rest-bus peak limiter
        /** Sample ceiling of the rest bus (bass excluded). 0.92 FS leaves a 0.05 FS margin for the
         *  engine limiter and stays below the hard nonlinear region of the protector. */
        const val REST_LIMIT_CEIL = 0.92f
        /** Lowest gain the rest limiter may apply (0.35 = −9.1 dB); beyond that the engine limiter acts. */
        const val REST_LIMIT_FLOOR = 0.35f
        /** Look-ahead / latency in samples: 64 samples = 1.333 ms at 48 kHz. */
        const val REST_LOOKAHEAD = 64
        /** One-pole attack smoothing time constant (0.5 ms) inside the look-ahead window. */
        const val REST_ATTACK_S = 0.0005f
        /** One-pole release time constant (120 ms) → smooth gain envelope, no per-cycle sawtooth. */
        const val REST_RELEASE_S = 0.120f
        /** Slow rest RMS time constant for the crest gate. */
        const val REST_SLOW_TAU_S = 0.250f
        /** Soft gate: peaks ≤ HARD_GATE are limited only when peak > CREST_GATE × slow RMS. */
        const val REST_CREST_GATE = 1.65f
        const val REST_HARD_GATE = 1.00f
        // ---- v0.37 low-band (bass) look-ahead limiter, applied BEFORE recombination with the rest
        // bus so a bass transient no longer triggers full-band gain reduction on the voice.
        /** Target ceiling of the pre-recombination SUM (low bus + rest bus). The low limiter
         *  reduces only the low contribution needed to keep that sum under this ceiling. */
        const val LOW_MIX_CEIL = 0.94f
        /** Soft gate: peaks ≤ LOW_HARD_GATE are limited only when peak > LOW_CREST_GATE × slow RMS,
         *  so a loud but sustained bass tone (crest ≈ 1.41) is never reduced globally. */
        const val LOW_CREST_GATE = 2.00f
        /** Lowest gain the low limiter may apply (0.30 = −10.5 dB); the final guard stays the backstop. */
        const val LOW_LIMIT_FLOOR = 0.50f
        /** Look-ahead / latency in samples, identical to the rest limiter so both buses stay aligned. */
        const val LOW_LOOKAHEAD = 64
        /** Attack smoothing inside the look-ahead window (1.0 ms, smooth gain ramp). */
        const val LOW_ATTACK_S = 0.0010f
        /** Release (50 ms): V0.38 audit tested 25/35 ms releases. They lowered the active rate
         *  (20–22 % → 9–12 %) but increased the deepest local reduction (−1.38 → −1.77 dB mean)
         *  and did not improve voice stability; V0.37 envelope kept (documented in AUDIT_V039). */
        const val LOW_RELEASE_S = 0.050f
        /** v0.41 transient onset detector: fast low-band RMS (20 ms) vs slow RMS (0.3 s).
         *  A sustained bass tone has fast ≈ slow and never opens the low limiter; kicks do. */
        const val LOW_ONSET_TAU_S = 0.020f
        const val LOW_ONSET_RATIO = 1.35f
        /** v0.41 pan-aware side boost: reduce side widening when the source itself is panned,
         *  so widening cannot compound an existing pan into a large L/R asymmetry. */
        const val SIDE_PAN_TAU_S = 0.08f
        const val SIDE_PAN_START_DB = 1.5f
        const val SIDE_PAN_FULL_DB = 5.0f
        const val SIDE_PAN_MAX_REDUCTION = 1.00f
        /** v0.38: a block counts as active only from 0.05 dB of real reduction (V0.37 used
         *  0.004 dB, which inflated the reported activity rate). */
        const val ACTIVE_GAIN = 0.9942523f
        private const val LOW_GH_SIZE = LOW_LOOKAHEAD + 1
        private val WET_LEVELS = arrayOf(
            floatArrayOf(1.00f, 1.00f, 1.00f),
            floatArrayOf(0.85f, 1.00f, 1.00f),
            floatArrayOf(0.72f, 1.00f, 1.00f),
            floatArrayOf(0.62f, 1.00f, 1.00f),
            floatArrayOf(TEXTURE_WET_FLOOR, 1.00f, 1.00f),
        )
        private const val DL_SIZE = REST_LOOKAHEAD
        private const val GH_SIZE = REST_LOOKAHEAD + 1
    }

    // LR4 180 Hz crossover + band split filters (same as v0.30–v0.32).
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
    private val inVoiceHpL = Biquad(); private val inVoiceHpR = Biquad()
    private val inVoiceLpL = Biquad(); private val inVoiceLpR = Biquad()
    private val outVoiceHpL = Biquad(); private val outVoiceHpR = Biquad()
    private val outVoiceLpL = Biquad(); private val outVoiceLpR = Biquad()
    // v0.34 balance: 1.4 kHz split for the input and the final rest bus (per-band servo).
    private val inHiBalHPL = Biquad(); private val inHiBalHPR = Biquad()
    private val restBalHPL = Biquad(); private val restBalHPR = Biquad()
    private val outBalHiL = Biquad(); private val outBalHiR = Biquad()

    private val orbitMid = BinauralExpansionUnitV041(sampleRate, voiceCarrier = true)
    private val orbitHigh = BinauralExpansionUnitV041(sampleRate, voiceCarrier = false)
    private val orbitAir = BinauralExpansionUnitV041(sampleRate, voiceCarrier = false)
    private val wide = ImmersiveUnit(sampleRate)
    private val reverb = ReverbUnit(sampleRate, maxFrames)

    /** v0.33 adaptive stereo balance analyser + wet counter-weight (audio thread, no allocation). */
    private val balance = StereoBalanceV041(sampleRate)
    private val tpGuard = TruePeakGuardV040(sampleRate, tpCeiling)

    private val sceneL = FloatArray(maxFrames); private val sceneR = FloatArray(maxFrames)
    private val lowOutL = FloatArray(maxFrames); private val lowOutR = FloatArray(maxFrames)
    private val midBandsL = FloatArray(maxFrames); private val midBandsR = FloatArray(maxFrames)
    private val highL = FloatArray(maxFrames); private val highR = FloatArray(maxFrames)
    private val orbML = FloatArray(maxFrames); private val orbMR = FloatArray(maxFrames)
    private val orbHL = FloatArray(maxFrames); private val orbHR = FloatArray(maxFrames)
    private val orbAL = FloatArray(maxFrames); private val orbAR = FloatArray(maxFrames)
    private val wideL = FloatArray(maxFrames); private val wideR = FloatArray(maxFrames)
    private val wetL = FloatArray(maxFrames); private val wetR = FloatArray(maxFrames)
    private val wetRestL = FloatArray(maxFrames); private val wetRestR = FloatArray(maxFrames)
    private val wetHighL = FloatArray(maxFrames); private val wetHighR = FloatArray(maxFrames)
    private val wetVoiceL = FloatArray(maxFrames); private val wetVoiceR = FloatArray(maxFrames)

    // Look-ahead rest limiter state + 64-sample delay lines (rest and low delayed equally).
    private val restLimGain = FloatArray(maxFrames)
    private val dlRestL = FloatArray(DL_SIZE); private val dlRestR = FloatArray(DL_SIZE)
    private val dlLowL = FloatArray(DL_SIZE); private val dlLowR = FloatArray(DL_SIZE)
    private var dlPos = 0
    private val gHist = FloatArray(GH_SIZE)
    private var gHistPos = 0
    private var gHistCount = 0
    private var restLimEnv = 1f
    // v0.37 low-band look-ahead limiter state.
    private val lowLimGain = FloatArray(maxFrames)
    private val lowGHist = FloatArray(LOW_GH_SIZE)
    private var lowGHistPos = 0
    private var lowGHistCount = 0
    private var lowLimEnv = 1f
    private var lowSlowBlocks = 0L
    private var lowFast2 = 0.0
    private var sourcePanDb = 0f
    private var lowLimGrSumDb = 0.0
    private var lowLimActiveBlocks = 0L
    private var lowLimMaxRedDb = 0f
    private var restLimGrSumDb = 0.0
    private var restLimActiveBlocks = 0L
    private var restLimGatedBlocks = 0L
    private var restLimMaxRedDb = 0f

    // Smoothed parameters really applied (reported by telemetry).
    private var curOrbitMix = 0f
    private var curWideMix = 0f
    private var curAirMix = 0f
    private var curAz = 0f
    private var azBiasMid = 0f
    private var azBiasHigh = 0f
    private var azBiasAir = 0f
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
    private var widthMidGain = 1f
    private var widthLastSideFrac = 0f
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
    // Scratch results of the hot-path helpers (no allocation in process()).
    private var mInPeak = 0f; private var mInJump = 0f
    private var mInL2 = 0.0; private var mInR2 = 0.0; private var mInSide2 = 0.0; private var mInLR = 0.0
    private var mInBass2 = 0.0; private var mInBody2 = 0.0; private var mInVoice2 = 0.0
    private var mInHiL2 = 0.0; private var mInHiR2 = 0.0
    private var mOutBalLowL2 = 0.0; private var mOutBalLowR2 = 0.0; private var mOutBalHiL2 = 0.0; private var mOutBalHiR2 = 0.0
    private var mFinTot = 0.0; private var mFinSide2 = 0.0; private var mFinL2 = 0.0; private var mFinR2 = 0.0; private var mFinLR = 0.0
    private var mFinHiL2 = 0.0; private var mFinHiR2 = 0.0
    private var mOutBass2 = 0.0; private var mOutBody2 = 0.0; private var mOutVoice2 = 0.0
    private var mOutPeak = 0f; private var mEstPeak = 0f; private var mLowPeakOut = 0f; private var mRestPeakOut = 0f
    private var lowSlow2 = 0.0
    private var limSlow2 = 0.0
    private var voiceSafe = 0f
    private var voiceMoveSlow = 0f
    private var voiceLevelAgc = 1f
    private var voiceRatioSlow = 0f
    private var voiceOrbitWeight = 0f
    private var highOrbitWeight = 0f
    private var wideWeightSlow = 0f
    private var airWeightSlow = 0f
    private var voiceFast2 = 0.0
    private var voiceSlow2 = 0.0
    private var tpGuardActiveBlocks = 0L
    @Volatile private var tTpGuardActivePct = 0f
    @Volatile private var tTpGuardMaxRedDb = 0f
    @Volatile private var tVoiceAgcDb = 0f
    @Volatile private var tResidualLowDb = 0f
    @Volatile private var tResidualHighDb = 0f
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
    // v0.37 mid-stream activation: delayed dry bypass ring (512 > 256 block + 199 latency) so an
    // activation during playback crossfades time-aligned bypass and processed audio (no click).
    private val bypL = FloatArray(512); private val bypR = FloatArray(512)
    private var bypTotal = 0L
    private var actCross = false; private var actPos = 0
    private var startupFadePos = 0
    private var startupWetPos = 0

    // Slow balance telemetry (display only).
    private var engineBiasSmooth = 0f
    private var layerVoiceBiasSmooth = 0f
    private var layerHighBiasSmooth = 0f
    private var layerTexBiasSmooth = 0f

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
    @Volatile private var tWetBalanceDb = 0f
    @Volatile private var tWetBalanceInstDb = 0f
    @Volatile private var tBalanceCorrectionDb = 0f
    @Volatile private var tBalanceQuietPct = 0f
    @Volatile private var tBalanceActivePct = 0f
    @Volatile private var tEngineBiasDb = 0f
    @Volatile private var tLayerVoiceBiasDb = 0f
    @Volatile private var tLayerHighBiasDb = 0f
    @Volatile private var tLayerTextureBiasDb = 0f
    @Volatile private var tRestLimGatedPct = 0f
    // v0.34 multi-point balance + voice-motion telemetry
    @Volatile private var tInBalDb = 0f
    @Volatile private var tFinalBalDb = 0f
    @Volatile private var tInLowBalDb = 0f
    @Volatile private var tInHighBalDb = 0f
    @Volatile private var tOutLowBalDb = 0f
    @Volatile private var tOutHighBalDb = 0f
    @Volatile private var tBiasLowDb = 0f
    @Volatile private var tBiasHighDb = 0f
    @Volatile private var tCorrLowDb = 0f
    @Volatile private var tCorrHighDb = 0f
    @Volatile private var tFinalCorrActivePct = 0f
    @Volatile private var tFinalQuietPct = 0f
    @Volatile private var tVoiceMotionScale = 1f
    @Volatile private var tSidePanScale = 1f
    private var stOutTot = 0.0; private var stOutSide2 = 0.0; private var stOutL2 = 0.0; private var stOutR2 = 0.0; private var stOutLR = 0.0
    private var stInSide2 = 0.0; private var stInL2 = 0.0; private var stInR2 = 0.0; private var stInLR = 0.0
    private val snapL = FloatArray(SNAP_SIZE)
    private val snapR = FloatArray(SNAP_SIZE)
    // v0.36 diagnostic tap: stage output just before the true-peak guard (spatial + internal protections).
    private val diagPreTpL = FloatArray(SNAP_SIZE)
    private val diagPreTpR = FloatArray(SNAP_SIZE)
    private var diagPreTpCount = 0
    // v0.37 diagnostic tap: low-band (bass) look-ahead limiter gain of the last block.
    private val diagLowLim = FloatArray(SNAP_SIZE)
    private var diagLowLimCount = 0
    // v0.37 balance-audit taps: split low band, split dry core, spatial mix before balance/RMS.
    private val diagLowBandL = FloatArray(SNAP_SIZE); private val diagLowBandR = FloatArray(SNAP_SIZE)
    private val diagDryL = FloatArray(SNAP_SIZE); private val diagDryR = FloatArray(SNAP_SIZE)
    private val diagSpatialL = FloatArray(SNAP_SIZE); private val diagSpatialR = FloatArray(SNAP_SIZE)
    private var diagTapCount = 0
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
        inHiBalHPL.set(FilterType.HIGHPASS, sampleRate, HIGH_SPLIT_HZ); inHiBalHPR.set(FilterType.HIGHPASS, sampleRate, HIGH_SPLIT_HZ)
        restBalHPL.set(FilterType.HIGHPASS, sampleRate, HIGH_SPLIT_HZ); restBalHPR.set(FilterType.HIGHPASS, sampleRate, HIGH_SPLIT_HZ)
        outBalHiL.set(FilterType.HIGHPASS, sampleRate, HIGH_SPLIT_HZ); outBalHiR.set(FilterType.HIGHPASS, sampleRate, HIGH_SPLIT_HZ)
        java.util.Arrays.fill(gHist, 1f)
        java.util.Arrays.fill(lowGHist, 1f)
        tpGuard.setBypassGain(!enableTpGuard)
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
        bypTotal = 0L; actCross = false; actPos = 0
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
        tWetBalanceDb = 0f; tWetBalanceInstDb = 0f; tBalanceCorrectionDb = 0f; tBalanceQuietPct = 0f; tBalanceActivePct = 0f
        tEngineBiasDb = 0f; tLayerVoiceBiasDb = 0f; tLayerHighBiasDb = 0f; tLayerTextureBiasDb = 0f; tRestLimGatedPct = 0f
        tInBalDb = 0f; tFinalBalDb = 0f; tInLowBalDb = 0f; tInHighBalDb = 0f; tOutLowBalDb = 0f; tOutHighBalDb = 0f
        tBiasLowDb = 0f; tBiasHighDb = 0f; tCorrLowDb = 0f; tCorrHighDb = 0f; tFinalCorrActivePct = 0f; tFinalQuietPct = 0f
        tVoiceMotionScale = 1f; tSidePanScale = 1f; tTpGuardActivePct = 0f; tTpGuardMaxRedDb = 0f; tVoiceAgcDb = 0f; tResidualLowDb = 0f; tResidualHighDb = 0f
        tpGuard.reset()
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
        tWetBalanceDb = 0f; tWetBalanceInstDb = 0f; tBalanceCorrectionDb = 0f; tBalanceQuietPct = 0f; tBalanceActivePct = 0f
        tEngineBiasDb = 0f; tLayerVoiceBiasDb = 0f; tLayerHighBiasDb = 0f; tLayerTextureBiasDb = 0f; tRestLimGatedPct = 0f
        tInBalDb = 0f; tFinalBalDb = 0f; tInLowBalDb = 0f; tInHighBalDb = 0f; tOutLowBalDb = 0f; tOutHighBalDb = 0f
        tBiasLowDb = 0f; tBiasHighDb = 0f; tCorrLowDb = 0f; tCorrHighDb = 0f; tFinalCorrActivePct = 0f; tFinalQuietPct = 0f
        tVoiceMotionScale = 1f; tSidePanScale = 1f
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
        inHiBalHPL.reset(); inHiBalHPR.reset(); restBalHPL.reset(); restBalHPR.reset(); outBalHiL.reset(); outBalHiR.reset()
        orbitMid.reset(); orbitHigh.reset(); orbitAir.reset()
        wide.reset()
        reverb.reset(); reverbParamsValid = false; reverbParamsStyle = AtmosphereStyle.DIRECTOR; revOffBlocks = 0
        balance.reset()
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
        java.util.Arrays.fill(restLimGain, 1f)
        java.util.Arrays.fill(dlRestL, 0f); java.util.Arrays.fill(dlRestR, 0f)
        java.util.Arrays.fill(dlLowL, 0f); java.util.Arrays.fill(dlLowR, 0f)
        java.util.Arrays.fill(gHist, 1f)
        dlPos = 0; gHistPos = 0; gHistCount = 0; restLimEnv = 1f
        restLimGrSumDb = 0.0; restLimActiveBlocks = 0L; restLimGatedBlocks = 0L; restLimMaxRedDb = 0f
        java.util.Arrays.fill(lowLimGain, 1f); java.util.Arrays.fill(lowGHist, 1f)
        lowGHistPos = 0; lowGHistCount = 0; lowLimEnv = 1f; lowSlowBlocks = 0L; lowFast2 = 0.0
        sourcePanDb = 0f
        lowLimGrSumDb = 0.0; lowLimActiveBlocks = 0L; lowLimMaxRedDb = 0f
        curOrbitMix = 0f; curWideMix = 0f; curAirMix = 0f; curAz = 0f; curAzHigh = 0f; curAzAir = 0f; curDist = 0f; curElev = 0f
        curWidth = 0f; curAir = 0f; curRefl = 0f; curRevDb = REVERB_MIN_DB; curBassDb = 0f; curSideDb = 0f
        widthMidGain = 1f; widthLastSideFrac = 0f
        rmsGain = 1f; driftDb = 0f
        azBiasMid = 0f; azBiasHigh = 0f; azBiasAir = 0f
        rmsDeltaSmoothDb = 0f; bassDeltaSmoothDb = 0f; bodyDeltaSmoothDb = 0f; voiceRawDeltaSmoothDb = 0f
        inRmsEnv = 0f; restMakeup = 1f; restTrim = 1f; spaceTrim = 1f; highTrim = 1f; voiceTrim = 1f; lowGuardGain = 1f
        startupFadePos = 0; startupWetPos = 0
        lowSlow2 = 0.0; limSlow2 = 0.0; voiceSafe = 0f; voiceMoveSlow = 0f; wetEffState = 0f; voiceLevelAgc = 1f; voiceRatioSlow = 0f; voiceFast2 = 0.0; voiceSlow2 = 0.0; voiceOrbitWeight = 0f; highOrbitWeight = 0f; wideWeightSlow = 0f; airWeightSlow = 0f
        tpGuard.clearAudio(); tpGuardActiveBlocks = 0L; tTpGuardActivePct = 0f; tTpGuardMaxRedDb = 0f; tVoiceAgcDb = 0f
        wetGuardActiveBlocks = 0L; wetGuardMaxReductionDb = 0f; bassGuardActiveBlocks = 0L; bassGuardMaxReductionDb = 0f
        sceneSlow2 = 0.0; restSlow2 = 0.0; prevInL = 0f; prevInR = 0f; tInJump = 0f
        revWetGain = 0f; revTailHeld = false
        engineBiasSmooth = 0f; layerVoiceBiasSmooth = 0f; layerHighBiasSmooth = 0f; layerTexBiasSmooth = 0f
        stOutTot = 0.0; stOutSide2 = 0.0; stOutL2 = 0.0; stOutR2 = 0.0; stOutLR = 0.0
        stInSide2 = 0.0; stInL2 = 0.0; stInR2 = 0.0; stInLR = 0.0
        mInHiL2 = 0.0; mInHiR2 = 0.0; mOutBalLowL2 = 0.0; mOutBalLowR2 = 0.0; mOutBalHiL2 = 0.0; mOutBalHiR2 = 0.0
    }

    private fun captureSnapshot(l: FloatArray, r: FloatArray, n: Int) {
        val count = min(n, SNAP_SIZE)
        val from = n - count
        for (i in 0 until count) { snapL[i] = l[from + i]; snapR[i] = r[from + i] }
        snapCount = count
    }

    @Suppress("LongMethod", "CyclomaticComplexMethod")
    // ---- v0.41 diagnostic capture + per-block bus energy instrumentation (no allocation)
    private var captureV041: StageCaptureV041? = null
    fun startCaptureV041(blocks: Int): StageCaptureV041 {
        // Diagnostic capture is fed in 256-frame blocks by the benches; maxFrames is the process
        // scratch size, not the capture slot size.
        val c = StageCaptureV041(256, blocks)
        captureV041 = c
        return c
    }
    fun stopCaptureV041() { captureV041 = null }
    private var tStInL2 = 0.0; private var tStInR2 = 0.0
    private var tStLowSplitL2 = 0.0; private var tStLowSplitR2 = 0.0
    private var tStDryL2 = 0.0; private var tStDryR2 = 0.0
    private var tStWetVL2 = 0.0; private var tStWetVR2 = 0.0
    private var tStWetHL2 = 0.0; private var tStWetHR2 = 0.0
    private var tStWetTL2 = 0.0; private var tStWetTR2 = 0.0
    private var tStWetSumL2 = 0.0; private var tStWetSumR2 = 0.0
    private var tStSpatialL2 = 0.0; private var tStSpatialR2 = 0.0
    private var tStRestL2 = 0.0; private var tStRestR2 = 0.0
    private var tStLowPreLimL2 = 0.0; private var tStLowPreLimR2 = 0.0
    private var tStLowPostLimL2 = 0.0; private var tStLowPostLimR2 = 0.0
    private var tStRestPreLimL2 = 0.0; private var tStRestPreLimR2 = 0.0
    private var tStRestPostLimL2 = 0.0; private var tStRestPostLimR2 = 0.0
    private var tStPreGuardL2 = 0.0; private var tStPreGuardR2 = 0.0
    private var tStFinalL2 = 0.0; private var tStFinalR2 = 0.0
    private var tStLearnFrozen = 0
    fun lastInBusL2(): Double = tStInL2; fun lastInBusR2(): Double = tStInR2
    fun lastLowSplitL2(): Double = tStLowSplitL2; fun lastLowSplitR2(): Double = tStLowSplitR2
    fun lastDryL2(): Double = tStDryL2; fun lastDryR2(): Double = tStDryR2
    fun lastWetVoiceL2(): Double = tStWetVL2; fun lastWetVoiceR2(): Double = tStWetVR2
    fun lastWetHighL2(): Double = tStWetHL2; fun lastWetHighR2(): Double = tStWetHR2
    fun lastWetTextureL2(): Double = tStWetTL2; fun lastWetTextureR2(): Double = tStWetTR2
    fun lastWetSumL2(): Double = tStWetSumL2; fun lastWetSumR2(): Double = tStWetSumR2
    fun lastSpatialMixL2(): Double = tStSpatialL2; fun lastSpatialMixR2(): Double = tStSpatialR2
    fun lastRestPreLimL2(): Double = tStRestPreLimL2; fun lastRestPreLimR2(): Double = tStRestPreLimR2
    fun lastLowPreLimL2(): Double = tStLowPreLimL2; fun lastLowPreLimR2(): Double = tStLowPreLimR2
    fun lastLowPostLimL2(): Double = tStLowPostLimL2; fun lastLowPostLimR2(): Double = tStLowPostLimR2
    fun lastRestPostLimL2(): Double = tStRestPostLimL2; fun lastRestPostLimR2(): Double = tStRestPostLimR2
    fun lastPreGuardL2(): Double = tStPreGuardL2; fun lastPreGuardR2(): Double = tStPreGuardR2
    fun lastFinalOutL2(): Double = tStFinalL2; fun lastFinalOutR2(): Double = tStFinalR2
    fun lastLearnWeightBus(): Float = if (enableBalance) balance.lastLearnWeight else 1f
    fun lastBalanceFrozenBlocks(): Long = if (enableBalance) balance.frozenBlocks else 0L

    private fun captureInputV041(l: FloatArray, r: FloatArray, n: Int) {
        val c = captureV041 ?: return
        if (c.cursor >= c.blocks) return
        val off = c.cursor * c.block
        System.arraycopy(l, 0, c.inL, off, n); System.arraycopy(r, 0, c.inR, off, n)
    }
    private fun capturePreGuardV041(l: FloatArray, r: FloatArray, n: Int) {
        val c = captureV041 ?: return
        if (c.cursor >= c.blocks) return
        val off = c.cursor * c.block
        System.arraycopy(l, 0, c.preGuardL, off, n); System.arraycopy(r, 0, c.preGuardR, off, n)
    }
    private fun captureFinalV041(l: FloatArray, r: FloatArray, n: Int) {
        val c = captureV041 ?: return
        if (c.cursor >= c.blocks) return
        val off = c.cursor * c.block
        System.arraycopy(l, 0, c.finalL, off, n); System.arraycopy(r, 0, c.finalR, off, n)
        c.cursor++
    }
    private fun captureAfterComposeV041(n: Int, dryBase: Float, voiceWetTrim: Float, highWetTrim: Float,
                                       texWetTrim: Float, gSide: Float) {
        val c = captureV041 ?: return
        if (c.cursor >= c.blocks) return
        val off = c.cursor * c.block
        for (i in 0 until n) {
            val sl = sceneL[i]; val sr = sceneR[i]
            c.lowSplitL[off + i] = lowOutL[i]; c.lowSplitR[off + i] = lowOutR[i]
            val dL = dryBase * sl; val dR = dryBase * sr
            c.dryL[off + i] = dL; c.dryR[off + i] = dR
            val wl = voiceWetTrim * wetVoiceL[i] + highWetTrim * wetHighL[i] + texWetTrim * wetRestL[i]
            val wr = voiceWetTrim * wetVoiceR[i] + highWetTrim * wetHighR[i] + texWetTrim * wetRestR[i]
            c.wetL[off + i] = wl; c.wetR[off + i] = wr
            val wm = (wl + wr) * 0.5f; val ws = (wl - wr) * 0.5f * gSide
            c.spatialL[off + i] = dL + wm + ws; c.spatialR[off + i] = dR + wm - ws
            c.restL[off + i] = wetL[i]; c.restR[off + i] = wetR[i]
        }
    }
    private fun measureFinalV041(l: FloatArray, r: FloatArray, n: Int) {
        var l2 = 0.0; var r2 = 0.0
        for (i in 0 until n) { val a = l[i].toDouble(); val b = r[i].toDouble(); l2 += a * a; r2 += b * b }
        tStFinalL2 = l2; tStFinalR2 = r2
    }

    fun process(l: FloatArray, r: FloatArray, nIn: Int, d: SpatialDirectiveV035?) {
        val n = min(nIn, maxFrames)
        if (n <= 0) return
        captureInputV041(l, r, n)
        val totalBefore = bypTotal
        for (i in 0 until n) {
            val idx = ((totalBefore + i) and 511L).toInt()
            bypL[idx] = l[i]; bypR[idx] = r[i]
        }
        bypTotal += n
        if (d == null || !d.active) {
            if (wasActive) { clearProcessing(); wasActive = false }
            actCross = false; actPos = 0
            activeFlag = false
            publishNeutral()
            captureSnapshot(l, r, n)
            return
        }
        if (!wasActive) {
            // Fresh playback start (no prior stream) keeps the short anti-click input fade;
            // activation during an already-playing stream uses a latency-aligned crossfade
            // between the delayed dry bypass and the processed output instead.
            if (totalBefore >= 256L) {
                startupFadePos = STARTUP_FADE_SAMPLES
                actCross = true; actPos = 0
            } else {
                startupFadePos = 0; actCross = false; actPos = 0
            }
            startupWetPos = 0
        }
        wasActive = true
        activeFlag = true
        curStyle = d.style

        val comps = d.components
        val orbitOn = enableSpatial && (comps and SpatialDirectiveV035.COMPONENT_ORBIT) != 0
        val wideOn = enableSpatial && (comps and SpatialDirectiveV035.COMPONENT_WIDE) != 0
        val depthOn = enableSpatial && (comps and SpatialDirectiveV035.COMPONENT_DEPTH) != 0
        val lateralOn = enableSpatial && (comps and SpatialDirectiveV035.COMPONENT_LATERAL) != 0
        val bassOn = enableSpatial && (comps and SpatialDirectiveV035.COMPONENT_BASS) != 0
        val sideOn = wideOn && (comps and SpatialDirectiveV035.COMPONENT_WIDTH) != 0
        val roomOn = enableSpatial && (comps and SpatialDirectiveV035.COMPONENT_ROOM) != 0
        val airOn = orbitOn && (comps and SpatialDirectiveV035.COMPONENT_AIR) != 0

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
        val azBefore = curAz; val azBeforeHigh = curAzHigh; val azBeforeAir = curAzAir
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

        // Source-side balance: remove the slow mean of the wet pan command per layer. Because every
        // full gesture has a zero mean, only the residual of interrupted/partial gestures is
        // subtracted: progressive (τ 2 s), bounded (±AZ_BIAS_MAX), reversible (decays to 0).
        val kAzBias = (1f - exp(-n.toDouble() / (sampleRate * AZ_BIAS_TAU_S))).toFloat()
        if (curOrbitMix > 0.02f) {
            azBiasMid = (azBiasMid + (curAz - azBiasMid) * kAzBias).coerceIn(-AZ_BIAS_MAX, AZ_BIAS_MAX)
            azBiasHigh = (azBiasHigh + (curAzHigh - azBiasHigh) * kAzBias).coerceIn(-AZ_BIAS_MAX, AZ_BIAS_MAX)
        }
        if (curAirMix > 0.002f) {
            azBiasAir = (azBiasAir + (curAzAir - azBiasAir) * kAzBias).coerceIn(-AZ_BIAS_MAX, AZ_BIAS_MAX)
        }
        val azApply = (curAz - azBiasMid).coerceIn(-1.05f, 1.05f)
        val azHighApply = (curAzHigh - azBiasHigh).coerceIn(-1.05f, 1.05f)
        val azAirApply = (curAzAir - azBiasAir).coerceIn(-1.05f, 1.05f)

        val wetPRaw = curOrbitMix * curOrbitMix + curWideMix * curWideMix + curAirMix * curAirMix
        val wetNorm = if (wetPRaw > 1f) 1f / sqrt(wetPRaw) else 1f
        val nOrbit = curOrbitMix * wetNorm
        val nWide = curWideMix * wetNorm
        val nAir = curAirMix * wetNorm
        val wetBaseRaw = nOrbit * nOrbit + nWide * nWide + nAir * nAir
        val wetCap = if (wetBaseRaw > WET_POWER_CAP) sqrt(WET_POWER_CAP / wetBaseRaw) else 1f
        val appOrbit = nOrbit * wetCap
        val appWide = nWide * wetCap
        val appAir = nAir * wetCap
        // v0.35 voice stability: the wet voice-carrier uses a slowly smoothed orbit weight
        // (tau 1.5 s, +1 dB static trim) instead of the fast gesture weight. Its amplitude no
        // longer jumps with each gesture; it stays fully pan-able (65 ms tau, ITD, depth cues)
        // while high/wide/air layers and the dry core keep the full-director motion.
        val kVoiceOrbit = (1f - exp(-n.toDouble() / (sampleRate * 1.5))).toFloat()
        voiceOrbitWeight = if (voiceOrbitWeight <= 0f) appOrbit else voiceOrbitWeight + (appOrbit - voiceOrbitWeight) * kVoiceOrbit
        val voiceWetWeight = (voiceOrbitWeight * 1.32f).coerceAtLeast(0f)
        // v0.35 voice-band stability: the high wet layer's weight and the wide/air wet weights
        // follow slower envelopes (tau 0.6 s / 0.8 s). Their azimuth/ITD/pan and the dry core
        // motion are unchanged; only their level jumps at each gesture are reduced so the
        // 400–3000 Hz energy (which includes 1.4–3 kHz) stops stepping.
        val kHighW = (1f - exp(-n.toDouble() / (sampleRate * 0.6))).toFloat()
        highOrbitWeight = if (highOrbitWeight <= 0f) appOrbit else highOrbitWeight + (appOrbit - highOrbitWeight) * kHighW
        val kWideW = (1f - exp(-n.toDouble() / (sampleRate * 0.8))).toFloat()
        wideWeightSlow = if (wideWeightSlow <= 0f) appWide else wideWeightSlow + (appWide - wideWeightSlow) * kWideW
        airWeightSlow = if (airWeightSlow <= 0f) appAir else airWeightSlow + (appAir - airWeightSlow) * kWideW
        // v0.37: azimuth-to-distance coupling softened (0.35 → 0.22) so large gestures do not
        // modulate the 1.4–3.4 kHz wet layer level through air absorption (voice stability).
        val effDist = (curDist + 0.22f * max(abs(azApply), max(abs(azHighApply), abs(azAirApply)))).coerceIn(0f, 1f)
        val bassF = DspMath.dbToGain(curBassDb)
        val bassDelta = bassF - 1f
        // ---------- Pass 1: split (flat-sum LR4 180 Hz) + band split + input measurements
        splitAndMeasure(l, r, n, bassDelta)
        val dTap = min(n, SNAP_SIZE); val dTapFrom = n - dTap
        for (i in 0 until dTap) {
            diagLowBandL[i] = lowOutL[dTapFrom + i]; diagLowBandR[i] = lowOutR[dTapFrom + i]
            diagDryL[i] = sceneL[dTapFrom + i]; diagDryR[i] = sceneR[dTapFrom + i]
        }
        diagTapCount = dTap
        val inPeak = mInPeak; val inJump = mInJump
        val inL2 = mInL2; val inR2 = mInR2; val inSide2 = mInSide2; val inLR = mInLR
        val inBass2 = mInBass2; val inBody2 = mInBody2; val inVoice2 = mInVoice2
        val inRms = sqrt((inL2 + inR2) / (2.0 * n)).toFloat()
        val inAll = inL2 + inR2
        // v0.41: slow source-pan estimate for the pan-aware side boost (input only, before spatial).
        val kPanSide = (1f - exp(-n.toDouble() / (sampleRate * SIDE_PAN_TAU_S))).toFloat()
        if (inL2 + inR2 > 1e-12) {
            val bDb = (10.0 * log10((inL2 + 1e-18) / (inR2 + 1e-18))).toFloat().coerceIn(-18f, 18f)
            sourcePanDb += (bDb - sourcePanDb) * kPanSide
        }
        val sidePanScale = sidePanScaleFrom(sourcePanDb)
        tSidePanScale = sidePanScale

        // ---------- Voice-first analysis (telemetry + protection coordination only; it does NOT
        // change the voice carrier weight any more — v0.33 static voice protection).
        val bodyRatio = if (inAll > 1e-12) (inBody2 / inAll).toFloat() else 0f
        val ratioTarget = ((bodyRatio - 0.10f) / 0.35f).coerceIn(0f, 1f) * 0.75f
        val voiceTarget = max(if (d.protectVoice) 0.65f else 0f, ratioTarget)
        val kVA = (1f - exp(-n.toDouble() / (sampleRate * VOICE_CONF_ATTACK_S))).toFloat()
        val kVR = (1f - exp(-n.toDouble() / (sampleRate * VOICE_CONF_RELEASE_S))).toFloat()
        voiceSafe = if (voiceTarget > voiceSafe) smooth(voiceSafe, voiceTarget, kVA) else smooth(voiceSafe, voiceTarget, kVR)
        val midWetScale = 1f
        val wetBase = appOrbit * appOrbit + appWide * appWide + appAir * appAir
        val wetEff = wetBase.coerceAtLeast(0f)
        // v0.34 voice stability: the dry core gain uses a slowly smoothed wet energy (τ 3 s), so a
        // gesture that raises orbit/wide/air mix does not pump the voice/bass dry level. The wet
        // layers keep their exact instantaneous levels.
        val kDry = (1f - exp(-n.toDouble() / (sampleRate * DRY_GAIN_TAU_S))).toFloat()
        wetEffState += (wetEff - wetEffState) * kDry
        val dryBase = sqrt((1f - wetEffState + DRY_CORE_BOOST).coerceIn(0f, 1f))

        // ---------- Pass 2: spatial engines (static voice-carrier profile + open high/air profile)
        // v0.34 slow voice-motion guard: a sustained voice presence slightly narrows the pan of the
        // voice-carrier (mid) layer only (up to 18 %), with slow attack/release, so the voice is not
        // moved across the room while instruments keep their full movement. Gain is never modulated.
        val kVM = (1f - exp(-n.toDouble() / (sampleRate * VOICE_MOTION_TAU_S))).toFloat()
        voiceMoveSlow += (voiceSafe - voiceMoveSlow) * kVM
        val voiceMotionScale = 1f - VOICE_MOTION_MAX_REDUCTION * voiceMoveSlow.coerceIn(0f, 1f)
        val azRad = azApply * voiceMotionScale * AZ_TO_RAD
        val azHighRad = azHighApply * AZ_TO_RAD
        val azAirRad = azAirApply * AZ_TO_RAD
        // v0.36: voice carrier has no ITD/delay against the dry core (see SpatialEngineV036);
        // elevation and distance cues stay zero/gentle for the voice carrier.
        orbitMid.process(midBandsL, midBandsR, orbML, orbMR, 0, n, azRad, 0f, effDist, STEREO_KEEP_MID, HRTF_MID)
        // v0.35 final: no dynamic wet-voice gain. Three gain-stabilising attempts (fast
        // output-ratio AGC, own-layer fast leveler, slow output-ratio servo) all modulated or
        // depressed the 400–3000 Hz band more than they helped; the voice fix is therefore
        // purely angular/dynamic: slower voice pan (65 ms), bounded +32 % voice azimuth
        // reduction, and a smoother true-peak release. voiceLevelAgc stays at unity.
        voiceLevelAgc = 1f
        tVoiceAgcDb = 2.41f // +2.4 dB static wet voice trim (voiceWetWeight = 1.32 x voiceOrbitWeight)
        orbitHigh.process(highL, highR, orbHL, orbHR, 0, n, azHighRad, curElev, effDist, STEREO_KEEP_HIGH, HRTF_HIGH)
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
        // ---------- Reverb with tail preservation (unchanged from v0.30–v0.32)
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

        // v0.36 CPU: kept in a small helper so process() stays below HotSpot's 8000-byte
        // DontCompileHugeMethods limit and is JIT-compiled (V0.35 interpreted this hot loop).
        val restPeak = buildWetAndMeasure(n, dryBase, voiceWetWeight, highOrbitWeight, wideWeightSlow, airWeightSlow, doReverb)
        val restRaw2 = restRaw2Tmp

        // v0.39 CPU: rest trim/makeup moved to a helper (process stays under the HotSpot
        // 8000-byte DontCompileHugeMethods limit; V0.38 was interpreted at 8166 bytes).
        val mk = computeRestMakeup(n, restPeak, sceneRaw2, restRaw2)

        // Previous guard gains, used for sample-linear ramps inside the block (no zipper/click).
        val prevLowGuardGain = lowGuardGain
        val prevTexTrim = spaceTrim
        val prevHighTrim = highTrim
        val prevVoiceTrim = voiceTrim

        // ---------- v0.33 transient-selective bass protection (low band only, never a static cut)
        // v0.39 CPU: moved to updateBassGuard() (keeps process() under the 8000-byte JIT limit).
        lowGuardGain = updateBassGuard(n)

        // ---------- v0.33 targeted wet guard (voice-first hierarchy inside the wet, unchanged)
        val kRel = (1f - exp(-n.toDouble() / (sampleRate * SPACE_TRIM_RELEASE_S))).toFloat()
        val gSide = DspMath.dbToGain(curSideDb * sidePanScale) // v0.41: pan-faded base wet side boost
        // v0.34: wet side gets the full side boost; the dry core keeps its original mid/side balance
        // but receives a symmetric widening (power 0.90 of the wet boost, comparable to v0.33's full
        // boost on the dry side) so the final image
        // stays perceptibly wider and dynamic without shifting the centre.
        val gDrySide = 1f // v0.41: dry core keeps the original stereo image exactly
        // v0.41: single balance authority. The wet-only counter-weight was removed: it
        // duplicated the final engine-bias compensator and pulled the wet layer toward the
        // source pan, fighting intentional SMART movement (C).
        val cbNowDb = 0f
        val cbL = 1f
        val cbR = 1f
        val glueL = if (enableBalance) kotlin.math.max(balance.finalLowGainL(), balance.finalHighGainL()) else 1f
        val glueR = if (enableBalance) kotlin.math.max(balance.finalLowGainR(), balance.finalHighGainR()) else 1f
        // v0.39 CPU: wet-guard level choice and trim smoothing moved to updateWetGuardTrims().
        updateWetGuardTrims(n, prevTexTrim, prevHighTrim, prevVoiceTrim, prevLowGuardGain, lowGuardGain,
            dryBase, mk, if (enableRider) rmsGain else 1f, gSide, cbL, cbR, glueL, glueR, appOrbit, appWide, appAir)
        val texWetTrim = sTexWetTrim
        val highWetTrim = sHighWetTrim
        val voiceWetTrim = sVoiceWetTrim
        val dryApplied = dryBase

        // ---------- Slow exact RMS rider (un-tamed low) + wet power analysis for the balance guard
        var restTot = 0.0; var lowTot = 0.0; var crossTot = 0.0
        var wetL2 = 0.0; var wetR2 = 0.0
        var wvL2 = 0.0; var wvR2 = 0.0; var whL2 = 0.0; var whR2 = 0.0; var wtL2 = 0.0; var wtR2 = 0.0
        for (i in 0 until n) {
            val lw = lowOutL[i]; val lwR = lowOutR[i]
            val wvL = voiceWetTrim * wetVoiceL[i]; val wvR = voiceWetTrim * wetVoiceR[i]
            val whL = highWetTrim * wetHighL[i]; val whR = highWetTrim * wetHighR[i]
            val wtL = texWetTrim * wetRestL[i]; val wtR = texWetTrim * wetRestR[i]
            val wl = wvL + whL + wtL; val wr = wvR + whR + wtR
            // Wet balance is measured AFTER the side boost (what is actually heard).
            val wmS = (wl + wr) * 0.5f; val wsS = (wl - wr) * 0.5f * gSide
            val wls = wmS + wsS; val wrs = wmS - wsS
            wetL2 += wls.toDouble() * wls; wetR2 += wrs.toDouble() * wrs
            wvL2 += wvL.toDouble() * wvL; wvR2 += wvR.toDouble() * wvR
            whL2 += whL.toDouble() * whL; whR2 += whR.toDouble() * whR
            wtL2 += wtL.toDouble() * wtL; wtR2 += wtR.toDouble() * wtR
            // v0.34: the side boost and the wet counter-weight act on the WET part only; the dry
            // core keeps the original stereo image exactly (no widening of the original mix).
            val d0L = dryBase * sceneL[i]; val d0R = dryBase * sceneR[i]
            val dm = (d0L + d0R) * 0.5f; val ds = (d0L - d0R) * 0.5f * gDrySide
            val wm0 = (wl + wr) * 0.5f; val ws0 = (wl - wr) * 0.5f * gSide
            val restL = (dm + ds + (wm0 + ws0) * cbL) * mk
            val restR = (dm - ds + (wm0 - ws0) * cbR) * mk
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
        if (programme && enableRider) rmsGain += (dest - rmsGain) * kRms
        if (!enableRider) rmsGain = 1f
        val g = if (enableRider) rmsGain else 1f

        // ---------- v0.41: wet balance is observed for telemetry only (no wet counter-weight)
        val wetPresent = (wetL2 + wetR2) > 1e-14 && (wetL2 + wetR2) > 0.01 * (restTot + 1e-18)
        if (enableBalance) balance.observeWet(n, wetL2, wetR2, wetPresent)
        val kLay = (1f - exp(-n.toDouble() / (sampleRate * STAT_TAU_S))).toFloat()
        if (wvL2 + wvR2 > 1e-12) layerVoiceBiasSmooth += ((10.0 * log10((wvL2 + 1e-18) / (wvR2 + 1e-18))).toFloat() - layerVoiceBiasSmooth) * kLay
        if (whL2 + whR2 > 1e-12) layerHighBiasSmooth += ((10.0 * log10((whL2 + 1e-18) / (whR2 + 1e-18))).toFloat() - layerHighBiasSmooth) * kLay
        if (wtL2 + wtR2 > 1e-12) layerTexBiasSmooth += ((10.0 * log10((wtL2 + 1e-18) / (wtR2 + 1e-18))).toFloat() - layerTexBiasSmooth) * kLay

        // ---------- Final rest composition: original dry + wet-only side boost + wet counter-weight
        // + v0.34 final-bus per-band balance servo (low-mid < 1.4 kHz / high > 1.4 kHz), makeup/rider.
        val glL = if (enableBalance) balance.finalLowGainL() else 1f
        val glR = if (enableBalance) balance.finalLowGainR() else 1f
        val ghL = if (enableBalance) balance.finalHighGainL() else 1f
        val ghR = if (enableBalance) balance.finalHighGainR() else 1f
        composeFinalRest(n, voiceWetTrim, highWetTrim, texWetTrim, dryBase, gSide, cbL, cbR, glL, glR, ghL, ghR, mk, g)
        if (captureV041 != null) captureAfterComposeV041(n, dryBase, voiceWetTrim, highWetTrim, texWetTrim, gSide)
        val restPeakFinal = restPeakFinalTmp
        val restPowFinal = restPowFinalTmp

        // v0.38 audit finding (D2 reclassified): V0.37 computed panGateT then forced quietGate = 1,
        // and this was an INTENTIONAL V0.37 design choice, documented in STEREO_BALANCE_V037.md.
        // The V0.36 movement gate froze/slowed the servo during gestures and left a -0.80 dB
        // centred DREAMSCAPE residual; re-enabling it in V0.38 (measured, kept in git history of
        // this branch) reproduced -0.68..-0.92 dB and degraded movement preservation. The servo
        // works on (out - in), so an intentional pan of the source is never recentred; measured
        // pans and stereo movement are preserved. The dead gate computation is removed and the
        // servo stays fully active (quietGate = 1); lastBalanceGate() reports 1.
        val quietGate = 1f
        val quietFinal = quietGate > 0.02f && (curOrbitMix > 0.02f || curWideMix > 0.02f)
        // v0.39: movement amplitude of the pan commands, used only to slow the bias estimate
        // during deliberate gestures (the correction is never frozen; no pan is recentred).
        val azMoveNow = max(abs(azApply), max(abs(azHighApply), abs(azAirApply)))
        val azMoveRate = max(abs(curAz - azBefore), max(abs(curAzHigh - azBeforeHigh), abs(curAzAir - azBeforeAir))) * AZ_TO_RAD * sampleRate / n

        // ---------- v0.33 look-ahead rest-bus peak limiter: gate + gain curve
        val kLimSlow = (1f - exp(-n.toDouble() / (sampleRate * REST_SLOW_TAU_S))).toFloat()
        limSlow2 += (restPowFinal / (2.0 * n) - limSlow2) * kLimSlow
        val slowRestRms = sqrt(limSlow2).toFloat()
        val gateOn = restPeakFinal > REST_HARD_GATE ||
            (restPeakFinal > REST_LIMIT_CEIL && restPeakFinal > REST_CREST_GATE * slowRestRms)
        if (!gateOn) restLimGatedBlocks++
        if (enableRestLimiter) computeRestGains(n, gateOn) else java.util.Arrays.fill(restLimGain, 0, n, 1f)
        // v0.37: look-ahead low-band limiter on the bass bus (pre-recombination), using the real
        // rest-bus contribution so only the low part of an over-ceiling sum is reduced. The
        // full-band true-peak guard stays the final safety net; bass transients no longer duck
        // the voice and the rest of the spectrum.
        if (enableLowLimiter) computeLowLimiterGains(n) else java.util.Arrays.fill(lowLimGain, 0, n, 1f)

        // ---------- v0.33 delayed output (bass + limited rest) + output measurements
        // v0.41: the extra width is reserved for deliberate SMART spatial movement (C) and is
        // zero at rest (fixed azimuth 0), so steady balance/focus stays governed by the exact dry
        // core and the single compensator. Source pan still fades it to 1.0 (A preserved).
        val gestureWidth = (azMoveRate / AZ_VEL_FULL_RAD_S).coerceIn(0f, 1f)
        val postSideWiden = DspMath.dbToGain(WET_SIDE_EXTRA_DB_V041 * sidePanScale * gestureWidth)
        renderDelayedAndMeasure(l, r, n, prevLowGuardGain, lowGuardGain, glL, glR, postSideWiden)
        val dCount = min(n, SNAP_SIZE)
        val dFrom = n - dCount
        for (i in 0 until dCount) { diagPreTpL[i] = l[dFrom + i]; diagPreTpR[i] = r[dFrom + i] }
        diagPreTpCount = dCount
        for (i in 0 until dCount) { diagLowLim[i] = lowLimGain[dFrom + i] }
        diagLowLimCount = dCount
        capturePreGuardV041(l, r, n)
        val tpBlockPeak = tpGuard.process(l, r, n)
        if (actCross) {
            // Crossfade the direct (un-delayed) stream into the processed output over 30 ms:
            // fg starts at 0 so the first sample continues the neutral stream exactly; the
            // processed path look-ahead (199 samples) fills during the ramp (no click, no gap).
            for (i in 0 until n) {
                if (actPos >= STARTUP_WET_SAMPLES) { actCross = false; break }
                val fg = (0.5 - 0.5 * kotlin.math.cos(Math.PI * actPos / STARTUP_WET_SAMPLES)).toFloat()
                val idx = ((totalBefore + i) and 511L).toInt()
                l[i] = bypL[idx] * (1f - fg) + l[i] * fg
                r[i] = bypR[idx] * (1f - fg) + r[i] * fg
                actPos++
            }
        }
        captureFinalV041(l, r, n)
        measureFinalV041(l, r, n)
        tStPreGuardL2 = mFinL2; tStPreGuardR2 = mFinR2
        tTpGuardActivePct = tpGuard.activePct()
        tTpGuardMaxRedDb = tpGuard.maxReductionDb()
        val finTot = mFinTot; val finSide2 = mFinSide2; val finL2 = mFinL2; val finR2 = mFinR2; val finLR = mFinLR
        val finHiL2 = mFinHiL2; val finHiR2 = mFinHiR2
        val outBass2 = mOutBass2; val outBody2 = mOutBody2; val outVoice2 = mOutVoice2
        // v0.41 single engine-bias compensator, measured per band (<1.4 kHz / >1.4 kHz) on the
        // pre-guard output against the original input. It learns only the residual bias B
        // (out − in − applied correction) when SMART is at rest; during deliberate spatial
        // movement (C) learning is frozen and the correction is held. An intentional source pan
        // (A) cancels in out − in and is never recentred. Closed loop, one block = 5.3 ms.
        if (enableBalance) balance.updateFinal(
            n, quietFinal, programme,
            inL2 - mInHiL2, inR2 - mInHiR2, mInHiL2, mInHiR2,
            finL2 - finHiL2, finR2 - finHiR2, finHiL2, finHiR2,
            finL2, finR2, quietGate, azMoveNow,
        )
        tResidualLowDb = if (enableBalance) balance.residualLow() else 0f
        tResidualHighDb = if (enableBalance) balance.residualHigh() else 0f
        val outPeak = max(mOutPeak, tpBlockPeak); val estPeak = max(mEstPeak, tpGuard.lastEstimatedPeak()); val lowPeakOut = mLowPeakOut; val restPeakOut = mRestPeakOut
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
        if (programme && wetPresent) engineBiasSmooth += ((outBal - inBal) - engineBiasSmooth) * kStat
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
        tAz = azApply; tAzHigh = azHighApply; tAzAir = azAirApply; tDist = effDist; tElev = curElev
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
        // v0.38 FIX: report the ITD really applied to the voice carrier (V0.37 reported 450 µs
        // while ITD_GAIN_VOICE was 0.0, i.e. no voice ITD at all).
        tItdUs = azApply * ITD_MAX_MS * 1000f * HRTF_MID * BinauralExpansionUnitV041.ITD_GAIN_VOICE
        tItdHighUs = azHighApply * ITD_MAX_MS_HIGH * 1000f * HRTF_HIGH
        tItdAirUs = azAirApply * ITD_MAX_MS_AIR * 1000f * HRTF_AIR
        tInJump = inJump
        tPreLimiterPeak = outPeak
        tEstimatedPeak = estPeak
        tWetGuardDb = sWetGuardDb
        tCoreGuardGain = 1f
        tBassGuardGain = lowGuardGain
        tVoiceConfidence = voiceSafe
        tMidWetScale = midWetScale
        tAppliedWetPower = sAppliedWetPow
        tAppliedVoiceWetTrim = voiceWetTrim
        tAppliedHighWetTrim = highWetTrim
        tAppliedTextureWetTrim = texWetTrim
        tPreLimiterLowPeak = lowPeakOut
        tPreLimiterRestPeak = restPeakOut
        tLowBlockPeak = sLowPeakBlock
        tLowSlowRms = sLowSlowRms
        tOrbitPeak = 0f
        tTexturePeak = 0f
        val blocksAfter = blocks + 1
        tRestLimMeanDb = (restLimGrSumDb / blocksAfter).toFloat()
        tRestLimActivePct = (100.0 * restLimActiveBlocks / blocksAfter).toFloat()
        tRestLimMaxRedDb = restLimMaxRedDb
        tRestLimGatedPct = (100.0 * restLimGatedBlocks / blocksAfter).toFloat()
        tWetBalanceDb = balance.wetBalanceDb
        tWetBalanceInstDb = balance.lastWetBalDb
        tBalanceCorrectionDb = cbNowDb
        tBalanceQuietPct = balance.quietPct()
        tBalanceActivePct = balance.activePct()
        tEngineBiasDb = engineBiasSmooth
        tLayerVoiceBiasDb = layerVoiceBiasSmooth
        tLayerHighBiasDb = layerHighBiasSmooth
        tLayerTextureBiasDb = layerTexBiasSmooth
        // v0.35: telemetry balance from the slow stationary sums (τ ~1 s), not from a 5 ms block
        // (per-block balance swings widely and is not representative of the audible balance).
        tInBalDb = if (stInL2 > 1e-15 && stInR2 > 1e-15) (10.0 * log10(stInL2 / stInR2)).toFloat().coerceIn(-30f, 30f) else 0f
        tFinalBalDb = if (stOutL2 > 1e-15 && stOutR2 > 1e-15) (10.0 * log10(stOutL2 / stOutR2)).toFloat().coerceIn(-30f, 30f) else 0f
        tInLowBalDb = balance.lastInLowBalDb; tInHighBalDb = balance.lastInHighBalDb
        tOutLowBalDb = balance.lastOutLowBalDb; tOutHighBalDb = balance.lastOutHighBalDb
        tBiasLowDb = balance.biasLowDb; tBiasHighDb = balance.biasHighDb
        tCorrLowDb = balance.corrLowDb; tCorrHighDb = balance.corrHighDb
        tFinalCorrActivePct = balance.finalActivePct(); tFinalQuietPct = balance.finalQuietPct()
        tVoiceMotionScale = voiceMotionScale
        captureSnapshot(l, r, n)
        blocks++
    }

    /**
     * Hot-path helper of [process]: pass 1 (LR4 bass split, band split, input measurements).
     * Arithmetic order is identical to v0.32. No allocation.
     */

    private var restRaw2Tmp = 0.0

    private var sTexWetTrim = 1f
    private var sHighWetTrim = 1f
    private var sVoiceWetTrim = 1f
    private var sWetGuardDb = 0f
    private var sAppliedWetPow = 0f
    private var sLowPeakBlock = 0f
    private var sLowSlowRms = 0f

    /** v0.39 CPU helper: slow rest trim + makeup/rider level (identical arithmetic to V0.38). */
    private fun computeRestMakeup(n: Int, restPeak: Float, sceneRaw2: Double, restRaw2: Double): Float {
        val scaledPeak = restPeak * restMakeup
        val needTrim = if (scaledPeak > 1e-6f) (REST_PEAK_CEIL / scaledPeak).coerceIn(REST_TRIM_FLOOR, 1f) else 1f
        restTrim = if (needTrim < restTrim) {
            smooth(restTrim, needTrim, (1f - exp(-n.toDouble() / (sampleRate * REST_TRIM_ATTACK_S))).toFloat())
        } else {
            smooth(restTrim, needTrim, (1f - exp(-n.toDouble() / (sampleRate * REST_TRIM_RELEASE_S))).toFloat())
        }
        val kSlow = (1f - exp(-n.toDouble() / (sampleRate * MAKEUP_SLOW_TAU_S))).toFloat()
        val kMk = (1f - exp(-n.toDouble() / (sampleRate * MAKEUP_TAU_S))).toFloat()
        if (sceneRaw2 > 1e-12) sceneSlow2 += (sceneRaw2 - sceneSlow2) * kSlow
        if (restRaw2 > 1e-12) restSlow2 += (restRaw2 - restSlow2) * kSlow
        if (restRaw2 > 1e-12) {
            val want = if (sceneSlow2 > 1e-12 && restSlow2 > 1e-12)
                sqrt(sceneSlow2 / restSlow2).toFloat().coerceIn(MAKEUP_MIN, MAKEUP_MAX) else 1f
            restMakeup = smooth(restMakeup, want, kMk)
        } else if (sceneSlow2 <= 1e-12 && restMakeup != 1f) {
            restMakeup = smooth(restMakeup, 1f, kMk)
        }
        if (!enableRider) { restMakeup = 1f; restTrim = 1f }
        return if (enableRider) restMakeup * restTrim else 1f
    }

    /** v0.39 CPU helper: transient-selective bass tamer (low band only, identical DSP to V0.38). */
    private fun updateBassGuard(n: Int): Float {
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
        sLowPeakBlock = lowPeakBlock
        sLowSlowRms = slowRmsBefore
        val isTransient = enableBassTamer && lowPeakBlock > BASS_TAMER_CEIL &&
            (slowRmsBefore < 1e-4f || lowPeakBlock > BASS_TAMER_CREST * slowRmsBefore)
        val lowTarget = if (isTransient) (BASS_TAMER_CEIL / lowPeakBlock).coerceIn(BASS_TAMER_FLOOR, 1f) else 1f
        var g = lowGuardGain
        g = if (lowTarget < g) lowTarget else {
            smooth(g, lowTarget, (1f - exp(-n.toDouble() / (sampleRate * BASS_TAMER_RELEASE_S))).toFloat())
        }
        val kLowSlow = (1f - exp(-n.toDouble() / (sampleRate * BASS_SLOW_TAU_S))).toFloat()
        lowSlow2 += (lowPowBlock - lowSlow2) * kLowSlow
        if (g < 0.9995f) {
            bassGuardActiveBlocks++
            val gdb = 20f * log10(max(g, 1e-3f))
            if (gdb < bassGuardMaxReductionDb) bassGuardMaxReductionDb = gdb
        }
        return g
    }

    /** v0.39 CPU helper: wet-guard level selection and trim smoothing (identical DSP to V0.38). */
    private fun updateWetGuardTrims(
        n: Int, prevTex: Float, prevHigh: Float, prevVoice: Float, lowFrom: Float, lowTo: Float,
        dryBase: Float, mk: Float, g: Float, gSide: Float, cbL: Float, cbR: Float, glueL: Float, glueR: Float,
        appOrbit: Float, appWide: Float, appAir: Float,
    ) {
        val kRel = (1f - exp(-n.toDouble() / (sampleRate * SPACE_TRIM_RELEASE_S))).toFloat()
        val chosenWet = chooseWetGuardLevel(n, prevTex, prevHigh, prevVoice,
            lowFrom, lowTo, dryBase, mk, g, gSide, cbL, cbR, glueL, glueR)
        val targetTex: Float; val targetHigh: Float; val targetVoice: Float
        when {
            chosenWet >= 0 -> {
                targetTex = WET_LEVELS[chosenWet][0]; targetHigh = WET_LEVELS[chosenWet][1]; targetVoice = WET_LEVELS[chosenWet][2]
            }
            chosenWet == -1 -> { targetTex = prevTex; targetHigh = prevHigh; targetVoice = prevVoice }
            else -> { targetTex = 1f; targetHigh = 1f; targetVoice = 1f }
        }
        val kAtk = (1f - exp(-n.toDouble() / (sampleRate * SPACE_TRIM_ATTACK_S))).toFloat()
        spaceTrim = smooth(prevTex, targetTex, if (targetTex < prevTex) kAtk else kRel)
        highTrim = smooth(prevHigh, targetHigh, if (targetHigh < prevHigh) kAtk else kRel)
        voiceTrim = smooth(prevVoice, targetVoice, if (targetVoice < prevVoice) kAtk else kRel)
        sTexWetTrim = spaceTrim
        sHighWetTrim = highTrim
        sVoiceWetTrim = voiceTrim
        val orbitPow = appOrbit * appOrbit
        val texPow = appWide * appWide + appAir * appAir
        val preGuardWetPow = orbitPow + texPow
        val appliedWetPow = orbitPow * (MID_POWER_SHARE * voiceTrim * voiceTrim + (1f - MID_POWER_SHARE) * highTrim * highTrim) +
            texPow * spaceTrim * spaceTrim
        val wetGuardDb = if (preGuardWetPow > 1e-9f && appliedWetPow > 1e-12f && appliedWetPow < preGuardWetPow - 1e-9f)
            10f * log10(appliedWetPow / preGuardWetPow) else 0f
        sWetGuardDb = wetGuardDb
        sAppliedWetPow = appliedWetPow
        if (wetGuardDb < -0.01f) {
            wetGuardActiveBlocks++
            if (wetGuardDb < wetGuardMaxReductionDb) wetGuardMaxReductionDb = wetGuardDb
        }
    }

    private fun buildWetAndMeasure(
        n: Int, dryBase: Float, voiceWetWeight: Float, highOrbitWeight: Float,
        wideWeightSlow: Float, airWeightSlow: Float, doReverb: Boolean,
    ): Float {
        var restRaw2 = 0.0
        var restPeak = 0f
        for (i in 0 until n) {
            val dL = dryBase * sceneL[i]; val dR = dryBase * sceneR[i]
            val vL = voiceWetWeight * orbML[i]; val vR = voiceWetWeight * orbMR[i]
            val hL = highOrbitWeight * orbHL[i]; val hR = highOrbitWeight * orbHR[i]
            var sL = wideWeightSlow * wideL[i] + airWeightSlow * orbAL[i]
            var sR = wideWeightSlow * wideR[i] + airWeightSlow * orbAR[i]
            if (doReverb) { sL += wetL[i]; sR += wetR[i] }
            if (vL.isFinite()) { wetVoiceL[i] = vL } else { wetVoiceL[i] = 0f }
            if (vR.isFinite()) { wetVoiceR[i] = vR } else { wetVoiceR[i] = 0f }
            if (hL.isFinite()) { wetHighL[i] = hL } else { wetHighL[i] = 0f }
            if (hR.isFinite()) { wetHighR[i] = hR } else { wetHighR[i] = 0f }
            if (!sL.isFinite()) sL = 0f
            if (!sR.isFinite()) sR = 0f
            val wfade = if (startupWetPos < STARTUP_WET_SAMPLES) {
                (0.5 - 0.5 * kotlin.math.cos(Math.PI * startupWetPos / STARTUP_WET_SAMPLES)).toFloat()
            } else 1f
            if (startupWetPos < STARTUP_WET_SAMPLES) startupWetPos++
            wetVoiceL[i] *= wfade; wetVoiceR[i] *= wfade
            wetHighL[i] *= wfade; wetHighR[i] *= wfade
            wetRestL[i] = sL * wfade; wetRestR[i] = sR * wfade
            val restL = dL + wetVoiceL[i] + wetHighL[i] + sL; val restR = dR + wetVoiceR[i] + wetHighR[i] + sR
            val al = abs(restL); val ar = abs(restR)
            if (al > restPeak) restPeak = al
            if (ar > restPeak) restPeak = ar
            restRaw2 += restL.toDouble() * restL + restR.toDouble() * restR
        }
        restRaw2Tmp = restRaw2
        return restPeak
    }

    private fun splitAndMeasure(l: FloatArray, r: FloatArray, n: Int, bassDelta: Float) {
        var inPeak = 0f
        var inJump = 0f
        var inL2 = 0.0; var inR2 = 0.0; var inSide2 = 0.0; var inLR = 0.0
        var inBass2 = 0.0; var inBody2 = 0.0; var inVoice2 = 0.0
        var inHiL2 = 0.0; var inHiR2 = 0.0
        var lowSplitL2 = 0.0; var lowSplitR2 = 0.0
        for (i in 0 until n) {
            var lv = l[i]; var rv = r[i]
            if (!lv.isFinite()) lv = 0f
            if (!rv.isFinite()) rv = 0f
            if (startupFadePos < STARTUP_FADE_SAMPLES) {
                val fg = (0.5 - 0.5 * kotlin.math.cos(Math.PI * startupFadePos / STARTUP_FADE_SAMPLES)).toFloat()
                lv *= fg; rv *= fg
                startupFadePos++
            }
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
            // v0.34: single 2nd-order HP for the input high band, identical to the output split
            // filter (restBalHP): out−in band balances then compare like with like.
            val hbL = inHiBalHPL.process(lv); val hbR = inHiBalHPR.process(rv)
            inHiL2 += hbL.toDouble() * hbL; inHiR2 += hbR.toDouble() * hbR

            val sl = bassHp2L.process(bassHp1L.process(lv))
            val sr2 = bassHp2R.process(bassHp1R.process(rv))
            sceneL[i] = sl; sceneR[i] = sr2
            val lpL = bassLpL.process(lv); val lpR = bassLpR.process(rv)
            val loL = bassLo2L.process(bassLo1L.process(lv))
            val loR = bassLo2R.process(bassLo1R.process(rv))
            lowOutL[i] = loL + bassDelta * lpL
            lowOutR[i] = loR + bassDelta * lpR
            val lsl = lowOutL[i].toDouble(); val lsr = lowOutR[i].toDouble()
            lowSplitL2 += lsl * lsl; lowSplitR2 += lsr * lsr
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
        mInHiL2 = inHiL2; mInHiR2 = inHiR2
        tStInL2 = inL2; tStInR2 = inR2
        tStLowSplitL2 = lowSplitL2; tStLowSplitR2 = lowSplitR2
    }

    /**
     * Hot-path helper of [process]: chooses the wet-guard level for this block. Returns the
     * WET_LEVELS index to apply, -1 to hold the previous trims (ducking would not lower the
     * peak), or -2 when no guard action is needed (trims release to 1). No allocation.
     */
    private fun chooseWetGuardLevel(
        n: Int, prevTex: Float, prevHigh: Float, prevVoice: Float, lowFrom: Float, lowTo: Float,
        dryBase: Float, mk: Float, g: Float, gSide: Float, cbL: Float, cbR: Float, glueL: Float, glueR: Float,
    ): Int {
        val basePeak = mixPeakV034(n, prevTex, prevTex, prevHigh, prevHigh, prevVoice, prevVoice,
            lowFrom, lowTo, dryBase, mk, g, gSide, cbL, cbR, glueL, glueR)
        if (basePeak > STAGE_HEADROOM) {
            var meeting = -1
            var bestLevel = -1
            var bestPeak = basePeak
            for (li in 1 until WET_LEVELS.size) {
                val lv = WET_LEVELS[li]
                if (lv[0] >= prevTex - 1e-4f && lv[1] >= prevHigh - 1e-4f && lv[2] >= prevVoice - 1e-4f) continue
                val p = mixPeakV034(n, prevTex, lv[0], prevHigh, lv[1], prevVoice, lv[2],
                    lowFrom, lowTo, dryBase, mk, g, gSide, cbL, cbR, glueL, glueR)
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
     * Pre-limiter peak of the full mix for a block whose layer trims ramp from the previous values
     * to the candidate values and whose low guard ramps from [lowFrom] to [lowTo]. The dry core is
     * fixed and the wet layers carry the v0.33 counter-weight ([cbL], [cbR]). No allocation.
     */
    private fun mixPeakV034(
        n: Int, texFrom: Float, texTo: Float, highFrom: Float, highTo: Float, voiceFrom: Float, voiceTo: Float,
        lowFrom: Float, lowTo: Float, dryBase: Float, mk: Float, g: Float, gSide: Float, cbL: Float, cbR: Float,
        glueL: Float, glueR: Float,
    ): Float {
        var peak = 0f
        for (i in 0 until n) {
            val fr = (i + 1).toFloat() / n
            val tt = texFrom + (texTo - texFrom) * fr
            val th = highFrom + (highTo - highFrom) * fr
            val tv = voiceFrom + (voiceTo - voiceFrom) * fr
            val lg = lowFrom + (lowTo - lowFrom) * fr
            val wl0 = tv * wetVoiceL[i] + th * wetHighL[i] + tt * wetRestL[i]
            val wr0 = tv * wetVoiceR[i] + th * wetHighR[i] + tt * wetRestR[i]
            // v0.34: dry gets the same symmetric side widening (power 0.90 of gSide) as in process(); the
            // conservative band-gain factor (glueL/R) bounds the peak.
            val gDrySide = 1f // v0.41: dry core keeps the original stereo image exactly
            val d0L = dryBase * sceneL[i]; val d0R = dryBase * sceneR[i]
            val dm = (d0L + d0R) * 0.5f; val ds = (d0L - d0R) * 0.5f * gDrySide
            val wm0 = (wl0 + wr0) * 0.5f; val ws0 = (wl0 - wr0) * 0.5f * gSide
            val rl = dm + ds + (wm0 + ws0) * cbL
            val rr = dm - ds + (wm0 - ws0) * cbR
            val a = abs(lowOutL[i] * lg + rl * mk * g * glueL)
            val b = abs(lowOutR[i] * lg + rr * mk * g * glueR)
            if (a > peak) peak = a
            if (b > peak) peak = b
        }
        return peak
    }


    private var restPeakFinalTmp = 0f
    private var restPowFinalTmp = 0.0

    private fun composeFinalRest(
        n: Int, voiceWetTrim: Float, highWetTrim: Float, texWetTrim: Float, dryBase: Float,
        gSide: Float, cbL: Float, cbR: Float, glL: Float, glR: Float, ghL: Float, ghR: Float,
        mk: Float, g: Float,
    ) {
        val gDrySide = 1f // v0.41: dry core keeps the original stereo image exactly
        var restPeakFinal = 0f
        var restPowFinal = 0.0
        var dryL2 = 0.0; var dryR2 = 0.0; var wvl2 = 0.0; var wvr2 = 0.0; var whl2 = 0.0; var whr2 = 0.0
        var wtl2 = 0.0; var wtr2 = 0.0; var wsl2 = 0.0; var wsr2 = 0.0; var spl2 = 0.0; var spr2 = 0.0
        for (i in 0 until n) {
            val wl0 = voiceWetTrim * wetVoiceL[i] + highWetTrim * wetHighL[i] + texWetTrim * wetRestL[i]
            val wr0 = voiceWetTrim * wetVoiceR[i] + highWetTrim * wetHighR[i] + texWetTrim * wetRestR[i]
            val d0L = dryBase * sceneL[i]; val d0R = dryBase * sceneR[i]
            val dm = (d0L + d0R) * 0.5f; val ds = (d0L - d0R) * 0.5f * gDrySide
            val wm0 = (wl0 + wr0) * 0.5f; val ws0 = (wl0 - wr0) * 0.5f * gSide
            val rl = dm + ds + (wm0 + ws0) * cbL
            val rr = dm - ds + (wm0 - ws0) * cbR
            val d0ld = d0L.toDouble(); val d0rd = d0R.toDouble()
            dryL2 += d0ld * d0ld; dryR2 += d0rd * d0rd
            val vL = voiceWetTrim * wetVoiceL[i]; val vR = voiceWetTrim * wetVoiceR[i]
            val hL = highWetTrim * wetHighL[i]; val hR = highWetTrim * wetHighR[i]
            val tL = texWetTrim * wetRestL[i]; val tR = texWetTrim * wetRestR[i]
            wvl2 += vL.toDouble() * vL; wvr2 += vR.toDouble() * vR
            whl2 += hL.toDouble() * hL; whr2 += hR.toDouble() * hR
            wtl2 += tL.toDouble() * tL; wtr2 += tR.toDouble() * tR
            val wsl = (wl0.toDouble() * wl0 + wm0.toDouble() * wm0) + 2.0 * wm0 * ws0
            wsl2 += wl0.toDouble() * wl0; wsr2 += wr0.toDouble() * wr0
            val spL = (dm + ds).toDouble() + wm0 + ws0; val spR = (dm - ds).toDouble() + wm0 - ws0
            spl2 += spL * spL; spr2 += spR * spR
            // Balance-audit tap: spatial mix (dry widened + guarded wet layers) BEFORE balance
            // correction, makeup and RMS rider.
            if (i < SNAP_SIZE) {
                diagSpatialL[i] = (dm + ds + wm0 + ws0) * cbL
                diagSpatialR[i] = (dm - ds + wm0 - ws0) * cbR
            }
            val hiL = restBalHPL.process(rl); val hiR = restBalHPR.process(rr)
            val loL = rl - hiL; val loR = rr - hiR
            val xl = (loL * glL + hiL * ghL) * mk * g
            val xr = (loR * glR + hiR * ghR) * mk * g
            wetL[i] = if (xl.isFinite()) xl else 0f
            wetR[i] = if (xr.isFinite()) xr else 0f
            val al = abs(wetL[i]); val ar = abs(wetR[i])
            if (al > restPeakFinal) restPeakFinal = al
            if (ar > restPeakFinal) restPeakFinal = ar
            restPowFinal += wetL[i].toDouble() * wetL[i] + wetR[i].toDouble() * wetR[i]
        }
        restPeakFinalTmp = restPeakFinal
        restPowFinalTmp = restPowFinal
        tStDryL2 = dryL2; tStDryR2 = dryR2
        tStWetVL2 = wvl2; tStWetVR2 = wvr2; tStWetHL2 = whl2; tStWetHR2 = whr2
        tStWetTL2 = wtl2; tStWetTR2 = wtr2; tStWetSumL2 = wsl2; tStWetSumR2 = wsr2
        tStSpatialL2 = spl2; tStSpatialR2 = spr2
        tStRestPreLimL2 = restPowFinal; tStRestPreLimR2 = restPowFinal
    }

    /**
     * Hot-path helper of [process]: v0.33 look-ahead rest-bus peak limiter gain curve.
     *
     * For each input sample t the required gain is ceil/|rest| when the gate is open and the
     * sample exceeds [REST_LIMIT_CEIL] (1 otherwise). The gain applied at output step t is the
     * minimum required gain over the last [REST_LOOKAHEAD]+1 input samples, smoothed by a one-pole
     * attack (0.5 ms) toward lower gain and a one-pole release (120 ms) toward 1. Because the
     * audio is delayed by [REST_LOOKAHEAD] samples in [renderDelayedAndMeasure], this is an exact
     * cross-block look-ahead. [gHist] keeps the required-gain window across blocks; [gHistCount]
     * counts entries below 1 so the sliding minimum costs nothing on non-limited samples.
     * Updates the telemetry accumulators. No allocation.
     */
    /**
     * v0.37 low-band look-ahead limiter gain curve (bass bus only). Mirrors the rest limiter:
     * required gain from each low sample, sliding minimum over the look-ahead window, one-pole
     * attack/release envelope. Applied to the delayed low bus in [renderDelayedAndMeasure].
     */
    private fun computeLowLimiterGains(n: Int) {
        val kAtk = (1f - exp(-1.0 / (sampleRate * LOW_ATTACK_S))).toFloat()
        val kRel = (1f - exp(-1.0 / (sampleRate * LOW_RELEASE_S))).toFloat()
        var limSum = 0.0
        var limMin = 1f
        var anyActive = false
        var env = lowLimEnv
        var pos = lowGHistPos
        var count = lowGHistCount
        var blockPeak = 0f
        var blockPow = 0.0
        for (i in 0 until n) {
            val a = lowOutL[i]; val b = lowOutR[i]
            val aa = abs(a); val bb = abs(b)
            if (aa > blockPeak) blockPeak = aa
            if (bb > blockPeak) blockPeak = bb
            blockPow += a.toDouble() * a + b.toDouble() * b
        }
        val slowBefore = sqrt(lowSlow2).toFloat()
        val kFast = (1f - exp(-n.toDouble() / (sampleRate * LOW_ONSET_TAU_S))).toFloat()
        lowFast2 += (blockPow / (2.0 * n) - lowFast2) * kFast
        val fastRms = sqrt(lowFast2).toFloat()
        val onsetTransient = fastRms > LOW_ONSET_RATIO * slowBefore
        lowSlowBlocks++
        // Purely transient-selective gate on the smoothed (τ 0.3 s) low-band RMS: a steady bass
        // tone (crest ≈ 1.41) never opens it, kicks/transients do. There is NO hard level gate:
        // a loud but compressed master keeps its bass untouched, only genuine low-crest transients
        // are shaved. The first 120 blocks (~0.64 s) are left to the final guard while the slow
        // RMS initialises (no startup pump on a sustained bass tone).
        val gateOn = lowSlowBlocks >= 120 && slowBefore > 1e-4f && blockPeak > LOW_CREST_GATE * slowBefore && onsetTransient
        for (i in 0 until n) {
            var gReq = 1f
            if (gateOn) {
                // Low contribution after the existing transient tamer, and rest contribution after
                // its own look-ahead limiter (rest bus was composed into wetL/wetR).
                val la = lowOutL[i] * lowGuardGain; val lb = lowOutR[i] * lowGuardGain
                val ra = wetL[i] * restLimGain[i]; val rb = wetR[i] * restLimGain[i]
                val sa = la + ra; val sb = lb + rb
                val restPeak = max(abs(ra), abs(rb))
                // Only when the low band DOMINATES the over-ceiling sum (bass transient or
                // bass-heavy kick). If the rest/voice bus dominates the peak, shaving the bass
                // would cost much bass power for little peak relief: leave bass untouched and
                // let the final guard handle that peak. If the rest alone exceeds the ceiling,
                // limiting the low bus cannot fix it either.
                if (restPeak < LOW_MIX_CEIL) {
                    // v0.39 diagnostic: a candidate relaxation (acting whenever the low band could
                    // fix the sum, without the 0.85 dominance ratio) was measured on the controlled
                    // bench (docs/BASS_VOCAL_STABILITY_V039.md): it cut bass ~0.2–0.4 dB on kicks
                    // for <= 0.04 dB less voice ducking and no p05 gain. Rejected; V0.38 dominance
                    // condition kept so bass transients stay local and bass power is preserved.
                    if (abs(sa) > LOW_MIX_CEIL && abs(la) > 1e-5f && abs(la) > 0.85f * abs(ra)) {
                        val ga = ((LOW_MIX_CEIL - abs(ra)) / abs(la)).coerceIn(0f, 1f)
                        if (ga < gReq) gReq = ga
                    }
                    if (abs(sb) > LOW_MIX_CEIL && abs(lb) > 1e-5f && abs(lb) > 0.85f * abs(rb)) {
                        val gb = ((LOW_MIX_CEIL - abs(rb)) / abs(lb)).coerceIn(0f, 1f)
                        if (gb < gReq) gReq = gb
                    }
                }
            }
            if (lowGHist[pos] < 1f) count--
            lowGHist[pos] = gReq
            if (gReq < 1f) count++
            pos++
            if (pos >= LOW_GH_SIZE) pos = 0
            var gWin = 1f
            if (count > 0) {
                for (k in 0 until LOW_GH_SIZE) {
                    val v = lowGHist[k]
                    if (v < gWin) gWin = v
                }
            }
            env = if (gWin < env) env + (gWin - env) * kAtk else env + (1f - env) * kRel
            if (env < LOW_LIMIT_FLOOR) env = LOW_LIMIT_FLOOR
            if (env > 1f) env = 1f
            lowLimGain[i] = env
            limSum += 20.0 * log10(max(env, 1e-3f))
            if (env < limMin) limMin = env
            if (env <= ACTIVE_GAIN) anyActive = true
        }
        lowLimEnv = env
        lowGHistPos = pos
        lowGHistCount = count
        lowLimGrSumDb += limSum / n
        if (anyActive) {
            val minDb = 20f * log10(max(limMin, 1e-3f))
            lowLimActiveBlocks++
            if (minDb < lowLimMaxRedDb) lowLimMaxRedDb = minDb
        }
    }

    private fun computeRestGains(n: Int, gateOn: Boolean) {
        val kAtk = (1f - exp(-1.0 / (sampleRate * REST_ATTACK_S))).toFloat()
        val kRel = (1f - exp(-1.0 / (sampleRate * REST_RELEASE_S))).toFloat()
        var limSum = 0.0
        var limMin = 1f
        var anyActive = false
        var env = restLimEnv
        var pos = gHistPos
        var count = gHistCount
        for (i in 0 until n) {
            val m = max(abs(wetL[i]), abs(wetR[i]))
            val gReq = if (gateOn && m > REST_LIMIT_CEIL) REST_LIMIT_CEIL / m else 1f
            if (gHist[pos] < 1f) count--
            gHist[pos] = gReq
            if (gReq < 1f) count++
            pos++
            if (pos >= GH_SIZE) pos = 0
            var gWin = 1f
            if (count > 0) {
                for (k in 0 until GH_SIZE) {
                    val v = gHist[k]
                    if (v < gWin) gWin = v
                }
            }
            env = if (gWin < env) env + (gWin - env) * kAtk else env + (1f - env) * kRel
            if (env < REST_LIMIT_FLOOR) env = REST_LIMIT_FLOOR
            if (env > 1f) env = 1f
            restLimGain[i] = env
            limSum += 20.0 * log10(max(env, 1e-3f))
            if (env < limMin) limMin = env
            if (env <= ACTIVE_GAIN) anyActive = true
        }
        restLimEnv = env
        gHistPos = pos
        gHistCount = count
        restLimGrSumDb += limSum / n
        if (anyActive) {
            val minDb = 20f * log10(max(limMin, 1e-3f))
            restLimActiveBlocks++
            if (minDb < restLimMaxRedDb) restLimMaxRedDb = minDb
        }
    }

    /**
     * Hot-path helper of [process]: v0.33 delayed output. Reads the rest and low samples written
     * [REST_LOOKAHEAD] iterations earlier (the rest is multiplied by the look-ahead limiter gain
     * [restLimGain], the low bus is never limited), writes the current low (with its sample-linear
     * tamer ramp) and rest samples into the delay lines, writes the final output into l/r and
     * measures it. Results in the m* scratch fields. No allocation.
     */
    private fun renderDelayedAndMeasure(l: FloatArray, r: FloatArray, n: Int, lowFrom: Float, lowTo: Float, balLowL: Float, balLowR: Float, postSideWiden: Float) {
        var finTot = 0.0; var finSide2 = 0.0; var finL2 = 0.0; var finR2 = 0.0; var finLR = 0.0
        var finHiL2 = 0.0; var finHiR2 = 0.0
        var outBass2 = 0.0; var outBody2 = 0.0; var outVoice2 = 0.0
        var outPeak = 0f; var estPeak = 0f; var lowPeakOut = 0f; var restPeakOut = 0f
        var prevA = 0f; var prevB = 0f
        var rawTot = 0.0; var rawSide2 = 0.0
        var lowPreL2 = 0.0; var lowPreR2 = 0.0; var lowPostL2 = 0.0; var lowPostR2 = 0.0
        var restPreL2 = 0.0; var restPreR2 = 0.0; var restPostL2 = 0.0; var restPostR2 = 0.0
        val capR = captureV041; val capOff = if (capR != null && capR.cursor < capR.blocks) capR.cursor * capR.block else -1
        val g2 = postSideWiden * postSideWiden
        val sf = widthLastSideFrac.coerceIn(0f, 0.45f)
        val midTarget = if (postSideWiden > 1.0001f && sf > 1e-5f) {
            sqrt(((1f - g2 * sf) / (1f - sf)).coerceIn(0.5625f, 1f))
        } else 1f
        widthMidGain += (midTarget - widthMidGain) * 0.25f
        val midGainNow = widthMidGain
        var pos = dlPos
        for (i in 0 until n) {
            val fr = (i + 1).toFloat() / n
            val lg = lowFrom + (lowTo - lowFrom) * fr
            val dRestL = dlRestL[pos]; val dRestR = dlRestR[pos]
            val dLowL = dlLowL[pos]; val dLowR = dlLowR[pos]
            dlRestL[pos] = wetL[i]; dlRestR[pos] = wetR[i]
            // v0.35: the low-band balance correction covers the WHOLE low band (bass + rest low),
            // so the balance shift produced by the correction equals corrLowDb exactly.
            dlLowL[pos] = lowOutL[i] * lg * balLowL; dlLowR[pos] = lowOutR[i] * lg * balLowR
            pos++
            if (pos >= DL_SIZE) pos = 0
            val lim = restLimGain[i]
            val limLow = lowLimGain[i]
            val left = dRestL * lim; val right = dRestR * lim
            val lowL2 = dLowL * limLow; val lowR2 = dLowR * limLow
            // v0.41 equal-power M/S width morph AFTER the rest/low limiters and BEFORE the
            // true-peak guard. The side gain rises (g) while the mid is reduced analytically so
            // that L² + R² is preserved sample by sample: widening during gestures changes L/R
            // balance (movement, width) but does NOT modulate total voice/bass-band energy. The
            // limiter/rider sidechain is upstream; the lift is zero at rest (fixed azimuth) and
            // fades to 1.0 with source pan (A preserved). TP guard still protects the final output.
            val rawA = lowL2 + left; val rawB = lowR2 + right
            val mid = (rawA + rawB) * 0.5f
            val side = (rawA - rawB) * 0.5f
            // Block-constant (slowly smoothed) equal-power M/S morph: the mid gain is computed
            // once per block from the previous block's RAW (pre-morph) side fraction, so no feedback
            // and NO per-sample
            // sqrt/nonlinearity (no harmonic/IMD generation). L²+R² is preserved on block average
            // while the side/mid ratio follows the azimuth movement.
            rawSide2 += side.toDouble() * side
            rawTot += rawA.toDouble() * rawA + rawB.toDouble() * rawB
            val a = mid * midGainNow + postSideWiden * side
            val b = mid * midGainNow - postSideWiden * side
            l[i] = a; r[i] = b
            val dpl = dLowL.toDouble(); val dpr = dLowR.toDouble(); lowPreL2 += dpl * dpl; lowPreR2 += dpr * dpr
            val lpl = lowL2.toDouble(); val lpr = lowR2.toDouble(); lowPostL2 += lpl * lpl; lowPostR2 += lpr * lpr
            val dll = dRestL.toDouble(); val dlr = dRestR.toDouble(); restPreL2 += dll * dll; restPreR2 += dlr * dlr
            val rll = left.toDouble(); val rlr = right.toDouble(); restPostL2 += rll * rll; restPostR2 += rlr * rlr
            if (capOff >= 0) {
                capR!!.lowPostLimL[capOff + i] = lowL2; capR.lowPostLimR[capOff + i] = lowR2
                capR.restPostLimL[capOff + i] = left; capR.restPostLimR[capOff + i] = right
            }
            val aa = abs(a); val ab = abs(b)
            if (aa > outPeak) outPeak = aa
            if (ab > outPeak) outPeak = ab
            val alow = max(abs(lowL2), abs(lowR2)); if (alow > lowPeakOut) lowPeakOut = alow
            val arest = max(abs(left), abs(right)); if (arest > restPeakOut) restPeakOut = arest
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
            val fhL = outBalHiL.process(a).toDouble(); val fhR = outBalHiR.process(b).toDouble()
            finHiL2 += fhL * fhL; finHiR2 += fhR * fhR
            val obl = outBassLpL.process(a); val obr = outBassLpR.process(b)
            outBass2 += obl.toDouble() * obl + obr.toDouble() * obr
            val bhpL = bodyHpL.process(a); val bhpR = bodyHpR.process(b)
            val blpL = bodyLpL.process(bhpL); val blpR = bodyLpR.process(bhpR)
            outBody2 += blpL.toDouble() * blpL + blpR.toDouble() * blpR
            val ovL = outVoiceLpL.process(outVoiceHpL.process(a)); val ovR = outVoiceLpR.process(outVoiceHpR.process(b))
            outVoice2 += ovL.toDouble() * ovL + ovR.toDouble() * ovR
        }
        dlPos = pos
        widthLastSideFrac = if (rawTot > 1e-12) (2.0 * rawSide2 / rawTot).toFloat().coerceIn(0f, 0.45f) else 0f
        mFinTot = finTot; mFinSide2 = finSide2; mFinL2 = finL2; mFinR2 = finR2; mFinLR = finLR
        mFinHiL2 = finHiL2; mFinHiR2 = finHiR2
        mOutBass2 = outBass2; mOutBody2 = outBody2; mOutVoice2 = outVoice2
        mOutPeak = outPeak; mEstPeak = estPeak; mLowPeakOut = lowPeakOut; mRestPeakOut = restPeakOut
        tStLowPreLimL2 = lowPreL2; tStLowPreLimR2 = lowPreR2
        tStLowPostLimL2 = lowPostL2; tStLowPostLimR2 = lowPostR2
        tStRestPreLimL2 = restPreL2; tStRestPreLimR2 = restPreR2
        tStRestPostLimL2 = restPostL2; tStRestPostLimR2 = restPostR2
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

    private fun sidePanScaleFrom(panDb: Float): Float {
        val amt = ((abs(panDb) - SIDE_PAN_START_DB) / (SIDE_PAN_FULL_DB - SIDE_PAN_START_DB)).coerceIn(0f, 1f)
        return 1f - SIDE_PAN_MAX_REDUCTION * amt
    }

    private fun smooth(cur: Float, target: Float, k: Float): Float {
        if (!target.isFinite()) return cur
        val next = cur + (target - cur) * k
        return if (abs(target - next) < 1e-4f) target else next
    }

    /** v0.36 diagnostic: copies the last rendered samples BEFORE the true-peak guard. */
    fun copyPreTruePeakSnapshot(destL: FloatArray, destR: FloatArray): Int {
        val n = min(diagPreTpCount, min(destL.size, destR.size))
        for (i in 0 until n) { destL[i] = diagPreTpL[i]; destR[i] = diagPreTpR[i] }
        return n
    }

    /** Balance-audit taps (last block). Returns the number of frames copied. */
    fun copySplitLowTap(destL: FloatArray, destR: FloatArray): Int {
        val n = min(diagTapCount, min(destL.size, destR.size))
        for (i in 0 until n) { destL[i] = diagLowBandL[i]; destR[i] = diagLowBandR[i] }
        return n
    }
    fun copySplitDryTap(destL: FloatArray, destR: FloatArray): Int {
        val n = min(diagTapCount, min(destL.size, destR.size))
        for (i in 0 until n) { destL[i] = diagDryL[i]; destR[i] = diagDryR[i] }
        return n
    }
    fun copySpatialMixTap(destL: FloatArray, destR: FloatArray): Int {
        val n = min(diagTapCount, min(destL.size, destR.size))
        for (i in 0 until n) { destL[i] = diagSpatialL[i]; destR[i] = diagSpatialR[i] }
        return n
    }

    /** v0.37 diagnostic: copies the low-band look-ahead limiter gain of the last block. */
    fun copyLowLimiterGainSnapshot(dest: FloatArray): Int {
        val n = min(diagLowLimCount, dest.size)
        for (i in 0 until n) dest[i] = diagLowLim[i]
        return n
    }

    /** Copies the last rendered samples (both channels). Returns the number of frames copied. */
    fun copySnapshot(destL: FloatArray, destR: FloatArray): Int {
        val n = min(snapCount, min(destL.size, destR.size))
        for (i in 0 until n) { destL[i] = snapL[i]; destR[i] = snapR[i] }
        return n
    }

    /** Control-thread snapshot of the telemetry (allocates; never call on the audio thread). */
    fun telemetry(): StageTelemetryV035 {
        val n = snapCount
        val sl = FloatArray(n); val sr = FloatArray(n)
        for (i in 0 until n) { sl[i] = snapL[i]; sr[i] = snapR[i] }
        val base = StageTelemetryV033(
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
            wetBalanceDb = tWetBalanceDb, wetBalanceInstDb = tWetBalanceInstDb, balanceCorrectionDb = tBalanceCorrectionDb,
            balanceQuietPct = tBalanceQuietPct, balanceActivePct = tBalanceActivePct, engineBiasDb = tEngineBiasDb,
            layerVoiceBiasDb = tLayerVoiceBiasDb, layerHighBiasDb = tLayerHighBiasDb, layerTextureBiasDb = tLayerTextureBiasDb,
            restLimiterGatedPct = tRestLimGatedPct,
            snapshotL = sl, snapshotR = sr,
        )
        return StageTelemetryV035(
            base = base, finalBalanceDb = tFinalBalDb, inputBalanceDb = tInBalDb,
            inLowBalDb = tInLowBalDb, inHighBalDb = tInHighBalDb, outLowBalDb = tOutLowBalDb, outHighBalDb = tOutHighBalDb,
            biasLowDb = tBiasLowDb, biasHighDb = tBiasHighDb, corrLowDb = tCorrLowDb, corrHighDb = tCorrHighDb,
            finalCorrectionActivePct = tFinalCorrActivePct, finalQuietPct = tFinalQuietPct,
            voiceMotionScale = tVoiceMotionScale,
            voiceLevelAgcDb = tVoiceAgcDb, truePeakGuardActivePct = tTpGuardActivePct, truePeakGuardMaxRedDb = tTpGuardMaxRedDb,
            balanceResidualLowDb = tResidualLowDb, balanceResidualHighDb = tResidualHighDb,
        )
    }

    // Extra v0.34 fast accessors
    fun lastFinalBalanceDb(): Float = tFinalBalDb
    fun lastInputBalanceDb(): Float = tInBalDb
    fun lastFinalCorrectionLowDb(): Float = tCorrLowDb
    fun lastFinalCorrectionHighDb(): Float = tCorrHighDb
    fun lastEngineBiasLowDb(): Float = tBiasLowDb
    fun lastEngineBiasHighDb(): Float = tBiasHighDb
    fun lastVoiceMotionScale(): Float = tVoiceMotionScale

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
    /** v0.39 diagnostic only: TP guard minimum gain in the last processed block. */
    fun lastTpGuardGain(): Float = tpGuard.lastBlockMinGain()
    fun lastWetGuardDb(): Float = tWetGuardDb
    fun lastBassGuardGain(): Float = tBassGuardGain
    fun lastPreLimiterPeak(): Float = tPreLimiterPeak
    fun lastBalanceCorrectionDb(): Float = tBalanceCorrectionDb
    fun lastWetBalanceDb(): Float = tWetBalanceDb
    fun lastRestLimiterMeanDb(): Float = tRestLimMeanDb
    // v0.37 low-band limiter telemetry (control thread / tests).
    /** v0.38 diagnostic: movement-aware gate really applied to the final-bus balance servo. */
    fun lastBalanceGate(): Float = balance.lastGate
    /** v0.41 diagnostic: side-boost scale applied for the current source pan (1 = full, 0.2 min). */
    fun lastSidePanScale(): Float = tSidePanScale
    fun lastSourcePanDb(): Float = sourcePanDb
    /** v0.39 diagnostic: bias-estimate movement blend (0 = rest, 1 = gesture). */
    fun lastBalanceMove(): Float = balance.lastBiasMove
    fun lowLimiterActivePct(): Float = if (blocks == 0L) 0f else (100.0 * lowLimActiveBlocks / blocks).toFloat()
    /** v0.38 diagnostic: blocks with any guard reduction (>= 0.05 dB), control thread only. */
    fun truePeakGuardTouchedPct(): Float = tpGuard.touchedPct()
    fun lowLimiterMaxRedDb(): Float = lowLimMaxRedDb
    fun lowLimiterMeanDb(): Float = if (blocks == 0L) 0f else (lowLimGrSumDb / blocks).toFloat()
}
