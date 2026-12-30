package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** v0.30 — additional test signals and measurement helpers (synthetic + real excerpts). */
object V030TestSupport {
    const val SR = 48000

    private class Lcg(var s: Long) {
        fun next(): Double { s = s * 6364136223846793005L + 1442695040888963407L; return ((s ushr 11).toDouble() / (1L shl 53).toDouble()) * 2.0 - 1.0 }
    }

    private fun normalize(l: FloatArray, r: FloatArray, peak: Double = 0.90) {
        var p = 1e-9
        for (i in l.indices) { p = max(p, abs(l[i].toDouble())); p = max(p, abs(r[i].toDouble())) }
        val g = (peak / p).toFloat()
        for (i in l.indices) { l[i] *= g; r[i] *= g }
    }

    /** Synthetic voice alone: harmonic formant-like source with vibrato and phrase envelopes, centred. */
    fun voiceOnly(seconds: Double = 12.0): Pair<FloatArray, FloatArray> {
        val n = (seconds * SR).toInt(); val l = FloatArray(n); val r = FloatArray(n); val rng = Lcg(11)
        val formantAmp = doubleArrayOf(1.0, 0.55, 0.38, 0.22, 0.14, 0.08)
        for (i in 0 until n) {
            val t = i.toDouble() / SR
            val phrase = 0.55 + 0.45 * sin(2.0 * PI * 0.22 * t)
            val vib = 1.0 + 0.018 * sin(2.0 * PI * 5.1 * t)
            val f0 = 212.0 * vib * (1.0 + 0.015 * sin(2.0 * PI * 0.11 * t))
            var s = 0.0
            for (h in 1..6) {
                val f = f0 * h
                val amp = formantAmp[h - 1] * exp(-abs(f - 700.0) / 900.0) + formantAmp[h - 1] * exp(-abs(f - 1250.0) / 700.0) + 0.05
                s += amp * sin(2.0 * PI * f * t + h * 0.3)
            }
            s += 0.015 * rng.next()
            val v = (s * 0.22 * (0.35 + 0.65 * phrase)).toFloat()
            l[i] = v; r[i] = v
        }
        normalize(l, r, 0.55)
        return l to r
    }

