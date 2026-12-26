package com.sonicsphere.core.music

import com.sonicsphere.core.engine.EngineCore
import com.sonicsphere.core.engine.EngineParams
import com.sonicsphere.core.engine.LayerConfig
import com.sonicsphere.core.engine.EffectType
import com.sonicsphere.core.smart.SmartEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Unit tests of the real PCM path used by the music player: decoding buffers → PcmDspStage →
 * EngineCore → PCM16 output. No Android, no Media3 required.
 */
class MusicDspPipelineTest {

    private fun pcm16Bytes(left: ShortArray, right: ShortArray?): ByteArray {
        val n = left.size
        val out = ByteArray(n * 4)
        var p = 0
        for (i in 0 until n) {
            val l = left[i].toInt()
            val r = (right?.get(i) ?: left[i]).toInt()
            out[p++] = (l and 0xFF).toByte(); out[p++] = ((l shr 8) and 0xFF).toByte()
            out[p++] = (r and 0xFF).toByte(); out[p++] = ((r shr 8) and 0xFF).toByte()
        }
        return out
    }

    /** Cleaner collection: each call returns exactly the bytes written in that call. */
    private fun processAll(
        stage: PcmDspStage,
        bytes: ByteArray,
        chunkBytes: Int,
    ): ShortArray {
        val input = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var outSize = 0
        var out = ShortArray(bytes.size / 2 + 1024)
        while (input.hasRemaining()) {
            val take = minOf(chunkBytes, input.remaining())
            val inBuf = ByteBuffer.allocate(take).order(ByteOrder.LITTLE_ENDIAN)
            val tmp = ByteArray(take)
            input.get(tmp)
            inBuf.put(tmp); inBuf.flip()
            val cap = stage.outputCapacityFor(take)
            val outBuf = ByteBuffer.allocate(cap).order(ByteOrder.LITTLE_ENDIAN)
            val written = stage.process(inBuf, outBuf)
            assertEquals(0, inBuf.remaining())
            if (outSize + written / 2 > out.size) out = out.copyOf(maxOf(out.size * 2, outSize + written / 2 + 1024))
            outBuf.position(0)
            var i = 0
            while (i < written) {
                val lo = outBuf.get().toInt() and 0xFF
                val hi = outBuf.get().toInt()
                out[outSize++] = ((hi shl 8) or lo).toShort()
                i += 2
            }
        }
        val cap = PcmDspStage.MAX_OUT_PER_CALL * 4
        val outBuf = ByteBuffer.allocate(cap).order(ByteOrder.LITTLE_ENDIAN)
        val written = stage.flush(outBuf)
        if (outSize + written / 2 > out.size) out = out.copyOf(outSize + written / 2 + 16)
        outBuf.position(0)
        var i = 0
        while (i < written) {
            val lo = outBuf.get().toInt() and 0xFF
            val hi = outBuf.get().toInt()
            out[outSize++] = ((hi shl 8) or lo).toShort()
            i += 2
        }
        return out.copyOf(outSize)
    }

    @Test fun resamplerIsExactForEqualRates() {
        val r = SincResampler()
        r.configure(48000, 48000)
        assertTrue(r.isBypass)
        val l = FloatArray(128) { it * 0.001f }
        val rr = FloatArray(128) { -it * 0.002f }
        val ol = FloatArray(128); val or = FloatArray(128)
        assertEquals(128, r.process(l, rr, 128, ol, or))
        assertEquals(l.toList(), ol.toList())
        assertEquals(rr.toList(), or.toList())
        assertEquals(0, r.flush(ol, or))
    }

    @Test fun resampler44kTo48kPreservesToneWithHighSnrAndLength() {
        val inRate = 44100
        val freq = 1000.0
        val frames = inRate * 2 // 2 s
        val l = FloatArray(frames) { (0.5 * sin(2 * PI * freq * it / inRate)).toFloat() }
        val r = FloatArray(frames) { (0.5 * sin(2 * PI * freq * it / inRate + 0.3)).toFloat() }
        val res = SincResampler()
        res.configure(inRate, 48000)
        val outL = FloatArray(48000 * 2 + 64); val outR = FloatArray(outL.size)
        var outN = 0
        var off = 0
        val chunk = SincResampler.IN_CHUNK
        val tmpL = FloatArray(SincResampler.MAX_OUT); val tmpR = FloatArray(SincResampler.MAX_OUT)
        while (off < frames) {
            val n = minOf(chunk, frames - off)
            val p = res.process(l.copyOfRange(off, off + n), r.copyOfRange(off, off + n), n, tmpL, tmpR)
            System.arraycopy(tmpL, 0, outL, outN, p); System.arraycopy(tmpR, 0, outR, outN, p)
            outN += p; off += n
        }
        val tail = res.flush(tmpL, tmpR)
        System.arraycopy(tmpL, 0, outL, outN, tail); System.arraycopy(tmpR, 0, outR, outN, tail)
        outN += tail
        assertEquals(96000.0, outN.toDouble(), 3.0) // 2 s at 48 kHz
        // Compare with the ideal 1 kHz sine (fit amplitude/phase on the steady part).
        var sumL = 0.0; var sumR = 0.0; var cnt = 0
        for (i in 2400 until outN - 2400) {
            val ideal = 0.5 * sin(2 * PI * freq * i / 48000.0)
            val d = outL[i] - ideal
            sumL += d * d; sumR += ideal * ideal; cnt++
        }
        val snrDb = 10 * kotlin.math.log10(sumR / maxOf(sumL, 1e-12))
        assertTrue("resampler SNR too low: $snrDb dB", snrDb > 55.0)
        // Amplitude in dB at 1 kHz stays within 0.2 dB.
        var peak = 0.0
        for (i in 4800 until outN - 4800) peak = maxOf(peak, abs(outL[i]).toDouble())
        val gainDb = 20 * kotlin.math.log10(peak / 0.5)
        assertTrue("gain $gainDb dB", abs(gainDb) < 0.2)
        // Right channel keeps its 0.3 rad phase shift.
        var maxDiff = 0.0
        for (i in 4800 until outN - 4800) {
            val idealR = 0.5 * sin(2 * PI * freq * i / 48000.0 + 0.3)
            maxDiff = maxOf(maxDiff, abs(outR[i] - idealR))
        }
        assertTrue("right channel max error $maxDiff", maxDiff < 0.01)
    }

