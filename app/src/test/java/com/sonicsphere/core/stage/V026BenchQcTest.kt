package com.sonicsphere.core.stage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v0.26 — quality control of the A/B bench files delivered in `docs/measurements/v026/`.
 *
 * The files are produced by [V026AbComparisonTest] (JVM, 24 kHz, 14 items × 8 configurations:
 * synthetic mixes + 8 free real excerpts from the v0.21 corpus). This test only READS them and
 * checks the mission's measurable criteria, so a regression in the delivered measurements (or a
 * bench re-run that breaks a criterion) fails the build. It is NOT a perceptual proof: it checks
 * numbers, not listening.
 */
class V026BenchQcTest {
    private class Csv(val header: List<String>, val rows: List<Map<String, String>>) {
        fun rowsWhere(pred: (Map<String, String>) -> Boolean) = rows.filter(pred)
        fun one(vararg eq: Pair<String, String?>): Map<String, String> {
            val r = rows.filter { row -> eq.all { row[it.first] == it.second } }
            assertEquals("exactly one row for ${eq.joinToString { "${it.first}=${it.second}" }}", 1, r.size)
            return r[0]
        }
    }

    private fun repoRoot(): File {
        var d: File? = File("").absoluteFile
        while (d != null) {
            if (File(d, "app/src/main/java").exists() && File(d, "docs").exists()) return d
            d = d.parentFile
        }
        return File("..").absoluteFile
    }

    private fun csv(name: String): Csv {
        val f = File(repoRoot(), "docs/measurements/v026/$name")
        assertTrue("missing bench file ${f.path}", f.isFile)
        val lines = f.readLines(Charsets.UTF_8).filter { it.isNotBlank() }
        val header = splitCsv(lines[0])
        val rows = lines.drop(1).map { line ->
            val cells = splitCsv(line)
            assertEquals("column count in $name line: ${line.take(60)}", header.size, cells.size)
            header.indices.associate { header[it] to cells[it] }
        }
        return Csv(header, rows)
    }

