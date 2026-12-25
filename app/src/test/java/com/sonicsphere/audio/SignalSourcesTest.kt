package com.sonicsphere.audio

import com.sonicsphere.core.engine.EffectType
import com.sonicsphere.core.engine.EngineCore
import com.sonicsphere.core.modes.ModeId
import com.sonicsphere.core.modes.Modes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * JVM tests for the internal audio sources (pure Kotlin, no Android imports):
 * demo synth, test tone, WAV parser, resampler and WAV source. They also run a
 * full source -> EngineCore integration without any Android dependency.
 */
class SignalSourcesTest {

    private val sampleRate = 48000

    // ------------------------------------------------------------------ helpers

    private fun pcm16Wav(
        sampleRate: Int,
        channels: Int,
        frames: Int,
        bitsPerSample: Int = 16,
        float: Boolean = false,
        fill: (frame: Int, channel: Int) -> Float,
    ): ByteArray {
        val bytesPerSample = bitsPerSample / 8
        val dataSize = frames * channels * bytesPerSample
        val out = ByteArrayOutputStream()
        fun ascii(s: String) = out.write(s.toByteArray(Charsets.US_ASCII))
        fun le32(v: Int) { out.write(v and 0xFF); out.write((v shr 8) and 0xFF); out.write((v shr 16) and 0xFF); out.write((v shr 24) and 0xFF) }
        fun le16(v: Int) { out.write(v and 0xFF); out.write((v shr 8) and 0xFF) }
        ascii("RIFF"); le32(36 + dataSize); ascii("WAVE")
        ascii("fmt "); le32(16)
        le16(if (float) 3 else 1); le16(channels); le32(sampleRate)
        le32(sampleRate * channels * bytesPerSample); le16(channels * bytesPerSample); le16(bitsPerSample)
        ascii("data"); le32(dataSize)
        val buf = ByteArray(bytesPerSample)
        for (f in 0 until frames) {
            for (c in 0 until channels) {
                val v = fill(f, c).coerceIn(-1f, 1f)
                when {
                    float -> {
                        val bits = java.lang.Float.floatToIntBits(v)
                        buf[0] = (bits and 0xFF).toByte(); buf[1] = ((bits shr 8) and 0xFF).toByte()
                        buf[2] = ((bits shr 16) and 0xFF).toByte(); buf[3] = ((bits shr 24) and 0xFF).toByte()
                    }
                    bitsPerSample == 8 -> buf[0] = ((v * 127f + 128f).toInt() and 0xFF).toByte()
                    bitsPerSample == 16 -> {
                        val s = (v * 32767f).toInt()
                        buf[0] = (s and 0xFF).toByte(); buf[1] = ((s shr 8) and 0xFF).toByte()
                    }
                    bitsPerSample == 24 -> {
                        val s = (v * 8388607f).toInt()
                        buf[0] = (s and 0xFF).toByte(); buf[1] = ((s shr 8) and 0xFF).toByte(); buf[2] = ((s shr 16) and 0xFF).toByte()
                    }
                    bitsPerSample == 32 -> {
                        val s = (v.toDouble() * 2147483647.0).toLong().toInt()
                        buf[0] = (s and 0xFF).toByte(); buf[1] = ((s shr 8) and 0xFF).toByte()
                        buf[2] = ((s shr 16) and 0xFF).toByte(); buf[3] = ((s shr 24) and 0xFF).toByte()
                    }
                }
                out.write(buf, 0, bytesPerSample)
            }
        }
        return out.toByteArray()
    }

    private fun readAll(source: SignalSource, seconds: Double): Pair<FloatArray, FloatArray> {
        val total = (seconds * sampleRate).toInt()
        val l = FloatArray(total)
        val r = FloatArray(total)
        val bl = FloatArray(256)
        val br = FloatArray(256)
        var off = 0
        while (off < total) {
            val n = minOf(256, total - off)
            source.read(bl, br, n)
            System.arraycopy(bl, 0, l, off, n)
            System.arraycopy(br, 0, r, off, n)
            off += n
        }
        return l to r
    }

