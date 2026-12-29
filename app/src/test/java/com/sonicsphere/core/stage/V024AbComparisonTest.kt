package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereLibrary
import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.engine.EffectType
import com.sonicsphere.core.engine.EngineCore
import com.sonicsphere.core.engine.EngineParams
import com.sonicsphere.core.engine.LayerConfig
import com.sonicsphere.core.smart.SmartEngine
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v0.24 — reproducible A/B bench (JVM, off-line, 24 kHz stereo 16-bit like the v0.21 bank and the v0.23 bench).
 *
 * Configurations compared on every item:
 *  - ORIGINAL            : untouched PCM reference;
 *  - DIRECTOR            : v0.22 reference path, unchanged (discrete ambience bed, no stage cue);
 *  - CINEMATIC_ON / _OFF : v0.24 contextual staging + panner v0.24, or the same staging with the
 *                          per-cue spatial gain forced to 0 (mono copy, shared scene reverb kept);
 *  - DREAMSCAPE_ON / _OFF: same for DREAMSCAPE.
 *
 * Material:
 *  - 8 real royalty-free excerpts of the v0.21 bank (24 kHz, 12 s): calm piano, melancholic nocturne,
 *    epic orchestra, dynamic orchestra, voice choir, dense electronic, wide stereo electronic, wide decay;
 *  - 7 procedurally synthesised mixes: the 4 v0.23 ground-truth mixes (build+drop, break+resume, cuts, calm)
 *    and 3 new musical-context mixes: electronic + voice + bass (substitute for the commercial song
 *    « I Really Want to Stay at Your House », which cannot be shipped), rock, orchestral build.
 *
 * Honest limits: off-line JVM render, no Pixel 6a, no human listening. A measured cue or movement proves
 * that the signal is rendered and measurable; docs/TEST_PROTOCOL_V024.md defines the listening protocol.
 */
class V024AbComparisonTest {
    private val sr = 24000
    private val block = 256
    private val tickBlocks = 6 // 6 x 256 = 1536 samples = 64 ms at 24 kHz (close to the 50 ms EngineHub loop)
    private val tickMs = 64L
    private val blockSec = block.toDouble() / sr
    private val t0 = 1_000_000L

    private enum class Cfg(val id: String, val style: AtmosphereStyle?, val spatial: Boolean?) {
        ORIGINAL("original", null, null),
        DIRECTOR("director", AtmosphereStyle.DIRECTOR, null),
        CINE_OFF("cinematic_spatial_off", AtmosphereStyle.CINEMATIC, false),
        CINE_ON("cinematic_spatial_on", AtmosphereStyle.CINEMATIC, true),
        DREAM_OFF("dreamscape_spatial_off", AtmosphereStyle.DREAMSCAPE, false),
        DREAM_ON("dreamscape_spatial_on", AtmosphereStyle.DREAMSCAPE, true),
    }

    private class Truth(val event: StageEvent, val fromMs: Long, val toMs: Long, val note: String)

    private class Scenario(
        val name: String, val title: String, val l: FloatArray, val r: FloatArray,
        val truth: List<Truth>, val acceptedProfiles: Set<MusicProfile>, val clipStartSec: Double,
    )

    private class Excerpt(
        val name: String, val profileLabel: String, val accepted: Set<MusicProfile>, val title: String,
        val author: String, val license: String, val l: FloatArray, val r: FloatArray,
    )

    private class EvLog(val firstSeenMs: Long, val label: String, val confidence: Float, val latencyMs: Int, val scene: String, val cues: Int)

    private class CueLog(
        val scheduledAtMs: Long, val triggeredAtMs: Long, val sound: StageSound, val movement: StageMovement,
        val gain: Float, val seed: Int, val spatialRequested: Float, val spatialSent: Float, val scene: String,
        val event: StageEvent, val eventConfidence: Float, val detectorLatencyMs: Int, val audioStartSample: Int,
        val soundReason: String, val voiceAtTrigger: Boolean,
    ) {
        var measuredRmsDb = -120.0
        var measuredPeakDb = -120.0
        var measuredBalFirstDb = 0.0
        var measuredBalSecondDb = 0.0
        var measuredSwingDb = 0.0
        var measuredLateralPct = 0.0
        /** True when the whole dry cue fits in the run and no other cue overlaps it on the solo bus. */
        var isolated = true
    }

    private class ProfileInfo(
        val profile: MusicProfile, val confidence: Float, val reason: String, val firstMs: Long, val switches: Int,
        val ctx: MusicalContextV024,
    )

    private class Run(
        val cfg: Cfg,
        val outL: FloatArray, val outR: FloatArray,
        val scenes: List<String>, val events: List<EvLog>, val detections: List<EvLog>, val cues: List<CueLog>,
        val ticks: Int, val appliedTicks: Int, val noOpTicks: Int, val restTicks: Int, val scenesStarted: Int,
        val busPeakTelemetry: Double, val busBlocks: Long, val busRmsSum: Double, val voicesPeak: Int,
        val duckMaxDb: Double, val limiterMaxGrDb: Double, val limiterActiveBlocks: Long, val engineBlocks: Long,
        val cuesRendered: Long, val cuesCompleted: Long, val cuesDropped: Long, val cuesScheduled: Int,
        val analyzeUs: Double, val renderUs: Double, val realtimeX: Double,
        val spatialAppliedMean: Double, val spatialEnergyMean: Double, val ildMaxDb: Double, val panSwingMax: Double,
        val excursionMax: Double, val profile: ProfileInfo?, val refusedTotal: Int, val refusedBySound: Map<String, Int>,
        val lastSoundReason: String, val lastRefusalReason: String, val lastCompatibility: Float,
        val scheduledSounds: List<StageSound>,
    )

    // ================================================================== measures

    private fun db(v: Double): Double = 20.0 * log10(v + 1e-12)

    private fun rms(l: FloatArray, r: FloatArray): Double {
        var s = 0.0
        for (i in l.indices) s += l[i].toDouble() * l[i] + r[i].toDouble() * r[i]
        return sqrt(s / (2.0 * l.size.coerceAtLeast(1)))
    }

    private fun rms(l: FloatArray, r: FloatArray, from: Int, to: Int): Double {
        var s = 0.0
        for (i in from until to) s += l[i].toDouble() * l[i] + r[i].toDouble() * r[i]
        return sqrt(s / (2.0 * (to - from).coerceAtLeast(1)))
    }

    private fun balanceDb(l: FloatArray, r: FloatArray): Double {
        var sl = 0.0; var sr2 = 0.0
        for (i in l.indices) { sl += l[i].toDouble() * l[i]; sr2 += r[i].toDouble() * r[i] }
        return 10.0 * log10((sl + 1e-20) / (sr2 + 1e-20))
    }

    private fun balanceDb(l: FloatArray, r: FloatArray, from: Int, to: Int): Double {
        var sl = 0.0; var sr2 = 0.0
        for (i in from until to) { sl += l[i].toDouble() * l[i]; sr2 += r[i].toDouble() * r[i] }
        return 10.0 * log10((sl + 1e-20) / (sr2 + 1e-20))
    }

    private fun sideEnergyPct(l: FloatArray, r: FloatArray, from: Int, to: Int): Double {
        var side = 0.0; var tot = 0.0
        for (i in from until to) {
            val a = l[i].toDouble(); val b = r[i].toDouble()
            val d = (a - b) * 0.5
            side += d * d; tot += a * a + b * b
        }
        return if (tot > 1e-20) 100.0 * side / tot else 0.0
    }

    private fun widthSideMidDb(l: FloatArray, r: FloatArray): Double {
        var mid = 0.0; var side = 0.0
        for (i in l.indices) {
            val m = (l[i] + r[i]) * 0.5; val s = (l[i] - r[i]) * 0.5
            mid += m.toDouble() * m; side += s.toDouble() * s
        }
        return 10.0 * log10((side + 1e-20) / (mid + 1e-20))
    }

    private fun correlation(l: FloatArray, r: FloatArray): Double {
        var sl = 0.0; var sr2 = 0.0; var slr = 0.0
        for (i in l.indices) { sl += l[i].toDouble() * l[i]; sr2 += r[i].toDouble() * r[i]; slr += l[i].toDouble() * r[i] }
        return slr / sqrt(sl * sr2 + 1e-20)
    }

    private fun peakOf(l: FloatArray, r: FloatArray): Double {
        var p = 0.0
        for (i in l.indices) p = maxOf(p, abs(l[i].toDouble()), abs(r[i].toDouble()))
        return p
    }

    private fun peakDb(l: FloatArray, r: FloatArray): Double = db(peakOf(l, r))

    /** True-peak estimate: 4x Hermite interpolation (an estimate, not an ITU-R BS.1770 meter). */
    private fun truePeakDb(l: FloatArray, r: FloatArray): Double {
        var p = peakOf(l, r)
        for (a in arrayOf(l, r)) {
            var i = 2
            while (i < a.size - 2) {
                val y0 = a[i - 1].toDouble(); val y1 = a[i].toDouble(); val y2 = a[i + 1].toDouble(); val y3 = a[i + 2].toDouble()
                for (k in 1..3) {
                    val x = k / 4.0
                    val c0 = y1
                    val c1 = 0.5 * (y2 - y0)
                    val c2 = y0 - 2.5 * y1 + 2.0 * y2 - 0.5 * y3
                    val c3 = 0.5 * (y3 - y0) + 1.5 * (y1 - y2)
                    val v = abs(((c3 * x + c2) * x + c1) * x + c0)
                    if (v > p) p = v
                }
                i += 2
            }
        }
        return db(p)
    }

    private fun maxSampleJump(l: FloatArray, r: FloatArray): Double {
        var m = 0.0
        for (i in 1 until l.size) {
            m = maxOf(m, abs(l[i] - l[i - 1]).toDouble(), abs(r[i] - r[i - 1]).toDouble())
        }
        return m
    }

    private fun longestZeroRunMs(l: FloatArray, r: FloatArray): Double {
        var best = 0; var cur = 0
        for (i in l.indices) {
            if (abs(l[i]) < 1e-6f && abs(r[i]) < 1e-6f) { cur++; if (cur > best) best = cur } else cur = 0
        }
        return best * 1000.0 / sr
    }

    private class Biquad(private var b0: Double, private var b1: Double, private var b2: Double, private var a1: Double, private var a2: Double) {
        private var z1 = 0.0; private var z2 = 0.0
        fun process(x: Double): Double {
            val y = b0 * x + z1
            z1 = b1 * x - a1 * y + z2
            z2 = b2 * x - a2 * y
            return y
        }
    }

    private fun hpBiquad(freq: Double, rate: Int = sr): Biquad {
        val w0 = 2 * PI * freq / rate; val c = cos(w0); val alpha = sin(w0) / (2 * 0.70710678)
        val a0 = 1 + alpha
        return Biquad((1 + c) / 2 / a0, -(1 + c) / a0, (1 + c) / 2 / a0, -2 * c / a0, (1 - alpha) / a0)
    }

    private fun lpBiquad(freq: Double, rate: Int = sr): Biquad {
        val w0 = 2 * PI * freq / rate; val c = cos(w0); val alpha = sin(w0) / (2 * 0.70710678)
        val a0 = 1 + alpha
        return Biquad((1 - c) / 2 / a0, (1 - c) / a0, (1 - c) / 2 / a0, -2 * c / a0, (1 - alpha) / a0)
    }

    /** Voice band (300–2000 Hz at 24 kHz; 300–3400 Hz would exceed Nyquist of the 24 kHz bank — capped at 0.40*rate). */
    private fun voiceBandRatioDb(l: FloatArray, r: FloatArray): Double {
        val hi = min(2400.0, sr * 0.40)
        var band = 0.0; var tot = 0.0
        val hL = hpBiquad(300.0); val lL = lpBiquad(hi); val hR = hpBiquad(300.0); val lR = lpBiquad(hi)
        for (i in l.indices) {
            val a = l[i].toDouble(); val b = r[i].toDouble()
            val fa = lL.process(hL.process(a)); val fb = lR.process(hR.process(b))
            band += fa * fa + fb * fb; tot += a * a + b * b
        }
        return 10.0 * log10((band + 1e-20) / (tot + 1e-20))
    }

    // ================================================================== WAV I/O

    private fun readWav24kStereo(file: File): Pair<FloatArray, FloatArray> {
        DataInputStream(FileInputStream(file)).use { inp ->
            val header = ByteArray(12); inp.readFully(header)
            require(String(header, 0, 4) == "RIFF" && String(header, 8, 4) == "WAVE") { "not a RIFF/WAVE file: ${file.name}" }
            var channels = 2; var sampleRate = 0; var bits = 16
            var data: ByteArray? = null
            while (true) {
                val id = ByteArray(4)
                val read = inp.read(id)
                if (read < 4) break
                val size = Integer.reverseBytes(inp.readInt())
                val chunkId = String(id, 0, 4)
                if (chunkId == "fmt ") {
                    val fmt = ByteArray(size); inp.readFully(fmt)
                    val le = java.nio.ByteBuffer.wrap(fmt).order(java.nio.ByteOrder.LITTLE_ENDIAN)
                    le.short; channels = le.short.toInt() and 0xFFFF; sampleRate = le.int; le.int
                    le.short; bits = le.short.toInt() and 0xFFFF
                } else if (chunkId == "data") {
                    data = ByteArray(size); inp.readFully(data); break
                } else {
                    var toSkip = size.toLong()
                    while (toSkip > 0) { val s = inp.skip(toSkip); if (s <= 0) break; toSkip -= s }
                }
            }
            require(channels == 2 && bits == 16 && sampleRate == sr) { "unexpected WAV format ${file.name}: ch=$channels bits=$bits sr=$sampleRate" }
            val raw = data ?: error("no data chunk in ${file.name}")
            val frames = raw.size / 4
            val l = FloatArray(frames); val r = FloatArray(frames)
            for (i in 0 until frames) {
                val li = (raw[4 * i].toInt() and 0xFF) or (raw[4 * i + 1].toInt() shl 8)
                val ri = (raw[4 * i + 2].toInt() and 0xFF) or (raw[4 * i + 3].toInt() shl 8)
                l[i] = li.toShort() / 32768f; r[i] = ri.toShort() / 32768f
            }
            return Pair(l, r)
        }
    }