    /** Powerful bass alone: 55 Hz fundamental + kick-like 2 Hz envelope, peak 0.98. */
    fun powerfulBass(seconds: Double = 12.0): Pair<FloatArray, FloatArray> {
        val n = (seconds * SR).toInt(); val l = FloatArray(n); val r = FloatArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / SR
            val kickPhase = (t * 2.0) % 1.0
            val env = 0.25 + 0.75 * exp(-kickPhase * 5.0)
            val sweep = 55.0 + 75.0 * exp(-kickPhase * 16.0)
            val ph = 2.0 * PI * (t * 55.0 + (75.0 / 16.0) * (1.0 - exp(-kickPhase * 16.0)) / (2.0 * PI) * 0.0)
            var s = 0.62 * sin(2.0 * PI * 55.0 * t) + 0.22 * sin(2.0 * PI * 82.5 * t + 0.4) + 0.10 * sin(2.0 * PI * 110.0 * t) + 0.10 * sin(ph + sweep * 0.0)
            s *= env
            val v = (s * 0.7).toFloat()
            l[i] = v; r[i] = v
        }
        normalize(l, r, 0.98)
        return l to r
    }

    /** Fast percussion: 150 BPM kick / snare / hi-hat pattern, stereo noise hats. */
    fun fastPercussion(seconds: Double = 12.0): Pair<FloatArray, FloatArray> {
        val n = (seconds * SR).toInt(); val l = FloatArray(n); val r = FloatArray(n); val rng = Lcg(23)
        val beat = 0.400 // 150 BPM
        for (i in 0 until n) {
            val t = i.toDouble() / SR
            val beatPos = t / beat
            val beatIdx = beatPos.toInt()
            val inBeat = (beatPos - beatIdx) * beat
            var sL = 0.0; var sR = 0.0
            // Kick on every beat.
            if (inBeat < 0.16) {
                val env = exp(-inBeat * 22.0)
                val f = 48.0 + 95.0 * exp(-inBeat * 35.0)
                val k = sin(2.0 * PI * f * inBeat) * env * 0.85
                sL += k; sR += k
            }
            // Snare on beats 2 and 4.
            if ((beatIdx % 2 == 1) && inBeat < 0.13) {
                val env = exp(-inBeat * 30.0)
                val nz = rng.next() * env * 0.35
                sL += nz; sR += nz * 0.92
            }
            // Hats on 8th notes, slightly panned alternately.
            val eighth = (t / (beat * 0.5))
            val eighthIn = (eighth - eighth.toInt()) * beat * 0.5
            if (eighthIn < 0.035) {
                val env = exp(-eighthIn * 120.0)
                val nz = rng.next() * env * 0.16
                val pan = if (eighth.toInt() % 2 == 0) 0.75 else 0.25
                sL += nz * (1.0 - pan); sR += nz * pan
            }
            l[i] = sL.toFloat(); r[i] = sR.toFloat()
        }
        normalize(l, r, 0.90)
        return l to r
    }

    /** Calm music: soft sustained pad + gentle sparkle, low level. */
    fun calmPad(seconds: Double = 12.0): Pair<FloatArray, FloatArray> {
        val n = (seconds * SR).toInt(); val l = FloatArray(n); val r = FloatArray(n); val rng = Lcg(31)
        val freqs = doubleArrayOf(196.0, 246.94, 293.66, 392.0)
        for (i in 0 until n) {
            val t = i.toDouble() / SR
            var sl = 0.0; var sr = 0.0
            for ((k, f) in freqs.withIndex()) {
                val trem = 0.65 + 0.35 * sin(2.0 * PI * (0.07 + 0.013 * k) * t + k)
                val a = 0.20 / (1 + k * 0.35)
                sl += a * trem * sin(2.0 * PI * f * t + k * 0.6)
                sr += a * trem * sin(2.0 * PI * f * 1.003 * t + k * 0.6 + 0.5)
            }
            sl += 0.008 * rng.next(); sr += 0.008 * rng.next()
            l[i] = sl.toFloat(); r[i] = sr.toFloat()
        }
        normalize(l, r, 0.32)
        return l to r
    }

    /** Instrumental groove: synth arpeggio + bass + drums, no voice. */
    fun instrumentalGroove(seconds: Double = 12.0): Pair<FloatArray, FloatArray> {
        val n = (seconds * SR).toInt(); val l = FloatArray(n); val r = FloatArray(n); val rng = Lcg(41)
        val notes = doubleArrayOf(220.0, 277.18, 329.63, 440.0, 329.63, 277.18, 246.94, 369.99)
        val step = 0.16
        for (i in 0 until n) {
            val t = i.toDouble() / SR
            val stepPos = t / step
            val si = stepPos.toInt()
            val inStep = (stepPos - si) * step
            val f = notes[si % notes.size]
            val env = exp(-inStep * 9.0) * (if (inStep < 0.01) inStep / 0.01 else 1.0)
            val synth = (sin(2.0 * PI * f * t) + 0.35 * sin(2.0 * PI * 2 * f * t)) * env * 0.22
            val pan = 0.5 + 0.3 * sin(si * 1.3)
            var sL = synth * (1.0 - pan); var sR = synth * pan
            // Bass on beats.
            val bp = (t / 0.4) % 1.0
            val bass = sin(2.0 * PI * 55.0 * t) * exp(-bp * 4.0) * 0.55
            sL += bass; sR += bass
            // Kick on each beat.
            val inBeat = (t / 0.4 - (t / 0.4).toInt()) * 0.4
            if (inBeat < 0.14) {
                val k = sin(2.0 * PI * (46.0 + 80.0 * exp(-inBeat * 40.0)) * inBeat) * exp(-inBeat * 24.0) * 0.6
                sL += k; sR += k
            }
            if (inBeat < 0.025) { val h = rng.next() * exp(-inBeat * 160.0) * 0.12; sL += h; sR += h * 0.7 }
            l[i] = sL.toFloat(); r[i] = sR.toFloat()
        }
        normalize(l, r, 0.88)
        return l to r
    }

    /** Already heavily compressed / saturated dense mix. */
    fun compressedMix(seconds: Double = 12.0): Pair<FloatArray, FloatArray> {
        val n = (seconds * SR).toInt(); val l = FloatArray(n); val r = FloatArray(n); val rng = Lcg(53)
        for (i in 0 until n) {
            val t = i.toDouble() / SR
            val beat = (t / 0.375) % 1.0
            val kick = sin(2.0 * PI * (50.0 + 70.0 * exp(-beat * 0.375 * 35.0)) * (beat * 0.375)) * exp(-beat * 3.8)
            var sl = 0.55 * kick + 0.25 * sin(2.0 * PI * 110.0 * t) + 0.20 * sin(2.0 * PI * 330.0 * t + 0.2) +
                0.14 * sin(2.0 * PI * 660.0 * t + 0.7) + 0.10 * rng.next()
            var sr = 0.55 * kick + 0.25 * sin(2.0 * PI * 110.5 * t) + 0.20 * sin(2.0 * PI * 331.0 * t + 0.6) +
                0.14 * sin(2.0 * PI * 662.0 * t + 1.0) + 0.10 * rng.next()
            // Saturation compresses dynamics, then normalization: hot, dense master.
            sl = kotlin.math.tanh(sl * 3.2); sr = kotlin.math.tanh(sr * 3.2)
            l[i] = sl.toFloat(); r[i] = sr.toFloat()
        }
        normalize(l, r, 0.97)
        return l to r
    }

    /** Sudden transitions: calm pad → silence → dense electronic → drop → quiet tail (16 s). */
    fun suddenTransitions(seconds: Double = 16.0): Pair<FloatArray, FloatArray> {
        val n = (seconds * SR).toInt()
        val (cl, cr) = calmPad(seconds)
        val (el, er) = V029TestSupport.realExcerpt("electronic_dense", seconds)
        val (fl, fr) = fastPercussion(seconds)
        val (pl, pr) = powerfulBass(seconds)
        val l = FloatArray(n); val r = FloatArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / SR
            when {
                t < 4.0 -> { l[i] = cl.getOrElse(i) { 0f }; r[i] = cr.getOrElse(i) { 0f } }
                t < 4.25 -> { l[i] = 0f; r[i] = 0f }
                t < 9.0 -> {
                    val j = i % min(el.size, er.size)
                    l[i] = el[j] * 0.85f; r[i] = er[j] * 0.85f
                }
                t < 9.15 -> { l[i] = 0f; r[i] = 0f }
                t < 12.0 -> {
                    val j = i % min(fl.size, fr.size)
                    l[i] = 0.55f * fl[j] + 0.45f * pl.getOrElse(i % pl.size) { 0f }
                    r[i] = 0.55f * fr[j] + 0.45f * pr.getOrElse(i % pr.size) { 0f }
                }
                else -> {
                    val k = (t - 12.0) / 4.0
                    val g = ((1.0 - k) * 0.7).toFloat()
                    l[i] = cl.getOrElse(i % cl.size) { 0f } * g; r[i] = cr.getOrElse(i % cr.size) { 0f } * g
                }
            }
        }
        normalize(l, r, 0.90)
        return l to r
    }

    // ------------------------------------------------------------------ measurements

    fun rmsDb(l: FloatArray, r: FloatArray, from: Int = 0, to: Int = min(l.size, r.size)): Double {
        var s = 0.0
        for (i in from until to) { s += l[i].toDouble() * l[i] + r[i].toDouble() * r[i] }
        return 20.0 * log10(sqrt(s / (2.0 * max(1, to - from))) + 1e-12)
    }

    /** L/R balance in dB (positive = right louder? convention: 10 log10(L²/R²)). */
    fun balanceDb(l: FloatArray, r: FloatArray, from: Int = 0, to: Int = min(l.size, r.size)): Double {
        var sl = 0.0; var sr = 0.0
        for (i in from until to) { sl += l[i].toDouble() * l[i]; sr += r[i].toDouble() * r[i] }
        return 10.0 * log10((sl + 1e-12) / (sr + 1e-12))
    }

    /** Windowed balance statistics (1 s windows) over the whole render. */
    data class BalanceStats(val meanDb: Double, val meanAbsDb: Double, val maxAbsDb: Double, val driftDb: Double, val windows: Int)
    fun balanceStats(l: FloatArray, r: FloatArray, skipS: Double = 1.0, windowS: Double = 1.0): BalanceStats {
        val from = (skipS * SR).toInt(); val to = min(l.size, r.size)
        val w = (windowS * SR).toInt()
        var sum = 0.0; var sumAbs = 0.0; var maxAbs = 0.0; var k = 0; var first = Double.NaN; var last = Double.NaN
        var i = from
        while (i + w <= to) {
            val b = balanceDb(l, r, i, i + w)
            sum += b; sumAbs += abs(b); if (abs(b) > maxAbs) maxAbs = abs(b)
            if (first.isNaN()) first = b; last = b
            k++; i += w
        }
        if (k == 0) return BalanceStats(0.0, 0.0, 0.0, 0.0, 0)
        return BalanceStats(sum / k, sumAbs / k, maxAbs, last - first, k)
    }

    fun sidePct(l: FloatArray, r: FloatArray): Double {
        var s = 0.0; var m = 0.0
        for (i in l.indices) {
            val mid = (l[i].toDouble() + r[i]) * 0.5; val side = (l[i].toDouble() - r[i]) * 0.5
            m += mid * mid; s += side * side
        }
        return 100.0 * s / (m + s + 1e-12)
    }

    fun correlation(l: FloatArray, r: FloatArray): Double {
        var lr = 0.0; var ll = 0.0; var rr = 0.0
        for (i in l.indices) { lr += l[i].toDouble() * r[i]; ll += l[i].toDouble() * l[i]; rr += r[i].toDouble() * r[i] }
        return (lr / sqrt((ll + 1e-15) * (rr + 1e-15))).coerceIn(-1.0, 1.0)
    }

    fun hardClipCount(l: FloatArray, r: FloatArray, thresh: Double = 0.999): Int {
        var c = 0
        for (i in l.indices) { if (abs(l[i].toDouble()) >= thresh * 0.99999) c++; if (abs(r[i].toDouble()) >= thresh * 0.99999) c++ }
        return c
    }

    fun maxPeak(l: FloatArray, r: FloatArray): Double {
        var p = 0.0
        for (i in l.indices) { p = max(p, abs(l[i].toDouble())); p = max(p, abs(r[i].toDouble())) }
        return p
    }

    data class RevStats(val offPct: Double, val meanDb: Double, val activePct: Double, val maxStepDownDb: Double, val dropouts: Int)
    /** Reverb-request continuity on the applied series (warm-up excluded): dropouts = down-step > 12 dB in 64 ms. */
    fun reverbStats(revDb: DoubleArray, warmup: Int = 25, activeThresh: Double = -55.0): RevStats {
        var off = 0; var active = 0; var n = 0; var sum = 0.0; var maxDown = 0.0; var drop = 0
        for (k in warmup until revDb.size) {
            val v = revDb[k]
            n++; sum += v
            if (v <= activeThresh) off++ else active++
            if (k > warmup) {
                val d = revDb[k - 1] - v
                if (d > 0) { if (d > maxDown) maxDown = d; if (d > 12.0 && revDb[k - 1] > -40.0) drop++ }
            }
        }
        if (n == 0) return RevStats(0.0, -60.0, 0.0, 0.0, 0)
        return RevStats(100.0 * off / n, sum / n, 100.0 * active / n, maxDown, drop)
    }

    data class AzStats(
        val meanSigned: Double, val meanAbs: Double, val maxAbs: Double, val std: Double,
        val signChanges: Int, val meanSignedHigh: Double, val meanAbsHigh: Double, val meanAbsAir: Double,
        val meanOrbit: Double, val meanWide: Double, val meanAir: Double, val meanSideDb: Double,
    )
    fun azStats(o: V030ChainOut, warmup: Int = 25): AzStats {
        val n = o.az.size
        if (n <= warmup) return AzStats(0.0, 0.0, 0.0, 0.0, 0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0)
        var sum = 0.0; var sumAbs = 0.0; var maxAbs = 0.0; var sumH = 0.0; var sumAbsH = 0.0; var sumAbsA = 0.0
        var sumO = 0.0; var sumW = 0.0; var sumAir = 0.0; var sumSide = 0.0; var k = 0; var changes = 0
        var lastSign = 0
        for (i in warmup until n) {
            val v = o.az[i]; val vh = o.azHigh[i]
            sum += v; sumAbs += abs(v); if (abs(v) > maxAbs) maxAbs = abs(v)
            sumH += vh; sumAbsH += abs(vh); sumAbsA += abs(o.azAir[i])
            sumO += o.orbitMix[i]; sumW += o.wideMix[i]; sumAir += o.airMix[i]; sumSide += o.sideDb[i]
            k++
            val s = if (v > 0.08) 1 else if (v < -0.08) -1 else 0
            if (s != 0) { if (lastSign != 0 && s != lastSign) changes++; lastSign = s }
        }
        val mean = sum / k
        var varSum = 0.0
        for (i in warmup until n) { val d = o.az[i] - mean; varSum += d * d }
        return AzStats(mean, sumAbs / k, maxAbs, sqrt(varSum / k), changes, sumH / k, sumAbsH / k, sumAbsA / k, sumO / k, sumW / k, sumAir / k, sumSide / k)
    }

    fun corrWithOriginal(inputL: FloatArray, inputR: FloatArray, outL: FloatArray, outR: FloatArray): Double {
        // Correlation of the output mid channel with the input mid channel (rough preservation test).
        val n = min(min(inputL.size, inputR.size), min(outL.size, outR.size))
        var a = 0.0; var b = 0.0; var ab = 0.0
        for (i in 0 until n) {
            val x = (inputL[i].toDouble() + inputR[i]) * 0.5; val y = (outL[i].toDouble() + outR[i]) * 0.5
            a += x * x; b += y * y; ab += x * y
        }
        return ab / sqrt((a + 1e-15) * (b + 1e-15))
    }

    val panelNames = listOf(
        "hot_bass_voice", "brickwall_pop", "bass_drop_voice", "dynamic_pop", "structured_track",
        "electronic_dense", "wide_stereo_electronic", "melancholic_nocturne", "dynamic_orchestra", "calm_piano",
        "voice_only", "powerful_bass", "fast_percussion", "calm_pad", "instrumental_groove", "compressed_mix", "sudden_transitions",
    )

    fun panelSignal(name: String, seconds: Double = 12.0): Pair<FloatArray, FloatArray> {
        val (l, r) = when (name) {
            "hot_bass_voice" -> V029TestSupport.hotBassVoice()
            "brickwall_pop" -> V029TestSupport.brickwallPop()
            "bass_drop_voice" -> V029TestSupport.bassDropVoice()
            "dynamic_pop" -> V029TestSupport.dynamicPop()
            "structured_track" -> V029TestSupport.structuredTrack()
            "electronic_dense" -> V029TestSupport.realExcerpt("electronic_dense", seconds)
            "wide_stereo_electronic" -> V029TestSupport.realExcerpt("wide_stereo_electronic", seconds)
            "melancholic_nocturne" -> V029TestSupport.realExcerpt("melancholic_nocturne", seconds)
            "dynamic_orchestra" -> V029TestSupport.realExcerpt("dynamic_orchestra", seconds)
            "calm_piano" -> V029TestSupport.realExcerpt("calm_piano", seconds)
            "voice_only" -> voiceOnly(seconds)
            "powerful_bass" -> powerfulBass(seconds)
            "fast_percussion" -> fastPercussion(seconds)
            "calm_pad" -> calmPad(seconds)
            "instrumental_groove" -> instrumentalGroove(seconds)
            "compressed_mix" -> compressedMix(seconds)
            else -> suddenTransitions(16.0)
        }
        if (name == "sudden_transitions") return l to r
        val n = min(min(l.size, r.size), (seconds * SR).toInt())
        return l.copyOf(n) to r.copyOf(n)
    }

    fun writeSummaryCsv(file: File, rows: List<String>) {
        file.parentFile?.mkdirs()
        file.writeText(rows.joinToString("\n", postfix = "\n"))
    }

    /** Writes a stereo 16-bit WAV at 48 kHz using the shared test helper. */
    fun writeWav(file: File, l: FloatArray, r: FloatArray) = V029TestSupport.writeWav(file, l, r)
}
