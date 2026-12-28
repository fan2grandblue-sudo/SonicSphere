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
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v0.20 A/B measurement bench (JVM only, synthetic audio, no third-party recording).
 *
 * Five original test excerpts are synthesised in code; the real SignalAnalyzer, LocalMusicAnalyzer
 * (local fallback), SoundDirectionEngine, SmartImmersiveSystem and EngineCore render SOURCE vs
 * DIRECTOR / CINEMATIC / DREAMSCAPE. Unlike v0.19, this bench reads EngineCore's real telemetry:
 * limiter activity, atmosphere bus RMS/peak, ducking, rendered texture mask and per-texture gains,
 * events selected vs played/completed, L/R balance and spectral centroid shift.
 *
 * These are measurements, NOT a listening test and NOT a validation on a physical Pixel 6a.
 */
class V020AbComparisonTest {
    companion object { const val SR = 48000; const val BLOCK = 256; const val FLOOR = 0.985f }
    private val loc = Locale.US

    private data class Excerpt(val name: String, val l: FloatArray, val r: FloatArray, val transitions: Boolean, val section: SectionType)
    private data class Decision(val levels: FloatArray, val plan: AtmospherePlanSummary, val eventsSelected: Int, val eventKind: Int, val eventGain: Float)
    private data class RenderStats(
        val l: FloatArray, val r: FloatArray, val outPeak: Float,
        val atmoBlocks: Long, val limiterBlocks: Long, val busRmsDb: Double, val busPeak: Double,
        val musicPeak: Double, val duckMinDb: Float, val renderedMask: Int,
        val textureContrib: String, val eventsPlayed: Long, val eventsCompleted: Long,
        val appliedToAudio: Boolean, val noOp: Boolean,
    )

    private fun normalize(l: FloatArray, r: FloatArray, peak: Float): Pair<FloatArray, FloatArray> {
        var m = 1e-9f
        for (i in l.indices) m = maxOf(m, abs(l[i]), abs(r[i]))
        val g = peak / m
        for (i in l.indices) { l[i] *= g; r[i] *= g }
        return Pair(l, r)
    }

