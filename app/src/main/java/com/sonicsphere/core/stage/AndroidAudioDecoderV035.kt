package com.sonicsphere.core.stage

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min

/**
 * v0.35 — Android-native multi-format decoder for the common pre-analysis chain.
 *
 * Uses ONLY the Android platform (MediaExtractor + MediaCodec, API 29+): no FFmpeg, no native
 * library, zero APK size increase. Supported:
 *  - WAV PCM 16/24/32-bit and IEEE float 32-bit, mono/stereo, 8–192 kHz (streaming WAV reader);
 *  - MP3 (MPEG Layer III, CBR and VBR): MediaExtractor reads frames/ID3 and MediaCodec
 *    `audio/mpeg` decodes to PCM; positions come from the decoded sample count, never from an
 *    average bitrate;
 *  - M4A / MP4 with AAC-LC (`audio/mp4a-latm`): MediaExtractor parses the MP4 container and
 *    MediaCodec decodes AAC; encoder delay / padding are read from the track format when the
 *    extractor exposes `encoder-delay` / `encoder-padding`, and the decoded PCM is trimmed to the
 *    container duration.
 *  - Any other audio codec inside an MP4/M4A (ALAC `audio/alac`, Opus, AC-3, …) is rejected with
 *    a clear [UnsupportedAudioCodecV035] naming the codec.
 *
 * IMPORTANT: this platform path compiles against the Android SDK but cannot be executed in JVM
 * unit tests (MediaCodec/MediaExtractor are device services). See docs/MULTIFORMAT_PREANALYSIS_V035.md
 * and docs/LIMITS_V035.md: it was NOT run on a Pixel 6a. The format-independent analysis chain
 * (streaming PCM → timeline → Spatial Score) is executed in JVM tests with real WAV/MP3/M4A files.
 */
object AndroidAudioSourceV035 {
    @Volatile var lastOpenError: String = ""
    private set
    fun noteError(msg: String) { lastOpenError = msg }
    fun lastError(): String = lastOpenError

    fun isWav(name: String?, mime: String?): Boolean {
        val n = name?.lowercase() ?: ""
        val m = mime?.lowercase() ?: ""
        return n.endsWith(".wav") || n.endsWith(".wave") || m == "audio/x-wav" || m == "audio/wav" || m == "audio/vnd.wave"
    }

    fun displayName(context: Context, uri: Uri): String {
        if (uri.scheme == "file") return File(uri.path ?: "").name
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            } ?: uri.lastPathSegment ?: "audio"
        } catch (e: Exception) {
            uri.lastPathSegment ?: "audio"
        }
    }

    fun sizeOf(context: Context, uri: Uri): Long {
        if (uri.scheme == "file") return File(uri.path ?: "").length()
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else -1L
            } ?: -1L
        } catch (e: Exception) {
            -1L
        }
    }

    /**
     * Fingerprint of the content: for a regular file, size + first 128 KiB + last 128 KiB;
     * for a content URI, size + SHA-256 of the first 128 KiB. Used to invalidate the cache when
     * the file changes. Never throws (returns a stable fallback on I/O errors).
     */
    fun fingerprint(context: Context, uri: Uri, trackKey: String): String {
        try {
            if (uri.scheme == "file") {
                val f = File(uri.path ?: "")
                if (f.isFile) return AudioFingerprintV035.ofFile(f)
            }
        } catch (e: Exception) {
            // fall through to streaming prefix
        }
        val size = sizeOf(context, uri)
        return try {
            context.contentResolver.openInputStream(uri)?.use { ins ->
                val buf = ByteArray(AudioFingerprintV035.PREFIX_BYTES)
                var got = 0
                while (got < buf.size) {
                    val k = ins.read(buf, got, buf.size - got)
                    if (k <= 0) break
                    got += k
                }
                AudioFingerprintV035.ofPrefix(buf.copyOf(got), size, trackKey)
            } ?: AudioFingerprintV035.ofPrefix(ByteArray(0), size, trackKey)
        } catch (e: Exception) {
            AudioFingerprintV035.ofPrefix(ByteArray(0), size, trackKey)
        }
    }

    /**
     * Opens the right [PcmSourceV035] for [uri]: WAV goes through the streaming WAV reader (PCM
     * 16/24/32-bit + float), MP3 and M4A through MediaExtractor + MediaCodec. Throws
     * [UnsupportedAudioCodecV035] with the codec name when the container/codec is not supported.
     */
    fun open(context: Context, uri: Uri, trackKey: String): PcmSourceV035 {
        val name = displayName(context, uri)
        if (isWav(name, context.contentResolver.getType(uri))) {
            val stream = when (uri.scheme) {
                "file" -> FileInputStream(File(uri.path ?: ""))
                else -> context.contentResolver.openInputStream(uri)
            } ?: throw UnsupportedAudioCodecV035("flux WAV illisible", "WAV")
            return WavPcmSourceV035(stream)
        }
        return AndroidMediaPcmSourceV035(context, uri, name)
    }
}

