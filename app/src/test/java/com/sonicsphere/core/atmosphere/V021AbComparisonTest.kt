package com.sonicsphere.core.atmosphere

import com.sonicsphere.core.engine.EngineCore
import com.sonicsphere.core.engine.EngineParams
import com.sonicsphere.core.smart.SmartEngine
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.File
import java.io.FileInputStream
import java.util.Locale
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * v0.21 — reproducible A/B bench on EIGHT REAL royalty-free musical excerpts (WAV files in
 * `src/test/resources/v021/audio`, licences and SHA-256 in `v021/manifest.json`):
 * calm piano, melancholic nocturne, epic orchestra, dynamic orchestra, choir with voices,
 * dense electronic, wide stereo electronic, strong stereo separation with decay.
 *
 * For each excerpt: SOURCE vs DIRECTOR vs CINEMATIC vs DREAMSCAPE through the real SmartEngine
 * (analysis + direction) and the real EngineCore (DSP + atmosphere bus + limiter). Measurements
 * are written to `build/reports/v021_ab/ab_measurements.csv` (+ `ab_summary.csv`).
 *
 * Honest limits: these are JVM measurements on a desktop/CI JVM, NOT on a Pixel 6a; no human
 * listening is performed here. Commercial tracks cited in the mission are NOT included.
 */
class V021AbComparisonTest {
    private val sr = 24000
    private val block = 256
    private val tickBlocks = 24 // 24 × 256 = 6144 samples = 256 ms at 24 kHz
    private val blockSec = block.toDouble() / sr

    // ------------------------------------------------------------------ WAV loading

    private class Excerpt(
        val name: String,
        val profile: String,
        val title: String,
        val author: String,
        val license: String,
        val sourceUrl: String,
        val l: FloatArray,
        val r: FloatArray,
    )

    private fun readWav24kStereo(file: File): Pair<FloatArray, FloatArray> {
        DataInputStream(BufferedInputStream(FileInputStream(file))).use { inp ->
            val header = ByteArray(12); inp.readFully(header)
            require(String(header, 0, 4) == "RIFF" && String(header, 8, 4) == "WAVE") { "not a RIFF/WAVE file: ${file.name}" }
            var channels = 2; var sampleRate = 0; var bits = 16
            var data: ByteArray? = null
            while (true) {
                val id = ByteArray(4)
                val read = inp.read(id)
                if (read < 4) break
                val size = Integer.reverseBytes(inp.readInt())
                val chunkId = String(id, 0, 4)
                if (chunkId == "fmt ") {
                    val fmt = ByteArray(size); inp.readFully(fmt)
                    val le = java.nio.ByteBuffer.wrap(fmt).order(java.nio.ByteOrder.LITTLE_ENDIAN)
                    val audioFormat = le.short.toInt() and 0xFFFF
                    require(audioFormat == 1) { "not PCM in ${file.name}" }
                    channels = le.short.toInt() and 0xFFFF
                    sampleRate = le.int
                    le.short; le.int
                    bits = le.short.toInt() and 0xFFFF
                } else if (chunkId == "data") {
                    data = ByteArray(size); inp.readFully(data); break
                } else {
                    var toSkip = size.toLong()
                    while (toSkip > 0) { val s = inp.skip(toSkip); if (s <= 0) break; toSkip -= s }
                }
            }
            require(channels == 2 && bits == 16 && sampleRate == sr) { "unexpected WAV format ${file.name}: ch=$channels bits=$bits sr=$sampleRate" }
            val raw = data ?: error("no data chunk in ${file.name}")
            val frames = raw.size / 4
            val l = FloatArray(frames); val r = FloatArray(frames)
            for (i in 0 until frames) {
                val li = (raw[4 * i].toInt() and 0xFF) or (raw[4 * i + 1].toInt() shl 8)
                val ri = (raw[4 * i + 2].toInt() and 0xFF) or (raw[4 * i + 3].toInt() shl 8)
                l[i] = li.toShort() / 32768f
                r[i] = ri.toShort() / 32768f
            }
            return Pair(l, r)
        }
    }

