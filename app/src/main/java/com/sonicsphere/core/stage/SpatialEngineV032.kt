package com.sonicsphere.core.stage

import com.sonicsphere.core.dsp.DspMath
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v0.32 — Voice-safe binaural unit (audio thread: no allocation, no lock).
 *
 * Same parametric model as v0.31 ([BinauralExpansionUnitV031]) — ILD pan, ITD, far-ear head
 * shadow, distance air absorption, elevation tilt — with two structural changes learned from the
 * v0.31 audit (docs/AUDIT_V032.md):
 *
 *  1. **Level-stable voice carrier.** The mid layer (180–1400 Hz), which carries the voice body,
 *     is processed with a dedicated profile: the pan law keeps its full lateral excursion but the
 *     near-ear gain is capped (1.18 instead of 1.389 = +2.85 dB), the far-ear shadow is gentle
 *     (17 kHz → 9 kHz, nearly flat over 180–1400 Hz), there is no distance attenuation and no air
 *     low-pass, and the layer power after pan/ITD is matched to the layer input power (slow
 *     bounded gain). The voice band therefore moves (pan + ITD) without level modulation.
 *  2. **Voice-aware depth.** When the stage reports a voice confidence (`voiceSafe` 0..1), the
 *     ITD is shortened on both layers (mid 0.45 → 0.29 ms, high/air 0.65 → 0.52 ms), the distance
 *     attenuation is reduced on high/air, and the high/air layer power matching is blended in
 *     (30 % always, 100 % at full voice protection) so depth gestures no longer push the upper
 *     voice formants down. When no voice is detected, high/air keep the v0.31 depth cue.
 *
 * It remains a parametric "HRTF-lite" model, NOT a measured HRTF, and adds no sound. The power
 * matching only compensates gain lost by the unit's own filters; it never raises the dry core
 * and never boosts above the input power of the layer.
 */
