package com.sonicsphere.core.atmosphere

import com.sonicsphere.core.smart.AnalysisMetrics
import com.sonicsphere.core.smart.MemorySnapshot
import com.sonicsphere.core.smart.SectionType
import com.sonicsphere.core.smart.SignalAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/**
 * v0.21 — DIRECTOR non-regression (true A/B against the v0.20 source tree).
 * The golden file `v021/director_v020_golden.json` was produced by running the exact same
 * scenarios on the v0.20.0-alpha01 commit (e167c68) in a separate worktree. Every tick must
 * match: phase, NO_OP, applied flag, event flag, status, peak, targets and smoothed levels.
 */
class V021DirectorRegressionTest {
    private val sr = 24000
    private val block = 256

    private fun synth(kind: String, seconds: Double = 4.0): Pair<FloatArray, FloatArray> {
        val n = (seconds * sr).toInt()
        val l = FloatArray(n); val r = FloatArray(n)
        val twoPi = 2.0 * PI
        for (i in 0 until n) {
            val t = i.toDouble() / sr
            when (kind) {
                "calm" -> {
                    var v = 0.0
                    val freqs = doubleArrayOf(110.0, 164.81, 220.0, 261.63)
                    for ((k, f) in freqs.withIndex()) v += sin(twoPi * f * t + 0.2 * k) / (1 + k * 0.6)
                    l[i] = (0.11 * v).toFloat(); r[i] = (0.11 * (0.96 * v + 0.04 * sin(twoPi * 330.0 * t))).toFloat()
                }
                "warm" -> {
                    val f0 = 165.0 * (1.0 + 0.004 * sin(twoPi * 5.2 * t))
                    var v = 0.0; var vr = 0.0
                    for (h in 1..12) {
                        val f = f0 * h
                        if (f > 9000) break
                        var w = 1.0 / h
                        w += 1.7 * exp(-((f - 650.0) / 260.0).pow(2)) + 1.3 * exp(-((f - 2400.0) / 520.0).pow(2))
                        v += w * sin(twoPi * f * t + 0.13 * h); vr += w * sin(twoPi * f * t + 0.13 * h + 0.35 * h)
                    }
                    val syll = 0.62 + 0.38 * (0.5 + 0.5 * sin(twoPi * 2.9 * t - 0.6))
                    val pad = 0.16 * sin(twoPi * 220.0 * t) + 0.10 * sin(twoPi * 330.0 * t)
                    l[i] = ((v * 0.16 + pad) * syll).toFloat(); r[i] = ((vr * 0.16 + pad) * syll).toFloat()
                }
                "dense" -> {
                    val beat = t % 0.5
                    val kick = if (beat < 0.22) exp(-beat * 13.0) * sin(twoPi * (52.0 - 70.0 * beat) * beat) else 0.0
                    val bass = 0.24 * (sin(twoPi * 55.0 * t) + 0.5 * sin(twoPi * 110.0 * t) + 0.25 * sin(twoPi * 165.0 * t))
                    val arpF = doubleArrayOf(440.0, 554.37, 659.25, 880.0)[(t / 0.25).toInt() % 4]
                    val arp = 0.14 * sin(twoPi * arpF * t) * exp(-(t % 0.25) * 7.0)
                    val hat = if (t % 0.25 < 0.04) 0.10 * sin(twoPi * 7200.0 * t) * exp(-(t % 0.25) * 70.0) else 0.0
                    l[i] = (0.5 * kick + 0.8 * bass + arp + hat).toFloat()
                    r[i] = (0.5 * kick + 0.8 * bass + arp * 0.92 + hat).toFloat()
                }
                else -> {
                    val seg = if (t < seconds / 2) 0 else 1
                    if (seg == 0) {
                        val x = (t / (seconds / 2))
                        val f = 110.0 * 4.0.pow(x); val amp = 0.2 + 0.5 * x
                        val v = amp * (0.45 * sin(twoPi * f * t) + 0.22 * sin(twoPi * f * 2 * t))
                        l[i] = v.toFloat(); r[i] = (v * 0.95).toFloat()
                    } else {
                        val beat = t % 0.5
                        val kick = if (beat < 0.22) exp(-beat * 12.0) * sin(twoPi * (54.0 - 60.0 * beat) * beat) else 0.0
                        val chord = 0.32 * sin(twoPi * 110.0 * t) + 0.24 * sin(twoPi * 164.81 * t) + 0.20 * sin(twoPi * 220.0 * t)
                        l[i] = (0.55 * kick + chord + 0.16 * sin(twoPi * 440.0 * t)).toFloat()
                        r[i] = (0.55 * kick + chord * 0.95 + 0.16 * sin(twoPi * 554.37 * t)).toFloat()
                    }
                }
            }
        }
        var m = 1e-9f
        for (i in l.indices) m = maxOf(m, kotlin.math.abs(l[i]), kotlin.math.abs(r[i]))
        for (i in l.indices) { l[i] = l[i] / m * 0.8f; r[i] = r[i] / m * 0.8f }
        return Pair(l, r)
    }

