package com.sonicsphere.core.stage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/**
 * v0.27 — quality control of the A/B bench files delivered in `docs/measurements/v027/`.
 *
 * The files are produced by [V027AbComparisonTest] (JVM, 24 kHz, 14 items × 11 configurations:
 * 6 synthetic mixes + 8 free real excerpts from the v0.21 corpus; original, 7 former modes,
 * DIRECTOR, CINEMATIC, DREAMSCAPE). This test only READS them and checks the measurable criteria
 * of the mission, so a regression in the delivered measurements (or a bench re-run that breaks a
 * criterion) fails the build. It is NOT a perceptual proof: it checks numbers, not listening.
 */
class V027BenchQcTest {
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
        val f = File(repoRoot(), "docs/measurements/v027/$name")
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
    private fun mean(rows: List<Map<String, String>>, col: String): Double = rows.sumOf { d(it, col) } / rows.size.coerceAtLeast(1)

    private val smart = listOf("director", "cinematic", "dreamscape")
    private val allConfigs = listOf("original", "3d", "4d", "8d", "16d", "atmos_360", "reverb_room", "binaural", "director", "cinematic", "dreamscape")

    @Test
    fun summaryCoversTheFullAbContract() {
        val s = csv("ab_summary_v027.csv")
        assertEquals(154, s.rows.size)
        assertEquals(14, s.rows.map { it["item"] }.toSet().size)
        assertEquals(6, s.rows.count { it["kind"] == "synthetic" } / 11)
        assertEquals(8, s.rows.count { it["kind"] == "real_excerpt" } / 11)
        assertEquals(allConfigs.toSet(), s.rows.map { it["config"] }.toSet())
        // Same excerpt, same duration, same source level for the whole 11-configuration family.
        for (item in s.rows.map { it["item"] }.toSet()) {
            val fam = s.rowsWhere { it["item"] == item }
            assertEquals("11 configurations for $item", 11, fam.size)
            val n = fam.map { it["to_s"] + "/" + it["from_s"] }.toSet()
            assertEquals("same analysis window for $item", 1, n.size)
            assertEquals("same item kind for $item", 1, fam.map { it["kind"] }.toSet().size)
            assertEquals("same source RMS for $item", 1, fam.map { it["src_rms_dbfs"] }.toSet().size)
            assertEquals("same title for $item", 1, fam.map { it["title"] }.toSet().size)
            for (r in fam) assertTrue("engine note present (${r["item"]}/${r["config"]})", r["engine_note"]!!.isNotBlank())
        }
        // Legacy modes are referenced by their real engine id; "Dolby Atmos" is not a distinct engine.
        assertEquals("IMMERSIVE_360", s.one("item" to "pop_voice_stereo", "config" to "atmos_360")["mode_id"])
        for (name in listOf("3d", "4d", "8d", "16d", "reverb_room", "binaural")) {
            val r = s.one("item" to "pop_voice_stereo", "config" to name)
            assertEquals("old mode kind ($name)", "old_mode", r["config_kind"])
        }
        for (name in smart) {
            assertEquals("smart kind ($name)", "smart", s.one("item" to "pop_voice_stereo", "config" to name)["config_kind"])
        }
    }

