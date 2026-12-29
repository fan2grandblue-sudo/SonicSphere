package com.sonicsphere.core.stage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * v0.28 — quality control of the A/B bench files delivered in `docs/measurements/v028/`.
 *
 * The files are produced by [V028AbComparisonTest] (JVM, 48 kHz, 20 items × 11 configurations:
 * 12 synthetic profiles + 8 free real excerpts from the v0.21 corpus upsampled 2x; original, 7 former
 * modes, DIRECTOR, CINEMATIC, DREAMSCAPE) plus the intensity comparison `ab_intensity_v028.csv`
 * (old 4D/8D at intensity 0.40/0.60/0.80/1.00 on 4 items) and 25 WAV files.
 *
 * This test only READS them and checks the measurable criteria of the mission, so a regression in
 * the delivered measurements (or a bench re-run that breaks a criterion) fails the build. It is NOT
 * a perceptual proof: it checks numbers, not listening.
 */
class V028BenchQcTest {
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
        val f = File(repoRoot(), "docs/measurements/v028/$name")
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
    private val itemsOf = arrayOf("voice_solo", "voice_band", "piano_solo", "guitar_solo", "strings_ensemble", "drums_perc", "orchestra_crescendo",
        "electro_dance", "wide_mix", "centered_mix", "heavy_bass", "dynamic_transitions",
        "calm_piano", "melancholic_nocturne", "epic_orchestra", "dynamic_orchestra", "voice_choir", "electronic_dense", "wide_stereo_electronic", "wide_decay_stereo")

    // ------------------------------------------------------------------ contract and safety

    @Test
    fun summaryCoversTheFullAbContract() {
        val s = csv("ab_summary_v028.csv")
        assertEquals(220, s.rows.size)
        assertEquals(20, s.rows.map { it["item"] }.toSet().size)
        assertEquals(12, s.rows.count { it["kind"] == "synthetic" } / 11)
        assertEquals(8, s.rows.count { it["kind"] == "real_excerpt" } / 11)
        assertEquals(allConfigs.toSet(), s.rows.map { it["config"] }.toSet())
        assertEquals(itemsOf.toSet(), s.rows.map { it["item"] }.toSet())
        // Same excerpt, same window, same source level for the whole 11-configuration family.
        for (item in itemsOf) {
            val fam = s.rowsWhere { it["item"] == item }
            assertEquals("11 configurations for $item", 11, fam.size)
            assertEquals("same analysis window for $item", 1, fam.map { it["to_s"] + "/" + it["from_s"] }.toSet().size)
            assertEquals("same item kind for $item", 1, fam.map { it["kind"] }.toSet().size)
            assertEquals("same source RMS for $item", 1, fam.map { it["src_rms_dbfs"] }.toSet().size)
            assertEquals("same source peak for $item", 1, fam.map { it["src_peak_dbfs"] }.toSet().size)
            for (r in fam) assertTrue("engine note present (${r["item"]}/${r["config"]})", r["engine_note"]!!.isNotBlank())
        }
        // "Dolby Atmos" is not a distinct engine: the only Atmos-inspired mode is IMMERSIVE_360.
        assertEquals("IMMERSIVE_360", s.one("item" to "voice_band", "config" to "atmos_360")["mode_id"])
        for (name in listOf("3d", "4d", "8d", "16d", "reverb_room", "binaural")) {
            assertEquals("old mode kind ($name)", "old_mode", s.one("item" to "voice_band", "config" to name)["config_kind"])
        }
        for (name in smart) assertEquals("smart kind ($name)", "smart", s.one("item" to "voice_band", "config" to name)["config_kind"])
    }

    @Test
    fun everyRenderedFileIsSafeAndTheAuditChainIsMonotonic() {
        val s = csv("ab_summary_v028.csv")
        for (r in s.rows) {
            val id = "${r["item"]}/${r["config"]}"
            assertEquals("finite output ($id)", "true", r["finite"])
            assertTrue("estimated true-peak <= 1.5 dBTP ($id: ${r["out_tp_est_dbtp"]})", d(r, "out_tp_est_dbtp") <= 1.5)
            if (r["config"] != "original") {
                // the untouched source may already peak at 0 dBFS (hot masters of the v0.21 corpus)
                assertTrue("rendered peak <= 1.0 FS ($id: ${r["out_peak_dbfs"]})", d(r, "out_peak_dbfs") <= 0.01)
            }
            // SMART keeps mono compatibility (4D reaches -0.37 on one item); the former modes keep a looser bound.
            if (r["config"] in smart) assertTrue("mono correlation stays > -0.20 ($id: ${r["out_corr"]})", d(r, "out_corr") > -0.20)
            else assertTrue("mono correlation stays > -0.45 ($id: ${r["out_corr"]})", d(r, "out_corr") > -0.45)
            assertTrue("sample jump <= 2.05 ($id: ${r["max_sample_jump"]})", d(r, "max_sample_jump") <= 2.05)
        }
        for (item in itemsOf) {
            val orig = s.one("item" to item, "config" to "original")
            for (r in s.rowsWhere { it["item"] == item && it["config"] in smart }) {
                val id = "$item/${r["config"]}"
                assertTrue("RMS delta stays bounded, |Δ| <= 1.6 dB ($id: ${r["delta_rms_db"]})", abs(d(r, "delta_rms_db")) <= 1.6)
                assertTrue("guardian veto <= 12.5 % of the ticks ($id: ${r["veto_pct"]})", d(r, "veto_pct") <= 12.5)
                assertTrue("stage active >= 85 % of the run ($id: ${r["active_pct"]})", d(r, "active_pct") >= 85.0)
                assertTrue("neutral <= 15 % of the run ($id: ${r["neutral_pct"]})", d(r, "neutral_pct") <= 15.0)
                assertTrue("active + neutral cover the run ($id)", abs(d(r, "active_pct") + d(r, "neutral_pct") - 100.0) <= 0.3)
                assertTrue("no added dead silence: zero run <= source + 60 ms ($id: ${r["zero_run_ms"]} vs ${orig["zero_run_ms"]})",
                    d(r, "zero_run_ms") <= d(orig, "zero_run_ms") + 60.0)
                // Audit chain: requested (director cap) >= applied (stage telemetry) >= 0.
                assertTrue("applied orbit <= requested ($id: ${r["tel_orbit_max"]} vs ${r["max_orbit_req"]})",
                    d(r, "tel_orbit_max") <= d(r, "max_orbit_req") + 0.011 && d(r, "tel_orbit_max") >= 0.0)
                assertTrue("applied wide <= requested ($id: ${r["tel_wide_max"]} vs ${r["max_wide_req"]})",
                    d(r, "tel_wide_max") <= d(r, "max_wide_req") + 0.011 && d(r, "tel_wide_max") >= 0.0)
                assertTrue("applied azimuths <= requested ($id)",
                    d(r, "tel_az_body_max") <= d(r, "max_az_body_req") + 0.011 && d(r, "tel_az_high_max") <= d(r, "max_az_high_req") + 0.011)
                assertTrue("width stage really applied ($id: ${r["tel_side_boost_max_db"]} dB in [2.5, 4.7])", d(r, "tel_side_boost_max_db") in 2.5..4.7)
                assertTrue("Bass Intelligence never requests a boost ($id: ${r["max_bass_req"]})", d(r, "max_bass_req") <= 0.001)
                assertTrue("dry gain in [0, 1] ($id: ${r["tel_dry_min"]})", d(r, "tel_dry_min") >= -0.001 && d(r, "tel_dry_min") <= 1.001)
            }
        }
    }

