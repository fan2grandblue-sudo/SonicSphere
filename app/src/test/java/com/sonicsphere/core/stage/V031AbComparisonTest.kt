package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import kotlin.math.abs

/**
 * v0.31 — A/B bench v0.30 vs v0.31, three SMART modes, synthetic and free repository excerpts.
 * No commercial track, no Pixel 6a and no human listening claim.
 */
class V031AbComparisonTest {
    private val sr = V030TestSupport.SR
    private fun f(v: Double, d: Int = 2) = String.format(Locale.ROOT, "%.${d}f", v)

    private fun materials(): List<Pair<String, Pair<FloatArray, FloatArray>>> {
        val names = listOf(
            "structured_track", "hot_bass_voice", "brickwall_pop", "dynamic_pop", "electronic_dense",
            "melancholic_nocturne", "calm_piano", "instrumental_groove", "powerful_bass",
        )
        return names.map { name ->
            val p = V030TestSupport.panelSignal(name, 8.0)
            val n = minOf(p.first.size, p.second.size, 8 * sr)
            name to (p.first.copyOf(n) to p.second.copyOf(n))
        }
    }

    private fun gestureStats(gs0: List<String>): Triple<Int, Int, Double> {
        val gs = gs0.map { if (it.isBlank()) "HOLD" else it }
        if (gs.isEmpty()) return Triple(0, 0, 0.0)
        var runs = 1
        for (i in 1 until gs.size) if (gs[i] != gs[i - 1]) runs++
        return Triple(gs.distinct().size, runs, gs.size * V031Chain.TICK_MS / 1000.0 / runs)
    }

    private fun writeWav(dir: File, name: String, l: FloatArray, r: FloatArray) {
        val n = minOf(l.size, r.size, 8 * sr)
        if (n <= 0) return
        val rms = V029TestSupport.stereoRms(l, r, 0, n); val peak = V029TestSupport.peakOf(l, r, 0, n)
        if (rms < 1e-9) return
        var gain = 0.10 / rms
        if (peak * gain > 0.98) gain = 0.98 / peak
        V029TestSupport.writeWav(File(dir, name), FloatArray(n) { (l[it] * gain).toFloat() }, FloatArray(n) { (r[it] * gain).toFloat() })
    }

