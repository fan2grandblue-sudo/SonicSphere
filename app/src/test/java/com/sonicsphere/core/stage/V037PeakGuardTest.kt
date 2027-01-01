package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.dsp.Biquad
import com.sonicsphere.core.dsp.FilterType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v0.37 — Priority P0 Peak Guard causal investigation (diagnostic bench only).
 *
 * Configurations on the same input at the same level:
 *   A — reference: original music, no treatment, no Peak Guard.
 *   B — Peak Guard alone: TruePeakGuardV037 on the original music.
 *   C — spatialisation with Peak Guard OFF (V0.36 stage pre-guard output, fixed directive).
 *   D — full V0.36 chain: V0.36 stage with its full-band TruePeakGuardV036.
 *   E — full V0.37 chain: V0.37 stage (bass-bus look-ahead limiter before recombination + full-band guard).
 *
 * Input is synthetic (voice + kick + sustained bass); no original song is present in the repo and
 * no listening claim is made. Every row/curve is a real render. JVM desktop only.
 */
class V037PeakGuardTest {
    private val sr = 48000
    private val block = 256
    private fun f(v: Double, d: Int = 3) = String.format(Locale.ROOT, "%.${d}f", v)

    private fun directive() = SpatialDirectiveV035(
        style = AtmosphereStyle.CINEMATIC, active = true, orbitMix = 0.70f, wideMix = 0.50f, airMix = 0.20f,
        azimuth = 0.35f, azimuthHigh = -0.25f, azimuthAir = 0.20f, distance = 0.35f, elevation = 0.10f,
        width = 0.60f, air = 0.45f, reflections = 0.40f, reverbDb = -18f, sideBoostDb = 5.0f,
        protectVoice = true, components = SpatialDirectiveV035.COMPONENT_ALL, neutral = false,
    )

    private fun signal(seconds: Double = 10.0): Pair<FloatArray, FloatArray> {
        val n = (seconds * sr).toInt()
        val l = FloatArray(n); val r = FloatArray(n)
        var next = 0
        for (i in 0 until n) {
            if (i == next) next += (0.5 * sr).toInt()
            val ti = i - (next - (0.5 * sr).toInt())
            val t = i.toDouble() / sr
            val tb = ti.toDouble() / sr
            val env = if (ti >= 0 && tb < 0.18) exp(-tb / 0.045) else 0.0
            val sweep = 52.0 + 80.0 * exp(-tb / 0.02)
            val kick = 1.12 * env * sin(2.0 * PI * sweep * tb)
            val bass = 0.30 * sin(2.0 * PI * 55.0 * t)
            // Voice-like formant mix with slow syllables (300–3000 Hz).
            val syl = 0.70 + 0.30 * sin(2.0 * PI * 1.3 * t)
            val voice = syl * (0.22 * sin(2.0 * PI * 620.0 * t) + 0.14 * sin(2.0 * PI * 1180.0 * t) + 0.08 * sin(2.0 * PI * 2350.0 * t))
            l[i] = (kick + bass + voice).toFloat()
            r[i] = (kick + 0.94 * bass + 0.94 * voice + 0.02 * sin(2.0 * PI * 900.0 * t)).toFloat()
        }
        var p = 1e-9
        for (i in 0 until n) { p = maxOf(p, abs(l[i].toDouble())); p = maxOf(p, abs(r[i].toDouble())) }
        val g = (0.995 / p).toFloat()
        for (i in 0 until n) { l[i] *= g; r[i] *= g }
        return l to r
    }

    private class StageRender(
        val outL: FloatArray, val outR: FloatArray,
        val preL: FloatArray, val preR: FloatArray,
        val lowLim: FloatArray,
    )