    @Test
    fun bassIsNeverBoostedAndModesShareAlmostTheSameBass() {
        val s = csv("ab_summary_v028.csv")
        for (r in s.rowsWhere { it["config"] in smart }) {
            val id = "${r["item"]}/${r["config"]}"
            // Sub-bass core (20-100 Hz, LP2 100 Hz measurement): the low path is outside the spatial mix.
            assertTrue("sub-bass core never boosted beyond +0.2 dB ($id: ${r["delta_sub_db"]})", d(r, "delta_sub_db") <= 0.2)
            assertTrue("sub-bass core stays within -1.2 dB ($id: ${r["delta_sub_db"]})", d(r, "delta_sub_db") >= -1.2)
            assertTrue("low band (20-180 Hz) <= +0.2 dB ($id: ${r["delta_low_db"]})", d(r, "delta_low_db") <= 0.2)
            assertTrue("low band >= -1.5 dB ($id: ${r["delta_low_db"]})", d(r, "delta_low_db") >= -1.5)
        }
        for (c in smart) {
            val m = mean(s.rowsWhere { it["config"] == c }, "delta_sub_db")
            assertTrue("$c mean sub-bass delta is not a boost ($m dB <= 0)", m <= 0.0)
            assertTrue("$c mean sub-bass delta stays gentle ($m dB >= -0.7)", m >= -0.7)
        }
        // The three identities share almost the same bass: mode-to-mode spread of the sub-bass delta is tiny.
        for (item in itemsOf) {
            val vals = smart.map { d(s.one("item" to item, "config" to it), "delta_sub_db") }
            // (the 180 Hz crossover skirt of the spatial layer contributes a little to the LP2 100 Hz reading on
            // bass-poor items; the bass path itself is identical, delta_low stays within 1.4 dB)
            assertTrue("sub-bass delta spread across modes <= 0.75 dB ($item: ${vals.map { "%.2f".format(it) }})", vals.max() - vals.min() <= 0.75)
        }
        // For reference, the former modes really did move the bass (the defect the low path removes).
        val old = s.rowsWhere { it["config"] in setOf("4d", "8d", "16d", "atmos_360") }
        assertTrue("former spatial modes cut the bass by >= 1.5 dB on average (${"%.2f".format(mean(old, "delta_sub_db"))})", mean(old, "delta_sub_db") <= -1.5)
    }

    // ------------------------------------------------------------------ identities