    @Test
    fun everyRenderedFileIsSafeAndTheAuditChainIsMonotonic() {
        val s = csv("ab_summary_v027.csv")
        for (r in s.rows) {
            val id = "${r["item"]}/${r["config"]}"
            assertEquals("finite output ($id)", "true", r["finite"])
            assertTrue("estimated true-peak <= 1.5 dBTP ($id: ${r["out_tp_est_dbtp"]})", d(r, "out_tp_est_dbtp") <= 1.5)
            if (r["config"] != "original") {
                // the untouched source may already peak at 0 dBFS (hot masters of the v0.21 corpus)
                assertTrue("rendered peak <= 1.0 FS ($id: ${r["out_peak_dbfs"]})", d(r, "out_peak_dbfs") <= 0.01)
            }
            assertTrue("mono correlation stays > -0.35 ($id: ${r["out_corr"]})", d(r, "out_corr") > -0.35)
        }
        for (r in s.rowsWhere { it["config"] in smart }) {
            val id = "${r["item"]}/${r["config"]}"
            // The stage must stay bounded and never fall into a majority of neutral ticks (not castrating).
            assertTrue("RMS delta stays bounded ($id: ${r["delta_rms_db"]})", abs(d(r, "delta_rms_db")) <= 1.5)
            assertTrue("guardian veto <= 15 % of the ticks ($id: ${r["veto_pct"]})", d(r, "veto_pct") <= 15.0)
            assertTrue("stage active >= 80 % of the run ($id: ${r["active_pct"]})", d(r, "active_pct") >= 80.0)
            assertTrue("neutral <= 20 % of the run ($id: ${r["neutral_pct"]})", d(r, "neutral_pct") <= 20.0)
            assertTrue("active + neutral cover the run ($id)", abs(d(r, "active_pct") + d(r, "neutral_pct") - 100.0) <= 0.3)
            assertTrue("no discontinuity: max sample jump <= 2.05 ($id: ${r["max_sample_jump"]})", d(r, "max_sample_jump") <= 2.05)
            assertTrue("no dead silence: zero run <= 0.6 s ($id: ${r["zero_run_ms"]})", d(r, "zero_run_ms") <= 600.0)
            // Audit chain: requested (director cap) >= applied (stage telemetry) >= 0.
            assertTrue("applied orbit <= requested ($id: ${r["tel_orbit_max"]} vs ${r["max_orbit_req"]})",
                d(r, "tel_orbit_max") <= d(r, "max_orbit_req") + 0.011 && d(r, "tel_orbit_max") >= 0.0)
            assertTrue("applied wide <= requested ($id: ${r["tel_wide_max"]} vs ${r["max_wide_req"]})",
                d(r, "tel_wide_max") <= d(r, "max_wide_req") + 0.011 && d(r, "tel_wide_max") >= 0.0)
            assertTrue("applied azimuths <= requested ($id)",
                d(r, "tel_az_body_max") <= d(r, "max_az_body_req") + 0.011 && d(r, "tel_az_high_max") <= d(r, "max_az_high_req") + 0.011)
            assertTrue("Bass Intelligence never requests a boost ($id: ${r["max_bass_req"]})", d(r, "max_bass_req") <= 0.001)
            assertTrue("dry gain in [0, 1] ($id: ${r["tel_dry_min"]})", d(r, "tel_dry_min") >= -0.001 && d(r, "tel_dry_min") <= 1.001)
        }
    }

    @Test
    fun bassIsNeverBoostedAndModesShareTheSameBass() {
        val s = csv("ab_summary_v027.csv")
        for (r in s.rowsWhere { it["config"] in smart }) {
            val id = "${r["item"]}/${r["config"]}"
            // Sub-bass core (20-100 Hz, steep measurement filter): the bass path itself is never boosted.
            assertTrue("sub-bass core never boosted ($id: ${r["delta_sub_db"]} dB, max +0.10)", d(r, "delta_sub_db") <= 0.10)
            assertTrue("sub-bass core stays within -1.0 dB ($id: ${r["delta_sub_db"]})", d(r, "delta_sub_db") >= -1.0)
            // Low band (< 180 Hz) measured on the whole mix: the crossover region may add the body layer.
            assertTrue("low band (< 180 Hz) <= +1.2 dB ($id: ${r["delta_low_db"]})", d(r, "delta_low_db") <= 1.2)
            assertTrue("low band not cut beyond -1.0 dB ($id: ${r["delta_low_db"]})", d(r, "delta_low_db") >= -1.0)
        }
        // The three identities share the same bass: mode-to-mode spread of the sub-bass delta is tiny.
        for (item in s.rows.map { it["item"] }.toSet()) {
            val vals = smart.map { d(s.one("item" to item, "config" to it), "delta_sub_db") }
            assertTrue("sub-bass delta spread across modes <= 0.35 dB ($item: ${vals.map { "%.2f".format(it) }})", vals.max() - vals.min() <= 0.35)
        }
        // For reference, the former modes really did move the bass (the defect v0.27 removes).
        val old = s.rowsWhere { it["config"] in setOf("4d", "8d", "16d", "atmos_360") }
        assertTrue("former spatial modes cut the bass by >= 1.5 dB on average (${"%.2f".format(mean(old, "delta_sub_db"))})",
            mean(old, "delta_sub_db") <= -1.5)
    }