    // ------------------------------------------------------------------ demo synth

    @Test
    fun demoSynthIsDeterministicFiniteStereoAndBounded() {
        val a = DemoSynthSource(sampleRate)
        val b = DemoSynthSource(sampleRate)
        val (al, ar) = readAll(a, 6.0)
        val (bl, br) = readAll(b, 6.0)
        var peak = 0f
        var lrDiff = 0.0
        var energy = 0.0
        for (i in al.indices) {
            assertTrue("sample $i must be finite", al[i].isFinite() && ar[i].isFinite())
            assertEquals("deterministic left at $i", al[i], bl[i], 0f)
            assertEquals("deterministic right at $i", ar[i], br[i], 0f)
            peak = max(peak, max(abs(al[i]), abs(ar[i])))
            lrDiff += abs(al[i] - ar[i]).toDouble()
            energy += al[i].toDouble() * al[i] + ar[i].toDouble() * ar[i]
        }
        assertTrue("demo synth must produce audible signal (peak=$peak)", peak > 0.15f)
        assertTrue("demo synth must stay below full scale (peak=$peak)", peak <= 0.80f)
        assertTrue("demo synth must not be silent", sqrt(energy / (2 * al.size)) > 0.02)
        assertTrue("demo synth must be stereo (L/R difference)", lrDiff / al.size > 1e-4)
    }

    @Test
    fun demoSynthResetRewindsTheLoop() {
        val s = DemoSynthSource(sampleRate)
        val (first, firstR) = readAll(s, 1.0)
        s.reset()
        val l = FloatArray(512)
        val r = FloatArray(512)
        s.read(l, r, 512)
        for (i in 0 until 512) {
            assertEquals("reset must rewind left at $i", first[i], l[i], 0f)
            assertEquals("reset must rewind right at $i", firstR[i], r[i], 0f)
        }
    }

    // ------------------------------------------------------------------ test tone

    @Test
    fun testToneProducesSineAtRequestedFrequency() {
        val s = TestToneSource(sampleRate, 440f)
        val (l, r) = readAll(s, 0.5)
        var sumSq = 0.0
        for (i in 0 until 24000) {
            assertEquals("tone is identical on both channels", l[i], r[i], 1e-6f)
            sumSq += l[i].toDouble() * l[i]
        }
        val rms = sqrt(sumSq / 24000)
        assertEquals("sine amplitude 0.35 -> RMS 0.2475", 0.35 / sqrt(2.0), rms, 0.01)
        // Zero crossings over 0.5 s should match 2 * 440 * 0.5 = 440.
        var crossings = 0
        for (i in 1 until 24000) if ((l[i - 1] < 0f) != (l[i] < 0f)) crossings++
        assertEquals("440 Hz -> ~440 zero crossings in 0.5 s", 440.0, crossings.toDouble(), 3.0)
    }

    // ------------------------------------------------------------------ WAV parser

    @Test
    fun wavLoaderParsesPcm16Stereo() {
        val frames = 200
        val bytes = pcm16Wav(sampleRate, 2, frames) { f, c ->
            if (c == 0) 0.5f * sin(2.0 * PI * 440.0 * f / sampleRate).toFloat() else 0.25f * sin(2.0 * PI * 880.0 * f / sampleRate).toFloat()
        }
        val data = WavLoader.load(bytes)
        assertNotNull(data)
        data!!
        assertEquals(sampleRate, data.sampleRate)
        assertEquals(2, data.channels)
        assertEquals(frames, data.frames)
        assertEquals(frames.toFloat() / sampleRate, data.durationSec, 1e-6f)
        var maxErrL = 0f
        var maxErrR = 0f
        for (f in 0 until frames) {
            val expL = 0.5f * sin(2.0 * PI * 440.0 * f / sampleRate).toFloat()
            val expR = 0.25f * sin(2.0 * PI * 880.0 * f / sampleRate).toFloat()
            maxErrL = max(maxErrL, abs(data.left[f] - expL))
            maxErrR = max(maxErrR, abs(data.right[f] - expR))
        }
        assertTrue("left PCM16 error $maxErrL", maxErrL < 1e-3f)
        assertTrue("right PCM16 error $maxErrR", maxErrR < 1e-3f)
    }

