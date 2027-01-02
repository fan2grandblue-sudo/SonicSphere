package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.smart.SmartEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import kotlin.math.sqrt

/**
 * v0.39 CPU / memory bench (JVM desktop only — never a Pixel 6a claim):
 *  - repeated renders V0.37/V0.38/V0.39 × 3 modes × 6 materials (5 measured passes, warm-up pass),
 *    wall/cpu mean, median, dispersion (min/max/p90), worst case realtime ×;
 *  - per-component stage ablation (single switch off at a time) + micro-benches;
 *  - audio-thread allocation measurement (HotSpot getThreadAllocatedBytes), heap delta.
 * Same machine, same JVM, same fixtures, same block size (256), same sample rate (48 kHz),
 * same warm-up for all versions. Run with JAVA_TOOL_OPTIONS="-XX:-DontCompileHugeMethods" to
 * reproduce the V0.38 JIT root cause (see docs/PERFORMANCE_V039.md).
 */
class V039CpuTest {
    private val sr = 48000
    private val block = 256
    private val outDir = File(V029TestSupport.repoRoot(), "docs/measurements/v039")
    private fun f(v: Double, d: Int = 3) = String.format(Locale.ROOT, "%.${d}f", v)

    private val materials = listOf("structured_track", "hot_bass_voice", "brickwall_pop", "electronic_dense", "instrumental_groove", "powerful_bass")
    private val versions = listOf(V036Chain.Version.V37, V036Chain.Version.V38, V036Chain.Version.V39)
    private val vName = mapOf(V036Chain.Version.V37 to "v037", V036Chain.Version.V38 to "v038", V036Chain.Version.V39 to "v039")

    private fun stats(a: DoubleArray): DoubleArray {
        val s = a.sortedArray()
        val mean = a.average()
        val med = if (s.size % 2 == 1) s[s.size / 2] else 0.5 * (s[s.size / 2 - 1] + s[s.size / 2])
        val p90 = s[((s.size - 1) * 0.90).toInt()]
        return doubleArrayOf(mean, med, s.first(), s.last(), p90)
    }

    private fun dict(l: FloatArray, r: FloatArray) = SpatialDirectiveV035(
        style = AtmosphereStyle.CINEMATIC, active = true, orbitMix = 0.70f, wideMix = 0.50f, airMix = 0.20f,
        azimuth = 0.35f, azimuthHigh = -0.25f, azimuthAir = 0.20f, distance = 0.35f, elevation = 0.10f,
        width = 0.60f, air = 0.45f, reflections = 0.40f, reverbDb = -18f, sideBoostDb = 5.0f,
        protectVoice = true, components = SpatialDirectiveV035.COMPONENT_ALL, neutral = false,
    )

