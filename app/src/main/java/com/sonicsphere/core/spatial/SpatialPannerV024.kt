package com.sonicsphere.core.spatial

import com.sonicsphere.core.dsp.DspMath
import com.sonicsphere.core.dsp.OnePole
import com.sonicsphere.core.dsp.linearInterp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/**
 * v0.24 — strong HRTF-lite point-source panner used by the SMART stage bus only.
 *
 * The v0.23 stage reused [SpatialUnit], designed for "gentle" music-layer processing: 25 % far-ear
 * bed, pan limited to 0.9, ITD <= 0.45 ms, head shadow 18 -> 6 kHz, distance <= 4.5 dB. Measured
 * on the v0.23 trajectory amplitudes, a cue produced about 3–9 dB of inter-aural level difference
 * with a 1–3 dB distance change, which was not audible under music.
 *
 * This panner is a parametric head model ("HRTF-lite v0.24"), still NOT a measured HRTF dataset
 * and without any front/back claim:
 *  - equal-power pan over the FULL lateral range with a 7 % far-ear floor: up to ~24 dB ILD at
 *    the extreme, ~15 dB at x = ±0.85;
 *  - inter-aural time difference up to 0.70 ms on the far ear only (fractional delay line);
 *  - head shadow on the far ear: one-pole low-pass 18 kHz -> 1.6 kHz at full lateral;
 *  - distance: real attenuation (-11 dB at distance 1) and air absorption (17 kHz -> 2.2 kHz);
 *  - elevation cue: tilt of the band above 2.5 kHz (+/- 0.9 in linear gain, simulated height);
 *  - rear cue: HF attenuation (3 kHz low-pass blend) + a 7 ms low-passed cross-ear reflection,
 *    a SIMULATED "behind" cue, not a true front/back localisation;
 *  - [spatial] 0..1 scales every spatial effect; at 0 the output is an exact mono copy
 *    (spatialisation disabled reference for the A/B bench).
 *
 * Allocation-free, click-free (parameter smoothing ~10 ms), deterministic.
 */
class SpatialPannerV024(private val sampleRate: Int) {
    private val ringSize = 1024
    private val ring = FloatArray(ringSize)
    private var writePos = 0

    private val airLp = OnePole()
    private val rearLp = OnePole()
    private val bandLp = OnePole()
    private val shadowL = OnePole()
    private val shadowR = OnePole()
    private val reflLp = OnePole()

    private var lastAirCut = -1f
    private var lastShadowCut = -1f
    private var lastReflCut = -1f

    private var smX = 0f
    private var smEl = 0f
    private var smDist = 0f
    private var smRear = 0f
    private var smSpatial = 0f
    private var initialized = false
    private val maxItdSamples = 0.00070f * sampleRate
    private val reflSamples = 0.007f * sampleRate
    private val maxSample = 1f

    fun reset() {
        java.util.Arrays.fill(ring, 0f)
        writePos = 0
        airLp.reset(); rearLp.reset(); bandLp.reset(); shadowL.reset(); shadowR.reset(); reflLp.reset()
        lastAirCut = -1f; lastShadowCut = -1f; lastReflCut = -1f
        smX = 0f; smEl = 0f; smDist = 0f; smRear = 0f; smSpatial = 0f
        initialized = false
    }

