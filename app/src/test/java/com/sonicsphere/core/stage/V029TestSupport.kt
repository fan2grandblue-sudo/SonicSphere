package com.sonicsphere.core.stage

import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v0.29 — shared test support: deterministic stress signals (48 kHz, stereo), real free excerpts
 * (24 kHz corpus from the project resources, upsampled 2x), signal measures and WAV I/O.
 * Used by V029StabilityTest, V029AbComparisonTest, V029IntelligenceTest, V029BenchQcTest.
 */
object V029TestSupport {
    const val SR = 48000

    // ================================================================== measures

    fun db(v: Double): Double = 20.0 * log10(v + 1e-12)

    fun rms(l: FloatArray, r: FloatArray, from: Int, to: Int): Double {
        var s = 0.0
        for (i in from until to) s += l[i].toDouble() * l[i] + r[i].toDouble() * r[i]
        return sqrt(s / (2.0 * (to - from).coerceAtLeast(1)))
    }

    fun peakOf(l: FloatArray, r: FloatArray, from: Int = 0, to: Int = l.size): Double {
        var p = 0.0
        for (i in from until to) p = maxOf(p, abs(l[i].toDouble()), abs(r[i].toDouble()))
        return p
    }

    fun hardClipCount(l: FloatArray, r: FloatArray): Int {
        var c = 0
        for (i in l.indices) if (abs(l[i]) >= 0.99999f || abs(r[i]) >= 0.99999f) c++
        return c
    }

    private class Bq(val b0: Double, val b1: Double, val b2: Double, val a1: Double, val a2: Double) {
        private var z1 = 0.0; private var z2 = 0.0
        fun p(x: Double): Double { val y = b0 * x + z1; z1 = b1 * x - a1 * y + z2; z2 = b2 * x - a2 * y; return y }
    }
    private fun lp(f: Double): Bq { val w = 2 * PI * f / SR; val c = cos(w); val a = sin(w) / (2 * 0.70710678); val a0 = 1 + a; return Bq((1 - c) / 2 / a0, (1 - c) / a0, (1 - c) / 2 / a0, -2 * c / a0, (1 - a) / a0) }
    private fun hp(f: Double): Bq { val w = 2 * PI * f / SR; val c = cos(w); val a = sin(w) / (2 * 0.70710678); val a0 = 1 + a; return Bq((1 + c) / 2 / a0, -(1 + c) / a0, (1 + c) / 2 / a0, -2 * c / a0, (1 - a) / a0) }
    fun band(x: FloatArray, lo: Double, hi: Double): FloatArray {
        val h = hp(lo); val l = lp(hi)
        return FloatArray(x.size) { i -> l.p(h.p(x[i].toDouble())).toFloat() }
    }
    fun band2(x: FloatArray, lo: Double, hi: Double): FloatArray {
        val h = hp(lo); val l1 = lp(hi); val l2 = lp(hi)
        return FloatArray(x.size) { i -> l2.p(l1.p(h.p(x[i].toDouble()))).toFloat() }
    }
    /** Sub band for the stability measures: HP 20 + 3 x LP 100 (as the v0.28 bench). */
    fun subBand(x: FloatArray): FloatArray {
        val h = hp(20.0); val l = lp(100.0)
        return FloatArray(x.size) { i -> val a = l.p(h.p(x[i].toDouble())); l.p(l.p(a)).toFloat() }
    }
    fun midOf(l: FloatArray, r: FloatArray): FloatArray = FloatArray(l.size) { (l[it] + r[it]) * 0.5f }

    fun frameRms(x: FloatArray, frame: Int): DoubleArray {
        val n = x.size / frame; val out = DoubleArray(n)
        for (k in 0 until n) {
            var s = 0.0
            for (i in k * frame until (k + 1) * frame) s += x[i].toDouble() * x[i]
            out[k] = sqrt(s / frame)
        }
        return out
    }

    /** Stereo RMS of a stereo signal over a frame range: sqrt(mean((L² + R²)/2)). */
    fun stereoRms(l: FloatArray, r: FloatArray, from: Int, to: Int): Double {
        var s = 0.0
        for (i in from until to) s += l[i].toDouble() * l[i] + r[i].toDouble() * r[i]
        return sqrt(s / (2.0 * (to - from).coerceAtLeast(1)))
    }

