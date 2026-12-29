package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.dsp.DspMath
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
 * v0.25 — SMART music spatial stage (audio thread: no allocation, no lock, no I/O).
 *
 * It transforms the MUSIC signal itself (stereo in, stereo out) instead of adding sounds. It is
 * inserted once in [com.sonicsphere.core.engine.EngineCore] on the music path (after the user's
 * preset layers and before dynamics / final limiter), and is controlled by an immutable
 * [SpatialDirectiveV025] produced at ~20 Hz on the control thread.
 *
 * Signal flow (100 % wet on the music, no parallel blend, no synthetic source):
 *   1. mid/side split, complementary 3-band split (one-pole LP + subtraction): bass < 180 Hz,
 *      low-mid 180 Hz..2.5 kHz, high > 2.5 kHz; the three bands sum EXACTLY to the input;
 *   2. stereo width: side gain per band (low-mid +0.35 x width, high +0.70 x width, spherical adds
 *      0.25 / 0.55), mid compensated by 1/(1+0.18 x extra) so loudness stays close; the bass side
 *      is never amplified, narrowed or moved;
 *   3. focus: equal-power lateral pan of the above-bass part (+-0.32 pan = +-4.5 dB max), or, when
 *      [SpatialDirectiveV025.focusBand] is set (focus engine level 2), of the high band ONLY
 *      (> 2.5 kHz): the bass and the low-mids stay centred (a band is not an instrument);
 *   4. Bass Intelligence: +-1.5 dB gain on the bass band mid only (no side bass energy added);
 *   5. depth / spherical: two damped early reflections (12.5 / 21.3 ms from the mid, 5.2 kHz LP),
 *      air absorption (one-pole LP 17 kHz -> 7 kHz at depth 1), distance attenuation (-1.5 dB max)
 *      and a shared Freeverb-style [ReverbUnit] fed by the post-widening mid (wet 0..0.16);
 *   6. Audio Quality Guardian (audio-thread part): slow RMS rider toward the input RMS (0.6 s),
 *      output peak trim (target ceiling 0.985 FS, hard guarantee <= 0.999), width guard from the
 *      side-energy share (> 38 %), effect reduction when the peak excess is too high (> 1.25x
 *      input peak while above 0.5 FS). The focus is a deliberate lateral shift, bounded by design
 *      to +-4.55 dB (equal-power, above 180 Hz, never on bass); the L/R drift is measured and
 *      reported, and the control-thread Audio Quality Guardian vetoes the focus if the drift ever
 *      exceeds 3.5 dB (above the +-2.8 dB the director can request). Telemetry exposes what was
 *      really applied and measured.
 *
 * Neutral state: when the directive is inactive, or every applied parameter is ~0, the stage is a
 * bit-exact passthrough (it does not touch the buffers). When all parameters are 0 but the stage
 * is active, the reconstruction is the input (up to float rounding of the band sum), so the
 * guardian can always bring the music back to a neutral treatment.
 *
 * Parameter smoothing: one-pole 150 ms per block. Reverb tail drains to exact silence.
 */
class MusicSpatialStageV025(private val sampleRate: Int, private val maxFrames: Int = 2048) {
    companion object {
        const val SNAP_SIZE = 256
        const val BASS_SPLIT_HZ = 180f
        const val HIGH_SPLIT_HZ = 2500f
        const val FOCUS_PAN_MAX = 0.32f
        const val WIDTH_SIDE_MID = 0.35f
        const val WIDTH_SIDE_HIGH = 0.70f
        const val SPHERICAL_SIDE_MID = 0.25f
        const val SPHERICAL_SIDE_HIGH = 0.55f
        const val MAX_SIDE_GAIN = 2.20f
        const val MIN_SIDE_GAIN = 0.30f
        const val MID_COMP = 0.18f
        const val DEPTH_ATTEN_DB = 1.5f
        const val REFL_MID_AMT = 0.24f
        const val REFL_SPHERICAL_AMT = 0.10f
        const val MAX_REVERB_WET = 0.20f
        const val OUT_CEILING = 0.985f
        const val HARD_CEILING = 0.998f
        const val PARAM_TAU_S = 0.150f
        const val RMS_TAU_S = 0.600f
        const val RMS_DELTA_TAU_S = 0.400f
        const val DRIFT_TAU_S = 1.500f
        const val SIDE_GUARD_PCT = 38f
        const val PEAK_EXCESS_GUARD = 1.25f
        const val FOCUS_PAN_DB = 4.55f
        private const val SQRT2 = 1.41421356f
        private const val REFL_RING = 2048
    }

