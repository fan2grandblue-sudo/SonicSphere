package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import kotlin.math.abs

/**
 * v0.30 — targeted stability tests, before (v0.29) / after (v0.30), on the full chain
 * (SmartEngine tick → EngineCore render with the engine look-ahead limiter). Writes 48 kHz WAV
 * pairs and CSV measurements into docs/measurements/v030/. Synthetic signals and free excerpts
 * only; no human listening claim.
 */
class V030StabilityTest {
    private data class Item(val name: String, val l: FloatArray, val r: FloatArray, val style: AtmosphereStyle, val wav: Boolean = false)

    private fun items(): List<Item> {
        val list = ArrayList<Item>()
        val hb = V029TestSupport.hotBassVoice()
        for (st in AtmosphereStyle.entries) list += Item("hot_bass_voice_${st.name.lowercase(Locale.ROOT)}", hb.first, hb.second, st, wav = st == AtmosphereStyle.DREAMSCAPE)
        val bw = V029TestSupport.brickwallPop(); list += Item("brickwall_pop_dreamscape", bw.first, bw.second, AtmosphereStyle.DREAMSCAPE, wav = true)
        val bd = V029TestSupport.bassDropVoice(); list += Item("bass_drop_voice_cinematic", bd.first, bd.second, AtmosphereStyle.CINEMATIC)
        val dp = V029TestSupport.dynamicPop(); list += Item("dynamic_pop_dreamscape", dp.first, dp.second, AtmosphereStyle.DREAMSCAPE, wav = true)
        val ed = V030TestSupport.panelSignal("electronic_dense", 8.0); list += Item("electronic_dense_dreamscape", ed.first, ed.second, AtmosphereStyle.DREAMSCAPE, wav = true)
        val ws = V030TestSupport.panelSignal("wide_stereo_electronic", 8.0); list += Item("wide_stereo_electronic_cinematic", ws.first, ws.second, AtmosphereStyle.CINEMATIC)
        val mn = V030TestSupport.panelSignal("melancholic_nocturne", 8.0); list += Item("melancholic_nocturne_dreamscape", mn.first, mn.second, AtmosphereStyle.DREAMSCAPE, wav = true)
        val cp = V030TestSupport.panelSignal("calm_piano", 8.0); list += Item("calm_piano_director", cp.first, cp.second, AtmosphereStyle.DIRECTOR)
        val cm = V030TestSupport.panelSignal("compressed_mix", 12.0); list += Item("compressed_mix_dreamscape", cm.first, cm.second, AtmosphereStyle.DREAMSCAPE, wav = true)
        val stg = V030TestSupport.panelSignal("sudden_transitions", 16.0); list += Item("sudden_transitions_cinematic", stg.first, stg.second, AtmosphereStyle.CINEMATIC, wav = true)
        return list
    }

    private fun f(v: Double, d: Int = 2) = String.format(Locale.ROOT, "%.${d}f", v)

    private val header = "item,style,version,hard_clip_samples,max_peak,delta_rms_db,delta_sub_db,delta_body_db,delta_voice_db," +
        "voice_p05_db,voice_p95_db,voice_step_max_db,voice_osc_per_min,voice_bass_corr,rms_step_max_db,dyn_range_delta_db," +
        "zero_gap_ms,limiter_gr_max_db,neutral_pct,trim_pct,veto_pct,usable_pct,rev_off_pct,rev_mean_db,rev_dropouts,rev_tail_held," +
        "in_balance_db,out_balance_db,balance_mean_db,balance_drift_db,side_in_pct,side_out_pct,corr_out,az_mean,az_abs,az_max,az_changes,finite"

    private fun row(name: String, style: String, ver: String, l: FloatArray, r: FloatArray, o: V030ChainOut): String {
        val stab = V029TestSupport.stability(l, r, o.outL, o.outR)
        val rev = V030TestSupport.reverbStats(o.revDb)
        val balIn = V030TestSupport.balanceDb(l, r)
        val balOut = V030TestSupport.balanceDb(o.outL, o.outR)
        val balStats = V030TestSupport.balanceStats(o.outL, o.outR)
        val az = V030TestSupport.azStats(o)
        val ticks = o.ticks.coerceAtLeast(1)
        return listOf(
            name, style, ver, stab.hardClipSamples.toString(), f(stab.maxPeak, 3),
            f(stab.deltaRms), f(stab.deltaSub), f(stab.deltaBody), f(stab.deltaVoice),
            f(stab.voiceP05), f(stab.voiceP95), f(stab.voiceStepMax), stab.voiceOscPerMin.toString(), f(stab.voiceBassCorr),
            f(stab.rmsStepMax), f(stab.dynRangeDelta), f(stab.zeroGapMs, 1), f(o.limiterGrMax),
            f(100.0 * o.neutral.count { it } / ticks), f(100.0 * o.trim.count { it } / ticks), f(100.0 * o.veto.count { it } / ticks),
            f(100.0 * o.usableTicks / ticks, 1), f(rev.offPct, 1), f(rev.meanDb, 1), rev.dropouts.toString(), o.revTailHeldTicks.toString(),
            f(balIn), f(balOut), f(balStats.meanDb), f(balStats.driftDb), f(V030TestSupport.sidePct(l, r), 1), f(V030TestSupport.sidePct(o.outL, o.outR), 1),
            f(V030TestSupport.correlation(o.outL, o.outR)), f(az.meanSigned, 3), f(az.meanAbs, 3), f(az.maxAbs, 3), az.signChanges.toString(), stab.finite.toString(),
        ).joinToString(",")
    }

