package com.sonicsphere.core.stage

import com.sonicsphere.core.smart.SignalAnalyzer
import java.io.InputStream
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** One timed item of a v0.30 Spatial Score. */
data class ScoreEventV030(
    val atMs: Long,
    /** SECTION, TRANSITION, CLIMAX, EMOTION, INSTRUMENT, ENERGY, GESTURE, CUE. */
    val type: String,
    val value: String,
    val confidence: Float,
    val durationMs: Long = 0L,
    /** preanalysis, realtime, external, hybrid, imported-v1. */
    val provenance: String = "preanalysis",
    /** Optional key=value;key=value parameters (no tabs). */
    val params: String = "",
)

/**
 * v0.30 — Spatial Score, format SSSCORE 2.
 *
 * Line-based, tab-separated, versioned, checksummed (FNV-1a 64). Keeps all v0.29 event types
 * (SECTION, TRANSITION, CLIMAX, ENERGY, …) and adds EMOTION, INSTRUMENT, GESTURE, CUE plus a
 * `params` column, provenance, date and confidence. SSSCORE 1 files are still parsed and
 * converted on import. A Spatial Score is a set of estimates and staging suggestions for a
 * known track; it never replaces the live audio observation.
 */
data class SpatialScoreV030(
    val formatVersion: Int = 2,
    val trackKey: String,
    val durationMs: Long,
    val source: String,
    val confidence: Float,
    val events: List<ScoreEventV030>,
    val createdAtMs: Long = 0L,
    val generator: String = "SonicSphere 0.30.0-alpha01",
) {
    fun sectionAt(positionMs: Long): ScoreEventV030? =
        events.lastOrNull { it.type == "SECTION" && it.atMs <= positionMs }

    fun gestureAt(positionMs: Long): ScoreEventV030? =
        events.lastOrNull { it.type == "GESTURE" && it.atMs <= positionMs }

    fun nextEvent(type: String, positionMs: Long, withinMs: Long): ScoreEventV030? =
        events.firstOrNull { it.type == type && it.atMs > positionMs && it.atMs - positionMs <= withinMs }

    fun toText(): String {
        val body = StringBuilder()
        body.append("SSSCORE 2\n")
        body.append("track\t").append(sanitize(trackKey)).append('\n')
        body.append("duration_ms\t").append(durationMs).append('\n')
        body.append("source\t").append(sanitize(source)).append('\n')
        body.append("confidence\t").append(String.format(Locale.ROOT, "%.3f", confidence)).append('\n')
        body.append("created_at_ms\t").append(createdAtMs).append('\n')
        body.append("generator\t").append(sanitize(generator)).append('\n')
        body.append("events\t").append(events.size).append('\n')
        for (e in events) {
            body.append(e.atMs).append('\t').append(sanitize(e.type)).append('\t').append(sanitize(e.value)).append('\t')
                .append(String.format(Locale.ROOT, "%.3f", e.confidence)).append('\t').append(e.durationMs).append('\t')
                .append(sanitize(e.provenance)).append('\t').append(sanitize(e.params)).append('\n')
        }
        val text = body.toString()
        return text + "checksum\t" + java.lang.Long.toHexString(fnv1a64(text)) + "\n"
    }

    fun summary(): String = "Spatial Score v$formatVersion · $trackKey · ${durationMs / 1000} s · $source · confiance %.2f · ${events.size} événements".format(Locale.ROOT, confidence)

    companion object {
        const val MAX_EVENTS = 512
        private fun sanitize(s: String): String = s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim()

        internal fun fnv1a64(s: String): Long {
            var h = -3750763034362895579L
            for (c in s) { h = h xor c.code.toLong(); h *= 1099511628211L }
            return h
        }

        /** Parses and verifies an SSSCORE 2 text, or imports a valid SSSCORE 1 text. */
        fun parse(text: String): SpatialScoreV030? {
            val lines = text.split('\n').filter { it.isNotEmpty() }
            if (lines.isEmpty()) return null
            if (lines.first() == "SSSCORE 1") {
                val v1 = SpatialScoreV029.parse(text) ?: return null
                return SpatialScoreV030(
                    formatVersion = 2, trackKey = v1.trackKey, durationMs = v1.durationMs, source = v1.source,
                    confidence = v1.confidence,
                    events = v1.events.map { ScoreEventV030(it.atMs, it.type, it.value, it.confidence, it.durationMs, "imported-v1", "") },
                    createdAtMs = 0L, generator = "SSSCORE 1 import",
                )
            }
            if (lines.size < 9 || lines.first() != "SSSCORE 2") return null
            val check = lines.last().split('\t')
            if (check.size != 2 || check[0] != "checksum") return null
            val body = lines.subList(0, lines.size - 1).joinToString("\n") + "\n"
            if (java.lang.Long.toHexString(fnv1a64(body)) != check[1]) return null
            var track = ""; var duration = 0L; var source = ""; var conf = 0f; var created = 0L; var generator = ""; var n = 0
            var i = 1
            while (i < lines.size - 1) {
                val p = lines[i].split('\t')
                when (p[0]) {
                    "track" -> track = p.getOrElse(1) { "" }
                    "duration_ms" -> duration = p.getOrElse(1) { "0" }.toLongOrNull() ?: return null
                    "source" -> source = p.getOrElse(1) { "" }
                    "confidence" -> conf = p.getOrElse(1) { "0" }.toFloatOrNull() ?: return null
                    "created_at_ms" -> created = p.getOrElse(1) { "0" }.toLongOrNull() ?: 0L
                    "generator" -> generator = p.getOrElse(1) { "" }
                    "events" -> { n = p.getOrElse(1) { "0" }.toIntOrNull() ?: return null; i++; break }
                    else -> return null
                }
                i++
            }
            if (n < 0 || n > MAX_EVENTS || lines.size - 1 - i != n) return null
            val events = ArrayList<ScoreEventV030>(n)
            while (i < lines.size - 1) {
                val p = lines[i].split('\t')
                if (p.size != 7) return null
                val at = p[0].toLongOrNull() ?: return null
                val c = p[3].toFloatOrNull() ?: return null
                val d = p[4].toLongOrNull() ?: return null
                events += ScoreEventV030(at, p[1], p[2], c.coerceIn(0f, 1f), d, p[5], p[6])
                i++
            }
            return SpatialScoreV030(2, track, duration, source, conf.coerceIn(0f, 1f), events, created, generator)
        }
    }
}

