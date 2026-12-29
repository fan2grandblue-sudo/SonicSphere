package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.engine.EngineCore
import com.sonicsphere.core.engine.EngineParams
import com.sonicsphere.core.smart.AnalysisMetrics
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * v0.25 — bench of the music-spatial identities (JVM, off-line, 48 kHz):
 *  A. 28 s scripted musical timeline driven through the real control chain (SmartSpatialSystemV025:
 *     v0.23 event detector + v0.24 profile analyzer + v0.25 director) for the 3 identities:
 *     movements, focus trajectories, continuity, voice protection, balance -> CSV;
 *  B. off-line performance of MusicSpatialStageV025 inside EngineCore at 48 kHz: wall and CPU time
 *     per 256-sample block, percentiles, allocations per block, heap; latency (0 sample look-ahead);
 *  C. static movement/focus checks: trajectory shapes of the 4 DREAMSCAPE movements, mono
 *     compatibility (correlation / side share), balance of the focus path.
 *
 * Honest limits: JVM on a shared cloud VM, NOT a Pixel 6a, NOT Android 16, NOT real-time audio,
 * no human listening. Numbers are indicative only (docs/PERFORMANCE_V025.md).
 */
class V025BenchQcTest {
    private val sr = 48000
    private val block = 256
    private val docsDir = File(repoRoot(), "docs/measurements/v025")

    private fun repoRoot(): File {
        var d: File? = File("").absoluteFile
        while (d != null) {
            if (File(d, "app/src/main/java").exists() && File(d, "docs").exists()) return d
            d = d.parentFile
        }
        return File("../").absoluteFile
    }

    private fun f(v: Double, d: Int = 2): String = String.format(Locale.US, "%.${d}f", v)
    private fun esc(s: String): String = if (s.contains(',') || s.contains('"') || s.contains('\n')) "\"" + s.replace("\"", "\"\"") + "\"" else s

    private fun metrics(
        rmsDb: Float, sub: Float, low: Float, mid: Float, high: Float, air: Float, presence: Float, perc: Float, onset: Float,
        flat: Float, voice: Float, sideMid: Float, flux: Float, dyn: Float = 8f, transient: Boolean = false,
    ): AnalysisMetrics = AnalysisMetrics().apply {
        this.valid = true; this.rmsDb = rmsDb; this.subBassRatio = sub; this.lowRatio = low; this.midRatio = mid; this.highRatio = high
        this.airRatio = air; this.presenceRatio = presence; this.percussiveness = perc; this.onsetRateHz = onset; this.spectralFlatness = flat
        this.voiceScore = voice; this.sideMidRatio = sideMid; this.spectralFlux = flux; this.dynamicSpreadDb = dyn; this.dynamicRangeDb = dyn
        this.peak = 0.6f
    }

    // ================================================================== A. scripted timeline

    private class Row(
        val style: String, val tSec: Double, val section: String, val moment: String, val momentConf: Float,
        val movement: String, val focusElement: String, val focusLevel: Int, val focusConf: Float,
        val width: Float, val depth: Float, val focusX: Float, val focusBand: Boolean, val spherical: Float,
        val reverb: Float, val bassDb: Float, val bassHeavy: Boolean, val protectVoice: Boolean, val veto: Boolean, val neutral: Boolean,
    )