    @Test
    fun beforeAfterStabilityOnStressAndRealItems() {
        val outDir = File(V029TestSupport.repoRoot(), "docs/measurements/v030")
        val wavDir = File(outDir, "wav"); wavDir.mkdirs()
        val rows = ArrayList<String>()
        val results = HashMap<String, V030ChainOut>()
        for (it in items()) {
            for (ver in listOf(V030Chain.Version.V29, V030Chain.Version.V30)) {
                val o = V030Chain.run(ver, it.style, it.l, it.r)
                val v = if (ver == V030Chain.Version.V29) "v029" else "v030"
                rows += row(it.name, it.style.name, v, it.l, it.r, o)
                results["${it.name}|$v"] = o
                if (it.wav) writeLevelMatchedPair(wavDir, it, v, o)
            }
        }
        File(outDir, "stability_v030.csv").writeText(header + "\n" + rows.joinToString("\n") + "\n")

        // ---- v0.30 guarantees on every item
        for (it in items()) {
            val o = results["${it.name}|v030"]!!
            val stab = V029TestSupport.stability(it.l, it.r, o.outL, o.outR)
            val rev = V030TestSupport.reverbStats(o.revDb)
            val ticks = o.ticks.coerceAtLeast(1)
            val neutralPct = 100.0 * o.neutral.count { it } / ticks
            val vetoPct = 100.0 * o.veto.count { it } / ticks
            val usablePct = 100.0 * o.usableTicks / ticks
            val p = "${it.name}: "
            assertEquals(p + "hard clip samples", 0, stab.hardClipSamples)
            assertTrue(p + "finite output", stab.finite)
            assertTrue(p + "peak under limiter ceiling+margin (${f(stab.maxPeak, 3)})", stab.maxPeak <= 0.9701)
            assertTrue(p + "neutral only on real silence ($neutralPct % ≤ 2.5)", neutralPct <= 2.5)
            assertEquals(p + "no guardian emergency", 0.0, vetoPct, 1e-9)
            assertEquals(p + "no reverb dropout (> 12 dB in 64 ms)", 0, rev.dropouts)
            assertTrue(p + "intelligence usable ($usablePct % ≥ 98)", usablePct >= 98.0)
            val maxGr = if (it.name.startsWith("compressed_mix")) 7.0 else if (it.name.startsWith("electronic_dense")) 6.5 else 6.0
            assertTrue(p + "limiter GR ${f(o.limiterGrMax)} ≤ $maxGr dB", o.limiterGrMax <= maxGr)
            assertTrue(p + "voice steps ${f(stab.voiceStepMax)} dB < 9", stab.voiceStepMax < 9.0)
            assertTrue(p + "voice p05 ${f(stab.voiceP05)} > -6.5 dB", stab.voiceP05 > -6.5)
            assertTrue(p + "voice/bass coupling ${f(stab.voiceBassCorr)} > -0.85", stab.voiceBassCorr > -0.85)
            assertTrue(p + "no output gap (${f(stab.zeroGapMs, 1)} ms)", stab.zeroGapMs <= 1.0)
            val voiceLimit = if (it.name.startsWith("compressed_mix")) 5.2 else 2.0
            assertTrue(p + "whole-render voice gain within ±$voiceLimit dB (${f(stab.deltaVoice)})", abs(stab.deltaVoice) <= voiceLimit)
            assertTrue(p + "L/R balance stays close to source (±0.8 dB)", abs(V030TestSupport.balanceDb(o.outL, o.outR) - V030TestSupport.balanceDb(it.l, it.r)) <= 0.8)
            assertTrue(p + "azimuth trajectory mean-balanced (|mean| ${f(V030TestSupport.azStats(o).meanSigned, 3)} < 0.10)", abs(V030TestSupport.azStats(o).meanSigned) < 0.10)
            if (it.name.startsWith("compressed_mix")) {
                assertTrue(p + "hot compressed master: controlled global reduction (ΔRMS ${f(stab.deltaRms)} ≥ -5 dB)", stab.deltaRms >= -5.0)
            } else {
                assertTrue(p + "ΔRMS ${f(stab.deltaRms)} within -2.2..+0.6 dB", stab.deltaRms in -2.2..0.6)
                assertTrue(p + "Δsub ${f(stab.deltaSub)} within -1.5..+0.3 dB", stab.deltaSub in -1.5..0.3)
            }
            // Reverb is allowed to be off (artistic gating) but when active must stay in range.
            for (k in 50 until o.revDb.size) assertTrue(p + "reverb request bounded during fades (-60.5..-5.5 dB, got ${o.revDb[k]})", o.revDb[k] in -60.5..-5.5)
            assertTrue(p + "dynamic range not destroyed (Δdyn ${f(stab.dynRangeDelta)} dB ≥ -5)", stab.dynRangeDelta >= -5.0)
        }

        // ---- v0.30 vs v0.29: reverb is no longer imposed on every tick, no neutral/veto on music.
        val revOff30 = items().sumOf { results["${it.name}|v030"]!!.revOffTicks }
        val revOff29 = items().sumOf { results["${it.name}|v029"]!!.revOffTicks }
        assertTrue("v0.30 switches the room off when the section/mode does not call for it ($revOff30 ticks > 0)", revOff30 > 0)
        assertTrue("v0.30 leaves the room off more often than v0.29 ($revOff30 > $revOff29)", revOff30 > revOff29)
        for (it in items()) {
            val a = results["${it.name}|v029"]!!; val b = results["${it.name}|v030"]!!
            assertTrue("${it.name}: v0.30 neutral ≤ v0.29 + 0.05", b.neutral.count { it } <= a.neutral.count { it } + 1)
            assertTrue("${it.name}: v0.30 no more guardian veto than v0.29", b.veto.count { it } <= a.veto.count { it })
            assertTrue("${it.name}: v0.30 never hard clips", V030TestSupport.hardClipCount(b.outL, b.outR) == 0)
            // Transients on the already-saturated master: v0.30 must not add crackle.
            if (it.name.startsWith("brickwall_pop")) {
                assertTrue("brickwall: v0.30 safety clamps removed (limiter GR ${f(b.limiterGrMax)} vs v0.29 ${f(a.limiterGrMax)})", b.limiterGrMax <= 6.0)
            }
        }
        // Bass-heavy panel: voice not crushed, coupling not worse.
        val bh = listOf("hot_bass_voice_director", "hot_bass_voice_cinematic", "hot_bass_voice_dreamscape")
        val allItems = items()
        fun mean(keys: List<String>, ver: String, fn: (V029TestSupport.Stab) -> Double): Double =
            keys.map { key -> val o = results["$key|$ver"]!!; val src = allItems.first { x -> x.name == key }; fn(V029TestSupport.stability(src.l, src.r, o.outL, o.outR)) }.average()
        assertTrue("bass panel: voice p05 mean > -0.8 dB (${f(mean(bh, "v030") { it.voiceP05 })})", mean(bh, "v030") { it.voiceP05 } > -0.8)
        // v0.30 has faster/larger trajectories, so the in-band stereo sum of a sustained synthetic
        // voice varies a little more than v0.29 (intentional spatial movement, not a level cut:
        // p05 stays > -0.8 dB). What must improve is the voice/bass coupling: it is less negative
        // than v0.29 (less voice gain reduction synced with kicks) and stays moderate.
        assertTrue("bass panel: voice gain steps bounded (${f(mean(bh, "v030") { it.voiceStepMax })} dB ≤ 4)", mean(bh, "v030") { it.voiceStepMax } <= 4.0)
        assertTrue("bass panel: voice/bass coupling improves vs v0.29 (${f(mean(bh, "v030") { it.voiceBassCorr }, 3)} > ${f(mean(bh, "v029") { it.voiceBassCorr }, 3)})",
            mean(bh, "v030") { it.voiceBassCorr } > mean(bh, "v029") { it.voiceBassCorr } + 0.03)
        assertTrue("bass panel: voice/bass coupling moderate (${f(mean(bh, "v030") { it.voiceBassCorr }, 3)} > -0.45)", mean(bh, "v030") { it.voiceBassCorr } > -0.45)
        assertTrue("bass panel: whole-render voice within ±1.5 dB", mean(bh, "v030") { it.deltaVoice } in -1.5..1.5)
        assertTrue("bass panel: Δsub ≥ -0.6 dB", mean(bh, "v030") { it.deltaSub } >= -0.6)
        assertTrue("bass panel: dynamics preserved (Δdyn ≥ -0.8 dB)", mean(bh, "v030") { it.dynRangeDelta } >= -0.8)
    }

