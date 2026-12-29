package com.sonicsphere.core.stage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/**
 * v0.29 — QC of the bench evidence written by V029StabilityTest and V029AbComparisonTest in
 * docs/measurements/v029/. It re-reads the CSV files so the published numbers and the automatic
 * checks cannot drift apart.
 */
class V029BenchQcTest {
    private fun dir(): File = File(V029TestSupport.repoRoot(), "docs/measurements/v029")

    private fun rows(name: String): List<Map<String, String>> {
        val f = File(dir(), name)
        assertTrue("$name exists", f.exists())
        val lines = f.readLines().filter { it.isNotBlank() }
        val head = lines.first().split(',')
        return lines.drop(1).map { line ->
            val p = line.split(',')
            // The "original" reference rows carry 3 trailing informational columns.
            assertTrue("$name: column count", p.size >= head.size)
            head.indices.associate { head[it] to p[it] }
        }
    }

    private fun d(r: Map<String, String>, k: String): Double = r[k]!!.toDouble()

    @Test
    fun stabilityEvidenceMeetsStabilityContract() {
        val st = rows("stability_v029.csv")
        assertEquals("11 items × 2 versions", 22, st.size)
        val v29 = st.filter { it["version"] == "v029" }
        val v28 = st.filter { it["version"] == "v028" }
        assertEquals(11, v29.size); assertEquals(11, v28.size)
        for (r in v29) {
            val n = r["item"]!!
            assertEquals("$n: no hard clip", "0", r["hard_clip_samples"])
            assertTrue("$n: finite", r["finite"] == "true")
            assertTrue("$n: final peak under limiter ceiling (${r["max_peak"]})", d(r, "max_peak") <= 0.971)
            assertTrue("$n: limiter GR ≤ 6 dB (${r["limiter_gr_max_db"]})", d(r, "limiter_gr_max_db") <= 6.0)
            assertTrue("$n: neutral only on silence (${r["neutral_pct"]} %)", d(r, "neutral_pct") <= 2.5)
            assertTrue("$n: no guardian emergency (${r["veto_pct"]} %)", d(r, "veto_pct") == 0.0)
            assertEquals("$n: reverb dropouts", "0", r["rev_dropouts"])
            assertTrue("$n: reverb stays in a musical range (${r["rev_min_db"]}..${r["rev_max_db"]})", d(r, "rev_min_db") >= -22.0 && d(r, "rev_max_db") <= -5.5)
            assertTrue("$n: intelligence usable (${r["usable_pct"]} %)", d(r, "usable_pct") >= 98.0)
            assertTrue("$n: ΔRMS within ±2 dB (${r["delta_rms_db"]})", abs(d(r, "delta_rms_db")) <= 2.0)
            assertTrue("$n: Δsub within -2 / +0.5 dB (${r["delta_sub_db"]})", d(r, "delta_sub_db") in -2.0..0.5)
            assertTrue("$n: Δbody within ±2 dB (${r["delta_body_db"]})", abs(d(r, "delta_body_db")) <= 2.0)
            assertTrue("$n: voice p05 > -5.2 dB (${r["voice_p05_db"]})", d(r, "voice_p05_db") > -5.2)
            assertTrue("$n: voice steps < 12 dB (${r["voice_step_max_db"]})", d(r, "voice_step_max_db") < 12.0)
            assertTrue("$n: no output gap (${r["zero_gap_ms"]} ms)", d(r, "zero_gap_ms") <= 1.0)
        }
        // What v0.29 removes: neutral fallbacks, guardian veto, guardian trim, reverb dropouts (v0.28 side).
        assertTrue("v0.28 used guardian veto/trim on this panel", v28.any { d(it, "veto_pct") >= 10.0 })
        assertTrue("v0.28 used neutral fallback up to > 10 %", v28.any { d(it, "neutral_pct") >= 10.0 })
        assertTrue("v0.28 had reverb dropouts on this panel", v28.sumOf { it["rev_dropouts"]!!.toInt() } >= 1)
        assertTrue("v0.29 eliminates reverb dropouts", v29.sumOf { it["rev_dropouts"]!!.toInt() } == 0)
        for ((i, r) in v29.withIndex()) {
            assertTrue("${r["item"]}: neutral ≤ v0.28", d(r, "neutral_pct") <= d(v28[i], "neutral_pct") + 0.05)
            assertTrue("${r["item"]}: guardian veto ≤ v0.28", d(r, "veto_pct") <= d(v28[i], "veto_pct") + 0.05)
        }
        // Bass-heavy panel: voice not lost, steps / oscillations lower, dynamics preserved.
        val keys = listOf("hot_bass_voice_director", "hot_bass_voice_cinematic", "hot_bass_voice_dreamscape")
        fun mean(list: List<Map<String, String>>, ver: String, k: String): Double = list.filter { it["version"] == ver && it["item"] in keys }.map { d(it, k) }.average()
        assertTrue("bass panel: voice p05 mean > -0.5 dB (${mean(st, "v029", "voice_p05_db")})", mean(st, "v029", "voice_p05_db") > -0.5)
        assertTrue("bass panel: voice steps shrink", mean(st, "v029", "voice_step_max_db") <= mean(st, "v028", "voice_step_max_db"))
        assertTrue("bass panel: voice oscillations shrink", mean(st, "v029", "voice_osc_per_min") <= mean(st, "v028", "voice_osc_per_min"))
        assertTrue("bass panel: dynamics preserved better", mean(st, "v029", "dyn_range_delta_db") >= mean(st, "v028", "dyn_range_delta_db"))
        assertTrue("bass panel: voice/bass coupling moderate (> -0.60)", mean(st, "v029", "voice_bass_corr") > -0.60)
        assertTrue("bass panel: Δsub ≥ -1.2 dB", mean(st, "v029", "delta_sub_db") >= -1.2)
    }

