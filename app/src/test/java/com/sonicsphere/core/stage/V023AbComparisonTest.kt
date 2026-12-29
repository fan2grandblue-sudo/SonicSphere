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
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v0.23 — reproducible A/B bench (JVM, off-line, 24 kHz stereo 16-bit like the v0.21 bank).
 *
 * It renders WAV files and CSV measurements so a human can LISTEN to the reference, the DIRECTOR
 * reference path, CINEMATIC, DREAMSCAPE, a raw spatial preset alone and SMART combined with that
 * preset, plus the isolated Cinematic/Dreamscape sound bus.
 *
 * Two families of material:
 *  - 8 real royalty-free excerpts already shipped with the v0.21 bank (Wikimedia Commons, licences
 *    in v021/manifest.json) — real music, real stereo, several profiles;
 *  - 4 procedurally synthesised reference mixes with a known ground truth (build + drop,
 *    break + resume, fast cuts, calm) so detection timestamps and latency can be compared with
 *    the real event time.
 *
 * Honest limits: this is an off-line JVM render (not real-time, no Pixel 6a). A rendered cue or a
 * measured movement does NOT prove it is audible or pleasant: docs/TEST_PROTOCOL_V023.md defines
 * the listening protocol that a human must still run.
 */
class V023AbComparisonTest {
    private val sr = 24000
    private val block = 256
    private val tickBlocks = 6 // 6 x 256 = 1536 samples = 64 ms at 24 kHz (close to the 50 ms EngineHub control loop)
    private val tickMs = 64L
    private val blockSec = block.toDouble() / sr
    private val t0 = 1_000_000L

    private enum class Cfg(val id: String, val style: AtmosphereStyle?, val preset: Boolean) {
        ORIGINAL("original", null, false),
        DIRECTOR("director", AtmosphereStyle.DIRECTOR, false),
        CINEMATIC("cinematic", AtmosphereStyle.CINEMATIC, false),
        DREAMSCAPE("dreamscape", AtmosphereStyle.DREAMSCAPE, false),
        PRESET("preset_spatial", null, true),
        COMBINED("combined", AtmosphereStyle.CINEMATIC, true),
    }

    private class Truth(val event: StageEvent, val fromMs: Long, val toMs: Long, val note: String)

    private class Scenario(
        val name: String, val title: String, val l: FloatArray, val r: FloatArray,
        val truth: List<Truth>, val clipStartSec: Double,
    )

    private class Excerpt(
        val name: String, val profile: String, val title: String, val author: String,
        val license: String, val sourceUrl: String, val l: FloatArray, val r: FloatArray,
    )

    private class EvLog(val firstSeenMs: Long, val label: String, val confidence: Float, val latencyMs: Int, val scene: String, val cues: Int)

    private class CueLog(
        val scheduledAtMs: Long, val triggeredAtMs: Long, val sound: StageSound, val movement: StageMovement,
        val gain: Float, val seed: Int, val scene: String, val event: StageEvent, val eventConfidence: Float,
        val detectorLatencyMs: Int, val audioStartSample: Int,
    ) {
        var measuredRmsDb = -120.0
        var measuredPeakDb = -120.0
        var measuredBalFirstDb = 0.0
        var measuredBalSecondDb = 0.0
        var measuredSwingDb = 0.0
    }

