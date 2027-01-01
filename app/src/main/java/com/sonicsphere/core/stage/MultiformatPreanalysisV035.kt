package com.sonicsphere.core.stage

import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.Locale
import kotlin.math.min

/**
 * v0.35 — one common pre-analysis chain for every supported format:
 *
 *   WAV / MP3 / M4A → [PcmSourceV035] (decoder) → normalised stereo float PCM blocks (original
 *   sample rate, NO level normalisation) → [PcmPreanalyzerV035.FrameCollectorV035] (streaming
 *   250 ms frames, no full-PCM load) → [PredictiveTimelineV035] + [SpatialScoreV030] → director.
 *
 * Decoders only have to deliver float stereo frames in [-1, 1] (PCM scaling, no gain change) and
 * describe their container; the analyzer never knows which container produced the PCM.
 */
data class AudioSourceInfoV035(
    /** Container / format family: WAV, MP3, M4A, PCM. */
    val format: String,
    /** Codec really decoded: PCM 16/24/32-bit, IEEE float, MPEG Layer III, AAC-LC, … */
    val codec: String,
    val sampleRate: Int,
    val channels: Int,
    /** Nominal duration before decoding (0 when unknown, e.g. VBR MP3 without header). */
    val durationMs: Long = 0L,
    val bitrateKbps: Int = 0,
    val encoderDelayFrames: Int = 0,
    val encoderPaddingFrames: Int = 0,
    val hasMetadata: Boolean = false,
    val title: String = "",
    val artist: String = "",
    /** Exact decoded PCM frame count after decoder-delay / padding handling (set by the pipeline). */
    val pcmFrames: Long = 0L,
) {
    fun codecLabel(): String = when {
        codec.startsWith("PCM") || codec.contains("IEEE") -> "$format · $codec"
        format == "MP3" -> "MP3 · $codec"
        format == "M4A" -> "M4A · $codec"
        else -> "$format · $codec"
    }
}

/** A decoded, normalised stereo float PCM block source. Implementations must not allocate per frame. */
interface PcmSourceV035 : Closeable {
    /** Opens the container/decoder. Must be called once before [read]. */
    fun open()
    /** Container/decoder description. Valid after [open]. */
    fun info(): AudioSourceInfoV035
    /**
     * Fills [l]/[r] starting at [offset] with up to [maxFrames] stereo frames. Returns the number
     * of frames written, 0 at end of stream. Mono sources duplicate the single channel on L/R.
     * Sample values are PCM in [-1, 1] without any loudness normalisation.
     */
    fun read(l: FloatArray, r: FloatArray, offset: Int, maxFrames: Int): Int
}

/** Unsupported or undecodable container/codec. The message always names the codec concerned. */
class UnsupportedAudioCodecV035(val codec: String, val format: String = "", cause: Throwable? = null) :
    Exception("Codec non pris en charge : ${if (format.isNotEmpty()) "$format / " else ""}$codec", cause)

class PreanalysisCancelledV035 : Exception("Pré-analyse annulée")

/** Result of a full background pre-analysis (format independent). */
data class PreanalysisResultV035(
    val timeline: PredictiveTimelineV035,
    val score: SpatialScoreV030,
    val info: AudioSourceInfoV035,
    val fingerprint: String,
    val cacheHit: Boolean,
    val analysisMs: Long,
    val decodedFrames: Long,
    val pcmDurationMs: Long,
) {
    val events: Int get() = timeline.events.size
    fun summary(): String =
        "${info.codecLabel()} · ${info.sampleRate} Hz · ${info.channels} ch · ${pcmDurationMs / 1000} s · " +
            "${timeline.events.size} événements, score ${score.events.size} · confiance %.2f".format(Locale.ROOT, score.confidence)
}

/** Streaming WAV PCM / IEEE-float reader adapted to the common [PcmSourceV035] interface. */
class WavPcmSourceV035(private val input: InputStream) : PcmSourceV035 {
    private val reader = WavStreamV030.Reader(input)
    private var opened = false
    private var infoV: AudioSourceInfoV035 = AudioSourceInfoV035("WAV", "PCM", 48000, 2)

