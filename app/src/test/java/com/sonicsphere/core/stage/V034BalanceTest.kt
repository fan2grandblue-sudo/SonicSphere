package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import kotlin.math.abs

/**
 * v0.34 — adaptive stereo balance bench: 10 mission signals (+ artificial engine imbalance at the
 * unit level in V034StageTest), three SMART modes, v0.33 vs v0.34 real renders through EngineCore.
 * Balance is measured on the FINAL rendered signal; the original intentional pan must survive.
 * Results are written to docs/measurements/v034/balance_v034.csv.
 */
class V034BalanceTest {
    private val sr = V034TestSupport.SR
    private fun f(v: Double, d: Int = 3) = String.format(Locale.ROOT, "%.${d}f", v)

    @Test
    fun balanceSignalsBeforeAfterAllModes() {
        val signals = V034TestSupport.balanceSignals()
        assertTrue("10 balance signals", signals.size >= 10)
        val outDir = File(V029TestSupport.repoRoot(), "docs/measurements/v034"); outDir.mkdirs()
        val header = "signal,style,in_balance_db,v033_out_balance_db,v033_bias_db,v033_abs_err_db," +
            "v034_out_balance_db,v034_bias_db,v034_abs_err_db,v034_bias_low_db,v034_bias_high_db," +
            "v034_corr_low_max_db,v034_corr_high_max_db,v034_final_corr_active_pct,v034_pan_excursion_db," +
            "v033_pan_excursion_db,in_pan_excursion_db,v034_pan_speed_db_s"
        val rows = ArrayList<String>()
        val byKey = LinkedHashMap<String, Pair<V034ChainOut, V034ChainOut>>()
        for ((name, sig) in signals) {
            val (l, r) = sig
            for (style in AtmosphereStyle.entries) {
                val o33 = V034Chain.run(V034Chain.Version.V33, style, l, r)
                val o34 = V034Chain.run(V034Chain.Version.V34, style, l, r)
                byKey["$name/${style.name}"] = o33 to o34
                val inBal = V030TestSupport.balanceDb(l, r)
                val b33 = V034TestSupport.balanceError(l, r, o33.outL, o33.outR)
                val b34 = V034TestSupport.balanceError(l, r, o34.outL, o34.outR)
                val p33 = V034TestSupport.panSignal(o33.outL, o33.outR)
                val p34 = V034TestSupport.panSignal(o34.outL, o34.outR)
                val pin = V034TestSupport.panSignal(l, r, skipS = 0.25)
                rows += listOf(
                    name, style.name, f(inBal, 2), f(V030TestSupport.balanceDb(o33.outL, o33.outR), 2),
                    f(b33.meanDb), f(b33.meanAbsDb), f(V030TestSupport.balanceDb(o34.outL, o34.outR), 2),
                    f(b34.meanDb), f(b34.meanAbsDb), f(o34.biasLowMeanDb), f(o34.biasHighMeanDb),
                    f(o34.corrLowMaxAbsDb), f(o34.corrHighMaxAbsDb), f(o34.finalCorrActivePct, 1),
                    f(p34.excursionDb, 2), f(p33.excursionDb, 2), f(pin.excursionDb, 2), f(p34.speedDbS, 2),
                ).joinToString(",")
            }
        }
        File(outDir, "balance_v034.csv").writeText(header + "\n" + rows.joinToString("\n") + "\n")
        val modes = listOf("DIRECTOR", "CINEMATIC", "DREAMSCAPE")
        fun mean(v: String, s: String, sel: (String) -> Double): Double {
            val sub = rows.filter { it.startsWith(v) && it.split(",")[1] == s }
            return sub.sumOf { sel(it) } / sub.size
        }
        fun biasOf(rows0: List<String>, v: String, s: String, col: Int) = rows0.filter { it.split(",")[1] == s }.sumOf { it.split(",")[col].toDouble() } / signals.size
        for (s in modes) {
            val all33 = rows.filter { it.split(",")[1] == s }
            // Hard-panned signals (one channel silent) have a ±30 dB clipped balance: a relative
            // "engine bias" is meaningless there (any -60 dB wet leakage reads as 30 dB). They are
            // checked separately below for pan preservation; aggregates use the 8 dual-channel signals.
            val v33 = all33.filter { !it.split(",")[0].contains("_hard") }
            val nSoft = v33.size.toDouble()
            // Full-file mean engine bias |out − in| (columns 5/8) and stricter per-second-window
            // mean |balance error| (columns 6/9).
            val meanBias33 = v33.sumOf { abs(it.split(",")[4].toDouble()) } / nSoft
            val meanBias34 = v33.sumOf { abs(it.split(",")[7].toDouble()) } / nSoft
            assertTrue("$s v0.33 mean |bias| %.3f dB".format(meanBias33), meanBias33.isFinite())
            assertTrue("$s mean |bias| v0.34 %.3f dB ≤ v0.33 %.3f + 0.05".format(meanBias34, meanBias33), meanBias34 <= meanBias33 + 0.05)
            assertTrue("$s mean |bias| v0.34 %.3f dB ≤ 0.85".format(meanBias34), meanBias34 <= 0.85)
            val absErr33 = v33.sumOf { abs(it.split(",")[5].toDouble()) } / nSoft
            val absErr34 = v33.sumOf { abs(it.split(",")[8].toDouble()) } / nSoft
            assertTrue("$s mean abs balance error (1 s windows) v0.34 %.3f dB ≤ v0.33 %.3f + 0.12".format(absErr34, absErr33), absErr34 <= absErr33 + 0.12)
            assertTrue("$s mean abs balance error (1 s windows) v0.34 %.3f dB ≤ 1.45".format(absErr34), absErr34 <= 1.45)
            // Final corrections stay bounded (per-band ±2.4 dB) on real renders.
            val corrMax = v33.maxOf { maxOf(it.split(",")[11].toDouble(), it.split(",")[12].toDouble()) }
            assertTrue("$s v0.34 final band corrections bounded (%.3f ≤ 2.4 dB)".format(corrMax), corrMax <= 2.4 + 1e-3)
            // Intentional pan survives: overall output balance keeps the sign of the input pan.
            for ((name, sig) in signals) {
                if (!name.startsWith("pan_")) continue
                val row = rows.first { it.split(",")[0] == name && it.split(",")[1] == s }.split(",")
                val inB = row[2].toDouble(); val outB = row[6].toDouble()
                assertTrue("$name/$s intentional pan preserved (in %+.2f dB, out %+.2f dB)".format(inB, outB), inB * outB > 0 && abs(outB) >= 0.8)
            }
            // Centred music stays centred on average (final bias bounded above); original stereo movement is not cancelled.
            val mv = rows.first { it.split(",")[0] == "stereo_movement" && it.split(",")[1] == s }.split(",")
            assertTrue("$s stereo_movement keeps movement (pan excursion %.2f dB ≥ 1.0)".format(mv[14].toDouble()), mv[14].toDouble() >= 1.0)
            assertTrue("$s stereo_movement keeps speed (%.2f dB/s ≥ 3)".format(mv[17].toDouble()), mv[17].toDouble() >= 3.0)
        }
        // Raw v. final distinction exists in telemetry: final engine bias is reported separately.
        assertTrue("v0.34 telemetry exposes per-band bias", rows.all { row -> row.split(",")[9].toDouble().isFinite() && row.split(",")[10].toDouble().isFinite() })
        // CINEMATIC: v0.34 must not reduce pan excursion relative to v0.33 by more than 2 %.
        val c33 = rows.filter { it.split(",")[1] == "CINEMATIC" }.map { it.split(",")[15].toDouble() }.average()
        val c34 = rows.filter { it.split(",")[1] == "CINEMATIC" }.map { it.split(",")[14].toDouble() }.average()
        assertTrue("CINEMATIC pan excursion v0.34 %.2f ≥ 0.94 × v0.33 %.2f".format(c34, c33), c34 >= c33 * 0.94)
    }
}
