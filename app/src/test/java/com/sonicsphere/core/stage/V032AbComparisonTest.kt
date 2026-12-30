package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * v0.32 — A/B campaign v0.30 vs v0.31 vs v0.32, three SMART modes, 16 materials (the v0.30/v0.31
 * panel plus complementary synthetic cases: voice alone, voice+bass, dense, compressed, fast
 * transients, asymmetric stereo, saturated source, calm, transitions, with/without voice).
 * No commercial track, no Pixel 6a and no human listening claim.
 */
class V032AbComparisonTest {
    private val sr = V032TestSupport.SR
    private fun f(v: Double, d: Int = 2) = String.format(Locale.ROOT, "%.${d}f", v)

    private fun gestureStats(gs0: List<String>): Triple<Int, Int, Double> {
        val gs = gs0.map { if (it.isBlank()) "HOLD" else it }
        if (gs.isEmpty()) return Triple(0, 0, 0.0)
        var runs = 1
        for (i in 1 until gs.size) if (gs[i] != gs[i - 1]) runs++
        return Triple(gs.distinct().size, runs, gs.size * V032Chain.TICK_MS / 1000.0 / runs)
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
    fun abV030V031V032AllModes() {
        val root = V029TestSupport.repoRoot()
        val outDir = File(root, "docs/measurements/v032"); val wavDir = File(outDir, "wav"); wavDir.mkdirs(); outDir.mkdirs()
        // JIT warm-up (not measured).
        run {
            val w = V032TestSupport.material("structured_track")
            V032Chain.run(V032Chain.Version.V30, AtmosphereStyle.DREAMSCAPE, w.first, w.second)
            V032Chain.run(V032Chain.Version.V31, AtmosphereStyle.DREAMSCAPE, w.first, w.second)
            V032Chain.run(V032Chain.Version.V32, AtmosphereStyle.DREAMSCAPE, w.first, w.second)
        }
        val header = "item,version,style,audio_s,wall_ms,realtime_x," +
            "delta_rms_db,delta_sub_db,delta_body_db,delta_voice_db," +
            "delta_subbass_20_60_db,delta_bass_60_180_db,delta_lowmid_180_400_db,delta_high_4k_10k_db," +
            "bass_crest_delta_db,broadband_crest_delta_db,dyn_range_delta_db," +
            "voice_p05_db,voice_p95_db,voice_min_db,voice_step_max_db,voice_osc_per_min,voice_bass_corr," +
            "voice_band_delta_mean_db,voice_band_delta_min_db,voice_raw_delta_mean_db,voice_raw_delta_min_db," +
            "rms_step_max_db,limiter_gr_mean_db,limiter_gr_max_db,limiter_gr_active_pct,max_peak,prelimiter_peak_max,hard_clip," +
            "balance_in_db,balance_out_db,balance_abs_mean_db,balance_drift_db,side_out_pct,corr_out," +
            "az_mean,az_abs,az_max,az_high_abs,az_air_abs,mean_orbit,mean_wide,mean_air," +
            "gesture_distinct,gesture_runs,mean_gesture_s," +
            "wet_guard_min_db,wet_guard_max_red_db,wet_guard_active_pct," +
            "rest_lim_mean_db,rest_lim_max_red_db,rest_lim_active_pct," +
            "wet_tex_min,wet_high_min,wet_voice_min," +
            "bass_guard_min_db,bass_guard_max_red_db,bass_guard_active_pct," +
            "voice_conf_mean,mid_wet_scale_mean,dry_gain_mean,usable_pct"
        val rows = ArrayList<String>()
        val perf = LinkedHashMap<String, DoubleArray>()
        val heapStart = Runtime.getRuntime().let { it.totalMemory() - it.freeMemory() }
        var runs = 0
        val wavItems = setOf("structured_track", "hot_bass_voice", "electronic_dense", "brickwall_pop", "voice_only", "powerful_bass")
        for (name in V032TestSupport.materials) {
            val (l, r) = V032TestSupport.material(name)
            val inBal = V030TestSupport.balanceDb(l, r)
            val inSub = V032TestSupport.bandStats(l, r, 20.0, 60.0)
            val inBass = V032TestSupport.bandStats(l, r, 60.0, 180.0)
            val inLowMid = V032TestSupport.bandStats(l, r, 180.0, 400.0)
            val inHigh = V032TestSupport.bandStats(l, r, 4000.0, 10000.0)
            val inCre = V032TestSupport.crestDb(l, r)
            val writeThis = name in wavItems
            if (writeThis) writeWav(wavDir, "bench_${name}_original.wav", l, r)
            for (version in V032Chain.Version.entries) {
                for (style in AtmosphereStyle.entries) {
                    val t0 = System.nanoTime()
                    val o = V032Chain.run(version, style, l, r)
                    val wallMs = (System.nanoTime() - t0) / 1_000_000.0
                    val vName = when (version) {
                        V032Chain.Version.V30 -> "v030"; V032Chain.Version.V31 -> "v031"; V032Chain.Version.V32 -> "v032"
                    }
                    val config = "${vName}_${style.name.lowercase(Locale.ROOT)}"
                    val st = V029TestSupport.stability(l, r, o.outL, o.outR)
                    val bal = V030TestSupport.balanceStats(o.outL, o.outR, skipS = 1.0, windowS = 1.0)
                    val n = minOf(o.outL.size, o.outR.size, l.size)
                    val audioS = n.toDouble() / sr
                    val wallSafe = wallMs.coerceAtLeast(1e-6)
                    val outSub = V032TestSupport.bandStats(o.outL, o.outR, 20.0, 60.0)
                    val outBass = V032TestSupport.bandStats(o.outL, o.outR, 60.0, 180.0)
                    val outLowMid = V032TestSupport.bandStats(o.outL, o.outR, 180.0, 400.0)
                    val outHigh = V032TestSupport.bandStats(o.outL, o.outR, 4000.0, 10000.0)
                    val outCre = V032TestSupport.crestDb(o.outL, o.outR)
                    val az = V030TestSupport.azStats(
                        V030ChainOut(o.outL, o.outR, o.revDb, o.revDb, BooleanArray(0), BooleanArray(0), BooleanArray(0),
                            o.az, o.azHigh, o.azAir, o.sideDb, o.orbitMix, o.wideMix, o.airMix, 0.0, 0.0, 0.0,
                            emptyList(), emptyList(), emptyList(), emptyList(), 0, o.ticks, o.usableTicks, 0),
                    )
                    val (gd, gr, gm) = gestureStats(o.gestures)
                    rows += listOf(
                        name, vName, style.name, f(audioS, 1), f(wallMs, 1), f(audioS * 1000.0 / wallSafe, 1),
                        f(st.deltaRms), f(st.deltaSub), f(st.deltaBody), f(st.deltaVoice),
                        f(outSub.rmsDb - inSub.rmsDb), f(outBass.rmsDb - inBass.rmsDb),
                        f(outLowMid.rmsDb - inLowMid.rmsDb), f(outHigh.rmsDb - inHigh.rmsDb),
                        f(outBass.crestDb - inBass.crestDb), f(outCre - inCre), f(st.dynRangeDelta),
                        f(st.voiceP05), f(st.voiceP95), f(st.voiceMin), f(st.voiceStepMax),
                        st.voiceOscPerMin.toString(), f(st.voiceBassCorr), f(o.voiceBandDeltaMeanDb), f(o.voiceBandDeltaMinDb),
                        f(o.voiceRawDeltaMeanDb), f(o.voiceRawDeltaMinDb), f(st.rmsStepMax),
                        f(o.limiterGrMean), f(o.limiterGrMax), f(o.limiterGrActivePct, 1), f(st.maxPeak, 3),
                        f(o.preLimiterPeakMax, 3), st.hardClipSamples.toString(),
                        f(inBal), f(V030TestSupport.balanceDb(o.outL, o.outR)), f(bal.meanAbsDb), f(bal.driftDb),
                        f(V030TestSupport.sidePct(o.outL, o.outR), 1), f(V030TestSupport.correlation(o.outL, o.outR)),
                        f(az.meanSigned, 3), f(az.meanAbs, 3), f(az.maxAbs, 3), f(az.meanAbsHigh, 3), f(az.meanAbsAir, 3),
                        f(az.meanOrbit, 3), f(az.meanWide, 3), f(az.meanAir, 3), gd.toString(), gr.toString(), f(gm, 2),
                        f(o.wetGuardMinDb), f(o.wetGuardMaxReductionDb), f(o.wetGuardActivePct, 1),
                        f(o.restLimMeanDb), f(o.restLimMaxRedDb), f(o.restLimActivePct, 1),
                        f(o.wetTexMin), f(o.wetHighMin), f(o.wetVoiceMin),
                        f(o.bassGuardMinDb), f(o.bassGuardMaxReductionDb), f(o.bassGuardActivePct, 1),
                        f(o.voiceConfMean), f(o.midWetScaleMean), f(o.dryGainMean),
                        f(100.0 * o.usableTicks / o.ticks.coerceAtLeast(1), 1),
                    ).joinToString(",")
                    val pr = perf.getOrPut(config) { doubleArrayOf(0.0, 0.0, Double.MAX_VALUE) }
                    pr[0] += audioS; pr[1] += wallMs; pr[2] = minOf(pr[2], audioS * 1000.0 / wallSafe)
                    runs++
                    if (writeThis) {
                        if (version == V032Chain.Version.V32 || (version == V032Chain.Version.V31 && style == AtmosphereStyle.DREAMSCAPE) ||
                            (version == V032Chain.Version.V31 && style == AtmosphereStyle.CINEMATIC && (name == "brickwall_pop" || name == "hot_bass_voice"))) {
                            writeWav(wavDir, "bench_${name}_${config}.wav", o.outL, o.outR)
                        }
                    }
                }
            }
        }
        File(outDir, "ab_v032.csv").writeText(header + "\n" + rows.joinToString("\n") + "\n")
        val perfLines = perf.entries.map { (cfg, pr) ->
            val parts = cfg.split("_")
            listOf(cfg, parts[0], parts[1].uppercase(Locale.ROOT), V032TestSupport.materials.size.toString(), f(pr[0], 1), f(pr[1], 1),
                f(pr[0] * 1000.0 / pr[1], 1), f(pr[2], 1)).joinToString(",")
        }
        File(outDir, "performance_v032.csv").writeText(
            "config,version,style,items,total_audio_s,total_wall_ms,mean_realtime_x,min_item_realtime_x\n" + perfLines.joinToString("\n") + "\n",
        )
        val heapEnd = Runtime.getRuntime().let { it.totalMemory() - it.freeMemory() }
        File(outDir, "memory_v032.csv").writeText(
            "bench_runs,jvm_heap_used_start_mb,jvm_heap_used_end_mb,jvm_heap_delta_mb,note\n" +
                listOf(runs.toString(), f(heapStart / 1048576.0, 1), f(heapEnd / 1048576.0, 1),
                    f((heapEnd - heapStart) / 1048576.0, 1), "JVM desktop heap delta, not Pixel 6a RSS").joinToString(",") + "\n",
        )

        // ---------------------------------------------------------------- invariants (real renders)
        assertEquals("16 items × 3 versions × 3 modes", 144, rows.size)
        val parsed = rows.map { it.split(",") }
        val idx = header.split(",").withIndex().associate { it.value to it.index }
        for (row in parsed) {
            val id = "${row[0]}/${row[1]}/${row[2]}"
            assertEquals("$id: no hard clip", "0", row[idx["hard_clip"]!!])
            assertTrue("$id: peak ≤ 0.971 (${row[idx["max_peak"]!!]})", row[idx["max_peak"]!!].toDouble() <= 0.971)
            assertTrue("$id: finite", row[idx["corr_out"]!!].toDouble().isFinite())
            // Long gestures (mono voice-only, 8 s) sweep the image on purpose: bound the slow
            // drift and the mean imbalance instead of forbidding the movement itself.
            assertTrue("$id: balance drift |%.2f| ≤ 6 dB".format(row[idx["balance_drift_db"]!!].toDouble()), abs(row[idx["balance_drift_db"]!!].toDouble()) <= 6.0)
            assertTrue("$id: mean |balance| %.2f ≤ 3.5 dB".format(row[idx["balance_abs_mean_db"]!!].toDouble()), row[idx["balance_abs_mean_db"]!!].toDouble() <= 3.5)
        }

        // ------------------------------------------------- success criteria v0.32 vs v0.30/v0.31
        fun meanOf(v: String, s: String, k: String): Double {
            val sub = parsed.filter { it[idx["version"]!!] == v && it[idx["style"]!!] == s }
            return sub.sumOf { it[idx[k]!!]!!.toDouble() } / sub.size
        }
        val modes = listOf("DIRECTOR", "CINEMATIC", "DREAMSCAPE")
        for (s in modes) {
            val p05v30 = meanOf("v030", s, "voice_p05_db"); val p05v31 = meanOf("v031", s, "voice_p05_db"); val p05v32 = meanOf("v032", s, "voice_p05_db")
            // 1. Voice restored against the v0.31 regression (all modes) and against v0.30.
            // DIRECTOR measured +0.198 dB (its voice path is already less ducked in v0.31), CINE +0.714, DREAM +0.969.
            assertTrue("$s voice p05 %.3f must beat v0.31 %.3f by ≥ 0.15 dB".format(p05v32, p05v31), p05v32 >= p05v31 + 0.15)
            val v30Floor = when (s) { "DREAMSCAPE" -> -0.05; "CINEMATIC" -> -0.20; else -> -0.30 }
            assertTrue("$s voice p05 %.3f must stay within %.2f dB of v0.30 %.3f".format(p05v32, -v30Floor, p05v30), p05v32 >= p05v30 + v30Floor)
            assertTrue("$s voice step max v0.32 ≤ v0.31", meanOf("v032", s, "voice_step_max_db") <= meanOf("v031", s, "voice_step_max_db"))
            val band32 = meanOf("v032", s, "voice_band_delta_min_db"); val band31 = meanOf("v031", s, "voice_band_delta_min_db")
            assertTrue("$s stage voice-band min delta %.3f must beat v0.31 %.3f by ≥ 0.03 dB".format(band32, band31), band32 >= band31 + 0.03)
            assertTrue("$s dry gain v0.32 > v0.31", meanOf("v032", s, "dry_gain_mean") > meanOf("v031", s, "dry_gain_mean"))
            // 2. Limiter is last resort and peaks are lower than v0.31.
            assertTrue("$s limiter GR max v0.32 < v0.31", meanOf("v032", s, "limiter_gr_max_db") < meanOf("v031", s, "limiter_gr_max_db"))
            val grm32 = meanOf("v032", s, "limiter_gr_mean_db"); val grm31 = meanOf("v031", s, "limiter_gr_mean_db")
            assertTrue("$s limiter GR mean %.3f ≤ v0.31 %.3f + 0.10".format(grm32, grm31), grm32 <= grm31 + 0.10)
            assertTrue("$s pre-limiter peak v0.32 < v0.31", meanOf("v032", s, "prelimiter_peak_max") < meanOf("v031", s, "prelimiter_peak_max"))
            assertTrue("$s rest protector gentle on average (%.3f dB > -0.20)".format(meanOf("v032", s, "rest_lim_mean_db")), meanOf("v032", s, "rest_lim_mean_db") > -0.20)
            // 3. Wet guard is targeted and bounded; voice and high orbit untouched in this campaign.
            val wet32 = meanOf("v032", s, "wet_guard_max_red_db"); val wet31 = meanOf("v031", s, "wet_guard_max_red_db")
            assertTrue("$s wet guard effective %.3f dB bounded ≥ -1.0".format(wet32), wet32 >= -1.0)
            assertTrue("$s wet guard effective %.3f dB lighter than v0.31 %.3f by ≥ 1.0 dB".format(wet32, wet31), wet32 > wet31 + 1.0)
            assertTrue("$s voice orbit wet trim never needed (%.3f ≥ 0.99)".format(meanOf("v032", s, "wet_voice_min")), meanOf("v032", s, "wet_voice_min") >= 0.99)
            assertTrue("$s high orbit wet trim never needed (%.3f ≥ 0.99)".format(meanOf("v032", s, "wet_high_min")), meanOf("v032", s, "wet_high_min") >= 0.99)
            // 4. Bass stability: sub and 60–180 Hz preserved at least as well as v0.30, tamer selective.
            assertTrue("$s delta_sub %.3f ≥ v0.30 %.3f - 0.02".format(meanOf("v032", s, "delta_sub_db"), meanOf("v030", s, "delta_sub_db")), meanOf("v032", s, "delta_sub_db") >= meanOf("v030", s, "delta_sub_db") - 0.02)
            assertTrue("$s delta_bass_60_180 %.3f ≥ v0.30 %.3f - 0.02".format(meanOf("v032", s, "delta_bass_60_180_db"), meanOf("v030", s, "delta_bass_60_180_db")), meanOf("v032", s, "delta_bass_60_180_db") >= meanOf("v030", s, "delta_bass_60_180_db") - 0.02)
            assertTrue("$s bass tamer active %.1f%% < 60%% of v0.31 %.1f%%".format(meanOf("v032", s, "bass_guard_active_pct"), meanOf("v031", s, "bass_guard_active_pct")), meanOf("v032", s, "bass_guard_active_pct") < meanOf("v031", s, "bass_guard_active_pct") * 0.6)
            // 5. Spatial progress of v0.31 preserved (same directive engine, same mixes, same gestures).
            for (k in listOf("az_abs", "mean_orbit", "mean_wide", "mean_air", "gesture_runs", "gesture_distinct")) {
                assertEquals("$s $k identical to v0.31", meanOf("v031", s, k), meanOf("v032", s, k), 1e-6)
            }
            // Directives are identical, but the v0.32 voice-carrier binaural unit and the mid-wet
            // scale change the stereo rendering slightly (measured Δ side ≤ 0.62 pp, Δ corr ≤ 0.012).
            assertEquals("$s side_out_pct within 1.0 pp of v0.31", meanOf("v031", s, "side_out_pct"), meanOf("v032", s, "side_out_pct"), 1.0)
            assertEquals("$s corr_out within 0.02 of v0.31", meanOf("v031", s, "corr_out"), meanOf("v032", s, "corr_out"), 0.02)
        }
        // Global v0.32 bounds over the 48 renders.
        val v32 = parsed.filter { it[idx["version"]!!] == "v032" }; val v31 = parsed.filter { it[idx["version"]!!] == "v031" }
        fun worst(rows: List<List<String>>, k: String, highest: Boolean) = rows.map { it[idx[k]!!]!!.toDouble() }.let { if (highest) it.max() else it.min() }
        assertTrue("v0.32 wet guard never below -4.2 dB (%.2f)".format(worst(v32, "wet_guard_min_db", false)), worst(v32, "wet_guard_min_db", false) >= -4.2)
        assertTrue("v0.32 rest protector peak reduction bounded ≥ -8 dB (%.2f)".format(worst(v32, "rest_lim_max_red_db", false)), worst(v32, "rest_lim_max_red_db", false) >= -8.0)
        assertTrue("v0.32 texture trim stays ≥ 0.55 floor (%.2f)".format(worst(v32, "wet_tex_min", false)), worst(v32, "wet_tex_min", false) >= 0.55 - 1e-3)
        assertTrue("v0.32 max pre-limiter peak (%.3f) ≤ v0.31 (%.3f)".format(worst(v32, "prelimiter_peak_max", true), worst(v31, "prelimiter_peak_max", true)), worst(v32, "prelimiter_peak_max", true) <= worst(v31, "prelimiter_peak_max", true))
        assertTrue("v0.32 max limiter GR (%.2f) ≤ v0.31 (%.2f)".format(worst(v32, "limiter_gr_max_db", true), worst(v31, "limiter_gr_max_db", true)), worst(v32, "limiter_gr_max_db", true) <= worst(v31, "limiter_gr_max_db", true))
    }
}
