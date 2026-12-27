package com.sonicsphere.core.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

/** v0.7.2 ReplayGain / R128 metadata extraction and library persistence. */
class ReplayGainTest {

    @Test
    fun parsesReplayGainTrackGainAndPeak() {
        val info = ReplayGain.parseText("REPLAYGAIN_TRACK_GAIN=-5.50 dB\nREPLAYGAIN_TRACK_PEAK=0.987654\nREPLAYGAIN_ALBUM_GAIN=-6.00 dB")
        assertNotNull(info)
        assertEquals(-5.5f, info!!.gainDb!!, 0.001f)
        assertEquals(0.987654f, info.peakLinear!!, 0.0001f)
        assertEquals(-18f, info.referenceLufs, 0.001f)
        // Track loudness = reference − gain = -18 − (-5.5) = -12.5 LUFS.
        assertEquals(-12.5f, info.trackLufs!!, 0.01f)
    }

    @Test
    fun parsesR128TrackGainInQ78() {
        // Opus R128_TRACK_GAIN = +256 → +1 dB relative to -23 LUFS → track is -24 LUFS.
        val info = ReplayGain.parseText("R128_TRACK_GAIN=256")
        assertNotNull(info)
        assertEquals(1f, info!!.gainDb!!, 0.001f)
        assertEquals(-23f, info.referenceLufs, 0.001f)
        assertEquals(-24f, info.trackLufs!!, 0.01f)
    }

    @Test
    fun ignoresMissingOrInvalidTags() {
        assertNull(ReplayGain.parseText(null))
        assertNull(ReplayGain.parseText(""))
        assertNull(ReplayGain.parseText("ARTIST=Someone"))
        assertNull(ReplayGain.parseText("REPLAYGAIN_TRACK_GAIN=abc dB"))
        // Out-of-range gains are rejected outright (no usable loudness estimate, no peak).
        assertNull(ReplayGain.parseText("REPLAYGAIN_TRACK_GAIN=+999 dB"))
        val peakOnly = ReplayGain.parseText("REPLAYGAIN_TRACK_PEAK=0.75")
        assertNotNull(peakOnly)
        assertNull(peakOnly!!.trackLufs)
        assertTrue(!peakOnly.hasUsableGain)
        assertEquals(0.75f, peakOnly.peakLinear!!, 0.001f)
    }

    @Test
    fun parsesId3v2TxxxFrames() {
        fun frame(id: String, payload: ByteArray): ByteArray {
            val out = ByteArrayOutputStream()
            out.write(id.toByteArray(Charsets.ISO_8859_1))
            val size = payload.size
            out.write(byteArrayOf((size ushr 24).toByte(), (size ushr 16).toByte(), (size ushr 8).toByte(), size.toByte()))
            out.write(byteArrayOf(0, 0))
            out.write(payload)
            return out.toByteArray()
        }
        val gainPayload = byteArrayOf(3) + "REPLAYGAIN_TRACK_GAIN".toByteArray() + byteArrayOf(0) + "-7.25 dB".toByteArray()
        val peakPayload = byteArrayOf(3) + "REPLAYGAIN_TRACK_PEAK".toByteArray() + byteArrayOf(0) + "0.85".toByteArray()
        val frames = frame("TXXX", gainPayload) + frame("TXXX", peakPayload)
        val tagSize = frames.size
        val header = byteArrayOf(
            'I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(), 3, 0, 0,
            ((tagSize ushr 21) and 0x7F).toByte(), ((tagSize ushr 14) and 0x7F).toByte(),
            ((tagSize ushr 7) and 0x7F).toByte(), (tagSize and 0x7F).toByte(),
        )
        val file = header + frames + "audio-data".toByteArray()
        val info = ReplayGain.parseBytes(file)
        assertNotNull(info)
        assertEquals(-7.25f, info!!.gainDb!!, 0.001f)
        assertEquals(0.85f, info.peakLinear!!, 0.001f)
        assertEquals(-10.75f, info.trackLufs!!, 0.01f)
    }

    @Test
    fun parsesVorbisCommentBytes() {
        val bytes = byteArrayOf(1, 2, 3) + "REPLAYGAIN_TRACK_GAIN=-2.00 dB\u0000REPLAYGAIN_TRACK_PEAK=0.5\u0000".toByteArray()
        val info = ReplayGain.parseBytes(bytes)
        assertNotNull(info)
        assertEquals(-2f, info!!.gainDb!!, 0.001f)
        assertEquals(-16f, info.trackLufs!!, 0.01f)
    }

    @Test
    fun trackAndLibraryPersistLoudnessTags() {
        val base = Track(
            id = "id1", uri = "content://music/1", title = "Titre", artist = "Artiste", album = "Album",
            durationMs = 123000, fileName = "1.mp3", mimeType = "audio/mpeg", sizeBytes = 4200,
            replayGainGainDb = -4.5f, replayGainPeak = 0.92f, replayGainReferenceLufs = -18f,
        )
        assertEquals(-13.5f, base.taggedLufs!!, 0.01f)
        val lib = MusicLibrary.of(listOf(base))
        val decoded = MusicLibrary.decode(lib.encode())
        assertEquals(1, decoded.size)
        val t = decoded.track("id1")!!
        assertEquals(-4.5f, t.replayGainGainDb!!, 0.001f)
        assertEquals(0.92f, t.replayGainPeak!!, 0.001f)
        assertEquals(-13.5f, t.taggedLufs!!, 0.01f)
        // Updating metadata keeps the tags when the fresh scan provides them.
        val updated = MusicLibrary.of(listOf(base)).addAll(listOf(base.copy(title = "Nouveau", replayGainGainDb = -3f, replayGainReferenceLufs = -23f)))
        assertEquals(-20f, updated.track("id1")!!.taggedLufs!!, 0.01f)
        // A track without tag has no estimate; invalid values never leak.
        assertNull(Track(id = "x", uri = "u", title = "x").taggedLufs)
        assertNull(Track(id = "x", uri = "u", title = "x", replayGainGainDb = Float.NaN).taggedLufs)
    }
}
