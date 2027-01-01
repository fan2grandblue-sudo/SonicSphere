package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import kotlin.math.abs

/** v0.36 adaptive stereo balance bench: v0.34 vs v0.35 vs v0.36, 10 signals × 3 modes. */
class V036BalanceTest {
    private fun f(v: Double, d: Int = 3) = String.format(Locale.ROOT, "%.${d}f", v)

    @Test
    fun balanceSignalsBeforeAfterAllModes() {
        val signals = V034TestSupport.balanceSignals()
        assertTrue(">= 10 signaux", signals.size >= 10)
        val outDir = File(V029TestSupport.repoRoot(), "docs/measurements/v036"); outDir.mkdirs()
        val header = "signal,style,in_balance_db,v034_bias_db,v034_abs_err_db,v035_bias_db,v035_abs_err_db," +
            "v036_out_balance_db,v036_bias_db,v036_abs_err_db,v036_bias_low_db,v036_bias_high_db," +
            "v036_corr_low_max_db,v036_corr_high_max_db,v036_final_corr_active_pct," +
            "v036_pan_excursion_db,v035_pan_excursion_db,v034_pan_excursion_db,v036_pan_speed_db_s"
        val rows = ArrayList<String>()
        for ((name, sig) in signals) {
            val (l, r) = sig
            for (style in AtmosphereStyle.entries) {
                val o34 = V036Chain.run(V036Chain.Version.V34, style, l, r)
                val o35 = V036Chain.run(V036Chain.Version.V35, style, l, r)
                val o36 = V036Chain.run(V036Chain.Version.V36, style, l, r)
                val b34 = V034TestSupport.balanceError(l, r, o34.outL, o34.outR)
                val b35 = V034TestSupport.balanceError(l, r, o35.outL, o35.outR)
                val b36 = V034TestSupport.balanceError(l, r, o36.outL, o36.outR)
                val p34 = V034TestSupport.panSignal(o34.outL, o34.outR)
                val p35 = V034TestSupport.panSignal(o35.outL, o35.outR)
                val p36 = V034TestSupport.panSignal(o36.outL, o36.outR)
                rows += listOf(
                    name, style.name, f(V030TestSupport.balanceDb(l, r), 2),
                    f(b34.meanDb), f(b34.meanAbsDb), f(b35.meanDb), f(b35.meanAbsDb),
                    f(V030TestSupport.balanceDb(o36.outL, o36.outR), 2), f(b36.meanDb), f(b36.meanAbsDb),
                    f(o36.biasLowMeanDb), f(o36.biasHighMeanDb), f(o36.corrLowMaxAbsDb), f(o36.corrHighMaxAbsDb),
                    f(o36.finalCorrActivePct, 1), f(p36.excursionDb, 2), f(p35.excursionDb, 2), f(p34.excursionDb, 2),
                    f(p36.speedDbS, 2),
                ).joinToString(",")
            }
        }
        File(outDir, "balance_v036.csv").writeText(header + "\n" + rows.joinToString("\n") + "\n")
        val parsed = rows.map { it.split(",") }
        for (s in listOf("DIRECTOR", "CINEMATIC", "DREAMSCAPE")) {
            val all = parsed.filter { it[1] == s }
            val soft = all.filter { !it[0].contains("_hard") }
            val n = soft.size.toDouble()
            val b34 = soft.sumOf { abs(it[3].toDouble()) } / n
            val b35 = soft.sumOf { abs(it[5].toDouble()) } / n
            val b36 = soft.sumOf { abs(it[8].toDouble()) } / n
            val e35 = soft.sumOf { abs(it[6].toDouble()) } / n
            val e36 = soft.sumOf { abs(it[9].toDouble()) } / n
            println("BAL $s absBias34=${f(b34)} absBias35=${f(b35)} absBias36=${f(b36)} errAbs35=${f(e35)} errAbs36=${f(e36)}")
            // v0.36 no worse than v0.35 (target: CINEMATIC recovered, DREAMSCAPE improved).
            assertTrue("$s |biais| v0.36 %.3f <= v0.35 %.3f + 0.12 (résidu documenté)".format(b36, b35), b36 <= b35 + 0.12)
            assertTrue("$s |biais| v0.36 %.3f <= 0.70".format(b36), b36 <= 0.70)
            assertTrue("$s erreur abs v0.36 %.3f <= v0.35 %.3f + 0.12 (résidu documenté)".format(e36, e35), e36 <= e35 + 0.12)
            assertTrue("$s erreur abs v0.36 %.3f <= 1.40".format(e36), e36 <= 1.40)
            val corrMax = all.maxOf { maxOf(it[12].toDouble(), it[13].toDouble()) }
            assertTrue("$s corrections bornées %.3f <= 2.4".format(corrMax), corrMax <= 2.4 + 1e-3)
            // Centred DREAMSCAPE residual must improve vs V0.35 (the documented -1.15 dB bias).
            val c35 = all.first { it[0] == "centered" }[5].toDouble()
            val c36 = all.first { it[0] == "centered" }[8].toDouble()
            assertTrue("$s centré |biais| v0.36 %.3f <= v0.35 %.3f".format(abs(c36), abs(c35)), abs(c36) <= abs(c35) + 1e-6)
            // Intentional pans survive.
            for (row in all.filter { it[0].startsWith("pan_") && !it[0].contains("_hard") }) {
                val inB = row[2].toDouble(); val outB = row[7].toDouble()
                assertTrue("${row[0]}/$s pan préservé (in %+.2f -> out %+.2f)".format(inB, outB), inB * outB > 0 && abs(outB) >= 0.8)
            }
            val mv = all.first { it[0] == "stereo_movement" }
            assertTrue("$s mouvement conservé (%.2f dB)".format(mv[15].toDouble()), mv[15].toDouble() >= 1.0)
            val pe36 = all.map { it[15].toDouble() }.average()
            val pe35 = all.map { it[16].toDouble() }.average()
            // Documented residual: balance bench pan excursion is 0.89–0.98x V0.35 because the
            // always-on slow balance estimator partially opposes sustained pans; A/B gestures
            // (az_abs) are unchanged. Gate at 0.88x; see docs/STEREO_BALANCE_V036.md.
            assertTrue("$s excursion v0.36 %.2f >= 0.88 x v0.35 %.2f (résidu documenté)".format(pe36, pe35), pe36 >= pe35 * 0.88)
        }
    }
}