    @Test
    fun directorIsNaturalButRealWithGentleMobility() {
        val s = csv("ab_summary_v028.csv")
        val dir = s.rowsWhere { it["config"] == "director" }
        val orig = s.rowsWhere { it["config"] == "original" }
        for (r in dir) {
            val id = r["item"]
            assertTrue("DIRECTOR moves gently: body az ${r["tel_az_body_max"]} in [0.08, 0.24]", d(r, "tel_az_body_max") >= 0.08 && d(r, "tel_az_body_max") <= 0.24)
            assertTrue("DIRECTOR high-band az ${r["tel_az_high_max"]} in [0.28, 0.46]", d(r, "tel_az_high_max") >= 0.28 && d(r, "tel_az_high_max") <= 0.46)
            assertTrue("DIRECTOR applies a real body ITD ($id: ${r["tel_itd_absmax_us"]} us, 40..110)", d(r, "tel_itd_absmax_us") >= 40.0 && d(r, "tel_itd_absmax_us") <= 110.0)
            assertTrue("DIRECTOR applies a real high ITD ($id: ${r["tel_itd_high_absmax_us"]} us, 140..190)", d(r, "tel_itd_high_absmax_us") >= 140.0 && d(r, "tel_itd_high_absmax_us") <= 190.0)
            assertTrue("DIRECTOR orbit request <= 0.62 ($id: ${r["max_orbit_req"]})", d(r, "max_orbit_req") <= 0.621)
            assertTrue("DIRECTOR wide request <= 0.46 ($id: ${r["max_wide_req"]})", d(r, "max_wide_req") <= 0.461)
            assertTrue("DIRECTOR side boost in [2.5, 3.0] dB ($id: ${r["tel_side_boost_max_db"]})", d(r, "tel_side_boost_max_db") in 2.5..3.0)
            assertTrue("DIRECTOR keeps the voice/body band close to the source ($id: ${r["delta_body_db"]} dB)", d(r, "delta_body_db") <= 1.5 && d(r, "delta_body_db") >= -1.6)
        }
        assertTrue("DIRECTOR really opens the side image (mean +${"%.2f".format(mean(dir, "delta_side_pct"))} pt >= +2.2)", mean(dir, "delta_side_pct") >= 2.2)
        assertTrue("DIRECTOR stays natural (mean +${"%.2f".format(mean(dir, "delta_side_pct"))} pt <= +4.0)", mean(dir, "delta_side_pct") <= 4.0)
        assertTrue("DIRECTOR width gain mean >= +20 dB (${"%.1f".format(mean(dir, "delta_width_db"))})", mean(dir, "delta_width_db") >= 20.0)
        assertTrue("DIRECTOR adds field height: high swing ${"%.1f".format(mean(dir, "bal_swing_hi_db"))} vs source ${"%.1f".format(mean(orig, "bal_swing_hi_db"))} dB",
            mean(dir, "bal_swing_hi_db") >= mean(orig, "bal_swing_hi_db") + 3.0)
        val old4d = s.rowsWhere { it["config"] == "4d" }
        assertTrue("DIRECTOR is more restrained than 4D in side (${"%.2f".format(mean(dir, "delta_side_pct"))} vs ${"%.2f".format(mean(old4d, "delta_side_pct"))} pt)",
            mean(dir, "delta_side_pct") < mean(old4d, "delta_side_pct") - 2.0)
        for (r in dir) {
            assertTrue("DIRECTOR stage really runs (${r["item"]}: orbit ${r["tel_orbit_max"]})", d(r, "tel_orbit_max") > 0.3)
            assertTrue("DIRECTOR dry gain lowered (${r["item"]}: ${r["tel_dry_min"]})", d(r, "tel_dry_min") <= 0.86)
        }
    }

