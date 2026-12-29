package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.engine.EngineCore
import com.sonicsphere.core.engine.EngineParams
import com.sonicsphere.core.smart.SmartEngine
import kotlin.math.abs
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
 * v0.25 — reproducible A/B bench (JVM, off-line, 24 kHz stereo 16-bit like the v0.21 bank).
 *
 * Every item (10 synthetic scenarios + the 8 real royalty-free excerpts of the v0.21 bank) is
 * rendered through the REAL chain [SmartEngine(enableSpatialV025 = true) -> EngineCore -> MusicSpatialStageV025]
 * in seven configurations, SAME source and SAME duration:
 *  - original          : untouched PCM;
 *  - director          : SMART Immersive DIRECTOR (v0.25);
 *  - cinematic         : SMART Immersive CINEMATIC (v0.25);
 *  - dreamscape        : SMART Immersive DREAMSCAPE (v0.25);
 *  - global_only       : CINEMATIC with only the global spatial component (width / depth / spherical / reverb);
 *  - focus_only        : DREAMSCAPE with only the focus component;
 *  - bass_only         : CINEMATIC with only the Bass Intelligence component.
 *
 * Synthetic material: electro dense, electro + voiced lead + bass (synthetic substitute of the
 * commercial song « I Really Want to Stay at Your House », which cannot be shipped), rock, pop,
 * orchestral build, acoustic guitar, calm piano, bass-heavy, dominant voice, separated instruments.
 *
 * Outputs: docs/measurements/v025/ab_summary_v025.csv, ab_direction_v025.csv and selected WAVs in
 * docs/measurements/v025/wav/ (same clip for every configuration of an item).
 *
 * Honest limits: off-line JVM render on a cloud VM; no human listening; no Pixel 6a / Android 16;
 * true-peak is a 4x Hermite estimate; the Focus Engine does not separate sources.
 */
class V025AbComparisonTest {
    private val sr = 24000
    private val block = 256
    private val tickBlocks = 6
    private val tickMs = 64L
    private val blockSec = block.toDouble() / sr
    private val t0 = 1_000_000L
    private val docsDir = File(repoRoot(), "docs/measurements/v025")
    private val wavDir = File(docsDir, "wav")

    private enum class Cfg(val id: String, val style: AtmosphereStyle?, val mask: Int) {
        ORIGINAL("original", null, 0),
        DIRECTOR("director", AtmosphereStyle.DIRECTOR, SpatialDirectiveV025.COMPONENT_ALL),
        CINEMATIC("cinematic", AtmosphereStyle.CINEMATIC, SpatialDirectiveV025.COMPONENT_ALL),
        DREAMSCAPE("dreamscape", AtmosphereStyle.DREAMSCAPE, SpatialDirectiveV025.COMPONENT_ALL),
        GLOBAL_ONLY("global_only", AtmosphereStyle.CINEMATIC, SpatialDirectiveV025.COMPONENT_GLOBAL),
        FOCUS_ONLY("focus_only", AtmosphereStyle.DREAMSCAPE, SpatialDirectiveV025.COMPONENT_FOCUS),
        BASS_ONLY("bass_only", AtmosphereStyle.CINEMATIC, SpatialDirectiveV025.COMPONENT_BASS),
    }

    private class Item(
        val name: String, val kind: String, val title: String, val l: FloatArray, val r: FloatArray,
        /** True when the 10 s clip is written to docs/measurements/v025/wav (7 configurations each). */
        val shipWav: Boolean = false,
    )

    // ================================================================== measures

    private fun db(v: Double): Double = 20.0 * log10(v + 1e-12)

    private fun rms(l: FloatArray, r: FloatArray, from: Int, to: Int): Double {
        var s = 0.0
        for (i in from until to) s += l[i].toDouble() * l[i] + r[i].toDouble() * r[i]
        return sqrt(s / (2.0 * (to - from).coerceAtLeast(1)))
    }

    private fun balanceDb(l: FloatArray, r: FloatArray, from: Int, to: Int): Double {
        var sl = 0.0; var sr2 = 0.0
        for (i in from until to) { sl += l[i].toDouble() * l[i]; sr2 += r[i].toDouble() * r[i] }
        return 10.0 * log10((sl + 1e-20) / (sr2 + 1e-20))
    }

    private fun sideEnergyPct(l: FloatArray, r: FloatArray, from: Int, to: Int): Double {
        var side = 0.0; var tot = 0.0
        for (i in from until to) {
            val a = l[i].toDouble(); val b = r[i].toDouble(); val d = (a - b) * 0.5
            side += d * d; tot += a * a + b * b
        }
        return if (tot > 1e-20) 100.0 * side / tot else 0.0
    }

    private fun widthSideMidDb(l: FloatArray, r: FloatArray, from: Int, to: Int): Double {
        var mid = 0.0; var side = 0.0
        for (i in from until to) {
            val m = (l[i] + r[i]) * 0.5; val s = (l[i] - r[i]) * 0.5
            mid += m.toDouble() * m; side += s.toDouble() * s
        }
        return 10.0 * log10((side + 1e-20) / (mid + 1e-20))
    }

    private fun correlation(l: FloatArray, r: FloatArray, from: Int, to: Int): Double {
        var sl = 0.0; var sr2 = 0.0; var slr = 0.0
        for (i in from until to) { sl += l[i].toDouble() * l[i]; sr2 += r[i].toDouble() * r[i]; slr += l[i].toDouble() * r[i] }
        return slr / sqrt(sl * sr2 + 1e-20)
    }

    private fun peakOf(l: FloatArray, r: FloatArray): Double {
        var p = 0.0
        for (i in l.indices) p = maxOf(p, abs(l[i].toDouble()), abs(r[i].toDouble()))
        return p
    }