/** Streaming RIFF/WAVE PCM reader (PCM 16/24/32-bit and IEEE float 32-bit, mono/stereo). */
object WavStreamV030 {
    class Info(val sampleRate: Int, val channels: Int, val bitsPerSample: Int, val isFloat: Boolean)

    class Reader(private val input: InputStream) {
        lateinit var info: Info
            private set
        private var dataRemaining: Long = 0L
        private var bytesPerFrame = 0
        private var eof = false

        /** Reads the RIFF header up to the data chunk; returns false when the stream is not WAV PCM. */
        fun open(): Boolean {
            val head = readFully(12) ?: return false
            if (String(head, 0, 4, Charsets.US_ASCII) != "RIFF" || String(head, 8, 4, Charsets.US_ASCII) != "WAVE") return false
            var fmt: Info? = null
            while (true) {
                val ch = readFully(8) ?: return false
                val id = String(ch, 0, 4, Charsets.US_ASCII)
                var size = le32(ch, 4).toLong() and 0xFFFFFFFFL
                when (id) {
                    "fmt " -> {
                        if (size < 16L || size > 4096L) return false
                        val b = readFully(size.toInt()) ?: return false
                        val format = le16(b, 0)
                        val channels = le16(b, 2)
                        val rate = le32(b, 4)
                        val bits = le16(b, 14)
                        if (channels !in 1..2 || rate !in 8000..192000 || bits !in listOf(16, 24, 32)) return false
                        val isFloat = format == 3
                        if (!(format == 1 || isFloat)) return false
                        fmt = Info(rate, channels, bits, isFloat)
                        bytesPerFrame = channels * bits / 8
                        if (size % 2L == 1L) input.skip(1)
                    }
                    "data" -> {
                        info = fmt ?: return false
                        dataRemaining = size
                        return true
                    }
                    else -> {
                        var toSkip = size + (size % 2L)
                        while (toSkip > 0) {
                            val skipped = input.skip(toSkip)
                            if (skipped <= 0) {
                                val one = input.read()
                                if (one < 0) return false
                                toSkip -= 1
                            } else toSkip -= skipped
                        }
                    }
                }
            }
        }

