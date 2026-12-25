package com.sonicsphere.audio

import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Internal audio sources for Sonic Sphere.
 *
 * Every source produces real stereo float samples in [-1, 1]. [read] is meant
 * to be called from the audio thread: it allocates nothing and never blocks.
 */
interface SignalSource {
    /** Fills `l[0..frames)` and `r[0..frames)` with finite stereo samples. */
    fun read(l: FloatArray, r: FloatArray, frames: Int)

    /** Rewinds the source to its beginning. */
    fun reset()
}

private const val TWO_PI_F: Float = 6.2831855f

private fun sinF(x: Float): Float = sin(x.toDouble()).toFloat()
private fun expF(x: Float): Float = exp(x.toDouble()).toFloat()
private fun tanhF(x: Float): Float = tanh(x.toDouble()).toFloat()

// ---------------------------------------------------------------------------
// Test tone
// ---------------------------------------------------------------------------

/**
 * Pure sine wave at [freqHz] (amplitude 0.35). Changing [freqHz] while playing
 * is phase-continuous, so no click is produced.
 */
class TestToneSource(sampleRate: Int, initialFreqHz: Float) : SignalSource {
    private val sampleRate: Int = sampleRate.coerceAtLeast(8000)

    @Volatile
    var freqHz: Float = initialFreqHz.coerceIn(20f, 8000f)

    private var phase: Double = 0.0

    override fun read(l: FloatArray, r: FloatArray, frames: Int) {
        val sr = sampleRate.toDouble()
        val amp = 0.35f
        var ph = phase
        for (i in 0 until frames) {
            val f = freqHz.coerceIn(20f, 8000f).toDouble()
            ph += TWO_PI_F.toDouble() * f / sr
            if (ph >= 2.0 * Math.PI) ph -= 2.0 * Math.PI
            val s = (amp * sin(ph)).toFloat()
            l[i] = s
            r[i] = s
        }
        phase = ph
    }

    override fun reset() {
        phase = 0.0
    }
}

// ---------------------------------------------------------------------------
// WAV data and loader
// ---------------------------------------------------------------------------

/**
 * Decoded stereo PCM data. Mono files are duplicated into [right]; [left] and
 * [right] always have the same length.
 */
data class WavData(
    val sampleRate: Int,
    val channels: Int,
    val left: FloatArray,
    val right: FloatArray,
) {
    val frames: Int get() = left.size
    val durationSec: Float get() = if (sampleRate > 0) frames.toFloat() / sampleRate else 0f
}

/**
 * Minimal, bounds-checked RIFF/WAVE parser and linear resampler (pure JVM, no
 * Android dependency). Supports PCM 8/16/24/32-bit and IEEE float 32-bit, mono
 * or stereo, and ignores unknown chunks. Never throws: invalid input returns null.
 */
object WavLoader {

    fun load(bytes: ByteArray, maxFrames: Int = Int.MAX_VALUE): WavData? {
        try {
            if (bytes.size < 12) return null
            if (!tagEquals(bytes, 0, "RIFF") || !tagEquals(bytes, 8, "WAVE")) return null

            var audioFormat = 0
            var channels = 0
            var sampleRate = 0
            var bits = 0
            var dataOffset = -1
            var dataSize = 0L

            var pos = 12L
            val total = bytes.size.toLong()
            while (pos + 8L <= total) {
                val p = pos.toInt()
                val id = String(bytes, p, 4, Charsets.US_ASCII)
                val size = leU32(bytes, p + 4)
                val payload = pos + 8L
                val usable = min(size, total - payload)
                if (id == "fmt " && usable >= 16L) {
                    val o = payload.toInt()
                    audioFormat = le16(bytes, o)
                    channels = le16(bytes, o + 2)
                    sampleRate = le32(bytes, o + 4)
                    bits = le16(bytes, o + 14)
                    if (audioFormat == 0xFFFE && usable >= 40L) {
                        // WAVE_FORMAT_EXTENSIBLE: the real format tag is the first 2 bytes of the SubFormat GUID.
                        audioFormat = le16(bytes, o + 24)
                    }
                } else if (id == "data" && dataOffset < 0) {
                    dataOffset = payload.toInt()
                    dataSize = usable
                }
                val next = payload + size + (size and 1L)
                if (next <= pos) break // malformed chunk size: stop scanning
                pos = next
            }

            if (dataOffset < 0 || audioFormat == 0) return null
            if (channels != 1 && channels != 2) return null
            if (sampleRate !in 4000..384000) return null
            val isFloat = audioFormat == 3
            val isPcm = audioFormat == 1
            if (!isFloat && !isPcm) return null
            if (bits != 8 && bits != 16 && bits != 24 && bits != 32) return null
            if (isFloat && bits != 32) return null

            val bytesPerSample = bits / 8
            val blockAlign = channels * bytesPerSample
            val frames = (dataSize / blockAlign).toInt()
            if (frames <= 0 || frames > maxFrames) return null
            if (dataOffset.toLong() + frames.toLong() * blockAlign > total) return null

            val left = FloatArray(frames)
            val right = FloatArray(frames)
            var off = dataOffset
            for (i in 0 until frames) {
                val l = decodeSample(bytes, off, bits, isFloat)
                off += bytesPerSample
                val r: Float
                if (channels == 2) {
                    r = decodeSample(bytes, off, bits, isFloat)
                    off += bytesPerSample
                } else {
                    r = l
                }
                left[i] = l
                right[i] = r
            }
            return WavData(sampleRate, channels, left, right)
        } catch (_: Throwable) {
            return null
        }
    }