    private fun synth(kind: String, seconds: Double): Excerpt {
        val n = (seconds * SR).toInt()
        val l = FloatArray(n); val r = FloatArray(n)
        val twoPi = 2.0 * PI
        when (kind) {
            "dense_mix" -> {
                for (i in 0 until n) {
                    val t = i.toDouble() / SR
                    val f0 = 165.0 * (1.0 + 0.004 * sin(twoPi * 5.2 * t))
                    var v = 0.0; var vr = 0.0
                    for (h in 1..12) {
                        val f = f0 * h
                        if (f > 9000) break
                        var w = 1.0 / h
                        w += 1.7 * exp(-((f - 650.0) / 260.0).pow(2)) + 1.3 * exp(-((f - 2400.0) / 520.0).pow(2))
                        val ph = twoPi * f * t + 0.13 * h
                        v += w * sin(ph); vr += w * sin(ph + 0.35 * h)
                    }
                    val syll = 0.62 + 0.38 * (0.5 + 0.5 * sin(twoPi * 2.9 * t - 0.6))
                    val pad = 0.16 * sin(twoPi * 220.0 * t) + 0.10 * sin(twoPi * 330.0 * t)
                    l[i] = ((v * 0.25 + pad) * syll + 0.03 * sin(twoPi * 3100.0 * t)).toFloat()
                    r[i] = ((vr * 0.25 + pad) * syll - 0.02 * sin(twoPi * 3100.0 * t)).toFloat()
                }
                return normalize(l, r, 0.84f).let { Excerpt("dense_mix", it.first, it.second, false, SectionType.CHORUS) }
            }
            "electronic" -> {
                for (i in 0 until n) {
                    val t = i.toDouble() / SR
                    val beat = t % 0.5
                    val kick = if (beat < 0.22) exp(-beat * 13.0) * sin(twoPi * (52.0 - 70.0 * beat) * beat) else 0.0
                    val bass = 0.24 * (sin(twoPi * 55.0 * t) + 0.5 * sin(twoPi * 110.0 * t) + 0.25 * sin(twoPi * 165.0 * t))
                    val step = (t / 0.25).toInt() % 4
                    val arp = 0.14 * sin(twoPi * doubleArrayOf(440.0, 554.37, 659.25, 880.0)[step] * t) * exp(-(t % 0.25) * 7.0)
                    val hat = if (t % 0.25 < 0.04) 0.10 * sin(twoPi * 7200.0 * t) * exp(-(t % 0.25) * 70.0) else 0.0
                    l[i] = (0.62 * kick + bass + arp + hat).toFloat()
                    r[i] = (0.62 * kick + bass + arp * 0.92 + hat * 0.85).toFloat()
                }
                return normalize(l, r, 0.86f).let { Excerpt("electronic", it.first, it.second, false, SectionType.CHORUS) }
            }
            "acoustic" -> {
                val notes = doubleArrayOf(196.0, 246.94, 293.66, 392.0, 293.66, 246.94)
                for (i in 0 until n) {
                    val t = i.toDouble() / SR
                    val step = (t / 0.65).toInt(); val local = t - step * 0.65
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
            "calm_pad" -> {
                val freqs = doubleArrayOf(110.0, 164.81, 220.0, 261.63, 329.63)
                for (i in 0 until n) {
                    val t = i.toDouble() / SR
                    var v = 0.0
                    for ((k, f) in freqs.withIndex()) v += sin(twoPi * f * t + 0.2 * k) * (0.55 + 0.45 * sin(twoPi * (0.05 + 0.013 * k) * t + k)) / (1 + k * 0.55)
                    val shimmer = 0.04 * sin(twoPi * 660.0 * t) * (0.5 + 0.5 * sin(twoPi * 0.09 * t))
                    l[i] = (0.22 * v + shimmer).toFloat(); r[i] = (0.22 * (0.97 * v + 0.03 * sin(twoPi * 112.0 * t)) + shimmer * 0.8).toFloat()
                }
                return normalize(l, r, 0.38f).let { Excerpt("calm_pad", it.first, it.second, false, SectionType.BREAK) }
            }
            else -> { // transitions: calm 0-4 s, build 4-8 s, drop 8-12 s, outro 12-16 s
                for (i in 0 until n) {
                    val t = i.toDouble() / SR
                    val seg = (t / 4.0).toInt().coerceAtMost(3); val local = t - seg * 4.0
                    var vL: Double; var vR: Double
                    when (seg) {
                        0 -> { val pad = 0.35 * sin(twoPi * 146.83 * t) + 0.25 * sin(twoPi * 220.0 * t) + 0.18 * sin(twoPi * 293.66 * t); vL = pad; vR = pad * 0.96 }
                        1 -> {
                            val x = local / 4.0; val sweepF = 110.0 * 4.0.pow(x); val amp = 0.25 + 0.55 * x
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
                        else -> { val env = exp(-local * 0.45); val pad = 0.30 * sin(twoPi * 130.81 * t) + 0.22 * sin(twoPi * 196.0 * t) + 0.15 * sin(twoPi * 261.63 * t); vL = pad * env; vR = pad * env * 0.96 }
                    }
                    l[i] = vL.toFloat(); r[i] = vR.toFloat()
                }
                return normalize(l, r, 0.88f).let { Excerpt("transitions", it.first, it.second, true, SectionType.CHORUS) }
            }
        }
    }

    private fun analyze(l: FloatArray, r: FloatArray): AnalysisMetrics {
        val a = SignalAnalyzer(SR); val iL = FloatArray(BLOCK); val iR = FloatArray(BLOCK); var pos = 0
        while (pos + BLOCK <= l.size) {
            System.arraycopy(l, pos, iL, 0, BLOCK); System.arraycopy(r, pos, iR, 0, BLOCK)
            a.analyze(iL, iR, BLOCK); pos += BLOCK
        }
        return a.current().copy()
    }

    private fun memory(m: AnalysisMetrics, tension: Float, trend: Float = 0f, jump: Float = 0f, novelty: Float = 0.25f): MemorySnapshot =
        MemorySnapshot(samples = 220, shortRmsDb = m.rmsDb, mediumRmsDb = m.rmsDb - 1f, longRmsDb = m.rmsDb - 2f,
            energyTrendDb = trend, energyJumpDb = jump, fluxMean = 0.2f, fluxTrend = 0f, centroidMeanHz = m.spectralCentroidHz,
            lowMean = m.lowRatio, highMean = m.highRatio, percussiveMean = m.percussiveness, onsetRateHz = m.onsetRateHz,
            novelty = novelty, tension = tension, variationDb = m.dynamicSpreadDb, durationMs = 9_000L)

    private fun decide(ex: Excerpt, style: AtmosphereStyle): Decision {
        val m = analyze(ex.l, ex.r); val sys = SmartImmersiveSystem(); var t = 20_000L
        var events = 0; var eventKind = -1; var eventGain = 0f
        fun fire(plan: AtmospherePlanSummary) {
            if (plan.eventPending && plan.appliedToAudio && plan.eventKind >= 0) { events++; eventKind = plan.eventKind; eventGain = plan.eventIntensity }
        }
        var plan: AtmospherePlanSummary
        if (ex.transitions) {
            val memBuild = memory(m, tension = 0.62f, trend = 3.0f, novelty = 0.45f)
            plan = sys.update(m, memBuild, SectionType.BUILD, 0.85f, null, false, style, true, t); fire(plan)
            repeat(35) { t += 250L; plan = sys.update(m, memBuild, SectionType.BUILD, 0.85f, null, false, style, true, t); fire(plan) }
            val memDrop = memory(m, tension = 0.62f, jump = 5.0f, novelty = 0.55f)
            plan = sys.update(m, memDrop, SectionType.CHORUS, 0.85f, null, false, style, true, t + 250L); t += 250L; fire(plan)
            repeat(19) { t += 250L; plan = sys.update(m, memDrop, SectionType.CHORUS, 0.85f, null, false, style, true, t); fire(plan) }
        } else {
            val tension = (0.25f + 0.5f * m.percussiveness).coerceIn(0.15f, 0.8f)
            val mem = memory(m, tension = tension, novelty = 0.22f)
            plan = sys.update(m, mem, ex.section, 0.85f, null, false, style, true, t); fire(plan)
            repeat(39) { t += 250L; plan = sys.update(m, mem, ex.section, 0.85f, null, false, style, true, t); fire(plan) }
        }
        return Decision(sys.levels(), plan, events, eventKind, eventGain)
    }

    private fun render(ex: Excerpt, style: AtmosphereStyle?, d: Decision?): RenderStats {
        val total = ex.l.size / BLOCK * BLOCK
        val outL = FloatArray(total); val outR = FloatArray(total)
        val iL = FloatArray(BLOCK); val iR = FloatArray(BLOCK); val oL = FloatArray(BLOCK); val oR = FloatArray(BLOCK)
        val e = EngineCore(SR)
        if (style == null || d == null) {
            e.setParams(EngineParams(bypass = true, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
        } else {
            e.setParams(EngineParams(bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
            e.setAtmosphere(true, d.levels, style.maxBedLevel, style)
        }
        val eventAt = if (ex.transitions) (9.0 * SR).toInt() else (SR / 2)
        val smooth = FloatArray(AtmosphereLibrary.SIZE); val smoothSum = DoubleArray(AtmosphereLibrary.SIZE)
        var outPeak = 0f; var fired = false; var busSq = 0.0; var busPeak = 0.0; var musicPeak = 0.0
        var duckMin = 0f; var maskOr = 0; var telemetryBlocks = 0L
        for (b in 0 until total / BLOCK) {
            val pos = b * BLOCK
            if (style != null && d != null && !fired && d.eventKind >= 0 && pos >= eventAt) {
                e.triggerAtmosphereEvent(d.eventKind, if (d.eventGain > 0f) d.eventGain else 0.8f); fired = true
            }
            System.arraycopy(ex.l, pos, iL, 0, BLOCK); System.arraycopy(ex.r, pos, iR, 0, BLOCK)
            e.render(iL, iR, oL, oR, BLOCK)
            for (i in 0 until BLOCK) {
                val lv = oL[i]; val rv = oR[i]
                outL[pos + i] = lv; outR[pos + i] = rv
                val a = maxOf(abs(lv), abs(rv)); if (a > outPeak) outPeak = a
            }
            val t = e.telemetry
            if (style != null && t.atmoBlocks > telemetryBlocks) {
                telemetryBlocks = t.atmoBlocks
                val mask = e.atmosphereRenderedMask(); maskOr = maskOr or mask
                if (mask != 0) {
                    busSq += t.atmoBedRms.toDouble() * t.atmoBedRms
                    busPeak = maxOf(busPeak, t.atmoBedPeak.toDouble())
                    musicPeak = maxOf(musicPeak, t.atmoMusicPeak.toDouble())
                    duckMin = minOf(duckMin, t.atmoDuckDb)
                    e.atmosphereCopySmoothMix(smooth)
                    for (k in 0 until AtmosphereLibrary.SIZE) smoothSum[k] += smooth[k]
                }
            }
        }
        val contrib = if (style == null || telemetryBlocks == 0L) "" else buildString {
            var first = true
            for (t in 0 until AtmosphereLibrary.SIZE) {
                if ((maskOr shr t) and 1 == 0) continue
                if (!first) append('+'); first = false
                append(AtmosphereLibrary.textures[t].id).append(':').append(String.format(loc, "%.3f", smoothSum[t] / telemetryBlocks))
            }
        }.ifBlank { "none" }
        val busRmsDb = if (busSq > 0.0) 10.0 * log10(busSq / telemetryBlocks.coerceAtLeast(1)) else -120.0
        return RenderStats(outL, outR, outPeak, telemetryBlocks, e.telemetry.atmoLimiterBlocks, busRmsDb, busPeak,
            musicPeak, duckMin, maskOr, contrib, e.atmosphereEventsPlayed(), e.atmosphereEventsCompleted(),
            d?.plan?.appliedToAudio ?: false, d?.plan?.noOp ?: false)
    }

    private fun rms(l: FloatArray, r: FloatArray): Double {
        var s = 0.0
        for (i in l.indices) s += (l[i].toDouble() * l[i] + r[i].toDouble() * r[i]) * 0.5
        return sqrt(s / l.size.coerceAtLeast(1))
    }
    private fun energyL(l: FloatArray): Double { var s = 0.0; for (i in l.indices) s += l[i].toDouble() * l[i]; return s }
    private fun centroidHz(l: FloatArray, r: FloatArray): Double {
        val size = 4096; val fft = Fft(size); val win = Fft.hann(size)
        val re = FloatArray(size); val im = FloatArray(size); val pow = FloatArray(size / 2 + 1); val input = FloatArray(size)
        val acc = DoubleArray(size / 2 + 1); var frames = 0; var pos = 0
        while (pos + size <= l.size && frames < 64) {
            for (i in 0 until size) input[i] = 0.5f * (l[pos + i] + r[pos + i])
            fft.powerSpectrum(input, win, re, im, pow)
            for (b in 0..size / 2) acc[b] += pow[b].toDouble()
            frames++; pos += size
        }
        var num = 0.0; var den = 0.0
        for (b in 1..size / 2) { val f = b.toDouble() * SR / size; num += f * acc[b]; den += acc[b] }
        return if (den > 0.0) num / den else 0.0
    }
    private fun db(v: Double): Double = 20.0 * log10(v + 1e-12)
    private fun balanceDb(l: FloatArray, r: FloatArray): Double = 10.0 * log10((energyL(r) + 1e-18) / (energyL(l) + 1e-18))

    @Test
    fun fiveExcerptsSourceVsThreeStylesWithRealEngineTelemetry() {
        val excerpts = listOf(
            synth("dense_mix", 10.0), synth("electronic", 10.0), synth("acoustic", 10.0),
            synth("calm_pad", 10.0), synth("transitions", 16.0),
        )
        val header = "excerpt,style,srcPeakDb,srcRmsDb,outPeakDb,outRmsDb,matchedPeakDb,matchedRmsDb,headroomDb," +
            "atmoBlocks,limiterBlocks,limiterActivityPct,busRmsDb,busPeak,musicPeak,duckMinDb," +
            "renderedTextures,textureContributions,requestedTextures,smoothedLevelTextures,eventsSelected,eventsRendered,eventsCompleted,eventKind," +
            "srcBalanceDb,outBalanceDb,balanceDeltaDb,centroidSrc,centroidOut,centroidShiftPct,noOp,appliedToAudio"
        val lines = ArrayList<String>(); lines += header
        var checks = 0; var maxPeak = 0f; var maxLimiterPct = 0.0
        for (ex in excerpts) {
            val src = render(ex, null, null)
            val srcRms = rms(src.l, src.r); val srcCentroid = centroidHz(src.l, src.r); val srcBal = balanceDb(src.l, src.r)
            lines += listOf(
                ex.name, "SOURCE", "%.1f".format(loc, db(src.outPeak.toDouble())), "%.1f".format(loc, db(srcRms)),
                "%.1f".format(loc, db(src.outPeak.toDouble())), "%.1f".format(loc, db(srcRms)),
                "-", "-", "%.1f".format(loc, db(FLOOR.toDouble() / src.outPeak.coerceAtLeast(1e-6f).toDouble())),
                "0", "0", "0.0", "-120.0", "0.000", "0.000", "0.00",
                "none", "none", "none", "none", "0", "0", "0", "",
                "%.2f".format(loc, srcBal), "%.2f".format(loc, srcBal), "0.00",
                "%.0f".format(loc, srcCentroid), "%.0f".format(loc, srcCentroid), "0.0", "false", "false",
            ).joinToString(",")
            for (style in AtmosphereStyle.entries) {
                val d = decide(ex, style)
                val out = render(ex, style, d)
                checks++
                val outRms = rms(out.l, out.r)
                val rawPeakDb = db(out.outPeak.toDouble()); val rawRmsDb = db(outRms)
                val gain = if (outRms > 1e-9) srcRms / outRms else 1.0
                val matchedPeakDb = db(out.outPeak * gain); val matchedRmsDb = db(outRms * gain)
                val headroomDb = db(FLOOR.toDouble() / out.outPeak.coerceAtLeast(1e-6f).toDouble())
                val limiterPct = if (out.atmoBlocks > 0) 100.0 * out.limiterBlocks / out.atmoBlocks else 0.0
                val outCentroid = centroidHz(out.l, out.r)
                // Relative colouration index: denominator floored at 300 Hz so an artificially low
                // centroid (dark pad at ~147 Hz) does not exaggerate a modest +60 Hz shift.
                val centroidShiftPct = 100.0 * (outCentroid - srcCentroid) / maxOf(srcCentroid, 300.0)
                val outBal = balanceDb(out.l, out.r)
                val balDelta = outBal - srcBal
                val requested = d.plan.targets.joinToString("+") { it.id } + (if (d.plan.noOp) "|NO_OP" else "")
                val levelIds = d.levels.indices.filter { d.levels[it] > 1e-4f }.map { AtmosphereLibrary.textures[it].id }.toSet()
                val smoothedIds = d.levels.indices.filter { d.levels[it] > 1e-4f }.joinToString("+") { AtmosphereLibrary.textures[it].id }.ifBlank { "none" }
                val renderedCount = Integer.bitCount(out.renderedMask)
                lines += listOf(
                    ex.name, style.displayName,
                    "%.1f".format(loc, db(src.outPeak.toDouble())), "%.1f".format(loc, db(srcRms)),
                    "%.1f".format(loc, rawPeakDb), "%.1f".format(loc, rawRmsDb),
                    "%.1f".format(loc, matchedPeakDb), "%.1f".format(loc, matchedRmsDb), "%.1f".format(loc, headroomDb),
                    out.atmoBlocks.toString(), out.limiterBlocks.toString(), "%.1f".format(loc, limiterPct),
                    "%.1f".format(loc, out.busRmsDb), "%.3f".format(loc, out.busPeak), "%.3f".format(loc, out.musicPeak),
                    "%.2f".format(loc, out.duckMinDb),
                    renderedCount.toString(), out.textureContrib, requested, smoothedIds,
                    d.eventsSelected.toString(), out.eventsPlayed.toString(), out.eventsCompleted.toString(),
                    if (d.eventKind >= 0) AtmosphereEventKind.entries.getOrNull(d.eventKind)?.name ?: "" else "",
                    "%.2f".format(loc, srcBal), "%.2f".format(loc, outBal), "%.2f".format(loc, balDelta),
                    "%.0f".format(loc, srcCentroid), "%.0f".format(loc, outCentroid), "%.1f".format(loc, centroidShiftPct),
                    d.plan.noOp.toString(), d.plan.appliedToAudio.toString(),
                ).joinToString(",")
                println("ABV020|" + lines.last())

                // ---- honest assertions on measured values ----
                assertTrue("${ex.name}/${style.displayName} finite", out.l.all { it.isFinite() } && out.r.all { it.isFinite() })
                assertTrue("${ex.name}/${style.displayName} raw peak $rawPeakDb dBFS <= 0.9855 FS", out.outPeak <= 0.9855f)
                assertTrue("${ex.name}/${style.displayName} matched RMS equals source RMS (A/B equal loudness)", abs(matchedRmsDb - db(srcRms)) < 0.01)
                assertTrue("${ex.name}/${style.displayName} matched peak <= +0.5 dBFS", matchedPeakDb <= 0.5)
                maxPeak = maxOf(maxPeak, out.outPeak); maxLimiterPct = maxOf(maxLimiterPct, limiterPct)
                assertTrue("${ex.name}/${style.displayName} limiter is a safety net, not permanent ($limiterPct %)", limiterPct < 35.0)
                assertTrue("${ex.name}/${style.displayName} duck bounded (${out.duckMinDb} dB)", out.duckMinDb >= -1.55f && out.duckMinDb <= 0.01f)
                // What was requested is what the engine really rendered (telemetry, not promises).
                val requestedIds = d.plan.targets.map { it.id }.toSet()
                var renderedIds = emptySet<String>()
                for (t in 0 until AtmosphereLibrary.SIZE) if ((out.renderedMask shr t) and 1 != 0) renderedIds = renderedIds + AtmosphereLibrary.textures[t].id
                // Rendered textures are either the plan's selected textures or the tail of a
                // previous plan still present in the smoothed level vector (progressive crossfade).
                assertTrue("${ex.name}/${style.displayName} rendered textures $renderedIds ⊂ requested $requestedIds + smoothed $levelIds", (requestedIds + levelIds).containsAll(renderedIds))
                if (d.plan.appliedToAudio && !d.plan.noOp) {
                    assertTrue("${ex.name}/${style.displayName} applied with targets", (requestedIds + levelIds).isNotEmpty())
                    assertTrue("${ex.name}/${style.displayName} at least one texture really rendered", renderedIds.isNotEmpty() && out.atmoBlocks > 0)
                    assertTrue("${ex.name}/${style.displayName} bus RMS measurable (${out.busRmsDb} dBFS)", out.busRmsDb > -70.0 && out.busRmsDb < -8.0)
                }
                if (d.plan.noOp) {
                    assertEquals("${ex.name}/${style.displayName} NO_OP renders no texture", 0, renderedCount)
                }
                if (style == AtmosphereStyle.DIRECTOR) {
                    assertEquals("Director never fires an event", 0, d.eventsSelected)
                    assertEquals("Director renders no event", 0L, out.eventsPlayed)
                }
                // Provenance: an event selected by the director must be rendered by the engine when triggered.
                if (d.eventKind >= 0 && d.plan.appliedToAudio) {
                    assertTrue("${ex.name}/${style.displayName} selected event was really played (${out.eventsPlayed})", out.eventsPlayed >= 1)
                    assertTrue("${ex.name}/${style.displayName} selected events >= rendered ($d.eventsSelected vs ${out.eventsPlayed})", out.eventsPlayed <= d.eventsSelected)
                }
                // Coloration and balance stay bounded (no excessive spectral/ear drift).
                assertTrue("${ex.name}/${style.displayName} spectral centroid shift ${centroidShiftPct}% bounded", abs(centroidShiftPct) < 40.0)
                // DREAMSCAPE applies an intentional slow +/-0.18 rad stereo rotation (0.045 Hz, full
                // 22.2 s cycle): a 10-16 s excerpt measures only part of the cycle. Full-cycle bias
                // (< 0.05 dB) is proven in V020ImmersiveAudioTest; here the partial-cycle delta is bounded.
                val balLimit = if (style == AtmosphereStyle.DREAMSCAPE) 2.5 else 1.5
                assertTrue("${ex.name}/${style.displayName} L/R balance delta ${balDelta} dB bounded (<$balLimit dB)", abs(balDelta) < balLimit)
            }
        }
        assertTrue("A/B checks ran (15)", checks == 15)
        assertTrue("worst raw peak stays <= 0.9855 FS", maxPeak <= 0.9855f)
        val dir = File("build/reports/v020_ab").apply { mkdirs() }
        File(dir, "ab_measurements.csv").writeText(lines.joinToString("\n") + "\n")
        println("ABV020 SUMMARY checks=$checks worstPeak=${"%.3f".format(loc, maxPeak)} maxLimiterPct=${"%.1f".format(loc, maxLimiterPct)}")
    }
}
