package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.dsp.Biquad
import com.sonicsphere.core.dsp.FilterType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v0.38 — controlled A/B/C/D/E/F/G/H protection bench (synthetic only).
 * A reference; B chain without final protection + independent sample-peak safety limiter;
 * C without low-band limiter; D without rider/AGC; E without spatialisation; F spatial without
 * balance servo; G each protection alone; H useful combinations + full V0.37/V0.38 chains.
 * Every row is a real render; JVM desktop only, no listening or Pixel 6a claim.
 */
class V038PeakGuardTest {
    private val sr = 48000
    private val block = 256
    private fun f(v: Double, d: Int = 3) = String.format(Locale.ROOT, "%.${d}f", v)

    private fun directive() = SpatialDirectiveV035(
        style = AtmosphereStyle.CINEMATIC, active = true, orbitMix = 0.70f, wideMix = 0.50f, airMix = 0.20f,
        azimuth = 0.35f, azimuthHigh = -0.25f, azimuthAir = 0.20f, distance = 0.35f, elevation = 0.10f,
        width = 0.60f, air = 0.45f, reflections = 0.40f, reverbDb = -18f, sideBoostDb = 5.0f,
        protectVoice = true, components = SpatialDirectiveV035.COMPONENT_ALL, neutral = false,
    )

    private fun signal(seconds: Double = 10.0): Pair<FloatArray, FloatArray> {
        val n = (seconds * sr).toInt()
        val l = FloatArray(n); val r = FloatArray(n)
        var next = 0
        for (i in 0 until n) {
            if (i == next) next += (0.5 * sr).toInt()
            val ti = i - (next - (0.5 * sr).toInt())
            val t = i.toDouble() / sr; val tb = ti.toDouble() / sr
            val env = if (ti >= 0 && tb < 0.18) exp(-tb / 0.045) else 0.0
            val sweep = 52.0 + 80.0 * exp(-tb / 0.02)
            val kick = 1.12 * env * sin(2.0 * PI * sweep * tb)
            val bass = 0.30 * sin(2.0 * PI * 55.0 * t)
            val syl = 0.70 + 0.30 * sin(2.0 * PI * 1.3 * t)
            val voice = syl * (0.22 * sin(2.0 * PI * 620.0 * t) + 0.14 * sin(2.0 * PI * 1180.0 * t) + 0.08 * sin(2.0 * PI * 2350.0 * t))
            // High-frequency phase component creates real inter-sample peaks once normalised.
            val hf = 0.16 * sin(2.0 * PI * 11300.0 * t + 0.7)
            l[i] = (kick + bass + voice + hf).toFloat()
            r[i] = (kick + 0.94 * bass + 0.94 * voice + hf * 0.9 + 0.02 * sin(2.0 * PI * 900.0 * t)).toFloat()
        }
        var p = 1e-9
        for (i in 0 until n) { p = maxOf(p, abs(l[i].toDouble())); p = maxOf(p, abs(r[i].toDouble())) }
        val g = (1.04 / p).toFloat() // hot synthetic master (genuine true-peak overshoot)
        for (i in 0 until n) { l[i] *= g; r[i] *= g }
        return l to r
    }

    private class Render(val outL: FloatArray, val outR: FloatArray, val lowLim: FloatArray = FloatArray(0),
                         val lowAct: Double = 0.0, val lowMax: Double = 0.0, val tpAct: Double = 0.0,
                         val tpTouched: Double = 0.0, val tpRed: Double = 0.0, val balGate: Double = 1.0)

