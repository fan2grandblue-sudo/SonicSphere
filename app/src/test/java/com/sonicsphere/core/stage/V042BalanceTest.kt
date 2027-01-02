package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.dsp.Biquad
import com.sonicsphere.core.dsp.FilterType
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v0.41 stereo-focus bench (synthetic + shared historical fixtures, JVM desktop only).
 * Measures A (source pan), B (engine bias) and C (intentional movement). No listening claim.
 */
class V042BalanceTest {
    private val sr = 48000
    private val block = 256
    private fun f(v: Double, d: Int = 3) = String.format(Locale.ROOT, "%.${d}f", v)

    private fun directive(style: AtmosphereStyle, spatialLevel: String): SpatialDirectiveV035 {
        val base = when (style) {
            AtmosphereStyle.DIRECTOR -> SpatialDirectiveV035(style = style, active = true, orbitMix = 0.50f, wideMix = 0.30f, airMix = 0.06f,
                distance = 0.34f, width = 0.80f, air = 0.42f, reflections = 0.40f, reverbDb = -18f, sideBoostDb = 3.0f,
                protectVoice = true, components = SpatialDirectiveV035.COMPONENT_ALL, neutral = false)
            AtmosphereStyle.CINEMATIC -> SpatialDirectiveV035(style = style, active = true, orbitMix = 0.86f, wideMix = 0.52f, airMix = 0.28f,
                distance = 0.55f, width = 0.96f, air = 0.80f, reflections = 0.80f, reverbDb = -16f, sideBoostDb = 6.8f,
                protectVoice = true, components = SpatialDirectiveV035.COMPONENT_ALL, neutral = false)
            else -> SpatialDirectiveV035(style = style, active = true, orbitMix = 0.80f, wideMix = 0.46f, airMix = 0.32f,
                distance = 0.60f, width = 0.90f, air = 0.74f, reflections = 0.78f, reverbDb = -15f, sideBoostDb = 6.2f,
                protectVoice = true, components = SpatialDirectiveV035.COMPONENT_ALL, neutral = false)
        }
        return when (spatialLevel) {
            "off" -> base.copy(orbitMix = 0f, wideMix = 0f, airMix = 0f, sideBoostDb = 0f, reverbDb = -60f,
                components = 0, azimuth = 0f, azimuthHigh = 0f, azimuthAir = 0f)
            "light" -> base.copy(orbitMix = base.orbitMix * 0.40f, wideMix = base.wideMix * 0.40f, airMix = base.airMix * 0.40f,
                sideBoostDb = base.sideBoostDb * 0.40f)
            else -> base
        }
    }