    override fun open() {
        if (opened) return
        if (!reader.open()) throw UnsupportedAudioCodecV035("WAV PCM/float (en-tête RIFF/fmt invalide ou codec non PCM)", "WAV")
        val i = reader.info
        val codec = when {
            i.isFloat -> "IEEE float ${i.bitsPerSample}-bit"
            else -> "PCM ${i.bitsPerSample}-bit"
        }
        infoV = AudioSourceInfoV035("WAV", codec, i.sampleRate, i.channels, 0L, i.sampleRate * i.channels * i.bitsPerSample / 1000)
        opened = true
    }

    override fun info(): AudioSourceInfoV035 = infoV

    override fun read(l: FloatArray, r: FloatArray, offset: Int, maxFrames: Int): Int {
        if (!opened) open()
        var done = 0
        val tmpL = FloatArray(min(maxFrames, 8192))
        val tmpR = FloatArray(min(maxFrames, 8192))
        while (done < maxFrames) {
            val want = min(tmpL.size, maxFrames - done)
            val got = try {
                reader.readFrames(tmpL, tmpR, 0, want)
            } catch (e: Exception) {
                throw UnsupportedAudioCodecV035("WAV illisible (${e.javaClass.simpleName})", "WAV", e)
            }
            if (got <= 0) break
            System.arraycopy(tmpL, 0, l, offset + done, got)
            System.arraycopy(tmpR, 0, r, offset + done, got)
            done += got
        }
        return done
    }

    override fun close() {
        runCatching { input.close() }
    }
}

object PreanalysisPipelineV035 {
    const val GENERATOR = "SonicSphere 0.35.0-alpha01 preanalysis-v035"
    const val CACHE_VERSION = "v035-1"
    const val BLOCK_FRAMES = 8192

    /**
     * Runs the common chain on any [PcmSourceV035]. Blocking: call from a background thread only.
     * Never loads the whole PCM in memory; keeps only the 250 ms analysis frames (a few hundred
     * bytes per second). [cancelled] is polled on every block; [onProgress] receives 0..1 when
     * the nominal duration is known.
     */
    fun analyze(
        source: PcmSourceV035,
        trackKey: String,
        fingerprint: String,
        maxEvents: Int = SpatialScoreV030.MAX_EVENTS,
        cancelled: () -> Boolean = { false },
        onProgress: (Float) -> Unit = {},
    ): PreanalysisResultV035 {
        val t0 = System.nanoTime()
        source.open()
        val inf0 = source.info()
        val sr = inf0.sampleRate
        if (sr <= 0) throw UnsupportedAudioCodecV035("fréquence d'échantillonnage invalide", inf0.format)
        val col = PcmPreanalyzerV035.FrameCollectorV035(sr)
        val l = FloatArray(BLOCK_FRAMES); val r = FloatArray(BLOCK_FRAMES)
        var decoded = 0L
        val nominalFrames = if (inf0.durationMs > 0) inf0.durationMs * sr / 1000 else 0L
        while (true) {
            if (cancelled()) throw PreanalysisCancelledV035()
            val got = source.read(l, r, 0, BLOCK_FRAMES)
            if (got <= 0) break
            col.feed(l, r, 0, got)
            decoded += got
            if (nominalFrames > 0) onProgress((decoded.toFloat() / nominalFrames).coerceIn(0f, 1f))
            if (decoded >= sr.toLong() * PcmPreanalyzerV035.MAX_ANALYSIS_MS / 1000L) break
        }
        if (cancelled()) throw PreanalysisCancelledV035()
        val (tl0, score0) = PcmPreanalyzerV035().buildFromFrames(col.frames, decoded, sr, trackKey, maxEvents)
        val tl = tl0.copy(generator = GENERATOR)
        val score = score0.copy(source = "preanalysis-${inf0.format.lowercase(Locale.ROOT)}", generator = GENERATOR, createdAtMs = System.currentTimeMillis())
        val pcmMs = if (sr > 0) decoded * 1000L / sr else 0L
        val info = inf0.copy(durationMs = pcmMs, pcmFrames = decoded)
        onProgress(1f)
        return PreanalysisResultV035(tl, score, info, fingerprint, false, (System.nanoTime() - t0) / 1_000_000L, decoded, pcmMs)
    }

