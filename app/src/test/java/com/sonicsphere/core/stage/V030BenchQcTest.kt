package com.sonicsphere.core.stage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/**
 * v0.30 — QC of the bench evidence written in docs/measurements/v030/ by V030StabilityTest and
 * V030AbComparisonTest. Re-reads the CSV files so published numbers and automatic checks cannot
 * drift apart. These are JVM bench checks on synthetic signals and free excerpts — never a
 * human-listening or device validation.
 */
class V030BenchQcTest {
    private fun dir(): File = File(V029TestSupport.repoRoot(), "docs/measurements/v030")

    private fun rows(name: String): List<Map<String, String>> {
        val f = File(dir(), name)
        assertTrue("$name exists", f.exists())
        val lines = f.readLines().filter { it.isNotBlank() }
        val head = lines.first().split(',')
        return lines.drop(1).map { line ->
            val p = line.split(',')
            assertTrue("$name: column count", p.size >= head.size)
            head.indices.associate { head[it] to p[it] }
        }
    }

    private fun d(r: Map<String, String>, k: String): Double = r[k]!!.toDouble()

    @Test
    fun stabilityEvidenceMeetsStabilityContract() {
        val st = rows("stability_v030.csv")
        assertEquals("12 items × 2 versions", 24, st.size)
        val v30 = st.filter { it["version"] == "v030" }; val v29 = st.filter { it["version"] == "v029" }
        assertEquals(12, v30.size); assertEquals(12, v29.size)
        for (r in v30) {
            val n = r["item"]!!
            assertEquals("$n: no hard clip", "0", r["hard_clip_samples"])
            assertTrue("$n: finite", r["finite"] == "true")
            assertTrue("$n: peak ≤ 0.971 (${r["max_peak"]})", d(r, "max_peak") <= 0.971)
            assertTrue("$n: neutral ≤ 2.5 % (${r["neutral_pct"]})", d(r, "neutral_pct") <= 2.5)
            assertEquals("$n: no guardian emergency", 0.0, d(r, "veto_pct"), 1e-9)
            assertEquals("$n: no reverb dropout", "0", r["rev_dropouts"])
            assertTrue("$n: usable ≥ 98 % (${r["usable_pct"]})", d(r, "usable_pct") >= 98.0)
            val maxGr = when {
                n.startsWith("compressed_mix") -> 7.0
                n.startsWith("electronic_dense") -> 6.5
                else -> 6.0
            }
            assertTrue("$n: limiter GR ≤ $maxGr (${r["limiter_gr_max_db"]})", d(r, "limiter_gr_max_db") <= maxGr)
            assertTrue("$n: balance stays close to source (±0.8 dB)", abs(d(r, "out_balance_db") - d(r, "in_balance_db")) <= 0.8)
            assertTrue("$n: azimuth mean-balanced (|${r["az_mean"]}| < 0.10)", abs(d(r, "az_mean")) < 0.10)
            assertTrue("$n: voice p05 > -6.5 dB (${r["voice_p05_db"]})", d(r, "voice_p05_db") > -6.5)
            assertTrue("$n: voice steps < 9 dB (${r["voice_step_max_db"]})", d(r, "voice_step_max_db") < 9.0)
            assertTrue("$n: coupling > -0.85 (${r["voice_bass_corr"]})", d(r, "voice_bass_corr") > -0.85)
            assertTrue("$n: no output gap (${r["zero_gap_ms"]} ms)", d(r, "zero_gap_ms") <= 1.0)
            if (!n.startsWith("compressed_mix")) {
                assertTrue("$n: ΔRMS in -2.2..+0.6 (${r["delta_rms_db"]})", d(r, "delta_rms_db") in -2.2..0.6)
                assertTrue("$n: Δsub in -1.5..+0.3 (${r["delta_sub_db"]})", d(r, "delta_sub_db") in -1.5..0.3)
            } else {
                assertTrue("$n: hot compressed master controlled reduction (${r["delta_rms_db"]})", d(r, "delta_rms_db") >= -5.0)
            }
        }
        assertEquals("v0.29 leaves room always on in this bench", 0.0, v29.sumOf { d(it, "rev_off_pct") }, 1e-9)
        assertTrue("v0.30 turns room off on multiple items (${v30.sumOf { d(it, "rev_off_pct") }})", v30.sumOf { d(it, "rev_off_pct") } > 50.0)
        // Bass-heavy panel: voice not crushed, coupling improves vs v0.29.
        val bh = listOf("hot_bass_voice_director", "hot_bass_voice_cinematic", "hot_bass_voice_dreamscape")
        val b30 = bh.map { k -> v30.first { it["item"] == k } }; val b29 = bh.map { k -> v29.first { it["item"] == k } }
        assertTrue("bass panel: voice p05 mean > -0.8 dB (${b30.map { d(it, "voice_p05_db") }.average()})", b30.map { d(it, "voice_p05_db") }.average() > -0.8)
        assertTrue("bass panel: voice/bass coupling improves vs v0.29", b30.map { d(it, "voice_bass_corr") }.average() > b29.map { d(it, "voice_bass_corr") }.average() + 0.03)
        assertTrue("bass panel: coupling moderate (> -0.45)", b30.map { d(it, "voice_bass_corr") }.average() > -0.45)
        assertTrue("bass panel: Δsub ≥ -0.6 dB", b30.map { d(it, "delta_sub_db") }.average() >= -0.6)
        assertTrue("bass panel: dynamics preserved (Δdyn ≥ -0.8 dB)", b30.map { d(it, "dyn_range_delta_db") }.average() >= -0.8)
        // v0.29 comparison: no more hard/neutral/veto than before on the same items.
        for (i in v30.indices) {
            assertTrue("${v30[i]["item"]}: neutral not worse than v0.29", d(v30[i], "neutral_pct") <= d(v29[i], "neutral_pct") + 0.1)
            assertEquals("${v30[i]["item"]}: no emergency (same as v0.29)", 0.0, d(v29[i], "veto_pct"), 1e-9)
        }
    }

