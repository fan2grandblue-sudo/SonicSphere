package com.sonicsphere.core.music

import java.nio.charset.Charset
import java.util.Locale

/**
 * Loudness tags carried by music files (pure JVM, no Android dependency).
 *
 * Supported conventions:
 *  - ReplayGain 1/2: REPLAYGAIN_TRACK_GAIN (dB) / REPLAYGAIN_TRACK_PEAK (linear),
 *    reference -18 LUFS. Track LUFS ≈ reference − gain.
 *  - EBU R128 / Opus R128_TRACK_GAIN (Q7.8 fixed point, dB), reference -23 LUFS.
 *
 * Tags can live in ID3v2 TXXX frames (MP3), Vorbis comments (Ogg/Opus) or FLAC
 * VORBIS_COMMENT blocks. Only track-level tags are used: album gain would need the whole
 * album to be analysed together (not possible reliably with SAF streaming), so ALBUM
 * normalisation is intentionally not offered.
 */
data class ReplayGainInfo(
    val gainDb: Float?,
    val peakLinear: Float?,
    val referenceLufs: Float,
) {
    /** Estimated integrated loudness of the track in LUFS, or null when unusable. */
    val trackLufs: Float?
        get() {
            val g = gainDb ?: return null
            if (!g.isFinite() || g < -40f || g > 40f) return null
            val l = referenceLufs - g
            return if (l.isFinite() && l in -60f..0f) l else null
        }

    val peak: Float?
        get() {
            val p = peakLinear ?: return null
            return if (p.isFinite() && p > 0f && p <= 4f) p else null
        }

    val hasUsableGain: Boolean get() = trackLufs != null
}

object ReplayGain {
    const val RG_REFERENCE_LUFS = -18f
    const val R128_REFERENCE_LUFS = -23f

    private val gainLine = Regex("(?i)(REPLAYGAIN_TRACK_GAIN)\\s*=\\s*([-+]?\\d+(?:[.,]\\d+)?)\\s*dB")
    private val peakLine = Regex("(?i)(REPLAYGAIN_TRACK_PEAK)\\s*=\\s*([-+]?\\d+(?:[.,]\\d+)?)")
    private val r128Line = Regex("(?i)(R128_TRACK_GAIN)\\s*=\\s*([-+]?\\d+)")

    /**
     * Parses a Vorbis/FLAC comment block (already decoded text, e.g. "REPLAYGAIN_TRACK_GAIN=-4.2 dB")
     * or a list of "KEY=value" lines. Returns null when no usable tag exists.
     */
    fun parseText(text: String?): ReplayGainInfo? {
        if (text.isNullOrBlank()) return null
        var info: ReplayGainInfo? = null
        gainLine.find(text)?.let { m ->
            val db = m.groupValues[2].replace(',', '.').toFloatOrNull()
            if (db != null) {
                info = ReplayGainInfo(db, parsePeak(text), RG_REFERENCE_LUFS)
            }
        }
        if (info == null) {
            r128Line.find(text)?.let { m ->
                val q = m.groupValues[2].toIntOrNull()
                if (q != null) {
                    // R128_TRACK_GAIN is a Q7.8 fixed-point value in dB (integer / 256).
                    info = ReplayGainInfo(q / 256f, parsePeak(text), R128_REFERENCE_LUFS)
                }
            }
        }
        if (info == null) {
            val peak = parsePeak(text)
            if (peak != null) info = ReplayGainInfo(null, peak, RG_REFERENCE_LUFS)
        }
        return info?.takeIf { it.hasUsableGain || it.peak != null }
    }

    private fun parsePeak(text: String): Float? =
        peakLine.find(text)?.groupValues?.get(2)?.replace(',', '.')?.toFloatOrNull()

    /**
     * Extracts tags from the first bytes of an audio file: ID3v2 TXXX frames (MP3) and raw
     * Vorbis/FLAC comments (UTF-8 or Latin-1). Bounded and exception-free.
     */
    fun parseBytes(bytes: ByteArray): ReplayGainInfo? {
        if (bytes.isEmpty()) return null
        val fromId3 = parseId3v2(bytes)
        if (fromId3 != null && (fromId3.hasUsableGain || fromId3.peak != null)) return fromId3
        // Vorbis / FLAC comments are plain text inside the metadata blocks.
        val text = String(bytes, Charset.forName("ISO-8859-1"))
        return parseText(text) ?: fromId3
    }

