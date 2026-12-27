package com.sonicsphere.core.music

import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.util.Locale

/**
 * Immutable local music library: pure JVM logic (adding, merging, removing, sorting, searching,
 * recently played, JSON persistence). No audio data is held here, only [Track] metadata.
 */
class MusicLibrary private constructor(val tracks: List<Track>) {

    val size: Int get() = tracks.size
    val isEmpty: Boolean get() = tracks.isEmpty()

    fun track(id: String): Track? = tracks.firstOrNull { it.id == id }

    fun byUri(uri: String): Track? = tracks.firstOrNull { it.uri == uri }

    /**
     * Adds [incoming] tracks. A track with the same id (same URI) is updated with the fresh
     * metadata while keeping its history (addedAtMs, lastPlayedAtMs, playCount).
     */
    fun addAll(incoming: List<Track>): MusicLibrary {
        if (incoming.isEmpty()) return this
        val merged = LinkedHashMap<String, Track>(tracks.size + incoming.size)
        for (t in tracks) merged[t.id] = t
        for (t in incoming) {
            val old = merged[t.id]
            merged[t.id] = if (old == null) t else t.copy(
                addedAtMs = if (old.addedAtMs > 0) old.addedAtMs else t.addedAtMs,
                lastPlayedAtMs = maxOf(old.lastPlayedAtMs, t.lastPlayedAtMs),
                playCount = maxOf(old.playCount, t.playCount),
                artworkPath = t.artworkPath ?: old.artworkPath,
            )
        }
        return MusicLibrary(merged.values.toList())
    }

    fun remove(id: String): MusicLibrary {
        if (tracks.none { it.id == id }) return this
        return MusicLibrary(tracks.filterNot { it.id == id })
    }

    /** Marks a track as played now: updates lastPlayedAtMs and playCount. */
    fun markPlayed(id: String, nowMs: Long): MusicLibrary {
        if (tracks.none { it.id == id }) return this
        return MusicLibrary(tracks.map { if (it.id == id) it.copy(lastPlayedAtMs = nowMs, playCount = it.playCount + 1) else it })
    }

    /** Sorted copy according to [sort]. Ties are broken by title, then id (stable). */
    fun sorted(sort: TrackSort): List<Track> {
        val byTitle = compareBy<Track> { it.title.lowercase(Locale.ROOT) }.thenBy { it.id }
        return when (sort) {
            TrackSort.TITLE -> tracks.sortedWith(byTitle)
            TrackSort.ARTIST -> tracks.sortedWith(compareBy<Track> { it.artist.ifBlank { "\uFFFF" }.lowercase(Locale.ROOT) }.then(byTitle))
            TrackSort.ALBUM -> tracks.sortedWith(compareBy<Track> { it.album.ifBlank { "\uFFFF" }.lowercase(Locale.ROOT) }.then(byTitle))
            TrackSort.DURATION -> tracks.sortedWith(compareBy<Track> { it.durationMs }.then(byTitle))
            TrackSort.RECENT -> tracks.sortedWith(compareByDescending<Track> { it.lastPlayedAtMs }.then(byTitle))
            TrackSort.ADDED -> tracks.sortedWith(compareByDescending<Track> { it.addedAtMs }.then(byTitle))
        }
    }

    /**
     * Case- and accent-insensitive search on title, artist, album and file name.
     * A blank query returns the whole library in [sort] order.
     */
    fun search(query: String, sort: TrackSort = TrackSort.TITLE): List<Track> {
        val q = normalize(query.trim())
        val base = sorted(sort)
        if (q.isEmpty()) return base
        return base.filter { t ->
            normalize(t.title).contains(q) || normalize(t.artist).contains(q) ||
                normalize(t.album).contains(q) || normalize(t.fileName).contains(q)
        }
    }

    /** Tracks that have been played, most recent first. */
    fun recentlyPlayed(limit: Int = 20): List<Track> =
        tracks.filter { it.lastPlayedAtMs > 0L }
            .sortedWith(compareByDescending<Track> { it.lastPlayedAtMs }.thenBy { it.title.lowercase(Locale.ROOT) })
            .take(limit.coerceAtLeast(0))

