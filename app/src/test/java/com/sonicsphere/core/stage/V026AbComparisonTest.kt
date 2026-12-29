package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.engine.EngineCore
import com.sonicsphere.core.engine.EngineParams
import com.sonicsphere.core.smart.SmartEngine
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
 * v0.26 — A/B bench (JVM, 24 kHz, deterministic).
 *
 * Compares, on the exact same frames of each item:
 *   original, DIRECTOR, CINEMATIC, DREAMSCAPE (real engine chain: SmartEngine v0.26 -> EngineCore
 *   -> PcmDspStage -> MusicSpatialStageV026),
 *   width only (width 0.80 + spread 0.25, CINEMATIC), depth only (depth 0.70),
 *   focus only (focus orbit 0.095 Hz, narrow high-band field, DREAMSCAPE), bass only
 *   (Bass Intelligence rule: 0 dB or -1.2 dB when the low band is heavy).
 *
 * Items: 6 synthetic stereo mixes with musical content (pop voice, electro dance, piano ballad +
 * voice, rock guitars, orchestra crescendo, narrow/mono pop) and the 8 free real excerpts of the
 * v0.21 corpus (manifest.json). No commercial track is tested here.
 *
 * Outputs: docs/measurements/v026/ab_summary_v026.csv, ab_modes_v026.csv, motion_v026.csv,
 * performance_v026.csv and 10 s WAV clips (8 configurations) in docs/measurements/v026/wav/.
 *
 * Honest limits: these are signal measurements. They show that the stage changes the signal in
 * the intended direction and magnitude; they are NOT a proof of a perceived 3D scene. No human
 * listening test, no Pixel 6a, no Android audio path (AudioTrack/ExoPlayer) in this bench.
 */
class V026AbComparisonTest {
    private val sr = 24000
    private val block = 256
    private val tickBlocks = 6
    private val tickMs = 64L
    private val t0 = 1_000_000L
    private val docsDir = File(repoRoot(), "docs/measurements/v026")
    private val wavDir = File(docsDir, "wav")

    private enum class Cfg(val id: String, val style: AtmosphereStyle?, val mask: Int, val kind: String) {
        ORIGINAL("original", null, 0, "original"),
        DIRECTOR("director", AtmosphereStyle.DIRECTOR, SpatialDirectiveV026.COMPONENT_ALL, "mode"),
        CINEMATIC("cinematic", AtmosphereStyle.CINEMATIC, SpatialDirectiveV026.COMPONENT_ALL, "mode"),
        DREAMSCAPE("dreamscape", AtmosphereStyle.DREAMSCAPE, SpatialDirectiveV026.COMPONENT_ALL, "mode"),
        WIDTH_ONLY("width_only", AtmosphereStyle.CINEMATIC, SpatialDirectiveV026.COMPONENT_WIDTH, "component"),
        DEPTH_ONLY("depth_only", AtmosphereStyle.CINEMATIC, SpatialDirectiveV026.COMPONENT_DEPTH, "component"),
        FOCUS_ONLY("focus_only", AtmosphereStyle.DREAMSCAPE, SpatialDirectiveV026.COMPONENT_POSITION, "component"),
        BASS_ONLY("bass_only", AtmosphereStyle.CINEMATIC, SpatialDirectiveV026.COMPONENT_BASS, "component"),
    }

    private class Item(
        val name: String, val kind: String, val title: String, val l: FloatArray, val r: FloatArray,
        val shipWav: Boolean = false,
    )

    private class Run(
        val cfg: Cfg, val outL: FloatArray, val outR: FloatArray,
        val ticks: Int, val activeTicks: Int, val neutralTicks: Int, val vetoTicks: Int, val guardWidthTicks: Int,
        val maxWidth: Float, val maxDepth: Float, val maxAzAbs: Float, val maxRev: Float,
        val bassMinDb: Float, val bassMaxDb: Float,
        val telSideMax: Double, val telCorrMin: Double, val telCorrMean: Double, val telDriftMaxAbs: Double,
        val telRmsDeltaAbsMax: Double, val telBassDeltaAbsMax: Double, val telCentreDeltaAbsMax: Double,
        val telFieldToDryMax: Double, val telReflToDryMax: Double, val telReverbToDryMax: Double, val telItdMaxUs: Double,
        val telOutPeakMax: Double, val telPeakTrimMin: Double, val telGuardianReductions: Long,
        val usPerBlock: Double, val bassRequestDb: Float, val appliedWidthLast: Float, val appliedDepthLast: Float,
        val appliedAzLast: Float, val appliedBassLast: Float,
        val maxSpread: Float = 0f, val narrowPct: Double = 0.0,
        val tickT: DoubleArray = DoubleArray(0), val tickFB: DoubleArray = DoubleArray(0), val tickItd: DoubleArray = DoubleArray(0),
    )