    /** Per-frame stereo level (dB) of a band [lo, hi] filtered on both channels. */
    fun bandFramesDb(l: FloatArray, r: FloatArray, lo: Double, hi: Double, frame: Int, highOrder: Boolean = false): DoubleArray {
        val bl = if (highOrder) band2(l, lo, hi) else band(l, lo, hi)
        val br = if (highOrder) band2(r, lo, hi) else band(r, lo, hi)
        val nFrames = min(l.size, r.size) / frame
        return DoubleArray(nFrames) { k ->
            var s = 0.0
            for (i in k * frame until (k + 1) * frame) s += bl[i].toDouble() * bl[i] + br[i].toDouble() * br[i]
            db(sqrt(s / (2.0 * frame)))
        }
    }

    /** Whole-file stereo RMS (dB) of a band [lo, hi] on both channels. */
    fun bandDb(l: FloatArray, r: FloatArray, lo: Double, hi: Double, highOrder: Boolean = false): Double {
        val bl = if (highOrder) band2(l, lo, hi) else band(l, lo, hi)
        val br = if (highOrder) band2(r, lo, hi) else band(r, lo, hi)
        return db(stereoRms(bl, br, 0, min(bl.size, br.size)))
    }

    /** Per-frame broadband stereo level (dB). */
    fun levelFramesDb(l: FloatArray, r: FloatArray, frame: Int): DoubleArray {
        val nFrames = min(l.size, r.size) / frame
        return DoubleArray(nFrames) { k -> db(stereoRms(l, r, k * frame, (k + 1) * frame)) }
    }

    fun percentile(sorted: DoubleArray, p: Double): Double {
        if (sorted.isEmpty()) return 0.0
        val idx = ((sorted.size - 1) * p).toInt().coerceIn(0, sorted.size - 1)
        return sorted[idx]
    }

    class Stab(
        val hardClipSamples: Int,
        val maxPeak: Double,
        val deltaRms: Double,
        val deltaSub: Double,
        val deltaBody: Double,
        val deltaVoice: Double,
        val voiceP05: Double,
        val voiceP95: Double,
        val voiceMin: Double,
        val voiceStepMax: Double,
        val voiceBassCorr: Double,
        val voiceOscPerMin: Int,
        val rmsStepMax: Double,
        val dynRangeDelta: Double,
        val zeroGapMs: Double,
        val finite: Boolean,
    )

