package com.sonicsphere.core.musicai

import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Pure-Kotlin re-implementation of the CLAP2-M audio front-end (v0.16).
 *
 * Input: 10 s of mono PCM at 48 kHz (480 000 samples, range -1..1).
 * Chain (numerically equivalent to open_clip 4.2.1 `open_clip.audio`: `dsp.resample` Hann-sinc
 * 48 kHz -> 32 kHz, centred reflect-padded Hann STFT 1024 / hop 320, HTK 128-band log-mel
 * `10*log10(clamp(mel, 1e-10))`, NaFlex patchify 16x16 with "floor" padding of the last 7 frames):
 *  1. resample 48 kHz -> 32 kHz with the fixed 2-row / 23-tap Hann-windowed sinc kernel;
 *  2. 1 001 frames of 1024 samples (Hann periodic window, reflect padding 512);
 *  3. 513-bin power spectrum -> sparse 128-band triangular HTK mel filter bank (unnormalised);
 *  4. final 7 frames completed with the per-clip minimum of the mel matrix ("floor");
 *  5. patches [504, 256], ordered freq-major (8 freq strips x 63 time steps), inside a patch
 *     mel-minor (p_f = 16) then time-major (p_t = 16).
 *
 * Runs on the MusicAiAnalyzer worker thread only (never on the audio thread). All buffers are
 * preallocated; one instance must not be shared between threads. Output: float[504*256].
 */
class Clap2Frontend {

    companion object {
        const val INPUT_RATE = 48000
        const val MODEL_RATE = 32000
        const val WINDOW_SAMPLES = 480000
        const val MODEL_SAMPLES = 320000
        const val N_FFT = 1024
        const val HOP = 320
        const val N_FRAMES = 1001
        const val N_MELS = 128
        const val PATCH_FREQ = 16
        const val PATCH_TIME = 16
        const val FREQ_TOKENS = N_MELS / PATCH_FREQ      // 8
        const val TIME_TOKENS = 63                        // 1008 / 16
        const val TOKEN_COUNT = FREQ_TOKENS * TIME_TOKENS // 504
        const val PATCH_DIM = PATCH_FREQ * PATCH_TIME     // 256
        const val PATCH_FLOATS = TOKEN_COUNT * PATCH_DIM  // 129 024
        const val BINS = N_FFT / 2 + 1                    // 513

        private const val F_MIN = 50.0
        private const val F_MAX = 16000.0
        private const val ROLLOFF = 0.99
        private const val LOWPASS_WIDTH = 6.0
    }

    // ---- 48k -> 32k resampler (open_clip dsp.resample: gcd 16000 => orig 3, new 2) ----------
    private val orig = 3
    private val new = 2
    private val width = ceil(LOWPASS_WIDTH * orig / (min(orig, new) * ROLLOFF)).toInt() // 10
    private val taps = 2 * width + orig                                                 // 23
    private val kernel = Array(new) { FloatArray(taps) }

    // ---- STFT / FFT -------------------------------------------------------------------------
    private val window = FloatArray(N_FFT)
    private val twRe = FloatArray(N_FFT / 2)
    private val twIm = FloatArray(N_FFT / 2)
    private val bitRev = IntArray(N_FFT)
    private val re = FloatArray(N_FFT)
    private val im = FloatArray(N_FFT)
    private val power = FloatArray(BINS)

    // ---- sparse mel filter bank (per mel band: contiguous slice of bins/weights) -----------
    private val melOffset = IntArray(N_MELS + 1)
    private val melBin: IntArray
    private val melWeight: FloatArray

    // ---- work buffers -----------------------------------------------------------------------
    private val src = FloatArray(WINDOW_SAMPLES)
    private val pcm32 = FloatArray(MODEL_SAMPLES)
    private val mel = FloatArray((TIME_TOKENS * PATCH_TIME) * N_MELS) // 1008 x 128, padded after frame 1000