    private fun runV036(l: FloatArray, r: FloatArray, d: SpatialDirectiveV035): StageRender {
        val n = l.size
        val outL = FloatArray(n); val outR = FloatArray(n)
        val preL = FloatArray(n); val preR = FloatArray(n)
        val stage = MusicSpatialStageV036(sr, 2048)
        val sl = FloatArray(block); val srh = FloatArray(block)
        val snL = FloatArray(block); val snR = FloatArray(block)
        for (b in 0 until n / block) {
            System.arraycopy(l, b * block, sl, 0, block); System.arraycopy(r, b * block, srh, 0, block)
            stage.process(sl, srh, block, d)
            System.arraycopy(sl, 0, outL, b * block, block); System.arraycopy(srh, 0, outR, b * block, block)
            val got = stage.copyPreTruePeakSnapshot(snL, snR)
            for (i in 0 until got) { preL[b * block + i] = snL[i]; preR[b * block + i] = snR[i] }
        }
        return StageRender(outL, outR, preL, preR, FloatArray(n) { 1f })
    }

    private fun runV037(l: FloatArray, r: FloatArray, d: SpatialDirectiveV035): StageRender {
        val n = l.size
        val outL = FloatArray(n); val outR = FloatArray(n)
        val preL = FloatArray(n); val preR = FloatArray(n)
        val lowLim = FloatArray(n) { 1f }
        val stage = MusicSpatialStageV037(sr, 2048)
        val sl = FloatArray(block); val srh = FloatArray(block)
        val snL = FloatArray(block); val snR = FloatArray(block)
        val snG = FloatArray(block)
        for (b in 0 until n / block) {
            System.arraycopy(l, b * block, sl, 0, block); System.arraycopy(r, b * block, srh, 0, block)
            stage.process(sl, srh, block, d)
            System.arraycopy(sl, 0, outL, b * block, block); System.arraycopy(srh, 0, outR, b * block, block)
            val got = stage.copyPreTruePeakSnapshot(snL, snR)
            for (i in 0 until got) { preL[b * block + i] = snL[i]; preR[b * block + i] = snR[i] }
            val gg = stage.copyLowLimiterGainSnapshot(snG)
            for (i in 0 until gg) lowLim[b * block + i] = snG[i]
        }
        return StageRender(outL, outR, preL, preR, lowLim)
    }

    private fun runGuard(l: FloatArray, r: FloatArray): Pair<FloatArray, FloatArray> {
        val n = l.size
        val outL = FloatArray(n); val outR = FloatArray(n)
        val g = TruePeakGuardV037(sr)
        val sl = FloatArray(block); val srh = FloatArray(block)
        for (b in 0 until n / block) {
            System.arraycopy(l, b * block, sl, 0, block); System.arraycopy(r, b * block, srh, 0, block)
            g.process(sl, srh, block)
            System.arraycopy(sl, 0, outL, b * block, block); System.arraycopy(srh, 0, outR, b * block, block)
        }
        return outL to outR
    }

    /** Gain curve of a guarded output G relative to its unguarded input U, shift = guard latency. */
    private fun guardGainDb(gL: FloatArray, gR: FloatArray, uL: FloatArray, uR: FloatArray, shift: Int): FloatArray {
        val n = minOf(gL.size, gR.size)
        val db = FloatArray(n) { 0f }
        for (i in shift until n) {
            val ul = uL[i - shift]; val ur = uR[i - shift]
            val ref = maxOf(abs(ul), abs(ur))
            val gl = gL[i]; val gr = gR[i]
            val out = if (abs(ul) >= abs(ur)) gl else gr
            var g = 1f
            if (ref > 0.02f) g = (out / (if (abs(ul) >= abs(ur)) ul else ur)).coerceIn(0.3f, 1.05f)
            db[i] = 20f * log10(g.coerceAtLeast(1e-3f))
        }
        return db
    }

    private class GuardStats(
        val maxRedDb: Double, val meanNegDb: Double, val activePct: Double, val triggerRuns: Int,
        val meanRecoveryMs: Double, val bassGrCorr: Double,
    )