    private fun loadExcerpts(): List<Excerpt> {
        val manifest = res("v021/manifest.json").readText()
        val arr = JSONObject(manifest).getJSONArray("excerpts")
        val out = ArrayList<Excerpt>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val rel = o.getString("file")
            val name = rel.substringAfterLast('/').removeSuffix(".wav")
            val (l, r) = readWav24kStereo(res(rel))
            out += Excerpt(name, o.getString("profile"), o.getString("title"), o.getString("author"), o.getString("license"), o.getString("source_url"), l, r)
        }
        return out
    }

    private fun res(path: String): File {
        val url = javaClass.classLoader!!.getResource(path) ?: error("missing test resource $path")
        return File(url.toURI())
    }

    // ------------------------------------------------------------------ measures

    private fun db(v: Double): Double = 20.0 * log10(v + 1e-12)

    private fun rms(l: FloatArray, r: FloatArray): Double {
        var s = 0.0
        for (i in l.indices) s += l[i].toDouble() * l[i] + r[i].toDouble() * r[i]
        return sqrt(s / (2.0 * l.size.coerceAtLeast(1)))
    }

    private fun balanceDb(l: FloatArray, r: FloatArray): Double {
        var sl = 0.0; var sr2 = 0.0
        for (i in l.indices) { sl += l[i].toDouble() * l[i]; sr2 += r[i].toDouble() * r[i] }
        return 10.0 * log10((sl + 1e-20) / (sr2 + 1e-20))
    }

    private fun correlation(l: FloatArray, r: FloatArray): Double {
        var sl = 0.0; var sr2 = 0.0; var slr = 0.0
        for (i in l.indices) { sl += l[i].toDouble() * l[i]; sr2 += r[i].toDouble() * r[i]; slr += l[i].toDouble() * r[i] }
        return slr / sqrt(sl * sr2 + 1e-20)
    }

    /** Side/mid RMS ratio in dB (lower = narrower, 0 = very wide, > 0 = side dominant). */
    private fun widthSideMidDb(l: FloatArray, r: FloatArray): Double {
        var mid = 0.0; var side = 0.0
        for (i in l.indices) {
            val m = (l[i] + r[i]) * 0.5; val s = (l[i] - r[i]) * 0.5
            mid += m.toDouble() * m; side += s.toDouble() * s
        }
        return 10.0 * log10((side + 1e-20) / (mid + 1e-20))
    }

    private fun peakOf(l: FloatArray, r: FloatArray): Double {
        var p = 0.0
        for (i in l.indices) { p = maxOf(p, abs(l[i].toDouble()), abs(r[i].toDouble())) }
        return p
    }

    private class StyleRow(
        val excerpt: Excerpt,
        val style: String,
        val srcRmsDb: Double, val srcPeakDb: Double,
        val outPeakDb: Double, val outRmsDb: Double,
        val matchedPeakDb: Double, val matchedRmsDb: Double,
        val balanceDb: Double, val srcBalanceDb: Double,
        val correlation: Double, val widthSideMidDb: Double,
        val limiterMaxGrDb: Double, val limiterActiveBlocks: Long, val busBlocks: Long,
        val busRmsMeanDb: Double, val busPeak: Double, val duckMeanDb: Double,
        val ticks: Int, val appliedTicks: Int, val noOpTicks: Int, val restTicks: Int,
        val eventsSelected: Int, val eventsRendered: Int, val eventKinds: String,
        val spheresSelected: Int, val spheresRendered: Int, val sphereKinds: String,
        val texturesSelectedDistinct: Int, val texturesRenderedDistinct: Int,
        val renderedTextureDurations: String, val repeatRate: Double, val sceneStarts: Int,
        val maxTargetsPerTick: Int, val maxSimultaneousRendered: Int, val maxOverLayerLimitSec: Double,
        val analyzeUsPerBlock: Double, val renderUsPerBlock: Double, val realtimeX: Double,
        val renderAllMs: Double,
    )

    private class SimResult(
        val outL: FloatArray, val outR: FloatArray,
        val limiterMaxGrDb: Double, val limiterActiveBlocks: Long, val busBlocks: Long,
        val busRmsMeanDb: Double, val busPeak: Double, val duckMeanDb: Double,
        val ticks: Int, val appliedTicks: Int, val noOpTicks: Int, val restTicks: Int,
        val eventsSelected: Int, val eventsRendered: Int, val eventKinds: String,
        val spheresSelected: Int, val spheresRendered: Int, val sphereKinds: String,
        val texturesSelectedDistinct: Int, val texturesRenderedDistinct: Int,
        val renderedTextureDurations: String, val repeatRate: Double, val sceneStarts: Int,
        val maxTargetsPerTick: Int, val maxSimultaneousRendered: Int, val maxOverLayerLimitSec: Double,
        val analyzeUsPerBlock: Double, val renderUsPerBlock: Double, val realtimeX: Double,
    )

    private fun simulate(ex: Excerpt, style: AtmosphereStyle): SimResult {
        val smart = SmartEngine(sr)
        smart.updateConfig(smart.config.copy(aiEnabled = false, atmosphereEnabled = true, atmosphereStyle = style))
        val engine = EngineCore(sr)
        engine.setParams(EngineParams(bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
        val totalBlocks = ex.l.size / block
        val outL = FloatArray(totalBlocks * block); val outR = FloatArray(totalBlocks * block)
        val iL = FloatArray(block); val iR = FloatArray(block); val oL = FloatArray(block); val oR = FloatArray(block)
        val levels = FloatArray(AtmosphereLibrary.SIZE)

        var ticks = 0; var appliedTicks = 0; var noOpTicks = 0; var restTicks = 0
        var eventsSelected = 0; var eventsRendered = 0; val eventKinds = LinkedHashSet<String>()
        var spheresSelected = 0; var spheresRendered = 0; val sphereKinds = LinkedHashSet<String>()
        val selectedSet = HashSet<String>()
        val renderedSecs = LinkedHashMap<String, Double>()
        var sceneStarts = 0; var repeatStarts = 0; var lastScene = ""; var lastSceneSet: Set<String> = emptySet()
        var maxTargets = 0; var maxSimul = 0
        var overRun = 0; var maxOverRun = 0
        val layerLimit = style.maxTextures
        var limiterMaxGr = 0.0; var limiterActiveBlocks = 0L; var busBlocks = 0L
        var busRmsSum = 0.0; var busPeak = 0.0; var duckSum = 0.0
        var analyzeNanos = 0L; var renderNanos = 0L
        var lastEventsPlayed = 0L; var lastSpheresPlayed = 0L

        fun tickAndApply(t: Long) {
            val d = smart.tick(t)
            ticks++
            val plan = d.atmospherePlan
            if (plan != null) {
                if (plan.appliedToAudio) appliedTicks++
                if (plan.noOp) noOpTicks++
                if (plan.rest) restTicks++
                levels.fill(0f)
                val ids = ArrayList<String>()
                for (tg in plan.targets) {
                    val idx = AtmosphereLibrary.indexOf(tg.id)
                    if (idx >= 0) { levels[idx] = tg.level; ids += tg.id; selectedSet += tg.id }
                }
                if (plan.appliedToAudio && ids.size > maxTargets) maxTargets = ids.size
                if (plan.appliedToAudio && ids.isNotEmpty()) {
                    val set = ids.toSet()
                    if (set != lastSceneSet || plan.scene != lastScene) {
                        sceneStarts++
                        if (set == lastSceneSet) repeatStarts++
                        lastSceneSet = set
                        lastScene = plan.scene
                    }
                } else if (plan.rest || plan.noOp) {
                    lastScene = ""
                }
                engine.setAtmosphere(plan.appliedToAudio || levels.any { it > 0f }, levels, style.maxBedLevel, style)
                if (plan.appliedToAudio && plan.eventPending && plan.eventKind >= 0) {
                    eventsSelected++
                    eventKinds += AtmosphereEventKind.entries[plan.eventKind].name
                    engine.triggerAtmosphereEvent(plan.eventKind, plan.eventIntensity)
                }
                if (plan.appliedToAudio && plan.spherePending && plan.sphereKind >= 0) {
                    spheresSelected++
                    sphereKinds += SpatialBloomKind.entries[plan.sphereKind].name
                    engine.triggerAtmosphereSphere(plan.sphereKind, plan.sphereIntensity)
                }
            }
        }

        tickAndApply(1_000_000L)
        var t = 1_000_000L
        var processed = 0
        while (processed < totalBlocks) {
            t += 250L
            tickAndApply(t)
            val end = minOf(totalBlocks, processed + tickBlocks)
            while (processed < end) {
                val pos = processed * block
                System.arraycopy(ex.l, pos, iL, 0, block); System.arraycopy(ex.r, pos, iR, 0, block)
                val n0 = System.nanoTime()
                smart.analyze(iL, iR, block)
                analyzeNanos += System.nanoTime() - n0
                val n1 = System.nanoTime()
                engine.render(iL, iR, oL, oR, block)
                renderNanos += System.nanoTime() - n1
                System.arraycopy(oL, 0, outL, pos, block); System.arraycopy(oR, 0, outR, pos, block)
                // Rendered state really produced by the engine (not the selection).
                if (engine.atmosphereMixerEnabled) {
                    val mask = engine.atmosphereRenderedMask()
                    if (mask != 0) {
                        busBlocks++
                        val bits = Integer.bitCount(mask)
                        if (bits > maxSimul) maxSimul = bits
                        if (bits > layerLimit) { overRun++; if (overRun > maxOverRun) maxOverRun = overRun } else overRun = 0
                        for (i in 0 until AtmosphereLibrary.SIZE) {
                            if (mask and (1 shl i) != 0) {
                                val id = AtmosphereLibrary.textures[i].id
                                renderedSecs[id] = (renderedSecs[id] ?: 0.0) + blockSec
                            }
                        }
                    }
                    val tel = engine.telemetry
                    if (tel.limiterGrDb > limiterMaxGr) limiterMaxGr = tel.limiterGrDb.toDouble()
                    if (tel.limiterGrDb > 0.05f) limiterActiveBlocks++
                    if (tel.atmoBedRms > 0f) { busRmsSum += db(tel.atmoBedRms.toDouble()); busPeak = maxOf(busPeak, tel.atmoBedPeak.toDouble()) }
                    duckSum += tel.atmoDuckDb.toDouble()
                }
                if (engine.atmosphereMixerEnabled) {
                    val m2 = engine.atmosphereRenderedMask()
                    if (Integer.bitCount(m2) <= layerLimit) overRun = 0
                }
                val ep = engine.atmosphereEventsPlayed()
                if (ep > lastEventsPlayed) { eventsRendered += (ep - lastEventsPlayed).toInt(); lastEventsPlayed = ep }
                val sp = engine.atmosphereSpheresPlayed()
                if (sp > lastSpheresPlayed) { spheresRendered += (sp - lastSpheresPlayed).toInt(); lastSpheresPlayed = sp }
                processed++
            }
        }
        // Final tick to let the last decision settle in the accounting (no extra audio).
        val totalRenderSec = totalBlocks * blockSec
        val analyzeUs = analyzeNanos / 1000.0 / totalBlocks
        val renderUs = renderNanos / 1000.0 / totalBlocks
        val realtimeX = (blockSec * 1e6) / (analyzeUs + renderUs).coerceAtLeast(1e-6)
        val durations = renderedSecs.entries.sortedByDescending { it.value }.joinToString(";") { "${it.key}=${String.format(Locale.US, "%.2f", it.value)}s" }
        smart.musicAi.close()
        return SimResult(
            outL, outR, limiterMaxGr, limiterActiveBlocks, busBlocks,
            if (busBlocks > 0) busRmsSum / busBlocks else -120.0, busPeak, if (totalBlocks > 0) duckSum / totalBlocks else 0.0,
            ticks, appliedTicks, noOpTicks, restTicks, eventsSelected, eventsRendered, eventKinds.joinToString("+"),
            spheresSelected, spheresRendered, sphereKinds.joinToString("+"), selectedSet.size, renderedSecs.size,
            durations, if (sceneStarts > 1) repeatStarts.toDouble() / (sceneStarts - 1) else 0.0, sceneStarts,
            maxTargets, maxSimul, maxOverRun * blockSec, analyzeUs, renderUs, realtimeX,
        )
    }

    @Test
    fun abBenchOnEightRealExcerptsSourceVsDirectorCinematicDreamscape() {
        val excerpts = loadExcerpts()
        assertEquals("8 real royalty-free excerpts", 8, excerpts.size)
        val rows = ArrayList<StyleRow>()
        val styles = listOf(AtmosphereStyle.DIRECTOR, AtmosphereStyle.CINEMATIC, AtmosphereStyle.DREAMSCAPE)
        for (ex in excerpts) {
            val srcRms = rms(ex.l, ex.r); val srcPeak = peakOf(ex.l, ex.r)
            val srcBal = balanceDb(ex.l, ex.r); val srcCorr = correlation(ex.l, ex.r); val srcWidth = widthSideMidDb(ex.l, ex.r)
            // Sanity of the real material (not synthetic): audible, non-silent, with real stereo content.
            assertTrue("${ex.name}: audible 16-bit source (${db(srcRms)} dBFS, peak $srcPeak)", db(srcRms) > -40.0 && srcPeak in 0.1..1.00001)
            for (style in styles) {
                val sim = simulate(ex, style)
                val size = ex.l.size
                val ol = sim.outL.copyOf(size); val or = sim.outR.copyOf(size)
                assertTrue("${ex.name}/$style finite", ol.all { it.isFinite() } && or.all { it.isFinite() })
                val outPeak = peakOf(ol, or); val outRms = rms(ol, or)
                assertTrue("${ex.name}/${style.displayName} no clipping (peak ${db(outPeak)} dBFS)", outPeak <= 0.985)
                val gain = if (outRms > 1e-9) srcRms / outRms else 1.0
                val matchedPeak = outPeak * gain; val matchedRms = outRms * gain
                val outBal = balanceDb(ol, or); val outCorr = correlation(ol, or); val outWidth = widthSideMidDb(ol, or)
                val outRmsDb = db(outRms); val srcRmsDb = db(srcRms)
                val deltaDb = outRmsDb - srcRmsDb
                // Audio quality invariants (honest, threshold-based).
                assertTrue("${ex.name}/${style.displayName}: no excessive drop/boost (${"%.2f".format(deltaDb)} dB)", deltaDb > -2.5 && deltaDb < 2.5)
                assertTrue("${ex.name}/${style.displayName}: no durable ear bias (balance ${"%.2f".format(outBal)} vs source ${"%.2f".format(srcBal)} dB)", abs(outBal - srcBal) <= 0.75)
                assertTrue("${ex.name}/${style.displayName}: limiter is protection only (max GR ${"%.2f".format(sim.limiterMaxGrDb)} dB)", sim.limiterMaxGrDb <= 3.0)
                assertTrue("${ex.name}/${style.displayName}: matched peak does not exceed full scale", matchedPeak <= 1.05)
                assertTrue("${ex.name}/${style.displayName}: rendered events <= selected", sim.eventsRendered <= sim.eventsSelected)
                assertTrue("${ex.name}/${style.displayName}: rendered spheres <= selected", sim.spheresRendered <= sim.spheresSelected)
                if (style == AtmosphereStyle.DIRECTOR) {
                    assertEquals("${ex.name}: DIRECTOR never selects an event", 0, sim.eventsSelected)
                    assertEquals("${ex.name}: DIRECTOR never selects a sphere", 0, sim.spheresSelected)
                }
                // Layers: selection never exceeds the style cap. Rendering may briefly cross-fade
                // (FIFO fade-out/fade-in) over the cap for a few blocks; that overlap must stay short.
                assertTrue("${ex.name}/${style.displayName}: selected layers within cap (${sim.maxTargetsPerTick} <= ${style.maxTextures})", sim.maxTargetsPerTick <= style.maxTextures)
                assertTrue("${ex.name}/${style.displayName}: simultaneous rendered layers (${sim.maxSimultaneousRendered}) stay within cap+1", sim.maxSimultaneousRendered <= style.maxTextures + 1)
                assertTrue("${ex.name}/${style.displayName}: brief cross-fade only (${"%.2f".format(sim.maxOverLayerLimitSec)} s over cap)", sim.maxOverLayerLimitSec <= 1.10)
                assertTrue("${ex.name}/${style.displayName}: output correlation valid (${"%.2f".format(outCorr)})", outCorr in -0.9..1.0)
                rows += StyleRow(
                    ex, style.displayName,
                    srcRmsDb, db(srcPeak), db(outPeak), outRmsDb, db(matchedPeak), db(matchedRms),
                    outBal, srcBal, outCorr, outWidth,
                    sim.limiterMaxGrDb, sim.limiterActiveBlocks, sim.busBlocks,
                    sim.busRmsMeanDb, sim.busPeak, sim.duckMeanDb,
                    sim.ticks, sim.appliedTicks, sim.noOpTicks, sim.restTicks,
                    sim.eventsSelected, sim.eventsRendered, sim.eventKinds,
                    sim.spheresSelected, sim.spheresRendered, sim.sphereKinds,
                    sim.texturesSelectedDistinct, sim.texturesRenderedDistinct,
                    sim.renderedTextureDurations, sim.repeatRate, sim.sceneStarts,
                    sim.maxTargetsPerTick, sim.maxSimultaneousRendered, sim.maxOverLayerLimitSec,
                    sim.analyzeUsPerBlock, sim.renderUsPerBlock, sim.realtimeX,
                    (sim.analyzeUsPerBlock + sim.renderUsPerBlock) * (ex.l.size / block) / 1000.0,
                )
            }
        }

        // ---- write the CSV (reproducible data kept for the report)
        val reportDir = File("build/reports/v021_ab").apply { mkdirs() }
        val header = listOf(
            "excerpt", "profile", "style", "title", "author", "license",
            "src_rms_db", "src_peak_db", "out_peak_db", "out_rms_db", "matched_peak_db", "matched_rms_db",
            "balance_db", "src_balance_db", "correlation", "width_side_mid_db",
            "limiter_max_gr_db", "limiter_active_blocks", "limiter_activity_pct", "bus_blocks",
            "bus_rms_mean_db", "bus_peak", "music_duck_mean_db",
            "ticks", "applied_ticks", "no_op_ticks", "rest_ticks",
            "events_selected", "events_rendered", "event_kinds",
            "spheres_selected", "spheres_rendered", "sphere_kinds",
            "textures_selected_distinct", "textures_rendered_distinct", "rendered_texture_durations_s",
            "scene_starts", "texture_repeat_rate", "max_targets_per_tick", "max_simultaneous_rendered", "max_over_layer_limit_sec",
            "analyze_us_per_block", "render_us_per_block", "realtime_factor", "render_total_ms",
        )
        fun f(v: Double, d: Int = 3) = String.format(Locale.US, "%.${d}f", v)
        fun escape(s: String) = if (s.contains(',') || s.contains('"') || s.contains(';')) "\"" + s.replace("\"", "\"\"") + "\"" else s
        val csv = StringBuilder()
        csv.append(header.joinToString(",")).append('\n')
        for (r in rows) {
            val values = listOf(
                r.excerpt.name, r.excerpt.profile, r.style, escape(r.excerpt.title), escape(r.excerpt.author), escape(r.excerpt.license),
                f(r.srcRmsDb, 2), f(r.srcPeakDb, 2), f(r.outPeakDb, 2), f(r.outRmsDb, 2), f(r.matchedPeakDb, 2), f(r.matchedRmsDb, 2),
                f(r.balanceDb, 3), f(r.srcBalanceDb, 3), f(r.correlation, 4), f(r.widthSideMidDb, 3),
                f(r.limiterMaxGrDb, 3), r.limiterActiveBlocks.toString(), f(if (r.limiterActiveBlocks > 0 && r.limiterActiveBlocks + r.busBlocks > 0) 100.0 * r.limiterActiveBlocks / (r.limiterActiveBlocks + r.busBlocks) else 0.0, 2), r.busBlocks.toString(),
                f(r.busRmsMeanDb, 2), f(r.busPeak, 5), f(r.duckMeanDb, 3),
                r.ticks.toString(), r.appliedTicks.toString(), r.noOpTicks.toString(), r.restTicks.toString(),
                r.eventsSelected.toString(), r.eventsRendered.toString(), escape(r.eventKinds),
                r.spheresSelected.toString(), r.spheresRendered.toString(), escape(r.sphereKinds),
                r.texturesSelectedDistinct.toString(), r.texturesRenderedDistinct.toString(), escape(r.renderedTextureDurations),
                r.sceneStarts.toString(), f(r.repeatRate, 3), r.maxTargetsPerTick.toString(), r.maxSimultaneousRendered.toString(), f(r.maxOverLayerLimitSec, 3),
                f(r.analyzeUsPerBlock, 2), f(r.renderUsPerBlock, 2), f(r.realtimeX, 1), f(r.renderAllMs, 1),
            )
            csv.append(values.joinToString(",")).append('\n')
        }
        File(reportDir, "ab_measurements.csv").writeText(csv.toString())

        // ---- summary per style (aggregated across the 8 excerpts)
        val sum = StringBuilder()
        sum.append("style,excerpts,avg_rms_delta_db,max_abs_balance_delta_db,min_correlation,max_correlation,avg_correlation,avg_width_side_mid_db,max_limiter_gr_db,avg_matched_peak_db,events_selected,events_rendered,spheres_selected,spheres_rendered,no_op_ticks,rest_ticks,ticks,avg_scene_starts,avg_repeat_rate,avg_analyze_us_per_block,avg_render_us_per_block,avg_realtime_factor\n")
        for (style in styles.map { it.displayName }) {
            val rs = rows.filter { it.style == style }
            sum.append(listOf(
                style, rs.size.toString(),
                f(rs.map { it.outRmsDb - it.srcRmsDb }.average(), 2),
                f(rs.maxOf { abs(it.balanceDb - it.srcBalanceDb) }, 2),
                f(rs.minOf { it.correlation }, 3), f(rs.maxOf { it.correlation }, 3), f(rs.map { it.correlation }.average(), 3),
                f(rs.map { it.widthSideMidDb }.average(), 2),
                f(rs.maxOf { it.limiterMaxGrDb }, 2),
                f(rs.map { it.matchedPeakDb }.max(), 2),
                rs.sumOf { it.eventsSelected }.toString(), rs.sumOf { it.eventsRendered }.toString(),
                rs.sumOf { it.spheresSelected }.toString(), rs.sumOf { it.spheresRendered }.toString(),
                rs.sumOf { it.noOpTicks }.toString(), rs.sumOf { it.restTicks }.toString(), rs.sumOf { it.ticks }.toString(),
                f(rs.map { it.sceneStarts }.average(), 1), f(rs.map { it.repeatRate }.average(), 3),
                f(rs.map { it.analyzeUsPerBlock }.average(), 2), f(rs.map { it.renderUsPerBlock }.average(), 2),
                f(rs.map { it.realtimeX }.average(), 1),
            ).joinToString(",")).append('\n')
        }
        File(reportDir, "ab_summary.csv").writeText(sum.toString())

        // ---- honest expectations on the aggregate
        val cine = rows.filter { it.style == "CINEMATIC" }
        val dream = rows.filter { it.style == "DREAMSCAPE" }
        val dir = rows.filter { it.style == "DIRECTOR" }
        assertTrue("DIRECTOR never fires any event or bloom", dir.all { it.eventsSelected == 0 && it.spheresSelected == 0 })
        assertTrue("CINEMATIC uses events on real music (${cine.sumOf { it.eventsSelected }})", cine.sumOf { it.eventsSelected } >= 1)
        assertTrue("DREAMSCAPE uses blooms on real music (${dream.sumOf { it.spheresSelected }})", dream.sumOf { it.spheresSelected } >= 1)
        assertTrue("CINEMATIC renders at least one event (${cine.sumOf { it.eventsRendered }})", cine.sumOf { it.eventsRendered } >= 1)
        assertTrue("DREAMSCAPE renders at least one bloom (${dream.sumOf { it.spheresRendered }})", dream.sumOf { it.spheresRendered } >= 1)
        assertTrue("NO_OP happens on real music (${rows.sumOf { it.noOpTicks }} ticks)", rows.sumOf { it.noOpTicks } >= 1)
        assertTrue("CPU measured on JVM: realtime factor stays above 1x (${rows.minOf { it.realtimeX }})", rows.all { it.realtimeX > 1.0 })
        // Per-excerpt variety: not the same textures everywhere.
        val dreamRenderedKinds = dream.map { it.renderedTextureDurations }.distinct()
        assertTrue("DREAMSCAPE texture sets vary across the 8 excerpts (${dreamRenderedKinds.size} distinct render profiles)", dreamRenderedKinds.size >= 3)
        println("V021 A/B summary:")
        println(sum.toString())
    }
}
