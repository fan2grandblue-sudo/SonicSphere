package com.sonicsphere.core.music

import java.security.MessageDigest

/** Repeat behaviour of the music queue. Mirrors the three ExoPlayer repeat modes. */
enum class RepeatMode(val key: String, val label: String) {
    OFF("off", "Sans répétition"),
    ALL("all", "Répéter la file"),
    ONE("one", "Répéter le morceau");

    fun next(): RepeatMode = when (this) {
        OFF -> ALL
        ALL -> ONE
        ONE -> OFF
    }

    companion object {
        fun fromKey(key: String?): RepeatMode = entries.firstOrNull { it.key == key } ?: OFF
    }
}

/** Sort orders offered by the local library. */
enum class TrackSort(val key: String, val label: String) {
    TITLE("title", "Titre"),
    ARTIST("artist", "Artiste"),
    ALBUM("album", "Album"),
    DURATION("duration", "Durée"),
    RECENT("recent", "Récents"),
    ADDED("added", "Ajoutés");

    companion object {
        fun fromKey(key: String?): TrackSort = entries.firstOrNull { it.key == key } ?: TITLE
    }
}

/**
 * One local track referenced by its Storage Access Framework URI.
 *
 * The audio file is never copied: only metadata (and optionally a small artwork thumbnail)
 * is stored. Missing metadata stays empty on purpose; nothing is invented:
 *  - [title] is the embedded title when present, otherwise the file display name (see [titleFromMetadata]).
 *  - [artist] and [album] are empty when the file has no such tag.
 */
data class Track(
    val id: String,
    val uri: String,
    val title: String,
    val artist: String = "",
    val album: String = "",
    val durationMs: Long = 0L,
    val fileName: String = "",
    val mimeType: String = "",
    val sizeBytes: Long = 0L,
    val artworkPath: String? = null,
    val addedAtMs: Long = 0L,
    val lastPlayedAtMs: Long = 0L,
    val playCount: Int = 0,
    val titleFromMetadata: Boolean = false,
    // v0.7.2 loudness normalisation tags (ReplayGain / R128). Null when the file has none.
    val replayGainGainDb: Float? = null,
    val replayGainPeak: Float? = null,
    val replayGainReferenceLufs: Float = -18f,
) {
    /** Estimated track loudness in LUFS from embedded tags, when available. */
    val taggedLufs: Float?
        get() {
            val g = replayGainGainDb ?: return null
            val l = replayGainReferenceLufs - g
            return if (g.isFinite() && l.isFinite() && l in -60f..0f) l else null
        }
    val hasArtist: Boolean get() = artist.isNotBlank()
    val hasAlbum: Boolean get() = album.isNotBlank()

    companion object {
        /** Stable identifier derived from the URI (no platform dependency). */
        fun idFor(uri: String): String {
            val digest = MessageDigest.getInstance("SHA-1").digest(uri.toByteArray(Charsets.UTF_8))
            val sb = StringBuilder(16)
            for (i in 0 until 8) sb.append(String.format("%02x", digest[i]))
            return sb.toString()
        }

        /** Display name of a document URI, without path or extension. Never blank for a valid URI. */
        fun displayNameFor(uri: String, fileName: String): String {
            val raw = fileName.ifBlank { uri.substringBefore('?').substringAfterLast('/') }
            val decoded = runCatching { java.net.URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
            val withoutExt = decoded.substringBeforeLast('.', decoded)
            return withoutExt.ifBlank { decoded }.ifBlank { "Audio" }
        }
    }
}

/** Formats milliseconds as m:ss (or h:mm:ss above one hour). */
fun formatTimeMs(ms: Long): String {
    val totalSec = if (ms <= 0) 0 else ms / 1000
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** Small helpers shared by the player state, the HTML bridge and the tests. */
object MusicText {
    /** "Title — Artist" or just the title when the artist tag is absent. */
    fun nowPlayingLine(title: String, artist: String): String =
        if (artist.isBlank()) title.ifBlank { "—" } else "${title.ifBlank { "—" }} — $artist"
}