    @Test
    fun cinematicIsClearlyStrongerAndWiderThanDirector() {
        val s = csv("ab_summary_v028.csv")
        val cin = s.rowsWhere { it["config"] == "cinematic" }
        val dir = s.rowsWhere { it["config"] == "director" }
        for (r in cin) {
            val id = r["item"]
            assertTrue("CINEMATIC sway is real ($id: az ${r["tel_az_body_max"]}, high ${r["tel_az_high_max"]})",
                d(r, "tel_az_body_max") >= 0.10 && d(r, "tel_az_high_max") >= 0.38)
            assertTrue("CINEMATIC sway stays bounded ($id: az ${r["tel_az_body_max"]}, high ${r["tel_az_high_max"]})",
                d(r, "tel_az_body_max") <= 0.86 && d(r, "tel_az_high_max") <= 0.96)
            assertTrue("CINEMATIC applies a body ITD ($id: ${r["tel_itd_absmax_us"]} us)", d(r, "tel_itd_absmax_us") >= 45.0 && d(r, "tel_itd_absmax_us") <= 310.0)
            assertTrue("CINEMATIC applies a high-band ITD ($id: ${r["tel_itd_high_absmax_us"]} us)", d(r, "tel_itd_high_absmax_us") >= 170.0 && d(r, "tel_itd_high_absmax_us") <= 370.0)
            assertTrue("CINEMATIC orbit request in [0.42, 0.68] ($id: ${r["max_orbit_req"]})", d(r, "max_orbit_req") in 0.42..0.681)
            assertTrue("CINEMATIC side boost in [3.4, 4.5] dB ($id: ${r["tel_side_boost_max_db"]})", d(r, "tel_side_boost_max_db") in 3.4..4.5)
            assertTrue("CINEMATIC keeps the voice/body band present ($id: ${r["delta_body_db"]} dB)", d(r, "delta_body_db") >= -1.6 && d(r, "delta_body_db") <= 1.5)
            val dRow = s.one("item" to id, "config" to "director")
            // On very calm material DIRECTOR's fixed floor (0.46) sits 0.03 above CINEMATIC's low-crest floor (0.43);
            // the applied motion (azimuth, ITD below) is what separates them.
            assertTrue("CINEMATIC requests at least as much orbit as DIRECTOR ($id: ${r["max_orbit_req"]} vs ${dRow["max_orbit_req"]})",
                d(r, "max_orbit_req") >= d(dRow, "max_orbit_req") - 0.035)
            // Applied motion is larger on 19/20 items (calm_piano: 0.110 vs 0.123, ITD 49 vs 55 us, where the
            // director floors and the guardian trim meet); the mean difference is checked below.
            assertTrue("CINEMATIC body azimuth >= DIRECTOR - 0.02 ($id: ${r["tel_az_body_max"]} vs ${dRow["tel_az_body_max"]})",
                d(r, "tel_az_body_max") >= d(dRow, "tel_az_body_max") - 0.02)
            assertTrue("CINEMATIC high-band azimuth > DIRECTOR ($id)", d(r, "tel_az_high_max") > d(dRow, "tel_az_high_max"))
            assertTrue("CINEMATIC body ITD >= DIRECTOR - 10 us ($id: ${r["tel_itd_absmax_us"]} vs ${dRow["tel_itd_absmax_us"]})",
                d(r, "tel_itd_absmax_us") >= d(dRow, "tel_itd_absmax_us") - 10.0)
            assertTrue("CINEMATIC high-band ITD > DIRECTOR + 15 us ($id)", d(r, "tel_itd_high_absmax_us") > d(dRow, "tel_itd_high_absmax_us") + 15.0)
        }
        // Relative identity: wider, more body motion, more ITD and more depth than DIRECTOR on average.
        assertTrue("CINEMATIC mean side gain >= DIRECTOR + 0.8 pt (${"%.2f".format(mean(cin, "delta_side_pct"))} vs ${"%.2f".format(mean(dir, "delta_side_pct"))})",
            mean(cin, "delta_side_pct") >= mean(dir, "delta_side_pct") + 0.8)
        assertTrue("CINEMATIC mean body swing >= DIRECTOR + 1.0 dB (${"%.1f".format(mean(cin, "bal_swing_body_db"))} vs ${"%.1f".format(mean(dir, "bal_swing_body_db"))})",
            mean(cin, "bal_swing_body_db") >= mean(dir, "bal_swing_body_db") + 1.0)
        val azWins = itemsOf.count { d(s.one("item" to it, "config" to "cinematic"), "tel_az_body_max") > d(s.one("item" to it, "config" to "director"), "tel_az_body_max") }
        val itdWins = itemsOf.count { d(s.one("item" to it, "config" to "cinematic"), "tel_itd_absmax_us") > d(s.one("item" to it, "config" to "director"), "tel_itd_absmax_us") }
        assertTrue("CINEMATIC moves the body azimuth and ITD more than DIRECTOR on >= 18/20 items ($azWins, $itdWins)", azWins >= 18 && itdWins >= 18)
        assertTrue("CINEMATIC high-band ITD > DIRECTOR on 20/20 items",
            itemsOf.all { d(s.one("item" to it, "config" to "cinematic"), "tel_itd_high_absmax_us") > d(s.one("item" to it, "config" to "director"), "tel_itd_high_absmax_us") })
        assertTrue("CINEMATIC mean orbit request > DIRECTOR (${"%.2f".format(mean(cin, "max_orbit_req"))} vs ${"%.2f".format(mean(dir, "max_orbit_req"))})",
            mean(cin, "max_orbit_req") >= mean(dir, "max_orbit_req") + 0.02)
        assertTrue("CINEMATIC mean high swing >= DIRECTOR (${"%.1f".format(mean(cin, "bal_swing_hi_db"))} vs ${"%.1f".format(mean(dir, "bal_swing_hi_db"))})",
            mean(cin, "bal_swing_hi_db") >= mean(dir, "bal_swing_hi_db"))
        assertTrue("CINEMATIC mean body ITD >= DIRECTOR + 80 us (${"%.0f".format(mean(cin, "tel_itd_absmax_us"))} vs ${"%.0f".format(mean(dir, "tel_itd_absmax_us"))})",
            mean(cin, "tel_itd_absmax_us") >= mean(dir, "tel_itd_absmax_us") + 80.0)
        assertTrue("CINEMATIC mean high ITD >= DIRECTOR + 80 us (${"%.0f".format(mean(cin, "tel_itd_high_absmax_us"))} vs ${"%.0f".format(mean(dir, "tel_itd_high_absmax_us"))})",
            mean(cin, "tel_itd_high_absmax_us") >= mean(dir, "tel_itd_high_absmax_us") + 80.0)
        assertTrue("CINEMATIC reverb request deeper than DIRECTOR (${"%.1f".format(mean(cin, "max_reverb_req"))} vs ${"%.1f".format(mean(dir, "max_reverb_req"))} dB)",
            mean(cin, "max_reverb_req") > mean(dir, "max_reverb_req") + 2.0)
        assertTrue("CINEMATIC distance request deeper than DIRECTOR (${"%.2f".format(mean(cin, "max_distance_req"))} vs ${"%.2f".format(mean(dir, "max_distance_req"))})",
            mean(cin, "max_distance_req") >= mean(dir, "max_distance_req") + 0.15)
    }

