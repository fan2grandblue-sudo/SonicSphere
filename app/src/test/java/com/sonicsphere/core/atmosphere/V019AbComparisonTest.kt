package com.sonicsphere.core.atmosphere

import com.sonicsphere.core.dsp.Fft
import com.sonicsphere.core.engine.EngineCore
import com.sonicsphere.core.engine.EngineParams
import com.sonicsphere.core.smart.AnalysisMetrics
import com.sonicsphere.core.smart.MemorySnapshot
import com.sonicsphere.core.smart.SectionType
import com.sonicsphere.core.smart.SignalAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v0.19 A/B measurement bench (JVM only, synthetic audio).
 *
 * Five original test excerpts are synthesised in code (no third-party recording, no copyright
 * issue): dense vocal-like mix, electronic, acoustic-like, calm pad, strong transitions.
 * For each excerpt the real SignalAnalyzer measures the audio, the real LocalMusicAnalyzer +
 * SoundDirectionEngine + SmartImmersiveSystem decide, and EngineCore renders source vs DIRECTOR /
 * CINEMATIC / DREAMSCAPE. The same input samples, alignment and event offsets are used for every
 * style; the styled output is also level-matched (RMS) to the source for a fair perceived-level
 * comparison. This is a measurement, NOT a listening validation.
 */
class V019AbComparisonTest {
    companion object {
        const val SR = 48000
        const val BLOCK = 256
        const val FLOOR = 0.985f
    }

    private data class Excerpt(val name: String, val l: FloatArray, val r: FloatArray, val transitions: Boolean, val section: SectionType)

    private fun normalize(l: FloatArray, r: FloatArray, peak: Float): Pair<FloatArray, FloatArray> {
        var m = 1e-9f
        for (i in l.indices) { m = maxOf(m, abs(l[i]), abs(r[i])) }
        val g = peak / m
        for (i in l.indices) { l[i] *= g; r[i] *= g }
        return Pair(l, r)
    }

