package com.sonicsphere.core.dsp

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Pure-Kotlin DSP primitives for Sonic Sphere.
 *
 * Every processor in this package is real-time safe: no allocation, no I/O and no
 * locking inside the process functions. Buffers are passed in by the caller and
 * are always non-interleaved stereo (left[] and right[]) unless stated otherwise.
 */
object DspMath {
    const val TWO_PI = (2.0 * PI).toFloat()

    fun dbToGain(db: Float): Float = 10f.pow(db / 20f)
    fun gainToDb(gain: Float): Float = 20f * log10(max(gain, 1e-9f))

    fun clamp(x: Float, lo: Float, hi: Float): Float = if (x < lo) lo else if (x > hi) hi else x
    fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    /** Removes denormal numbers that slow down IIR filters on ARM. */
    fun flush(x: Float): Float = if (abs(x) < 1e-20f) 0f else x

    fun isFinite(x: Float): Boolean = !x.isNaN() && !x.isInfinite()

    /** Time constant (ms) to one-pole smoothing coefficient for a given sample rate. */
    fun smoothingCoeff(fs: Int, timeMs: Float): Float {
        if (timeMs <= 0f) return 1f
        return 1f - exp(-1f / (fs * timeMs * 0.001f))
    }

    /** Soft saturator with unity gain near zero. */
    fun softClip(x: Float): Float = when {
        x > 3f -> 1f
        x < -3f -> -1f
        else -> {
            val x2 = x * x
            x * (27f + x2) / (27f + 9f * x2)
        }
    }
}

/**
 * Smoothed parameter. [target] is written by the control thread, [next] is read
 * by the audio thread, so a single float hand-off never produces clicks.
 */
class SmoothParam(initial: Float, var smoothMs: Float = 25f) {
    @Volatile var target: Float = initial
    var current: Float = initial
        private set
    private var coeff: Float = 0.01f
    private var coeffForFs: Int = -1

    fun snap(value: Float) {
        target = value
        current = value
    }

    fun set(value: Float) {
        target = value
    }

    fun next(fs: Int): Float {
        if (coeffForFs != fs) {
            coeff = DspMath.smoothingCoeff(fs, smoothMs)
            coeffForFs = fs
        }
        val t = target
        if (current != t) {
            current += (t - current) * coeff
            if (abs(t - current) < 1e-6f) current = t
        }
        return current
    }
}

/** One-pole low-pass filter used for meters, head shadow and simple tone shaping. */
class OnePole {
    var z: Float = 0f
        private set
    private var a: Float = 0.1f

    fun setCutoff(fs: Int, cutoffHz: Float) {
        val c = DspMath.clamp(cutoffHz, 5f, fs * 0.49f)
        a = 1f - exp(-DspMath.TWO_PI * c / fs)
    }

    fun process(x: Float): Float {
        z += a * (x - z)
        z = DspMath.flush(z)
        return z
    }

    fun reset() {
        z = 0f
    }
}

enum class FilterType { LOWPASS, HIGHPASS, BANDPASS, NOTCH, PEAK, LOWSHELF, HIGHSHELF, ALLPASS }

/** Direct Form II transposed biquad (RBJ cookbook coefficients). */
class Biquad {
    var b0: Float = 1f
    var b1: Float = 0f
    var b2: Float = 0f
    var a1: Float = 0f
    var a2: Float = 0f
    private var z1: Float = 0f
    private var z2: Float = 0f

    fun reset() {
        z1 = 0f
        z2 = 0f
    }

    fun setIdentity() {
        b0 = 1f; b1 = 0f; b2 = 0f; a1 = 0f; a2 = 0f
    }