    fun encode(): String {
        val root = JSONObject()
        root.put("format", FORMAT)
        root.put("version", VERSION)
        val arr = JSONArray()
        for (t in tracks) {
            val o = JSONObject()
            o.put("id", t.id)
            o.put("uri", t.uri)
            o.put("title", t.title)
            o.put("artist", t.artist)
            o.put("album", t.album)
            o.put("durationMs", t.durationMs)
            o.put("fileName", t.fileName)
            o.put("mimeType", t.mimeType)
            o.put("sizeBytes", t.sizeBytes)
            o.put("artworkPath", t.artworkPath ?: JSONObject.NULL)
            o.put("addedAtMs", t.addedAtMs)
            o.put("lastPlayedAtMs", t.lastPlayedAtMs)
            o.put("playCount", t.playCount)
            o.put("titleFromMetadata", t.titleFromMetadata)
            if (t.replayGainGainDb != null) o.put("rgGainDb", t.replayGainGainDb.toDouble())
            if (t.replayGainPeak != null) o.put("rgPeak", t.replayGainPeak.toDouble())
            o.put("rgReference", t.replayGainReferenceLufs.toDouble())
            arr.put(o)
        }
        root.put("tracks", arr)
        return root.toString()
    }

    override fun equals(other: Any?): Boolean = other is MusicLibrary && other.tracks == tracks
    override fun hashCode(): Int = tracks.hashCode()

    companion object {
        const val FORMAT = "sonicsphere.music.library"
        const val VERSION = 1
        private val EMPTY = MusicLibrary(emptyList())

        fun empty(): MusicLibrary = EMPTY

        fun of(tracks: List<Track>): MusicLibrary {
            // Drop duplicate ids (keep the first occurrence) so the library stays consistent.
            val seen = LinkedHashMap<String, Track>()
            for (t in tracks) if (!seen.containsKey(t.id)) seen[t.id] = t
            return MusicLibrary(seen.values.toList())
        }

        /** Decodes a library JSON. Invalid or missing input returns an empty library (never throws). */
        fun decode(json: String?): MusicLibrary {
            if (json.isNullOrBlank()) return EMPTY
            return try {
                val root = JSONObject(json)
                if (root.optString("format") != FORMAT) return EMPTY
                val arr = root.optJSONArray("tracks") ?: return EMPTY
                val out = ArrayList<Track>(arr.length())
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val uri = o.optString("uri", "")
                    if (uri.isBlank()) continue
                    val id = o.optString("id", "").ifBlank { Track.idFor(uri) }
                    val title = o.optString("title", "").ifBlank { Track.displayNameFor(uri, o.optString("fileName", "")) }
                    out += Track(
                        id = id,
                        uri = uri,
                        title = title,
                        artist = o.optString("artist", ""),
                        album = o.optString("album", ""),
                        durationMs = o.optLong("durationMs", 0L).coerceAtLeast(0L),
                        fileName = o.optString("fileName", ""),
                        mimeType = o.optString("mimeType", ""),
                        sizeBytes = o.optLong("sizeBytes", 0L).coerceAtLeast(0L),
                        artworkPath = if (o.isNull("artworkPath")) null else o.optString("artworkPath", "").ifBlank { null },
                        addedAtMs = o.optLong("addedAtMs", 0L).coerceAtLeast(0L),
                        lastPlayedAtMs = o.optLong("lastPlayedAtMs", 0L).coerceAtLeast(0L),
                        playCount = o.optInt("playCount", 0).coerceAtLeast(0),
                        titleFromMetadata = o.optBoolean("titleFromMetadata", false),
                        replayGainGainDb = if (o.has("rgGainDb") && !o.isNull("rgGainDb")) o.optDouble("rgGainDb", Double.NaN).let { if (it.isFinite()) it.toFloat() else null } else null,
                        replayGainPeak = if (o.has("rgPeak") && !o.isNull("rgPeak")) o.optDouble("rgPeak", Double.NaN).let { if (it.isFinite()) it.toFloat() else null } else null,
                        replayGainReferenceLufs = o.optDouble("rgReference", -18.0).let { if (it.isFinite()) it.toFloat() else -18f },
                    )
                }
                MusicLibrary(out)
            } catch (_: Throwable) {
                EMPTY
            }
        }

        /** Lowercase, strips diacritics (é → e) for search comparisons. */
        fun normalize(text: String): String {
            val nfd = Normalizer.normalize(text, Normalizer.Form.NFD)
            return nfd.replace(Regex("\\p{Mn}+"), "").lowercase(Locale.ROOT)
        }
    }
}