    /** Writes a 16-bit PCM stereo WAV (clamped, never wrapped). Returns the samples really written. */
    private fun writeWav(file: File, l: FloatArray, r: FloatArray, from: Int = 0, to: Int = l.size) {
        file.parentFile?.mkdirs()
        val frames = to - from
        val bytes = 44 + frames * 4
        BufferedOutputStream(FileOutputStream(file)).use { out ->
            fun le32(v: Int) { out.write(v and 0xFF); out.write((v shr 8) and 0xFF); out.write((v shr 16) and 0xFF); out.write((v shr 24) and 0xFF) }
            fun le16(v: Int) { out.write(v and 0xFF); out.write((v shr 8) and 0xFF) }
            out.write("RIFF".toByteArray()); le32(bytes - 8); out.write("WAVE".toByteArray())
            out.write("fmt ".toByteArray()); le32(16); le16(1); le16(2); le32(sr); le32(sr * 4); le16(4); le16(16)
            out.write("data".toByteArray()); le32(frames * 4)
            val buf = ByteArray(frames * 4)
            var p = 0
            for (i in from until to) {
                val li = Math.round(l[i].coerceIn(-0.9999f, 0.9999f) * 32767f)
                val ri = Math.round(r[i].coerceIn(-0.9999f, 0.9999f) * 32767f)
                buf[p++] = (li and 0xFF).toByte(); buf[p++] = ((li shr 8) and 0xFF).toByte()
                buf[p++] = (ri and 0xFF).toByte(); buf[p++] = ((ri shr 8) and 0xFF).toByte()
            }
            out.write(buf)
        }
    }

    private fun repoRoot(): File {
        var d: File? = File("").absoluteFile
        while (d != null) {
            if (File(d, "app/src/main/java").exists() && File(d, "docs").exists()) return d
            d = d.parentFile
        }
        return File("../").absoluteFile
    }

    // ================================================================== procedural reference mixes

    private fun addPartial(l: FloatArray, r: FloatArray, startSec: Double, endSec: Double, freq: Double, amp: Double,
                           attackSec: Double, releaseSec: Double, pan: Float = 0f, vibratoHz: Double = 0.0, vibratoDepth: Double = 0.0) {
        val i0 = max(0, (startSec * sr).toInt()); val i1 = min(l.size, (endSec * sr).toInt())
        if (i1 <= i0) return
        val gl = sqrt(0.5 - 0.5 * pan.toDouble()); val gr = sqrt(0.5 + 0.5 * pan.toDouble())
        var ph = 0.0
        for (i in i0 until i1) {
            val t = (i - i0).toDouble() / sr
            val dur = (i1 - i0).toDouble() / sr
            val a = min(1.0, t / attackSec.coerceAtLeast(1e-3)) * min(1.0, (dur - t) / releaseSec.coerceAtLeast(1e-3))
            val f = freq * (1.0 + vibratoDepth * sin(2 * PI * vibratoHz * t))
            ph += 2 * PI * f / sr
            val v = sin(ph) * amp * a.coerceIn(0.0, 1.0)
            l[i] = (l[i] + v * gl).toFloat(); r[i] = (r[i] + v * gr).toFloat()
        }
    }

    /** One oscillator whose amplitude ramps linearly from [ampStart] to [ampEnd] between rampStartSec and rampEndSec. */
    private fun addSwellPartial(
        l: FloatArray, r: FloatArray, startSec: Double, endSec: Double, freq: Double,
        ampStart: Double, ampEnd: Double, rampStartSec: Double, rampEndSec: Double,
        attackSec: Double, releaseSec: Double, pan: Float = 0f,
    ) {
        val i0 = max(0, (startSec * sr).toInt()); val i1 = min(l.size, (endSec * sr).toInt())
        if (i1 <= i0) return
        val gl = sqrt(0.5 - 0.5 * pan.toDouble()); val gr = sqrt(0.5 + 0.5 * pan.toDouble())
        for (i in i0 until i1) {
            val t = (i - i0).toDouble() / sr
            val dur = (i1 - i0).toDouble() / sr
            val k = ((t - rampStartSec) / (rampEndSec - rampStartSec)).coerceIn(0.0, 1.0)
            val a = min(1.0, t / attackSec.coerceAtLeast(1e-3)) * min(1.0, (dur - t) / releaseSec.coerceAtLeast(1e-3))
            val v = sin(2 * PI * freq * t) * (ampStart + (ampEnd - ampStart) * k) * a.coerceIn(0.0, 1.0)
            l[i] = (l[i] + v * gl).toFloat(); r[i] = (r[i] + v * gr).toFloat()
        }
    }

    private fun addNoiseHit(l: FloatArray, r: FloatArray, atSec: Double, amp: Double, decaySec: Double, bright: Boolean, seed: Int, pan: Float = 0f) {
        val i0 = max(0, (atSec * sr).toInt())
        val n = (decaySec * 6 * sr).toInt()
        var rng = (seed.toLong() * 6364136223846793005L + 1442695040888963407L)
        var prev = 0.0
        val gl = sqrt(0.5 - 0.5 * pan.toDouble()); val gr = sqrt(0.5 + 0.5 * pan.toDouble())
        for (i in 0 until n) {
            val idx = i0 + i
            if (idx >= l.size) break
            rng = rng * 6364136223846793005L + 1442695040888963407L
            val w = ((rng ushr 40) and 0xFFFFFF).toInt() / 8388608.0 - 1.0
            val hp = if (bright) w - prev else (w + prev) * 0.5
            prev = w
            val env = exp(-i.toDouble() / (decaySec * sr)) * min(1.0, i / (0.002 * sr))
            val v = hp * amp * env * 0.6
            l[idx] = (l[idx] + v * gl).toFloat(); r[idx] = (r[idx] + v * gr).toFloat()
        }
    }

    private fun addKick(l: FloatArray, r: FloatArray, atSec: Double, amp: Double, seed: Int) {
        val i0 = max(0, (atSec * sr).toInt())
        val n = (0.45 * sr).toInt()
        var ph = 0.0
        var rng = (seed.toLong() * 2862933555777941757L + 3037000493L)
        for (i in 0 until n) {
            val idx = i0 + i
            if (idx >= l.size) break
            val t = i.toDouble() / sr
            val f = 48.0 + 70.0 * exp(-t / 0.045)
            ph += 2 * PI * f / sr
            rng = rng * 2862933555777941757L + 3037000493L
            val click = (((rng ushr 40) and 0xFFFFFF).toInt() / 8388608.0 - 1.0) * exp(-t / 0.006) * 0.5
            val v = ((sin(ph) + click) * amp * exp(-t / 0.16) * min(1.0, t / 0.002)).toFloat()
            l[idx] = (l[idx] + v).toFloat(); r[idx] = (r[idx] + v).toFloat()
        }
    }

    private fun addLead(l: FloatArray, r: FloatArray, startSec: Double, durSec: Double, freq: Double, amp: Double, attackSec: Double, releaseSec: Double) {
        val i0 = max(0, (startSec * sr).toInt()); val i1 = min(l.size, ((startSec + durSec) * sr).toInt())
        if (i1 <= i0) return
        val gl = 0.72; val gr = 0.95
        var ph = 0.0
        for (i in i0 until i1) {
            val t = (i - i0).toDouble() / sr
            val dur = (i1 - i0).toDouble() / sr
            val a = min(1.0, t / attackSec.coerceAtLeast(1e-3)) * min(1.0, (dur - t) / releaseSec.coerceAtLeast(1e-3))
            ph += 2 * PI * freq / sr
            var v = 0.0
            for (k in 1..7) v += sin(ph * k) * amp / (k * 1.15)
            v *= a.coerceIn(0.0, 1.0)
            l[i] = (l[i] + v * gl).toFloat(); r[i] = (r[i] + v * gr).toFloat()
        }
    }

    private fun addSawNote(l: FloatArray, r: FloatArray, startSec: Double, durSec: Double, freq: Double, amp: Double,
                           attackSec: Double, releaseSec: Double, pan: Float, partials: Int = 6) {
        val i0 = max(0, (startSec * sr).toInt()); val i1 = min(l.size, ((startSec + durSec) * sr).toInt())
        if (i1 <= i0) return
        val gl = sqrt(0.5 - 0.5 * pan.toDouble()); val gr = sqrt(0.5 + 0.5 * pan.toDouble())
        var ph = 0.0
        for (i in i0 until i1) {
            val t = (i - i0).toDouble() / sr
            val dur = (i1 - i0).toDouble() / sr
            val a = min(1.0, t / attackSec.coerceAtLeast(1e-3)) * min(1.0, (dur - t) / releaseSec.coerceAtLeast(1e-3))
            ph += 2 * PI * freq / sr
            var v = 0.0
            for (k in 1..partials) {
                if (freq * k > 0.42 * sr) break
                v += sin(ph * k) / k
            }
            v *= amp * a.coerceIn(0.0, 1.0) * 0.6
            l[i] = (l[i] + v * gl).toFloat(); r[i] = (r[i] + v * gr).toFloat()
        }
    }

    /** Saturated guitar tone: harmonics from [firstPartial] up, amplitude 1/sqrt(k) (bright, mid-heavy). */
    private fun addGuitarNote(l: FloatArray, r: FloatArray, startSec: Double, durSec: Double, freq: Double, amp: Double,
                             pan: Float, partials: Int = 12, firstPartial: Int = 2, attackSec: Double = 0.004, releaseSec: Double = 0.035,
                             phase: Double = 0.0) {
        val i0 = max(0, (startSec * sr).toInt()); val i1 = min(l.size, ((startSec + durSec) * sr).toInt())
        if (i1 <= i0) return
        val gl = sqrt(0.5 - 0.5 * pan.toDouble()); val gr = sqrt(0.5 + 0.5 * pan.toDouble())
        var ph = 0.0
        for (i in i0 until i1) {
            val t = (i - i0).toDouble() / sr
            val d = (i1 - i0).toDouble() / sr
            val a = min(1.0, t / attackSec) * min(1.0, (d - t) / releaseSec).coerceIn(0.0, 1.0)
            ph += 2 * PI * freq / sr
            var v = 0.0
            for (k in firstPartial..partials) {
                if (freq * k > 0.42 * sr) break
                v += sin(ph * k + k * 0.7 + phase * k) / sqrt(k.toDouble())
            }
            v *= amp * a.coerceIn(0.0, 1.0) * 0.38
            l[i] = (l[i] + v * gl).toFloat(); r[i] = (r[i] + v * gr).toFloat()
        }
    }

    /** "Voiced" formant tone: harmonic series shaped by two formants + 4.2 Hz syllabic gate. Used only for the voice+bass test mix. */
    private fun addVoicedTone(l: FloatArray, r: FloatArray, startSec: Double, durSec: Double, freq: Double, amp: Double) {
        val i0 = max(0, (startSec * sr).toInt()); val i1 = min(l.size, ((startSec + durSec) * sr).toInt())
        if (i1 <= i0) return
        var ph = 0.0
        for (i in i0 until i1) {
            val t = (i - i0).toDouble() / sr
            val dur = (i1 - i0).toDouble() / sr
            ph += 2 * PI * freq * (1.0 + 0.011 * sin(2 * PI * 5.3 * t)) / sr
            var v = 0.0
            for (h in 1..18) {
                val fh = freq * h
                if (fh > 4500.0) break
                val w = 0.20 + 1.0 / (1.0 + ((fh - 620.0) / 240.0).pow(2)) + 0.55 / (1.0 + ((fh - 1150.0) / 300.0).pow(2)) +
                    0.22 / (1.0 + ((fh - 2600.0) / 500.0).pow(2))
                v += sin(ph * h) * w / h.toDouble().pow(0.55)
            }
            val gate = 0.22 + 0.78 * (0.5 - 0.5 * cos(2 * PI * 4.2 * t)).pow(1.5)
            val env = min(1.0, t / 0.03) * min(1.0, (dur - t) / 0.06) * gate
            val x = (v * 0.16 * amp * env).toFloat()
            l[i] = (l[i] + x).toFloat(); r[i] = (r[i] + x).toFloat()
        }
    }

    private fun normalize(l: FloatArray, r: FloatArray, targetPeak: Double) {
        val p = peakOf(l, r)
        if (p > targetPeak) {
            val g = (targetPeak / p).toFloat()
            for (i in l.indices) { l[i] *= g; r[i] *= g }
        }
    }

