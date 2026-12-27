package com.sonicsphere.core.spatial

import com.sonicsphere.core.dsp.Biquad
import com.sonicsphere.core.dsp.DspMath
import com.sonicsphere.core.dsp.FilterType
import com.sonicsphere.core.dsp.OnePole
import com.sonicsphere.core.dsp.linearInterp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Position of a virtual source around the listener. */
data class SpatialPose(
    /** Azimuth in radians. 0 = front, +PI/2 = right, +/-PI = back, -PI/2 = left. */
    val azimuthRad: Float,
    /** Elevation cue in -1..1 (negative = below, positive = above). */
    val elevation: Float,
    /** Virtual distance in 0..1 (0 = close, 1 = far). */
    val distance: Float,
)

/**
 * Deterministic trajectory generator used by 3D/4D/8D/16D layers.
 * [speedHz] is revolutions per second, [radius] scales the pan excursion,
 * [depth] modulates distance (front/back), [elevationAmount] modulates the
 * elevation cue and [wobble] adds a slow secondary modulation (0..1).
 */
object OrbitTrajectory {
    fun pose(
        timeSec: Float,
        speedHz: Float,
        radius: Float,
        depth: Float,
        elevationAmount: Float,
        phaseRad: Float,
        wobble: Float = 0f,
        baseDistance: Float = 0.35f,
    ): SpatialPose {
        val out = FloatArray(3)
        poseInto(timeSec, speedHz, radius, depth, elevationAmount, phaseRad, wobble, baseDistance, out)
        return SpatialPose(azimuthRad = out[0], elevation = out[1], distance = out[2])
    }

    /**
     * Allocation-free variant of [pose]: writes azimuth (rad), elevation and distance
     * into out[0], out[1], out[2]. Used by the audio thread on every sub-block.
     */
    fun poseInto(
        timeSec: Float,
        speedHz: Float,
        radius: Float,
        depth: Float,
        elevationAmount: Float,
        phaseRad: Float,
        wobble: Float,
        baseDistance: Float,
        out: FloatArray,
    ) {
        val w = DspMath.TWO_PI * speedHz * timeSec
        val wob = wobble * sin(w * 0.37f + phaseRad * 1.7f)
        val az = phaseRad + w + wob * 0.6f
        val distMod = 0.5f - 0.5f * cos(2f * (w + phaseRad * 0.5f))
        val dist = DspMath.clamp(baseDistance + depth * distMod + wobble * 0.1f * sin(w * 0.61f), 0f, 1f)
        val elev = DspMath.clamp(elevationAmount * sin(w + phaseRad * 0.8f), -1f, 1f)
        // radius scales the lateral excursion: keep the source in front for small radii.
        val panAngle = sin(az) * DspMath.clamp(radius, 0f, 1f) // -1..1
        out[0] = panAngle * (PI.toFloat() / 2f)
        out[1] = elev
        out[2] = dist
    }
}

/**
 * Stereo-preserving binaural-lite panner (v0.7.4).
 *
 * Design rules learned from the v0.7.3.1 regressions:
 *  - the left and right channels are never muted: the mid signal is panned with a bounded
 *    equal-power law plus a constant "bed" (25 %) so the far ear always keeps a natural level
 *    (about -9 dB at the extreme, never digital silence);
 *  - the original stereo side signal is kept (scaled by [process]'s `stereoKeep`) and is never
 *    pushed through the distance/air filters, so the stereo image and the high frequencies
 *    survive the spatial stage;
 *  - distance is subtle: at most about -4.5 dB of attenuation and a gentle air low-pass down to
 *    7.5 kHz (v0.7.3 applied -8.6 dB and 3.2 kHz, which made the modes sound distant and dull);
 *  - ITD (<= 0.45 ms) and head shadow (far-ear low-pass, 6 kHz minimum) are only applied to the
 *    panned mid, with block-rate parameter smoothing to stay click-free.
 *
 * This is a parametric head model ("HRTF-lite"): ITD, level difference and head shadow. It is
 * not a measured HRTF dataset and makes no front/back claim.
 */
class SpatialUnit(private val sampleRate: Int, private val maxFrames: Int = 2048) {
    private val ringSize = 256
    private val ring = FloatArray(ringSize)
    private var writePos = 0

