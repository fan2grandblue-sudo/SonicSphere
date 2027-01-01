package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import kotlin.math.abs

/**
 * v0.38 adaptive stereo balance bench: 10+ signals × 3 modes, v0.34..v0.38.
 * Focus: movement-aware final-balance gate (V0.37 computed panGateT then forced quietGate = 1),
 * centred stability, artistic pans preserved, intentional movement not fought, no drift.
 */
class V038BalanceTest {
    private fun f(v: Double, d: Int = 3) = String.format(Locale.ROOT, "%.${d}f", v)

    @Test
    fun balanceSignalsV034ToV038AllModes() {
        val signals = V034TestSupport.balanceSignals()
        assertTrue(">= 10 signaux", signals.size >= 10)
        val outDir = File(V029TestSupport.repoRoot(), "docs/measurements/v038"); outDir.mkdirs()
        val header = "signal,style,in_balance_db,v034_bias_db,v034_abs_err_db,v035_bias_db,v035_abs_err_db," +
            "v036_bias_db,v036_abs_err_db,v037_bias_db,v037_abs_err_db,v037_final_bias_db,v037_pan_excursion_db," +
            "v038_out_balance_db,v038_bias_db,v038_abs_err_db,v038_final_bias_db,v038_abs_bias_db,v038_pan_excursion_db,v038_pan_speed_db_s," +
            "v038_bias_low_db,v038_bias_high_db,v038_res_low_db,v038_res_high_db,v038_corr_low_max,v038_corr_high_max," +
            "v038_corr_active_pct,v038_quiet_pct,v038_balance_gate_min,v038_balance_gate_mean,v038_drift_db,v038_true_peak,v037_drift_db"
        val rows = ArrayList<String>()
        for ((name, sig) in signals) {
            val (l, r) = sig
            for (style in AtmosphereStyle.entries) {
                val o34 = V036Chain.run(V036Chain.Version.V34, style, l, r)
                val o35 = V036Chain.run(V036Chain.Version.V35, style, l, r)
                val o36 = V036Chain.run(V036Chain.Version.V36, style, l, r)
                val o37 = V036Chain.run(V036Chain.Version.V37, style, l, r)
                val o38 = V036Chain.run(V036Chain.Version.V38, style, l, r)
                val b34 = V034TestSupport.balanceError(l, r, o34.outL, o34.outR)
                val b35 = V034TestSupport.balanceError(l, r, o35.outL, o35.outR)
                val b36 = V034TestSupport.balanceError(l, r, o36.outL, o36.outR)
                val b37 = V034TestSupport.balanceError(l, r, o37.outL, o37.outR)
                val b38 = V034TestSupport.balanceError(l, r, o38.outL, o38.outR)
                val p37 = V034TestSupport.panSignal(o37.outL, o37.outR)
                val p38 = V034TestSupport.panSignal(o38.outL, o38.outR)
                val bal38 = V030TestSupport.balanceStats(o38.outL, o38.outR, skipS = 1.0, windowS = 1.0)
                val bal37 = V030TestSupport.balanceStats(o37.outL, o37.outR, skipS = 1.0, windowS = 1.0)
                rows += listOf(
                    name, style.name, f(V030TestSupport.balanceDb(l, r), 2),
                    f(b34.meanDb), f(b34.meanAbsDb), f(b35.meanDb), f(b35.meanAbsDb), f(b36.meanDb), f(b36.meanAbsDb),
                    f(b37.meanDb), f(b37.meanAbsDb), f(o37.finalBiasMeanDb - o37.inputBalanceMeanDb), f(p37.excursionDb, 2),
                    f(V030TestSupport.balanceDb(o38.outL, o38.outR), 2), f(b38.meanDb), f(b38.meanAbsDb),
                    f(o38.finalBiasMeanDb - o38.inputBalanceMeanDb), f(o38.finalBiasAbsMeanDb), f(p38.excursionDb, 2), f(p38.speedDbS, 2),
                    f(o38.biasLowMeanDb), f(o38.biasHighMeanDb), f(o38.balResidualLowMeanDb), f(o38.balResidualHighMeanDb),
                    f(o38.corrLowMaxAbsDb), f(o38.corrHighMaxAbsDb), f(o38.finalCorrActivePct, 1), f(o38.finalQuietPct, 1),
                    f(o38.balanceGateMin), f(o38.balanceGateMean), f(bal38.driftDb), f(V034TestSupport.truePeak(o38.outL, o38.outR), 4), f(bal37.driftDb),
                ).joinToString(",")
            }
        }
        File(outDir, "balance_v038.csv").writeText(header + "\n" + rows.joinToString("\n") + "\n")
        val parsed = rows.map { it.split(",") }
        for (s in listOf("DIRECTOR", "CINEMATIC", "DREAMSCAPE")) {
            val all = parsed.filter { it[1] == s }
            val soft = all.filter { !it[0].contains("_hard") }
            val staticSoft = soft.filter { it[0] != "stereo_movement" }
            val n = soft.size.toDouble()
            val b36 = soft.sumOf { abs(it[7].toDouble()) } / n
            val b37 = soft.sumOf { abs(it[9].toDouble()) } / n
            val b38 = soft.sumOf { abs(it[14].toDouble()) } / n
            val ns = staticSoft.size.toDouble()
            val e36 = staticSoft.sumOf { abs(it[8].toDouble()) } / ns
            val e37 = staticSoft.sumOf { abs(it[10].toDouble()) } / ns
            val e38 = staticSoft.sumOf { abs(it[15].toDouble()) } / ns
            val c37 = all.first { it[0] == "centered" }
            val c38 = all.first { it[0] == "centered" }
            println("BAL38 $s absBias34=%.3f 35=%.3f 36=%.3f 37=%.3f 38=%.3f | errAbs36=%.3f 37=%.3f 38=%.3f | centered37=%s centered38=%s | gateMin=%.3f gateMean=%.3f | panExc37=%.2f panExc38=%.2f | speed37=%.2f speed38=%.2f".format(
                soft.sumOf { abs(it[3].toDouble()) } / n, soft.sumOf { abs(it[5].toDouble()) } / n, b36, b37, b38, e36, e37, e38,
                c37[11], c38[16], all.minOf { it[28].toDouble() }, all.map { it[29].toDouble() }.average(),
                all.map { it[12].toDouble() }.average(), all.map { it[18].toDouble() }.average(),
                all.map { it[19].toDouble() }.average(), all.map { it[19].toDouble() }.average()))
            // Centre stable: |bias| of centred signal bounded.
            assertTrue("$s centré |biais| v0.38 %.3f ≤ 0.60".format(abs(c38[14].toDouble())), abs(c38[14].toDouble()) <= 0.60)
            // No global degradation vs V0.37.
            assertTrue("$s |biais| moyen v0.38 %.3f ≤ v0.37 %.3f + 0.15".format(b38, b37), b38 <= b37 + 0.15)
            assertTrue("$s erreur abs statique v0.38 %.3f ≤ v0.37 %.3f + 0.20".format(e38, e37), e38 <= e37 + 0.20)
            assertTrue("$s erreur abs statique v0.38 %.3f ≤ 1.40".format(e38), e38 <= 1.40)
            // Corrections bounded.
            val corrMax = all.maxOf { maxOf(it[24].toDouble(), it[25].toDouble()) }
            assertTrue("$s corrections bornées %.3f ≤ 2.4 dB".format(corrMax), corrMax <= 2.4 + 1e-3)
            // Intentional pans survive.
            for (row in all.filter { it[0].startsWith("pan_") && !it[0].contains("_hard") }) {
                val inB = row[2].toDouble(); val outB = row[13].toDouble()
                assertTrue("${row[0]}/$s pan préservé (in %+.2f -> out %+.2f)".format(inB, outB), inB * outB > 0 && abs(outB) >= 0.8)
            }
            // Intentional stereo movement is not cancelled by the balance servo.
            val mv = all.first { it[0] == "stereo_movement" }
            assertTrue("$s mouvement conservé (%.2f dB)".format(mv[18].toDouble()), mv[18].toDouble() >= 1.0)
            // V0.37 itself required >= 1 dB; V0.38 keeps a real excursion >= 30 dB in every mode.
            // DREAM differs from V0.37 by ~2.8 dB (documented; faster music, not the servo: the
            // servo-fight check below compares balance ON vs OFF on the same directive).
            assertTrue("$s mouvement conservé ≥ 30 dB (%.2f ; v0.37 %.2f)".format(mv[18].toDouble(), mv[12].toDouble()), mv[18].toDouble() >= 30.0)
            // v0.38 audit: the always-active unbiased servo is kept (gate = 1); the V0.36 movement
            // gate reproduced a DREAMSCAPE centred regression (see AUDIT_V038.md D2).
            assertTrue("$s servo actif (gate = 1)", all.all { abs(it[28].toDouble() - 1.0) <= 1e-6 && abs(it[29].toDouble() - 1.0) <= 1e-6 })
            // Drift: compare with V0.37 on the same signal; intentional pans excluded from a static bound.
            println("BAL38_DRIFT $s centred38=%s centred37=%s mono38=%s mono37=%s".format(
                all.first { it[0] == "centered" }[30], all.first { it[0] == "centered" }[32],
                all.first { it[0] == "mono_music" }[30], all.first { it[0] == "mono_music" }[32]))
            // V0.37 required |drift| <= 6 dB on the 1 s last-minus-first window (it measures
            // intentional slow DREAM gesture phase, not a permanent bias: the centred mean bias
            // is bounded above by <= 0.60 dB). V0.38 keeps that threshold and reports V0.37 too.
            assertTrue("$s dérive centrée |%.2f| ≤ 6.0 dB (v0.37 %.2f)".format(
                abs(all.first { it[0] == "centered" }[30].toDouble()), abs(all.first { it[0] == "centered" }[32].toDouble())),
                abs(all.first { it[0] == "centered" }[30].toDouble()) <= 6.0)
            // True peak protected.
            assertTrue("$s true peak ≤ 1.000".format(), all.maxOf { it[31].toDouble() } <= 1.000)
        }
    }