    private fun allSignals(): LinkedHashMap<String, Pair<FloatArray, FloatArray>> {
        val out = LinkedHashMap<String, Pair<FloatArray, FloatArray>>()
        out.putAll(V034TestSupport.balanceSignals())
        val soft = out["pan_left_soft"]!!
        out["pan_right_soft"] = soft.second to soft.first
        val n6 = 6 * sr
        val c = out["centered"]!!.first
        // pronounced soft pans (≈ ±12 dB)
        val pl = FloatArray(n6); val pr = FloatArray(n6)
        val pl2 = FloatArray(n6); val pr2 = FloatArray(n6)
        for (i in 0 until n6) { pl[i] = c[i]; pr[i] = c[i] * 0.25f; pl2[i] = c[i] * 0.25f; pr2[i] = c[i] }
        out["pan_left_pronounced"] = pl to pr
        out["pan_right_pronounced"] = pl2 to pr2
        // spectral asymmetry: low tones left, high tones right, equal RMS
        val spL = FloatArray(n6); val spR = FloatArray(n6)
        for (i in 0 until n6) {
            val t = i.toDouble() / sr
            spL[i] = (0.70 * sin(2.0 * PI * 110.0 * t) + 0.50 * sin(2.0 * PI * 220.0 * t + 0.3) + 0.30 * sin(2.0 * PI * 440.0 * t)).toFloat()
            spR[i] = (0.70 * sin(2.0 * PI * 1500.0 * t) + 0.50 * sin(2.0 * PI * 3300.0 * t + 0.5) + 0.30 * sin(2.0 * PI * 5200.0 * t)).toFloat()
        }
        var pL = 0f; var pR = 0f
        for (i in 0 until n6) { pL = max(pL, abs(spL[i])); pR = max(pR, abs(spR[i])) }
        for (i in 0 until n6) { spL[i] *= 0.90f / pL; spR[i] *= 0.90f / pR }
        out["spectral_diff"] = spL to spR
        // bass mostly left / right with centred mids
        val bl = FloatArray(n6); val br = FloatArray(n6); val bl2 = FloatArray(n6); val br2 = FloatArray(n6)
        val voice = FloatArray(n6)
        for (i in 0 until n6) {
            val t = i.toDouble() / sr
            val syl = 0.7 + 0.3 * sin(2.0 * PI * 1.3 * t)
            voice[i] = (syl * (0.26 * sin(2.0 * PI * 660.0 * t) + 0.16 * sin(2.0 * PI * 1320.0 * t) + 0.09 * sin(2.0 * PI * 2640.0 * t))).toFloat()
        }
        for (i in 0 until n6) {
            val t = i.toDouble() / sr
            val bass = 0.34 * sin(2.0 * PI * 82.4 * t) * (0.75 + 0.25 * sin(2.0 * PI * 0.4 * t))
            val midL = 0.55 * c[i]; val midR = 0.55 * c[i]
            bl[i] = (midL + bass).toFloat(); br[i] = midR.toFloat()
            bl2[i] = midL.toFloat(); br2[i] = (midR + bass).toFloat()
        }
        out["bass_left"] = bl to br
        out["bass_right"] = bl2 to br2
        // slightly panned voice with centred instruments
        val vpL = FloatArray(n6); val vpR = FloatArray(n6)
        for (i in 0 until n6) {
            val t = i.toDouble() / sr
            val inst = 0.18 * sin(2.0 * PI * 196.0 * t) + 0.12 * sin(2.0 * PI * 330.0 * t + 0.4)
            vpL[i] = (voice[i] + inst).toFloat(); vpR[i] = (voice[i] * 0.63 + inst).toFloat()
        }
        out["voice_slightly_panned"] = vpL to vpR
        // decorrelated stereo, equal RMS
        val dcL = FloatArray(n6); val dcR = FloatArray(n6)
        var s = 1234567L
        for (i in 0 until n6) {
            s = s * 6364136223846793005L + 1442695040888963407L
            val a = ((s shr 33).toInt() / 2147483648.0).toFloat()
            s = s * 6364136223846793005L + 1442695040888963407L
            val b = ((s shr 33).toInt() / 2147483648.0).toFloat()
            val t = i.toDouble() / sr
            dcL[i] = (0.22 * a + 0.20 * sin(2.0 * PI * 330.0 * t)).toFloat()
            dcR[i] = (0.22 * b + 0.20 * sin(2.0 * PI * 520.0 * t + 0.7)).toFloat()
        }
        out["decorrelated"] = dcL to dcR
        // centred, uncorrelated channels (stereo centre)
        val scL = FloatArray(n6); val scR = FloatArray(n6)
        for (i in 0 until n6) {
            val t = i.toDouble() / sr
            scL[i] = (0.28 * sin(2.0 * PI * 220.0 * t) + 0.18 * sin(2.0 * PI * 660.0 * t) + 0.08 * sin(2.0 * PI * 2400.0 * t)).toFloat()
            scR[i] = (0.28 * sin(2.0 * PI * 277.2 * t + 0.9) + 0.18 * sin(2.0 * PI * 742.0 * t + 0.2) + 0.08 * sin(2.0 * PI * 2800.0 * t)).toFloat()
        }
        out["stereo_center"] = scL to scR
        // partial phase opposition
        val poL = FloatArray(n6); val poR = FloatArray(n6)
        for (i in 0 until n6) {
            val t = i.toDouble() / sr
            val a = 0.35 * sin(2.0 * PI * 220.0 * t) + 0.20 * sin(2.0 * PI * 440.0 * t + 0.3)
            val b = 0.25 * sin(2.0 * PI * 220.0 * t + 0.4) + 0.15 * sin(2.0 * PI * 880.0 * t)
            poL[i] = (a + 0.15 * b).toFloat(); poR[i] = (-0.45 * a + 0.35 * b).toFloat()
        }
        out["partial_phase_opposition"] = poL to poR
        // pan steps (left 3 s, centre 2 s, right 3 s, centre 2 s)
        val n10 = 10 * sr
        val stL = FloatArray(n10); val stR = FloatArray(n10)
        for (i in 0 until n10) {
            val t = i.toDouble() / sr
            val pan = when { t < 3.0 -> -0.80; t < 5.0 -> 0.0; t < 8.0 -> 0.80; else -> 0.0 }
            val ang = (pan + 1.0) * (PI / 4.0)
            val src = c[i % c.size]
            stL[i] = (src * cos(ang) * 1.41421356).toFloat(); stR[i] = (src * sin(ang) * 1.41421356).toFloat()
        }
        out["pan_steps"] = stL to stR
        // fast intentional trajectory (±0.75 at 1.4 Hz)
        val n8 = 8 * sr
        val ftL = FloatArray(n8); val ftR = FloatArray(n8)
        for (i in 0 until n8) {
            val t = i.toDouble() / sr
            val pan = 0.75 * sin(2.0 * PI * 1.4 * t)
            val ang = (pan + 1.0) * (PI / 4.0)
            val src = c[i % c.size]
            ftL[i] = (src * cos(ang) * 1.41421356).toFloat(); ftR[i] = (src * sin(ang) * 1.41421356).toFloat()
        }
        val nC = 8 * sr
        val ciL = FloatArray(nC); val ciR = FloatArray(nC)
        for (i in 0 until nC) {
            val t = i.toDouble() / sr
            val pan = 0.70 * cos(2.0 * PI * 0.35 * t)
            val ang = (pan + 1.0) * (PI / 4.0)
            val src = c[i % c.size]
            ciL[i] = (src * cos(ang) * 1.41421356).toFloat(); ciR[i] = (src * sin(ang) * 1.41421356).toFloat()
        }
        out["circular_trajectory"] = ciL to ciR
        val cvL = FloatArray(nC); val cvR = FloatArray(nC)
        for (i in 0 until nC) {
            val t = i.toDouble() / sr
            val spread = if (t < 4.0) 0.85 * (1.0 - t / 4.0) else 0.85 * ((t - 4.0) / 4.0)
            val a = 0.35 * sin(2.0 * PI * 330.0 * t); val b = 0.35 * sin(2.0 * PI * 550.0 * t + 0.6)
            cvL[i] = (a * (0.35 + 0.65 * spread) + b * (0.65 - 0.35 * spread)).toFloat()
            cvR[i] = (a * (0.65 - 0.35 * spread) + b * (0.35 + 0.65 * spread)).toFloat()
        }
        out["converge_diverge"] = cvL to cvR
        return out
    }

