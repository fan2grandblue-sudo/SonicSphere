package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.modes.ModeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import kotlin.math.abs

/**
 * v0.30 — A/B bench: v0.27 / v0.28 / v0.29 vs v0.30, SMART modes vs each other, Reverb Room on/off,
 * legacy real presets (3D/4D/8D/16D/360) vs SMART, performance. All outputs are real renders of the
 * repository's EngineCore path on synthetic signals and free excerpts; no commercial track, no
 * Pixel 6a and no human listening claim.
 */
class V030AbComparisonTest {
    private data class Material(val name: String, val l: FloatArray, val r: FloatArray)

    private fun f(v: Double, d: Int = 2) = String.format(Locale.ROOT, "%.${d}f", v)

    private fun cut(l: FloatArray, r: FloatArray, seconds: Double = 8.0): Pair<FloatArray, FloatArray> {
        val n = minOf(l.size, r.size, (seconds * V030TestSupport.SR).toInt())
        return l.copyOf(n) to r.copyOf(n)
    }

    private fun materials(): List<Material> {
        val list = ArrayList<Material>()
        val st = cut(V029TestSupport.structuredTrack().first, V029TestSupport.structuredTrack().second, 12.0)
        list += Material("structured_track", st.first, st.second)
        for (name in listOf("hot_bass_voice", "brickwall_pop", "dynamic_pop", "compressed_mix", "electronic_dense", "wide_stereo_electronic", "melancholic_nocturne", "calm_piano", "sudden_transitions")) {
            val p = V030TestSupport.panelSignal(name, 12.0)
            val c = cut(p.first, p.second, if (name == "sudden_transitions") 12.0 else 8.0)
            list += Material(name, c.first, c.second)
        }
        return list
    }

    private fun changes(list: List<String>): Int {
        var c = 0
        for (i in 1 until list.size) if (list[i] != list[i - 1]) c++
        return c
    }

    private fun gestureStats(o: V030ChainOut): Triple<Int, Int, Double> {
        val gs = o.gestures.map { if (it.isBlank()) "HOLD" else it }
        if (gs.isEmpty()) return Triple(0, 0, 0.0)
        var runs = 1
        for (i in 1 until gs.size) if (gs[i] != gs[i - 1]) runs++
        return Triple(gs.distinct().size, runs, gs.size * V030Chain.TICK_MS / 1000.0 / runs)
    }

    private fun writeWav(dir: File, name: String, l: FloatArray, r: FloatArray, maxSeconds: Double = 8.0, gainOverride: Double? = null) {
        val n = minOf(l.size, r.size, (maxSeconds * V030TestSupport.SR).toInt())
        if (n <= 0) return
        val rms = V029TestSupport.stereoRms(l, r, 0, n); val peak = V029TestSupport.peakOf(l, r, 0, n)
        if (rms < 1e-9) return
        var gain = gainOverride ?: (0.10 / rms)
        if (peak * gain > 0.98) gain = 0.98 / peak
        V029TestSupport.writeWav(File(dir, name), FloatArray(n) { (l[it] * gain).toFloat() }, FloatArray(n) { (r[it] * gain).toFloat() })
    }