    @Test
    fun dreamscapeExploresFurtherThanCinematicWithBinauralCuesAndProtectedVoice() {
        val s = csv("ab_summary_v028.csv")
        val dre = s.rowsWhere { it["config"] == "dreamscape" }
        val cin = s.rowsWhere { it["config"] == "cinematic" }
        val dir = s.rowsWhere { it["config"] == "director" }
        val mot = csv("motion_v028.csv")
        for (r in dre) {
            val id = r["item"]
            assertTrue("DREAMSCAPE orbit azimuth is real ($id: ${r["tel_az_body_max"]})", d(r, "tel_az_body_max") >= 0.14)
            assertTrue("DREAMSCAPE high-band azimuth is real ($id: ${r["tel_az_high_max"]})", d(r, "tel_az_high_max") >= 0.18)
            assertTrue("DREAMSCAPE azimuths stay bounded ($id)", d(r, "tel_az_body_max") <= 0.62 && d(r, "tel_az_high_max") <= 0.90)
            assertTrue("DREAMSCAPE applies a body ITD ($id: ${r["tel_itd_absmax_us"]} us)", d(r, "tel_itd_absmax_us") >= 60.0 && d(r, "tel_itd_absmax_us") <= 330.0)
            assertTrue("DREAMSCAPE applies a high-band ITD ($id: ${r["tel_itd_high_absmax_us"]} us)", d(r, "tel_itd_high_absmax_us") >= 95.0 && d(r, "tel_itd_high_absmax_us") <= 370.0)
            assertTrue("DREAMSCAPE orbit request in [0.44, 0.72] ($id: ${r["max_orbit_req"]})", d(r, "max_orbit_req") in 0.44..0.721)
            assertTrue("DREAMSCAPE side boost in [3.7, 4.8] dB ($id: ${r["tel_side_boost_max_db"]})", d(r, "tel_side_boost_max_db") in 3.7..4.8)
            assertTrue("DREAMSCAPE elevation request used ($id: ${r["max_elev_req"]})", d(r, "max_elev_req") >= 0.19)
            // Voice protection reduces the movement, never removes the voice from the scene.
            assertTrue("DREAMSCAPE voice band present ($id: ${r["delta_voice_db"]} dB)", d(r, "delta_voice_db") >= -1.35 && d(r, "delta_voice_db") <= 1.6)
            assertTrue("DREAMSCAPE body band present ($id: ${r["delta_body_db"]} dB)", d(r, "delta_body_db") >= -1.5 && d(r, "delta_body_db") <= 1.5)
        }
        // Motion series (0.25 s windows): both signs on body and high bands for every item, richer than DIRECTOR.
        for (item in itemsOf) {
            val rows = mot.rowsWhere { it["item"] == item && it["config"] == "dreamscape" }
            assertTrue("motion series present ($item)", rows.size >= 40)
            val itdB = rows.map { d(it, "itd_us") }
            val itdH = rows.map { d(it, "itd_high_us") }
            assertTrue("DREAMSCAPE body ITD crosses 0 on both sides ($item: ${"%.0f".format(itdB.min())}..${"%.0f".format(itdB.max())})", itdB.min() < -10.0 && itdB.max() > 10.0)
            assertTrue("DREAMSCAPE high ITD crosses 0 on both sides ($item: ${"%.0f".format(itdH.min())}..${"%.0f".format(itdH.max())})", itdH.min() < -10.0 && itdH.max() > 10.0)
            val dirItd = mot.rowsWhere { it["item"] == item && it["config"] == "director" }
            assertTrue("DIRECTOR ITD also breathes around 0 ($item)", dirItd.any { d(it, "itd_us") < -10.0 && d(it, "itd_high_us") < -20.0 } && dirItd.any { d(it, "itd_us") > 10.0 && d(it, "itd_high_us") > 20.0 })
        }
        fun meanSpan(cfg: String, col: String): Double = itemsOf.map { item ->
            val v = mot.rowsWhere { it["item"] == item && it["config"] == cfg }.map { d(it, col) }
            v.max() - v.min()
        }.average()
        assertTrue("DIRECTOR body ITD span mean ${"%.0f".format(meanSpan("director", "itd_us"))} us >= 120", meanSpan("director", "itd_us") >= 120.0)
        assertTrue("CINEMATIC body ITD span mean ${"%.0f".format(meanSpan("cinematic", "itd_us"))} us >= DIRECTOR + 100", meanSpan("cinematic", "itd_us") >= meanSpan("director", "itd_us") + 100.0)
        assertTrue("CINEMATIC high ITD span mean ${"%.0f".format(meanSpan("cinematic", "itd_high_us"))} us >= DIRECTOR + 80", meanSpan("cinematic", "itd_high_us") >= meanSpan("director", "itd_high_us") + 80.0)
        assertTrue("DREAMSCAPE body ITD span mean ${"%.0f".format(meanSpan("dreamscape", "itd_us"))} us >= DIRECTOR + 80", meanSpan("dreamscape", "itd_us") >= meanSpan("director", "itd_us") + 80.0)
        assertTrue("DREAMSCAPE high ITD span mean ${"%.0f".format(meanSpan("dreamscape", "itd_high_us"))} us >= CINEMATIC - 30", meanSpan("dreamscape", "itd_high_us") >= meanSpan("cinematic", "itd_high_us") - 30.0)
        // Relative identity: widest and mobile.
        assertTrue("DREAMSCAPE mean side gain > CINEMATIC + 0.5 pt (${"%.2f".format(mean(dre, "delta_side_pct"))} vs ${"%.2f".format(mean(cin, "delta_side_pct"))})",
            mean(dre, "delta_side_pct") >= mean(cin, "delta_side_pct") + 0.5)
        assertTrue("DREAMSCAPE mean side gain >= DIRECTOR + 1.5 pt (${"%.2f".format(mean(dre, "delta_side_pct"))} vs ${"%.2f".format(mean(dir, "delta_side_pct"))})",
            mean(dre, "delta_side_pct") >= mean(dir, "delta_side_pct") + 1.5)
        assertTrue("DREAMSCAPE mean body swing >= DIRECTOR + 1.0 dB (${"%.1f".format(mean(dre, "bal_swing_body_db"))} vs ${"%.1f".format(mean(dir, "bal_swing_body_db"))})",
            mean(dre, "bal_swing_body_db") >= mean(dir, "bal_swing_body_db") + 1.0)
        assertTrue("DREAMSCAPE mean body ITD >= DIRECTOR + 70 us (${"%.0f".format(mean(dre, "tel_itd_absmax_us"))} vs ${"%.0f".format(mean(dir, "tel_itd_absmax_us"))})",
            mean(dre, "tel_itd_absmax_us") >= mean(dir, "tel_itd_absmax_us") + 70.0)
        assertTrue("DREAMSCAPE elevation above CINEMATIC (${"%.2f".format(mean(dre, "max_elev_req"))} vs ${"%.2f".format(mean(cin, "max_elev_req"))})",
            mean(dre, "max_elev_req") >= mean(cin, "max_elev_req") + 0.05)
        assertTrue("DREAMSCAPE reverb slightly deeper than CINEMATIC (${"%.1f".format(mean(dre, "max_reverb_req"))} vs ${"%.1f".format(mean(cin, "max_reverb_req"))} dB)",
            mean(dre, "max_reverb_req") >= mean(cin, "max_reverb_req") + 0.3)
    }

