package com.sonicsphere.core.stage

import com.sonicsphere.core.dsp.DspMath
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v0.33 — Level-stable binaural unit (audio thread: no allocation, no lock).
 *
 * Same parametric "HRTF-lite" model as v0.32 ([BinauralExpansionUnitV032]): equal-power ILD pan
 * with a small centre bed, ITD on the leading ear, far-ear head shadow, distance air absorption,
 * elevation high-frequency tilt, and power matching to the layer input. It is NOT a measured
 * HRTF and adds no sound.
 *
 * v0.33 changes, driven by the v0.32 audit (docs/AUDIT_V033.md):
 *  1. **Static voice-carrier profile.** v0.32 drove ITD, distance, power-matching weight and the
 *     mid wet scale from a fast voice-confidence signal (60 ms attack / 300 ms release): that
 *     modulated the voice band while the piece played. The profile is now static: the mid layer
 *     (180–1400 Hz) ALWAYS uses the gentle shadow (17 → 9 kHz), no distance/air loss, power
 *     matching 100 % weighted (bounded 0.85–1.18), ITD ceiling 0.45 ms; the high/air layers use
 *     the open profile (shadow 15.5 → 3.5 kHz, ITD 0.65 ms, distance absorption, 55 % power
 *     matching). No parameter of the unit depends on a live "voice" estimate.
 *  2. **Deeper, cleaner pan law.** The centre bed is reduced (0.06 → 0.03) and the near-ear caps
 *     are raised slightly (voice 1.18 → 1.22, open 1.28 → 1.34) so the same azimuth command gives
 *     a wider, more audible inter-channel difference; the equal-power law stays monotone and
 *     symmetric in pan (identical left/right response, so no focus is created).
 *  3. **Power matching remains the level-stability tool**: for any pan position the block power
 *     of the layer is held at its input power (bounded slow gain), so a moving voice carrier
 *     changes ear balance without changing total voice level.
 *  4. **No phase-lag asymmetry**: the pan command is smoothed with one symmetric time constant
 *     (24 ms) for every layer, so L and R follow the same trajectory.
 */
