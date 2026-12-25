package com.sonicsphere.core.dsp

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * JVM unit tests for the pure-Kotlin DSP primitives: RBJ biquads, 10-band EQ,
 * smoothed parameters, radix-2 FFT and dB helpers. Synthetic signals only.
 */
class DspPrimitivesTest {
    private val fs = 48000

    private fun sine(frames: Int, freq: Float, amp: Float, sampleRate: Int = fs): FloatArray =
        FloatArray(frames) { (amp * sin(2.0 * PI * freq * it / sampleRate)).toFloat() }

    private fun rms(buf: FloatArray, from: Int, to: Int): Float {
        var acc = 0.0
        for (i in from until to) acc += buf[i].toDouble() * buf[i]
        return sqrt((acc / (to - from)).toFloat())
    }

    @Test
    fun biquadFilterResponsesMatchExpectedShapes() {
        val hp = Biquad()
        hp.set(FilterType.HIGHPASS, fs, 1000f, 0.7071f, 0f)
        assertTrue("HP 1 kHz must reject 100 Hz (got ${hp.magnitudeAt(100f, fs)})", hp.magnitudeAt(100f, fs) < 0.2f)
        assertTrue("HP 1 kHz must pass 10 kHz (got ${hp.magnitudeAt(10000f, fs)})", hp.magnitudeAt(10000f, fs) > 0.9f)
        assertEquals("HP at cutoff = -3 dB", 0.7071f, hp.magnitudeAt(1000f, fs), 0.02f)

        val lp = Biquad()
        lp.set(FilterType.LOWPASS, fs, 1000f, 0.7071f, 0f)
        assertTrue("LP 1 kHz must pass 100 Hz", lp.magnitudeAt(100f, fs) > 0.9f)
        assertTrue("LP 1 kHz must reject 10 kHz", lp.magnitudeAt(10000f, fs) < 0.2f)

        val bp = Biquad()
        bp.set(FilterType.BANDPASS, fs, 1000f, 2f, 0f)
        assertTrue("BP 1 kHz passes its centre (got ${bp.magnitudeAt(1000f, fs)})", bp.magnitudeAt(1000f, fs) > 0.85f)
        assertTrue("BP 1 kHz rejects 100 Hz (got ${bp.magnitudeAt(100f, fs)})", bp.magnitudeAt(100f, fs) < 0.2f)

        val notch = Biquad()
        notch.set(FilterType.NOTCH, fs, 1000f, 2f, 0f)
        assertTrue("Notch 1 kHz removes 1 kHz (got ${notch.magnitudeAt(1000f, fs)})", notch.magnitudeAt(1000f, fs) < 0.05f)
        assertTrue("Notch 1 kHz passes 100 Hz", notch.magnitudeAt(100f, fs) > 0.9f)

        val lowShelf = Biquad()
        lowShelf.set(FilterType.LOWSHELF, fs, 200f, 0.7071f, 6f)
        assertTrue(
            "Low shelf +6 dB @200 Hz boosts 30 Hz (got ${DspMath.gainToDb(lowShelf.magnitudeAt(30f, fs))} dB)",
            DspMath.gainToDb(lowShelf.magnitudeAt(30f, fs)) > 5f,
        )
        assertTrue(
            "Low shelf +6 dB @200 Hz leaves 8 kHz untouched",
            abs(DspMath.gainToDb(lowShelf.magnitudeAt(8000f, fs))) < 0.3f,
        )

        val highShelf = Biquad()
        highShelf.set(FilterType.HIGHSHELF, fs, 4000f, 0.7071f, -6f)
        assertTrue(
            "High shelf -6 dB @4 kHz cuts 15 kHz (got ${DspMath.gainToDb(highShelf.magnitudeAt(15000f, fs))} dB)",
            DspMath.gainToDb(highShelf.magnitudeAt(15000f, fs)) < -5f,
        )
        assertTrue(
            "High shelf -6 dB @4 kHz leaves 100 Hz untouched",
            abs(DspMath.gainToDb(highShelf.magnitudeAt(100f, fs))) < 0.5f,
        )
    }

    @Test
    fun biquadPeakGainAtCenterIsSixDecibels() {
        val peak = Biquad()
        peak.set(FilterType.PEAK, fs, 1000f, 1.4f, 6f)
        val mag = peak.magnitudeAt(1000f, fs)
        // RBJ peaking filter: centre gain = A^2 = 10^(dB/20) = 1.995 for +6 dB.
        assertEquals("+6 dB peak at 1 kHz should be x2.0", 2.0f, mag, 0.1f)
        assertTrue("far from the centre the peak filter is ~unity", peak.magnitudeAt(100f, fs) < 1.15f)
        assertTrue("above the centre the peak filter is ~unity", peak.magnitudeAt(8000f, fs) < 1.15f)
    }

    @Test
    fun biquadFiltersStayStableOnFullScaleNoise() {
        val rnd = Random(99)
        val filters = listOf(
            Biquad().apply { set(FilterType.LOWPASS, fs, 200f, 0.9f) },
            Biquad().apply { set(FilterType.HIGHPASS, fs, 200f, 0.9f) },
            Biquad().apply { set(FilterType.PEAK, fs, 1000f, 5f, 12f) },
            Biquad().apply { set(FilterType.NOTCH, fs, 3000f, 0.3f) },
            Biquad().apply { set(FilterType.LOWSHELF, fs, 120f, 0.7071f, 12f) },
            Biquad().apply { set(FilterType.HIGHSHELF, fs, 8000f, 0.7071f, -12f) },
        )
        for (f in filters) {
            f.reset()
            var maxAbs = 0f
            for (i in 0 until fs) {
                val x = (rnd.nextFloat() * 2f - 1f) * 0.9f
                val y = f.process(x)
                assertTrue("filter output must stay finite at sample $i", y.isFinite())
                if (abs(y) > maxAbs) maxAbs = abs(y)
            }
            assertTrue("filter output must stay bounded (maxAbs=$maxAbs)", maxAbs < 20f)
        }
    }