    /**
     * Renders one mono source block into [outL]/[outR] (same offset 0..frames-1).
     * @param x lateral position -1 (full left) .. +1 (full right)
     * @param elevation -1..1 simulated height (spectral tilt)
     * @param distance 0..1 (0 = close, 1 = far)
     * @param rear 0..1 simulated rear cue
     * @param spatial 0..1 spatial amount (0 = exact mono)
     */
    fun process(
        mono: FloatArray, outL: FloatArray, outR: FloatArray, frames: Int,
        x: Float, elevation: Float, distance: Float, rear: Float, spatial: Float,
    ) {
        if (frames <= 0) return
        val xT = if (x.isFinite()) DspMath.clamp(x, -1f, 1f) else 0f
        val elT = if (elevation.isFinite()) DspMath.clamp(elevation, -1f, 1f) else 0f
        val dT = if (distance.isFinite()) DspMath.clamp(distance, 0f, 1f) else 0.25f
        val rT = if (rear.isFinite()) DspMath.clamp(rear, 0f, 1f) else 0f
        val sT = if (spatial.isFinite()) DspMath.clamp(spatial, 0f, 1f) else 1f
        if (!initialized) {
            smX = xT; smEl = elT; smDist = dT; smRear = rT; smSpatial = sT; initialized = true
        } else {
            // ~10 ms time constant: fast enough for a 0.3 s sweep, slow enough to stay click-free.
            val k = (1f - exp(-frames.toDouble() / (sampleRate * 0.010))).toFloat()
            smX += (xT - smX) * k
            smEl += (elT - smEl) * k
            smDist += (dT - smDist) * k
            smRear += (rT - smRear) * k
            smSpatial += (sT - smSpatial) * k
        }
        val spatialAmt = smSpatial
        if (spatialAmt < 0.001f) {
            // Spatialisation disabled: exact mono copy (both ears identical, unity gain).
            for (n in 0 until frames) {
                val v = if (mono[n].isFinite()) mono[n] else 0f
                outL[n] = v; outR[n] = v
            }
            return
        }
        val pan = smX * spatialAmt
        val dist = smDist * spatialAmt
        val rearAmt = smRear * spatialAmt
        val elev = smEl * spatialAmt

        // Distance: -11 dB at distance 1 (10^(-0.55)), air absorption 17 kHz -> 2.2 kHz.
        val distGain = 10f.pow(-0.55f * dist)
        val airCut = 17000f - 14800f * dist
        if (abs(airCut - lastAirCut) > 5f) { airLp.setCutoff(sampleRate, airCut); lastAirCut = airCut }
        val rearBlend = 0.55f * rearAmt
        if (rearBlend > 0.01f && lastReflCut < 0f) { rearLp.setCutoff(sampleRate, 3000f); reflLp.setCutoff(sampleRate, 2400f); lastReflCut = 3000f }
        bandLp.setCutoff(sampleRate, 2500f)

        // Equal-power pan over the full range with a small far-ear floor.
        val angle = (pan + 1f) * (PI.toFloat() / 4f)
        val floor = 0.07f * spatialAmt
        val gL = floor + (1f - floor) * (cos(angle) * SQRT2)
        val gR = floor + (1f - floor) * (sin(angle) * SQRT2)

        // ITD on the far ear only.
        val itdL = if (pan > 0f) maxItdSamples * pan else 0f
        val itdR = if (pan < 0f) maxItdSamples * -pan else 0f
        // Head shadow on the far ear only: 18 kHz -> 1.6 kHz.
        val shadowAmt = abs(pan)
        val farCut = 18000f - 16400f * shadowAmt
        if (abs(farCut - lastShadowCut) > 10f) { shadowL.setCutoff(sampleRate, farCut); shadowR.setCutoff(sampleRate, farCut); lastShadowCut = farCut }

        val elevAmt = 0.90f * elev
        val reflGain = 0.38f * rearAmt
        val reflToLeft = if (pan >= 0f) 1f else 0.35f
        val reflToRight = if (pan < 0f) 1f else 0.35f

        for (n in 0 until frames) {
            val raw = if (mono[n].isFinite()) mono[n] else 0f
            // Air absorption of the mid signal.
            var m = airLp.process(raw)
            // Rear cue: duller spectrum (blend toward a 3 kHz low-pass).
            if (rearBlend > 0.01f) m = m * (1f - rearBlend) + rearLp.process(m) * rearBlend
            // Elevation cue: tilt of the band above 2.5 kHz.
            val low = bandLp.process(m)
            val high = m - low
            m = low + high * (1f + elevAmt)

            ring[writePos] = m
            val rl = readFrac(writePos, itdL)
            val rr = readFrac(writePos, itdR)
            val refl = if (reflGain > 0.01f) reflLp.process(readFrac(writePos, reflSamples)) * reflGain else 0f
            writePos++
            if (writePos >= ringSize) writePos = 0

            val sl = if (pan > 0.002f) shadowL.process(rl) else rl
            val sr2 = if (pan < -0.002f) shadowR.process(rr) else rr
            val ol = (sl * gL + refl * reflToLeft) * distGain
            val or = (sr2 * gR + refl * reflToRight) * distGain
            outL[n] = if (ol.isFinite()) DspMath.clamp(ol, -maxSample, maxSample) else 0f
            outR[n] = if (or.isFinite()) DspMath.clamp(or, -maxSample, maxSample) else 0f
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
        return linearInterp(ring[i0], ring[i1], frac)
    }

    companion object {
        private const val SQRT2 = 1.41421356f
    }
}