    @Test fun resamplerDownsamplingRejectsAliasing() {
        val inRate = 96000
        val frames = 96000 / 2
        // 30 kHz tone at 96 kHz: above the 24 kHz output Nyquist, must be filtered out.
        val l = FloatArray(frames) { (0.8 * sin(2 * PI * 30000.0 * it / inRate)).toFloat() }
        val res = SincResampler()
        res.configure(inRate, 48000)
        val outL = FloatArray(48000); val outR = FloatArray(48000)
        var n = 0
        val tmpL = FloatArray(SincResampler.MAX_OUT); val tmpR = FloatArray(SincResampler.MAX_OUT)
        var off = 0
        while (off < frames) {
            val k = minOf(SincResampler.IN_CHUNK, frames - off)
            val seg = l.copyOfRange(off, off + k)
            val p = res.process(seg, seg, k, tmpL, tmpR)
            System.arraycopy(tmpL, 0, outL, n, p); System.arraycopy(tmpR, 0, outR, n, p)
            n += p; off += k
        }
        val tail = res.flush(tmpL, tmpR)
        n += tail
        var sum = 0.0
        for (i in 200 until n - 200) sum += outL[i] * outL[i]
        val rms = sqrt(sum / maxOf(1, n - 400))
        val db = 20 * kotlin.math.log10(maxOf(rms.toDouble(), 1e-9) / 0.565)
        assertTrue("alias rejection only $db dB", db < -45.0)
    }

    @Test fun bypassIsBitExactDecodedPcmAlignedWithProcessedPathFor48kStereoPcm16() {
        val frames = 5000
        val l = ShortArray(frames) { (sin(it * 0.031) * 20000).roundToInt().toShort() }
        val r = ShortArray(frames) { (sin(it * 0.047 + 1.0) * 15000).roundToInt().toShort() }
        val bytes = pcm16Bytes(l, r)
        // A = bit-exact decoded PCM, delayed by 64 frames so that its timing matches the processed
        // path (the safety limiter itself has a 64-frame look-ahead delay).
        val delay = PcmDspStage.BYPASS_ALIGN_FRAMES
        val expected = ShortArray(frames * 2)
        for (i in delay until frames) { expected[i * 2] = l[i - delay]; expected[i * 2 + 1] = r[i - delay] }

        for (chunkFrames in intArrayOf(1, 17, 333, 2000)) {
            val engine = EngineCore(48000)
            val smart = SmartEngine(48000)
            val stage = PcmDspStage(engine, smart)
            stage.configure(48000, 2, false)
            engine.setParams(EngineParams(bypass = true))
            val z = FloatArray(64); engine.render(z, z, z, z, 64); engine.reset()
            val out = processAll(stage, bytes, chunkFrames * 4)
            assertEquals(frames * 2, out.size)
            assertTrue("chunk $chunkFrames not bit-exact / aligned", out.contentEquals(expected))
            assertEquals(frames.toLong(), stage.totalFramesOut)
        }
    }