    /**
     * Signal-level stability measures used by the before/after comparison:
     *  - hard clip samples and max peak of the evaluated output;
     *  - ΔRMS, Δsub 20–100 Hz, Δbody 180 Hz–1.4 kHz, Δvoice 300–3400 Hz (whole render);
     *  - voice/body gain per 100 ms frame: 5th percentile, 95th percentile, minimum, largest
     *    frame-to-frame step and oscillation count (direction reversals > 0.5 dB per minute);
     *  - correlation between the bass (25–100 Hz) envelope and the voice gain per frame
     *    (negative = voice attenuated when bass is strong);
     *  - largest frame-to-frame step of the broadband output/input gain;
     *  - dynamic range (p95 − p05 of the 100 ms RMS) delta; longest output zero-run beyond the input's.
     */
    fun stability(inputL: FloatArray, inputR: FloatArray, outL: FloatArray, outR: FloatArray, voiceLo: Double = 300.0, voiceHi: Double = 3400.0, bodyLo: Double = 180.0, bodyHi: Double = 1400.0): Stab {
        val n = min(min(inputL.size, inputR.size), min(outL.size, outR.size))
        val srcRms = stereoRms(inputL, inputR, 0, n); val outRms = stereoRms(outL, outR, 0, n)
        val subIn = bandDb(inputL, inputR, 20.0, 100.0, true); val subOut = bandDb(outL, outR, 20.0, 100.0, true)
        val bodyIn = bandDb(inputL, inputR, bodyLo, bodyHi, true); val bodyOut = bandDb(outL, outR, bodyLo, bodyHi, true)
        val voiceIn = bandDb(inputL, inputR, voiceLo, voiceHi); val voiceOut = bandDb(outL, outR, voiceLo, voiceHi)
        val frame = SR / 10
        val vIn = bandFramesDb(inputL, inputR, voiceLo, voiceHi, frame); val vOut = bandFramesDb(outL, outR, voiceLo, voiceHi, frame)
        val bIn = bandFramesDb(inputL, inputR, 25.0, 100.0, frame)
        val gains = ArrayList<Double>(); val bassDb = ArrayList<Double>()
        val frames = min(vIn.size, min(vOut.size, bIn.size))
        for (k in 0 until frames) {
            if (vIn[k] > -50.0 && bIn[k] > -50.0 && vOut[k] > -90.0) {
                gains += vOut[k] - vIn[k]; bassDb += bIn[k]
            }
        }
        val sorted = gains.sorted().toDoubleArray()
        var stepMax = 0.0; var prev = Double.NaN; var prevSign = 0; var osc = 0
        for (g in gains) {
            if (!prev.isNaN()) {
                val d = g - prev
                if (abs(d) > stepMax) stepMax = abs(d)
                if (abs(d) >= 0.5) { val s = if (d > 0) 1 else -1; if (prevSign != 0 && s != prevSign) osc++; prevSign = s }
            }
            prev = g
        }
        val minutes = max(0.01, n.toDouble() / SR / 60.0)
        var corr = 0.0
        if (gains.size >= 4) {
            val mg = gains.average(); val mb = bassDb.average()
            var num = 0.0; var dg = 0.0; var db2 = 0.0
            for (i in gains.indices) { val a = gains[i] - mg; val b = bassDb[i] - mb; num += a * b; dg += a * a; db2 += b * b }
            corr = num / sqrt(dg * db2 + 1e-12)
        }
        val inLv = levelFramesDb(inputL, inputR, frame); val outLv = levelFramesDb(outL, outR, frame)
        val lvFrames = min(inLv.size, outLv.size)
        var rmsStep = 0.0; var prevG = Double.NaN
        for (k in 0 until lvFrames) {
            if (inLv[k] > -55.0 && outLv[k] > -90.0) {
                val g = outLv[k] - inLv[k]
                if (!prevG.isNaN()) rmsStep = max(rmsStep, abs(g - prevG)); prevG = g
            }
        }
        val inFrames = inLv.copyOf(lvFrames).sortedArray(); val outFrames = outLv.copyOf(lvFrames).sortedArray()
        val dynIn = percentile(inFrames, 0.95) - percentile(inFrames, 0.05)
        val dynOut = percentile(outFrames, 0.95) - percentile(outFrames, 0.05)
        fun zeroRunMs(l: FloatArray, r: FloatArray): Double {
            // Ignore the first 50 ms: the engine look-ahead limiter starts with an empty look-ahead
            // window (same 64-sample start on both versions and on the dry signal).
            var best = 0; var cur = 0
            for (i in SR / 20 until n) { if (abs(l[i]) < 1e-6f && abs(r[i]) < 1e-6f) { cur++; if (cur > best) best = cur } else cur = 0 }
            return best * 1000.0 / SR
        }
        var finite = true
        for (i in 0 until n) if (!outL[i].isFinite() || !outR[i].isFinite()) { finite = false; break }
        return Stab(
            hardClipSamples = hardClipCount(outL, outR),
            maxPeak = peakOf(outL, outR, 0, n),
            deltaRms = db(outRms) - db(srcRms),
            deltaSub = subOut - subIn,
            deltaBody = bodyOut - bodyIn,
            deltaVoice = voiceOut - voiceIn,
            voiceP05 = percentile(sorted, 0.05), voiceP95 = percentile(sorted, 0.95),
            voiceMin = sorted.firstOrNull() ?: 0.0,
            voiceStepMax = stepMax,
            voiceBassCorr = corr,
            voiceOscPerMin = (osc / minutes).toInt(),
            rmsStepMax = rmsStep,
            dynRangeDelta = dynOut - dynIn,
            zeroGapMs = max(0.0, zeroRunMs(outL, outR) - zeroRunMs(inputL, inputR)),
            finite = finite,
        )
    }

    // ================================================================== stress signals

    private class Lcg(var s: Long) {
        fun next(): Double { s = s * 6364136223846793005L + 1442695040888963407L; return ((s ushr 11).toDouble() / (1L shl 53).toDouble()) * 2.0 - 1.0 }
    }

