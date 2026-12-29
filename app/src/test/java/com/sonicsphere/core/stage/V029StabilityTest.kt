package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import kotlin.math.abs

/**
 * v0.29 — targeted stability tests, before (v0.28) / after (v0.29), on the full chain
 * (SmartEngine tick → EngineCore render with the engine look-ahead limiter). Unit tests alone
 * are not a proof: these tests write real 48 kHz WAV pairs (before/after, level-matched) and CSV
 * measurements into docs/measurements/v029/ (docs/TEST_REPORT_V029.md).
 */
class V029StabilityTest {
    private data class Item(val name: String, val l: FloatArray, val r: FloatArray, val style: AtmosphereStyle, val wav: Boolean = false)

    private fun items(): List<Item> {
        val hb = V029TestSupport.hotBassVoice()
        val bw = V029TestSupport.brickwallPop()
        val bd = V029TestSupport.bassDropVoice()
        val dp = V029TestSupport.dynamicPop()
        val list = ArrayList<Item>()
        for (st in listOf(AtmosphereStyle.DIRECTOR, AtmosphereStyle.CINEMATIC, AtmosphereStyle.DREAMSCAPE)) {
            list += Item("hot_bass_voice_${st.name.lowercase(Locale.ROOT)}", hb.first, hb.second, st, wav = st == AtmosphereStyle.DREAMSCAPE)
        }
        list += Item("brickwall_pop_dreamscape", bw.first, bw.second, AtmosphereStyle.DREAMSCAPE, wav = true)
        list += Item("bass_drop_voice_cinematic", bd.first, bd.second, AtmosphereStyle.CINEMATIC)
        list += Item("dynamic_pop_dreamscape", dp.first, dp.second, AtmosphereStyle.DREAMSCAPE, wav = true)
        val ed = V029TestSupport.realExcerpt("electronic_dense", 8.0)
        list += Item("electronic_dense_dreamscape", ed.first, ed.second, AtmosphereStyle.DREAMSCAPE, wav = true)
        val ws = V029TestSupport.realExcerpt("wide_stereo_electronic", 8.0)
        list += Item("wide_stereo_electronic_cinematic", ws.first, ws.second, AtmosphereStyle.CINEMATIC)
        val mn = V029TestSupport.realExcerpt("melancholic_nocturne", 8.0)
        list += Item("melancholic_nocturne_dreamscape", mn.first, mn.second, AtmosphereStyle.DREAMSCAPE, wav = true)
        val dor = V029TestSupport.realExcerpt("dynamic_orchestra", 8.0)
        list += Item("dynamic_orchestra_director", dor.first, dor.second, AtmosphereStyle.DIRECTOR)
        val cp = V029TestSupport.realExcerpt("calm_piano", 8.0)
        list += Item("calm_piano_director", cp.first, cp.second, AtmosphereStyle.DIRECTOR)
        return list
    }

    private fun row(name: String, style: String, version: String, st: V029TestSupport.Stab, ts: TickStats, o: ChainOut): String {
        fun f(v: Double, d: Int = 2) = String.format(Locale.ROOT, "%.${d}f", v)
        return listOf(
            name, style, version,
            st.hardClipSamples.toString(), f(st.maxPeak, 3),
            f(st.deltaRms), f(st.deltaSub), f(st.deltaBody), f(st.deltaVoice),
            f(st.voiceP05), f(st.voiceP95), f(st.voiceMin), f(st.voiceStepMax), st.voiceOscPerMin.toString(), f(st.voiceBassCorr),
            f(st.rmsStepMax), f(st.dynRangeDelta), f(st.zeroGapMs, 1),
            f(o.limiterGrMax), f(o.stagePeakMax), f(ts.neutralPct), f(ts.trimPct), f(ts.vetoPct),
            ts.revDropouts.toString(), f(ts.revMinDb, 1), f(ts.revMaxDb, 1), f(ts.usablePct, 1), st.finite.toString(),
        ).joinToString(",")
    }

    private val header = "item,style,version,hard_clip_samples,max_peak,delta_rms_db,delta_sub_db,delta_body_db,delta_voice_db," +
        "voice_p05_db,voice_p95_db,voice_min_db,voice_step_max_db,voice_osc_per_min,voice_bass_corr,rms_step_max_db,dyn_range_delta_db," +
        "zero_gap_ms,limiter_gr_max_db,stage_peak_max,neutral_pct,trim_pct,veto_pct,rev_dropouts,rev_min_db,rev_max_db,usable_pct,finite"

