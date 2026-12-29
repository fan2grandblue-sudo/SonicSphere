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
 * v0.27 — Unified Intelligent Spatial Engine (audio thread: no allocation, no lock, no I/O).
 *
 * Audit of v0.26 (see docs/AUDIT_V027.md): SMART computed spatial treatments but they stayed
 * barely audible because the v0.26 stage only moved the SIDE "field" around an intact dry mid
 * (the voice, the lead, the kick — 80–95 % of the musical energy — never moved), with a 1.2 dB
 * ILD and no wet replacement of the dry signal. The old static modes (3D / 4D / 8D / 16D /
 * 360°) are clearly audible because they spatialise the WHOLE mix through the existing engines
 * (`SpatialUnit` / `ImmersiveUnit` / `ReverbUnit`), replace the dry signal with a wet mix, and
 * swing the full music (ILD up to ~12 dB + ITD 0.45 ms + head shadow) without a guardian that
 * re-centres everything.
 *
 * v0.27 therefore drives the EXISTING spatial engines on the music itself, with a real wet/dry
 * mix, and keeps the bass independent:
 *
 *   L,R ── HP4 180 Hz ──► scene (bass-free stereo) ──┬─ HP4 1.4 kHz ─► high band ─► SpatialUnit (orbit high)
 *   │                                                ├─ mid band ────► SpatialUnit (orbit body/voice)
 *   │                                                ├──────────────► ImmersiveUnit (wide / air / reflections)
 *   │                                                └──────────────► ReverbUnit (room, bass-free send)
 *   └─ low = input − scene (+ LP2 bass trim, Bass Intelligence ≤ 0 dB, never boosted, never
 *      widened, panned or sent to the room)
 *
 *   out = lowOut + dryG·scene + orbitMix·(orbitMid + orbitHigh) + wideMix·wide + reverbWet
 *   dryG = max(0, 1 − orbitMix − wideMix)     (same wet/dry rule as the old modes' parallel blend)
 *
 * Engines reused UNMODIFIED:
 *  - [SpatialUnit] (old 4D/8D engine): bounded equal-power pan + 25 % bed (ILD ~12 dB at full
 *    azimuth), ITD ≤ 0.45 ms on the far ear, head shadow 18 → 6 kHz, mild distance attenuation
 *    (≤ 4.5 dB) and air absorption (18 → 7.5 kHz), stereoKeep for the side;
 *  - [ImmersiveUnit] (old 360° / 3D engine): side widening per band (bass < 220 Hz kept centred),
 *    air lift, damped early reflections 12.5 / 21.3 ms;
 *  - [ReverbUnit] (8 comb + 4 all-pass Freeverb family), fed by the bass-free scene.
 *
 * Band-based treatment (prudent frequency analysis, NEVER a source separation): the body/voice
 * band (180 Hz–1.4 kHz) and the high band (> 1.4 kHz) each have their own orbit azimuth, so the
 * director can move the voice moderately under vocal protection while the highs trace a
 * different path. The bass band (< 180 Hz) is never spatialised.
 *
 * Neutral state: inactive/null directive → bit-exact passthrough; every parameter ~0 and no
 * reverb tail → exact reconstruction (low + scene = input). Parameter smoothing: one-pole 150 ms
 * per block. Audio-thread guardian: slow RMS rider to the input RMS (0.80..1.20), output peak
 * trim (0.985 FS, hard ceiling 0.998 FS), peak-excess effect reduction (> 1.60× the input-peak
 * envelope above 0.6 FS). No automatic width clamp: the control-thread [AudioQualityGuardianV027]
 * watches side share, correlation, balance (azimuth ~ 0), body band, bass and RMS.
 */
class MusicSpatialStageV027(private val sampleRate: Int, private val maxFrames: Int = 2048) {
    companion object {
        const val SNAP_SIZE = 256
        const val BASS_SPLIT_HZ = 180f
        const val HIGH_SPLIT_HZ = 1400f
        /** Normalised azimuth (-1..1) → radians for [SpatialUnit] (sin(az·π/2) = az). */
        const val AZ_TO_RAD = 1.5707964f
        const val STEREO_KEEP_MID = 0.90f
        const val STEREO_KEEP_HIGH = 0.90f
        const val HRTF_MID = 0.60f
        const val HRTF_HIGH = 0.72f
        const val ITD_MAX_MS = 0.45f
        /** Measured wet/send gain of the ReverbUnit (gain 1.0) for the three room settings (same calibration as v0.26). */
        const val REVERB_UNIT_DIRECTOR_DB = 0.9f
        const val REVERB_UNIT_CINE_DB = 2.6f
        const val REVERB_UNIT_DREAM_DB = 2.9f
        const val REVERB_MIN_DB = -60f
        /** Reverb wet never exceeds −6 dB relative to the bass-free send (the room stays behind the music). */
        const val REVERB_MAX_DB = -6f
        const val OUT_CEILING = 0.985f
        /** Floor of the adaptive trim applied to the spatial layer when peaks are hot (never removes it). */
        const val REST_MIN_TRIM = 0.35f
        const val HARD_CEILING = 0.998f
        const val PARAM_TAU_S = 0.150f
        const val RMS_TAU_S = 0.500f
        /** Loudness rider bounds: the scene never pays more than 1.9 dB nor boosts more than 1.6 dB. */
        const val RMS_MIN_GAIN = 0.75f
        const val RMS_MAX_GAIN = 1.30f
        const val RMS_DELTA_TAU_S = 0.400f
        const val STAT_TAU_S = 0.350f
        const val DRIFT_TAU_S = 1.500f
        /** Balance drift is accumulated only while both applied azimuths stay inside this window. */
        const val DRIFT_AZ_WINDOW = 0.12f
        const val PEAK_EXCESS_GUARD = 1.60f
    }

    // Bass split: HP4 180 Hz for the scene (LR4 = two cascaded biquads, -38 dB at 60 Hz), LP2 180 Hz
    // for the optional Bass Intelligence cut (exact reconstruction when the trim is 0 dB because
    // low = input - scene: low + scene = input).
    // Bass split of the scene: HP8 180 Hz (4 biquads per channel), low = input - scene (exact
    // reconstruction). The 8th-order slope keeps the 100-180 Hz region almost entirely out of
    // the spatialised scene, so the bass band stays independent of the orbit/width/reverb mix.
    private val bassHp1L = Biquad(); private val bassHp2L = Biquad(); private val bassHp3L = Biquad(); private val bassHp4L = Biquad()
    private val bassHp1R = Biquad(); private val bassHp2R = Biquad(); private val bassHp3R = Biquad(); private val bassHp4R = Biquad()
    private val bassLpL = Biquad(); private val bassLpR = Biquad()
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
    private var curStyle = AtmosphereStyle.DIRECTOR

    // Audio-thread guardian state.
    private var guardScale = 1f
    private var outTrim = 1f
    private var rmsGain = 1f
    private var driftDb = 0f
    private var rmsDeltaSmoothDb = 0f
    private var bassDeltaSmoothDb = 0f
    private var bodyDeltaSmoothDb = 0f
    private var inPeakEnv = 0f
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
    private var stOutTot = 0.0; private var stOutSide2 = 0.0; private var stOutL2 = 0.0; private var stOutR2 = 0.0; private var stOutLR = 0.0
    private var stInSide2 = 0.0; private var stInL2 = 0.0; private var stInR2 = 0.0; private var stInLR = 0.0
    private val snapL = FloatArray(SNAP_SIZE)
    private val snapR = FloatArray(SNAP_SIZE)
    @Volatile private var snapCount = 0

    init {
        bassHp1L.set(FilterType.HIGHPASS, sampleRate, BASS_SPLIT_HZ); bassHp2L.set(FilterType.HIGHPASS, sampleRate, BASS_SPLIT_HZ)
        bassHp3L.set(FilterType.HIGHPASS, sampleRate, BASS_SPLIT_HZ); bassHp4L.set(FilterType.HIGHPASS, sampleRate, BASS_SPLIT_HZ)
        bassHp1R.set(FilterType.HIGHPASS, sampleRate, BASS_SPLIT_HZ); bassHp2R.set(FilterType.HIGHPASS, sampleRate, BASS_SPLIT_HZ)
        bassHp3R.set(FilterType.HIGHPASS, sampleRate, BASS_SPLIT_HZ); bassHp4R.set(FilterType.HIGHPASS, sampleRate, BASS_SPLIT_HZ)
        bassLpL.set(FilterType.LOWPASS, sampleRate, BASS_SPLIT_HZ); bassLpR.set(FilterType.LOWPASS, sampleRate, BASS_SPLIT_HZ)
        highHp1L.set(FilterType.HIGHPASS, sampleRate, HIGH_SPLIT_HZ); highHp2L.set(FilterType.HIGHPASS, sampleRate, HIGH_SPLIT_HZ)
        highHp1R.set(FilterType.HIGHPASS, sampleRate, HIGH_SPLIT_HZ); highHp2R.set(FilterType.HIGHPASS, sampleRate, HIGH_SPLIT_HZ)
        bodyHpL.set(FilterType.HIGHPASS, sampleRate, BASS_SPLIT_HZ); bodyHpR.set(FilterType.HIGHPASS, sampleRate, BASS_SPLIT_HZ)
        bodyLpL.set(FilterType.LOWPASS, sampleRate, HIGH_SPLIT_HZ); bodyLpR.set(FilterType.LOWPASS, sampleRate, HIGH_SPLIT_HZ)
        outBassLpL.set(FilterType.LOWPASS, sampleRate, BASS_SPLIT_HZ); outBassLpR.set(FilterType.LOWPASS, sampleRate, BASS_SPLIT_HZ)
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
        tPeakTrim = 1f; tRmsGain = 1f; tItdUs = 0f; tItdHighUs = 0f; snapCount = 0
        publishNeutral()
    }

    private fun publishNeutral() {
        tOrbitMix = 0f; tWideMix = 0f; tDryGain = 1f; tAz = 0f; tAzHigh = 0f; tDist = 0f; tElev = 0f
        tWidth = 0f; tAir = 0f; tRefl = 0f; tBassDb = 0f; tReverbDb = REVERB_MIN_DB; tItdUs = 0f; tItdHighUs = 0f
    }

    private fun clearProcessing() {
        bassHp1L.reset(); bassHp2L.reset(); bassHp3L.reset(); bassHp4L.reset()
        bassHp1R.reset(); bassHp2R.reset(); bassHp3R.reset(); bassHp4R.reset()
        bassLpL.reset(); bassLpR.reset()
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
        curWidth = 0f; curAir = 0f; curRefl = 0f; curRevDb = REVERB_MIN_DB; curBassDb = 0f
        guardScale = 1f; outTrim = 1f; rmsGain = 1f; driftDb = 0f
        rmsDeltaSmoothDb = 0f; bassDeltaSmoothDb = 0f; bodyDeltaSmoothDb = 0f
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
    fun process(l: FloatArray, r: FloatArray, nIn: Int, d: SpatialDirectiveV027?) {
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
        val orbitOn = (comps and SpatialDirectiveV027.COMPONENT_ORBIT) != 0
        val wideOn = (comps and SpatialDirectiveV027.COMPONENT_WIDE) != 0
        val depthOn = (comps and SpatialDirectiveV027.COMPONENT_DEPTH) != 0
        val lateralOn = (comps and SpatialDirectiveV027.COMPONENT_LATERAL) != 0
        val bassOn = (comps and SpatialDirectiveV027.COMPONENT_BASS) != 0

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
        if (d.neutral) {
            tgtOrbit = 0f; tgtWide = 0f; tgtAz = 0f; tgtAzH = 0f; tgtDist = 0f; tgtElev = 0f
            tgtWidth = 0f; tgtAir = 0f; tgtRefl = 0f; tgtRev = REVERB_MIN_DB; tgtBass = 0f
        }
        // Audio Quality Guardian action on the requested amount.
        tgtOrbit *= guardScale; tgtWide *= guardScale; tgtAz *= guardScale; tgtAzH *= guardScale
        if (tgtBass < 0f) tgtBass *= guardScale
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
        curRevDb = if (tgtRev <= REVERB_MIN_DB + 0.5f && curRevDb <= REVERB_MIN_DB + 0.5f) REVERB_MIN_DB else smooth(curRevDb, tgtRev, k)

        val neutral = curOrbitMix < 1e-3f && curWideMix < 1e-3f && abs(curBassDb) < 1e-3f &&
            curRevDb <= REVERB_MIN_DB + 0.5f && tailEnergy < 1e-7f
        if (neutral) {
            neutralBlocks++
            activeFlag = true
            publishNeutral()
            tDryGain = 1f
            captureSnapshot(l, r, n)
            blocks++
            return
        }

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
        val dryG = max(0f, 1f - curOrbitMix - curWideMix)

        // ---------- Pass 1: split (exact reconstruction: low + scene = input) + band split
        var inPeak = 0f
        var inL2 = 0.0; var inR2 = 0.0; var inSide2 = 0.0; var inLR = 0.0
        var inBass2 = 0.0; var inBody2 = 0.0; var inScene2 = 0.0
        for (i in 0 until n) {
            var lv = l[i]; var rv = r[i]
            if (!lv.isFinite()) lv = 0f
            if (!rv.isFinite()) rv = 0f
            val al = abs(lv); val ar = abs(rv)
            if (al > inPeak) inPeak = al
            if (ar > inPeak) inPeak = ar
            val ll = lv.toDouble(); val rr = rv.toDouble()
            inL2 += ll * ll; inR2 += rr * rr
            val sd = (ll - rr) * 0.5; inSide2 += sd * sd; inLR += ll * rr

            val sl = bassHp4L.process(bassHp3L.process(bassHp2L.process(bassHp1L.process(lv))))
            val sr2 = bassHp4R.process(bassHp3R.process(bassHp2R.process(bassHp1R.process(rv))))
            sceneL[i] = sl; sceneR[i] = sr2
            inScene2 += sl.toDouble() * sl + sr2.toDouble() * sr2
            val lpL = bassLpL.process(lv); val lpR = bassLpR.process(rv)
            // Low part = input - scene (exact), with the Bass Intelligence cut on the LP2 bass band.
            lowOutL[i] = (lv - sl) + bassDelta * lpL
            lowOutR[i] = (rv - sr2) + bassDelta * lpR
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
        orbitMid.process(midBandsL, midBandsR, orbML, orbMR, 0, n, azRad, curElev, curDist, STEREO_KEEP_MID, HRTF_MID)
        orbitHigh.process(highL, highR, orbHL, orbHR, 0, n, azHighRad, curElev, curDist, STEREO_KEEP_HIGH, HRTF_HIGH)
        wide.width = curWidth
        wide.air = curAir
        wide.reflections = curRefl
        wide.process(wideL, wideR, n)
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

        // ---------- Pass 3: wet/dry mix (spatial part only in l/r; the bass is kept apart)
        var outPeakRaw = 0f
        var outTot = 0.0; var outSide2 = 0.0; var outL2 = 0.0; var outR2 = 0.0; var sumLR = 0.0
        var restTot = 0.0
        for (i in 0 until n) {
            var restL = dryG * sceneL[i] + curOrbitMix * (orbML[i] + orbHL[i]) + curWideMix * wideL[i]
            var restR = dryG * sceneR[i] + curOrbitMix * (orbMR[i] + orbHR[i]) + curWideMix * wideR[i]
            if (doReverb) { restL += wetL[i]; restR += wetR[i] }
            if (!restL.isFinite()) restL = 0f
            if (!restR.isFinite()) restR = 0f
            l[i] = restL; r[i] = restR
            restTot += restL.toDouble() * restL + restR.toDouble() * restR
            val mol = lowOutL[i] + restL; val mor = lowOutR[i] + restR
            val aa = abs(mol); val ab = abs(mor)
            if (aa > outPeakRaw) outPeakRaw = aa
            if (ab > outPeakRaw) outPeakRaw = ab
            val x = mol.toDouble(); val y = mor.toDouble()
            val d = (x - y) * 0.5
            outTot += x * x + y * y; outSide2 += d * d; outL2 += x * x; outR2 += y * y; sumLR += x * y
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
        var targetTrim = 1f
        if (outPeakRaw > OUT_CEILING) {
            var lo = 0f; var hi = 1f
            repeat(7) { val mid = (lo + hi) * 0.5f; if (mixPeak(mid) > OUT_CEILING) hi = mid else lo = mid }
            targetTrim = lo.coerceIn(REST_MIN_TRIM, 1f)
        }
        if (targetTrim < outTrim) outTrim = targetTrim else outTrim += (targetTrim - outTrim) * 0.25f
        if (outTrim > 1f) outTrim = 1f
        val inRms = sqrt((inL2 + inR2) / (2.0 * n)).toFloat()
        val outRmsRaw = sqrt(outTot / (2.0 * n)).toFloat()
        // The rider compares like with like: input spatial layer (scene = input - bass, HP8 180 Hz) against
        // the rendered spatial layer (rest = dry/ orbit / wide / wet). The bass keeps its own gain, so the
        // rider never has to compensate a bass loss/gain and can never boost the low band.
        val inSceneRms = sqrt(inScene2 / (2.0 * n)).toFloat()
        val restRmsRaw = sqrt(restTot / (2.0 * n)).toFloat()
        val rmsTarget = if (restRmsRaw > 1e-6f && inSceneRms > 1e-6f) (inSceneRms / restRmsRaw).coerceIn(RMS_MIN_GAIN, RMS_MAX_GAIN) else 1f
        val kRms = (1f - exp(-n.toDouble() / (sampleRate * RMS_TAU_S))).toFloat()
        rmsGain += (rmsTarget - rmsGain) * kRms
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
        outTot = finTot; outSide2 = finSide2; outL2 = finL2; outR2 = finR2; sumLR = finLR
        val outRms = sqrt(outTot / (2.0 * n)).toFloat()
        val inRmsD = inRms.toDouble()
        val inAll = inL2 + inR2
        val blockAudible = !(inRms < 1e-3f || inAll < 1e-9)
        val rmsDeltaInstDb = if (blockAudible && outRms > 1e-9f) (20.0 * log10(outRms / inRmsD)).toFloat() else 0f
        val kRmsD = (1f - exp(-n.toDouble() / (sampleRate * RMS_DELTA_TAU_S))).toFloat()
        if (blockAudible) rmsDeltaSmoothDb += (rmsDeltaInstDb - rmsDeltaSmoothDb) * kRmsD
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
        val bassDeltaInst = if (blockAudible && inBass2 > 0.02 * inAll && outBass2 > 1e-15) (10.0 * log10(outBass2 / inBass2)).toFloat() else 0f
        val bodyDeltaInst = if (blockAudible && inBody2 > 1e-12 && outBody2 > 1e-15) (10.0 * log10(outBody2 / inBody2)).toFloat() else 0f
        if (blockAudible) {
            bassDeltaSmoothDb += (bassDeltaInst - bassDeltaSmoothDb) * kRmsD
            bodyDeltaSmoothDb += (bodyDeltaInst - bodyDeltaSmoothDb) * kRmsD
        }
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
        tOrbitMix = curOrbitMix; tWideMix = curWideMix; tDryGain = dryG
        tAz = curAz; tAzHigh = curAzHigh; tDist = curDist; tElev = curElev
        tWidth = curWidth; tAir = curAir; tRefl = curRefl; tBassDb = curBassDb; tReverbDb = curRevDb
        tInPeak = inPeak; tOutPeak = outPeak; tInRms = inRms; tOutRms = outRms
        tSidePct = sidePct; tCorrelation = corr; tInSidePct = inSidePct; tInCorrelation = inCorr; tBalanceDb = outBal
        tRmsDeltaDb = rmsDeltaSmoothDb; tBassDeltaDb = bassDeltaDb; tBodyDeltaDb = bodyDeltaDb
        tDriftDb = driftDb; tPeakTrim = outTrim; tRmsGain = rmsGain
        tItdUs = curAz * ITD_MAX_MS * 1000f * HRTF_MID
        tItdHighUs = curAzHigh * ITD_MAX_MS * 1000f * HRTF_HIGH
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
    fun telemetry(): StageTelemetryV027 {
        val n = snapCount
        val sl = FloatArray(n); val sr = FloatArray(n)
        for (i in 0 until n) { sl[i] = snapL[i]; sr[i] = snapR[i] }
        return StageTelemetryV027(
            active = activeFlag, blocks = blocks, guardianReductions = guardianReductions,
            neutralBlocks = neutralBlocks, trimmedBlocks = trimmedBlocks, inputClipping = inputClipping,
            appliedOrbitMix = tOrbitMix, appliedWideMix = tWideMix, appliedDryGain = tDryGain,
            appliedAzimuth = tAz, appliedAzimuthHigh = tAzHigh, appliedDistance = tDist, appliedElevation = tElev,
            appliedWidth = tWidth, appliedAir = tAir, appliedReflections = tRefl, appliedReverbDb = tReverbDb,
            appliedBassDb = tBassDb, inPeak = tInPeak, outPeak = tOutPeak, inRms = tInRms, outRms = tOutRms,
            sidePct = tSidePct, balanceDb = tBalanceDb, correlation = tCorrelation,
            inSidePct = tInSidePct, inCorrelation = tInCorrelation,
            rmsDeltaDb = tRmsDeltaDb, bassBandDeltaDb = tBassDeltaDb, bodyDeltaDb = tBodyDeltaDb,
            driftDb = tDriftDb, peakTrim = tPeakTrim, rmsGain = tRmsGain, itdUs = tItdUs, itdHighUs = tItdHighUs,
            snapshotL = sl, snapshotR = sr,
        )
    }

    // Fast accessors used by EngineCore diagnostics / tests (no allocation).
    fun blocksProcessed(): Long = blocks
    fun guardianReductionCount(): Long = guardianReductions
    fun neutralBlockCount(): Long = neutralBlocks
    fun appliedOrbitMix(): Float = tOrbitMix
    fun appliedWideMix(): Float = tWideMix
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