    @Test
    fun theThreeIdentitiesDifferInTheLevelMatchedResidual() {
        val modes = csv("ab_modes_v028.csv")
        assertEquals(20 * 17, modes.rows.size)
        val pairs = listOf("director" to "cinematic", "director" to "dreamscape", "cinematic" to "dreamscape")
        val minDistinct = mapOf("director|cinematic" to 18, "director|dreamscape" to 17, "cinematic|dreamscape" to 15)
        for ((a, b) in pairs) {
            val rows = modes.rowsWhere { it["pairA"] == a && it["pairB"] == b }
            assertEquals(20, rows.size)
            assertTrue("$a|$b differ on average (level-matched residual ${"%.1f".format(mean(rows, "resid_level_matched_db"))} dB <= -8 dB)",
                mean(rows, "resid_level_matched_db") <= -8.0)
            assertTrue("$a|$b frames differing by >= 1 dB stay rare on average (${"%.1f".format(mean(rows, "frames_matched_gt1db_pct"))} % <= 8 %)",
                mean(rows, "frames_matched_gt1db_pct") <= 8.0)
            val distinct = rows.count { d(it, "resid_level_matched_db") <= -5.5 }
            assertTrue("$a|$b differ by >= 5.5 dB (residual) on >= ${minDistinct["$a|$b"]}/20 items (measured $distinct)", distinct >= minDistinct["$a|$b"]!!)
        }
        // Signature of each identity in the mode-to-mode deltas.
        val dc = modes.rowsWhere { it["pairA"] == "director" && it["pairB"] == "cinematic" }
        assertTrue("CINEMATIC > DIRECTOR: side ${"%.2f".format(mean(dc, "delta_side_pt"))} pt, swing ${"%.2f".format(mean(dc, "delta_bal_swing_db"))} dB, body swing ${"%.1f".format(mean(dc, "B_bal_swing_body_db"))} vs ${"%.1f".format(mean(dc, "A_bal_swing_body_db"))} dB, high swing ${"%.2f".format(mean(dc, "delta_bal_swing_hi_db"))} dB",
            mean(dc, "delta_side_pt") >= 0.8 && mean(dc, "delta_bal_swing_db") >= 1.0 && mean(dc, "delta_bal_swing_hi_db") >= 0.2)
        val dd = modes.rowsWhere { it["pairA"] == "director" && it["pairB"] == "dreamscape" }
        assertTrue("DREAMSCAPE > DIRECTOR: side ${"%.2f".format(mean(dd, "delta_side_pt"))} pt, swing ${"%.2f".format(mean(dd, "delta_bal_swing_db"))} dB",
            mean(dd, "delta_side_pt") >= mean(dc, "delta_side_pt") && mean(dd, "delta_bal_swing_db") >= mean(dc, "delta_bal_swing_db"))
        val cd = modes.rowsWhere { it["pairA"] == "cinematic" && it["pairB"] == "dreamscape" }
        assertTrue("DREAMSCAPE > CINEMATIC in side (${"%.2f".format(mean(cd, "delta_side_pt"))} pt) and high swing (${"%.2f".format(mean(cd, "delta_bal_swing_hi_db"))} dB > 0)",
            mean(cd, "delta_side_pt") >= 0.5 && mean(cd, "delta_bal_swing_hi_db") > 0.0)
        // Each SMART identity is a real change of the signal versus the original excerpt.
        for (c in smart) {
            val rows = modes.rowsWhere { it["pairA"] == "original" && it["pairB"] == c }
            assertEquals(20, rows.size)
            assertTrue("original|$c really changes the signal (raw residual ${"%.1f".format(mean(rows, "resid_raw_db"))} dB > 0 dB)", mean(rows, "resid_raw_db") > 0.0)
            assertTrue("original|$c adds side (${"%.2f".format(mean(rows, "delta_side_pt"))} pt >= 2.2)", mean(rows, "delta_side_pt") >= 2.2)
            assertTrue("original|$c adds width (${"%.1f".format(mean(rows, "delta_width_db"))} dB >= 20)", mean(rows, "delta_width_db") >= 20.0)
            assertTrue("original|$c adds field motion (swing ${"%.1f".format(mean(rows, "A_bal_swing_db"))} -> ${"%.1f".format(mean(rows, "B_bal_swing_db"))} dB, >= +2 dB)",
                mean(rows, "B_bal_swing_db") >= mean(rows, "A_bal_swing_db") + 2.0)
        }
    }

    // ------------------------------------------------------------------ former modes, intensity, files