    @Test
    fun directorOpensTheSceneNaturallyAndNeverMoves() {
        val s = csv("ab_summary_v027.csv")
        val dir = s.rowsWhere { it["config"] == "director" }
        val orig = s.rowsWhere { it["config"] == "original" }
        for (r in dir) {
            val id = r["item"]
            assertTrue("DIRECTOR never moves: azimuth 0 ($id)", d(r, "tel_az_body_max") == 0.0 && d(r, "tel_az_high_max") == 0.0)
            assertEquals("DIRECTOR requests no azimuth ($id)", 0.0, d(r, "max_az_body_req"), 0.0)
            assertEquals("DIRECTOR requests no high azimuth ($id)", 0.0, d(r, "max_az_high_req"), 0.0)
            assertEquals("DIRECTOR applies no ITD ($id)", 0.0, d(r, "tel_itd_absmax_us"), 0.0)
            assertEquals("DIRECTOR applies no high ITD ($id)", 0.0, d(r, "tel_itd_high_absmax_us"), 0.0)
            assertTrue("DIRECTOR orbit request <= 0.50 ($id: ${r["max_orbit_req"]})", d(r, "max_orbit_req") <= 0.501)
            assertTrue("DIRECTOR wide request <= 0.58 ($id: ${r["max_wide_req"]})", d(r, "max_wide_req") <= 0.581)
            assertTrue("DIRECTOR opening stays natural (side delta ${r["delta_side_pct"]} pt, $id)", d(r, "delta_side_pct") >= -2.0 && d(r, "delta_side_pct") <= 2.2)
            assertTrue("DIRECTOR keeps the voice/body band close to the source ($id: ${r["delta_body_db"]} dB)", d(r, "delta_body_db") <= 1.6 && d(r, "delta_body_db") >= -1.0)
            assertTrue("DIRECTOR keeps the voice band close to the source ($id: ${r["delta_voice_db"]} dB)", d(r, "delta_voice_db") <= 1.6 && d(r, "delta_voice_db") >= -1.0)
        }
        // Audible but natural: a real side gain on average (v0.26 was +0.1 pt), far from the former 4D/8D widths.
        assertTrue("DIRECTOR mean side gain >= +0.2 pt (${"%.2f".format(mean(dir, "delta_side_pct"))})", mean(dir, "delta_side_pct") >= 0.2)
        assertTrue("DIRECTOR mean side gain <= +1.0 pt (${"%.2f".format(mean(dir, "delta_side_pct"))})", mean(dir, "delta_side_pct") <= 1.0)
        val old4d = s.rowsWhere { it["config"] == "4d" }
        assertTrue("DIRECTOR is far more restrained than the former 4D (side ${"%.2f".format(mean(dir, "delta_side_pct"))} vs ${"%.2f".format(mean(old4d, "delta_side_pct"))} pt)",
            mean(dir, "delta_side_pct") < mean(old4d, "delta_side_pct") - 4.0)
        // No added motion on average: the field balance swing stays at the source level.
        assertTrue("DIRECTOR adds no field motion (swing ${"%.1f".format(mean(dir, "bal_swing_db"))} vs source ${"%.1f".format(mean(orig, "bal_swing_db"))} dB)",
            mean(dir, "bal_swing_db") <= mean(orig, "bal_swing_db") + 1.5)
        // The stage really runs (active, wet mix replaces the dry centre).
        for (r in dir) {
            assertTrue("DIRECTOR applied orbit > 0.2 (${r["item"]}: ${r["tel_orbit_max"]})", d(r, "tel_orbit_max") > 0.2)
            assertTrue("DIRECTOR dry gain lowered (${r["item"]}: ${r["tel_dry_min"]})", d(r, "tel_dry_min") <= 0.30)
        }
    }

