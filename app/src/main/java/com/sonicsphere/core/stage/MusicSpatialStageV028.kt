package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.dsp.Biquad
import com.sonicsphere.core.dsp.DspMath
import com.sonicsphere.core.dsp.FilterType
import com.sonicsphere.core.dsp.ReverbUnit
import com.sonicsphere.core.spatial.ImmersiveUnit
import com.sonicsphere.core.spatial.SpatialUnit
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * v0.28 — Audible Spatialization Breakthrough stage (audio thread: no allocation, no lock, no I/O).
 *
 * Audit of v0.27 (docs/AUDIT_V028.md): the v0.27 chain was measurable but still too polite next to
 * the old modes. Three causes: (1) the orbit layers kept 90 % of the original side and carried only
 * 60–72 % of the HRTF (ITD/head shadow) while the old 4D/8D motion swung the whole image at
 * 0.11–0.18 Hz; (2) [ImmersiveUnit] widens the side by only ~1–2 dB (its own gain compensation eats
 * most of it), so the "wide" layer brought little audible width; (3) dry share and a 0.32 body
 * azimuth ceiling in CINEMATIC kept the voices almost fixed while 4D/8D replaced the dry signal
 * entirely and accepted a 4–6 dB level loss.
 *
 * v0.28 keeps the v0.27 architecture (180 Hz crossover, body/high split 1.4 kHz, existing engines,
 * wet/dry mix, loudness rider, peak guard, Bass Intelligence cut only) and changes:
 *
 *   L,R ── LR4 HP 180 Hz ──► scene (bass-free) ─┬─ HP4 1.4 kHz ─► high band ─► SpatialUnit (orbit high, HRTF 1.0)
 *   │                                           ├─ mid band ────► SpatialUnit (orbit body/voice, HRTF 1.0)
 *   │                                           ├───────────────► ImmersiveUnit (wide / air / reflections)
 *   │                                           └───────────────► ReverbUnit (room, bass-free send)
 *   │                                   wetSum = orbit + wide, appOrbit/appWide = weights × (1/wetSum if > 1)
 *   │                                   rest = dryG·scene + appOrbit·(orbitMid + orbitHigh) + appWide·wide + wet
 *   │                                   rest = M + gSide·S   (side stage: S = (L-R)/2 of the bass-free rest, gSide = 10^(sideBoostDb/20))
 *   └─ low = LR4 LP 180 Hz (+ LP2 100 Hz bass cut, <= 0 dB; never widened, panned or sent to the room)
 *   out = low + g·rest   (g = outTrim × rmsGain; RMS rider solves ||low + g·rest|| = ||input|| exactly)
 *
 *  - full-strength head cues on both orbit layers: ITD up to 0.45 ms x sin(az), HRTF 1.0, stereoKeep 0.84;
 *  - side-boost stage (0..+9 dB, from the director) so the width is audible on mono and narrow
 *    material without touching the bass band;
 *  - Linkwitz-Riley 4th-order 180 Hz crossover (HP = 2 biquads, LP = 2 biquads, flat sum) instead of
 *    the v0.27 cascade of 4 identical HP biquads whose "low = input - scene" peaked at 1.10 FS;
 *  - power mix (wetP = orbit² + wide², dryG = sqrt(1 - wetP)), rest auto-level, smooth peak guard
 *    on the real mix (attack 6 ms, release 220 ms, floor 0.30), RMS rider bounds 0.65..1.45 solving
 *    the exact output-RMS equation with the cross term.
 */
class MusicSpatialStageV028(private val sampleRate: Int, private val maxFrames: Int = 2048) {
    companion object {
        const val SNAP_SIZE = 256
        const val BASS_SPLIT_HZ = 180f
        const val HIGH_SPLIT_HZ = 1400f
        /** Normalised azimuth (-1..1) → radians for [SpatialUnit] (sin(az·π/2) = az). */
        const val AZ_TO_RAD = 1.5707964f
        const val STEREO_KEEP_MID = 0.84f
        const val STEREO_KEEP_HIGH = 0.84f
        const val HRTF_MID = 1.00f
        const val HRTF_HIGH = 1.00f
        const val ITD_MAX_MS = 0.45f
        /** Measured wet/send gain of the ReverbUnit (gain 1.0) for the three room settings (same calibration as v0.26). */
        const val REVERB_UNIT_DIRECTOR_DB = 0.9f
        const val REVERB_UNIT_CINE_DB = 2.6f
        const val REVERB_UNIT_DREAM_DB = 2.9f
        const val REVERB_MIN_DB = -60f
        /** Reverb wet never exceeds −6 dB relative to the bass-free send (the room stays behind the music). */
        const val REVERB_MAX_DB = -6f
        const val OUT_CEILING = 0.985f
        /** Floor of the smooth peak guard applied to the spatial layer when peaks are hot (never removes it). */
        const val PEAK_GUARD_FLOOR = 0.30f
        /** Release time constant of the peak guard (instant attack per block, slow release: no pumping). */
        const val PEAK_GUARD_RELEASE_S = 0.220f
        /** Attack time constant of the peak guard (~6 ms per block step, overs handled by the hard ceiling). */
        const val PEAK_GUARD_ATTACK_S = 0.006f
        /** Sub-bass band used for the Bass Intelligence cut and the guardian bass measurement (20-100 Hz). */
        const val BASS_MEASURE_HZ = 100f
        const val HARD_CEILING = 0.998f
        const val PARAM_TAU_S = 0.150f
        const val RMS_TAU_S = 0.250f
        /** Loudness rider bounds: the scene never pays more than 3.7 dB nor boosts more than 3.2 dB. */
        const val RMS_MIN_GAIN = 0.65f
        const val RMS_MAX_GAIN = 1.45f
        const val RMS_DELTA_TAU_S = 0.400f
        const val STAT_TAU_S = 0.350f
        const val DRIFT_TAU_S = 1.500f
        /** Balance drift is accumulated only while both applied azimuths stay inside this window. */
        const val DRIFT_AZ_WINDOW = 0.12f
        const val PEAK_EXCESS_GUARD = 2.80f
        /** Far from the centre, the effective distance grows by this amount per unit of |azimuth| (crest control). */
        const val PAN_DIST = 0.35f
        /** Ceiling of the v0.28 side-boost stage (dB, linear gain on (L-R)/2 of the bass-free scene). */
        const val SIDE_BOOST_MAX_DB = 9.0f
        /** Rest auto-level: the combined spatial layer (dry + wet + side boost) is brought to the scene RMS (bounded). */
        const val MAKEUP_MIN = 0.3f
        const val MAKEUP_MAX = 3.0f
        const val MAKEUP_TAU_S = 0.120f
    }