    @Test
    fun wavLoaderHandlesMono24BitFloatAndRejectsGarbage() {
        // Mono PCM 24 bits: right channel duplicates left.
        val mono = pcm16Wav(sampleRate, 1, 100, bitsPerSample = 24) { f, _ -> 0.5f * sin(2.0 * PI * 100.0 * f / sampleRate).toFloat() }
        val dm = WavLoader.load(mono)
        assertNotNull(dm)
        dm!!
        assertEquals(1, dm.channels)
        assertEquals(100, dm.frames)
        assertTrue("mono duplicated into right", dm.left.contentEquals(dm.right))
        val expected80 = 0.5f * sin(2.0 * PI * 100.0 * 80 / sampleRate).toFloat()
        assertEquals("24-bit sample decoded", expected80, dm.left[80], 2e-3f)
        assertTrue(abs(dm.left[80]) > 0.35f)

        // Float 32 stereo.
        val fl = pcm16Wav(sampleRate, 2, 64, bitsPerSample = 32, float = true) { f, c -> if (c == 0) 0.3f else -0.2f }
        val df = WavLoader.load(fl)
        assertNotNull(df)
        df!!
        assertEquals(64, df.frames)
        assertEquals(0.3f, df.left[10], 1e-5f)
        assertEquals(-0.2f, df.right[10], 1e-5f)

        // Garbage and truncated payloads are rejected, never crash.
        assertNull(WavLoader.load(ByteArray(0)))
        assertNull(WavLoader.load("not a wav file".toByteArray()))
        assertNull(WavLoader.load(ByteArray(100) { 0x7F }))
        // Truncated data chunk: lenient load of the complete frames that remain (360 bytes = 90 stereo frames).
        val valid = pcm16Wav(sampleRate, 2, 100) { _, _ -> 0.1f }
        val truncated = WavLoader.load(valid.copyOf(valid.size - 40))
        assertNotNull(truncated)
        assertEquals(90, truncated!!.frames)
        assertEquals(0.1f, truncated.left[10], 2e-3f)
        // A data chunk too short for even one frame is rejected.
        assertNull(WavLoader.load(valid.copyOf(44 + 2)))
        // maxFrames cap (used by the Android loader to bound memory).
        assertNull(WavLoader.load(valid, 50))
        assertNotNull(WavLoader.load(valid, 100))
    }

    @Test
    fun wavResamplePreservesDurationAndBounds() {
        val frames = 2400
        val source = WavData(24000, 2, FloatArray(frames) { 0.4f * sin(2.0 * PI * 440.0 * it / 24000.0).toFloat() }, FloatArray(frames) { 0.2f })
        val up = WavLoader.resample(source, 48000)
        assertEquals(48000, up.sampleRate)
        assertEquals(frames * 2, up.frames)
        assertEquals(source.durationSec, up.durationSec, 1e-3f)
        assertTrue(up.left.all { it.isFinite() && abs(it) <= 1f })

        val downSource = WavData(96000, 2, FloatArray(9600) { 0.5f * sin(2.0 * PI * 1000.0 * it / 96000.0).toFloat() }, FloatArray(9600) { 0f })
        val down = WavLoader.resample(downSource, 48000)
        assertEquals(4800, down.frames)
        assertEquals(0.1f, down.durationSec, 1e-3f)
        assertTrue(down.left.all { it.isFinite() && abs(it) <= 1f })

        // Same rate returns an equivalent copy.
        val same = WavLoader.resample(source, 24000)
        assertEquals(source.frames, same.frames)
        assertEquals(source.left[100], same.left[100], 0f)
    }