    private class Metrics(
        val item: String, val kind: String, val cfg: Cfg, val n: Int, val from: Int, val to: Int,
        val srcRms: Double, val outRms: Double, val srcPeak: Double, val outPeak: Double, val srcTp: Double, val outTp: Double,
        val srcBal: Double, val outBal: Double, val srcSide: Double, val outSide: Double, val srcWidth: Double, val outWidth: Double,
        val srcCorr: Double, val outCorr: Double, val deltaRms: Double, val deltaBal: Double, val deltaWidth: Double,
        val deltaLow: Double, val deltaHigh: Double, val deltaVoice: Double, val deltaCentre: Double,
        val maxJump: Double, val zeroRunMs: Double, val finite: Boolean,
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

    /** Side/mid energy ratio in dB (v0.25 bench convention: "width_db"). */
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

    private fun filt(x: FloatArray, bq: Biquad): FloatArray = FloatArray(x.size) { i -> bq.process(x[i].toDouble()).toFloat() }

    /** Band-passed copy of both channels (2nd-order HP + 2nd-order LP). */
    private fun band(x: FloatArray, lo: Double, hi: Double): FloatArray = filt(filt(x, hp(lo)), lp(hi))

    private fun bandRmsMono(x: FloatArray, lo: Double, hi: Double, from: Int, to: Int): Double {
        val y = band(x, lo, hi)
        var s = 0.0
        for (i in from until to) s += y[i].toDouble() * y[i]
        return sqrt(s / (to - from).coerceAtLeast(1))
    }

    private fun bandRmsSRC(l: FloatArray, r: FloatArray, lo: Double, hi: Double, from: Int, to: Int): Double {
        val yl = band(l, lo, hi); val yr = band(r, lo, hi)
        return rms(yl, yr, from, to)
    }

    private fun midOf(l: FloatArray, r: FloatArray): FloatArray = FloatArray(l.size) { ((l[it] + r[it]) * 0.5f) }

    private fun energyShare(frac: Double, total: Double): Double = if (total > 1e-20) frac / total else 0.0

    private class Residual(
        val residRaw: Double, val residMatched: Double, val residLow: Double, val residMid: Double, val residHigh: Double,
        val framesGt1dbPct: Double, val framesVoiceGt1dbPct: Double, val framesMatchedGt1dbPct: Double,
    )

    private fun residual(aL: FloatArray, aR: FloatArray, bL: FloatArray, bR: FloatArray, from: Int, to: Int): Residual {
        fun res(xl: FloatArray, xr: FloatArray, yl: FloatArray, yr: FloatArray, s: Double, f: Int, t: Int): Double {
            var num = 0.0; var den = 0.0
            for (i in f until t) {
                val dl = xl[i] * s - yl[i]; val dr = xr[i] * s - yr[i]
                num += dl * dl + dr * dr; den += yl[i].toDouble() * yl[i] + yr[i].toDouble() * yr[i]
            }
            return 10.0 * log10(num / (den + 1e-20) + 1e-20)
        }
        val rmsA = rms(aL, aR, from, to); val rmsB = rms(bL, bR, from, to)
        val scale = if (rmsA > 1e-9) rmsB / rmsA else 1.0
        val raw = res(aL, aR, bL, bR, 1.0, from, to)
        val matched = res(aL, aR, bL, bR, scale, from, to)
        fun bandResid(bandL: FloatArray, bandR: FloatArray, f: Int, t: Int, s: Double): Double {
            var num = 0.0; var den = 0.0
            for (i in f until t) {
                val dl = bandL[i] * s - bandR[i]; val d2 = bandR[i].toDouble()
                num += dl * dl; den += d2 * d2
            }
            return 10.0 * log10(num / (den + 1e-20) + 1e-20)
        }
        fun residBand(lo: Double, hi: Double): Double {
            val al = band(aL, lo, hi); val ar = band(aR, lo, hi); val bl = band(bL, lo, hi); val br = band(bR, lo, hi)
            // level-matched inside the band: the band-level difference is already reported in the summary
            val srA = rms(al, ar, from, to); val srB = rms(bl, br, from, to)
            val s = if (srA > 1e-9) srB / srA else 1.0
            return bandResid(al, ar, from, to, s)
        }
        val low = residBand(20.0, 180.0); val mid = residBand(180.0, 1400.0); val high = residBand(1400.0, 9000.0)
        // Frames of 0.5 s (20 % overlap): where do A and B really differ in level?
        val frame = sr / 2; val hop = (sr * 0.4).toInt()
        var nFrames = 0; var gtAll = 0; var gtMatched = 0
        val aVoice = band(aL, 300.0, 3400.0); val aVoiceR = band(aR, 300.0, 3400.0)
        val bVoice = band(bL, 300.0, 3400.0); val bVoiceR = band(bR, 300.0, 3400.0)
        var gtVoice = 0
        var f = from
        while (f + frame <= to) {
            val ra = rms(aL, aR, f, f + frame); val rb = rms(bL, bR, f, f + frame)
            if (ra > 1e-7 && rb > 1e-7) {
                nFrames++
                if (abs(20.0 * log10(ra / rb)) >= 1.0) gtAll++
                if (abs(20.0 * log10(ra * scale / rb)) >= 1.0) gtMatched++
                val va = rms(aVoice, aVoiceR, f, f + frame); val vb = rms(bVoice, bVoiceR, f, f + frame)
                if (va > 1e-8 && vb > 1e-8 && abs(20.0 * log10(va / vb)) >= 1.0) gtVoice++
            }
            f += hop
        }
        return Residual(raw, matched, low, mid, high, 100.0 * gtAll / max(1, nFrames), 100.0 * gtVoice / max(1, nFrames), 100.0 * gtMatched / max(1, nFrames))
    }

    private fun measure(item: Item, run: Run): Metrics {
        val n = min(run.outL.size, run.outR.size)
        val a = min(n - 1, (2.5 * sr).toInt())
        val b = min(n, n - sr / 20)
        val l = item.l; val r = item.r
        val srcRms = rms(l, r, a, b); val outRms = rms(run.outL, run.outR, a, b)
        val lowIn = bandRmsSRC(l, r, 20.0, 180.0, a, b); val lowOut = bandRmsSRC(run.outL, run.outR, 20.0, 180.0, a, b)
        val hiIn = bandRmsSRC(l, r, 2500.0, 10000.0, a, b); val hiOut = bandRmsSRC(run.outL, run.outR, 2500.0, 10000.0, a, b)
        val voiceIn = bandRmsSRC(l, r, 300.0, 3400.0, a, b); val voiceOut = bandRmsSRC(run.outL, run.outR, 300.0, 3400.0, a, b)
        val midIn = bandRmsMono(midOf(l, r), 200.0, 4000.0, a, b); val midOut = bandRmsMono(midOf(run.outL, run.outR), 200.0, 4000.0, a, b)
        val finite = run.outL.all { it.isFinite() } && run.outR.all { it.isFinite() }
        return Metrics(
            item.name, item.kind, run.cfg, n, a, b,
            srcRms, outRms, peakOf(l, r), peakOf(run.outL, run.outR), truePeakDb(l, r), truePeakDb(run.outL, run.outR),
            balanceDb(l, r, a, b), balanceDb(run.outL, run.outR, a, b),
            sideEnergyPct(l, r, a, b), sideEnergyPct(run.outL, run.outR, a, b),
            widthSideMidDb(l, r, a, b), widthSideMidDb(run.outL, run.outR, a, b),
            correlation(l, r, a, b), correlation(run.outL, run.outR, a, b),
            db(outRms / srcRms), balanceDb(run.outL, run.outR, a, b) - balanceDb(l, r, a, b),
            widthSideMidDb(run.outL, run.outR, a, b) - widthSideMidDb(l, r, a, b),
            db(lowOut / lowIn), db(hiOut / hiIn), db(voiceOut / voiceIn), db(midOut / midIn),
            maxSampleJump(run.outL, run.outR), longestZeroRunMs(run.outL, run.outR), finite,
        )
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
        detuneRight: Double = 0.0, phase0: Double = 0.0,
    ) {
        val i0 = max(0, (startSec * sr).toInt()); val i1 = min(l.size, (endSec * sr).toInt())
        if (i1 <= i0) return
        val gl = sqrt(0.5 - 0.5 * pan.toDouble()); val gr = sqrt(0.5 + 0.5 * pan.toDouble())
        var phL = phase0; var phR = phase0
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

    /** Noise burst (hat / shaker / snare / cymbal): decaying white noise, differentiated [hp] times. */
    private fun addNoise(
        l: FloatArray, r: FloatArray, startSec: Double, durSec: Double, amp: Double, decaySec: Double,
        pan: Float = 0f, seed: Long = 1L, hpPasses: Int = 1, attackSec: Double = 0.002, swellTo: Double = 1.0,
    ) {
        val i0 = max(0, (startSec * sr).toInt()); val i1 = min(l.size, ((startSec + durSec) * sr).toInt())
        if (i1 <= i0) return
        val gl = sqrt(0.5 - 0.5 * pan.toDouble()).toFloat(); val gr = sqrt(0.5 + 0.5 * pan.toDouble()).toFloat()
        var s = seed * 6364136223846793005L + 1442695040888963407L
        var p1 = 0f; var p2 = 0f
        for (i in i0 until i1) {
            val t = (i - i0).toDouble() / sr
            s = s * 6364136223846793005L + 1442695040888963407L
            var nz = ((((s ushr 40) and 0xFFFFFF).toInt() / 8388608.0) - 1.0).toFloat()
            var k = 0
            while (k < hpPasses) { val d = nz - p1; p1 = nz; nz = d; k++ }
            val env = (min(1.0, t / attackSec.coerceAtLeast(1e-4)) * exp(-t / decaySec.coerceAtLeast(1e-3))).toFloat()
            val sw = (1.0 + (swellTo - 1.0) * (t / (durSec.coerceAtLeast(1e-3)))).toFloat()
            val v = nz * amp.toFloat() * env * sw
            l[i] += v * gl; r[i] += v * gr
            p2 += 0f
        }
        @Suppress("UNUSED_VARIABLE") val unused = p2
    }

    private fun normalize(l: FloatArray, r: FloatArray, targetPeak: Double = 0.88): Pair<FloatArray, FloatArray> {
        val p = peakOf(l, r); if (p < 1e-9) return Pair(l, r)
        val g = (targetPeak / p).toFloat()
        for (i in l.indices) { l[i] *= g; r[i] *= g }
        fun fade(a: FloatArray) {
            val f = (0.020 * sr).toInt()
            for (i in 0 until min(f, a.size)) { val k = i.toFloat() / f; a[i] *= k; a[a.size - 1 - i] *= k }
        }
        fade(l); fade(r)
        return Pair(l, r)
    }

    private fun newBufs(durSec: Double): Pair<FloatArray, FloatArray> {
        val n = (durSec * sr).toInt(); return Pair(FloatArray(n), FloatArray(n))
    }

    private fun finish(name: String, title: String, l: FloatArray, r: FloatArray, ship: Boolean = false): Item {
        val (nl, nr) = normalize(l, r); return Item(name, "synthetic", title, nl, nr, ship)
    }

    /** 1. Pop with a centred lead voice (verse 2-9 s, chorus 9-15 s), 120 BPM, wide synths (side ~12-15 %). */
    private fun synthPopVoice(): Item {
        val (l, r) = newBufs(18.0)
        val beat = 0.5
        // pads (verse Dm, chorus C)
        for (b in 0 until 34) {
            val t = b * beat; val chorus = t >= 9.0 && t < 15.0
            val notes = if (chorus) doubleArrayOf(130.81, 164.81, 196.0, 261.63) else doubleArrayOf(146.83, 174.61, 220.0)
            for ((k, f) in notes.withIndex()) {
                val a = if (chorus) 0.052 else 0.040
                addTone(l, r, t, t + beat + 0.05, f, a, attackSec = 0.03, releaseSec = 0.12, harmonics = 3, hTilt = 1.4, pan = -0.62f, detuneRight = 0.004, phase0 = 0.7 * k)
                addTone(l, r, t, t + beat + 0.05, f, a, attackSec = 0.03, releaseSec = 0.12, harmonics = 3, hTilt = 1.4, pan = 0.62f, detuneRight = -0.004, phase0 = 0.7 * k + 2.1)
            }
        }
        // bass + kick + hats
        for (b in 0 until 35) {
            val t = b * beat
            addTone(l, r, t, t + beat * 0.9, if (t >= 9.0 && t < 15.0) 65.41 * 1.5 else 73.42, 0.17, attackSec = 0.008, releaseSec = 0.06, harmonics = 2, hTilt = 1.6)
            addTone(l, r, t, t + 0.18, 58.0, 0.26, attackSec = 0.002, releaseSec = 0.02, decaySec = 0.06, harmonics = 1)
            addNoise(l, r, t + beat * 0.5, 0.05, 0.07, 0.012, pan = 0.5f, seed = 100L + b, hpPasses = 1)
            if (t >= 4.0) addNoise(l, r, t, 0.04, 0.055, 0.010, pan = -0.5f, seed = 300L + b, hpPasses = 1)
        }
        // voice-like centred lead: harmonics + formant partials, syllables 0.9 s on / 0.3 s off
        fun voicePhrase(t0v: Double, t1v: Double, f0: Double, amp: Double) {
            var t = t0v
            while (t < t1v - 0.3) {
                val end = min(t + 0.9, t1v)
                addTone(l, r, t, end, f0, amp, attackSec = 0.04, releaseSec = 0.10, harmonics = 8, hTilt = 1.15,
                    vibratoHz = 5.4, vibratoDepth = 0.007, swellTo = 1.25, swellStartSec = 0.0, swellEndSec = end - t)
                addTone(l, r, t, end, f0 * 3.2, amp * 0.45, attackSec = 0.05, releaseSec = 0.10, harmonics = 2, hTilt = 1.2)
                addTone(l, r, t, end, f0 * 5.0, amp * 0.22, attackSec = 0.05, releaseSec = 0.10, harmonics = 1)
                t = end + 0.30
            }
        }
        voicePhrase(2.0, 9.0, 220.0, 0.070)
        voicePhrase(9.0, 15.0, 246.94, 0.085)
        // lead arpeggio + wide synth in the chorus
        for (b in 18 until 30) {
            val t = b * beat + beat * 0.25
            val f = doubleArrayOf(523.25, 659.25, 783.99, 659.25)[b % 4]
            addTone(l, r, t, t + 0.22, f, 0.055, attackSec = 0.005, releaseSec = 0.08, decaySec = 0.12, harmonics = 3, hTilt = 1.3, pan = if (b % 2 == 0) -0.6f else 0.6f, phase0 = 0.9 * (b % 5))
            addNoise(l, r, t, 0.09, 0.06, 0.03, pan = if (b % 2 == 0) 0.75f else -0.75f, seed = 500L + b, hpPasses = 2)
        }
        addTone(l, r, 9.0, 15.0, 329.63, 0.045, attackSec = 0.05, releaseSec = 0.2, harmonics = 3, hTilt = 1.0, pan = 0.68f, detuneRight = 0.005, swellTo = 1.3, swellStartSec = 1.0, swellEndSec = 6.0, phase0 = 0.3)
        addTone(l, r, 9.0, 15.0, 329.63, 0.045, attackSec = 0.05, releaseSec = 0.2, harmonics = 3, hTilt = 1.0, pan = -0.68f, detuneRight = -0.005, swellTo = 1.3, swellStartSec = 1.0, swellEndSec = 6.0, phase0 = 1.9)
        addTone(l, r, 9.0, 15.0, 392.0, 0.040, attackSec = 0.05, releaseSec = 0.2, harmonics = 3, hTilt = 1.0, pan = 0.5f, detuneRight = -0.004, swellTo = 1.3, swellStartSec = 1.0, swellEndSec = 6.0, phase0 = 2.6)
        addTone(l, r, 9.0, 15.0, 392.0, 0.040, attackSec = 0.05, releaseSec = 0.2, harmonics = 3, hTilt = 1.0, pan = -0.5f, detuneRight = 0.004, swellTo = 1.3, swellStartSec = 1.0, swellEndSec = 6.0, phase0 = 0.8)
        return finish("pop_voice_stereo", "Pop voix centrale + pads larges (synthèse)", l, r, ship = true)
    }

    /** 2. Electro dance, 128 BPM, four-on-floor, wide stabs and pads (side ~20-25 %). */
    private fun synthElectroDance(): Item {
        val (l, r) = newBufs(16.0)
        val beat = 60.0 / 128.0
        val steps = (16.0 / beat).toInt()
        for (s in 0 until steps) {
            val t = s * beat
            addTone(l, r, t, t + 0.20, 55.0, 0.28, attackSec = 0.002, releaseSec = 0.02, decaySec = 0.07)
            addTone(l, r, t, t + beat * 0.48, 49.0, 0.19, attackSec = 0.005, releaseSec = 0.03, harmonics = 7, hTilt = 0.9)
            addTone(l, r, t, t + beat * 0.48, 98.0, 0.09, attackSec = 0.005, releaseSec = 0.03, harmonics = 6, hTilt = 0.9)
            addNoise(l, r, t + beat * 0.5, 0.12, 0.06, 0.045, seed = 700L + s, hpPasses = 2)
            if (s % 2 == 1) addNoise(l, r, t, 0.12, 0.08, 0.04, seed = 900L + s, hpPasses = 1)
            // stabs: two saw voices, left and right
            if (s % 2 == 0) {
                val f = if (s % 8 < 4) 130.81 else 110.0
                addTone(l, r, t, t + 0.16, f, 0.08, attackSec = 0.004, releaseSec = 0.05, decaySec = 0.10, harmonics = 6, hTilt = 1.0, pan = -0.7f, phase0 = 0.5)
                addTone(l, r, t, t + 0.16, f * 1.2599, 0.08, attackSec = 0.004, releaseSec = 0.05, decaySec = 0.10, harmonics = 6, hTilt = 1.0, pan = 0.7f, detuneRight = 0.003, phase0 = 1.7)
            }
        }
        // wide pad + robotic hook
        for (seg in 0 until 4) {
            val t = seg * 4.0
            addTone(l, r, t, t + 4.0, 261.63, 0.055, attackSec = 0.3, releaseSec = 0.4, harmonics = 4, hTilt = 1.1, pan = 0.75f, detuneRight = 0.005, phase0 = 0.4)
            addTone(l, r, t, t + 4.0, 261.63, 0.055, attackSec = 0.3, releaseSec = 0.4, harmonics = 4, hTilt = 1.1, pan = -0.75f, detuneRight = -0.005, phase0 = 2.2)
            addTone(l, r, t, t + 4.0, 329.63, 0.055, attackSec = 0.3, releaseSec = 0.4, harmonics = 4, hTilt = 1.1, pan = -0.7f, detuneRight = -0.005, phase0 = 1.0)
            addTone(l, r, t, t + 4.0, 329.63, 0.055, attackSec = 0.3, releaseSec = 0.4, harmonics = 4, hTilt = 1.1, pan = 0.7f, detuneRight = 0.005, phase0 = 2.9)
            addNoise(l, r, t, 4.0, 0.055, 3.0, pan = if (seg % 2 == 0) 0.8f else -0.8f, seed = 1100L + seg, hpPasses = 1, attackSec = 1.5)
        }
        for (s in 12 until steps - 8) {
            val t = s * beat
            if (s % 4 == 0 || s % 4 == 2) {
                addTone(l, r, t, t + beat * 0.5, 293.66, 0.060, attackSec = 0.01, releaseSec = 0.04, harmonics = 6, hTilt = 1.2, vibratoHz = 6.0, vibratoDepth = 0.01)
                addTone(l, r, t, t + beat * 0.5, 587.33, 0.028, attackSec = 0.01, releaseSec = 0.04, harmonics = 2, hTilt = 1.3)
            }
        }
        return finish("electro_dance", "Électro dance 128 BPM, basses four-on-floor, stabs L/R (synthèse)", l, r)
    }

    /** 3. Piano ballad + centred voice, strings swell (side ~6-10 %). */
    private fun synthPianoBallad(): Item {
        val (l, r) = newBufs(18.0)
        // gentle piano arpeggio (decaying harmonics), slightly off-centre
        val chords = arrayOf(doubleArrayOf(220.0, 261.63, 329.63, 440.0), doubleArrayOf(174.61, 220.0, 261.63, 349.23),
            doubleArrayOf(196.0, 246.94, 293.66, 392.0), doubleArrayOf(146.83, 196.0, 220.0, 293.66))
        for (bar in 0 until 9) {
            val t0b = bar * 2.0
            val ch = chords[bar % 4]
            for (n in 0 until 8) {
                val t = t0b + n * 0.25
                val f = ch[n % 4] * (if (n >= 4) 2.0 else 1.0)
                addTone(l, r, t, t + 1.6, f, 0.12, attackSec = 0.004, releaseSec = 0.3, decaySec = 0.7, harmonics = 6, hTilt = 1.5, pan = if (n % 2 == 0) -0.18f else 0.18f)
            }
            addTone(l, r, t0b, t0b + 2.0, ch[0] / 2.0, 0.12, attackSec = 0.02, releaseSec = 0.4, decaySec = 1.2, harmonics = 3, hTilt = 1.7)
        }
        // strings: low, wide, swelling
        for (k in 0 until 4) {
            val f = doubleArrayOf(146.83, 196.0, 246.94, 293.66)[k]
            addTone(l, r, 1.0, 17.5, f, 0.034, attackSec = 1.5, releaseSec = 1.5, harmonics = 4, hTilt = 1.3, pan = -0.65f, detuneRight = 0.004, phase0 = 0.8 * k,
                swellTo = 2.2, swellStartSec = 3.0, swellEndSec = 13.0)
            addTone(l, r, 1.0, 17.5, f, 0.034, attackSec = 1.5, releaseSec = 1.5, harmonics = 4, hTilt = 1.3, pan = 0.65f, detuneRight = -0.004, phase0 = 0.8 * k + 2.3,
                swellTo = 2.2, swellStartSec = 3.0, swellEndSec = 13.0)
        }
        // centred voice: verses 3-9 s, second part 10-16 s
        fun voice(t0v: Double, t1v: Double, f0: Double, amp: Double) {
            var t = t0v
            while (t < t1v - 0.2) {
                val end = min(t + 1.1, t1v)
                addTone(l, r, t, end, f0, amp, attackSec = 0.06, releaseSec = 0.14, harmonics = 7, hTilt = 1.2, vibratoHz = 5.2, vibratoDepth = 0.008)
                addTone(l, r, t, end, f0 * 3.0, amp * 0.4, attackSec = 0.07, releaseSec = 0.12, harmonics = 2, hTilt = 1.2)
                t = end + 0.22
            }
        }
        voice(3.0, 9.0, 196.0, 0.085)
        voice(10.0, 16.0, 220.0, 0.100)
        return finish("piano_ballad_voice", "Ballade piano + voix centrale, cordes en fond (synthèse)", l, r)
    }

    /** 4. Rock: double-tracked guitars hard left/right, bass, drums, lead (side ~25 %). */
    private fun synthRock(): Item {
        val (l, r) = newBufs(16.0)
        val beat = 0.42
        val steps = (16.0 / beat).toInt()
        val roots = doubleArrayOf(110.0, 110.0, 146.83, 130.81)   // A A D C
        for (s in 0 until steps) {
            val t = s * beat
            val loud = t >= 4.0 && t < 12.0
            val root = roots[(s / 8) % 4]
            // double-tracked rhythm guitars: one hard left, one hard right (different detune and timing)
            addTone(l, r, t, t + beat * 0.95, root, if (loud) 0.105 else 0.075, attackSec = 0.004, releaseSec = 0.03, harmonics = 12, hTilt = 0.85, pan = -0.78f)
            addTone(l, r, t, t + beat * 0.95, root * 1.4983, if (loud) 0.060 else 0.045, attackSec = 0.004, releaseSec = 0.03, harmonics = 10, hTilt = 0.9, pan = -0.72f)
            addTone(l, r, t + 0.008, t + beat * 0.95, root * 1.003, if (loud) 0.115 else 0.085, attackSec = 0.004, releaseSec = 0.03, harmonics = 12, hTilt = 0.85, pan = 0.78f, phase0 = 1.9)
            addTone(l, r, t + 0.008, t + beat * 0.95, root * 1.4983 * 0.997, if (loud) 0.068 else 0.052, attackSec = 0.004, releaseSec = 0.03, harmonics = 10, hTilt = 0.9, pan = 0.72f, phase0 = 0.6)
            // bass + drums
            addTone(l, r, t, t + beat * 0.9, root / 2.0, 0.16, attackSec = 0.006, releaseSec = 0.04, harmonics = 3, hTilt = 1.5)
            addTone(l, r, t, t + 0.16, 52.0, 0.24, attackSec = 0.002, releaseSec = 0.02, decaySec = 0.055)
            if (s % 2 == 1) addNoise(l, r, t, 0.16, 0.11, 0.05, seed = 1200L + s, hpPasses = 0)
            addNoise(l, r, t, 0.05, 0.06, 0.014, pan = if (s % 2 == 0) 0.55f else -0.55f, seed = 1400L + s, hpPasses = 1)
            if (loud) addNoise(l, r, t + beat * 0.5, 0.25, 0.07, 0.09, seed = 1600L + s, hpPasses = 2)
        }
        // lead guitar (chorus) + clean arpeggio (verse)
        for (b in 10 until 28) {
            val t = b * beat
            val f = doubleArrayOf(440.0, 523.25, 659.25, 587.33, 523.25, 440.0)[b % 6]
            addTone(l, r, t, t + beat * 0.9, f, 0.060, attackSec = 0.01, releaseSec = 0.05, harmonics = 5, hTilt = 1.1, vibratoHz = 5.5, vibratoDepth = 0.006, pan = 0.25f)
        }
        return finish("rock_guitars", "Rock : guitares doublées gauche/droite, basse, batterie, lead (synthèse)", l, r)
    }

    /** 5. Orchestra crescendo: strings, brass, timpani, cymbal swell (side ~15-20 %). */
    private fun synthOrchestra(): Item {
        val (l, r) = newBufs(18.0)
        val chord = doubleArrayOf(146.83, 174.61, 220.0, 293.66, 349.23, 440.0)
        for ((k, f) in chord.withIndex()) {
            val pan = -0.65 + 1.3 * k / (chord.size - 1)
            addTone(l, r, 0.5, 17.0, f, 0.055, attackSec = 1.2, releaseSec = 1.0, harmonics = 6, hTilt = 1.2, pan = pan.toFloat(), detuneRight = 0.0035, phase0 = 0.7 * k,
                swellTo = 2.6, swellStartSec = 3.0, swellEndSec = 13.5)
            addTone(l, r, 0.5, 17.0, f, 0.045, attackSec = 1.2, releaseSec = 1.0, harmonics = 6, hTilt = 1.2, pan = (-pan).toFloat(), detuneRight = -0.0035, phase0 = 0.7 * k + 2.0,
                swellTo = 2.6, swellStartSec = 3.0, swellEndSec = 13.5)
            addTone(l, r, 0.8, 17.0, f * 2.0, 0.024, attackSec = 1.5, releaseSec = 1.0, harmonics = 4, hTilt = 1.3, pan = (-pan * 0.8).toFloat(), detuneRight = -0.003, phase0 = 1.3 * k,
                swellTo = 2.2, swellStartSec = 5.0, swellEndSec = 13.5)
        }
        // brass
        addTone(l, r, 6.0, 14.5, 220.0, 0.080, attackSec = 0.4, releaseSec = 0.5, harmonics = 8, hTilt = 1.0, pan = -0.45f, swellTo = 2.2, swellStartSec = 2.0, swellEndSec = 7.5, phase0 = 0.2)
        addTone(l, r, 6.0, 14.5, 220.0, 0.070, attackSec = 0.4, releaseSec = 0.5, harmonics = 8, hTilt = 1.0, pan = 0.5f, swellTo = 2.2, swellStartSec = 2.0, swellEndSec = 7.5, phase0 = 1.6)
        addTone(l, r, 6.5, 14.5, 293.66, 0.075, attackSec = 0.4, releaseSec = 0.5, harmonics = 8, hTilt = 1.0, pan = 0.45f, swellTo = 2.2, swellStartSec = 2.0, swellEndSec = 7.5, phase0 = 0.9)
        addTone(l, r, 6.5, 14.5, 293.66, 0.065, attackSec = 0.4, releaseSec = 0.5, harmonics = 8, hTilt = 1.0, pan = -0.5f, swellTo = 2.2, swellStartSec = 2.0, swellEndSec = 7.5, phase0 = 2.4)
        addTone(l, r, 10.0, 14.5, 440.0, 0.055, attackSec = 0.3, releaseSec = 0.4, harmonics = 7, hTilt = 1.0, pan = 0.3f, swellTo = 2.0, swellStartSec = 1.0, swellEndSec = 4.0, phase0 = 1.1)
        // timpani + cymbal
        for ((k, t) in doubleArrayOf(2.0, 6.0, 8.0, 10.0, 12.0, 13.0, 13.75, 14.5).withIndex()) {
            addTone(l, r, t, t + 0.9, if (k % 2 == 0) 49.0 else 58.27, 0.20 + 0.02 * k, attackSec = 0.003, releaseSec = 0.3, decaySec = 0.35, harmonics = 2, hTilt = 1.8, pan = -0.1f)
        }
        addNoise(l, r, 11.0, 3.6, 0.10, 6.0, pan = 0.0f, seed = 2001, hpPasses = 2, attackSec = 0.5, swellTo = 3.0)
        // quiet intro/outro: sparse solo line
        addTone(l, r, 0.2, 2.5, 587.33, 0.045, attackSec = 0.2, releaseSec = 0.4, harmonics = 4, hTilt = 1.4, pan = 0.3f)
        addTone(l, r, 15.0, 17.5, 349.23, 0.045, attackSec = 0.2, releaseSec = 0.6, harmonics = 4, hTilt = 1.4, pan = -0.3f)
        return finish("orchestra_crescendo", "Orchestre : cordes larges, cuivres, timbales, crescendo (synthèse)", l, r)
    }

    /** 6. Narrow / mono pop: everything centred, side < 1.5 %. */
    private fun synthNarrowMono(): Item {
        val (l, r) = newBufs(16.0)
        val beat = 0.5
        for (b in 0 until 31) {
            val t = b * beat
            addTone(l, r, t, t + 0.18, 60.0, 0.25, attackSec = 0.002, releaseSec = 0.02, decaySec = 0.06)
            addTone(l, r, t, t + beat * 0.9, 73.42, 0.17, attackSec = 0.008, releaseSec = 0.06, harmonics = 2, hTilt = 1.6)
            val notes = if (t >= 8.0 && t < 14.0) doubleArrayOf(130.81, 164.81, 196.0) else doubleArrayOf(146.83, 174.61, 220.0)
            for (f in notes) addTone(l, r, t, t + beat + 0.02, f, 0.050, attackSec = 0.03, releaseSec = 0.1, harmonics = 3, hTilt = 1.3)
            addNoise(l, r, t + beat * 0.5, 0.04, 0.035, 0.01, seed = 2200L + b, hpPasses = 1)
            addTone(l, r, t + beat * 0.25, t + beat * 0.45, doubleArrayOf(523.25, 659.25, 587.33, 783.99)[b % 4], 0.045, attackSec = 0.006, releaseSec = 0.06, decaySec = 0.10, harmonics = 3, hTilt = 1.3)
        }
        var t = 2.0
        while (t < 14.0) {
            val end = min(t + 0.95, 14.0)
            addTone(l, r, t, end, 220.0, 0.085, attackSec = 0.04, releaseSec = 0.1, harmonics = 8, hTilt = 1.15, vibratoHz = 5.4, vibratoDepth = 0.007)
            addTone(l, r, t, end, 704.0, 0.035, attackSec = 0.05, releaseSec = 0.1, harmonics = 2, hTilt = 1.2)
            t = end + 0.3
        }
        return finish("narrow_mono", "Pop étroit / quasi mono : tout au centre (synthèse)", l, r, ship = false)
    }

    // ================================================================== items

    private fun synthItems(): List<Item> = listOf(synthPopVoice(), synthElectroDance(), synthPianoBallad(), synthRock(), synthOrchestra(), synthNarrowMono())

    private fun realItems(): List<Item> {
        val manifest = resource("v021/manifest.json").readText()
        val out = ArrayList<Item>()
        for (m in Regex("\\{[^{}]*\\}").findAll(manifest)) {
            val obj = m.value
            val file = Regex("\"file\"\\s*:\\s*\"([^\"]+)\"").find(obj)?.groupValues?.get(1) ?: continue
            val profile = Regex("\"profile\"\\s*:\\s*\"([^\"]+)\"").find(obj)?.groupValues?.get(1) ?: ""
            val title = Regex("\"title\"\\s*:\\s*\"([^\"]+)\"").find(obj)?.groupValues?.get(1) ?: ""
            val wav = resource(file)
            val (l, r) = readWav24kStereo(wav)
            val name = wav.nameWithoutExtension
            out += Item(name, "real_excerpt", "$title ($profile)", l, r, shipWav = name == "calm_piano")
        }
        return out
    }

    // ================================================================== simulation

    private fun heavyBass(item: Item): Boolean {
        val n = item.l.size
        val tot = rms(item.l, item.r, 0, n).let { it * it }
        val low = bandRmsSRC(item.l, item.r, 20.0, 250.0, 0, n).let { it * it }
        val sub = bandRmsSRC(item.l, item.r, 20.0, 120.0, 0, n).let { it * it }
        val lr = (low / (tot + 1e-20)).toFloat(); val sr2 = (sub / (tot + 1e-20)).toFloat()
        return sr2 >= BassIntelligenceV026.SUB_HEAVY_ON || lr >= BassIntelligenceV026.LOW_HEAVY_ON
    }

    private fun componentDirective(cfg: Cfg, tSec: Double, bassTrimDb: Float): SpatialDirectiveV026 = when (cfg) {
        Cfg.WIDTH_ONLY -> SpatialDirectiveV026(style = AtmosphereStyle.CINEMATIC, active = true, width = 0.80f, spread = 0.25f, components = SpatialDirectiveV026.COMPONENT_WIDTH)
        Cfg.DEPTH_ONLY -> SpatialDirectiveV026(style = AtmosphereStyle.CINEMATIC, active = true, depth = 0.70f,
            reverbDb = SmartSpatialDirectorV026.reverbDbForDepth(0.70f), components = SpatialDirectiveV026.COMPONENT_DEPTH)
        Cfg.FOCUS_ONLY -> SpatialDirectiveV026(style = AtmosphereStyle.DREAMSCAPE, active = true,
            azimuth = (0.80 * sin(2.0 * PI * 0.095 * tSec)).toFloat(), narrowFocus = true, components = SpatialDirectiveV026.COMPONENT_POSITION)
        Cfg.BASS_ONLY -> SpatialDirectiveV026(style = AtmosphereStyle.CINEMATIC, active = true, bassTrimDb = bassTrimDb, components = SpatialDirectiveV026.COMPONENT_BASS)
        else -> SpatialDirectiveV026()
    }

    private fun simulateComponent(item: Item, cfg: Cfg, bassTrimDb: Float): Run {
        val st = MusicSpatialStageV026(sr)
        val l = item.l; val r = item.r
        val blocks = l.size / block
        val outL = FloatArray(blocks * block); val outR = FloatArray(blocks * block)
        val bl = FloatArray(block); val br = FloatArray(block)
        var ticks = 0; var activeT = 0
        var maxW = 0f; var maxD = 0f; var maxAz = 0f; var maxRev = -60f
        var bMin = 0f; var bMax = 0f
        var telSideMax = 0.0; var telCorrMin = 1.0; var telCorrSum = 0.0; var telCorrN = 0
        var telDrift = 0.0; var telRms = 0.0; var telBass = 0.0; var telCentre = 0.0
        var telField = -120.0; var telRefl = -120.0; var telRev = -120.0; var telItd = 0.0
        var outPeakMax = 0.0; var peakTrimMin = 1.0; var telRed = 0L
        var renderNanos = 0L
        var lastD = SpatialDirectiveV026(); var lastTel: StageTelemetryV026? = null
        var maxSp = 0f; var narrowT = 0
        val tkT = ArrayList<Double>(); val tkFB = ArrayList<Double>(); val tkItd = ArrayList<Double>()
        for (b in 0 until blocks) {
            val pos = b * block
            System.arraycopy(l, pos, bl, 0, block); System.arraycopy(r, pos, br, 0, block)
            val d = componentDirective(cfg, pos.toDouble() / sr, bassTrimDb)
            val t0n = System.nanoTime()
            st.process(bl, br, block, d)
            renderNanos += System.nanoTime() - t0n
            System.arraycopy(bl, 0, outL, pos, block); System.arraycopy(br, 0, outR, pos, block)
            lastD = d
            if ((b + 1) % tickBlocks == 0) {
                ticks++
                val tel = st.telemetry()
                lastTel = tel
                if (d.active && !d.neutral) {
                    activeT++
                    if (tel.appliedWidth > maxW) maxW = tel.appliedWidth
                    if (tel.appliedDepth > maxD) maxD = tel.appliedDepth
                    if (abs(tel.appliedAzimuth) > maxAz) maxAz = abs(tel.appliedAzimuth)
                    if (!tel.appliedReverbDb.isNaN() && tel.appliedReverbDb > maxRev) maxRev = tel.appliedReverbDb
                    if (tel.appliedBassDb < bMin) bMin = tel.appliedBassDb
                    if (tel.appliedBassDb > bMax) bMax = tel.appliedBassDb
                    if (tel.appliedSpread > maxSp) maxSp = tel.appliedSpread
                    if (d.narrowFocus) narrowT++
                    tkT.add((pos + block).toDouble() / sr); tkFB.add(tel.fieldBalanceDb.toDouble()); tkItd.add(tel.itdUs.toDouble())
                    telSideMax = max(telSideMax, tel.sidePct.toDouble())
                    telCorrMin = min(telCorrMin, tel.correlation.toDouble()); telCorrSum += tel.correlation; telCorrN++
                    telDrift = max(telDrift, abs(tel.driftDb.toDouble()))
                    telRms = max(telRms, abs(tel.rmsDeltaDb.toDouble())); telBass = max(telBass, abs(tel.bassBandDeltaDb.toDouble()))
                    telCentre = max(telCentre, abs(tel.centreDeltaDb.toDouble()))
                    telField = max(telField, tel.fieldToDryDb.toDouble()); telRefl = max(telRefl, tel.reflToDryDb.toDouble())
                    telRev = max(telRev, tel.reverbToDryDb.toDouble()); telItd = max(telItd, abs(tel.itdUs.toDouble()))
                    outPeakMax = max(outPeakMax, tel.outPeak.toDouble()); peakTrimMin = min(peakTrimMin, tel.peakTrim.toDouble())
                    telRed = max(telRed, tel.guardianReductions)
                }
            }
        }
        val tel = lastTel
        return Run(cfg, outL, outR, ticks, activeT, 0, 0, 0, maxW, maxD, maxAz, maxRev, bMin, bMax,
            telSideMax, telCorrMin, if (telCorrN > 0) telCorrSum / telCorrN else 1.0, telDrift, telRms, telBass, telCentre,
            telField, telRefl, telRev, telItd, outPeakMax, peakTrimMin, telRed, renderNanos / 1000.0 / blocks, bassTrimDb,
            tel?.appliedWidth ?: 0f, tel?.appliedDepth ?: 0f, tel?.appliedAzimuth ?: 0f, tel?.appliedBassDb ?: 0f,
            maxSp, 100.0 * narrowT / max(1, activeT), tkT.toDoubleArray(), tkFB.toDoubleArray(), tkItd.toDoubleArray())
            .also { @Suppress("UNUSED_VARIABLE") val x = lastD }
    }

    private fun simulateChain(item: Item, cfg: Cfg): Run {
        val style = cfg.style!!
        val l = item.l; val r = item.r
        val smart = SmartEngine(sr, enableSpatialV026 = true)
        smart.updateConfig(smart.config.copy(aiEnabled = false, atmosphereEnabled = true, atmosphereStyle = style))
        val engine = EngineCore(sr)
        engine.setParams(EngineParams(layers = emptyList(), bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
        val blocks = l.size / block
        val outL = FloatArray(blocks * block); val outR = FloatArray(blocks * block)
        val iL = FloatArray(block); val iR = FloatArray(block); val oL = FloatArray(block); val oR = FloatArray(block)
        var ticks = 0; var activeT = 0; var neutralT = 0; var vetoT = 0; var guardWT = 0
        var maxW = 0f; var maxD = 0f; var maxAz = 0f; var maxRev = -60f
        var bMin = 0f; var bMax = 0f
        var telSideMax = 0.0; var telCorrMin = 1.0; var telCorrSum = 0.0; var telCorrN = 0
        var telDrift = 0.0; var telRms = 0.0; var telBass = 0.0; var telCentre = 0.0
        var telField = -120.0; var telRefl = -120.0; var telRev = -120.0; var telItd = 0.0
        var outPeakMax = 0.0; var peakTrimMin = 1.0; var telRed = 0L
        var renderNanos = 0L
        var nextTick = t0
        var lastD = SpatialDirectiveV026()
        var maxSp = 0f; var narrowT = 0
        val tkT = ArrayList<Double>(); val tkFB = ArrayList<Double>(); val tkItd = ArrayList<Double>()
        for (b in 0 until blocks) {
            val tNow = t0 + b.toLong() * block * 1_000_000L / sr
            val pos = b * block
            if (tNow >= nextTick) {
                ticks++
                smart.tick(nextTick)
                val d = smart.spatialDirectiveV026
                lastD = d
                engine.setMusicSpatialV026(d)
                val tel = engine.musicSpatialTelemetryV026()
                smart.spatialTelemetryV026 = tel
                if (d.active && !d.neutral) {
                    activeT++
                    if (d.width > maxW) maxW = d.width
                    if (d.depth > maxD) maxD = d.depth
                    if (abs(d.azimuth) > maxAz) maxAz = abs(d.azimuth)
                    if (d.reverbDb > maxRev) maxRev = d.reverbDb
                    if (d.bassTrimDb < bMin) bMin = d.bassTrimDb
                    if (d.bassTrimDb > bMax) bMax = d.bassTrimDb
                    if ((d.guardianFlags and SpatialDirectiveV026.GUARD_WIDTH) != 0) guardWT++
                    if (tel.appliedSpread > maxSp) maxSp = tel.appliedSpread
                    if (d.narrowFocus) narrowT++
                    tkT.add((nextTick - t0) / 1_000_000.0); tkFB.add(tel.fieldBalanceDb.toDouble()); tkItd.add(tel.itdUs.toDouble())
                    telSideMax = max(telSideMax, tel.sidePct.toDouble())
                    telCorrMin = min(telCorrMin, tel.correlation.toDouble()); telCorrSum += tel.correlation; telCorrN++
                    telDrift = max(telDrift, abs(tel.driftDb.toDouble()))
                    telRms = max(telRms, abs(tel.rmsDeltaDb.toDouble())); telBass = max(telBass, abs(tel.bassBandDeltaDb.toDouble()))
                    telCentre = max(telCentre, abs(tel.centreDeltaDb.toDouble()))
                    telField = max(telField, tel.fieldToDryDb.toDouble()); telRefl = max(telRefl, tel.reflToDryDb.toDouble())
                    telRev = max(telRev, tel.reverbToDryDb.toDouble()); telItd = max(telItd, abs(tel.itdUs.toDouble()))
                    outPeakMax = max(outPeakMax, tel.outPeak.toDouble()); peakTrimMin = min(peakTrimMin, tel.peakTrim.toDouble())
                    telRed = max(telRed, tel.guardianReductions)
                }
                if (d.neutral) neutralT++
                if (d.guardianVeto) vetoT++
                nextTick += tickMs * 1000L
            }
            System.arraycopy(l, pos, iL, 0, block); System.arraycopy(r, pos, iR, 0, block)
            smart.analyze(iL, iR, block)
            val t0n = System.nanoTime()
            engine.render(iL, iR, oL, oR, block)
            renderNanos += System.nanoTime() - t0n
            System.arraycopy(oL, 0, outL, pos, block); System.arraycopy(oR, 0, outR, pos, block)
        }
        smart.musicAi.close()
        return Run(cfg, outL, outR, ticks, activeT, neutralT, vetoT, guardWT, maxW, maxD, maxAz, maxRev, bMin, bMax,
            telSideMax, telCorrMin, if (telCorrN > 0) telCorrSum / telCorrN else 1.0, telDrift, telRms, telBass, telCentre,
            telField, telRefl, telRev, telItd, outPeakMax, peakTrimMin, telRed, renderNanos / 1000.0 / blocks, bMin,
            lastD.width, lastD.depth, lastD.azimuth, lastD.bassTrimDb,
            maxSp, 100.0 * narrowT / max(1, activeT), tkT.toDoubleArray(), tkFB.toDoubleArray(), tkItd.toDoubleArray())
    }

    private fun simulate(item: Item, cfg: Cfg): Run {
        if (cfg == Cfg.ORIGINAL) {
            val n = (min(item.l.size, item.r.size) / block) * block
            return Run(cfg, item.l.copyOf(n), item.r.copyOf(n), 0, 0, 0, 0, 0, 0f, 0f, 0f, -60f, 0f, 0f,
                0.0, 1.0, 1.0, 0.0, 0.0, 0.0, 0.0, -120.0, -120.0, -120.0, 0.0, 0.0, 1.0, 0L, 0.0, 0f, 0f, 0f, 0f, 0f)
        }
        return if (cfg.kind == "mode") simulateChain(item, cfg)
        else simulateComponent(item, cfg, if (cfg == Cfg.BASS_ONLY) (if (heavyBass(item)) BassIntelligenceV026.MAX_CUT_DB else 0f) else 0f)
    }

    // ================================================================== CSV helpers

    private fun f(v: Double, d: Int = 2): String = String.format(Locale.ROOT, "%.${d}f", v)
    private fun f(v: Float, d: Int = 2): String = String.format(Locale.ROOT, "%.${d}f", v.toDouble())

    private class MotionSeries(val t: DoubleArray, val bal: DoubleArray, val balHi: DoubleArray, val side: DoubleArray, val corr: DoubleArray, val fb: DoubleArray, val itd: DoubleArray)

    private fun motionSeries(l: FloatArray, r: FloatArray, tickT: DoubleArray, tickFB: DoubleArray, tickItd: DoubleArray): MotionSeries {
        val hiL = band(l, 2500.0, 8000.0); val hiR = band(r, 2500.0, 8000.0)
        val w = sr / 4
        val count = l.size / w
        val t = DoubleArray(count); val bal = DoubleArray(count); val balHi = DoubleArray(count)
        val side = DoubleArray(count); val corr = DoubleArray(count); val fb = DoubleArray(count); val itd = DoubleArray(count)
        for (k in 0 until count) {
            val a = k * w; val b = a + w
            t[k] = (a + b) * 0.5 / sr
            bal[k] = balanceDb(l, r, a, b); balHi[k] = balanceDb(hiL, hiR, a, b)
            side[k] = sideEnergyPct(l, r, a, b); corr[k] = correlation(l, r, a, b)
            var sfb = 0.0; var sit = 0.0; var cn = 0
            for (q in tickT.indices) { val tt = tickT[q]; if (tt >= a.toDouble() / sr && tt < b.toDouble() / sr) { sfb += tickFB[q]; sit += tickItd[q]; cn++ } }
            if (cn > 0) { fb[k] = sfb / cn; itd[k] = sit / cn }
        }
        return MotionSeries(t, bal, balHi, side, corr, fb, itd)
    }

    private fun p2p(a: DoubleArray, from: Int, to: Int): Double {
        var mn = 1e9; var mx = -1e9
        for (i in from until min(to, a.size)) { if (a[i] < mn) mn = a[i]; if (a[i] > mx) mx = a[i] }
        return if (mx > -1e8) mx - mn else 0.0
    }

    /**
     * Slow-motion spectrum of [x] (4 Hz sampling) on [fromSec, toSec]: linear detrend, then sine fit
     * scan from 0.040 to 0.320 Hz (step 0.005 Hz). Returns (dominant frequency Hz, amplitude in dB
     * at the director's orbit frequency 0.095 Hz). Content noise is not periodic, so the peak only
     * shows up when the stage really drives a slow movement.
     */
    private fun motionPeak(x: DoubleArray, t: DoubleArray, fromSec: Double, toSec: Double): Pair<Double, Double> {
        val i0 = (fromSec * 4).toInt().coerceIn(0, max(0, t.size - 1)); val i1 = (toSec * 4).toInt().coerceIn(0, t.size)
        val n = i1 - i0
        if (n < 8) return Pair(0.0, 0.0)
        var mt = 0.0; var mx = 0.0
        for (i in i0 until i1) { mt += t[i]; mx += x[i] }
        mt /= n; mx /= n
        var stt = 0.0; var stx = 0.0
        for (i in i0 until i1) { val dt = t[i] - mt; stt += dt * dt; stx += dt * (x[i] - mx) }
        val slope = if (stt > 1e-12) stx / stt else 0.0
        val r = DoubleArray(n)
        for (i in 0 until n) { val dt = t[i0 + i] - mt; r[i] = x[i0 + i] - mx - slope * dt }
        fun amp(fHz: Double): Double {
            var c = 0.0; var s = 0.0
            for (i in 0 until n) { val ph = 2.0 * PI * fHz * (t[i0 + i] - mt); c += r[i] * cos(ph); s += r[i] * sin(ph) }
            return 2.0 * sqrt(c * c + s * s) / n
        }
        var bestF = 0.0; var bestA = 0.0
        var f = 0.040
        while (f <= 0.3201) {
            val a = amp(f)
            if (a > bestA) { bestA = a; bestF = f }
            f += 0.005
        }
        val ampDb = if (amp(0.095) > 1e-6) 20.0 * log10(amp(0.095)) else -120.0
        return Pair(bestF, ampDb)
    }

    // ================================================================== bench

    private class Row(
        val item: String, val kind: String, val cfg: Cfg, val title: String,
        val srcSide: Double, val outSide: Double, val srcWidth: Double, val outWidth: Double, val deltaWidth: Double,
        val deltaRms: Double, val deltaLow: Double, val deltaHigh: Double, val deltaVoice: Double, val deltaCentre: Double,
        val srcCorr: Double, val outCorr: Double, val outPeak: Double, val outTp: Double, val finite: Boolean, val maxJump: Double, val zeroRunMs: Double,
        val srcRms: Double, val outRms: Double, val srcBal: Double, val outBal: Double,
        val ticks: Int, val activeTicks: Int, val neutralTicks: Int, val vetoTicks: Int, val guardWidthTicks: Int,
        val maxWidth: Float, val maxDepth: Float, val maxAz: Float, val maxRev: Float, val bassMin: Float, val bassMax: Float, val bassRequestDb: Float,
        val telSideMax: Double, val telCorrMin: Double, val telCorrMean: Double, val telDriftMaxAbs: Double,
        val telRmsDeltaAbsMax: Double, val telBassDeltaAbsMax: Double, val telCentreDeltaAbsMax: Double,
        val telFieldToDryMax: Double, val telReflToDryMax: Double, val telReverbToDryMax: Double, val telItdMaxUs: Double,
        val telOutPeakMax: Double, val telPeakTrimMin: Double, val telGuardianReductions: Long,
        val usPerBlock: Double, val appliedWidthLast: Float, val appliedDepthLast: Float, val appliedAzLast: Float, val appliedBassLast: Float,
        val from: Int, val to: Int, val n: Int,
    )

    private fun rowOf(item: Item, m: Metrics, r: Run): Row = Row(
        item.name, item.kind, r.cfg, item.title, m.srcSide, m.outSide, m.srcWidth, m.outWidth, m.deltaWidth,
        m.deltaRms, m.deltaLow, m.deltaHigh, m.deltaVoice, m.deltaCentre, m.srcCorr, m.outCorr, m.outPeak, m.outTp, m.finite, m.maxJump, m.zeroRunMs,
        m.srcRms, m.outRms, m.srcBal, m.outBal, r.ticks, r.activeTicks, r.neutralTicks, r.vetoTicks, r.guardWidthTicks,
        r.maxWidth, r.maxDepth, r.maxAzAbs, r.maxRev, r.bassMinDb, r.bassMaxDb, r.bassRequestDb,
        r.telSideMax, r.telCorrMin, r.telCorrMean, r.telDriftMaxAbs, r.telRmsDeltaAbsMax, r.telBassDeltaAbsMax, r.telCentreDeltaAbsMax,
        r.telFieldToDryMax, r.telReflToDryMax, r.telReverbToDryMax, r.telItdMaxUs, r.telOutPeakMax, r.telPeakTrimMin, r.telGuardianReductions,
        r.usPerBlock, r.appliedWidthLast, r.appliedDepthLast, r.appliedAzLast, r.appliedBassLast, m.from, m.to, m.n,
    )

    private fun rowCsv(item: Item, m: Metrics, run: Run): String {
        val tickDiv = max(1, run.ticks)
        return listOf(
            item.name, item.kind, "\"${item.title.replace("\"", "'")}\"", run.cfg.id, run.cfg.kind, run.cfg.style?.name ?: "ORIGINAL", run.cfg.mask,
            f(m.from.toDouble() / sr, 1), f(m.to.toDouble() / sr, 1),
            f(db(m.srcRms)), f(db(m.outRms)), f(m.deltaRms), f(db(m.srcPeak)), f(db(m.outPeak)), f(m.srcTp), f(m.outTp),
            f(m.srcBal), f(m.outBal), f(m.deltaBal), f(m.srcSide), f(m.outSide), f(m.outSide - m.srcSide), f(m.srcWidth), f(m.outWidth), f(m.deltaWidth), f(m.srcCorr, 4), f(m.outCorr, 4),
            f(m.deltaLow), f(m.deltaHigh), f(m.deltaVoice), f(m.deltaCentre), f(m.maxJump, 3), f(m.zeroRunMs, 1), m.finite,
            run.ticks, f(100.0 * run.activeTicks / tickDiv, 1), f(100.0 * run.neutralTicks / tickDiv, 1), f(100.0 * run.vetoTicks / tickDiv, 1), run.guardWidthTicks,
            f(run.maxWidth, 3), f(run.maxDepth, 3), f(run.maxAzAbs, 3), f(run.maxRev, 1), f(run.maxSpread, 3), f(run.narrowPct, 1), f(p2p(run.tickFB, 0, run.tickFB.size)),
            f(run.bassMinDb), f(run.bassMaxDb), f(run.bassRequestDb),
            f(run.telSideMax), f(run.telCorrMin, 3), f(run.telCorrMean, 3), f(run.telDriftMaxAbs), f(run.telRmsDeltaAbsMax), f(run.telBassDeltaAbsMax), f(run.telCentreDeltaAbsMax),
            f(run.telFieldToDryMax, 1), f(run.telReflToDryMax, 1), f(run.telReverbToDryMax, 1), f(run.telItdMaxUs, 0), f(run.telOutPeakMax, 4), f(run.telPeakTrimMin, 3), run.telGuardianReductions,
            f(run.usPerBlock, 1), f((block.toDouble() / sr * 1_000_000.0) / max(1e-6, run.usPerBlock), 1),
        ).joinToString(",")
    }

    @Test
    fun abBenchV026() {
        docsDir.mkdirs(); wavDir.mkdirs()
        wavDir.listFiles()?.forEach { it.delete() }
        val items = synthItems() + realItems()
        println("V026_BENCH items=${items.size} (synthetic=${items.count { it.kind == "synthetic" }}, real=${items.count { it.kind == "real_excerpt" }})")

        val summary = StringBuilder()
        summary.append("item,kind,item_title,config,config_kind,style,components_mask,from_s,to_s,src_rms_dbfs,out_rms_dbfs,delta_rms_db,src_peak_dbfs,out_peak_dbfs,src_tp_est_dbtp,out_tp_est_dbtp,")
        summary.append("src_balance_db,out_balance_db,delta_balance_db,src_side_pct,out_side_pct,delta_side_pct,src_width_db,out_width_db,delta_width_db,src_corr,out_corr,")
        summary.append("delta_low_db,delta_high_db,delta_voice_db,delta_centre_db,max_sample_jump,zero_run_ms,finite,")
        summary.append("ticks,active_pct,neutral_pct,veto_pct,guard_width_ticks,max_width,max_depth,max_abs_az,max_reverb,max_spread,narrow_pct,field_bal_swing_db,bass_trail_min_db,bass_trail_max_db,bass_request_db,")
        summary.append("tel_side_pct_max,tel_corr_min,tel_corr_mean,tel_drift_absmax_db,tel_rms_delta_absmax_db,tel_bass_delta_absmax_db,tel_centre_delta_absmax_db,")
        summary.append("tel_field_to_dry_max_db,tel_refl_to_dry_max_db,tel_reverb_to_dry_max_db,tel_itd_absmax_us,tel_out_peak_max,tel_peak_trim_min,tel_guardian_reductions,render_us_per_block,realtime_x\n")

        val modes = StringBuilder()
        modes.append("item,kind,pairA,pairB,resid_raw_db,resid_level_matched_db,resid_low_db,resid_mid_db,resid_high_db,frames_gt1db_pct,frames_voice_gt1db_pct,frames_matched_gt1db_pct,")
        modes.append("A_side_pct,B_side_pct,delta_side_pt,A_width_db,B_width_db,delta_width_db,A_corr,B_corr,A_bal_swing_db,B_bal_swing_db,delta_bal_swing_db,A_bal_swing_hi_db,B_bal_swing_hi_db,delta_bal_swing_hi_db,A_field_swing_db,B_field_swing_db,A_field_orbit_hz,B_field_orbit_hz,A_field_amp095_db,B_field_amp095_db,delta_rms_db\n")

        val motion = StringBuilder()
        motion.append("item,kind,config,t_s,balance_db,balance_hi_db,side_pct,corr,field_balance_db,itd_us\n")

        val perf = StringBuilder()
        perf.append("item,config,render_us_per_block,realtime_x,blocks\n")

        val rows = ArrayList<Row>()
        val pairLines = ArrayList<String>()
        val shipClip = (10.0 * sr).toInt()
        val pairs = listOf(
            Cfg.ORIGINAL to Cfg.DIRECTOR, Cfg.ORIGINAL to Cfg.CINEMATIC, Cfg.ORIGINAL to Cfg.DREAMSCAPE,
            Cfg.DIRECTOR to Cfg.CINEMATIC, Cfg.DIRECTOR to Cfg.DREAMSCAPE, Cfg.CINEMATIC to Cfg.DREAMSCAPE,
        )

        for (item in items) {
            val nTotal = (min(item.l.size, item.r.size) / block) * block
            println("V026_BENCH item=${item.name} kind=${item.kind} dur=${f(nTotal.toDouble() / sr, 1)}s")
            val runByCfg = HashMap<String, Run>()
            val metricByCfg = HashMap<String, Metrics>()
            val motionByCfg = HashMap<String, MotionSeries>()
            for (cfg in Cfg.values()) {
                val run = simulate(item, cfg)
                val m = measure(item, run)
                metricByCfg[cfg.id] = m; runByCfg[cfg.id] = run
                rows += rowOf(item, m, run)
                summary.append(rowCsv(item, m, run)).append("\n")
                perf.append(listOf(item.name, cfg.id, f(run.usPerBlock, 2), f((block.toDouble() / sr * 1_000_000.0) / max(1e-6, run.usPerBlock), 1), nTotal / block).joinToString(",")).append("\n")
                if (cfg == Cfg.ORIGINAL || cfg == Cfg.DIRECTOR || cfg == Cfg.CINEMATIC || cfg == Cfg.DREAMSCAPE || cfg == Cfg.FOCUS_ONLY) {
                    val ms = motionSeries(run.outL, run.outR, run.tickT, run.tickFB, run.tickItd)
                    motionByCfg[cfg.id] = ms
                    for (k in ms.t.indices) motion.append(listOf(item.name, item.kind, cfg.id, f(ms.t[k], 2), f(ms.bal[k], 3), f(ms.balHi[k], 3), f(ms.side[k], 2), f(ms.corr[k], 4), f(ms.fb[k], 3), f(ms.itd[k], 0)).joinToString(",")).append("\n")
                }
            }
            for ((ca, cb) in pairs) {
                val ra = runByCfg[ca.id]!!; val rb = runByCfg[cb.id]!!
                val ma = metricByCfg[ca.id]!!; val mb = metricByCfg[cb.id]!!
                val res = residual(ra.outL, ra.outR, rb.outL, rb.outR, ma.from, ma.to)
                val sa = motionByCfg[ca.id]; val sb = motionByCfg[cb.id]
                val swingA = if (sa != null) p2p(sa.bal, 0, sa.bal.size) else 0.0
                val swingB = if (sb != null) p2p(sb.bal, 0, sb.bal.size) else 0.0
                val hiA = if (sa != null) p2p(sa.balHi, 0, sa.balHi.size) else 0.0
                val hiB = if (sb != null) p2p(sb.balHi, 0, sb.balHi.size) else 0.0
                val (orbA, ampA) = if (sa != null) motionPeak(sa.fb, sa.t, 2.5, item.l.size.toDouble() / sr) else Pair(0.0, -120.0)
                val (orbB, ampB) = if (sb != null) motionPeak(sb.fb, sb.t, 2.5, item.l.size.toDouble() / sr) else Pair(0.0, -120.0)
                val fswA = if (sa != null) p2p(sa.fb, 0, sa.fb.size) else 0.0
                val fswB = if (sb != null) p2p(sb.fb, 0, sb.fb.size) else 0.0
                modes.append(listOf(
                    item.name, item.kind, ca.id, cb.id, f(res.residRaw), f(res.residMatched), f(res.residLow), f(res.residMid), f(res.residHigh),
                    f(res.framesGt1dbPct, 1), f(res.framesVoiceGt1dbPct, 1), f(res.framesMatchedGt1dbPct, 1),
                    f(ma.outSide), f(mb.outSide), f(mb.outSide - ma.outSide), f(ma.outWidth), f(mb.outWidth), f(mb.deltaWidth - ma.deltaWidth),
                    f(ma.outCorr, 3), f(mb.outCorr, 3), f(swingA), f(swingB), f(swingB - swingA), f(hiA), f(hiB), f(hiB - hiA), f(fswA), f(fswB), f(orbA, 3), f(orbB, 3), f(ampA, 1), f(ampB, 1), f(mb.deltaRms - ma.deltaRms),
                ).joinToString(",")).append("\n")
                pairLines += "V026_BENCH %-20s %-22s raw %6.1f matched %6.1f low %6.1f mid %6.1f high %6.1f | frames %4.0f%% %4.0f%% %4.0f%% | dSide %+5.1f dSwing %+.2f dSwingHi %+.2f | fSwing %.2f/%.2f fOrb %.3f/%.3f amp095 %.1f/%.1f | dRMS %+.2f".format(
                    item.name, "${ca.id}|${cb.id}", res.residRaw, res.residMatched, res.residLow, res.residMid, res.residHigh,
                    res.framesGt1dbPct, res.framesVoiceGt1dbPct, res.framesMatchedGt1dbPct, mb.outSide - ma.outSide, swingB - swingA, hiB - hiA, fswA, fswB, orbA, orbB, ampA, ampB, mb.deltaRms - ma.deltaRms)
            }
            if (item.shipWav) {
                for (cfg in Cfg.values()) {
                    val run = runByCfg[cfg.id]!!
                    val from = (2.5 * sr).toInt(); val to = min(run.outL.size, from + shipClip)
                    writeWav(File(wavDir, "${item.name}_${cfg.id}.wav"), run.outL, run.outR, from, to)
                }
            }
            // compact console lines for this item
            val line = StringBuilder("V026_BENCH %-20s".format(item.name))
            for (cfgId in listOf("original", "director", "cinematic", "dreamscape")) {
                val m = metricByCfg[cfgId]!!; val r = runByCfg[cfgId]!!
                if (cfgId == "original") line.append(" | %.1f%% %.1f".format(m.srcSide, m.srcWidth))
                else line.append(" | %.1f%% %+.1f %+.1f %+.1f %+.1f %+.1f [w%.2f d%.2f az%.2f rev%.0f v%.0f%%]".format(
                    m.outSide, m.deltaWidth, m.deltaRms, m.deltaLow, m.deltaHigh, m.deltaCentre, r.maxWidth, r.maxDepth, r.maxAzAbs, r.maxRev, 100.0 * r.activeTicks / max(1, r.ticks)))
            }
            println(line)
            val comp = StringBuilder("V026_BENCH   components          ")
            for (cfgId in listOf("width_only", "depth_only", "focus_only", "bass_only")) {
                val m = metricByCfg[cfgId]!!
                comp.append(" | %s: side %.1f%% dW %+.1f dLow %+.1f dRMS %+.1f".format(cfgId, m.outSide, m.deltaWidth, m.deltaLow, m.deltaRms))
            }
            println(comp)
            runByCfg.clear(); metricByCfg.clear(); motionByCfg.clear()
        }

        File(docsDir, "ab_summary_v026.csv").writeText(summary.toString())
        File(docsDir, "ab_modes_v026.csv").writeText(modes.toString())
        File(docsDir, "motion_v026.csv").writeText(motion.toString())
        File(docsDir, "performance_v026.csv").writeText(perf.toString())
        for (l in pairLines) println(l)
        println("V026_BENCH files: ${File(docsDir, "ab_summary_v026.csv").length()} B summary, ${File(docsDir, "ab_modes_v026.csv").length()} B modes, ${File(docsDir, "motion_v026.csv").length()} B motion, wav=${wavDir.listFiles()?.size ?: 0}")

        fun row(item: String, cfg: Cfg) = rows.first { it.item == item && it.cfg == cfg }
        // ---- sanity: every configuration stays finite and bounded, every component stage really runs
        for (r in rows) {
            assertTrue("${r.item} ${r.cfg.id}: finite", r.finite)
            assertTrue("${r.item} ${r.cfg.id}: output bounded (peak ${r.outPeak})", r.outPeak <= 1.0)
            assertTrue("${r.item} ${r.cfg.id}: measurement window valid", r.to > r.from + sr)
        }
        for (item in items) {
            for (cfg in listOf(Cfg.WIDTH_ONLY, Cfg.DEPTH_ONLY, Cfg.FOCUS_ONLY, Cfg.BASS_ONLY)) {
                val r = row(item.name, cfg)
                assertTrue("${item.name} ${cfg.id}: stage active (${r.activeTicks}/${r.ticks})", r.activeTicks > r.ticks / 2)
            }
        }
        assertTrue("WAV files written (${wavDir.listFiles()?.size ?: 0})", (wavDir.listFiles()?.size ?: 0) == items.count { it.shipWav } * Cfg.values().size)
        println("V026_BENCH done rows=${rows.size}")
    }
}