    private val shadowL = OnePole()
    private val shadowR = OnePole()
    private val airL = OnePole()
    private val airR = OnePole()
    private val airBand = OnePole()
    private var lastShadowLCut = -1f
    private var lastShadowRCut = -1f
    private var lastAirCut = -1f

    private val maxItdSamples = 0.00045f * sampleRate // 0.45 ms interaural delay
    private var smoothedPan = 0f
    private var smoothedDist = 0f
    private var smoothedElev = 0f
    // v0.15: stereoKeep and hrtf were applied raw per sample; a parameter change (SMART or plan
    // update) could step the side gain or ITD instantly. They are now smoothed like pan/dist.
    private var smoothedKeep = 0f
    private var smoothedHrtf = 0f
    private var initialized = false

    init {
        airBand.setCutoff(sampleRate, 6000f)
    }

    fun reset() {
        java.util.Arrays.fill(ring, 0f)
        writePos = 0
        shadowL.reset(); shadowR.reset(); airL.reset(); airR.reset(); airBand.reset()
        smoothedPan = 0f; smoothedDist = 0f; smoothedElev = 0f
        smoothedKeep = 0f; smoothedHrtf = 0f
        initialized = false
        lastShadowLCut = -1f; lastShadowRCut = -1f; lastAirCut = -1f
    }

    /**
     * Renders [frames] samples from [inL]/[inR] starting at [offset] into
     * [outL]/[outR] at the same offset.
     *
     * @param azimuthRad -PI/2..PI/2 pan angle (0 = centre, + = right)
     * @param elevation -1..1 (gentle high-frequency tilt, 0 = neutral)
     * @param distance 0..1 (subtle attenuation + air absorption)
     * @param stereoKeep 0..1 how much of the original side signal is kept (1 = full width)
     * @param hrtf 0..1 amount of ITD/head shadow (0 = plain pan)
     */
    fun process(
        inL: FloatArray,
        inR: FloatArray,
        outL: FloatArray,
        outR: FloatArray,
        offset: Int,
        frames: Int,
        azimuthRad: Float,
        elevation: Float,
        distance: Float,
        stereoKeep: Float,
        hrtf: Float,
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
            // Block-rate smoothing (about 35 ms time constant): no zipper, no click.
            val k = (1f - exp(-frames.toDouble() / (sampleRate * 0.035))).toFloat()
            smoothedPan += (pTarget - smoothedPan) * k
            smoothedDist += (distTarget - smoothedDist) * k
            smoothedElev += (elevTarget - smoothedElev) * k
            smoothedKeep += (keepTarget - smoothedKeep) * k
            smoothedHrtf += (hrtfTarget - smoothedHrtf) * k
        }
        val pan = smoothedPan
        val dist = smoothedDist
        val elev = smoothedElev
        val keep = smoothedKeep
        val hrtfAmt = smoothedHrtf

        // Bounded equal-power pan with a constant bed: centre = 1.0 on both ears, extreme pan
        // keeps the far ear at ~28 % of the near ear instead of zero.
        val effectivePan = pan * PAN_LIMIT
        val angle = (effectivePan + 1f) * (PI.toFloat() / 4f)
        val gL = cos(angle) * SQRT2
        val gR = sin(angle) * SQRT2
        val midGainL = PAN_BED + (1f - PAN_BED) * gL
        val midGainR = PAN_BED + (1f - PAN_BED) * gR

        // Interaural delay for the far ear only (smoothed with the pan).
        val itdL = if (pan > 0f) maxItdSamples * pan * hrtfAmt else 0f
        val itdR = if (pan < 0f) maxItdSamples * -pan * hrtfAmt else 0f

        // Head shadow: only the far ear is gently low-passed (18 kHz down to 6 kHz at full pan).
        val shadowAmt = abs(pan) * hrtfAmt
        val farCut = 18000f - 12000f * shadowAmt
        val nearCut = 20000f
        val cutL = if (pan > 0f) farCut else nearCut
        val cutR = if (pan < 0f) farCut else nearCut
        if (cutL != lastShadowLCut) { shadowL.setCutoff(sampleRate, cutL); lastShadowLCut = cutL }
        if (cutR != lastShadowRCut) { shadowR.setCutoff(sampleRate, cutR); lastShadowRCut = cutR }
        if (dist != lastAirCut) {
            val airCut = 18000f * (1f - dist) + 7500f * dist
            airL.setCutoff(sampleRate, airCut)
            airR.setCutoff(sampleRate, airCut)
            lastAirCut = dist
        }