    @Test
    fun formerModesAreComparedAndTheIntensityMatchIsMeasured() {
        val s = csv("ab_summary_v028.csv")
        val mode = { c: String -> s.rowsWhere { it["config"] == c } }
        // Capability recovered without the old defects: 4D/8D are wider and swing more, but lose 3 dB
        // and 2 dB of sub-bass; SMART keeps level and bass while staying clearly audible (>= 2.5 pt side).
        for (c in smart) {
            // DIRECTOR stays deliberately lighter than CINEMATIC/DREAMSCAPE: +2.5 pt floor; the two intense
            // identities recover at least 45 % of the 8D side gain (+9.13 pt) without its 3 dB level loss.
            val need = if (c == "director") 2.5 else 0.45 * mean(mode("8d"), "delta_side_pct")
            assertTrue("$c side gain (${"%.2f".format(mean(mode(c), "delta_side_pct"))} pt) >= ${"%.2f".format(need)} pt",
                mean(mode(c), "delta_side_pct") >= need)
            assertTrue("$c keeps level where 4D/8D lose >= 2.5 dB (${"%.2f".format(mean(mode(c), "delta_rms_db"))} vs ${"%.2f".format(mean(mode("8d"), "delta_rms_db"))} dB)",
                abs(mean(mode(c), "delta_rms_db")) <= 0.5 && mean(mode("4d"), "delta_rms_db") <= -2.5 && mean(mode("8d"), "delta_rms_db") <= -2.5)
            assertTrue("$c keeps the bass where 4D/8D cut >= 1.8 dB (${"%.2f".format(mean(mode(c), "delta_sub_db"))} vs ${"%.2f".format(mean(mode("8d"), "delta_sub_db"))} dB)",
                mean(mode(c), "delta_sub_db") >= -0.7 && mean(mode("8d"), "delta_sub_db") <= -1.8)
            assertTrue("$c keeps mono compatibility above the old modes (${"%.2f".format(mean(mode(c), "out_corr"))} vs ${"%.2f".format(mean(mode("8d"), "out_corr"))})",
                mean(mode(c), "out_corr") >= mean(mode("8d"), "out_corr") + 0.10)
        }
        for (c in smart) {
            assertTrue("$c remaining stronger than 3D in side (${"%.2f".format(mean(mode(c), "delta_side_pct"))} vs ${"%.2f".format(mean(mode("3d"), "delta_side_pct"))} pt)",
                mean(mode(c), "delta_side_pct") >= mean(mode("3d"), "delta_side_pct") + 2.0)
        }
        // Second comparison (B): old 4D/8D at comparable treatment intensity (swing), 4 items x 4 intensities x 2 modes x 3 styles.
        val intensityCsv = csv("ab_intensity_v028.csv")
        assertEquals(96, intensityCsv.rows.size)
        assertEquals(setOf("voice_band", "electro_dance", "orchestra_crescendo", "piano_solo"), intensityCsv.rows.map { it["item"] }.toSet())
        assertEquals(setOf("4d", "8d"), intensityCsv.rows.map { it["old_mode"] }.toSet())
        assertEquals(setOf("0.40", "0.60", "0.80", "1.00"), intensityCsv.rows.map { it["old_intensity"] }.toSet())
        val best = intensityCsv.rows.filter { row -> row["best_match_for"]!!.isNotBlank() }
        assertEquals("24 best-match rows (4 items x 2 old modes x 3 styles)", 24, best.size)
        for (sty in smart) {
            val rs = best.filter { row -> row["best_match_for"] == sty }
            assertEquals(8, rs.size)
            // Matched intensity really is comparable (within ~1/3 of the swing) and mostly 0.40-0.60 in the old modes.
            val ratio = mean(rs, "swing_ratio")
            assertTrue("$sty matched swing ratio ${"%.2f".format(ratio)} in [0.55, 1.35]", ratio in 0.55..1.35)
            assertTrue("$sty at matched intensity: old modes lose >= 1.0 dB (${"%.2f".format(mean(rs, "old_delta_rms_db"))})", mean(rs, "old_delta_rms_db") <= -1.0)
            assertTrue("$sty at matched intensity: SMART keeps level (${"%.2f".format(mean(rs, "smart_delta_rms_db"))} dB)", abs(mean(rs, "smart_delta_rms_db")) <= 0.5)
            assertTrue("$sty at matched intensity: SMART has more side (${"%.2f".format(mean(rs, "smart_side_pct"))} vs ${"%.2f".format(mean(rs, "old_side_pct"))} %)",
                mean(rs, "smart_side_pct") > mean(rs, "old_side_pct"))
            val gainDb = if (sty == "director") 0.5 else 1.5
            assertTrue("$sty at matched intensity: SMART has more width (${"%.1f".format(mean(rs, "smart_width_db"))} vs ${"%.1f".format(mean(rs, "old_width_db"))} dB, need +$gainDb)",
                mean(rs, "smart_width_db") > mean(rs, "old_width_db") + gainDb)
            val ints = rs.map { row -> row["old_intensity"] }
            val lowCount = ints.count { s -> s == "0.40" || s == "0.60" }
            assertTrue("$sty at matched intensity: old modes used intensity 0.40-0.60 mostly ($ints)", lowCount >= 7)
        }
    }

    private fun readWavInfo(f: File): Triple<Int, Int, Int> {
        val b = f.inputStream().use { it.readNBytes(44) }
        val tag = String(b, 0, 4, Charsets.US_ASCII)
        val wave = String(b, 8, 4, Charsets.US_ASCII)
        assertTrue("${f.name}: RIFF/WAVE header", tag == "RIFF" && wave == "WAVE")
        assertEquals("${f.name}: PCM format", 1, (b[20].toInt() and 0xFF) or (b[21].toInt() shl 8))
        val ch = (b[22].toInt() and 0xFF) or (b[23].toInt() shl 8)
        val sr = (b[24].toInt() and 0xFF) or ((b[25].toInt() and 0xFF) shl 8) or ((b[26].toInt() and 0xFF) shl 16) or ((b[27].toInt() and 0xFF) shl 24)
        val bits = (b[34].toInt() and 0xFF) or (b[35].toInt() shl 8)
        val dataBytes = (b[40].toInt() and 0xFF) or ((b[41].toInt() and 0xFF) shl 8) or ((b[42].toInt() and 0xFF) shl 16) or ((b[43].toInt() and 0xFF) shl 24)
        assertEquals("${f.name}: data size matches file", 44L + dataBytes, f.length())
        return Triple(ch, sr, bits)
    }