    init {
        val baseFreq = min(orig, new) * ROLLOFF
        for (r in 0 until new) {
            for (j in 0 until taps) {
                val idx = (j - width).toDouble() / orig
                var t = -r.toDouble() / new + idx
                t *= baseFreq
                t = t.coerceIn(-LOWPASS_WIDTH, LOWPASS_WIDTH)
                val w = cos(t * PI / LOWPASS_WIDTH / 2.0)
                val ww = w * w
                val tt = t * PI
                val sinc = if (tt == 0.0) 1.0 else sin(tt) / tt
                kernel[r][j] = (sinc * ww * (baseFreq / orig)).toFloat()
            }
        }

        // Periodic Hann window (torch.hann_window(1024)).
        for (n in 0 until N_FFT) window[n] = (0.5 - 0.5 * cos(2.0 * PI * n / N_FFT)).toFloat()

        // Twiddles exp(-2i*pi*k/N) and bit-reversal permutation.
        for (k in 0 until N_FFT / 2) {
            val a = -2.0 * PI * k / N_FFT
            twRe[k] = cos(a).toFloat(); twIm[k] = sin(a).toFloat()
        }
        var bits = 0
        while ((1 shl bits) < N_FFT) bits++
        for (i in 0 until N_FFT) {
            var x = i; var r = 0
            for (b in 0 until bits) { r = (r shl 1) or (x and 1); x = x shr 1 }
            bitRev[i] = r
        }

        // HTK mel filter bank (open_clip dsp.mel_filterbank), stored sparse per mel band.
        val melLow = hzToMel(F_MIN)
        val melHigh = hzToMel(F_MAX)
        val fPts = DoubleArray(N_MELS + 2) { k ->
            melToHz(melLow + (melHigh - melLow) * k / (N_MELS + 1))
        }
        val binHz = (MODEL_RATE / 2.0) / (BINS - 1)
        // Two passes: count non-zero weights per band, then fill the compact sparse table.
        val counts = IntArray(N_MELS)
        for (m in 0 until N_MELS) {
            val lo = fPts[m]; val center = fPts[m + 1]; val hi = fPts[m + 2]
            var c = 0
            for (b in 0 until BINS) {
                val f = b * binHz
                if (min((f - lo) / (center - lo), (hi - f) / (hi - center)) > 0.0) c++
            }
            counts[m] = c
        }
        var total = 0
        for (m in 0 until N_MELS) { melOffset[m] = total; total += counts[m] }
        melOffset[N_MELS] = total
        val binList = IntArray(total)
        val weightList = FloatArray(total)
        var cursor = 0
        for (m in 0 until N_MELS) {
            val lo = fPts[m]; val center = fPts[m + 1]; val hi = fPts[m + 2]
            for (b in 0 until BINS) {
                val f = b * binHz
                val w = min((f - lo) / (center - lo), (hi - f) / (hi - center))
                if (w > 0.0) { binList[cursor] = b; weightList[cursor] = w.toFloat(); cursor++ }
            }
        }
        melBin = binList
        melWeight = weightList
    }