        // Mild distance attenuation (about -4.5 dB at distance = 1) and elevation tilt.
        val distGain = 1f / (1f + 0.5f * dist)
        val elevGain = 0.30f * elev

        for (n in 0 until frames) {
            val i = offset + n
            val left = inL[i]; val right = inR[i]
            val m = (left + right) * 0.5f
            val s = (left - right) * 0.5f

            // Air absorption is applied to the panned mid only; the side stays crisp.
            val mAir = airL.process(m)
            // Elevation: gentle tilt of the high band (no synthetic noise, no invented content).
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
        return linearInterp(ring[i0], ring[i1], frac)
    }

    companion object {
        /** Maximum pan excursion as a fraction of full left/right (0.9 keeps a natural image). */
        const val PAN_LIMIT = 0.9f
        /** Constant mid bed that guarantees the far ear never drops to silence. */
        const val PAN_BED = 0.25f
        private const val SQRT2 = 1.41421356f
    }
}

/**
 * First-order Ambisonics (FOA) processor.
 *
 * The stereo input is encoded as two virtual plane waves at +/-45 degrees into
 * B-format (W, X, Y; Z is unused in this 2D implementation), rotated around the
 * vertical axis and decoded either to two binaural virtual loudspeakers or to
 * plain stereo.
 *
 * Channel convention: ACN order 0..2 = W, Y, Z (Z omitted), SN3D normalisation.
 * Output: binaural stereo.
 */
class AmbisonicsUnit(private val sampleRate: Int) {
    // Two persistent panners, one per virtual loudspeaker. They are never reset
    // between sub-blocks so filter and delay states stay continuous.
    private val pannerLeft = SpatialUnit(sampleRate, MAX_SUB_BLOCK)
    private val pannerRight = SpatialUnit(sampleRate, MAX_SUB_BLOCK)

    // Per-sub-block scratch buffers (no allocation inside process()).
    private val spkL = FloatArray(MAX_SUB_BLOCK)
    private val spkR = FloatArray(MAX_SUB_BLOCK)
    private val tmpAL = FloatArray(MAX_SUB_BLOCK)
    private val tmpAR = FloatArray(MAX_SUB_BLOCK)
    private val tmpBL = FloatArray(MAX_SUB_BLOCK)
    private val tmpBR = FloatArray(MAX_SUB_BLOCK)
    private val spkLeftMono = FloatArray(MAX_SUB_BLOCK)
    private val spkRightMono = FloatArray(MAX_SUB_BLOCK)

    fun reset() {
        pannerLeft.reset(); pannerRight.reset()
    }

