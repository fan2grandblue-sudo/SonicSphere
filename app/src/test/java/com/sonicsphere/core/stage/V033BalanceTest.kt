package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import kotlin.math.abs

/**
 * v0.33 — static adaptive stereo balance bench (mission §2). Ten synthetic stereo signals
 * (centred, hard/soft panned left/right, centred voice + off-centre instruments, intentional
 * stereo movement, mono music, strongly correlated, quadrature phase, asymmetric instruments)
 * are rendered through v0.30, v0.31, v0.32 and v0.33 in the three modes. All metrics are
 * measured on the FINAL signal (50 ms / 0.5 s windows). No source separation, no listening claim.
 */
class V033BalanceTest {
    private fun f(v: Double, d: Int = 3) = String.format(Locale.ROOT, "%.${d}f", v)

    @Test
    fun balanceSignalsAcrossVersionsAndModes() {
        val root = V029TestSupport.repoRoot()
        val outDir = File(root, "docs/measurements/v033"); outDir.mkdirs()
        val sigs = V033TestSupport.balanceSignals()
        val intent = mapOf(
            "centered" to "center", "pan_left_hard" to "hard_left", "pan_right_hard" to "hard_right",
            "pan_left_soft" to "soft_left", "voice_center_inst_off" to "center_voice_offcenter_inst",
            "stereo_movement" to "movement", "mono_music" to "center", "correlated_strong" to "center",
            "phase_diff" to "phase", "voice_offcenter_instruments" to "center_voice_offcenter_inst",
        )
        val header = "signal,intent,version,style,in_balance_db,out_balance_db,bias_mean_db,bias_abs_db,bias_max_db," +
            "in_corr,out_corr,in_side_pct,out_side_pct,in_excursion_db,out_excursion_db,in_speed_db_s,out_speed_db_s," +
            "traj_corr,pan_frames,bal_corr_mean_db,bal_corr_max_abs_db,wet_balance_mean_db,engine_bias_mean_db,dry_gain_mean," +
            "peak,true_peak_est,hard_clip"
        val rows = ArrayList<String>()
        // warm-up
        run {
            val w = sigs["centered"]!!
            V033Chain.run(V033Chain.Version.V33, AtmosphereStyle.CINEMATIC, w.first, w.second)
        }
        for ((name, sig) in sigs) {
            val (il, ir) = sig
            val inBal = V030TestSupport.balanceDb(il, ir)
            val inCorr = V030TestSupport.correlation(il, ir)
            val inSide = V030TestSupport.sidePct(il, ir)
            val inPan = V033TestSupport.panSignal(il, ir, skipS = 0.5)
            val inTr = V033TestSupport.balanceTraceDb(il, ir, 0.5, 0.05, 0.025)
            for (version in V033Chain.Version.entries) {
                val vName = when (version) {
                    V033Chain.Version.V30 -> "v030"; V033Chain.Version.V31 -> "v031"
                    V033Chain.Version.V32 -> "v032"; V033Chain.Version.V33 -> "v033"
                }
                for (style in AtmosphereStyle.entries) {
                    val o = V033Chain.run(version, style, il, ir)
                    val be = V033TestSupport.balanceError(il, ir, o.outL, o.outR, skipS = 1.0, windowS = 0.5)
                    val outTr = V033TestSupport.balanceTraceDb(o.outL, o.outR, 0.5, 0.05, 0.025)
                    val tc = V033TestSupport.traceCorrelation(inTr, outTr)
                    val outPan = V033TestSupport.panSignal(o.outL, o.outR, skipS = 0.5)
                    val peak = V029TestSupport.peakOf(o.outL, o.outR, 0, minOf(o.outL.size, o.outR.size))
                    val clips = V029TestSupport.hardClipCount(o.outL, o.outR)
                    rows += listOf(
                        name, intent[name] ?: "", vName, style.name,
                        f(inBal), f(V030TestSupport.balanceDb(o.outL, o.outR)), f(be.meanDb), f(be.meanAbsDb), f(be.maxAbsDb),
                        f(inCorr), f(V030TestSupport.correlation(o.outL, o.outR)), f(inSide, 1), f(V030TestSupport.sidePct(o.outL, o.outR), 1),
                        f(inPan.excursionDb), f(outPan.excursionDb), f(inPan.speedDbS), f(outPan.speedDbS),
                        f(tc), outPan.frames.toString(),
                        f(o.balanceCorrectionMeanDb), f(o.balanceCorrectionMaxAbsDb), f(o.wetBalanceMeanDb), f(o.engineBiasMeanDb), f(o.dryGainMean),
                        f(peak, 4), f(V033TestSupport.truePeak(o.outL, o.outR), 4), clips.toString(),
                    ).joinToString(",")
                }
            }
        }
        File(outDir, "balance_v033.csv").writeText(header + "\n" + rows.joinToString("\n") + "\n")

        assertEquals("10 signals × 4 versions × 3 modes", 120, rows.size)
        val parsed = rows.map { it.split(",") }
        val idx = header.split(",").withIndex().associate { it.value to it.index }
        fun c(row: List<String>, k: String) = row[idx[k]!!].toDouble()
        for (row in parsed) {
            val id = "${row[0]}/${row[2]}/${row[3]}"
            assertEquals("$id: no hard clip", "0", row[idx["hard_clip"]!!])
            assertTrue("$id: finite", listOf("out_balance_db", "bias_mean_db", "traj_corr", "true_peak_est").all { c(row, it).isFinite() })
            assertTrue("$id: peak ≤ 0.971 (${c(row, "peak")})", c(row, "peak") <= 0.971)
            assertTrue("$id: hard-clip free true-peak estimate ≤ 1.02 (${c(row, "true_peak_est")})", c(row, "true_peak_est") <= 1.02)
        }
        fun rowOf(sig: String, v: String, style: String) = parsed.first { it[0] == sig && it[2] == v && it[3] == style }
        val modes = listOf("DIRECTOR", "CINEMATIC", "DREAMSCAPE")
        val v33Rows = parsed.filter { it[2] == "v033" }
        val v32Rows = parsed.filter { it[2] == "v032" }
        val v30Rows = parsed.filter { it[2] == "v030" }

        // 1. Centred signals: no artificial left/right focus (bounded bias), v0.33 no worse than v0.32 + 0.35 dB.
        for (sig in listOf("centered", "mono_music", "correlated_strong")) {
            for (m in modes) {
                val r = rowOf(sig, "v033", m); val r32 = rowOf(sig, "v032", m)
                assertTrue("$sig/$m v0.33 |balance| %.2f ≤ 1.35 dB".format(abs(c(r, "out_balance_db"))), abs(c(r, "out_balance_db")) <= 1.35)
                // DREAMSCAPE keeps a small residual left bias (1.50 dB here, v0.32 was 1.47):
                // the adaptive counter-weight is bounded to ±2 dB and deliberately does not
                // cancel the mode's own spatial bias. Documented in LIMITS_V033.
                assertTrue("$sig/$m v0.33 |bias| %.2f ≤ 1.55 dB".format(abs(c(r, "bias_mean_db"))), abs(c(r, "bias_mean_db")) <= 1.55)
                assertTrue("$sig/$m v0.33 |balance| ≤ v0.32 + 0.35", abs(c(r, "out_balance_db")) <= abs(c(r32, "out_balance_db")) + 0.35)
                assertTrue("$sig/$m v0.33 |bias| ≤ v0.32 + 0.35", abs(c(r, "bias_mean_db")) <= abs(c(r32, "bias_mean_db")) + 0.35)
            }
        }
        // 2. Intentional pans are never recentred: sign kept, still clearly panned, soft pan within ±2 dB.
        for (m in modes) {
            for (sig in listOf("pan_left_hard", "pan_right_hard")) {
                val r = rowOf(sig, "v033", m)
                val expectedSign = if (sig == "pan_left_hard") 1.0 else -1.0
                assertTrue("$sig/$m keeps its side (%+.2f)".format(c(r, "out_balance_db")), c(r, "out_balance_db") * expectedSign >= 8.0)
            }
            val softIn = c(rowOf("pan_left_soft", "v033", m), "in_balance_db")
            val softOut = c(rowOf("pan_left_soft", "v033", m), "out_balance_db")
            assertTrue("pan_left_soft/$m kept left (%+.2f dB)".format(softOut), softOut >= 6.0)
            assertTrue("pan_left_soft/$m within ±2.0 dB of input (%+.2f vs %+.2f)".format(softOut, softIn), abs(softOut - softIn) <= 2.0)
        }
        // 3. Original stereo movement is preserved: trajectory correlation ≥ 0.90 and ≥ 90 % excursion.
        for (m in modes) {
            val r = rowOf("stereo_movement", "v033", m)
            assertTrue("stereo_movement/$m traj corr %.3f ≥ 0.90".format(c(r, "traj_corr")), c(r, "traj_corr") >= 0.90)
            assertTrue("stereo_movement/$m excursion kept (%.1f ≥ %.1f × 0.90)".format(c(r, "out_excursion_db"), c(r, "in_excursion_db")),
                c(r, "out_excursion_db") >= c(r, "in_excursion_db") * 0.90)
        }
        // 4. Centred voice + off-centre instruments: bias within ±1.1 dB, movement trajectory ≥ 0.65.
        for (sig in listOf("voice_center_inst_off", "voice_offcenter_instruments")) {
            for (m in modes) {
                val r = rowOf(sig, "v033", m)
                assertTrue("$sig/$m bias %+.2f within ±1.1 dB".format(c(r, "bias_mean_db")), abs(c(r, "bias_mean_db")) <= 1.1)
                assertTrue("$sig/$m traj corr %.3f ≥ 0.65".format(c(r, "traj_corr")), c(r, "traj_corr") >= 0.65)
            }
        }
        // 5. Phase-different channels: no false centring, phase character preserved (low correlation, wide side).
        for (m in modes) {
            val r = rowOf("phase_diff", "v033", m)
            assertTrue("phase_diff/$m |balance| %.2f ≤ 1.0".format(abs(c(r, "out_balance_db"))), abs(c(r, "out_balance_db")) <= 1.0)
            assertTrue("phase_diff/$m correlation %.2f ≤ 0.10".format(c(r, "out_corr")), c(r, "out_corr") <= 0.10)
            assertTrue("phase_diff/$m side %.1f%% ≥ 45%%".format(c(r, "out_side_pct")), c(r, "out_side_pct") >= 45.0)
        }
        // 6. Adaptive balance guard: bounded correction, active on moving material.
        for (r in v33Rows) {
            assertTrue("${r[0]}/${r[3]}: correction bounded ≤ 2 dB (%.3f)".format(c(r, "bal_corr_max_abs_db")), c(r, "bal_corr_max_abs_db") <= 2.0 + 1e-3)
        }
        val activeShare = v33Rows.count { c(it, "bal_corr_max_abs_db") > 0.05 }
        assertTrue("adaptive balance active on ≥ 60 % of the v0.33 renders ($activeShare/30)", activeShare >= 18)
        // 7. Global: v0.33 mean |bias| is not worse than v0.32 (signals whose input is not
        // hard-panned; hard pans have a −160 dB input balance and are checked separately above).
        fun meanAbs(rows: List<List<String>>, k: String) = rows.map { abs(c(it, k)) }.average()
        val softRows = { rs: List<List<String>> -> rs.filter { it[0] != "pan_left_hard" && it[0] != "pan_right_hard" } }
        assertTrue("v0.33 mean |bias| %.3f ≤ v0.32 %.3f + 0.05 (non hard-pan)".format(meanAbs(softRows(v33Rows), "bias_mean_db"), meanAbs(softRows(v32Rows), "bias_mean_db")),
            meanAbs(softRows(v33Rows), "bias_mean_db") <= meanAbs(softRows(v32Rows), "bias_mean_db") + 0.05)
        assertTrue("v0.33 mean |balance| %.3f ≤ v0.30 %.3f + 0.5".format(meanAbs(softRows(v33Rows), "out_balance_db"), meanAbs(softRows(v30Rows), "out_balance_db")),
            meanAbs(softRows(v33Rows), "out_balance_db") <= meanAbs(softRows(v30Rows), "out_balance_db") + 0.5)
    }
}