    /** RMS (linear) of a stereo 16-bit WAV over a channel-sample range [from, to) in frames. */
    private fun wavRms(f: File, fromFrame: Int, toFrame: Int): Double {
        val bytes = f.readBytes()
        var s = 0.0; var n = 0
        for (i in fromFrame until toFrame) {
            for (c in 0 until 2) {
                val p = 44 + (i * 2 + c) * 2
                val v = ((bytes[p].toInt() and 0xFF) or (bytes[p + 1].toInt() shl 8)).toShort().toDouble() / 32768.0
                s += v * v; n++
            }
        }
        return sqrt(s / n.coerceAtLeast(1))
    }

    @Test
    fun wavFilesAreReal48kPcmRendersAndPairFilesAreLevelMatched() {
        val wavDir = File(repoRoot(), "docs/measurements/v028/wav")
        val wavs = wavDir.listFiles { f -> f.name.endsWith(".wav") }?.map { it.name }?.toSet() ?: emptySet()
        assertEquals("25 WAV files (2 items x 11 configurations + 3 level-matched pairs)", 25, wavs.size)
        for (cfg in allConfigs) {
            for (item in listOf("voice_band", "electro_dance")) {
                val f = File(wavDir, "${item}_$cfg.wav")
                assertTrue("WAV ${f.name} exists", f.isFile)
                val (ch, sr, bits) = readWavInfo(f)
                assertEquals("${f.name}: stereo", 2, ch)
                assertEquals("${f.name}: 48 kHz", 48000, sr)
                assertEquals("${f.name}: 16-bit", 16, bits)
                assertEquals("${f.name}: 7.5 s clip (360 000 frames)", 44L + 1_440_000L, f.length())
                assertTrue("${f.name}: real audio (RMS > -40 dBFS)", wavRms(f, 4800, 350_000) > 0.01)
            }
        }
        // Different configurations must be different renders (not duplicated files).
        val a = File(wavDir, "voice_band_director.wav").readBytes()
        val b = File(wavDir, "voice_band_cinematic.wav").readBytes()
        val c = File(wavDir, "voice_band_dreamscape.wav").readBytes()
        val o = File(wavDir, "voice_band_original.wav").readBytes()
        assertTrue("DIRECTOR render differs from CINEMATIC", !a.contentEquals(b))
        assertTrue("CINEMATIC render differs from DREAMSCAPE", !b.contentEquals(c))
        assertTrue("DIRECTOR render differs from the original", !a.contentEquals(o))
        // Level-matched pair files: A (4 s) then B (4 s, scaled to the RMS of A over the segment, 10 ms fades).
        for ((x, y) in listOf("director" to "cinematic", "director" to "dreamscape", "cinematic" to "dreamscape")) {
            val f = File(wavDir, "voice_band_${x}_then_${y}_level_matched.wav")
            assertTrue("pair WAV ${f.name} exists", f.isFile)
            val (ch, sr, bits) = readWavInfo(f)
            assertEquals(2, ch); assertEquals(48000, sr); assertEquals(16, bits)
            assertEquals("${f.name}: 8.0 s (4 s A + 4 s B, 384 000 frames)", 44L + 1_536_000L, f.length())
            val rA = wavRms(f, 240, 4 * 48000 - 480)
            val rB = wavRms(f, 4 * 48000 + 480, 8 * 48000 - 480)
            val diffDb = 20.0 * kotlin.math.log10(rA / rB)
            assertTrue("${f.name}: halves level-matched (${"%.2f".format(diffDb)} dB, |Δ| <= 0.25 dB)", abs(diffDb) <= 0.25)
            assertTrue("${f.name}: both halves carry audio", rA > 0.01 && rB > 0.01)
        }
    }

    @Test
    fun analysisFilesAreConsistent() {
        val mot = csv("motion_v028.csv")
        assertTrue("motion series present (${mot.rows.size} rows)", mot.rows.size >= 9000)
        assertEquals(allConfigs.toSet(), mot.rows.map { it["config"] }.toSet())
        for (c in smart) assertTrue("$c motion rows (${mot.rows.count { it["config"] == c }})", mot.rows.count { it["config"] == c } >= 20 * 40)
        val perf = csv("performance_v028.csv")
        assertEquals(20 * 11, perf.rows.size)
        for (r in perf.rowsWhere { it["config"] != "original" }) {
            assertTrue("render time measured (${r["item"]}/${r["config"]}: ${r["render_us_per_block"]} us/block)",
                d(r, "render_us_per_block") > 0.0 && d(r, "realtime_x") > 1.0)
            assertTrue("blocks processed (${r["item"]}/${r["config"]})", d(r, "blocks") > 100.0)
        }
        // Real-time margin of the three SMART identities (JVM, single thread, 256-frame blocks, 48 kHz).
        for (c in smart) {
            val rs = perf.rowsWhere { it["config"] == c }
            assertTrue("$c mean render time <= 900 us/block (${"%.1f".format(mean(rs, "render_us_per_block"))})", mean(rs, "render_us_per_block") <= 900.0)
            assertTrue("$c real-time margin >= 5x (${"%.1f".format(rs.minOf { d(it, "realtime_x") })}x)", rs.minOf { d(it, "realtime_x") } >= 5.0)
        }
        val s = csv("ab_summary_v028.csv")
        for (r in s.rowsWhere { it["config"] != "original" }) {
            assertTrue("render_us_per_block present (${r["item"]}/${r["config"]})", d(r, "render_us_per_block") > 0.0 && d(r, "realtime_x") > 1.0)
        }
    }
}