    @Test
    fun reverbTailEvidenceShowsNaturalDecay() {
        val t = rows("tail_v029.csv")
        assertEquals(2, t.size)
        val a = t.first { it["version"] == "v028" }; val b = t.first { it["version"] == "v029" }
        assertTrue("v0.29 tail 0.5–0.85 s > v0.28 + 5 dB (${b["tail_0.5_0.85s_db"]} vs ${a["tail_0.5_0.85s_db"]})", d(b, "tail_0.5_0.85s_db") > d(a, "tail_0.5_0.85s_db") + 5.0)
        assertTrue("v0.29 tail 0.5–0.85 s present (${b["tail_0.5_0.85s_db"]} dBFS)", d(b, "tail_0.5_0.85s_db") > -48.0)
        assertTrue(
            "v0.29 tail decays naturally",
            d(b, "tail_0.15_0.35s_db") > d(b, "tail_0.5_0.85s_db") && d(b, "tail_0.5_0.85s_db") > d(b, "tail_1.1_1.6s_db") && d(b, "tail_1.1_1.6s_db") > d(b, "tail_2.5_3.0s_db"),
        )
        assertTrue("v0.29 wet gain held during the tail (${b["tail_held_ticks"]} ticks)", b["tail_held_ticks"]!!.toInt() >= 20)
        assertTrue("v0.28 tail was cut (${a["tail_1.1_1.6s_db"]} dBFS at 1.1–1.6 s)", d(a, "tail_1.1_1.6s_db") < -150.0)
    }