    @Test
    fun cinematicIsWiderDeeperAndSwaysItsPerspective() {
        val s = csv("ab_summary_v027.csv")
        val cin = s.rowsWhere { it["config"] == "cinematic" }
        val dir = s.rowsWhere { it["config"] == "director" }
        val orig = s.rowsWhere { it["config"] == "original" }
        for (r in cin) {
            val id = r["item"]
            assertTrue("CINEMATIC sway is real ($id: az ${r["tel_az_body_max"]}, high ${r["tel_az_high_max"]})",
                d(r, "tel_az_body_max") >= 0.03 && d(r, "tel_az_high_max") >= 0.08)
            assertTrue("CINEMATIC sway stays bounded ($id: az ${r["tel_az_body_max"]}, high ${r["tel_az_high_max"]})",
                d(r, "tel_az_body_max") <= 0.34 && d(r, "tel_az_high_max") <= 0.66)
            assertTrue("CINEMATIC high-band sway dominates ($id: ${r["tel_az_high_max"]} vs ${r["tel_az_body_max"]})",
                d(r, "tel_az_high_max") > d(r, "tel_az_body_max") * 1.5)
            assertTrue("CINEMATIC applies a high-band ITD ($id: ${r["tel_itd_high_absmax_us"]} us)", d(r, "tel_itd_high_absmax_us") >= 25.0)
            assertTrue("CINEMATIC ITD is moderate, below DREAMSCAPE max 300 us ($id: ${r["tel_itd_high_absmax_us"]} us)", d(r, "tel_itd_high_absmax_us") <= 230.0)
            assertTrue("CINEMATIC orbit request <= 0.88 ($id: ${r["max_orbit_req"]})", d(r, "max_orbit_req") <= 0.881)
            assertTrue("CINEMATIC wide request <= 0.86 ($id: ${r["max_wide_req"]})", d(r, "max_wide_req") <= 0.861)
            val dRow = s.one("item" to id, "config" to "director")
            assertTrue("CINEMATIC requests more orbit than DIRECTOR ($id: ${r["max_orbit_req"]} vs ${dRow["max_orbit_req"]})",
                d(r, "max_orbit_req") > d(dRow, "max_orbit_req") + 0.01)
            assertTrue("CINEMATIC keeps the voice/body band present ($id: ${r["delta_body_db"]} dB)", d(r, "delta_body_db") >= -1.0 && d(r, "delta_body_db") <= 1.5)
        }
        // Quiet passage: subtle movement only.
        val calm = s.one("item" to "calm_piano", "config" to "cinematic")
        assertTrue("CINEMATIC stays subtle on the calm piano (high az ${calm["tel_az_high_max"]})", d(calm, "tel_az_high_max") <= 0.25)
        // Wider and more moving than DIRECTOR on average; more items gain >= 2 dB of swing than with DIRECTOR.
        assertTrue("CINEMATIC mean side gain >= DIRECTOR + 0.5 pt (${"%.2f".format(mean(cin, "delta_side_pct"))} vs ${"%.2f".format(mean(dir, "delta_side_pct"))})",
            mean(cin, "delta_side_pct") >= mean(dir, "delta_side_pct") + 0.5)
        assertTrue("CINEMATIC mean swing >= DIRECTOR + 1.0 dB (${"%.1f".format(mean(cin, "bal_swing_db"))} vs ${"%.1f".format(mean(dir, "bal_swing_db"))})",
            mean(cin, "bal_swing_db") >= mean(dir, "bal_swing_db") + 1.0)
        assertTrue("CINEMATIC high-band swing >= DIRECTOR + 1.0 dB (${"%.1f".format(mean(cin, "bal_swing_hi_db"))} vs ${"%.1f".format(mean(dir, "bal_swing_hi_db"))})",
            mean(cin, "bal_swing_hi_db") >= mean(dir, "bal_swing_hi_db") + 1.0)
        val items = s.rows.map { it["item"] }.toSet()
        val wider = items.count { it ->
            d(s.one("item" to it, "config" to "cinematic"), "delta_side_pct") > d(s.one("item" to it, "config" to "director"), "delta_side_pct")
        }
        assertTrue("CINEMATIC opens more side than DIRECTOR on >= 9/14 items (measured $wider)", wider >= 9)
        val moving = items.count { it ->
            d(s.one("item" to it, "config" to "cinematic"), "bal_swing_db") >= d(s.one("item" to it, "config" to "original"), "bal_swing_db") + 2.0
        }
        assertTrue("CINEMATIC adds >= 2 dB of field motion on >= 6/14 items (measured $moving)", moving >= 6)
        // Depth: reverb request really goes deeper than DIRECTOR, and the dry/wet mix is near full wet.
        assertTrue("CINEMATIC reverb request deeper than DIRECTOR on average (${"%.1f".format(mean(cin, "max_reverb_req"))} vs ${"%.1f".format(mean(dir, "max_reverb_req"))} dB)",
            mean(cin, "max_reverb_req") > mean(dir, "max_reverb_req") + 3.0)
        for (r in cin) assertTrue("CINEMATIC dry gain lowered (${r["item"]}: ${r["tel_dry_min"]})", d(r, "tel_dry_min") <= 0.30)
    }

