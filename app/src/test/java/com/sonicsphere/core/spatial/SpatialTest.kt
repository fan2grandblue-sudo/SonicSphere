package com.sonicsphere.core.spatial

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * JVM unit tests for the spatial engine: trajectories, HRTF-lite panner,
 * first-order Ambisonics and the immersive renderer.
 */
class SpatialTest {
    private val fs = 48000

    private fun sine(frames: Int, freq: Float, amp: Float, sampleRate: Int = fs): FloatArray =
        FloatArray(frames) { (amp * sin(2.0 * PI * freq * it / sampleRate)).toFloat() }

    private fun rms(buf: FloatArray, from: Int = 0, to: Int = buf.size): Float {
        var acc = 0.0
        for (i in from until to) acc += buf[i].toDouble() * buf[i]
        return sqrt((acc / maxOf(1, to - from)).toFloat())
    }

    private fun sideMidRatio(l: FloatArray, r: FloatArray, from: Int, to: Int): Float {
        var side = 0.0
        var mid = 0.0
        for (i in from until to) {
            val m = 0.5f * (l[i] + r[i])
            val s = 0.5f * (l[i] - r[i])
            mid += m.toDouble() * m
            side += s.toDouble() * s
        }
        return sqrt((side / maxOf(mid, 1e-18)).toFloat())
    }

    // ------------------------------------------------------------------ trajectory

    @Test
    fun orbitTrajectoryIsPeriodicAndBounded() {
        val speed = 0.2f
        val period = 1f / speed
        for (t in floatArrayOf(0f, 0.37f, 1.23f, 2.5f, 4.9f)) {
            val a = OrbitTrajectory.pose(t, speed, 0.9f, 0.4f, 0.3f, 0.7f, wobble = 0f, baseDistance = 0.3f)
            val b = OrbitTrajectory.pose(t + period, speed, 0.9f, 0.4f, 0.3f, 0.7f, wobble = 0f, baseDistance = 0.3f)
            assertEquals("azimuth must be periodic for wobble=0 (t=$t)", a.azimuthRad, b.azimuthRad, 1e-3f)
            assertEquals("distance must be periodic for wobble=0 (t=$t)", a.distance, b.distance, 1e-3f)
            assertEquals("elevation must be periodic for wobble=0 (t=$t)", a.elevation, b.elevation, 1e-3f)
        }
        val halfPi = (PI / 2).toFloat()
        for (i in 0 until 200) {
            val t = i * 0.05f
            val p = OrbitTrajectory.pose(t, 0.31f, 1f, 1f, 1f, i * 0.21f, wobble = 1f, baseDistance = 0.4f)
            assertTrue("azimuth must stay in [-PI/2, PI/2] (got ${p.azimuthRad})", p.azimuthRad >= -halfPi - 1e-4f && p.azimuthRad <= halfPi + 1e-4f)
            assertTrue("elevation must stay in [-1, 1] (got ${p.elevation})", p.elevation >= -1.001f && p.elevation <= 1.001f)
            assertTrue("distance must stay in [0, 1] (got ${p.distance})", p.distance >= -0.001f && p.distance <= 1.001f)
            assertTrue(p.azimuthRad.isFinite() && p.elevation.isFinite() && p.distance.isFinite())
        }
        // A full-speed orbit must actually sweep both sides.
        var minAz = Float.MAX_VALUE
        var maxAz = -Float.MAX_VALUE
        for (i in 0 until 200) {
            val az = OrbitTrajectory.pose(i * 0.025f, speed, 1f, 0f, 0f, 0f, wobble = 0f).azimuthRad
            if (az < minAz) minAz = az
            if (az > maxAz) maxAz = az
        }
        assertTrue("orbit must reach the left side (min=$minAz)", minAz < -1.4f)
        assertTrue("orbit must reach the right side (max=$maxAz)", maxAz > 1.4f)
    }

    // ------------------------------------------------------------------ SpatialUnit (HRTF-lite panner)

    private fun panMono(azimuth: Float, frames: Int, distance: Float = 0.2f, hrtf: Float = 0.8f, freq: Float = 440f): Pair<FloatArray, FloatArray> {
        val unit = SpatialUnit(fs)
        val inL = sine(frames, freq, 0.5f)
        val inR = inL.copyOf()
        val outL = FloatArray(frames)
        val outR = FloatArray(frames)
        unit.process(inL, inR, outL, outR, 0, frames, azimuth, 0f, distance, 0f, hrtf)
        return Pair(outL, outR)
    }