/**
 * MediaExtractor + MediaCodec PCM decoder. Decoder delay / padding are applied when exposed by
 * the extractor; output is normalised stereo float PCM (mono duplicated, >2 channels: first two
 * channels are used for L/R). No level normalisation. Audio thread must NEVER use this class.
 */
class AndroidMediaPcmSourceV035(private val context: Context, private val uri: Uri, private val displayName: String) : PcmSourceV035 {
    private var extractor: MediaExtractor? = null
    private var codec: MediaCodec? = null
    private var opened = false
    private var released = false
    private var mime: String = ""
    private var infoV: AudioSourceInfoV035 = AudioSourceInfoV035("?", "?", 48000, 2)

    private val queueCap = 131072
    private val qL = FloatArray(queueCap); private val qR = FloatArray(queueCap)
    private var qHead = 0; private var qTail = 0
    private var inEos = false
    private var outEos = false
    private var codecEos = false
    private var outSampleRate = 48000
    private var outChannels = 2
    private var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT
    private var skipRemaining = 0L
    private var targetFrames = -1L
    private var emitted = 0L
    private var formatChanged = false
    private val outInfo = MediaCodec.BufferInfo()

    override fun open() {
        if (opened) return
        val ex = MediaExtractor()
        extractor = ex
        try {
            ex.setDataSource(context, uri, null)
        } catch (e: Exception) {
            AndroidAudioSourceV035.noteError("extracteur indisponible (${e.javaClass.simpleName})")
            throw UnsupportedAudioCodecV035("conteneur illisible (${e.javaClass.simpleName})", displayName, e)
        }
        var trackIndex = -1
        var fmt: MediaFormat? = null
        for (i in 0 until ex.trackCount) {
            val f = ex.getTrackFormat(i)
            val m = f.getString(MediaFormat.KEY_MIME) ?: continue
            if (m.startsWith("audio/")) {
                val acceptable = m == "audio/mpeg" || m == "audio/mp4a-latm"
                if (acceptable) { trackIndex = i; fmt = f; mime = m; break }
                // Keep the first audio mime so the error names the real unsupported codec (ALAC, …).
                if (trackIndex < 0) { trackIndex = i; fmt = f; mime = m }
            }
        }
        if (fmt == null || trackIndex < 0) {
            AndroidAudioSourceV035.noteError("aucune piste audio")
            throw UnsupportedAudioCodecV035("aucune piste audio", displayName)
        }
        if (mime != "audio/mpeg" && mime != "audio/mp4a-latm") {
            ex.release(); extractor = null
            val label = when (mime) {
                "audio/alac" -> "audio/alac (ALAC)"
                "audio/opus" -> "audio/opus (Opus)"
                "audio/ac3", "audio/eac3" -> "$mime (Dolby AC-3/E-AC-3)"
                else -> mime
            }
            AndroidAudioSourceV035.noteError("codec non pris en charge : $label")
            throw UnsupportedAudioCodecV035(label, displayName)
        }
        val sr = runCatching { fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE) }.getOrDefault(48000)
        val ch = runCatching { fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT) }.getOrDefault(2)
        val durUs = if (fmt.containsKey(MediaFormat.KEY_DURATION)) runCatching { fmt.getLong(MediaFormat.KEY_DURATION) }.getOrDefault(0L) else 0L
        val bitrate = if (fmt.containsKey(MediaFormat.KEY_BIT_RATE)) runCatching { fmt.getInteger(MediaFormat.KEY_BIT_RATE) }.getOrDefault(0) else 0
        // Android extractors expose gapless metadata under these keys when the container has it.
        val encDelay = if (fmt.containsKey("encoder-delay")) runCatching { fmt.getInteger("encoder-delay") }.getOrDefault(0) else 0
        val encPadding = if (fmt.containsKey("encoder-padding")) runCatching { fmt.getInteger("encoder-padding") }.getOrDefault(0) else 0
        var title = ""; var artist = ""; var hasMeta = false
        try {
            val mmr = MediaMetadataRetriever()
            mmr.setDataSource(context, uri)
            title = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE) ?: ""
            artist = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST) ?: ""
            hasMeta = title.isNotEmpty() || artist.isNotEmpty()
            mmr.release()
        } catch (e: Exception) {
            // metadata is optional; decoding continues without it
        }
        val formatLabel = if (mime == "audio/mpeg") "MP3" else "M4A"
        val codecLabel = when (mime) {
            "audio/mpeg" -> "MPEG Layer III (MediaCodec)"
            "audio/mp4a-latm" -> "AAC (MediaCodec)"
            else -> mime
        }
        outSampleRate = sr
        outChannels = if (ch < 1) 2 else ch
        skipRemaining = encDelay.toLong().coerceAtLeast(0L)
        // For AAC the MP4 duration is authoritative and excludes priming/padding: decode at most
        // that many frames after removing the encoder delay. For MP3 (CBR/VBR), positions and
        // duration come from the real decoded sample count (never from an average bitrate).
        targetFrames = if (mime == "audio/mp4a-latm" && durUs > 0L) durUs * sr / 1_000_000L else -1L
        infoV = AudioSourceInfoV035(
            format = formatLabel, codec = codecLabel, sampleRate = sr, channels = ch.coerceAtLeast(1),
            durationMs = durUs / 1000L, bitrateKbps = bitrate / 1000, encoderDelayFrames = encDelay,
            encoderPaddingFrames = encPadding, hasMetadata = hasMeta, title = title, artist = artist,
        )
        try {
            val c = MediaCodec.createDecoderByType(mime)
            c.configure(fmt, null, null, 0)
            c.start()
            codec = c
            ex.selectTrack(trackIndex)
        } catch (e: Exception) {
            AndroidAudioSourceV035.noteError("décodeur $mime indisponible (${e.javaClass.simpleName})")
            runCatching { ex.release() }
            extractor = null
            throw UnsupportedAudioCodecV035("$mime (décodeur indisponible)", displayName, e)
        }
        opened = true
    }

    override fun info(): AudioSourceInfoV035 = infoV

    private fun updateOutputFormat(f: MediaFormat) {
        outSampleRate = runCatching { f.getInteger(MediaFormat.KEY_SAMPLE_RATE) }.getOrDefault(outSampleRate)
        outChannels = runCatching { f.getInteger(MediaFormat.KEY_CHANNEL_COUNT) }.getOrDefault(outChannels).coerceAtLeast(1)
        pcmEncoding = if (f.containsKey(MediaFormat.KEY_PCM_ENCODING)) runCatching { f.getInteger(MediaFormat.KEY_PCM_ENCODING) }.getOrDefault(AudioFormat.ENCODING_PCM_16BIT) else AudioFormat.ENCODING_PCM_16BIT
        infoV = infoV.copy(sampleRate = outSampleRate, channels = outChannels)
    }

    /** Converts one decoded output buffer into the float stereo queue. Returns true if frames were queued. */
    private fun convert(buf: ByteBuffer, offset: Int, size: Int): Boolean {
        if (size <= 0) return false
        val bb = buf.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        bb.position(offset)
        val ch = outChannels
        val bytesPerSample = when (pcmEncoding) {
            AudioFormat.ENCODING_PCM_8BIT -> 1
            AudioFormat.ENCODING_PCM_16BIT -> 2
            AudioFormat.ENCODING_PCM_FLOAT -> 4
            21 -> 3 // ENCODING_PCM_24BIT_PACKED (API 31)
            22 -> 4 // ENCODING_PCM_32BIT (API 31)
            else -> 2
        }
        val frameBytes = bytesPerSample * ch
        if (frameBytes <= 0) return false
        var frames = size / frameBytes
        if (frames <= 0) return false
        // Keep capacity for the whole output buffer.
        if (qHead > 0 && qTail + frames > queueCap) {
            val rem = qTail - qHead
            System.arraycopy(qL, qHead, qL, 0, rem); System.arraycopy(qR, qHead, qR, 0, rem)
            qHead = 0; qTail = rem
        }
        if (qTail + frames > queueCap) frames = queueCap - qTail
        var written = 0
        for (f in 0 until frames) {
            val base = bb.position() + f * frameBytes
            fun sampleAt(c: Int): Float {
                val p = base + c * bytesPerSample
                return when (pcmEncoding) {
                    AudioFormat.ENCODING_PCM_FLOAT -> bb.getFloat(p)
                    AudioFormat.ENCODING_PCM_8BIT -> ((bb.get(p).toInt() and 0xFF) - 128) / 128f
                    21 -> {
                        val v = (bb.get(p).toInt() and 0xFF) or ((bb.get(p + 1).toInt() and 0xFF) shl 8) or (bb.get(p + 2).toInt() shl 16)
                        v / 8388608f
                    }
                    22 -> bb.getInt(p) / 2147483648f
                    else -> bb.getShort(p) / 32768f
                }
            }
            var l = sampleAt(0)
            var r = if (ch >= 2) sampleAt(1) else l
            if (!l.isFinite()) l = 0f
            if (!r.isFinite()) r = 0f
            if (skipRemaining > 0L) { skipRemaining--; continue }
            if (targetFrames >= 0L && emitted >= targetFrames) { codecEos = true; break }
            qL[qTail] = l; qR[qTail] = r; qTail++; emitted++; written++
        }
        return written > 0
    }

    /** Pumps the decoder until some frames are queued or EOS. Blocking (background thread only). */
    private fun pump() {
        val c = codec ?: return
        val ex = extractor ?: return
        if (outEos) return
        var guard = 0
        while (qHead >= qTail && !outEos && guard++ < 64) {
            if (!inEos && !codecEos) {
                val inIdx = c.dequeueInputBuffer(10_000L)
                if (inIdx >= 0) {
                    val ib = c.getInputBuffer(inIdx)
                    if (ib == null) {
                        c.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inEos = true
                    } else {
                        ib.clear()
                        val sz = if (codecEos) -1 else ex.readSampleData(ib, 0)
                        if (sz < 0) {
                            c.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inEos = true
                        } else {
                            c.queueInputBuffer(inIdx, 0, sz, ex.sampleTime, 0)
                            ex.advance()
                        }
                    }
                }
            }
            val oi = c.dequeueOutputBuffer(outInfo, 10_000L)
            when {
                oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> updateOutputFormat(c.outputFormat)
                oi == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (inEos && codecEos) { outEos = true }
                }
                oi >= 0 -> {
                    val ob = c.getOutputBuffer(oi)
                    if (ob != null && outInfo.size > 0 && !codecEos) convert(ob, outInfo.offset, outInfo.size)
                    c.releaseOutputBuffer(oi, false)
                    if ((outInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outEos = true
                    }
                    if (codecEos && qTail == qHead) outEos = true
                }
            }
        }
    }

    override fun read(l: FloatArray, r: FloatArray, offset: Int, maxFrames: Int): Int {
        if (released) return 0
        if (!opened) open()
        if (outEos && qHead >= qTail) return 0
        while (qHead >= qTail && !outEos) pump()
        val avail = qTail - qHead
        if (avail <= 0) return 0
        val n = min(maxFrames, avail)
        System.arraycopy(qL, qHead, l, offset, n)
        System.arraycopy(qR, qHead, r, offset, n)
        qHead += n
        if (qHead == qTail) { qHead = 0; qTail = 0 }
        return n
    }

    override fun close() {
        if (released) return
        released = true
        runCatching { codec?.stop() }
        runCatching { codec?.release() }
        runCatching { extractor?.release() }
        codec = null; extractor = null
    }
}