    private fun guardStats(gainDb: FloatArray, l: FloatArray, r: FloatArray): GuardStats {
        var minDb = 0.0; var sumNeg = 0.0; var nNeg = 0; var activeSamples = 0; var runs = 0
        var inRun = false; var runStart = 0
        val recoveries = ArrayList<Double>()
        for (i in gainDb.indices) {
            val d = gainDb[i].toDouble()
            if (d < minDb) minDb = d
            if (d < -0.05) { sumNeg += d; nNeg++; activeSamples++ }
            if (d < -0.15) {
                if (!inRun) { inRun = true; runStart = i; runs++ }
            } else if (inRun) {
                inRun = false
                var j = i
                while (j < gainDb.size && gainDb[j] > -0.10f) j++
                recoveries += (j - runStart).toDouble() * 1000.0 / sr
            }
        }
        // Correlation between bass energy (per 10 ms) and negative gain reduction (per 10 ms).
        val hop = sr / 100
        val lpL = Biquad(); lpL.set(FilterType.LOWPASS, sr, 180f)
        val lpR = Biquad(); lpR.set(FilterType.LOWPASS, sr, 180f)
        val bassE = ArrayList<Double>(); val grE = ArrayList<Double>()
        var bAcc = 0.0; var gAcc = 0.0; var c = 0
        for (i in l.indices) {
            val bl = lpL.process(l[i]); val br = lpR.process(r[i])
            bAcc += bl.toDouble() * bl + br.toDouble() * br
            gAcc += -gainDb[i].toDouble()
            c++
            if (c == hop) {
                bassE += 10.0 * log10(bAcc / (2.0 * c) + 1e-12)
                grE += gAcc / c
                bAcc = 0.0; gAcc = 0.0; c = 0
            }
        }
        fun corr(a: List<Double>, b: List<Double>): Double {
            val n = minOf(a.size, b.size); if (n < 3) return 0.0
            val ma = a.take(n).average(); val mb = b.take(n).average()
            var sab = 0.0; var saa = 0.0; var sbb = 0.0
            for (i in 0 until n) { val da = a[i] - ma; val db = b[i] - mb; sab += da * db; saa += da * da; sbb += db * db }
            return if (saa > 1e-12 && sbb > 1e-12) sab / sqrt(saa * sbb) else 0.0
        }
        val meanRec = if (recoveries.isEmpty()) 0.0 else recoveries.average()
        return GuardStats(minDb, if (nNeg > 0) sumNeg / nNeg else 0.0, 100.0 * activeSamples / gainDb.size,
            runs, meanRec, corr(bassE, grE))
    }

    private fun align(l: FloatArray, r: FloatArray, delay: Int, n: Int): Pair<FloatArray, FloatArray> {
        val ol = FloatArray(n); val or = FloatArray(n)
        for (i in 0 until n) { ol[i] = l[i + delay]; or[i] = r[i + delay] }
        return ol to or
    }

    private fun steadyStep(l: FloatArray, r: FloatArray, oL: FloatArray, oR: FloatArray): Double {
        val n = minOf(l.size, r.size, oL.size, oR.size)
        return V029TestSupport.stability(l.copyOfRange(sr, n), r.copyOfRange(sr, n), oL.copyOfRange(sr, n), oR.copyOfRange(sr, n)).voiceStepMax
    }

    private fun writeWav(dir: File, name: String, l: FloatArray, r: FloatArray, maxSeconds: Int = 10) {
        val n = minOf(l.size, r.size, maxSeconds * sr)
        val rms = V029TestSupport.stereoRms(l, r, 0, n); val peak = V029TestSupport.peakOf(l, r, 0, n)
        if (rms < 1e-9) return
        var gain = 0.10 / rms; if (peak * gain > 0.98) gain = 0.98 / peak
        V029TestSupport.writeWav(File(dir, name), FloatArray(n) { (l[it] * gain).toFloat() }, FloatArray(n) { (r[it] * gain).toFloat() })
    }

