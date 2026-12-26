package com.sonicsphere.core.music

import com.sonicsphere.audio.WavLoader
import com.sonicsphere.core.dsp.Fft
import com.sonicsphere.core.engine.EngineCore
import com.sonicsphere.core.engine.EngineParams
import com.sonicsphere.core.smart.SmartEngine
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Test-side helpers for the "real music" validation suite: loads the generated WAV tracks
 * (app/src/test/resources/music, see tools/gen_test_music.py), runs their real PCM through
 * PcmDspStage/EngineCore and measures the result.
 */
object RealMusicSupport {
    const val SR = 48000
    val TRACKS = listOf(
        "bass_heavy_48k.wav", "acoustic_44k.wav", "vocal_focus_48k_mono.wav", "electronic_48k.wav",
        "orchestral_44k.wav", "wide_stereo_48k.wav", "dynamic_48k.wav",
    )

    class Song(val name: String, val sampleRate: Int, val channels: Int, val pcm: ShortArray, val bytes: ByteArray) {
        val frames: Int get() = pcm.size / channels
        val seconds: Double get() = frames.toDouble() / sampleRate
    }

    class Spectrum(val power: FloatArray, val fftSize: Int) {
        val binHz: Double get() = SR.toDouble() / fftSize
    }

    fun q(v: Float): Short = (v.coerceIn(-1f, 1f) * 32768f).roundToInt().coerceIn(-32768, 32767).toShort()

    fun load(name: String): Song {
        val bytes = RealMusicSupport::class.java.classLoader!!.getResourceAsStream("music/$name")?.use { it.readBytes() }
            ?: error("missing test resource music/$name")
        val wav = WavLoader.load(bytes) ?: error("invalid WAV $name")
        val frames = wav.left.size
        val pcm = ShortArray(frames * wav.channels)
        for (i in 0 until frames) {
            pcm[i * wav.channels] = q(wav.left[i])
            if (wav.channels == 2) pcm[i * 2 + 1] = q(wav.right[i])
        }
        return Song(name, wav.sampleRate, wav.channels, pcm, bytes)
    }

    /** Runs the real pipeline (decoded PCM16 → PcmDspStage → EngineCore → PCM16 48 kHz stereo). */
    fun process(song: Song, params: EngineParams, smart: SmartEngine? = null, chunkFrames: Int = 512): ShortArray {
        val engine = EngineCore(SR)
        val sm = smart ?: SmartEngine(SR)
        val stage = PcmDspStage(engine, sm)
        stage.configure(song.sampleRate, song.channels, false)
        engine.setParams(params)
        // Apply the plan and settle the bypass crossfade before measuring (the player does this on its first blocks).
        val z = FloatArray(2048)
        engine.render(z, z, z, z, 2048)
        engine.reset()

        val fb = song.channels * 2
        val bytes = ByteArray(song.pcm.size * 2)
        for (i in song.pcm.indices) {
            val v = song.pcm[i].toInt()
            bytes[i * 2] = (v and 0xFF).toByte()
            bytes[i * 2 + 1] = ((v shr 8) and 0xFF).toByte()
        }
        val input = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var outSize = 0
        var out = ShortArray(song.frames * 2 + 8192)
        while (input.hasRemaining()) {
            val take = min(chunkFrames * fb, input.remaining())
            val tmp = ByteArray(take)
            input.get(tmp)
            val inBuf = ByteBuffer.wrap(tmp).order(ByteOrder.LITTLE_ENDIAN)
            val outBuf = ByteBuffer.allocate(stage.outputCapacityFor(take)).order(ByteOrder.LITTLE_ENDIAN)
            val written = stage.process(inBuf, outBuf)
            require(inBuf.remaining() == 0) { "input not fully consumed" }
            if (outSize + written / 2 > out.size) out = out.copyOf(max(out.size * 2, outSize + written / 2 + 1024))
            outBuf.position(0)
            var k = 0
            while (k < written / 2) { out[outSize++] = outBuf.short; k++ }
        }
        val tail = ByteBuffer.allocate(PcmDspStage.MAX_OUT_PER_CALL * 4).order(ByteOrder.LITTLE_ENDIAN)
        val written = stage.flush(tail)
        if (outSize + written / 2 > out.size) out = out.copyOf(outSize + written / 2 + 16)
        tail.position(0)
        var k = 0
        while (k < written / 2) { out[outSize++] = tail.short; k++ }
        return out.copyOf(outSize)
    }