class BinauralExpansionUnitV033(
    private val sampleRate: Int,
    /** true = mid / voice-carrier profile (gentle shadow, no distance/air loss, power matched). */
    private val voiceCarrier: Boolean,
) {
    private val ringSize = 256
    private val ring = FloatArray(ringSize)
    private var writePos = 0

    private val shadowL = OnePoleV033()
    private val shadowR = OnePoleV033()
    private val airL = OnePoleV033()
    private val airR = OnePoleV033()
    private val airBand = OnePoleV033()
    private var lastShadowLCut = -1f
    private var lastShadowRCut = -1f
    private var lastAirCut = -1f
    private val maxItdSamples = (if (voiceCarrier) ITD_MAX_MS_VOICE else ITD_MAX_MS_OPEN) * 0.001f * sampleRate
    private var smoothedPan = 0f
    private var smoothedDist = 0f
    private var smoothedElev = 0f
    private var smoothedKeep = 0f
    private var smoothedHrtf = 0f
    private var powerGain = 1f
    private var initialized = false

    init { airBand.setCutoff(sampleRate, 6000f) }

    fun reset() {
        java.util.Arrays.fill(ring, 0f)
        writePos = 0
        shadowL.reset(); shadowR.reset(); airL.reset(); airR.reset(); airBand.reset()
        smoothedPan = 0f; smoothedDist = 0f; smoothedElev = 0f; smoothedKeep = 0f; smoothedHrtf = 0f
        powerGain = 1f
        initialized = false
        lastShadowLCut = -1f; lastShadowRCut = -1f; lastAirCut = -1f
    }

    /** Current power-matching gain (linear, 1 = no compensation); diagnostic only. */
    fun powerGain(): Float = powerGain

    fun process(
        inL: FloatArray, inR: FloatArray, outL: FloatArray, outR: FloatArray,
        offset: Int, frames: Int, azimuthRad: Float, elevation: Float, distance: Float,
        stereoKeep: Float, hrtf: Float,
    ) {
        if (frames <= 0) return
        val pTarget = DspMath.clamp(sin(azimuthRad), -1f, 1f)
        val hrtfTarget = DspMath.clamp(hrtf, 0f, 1f)
        val distTarget = DspMath.clamp(distance, 0f, 1f)
        val keepTarget = DspMath.clamp(stereoKeep, 0f, 1f)
        val elevTarget = DspMath.clamp(elevation, -1f, 1f)
        if (!initialized) {
            smoothedPan = pTarget; smoothedDist = distTarget; smoothedElev = elevTarget
            smoothedKeep = keepTarget; smoothedHrtf = hrtfTarget
            initialized = true
        } else {
            val k = (1f - exp(-frames.toDouble() / (sampleRate * PAN_TAU_S))).toFloat()
            smoothedPan += (pTarget - smoothedPan) * k
            smoothedDist += (distTarget - smoothedDist) * k
            smoothedElev += (elevTarget - smoothedElev) * k
            smoothedKeep += (keepTarget - smoothedKeep) * k
            smoothedHrtf += (hrtfTarget - smoothedHrtf) * k
        }
        val pan = smoothedPan; val elev = smoothedElev
        val keep = smoothedKeep; val hrtfAmt = smoothedHrtf

        // ---- equal-power pan (symmetric in pan) with a small centre bed + near-ear cap.
        val effectivePan = pan * PAN_LIMIT
        val angle = (effectivePan + 1f) * (PI.toFloat() / 4f)
        val gL = cos(angle) * SQRT2
        val gR = sin(angle) * SQRT2
        var midGainL = PAN_BED + (1f - PAN_BED) * gL
        var midGainR = PAN_BED + (1f - PAN_BED) * gR
        val cap = if (voiceCarrier) NEAR_GAIN_CAP_VOICE else NEAR_GAIN_CAP_OPEN
        val peakG = max(midGainL, midGainR)
        if (peakG > cap) {
            val s = cap / peakG
            midGainL *= s; midGainR *= s
        }

        // ---- ITD: static per-layer ceiling, proportional to the pan command (symmetric).
        val itdL = if (pan > 0f) maxItdSamples * pan * hrtfAmt else 0f
        val itdR = if (pan < 0f) maxItdSamples * -pan * hrtfAmt else 0f

        // ---- head shadow (far ear only): gentle for the voice carrier, open for high/air.
        val shadowAmt = abs(pan) * hrtfAmt
        val farCut = if (voiceCarrier) 17000f - 8000f * shadowAmt else 15500f - 12000f * shadowAmt
        val nearCut = 20000f
        val cutL = if (pan > 0f) farCut else nearCut
        val cutR = if (pan < 0f) farCut else nearCut
        if (cutL != lastShadowLCut) { shadowL.setCutoff(sampleRate, cutL); lastShadowLCut = cutL }
        if (cutR != lastShadowRCut) { shadowR.setCutoff(sampleRate, cutR); lastShadowRCut = cutR }

        // ---- distance / air absorption: never on the voice carrier; on high/air the attenuation
        // is static (distance 0..1 → air low-pass 19 kHz → 4.2 kHz, gain 1 → 1/1.765).
        val distEff = if (voiceCarrier) 0f else smoothedDist
        if (distEff != lastAirCut) {
            val airCut = if (voiceCarrier) 20000f else 19000f * (1f - distEff) + 4200f * distEff
            airL.setCutoff(sampleRate, airCut); airR.setCutoff(sampleRate, airCut)
            lastAirCut = distEff
        }
        val distGain = if (voiceCarrier) 1f else 1f / (1f + 0.85f * distEff)
        val elevGain = (if (voiceCarrier) 0.42f else 0.58f) * elev

        // ---- pass 1: filtered, delayed, panned mid -> outL/outR; measure layer power.
        var inMidPow = 0.0
        var outMidPow = 0.0
        for (n in 0 until frames) {
            val i = offset + n
            val left = inL[i]; val right = inR[i]
            val m = (left + right) * 0.5f
            val mAir = airL.process(m)
            val high = mAir - airBand.process(mAir)
            val mid = mAir + high * elevGain
            ring[writePos] = mid
            val rl = readFrac(writePos, itdL)
            val rr = readFrac(writePos, itdR)
            writePos++
            if (writePos >= ringSize) writePos = 0
            val sl = shadowL.process(rl) * midGainL * distGain
            val sr2 = shadowR.process(rr) * midGainR * distGain
            outL[i] = sl
            outR[i] = sr2
            val md = m.toDouble()
            inMidPow += md * md
            outMidPow += sl.toDouble() * sl + sr2.toDouble() * sr2
        }

        // ---- power matching: compensate the gain removed by the unit's own filters + pan.
        // Voice carrier: 100 % (level-stable body); high/air: 55 % fixed (keeps part of the depth
        // level cue while avoiding a loudness drop on moving highs).
        val matchWeight = if (voiceCarrier) 1f else 0.55f
        var raw = 1f
        if (inMidPow > 1e-12 && outMidPow > 1e-12) {
            raw = sqrt(inMidPow / outMidPow).toFloat().coerceIn(POWER_MIN, POWER_MAX)
        }
        val target = 1f + (raw - 1f) * matchWeight
        val kPow = (1f - exp(-frames.toDouble() / (sampleRate * POWER_TAU_S))).toFloat()
        powerGain += (target - powerGain) * kPow
        val pg = powerGain

        // ---- pass 2: apply power gain to the mid part and add the preserved stereo side.
        for (n in 0 until frames) {
            val i = offset + n
            val s = (inL[i] - inR[i]) * 0.5f * keep
            val ol = outL[i] * pg + s
            val or = outR[i] * pg - s
            outL[i] = if (ol.isFinite()) ol else 0f
            outR[i] = if (or.isFinite()) or else 0f
        }
    }

    private fun readFrac(writePos: Int, delaySamples: Float): Float {
        val d = delaySamples.coerceIn(0f, (ringSize - 2).toFloat())
        val whole = d.toInt()
        val frac = d - whole
        var i0 = writePos - whole
        if (i0 < 0) i0 += ringSize
        var i1 = i0 - 1
        if (i1 < 0) i1 += ringSize
        return ring[i0] + (ring[i1] - ring[i0]) * frac
    }

    companion object {
        const val PAN_LIMIT = 0.985f
        /** v0.33: smaller centre bed than v0.32 (0.06) → deeper lateral movement at equal azimuth. */
        const val PAN_BED = 0.03f
        const val ITD_MAX_MS_OPEN = 0.65f
        const val ITD_MAX_MS_VOICE = 0.45f
        /** v0.33 near-ear caps: slightly higher than v0.32 (1.18 / 1.28) for a wider ILD range. */
        const val NEAR_GAIN_CAP_VOICE = 1.22f
        const val NEAR_GAIN_CAP_OPEN = 1.34f
        const val POWER_TAU_S = 0.040f
        const val POWER_MIN = 0.85f
        const val POWER_MAX = 1.18f
        const val PAN_TAU_S = 0.024f
        private const val SQRT2 = 1.41421356f
    }
}

/** First-order low-pass used by the V033 binaural unit (no allocation inside process). */
private class OnePoleV033 {
    private var a = 1f
    private var y = 0f
    fun reset() { y = 0f }
    fun setCutoff(sr: Int, cutoffHz: Float) {
        val fc = cutoffHz.coerceIn(20f, sr * 0.45f)
        a = (1.0 - kotlin.math.exp(-2.0 * Math.PI * fc / sr)).toFloat()
    }
    fun process(x: Float): Float {
        y += a * (x - y)
        return y
    }
}