    @Test
    fun dreamscapeOrbitsBothSidesWithBinauralCuesAndProtectedVoice() {
        val s = csv("ab_summary_v027.csv")
        val dre = s.rowsWhere { it["config"] == "dreamscape" }
        val cin = s.rowsWhere { it["config"] == "cinematic" }
        val dir = s.rowsWhere { it["config"] == "director" }
        val mot = csv("motion_v027.csv")
        for (r in dre) {
            val id = r["item"]
            assertTrue("DREAMSCAPE orbit azimuth is real ($id: ${r["tel_az_body_max"]})", d(r, "tel_az_body_max") >= 0.20)
            assertTrue("DREAMSCAPE high-band azimuth is real ($id: ${r["tel_az_high_max"]})", d(r, "tel_az_high_max") >= 0.09)
            assertTrue("DREAMSCAPE azimuths stay bounded ($id)", d(r, "tel_az_body_max") <= 0.96 && d(r, "tel_az_high_max") <= 0.96)
            assertTrue("DREAMSCAPE applies a body ITD ($id: ${r["tel_itd_absmax_us"]} us)", d(r, "tel_itd_absmax_us") >= 55.0)
            assertTrue("DREAMSCAPE applies a high-band ITD ($id: ${r["tel_itd_high_absmax_us"]} us)", d(r, "tel_itd_high_absmax_us") >= 25.0)
            assertTrue("DREAMSCAPE ITD below 300 us ($id: ${r["tel_itd_high_absmax_us"]} us)", d(r, "tel_itd_high_absmax_us") <= 300.0)
            assertTrue("DREAMSCAPE orbit request <= 0.90 ($id: ${r["max_orbit_req"]})", d(r, "max_orbit_req") <= 0.901)
            assertTrue("DREAMSCAPE wide request <= 0.66 ($id: ${r["max_wide_req"]})", d(r, "max_wide_req") <= 0.661)
            assertTrue("DREAMSCAPE high frequency shift present ($id)", d(r, "max_az_high_req") > 0.09)
            // Voice protection reduces the movement, never removes the voice from the scene.
            assertTrue("DREAMSCAPE voice band present ($id: ${r["delta_voice_db"]} dB)", d(r, "delta_voice_db") >= -0.5 && d(r, "delta_voice_db") <= 1.8)
            assertTrue("DREAMSCAPE body band present ($id: ${r["delta_body_db"]} dB)", d(r, "delta_body_db") >= -0.5 && d(r, "delta_body_db") <= 1.6)
            assertTrue("DREAMSCAPE dry gain lowered ($id: ${r["tel_dry_min"]})", d(r, "tel_dry_min") <= 0.30)
        }
        // Motion series (0.25 s windows): both signs on the body and high bands, ITD changes sign, DIRECTOR stays at 0.
        for (item in s.rows.map { it["item"] }.toSet()) {
            val rows = mot.rowsWhere { it["item"] == item && it["config"] == "dreamscape" }
            assertTrue("motion series present ($item)", rows.size >= 40)
            val itdB = rows.map { d(it, "itd_us") }
            val itdH = rows.map { d(it, "itd_high_us") }
            assertTrue("DREAMSCAPE body ITD crosses 0 on both sides ($item: ${"%.0f".format(itdB.min())}..${"%.0f".format(itdB.max())})", itdB.min() < -20.0 && itdB.max() > 20.0)
            // High-band ITD is smaller in calm passages (0.10 azimuth on calm_piano): require both signs
            // everywhere, and a real span (>= 40 us p2p) on average.
            assertTrue("DREAMSCAPE high ITD crosses 0 on both sides ($item: ${"%.0f".format(itdH.min())}..${"%.0f".format(itdH.max())})", itdH.min() < -8.0 && itdH.max() > 8.0)
            val dirItd = mot.rowsWhere { it["item"] == item && it["config"] == "director" }
            assertTrue("DIRECTOR applies no ITD ($item)", dirItd.all { d(it, "itd_us") == 0.0 && d(it, "itd_high_us") == 0.0 })
            val cinItd = mot.rowsWhere { it["item"] == item && it["config"] == "cinematic" }.map { abs(d(it, "itd_high_us")) }
            assertTrue("CINEMATIC applies a slow high-band ITD ($item: ${"%.0f".format(cinItd.maxOrNull() ?: 0.0)} us)", (cinItd.maxOrNull() ?: 0.0) >= 25.0)
        }
        val highSpans = s.rows.filter { it["item"] != null && it["config"] == "dreamscape" }.map { r ->
            val rows = mot.rowsWhere { it["item"] == r["item"] && it["config"] == "dreamscape" }.map { d(it, "itd_high_us") }
            rows.max() - rows.min()
        }
        assertTrue("DREAMSCAPE high-band ITD span >= 60 us p2p on average (${"%.0f".format(highSpans.average())} us)",
            highSpans.average() >= 60.0)
        // Relative identity: DREAMSCAPE is the widest and the most mobile of the three.
        assertTrue("DREAMSCAPE mean side gain > CINEMATIC (${"%.2f".format(mean(dre, "delta_side_pct"))} vs ${"%.2f".format(mean(cin, "delta_side_pct"))})",
            mean(dre, "delta_side_pct") > mean(cin, "delta_side_pct"))
        assertTrue("DREAMSCAPE mean side gain >= DIRECTOR + 1.0 pt (${"%.2f".format(mean(dre, "delta_side_pct"))} vs ${"%.2f".format(mean(dir, "delta_side_pct"))})",
            mean(dre, "delta_side_pct") >= mean(dir, "delta_side_pct") + 1.0)
        assertTrue("DREAMSCAPE mean swing >= CINEMATIC + 0.5 dB (${"%.1f".format(mean(dre, "bal_swing_db"))} vs ${"%.1f".format(mean(cin, "bal_swing_db"))})",
            mean(dre, "bal_swing_db") >= mean(cin, "bal_swing_db") + 0.5)
        assertTrue("DREAMSCAPE mean high swing >= DIRECTOR + 2.0 dB (${"%.1f".format(mean(dre, "bal_swing_hi_db"))} vs ${"%.1f".format(mean(dir, "bal_swing_hi_db"))})",
            mean(dre, "bal_swing_hi_db") >= mean(dir, "bal_swing_hi_db") + 2.0)
        assertTrue("DREAMSCAPE body ITD >= CINEMATIC body ITD on average (${"%.0f".format(mean(dre, "tel_itd_absmax_us"))} vs ${"%.0f".format(mean(cin, "tel_itd_absmax_us"))} us)",
            mean(dre, "tel_itd_absmax_us") >= mean(cin, "tel_itd_absmax_us") + 50.0)
    }