    fun songRmsDb(song: Song): Double {
        var sum = 0.0
        for (v in song.pcm) { val x = v / 32768.0; sum += x * x }
        return 20 * log10(max(sqrt(sum / max(1, song.pcm.size)), 1e-9))
    }

    fun songPeakDb(song: Song): Double {
        var peak = 0
        for (v in song.pcm) { val a = abs(v.toInt()); if (a > peak) peak = a }
        return 20 * log10(max(peak / 32768.0, 1e-9))
    }

    fun framesOf(pcm: ShortArray): Int = pcm.size / 2
    fun secondsOf(pcm: ShortArray): Double = framesOf(pcm).toDouble() / SR

    fun left(pcm: ShortArray): FloatArray = FloatArray(framesOf(pcm)) { pcm[it * 2] / 32768f }
    fun right(pcm: ShortArray): FloatArray = FloatArray(framesOf(pcm)) { pcm[it * 2 + 1] / 32768f }

    private fun range(pcm: ShortArray, fromSec: Double, toSec: Double): IntRange {
        val frames = framesOf(pcm)
        val a = (fromSec * SR).toInt().coerceIn(0, frames)
        val b = if (toSec < 0) frames else (toSec * SR).toInt().coerceIn(a, frames)
        return (a * 2) until (b * 2)
    }

    /** RMS of both channels in dBFS (0 dBFS = full-scale sine RMS would be -3.01). */
    fun rmsDb(pcm: ShortArray, fromSec: Double = 0.0, toSec: Double = -1.0): Double {
        val r = range(pcm, fromSec, toSec)
        var sum = 0.0
        var n = 0
        for (i in r) { val v = pcm[i] / 32768.0; sum += v * v; n++ }
        return 20 * log10(max(sqrt(sum / max(1, n)), 1e-9))
    }

    fun peakDb(pcm: ShortArray, fromSec: Double = 0.0, toSec: Double = -1.0): Double {
        val r = range(pcm, fromSec, toSec)
        var peak = 0
        for (i in r) { val a = abs(pcm[i].toInt()); if (a > peak) peak = a }
        return 20 * log10(max(peak / 32768.0, 1e-9))
    }

    fun clipped(pcm: ShortArray): Int {
        var n = 0
        for (v in pcm) if (v == Short.MAX_VALUE || v == Short.MIN_VALUE) n++
        return n
    }

    /** RMS of (a − b) relative to RMS of a, in dB (0 = identical, −20 = 10 % difference). Returns -999 if a or b is empty. */
    fun diffRelDb(a: ShortArray, b: ShortArray, fromSec: Double = 0.0): Double {
        val n = min(a.size, b.size)
        val from = ((fromSec * SR).toInt() * 2).coerceIn(0, n)
        var da = 0.0
        var db = 0.0
        var cnt = 0
        for (i in from until n) {
            val x = a[i] / 32768.0
            val d = (b[i] - a[i]) / 32768.0
            da += x * x; db += d * d; cnt++
        }
        if (cnt == 0 || da <= 0.0) return -999.0
        return 10 * log10(max(db / da, 1e-12))
    }

    /** Welch-style averaged power spectrum (sum of L and R power) between two times. */
    fun spectrum(pcm: ShortArray, fromSec: Double = 0.0, toSec: Double = -1.0, fftSize: Int = 4096): Spectrum {
        val total = framesOf(pcm)
        var a = (fromSec * SR).toInt().coerceIn(0, total)
        var b = if (toSec < 0) total else (toSec * SR).toInt().coerceIn(a, total)
        if (b - a < fftSize) { a = 0; b = total }
        val n = fftSize
        val hop = n / 2
        val win = Fft.hann(n)
        val fft = Fft(n)
        val re = FloatArray(n); val im = FloatArray(n)
        val p = FloatArray(n / 2 + 1); val acc = FloatArray(n / 2 + 1)
        val buf = FloatArray(n)
        var count = 0
        var off = a
        while (off + n <= b) {
            for (ch in 0..1) {
                for (i in 0 until n) buf[i] = pcm[(off + i) * 2 + ch] / 32768f
                fft.powerSpectrum(buf, win, re, im, p)
                for (k in 0 until p.size) acc[k] += p[k]
            }
            count++
            off += hop
        }
        if (count > 0) for (k in acc.indices) acc[k] /= count.toFloat()
        return Spectrum(acc, n)
    }