    @Test
    fun reverbTailEvidenceShowsNaturalDecayAndHold() {
        val t = rows("tail_v030.csv")
        assertEquals(2, t.size)
        val a = t.first { it["version"] == "v029" }; val b = t.first { it["version"] == "v030" }
        assertTrue("v0.30 tail 0.5–0.85 s preserved (${b["tail_0.5_0.85s_db"]} dBFS > -48)", d(b, "tail_0.5_0.85s_db") > -48.0)
        assertTrue("v0.30 tail decays naturally (${b["tail_0.15_0.35s_db"]} > ${b["tail_0.5_0.85s_db"]} > ${b["tail_1.1_1.6s_db"]} > ${b["tail_2.5_3.0s_db"]})",
            d(b, "tail_0.15_0.35s_db") > d(b, "tail_0.5_0.85s_db") && d(b, "tail_0.5_0.85s_db") > d(b, "tail_1.1_1.6s_db") && d(b, "tail_1.1_1.6s_db") > d(b, "tail_2.5_3.0s_db"))
        assertTrue("v0.30 wet gain held during pause (${b["tail_held_ticks"]} ticks ≥ 20)", b["tail_held_ticks"]!!.toInt() >= 20)
        assertTrue("v0.30 tail not cut at 1.1–1.6 s (${b["tail_1.1_1.6s_db"]} dBFS > -65)", d(b, "tail_1.1_1.6s_db") > -65.0)
        assertTrue("v0.30 tail within ±4 dB of v0.29 at 0.5–0.85 s", abs(d(b, "tail_0.5_0.85s_db") - d(a, "tail_0.5_0.85s_db")) <= 4.0)
        // rev_dropouts in this CSV counts the *request* going to -60 dB on pause, not the audio
        // tail (which is held, as the tail_held_ticks column shows); it is informational only.
        assertTrue("tail held ticks recorded for v0.29 too", a["tail_held_ticks"]!!.toInt() >= 20)
    }