    /**
     * Extracts the CLAP2-M input patches from [pcm48k] (mono, 48 kHz).
     * If longer than 10 s, the most recent 10 s are used; if shorter, zeros are appended.
     * [out] must hold [PATCH_FLOATS] floats. Returns [out].
     */
    fun extractPatches(pcm48k: FloatArray, out: FloatArray = FloatArray(PATCH_FLOATS)): FloatArray {
        require(out.size >= PATCH_FLOATS) { "out must hold $PATCH_FLOATS floats" }

        // 1. Prepare exactly 10 s in src (zero-padded at the end, or most recent 10 s).
        val n = pcm48k.size
        if (n >= WINDOW_SAMPLES) {
            val off = n - WINDOW_SAMPLES
            if (off == 0) System.arraycopy(pcm48k, 0, src, 0, WINDOW_SAMPLES)
            else System.arraycopy(pcm48k, off, src, 0, WINDOW_SAMPLES)
        } else {
            System.arraycopy(pcm48k, 0, src, 0, n)
            java.util.Arrays.fill(src, n, WINDOW_SAMPLES, 0f)
        }

        // 2. Resample 48 kHz -> 32 kHz (320 000 samples).
        resample48to32()

        // 3. Centred STFT of the 32 kHz signal (reflect padding) -> power spectrum -> sparse log-mel.
        val half = N_FFT / 2
        val srcLen = MODEL_SAMPLES
        for (frame in 0 until N_FRAMES) {
            val start = frame * HOP - half
            for (i in 0 until N_FFT) {
                val idx = start + i
                val s = when {
                    idx < 0 -> pcm32[-idx]
                    idx >= srcLen -> pcm32[2 * srcLen - 2 - idx]
                    else -> pcm32[idx]
                }
                re[i] = s * window[i]
                im[i] = 0f
            }
            fft()
            for (b in 0 until BINS) power[b] = re[b] * re[b] + im[b] * im[b]
            val base = frame * N_MELS
            for (m in 0 until N_MELS) {
                val end = melOffset[m + 1]
                var acc = 0f
                var k = melOffset[m]
                while (k < end) {
                    acc += power[melBin[k]] * melWeight[k]
                    k++
                }
                mel[base + m] = 10f * log10(max(acc, 1e-10f))
            }
        }

        // 4. "floor" completion: frames 1001..1007 are filled with the per-clip mel minimum.
        var minVal = Float.POSITIVE_INFINITY
        val realCount = N_FRAMES * N_MELS
        for (i in 0 until realCount) if (mel[i] < minVal) minVal = mel[i]
        java.util.Arrays.fill(mel, realCount, mel.size, minVal)

        // 5. Patchify: 8 freq strips x 63 time steps; inside a patch mel bin (p_f) is outer.
        var p = 0
        for (f in 0 until FREQ_TOKENS) {
            for (tt in 0 until TIME_TOKENS) {
                var o = p * PATCH_DIM
                val t0 = tt * PATCH_TIME
                for (j in 0 until PATCH_FREQ) {
                    val col = f * PATCH_FREQ + j
                    var row = t0 * N_MELS + col
                    for (k in 0 until PATCH_TIME) {
                        out[o++] = mel[row]
                        row += N_MELS
                    }
                }
                p++
            }
        }
        return out
    }

    private fun resample48to32() {
        val outLen = MODEL_SAMPLES
        var outIdx = 0
        var k = 0
        while (outIdx < outLen) {
            val base = k * orig - width
            for (r in 0 until new) {
                if (outIdx >= outLen) break
                val kr = kernel[r]
                val j0 = max(0, -base)
                val j1 = min(taps, WINDOW_SAMPLES - base)
                var acc = 0f
                for (j in j0 until j1) acc += kr[j] * src[base + j]
                pcm32[outIdx++] = acc
            }
            k++
        }
    }

    /** In-place radix-2 complex FFT of size [N_FFT]. */
    private fun fft() {
        val n = N_FFT
        val r = re; val ima = im
        for (i in 0 until n) {
            val j = bitRev[i]
            if (j > i) {
                val tr = r[i]; r[i] = r[j]; r[j] = tr
                val ti = ima[i]; ima[i] = ima[j]; ima[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val halfLen = len shr 1
            val step = n / len
            var start = 0
            while (start < n) {
                var tw = 0
                var j = 0
                while (j < halfLen) {
                    val wr = twRe[tw]; val wi = twIm[tw]
                    val a = start + j
                    val b = a + halfLen
                    val br = r[b]; val bi = ima[b]
                    val tr = br * wr - bi * wi
                    val ti = br * wi + bi * wr
                    r[b] = r[a] - tr; ima[b] = ima[a] - ti
                    r[a] += tr; ima[a] += ti
                    tw += step
                    j++
                }
                start += len
            }
            len = len shl 1
        }
    }

    private fun hzToMel(freq: Double): Double = 2595.0 * kotlin.math.log10(1.0 + freq / 700.0)
    private fun melToHz(mels: Double): Double = 700.0 * (Math.pow(10.0, mels / 2595.0) - 1.0)
}