    private fun parseId3v2(bytes: ByteArray): ReplayGainInfo? {
        if (bytes.size < 10 || bytes[0] != 'I'.code.toByte() || bytes[1] != 'D'.code.toByte() || bytes[2] != '3'.code.toByte()) return null
        val major = bytes[3].toInt() and 0xFF
        if (major < 3 || major > 4) return null
        val flags = bytes[5].toInt() and 0xFF
        val tagSize = ((bytes[6].toInt() and 0x7F) shl 21) or ((bytes[7].toInt() and 0x7F) shl 14) or
            ((bytes[8].toInt() and 0x7F) shl 7) or (bytes[9].toInt() and 0x7F)
        var pos = 10
        if (flags and 0x40 != 0) {
            // Extended header: size is synchsafe in v2.4, plain 32-bit in v2.3 (excluding itself).
            if (pos + 4 > bytes.size) return null
            val ext = if (major == 4) readSynchsafe(bytes, pos) else readInt32(bytes, pos)
            pos += if (major == 4) ext else ext + 4
        }
        val end = minOf(bytes.size, 10 + tagSize)
        var found: ReplayGainInfo? = null
        while (pos + 10 <= end) {
            val id = String(bytes, pos, 4, Charset.forName("ISO-8859-1"))
            if (id[0] == '\u0000') break
            val size = if (major == 4) readSynchsafe(bytes, pos + 4) else readInt32(bytes, pos + 4)
            if (size <= 0 || pos + 10 + size > end) break
            if (id == "TXXX") {
                val payloadStart = pos + 10
                val encoding = bytes[payloadStart].toInt() and 0xFF
                val charset = when (encoding) {
                    1 -> Charset.forName("UTF-16")
                    2 -> Charset.forName("UTF-16BE")
                    3 -> Charsets.UTF_8
                    else -> Charset.forName("ISO-8859-1")
                }
                val raw = bytes.copyOfRange(payloadStart + 1, payloadStart + size)
                val (desc, value) = splitTerminated(raw, encoding)
                val u = desc.trim().uppercase(Locale.ROOT)
                val db = parseDbValue(value)
                if (u == "REPLAYGAIN_TRACK_GAIN" && db != null) {
                    found = ReplayGainInfo(db, found?.peakLinear, RG_REFERENCE_LUFS)
                } else if (u == "R128_TRACK_GAIN" && db != null) {
                    // In ID3 TXXX, R128_TRACK_GAIN is stored in dB per common taggers; Q7.8 int in Vorbis.
                    val q = value.trim().toIntOrNull()
                    val gain = if (value.contains('.') || value.contains(',')) db else if (q != null) q / 256f else db
                    found = ReplayGainInfo(gain, found?.peakLinear, R128_REFERENCE_LUFS)
                } else if (u == "REPLAYGAIN_TRACK_PEAK") {
                    val p = value.trim().replace(',', '.').toFloatOrNull()
                    if (p != null) found = (found ?: ReplayGainInfo(null, null, RG_REFERENCE_LUFS)).copy(peakLinear = p)
                }
            }
            pos += 10 + size
        }
        return found
    }

    private fun parseDbValue(value: String): Float? {
        val cleaned = value.trim().substringBefore("dB").trim().substringBefore(' ').trim().replace(',', '.')
        return cleaned.toFloatOrNull()
    }

    /** Splits an ID3 text payload into (description, value) at the encoding's null terminator. */
    private fun splitTerminated(raw: ByteArray, encoding: Int): Pair<String, String> {
        val charset: Charset = when (encoding) {
            1 -> Charset.forName("UTF-16")
            2 -> Charset.forName("UTF-16BE")
            3 -> Charsets.UTF_8
            else -> Charset.forName("ISO-8859-1")
        }
        val wide = encoding == 1 || encoding == 2
        var term = -1
        if (wide) {
            var i = 0
            while (i + 1 < raw.size) {
                if (raw[i].toInt() == 0 && raw[i + 1].toInt() == 0) { term = i; break }
                i += 2
            }
        } else {
            for (i in raw.indices) if (raw[i].toInt() == 0) { term = i; break }
        }
        if (term < 0) return String(raw, charset) to ""
        val step = if (wide) 2 else 1
        val desc = String(raw, 0, term, charset)
        val valueStart = term + step
        val value = if (valueStart < raw.size) String(raw, valueStart, raw.size - valueStart, charset) else ""
        return desc to value
    }

    private fun readSynchsafe(b: ByteArray, p: Int): Int =
        ((b[p].toInt() and 0x7F) shl 21) or ((b[p + 1].toInt() and 0x7F) shl 14) or
            ((b[p + 2].toInt() and 0x7F) shl 7) or (b[p + 3].toInt() and 0x7F)

    private fun readInt32(b: ByteArray, p: Int): Int =
        ((b[p].toInt() and 0xFF) shl 24) or ((b[p + 1].toInt() and 0xFF) shl 16) or
            ((b[p + 2].toInt() and 0xFF) shl 8) or (b[p + 3].toInt() and 0xFF)
}