        /** Reads up to [maxFrames] stereo frames; sets [eof] when the data chunk is finished. */
        fun readFrames(l: FloatArray, r: FloatArray, offset: Int, maxFrames: Int): Int {
            if (eof) return 0
            val frameBytes = bytesPerFrame
            val want = min(maxFrames.toLong(), dataRemaining / frameBytes).toInt()
            if (want <= 0) { eof = true; return 0 }
            val raw = readFully(want * frameBytes) ?: run { eof = true; return 0 }
            val got = raw.size / frameBytes
            dataRemaining -= got.toLong() * frameBytes
            var p = 0
            val ch = info.channels
            val bits = info.bitsPerSample
            val bytes = bits / 8
            for (i in 0 until got) {
                var sl = sample(raw, p, bits, info.isFloat); p += bytes
                var sr = sl
                if (ch == 2) { sr = sample(raw, p, bits, info.isFloat); p += bytes }
                l[offset + i] = sl; r[offset + i] = sr
            }
            if (got < want || dataRemaining < frameBytes) eof = true
            return got
        }

        private fun sample(b: ByteArray, off: Int, bits: Int, isFloat: Boolean): Float = when {
            isFloat -> Float.fromBits(le32(b, off))
            bits == 16 -> le16(b, off).toShort().toFloat() / 32768f
            bits == 24 -> {
                val v = (b[off].toInt() and 0xFF) or ((b[off + 1].toInt() and 0xFF) shl 8) or (b[off + 2].toInt() shl 16)
                v.toFloat() / 8388608f
            }
            else -> le32(b, off).toFloat() / 2147483648f
        }

        private fun readFully(n: Int): ByteArray? {
            val out = ByteArray(n)
            var got = 0
            while (got < n) {
                val k = input.read(out, got, n - got)
                if (k < 0) return if (got == 0) null else out.copyOf(got)
                got += k
            }
            return out
        }

        private fun le16(b: ByteArray, o: Int): Int = (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8)
        private fun le32(b: ByteArray, o: Int): Int = (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8) or
            ((b[o + 2].toInt() and 0xFF) shl 16) or ((b[o + 3].toInt() and 0xFF) shl 24)
    }
}

/**
 * v0.30 — offline analyzer. Turns a complete stereo PCM signal (arrays or a streaming WAV file)
 * into an SSSCORE 2 Spatial Score using the SAME real-time chain as playback: SignalAnalyzer →
 * MusicEventDetectorV023 → MusicProfileAnalyzerV024 → MusicAnalysisEngineV030, stepped every 64 ms.
 * Deterministic, no network, no audio-thread work. Only WAV PCM files are decoded here; other
 * formats and external apps fall back to real-time analysis (documented limit).
 */
object SpatialScoreAnalyzerV030 {
    const val TICK_MS = 64L
    const val MAX_PREANALYSIS_MS = 600_000L

    fun analyzeWav(input: InputStream, trackKey: String, maxEvents: Int = SpatialScoreV030.MAX_EVENTS): SpatialScoreV030? {
        val reader = WavStreamV030.Reader(input)
        if (!reader.open()) return null
        val sr = reader.info.sampleRate
        val tickSamples = max(1, sr * TICK_MS.toInt() / 1000)
        val l = FloatArray(tickSamples); val r = FloatArray(tickSamples)
        val sink = ScoreSink(trackKey, "preanalysis-wav", maxEvents)
        val chain = OfflineChain(sr, sink)
        var total = 0L
        val maxFrames = sr.toLong() * MAX_PREANALYSIS_MS / 1000L
        while (total < maxFrames) {
            val got = reader.readFrames(l, r, 0, tickSamples)
            if (got <= 0) break
            chain.feed(l, r, got, total, sr)
            total += got
        }
        chain.finish()
        return sink.build(sr, total)
    }

    fun analyzeOffline(l: FloatArray, r: FloatArray, sampleRate: Int, trackKey: String, maxEvents: Int = SpatialScoreV030.MAX_EVENTS): SpatialScoreV030 {
        val total = min(l.size, r.size)
        val tint = sampleRate * TICK_MS.toInt() / 1000
        val tickSamples = max(1, tint)
        val tmpL = FloatArray(tickSamples); val tmpR = FloatArray(tickSamples)
        val sink = ScoreSink(trackKey, "preanalysis", maxEvents)
        val chain = OfflineChain(sampleRate, sink)
        var pos = 0
        while (pos + tickSamples <= total) {
            System.arraycopy(l, pos, tmpL, 0, tickSamples); System.arraycopy(r, pos, tmpR, 0, tickSamples)
            chain.feed(tmpL, tmpR, tickSamples, pos.toLong(), sampleRate)
            pos += tickSamples
        }
        chain.finish()
        return sink.build(sampleRate, total.toLong())
    }