    @Test
    fun spatialUnitPansRightAndLeft() {
        val halfPi = (PI / 2).toFloat()
        val frames = 12000
        val (rl, rr) = panMono(halfPi, frames)
        val rightCaseL = rms(rl, 2400, frames)
        val rightCaseR = rms(rr, 2400, frames)
        assertTrue("source at +PI/2 must be louder on the right (L=$rightCaseL, R=$rightCaseR)", rightCaseR > rightCaseL * 3f)
        assertTrue("source at +PI/2 must be audible (R=$rightCaseR)", rightCaseR > 0.05f)

        val (ll, lr) = panMono(-halfPi, frames)
        val leftCaseL = rms(ll, 2400, frames)
        val leftCaseR = rms(lr, 2400, frames)
        assertTrue("source at -PI/2 must be louder on the left (L=$leftCaseL, R=$leftCaseR)", leftCaseL > leftCaseR * 3f)

        // Centre: symmetric.
        val (cl, cr) = panMono(0f, frames)
        assertEquals("centre pan must be symmetric", rms(cl, 2400, frames), rms(cr, 2400, frames), 0.01f)
    }

    @Test
    fun spatialUnitDistanceAttenuates() {
        val frames = 12000
        val (nearL, nearR) = panMono(0f, frames, distance = 0f, hrtf = 0.5f)
        val (farL, farR) = panMono(0f, frames, distance = 1f, hrtf = 0.5f)
        val near = 0.5f * (rms(nearL, 2400, frames) + rms(nearR, 2400, frames))
        val far = 0.5f * (rms(farL, 2400, frames) + rms(farR, 2400, frames))
        assertTrue("far source ($far) must be attenuated versus near ($near)", far < near * 0.75f)
        assertTrue("far source must still be audible ($far)", far > 0.01f)
    }

    /**
     * BUG (see report): SpatialUnit collapses the stereo side signal into a single
     * point source (src = mid + side * stereoKeep) that is then panned with the same
     * centre gain on both ears, so at azimuth 0 the output is mono (L == R) whatever
     * "stereoKeep" is. The "Stéréo conservée / largeur" parameter and the 3D SPATIAL
     * mode description ("ouvre l'image stéréo") require the side content to survive
     * panning. Minimal fix: pan only the mid component and add the side component
     * with opposite signs after panning (outL = panned + side*keep, outR = panned - side*keep)
     * before the air-absorption / distance gain stages.
     * This test encodes the intended behaviour and fails until that fix lands.
     */
    @Test
    fun spatialUnitKeepsStereoWidthAtCenter() {
        val n = 12000
        val rnd = Random(31)
        val inL = FloatArray(n) { (rnd.nextFloat() * 2f - 1f) * 0.25f }
        val inR = FloatArray(n) { (rnd.nextFloat() * 2f - 1f) * 0.25f }
        val outL = FloatArray(n)
        val outR = FloatArray(n)
        val unit = SpatialUnit(fs)
        unit.process(inL, inR, outL, outR, 0, n, 0f, 0f, 0.15f, 0.6f, 0.5f)
        val inputRatio = sideMidRatio(inL, inR, 2000, n)
        val outputRatio = sideMidRatio(outL, outR, 2000, n)
        // Independent L/R noise has equal mid and side power: side/mid ~ 1.0.
        assertEquals("sanity check: input should be wide", 1.0f, inputRatio, 0.25f)
        assertTrue(
            "centre-panned stereo with stereoKeep=0.6 must keep side energy (input=$inputRatio, output=$outputRatio, L==R means mono)",
            outputRatio > 0.2f,
        )
    }

    @Test
    fun movingSpatializerHasNoSampleDiscontinuity() {
        val n = fs
        val inL = sine(n, 220f, 0.5f)
        val inR = inL.copyOf()
        val outL = FloatArray(n)
        val outR = FloatArray(n)
        val unit = SpatialUnit(fs)
        var pos = 0
        while (pos < n) {
            val bn = minOf(64, n - pos)
            val t = pos.toFloat() / fs
            val az = sin(2.0 * PI * 0.25 * t).toFloat() * (PI.toFloat() / 2f)
            unit.process(inL, inR, outL, outR, pos, bn, az, 0.2f, 0.3f, 0.2f, 0.7f)
            pos += bn
        }
        var maxStep = 0f
        for (i in 0 until n) {
            assertTrue("outL[$i] finite", outL[i].isFinite())
            assertTrue("outR[$i] finite", outR[i].isFinite())
            if (i > 0) {
                val dl = abs(outL[i] - outL[i - 1])
                val dr = abs(outR[i] - outR[i - 1])
                if (dl > maxStep) maxStep = dl
                if (dr > maxStep) maxStep = dr
            }
        }
        assertTrue("moving panner must not click (max sample-to-sample step=$maxStep)", maxStep < 0.5f)
        assertTrue("moving panner output must be audible (rms=${rms(outL, 4800, n)})", rms(outL, 4800, n) > 0.05f)
    }

    // ------------------------------------------------------------------ Ambisonics FOA