    /** Convenience for in-memory PCM (tests / legacy callers). */
    fun analyzePcm(l: FloatArray, r: FloatArray, sampleRate: Int, trackKey: String, fingerprint: String = "", maxEvents: Int = SpatialScoreV030.MAX_EVENTS): PreanalysisResultV035 {
        val n = min(l.size, r.size)
        val (tl0, score0) = PcmPreanalyzerV035().analyzePcm(l, r, sampleRate, trackKey, maxEvents)
        val tl = tl0.copy(generator = GENERATOR)
        val score = score0.copy(source = "preanalysis-pcm", generator = GENERATOR)
        val info = AudioSourceInfoV035("PCM", "PCM float", sampleRate, 2, n * 1000L / sampleRate, pcmFrames = n.toLong())
        return PreanalysisResultV035(tl, score, info, fingerprint, false, 0L, n.toLong(), n * 1000L / sampleRate)
    }
}

/** Exact position codec for the predictive timeline (stored next to the SSSCORE 2 cache entry). */
object TimelineCodecV035 {
    private const val HEADER = "SSTIMELINE 1"

    fun encode(tl: PredictiveTimelineV035): String {
        val body = StringBuilder()
        body.append(HEADER).append('\n')
        body.append("track\t").append(clean(tl.trackKey)).append('\n')
        body.append("duration_ms\t").append(tl.durationMs).append('\n')
        body.append("frame_ms\t").append(tl.frameMs).append('\n')
        body.append("generator\t").append(clean(tl.generator)).append('\n')
        body.append("events\t").append(tl.events.size).append('\n')
        for (e in tl.events) {
            body.append(e.atMs).append('\t').append(e.durationMs).append('\t').append(clean(e.kind)).append('\t')
                .append(clean(e.value)).append('\t').append(String.format(Locale.ROOT, "%.4f", e.confidence)).append('\t')
                .append(clean(e.spatialCommand)).append('\t').append(clean(e.params)).append('\n')
        }
        val text = body.toString()
        return text + "checksum\t" + java.lang.Long.toHexString(SpatialScoreV030.fnv1a64(text)) + "\n"
    }

    fun decode(text: String): PredictiveTimelineV035? {
        val lines = text.split('\n').filter { it.isNotEmpty() }
        if (lines.size < 7 || lines.first() != HEADER) return null
        val check = lines.last().split('\t')
        if (check.size != 2 || check[0] != "checksum") return null
        val body = lines.subList(0, lines.size - 1).joinToString("\n") + "\n"
        if (java.lang.Long.toHexString(SpatialScoreV030.fnv1a64(body)) != check[1]) return null
        var track = ""; var dur = 0L; var frame = 250; var gen = ""; var n = -1
        var i = 1
        while (i < lines.size - 1) {
            val p = lines[i].split('\t')
            when (p[0]) {
                "track" -> track = p.getOrElse(1) { "" }
                "duration_ms" -> dur = p.getOrElse(1) { "0" }.toLongOrNull() ?: return null
                "frame_ms" -> frame = p.getOrElse(1) { "250" }.toIntOrNull() ?: return null
                "generator" -> gen = p.getOrElse(1) { "" }
                "events" -> { n = p.getOrElse(1) { "-1" }.toIntOrNull() ?: return null; i++; break }
                else -> return null
            }
            i++
        }
        if (n < 0 || n > 4096 || lines.size - 1 - i != n) return null
        val events = ArrayList<TimelineEventV035>(n)
        while (i < lines.size - 1) {
            val p = lines[i].split('\t')
            if (p.size != 7) return null
            val at = p[0].toLongOrNull() ?: return null
            val d = p[1].toLongOrNull() ?: return null
            val c = p[4].toFloatOrNull() ?: return null
            events += TimelineEventV035(at, d, p[2], p[3], c.coerceIn(0f, 1f), p[5], p[6])
            i++
        }
        return PredictiveTimelineV035(track, dur, frame, events, gen)
    }

    private fun clean(s: String): String = s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim()
}

/** Content fingerprint used to invalidate cached analyses when the file changes. */
object AudioFingerprintV035 {
    const val PREFIX_BYTES = 128 * 1024
    const val SUFFIX_BYTES = 128 * 1024