    private fun analyze(l: FloatArray, r: FloatArray): AnalysisMetrics {
        val a = SignalAnalyzer(sr)
        val iL = FloatArray(block); val iR = FloatArray(block)
        var pos = 0
        while (pos + block <= l.size) {
            System.arraycopy(l, pos, iL, 0, block); System.arraycopy(r, pos, iR, 0, block)
            a.analyze(iL, iR, block); pos += block
        }
        return a.current().copy()
    }

    private fun memory(m: AnalysisMetrics, tension: Float, trend: Float = 0f, jump: Float = 0f, novelty: Float = 0.25f): MemorySnapshot =
        MemorySnapshot(
            samples = 220, shortRmsDb = m.rmsDb, mediumRmsDb = m.rmsDb - 1f, longRmsDb = m.rmsDb - 2f,
            energyTrendDb = trend, energyJumpDb = jump, fluxMean = 0.2f, fluxTrend = 0f,
            centroidMeanHz = m.spectralCentroidHz, lowMean = m.lowRatio, highMean = m.highRatio,
            percussiveMean = m.percussiveness, onsetRateHz = m.onsetRateHz, novelty = novelty,
            tension = tension, variationDb = m.dynamicSpreadDb, durationMs = 9_000L,
        )

    private fun fmt(v: Float): String = "%.6f".format(java.util.Locale.US, v)

    private fun line(plan: AtmospherePlanSummary, sys: SmartImmersiveSystem, k: Int, prefix: String = "t"): String =
        "$prefix$k|phase=${plan.phase}|noOp=${plan.noOp}|applied=${plan.appliedToAudio}|ev=${plan.eventPending}|status=${plan.status}" +
            "|peak=${fmt(plan.peakLevel)}|targets=${plan.targets.joinToString(";") { it.id + ":" + fmt(it.level) }}" +
            "|levels=${sys.levels().joinToString(",") { fmt(it) }}"

    @Test
    fun directorMatchesV020GoldenOnEveryTick() {
        val cases = ArrayList<Pair<String, List<String>>>()
        for (kind in listOf("calm", "warm", "dense")) {
            val (l, r) = synth(kind)
            val m = analyze(l, r)
            val sys = SmartImmersiveSystem()
            var t = 1_000_000L
            val out = ArrayList<String>()
            for (k in 0 until 24) {
                val plan = sys.update(m, memory(m, tension = 0.3f, novelty = 0.25f), SectionType.VERSE, 0.85f, null, kind == "warm", AtmosphereStyle.DIRECTOR, true, t)
                out += line(plan, sys, k); t += 250L
            }
            cases += kind to out
        }
        // Transitions: 9 s of BUILD then 3 s of CHORUS (real DROP event).
        run {
            val (l, r) = synth("transitions", 4.0)
            val m = analyze(l, r)
            val sys = SmartImmersiveSystem()
            var t = 1_000_000L
            val out = ArrayList<String>()
            val memB = memory(m, tension = 0.62f, trend = 3.0f, novelty = 0.45f)
            for (k in 0 until 36) {
                val plan = sys.update(m, memB, SectionType.BUILD, 0.85f, null, false, AtmosphereStyle.DIRECTOR, true, t)
                out += line(plan, sys, k, "b"); t += 250L
            }
            val memD = memory(m, tension = 0.62f, jump = 5.0f, novelty = 0.55f)
            for (k in 0 until 12) {
                val plan = sys.update(m, memD, SectionType.CHORUS, 0.85f, null, false, AtmosphereStyle.DIRECTOR, true, t)
                out += line(plan, sys, k, "d"); t += 250L
            }
            cases += "transitions" to out
        }
        // Silence: invalid metrics.
        run {
            val (l, r) = synth("calm")
            val m = analyze(l, r).copy()
            val silent = m.copy().also { it.rmsDb = -80f; it.peak = 0.0001f; it.silenceMs = 4000L }
            val sys = SmartImmersiveSystem()
            var t = 1_000_000L
            val out = ArrayList<String>()
            for (k in 0 until 6) {
                val plan = sys.update(silent, memory(m, 0.1f, novelty = 0.05f), SectionType.VERSE, 0.5f, null, false, AtmosphereStyle.DIRECTOR, true, t)
                out += line(plan, sys, k); t += 250L
            }
            cases += "silence" to out
        }
        val casesJson = ArrayList<Pair<String, List<String>>>()
        val raw = javaClass.classLoader!!.getResourceAsStream("v021/director_v020_golden.json")!!.bufferedReader().use { it.readText() }
        val root = org.json.JSONObject(raw)
        assertEquals("v0.20.0-alpha01 (e167c68) DIRECTOR golden", root.getString("source"))
        val obj = root.getJSONObject("cases")
        for (key in obj.keys()) {
            val arr = obj.getJSONArray(key)
            val list = ArrayList<String>(arr.length())
            for (i in 0 until arr.length()) list += arr.getString(i)
            casesJson += key to list
        }
        assertEquals("same scenario set as the v0.20 capture", casesJson.map { it.first }.toSet(), cases.map { it.first }.toSet())
        var compared = 0
        for ((name, expected) in casesJson) {
            val actual = cases.first { it.first == name }.second
            assertEquals("$name: tick count", expected.size, actual.size)
            for (i in expected.indices) {
                assertEquals("$name tick $i differs from v0.20 DIRECTOR", expected[i], actual[i])
                compared++
            }
        }
        assertTrue("at least 120 ticks compared", compared >= 120)
    }

}