    @Test
    fun ambisonicsRotationChangesOutputAndStaysFinite() {
        val n = 24000
        val inL = sine(n, 330f, 0.3f)
        val inR = sine(n, 550f, 0.3f)

        fun render(rotStart: Float, rotEnd: Float, binaural: Boolean): Pair<FloatArray, FloatArray> {
            val unit = AmbisonicsUnit(fs)
            val outL = FloatArray(n)
            val outR = FloatArray(n)
            var pos = 0
            while (pos < n) {
                val bn = minOf(64, n - pos)
                val rot = rotStart + (rotEnd - rotStart) * (pos.toFloat() / n)
                unit.process(inL, inR, outL, outR, pos, bn, rot, 1.1f, binaural)
                pos += bn
            }
            return Pair(outL, outR)
        }

        val (aL, aR) = render(0f, 0f, true)
        val (bL, bR) = render(0f, (2.0 * PI * 0.25).toFloat(), true)
        for (i in 0 until n) {
            assertTrue("static ambisonics L[$i] finite", aL[i].isFinite() && aR[i].isFinite())
            assertTrue("rotating ambisonics L[$i] finite", bL[i].isFinite() && bR[i].isFinite())
        }
        var diff = 0.0
        for (i in n / 2 until n) diff += abs(aL[i] - bL[i]) + abs(aR[i] - bR[i])
        diff /= ((n / 2) * 2).toDouble()
        assertTrue("rotation must change the rendered field (mean abs diff=$diff)", diff > 0.005)
        assertTrue("binaural ambisonics output must be audible and stereo", rms(aL, 4800, n) > 0.01f && rms(aR, 4800, n) > 0.01f)

        val (cL, cR) = render(0.3f, 1.2f, false)
        for (i in 0 until n) assertTrue("stereo ambisonics decode finite", cL[i].isFinite() && cR[i].isFinite())
        assertTrue("stereo ambisonics decode must be audible", rms(cL, 4800, n) > 0.01f && rms(cR, 4800, n) > 0.01f)
    }

    // ------------------------------------------------------------------ Immersive renderer

    @Test
    fun immersiveWidensSideEnergyAndKeepsBassCentered() {
        val n = fs
        val rnd = Random(1234)
        val inL = FloatArray(n) { (rnd.nextFloat() * 2f - 1f) * 0.25f }
        val inR = FloatArray(n) { (rnd.nextFloat() * 2f - 1f) * 0.25f }
        // Add a common-mode 220 Hz component so the signal looks like a real stereo mix.
        for (i in 0 until n) {
            val m = (0.2 * sin(2.0 * PI * 220 * i / fs)).toFloat()
            inL[i] += m
            inR[i] += m
        }
        val outL = inL.copyOf()
        val outR = inR.copyOf()
        val unit = ImmersiveUnit(fs)
        unit.width = 0.8f
        unit.air = 0.6f
        unit.reflections = 0.6f
        unit.bassMonoHz = 220f
        var pos = 0
        while (pos < n) {
            val bn = minOf(1024, n - pos)
            val bl = outL.copyOfRange(pos, pos + bn)
            val br = outR.copyOfRange(pos, pos + bn)
            unit.process(bl, br, bn)
            System.arraycopy(bl, 0, outL, pos, bn)
            System.arraycopy(br, 0, outR, pos, bn)
            pos += bn
        }
        val before = sideMidRatio(inL, inR, 12000, n)
        val after = sideMidRatio(outL, outR, 12000, n)
        assertTrue("immersive must widen the stereo field (before=$before, after=$after)", after > before * 1.15f)
        assertTrue("immersive output must stay finite", outL.all { it.isFinite() } && outR.all { it.isFinite() })

        // Bass-only mono content must stay centred.
        val bL = sine(n, 100f, 0.4f)
        val bR = bL.copyOf()
        val u2 = ImmersiveUnit(fs)
        u2.width = 0.8f
        u2.air = 0.6f
        u2.reflections = 0.6f
        u2.bassMonoHz = 220f
        pos = 0
        while (pos < n) {
            val bn = minOf(1024, n - pos)
            val bl = bL.copyOfRange(pos, pos + bn)
            val br = bR.copyOfRange(pos, pos + bn)
            u2.process(bl, br, bn)
            System.arraycopy(bl, 0, bL, pos, bn)
            System.arraycopy(br, 0, bR, pos, bn)
            pos += bn
        }
        val diff = FloatArray(n) { bL[it] - bR[it] }
        val sig = FloatArray(n) { 0.5f * (bL[it] + bR[it]) }
        val diffRms = rms(diff, 12000, n)
        val sigRms = rms(sig, 12000, n)
        assertTrue("bass-only content must stay audible (sigRms=$sigRms)", sigRms > 0.2f)
        assertTrue("100 Hz bass must stay centred: |L-R| rms ($diffRms) should be small versus mid rms ($sigRms)", diffRms < sigRms * 0.10f)
        assertTrue("output must stay finite", bL.all { it.isFinite() } && bR.all { it.isFinite() })
    }
}