    private class Run(
        val cfg: Cfg,
        val outL: FloatArray, val outR: FloatArray,
        val scenes: List<String>, val events: List<EvLog>, val cues: List<CueLog>,
        val ticks: Int, val appliedTicks: Int, val noOpTicks: Int, val restTicks: Int,
        val scenesStarted: Int,
        val busPeak: Double, val busRmsDb: Double, val busBlocks: Long, val busRmsSum: Double,
        val busPeakTelemetry: Double, val voicesPeak: Int, val duckMaxDb: Double,
        val limiterMaxGrDb: Double, val limiterActiveBlocks: Long, val engineBlocks: Long,
        val cuesRendered: Long, val cuesCompleted: Long, val cuesDropped: Long,
        val analyzeUs: Double, val renderUs: Double, val realtimeX: Double,
        val callsAnalyze: Int,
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

    // ================================================================== procedural reference mixes (ground truth)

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

    private fun addNoiseHit(l: FloatArray, r: FloatArray, atSec: Double, amp: Double, decaySec: Double, bright: Boolean, seed: Int) {
        val i0 = max(0, (atSec * sr).toInt())
        val n = (decaySec * 6 * sr).toInt()
        var rng = (seed.toLong() * 6364136223846793005L + 1442695040888963407L)
        var prev = 0.0
        for (i in 0 until n) {
            val idx = i0 + i
            if (idx >= l.size) break
            rng = rng * 6364136223846793005L + 1442695040888963407L
            val w = ((rng ushr 40) and 0xFFFFFF).toInt() / 8388608.0 - 1.0
            val hp = if (bright) w - prev else (w + prev) * 0.5 // bright: first difference; dark: low-pass
            prev = w
            val env = exp(-i.toDouble() / (decaySec * sr)) * min(1.0, i / (0.002 * sr))
            val v = (hp * amp * env * 0.6).toFloat()
            l[idx] = (l[idx] + v).toFloat(); r[idx] = (r[idx] + v * 0.92f).toFloat()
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
        // Bright harmonic stab (saw-like partials): used by the "cuts" mix.
        val i0 = max(0, (startSec * sr).toInt()); val i1 = min(l.size, ((startSec + durSec) * sr).toInt())
        for (k in 1..7) addPartial(l, r, startSec, startSec + durSec, freq * k, amp / (k * 1.15), attackSec, releaseSec, pan = if (k % 2 == 0) 0.35f else -0.35f)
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
        // Pad C minor during the whole piece: one oscillator per note, quiet chord then a slow swell from 2 s to 9.5 s
        // (+6 dB, smooth), held through the 10 s drop layer (kick, bass, crash).
        val chord = doubleArrayOf(130.81, 196.0, 261.63, 311.13)
        for ((k, f) in chord.withIndex()) {
            val pan = if (k % 2 == 0) -0.3f else 0.3f
            addSwellPartial(l, r, 0.0, 16.0, f, 0.05, 0.12, 2.0, 9.5, 0.05, 0.8, pan)
        }
        // Build: rising tone + snare-roll-like noise hits, denser and louder towards 10 s.
        addPartial(l, r, 2.0, 10.0, 220.0, 0.0, 0.5, 0.05)
        for (k in 0 until 160) {
            val t = 2.0 + k * 0.05
            if (t >= 10.0) break
            val p = (t - 2.0) / 8.0
            val idx = (t * sr).toInt()
            val ph = 2 * PI * (220.0 * (t - 2.0) + 60.0 * p * p * 8.0) / 1.0
            val v = (sin(2 * PI * (220.0 + 520.0 * p) * t) * 0.085 * p).toFloat()
            if (idx in l.indices) { l[idx] = (l[idx] + v).toFloat(); r[idx] = (r[idx] + v).toFloat() }
            @Suppress("UNUSED_VARIABLE") val unused = ph
        }
        var s = 0.0
        while (s < 10.0) {
            val rate = if (s < 5.0) 0.5 else if (s < 7.5) 0.25 else 0.125
            s += rate
            if (s >= 9.9) break
            val amp = 0.05 + 0.06 * ((s - 2.0) / 8.0).coerceIn(0.0, 1.0)
            addNoiseHit(l, r, s, amp, 0.035, bright = true, seed = (s * 1000).toInt())
        }
        // Drop at 10.0 s: kick pattern, low bass, crash.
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
            ), clipStartSec = 8.6,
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
            while (t < section.second - 0.05) {
                addKick(l, r, t, 0.55, n + (section.third * 10).toInt()); t += 0.5; n++
            }
            t = section.first
            while (t < section.second - 0.05) {
                addNoiseHit(l, r, t + 0.25, 0.07, 0.03, bright = true, seed = 500 + n + (t * 100).toInt()); t += 0.5
            }
            addPartial(l, r, section.first, section.second, 73.42, 0.13, 0.02, 0.2, pan = 0f)
        }
        // Two soft chimes inside the break (musical content, not digital silence).
        addPartial(l, r, 10.4, 12.0, 587.33, 0.05, 0.02, 0.8, pan = 0.4f)
        addPartial(l, r, 12.2, 13.6, 698.46, 0.045, 0.02, 0.8, pan = -0.4f)
        normalize(l, r, 0.82)
        return Scenario(
            "break_resume", "Break instrumental (8,5–14 s) puis reprise à 14,0 s", l, r,
            listOf(
                Truth(StageEvent.BREAK, 8_500, 11_000, "chute d'énergie soutenue à 8,5 s, musique toujours présente"),
                Truth(StageEvent.RESUME, 14_000, 15_000, "retour des percussions et de la basse à 14,0 s"),
            ), clipStartSec = 12.8,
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
                // Block A: bright, loud, percussive.
                addLead(l, r, t, end - t, 293.66, 0.20, 0.008, 0.05)
                addLead(l, r, t, end - t, 440.0, 0.16, 0.008, 0.05)
                addLead(l, r, t, end - t, 587.33, 0.12, 0.008, 0.05)
                addNoiseHit(l, r, t, 0.20, 0.12, bright = true, seed = 900 + k)
                addKick(l, r, t, 0.35, 1000 + k)
            } else {
                // Block B: mellow, quiet, low.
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
            truth, clipStartSec = 2.4,
        )
    }

    private fun scenarioCalm(): Scenario {
        val dur = 16.0
        val l = FloatArray((dur * sr).toInt()); val r = FloatArray((dur * sr).toInt())
        addPartial(l, r, 0.0, dur, 130.81, 0.035, 1.2, 0.8, pan = -0.3f, vibratoHz = 0.15, vibratoDepth = 0.003)
        addPartial(l, r, 0.0, dur, 196.0, 0.030, 1.2, 0.8, pan = 0.3f, vibratoHz = 0.18, vibratoDepth = 0.003)
        addPartial(l, r, 0.0, dur, 261.63, 0.022, 1.2, 0.8, pan = -0.15f)
        val notes = doubleArrayOf(523.25, 587.33, 659.25, 587.33, 440.0, 523.25, 392.0, 440.0, 523.25, 587.33)
        for ((i, f) in notes.withIndex()) {
            val at = 0.8 + i * 1.45
            if (at > dur - 1.6) break
            addPartial(l, r, at, at + 2.0, f, 0.060, 0.03, 1.7, pan = if (i % 2 == 0) 0.25f else -0.25f)
            addPartial(l, r, at, at + 2.0, f * 2, 0.022, 0.03, 1.5, pan = if (i % 2 == 0) -0.2f else 0.2f)
        }
        normalize(l, r, 0.80)
        return Scenario("calm", "Passage calme et atmosphérique (aucun événement structurel attendu)", l, r, emptyList(), clipStartSec = 5.0)
    }

    // ================================================================== real excerpts (v0.21 bank)

    private fun res(path: String): File {
        val url = javaClass.classLoader!!.getResource(path) ?: error("missing test resource $path")
        return File(url.toURI())
    }