    /** True-peak estimate: 4x Hermite interpolation (an estimate, not an ITU-R BS.1770 meter). */
    private fun truePeakDb(l: FloatArray, r: FloatArray): Double {
        var p = peakOf(l, r)
        for (a in arrayOf(l, r)) {
            var i = 1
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
                i += 1
            }
        }
        return db(p)
    }

    private fun maxSampleJump(l: FloatArray, r: FloatArray): Double {
        var m = 0.0
        for (i in 1 until l.size) m = maxOf(m, abs(l[i] - l[i - 1]).toDouble(), abs(r[i] - r[i - 1]).toDouble())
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

    private fun lp(freq: Double): Biquad {
        val w0 = 2 * PI * freq / sr; val c = cos(w0); val alpha = sin(w0) / (2 * 0.70710678); val a0 = 1 + alpha
        return Biquad((1 - c) / 2 / a0, (1 - c) / a0, (1 - c) / 2 / a0, -2 * c / a0, (1 - alpha) / a0)
    }

    private fun hp(freq: Double): Biquad {
        val w0 = 2 * PI * freq / sr; val c = cos(w0); val alpha = sin(w0) / (2 * 0.70710678); val a0 = 1 + alpha
        return Biquad((1 + c) / 2 / a0, -(1 + c) / a0, (1 + c) / 2 / a0, -2 * c / a0, (1 - alpha) / a0)
    }

    /** Energy shares (percent of total energy): low < 180 Hz, high > 2.5 kHz, rest between. */
    private fun bandShares(l: FloatArray, r: FloatArray): DoubleArray {
        val lL = lp(180.0); val lR = lp(180.0); val hL = hp(2500.0); val hR = hp(2500.0)
        var low = 0.0; var high = 0.0; var tot = 0.0
        for (i in l.indices) {
            val a = l[i].toDouble(); val b = r[i].toDouble()
            val la = lL.process(a); val lb = lR.process(b)
            val ha = hL.process(a); val hb = hR.process(b)
            low += la * la + lb * lb; high += ha * ha + hb * hb; tot += a * a + b * b
        }
        val t = max(tot, 1e-20)
        val lw = 100.0 * min(low, t) / t
        val hg = 100.0 * min(high, t) / t
        return doubleArrayOf(lw, hg, max(0.0, 100.0 - lw - hg))
    }

    private fun voiceBandRatioDb(l: FloatArray, r: FloatArray): Double {
        val hi = min(2400.0, sr * 0.40)
        var band = 0.0; var tot = 0.0
        val hL = hp(300.0); val lL = lp(hi); val hR = hp(300.0); val lR = lp(hi)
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
            val buf = ByteArray(frames * 4); var p = 0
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

    private fun resource(rel: String): File =
        listOf(File(repoRoot(), "app/src/test/resources/$rel"), File("src/test/resources/$rel")).first { it.isFile }

    // ================================================================== synthesis (24 kHz, deterministic)

    private fun addTone(
        l: FloatArray, r: FloatArray, startSec: Double, endSec: Double, freq: Double, amp: Double,
        attackSec: Double = 0.01, releaseSec: Double = 0.05, pan: Float = 0f, decaySec: Double = 0.0,
        harmonics: Int = 1, hTilt: Double = 1.0, vibratoHz: Double = 0.0, vibratoDepth: Double = 0.0,
        swellTo: Double = 1.0, swellStartSec: Double = 0.0, swellEndSec: Double = 0.0, firstPartial: Int = 1,
        detuneRight: Double = 0.0,
    ) {
        val i0 = max(0, (startSec * sr).toInt()); val i1 = min(l.size, (endSec * sr).toInt())
        if (i1 <= i0) return
        val gl = sqrt(0.5 - 0.5 * pan.toDouble()); val gr = sqrt(0.5 + 0.5 * pan.toDouble())
        var phL = 0.0; var phR = 0.0
        for (i in i0 until i1) {
            val t = (i - i0).toDouble() / sr; val dur = (i1 - i0).toDouble() / sr
            var a = min(1.0, t / attackSec.coerceAtLeast(1e-3)) * min(1.0, (dur - t) / releaseSec.coerceAtLeast(1e-3))
            if (decaySec > 0.0) a *= exp(-t / decaySec)
            if (swellEndSec > swellStartSec) {
                val k = ((t - swellStartSec) / (swellEndSec - swellStartSec)).coerceIn(0.0, 1.0)
                a *= 1.0 + (swellTo - 1.0) * k
            }
            val f = freq * (1.0 + vibratoDepth * sin(2 * PI * vibratoHz * t))
            phL += 2 * PI * f / sr; phR += 2 * PI * f * (1.0 + detuneRight) / sr
            var vL = 0.0; var vR = 0.0
            for (k in firstPartial..harmonics) {
                if (f * k > 0.45 * sr) break
                val hk = 1.0 / k.toDouble().pow(hTilt)
                vL += sin(phL * k) * hk; vR += sin(phR * k) * hk
            }
            vL *= amp * a.coerceIn(0.0, 1.0); vR *= amp * a.coerceIn(0.0, 1.0)
            l[i] = (l[i] + vL * gl).toFloat(); r[i] = (r[i] + vR * gr).toFloat()
        }
    }

    private fun addNoiseHit(l: FloatArray, r: FloatArray, atSec: Double, amp: Double, decaySec: Double, bright: Boolean, seed: Int, pan: Float = 0f) {
        val i0 = max(0, (atSec * sr).toInt()); val n = (decaySec * 6 * sr).toInt()
        var rng = (seed.toLong() * 6364136223846793005L + 1442695040888963407L)
        var prev = 0.0
        val gl = sqrt(0.5 - 0.5 * pan.toDouble()); val gr = sqrt(0.5 + 0.5 * pan.toDouble())
        for (i in 0 until n) {
            val idx = i0 + i; if (idx >= l.size) break
            rng = rng * 6364136223846793005L + 1442695040888963407L
            val w = ((rng ushr 40) and 0xFFFFFF).toInt() / 8388608.0 - 1.0
            val hpv = if (bright) w - prev else (w + prev) * 0.5
            prev = w
            val env = exp(-i.toDouble() / (decaySec * sr)) * min(1.0, i / (0.002 * sr))
            val v = hpv * amp * env * 0.6
            l[idx] = (l[idx] + v * gl).toFloat(); r[idx] = (r[idx] + v * gr).toFloat()
        }
    }

    private fun addKick(l: FloatArray, r: FloatArray, atSec: Double, amp: Double, seed: Int) {
        val i0 = max(0, (atSec * sr).toInt()); val n = (0.42 * sr).toInt()
        var ph = 0.0
        var rng = (seed.toLong() * 2862933555777941757L + 3037000493L)
        for (i in 0 until n) {
            val idx = i0 + i; if (idx >= l.size) break
            val t = i.toDouble() / sr
            val f = 48.0 + 70.0 * exp(-t / 0.045)
            ph += 2 * PI * f / sr
            rng = rng * 2862933555777941757L + 3037000493L
            val click = (((rng ushr 40) and 0xFFFFFF).toInt() / 8388608.0 - 1.0) * exp(-t / 0.006) * 0.5
            val v = ((sin(ph) + click) * amp * exp(-t / 0.16) * min(1.0, t / 0.002)).toFloat()
            l[idx] = (l[idx] + v).toFloat(); r[idx] = (r[idx] + v).toFloat()
        }
    }

    /** "Voiced" formant tone: harmonic series shaped by formants + 4.2 Hz syllabic gate (voice substitute). */
    private fun addVoiced(l: FloatArray, r: FloatArray, startSec: Double, durSec: Double, freq: Double, amp: Double) {
        val i0 = max(0, (startSec * sr).toInt()); val i1 = min(l.size, ((startSec + durSec) * sr).toInt())
        if (i1 <= i0) return
        var ph = 0.0
        for (i in i0 until i1) {
            val t = (i - i0).toDouble() / sr; val dur = (i1 - i0).toDouble() / sr
            ph += 2 * PI * freq * (1.0 + 0.011 * sin(2 * PI * 5.3 * t)) / sr
            var v = 0.0
            for (h in 1..18) {
                val fh = freq * h; if (fh > 4500.0) break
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

    private fun dur(s: Double) = Pair(FloatArray((s * sr).toInt()), FloatArray((s * sr).toInt()))

    private fun scenarioElectroDense(): Item {
        val d = 18.0; val (l, r) = dur(d); val beat = 60.0 / 126.0
        var k = 0; var t = 0.0
        while (t < d - 0.05) {
            addKick(l, r, t, 0.50, 100 + k)
            if (k % 4 == 1 || k % 4 == 3) addNoiseHit(l, r, t, 0.12, 0.09, true, 200 + k)
            for (q in 0 until 4) addNoiseHit(l, r, t + q * beat / 4, if (q % 2 == 0) 0.035 else 0.022, 0.016, true, 300 + k * 4 + q, pan = if ((k + q) % 2 == 0) 0.35f else -0.35f)
            t += beat; k++
        }
        val roots = doubleArrayOf(49.0, 49.0, 55.0, 49.0, 43.65, 49.0, 55.0, 58.27)
        var b = 0; t = 0.0
        while (t < d - 0.1) {
            val f = roots[b % roots.size]
            addTone(l, r, t, t + beat * 0.92, f, 0.22, 0.008, 0.06, harmonics = 4, hTilt = 1.0)
            addTone(l, r, t, t + beat * 0.92, f, 0.16, 0.008, 0.06, harmonics = 1)
            t += beat; b++
        }
        for ((i, f) in doubleArrayOf(130.81, 164.81, 196.0, 261.63).withIndex()) {
            addTone(l, r, 0.0, d, f * 0.997, 0.035, 0.5, 0.8, pan = -0.55f, harmonics = 3, hTilt = 1.6)
            addTone(l, r, 0.0, d, f * 1.003, 0.035, 0.5, 0.8, pan = 0.55f, harmonics = 3, hTilt = 1.6)
            if (i == 0) addTone(l, r, 0.0, d, f * 0.5, 0.04, 0.5, 0.8, pan = 0f, harmonics = 1)
        }
        val arp = doubleArrayOf(523.25, 659.25, 783.99, 587.33, 1046.5, 783.99, 659.25, 987.77)
        t = 0.0; k = 0
        while (t < d - 0.3) {
            addTone(l, r, t, t + 0.24, arp[k % arp.size], 0.055, 0.006, 0.18, pan = if (k % 2 == 0) 0.62f else -0.62f, harmonics = 5, hTilt = 1.1, decaySec = 0.12)
            t += beat * 0.5; k++
        }
        normalize(l, r, 0.86)
        return Item("electro_dense", "synthetic", "Électro dense 126 BPM : kick, clap, hats 16es, sub 49–55 Hz, nappes larges, arpèges", l, r, shipWav = true)
    }

    /** Synthetic substitute of the commercial song « I Really Want to Stay at Your House » (not distributable). */
    private fun scenarioElectronicVoiceBass(): Item {
        val d = 18.0; val (l, r) = dur(d); val beat = 60.0 / 124.0
        var k = 0; var t = 0.0
        while (t < d - 0.05) {
            addKick(l, r, t, 0.50, 3000 + k)
            if (k % 4 == 1 || k % 4 == 3) addNoiseHit(l, r, t, 0.11, 0.09, true, 3500 + k)
            addNoiseHit(l, r, t + beat * 0.5, 0.035, 0.018, true, 3700 + k, pan = if (k % 2 == 0) 0.25f else -0.25f)
            t += beat; k++
        }
        val bassNotes = doubleArrayOf(55.0, 55.0, 65.41, 55.0, 49.0, 55.0, 65.41, 73.42)
        for (b in 0 until 36) {
            val f = bassNotes[b % bassNotes.size]
            addTone(l, r, b * beat, b * beat + beat * 0.92, f, 0.26, 0.008, 0.06, harmonics = 5, hTilt = 1.0)
            addTone(l, r, b * beat, b * beat + beat * 0.92, f, 0.16, 0.008, 0.06)
        }
        for (f in doubleArrayOf(130.81, 164.81, 196.0, 261.63)) {
            addTone(l, r, 0.0, d, f * 0.998, 0.040, 0.6, 0.8, pan = -0.45f, harmonics = 2, hTilt = 1.4)
            addTone(l, r, 0.0, d, f * 1.002, 0.040, 0.6, 0.8, pan = 0.45f, harmonics = 2, hTilt = 1.4)
        }
        val arp = doubleArrayOf(523.25, 659.25, 783.99, 587.33)
        t = 0.0; k = 0
        while (t < d - 0.3) {
            addTone(l, r, t, t + 0.22, arp[k % arp.size], 0.040, 0.008, 0.18, pan = if (k % 2 == 0) 0.6f else -0.6f, harmonics = 2)
            t += beat * 0.5; k++
        }
        val melody = listOf(
            Triple(3.6, 1.6, 329.63), Triple(5.3, 0.9, 392.0), Triple(6.3, 1.4, 440.0), Triple(7.8, 0.9, 349.23),
            Triple(8.8, 1.5, 392.0), Triple(10.4, 0.9, 329.63), Triple(11.4, 1.3, 293.66), Triple(12.8, 1.0, 392.0),
            Triple(13.9, 1.4, 440.0),
        )
        for ((at, dd, f) in melody) addVoiced(l, r, at, dd, f, 2.8)
        normalize(l, r, 0.86)
        return Item(
            "electronic_voice_bass", "synthetic",
            "Substitut synthétique de « I Really Want to Stay at Your House » : électro 124 BPM + basse + nappe + lead voisé (3,6–15,4 s)",
            l, r, shipWav = true,
        )
    }

    private fun scenarioRock(): Item {
        val d = 16.0; val (l, r) = dur(d); val beat = 0.5
        var b = 0; var t = 0.0
        while (t < d - 0.05) {
            if (b % 4 == 0 || b % 4 == 2) addKick(l, r, t, 0.30, 5000 + b)
            if (b % 4 == 1 || b % 4 == 3) {
                addNoiseHit(l, r, t, 0.38, 0.12, true, 5200 + b)
                addTone(l, r, t, t + 0.16, 185.0, 0.22, 0.002, 0.14, harmonics = 3)
            }
            addNoiseHit(l, r, t + 0.25, 0.08, 0.02, true, 5400 + b, pan = 0.3f)
            t += beat; b++
        }
        val roots = doubleArrayOf(82.41, 98.0, 82.41, 65.41, 82.41, 98.0, 110.0, 82.41)
        for (bar in 0 until 8) {
            val f = roots[bar % roots.size]
            for (chug in 0 until 8) {
                if (chug == 1 || chug == 5) continue
                val at = bar * 2.0 + chug * 0.25
                val acc = if (chug % 4 == 0) 1.0 else 0.72
                val len = if (chug % 4 == 0) 0.21 else 0.13
                for (gi in 0 until 2) {
                    val pan = if (gi == 0) -0.75f else 0.75f
                    val det = if (gi == 0) 1.0 else 1.003
                    addTone(l, r, at, at + len, f * det, 0.30 * acc, 0.004, 0.035, pan = pan, harmonics = 14, hTilt = 0.5, firstPartial = 2)
                    addTone(l, r, at, at + len, f * 1.4983 * det, 0.22 * acc, 0.004, 0.035, pan = pan, harmonics = 12, hTilt = 0.5, firstPartial = 2)
                    addTone(l, r, at, at + len, f * 4.0 * det, 0.14 * acc, 0.004, 0.035, pan = pan, harmonics = 8, hTilt = 0.5, firstPartial = 2)
                }
            }
            addTone(l, r, bar * 2.0, bar * 2.0 + 1.9, f * 0.5, 0.03, 0.01, 0.2, harmonics = 2)
        }
        normalize(l, r, 0.86)
        return Item("rock", "synthetic", "Rock : batterie, basse, deux guitares saturées en accords de quinte (sans voix)", l, r)
    }

    private fun scenarioPop(): Item {
        val d = 16.0; val (l, r) = dur(d); val beat = 60.0 / 108.0
        var k = 0; var t = 0.0
        while (t < d - 0.05) {
            if (k % 2 == 0) addKick(l, r, t, 0.42, 6000 + k)
            if (k % 2 == 1) { addNoiseHit(l, r, t, 0.20, 0.08, true, 6200 + k); addTone(l, r, t, t + 0.12, 210.0, 0.12, 0.002, 0.10, harmonics = 2) }
            addNoiseHit(l, r, t + beat * 0.5, 0.035, 0.018, true, 6400 + k, pan = 0.3f)
            t += beat; k++
        }
        val bassRoots = doubleArrayOf(65.41, 98.0, 55.0, 73.42)
        for (bar in 0 until 8) {
            val f = bassRoots[bar % 4]
            for (e in 0 until 4) addTone(l, r, bar * 4 * beat + e * beat, bar * 4 * beat + e * beat + beat * 0.85, f, 0.20, 0.008, 0.08, harmonics = 4, hTilt = 1.1)
            val chord = when (bar % 4) { 0 -> doubleArrayOf(261.63, 329.63, 392.0); 1 -> doubleArrayOf(392.0, 493.88, 587.33); 2 -> doubleArrayOf(220.0, 261.63, 329.63); else -> doubleArrayOf(293.66, 349.23, 440.0) }
            for ((ci, cf) in chord.withIndex()) {
                for (s in 0 until 8) {
                    if (s == 4 && bar % 2 == 0) continue
                    addTone(l, r, bar * 4 * beat + s * beat * 0.5, bar * 4 * beat + s * beat * 0.5 + 0.30, cf, 0.06, 0.005, 0.12, pan = -0.45f + 0.45f * ci, harmonics = 5, hTilt = 1.0, decaySec = 0.16)
                }
            }
        }
        val hook = listOf(Triple(4.0, 1.0, 440.0), Triple(5.1, 0.8, 523.25), Triple(6.0, 1.2, 493.88), Triple(7.3, 0.9, 440.0), Triple(8.3, 1.0, 392.0),
            Triple(9.4, 0.9, 440.0), Triple(10.4, 1.2, 523.25), Triple(11.7, 0.8, 587.33))
        for ((at, dd, f) in hook) addVoiced(l, r, at, dd, f, 2.0)
        normalize(l, r, 0.86)
        return Item("pop", "synthetic", "Pop 108 BPM : batterie, basse, accords pincés, hook voisé (4–12 s)", l, r)
    }

    private fun scenarioOrchestral(): Item {
        val d = 20.0; val (l, r) = dur(d)
        val chord = doubleArrayOf(130.81, 196.0, 261.63, 329.63, 392.0)
        for ((ci, f) in chord.withIndex()) {
            val pan = -0.55 + 1.1 * ci / (chord.size - 1)
            for (h in 1..6) addTone(l, r, 0.0, 14.0, f * h, 0.115 / h, 0.5, 0.3, pan = pan.toFloat(), harmonics = 1, swellTo = 3.2, swellStartSec = 2.0, swellEndSec = 14.0)
            for (h in 1..6) addTone(l, r, 14.0, 20.0, f * h, 0.035 / h, 0.05, 4.0, pan = pan.toFloat(), harmonics = 1, vibratoHz = 5.1, vibratoDepth = 0.0035)
        }
        addTone(l, r, 0.0, 14.0, 65.41, 0.13, 0.6, 0.3, harmonics = 2, swellTo = 3.0, swellStartSec = 2.0, swellEndSec = 14.0)
        var s = 9.0
        while (s < 13.95) {
            val p = ((s - 9.0) / 5.0).coerceIn(0.0, 1.0)
            addNoiseHit(l, r, s, 0.04 + 0.10 * p, 0.03, false, (s * 2000).toInt(), pan = 0.1f)
            s += if (p < 0.4) 0.25 else if (p < 0.75) 0.125 else 0.0625
        }
        addNoiseHit(l, r, 14.0, 0.20, 0.8, true, 777)
        for (k in 0 until 6) {
            val at = 12.0 + k
            val amp = if (at < 14.0) 0.14 + 0.05 * (at - 12.0) else if (at < 14.5) 0.36 else 0.14
            addTone(l, r, at, at + 0.5, 98.0, amp, 0.004, 0.4, harmonics = 2, decaySec = 0.25)
            addTone(l, r, at, at + 0.5, 146.8, amp * 0.5, 0.004, 0.4, harmonics = 2, decaySec = 0.2)
        }
        normalize(l, r, 0.84)
        return Item("orchestral", "synthetic", "Orchestre : cordes en montée (2–14 s), timbales, cymbale au climax à 14 s", l, r, shipWav = true)
    }

    private fun scenarioAcoustic(): Item {
        val d = 16.0; val (l, r) = dur(d); val beat = 60.0 / 96.0
        addTone(l, r, 0.0, d, 98.0, 0.018, 0.8, 0.8, harmonics = 2)
        val seq = doubleArrayOf(196.0, 246.94, 293.66, 392.0, 493.88, 392.0, 293.66, 246.94, 220.0, 246.94, 293.66, 329.63, 440.0, 329.63, 293.66, 246.94)
        var k = 0; var t = 0.0
        while (t < d - 0.5) {
            val f = seq[k % seq.size]
            addTone(l, r, t, t + 1.6, f, 0.15, 0.005, 0.5, pan = if (k % 2 == 0) -0.22f else 0.22f, harmonics = 6, hTilt = 1.3, decaySec = 0.42)
            addTone(l, r, t, t + 1.2, f * 2, 0.045, 0.005, 0.4, pan = if (k % 2 == 0) 0.18f else -0.18f, harmonics = 3, hTilt = 1.4, decaySec = 0.30)
            addNoiseHit(l, r, t + beat * 0.5, 0.022, 0.03, true, 8000 + k, pan = -0.3f)
            t += beat; k++
        }
        normalize(l, r, 0.72)
        return Item("acoustic", "synthetic", "Acoustique : guitare pincée en arpèges (sans basse), shaker discret", l, r)
    }

    private fun scenarioPianoCalme(): Item {
        val d = 20.0; val (l, r) = dur(d)
        val melody = doubleArrayOf(523.25, 587.33, 659.25, 783.99, 659.25, 587.33, 523.25, 493.88, 440.0, 523.25, 587.33, 659.25, 523.25, 392.0)
        for ((i, f) in melody.withIndex()) {
            val at = 0.4 + i * 1.35
            if (at > d - 2.2) break
            addTone(l, r, at, at + 2.6, f, 0.13, 0.006, 1.8, pan = if (i % 2 == 0) 0.18f else -0.18f, harmonics = 4, hTilt = 1.75, decaySec = 0.85)
            addTone(l, r, at + 0.01, at + 2.6, f * 2.0, 0.03, 0.006, 1.6, pan = if (i % 2 == 0) -0.22f else 0.22f, harmonics = 2, hTilt = 1.8, decaySec = 0.55)
        }
        val bassNotes = doubleArrayOf(130.81, 164.81, 196.0, 146.83, 174.61, 196.0, 130.81, 164.81)
        for ((i, f) in bassNotes.withIndex()) {
            val at = 0.2 + i * 2.4
            addTone(l, r, at, at + 3.4, f, 0.045, 0.01, 2.2, pan = -0.1f, harmonics = 3, hTilt = 2.0, decaySec = 1.2)
            addTone(l, r, at + 0.05, at + 3.2, f * 1.5, 0.03, 0.01, 2.0, pan = 0.12f, harmonics = 3, hTilt = 2.0, decaySec = 1.1)
        }
        normalize(l, r, 0.55)
        return Item("piano_calme", "synthetic", "Piano calme : mélodie douce et basses légères (niveau bas, sans percussion)", l, r, shipWav = true)
    }

    private fun scenarioBassHeavy(): Item {
        val d = 16.0; val (l, r) = dur(d)
        addTone(l, r, 0.0, d, 43.65, 0.42, 0.05, 0.2, harmonics = 1)
        addTone(l, r, 0.0, d, 43.65, 0.20, 0.05, 0.2, harmonics = 6, hTilt = 1.2)
        addTone(l, r, 0.0, d, 87.31, 0.18, 0.05, 0.2, harmonics = 3, hTilt = 1.2)
        for (i in 0 until 64) addTone(l, r, i * 0.25, i * 0.25 + 0.24, 43.65, 0.16 * (0.6 + 0.4 * (0.5 - 0.5 * cos(2 * PI * 2.0 * i * 0.25))), 0.01, 0.04, harmonics = 3, hTilt = 1.0)
        var t = 0.0
        while (t < d - 0.05) { addKick(l, r, t, 0.55, 9000 + (t * 10).toInt()); t += 0.5 }
        for (i in 0 until 16) addNoiseHit(l, r, i * 1.0, 0.025, 0.03, true, 9500 + i, pan = 0.3f)
        addTone(l, r, 0.0, d, 329.63, 0.02, 1.0, 1.0, pan = 0.4f, harmonics = 2, vibratoHz = 0.2, vibratoDepth = 0.004)
        normalize(l, r, 0.88)
        return Item("basses_tres_presentes", "synthetic", "Basses très présentes : sub 43,65 Hz + saw + basses pulsées + kick toutes les 0,5 s", l, r)
    }

    private fun scenarioVoiceDominant(): Item {
        val d = 16.0; val (l, r) = dur(d)
        val notes = listOf(Triple(0.4, 2.2, 329.63), Triple(2.7, 1.2, 392.0), Triple(4.0, 1.8, 440.0), Triple(5.9, 1.0, 349.23), Triple(7.0, 2.0, 392.0),
            Triple(9.1, 1.2, 329.63), Triple(10.4, 1.6, 293.66), Triple(12.1, 1.3, 392.0), Triple(13.5, 2.0, 440.0))
        for ((at, dd, f) in notes) addVoiced(l, r, at, dd, f, 4.2)
        for (f in doubleArrayOf(130.81, 196.0, 261.63)) addTone(l, r, 0.0, d, f, 0.035, 0.8, 0.8, pan = if (f < 200.0) -0.3f else 0.3f, harmonics = 2, hTilt = 1.5)
        var t = 0.0
        while (t < d - 0.05) { addKick(l, r, t, 0.22, 11000 + (t * 10).toInt()); t += 0.75 }
        for (i in 0 until 16) addTone(l, r, i * 1.0, i * 1.0 + 0.9, 65.41, 0.09, 0.02, 0.1, harmonics = 3, hTilt = 1.2)
        normalize(l, r, 0.86)
        return Item("voix_dominante", "synthetic", "Voix dominante : lead voisé fort (formants 620/1150/2600 Hz), nappe et rythme discrets", l, r)
    }

    private fun scenarioSeparatedInstruments(): Item {
        val d = 16.0; val (l, r) = dur(d); val beat = 0.5
        for (i in 0 until 32) addTone(l, r, i * beat, i * beat + beat * 0.9, 55.0, 0.24, 0.01, 0.08, pan = -0.15f, harmonics = 3, hTilt = 1.3)
        val keys = doubleArrayOf(261.63, 329.63, 392.0, 329.63)
        for (i in 0 until 32) addTone(l, r, i * beat, i * beat + 0.42, keys[(i / 2) % keys.size], 0.14, 0.01, 0.1, pan = -0.62f, harmonics = 4, hTilt = 1.4, decaySec = 0.25)
        val lead = doubleArrayOf(1046.5, 1318.5, 1568.0, 1318.5, 1174.7, 1568.0, 1318.5, 1046.5)
        for (i in 0 until 64) addTone(l, r, i * beat * 0.5, i * beat * 0.5 + 0.2, lead[i % lead.size], 0.12, 0.005, 0.12, pan = 0.58f, harmonics = 2, hTilt = 1.0, decaySec = 0.12)
        for (i in 0 until 64) addNoiseHit(l, r, i * beat * 0.5, if (i % 2 == 0) 0.055 else 0.03, 0.018, true, 12000 + i, pan = 0.85f)
        addTone(l, r, 0.0, d, 164.81, 0.03, 1.0, 1.0, pan = 0.2f, harmonics = 1, vibratoHz = 0.25, vibratoDepth = 0.005)
        normalize(l, r, 0.82)
        return Item("instruments_separes", "synthetic", "Instruments séparés : basse 55 Hz (centre-gauche), nappe médium (gauche), arpège aigu (droite), shaker (droite)", l, r)
    }

    private fun loadExcerpts(): List<Item> {
        val manifest = JSONObject(resource("v021/manifest.json").readText())
        val arr = manifest.getJSONArray("excerpts")
        val out = ArrayList<Item>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val rel = o.getString("file")
            val name = rel.substringAfterLast('/').removeSuffix(".wav")
            val (l, r) = readWav24kStereo(resource(rel))
            val kindLabel = o.optString("profile", "")
            out += Item("real_$name", "real_excerpt", "Extrait réel v0.21 ($kindLabel) : ${o.getString("title")} — ${o.getString("author")} (${o.getString("license")})", l, r)
        }
        return out
    }

    // ================================================================== simulation

    private class Run(
        val cfg: Cfg, val outL: FloatArray, val outR: FloatArray, val ticks: Int,
        val appliedTicks: Int, val neutralTicks: Int, val vetoTicks: Int, val focusTicks: Int, val bandFocusTicks: Int,
        val voiceProtectTicks: Int, val bassBoostTicks: Int, val bassCutTicks: Int,
        val maxAbsWidth: Float, val maxDepth: Float, val maxAbsFocus: Float, val maxSpherical: Float, val maxReverb: Float, val maxBassDb: Float,
        val moments: Map<String, Int>, val movements: Set<String>, val focusPrimary: Map<String, Int>, val focusMaxLevel: Int, val focusMaxConf: Float,
        val bassHeavyTicks: Int, val guardFlagsTicks: Int, val guardVetoTicks: Int,
        val telSideMean: Double, val telSideMax: Double, val telCorrMin: Double, val telCorrMean: Double, val telBalMean: Double,
        val telDriftMaxAbs: Double, val telRmsDeltaMean: Double, val telBassDeltaMean: Double, val telRestDeltaMean: Double,
        val telOutPeakMax: Double, val telBlocks: Long, val telNeutralBlocks: Long, val telTrimmedBlocks: Long, val telGuardianReductions: Long,
        val guardianTruePeakMax: Double, val guardianOkTicks: Int, val guardianEvalTicks: Int,
        val guardCauses: IntArray, val restDeltaMin: Double, val restDeltaAbsMax: Double, val rmsDeltaAbsMax: Double, val bassDeltaAbsMax: Double,
        val renderUs: Double, val realtimeX: Double,
    )

    private fun simulate(l: FloatArray, r: FloatArray, cfg: Cfg): Run {
        if (cfg == Cfg.ORIGINAL) {
            // Untouched PCM reference: no engine, no limiter, no layer.
            val n = (min(l.size, r.size) / block) * block
            return Run(
                cfg = cfg, outL = l.copyOf(n), outR = r.copyOf(n), ticks = 0,
                appliedTicks = 0, neutralTicks = 0, vetoTicks = 0, focusTicks = 0, bandFocusTicks = 0,
                voiceProtectTicks = 0, bassBoostTicks = 0, bassCutTicks = 0,
                maxAbsWidth = 0f, maxDepth = 0f, maxAbsFocus = 0f, maxSpherical = 0f, maxReverb = 0f, maxBassDb = 0f,
                moments = emptyMap(), movements = emptySet(), focusPrimary = emptyMap(), focusMaxLevel = 1, focusMaxConf = 0f,
                bassHeavyTicks = 0, guardFlagsTicks = 0, guardVetoTicks = 0,
                telSideMean = 0.0, telSideMax = 0.0, telCorrMin = 1.0, telCorrMean = 1.0, telBalMean = 0.0,
                telDriftMaxAbs = 0.0, telRmsDeltaMean = 0.0, telBassDeltaMean = 0.0, telRestDeltaMean = 0.0,
                telOutPeakMax = 0.0, telBlocks = 0L, telNeutralBlocks = 0L, telTrimmedBlocks = 0L, telGuardianReductions = 0L,
                guardianTruePeakMax = -120.0, guardianOkTicks = 0, guardianEvalTicks = 0,
                guardCauses = IntArray(7), restDeltaMin = 0.0, restDeltaAbsMax = 0.0, rmsDeltaAbsMax = 0.0, bassDeltaAbsMax = 0.0,
                renderUs = 0.0, realtimeX = 0.0,
            )
        }
        val style = cfg.style
        val smart: SmartEngine? = if (style != null) {
            SmartEngine(sr, enableSpatialV025 = true).also {
                it.updateConfig(it.config.copy(aiEnabled = false, atmosphereEnabled = true, atmosphereStyle = style))
            }
        } else null
        val engine = EngineCore(sr)
        engine.setParams(EngineParams(layers = emptyList(), bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
        val totalBlocks = l.size / block
        val outL = FloatArray(totalBlocks * block); val outR = FloatArray(totalBlocks * block)
        val iL = FloatArray(block); val iR = FloatArray(block); val oL = FloatArray(block); val oR = FloatArray(block)

        var ticks = 0; var applied = 0; var neutral = 0; var veto = 0; var focusT = 0; var bandFocus = 0
        var voiceT = 0; var bassBoost = 0; var bassCut = 0; var bassHeavyT = 0; var guardFlagT = 0; var guardVetoT = 0
        var maxW = 0f; var maxD = 0f; var maxF = 0f; var maxS = 0f; var maxR = 0f; var maxB = 0f
        var focusMaxLevel = 1; var focusMaxConf = 0f
        val moments = LinkedHashMap<String, Int>(); val movements = LinkedHashSet<String>(); val focusPrimary = LinkedHashMap<String, Int>()
        var sideSum = 0.0; var sideN = 0; var sideMax = 0.0; var corrMin = 1.0; var corrSum = 0.0; var corrN = 0; var balSum = 0.0; var balN = 0
        var driftMax = 0.0; var rmsDeltaSum = 0.0; var rmsDeltaN = 0; var bassDeltaSum = 0.0; var bassDeltaN = 0; var restDeltaSum = 0.0; var restDeltaN = 0
        var outPeakMax = 0.0
        var telBlocks = 0L; var telNeutral = 0L; var telTrimmed = 0L; var telRed = 0L
        var gTpMax = -120.0; var gOk = 0; var gEval = 0
        val gCauses = IntArray(7) // clip, true-peak, dRMS, dRest, width, focus, bass
        var restMin = 0.0; var restAbsMax = 0.0; var rmsAbsMax = 0.0; var bassAbsMax = 0.0
        var renderNanos = 0L; var processed = 0

        fun tick(t: Long) {
            val s = smart ?: return
            ticks++
            // EngineHub order: tick (reads last telemetry) -> push directive -> refresh telemetry for the next tick.
            s.tick(t)
            val d = s.spatialDirective
            if (cfg.mask == SpatialDirectiveV025.COMPONENT_ALL) engine.setMusicSpatial(d) else engine.setMusicSpatial(d.only(cfg.mask))
            s.spatialTelemetry = engine.musicSpatialTelemetry()
            if (d.active && !d.neutral) applied++
            if (!d.active || d.neutral) neutral++
            if (d.guardianVeto) veto++
            if (d.active && d.guardianFlags != 0) guardFlagT++
            if (!d.protectVoice) {
                if (d.focusX != 0f) focusT++
                if (d.focusBand) bandFocus++
            }
            if (d.protectVoice) voiceT++
            if (d.bassGainDb > 0.05f) bassBoost++
            if (d.bassGainDb < -0.05f) bassCut++
            if (d.bassHeavy) bassHeavyT++
            if (abs(d.width) > maxW) maxW = abs(d.width)
            if (d.depth > maxD) maxD = d.depth
            if (abs(d.focusX) > maxF) maxF = abs(d.focusX)
            if (d.spherical > maxS) maxS = d.spherical
            if (d.reverb > maxR) maxR = d.reverb
            if (abs(d.bassGainDb) > maxB) maxB = abs(d.bassGainDb)
            if (d.focusLevel > focusMaxLevel) focusMaxLevel = d.focusLevel
            if (d.focusConfidence > focusMaxConf) focusMaxConf = d.focusConfidence
            if (d.active) {
                moments[d.moment] = (moments[d.moment] ?: 0) + 1
                if (d.movement.isNotBlank()) movements += d.movement
                val fe = d.focusElement.label
                focusPrimary[fe] = (focusPrimary[fe] ?: 0) + 1
            }
            val rep = s.spatialSystem.director.guardian.lastReport
            if (rep.evaluated) {
                gEval++
                if (rep.ok) gOk++
                if (rep.truePeakDb > gTpMax) gTpMax = rep.truePeakDb.toDouble()
                if (rep.veto) guardVetoT++
                if (rep.clipping) gCauses[0]++
                if (rep.truePeakDb > AudioQualityGuardianV025.TP_CEILING_DB) gCauses[1]++
                if (abs(rep.rmsDeltaDb) > AudioQualityGuardianV025.RMS_LIMIT_DB) gCauses[2]++
                if (abs(rep.restDeltaDb) > AudioQualityGuardianV025.REST_LIMIT_DB) gCauses[3]++
                if (rep.vetoWidth) gCauses[4]++
                if (rep.vetoFocus) gCauses[5]++
                if (rep.vetoBass) gCauses[6]++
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
                smart?.analyze(iL, iR, block)
                engine.render(iL, iR, oL, oR, block)
                renderNanos += System.nanoTime() - n0
                System.arraycopy(oL, 0, outL, pos, block); System.arraycopy(oR, 0, outR, pos, block)
                processed++
            }
            if (style != null) {
                val st = engine.musicSpatialTelemetry()
                if (st.active) {
                    if (st.sidePct > 0f) { sideSum += st.sidePct; sideN++; if (st.sidePct > sideMax) sideMax = st.sidePct.toDouble() }
                    corrMin = min(corrMin, st.correlation.toDouble()); corrSum += st.correlation; corrN++
                    balSum += st.balanceDb; balN++
                    driftMax = max(driftMax, abs(st.driftDb).toDouble())
                    rmsDeltaSum += st.rmsDeltaDb; rmsDeltaN++
                    bassDeltaSum += st.bassBandDeltaDb; bassDeltaN++
                    restDeltaSum += st.restBandDeltaDb; restDeltaN++
                    if (st.restBandDeltaDb < restMin) restMin = st.restBandDeltaDb.toDouble()
                    if (abs(st.restBandDeltaDb) > restAbsMax) restAbsMax = abs(st.restBandDeltaDb).toDouble()
                    if (abs(st.rmsDeltaDb) > rmsAbsMax) rmsAbsMax = abs(st.rmsDeltaDb).toDouble()
                    if (abs(st.bassBandDeltaDb) > bassAbsMax) bassAbsMax = abs(st.bassBandDeltaDb).toDouble()
                    outPeakMax = max(outPeakMax, st.outPeak.toDouble())
                }
                telBlocks = max(telBlocks, st.blocks); telNeutral = max(telNeutral, st.neutralBlocks)
                telTrimmed = max(telTrimmed, st.trimmedBlocks); telRed = max(telRed, st.guardianReductions)
            }
        }
        smart?.musicAi?.close()
        val renderUs = renderNanos / 1000.0 / totalBlocks.coerceAtLeast(1)
        val realtimeX = (blockSec * 1e6) / renderUs.coerceAtLeast(1e-6)
        return Run(
            cfg, outL, outR, ticks, applied, neutral, veto, focusT, bandFocus, voiceT, bassBoost, bassCut,
            maxW, maxD, maxF, maxS, maxR, maxB, moments, movements, focusPrimary, focusMaxLevel, focusMaxConf,
            bassHeavyT, guardFlagT, guardVetoT,
            if (sideN > 0) sideSum / sideN else 0.0, sideMax, corrMin, if (corrN > 0) corrSum / corrN else 1.0, if (balN > 0) balSum / balN else 0.0,
            driftMax, if (rmsDeltaN > 0) rmsDeltaSum / rmsDeltaN else 0.0, if (bassDeltaN > 0) bassDeltaSum / bassDeltaN else 0.0,
            if (restDeltaN > 0) restDeltaSum / restDeltaN else 0.0, outPeakMax, telBlocks, telNeutral, telTrimmed, telRed,
            gTpMax, gOk, gEval, gCauses, restMin, restAbsMax, rmsAbsMax, bassAbsMax, renderUs, realtimeX,
        )
    }

    // ================================================================== CSV

    private fun esc(s: String): String = if (s.contains(',') || s.contains('"') || s.contains('\n')) "\"" + s.replace("\"", "\"\"") + "\"" else s
    private fun f(v: Double, d: Int = 2): String = String.format(Locale.US, "%.${d}f", v)

    @Test
    fun benchAbV025() {
        docsDir.mkdirs(); wavDir.mkdirs()
        val items = ArrayList<Item>()
        items += scenarioElectroDense()
        items += scenarioElectronicVoiceBass()
        items += scenarioRock()
        items += scenarioPop()
        items += scenarioOrchestral()
        items += scenarioAcoustic()
        items += scenarioPianoCalme()
        items += scenarioBassHeavy()
        items += scenarioVoiceDominant()
        items += scenarioSeparatedInstruments()
        items += loadExcerpts()
        assertEquals("10 synthetic scenarios + 8 real excerpts", 18, items.size)
        val synthNames = items.filter { it.kind == "synthetic" }.map { it.name }
        assertEquals(
            listOf("electro_dense", "electronic_voice_bass", "rock", "pop", "orchestral", "acoustic", "piano_calme", "basses_tres_presentes", "voix_dominante", "instruments_separes"),
            synthNames,
        )

        val summary = ArrayList<List<String>>()
        val direction = ArrayList<List<String>>()
        val allMovementsByStyle = LinkedHashMap<String, MutableSet<String>>()
        val shipClipFrames = (10.0 * sr).toInt()
        var totalRuns = 0

        for (item in items) {
            val n = min(item.l.size, item.r.size)
            val full = (n / block) * block
            val srcL = item.l.copyOf(full); val srcR = item.r.copyOf(full)
            val srcRms = db(rms(srcL, srcR, 0, full)); val srcPeak = db(peakOf(srcL, srcR)); val srcTp = truePeakDb(srcL, srcR)
            val srcBal = balanceDb(srcL, srcR, 0, full); val srcSide = sideEnergyPct(srcL, srcR, 0, full)
            val srcWidth = widthSideMidDb(srcL, srcR, 0, full); val srcCorr = correlation(srcL, srcR, 0, full)
            val srcShares = bandShares(srcL, srcR); val srcVoice = voiceBandRatioDb(srcL, srcR)
            val durationS = full.toDouble() / sr

            var original: Run? = null
            for (cfg in Cfg.entries) {
                val run = simulate(srcL, srcR, cfg)
                totalRuns++
                val oL = run.outL; val oR = run.outR; val m = oL.size
                val outRms = db(rms(oL, oR, 0, m)); val outPeak = db(peakOf(oL, oR)); val outTp = truePeakDb(oL, oR)
                val outBal = balanceDb(oL, oR, 0, m); val outSide = sideEnergyPct(oL, oR, 0, m)
                val outWidth = widthSideMidDb(oL, oR, 0, m); val outCorr = correlation(oL, oR, 0, m)
                val outShares = bandShares(oL, oR); val outVoice = voiceBandRatioDb(oL, oR)
                val jump = maxSampleJump(oL, oR); val zeroRun = longestZeroRunMs(oL, oR)
                val dxRms = outRms - srcRms; val dxBal = outBal - srcBal; val dxSide = outSide - srcSide
                val dxWidth = outWidth - srcWidth; val dxLow = outShares[0] - srcShares[0]; val dxHigh = 10.0 * log10((outShares[1] + 1e-9) / (srcShares[1] + 1e-9))
                val appliedPct = if (run.ticks > 0) 100.0 * run.appliedTicks / run.ticks else 0.0
                val vetoPct = if (run.ticks > 0) 100.0 * run.vetoTicks / run.ticks else 0.0
                summary += listOf(
                    item.name, item.kind, cfg.id, cfg.style?.name ?: "ORIGINAL", cfg.mask.toString(), f(durationS),
                    f(srcRms), f(srcPeak), f(srcBal), f(srcSide), f(srcWidth), f(srcCorr, 4), f(srcTp),
                    f(srcShares[0]), f(srcShares[1]), f(srcShares[2]), f(srcVoice),
                    f(outRms), f(outPeak), f(outTp), f(outBal), f(outSide), f(outWidth), f(outCorr, 4),
                    f(outShares[0]), f(outShares[1]), f(outShares[2]), f(outVoice),
                    f(dxRms), f(dxBal), f(dxSide), f(dxWidth), f(dxLow), f(dxHigh), f(outVoice - srcVoice),
                    f(jump, 4), f(zeroRun, 1),
                    run.ticks.toString(), f(appliedPct, 1), f(if (run.ticks > 0) 100.0 * run.neutralTicks / run.ticks else 0.0, 1), f(vetoPct, 1),
                    f(if (run.ticks > 0) 100.0 * run.focusTicks / run.ticks else 0.0, 1),
                    f(if (run.ticks > 0) 100.0 * run.bandFocusTicks / run.ticks else 0.0, 1),
                    f(if (run.ticks > 0) 100.0 * run.voiceProtectTicks / run.ticks else 0.0, 1),
                    f(if (run.ticks > 0) 100.0 * run.bassBoostTicks / run.ticks else 0.0, 1),
                    f(if (run.ticks > 0) 100.0 * run.bassCutTicks / run.ticks else 0.0, 1),
                    f(run.maxAbsWidth.toDouble(), 3), f(run.maxDepth.toDouble(), 3), f(run.maxAbsFocus.toDouble(), 3),
                    f(run.maxSpherical.toDouble(), 3), f(run.maxReverb.toDouble(), 3), f(run.maxBassDb.toDouble(), 2),
                    f(run.telSideMean), f(run.telSideMax), f(run.telCorrMin, 3), f(run.telCorrMean, 3), f(run.telBalMean),
                    f(run.telDriftMaxAbs), f(run.telRmsDeltaMean), f(run.telBassDeltaMean), f(run.telRestDeltaMean),
                    f(run.telOutPeakMax, 4), run.telBlocks.toString(), run.telNeutralBlocks.toString(), run.telTrimmedBlocks.toString(), run.telGuardianReductions.toString(),
                    f(run.guardianTruePeakMax), f(if (run.guardianEvalTicks > 0) 100.0 * run.guardianOkTicks / run.guardianEvalTicks else 0.0, 1),
                    run.guardianEvalTicks.toString(),
                    run.guardCauses[0].toString(), run.guardCauses[1].toString(), run.guardCauses[2].toString(), run.guardCauses[3].toString(),
                    run.guardCauses[4].toString(), run.guardCauses[5].toString(), run.guardCauses[6].toString(),
                    f(run.restDeltaMin), f(run.restDeltaAbsMax), f(run.rmsDeltaAbsMax), f(run.bassDeltaAbsMax),
                    f(run.renderUs), f(run.realtimeX, 1),
                )
                if (cfg == Cfg.ORIGINAL) original = run

                if (cfg.style != null && cfg.mask == SpatialDirectiveV025.COMPONENT_ALL) {
                    val st = cfg.style.name
                    allMovementsByStyle.getOrPut(st) { LinkedHashSet() }.addAll(run.movements.filterNot { it.startsWith("Aucun mouvement") })
                    direction += listOf(
                        item.name, item.kind, st, run.ticks.toString(), f(appliedPct, 1),
                        esc(run.moments.entries.joinToString(" ; ") { "${it.key}:${it.value}" }),
                        run.movements.size.toString(), esc(run.movements.joinToString(" ; ")),
                        run.focusPrimary.size.toString(), esc(run.focusPrimary.entries.sortedByDescending { it.value }.joinToString(" ; ") { "${it.key}:${it.value}" }),
                        run.focusMaxLevel.toString(), f(run.focusMaxConf.toDouble()),
                        f(if (run.ticks > 0) 100.0 * run.bandFocusTicks / run.ticks else 0.0, 1),
                        f(if (run.ticks > 0) 100.0 * run.voiceProtectTicks / run.ticks else 0.0, 1),
                        f(if (run.ticks > 0) 100.0 * run.bassHeavyTicks / run.ticks else 0.0, 1),
                        f(run.maxAbsWidth.toDouble(), 3), f(run.maxDepth.toDouble(), 3), f(run.maxAbsFocus.toDouble(), 3),
                        f(run.maxSpherical.toDouble(), 3), f(run.maxReverb.toDouble(), 3), f(run.maxBassDb.toDouble(), 2),
                        run.vetoTicks.toString(), run.guardFlagsTicks.toString(), run.telGuardianReductions.toString(),
                    )
                    // -------- assertions per identity (strict bounds of the director)
                    assertTrue("${item.name}/$st: output finite and never clipped (peak ${f(outPeak, 3)} dBFS)", outPeak <= -0.01 && oL.all { it.isFinite() } && oR.all { it.isFinite() })
                    assertTrue("${item.name}/$st: estimated true-peak ${f(outTp)} dBTP <= +0.6", outTp <= 0.6)
                    assertTrue("${item.name}/$st: applied ticks ${run.appliedTicks} > 0 (director really acts)", run.appliedTicks > 0)
                    when (cfg.style) {
                        AtmosphereStyle.DIRECTOR -> {
                            assertTrue("${item.name}/DIRECTOR: width |${f(run.maxAbsWidth.toDouble(), 3)}| <= 0.16", run.maxAbsWidth <= 0.1601f)
                            assertTrue("${item.name}/DIRECTOR: depth ${f(run.maxDepth.toDouble(), 3)} <= 0.10", run.maxDepth <= 0.1001f)
                            assertTrue("${item.name}/DIRECTOR: reverb ${f(run.maxReverb.toDouble(), 3)} <= 0.03", run.maxReverb <= 0.0301f)
                            assertTrue("${item.name}/DIRECTOR: focus stays 0 (${run.maxAbsFocus})", run.maxAbsFocus == 0f && run.focusTicks == 0 && run.bandFocusTicks == 0)
                            assertTrue("${item.name}/DIRECTOR: bass |${f(run.maxBassDb.toDouble(), 2)}| <= 0.4 dB", run.maxBassDb <= 0.4001f)
                        }
                        AtmosphereStyle.CINEMATIC -> {
                            assertTrue("${item.name}/CINEMATIC: width ${f(run.maxAbsWidth.toDouble(), 3)} <= 0.82", run.maxAbsWidth <= 0.8201f)
                            assertTrue("${item.name}/CINEMATIC: depth ${f(run.maxDepth.toDouble(), 3)} <= 0.60", run.maxDepth <= 0.6001f)
                            assertTrue("${item.name}/CINEMATIC: focus |${f(run.maxAbsFocus.toDouble(), 3)}| <= 0.22", run.maxAbsFocus <= 0.2201f)
                            assertTrue("${item.name}/CINEMATIC: no band focus", run.bandFocusTicks == 0)
                            assertTrue("${item.name}/CINEMATIC: bass ${f(run.maxBassDb.toDouble(), 2)} <= 1.0 dB", run.maxBassDb <= 1.0001f)
                        }
                        AtmosphereStyle.DREAMSCAPE -> {
                            assertTrue("${item.name}/DREAMSCAPE: width ${f(run.maxAbsWidth.toDouble(), 3)} <= 0.60", run.maxAbsWidth <= 0.6001f)
                            assertTrue("${item.name}/DREAMSCAPE: depth ${f(run.maxDepth.toDouble(), 3)} <= 0.55", run.maxDepth <= 0.5501f)
                            assertTrue("${item.name}/DREAMSCAPE: focus |${f(run.maxAbsFocus.toDouble(), 3)}| <= 0.62", run.maxAbsFocus <= 0.6201f)
                            assertTrue("${item.name}/DREAMSCAPE: bass ${f(run.maxBassDb.toDouble(), 2)} <= 0.90 dB", run.maxBassDb <= 0.9001f)
                        }
                        else -> Unit
                    }
                }
                if (cfg == Cfg.ORIGINAL) {
                    assertTrue("${item.name}/original: output equals input (RMS delta ${f(dxRms, 4)} dB, peak ${f(outPeak, 3)} dBFS)", abs(dxRms) < 0.01 && abs(dxBal) < 0.01 && jump < 2.0)
                }
                // Source must stay untouched by the stage when it is neutral / inactive.
                if (cfg == Cfg.DREAMSCAPE) {
                    assertTrue("${item.name}/DREAMSCAPE: stage RMS rider keeps level |ΔRMS ${f(dxRms)}| <= 1.6 dB", abs(dxRms) <= 1.6)
                    assertTrue("${item.name}/DREAMSCAPE: no dead output (relative RMS > -60 dB)", outRms - srcRms > -60.0)
                }
                // Voice protection: never a moving band focus, focus bounded while protected.
                if (cfg.style != null) {
                    assertTrue("${item.name}/${cfg.id}: no applied band focus tick under voice protection", !(run.bandFocusTicks > 0 && run.voiceProtectTicks == run.ticks))
                }
                // WAV delivery: first 10 s, identical slice for every configuration of the item.
                if (item.shipWav) {
                    writeWav(File(wavDir, "${item.name}_${cfg.id}.wav"), oL, oR, 0, min(shipClipFrames, m))
                }
            }
            assertTrue("${item.name}: original rendered (${original != null})", original != null)
            println("V025_AB ${item.name} src=${f(srcRms)} dBFS side=${f(srcSide)} % width=${f(srcWidth)} dB voice=${f(srcVoice)} dB")
            for (cfg in listOf(Cfg.DIRECTOR, Cfg.CINEMATIC, Cfg.DREAMSCAPE)) {
                val rr = summary.last { it[0] == item.name && it[2] == cfg.id }
                println("V025_GUARD ${item.name}/${cfg.id} veto=${rr[40]}% ok=${rr[67]}% clip/tp/rms/rest/width/focus/bass=${rr[69].toInt()}/${rr[70].toInt()}/${rr[71].toInt()}/${rr[72].toInt()}/${rr[73].toInt()}/${rr[74].toInt()}/${rr[75].toInt()} restMin=${rr[76]} restAbsMax=${rr[77]} rmsAbsMax=${rr[78]} bassAbsMax=${rr[79]}")
            }
        }

        // ---------- cross-item checks on the real previews: three identities measurably different
        // Re-render a single reference item in every configuration and compare the signals pairwise.
        run {
            val item = items.first { it.name == "electro_dense" }
            val full = (min(item.l.size, item.r.size) / block) * block
            val runs = LinkedHashMap<Cfg, Run>()
            for (cfg in Cfg.entries) runs[cfg] = simulate(item.l.copyOf(full), item.r.copyOf(full), cfg)
            val o = runs.getValue(Cfg.ORIGINAL)
            // The processed outputs come from EngineCore whose mandatory look-ahead limiter delays the signal by
            // 64 samples; ORIGINAL is the raw PCM, so the comparison is aligned by that fixed delay.
            val lag = 64
            fun diffDb(run: Run): Double {
                var d = 0.0; var e = 0.0
                for (i in lag until o.outL.size) {
                    val dl = run.outL[i].toDouble() - o.outL[i - lag]; val dr = run.outR[i].toDouble() - o.outR[i - lag]
                    d += dl * dl + dr * dr; e += o.outL[i - lag].toDouble() * o.outL[i - lag] + o.outR[i - lag].toDouble() * o.outR[i - lag]
                }
                return 10.0 * log10((d + 1e-20) / (e + 1e-20))
            }
            fun pairDiffDb(a: Run, b: Run): Double {
                var d = 0.0; var e = 0.0
                for (i in 0 until a.outL.size) {
                    val dl = a.outL[i].toDouble() - b.outL[i]; val dr = a.outR[i].toDouble() - b.outR[i]
                    d += dl * dl + dr * dr; e += a.outL[i].toDouble() * a.outL[i] + a.outR[i].toDouble() * a.outR[i]
                }
                return 10.0 * log10((d + 1e-20) / (e + 1e-20))
            }
            val dDir = diffDb(runs.getValue(Cfg.DIRECTOR)); val dCin = diffDb(runs.getValue(Cfg.CINEMATIC)); val dDre = diffDb(runs.getValue(Cfg.DREAMSCAPE))
            val cDirCin = pairDiffDb(runs.getValue(Cfg.DIRECTOR), runs.getValue(Cfg.CINEMATIC))
            val cDirDre = pairDiffDb(runs.getValue(Cfg.DIRECTOR), runs.getValue(Cfg.DREAMSCAPE))
            val cCinDre = pairDiffDb(runs.getValue(Cfg.CINEMATIC), runs.getValue(Cfg.DREAMSCAPE))
            println("V025_AB electro_dense diff vs original: DIRECTOR=${f(dDir)} dB CINEMATIC=${f(dCin)} dB DREAMSCAPE=${f(dDre)} dB; pairs DIR/CIN=${f(cDirCin)} DIR/DRE=${f(cDirDre)} CIN/DRE=${f(cCinDre)}")
            assertTrue("DIRECTOR differs measurably from original (${f(dDir)} dB rel.)", dDir > -35.0)
            assertTrue("CINEMATIC differs measurably from original (${f(dCin)} dB rel.)", dCin > -34.0)
            assertTrue("DREAMSCAPE differs measurably from original (${f(dDre)} dB rel.)", dDre > -34.0)
            assertTrue("DIRECTOR and CINEMATIC are different renderings ($cDirCin dB rel.)", cDirCin > -32.0)
            assertTrue("DIRECTOR and DREAMSCAPE are different renderings ($cDirDre dB rel.)", cDirDre > -32.0)
            assertTrue("CINEMATIC and DREAMSCAPE are different renderings ($cCinDre dB rel.)", cCinDre > -32.0)
        }

        // ---------- global behavioural checks across the 18 items
        assertTrue("DREAMSCAPE explores at least 4 distinct movements across the bank: ${allMovementsByStyle["DREAMSCAPE"]}", (allMovementsByStyle["DREAMSCAPE"]?.size ?: 0) >= 4)
        assertTrue("CINEMATIC explores distinct movements across the bank: ${allMovementsByStyle["CINEMATIC"]?.size ?: 0}", (allMovementsByStyle["CINEMATIC"]?.size ?: 0) >= 3)
        assertTrue("DIRECTOR stays simple (<= 6 labels): ${allMovementsByStyle["DIRECTOR"]?.size ?: 0}", (allMovementsByStyle["DIRECTOR"]?.size ?: 0) <= 6)

        // ---------- CSV outputs
        val summaryHeader = listOf(
            "item", "kind", "config", "style", "components_mask", "duration_s",
            "src_rms_dbfs", "src_peak_dbfs", "src_balance_db", "src_side_pct", "src_width_db", "src_corr", "src_tp_est_dbtp",
            "src_low_pct", "src_high_pct", "src_rest_pct", "src_voice_band_db",
            "out_rms_dbfs", "out_peak_dbfs", "out_tp_est_dbtp", "out_balance_db", "out_side_pct", "out_width_db", "out_corr",
            "out_low_pct", "out_high_pct", "out_rest_pct", "out_voice_band_db",
            "delta_rms_db", "delta_balance_db", "delta_side_pct", "delta_width_db", "delta_low_pct_pt", "delta_high_db", "delta_voice_band_db",
            "max_sample_jump", "zero_run_ms",
            "ticks", "applied_pct", "neutral_pct", "veto_pct", "focus_pct", "band_focus_pct", "voice_protect_pct", "bass_boost_pct", "bass_cut_pct",
            "max_abs_width", "max_depth", "max_abs_focus", "max_spherical", "max_reverb", "max_bass_db",
            "tel_side_pct_mean", "tel_side_pct_max", "tel_corr_min", "tel_corr_mean", "tel_balance_mean",
            "tel_drift_max_abs_db", "tel_rms_delta_mean_db", "tel_bass_delta_mean_db", "tel_rest_delta_mean_db",
            "tel_out_peak_max", "tel_blocks", "tel_neutral_blocks", "tel_trimmed_blocks", "tel_guardian_reductions",
            "guardian_true_peak_max_dbtp", "guardian_ok_pct", "guardian_eval_ticks",
            "guard_clip_ticks", "guard_tp_ticks", "guard_rms_ticks", "guard_rest_ticks", "guard_width_ticks", "guard_focus_ticks", "guard_bass_ticks",
            "tel_rest_delta_min_db", "tel_rest_delta_absmax_db", "tel_rms_delta_absmax_db", "tel_bass_delta_absmax_db",
            "render_us_per_block", "realtime_x",
        )
        val sb = StringBuilder()
        sb.append(summaryHeader.joinToString(",")).append('\n')
        for (row in summary) sb.append(row.joinToString(",")).append('\n')
        File(docsDir, "ab_summary_v025.csv").writeText(sb.toString())

        val dirHeader = listOf(
            "item", "kind", "style", "ticks", "applied_pct", "moments", "movements_distinct", "movements",
            "focus_primary_distinct", "focus_primary", "focus_max_level", "focus_max_confidence", "band_focus_pct", "voice_protect_pct",
            "bass_heavy_pct", "max_abs_width", "max_depth", "max_abs_focus", "max_spherical", "max_reverb", "max_bass_db",
            "guardian_veto_ticks", "guardian_flag_ticks", "guardian_reductions",
        )
        val sd = StringBuilder()
        sd.append(dirHeader.joinToString(",")).append('\n')
        for (row in direction) sd.append(row.joinToString(",")).append('\n')
        File(docsDir, "ab_direction_v025.csv").writeText(sd.toString())
        println("V025_AB wrote ${summary.size} summary rows ($totalRuns runs), ${direction.size} direction rows -> ${docsDir.absolutePath}")
    }
}