    @Test
    fun benchMovementsAndFocusTrajectoriesAt48k() {
        docsDir.mkdirs()
        // 8 phases x 3.5 s = 28 s, control rate 20 Hz (50 ms).
        val phaseTicks = 70
        val tickMs = 50L
        val phases = listOf("INTRO", "VERSE", "BUILD", "CHORUS", "BREAK", "CHORUS", "VERSE_VOICE", "CALM")
        fun metricsAt(phase: Int, u: Float): Pair<AnalysisMetrics, String> = when (phases[phase]) {
            "INTRO" -> Pair(metrics(-27f, 0.03f, 0.16f, 0.42f, 0.08f, 0.01f, 0.08f, 0.18f, 0.5f, 0.10f, 0.03f, 0.7f, 0.02f, 9f), "INTRO")
            "VERSE" -> Pair(metrics(-21f, 0.05f, 0.20f, 0.50f, 0.10f, 0.015f, 0.12f, 0.30f, 0.9f, 0.15f, 0.04f, 0.6f, 0.03f), "VERSE")
            "BUILD" -> Pair(metrics(
                -21f + 9f * u, 0.05f + 0.06f * u, 0.20f + 0.05f * u, 0.50f, 0.10f + 0.04f * u, 0.015f + 0.01f * u,
                0.12f + 0.04f * u, 0.30f + 0.28f * u, 0.9f + 1.3f * u, 0.15f, 0.04f, 0.6f, 0.04f + 0.10f * u,
            ), "BUILD")
            "CHORUS" -> Pair(metrics(-12f, 0.12f, 0.26f, 0.50f, 0.15f, 0.03f, 0.16f, 0.55f, 1.8f, 0.18f, 0.04f, 0.7f, 0.06f, 7f), "CHORUS")
            "BREAK" -> Pair(metrics(-26f, 0.03f, 0.12f, 0.40f, 0.05f, 0.008f, 0.06f, 0.10f, 0.4f, 0.07f, 0.03f, 0.8f, 0.02f, 5f), "BREAK")
            "VERSE_VOICE" -> Pair(metrics(-16f, 0.06f, 0.20f, 0.46f, 0.10f, 0.015f, 0.18f, 0.32f, 0.9f, 0.20f, 0.82f, 0.5f, 0.04f, 8f), "VERSE")
            else -> Pair(metrics(-32f, 0.02f, 0.14f, 0.40f, 0.04f, 0.005f, 0.04f, 0.10f, 0.25f, 0.06f, 0.03f, 0.9f, 0.02f, 4.5f), "VERSE")
        }

        val allRows = ArrayList<Row>()
        val sectionsSummary = ArrayList<List<String>>()
        for (style in AtmosphereStyle.entries) {
            val sys = SmartSpatialSystemV025(sr)
            var t = 1_000_000L
            val rows = ArrayList<Row>()
            for (p in 0 until phases.size) {
                val n = 3.5 * 1000.0 / tickMs
                for (i in 0 until n.toInt()) {
                    val u = i / (n - 1).toFloat()
                    val (m, section) = metricsAt(p, u)
                    t += tickMs
                    val voiceAnchor = phases[p] == "VERSE_VOICE" && i > 10
                    val d = sys.update(m, voiceAnchor, section, 0.8f, style, true, null, t)
                    rows += Row(
                        style.name, (t - 1_000_000L) / 1000.0, section, d.moment, d.momentConfidence, d.movement,
                        d.focusElement.label, d.focusLevel, d.focusConfidence, d.width, d.depth, d.focusX, d.focusBand,
                        d.spherical, d.reverb, d.bassGainDb, d.bassHeavy, d.protectVoice, d.guardianVeto, d.neutral,
                    )
                }
            }
            allRows += rows
            // ---- per-style trajectory metrics
            fun idx(phase: Int) = (phase * phaseTicks).coerceAtMost(rows.size - 1)
            val startChorus = idx(3); val endChorus = idx(4) - 1
            val startBuild = idx(2); val endBuild = idx(3) - 1
            val startVoice = idx(6); val endVoice = (idx(7) - 1).coerceAtMost(rows.size - 1)
            val voiceRows = rows.subList(startVoice + 20, min(endVoice, startVoice + phaseTicks - 1))
            var path = 0.0; var maxFx = 0.0; var signChanges = 0; var prevFx = 0f; var sumFxChorus = 0.0; var nChorus = 0
            var maxAbsDw = 0f; var maxAbsDd = 0f; var maxAbsDf = 0f; var maxSide = 0f; var anyNaN = false
            for (i in rows.indices) {
                val r = rows[i]
                if (!(r.width.isFinite() && r.depth.isFinite() && r.focusX.isFinite() && r.spherical.isFinite() && r.reverb.isFinite() && r.bassDb.isFinite())) anyNaN = true
                if (abs(r.focusX).toDouble() > maxFx) maxFx = abs(r.focusX).toDouble()
                if (abs(r.focusX) > 0.01f) {
                    path += abs(r.focusX - prevFx).toDouble()
                    if (prevFx != 0f && (r.focusX > 0f) != (prevFx > 0f)) signChanges++
                }
                prevFx = r.focusX
                if (i in startChorus..endChorus) { sumFxChorus += r.focusX; nChorus++ }
                if (i > 0) {
                    // Voice protection, neutral fallback and guardian veto apply at once by design; continuity is
                    // checked on normal musical transitions.
                    val p = rows[i - 1]
                    if (!r.protectVoice && !p.protectVoice && !r.neutral && !p.neutral && !r.veto && !p.veto) {
                        maxAbsDw = max(maxAbsDw, abs(r.width - p.width)); maxAbsDd = max(maxAbsDd, abs(r.depth - p.depth))
                        maxAbsDf = max(maxAbsDf, abs(r.focusX - p.focusX))
                    }
                }
            }
            assertFalse("$style: no NaN / infinite parameter in the timeline", anyNaN)
            val moves = rows.map { it.movement }.distinct().filter { it.isNotBlank() && !it.startsWith("Aucun mouvement") }
            val moments = rows.map { it.moment }.distinct()
            val bandTicks = rows.count { it.focusBand }
            val voiceOk = voiceRows.all { it.protectVoice }
            val voiceBounds = voiceRows.all { abs(it.width) <= 0.38f && it.depth <= 0.26f && it.spherical <= 0.28f && it.reverb <= 0.06f && (it.focusX == 0f || abs(it.focusX) <= 0.2201f) && !it.focusBand }
            val chorusRows = rows.subList(startChorus, endChorus + 1)
            val buildRows = rows.subList(startBuild, endBuild + 1)
            val calmRows = rows.takeLast(phaseTicks)
            sectionsSummary += listOf(
                style.name, rows.size.toString(), moments.size.toString(), esc(moments.joinToString(" ; ")),
                moves.size.toString(), esc(moves.joinToString(" ; ")), bandTicks.toString(),
                f(path, 3), f(maxFx.toDouble(), 3), signChanges.toString(),
                f(sumFxChorus / nChorus.coerceAtLeast(1), 3),
                f(chorusRows.map { it.width }.average(), 3), f(chorusRows.maxOf { it.width }.toDouble(), 3),
                f(chorusRows.map { it.depth }.average(), 3), f(chorusRows.maxOf { it.depth }.toDouble(), 3),
                f(chorusRows.maxOf { it.spherical }.toDouble(), 3), f(buildRows.maxOf { it.width }.toDouble(), 3),
                f(calmRows.last().width.toDouble(), 3), f(calmRows.last().depth.toDouble(), 3), f(calmRows.last().focusX.toDouble(), 3),
                voiceRows.count { it.protectVoice }.toString(), voiceRows.size.toString(), voiceOk.toString(), voiceBounds.toString(),
                f(maxAbsDw.toDouble(), 4), f(maxAbsDd.toDouble(), 4), f(maxAbsDf.toDouble(), 4),
                rows.count { it.neutral }.toString(),
            )
            // ---- assertions
            assertTrue("$style: explores several musical moments (${moments.size}: $moments)", moments.size >= 4)
            if (style == AtmosphereStyle.DIRECTOR) {
                assertTrue("DIRECTOR: focus never moves (path $path, max $maxFx)", path == 0.0 && maxFx == 0.0 && signChanges == 0)
                assertTrue("DIRECTOR: restrained labels: $moves", moves.all { !it.contains("Spherical") && !it.contains("Rotation") && !it.contains("Perspective") && !it.contains("Impact") })
                assertTrue("DIRECTOR: width stays <= 0.16 (${chorusRows.maxOf { it.width }})", rows.all { abs(it.width) <= 0.1601f })
                assertTrue("DIRECTOR: depth stays <= 0.10", rows.all { it.depth <= 0.1001f })
                assertTrue("DIRECTOR: chorus gets a subtle width (+0.14) when the mix is not wide (${chorusRows.maxOf { it.width }})", chorusRows.maxOf { it.width } >= 0.10f && chorusRows.maxOf { it.width } <= 0.1601f)
            }
            if (style == AtmosphereStyle.CINEMATIC) {
                assertTrue("CINEMATIC: chorus opens the stage (width ${chorusRows.maxOf { it.width }}, depth ${chorusRows.maxOf { it.depth }}, spherical ${chorusRows.maxOf { it.spherical }})",
                    chorusRows.maxOf { it.width } >= 0.5f && chorusRows.maxOf { it.depth } >= 0.30f && chorusRows.maxOf { it.spherical } >= 0.5f)
                assertTrue("CINEMATIC: at least 3 distinct movements in the timeline: $moves", moves.size >= 3)
                assertTrue("CINEMATIC: focus stays <= 0.22 and never band-focused", maxFx <= 0.2201f && bandTicks == 0)
                assertTrue("CINEMATIC: build expands towards the drop (max width in build ${buildRows.maxOf { it.width }})", buildRows.maxOf { it.width } >= 0.35f)
                assertTrue("CINEMATIC: break recentres (width ${rows.subList(idx(4) + 30, idx(5) - 1).maxOf { it.width }})", rows.subList(idx(4) + 30, idx(5) - 1).maxOf { it.width } <= 0.25f)
            }
            if (style == AtmosphereStyle.DREAMSCAPE) {
                assertTrue("DREAMSCAPE: focus really travels (path ${f(path, 3)}, max ${f(maxFx.toDouble(), 3)}, $signChanges side changes)", path >= 0.5 && maxFx >= 0.20f && signChanges >= 2)
                assertTrue("DREAMSCAPE: at least 4 distinct movements: $moves", moves.size >= 4)
                assertTrue("DREAMSCAPE: focus path is balanced over the chorus (mean ${f(sumFxChorus / nChorus.coerceAtLeast(1), 3)})", abs(sumFxChorus / nChorus.coerceAtLeast(1)) <= 0.20)
                assertTrue("DREAMSCAPE: never exceeds the identity ceilings", rows.all { abs(it.width) <= 0.6001f && it.depth <= 0.5501f && abs(it.focusX) <= 0.6201f })
                assertTrue("DREAMSCAPE: calm phase recentres (width ${calmRows.last().width}, focus ${calmRows.last().focusX})", abs(calmRows.last().width) <= 0.10f && abs(calmRows.last().focusX) <= 0.05f)
                assertTrue("DREAMSCAPE: level 2 band focus is used when the Focus Engine is confident ($bandTicks ticks)", bandTicks > 0)
            }
            assertTrue("$style: voice protection active in the voice phase", voiceOk)
            assertTrue("$style: voice bounds respected (width, depth, spherical, reverb, focus, no band focus)", voiceBounds)
            assertTrue("$style: parameters change smoothly per 50 ms tick (max Δwidth ${f(maxAbsDw.toDouble(), 4)}, Δdepth ${f(maxAbsDd.toDouble(), 4)}, Δfocus ${f(maxAbsDf.toDouble(), 4)})",
                maxAbsDw <= 0.08f && maxAbsDd <= 0.08f && maxAbsDf <= 0.08f)
            val applied = rows.count { !it.neutral && !it.veto }
            assertTrue("$style: applied ticks ($applied / ${rows.size}) and neutral/observation ticks exist (${rows.count { it.neutral }})", applied > rows.size / 2 && rows.any { it.neutral })
        }

        // ---------- CSV: timeline (all rows) + per-style summary
        val sb = StringBuilder()
        sb.append(listOf(
            "style", "time_s", "section", "moment", "moment_confidence", "movement", "focus_element", "focus_level", "focus_confidence",
            "width", "depth", "focus_x", "focus_band", "spherical", "reverb", "bass_db", "bass_heavy", "protect_voice", "guardian_veto", "neutral",
        ).joinToString(",")).append('\n')
        for (r in allRows) {
            sb.append(listOf(
                r.style, f(r.tSec, 2), r.section, r.moment, f(r.momentConf.toDouble(), 2), esc(r.movement), esc(r.focusElement), r.focusLevel.toString(),
                f(r.focusConf.toDouble(), 2), f(r.width.toDouble(), 4), f(r.depth.toDouble(), 4), f(r.focusX.toDouble(), 4), r.focusBand.toString(),
                f(r.spherical.toDouble(), 4), f(r.reverb.toDouble(), 4), f(r.bassDb.toDouble(), 3), r.bassHeavy.toString(), r.protectVoice.toString(),
                r.veto.toString(), r.neutral.toString(),
            ).joinToString(",")).append('\n')
        }
        File(docsDir, "movements_focus_v025.csv").writeText(sb.toString())
        val ss = StringBuilder()
        ss.append(listOf(
            "style", "ticks", "moments_distinct", "moments", "movements_distinct", "movements", "band_focus_ticks",
            "focus_path_length", "focus_max_abs", "focus_sign_changes", "focus_mean_chorus",
            "chorus_width_mean", "chorus_width_max", "chorus_depth_mean", "chorus_depth_max", "chorus_spherical_max", "build_width_max",
            "calm_last_width", "calm_last_depth", "calm_last_focus", "voice_ticks_protected", "voice_ticks", "voice_all_protected", "voice_bounds_ok",
            "max_delta_width_per_tick", "max_delta_depth_per_tick", "max_delta_focus_per_tick", "neutral_ticks",
        ).joinToString(",")).append('\n')
        for (r in sectionsSummary) ss.append(r.joinToString(",")).append('\n')
        File(docsDir, "movements_focus_summary_v025.csv").writeText(ss.toString())
        println("V025_BENCH timeline rows=${allRows.size} styles=${AtmosphereStyle.entries.size}")
    }