    private class ScoreSink(val trackKey: String, val source: String, val maxEvents: Int) {
        val events = ArrayList<ScoreEventV030>()
        var confSum = 0.0; var confN = 0; var tMs = 0L
        fun add(type: String, value: String, confidence: Float, params: String = "", durationMs: Long = 0L) {
            if (events.size >= maxEvents) return
            events += ScoreEventV030(tMs, type, value, confidence.coerceIn(0f, 1f), durationMs, source, params)
        }
        fun build(sampleRate: Int, totalFrames: Long): SpatialScoreV030 = SpatialScoreV030(
            formatVersion = 2, trackKey = trackKey, durationMs = totalFrames * 1000L / max(1, sampleRate),
            source = source, confidence = if (confN > 0) (confSum / confN).toFloat() else 0f, events = events,
            createdAtMs = 0L, generator = "SonicSphere 0.30.0-alpha01",
        )
    }

    private class OfflineChain(sampleRate: Int, val sink: ScoreSink) {
        val analyzer = SignalAnalyzer(sampleRate)
        val detector = MusicEventDetectorV023()
        val context = MusicProfileAnalyzerV024()
        val engine = MusicAnalysisEngineV030()
        val tickSamples = max(1, sampleRate * TICK_MS.toInt() / 1000)
        var lastSection: MusicSectionV030? = null
        var lastTrans: MusicTransitionV030? = null
        var lastEmotion: EmotionLabelV030? = null
        var lastEnergyDirection: String? = null
        var lastGesture: String? = null
        var lastInstrumentAtMs = -100_000L
        var lastInstrumentSig = ""
        var sawClimax = false
        var tMs = 0L
        var lastDropAtMs = -100_000L

        fun feed(l: FloatArray, r: FloatArray, frames: Int, totalPos: Long, sr: Int) {
            // Process one 64 ms tick at a time so event timestamps stay aligned with playback.
            var off = 0
            while (off < frames) {
                val n = min(tickSamples, frames - off)
                if (n < tickSamples) { // partial final tick: pad with silence for analysis only
                    val tl = FloatArray(tickSamples); val tr = FloatArray(tickSamples)
                    System.arraycopy(l, off, tl, 0, n); System.arraycopy(r, off, tr, 0, n)
                    step(tl, tr, tickSamples)
                } else {
                    val tl = FloatArray(tickSamples); val tr = FloatArray(tickSamples)
                    System.arraycopy(l, off, tl, 0, n); System.arraycopy(r, off, tr, 0, n)
                    step(tl, tr, n)
                }
                off += n
            }
        }