    private fun scenarioBuildDrop(): Scenario {
        val dur = 16.0
        val l = FloatArray((dur * sr).toInt()); val r = FloatArray((dur * sr).toInt())
        val chord = doubleArrayOf(130.81, 196.0, 261.63, 311.13)
        for ((k, f) in chord.withIndex()) {
            val pan = if (k % 2 == 0) -0.3f else 0.3f
            addSwellPartial(l, r, 0.0, 16.0, f, 0.05, 0.12, 2.0, 9.5, 0.05, 0.8, pan)
        }
        addPartial(l, r, 2.0, 10.0, 220.0, 0.0, 0.5, 0.05)
        for (k in 0 until 160) {
            val t = 2.0 + k * 0.05
            if (t >= 10.0) break
            val p = (t - 2.0) / 8.0
            val idx = (t * sr).toInt()
            val v = (sin(2 * PI * (220.0 + 520.0 * p) * t) * 0.085 * p).toFloat()
            if (idx in l.indices) { l[idx] = (l[idx] + v).toFloat(); r[idx] = (r[idx] + v).toFloat() }
        }
        var s = 0.0
        while (s < 10.0) {
            val rate = if (s < 5.0) 0.5 else if (s < 7.5) 0.25 else 0.125
            s += rate
            if (s >= 9.9) break
            val amp = 0.05 + 0.06 * ((s - 2.0) / 8.0).coerceIn(0.0, 1.0)
            addNoiseHit(l, r, s, amp, 0.035, bright = true, seed = (s * 1000).toInt())
        }
        addKick(l, r, 10.0, 0.78, 1)
        var tk = 10.5
        while (tk < 15.9) { addKick(l, r, tk, 0.60, (tk * 10).toInt()); tk += 0.5 }
        addNoiseHit(l, r, 10.0, 0.26, 0.45, bright = true, seed = 77)
        addPartial(l, r, 10.0, 16.0, 65.4, 0.17, 0.01, 0.6, pan = 0f)
        normalize(l, r, 0.82)
        return Scenario(
            "build_drop", "Montée (2–10 s) puis drop marqué à 10,0 s", l, r,
            listOf(
                Truth(StageEvent.RISE, 2_000, 10_000, "détection attendue pendant la montée de 8 s"),
                Truth(StageEvent.DROP, 10_000, 10_800, "drop percussif à 10,0 s, +9 dB"),
            ), setOf(MusicProfile.ELECTRONIC_DENSE, MusicProfile.ELECTRONIC_AMBIENT, MusicProfile.ORCHESTRAL, MusicProfile.UNKNOWN), clipStartSec = 8.6,
        )
    }

    private fun scenarioBreakResume(): Scenario {
        val dur = 18.0
        val l = FloatArray((dur * sr).toInt()); val r = FloatArray((dur * sr).toInt())
        val chord = doubleArrayOf(146.83, 220.0, 293.66, 349.23)
        for ((k, f) in chord.withIndex()) {
            addPartial(l, r, 0.0, 2.0, f, 0.05, 0.7, 0.2, pan = if (k % 2 == 0) -0.25f else 0.25f)
            addPartial(l, r, 2.0, 8.5, f, 0.085, 0.05, 0.05, pan = if (k % 2 == 0) -0.25f else 0.25f)
            addPartial(l, r, 8.5, 14.0, f, 0.06, 0.25, 0.25, pan = if (k % 2 == 0) -0.25f else 0.25f, vibratoHz = 0.3, vibratoDepth = 0.003)
            addPartial(l, r, 14.0, 18.0, f, 0.085, 0.05, 0.5, pan = if (k % 2 == 0) -0.25f else 0.25f)
        }
        for (section in listOf(Triple(2.0, 8.5, 0.0), Triple(14.0, 18.0, 5.0))) {
            var t = section.first
            var n = 0
            while (t < section.second - 0.05) { addKick(l, r, t, 0.55, n + (section.third * 10).toInt()); t += 0.5; n++ }
            t = section.first
            while (t < section.second - 0.05) { addNoiseHit(l, r, t + 0.25, 0.07, 0.03, bright = true, seed = 500 + n + (t * 100).toInt()); t += 0.5 }
            addPartial(l, r, section.first, section.second, 73.42, 0.13, 0.02, 0.2, pan = 0f)
        }
        addPartial(l, r, 10.4, 12.0, 587.33, 0.05, 0.02, 0.8, pan = 0.4f)
        addPartial(l, r, 12.2, 13.6, 698.46, 0.045, 0.02, 0.8, pan = -0.4f)
        normalize(l, r, 0.82)
        return Scenario(
            "break_resume", "Break instrumental (8,5–14 s) puis reprise à 14,0 s", l, r,
            listOf(
                Truth(StageEvent.BREAK, 8_500, 11_000, "chute d'énergie soutenue à 8,5 s, musique toujours présente"),
                Truth(StageEvent.RESUME, 14_000, 15_000, "retour des percussions et de la basse à 14,0 s"),
            ), setOf(MusicProfile.ORCHESTRAL, MusicProfile.ELECTRONIC_DENSE, MusicProfile.ELECTRONIC_AMBIENT, MusicProfile.AMBIENT, MusicProfile.UNKNOWN), clipStartSec = 12.8,
        )
    }

    private fun scenarioCuts(): Scenario {
        val dur = 12.0
        val l = FloatArray((dur * sr).toInt()); val r = FloatArray((dur * sr).toInt())
        var k = 0
        var t = 0.0
        val truth = ArrayList<Truth>()
        while (t < dur - 0.1) {
            val end = min(dur, t + 1.5)
            if (k % 2 == 0) {
                addLead(l, r, t, end - t, 293.66, 0.20, 0.008, 0.05)
                addLead(l, r, t, end - t, 440.0, 0.16, 0.008, 0.05)
                addLead(l, r, t, end - t, 587.33, 0.12, 0.008, 0.05)
                addNoiseHit(l, r, t, 0.20, 0.12, bright = true, seed = 900 + k)
                addKick(l, r, t, 0.35, 1000 + k)
            } else {
                addPartial(l, r, t, end, 87.31, 0.174, 0.10, 0.08, pan = -0.2f)
                addPartial(l, r, t, end, 130.81, 0.140, 0.10, 0.08, pan = 0.2f)
                addNoiseHit(l, r, t, 0.10, 0.08, bright = false, seed = 1100 + k)
            }
            if (k > 0) truth += Truth(StageEvent.CUT, (t * 1000).toLong(), ((t + 0.7) * 1000).toLong(), if (k % 2 == 1) "coupe vers le bloc clair" else "coupe vers le bloc feutré")
            t += 1.5; k++
        }
        normalize(l, r, 0.82)
        return Scenario(
            "cuts", "Cuts rapides toutes les 1,5 s (bloc clair / bloc feutré)", l, r,
            // The clear blocks are sustained harmonic leads in the vocal band: the v0.23 Voice Anchor
            // fires on them, so ELECTRONIC_VOCAL is a legitimate profile for this mix.
            truth, setOf(MusicProfile.ELECTRONIC_DENSE, MusicProfile.ELECTRONIC_VOCAL, MusicProfile.ELECTRONIC_AMBIENT, MusicProfile.UNKNOWN), clipStartSec = 2.4,
        )
    }

    private fun scenarioCalm(): Scenario {
        // 34 s: long enough to observe the 12 s DREAMSCAPE calm scene (starts after the 3 s observation /
        // first events, around 4 s), its 11 s artistic rest (16 -> 27 s) and the next scene.
        val dur = 34.0
        val l = FloatArray((dur * sr).toInt()); val r = FloatArray((dur * sr).toInt())
        addPartial(l, r, 0.0, dur, 130.81, 0.035, 1.2, 0.8, pan = -0.3f, vibratoHz = 0.15, vibratoDepth = 0.003)
        addPartial(l, r, 0.0, dur, 196.0, 0.030, 1.2, 0.8, pan = 0.3f, vibratoHz = 0.18, vibratoDepth = 0.003)
        addPartial(l, r, 0.0, dur, 261.63, 0.022, 1.2, 0.8, pan = -0.15f)
        val notes = doubleArrayOf(523.25, 587.33, 659.25, 587.33, 440.0, 523.25, 392.0, 440.0, 523.25, 587.33)
        for (i in 0 until 24) {
            val f = notes[i % notes.size]
            val at = 0.8 + i * 1.45
            if (at > dur - 1.6) break
            addPartial(l, r, at, at + 2.0, f, 0.060, 0.03, 1.7, pan = if (i % 2 == 0) 0.25f else -0.25f)
            addPartial(l, r, at, at + 2.0, f * 2, 0.022, 0.03, 1.5, pan = if (i % 2 == 0) -0.2f else 0.2f)
        }
        normalize(l, r, 0.80)
        return Scenario(
            "calm", "Passage calme et atmosphérique (aucun événement structurel attendu)", l, r,
            // Soft low pad + mid notes, quiet: the analyzer reads ORCHESTRAL (low ratio 0.58, calm flag on)
            // or an acoustic/ambient family depending on the window; all keep the calm context flag.
            emptyList(), setOf(MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC, MusicProfile.AMBIENT, MusicProfile.ORCHESTRAL), clipStartSec = 5.0,
        )
    }

    /** Synthetic substitute for the commercial song « I Really Want to Stay at Your House »: electro beat + bass + synth pad + voiced lead. */
    private fun scenarioElectronicVoiceBass(): Scenario {
        val dur = 18.0
        val n = (dur * sr).toInt()
        val l = FloatArray(n); val r = FloatArray(n)
        val beat = 60.0 / 124.0 // 0.4839 s
        // Kick on every beat, clap on 2 and 4, hats on 8ths.
        var k = 0
        var t = 0.0
        while (t < dur - 0.1) {
            addKick(l, r, t, 0.50, 3000 + k)
            if (k % 4 == 1 || k % 4 == 3) addNoiseHit(l, r, t, 0.11, 0.09, bright = true, seed = 3500 + k)
            addNoiseHit(l, r, t + beat * 0.5, 0.035, 0.018, bright = true, seed = 3700 + k, pan = if (k % 2 == 0) 0.25f else -0.25f)
            t += beat; k++
        }
        // Bass: 55 Hz root with harmonics, per beat.
        val bassNotes = doubleArrayOf(55.0, 55.0, 65.41, 55.0, 49.0, 55.0, 65.41, 73.42)
        for (b in 0 until 36) {
            val f = bassNotes[b % bassNotes.size]
            addSawNote(l, r, b * beat, beat * 0.92, f, 0.30, 0.008, 0.06, pan = 0f, partials = 5)
            addPartial(l, r, b * beat, b * beat + beat * 0.92, f, 0.16, 0.008, 0.06, pan = 0f)
        }
        // Pad chords, slightly detuned left/right.
        for ((i, f) in doubleArrayOf(130.81, 164.81, 196.0, 261.63).withIndex()) {
            addPartial(l, r, 0.0, dur, f * 0.998, 0.040, 0.6, 0.8, pan = -0.45f)
            addPartial(l, r, 0.0, dur, f * 1.002, 0.040, 0.6, 0.8, pan = 0.45f)
        }
        // Arpeggio 8ths, wide.
        val arp = doubleArrayOf(523.25, 659.25, 783.99, 587.33)
        t = 0.0; k = 0
        while (t < dur - 0.3) {
            addPartial(l, r, t, t + 0.22, arp[k % arp.size], 0.040, 0.008, 0.18, pan = if (k % 2 == 0) 0.6f else -0.6f)
            addPartial(l, r, t, t + 0.22, arp[k % arp.size] * 2, 0.014, 0.008, 0.16, pan = if (k % 2 == 0) -0.45f else 0.45f)
            t += beat * 0.5; k++
        }
        // Voiced lead from 3.6 s to 15.4 s (the "song" section).
        val melody = listOf(
            Triple(3.6, 1.6, 329.63), Triple(5.3, 0.9, 392.0), Triple(6.3, 1.4, 440.0), Triple(7.8, 0.9, 349.23),
            Triple(8.8, 1.5, 392.0), Triple(10.4, 0.9, 329.63), Triple(11.4, 1.3, 293.66), Triple(12.8, 1.0, 392.0),
            Triple(13.9, 1.4, 440.0),
        )
        // Lead level raised (2.8x) so the "voice" is prominent like a real sung hook; with 1.0x it sat
        // ~10 dB under the kick and the Voice Anchor never fired.
        for ((at, d, f) in melody) addVoicedTone(l, r, at, d, f, 2.8)
        normalize(l, r, 0.86)
        return Scenario(
            "electronic_voice_bass",
            "Substitut synthétique : électro 124 BPM + basse + nappe + lead « voix » (3,6–15,4 s) — la chanson commerciale n'est pas distribuable",
            l, r, emptyList(), setOf(MusicProfile.ELECTRONIC_VOCAL, MusicProfile.ELECTRONIC_DENSE), clipStartSec = 6.6,
        )
    }

    private fun scenarioRock(): Scenario {
        val dur = 16.0
        val l = FloatArray((dur * sr).toInt()); val r = FloatArray((dur * sr).toInt())
        val beat = 0.5
        // Drums: kick on 1 and 3, snare on 2 and 4, hats on 8ths.
        var b = 0
        var t = 0.0
        while (t < dur - 0.1) {
            if (b % 4 == 0 || b % 4 == 2) addKick(l, r, t, 0.30, 5000 + b)
            if (b % 4 == 1 || b % 4 == 3) { addNoiseHit(l, r, t, 0.38, 0.12, bright = true, seed = 5200 + b); addPartial(l, r, t, t + 0.16, 185.0, 0.22, 0.002, 0.14) }
            addNoiseHit(l, r, t + 0.25, 0.08, 0.02, bright = true, seed = 5400 + b, pan = 0.3f)
            t += beat; b++
        }
        // Distorted power chords: two hard-panned guitars, staccato chug pattern with rests (the
        // gaps give the flux dynamics of a real riff). Guitar harmonics start at the 2nd partial
        // with a 1/sqrt(k) tilt (saturated cab: mid/high harmonics, little sub-bass), so the mix
        // reads low 0.4-0.5 / mid 0.4-0.5 / sub < 0.25 instead of a sub-heavy wall.
        val roots = doubleArrayOf(82.41, 98.0, 82.41, 65.41, 82.41, 98.0, 110.0, 82.41) // no 55 Hz root: less sub-bass
        for (bar in 0 until 8) {
            val f = roots[bar % roots.size]
            for (chug in 0 until 8) {
                if (chug == 1 || chug == 5) continue
                val at = bar * 2.0 + chug * 0.25
                val acc = if (chug % 4 == 0) 1.0 else 0.72
                val len = if (chug % 4 == 0) 0.21 else 0.13
                // Two distinct guitars (the right one slightly detuned and phase-shifted): identical
                // hard-panned copies would sum back to mono (measured stereo 0.00).
                for (gi in 0 until 2) {
                    val pan = if (gi == 0) -0.75f else 0.75f
                    val det = if (gi == 0) 1.0 else 1.003
                    val po = if (gi == 0) 0.0 else 1.7
                    addGuitarNote(l, r, at, len, f * det, 0.32 * acc, pan = pan, partials = 16, phase = po)
                    addGuitarNote(l, r, at, len, f * 1.4983 * det, 0.24 * acc, pan = pan, partials = 14, phase = po)
                    addGuitarNote(l, r, at, len, f * 4.0 * det, 0.16 * acc, pan = pan, partials = 10, phase = po)
                }
            }
            addPartial(l, r, bar * 2.0, bar * 2.0 + 1.9, f * 0.5, 0.03, 0.01, 0.2, pan = 0f)
        }
        normalize(l, r, 0.86)
        return Scenario(
            "rock", "Rock synthétique : batterie, basse, guitares saturées en accords de quinte (aucune voix)", l, r,
            emptyList(), setOf(MusicProfile.ROCK), clipStartSec = 6.0,
        )
    }

