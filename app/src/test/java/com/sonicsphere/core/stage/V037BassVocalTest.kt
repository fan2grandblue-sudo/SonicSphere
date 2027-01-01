package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

/**
 * v0.37 controlled bass/vocal interaction bench (synthetic only; no Grand Blue / Cyberpunk audio
 * files are present). Every item is rendered through the real chain for v0.34/v0.35/v0.36/v0.37
 * in the 3 modes, plus a V0.37 fixed-directive 5-stage breakdown (source, bands/dry,
 * spatial+internal guards, true-peak guard, final chain). JVM desktop only.
 */
class V037BassVocalTest {
    private val sr = V029TestSupport.SR
    private fun f(v: Double, d: Int = 3) = String.format(Locale.ROOT, "%.${d}f", v)

    private fun norm(l: FloatArray, r: FloatArray, peak: Double = 0.92): Pair<FloatArray, FloatArray> {
        var p = 1e-9
        for (i in l.indices) { p = maxOf(p, abs(l[i].toDouble())); p = maxOf(p, abs(r[i].toDouble())) }
        val g0 = (peak / p).toFloat()
        return l.copyOf().also { for (i in it.indices) it[i] *= g0 } to r.copyOf().also { for (i in it.indices) it[i] *= g0 }
    }

    private fun mix(vararg parts: Pair<Pair<FloatArray, FloatArray>, Double>): Pair<FloatArray, FloatArray> {
        val n = parts[0].first.first.size
        val l = FloatArray(n); val r = FloatArray(n)
        for ((sig, g) in parts) for (i in 0 until n) { l[i] += (sig.first[i] * g).toFloat(); r[i] += (sig.second[i] * g).toFloat() }
        return norm(l, r)
    }

    private fun kickTrain(seconds: Double = 8.0, periodS: Double = 0.5, f0: Double = 58.0): Pair<FloatArray, FloatArray> {
        val n = (seconds * sr).toInt(); val l = FloatArray(n); val r = FloatArray(n)
        var next = 0
        var phase = 0.0
        for (i in 0 until n) {
            if (i == next) {
                next += (periodS * sr).toInt()
                phase = 0.0
            }
            val ti = i - (next - (periodS * sr).toInt())
            val t = ti.toDouble() / sr
            val env = if (ti >= 0 && t < 0.16) exp(-t / 0.045) else 0.0
            val sweep = f0 + 70.0 * exp(-t / 0.02)
            val s = 0.85 * env * sin(2.0 * PI * sweep * t)
            l[i] = s.toFloat(); r[i] = s.toFloat()
        }
        return norm(l, r, 0.90)
    }