    private fun runStage(l: FloatArray, r: FloatArray, dir: SpatialDirectiveV035, v41: Boolean = true,
                         captureBlocks: Int = 0): Triple<Pair<FloatArray, FloatArray>, StageCaptureV042?, DoubleArray> {
        val n = minOf(l.size, r.size) / block * block
        val stage: Any = if (v41) MusicSpatialStageV042(sr, 2048) else MusicSpatialStageV040(sr, 2048)
        val cap = if (v41 && captureBlocks > 0) (stage as MusicSpatialStageV042).startCaptureV042(captureBlocks) else null
        val oL = FloatArray(n); val oR = FloatArray(n)
        val sl = FloatArray(block); val srh = FloatArray(block)
        val blocks = n / block
        val engBias = DoubleArray(blocks)
        for (b in 0 until blocks) {
            System.arraycopy(l, b * block, sl, 0, block); System.arraycopy(r, b * block, srh, 0, block)
            if (v41) (stage as MusicSpatialStageV042).process(sl, srh, block, dir)
            else (stage as MusicSpatialStageV040).process(sl, srh, block, dir)
            System.arraycopy(sl, 0, oL, b * block, block); System.arraycopy(srh, 0, oR, b * block, block)
            if (v41) {
                val st = stage as MusicSpatialStageV042
                val inL = st.lastInBusL2(); val inR = st.lastInBusR2()
                val outL = st.lastFinalOutL2(); val outR = st.lastFinalOutR2()
                engBias[b] = if (outL + outR > 1e-12) 10.0 * log10((outL + 1e-18) / (outR + 1e-18)) else 0.0
            }
        }
        if (v41) (stage as MusicSpatialStageV042).stopCaptureV042()
        return Triple(oL to oR, cap, engBias)
    }

    private fun bandBalance(l: FloatArray, r: FloatArray, n: Int, splitHz: Float = 1400f): Pair<Double, Double> {
        val hpL = Biquad(); val hpR = Biquad()
        hpL.set(FilterType.HIGHPASS, sr, splitHz); hpR.set(FilterType.HIGHPASS, sr, splitHz)
        var loL = 0.0; var loR = 0.0; var hiL = 0.0; var hiR = 0.0
        for (i in 0 until n) {
            val a = l[i]; val b = r[i]
            val ah = hpL.process(a); val bh = hpR.process(b)
            val al = a - ah; val bl = b - bh
            loL += al.toDouble() * al; loR += bl.toDouble() * bl
            hiL += ah.toDouble() * ah; hiR += bh.toDouble() * bh
        }
        val low = if (loR > 1e-15) 10.0 * log10((loL + 1e-18) / (loR + 1e-18)) else 0.0
        val high = if (hiR > 1e-15) 10.0 * log10((hiL + 1e-18) / (hiR + 1e-18)) else 0.0
        return low to high
    }

    private fun windowedError(inL: FloatArray, inR: FloatArray, outL: FloatArray, outR: FloatArray, skipS: Double = 1.0): DoubleArray {
        val win = (0.25 * sr).toInt(); val hop = (0.125 * sr).toInt()
        val start = (skipS * sr).toInt()
        val n = minOf(inL.size, inR.size, outL.size, outR.size)
        var sum = 0.0; var cnt = 0; var maxAbs = 0.0
        var p = start
        while (p + win <= n) {
            var il = 0.0; var ir = 0.0; var ol = 0.0; var or = 0.0
            for (i in p until p + win) {
                il += inL[i].toDouble() * inL[i]; ir += inR[i].toDouble() * inR[i]
                ol += outL[i].toDouble() * outL[i]; or += outR[i].toDouble() * outR[i]
            }
            if (il > 1e-9 && ir > 1e-9 && ol > 1e-9 && or > 1e-9) {
                val ib = 10.0 * log10(il / ir); val ob = 10.0 * log10(ol / or)
                val e = ob - ib
                sum += abs(e); cnt++; if (abs(e) > maxAbs) maxAbs = abs(e)
            }
            p += hop
        }
        return doubleArrayOf(if (cnt > 0) sum / cnt else 0.0, maxAbs, cnt.toDouble())
    }