    /**
     * @param rotationRad rotation of the sound field around the listener (radians)
     * @param speakerAngleRad half-angle between the two virtual loudspeakers (0.35..2.2 rad)
     * @param binaural  true = binaural loudspeaker rendering, false = plain stereo decode
     */
    fun process(
        srcL: FloatArray,
        srcR: FloatArray,
        dstL: FloatArray,
        dstR: FloatArray,
        offset: Int,
        frames: Int,
        rotationRad: Float,
        speakerAngleRad: Float,
        binaural: Boolean,
    ) {
        val cosR = cos(rotationRad); val sinR = sin(rotationRad)
        val a = DspMath.clamp(speakerAngleRad, 0.35f, 2.2f)
        val cosA = cos(a); val sinA = sin(a)
        val k = 0.70710678f
        var done = 0
        while (done < frames) {
            val n = min(MAX_SUB_BLOCK, frames - done)
            for (i in 0 until n) {
                val l = srcL[offset + done + i]
                val r = srcR[offset + done + i]
                // Encode: L at -45 deg, R at +45 deg into FOA (W, X, Y).
                val w = k * (l + r)
                val x = k * (l + r)
                val y = k * (r - l)
                // Rotate the sound field around the vertical axis.
                val xr = x * cosR - y * sinR
                val yr = x * sinR + y * cosR
                // First-order decode to two virtual loudspeakers at -a and +a.
                // v0.18: the field is decoded with a broad virtual-speaker weight (DECODE_WIDTH).
                // The previous double W gain (k * w) made the lateral term dominate and sent
                // the whole field hard into one ear at each quarter turn; this keeps the
                // rotation audible while the image stays centred (energy-preserving W/X/Y).
                spkL[i] = w + (xr * cosA - yr * sinA) * DECODE_WIDTH
                spkR[i] = w + (xr * cosA + yr * sinA) * DECODE_WIDTH
            }
            if (binaural) {
                // Each virtual speaker is a mono point source placed at its azimuth.
                pannerLeft.process(spkL, spkL, tmpAL, tmpAR, 0, n, -a, 0f, 0.12f, 0f, 0.85f)
                pannerRight.process(spkR, spkR, tmpBL, tmpBR, 0, n, a, 0f, 0.12f, 0f, 0.85f)
                for (i in 0 until n) {
                    spkLeftMono[i] = (tmpAL[i] + tmpAR[i]) * 0.5f * 1.35f
                    spkRightMono[i] = (tmpBL[i] + tmpBR[i]) * 0.5f * 1.35f
                }
                // Small cross-mix between virtual speakers gives a wider image.
                for (i in 0 until n) {
                    dstL[offset + done + i] = spkLeftMono[i] + spkRightMono[i] * 0.35f
                    dstR[offset + done + i] = spkRightMono[i] + spkLeftMono[i] * 0.35f
                }
            } else {
                for (i in 0 until n) {
                    dstL[offset + done + i] = spkL[i]
                    dstR[offset + done + i] = spkR[i]
                }
            }
            done += n
        }
    }

    companion object {
        const val MAX_SUB_BLOCK = 64

        /** v0.18: virtual-speaker decode weight (0.30 = gentle, centre-safe rotation; 1.0 = hard pan). */
        const val DECODE_WIDTH = 0.30f
    }
}

/**
 * "Immersive 360 (Atmos-inspired)" renderer. It does not decode any Dolby
 * bitstream and does not separate instruments. It creates a wide, enveloping
 * stereo field from a stereo signal with three real stages:
 *  1. bass stays centred (side channel high-passed at 220 Hz);
 *  2. mids are widened moderately, highs are widened more;
 *  3. damped early reflections (12.5 ms left / 21.3 ms right) add depth without
 *     any anti-phase copy of the mid signal (v0.7.4: no more comb-filter "phaser").
 */
class ImmersiveUnit(private val sampleRate: Int) {
    @Volatile var width: Float = 0.75f      // 0..1
    @Volatile var air: Float = 0.6f         // 0..1 high-band lift
    @Volatile var reflections: Float = 0.6f // 0..1 early reflection amount
    @Volatile var bassMonoHz: Float = 220f

    private val mLp240 = Biquad()
    private val mHp240 = Biquad()
    private val mLp3500 = Biquad()
    private val mHp3500 = Biquad()
    private val sHp240 = Biquad()
    private val sLp3500 = Biquad()
    private val sHp3500 = Biquad()

    private val refSize = 2048
    private val refBuf = FloatArray(refSize)
    private var refPos = 0
    private val refDampL = OnePole()
    private val refDampR = OnePole()
    private val airLpL = OnePole()
    private val airLpR = OnePole()
    private var configured = false
    private var highLiftGain = 1f

    fun reset() {
        mLp240.reset(); mHp240.reset(); mLp3500.reset(); mHp3500.reset()
        sHp240.reset(); sLp3500.reset(); sHp3500.reset()
        java.util.Arrays.fill(refBuf, 0f); refPos = 0
        refDampL.reset(); refDampR.reset(); airLpL.reset(); airLpR.reset()
    }