    private val bassM = OnePole(); private val bassS = OnePole()
    private val highM = OnePole(); private val highS = OnePole()
    private val airL = OnePole(); private val airR = OnePole()
    private val reflLpL = OnePole(); private val reflLpR = OnePole()
    private var lastAirCut = -1f

    private val reflBuf = FloatArray(REFL_RING)
    private var reflPos = 0
    private val reflD1 = (0.0125f * sampleRate).toInt().coerceIn(1, REFL_RING - 2)
    private val reflD2 = (0.0213f * sampleRate).toInt().coerceIn(1, REFL_RING - 2)

    private val reverb = ReverbUnit(sampleRate, maxFrames)
    private val sendBuf = FloatArray(maxFrames)
    private val wetL = FloatArray(maxFrames)
    private val wetR = FloatArray(maxFrames)
    private val outL = FloatArray(maxFrames)
    private val outR = FloatArray(maxFrames)
    private var tailEnergy = 0f

    // Smoothed parameters really applied (reported by telemetry).
    private var curWidth = 0f
    private var curDepth = 0f
    private var curFocus = 0f
    private var curBandFocus = 0f
    private var curSpherical = 0f
    private var curBassDb = 0f
    private var curReverb = 0f
    private var curStyle = AtmosphereStyle.DIRECTOR

    // Guardian state (audio thread).
    private var guardScale = 1f
    private var widthGuard = 1f
    private var outTrim = 1f
    private var rmsGain = 1f
    private var driftDb = 0f
    private var rmsDeltaSmoothDb = 0f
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
    @Volatile private var tAppliedFocus = 0f
    @Volatile private var tAppliedSpherical = 0f
    @Volatile private var tAppliedBassDb = 0f
    @Volatile private var tAppliedReverb = 0f
    @Volatile private var tInPeak = 0f
    @Volatile private var tOutPeak = 0f
    @Volatile private var tInRms = 0f
    @Volatile private var tOutRms = 0f
    @Volatile private var tSidePct = 0f
    @Volatile private var tBalanceDb = 0f
    @Volatile private var tCorrelation = 1f
    @Volatile private var tRmsDeltaDb = 0f
    @Volatile private var tBassDeltaDb = 0f
    @Volatile private var tRestDeltaDb = 0f
    @Volatile private var tDriftDb = 0f
    @Volatile private var tPeakTrim = 1f
    @Volatile private var tRmsGain = 1f
    private val snapL = FloatArray(SNAP_SIZE)
    private val snapR = FloatArray(SNAP_SIZE)
    @Volatile private var snapCount = 0

    init {
        bassM.setCutoff(sampleRate, BASS_SPLIT_HZ); bassS.setCutoff(sampleRate, BASS_SPLIT_HZ)
        highM.setCutoff(sampleRate, HIGH_SPLIT_HZ); highS.setCutoff(sampleRate, HIGH_SPLIT_HZ)
        reflLpL.setCutoff(sampleRate, 5200f); reflLpR.setCutoff(sampleRate, 5200f)
        lastAirCut = 17000f
        airL.setCutoff(sampleRate, lastAirCut); airR.setCutoff(sampleRate, lastAirCut)
    }

    /** True when the stage is enabled by the current directive (active flag, not "effect audible"). */
    val isActive: Boolean get() = activeFlag

    /** Lightweight stop (bypass, pause): clears the processing state, keeps the counters. */
    fun clear() {
        if (!wasActive && !activeFlag) return
        clearProcessing()
        wasActive = false
        activeFlag = false
        tAppliedWidth = 0f; tAppliedDepth = 0f; tAppliedFocus = 0f; tAppliedSpherical = 0f
        tAppliedBassDb = 0f; tAppliedReverb = 0f
    }

