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
 * v0.42 — binaural expansion unit (V0.41 DSP reused unchanged; class renamed for V0.42) (V0.34 constants, deeper distance cues: air absorption to
 * 2.4 kHz, far-ear extra shadow 3.2 kHz, far-ear decorrelating delay 0.30 ms, faster pan
 * smoothing 18 ms, open ITD ceiling 0.78 ms) with multi-cue depth and pinna-like elevation cues
 * (audio thread: no allocation, no lock).
 *
 * Still a parametric "HRTF-lite" model — NOT a measured or personalised HRTF, no convolution,
 * no added sound. It extends [BinauralExpansionUnitV033]:
 *  1. **Deeper, cleaner pan law**: centre bed 0.03 → 0.020, near-ear caps voice 1.22 → 1.24 and
 *     open 1.34 → 1.42, open ITD 0.65 → 0.72 ms, midpoint interpolation ring 256 → 512 samples.
 *     The equal-power law stays monotone and symmetric in pan (no focus created).
 *  2. **Distance by several cues, not only level** (open high/air layers): air absorption
 *     19 kHz → 3.2 kHz, far-ear extra shadow (up to −2.5 kHz), a small far-ear decorrelating
 *     delay (0 → 0.22 ms) and a GENTLER pure gain (1 → 1/1.45 instead of 1/1.765). The voice
 *     carrier never gets level loss nor decorrelation; its air cutoff only moves 19 → 12 kHz.
 *  3. **Elevation cue**: in addition to the > 6 kHz tilt of V0.33, an elevation-dependent pinna
 *     band dip (~3.2–5.2 kHz, up to −1.2 dB at |elev| = 1) and a > 6 kHz tilt (up to ±1.6 dB).
 *     This is a spectral cue that biases perceived height; it is NOT a true 3-D elevation
 *     (no HRTF, no binaural room, stereo headphones/earbuds only) — see docs/SPATIALIZATION_V034.md.
 *  4. **Power matching** keeps the layer power stable for any pan/distance/elevation: voice
 *     carrier 100 % (bounds 0.85–1.18), open layers 65 % (bounds 0.82–1.24).
 *  5. The stereo side of the layer input is preserved (`stereoKeep`) and added phase-coherently.
 */