    // v0.28 crossover: Linkwitz-Riley 4th order at 180 Hz (scene = HP = 2 biquads, low = LP = 2 biquads,
    // flat sum). v0.27 cascaded 4 identical HP biquads and built low = input - scene: measured -9.4 dB
    // at 196 Hz, +2.4 dB near 300 Hz, low peak 1.10 FS for a 0.88 FS input, and voice fundamentals were
    // pushed into the low path (docs/AUDIT_V028.md). The 2-biquad LP scene still leaves <= -24 dB at
    // 60 Hz and -12 dB at 90 Hz (12 dB/oct per biquad, two cascaded = 24 dB/oct).
    private val bassHp1L = Biquad(); private val bassHp2L = Biquad()
    private val bassHp1R = Biquad(); private val bassHp2R = Biquad()
    private val bassLpL = Biquad(); private val bassLpR = Biquad()
    private val bassLo1L = Biquad(); private val bassLo2L = Biquad()
    private val bassLo1R = Biquad(); private val bassLo2R = Biquad()
    // Output bass band measurement (same LP2 as the input reference), telemetry only.
    private val outBassLpL = Biquad(); private val outBassLpR = Biquad()
    // High-band split of the scene: HP4 1.4 kHz; mid band = scene - high (exact complement).
    private val highHp1L = Biquad(); private val highHp2L = Biquad()
    private val highHp1R = Biquad(); private val highHp2R = Biquad()
    // Output body/voice band measurement (180 Hz..1.4 kHz), telemetry only.
    private val bodyHpL = Biquad(); private val bodyHpR = Biquad()
    private val bodyLpL = Biquad(); private val bodyLpR = Biquad()
    // Input body/voice band measurement (same HP2+LP2 as the output measurement), telemetry only.
    private val inBodyHpL = Biquad(); private val inBodyHpR = Biquad()
    private val inBodyLpL = Biquad(); private val inBodyLpR = Biquad()

    // Existing engines, reused unmodified.
    private val orbitMid = SpatialUnit(sampleRate, maxFrames)
    private val orbitHigh = SpatialUnit(sampleRate, maxFrames)
    private val wide = ImmersiveUnit(sampleRate)
    private val reverb = ReverbUnit(sampleRate, maxFrames)

    private val sceneL = FloatArray(maxFrames); private val sceneR = FloatArray(maxFrames)
    private val lowOutL = FloatArray(maxFrames); private val lowOutR = FloatArray(maxFrames)
    private val midBandsL = FloatArray(maxFrames); private val midBandsR = FloatArray(maxFrames)
    private val highL = FloatArray(maxFrames); private val highR = FloatArray(maxFrames)
    private val orbML = FloatArray(maxFrames); private val orbMR = FloatArray(maxFrames)
    private val orbHL = FloatArray(maxFrames); private val orbHR = FloatArray(maxFrames)
    private val wideL = FloatArray(maxFrames); private val wideR = FloatArray(maxFrames)
    private val wetL = FloatArray(maxFrames); private val wetR = FloatArray(maxFrames)
    private var tailEnergy = 0f

    // Smoothed parameters really applied (reported by telemetry).
    private var curOrbitMix = 0f
    private var curWideMix = 0f
    private var curAz = 0f
    private var curAzHigh = 0f
    private var curDist = 0f
    private var curElev = 0f
    private var curWidth = 0f
    private var curAir = 0f
    private var curRefl = 0f
    private var curRevDb = REVERB_MIN_DB
    private var curBassDb = 0f
    private var curSideDb = 0f
    private var curStyle = AtmosphereStyle.DIRECTOR