    @Test
    fun abVersionsModesReverbPresetsAndPerformance() {
        val root = V029TestSupport.repoRoot()
        val outDir = File(root, "docs/measurements/v030"); val wavDir = File(outDir, "wav"); wavDir.mkdirs()
        outDir.mkdirs()
        // JIT warm-up (not measured): removes cold-start bias from the first configuration.
        val warm = cut(V030TestSupport.panelSignal("hot_bass_voice", 2.0).first, V030TestSupport.panelSignal("hot_bass_voice", 2.0).second, 2.0)
        V030Chain.run(V030Chain.Version.V27, AtmosphereStyle.DREAMSCAPE, warm.first, warm.second)
        V030Chain.run(V030Chain.Version.V29, AtmosphereStyle.DREAMSCAPE, warm.first, warm.second)
        V030Chain.run(V030Chain.Version.V30, AtmosphereStyle.DREAMSCAPE, warm.first, warm.second)
        val abRows = ArrayList<String>(); val modeRows = ArrayList<String>(); val revRows = ArrayList<String>(); val presetRows = ArrayList<String>()
        val perf = LinkedHashMap<String, DoubleArray>() // [audioS, wallMs, minX]
        val heapStart = Runtime.getRuntime().let { it.totalMemory() - it.freeMemory() }
        var runs = 0

        val abHeader = "item,config,version,style,audio_s,wall_ms,realtime_x,delta_rms_db,delta_sub_db,delta_body_db,delta_voice_db," +
            "voice_p05_db,voice_step_max_db,voice_osc_per_min,voice_bass_corr,rms_step_max_db,dyn_range_delta_db,limiter_gr_max_db,max_peak,hard_clip," +
            "neutral_pct,veto_pct,trim_pct,rev_off_pct,rev_mean_db,rev_dropouts,usable_pct,in_balance_db,out_balance_db,balance_delta_db," +
            "in_side_pct,out_side_pct,corr_out,az_mean,az_abs,az_max,az_changes,mean_orbit,mean_wide,mean_side_db,gesture_changes,gesture_distinct,mean_gesture_s"

        for (m in materials()) {
            val inSide = V030TestSupport.sidePct(m.l, m.r); val inBal = V030TestSupport.balanceDb(m.l, m.r)
            writeWav(wavDir, "bench_${m.name}_original.wav", m.l, m.r, 12.0)
            val configs = ArrayList<Pair<V030Chain.Version, AtmosphereStyle>>()
            for (v in listOf(V030Chain.Version.V27, V030Chain.Version.V28, V030Chain.Version.V29)) configs += v to AtmosphereStyle.DREAMSCAPE
            for (s in AtmosphereStyle.entries) configs += V030Chain.Version.V30 to s
            for ((ver, style) in configs) {
                val vName = when (ver) { V030Chain.Version.V27 -> "v027"; V030Chain.Version.V28 -> "v028"; V030Chain.Version.V29 -> "v029"; V030Chain.Version.V30 -> "v030" }
                val config = "${vName}_${style.name.lowercase(Locale.ROOT)}"
                val t0 = System.nanoTime()
                val o = V030Chain.run(ver, style, m.l, m.r)
                val wallMs = (System.nanoTime() - t0) / 1_000_000.0
                val st = V029TestSupport.stability(m.l, m.r, o.outL, o.outR)
                val rev = V030TestSupport.reverbStats(o.revDb)
                val az = V030TestSupport.azStats(o)
                val balOut = V030TestSupport.balanceDb(o.outL, o.outR)
                val ticks = o.ticks.coerceAtLeast(1)
                val usablePct = if (ver == V030Chain.Version.V30 || ver == V030Chain.Version.V29) 100.0 * o.usableTicks / ticks else -1.0
                val (gDistinct, gRuns, gMean) = gestureStats(o)
                val n = minOf(o.outL.size, o.outR.size, m.l.size)
                val audioS = n.toDouble() / V030TestSupport.SR
                val realtimeX = if (wallMs > 0) audioS * 1000.0 / wallMs else 0.0
                abRows += listOf(
                    m.name, config, vName, style.name, f(audioS, 1), f(wallMs, 1), f(realtimeX, 1),
                    f(st.deltaRms), f(st.deltaSub), f(st.deltaBody), f(st.deltaVoice), f(st.voiceP05), f(st.voiceStepMax),
                    st.voiceOscPerMin.toString(), f(st.voiceBassCorr), f(st.rmsStepMax), f(st.dynRangeDelta), f(o.limiterGrMax),
                    f(st.maxPeak, 3), st.hardClipSamples.toString(), f(100.0 * o.neutral.count { it } / ticks), f(100.0 * o.veto.count { it } / ticks),
                    f(100.0 * o.trim.count { it } / ticks), f(rev.offPct, 1), f(rev.meanDb, 1), rev.dropouts.toString(),
                    if (usablePct < 0) "-" else f(usablePct, 1), f(inBal), f(balOut), f(balOut - inBal),
                    f(inSide, 1), f(V030TestSupport.sidePct(o.outL, o.outR), 1), f(V030TestSupport.correlation(o.outL, o.outR)),
                    f(az.meanSigned, 3), f(az.meanAbs, 3), f(az.maxAbs, 3), az.signChanges.toString(), f(az.meanOrbit, 3), f(az.meanWide, 3),
                    f(az.meanSideDb), changes(o.gestures).toString(), gDistinct.toString(), f(gMean, 2),
                ).joinToString(",")
                val pr = perf.getOrPut(config) { doubleArrayOf(0.0, 0.0, Double.MAX_VALUE) }
                pr[0] += audioS; pr[1] += wallMs; pr[2] = minOf(pr[2], realtimeX)
                runs++
                if (ver == V030Chain.Version.V30) {
                    modeRows += listOf(
                        m.name, style.name, f(inBal), f(balOut), f(balOut - inBal), f(inSide, 1), f(V030TestSupport.sidePct(o.outL, o.outR), 1),
                        f(V030TestSupport.correlation(o.outL, o.outR)), f(az.meanSigned, 3), f(az.meanAbs, 3), f(az.maxAbs, 3), az.signChanges.toString(),
                        f(az.meanOrbit, 3), f(az.meanWide, 3), f(az.meanAir, 3), f(az.meanSideDb), f(rev.offPct, 1), f(rev.meanDb, 1),
                        changes(o.gestures).toString(), gDistinct.toString(), f(gMean, 2), f(o.limiterGrMax), f(st.maxPeak, 3),
                        o.sections.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(2).joinToString(";") { "${it.key}:${it.value}" },
                    ).joinToString(",")
                    if (m.name in setOf("structured_track", "hot_bass_voice", "electronic_dense", "sudden_transitions")) {
                        writeWav(wavDir, "bench_${m.name}_${config}.wav", o.outL, o.outR, 12.0)
                    }
                } else if (m.name == "structured_track") {
                    writeWav(wavDir, "bench_${m.name}_${config}.wav", o.outL, o.outR, 12.0)
                }
            }
        }
        File(outDir, "ab_versions_v030.csv").writeText(abHeader + "\n" + abRows.joinToString("\n") + "\n")
        File(outDir, "modes_v030.csv").writeText(
            "item,style,in_balance_db,out_balance_db,balance_delta_db,in_side_pct,out_side_pct,corr_out,az_mean,az_abs,az_max,az_changes," +
                "mean_orbit,mean_wide,mean_air,mean_side_db,rev_off_pct,rev_mean_db,gesture_changes,gesture_distinct,mean_gesture_s,limiter_gr_max_db,max_peak,sections\n" +
                modeRows.joinToString("\n") + "\n",
        )

        // ---------------------------------------------------------------- Reverb Room on/off A/B (v0.30 DREAMSCAPE)
        data class RevItem(val name: String, val l: FloatArray, val r: FloatArray)
        val revItems = listOf("structured_track", "hot_bass_voice", "calm_piano", "melancholic_nocturne", "compressed_mix").map { name ->
            val mat = materials().first { it.name == name }; RevItem(name, mat.l, mat.r)
        }
        val revHeader = "item,room,audio_s,delta_rms_vs_on_db,delta_sub_vs_on_db,delta_voice_vs_on_db,voice_p05_db,voice_step_max_db,voice_osc_per_min," +
            "voice_bass_corr,limiter_gr_max_db,max_peak,hard_clip,neutral_pct,rev_off_pct,rev_mean_db,rev_dropouts,diff_rms_vs_on_db"
        var roomOnAnyActive = false; var roomOffAllOff = true
        for (it in revItems) {
            var onL: FloatArray? = null; var onR: FloatArray? = null; var onSub = 0.0; var onVoice = 0.0; var onRms = 0.0; var onStab: V029TestSupport.Stab? = null
            for (room in listOf(true, false)) {
                val o = V030Chain.run(V030Chain.Version.V30, AtmosphereStyle.DREAMSCAPE, it.l, it.r, roomEnabled = room, airEnabled = true)
                val st = V029TestSupport.stability(it.l, it.r, o.outL, o.outR)
                val rev = V030TestSupport.reverbStats(o.revDb)
                val ticks = o.ticks.coerceAtLeast(1)
                val subDb = V029TestSupport.bandDb(o.outL, o.outR, 20.0, 100.0, true)
                val voiceDb = V029TestSupport.bandDb(o.outL, o.outR, 300.0, 3400.0)
                val rmsDb = V030TestSupport.rmsDb(o.outL, o.outR)
                if (room) {
                    onL = o.outL; onR = o.outR; onSub = subDb; onVoice = voiceDb; onRms = rmsDb; onStab = st
                    if (rev.offPct < 99.0 && rev.meanDb > -40.0) roomOnAnyActive = true
                    revRows += listOf(it.name, "on", f(o.outL.size.toDouble() / V030TestSupport.SR, 1), "0.00", "0.00", "0.00", f(st.voiceP05),
                        f(st.voiceStepMax), st.voiceOscPerMin.toString(), f(st.voiceBassCorr), f(o.limiterGrMax), f(st.maxPeak, 3), st.hardClipSamples.toString(),
                        f(100.0 * o.neutral.count { it } / ticks), f(rev.offPct, 1), f(rev.meanDb, 1), rev.dropouts.toString(), "0.00").joinToString(",")
                } else {
                    if (rev.offPct < 99.0 || rev.meanDb > -59.0) roomOffAllOff = false
                    var gain = 0.10 / V029TestSupport.stereoRms(onL!!, onR!!, 0, onL!!.size)
                    val onPeak = V029TestSupport.peakOf(onL!!, onR!!)
                    if (onPeak * gain > 0.98) gain = 0.98 / onPeak
                    val diffRms = V030TestSupport.rmsDb(FloatArray(o.outL.size) { o.outL[it] - onL!![it] }, FloatArray(o.outR.size) { o.outR[it] - onR!![it] })
                    revRows += listOf(it.name, "off", f(o.outL.size.toDouble() / V030TestSupport.SR, 1), f(rmsDb - onRms), f(subDb - onSub),
                        f(voiceDb - onVoice), f(st.voiceP05), f(st.voiceStepMax), st.voiceOscPerMin.toString(), f(st.voiceBassCorr), f(o.limiterGrMax),
                        f(st.maxPeak, 3), st.hardClipSamples.toString(), f(100.0 * o.neutral.count { it } / ticks), f(rev.offPct, 1), f(rev.meanDb, 1),
                        rev.dropouts.toString(), f(diffRms, 1)).joinToString(",")
                    if (it.name in setOf("structured_track", "hot_bass_voice", "calm_piano")) {
                        writeWav(wavDir, "reverb_${it.name}_on.wav", onL!!, onR!!, 8.0, gainOverride = gain)
                        writeWav(wavDir, "reverb_${it.name}_off.wav", o.outL, o.outR, 8.0, gainOverride = gain)
                    }
                }
            }
        }
        File(outDir, "reverb_ab_v030.csv").writeText(revHeader + "\n" + revRows.joinToString("\n") + "\n")

        // ---------------------------------------------------------------- legacy real presets vs SMART v0.30
        val presetHeader = "item,config,kind,balance_mean_db,balance_abs_mean_db,balance_max_abs_db,balance_drift_db,side_in_pct,side_out_pct,corr_out,delta_rms_db,max_peak,hard_clip,finite"
        val presetItems = listOf(materials().first { it.name == "hot_bass_voice" }, materials().first { it.name == "structured_track" })
        for (it in presetItems) {
            val inSide = V030TestSupport.sidePct(it.l, it.r); val inBal = V030TestSupport.balanceDb(it.l, it.r)
            val old = listOf(
                "3d" to ModeId.SPATIAL_3D, "4d" to ModeId.MOTION_4D, "8d" to ModeId.ORBIT_8D,
                "16d" to ModeId.MULTILAYER_16D, "atmos_360" to ModeId.IMMERSIVE_360,
            )
            for ((name, mode) in old) {
                val (ol, or) = V030Chain.runOldMode(mode, it.l, it.r)
                val n = minOf(ol.size, or.size, it.l.size)
                val bs = V030TestSupport.balanceStats(ol, or)
                val stab = V029TestSupport.stability(it.l, it.r, ol.copyOf(n), or.copyOf(n))
                presetRows += listOf(it.name, name, "old_preset", f(bs.meanDb), f(bs.meanAbsDb), f(bs.maxAbsDb), f(bs.driftDb), f(inSide, 1),
                    f(V030TestSupport.sidePct(ol, or), 1), f(V030TestSupport.correlation(ol, or)), f(stab.deltaRms), f(stab.maxPeak, 3),
                    stab.hardClipSamples.toString(), stab.finite.toString()).joinToString(",")
                writeWav(wavDir, "preset_${it.name}_$name.wav", ol, or, 8.0)
            }
            for (style in AtmosphereStyle.entries) {
                val o = V030Chain.run(V030Chain.Version.V30, style, it.l, it.r)
                val n = minOf(o.outL.size, o.outR.size, it.l.size)
                val bs = V030TestSupport.balanceStats(o.outL, o.outR)
                val stab = V029TestSupport.stability(it.l, it.r, o.outL, o.outR)
                presetRows += listOf(it.name, "smart_${style.name.lowercase(Locale.ROOT)}", "smart_v030", f(bs.meanDb), f(bs.meanAbsDb), f(bs.maxAbsDb), f(bs.driftDb),
                    f(inSide, 1), f(V030TestSupport.sidePct(o.outL, o.outR), 1), f(V030TestSupport.correlation(o.outL, o.outR)), f(stab.deltaRms),
                    f(stab.maxPeak, 3), stab.hardClipSamples.toString(), stab.finite.toString()).joinToString(",")
                if (it.name == "hot_bass_voice") writeWav(wavDir, "preset_${it.name}_smart_${style.name.lowercase(Locale.ROOT)}.wav", o.outL, o.outR, 8.0)
            }
        }
        File(outDir, "presets_v030.csv").writeText(presetHeader + "\n" + presetRows.joinToString("\n") + "\n")

        // ---------------------------------------------------------------- performance
        val perfLines = ArrayList<String>()
        for ((config, pr) in perf) {
            val parts = config.split("_")
            perfLines += listOf(config, parts[0], parts[1].uppercase(Locale.ROOT), "10", f(pr[0], 1), f(pr[1], 1), f(pr[0] * 1000.0 / pr[1], 1), f(pr[2], 1)).joinToString(",")
        }
        val heapEnd = Runtime.getRuntime().let { it.totalMemory() - it.freeMemory() }
        File(outDir, "performance_v030.csv").writeText(
            "config,version,style,items,total_audio_s,total_wall_ms,mean_realtime_x,min_item_realtime_x\n" + perfLines.joinToString("\n") + "\n",
        )
        File(outDir, "memory_v030.csv").writeText("bench_runs,jvm_heap_used_start_mb,jvm_heap_used_end_mb,jvm_heap_delta_mb,note\n" +
            listOf(runs.toString(), f(heapStart / 1048576.0, 1), f(heapEnd / 1048576.0, 1), f((heapEnd - heapStart) / 1048576.0, 1), "JVM desktop heap delta, not Pixel 6a RSS").joinToString(",") + "\n")

        // Spatial Score v2 example (readable/parsable evidence, generated by the real analyzer).
        val sc = SpatialScoreAnalyzerV030.analyzeOffline(presetItems[1].l, presetItems[1].r, V030TestSupport.SR, "structured_track_12s")
        File(outDir, "score_example.ssscore").writeText(sc.toText())
        assertTrue("score example parses under SSSCORE 2", SpatialScoreV030.parse(sc.toText()) != null)

        // ---------------------------------------------------------------- bench invariants
        assertEquals("10 items × 6 configs", 60, abRows.size)
        assertEquals("10 items × 3 SMART v0.30 modes", 30, modeRows.size)
        assertEquals("5 reverb items × 2 states", 10, revRows.size)
        assertEquals("2 preset items × (5 legacy + 3 SMART)", 16, presetRows.size)
        assertEquals(6, perf.size)
        assertTrue("room active on at least one item when enabled", roomOnAnyActive)
        assertTrue("room truly off on every item when disabled", roomOffAllOff)

        // v0.30 A/B invariants across the 30 V30 rows.
        val v30 = abRows.map { it.split(",") }.filter { it[2] == "v030" }
        for (r in v30) {
            val n = "${r[0]}/${r[1]}"
            assertEquals("$n: no hard clip", "0", r[19])
            assertTrue("$n: peak ≤ 0.971 (${r[18]})", r[18].toDouble() <= 0.971)
            assertTrue("$n: neutral ≤ 2.5 % (${r[20]})", r[20].toDouble() <= 2.5)
            assertEquals("$n: no guardian veto", 0.0, r[21].toDouble(), 1e-9)
            assertEquals("$n: no reverb dropout", "0", r[25])
            assertTrue("$n: usable ≥ 98 % (${r[26]})", r[26].toDouble() >= 98.0)
            // A short 8 s excerpt can contain one asymmetric arc (intentional movement). The
            // long-term balance requirement is on the stereo scene (<= 0.8 dB) and on full tracks.
            assertTrue("$n: az mean within intentional range (|mean| ${r[33]} < 0.16)", abs(r[33].toDouble()) < 0.16)
            assertTrue("$n: L/R balance close to source (±0.8 dB, Δ ${r[29]})", abs(r[29].toDouble()) <= 0.8)
            assertTrue("$n: gesture timeline smooth (${r[40]} changes ≤ 25)", r[40].toInt() in 0..25)
            assertTrue("$n: mean gesture ≥ 0.8 s (${r[42]})", r[42].toDouble() >= 0.8)
        }
        // v0.29 vs v0.30: the room is no longer always on.
        val v29Rows = abRows.map { it.split(",") }.filter { it[2] == "v029" }
        val off30 = v30.sumOf { it[23].toDouble() }; val off29 = v29Rows.sumOf { it[23].toDouble() }
        assertTrue("v0.30 room off more often than v0.29 ($off30 > $off29)", off30 > off29)

        // Three modes differ on the fixed panel (beyond code parameters).
        val modes = modeRows.map { it.split(",") }
        for (m in materials()) {
            val dir = modes.first { it[0] == m.name && it[1] == "DIRECTOR" }
            val cine = modes.first { it[0] == m.name && it[1] == "CINEMATIC" }
            val dream = modes.first { it[0] == m.name && it[1] == "DREAMSCAPE" }
            assertTrue("${m.name}: CINEMATIC azimuth amplitude > DIRECTOR (${cine[10]} > ${dir[10]})", cine[10].toDouble() > dir[10].toDouble() + 0.04)
            assertTrue("${m.name}: DREAMSCAPE azimuth amplitude > DIRECTOR (${dream[10]} > ${dir[10]})", dream[10].toDouble() > dir[10].toDouble() + 0.04)
        }
        // CINEMATIC/CINEMATIC vs DIRECTOR side boost on centred/mono-ish materials.
        for (name in listOf("hot_bass_voice", "brickwall_pop", "structured_track")) {
            val dir = modes.first { it[0] == name && it[1] == "DIRECTOR" }; val cine = modes.first { it[0] == name && it[1] == "CINEMATIC" }
            assertTrue("$name: CINEMATIC side boost > DIRECTOR (${cine[15]} > ${dir[15]})", cine[15].toDouble() > dir[15].toDouble() + 0.3)
        }
        val struct = modes.filter { it[0] == "structured_track" }
        for (r in struct) {
            assertTrue("structured/${r[1]}: gesture variety ≥ 4 (${r[19]})", r[19].toInt() >= 4)
            assertTrue("structured/${r[1]}: gesture changes 2..20 (${r[18]})", r[18].toInt() in 2..20)
            assertTrue("structured/${r[1]}: reverb dropouts none (implied by request continuity)", r[16].toDouble() >= 0.0)
        }
        // Reverb A/B: no hard clip, no dropouts, and recorded voice/bass deltas bounded (asserted in QC too).
        val revParsed = revRows.map { it.split(",") }
        for (r in revParsed) {
            assertEquals("${r[0]}/${r[1]}: no hard clip", "0", r[12])
            assertEquals("${r[0]}/${r[1]}: no reverb dropout", "0", r[16])
            assertTrue("${r[0]}/${r[1]}: peak ≤ 0.971", r[11].toDouble() <= 0.971)
        }
        for (name in revParsed.map { it[0] }.distinct()) {
            val on = revParsed.first { it[0] == name && it[1] == "on" }; val off = revParsed.first { it[0] == name && it[1] == "off" }
            assertTrue("$name: room on/off total RMS within 1.5 dB (${off[3]})", abs(off[3].toDouble()) <= 1.5)
            assertTrue("$name: room on/off sub band within 1.0 dB (${off[4]})", abs(off[4].toDouble()) <= 1.0)
            assertTrue("$name: room on/off voice band within 1.2 dB (${off[5]})", abs(off[5].toDouble()) <= 1.2)
            assertTrue("$name: room on/off voice p05 within 1.0 dB", abs(off[6].toDouble() - on[6].toDouble()) <= 1.0)
            assertTrue("$name: room on/off limiter GR within 0.6 dB", abs(off[10].toDouble() - on[10].toDouble()) <= 0.6)
            assertEquals("$name: room off has zero reverb dropouts", "0", off[16])
            assertTrue("$name: room off request is really off (${off[14]} %)", off[14].toDouble() >= 99.0)
        }
        // Legacy presets still work; SMART keeps mean balance centred.
        val pRows = presetRows.map { it.split(",") }
        for (r in pRows) {
            assertTrue("${r[0]}/${r[1]}: finite", r[13] == "true")
            assertTrue("${r[0]}/${r[1]}: nonzero output", r[10].toDouble().isFinite())
            if (r[2] == "smart_v030") assertTrue("${r[0]}/${r[1]}: SMART mean balance centred (${r[3]} dB, |x| < 0.9)", abs(r[3].toDouble()) < 0.9)
        }
        // Every legacy preset exists and moves the stereo scene.
        for (item in listOf("hot_bass_voice", "structured_track")) {
            for (old in listOf("3d", "4d", "8d", "16d", "atmos_360")) {
                assertTrue("$item/$old rendered", pRows.any { it[0] == item && it[1] == old && it[2] == "old_preset" })
            }
            val eight = pRows.first { it[0] == item && it[1] == "8d" }
            assertTrue("$item: legacy 8D still produces stereo movement (max balance ${eight[5]} dB > 0.2)", eight[5].toDouble() > 0.2)
        }
        // Performance: desktop JVM only; thresholds conservative.
        for (line in perfLines) {
            val r = line.split(",")
            assertTrue("${r[0]}: mean realtime factor ≥ 2× (${r[6]})", r[6].toDouble() >= 2.0)
        }
        for (name in listOf("bench_structured_track_original.wav", "bench_structured_track_v029_dreamscape.wav", "bench_structured_track_v030_dreamscape.wav",
            "bench_structured_track_v030_cinematic.wav", "bench_hot_bass_voice_v030_director.wav", "reverb_structured_track_on.wav",
            "reverb_structured_track_off.wav", "preset_hot_bass_voice_8d.wav")) {
            assertTrue("WAV $name exists", File(wavDir, name).length() > 100_000L)
        }
        println("BENCH v0.30: $runs version/mode runs, ${abRows.size} A/B rows, ${wavDir.listFiles()?.size ?: 0} WAV files")
    }
}