    @Test
    fun abSummaryModesReverbPresetsAndPerformanceMeetContract() {
        val ab = rows("ab_versions_v030.csv")
        assertEquals("10 items × 6 configs", 60, ab.size)
        val v30 = ab.filter { it["version"] == "v030" }; val v29 = ab.filter { it["version"] == "v029" }
        assertEquals(30, v30.size); assertEquals(10, v29.size)
        for (r in v30) {
            val n = "${r["item"]}/${r["config"]}"
            assertEquals("$n: no hard clip", "0", r["hard_clip"])
            assertTrue("$n: peak ≤ 0.971 (${r["max_peak"]})", d(r, "max_peak") <= 0.971)
            assertTrue("$n: limiter GR ≤ 7 dB (${r["limiter_gr_max_db"]})", d(r, "limiter_gr_max_db") <= 7.0)
            assertTrue("$n: neutral ≤ 2.5 % (" + r["neutral_pct"] + ")", d(r, "neutral_pct") <= 2.5)
            assertEquals("$n: no emergency", 0.0, d(r, "veto_pct"), 1e-9)
            assertEquals("$n: no reverb dropout", "0", r["rev_dropouts"])
            assertTrue("$n: usable ≥ 98 % (${r["usable_pct"]})", d(r, "usable_pct") >= 98.0)
            assertTrue("$n: balance close to source (±0.8 dB, Δ ${r["balance_delta_db"]})", abs(d(r, "balance_delta_db")) <= 0.8)
            assertTrue("$n: azimuth within ±1", abs(d(r, "az_max")) <= 1.0)
            assertTrue("$n: mean gesture ≥ 0.8 s (${r["mean_gesture_s"]})", d(r, "mean_gesture_s") >= 0.8)
            if (r["item"] == "compressed_mix") assertTrue("$n: hot master reduction controlled (${r["delta_rms_db"]})", d(r, "delta_rms_db") >= -5.0)
            else assertTrue("$n: ΔRMS in -1.8..+0.7 (${r["delta_rms_db"]})", d(r, "delta_rms_db") in -1.8..0.7)
        }
        val off30 = v30.sumOf { d(it, "rev_off_pct") }; val off29 = v29.sumOf { d(it, "rev_off_pct") }
        assertTrue("v0.30 room off more often than v0.29 ($off30 > $off29)", off30 > off29)

        // Three modes differ on the fixed panel.
        val modes = rows("modes_v030.csv")
        assertEquals(30, modes.size)
        for (item in modes.map { it["item"]!! }.distinct()) {
            val dir = modes.first { it["item"] == item && it["style"] == "DIRECTOR" }
            val cine = modes.first { it["item"] == item && it["style"] == "CINEMATIC" }
            val dream = modes.first { it["item"] == item && it["style"] == "DREAMSCAPE" }
            assertTrue("$item: CINEMATIC az amplitude > DIRECTOR (${cine["az_max"]} > ${dir["az_max"]})", d(cine, "az_max") > d(dir, "az_max") + 0.04)
            assertTrue("$item: DREAMSCAPE az amplitude > DIRECTOR (${dream["az_max"]} > ${dir["az_max"]})", d(dream, "az_max") > d(dir, "az_max") + 0.04)
            assertTrue("$item: directions balanced in each mode (|az_mean| < 0.16)", listOf(dir, cine, dream).all { abs(d(it, "az_mean")) < 0.16 })
        }
        for (name in listOf("hot_bass_voice", "brickwall_pop", "structured_track")) {
            val dir = modes.first { it["item"] == name && it["style"] == "DIRECTOR" }; val cine = modes.first { it["item"] == name && it["style"] == "CINEMATIC" }
            assertTrue("$name: CINEMATIC side boost > DIRECTOR (${cine["mean_side_db"]} > ${dir["mean_side_db"]})", d(cine, "mean_side_db") > d(dir, "mean_side_db") + 0.3)
        }
        val structured = modes.filter { it["item"] == "structured_track" }
        for (r in structured) {
            assertTrue("structured/${r["style"]}: gesture variety ≥ 4 (${r["gesture_distinct"]})", r["gesture_distinct"]!!.toInt() >= 4)
            assertTrue("structured/${r["style"]}: gesture changes 2..20 (${r["gesture_changes"]})", r["gesture_changes"]!!.toInt() in 2..20)
        }
        assertTrue("structured: DREAMSCAPE room more present than DIRECTOR (${modes.first { it["item"] == "structured_track" && it["style"] == "DREAMSCAPE" }["rev_off_pct"]} ≤ ${modes.first { it["item"] == "structured_track" && it["style"] == "DIRECTOR" }["rev_off_pct"]} %)",
            d(modes.first { it["item"] == "structured_track" && it["style"] == "DREAMSCAPE" }, "rev_off_pct") <= d(modes.first { it["item"] == "structured_track" && it["style"] == "DIRECTOR" }, "rev_off_pct"))

        // Reverb Room on/off A/B: room presence does not explain the bass/voice dynamics.
        val rev = rows("reverb_ab_v030.csv")
        assertEquals(10, rev.size)
        for (name in rev.map { it["item"]!! }.distinct()) {
            val on = rev.first { it["item"] == name && it["room"] == "on" }; val off = rev.first { it["item"] == name && it["room"] == "off" }
            assertEquals("$name/on: no hard clip", "0", on["hard_clip"]); assertEquals("$name/off: no hard clip", "0", off["hard_clip"])
            assertEquals("$name/off: no dropouts", "0", off["rev_dropouts"])
            assertTrue("$name/on: peak ≤ 0.971", d(on, "max_peak") <= 0.971); assertTrue("$name/off: peak ≤ 0.971", d(off, "max_peak") <= 0.971)
            assertTrue("$name: room off really off (${off["rev_off_pct"]} %)", d(off, "rev_off_pct") >= 99.0 && d(off, "rev_mean_db") <= -59.0)
            assertTrue("$name: total RMS on/off within 1.5 dB (${off["delta_rms_vs_on_db"]})", abs(d(off, "delta_rms_vs_on_db")) <= 1.5)
            assertTrue("$name: sub band on/off within 1.0 dB (${off["delta_sub_vs_on_db"]})", abs(d(off, "delta_sub_vs_on_db")) <= 1.0)
            assertTrue("$name: voice band on/off within 1.2 dB (${off["delta_voice_vs_on_db"]})", abs(d(off, "delta_voice_vs_on_db")) <= 1.2)
            assertTrue("$name: voice p05 on/off within 1.0 dB", abs(d(off, "voice_p05_db") - d(on, "voice_p05_db")) <= 1.0)
            assertTrue("$name: limiter GR on/off within 0.6 dB", abs(d(off, "limiter_gr_max_db") - d(on, "limiter_gr_max_db")) <= 0.6)
            if (name == "hot_bass_voice") {
                // Even with the room completely off, the synthetic hot master still needs limiter
                // gain reduction and shows residual voice/bass coupling: independent mechanisms.
                assertTrue("hot_bass_voice: coupling persists with room off (${off["voice_bass_corr"]})", d(off, "voice_bass_corr") < -0.15)
                assertTrue("hot_bass_voice: room on does not worsen coupling by > 0.15", d(off, "voice_bass_corr") >= d(on, "voice_bass_corr") - 0.15)
            }
        }
        assertTrue("room active on at least one item when enabled", rev.any { it["room"] == "on" && d(it, "rev_off_pct") < 99.0 && d(it, "rev_mean_db") > -40.0 })

        // Legacy presets still work; SMART keeps the mean scene centred.
        val presets = rows("presets_v030.csv")
        assertEquals(16, presets.size)
        for (r in presets) {
            assertTrue("${r["item"]}/${r["config"]}: finite", r["finite"] == "true")
            if (r["kind"] == "smart_v030") assertTrue("${r["item"]}/${r["config"]}: mean balance centred (${r["balance_mean_db"]})", abs(d(r, "balance_mean_db")) < 0.9)
        }
        for (item in listOf("hot_bass_voice", "structured_track")) {
            for (old in listOf("3d", "4d", "8d", "16d", "atmos_360")) {
                assertTrue("$item/$old still rendered", presets.any { it["item"] == item && it["config"] == old && it["kind"] == "old_preset" })
            }
            assertTrue("$item: legacy 8D still moves (${presets.first { it["item"] == item && it["config"] == "8d" }["balance_max_abs_db"]})",
                d(presets.first { it["item"] == item && it["config"] == "8d" }, "balance_max_abs_db") > 0.2)
        }
        // Legacy 8D mean balance is far more offset than SMART v0.30.
        val old8 = presets.filter { it["config"] == "8d" }.map { abs(d(it, "balance_mean_db")) }.average()
        val smartMean = presets.filter { it["kind"] == "smart_v030" }.map { abs(d(it, "balance_mean_db")) }.average()
        assertTrue("SMART v0.30 keeps the mean scene closer to centre than legacy 8D (${"%.2f".format(smartMean)} < ${"%.2f".format(old8)} dB)", smartMean < old8)

        // Performance and memory files.
        val perf = rows("performance_v030.csv")
        assertEquals(6, perf.size)
        for (r in perf) {
            assertTrue("${r["config"]}: desktop JVM realtime factor ≥ 10× (${r["mean_realtime_x"]})", d(r, "mean_realtime_x") >= 10.0)
            assertTrue("${r["config"]}: slowest item ≥ 5× (${r["min_item_realtime_x"]})", d(r, "min_item_realtime_x") >= 5.0)
        }
        val mem = rows("memory_v030.csv")
        assertEquals(1, mem.size); assertEquals("60", mem[0]["bench_runs"])
        // Files: WAV evidence, score example, docs directory.
        val wavDir = File(dir(), "wav")
        assertTrue("at least 35 WAV files (${wavDir.listFiles()?.size ?: 0})", (wavDir.listFiles()?.size ?: 0) >= 35)
        for (name in listOf("bench_structured_track_original.wav", "bench_structured_track_v027_dreamscape.wav", "bench_structured_track_v028_dreamscape.wav",
            "bench_structured_track_v029_dreamscape.wav", "bench_structured_track_v030_director.wav", "bench_structured_track_v030_cinematic.wav",
            "bench_structured_track_v030_dreamscape.wav", "bench_hot_bass_voice_v030_dreamscape.wav", "reverb_structured_track_on.wav",
            "reverb_structured_track_off.wav", "reverb_hot_bass_voice_on.wav", "reverb_hot_bass_voice_off.wav", "preset_structured_track_8d.wav",
            "preset_structured_track_8d.wav", "source_hot_bass_voice_dreamscape_48k.wav", "before_after_hot_bass_voice_dreamscape_v030.wav")) {
            assertTrue("WAV $name exists", File(wavDir, name).length() > 100_000L)
        }
        val score = SpatialScoreV030.parse(File(dir(), "score_example.ssscore").readText())
        assertNotNull("score_example.ssscore parses with valid checksum", score)
        assertTrue("score example has SECTION events", score!!.events.any { it.type == "SECTION" })
        assertTrue("score example header is SSSCORE 2", File(dir(), "score_example.ssscore").readText().startsWith("SSSCORE 2\n"))
    }
}