class BinauralExpansionUnitV042(
    private val sampleRate: Int,
    /** true = mid / voice-carrier profile (gentle shadow, no distance level/decorrelation). */
    private val voiceCarrier: Boolean,
) {
    private val ringSize = 512
    // v0.41/v0.42: independent rings/filters per channel so the wet layer preserves the source
    // stereo image (pan A) instead of collapsing it to a mono mid panned at azimuth.
    private val ringL = FloatArray(ringSize)
    private val ringR = FloatArray(ringSize)
    private var writePos = 0

    private val shadowL = OnePoleV042()
    private val shadowR = OnePoleV042()
    private val airL = OnePoleV042()
    private val airR = OnePoleV042()
    private val airBandL = OnePoleV042()
    private val airBandR = OnePoleV042()
    private val pinnaLoL = OnePoleV042()
    private val pinnaLoR = OnePoleV042()
    private val pinnaHiL = OnePoleV042()
    private val pinnaHiR = OnePoleV042()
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

    init {
        airBandL.setCutoff(sampleRate, 6000f); airBandR.setCutoff(sampleRate, 6000f)
        pinnaLoL.setCutoff(sampleRate, 5200f); pinnaLoR.setCutoff(sampleRate, 5200f)
        pinnaHiL.setCutoff(sampleRate, 3200f); pinnaHiR.setCutoff(sampleRate, 3200f)
    }

    fun reset() {
        java.util.Arrays.fill(ringL, 0f); java.util.Arrays.fill(ringR, 0f)
        writePos = 0
        shadowL.reset(); shadowR.reset(); airL.reset(); airR.reset()
        airBandL.reset(); airBandR.reset(); pinnaLoL.reset(); pinnaLoR.reset(); pinnaHiL.reset(); pinnaHiR.reset()
        smoothedPan = 0f; smoothedDist = 0f; smoothedElev = 0f; smoothedKeep = 0f; smoothedHrtf = 0f
        powerGain = 1f
        initialized = false
        lastShadowLCut = -1f; lastShadowRCut = -1f; lastAirCut = -1f
    }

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
            val tauPan = if (voiceCarrier) PAN_TAU_VOICE_S else PAN_TAU_S
            val k = (1f - exp(-frames.toDouble() / (sampleRate * tauPan))).toFloat()
            smoothedPan += (pTarget - smoothedPan) * k
            smoothedDist += (distTarget - smoothedDist) * k
            smoothedElev += (elevTarget - smoothedElev) * k
            smoothedKeep += (keepTarget - smoothedKeep) * k
            smoothedHrtf += (hrtfTarget - smoothedHrtf) * k
        }
        val pan = smoothedPan; val elev = smoothedElev
        val hrtfAmt = smoothedHrtf
        val distEff = if (voiceCarrier) 0f else smoothedDist

        // ---- equal-power pan (symmetric) + small centre bed + near-ear cap.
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

        // ---- ITD: static per-layer ceiling, proportional to the pan command (symmetric);
        // distance adds a small far-ear delay on open layers (decorrelation cue).
        val farDelayMs = if (voiceCarrier) 0f else FAR_DELAY_MS * distEff
        // v0.38 FIX (D1): V0.37 announced a voice-carrier ITD of 0.48 ms × 0.62 ≈ 0.30 ms while
        // the constant below was 0.0. An experiment with 0.62 caused dry/wet comb modulation
        // (+0.15 dB CINE voice step) and reduced DREAM pan excursion; V0.38 keeps 0.0 and the
        // telemetry below multiplies by the same constant, so it honestly reports 0 µs.
        val itdVoice = if (voiceCarrier) ITD_GAIN_VOICE else 1f
        val itdL = if (pan > 0f) (maxItdSamples * pan + farDelayMs * 0.001f * sampleRate) * hrtfAmt * itdVoice else 0f
        val itdR = if (pan < 0f) (maxItdSamples * -pan + farDelayMs * 0.001f * sampleRate) * hrtfAmt * itdVoice else 0f

        // ---- head shadow (far ear only): gentle for the voice carrier, open for high/air;
        // open layers get an extra distance shadow on the far ear.
        val shadowAmt = abs(pan) * hrtfAmt
        val farExtra = if (voiceCarrier) 0f else FAR_SHADOW_HZ * distEff
        val farCut = max(1800f, (if (voiceCarrier) 17000f - 8000f * shadowAmt else 15500f - 12000f * shadowAmt) - farExtra)
        val nearCut = 20000f
        val cutL = if (pan > 0f) farCut else nearCut
        val cutR = if (pan < 0f) farCut else nearCut
        if (cutL != lastShadowLCut) { shadowL.setCutoff(sampleRate, cutL); lastShadowLCut = cutL }
        if (cutR != lastShadowRCut) { shadowR.setCutoff(sampleRate, cutR); lastShadowRCut = cutR }

        // ---- air absorption: open 19 kHz → 3.2 kHz with distance; voice 19 → 12 kHz, no loss.
        if (distEff != lastAirCut) {
            val airCut = when {
                voiceCarrier -> 19000f - 7000f * distEff
                else -> 19000f - (19000f - 2400f) * distEff
            }
            airL.setCutoff(sampleRate, airCut); airR.setCutoff(sampleRate, airCut)
            lastAirCut = distEff
        }
        val distGain = if (voiceCarrier) 1f else 1f / (1f + 0.45f * distEff)
        val elevHighGain = (if (voiceCarrier) 0.42f else 0.62f) * elev
        val elevPinnaGain = (if (voiceCarrier) 0.35f else 0.75f) * elev

        // ---- pass 1 (v0.41): per-channel filtered, delayed, balance-panned stereo image.
        // The V0.40 layer collapsed the input to a mono mid, panned it at azimuth and added
        // STEREO_KEEP x side. That made the wet layer ignore the source pan (A) in its dominant
        // mid part: a panned source was diluted toward centre by the wet bus. Processing left
        // and right through identical filters keeps the original stereo image at azimuth 0
        // (A preserved) while the equal-power pan gains move the whole image laterally (C).
        // stereoKeep is kept in the signature for call compatibility; v0.41 keeps the image.
        var inPow = 0.0
        var outPow = 0.0
        for (n in 0 until frames) {
            val i = offset + n
            val left = inL[i]; val right = inR[i]
            val aL = airL.process(left); val aR = airR.process(right)
            val highL = aL - airBandL.process(aL); val highR = aR - airBandR.process(aR)
            val pinL = pinnaLoL.process(aL) - pinnaHiL.process(aL)
            val pinR = pinnaLoR.process(aR) - pinnaHiR.process(aR)
            val xL = aL + highL * elevHighGain * 1.20f - pinL * elevPinnaGain * 1.15f
            val xR = aR + highR * elevHighGain * 1.20f - pinR * elevPinnaGain * 1.15f
            ringL[writePos] = xL; ringR[writePos] = xR
            val rl = readFrac(ringL, writePos, itdL)
            val rr = readFrac(ringR, writePos, itdR)
            writePos++
            if (writePos >= ringSize) writePos = 0
            val sl = shadowL.process(rl) * midGainL * distGain
            val sr2 = shadowR.process(rr) * midGainR * distGain
            outL[i] = sl
            outR[i] = sr2
            val ld = left.toDouble(); val rd = right.toDouble()
            inPow += ld * ld + rd * rd
            outPow += sl.toDouble() * sl + sr2.toDouble() * sr2
        }

        // ---- power matching on the full stereo image. At azimuth 0 the pan gains are 1 and the
        // filters are near unity, so raw ≈ 1: the layer keeps the source L/R balance instead of
        // being attenuated relative to its side (V0.40's mono-mid formula).
        val matchWeight = if (voiceCarrier) 1f else 0.65f
        var raw = 1f
        if (inPow > 1e-12 && outPow > 1e-12) {
            raw = sqrt(inPow / outPow).toFloat().coerceIn(POWER_MIN, POWER_MAX)
        }
        val target = 1f + (raw - 1f) * matchWeight
        val kPow = (1f - exp(-frames.toDouble() / (sampleRate * POWER_TAU_S))).toFloat()
        powerGain += (target - powerGain) * kPow
        val pg = powerGain

        // ---- pass 2: apply the slow power gain; the stereo image and pan are already in place.
        for (n in 0 until frames) {
            val i = offset + n
            val ol = outL[i] * pg
            val or = outR[i] * pg
            outL[i] = if (ol.isFinite()) ol else 0f
            outR[i] = if (or.isFinite()) or else 0f
        }
    }

    private fun readFrac(ring: FloatArray, writePos: Int, delaySamples: Float): Float {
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
        const val PAN_BED = 0.020f
        const val ITD_MAX_MS_OPEN = 0.78f
        const val ITD_MAX_MS_VOICE = 0.48f
        const val NEAR_GAIN_CAP_VOICE = 1.24f
        const val NEAR_GAIN_CAP_OPEN = 1.42f
        const val FAR_DELAY_MS = 0.30f
        const val FAR_SHADOW_HZ = 3200f
        const val POWER_TAU_S = 0.040f
        const val POWER_MIN = 0.82f
        const val POWER_MAX = 1.24f
        const val PAN_TAU_S = 0.018f
        /** v0.37: voice-carrier pan smoothing 40 ms (V0.36 used 65 ms). */
        const val PAN_TAU_VOICE_S = 0.040f
        /** v0.38 (D1): 0.0 — no voice ITD applied; telemetry multiplies by this same constant. */
        const val ITD_GAIN_VOICE = 0.0f
        private const val SQRT2 = 1.41421356f
    }
}

/** First-order low-pass used by the V034 binaural unit (no allocation inside process). */
private class OnePoleV042 {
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
