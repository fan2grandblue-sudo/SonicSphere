package com.sonicsphere.core.stage

import net.sourceforge.jaad.aac.Decoder
import net.sourceforge.jaad.aac.SampleBuffer
import net.sourceforge.jaad.mp4.MP4Container
import net.sourceforge.jaad.mp4.api.AudioTrack
import net.sourceforge.jaad.mp4.api.Type
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min

/**
 * v0.35 — JVM-test-only PCM sources for the REAL fixture files (WAV / MP3 / M4A).
 *
 * These decoders exist ONLY in `src/test` so that the common analysis chain can be exercised on
 * real encoded files without an Android device:
 *  - MP3: JLayer 1.0.1.4 (LGPL, test scope only) — pure Java MPEG Layer III decoder, CBR and VBR;
 *  - M4A/MP4 AAC-LC: JAAD 0.8.7 (public domain, test scope only) — pure Java MP4/AAC decoder.
 *
 * The application APK does NOT contain JLayer/JAAD: on Android the same [PcmSourceV035] contract
 * is implemented by [AndroidMediaPcmSourceV035] (MediaExtractor + MediaCodec). Results measured here
 * validate the common analysis chain and the fixtures; they are NOT a measurement of the Android
 * MediaCodec path (not executed without a device).
 */
object JvmAudioSourcesV035 {
    fun fixture(name: String): File {
        val f = File("src/test/resources/v035", name)
        require(f.isFile) { "fixture manquante : ${f.absolutePath}" }
        return f
    }

    fun wav(file: File): PcmSourceV035 = WavPcmSourceV035(FileInputStream(file))

    fun source(file: File): PcmSourceV035 = when (file.extension.lowercase()) {
        "wav" -> wav(file)
        "mp3" -> JLayerMp3Source(file)
        "m4a", "mp4" -> JaadM4aSource(file)
        else -> throw UnsupportedAudioCodecV035("extension .${file.extension}", file.name)
    }
}

/** JLayer streaming MP3 → float stereo PCM. Positions come from decoded sample count (VBR safe). */
class JLayerMp3Source(private val file: File) : PcmSourceV035 {
    private var bitstream: javazoom.jl.decoder.Bitstream? = null
    private var decoder: javazoom.jl.decoder.Decoder? = null
    private var infoV = AudioSourceInfoV035("MP3", "MPEG Layer III (JLayer JVM)", 44100, 2)
    private var opened = false
    private var eof = false
    private var failed = false
    private val qL = FloatArray(32768); private val qR = FloatArray(32768)
    private var qHead = 0; private var qTail = 0
    private var framesDecoded = 0L
    private var firstHeader: javazoom.jl.decoder.Header? = null

    override fun open() {
        if (opened) return
        val bs = javazoom.jl.decoder.Bitstream(BufferedInputStream(FileInputStream(file)))
        val dec = javazoom.jl.decoder.Decoder()
        val h = try { bs.readFrame() } catch (e: Exception) { null }
        if (h == null) throw UnsupportedAudioCodecV035("MP3 illisible ou vide (aucune trame MPEG valide)", file.name)
        bitstream = bs; decoder = dec; firstHeader = h
        // Probe the first frame to obtain the real output frequency / channel count.
        val sb = decodeHeader(h)
        val ch = sb.getChannelCount().coerceAtLeast(1)
        val sr = sb.getSampleFrequency()
        if (sr <= 0) throw UnsupportedAudioCodecV035("MP3 fréquence invalide", file.name)
        val codec = "MPEG Layer III (JLayer JVM)"
        infoV = AudioSourceInfoV035("MP3", codec, sr, ch, 0L, 0, hasMetadata = hasId3())
        opened = true
    }

    private fun hasId3(): Boolean = try {
        FileInputStream(file).use { ins ->
            val b = ByteArray(10)
            val n = ins.read(b)
            n == 10 && b[0] == 'I'.code.toByte() && b[1] == 'D'.code.toByte() && b[2] == '3'.code.toByte()
        }
    } catch (e: Exception) { false }

    private fun decodeHeader(h: javazoom.jl.decoder.Header): javazoom.jl.decoder.SampleBuffer {
        val dec = decoder ?: throw IllegalStateException("closed")
        val bs = bitstream ?: throw IllegalStateException("closed")
        val ob = dec.decodeFrame(h, bs)
        bs.closeFrame()
        return ob as? javazoom.jl.decoder.SampleBuffer
            ?: throw UnsupportedAudioCodecV035("MP3 trame non décodable", file.name)
    }