    @Test
    fun abSummaryAndPerformanceMeetContract() {
        val rows = rows("ab_summary_v029.csv")
        assertEquals("10 originals + 10 items × 6 configs", 70, rows.size)
        val v29 = rows.filter { it["version"] == "v029" }
        val v28 = rows.filter { it["version"] == "v028" }
        assertEquals(30, v29.size); assertEquals(30, v28.size)
        assertEquals(10, rows.count { it["version"] == "original" })
        for (r in v29) {
            val n = "${r["item"]}/${r["config"]}"
            assertEquals("$n: no hard clip", "0", r["hard_clip_samples"])
            assertTrue("$n: final peak ≤ 0.971 (${r["max_peak"]})", d(r, "max_peak") <= 0.971)
            assertTrue("$n: limiter GR ≤ 6 dB (${r["limiter_gr_max_db"]})", d(r, "limiter_gr_max_db") <= 6.0)
            assertTrue("$n: usable ≥ 98 % (${r["usable_pct"]})", d(r, "usable_pct") >= 98.0)
            assertTrue("$n: neutral ≤ 2.5 % (${r["neutral_pct"]})", d(r, "neutral_pct") <= 2.5)
            assertEquals("$n: no emergency", 0.0, d(r, "veto_pct"), 1e-9)
            assertEquals("$n: no reverb dropout", "0", r["rev_dropouts"])
            assertEquals("$n: no reverb recovery delay", "0", r["rev_recovery_ms"])
            assertTrue("$n: ΔRMS within ±2 dB (${r["delta_rms_db"]})", d(r, "delta_rms_db") in -2.0..0.5)
            assertTrue("$n: Δsub within -2.2 / +0.5 dB (${r["delta_sub_db"]})", d(r, "delta_sub_db") in -2.2..0.5)
            assertTrue("$n: Δbody within ±2.2 dB (${r["delta_body_db"]})", abs(d(r, "delta_body_db")) <= 2.2)
            assertTrue("$n: Δvoice within ±2.2 dB (${r["delta_voice_db"]})", abs(d(r, "delta_voice_db")) <= 2.2)
            assertTrue("$n: voice p05 > -3.6 dB (${r["voice_p05_db"]})", d(r, "voice_p05_db") > -3.6)
            assertTrue("$n: voice steps < 12 dB (${r["voice_step_max_db"]})", d(r, "voice_step_max_db") < 12.0)
            assertTrue("$n: reverb in a musical range (${r["rev_min_db"]}..${r["rev_max_db"]})", d(r, "rev_min_db") >= -22.0 && d(r, "rev_max_db") <= -5.5)
        }
        // v0.28 evidence: fallbacks existed on the same panel.
        assertTrue("v0.28 had guardian veto/trim", v28.any { d(it, "veto_pct") >= 10.0 })
        assertTrue("v0.28 had neutral fallback", v28.any { d(it, "neutral_pct") >= 10.0 })
        assertTrue("v0.28 had reverb dropouts", v28.sumOf { it["rev_dropouts"]!!.toInt() } >= 1)
        // Performance table: 6 configs, all well above real time on the desktop JVM bench.
        val perf = rows("performance_v029.csv")
        assertEquals(6, perf.size)
        for (r in perf) {
            assertTrue("${r["config"]}: mean realtime factor ≥ 8× (${r["mean_realtime_x"]})", d(r, "mean_realtime_x") >= 8.0)
            assertTrue("${r["config"]}: slowest item ≥ 8× (${r["min_item_realtime_x"]})", d(r, "min_item_realtime_x") >= 8.0)
        }
        val v29Perf = perf.filter { it["version"] == "v029" }.map { d(it, "mean_realtime_x") }.average()
        val v28Perf = perf.filter { it["version"] == "v028" }.map { d(it, "mean_realtime_x") }.average()
        assertTrue("v0.29 real-time factor ≥ 60 %% of v0.28 on desktop JVM (%.1f× vs %.1f×)".format(v29Perf, v28Perf), v29Perf >= 0.6 * v28Perf)
    }