    @Test
    fun peakGuardCausalComparisonConfigurationsAtoE() {
        val root = V029TestSupport.repoRoot()
        val outDir = File(root, "docs/measurements/v037"); val wavDir = File(outDir, "wav"); wavDir.mkdirs(); outDir.mkdirs()
        val (l, r) = signal(10.0)
        val n = l.size
        val d = directive()
        val oC = runV036(l, r, d)   // spatialisation, peak guard OFF (pre-guard V0.36)
        val oD = oC                   // full V0.36 = pre-guard + TruePeakGuardV036
        val oE = runV037(l, r, d)    // full V0.37 (pre-guard + low-band limiter + TruePeakGuardV037)
        // Configuration D full V0.36 output is exactly oC.outL/outR; configuration C output is its pre-guard tap.
        val outA = l to r
        val outB = runGuard(l, r)
        val outC = oC.preL to oC.preR
        val outD = oC.outL to oC.outR
        val outE = oE.outL to oE.outR

        // Voice/bass metrics on the time-aligned signal (skip 1 s for filters/latency insertion).
        val alignA = 0; val alignB = TruePeakGuardV037.OUT_DELAY; val alignC = 64; val alignD = 64 + TruePeakGuardV037.OUT_DELAY; val alignE = alignD
        val inVoice = V034TestSupport.bandStats(l, r, 400.0, 3000.0)
        val inBass = V034TestSupport.bandStats(l, r, 60.0, 180.0)
        val inSub = V034TestSupport.bandStats(l, r, 20.0, 60.0)

        // Guard gain curves for the causal correlation.
        val gainB = guardGainDb(outB.first, outB.second, l, r, TruePeakGuardV037.OUT_DELAY)
        val gainD = guardGainDb(outD.first, outD.second, outC.first, outC.second, TruePeakGuardV036.OUT_DELAY)
        val gainE = guardGainDb(outE.first, outE.second, oE.preL, oE.preR, TruePeakGuardV037.OUT_DELAY)
        val lowLimDb = FloatArray(n) { i -> 20f * log10(oE.lowLim[i].coerceAtLeast(1e-3f)) }

        val statsB = guardStats(gainB, l, r)
        val statsD = guardStats(gainD, l, r)
        val statsE = guardStats(gainE, l, r)
        val lowLimStats = guardStats(lowLimDb, l, r)

        val header = "config,description,voice_delta_db,voice_step_steady_db,voice_p05_db,bass_delta_db,sub_delta_db," +
            "true_peak_est,max_peak,hard_clip,guard_max_red_db,guard_mean_red_db,guard_active_pct,guard_trigger_runs," +
            "guard_recovery_ms,bass_gr_corr,low_lim_active_pct,low_lim_max_red_db,goal_lo_lim_active_pct"
        val rows = ArrayList<String>()
        fun row(name: String, desc: String, out: Pair<FloatArray, FloatArray>, delay: Int, stats: GuardStats, lowLimPct: Double, lowLimMax: Double) {
            val nn = minOf(n - delay, n) - sr
            val ol = FloatArray(nn) { out.first[it + delay + sr] }; val or = FloatArray(nn) { out.second[it + delay + sr] }
            val il = FloatArray(nn) { l[it + sr] }; val ir = FloatArray(nn) { r[it + sr] }
            val v = V034TestSupport.bandStats(ol, or, 400.0, 3000.0)
            val b = V034TestSupport.bandStats(ol, or, 60.0, 180.0)
            val s = V034TestSupport.bandStats(ol, or, 20.0, 60.0)
            val steady = steadyStep(l, r, out.first, out.second)
            val tp = V034TestSupport.truePeak(out.first.copyOfRange(delay, n), out.second.copyOfRange(delay, n))
            val st = V029TestSupport.stability(il, ir, ol, or)
            rows += listOf(
                name, desc, f(v.rmsDb - inVoice.rmsDb), f(steady), f(st.voiceP05), f(b.rmsDb - inBass.rmsDb),
                f(s.rmsDb - inSub.rmsDb), f(tp, 4), f(st.maxPeak, 4), st.hardClipSamples.toString(),
                f(stats.maxRedDb), f(stats.meanNegDb), f(stats.activePct, 1), stats.triggerRuns.toString(),
                f(stats.meanRecoveryMs, 1), f(stats.bassGrCorr), f(lowLimPct, 1), f(lowLimMax), "0",
            ).joinToString(",")
        }
        row("A_reference", "original music / no treatment / no peak guard", outA, alignA,
            GuardStats(0.0, 0.0, 0.0, 0, 0.0, 0.0), 0.0, 0.0)
        row("B_peak_guard_only", "TruePeakGuardV037 alone on original music", outB, alignB, statsB, 0.0, 0.0)
        row("C_spatial_no_guard", "V0.36 spatial stage / Peak Guard disabled (pre-guard tap)", outC, alignC,
            GuardStats(0.0, 0.0, 0.0, 0, 0.0, 0.0), 0.0, 0.0)
        row("D_full_v036", "full V0.36 chain (full-band TruePeakGuardV036)", outD, alignD, statsD, 0.0, 0.0)
        row("E_full_v037", "full V0.37 chain (low-band look-ahead limiter + final guard)", outE, alignE, statsE,
            lowLimStats.activePct, lowLimStats.maxRedDb)
        File(outDir, "peak_guard_ab_v037.csv").writeText(header + "\n" + rows.joinToString("\n") + "\n")

        // Timeline of the representative signal (10 ms resolution) for the chart: bass energy, voice
        // energy, both guards' gain and low-band limiter gain + triggers.
        val hop = sr / 100
        val lpL = Biquad(); lpL.set(FilterType.LOWPASS, sr, 180f)
        val lpR = Biquad(); lpR.set(FilterType.LOWPASS, sr, 180f)
        val vhL = Biquad(); vhL.set(FilterType.HIGHPASS, sr, 400f)
        val vlL = Biquad(); vlL.set(FilterType.LOWPASS, sr, 3000f)
        val vhR = Biquad(); vhR.set(FilterType.HIGHPASS, sr, 400f)
        val vlR = Biquad(); vlR.set(FilterType.LOWPASS, sr, 3000f)
        val tlHeader = "time_ms,bass_rms_db,voice_rms_db,low_lim_gain_db,tp_guard_gain_db_v036,tp_guard_gain_db_v037,trigger_v036,trigger_v037"
        val tl = ArrayList<String>()
        var bAcc = 0.0; var vAcc = 0.0; var g36 = 0.0; var g37 = 0.0; var gLow = 0.0; var c = 0
        val outDshift = alignD; val outEshift = alignE
        for (i in 0 until n) {
            // Bass and voice envelopes measured on the unguarded spatial output C (what the guard sees).
            val cl = outC.first.getOrElse(i) { 0f }; val cr = outC.second.getOrElse(i) { 0f }
            val bl = lpL.process(cl); val br = lpR.process(cr)
            val vL = vlL.process(vhL.process(cl)); val vR = vlR.process(vhR.process(cr))
            bAcc += bl.toDouble() * bl + br.toDouble() * br
            vAcc += vL.toDouble() * vL + vR.toDouble() * vR
            // D output delayed by 135 relative to C: at stream time i, D's current sample corresponds to C[i-135].
            val dIdx = i + 135
            if (dIdx < n) g36 += gainD[dIdx]; if (dIdx < n) g37 += gainE[dIdx]
            gLow += lowLimDb[i]
            c++
            if (c == hop) {
                val tMs = (i + 1) * 1000.0 / sr
                val bDb = 10.0 * log10(bAcc / (2.0 * c) + 1e-12)
                val vDb = 10.0 * log10(vAcc / (2.0 * c) + 1e-12)
                val gg36 = g36 / c; val gg37 = g37 / c; val gl = gLow / c
                if (tMs <= 6000.0) {
                    tl += listOf(f(tMs, 1), f(bDb, 2), f(vDb, 2), f(gl, 3), f(gg36, 3), f(gg37, 3),
                        if (gg36 < -0.10) "1" else "0", if (gg37 < -0.02) "1" else "0").joinToString(",")
                }
                bAcc = 0.0; vAcc = 0.0; g36 = 0.0; g37 = 0.0; gLow = 0.0; c = 0
            }
        }
        File(outDir, "peak_guard_timeline_v037.csv").writeText(tlHeader + "\n" + tl.joinToString("\n") + "\n")
        writeWav(wavDir, "pg_original.wav", l, r)
        writeWav(wavDir, "pg_A_reference.wav", outA.first, outA.second)
        writeWav(wavDir, "pg_B_peak_guard_only.wav", outB.first, outB.second)
        writeWav(wavDir, "pg_C_spatial_no_guard.wav", outC.first, outC.second)
        writeWav(wavDir, "pg_D_full_v036.wav", outD.first, outD.second)
        writeWav(wavDir, "pg_E_full_v037.wav", outE.first, outE.second)

        val byName = rows.map { it.split(",") }.associateBy { it[0] }
        println("PG_AB " + rows.joinToString("\n"))
        println("PG_LOWLIM active=%.1f maxRed=%.2f corr=%.3f".format(lowLimStats.activePct, lowLimStats.maxRedDb, lowLimStats.bassGrCorr))
        // ---- causal assertions
        // B alone shows that a full-band guard triggered by bass energy reduces the whole spectrum.
        assertTrue("B garde seul : corrélation énergie basse / réduction > 0.18 (%.3f)".format(statsB.bassGrCorr), statsB.bassGrCorr > 0.18)
        assertTrue("D chaîne complète : corrélation énergie basse / réduction > 0.30 (%.3f)".format(statsD.bassGrCorr), statsD.bassGrCorr > 0.30)
        // V0.37 reduces full-band guard activity and voice pumping while keeping bass and true peak.
        assertTrue("V0.37 garde plein bande moins actif que V0.36 (%.1f%% < %.1f%%)".format(statsE.activePct, statsD.activePct),
            statsE.activePct < statsD.activePct)
        assertTrue("V0.37 réduction max garde ≤ V0.36 (%.2f ≤ %.2f)".format(statsE.maxRedDb, statsD.maxRedDb), statsE.maxRedDb >= -1e-9 || abs(statsE.maxRedDb) <= abs(statsD.maxRedDb) + 0.1)
        val eRow = byName["E_full_v037"]!!
        val dRow = byName["D_full_v036"]!!
        assertTrue("V0.37 voix moins modulée que V0.36 (%.3f ≤ %.3f)".format(eRow[3].toDouble(), dRow[3].toDouble()),
            eRow[3].toDouble() <= dRow[3].toDouble() + 0.05)
        assertTrue("V0.37 voix ≥ V0.36 − 0.20 dB (%.3f)".format(eRow[2].toDouble()), eRow[2].toDouble() >= dRow[2].toDouble() - 0.20)
        assertTrue("V0.37 basses ≥ V0.36 − 0.35 dB (%.3f)".format(eRow[5].toDouble()), eRow[5].toDouble() >= dRow[5].toDouble() - 0.30)
        assertTrue("V0.37 true peak ≤ 1.000 (%.4f)".format(eRow[7].toDouble()), eRow[7].toDouble() <= 1.000)
        assertTrue("V0.37 0 hard clip", eRow[9] == "0")
        assertTrue("limiteur basses V0.37 actif", lowLimStats.activePct > 1.0)
        assertEquals("5 configurations", 5, rows.size)
    }