    /** RMS level of the [f1, f2) Hz band in dBFS (both channels summed), calibrated with the Hann window. */
    fun bandRmsDb(spec: Spectrum, f1: Double, f2: Double): Double {
        val lo = (f1 / spec.binHz).toInt().coerceIn(0, spec.power.size - 1)
        val hi = (f2 / spec.binHz).toInt().coerceIn(lo, spec.power.size - 1)
        var sum = 0.0
        for (k in lo..hi) sum += spec.power[k]
        val ms = 2.0 * sum / (spec.fftSize.toDouble() * spec.fftSize * 0.375)
        return 10 * log10(max(ms, 1e-20))
    }

    fun centroidHz(spec: Spectrum): Double {
        var num = 0.0
        var den = 0.0
        for (k in 1 until spec.power.size) {
            num += k * spec.binHz * spec.power[k]
            den += spec.power[k]
        }
        return if (den > 0) num / den else 0.0
    }

    fun correlation(pcm: ShortArray, fromSec: Double = 0.0, toSec: Double = -1.0): Double {
        val total = framesOf(pcm)
        val a = (fromSec * SR).toInt().coerceIn(0, total)
        val b = if (toSec < 0) total else (toSec * SR).toInt().coerceIn(a, total)
        var sl = 0.0; var sr = 0.0; var slr = 0.0
        for (i in a until b) {
            val l = pcm[i * 2] / 32768.0
            val r = pcm[i * 2 + 1] / 32768.0
            sl += l * l; sr += r * r; slr += l * r
        }
        return if (sl > 0 && sr > 0) slr / sqrt(sl * sr) else 0.0
    }

    /** Side/mid RMS ratio in dB over a time window. */
    fun sideMidDb(pcm: ShortArray, fromSec: Double = 0.0, toSec: Double = -1.0): Double {
        val total = framesOf(pcm)
        val a = (fromSec * SR).toInt().coerceIn(0, total)
        val b = if (toSec < 0) total else (toSec * SR).toInt().coerceIn(a, total)
        var sm = 0.0; var ss = 0.0
        for (i in a until b) {
            val l = pcm[i * 2] / 32768.0
            val r = pcm[i * 2 + 1] / 32768.0
            val m = (l + r) * 0.5
            val s = (l - r) * 0.5
            sm += m * m; ss += s * s
        }
        return 10 * log10(max(ss, 1e-15) / max(sm, 1e-15))
    }

    /** Spread (max − min) of the short-term L/R energy balance over a time window. 0 = static image. */
    fun balanceRange(pcm: ShortArray, fromSec: Double, toSec: Double, winSec: Double = 0.25): Double {
        val win = (winSec * SR).toInt()
        val start = (fromSec * SR).toInt()
        val end = if (toSec < 0) framesOf(pcm) else (toSec * SR).toInt().coerceAtMost(framesOf(pcm))
        var minBal = Double.MAX_VALUE
        var maxBal = -Double.MAX_VALUE
        var w = start
        while (w + win <= end) {
            var el = 0.0; var er = 0.0
            for (k in w until w + win) {
                val l = pcm[k * 2] / 32768.0; val r = pcm[k * 2 + 1] / 32768.0
                el += l * l; er += r * r
            }
            val bal = (er - el) / max(el + er, 1e-15)
            if (bal < minBal) minBal = bal
            if (bal > maxBal) maxBal = bal
            w += win
        }
        return if (maxBal < minBal) 0.0 else maxBal - minBal
    }

    fun fmt(v: Double): String = String.format(java.util.Locale.US, "%.2f", v)
    fun powDb(v: Double): Double = 20 * log10(max(v, 1e-12))
}