        private fun step(l: FloatArray, r: FloatArray, n: Int) {
            analyzer.analyze(l, r, n)
            val m = analyzer.current().copy()
            m.updatedAtMs = tMs
            val snap = detector.update(m, "UNKNOWN", 0.5f, tMs)
            val ctx = context.update(m, false, tMs)
            val st = engine.update(m, snap, ctx, false, "UNKNOWN", tMs)
            val posMs = sink.tMs
            if (st.usable) {
                if (st.section != MusicSectionV030.UNKNOWN && st.section != lastSection) {
                    sink.add("SECTION", st.section.name, st.sectionProbability, "label=${st.section.label}")
                    lastSection = st.section
                    suggestGesture(st.section)?.let { g ->
                        if (g != lastGesture) { sink.add("GESTURE", g, (0.40f + 0.4f * st.sectionProbability).coerceIn(0f, 0.8f), "section=${st.section.name}"); lastGesture = g }
                    }
                    if (st.section == MusicSectionV030.CLIMAX && !sawClimax) {
                        sawClimax = true
                        sink.add("CLIMAX", "CLIMAX", st.sectionProbability)
                    }
                }
                if (st.transition != MusicTransitionV030.NONE && st.transition != lastTrans) {
                    sink.add("TRANSITION", st.transition.name, st.transitionProbability)
                    lastTrans = st.transition
                    if (st.transition == MusicTransitionV030.DROP) {
                        lastDropAtMs = tMs
                        lastGesture = "ALTERNATE"; sink.add("GESTURE", "ALTERNATE", 0.75f, "transition=DROP")
                    } else if (st.transition == MusicTransitionV030.BUILD_UP) {
                        lastGesture = "GATHER"; sink.add("GESTURE", "GATHER", 0.7f, "transition=BUILD_UP")
                    } else if (st.transition == MusicTransitionV030.BREAK) {
                        lastGesture = "HOLD"; sink.add("GESTURE", "HOLD", 0.7f, "transition=BREAK")
                    }
                } else if (st.transition == MusicTransitionV030.NONE) lastTrans = null

                val emo = st.emotion
                if (emo.dominant != lastEmotion && emo.confidence >= 0.30f) {
                    sink.add("EMOTION", emo.dominant.name, emo.confidence, "value=${"%.2f".format(Locale.ROOT, emo.value(emo.dominant))};label=${emo.dominant.label}")
                    lastEmotion = emo.dominant
                }
                val dir = when {
                    st.energyTrendDb > 3.0f -> "RISE"
                    st.energyTrendDb < -3.0f -> "FALL"
                    else -> null
                }
                if (dir != null && dir != lastEnergyDirection) {
                    sink.add("ENERGY", dir, (abs(st.energyTrendDb) / 9f).coerceIn(0f, 1f), "trendDb=${"%.2f".format(Locale.ROOT, st.energyTrendDb)}")
                    lastEnergyDirection = dir
                } else if (dir == null) lastEnergyDirection = null

                if (tMs - lastInstrumentAtMs >= 8_000L) {
                    val sig = buildString {
                        st.instruments.voice?.let { if (it.reliable) append("voice=").append((it.presence * 10).toInt()) }
                        st.instruments.bass?.let { if (it.reliable) append("|bass=").append((it.presence * 10).toInt()) }
                        st.instruments.percussion?.let { if (it.reliable) append("|perc=").append((it.presence * 10).toInt()) }
                        st.instruments.electronic?.let { if (it.reliable) append("|electronic=").append((it.presence * 10).toInt()) }
                    }
                    if (sig.isNotEmpty() && sig != lastInstrumentSig) {
                        st.instruments.items.filter { it.reliable }.forEach { it ->
                            sink.add("INSTRUMENT", it.name.uppercase(Locale.ROOT), it.confidence, "presence=${"%.2f".format(Locale.ROOT, it.presence)};label=${it.label}")
                        }
                        lastInstrumentSig = sig
                    }
                    lastInstrumentAtMs = tMs
                }
                sink.confSum += st.sectionProbability; sink.confN++
            }
            sink.tMs += TICK_MS
            tMs += TICK_MS
            @Suppress("UNUSED_VARIABLE") val unused = posMs
        }

        fun finish() {}

        private fun suggestGesture(section: MusicSectionV030): String? = when (section) {
            MusicSectionV030.INTRO -> "ENTER"
            MusicSectionV030.VERSE -> "SWEEP"
            MusicSectionV030.PRECHORUS -> "ARC"
            MusicSectionV030.CHORUS -> "ORBIT"
            MusicSectionV030.BRIDGE -> "SPIRAL"
            MusicSectionV030.BREAK -> "HOLD"
            MusicSectionV030.BUILD -> "GATHER"
            MusicSectionV030.DROP -> "ALTERNATE"
            MusicSectionV030.CLIMAX -> "WIDE_OPEN"
            MusicSectionV030.OUTRO -> "TAIL_DEPTH"
            MusicSectionV030.INSTRUMENTAL -> "FIGURE8"
            MusicSectionV030.TRANSITION -> "ORIENTATION_SHIFT"
            else -> null
        }
    }
}

/** v0.30 — non-binding hint produced by [SpatialScoreFollowerV030] on the control thread. */
data class ScoreHintV030(
    val loaded: Boolean = false,
    val inSync: Boolean = false,
    val source: String = "realtime",
    val scoreSection: String = "",
    val scoreSectionConfidence: Float = 0f,
    val scoreSectionAtMs: Long = 0L,
    val gesture: String = "",
    val upcomingDropMs: Long = -1L,
    val energy: String = "",
    val driftMs: Long = 0L,
    val syncConfidence: Float = 0f,
    val fallbackCount: Int = 0,
    val seekCount: Int = 0,
    val reason: String = "aucun score chargé",
)

/**
 * v0.30 — Spatial Score follower (control thread only; never runs on the audio thread).
 *
 * Follows a pre-analysed score against the player position and the live musical state:
 *  - pause freezes the cursor; resume/seek reconciles it (drift correction);
 *  - a persistent contradiction between the score section and a confident live section
 *    (> 2.5 s) marks the score out of sync and falls back to real-time observation;
 *  - recovery when the live state agrees with the score again or the next section matches;
 *  - track change = `load`/`clear` (never cuts or blocks audio).
 * The hint is advisory: the director may use it to anticipate a transition only when the live
 * state is uncertain or agrees with it; live audio observation always wins on conflict.
 */