    /**
     * Resamples to [targetRate] with linear interpolation; when downsampling, a
     * short box prefilter (half a source frame either side, capped at 24 frames)
     * limits aliasing. Output is clamped to [-1, 1].
     */
    fun resample(data: WavData, targetRate: Int): WavData {
        if (targetRate <= 0 || data.sampleRate <= 0 || data.sampleRate == targetRate) return data
        val frames = min(data.left.size, data.right.size)
        if (frames == 0) return WavData(targetRate, data.channels, FloatArray(0), FloatArray(0))

        val ratio = data.sampleRate.toDouble() / targetRate.toDouble()
        val outFrames = maxOf(1, (frames / ratio).toInt())
        val outL = FloatArray(outFrames)
        val outR = FloatArray(outFrames)

        if (ratio > 1.0) {
            // Downsampling: box prefilter around each output position.
            val half = min(ratio / 2.0, 24.0)
            for (i in 0 until outFrames) {
                val center = (i + 0.5) * ratio - 0.5
                var start = floor(center - half + 0.5).toInt()
                var end = ceil(center + half - 0.5).toInt()
                if (start < 0) start = 0
                if (end > frames - 1) end = frames - 1
                if (end < start) end = start
                var sl = 0.0
                var sr = 0.0
                var n = 0
                for (k in start..end) {
                    sl += data.left[k]
                    sr += data.right[k]
                    n++
                }
                val inv = 1.0 / maxOf(1, n)
                outL[i] = (sl * inv).toFloat().coerceIn(-1f, 1f)
                outR[i] = (sr * inv).toFloat().coerceIn(-1f, 1f)
            }
        } else {
            // Upsampling / same rate ratio: linear interpolation.
            for (i in 0 until outFrames) {
                val srcPos = i * ratio
                var i0 = floor(srcPos).toInt()
                if (i0 < 0) i0 = 0
                if (i0 > frames - 1) i0 = frames - 1
                val i1 = if (i0 + 1 < frames) i0 + 1 else frames - 1
                val frac = (srcPos - i0).toFloat().coerceIn(0f, 1f)
                val l = data.left[i0] + (data.left[i1] - data.left[i0]) * frac
                val r = data.right[i0] + (data.right[i1] - data.right[i0]) * frac
                outL[i] = l.coerceIn(-1f, 1f)
                outR[i] = r.coerceIn(-1f, 1f)
            }
        }
        return WavData(targetRate, data.channels, outL, outR)
    }

    private fun tagEquals(b: ByteArray, offset: Int, tag: String): Boolean {
        if (offset < 0 || offset + 4 > b.size) return false
        for (i in 0 until 4) {
            if (b[offset + i].toInt().toChar() != tag[i]) return false
        }
        return true
    }

    private fun le16(b: ByteArray, o: Int): Int =
        (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8)

    private fun le32(b: ByteArray, o: Int): Int =
        (b[o].toInt() and 0xFF) or
            ((b[o + 1].toInt() and 0xFF) shl 8) or
            ((b[o + 2].toInt() and 0xFF) shl 16) or
            ((b[o + 3].toInt() and 0xFF) shl 24)

    private fun leU32(b: ByteArray, o: Int): Long = le32(b, o).toLong() and 0xFFFFFFFFL

    private fun decodeSample(b: ByteArray, o: Int, bits: Int, isFloat: Boolean): Float {
        return when {
            isFloat -> {
                val v = Float.fromBits(le32(b, o))
                if (v.isNaN() || v.isInfinite()) 0f else v.coerceIn(-1f, 1f)
            }
            bits == 8 -> (((b[o].toInt() and 0xFF) - 128) / 128f).coerceIn(-1f, 1f)
            bits == 16 -> {
                // b[o+1] is a signed Byte: sign extension gives bits 8..15, then shift.
                val v = (b[o].toInt() and 0xFF) or (b[o + 1].toInt() shl 8)
                (v / 32768f).coerceIn(-1f, 1f)
            }
            bits == 24 -> {
                val v = (b[o].toInt() and 0xFF) or
                    ((b[o + 1].toInt() and 0xFF) shl 8) or
                    (b[o + 2].toInt() shl 16)
                (v / 8388608f).coerceIn(-1f, 1f)
            }
            else -> {
                val v = le32(b, o).toLong()
                (v / 2147483648.0).toFloat().coerceIn(-1f, 1f)
            }
        }
    }
}

