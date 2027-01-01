package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import kotlin.math.sqrt

/**
 * v0.37 balance-stage audit (JVM desktop only, synthetic signals).
 * Splits the V0.37 stage into observable stages — original, split low band, split dry core,
 * spatial mix before balance/RMS, pre-true-peak, stage output after TP guard, and final chain —
 * to locate where stereo balance / intentional pan / peaks are modified. No Android claim.
 */
class V037BalanceStagesTest {
    private val sr = 48000
    private val block = 256
    private fun f(v: Double, d: Int = 3) = String.format(Locale.ROOT, "%.${d}f", v)

    private fun metrics(l: FloatArray, r: FloatArray, skip: Int): String {
        var l2 = 0.0; var r2 = 0.0; var lr = 0.0; var peak = 0.0; var sum2 = 0.0
        val from = minOf(skip, l.size)
        for (i in from until minOf(l.size, r.size)) {
            val a = l[i].toDouble(); val b = r[i].toDouble()
            l2 += a * a; r2 += b * b; lr += a * b; sum2 += a * a + b * b
            val p = maxOf(kotlin.math.abs(a), kotlin.math.abs(b)); if (p > peak) peak = p
        }
        val n = (minOf(l.size, r.size) - from).coerceAtLeast(1).toDouble()
        val balance = 10.0 * kotlin.math.log10((l2 + 1e-18) / (r2 + 1e-18))
        val corr = lr / sqrt((l2 + 1e-18) * (r2 + 1e-18))
        val rmsDb = 10.0 * kotlin.math.log10((sum2 / (2.0 * n) + 1e-18))
        return listOf(f(balance), f(corr), f(peak, 4), f(rmsDb)).joinToString(",")
    }