    // Audio-thread guardian state.
    private var guardScale = 1f
    private var outTrim = 1f
    private var rmsGain = 1f
    private var driftDb = 0f
    private var rmsDeltaSmoothDb = 0f
    private var bassDeltaSmoothDb = 0f
    private var bodyDeltaSmoothDb = 0f
    private var restMakeup = 1f
    private var inPeakEnv = 0f
    private var inRmsEnv = 0f
    private var prevInL = 0f
    private var prevInR = 0f
    private var wasActive = false

    // Telemetry (volatile, read by the control thread).
    @Volatile private var activeFlag = false
    @Volatile private var blocks = 0L
    @Volatile private var guardianReductions = 0L
    @Volatile private var neutralBlocks = 0L
    @Volatile private var trimmedBlocks = 0L
    @Volatile private var inputClipping = false
    @Volatile private var tOrbitMix = 0f
    @Volatile private var tWideMix = 0f
    @Volatile private var tDryGain = 1f
    @Volatile private var tAz = 0f
    @Volatile private var tAzHigh = 0f
    @Volatile private var tDist = 0f
    @Volatile private var tElev = 0f
    @Volatile private var tWidth = 0f
    @Volatile private var tAir = 0f
    @Volatile private var tRefl = 0f
    @Volatile private var tBassDb = 0f
    @Volatile private var tSideDb = 0f
    @Volatile private var tReverbDb = REVERB_MIN_DB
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
    @Volatile private var tPeakTrim = 1f
    @Volatile private var tRmsGain = 1f
    @Volatile private var tItdUs = 0f
    @Volatile private var tItdHighUs = 0f
    @Volatile private var tInJump = 0f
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

    /** Lightweight stop (bypass, pause): clears the processing state, keeps the counters. */
    fun clear() {
        if (!wasActive && !activeFlag) return
        clearProcessing()
        wasActive = false
        activeFlag = false
        publishNeutral()
    }

    fun reset() {
        clearProcessing()
        blocks = 0L; guardianReductions = 0L; neutralBlocks = 0L; trimmedBlocks = 0L
        activeFlag = false; inputClipping = false
        tInPeak = 0f; tOutPeak = 0f; tInRms = 0f; tOutRms = 0f; tSidePct = 0f; tBalanceDb = 0f
        tCorrelation = 1f; tInSidePct = 0f; tInCorrelation = 1f
        tRmsDeltaDb = 0f; tBassDeltaDb = 0f; tBodyDeltaDb = 0f; tDriftDb = 0f
        tPeakTrim = 1f; tRmsGain = 1f; tItdUs = 0f; tItdHighUs = 0f; tSideDb = 0f; tInJump = 0f; snapCount = 0
        publishNeutral()
    }

    private fun publishNeutral() {
        tOrbitMix = 0f; tWideMix = 0f; tDryGain = 1f; tAz = 0f; tAzHigh = 0f; tDist = 0f; tElev = 0f
        tWidth = 0f; tAir = 0f; tRefl = 0f; tBassDb = 0f; tSideDb = 0f; tReverbDb = REVERB_MIN_DB; tItdUs = 0f; tItdHighUs = 0f
    }