    @Test
    fun theThreeIdentitiesDifferInTheLevelMatchedResidual() {
        val modes = csv("ab_modes_v027.csv")
        assertEquals(14 * 17, modes.rows.size)
        val pairs = listOf("director" to "cinematic", "director" to "dreamscape", "cinematic" to "dreamscape")
        for ((a, b) in pairs) {
            val rows = modes.rowsWhere { it["pairA"] == a && it["pairB"] == b }
            assertEquals(14, rows.size)
            assertTrue("$a|$b differ on average (level-matched residual ${"%.1f".format(mean(rows, "resid_level_matched_db"))} dB <= -8 dB)",
                mean(rows, "resid_level_matched_db") <= -8.0)
            assertTrue("$a|$b frames differing by >= 1 dB stay rare on average (${"%.1f".format(mean(rows, "frames_matched_gt1db_pct"))} %)",
                mean(rows, "frames_matched_gt1db_pct") <= 8.0)
            val distinct = rows.count { d(it, "resid_level_matched_db") <= -5.5 }
            assertTrue("$a|$b differ by >= 5.5 dB (residual) on >= 12/14 items (measured $distinct)", distinct >= 12)
        }
        // Signature of each identity in the mode-to-mode deltas.
        val dc = modes.rowsWhere { it["pairA"] == "director" && it["pairB"] == "cinematic" }
        assertTrue("CINEMATIC > DIRECTOR: side ${"%.2f".format(mean(dc, "delta_side_pt"))} pt, swing ${"%.2f".format(mean(dc, "delta_bal_swing_db"))} dB, high swing ${"%.2f".format(mean(dc, "delta_bal_swing_hi_db"))} dB",
            mean(dc, "delta_side_pt") >= 0.4 && mean(dc, "delta_bal_swing_db") >= 1.0 && mean(dc, "delta_bal_swing_hi_db") >= 1.0)
        val dd = modes.rowsWhere { it["pairA"] == "director" && it["pairB"] == "dreamscape" }
        assertTrue("DREAMSCAPE > DIRECTOR: side ${"%.2f".format(mean(dd, "delta_side_pt"))} pt, swing ${"%.2f".format(mean(dd, "delta_bal_swing_db"))} dB",
            mean(dd, "delta_side_pt") >= mean(dc, "delta_side_pt") && mean(dd, "delta_bal_swing_db") >= mean(dc, "delta_bal_swing_db"))
        // Each SMART identity is a real change of the signal versus the original excerpt (unlike the
        // v0.26 DIRECTOR, which stayed almost transparent): raw residual > 0 dB on average.
        for (c in smart) {
            val rows = modes.rowsWhere { it["pairA"] == "original" && it["pairB"] == c }
            assertEquals(14, rows.size)
            assertTrue("original|$c really changes the signal (raw residual ${"%.1f".format(mean(rows, "resid_raw_db"))} dB > 0 dB)",
                mean(rows, "resid_raw_db") > 0.0)
        }
    }