    @Test
    fun modesAndGesturesDifferAndStaySmooth() {
        val m = rows("modes_v029.csv")
        assertEquals(70, m.size)
        val v29 = m.filter { it["config"]!!.startsWith("v029_") }
        assertEquals(30, v29.size)
        val items = v29.map { it["item"]!! }.distinct()
        assertEquals(10, items.size)
        for (item in items) {
            val dir = v29.first { it["item"] == item && it["style"] == "DIRECTOR" }
            val cine = v29.first { it["item"] == item && it["style"] == "CINEMATIC" }
            val dream = v29.first { it["item"] == item && it["style"] == "DREAMSCAPE" }
            assertTrue("$item: side boost CINEMATIC > DIRECTOR (${cine["mean_side_boost_db"]} > ${dir["mean_side_boost_db"]})", d(cine, "mean_side_boost_db") > d(dir, "mean_side_boost_db"))
            assertTrue("$item: side boost DREAMSCAPE ≥ DIRECTOR", d(dream, "mean_side_boost_db") >= d(dir, "mean_side_boost_db"))
            assertTrue("$item: azimuth amplitude DREAMSCAPE > DIRECTOR (${dream["max_abs_az"]} > ${dir["max_abs_az"]})", d(dream, "max_abs_az") > d(dir, "max_abs_az"))
            assertTrue("$item: azimuth amplitude CINEMATIC > DIRECTOR", d(cine, "max_abs_az") > d(dir, "max_abs_az"))
            assertTrue("$item: side energy raised above source (${dream["side_delta_pct"]} % > 0)", d(dream, "side_delta_pct") > 0.0)
            assertTrue("$item: reverb present (${dir["mean_rev_db"]})", d(dir, "mean_rev_db") > -22.0 && d(dream, "mean_rev_db") > -22.0 && d(cine, "mean_rev_db") > -22.0)
            for (r in listOf(dir, cine, dream)) {
                val n = "$item/${r["style"]}"
                assertTrue("$n: gestures change slowly (${r["gesture_changes"]} changes)", r["gesture_changes"]!!.toInt() in 1..12)
                assertTrue("$n: mean gesture ≥ 2.0 s (${r["mean_gesture_s"]})", d(r, "mean_gesture_s") >= 2.0)
                assertTrue("$n: at least 1 gesture kind (${r["gesture_distinct"]})", r["gesture_distinct"]!!.toInt() >= 1)
                assertTrue("$n: reverb range bounded (${r["rev_range_db"]} dB)", d(r, "rev_range_db") in 0.0..22.0)
            }
        }
        val structured = v29.filter { it["item"] == "structured_track" }
        for (r in structured) assertTrue("structured/${r["style"]}: gesture variety ≥ 4 (${r["gesture_distinct"]})", r["gesture_distinct"]!!.toInt() >= 4)
        // Gesture timeline: smooth and slow (no jitter).
        val g = rows("gestures_structured_track_v029.csv")
        assertTrue("gesture timeline rows (${g.size})", g.size >= 3 * 500)
        for (style in listOf("DIRECTOR", "CINEMATIC", "DREAMSCAPE")) {
            val s = g.filter { it["style"] == style }
            var changes = 0
            for (i in 1 until s.size) if (s[i]["gesture"] != s[i - 1]["gesture"]) changes++
            assertTrue("$style: gesture changes in 36 s = $changes (3..20)", changes in 3..20)
            assertTrue("$style: ≥ 3 distinct gesture labels", s.map { it["gesture"] }.distinct().size >= 3)
            // Converter safety: the region stays in range during the whole rendered track.
            var active = 0; var musical = 0
            for (r in s) {
                if (d(r, "t_s") < 1.5) continue // warm-up before the first directive reaches the stage
                active++
                assertTrue("$style: azimuth in [-1, 1]", d(r, "az_applied") in -1.0001..1.0001)
                assertTrue("$style: orbit/wide mix in 0..0.75", d(r, "orbit_mix") in 0.0..0.75 && d(r, "wide_mix") in 0.0..0.75)
                assertTrue("$style: reverb ≤ -5.5 dB and finite (${r["reverb_db"]})", d(r, "reverb_db") in -60.5..-5.5)
                assertTrue("$style: side boost ≤ 6 dB", d(r, "side_db") in 0.0..6.0)
                if (d(r, "reverb_db") in -22.0..-5.5) musical++
            }
            // Only short deep dips are allowed (e.g. a few frames of link silence); the region
            // must stay in its musical reverb window for almost the whole track.
            assertTrue("$style: reverb in musical window ≥ 95 %% of active ticks (${100.0 * musical / active})", musical >= 0.95 * active)
        }
        // Spatial Score example: written by the intelligence test, checksum verified by the parser.
        val scoreFile = File(dir(), "score_example.ssscore")
        assertNotNull("score example parses with valid checksum", SpatialScoreV029.parse(scoreFile.readText()))
    }
}