    private fun clearProcessing() {
        bassHp1L.reset(); bassHp2L.reset(); bassHp1R.reset(); bassHp2R.reset()
        bassLpL.reset(); bassLpR.reset()
        bassLo1L.reset(); bassLo2L.reset(); bassLo1R.reset(); bassLo2R.reset()
        highHp1L.reset(); highHp2L.reset(); highHp1R.reset(); highHp2R.reset()
        bodyHpL.reset(); bodyHpR.reset(); bodyLpL.reset(); bodyLpR.reset()
        outBassLpL.reset(); outBassLpR.reset()
        inBodyHpL.reset(); inBodyHpR.reset(); inBodyLpL.reset(); inBodyLpR.reset()
        orbitMid.reset(); orbitHigh.reset()
        wide.reset()
        reverb.reset(); tailEnergy = 0f
        java.util.Arrays.fill(sceneL, 0f); java.util.Arrays.fill(sceneR, 0f)
        java.util.Arrays.fill(lowOutL, 0f); java.util.Arrays.fill(lowOutR, 0f)
        java.util.Arrays.fill(midBandsL, 0f); java.util.Arrays.fill(midBandsR, 0f)
        java.util.Arrays.fill(highL, 0f); java.util.Arrays.fill(highR, 0f)
        java.util.Arrays.fill(orbML, 0f); java.util.Arrays.fill(orbMR, 0f)
        java.util.Arrays.fill(orbHL, 0f); java.util.Arrays.fill(orbHR, 0f)
        java.util.Arrays.fill(wideL, 0f); java.util.Arrays.fill(wideR, 0f)
        java.util.Arrays.fill(wetL, 0f); java.util.Arrays.fill(wetR, 0f)
        curOrbitMix = 0f; curWideMix = 0f; curAz = 0f; curAzHigh = 0f; curDist = 0f; curElev = 0f
        curWidth = 0f; curAir = 0f; curRefl = 0f; curRevDb = REVERB_MIN_DB; curBassDb = 0f; curSideDb = 0f
        guardScale = 1f; outTrim = 1f; rmsGain = 1f; driftDb = 0f
        rmsDeltaSmoothDb = 0f; bassDeltaSmoothDb = 0f; bodyDeltaSmoothDb = 0f
        inPeakEnv = 0f; inRmsEnv = 0f; restMakeup = 1f; prevInL = 0f; prevInR = 0f; tInJump = 0f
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
    fun process(l: FloatArray, r: FloatArray, nIn: Int, d: SpatialDirectiveV028?) {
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
        val orbitOn = (comps and SpatialDirectiveV028.COMPONENT_ORBIT) != 0
        val wideOn = (comps and SpatialDirectiveV028.COMPONENT_WIDE) != 0
        val depthOn = (comps and SpatialDirectiveV028.COMPONENT_DEPTH) != 0
        val lateralOn = (comps and SpatialDirectiveV028.COMPONENT_LATERAL) != 0
        val bassOn = (comps and SpatialDirectiveV028.COMPONENT_BASS) != 0
        val sideOn = wideOn && (comps and SpatialDirectiveV028.COMPONENT_WIDTH) != 0

        // Target variables are named tgt* so they never shadow the telemetry fields tDist/tWidth/
        // tAir/tRefl/tElev (a v0.27 bench probe found that shadowing froze those telemetry fields).
        var tgtOrbit = if (orbitOn) d.orbitMix.coerceIn(0f, 1f) else 0f
        var tgtWide = if (wideOn) d.wideMix.coerceIn(0f, 1f) else 0f
        var tgtAz = if (lateralOn && orbitOn) d.azimuth.coerceIn(-1f, 1f) else 0f
        var tgtAzH = if (lateralOn && orbitOn) d.azimuthHigh.coerceIn(-1f, 1f) else 0f
        var tgtDist = if (depthOn) d.distance.coerceIn(0f, 1f) else 0f
        var tgtElev = if (orbitOn) d.elevation.coerceIn(-1f, 1f) else 0f
        var tgtWidth = if (wideOn) d.width.coerceIn(0f, 1f) else 0f
        var tgtAir = if (wideOn) d.air.coerceIn(0f, 1f) else 0f
        var tgtRefl = if (depthOn) d.reflections.coerceIn(0f, 1f) else 0f
        var tgtRev = if (depthOn) d.reverbDb.coerceIn(REVERB_MIN_DB, REVERB_MAX_DB) else REVERB_MIN_DB
        var tgtBass = if (bassOn) d.bassTrimDb.coerceIn(-1.5f, 0f) else 0f
        var tgtSideDb = if (sideOn) d.sideBoostDb.coerceIn(0f, SIDE_BOOST_MAX_DB) else 0f
        if (d.neutral) {
            tgtOrbit = 0f; tgtWide = 0f; tgtAz = 0f; tgtAzH = 0f; tgtDist = 0f; tgtElev = 0f
            tgtWidth = 0f; tgtAir = 0f; tgtRefl = 0f; tgtRev = REVERB_MIN_DB; tgtBass = 0f; tgtSideDb = 0f
        }
        // Audio Quality Guardian action on the requested amount.
        tgtOrbit *= guardScale; tgtWide *= guardScale; tgtAz *= guardScale; tgtAzH *= guardScale
        if (tgtBass < 0f) tgtBass *= guardScale
        if (tgtSideDb > 0f) tgtSideDb = max(0f, tgtSideDb + 20f * log10(max(guardScale, 1e-3f)))
        if (tgtRev > REVERB_MIN_DB) tgtRev = max(REVERB_MIN_DB, tgtRev + 20f * log10(max(guardScale, 1e-3f)))

        val k = (1f - exp(-n.toDouble() / (sampleRate * PARAM_TAU_S))).toFloat()
        curOrbitMix = smooth(curOrbitMix, tgtOrbit, k)
        curWideMix = smooth(curWideMix, tgtWide, k)
        curAz = smooth(curAz, tgtAz, k)
        curAzHigh = smooth(curAzHigh, tgtAzH, k)
        curDist = smooth(curDist, tgtDist, k)
        curElev = smooth(curElev, tgtElev, k)
        curWidth = smooth(curWidth, tgtWidth, k)
        curAir = smooth(curAir, tgtAir, k)
        curRefl = smooth(curRefl, tgtRefl, k)
        curBassDb = smooth(curBassDb, tgtBass, k)
        curSideDb = smooth(curSideDb, tgtSideDb, k)
        curRevDb = if (tgtRev <= REVERB_MIN_DB + 0.5f && curRevDb <= REVERB_MIN_DB + 0.5f) REVERB_MIN_DB else smooth(curRevDb, tgtRev, k)

        val neutral = curOrbitMix < 1e-3f && curWideMix < 1e-3f && curSideDb < 0.02f && abs(curBassDb) < 1e-3f &&
            curRevDb <= REVERB_MIN_DB + 0.5f && tailEnergy < 1e-7f
        if (neutral) {
            neutralBlocks++
            activeFlag = true
            publishNeutral()
            tDryGain = 1f
            // v0.28: the stage restarts clean after a neutral period (no stale rider / peak guard gain).
            outTrim = 1f; rmsGain = 1f
            captureSnapshot(l, r, n)
            blocks++
            return
        }

        // v0.28 power mix: weights are power shares (o², w²); the two wet layers are normalised to
        // the scene RMS (auto-level below) and the dry share is the remaining power: rest power =
        // (o² + w²)/wetP·wetP + (1 - wetP) = 1. In v0.27 the wet sum reached 1.5-1.7 and the layers
        // were 3-5 dB weaker than the scene, so the mix both overloaded peaks and lost RMS.
        val wetP = curOrbitMix * curOrbitMix + curWideMix * curWideMix
        val wetNorm = if (wetP > 1f) 1f / sqrt(wetP) else 1f
        val appOrbit = curOrbitMix * wetNorm
        val appWide = curWideMix * wetNorm
        // Far from the centre, the SpatialUnit distance grows with the azimuth: a small backward move
        // (air absorption + attenuation) that limits the crest factor of hard-panned passages.
        val effDist = (curDist + PAN_DIST * max(abs(curAz), abs(curAzHigh))).coerceIn(0f, 1f)
        val bassF = DspMath.dbToGain(curBassDb)
        val bassDelta = bassF - 1f
        val wetGain = if (curRevDb > REVERB_MIN_DB + 0.5f) DspMath.dbToGain(curRevDb - unitGainDbFor(curStyle)) else 0f
        val doReverb = wetGain > 0f || tailEnergy > 1e-8f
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
        val dryG = sqrt(max(0f, 1f - wetP))

        // ---------- Pass 1: split (exact reconstruction: low + scene = input) + band split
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
            // Low part = LR4 LP 180 Hz of the input (complementary to the LR4 HP scene: HP+LP = flat
            // allpass), with the Bass Intelligence cut on the LP2 bass band (never a boost).
            val loL = bassLo2L.process(bassLo1L.process(lv))
            val loR = bassLo2R.process(bassLo1R.process(rv))
            lowOutL[i] = loL + bassDelta * lpL
            lowOutR[i] = loR + bassDelta * lpR
            val bl = lpL.toDouble(); val br = lpR.toDouble()
            inBass2 += bl * bl + br * br
            // Input body/voice reference measured with the SAME filters as the output measurement.
            val ibL = inBodyLpL.process(inBodyHpL.process(lv)); val ibR = inBodyLpR.process(inBodyHpR.process(rv))
            inBody2 += ibL.toDouble() * ibL + ibR.toDouble() * ibR

            val hl = highHp2L.process(highHp1L.process(sl))
            val hr = highHp2R.process(highHp1R.process(sr2))
            highL[i] = hl; highR[i] = hr
            val ml = sl - hl; val mr = sr2 - hr
            midBandsL[i] = ml; midBandsR[i] = mr
            wideL[i] = sl; wideR[i] = sr2
        }

        // ---------- Pass 2: existing engines
        val azRad = curAz * AZ_TO_RAD
        val azHighRad = curAzHigh * AZ_TO_RAD
        orbitMid.process(midBandsL, midBandsR, orbML, orbMR, 0, n, azRad, curElev, effDist, STEREO_KEEP_MID, HRTF_MID)
        orbitHigh.process(highL, highR, orbHL, orbHR, 0, n, azHighRad, curElev, effDist, STEREO_KEEP_HIGH, HRTF_HIGH)
        wide.width = curWidth
        wide.air = curAir
        wide.reflections = curRefl
        wide.process(wideL, wideR, n)
        // Rest auto-level (v0.28): SpatialUnit (distance, HRTF, stereoKeep) and ImmersiveUnit (own gain
        // compensation) return 2-5 dB less than their send, while dry + wet layers near the centre add
        // coherently (+2..3 dB). Without normalisation the level depended on that cross-correlation;
        // on bass-dominated material the RMS rider could not see it and the voice band rose +4.3 dB
        // (body +3.0 dB) on heavy_bass = a tone tilt. The combined spatial layer (dry + orbit + wide +
        // reverb + side boost) is scaled to the scene RMS by a smoothed gain (0.3..3.0, 120 ms).
        var sceneRaw2 = 0.0
        for (i in 0 until n) {
            val a = sceneL[i].toDouble(); val b = sceneR[i].toDouble(); sceneRaw2 += a * a + b * b
        }
        val orbG = appOrbit
        val wideG = appWide
        var wetEnergy = 0.0
        var wetPeak = 0f
        var sendEnergy = 0.0
        if (doReverb) {
            reverb.processWet(sceneL, sceneR, wetL, wetR, n)
            for (i in 0 until n) {
                val wl = wetL[i] * wetGain; val wr = wetR[i] * wetGain
                wetL[i] = wl; wetR[i] = wr
                wetEnergy += wl.toDouble() * wl + wr.toDouble() * wr
                val aw = max(abs(wl), abs(wr)); if (aw > wetPeak) wetPeak = aw
            }
            for (i in 0 until n) { val a = sceneL[i].toDouble(); val b = sceneR[i].toDouble(); sendEnergy += a * a + b * b }
            val sendRms = sqrt((2.0 * sendEnergy / max(1, n)))
            val decay = exp(-n.toFloat() / (sampleRate * 1.6f)).toFloat()
            tailEnergy = tailEnergy * decay + sendRms.toFloat()
            val sendRmsF = sqrt((2.0 * sendEnergy / max(1, n)).toFloat())
            if (sendRmsF < 1e-6f && wetPeak < 3e-5f) { tailEnergy = 0f; reverb.reset() }
        } else if (tailEnergy > 0f) {
            tailEnergy = 0f
        }

        // ---------- Pass 3a: wet/dry mix + width stage (spatial layer only in l/r; the bass is kept apart)
        val gSide = DspMath.dbToGain(curSideDb)
        var restRaw2 = 0.0
        for (i in 0 until n) {
            var restL = dryG * sceneL[i] + orbG * (orbML[i] + orbHL[i]) + wideG * wideL[i]
            var restR = dryG * sceneR[i] + orbG * (orbMR[i] + orbHR[i]) + wideG * wideR[i]
            if (doReverb) { restL += wetL[i]; restR += wetR[i] }
            if (gSide != 1f) {
                // v0.28 width stage: boost the side (L-R)/2 of the bass-free scene only (bass stays dry, centred).
                val mm = (restL + restR) * 0.5f; val ss = (restL - restR) * 0.5f * gSide
                restL = mm + ss; restR = mm - ss
            }
            if (!restL.isFinite()) restL = 0f
            if (!restR.isFinite()) restR = 0f
            l[i] = restL; r[i] = restR
            restRaw2 += restL.toDouble() * restL + restR.toDouble() * restR
        }
        // ---------- Pass 3b: auto-level of the spatial layer to the scene RMS, then real-mix measures
        val kMk = (1f - exp(-n.toDouble() / (sampleRate * MAKEUP_TAU_S))).toFloat()
        if (restRaw2 > 1e-12 && sceneRaw2 > 1e-12) {
            val want = sqrt(sceneRaw2 / restRaw2).toFloat().coerceIn(MAKEUP_MIN, MAKEUP_MAX)
            restMakeup = smooth(restMakeup, want, kMk)
        }
        val mk = restMakeup
        var outPeakRaw = 0f
        var outSide2 = 0.0; var outL2 = 0.0; var outR2 = 0.0; var sumLR = 0.0
        var restTot = 0.0; var lowTot = 0.0; var crossTot = 0.0
        for (i in 0 until n) {
            val restL = l[i] * mk; val restR = r[i] * mk
            l[i] = restL; r[i] = restR
            val rl = restL.toDouble(); val rr = restR.toDouble()
            restTot += rl * rl + rr * rr
            val lol = lowOutL[i].toDouble(); val lor = lowOutR[i].toDouble()
            lowTot += lol * lol + lor * lor
            crossTot += lol * rl + lor * rr
            val mol = lowOutL[i] + restL; val mor = lowOutR[i] + restR
            val aa = abs(mol); val ab = abs(mor)
            if (aa > outPeakRaw) outPeakRaw = aa
            if (ab > outPeakRaw) outPeakRaw = ab
            val x = mol.toDouble(); val y = mor.toDouble()
            val d = (x - y) * 0.5
            outSide2 += d * d; outL2 += x * x; outR2 += y * y; sumLR += x * y
        }

        // ---------- Audio-thread guardian trims (peak, slow RMS rider)
        // Peaks are managed on the SPATIAL layer only: the bass keeps its own gain, so its own peaks
        // (e.g. a 0 dBFS master) must never squash the spatial layer (that collapsed the three
        // identities on hot/brickwalled tracks in the first v0.27 bench run). The exact peak of
        // low + g*rest is a convex function of g: bisection gives the largest spatial gain that keeps
        // the real output under the soft ceiling, with a floor (REST_MIN_TRIM = 0.35, -9 dB) so the
        // spatial layer can never be removed by a hot bass hit.
        var lowPeak = 0f
        for (i in 0 until n) {
            val m = max(abs(lowOutL[i]), abs(lowOutR[i]))
            if (m > lowPeak) lowPeak = m
        }
        fun mixPeak(gg: Float): Float {
            var p = 0f
            for (i in 0 until n) {
                val a = lowOutL[i] + l[i] * gg; val b = lowOutR[i] + r[i] * gg
                val m = max(abs(a), abs(b)); if (m > p) p = m
            }
            return p
        }
        val inRms = sqrt((inL2 + inR2) / (2.0 * n)).toFloat()
        // Programme gate: blocks more than 20 dB below the recent input level (8 s release) are a
        // noise floor or a phrase tail, where relative deltas are dominated by the room tail.
        val kEnv = (1f - exp(-n.toDouble() / (sampleRate * 8.0))).toFloat()
        inRmsEnv = max(inRms, inRmsEnv - inRmsEnv * kEnv)
        val blockAudible = !(inRms < 1e-3f || (inL2 + inR2) < 1e-9)
        val programme = blockAudible && inRms > 0.10f * inRmsEnv
        // Exact loudness rider: the output is low + g·rest, so its energy is a quadratic in g:
        //   E(g) = lowTot + 2·g·crossTot + g²·restTot; solve E(g) = inTot for the positive root.
        // It accounts for the real phase relation between the low band (LR4 LP) and the spatial layer
        // (a plain inSceneRms/restRms ratio assumed uncorrelated bands and lost 1-2 dB on material with
        // energy near the 180 Hz crossover).
        val inTot2 = inL2 + inR2
        val disc = crossTot * crossTot + restTot * (inTot2 - lowTot)
        val dest = if (restTot > 1e-12 && inTot2 > 1e-12 && disc >= 0.0) {
            ((-crossTot + sqrt(disc)) / restTot).toFloat().coerceIn(RMS_MIN_GAIN, RMS_MAX_GAIN)
        } else 1f
        // The peak guard can cap the gain the rider asks for (hot, high-crest material): the rider
        // targets the gain actually deliverable under the 0.985 FS ceiling so both never fight.
        val pkDest = mixPeak(dest)
        val rmsTarget = if (pkDest > OUT_CEILING) max(RMS_MIN_GAIN, dest * OUT_CEILING / pkDest) else dest
        val kRms = (1f - exp(-n.toDouble() / (sampleRate * RMS_TAU_S))).toFloat()
        // The rider only learns from programme-level blocks: on a noise floor / tail its target would
        // follow the tail-to-noise ratio and drift (measured: gain fell to 0.84 in every phrase gap,
        // then the first 0.5 s of the next phrase came out 1.2 dB low and flagged the guardian).
        if (programme) rmsGain += (rmsTarget - rmsGain) * kRms
        // v0.28 peak guard: instant attack on the REAL mix (low + rest), slow release (~220 ms).
        // v0.27 trimmed the un-scaled rest and snapped to its floor: because low (input - HP8 scene)
        // and the orbited scene share the 180-300 Hz region, their phase relation changes with the
        // azimuth and the old trim bounced between 1.00 and 0.40 (-8 dB pumping, measured). Here the
        // gain is always the exact factor that brings this block's real peak to 0.985 FS, then it
        // releases smoothly; the floor (0.30) only applies to extreme peaks, the absolute ±1 clamp
        // and the hard-ceiling bisection below remain the last safety nets.
        val kGuardRel = (1f - exp(-n.toDouble() / (sampleRate * PEAK_GUARD_RELEASE_S))).toFloat()
        val kGuardAtk = (1f - exp(-n.toDouble() / (sampleRate * PEAK_GUARD_ATTACK_S))).toFloat()
        val pkRms = mixPeak(rmsGain)
        val guardNeed = if (pkRms > OUT_CEILING) (OUT_CEILING / pkRms).coerceAtLeast(PEAK_GUARD_FLOOR) else 1f
        if (guardNeed < outTrim) outTrim += (guardNeed - outTrim) * kGuardAtk else outTrim += (1f - outTrim) * kGuardRel
        if (outTrim > 1f) outTrim = 1f
        var g = outTrim * rmsGain
        // Hard ceiling on the real mix, only when the bass alone leaves some headroom below it.
        if (lowPeak < HARD_CEILING - 0.02f && mixPeak(g) > HARD_CEILING) {
            var lo = 0f; var hi = g
            repeat(7) { val mid = (lo + hi) * 0.5f; if (mixPeak(mid) > HARD_CEILING) hi = mid else lo = mid }
            g = lo
        }
        // ---------- Final output + measurements on the REAL output
        var finTot = 0.0; var finSide2 = 0.0; var finL2 = 0.0; var finR2 = 0.0; var finLR = 0.0
        var outBass2 = 0.0; var outBody2 = 0.0
        var outPeak = 0f
        for (i in 0 until n) {
            var a = lowOutL[i] + l[i] * g; var b = lowOutR[i] + r[i] * g
            if (a > 1f) a = 1f else if (a < -1f) a = -1f
            if (b > 1f) b = 1f else if (b < -1f) b = -1f
            l[i] = a; r[i] = b
            val aa = abs(a); val ab = abs(b)
            if (aa > outPeak) outPeak = aa
            if (ab > outPeak) outPeak = ab
            val x = a.toDouble(); val y = b.toDouble()
            val d = (x - y) * 0.5
            finTot += x * x + y * y; finSide2 += d * d; finL2 += x * x; finR2 += y * y; finLR += x * y
            // Output bass / body bands measured on the REAL output with the same filters as the input reference.
            val obl = outBassLpL.process(a); val obr = outBassLpR.process(b)
            outBass2 += obl.toDouble() * obl + obr.toDouble() * obr
            val bhpL = bodyHpL.process(a); val bhpR = bodyHpR.process(b)
            val blpL = bodyLpL.process(bhpL); val blpR = bodyLpR.process(bhpR)
            outBody2 += blpL.toDouble() * blpL + blpR.toDouble() * blpR
        }
        val outTot = finTot; outSide2 = finSide2; outL2 = finL2; outR2 = finR2; sumLR = finLR
        val outRms = sqrt(outTot / (2.0 * n)).toFloat()
        val inRmsD = inRms.toDouble()
        val inAll = inL2 + inR2
        // Loudness / bass / body deltas are measured on programme-level blocks only (see the gate
        // above): voice_solo was vetoed at every phrase end with Δbody +8 dB on a −26 dBFS tail.
        val rmsDeltaInstDb = if (programme && outRms > 1e-9f) (20.0 * log10(outRms / inRmsD)).toFloat() else 0f
        val kRmsD = (1f - exp(-n.toDouble() / (sampleRate * RMS_DELTA_TAU_S))).toFloat()
        rmsDeltaSmoothDb += (rmsDeltaInstDb - rmsDeltaSmoothDb) * kRmsD
        // Side share / correlation over ~0.35 s (energy averages).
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

        // ---- guardian state for the next blocks (peak excess vs held input-peak envelope)
        var reductions = guardianReductions
        inPeakEnv = max(inPeak, inPeakEnv * 0.94f)
        if (outPeakRaw > PEAK_EXCESS_GUARD * max(inPeakEnv, 2e-3f) && outPeakRaw > 0.6f) {
            guardScale = max(0.50f, guardScale - 0.05f); reductions++
        } else if (guardScale < 1f) {
            guardScale = min(1f, guardScale + 0.02f)
        }
        guardianReductions = reductions
        if (outTrim < 0.999f) trimmedBlocks++
        inputClipping = inPeak >= 0.999f

        // ---- publish telemetry
        tOrbitMix = appOrbit; tWideMix = appWide; tDryGain = dryG
        tAz = curAz; tAzHigh = curAzHigh; tDist = effDist; tElev = curElev
        tWidth = curWidth; tAir = curAir; tRefl = curRefl; tBassDb = curBassDb; tSideDb = curSideDb; tReverbDb = curRevDb
        tInPeak = inPeak; tOutPeak = outPeak; tInRms = inRms; tOutRms = outRms
        tSidePct = sidePct; tCorrelation = corr; tInSidePct = inSidePct; tInCorrelation = inCorr; tBalanceDb = outBal
        tRmsDeltaDb = rmsDeltaSmoothDb; tBassDeltaDb = bassDeltaDb; tBodyDeltaDb = bodyDeltaDb
        tDriftDb = driftDb; tPeakTrim = outTrim; tRmsGain = rmsGain
        tItdUs = curAz * ITD_MAX_MS * 1000f * HRTF_MID
        tItdHighUs = curAzHigh * ITD_MAX_MS * 1000f * HRTF_HIGH
        tInJump = inJump
        @Suppress("UNUSED_VARIABLE") val we = wetEnergy
        captureSnapshot(l, r, n)
        blocks++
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
    fun telemetry(): StageTelemetryV028 {
        val n = snapCount
        val sl = FloatArray(n); val sr = FloatArray(n)
        for (i in 0 until n) { sl[i] = snapL[i]; sr[i] = snapR[i] }
        return StageTelemetryV028(
            active = activeFlag, blocks = blocks, guardianReductions = guardianReductions,
            neutralBlocks = neutralBlocks, trimmedBlocks = trimmedBlocks, inputClipping = inputClipping,
            appliedOrbitMix = tOrbitMix, appliedWideMix = tWideMix, appliedSideBoostDb = tSideDb, appliedDryGain = tDryGain,
            appliedAzimuth = tAz, appliedAzimuthHigh = tAzHigh, appliedDistance = tDist, appliedElevation = tElev,
            appliedWidth = tWidth, appliedAir = tAir, appliedReflections = tRefl, appliedReverbDb = tReverbDb,
            appliedBassDb = tBassDb, inPeak = tInPeak, outPeak = tOutPeak, inRms = tInRms, outRms = tOutRms,
            sidePct = tSidePct, balanceDb = tBalanceDb, correlation = tCorrelation,
            inSidePct = tInSidePct, inCorrelation = tInCorrelation,
            rmsDeltaDb = tRmsDeltaDb, bassBandDeltaDb = tBassDeltaDb, bodyDeltaDb = tBodyDeltaDb,
            driftDb = tDriftDb, peakTrim = tPeakTrim, rmsGain = tRmsGain, itdUs = tItdUs, itdHighUs = tItdHighUs,
            inJump = tInJump, snapshotL = sl, snapshotR = sr,
        )
    }

    // Fast accessors used by EngineCore diagnostics / tests (no allocation).
    fun blocksProcessed(): Long = blocks
    fun guardianReductionCount(): Long = guardianReductions
    fun neutralBlockCount(): Long = neutralBlocks
    fun appliedOrbitMix(): Float = tOrbitMix
    fun appliedWideMix(): Float = tWideMix
    fun appliedSideBoostDb(): Float = tSideDb
    fun appliedAzimuth(): Float = tAz
    fun appliedAzimuthHigh(): Float = tAzHigh
    fun appliedDistance(): Float = tDist
    fun appliedBassDb(): Float = tBassDb
    fun appliedReverbDb(): Float = tReverbDb
    fun lastSidePct(): Float = tSidePct
    fun lastBalanceDb(): Float = tBalanceDb
    fun lastCorrelation(): Float = tCorrelation
    fun lastRmsDeltaDb(): Float = tRmsDeltaDb
    fun lastBassDeltaDb(): Float = tBassDeltaDb
    fun lastBodyDeltaDb(): Float = tBodyDeltaDb
    fun lastDriftDb(): Float = tDriftDb
    fun lastOutPeak(): Float = tOutPeak
    fun lastInPeak(): Float = tInPeak
    fun lastPeakTrim(): Float = tPeakTrim
    fun lastRmsGain(): Float = tRmsGain
    fun lastItdUs(): Float = tItdUs
    fun lastItdHighUs(): Float = tItdHighUs
    fun lastTrimmedBlocks(): Long = trimmedBlocks
    fun lastInputClipping(): Boolean = inputClipping
}
