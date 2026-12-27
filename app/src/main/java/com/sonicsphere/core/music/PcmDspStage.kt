package com.sonicsphere.core.music

import com.sonicsphere.core.engine.EngineCore
import com.sonicsphere.core.smart.SmartEngine
import java.nio.ByteBuffer
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Hooks used by the Android layer to follow the format negotiated by the decoder. */
interface MusicDspHooks {
    fun onInputFormat(sampleRate: Int, channels: Int, floatInput: Boolean) {}
    fun onStreamReset() {}

    companion object {
        val NONE: MusicDspHooks = object : MusicDspHooks {}
    }
}

/**
 * Real PCM processing path of the music player (pure JVM, unit-testable without Android):
 *
 *   decoded PCM (16-bit or float, mono/stereo, any sample rate)
 *   → band-limited resampling to 48 kHz stereo float
 *   → SMART analyzer on the pre-DSP signal
 *   → EngineCore (the existing DSP graph: EQ, bass, clarity, spatial, dynamics, limiter, bypass)
 *   → 16-bit stereo PCM at 48 kHz for the audio device.
 *
 * With equal rates and bypass enabled, PCM16 input is copied bit-exactly to the output.
 * Not thread-safe: one instance belongs to the playback thread. After [configure], [process]
 * and [flush] do not allocate.
 */