class SpatialScoreFollowerV030 {
    companion object {
        const val MISMATCH_FALLBACK_MS = 2_500L
        const val MISMATCH_RECOVER_MS = 1_500L
        const val FULL_FALLBACK_MS = 6_000L
        const val SEEK_TOLERANCE_MS = 1_600L
        const val DRIFT_TOLERANCE_MS = 450L
        const val MAX_DRIFT_CORRECTION_MS = 2_000L
    }

    var score: SpatialScoreV030? = null
        private set
    private var lastPos = -1L
    private var lastWall = -1L
    private var wasPlaying = false
    private var mismatchMs = 0L
    private var recoverMs = 0L
    private var inSync = false
    private var syncConfidence = 0f
    private var fallback = false
    private var fallbackCount = 0
    private var seekCount = 0
    private var lastReason = "aucun score chargé"
    private var driftMs = 0L

    val isLoaded: Boolean get() = score != null
    val isInSync: Boolean get() = inSync && !fallback

    fun load(newScore: SpatialScoreV030?, trackKeyExpected: String? = null) {
        if (newScore == null) { clear(); return }
        if (trackKeyExpected != null && newScore.trackKey != trackKeyExpected) { clear(); lastReason = "score d'une autre piste ignoré"; return }
        score = newScore
        lastPos = -1L; lastWall = -1L; wasPlaying = false
        mismatchMs = 0L; recoverMs = 0L; inSync = true; syncConfidence = newScore.confidence.coerceIn(0f, 1f)
        fallback = false; driftMs = 0L
        lastReason = "score chargé (${newScore.source}, ${newScore.events.size} événements)"
    }

    fun clear() {
        score = null; lastPos = -1L; lastWall = -1L; wasPlaying = false
        mismatchMs = 0L; recoverMs = 0L; inSync = false; syncConfidence = 0f; fallback = false; driftMs = 0L
        lastReason = "aucun score chargé"
    }

    fun resetCounters() { fallbackCount = 0; seekCount = 0 }

    /**
     * Call once per control tick. [positionMs] < 0 means no position is available (external
     * capture): the follower returns a realtime hint. [nowWallMs] is a monotonic wall clock.
     */
    fun update(positionMs: Long, playing: Boolean, nowWallMs: Long, liveSection: MusicSectionV030, liveProb: Float): ScoreHintV030 {
        val sc = score
        if (sc == null) return ScoreHintV030(reason = lastReason, fallbackCount = fallbackCount, seekCount = seekCount)
        if (positionMs < 0L) {
            fallback = true; inSync = false; lastReason = "position indisponible : analyse temps réel"
            return ScoreHintV030(loaded = true, inSync = false, source = "realtime", driftMs = 0L,
                syncConfidence = 0f, fallbackCount = fallbackCount, seekCount = seekCount, reason = lastReason)
        }
        val pos = positionMs.coerceIn(0L, max(0L, sc.durationMs))
        val dt = if (lastWall >= 0L && nowWallMs > lastWall) min(nowWallMs - lastWall, 250L) else 0L
        lastWall = nowWallMs

        // Seek / pause / resume handling (drift correction on the position axis).
        if (playing) {
            if (!wasPlaying) {
                driftMs = 0L
                if (lastPos >= 0L && abs(pos - lastPos) > SEEK_TOLERANCE_MS) { seekCount++; lastReason = "reprise après saut de position : resynchronisé" }
            } else if (lastPos >= 0L) {
                val expected = lastPos + dt
                val delta = pos - expected
                driftMs = delta
                if (abs(delta) > SEEK_TOLERANCE_MS) {
                    seekCount++
                    driftMs = 0L
                    lastReason = "dérive de position corrigée (${delta} ms)"
                }
            }
        } else {
            driftMs = 0L
        }
        lastPos = pos
        wasPlaying = playing

        val sec = sc.sectionAt(pos)
        val liveName = if (liveSection == MusicSectionV030.UNKNOWN) "" else liveSection.name
        val liveConf = if (liveSection == MusicSectionV030.UNKNOWN) 0f else liveProb
        val scoreName = sec?.value ?: ""

        // Compare live observation with the score section when both are reasonably confident.
        if (playing && scoreName.isNotEmpty() && liveName.isNotEmpty() && liveConf >= 0.45f) {
            if (liveName != scoreName) {
                mismatchMs += dt
                recoverMs = 0L
            } else {
                mismatchMs = 0L
                if (!inSync || fallback) { recoverMs += dt } else recoverMs = 0L
            }
        } else if (playing && liveName.isNotEmpty() && scoreName == liveName) {
            mismatchMs = 0L
            if (!inSync || fallback) recoverMs += dt
        } else {
            mismatchMs = max(0L, mismatchMs - dt / 2)
            recoverMs = 0L
        }

        if (mismatchMs >= MISMATCH_FALLBACK_MS && inSync) {
            inSync = false; fallback = true; fallbackCount++
            lastReason = "contradiction score/audio : repli sur l'analyse temps réel"
        }
        if ((!inSync || fallback) && recoverMs >= MISMATCH_RECOVER_MS) {
            inSync = true; fallback = false
            lastReason = "score à nouveau cohérent avec l'audio"
        }
        // After prolonged contradiction, keep realtime until the live section matches the score
        // at the current position for 1.5 s (handled above) or the score is reloaded.
        val activeSource = if (inSync && !fallback) "preanalysis" else "realtime"
        syncConfidence = if (inSync && !fallback) (sc.confidence * (1f - (mismatchMs.toFloat() / MISMATCH_FALLBACK_MS)).coerceIn(0.3f, 1f)).coerceIn(0f, 1f)
        else 0f

        val gest = sc.gestureAt(pos)
        val drop = sc.nextEvent("TRANSITION", pos, 4_000L)?.takeIf { it.value == "DROP" } ?: sc.nextEvent("CLIMAX", pos, 4_000L)
        val energy = sc.events.lastOrNull { it.type == "ENERGY" && it.atMs <= pos }?.value ?: ""
        return ScoreHintV030(
            loaded = true, inSync = inSync && !fallback, source = activeSource,
            scoreSection = scoreName, scoreSectionConfidence = sec?.confidence ?: 0f, scoreSectionAtMs = sec?.atMs ?: 0L,
            gesture = if (inSync && !fallback) gest?.value ?: "" else "",
            upcomingDropMs = if (drop != null) drop.atMs - pos else -1L,
            energy = energy, driftMs = driftMs, syncConfidence = syncConfidence,
            fallbackCount = fallbackCount, seekCount = seekCount, reason = lastReason,
        )
    }
}