    fun sha256Hex(data: ByteArray): String {
        val d = MessageDigest.getInstance("SHA-256").digest(data)
        val sb = StringBuilder(d.size * 2)
        for (b in d) sb.append(String.format(Locale.ROOT, "%02x", b.toInt() and 0xFF))
        return sb.toString()
    }

    /** Fingerprint of a regular file: size + first 128 KiB + last 128 KiB (SHA-256). */
    fun ofFile(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        md.update("size=${file.length()};".toByteArray(Charsets.US_ASCII))
        FileInputStream(file).use { ins ->
            val buf = ByteArray(16 * 1024)
            var remaining = min(PREFIX_BYTES.toLong(), file.length())
            while (remaining > 0) {
                val got = ins.read(buf, 0, min(buf.size.toLong(), remaining).toInt())
                if (got <= 0) break
                md.update(buf, 0, got); remaining -= got
            }
        }
        RandomAccessFile(file, "r").use { raf ->
            val len = raf.length()
            val start = maxOf(0L, len - SUFFIX_BYTES)
            raf.seek(start)
            val buf = ByteArray(16 * 1024)
            var remaining = len - start
            while (remaining > 0) {
                val got = raf.read(buf, 0, min(buf.size.toLong(), remaining).toInt())
                if (got <= 0) break
                md.update(buf, 0, got); remaining -= got
            }
        }
        return hex(md.digest())
    }

    /** Fingerprint of a stream: caller supplies the total size (or -1) + [prefix] bytes read once. */
    fun ofPrefix(bytes: ByteArray, totalSize: Long, trackKey: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        md.update("size=$totalSize;key=$trackKey;".toByteArray(Charsets.US_ASCII))
        md.update(bytes)
        return hex(md.digest())
    }

    fun hex(d: ByteArray): String {
        val sb = StringBuilder(d.size * 2)
        for (b in d) sb.append(String.format(Locale.ROOT, "%02x", b.toInt() and 0xFF))
        return sb.toString()
    }
}

/**
 * Small persisted cache for finished pre-analyses (score SSSCORE 2 + timeline). Entries are keyed
 * by a hash of the track key and carry the content fingerprint + generator version; a changed
 * file (fingerprint mismatch) or an old generator invalidates the entry automatically. Max
 * [maxEntries] entries (oldest access evicted), total size bounded in practice by the 512-event
 * score + 4096-event timeline caps (each entry a few tens of KiB).
 */
class SpatialScoreCacheV035(private val dir: File, private val maxEntries: Int = 32) {
    data class Entry(
        val timeline: PredictiveTimelineV035,
        val score: SpatialScoreV030,
        val fingerprint: String,
        /** v0.38: real container/codec/sample-rate/channels so a cache hit never lies (V0.35
         *  always returned "CACHE / cache v035" at 48 kHz stereo whatever the source). */
        val info: AudioSourceInfoV035? = null,
    )

    private fun keyFile(trackKey: String, suffix: String): File {
        val k = AudioFingerprintV035.sha256Hex(trackKey.toByteArray(Charsets.UTF_8))
        return File(dir, "$k.$suffix")
    }

    @Synchronized
    fun load(trackKey: String, fingerprint: String): Entry? {
        return try {
            val meta = keyFile(trackKey, "meta")
            val scoreF = keyFile(trackKey, "score")
            val tlF = keyFile(trackKey, "tl")
            if (!meta.isFile || !scoreF.isFile || !tlF.isFile) return null
            val m = meta.readLines()
            if (m.size < 3 || m[0] != fingerprint || m[1] != PreanalysisPipelineV035.CACHE_VERSION || m[2] != trackKey) return null
            val score = SpatialScoreV030.parse(scoreF.readText()) ?: return null
            val tl = TimelineCodecV035.decode(tlF.readText()) ?: return null
            if (score.trackKey != trackKey || tl.trackKey != trackKey) return null
            meta.setLastModified(System.currentTimeMillis())
            // v0.38 optional metadata line (old v0.35 meta files have 4 lines → info = null).
            // Meta layout: 0 fingerprint, 1 cache version, 2 trackKey, 3 timestamp, 4 info line.
            val info = if (m.size >= 5 && m[4].startsWith("info\t")) {
                val p = m[4].split('\t')
                val sr = p.getOrNull(3)?.toIntOrNull() ?: 0
                val ch = p.getOrNull(4)?.toIntOrNull() ?: 0
                val frames = p.getOrNull(5)?.toLongOrNull() ?: 0L
                if (sr > 0 && ch > 0) AudioSourceInfoV035(
                    format = p.getOrNull(1).orEmpty(), codec = p.getOrNull(2).orEmpty(),
                    sampleRate = sr, channels = ch, durationMs = tl.durationMs,
                    pcmFrames = frames,
                ) else null
            } else null
            Entry(tl, score, fingerprint, info)
        } catch (e: Exception) {
            null
        }
    }