    @Test
    fun balanceFocusBenchV042AllSignalsModesLevels() {
        val signals = allSignals()
        val modes = listOf(AtmosphereStyle.DIRECTOR, AtmosphereStyle.CINEMATIC, AtmosphereStyle.DREAMSCAPE)
        val levels = listOf("off", "light", "full")
        assertTrue("banc ≥ 18 signaux", signals.size >= 18)
        val outDir = File(V029TestSupport.repoRoot(), "docs/measurements/v042"); outDir.mkdirs()
        val header = "version,signal,style,spatial_level,in_balance_db,out_balance_db,engine_bias_db,abs_err_db,win_err_mean_db,win_err_max_db," +
            "in_low_bal,out_low_bal,in_high_bal,out_high_bal,rms_delta_db,corr_in,corr_out,side_in_pct,side_out_pct,true_peak,balance_move_mean,learn_weight_mean"
        val rows = ArrayList<String>()
        val perSignal = LinkedHashMap<String, MutableList<RowV41>>()
        for ((name, sig) in signals) {
            val (l, r) = sig
            val n = minOf(l.size, r.size)
            for ((ver, vi) in listOf("v040" to 0, "v041" to 1, "v042" to 2)) for (style in modes) for (level in levels) {
                val dir = directive(style, level)
                val nBlk = minOf(l.size, r.size) / block
                var moveSum = 0.0; var learnSum = 0.0
                val oL = FloatArray(nBlk * block); val oR = FloatArray(nBlk * block)
                val sl = FloatArray(block); val srh = FloatArray(block)
                val st: Any = when (vi) { 0 -> MusicSpatialStageV040(sr, 2048); 1 -> MusicSpatialStageV041(sr, 2048); else -> MusicSpatialStageV042(sr, 2048) }
                for (b in 0 until nBlk) {
                    System.arraycopy(l, b * block, sl, 0, block); System.arraycopy(r, b * block, srh, 0, block)
                    if (vi == 0) (st as MusicSpatialStageV040).process(sl, srh, block, dir)
                    else if (vi == 1) { val s = st as MusicSpatialStageV041; s.process(sl, srh, block, dir); moveSum += s.lastBalanceMove(); learnSum += s.lastLearnWeightBus() }
                    else { val s = st as MusicSpatialStageV042; s.process(sl, srh, block, dir); moveSum += s.lastBalanceMove(); learnSum += s.lastLearnWeightBus() }
                    System.arraycopy(sl, 0, oL, b * block, block); System.arraycopy(srh, 0, oR, b * block, block)
                }
                val inBal = V030TestSupport.balanceDb(l, r, 0, n)
                val outBal = V030TestSupport.balanceDb(oL, oR, 0, n)
                val (inLo, inHi) = bandBalance(l, r, n)
                val (outLo, outHi) = bandBalance(oL, oR, n)
                val errs = windowedError(l, r, oL, oR, skipS = 1.0)
                val inRms = V029TestSupport.stereoRms(l, r, 0, n)
                val outRms = V029TestSupport.stereoRms(oL, oR, 0, n)
                val corrIn = V030TestSupport.correlation(l.copyOf(n), r.copyOf(n))
                val corrOut = V030TestSupport.correlation(oL, oR)
                val wdIn = V034TestSupport.widthSignal(l.copyOf(n), r.copyOf(n), skipS = 0.2)
                val wdOut = V034TestSupport.widthSignal(oL, oR, skipS = 0.5)
                val tp = V034TestSupport.truePeak(oL, oR)
                rows += listOf(ver, name, style.name, level, f(inBal), f(outBal), f(outBal - inBal), f(abs(outBal - inBal)),
                    f(errs[0]), f(errs[1]), f(inLo), f(outLo), f(inHi), f(outHi),
                    f(20.0 * log10((outRms + 1e-12) / (inRms + 1e-12))), f(corrIn), f(corrOut),
                    f(wdIn.sideMeanPct, 2), f(wdOut.sideMeanPct, 2), f(tp, 4),
                    f(moveSum / nBlk, 4), f(learnSum / nBlk, 4)).joinToString(",")
                assertTrue("$ver $name $style $level sortie finie", oL.all { it.isFinite() } && oR.all { it.isFinite() })
                if (vi > 0) assertTrue("$ver $name $style $level true peak ≤ 1.000 ($tp)", tp <= 1.000) else assertTrue("v040 $name $style $level TP ≤ 1.0005 ($tp)", tp <= 1.0005)
            }
        }
        File(outDir, "balance_focus_v042.csv").writeText(header + "\n" + rows.joinToString("\n") + "\n")
        val allParsed = rows.map { it.split(",") }
        val idx = header.split(",").withIndex().associate { it.value to it.index }
        val parsed = allParsed.filter { it[idx["version"]!!] == "v042" }
        val parsed40 = allParsed.filter { it[idx["version"]!!] == "v040" }
        val parsed41 = allParsed.filter { it[idx["version"]!!] == "v041" }
        fun col(row: List<String>, k: String) = row[idx[k]!!].toDouble()
        // Individual steady signals, all modes: engine bias must stay small (not hidden by averages).
        val steady = listOf("centered", "stereo_center", "pan_left_soft", "pan_right_soft", "pan_left_pronounced",
            "pan_right_pronounced", "pan_left_hard", "pan_right_hard", "spectral_diff", "bass_left", "bass_right",
            "voice_center_inst_off", "voice_offcenter_instruments", "voice_slightly_panned", "decorrelated",
            "correlated_strong", "partial_phase_opposition")
        val problems = ArrayList<String>()
        var worst = 0.0; var worstName = ""
        for (row in parsed) {
            val sig = row[idx["signal"]!!]; val style = row[idx["style"]!!]; val level = row[idx["spatial_level"]!!]
            if (sig !in steady) continue
            val e = col(row, "win_err_mean_db"); val mx = col(row, "win_err_max_db")
            if (e > worst) { worst = e; worstName = "$sig $style $level" }
            val inB = col(row, "in_balance_db"); val outB = col(row, "out_balance_db")
            // No recentring of intentional pans: sign kept and at least 85% magnitude on hard pans.
            if (abs(inB) >= 5.0 && inB * outB <= 0f) problems += "$sig $style $level recentré ($inB -> $outB)"
            // Hard pan (one channel exactly silent -> infinite input balance): wet spatial
            // layers intentionally add some opposite-ear energy, so the finite output balance
            // must still stay clearly hard-panned (≥ 12 dB) with the same sign.
            if (abs(inB) >= 40.0 && abs(outB) < 12.0) problems += "$sig $style $level pan dur affaibli ($inB -> $outB)"
            else if (abs(inB) in 5.0..40.0 && abs(outB) < 0.85 * abs(inB)) problems += "$sig $style $level pan réduit ($inB -> $outB)"
            if (e > 1.20) problems += "$sig $style $level errMoy %.3f > 1.20".format(e)
            if (mx > 2.50) problems += "$sig $style $level errMax %.3f > 2.50".format(mx)
            if (level == "off" && e > 0.60) problems += "$sig $style off err %.3f > 0.60".format(e)
        }
        println("BAL41 worst steady errMean=%.3f dB (%s)".format(worst, worstName))
        for (style in modes) for (level in levels) {
            val sub = parsed.filter { it[idx["style"]!!] == style.name && it[idx["spatial_level"]!!] == level && it[idx["signal"]!!] in steady }
            val sub40 = parsed40.filter { it[idx["style"]!!] == style.name && it[idx["spatial_level"]!!] == level && it[idx["signal"]!!] in steady }
            val meanErr = sub.sumOf { col(it, "win_err_mean_db") } / sub.size
            val meanAbs = sub.sumOf { abs(col(it, "engine_bias_db")) } / sub.size
            val maxErr = sub.maxOf { col(it, "win_err_mean_db") }
            val meanErr40 = sub40.sumOf { col(it, "win_err_mean_db") } / sub40.size
            println("BAL41 %-10s %-5s errMean=%.3f (v040 %.3f) errMaxInd=%.3f v040MaxInd=%.3f |bias|mean40=%.3f dB".format(
                style.name, level, meanErr, meanErr40, maxErr, sub40.maxOf { col(it, "win_err_mean_db") },
                parsed40.filter { it[idx["version"]!!] == "v040" && it[idx["style"]!!] == style.name && it[idx["spatial_level"]!!] == level && it[idx["signal"]!!] in steady }.sumOf { abs(col(it, "engine_bias_db")) } / sub40.size))
            if (level == "full") assertTrue("V0.42 améliore la moyenne %s full (%.3f ≤ %.3f)".format(style.name, meanErr, meanErr40 + 0.02), meanErr <= meanErr40 + 0.02)
        }
        assertTrue("cas individuels: " + problems.take(12).joinToString("; "), problems.isEmpty())
        // Time-varying source pans: output keeps following A (dry exact + engine neutral).
        val evolving = allParsed.filter { it[idx["version"]!!] == "v042" && (it[idx["signal"]!!] in listOf("pan_steps", "stereo_movement", "circular_trajectory", "converge_diverge")) }
        for (row in evolving) {
            val e = col(row, "win_err_mean_db"); val mx = col(row, "win_err_max_db")
            println("BAL41 EVOL %s %-10s %-5s errMean=%.3f errMax=%.3f out=%+.2f in=%+.2f".format(
                row[idx["signal"]!!], row[idx["style"]!!], row[idx["spatial_level"]!!], e, mx, col(row, "out_balance_db"), col(row, "in_balance_db")))
            if (row[idx["spatial_level"]!!] == "off") assertTrue("%s %s off suit le panoramique source (err %.3f ≤ 0.60)".format(row[idx["signal"]!!], row[idx["style"]!!], e), e <= 0.60)
        }
        val ev40 = parsed40.filter { it[idx["signal"]!!] == "stereo_movement" && it[idx["spatial_level"]!!] == "full" }
        val ev41 = parsed.filter { it[idx["signal"]!!] == "stereo_movement" && it[idx["spatial_level"]!!] == "full" }
        val mean40 = ev40.sumOf { col(it, "win_err_mean_db") } / ev40.size
        val mean41 = ev41.sumOf { col(it, "win_err_mean_db") } / ev41.size
        val max40 = ev40.maxOf { col(it, "win_err_mean_db") }
        val max41 = ev41.maxOf { col(it, "win_err_mean_db") }
        println("BAL41 EVOL_AGG stereo_movement full mean v040=%.3f v042=%.3f maxInd v040=%.3f v042=%.3f".format(mean40, mean41, max40, max41))
        assertTrue("trajectoire rapide: moyenne V0.42 ≤ V0.40 (%.3f vs %.3f)".format(mean41, mean40), mean41 <= mean40)
        assertTrue("trajectoire rapide: pire mode V0.42 ≤ V0.40 (%.3f vs %.3f)".format(max41, max40), max41 <= max40)
        val steps40 = parsed40.filter { it[idx["signal"]!!] == "pan_steps" && it[idx["spatial_level"]!!] == "full" }.map { col(it, "win_err_mean_db") }.average()
        val steps41 = parsed.filter { it[idx["signal"]!!] == "pan_steps" && it[idx["spatial_level"]!!] == "full" }.map { col(it, "win_err_mean_db") }.average()
        println("BAL41 EVOL_AGG pan_steps full mean v040=%.3f v042=%.3f".format(steps40, steps41))
    }