    private fun fill(): Boolean {
        if (eof || failed) return false
        val bs = bitstream ?: return false
        val dec = decoder ?: return false
        var guard = 0
        while (qHead >= qTail && !eof && guard++ < 8) {
            try {
                val h = firstHeader ?: bs.readFrame()
                if (h == null) { eof = true; break }
                val sb = if (firstHeader != null) {
                    // first frame was already probed: decode it now with the same decoder state
                    val fh = firstHeader!!; firstHeader = null
                    val ob = dec.decodeFrame(fh, bs); bs.closeFrame()
                    ob as javazoom.jl.decoder.SampleBuffer
                } else decodeHeader(h)
                val ch = sb.getChannelCount().coerceAtLeast(1)
                val len = sb.getBufferLength()
                val buf = sb.getBuffer() ?: continue
                val perCh = if (ch >= 2) min(len, buf.size / ch) else min(len, buf.size)
                if (perCh <= 0) continue
                if (qTail + perCh > qL.size) {
                    // compact queue
                    val rem = qTail - qHead
                    System.arraycopy(qL, qHead, qL, 0, rem); System.arraycopy(qR, qHead, qR, 0, rem)
                    qHead = 0; qTail = rem
                }
                val cap = min(perCh, qL.size - qTail)
                for (i in 0 until cap) {
                    val l = buf[i * ch] / 32768f
                    val r = if (ch >= 2) buf[i * ch + 1] / 32768f else l
                    qL[qTail + i] = l; qR[qTail + i] = r
                }
                qTail += cap
                framesDecoded += cap
            } catch (e: Exception) {
                if (framesDecoded == 0L) { failed = true; throw UnsupportedAudioCodecV035("MP3 corrompu (${e.javaClass.simpleName})", file.name, e) }
                eof = true
            }
        }
        return qTail > qHead
    }

    override fun info(): AudioSourceInfoV035 = infoV

    override fun read(l: FloatArray, r: FloatArray, offset: Int, maxFrames: Int): Int {
        if (!opened) open()
        while (qHead >= qTail && !eof) fill()
        val avail = qTail - qHead
        if (avail <= 0) return 0
        val n = min(maxFrames, avail)
        System.arraycopy(qL, qHead, l, offset, n); System.arraycopy(qR, qHead, r, offset, n)
        qHead += n
        if (qHead == qTail) { qHead = 0; qTail = 0 }
        return n
    }

    override fun close() {
        runCatching { bitstream?.close() }
        bitstream = null; decoder = null; opened = false
    }
}

/** JAAD streaming M4A/MP4 AAC-LC → float stereo PCM. Rejects non-AAC codecs with a clear codec name. */
class JaadM4aSource(private val file: File) : PcmSourceV035 {
    private var container: MP4Container? = null
    private var track: AudioTrack? = null
    private var decoder: Decoder? = null
    private var infoV = AudioSourceInfoV035("M4A", "AAC-LC (JAAD JVM)", 44100, 2)
    private var opened = false
    private var eof = false
    private var failed = false
    private var sampleRate = 44100
    private var channels = 2
    private val qL = FloatArray(32768); private val qR = FloatArray(32768)
    private var qHead = 0; private var qTail = 0
    private var framesDecoded = 0L

    override fun open() {
        if (opened) return
        val c = try { MP4Container(BufferedInputStream(FileInputStream(file))) } catch (e: Exception) {
            throw UnsupportedAudioCodecV035("M4A/MP4 illisible (${e.javaClass.simpleName})", file.name, e)
        }
        val movie = try { c.movie } catch (e: Exception) {
            throw UnsupportedAudioCodecV035("M4A/MP4 boîte moov illisible (${e.javaClass.simpleName})", file.name, e)
        } ?: throw UnsupportedAudioCodecV035("M4A/MP4 boîte moov absente ou illisible", file.name)
        val tracks = movie.getTracks(Type.AUDIO).filterIsInstance<AudioTrack>()
        if (tracks.isEmpty()) throw UnsupportedAudioCodecV035("aucune piste audio dans le conteneur M4A/MP4", file.name)
        val t = tracks[0]
        val codecName = try { t.codec?.toString() ?: "?" } catch (e: Exception) { "?" }
        if (codecName.contains("ALAC", ignoreCase = true) || !codecName.contains("AAC", ignoreCase = true)) {
            throw UnsupportedAudioCodecV035("M4A · codec $codecName non pris en charge par le décodeur AAC-LC", file.name)
        }
        val spec = t.decoderSpecificInfo
        if (spec == null || spec.isEmpty()) throw UnsupportedAudioCodecV035("M4A AAC sans DecoderSpecificInfo", file.name)
        val dec = try { Decoder(spec) } catch (e: Exception) {
            throw UnsupportedAudioCodecV035("M4A AAC profil non décodable (${e.javaClass.simpleName})", file.name, e)
        }
        container = c; track = t; decoder = dec
        sampleRate = t.sampleRate
        channels = t.channelCount.coerceAtLeast(1)
        val durMs = try { (movie.duration * 1000.0).toLong() } catch (e: Exception) { 0L }
        infoV = AudioSourceInfoV035(
            "M4A", "AAC-LC (JAAD JVM)", sampleRate, channels, durMs, 0,
            hasMetadata = runCatching { movie.containsMetaData() }.getOrDefault(false),
        )
        opened = true
    }