    @Test fun processedOutputDiffersFromBypassAndIsClippingSafe() {
        val frames = 48000
        val l = ShortArray(frames) { (sin(it * 0.05) * 28000 + sin(it * 0.011) * 6000).roundToInt().coerceIn(-32768, 32767).toShort() }
        val r = ShortArray(frames) { (sin(it * 0.05 + 0.4) * 26000).roundToInt().coerceIn(-32768, 32767).toShort() }
        val bytes = pcm16Bytes(l, r)
        val bypassEngine = EngineCore(48000)
        val bypassStage = PcmDspStage(bypassEngine, SmartEngine(48000))
        bypassStage.configure(48000, 2, false)
        bypassEngine.setParams(EngineParams(bypass = true))
        val z = FloatArray(64); bypassEngine.render(z, z, z, z, 64); bypassEngine.reset()
        val dry = processAll(bypassStage, bytes, 4096)

        val engine = EngineCore(48000)
        val stage = PcmDspStage(engine, SmartEngine(48000))
        stage.configure(48000, 2, false)
        engine.setParams(EngineParams(
            layers = listOf(
                LayerConfig("eq", EffectType.CUSTOM_EQ, params = mapOf("band1" to 6f, "band7" to 4f)),
                LayerConfig("bass", EffectType.BASS_ENHANCE, params = mapOf("boost" to 6f, "harmonics" to 0.35f)),
            ),
            masterIntensity = 1f,
            limiterCeiling = 0.95f,
        ))
        engine.render(z, z, z, z, 64); engine.reset()
        val wet = processAll(stage, bytes, 4096)
        assertEquals(dry.size, wet.size)
        var diff = 0.0; var clip = 0
        for (i in dry.indices) {
            val d = (wet[i] - dry[i]).toDouble() / 32768.0
            diff += d * d
            if (wet[i] == Short.MAX_VALUE || wet[i] == Short.MIN_VALUE) clip++
        }
        val diffDb = 10 * kotlin.math.log10(maxOf(diff / dry.size, 1e-12))
        assertTrue("processed signal should differ from dry (diff $diffDb dB)", diffDb > -20.0)
        assertTrue("unexpected clipping: $clip samples", clip < 5)
        assertTrue(engine.telemetry.outPeak <= 0.96f)
    }

    @Test fun monoAndFloatInputAreAccepted() {
        // Mono PCM16 → identical stereo channels.
        val frames = 1000
        val mono = ByteArray(frames * 2)
        for (i in 0 until frames) {
            val v = (sin(i * 0.05) * 12000).roundToInt()
            mono[i * 2] = (v and 0xFF).toByte(); mono[i * 2 + 1] = ((v shr 8) and 0xFF).toByte()
        }
        val stage = PcmDspStage(EngineCore(48000), SmartEngine(48000))
        stage.configure(48000, 1, false)
        assertEquals(1, stage.inputChannels)
        val out = processAll(stage, mono, 512)
        assertEquals(frames * 2, out.size)
        for (i in 0 until frames) assertEquals(out[i * 2].toInt(), out[i * 2 + 1].toInt())

        // Float PCM with NaN/Inf must not crash or propagate non-finite values.
        val floatEngine = EngineCore(48000)
        val floatStage = PcmDspStage(floatEngine, SmartEngine(48000))
        floatStage.configure(44100, 2, true)
        assertTrue(floatStage.floatPcm)
        val buf = ByteBuffer.allocate(4 * 2 * 100).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until 100) {
            if (i == 5) { buf.putInt(Float.NaN.toRawBits()); buf.putInt(Float.POSITIVE_INFINITY.toRawBits()) }
            else { buf.putFloat(0.3f * sin(i * 0.1).toFloat()); buf.putFloat(0.3f * sin(i * 0.1 + 0.2).toFloat()) }
        }
        buf.flip()
        val outBuf = ByteBuffer.allocate(floatStage.outputCapacityFor(buf.remaining())).order(ByteOrder.LITTLE_ENDIAN)
        val written = floatStage.process(buf, outBuf)
        assertTrue(written > 0)
        outBuf.flip()
        while (outBuf.remaining() >= 2) outBuf.getShort() // finite conversion, no exception
    }

    @Test fun partialFramesEmptyAndTinyInputAreHandled() {
        val stage = PcmDspStage(EngineCore(48000), SmartEngine(48000))
        stage.configure(48000, 2, false)
        // Empty input.
        val empty = ByteBuffer.allocate(0)
        val out0 = ByteBuffer.allocate(64)
        assertEquals(0, stage.process(empty, out0))
        // 3 bytes = one byte short of one stereo PCM16 frame: buffered, then completed by next call.
        val bytes = byteArrayOf(1, 0, 2, 0, 3, 0, 4, 0) // two tiny frames
        val first = ByteBuffer.wrap(bytes, 0, 3)
        val out1 = ByteBuffer.allocate(stage.outputCapacityFor(3))
        assertEquals(0, stage.process(first, out1))
        val second = ByteBuffer.wrap(bytes, 3, 5)
        val out2 = ByteBuffer.allocate(stage.outputCapacityFor(5))
        assertEquals(8, stage.process(second, out2))
        // A stray trailing byte at end of stream is ignored (no invented sample).
        val stray = ByteBuffer.wrap(byteArrayOf(9, 0, 9))
        val out3 = ByteBuffer.allocate(stage.outputCapacityFor(3))
        assertTrue(stage.process(stray, out3) >= 0)
        assertEquals(0, stage.flush(ByteBuffer.allocate(64)))
    }

    @Test fun unsupportedFormatsAreRejected() {
        var threw = false
        try { PcmDspStage(EngineCore(48000), SmartEngine(48000)).configure(48000, 6, false) } catch (_: IllegalArgumentException) { threw = true }
        assertTrue(threw)
        threw = false
        try { PcmDspStage(EngineCore(48000), SmartEngine(48000)).configure(1000, 2, false) } catch (_: IllegalArgumentException) { threw = true }
        assertTrue(threw)
    }
}