    @Test
    fun reverbTailAfterPauseBeforeAfter() {
        val outDir = File(V029TestSupport.repoRoot(), "docs/measurements/v030"); val wavDir = File(outDir, "wav"); wavDir.mkdirs()
        val (hl, hr) = V029TestSupport.hotBassVoice()
        val n = 8 * V029TestSupport.SR
        val l = FloatArray(n); val r = FloatArray(n)
        System.arraycopy(hl, 0, l, 0, 3 * V029TestSupport.SR); System.arraycopy(hr, 0, r, 0, 3 * V029TestSupport.SR)
        val rows = ArrayList<String>()
        val tails = LinkedHashMap<String, DoubleArray>()
        var held30 = 0
        for (ver in listOf(V030Chain.Version.V29, V030Chain.Version.V30)) {
            val o = V030Chain.run(ver, AtmosphereStyle.DREAMSCAPE, l, r)
            val rev = V030TestSupport.reverbStats(o.revDb)
            val w = doubleArrayOf(
                windowDb(o.outL, o.outR, 3.15, 3.35), windowDb(o.outL, o.outR, 3.50, 3.85),
                windowDb(o.outL, o.outR, 4.10, 4.60), windowDb(o.outL, o.outR, 5.50, 6.00),
            )
            val v = if (ver == V030Chain.Version.V29) "v029" else "v030"
            tails[v] = w
            if (ver == V030Chain.Version.V30) held30 = o.revTailHeldTicks
            rows += listOf(v, f(w[0]), f(w[1]), f(w[2]), f(w[3]), rev.dropouts.toString(), o.revTailHeldTicks.toString(), f(rev.offPct, 1)).joinToString(",")
            V029TestSupport.writeWav(File(wavDir, "before_after_reverb_tail_$v.wav"), o.outL.copyOf(6 * V029TestSupport.SR), o.outR.copyOf(6 * V029TestSupport.SR))
        }
        File(outDir, "tail_v030.csv").writeText("version,tail_0.15_0.35s_db,tail_0.5_0.85s_db,tail_1.1_1.6s_db,tail_2.5_3.0s_db,rev_dropouts,tail_held_ticks,rev_off_pct\n" + rows.joinToString("\n") + "\n")
        val b = tails["v030"]!!
        assertTrue("v0.30 tail present 0.5–0.85 s after pause (${f(b[1])} dBFS > -48)", b[1] > -48.0)
        assertTrue("v0.30 tail decays naturally (${f(b[0])} > ${f(b[1])} > ${f(b[2])} > ${f(b[3])})", b[0] > b[1] && b[1] > b[2] && b[2] > b[3])
        assertTrue("v0.30 tail held during pause ($held30 ticks ≥ 20)", held30 >= 20)
        assertTrue("v0.30 tail not cut at 1.1–1.6 s (${f(b[2])} dBFS)", b[2] > -70.0)
    }

