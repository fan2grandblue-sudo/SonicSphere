package com.sonicsphere.core.dsp

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * JVM unit tests for dynamics (compressor, limiter, loudness, adaptive) and
 * space/stereo units (reverb, widener, crossfeed, bass enhancer).
 */
class DynamicsSpaceTest {
    private val fs = 48000

    private fun sine(frames: Int, freq: Float, amp: Float, sampleRate: Int = fs): FloatArray =
        FloatArray(frames) { (amp * sin(2.0 * PI * freq * it / sampleRate)).toFloat() }

    private fun rms(buf: FloatArray, from: Int = 0, to: Int = buf.size): Float {
        var acc = 0.0
        for (i in from until to) acc += buf[i].toDouble() * buf[i]
        return sqrt((acc / maxOf(1, to - from)).toFloat())
    }

    private fun energy(buf: FloatArray, from: Int, to: Int): Double {
        var acc = 0.0
        for (i in from until to) acc += buf[i].toDouble() * buf[i]
        return acc
    }

    private fun sideMid(l: FloatArray, r: FloatArray, from: Int, to: Int): Float {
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

    // ------------------------------------------------------------------ compressor

    @Test
    fun compressorReducesLoudSignalAboveThreshold() {
        val c = Compressor()
        c.thresholdDb = -20f
        c.ratio = 4f
        c.attackMs = 10f
        c.releaseMs = 100f
        c.kneeDb = 6f
        c.makeupDb = 0f
        val n = fs * 2
        val l = sine(n, 440f, 0.8f)
        val r = sine(n, 440f, 0.8f)
        val inRms = rms(l, fs, n)
        c.process(l, r, n, fs)
        val outRms = rms(l, fs, n)

        // Peak 0.8 (-1.9 dBFS) is 18 dB over the -20 dB threshold: 4:1 -> ~13.5 dB GR -> x0.21.
        assertTrue("compressed RMS ($outRms) must be well below input RMS ($inRms)", outRms < inRms * 0.45f)
        assertTrue("compressed RMS ($outRms) must not be crushed to silence", outRms > inRms * 0.1f)
        assertTrue("meter must report gain reduction (was ${c.meterMaxGrDb} dB)", c.meterMaxGrDb > 6f)
        assertTrue("output must stay finite", l.all { it.isFinite() } && r.all { it.isFinite() })
    }

    @Test
    fun compressorLeavesQuietSignalBelowThresholdUnchanged() {
        val c = Compressor()
        c.thresholdDb = -20f
        c.ratio = 4f
        c.attackMs = 10f
        c.releaseMs = 100f
        c.kneeDb = 6f
        c.makeupDb = 0f
        val n = fs
        // Amplitude 0.05 = -26 dBFS peak, 6 dB below threshold: entirely under the knee.
        val l = sine(n, 440f, 0.05f)
        val r = sine(n, 660f, 0.05f)
        val l0 = l.copyOf()
        val r0 = r.copyOf()
        c.process(l, r, n, fs)
        assertArrayEquals("quiet left channel must be untouched", l0, l, 1e-6f)
        assertArrayEquals("quiet right channel must be untouched", r0, r, 1e-6f)
        assertEquals("no gain reduction under threshold", 0f, c.meterMaxGrDb, 1e-6f)
    }

    /**
     * Real bug found while writing these tests (see report): Compressor.updateCoeffs()
     * only recomputes the attack and release coefficients when the sample rate changes.
     * Changing attackMs/releaseMs at runtime (UI sliders, mode changes, MIX transitions)
     * therefore has no effect on an instance that was already used once.
     * With a 400 ms attack, 5 ms (256 samples) of 0.8 amplitude sine should produce
     * far less than 3 dB of gain reduction. This test fails until the coefficients are
     * recomputed when attackMs/releaseMs change.
     */
    @Test
    fun compressorAppliesAttackChangeAtRuntime() {
        val c = Compressor()
        c.thresholdDb = -20f
        c.ratio = 4f
        c.attackMs = 1f
        c.releaseMs = 5f
        c.kneeDb = 6f
        c.makeupDb = 0f

        // First use caches the 1 ms attack / 5 ms release coefficients.
        val loud = sine(512, 440f, 0.8f)
        c.process(loud.copyOf(), loud.copyOf(), 512, fs)
        assertTrue("fast attack must reach strong gain reduction (${c.meterMaxGrDb} dB)", c.meterMaxGrDb > 10f)

        // Long silence lets the gain recover completely.
        val quiet = FloatArray(fs / 5)
        c.process(quiet.copyOf(), quiet.copyOf(), quiet.size, fs)

        // User now slows the attack down to 400 ms at runtime (no reset()).
        c.resetMeter()
        c.attackMs = 400f
        val step = sine(256, 440f, 0.8f)
        c.process(step.copyOf(), step.copyOf(), 256, fs)
        val gr = c.meterMaxGrDb
        assertTrue("attack change must be applied at runtime: GR after 5 ms with 400 ms attack was $gr dB (expected < 3 dB)", gr < 3f)
    }

    // ------------------------------------------------------------------ limiter

    @Test
    fun limiterNeverExceedsCeiling() {
        // Ceiling 0.95 with a 1.5 amplitude sine.
        run {
            val lim = Limiter(64, 2048)
            lim.ceiling = 0.95f
            val total = fs
            val block = 512
            val inL = sine(total, 220f, 1.5f)
            val inR = sine(total, 330f, 1.5f)
            val outL = FloatArray(total)
            val outR = FloatArray(total)
            var pos = 0
            while (pos < total) {
                val n = minOf(block, total - pos)
                val bl = inL.copyOfRange(pos, pos + n)
                val br = inR.copyOfRange(pos, pos + n)
                lim.process(bl, br, n, fs)
                System.arraycopy(bl, 0, outL, pos, n)
                System.arraycopy(br, 0, outR, pos, n)
                pos += n
            }
            for (i in 128 until total) {
                assertTrue("L[$i]=${outL[i]} exceeds 0.95", abs(outL[i]) <= 0.95f + 1e-4f)
                assertTrue("R[$i]=${outR[i]} exceeds 0.95", abs(outR[i]) <= 0.95f + 1e-4f)
            }
            assertTrue("limiter must report gain reduction (${lim.meterMaxGrDb} dB)", lim.meterMaxGrDb > 1f)
            assertTrue("limiter output must stay finite", outL.all { it.isFinite() } && outR.all { it.isFinite() })
        }
        // Ceiling 0.7 with the same hot input.
        run {
            val lim = Limiter(64, 2048)
            lim.ceiling = 0.7f
            val total = fs / 2
            val block = 512
            val inL = sine(total, 220f, 1.5f)
            val inR = sine(total, 220f, 1.5f)
            val outL = FloatArray(total)
            val outR = FloatArray(total)
            var pos = 0
            while (pos < total) {
                val n = minOf(block, total - pos)
                val bl = inL.copyOfRange(pos, pos + n)
                val br = inR.copyOfRange(pos, pos + n)
                lim.process(bl, br, n, fs)
                System.arraycopy(bl, 0, outL, pos, n)
                System.arraycopy(br, 0, outR, pos, n)
                pos += n
            }
            for (i in 128 until total) {
                assertTrue("ceiling 0.7: L[$i]=${outL[i]}", abs(outL[i]) <= 0.7f + 1e-4f)
                assertTrue("ceiling 0.7: R[$i]=${outR[i]}", abs(outR[i]) <= 0.7f + 1e-4f)
            }
        }
    }

    // ------------------------------------------------------------------ reverb

    @Test
    fun reverbImpulseProducesDecayingBoundedTail() {
        val rev = ReverbUnit(fs)
        rev.roomSize = 0.72f
        rev.damping = 0.35f
        rev.width = 1f
        rev.preDelayMs = 18f
        // 1000 divides both 3 s and 5 s exactly at 48 kHz.
        val block = 1000
        val total = fs * 3
        val outL = FloatArray(total)
        val outR = FloatArray(total)
        val wetL = FloatArray(block)
        val wetR = FloatArray(block)
        var pos = 0
        while (pos < total) {
            val inL = FloatArray(block)
            val inR = FloatArray(block)
            if (pos == 0) {
                inL[0] = 1f
                inR[0] = 1f
            }
            rev.processWet(inL, inR, wetL, wetR, block)
            System.arraycopy(wetL, 0, outL, pos, block)
            System.arraycopy(wetR, 0, outR, pos, block)
            pos += block
        }
        // First echoes arrive after pre-delay (18 ms) + shortest comb (~25 ms): measure 50..150 ms.
        val eEarly = energy(outL, 2400, 7200) + energy(outR, 2400, 7200)
        val eLate = energy(outL, total - 4800, total) + energy(outR, total - 4800, total)
        assertTrue("impulse must produce a wet tail (early energy=$eEarly)", eEarly > 1e-9)
        assertTrue("tail must decay strongly after 3 s (late=$eLate, early=$eEarly)", eLate < eEarly * 0.01)
        assertTrue("reverb output must stay finite", outL.all { it.isFinite() } && outR.all { it.isFinite() })

        // Longest room setting: must stay finite and bounded for 5 s.
        val long = ReverbUnit(fs)
        long.roomSize = 0.95f
        long.damping = 0.2f
        long.width = 1f
        long.preDelayMs = 30f
        var peak = 0f
        pos = 0
        val totalLong = fs * 5
        while (pos < totalLong) {
            val inL = FloatArray(block)
            val inR = FloatArray(block)
            if (pos == 0) {
                inL[0] = 1f
                inR[0] = 1f
            }
            long.processWet(inL, inR, wetL, wetR, block)
            for (i in 0 until block) {
                assertTrue("long reverb L must stay finite", wetL[i].isFinite())
                assertTrue("long reverb R must stay finite", wetR[i].isFinite())
                val a = maxOf(abs(wetL[i]), abs(wetR[i]))
                if (a > peak) peak = a
            }
            pos += block
        }
        assertTrue("long reverb must actually produce a tail (peak=$peak)", peak > 0.05f)
        assertTrue("long reverb peak ($peak) must stay bounded below 5.0", peak < 5f)
    }

    // ------------------------------------------------------------------ widener

    @Test
    fun widenerKeepsCenteredMonoSignalUnchanged() {
        val w = Widener(fs)
        w.width = 2.2f
        w.bassMonoHz = 140f
        w.protectMono = true
        val n = 24000
        val l = sine(n, 440f, 0.3f)
        val r = l.copyOf()
        w.process(l, r, n, fs)
        var maxDiff = 0f
        for (i in 0 until n) {
            val d = abs(l[i] - r[i])
            if (d > maxDiff) maxDiff = d
            assertTrue("mid-only stereo must stay centred (L-R=$d)", d < 1e-3f)
            assertTrue(l[i].isFinite() && r[i].isFinite())
        }
        assertTrue("mono content must still be audible (rms=${rms(l, 4800, n)})", rms(l, 4800, n) > 0.15f)
        assertTrue("centred mono must remain symmetric (maxDiff=$maxDiff)", maxDiff < 1e-4f)
    }

    @Test
    fun widenerIncreasesSideEnergyForCorrelatedWideSignal() {
        val n = fs
        val rnd = Random(42)
        val common = FloatArray(n) { (rnd.nextFloat() * 2f - 1f) * 0.3f }
        val diff = FloatArray(n) { (rnd.nextFloat() * 2f - 1f) * 0.12f }
        val baseL = FloatArray(n) { common[it] + diff[it] }
        val baseR = FloatArray(n) { common[it] - diff[it] }
        // Inter-channel correlation is about +0.72, above the mono-protection threshold: full widening allowed.

        fun ratioAt(width: Float): Float {
            val w = Widener(fs)
            w.width = width
            w.bassMonoHz = 140f
            w.protectMono = true
            val l = baseL.copyOf()
            val r = baseR.copyOf()
            w.process(l, r, n, fs)
            return sideMid(l, r, n / 2, n)
        }

        val r1 = ratioAt(1.0f)
        val r2 = ratioAt(2.0f)
        assertTrue("width 1.0 must still carry side energy (got $r1)", r1 > 0.1f)
        assertTrue("width 2.0 ($r2) must widen more than width 1.0 ($r1)", r2 > r1 * 1.3f)
    }

    @Test
    fun widenerProtectMonoLimitsWideningOnAntiCorrelatedSignal() {
        val n = fs
        val rnd = Random(7)
        val base = FloatArray(n) { (rnd.nextFloat() * 2f - 1f) * 0.3f }

        fun ratio(protect: Boolean): Float {
            val w = Widener(fs)
            w.width = 2.0f
            w.bassMonoHz = 100f
            w.protectMono = protect
            val l = FloatArray(n) { base[it] }
            val r = FloatArray(n) { -0.95f * base[it] }
            w.process(l, r, n, fs)
            return sideMid(l, r, n / 2, n)
        }

        val protectedRatio = ratio(true)
        val unprotectedRatio = ratio(false)
        assertTrue(
            "protectMono must limit widening on anti-correlated input (protected=$protectedRatio, unprotected=$unprotectedRatio)",
            unprotectedRatio > protectedRatio * 1.5f,
        )
    }

    // ------------------------------------------------------------------ crossfeed

    @Test
    fun crossfeedBleedsLeftChannelIntoRightAtLowerLevel() {
        val n = 24000
        val xf = CrossfeedUnit(fs)
        xf.level = 0.6f
        val l = sine(n, 440f, 0.5f)
        val r = FloatArray(n)
        xf.process(l, r, n)
        val leftRms = rms(l, 4800, n)
        val rightRms = rms(r, 4800, n)
        assertTrue("right ear must receive crossfeed from the left channel (rightRms=$rightRms)", rightRms > 0.01f)
        assertTrue("crossfeed must be quieter than the direct path ($rightRms vs $leftRms)", rightRms < leftRms * 0.6f)
        assertTrue("output must stay finite", l.all { it.isFinite() } && r.all { it.isFinite() })
    }

    // ------------------------------------------------------------------ bass enhancer

    @Test
    fun bassEnhancerBoostsLowFrequencyEnergy() {
        val n = 24000
        val b = BassEnhancer(fs)
        b.boostDb = 6f
        b.harmonics = 0.35f
        val l = sine(n, 80f, 0.3f)
        val r = l.copyOf()
        val inRms = rms(l, 4800, n)
        b.process(l, r, n)
        val outRms = rms(l, 4800, n)
        // +6 dB shelf at 90 Hz gives about +5.5 dB at 80 Hz (x1.9) plus a small harmonic addition.
        assertTrue("80 Hz sine must gain energy (in=$inRms, out=$outRms)", outRms > inRms * 1.4f)
        assertTrue("output must stay finite and bounded", l.all { it.isFinite() } && r.all { it.isFinite() } && abs(l.max()) < 3f)
    }

    // ------------------------------------------------------------------ loudness balance

    @Test
    fun loudnessBalanceBoostsQuietSignalAtMostByMaxBoost() {
        val total = fs * 4
        val block = 1024

        fun process(lb: LoudnessBalance, input: FloatArray): FloatArray {
            val out = input.copyOf()
            var pos = 0
            while (pos < total) {
                val n = minOf(block, total - pos)
                val bl = out.copyOfRange(pos, pos + n)
                val br = bl.copyOf()
                lb.process(bl, br, n, fs)
                System.arraycopy(bl, 0, out, pos, n)
                pos += n
            }
            return out
        }

        // Quiet 0.02 amplitude sine (-37 dBFS RMS) with a +6 dB ceiling on the boost.
        val lb = LoudnessBalance()
        lb.targetRmsDb = -20f
        lb.maxBoostDb = 6f
        lb.maxCutDb = 12f
        lb.speedMs = 900f
        val quietIn = sine(total, 440f, 0.02f)
        val quietOut = process(lb, quietIn)
        val inRms = rms(quietIn, total - fs, total)
        val outRms = rms(quietOut, total - fs, total)
        val gainDb = (20.0 * log10((outRms / inRms).toDouble())).toFloat()
        assertTrue("quiet signal must be boosted (gainDb=$gainDb)", gainDb > 4f)
        assertTrue("boost must never exceed maxBoost 6 dB (gainDb=$gainDb)", gainDb <= 6.15f)

        // Hot 0.9 amplitude sine (-3.9 dBFS RMS) must never be boosted.
        val lb2 = LoudnessBalance()
        lb2.targetRmsDb = -20f
        lb2.maxBoostDb = 6f
        lb2.maxCutDb = 12f
        lb2.speedMs = 300f
        val hotIn = sine(total, 440f, 0.9f)
        val hotOut = process(lb2, hotIn)
        val hotInRms = rms(hotIn, total - fs, total)
        val hotOutRms = rms(hotOut, total - fs, total)
        val hotGainDb = (20.0 * log10((hotOutRms / hotInRms).toDouble())).toFloat()
        assertTrue("hot signal must not be boosted (hotGainDb=$hotGainDb)", hotGainDb <= 0.1f)
        assertTrue("hot signal should be reduced toward the target (hotGainDb=$hotGainDb)", hotGainDb < -1f)
    }

    // ------------------------------------------------------------------ adaptive dynamics

    @Test
    fun adaptiveDynamicsNeverBoostsMoreThanMaxBoost() {
        val n = 24000
        val ad = AdaptiveDynamics()
        ad.amount = 1f
        ad.maxBoostDb = 5f
        val inL = sine(n, 330f, 0.01f)
        val inR = inL.copyOf()
        val l = inL.copyOf()
        val r = inR.copyOf()
        ad.process(l, r, n, fs)
        val inRms = rms(inL, 4800, n)
        val outRms = rms(l, 4800, n)
        val gainDb = (20.0 * log10((outRms / inRms).toDouble())).toFloat()
        assertTrue("quiet signal should be opened a little (gainDb=$gainDb)", gainDb > 0.5f)
        assertTrue("boost must stay <= maxBoost 5 dB (gainDb=$gainDb)", gainDb <= 5.05f)
        assertTrue("output must stay finite", l.all { it.isFinite() })
    }
}