    @Synchronized
    fun save(
        trackKey: String, fingerprint: String, timeline: PredictiveTimelineV035, score: SpatialScoreV030,
        info: AudioSourceInfoV035? = null,
    ): Boolean {
        return try {
            if (!dir.isDirectory && !dir.mkdirs()) return false
            val meta = keyFile(trackKey, "meta"); val scoreF = keyFile(trackKey, "score"); val tlF = keyFile(trackKey, "tl")
            writeAtomic(scoreF, score.toText())
            writeAtomic(tlF, TimelineCodecV035.encode(timeline))
            val infoLine = if (info != null) "info\t${cleanField(info.format)}\t${cleanField(info.codec)}\t${info.sampleRate}\t${info.channels}\t${info.pcmFrames}\n" else ""
            writeAtomic(meta, "$fingerprint\n${PreanalysisPipelineV035.CACHE_VERSION}\n$trackKey\n${System.currentTimeMillis()}\n$infoLine")
            evict()
            true
        } catch (e: Exception) {
            false
        }
    }

    @Synchronized
    fun clear() {
        if (dir.isDirectory) dir.listFiles()?.forEach { it.delete() }
    }

    @Synchronized
    fun entryCount(): Int = if (!dir.isDirectory) 0 else (dir.listFiles()?.count { it.name.endsWith(".meta") } ?: 0)

    @Synchronized
    fun totalBytes(): Long = if (!dir.isDirectory) 0L else (dir.listFiles()?.sumOf { it.length() } ?: 0L)

    private fun evict() {
        val metas = dir.listFiles { f -> f.name.endsWith(".meta") }?.sortedBy { it.lastModified() } ?: return
        if (metas.size <= maxEntries) return
        for (i in 0 until metas.size - maxEntries) {
            val base = metas[i].name.removeSuffix(".meta")
            File(dir, "$base.meta").delete()
            File(dir, "$base.score").delete()
            File(dir, "$base.tl").delete()
        }
    }

    private fun cleanField(s: String): String = s.replace('\t', ' ').replace('\n', ' ').trim()

    private fun writeAtomic(target: File, text: String) {
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(target)) {
            target.writeText(text)
            tmp.delete()
        }
    }
}

/** Combined analyse + cache entry point (background thread; no Android dependency). */
object MultiformatPreanalysisV035 {
    const val CACHE_DIR_NAME = "preanalysis_v035"

    /**
     * Returns a cached analysis when [trackKey] has an entry for the same [fingerprint], else
     * decodes + analyses [sourceProvider], stores it in [cache] and returns it.
     */
    fun analyzeOrLoad(
        trackKey: String,
        fingerprint: String,
        cache: SpatialScoreCacheV035?,
        sourceProvider: () -> PcmSourceV035,
        maxEvents: Int = SpatialScoreV030.MAX_EVENTS,
        cancelled: () -> Boolean = { false },
        onProgress: (Float) -> Unit = {},
    ): PreanalysisResultV035 {
        cache?.load(trackKey, fingerprint)?.let { e ->
            val info = e.info?.copy(durationMs = e.timeline.durationMs) ?: AudioSourceInfoV035("CACHE", "cache v035 (métadonnées absentes)", 0, 0, e.timeline.durationMs)
            return PreanalysisResultV035(e.timeline, e.score, info, fingerprint, true, 0L, info.pcmFrames, e.timeline.durationMs)
        }
        val res = PreanalysisPipelineV035.analyze(sourceProvider(), trackKey, fingerprint, maxEvents, cancelled, onProgress)
        cache?.save(trackKey, fingerprint, res.timeline, res.score, res.info)
        return res
    }
}