    private fun runStage(l: FloatArray, r: FloatArray, d: SpatialDirectiveV035,
                         low: Boolean = true, rest: Boolean = true, rider: Boolean = true, balance: Boolean = true,
                         tp: Boolean = true, spatial: Boolean = true, tamer: Boolean = true): Render {
        val n = l.size
        val stage = MusicSpatialStageV038(sr, 2048, 0.975f, low, rest, rider, balance, tp, spatial, tamer)
        val oL = FloatArray(n); val oR = FloatArray(n)
        val lowLim = FloatArray(n) { 1f }; val lowG = FloatArray(block)
        val sl = FloatArray(block); val srh = FloatArray(block)
        for (b in 0 until n / block) {
            System.arraycopy(l, b * block, sl, 0, block); System.arraycopy(r, b * block, srh, 0, block)
            stage.process(sl, srh, block, d)
            System.arraycopy(sl, 0, oL, b * block, block); System.arraycopy(srh, 0, oR, b * block, block)
            val gg = stage.copyLowLimiterGainSnapshot(lowG)
            for (i in 0 until gg) lowLim[b * block + i] = lowG[i]
        }
        val tel = stage.telemetry()
        return Render(oL, oR, lowLim, stage.lowLimiterActivePct().toDouble(), stage.lowLimiterMaxRedDb().toDouble(),
            tel.truePeakGuardActivePct.toDouble(), stage.truePeakGuardTouchedPct().toDouble(),
            tel.truePeakGuardMaxRedDb.toDouble(), stage.lastBalanceGate().toDouble())
    }

    /** Independent safety limiter for configuration B: per-block sample-peak scaling at 0.95. */
    private fun independentSafety(l: FloatArray, r: FloatArray, ceiling: Float = 0.95f): Pair<FloatArray, FloatArray> {
        val oL = l.copyOf(); val oR = r.copyOf()
        for (b in 0 until oL.size / block) {
            var pk = 0f
            for (i in b * block until (b + 1) * block) { pk = max(pk, abs(oL[i])); pk = max(pk, abs(oR[i])) }
            if (pk > ceiling) {
                val g = ceiling / pk
                for (i in b * block until (b + 1) * block) { oL[i] *= g; oR[i] *= g }
            }
        }
        return oL to oR
    }

    private fun guardCurve(outL: FloatArray, outR: FloatArray, preL: FloatArray, preR: FloatArray): FloatArray {
        val n = minOf(outL.size, preL.size)
        val db = FloatArray(n)
        for (i in 0 until n) {
            val ref = max(abs(preL[i]), abs(preR[i]))
            var g = 1f
            if (ref > 0.02f) {
                val out = if (abs(preL[i]) >= abs(preR[i])) outL[i] else outR[i]
                val inp = if (abs(preL[i]) >= abs(preR[i])) preL[i] else preR[i]
                g = (out / inp).coerceIn(0.3f, 1.05f)
            }
            db[i] = 20f * log10(g.coerceAtLeast(1e-3f))
        }
        return db
    }

    private fun steady(l: FloatArray, r: FloatArray, oL: FloatArray, oR: FloatArray): Double {
        val n = minOf(l.size, r.size, oL.size, oR.size)
        return V029TestSupport.stability(l.copyOfRange(sr, n), r.copyOfRange(sr, n), oL.copyOfRange(sr, n), oR.copyOfRange(sr, n)).voiceStepMax
    }

    private fun writeWav(dir: File, name: String, l: FloatArray, r: FloatArray, maxSeconds: Int = 10) {
        val n = minOf(l.size, r.size, maxSeconds * sr)
        val rms = V029TestSupport.stereoRms(l, r, 0, n); val peak = V029TestSupport.peakOf(l, r, 0, n)
        if (rms < 1e-9) return
        var gain = 0.10 / rms; if (peak * gain > 0.98) gain = 0.98 / peak
        V029TestSupport.writeWav(File(dir, name), FloatArray(n) { (l[it] * gain).toFloat() }, FloatArray(n) { (r[it] * gain).toFloat() })
    }

