package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.engine.EngineCore
import com.sonicsphere.core.engine.EngineParams
import com.sonicsphere.core.modes.ModeId
import com.sonicsphere.core.modes.Modes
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
 * v0.28 — A/B bench (JVM, 48 kHz, deterministic): old spatial modes vs SMART v0.28 on the exact
 * same frames of each item. Every WAV is a real engine render (EngineCore old modes / SmartEngine
 * + EngineCore + MusicSpatialStageV028), never a simulated spatial signal.
 *
 * 11 configurations: original, 3d, 4d, 8d, 16d, atmos_360, reverb_room, binaural, director,
 * cinematic, dreamscape (the last three = SMART v0.28 DIRECTOR / CINEMATIC / DREAMSCAPE).
 * "Dolby Atmos": the repository has no separate Atmos engine; the only Atmos-related mode is
 * IMMERSIVE_360 (non certified Dolby), rendered once as `atmos_360`; BINAURAL is added as the
 * 11th distinct real mode (same convention as the v0.27 bench).
 *
 * Items (20): 12 synthetic profiles generated at 48 kHz (voice alone, voice+accompaniment, piano,
 * guitar, strings, drums/percussion, orchestra crescendo, electronic, wide mix, centred mix,
 * heavy bass, dynamic transitions) + 8 free 24 kHz real excerpts upsampled 2x to 48 kHz
 * (calm_piano, melancholic_nocturne, epic_orchestra, dynamic_orchestra, voice_choir, electronic_dense, wide_stereo_electronic, wide_decay_stereo — see docs/measurements/v028/README.md).
 * No commercial track (Hikaru Nara, I Really Want to Stay at Your House) is available or tested.
 *
 * Outputs: docs/measurements/v028/ab_summary_v028.csv, ab_modes_v028.csv, motion_v028.csv,
 * performance_v028.csv, ab_intensity_v028.csv and WAV clips (2 items x 11 configurations, 8 s,
 * 48 kHz PCM16 + 3 level-matched SMART pair files: director->cinematic, director->dreamscape,
 * cinematic->dreamscape).
 *
 * Honest limits: signal measurements only. They quantify direction and magnitude (balance swing,
 * side share, residual differences, ITD telemetry); they are NOT a proof of perceived 3D, and no
 * human listening test, Pixel 6a or Android audio path is involved.
 */
class V028AbComparisonTest {
    private val sr = 48000
    private val block = 256
    private val tickBlocks = 12
    private val tickMs = 64L
    private val t0 = 1_000_000L
    private val docsDir = File(repoRoot(), "docs/measurements/v028")
    private val wavDir = File(docsDir, "wav")

    private enum class Cfg(val id: String, val kind: String, val style: AtmosphereStyle?, val modeId: ModeId?, val note: String) {
        ORIGINAL("original", "original", null, null, "reference sans traitement"),
        M3D("3d", "old_mode", null, ModeId.SPATIAL_3D, "SPATIAL_3D 0,60 + IMMERSIVE 0,65 + REVERB 0,10 + CROSSFEED 0,25"),
        M4D("4d", "old_mode", null, ModeId.MOTION_4D, "ORBIT_4D 1,0 (0,11 Hz, rayon 0,70) + HAAS 0,12 + LIMITER"),
        M8D("8d", "old_mode", null, ModeId.ORBIT_8D, "ORBIT_8D 1,0 (0,18 Hz, rayon 1,0) + REVERB 0,10 + CROSSFEED 0,15"),
        M16D("16d", "old_mode", null, ModeId.MULTILAYER_16D, "4 couches LAYER_16D 0,32/0,25/0,18/0,16 (0,07/0,13/0,21/0,31 Hz) + REVERB 0,08"),
        MATMOS360("atmos_360", "old_mode", null, ModeId.IMMERSIVE_360, "360° Immersive (Atmos-inspired), non certifié Dolby, aucun décodage Atmos : seul moteur « Atmos » existant ; couvre les entrées « Dolby Atmos » et « 360 » de la mission"),
        MREVERB("reverb_room", "old_mode", null, ModeId.REVERB, "REVERB 0,35 (room 0,72, damping 0,38, prédélai 18 ms)"),
        MBINAURAL("binaural", "old_mode", null, ModeId.BINAURAL, "BINAURAL 1,0 + REVERB 0,08 (autre mode spatial existant, ajouté comme 11e configuration distincte)"),
        DIRECTOR("director", "smart", AtmosphereStyle.DIRECTOR, null, "MusicSpatialStageV028 + directeur v0.28 (HRTF plein, side boost, orbite complete)"),
        CINEMATIC("cinematic", "smart", AtmosphereStyle.CINEMATIC, null, "MusicSpatialStageV028 + directeur v0.28 (HRTF plein, side boost, orbite complete)"),
        DREAMSCAPE("dreamscape", "smart", AtmosphereStyle.DREAMSCAPE, null, "MusicSpatialStageV028 + directeur v0.28 (HRTF plein, side boost, orbite complete)"),
    }

    private class Item(
        val name: String, val kind: String, val title: String, val l: FloatArray, val r: FloatArray,
        val shipWav: Boolean = false,
    )

    private class Run(
        val cfg: Cfg, val outL: FloatArray, val outR: FloatArray,
        val ticks: Int = 0, val activeTicks: Int = 0, val neutralTicks: Int = 0, val vetoTicks: Int = 0, val guardTicks: Int = 0,
        val maxOrbitReq: Float = 0f, val maxWideReq: Float = 0f, val maxAzBodyReq: Float = 0f, val maxAzHighReq: Float = 0f,
        val maxDistReq: Float = 0f, val maxElevReq: Float = 0f, val maxRevReq: Float = -60f, val maxBassReq: Float = 0f,
        val telOrbitMax: Float = 0f, val telWideMax: Float = 0f, val telAzBodyMax: Float = 0f, val telAzHighMax: Float = 0f,
        val telDryMin: Float = 1f, val telSideDbMax: Float = 0f, val telItdMaxUs: Double = 0.0, val telItdHighMaxUs: Double = 0.0,
        val telSideMax: Double = 0.0, val telCorrMin: Double = 1.0, val telDriftMaxAbs: Double = 0.0,
        val telRmsDeltaMaxAbs: Double = 0.0, val telBassDeltaMaxAbs: Double = 0.0, val telBodyDeltaMaxAbs: Double = 0.0,
        val telOutPeakMax: Double = 0.0, val telPeakTrimMin: Double = 1.0, val telNeutralBlocks: Long = 0L, val telTrimmedBlocks: Long = 0L,
        val usPerBlock: Double = 0.0,
        val tickT: DoubleArray = DoubleArray(0), val tickBal: DoubleArray = DoubleArray(0),
        val tickItd: DoubleArray = DoubleArray(0), val tickItdHi: DoubleArray = DoubleArray(0),
        val diag: String = "",
    )