    @Test
    fun balanceStagesCaptureAndTimeEvolutionV042() {
        val signals = allSignals()
        val dir = directive(AtmosphereStyle.CINEMATIC, "full")
        val outDir = File(V029TestSupport.repoRoot(), "docs/measurements/v042"); outDir.mkdirs()
        val reps = listOf("pan_left_soft", "pan_right_hard", "centered", "bass_left", "voice_center_inst_off")
        val header = "signal,stage,rms_l_db,rms_r_db,balance_db,corr,side_pct,low_bal_db,high_bal_db,true_peak"
        val rows = ArrayList<String>()
        for (name in reps) {
            val (l, r) = signals[name]!!
            val blocks = minOf(l.size, r.size) / block
            val c = runStage(l, r, dir, captureBlocks = blocks).second ?: error("capture absente")
            val len = c.framesWritten()
            fun stageRow(stage: String, xl: FloatArray, xr: FloatArray) {
                val n = len
                var l2 = 0.0; var r2 = 0.0; var lr = 0.0; var side2 = 0.0; var pk = 0f
                for (i in 0 until n) {
                    val a = xl[i].toDouble(); val b = xr[i].toDouble()
                    l2 += a * a; r2 += b * b; lr += a * b; val s = (a - b) * 0.5; side2 += s * s
                    pk = max(pk, max(abs(xl[i]), abs(xr[i])))
                }
                val bal = if (l2 > 1e-12 && r2 > 1e-12) 10.0 * log10(l2 / r2) else 0.0
                val corr = if (l2 > 1e-15 && r2 > 1e-15) (lr / sqrt(l2 * r2)).coerceIn(-1.0, 1.0) else 1.0
                val sidePct = if (l2 + r2 > 1e-12) 100.0 * side2 / (l2 + r2) else 0.0
                val (lo, hi) = bandBalance(xl, xr, n)
                rows += listOf(name, stage, f(10.0 * log10((l2 + 1e-18) / n)), f(10.0 * log10((r2 + 1e-18) / n)),
                    f(bal), f(corr), f(sidePct, 2), f(lo), f(hi), f(pk.toDouble(), 4)).joinToString(",")
            }
            stageRow("01_input", c.inL, c.inR)
            stageRow("03_bass_split_pre_tamer", c.lowSplitL, c.lowSplitR)
            stageRow("04_dry_core", c.dryL, c.dryR)
            stageRow("05_wet_sources", c.wetL, c.wetR)
            stageRow("06_spatial_pre_balance", c.spatialL, c.spatialR)
            stageRow("07_rest_pre_limiter", c.restL, c.restR)
            stageRow("08_low_post_limiter", c.lowPostLimL, c.lowPostLimR)
            stageRow("09_rest_post_limiter", c.restPostLimL, c.restPostLimR)
            stageRow("10_pre_guard", c.preGuardL, c.preGuardR)
            stageRow("11_final_guard", c.finalL, c.finalR)
        }
        File(outDir, "balance_stages_v042.csv").writeText(header + "\n" + rows.joinToString("\n") + "\n")

        // Per-block time evolution on pan_steps (az=0, spatial full): L/R balance at final output.
        val (sl, sr0) = signals["pan_steps"]!!
        val nBlk = minOf(sl.size, sr0.size) / block
        val st = MusicSpatialStageV042(sr, 2048)
        val a = FloatArray(block); val b = FloatArray(block)
        val tl = ArrayList<String>()
        tl += "t_ms,in_bal_db,out_bal_db,low_split_bal_db,dry_bal_db,wet_bal_db,spatial_bal_db,rest_prelim_bal_db,low_postlim_bal_db,rest_postlim_bal_db,pre_guard_bal_db,final_bal_db,corr_final,true_peak"
        val win = 48 // ~256 ms
        val acc = DoubleArray(14)
        var accN = 0
        for (bi in 0 until nBlk) {
            System.arraycopy(sl, bi * block, a, 0, block); System.arraycopy(sr0, bi * block, b, 0, block)
            st.process(a, b, block, dir)
            fun bal(l2: Double, r2: Double) = if (l2 > 1e-18 && r2 > 1e-18) 10.0 * log10(l2 / r2) else 0.0
            acc[0] += bal(st.lastInBusL2(), st.lastInBusR2())
            acc[1] += bal(st.lastFinalOutL2(), st.lastFinalOutR2())
            acc[2] += bal(st.lastLowSplitL2(), st.lastLowSplitR2())
            acc[3] += bal(st.lastDryL2(), st.lastDryR2())
            acc[4] += bal(st.lastWetSumL2(), st.lastWetSumR2())
            acc[5] += bal(st.lastSpatialMixL2(), st.lastSpatialMixR2())
            acc[6] += bal(st.lastRestPreLimL2(), st.lastRestPreLimR2())
            acc[7] += bal(st.lastLowPostLimL2(), st.lastLowPostLimR2())
            acc[8] += bal(st.lastRestPostLimL2(), st.lastRestPostLimR2())
            acc[9] += bal(st.lastPreGuardL2(), st.lastPreGuardR2())
            acc[10] += bal(st.lastFinalOutL2(), st.lastFinalOutR2())
            var pk = 0f; var l2 = 0.0; var r2 = 0.0; var lr = 0.0
            for (i in 0 until block) {
                val x = a[i].toDouble(); val y = b[i].toDouble()
                l2 += x * x; r2 += y * y; lr += x * y
                pk = max(pk, max(abs(a[i]), abs(b[i])))
            }
            acc[11] += if (l2 > 1e-15 && r2 > 1e-15) lr / sqrt(l2 * r2) else 1.0
            acc[12] += pk
            accN++
            if (accN == win || bi == nBlk - 1) {
                val tMs = (bi * block * 1000.0 / sr)
                tl += listOf(f(tMs, 1), f(acc[0] / accN), f(acc[1] / accN), f(acc[2] / accN), f(acc[3] / accN),
                    f(acc[4] / accN), f(acc[5] / accN), f(acc[6] / accN), f(acc[7] / accN), f(acc[8] / accN),
                    f(acc[9] / accN), f(acc[10] / accN), f(acc[11] / accN), f(acc[12] / accN, 4)).joinToString(",")
                java.util.Arrays.fill(acc, 0.0); accN = 0
            }
        }
        File(outDir, "balance_time_v042.csv").writeText(tl.joinToString("\n") + "\n")
        // Check steady windows of pan_steps in the CSV: 0.5-2.8 s left, 5.2-7.8 s right.
        val parsed = tl.drop(1).map { it.split(",") }
        fun col(row: List<String>, k: String): Double { val i = tl[0].split(",").indexOf(k); return row[i].toDouble() }
        val leftWins = parsed.filter { col(it, "t_ms") in 500.0..2800.0 }
        val rightWins = parsed.filter { col(it, "t_ms") in 5200.0..7800.0 }
        val leftErr = leftWins.map { abs(col(it, "final_bal_db") - col(it, "in_bal_db")) }.average()
        val rightErr = rightWins.map { abs(col(it, "final_bal_db") - col(it, "in_bal_db")) }.average()
        println("BAL41 TIME pan_steps leftErr=%.3f rightErr=%.3f dB".format(leftErr, rightErr))
        assertTrue("pan_steps gauche suivi (%.3f ≤ 1.2 dB)".format(leftErr), leftErr <= 1.2)
        assertTrue("pan_steps droite suivi (%.3f ≤ 1.2 dB)".format(rightErr), rightErr <= 1.2)
    }