    private fun normalizePeak(l: FloatArray, r: FloatArray, peak: Double) {
        var p = 0.0
        for (i in l.indices) p = maxOf(p, abs(l[i].toDouble()), abs(r[i].toDouble()))
        if (p < 1e-12) return
        val g = peak / p
        for (i in l.indices) { l[i] = (l[i] * g).toFloat(); r[i] = (r[i] * g).toFloat() }
    }

    private fun voiceSample(t: Double, f0Base: Double, seed: Double = 0.0): Double {
        val f0 = f0Base * (1.0 + 0.006 * sin(2 * PI * 5.6 * t + seed))
        var s = 0.0
        for (k in 1..10) s += sin(2 * PI * f0 * k * t + k * 0.3 + seed) / Math.pow(k.toDouble(), 1.05)
        return s
    }

    /**
     * `hot_bass_voice` — 12 s hot master (peak 0.999): four-on-the-floor kick + sustained sub
     * (46–52 Hz) and a centred voice-like lead (syllables 0.78 s on / 0.22 s off) + pad.
     */
    fun hotBassVoice(): Pair<FloatArray, FloatArray> {
        val n = 12 * SR
        val l = FloatArray(n); val r = FloatArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / SR
            val tb = t % 0.5
            var mono = 0.26 * exp(-tb / 0.09) * sin(2 * PI * 52.0 * tb) + 0.22 * exp(-tb / 0.12) * sin(2 * PI * 48.0 * tb + 0.4)
            mono += 0.10 * sin(2 * PI * 46.0 * t)
            val cyc = t % 1.0
            if (cyc < 0.78) {
                val env = min(1.0, cyc / 0.035) * min(1.0, (0.78 - cyc) / 0.08)
                mono += 0.085 * env * voiceSample(t, 225.0)
            }
            mono += 0.045 * (sin(2 * PI * 392.0 * t) + 0.5 * sin(2 * PI * 587.3 * t + 0.4))
            l[i] = mono.toFloat(); r[i] = mono.toFloat()
        }
        normalizePeak(l, r, 0.999)
        return l to r
    }

    /**
     * `brickwall_pop` — 12 s loud pop master hard-clipped at 0.999 (brickwall): kick, sub, saw
     * bass, wide supersaw chords, voice lead, snare and hats, driven 1.7x into the clipper.
     */
    fun brickwallPop(): Pair<FloatArray, FloatArray> {
        val n = 12 * SR
        val l = FloatArray(n); val r = FloatArray(n)
        val nl = Lcg(12345L); val nr = Lcg(54321L)
        for (i in 0 until n) {
            val t = i.toDouble() / SR
            val tb = t % 0.5
            val kick = 0.9 * exp(-tb / 0.10) * sin(2 * PI * (46.0 + 70.0 * exp(-tb / 0.03)) * tb)
            val sub = 0.24 * sin(2 * PI * 49.0 * t) + 0.07 * sin(2 * PI * 98.0 * t)
            // saw bass on 8th notes (98 Hz)
            val gate = if ((t % 0.25) < 0.21) 1.0 else 0.0
            var bass = 0.0
            for (k in 1..12) bass += sin(2 * PI * 98.0 * k * t) / k
            bass *= 0.05 * gate
            // wide supersaw chords
            val chordL = sin(2 * PI * 220.0 * t) + 0.7 * sin(2 * PI * 277.2 * t + 0.4) + 0.6 * sin(2 * PI * 329.6 * t + 0.9) + 0.5 * sin(2 * PI * 440.0 * t + 1.3)
            val chordR = sin(2 * PI * 220.6 * t + 0.5) + 0.7 * sin(2 * PI * 277.9 * t + 0.1) + 0.6 * sin(2 * PI * 330.2 * t + 0.3) + 0.5 * sin(2 * PI * 440.7 * t + 1.7)
            val chords = 0.045 * (0.75 + 0.25 * sin(2 * PI * 0.25 * t))
            // voice 0.8 s on / 0.35 s off
            val cyc = t % 1.15
            var voice = 0.0
            if (cyc < 0.80) {
                val env = min(1.0, cyc / 0.03) * min(1.0, (0.80 - cyc) / 0.07)
                voice = 0.115 * env * voiceSample(t, 246.9)
            }
            // snare on beats 2 and 4, hats 8ths
            val sn = if ((t % 1.0) > 0.48 && (t % 1.0) < 0.60) 1.0 else 0.0
            val snare = 0.20 * sn * (nl.next() * exp(-(t % 0.5) / 0.05) + 0.5 * sin(2 * PI * 190.0 * t))
            val hat = if ((t % 0.125) < 0.025) 0.055 * exp(-(t % 0.125) / 0.008) else 0.0
            val ml = kick + sub + bass + chords * 0.045 * chordL + 0.045 * (0.6 * voice) + snare + hat * nl.next()
            val mr = kick + sub + bass + chords * 0.045 * chordR + 0.045 * (0.6 * voice) + snare + hat * nr.next()
            l[i] = ml.toFloat(); r[i] = mr.toFloat()
        }
        // drive 1.7x into a hard clipper at 0.999 (brickwall master)
        var sum = 0.0
        for (i in 0 until n) { sum += l[i].toDouble() * l[i] + r[i].toDouble() * r[i] }
        val curRms = sqrt(sum / (2.0 * n))
        val drive = 0.22 / max(curRms, 1e-9) * 1.7
        for (i in 0 until n) {
            l[i] = (l[i] * drive).coerceIn(-0.999, 0.999).toFloat()
            r[i] = (r[i] * drive).coerceIn(-0.999, 0.999).toFloat()
        }
        return l to r
    }

    /**
     * `bass_drop_voice` — 12 s alternating: 1.5 s bass-only (kick + sub + saw bass) then 1.5 s
     * voice-only (voice phrases + soft pad). Tests that voice is not ducked or cut when the bass
     * comes back, and that no layer alternation is introduced.
     */
    fun bassDropVoice(): Pair<FloatArray, FloatArray> {
        val n = 12 * SR
        val l = FloatArray(n); val r = FloatArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / SR
            val phase = t % 3.0
            var mono = 0.0
            if (phase < 1.5) {
                val tb = phase % 0.5
                mono += 0.55 * exp(-tb / 0.11) * sin(2 * PI * (44.0 + 60.0 * exp(-tb / 0.035)) * tb)
                mono += 0.22 * sin(2 * PI * 48.0 * t)
                if ((phase % 0.25) < 0.21) { var b = 0.0; for (k in 1..10) b += sin(2 * PI * 98.0 * k * t) / k; mono += 0.045 * b }
            } else {
                val cyc = (phase - 1.5) % 0.75
                if (cyc < 0.50) {
                    val env = min(1.0, cyc / 0.03) * min(1.0, (0.50 - cyc) / 0.06)
                    mono += 0.13 * env * voiceSample(t, 233.1)
                }
                mono += 0.05 * (sin(2 * PI * 329.6 * t) + 0.6 * sin(2 * PI * 493.9 * t + 0.3))
            }
            l[i] = mono.toFloat(); r[i] = mono.toFloat()
        }
        normalizePeak(l, r, 0.92)
        return l to r
    }

    /**
     * `dynamic_pop` — 16 s structured track: intro (soft), verse, build-up (rising noise + snare
     * roll), chorus / drop (full, hot) and break / outro. Peak 0.999.
     */
    fun dynamicPop(): Pair<FloatArray, FloatArray> {
        val n = 16 * SR
        val l = FloatArray(n); val r = FloatArray(n)
        val nl = Lcg(777L); val nr = Lcg(888L)
        for (i in 0 until n) {
            val t = i.toDouble() / SR
            val section = when {
                t < 3.0 -> 0
                t < 6.0 -> 1
                t < 8.5 -> 2
                t < 12.5 -> 3
                else -> 4
            }
            val tb = t % 0.5
            var ml = 0.0; var mr = 0.0
            // pad always
            ml += 0.05 * (sin(2 * PI * 261.63 * t) + 0.5 * sin(2 * PI * 392.0 * t + 0.5))
            mr += 0.05 * (sin(2 * PI * 262.4 * t + 0.4) + 0.5 * sin(2 * PI * 392.8 * t + 0.1))
            // voice in every section
            val cyc = t % 1.0
            if (cyc < 0.76) {
                val env = min(1.0, cyc / 0.035) * min(1.0, (0.76 - cyc) / 0.07)
                val v = 0.10 * (if (section == 0) 0.6 else if (section == 4) 0.8 else 1.0) * env * voiceSample(t, 220.0)
                ml += v; mr += v
            }
            if (section >= 1 && section <= 3) {
                val kickAmp = when (section) { 1 -> 0.22; 2 -> 0.35; else -> 0.9 }
                val kick = kickAmp * exp(-tb / 0.11) * sin(2 * PI * (45.0 + 65.0 * exp(-tb / 0.03)) * tb)
                ml += kick; mr += kick
                val bassAmp = when (section) { 1 -> 0.10; 2 -> 0.16; else -> 0.26 }
                val bass = bassAmp * sin(2 * PI * 49.0 * t) + 0.3 * bassAmp * sin(2 * PI * 98.0 * t)
                ml += bass; mr += bass
            }
            if (section == 2) {
                // build-up: rising noise + accelerating snare roll
                val k = ((t - 6.0) / 2.5).coerceIn(0.0, 1.0)
                val roll = if ((t % (0.25 - 0.12 * k)) < 0.045) 1.0 else 0.0
                val sn = roll * (0.12 + 0.25 * k) * exp(-(t % 0.25) / 0.03)
                ml += sn * nl.next() * 0.7 + 0.06 * k * sin(2 * PI * (300.0 + 900.0 * k) * t)
                mr += sn * nr.next() * 0.7 + 0.06 * k * sin(2 * PI * (305.0 + 900.0 * k) * t + 0.5)
            }
            if (section == 3) {
                val chordL = sin(2 * PI * 220.0 * t) + 0.7 * sin(2 * PI * 277.2 * t + 0.4) + 0.6 * sin(2 * PI * 329.6 * t + 0.9)
                val chordR = sin(2 * PI * 220.6 * t + 0.5) + 0.7 * sin(2 * PI * 277.9 * t + 0.1) + 0.6 * sin(2 * PI * 330.2 * t + 0.3)
                ml += 0.045 * chordL; mr += 0.045 * chordR
                if ((t % 0.125) < 0.025) { val h = 0.06 * exp(-(t % 0.125) / 0.008); ml += h * nl.next(); mr += h * nr.next() }
            }
            l[i] = ml.toFloat(); r[i] = mr.toFloat()
        }
        normalizePeak(l, r, 0.999)
        return l to r
    }

    /**
     * `structured_track` — 36 s synthetic song with a known broad structure, for the v0.29 music
     * analysis engine: intro 0–6 s, verse 6–14 s, build-up 14–18 s, chorus/drop 18–26 s,
     * break 26–30 s, climax 30–36 s. Peak 0.88. The "ground truth" is the generator, not a
     * commercial track.
     */
    fun structuredTrack(): Pair<FloatArray, FloatArray> {
        val n = 36 * SR
        val l = FloatArray(n); val r = FloatArray(n)
        val nl = Lcg(4242L); val nr = Lcg(2424L)
        for (i in 0 until n) {
            val t = i.toDouble() / SR
            val section = when {
                t < 6.0 -> 0
                t < 14.0 -> 1
                t < 18.0 -> 2
                t < 26.0 -> 3
                t < 30.0 -> 4
                else -> 5
            }
            val tb = t % 0.5
            var ml = 0.0; var mr = 0.0
            // pad
            val padA = 0.045 * (sin(2 * PI * 261.63 * t) + 0.5 * sin(2 * PI * 392.0 * t + 0.5) + 0.4 * sin(2 * PI * 523.25 * t + 0.2))
            ml += padA; mr += 0.045 * (sin(2 * PI * 262.5 * t + 0.4) + 0.5 * sin(2 * PI * 392.9 * t + 0.1) + 0.4 * sin(2 * PI * 524.0 * t + 0.7))
            // voice phrases in sections 0,1,3,4,5 (not in the build's last 1.5 s)
            val voiceOn = section != 2 && (t % 1.2) < 0.92
            if (voiceOn) {
                val cyc = t % 1.2
                val env = min(1.0, cyc / 0.04) * min(1.0, (0.92 - cyc) / 0.08)
                val vAmp = when (section) { 0 -> 0.06; 1 -> 0.115; 3 -> 0.12; 4 -> 0.09; else -> 0.12 }
                val v = vAmp * env * voiceSample(t, if (section == 1) 233.1 else 220.0)
                ml += v; mr += v
            }
            // intro chimes
            if (section == 0) {
                val ch = max(0.0, exp(-((t % 2.0) / 0.35))) * sin(2 * PI * 880.0 * t)
                ml += 0.035 * ch; mr += 0.03 * ch
            }
            // drums / bass
            val drums = section == 1 || section == 2 || section == 3 || section == 5
            if (drums) {
                val kickAmp = when (section) { 1 -> 0.28; 2 -> 0.45; 3 -> 0.85; else -> 0.92 }
                val period = if (section == 2) 0.25 else 0.5
                val kb = t % period
                val kick = kickAmp * exp(-kb / 0.11) * sin(2 * PI * (45.0 + 65.0 * exp(-kb / 0.03)) * kb)
                ml += kick; mr += kick
                val bassAmp = when (section) { 1 -> 0.11; 2 -> 0.15; 3 -> 0.24; else -> 0.26 }
                val bass = bassAmp * sin(2 * PI * 49.0 * t) + 0.3 * bassAmp * sin(2 * PI * 98.0 * t)
                ml += bass; mr += bass
                if (section == 3 || section == 5) {
                    val chordL = sin(2 * PI * 220.0 * t) + 0.7 * sin(2 * PI * 277.2 * t + 0.4) + 0.6 * sin(2 * PI * 329.6 * t + 0.9)
                    val chordR = sin(2 * PI * 220.6 * t + 0.5) + 0.7 * sin(2 * PI * 277.9 * t + 0.1) + 0.6 * sin(2 * PI * 330.2 * t + 0.3)
                    ml += 0.04 * chordL; mr += 0.04 * chordR
                    if ((t % 0.125) < 0.025) { val h = 0.055 * exp(-(t % 0.125) / 0.008); ml += h * nl.next(); mr += h * nr.next() }
                    if ((t % 0.5) > 0.25 && (t % 0.5) < 0.38) { val sn = 0.16 * exp(-((t % 0.5) - 0.25) / 0.05); ml += sn * nl.next(); mr += sn * nr.next() }
                }
                if (section == 5 && (t % 0.0625) < 0.012) { val s = 0.035; ml += s * nl.next(); mr += s * nr.next() }
            }
            if (section == 2) {
                val k = ((t - 14.0) / 4.0).coerceIn(0.0, 1.0)
                val roll = if ((t % (0.25 - 0.12 * k)) < 0.045) 1.0 else 0.0
                val sn = roll * (0.12 + 0.28 * k) * exp(-(t % 0.25) / 0.03)
                ml += sn * nl.next() * 0.7 + 0.09 * k * sin(2 * PI * (300.0 + 1100.0 * k) * t)
                mr += sn * nr.next() * 0.7 + 0.09 * k * sin(2 * PI * (304.0 + 1100.0 * k) * t + 0.5)
            }
            l[i] = ml.toFloat(); r[i] = mr.toFloat()
        }
        normalizePeak(l, r, 0.88)
        return l to r
    }

    // ================================================================== real excerpts

    private fun resource(rel: String): File {
        val candidates = listOf(File("src/test/resources/$rel"), File("app/src/test/resources/$rel"))
        for (c in candidates) if (c.exists()) return c
        throw IllegalStateException("Ressource introuvable: $rel")
    }

    fun repoRoot(): File {
        var d: File? = File("").absoluteFile
        while (d != null) {
            if (File(d, "app/src/main/java/com/sonicsphere/core/stage/MusicSpatialStageV029.kt").exists()) return d
            d = d.parentFile
        }
        return File("").absoluteFile
    }

    /** Reads a PCM16/24/32 WAV (mono or stereo) into float arrays. */
    fun readWav(file: File): Triple<FloatArray, FloatArray, Int> {
        val b = file.readBytes()
        var p = 12; var ch = 2; var bits = 16; var rate = 44100; var dataOff = 0; var dataLen = 0
        while (p + 8 <= b.size) {
            val id = String(b, p, 4, Charsets.US_ASCII)
            val len = (b[p + 4].toInt() and 0xFF) or ((b[p + 5].toInt() and 0xFF) shl 8) or ((b[p + 6].toInt() and 0xFF) shl 16) or ((b[p + 7].toInt() and 0xFF) shl 24)
            if (id == "fmt ") {
                ch = (b[p + 10].toInt() and 0xFF) or ((b[p + 11].toInt() and 0xFF) shl 8)
                rate = (b[p + 12].toInt() and 0xFF) or ((b[p + 13].toInt() and 0xFF) shl 8) or ((b[p + 14].toInt() and 0xFF) shl 16) or ((b[p + 15].toInt() and 0xFF) shl 24)
                bits = (b[p + 22].toInt() and 0xFF) or ((b[p + 23].toInt() and 0xFF) shl 8)
            }
            if (id == "data") { dataOff = p + 8; dataLen = len; break }
            p += 8 + len + (len and 1)
        }
        val bytes = bits / 8
        val frames = dataLen / (ch * bytes)
        val l = FloatArray(frames); val r = FloatArray(frames)
        for (i in 0 until frames) {
            for (c in 0 until min(ch, 2)) {
                val off = dataOff + (i * ch + c) * bytes
                val v = when (bits) {
                    16 -> ((b[off].toInt() and 0xFF) or (b[off + 1].toInt() shl 8)).toShort() / 32768f
                    24 -> { val i32 = (b[off].toInt() and 0xFF) or ((b[off + 1].toInt() and 0xFF) shl 8) or (b[off + 2].toInt() shl 16); i32 / 8388608f }
                    else -> { val i32 = (b[off].toInt() and 0xFF) or ((b[off + 1].toInt() and 0xFF) shl 8) or ((b[off + 2].toInt() and 0xFF) shl 16) or (b[off + 3].toInt() shl 24); i32 / 2147483648f }
                }
                if (c == 0) l[i] = v else r[i] = v
            }
            if (ch == 1) r[i] = l[i]
        }
        return Triple(l, r, rate)
    }

    /** 2x linear upsample (same style of real-excerpt preparation as the v0.28 bench). */
    fun upsample2(x: FloatArray): FloatArray {
        val n = x.size
        val out = FloatArray(n * 2)
        for (i in 0 until n) {
            out[2 * i] = x[i]
            out[2 * i + 1] = if (i + 1 < n) (x[i] + x[i + 1]) * 0.5f else x[i]
        }
        return out
    }

    private val realFiles = mapOf(
        "electronic_dense" to "v021/audio/electronic_dense.wav",
        "wide_stereo_electronic" to "v021/audio/wide_stereo_electronic.wav",
        "melancholic_nocturne" to "v021/audio/melancholic_nocturne.wav",
        "dynamic_orchestra" to "v021/audio/dynamic_orchestra.wav",
        "calm_piano" to "v021/audio/calm_piano.wav",
    )

    fun realExcerpt(name: String, maxSeconds: Double = 12.0): Pair<FloatArray, FloatArray> {
        val (l0, r0, _) = readWav(resource(realFiles[name] ?: error("extrait inconnu: $name")))
        val l = upsample2(l0); val r = upsample2(r0)
        val n = min(l.size, min(r.size, (maxSeconds * SR).toInt()))
        return l.copyOf(n) to r.copyOf(n)
    }

    // ================================================================== WAV output (48 kHz PCM16 stereo)

    fun writeWav(file: File, l: FloatArray, r: FloatArray, from: Int = 0, to: Int = l.size) {
        file.parentFile?.mkdirs()
        val frames = to - from
        BufferedOutputStream(FileOutputStream(file)).use { out ->
            fun le32(v: Int) { out.write(v and 0xFF); out.write((v shr 8) and 0xFF); out.write((v shr 16) and 0xFF); out.write((v shr 24) and 0xFF) }
            fun le16(v: Int) { out.write(v and 0xFF); out.write((v shr 8) and 0xFF) }
            out.write("RIFF".toByteArray()); le32(36 + frames * 4); out.write("WAVE".toByteArray())
            out.write("fmt ".toByteArray()); le32(16); le16(1); le16(2); le32(SR); le32(SR * 4); le16(4); le16(16)
            out.write("data".toByteArray()); le32(frames * 4)
            for (i in from until to) {
                val a = (l[i].coerceIn(-1f, 1f) * 32767f).toInt(); val b = (r[i].coerceIn(-1f, 1f) * 32767f).toInt()
                le16(a); le16(b)
            }
        }
    }
}
