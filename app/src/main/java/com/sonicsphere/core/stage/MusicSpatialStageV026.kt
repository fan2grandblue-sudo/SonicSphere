package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.dsp.Biquad
import com.sonicsphere.core.dsp.DspMath
import com.sonicsphere.core.dsp.FilterType
import com.sonicsphere.core.dsp.OnePole
import com.sonicsphere.core.dsp.ReverbUnit
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v0.26 — true 3D spatial perception stage (audio thread: no allocation, no lock, no I/O).
 *
 * It transforms the MUSIC signal itself (stereo in, stereo out) to make a scene that can be
 * perceived with eyes closed. Inserted once in [com.sonicsphere.core.engine.EngineCore] on the
 * music path (after the user's preset layers, before the dynamics / final limiter) and driven by
 * an immutable [SpatialDirectiveV026] computed at ~20 Hz on the control thread.
 *
 * Architecture (100 % wet on the music, no parallel blend, no synthetic source, no added sound):
 *
 *   A. Decomposition (complementary, exact reconstruction):
 *        M = (L+R)/2, S = (L-R)/2
 *        bass < 180 Hz: LP2 for the dry cut (core = m + (bassF-1)*LP2, exact when bassF=1) and
 *        HP4 (Linkwitz-Riley) for every bass-free material (send, reflections, pseudo-spread)
 *        side: 4th-order Linkwitz-Riley crossovers at 180 Hz (bass / field) and 1.4 kHz
 *      The bass band is NEVER widened, panned, reflected or reverberated: it stays centred and
 *      dry (punch, mono compatibility, no low-frequency boom added by the room).
 *
 *   B. Durable centre ("dry core"): bass mid + low-mid mid + high mid stay in the centre,
 *      sample-aligned, unfiltered. This is the voice / kick / snare core: it is never widened,
 *      never panned and never sent to the air filter. Vocal protection therefore does not have
 *      to clamp the scene: the lead stays anchored at the centre while the scene moves around.
 *
 *   C. Spatial field (the content that lives around the centre):
 *        Sf = gLm * lmS + gH * hS + spread * decorrelator(0.60*hM + 0.25*lmM)
 *      - width: gLm = 1 + width * 0.60, gH = 1 + width * 1.50 (side bands only, capped at
 *        MAX_SIDE_GAIN 2.5; the mid is untouched -> pure opening of the stereo/ambient content,
 *        up to +8.0 dB on the side energy above 1.4 kHz, no level increase of the centre);
 *      - spread: a time-dispersed (2 all-pass, magnitude-flat) copy of the mid high band is
 *        added to the field: narrow/mono masters get a wide, decorrelated scene without
 *        touching the centre; reduced (not zeroed) under vocal protection;
 *      - the field is a pure side pair (fL = +Sf, fR = -Sf) when the azimuth is 0.
 *
 *   D. Binaural field position (azimuth -1..+1, Focus / Orbit):
 *        constant-power ILD (AZ_ILD_DB = 1.2 dB of power ratio at |azimuth| = 1, on top of the
 *        head shadow below), ITD by fractional delay of the far channel of the field (up to
 *        0.42 ms), head shadow (one-pole LP 16 kHz -> 2.2 kHz on the far channel of the field,
 *        which adds a frequency-dependent ILD on the highs). Cues apply to
 *        the FIELD only (the dry centre does not move): the lead keeps its position while the
 *        surrounding scene shifts left/right with real ITD + ILD + spectral cues.
 *        narrowFocus (Focus Engine level 2) positions only the high-band field (> 1.4 kHz).
 *
 *   E. Depth (direct / diffuse ratio, distance):
 *        - 7 early reflections (11.7..58.7 ms, alternating L/R, one-pole LP 4.8 kHz, cross-fed)
 *          from the bass-free post-widening signal (amount up to 0.62);
 *        - shared Freeverb reverb fed by the bass-free signal (high-passed send: the room never
 *          receives the bass, so it cannot add low-frequency energy) with a requested wet level
 *          in dB relative to the send (DIRECTOR ~-24 dB .. CINEMATIC ~-8 dB);
 *        - air absorption on the field only (one-pole LP 17 kHz -> 5.2 kHz with depth): far
 *          elements get duller, the dry centre stays crisp.
 *
 *   F. Audio-thread guardian: slow RMS rider to the input RMS (0.5 s, gain 0.82..1.25), output
 *      peak trim (0.985 FS, hard guarantee <= 0.998 FS), peak-excess effect reduction (> 1.60x
 *      the held input-peak envelope above 0.6 FS). No automatic width clamp: the control-thread Audio Quality
 *      Guardian watches side share, correlation and L/R drift and only acts when limits are
 *      crossed.
 *
 *   G. Bass: bassTrimDb <= 0 only (never a boost), applied to the whole bass band (mid and
 *      side together, so the low-band L/R balance is unchanged); the bass is never widened,
 *      panned, reflected or sent to the room.
 *
 * Neutral state: inactive directive or every parameter ~0 -> bit-exact passthrough. Reverb tail
 * drains to exact silence. Parameter smoothing: one-pole 120 ms per block.
 */
class MusicSpatialStageV026(private val sampleRate: Int, private val maxFrames: Int = 2048) {
    companion object {
        const val SNAP_SIZE = 256
        const val BASS_SPLIT_HZ = 180f
        const val HIGH_SPLIT_HZ = 1400f
        const val WIDTH_GAIN_LM = 0.60f
        const val WIDTH_GAIN_H = 1.50f
        const val MAX_SIDE_GAIN = 2.5f
        const val SPREAD_GAIN = 2.20f
        const val SPREAD_H_MID = 0.80f
        const val SPREAD_H_LM = 0.30f
        const val SPREAD_MAX = 0.50f
        const val VOICE_SPREAD_MAX = 0.12f
        const val VOICE_SEND_SCALE = 0.55f
        const val AZ_ILD_DB = 1.2f
        const val AZ_ITD_MS = 0.42f
        const val AZ_SHADOW_NEAR_HZ = 16000f
        const val AZ_SHADOW_FAR_HZ = 2200f
        const val AIR_NEAR_HZ = 17000f
        const val AIR_FAR_HZ = 5200f
        const val REFL_AMT = 0.50f
        const val REFL_SPREAD_AMT = 0.14f
        const val REFL_MAX = 0.62f
        const val REFL_LP_HZ = 4800f
        const val REVERB_MAX_DB = 0f
        /** Measured wet/send gain of the ReverbUnit (gain 1.0): DIRECTOR / CINEMATIC / DREAMSCAPE rooms. */
        const val REVERB_UNIT_DIRECTOR_DB = 0.9f
        const val REVERB_UNIT_CINE_DB = 2.6f
        const val REVERB_UNIT_DREAM_DB = 2.9f
        const val REVERB_MIN_DB = -60f
        const val OUT_CEILING = 0.985f
        const val HARD_CEILING = 0.998f
        const val PARAM_TAU_S = 0.120f
        const val RMS_TAU_S = 0.500f
        /** Loudness rider floor: the centre never drops more than 1.7 dB to pay for the side. */
        const val RMS_MIN_GAIN = 0.82f
        /** Loudness rider ceiling: +2 dB, only to restore loudness lost to the peak limiter. */
        const val RMS_MAX_GAIN = 1.25f
        const val RMS_DELTA_TAU_S = 0.400f
        /** Time constant of the side-share / correlation telemetry read by the guardian. */
        const val STAT_TAU_S = 0.350f
        /**
         * Time constant of the side/mid projection used by the widening: only the part of the side
         * that is NOT correlated with the mid is widened (balance-neutral width, no image shift).
         */
        const val PROJ_TAU_S = 0.600f
        const val DRIFT_TAU_S = 1.500f
        const val PEAK_EXCESS_GUARD = 1.60f
        private const val SQRT2 = 1.41421356f
        private const val REFL_RING = 8192
        private const val DELAY_RING = 128
        private val REFL_TAPS_MS = floatArrayOf(11.7f, 17.3f, 23.1f, 29.9f, 37.3f, 47.1f, 58.7f)
        // L taps (0,2,4,6) and R taps (1,3,5) are scaled to EQUAL energy (sum of squares 1.964):
        // a deterministic reflection pattern must not lean the stereo image left or right.
        private val REFL_TAPS_GAIN = floatArrayOf(1.00f, 1.058f, 0.76f, 0.769f, 0.52f, 0.505f, 0.34f)
    }

    /** First-order Schroeder all-pass with fractional-free integer delay (magnitude-flat phase dispersion). */
    private class AllPass(delay: Int, private val g: Float) {
        private val buf = FloatArray(max(2, delay))
        private var pos = 0
        fun process(x: Float): Float {
            val d = buf[pos]
            val v = x + g * d
            buf[pos] = v
            pos++; if (pos >= buf.size) pos = 0
            return d - g * v
        }
        fun reset() { java.util.Arrays.fill(buf, 0f); pos = 0 }
    }

    // Bass split at 180 Hz.
    //  - Dry centre: bassM (LP2) low-pass + exact complement -> core = m + (bassF - 1) * LP2(m),
    //    which is bit-exact m when the bass trim is 0 dB (no phase rotation of the bass at all).
    //  - Bass-free material (room send, early reflections, pseudo-spread): freeM = HP4(m), a
    //    4th-order Linkwitz-Riley high-pass (-38 dB at 60 Hz, -16 dB at 120 Hz, -6 dB at 180 Hz).
    //    The side uses the LR4 crossover directly: bS = LP4(s) (unpanned bass), restS = HP4(s).
    //  - Side low-mid / high crossover at 1.4 kHz: 4th-order Linkwitz-Riley LP4 / HP4.
    private val bassMLp = Biquad()
    private val bassMHp1 = Biquad(); private val bassMHp2 = Biquad()
    private val bassSLp1 = Biquad(); private val bassSLp2 = Biquad()
    private val bassSHp1 = Biquad(); private val bassSHp2 = Biquad()
    private val highM = Biquad()
    private val hpS1 = Biquad(); private val hpS2 = Biquad()
    private val lpS1 = Biquad(); private val lpS2 = Biquad()
    private val airL = OnePole(); private val airR = OnePole()
    private val farShadowL = OnePole(); private val farShadowR = OnePole()
    private val reflLpL = OnePole(); private val reflLpR = OnePole()
    private var lastAirCut = -1f; private var lastShadowCut = -1f

    private val spreadAp1 = AllPass((0.0041f * sampleRate).toInt(), 0.62f)
    private val spreadAp2 = AllPass((0.0090f * sampleRate).toInt(), -0.52f)

    private val reflBuf = FloatArray(REFL_RING)
    private var reflPos = 0
    private val reflDelays = IntArray(REFL_TAPS_MS.size) { k ->
        (REFL_TAPS_MS[k] * 0.001f * sampleRate).toInt().coerceIn(1, REFL_RING - 2)
    }

    private val delayRing = FloatArray(DELAY_RING)
    private var delayPos = 0
    private var maxItdSamples = (AZ_ITD_MS * 0.001f * sampleRate).coerceIn(0.5f, (DELAY_RING - 4).toFloat())

    private val reverb = ReverbUnit(sampleRate, maxFrames)
    private val sendBuf = FloatArray(maxFrames)
    private val wetL = FloatArray(maxFrames)
    private val wetR = FloatArray(maxFrames)
    private val fieldL = FloatArray(maxFrames)
    private val fieldR = FloatArray(maxFrames)
    private var tailEnergy = 0f

    // Smoothed parameters really applied (reported by telemetry).
    private var curWidth = 0f
    private var curDepth = 0f
    private var curAzimuth = 0f
    private var curSpread = 0f
    private var curNarrow = 0f
    private var curBassDb = 0f
    private var curReverbDb = REVERB_MIN_DB
    private var curStyle = AtmosphereStyle.DIRECTOR

    // Guardian state (audio thread).
    private var guardScale = 1f
    private var outTrim = 1f
    private var rmsGain = 1f
    private var driftDb = 0f
    private var rmsDeltaSmoothDb = 0f
    private var inPeakEnv = 0f
    private var wasActive = false

    // Telemetry (volatile, read by the control thread).
    @Volatile private var activeFlag = false
    @Volatile private var blocks = 0L
    @Volatile private var guardianReductions = 0L
    @Volatile private var neutralBlocks = 0L
    @Volatile private var trimmedBlocks = 0L
    @Volatile private var inputClipping = false
    @Volatile private var tAppliedWidth = 0f
    @Volatile private var tAppliedDepth = 0f
    @Volatile private var tAppliedAzimuth = 0f
    @Volatile private var tAppliedSpread = 0f
    @Volatile private var tAppliedBassDb = 0f
    @Volatile private var tAppliedReverbDb = REVERB_MIN_DB
    @Volatile private var tInPeak = 0f
    @Volatile private var tOutPeak = 0f
    @Volatile private var tInRms = 0f
    @Volatile private var tOutRms = 0f
    @Volatile private var tSidePct = 0f
    @Volatile private var tBalanceDb = 0f
    @Volatile private var tCorrelation = 1f
    @Volatile private var tInSidePct = 0f
    @Volatile private var tInCorrelation = 1f
    private var stOutTot = 0.0; private var stOutSide2 = 0.0; private var stOutL2 = 0.0; private var stOutR2 = 0.0; private var stOutLR = 0.0
    private var stInSide2 = 0.0; private var stInL2 = 0.0; private var stInR2 = 0.0; private var stInLR = 0.0
    private var projMM = 0.0; private var projMSl = 0.0; private var projMSh = 0.0; private var projInit = false
    private var bassDeltaSmoothDb = 0f; private var centreDeltaSmoothDb = 0f
    @Volatile private var tRmsDeltaDb = 0f
    @Volatile private var tBassDeltaDb = 0f
    @Volatile private var tCentreDeltaDb = 0f
    @Volatile private var tDriftDb = 0f
    @Volatile private var tPeakTrim = 1f
    @Volatile private var tRmsGain = 1f
    @Volatile private var tFieldBalDb = 0f
    @Volatile private var tFieldToDryDb = -120f
    @Volatile private var tReflToDryDb = -120f
    @Volatile private var tReverbToDryDb = -120f
    @Volatile private var tItdUs = 0f
    @Volatile private var tTpBlock = -120f
    private val snapL = FloatArray(SNAP_SIZE)
    private val snapR = FloatArray(SNAP_SIZE)
    @Volatile private var snapCount = 0

    init {
        bassMLp.set(FilterType.LOWPASS, sampleRate, BASS_SPLIT_HZ)
        bassMHp1.set(FilterType.HIGHPASS, sampleRate, BASS_SPLIT_HZ); bassMHp2.set(FilterType.HIGHPASS, sampleRate, BASS_SPLIT_HZ)
        bassSLp1.set(FilterType.LOWPASS, sampleRate, BASS_SPLIT_HZ); bassSLp2.set(FilterType.LOWPASS, sampleRate, BASS_SPLIT_HZ)
        bassSHp1.set(FilterType.HIGHPASS, sampleRate, BASS_SPLIT_HZ); bassSHp2.set(FilterType.HIGHPASS, sampleRate, BASS_SPLIT_HZ)
        highM.set(FilterType.HIGHPASS, sampleRate, HIGH_SPLIT_HZ)
        hpS1.set(FilterType.HIGHPASS, sampleRate, HIGH_SPLIT_HZ); hpS2.set(FilterType.HIGHPASS, sampleRate, HIGH_SPLIT_HZ)
        lpS1.set(FilterType.LOWPASS, sampleRate, HIGH_SPLIT_HZ); lpS2.set(FilterType.LOWPASS, sampleRate, HIGH_SPLIT_HZ)
        reflLpL.setCutoff(sampleRate, REFL_LP_HZ); reflLpR.setCutoff(sampleRate, REFL_LP_HZ)
        lastAirCut = AIR_NEAR_HZ
        airL.setCutoff(sampleRate, lastAirCut); airR.setCutoff(sampleRate, lastAirCut)
        lastShadowCut = AZ_SHADOW_NEAR_HZ
        farShadowL.setCutoff(sampleRate, lastShadowCut); farShadowR.setCutoff(sampleRate, lastShadowCut)
        inPeakEnv = 0f
    }

    /** True when the stage is enabled by the current directive (active flag, not "effect audible"). */
    val isActive: Boolean get() = activeFlag

    /** Lightweight stop (bypass, pause): clears the processing state, keeps the counters. */
    fun clear() {
        if (!wasActive && !activeFlag) return
        clearProcessing()
        wasActive = false
        activeFlag = false
        tAppliedWidth = 0f; tAppliedDepth = 0f; tAppliedAzimuth = 0f; tAppliedSpread = 0f
        tAppliedBassDb = 0f; tAppliedReverbDb = REVERB_MIN_DB
    }

    fun reset() {
        clearProcessing()
        blocks = 0L; guardianReductions = 0L; neutralBlocks = 0L; trimmedBlocks = 0L
        activeFlag = false; inputClipping = false
        tAppliedWidth = 0f; tAppliedDepth = 0f; tAppliedAzimuth = 0f; tAppliedSpread = 0f
        tAppliedBassDb = 0f; tAppliedReverbDb = REVERB_MIN_DB
        tInPeak = 0f; tOutPeak = 0f; tInRms = 0f; tOutRms = 0f; tSidePct = 0f; tBalanceDb = 0f
        tCorrelation = 1f; tRmsDeltaDb = 0f; tBassDeltaDb = 0f; tCentreDeltaDb = 0f; tDriftDb = 0f
        tInSidePct = 0f; tInCorrelation = 1f
        tPeakTrim = 1f; tRmsGain = 1f; tFieldBalDb = 0f; tFieldToDryDb = -120f; tReflToDryDb = -120f
        tReverbToDryDb = -120f; tItdUs = 0f; tTpBlock = -120f; snapCount = 0
    }

    private fun clearProcessing() {
        bassMLp.reset(); bassMHp1.reset(); bassMHp2.reset()
        bassSLp1.reset(); bassSLp2.reset(); bassSHp1.reset(); bassSHp2.reset()
        highM.reset(); hpS1.reset(); hpS2.reset(); lpS1.reset(); lpS2.reset()
        airL.reset(); airR.reset(); farShadowL.reset(); farShadowR.reset()
        reflLpL.reset(); reflLpR.reset(); spreadAp1.reset(); spreadAp2.reset()
        java.util.Arrays.fill(reflBuf, 0f); reflPos = 0
        java.util.Arrays.fill(delayRing, 0f); delayPos = 0
        reverb.reset(); tailEnergy = 0f
        java.util.Arrays.fill(sendBuf, 0f); java.util.Arrays.fill(wetL, 0f); java.util.Arrays.fill(wetR, 0f)
        curWidth = 0f; curDepth = 0f; curAzimuth = 0f; curSpread = 0f; curNarrow = 0f
        curBassDb = 0f; curReverbDb = REVERB_MIN_DB
        guardScale = 1f; outTrim = 1f; rmsGain = 1f; driftDb = 0f; rmsDeltaSmoothDb = 0f
        stOutTot = 0.0; stOutSide2 = 0.0; stOutL2 = 0.0; stOutR2 = 0.0; stOutLR = 0.0
        stInSide2 = 0.0; stInL2 = 0.0; stInR2 = 0.0; stInLR = 0.0
        projMM = 0.0; projMSl = 0.0; projMSh = 0.0; projInit = false
        bassDeltaSmoothDb = 0f; centreDeltaSmoothDb = 0f
        lastAirCut = AIR_NEAR_HZ
        airL.setCutoff(sampleRate, lastAirCut); airR.setCutoff(sampleRate, lastAirCut)
        lastShadowCut = AZ_SHADOW_NEAR_HZ
        farShadowL.setCutoff(sampleRate, lastShadowCut); farShadowR.setCutoff(sampleRate, lastShadowCut)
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
    fun process(l: FloatArray, r: FloatArray, nIn: Int, d: SpatialDirectiveV026?) {
        val n = min(nIn, maxFrames)
        if (n <= 0) return
        if (d == null || !d.active) {
            if (wasActive) { clearProcessing(); wasActive = false }
            activeFlag = false
            tAppliedWidth = 0f; tAppliedDepth = 0f; tAppliedAzimuth = 0f; tAppliedSpread = 0f
            tAppliedBassDb = 0f; tAppliedReverbDb = REVERB_MIN_DB
            captureSnapshot(l, r, n)
            return
        }
        wasActive = true
        activeFlag = true
        curStyle = d.style

        val comps = d.components
        val gOn = (comps and SpatialDirectiveV026.COMPONENT_WIDTH) != 0
        val dOn = (comps and SpatialDirectiveV026.COMPONENT_DEPTH) != 0
        val pOn = (comps and SpatialDirectiveV026.COMPONENT_POSITION) != 0
        val bOn = (comps and SpatialDirectiveV026.COMPONENT_BASS) != 0
        var tw = if (gOn) d.width.coerceIn(0f, 1f) else 0f
        var td = if (dOn) d.depth.coerceIn(0f, 1f) else 0f
        var tsp = if (gOn) d.spread.coerceIn(0f, SPREAD_MAX) else 0f
        var taz = if (pOn) d.azimuth.coerceIn(-1f, 1f) else 0f
        var trev = if (dOn) d.reverbDb.coerceIn(REVERB_MIN_DB, REVERB_MAX_DB) else REVERB_MIN_DB
        var tb = if (bOn) d.bassTrimDb.coerceIn(-1.5f, 0f) else 0f
        var tnarrow = d.narrowFocus && pOn
        if (d.neutral) { tw = 0f; td = 0f; tsp = 0f; taz = 0f; trev = REVERB_MIN_DB; tb = 0f; tnarrow = false }
        if (d.protectVoice) {
            // Stage-enforced vocal protection (never relies on the director alone): the dry centre
            // never moves or widens by construction; here only the pseudo-spread and the mid part
            // of the room send are reduced. Width / depth / field position stay untouched so the
            // scene remains audible around the centred voice.
            tsp = min(tsp, VOICE_SPREAD_MAX)
            tnarrow = false
        }
        // Audio Quality Guardian action on the requested amount.
        tw *= guardScale; td *= guardScale; tsp *= guardScale; taz *= guardScale
        if (tb < 0f) tb *= guardScale
        if (trev > REVERB_MIN_DB) trev = trev + 20f * log10(max(guardScale, 1e-3f))

        val k = (1f - exp(-n.toDouble() / (sampleRate * PARAM_TAU_S))).toFloat()
        curWidth = smooth(curWidth, tw, k)
        curDepth = smooth(curDepth, td, k)
        curAzimuth = smooth(curAzimuth, taz, k)
        curSpread = smooth(curSpread, tsp, k)
        curNarrow = smooth(curNarrow, if (tnarrow) 1f else 0f, k)
        curBassDb = smooth(curBassDb, tb, k)
        curReverbDb = if (trev <= REVERB_MIN_DB + 0.5f && curReverbDb <= REVERB_MIN_DB + 0.5f) REVERB_MIN_DB else smooth(curReverbDb, trev, k)

        val neutral = abs(curWidth) < 1e-3f && curDepth < 1e-3f && abs(curAzimuth) < 1e-3f && curSpread < 1e-3f &&
            abs(curBassDb) < 1e-3f && curReverbDb <= REVERB_MIN_DB + 0.5f && tailEnergy < 1e-7f
        if (neutral) {
            neutralBlocks++
            activeFlag = true
            tAppliedWidth = 0f; tAppliedDepth = 0f; tAppliedAzimuth = 0f; tAppliedSpread = 0f
            tAppliedBassDb = 0f; tAppliedReverbDb = REVERB_MIN_DB; tFieldToDryDb = -120f; tReflToDryDb = -120f; tReverbToDryDb = -120f
            tFieldBalDb = 0f; tItdUs = 0f
            captureSnapshot(l, r, n)
            blocks++
            return
        }

        val bassF = DspMath.dbToGain(curBassDb)
        val gS = curWidth
        val gLm = (1f + gS * WIDTH_GAIN_LM).coerceIn(1f, MAX_SIDE_GAIN)
        val gH = (1f + gS * WIDTH_GAIN_H).coerceIn(1f, MAX_SIDE_GAIN)
        val spreadEff = curSpread * SPREAD_GAIN
        val narrowBlend = curNarrow.coerceIn(0f, 1f)
        // Balance-neutral widening: sf = gLm*lmS + gH*hS + leak*freeM, where `leak` is chosen (from
        // slowly adapted statistics) so that E[freeM * sf] = E[freeM * restS]: the bass-free side
        // keeps exactly its correlation with the mid, so boosting it cannot move the L/R energy
        // balance or the image of correlated (panned) content such as a voice. Only the
        // uncorrelated stereo ambience is widened; the centre (m) is never touched and `leak` is
        // identically 0 when the width gains are 1.
        val leak = if (projMM > 1e-10) (-(((gLm - 1f) * projMSl + (gH - 1f) * projMSh) / projMM)).toFloat().coerceIn(-1.5f, 1.5f) else 0f

        val az = curAzimuth
        val azAbs = abs(az)
        val azActive = azAbs > 1e-3f
        val ildRatio = 10f.pow(az * AZ_ILD_DB / 20f)             // gL^2 / gR^2
        val gL = sqrt(2f * ildRatio / (1f + ildRatio))
        val gR = sqrt(2f / (1f + ildRatio))
        val itdSamples = azAbs * maxItdSamples
        val itdInt = itdSamples.toInt()
        val itdFrac = itdSamples - itdInt

        val refAmt = (REFL_AMT * curDepth + REFL_SPREAD_AMT * curSpread).coerceIn(0f, REFL_MAX)
        val useRefl = refAmt > 1e-4f
        val useAir = curDepth > 1e-3f || curSpread > 1e-3f
        val airTop = minOf(AIR_NEAR_HZ, sampleRate * 0.45f)
        val airCut = if (useAir) (airTop - (airTop - AIR_FAR_HZ) * (0.70f * curDepth + 0.25f * curSpread).coerceIn(0f, 1f))
            .coerceIn(minOf(AIR_FAR_HZ, airTop), airTop) else airTop
        if (useAir && abs(airCut - lastAirCut) > 5f) {
            lastAirCut = airCut
            airL.setCutoff(sampleRate, airCut); airR.setCutoff(sampleRate, airCut)
        }
        val shadowTop = minOf(AZ_SHADOW_NEAR_HZ, sampleRate * 0.45f)
        val shadowCut = if (azActive) (shadowTop - (shadowTop - AZ_SHADOW_FAR_HZ) * azAbs).coerceIn(minOf(AZ_SHADOW_FAR_HZ, shadowTop), shadowTop) else shadowTop
        if (azActive && abs(shadowCut - lastShadowCut) > 5f) {
            lastShadowCut = shadowCut
            farShadowL.setCutoff(sampleRate, shadowCut); farShadowR.setCutoff(sampleRate, shadowCut)
        }
        val sendScale = if (d.protectVoice) VOICE_SEND_SCALE else 1f
        val doReverb = curReverbDb > REVERB_MIN_DB + 0.5f || tailEnergy > 1e-8f
        val unitGainDb = when (curStyle) {
            AtmosphereStyle.CINEMATIC -> REVERB_UNIT_CINE_DB
            AtmosphereStyle.DREAMSCAPE -> REVERB_UNIT_DREAM_DB
            else -> REVERB_UNIT_DIRECTOR_DB
        }
        val wetGain = if (curReverbDb > REVERB_MIN_DB + 0.5f) DspMath.dbToGain(curReverbDb - unitGainDb) else 0f
        if (doReverb) {
            reverb.roomSize = when (curStyle) {
                AtmosphereStyle.DREAMSCAPE -> 0.84f
                AtmosphereStyle.CINEMATIC -> 0.82f
                else -> 0.62f
            }
            reverb.damping = when (curStyle) {
                AtmosphereStyle.DREAMSCAPE -> 0.34f
                AtmosphereStyle.CINEMATIC -> 0.36f
                else -> 0.50f
            }
            reverb.width = 1.0f
            reverb.preDelayMs = when (curStyle) {
                AtmosphereStyle.DREAMSCAPE -> 34f
                AtmosphereStyle.CINEMATIC -> 26f
                else -> 16f
            }
        }

        var inPeak = 0f
        var inL2 = 0.0; var inR2 = 0.0; var inSide2 = 0.0; var inLR = 0.0
        var inBass = 0.0; var outBass = 0.0
        var pMM = 0.0; var pMSl = 0.0; var pMSh = 0.0
        var inCentre2 = 0.0; var outCentre2 = 0.0
        var dryCore2 = 0.0; var field2 = 0.0; var outFieldL2 = 0.0; var outFieldR2 = 0.0
        var reflEnergy = 0.0; var sendEnergy = 0.0

        // Local copies for the hot loop.
        val reflTapGain0 = REFL_TAPS_GAIN[0]; val reflTapGain1 = REFL_TAPS_GAIN[1]; val reflTapGain2 = REFL_TAPS_GAIN[2]
        val reflTapGain3 = REFL_TAPS_GAIN[3]; val reflTapGain4 = REFL_TAPS_GAIN[4]; val reflTapGain5 = REFL_TAPS_GAIN[5]
        val reflTapGain6 = REFL_TAPS_GAIN[6]
        val rd0 = reflDelays[0]; val rd1 = reflDelays[1]; val rd2 = reflDelays[2]; val rd3 = reflDelays[3]
        val rd4 = reflDelays[4]; val rd5 = reflDelays[5]; val rd6 = reflDelays[6]
        var rpos = reflPos
        var dpos = delayPos

        for (i in 0 until n) {
            var lv = l[i]; var rv = r[i]
            if (!lv.isFinite()) lv = 0f
            if (!rv.isFinite()) rv = 0f
            val al = abs(lv); val ar = abs(rv)
            if (al > inPeak) inPeak = al
            if (ar > inPeak) inPeak = ar
            val ll = lv.toDouble(); val rr = rv.toDouble()
            val mD = (ll + rr) * 0.5
            val sD = (ll - rr) * 0.5
            inL2 += ll * ll; inR2 += rr * rr; inSide2 += sD * sD; inLR += ll * rr

            val m = (lv + rv) * 0.5f
            val s = (lv - rv) * 0.5f
            // ---- A. bands (complementary, exact sum)
            val bM = bassMLp.process(m)                      // LP2 bass (cut path + telemetry)
            val freeM = bassMHp2.process(bassMHp1.process(m)) // HP4: bass-free material
            val core = m + (bassF - 1f) * bM                 // dry centre: exactly m when bassF = 1
            val hM = highM.process(freeM)
            val lmM = freeM - hM
            val bS = bassSLp2.process(bassSLp1.process(s))   // LR4 bass side (never widened)
            val restS = bassSHp2.process(bassSHp1.process(s))
            val hS = hpS2.process(hpS1.process(restS))
            val lmS = lpS2.process(lpS1.process(restS))
            pMM += freeM.toDouble() * freeM; pMSl += freeM.toDouble() * lmS; pMSh += freeM.toDouble() * hS

            // ---- Bass (never widened / panned / reverberated): part of the dry centre + LR4 side.
            // Bass Intelligence trims the whole low band (M and S together) so the low-band L/R
            // balance is unchanged; the bass-free side keeps its own (untrimmed) split.
            val bMg = bM * bassF
            val bSg = bS * bassF
            val boL = (bMg + bSg).toDouble(); val boR = (bMg - bSg).toDouble()
            outBass += boL * boL + boR * boR
            val biL = (bM + bS).toDouble(); val biR = (bM - bS).toDouble()
            inBass += biL * biL + biR * biR

            // ---- B/C. centre + field
            val spIn = SPREAD_H_MID * hM + SPREAD_H_LM * lmM
            val spOut = spreadAp2.process(spreadAp1.process(spIn))
            val sfLow = lmS * gLm + freeM * leak
            val sfHigh = hS * gH + freeM * leak + spOut * spreadEff
            val sf = sfLow + sfHigh

            val coreD = core.toDouble()
            // Centre telemetry: the dry centre path itself (m + bass trim), compared with its own
            // reference. centreDeltaDb therefore measures only what the loudness rider / peak limiter
            // did to the centre (the bass trim is already accounted for in the reference).
            inCentre2 += coreD * coreD
            outCentre2 += coreD * coreD

            // ---- D. binaural field position (ITD + ILD + head shadow) on the field only.
            // narrowBlend = 1 positions only the high-band field (Focus Engine level 2).
            val p = sf + (sfHigh - sf) * narrowBlend        // positioned part
            val u = sfLow * narrowBlend                      // unpanned low-mid field (level 2 only)
            var fL: Float; var fR: Float
            if (!azActive) {
                // Warm the delay line so a later azimuth starts clean.
                delayRing[dpos] = p
                dpos = (dpos + 1) and (DELAY_RING - 1)
                fL = p + u; fR = -p - u
            } else {
                val r1 = dpos - itdInt; val i1 = r1 and (DELAY_RING - 1)
                val r2 = r1 - 1; val i2 = r2 and (DELAY_RING - 1)
                val a = delayRing[i1]; val b = delayRing[i2]
                val delayed = a + (b - a) * itdFrac
                delayRing[dpos] = p
                dpos = (dpos + 1) and (DELAY_RING - 1)
                if (az > 0f) {
                    // Field to the LEFT: L leads (P*gL), R arrives late, quieter, highs shadowed.
                    val near = p * gL
                    val farRaw = -delayed * gR
                    fL = near + u
                    fR = farShadowR.process(farRaw) - u
                } else {
                    val nearR = -p * gR
                    val farRaw = delayed * gL
                    fL = farShadowL.process(farRaw) + u
                    fR = nearR - u
                }
            }
            val fOutL = if (useAir) airL.process(fL) else fL
            val fOutR = if (useAir) airR.process(fR) else fR

            // ---- E. early reflections (bass-free source, post-widening)
            val refSrc = freeM + 0.55f * sf
            reflBuf[rpos] = refSrc
            var oL = core + bSg + fOutL
            var oR = core - bSg + fOutR
            if (useRefl) {
                val t0 = reflBuf[(rpos - rd0) and (REFL_RING - 1)] * reflTapGain0
                val t1 = reflBuf[(rpos - rd1) and (REFL_RING - 1)] * reflTapGain1
                val t2 = reflBuf[(rpos - rd2) and (REFL_RING - 1)] * reflTapGain2
                val t3 = reflBuf[(rpos - rd3) and (REFL_RING - 1)] * reflTapGain3
                val t4 = reflBuf[(rpos - rd4) and (REFL_RING - 1)] * reflTapGain4
                val t5 = reflBuf[(rpos - rd5) and (REFL_RING - 1)] * reflTapGain5
                val t6 = reflBuf[(rpos - rd6) and (REFL_RING - 1)] * reflTapGain6
                val rl = reflLpL.process(t0 + t2 + t4 + t6) * refAmt
                val rr3 = reflLpR.process(t1 + t3 + t5) * refAmt
                oL += rl; oR += rr3
                reflEnergy += rl.toDouble() * rl + rr3.toDouble() * rr3
            }
            rpos = (rpos + 1) and (REFL_RING - 1)

            sendBuf[i] = refSrc * sendScale
            sendEnergy += (refSrc * sendScale).toDouble() * (refSrc * sendScale)
            fieldL[i] = fOutL; fieldR[i] = fOutR
            dryCore2 += coreD * coreD
            field2 += sf.toDouble() * sf
            outFieldL2 += fOutL.toDouble() * fOutL; outFieldR2 += fOutR.toDouble() * fOutR
            l[i] = oL; r[i] = oR
        }
        reflPos = rpos; delayPos = dpos
        // Slowly adapted side/mid projection statistics (per band).
        val kProj = (1f - exp(-n.toDouble() / (sampleRate * PROJ_TAU_S))).toFloat()
        if (!projInit) { projMM = pMM; projMSl = pMSl; projMSh = pMSh; projInit = true }
        else {
            projMM += (pMM - projMM) * kProj; projMSl += (pMSl - projMSl) * kProj; projMSh += (pMSh - projMSh) * kProj
        }

        // ---- Reverb (bass-free send, shared Freeverb)
        var wetEnergy = 0.0
        var wetPeak = 0f
        if (doReverb) {
            reverb.processWet(sendBuf, sendBuf, wetL, wetR, n)
            val wg = wetGain
            for (i in 0 until n) {
                val wl = wetL[i] * wg; val wr = wetR[i] * wg
                l[i] += wl; r[i] += wr
                wetEnergy += wl.toDouble() * wl + wr.toDouble() * wr
                val aw = max(abs(wl), abs(wr))
                if (aw > wetPeak) wetPeak = aw
            }
            val sendRms = sqrt((2.0 * sendEnergy / max(1, n)).toFloat())
            val decay = exp(-n.toFloat() / (sampleRate * 1.6f)).toFloat()
            tailEnergy = tailEnergy * decay + sendRms
            if (sendRms < 1e-6f && wetPeak < 3e-5f) { tailEnergy = 0f; reverb.reset() }
        } else if (tailEnergy > 0f) {
            tailEnergy = 0f
        }

        // -------- measure the processed block (before the guardian trims)
        var outPeakRaw = 0f
        var outTot = 0.0
        var outSide2 = 0.0
        var outL2 = 0.0
        var outR2 = 0.0
        var sumLR = 0.0
        var tpMax = 0f
        for (i in 0 until n) {
            val a = l[i]; val b = r[i]
            val aa = abs(a); val ab = abs(b)
            if (aa > outPeakRaw) outPeakRaw = aa
            if (ab > outPeakRaw) outPeakRaw = ab
            val x = a.toDouble(); val y = b.toDouble()
            val d = (x - y) * 0.5
            outTot += x * x + y * y
            outSide2 += d * d
            outL2 += x * x; outR2 += y * y; sumLR += x * y
        }

        // -------- Audio-thread guardian trims (peak, slow RMS rider)
        val targetTrim = if (outPeakRaw > OUT_CEILING) OUT_CEILING / outPeakRaw else 1f
        if (targetTrim < outTrim) outTrim = targetTrim
        else outTrim += (targetTrim - outTrim) * 0.25f
        if (outTrim > 1f) outTrim = 1f
        val inRms = sqrt(inTot(inL2, inR2) / (2.0 * n)).toFloat()
        val outRmsRaw = sqrt(outTot / (2.0 * n)).toFloat()
        // Reference = input RMS adjusted by the requested bass trim, so the rider never undoes
        // the Bass Intelligence cut.
        val inRefRms = sqrt((inTot(inL2, inR2) + inBass * (bassF.toDouble() * bassF - 1.0)) / (2.0 * n)).toFloat()
        val rmsTarget = if (outRmsRaw > 1e-6f && inRefRms > 1e-6f) (inRefRms / outRmsRaw).coerceIn(RMS_MIN_GAIN, RMS_MAX_GAIN) else 1f
        val kRms = (1f - exp(-n.toDouble() / (sampleRate * RMS_TAU_S))).toFloat()
        rmsGain += (rmsTarget - rmsGain) * kRms
        var g = outTrim * rmsGain
        if (outPeakRaw * g > HARD_CEILING) g = HARD_CEILING / max(outPeakRaw, 1e-9f)
        for (i in 0 until n) {
            var a = l[i] * g; var b = r[i] * g
            if (a > 1f) a = 1f else if (a < -1f) a = -1f
            if (b > 1f) b = 1f else if (b < -1f) b = -1f
            l[i] = a; r[i] = b
        }
        val g2 = g.toDouble() * g
        val outRms = (outRmsRaw * g).toFloat()
        val outPeak = outPeakRaw * g
        val inRmsD = inRms.toDouble()
        val inAll = inTot(inL2, inR2)
        val blockAudible = !(inRms < 1e-3f || inAll < 1e-9)
        val rmsDeltaInstDb = if (blockAudible && outRms > 1e-9f) (20.0 * log10(outRms / inRmsD)).toFloat() else 0f
        val kRmsD = (1f - exp(-n.toDouble() / (sampleRate * RMS_DELTA_TAU_S))).toFloat()
        if (blockAudible) rmsDeltaSmoothDb += (rmsDeltaInstDb - rmsDeltaSmoothDb) * kRmsD
        val rmsDeltaDb = rmsDeltaSmoothDb
        // Side share / correlation / input reference over ~0.35 s (energy averages): a single 5 ms
        // block is far too short to judge mono compatibility (instantaneous side share jumps by 20 points).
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
        driftDb += ((outBal - inBal) - driftDb) * kDrift
        // Bass / centre deltas are smoothed like the RMS delta: a 5 ms block is dominated by the
        // peak limiter's reaction to one transient (up to 3 dB) and says nothing about the mix.
        val bassDeltaInst = if (blockAudible && inBass > 0.02 * inAll && outBass > 1e-15) (10.0 * log10(outBass * g2 / inBass)).toFloat() else 0f
        // The centre (mid above 180 Hz: voice, lead instruments) must stay intact; widening the
        // side is intentional and is not counted here (it is watched by side share / correlation).
        val centreDeltaInst = if (blockAudible && inCentre2 > 1e-12 && outCentre2 > 1e-15) (10.0 * log10(outCentre2 * g2 / inCentre2)).toFloat() else 0f
        if (blockAudible) {
            bassDeltaSmoothDb += (bassDeltaInst - bassDeltaSmoothDb) * kRmsD
            centreDeltaSmoothDb += (centreDeltaInst - centreDeltaSmoothDb) * kRmsD
        }
        val bassDeltaDb = bassDeltaSmoothDb
        val centreDeltaDb = centreDeltaSmoothDb

        // ---- guardian state for the next blocks (no automatic width clamp)
        // Peak excess is judged against a held input-peak envelope (~85 ms release), not against
        // one block's raw peak, so ordinary music dynamics never throttle the spatial amount.
        var reductions = guardianReductions
        inPeakEnv = max(inPeak, inPeakEnv * 0.94f)
        if (outPeakRaw > PEAK_EXCESS_GUARD * max(inPeakEnv, 2e-3f) && outPeakRaw > 0.6f) {
            guardScale = max(0.50f, guardScale - 0.04f); reductions++
        } else if (guardScale < 1f) {
            guardScale = min(1f, guardScale + 0.02f)
        }
        guardianReductions = reductions
        if (outTrim < 0.999f) trimmedBlocks++
        inputClipping = inPeak >= 0.999f

        // ---- derived telemetry
        val invN = 1.0 / max(1, n)
        val dryRms = sqrt(dryCore2 * invN)
        val fieldRms = sqrt(field2 * invN)
        val reflRms = sqrt(reflEnergy * invN)
        val wetRms = sqrt(wetEnergy * invN)
        val fieldToDryDb = if (dryRms > 1e-9) (20.0 * log10((fieldRms + 1e-12) / dryRms)).toFloat() else -120f
        val reflToDryDb = if (dryRms > 1e-9 && reflEnergy > 0.0) (20.0 * log10((reflRms + 1e-12) / dryRms)).toFloat() else -120f
        val reverbToDryDb = if (dryRms > 1e-9 && wetEnergy > 0.0) (20.0 * log10((wetRms + 1e-12) / dryRms)).toFloat() else -120f
        val fieldBalDb = if (outFieldL2 > 1e-14 && outFieldR2 > 1e-14) (10.0 * log10(outFieldL2 / outFieldR2)).toFloat() else 0f
        @Suppress("UNUSED_VARIABLE") val tp = tpMax

        // -------- publish telemetry
        tAppliedWidth = curWidth; tAppliedDepth = curDepth; tAppliedAzimuth = curAzimuth
        tAppliedSpread = curSpread; tAppliedBassDb = curBassDb; tAppliedReverbDb = curReverbDb
        tInPeak = inPeak; tOutPeak = outPeak
        tInRms = inRms; tOutRms = outRms
        tSidePct = sidePct; tCorrelation = corr; tInSidePct = inSidePct; tInCorrelation = inCorr; tBalanceDb = outBal
        tRmsDeltaDb = rmsDeltaDb; tBassDeltaDb = bassDeltaDb; tCentreDeltaDb = centreDeltaDb
        tDriftDb = driftDb; tPeakTrim = outTrim; tRmsGain = rmsGain
        tFieldBalDb = fieldBalDb; tFieldToDryDb = fieldToDryDb; tReflToDryDb = reflToDryDb; tReverbToDryDb = reverbToDryDb
        tItdUs = if (azActive) az * AZ_ITD_MS * 1000f else 0f
        captureSnapshot(l, r, n)
        blocks++
    }

    private fun inTot(l2: Double, r2: Double): Double = l2 + r2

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
    fun telemetry(): StageTelemetryV026 {
        val n = snapCount
        val sl = FloatArray(n); val sr = FloatArray(n)
        for (i in 0 until n) { sl[i] = snapL[i]; sr[i] = snapR[i] }
        return StageTelemetryV026(
            active = activeFlag, blocks = blocks, guardianReductions = guardianReductions,
            neutralBlocks = neutralBlocks, trimmedBlocks = trimmedBlocks, inputClipping = inputClipping,
            appliedWidth = tAppliedWidth, appliedDepth = tAppliedDepth, appliedAzimuth = tAppliedAzimuth,
            appliedSpread = tAppliedSpread, appliedBassDb = tAppliedBassDb, appliedReverbDb = tAppliedReverbDb,
            inPeak = tInPeak, outPeak = tOutPeak, inRms = tInRms, outRms = tOutRms,
            sidePct = tSidePct, balanceDb = tBalanceDb, correlation = tCorrelation,
            inSidePct = tInSidePct, inCorrelation = tInCorrelation,
            rmsDeltaDb = tRmsDeltaDb, bassBandDeltaDb = tBassDeltaDb, centreDeltaDb = tCentreDeltaDb,
            driftDb = tDriftDb, peakTrim = tPeakTrim, rmsGain = tRmsGain,
            fieldBalanceDb = tFieldBalDb, fieldToDryDb = tFieldToDryDb, reflToDryDb = tReflToDryDb,
            reverbToDryDb = tReverbToDryDb, itdUs = tItdUs,
            snapshotL = sl, snapshotR = sr,
        )
    }

    // Fast accessors used by EngineCore diagnostics / tests (no allocation).
    fun blocksProcessed(): Long = blocks
    fun guardianReductionCount(): Long = guardianReductions
    fun neutralBlockCount(): Long = neutralBlocks
    fun appliedWidth(): Float = tAppliedWidth
    fun appliedDepth(): Float = tAppliedDepth
    fun appliedAzimuth(): Float = tAppliedAzimuth
    fun appliedSpread(): Float = tAppliedSpread
    fun appliedBassDb(): Float = tAppliedBassDb
    fun appliedReverbDb(): Float = tAppliedReverbDb
    fun lastSidePct(): Float = tSidePct
    fun lastBalanceDb(): Float = tBalanceDb
    fun lastCorrelation(): Float = tCorrelation
    fun lastRmsDeltaDb(): Float = tRmsDeltaDb
    fun lastBassDeltaDb(): Float = tBassDeltaDb
    fun lastCentreDeltaDb(): Float = tCentreDeltaDb
    fun lastDriftDb(): Float = tDriftDb
    fun lastOutPeak(): Float = tOutPeak
    fun lastInPeak(): Float = tInPeak
    fun lastPeakTrim(): Float = tPeakTrim
    fun lastRmsGain(): Float = tRmsGain
    fun lastFieldBalanceDb(): Float = tFieldBalDb
    fun lastFieldToDryDb(): Float = tFieldToDryDb
    fun lastReflToDryDb(): Float = tReflToDryDb
    fun lastReverbToDryDb(): Float = tReverbToDryDb
    fun lastItdUs(): Float = tItdUs
    fun lastTrimmedBlocks(): Long = trimmedBlocks
    fun lastInputClipping(): Boolean = inputClipping
}