    @Test
    fun stageByStageBalancePanAndPeakAudit() {
        val signals = V034TestSupport.balanceSignals()
        assertTrue(">= 10 signaux", signals.size >= 10)
        val outDir = File(V029TestSupport.repoRoot(), "docs/measurements/v037"); outDir.mkdirs()
        val rows = ArrayList<String>()
        rows += "signal,stage,balance_db,corr,peak,rms_db"
        val summary = ArrayList<String>()
        summary += "signal,in_pan_excursion_db,out_pan_excursion_db,pan_preserved_ratio,stage_peak_after_tp,final_peak,low_limiter_active_pct,final_balance_db,in_balance_db"
        var maxStagePeak = 0.0; var maxFinalPeak = 0.0
        var totalRatio = 0.0; var hardCount = 0; var softCount = 0
        for ((name, sig) in signals) {
            val (l, r) = sig
            val outL = FloatArray(l.size); val outR = FloatArray(r.size)
            val stage = MusicSpatialStageV037(sr, block)
            val sys = SmartSpatialSystemV037(sr)
            val directive = sys.startupDirective(AtmosphereStyle.CINEMATIC, 0L)
            val il = FloatArray(block); val ir = FloatArray(block)
            for (b in 0 until l.size / block) {
                System.arraycopy(l, b * block, il, 0, block); System.arraycopy(r, b * block, ir, 0, block)
                stage.process(il, ir, block, directive)
                System.arraycopy(il, 0, outL, b * block, block); System.arraycopy(ir, 0, outR, b * block, block)
            }
            val n = block * (l.size / block)
            val tailL = FloatArray(block); val tailR = FloatArray(block)
            val lowL = FloatArray(block); val lowR = FloatArray(block)
            val dryL = FloatArray(block); val dryR = FloatArray(block)
            val spL = FloatArray(block); val spR = FloatArray(block)
            val preL = FloatArray(block); val preR = FloatArray(block)
            val stL = FloatArray(block); val stR = FloatArray(block)
            System.arraycopy(outL, n - block, stL, 0, block); System.arraycopy(outR, n - block, stR, 0, block)
            stage.copySplitLowTap(lowL, lowR); stage.copySplitDryTap(dryL, dryR)
            stage.copySpatialMixTap(spL, spR); stage.copyPreTruePeakSnapshot(preL, preR)
            // Original tail block for a like-for-like stage comparison (taps hold the last block).
            val origL = FloatArray(block); val origR = FloatArray(block)
            System.arraycopy(l, n - block, origL, 0, block); System.arraycopy(r, n - block, origR, 0, block)
            val stages = listOf(
                "1_original" to (origL to origR),
                "2_split_low" to (lowL to lowR),
                "3_split_dry" to (dryL to dryR),
                "4_spatial_mix" to (spL to spR),
                "5_pre_tp_guard" to (preL to preR),
                "6_stage_after_tp" to (stL to stR),
            )
            for ((stName, pair) in stages) {
                val m = metrics(pair.first, pair.second, 0)
                rows += "$name,$stName,$m"
                if (stName == "5_pre_tp_guard") { /* pre-guard can exceed 1.0: documented */ }
                if (stName == "6_stage_after_tp") {
                    val pk = maxOf(pair.first.maxOf { kotlin.math.abs(it) }, pair.second.maxOf { kotlin.math.abs(it) }).toDouble()
                    if (pk > maxStagePeak) maxStagePeak = pk
                }
            }
            val inPan = V034TestSupport.panSignal(l, r)
            val o37 = V036Chain.run(V036Chain.Version.V37, AtmosphereStyle.CINEMATIC, l, r)
            val outPan = V034TestSupport.panSignal(o37.outL, o37.outR)
            val ratio = if (inPan.excursionDb > 0.05) outPan.excursionDb / inPan.excursionDb else 1.0
            totalRatio += ratio
            val inBal = V030TestSupport.balanceDb(l, r)
            val o36Hard = V036Chain.run(V036Chain.Version.V36, AtmosphereStyle.CINEMATIC, l, r)
            val outBal = V030TestSupport.balanceDb(o37.outL, o37.outR)
            val outBal36 = V030TestSupport.balanceDb(o36Hard.outL, o36Hard.outR)
            if (kotlin.math.abs(inBal) > 100.0) {
                hardCount++
                // Hard-pan input is ~160 dB (silent opposite channel). Spatial ambience/wet feeds
                // that channel by design, so absolute dB is not preserved (V0.36 identical); what
                // must be preserved is the strong lateralisation, its direction, and V0.36 level.
                assertTrue("$name latéralisation préservée: in ${f(inBal, 2)} dB, out ${f(outBal, 2)} dB, v36 ${f(outBal36, 2)} dB",
                    kotlin.math.abs(outBal) >= 8.0 && Math.signum(outBal) == Math.signum(inBal))
                assertTrue("$name pan dur dans ±1.5 dB de V0.36 (${f(outBal, 2)} vs ${f(outBal36, 2)})", kotlin.math.abs(outBal - outBal36) <= 1.5)
            }
            if (kotlin.math.abs(inBal) <= 100.0) { totalRatio += ratio; softCount++ }
            val finalPeak = maxOf(o37.outL.maxOf { kotlin.math.abs(it) }, o37.outR.maxOf { kotlin.math.abs(it) }).toDouble()
            if (finalPeak > maxFinalPeak) maxFinalPeak = finalPeak
            assertTrue("$name sortie finie", o37.outL.all { it.isFinite() } && o37.outR.all { it.isFinite() })
            assertTrue("$name TP final ≤ 1.0 (${f(finalPeak, 4)})", finalPeak <= 1.0)
            assertTrue("$name pic étage après TP ≤ 1.0 (${f(maxStagePeak, 4)})", maxStagePeak <= 1.0 + 1e-4)
            val fm = metrics(o37.outL, o37.outR, sr / 2)
            rows += "$name,7_final_chain,$fm"
            summary += listOf(
                name, f(inPan.excursionDb, 2), f(outPan.excursionDb, 2), f(ratio),
                f(maxStagePeak, 4), f(finalPeak, 4), f(o37.lowLimiterActivePct, 1), f(V030TestSupport.balanceDb(o37.outL, o37.outR), 2), f(inBal, 2),
            ).joinToString(",")
        }
        File(outDir, "balance_stages_v037.csv").writeText(rows.joinToString("\n") + "\n")
        File(outDir, "balance_stages_summary_v037.csv").writeText(summary.joinToString("\n") + "\n")
        val meanRatio = totalRatio / softCount.coerceAtLeast(1)
        println("BALSTAGES signals=${signals.size} maxStagePeak=${f(maxStagePeak, 4)} maxFinalPeak=${f(maxFinalPeak, 4)} meanPanRatio=${f(meanRatio)} hardPans=$hardCount")
        assertTrue("mouvement de panoramique préservé en moyenne (ratio ${f(meanRatio)} ≥ 0.85)", meanRatio >= 0.85)
        assertTrue("pics étage après TP ≤ 1.0", maxStagePeak <= 1.0 + 1e-4)
    }

    private fun W030balance(l: FloatArray, r: FloatArray) = V030TestSupport.balanceDb(l, r)
}