    private fun sustainedBass(seconds: Double = 8.0): Pair<FloatArray, FloatArray> {
        val n = (seconds * sr).toInt(); val l = FloatArray(n); val r = FloatArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / sr
            val s = 0.55 * sin(2.0 * PI * 55.0 * t) + 0.30 * sin(2.0 * PI * 82.5 * t + 0.4) + 0.15 * sin(2.0 * PI * 110.0 * t)
            l[i] = s.toFloat(); r[i] = (0.95 * s).toFloat()
        }
        return norm(l, r, 0.90)
    }

    private fun strongTransients(seconds: Double = 8.0): Pair<FloatArray, FloatArray> {
        val n = (seconds * sr).toInt(); val l = FloatArray(n); val r = FloatArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / sr
            val beat = (t / 1.0) % 1.0
            var s = 0.0
            if (beat < 0.35) {
                val e = exp(-beat / 0.06)
                s += 1.0 * e * sin(2.0 * PI * (38.0 + 55.0 * exp(-beat / 0.03)) * t)
            }
            s += 0.15 * sin(2.0 * PI * 220.0 * t) * (0.5 + 0.5 * sin(2.0 * PI * 0.25 * t))
            l[i] = s.toFloat(); r[i] = (0.92 * s).toFloat()
        }
        return norm(l, r, 0.92)
    }

    private fun signals(): List<Pair<String, Pair<FloatArray, FloatArray>>> {
        val voice = V030TestSupport.voiceOnly(8.0)
        val bass = V030TestSupport.powerfulBass(8.0)
        val voiceBass = mix(voice to 0.75, bass to 0.55)
        val kicks = kickTrain(8.0)
        val voiceKicks = mix(voice to 0.70, kicks to 0.65)
        val sus = sustainedBass(8.0)
        val voiceSus = mix(voice to 0.70, sus to 0.60)
        val trans = strongTransients(8.0)
        val drop = V029TestSupport.bassDropVoice().let { it.first.copyOf(8 * sr) to it.second.copyOf(8 * sr) }
        val fast = V030TestSupport.suddenTransitions(8.0)
        val comp = V030TestSupport.compressedMix(8.0)
        val dyn = V029TestSupport.dynamicPop().let { it.first.copyOf(8 * sr) to it.second.copyOf(8 * sr) }
        val groove = V030TestSupport.instrumentalGroove(8.0)
        val rich = mix(voice to 0.62, groove to 0.45, bass to 0.38, voiceKicks to 0.18)
        return listOf(
            "voice_only" to voice, "bass_only" to bass, "voice_bass_sync" to voiceBass,
            "voice_kicks" to voiceKicks, "voice_sustained_bass" to voiceSus,
            "strong_bass_transients" to trans, "electronic_drop" to drop, "fast_transition" to fast,
            "compressed_mix" to comp, "dynamic_mix" to dyn, "rich_voice_bass" to rich,
        )
    }

    private fun stabSteady(l: FloatArray, r: FloatArray, ol: FloatArray, or: FloatArray): Double {
        val skip = sr; val n = minOf(l.size, r.size, ol.size, or.size)
        if (n - skip <= 2 * sr) return V029TestSupport.stability(l, r, ol, or).voiceStepMax
        return V029TestSupport.stability(l.copyOfRange(skip, n), r.copyOfRange(skip, n), ol.copyOfRange(skip, n), or.copyOfRange(skip, n)).voiceStepMax
    }

    private fun stagePass(l0: FloatArray, r0: FloatArray, d: SpatialDirectiveV035, wantPreTp: Boolean): Triple<FloatArray, FloatArray, Array<FloatArray>?> {
        val n = l0.size; val blocks = n / 256
        val stage = MusicSpatialStageV037(sr, 2048)
        val finL = FloatArray(blocks * 256); val finR = FloatArray(blocks * 256)
        val preL = if (wantPreTp) FloatArray(blocks * 256) else null
        val preR = if (wantPreTp) FloatArray(blocks * 256) else null
        val sl = FloatArray(256); val sr2 = FloatArray(256)
        val snapL = FloatArray(256); val snapR = FloatArray(256)
        for (b in 0 until blocks) {
            System.arraycopy(l0, b * 256, sl, 0, 256); System.arraycopy(r0, b * 256, sr2, 0, 256)
            stage.process(sl, sr2, 256, d)
            System.arraycopy(sl, 0, finL, b * 256, 256); System.arraycopy(sr2, 0, finR, b * 256, 256)
            if (wantPreTp) {
                val got = stage.copyPreTruePeakSnapshot(snapL, snapR)
                for (i in 0 until got) { preL!![b * 256 + i] = snapL[i]; preR!![b * 256 + i] = snapR[i] }
            }
        }
        return Triple(finL, finR, if (wantPreTp) arrayOf(preL!!, preR!!) else null)
    }

    private fun wav(dir: File, name: String, l: FloatArray, r: FloatArray, maxSeconds: Int = 8) {
        val n = minOf(l.size, r.size, maxSeconds * sr)
        val rms = V029TestSupport.stereoRms(l, r, 0, n); val peak = V029TestSupport.peakOf(l, r, 0, n)
        if (rms < 1e-9) return
        var g = 0.10 / rms; if (peak * g > 0.98) g = 0.98 / peak
        V029TestSupport.writeWav(File(dir, name), FloatArray(n) { (l[it] * g).toFloat() }, FloatArray(n) { (r[it] * g).toFloat() })
    }

    @Test
    fun controlledBassVocalBenchV034ToV037AndStageBreakdown() {
        val root = V029TestSupport.repoRoot()
        val outDir = File(root, "docs/measurements/v037"); val wavDir = File(outDir, "wav"); wavDir.mkdirs(); outDir.mkdirs()
        val sigs = signals(); assertEquals("11 signaux contrôlés", 11, sigs.size)
        val header = "signal,version,style,voice_step_raw_db,voice_step_steady_db,voice_p05_db,voice_p95_db,voice_min_db,voice_osc_per_min,voice_bass_corr," +
            "delta_rms_db,delta_sub_db,delta_body_db,delta_voice_db,delta_bass_db,delta_high_db,true_peak_est,max_peak,hard_clip," +
            "rest_lim_mean_db,rest_lim_active_pct,bass_guard_min_db,bass_guard_active_pct,true_peak_guard_active_pct,true_peak_guard_max_red_db," +
            "limiter_gr_mean_db,limiter_gr_max_db,balance_err_bias_db,pan_excursion_db,side_out_pct," +
            "low_limiter_active_pct,low_limiter_max_red_db"
        val rows = ArrayList<String>()
        val versions = listOf(V036Chain.Version.V34 to "v034", V036Chain.Version.V35 to "v035", V036Chain.Version.V36 to "v036", V036Chain.Version.V37 to "v037")
        for ((name, sig) in sigs) {
            val (l, r) = sig
            for ((version, vn) in versions) for (style in AtmosphereStyle.entries) {
                val o = V036Chain.run(version, style, l, r)
                val st = V029TestSupport.stability(l, r, o.outL, o.outR)
                val steady = stabSteady(l, r, o.outL, o.outR)
                val inSub = V034TestSupport.bandStats(l, r, 20.0, 60.0); val outSub = V034TestSupport.bandStats(o.outL, o.outR, 20.0, 60.0)
                val inBass = V034TestSupport.bandStats(l, r, 60.0, 180.0); val outBass = V034TestSupport.bandStats(o.outL, o.outR, 60.0, 180.0)
                val inBody = V034TestSupport.bandStats(l, r, 180.0, 400.0); val outBody = V034TestSupport.bandStats(o.outL, o.outR, 180.0, 400.0)
                val inVoice = V034TestSupport.bandStats(l, r, 400.0, 3000.0); val outVoice = V034TestSupport.bandStats(o.outL, o.outR, 400.0, 3000.0)
                val inHigh = V034TestSupport.bandStats(l, r, 4000.0, 10000.0); val outHigh = V034TestSupport.bandStats(o.outL, o.outR, 4000.0, 10000.0)
                val tp = V034TestSupport.truePeak(o.outL, o.outR)
                val berr = V034TestSupport.balanceError(l, r, o.outL, o.outR)
                val pan = V034TestSupport.panSignal(o.outL, o.outR)
                rows += listOf(
                    name, vn, style.name, f(st.voiceStepMax), f(steady), f(st.voiceP05), f(st.voiceP95), f(st.voiceMin),
                    st.voiceOscPerMin.toString(), f(st.voiceBassCorr), f(st.deltaRms),
                    f(outSub.rmsDb - inSub.rmsDb), f(outBody.rmsDb - inBody.rmsDb), f(outVoice.rmsDb - inVoice.rmsDb),
                    f(outBass.rmsDb - inBass.rmsDb), f(outHigh.rmsDb - inHigh.rmsDb), f(tp, 4), f(st.maxPeak, 4), st.hardClipSamples.toString(),
                    f(o.restLimMeanDb), f(o.restLimActivePct, 1), f(o.bassGuardMinDb), f(o.bassGuardActivePct, 1),
                    f(o.truePeakGuardActivePct, 1), f(o.truePeakGuardMaxRedDb), f(o.limiterGrMean), f(o.limiterGrMax),
                    f(berr.meanDb), f(pan.excursionDb, 2), f(V030TestSupport.sidePct(o.outL, o.outR), 1),
                    f(o.lowLimiterActivePct, 1), f(o.lowLimiterMaxRedDb),
                ).joinToString(",")
            }
            // Reference renders (original + final v0.37 CINEMATIC) for all targeted items;
            // v0.34 and v0.36 finals for key bass/vocal items.
            wav(wavDir, "bv_${name}_original.wav", l, r)
            val oFin = V036Chain.run(V036Chain.Version.V37, AtmosphereStyle.CINEMATIC, l, r)
            wav(wavDir, "bv_${name}_v037_cinematic.wav", oFin.outL, oFin.outR)
            if (name in setOf("voice_kicks", "voice_sustained_bass", "electronic_drop", "rich_voice_bass")) {
                val o34 = V036Chain.run(V036Chain.Version.V34, AtmosphereStyle.CINEMATIC, l, r)
                val o36 = V036Chain.run(V036Chain.Version.V36, AtmosphereStyle.CINEMATIC, l, r)
                wav(wavDir, "bv_${name}_v034_cinematic.wav", o34.outL, o34.outR)
                wav(wavDir, "bv_${name}_v036_cinematic.wav", o36.outL, o36.outR)
            }
        }
        File(outDir, "bass_vocal_v037.csv").writeText(header + "\n" + rows.joinToString("\n") + "\n")
        val parsed = rows.map { it.split(",") }.map { header.split(",").zip(it).toMap() }
        fun mean(v: String, s: String, k: String) = parsed.filter { it["version"] == v && it["style"] == s }.let { sub -> sub.sumOf { it[k]!!.toDouble() } / sub.size }
        for (s in listOf("DIRECTOR", "CINEMATIC", "DREAMSCAPE")) {
            println("BV37 $s steady v34=%.3f v35=%.3f v36=%.3f v37=%.3f | raw v34=%.3f v35=%.3f v36=%.3f v37=%.3f | bassDelta v34=%.3f v36=%.3f v37=%.3f | TP37=%.4f | lowLim37=%.1f%% max %.2f dB".format(
                mean("v034", s, "voice_step_steady_db"), mean("v035", s, "voice_step_steady_db"), mean("v036", s, "voice_step_steady_db"), mean("v037", s, "voice_step_steady_db"),
                mean("v034", s, "voice_step_raw_db"), mean("v035", s, "voice_step_raw_db"), mean("v036", s, "voice_step_raw_db"), mean("v037", s, "voice_step_raw_db"),
                mean("v034", s, "delta_bass_db"), mean("v036", s, "delta_bass_db"), mean("v037", s, "delta_bass_db"),
                parsed.filter { it["version"] == "v037" && it["style"] == s }.maxOf { it["true_peak_est"]!!.toDouble() },
                mean("v037", s, "low_limiter_active_pct"), mean("v037", s, "low_limiter_max_red_db")))
            assertTrue("$s voix max hors démarrage v0.37 ≤ v0.34", mean("v037", s, "voice_step_steady_db") <= mean("v034", s, "voice_step_steady_db"))
            assertTrue("$s basses delta_mean v0.37 ≥ v0.34 − 0.10 dB", mean("v037", s, "delta_bass_db") >= mean("v034", s, "delta_bass_db") - 0.10)
            assertTrue("$s delta voix v0.37 ≥ v0.34 − 0.15 dB", mean("v037", s, "delta_voice_db") >= mean("v034", s, "delta_voice_db") - 0.15)
            assertTrue("$s p05 voix v0.37 ≥ v0.34 − 0.08 dB", mean("v037", s, "voice_p05_db") >= mean("v034", s, "voice_p05_db") - 0.08)
            assertTrue("$s basses delta_mean v0.37 ≥ v0.34 − 0.10 dB", mean("v037", s, "delta_bass_db") >= mean("v034", s, "delta_bass_db") - 0.10)
        }
        for (row in parsed.filter { it["version"] == "v037" }) {
            val id = "${row["signal"]}/${row["style"]}"
            assertEquals("$id aucun hard clip", "0", row["hard_clip"])
            assertTrue("$id peak ≤ 0.971 (${row["max_peak"]})", row["max_peak"]!!.toDouble() <= 0.971)
            assertTrue("$id true peak ≤ 1.000 (${row["true_peak_est"]})", row["true_peak_est"]!!.toDouble() <= 1.000)
            assertTrue("$id finite", row["voice_step_steady_db"]!!.toDouble().isFinite() && row["delta_bass_db"]!!.toDouble().isFinite())
        }

        // ---- 5-stage breakdown (fixed directive, DIRECTOR-like moderate spatial settings)
        val dry = SpatialDirectiveV035(style = AtmosphereStyle.DIRECTOR, active = true, orbitMix = 0f, wideMix = 0f, airMix = 0f,
            width = 0f, air = 0f, reflections = 0f, reverbDb = -60f, sideBoostDb = 0f,
            components = 0, neutral = false)
        val full = SpatialDirectiveV035(style = AtmosphereStyle.CINEMATIC, active = true, orbitMix = 0.55f, wideMix = 0.45f, airMix = 0.15f,
            azimuth = 0.35f, azimuthHigh = -0.25f, azimuthAir = 0.20f, distance = 0.25f, elevation = 0.10f,
            width = 0.45f, air = 0.25f, reflections = 0.20f, reverbDb = -18f, sideBoostDb = 4.5f,
            protectVoice = true, components = SpatialDirectiveV035.COMPONENT_ALL, neutral = false)
        val sHeader = "signal,stage,delta_voice_db,delta_bass_db,voice_step_steady_db,voice_p05_db,true_peak_est,max_peak,hard_clip"
        val sRows = ArrayList<String>()
        val keyWav = setOf("voice_bass_sync", "voice_kicks", "voice_sustained_bass", "electronic_drop", "rich_voice_bass")
        for ((name, sig) in sigs) {
            val (l, r) = sig
            val stages = ArrayList<Pair<String, Pair<FloatArray, FloatArray>>>()
            stages += "1_source" to (l to r)
            val (dryL, dryR, _) = stagePass(l, r, dry, false)
            stages += "2_bandes_dry" to (dryL to dryR)
            val (preTpL, preTpR, preArr) = stagePass(l, r, full, true)
            // Re-run full to collect pre-TP tap and post-TP final with the same deterministic settings.
            stages += "3_spatial_et_gardes_internes" to (preArr!![0] to preArr[1])
            stages += "4_apres_true_peak_guard" to (preTpL to preTpR)
            val fin = V036Chain.run(V036Chain.Version.V36, AtmosphereStyle.CINEMATIC, l, r)
            stages += "5_finale_chaine" to (fin.outL to fin.outR)
            val inVoice = V034TestSupport.bandStats(l, r, 400.0, 3000.0); val inBass = V034TestSupport.bandStats(l, r, 60.0, 180.0)
            for ((stName, out) in stages) {
                val st = if (stName == "1_source") V029TestSupport.stability(l, r, l, r) else V029TestSupport.stability(l, r, out.first, out.second)
                val steady = if (stName == "1_source") 0.0 else stabSteady(l, r, out.first, out.second)
                val ov = V034TestSupport.bandStats(out.first, out.second, 400.0, 3000.0)
                val ob = V034TestSupport.bandStats(out.first, out.second, 60.0, 180.0)
                sRows += listOf(name, stName, f(ov.rmsDb - inVoice.rmsDb), f(ob.rmsDb - inBass.rmsDb), f(steady), f(st.voiceP05),
                    f(V034TestSupport.truePeak(out.first, out.second), 4), f(st.maxPeak, 4), st.hardClipSamples.toString()).joinToString(",")
                if (name in keyWav && stName in setOf("1_source", "3_spatial_et_gardes_internes", "5_finale_chaine")) {
                    wav(wavDir, "stage_${name}_${stName}.wav", out.first, out.second)
                }
            }
        }
        File(outDir, "bass_vocal_stages_v037.csv").writeText(sHeader + "\n" + sRows.joinToString("\n") + "\n")
        val sp = sRows.map { it.split(",") }.map { sHeader.split(",").zip(it).toMap() }
        val finalStage = sp.filter { it["stage"] == "5_finale_chaine" }
        println("STAGES final mean deltaVoice=%.3f deltaBass=%.3f steady=%.3f TPmax=%.4f".format(
            finalStage.map { it["delta_voice_db"]!!.toDouble() }.average(), finalStage.map { it["delta_bass_db"]!!.toDouble() }.average(),
            finalStage.map { it["voice_step_steady_db"]!!.toDouble() }.average(), finalStage.maxOf { it["true_peak_est"]!!.toDouble() }))
        for (stName in sp.map { it["stage"]!! }.distinct()) {
            val sub = sp.filter { it["stage"] == stName }
            println("STAGE %-32s dVoice=%.3f dBass=%.3f steady=%.3f TP=%.4f".format(stName,
                sub.map { it["delta_voice_db"]!!.toDouble() }.average(), sub.map { it["delta_bass_db"]!!.toDouble() }.average(),
                sub.map { it["voice_step_steady_db"]!!.toDouble() }.average(), sub.maxOf { it["true_peak_est"]!!.toDouble() }))
        }
        assertTrue("étages finaux sans clip", finalStage.all { it["hard_clip"] == "0" })
        assertTrue("étages finaux true peak ≤ 1.000", finalStage.all { it["true_peak_est"]!!.toDouble() <= 1.000 })
    }
}