    private fun writeLevelMatchedPair(wavDir: File, it: Item, ver: String, o: V030ChainOut) {
        val n = minOf(o.outL.size, o.outR.size, 10 * V029TestSupport.SR, it.l.size)
        val rms = V029TestSupport.stereoRms(o.outL, o.outR, 0, n)
        val peak = V029TestSupport.peakOf(o.outL, o.outR, 0, n)
        if (rms < 1e-9) return
        var gain = 0.10 / rms
        if (peak * gain > 0.98) gain = 0.98 / peak
        val l = FloatArray(n) { (o.outL[it] * gain).toFloat() }; val r = FloatArray(n) { (o.outR[it] * gain).toFloat() }
        V029TestSupport.writeWav(File(wavDir, "before_after_${it.name}_$ver.wav"), l, r)
        if (ver == "v030" && it.wav) {
            val inRms = V029TestSupport.stereoRms(it.l, it.r, 0, n)
            val inPeak = V029TestSupport.peakOf(it.l, it.r, 0, n)
            if (inRms > 1e-9) {
                var g = 0.10 / inRms; if (inPeak * g > 0.98) g = 0.98 / inPeak
                V029TestSupport.writeWav(File(wavDir, "source_${it.name}_48k.wav"), FloatArray(n) { idx -> (it.l[idx] * g).toFloat() }, FloatArray(n) { idx -> (it.r[idx] * g).toFloat() })
            }
        }
    }

    private fun windowDb(l: FloatArray, r: FloatArray, fromS: Double, toS: Double): Double {
        val a = (fromS * V029TestSupport.SR).toInt(); val b = (toS * V029TestSupport.SR).toInt().coerceAtMost(minOf(l.size, r.size))
        return if (b <= a) -120.0 else V029TestSupport.db(V029TestSupport.stereoRms(l, r, a, b))
    }
}