    private fun synth(kind: String, seconds: Double): Excerpt {
        val n = (seconds * SR).toInt()
        val l = FloatArray(n); val r = FloatArray(n)
        val twoPi = 2.0 * PI
        when (kind) {
            "vocal_dense" -> {
                for (i in 0 until n) {
                    val t = i.toDouble() / SR
                    val vib = 1.0 + 0.004 * sin(twoPi * 5.2 * t)
                    val f0 = 165.0 * vib
                    var v = 0.0; var vr = 0.0
                    for (h in 1..12) {
                        val f = f0 * h
                        if (f > 9000) break
                        var w = 1.0 / h
                        w += 1.7 * exp(-((f - 650.0) / 260.0).pow(2))
                        w += 1.3 * exp(-((f - 2400.0) / 520.0).pow(2))
                        val ph = twoPi * f * t + 0.13 * h
                        v += w * sin(ph)
                        vr += w * sin(ph + 0.35 * h)
                    }
                    val syll = 0.62 + 0.38 * (0.5 + 0.5 * sin(twoPi * 2.9 * t - 0.6))
                    val breath = 0.035 * sin(twoPi * 3100.0 * t + 1.4 * sin(twoPi * 0.7 * t))
                    val pad = 0.16 * sin(twoPi * 220.0 * t) + 0.10 * sin(twoPi * 330.0 * t)
                    l[i] = ((v * 0.25 + pad) * syll + breath).toFloat()
                    r[i] = ((vr * 0.25 + pad) * syll - breath * 0.7).toFloat()
                }
                return normalize(l, r, 0.84f).let { Excerpt("vocal_dense", it.first, it.second, false, SectionType.CHORUS) }
            }
            "electronic" -> {
                for (i in 0 until n) {
                    val t = i.toDouble() / SR
                    val beat = t % 0.5
                    val kick = if (beat < 0.22) exp(-beat * 13.0) * sin(twoPi * (52.0 - 70.0 * beat) * beat) else 0.0
                    val bass = 0.24 * (sin(twoPi * 55.0 * t) + 0.5 * sin(twoPi * 110.0 * t) + 0.25 * sin(twoPi * 165.0 * t))
                    val step = (t / 0.25).toInt() % 4
                    val arpF = doubleArrayOf(440.0, 554.37, 659.25, 880.0)[step]
                    val lf = t - 2.0 * (t / 2.0)
                    val arp = 0.14 * sin(twoPi * arpF * t) * exp(-(t % 0.25) * 7.0)
                    val hat = if (t % 0.25 < 0.04) 0.10 * sin(twoPi * 7200.0 * t) * exp(-(t % 0.25) * 70.0) else 0.0
                    l[i] = (0.62 * kick + bass + arp + hat + 0.02 * sin(twoPi * 82.4 * lf)).toFloat()
                    r[i] = (0.62 * kick + bass + arp * 0.92 + hat - 0.02 * sin(twoPi * 82.5 * lf)).toFloat()
                }
                return normalize(l, r, 0.86f).let { Excerpt("electronic", it.first, it.second, false, SectionType.CHORUS) }
            }
            "acoustic" -> {
                val notes = doubleArrayOf(196.0, 246.94, 293.66, 392.0, 293.66, 246.94)
                for (i in 0 until n) {
                    val t = i.toDouble() / SR
                    val step = (t / 0.65).toInt()
                    val local = t - step * 0.65
                    val f = notes[step % notes.size]
                    val env = exp(-local * 3.8) * (1.0 - exp(-local * 120.0))
                    val pluck = (sin(twoPi * f * t) + 0.42 * sin(twoPi * f * 2.0 * t) * exp(-local * 7.0) +
                        0.20 * sin(twoPi * f * 3.0 * t) * exp(-local * 12.0)) * env * 0.55
                    val air = 0.025 * sin(twoPi * 1700.0 * t + 0.6 * sin(twoPi * 0.31 * t))
                    l[i] = (pluck + air + 0.05 * sin(twoPi * 98.0 * t)).toFloat()
                    r[i] = (pluck * 0.96 + air * 0.8 + 0.05 * sin(twoPi * 98.2 * t)).toFloat()
                }
                return normalize(l, r, 0.72f).let { Excerpt("acoustic", it.first, it.second, false, SectionType.VERSE) }
            }
            "calm" -> {
                val freqs = doubleArrayOf(110.0, 164.81, 220.0, 261.63, 329.63)
                for (i in 0 until n) {
                    val t = i.toDouble() / SR
                    var v = 0.0
                    for ((k, f) in freqs.withIndex()) {
                        val lfo = 0.55 + 0.45 * sin(twoPi * (0.05 + 0.013 * k) * t + k)
                        v += sin(twoPi * f * t + 0.2 * k) * lfo / (1 + k * 0.55)
                    }
                    val shimmer = 0.04 * sin(twoPi * 660.0 * t) * (0.5 + 0.5 * sin(twoPi * 0.09 * t))
                    l[i] = (0.22 * v + shimmer).toFloat()
                    r[i] = (0.22 * (0.97 * v + 0.03 * sin(twoPi * 112.0 * t)) + shimmer * 0.8).toFloat()
                }
                return normalize(l, r, 0.38f).let { Excerpt("calm", it.first, it.second, false, SectionType.BREAK) }
            }
            else -> { // strong transitions: calm 0-4 s, build 4-8 s, drop 8-12 s, outro 12-16 s
                for (i in 0 until n) {
                    val t = i.toDouble() / SR
                    val seg = (t / 4.0).toInt().coerceAtMost(3)
                    val local = t - seg * 4.0
                    var vL: Double; var vR: Double
                    when (seg) {
                        0 -> {
                            val pad = 0.35 * sin(twoPi * 146.83 * t) + 0.25 * sin(twoPi * 220.0 * t) + 0.18 * sin(twoPi * 293.66 * t)
                            vL = pad; vR = pad * 0.96
                        }
                        1 -> {
                            val x = local / 4.0
                            val sweepF = 110.0 * 4.0.pow(x)
                            val amp = 0.25 + 0.55 * x
                            val sweep = amp * (0.45 * sin(twoPi * sweepF * t) + 0.22 * sin(twoPi * sweepF * 2.0 * t))
                            val rise = amp * 0.28 * sin(twoPi * (320.0 + 500.0 * x) * t) * (0.5 + 0.5 * sin(twoPi * 6.0 * local))
                            vL = sweep + rise; vR = sweep * 0.95 + rise * 1.05
                        }
                        2 -> {
                            val beat = t % 0.5
                            val kick = if (beat < 0.22) exp(-beat * 12.0) * sin(twoPi * (54.0 - 60.0 * beat) * beat) else 0.0
                            val chord = 0.32 * sin(twoPi * 110.0 * t) + 0.24 * sin(twoPi * 164.81 * t) + 0.20 * sin(twoPi * 220.0 * t) + 0.12 * sin(twoPi * 329.63 * t)
                            vL = 0.55 * kick + chord + 0.16 * sin(twoPi * 440.0 * t); vR = 0.55 * kick + chord * 0.95 + 0.16 * sin(twoPi * 554.37 * t)
                        }
                        else -> {
                            val env = exp(-local * 0.45)
                            val pad = 0.30 * sin(twoPi * 130.81 * t) + 0.22 * sin(twoPi * 196.0 * t) + 0.15 * sin(twoPi * 261.63 * t)
                            vL = pad * env; vR = pad * env * 0.96
                        }
                    }
                    l[i] = vL.toFloat(); r[i] = vR.toFloat()
                }
                return normalize(l, r, 0.88f).let { Excerpt("transitions", it.first, it.second, true, SectionType.CHORUS) }
            }
        }
    }