/**
 * Plays decoded [WavData]. Loops when [loop] is true; otherwise outputs silence
 * after the end. [reset] rewinds to the first frame.
 */
class WavSource(private val data: WavData, val loop: Boolean = true) : SignalSource {
    private val frames: Int = min(data.left.size, data.right.size)
    private var position: Int = 0

    override fun read(l: FloatArray, r: FloatArray, frames: Int) {
        val n = this.frames
        if (n <= 0) {
            for (i in 0 until frames) {
                l[i] = 0f
                r[i] = 0f
            }
            return
        }
        var pos = position
        for (i in 0 until frames) {
            if (pos >= n) {
                if (loop) {
                    pos = 0
                } else {
                    l[i] = 0f
                    r[i] = 0f
                    continue
                }
            }
            var lv = data.left[pos]
            var rv = data.right[pos]
            if (!lv.isFinite()) lv = 0f
            if (!rv.isFinite()) rv = 0f
            l[i] = lv.coerceIn(-1f, 1f)
            r[i] = rv.coerceIn(-1f, 1f)
            pos++
        }
        position = if (loop) pos % n else min(pos, n)
    }

    override fun reset() {
        position = 0
    }
}

// ---------------------------------------------------------------------------
// Built-in demo music (procedural, 120 BPM, 8 bars, deterministic)
// ---------------------------------------------------------------------------

/**
 * A small procedural music loop generated locally: four-on-the-floor kick,
 * backbeat snare, eighth-note hi-hat, eighth-note bass line, sustained pad
 * chords (stereo detune) and a ping-pong sixteenth-note arpeggio. Progression:
 * Am – F – C – G, repeated twice (8 bars, 16 s at 120 BPM). Deterministic and
 * allocation-free in [read].
 */
class DemoSynthSource(private val sampleRate: Int) : SignalSource {

    private val loopSamples: Int = (16L * sampleRate).toInt()
    private val beatsPerSample: Float = 2f / sampleRate // 120 BPM = 2 beats per second

    private var sampleIndex: Long = 0L
    private var noiseState: Int = 0x1234ABCD
    private var prevHatNoise: Float = 0f

    // Am, F, C, G, Am, F, C, G (bass/chord roots, Hz)
    private val chordRoots = floatArrayOf(110.00f, 87.31f, 130.81f, 98.00f, 110.00f, 87.31f, 130.81f, 98.00f)
    // Third of each chord in semitones (minor for Am, major for F, C, G).
    private val chordThirds = floatArrayOf(3f, 4f, 4f, 4f, 3f, 4f, 4f, 4f)
    private val bassPattern = intArrayOf(0, 0, 7, 0, 0, 12, 7, 0)
    private val arpPattern = intArrayOf(12, 19, 24, 19, 12, 24, 19, 24, 12, 19, 24, 19, 12, 24, 31, 24)

    private val padFreqs = Array(8) { FloatArray(3) }
    private val bassFreqs = Array(8) { FloatArray(8) }
    private val arpFreqs = Array(8) { FloatArray(16) }

    init {
        require(sampleRate >= 8000) { "sampleRate too low" }
        for (bar in 0 until 8) {
            val root = chordRoots[bar]
            val third = chordThirds[bar]
            padFreqs[bar][0] = root * 2f
            padFreqs[bar][1] = root * 2f * semitone(third)
            padFreqs[bar][2] = root * 2f * semitone(7f)
            for (step in 0 until 8) {
                bassFreqs[bar][step] = root * semitone(bassPattern[step].toFloat())
            }
            for (step in 0 until 16) {
                arpFreqs[bar][step] = root * semitone(arpPattern[step].toFloat())
            }
        }
    }

    private fun semitone(s: Float): Float = 2f.pow(s / 12f)

    override fun reset() {
        sampleIndex = 0L
        noiseState = 0x1234ABCD
        prevHatNoise = 0f
    }