    @Test
    fun cpuRepeatedV037V038V039AndComponentAblation() {
        outDir.mkdirs()
        val cpuBean = Class.forName("java.lang.management.ManagementFactory").getMethod("getThreadMXBean").invoke(null)
        val cpuMethod = Class.forName("java.lang.management.ThreadMXBean").getMethod("getCurrentThreadCpuTime")
        val allocMethod = try {
            Class.forName("com.sun.management.ThreadMXBean").getMethod("getThreadAllocatedBytes", java.lang.Long.TYPE)
        } catch (t: Throwable) { null }
        fun allocated(): Long = try { if (allocMethod != null) allocMethod.invoke(cpuBean, java.lang.Thread.currentThread().id) as Long else -1L } catch (t: Throwable) { -1L }
        fun cpuMs(): Double = try { (cpuMethod.invoke(cpuBean) as Long) / 1_000_000.0 } catch (t: Throwable) { Double.NaN }

        val heapStart = Runtime.getRuntime().let { it.totalMemory() - it.freeMemory() }
        val mats = materials.associateWith { V034TestSupport.material(it) }
        val audioS = mats.values.first().first.size.toDouble() / sr
        assertEquals(8.0, audioS, 0.01)

        // Warm-up pass: every version × style × material, not measured (JIT + class load).
        for (v in versions) for (style in AtmosphereStyle.entries) for ((_, sig) in mats) V036Chain.run(v, style, sig.first, sig.second)

        val passRows = ArrayList<String>()
        val perCsv = ArrayList<String>()
        val passes = 5
        for (pass in 1..passes) {
            for (v in versions) for (style in AtmosphereStyle.entries) {
                for ((name, sig) in mats) {
                    val a0 = allocated(); val c0 = cpuMs(); val t0 = System.nanoTime()
                    V036Chain.run(v, style, sig.first, sig.second)
                    val wall = (System.nanoTime() - t0) / 1e6
                    val cpu = cpuMs() - c0
                    val al = if (a0 >= 0) allocated() - a0 else -1L
                    perCsv += listOf(pass.toString(), vName[v]!!, style.name, name, f(audioS, 1), f(wall, 2), f(cpu, 2),
                        f(audioS * 1000.0 / wall, 2), al.toString()).joinToString(",")
                    passRows += listOf(pass.toString(), vName[v]!!, style.name, f(audioS, 1), f(wall, 2), f(cpu, 2),
                        f(audioS * 1000.0 / wall, 2), al.toString()).joinToString(",")
                }
            }
        }
        File(outDir, "cpu_runs_v039.csv").writeText("pass,version,style,item,audio_s,wall_ms,cpu_ms,realtime_x,alloc_bytes\n" + perCsv.joinToString("\n") + "\n")
        // Summary per version × style.
        val summary = ArrayList<String>()
        val sumHeader = "version,style,runs,audio_s_per_run,wall_ms_mean,wall_ms_median,wall_ms_min,wall_ms_max,wall_ms_p90," +
            "cpu_ms_mean,cpu_ms_median,cpu_ms_min,cpu_ms_max,realtime_mean,realtime_median,realtime_worst,alloc_bytes_per_audio_s"
        val summaryMap = LinkedHashMap<String, Map<String, Double>>()
        for (v in versions) for (style in AtmosphereStyle.entries) {
            val sub = passRows.map { it.split(",") }.filter { it[1] == vName[v] && it[2] == style.name }
            val walls = sub.map { it[4].toDouble() }.toDoubleArray()
            val cpus = sub.map { it[5].toDouble() }.toDoubleArray()
            val sw = stats(walls); val sc = stats(cpus)
            val allocAvg = sub.map { it[7].toDouble() }.average()
            val row = listOf(vName[v]!!, style.name, sub.size.toString(), f(audioS, 1), f(sw[0], 2), f(sw[1], 2), f(sw[2], 2), f(sw[3], 2), f(sw[4], 2),
                f(sc[0], 2), f(sc[1], 2), f(sc[2], 2), f(sc[3], 2),
                f(audioS * 1000.0 / sw[0], 2), f(audioS * 1000.0 / sw[1], 2), f(audioS * 1000.0 / sw[3], 2),
                f(allocAvg / audioS, 1)).joinToString(",")
            summary += row
            summaryMap["${vName[v]}/${style.name}"] = sumHeader.split(",").zip(row.split(",")).toMap().mapValues { it.value.toDoubleOrNull() ?: 0.0 }
            println("CPU39 $vName $style wall_med=%.2f mean=%.2f min=%.2f max=%.2f p90=%.2f cpu_med=%.2f rt_med=%.2fx rt_worst=%.2fx alloc=%.1f B/s".format(
                sw[1], sw[0], sw[2], sw[3], sw[4], sc[1], audioS * 1000.0 / sw[1], audioS * 1000.0 / sw[3], allocAvg / audioS))
        }
        File(outDir, "cpu_summary_v039.csv").writeText(sumHeader + "\n" + summary.joinToString("\n") + "\n")

        // ---- component ablation on direct V0.39 stage (same directive, 8s materials, median of 3).
        val ablHeader = "item,config,blocks,ms_median,ms_min,ms_max,delta_vs_full_ms,delta_vs_full_pct,realtime_x"
        val ablRows = ArrayList<String>()
        val ablMats = listOf("hot_bass_voice", "voice_only", "structured_track", "brickwall_pop").filter { it in mats }
        val cfgs = listOf(
            "full" to booleanArrayOf(true, true, true, true, true, true, true),
            "no_low_limiter" to booleanArrayOf(false, true, true, true, true, true, true),
            "no_rest_limiter" to booleanArrayOf(true, false, true, true, true, true, true),
            "no_rider_agc" to booleanArrayOf(true, true, false, true, true, true, true),
            "no_balance" to booleanArrayOf(true, true, true, false, true, true, true),
            "no_tp_guard" to booleanArrayOf(true, true, true, true, false, true, true),
            "no_spatial" to booleanArrayOf(true, true, true, true, true, false, true),
            "no_bass_tamer" to booleanArrayOf(true, true, true, true, true, true, false),
            "dry_all_off" to booleanArrayOf(false, false, false, false, false, false, false),
        )
        for ((sname, sig) in ablMats.associateWith { mats[it]!! }) {
            val (l, r) = sig
            val n = l.size / block * block
            val d = dict(l, r)
            // Warm up every configuration once (JIT), then measure in interleaved rounds so
            // slow CPU drift / background load affects all configurations the same way.
            fun runCfg(sw: BooleanArray): Double {
                val stage = MusicSpatialStageV039(sr, 2048, 0.975f, sw[0], sw[1], sw[2], sw[3], sw[4], sw[5], sw[6])
                val sl = FloatArray(block); val srh = FloatArray(block)
                val t0 = System.nanoTime()
                for (b in 0 until n / block) {
                    System.arraycopy(l, b * block, sl, 0, block); System.arraycopy(r, b * block, srh, 0, block)
                    stage.process(sl, srh, block, d)
                }
                return (System.nanoTime() - t0) / 1e6
            }
            for ((_, sw) in cfgs) runCfg(sw)
            val timings = LinkedHashMap<String, DoubleArray>()
            for ((cname, _) in cfgs) timings[cname] = DoubleArray(5)
            for (round in 0 until 5) for ((cname, sw) in cfgs) timings[cname]!![round] = runCfg(sw)
            var fullMedian = 1.0
            for ((cname, sw) in cfgs) {
                val times = timings[cname]!!
                val st = stats(times)
                if (cname == "full") fullMedian = st[1]
                val delta = st[1] - fullMedian
                ablRows += listOf(sname, cname, (n / block).toString(), f(st[1], 2), f(st[2], 2), f(st[3], 2),
                    if (cname == "full") "0.00" else f(delta, 2), if (cname == "full") "0.00" else f(100.0 * delta / fullMedian, 1),
                    f(n.toDouble() / sr * 1000.0 / st[1], 2)).joinToString(",")
                println("ABL39_CPU %-18s %-16s med=%.2f ms delta=%+.2f ms (%.1f%%) rt=%.1fx blocks=%d".format(
                    sname, cname, st[1], if (cname == "full") 0.0 else delta, if (cname == "full") 0.0 else 100.0 * delta / fullMedian,
                    n.toDouble() / sr * 1000.0 / st[1], n / block))
                assertTrue("$sname/$cname ms fini", st[1].isFinite() && st[1] > 0.0)
            }
        }
        File(outDir, "cpu_ablation_v039.csv").writeText(ablHeader + "\n" + ablRows.joinToString("\n") + "\n")

        // ---- micro-benches + allocations + heap.
        val micro = ArrayList<String>()
        val microHeader = "component,work,ms_median,ms_min,ms_max,metric,value,note"
        fun addMicro(component: String, work: String, times: DoubleArray, metric: String, value: String, note: String) {
            val st = stats(times)
            micro += listOf(component, work, f(st[1], 3), f(st[2], 3), f(st[3], 3), metric, value, note).joinToString(",")
            println("MICRO39 %-28s work=%s ms_med=%.2f %s=%s".format(component, work, st[1], metric, value))
        }
        // TruePeakGuardV039 process on 8s stereo buffer.
        run {
            val (l, r) = mats["brickwall_pop"]!!
            val work = l.copyOf(); val wr = r.copyOf()
            val times = DoubleArray(3)
            for (rep in 0..3) {
                val g = TruePeakGuardV039(sr)
                val sl = FloatArray(block); val srh = FloatArray(block)
                val t0 = System.nanoTime()
                for (b in 0 until l.size / block) {
                    System.arraycopy(l, b * block, sl, 0, block); System.arraycopy(r, b * block, srh, 0, block)
                    g.process(sl, srh, block)
                }
                val ms = (System.nanoTime() - t0) / 1e6
                if (rep > 0) times[rep - 1] = ms
            }
            addMicro("TruePeakGuardV039", "8s stereo", times, "realtime_x", f(8000.0 / stats(times)[1], 1), "guard only")
        }
        // BinauralExpansionUnitV039 process on 8s stereo buffer.
        run {
            val (l, r) = mats["structured_track"]!!
            val n = l.size
            val times = DoubleArray(3)
            for (rep in 0..3) {
                val u = BinauralExpansionUnitV039(sr, voiceCarrier = false)
                val oL = FloatArray(n); val oR = FloatArray(n)
                val t0 = System.nanoTime()
                u.process(l, r, oL, oR, 0, n, 0.35f, 0.10f, 0.30f, 0.60f, 0.50f)
                val ms = (System.nanoTime() - t0) / 1e6
                if (rep > 0) times[rep - 1] = ms
            }
            addMicro("BinauralExpansionUnitV039", "8s stereo", times, "realtime_x", f(8000.0 / stats(times)[1], 1), "HRTF mid layer only")
        }
        // StereoBalanceV039.updateFinal 200k calls.
        run {
            val b = StereoBalanceV039(sr)
            val times = DoubleArray(3)
            for (rep in 0..3) {
                b.reset()
                val t0 = System.nanoTime()
                for (k in 0 until 200_000) b.updateFinal(256, true, true, 1.0, 1.02, 1.0, 1.0, 1.03, 1.0, 1.0, 0.99, 2.03, 1.99, 1f, 0.4f)
                val ms = (System.nanoTime() - t0) / 1e6
                if (rep > 0) times[rep - 1] = ms
            }
            addMicro("StereoBalanceV039", "200k updateFinal", times, "ns_per_call", f(stats(times)[1] * 1e6 / 200_000.0, 1), "final-bus servo update")
        }
        // SmartEngine control path (analyze + tick) on 8s stereo material, no audio stage.
        run {
            val (l, r) = mats["structured_track"]!!
            val n = l.size
            val times = DoubleArray(3)
            for (rep in 0..3) {
                val smart = SmartEngine(sr, enableSpatialV039 = true)
                smart.updateConfig(smart.config.copy(aiEnabled = false, atmosphereEnabled = true, atmosphereStyle = AtmosphereStyle.CINEMATIC))
                val il = FloatArray(block); val ir = FloatArray(block)
                val t0 = System.nanoTime()
                var now = 1000L
                for (b in 0 until n / block) {
                    System.arraycopy(l, b * block, il, 0, block); System.arraycopy(r, b * block, ir, 0, block)
                    smart.analyze(il, ir, block)
                    if (b % 12 == 0) { smart.tick(now, (b * block * 1000L) / sr, true); now += 64 }
                }
                val ms = (System.nanoTime() - t0) / 1e6
                smart.musicAi.close()
                if (rep > 0) times[rep - 1] = ms
            }
            addMicro("SmartEngine_control_V039", "8s analyze+tick", times, "realtime_x", f(8000.0 / stats(times)[1], 1), "analyzer+director, no audio stage")
        }
        File(outDir, "micro_v039.csv").writeText(microHeader + "\n" + micro.joinToString("\n") + "\n")

        // Allocations on the audio path: direct stage 8s render (after warm-up) and V036Chain V39 8s.
        val (al, ar) = mats["hot_bass_voice"]!!
        val nAlloc = al.size / block * block
        val dA = dict(al, ar)
        run {
            val st = MusicSpatialStageV039(sr, 2048)
            val sl = FloatArray(block); val srh = FloatArray(block)
            for (b in 0 until 64) { System.arraycopy(al, b * block, sl, 0, block); System.arraycopy(ar, b * block, srh, 0, block); st.process(sl, srh, block, dA) }
        }
        var stageAlloc = -1L
        run {
            val st = MusicSpatialStageV039(sr, 2048)
            val sl = FloatArray(block); val srh = FloatArray(block)
            val a0 = allocated()
            for (b in 0 until nAlloc / block) {
                System.arraycopy(al, b * block, sl, 0, block); System.arraycopy(ar, b * block, srh, 0, block)
                st.process(sl, srh, block, dA)
            }
            if (a0 >= 0) stageAlloc = allocated() - a0
            println("ALLOC39 stage_8s_bytes=$stageAlloc blocks=${st.blocksProcessed()} rate=%.3f B/audio_s".format(stageAlloc / 8.0))
        }
        var chainAlloc = -1L
        run {
            val a0 = allocated()
            V036Chain.run(V036Chain.Version.V39, AtmosphereStyle.CINEMATIC, al, ar)
            if (a0 >= 0) chainAlloc = allocated() - a0
            println("ALLOC39 chain_v039_8s_bytes=$chainAlloc rate=%.1f B/audio_s".format(chainAlloc / 8.0))
        }
        val heapEnd = Runtime.getRuntime().let { it.totalMemory() - it.freeMemory() }
        val memHeader = "measure,value,unit,note"
        val memRows = listOf(
            listOf("jvm_heap_used_start", f(heapStart / 1048576.0, 1), "MB", "JVM desktop heap (not Pixel 6a RSS)"),
            listOf("jvm_heap_used_end", f(heapEnd / 1048576.0, 1), "MB", "after CPU + ablation + micro benches"),
            listOf("jvm_heap_delta", f((heapEnd - heapStart) / 1048576.0, 1), "MB", "includes test data; no leak inference"),
            listOf("stage_audio_alloc_8s", stageAlloc.toString(), "bytes", "V039 stage direct 8s render; HotSpot getThreadAllocatedBytes"),
            listOf("stage_audio_alloc_per_s", f(stageAlloc / 8.0, 3), "bytes/s", "audio path allocation (0 expected)"),
            listOf("chain_v039_alloc_8s", chainAlloc.toString(), "bytes", "V036Chain V039 8s render including control thread"),
            listOf("chain_v039_alloc_per_s", f(chainAlloc / 8.0, 1), "bytes/s", "full chain incl. director/analyzer allocations"),
        ).joinToString("\n") { it.joinToString(",") }
        File(outDir, "memory_v039.csv").writeText(memHeader + "\n" + memRows + "\n")

        // ---- assertions (same-JVM, same-fixture comparison only)
        // The test is valid in two JVM modes. Default HotSpot (DontCompileHugeMethods=true) must
        // show the V0.39 fix (>=1.4x faster than V0.38). With JAVA_TOOL_OPTIONS=
        // "-XX:-DontCompileHugeMethods" the 8000-bytecode JIT threshold is removed: the V0.38
        // stage is compiled too, so the gap must DISAPPEAR (ratio ~1.0). Both are asserted.
        val hugeFlag = try {
            val bean = Class.forName("java.lang.management.ManagementFactory").getMethod("getRuntimeMXBean").invoke(null)!!
            val iface = Class.forName("java.lang.management.RuntimeMXBean")
            @Suppress("UNCHECKED_CAST")
            val args = iface.getMethod("getInputArguments").invoke(bean) as List<Any?>
            args.any { it.toString().contains("DontCompileHugeMethods") }
        } catch (t: Throwable) { false }
        println("CPU39_JIT_MODE DontCompileHugeMethods=${!hugeFlag} (flag -XX:-DontCompileHugeMethods=${hugeFlag})")
        for (style in AtmosphereStyle.entries) {
            val v37 = summaryMap["v037/${style.name}"]!!
            val v38 = summaryMap["v038/${style.name}"]!!
            val v39 = summaryMap["v039/${style.name}"]!!
            val medRatio = v38["wall_ms_median"]!! / v39["wall_ms_median"]!!
            val p90Ratio = v38["wall_ms_p90"]!! / v39["wall_ms_p90"]!!
            println("CPU39_RATIO $style v38/v39 median=%.2fx p90=%.2fx | v39/v37 median=%.2fx | v39 rt median=%.1fx worst=%.1fx".format(
                medRatio, p90Ratio, v39["wall_ms_median"]!! / v37["wall_ms_median"]!!,
                v39["realtime_median"]!!, v39["realtime_worst"]!!))
            if (!hugeFlag) {
                assertTrue("$style V0.39 médiane ≥ 1.4× plus rapide que V0.38 (%.2fx)".format(medRatio), medRatio >= 1.4)
                assertTrue("$style V0.39 p90 ≥ 1.4× plus rapide que V0.38 (%.2fx)".format(p90Ratio), p90Ratio >= 1.4)
                assertTrue("$style V0.39 médiane pas plus de 15%% plus lente que V0.37 (ratio %.2f)".format(v39["wall_ms_median"]!! / v37["wall_ms_median"]!!),
                    v39["wall_ms_median"]!! <= v37["wall_ms_median"]!! * 1.15)
            } else {
                // Flag mode: the V0.38 huge method is compiled, the gap must vanish.
                assertTrue("$style flag -DontCompileHugeMethods: écart V0.38/V0.39 disparu (ratio %.2fx ≤ 1.35)".format(medRatio), medRatio in 0.75..1.35)
                assertTrue("$style flag: V0.39 médiane ≤ 1.20× V0.37 (ratio %.2f)".format(v39["wall_ms_median"]!! / v37["wall_ms_median"]!!),
                    v39["wall_ms_median"]!! <= v37["wall_ms_median"]!! * 1.20)
            }
            assertTrue("$style V0.39 temps réel pire cas ≥ 1.10x (%.2fx)".format(v39["realtime_worst"]!!), v39["realtime_worst"]!! >= 1.10)
        }
        // Aggregated all-style medians (computed from per-style passes? summary medians of medians not exact; use runs).
        run {
            val parsed = passRows.map { it.split(",") }
            fun medOf(v: String): Double = stats(parsed.filter { it[1] == v }.map { it[4].toDouble() }.toDoubleArray())[1]
            val m37 = medOf("v037"); val m38 = medOf("v038"); val m39 = medOf("v039")
            println("CPU39_ALL median_ms v37=%.2f v38=%.2f v39=%.2f | v38/v39=%.2fx | v39/v37=%.2fx".format(m37, m38, m39, m38 / m39, m39 / m37))
            if (!hugeFlag) {
                assertTrue("toutes modes: V0.39 médiane ≥ 1.4× V0.38 (%.2fx)".format(m38 / m39), m38 / m39 >= 1.4)
                assertTrue("toutes modes: V0.39 médiane ≤ 1.15× V0.37", m39 <= m37 * 1.15)
            } else {
                assertTrue("flag: toutes modes écart V0.38/V0.39 disparu (%.2fx ≤ 1.35)".format(m38 / m39), m38 / m39 in 0.75..1.35)
                assertTrue("flag: toutes modes V0.39 médiane ≤ 1.20× V0.37", m39 <= m37 * 1.20)
            }
        }
        if (stageAlloc >= 0) assertTrue("aucune allocation sur le chemin audio du stage (≤ 1024 octets pour 8 s : %d)".format(stageAlloc), stageAlloc <= 1024)
        assertTrue("mémoire heap delta bornée (%.1f MB)".format((heapEnd - heapStart) / 1048576.0), abs((heapEnd - heapStart) / 1048576.0) < 512.0)
    }

    private fun abs(x: Double): Double = kotlin.math.abs(x)
}