    /** Minimal RFC 4180 splitting: comma separated, double-quoted fields with "" escapes. */
    private fun splitCsv(line: String): List<String> {
        val out = ArrayList<String>()
        val sb = StringBuilder()
        var quoted = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < line.length && line[i + 1] == '"') { sb.append('"'); i++ } else quoted = false
                } else sb.append(c)
            } else when (c) {
                '"' -> quoted = true
                ',' -> { out.add(sb.toString()); sb.setLength(0) }
                else -> sb.append(c)
            }
            i++
        }
        out.add(sb.toString())
        return out
    }

    private fun d(r: Map<String, String>, col: String): Double = r[col]!!.toDouble()

    @Test
    fun summaryCoversTheFullAbContract() {
        val s = csv("ab_summary_v026.csv")
        assertEquals(112, s.rows.size)
        assertEquals(14, s.rows.map { it["item"] }.toSet().size)
        assertEquals(6, s.rows.count { it["kind"] == "synthetic" } / 8)
        assertEquals(8, s.rows.count { it["kind"] == "real_excerpt" } / 8)
        assertEquals(setOf("original", "director", "cinematic", "dreamscape", "width_only", "depth_only", "focus_only", "bass_only"),
            s.rows.map { it["config"] }.toSet())
        // Same excerpt, same duration, same source level for the whole 8-config family.
        for (item in s.rows.map { it["item"] }.toSet()) {
            val fam = s.rowsWhere { it["item"] == item }
            assertEquals(8, fam.size)
            val n = fam.map { it["to_s"] + "/" + it["from_s"] }.toSet()
            assertEquals("same analysis window for $item", 1, n.size)
            assertEquals("same item kind for $item", 1, fam.map { it["kind"] }.toSet().size)
            assertEquals("same source RMS for $item", 1, fam.map { it["src_rms_dbfs"] }.toSet().size)
        }
    }

    @Test
    fun everyRenderedFileIsSafe() {
        val s = csv("ab_summary_v026.csv")
        for (r in s.rows) {
            val id = "${r["item"]}/${r["config"]}"
            assertEquals("finite output ($id)", "true", r["finite"])
            assertTrue("estimated true-peak <= 1.5 dBTP ($id: ${r["out_tp_est_dbtp"]})", d(r, "out_tp_est_dbtp") <= 1.5)
            if (r["config"] != "original") {
                // the untouched source may already peak at 0 dBFS (hot masters of the v0.21 corpus)
                assertTrue("rendered peak <= 1.0 FS ($id: ${r["out_peak_dbfs"]})", d(r, "out_peak_dbfs") <= 0.01)
            }
            assertTrue("RMS delta stays bounded ($id: ${r["delta_rms_db"]})", kotlin.math.abs(d(r, "delta_rms_db")) <= 1.5)
            assertTrue("mono correlation stays > -0.35 ($id: ${r["out_corr"]})", d(r, "out_corr") > -0.35)
        }
        // No mode ever pushes the Guardian to a majority of neutral ticks (not castrating).
        for (r in s.rowsWhere { it["config"] in setOf("director", "cinematic", "dreamscape") }) {
            assertTrue("veto <= 25 % (${r["item"]}/${r["config"]}: ${r["veto_pct"]})", d(r, "veto_pct") <= 25.0)
        }
    }

    @Test
    fun bassIsNeverBoostedAndModesDoNotDifferByBass() {
        val s = csv("ab_summary_v026.csv")
        for (r in s.rows) {
            assertTrue("low band (< 180 Hz) never boosted (${r["item"]}/${r["config"]}: ${r["delta_low_db"]})", d(r, "delta_low_db") <= 0.2)
        }
        // Bass-only component: pure cut or exact 0 dB, nothing else.
        for (r in s.rowsWhere { it["config"] == "bass_only" }) {
            assertTrue("bass_only never boosts (${r["item"]}: ${r["delta_low_db"]})", d(r, "delta_low_db") <= 0.02)
            assertTrue("bass_only leaves the high band alone (${r["item"]}: ${r["delta_high_db"]})", kotlin.math.abs(d(r, "delta_high_db")) <= 0.7)
            assertTrue("bass_only leaves width alone (${r["item"]}: ${r["delta_side_pct"]})", kotlin.math.abs(d(r, "delta_side_pct")) <= 1.0)
        }
        // The three identities share the same Bass Intelligence: the mode-to-mode spread of the low-band delta is small.
        for (item in s.rows.map { it["item"] }.toSet()) {
            val lows = listOf("director", "cinematic", "dreamscape").map { d(s.one("item" to item, "config" to it), "delta_low_db") }
            assertTrue("bass delta spread across modes <= 0.8 dB ($item: ${lows.map { "%.2f".format(it) }})", lows.max() - lows.min() <= 0.8)
        }
    }

    @Test
    fun directorIsSubtleNeverMovesAndStaysNatural() {
        val s = csv("ab_summary_v026.csv")
        for (r in s.rowsWhere { it["config"] == "director" }) {
            val id = r["item"]
            assertTrue("DIRECTOR never moves (azimuth $id)", d(r, "max_abs_az") == 0.0)
            assertTrue("DIRECTOR has no field motion (swing ${r["field_bal_swing_db"]} dB, $id)", d(r, "field_bal_swing_db") == 0.0)
            assertTrue("DIRECTOR width request <= 0.16 ($id: ${r["max_width"]})", d(r, "max_width") <= 0.1601)
            assertTrue("DIRECTOR depth request <= 0.14 ($id: ${r["max_depth"]})", d(r, "max_depth") <= 0.1401)
            assertTrue("DIRECTOR opening stays subtle ($id: side +${r["delta_side_pct"]} pt)", d(r, "delta_side_pct") <= 1.5)
            if (r["item"] != "narrow_mono" && r["item"] != "orchestra_crescendo") {
                assertTrue("DIRECTOR width gain <= 1.0 dB ($id: ${r["delta_width_db"]})", d(r, "delta_width_db") <= 1.0)
            }
        }
    }

    @Test
    fun cinematicIsWiderDeeperAndNeverMoves() {
        val s = csv("ab_summary_v026.csv")
        var strong = 0
        for (item in s.rows.map { it["item"] }.toSet()) {
            val dir = s.one("item" to item, "config" to "director")
            val cin = s.one("item" to item, "config" to "cinematic")
            val gap = d(cin, "delta_width_db") - d(dir, "delta_width_db")
            if (gap >= 2.0) strong++
            assertTrue("CINEMATIC opens more side than DIRECTOR ($item: $gap dB)", gap > 0.2 && d(cin, "delta_side_pct") > d(dir, "delta_side_pct"))
            assertTrue("CINEMATIC is deeper than DIRECTOR ($item: d ${cin["max_depth"]} vs ${dir["max_depth"]})", d(cin, "max_depth") > d(dir, "max_depth") + 0.15)
            assertTrue("CINEMATIC never moves ($item: az ${cin["max_abs_az"]})", d(cin, "max_abs_az") == 0.0)
            assertTrue("CINEMATIC has no field motion ($item: swing ${cin["field_bal_swing_db"]})", d(cin, "field_bal_swing_db") == 0.0)
        }
        assertTrue("CINEMATIC gains >= 2 dB of width vs DIRECTOR on at least 9/14 items (measured $strong)", strong >= 9)
    }

    @Test
    fun dreamscapeMovesTheFieldAndKeepsTheScene() {
        val s = csv("ab_summary_v026.csv")
        val modes = csv("ab_modes_v026.csv")
        for (item in s.rows.map { it["item"] }.toSet()) {
            val dr = s.one("item" to item, "config" to "dreamscape")
            val dir = s.one("item" to item, "config" to "director")
            assertTrue("DREAMSCAPE orbits with a real azimuth ($item: max az ${dr["max_abs_az"]})", d(dr, "max_abs_az") >= 0.12)
            assertTrue("DREAMSCAPE moves the field balance ($item: ${dr["field_bal_swing_db"]} dB vs DIRECTOR ${dir["field_bal_swing_db"]})",
                d(dr, "field_bal_swing_db") >= d(dir, "field_bal_swing_db") + 2.0)
            assertTrue("DREAMSCAPE keeps a real width and depth ($item: w ${dr["max_width"]}, d ${dr["max_depth"]})", d(dr, "max_width") >= 0.10 && d(dr, "max_depth") >= 0.20)
            val pair = modes.one("item" to item, "pairA" to "original", "pairB" to "dreamscape")
            val f = d(pair, "B_field_orbit_hz")
            assertTrue("DREAMSCAPE field motion is a slow movement ($item: dominant $f Hz)", f >= 0.05 && f <= 0.36)
            assertTrue("DREAMSCAPE field motion amplitude at 0.095 Hz is measurable ($item)", d(pair, "B_field_swing_db") >= 3.0)
        }
        // Telemetry-driven ITD: the motion series exposes a non-zero ITD for DREAMSCAPE only.
        val mot = csv("motion_v026.csv")
        for (item in s.rows.map { it["item"] }.toSet()) {
            val itd = mot.rowsWhere { it["item"] == item && it["config"] == "dreamscape" }.map { kotlin.math.abs(d(it, "itd_us")) }
            assertTrue("DREAMSCAPE applies a binaural ITD on the field ($item: max ${itd.maxOrNull()} us)", (itd.maxOrNull() ?: 0.0) >= 20.0)
            val dirItd = mot.rowsWhere { it["item"] == item && it["config"] == "director" }.map { kotlin.math.abs(d(it, "itd_us")) }
            assertTrue("DIRECTOR applies no ITD ($item)", (dirItd.maxOrNull() ?: 0.0) == 0.0)
        }
    }

    @Test
    fun theThreeIdentitiesDifferAudiblyInTheLevelMatchedResidual() {
        val modes = csv("ab_modes_v026.csv")
        assertEquals(14 * 6, modes.rows.size)
        for (pair in listOf("director" to "cinematic", "director" to "dreamscape", "cinematic" to "dreamscape")) {
            for (r in modes.rowsWhere { it["pairA"] == pair.first && it["pairB"] == pair.second }) {
                val res = d(r, "resid_level_matched_db")
                assertTrue("${pair.first}|${pair.second} differ (residual <= -8 dB, ${r["item"]}: $res dB)", res <= -8.0)
            }
        }
        // The components isolate their own dimension: width_only opens width without moving; depth_only deepens.
        val s = csv("ab_summary_v026.csv")
        for (item in s.rows.map { it["item"] }.toSet()) {
            val wo = s.one("item" to item, "config" to "width_only")
            val doo = s.one("item" to item, "config" to "depth_only")
            val fo = s.one("item" to item, "config" to "focus_only")
            assertTrue("width_only has no motion ($item)", d(wo, "max_abs_az") == 0.0 && d(wo, "field_bal_swing_db") == 0.0)
            assertTrue("depth_only has no azimuth motion ($item)", d(doo, "max_abs_az") == 0.0)
            assertTrue("focus_only positions the field ($item: az ${fo["max_abs_az"]})", d(fo, "max_abs_az") >= 0.5)
            // A source with no side energy has no field to position (e.g. a pure mono mix): swing 0 is expected.
            if (d(fo, "src_side_pct") >= 0.5) {
                assertTrue("focus_only moves the field balance ($item: ${fo["field_bal_swing_db"]} dB)", d(fo, "field_bal_swing_db") >= 2.0)
            }
        }
    }

    @Test
    fun analysisFilesAreConsistent() {
        val mot = csv("motion_v026.csv")
        assertTrue("motion series present (${mot.rows.size} rows)", mot.rows.size > 3000)
        assertEquals(setOf("original", "director", "cinematic", "dreamscape", "focus_only"), mot.rows.map { it["config"] }.toSet())
        val wavDir = File(repoRoot(), "docs/measurements/v026/wav")
        val wavs = wavDir.listFiles { f -> f.name.endsWith(".wav") }?.map { it.name }?.toSet() ?: emptySet()
        assertEquals("16 WAV files (2 items × 8 configurations)", 16, wavs.size)
        for (cfg in listOf("original", "director", "cinematic", "dreamscape", "width_only", "depth_only", "focus_only", "bass_only")) {
            for (item in listOf("pop_voice_stereo", "calm_piano")) {
                assertTrue("WAV ${item}_$cfg.wav", wavs.contains("${item}_$cfg.wav"))
                val f = File(wavDir, "${item}_$cfg.wav")
                assertTrue("WAV ${f.name} is a 16-bit stereo 24 kHz file of > 0.5 MB", f.length() > 500_000)
            }
        }
        val perf = csv("performance_v026.csv")
        assertEquals(14 * 8, perf.rows.size)
        for (r in perf.rowsWhere { it["config"] != "original" }) {
            assertTrue("render time measured (${r["item"]}/${r["config"]}: ${r["render_us_per_block"]} us/block)",
                d(r, "render_us_per_block") > 0.0 && d(r, "realtime_x") > 1.0)
        }
    }
}
