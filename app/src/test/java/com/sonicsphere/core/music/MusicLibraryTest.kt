package com.sonicsphere.core.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicLibraryTest {

    private fun track(id: String = "a1", uri: String = "content://docs/music/$id", title: String = "Track $id", artist: String = "", album: String = "", duration: Long = 0L, played: Long = 0L, added: Long = 0L) =
        Track(id = id, uri = uri, title = title, artist = artist, album = album, durationMs = duration, addedAtMs = added, lastPlayedAtMs = played)

    @Test fun addAllMergesByUriAndKeepsHistory() {
        val lib = MusicLibrary.empty()
            .addAll(listOf(track(title = "Old title", added = 100, played = 500).copy(playCount = 3)))
        val updated = lib.addAll(listOf(track(title = "New title", added = 999, played = 0)))
        assertEquals(1, updated.size)
        val t = updated.track("a1")!!
        assertEquals("New title", t.title)
        assertEquals(100L, t.addedAtMs) // history kept
        assertEquals(500L, t.lastPlayedAtMs)
        assertEquals(3, t.playCount)
    }

    @Test fun addAllIgnoresDuplicateIdsInsideInput() {
        val lib = MusicLibrary.of(listOf(track(title = "First"), track(title = "Second")))
        assertEquals(1, lib.size)
        assertEquals("First", lib.track("a1")!!.title)
    }

    @Test fun removeTrack() {
        val lib = MusicLibrary.of(listOf(track("a", "content://x/a"), track("b", "content://x/b")))
        val after = lib.remove("a")
        assertEquals(1, after.size)
        assertNull(after.track("a"))
        assertEquals(after, after.remove("missing"))
    }

    @Test fun markPlayedUpdatesRecencyAndCount() {
        val lib = MusicLibrary.of(listOf(track("a", "content://x/a"), track("b", "content://x/b")))
        val played = lib.markPlayed("b", 1000L).markPlayed("a", 2000L).markPlayed("b", 3000L)
        assertEquals(listOf("b", "a"), played.recentlyPlayed().map { it.id })
        assertEquals(2, played.track("b")!!.playCount)
        assertEquals(3000L, played.track("b")!!.lastPlayedAtMs)
        assertEquals(played, played.markPlayed("missing", 4000L))
    }

    @Test fun sortOrders() {
        val lib = MusicLibrary.of(listOf(
            track("1", "content://x/1", title = "Zebra", artist = "Beta", album = "Two", duration = 300, played = 10, added = 100),
            track("2", "content://x/2", title = "alpha", artist = "Alpha", album = "One", duration = 100, played = 300, added = 300),
            track("3", "content://x/3", title = "Beta", artist = "", album = "", duration = 200, played = 0, added = 200),
        ))
        assertEquals(listOf("2", "3", "1"), lib.sorted(TrackSort.TITLE).map { it.id })
        assertEquals(listOf("2", "1", "3"), lib.sorted(TrackSort.ARTIST).map { it.id }) // unplayed/unknown artist last
        assertEquals(listOf("2", "1", "3"), lib.sorted(TrackSort.ALBUM).map { it.id })
        assertEquals(listOf("2", "3", "1"), lib.sorted(TrackSort.DURATION).map { it.id })
        assertEquals(listOf("2", "1", "3"), lib.sorted(TrackSort.RECENT).map { it.id })
        assertEquals(listOf("2", "3", "1"), lib.sorted(TrackSort.ADDED).map { it.id })
    }

    @Test fun searchIsCaseAndAccentInsensitive() {
        val lib = MusicLibrary.of(listOf(
            track("1", "content://x/1", title = "Éclair de lune", artist = "Débit", album = "Café"),
            track("2", "content://x/2", title = "Morning", artist = "Bird", album = "Jazz"),
        ))
        assertEquals(listOf("1"), lib.search("eclair").map { it.id })
        assertEquals(listOf("1"), lib.search("DEBIT").map { it.id })
        assertEquals(listOf("2"), lib.search("ja").map { it.id })
        assertEquals(2, lib.search("   ").size)
        assertTrue(lib.search("introuvable").isEmpty())
    }

    @Test fun encodeDecodeRoundTrip() {
        val lib = MusicLibrary.of(listOf(
            Track("id1", "content://music/1", "Titre", artist = "Artiste", album = "Album", durationMs = 123456, fileName = "f.mp3", mimeType = "audio/mpeg", sizeBytes = 4200, artworkPath = "/data/art/1.jpg", addedAtMs = 11, lastPlayedAtMs = 22, playCount = 3, titleFromMetadata = true),
            Track("id2", "content://music/2", "Sans tags", fileName = "x.wav"),
        ))
        val decoded = MusicLibrary.decode(lib.encode())
        assertEquals(lib, decoded)
        assertEquals("Artiste", decoded.track("id1")!!.artist)
        assertNull(decoded.track("id2")!!.artworkPath)
    }

    @Test fun invalidJsonAndMissingMetadataAreSafe() {
        assertEquals(0, MusicLibrary.decode(null).size)
        assertEquals(0, MusicLibrary.decode("").size)
        assertEquals(0, MusicLibrary.decode("{not json").size)
        assertEquals(0, MusicLibrary.decode("{\"format\":\"other\",\"tracks\":[]}").size)
        val decoded = MusicLibrary.decode("{\"format\":\"sonicsphere.music.library\",\"tracks\":[{\"uri\":\"content://x/1\"},{\"title\":\"no uri\"}]}")
        assertEquals(1, decoded.size)
        val t = decoded.tracks[0]
        assertEquals("1", t.title) // file name fallback, not an invented title
        assertFalse(t.titleFromMetadata)
        assertEquals("", t.artist)
        assertEquals("", t.album)
    }

    @Test fun idIsStableAndFileNameFallback() {
        assertEquals(Track.idFor("content://x/1"), Track.idFor("content://x/1"))
        assertTrue(Track.idFor("content://x/1") != Track.idFor("content://x/2"))
        assertEquals("01 - Song (Live)", Track.displayNameFor("content://docs/123", "01%20-%20Song%20%28Live%29.mp3"))
        assertEquals("audio", Track.displayNameFor("content://docs/audio", ""))
        assertEquals("m:ss", formatTimeMs(65_000L).let { if (it == "1:05") "m:ss" else it })
        assertEquals("1:05", formatTimeMs(65_000L))
        assertEquals("1:01:01", formatTimeMs(3_661_000L))
        assertEquals("0:00", formatTimeMs(-5))
    }
}