    private fun fill(): Boolean {
        if (eof || failed) return false
        val t = track ?: return false
        val dec = decoder ?: return false
        val sb = SampleBuffer()
        var guard = 0
        while (qHead >= qTail && !eof && guard++ < 8) {
            val frame = try { if (t.hasMoreFrames()) t.readNextFrame() else null } catch (e: Exception) {
                if (framesDecoded == 0L) { failed = true; throw UnsupportedAudioCodecV035("M4A AAC illisible (${e.javaClass.simpleName})", file.name, e) }
                eof = true; null
            }
            if (frame == null) { eof = true; break }
            try {
                sb.setBigEndian(false)
                dec.decodeFrame(frame.data, sb)
            } catch (e: Exception) {
                if (framesDecoded == 0L) { failed = true; throw UnsupportedAudioCodecV035("M4A AAC décodage impossible (${e.javaClass.simpleName})", file.name, e) }
                continue
            }
            val data = sb.data ?: continue
            val bps = if (sb.bitsPerSample > 0) sb.bitsPerSample else 16
            if (bps != 16) continue
            val ch = if (sb.channels > 0) sb.channels else channels
            val frameBytes = 2 * ch
            val n = data.size / frameBytes
            if (n <= 0) continue
            val order = if (sb.isBigEndian) ByteOrder.BIG_ENDIAN else ByteOrder.LITTLE_ENDIAN
            val bb = ByteBuffer.wrap(data).order(order)
            if (qTail + n > qL.size) {
                val rem = qTail - qHead
                System.arraycopy(qL, qHead, qL, 0, rem); System.arraycopy(qR, qHead, qR, 0, rem)
                qHead = 0; qTail = rem
            }
            val cap = min(n, qL.size - qTail)
            for (i in 0 until cap) {
                val base = i * frameBytes
                val l = bb.getShort(base) / 32768f
                val r = if (ch >= 2) bb.getShort(base + 2) / 32768f else l
                qL[qTail + i] = l; qR[qTail + i] = r
            }
            qTail += cap
            framesDecoded += cap
            if (cap < n) { // rare oversized AAC frame; keep the rest for next call
                val extraL = FloatArray(n - cap) { bb.getShort((cap + it) * frameBytes) / 32768f }
                val extraR = FloatArray(n - cap) { bb.getShort((cap + it) * frameBytes + 2) / 32768f }
                // queue capacity is large enough in practice (AAC frame = 1024 or 2048)
                if (qTail + extraL.size <= qL.size) {
                    System.arraycopy(extraL, 0, qL, qTail, extraL.size); System.arraycopy(extraR, 0, qR, qTail, extraR.size); qTail += extraL.size
                }
            }
        }
        return qTail > qHead
    }

    override fun info(): AudioSourceInfoV035 = infoV

    override fun read(l: FloatArray, r: FloatArray, offset: Int, maxFrames: Int): Int {
        if (!opened) open()
        while (qHead >= qTail && !eof) fill()
        val avail = qTail - qHead
        if (avail <= 0) return 0
        val n = min(maxFrames, avail)
        System.arraycopy(qL, qHead, l, offset, n); System.arraycopy(qR, qHead, r, offset, n)
        qHead += n
        if (qHead == qTail) { qHead = 0; qTail = 0 }
        return n
    }

    override fun close() {
        track = null; decoder = null; container = null; opened = false
    }
}
