package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * v0.29 — A/B bench: 10 audio materials × 7 configurations (original, v0.28 × 3 modes, v0.29 × 3
 * modes) through the full chain, plus gesture timeline and WAV exports in docs/measurements/v029/.
 * Numbers are measurements taken in this test run; the thresholds live in V029BenchQcTest.
 */
class V029AbComparisonTest {
    private data class Material(val name: String, val l: FloatArray, val r: FloatArray)

    private fun materials(): List<Material> {
        val st = V029TestSupport.structuredTrack()
        val hb = V029TestSupport.hotBassVoice()
        val bw = V029TestSupport.brickwallPop()
        val bd = V029TestSupport.bassDropVoice()
        val dp = V029TestSupport.dynamicPop()
        val list = ArrayList<Material>()
        list += Material("structured_track", st.first, st.second)
        list += Material("hot_bass_voice", hb.first, hb.second)
        list += Material("brickwall_pop", bw.first, bw.second)
        list += Material("bass_drop_voice", bd.first, bd.second)
        list += Material("dynamic_pop", dp.first, dp.second)
        for (name in listOf("electronic_dense", "wide_stereo_electronic", "melancholic_nocturne", "dynamic_orchestra", "calm_piano")) {
            val e = V029TestSupport.realExcerpt(name, 12.0)
            list += Material(name, e.first, e.second)
        }
        return list
    }

    private fun sidePct(l: FloatArray, r: FloatArray, n: Int): Double {
        var s2 = 0.0; var tot = 0.0
        for (i in 0 until n) {
            val d = (l[i].toDouble() - r[i]) * 0.5
            s2 += d * d; tot += l[i].toDouble() * l[i] + r[i].toDouble() * r[i]
        }
        return if (tot > 1e-12) 100.0 * s2 / tot else 0.0
    }

    private fun corr(l: FloatArray, r: FloatArray, n: Int): Double {
        var ll = 0.0; var rr = 0.0; var lr = 0.0
        for (i in 0 until n) { val a = l[i].toDouble(); val b = r[i].toDouble(); ll += a * a; rr += b * b; lr += a * b }
        return if (ll > 1e-15 && rr > 1e-15) lr / sqrt(ll * rr) else 1.0
    }

    private fun f(v: Double, d: Int = 2): String = String.format(Locale.ROOT, "%.${d}f", v)

    private fun onsets(o: ChainOut): Int {
        var c = 0
        for (k in 1 until o.transitions.size) if (o.transitions[k] != "NONE" && o.transitions[k] != o.transitions[k - 1]) c++
        return c
    }

    private fun gestureStats(o: ChainOut): Triple<Int, Int, Double> {
        // distinct gestures, average duration (s), number of changes
        val gs = o.gestures.filter { it.isNotBlank() }
        if (gs.isEmpty()) return Triple(0, 0, 0.0)
        var runs = 1
        for (i in 1 until gs.size) if (gs[i] != gs[i - 1]) runs++
        return Triple(gs.distinct().size, runs, gs.size * V029Chain.TICK_MS / 1000.0 / runs)
    }