    @Test
    fun beforeAfterStabilityOnStressAndRealItems() {
        val root = V029TestSupport.repoRoot()
        val outDir = File(root, "docs/measurements/v029")
        val wavDir = File(outDir, "wav")
        wavDir.mkdirs()
        val rows = ArrayList<String>()
        val results = LinkedHashMap<String, V029TestSupport.Stab>()
        val tstats = LinkedHashMap<String, TickStats>()
        for (it in items()) {
            for (v28 in listOf(true, false)) {
                val o = V029Chain.run(v28, it.style, it.l, it.r)
                val st = V029TestSupport.stability(it.l, it.r, o.outL, o.outR)
                val ts = V029Chain.tickStats(o)
                val ver = if (v28) "v028" else "v029"
                rows += row(it.name, it.style.name, ver, st, ts, o)
                results["${it.name}|$ver"] = st
                tstats["${it.name}|$ver"] = ts
                if (it.wav) writeLevelMatchedPair(wavDir, it, ver, o)
            }
        }
        File(outDir, "stability_v029.csv").writeText(header + "\n" + rows.joinToString("\n") + "\n")

        // ---- v0.29 guarantees on every item
        for (it in items()) {
            val st = results["${it.name}|v029"]!!
            val ts = tstats["${it.name}|v029"]!!
            val p = "${it.name}: "
            assertEquals(p + "hard clip samples", 0, st.hardClipSamples)
            assertTrue(p + "finite output", st.finite)
            assertTrue(p + "neutral only on real silence (%.2f %%)".format(ts.neutralPct), ts.neutralPct <= 2.5)
            assertEquals(p + "no guardian emergency", 0.0, ts.vetoPct, 1e-9)
            assertEquals(p + "no reverb dropout", 0, ts.revDropouts)
            assertEquals(p + "no reverb recovery delay", 0, ts.revRecoveryMs)
            assertTrue(p + "reverb request stays in a musical range (%.1f..%.1f dB)".format(ts.revMinDb, ts.revMaxDb), ts.revMinDb >= -22.0 && ts.revMaxDb <= -5.0)
            assertTrue(p + "intelligence usable (%.1f %%)".format(ts.usablePct), ts.usablePct >= 98.0)
            assertTrue(p + "voice p05 %.2f dB > -5.2".format(st.voiceP05), st.voiceP05 > -5.2)
            assertTrue(p + "voice steps %.2f dB < 12".format(st.voiceStepMax), st.voiceStepMax < 12.0)
            assertTrue(p + "RMS delta %.2f dB within ±2".format(st.deltaRms), abs(st.deltaRms) <= 2.0)
            assertTrue(p + "body delta %.2f dB within ±2".format(st.deltaBody), abs(st.deltaBody) <= 2.0)
            assertTrue(p + "bass not boosted / not crushed (Δsub=%.2f dB)".format(st.deltaSub), st.deltaSub in -1.9..0.5)
            assertTrue(p + "voice/bass correlation %.2f > -0.70".format(st.voiceBassCorr), st.voiceBassCorr > -0.70)
            assertTrue(p + "no output gap", st.zeroGapMs <= 1.0)
        }

        // ---- v0.29 vs v0.28 comparisons
        for (it in items()) {
            val a = tstats["${it.name}|v028"]!!; val b = tstats["${it.name}|v029"]!!
            assertTrue("${it.name}: neutral % v029 ${b.neutralPct} <= v028 ${a.neutralPct}", b.neutralPct <= a.neutralPct + 0.05)
            assertTrue("${it.name}: guardian veto/trim % v029 ${b.vetoPct} <= v028 ${a.vetoPct}", b.vetoPct <= a.vetoPct + 0.05)
        }
        val drop28 = items().sumOf { tstats["${it.name}|v028"]!!.revDropouts }
        val drop29 = items().sumOf { tstats["${it.name}|v029"]!!.revDropouts }
        assertEquals("no reverb dropout in v0.29", 0, drop29)
        assertTrue("v0.28 had reverb dropouts on this panel ($drop28)", drop28 >= 1)

        // Bass-heavy voice panel: correlation, voice step, oscillations and dynamics improve.
        val bh = listOf("hot_bass_voice_director", "hot_bass_voice_cinematic", "hot_bass_voice_dreamscape")
        fun mean(keys: List<String>, ver: String, f: (V029TestSupport.Stab) -> Double): Double = keys.map { f(results["$it|$ver"]!!) }.average()
        // On the hot bass-heavy panel v0.29 keeps the voice intact (5th percentile ≥ -0.5 dB, no
        // voice loss) while the residual voice/bass coupling stays moderate (> -0.60) — the
        // remaining coupling comes from the engine limiter on coincident kick + voice peaks.
        assertTrue("voice not crushed on bass-heavy panel (p05 mean %.2f dB)".format(mean(bh, "v029") { it.voiceP05 }), mean(bh, "v029") { it.voiceP05 } > -0.5)
        assertTrue("voice never lost on bass-heavy panel (p05 min %.2f dB)".format(bh.minOf { results["$it|v029"]!!.voiceP05 }), bh.minOf { results["$it|v029"]!!.voiceP05 } > -1.0)
        assertTrue("voice/bass coupling stays moderate (%.2f > -0.60)".format(mean(bh, "v029") { it.voiceBassCorr }), mean(bh, "v029") { it.voiceBassCorr } > -0.60)
        assertTrue("voice/bass coupling is not stronger than v0.28 by more than 0.12", mean(bh, "v029") { it.voiceBassCorr } >= mean(bh, "v028") { it.voiceBassCorr } - 0.12)
        assertTrue("voice gain steps shrink on bass-heavy panel", mean(bh, "v029") { it.voiceStepMax } <= mean(bh, "v028") { it.voiceStepMax })
        assertTrue("voice gain oscillations shrink on bass-heavy panel", mean(bh, "v029") { it.voiceOscPerMin.toDouble() } <= mean(bh, "v028") { it.voiceOscPerMin.toDouble() })
        assertTrue("dynamics preserved better on bass-heavy panel", mean(bh, "v029") { it.dynRangeDelta } >= mean(bh, "v028") { it.dynRangeDelta })
        // Whole-render voice gain stays within ±1.5 dB of the source on the bass-heavy panel.
        assertTrue("whole-render voice gain within ±1.5 dB (v029)", mean(bh, "v029") { it.deltaVoice } in -1.5..1.5)
    }