    @Test
    fun balanceCompensatorV042UnitAndGestureFreeze() {
        val sr = 48000; val n = 256
        // 1) steady closed-loop engine bias +1 dB low band on a centred source converges.
        val b = StereoBalanceV042(sr)
        for (k in 0 until (5 * sr / n)) {
            val gLow = 10.0.pow(b.corrLowDb / 20.0); val gHigh = 10.0.pow(b.corrHighDb / 20.0)
            val oLL = 1.2589254 * gLow; val oLR = 1.0 / gLow; val oHL = 1.0 * gHigh; val oHR = 1.0 / gHigh
            b.updateFinal(n, true, true, 1.0, 1.0, 1.0, 1.0, oLL, oLR, oHL, oHR, oLL + oHL, oLR + oHR, 1f, 0f)
        }
        println("BAL41 UNIT biasLow=%.3f corrLow=%.3f biasHigh=%.3f".format(b.biasLowDb, b.corrLowDb, b.biasHighDb))
        assertTrue("biais bas converge (%.3f)".format(b.biasLowDb), abs(b.biasLowDb - 1.0) <= 0.15)
        assertTrue("correction converge (%.3f)".format(b.corrLowDb), abs(b.corrLowDb + 1.0) <= 0.18)
        assertTrue("bande haute non affectée", abs(b.biasHighDb) <= 0.05)
        assertTrue("puissance neutre", abs(b.finalLowGainL() * b.finalLowGainR() - 1.0) <= 1e-5)
        // 2) intentional pan (+4 dB in and out) is never recentred.
        val p = StereoBalanceV042(sr)
        val inL = 10.0.pow(4.0 / 10.0); val inR = 1.0
        for (k in 0 until (3 * sr / n)) p.updateFinal(n, true, true, inL, inR, inL, inR, inL, inR, inL, inR, inL * 2.0, inR * 2.0, 1f, 0f)
        assertTrue("pan non recentré", abs(p.corrLowDb) <= 0.01 && abs(p.corrHighDb) <= 0.01)
        // 3) during a gesture a balance step is NOT learned: correction held and frozen.
        val g = StereoBalanceV042(sr)
        for (k in 0 until (2 * sr / n)) g.updateFinal(n, false, true, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 2.0, 2.0, 0f, 0.8f)
        val corrBefore = g.corrLowDb; val biasBefore = g.biasLowDb
        val frozen0 = g.frozenBlocks
        for (k in 0 until (2 * sr / n)) {
            val ratio = 10.0.pow(1.0 / 10.0) // engine bias appears during the gesture
            g.updateFinal(n, false, true, 1.0, 1.0, 1.0, 1.0, ratio, 1.0, 1.0, 1.0, ratio + 1.0, 2.0, 0f, 0.8f)
        }
        println("BAL41 UNIT gesture corr %.4f->%.4f bias %.4f->%.4f frozen +%d learn=%.3f".format(
            corrBefore, g.corrLowDb, biasBefore, g.biasLowDb, g.frozenBlocks - frozen0, g.lastLearnWeight))
        assertTrue("geste: apprentissage gelé", g.frozenBlocks > frozen0)
        assertTrue("geste: correction tenue (pas de poursuite)", abs(g.corrLowDb - corrBefore) <= 0.08f)
        assertTrue("geste: biais non appris", abs(g.biasLowDb - biasBefore) <= 0.03f)
        // 4) after the gesture, learning resumes and converges to the residual bias.
        for (k in 0 until (8 * sr / n)) {
            val ratio = 10.0.pow(1.0 / 10.0)
            val gLow = 10.0.pow(g.corrLowDb / 20.0)
            g.updateFinal(n, true, true, 1.0, 1.0, 1.0, 1.0, ratio * gLow, 1.0 / gLow, 1.0, 1.0, ratio * gLow + 1.0, 2.0, 1f, 0f)
        }
        println("BAL41 UNIT after gesture biasLow=%.3f corrLow=%.3f".format(g.biasLowDb, g.corrLowDb))
        assertTrue("après geste: convergence vers +1 dB", abs(g.biasLowDb - 1.0) <= 0.20)
        assertTrue("après geste: correction", abs(g.corrLowDb + 1.0) <= 0.25)
        // 5) slew bound.
        val sl = StereoBalanceV042(sr)
        var prev = 0f; var maxStep = 0f
        val allowed = StereoBalanceV042.FINAL_SLEW_DB_S * n / sr + 1e-6f
        for (k in 0 until (sr / n)) {
            val biasDb = if (k < (sr / n) / 2) 1.5 else -1.5
            val ratio = 10.0.pow(biasDb / 10.0)
            sl.updateFinal(n, true, true, 1.0, 1.0, 1.0, 1.0, ratio, 1.0, 1.0, 1.0, ratio + 1.0, 2.0, 1f, 0f)
            maxStep = max(maxStep, abs(sl.corrLowDb - prev)); prev = sl.corrLowDb
        }
        assertTrue("slew borné (%.5f ≤ %.5f)".format(maxStep, allowed), maxStep <= allowed)
        assertTrue("pas de saut", maxStep <= 0.02f)
    }

    private data class RowV41(val signal: String, val style: String, val level: String)
    private fun Double.pow(x: Double): Double = Math.pow(this, x)
}
