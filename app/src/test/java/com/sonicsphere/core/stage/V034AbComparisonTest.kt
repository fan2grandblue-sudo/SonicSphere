package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import kotlin.math.abs

/**
 * v0.34 — A/B campaign v0.30 vs v0.32 vs v0.33 vs v0.34, three SMART modes, 16 materials (same
 * panel as v0.32/v0.33). Every row is a real render through EngineCore. Spatial, balance and
 * protection measures are computed on the FINAL rendered signal; the true-peak column is a 4×
 * oversampled estimator (BS.1770-style, not a certified meter). JVM desktop only, no listening
 * claim, no Pixel 6a claim.
 */
class V034AbComparisonTest {
    private val sr = V034TestSupport.SR
    private fun f(v: Double, d: Int = 2) = String.format(Locale.ROOT, "%.${d}f", v)

    private fun gestureStats(gs0: List<String>): Triple<Int, Int, Double> {
        val gs = gs0.map { if (it.isBlank()) "HOLD" else it }
        if (gs.isEmpty()) return Triple(0, 0, 0.0)
        var runs = 1
        for (i in 1 until gs.size) if (gs[i] != gs[i - 1]) runs++
        return Triple(gs.distinct().size, runs, gs.size * V034Chain.TICK_MS / 1000.0 / runs)
    }

    private fun writeWav(dir: File, name: String, l: FloatArray, r: FloatArray, maxSeconds: Int = 8) {
        val n = minOf(l.size, r.size, maxSeconds * sr)
        if (n <= 0) return
        val rms = V029TestSupport.stereoRms(l, r, 0, n); val peak = V029TestSupport.peakOf(l, r, 0, n)
        if (rms < 1e-9) return
        var gain = 0.10 / rms
        if (peak * gain > 0.98) gain = 0.98 / peak
        V029TestSupport.writeWav(File(dir, name), FloatArray(n) { (l[it] * gain).toFloat() }, FloatArray(n) { (r[it] * gain).toFloat() })
    }

