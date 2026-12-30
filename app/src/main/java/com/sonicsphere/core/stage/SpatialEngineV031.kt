package com.sonicsphere.core.stage

import com.sonicsphere.core.dsp.DspMath
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin

/**
 * v0.31 — High-excursion parametric binaural unit (audio thread: no allocation, no lock).
 *
 * The v0.30 stage used [com.sonicsphere.core.spatial.SpatialUnit] whose constant mid bed (0.25),
 * pan limit (0.9), 0.45 ms maximum ITD and gentle distance attenuation limited the audible
 * excursion of a music layer. This unit keeps the same parametric "HRTF-lite" approach (ILD,
 * ITD, head shadow, air absorption, elevation tilt) but widens the ranges so that an azimuth
 * request near ±1 produces a clearly lateral image instead of a subtle shift:
 *  - equal-power pan with a much smaller bed (0.06) and pan limit 0.985;
 *  - ITD up to 0.65 ms on the far ear;
 *  - far-ear head shadow down to 3.5 kHz, distance air absorption down to 4.2 kHz;
 *  - distance attenuation up to about -5.3 dB at distance 1, elevation tilt ±0.55.
 *
 * It is still a parametric head model, NOT a measured HRTF and it makes no front/back claim
 * beyond distance/level/timbre cues. No sound is added: the unit only spatialises existing bands.
 */
class BinauralExpansionUnitV031(private val sampleRate: Int) {
    private val ringSize = 256
    private val ring = FloatArray(ringSize)
    private var writePos = 0

    private val shadowL = OnePoleV031()
    private val shadowR = OnePoleV031()
    private val airL = OnePoleV031()
    private val airR = OnePoleV031()
    private val airBand = OnePoleV031()
    private var lastShadowLCut = -1f
    private var lastShadowRCut = -1f
    private var lastAirCut = -1f
    private val maxItdSamples = 0.00065f * sampleRate
    private var smoothedPan = 0f
    private var smoothedDist = 0f
    private var smoothedElev = 0f
    private var smoothedKeep = 0f
    private var smoothedHrtf = 0f
    private var initialized = false

    init { airBand.setCutoff(sampleRate, 6000f) }

    fun reset() {
        java.util.Arrays.fill(ring, 0f)
        writePos = 0
        shadowL.reset(); shadowR.reset(); airL.reset(); airR.reset(); airBand.reset()
        smoothedPan = 0f; smoothedDist = 0f; smoothedElev = 0f; smoothedKeep = 0f; smoothedHrtf = 0f
        initialized = false
        lastShadowLCut = -1f; lastShadowRCut = -1f; lastAirCut = -1f
    }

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
            smoothedKeep = keepTarget; smoothedHrtf = hrtfTarget; initialized = true
        } else {
            // ~22 ms smoothing: faster than v0.30 (35 ms) so fast gestures stay crisp without zipper.
            val k = (1f - exp(-frames.toDouble() / (sampleRate * 0.022))).toFloat()
            smoothedPan += (pTarget - smoothedPan) * k
            smoothedDist += (distTarget - smoothedDist) * k
            smoothedElev += (elevTarget - smoothedElev) * k
            smoothedKeep += (keepTarget - smoothedKeep) * k
            smoothedHrtf += (hrtfTarget - smoothedHrtf) * k
        }
        val pan = smoothedPan; val dist = smoothedDist; val elev = smoothedElev
        val keep = smoothedKeep; val hrtfAmt = smoothedHrtf

        val effectivePan = pan * PAN_LIMIT
        val angle = (effectivePan + 1f) * (PI.toFloat() / 4f)
        val gL = cos(angle) * SQRT2
        val gR = sin(angle) * SQRT2
        val midGainL = PAN_BED + (1f - PAN_BED) * gL
        val midGainR = PAN_BED + (1f - PAN_BED) * gR

        val itdL = if (pan > 0f) maxItdSamples * pan * hrtfAmt else 0f
        val itdR = if (pan < 0f) maxItdSamples * -pan * hrtfAmt else 0f
        val shadowAmt = abs(pan) * hrtfAmt
        val farCut = 15500f - 12000f * shadowAmt
        val nearCut = 20000f
        val cutL = if (pan > 0f) farCut else nearCut
        val cutR = if (pan < 0f) farCut else nearCut
        if (cutL != lastShadowLCut) { shadowL.setCutoff(sampleRate, cutL); lastShadowLCut = cutL }
        if (cutR != lastShadowRCut) { shadowR.setCutoff(sampleRate, cutR); lastShadowRCut = cutR }
        if (dist != lastAirCut) {
            val airCut = 19000f * (1f - dist) + 4200f * dist
            airL.setCutoff(sampleRate, airCut); airR.setCutoff(sampleRate, airCut)
            lastAirCut = dist
        }
        val distGain = 1f / (1f + 0.85f * dist)
        val elevGain = 0.55f * elev

        for (n in 0 until frames) {
            val i = offset + n
            val left = inL[i]; val right = inR[i]
            val m = (left + right) * 0.5f
            val s = (left - right) * 0.5f
            val mAir = airL.process(m)
            val high = mAir - airBand.process(mAir)
            val mid = mAir + high * elevGain
            ring[writePos] = mid
            val rl = readFrac(writePos, itdL)
            val rr = readFrac(writePos, itdR)
            writePos++
            if (writePos >= ringSize) writePos = 0
            val sl = shadowL.process(rl)
            val sr = shadowR.process(rr)
            val side = s * keep
            val ol = (sl * midGainL + side) * distGain
            val or = (sr * midGainR - side) * distGain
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
        private const val SQRT2 = 1.41421356f
    }
}

/** First-order low-pass used by the V031 binaural unit (no allocation inside process). */
private class OnePoleV031 {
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