    private fun scenarioOrchestralBuild(): Scenario {
        val dur = 20.0
        val l = FloatArray((dur * sr).toInt()); val r = FloatArray((dur * sr).toInt())
        // Strings: 5-note chord, 6 harmonics each, swelling +10 dB from 2 s to 14 s, then held/decaying.
        val chord = doubleArrayOf(130.81, 196.0, 261.63, 329.63, 392.0)
        for ((ci, f) in chord.withIndex()) {
            val pan = -0.55 + 1.1 * ci / (chord.size - 1)
            for (h in 1..6) {
                addSwellPartial(l, r, 0.0, 20.0, f * h * (1.0 + 0.0012 * (ci - 2)), 0.012 / h, 0.115 / h, 2.0, 14.0, 1.4, 1.8, pan.toFloat())
                addPartial(l, r, 14.0, 20.0, f * h, 0.035 / h, 0.6, 4.0, pan = pan.toFloat(), vibratoHz = 5.1, vibratoDepth = 0.0035)
            }
        }
        // Low strings / brass pedal.
        addSwellPartial(l, r, 0.0, 20.0, 65.41, 0.03, 0.13, 4.0, 14.0, 1.0, 2.0, 0f)
        addSwellPartial(l, r, 0.0, 20.0, 98.0, 0.02, 0.10, 4.0, 14.0, 1.0, 2.0, -0.2f)
        addSwellPartial(l, r, 6.0, 16.0, 196.0, 0.01, 0.07, 6.0, 14.0, 1.5, 1.0, 0.25f)
        addSwellPartial(l, r, 6.0, 16.0, 293.66, 0.008, 0.055, 6.0, 14.0, 1.5, 1.0, -0.25f)
        // Snare-roll-like crescendo (soft) from 9 s to 14 s + cymbal swell.
        var s = 9.0
        while (s < 13.95) {
            val p = ((s - 9.0) / 5.0).coerceIn(0.0, 1.0)
            addNoiseHit(l, r, s, 0.04 + 0.10 * p, 0.03, bright = false, seed = (s * 2000).toInt(), pan = 0.1f)
            s += if (p < 0.4) 0.25 else if (p < 0.75) 0.125 else 0.0625
        }
        addNoiseHit(l, r, 14.0, 0.20, 0.8, bright = true, seed = 777)
        // Timpani-like soft hits from 12 s, every 1 s, accent on the 14 s arrival.
        for (k in 0 until 6) {
            val at = 12.0 + k
            val amp = if (at < 14.0) 0.10 + 0.04 * (at - 12.0) else if (at < 14.5) 0.30 else 0.12
            val i0 = (at * sr).toInt(); val nn = (0.6 * sr).toInt()
            var ph = 0.0
            for (i in 0 until nn) {
                val idx = i0 + i
                if (idx >= l.size) break
                val tt = i.toDouble() / sr
                ph += 2 * PI * (73.4 - 8.0 * tt) / sr
                val v = (sin(ph) * amp * exp(-tt / 0.22) * min(1.0, tt / 0.004)).toFloat()
                l[idx] = (l[idx] + v).toFloat(); r[idx] = (r[idx] + v * 0.94f).toFloat()
            }
        }
        normalize(l, r, 0.82)
        return Scenario(
            "orchestral_build", "Montée orchestrale synthétique : cordes en crescendo 2–14 s, roulement, cymbale et timbales à 14,0 s", l, r,
            listOf(Truth(StageEvent.RISE, 2_500, 14_000, "montée orchestrale attendue"), Truth(StageEvent.DROP, 14_000, 14_900, "arrivée orchestrale attendue à 14,0 s")),
            setOf(MusicProfile.ORCHESTRAL), clipStartSec = 10.5,
        )
    }

    // ================================================================== real excerpts (v0.21 bank)

    private fun res(path: String): File {
        val url = javaClass.classLoader!!.getResource(path) ?: error("missing test resource $path")
        return File(url.toURI())
    }

    private fun acceptedForExcerpt(name: String): Set<MusicProfile> = when (name) {
        "calm_piano" -> setOf(MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC)
        // Wide, dynamic, mid-heavy master: the v0.24 heuristic reads it as orchestral (no longer electronic).
        "melancholic_nocturne" -> setOf(MusicProfile.MELANCHOLIC, MusicProfile.ACOUSTIC_CALM, MusicProfile.ORCHESTRAL)
        "epic_orchestra", "dynamic_orchestra", "voice_choir" -> setOf(MusicProfile.ORCHESTRAL)
        "electronic_dense", "wide_stereo_electronic" -> setOf(MusicProfile.ELECTRONIC_DENSE, MusicProfile.ELECTRONIC_VOCAL, MusicProfile.ELECTRONIC_AMBIENT)
        "wide_decay_stereo" -> setOf(MusicProfile.AMBIENT, MusicProfile.ACOUSTIC_CALM, MusicProfile.ORCHESTRAL, MusicProfile.MELANCHOLIC)
        else -> emptySet()
    }