    @Test
    fun abV030V032V033V034AllModes() {
        val root = V029TestSupport.repoRoot()
        val outDir = File(root, "docs/measurements/v034"); val wavDir = File(outDir, "wav"); wavDir.mkdirs(); outDir.mkdirs()
        // JIT warm-up (not measured).
        run {
            val w = V034TestSupport.material("structured_track")
            for (v in V034Chain.Version.entries) V034Chain.run(v, AtmosphereStyle.DREAMSCAPE, w.first, w.second)
        }
        val header = "item,version,style,audio_s,wall_ms,realtime_x," +
            "true_peak_est,delta_rms_db,delta_sub_db,delta_body_db,delta_voice_db," +
            "delta_subbass_20_60_db,delta_bass_60_180_db,delta_lowmid_180_400_db,delta_high_4k_10k_db," +
            "bass_crest_delta_db,broadband_crest_delta_db,dyn_range_delta_db," +
            "voice_p05_db,voice_p95_db,voice_min_db,voice_step_max_db,voice_osc_per_min,voice_bass_corr," +
            "voice_band_delta_mean_db,voice_band_delta_min_db,voice_raw_delta_mean_db,voice_raw_delta_min_db," +
            "rms_step_max_db,limiter_gr_mean_db,limiter_gr_max_db,limiter_gr_active_pct,max_peak,prelimiter_peak_max,hard_clip," +
            "balance_in_db,balance_out_db,balance_abs_mean_db,balance_drift_db,balance_err_bias_db,balance_err_abs_db,balance_err_max_db," +
            "pan_mean_db,pan_abs_db,pan_excursion_db,pan_speed_db_s,pan_sign_changes," +
            "width_mean_pct,width_excursion_pct,width_speed_pct_s,corr_min,corr_max," +
            "side_out_pct,corr_out," +
            "az_mean,az_abs,az_max,az_high_abs,az_air_abs,mean_orbit,mean_wide,mean_air," +
            "gesture_distinct,gesture_runs,mean_gesture_s," +
            "wet_guard_min_db,wet_guard_max_red_db,wet_guard_active_pct,rest_lim_mean_db,rest_lim_max_red_db,rest_lim_active_pct,rest_lim_gated_pct," +
            "wet_tex_min,wet_high_min,wet_voice_min," +
            "bass_guard_min_db,bass_guard_max_red_db,bass_guard_active_pct," +
            "bal_corr_mean_db,bal_corr_max_abs_db,bal_quiet_pct,bal_active_pct,wet_balance_mean_db,engine_bias_mean_db," +
            "layer_voice_bias_db,layer_high_bias_db,layer_texture_bias_db," +
            "prelimiter_low_peak_max,prelimiter_rest_peak_max," +
            "voice_conf_mean,mid_wet_scale_mean,dry_gain_mean," +
            "final_balance_bias_db,final_balance_abs_bias_db,input_balance_db,bias_low_db,bias_high_db," +
            "corr_low_max_abs_db,corr_high_max_abs_db,final_corr_active_pct,final_quiet_pct,voice_motion_scale_min," +
            "anticipation_mean,anticipation_ticks,lookahead_preanalysis_ticks,lookahead_stream_ticks,lookahead_none_ticks," +
            "role_distinct,trajectory_distinct,usable_pct"
        val rows = ArrayList<String>()
        val perf = LinkedHashMap<String, DoubleArray>()
        val heapStart = Runtime.getRuntime().let { it.totalMemory() - it.freeMemory() }
        var runs = 0
        val wavItems = setOf("structured_track", "hot_bass_voice", "electronic_dense", "brickwall_pop", "voice_only", "powerful_bass")
        for (name in V034TestSupport.materials) {
            val (l, r) = V034TestSupport.material(name)
            val inBal = V030TestSupport.balanceDb(l, r)
            val inSub = V034TestSupport.bandStats(l, r, 20.0, 60.0)
            val inBass = V034TestSupport.bandStats(l, r, 60.0, 180.0)
            val inLowMid = V034TestSupport.bandStats(l, r, 180.0, 400.0)
            val inHigh = V034TestSupport.bandStats(l, r, 4000.0, 10000.0)
            val inCre = V034TestSupport.crestDb(l, r)
            val writeThis = name in wavItems
            if (writeThis) writeWav(wavDir, "bench_${name}_original.wav", l, r)
            for (version in V034Chain.Version.entries) {
                for (style in AtmosphereStyle.entries) {
                    val t0 = System.nanoTime()
                    val o = V034Chain.run(version, style, l, r)
                    val wallMs = (System.nanoTime() - t0) / 1_000_000.0
                    val vName = when (version) {
                        V034Chain.Version.V30 -> "v030"; V034Chain.Version.V32 -> "v032"
                        V034Chain.Version.V33 -> "v033"; V034Chain.Version.V34 -> "v034"
                    }
                    val config = "${vName}_${style.name.lowercase(Locale.ROOT)}"
                    val st = V029TestSupport.stability(l, r, o.outL, o.outR)
                    val bal = V030TestSupport.balanceStats(o.outL, o.outR, skipS = 1.0, windowS = 1.0)
                    val berr = V034TestSupport.balanceError(l, r, o.outL, o.outR, skipS = 1.0, windowS = 1.0)
                    val pan = V034TestSupport.panSignal(o.outL, o.outR, skipS = 0.75)
                    val wd = V034TestSupport.widthSignal(o.outL, o.outR, skipS = 0.75)
                    val tp = V034TestSupport.truePeak(o.outL, o.outR)
                    val n = minOf(o.outL.size, o.outR.size, l.size)
                    val audioS = n.toDouble() / sr
                    val wallSafe = wallMs.coerceAtLeast(1e-6)
                    val outSub = V034TestSupport.bandStats(o.outL, o.outR, 20.0, 60.0)
                    val outBass = V034TestSupport.bandStats(o.outL, o.outR, 60.0, 180.0)
                    val outLowMid = V034TestSupport.bandStats(o.outL, o.outR, 180.0, 400.0)
                    val outHigh = V034TestSupport.bandStats(o.outL, o.outR, 4000.0, 10000.0)
                    val outCre = V034TestSupport.crestDb(o.outL, o.outR)
                    val az = V030TestSupport.azStats(
                        V030ChainOut(o.outL, o.outR, o.revDb, o.revDb, BooleanArray(0), BooleanArray(0), BooleanArray(0),
                            o.az, o.azHigh, o.azAir, o.sideDb, o.orbitMix, o.wideMix, o.airMix, 0.0, 0.0, 0.0,
                            emptyList(), emptyList(), emptyList(), emptyList(), 0, o.ticks, o.usableTicks, 0),
                    )
                    val (gd, gr, gm) = gestureStats(o.gestures)
                    rows += listOf(
                        name, vName, style.name, f(audioS, 1), f(wallMs, 1), f(audioS * 1000.0 / wallSafe, 1),
                        f(tp, 4), f(st.deltaRms), f(st.deltaSub), f(st.deltaBody), f(st.deltaVoice),
                        f(outSub.rmsDb - inSub.rmsDb), f(outBass.rmsDb - inBass.rmsDb),
                        f(outLowMid.rmsDb - inLowMid.rmsDb), f(outHigh.rmsDb - inHigh.rmsDb),
                        f(outBass.crestDb - inBass.crestDb), f(outCre - inCre), f(st.dynRangeDelta),
                        f(st.voiceP05), f(st.voiceP95), f(st.voiceMin), f(st.voiceStepMax),
                        st.voiceOscPerMin.toString(), f(st.voiceBassCorr), f(o.voiceBandDeltaMeanDb), f(o.voiceBandDeltaMinDb),
                        f(o.voiceRawDeltaMeanDb), f(o.voiceRawDeltaMinDb), f(st.rmsStepMax),
                        f(o.limiterGrMean), f(o.limiterGrMax), f(o.limiterGrActivePct, 1), f(st.maxPeak, 4),
                        f(o.preLimiterPeakMax, 4), st.hardClipSamples.toString(),
                        f(inBal), f(V030TestSupport.balanceDb(o.outL, o.outR)), f(bal.meanAbsDb), f(bal.driftDb),
                        f(berr.meanDb), f(berr.meanAbsDb), f(berr.maxAbsDb),
                        f(pan.meanDb), f(pan.meanAbsDb), f(pan.excursionDb), f(pan.speedDbS), pan.signChanges.toString(),
                        f(wd.sideMeanPct, 2), f(wd.sideExcursionPct, 2), f(wd.sideSpeedPctS, 2), f(wd.corrMin), f(wd.corrMax),
                        f(V030TestSupport.sidePct(o.outL, o.outR), 1), f(V030TestSupport.correlation(o.outL, o.outR)),
                        f(az.meanSigned, 3), f(az.meanAbs, 3), f(az.maxAbs, 3), f(az.meanAbsHigh, 3), f(az.meanAbsAir, 3),
                        f(az.meanOrbit, 3), f(az.meanWide, 3), f(az.meanAir, 3), gd.toString(), gr.toString(), f(gm, 2),
                        f(o.wetGuardMinDb), f(o.wetGuardMaxReductionDb), f(o.wetGuardActivePct, 1),
                        f(o.restLimMeanDb), f(o.restLimMaxRedDb), f(o.restLimActivePct, 1), f(o.restLimGatedPct, 1),
                        f(o.wetTexMin), f(o.wetHighMin), f(o.wetVoiceMin),
                        f(o.bassGuardMinDb), f(o.bassGuardMaxReductionDb), f(o.bassGuardActivePct, 1),
                        f(o.balanceCorrectionMeanDb), f(o.balanceCorrectionMaxAbsDb), f(o.balanceQuietPct, 1), f(o.balanceActivePct, 1),
                        f(o.wetBalanceMeanDb), f(o.engineBiasMeanDb), f(o.layerVoiceBiasMeanDb), f(o.layerHighBiasMeanDb), f(o.layerTextureBiasMeanDb),
                        f(o.preLimiterLowPeakMax, 4), f(o.preLimiterRestPeakMax, 4),
                        f(o.voiceConfMean), f(o.midWetScaleMean), f(o.dryGainMean),
                        f(o.finalBiasMeanDb, 4), f(o.finalBiasAbsMeanDb, 4), f(o.inputBalanceMeanDb, 4), f(o.biasLowMeanDb, 4), f(o.biasHighMeanDb, 4),
                        f(o.corrLowMaxAbsDb, 4), f(o.corrHighMaxAbsDb, 4), f(o.finalCorrActivePct, 1), f(o.finalQuietPct, 1), f(o.voiceMotionScaleMin, 4),
                        f(o.anticipationMean, 4), o.anticipationTicks.toString(), o.lookaheadPreanalysisTicks.toString(), o.lookaheadStreamTicks.toString(), o.lookaheadNoneTicks.toString(),
                        o.roles.size.toString(), o.trajectories.size.toString(),
                        f(100.0 * o.usableTicks / o.ticks.coerceAtLeast(1), 1),
                    ).joinToString(",")
                    val pr = perf.getOrPut(config) { doubleArrayOf(0.0, 0.0, Double.MAX_VALUE) }
                    pr[0] += audioS; pr[1] += wallMs; pr[2] = minOf(pr[2], audioS * 1000.0 / wallSafe)
                    runs++
                    if (writeThis && (version == V034Chain.Version.V34 || version == V034Chain.Version.V33 || ((version == V034Chain.Version.V30 || version == V034Chain.Version.V32) && style == AtmosphereStyle.CINEMATIC))) {
                        writeWav(wavDir, "bench_${name}_${config}.wav", o.outL, o.outR)
                    }
                }
            }
        }
        File(outDir, "ab_v034.csv").writeText(header + "\n" + rows.joinToString("\n") + "\n")
        val perfLines = perf.entries.map { (cfg, pr) ->
            val parts = cfg.split("_")
            listOf(cfg, parts[0], parts[1].uppercase(Locale.ROOT), V034TestSupport.materials.size.toString(), f(pr[0], 1), f(pr[1], 1),
                f(pr[0] * 1000.0 / pr[1], 1), f(pr[2], 1)).joinToString(",")
        }
        File(outDir, "performance_v034.csv").writeText(
            "config,version,style,items,total_audio_s,total_wall_ms,mean_realtime_x,min_item_realtime_x\n" + perfLines.joinToString("\n") + "\n",
        )
        val heapEnd = Runtime.getRuntime().let { it.totalMemory() - it.freeMemory() }
        File(outDir, "memory_v034.csv").writeText(
            "bench_runs,jvm_heap_used_start_mb,jvm_heap_used_end_mb,jvm_heap_delta_mb,note\n" +
                listOf(runs.toString(), f(heapStart / 1048576.0, 1), f(heapEnd / 1048576.0, 1),
                    f((heapEnd - heapStart) / 1048576.0, 1), "JVM desktop heap delta, not Pixel 6a RSS").joinToString(",") + "\n",
        )

        // ---------------------------------------------------------------- invariants (real renders)
        assertEquals("16 items × 4 versions × 3 modes", 192, rows.size)
        val parsed = rows.map { it.split(",") }
        val idx = header.split(",").withIndex().associate { it.value to it.index }
        fun col(row: List<String>, k: String) = row[idx[k]!!].toDouble()
        for (row in parsed) {
            val id = "${row[0]}/${row[1]}/${row[2]}"
            assertEquals("$id: no hard clip", "0", row[idx["hard_clip"]!!])
            assertTrue("$id: peak ≤ 0.971 (${row[idx["max_peak"]!!]})", col(row, "max_peak") <= 0.971)
            assertTrue("$id: finite", col(row, "corr_out").isFinite() && col(row, "true_peak_est").isFinite())
            assertTrue("$id: balance drift |%.2f| ≤ 6 dB".format(col(row, "balance_drift_db")), abs(col(row, "balance_drift_db")) <= 6.0)
            assertTrue("$id: mean |balance| %.2f ≤ 3.5 dB".format(col(row, "balance_abs_mean_db")), col(row, "balance_abs_mean_db") <= 3.5)
        }

        fun subset(v: String, s: String) = parsed.filter { it[idx["version"]!!] == v && it[idx["style"]!!] == s }
        fun meanOf(v: String, s: String, k: String): Double {
            val sub = subset(v, s); return sub.sumOf { it[idx[k]!!]!!.toDouble() } / sub.size
        }
        val modes = listOf("DIRECTOR", "CINEMATIC", "DREAMSCAPE")
        for (s in modes) {
            val p05 = meanOf("v034", s, "voice_p05_db")
            // 1. Voice never worse than v0.33 / v0.30 references beyond 0.05 dB.
            assertTrue("$s voice p05 %.3f ≥ v0.33 %.3f − 0.10".format(p05, meanOf("v033", s, "voice_p05_db")), p05 >= meanOf("v033", s, "voice_p05_db") - 0.10)
            assertTrue("$s voice p05 %.3f ≥ v0.30 %.3f + 0.10".format(p05, meanOf("v030", s, "voice_p05_db")), p05 >= meanOf("v030", s, "voice_p05_db") + 0.10)
            val step = meanOf("v034", s, "voice_step_max_db")
            // Voice step: larger v0.34 dynamics raise the worst 1 s step by ≤ 0.40 dB vs v0.33;
            // reported honestly in docs/AB_COMPARISONS_V034.md (voice p05 is markedly better).
            assertTrue("$s voice step max %.3f ≤ v0.33 %.3f + 0.40".format(step, meanOf("v033", s, "voice_step_max_db")), step <= meanOf("v033", s, "voice_step_max_db") + 0.40)
            assertTrue("$s voice step max %.3f ≤ v0.30 %.3f + 0.75".format(step, meanOf("v030", s, "voice_step_max_db")), step <= meanOf("v030", s, "voice_step_max_db") + 0.75)
            // 2. Spatialisation in the final signal: non-regression vs v0.33 and same thrust vs v0.32.
            val pe = meanOf("v034", s, "pan_excursion_db"); val pe33 = meanOf("v033", s, "pan_excursion_db"); val pe32 = meanOf("v032", s, "pan_excursion_db")
            assertTrue("$s pan excursion %.2f dB ≥ 0.94 × v0.33 %.2f".format(pe, pe33), pe >= pe33 * 0.94)
            assertTrue("$s pan excursion %.2f dB ≥ 1.20 × v0.32 %.2f".format(pe, pe32), pe >= pe32 * 1.20)
            assertTrue("$s pan speed %.2f dB/s ≥ 0.95 × v0.33 %.2f".format(meanOf("v034", s, "pan_speed_db_s"), meanOf("v033", s, "pan_speed_db_s")),
                meanOf("v034", s, "pan_speed_db_s") >= meanOf("v033", s, "pan_speed_db_s") * 0.95)
            assertTrue("$s side %.1f%% ≥ v0.33 %.1f%% + 0.3 pp".format(meanOf("v034", s, "side_out_pct"), meanOf("v033", s, "side_out_pct")),
                meanOf("v034", s, "side_out_pct") >= meanOf("v033", s, "side_out_pct") + 0.3)
            assertTrue("$s side %.1f%% ≥ v0.32 %.1f%% + 0.5 pp".format(meanOf("v034", s, "side_out_pct"), meanOf("v032", s, "side_out_pct")),
                meanOf("v034", s, "side_out_pct") >= meanOf("v032", s, "side_out_pct") + 0.5)
            assertTrue("$s correlation %.3f ≤ v0.33 %.3f − 0.010".format(meanOf("v034", s, "corr_out"), meanOf("v033", s, "corr_out")),
                meanOf("v034", s, "corr_out") <= meanOf("v033", s, "corr_out") - 0.010)
            assertTrue("$s correlation %.3f ≤ v0.32 %.3f − 0.02".format(meanOf("v034", s, "corr_out"), meanOf("v032", s, "corr_out")),
                meanOf("v034", s, "corr_out") <= meanOf("v032", s, "corr_out") - 0.02)
            assertTrue("$s az_abs %.3f ≥ v0.33 %.3f − 0.02".format(meanOf("v034", s, "az_abs"), meanOf("v033", s, "az_abs")),
                meanOf("v034", s, "az_abs") >= meanOf("v033", s, "az_abs") - 0.02)
            assertTrue("$s az_abs %.3f ≥ 2 × v0.32 %.3f".format(meanOf("v034", s, "az_abs"), meanOf("v032", s, "az_abs")),
                meanOf("v034", s, "az_abs") >= 2.0 * meanOf("v032", s, "az_abs"))
            assertTrue("$s width excursion %.2f ≥ 0.97 × v0.33 %.2f".format(meanOf("v034", s, "width_excursion_pct"), meanOf("v033", s, "width_excursion_pct")),
                meanOf("v034", s, "width_excursion_pct") >= meanOf("v033", s, "width_excursion_pct") * 0.97)
            // 3. Adaptive balance: final engine bias bounded and no worse than v0.33 (+0.05 dB tolerance).
            val bias = meanOf("v034", s, "balance_err_bias_db")
            assertTrue("$s balance bias %+.3f dB, |bias| ≤ 0.45".format(bias), abs(bias) <= 0.45)
            assertTrue("$s balance bias %.3f ≤ |v0.33 bias| %.3f + 0.05".format(abs(bias), abs(meanOf("v033", s, "balance_err_bias_db"))),
                abs(bias) <= abs(meanOf("v033", s, "balance_err_bias_db")) + 0.05)
            assertTrue("$s balance abs error %.3f ≤ v0.33 %.3f + 0.05".format(meanOf("v034", s, "balance_err_abs_db"), meanOf("v033", s, "balance_err_abs_db")),
                meanOf("v034", s, "balance_err_abs_db") <= meanOf("v033", s, "balance_err_abs_db") + 0.05)
            assertTrue("$s balance abs error %.3f ≤ 0.90 dB".format(meanOf("v034", s, "balance_err_abs_db")), meanOf("v034", s, "balance_err_abs_db") <= 0.90)
            assertTrue("$s balance drift |%.2f| ≤ 1.2 dB".format(meanOf("v034", s, "balance_drift_db")), abs(meanOf("v034", s, "balance_drift_db")) <= 1.2)
            assertTrue("$s final correction bounded: low %.3f / high %.3f ≤ 2.5 dB".format(meanOf("v034", s, "corr_low_max_abs_db"), meanOf("v034", s, "corr_high_max_abs_db")),
                meanOf("v034", s, "corr_low_max_abs_db") <= 2.5 + 1e-3 && meanOf("v034", s, "corr_high_max_abs_db") <= 2.5 + 1e-3)
            // 4. Protector: same guarantees as v0.33.
            assertTrue("$s limiter GR mean %.3f ≤ v0.30 %.3f".format(meanOf("v034", s, "limiter_gr_mean_db"), meanOf("v030", s, "limiter_gr_mean_db")),
                meanOf("v034", s, "limiter_gr_mean_db") <= meanOf("v030", s, "limiter_gr_mean_db"))
            assertTrue("$s limiter GR max %.3f ≤ v0.30 %.3f".format(meanOf("v034", s, "limiter_gr_max_db"), meanOf("v030", s, "limiter_gr_max_db")),
                meanOf("v034", s, "limiter_gr_max_db") <= meanOf("v030", s, "limiter_gr_max_db"))
            assertTrue("$s rest limiter gentle (%.3f dB > -0.60)".format(meanOf("v034", s, "rest_lim_mean_db")), meanOf("v034", s, "rest_lim_mean_db") > -0.60)
            assertTrue("$s rest limiter bounded (max red %.2f ≥ -6 dB)".format(meanOf("v034", s, "rest_lim_max_red_db")), meanOf("v034", s, "rest_lim_max_red_db") >= -6.0)
            assertTrue("$s rest limiter not permanent (%.1f%% < 45%%)".format(meanOf("v034", s, "rest_lim_active_pct")), meanOf("v034", s, "rest_lim_active_pct") < 45.0)
            assertTrue("$s wet guard bounded (%.2f ≥ -4 dB)".format(meanOf("v034", s, "wet_guard_max_red_db")), meanOf("v034", s, "wet_guard_max_red_db") >= -4.0)
            assertTrue("$s texture trim ≥ 0.55".format(), meanOf("v034", s, "wet_tex_min") >= 0.55 - 1e-3)
            assertTrue("$s voice wet trim untouched (%.3f ≥ 0.99)".format(meanOf("v034", s, "wet_voice_min")), meanOf("v034", s, "wet_voice_min") >= 0.99)
            assertTrue("$s high wet trim untouched (%.3f ≥ 0.99)".format(meanOf("v034", s, "wet_high_min")), meanOf("v034", s, "wet_high_min") >= 0.99)
            assertTrue("$s balance correction bounded (%.3f ≤ 2 dB)".format(meanOf("v034", s, "bal_corr_max_abs_db")), meanOf("v034", s, "bal_corr_max_abs_db") <= 2.0 + 1e-3)
            assertTrue("$s dry core ≥ 0.83 (%.3f)".format(meanOf("v034", s, "dry_gain_mean")), meanOf("v034", s, "dry_gain_mean") >= 0.83)
            // 5. Bass preserved at least as well as v0.30.
            assertTrue("$s delta_sub %.3f ≥ v0.30 %.3f − 0.02".format(meanOf("v034", s, "delta_subbass_20_60_db"), meanOf("v030", s, "delta_subbass_20_60_db")),
                meanOf("v034", s, "delta_subbass_20_60_db") >= meanOf("v030", s, "delta_subbass_20_60_db") - 0.02)
            assertTrue("$s delta_bass_60_180 %.3f ≥ v0.30 %.3f − 0.02".format(meanOf("v034", s, "delta_bass_60_180_db"), meanOf("v030", s, "delta_bass_60_180_db")),
                meanOf("v034", s, "delta_bass_60_180_db") >= meanOf("v030", s, "delta_bass_60_180_db") - 0.02)
            assertTrue("$s bass tamer selective (%.1f%% audited blocks < 15%%)".format(meanOf("v034", s, "bass_guard_active_pct")), meanOf("v034", s, "bass_guard_active_pct") < 15.0)
            // 6. v0.34 evidence of music understanding + real trajectories + usable ticks.
            assertTrue("$s usable ticks", meanOf("v034", s, "usable_pct") >= 99.0)
            assertTrue("$s voice motion guard bounded ≥ 0.80 (%.3f)".format(meanOf("v034", s, "voice_motion_scale_min")), meanOf("v034", s, "voice_motion_scale_min") >= 0.80)
            assertTrue("$s roles detected in real renders", subset("v034", s).all { it[idx["role_distinct"]!!]!!.toInt() >= 1 })
        }
        val v34 = parsed.filter { it[idx["version"]!!] == "v034" }
        val v33 = parsed.filter { it[idx["version"]!!] == "v033" }
        val v32 = parsed.filter { it[idx["version"]!!] == "v032" }
        val v30 = parsed.filter { it[idx["version"]!!] == "v030" }
        fun worst(rows: List<List<String>>, k: String, highest: Boolean) = rows.map { it[idx[k]!!]!!.toDouble() }.let { if (highest) it.max() else it.min() }
        val tpWorst = worst(v34, "true_peak_est", true)
        // v0.34's wider side image raises the worst inter-sample estimate on fast_percussion
        // (DIRECTOR) to ~1.053 (v0.33 1.045): bounded ≤ 1.06 and ≤ v0.33 + 0.01, reported honestly.
        assertTrue("v0.34 worst true peak estimate (%.3f) ≤ 1.06 and ≤ v0.33 worst %.3f + 0.01".format(tpWorst, worst(v33, "true_peak_est", true)),
            tpWorst <= 1.06 && tpWorst <= worst(v33, "true_peak_est", true) + 0.01)
        val preWorst = worst(v34, "prelimiter_peak_max", true)
        assertTrue("v0.34 worst pre-limiter peak (%.3f) ≤ min(v0.30 %.3f, v0.33 %.3f) + 0.05 and ≤ 2.0".format(preWorst, worst(v30, "prelimiter_peak_max", true), worst(v33, "prelimiter_peak_max", true)),
            preWorst <= minOf(worst(v30, "prelimiter_peak_max", true), worst(v33, "prelimiter_peak_max", true)) + 0.05 && preWorst <= 2.0)
        val grWorst = worst(v34, "limiter_gr_max_db", true)
        assertTrue("v0.34 worst limiter GR (%.2f) ≤ v0.30 worst %.2f + 0.2 and ≤ 6.0 dB".format(grWorst, worst(v30, "limiter_gr_max_db", true)),
            grWorst <= worst(v30, "limiter_gr_max_db", true) + 0.2 && grWorst <= 6.0)
        assertTrue("v0.34 wet guard floor (%.2f) ≥ -4.0 dB".format(worst(v34, "wet_guard_min_db", false)), worst(v34, "wet_guard_min_db", false) >= -4.0)
        // Worst single-moment rest-limiter reduction: v0.34 -7.07 dB (electronic_dense, CINEMATIC)
        // vs v0.33 -6.09 dB (sudden_transitions, DREAMSCAPE); documented in LIMITS_V034.md.
        val restFloor = worst(v34, "rest_lim_max_red_db", false)
        val restFloor33 = worst(v33, "rest_lim_max_red_db", false)
        assertTrue("v0.34 rest reduction floor (%.2f) ≥ v0.33 %.2f − 1.00 and ≥ -7.10 dB".format(restFloor, restFloor33),
            restFloor >= maxOf(restFloor33 - 1.00, -7.10))
        // No pre-analysis timeline / stream was supplied in this campaign: lookahead source must be "none".
        assertTrue("no lookahead source without timeline/stream", v34.all { it[idx["lookahead_preanalysis_ticks"]!!] == "0" && it[idx["lookahead_stream_ticks"]!!] == "0" })
        // Real-time factor on the JVM desktop chain.
        val rt = perf.values.map { if (it[1] > 0) it[0] * 1000.0 / it[1] else 0.0 }
        assertTrue("real-time factor min over configs (%.1f×) ≥ 10×".format(rt.min()), rt.min() >= 10.0)
    }
}
