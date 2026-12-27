package com.sonicsphere.music

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.sonicsphere.core.music.ReplayGain
import com.sonicsphere.core.music.Track
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

/**
 * Reads the real metadata of a Storage Access Framework audio document without copying the
 * audio file. Only a small artwork thumbnail (max 384 px JPEG) is stored in app-private storage.
 *
 * Nothing is invented: a missing title falls back to the file display name (flagged by
 * [Track.titleFromMetadata] = false); missing artist/album stay empty strings.
 */
class MusicMetadataReader(private val context: Context) {

    data class Result(val track: Track?, val error: String?)

    private val resolver = context.contentResolver
    private val artDir = File(context.filesDir, "artwork").apply { runCatching { mkdirs() } }

    fun read(uri: Uri, nowMs: Long = System.currentTimeMillis()): Result {
        val uriText = uri.toString()
        val id = Track.idFor(uriText)
        var fileName = ""
        var size = -1L
        try {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (ni >= 0) fileName = c.getString(ni) ?: ""
                    val si = c.getColumnIndex(OpenableColumns.SIZE)
                    if (si >= 0 && !c.isNull(si)) size = c.getLong(si)
                }
            }
        } catch (_: Throwable) {
        }
        if (fileName.isBlank()) fileName = uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':') ?: ""
        val label = fileName.ifBlank { "fichier audio" }

        // Access check: opening the document must succeed when it is imported.
        try {
            resolver.openFileDescriptor(uri, "r")?.use { pfd -> if (size < 0) size = pfd.statSize }
        } catch (_: Throwable) {
            return Result(null, "Accès refusé : $label")
        }
        if (size == 0L) return Result(null, "Fichier vide : $label")
        val mime = try { resolver.getType(uri) ?: "" } catch (_: Throwable) { "" }

        val mmr = MediaMetadataRetriever()
        var title: String? = null
        var artist: String? = null
        var album: String? = null
        var durationMs = 0L
        var picture: ByteArray? = null
        try {
            mmr.setDataSource(context, uri)
            title = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.trim()?.takeIf { it.isNotEmpty() }
            artist = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.trim()?.takeIf { it.isNotEmpty() }
                ?: mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)?.trim()?.takeIf { it.isNotEmpty() }
            album = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.trim()?.takeIf { it.isNotEmpty() }
            durationMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.trim()?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            picture = try { mmr.embeddedPicture } catch (_: Throwable) { null }
        } catch (_: Throwable) {
            // Unsupported or corrupted document: handled below with a clear error.
        } finally {
            try { mmr.release() } catch (_: Throwable) {}
        }

        val hasTag = title != null || artist != null || album != null
        if (durationMs <= 0L && !hasTag) {
            return Result(null, "Format non pris en charge ou fichier corrompu : $label")
        }

        val artworkPath = if (picture != null && picture.isNotEmpty()) saveArtwork(id, picture) else null
        val rg = readReplayGain(uri)
        val display = Track.displayNameFor(uriText, fileName)
        val track = Track(
            id = id,
            uri = uriText,
            title = title ?: display,
            artist = artist ?: "",
            album = album ?: "",
            durationMs = durationMs,
            fileName = fileName,
            mimeType = mime,
            sizeBytes = size.coerceAtLeast(0L),
            artworkPath = artworkPath,
            addedAtMs = nowMs,
            titleFromMetadata = title != null,
            replayGainGainDb = rg?.gainDb,
            replayGainPeak = rg?.peak,
            replayGainReferenceLufs = rg?.referenceLufs ?: ReplayGain.RG_REFERENCE_LUFS,
        )
        return Result(track, null)
    }

    /** Reads at most 512 KiB from the start of the document to extract ReplayGain / R128 tags. */
    private fun readReplayGain(uri: Uri): com.sonicsphere.core.music.ReplayGainInfo? {
        return try {
            resolver.openInputStream(uri)?.use { input ->
                val out = ByteArrayOutputStream(8192)
                val buf = ByteArray(8192)
                var total = 0
                while (total < MAX_TAG_BYTES) {
                    val want = minOf(buf.size, MAX_TAG_BYTES - total)
                    val r = input.read(buf, 0, want)
                    if (r <= 0) break
                    out.write(buf, 0, r)
                    total += r
                }
                if (total <= 0) null else ReplayGain.parseBytes(out.toByteArray())
            }
        } catch (_: Throwable) {
            null
        }
    }

    private companion object {
        const val MAX_TAG_BYTES = 512 * 1024
    }

    private fun saveArtwork(id: String, bytes: ByteArray): String? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / sample > 384 || bounds.outHeight / sample > 384) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
            val file = File(artDir, "$id.jpg")
            val tmp = File(artDir, "$id.tmp")
            FileOutputStream(tmp).use { out -> bmp.compress(Bitmap.CompressFormat.JPEG, 84, out) }
            bmp.recycle()
            if (file.exists()) file.delete()
            if (tmp.renameTo(file)) file.absolutePath else { tmp.delete(); null }
        } catch (_: Throwable) {
            null
        }
    }

    fun deleteArtwork(trackId: String) {
        try { File(artDir, "$trackId.jpg").delete() } catch (_: Throwable) {}
    }
}