    @Test
    fun wavSourcePlaysLoopsOrStopsCleanlyAndResets() {
        val frames = 480
        val left = FloatArray(frames) { 0.1f + it / 10000f }
        val right = FloatArray(frames) { -0.1f }
        val data = WavData(48000, 2, left, right)

        val loop = WavSource(data, loop = true)
        val l = FloatArray(256)
        val r = FloatArray(256)
        loop.read(l, r, 256)
        assertEquals(left[0], l[0], 0f)
        loop.read(l, r, 256) // frames 256..479 then wraps to 0..31
        assertEquals(left[256], l[0], 0f)
        assertEquals("loop wraps to the first sample", left[0], l[224], 0f)
        loop.read(l, r, 256)
        assertEquals("playback continues after the wrap", left[32], l[0], 0f)
        loop.reset()
        loop.read(l, r, 16)
        assertEquals(left[0], l[0], 0f)

        val once = WavSource(data, loop = false)
        var total = 0
        var silent = 0
        repeat(4) {
            once.read(l, r, 256)
            for (i in 0 until 256) {
                if (abs(l[i]) < 1e-9f && abs(r[i]) < 1e-9f) silent++
            }
            total += 256
        }
        assertTrue("non-looping source fills silence after the end", silent > 500)
    }

    // ------------------------------------------------------------------ integration

    @Test
    fun demoSourceThroughOrbit8DEngineStaysFiniteAndBounded() {
        val source = DemoSynthSource(sampleRate)
        val engine = EngineCore(sampleRate)
        engine.setParams(Modes.paramsFor(ModeId.ORBIT_8D, 1f))
        val inL = FloatArray(256); val inR = FloatArray(256)
        val outL = FloatArray(256); val outR = FloatArray(256)
        var peak = 0f
        var diff = 0.0
        var maxLrDiff = 0f
        val blocks = 3 * sampleRate / 256
        for (b in 0 until blocks) {
            source.read(inL, inR, 256)
            engine.render(inL, inR, outL, outR, 256)
            for (i in 0 until 256) {
                assertTrue("finite output", outL[i].isFinite() && outR[i].isFinite())
                peak = max(peak, max(abs(outL[i]), abs(outR[i])))
                diff += abs(outL[i] - inL[i]).toDouble()
                maxLrDiff = max(maxLrDiff, abs(outL[i] - outR[i]))
            }
        }
        assertTrue("limiter ceiling respected (peak=$peak)", peak <= 0.98f)
        assertTrue("8D orbit processes the signal", diff / (blocks * 256) > 0.01)
        assertTrue("8D orbit produces stereo movement", maxLrDiff > 0.05f)
        assertTrue("telemetry counted blocks", engine.telemetry.blocks == blocks.toLong())
    }

    @Test
    fun demoSynthPeakEnvelopeStaysSafeWithEverySpatialMode() {
        // Quick sanity pass over the central spatial modes with the real demo source.
        for (mode in listOf(ModeId.SPATIAL_3D, ModeId.MOTION_4D, ModeId.ORBIT_8D, ModeId.MULTILAYER_16D, ModeId.IMMERSIVE_360, ModeId.AMBISONICS)) {
            val engine = EngineCore(sampleRate)
            engine.setParams(Modes.paramsFor(mode, 1f))
            val source = DemoSynthSource(sampleRate)
            val inL = FloatArray(512); val inR = FloatArray(512)
            val outL = FloatArray(512); val outR = FloatArray(512)
            repeat(48) {
                source.read(inL, inR, 512)
                engine.render(inL, inR, outL, outR, 512)
                for (i in 0 until 512) {
                    assertTrue("$mode finite", outL[i].isFinite() && outR[i].isFinite())
                    assertTrue("$mode bounded", abs(outL[i]) <= 0.98f && abs(outR[i]) <= 0.98f)
                }
            }
        }
    }
}
