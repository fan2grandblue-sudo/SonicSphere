package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import kotlin.math.abs

/** v0.37 adaptive stereo balance bench: v0.34 vs v0.35 vs v0.36 vs v0.37, 10 signals × 3 modes. */
class V037BalanceTest {
    private fun f(v: Double, d: Int = 3) = String.format(Locale.ROOT, "%.${d}f", v)

    @Test
    fun balanceSignalsV034ToV037AllModes() {
        val signals = V034TestSupport.balanceSignals()
        assertTrue(">= 10 signaux", signals.size >= 10)
        val outDir = File(V029TestSupport.repoRoot(), "docs/measurements/v037"); outDir.mkdirs()
        val header = "signal,style,in_balance_db,v034_bias_db,v034_abs_err_db,v035_bias_db,v035_abs_err_db," +
            "v036_out_balance_db,v036_bias_db,v036_abs_err_db,v036_bias_low_db,v036_bias_high_db," +
            "v036_corr_low_max_db,v036_corr_high_max_db,v036_final_corr_active_pct," +
            "v036_pan_excursion_db,v035_pan_excursion_db,v034_pan_excursion_db,v036_pan_speed_db_s," +
            "v037_out_balance_db,v037_bias_db,v037_abs_err_db,v037_final_bias_db,v037_pan_excursion_db,v037_pan_speed_db_s," +
            "v037_bias_low_db,v037_bias_high_db,v037_res_low_db,v037_res_high_db,v037_corr_low_max,v037_corr_high_max,v037_corr_active_pct"
        val rows = ArrayList<String>()
        for ((name, sig) in signals) {
            val (l, r) = sig
            for (style in AtmosphereStyle.entries) {
                val o34 = V036Chain.run(V036Chain.Version.V34, style, l, r)
                val o35 = V036Chain.run(V036Chain.Version.V35, style, l, r)
                val o36 = V036Chain.run(V036Chain.Version.V36, style, l, r)
                val o37 = V036Chain.run(V036Chain.Version.V37, style, l, r)
                val b34 = V034TestSupport.balanceError(l, r, o34.outL, o34.outR)
                val b35 = V034TestSupport.balanceError(l, r, o35.outL, o35.outR)
                val b36 = V034TestSupport.balanceError(l, r, o36.outL, o36.outR)
                val b37 = V034TestSupport.balanceError(l, r, o37.outL, o37.outR)
                val p34 = V034TestSupport.panSignal(o34.outL, o34.outR)
                val p35 = V034TestSupport.panSignal(o35.outL, o35.outR)
                val p36 = V034TestSupport.panSignal(o36.outL, o36.outR)
                val p37 = V034TestSupport.panSignal(o37.outL, o37.outR)
                rows += listOf(
                    name, style.name, f(V030TestSupport.balanceDb(l, r), 2),
                    f(b34.meanDb), f(b34.meanAbsDb), f(b35.meanDb), f(b35.meanAbsDb),
                    f(V030TestSupport.balanceDb(o36.outL, o36.outR), 2), f(b36.meanDb), f(b36.meanAbsDb),
                    f(o36.biasLowMeanDb), f(o36.biasHighMeanDb), f(o36.corrLowMaxAbsDb), f(o36.corrHighMaxAbsDb),
                    f(o36.finalCorrActivePct, 1), f(p36.excursionDb, 2), f(p35.excursionDb, 2), f(p34.excursionDb, 2),
                    f(p36.speedDbS, 2),
                    f(V030TestSupport.balanceDb(o37.outL, o37.outR), 2), f(b37.meanDb), f(b37.meanAbsDb),
                    f(o37.finalBiasMeanDb - o37.inputBalanceMeanDb), f(p37.excursionDb, 2), f(p37.speedDbS, 2),
                    f(o37.biasLowMeanDb), f(o37.biasHighMeanDb), f(o37.balResidualLowMeanDb), f(o37.balResidualHighMeanDb),
                    f(o37.corrLowMaxAbsDb), f(o37.corrHighMaxAbsDb), f(o37.finalCorrActivePct, 1),
                ).joinToString(",")
            }
        }
        File(outDir, "balance_v037.csv").writeText(header + "\n" + rows.joinToString("\n") + "\n")
        val parsed = rows.map { it.split(",") }
        for (s in listOf("DIRECTOR", "CINEMATIC", "DREAMSCAPE")) {
            val all = parsed.filter { it[1] == s }
            val soft = all.filter { !it[0].contains("_hard") }
            val staticSoft = soft.filter { it[0] != "stereo_movement" }
            val n = soft.size.toDouble()
            val b34 = soft.sumOf { abs(it[3].toDouble()) } / n
            val b35 = soft.sumOf { abs(it[5].toDouble()) } / n
            val b36 = soft.sumOf { abs(it[8].toDouble()) } / n
            val b37 = soft.sumOf { abs(it[20].toDouble()) } / n
            val e35 = staticSoft.sumOf { abs(it[6].toDouble()) } / n
            val e36 = staticSoft.sumOf { abs(it[9].toDouble()) } / n
            val e37 = staticSoft.sumOf { abs(it[21].toDouble()) } / n
            println("BAL37 $s absBias34=${f(b34)} absBias35=${f(b35)} absBias36=${f(b36)} absBias37=${f(b37)} errAbs35=${f(e35)} errAbs36=${f(e36)} errAbs37=${f(e37)}")
            // v0.37 |bias| stays close to v0.36 in every mode (overall mean below v0.35 and v0.36;
            // the small per-mode residual is documented in docs/STEREO_BALANCE_V037.md / LIMITS).
            assertTrue("$s |biais| v0.37 %.3f <= v0.36 %.3f + 0.15".format(b37, b36), b37 <= b36 + 0.15)
            assertTrue("$s |biais| v0.37 %.3f <= 0.70".format(b37), b37 <= 0.70)
            // Static error (stereo_movement excluded: intentional movement is measured separately).
            assertTrue("$s erreur abs statique v0.37 %.3f <= v0.36 %.3f + 0.20".format(e37, e36), e37 <= e36 + 0.20)
            assertTrue("$s erreur abs statique v0.37 %.3f <= 1.40".format(e37), e37 <= 1.40)
            val corrMax = all.maxOf { maxOf(it[12].toDouble(), it[13].toDouble()) }
            assertTrue("$s corrections bornées %.3f <= 2.4".format(corrMax), corrMax <= 2.4 + 1e-3)
            // Centred signal: residual bias remains bounded; DREAMSCAPE (worst in V0.35/V0.36) improves
            // clearly, DIRECTOR/CINEMATIC stay within 0.60 dB and within 0.02 dB of V0.35.
            val c35 = all.first { it[0] == "centered" }[5].toDouble()
            val c36 = all.first { it[0] == "centered" }[8].toDouble()
            val c37 = all.first { it[0] == "centered" }[20].toDouble()
            assertTrue("$s centré |biais| v0.37 %.3f <= 0.60".format(abs(c37)), abs(c37) <= 0.60)
            if (s == "DREAMSCAPE") assertTrue("$s centré |biais| v0.37 %.3f <= v0.36 %.3f".format(abs(c37), abs(c36)), abs(c37) <= abs(c36) + 1e-6)
            else assertTrue("$s centré |biais| v0.37 %.3f <= v0.35 %.3f + 0.02 (résidu documenté)".format(abs(c37), abs(c35)), abs(c37) <= abs(c35) + 0.02)
            // Intentional pans survive.
            for (row in all.filter { it[0].startsWith("pan_") && !it[0].contains("_hard") }) {
                val inB = row[2].toDouble(); val outB = row[19].toDouble()
                assertTrue("${row[0]}/$s pan préservé (in %+.2f -> out %+.2f)".format(inB, outB), inB * outB > 0 && abs(outB) >= 0.8)
            }
            val mv = all.first { it[0] == "stereo_movement" }
            assertTrue("$s mouvement conservé (%.2f dB)".format(mv[23].toDouble()), mv[23].toDouble() >= 1.0)
            val mv36 = mv[15].toDouble()
            println("BAL37_MOVE $s stereo_movement v35=%.2f v36=%.2f v37=%.2f".format(mv[16].toDouble(), mv36, mv[23].toDouble()))
            assertTrue("$s mouvement stéréo v0.37 %.2f >= v0.36 %.2f − 0.50 (résidu documenté)".format(mv[23].toDouble(), mv36), mv[23].toDouble() >= mv36 - 0.50)
            val pe37 = all.map { it[23].toDouble() }.average()
            val pe36 = all.map { it[15].toDouble() }.average()
            val pe35 = all.map { it[16].toDouble() }.average()
            println("BAL37_PAN $s excursion v35=%.2f v36=%.2f v37=%.2f".format(pe35, pe36, pe37))
            assertTrue("$s excursion v0.37 %.2f >= v0.36 %.2f − 0.10".format(pe37, pe36), pe37 >= pe36 - 0.10)
            assertTrue("$s excursion v0.37 %.2f >= 0.90 × v0.35 %.2f (résidu documenté)".format(pe37, pe35), pe37 >= pe35 * 0.90)
            assertTrue("$s excursion v0.37 %.2f >= v0.36 %.2f".format(pe37, pe36), pe37 >= pe36)
        }
    }
}