    @Test
    fun abV030VsV031ModesAndSafety() {
        val root = V029TestSupport.repoRoot()
        val outDir = File(root, "docs/measurements/v031"); val wavDir = File(outDir, "wav"); wavDir.mkdirs(); outDir.mkdirs()
        // JIT warm-up (not measured).
        run {
            val w = materials().first().second
            V031Chain.run(V031Chain.Version.V30, AtmosphereStyle.DREAMSCAPE, w.first, w.second)
            V031Chain.run(V031Chain.Version.V31, AtmosphereStyle.DREAMSCAPE, w.first, w.second)
        }
        val header = "item,version,style,audio_s,wall_ms,realtime_x,delta_rms_db,delta_sub_db,delta_body_db,delta_voice_db," +
            "voice_p05_db,voice_step_max_db,voice_osc_per_min,voice_bass_corr,rms_step_max_db,limiter_gr_max_db,max_peak,hard_clip," +
            "balance_in_db,balance_out_db,balance_abs_mean_db,balance_drift_db,side_out_pct,corr_out,az_mean,az_abs,az_max," +
            "az_high_abs,az_air_abs,mean_orbit,mean_wide,mean_air,gesture_distinct,gesture_runs,mean_gesture_s," +
            "voice_band_delta_mean_db,voice_band_delta_min_db,bass_band_delta_mean_db,wet_guard_min_db,wet_guard_active_pct," +
            "bass_guard_min_db,bass_guard_active_pct,prelimiter_peak_max,usable_pct"
        val rows = ArrayList<String>()
        val perf = LinkedHashMap<String, DoubleArray>()
        val heapStart = Runtime.getRuntime().let { it.totalMemory() - it.freeMemory() }
        var runs = 0
        val wavItems = setOf("structured_track", "hot_bass_voice", "electronic_dense", "sudden_transitions")
        for ((name, sig) in materials()) {
            val (l, r) = sig
            val inBal = V030TestSupport.balanceDb(l, r)
            val inSide = V030TestSupport.sidePct(l, r)
            val writeThis = name in wavItems
            if (writeThis) writeWav(wavDir, "bench_${name}_original.wav", l, r)
            for (version in listOf(V031Chain.Version.V30, V031Chain.Version.V31)) {
                for (style in AtmosphereStyle.entries) {
                    val t0 = System.nanoTime()
                    val o = V031Chain.run(version, style, l, r)
                    val wallMs = (System.nanoTime() - t0) / 1_000_000.0
                    val vName = if (version == V031Chain.Version.V30) "v030" else "v031"
                    val config = "${vName}_${style.name.lowercase(Locale.ROOT)}"
                    val st = V029TestSupport.stability(l, r, o.outL, o.outR)
                    val bal = V030TestSupport.balanceStats(o.outL, o.outR, skipS = 1.0, windowS = 1.0)
                    val n = minOf(o.outL.size, o.outR.size, l.size)
                    val audioS = n.toDouble() / sr
                    val wallSafe = wallMs.coerceAtLeast(1e-6)
                    val az = V030TestSupport.azStats(
                        V030ChainOut(o.outL, o.outR, o.revDb, o.revDb, BooleanArray(0), BooleanArray(0), BooleanArray(0),
                            o.az, o.azHigh, o.azAir, o.sideDb, o.orbitMix, o.wideMix, o.airMix, 0.0, 0.0, 0.0,
                            emptyList(), emptyList(), emptyList(), emptyList(), 0, o.ticks, o.usableTicks, 0),
                    )
                    val (gd, gr, gm) = gestureStats(o.gestures)
                    rows += listOf(
                        name, vName, style.name, f(audioS, 1), f(wallMs, 1), f(audioS * 1000.0 / wallSafe, 1),
                        f(st.deltaRms), f(st.deltaSub), f(st.deltaBody), f(st.deltaVoice), f(st.voiceP05), f(st.voiceStepMax),
                        st.voiceOscPerMin.toString(), f(st.voiceBassCorr), f(st.rmsStepMax), f(o.limiterGrMax), f(st.maxPeak, 3),
                        st.hardClipSamples.toString(), f(inBal), f(V030TestSupport.balanceDb(o.outL, o.outR)), f(bal.meanAbsDb),
                        f(bal.driftDb), f(V030TestSupport.sidePct(o.outL, o.outR), 1), f(V030TestSupport.correlation(o.outL, o.outR)),
                        f(az.meanSigned, 3), f(az.meanAbs, 3), f(az.maxAbs, 3), f(az.meanAbsHigh, 3), f(az.meanAbsAir, 3),
                        f(az.meanOrbit, 3), f(az.meanWide, 3), f(az.meanAir, 3), gd.toString(), gr.toString(), f(gm, 2),
                        f(o.voiceBandDeltaMeanDb), f(o.voiceBandDeltaMinDb), f(o.bassBandDeltaMeanDb),
                        f(o.wetGuardMinDb), f(o.wetGuardActivePct, 1), f(o.bassGuardMinDb), f(o.bassGuardActivePct, 1),
                        f(o.preLimiterPeakMax, 3), f(100.0 * o.usableTicks / o.ticks.coerceAtLeast(1), 1),
                    ).joinToString(",")
                    val pr = perf.getOrPut(config) { doubleArrayOf(0.0, 0.0, Double.MAX_VALUE) }
                    pr[0] += audioS; pr[1] += wallMs; pr[2] = minOf(pr[2], audioS * 1000.0 / wallSafe)
                    runs++
                    if (writeThis && (version == V031Chain.Version.V31 || style == AtmosphereStyle.DREAMSCAPE)) {
                        writeWav(wavDir, "bench_${name}_${config}.wav", o.outL, o.outR)
                    }
                }
            }
        }
        File(outDir, "ab_v031.csv").writeText(header + "\n" + rows.joinToString("\n") + "\n")
        val perfLines = perf.entries.map { (cfg, pr) ->
            val parts = cfg.split("_")
            listOf(cfg, parts[0], parts[1].uppercase(Locale.ROOT), "9", f(pr[0], 1), f(pr[1], 1),
                f(pr[0] * 1000.0 / pr[1], 1), f(pr[2], 1)).joinToString(",")
        }
        File(outDir, "performance_v031.csv").writeText(
            "config,version,style,items,total_audio_s,total_wall_ms,mean_realtime_x,min_item_realtime_x\n" + perfLines.joinToString("\n") + "\n",
        )
        val heapEnd = Runtime.getRuntime().let { it.totalMemory() - it.freeMemory() }
        File(outDir, "memory_v031.csv").writeText(
            "bench_runs,jvm_heap_used_start_mb,jvm_heap_used_end_mb,jvm_heap_delta_mb,note\n" +
                listOf(runs.toString(), f(heapStart / 1048576.0, 1), f(heapEnd / 1048576.0, 1),
                    f((heapEnd - heapStart) / 1048576.0, 1), "JVM desktop heap delta, not Pixel 6a RSS").joinToString(",") + "\n",
        )

        // ---------------------------------------------------------------- invariants (real renders)
        assertEquals("9 items × 2 versions × 3 modes", 54, rows.size)
        val parsed = rows.map { it.split(",") }
        val idx = header.split(",").withIndex().associate { it.value to it.index }
        for (row in parsed) {
            val id = "${row[0]}/${row[1]}/${row[2]}"
            assertEquals("$id: no hard clip", "0", row[idx["hard_clip"]!!])
            assertTrue("$id: peak ≤ 0.971 (${row[idx["max_peak"]!!]})", row[idx["max_peak"]!!].toDouble() <= 0.971)
            assertTrue("$id: finite", row[idx["corr_out"]!!].toDouble().isFinite())
            assertTrue("$id: balance drift |%.2f| ≤ 4 dB".format(row[idx["balance_drift_db"]!!].toDouble()), abs(row[idx["balance_drift_db"]!!].toDouble()) <= 4.0)
        }
        // v0.31 must reduce limiter gain reduction vs v0.30 on hot / compressed materials.
        val byKey = parsed.associateBy { Triple(it[0], it[1], it[2]) }
        var sumA = 0.0; var sumB = 0.0; var compared = 0
        for ((name, _) in materials()) {
            if (name !in setOf("hot_bass_voice", "brickwall_pop", "structured_track")) continue
            for (style in AtmosphereStyle.entries) {
                val a = byKey[Triple(name, "v030", style.name)]!![idx["limiter_gr_max_db"]!!].toDouble()
                val b = byKey[Triple(name, "v031", style.name)]!![idx["limiter_gr_max_db"]!!].toDouble()
                compared++; sumA += a; sumB += b
                if (name == "brickwall_pop") assertTrue("brickwall/$style limiter GR reduced (%.2f < %.2f dB)".format(b, a), b < a - 0.5)
            }
        }
        assertTrue("mean limiter GR reduced on hot materials (%.2f vs %.2f dB, %d rows)".format(sumB / compared, sumA / compared, compared),
            sumB / compared <= sumA / compared - 0.3)
    }