    fun set(type: FilterType, fs: Int, freq: Float, q: Float = 0.7071f, gainDb: Float = 0f) {
        val f = DspMath.clamp(freq, 10f, fs * 0.49f)
        val w0 = DspMath.TWO_PI * f / fs
        val cw = cos(w0)
        val sw = sin(w0)
        val qq = max(q, 0.05f)
        val alpha = sw / (2f * qq)
        val a = 10f.pow(gainDb / 40f)
        var a0 = 1f
        when (type) {
            FilterType.LOWPASS -> {
                b0 = (1f - cw) / 2f; b1 = 1f - cw; b2 = (1f - cw) / 2f
                a0 = 1f + alpha; a1 = -2f * cw; a2 = 1f - alpha
            }
            FilterType.HIGHPASS -> {
                b0 = (1f + cw) / 2f; b1 = -(1f + cw); b2 = (1f + cw) / 2f
                a0 = 1f + alpha; a1 = -2f * cw; a2 = 1f - alpha
            }
            FilterType.BANDPASS -> {
                b0 = alpha; b1 = 0f; b2 = -alpha
                a0 = 1f + alpha; a1 = -2f * cw; a2 = 1f - alpha
            }
            FilterType.NOTCH -> {
                b0 = 1f; b1 = -2f * cw; b2 = 1f
                a0 = 1f + alpha; a1 = -2f * cw; a2 = 1f - alpha
            }
            FilterType.ALLPASS -> {
                b0 = 1f - alpha; b1 = -2f * cw; b2 = 1f + alpha
                a0 = 1f + alpha; a1 = -2f * cw; a2 = 1f - alpha
            }
            FilterType.PEAK -> {
                b0 = 1f + alpha * a; b1 = -2f * cw; b2 = 1f - alpha * a
                a0 = 1f + alpha / a; a1 = -2f * cw; a2 = 1f - alpha / a
            }
            FilterType.LOWSHELF -> {
                val s = 2f * sqrt(a) * alpha
                b0 = a * ((a + 1f) - (a - 1f) * cw + s)
                b1 = 2f * a * ((a - 1f) - (a + 1f) * cw)
                b2 = a * ((a + 1f) - (a - 1f) * cw - s)
                a0 = (a + 1f) + (a - 1f) * cw + s
                a1 = -2f * ((a - 1f) + (a + 1f) * cw)
                a2 = (a + 1f) + (a - 1f) * cw - s
            }
            FilterType.HIGHSHELF -> {
                val s = 2f * sqrt(a) * alpha
                b0 = a * ((a + 1f) + (a - 1f) * cw + s)
                b1 = -2f * a * ((a - 1f) + (a + 1f) * cw)
                b2 = a * ((a + 1f) + (a - 1f) * cw - s)
                a0 = (a + 1f) - (a - 1f) * cw + s
                a1 = 2f * ((a - 1f) - (a + 1f) * cw)
                a2 = (a + 1f) - (a - 1f) * cw - s
            }
        }
        val inv = 1f / a0
        b0 *= inv; b1 *= inv; b2 *= inv; a1 *= inv; a2 *= inv
    }

    fun process(x: Float): Float {
        val y = b0 * x + z1
        z1 = DspMath.flush(b1 * x - a1 * y + z2)
        z2 = DspMath.flush(b2 * x - a2 * y)
        return y
    }

    /** Frequency response magnitude (linear) at [freq] Hz for a given sample rate. */
    fun magnitudeAt(freq: Float, fs: Int): Float {
        val w = DspMath.TWO_PI * freq / fs
        val c1 = cos(w); val s1 = -sin(w)
        val c2 = cos(2f * w); val s2 = -sin(2f * w)
        val nr = b0 + b1 * c1 + b2 * c2
        val ni = b1 * s1 + b2 * s2
        val dr = 1f + a1 * c1 + a2 * c2
        val di = a1 * s1 + a2 * s2
        return sqrt((nr * nr + ni * ni) / max(dr * dr + di * di, 1e-12f))
    }
}

/**
 * Ten-band graphic equalizer. Band 0 is a low shelf, band 9 a high shelf, the
 * others are peaking filters. Gain range is clamped to +/- 12 dB per band.
 */
class EqBank(val sampleRate: Int) {
    val bandFreqs: FloatArray = floatArrayOf(31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)
    var gainsDb: FloatArray = FloatArray(10)
        private set
    private val left = Array(10) { Biquad() }
    private val right = Array(10) { Biquad() }
    private val active = BooleanArray(10)
    private var anyActive = false

    fun setBands(gains: FloatArray) {
        for (i in 0 until 10) {
            val g = DspMath.clamp(if (i < gains.size) gains[i] else 0f, -12f, 12f)
            if (g != gainsDb[i]) {
                gainsDb[i] = g
                configureBand(i)
            }
        }
        anyActive = (0 until 10).any { active[it] }
    }

    fun addBand(i: Int, deltaDb: Float) {
        val g = DspMath.clamp(gainsDb[i] + deltaDb, -12f, 12f)
        if (g != gainsDb[i]) {
            gainsDb[i] = g
            configureBand(i)
            anyActive = (0 until 10).any { active[it] }
        }
    }