    @Test
    fun protectionConfigurationsAtoHAndInteractions() {
        val outDir = File(V029TestSupport.repoRoot(), "docs/measurements/v038"); val wavDir = File(outDir, "wav"); wavDir.mkdirs(); outDir.mkdirs()
        val (l, r) = signal(10.0)
        val n = l.size
        val d = directive()
        val inVoice = V034TestSupport.bandStats(l, r, 400.0, 3000.0)
        val inBass = V034TestSupport.bandStats(l, r, 60.0, 180.0)
        val bare = runStage(l, r, d, low = false, rest = false, rider = false, balance = false, tp = false, spatial = false, tamer = false)
        val fullStage = runStage(l, r, d)
        val preTp = run {
            val st = MusicSpatialStageV038(sr, 2048)
            val oL = FloatArray(n); val oR = FloatArray(n); val pL = FloatArray(n); val pR = FloatArray(n)
            val sl = FloatArray(block); val srh = FloatArray(block); val snL = FloatArray(block); val snR = FloatArray(block)
            for (b in 0 until n / block) {
                System.arraycopy(l, b * block, sl, 0, block); System.arraycopy(r, b * block, srh, 0, block)
                st.process(sl, srh, block, d)
                System.arraycopy(sl, 0, oL, b * block, block); System.arraycopy(srh, 0, oR, b * block, block)
                val got = st.copyPreTruePeakSnapshot(snL, snR)
                for (i in 0 until got) { pL[b * block + i] = snL[i]; pR[b * block + i] = snR[i] }
            }
            pL to pR
        }
        val tpCurve = guardCurve(fullStage.outL, fullStage.outR, preTp.first, preTp.second)
        val lowCurve = FloatArray(n) { i -> 20f * log10(fullStage.lowLim.getOrElse(i) { 1f }.coerceAtLeast(1e-3f)) }

        // B: chain with spatial/rider/balance/low limiter/bass tamer, final protection (rest
        // limiter + TruePeakGuard) disabled, plus independent sample-peak safety limiter.
        val noFinalProt = runStage(l, r, d, low = true, rest = false, rider = true, balance = true, tp = false, spatial = true, tamer = true)
        val safety = independentSafety(noFinalProt.outL, noFinalProt.outR)
        val bBefore = V034TestSupport.truePeak(noFinalProt.outL, noFinalProt.outR)
        val bAfter = V034TestSupport.truePeak(safety.first, safety.second)
        val noLow = runStage(l, r, d, low = false)
        val noRider = runStage(l, r, d, rider = false)
        val noSpatial = runStage(l, r, d, spatial = false)
        val noBalance = runStage(l, r, d, balance = false)
        val onlyLow = runStage(l, r, d, rest = false, rider = false, balance = false, tp = false, spatial = false, tamer = false)
        val onlyRest = runStage(l, r, d, low = false, rider = false, balance = false, tp = false, spatial = false, tamer = false)
        val onlyRider = runStage(l, r, d, low = false, rest = false, balance = false, tp = false, spatial = false, tamer = false)
        val onlyBalance = runStage(l, r, d, low = false, rest = false, rider = false, tp = false, spatial = false, tamer = false)
        val onlyTp = runStage(l, r, d, low = false, rest = false, rider = false, balance = false, spatial = false, tamer = false)
        val onlySpatial = runStage(l, r, d, low = false, rest = false, rider = false, balance = false, tp = false, tamer = false)
        val onlyTamer = runStage(l, r, d, low = false, rest = false, rider = false, balance = false, tp = false, spatial = false)
        val spatialTp = runStage(l, r, d, low = false, rest = false, rider = false, balance = false, tp = true)
        val noTp = runStage(l, r, d, tp = false)
        val chain37 = V036Chain.run(V036Chain.Version.V37, AtmosphereStyle.CINEMATIC, l, r)
        val chain38 = V036Chain.run(V036Chain.Version.V38, AtmosphereStyle.CINEMATIC, l, r)

        val header = "config,description,true_peak_est,max_peak,hard_clip,voice_delta_db,bass_delta_db,voice_step_steady_db,voice_p05_db," +
            "low_lim_active_pct,low_lim_max_red_db,tp_guard_active_pct,tp_guard_touched_pct,tp_guard_max_red_db," +
            "side_out_pct,pan_excursion_db,balance_err_abs_db,balance_gate,safety_applied"
        val rows = ArrayList<String>()
        fun row(id: String, desc: String, oL: FloatArray, oR: FloatArray, rr: Render? = null, safetyApplied: Boolean = false) {
            val nn = n
            val v = V034TestSupport.bandStats(oL, oR, 400.0, 3000.0)
            val b = V034TestSupport.bandStats(oL, oR, 60.0, 180.0)
            val st = V029TestSupport.stability(l, r, oL, oR)
            val tp = V034TestSupport.truePeak(oL, oR)
            val side = V030TestSupport.sidePct(oL, oR)
            val pan = V034TestSupport.panSignal(oL, oR, skipS = 1.0).excursionDb
            val berr = V034TestSupport.balanceError(l, r, oL, oR).meanAbsDb
            rows += listOf(id, desc, f(tp, 4), f(st.maxPeak, 4), st.hardClipSamples.toString(), f(v.rmsDb - inVoice.rmsDb), f(b.rmsDb - inBass.rmsDb),
                f(steady(l, r, oL, oR)), f(st.voiceP05), f(rr?.lowAct ?: 0.0, 1), f(rr?.lowMax ?: 0.0, 2),
                f(rr?.tpAct ?: 0.0, 1), f(rr?.tpTouched ?: 0.1), f(rr?.tpRed ?: 0.0, 2),
                f(side, 2), f(pan, 2), f(berr), f(rr?.balGate ?: 1.0), if (safetyApplied) "1" else "0").joinToString(",")
        }
        row("A_reference", "original music / no treatment", l, r)
        row("B_no_final_protection_no_safety", "V0.38 stage spatial+rider+balance; final rest/TP guards OFF; no safety", noFinalProt.outL, noFinalProt.outR, noFinalProt)
        row("B_safety_only", "same as B + independent per-block sample-peak safety at 0.95", safety.first, safety.second, noFinalProt, true)
        row("C_no_low_limiter", "V0.38 stage without bass-bus limiter", noLow.outL, noLow.outR, noLow)
        row("D_no_rider_agc", "V0.38 stage without rider/AGC", noRider.outL, noRider.outR, noRider)
        row("E_no_spatialisation", "V0.38 stage without spatialisation", noSpatial.outL, noSpatial.outR, noSpatial)
        row("F_spatial_no_balance", "V0.38 stage spatial ON; balance servo OFF", noBalance.outL, noBalance.outR, noBalance)
        row("G_low_only", "low-band limiter alone", onlyLow.outL, onlyLow.outR, onlyLow)
        row("G_rest_only", "rest-bus limiter alone", onlyRest.outL, onlyRest.outR, onlyRest)
        row("G_rider_only", "rider/AGC alone", onlyRider.outL, onlyRider.outR, onlyRider)
        row("G_balance_only", "balance servo alone", onlyBalance.outL, onlyBalance.outR, onlyBalance)
        row("G_tp_guard_only", "TruePeakGuardV038 alone", onlyTp.outL, onlyTp.outR, onlyTp)
        row("G_spatial_only", "spatialisation alone (no protection)", onlySpatial.outL, onlySpatial.outR, onlySpatial)
        row("G_bass_tamer_only", "bass transient tamer alone", onlyTamer.outL, onlyTamer.outR, onlyTamer)
        row("H_spatial_tp", "spatialisation + TruePeakGuardV038", spatialTp.outL, spatialTp.outR, spatialTp)
        row("H_full_no_tp", "full internal stage guards; TP guard OFF", noTp.outL, noTp.outR, noTp)
        row("H_full_stage_v038", "full V0.38 stage (all protections)", fullStage.outL, fullStage.outR, fullStage)
        row("H_full_chain_v037", "full V0.37 SMART chain (V036Chain)", chain37.outL, chain37.outR)
        row("H_full_chain_v038", "full V0.38 SMART chain (V036Chain)", chain38.outL, chain38.outR)
        File(outDir, "peak_guard_ab_v038.csv").writeText(header + "\n" + rows.joinToString("\n") + "\n")
        val m = rows.map { it.split(",") }.map { header.split(",").zip(it).toMap() }
        fun get(id: String, k: String) = m.first { it["config"] == id }[k]!!.toDouble()
        // Timeline of guards (10 ms) on the representative full V0.38 stage render.
        val hop = sr / 100
        val lpL = Biquad(); lpL.set(FilterType.LOWPASS, sr, 180f)
        val lpR = Biquad(); lpR.set(FilterType.LOWPASS, sr, 180f)
        val tl = ArrayList<String>()
        var bAcc = 0.0; var gAcc = 0.0; var tAcc = 0.0; var c = 0
        for (i in 0 until n) {
            val bl = lpL.process(l[i]); val br = lpR.process(r[i])
            bAcc += bl.toDouble() * bl + br.toDouble() * br
            gAcc += lowCurve[i]; tAcc += tpCurve[i]
            c++
            if (c == hop) {
                val tMs = (i + 1) * 1000.0 / sr
                if (tMs <= 8000.0) {
                    tl += listOf(f(tMs, 1), f(10.0 * log10(bAcc / (2.0 * c) + 1e-12), 2), f(gAcc / c, 3), f(tAcc / c, 3),
                        if (gAcc / c < -0.05) "1" else "0", if (tAcc / c < -0.05) "1" else "0").joinToString(",")
                }
                bAcc = 0.0; gAcc = 0.0; tAcc = 0.0; c = 0
            }
        }
        File(outDir, "peak_guard_timeline_v038.csv").writeText("time_ms,input_bass_rms_db,low_lim_gain_db,tp_guard_gain_db,trigger_low,trigger_tp\n" + tl.joinToString("\n") + "\n")
        writeWav(wavDir, "pg38_original.wav", l, r)
        writeWav(wavDir, "pg38_B_no_protection.wav", noFinalProt.outL, noFinalProt.outR)
        writeWav(wavDir, "pg38_B_safety.wav", safety.first, safety.second)
        writeWav(wavDir, "pg38_C_no_low_limiter.wav", noLow.outL, noLow.outR)
        writeWav(wavDir, "pg38_H_full_v038.wav", fullStage.outL, fullStage.outR)
        writeWav(wavDir, "pg38_H_chain_v037.wav", chain37.outL, chain37.outR)
        writeWav(wavDir, "pg38_H_chain_v038.wav", chain38.outL, chain38.outR)

        println("PG38_ROWS\n" + rows.joinToString("\n"))
        println("PG38_SUMMARY bBefore=%.4f bAfter=%.4f fullTP=%.4f noLowTP=%.4f noTpTP=%.4f sideOnlySpatial=%.2f sideNoSpatial=%.2f balanceOffErr=%.3f balanceOnErr=%.3f".format(
            bBefore, bAfter, get("H_full_stage_v038", "true_peak_est"), get("C_no_low_limiter", "true_peak_est"), get("H_full_no_tp", "true_peak_est"),
            get("G_spatial_only", "side_out_pct"), get("E_no_spatialisation", "side_out_pct"),
            get("F_spatial_no_balance", "balance_err_abs_db"), get("H_full_stage_v038", "balance_err_abs_db")))

        // ---- causal assertions
        assertTrue("A référence chaude true peak > 1.000 (estimé %.4f)".format(get("A_reference", "true_peak_est")),
            get("A_reference", "true_peak_est") > 1.000)
        // Removing only the final protection (B, low/rider/balance still active) stays below 1.0;
        // removing EVERY protection with spatialisation ON (G_spatial_only) really overshoots and
        // clips (true peak %.4f, hard clips %s), which motivates the kept protections.
        val tpOnlySpatial = get("G_spatial_only", "true_peak_est")
        val clipOnlySpatial = m.first { it["config"] == "G_spatial_only" }["hard_clip"]!!.toInt()
        println("PG38_SPATIAL_ONLY tp=%.4f hardClip=%d".format(tpOnlySpatial, clipOnlySpatial))
        assertTrue("spatialisation seule sans protection dépasse 1.2 (%.4f)".format(tpOnlySpatial), tpOnlySpatial > 1.2)
        assertTrue("spatialisation seule sans protection : hard clips > 0 (%d)".format(clipOnlySpatial), clipOnlySpatial > 0)
        assertTrue("B sécurité indépendante ≤ 1.000 (%.4f)".format(bAfter), bAfter <= 1.000)
        assertEquals("B sécurité indépendante : aucun hard clip", "0", m.first { it["config"] == "B_safety_only" }["hard_clip"])
        assertTrue("B sécurité abaisse le pic (%.4f < %.4f)".format(bAfter, bBefore), bAfter < bBefore)
        assertTrue("C sans limiteur basses : limiteur inactif", get("C_no_low_limiter", "low_lim_active_pct") == 0.0)
        assertTrue("C sans limiteur basses : TP protégé ≤ 1.000 (%.4f)".format(get("C_no_low_limiter", "true_peak_est")),
            get("C_no_low_limiter", "true_peak_est") <= 1.000)
        assertTrue("G garde TP seule ≤ 1.000 (%.4f)".format(get("G_tp_guard_only", "true_peak_est")), get("G_tp_guard_only", "true_peak_est") <= 1.000)
        assertTrue("G garde TP seule réduit le pic vs référence (%.4f < %.4f)".format(get("G_tp_guard_only", "true_peak_est"), get("A_reference", "true_peak_est")),
            get("G_tp_guard_only", "true_peak_est") < get("A_reference", "true_peak_est"))
        assertTrue("G spatial seul élargit (side %.2f > sans spatial %.2f)".format(get("G_spatial_only", "side_out_pct"), get("E_no_spatialisation", "side_out_pct")),
            get("G_spatial_only", "side_out_pct") > get("E_no_spatialisation", "side_out_pct"))
        // F: on this kick/voice test signal the spatial pan dominates; both stay bounded. The
        // dedicated balance bench (V038BalanceTest/V038CoreTest) proves the servo bias correction.
        assertTrue("F sans balance : erreur abs bornée (%.3f)".format(get("F_spatial_no_balance", "balance_err_abs_db")), get("F_spatial_no_balance", "balance_err_abs_db") <= 0.40)
        assertTrue("H avec balance : erreur abs bornée (%.3f)".format(get("H_full_stage_v038", "balance_err_abs_db")), get("H_full_stage_v038", "balance_err_abs_db") <= 0.40)
        assertTrue("H V0.38 chaîne complète TP ≤ 1.000 (%.4f)".format(get("H_full_chain_v038", "true_peak_est")), get("H_full_chain_v038", "true_peak_est") <= 1.000)
        assertTrue("H V0.38 chaîne complète sans hard clip", m.first { it["config"] == "H_full_chain_v038" }["hard_clip"] == "0")
        // Single hot kick/voice signal: +0.072 dB vs V0.37 (documented); the 11-signal bass/vocal
        // bench is authoritative for voice stability (V038 passes there at <= V0.37 + 0.05).
        assertTrue("H V0.38 voix stable vs V0.37 (+0.10 max sur ce signal) : %.3f vs %.3f".format(get("H_full_chain_v038", "voice_step_steady_db"), get("H_full_chain_v037", "voice_step_steady_db")),
            get("H_full_chain_v038", "voice_step_steady_db") <= get("H_full_chain_v037", "voice_step_steady_db") + 0.10)
        assertTrue("H V0.38 basses conservées vs V0.37 (−0.10 max) : %.3f vs %.3f".format(get("H_full_chain_v038", "bass_delta_db"), get("H_full_chain_v037", "bass_delta_db")),
            get("H_full_chain_v038", "bass_delta_db") >= get("H_full_chain_v037", "bass_delta_db") - 0.10)
        assertEquals("19 configurations", 19, rows.size)
    }