    // ================================================================== B. performance

    private fun directive(style: AtmosphereStyle, width: Float, depth: Float, focusX: Float, focusBand: Boolean, spherical: Float, bassDb: Float, reverb: Float, mask: Int = SpatialDirectiveV025.COMPONENT_ALL) =
        SpatialDirectiveV025(
            style = style, active = true, width = width, depth = depth, focusX = focusX, focusBand = focusBand, spherical = spherical,
            bassGainDb = bassDb, reverb = reverb, components = mask,
        )

    @Test
    fun benchPerformanceLatencyAndMemoryAt48k() {
        docsDir.mkdirs()
        val perfRows = ArrayList<List<String>>()
        val mxBean = Class.forName("java.lang.management.ManagementFactory").getMethod("getThreadMXBean").invoke(null)
        val tid = Thread.currentThread().id
        val allocM = Class.forName("com.sun.management.ThreadMXBean").getMethod("getThreadAllocatedBytes", Long::class.javaPrimitiveType)
        val cpuM = Class.forName("com.sun.management.ThreadMXBean").getMethod("getCurrentThreadCpuTime")
        val secs = 10.0
        val total = (secs * sr).toInt()
        val srcL = FloatArray(total) { i ->
            val t = i.toDouble() / sr
            (0.20 * sin(2 * PI * 110 * t) + 0.12 * sin(2 * PI * 220 * t) + 0.10 * sin(2 * PI * 55 * t) * (0.6 + 0.4 * sin(2 * PI * 2.0 * t)) + 0.06 * sin(2 * PI * 440 * t) + 0.04 * sin(2 * PI * 2400 * t) + 0.03 * sin(2 * PI * 9000 * t)).toFloat()
        }
        val srcR = FloatArray(total) { i ->
            val t = i.toDouble() / sr
            (0.20 * sin(2 * PI * 110 * t + 0.3) + 0.12 * sin(2 * PI * 226 * t) + 0.10 * sin(2 * PI * 55 * t) * (0.6 + 0.4 * sin(2 * PI * 2.0 * t)) + 0.05 * sin(2 * PI * 333 * t) + 0.04 * sin(2 * PI * 3600 * t) + 0.03 * sin(2 * PI * 7000 * t)).toFloat()
        }
        val ctx = "JVM hors ligne (VM cloud partagée), 48 kHz, bloc 256 échantillons (5,33 ms) — PAS une mesure Pixel 6a / Android 16"

        fun run(name: String, d: SpatialDirectiveV025?, gain: Float = 1f, context: String) {
            val engine = EngineCore(sr)
            engine.setParams(EngineParams(layers = emptyList(), bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
            if (d != null) engine.setMusicSpatial(d)
            val iL = FloatArray(block); val iR = FloatArray(block); val oL = FloatArray(block); val oR = FloatArray(block)
            fun fill(pos: Int) {
                for (k in 0 until block) { iL[k] = srcL[pos + k] * gain; iR[k] = srcR[pos + k] * gain }
            }
            for (b in 0 until 400) { fill((b * block) % (total - block)); engine.render(iL, iR, oL, oR, block) }
            val blocks = total / block
            val wall = DoubleArray(blocks)
            val a0 = allocM.invoke(mxBean, tid) as Long
            val c0 = cpuM.invoke(mxBean) as Long
            for (b in 0 until blocks) {
                fill((b * block) % (total - block))
                val n0 = System.nanoTime()
                engine.render(iL, iR, oL, oR, block)
                wall[b] = (System.nanoTime() - n0) / 1000.0
            }
            val avgC = ((cpuM.invoke(mxBean) as Long) - c0) / 1000.0 / blocks
            val allocSum = (allocM.invoke(mxBean, tid) as Long) - a0
            wall.sort()
            fun pct(a: DoubleArray, p: Double): Double = a[(p * (a.size - 1)).toInt()]
            val avgW = wall.average(); val p95 = pct(wall, 0.95); val p99 = pct(wall, 0.99)
            val budget = 1e6 * block / sr
            val allocPerBlock = allocSum.toDouble() / blocks
            perfRows += listOf(name, "wall_avg_us_per_block", f(avgW, 2), "us", context)
            perfRows += listOf(name, "wall_p95_us_per_block", f(p95, 2), "us", context)
            perfRows += listOf(name, "wall_p99_us_per_block", f(p99, 2), "us", context)
            perfRows += listOf(name, "wall_max_us_per_block", f(wall.last(), 2), "us", context)
            perfRows += listOf(name, "cpu_avg_per_block_us", f(avgC, 2), "us", "$context — temps CPU agrégé de la boucle mesurée (hors préemption de la VM)")
            perfRows += listOf(name, "alloc_bytes_per_block", f(allocPerBlock, 1), "bytes", context)
            perfRows += listOf(name, "block_budget_us", f(budget, 1), "us", context)
            perfRows += listOf(name, "blocks_measured", blocks.toString(), "blocks", context)
            println("V025_PERF $name wallAvg=${f(avgW, 1)}us p95=${f(p95, 1)} p99=${f(p99, 1)} max=${f(wall.last(), 1)} cpuAvg=${f(avgC, 1)} budget=${f(budget, 1)} alloc=${f(allocPerBlock, 1)}B/block blocks=${engine.musicSpatialBlocks()}")
            assertTrue("$name: CPU render avg ${f(avgC, 1)} us < 30 % of the 5.33 ms block budget", avgC < budget * 0.30)
            assertTrue("$name: wall-clock avg ${f(avgW, 1)} us below the block budget (p95/p99/max kept in the CSV)", avgW < budget)
            assertTrue("$name: audio path allocates < 1024 B/block (${f(allocPerBlock, 1)} B)", allocPerBlock < 1024.0)
            if (d != null) assertTrue("$name: stage really processed blocks (${engine.musicSpatialBlocks()} > 0)", engine.musicSpatialBlocks() > 0)
        }

        run("engine_render_stage_off_48k", null, 1f, ctx)
        run("engine_render_v025_director_48k", directive(AtmosphereStyle.DIRECTOR, 0.14f, 0.10f, 0f, false, 0.06f, 0.4f, 0.03f), 1f, "$ctx — DIRECTOR (largeur +0,14, profondeur 0,10, sphérique 0,06, réverb 0,03, basses +0,4 dB)")
        run("engine_render_v025_cinematic_chorus_48k", directive(AtmosphereStyle.CINEMATIC, 0.55f, 0.40f, 0f, false, 0.55f, 1.0f, 0.10f), 1f, "$ctx — CINEMATIC refrain (largeur 0,55, profondeur 0,40, sphérique 0,55, basses +1,0 dB, réverb 0,10)")
        run("engine_render_v025_cinematic_drop_48k", directive(AtmosphereStyle.CINEMATIC, 0.80f, 0.60f, 0.22f, false, 0.80f, 1.0f, 0.14f), 1f, "$ctx — CINEMATIC drop (largeur 0,80, profondeur 0,60, focus 0,22, sphérique 0,80, réverb 0,14)")
        run("engine_render_v025_dreamscape_spherical_48k", directive(AtmosphereStyle.DREAMSCAPE, 0.45f, 0.50f, 0.60f, false, 0.70f, 0.75f, 0.13f), 1f, "$ctx — DREAMSCAPE Spherical Focus (largeur 0,45, profondeur 0,50, focus 0,60, sphérique 0,70, basses +0,75 dB, réverb 0,13)")
        run("engine_render_v025_dreamscape_band_focus_48k", directive(AtmosphereStyle.DREAMSCAPE, 0.30f, 0.30f, 0.55f, true, 0.30f, 0.60f, 0.08f), 1f, "$ctx — DREAMSCAPE Instrument Journey (focus bande > 2,5 kHz, niveau 2)")
        run("engine_render_v025_global_only_48k", directive(AtmosphereStyle.CINEMATIC, 0.55f, 0.40f, 0f, false, 0.55f, 0f, 0.10f, SpatialDirectiveV025.COMPONENT_GLOBAL), 1f, "$ctx — composante spatialisation globale seule (A/B)")
        run("engine_render_v025_focus_only_48k", directive(AtmosphereStyle.DREAMSCAPE, 0f, 0f, 0.55f, false, 0f, 0f, 0f, SpatialDirectiveV025.COMPONENT_FOCUS), 1f, "$ctx — composante focus seule (A/B)")
        run("engine_render_v025_bass_only_48k", directive(AtmosphereStyle.CINEMATIC, 0f, 0f, 0f, false, 0f, 1.0f, 0f, SpatialDirectiveV025.COMPONENT_BASS), 1f, "$ctx — composante basses seules (A/B)")
        run("engine_render_v025_hot_input_guard_48k", directive(AtmosphereStyle.CINEMATIC, 0.70f, 0.50f, 0.20f, false, 0.70f, 1.0f, 0.12f), 2.2f, "$ctx — entrée chaude (×2,2, crête > 1 FS) : trim de crête + garde")

        // ---------- control-thread cost: guardian evaluation + telemetry snapshot + director tick at 20 Hz
        run {
            val engine = EngineCore(sr)
            engine.setParams(EngineParams(layers = emptyList(), bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
            engine.setMusicSpatial(directive(AtmosphereStyle.DREAMSCAPE, 0.45f, 0.5f, 0.6f, false, 0.7f, 0.75f, 0.13f))
            val iL = FloatArray(block); val iR = FloatArray(block); val oL = FloatArray(block); val oR = FloatArray(block)
            for (b in 0 until 200) { System.arraycopy(srcL, (b * block) % (total - block), iL, 0, block); System.arraycopy(srcR, (b * block) % (total - block), iR, 0, block); engine.render(iL, iR, oL, oR, block) }
            val g = AudioQualityGuardianV025(sr)
            var t = 1_000L
            for (k in 0 until 200) { t += 50; g.evaluate(engine.musicSpatialTelemetry(), t) }
            val ticks = 800
            val t0 = System.nanoTime(); val c0 = cpuM.invoke(mxBean) as Long; val a0 = allocM.invoke(mxBean, tid) as Long
            for (k in 0 until ticks) {
                t += 50
                val tel = engine.musicSpatialTelemetry()
                g.evaluate(tel, t)
            }
            val wallUs = (System.nanoTime() - t0) / 1000.0 / ticks
            val cpuUs = ((cpuM.invoke(mxBean) as Long) - c0) / 1000.0 / ticks
            val alloc = ((allocM.invoke(mxBean, tid) as Long) - a0).toDouble() / ticks
            perfRows += listOf("control_thread_20hz", "guardian_and_telemetry_wall_us_per_tick", f(wallUs, 2), "us", "$ctx — évaluation Audio Quality Guardian + instantané de télémétrie (hors directeur)")
            perfRows += listOf("control_thread_20hz", "guardian_and_telemetry_cpu_us_per_tick", f(cpuUs, 2), "us", ctx)
            perfRows += listOf("control_thread_20hz", "guardian_and_telemetry_alloc_bytes_per_tick", f(alloc, 1), "bytes", "$ctx — instantané 256 échantillons × 2 canaux + rapport alloué (thread de contrôle, pas le thread audio)")
            println("V025_PERF control_guardian wall=${f(wallUs, 2)}us cpu=${f(cpuUs, 2)}us alloc=${f(alloc, 1)}B/tick")
            assertTrue("control thread: guardian + telemetry snapshot < 2 ms per tick (${f(wallUs, 2)} us)", wallUs < 2000.0)
            perfRows += listOf("control_thread_20hz", "control_period_us", "50000.0", "us", ctx)
        }

        // ---------- latency: the stage adds no look-ahead on the direct path (0 sample)
        run {
            val n = 96 * block // 24576 samples (0.512 s), multiple of the block size
            val impL = FloatArray(n); val impR = FloatArray(n); val pos = 4800
            impL[pos] = 0.5f; impR[pos] = 0.5f
            for (i in pos until pos + 24) { val k = i - pos; impL[i] += (0.25 * sin(2 * PI * 1000.0 * k / sr)).toFloat(); impR[i] += (0.25 * sin(2 * PI * 1000.0 * k / sr)).toFloat() }
            val st = MusicSpatialStageV025(sr)
            val sl = FloatArray(block); val sr2 = FloatArray(block)
            val outL = FloatArray(n); val outR = FloatArray(n)
            var p = 0
            while (p < n) { System.arraycopy(impL, p, sl, 0, block); System.arraycopy(impR, p, sr2, 0, block); st.process(sl, sr2, block, directive(AtmosphereStyle.CINEMATIC, 0.5f, 0.30f, 0f, false, 0.4f, 0.5f, 0.08f)); System.arraycopy(sl, 0, outL, p, block); System.arraycopy(sr2, 0, outR, p, block); p += block }
            var inPk = -1; var inMax = 0f; var outPk = -1; var outMax = 0f
            for (i in 0 until n) { if (abs(impL[i]) > inMax) { inMax = abs(impL[i]); inPk = i }; if (abs(outL[i]) > outMax) { outMax = abs(outL[i]); outPk = i } }
            val latencySamples = outPk - inPk
            perfRows += listOf("stage_latency", "direct_path_latency_samples", latencySamples.toString(), "samples", "$ctx — pic du burst (impulsion + 1 kHz) : sortie vs entrée, aucun retard ajouté")
            perfRows += listOf("stage_latency", "direct_path_latency_ms", f(latencySamples * 1000.0 / sr, 3), "ms", ctx)
            println("V025_PERF latency direct path: peak in=$inPk out=$outPk -> $latencySamples samples")
            // The peak may move by a couple of samples because of the band gains/early reflections summing with the burst.
            assertTrue("stage adds no block/look-ahead latency (|Δpic| = ${abs(latencySamples)} samples <= 3)", abs(latencySamples) <= 3)
            assertTrue("burst still audible (${f(20 * log10(outMax.toDouble()), 1)} dBFS)", outMax > 0.1f)
        }

        val rt = Runtime.getRuntime()
        perfRows += listOf("jvm_heap", "heap_used_mb", f((rt.totalMemory() - rt.freeMemory()) / 1048576.0, 1), "MB", ctx)
        perfRows += listOf("jvm_heap", "heap_max_mb", f(rt.maxMemory() / 1048576.0, 1), "MB", ctx)
        perfRows += listOf("jvm_heap", "stage_state_kb", f((MusicSpatialStageV025(sr).let { 256 * 2 * 4 + 2048 * 4 + 3 * 2048 * 4 + 2 * 2048 * 4 } / 1024.0), 1), "KB", "$ctx — buffers préalloués du stage (sortie, envois, réflexions, snapshot) : ordre de grandeur")

        val sb = StringBuilder()
        sb.append(listOf("benchmark", "metric", "value", "unit", "context").joinToString(",")).append('\n')
        for (r in perfRows) sb.append(listOf(r[0], r[1], r[2], r[3], esc(r[4])).joinToString(",")).append('\n')
        File(docsDir, "performance_v025.csv").writeText(sb.toString())
        println("V025_PERF wrote ${perfRows.size} rows")
    }
}