    @Test
    fun modesAreBehaviourallyDistinctInV031() {
        val sig = materials().first { it.first == "structured_track" }.second
        val outs = AtmosphereStyle.entries.associateWith { V031Chain.run(V031Chain.Version.V31, it, sig.first, sig.second) }
        val dir = outs[AtmosphereStyle.DIRECTOR]!!; val cine = outs[AtmosphereStyle.CINEMATIC]!!; val dream = outs[AtmosphereStyle.DREAMSCAPE]!!
        fun azAbs(gs: DoubleArray): Double = gs.drop(25).sumOf { abs(it) } / (gs.size - 25).coerceAtLeast(1)
        val dirAz = azAbs(dir.az); val cineAz = azAbs(cine.az); val dreamAz = azAbs(dream.az)
        assertTrue("CINEMATIC azimuth excursion > DIRECTOR (%.2f > %.2f × 1.15)".format(cineAz, dirAz), cineAz > dirAz * 1.15)
        assertTrue("DREAMSCAPE explores a wide azimuth field (%.2f > 0.12)".format(dreamAz), dreamAz > 0.12)
        assertTrue("DREAMSCAPE air layer ≥ CINEMATIC (%.3f vs %.3f)".format(
            dream.airMix.drop(25).average(), cine.airMix.drop(25).average()),
            dream.airMix.drop(25).average() >= cine.airMix.drop(25).average() * 1.20)
        val dirMoves = gestureStats(dir.gestures).second; val cineMoves = gestureStats(cine.gestures).second
        val cineExclusive = setOf("CONVERGE", "DIVERGE", "GATHER", "DISPERSION", "ALTERNATE", "ORIENTATION", "SPIRAL_UP", "FRONT_BACK")
        assertTrue("CINEMATIC uses its own vocabulary (${cine.gestures.toSet()})", cine.gestures.count { it in cineExclusive } >= 2)
        assertEquals("DIRECTOR never borrows CINEMATIC's spectacular vocabulary", 0, dir.gestures.count { it in cineExclusive })
        assertTrue("CINEMATIC mean orbit mix > DIRECTOR × 1.15", cine.orbitMix.drop(25).average() > dir.orbitMix.drop(25).average() * 1.15)
        assertEquals("DIRECTOR stays on its own gesture subset (no ORBIT_FULL/ELLIPSE/SPIRAL_UP in DIRECTOR)",
            0, dir.gestures.count { it in setOf("ORBIT_FULL", "ELLIPSE", "SPIRAL_UP", "SPIRAL_DOWN", "FRONT_BACK") })
        val dreamComplex = dream.gestures.count { it in setOf("ORBIT_FULL", "ELLIPSE", "SPIRAL", "SPIRAL_UP", "SPIRAL_DOWN", "FIGURE8") }
        val cineComplex = cine.gestures.count { it in setOf("ORBIT_FULL", "ELLIPSE", "SPIRAL", "SPIRAL_UP", "SPIRAL_DOWN", "FIGURE8") }
        assertTrue("DREAMSCAPE favours organic complex trajectories ($dreamComplex > $cineComplex)", dreamComplex > cineComplex)
        assertTrue("CINEMATIC orbit mean ≥ DIRECTOR (%.2f vs %.2f)".format(azAbs(cine.orbitMix), azAbs(dir.orbitMix)),
            azAbs(cine.orbitMix) > azAbs(dir.orbitMix) * 1.05)
        for ((style, o) in outs) {
            assertTrue("$style no hard clip", V030TestSupport.hardClipCount(o.outL, o.outR) == 0)
            assertTrue("$style peak ≤ 0.971", V030TestSupport.maxPeak(o.outL, o.outR) <= 0.971)
            assertTrue("$style usable intelligence ≥ 80% (${100.0 * o.usableTicks / o.ticks}%)", o.usableTicks >= o.ticks * 0.8)
        }
        // MONO balance: no systematic L/R drift, mean close to centre.
        val (v, _) = V030TestSupport.voiceOnly(16.0)
        val n = minOf(v.size, 16 * sr)
        val ml = v.copyOf(n); val mr = v.copyOf(n)
        for (style in AtmosphereStyle.entries) {
            val o = V031Chain.run(V031Chain.Version.V31, style, ml, mr)
            val bal = V030TestSupport.balanceStats(o.outL, o.outR, skipS = 2.0, windowS = 2.0)
            assertTrue("$style mono mean balance near centre (%.2f dB, |.|<1.0)".format(bal.meanDb), abs(bal.meanDb) < 1.0)
            assertTrue("$style mono window balance bounded (%.2f dB < 4.5)".format(bal.maxAbsDb), bal.maxAbsDb < 4.5)
        }
    }