    private fun configureBand(i: Int) {
        val g = gainsDb[i]
        if (abs(g) < 0.05f) {
            active[i] = false
            left[i].setIdentity(); right[i].setIdentity()
            return
        }
        active[i] = true
        val type = when (i) {
            0 -> FilterType.LOWSHELF
            9 -> FilterType.HIGHSHELF
            else -> FilterType.PEAK
        }
        val q = if (i == 0 || i == 9) 0.7071f else 1.4f
        val f = minOf(bandFreqs[i], sampleRate * 0.45f)
        left[i].set(type, sampleRate, f, q, g)
        right[i].set(type, sampleRate, f, q, g)
    }

    fun reset() {
        for (i in 0 until 10) { left[i].reset(); right[i].reset() }
    }

    /** Processes in place. */
    fun process(l: FloatArray, r: FloatArray, frames: Int) {
        if (!anyActive) return
        for (i in 0 until 10) {
            if (!active[i]) continue
            val bl = left[i]; val br = right[i]
            for (n in 0 until frames) {
                l[n] = bl.process(l[n])
                r[n] = br.process(r[n])
            }
        }
    }

    /** Combined response in dB at [freq] Hz (for UI curves and tests). */
    fun responseDbAt(freq: Float): Float {
        var mag = 1f
        for (i in 0 until 10) if (active[i]) mag *= left[i].magnitudeAt(freq, sampleRate)
        return DspMath.gainToDb(mag)
    }
}

/**
 * In-place radix-2 FFT with preallocated tables. Used for spectrum display and
 * for spectral features in the analyzer. Not thread safe: one instance per thread.
 */
class Fft(val size: Int) {
    init {
        require(size > 4 && (size and (size - 1)) == 0) { "FFT size must be a power of two" }
    }

    private val cosTable = FloatArray(size / 2) { cos(DspMath.TWO_PI * it / size) }
    private val sinTable = FloatArray(size / 2) { -sin(DspMath.TWO_PI * it / size) }
    private val rev = IntArray(size).also { r ->
        val bits = Integer.numberOfTrailingZeros(size)
        for (i in 0 until size) {
            var x = i; var y = 0
            for (b in 0 until bits) { y = (y shl 1) or (x and 1); x = x shr 1 }
            r[i] = y
        }
    }

    /**
     * Computes the power spectrum of a windowed frame. [window] is applied to a
     * copy of [input]; [outPower] receives size/2+1 bins. No allocation.
     */
    fun powerSpectrum(input: FloatArray, window: FloatArray, re: FloatArray, im: FloatArray, outPower: FloatArray) {
        for (i in 0 until size) {
            val j = rev[i]
            re[j] = input[i] * window[i]
            im[j] = 0f
        }
        var len = 2
        while (len <= size) {
            val half = len / 2
            val step = size / len
            var i = 0
            while (i < size) {
                for (k in 0 until half) {
                    val t = k * step
                    val wr = cosTable[t]; val wi = sinTable[t]
                    val ur = re[i + k]; val ui = im[i + k]
                    val vr = re[i + k + half] * wr - im[i + k + half] * wi
                    val vi = re[i + k + half] * wi + im[i + k + half] * wr
                    re[i + k] = ur + vr; im[i + k] = ui + vi
                    re[i + k + half] = ur - vr; im[i + k + half] = ui - vi
                }
                i += len
            }
            len = len shl 1
        }
        for (b in 0..size / 2) {
            val p = re[b] * re[b] + im[b] * im[b]
            outPower[b] = if (p.isNaN()) 0f else p
        }
    }

    companion object {
        fun hann(size: Int): FloatArray = FloatArray(size) { 0.5f - 0.5f * cos(DspMath.TWO_PI * it / (size - 1)) }
    }
}

/** Small helper to convert a linear level to a 0..1 display value. */
object MeterMath {
    fun toNormalized(linear: Float, floorDb: Float = -60f): Float {
        val db = DspMath.gainToDb(abs(linear))
        return DspMath.clamp((db - floorDb) / -floorDb, 0f, 1f)
    }
}

/** Linear interpolation for fractional delay reads. */
fun linearInterp(a: Float, b: Float, frac: Float): Float = a + (b - a) * frac

/** Natural log helper kept for callers that need it. */
fun lnSafe(x: Float): Float = ln(max(x, 1e-9f))

/** Tangent helper used by shelving filters in custom code. */
fun tanX(x: Float): Float = tan(x)
