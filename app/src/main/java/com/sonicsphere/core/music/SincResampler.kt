package com.sonicsphere.core.music

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin

/**
 * Streaming band-limited resampler (windowed sinc, 48 taps, Blackman window, 512 polyphase steps).
 *
 * Used to bring decoded PCM of any sample rate to the DSP engine's fixed 48 kHz rate. The
 * equal-rate case is an exact copy (no filter, bit-exact). Pure JVM, no allocation after
 * [configure]. One instance is owned by the playback thread.
 */
class SincResampler(private val taps: Int = 48, private val phases: Int = 512) {

    companion object {
        /** Largest input chunk accepted by one [process] call. */
        const val IN_CHUNK = 512
        /** Output capacity needed for [IN_CHUNK] input frames (worst case 8 kHz → 48 kHz) plus filter carry. */
        const val MAX_OUT = 4096
    }

    private val half = taps / 2
    private var ratio = 1.0 // input frames per output frame
    private var inRate = 48000
    private var outRate = 48000
    private val table = FloatArray(phases * taps)
    private val bufL = FloatArray(taps + IN_CHUNK + 8)
    private val bufR = FloatArray(taps + IN_CHUNK + 8)
    private var bufStart = 0L // global input index of buf[0]
    private var bufCount = 0
    private var readPos = 0.0 // global input coordinate of the next output frame
    private var totalIn = 0L

    /** True when input and output rates are equal: frames pass through unchanged. */
    var isBypass = true
        private set

    init {
        configure(48000, 48000)
    }

    fun configure(inSampleRate: Int, outSampleRate: Int) {
        require(inSampleRate in 8000..384000) { "input sample rate out of range: $inSampleRate" }
        require(outSampleRate in 8000..384000) { "output sample rate out of range: $outSampleRate" }
        inRate = inSampleRate
        outRate = outSampleRate
        ratio = inSampleRate.toDouble() / outSampleRate.toDouble()
        isBypass = inSampleRate == outSampleRate
        if (!isBypass) buildTable(min(1.0, outSampleRate.toDouble() / inSampleRate.toDouble()))
        reset()
    }

    private fun buildTable(cutoff: Double) {
        // 4 % transition margin for the Blackman kernel.
        val c = cutoff * 0.96
        for (p in 0 until phases) {
            val frac = (p + 0.5) / phases
            var sum = 0.0
            for (k in 0 until taps) {
                val u = frac - (k - (half - 1))
                val x = u / half
                val win = if (abs(x) >= 1.0) 0.0 else 0.42 + 0.5 * cos(PI * x) + 0.08 * cos(2.0 * PI * x)
                val sinc = if (abs(u) < 1e-12) 1.0 else sin(PI * c * u) / (PI * c * u)
                val w = c * sinc * win
                table[p * taps + k] = w.toFloat()
                sum += w
            }
            if (abs(sum) > 1e-9) {
                val inv = (1.0 / sum).toFloat()
                for (k in 0 until taps) table[p * taps + k] *= inv
            }
        }
    }

    fun reset() {
        java.util.Arrays.fill(bufL, 0f)
        java.util.Arrays.fill(bufR, 0f)
        bufStart = -half.toLong()
        bufCount = half // zero history before the first input frame
        readPos = 0.0
        totalIn = 0L
    }

    /** Maximum number of output frames produced for [inFrames] input frames (capacity hint). */
    fun maxOutputFor(inFrames: Int): Int = if (isBypass) inFrames else ceil(inFrames / ratio).toInt() + 2

    /**
     * Appends [frames] input frames (frames <= [IN_CHUNK]) and writes the output frames that
     * are fully determined by the available input into [outL]/[outR], starting at index 0.
     * Returns the number of output frames written.
     */
    fun process(inputL: FloatArray, inputR: FloatArray, frames: Int, outL: FloatArray, outR: FloatArray): Int {
        if (frames <= 0) return 0
        if (isBypass) {
            System.arraycopy(inputL, 0, outL, 0, frames)
            System.arraycopy(inputR, 0, outR, 0, frames)
            totalIn += frames
            return frames
        }
        require(frames <= IN_CHUNK) { "frames ($frames) exceeds IN_CHUNK ($IN_CHUNK)" }
        var produced = 0
        var inOff = 0
        while (inOff < frames) {
            var space = bufL.size - bufCount
            if (space <= 0) {
                compact()
                space = bufL.size - bufCount
            }
            val n = min(min(space, frames - inOff), IN_CHUNK)
            System.arraycopy(inputL, inOff, bufL, bufCount, n)
            System.arraycopy(inputR, inOff, bufR, bufCount, n)
            bufCount += n
            inOff += n
            totalIn += n
            val end = bufStart + bufCount // exclusive global end of available input
            while (produced < outL.size) {
                val fi = floor(readPos).toLong()
                if (fi + half >= end) break
                val base = fi - (half - 1)
                val idx = (base - bufStart).toInt()
                if (idx < 0 || idx + taps > bufCount) break
                val frac = (readPos - fi).toFloat()
                val ph = (frac * phases).toInt().coerceIn(0, phases - 1) * taps
                var sl = 0f
                var sr = 0f
                for (k in 0 until taps) {
                    val c = table[ph + k]
                    sl += bufL[idx + k] * c
                    sr += bufR[idx + k] * c
                }
                outL[produced] = sl
                outR[produced] = sr
                produced++
                readPos += ratio
            }
            compact()
        }
        return produced
    }

    /**
     * End of stream: writes the remaining output frames (with the future input implicitly
     * zero) and resets the resampler for the next stream. Returns frames written.
     */
    fun flush(outL: FloatArray, outR: FloatArray): Int {
        if (isBypass) {
            reset()
            return 0
        }
        var produced = 0
        val end = totalIn
        while (produced < outL.size && readPos < end - 1e-9) {
            val fi = floor(readPos).toLong()
            val frac = (readPos - fi).toFloat()
            val ph = (frac * phases).toInt().coerceIn(0, phases - 1) * taps
            var sl = 0f
            var sr = 0f
            for (k in 0 until taps) {
                val g = fi - (half - 1) + k
                if (g >= 0 && g < end) {
                    val idx = (g - bufStart).toInt()
                    if (idx in 0 until bufCount) {
                        val c = table[ph + k]
                        sl += bufL[idx] * c
                        sr += bufR[idx] * c
                    }
                }
            }
            outL[produced] = sl
            outR[produced] = sr
            produced++
            readPos += ratio
        }
        reset()
        return produced
    }

    /** Drops samples that no future output can need, keeping the look-ahead window. */
    private fun compact() {
        val neededStart = floor(readPos).toLong() - (half - 1)
        val drop = (neededStart - bufStart).toInt()
        if (drop <= 0 || bufCount == 0) return
        val d = min(drop, bufCount)
        val keep = bufCount - d
        if (keep > 0) {
            System.arraycopy(bufL, d, bufL, 0, keep)
            System.arraycopy(bufR, d, bufR, 0, keep)
        }
        bufCount = keep
        bufStart += d
    }
}