class BinauralExpansionUnitV032(
    private val sampleRate: Int,
    /** true = mid/voice-carrier profile (gentle shadow, no distance/air loss, power matched). */
    private val voiceCarrier: Boolean,
) {
    private val ringSize = 256
    private val ring = FloatArray(ringSize)
    private var writePos = 0

    private val shadowL = OnePoleV032()
    private val shadowR = OnePoleV032()
    private val airL = OnePoleV032()
    private val airR = OnePoleV032()
    private val airBand = OnePoleV032()
    private var lastShadowLCut = -1f
    private var lastShadowRCut = -1f
    private var lastAirCut = -1f
    private val maxItdSamples = (if (voiceCarrier) ITD_MAX_MS_VOICE_CARRIER else ITD_MAX_MS_OPEN) * 0.001f * sampleRate
    private var smoothedPan = 0f
    private var smoothedDist = 0f
    private var smoothedElev = 0f
    private var smoothedKeep = 0f
    private var smoothedHrtf = 0f
    private var smoothedVoice = 0f
    private var powerGain = 1f
    private var initialized = false

    init { airBand.setCutoff(sampleRate, 6000f) }

    fun reset() {
        java.util.Arrays.fill(ring, 0f)
        writePos = 0
        shadowL.reset(); shadowR.reset(); airL.reset(); airR.reset(); airBand.reset()
        smoothedPan = 0f; smoothedDist = 0f; smoothedElev = 0f; smoothedKeep = 0f; smoothedHrtf = 0f
        smoothedVoice = 0f; powerGain = 1f
        initialized = false
        lastShadowLCut = -1f; lastShadowRCut = -1f; lastAirCut = -1f
    }

    /** Current power-matching gain (linear, 1 = no compensation); diagnostic only. */
    fun powerGain(): Float = powerGain

    fun process(
        inL: FloatArray, inR: FloatArray, outL: FloatArray, outR: FloatArray,
        offset: Int, frames: Int, azimuthRad: Float, elevation: Float, distance: Float,
        stereoKeep: Float, hrtf: Float, voiceSafe: Float = 0f,
    ) {
        if (frames <= 0) return
        val pTarget = DspMath.clamp(sin(azimuthRad), -1f, 1f)
        val hrtfTarget = DspMath.clamp(hrtf, 0f, 1f)
        val distTarget = DspMath.clamp(distance, 0f, 1f)
        val keepTarget = DspMath.clamp(stereoKeep, 0f, 1f)
        val elevTarget = DspMath.clamp(elevation, -1f, 1f)
        val voiceTarget = DspMath.clamp(voiceSafe, 0f, 1f)
        if (!initialized) {
            smoothedPan = pTarget; smoothedDist = distTarget; smoothedElev = elevTarget
            smoothedKeep = keepTarget; smoothedHrtf = hrtfTarget; smoothedVoice = voiceTarget
            initialized = true
        } else {
            // Mid layer smooths a little slower (32 ms) than high/air (22 ms) when voice protects:
            // the excursion stays the same, the travel of the voice carrier is gentler.
            val tau = if (voiceCarrier) 0.032f + 0.016f * smoothedVoice else 0.022f
            val k = (1f - exp(-frames.toDouble() / (sampleRate * tau))).toFloat()
            smoothedPan += (pTarget - smoothedPan) * k
            smoothedDist += (distTarget - smoothedDist) * k
            smoothedElev += (elevTarget - smoothedElev) * k
            smoothedKeep += (keepTarget - smoothedKeep) * k
            smoothedHrtf += (hrtfTarget - smoothedHrtf) * k
            smoothedVoice += (voiceTarget - smoothedVoice) * k
        }
        val pan = smoothedPan; val vSafe = smoothedVoice; val elev = smoothedElev
        val keep = smoothedKeep; val hrtfAmt = smoothedHrtf

        // ---- equal-power pan with a small bed (same lateral range as v0.31) + near-ear cap.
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

        // ---- ITD: shortened when voice protection is active (compatibility: movement adapted, not removed).
        val itdScale = if (voiceCarrier) 1f - 0.35f * vSafe else 1f - 0.20f * vSafe
        val itdL = if (pan > 0f) maxItdSamples * pan * hrtfAmt * itdScale else 0f
        val itdR = if (pan < 0f) maxItdSamples * -pan * hrtfAmt * itdScale else 0f

        // ---- head shadow (far ear only): gentle for the voice carrier, full for high/air.
        val shadowAmt = abs(pan) * hrtfAmt
        val farCut = if (voiceCarrier) 17000f - 8000f * shadowAmt else 15500f - 12000f * shadowAmt
        val nearCut = 20000f
        val cutL = if (pan > 0f) farCut else nearCut
        val cutR = if (pan < 0f) farCut else nearCut
        if (cutL != lastShadowLCut) { shadowL.setCutoff(sampleRate, cutL); lastShadowLCut = cutL }
        if (cutR != lastShadowRCut) { shadowR.setCutoff(sampleRate, cutR); lastShadowRCut = cutR }

        // ---- distance / air absorption: never applied to the voice carrier (level-stable body);
        // on high/air the attenuation is reduced by up to 35 % when voice protection is active.
        val distEff = if (voiceCarrier) 0f else smoothedDist * (1f - 0.35f * vSafe)
        if (distEff != lastAirCut) {
            val airCut = if (voiceCarrier) 20000f else 19000f * (1f - distEff) + 4200f * distEff
            airL.setCutoff(sampleRate, airCut); airR.setCutoff(sampleRate, airCut)
            lastAirCut = distEff
        }
        val distGain = if (voiceCarrier) 1f else 1f / (1f + 0.85f * distEff)
        val elevGain = (if (voiceCarrier) 0.40f else 0.55f) * elev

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
            // side is written in pass 2 (kept crisp, never filtered or power-matched).
        }

        // ---- power matching: compensate only the gain removed by the unit's own filters.
        // Voice carrier: always (level-stable voice body). High/air: 30 % always + 70 % when voice
        // protection is active, so depth level cues remain on instrumentals without voice.
        val matchWeight = if (voiceCarrier) 1f else 0.25f + 0.60f * vSafe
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
        const val PAN_BED = 0.06f
        /** v0.31's fully open range is kept for high/air layers. */
        const val ITD_MAX_MS_OPEN = 0.65f
        /** The voice carrier uses the v0.30-compatible ITD ceiling (0.45 ms). */
        const val ITD_MAX_MS_VOICE_CARRIER = 0.45f
        /** Near-ear gain cap: caps v0.31's +2.85 dB boost while keeping far/near ILD > 23 dB. */
        const val NEAR_GAIN_CAP_VOICE = 1.18f
        const val NEAR_GAIN_CAP_OPEN = 1.28f
        const val POWER_TAU_S = 0.045f
        const val POWER_MIN = 0.82f
        const val POWER_MAX = 1.22f
        private const val SQRT2 = 1.41421356f
    }
}

/** First-order low-pass used by the V032 binaural unit (no allocation inside process). */
private class OnePoleV032 {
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