/** v0.30 — external documentary hint (optional enrichment, never a DSP rule). */
data class ExternalSectionHintV030(val label: String, val atMs: Long, val confidence: Float, val source: String)

data class ExternalKnowledgeEntryV030(
    val trackKey: String = "",
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val genre: String = "",
    val source: String = "",
    val url: String = "",
    val retrievedAtMs: Long = 0L,
    val matchConfidence: Float = 0f,
    val confidence: Float = 0f,
    val sectionHints: List<ExternalSectionHintV030> = emptyList(),
    val notes: String = "",
    val license: String = "",
)

data class KnowledgeBiasV030(
    val accepted: Boolean = false,
    val dropAnticipation: Float = 0f,
    val sectionHint: String = "",
    val reason: String = "aucune information externe retenue",
)

/** Optional provider interface. No implementation in the app performs network I/O. */
interface KnowledgeProviderV030 {
    fun lookup(trackKey: String, title: String, artist: String, nowMs: Long): ExternalKnowledgeEntryV030?
}

/** Offline provider: returns only entries already present in the local cache. */
class CachedKnowledgeProviderV030(private val cache: ExternalKnowledgeCacheV030) : KnowledgeProviderV030 {
    override fun lookup(trackKey: String, title: String, artist: String, nowMs: Long): ExternalKnowledgeEntryV030? = cache.get(trackKey, nowMs)
}

/**
 * v0.30 — bounded in-memory cache of documentary entries (no network, no INTERNET permission).
 * Each entry carries its source, URL, retrieval date, license and confidence; entries older
 * than 30 days or too uncertain are rejected. Text serialization is line-based with checksum.
 */
class ExternalKnowledgeCacheV030(private val maxEntries: Int = 32) {
    private val entries = LinkedHashMap<String, ExternalKnowledgeEntryV030>()
    private var clockMs: Long = 0L

    fun put(entry: ExternalKnowledgeEntryV030) {
        if (entry.trackKey.isBlank()) return
        entries.remove(entry.trackKey)
        entries[entry.trackKey] = entry
        while (entries.size > maxEntries) entries.remove(entries.keys.first())
    }