    override fun read(l: FloatArray, r: FloatArray, frames: Int) {
        var idx = sampleIndex
        var ns = noiseState
        var prevNoise = prevHatNoise
        val loop = loopSamples
        val bps = beatsPerSample

        for (i in 0 until frames) {
            val loopPos = (idx % loop).toInt()
            val beat = loopPos * bps
            val beatFloor = beat.toInt()
            val beatPhase = beat - beatFloor
            val bar = (beatFloor shr 2) and 7
            val beatInBar = beatFloor and 3
            val tBeat = beatPhase * 0.5f // seconds since the start of the current beat

            // Deterministic white noise (LCG).
            ns = ns * 1664525 + 1013904223
            val noise = ns * 4.656613e-10f

            // --- Kick: one per beat -------------------------------------------
            val kEnv = expF(-tBeat / 0.028f)
            val kPhase = TWO_PI_F * (46f * tBeat + 100f * 0.028f * (1f - kEnv))
            val kick = sinF(kPhase) * expF(-tBeat / 0.085f) * 0.42f

            // --- Snare / clap: beats 2 and 4 ----------------------------------
            var snare = 0f
            if (beatInBar == 1 || beatInBar == 3) {
                val sNoise = noise * expF(-tBeat / 0.055f) * 0.5f
                val sTone = sinF(TWO_PI_F * 185f * tBeat) * expF(-tBeat / 0.035f) * 0.5f
                snare = (sNoise + sTone) * 0.30f
            }

            // --- Eighth-note grid ---------------------------------------------
            val eighthPos = beat * 2f
            val eighthFloor = eighthPos.toInt()
            val eighthPhase = eighthPos - eighthFloor
            val eighthInBar = eighthFloor and 7
            val tEighth = eighthPhase * 0.25f

            // --- Hi-hat: every eighth, accent on off-beats --------------------
            val hp = noise - prevNoise
            prevNoise = noise
            val hatAccent = if ((eighthFloor and 1) == 1) 1.0f else 0.62f
            val hat = hp * expF(-tEighth / 0.016f) * 0.13f * hatAccent

            // --- Bass: eighth notes -------------------------------------------
            val bFreq = bassFreqs[bar][eighthInBar]
            val bFade = ((0.25f - tEighth) / 0.02f).coerceIn(0f, 1f)
            val bEnv = (1f - expF(-tEighth / 0.004f)) * expF(-tEighth / 0.14f) * bFade
            val bPhase = TWO_PI_F * bFreq * tEighth
            val bass = (sinF(bPhase) + 0.3f * sinF(2f * bPhase)) * bEnv * 0.30f

            // --- Pad: one sustained chord per bar, stereo detune --------------
            val tBar = (beatInBar + beatPhase) * 0.5f // 0..2 s
            val pFade = ((2.0f - tBar) / 0.25f).coerceIn(0f, 1f)
            val pEnv = (1f - expF(-tBar / 0.18f)) * pFade * 0.075f
            val pf0 = padFreqs[bar][0]
            val pf1 = padFreqs[bar][1]
            val pf2 = padFreqs[bar][2]
            val padL = (
                sinF(TWO_PI_F * pf0 * 0.9965f * tBar) +
                    sinF(TWO_PI_F * pf1 * 0.9965f * tBar) +
                    sinF(TWO_PI_F * pf2 * 0.9965f * tBar)
                ) * pEnv
            val padR = (
                sinF(TWO_PI_F * pf0 * 1.0035f * tBar) +
                    sinF(TWO_PI_F * pf1 * 1.0035f * tBar) +
                    sinF(TWO_PI_F * pf2 * 1.0035f * tBar)
                ) * pEnv

            // --- Arpeggio: sixteenth notes, ping-pong panning -----------------
            val sixteenthPos = beat * 4f
            val sixteenthFloor = sixteenthPos.toInt()
            val sixteenthPhase = sixteenthPos - sixteenthFloor
            val inBar16 = sixteenthFloor and 15
            val tSix = sixteenthPhase * 0.125f
            val aFreq = arpFreqs[bar][inBar16]
            val aFade = ((0.125f - tSix) / 0.012f).coerceIn(0f, 1f)
            val aEnv = (1f - expF(-tSix / 0.002f)) * expF(-tSix / 0.05f) * aFade
            val aPhase = TWO_PI_F * aFreq * tSix
            val arp = (sinF(aPhase) + 0.3f * sinF(2f * aPhase)) * aEnv * 0.16f
            val arpOnLeft = (sixteenthFloor and 1) == 0

            val center = kick + snare + bass
            val left = center + padL + hat * 0.72f + (if (arpOnLeft) arp * 0.9f else arp * 0.35f)
            val right = center + padR + hat * 1.08f + (if (arpOnLeft) arp * 0.35f else arp * 0.9f)

            // Gentle soft-knee limiter: output is bounded to +/-0.74.
            var outL = 0.74f * tanhF(left * 0.85f)
            var outR = 0.74f * tanhF(right * 0.85f)
            if (!outL.isFinite()) outL = 0f
            if (!outR.isFinite()) outR = 0f
            l[i] = outL
            r[i] = outR
            idx++
        }

        sampleIndex = idx
        noiseState = ns
        prevHatNoise = prevNoise
    }
}