    private fun loadExcerpts(): List<Excerpt> {
        val manifest = res("v021/manifest.json").readText()
        val arr = JSONObject(manifest).getJSONArray("excerpts")
        val out = ArrayList<Excerpt>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val rel = o.getString("file")
            val name = rel.substringAfterLast('/').removeSuffix(".wav")
            val (l, r) = readWav24kStereo(res(rel))
            out += Excerpt(name, o.getString("profile"), o.getString("title"), o.getString("author"), o.getString("license"), o.getString("source_url"), l, r)
        }
        return out
    }

    // ================================================================== simulation

    private fun presetLayer(): LayerConfig = LayerConfig(
        id = "preset_orbit4d", type = EffectType.ORBIT_4D, enabled = true, mix = 0.7f, gainDb = 0f,
        params = mapOf(
            "speed" to 0.11f, "radius" to 0.85f, "depth" to 0.35f, "elevation" to 0.25f,
            "distance" to 0.35f, "width" to 0.6f, "hrtf" to 0.65f,
        ),
    )

    /**
     * Runs one configuration on one stereo excerpt.
     * [muteEngineInput] = solo mode: the engine still receives the real music (same analysis, same
     * level reference, same AGC) but muting it in the output (EngineCore.setStageSolo), so the
     * rendered output is the stage bus at EXACTLY its level in the real mix (never boosted).
     */
    private fun simulate(l: FloatArray, r: FloatArray, cfg: Cfg, muteEngineInput: Boolean = false): Run {
        val style = cfg.style
        // Historical v0.23 bench: pinned to the v0.23 stage system and the v0.23 stage engine. The
        // v0.24 sound synthesis is shared, so re-running this bench slightly differs from the published
        // v0.23 CSVs/WAV (kept untouched under docs/measurements/v023). The live app uses v0.24.
        val smart: SmartEngine? = if (style != null) {
            SmartEngine(sr, legacyStageV023 = true).also {
                it.updateConfig(it.config.copy(aiEnabled = false, atmosphereEnabled = true, atmosphereStyle = style))
            }
        } else null
        val engine = EngineCore(sr)
        engine.setLegacyStageV023(true)
        val layers = if (cfg.preset) listOf(presetLayer()) else emptyList()
        engine.setParams(EngineParams(layers = layers, bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
        if (muteEngineInput) engine.setStageSolo(true)
        val totalBlocks = l.size / block
        val outL = FloatArray(totalBlocks * block); val outR = FloatArray(totalBlocks * block)
        val iL = FloatArray(block); val iR = FloatArray(block); val oL = FloatArray(block); val oR = FloatArray(block)
        val levels = FloatArray(AtmosphereLibrary.SIZE)

        var ticks = 0; var appliedTicks = 0; var noOpTicks = 0; var restTicks = 0; var scenesStarted = 0
        var lastScene = ""
        val scenes = ArrayList<String>()
        val events = ArrayList<EvLog>()
        val cues = ArrayList<CueLog>()
        var lastEvLabel: StageEvent = StageEvent.NONE
        var lastDirEv = ""
        class Queued(val c: StageCueSpec, val ev: StageEvent, val conf: Float, val lat: Int)
        // Time-ordered queue (earliest atMs first, seed breaks ties): a cue planned for 4.2 s is never stuck behind a later one.
        val queue = java.util.PriorityQueue<Queued>(compareBy<Queued> { it.c.atMs }.thenBy { it.c.seed })
        var queueStyle: AtmosphereStyle? = null
        var lastStageAtmoOff = false
        var busPeakT = 0.0; var busBlocks = 0L; var busRmsSum = 0.0
        var voicesPeak = 0; var duckMax = 0.0; var limiterMaxGr = 0.0; var limiterActive = 0L
        var analyzeNanos = 0L; var renderNanos = 0L; var analyzeCalls = 0
        var processed = 0
        val dirAtmo = cfg == Cfg.DIRECTOR
        val stageOn = cfg == Cfg.CINEMATIC || cfg == Cfg.DREAMSCAPE || cfg == Cfg.COMBINED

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
                if (lastStageAtmoOff) { engine.setAtmosphere(false, null); lastStageAtmoOff = false }
                engine.setStage(true, style)
                if (queueStyle != style) { queue.clear(); queueStyle = style }
                if (sp.event != StageEvent.NONE && sp.event != lastEvLabel) {
                    events += EvLog(t - t0, sp.event.label, sp.eventConfidence, sp.eventLatencyMs, sp.scene, sp.cues.size)
                }
                lastEvLabel = sp.event
                if (sp.rest) restTicks++
                if (sp.noOp) noOpTicks++
                if (!sp.noOp && !sp.rest && sp.cues.isNotEmpty()) appliedTicks++
                if (!sp.rest && sp.scene.isNotBlank() && sp.scene != lastScene) {
                    scenesStarted++; scenes += "${sp.scene}@${(t - t0) / 1000.0}s"; lastScene = sp.scene
                } else if (sp.rest) lastScene = ""
                // The originating event is stored with each cue when it is scheduled (a later plan may carry another event).
                for (c in sp.cues) if (queue.size < 32) queue.add(Queued(c, sp.event, sp.eventConfidence, sp.eventLatencyMs))
                while (queue.isNotEmpty() && queue.peek().c.atMs <= t) {
                    val q = queue.poll()
                    val c = q.c
                    val phase = ((c.seed.toLong() * 2654435761L) and 0xFFFFL).toFloat() / 65536f
                    engine.triggerStageCue(c.sound.ordinal, c.movement.ordinal, c.gain, phase, c.seed)
                    if (!muteEngineInput) {
                        cues += CueLog(
                            c.atMs, t, c.sound, c.movement, c.gain, c.seed, sp.scene, q.ev,
                            q.conf, q.lat, processed * block,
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
                } else if (dirAtmo) {
                    if (tel.atmoBedPeak > busPeakT) busPeakT = tel.atmoBedPeak.toDouble()
                    if (tel.atmoBedRms > 1e-6f) { busBlocks++; busRmsSum += db(tel.atmoBedRms.toDouble()) }
                    if (abs(tel.atmoDuckDb) > duckMax) duckMax = abs(tel.atmoDuckDb).toDouble()
                }
                processed++
            }
        }
        smart?.musicAi?.close()
        val calls = analyzeCalls.coerceAtLeast(1)
        val analyzeUs = analyzeNanos / 1000.0 / calls
        val renderUs = renderNanos / 1000.0 / totalBlocks
        val realtimeX = (blockSec * 1e6) / (analyzeUs + renderUs).coerceAtLeast(1e-6)
        return Run(
            cfg, outL, outR, scenes, events, cues, ticks, appliedTicks, noOpTicks, restTicks, scenesStarted,
            peakOf(outL, outR), 0.0, busBlocks, busRmsSum, busPeakT, voicesPeak, duckMax,
            limiterMaxGr, limiterActive, engine.telemetry.blocks, engine.stageCuesPlayed(), engine.stageCuesCompleted(),
            engine.stageCuesDropped(), analyzeUs, renderUs, realtimeX, calls,
        )
    }

    /** Analyses the isolated bus for each logged cue: level, peak and L/R balance of both halves. */
    private fun measureCues(cues: List<CueLog>, busL: FloatArray, busR: FloatArray) {
        for (c in cues) {
            val start = c.audioStartSample.coerceIn(0, busL.size - 1)
            val n = (c.sound.durationSec * sr).toInt()
            val end = min(busL.size, start + n + (1.8 * sr).toInt())
            if (end <= start + 10) continue
            c.measuredRmsDb = db(rms(busL, busR, start, end))
            c.measuredPeakDb = db(peakOf(busL.copyOfRange(start, end), busR.copyOfRange(start, end)))
            val dryEnd = min(busL.size, start + n)
            val mid = start + (dryEnd - start) / 2
            c.measuredBalFirstDb = balanceDb(busL, busR, start, mid)
            c.measuredBalSecondDb = balanceDb(busL, busR, mid, dryEnd)
            c.measuredSwingDb = c.measuredBalFirstDb - c.measuredBalSecondDb
        }
    }

    // ================================================================== CSV helpers

    private fun esc(s: String): String = if (s.contains(',') || s.contains('"') || s.contains('\n')) "\"" + s.replace("\"", "\"\"") + "\"" else s

    private fun f(v: Double, d: Int = 2): String = String.format(Locale.US, "%.${d}f", v)

    private val summaryHeader = listOf(
        "item", "kind", "config", "style", "duration_s",
        "src_rms_dbfs", "src_peak_dbfs", "src_balance_db", "src_width_db",
        "out_rms_dbfs", "out_peak_dbfs", "true_peak_est_dbtp", "out_balance_db", "out_width_db", "out_corr",
        "delta_rms_db",
        "bus_peak_dbfs", "bus_rms_dbfs", "bus_energy_pct", "bus_active_pct",
        "duck_max_db", "limiter_max_gr_db", "limiter_active_pct",
        "max_sample_jump", "zero_run_ms", "render_realtime_x",
        "ticks", "applied_pct", "noop_pct", "rest_pct",
        "scenes_started", "events_detected", "scenes",
        "cues_scheduled", "cues_rendered", "cues_completed", "cues_dropped", "voices_peak",
        "truth", "truth_match", "notes",
    )

    private fun summaryRow(
        item: String, kind: String, run: Run, srcL: FloatArray, srcR: FloatArray,
        busL: FloatArray?, busR: FloatArray?, truth: List<Truth>?, note: String,
    ): List<String> {
        val srcRms = rms(srcL, srcR); val outRms = rms(run.outL, run.outR)
        val outPeak = peakOf(run.outL, run.outR)
        val outEnergy = outRms * outRms
        // Isolated bus when available (stage configs); otherwise the engine telemetry of the run.
        val busPeakDb: Double
        val busRmsDb: Double
        val busActivePct: Double
        if (busL != null && busR != null) {
            val br = rms(busL, busR)
            busPeakDb = peakDb(busL, busR)
            busRmsDb = db(br)
            var blocksOn = 0
            val totalBlocks = busL.size / block
            var zero = 0
            // "Active" = the isolated bus is audible in that 10.7 ms block: peak above -60 dBFS.
            // (The drain gate itself goes down to digital silence at -90 dBFS; a -80 dB tail is not audible.)
            for (b in 0 until totalBlocks) {
                for (i in 0 until block) if (abs(busL[b * block + i]) > 0.001f || abs(busR[b * block + i]) > 0.001f) { zero = 1; break }
                if (zero == 1) { blocksOn++; zero = 0 }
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
        val evStr = run.events.joinToString(";") { "${it.label}@${f(it.firstSeenMs / 1000.0, 2)}s" }
        val scStr = run.scenes.joinToString(";") { it.replace(',', ' ') }
        return listOf(
            item, kind, run.cfg.id, run.cfg.style?.name ?: (if (run.cfg.preset) "PRESET_ORBIT_4D" else "SOURCE"), f(srcL.size.toDouble() / sr, 2),
            f(db(srcRms)), f(peakDb(srcL, srcR)), f(balanceDb(srcL, srcR)), f(widthSideMidDb(srcL, srcR)),
            f(db(outRms)), f(db(outPeak)), f(truePeakDb(run.outL, run.outR)), f(balanceDb(run.outL, run.outR)),
            f(widthSideMidDb(run.outL, run.outR)), f(correlation(run.outL, run.outR)),
            f(db(outRms) - db(srcRms)),
            f(busPeakDb), f(busRmsDb), f(busEnergyPct), f(busActivePct),
            f(run.duckMaxDb), f(run.limiterMaxGrDb), f(if (run.engineBlocks > 0) 100.0 * run.limiterActiveBlocks / run.engineBlocks else 0.0),
            f(maxSampleJump(run.outL, run.outR), 3), f(longestZeroRunMs(run.outL, run.outR), 1), f(run.realtimeX, 1),
            run.ticks.toString(), f(if (run.ticks > 0) 100.0 * run.appliedTicks / run.ticks else 0.0, 1),
            f(if (run.ticks > 0) 100.0 * run.noOpTicks / run.ticks else 0.0, 1),
            f(if (run.ticks > 0) 100.0 * run.restTicks / run.ticks else 0.0, 1),
            run.scenesStarted.toString(), esc(evStr), esc(scStr),
            run.cues.size.toString(), run.cuesRendered.toString(), run.cuesCompleted.toString(), run.cuesDropped.toString(), run.voicesPeak.toString(),
            esc(truthStr), esc(matchStr), esc(note),
        )
    }

    // ================================================================== the bench

    @Test
    fun abBenchScenariosRealExcerptsPresetAndCombinedRendersWavAndCsv() {
        val root = repoRoot()
        val docsDir = File(root, "docs/measurements/v023").apply { mkdirs() }
        val wavDir = File(docsDir, "wav").apply { mkdirs() }
        val fullDir = File(root, "app/build/reports/v023_ab/wav").apply { mkdirs() }
        val summary = ArrayList<List<String>>()
        val eventsRows = ArrayList<List<String>>()

        // ---------------------------------------------------- A. ground-truth scenarios
        val scenarios = listOf(scenarioBuildDrop(), scenarioBreakResume(), scenarioCuts(), scenarioCalm())
        val configs = listOf(Cfg.ORIGINAL, Cfg.DIRECTOR, Cfg.CINEMATIC, Cfg.DREAMSCAPE, Cfg.PRESET, Cfg.COMBINED)
        val clipSamples = (4.0 * sr).toInt()

        for (sc in scenarios) {
            val clipFrom = (sc.clipStartSec * sr).toInt().coerceAtMost(max(0, sc.l.size - clipSamples))
            writeWav(File(fullDir, "scenario_${sc.name}_source.wav"), sc.l, sc.r)
            writeWav(File(wavDir, "sc_${sc.name}_source.wav"), sc.l, sc.r, clipFrom, min(sc.l.size, clipFrom + clipSamples))
            for (cfg in configs) {
                val run = simulate(sc.l, sc.r, cfg)
                val isStage = cfg == Cfg.CINEMATIC || cfg == Cfg.DREAMSCAPE
                var iso: Run? = null
                if (isStage) {
                    iso = simulate(sc.l, sc.r, cfg, muteEngineInput = true)
                    measureCues(run.cues, iso.outL, iso.outR)
                }
                writeWav(File(fullDir, "scenario_${sc.name}_${cfg.id}.wav"), run.outL, run.outR)
                if (cfg != Cfg.ORIGINAL) {
                    writeWav(File(wavDir, "sc_${sc.name}_${cfg.id}.wav"), run.outL, run.outR, clipFrom, min(run.outL.size, clipFrom + clipSamples))
                }
                if (iso != null) {
                    writeWav(File(fullDir, "scenario_${sc.name}_bus_${cfg.id}.wav"), iso.outL, iso.outR)
                    writeWav(File(wavDir, "sc_${sc.name}_bus_${cfg.id}.wav"), iso.outL, iso.outR, clipFrom, min(iso.outL.size, clipFrom + clipSamples))
                }
                val note = when {
                    cfg == Cfg.ORIGINAL -> "PCM de référence (aucun traitement)"
                    cfg == Cfg.PRESET -> "preset ORBIT_4D seul (mix 0,7 ; vitesse 0,11 Hz) via EngineCore, sans SMART"
                    cfg == Cfg.COMBINED -> "preset ORBIT_4D + bus de scène CINEMATIC (SMART)"
                    cfg == Cfg.DIRECTOR -> "chemin v0.22 inchangé (AtmosphereMixer via EngineHub)"
                    else -> "bus de scène v0.23 seul (SpatialUnit + ReverbUnit partagé), mixé avant le limiteur"
                }
                summary += summaryRow(sc.name, "scenario", run, sc.l, sc.r, iso?.outL, iso?.outR, sc.truth, note)
                // Cue / movement timeline with the really rendered time window.
                for ((i, c) in run.cues.withIndex()) {
                    eventsRows += listOf(
                        sc.name, cfg.id, i.toString(), (c.triggeredAtMs - t0).toString(), c.scheduledAtMs.toString(),
                        c.event.name, f(c.eventConfidence.toDouble(), 2), c.detectorLatencyMs.toString(),
                        esc(c.scene), c.sound.id, esc(c.sound.label), c.sound.family.name, c.movement.name, esc(c.movement.label),
                        f(c.gain.toDouble(), 2), c.seed.toString(),
                        f(c.audioStartSample.toDouble() / sr, 3), f(c.audioStartSample.toDouble() / sr + c.sound.durationSec, 3),
                        f(c.measuredRmsDb), f(c.measuredPeakDb), f(c.measuredBalFirstDb), f(c.measuredBalSecondDb), f(c.measuredSwingDb),
                    )
                }
                // Ground-truth check per scenario (asserted below, never hidden).
                if (sc.truth.isNotEmpty()) {
                    val hits = sc.truth.count { tr -> run.cues.any { it.event == tr.event && it.triggeredAtMs - t0 in tr.fromMs..tr.toMs } }
                    println("V023_AB scenario=${sc.name} cfg=${cfg.id} truth=$hits/${sc.truth.size} cues=${run.cues.size} events=${run.events.map { it.label + "@" + (it.firstSeenMs / 1000) }}")
                }
                println("V023_AB row scenario=${sc.name} cfg=${cfg.id} outPeak=${f(peakOf(run.outL, run.outR), 3)} outRms=${f(db(rms(run.outL, run.outR)))} bal=${f(balanceDb(run.outL, run.outR))} cues=${run.cues.size} rendered=${run.cuesRendered} voicesPeak=${run.voicesPeak} rt=${f(run.realtimeX, 1)}")
            }
        }

        // ---------------------------------------------------- B. 8 real excerpts x 6 configurations
        val excerpts = loadExcerpts()
        assertEquals("8 real royalty-free excerpts", 8, excerpts.size)
        val exClipFrom = (4.0 * sr).toInt()
        for ((idx, ex) in excerpts.withIndex()) {
            for (cfg in configs) {
                val run = simulate(ex.l, ex.r, cfg)
                val isStage = cfg == Cfg.CINEMATIC || cfg == Cfg.DREAMSCAPE
                var iso: Run? = null
                if (isStage) {
                    iso = simulate(ex.l, ex.r, cfg, muteEngineInput = true)
                    measureCues(run.cues, iso.outL, iso.outR)
                }
                writeWav(File(fullDir, "excerpt_${ex.name}_${cfg.id}.wav"), run.outL, run.outR)
                // Demo WAVs: one real excerpt (calm piano) in all six configurations.
                if (idx == 0) {
                    writeWav(File(wavDir, "excerpt_calm_piano_${cfg.id}.wav"), run.outL, run.outR, exClipFrom, min(run.outL.size, exClipFrom + clipSamples))
                }
                val note = "extrait réel libre : ${ex.title} — ${ex.author} (${ex.license})"
                summary += summaryRow(ex.name, "real_excerpt", run, ex.l, ex.r, iso?.outL, iso?.outR, null, note)
                for ((i, c) in run.cues.withIndex()) {
                    eventsRows += listOf(
                        ex.name, cfg.id, i.toString(), (c.triggeredAtMs - t0).toString(), c.scheduledAtMs.toString(),
                        c.event.name, f(c.eventConfidence.toDouble(), 2), c.detectorLatencyMs.toString(),
                        esc(c.scene), c.sound.id, esc(c.sound.label), c.sound.family.name, c.movement.name, esc(c.movement.label),
                        f(c.gain.toDouble(), 2), c.seed.toString(),
                        f(c.audioStartSample.toDouble() / sr, 3), f(c.audioStartSample.toDouble() / sr + c.sound.durationSec, 3),
                        f(c.measuredRmsDb), f(c.measuredPeakDb), f(c.measuredBalFirstDb), f(c.measuredBalSecondDb), f(c.measuredSwingDb),
                    )
                }
                println("V023_AB row excerpt=${ex.name} cfg=${cfg.id} outPeak=${f(peakOf(run.outL, run.outR), 3)} outRms=${f(db(rms(run.outL, run.outR)))} bal=${f(balanceDb(run.outL, run.outR))} cues=${run.cues.size} rendered=${run.cuesRendered} rt=${f(run.realtimeX, 1)}")
            }
        }

        // ---------------------------------------------------- C. write the CSV files
        val summaryCsv = StringBuilder()
        summaryCsv.append(summaryHeader.joinToString(",")).append('\n')
        for (row in summary) summaryCsv.append(row.joinToString(",")).append('\n')
        File(docsDir, "ab_summary.csv").writeText(summaryCsv.toString())

        val eventsCsv = StringBuilder()
        eventsCsv.append(
            listOf(
                "item", "config", "index", "triggered_ms_from_start", "scheduled_abs_ms", "detected_event", "event_confidence",
                "detector_latency_ms", "scene", "sound_id", "sound_label", "sound_family", "movement_id", "movement_label",
                "gain", "seed", "start_s", "end_s", "measured_rms_dbfs", "measured_peak_dbfs",
                "measured_balance_first_half_db", "measured_balance_second_half_db", "measured_swing_db",
            ).joinToString(",")
        ).append('\n')
        for (row in eventsRows) eventsCsv.append(row.joinToString(",")).append('\n')
        File(docsDir, "ab_events.csv").writeText(eventsCsv.toString())
        File(docsDir, "wav").mkdirs()
        println("V023_AB wrote ${summary.size} summary rows, ${eventsRows.size} cue rows -> ${docsDir.absolutePath}")

        // ---------------------------------------------------- D. acceptance checks read from the data
        val byKey = summary.associateBy { it[0] + "|" + it[2] }
        fun rowOf(item: String, cfg: String) = byKey.getValue("$item|$cfg")
        fun cuesOf(item: String, cfg: String): List<List<String>> = eventsRows.filter { it[0] == item && it[1] == cfg }
        // 1) No clipping, no wrapped samples, finite output everywhere.
        for (r in summary) {
            val name = r[0] + "|" + r[2]
            assertTrue("$name: no clipping (out peak ${r[10]} dBFS)", r[10].toDouble() <= -0.2)
            assertTrue("$name: finite peak / balance", r[10].toDouble().isFinite() && r[12].toDouble().isFinite())
            // Sample-to-sample jumps of dense real music can exceed 1.0: only a full-scale overflow would be a wrap.
        }
        // 2) The original is the untouched reference; DIRECTOR stays the clean v0.22 reference path.
        for (sc in scenarios) {
            val src = rowOf(sc.name, "original"); val dir = rowOf(sc.name, "director")
            assertTrue("${sc.name}: original = reference PCM (delta RMS ${src[15]} dB)", abs(src[15].toDouble()) <= 1e-6)
            assertTrue("${sc.name}: DIRECTOR within 0.5 dB RMS of the source (${dir[15]} dB)", abs(dir[15].toDouble()) <= 0.5)
            assertTrue("${sc.name}: DIRECTOR keeps stereo balance (delta ${dir[12].toDouble() - dir[7].toDouble()} dB)", abs(dir[12].toDouble() - dir[7].toDouble()) <= 0.25)
            assertTrue("${sc.name}: DIRECTOR bed stays discrete (peak ${dir[16]} dBFS <= -15)", dir[16].toDouble() <= -15.0)
        }
        // 3) CINEMATIC / DREAMSCAPE alone never break the music balance, do not rely on the limiter, stay bounded.
        for (sc in scenarios) for (c in listOf("cinematic", "dreamscape")) {
            val r = rowOf(sc.name, c)
            assertTrue("${sc.name}/$c: balance shift <= 1.0 dB (${r[12].toDouble() - r[7].toDouble()} dB)", abs(r[12].toDouble() - r[7].toDouble()) <= 1.0)
            assertTrue("${sc.name}/$c: RMS change bounded (${r[15]} dB)", r[15].toDouble() in -1.0..2.5)
            assertTrue("${sc.name}/$c: limiter not used to compensate (max GR ${r[21]} dB)", r[21].toDouble() <= 0.2)
            assertTrue("${sc.name}/$c: cue budget respected (${r[33]} cues)", r[33].toInt() <= if (c == "dreamscape") 14 else 12)
            assertTrue("${sc.name}/$c: every scheduled cue was triggered in the engine (${r[34]}/${r[33]})", r[34].toInt() == r[33].toInt())
        }
        // 4) Ground truth: the music dictates the staging (no timer).
        for (cfg in listOf("cinematic", "dreamscape")) {
            val bd = cuesOf("build_drop", cfg)
            assertTrue("build_drop/$cfg: RISE staged during the 8 s build", bd.any { it[5] == "RISE" && it[3].toLong() in 2_000L..10_000L })
            assertTrue("build_drop/$cfg: DROP staged within 0.8 s of 10.0 s", bd.any { it[5] == "DROP" && it[3].toLong() in 10_000L..10_800L })
            val br = cuesOf("break_resume", cfg)
            assertTrue("break_resume/$cfg: BREAK staged (8.5-11.0 s)", br.any { it[5] == "BREAK" && it[3].toLong() in 8_500L..11_000L })
            assertTrue("break_resume/$cfg: RESUME staged (14.0-15.0 s)", br.any { it[5] == "RESUME" && it[3].toLong() in 14_000L..15_000L })
            val cutCues = cuesOf("cuts", cfg).filter { it[5] == "CUT" }
            assertTrue("cuts/$cfg: at least 3 cuts staged (${cutCues.size})", cutCues.size >= 3)
            val cutsTruth = scenarios.first { it.name == "cuts" }.truth
            val hits = cutsTruth.count { tr -> cutCues.any { it[3].toLong() in tr.fromMs..tr.toMs } }
            assertTrue("cuts/$cfg: at least 3 of 7 true cut boundaries matched ($hits/7)", hits >= 3)
            if (cfg == "cinematic") {
                val rise = bd.filter { it[5] == "RISE" }.map { it[9] }.toSet()
                val drop = bd.filter { it[5] == "DROP" }.map { it[9] }.toSet()
                assertTrue("build_drop/cinematic: RISE uses a veil / swell / strings ($rise)", rise.any { it == "atmospheric_veil" || it == "cinematic_swell" || it == "bowed_strings" })
                assertTrue("build_drop/cinematic: DROP uses impact + sub-drop ($drop)", drop.contains("cinematic_impact") && drop.contains("sub_drop"))
                assertTrue("build_drop/cinematic: DROP opens an expanding ring", bd.any { it[5] == "DROP" && it[12] == "EXPANDING_RING" })
                assertTrue("break_resume/cinematic: BREAK disperses (mist + radial diffusion)", br.any { it[5] == "BREAK" && it[9] == "mist" && it[12] == "RADIAL_DIFFUSION" })
                assertTrue("break_resume/cinematic: RESUME converges (far->near)", br.any { it[5] == "RESUME" && it[12] == "FAR_TO_NEAR" })
            } else {
                val drop = bd.filter { it[5] == "DROP" }.map { it[9] }.toSet()
                assertTrue("build_drop/dreamscape: DROP uses water drop + crystal ring ($drop)", drop.contains("water_drop") && drop.contains("crystal_drop"))
                assertTrue("break_resume/dreamscape: BREAK disperses (ethereal breath / mist radial)",
                    br.any { it[5] == "BREAK" && it[9] == "ethereal_breath" && it[12] == "RADIAL_DIFFUSION" })
                assertTrue("break_resume/dreamscape: RESUME converges (crystal far->near)", br.any { it[5] == "RESUME" && it[9] == "crystal_drop" && it[12] == "FAR_TO_NEAR" })
                assertTrue("cuts/dreamscape: cuts use a crystal / sparkle crossing", cutCues.any { it[9] == "crystal_drop" || it[9] == "digital_sparkles" })
            }
        }
        // 5) CINEMATIC cuts alternate L->R / R->L and the crossings are REAL in the soloed bus.
        for (cfg in listOf("cinematic", "dreamscape")) {
            for (curl in cuesOf("cuts", cfg).filter { it[5] == "CUT" }) {
                val b1 = curl[20].toDouble(); val b2 = curl[21].toDouble()
                if (curl[12] == "LEFT_TO_RIGHT") assertTrue("$cfg LEFT_TO_RIGHT cue really crosses: first half $b1 dB, second half $b2 dB", b1 > 1.0 && b2 < -1.0)
                if (curl[12] == "RIGHT_TO_LEFT") assertTrue("$cfg RIGHT_TO_LEFT cue really crosses: first half $b1 dB, second half $b2 dB", b1 < -1.0 && b2 > 1.0)
            }
        }
        run {
            val whoosh = cuesOf("cuts", "cinematic").filter { it[9] == "whoosh" }
            assertTrue("cuts/cinematic: at least 2 WHOOSH crossings (${whoosh.size})", whoosh.size >= 2)
            for (i in 1 until whoosh.size) {
                assertTrue("cuts/cinematic: whoosh directions alternate (${whoosh[i - 1][12]} -> ${whoosh[i][12]})", whoosh[i - 1][12] != whoosh[i][12])
            }
            assertTrue("cuts/cinematic: both directions are used", whoosh.any { it[12] == "LEFT_TO_RIGHT" } && whoosh.any { it[12] == "RIGHT_TO_LEFT" })
        }
        // 6) Soloed effects bus: bounded, audible, minority share, silent most of the time.
        for (sc in listOf("build_drop", "break_resume", "cuts")) {
            for (cfg in listOf("cinematic", "dreamscape")) {
                val r = rowOf(sc, cfg)
                assertTrue("$sc/$cfg: solo bus peak bounded (${r[16]} dBFS in -45..-8)", r[16].toDouble() in -45.0..-8.0)
                assertTrue("$sc/$cfg: solo bus is a real but minority energy share (${r[18]} %)", r[18].toDouble() in 0.05..25.0)
                assertTrue("$sc/$cfg: bus is silent most of the time (active ${r[19]} % < 90)", r[19].toDouble() < 90.0)
                assertTrue("$sc/$cfg: music priority respected (RMS delta ${r[15]} dB <= 2.5)", r[15].toDouble() <= 2.5)
            }
        }
        // Every scheduled cue of the scenarios is measurable on the solo bus (no ghost cue).
        for (er in eventsRows) {
            if (er[1] != "cinematic" && er[1] != "dreamscape") continue
            val item = er[0]
            assertTrue("$item/${er[1]}: cue ${er[9]} really present on the solo bus (RMS ${er[18]} dBFS)", er[18].toDouble() > -70.0)
            assertTrue("$item/${er[1]}: cue ${er[9]} stays below the bus ceiling (peak ${er[19]} dBFS)", er[19].toDouble() <= -8.5)
            // Staging latency: the cue must leave on the first control tick after its scheduled time (one 64 ms tick max).
            val delayMs = er[3].toLong() - (er[4].toLong() - 1_000_000L)
            assertTrue("$item/${er[1]}: cue ${er[9]} fired on time (queue delay ${delayMs} ms <= 70)", delayMs in 0L..70L)
        }
        // 7) CINEMATIC adds nothing during the calm scenario; DREAMSCAPE plays a calm scene then rests.
        run {
            val calmCine = rowOf("calm", "cinematic"); val calmDir = rowOf("calm", "director"); val calmDream = rowOf("calm", "dreamscape")
            assertTrue("calm/cinematic: NO_OP all along, no cue, no bed (bus RMS ${calmCine[17]} dBFS, cues ${calmCine[33]})", calmCine[33].toInt() == 0 && calmCine[17].toDouble() <= -80.0)
            assertTrue("calm/director: the v0.22 reference bed is still present (bus RMS ${calmDir[17]} dBFS)", calmDir[17].toDouble() > -60.0)
            assertTrue("calm/dreamscape: a calm scene is really rendered (bus peak ${calmDream[16]} dBFS > -45)", calmDream[16].toDouble() > -45.0)
            assertTrue("calm/dreamscape: explicit rest exists (${calmDream[29]} % of ticks >= 20)", calmDream[29].toDouble() >= 20.0)
            assertTrue("calm/dreamscape: bus stays silent a large part of the time (active ${calmDream[19]} % < 70)", calmDream[19].toDouble() < 70.0)
            assertTrue("calm/dreamscape: 'Pierre dans l'eau calme' scene played (${calmDream[32]})", calmDream[32].contains("Pierre dans l'eau"))
        }
        // 8) Three identities are truly distinct on the same material.
        run {
            val cs = cuesOf("build_drop", "cinematic").filter { it[5] == "DROP" }.map { it[9] }.toSet()
            val ds = cuesOf("build_drop", "dreamscape").filter { it[5] == "DROP" }.map { it[9] }.toSet()
            assertTrue("CINEMATIC and DREAMSCAPE drop cues are disjoint ($cs vs $ds)", cs.intersect(ds).isEmpty())
            val cin = rowOf("build_drop", "cinematic"); val dr = rowOf("build_drop", "director"); val dsc = rowOf("build_drop", "dreamscape")
            assertTrue("DIRECTOR has no stage cue (cues ${dr[33]})", dr[33].toInt() == 0)
            assertTrue("CINEMATIC and DREAMSCAPE differ in staging (${cin[33]} vs ${dsc[33]} cues / ${cin[32]} vs ${dsc[32]})",
                cin[33] != dsc[33] || cin[32] != dsc[32])
        }
        // 9) Preset alone vs SMART combined with the preset: SMART keeps the balance of the preset chain.
        for (sc in scenarios) {
            val pre = rowOf(sc.name, "preset_spatial"); val comb = rowOf(sc.name, "combined")
            assertTrue("${sc.name}: preset alone stays bounded (delta RMS ${pre[15]} dB)", pre[15].toDouble() in -3.0..1.0)
            assertTrue("${sc.name}: combined keeps the preset's balance (delta ${comb[12].toDouble() - pre[12].toDouble()} dB)", abs(comb[12].toDouble() - pre[12].toDouble()) <= 0.8)
            assertTrue("${sc.name}: combined stays within 2 dB RMS of the preset alone (${comb[15].toDouble() - pre[15].toDouble()} dB)", abs(comb[15].toDouble() - pre[15].toDouble()) <= 2.0)
            assertTrue("${sc.name}: combined renders the same cues as CINEMATIC alone (${comb[33]} vs ${rowOf(sc.name, "cinematic")[33]})", comb[33] == rowOf(sc.name, "cinematic")[33])
        }
        // 10) Real excerpts: SMART alone never shifts the stereo balance by more than 1 dB, never clips.
        for (ex in excerpts) for (c in listOf("director", "cinematic", "dreamscape")) {
            val r = rowOf(ex.name, c)
            assertTrue("${ex.name}/$c: balance shift ${r[12].toDouble() - r[7].toDouble()} dB <= 1.0", abs(r[12].toDouble() - r[7].toDouble()) <= 1.0)
            assertTrue("${ex.name}/$c: RMS change within 2.5 dB (${r[15]} dB)", r[15].toDouble() in -1.0..2.5)
            // Some royalty-free sources are mastered at 0 dBFS and already touch the safety limiter on their own
            // (measured in the 'original' row). The rule checked here: the stage never adds limiter work on top of
            // that, i.e. the limiter is not used to make room for the effect.
            val ownGr = rowOf(ex.name, "original")[21].toDouble()
            assertTrue("${ex.name}/$c: limiter not used to compensate (${r[21]} dB GR, source alone $ownGr dB)",
                r[21].toDouble() <= maxOf(0.2, ownGr + 0.05))
        }
    }
}