    private fun configure() {
        mLp240.set(FilterType.LOWPASS, sampleRate, 240f, 0.7071f, 0f)
        mHp240.set(FilterType.HIGHPASS, sampleRate, 240f, 0.7071f, 0f)
        mLp3500.set(FilterType.LOWPASS, sampleRate, 3500f, 0.7071f, 0f)
        mHp3500.set(FilterType.HIGHPASS, sampleRate, 3500f, 0.7071f, 0f)
        sHp240.set(FilterType.HIGHPASS, sampleRate, bassMonoHz, 0.7071f, 0f)
        sLp3500.set(FilterType.LOWPASS, sampleRate, 3500f, 0.7071f, 0f)
        sHp3500.set(FilterType.HIGHPASS, sampleRate, 3500f, 0.7071f, 0f)
        refDampL.setCutoff(sampleRate, 5200f)
        refDampR.setCutoff(sampleRate, 5200f)
        airLpL.setCutoff(sampleRate, 7000f)
        airLpR.setCutoff(sampleRate, 7000f)
        configured = true
    }

    fun process(l: FloatArray, r: FloatArray, frames: Int) {
        if (!configured) configure()
        val w = DspMath.clamp(width, 0f, 1f)
        val midWidth = 1f + 0.28f * w
        val highWidth = 1f + 0.55f * w
        val refAmt = 0.24f * DspMath.clamp(reflections, 0f, 1f)
        val liftDb = 2.4f * DspMath.clamp(air, 0f, 1f)
        val lift = DspMath.dbToGain(liftDb)
        // Gain compensation: widening raises side energy; compensate so the wet image does not
        // push the limiter harder than the dry signal (root cause of the v0.7.2 360° saturation).
        val comp = 1f / (1f + 0.22f * w)
        val d1 = (0.0125f * sampleRate).toInt().coerceIn(1, refSize - 2)
        val d2 = (0.0213f * sampleRate).toInt().coerceIn(1, refSize - 2)

        for (n in 0 until frames) {
            val left = l[n]; val right = r[n]
            val m = (left + right) * 0.5f
            val s = (left - right) * 0.5f

            val lowM = mLp240.process(m)
            val midM = mLp3500.process(mHp240.process(m))
            val highM = mHp3500.process(m)

            val sideNoBass = sHp240.process(s)
            val midS = sLp3500.process(sideNoBass)
            val highS = sHp3500.process(s)

            // Air / height cue: boost the top of the mid signal.
            val airSide = highM - airLpL.process(highM)
            val highLifted = (highM * lift + airSide * 0.15f * (lift - 1f)) * comp

            // Early reflections from the mid/high content (damped, no feedback, different delay
            // per ear so they add space instead of an anti-phase comb on the mid signal).
            val send = (midM + highM) * 0.5f
            refBuf[refPos] = send
            var i1 = refPos - d1; if (i1 < 0) i1 += refSize
            var i2 = refPos - d2; if (i2 < 0) i2 += refSize
            val r1 = refBuf[i1]
            val r2 = refBuf[i2]
            refPos++; if (refPos >= refSize) refPos = 0
            val refL = refDampL.process(r1) * refAmt * comp
            val refR = refDampR.process(r2) * refAmt * comp

            // Keep the dry mid intact so mono/low-frequency content is never attenuated; only the
            // added side/air/reflection energy is compensated.
            val dryMid = lowM + midM
            val outL = dryMid + midS * midWidth * comp + highLifted + highS * highWidth * comp + refL
            val outR = dryMid - midS * midWidth * comp + highLifted - highS * highWidth * comp + refR
            l[n] = outL
            r[n] = outR
        }
    }
}

/** Simple pan law helper shared by tests and UI meters. */
object PanLaw {
    fun gains(pan: Float): Pair<Float, Float> {
        val p = DspMath.clamp(pan, -1f, 1f)
        val angle = (p + 1f) * (PI.toFloat() / 4f)
        return Pair(cos(angle) * 1.41421356f, sin(angle) * 1.41421356f)
    }

    fun monoToStereo(mono: Float, pan: Float, outL: FloatArray, outR: FloatArray, frames: Int) {
        val (gl, gr) = gains(pan)
        for (i in 0 until frames) { outL[i] = mono * gl; outR[i] = mono * gr }
    }

    fun unwrapUnused(x: Float): Float = max(0f, min(1f, sqrt(abs(x))))
}