    fun reset() {
        clearProcessing()
        blocks = 0L; guardianReductions = 0L; neutralBlocks = 0L; trimmedBlocks = 0L
        activeFlag = false; inputClipping = false
        tAppliedWidth = 0f; tAppliedDepth = 0f; tAppliedFocus = 0f; tAppliedSpherical = 0f
        tAppliedBassDb = 0f; tAppliedReverb = 0f
        tInPeak = 0f; tOutPeak = 0f; tInRms = 0f; tOutRms = 0f; tSidePct = 0f; tBalanceDb = 0f
        tCorrelation = 1f; tRmsDeltaDb = 0f; tBassDeltaDb = 0f; tRestDeltaDb = 0f; tDriftDb = 0f
        tPeakTrim = 1f; tRmsGain = 1f; snapCount = 0
    }

    private fun clearProcessing() {
        bassM.reset(); bassS.reset(); highM.reset(); highS.reset()
        airL.reset(); airR.reset(); reflLpL.reset(); reflLpR.reset()
        java.util.Arrays.fill(reflBuf, 0f); reflPos = 0
        reverb.reset(); tailEnergy = 0f
        java.util.Arrays.fill(sendBuf, 0f); java.util.Arrays.fill(wetL, 0f); java.util.Arrays.fill(wetR, 0f)
        curWidth = 0f; curDepth = 0f; curFocus = 0f; curBandFocus = 0f; curSpherical = 0f
        curBassDb = 0f; curReverb = 0f
        guardScale = 1f; widthGuard = 1f; outTrim = 1f; rmsGain = 1f; driftDb = 0f; rmsDeltaSmoothDb = 0f
        lastAirCut = 17000f
        airL.setCutoff(sampleRate, lastAirCut); airR.setCutoff(sampleRate, lastAirCut)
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
    fun process(l: FloatArray, r: FloatArray, nIn: Int, d: SpatialDirectiveV025?) {
        val n = min(nIn, maxFrames)
        if (n <= 0) return
        if (d == null || !d.active) {
            if (wasActive) { clearProcessing(); wasActive = false }
            activeFlag = false
            tAppliedWidth = 0f; tAppliedDepth = 0f; tAppliedFocus = 0f; tAppliedSpherical = 0f
            tAppliedBassDb = 0f; tAppliedReverb = 0f
            captureSnapshot(l, r, n)
            return
        }
        wasActive = true
        activeFlag = true
        curStyle = d.style

        val comps = d.components
        val gOn = (comps and SpatialDirectiveV025.COMPONENT_GLOBAL) != 0
        val fOn = (comps and SpatialDirectiveV025.COMPONENT_FOCUS) != 0
        val bOn = (comps and SpatialDirectiveV025.COMPONENT_BASS) != 0
        var tw = if (gOn) d.width.coerceIn(-1f, 1f) else 0f
        var td = if (gOn) d.depth.coerceIn(0f, 1f) else 0f
        var tsph = if (gOn) d.spherical.coerceIn(0f, 1f) else 0f
        var trev = if (gOn) d.reverb.coerceIn(0f, MAX_REVERB_WET) else 0f
        var tf = if (fOn) d.focusX.coerceIn(-1f, 1f) else 0f
        var tband = if (fOn && d.focusBand) 1f else 0f
        var tb = if (bOn) d.bassGainDb.coerceIn(-1.5f, 1.5f) else 0f
        if (d.neutral) { tw = 0f; td = 0f; tsph = 0f; trev = 0f; tf = 0f; tband = 0f; tb = 0f }
        if (d.protectVoice) {
            // Vocal protection enforced by the stage itself (never relies on the director alone).
            tw = tw.coerceIn(-0.15f, 0.08f)
            td = min(td, 0.08f)
            tsph = min(tsph, 0.06f)
            trev = min(trev, 0.03f)
            tf *= 0.25f
            tband = 0f
        }
        // Audio Quality Guardian action on the requested amount.
        if (tw > 0f) tw *= guardScale * widthGuard else tw *= guardScale
        td *= guardScale; tsph *= guardScale; trev *= guardScale
        tf *= guardScale
        tb *= guardScale

        val k = (1f - exp(-n.toDouble() / (sampleRate * PARAM_TAU_S))).toFloat()
        curWidth = smooth(curWidth, tw, k)
        curDepth = smooth(curDepth, td, k)
        curFocus = smooth(curFocus, tf, k)
        curBandFocus = smooth(curBandFocus, tband, k)
        curSpherical = smooth(curSpherical, tsph, k)
        curBassDb = smooth(curBassDb, tb, k)
        curReverb = smooth(curReverb, trev, k)

        val neutral = abs(curWidth) < 1e-3f && curDepth < 1e-3f && abs(curFocus) < 1e-3f &&
            curSpherical < 1e-3f && abs(curBassDb) < 1e-3f && curReverb < 1e-3f && tailEnergy < 1e-7f
        if (neutral) {
            neutralBlocks++
            activeFlag = true
            tAppliedWidth = 0f; tAppliedDepth = 0f; tAppliedFocus = 0f; tAppliedSpherical = 0f
            tAppliedBassDb = 0f; tAppliedReverb = 0f
            captureSnapshot(l, r, n)
            blocks++
            return
        }

        val bassF = DspMath.dbToGain(curBassDb)
        val gMidS = (1f + curWidth * WIDTH_SIDE_MID + curSpherical * SPHERICAL_SIDE_MID).coerceIn(MIN_SIDE_GAIN, MAX_SIDE_GAIN)
        val gHighS = (1f + curWidth * WIDTH_SIDE_HIGH + curSpherical * SPHERICAL_SIDE_HIGH).coerceIn(MIN_SIDE_GAIN, MAX_SIDE_GAIN)
        val gMidM = 1f / (1f + MID_COMP * max(0f, gMidS - 1f))
        val gHighM = 1f / (1f + MID_COMP * max(0f, gHighS - 1f))
        val bandAmt = curBandFocus.coerceIn(0f, 1f)
        val useFocus = abs(curFocus) > 1e-4f
        val panAngle = ((curFocus * FOCUS_PAN_MAX + 1f) * (PI.toFloat() / 4f)).coerceIn(0.35f, 1.15f)
        val gL = cos(panAngle) * SQRT2
        val gR = sin(panAngle) * SQRT2
        val refAmt = (REFL_MID_AMT * curDepth + REFL_SPHERICAL_AMT * curSpherical).coerceIn(0f, 0.36f)
        val useAir = curDepth > 1e-3f || curSpherical > 1e-3f
        val distGain = 10f.pow(-(DEPTH_ATTEN_DB / 20f) * curDepth)
        val airCut = (minOf(17000f, sampleRate * 0.45f) - (minOf(17000f, sampleRate * 0.45f) - 5000f) *
            (0.62f * curDepth + 0.20f * curSpherical).coerceIn(0f, 1f)).coerceIn(5000f, minOf(17000f, sampleRate * 0.45f))
        if (abs(airCut - lastAirCut) > 5f) {
            lastAirCut = airCut
            airL.setCutoff(sampleRate, airCut); airR.setCutoff(sampleRate, airCut)
        }
        val doReverb = curReverb > 0.002f || tailEnergy > 1e-8f
        if (doReverb) {
            reverb.roomSize = when (curStyle) {
                AtmosphereStyle.DREAMSCAPE -> 0.74f
                AtmosphereStyle.CINEMATIC -> 0.66f
                else -> 0.56f
            }
            reverb.damping = when (curStyle) {
                AtmosphereStyle.DREAMSCAPE -> 0.40f
                AtmosphereStyle.CINEMATIC -> 0.48f
                else -> 0.56f
            }
            reverb.width = 0.95f
            reverb.preDelayMs = when (curStyle) {
                AtmosphereStyle.DREAMSCAPE -> 34f
                AtmosphereStyle.CINEMATIC -> 26f
                else -> 18f
            }
        }

        var inPeak = 0f
        var inL2 = 0.0
        var inR2 = 0.0
        var inBass = 0.0
        var outBass = 0.0
        var inRest2 = 0.0
        var outRest2 = 0.0
        var sendEnergy = 0f

        for (i in 0 until n) {
            var lv = l[i]; var rv = r[i]
            if (!lv.isFinite()) lv = 0f
            if (!rv.isFinite()) rv = 0f
            val al = abs(lv); val ar = abs(rv)
            if (al > inPeak) inPeak = al
            if (ar > inPeak) inPeak = ar
            val ll = lv.toDouble(); val rr = rv.toDouble()
            inL2 += ll * ll; inR2 += rr * rr

            val m = (lv + rv) * 0.5f
            val s = (lv - rv) * 0.5f
            val bM = bassM.process(m)
            val restM = m - bM
            val hM = highM.process(restM)
            val midM = restM - hM
            val bS = bassS.process(s)
            val restS = s - bS
            val hS = highS.process(restS)
            val midS = restS - hS
            val rmD = restM.toDouble(); val rsD = restS.toDouble()
            inRest2 += rmD * rmD + rsD * rsD

            val bOrigL = (bM + bS).toDouble(); val bOrigR = (bM - bS).toDouble()
            inBass += bOrigL * bOrigL + bOrigR * bOrigR

            val bMg = bM * bassF
            val bOutL = bMg + bS
            val bOutR = bMg - bS
            val boL = bOutL.toDouble(); val boR = bOutR.toDouble()
            outBass += boL * boL + boR * boR

            // hM / hS = low-mid band (180 Hz..2.5 kHz, LP output); midM / midS = high band (> 2.5 kHz).
            val hMo = hM * gMidM + midM * gHighM
            val hSo = hS * gMidS + midS * gHighS
            val hMoD = hMo.toDouble(); val hSoD = hSo.toDouble()
            outRest2 += hMoD * hMoD + hSoD * hSoD
            val mm = bMg + hMo
            val ss = bS + hSo
            var oL = mm + ss
            var oR = mm - ss
            if (useFocus) {
                val oLg = bOutL + (oL - bOutL) * gL
                val oRg = bOutR + (oR - bOutR) * gR
                if (bandAmt > 0.001f) {
                    // Level 2: only the high band (> 2.5 kHz) is panned.
                    val hL = midM * gHighM + midS * gHighS
                    val hR = midM * gHighM - midS * gHighS
                    val oLb = oL + hL * (gL - 1f)
                    val oRb = oR + hR * (gR - 1f)
                    oL = oLg + (oLb - oLg) * bandAmt
                    oR = oRg + (oRb - oRg) * bandAmt
                } else {
                    oL = oLg; oR = oRg
                }
            }

            // Early reflections from the post-widening mid.
            reflBuf[reflPos] = mm
            var i1 = reflPos - reflD1; if (i1 < 0) i1 += REFL_RING
            var i2 = reflPos - reflD2; if (i2 < 0) i2 += REFL_RING
            val rl = reflBuf[i1]; val rr2 = reflBuf[i2]
            reflPos++; if (reflPos >= REFL_RING) reflPos = 0
            if (refAmt > 1e-4f) {
                oL += reflLpL.process(rl) * refAmt
                oR += reflLpR.process(rr2) * refAmt
            }
            // Air absorption + distance (skipped when no depth / spherical is requested).
            if (useAir) {
                oL = airL.process(oL) * distGain
                oR = airR.process(oR) * distGain
            } else {
                oL *= distGain; oR *= distGain
            }
            sendBuf[i] = mm
            sendEnergy += mm * mm
            outL[i] = oL; outR[i] = oR
        }

        // Shared reverb on the post-widening mid (depth / spherical support).
        var wetPeak = 0f
        if (doReverb) {
            reverb.processWet(sendBuf, sendBuf, wetL, wetR, n)
            val wr = curReverb
            for (i in 0 until n) {
                val wl = wetL[i] * wr; val wrr = wetR[i] * wr
                outL[i] += wl; outR[i] += wrr
                val aw = max(abs(wl), abs(wrr))
                if (aw > wetPeak) wetPeak = aw
            }
            val sendRms = sqrt(sendEnergy / max(1, n))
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
        for (i in 0 until n) {
            val a = outL[i]; val b = outR[i]
            val aa = abs(a); val ab = abs(b)
            if (aa > outPeakRaw) outPeakRaw = aa
            if (ab > outPeakRaw) outPeakRaw = ab
            val x = a.toDouble(); val y = b.toDouble()
            val d = (x - y) * 0.5
            outTot += x * x + y * y
            outSide2 += d * d
            outL2 += x * x; outR2 += y * y; sumLR += x * y
        }

        // -------- Audio Quality Guardian trims (peak, slow RMS rider)
        val targetTrim = if (outPeakRaw > OUT_CEILING) OUT_CEILING / outPeakRaw else 1f
        if (targetTrim < outTrim) outTrim = targetTrim
        else outTrim += (targetTrim - outTrim) * 0.25f
        if (outTrim > 1f) outTrim = 1f
        val inRms = sqrt(inTot(inL2, inR2) / (2.0 * n)).toFloat()
        val outRmsRaw = sqrt(outTot / (2.0 * n)).toFloat()
        val rmsTarget = if (outRmsRaw > 1e-6f && inRms > 1e-6f) (inRms / outRmsRaw).coerceIn(0.80f, 1.25f) else 1f
        val kRms = (1f - exp(-n.toDouble() / (sampleRate * RMS_TAU_S))).toFloat()
        rmsGain += (rmsTarget - rmsGain) * kRms
        var g = outTrim * rmsGain
        if (outPeakRaw * g > HARD_CEILING) g = HARD_CEILING / outPeakRaw
        for (i in 0 until n) {
            var a = outL[i] * g; var b = outR[i] * g
            if (a > 1f) a = 1f else if (a < -1f) a = -1f
            if (b > 1f) b = 1f else if (b < -1f) b = -1f
            l[i] = a; r[i] = b
        }
        val g2 = g.toDouble() * g
        val outRms = (outRmsRaw * g).toFloat()
        val outPeak = outPeakRaw * g
        val inRmsD = inRms.toDouble()
        // A band delta is meaningful only when that band carries energy in the input (>= 2 % of the block)
        // and the input block is not near-silent (block RMS >= -60 dBFS). Otherwise the ratio of two tiny
        // numbers (e.g. near-pure-bass block, reverb tail after a note) gave spurious +-120 dB deltas that
        // tripped the guardian. The result is reported as 0 dB (criterion not applicable, no false veto).
        val inAll = inTot(inL2, inR2)
        val blockAudible = !(inRms < 1e-3f || inAll < 1e-9)
        val rmsDeltaInstDb = if (blockAudible && outRms > 1e-9f) (20.0 * log10(outRms / inRmsD)).toFloat() else 0f
        // Block-level level change smoothed over 0.4 s: single-block transients (drum hit trimmed by the peak
        // trim, reverb tail after a note) do not trip the +-1.8 dB guardian criterion; a sustained level
        // change still does, after about half a second.
        val kRmsD = (1f - exp(-n.toDouble() / (sampleRate * RMS_DELTA_TAU_S))).toFloat()
        if (blockAudible) rmsDeltaSmoothDb += (rmsDeltaInstDb - rmsDeltaSmoothDb) * kRmsD
        val rmsDeltaDb = rmsDeltaSmoothDb
        val sidePct = if (outTot > 1e-12) (100.0 * outSide2 / outTot).toFloat().coerceIn(0f, 100f) else 0f
        val corr = if (outL2 > 1e-15 && outR2 > 1e-15) (sumLR / sqrt(outL2 * outR2)).toFloat().coerceIn(-1f, 1f) else 1f
        val outBal = if (outL2 > 1e-12 && outR2 > 1e-12) (10.0 * log10(outL2 / outR2)).toFloat() else 0f
        val inBal = if (inL2 > 1e-12 && inR2 > 1e-12) (10.0 * log10(inL2 / inR2)).toFloat() else 0f
        val kDrift = (1f - exp(-n.toDouble() / (sampleRate * DRIFT_TAU_S))).toFloat()
        driftDb += ((outBal - inBal) - driftDb) * kDrift
        val bassDeltaDb = if (blockAudible && inBass > 0.02 * inAll && outBass > 1e-15) (10.0 * log10(outBass * g2 / inBass)).toFloat() else 0f
        // Rest band (> 180 Hz) energy measured on the reconstructed band signal itself (restM / restS at the
        // input, low-mid + high bands after gains at the output) instead of a total-minus-bass difference,
        // which contained cross terms and could cancel on near-pure-bass blocks.
        val inRest = 2.0 * inRest2
        val outRest = 2.0 * outRest2 * g2
        val restDeltaDb = if (blockAudible && inRest > 0.02 * inAll && outRest > 1e-15) (10.0 * log10(outRest / inRest)).toFloat() else 0f

        // -------- guardian state for the next blocks
        var reductions = guardianReductions
        if (sidePct > SIDE_GUARD_PCT && curWidth > 0.02f) {
            widthGuard = max(0.25f, widthGuard - 0.06f); reductions++
        } else if (widthGuard < 1f) {
            widthGuard = min(1f, widthGuard + 0.008f)
        }
        if (outPeakRaw > PEAK_EXCESS_GUARD * max(inPeak, 1e-4f) && outPeakRaw > 0.5f) {
            guardScale = max(0.30f, guardScale - 0.05f); reductions++
        } else if (guardScale < 1f) {
            guardScale = min(1f, guardScale + 0.005f)
        }
        guardianReductions = reductions
        if (outTrim < 0.999f) trimmedBlocks++
        inputClipping = inPeak >= 0.999f

        // -------- publish telemetry
        tAppliedWidth = curWidth; tAppliedDepth = curDepth; tAppliedFocus = curFocus
        tAppliedSpherical = curSpherical; tAppliedBassDb = curBassDb; tAppliedReverb = curReverb
        tInPeak = inPeak; tOutPeak = outPeak
        tInRms = inRms; tOutRms = outRms
        tSidePct = sidePct; tCorrelation = corr; tBalanceDb = outBal
        tRmsDeltaDb = rmsDeltaDb; tBassDeltaDb = bassDeltaDb; tRestDeltaDb = restDeltaDb
        tDriftDb = driftDb; tPeakTrim = outTrim; tRmsGain = rmsGain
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
    fun telemetry(): StageTelemetryV025 {
        val n = snapCount
        val sl = FloatArray(n); val sr = FloatArray(n)
        for (i in 0 until n) { sl[i] = snapL[i]; sr[i] = snapR[i] }
        return StageTelemetryV025(
            active = activeFlag, blocks = blocks, guardianReductions = guardianReductions,
            neutralBlocks = neutralBlocks, trimmedBlocks = trimmedBlocks, inputClipping = inputClipping,
            appliedWidth = tAppliedWidth, appliedDepth = tAppliedDepth, appliedFocus = tAppliedFocus,
            appliedSpherical = tAppliedSpherical, appliedBassDb = tAppliedBassDb, appliedReverb = tAppliedReverb,
            inPeak = tInPeak, outPeak = tOutPeak, inRms = tInRms, outRms = tOutRms,
            sidePct = tSidePct, balanceDb = tBalanceDb, correlation = tCorrelation,
            rmsDeltaDb = tRmsDeltaDb, bassBandDeltaDb = tBassDeltaDb, restBandDeltaDb = tRestDeltaDb,
            driftDb = tDriftDb, peakTrim = tPeakTrim, rmsGain = tRmsGain,
            snapshotL = sl, snapshotR = sr,
        )
    }

    // Fast accessors used by EngineCore diagnostics / tests (no allocation).
    fun blocksProcessed(): Long = blocks
    fun guardianReductionCount(): Long = guardianReductions
    fun neutralBlockCount(): Long = neutralBlocks
    fun appliedWidth(): Float = tAppliedWidth
    fun appliedDepth(): Float = tAppliedDepth
    fun appliedFocus(): Float = tAppliedFocus
    fun appliedSpherical(): Float = tAppliedSpherical
    fun appliedBassDb(): Float = tAppliedBassDb
    fun appliedReverb(): Float = tAppliedReverb
    fun lastSidePct(): Float = tSidePct
    fun lastBalanceDb(): Float = tBalanceDb
    fun lastCorrelation(): Float = tCorrelation
    fun lastRmsDeltaDb(): Float = tRmsDeltaDb
    fun lastBassDeltaDb(): Float = tBassDeltaDb
    fun lastRestDeltaDb(): Float = tRestDeltaDb
    fun lastDriftDb(): Float = tDriftDb
    fun lastOutPeak(): Float = tOutPeak
    fun lastInPeak(): Float = tInPeak
    fun lastPeakTrim(): Float = tPeakTrim
    fun lastRmsGain(): Float = tRmsGain
    fun lastTrimmedBlocks(): Long = trimmedBlocks
    fun lastInputClipping(): Boolean = inputClipping
}