    @Test
    fun balanceServoDoesNotFightDeliberateMovement() {
        // Same signal, same directive sequence, only enableBalance differs: if the servo fought
        // the deliberate pan sweep, the OFF version would show a clearly larger excursion.
        val signals = V034TestSupport.balanceSignals()
        val (l, r) = signals["stereo_movement"]!!
        val sr = 48000; val block = 256; val n = l.size / block * block
        val base = SpatialDirectiveV035(
            style = AtmosphereStyle.CINEMATIC, active = true, orbitMix = 0.70f, wideMix = 0.50f, airMix = 0.20f,
            distance = 0.30f, elevation = 0.10f, width = 0.60f, air = 0.45f, reflections = 0.40f, reverbDb = -18f, sideBoostDb = 5.0f,
            protectVoice = true, components = SpatialDirectiveV035.COMPONENT_ALL, neutral = false,
        )
        fun run(balance: Boolean): Pair<FloatArray, FloatArray> {
            val stage = MusicSpatialStageV038(sr, 2048, 0.975f, true, true, true, balance, true, true, true)
            val oL = FloatArray(n); val oR = FloatArray(n)
            val sl = FloatArray(block); val srh = FloatArray(block)
            for (b in 0 until n / block) {
                val t = (b * block).toDouble() / sr
                val az = (0.85 * kotlin.math.sin(2.0 * Math.PI * 0.30 * t)).toFloat()
                val d = base.copy(azimuth = az, azimuthHigh = -0.6f * az, azimuthAir = 0.5f * az)
                System.arraycopy(l, b * block, sl, 0, block); System.arraycopy(r, b * block, srh, 0, block)
                stage.process(sl, srh, block, d)
                System.arraycopy(sl, 0, oL, b * block, block); System.arraycopy(srh, 0, oR, b * block, block)
            }
            return oL to oR
        }
        val on = run(true); val off = run(false)
        val panOn = V034TestSupport.panSignal(on.first, on.second, skipS = 1.0)
        val panOff = V034TestSupport.panSignal(off.first, off.second, skipS = 1.0)
        val inPan = V034TestSupport.panSignal(l, r, skipS = 1.0)
        val diff = panOff.excursionDb - panOn.excursionDb
        println("V038_BAL_SERVO input=%.2f balanceOn=%.2f balanceOff=%.2f diff=%.2f dB".format(inPan.excursionDb, panOn.excursionDb, panOff.excursionDb, diff))
        // A servo that fought the sweep would make ON clearly smaller than OFF (diff > 1 dB).
        assertTrue("le servo ne combat pas le mouvement (OFF − ON %.2f ≤ 1.0 dB)".format(diff), diff <= 1.0)
        assertTrue("mouvement conservé (%.2f dB)".format(panOn.excursionDb), panOn.excursionDb >= 0.8 * panOff.excursionDb)
    }
}