    private fun writeLevelMatchedPair(wavDir: File, it: Item, ver: String, o: ChainOut) {
        val n = minOf(o.outL.size, o.outR.size, 10 * V029TestSupport.SR)
        val rms = V029TestSupport.stereoRms(o.outL, o.outR, 0, n)
        val peak = V029TestSupport.peakOf(o.outL, o.outR, 0, n)
        if (rms < 1e-9) return
        var gain = 0.10 / rms
        if (peak * gain > 0.98) gain = 0.98 / peak
        val l = FloatArray(n) { (o.outL[it] * gain).toFloat() }
        val r = FloatArray(n) { (o.outR[it] * gain).toFloat() }
        V029TestSupport.writeWav(File(wavDir, "before_after_${it.name}_$ver.wav"), l, r)
    }

    @Test
    fun reverbTailAfterPauseBeforeAfter() {
        val root = V029TestSupport.repoRoot()
        val outDir = File(root, "docs/measurements/v029")
        val wavDir = File(outDir, "wav")
        wavDir.mkdirs()
        val (hl, hr) = V029TestSupport.hotBassVoice()
        val n = 8 * V029TestSupport.SR
        val l = FloatArray(n); val r = FloatArray(n)
        System.arraycopy(hl, 0, l, 0, 3 * V029TestSupport.SR); System.arraycopy(hr, 0, r, 0, 3 * V029TestSupport.SR)
        val rows = ArrayList<String>()
        val tails = LinkedHashMap<String, DoubleArray>()
        for (v28 in listOf(true, false)) {
            val o = V029Chain.run(v28, AtmosphereStyle.DREAMSCAPE, l, r)
            val ts = V029Chain.tickStats(o)
            val w = doubleArrayOf(
                windowDb(o.outL, o.outR, 3.15, 3.35), windowDb(o.outL, o.outR, 3.50, 3.85),
                windowDb(o.outL, o.outR, 4.10, 4.60), windowDb(o.outL, o.outR, 5.50, 6.00),
            )
            val ver = if (v28) "v028" else "v029"
            tails[ver] = w
            rows += listOf(
                ver, String.format(Locale.ROOT, "%.2f", w[0]), String.format(Locale.ROOT, "%.2f", w[1]),
                String.format(Locale.ROOT, "%.2f", w[2]), String.format(Locale.ROOT, "%.2f", w[3]),
                ts.revDropouts.toString(), o.revTailHeldTicks.toString(),
                String.format(Locale.ROOT, "%.1f", ts.revMinDb), String.format(Locale.ROOT, "%.1f", ts.neutralPct),
            ).joinToString(",")
            V029TestSupport.writeWav(File(wavDir, "before_after_reverb_tail_$ver.wav"), o.outL.copyOf(6 * V029TestSupport.SR), o.outR.copyOf(6 * V029TestSupport.SR))
        }
        File(outDir, "tail_v029.csv").writeText("version,tail_0.15_0.35s_db,tail_0.5_0.85s_db,tail_1.1_1.6s_db,tail_2.5_3.0s_db,rev_dropouts,tail_held_ticks,rev_min_db,neutral_pct\n" + rows.joinToString("\n") + "\n")
        val a = tails["v028"]!!; val b = tails["v029"]!!
        // v0.28 muted the wet gain in ~150 ms: its tail at 0.5-0.85 s is far below the natural decay.
        assertTrue("v0.29 tail 0.5-0.85 s after pause is preserved (%.1f dB vs v0.28 %.1f dB)".format(b[1], a[1]), b[1] > a[1] + 5.0)
        assertTrue("v0.29 tail present 0.5-0.85 s after pause (%.1f dBFS > -48)".format(b[1]), b[1] > -48.0)
        assertTrue("v0.29 tail decays (%.1f > %.1f > %.1f > %.1f)".format(b[0], b[1], b[2], b[3]), b[0] > b[1] && b[1] > b[2] && b[2] > b[3])
    }

    private fun windowDb(l: FloatArray, r: FloatArray, fromS: Double, toS: Double): Double {
        val a = (fromS * V029TestSupport.SR).toInt(); val b = (toS * V029TestSupport.SR).toInt().coerceAtMost(minOf(l.size, r.size))
        return if (b <= a) -120.0 else V029TestSupport.db(V029TestSupport.stereoRms(l, r, a, b))
    }
}