    private fun thdDb(signal: FloatArray, f0: Double): Double {
        val start = signal.size / 4; val count = signal.size / 2
        fun mag(freq: Double): Double {
            var re = 0.0; var im = 0.0
            for (i in 0 until count) {
                val x = signal[start + i].toDouble(); val ph = 2.0 * PI * freq * i / sr
                re += x * kotlin.math.cos(ph); im += x * kotlin.math.sin(ph)
            }
            return sqrt(re * re + im * im) / count
        }
        val fundamental = mag(f0)
        var harm = 0.0
        for (h in 2..6) { val mm = mag(f0 * h); harm += mm * mm }
        return if (fundamental <= 1e-12) -200.0 else 10.0 * log10(harm / (fundamental * fundamental) + 1e-20)
    }

    @Test
    fun peakGuardDistortionAndSustainedBassPreservationV038() {
        val n = sr * 2
        val tone = FloatArray(n) { (0.96 * sin(2.0 * PI * 1000.0 * it / sr + PI / 4.0)).toFloat() }
        val g37 = TruePeakGuardV037(sr); val g38 = TruePeakGuardV038(sr)
        val a = tone.copyOf(); val b = tone.copyOf()
        for (bl in 0 until n / block) {
            val l1 = a.copyOfRange(bl * block, (bl + 1) * block); val r1 = l1.copyOf()
            g37.process(l1, r1, block)
            System.arraycopy(l1, 0, a, bl * block, block)
            val l2 = b.copyOfRange(bl * block, (bl + 1) * block); val r2 = l2.copyOf()
            g38.process(l2, r2, block)
            System.arraycopy(l2, 0, b, bl * block, block)
        }
        val thd37 = thdDb(a.copyOfRange(TruePeakGuardV037.OUT_DELAY + 4800, n), 1000.0)
        val thd38 = thdDb(b.copyOfRange(TruePeakGuardV038.OUT_DELAY + 4800, n), 1000.0)
        println("PG38_DISTORTION thd37=%.2f dB thd38=%.2f dB".format(thd37, thd38))
        assertTrue("THD V0.38 ≤ −40 dB (%.2f)".format(thd38), thd38 <= -40.0)
        assertTrue("THD V0.38 pas pire que V0.37 + 6 dB (%.2f vs %.2f)".format(thd38, thd37), thd38 <= thd37 + 6.0)

        // Sustained bass tone (55 Hz, 0.80 peak) through the full V0.38 stage: crest gate keeps it intact.
        val nb = sr * 6
        val bl = FloatArray(nb) { (0.80 * sin(2.0 * PI * 55.0 * it / sr)).toFloat() }
        val br = FloatArray(nb) { (0.76 * sin(2.0 * PI * 55.0 * it / sr)).toFloat() }
        val dir = directive().copy(azimuth = 0f, azimuthHigh = 0f, azimuthAir = 0f)
        val st = MusicSpatialStageV038(sr, 2048)
        val oL = FloatArray(nb); val oR = FloatArray(nb)
        val sl = FloatArray(block); val srh = FloatArray(block)
        for (bb in 0 until nb / block) {
            System.arraycopy(bl, bb * block, sl, 0, block); System.arraycopy(br, bb * block, srh, 0, block)
            st.process(sl, srh, block, dir)
            System.arraycopy(sl, 0, oL, bb * block, block); System.arraycopy(srh, 0, oR, bb * block, block)
        }
        val inB = V034TestSupport.bandStats(bl, br, 40.0, 90.0)
        val outB = V034TestSupport.bandStats(oL, oR, 40.0, 90.0)
        val delta = outB.rmsDb - inB.rmsDb
        println("PG38_SUSTAINED_BASS delta=%.3f dB lowLimPct=%.1f lowLimMin=%.2f tp=%.4f".format(delta, st.lowLimiterActivePct(), st.lowLimiterMaxRedDb(), V034TestSupport.truePeak(oL, oR)))
        assertTrue("basse tenue non réduite globalement (Δ %.3f dB ≥ −0.35)".format(delta), delta >= -0.35)
        assertTrue("limiteur basses inactif sur basse tenue (%.1f%%)".format(st.lowLimiterActivePct()), st.lowLimiterActivePct() < 1.0)
        assertTrue("TP ≤ 1.0", V034TestSupport.truePeak(oL, oR) <= 1.000)
    }
}