    @Test
    fun abBenchProducesCsvAndWavEvidence() {
        val root = V029TestSupport.repoRoot()
        val outDir = File(root, "docs/measurements/v029")
        val wavDir = File(outDir, "wav")
        outDir.mkdirs(); wavDir.mkdirs()
        val abRows = ArrayList<String>()
        val modeRows = ArrayList<String>()
        val perfRows = LinkedHashMap<String, DoubleArray>() // config -> [audioS, wallMs, minX]
        val gestureRows = ArrayList<String>()
        var runs = 0

        for (m in materials()) {
            val nIn = minOf(m.l.size, m.r.size)
            // ---- original
            val inSide = sidePct(m.l, m.r, nIn); val inCorr = corr(m.l, m.r, nIn)
            abRows += listOf(
                m.name, "original", "original", "-", f(nIn.toDouble() / V029TestSupport.SR, 1), "0", "0", "-",
                "0.00", "0.00", "0.00", "0.00", "-", "-", "-", "-", "-", "-", "-", "-", "-",
                "0", f(V029TestSupport.peakOf(m.l, m.r, 0, nIn), 3), "0.00", "0.00", "0", "0", "0", "0", "0",
                f(-60.0, 1), f(-60.0, 1), "-", "-", "-", "-", "-",
            ).joinToString(",")
            modeRows += listOf(
                m.name, "original", "-", f(0.0), f(inCorr, 2), "0", "0", "0", "0", "0", "0", "-", "0", "0", "0", "0", "0",
            ).joinToString(",")
            if (m.name == "structured_track") writeWav(wavDir, "bench_structured_track_original.wav", m.l, m.r, 12.0)

            for (v28 in listOf(true, false)) for (style in listOf(AtmosphereStyle.DIRECTOR, AtmosphereStyle.CINEMATIC, AtmosphereStyle.DREAMSCAPE)) {
                val config = (if (v28) "v028_" else "v029_") + style.name.lowercase(Locale.ROOT)
                val t0 = System.nanoTime()
                val o = V029Chain.run(v28, style, m.l, m.r)
                val wallMs = (System.nanoTime() - t0) / 1_000_000.0
                val st = V029TestSupport.stability(m.l, m.r, o.outL, o.outR)
                val ts = V029Chain.tickStats(o)
                val n = minOf(o.outL.size, o.outR.size, nIn)
                val audioS = n.toDouble() / V029TestSupport.SR
                val realtimeX = if (wallMs > 0) audioS * 1000.0 / wallMs else 0.0
                abRows += listOf(
                    m.name, config, if (v28) "v028" else "v029", style.name, f(audioS, 1), f(wallMs, 1), f(realtimeX, 1),
                    f(st.deltaRms), f(st.deltaSub), f(st.deltaBody), f(st.deltaVoice), f(st.voiceP05), f(st.voiceP95), f(st.voiceMin),
                    f(st.voiceStepMax), st.voiceOscPerMin.toString(), f(st.voiceBassCorr), f(st.rmsStepMax), f(st.dynRangeDelta),
                    st.hardClipSamples.toString(), f(st.maxPeak, 3), f(o.limiterGrMax), f(o.stagePeakMax),
                    f(ts.neutralPct), f(ts.trimPct), f(ts.vetoPct), ts.revDropouts.toString(), ts.revRecoveryMs.toString(),
                    f(ts.revMinDb, 1), f(ts.revMaxDb, 1), f(ts.usablePct, 1), V029Chain.changes(o.sections).toString(), onsets(o).toString(), V029Chain.changes(o.gestures).toString(),
                ).joinToString(",")
                val (gDistinct, gRuns, gMean) = gestureStats(o)
                val active = (40 until o.revDb.size)
                val revMean = if (active.isEmpty()) -60.0 else active.map { o.revDb[it] }.average()
                modeRows += listOf(
                    m.name, config, style.name, f(sidePct(o.outL, o.outR, n) - inSide), f(corr(o.outL, o.outR, n), 2),
                    f(o.az.map { abs(it) }.average(), 3), f(o.az.maxOf { abs(it) }, 3), f(o.sideDb.average()), f(o.orbitMix.average(), 3), f(o.wideMix.average(), 3),
                    f(revMean, 1), f(ts.revMaxDb - ts.revMinDb, 1), (if (v28) 0 else V029Chain.changes(o.gestures)).toString(), (if (v28) 0 else gDistinct).toString(), f(if (v28) 0.0 else gMean, 1),
                    V029Chain.changes(o.sections).toString(), (if (v28) V029Chain.changes(o.transitions) else onsets(o)).toString(),
                ).joinToString(",")
                val pr = perfRows.getOrPut(config) { doubleArrayOf(0.0, 0.0, Double.MAX_VALUE) }
                pr[0] += audioS; pr[1] += wallMs; pr[2] = minOf(pr[2], realtimeX)
                runs++

                // WAV exports (evidence, excerpts capped for size).
                if (m.name == "structured_track") writeWav(wavDir, "bench_structured_track_$config.wav", o.outL, o.outR, 12.0)
                if (m.name == "hot_bass_voice" && style != AtmosphereStyle.DREAMSCAPE) writeWav(wavDir, "bench_hot_bass_voice_$config.wav", o.outL, o.outR, 12.0)
                if (m.name == "structured_track" && !v28) {
                    for (k in 0 until o.gestures.size) {
                        val tS = 1.0 + k * V029Chain.TICK_MS / 1000.0
                        gestureRows += listOf(
                            style.name, f(tS, 3), o.gestures[k], o.sections[k], o.transitions[k],
                            f(o.az[k], 3), f(o.sideDb[k], 2), f(o.orbitMix[k], 3), f(o.wideMix[k], 3), f(o.revDb[k], 1),
                        ).joinToString(",")
                    }
                }
            }
        }
        val abHeader = "item,config,version,style,audio_s,wall_ms,realtime_x,delta_rms_db,delta_sub_db,delta_body_db,delta_voice_db," +
            "voice_p05_db,voice_p95_db,voice_min_db,voice_step_max_db,voice_osc_per_min,voice_bass_corr,rms_step_max_db,dyn_range_delta_db," +
            "hard_clip_samples,max_peak,limiter_gr_max_db,stage_peak_max,neutral_pct,trim_pct,veto_pct,rev_dropouts,rev_recovery_ms,rev_min_db,rev_max_db,usable_pct," +
            "section_changes,transition_onsets,gesture_changes"
        File(outDir, "ab_summary_v029.csv").writeText(abHeader + "\n" + abRows.joinToString("\n") + "\n")
        File(outDir, "modes_v029.csv").writeText(
            "item,config,style,side_delta_pct,corr_out,mean_abs_az,max_abs_az,mean_side_boost_db,mean_orbit_mix,mean_wide_mix,mean_rev_db,rev_range_db,gesture_changes,gesture_distinct,mean_gesture_s,section_changes,transition_onsets\n" +
                modeRows.joinToString("\n") + "\n",
        )
        File(outDir, "gestures_structured_track_v029.csv").writeText("style,t_s,gesture,section,transition,az_applied,side_db,orbit_mix,wide_mix,reverb_db\n" + gestureRows.joinToString("\n") + "\n")
        val perfLines = ArrayList<String>()
        for ((config, pr) in perfRows) {
            val parts = config.split("_")
            perfLines += listOf(config, parts[0], parts[1].uppercase(Locale.ROOT), "10", f(pr[0], 1), f(pr[1], 1), f(pr[0] * 1000.0 / pr[1], 1), f(pr[2], 1)).joinToString(",")
        }
        File(outDir, "performance_v029.csv").writeText("config,version,style,items,total_audio_s,total_wall_ms,mean_realtime_x,min_item_realtime_x\n" + perfLines.joinToString("\n") + "\n")

        // Basic invariants on the bench itself.
        assertEquals("10 items × 7 configs", 70, abRows.size)
        assertEquals("10 items × 7 configs in the mode table", 70, modeRows.size)
        assertEquals("10 items × 3 v0.29 modes", 30, modeRows.count { it.contains(",v029_") })
        assertEquals(6, perfRows.size)
        assertTrue("gesture timeline exported", gestureRows.size > 300)
        for (name in listOf("bench_structured_track_original.wav", "bench_structured_track_v028_dreamscape.wav", "bench_structured_track_v029_dreamscape.wav", "bench_hot_bass_voice_v029_cinematic.wav")) {
            assertTrue("WAV $name exists", File(wavDir, name).length() > 100_000L)
        }
        println("BENCH v0.29: $runs chain runs, ${abRows.size} A/B rows, ${wavDir.listFiles()?.size ?: 0} WAV files")
    }

    private fun writeWav(dir: File, name: String, l: FloatArray, r: FloatArray, maxSeconds: Double) {
        val n = minOf(l.size, r.size, (maxSeconds * V029TestSupport.SR).toInt())
        if (n <= 0) return
        val rms = V029TestSupport.stereoRms(l, r, 0, n); val peak = V029TestSupport.peakOf(l, r, 0, n)
        if (rms < 1e-9) return
        var gain = 0.10 / rms
        if (peak * gain > 0.98) gain = 0.98 / peak
        val ol = FloatArray(n) { (l[it] * gain).toFloat() }; val or = FloatArray(n) { (r[it] * gain).toFloat() }
        V029TestSupport.writeWav(File(dir, name), ol, or)
    }
}