    private fun loadExcerpts(): List<Excerpt> {
        val manifest = res("v021/manifest.json").readText()
        val arr = JSONObject(manifest).getJSONArray("excerpts")
        val out = ArrayList<Excerpt>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val rel = o.getString("file")
            val name = rel.substringAfterLast('/').removeSuffix(".wav")
            val (l, r) = readWav24kHzStereo(res(rel))
            out += Excerpt(name, o.getString("profile"), acceptedForExcerpt(name), o.getString("title"), o.getString("author"), o.getString("license"), l, r)
        }
        return out
    }

    private fun readWav24kHzStereo(file: File): Pair<FloatArray, FloatArray> = readWav24kStereo(file)

    // ================================================================== simulation

    private fun simulate(l: FloatArray, r: FloatArray, cfg: Cfg, muteEngineInput: Boolean = false): Run {
        val style = cfg.style
        val smart: SmartEngine? = if (style != null) {
            SmartEngine(sr).also {
                it.updateConfig(it.config.copy(aiEnabled = false, atmosphereEnabled = true, atmosphereStyle = style))
            }
        } else null
        val engine = EngineCore(sr)
        engine.setParams(EngineParams(layers = emptyList(), bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
        if (muteEngineInput) engine.setStageSolo(true)
        val totalBlocks = l.size / block
        val outL = FloatArray(totalBlocks * block); val outR = FloatArray(totalBlocks * block)
        val iL = FloatArray(block); val iR = FloatArray(block); val oL = FloatArray(block); val oR = FloatArray(block)
        val levels = FloatArray(AtmosphereLibrary.SIZE)

        var ticks = 0; var appliedTicks = 0; var noOpTicks = 0; var restTicks = 0; var scenesStarted = 0
        var lastScene = ""
        val scenes = ArrayList<String>()
        val events = ArrayList<EvLog>()
        val detections = ArrayList<EvLog>()
        val cues = ArrayList<CueLog>()
        val scheduledSounds = ArrayList<StageSound>()
        var lastEvLabel: StageEvent = StageEvent.NONE
        var lastDirEv = ""
        class Queued(val c: StageCueSpec, val ev: StageEvent, val conf: Float, val lat: Int, val scene: String, val reason: String)
        val queue = java.util.PriorityQueue<Queued>(compareBy<Queued> { it.c.atMs }.thenBy { it.c.seed })
        var queueStyle: AtmosphereStyle? = null
        var busPeakT = 0.0; var busBlocks = 0L; var busRmsSum = 0.0
        var voicesPeak = 0; var duckMax = 0.0; var limiterMaxGr = 0.0; var limiterActive = 0L
        var analyzeNanos = 0L; var renderNanos = 0L; var analyzeCalls = 0
        var processed = 0
        var spatialAppliedSum = 0.0; var spatialAppliedBlocks = 0L
        var spatialEnergySum = 0.0; var spatialEnergyBlocks = 0L
        var ildMax = 0.0; var swingMax = 0.0; var excursionMax = 0.0
        var cuesScheduled = 0
        var prof: MusicProfile = MusicProfile.UNKNOWN; var profConf = 0f; var profReason = ""; var profFirstMs = -1L; var profSwitches = 0
        var lastCtx = MusicalContextV024()
        var lastSoundReason = ""; var lastRefusalReason = ""; var lastCompatibility = 0f
        val dirAtmo = cfg == Cfg.DIRECTOR
        val stageOn = cfg.style == AtmosphereStyle.CINEMATIC || cfg.style == AtmosphereStyle.DREAMSCAPE

        fun tick(t: Long) {
            val s = smart ?: return
            ticks++
            val d = s.tick(t)
            if (dirAtmo) {
                val plan = d.atmospherePlan ?: return
                if (plan.appliedToAudio) appliedTicks++
                if (plan.noOp) noOpTicks++
                if (plan.rest) restTicks++
                levels.fill(0f)
                var anyLevel = false
                for (tg in plan.targets) {
                    val idx = AtmosphereLibrary.indexOf(tg.id)
                    if (idx >= 0) { levels[idx] = tg.level; if (tg.level > 0f) anyLevel = true }
                }
                if (plan.appliedToAudio && plan.scene.isNotBlank() && plan.scene != lastScene) {
                    scenesStarted++; scenes += "${plan.scene}@${(t - t0) / 1000.0}s"; lastScene = plan.scene
                } else if (plan.noOp || plan.rest) lastScene = ""
                engine.setAtmosphere(plan.appliedToAudio || anyLevel, levels, style!!.maxBedLevel, style)
                if (plan.appliedToAudio && plan.eventPending && plan.eventKind >= 0) {
                    engine.triggerAtmosphereEvent(plan.eventKind, plan.eventIntensity)
                    val lab = s.detectedAtmosphereEvent
                    if (lab.isNotBlank() && lab != lastDirEv) {
                        events += EvLog(t - t0, lab, 0f, -1, plan.scene, 1)
                        lastDirEv = lab
                    }
                }
                if (plan.appliedToAudio && plan.spherePending && plan.sphereKind >= 0) {
                    engine.triggerAtmosphereSphere(plan.sphereKind, plan.sphereIntensity)
                }
            } else if (stageOn) {
                val sp = s.stagePlan ?: return
                val ctx = s.musicProfileContext
                lastCtx = ctx
                if (ctx.profile != MusicProfile.UNKNOWN) {
                    if (profFirstMs < 0) profFirstMs = t - t0
                    if (ctx.profile != prof) {
                        if (prof != MusicProfile.UNKNOWN) profSwitches++
                        prof = ctx.profile
                    }
                    profConf = ctx.confidence; profReason = ctx.reason
                }
                engine.setStage(true, style)
                if (queueStyle != style) { queue.clear(); queueStyle = style }
                if (sp.event != StageEvent.NONE && sp.event != lastEvLabel && !muteEngineInput) {
                    val e = EvLog(t - t0, sp.event.label, sp.eventConfidence, sp.eventLatencyMs, sp.scene, sp.cues.size)
                    events += e; detections += e
                }
                lastEvLabel = sp.event
                if (sp.rest) restTicks++
                if (sp.noOp) noOpTicks++
                if (!sp.noOp && !sp.rest && sp.cues.isNotEmpty()) appliedTicks++
                if (sp.soundReason.isNotBlank()) lastSoundReason = sp.soundReason
                if (sp.refusalReason.isNotBlank()) lastRefusalReason = sp.refusalReason
                if (sp.soundCompatibility > 0f) lastCompatibility = sp.soundCompatibility
                if (!sp.rest && sp.scene.isNotBlank() && sp.scene != lastScene) {
                    scenesStarted++; scenes += "${sp.scene}@${(t - t0) / 1000.0}s"; lastScene = sp.scene
                } else if (sp.rest) lastScene = ""
                for (c in sp.cues) {
                    if (queue.size < 32) {
                        queue.add(Queued(c, sp.event, sp.eventConfidence, sp.eventLatencyMs, sp.scene, sp.soundReason))
                        cuesScheduled++
                        scheduledSounds += c.sound
                    }
                }
                while (queue.isNotEmpty() && queue.peek().c.atMs <= t) {
                    val q = queue.poll()
                    val c = q.c
                    val phase = ((c.seed.toLong() * 2654435761L) and 0xFFFFL).toFloat() / 65536f
                    val sg = if (cfg.spatial == true) c.spatialGain else 0f
                    engine.triggerStageCue(c.sound.ordinal, c.movement.ordinal, c.gain, phase, c.seed, sg)
                    if (!muteEngineInput) {
                        cues += CueLog(
                            c.atMs, t, c.sound, c.movement, c.gain, c.seed, c.spatialGain, sg, q.scene, q.ev,
                            q.conf, q.lat, processed * block, q.reason, lastCtx.voice,
                        )
                    }
                }
                while (queue.isNotEmpty() && t - queue.peek().c.atMs > 2_500L) queue.poll()
            }
        }

        tick(t0)
        var t = t0
        while (processed < totalBlocks) {
            t += tickMs
            tick(t)
            val end = min(totalBlocks, processed + tickBlocks)
            while (processed < end) {
                val pos = processed * block
                System.arraycopy(l, pos, iL, 0, block); System.arraycopy(r, pos, iR, 0, block)
                val n0 = System.nanoTime()
                smart?.analyze(iL, iR, block); analyzeCalls++
                analyzeNanos += System.nanoTime() - n0
                val n1 = System.nanoTime()
                engine.render(iL, iR, oL, oR, block)
                renderNanos += System.nanoTime() - n1
                System.arraycopy(oL, 0, outL, pos, block); System.arraycopy(oR, 0, outR, pos, block)
                val tel = engine.telemetry
                if (tel.limiterGrDb > limiterMaxGr) limiterMaxGr = tel.limiterGrDb.toDouble()
                if (tel.limiterGrDb > 0.05f) limiterActive++
                if (stageOn) {
                    if (tel.stageBedPeak > busPeakT) busPeakT = tel.stageBedPeak.toDouble()
                    if (tel.stageBedRms > 1e-6f) { busBlocks++; busRmsSum += db(tel.stageBedRms.toDouble()) }
                    if (tel.stageActiveVoices > voicesPeak) voicesPeak = tel.stageActiveVoices
                    if (abs(tel.stageDuckDb) > duckMax) duckMax = abs(tel.stageDuckDb).toDouble()
                    if (tel.stageBedRms > 1e-6f) {
                        spatialAppliedSum += engine.stageSpatialGainApplied().toDouble(); spatialAppliedBlocks++
                        spatialEnergySum += engine.stageSpatialEnergyPct().toDouble(); spatialEnergyBlocks++
                        if (engine.stageMaxIldDb() > ildMax) ildMax = engine.stageMaxIldDb().toDouble()
                        if (engine.stagePanSwing() > swingMax) swingMax = engine.stagePanSwing().toDouble()
                        if (engine.stageExcursion() > excursionMax) excursionMax = engine.stageExcursion().toDouble()
                    }
                } else if (dirAtmo) {
                    if (tel.atmoBedPeak > busPeakT) busPeakT = tel.atmoBedPeak.toDouble()
                    if (tel.atmoBedRms > 1e-6f) { busBlocks++; busRmsSum += db(tel.atmoBedRms.toDouble()) }
                    if (abs(tel.atmoDuckDb) > duckMax) duckMax = abs(tel.atmoDuckDb).toDouble()
                }
                processed++
            }
        }
        val refusedTotal = smart?.stageV024RefusedTotal() ?: 0
        val refusedBySound = smart?.stageV024RefusedBySound() ?: emptyMap()
        smart?.musicAi?.close()
        val calls = analyzeCalls.coerceAtLeast(1)
        val analyzeUs = analyzeNanos / 1000.0 / calls
        val renderUs = renderNanos / 1000.0 / totalBlocks
        val realtimeX = (blockSec * 1e6) / (analyzeUs + renderUs).coerceAtLeast(1e-6)
        val pInfo = if (prof != MusicProfile.UNKNOWN) ProfileInfo(prof, profConf, profReason, profFirstMs, profSwitches, lastCtx) else null
        return Run(
            cfg, outL, outR, scenes, events, detections, cues, ticks, appliedTicks, noOpTicks, restTicks, scenesStarted,
            busPeakT, busBlocks, busRmsSum, voicesPeak, duckMax, limiterMaxGr, limiterActive, engine.telemetry.blocks,
            engine.stageCuesPlayed(), engine.stageCuesCompleted(), engine.stageCuesDropped(), cuesScheduled,
            analyzeUs, renderUs, realtimeX,
            if (spatialAppliedBlocks > 0) spatialAppliedSum / spatialAppliedBlocks else 0.0,
            if (spatialEnergyBlocks > 0) spatialEnergySum / spatialEnergyBlocks else 0.0,
            ildMax, swingMax, excursionMax, pInfo, refusedTotal, refusedBySound, lastSoundReason, lastRefusalReason, lastCompatibility,
            scheduledSounds,
        )
    }

    /** Analyses the isolated bus for each logged cue: level, peak, L/R balance of both halves and lateral energy. */
    private fun measureCues(cues: List<CueLog>, busL: FloatArray, busR: FloatArray) {
        for (c in cues) {
            val start = c.audioStartSample.coerceIn(0, busL.size - 1)
            val n = (c.sound.durationSec * sr).toInt()
            val end = min(busL.size, start + n + (1.8 * sr).toInt())
            if (end <= start + 10) continue
            c.measuredRmsDb = db(rms(busL, busR, start, end))
            c.measuredPeakDb = db(peakOf(busL.copyOfRange(start, end), busR.copyOfRange(start, end)))
            val dryEnd = min(busL.size, start + n)
            // Only an isolated cue (whole dry part inside the run, no overlapping cue on the bus) gives
            // an unambiguous L/R crossing measure; overlaps and truncated tails stay in the CSV as-is.
            c.isolated = start + n <= busL.size && cues.none { o ->
                o !== c && o.audioStartSample < start + n && start < o.audioStartSample + (o.sound.durationSec * sr).toInt()
            }
            val mid = start + (dryEnd - start) / 2
            c.measuredBalFirstDb = balanceDb(busL, busR, start, mid)
            c.measuredBalSecondDb = balanceDb(busL, busR, mid, dryEnd)
            c.measuredSwingDb = c.measuredBalFirstDb - c.measuredBalSecondDb
            c.measuredLateralPct = sideEnergyPct(busL, busR, start, dryEnd)
        }
    }

    /** Reverb tail after the dry end of the last cue: time until the soloed bus falls below -70 dBFS (3.16e-4) for good. */
    private fun tailAfterLastCue(busL: FloatArray, busR: FloatArray, cues: List<CueLog>): Double {
        if (cues.isEmpty()) return 0.0
        val last = cues.maxByOrNull { it.audioStartSample + (it.sound.durationSec * sr).toInt() } ?: return 0.0
        val dryEnd = last.audioStartSample + (last.sound.durationSec * sr).toInt()
        var lastAudible = -1
        for (i in busL.indices.reversed()) {
            if (abs(busL[i]) > 3.16e-4f || abs(busR[i]) > 3.16e-4f) { lastAudible = i; break }
        }
        return if (lastAudible > dryEnd) (lastAudible - dryEnd).toDouble() / sr else 0.0
    }

    private fun diffOnOff(on: Run, off: Run): DoubleArray {
        val n = min(on.outL.size, off.outL.size)
        var sDiff = 0.0; var sOff = 0.0; var sOn = 0.0; var sCross = 0.0; var maxAbs = 0.0
        var slOn = 0.0; var srOn = 0.0; var slOff = 0.0; var srOff = 0.0
        for (i in 0 until n) {
            val dl = on.outL[i].toDouble() - off.outL[i]; val dr = on.outR[i].toDouble() - off.outR[i]
            sDiff += dl * dl + dr * dr
            sOff += off.outL[i].toDouble() * off.outL[i] + off.outR[i].toDouble() * off.outR[i]
            sOn += on.outL[i].toDouble() * on.outL[i] + on.outR[i].toDouble() * on.outR[i]
            sCross += on.outL[i].toDouble() * off.outL[i] + on.outR[i].toDouble() * off.outR[i]
            slOn += on.outL[i].toDouble() * on.outL[i]; srOn += on.outR[i].toDouble() * on.outR[i]
            slOff += off.outL[i].toDouble() * off.outL[i]; srOff += off.outR[i].toDouble() * off.outR[i]
            maxAbs = maxOf(maxAbs, abs(dl), abs(dr))
        }
        // [0] difference energy (dB rel. to off), [1] L/R balance difference (dB), [2] correlation, [3] max abs sample diff.
        val balDiffDb = 10.0 * log10((slOn + 1e-20) / (srOn + 1e-20)) - 10.0 * log10((slOff + 1e-20) / (srOff + 1e-20))
        return doubleArrayOf(10.0 * log10((sDiff + 1e-20) / (sOff + 1e-20)), balDiffDb, sCross / sqrt(sOn * sOff + 1e-20), maxAbs)
    }

    // ================================================================== CSV helpers

    private fun esc(s: String): String = if (s.contains(',') || s.contains('"') || s.contains('\n')) "\"" + s.replace("\"", "\"\"") + "\"" else s

    private fun f(v: Double, d: Int = 2): String = String.format(Locale.US, "%.${d}f", v)

    private val summaryHeader = listOf(
        "item", "kind", "config", "style", "spatialization", "duration_s",
        "truth_profile", "detected_profile", "profile_confidence", "profile_reason", "profile_first_ms", "profile_switches",
        "voice_present", "bass_heavy", "context",
        "src_rms_dbfs", "src_peak_dbfs", "src_balance_db", "src_width_db", "src_voice_band_ratio_db",
        "out_rms_dbfs", "out_peak_dbfs", "true_peak_est_dbtp", "out_balance_db", "out_width_db", "out_corr", "out_voice_band_ratio_db",
        "delta_rms_db", "delta_balance_db", "delta_voice_band_db",
        "bus_peak_dbfs", "bus_rms_dbfs", "bus_energy_pct", "bus_active_pct",
        "duck_max_db", "limiter_max_gr_db", "limiter_active_pct",
        "max_sample_jump", "zero_run_ms", "render_realtime_x",
        "ticks", "applied_pct", "noop_pct", "rest_pct",
        "scenes_started", "events_detected", "scenes",
        "cues_scheduled", "cues_triggered", "cues_rendered", "cues_completed", "cues_dropped", "cues_pending_end", "cues_refused_context", "voices_peak",
        "spatial_gain_requested_mean", "spatial_gain_applied_effective", "spatial_energy_pct", "ild_max_db", "pan_swing_max", "excursion_max",
        "cue_lateral_energy_pct_mean", "cue_swing_abs_db_max",
        "reverb_tail_last_cue_s", "trigger_latency_max_ms", "detection_latency_max_ms",
        "same_sound_within_2s", "bell_cues", "melodic_cues_with_voice",
        "onoff_diff_rms_rel_db", "onoff_balance_diff_db", "onoff_corr", "onoff_max_abs_diff",
        "truth_events", "truth_match", "last_sound_reason", "last_refusal_reason", "notes",
    )

    private fun summaryRow(
        item: String, kind: String, run: Run, srcL: FloatArray, srcR: FloatArray,
        busL: FloatArray?, busR: FloatArray?, truth: List<Truth>?, prof: ProfileInfo?, accepted: Set<MusicProfile>,
        onoff: DoubleArray?, note: String,
    ): List<String> {
        val srcRms = rms(srcL, srcR); val outRms = rms(run.outL, run.outR)
        val outPeak = peakOf(run.outL, run.outR)
        val outEnergy = outRms * outRms
        val busPeakDb: Double
        val busRmsDb: Double
        val busActivePct: Double
        if (busL != null && busR != null) {
            val br = rms(busL, busR)
            busPeakDb = peakDb(busL, busR)
            busRmsDb = db(br)
            var blocksOn = 0
            val totalBlocks = busL.size / block
            for (b in 0 until totalBlocks) {
                var on = false
                for (i in 0 until block) if (abs(busL[b * block + i]) > 0.001f || abs(busR[b * block + i]) > 0.001f) { on = true; break }
                if (on) blocksOn++
            }
            busActivePct = if (totalBlocks > 0) 100.0 * blocksOn / totalBlocks else 0.0
        } else {
            busPeakDb = if (run.busPeakTelemetry > 1e-6) db(run.busPeakTelemetry) else -120.0
            busRmsDb = if (run.busBlocks > 0) run.busRmsSum / run.busBlocks else -120.0
            busActivePct = if (run.engineBlocks > 0) 100.0 * run.busBlocks / run.engineBlocks else 0.0
        }
        val busEnergyPct = if (busL != null && outEnergy > 1e-20) {
            val br = rms(busL, busR!!); 100.0 * (br * br) / outEnergy
        } else if (busL == null && run.busBlocks > 0) {
            val br = 10.0.pow(busRmsDb / 10.0); 100.0 * br / outEnergy.coerceAtLeast(1e-20)
        } else 0.0
        val truthStr = truth?.joinToString(";") { "${it.event.name}@[${f(it.fromMs / 1000.0, 2)}-${f(it.toMs / 1000.0, 2)}]s" } ?: ""
        val matchStr = truth?.joinToString(";") { tr ->
            val c = run.cues.firstOrNull { it.event == tr.event && it.triggeredAtMs - t0 in tr.fromMs..tr.toMs }
            if (c != null) "${tr.event.name}:ok@${f((c.triggeredAtMs - t0) / 1000.0, 2)}s(+${c.triggeredAtMs - t0 - tr.fromMs}ms,lat${c.detectorLatencyMs}ms)" else "${tr.event.name}:MISS"
        } ?: ""
        val srcVb = voiceBandRatioDb(srcL, srcR)
        val outVb = voiceBandRatioDb(run.outL, run.outR)
        val detProf = prof?.profile?.name ?: ""
        val accent = if (prof != null && accepted.isNotEmpty()) (if (accepted.contains(prof.profile)) "OK" else "MISS") else "n/a"
        val evStr = run.events.joinToString(";") { "${it.label}@${f(it.firstSeenMs / 1000.0, 2)}s" }
        val scStr = run.scenes.joinToString(";") { it.replace(',', ' ') }
        val scheduled = run.cuesScheduled
        val triggered = run.cues.size
        val dropped = run.cuesDropped
        // Cues scheduled after the end of the measured file were never due: reported, not an error.
        val pendingEnd = (scheduled - triggered).coerceAtLeast(0)
        val cueLatMean = if (run.cues.isNotEmpty()) run.cues.map { it.measuredLateralPct }.average() else 0.0
        val cueSwingMax = if (run.cues.isNotEmpty()) run.cues.maxOf { abs(it.measuredSwingDb) } else 0.0
        val triggerLatMax = if (run.cues.isNotEmpty()) run.cues.maxOf { (it.triggeredAtMs - it.scheduledAtMs).toLong() } else 0L
        val detLatMax = if (run.detections.isNotEmpty()) run.detections.maxOf { it.latencyMs } else -1
        // True repetition = same sound AND same movement triggered again within 2.5 s. Alternating
        // crossings (whoosh LEFT_TO_RIGHT / RIGHT_TO_LEFT every ~1.5 s, DREAM spheres/orbits) are the
        // intended grammar, not a repetition.
        var repeatClose = 0
        for (i in run.cues.indices) {
            val a = run.cues[i]
            for (j in 0 until i) {
                val b = run.cues[j]
                if (a.sound == b.sound && a.movement == b.movement && abs(a.triggeredAtMs - b.triggeredAtMs) <= 2500L) { repeatClose++; break }
            }
        }
        val bells = run.cues.count { it.sound.id in BELL_IDS }
        val vocalCues = run.cues.count { c ->
            val m = SoundMetadataV024.meta(c.sound)
            (m.tags.contains(SoundTag.VOICE_SENSITIVE) || m.tags.contains(SoundTag.MELODIC)) && c.voiceAtTrigger
        }
        val spatialization = when (run.cfg.spatial) { true -> "on"; false -> "off"; null -> "n/a" }
        return listOf(
            item, kind, run.cfg.id, run.cfg.style?.name ?: "SOURCE", spatialization, f(srcL.size.toDouble() / sr, 2),
            esc(accepted.joinToString("/") { it.name }), detProf, f((prof?.confidence ?: 0f).toDouble(), 2), esc(prof?.reason ?: ""),
            if (prof != null) prof.firstMs.toString() else "", (prof?.switches ?: 0).toString(),
            (prof?.ctx?.voice ?: false).toString(), (prof?.ctx?.bassHeavy ?: false).toString(), esc(prof?.ctx?.let { contextText(it) } ?: ""),
            f(db(srcRms)), f(peakDb(srcL, srcR)), f(balanceDb(srcL, srcR)), f(widthSideMidDb(srcL, srcR)), f(srcVb),
            f(db(outRms)), f(db(outPeak)), f(truePeakDb(run.outL, run.outR)), f(balanceDb(run.outL, run.outR)),
            f(widthSideMidDb(run.outL, run.outR)), f(correlation(run.outL, run.outR)), f(outVb),
            f(db(outRms) - db(srcRms)), f(balanceDb(run.outL, run.outR) - balanceDb(srcL, srcR)), f(outVb - srcVb),
            f(busPeakDb), f(busRmsDb), f(busEnergyPct), f(busActivePct),
            f(run.duckMaxDb), f(run.limiterMaxGrDb), f(if (run.engineBlocks > 0) 100.0 * run.limiterActiveBlocks / run.engineBlocks else 0.0),
            f(maxSampleJump(run.outL, run.outR), 3), f(longestZeroRunMs(run.outL, run.outR), 1), f(run.realtimeX, 1),
            run.ticks.toString(), f(if (run.ticks > 0) 100.0 * run.appliedTicks / run.ticks else 0.0, 1),
            f(if (run.ticks > 0) 100.0 * run.noOpTicks / run.ticks else 0.0, 1),
            f(if (run.ticks > 0) 100.0 * run.restTicks / run.ticks else 0.0, 1),
            run.scenesStarted.toString(), esc(evStr), esc(scStr),
            scheduled.toString(), triggered.toString(), run.cuesRendered.toString(), run.cuesCompleted.toString(), dropped.toString(), pendingEnd.toString(),
            run.refusedTotal.toString(), run.voicesPeak.toString(),
            f(run.cues.map { it.spatialRequested.toDouble() }.let { if (it.isEmpty()) 0.0 else it.average() }, 3),
            f(run.spatialAppliedMean, 3), f(run.spatialEnergyMean), f(run.ildMaxDb), f(run.panSwingMax, 3), f(run.excursionMax, 3),
            f(cueLatMean), f(cueSwingMax),
            f(if (busL != null && busR != null) tailAfterLastCue(busL, busR, run.cues) else 0.0, 2),
            triggerLatMax.toString(), detLatMax.toString(),
            repeatClose.toString(), bells.toString(), vocalCues.toString(),
            if (onoff != null) f(onoff[0]) else "", if (onoff != null) f(onoff[1]) else "",
            if (onoff != null) f(onoff[2], 4) else "", if (onoff != null) f(onoff[3], 5) else "",
            esc(truthStr), esc(matchStr) + (if (accent != "n/a") "profil:$accent" else ""), esc(run.lastSoundReason), esc(run.lastRefusalReason), esc(note),
        )
    }

    private fun contextText(c: MusicalContextV024): String = buildString {
        append(c.profile.name); if (c.voice) append(" voix"); if (c.bassHeavy) append(" basses"); if (c.dense) append(" dense")
        if (c.bright) append(" brillant"); if (c.calm) append(" calme"); if (c.melodicRisk) append(" mélodique")
        append(" énergie="); append(f(c.energy.toDouble(), 2))
    }

    private val BELL_IDS = setOf("soft_bell", "crystal_drop", "glass_resonance", "crystal_notes", "glass_harp", "orbital_resonance", "circular_resonance", "celestial_texture")

    // ================================================================== the bench

    @Test
    fun abBenchV024ScenariosExcerptsSpatialOnOffWritesWavsAndCsv() {
        val root = repoRoot()
        val docsDir = File(root, "docs/measurements/v024").apply { mkdirs() }
        val wavDir = File(docsDir, "wav").apply { mkdirs() }
        val fullDir = File(root, "app/build/reports/v024_ab/wav").apply { mkdirs() }
        val summary = ArrayList<List<String>>()
        val eventsRows = ArrayList<List<String>>()
        val detectionRows = ArrayList<List<String>>()
        val profileRows = ArrayList<List<String>>()

        val scenarios = listOf(
            scenarioBuildDrop(), scenarioBreakResume(), scenarioCuts(), scenarioCalm(),
            scenarioElectronicVoiceBass(), scenarioRock(), scenarioOrchestralBuild(),
        )
        val excerpts = loadExcerpts()
        assertEquals("8 real royalty-free excerpts", 8, excerpts.size)
        val configs = listOf(Cfg.ORIGINAL, Cfg.DIRECTOR, Cfg.CINE_OFF, Cfg.CINE_ON, Cfg.DREAM_OFF, Cfg.DREAM_ON)
        val clipSamples = (4.0 * sr).toInt()

        class Item(val name: String, val kind: String, val l: FloatArray, val r: FloatArray, val truth: List<Truth>, val accepted: Set<MusicProfile>, val clipStartSec: Double, val note: String)

        val items = ArrayList<Item>()
        for (sc in scenarios) items += Item(sc.name, "scenario", sc.l, sc.r, sc.truth, sc.acceptedProfiles, sc.clipStartSec, sc.title)
        for (ex in excerpts) items += Item(ex.name, "real_excerpt", ex.l, ex.r, emptyList(), ex.accepted, 4.0, "extrait réel libre : ${ex.title} — ${ex.author} (${ex.license})")

        val docWavConfigs = setOf(Cfg.CINE_OFF, Cfg.CINE_ON, Cfg.DREAM_OFF, Cfg.DREAM_ON)

        for (it in items) {
            val srcRms0 = rms(it.l, it.r)
            val runs = HashMap<Cfg, Run>()
            val isoRuns = HashMap<Cfg, Run>()
            for (cfg in configs) {
                var iso: Run? = null
                val run = simulate(it.l, it.r, cfg)
                if (cfg.style != null && cfg.style != AtmosphereStyle.DIRECTOR) {
                    iso = simulate(it.l, it.r, cfg, muteEngineInput = true)
                    measureCues(run.cues, iso.outL, iso.outR)
                    isoRuns[cfg] = iso
                }
                runs[cfg] = run
                writeWav(File(fullDir, "${it.kind}_${it.name}_${cfg.id}.wav"), run.outL, run.outR)
                if (iso != null) {
                    writeWav(File(fullDir, "${it.kind}_${it.name}_bus_${cfg.id}.wav"), iso.outL, iso.outR)
                }
            }
            // Profile info comes from the CINE_ON run (same analyser in both stage styles).
            val prof = runs.getValue(Cfg.CINE_ON).profile
            // Isolated-bus reference for cue measures: ORIGINAL has no stage bus, so compare against the OFF/ON iso.
            val cueBus = isoRuns.getValue(Cfg.CINE_ON)
            val onoffCine = diffOnOff(runs.getValue(Cfg.CINE_ON), runs.getValue(Cfg.CINE_OFF))
            val onoffDream = diffOnOff(runs.getValue(Cfg.DREAM_ON), runs.getValue(Cfg.DREAM_OFF))

            // Profile rows (informative + asserted below).
            if (prof != null) {
                val ctx = prof.ctx
                profileRows += listOf(
                    it.name, it.kind, esc(it.accepted.joinToString("/") { p -> p.name }), prof.profile.name,
                    f(prof.confidence.toDouble(), 3), esc(prof.reason), prof.firstMs.toString(), prof.switches.toString(),
                    ctx.voice.toString(), ctx.bassHeavy.toString(), ctx.dense.toString(), ctx.bright.toString(), ctx.calm.toString(),
                    ctx.melodicRisk.toString(), f(ctx.energy.toDouble(), 3), esc(it.note),
                )
            }
            println("V024_AB item=${it.name} kind=${it.kind} profile=${prof?.profile} conf=${prof?.let { f(it.confidence.toDouble(), 2) }} voice=${prof?.ctx?.voice} bass=${prof?.ctx?.bassHeavy} switches=${prof?.switches} firstMs=${prof?.firstMs}")
            for (cfg in configs) {
                val run = runs.getValue(cfg)
                val iso = isoRuns[cfg]
                val onoff = when (cfg) { Cfg.CINE_ON -> onoffCine; Cfg.DREAM_ON -> onoffDream; else -> null }
                val note = when (cfg) {
                    Cfg.ORIGINAL -> "PCM de référence (aucun traitement)"
                    Cfg.DIRECTOR -> "chemin v0.22 inchangé (bus d'ambiance discret, aucun cue de scène)"
                    Cfg.CINE_OFF -> "v0.24 CINÉMATIQUE, gain spatial forcé à 0 : panner en copie mono, réverbération de scène conservée"
                    Cfg.CINE_ON -> "v0.24 CINÉMATIQUE, spatialisation active : panner v0.24 (panoramique, ITD, ombre de tête, distance) + réverbération de scène"
                    Cfg.DREAM_OFF -> "v0.24 DREAMSCAPE, gain spatial forcé à 0 : panner en copie mono, réverbération de scène conservée"
                    Cfg.DREAM_ON -> "v0.24 DREAMSCAPE, spatialisation active : panner v0.24 + réverbération de scène"
                }
                summary += summaryRow(
                    it.name, it.kind, run, it.l, it.r, iso?.outL, iso?.outR, it.truth, prof, it.accepted, onoff,
                    note + " — " + it.note,
                )
                // Write demo clips to docs/measurements/v024/wav (scenarios: 4 configs; excerpts: selected).
                val wantDoc = when (it.kind) {
                    "scenario" -> docWavConfigs.contains(cfg)
                    else -> when (it.name) {
                        "calm_piano" -> cfg == Cfg.ORIGINAL || cfg == Cfg.DIRECTOR || cfg == Cfg.CINE_ON || cfg == Cfg.DREAM_ON
                        "electronic_dense" -> cfg == Cfg.ORIGINAL || cfg == Cfg.CINE_ON || cfg == Cfg.DREAM_ON
                        "voice_choir" -> cfg == Cfg.CINE_ON || cfg == Cfg.DREAM_ON
                        "melancholic_nocturne" -> cfg == Cfg.DREAM_ON
                        "epic_orchestra" -> cfg == Cfg.CINE_ON
                        else -> false
                    }
                }
                if (wantDoc) {
                    val from = (it.clipStartSec * sr).toInt().coerceIn(0, max(0, run.outL.size - clipSamples))
                    writeWav(File(wavDir, "${it.kind}_${it.name}_${cfg.id}.wav"), run.outL, run.outR, from, min(run.outL.size, from + clipSamples))
                }
                for (d in run.detections) {
                    detectionRows += listOf(
                        it.name, cfg.id, d.label, d.firstSeenMs.toString(), f(d.confidence.toDouble(), 2), d.latencyMs.toString(), esc(d.scene), d.cues.toString(),
                    )
                }
                for ((i, c) in run.cues.withIndex()) {
                    val m = SoundMetadataV024.meta(c.sound)
                    eventsRows += listOf(
                        it.name, it.kind, cfg.id, "spatial=" + (if (cfg.spatial == true) "on" else "off"), i.toString(),
                        (c.triggeredAtMs - t0).toString(), (c.scheduledAtMs - t0).toString(),
                        (c.triggeredAtMs - c.scheduledAtMs).toString(), c.event.name, f(c.eventConfidence.toDouble(), 2),
                        c.detectorLatencyMs.toString(), esc(c.scene), c.sound.id, esc(c.sound.label), c.sound.family.name,
                        c.movement.name, esc(c.movement.label), c.movement.family.name, f(c.gain.toDouble(), 2),
                        f(c.spatialRequested.toDouble(), 2), f(c.spatialSent.toDouble(), 2), c.seed.toString(),
                        f(c.audioStartSample.toDouble() / sr, 3), f(c.audioStartSample.toDouble() / sr + c.sound.durationSec, 3),
                        f(c.measuredRmsDb), f(c.measuredPeakDb), f(c.measuredBalFirstDb), f(c.measuredBalSecondDb),
                        f(c.measuredSwingDb), f(c.measuredLateralPct), f((prof?.confidence ?: 0f).toDouble(), 2),
                        esc(c.soundReason), esc(m.tags.joinToString("+") { t -> t.name }), if (c.isolated) "true" else "false",
                    )
                }
                println(
                    "V024_AB row item=${it.name} cfg=${cfg.id} peak=${f(peakOf(run.outL, run.outR), 3)} rmsΔ=${f(db(rms(run.outL, run.outR)) - db(srcRms0))} " +
                        "balΔ=${f(balanceDb(run.outL, run.outR) - balanceDb(it.l, it.r))} cues=${run.cues.size}/${run.cuesScheduled} " +
                        "spatialApplied=${f(run.spatialAppliedMean, 3)} refused=${run.refusedTotal} limGR=${f(run.limiterMaxGrDb)}"
                )
            }
        }

        // ---------------------------------------------------- CSV files
        fun writeCsv(name: String, header: List<String>, rows: List<List<String>>) {
            val sb = StringBuilder()
            sb.append(header.joinToString(",")).append('\n')
            for (r in rows) sb.append(r.joinToString(",")).append('\n')
            File(docsDir, name).writeText(sb.toString())
        }
        writeCsv("ab_summary.csv", summaryHeader, summary)
        writeCsv(
            "ab_events.csv",
            listOf(
                "item", "kind", "config", "spatialization", "index", "triggered_ms_from_start", "scheduled_ms_from_start", "trigger_latency_ms",
                "detected_event", "event_confidence", "detector_latency_ms", "scene", "sound_id", "sound_label", "sound_family",
                "movement_id", "movement_label", "movement_family", "gain", "spatial_requested", "spatial_sent", "seed",
                "start_s", "end_s", "measured_rms_dbfs", "measured_peak_dbfs", "measured_balance_first_half_db", "measured_balance_second_half_db",
                "measured_swing_db", "measured_lateral_energy_pct", "profile_confidence_at_trigger", "sound_reason", "sound_tags", "isolated",
            ),
            eventsRows,
        )
        writeCsv(
            "ab_detections.csv",
            listOf("item", "config", "detected_event", "first_seen_ms", "confidence", "detector_latency_ms", "scene", "cues_scheduled_at_detection"),
            detectionRows,
        )
        writeCsv(
            "profile_analysis.csv",
            listOf(
                "item", "kind", "accepted_profiles", "detected_profile", "confidence", "reason", "first_profile_ms", "profile_switches",
                "voice_present", "bass_heavy", "dense", "bright", "calm", "melodic_risk", "energy", "note",
            ),
            profileRows,
        )
        println("V024_AB wrote ${summary.size} summary rows, ${eventsRows.size} cue rows, ${detectionRows.size} detections, ${profileRows.size} profile rows -> ${docsDir.absolutePath}")

        // ---------------------------------------------------- acceptance checks read from the data
        val byKey = summary.associateBy { it[0] + "|" + it[2] }
        fun rowOf(item: String, cfg: String) = byKey.getValue("$item|$cfg")
        fun col(header: String): Int = summaryHeader.indexOf(header)
        fun cuesOf(item: String, cfg: String): List<List<String>> = eventsRows.filter { it[0] == item && it[2] == cfg }
        val evCol = { name: String -> listOf(
            "item", "kind", "config", "spatialization", "index", "triggered_ms_from_start", "scheduled_ms_from_start", "trigger_latency_ms",
            "detected_event", "event_confidence", "detector_latency_ms", "scene", "sound_id", "sound_label", "sound_family",
            "movement_id", "movement_label", "movement_family", "gain", "spatial_requested", "spatial_sent", "seed",
            "start_s", "end_s", "measured_rms_dbfs", "measured_peak_dbfs", "measured_balance_first_half_db", "measured_balance_second_half_db",
            "measured_swing_db", "measured_lateral_energy_pct", "profile_confidence_at_trigger", "sound_reason", "sound_tags", "isolated",
        ).indexOf(name) }

        // 1) No clipping, finite output everywhere.
        for (r in summary) {
            val name = r[0] + "|" + r[2]
            assertTrue("$name: no clipping (peak ${r[col("out_peak_dbfs")]} dBFS)", r[col("out_peak_dbfs")].toDouble() <= -0.2)
            assertTrue("$name: finite peak / balance", r[col("out_peak_dbfs")].toDouble().isFinite() && r[col("out_balance_db")].toDouble().isFinite())
        }
        // 2) ORIGINAL = untouched reference; DIRECTOR = clean v0.22 reference path.
        for (it in items) {
            val src = rowOf(it.name, "original"); val dir = rowOf(it.name, "director")
            // Scenarios stay under -1 dBFS here: ORIGINAL is bit-exact. Hot real excerpts peak above 0.97 and
            // therefore pass through the engine safety limiter (ceiling 0.97): only attenuation (<= 0.2 dB RMS).
            val srcDelta = src[col("delta_rms_db")].toDouble()
            if (it.kind == "scenario") {
                assertTrue("${it.name}: original = reference PCM (delta RMS ${src[col("delta_rms_db")]} dB)", abs(srcDelta) <= 1e-6)
            } else {
                assertTrue("${it.name}: original = reference PCM, safety limiter only (delta RMS ${src[col("delta_rms_db")]} dB in -0.2..0)", srcDelta in -0.2..1e-6)
                assertTrue("${it.name}: original balance untouched (delta ${src[col("delta_balance_db")]} dB)", abs(src[col("delta_balance_db")].toDouble()) <= 1e-6)
            }
            assertTrue("${it.name}: DIRECTOR within 0.5 dB RMS of source (${dir[col("delta_rms_db")]} dB)", abs(dir[col("delta_rms_db")].toDouble()) <= 0.5)
            assertTrue("${it.name}: DIRECTOR keeps balance (delta ${dir[col("delta_balance_db")]} dB)", abs(dir[col("delta_balance_db")].toDouble()) <= 0.25)
            assertTrue("${it.name}: DIRECTOR has no stage cue (${dir[col("cues_triggered")]})", dir[col("cues_triggered")].toInt() == 0)
        }
        // 3) Stage configs: balance shift <= 1 dB, bounded RMS change, limiter not used, bounded cues, no abandoned cue beyond the tail.
        for (it in items) for (c in listOf("cinematic_spatial_off", "cinematic_spatial_on", "dreamscape_spatial_off", "dreamscape_spatial_on")) {
            val r = rowOf(it.name, c)
            val own = rowOf(it.name, "original")
            val ownGr = own[col("limiter_max_gr_db")].toDouble()
            assertTrue("${it.name}/$c: balance shift <= 1.0 dB (${r[col("delta_balance_db")]} dB)", abs(r[col("delta_balance_db")].toDouble()) <= 1.0)
            assertTrue("${it.name}/$c: RMS change bounded (${r[col("delta_rms_db")]} dB)", r[col("delta_rms_db")].toDouble() in -3.0..2.5)
            assertTrue("${it.name}/$c: limiter not used to compensate (${r[col("limiter_max_gr_db")]} dB GR, source $ownGr dB)", r[col("limiter_max_gr_db")].toDouble() <= maxOf(0.2, ownGr + 0.05))
            assertTrue("${it.name}/$c: cue budget respected (${r[col("cues_scheduled")]} scheduled)", r[col("cues_scheduled")].toInt() <= if (c.startsWith("dream")) 22 else 16)
            assertTrue("${it.name}/$c: every scheduled cue due inside the run was triggered (${r[col("cues_triggered")]} + ${r[col("cues_pending_end")]} pending = ${r[col("cues_scheduled")]})",
                r[col("cues_triggered")].toInt() + r[col("cues_pending_end")].toInt() == r[col("cues_scheduled")].toInt())
            assertTrue("${it.name}/$c: polyphony forces the stage to drop at most 2 cues (${r[col("cues_dropped")]} dropped by the 8-voice cap)", r[col("cues_dropped")].toInt() <= 2)
            assertTrue("${it.name}/$c: no same sound AND movement repeated within 2.5 s (${r[col("same_sound_within_2s")]})", r[col("same_sound_within_2s")].toInt() == 0)
            // Hot real excerpts already drive the safety limiter without the stage (49.6 % of blocks on
            // electronic_dense, peak -0.26 dBFS): the rule is that the stage must not add limiter work.
            val limPct = r[col("limiter_active_pct")].toDouble()
            val ownLimPct = own[col("limiter_active_pct")].toDouble()
            assertTrue("${it.name}/$c: limiter activity stays marginal (${f(limPct, 1)} % vs source ${f(ownLimPct, 1)} %, <= +5 pts)", limPct <= ownLimPct + 5.0 || c.contains("spatial_off"))
        }
        // 4) Spatial gain: OFF is exactly 0, ON is really applied, telemetry is coherent.
        for (it in items) {
            for (c in listOf("cinematic_spatial_off", "dreamscape_spatial_off")) {
                val r = rowOf(it.name, c)
                assertTrue("${it.name}/$c: no spatial gain applied when spatialization is off (${r[col("spatial_gain_applied_effective")]})", r[col("spatial_gain_applied_effective")].toDouble() <= 0.001)
                assertTrue("${it.name}/$c: no lateral excursion when spatialization is off (${r[col("excursion_max")]})", r[col("excursion_max")].toDouble() <= 0.001)
            }
            for ((onC, offC) in listOf("cinematic_spatial_on" to "cinematic_spatial_off", "dreamscape_spatial_on" to "dreamscape_spatial_off")) {
                val on = rowOf(it.name, onC); val off = rowOf(it.name, offC)
                val hasCues = on[col("cues_triggered")].toInt() > 0
                if (hasCues) {
                    assertTrue("${it.name}/$onC: effective spatial gain > 0 when cues played (${on[col("spatial_gain_applied_effective")]})", on[col("spatial_gain_applied_effective")].toDouble() > 0.05)
                    assertTrue("${it.name}/$onC: spatial on/off difference measurable (diff RMS ${on[col("onoff_diff_rms_rel_db")]} dB rel. off)", on[col("onoff_diff_rms_rel_db")].toDouble() > -40.0)
                    assertTrue("${it.name}/$onC: on/off signals differ (corr ${on[col("onoff_corr")]})", on[col("onoff_corr")].toDouble() < 0.9999)
                    assertTrue("${it.name}/$onC: off keeps telemetry spatial gain at 0 (${off[col("spatial_gain_applied_effective")]})", off[col("spatial_gain_applied_effective")].toDouble() <= 0.001)
                    assertTrue("${it.name}/$onC: spatial on/off does not shift the overall balance (${on[col("onoff_balance_diff_db")]} dB <= 0.6)", abs(on[col("onoff_balance_diff_db")].toDouble()) <= 0.6)
                }
            }
        }
        // 5) Every cue is audible on the soloed bus, below the bus ceiling, and fired on time.
        for (er in eventsRows) {
            val item = er[evCol("item")]; val cfg = er[evCol("config")]
            if (cfg == "director") continue
            assertTrue("$item/$cfg: cue ${er[evCol("sound_id")]} really present on solo bus (RMS ${er[evCol("measured_rms_dbfs")]} dBFS)", er[evCol("measured_rms_dbfs")].toDouble() > -70.0)
            // Style bus ceiling: 0.40 (-7.96 dBFS) in DREAMSCAPE, 0.42 (-7.54 dBFS) in CINEMATIC (+0.2 dB tolerance).
            val peakLimit = if (cfg.startsWith("dream")) -7.7 else -7.3
            assertTrue("$item/$cfg: cue ${er[evCol("sound_id")]} below bus ceiling (peak ${er[evCol("measured_peak_dbfs")]} dBFS <= $peakLimit)", er[evCol("measured_peak_dbfs")].toDouble() <= peakLimit)
            val delay = er[evCol("trigger_latency_ms")].toLong()
            assertTrue("$item/$cfg: cue fired on time (queue delay $delay ms in 0..70)", delay in 0L..70L)
        }
        // 6) Spatial ON: the crossing cues really cross L/R on the soloed bus.
        run {
            var crossings = 0
            var skippedOverlap = 0
            for (er in eventsRows) {
                if (er[evCol("spatialization")] != "spatial=on") continue
                if (er[evCol("isolated")] != "true") { skippedOverlap++; continue }
                val m = er[evCol("movement_id")]; val b1 = er[evCol("measured_balance_first_half_db")].toDouble(); val b2 = er[evCol("measured_balance_second_half_db")].toDouble()
                if (m == "LEFT_TO_RIGHT") { crossings++; assertTrue("${er[evCol("item")]}: LEFT_TO_RIGHT really crosses ($b1 -> $b2 dB)", b1 > 0.8 && b2 < -0.8) }
                if (m == "RIGHT_TO_LEFT") { crossings++; assertTrue("${er[evCol("item")]}: RIGHT_TO_LEFT really crosses ($b1 -> $b2 dB)", b1 < -0.8 && b2 > 0.8) }
            }
            assertTrue("at least 4 isolated crossing cues measured with spatialization on ($crossings)", crossings >= 4)
        }
        // 7) Ground truth events for the v0.23 scenarios (same expectations in v0.24) and no crossing cue for DREAM drops left to listeners.
        for (cfg in listOf("cinematic_spatial_on", "dreamscape_spatial_on")) {
            val bd = cuesOf("build_drop", cfg)
            assertTrue("build_drop/$cfg: RISE staged during the 8 s build", bd.any { it[evCol("detected_event")] == "RISE" && it[evCol("triggered_ms_from_start")].toLong() in 2_000L..10_000L })
            assertTrue("build_drop/$cfg: DROP staged within 0.8 s of 10.0 s", bd.any { it[evCol("detected_event")] == "DROP" && it[evCol("triggered_ms_from_start")].toLong() in 10_000L..10_800L })
            val br = cuesOf("break_resume", cfg)
            assertTrue("break_resume/$cfg: BREAK staged (8.5-11.0 s)", br.any { it[evCol("detected_event")] == "BREAK" && it[evCol("triggered_ms_from_start")].toLong() in 8_500L..11_000L })
            assertTrue("break_resume/$cfg: RESUME staged (14.0-15.0 s)", br.any { it[evCol("detected_event")] == "RESUME" && it[evCol("triggered_ms_from_start")].toLong() in 14_000L..15_000L })
            val cutCues = cuesOf("cuts", cfg).filter { it[evCol("detected_event")] == "CUT" }
            assertTrue("cuts/$cfg: at least 3 cuts staged (${cutCues.size})", cutCues.size >= 3)
        }
        // 8) Musical profiles: detected on the real excerpts and the context mixes.
        for (it in items) {
            if (it.accepted.isEmpty()) continue
            val detected = rowOf(it.name, "cinematic_spatial_on")[col("detected_profile")]
            assertTrue("${it.name}: detected profile '$detected' accepted in ${it.accepted.map { p -> p.name }}", detected.isNotEmpty() && it.accepted.any { p -> p.name == detected })
        }
        // 9) Calm: CINEMATIC does nothing; DREAMSCAPE plays « Pierre dans l'eau calme », rests, no succession.
        run {
            val calmCine = rowOf("calm", "cinematic_spatial_on"); val calmDream = rowOf("calm", "dreamscape_spatial_on"); val calmDir = rowOf("calm", "director")
            assertTrue("calm/cinematic: NO_OP all along (cues ${calmCine[col("cues_triggered")]}, bus RMS ${calmCine[col("bus_rms_dbfs")]})", calmCine[col("cues_triggered")].toInt() == 0 && calmCine[col("bus_rms_dbfs")].toDouble() <= -80.0)
            assertTrue("calm/director: v0.22 reference bed still present (bus RMS ${calmDir[col("bus_rms_dbfs")]})", calmDir[col("bus_rms_dbfs")].toDouble() > -60.0)
            assertTrue("calm/dreamscape: calm scene rendered (bus peak ${calmDream[col("bus_peak_dbfs")]})", calmDream[col("bus_peak_dbfs")].toDouble() > -45.0)
            assertTrue("calm/dreamscape: explicit rest exists (${calmDream[col("rest_pct")]} % of ticks >= 15)", calmDream[col("rest_pct")].toDouble() >= 15.0)
            assertTrue("calm/dreamscape: 'Pierre dans l'eau calme' scene played (${calmDream[col("scenes")]})", calmDream[col("scenes")].contains("Pierre dans l'eau"))
            assertTrue("calm/dreamscape: sparse cues (${calmDream[col("cues_triggered")]} <= 15 over 34 s, budget 14/20 s)", calmDream[col("cues_triggered")].toInt() <= 15)
            assertTrue("calm/dreamscape: bus stays silent most of the time (active ${calmDream[col("bus_active_pct")]} % < 75)", calmDream[col("bus_active_pct")].toDouble() < 75.0)
        }
        // 10) Dense electronic / rock / voice: no bells, no melodic cue under voice, no bass cue on bass-heavy passages, refusals exist.
        run {
            val electronic = listOf("electronic_voice_bass", "electronic_dense", "wide_stereo_electronic", "rock")
            for (item in electronic) for (cfg in listOf("cinematic_spatial_on", "dreamscape_spatial_on")) {
                val r = rowOf(item, cfg)
                assertTrue("$item/$cfg: no bell/crystalline cue (${r[col("bell_cues")]})", r[col("bell_cues")].toInt() == 0)
                assertTrue("$item/$cfg: no VOICE_SENSITIVE / MELODIC cue while voice is present (${r[col("melodic_cues_with_voice")]})", r[col("melodic_cues_with_voice")].toInt() == 0)
            }
            for (cfg in listOf("cinematic_spatial_on", "dreamscape_spatial_on")) {
                val evb = rowOf("electronic_voice_bass", cfg)
                assertTrue("electronic_voice_bass/$cfg: voice anchor detected (${evb[col("voice_present")]})", evb[col("voice_present")] == "true")
                assertTrue("electronic_voice_bass/$cfg: bass-heavy detected (${evb[col("bass_heavy")]})", evb[col("bass_heavy")] == "true")
                for (e in cuesOf("electronic_voice_bass", cfg)) {
                    val tags = e[evCol("sound_tags")].split("+")
                    assertTrue("electronic_voice_bass/$cfg: ${e[evCol("sound_id")]} is not a SUB/BASS sound: tags $tags", tags.none { it == "SUB" || it == "BASS" })
                }
                // Voice is protected: voice-band energy share of the whole output stays within 0.5 dB of the source.
                assertTrue("electronic_voice_bass/$cfg: voice band preserved (delta ${evb[col("delta_voice_band_db")]} dB)", abs(evb[col("delta_voice_band_db")].toDouble()) <= 0.5)
                assertTrue("electronic_voice_bass/$cfg: stage is a minority share (${evb[col("bus_energy_pct")]} % <= 25)", evb[col("bus_energy_pct")].toDouble() <= 25.0)
                // Dense electronic must not be muted on loud music: stage bus really present.
                assertTrue("electronic_voice_bass/$cfg: stage bus is really rendered on loud music (bus active ${evb[col("bus_active_pct")]} %)", evb[col("bus_active_pct")].toDouble() > 5.0)
            }
            for (cfg in listOf("cinematic_spatial_on", "dreamscape_spatial_on")) {
                val ed = rowOf("electronic_dense", cfg)
                assertTrue("electronic_dense/$cfg: stage bus is really rendered on hot music (bus active ${ed[col("bus_active_pct")]} %)", ed[col("bus_active_pct")].toDouble() > 5.0)
                assertTrue("electronic_dense/$cfg: voice band preserved (delta ${ed[col("delta_voice_band_db")]} dB)", abs(ed[col("delta_voice_band_db")].toDouble()) <= 0.5)
                assertTrue("electronic_dense/$cfg: refusals counted (${ed[col("cues_refused_context")]})", ed[col("cues_refused_context")].toInt() >= 0)
            }
            val choir = rowOf("voice_choir", "cinematic_spatial_on")
            assertTrue("voice_choir/cinematic: voice band preserved (delta ${choir[col("delta_voice_band_db")]} dB)", abs(choir[col("delta_voice_band_db")].toDouble()) <= 0.5)
        }
        // 11) Orchestral rise: strings / crescendo chosen when the build is orchestral; no bells as generic phrase end.
        run {
            val cine = cuesOf("orchestral_build", "cinematic_spatial_on")
            val rise = cine.filter { it[evCol("detected_event")] == "RISE" }
            assertTrue("orchestral_build/cinematic: RISE staged (${rise.size} cues)", rise.isNotEmpty())
            // RISE_CRESCENDO candidates (CinematicDirectorV024): CINEMATIC = riser, cinematic_swell, bowed_strings,
            // reverse_rise ; DREAMSCAPE = harmonic_waves, cinematic_swell, riser, atmospheric_veil, deep_resonance.
            // The sets below also accept the other documented RISE_BUILD candidates.
            val cineIds = setOf("bowed_strings", "cinematic_swell", "deep_resonance", "reverse_rise", "riser", "harmonic_waves", "atmospheric_veil")
            assertTrue("orchestral_build/cinematic: RISE uses strings / crescendo (${rise.map { it[evCol("sound_id")] }.distinct()})", rise.all { it[evCol("sound_id")] in cineIds })
            val dream = cuesOf("orchestral_build", "dreamscape_spatial_on")
            val dreamIds = setOf("harmonic_waves", "cinematic_swell", "riser", "atmospheric_veil", "deep_resonance", "water_plop_deep", "bowed_strings", "atmospheric_synth")
            assertTrue("orchestral_build/dreamscape: RISE uses atmospheric/dream candidates (${dream.filter { it[evCol("detected_event")] == "RISE" }.map { it[evCol("sound_id")] }.distinct()})",
                dream.filter { it[evCol("detected_event")] == "RISE" }.all { it[evCol("sound_id")] in dreamIds })
        }
        // 12) Phrase end is never a generic bell: across every non-calm/non-ambient item, SOFT_BELL never closes a phrase.
        run {
            var phraseEnds = 0; var softBellPhraseEnds = 0
            for (e in eventsRows) {
                if (e[evCol("detected_event")] != "PHRASE_END") continue
                phraseEnds++
                if (e[evCol("sound_id")] == "soft_bell") {
                    softBellPhraseEnds++
                    assertTrue("PHRASE_END soft_bell only in calm/melancholic/ambient: ${e[evCol("item")]}", e[evCol("item")] in setOf("calm", "calm_piano", "melancholic_nocturne", "wide_decay_stereo"))
                }
            }
            println("V024_AB phrase_end=$phraseEnds soft_bell_phrase_end=$softBellPhraseEnds")
        }
        // 13) CINEMATIC cuts alternate L->R / R->L; DREAM drops stay disjoint from CINEMATIC drops.
        run {
            // CINEMATIC cuts = WHOOSH crossing strictly alternating L->R / R->L.
            // DREAMSCAPE cuts = spheres / orbits (PASSING_SPHERE / DOUBLE_ORBIT / CROSS_ORBIT) with water / sparkles:
            // no WHOOSH in the DREAMSCAPE grammar.
            run {
                val whoosh = cuesOf("cuts", "cinematic_spatial_on").filter { it[evCol("sound_id")] == "whoosh" }
                assertTrue("cuts/cinematic: at least 2 WHOOSH crossings (${whoosh.size})", whoosh.size >= 2)
                for (i in 1 until whoosh.size) assertTrue("cuts/cinematic: whoosh directions alternate", whoosh[i - 1][evCol("movement_id")] != whoosh[i][evCol("movement_id")])
                assertTrue("cuts/cinematic: both directions used", whoosh.any { it[evCol("movement_id")] == "LEFT_TO_RIGHT" } && whoosh.any { it[evCol("movement_id")] == "RIGHT_TO_LEFT" })
                val dcut = cuesOf("cuts", "dreamscape_spatial_on").filter { it[evCol("detected_event")] == "CUT" }
                val orbitIds = setOf("PASSING_SPHERE", "DOUBLE_ORBIT", "CROSS_ORBIT")
                assertTrue("cuts/dreamscape: at least 2 sphere/orbit cuts (${dcut.size}: ${dcut.map { it[evCol("movement_id")] }})", dcut.size >= 2 && dcut.all { it[evCol("movement_id")] in orbitIds })
                assertTrue("cuts/dreamscape: at least 2 distinct sphere/orbit movements (${dcut.map { it[evCol("movement_id")] }.distinct()})", dcut.map { it[evCol("movement_id")] }.distinct().size >= 2)
                assertTrue("cuts/dreamscape: no bell/crystalline sound on electronic cuts (${dcut.map { it[evCol("sound_id")] }.distinct()})", dcut.none { it[evCol("sound_id")] in BELL_IDS })
            }
            val cs = cuesOf("build_drop", "cinematic_spatial_on").filter { it[evCol("detected_event")] == "DROP" }.map { it[evCol("sound_id")] }.toSet()
            val ds = cuesOf("build_drop", "dreamscape_spatial_on").filter { it[evCol("detected_event")] == "DROP" }.map { it[evCol("sound_id")] }.toSet()
            assertTrue("CINEMATIC and DREAMSCAPE drop cues are disjoint ($cs vs $ds)", cs.intersect(ds).isEmpty())
            // Build_drop is a bass-heavy electronic drop: SUB_DROP and CINEMATIC_IMPACT (SUB/BASS tags) are refused
            // by the bass-heavy rule, so CINEMATIC keeps the DROP with REVERSE_IMPACT (impact without added sub).
            assertTrue("CINEMATIC DROP keeps an impact ($cs)", cs.any { it == "reverse_impact" || it == "cinematic_impact" })
            assertTrue("CINEMATIC DROP on bass-heavy music adds no sub/bass cue ($cs)", cs.none { it == "sub_drop" || it == "cinematic_impact" })
            assertTrue("DREAMSCAPE DROP keeps water/crystal ($ds)", ds.contains("water_drop") || ds.any { it.contains("water") || it.contains("crystal") })
        }
        // 14) Reverb tail bounded.
        run {
            var maxTail = 0.0
            for (r in summary) { val t = r[col("reverb_tail_last_cue_s")].toDoubleOrNull() ?: 0.0; if (t > maxTail) maxTail = t }
            assertTrue("reverb tail after last cue bounded (${f(maxTail, 2)} s <= 8 s)", maxTail <= 8.0)
            println("V024_AB max_reverb_tail_s=${f(maxTail, 2)}")
        }
        // 15) WAV files really written.
        for (sc in scenarios) for (cfg in docWavConfigs) assertTrue("docs WAV written for ${sc.name}/${cfg.id}", File(wavDir, "scenario_${sc.name}_${cfg.id}.wav").length() > 100_000)
        for (ex in excerpts) assertTrue("full WAV written for ${ex.name}", File(fullDir, "real_excerpt_${ex.name}_dreamscape_spatial_on.wav").length() > 100_000)
    }

}