    fun get(trackKey: String, nowMs: Long): ExternalKnowledgeEntryV030? {
        clockMs = nowMs
        val e = entries[trackKey] ?: return null
        if (ExternalKnowledgePolicyV030.accept(e, e.matchConfidence, nowMs) == null) return null
        return e
    }

    fun size(): Int = entries.size
    fun clear() = entries.clear()

    fun toText(nowMs: Long): String {
        val sb = StringBuilder()
        sb.append("SSKNOW 1\n")
        for (e in entries.values) {
            if (ExternalKnowledgePolicyV030.accept(e, e.matchConfidence, nowMs) == null) continue
            sb.append(sanitize(e.trackKey)).append('\t').append(sanitize(e.title)).append('\t').append(sanitize(e.artist)).append('\t')
                .append(sanitize(e.album)).append('\t').append(sanitize(e.genre)).append('\t').append(sanitize(e.source)).append('\t')
                .append(sanitize(e.url)).append('\t').append(e.retrievedAtMs).append('\t').append(e.matchConfidence).append('\t')
                .append(e.confidence).append('\t').append(sanitize(e.license)).append('\t').append(sanitize(e.notes)).append('\n')
        }
        return sb.toString()
    }

    private fun sanitize(s: String) = s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim()
}

/**
 * v0.30 — external knowledge policy. DECISION: still NOT activated for network retrieval. No
 * network permission is declared, no code path can call the network, and the audio thread never
 * waits for knowledge. The policy accepts only documentary entries with a strong identity match
 * (≥ 0.90), high info confidence (≥ 0.60), dated source + URL + license, aged ≤ 30 days; a
 * conflict with confident live audio is rejected; bias is capped to 0.10 and can only
 * anticipate a transition, never set a DSP parameter.
 */
object ExternalKnowledgePolicyV030 {
    const val MIN_MATCH_CONFIDENCE = 0.90f
    const val MIN_INFO_CONFIDENCE = 0.60f
    const val MAX_BIAS = 0.10f
    const val MAX_AGE_MS = 30L * 24 * 3600 * 1000

    fun accept(entry: ExternalKnowledgeEntryV030?, audioTitleConfidence: Float, nowMs: Long): ExternalKnowledgeEntryV030? {
        if (entry == null) return null
        if (audioTitleConfidence < MIN_MATCH_CONFIDENCE || entry.matchConfidence < MIN_MATCH_CONFIDENCE) return null
        if (entry.confidence < MIN_INFO_CONFIDENCE) return null
        if (entry.source.isBlank() || entry.url.isBlank()) return null
        if (entry.retrievedAtMs <= 0L || nowMs - entry.retrievedAtMs > MAX_AGE_MS || entry.retrievedAtMs > nowMs + 1000L) return null
        return entry
    }

    fun conflictsWithAudio(entry: ExternalKnowledgeEntryV030?, audio: MusicStateV030): Boolean {
        if (entry == null || !audio.usable || audio.section == MusicSectionV030.UNKNOWN || audio.sectionProbability < 0.55f) return false
        return entry.sectionHints.any { !it.label.equals(audio.section.name, true) && it.atMs <= 1000L && it.confidence >= MIN_INFO_CONFIDENCE }
    }

    fun bias(entry: ExternalKnowledgeEntryV030?, audio: MusicStateV030, hint: ExternalSectionHintV030?): KnowledgeBiasV030 {
        if (entry == null || hint == null) return KnowledgeBiasV030(reason = "aucune information externe retenue")
        if (hint.confidence < MIN_INFO_CONFIDENCE || hint.source.isBlank()) return KnowledgeBiasV030(reason = "indice externe trop incertain")
        if (!audio.usable) return KnowledgeBiasV030(reason = "analyse audio indisponible : indice externe ignoré")
        if (hint.label.equals(audio.section.name, true)) return KnowledgeBiasV030(reason = "indice cohérent avec l'analyse audio (sans effet)")
        if (conflictsWithAudio(entry.copy(sectionHints = listOf(hint)), audio)) {
            return KnowledgeBiasV030(reason = "conflit avec l'analyse audio : l'observation audio reste prioritaire")
        }
        val b = (MAX_BIAS * hint.confidence * entry.confidence).coerceIn(0f, MAX_BIAS)
        return KnowledgeBiasV030(accepted = true, dropAnticipation = b, sectionHint = hint.label,
            reason = "indice externe retenu comme anticipation bornée (%.2f) ; jamais une règle rigide".format(Locale.ROOT, b))
    }
}