    @Test
    fun analysisFilesAreConsistent() {
        val mot = csv("motion_v027.csv")
        assertTrue("motion series present (${mot.rows.size} rows)", mot.rows.size >= 8000)
        assertEquals(allConfigs.toSet(), mot.rows.map { it["config"] }.toSet())
        val wavDir = File(repoRoot(), "docs/measurements/v027/wav")
        val wavs = wavDir.listFiles { f -> f.name.endsWith(".wav") }?.map { it.name }?.toSet() ?: emptySet()
        assertEquals("22 WAV files (2 items × 11 configurations)", 22, wavs.size)
        for (cfg in allConfigs) {
            for (item in listOf("pop_voice_stereo", "calm_piano")) {
                assertTrue("WAV ${item}_$cfg.wav", wavs.contains("${item}_$cfg.wav"))
                val f = File(wavDir, "${item}_$cfg.wav")
                assertTrue("WAV ${f.name} is a 16-bit stereo 24 kHz file of > 0.5 MB", f.length() > 500_000)
            }
        }
        val perf = csv("performance_v027.csv")
        assertEquals(14 * 11, perf.rows.size)
        for (r in perf.rowsWhere { it["config"] != "original" }) {
            assertTrue("render time measured (${r["item"]}/${r["config"]}: ${r["render_us_per_block"]} us/block)",
                d(r, "render_us_per_block") > 0.0 && d(r, "realtime_x") > 1.0)
            assertTrue("blocks processed (${r["item"]}/${r["config"]})", d(r, "blocks") > 100.0)
        }
        // Real-time margin of the three SMART identities (JVM, single thread, 256-frame blocks).
        for (c in smart) {
            val rs = perf.rowsWhere { it["config"] == c }
            assertTrue("$c mean render time <= 400 us/block (${"%.1f".format(mean(rs, "render_us_per_block"))})", mean(rs, "render_us_per_block") <= 400.0)
            assertTrue("$c real-time margin >= 5x (${"%.1f".format(rs.minOf { d(it, "realtime_x") })})", rs.minOf { d(it, "realtime_x") } >= 5.0)
        }
    }
}