    private fun analyze(l: FloatArray, r: FloatArray): AnalysisMetrics {
        val a = SignalAnalyzer(SR)
        val iL = FloatArray(BLOCK); val iR = FloatArray(BLOCK)
        var pos = 0
        while (pos + BLOCK <= l.size) {
            System.arraycopy(l, pos, iL, 0, BLOCK); System.arraycopy(r, pos, iR, 0, BLOCK)
            a.analyze(iL, iR, BLOCK)
            pos += BLOCK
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

    private data class Decision(val levels: FloatArray, val plan: AtmospherePlanSummary, val events: Int, val eventKind: Int, val eventGain: Float)

    /**
     * Runs the real system for one excerpt/style. For transitions: 9 s of BUILD then 3 s of
     * CHORUS so the real DROP event fires after the cooldown (no arbitrary timer).
     */
    private fun decide(ex: Excerpt, style: AtmosphereStyle): Decision {
        val m = analyze(ex.l, ex.r)
        val sys = SmartImmersiveSystem()
        var t = 20_000L
        var events = 0
        var eventKind = -1
        var eventGain = 0f
        fun fire(plan: AtmospherePlanSummary) {
            if (plan.eventPending && plan.appliedToAudio && plan.eventKind >= 0) {
                events++; eventKind = plan.eventKind; eventGain = plan.eventIntensity
            }
        }
        var plan: AtmospherePlanSummary
        if (ex.transitions) {
            val memBuild = memory(m, tension = 0.62f, trend = 3.0f, novelty = 0.45f)
            plan = sys.update(m, memBuild, SectionType.BUILD, 0.85f, null, false, style, true, t)
            fire(plan)
            repeat(35) { t += 250L; plan = sys.update(m, memBuild, SectionType.BUILD, 0.85f, null, false, style, true, t); fire(plan) }
            val memDrop = memory(m, tension = 0.62f, jump = 5.0f, novelty = 0.55f)
            plan = sys.update(m, memDrop, SectionType.CHORUS, 0.85f, null, false, style, true, t + 250L); t += 250L; fire(plan)
            repeat(11) { t += 250L; plan = sys.update(m, memDrop, SectionType.CHORUS, 0.85f, null, false, style, true, t); fire(plan) }
        } else {
            val tension = (0.25f + 0.5f * m.percussiveness).coerceIn(0.15f, 0.8f)
            val mem = memory(m, tension = tension, novelty = 0.22f)
            plan = sys.update(m, mem, ex.section, 0.85f, null, false, style, true, t)
            fire(plan)
            repeat(47) { t += 250L; plan = sys.update(m, mem, ex.section, 0.85f, null, false, style, true, t); fire(plan) }
        }
        return Decision(sys.levels(), plan, events, eventKind, eventGain)
    }

    private fun render(ex: Excerpt, style: AtmosphereStyle?, d: Decision?): Triple<FloatArray, FloatArray, Float> {
        val blocks = ex.l.size / BLOCK
        val outL = FloatArray(blocks * BLOCK); val outR = FloatArray(blocks * BLOCK)
        val iL = FloatArray(BLOCK); val iR = FloatArray(BLOCK); val oL = FloatArray(BLOCK); val oR = FloatArray(BLOCK)
        val engine = EngineCore(SR)
        if (style == null || d == null) {
            engine.setParams(EngineParams(bypass = true, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
        } else {
            engine.setParams(EngineParams(bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
            engine.setAtmosphere(true, d.levels, style.maxBedLevel, style)
        }
        val maxPeak = floatArrayOf(0f)
        // Aligned event time: 8 s for the transitions excerpt (drop), 0.5 s otherwise.
        val eventAt = if (ex.transitions) (8.0 * SR).toInt() else SR / 2
        var fired = false
        for (b in 0 until blocks) {
            val pos = b * BLOCK
            if (style != null && d != null && !fired && d.eventKind >= 0 && pos >= eventAt) {
                engine.triggerAtmosphereEvent(d.eventKind, if (d.eventGain > 0f) d.eventGain else 0.8f)
                fired = true
            }
            System.arraycopy(ex.l, pos, iL, 0, BLOCK); System.arraycopy(ex.r, pos, iR, 0, BLOCK)
            engine.render(iL, iR, oL, oR, BLOCK)
            for (i in 0 until BLOCK) {
                val lv = oL[i]; val rv = oR[i]
                outL[pos + i] = lv; outR[pos + i] = rv
                val a = maxOf(abs(lv), abs(rv))
                if (a > maxPeak[0]) maxPeak[0] = a
            }
        }
        return Triple(outL, outR, maxPeak[0])
    }

    private fun rms(l: FloatArray, r: FloatArray, from: Int = 0, to: Int = l.size): Double {
        var s = 0.0
        for (i in from until to) s += (l[i].toDouble() * l[i] + r[i].toDouble() * r[i]) * 0.5
        return sqrt(s / (to - from).coerceAtLeast(1))
    }

    private fun centroidHz(l: FloatArray, r: FloatArray): Double {
        val size = 4096
        val fft = Fft(size); val win = Fft.hann(size)
        val re = FloatArray(size); val im = FloatArray(size); val pow = FloatArray(size / 2 + 1)
        val input = FloatArray(size)
        val acc = DoubleArray(size / 2 + 1)
        var frames = 0
        var pos = 0
        while (pos + size <= l.size && frames < 64) {
            for (i in 0 until size) input[i] = 0.5f * (l[pos + i] + r[pos + i])
            fft.powerSpectrum(input, win, re, im, pow)
            for (b in 0..size / 2) acc[b] += pow[b].toDouble()
            frames++; pos += size
        }
        var num = 0.0; var den = 0.0
        for (b in 1..size / 2) {
            val f = b.toDouble() * SR / size
            num += f * acc[b]; den += acc[b]
        }
        return if (den > 0.0) num / den else 0.0
    }

    private fun db(v: Double): Double = 20.0 * log10(v + 1e-12)

    @Test
    fun fiveSyntheticExcerptsSourceVsThreeStylesMeasurements() {
        val excerpts = listOf(
            synth("vocal_dense", 12.0), synth("electronic", 12.0), synth("acoustic", 12.0),
            synth("calm", 12.0), synth("transitions", 16.0),
        )
        val lines = ArrayList<String>()
        lines += "excerpt,style,srcPeakDb,srcRmsDb,rawPeakDb,rawRmsDb,matchedPeakDb,matchedRmsDb,headroomDb,centroidSrc,centroidOut,layers,events,eventKinds,textures"
        var checks = 0
        for (ex in excerpts) {
            val source = render(ex, null, null)
            val srcRms = rms(source.first, source.second)
            val srcPeak = source.third
            val srcCentroid = centroidHz(source.first, source.second)
            for (style in AtmosphereStyle.entries) {
                val d = decide(ex, style)
                val out = render(ex, style, d)
                checks++
                assertTrue("${ex.name}/${style.displayName} raw peak ${out.third} <= 0.9855", out.third <= 0.9855f)
                assertTrue("${ex.name}/${style.displayName} finite", out.first.all { it.isFinite() } && out.second.all { it.isFinite() })
                val rawRms = rms(out.first, out.second)
                // Perceived-level matching for A/B: same integrated RMS as the source.
                val gain = if (rawRms > 1e-9) srcRms / rawRms else 1.0
                val matchedPeak = out.third * gain
                val matchedRms = rawRms * gain
                val headroom = db(FLOOR.toDouble() / out.third.coerceAtLeast(1e-6f))
                val outCentroid = centroidHz(out.first, out.second)
                val plan = d.plan
                val layers = plan.targets.size
                val expectedMax = when (style) {
                    AtmosphereStyle.DIRECTOR -> 1
                    AtmosphereStyle.CINEMATIC -> 2
                    AtmosphereStyle.DREAMSCAPE -> 3
                }
                assertTrue("${ex.name}/${style.displayName} layers $layers <= $expectedMax", layers <= expectedMax)
                if (plan.appliedToAudio) assertTrue("${ex.name}/${style.displayName} applied with targets", layers >= 1)
                if (style == AtmosphereStyle.DIRECTOR) assertEquals("Director never fires an event", 0, d.events)
                if (ex.transitions && style.allowsEvents) assertTrue("${ex.name}/${style.displayName} drop/build events (${d.events})", d.events >= 2)
                assertTrue("${ex.name}/${style.displayName} matched RMS ≈ source ($matchedRms vs $srcRms)", abs(db(matchedRms) - db(srcRms)) < 0.01)
                assertTrue("${ex.name}/${style.displayName} level-matched peak does not exceed full scale", matchedPeak <= 1.05f)
                lines += listOf(
                    ex.name, style.displayName,
                    "%.1f".format(db(srcPeak.toDouble())), "%.1f".format(db(srcRms)),
                    "%.1f".format(db(out.third.toDouble())), "%.1f".format(db(rawRms)),
                    "%.1f".format(db(matchedPeak)), "%.1f".format(db(matchedRms)),
                    "%.1f".format(headroom),
                    "%.0f".format(srcCentroid), "%.0f".format(outCentroid),
                    layers.toString(), d.events.toString(),
                    if (d.eventKind >= 0) AtmosphereEventKind.entries.getOrNull(d.eventKind)?.name ?: "" else "",
                    plan.targets.joinToString("+") { it.id } + (if (plan.noOp) "|NO_OP" else ""),
                ).joinToString(",")
                println("AB|" + lines.last())
            }
        }
        assertTrue("A/B checks ran", checks == 15)
        val dir = File("build/reports/v019_ab").apply { mkdirs() }
        File(dir, "ab_measurements.csv").writeText(lines.joinToString("\n") + "\n")
    }
}