    @Test
    fun eqBankFlatIsIdentityAndClampsGains() {
        val eq = EqBank(fs)
        eq.setBands(FloatArray(10))
        val l = sine(512, 440f, 0.4f)
        val r = sine(512, 660f, 0.4f)
        val l0 = l.copyOf()
        val r0 = r.copyOf()
        eq.process(l, r, 512)
        assertArrayEquals("flat EQ must leave left untouched", l0, l, 0f)
        assertArrayEquals("flat EQ must leave right untouched", r0, r, 0f)
        assertEquals("flat EQ response is 0 dB", 0f, eq.responseDbAt(1000f), 1e-4f)

        val g = FloatArray(10)
        g[5] = 30f
        eq.setBands(g)
        assertEquals("band 5 gain must clamp to +12 dB", 12f, eq.gainsDb[5], 1e-4f)
        assertEquals("+12 dB peak at 1 kHz", 12f, eq.responseDbAt(1000f), 1.2f)

        // Processed gain at the centre frequency: +12 dB = x3.98.
        val n = 24000
        val xl = sine(n, 1000f, 0.1f)
        val xr = xl.copyOf()
        val inRms = rms(xl, 4800, n)
        eq.process(xl, xr, n)
        val outRms = rms(xl, 4800, n)
        assertEquals("measured gain at 1 kHz should be about +12 dB", 3.98f, outRms / inRms, 0.5f)

        val gNeg = FloatArray(10)
        gNeg[5] = -30f
        eq.setBands(gNeg)
        assertEquals("band 5 gain must clamp to -12 dB", -12f, eq.gainsDb[5], 1e-4f)
        assertEquals("-12 dB peak at 1 kHz", -12f, eq.responseDbAt(1000f), 1.2f)

        eq.setBands(FloatArray(10))
        eq.addBand(5, 25f)
        assertEquals("addBand must clamp to +12 dB", 12f, eq.gainsDb[5], 1e-4f)
    }

    @Test
    fun smoothParamConvergesTowardTargetWithoutOvershoot() {
        val p = SmoothParam(0f, 25f)
        p.set(1f)
        var prev = 0f
        for (i in 0 until 30000) {
            val v = p.next(fs)
            assertTrue("must not overshoot at sample $i (v=$v)", v <= 1f + 1e-6f)
            assertTrue("must approach monotonically at sample $i", v >= prev - 1e-7f)
            prev = v
        }
        assertEquals("must converge to target", 1f, prev, 1e-4f)

        p.set(0f)
        // 3000 samples = 62.5 ms at 48 kHz ≈ 2.5 time constants of the 25 ms smoothing.
        for (i in 0 until 3000) prev = p.next(fs)
        assertTrue("must move back toward 0 (got $prev)", prev < 0.2f && prev > 0f)

        p.snap(0.25f)
        assertEquals("snap must jump exactly to the value", 0.25f, p.next(fs), 0f)
    }

    @Test
    fun fftConcentratesSineInExpectedBin() {
        val n = 1024
        val bin = 64
        val input = FloatArray(n) { sin(2.0 * PI * bin * it / n).toFloat() }
        val fft = Fft(n)
        val window = Fft.hann(n)
        val re = FloatArray(n)
        val im = FloatArray(n)
        val power = FloatArray(n / 2 + 1)
        fft.powerSpectrum(input, window, re, im, power)

        var maxBin = 0
        for (b in 0..n / 2) if (power[b] > power[maxBin]) maxBin = b
        assertEquals("peak power must be in bin $bin", bin, maxBin)
        assertTrue("energy must be concentrated (bin-1=${power[bin - 1]}, bin=${power[bin]})", power[bin] > power[bin - 1] * 2f)
        assertTrue("energy must be concentrated (bin+1=${power[bin + 1]}, bin=${power[bin]})", power[bin] > power[bin + 1] * 2f)
        // Silence must give zero power everywhere.
        val zeros = FloatArray(n)
        fft.powerSpectrum(zeros, window, re, im, power)
        for (b in 0..n / 2) assertEquals(0f, power[b], 1e-12f)
    }

    @Test
    fun dbGainConversionRoundTrips() {
        for (db in floatArrayOf(-60f, -48f, -12f, -6f, 0f, 3f, 6f, 12f, 24f)) {
            assertEquals("dB -> gain -> dB for $db", db, DspMath.gainToDb(DspMath.dbToGain(db)), 1e-3f)
        }
        assertEquals("0 dB = x1", 1f, DspMath.dbToGain(0f), 1e-6f)
        assertEquals("+6 dB = x1.995", 1.995f, DspMath.dbToGain(6f), 1e-3f)
        assertTrue(DspMath.isFinite(0f))
        assertTrue(DspMath.isFinite(-1e30f))
        assertFalse(DspMath.isFinite(Float.NaN))
        assertFalse(DspMath.isFinite(Float.POSITIVE_INFINITY))
        assertFalse(DspMath.isFinite(Float.NEGATIVE_INFINITY))
        assertEquals("clamp low", 0f, DspMath.clamp(-3f, 0f, 1f), 0f)
        assertEquals("clamp high", 1f, DspMath.clamp(3f, 0f, 1f), 0f)
    }
}