    @Test
    fun spatialScorePreanalysisInfluencesV031Staging() {
        val sig = materials().first { it.first == "structured_track" }.second
        val score = SpatialScoreAnalyzerV030.analyzeOffline(sig.first, sig.second, sr, "structured_track_8s")
        assertTrue("score analyzed", score.events.isNotEmpty())
        val withScore = V031Chain.run(V031Chain.Version.V31, AtmosphereStyle.DIRECTOR, sig.first, sig.second, score)
        val noScore = V031Chain.run(V031Chain.Version.V31, AtmosphereStyle.DIRECTOR, sig.first, sig.second, null)
        val states = withScore.states
        val synced = states.count { it.section != MusicSectionV030.UNKNOWN }
        assertTrue("preanalysis reports sections usable by intelligence ($synced ticks)", synced > 0)
        assertTrue("score-bearing run still valid (peaks, no clip)",
            withScore.outL.all { it.isFinite() } && V030TestSupport.hardClipCount(withScore.outL, withScore.outR) == 0 &&
                V030TestSupport.maxPeak(withScore.outL, withScore.outR) <= 0.971)
        val scoreGestures = withScore.gestures.toSet(); val plainGestures = noScore.gestures.toSet()
        assertTrue("preanalysis changes staging (gesture set differs or trajectory differs)",
            scoreGestures != plainGestures || withScore.outL.indices.any { abs(withScore.outL[it] - noScore.outL[it]) > 1e-4f })
    }
}