    private class Metrics(
        val item: String, val kind: String, val cfg: Cfg, val n: Int, val from: Int, val to: Int,
        val srcRms: Double, val outRms: Double, val srcPeak: Double, val outPeak: Double, val srcTp: Double, val outTp: Double,
        val srcBal: Double, val outBal: Double, val srcSide: Double, val outSide: Double, val srcWidth: Double, val outWidth: Double,
        val srcCorr: Double, val outCorr: Double, val deltaRms: Double, val deltaBal: Double, val deltaWidth: Double,
        val deltaLow: Double, val deltaSub: Double, val deltaHigh: Double, val deltaVoice: Double, val deltaBody: Double, val deltaMid: Double,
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

    /** Side/mid energy ratio in dB. */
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

    /** Band-passed copy (2nd-order HP + 2nd-order LP). */
    private fun band(x: FloatArray, lo: Double, hi: Double): FloatArray = filt(filt(x, hp(lo)), lp(hi))

    private fun bandRmsMono(x: FloatArray, lo: Double, hi: Double, from: Int, to: Int): Double {
        val y = band(x, lo, hi)
        var s = 0.0
        for (i in from until to) s += y[i].toDouble() * y[i]
        return sqrt(s / (to - from).coerceAtLeast(1))
    }

    private fun bandRmsSrc(l: FloatArray, r: FloatArray, lo: Double, hi: Double, from: Int, to: Int): Double {
        val yl = band(l, lo, hi); val yr = band(r, lo, hi)
        return rms(yl, yr, from, to)
    }

    private fun midOf(l: FloatArray, r: FloatArray): FloatArray = FloatArray(l.size) { ((l[it] + r[it]) * 0.5f) }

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
            val srA = rms(al, ar, from, to); val srB = rms(bl, br, from, to)
            val s = if (srA > 1e-9) srB / srA else 1.0
            return bandResid(al, ar, from, to, s)
        }
        val low = residBand(20.0, 180.0); val mid = residBand(180.0, 1400.0); val high = residBand(1400.0, 9000.0)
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
        val lowIn = bandRmsSrc(l, r, 20.0, 180.0, a, b); val lowOut = bandRmsSrc(run.outL, run.outR, 20.0, 180.0, a, b)
        // Sub-bass core (20-100 Hz) with a steep 6th-order low-pass: no leak from the 150-180 Hz
        // crossover region, so delta_sub_db measures the bass path itself.
        fun subBand(x: FloatArray): FloatArray = filt(filt(filt(filt(x, hp(20.0)), lp(100.0)), lp(100.0)), lp(100.0))
        val subIn = rms(subBand(l), subBand(r), a, b); val subOut = rms(subBand(run.outL), subBand(run.outR), a, b)
        val hiIn = bandRmsSrc(l, r, 2500.0, 10000.0, a, b); val hiOut = bandRmsSrc(run.outL, run.outR, 2500.0, 10000.0, a, b)
        val voiceIn = bandRmsSrc(l, r, 300.0, 3400.0, a, b); val voiceOut = bandRmsSrc(run.outL, run.outR, 300.0, 3400.0, a, b)
        val bodyIn = bandRmsSrc(l, r, 180.0, 1400.0, a, b); val bodyOut = bandRmsSrc(run.outL, run.outR, 180.0, 1400.0, a, b)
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
            db(lowOut / lowIn), db(subOut / subIn), db(hiOut / hiIn), db(voiceOut / voiceIn), db(bodyOut / bodyIn), db(midOut / midIn),
            maxSampleJump(run.outL, run.outR), longestZeroRunMs(run.outL, run.outR), finite,
        )
    }

    private class MotionSeries(
        val t: DoubleArray, val bal: DoubleArray, val balHi: DoubleArray, val balBody: DoubleArray, val balLow: DoubleArray,
        val side: DoubleArray, val corr: DoubleArray, val fb: DoubleArray, val itd: DoubleArray, val itdHi: DoubleArray,
    )

    /** 0.25 s windows: full-band balance, high-band, body/voice band and low-band balances, plus telemetry. */
    private fun motionSeries(l: FloatArray, r: FloatArray, tickT: DoubleArray, tickBal: DoubleArray, tickItd: DoubleArray, tickItdHi: DoubleArray): MotionSeries {
        val hiL = band(l, 2500.0, 8000.0); val hiR = band(r, 2500.0, 8000.0)
        val bodyL = band(l, 180.0, 1400.0); val bodyR = band(r, 180.0, 1400.0)
        val lowL = band(l, 40.0, 180.0); val lowR = band(r, 40.0, 180.0)
        val w = sr / 4
        val count = l.size / w
        val t = DoubleArray(count); val bal = DoubleArray(count); val balHi = DoubleArray(count)
        val balBody = DoubleArray(count); val balLow = DoubleArray(count)
        val side = DoubleArray(count); val corr = DoubleArray(count)
        val fb = DoubleArray(count); val itd = DoubleArray(count); val itdHi = DoubleArray(count)
        for (k in 0 until count) {
            val a = k * w; val b = a + w
            t[k] = (a + b) * 0.5 / sr
            bal[k] = balanceDb(l, r, a, b); balHi[k] = balanceDb(hiL, hiR, a, b)
            balBody[k] = balanceDb(bodyL, bodyR, a, b); balLow[k] = balanceDb(lowL, lowR, a, b)
            side[k] = sideEnergyPct(l, r, a, b); corr[k] = correlation(l, r, a, b)
            var sfb = 0.0; var sit = 0.0; var sih = 0.0; var cn = 0
            for (q in tickT.indices) {
                val tt = tickT[q]
                if (tt >= a.toDouble() / sr && tt < b.toDouble() / sr) { sfb += tickBal[q]; sit += tickItd[q]; sih += tickItdHi[q]; cn++ }
            }
            if (cn > 0) { fb[k] = sfb / cn; itd[k] = sit / cn; itdHi[k] = sih / cn }
        }
        return MotionSeries(t, bal, balHi, balBody, balLow, side, corr, fb, itd, itdHi)
    }

    private fun windowIdx(t: DoubleArray, fromSec: Double, toSec: Double): Pair<Int, Int> {
        var i0 = 0; while (i0 < t.size && t[i0] < fromSec) i0++
        var i1 = t.size; while (i1 > i0 && t[i1 - 1] > toSec) i1--
        return Pair(i0, i1)
    }

    private fun p2p(a: DoubleArray, from: Int, to: Int): Double {
        if (to <= from) return 0.0
        var mn = 1e9; var mx = -1e9
        for (i in from until to) { if (a[i] < mn) mn = a[i]; if (a[i] > mx) mx = a[i] }
        return if (mx > -1e8) mx - mn else 0.0
    }

    private fun p2pWindow(a: DoubleArray, t: DoubleArray, fromSec: Double, toSec: Double): Double {
        val (i0, i1) = windowIdx(t, fromSec, toSec)
        return p2p(a, i0, i1)
    }

    /**
     * Slow-motion spectrum of [x] (4 Hz sampling) on [fromSec, toSec]: linear detrend, then sine fit
     * scan from 0.020 to 0.320 Hz (step 0.005 Hz). Returns (dominant frequency Hz, amplitude in dB
     * at [fEval] Hz). Content noise is not periodic, so a peak only shows up when the stage really
     * drives a slow movement.
     */
    private fun motionPeak(x: DoubleArray, t: DoubleArray, fromSec: Double, toSec: Double, fEval: Double = 0.085): Pair<Double, Double> {
        val (i0, i1) = windowIdx(t, fromSec, toSec)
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
        var f = 0.020
        while (f <= 0.3201) {
            val a = amp(f)
            if (a > bestA) { bestA = a; bestF = f }
            f += 0.005
        }
        val aEval = amp(fEval)
        return Pair(bestF, if (aEval > 1e-6) 20.0 * log10(aEval) else -120.0)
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
            require(channels == 2 && bits == 16 && sampleRate == 24000) { "unexpected WAV format ${file.name}: ch=$channels bits=$bits sr=$sampleRate (24 kHz corpus expected)" }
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

    private fun addNoise(
        l: FloatArray, r: FloatArray, startSec: Double, durSec: Double, amp: Double, decaySec: Double,
        pan: Float = 0f, seed: Long = 1L, hpPasses: Int = 1, attackSec: Double = 0.002, swellTo: Double = 1.0,
    ) {
        val i0 = max(0, (startSec * sr).toInt()); val i1 = min(l.size, ((startSec + durSec) * sr).toInt())
        if (i1 <= i0) return
        val gl = sqrt(0.5 - 0.5 * pan.toDouble()).toFloat(); val gr = sqrt(0.5 + 0.5 * pan.toDouble()).toFloat()
        var s = seed * 6364136223846793005L + 1442695040888963407L
        var p1 = 0f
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
        }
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

    /** 1. Pop with a centred lead voice (verse 2-9 s, chorus 9-15 s), 120 BPM, wide synths. */
    private fun synthPopVoice(): Item {
        val (l, r) = newBufs(18.0)
        val beat = 0.5
        for (b in 0 until 34) {
            val t = b * beat; val chorus = t >= 9.0 && t < 15.0
            val notes = if (chorus) doubleArrayOf(130.81, 164.81, 196.0, 261.63) else doubleArrayOf(146.83, 174.61, 220.0)
            for ((k, f) in notes.withIndex()) {
                val a = if (chorus) 0.052 else 0.040
                addTone(l, r, t, t + beat + 0.05, f, a, attackSec = 0.03, releaseSec = 0.12, harmonics = 3, hTilt = 1.4, pan = -0.62f, detuneRight = 0.004, phase0 = 0.7 * k)
                addTone(l, r, t, t + beat + 0.05, f, a, attackSec = 0.03, releaseSec = 0.12, harmonics = 3, hTilt = 1.4, pan = 0.62f, detuneRight = -0.004, phase0 = 0.7 * k + 2.1)
            }
        }
        for (b in 0 until 35) {
            val t = b * beat
            addTone(l, r, t, t + beat * 0.9, if (t >= 9.0 && t < 15.0) 65.41 * 1.5 else 73.42, 0.17, attackSec = 0.008, releaseSec = 0.06, harmonics = 2, hTilt = 1.6)
            addTone(l, r, t, t + 0.18, 58.0, 0.26, attackSec = 0.002, releaseSec = 0.02, decaySec = 0.06, harmonics = 1)
            addNoise(l, r, t + beat * 0.5, 0.05, 0.07, 0.012, pan = 0.5f, seed = 100L + b, hpPasses = 1)
            if (t >= 4.0) addNoise(l, r, t, 0.04, 0.055, 0.010, pan = -0.5f, seed = 300L + b, hpPasses = 1)
        }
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

    /** 2. Electro dance, 128 BPM, four-on-floor, wide stabs and pads. */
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
            if (s % 2 == 0) {
                val f = if (s % 8 < 4) 130.81 else 110.0
                addTone(l, r, t, t + 0.16, f, 0.08, attackSec = 0.004, releaseSec = 0.05, decaySec = 0.10, harmonics = 6, hTilt = 1.0, pan = -0.7f, phase0 = 0.5)
                addTone(l, r, t, t + 0.16, f * 1.2599, 0.08, attackSec = 0.004, releaseSec = 0.05, decaySec = 0.10, harmonics = 6, hTilt = 1.0, pan = 0.7f, detuneRight = 0.003, phase0 = 1.7)
            }
        }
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

    /** 3. Piano ballad + centred voice, strings swell. */
    private fun synthPianoBallad(): Item {
        val (l, r) = newBufs(18.0)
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
        for (k in 0 until 4) {
            val f = doubleArrayOf(146.83, 196.0, 246.94, 293.66)[k]
            addTone(l, r, 1.0, 17.5, f, 0.034, attackSec = 1.5, releaseSec = 1.5, harmonics = 4, hTilt = 1.3, pan = -0.65f, detuneRight = 0.004, phase0 = 0.8 * k,
                swellTo = 2.2, swellStartSec = 3.0, swellEndSec = 13.0)
            addTone(l, r, 1.0, 17.5, f, 0.034, attackSec = 1.5, releaseSec = 1.5, harmonics = 4, hTilt = 1.3, pan = 0.65f, detuneRight = -0.004, phase0 = 0.8 * k + 2.3,
                swellTo = 2.2, swellStartSec = 3.0, swellEndSec = 13.0)
        }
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

    /** 4. Rock: double-tracked guitars hard left/right, bass, drums, lead. */
    private fun synthRock(): Item {
        val (l, r) = newBufs(16.0)
        val beat = 0.42
        val steps = (16.0 / beat).toInt()
        val roots = doubleArrayOf(110.0, 110.0, 146.83, 130.81)
        for (s in 0 until steps) {
            val t = s * beat
            val loud = t >= 4.0 && t < 12.0
            val root = roots[(s / 8) % 4]
            addTone(l, r, t, t + beat * 0.95, root, if (loud) 0.105 else 0.075, attackSec = 0.004, releaseSec = 0.03, harmonics = 12, hTilt = 0.85, pan = -0.78f)
            addTone(l, r, t, t + beat * 0.95, root * 1.4983, if (loud) 0.060 else 0.045, attackSec = 0.004, releaseSec = 0.03, harmonics = 10, hTilt = 0.9, pan = -0.72f)
            addTone(l, r, t + 0.008, t + beat * 0.95, root * 1.003, if (loud) 0.115 else 0.085, attackSec = 0.004, releaseSec = 0.03, harmonics = 12, hTilt = 0.85, pan = 0.78f, phase0 = 1.9)
            addTone(l, r, t + 0.008, t + beat * 0.95, root * 1.4983 * 0.997, if (loud) 0.068 else 0.052, attackSec = 0.004, releaseSec = 0.03, harmonics = 10, hTilt = 0.9, pan = 0.72f, phase0 = 0.6)
            addTone(l, r, t, t + beat * 0.9, root / 2.0, 0.16, attackSec = 0.006, releaseSec = 0.04, harmonics = 3, hTilt = 1.5)
            addTone(l, r, t, t + 0.16, 52.0, 0.24, attackSec = 0.002, releaseSec = 0.02, decaySec = 0.055)
            if (s % 2 == 1) addNoise(l, r, t, 0.16, 0.11, 0.05, seed = 1200L + s, hpPasses = 0)
            addNoise(l, r, t, 0.05, 0.06, 0.014, pan = if (s % 2 == 0) 0.55f else -0.55f, seed = 1400L + s, hpPasses = 1)
            if (loud) addNoise(l, r, t + beat * 0.5, 0.25, 0.07, 0.09, seed = 1600L + s, hpPasses = 2)
        }
        for (b in 10 until 28) {
            val t = b * beat
            val f = doubleArrayOf(440.0, 523.25, 659.25, 587.33, 523.25, 440.0)[b % 6]
            addTone(l, r, t, t + beat * 0.9, f, 0.060, attackSec = 0.01, releaseSec = 0.05, harmonics = 5, hTilt = 1.1, vibratoHz = 5.5, vibratoDepth = 0.006, pan = 0.25f)
        }
        return finish("rock_guitars", "Rock : guitares doublées gauche/droite, basse, batterie, lead (synthèse)", l, r)
    }

    /** 5. Orchestra crescendo: strings, brass, timpani, cymbal swell. */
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
        addTone(l, r, 6.0, 14.5, 220.0, 0.080, attackSec = 0.4, releaseSec = 0.5, harmonics = 8, hTilt = 1.0, pan = -0.45f, swellTo = 2.2, swellStartSec = 2.0, swellEndSec = 7.5, phase0 = 0.2)
        addTone(l, r, 6.0, 14.5, 220.0, 0.070, attackSec = 0.4, releaseSec = 0.5, harmonics = 8, hTilt = 1.0, pan = 0.5f, swellTo = 2.2, swellStartSec = 2.0, swellEndSec = 7.5, phase0 = 1.6)
        addTone(l, r, 6.5, 14.5, 293.66, 0.075, attackSec = 0.4, releaseSec = 0.5, harmonics = 8, hTilt = 1.0, pan = 0.45f, swellTo = 2.2, swellStartSec = 2.0, swellEndSec = 7.5, phase0 = 0.9)
        addTone(l, r, 6.5, 14.5, 293.66, 0.065, attackSec = 0.4, releaseSec = 0.5, harmonics = 8, hTilt = 1.0, pan = -0.5f, swellTo = 2.2, swellStartSec = 2.0, swellEndSec = 7.5, phase0 = 2.4)
        addTone(l, r, 10.0, 14.5, 440.0, 0.055, attackSec = 0.3, releaseSec = 0.4, harmonics = 7, hTilt = 1.0, pan = 0.3f, swellTo = 2.0, swellStartSec = 1.0, swellEndSec = 4.0, phase0 = 1.1)
        for ((k, t) in doubleArrayOf(2.0, 6.0, 8.0, 10.0, 12.0, 13.0, 13.75, 14.5).withIndex()) {
            addTone(l, r, t, t + 0.9, if (k % 2 == 0) 49.0 else 58.27, 0.20 + 0.02 * k, attackSec = 0.003, releaseSec = 0.3, decaySec = 0.35, harmonics = 2, hTilt = 1.8, pan = -0.1f)
        }
        addNoise(l, r, 11.0, 3.6, 0.10, 6.0, pan = 0.0f, seed = 2001, hpPasses = 2, attackSec = 0.5, swellTo = 3.0)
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


    // ================================================================== v0.28 48 kHz synthetic profiles

    private fun upsample2(x: FloatArray): FloatArray {
        val n = x.size
        val out = FloatArray(n * 2)
        for (i in 0 until n) {
            val cur = x[i]; val nxt = if (i + 1 < n) x[i + 1] else cur
            out[2 * i] = cur; out[2 * i + 1] = (cur + nxt) * 0.5f
        }
        return out
    }

    /** Sung-like vowel phrases: harmonic stack with vibrato, formant-weighted, centred. */
    private fun voicePhraseV28(l: FloatArray, r: FloatArray, t0v: Double, t1v: Double, f0: Double, amp: Double, pan: Float = 0f) {
        addTone(l, r, t0v, t1v, f0, amp, attackSec = 0.12, releaseSec = 0.22, pan = pan, harmonics = 9, hTilt = 1.05,
            vibratoHz = 5.3, vibratoDepth = 0.012, phase0 = 0.3)
        addTone(l, r, t0v, t1v, f0 * 2, amp * 0.45, attackSec = 0.14, releaseSec = 0.25, pan = pan, harmonics = 4, hTilt = 1.6,
            vibratoHz = 5.3, vibratoDepth = 0.010, phase0 = 1.1)
        addTone(l, r, t0v, t1v, f0 * 3, amp * 0.22, attackSec = 0.16, releaseSec = 0.25, pan = pan, harmonics = 2, hTilt = 1.8,
            vibratoHz = 5.3, vibratoDepth = 0.009, phase0 = 2.0)
    }

    /** 1. Voice alone (voice profile): phrase 0.6-3.4 s, 3.8-6.4 s, 6.9-9.6 s. */
    private fun synthVoiceSolo(): Item {
        val (l, r) = newBufs(10.0)
        voicePhraseV28(l, r, 0.6, 3.4, 196.0, 0.40)
        voicePhraseV28(l, r, 3.8, 6.4, 233.1, 0.42)
        voicePhraseV28(l, r, 6.9, 9.6, 174.6, 0.44)
        addNoise(l, r, 0.6, 9.0, 0.012, 60.0, pan = 0f, seed = 11L, hpPasses = 1, attackSec = 0.15)
        return finish("voice_solo", "Voix seule (profil voix) : phrases chantées centrées, 48 kHz", l, r)
    }

    /** 2. Voice + accompaniment: centred lead voice over bass, drums and a wide pad. */
    private fun synthVoiceBand(): Item {
        val (l, r) = newBufs(10.0)
        val beat = 0.5
        for (b in 0 until 19) {
            val tb = b * beat
            addTone(l, r, tb, tb + 0.35, if (b % 4 == 2) 110.0 else 82.4, 0.26, attackSec = 0.004, releaseSec = 0.08, decaySec = 0.18, harmonics = 3, hTilt = 1.6, pan = 0f)
            addNoise(l, r, tb, 0.06, 0.08, 0.02, pan = 0.15f, seed = 30L + b, hpPasses = 2, attackSec = 0.001)
            addNoise(l, r, tb + 0.25, 0.05, 0.05, 0.018, pan = -0.25f, seed = 60L + b, hpPasses = 3, attackSec = 0.001)
            if (b % 2 == 0) addNoise(l, r, tb, 0.14, 0.14, 0.045, pan = 0f, seed = 90L + b, hpPasses = 1, attackSec = 0.001)
            for ((k, f) in doubleArrayOf(196.0, 246.94, 293.66).withIndex()) {
                addTone(l, r, tb, tb + beat + 0.05, f, 0.040, attackSec = 0.04, releaseSec = 0.15, harmonics = 3, hTilt = 1.5, pan = -0.70f, detuneRight = 0.004, phase0 = 0.6 * k)
                addTone(l, r, tb, tb + beat + 0.05, f, 0.040, attackSec = 0.04, releaseSec = 0.15, harmonics = 3, hTilt = 1.5, pan = 0.70f, detuneRight = -0.004, phase0 = 0.6 * k + 1.9)
            }
        }
        voicePhraseV28(l, r, 0.8, 4.6, 246.94, 0.34)
        voicePhraseV28(l, r, 5.2, 9.4, 293.66, 0.38)
        return finish("voice_band", "Voix + accompagnement (voix dominante au centre, basse/batterie/pad large), 48 kHz", l, r, ship = true)
    }

    /** 3. Piano solo: arpeggios + chords, slight stereo detune. */
    private fun synthPianoSolo(): Item {
        val (l, r) = newBufs(10.0)
        val step = 0.625
        val chords = arrayOf(doubleArrayOf(261.63, 329.63, 392.0, 523.25), doubleArrayOf(220.0, 261.63, 329.63, 440.0), doubleArrayOf(174.61, 220.0, 261.63, 349.23), doubleArrayOf(196.0, 246.94, 293.66, 392.0))
        for (i in 0 until 15) {
            val tc = i * step; val ch = chords[i % chords.size]
            for ((k, f) in ch.withIndex()) {
                val t = tc + k * 0.11
                addTone(l, r, t, t + 2.0, f, 0.20 - 0.02 * k, attackSec = 0.004, releaseSec = 0.3, decaySec = 0.9, pan = -0.18f + 0.12f * k, harmonics = 7, hTilt = 1.25, phase0 = 0.2 * k)
            }
        }
        return finish("piano_solo", "Piano seul : arpèges et accords, léger étalement stéréo, 48 kHz", l, r)
    }

    /** 4. Guitar solo: plucked strings, strummed chords. */
    private fun synthGuitarSolo(): Item {
        val (l, r) = newBufs(10.0)
        val chords = arrayOf(doubleArrayOf(196.0, 246.94, 293.66, 392.0, 493.88), doubleArrayOf(146.83, 196.0, 246.94, 293.66, 369.99), doubleArrayOf(164.81, 220.0, 261.63, 329.63, 392.0))
        for (i in 0 until 20) {
            val tc = i * 0.48; val ch = chords[(i / 4) % chords.size]
            for ((k, f) in ch.withIndex()) {
                val t = tc + k * 0.018
                addTone(l, r, t, t + 1.2, f, 0.17, attackSec = 0.003, releaseSec = 0.15, decaySec = 0.34, pan = -0.22f + 0.11f * k, harmonics = 10, hTilt = 1.1, phase0 = 0.5 * k + i)
            }
        }
        addNoise(l, r, 0.0, 9.8, 0.006, 40.0, pan = 0f, seed = 7L, hpPasses = 2, attackSec = 0.1)
        return finish("guitar_solo", "Guitare seule : accords plaqués et arpèges, 48 kHz", l, r)
    }

    /** 5. Strings ensemble: sustained vibrato chords with slow swells. */
    private fun synthStrings(): Item {
        val (l, r) = newBufs(10.0)
        val sets = arrayOf(doubleArrayOf(146.83, 220.0, 293.66, 369.99), doubleArrayOf(164.81, 246.94, 329.63, 415.3), doubleArrayOf(130.81, 196.0, 261.63, 329.63))
        for ((si, tc) in doubleArrayOf(0.2, 3.4, 6.6).withIndex()) {
            val ch = sets[si % sets.size]
            for ((k, f) in ch.withIndex()) {
                for (d in 0..2) {
                    addTone(l, r, tc, tc + 3.1, f * (1.0 + 0.0025 * (d - 1)), 0.085, attackSec = 0.45, releaseSec = 0.5, pan = -0.5f + 0.25f * k + 0.06f * d,
                        harmonics = 6, hTilt = 1.7, vibratoHz = 4.6 + 0.3 * d, vibratoDepth = 0.007, swellTo = 1.5, swellStartSec = 0.4, swellEndSec = 2.4, phase0 = 0.4 * k + d)
                }
            }
        }
        return finish("strings_ensemble", "Cordes : accords tenus, vibrato, soufflets progressifs, 48 kHz", l, r)
    }

    /** 6. Drums / percussion: kick, snare, hats, toms, 120 BPM. */
    private fun synthDrums(): Item {
        val (l, r) = newBufs(10.0)
        for (b in 0 until 19) {
            val tb = b * 0.5
            addTone(l, r, tb, tb + 0.16, 52.0, 0.60, attackSec = 0.002, releaseSec = 0.05, decaySec = 0.075, harmonics = 2, hTilt = 1.5, pan = 0f, vibratoHz = 0.0)
            if (b % 2 == 1) {
                addNoise(l, r, tb, 0.18, 0.34, 0.05, pan = 0.05f, seed = 200L + b, hpPasses = 1, attackSec = 0.001)
                addTone(l, r, tb, tb + 0.10, 190.0, 0.16, attackSec = 0.002, releaseSec = 0.04, decaySec = 0.05, harmonics = 2, hTilt = 1.4, pan = 0.05f)
            }
            addNoise(l, r, tb + 0.25, 0.045, 0.10, 0.012, pan = -0.3f, seed = 300L + b, hpPasses = 4, attackSec = 0.001)
            addNoise(l, r, tb, 0.035, 0.06, 0.010, pan = 0.3f, seed = 400L + b, hpPasses = 4, attackSec = 0.001)
            if (b % 8 == 7) addTone(l, r, tb + 0.25, tb + 0.7, 98.0, 0.26, attackSec = 0.003, releaseSec = 0.1, decaySec = 0.16, harmonics = 3, hTilt = 1.3, pan = -0.45f)
            if (b % 8 == 3) addTone(l, r, tb + 0.5, tb + 0.95, 130.8, 0.24, attackSec = 0.003, releaseSec = 0.1, decaySec = 0.16, harmonics = 3, hTilt = 1.3, pan = 0.45f)
        }
        return finish("drums_perc", "Batterie / percussions : kick, caisse claire, charleston, toms, 120 BPM, 48 kHz", l, r)
    }

    /** 7. Orchestral crescendo: centred strings/brass building to a loud climax with timpani and cymbal. */
    private fun synthOrchestraV28(): Item {
        val (l, r) = newBufs(10.0)
        val ch1 = doubleArrayOf(130.81, 164.81, 196.0, 261.63, 329.63)
        val ch2 = doubleArrayOf(146.83, 174.61, 220.0, 293.66, 349.23)
        for ((k, f) in ch1.withIndex()) {
            addTone(l, r, 0.1, 5.2, f, 0.075, attackSec = 1.2, releaseSec = 0.3, pan = -0.10f + 0.05f * k, harmonics = 7, hTilt = 1.35, vibratoHz = 5.0, vibratoDepth = 0.006, swellTo = 2.4, swellStartSec = 0.8, swellEndSec = 4.8, phase0 = 0.3 * k)
        }
        for ((k, f) in ch2.withIndex()) {
            addTone(l, r, 5.0, 10.0, f * 1.0, 0.10, attackSec = 0.25, releaseSec = 0.5, pan = -0.08f + 0.04f * k, harmonics = 7, hTilt = 1.3, vibratoHz = 5.2, vibratoDepth = 0.006, swellTo = 0.75, swellStartSec = 1.5, swellEndSec = 3.5, phase0 = 0.5 * k)
        }
        for (b in 0 until 9) {
            val tb = 5.0 + b * 0.5
            addTone(l, r, tb, tb + 0.5, 65.41, 0.42, attackSec = 0.004, releaseSec = 0.1, decaySec = 0.2, harmonics = 2, hTilt = 1.5, pan = 0f)
            addTone(l, r, tb, tb + 0.45, if (b % 2 == 0) 261.63 else 329.63, 0.16, attackSec = 0.03, releaseSec = 0.12, harmonics = 5, hTilt = 1.3, pan = 0.12f)
        }
        addNoise(l, r, 4.6, 5.2, 0.10, 30.0, pan = 0f, seed = 9L, hpPasses = 2, attackSec = 1.2, swellTo = 2.0)
        return finish("orchestra_crescendo", "Orchestre : crescendo centré vers un climax fort (timpani, cymbales), 48 kHz", l, r)
    }

    /** 8. Electronic dance: four-on-the-floor, offbeat hats, bass, wide supersaw chords, arp. */
    private fun synthElectroDanceV28(): Item {
        val (l, r) = newBufs(10.0)
        val chords = arrayOf(doubleArrayOf(110.0, 164.81, 220.0, 261.63), doubleArrayOf(98.0, 146.83, 196.0, 246.94), doubleArrayOf(123.47, 185.0, 246.94, 293.66))
        for (b in 0 until 19) {
            val tb = b * 0.5
            val ch = chords[(b / 4) % chords.size]
            addTone(l, r, tb, tb + 0.24, 48.0, 0.50, attackSec = 0.002, releaseSec = 0.04, decaySec = 0.12, harmonics = 3, hTilt = 1.5, pan = 0f)
            addTone(l, r, tb, tb + 0.45, ch[0], 0.20, attackSec = 0.004, releaseSec = 0.04, harmonics = 6, hTilt = 1.2, pan = 0f)
            addNoise(l, r, tb + 0.25, 0.06, 0.13, 0.02, pan = 0.2f, seed = 500L + b, hpPasses = 4, attackSec = 0.001)
            addNoise(l, r, tb, 0.03, 0.06, 0.01, pan = -0.2f, seed = 550L + b, hpPasses = 4, attackSec = 0.001)
            for ((k, f) in ch.withIndex()) {
                addTone(l, r, tb, tb + 0.5, f, 0.045, attackSec = 0.02, releaseSec = 0.12, pan = -0.75f, detuneRight = 0.005, harmonics = 5, hTilt = 1.3, phase0 = 0.5 * k)
                addTone(l, r, tb, tb + 0.5, f, 0.045, attackSec = 0.02, releaseSec = 0.12, pan = 0.75f, detuneRight = -0.005, harmonics = 5, hTilt = 1.3, phase0 = 0.5 * k + 2.2)
            }
            for (q in 0 until 4) {
                val tq = tb + q * 0.125
                addTone(l, r, tq, tq + 0.11, ch[(b + q) % ch.size] * 4.0, 0.055, attackSec = 0.005, releaseSec = 0.03, decaySec = 0.08, harmonics = 3, hTilt = 1.4, pan = if (q % 2 == 0) -0.45f else 0.45f)
            }
        }
        return finish("electro_dance", "Électro dansante : kick quatre temps, basse, supersaw large, arpège, 48 kHz", l, r, ship = true)
    }

    /** 9. Wide mix: genuinely wide material (independent left/right notes, detuned pads, stereo noise). */
    private fun synthWideMix(): Item {
        val (l, r) = newBufs(10.0)
        val lf = doubleArrayOf(261.63, 329.63, 392.0, 523.25, 659.25)
        val rf = doubleArrayOf(277.18, 349.23, 415.3, 554.37, 698.46)
        for ((k, f) in lf.withIndex()) {
            addTone(l, r, 0.1, 9.9, f, 0.095, attackSec = 0.5, releaseSec = 0.6, pan = -1.0f, harmonics = 4, hTilt = 1.5, phase0 = 0.4 * k)
            addTone(l, r, 0.1, 9.9, f * 0.5, 0.06, attackSec = 0.5, releaseSec = 0.6, pan = -1.0f, harmonics = 3, hTilt = 1.6, phase0 = 1.3 * k)
        }
        for ((k, f) in rf.withIndex()) {
            addTone(l, r, 0.1, 9.9, f, 0.095, attackSec = 0.5, releaseSec = 0.6, pan = 1.0f, harmonics = 4, hTilt = 1.5, phase0 = 0.9 * k)
            addTone(l, r, 0.1, 9.9, f * 0.5, 0.06, attackSec = 0.5, releaseSec = 0.6, pan = 1.0f, harmonics = 3, hTilt = 1.6, phase0 = 0.2 * k)
        }
        for (i in 0 until 36) {
            val tt = 0.2 + i * 0.27
            val left = i % 2 == 0
            val f = (if (left) lf else rf)[(i / 2) % 5] * 2.0
            addTone(l, r, tt, tt + 0.3, f, 0.13, attackSec = 0.005, releaseSec = 0.08, decaySec = 0.12, harmonics = 3, hTilt = 1.4, pan = if (left) -0.95f else 0.95f)
        }
        addNoise(l, r, 0.0, 9.9, 0.16, 40.0, pan = -0.85f, seed = 41L, hpPasses = 1, attackSec = 0.2)
        addNoise(l, r, 0.0, 9.9, 0.16, 40.0, pan = 0.85f, seed = 43L, hpPasses = 1, attackSec = 0.2)
        addTone(l, r, 0.0, 9.9, 82.4, 0.16, attackSec = 0.2, releaseSec = 0.3, harmonics = 2, hTilt = 1.6, pan = 0f)
        return finish("wide_mix", "Mix déjà très large : notes gauche/droite indépendantes, pads désaccordés, bruit stéréo, 48 kHz", l, r)
    }

    /** 10. Centred mix: strictly identical L/R channels (mono band). */
    private fun synthCenteredMix(): Item {
        val (l, r) = newBufs(10.0)
        val c = doubleArrayOf(164.81, 220.0, 261.63, 329.63)
        for ((k, f) in c.withIndex()) {
            addTone(l, r, 0.1, 9.9, f, 0.11, attackSec = 0.3, releaseSec = 0.4, harmonics = 4, hTilt = 1.4, vibratoHz = 5.0, vibratoDepth = 0.005, phase0 = 0.4 * k)
        }
        for (b in 0 until 19) {
            val tb = b * 0.5
            addTone(l, r, tb, tb + 0.3, 55.0, 0.34, attackSec = 0.004, releaseSec = 0.06, decaySec = 0.15, harmonics = 3, hTilt = 1.5)
            addTone(l, r, tb, tb + 0.4, 220.0 * (1.0 + 0.25 * (b % 3)), 0.14, attackSec = 0.02, releaseSec = 0.1, harmonics = 4, hTilt = 1.3, decaySec = 0.25)
            addNoise(l, r, tb + 0.25, 0.05, 0.06, 0.02, pan = 0f, seed = 700L + b, hpPasses = 2, attackSec = 0.001)
        }
        return finish("centered_mix", "Mix centré : canaux gauche/droit identiques (groupe mono), 48 kHz", l, r)
    }

    /** 11. Heavy bass: loud sub-bass and kick under a quieter mid synth. */
    private fun synthHeavyBass(): Item {
        val (l, r) = newBufs(10.0)
        for (b in 0 until 19) {
            val tb = b * 0.5
            val f = if (b % 4 == 3) 55.0 else 45.0
            addTone(l, r, tb, tb + 0.42, f, 0.72, attackSec = 0.006, releaseSec = 0.06, decaySec = 0.30, harmonics = 2, hTilt = 2.0, pan = 0f)
            addTone(l, r, tb, tb + 0.12, 90.0, 0.30, attackSec = 0.002, releaseSec = 0.04, decaySec = 0.06, harmonics = 3, hTilt = 1.5, pan = 0f)
            addTone(l, r, tb, tb + 0.45, 174.61, 0.055, attackSec = 0.02, releaseSec = 0.08, harmonics = 5, hTilt = 1.3, pan = -0.5f)
            addTone(l, r, tb, tb + 0.45, 220.0, 0.055, attackSec = 0.02, releaseSec = 0.08, harmonics = 5, hTilt = 1.3, pan = 0.5f)
        }
        addNoise(l, r, 0.0, 9.9, 0.035, 40.0, pan = 0f, seed = 77L, hpPasses = 3, attackSec = 0.2)
        return finish("heavy_bass", "Basses lourdes : sub 45-55 Hz et kick dominants sous un synthé mid discret, 48 kHz", l, r)
    }

    /** 12. Dynamic transitions: quiet 0-3.5 s, build 3.5-5.5 s, loud drop 5.5-8 s, break 8-10 s. */
    private fun synthDynamicTransitions(): Item {
        val (l, r) = newBufs(10.0)
        // quiet intro
        for ((k, f) in doubleArrayOf(220.0, 329.63, 440.0).withIndex()) {
            addTone(l, r, 0.1, 3.5, f, 0.045, attackSec = 0.4, releaseSec = 0.3, pan = -0.4f + 0.4f * k, harmonics = 3, hTilt = 1.5, phase0 = 0.4 * k)
        }
        // build 3.5 - 5.5 s
        addNoise(l, r, 3.5, 2.0, 0.10, 30.0, pan = 0f, seed = 13L, hpPasses = 2, attackSec = 1.8, swellTo = 5.0)
        for (k in 0 until 8) {
            val tb = 3.5 + k * 0.25
            addTone(l, r, tb, tb + 0.25, 98.0, 0.10 + 0.03 * k, attackSec = 0.01, releaseSec = 0.06, harmonics = 3, hTilt = 1.4, pan = 0f)
        }
        // drop 5.5 - 8.0 s
        for (b in 0 until 5) {
            val tb = 5.5 + b * 0.5
            addTone(l, r, tb, tb + 0.22, 49.0, 0.52, attackSec = 0.002, releaseSec = 0.04, decaySec = 0.11, harmonics = 3, hTilt = 1.5, pan = 0f)
            addNoise(l, r, tb, 0.12, 0.20, 0.04, pan = 0f, seed = 800L + b, hpPasses = 1, attackSec = 0.001)
            addNoise(l, r, tb + 0.25, 0.05, 0.11, 0.018, pan = 0.25f, seed = 820L + b, hpPasses = 3, attackSec = 0.001)
            for ((k, f) in doubleArrayOf(146.83, 220.0, 293.66, 369.99).withIndex()) {
                addTone(l, r, tb, tb + 0.5, f, 0.075, attackSec = 0.01, releaseSec = 0.1, pan = -0.7f, detuneRight = 0.005, harmonics = 5, hTilt = 1.3, phase0 = 0.4 * k)
                addTone(l, r, tb, tb + 0.5, f, 0.075, attackSec = 0.01, releaseSec = 0.1, pan = 0.7f, detuneRight = -0.005, harmonics = 5, hTilt = 1.3, phase0 = 0.4 * k + 2.0)
            }
        }
        // break 8.0 - 10.0 s
        addTone(l, r, 8.0, 9.9, 164.81, 0.07, attackSec = 0.2, releaseSec = 0.3, harmonics = 4, hTilt = 1.6, pan = 0.3f, vibratoHz = 5.0, vibratoDepth = 0.006)
        addTone(l, r, 8.0, 9.9, 246.94, 0.05, attackSec = 0.25, releaseSec = 0.3, harmonics = 3, hTilt = 1.6, pan = -0.3f)
        return finish("dynamic_transitions", "Transitions dynamiques : intro calme, montée, drop fort, break, 48 kHz", l, r)
    }

    private fun synthItems(): List<Item> = listOf(
        synthVoiceSolo(), synthVoiceBand(), synthPianoSolo(), synthGuitarSolo(), synthStrings(), synthDrums(),
        synthOrchestraV28(), synthElectroDanceV28(), synthWideMix(), synthCenteredMix(), synthHeavyBass(), synthDynamicTransitions(),
    )


    private fun realItems(): List<Item> {
        val manifest = resource("v021/manifest.json").readText()
        val out = ArrayList<Item>()
        for (m in Regex("\\{[^{}]*\\}").findAll(manifest)) {
            val obj = m.value
            val file = Regex("\"file\"\\s*:\\s*\"([^\"]+)\"").find(obj)?.groupValues?.get(1) ?: continue
            val profile = Regex("\"profile\"\\s*:\\s*\"([^\"]+)\"").find(obj)?.groupValues?.get(1) ?: ""
            val title = Regex("\"title\"\\s*:\\s*\"([^\"]+)\"").find(obj)?.groupValues?.get(1) ?: ""
            val wav = resource(file)
            val (l0, r0) = readWav24kStereo(wav)
            val l = upsample2(l0); val r = upsample2(r0)
            val name = wav.nameWithoutExtension
            out += Item(name, "real_excerpt", "$title ($profile) — extrait libre 24 kHz suréchantillonné 2x à 48 kHz", l, r, shipWav = false)
        }
        return out
    }

    // ================================================================== simulation

    private fun simulateOld(item: Item, cfg: Cfg, intensity: Float = 1f): Run {
        val l = item.l; val r = item.r
        val engine = EngineCore(sr)
        engine.setParams(Modes.paramsFor(cfg.modeId!!, intensity))
        val blocks = l.size / block
        val outL = FloatArray(blocks * block); val outR = FloatArray(blocks * block)
        val iL = FloatArray(block); val iR = FloatArray(block); val oL = FloatArray(block); val oR = FloatArray(block)
        var renderNanos = 0L
        for (b in 0 until blocks) {
            val pos = b * block
            System.arraycopy(l, pos, iL, 0, block); System.arraycopy(r, pos, iR, 0, block)
            val t0n = System.nanoTime()
            engine.render(iL, iR, oL, oR, block)
            renderNanos += System.nanoTime() - t0n
            System.arraycopy(oL, 0, outL, pos, block); System.arraycopy(oR, 0, outR, pos, block)
        }
        return Run(cfg, outL, outR, usPerBlock = renderNanos / 1000.0 / blocks)
    }

    private fun simulateSmart(item: Item, cfg: Cfg): Run {
        val style = cfg.style!!
        val l = item.l; val r = item.r
        val smart = SmartEngine(sr, enableSpatialV028 = true)
        smart.updateConfig(smart.config.copy(aiEnabled = false, atmosphereEnabled = true, atmosphereStyle = style))
        val engine = EngineCore(sr)
        engine.setParams(EngineParams(layers = emptyList(), bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
        val blocks = l.size / block
        val outL = FloatArray(blocks * block); val outR = FloatArray(blocks * block)
        val iL = FloatArray(block); val iR = FloatArray(block); val oL = FloatArray(block); val oR = FloatArray(block)
        var ticks = 0; var activeT = 0; var neutralT = 0; var vetoT = 0; var guardT = 0
        var maxOrb = 0f; var maxWide = 0f; var maxAzB = 0f; var maxAzH = 0f; var maxDist = 0f; var maxElev = 0f; var maxRev = -60f; var maxBass = 0f
        var tOrb = 0f; var tWide = 0f; var tAzB = 0f; var tAzH = 0f; var tDryMin = 1f; var tSideDbMax = 0f
        var tItd = 0.0; var tItdHi = 0.0; var tSideMax = 0.0; var tCorrMin = 1.0; var tDrift = 0.0
        var tRms = 0.0; var tBass = 0.0; var tBody = 0.0; var tOutPeak = 0.0; var tTrimMin = 1.0
        var tNeutral = 0L; var tTrimmed = 0L
        var renderNanos = 0L
        var nextTick = t0
        val tkT = ArrayList<Double>(); val tkBal = ArrayList<Double>(); val tkItd = ArrayList<Double>(); val tkItdHi = ArrayList<Double>()
        val reasonCount = HashMap<String, Int>()
        for (b in 0 until blocks) {
            val tNow = t0 + b.toLong() * block * 1_000_000L / sr
            val pos = b * block
            if (tNow >= nextTick) {
                ticks++
                smart.tick(nextTick)
                val d = smart.spatialDirectiveV028
                engine.setMusicSpatialV028(d)
                val tel = engine.musicSpatialTelemetryV028()
                smart.spatialTelemetryV028 = tel
                if (d.active && !d.neutral) {
                    activeT++
                    if (d.orbitMix > maxOrb) maxOrb = d.orbitMix
                    if (d.wideMix > maxWide) maxWide = d.wideMix
                    if (abs(d.azimuth) > maxAzB) maxAzB = abs(d.azimuth)
                    if (abs(d.azimuthHigh) > maxAzH) maxAzH = abs(d.azimuthHigh)
                    if (d.distance > maxDist) maxDist = d.distance
                    if (abs(d.elevation) > maxElev) maxElev = abs(d.elevation)
                    if (d.reverbDb > maxRev) maxRev = d.reverbDb
                    if (d.bassTrimDb > maxBass) maxBass = d.bassTrimDb
                    if (d.guardianFlags != 0) guardT++
                    if (tel.appliedOrbitMix > tOrb) tOrb = tel.appliedOrbitMix
                    if (tel.appliedWideMix > tWide) tWide = tel.appliedWideMix
                    if (abs(tel.appliedAzimuth) > tAzB) tAzB = abs(tel.appliedAzimuth)
                    if (abs(tel.appliedAzimuthHigh) > tAzH) tAzH = abs(tel.appliedAzimuthHigh)
                    if (tel.appliedDryGain < tDryMin) tDryMin = tel.appliedDryGain
                    if (tel.appliedSideBoostDb > tSideDbMax) tSideDbMax = tel.appliedSideBoostDb
                    tItd = max(tItd, abs(tel.itdUs.toDouble())); tItdHi = max(tItdHi, abs(tel.itdHighUs.toDouble()))
                    tSideMax = max(tSideMax, tel.sidePct.toDouble()); tCorrMin = min(tCorrMin, tel.correlation.toDouble())
                    tDrift = max(tDrift, abs(tel.driftDb.toDouble()))
                    tRms = max(tRms, abs(tel.rmsDeltaDb.toDouble())); tBass = max(tBass, abs(tel.bassBandDeltaDb.toDouble()))
                    tBody = max(tBody, abs(tel.bodyDeltaDb.toDouble()))
                    tOutPeak = max(tOutPeak, tel.outPeak.toDouble()); tTrimMin = min(tTrimMin, tel.peakTrim.toDouble())
                    tNeutral = max(tNeutral, tel.neutralBlocks); tTrimmed = max(tTrimmed, tel.trimmedBlocks)
                    tkT.add((nextTick - t0) / 1_000_000.0); tkBal.add(tel.balanceDb.toDouble())
                    tkItd.add(tel.itdUs.toDouble()); tkItdHi.add(tel.itdHighUs.toDouble())
                }
                if (d.neutral) neutralT++
                if (d.guardianVeto || d.guardianFlags != 0) {
                    if (d.guardianVeto) vetoT++
                    val rr = smart.spatialSystem28.director.guardian.lastReport.reason
                    reasonCount[rr] = (reasonCount[rr] ?: 0) + 1
                }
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
        return Run(
            cfg, outL, outR, ticks, activeT, neutralT, vetoT, guardT,
            maxOrb, maxWide, maxAzB, maxAzH, maxDist, maxElev, maxRev, maxBass,
            tOrb, tWide, tAzB, tAzH, tDryMin, tSideDbMax, tItd, tItdHi, tSideMax, tCorrMin, tDrift, tRms, tBass, tBody,
            tOutPeak, tTrimMin, tNeutral, tTrimmed, renderNanos / 1000.0 / blocks,
            tkT.toDoubleArray(), tkBal.toDoubleArray(), tkItd.toDoubleArray(), tkItdHi.toDoubleArray(),
            reasonCount.entries.sortedByDescending { it.value }.take(3).joinToString(" || ") { "${it.value}x ${it.key}" },
        )
    }

    private fun simulate(item: Item, cfg: Cfg): Run {
        if (cfg == Cfg.ORIGINAL) {
            val n = (min(item.l.size, item.r.size) / block) * block
            return Run(cfg, item.l.copyOf(n), item.r.copyOf(n))
        }
        return if (cfg.kind == "smart") simulateSmart(item, cfg) else simulateOld(item, cfg)
    }

    // ================================================================== CSV helpers

    private fun f(v: Double, d: Int = 2): String = String.format(Locale.ROOT, "%.${d}f", v)
    private fun f(v: Float, d: Int = 2): String = String.format(Locale.ROOT, "%.${d}f", v.toDouble())
    private fun q(s: String): String = "\"" + s.replace("\"", "'") + "\""

    private class Row(
        val item: String, val kind: String, val cfg: Cfg, val m: Metrics,
        val swing: Double, val swingHi: Double, val swingBody: Double, val swingLow: Double, val usPerBlock: Double,
        var csv: String = "",
    )

    private fun rowCsv(r: Row, run: Run): String {
        val m = r.m; val tickDiv = max(1, run.ticks)
        return listOf(
            q(m.cfg.id), m.cfg.kind, m.cfg.modeId?.name ?: "", q(run.cfg.note),
            f(m.from.toDouble() / sr, 1), f(m.to.toDouble() / sr, 1),
            f(db(m.srcRms)), f(db(m.outRms)), f(m.deltaRms), f(db(m.srcPeak)), f(db(m.outPeak)), f(m.srcTp), f(m.outTp),
            f(m.srcBal), f(m.outBal), f(m.deltaBal), f(m.srcSide), f(m.outSide), f(m.outSide - m.srcSide),
            f(m.srcWidth), f(m.outWidth), f(m.deltaWidth), f(m.srcCorr, 4), f(m.outCorr, 4),
            f(m.deltaLow), f(m.deltaSub), f(m.deltaHigh), f(m.deltaVoice), f(m.deltaBody), f(m.deltaMid),
            f(r.swing), f(r.swingHi), f(r.swingBody), f(r.swingLow),
            f(m.maxJump, 3), f(m.zeroRunMs, 1), m.finite,
            run.ticks, f(100.0 * run.activeTicks / tickDiv, 1), f(100.0 * run.neutralTicks / tickDiv, 1),
            f(100.0 * run.vetoTicks / tickDiv, 1), run.guardTicks,
            f(run.maxOrbitReq, 3), f(run.maxWideReq, 3), f(run.maxAzBodyReq, 3), f(run.maxAzHighReq, 3),
            f(run.maxDistReq, 3), f(run.maxElevReq, 3), f(run.maxRevReq, 1), f(run.maxBassReq),
            f(run.telOrbitMax, 3), f(run.telWideMax, 3), f(run.telAzBodyMax, 3), f(run.telAzHighMax, 3), f(run.telDryMin, 3), f(run.telSideDbMax, 2),
            f(run.telItdMaxUs, 0), f(run.telItdHighMaxUs, 0), f(run.telSideMax), f(run.telCorrMin, 3),
            f(run.telDriftMaxAbs), f(run.telRmsDeltaMaxAbs), f(run.telBassDeltaMaxAbs), f(run.telBodyDeltaMaxAbs),
            f(run.telOutPeakMax, 4), f(run.telPeakTrimMin, 3), run.telNeutralBlocks, run.telTrimmedBlocks,
            f(run.usPerBlock, 1), f((block.toDouble() / sr * 1_000_000.0) / max(1e-6, run.usPerBlock), 1),
        ).joinToString(",")
    }

    private val cfgHeader = "item,kind,title,config,config_kind,mode_id,engine_note"

    @Test
    fun abBenchV028() {
        docsDir.mkdirs(); wavDir.mkdirs()
        wavDir.listFiles()?.forEach { it.delete() }
        val items = synthItems() + realItems()
        println("V028_BENCH items=${items.size} (synthetic=${items.count { it.kind == "synthetic" }}, real=${items.count { it.kind == "real_excerpt" }})")

        val summary = StringBuilder()
        summary.append(cfgHeader)
        summary.append(",from_s,to_s,src_rms_dbfs,out_rms_dbfs,delta_rms_db,src_peak_dbfs,out_peak_dbfs,src_tp_est_dbtp,out_tp_est_dbtp,")
        summary.append("src_balance_db,out_balance_db,delta_balance_db,src_side_pct,out_side_pct,delta_side_pct,src_width_db,out_width_db,delta_width_db,src_corr,out_corr,")
        summary.append("delta_low_db,delta_sub_db,delta_high_db,delta_voice_db,delta_body_db,delta_mid_db,")
        summary.append("bal_swing_db,bal_swing_hi_db,bal_swing_body_db,bal_swing_low_db,max_sample_jump,zero_run_ms,finite,")
        summary.append("ticks,active_pct,neutral_pct,veto_pct,guard_ticks,")
        summary.append("max_orbit_req,max_wide_req,max_az_body_req,max_az_high_req,max_distance_req,max_elev_req,max_reverb_req,max_bass_req,")
        summary.append("tel_orbit_max,tel_wide_max,tel_az_body_max,tel_az_high_max,tel_dry_min,tel_side_boost_max_db,tel_itd_absmax_us,tel_itd_high_absmax_us,")
        summary.append("tel_side_pct_max,tel_corr_min,tel_drift_absmax_db,tel_rms_delta_absmax_db,tel_bass_delta_absmax_db,tel_body_delta_absmax_db,")
        summary.append("tel_out_peak_max,tel_peak_trim_min,tel_neutral_blocks,tel_trimmed_blocks,render_us_per_block,realtime_x\n")

        val modes = StringBuilder()
        modes.append("item,kind,pairA,pairB,resid_raw_db,resid_level_matched_db,resid_low_db,resid_mid_db,resid_high_db,")
        modes.append("frames_gt1db_pct,frames_voice_gt1db_pct,frames_matched_gt1db_pct,")
        modes.append("A_side_pct,B_side_pct,delta_side_pt,A_width_db,B_width_db,delta_width_db,A_corr,B_corr,")
        modes.append("A_bal_swing_db,B_bal_swing_db,delta_bal_swing_db,A_bal_swing_hi_db,B_bal_swing_hi_db,delta_bal_swing_hi_db,")
        modes.append("A_bal_swing_body_db,B_bal_swing_body_db,A_bal_swing_low_db,B_bal_swing_low_db,")
        modes.append("A_bal_orbit_hz,B_bal_orbit_hz,A_bal_amp085_db,B_bal_amp085_db,")
        modes.append("A_delta_body_db,B_delta_body_db,A_delta_low_db,B_delta_low_db,A_delta_high_db,B_delta_high_db,A_delta_rms_db,B_delta_rms_db,delta_rms_db\n")

        val motion = StringBuilder()
        motion.append("item,kind,config,t_s,balance_db,balance_hi_db,balance_body_db,balance_low_db,side_pct,corr,tel_balance_db,itd_us,itd_high_us\n")

        val perf = StringBuilder()
        perf.append("item,config,render_us_per_block,realtime_x,blocks\n")

        val intensityCsv = StringBuilder()
        intensityCsv.append("item,old_mode,old_intensity,best_match_for,old_bal_swing_db,old_side_pct,old_width_db,old_delta_rms_db,old_corr,smart_style,smart_bal_swing_db,smart_side_pct,smart_width_db,smart_delta_rms_db,smart_corr,swing_ratio,side_delta_pt,width_delta_db,resid_level_matched_db,resid_raw_db\n")
        val intensityItems = setOf("voice_band", "electro_dance", "orchestra_crescendo", "piano_solo")
        val intensityInts = listOf(0.40f, 0.60f, 0.80f, 1.00f)
        val intensityModes = listOf(Cfg.M4D, Cfg.M8D)
        val intensityStyles = listOf("director", "cinematic", "dreamscape")

        val rows = ArrayList<Row>()
        val pairLines = ArrayList<String>()
        val shipClip = (8.0 * sr).toInt()
        val pairs = listOf(
            Cfg.ORIGINAL to Cfg.M3D, Cfg.ORIGINAL to Cfg.M4D, Cfg.ORIGINAL to Cfg.M8D, Cfg.ORIGINAL to Cfg.M16D,
            Cfg.ORIGINAL to Cfg.MATMOS360, Cfg.ORIGINAL to Cfg.MREVERB, Cfg.ORIGINAL to Cfg.MBINAURAL,
            Cfg.ORIGINAL to Cfg.DIRECTOR, Cfg.ORIGINAL to Cfg.CINEMATIC, Cfg.ORIGINAL to Cfg.DREAMSCAPE,
            Cfg.DIRECTOR to Cfg.CINEMATIC, Cfg.DIRECTOR to Cfg.DREAMSCAPE, Cfg.CINEMATIC to Cfg.DREAMSCAPE,
            Cfg.M3D to Cfg.DIRECTOR, Cfg.M8D to Cfg.DREAMSCAPE, Cfg.M4D to Cfg.DREAMSCAPE, Cfg.MATMOS360 to Cfg.CINEMATIC,
        )

        for (item in items) {
            val nTotal = (min(item.l.size, item.r.size) / block) * block
            val durSec = nTotal.toDouble() / sr
            val aSec = 2.5; val bSec = (nTotal - sr / 20).toDouble() / sr
            println("V028_BENCH item=${item.name} kind=${item.kind} dur=${f(durSec, 1)}s")
            val runByCfg = HashMap<String, Run>()
            val rowByCfg = HashMap<String, Row>()
            val msByCfg = HashMap<String, MotionSeries>()
            for (cfg in Cfg.values()) {
                val run = simulate(item, cfg)
                val m = measure(item, run)
                val ms = motionSeries(run.outL, run.outR, run.tickT, run.tickBal, run.tickItd, run.tickItdHi)
                val row = Row(
                    item.name, item.kind, cfg, m,
                    p2pWindow(ms.bal, ms.t, aSec, bSec), p2pWindow(ms.balHi, ms.t, aSec, bSec),
                    p2pWindow(ms.balBody, ms.t, aSec, bSec), p2pWindow(ms.balLow, ms.t, aSec, bSec), run.usPerBlock,
                )
                row.csv = rowCsv(row, run)
                rows += row; runByCfg[cfg.id] = run; rowByCfg[cfg.id] = row; msByCfg[cfg.id] = ms
                summary.append(item.name).append(",").append(item.kind).append(",").append(q(item.title)).append(",").append(row.csv).append("\n")
                perf.append(listOf(item.name, cfg.id, f(run.usPerBlock, 2), f((block.toDouble() / sr * 1_000_000.0) / max(1e-6, run.usPerBlock), 1), nTotal / block).joinToString(",")).append("\n")
                for (k in ms.t.indices) {
                    motion.append(listOf(item.name, item.kind, cfg.id, f(ms.t[k], 2), f(ms.bal[k], 3), f(ms.balHi[k], 3), f(ms.balBody[k], 3), f(ms.balLow[k], 3),
                        f(ms.side[k], 2), f(ms.corr[k], 4), f(ms.fb[k], 3), f(ms.itd[k], 0), f(ms.itdHi[k], 0)).joinToString(",")).append("\n")
                }
            }
            for ((ca, cb) in pairs) {
                val ra = runByCfg[ca.id]!!; val rb = runByCfg[cb.id]!!
                val ma = rowByCfg[ca.id]!!.m; val mb = rowByCfg[cb.id]!!.m
                val roa = rowByCfg[ca.id]!!; val rob = rowByCfg[cb.id]!!
                val sa = msByCfg[ca.id]!!; val sb = msByCfg[cb.id]!!
                val res = residual(ra.outL, ra.outR, rb.outL, rb.outR, ma.from, ma.to)
                val (orbA, ampA) = motionPeak(sa.bal, sa.t, aSec, bSec)
                val (orbB, ampB) = motionPeak(sb.bal, sb.t, aSec, bSec)
                modes.append(listOf(
                    item.name, item.kind, ca.id, cb.id, f(res.residRaw), f(res.residMatched), f(res.residLow), f(res.residMid), f(res.residHigh),
                    f(res.framesGt1dbPct, 1), f(res.framesVoiceGt1dbPct, 1), f(res.framesMatchedGt1dbPct, 1),
                    f(ma.outSide), f(mb.outSide), f(mb.outSide - ma.outSide), f(ma.outWidth), f(mb.outWidth), f(mb.deltaWidth - ma.deltaWidth),
                    f(ma.outCorr, 4), f(mb.outCorr, 4),
                    f(roa.swing), f(rob.swing), f(rob.swing - roa.swing), f(roa.swingHi), f(rob.swingHi), f(rob.swingHi - roa.swingHi),
                    f(roa.swingBody), f(rob.swingBody), f(roa.swingLow), f(rob.swingLow),
                    f(orbA, 3), f(orbB, 3), f(ampA, 1), f(ampB, 1),
                    f(ma.deltaBody), f(mb.deltaBody), f(ma.deltaLow), f(mb.deltaLow), f(ma.deltaHigh), f(mb.deltaHigh),
                    f(ma.deltaRms), f(mb.deltaRms), f(mb.deltaRms - ma.deltaRms),
                ).joinToString(",")).append("\n")
                pairLines += "V028_BENCH %-20s %-26s raw %6.1f matched %6.1f low %6.1f mid %6.1f high %6.1f | frames %4.0f%% | dSide %+5.1f dSwing %+6.2f dSwingHi %+6.2f | swing A %.2f B %.2f | orb %.3f/%.3f amp085 %.1f/%.1f | dBass %+.2f".format(
                    item.name, "${ca.id}|${cb.id}", res.residRaw, res.residMatched, res.residLow, res.residMid, res.residHigh,
                    res.framesMatchedGt1dbPct, mb.outSide - ma.outSide, rob.swing - roa.swing, rob.swingHi - roa.swingHi,
                    roa.swing, rob.swing, orbA, orbB, ampA, ampB, (mb.deltaLow - ma.deltaLow))
            }
            if (item.shipWav) {
                for (cfg in Cfg.values()) {
                    val run = runByCfg[cfg.id]!!
                    val from = (2.5 * sr).toInt(); val to = min(run.outL.size, from + shipClip)
                    writeWav(File(wavDir, "${item.name}_${cfg.id}.wav"), run.outL, run.outR, from, to)
                }
            }
            if (item.name in intensityItems) {
                class Cand(val oc: Cfg, val inten: Float, val sw: Double, val mm: Metrics, val resByStyle: HashMap<String, Residual>)
                val cands = ArrayList<Cand>()
                for (oc in intensityModes) for (itn in intensityInts) {
                    val run = simulateOld(item, oc, itn)
                    val mm = measure(item, run)
                    val ms2 = motionSeries(run.outL, run.outR, run.tickT, run.tickBal, run.tickItd, run.tickItdHi)
                    val sw = p2pWindow(ms2.bal, ms2.t, aSec, bSec)
                    val rb = HashMap<String, Residual>()
                    for (sname in intensityStyles) {
                        val srow = rowByCfg[sname]!!; val srun = runByCfg[sname]!!
                        rb[sname] = residual(run.outL, run.outR, srun.outL, srun.outR, srow.m.from, srow.m.to)
                    }
                    cands += Cand(oc, itn, sw, mm, rb)
                }
                val bestFor = HashMap<String, Cand>()
                for (oc in intensityModes) for (sname in intensityStyles) {
                    val target = rowByCfg[sname]!!.swing
                    val best = cands.filter { it.oc == oc }.minByOrNull { abs(it.sw - target) }!!
                    bestFor["${oc.id}|$sname"] = best
                }
                for (c in cands) for (sname in intensityStyles) {
                    val srow = rowByCfg[sname]!!; val sm = srow.m
                    val bestTag = if (bestFor["${c.oc.id}|$sname"] === c) sname else ""
                    val res = c.resByStyle[sname]!!
                    intensityCsv.append(listOf(
                        item.name, c.oc.id, f(c.inten, 2), bestTag,
                        f(c.sw, 2), f(c.mm.outSide, 2), f(c.mm.outWidth, 2), f(c.mm.deltaRms, 2), f(c.mm.outCorr, 4),
                        sname, f(srow.swing, 2), f(sm.outSide, 2), f(sm.outWidth, 2), f(sm.deltaRms, 2), f(sm.outCorr, 4),
                        f(srow.swing / max(0.01, c.sw), 3), f(sm.outSide - c.mm.outSide, 2), f(sm.outWidth - c.mm.outWidth, 2),
                        f(res.residMatched, 2), f(res.residRaw, 2),
                    ).joinToString(",")).append("\n")
                }
                println("V028_BENCH intensity ${item.name}: " + bestFor.entries.joinToString(" ; ") { (k, v) -> "$k -> old int %.2f swing %.2f".format(v.inten, v.sw) })
            }
            if (item.name == "voice_band") {
                val from = (2.5 * sr).toInt(); val segLen = (4.0 * sr).toInt()
                for ((ca, cb) in listOf(Cfg.DIRECTOR to Cfg.CINEMATIC, Cfg.DIRECTOR to Cfg.DREAMSCAPE, Cfg.CINEMATIC to Cfg.DREAMSCAPE)) {
                    val ra = runByCfg[ca.id]!!; val rb = runByCfg[cb.id]!!
                    val raRms = rms(ra.outL, ra.outR, from, from + segLen)
                    val rbRms = rms(rb.outL, rb.outR, from, from + segLen)
                    val gain = (raRms / max(1e-9, rbRms)).toFloat()
                    val total = segLen * 2
                    val pl = FloatArray(total); val pr = FloatArray(total)
                    for (i in 0 until segLen) {
                        pl[i] = ra.outL[from + i]; pr[i] = ra.outR[from + i]
                        pl[segLen + i] = (rb.outL[from + i] * gain).coerceIn(-1f, 1f); pr[segLen + i] = (rb.outR[from + i] * gain).coerceIn(-1f, 1f)
                    }
                    val fd = (0.010 * sr).toInt()
                    for (i in 0 until fd) {
                        val k = i.toFloat() / fd
                        pl[i] *= k; pr[i] *= k; pl[total - 1 - i] *= k; pr[total - 1 - i] *= k
                        pl[segLen - 1 - i] *= k; pr[segLen - 1 - i] *= k; pl[segLen + i] *= k; pr[segLen + i] *= k
                    }
                    writeWav(File(wavDir, "voice_band_${ca.id}_then_${cb.id}_level_matched.wav"), pl, pr)
                }
            }
            val line = StringBuilder("V028_BENCH %-20s".format(item.name))
            val first = rowByCfg["original"]!!.m
            line.append(" | src %.1f%% %.1f/%.1f".format(first.srcSide, first.srcWidth, first.srcBal))
            for (cfgId in listOf("3d", "4d", "8d", "16d", "atmos_360", "reverb_room", "binaural", "director", "cinematic", "dreamscape")) {
                val r = rowByCfg[cfgId]!!; val m = r.m
                line.append(" | %s %.1f%% %+.1f %+.1f sw%.1f hi%.1f bo%.1f lo%.1f".format(cfgId, m.outSide, m.deltaWidth, m.deltaRms, r.swing, r.swingHi, r.swingBody, r.swingLow))
            }
            println(line)
            val smartLine = StringBuilder("V028_BENCH   smart               ")
            for (cfgId in listOf("director", "cinematic", "dreamscape")) {
                val r = rowByCfg[cfgId]!!; val run = runByCfg[cfgId]!!
                smartLine.append(" | %s orb %.2f/%.2f wide %.2f/%.2f side+%.1f az %.2f/%.2f aigu %.2f/%.2f itd %.0f/%.0f dryMin %.2f veto %.0f%% trot %.0f%% rmsΔ%.2f bassΔ%.2f bodyΔ%.2f".format(
                    cfgId, run.maxOrbitReq, run.telOrbitMax, run.maxWideReq, run.telWideMax, run.telSideDbMax, run.maxAzBodyReq, run.telAzBodyMax,
                    run.maxAzHighReq, run.telAzHighMax, run.telItdMaxUs, run.telItdHighMaxUs, run.telDryMin,
                    100.0 * run.vetoTicks / max(1, run.ticks), 100.0 * run.telTrimmedBlocks / max(1, run.ticks),
                    run.telRmsDeltaMaxAbs, run.telBassDeltaMaxAbs, run.telBodyDeltaMaxAbs))
            }
            println(smartLine)
            for (cfgId in listOf("director", "cinematic", "dreamscape")) {
                val run = runByCfg[cfgId]!!
                if (run.diag.isNotEmpty()) println("V028_BENCH   diag $cfgId        ${run.diag}")
            }
            runByCfg.clear(); rowByCfg.clear(); msByCfg.clear()
        }

        File(docsDir, "ab_intensity_v028.csv").writeText(intensityCsv.toString())
        File(docsDir, "ab_summary_v028.csv").writeText(summary.toString())
        File(docsDir, "ab_modes_v028.csv").writeText(modes.toString())
        File(docsDir, "motion_v028.csv").writeText(motion.toString())
        File(docsDir, "performance_v028.csv").writeText(perf.toString())
        for (l in pairLines) println(l)
        println("V028_BENCH files: ${File(docsDir, "ab_summary_v028.csv").length()} B summary, ${File(docsDir, "ab_modes_v028.csv").length()} B modes, ${File(docsDir, "motion_v028.csv").length()} B motion, ${File(docsDir, "ab_intensity_v028.csv").length()} B intensity, wav=${wavDir.listFiles()?.size ?: 0}")

        assertEquals("11 configurations × ${items.size} items", items.size * 11, rows.size)
        for (r in rows) {
            val id = "${r.item}/${r.cfg.id}"
            assertTrue("$id finite", r.m.finite)
            assertTrue("$id output bounded (peak ${r.m.outPeak})", r.m.outPeak <= 1.0)
            if (r.cfg.kind == "smart") assertTrue("$id RMS delta bounded (${r.m.deltaRms})", abs(r.m.deltaRms) <= 1.5)
            if (r.cfg.kind != "old_mode") assertTrue("$id correlation > -0.25 (${r.m.outCorr})", r.m.outCorr > -0.25)
        }
        val expectedWav = items.count { it.shipWav } * Cfg.values().size + 3
        assertEquals("WAV files written", expectedWav, wavDir.listFiles()?.size ?: 0)
        println("V028_BENCH done rows=${rows.size}")
    }
}