    private fun thdDb(signal: FloatArray, f0: Double): Double {
        val start = signal.size / 4; val count = signal.size / 2
        fun mag(freq: Double): Double {
            var re = 0.0; var im = 0.0
            for (i in 0 until count) {
                val x = signal[start + i].toDouble(); val ph = 2.0 * PI * freq * i / sr
                re += x * kotlin.math.cos(ph); im += x * kotlin.math.sin(ph)
            }
            return sqrt(re * re + im * im) / count
        }
        val fundamental = mag(f0)
        var harm = 0.0
        for (h in 2..6) { val m = mag(f0 * h); harm += m * m }
        return if (fundamental <= 1e-12) -200.0 else 10.0 * log10(harm / (fundamental * fundamental) + 1e-20)
    }

    @Test
    fun peakGuardDistortionAndSustainedBassPreservation() {
        // 1 kHz voice-range tone at 0.96 peak (guard active by construction) through each guard alone.
        val n = sr * 2
        val amp = 0.96
        val tone = FloatArray(n) { (amp * sin(2.0 * PI * 1000.0 * it / sr + PI / 4.0)).toFloat() }
        val g36 = TruePeakGuardV036(sr)
        val g37 = TruePeakGuardV037(sr)
        val a = tone.copyOf(); val b = tone.copyOf(); val c = tone.copyOf(); val d = tone.copyOf()
        for (bl in 0 until n / block) {
            val rL = a.copyOfRange(bl * block, (bl + 1) * block); val rR = b.copyOfRange(bl * block, (bl + 1) * block)
            g36.process(rL, rR, block)
            System.arraycopy(rL, 0, a, bl * block, block); System.arraycopy(rR, 0, b, bl * block, block)
            val rL2 = c.copyOfRange(bl * block, (bl + 1) * block); val rR2 = d.copyOfRange(bl * block, (bl + 1) * block)
            g37.process(rL2, rR2, block)
            System.arraycopy(rL2, 0, c, bl * block, block); System.arraycopy(rR2, 0, d, bl * block, block)
        }
        val delay = TruePeakGuardV037.OUT_DELAY
        val tail36 = a.copyOfRange(delay + 4800, n)
        val tail37 = c.copyOfRange(delay + 4800, n)
        val thd36 = thdDb(tail36, 1000.0)
        val thd37 = thdDb(tail37, 1000.0)
        println("PG_DISTORTION thd36=%.2f dB thd37=%.2f dB".format(thd36, thd37))
        assertTrue("THD V0.37 ≤ −40 dB (%.2f)".format(thd37), thd37 <= -40.0)
        assertTrue("THD V0.37 pas pire que V0.36 + 6 dB (%.2f vs %.2f)".format(thd37, thd36), thd37 <= thd36 + 6.0)

        // Sustained bass tone (55 Hz, 0.80 peak) through the full V0.37 stage: the low-band limiter
        // must not reduce a loud but steady bass globally (crest gate).
        val nb = sr * 6
        val bl = FloatArray(nb) { (0.80 * sin(2.0 * PI * 55.0 * it / sr)).toFloat() }
        val br = FloatArray(nb) { (0.76 * sin(2.0 * PI * 55.0 * it / sr)).toFloat() }
        val dir = directive().copy(azimuth = 0f, azimuthHigh = 0f, azimuthAir = 0f)
        val st = MusicSpatialStageV037(sr, 2048)
        val oL = FloatArray(nb); val oR = FloatArray(nb)
        val sl = FloatArray(block); val srh = FloatArray(block)
        for (bb in 0 until nb / block) {
            System.arraycopy(bl, bb * block, sl, 0, block); System.arraycopy(br, bb * block, srh, 0, block)
            st.process(sl, srh, block, dir)
            System.arraycopy(sl, 0, oL, bb * block, block); System.arraycopy(srh, 0, oR, bb * block, block)
        }
        val inB = V034TestSupport.bandStats(bl, br, 40.0, 90.0)
        val outB = V034TestSupport.bandStats(oL, oR, 40.0, 90.0)
        val delta = outB.rmsDb - inB.rmsDb
        println("PG_SUSTAINED_BASS delta=%.3f dB lowLimPct=%.1f lowLimMin=%.2f".format(delta, st.lowLimiterActivePct(), st.lowLimiterMaxRedDb()))
        assertTrue("basse tenue non réduite globalement (Δ %.3f dB ≥ −0.35)".format(delta), delta >= -0.35)
        assertTrue("TP ≤ 1.0", V034TestSupport.truePeak(oL, oR) <= 1.000)
    }
}