class PcmDspStage(
    private val engine: EngineCore,
    private val smart: SmartEngine,
    private val hooks: MusicDspHooks = MusicDspHooks.NONE,
) {
    companion object {
        const val OUTPUT_RATE = 48000
        const val SUB_IN = SincResampler.IN_CHUNK
        const val DSP_BLOCK = 1024
        const val MAX_OUT_PER_CALL = SincResampler.MAX_OUT
        /**
         * Timing compensation of the A/B comparison: the EngineCore safety limiter delays the
         * processed path by its 64-sample look-ahead. The bypassed path (A = decoded PCM) is
         * delayed by the same amount here, so that A and B are sample-aligned when the listener
         * switches between them (no 1.33 ms jump, no click). A stays the bit-exact decoded PCM.
         */
        const val BYPASS_ALIGN_FRAMES = 64
        private const val ALIGN_RAMP = 1f / 32f
    }

    private val resampler = SincResampler()
    private var inRate = 48000
    private var channels = 2
    private var floatInput = false
    private var configured = false
    private val inL = FloatArray(SUB_IN)
    private val inR = FloatArray(SUB_IN)
    private val resL = FloatArray(MAX_OUT_PER_CALL)
    private val resR = FloatArray(MAX_OUT_PER_CALL)
    private val blkInL = FloatArray(DSP_BLOCK)
    private val blkInR = FloatArray(DSP_BLOCK)
    private val blkOutL = FloatArray(DSP_BLOCK)
    private val blkOutR = FloatArray(DSP_BLOCK)
    private val leftover = ByteArray(8)
    private var leftoverCount = 0
    // A/B timing alignment ring (64 frames): delays the bypassed A path like the limiter delays B.
    private val alignL = FloatArray(BYPASS_ALIGN_FRAMES)
    private val alignR = FloatArray(BYPASS_ALIGN_FRAMES)
    private var alignPos = 0
    private var alignBlend = 0f
    private var alignTarget = 0f

    @Volatile var inputSampleRate: Int = 0
        private set
    @Volatile var inputChannels: Int = 0
        private set
    @Volatile var floatPcm: Boolean = false
        private set
    @Volatile var bypassRate: Boolean = true
        private set
    @Volatile var totalFramesIn: Long = 0L
        private set
    @Volatile var totalFramesOut: Long = 0L
        private set

    private val frameBytes: Int get() = channels * (if (floatInput) 4 else 2)

    /** Configures the input format. The engine rate is fixed at 48 kHz, stereo, PCM16 output. */
    fun configure(sampleRate: Int, channelCount: Int, isFloat: Boolean) {
        require(sampleRate in 8000..384000) { "sample rate out of range: $sampleRate" }
        require(channelCount in 1..2) { "unsupported channel count: $channelCount" }
        inRate = sampleRate
        channels = channelCount
        floatInput = isFloat
        resampler.configure(sampleRate, OUTPUT_RATE)
        bypassRate = resampler.isBypass
        inputSampleRate = sampleRate
        inputChannels = channelCount
        floatPcm = isFloat
        leftoverCount = 0
        totalFramesIn = 0L
        totalFramesOut = 0L
        configured = true
        engine.reset()
        resetAlignment()
        try { smart.resetAnalysis() } catch (_: Throwable) {}
        hooks.onInputFormat(sampleRate, channelCount, isFloat)
    }

    /** Clears filter/resampler history and DSP delay lines (seek, track format change, flush). */
    fun reset() {
        resampler.reset()
        leftoverCount = 0
        engine.reset()
        resetAlignment()
        // Audio-thread safe: clears the measurement window only, never the SMART decision state.
        try { smart.resetAnalysis() } catch (_: Throwable) {}
        hooks.onStreamReset()
    }

    /** Clears the A/B alignment ring and snaps the alignment to the engine's current state. */
    private fun resetAlignment() {
        java.util.Arrays.fill(alignL, 0f)
        java.util.Arrays.fill(alignR, 0f)
        alignPos = 0
        // Only delay the bypass output when the engine itself does NOT put it through its limiter.
        // With normalisation / software volume / loudness match, bypass() is limited inside the
        // engine (64-sample look-ahead already applied), so adding another 64 frames would double it.
        alignTarget = if (engine.telemetry.bypassBlend > 0.995f && !engine.telemetry.bypassThroughLimiter) 1f else 0f
        alignBlend = alignTarget
    }

    /** Minimum output byte capacity needed to process [inputBytes] of PCM. */
    fun outputCapacityFor(inputBytes: Int): Int {
        val fb = frameBytes
        if (fb <= 0 || inputBytes <= 0) return 64
        val frames = ceil(inputBytes.toDouble() / fb).toInt()
        val outFrames = if (bypassRate) frames else ceil(frames * OUTPUT_RATE.toDouble() / inRate).toInt() + 4
        return outFrames * 4 + 64
    }

    /**
     * Processes the remaining bytes of [input] (little-endian PCM, frame-aligned) and writes
     * 16-bit stereo 48 kHz little-endian PCM to [output]. Returns the number of bytes written.
     * Consumes all of [input].
     */
    fun process(input: ByteBuffer, output: ByteBuffer): Int {
        check(configured) { "configure() must be called before process()" }
        val fb = frameBytes
        var written = 0

        // Complete a partial frame left by a previous call (decoders normally send whole frames).
        if (leftoverCount > 0) {
            while (leftoverCount < fb && input.hasRemaining()) leftover[leftoverCount++] = input.get()
            if (leftoverCount < fb) return 0
            decodeArrayFrame(leftover, 0, inL, inR, 0)
            leftoverCount = 0
            totalFramesIn++
            written += render(resampledFrom(inL, inR, 1), output)
        }

        while (input.remaining() >= fb) {
            val take = minOf(SUB_IN, input.remaining() / fb)
            for (i in 0 until take) decodeBufferFrame(input, i)
            totalFramesIn += take
            written += render(resampledFrom(inL, inR, take), output)
        }
        if (input.hasRemaining()) {
            while (input.hasRemaining() && leftoverCount < leftover.size) leftover[leftoverCount++] = input.get()
            input.position(input.limit())
        }
        return written
    }

    /**
     * End of stream: renders the tail of the resampler (at most a few frames) through the DSP.
     * Returns bytes written (0 for equal-rate streams: there is no look-ahead to flush).
     */
    fun flush(output: ByteBuffer): Int {
        check(configured) { "configure() must be called before flush()" }
        if (leftoverCount > 0) {
            // An incomplete trailing frame is ignored (corrupt / truncated file): no invented samples.
            leftoverCount = 0
        }
        if (bypassRate) {
            resampler.reset()
            return 0
        }
        val produced = resampler.flush(resL, resR)
        if (produced <= 0) return 0
        return render(produced, output)
    }

    private fun resampledFrom(srcL: FloatArray, srcR: FloatArray, frames: Int): Int =
        resampler.process(srcL, srcR, frames, resL, resR)

    private fun render(produced: Int, output: ByteBuffer): Int {
        if (produced <= 0) return 0
        var off = 0
        var done = 0
        while (off < produced) {
            val block = minOf(DSP_BLOCK, produced - off)
            System.arraycopy(resL, off, blkInL, 0, block)
            System.arraycopy(resR, off, blkInR, 0, block)
            // SMART analyzes the real pre-DSP PCM of the track.
            try {
                smart.analyze(blkInL, blkInR, block)
            } catch (_: Throwable) {
            }
            engine.render(blkInL, blkInR, blkOutL, blkOutR, block)
            // A/B timing alignment: when the engine is in true bypass (A), delay its output by the
            // limiter look-ahead (64 frames) so A and B have exactly the same latency. The switch
            // between the direct and delayed output is ramped over 32 samples (no click).
            val eb = engine.telemetry.bypassBlend
            if (eb >= 0.995f && !engine.telemetry.bypassThroughLimiter) alignTarget = 1f
            else if (eb <= 0.02f || (eb >= 0.995f && engine.telemetry.bypassThroughLimiter)) alignTarget = 0f
            if (totalFramesOut == 0L) alignBlend = alignTarget
            for (i in 0 until block) {
                if (alignBlend < alignTarget) alignBlend = minOf(alignTarget, alignBlend + ALIGN_RAMP)
                else if (alignBlend > alignTarget) alignBlend = maxOf(alignTarget, alignBlend - ALIGN_RAMP)
                val a = alignBlend
                val el = blkOutL[i]
                val er = blkOutR[i]
                val dl = alignL[alignPos]
                val dr = alignR[alignPos]
                alignL[alignPos] = el
                alignR[alignPos] = er
                alignPos = (alignPos + 1) and (BYPASS_ALIGN_FRAMES - 1)
                val ol = if (a >= 1f) dl else if (a <= 0f) el else el + (dl - el) * a
                val or = if (a >= 1f) dr else if (a <= 0f) er else er + (dr - er) * a
                val l = (ol.coerceIn(-1f, 1f) * 32768f).roundToInt().coerceIn(-32768, 32767)
                val r = (or.coerceIn(-1f, 1f) * 32768f).roundToInt().coerceIn(-32768, 32767)
                output.put((l and 0xFF).toByte())
                output.put(((l shr 8) and 0xFF).toByte())
                output.put((r and 0xFF).toByte())
                output.put(((r shr 8) and 0xFF).toByte())
            }
            off += block
            done += block
        }
        totalFramesOut += done
        return done * 4
    }

    private fun decodeBufferFrame(buf: ByteBuffer, i: Int) {
        if (channels == 2) {
            inL[i] = readBufferSample(buf)
            inR[i] = readBufferSample(buf)
        } else {
            val m = readBufferSample(buf)
            inL[i] = m
            inR[i] = m
        }
    }

    private fun readBufferSample(buf: ByteBuffer): Float {
        return if (floatInput) {
            val b0 = buf.get().toInt() and 0xFF
            val b1 = buf.get().toInt() and 0xFF
            val b2 = buf.get().toInt() and 0xFF
            val b3 = buf.get().toInt() and 0xFF
            val v = Float.fromBits(b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24))
            if (v.isFinite()) v.coerceIn(-1.5f, 1.5f) else 0f
        } else {
            val lo = buf.get().toInt() and 0xFF
            val hi = buf.get().toInt()
            val s = ((hi shl 8) or lo).toShort().toInt()
            s / 32768f
        }
    }

    private fun decodeArrayFrame(arr: ByteArray, off: Int, dstL: FloatArray, dstR: FloatArray, i: Int) {
        if (floatInput) {
            if (channels == 2) {
                dstL[i] = floatFromArray(arr, off).let { if (it.isFinite()) it.coerceIn(-1.5f, 1.5f) else 0f }
                dstR[i] = floatFromArray(arr, off + 4).let { if (it.isFinite()) it.coerceIn(-1.5f, 1.5f) else 0f }
            } else {
                val m = floatFromArray(arr, off).let { if (it.isFinite()) it.coerceIn(-1.5f, 1.5f) else 0f }
                dstL[i] = m; dstR[i] = m
            }
        } else {
            if (channels == 2) {
                dstL[i] = shortFromArray(arr, off) / 32768f
                dstR[i] = shortFromArray(arr, off + 2) / 32768f
            } else {
                val m = shortFromArray(arr, off) / 32768f
                dstL[i] = m; dstR[i] = m
            }
        }
    }

    private fun shortFromArray(arr: ByteArray, off: Int): Int {
        val lo = arr[off].toInt() and 0xFF
        val hi = arr[off + 1].toInt()
        return ((hi shl 8) or lo).toShort().toInt()
    }

    private fun floatFromArray(arr: ByteArray, off: Int): Float {
        val bits = (arr[off].toInt() and 0xFF) or
            ((arr[off + 1].toInt() and 0xFF) shl 8) or
            ((arr[off + 2].toInt() and 0xFF) shl 16) or
            ((arr[off + 3].toInt() and 0xFF) shl 24)
        return Float.fromBits(bits)
    }
}
