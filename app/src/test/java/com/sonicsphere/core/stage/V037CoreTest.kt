package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.engine.EngineCore
import com.sonicsphere.core.engine.EngineParams
import com.sonicsphere.core.smart.AnalysisMetrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

/**
 * v0.37 focused tests: immediate SMART startup, bass-bus look-ahead limiting before the final
 * true-peak guard, passthrough, finite output and JVM desktop performance.
 */
class V037CoreTest {
    private val sr = 48000
    private val block = 256

    private fun f(v: Double, d: Int = 3) = String.format(Locale.ROOT, "%.${d}f", v)

    private fun renderStage(stage: MusicSpatialStageV037, l: FloatArray, r: FloatArray, d: SpatialDirectiveV035): FloatArray {
        val n = l.size
        val out = FloatArray(n)
        val sl = FloatArray(block); val srh = FloatArray(block)
        for (b in 0 until n / block) {
            System.arraycopy(l, b * block, sl, 0, block); System.arraycopy(r, b * block, srh, 0, block)
            stage.process(sl, srh, block, d)
            System.arraycopy(sl, 0, out, b * block, block)
            System.arraycopy(srh, 0, out, b * block, 1)
        }
        // Re-run cleanly returning both channels through the caller helper below when needed.
        return out
    }

    private fun renderBoth(stage: MusicSpatialStageV037, l: FloatArray, r: FloatArray, d: SpatialDirectiveV035): Pair<FloatArray, FloatArray> {
        val n = l.size
        val outL = FloatArray(n); val outR = FloatArray(n)
        val sl = FloatArray(block); val srh = FloatArray(block)
        for (b in 0 until n / block) {
            System.arraycopy(l, b * block, sl, 0, block); System.arraycopy(r, b * block, srh, 0, block)
            stage.process(sl, srh, block, d)
            System.arraycopy(sl, 0, outL, b * block, block); System.arraycopy(srh, 0, outR, b * block, block)
        }
        return outL to outR
    }

    private fun renderV036(l: FloatArray, r: FloatArray, d: SpatialDirectiveV035): Pair<FloatArray, FloatArray> {
        val n = l.size
        val outL = FloatArray(n); val outR = FloatArray(n)
        val stage = MusicSpatialStageV036(sr, 2048)
        val sl = FloatArray(block); val srh = FloatArray(block)
        for (b in 0 until n / block) {
            System.arraycopy(l, b * block, sl, 0, block); System.arraycopy(r, b * block, srh, 0, block)
            stage.process(sl, srh, block, d)
            System.arraycopy(sl, 0, outL, b * block, block); System.arraycopy(srh, 0, outR, b * block, block)
        }
        return outL to outR
    }

    private fun fullDirective(style: AtmosphereStyle = AtmosphereStyle.CINEMATIC) = SpatialDirectiveV035(
        style = style, active = true, orbitMix = 0.70f, wideMix = 0.50f, airMix = 0.20f,
        azimuth = 0.40f, azimuthHigh = -0.30f, azimuthAir = 0.25f, distance = 0.35f, elevation = 0.12f,
        width = 0.60f, air = 0.45f, reflections = 0.40f, reverbDb = -18f, sideBoostDb = 5.0f,
        protectVoice = true, components = SpatialDirectiveV035.COMPONENT_ALL, neutral = false,
    )

    private fun bassKickVoice(seconds: Double = 8.0): Pair<FloatArray, FloatArray> {
        val n = (seconds * sr).toInt()
        val l = FloatArray(n); val r = FloatArray(n)
        var next = 0; var phase = 0.0
        for (i in 0 until n) {
            if (i == next) { next += (0.5 * sr).toInt(); phase = 0.0 }
            val ti = i - (next - (0.5 * sr).toInt())
            val t = ti.toDouble() / sr
            val env = if (ti >= 0 && t < 0.18) exp(-t / 0.045) else 0.0
            val sweep = 52.0 + 80.0 * exp(-t / 0.02)
            val kick = 1.00 * env * sin(2.0 * PI * sweep * t + phase) + 0.32 * sin(2.0 * PI * 55.0 * t)
            val voice = 0.13 * sin(2.0 * PI * 950.0 * t) + 0.06 * sin(2.0 * PI * 1900.0 * t)
            l[i] = (kick + voice).toFloat()
            r[i] = (kick + 0.92 * voice).toFloat()
        }
        var p = 1e-9
        for (i in 0 until n) { p = maxOf(p, abs(l[i].toDouble())); p = maxOf(p, abs(r[i].toDouble())) }
        val g = (0.92 / p).toFloat()
        for (i in 0 until n) { l[i] *= g; r[i] *= g }
        return l to r
    }

    @Test
    fun smartStartupDirectiveIsActiveOnFirstBlockWithoutNeutralGap() {
        val style = AtmosphereStyle.CINEMATIC
        val sys = SmartSpatialSystemV037(sr)
        val d = sys.startupDirective(style, 1000L)
        assertTrue("directive de démarrage active", d.active)
        assertTrue("pas neutre", !d.neutral)
        assertTrue("scène déjà ouverte (orbit %.2f)".format(d.orbitMix), d.orbitMix >= 0.5f)
        assertTrue("side déjà actif (%.2f dB)".format(d.sideBoostDb), d.sideBoostDb >= 5f)

        // Director with an unusable analysis (no audio yet) stays active instead of returning neutral.
        val d2 = sys.update(AnalysisMetrics(), false, "", 0f, style, true, null, 1050L)
        assertTrue("directive active sans analyse", d2.active && !d2.neutral)

        // Real engine: first rendered block already uses the V037 stage (no passthrough block).
        val engine = EngineCore(sr)
        engine.setParams(EngineParams(layers = emptyList(), bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
        engine.setMusicSpatialV037(d)
        val n = 8 * block
        val inL = FloatArray(n) { (0.20 * sin(2.0 * PI * 440.0 * it / sr)).toFloat() }
        val inR = FloatArray(n) { (0.18 * sin(2.0 * PI * 660.0 * it / sr)).toFloat() }
        val oL = FloatArray(block); val oR = FloatArray(block)
        engine.render(inL.copyOfRange(0, block), inR.copyOfRange(0, block), oL, oR, block)
        println("STARTUP blocks=%d active=%s neutral=%d".format(engine.musicSpatialV037Blocks(), engine.musicSpatialV037Active, engine.musicSpatialV037NeutralBlocks()))
        assertEquals("1 bloc traité", 1L, engine.musicSpatialV037Blocks())
        assertTrue("scène active dès le premier bloc", engine.musicSpatialV037Active)
        assertEquals("aucun bloc neutre", 0L, engine.musicSpatialV037NeutralBlocks())
        var finite = true
        for (i in 0 until block) if (!oL[i].isFinite() || !oR[i].isFinite()) finite = false
        assertTrue("sortie finie", finite)

        // A fresh stage with the startup directive must render non-silent audio from block 1.
        val stage = MusicSpatialStageV037(sr, 2048)
        val sl = FloatArray(block) { (0.25 * sin(2.0 * PI * 500.0 * it / sr)).toFloat() }
        val srh = sl.copyOf()
        stage.process(sl, srh, block, d)
        assertEquals(1L, stage.blocksProcessed())
        assertEquals(0L, stage.neutralBlockCount())
        assertTrue("module réellement actif", stage.isActive)
        var energy = 0.0
        for (i in 0 until block) if (sl[i].isFinite()) energy += sl[i].toDouble() * sl[i]
        assertTrue("sortie non silencieuse dès le premier bloc", energy > 1e-6)
    }

    @Test
    fun bassBusLookaheadLimiterReducesFullBandGuardActionAndKeepsVoiceStable() {
        val (l, r) = bassKickVoice(8.0)
        val d = fullDirective()
        val st36 = MusicSpatialStageV036(sr, 2048)
        val o36 = renderBoth36(st36, l, r, d)
        val st37 = MusicSpatialStageV037(sr, 2048)
        val o37 = renderBoth(st37, l, r, d)
        val tp36 = V034TestSupport.truePeak(o36.first, o36.second)
        val tp37 = V034TestSupport.truePeak(o37.first, o37.second)
        val vStep36 = V029TestSupport.stability(l, r, o36.first, o36.second)
        val vStep37 = V029TestSupport.stability(l, r, o37.first, o37.second)
        val inBass = V034TestSupport.bandStats(l, r, 60.0, 180.0)
        val outBass37 = V034TestSupport.bandStats(o37.first, o37.second, 60.0, 180.0)
        val inVoice = V034TestSupport.bandStats(l, r, 400.0, 3000.0)
        val outVoice37 = V034TestSupport.bandStats(o37.first, o37.second, 400.0, 3000.0)
        println("LOWLIM lowPeak37=%.3f lowSlow=%.3f".format(st37.telemetry().base.preLimiterLowPeak, st37.telemetry().base.lowSlowRms))
        println("LOWLIM v36_tpGuardPct=%.1f v36_tpGuardMinDb=%.2f v37_tpGuardPct=%.1f v37_tpGuardMinDb=%.2f lowLimPct=%.1f lowLimMinDb=%.2f".format(
            st36.telemetry().truePeakGuardActivePct, st36.telemetry().truePeakGuardMaxRedDb,
            st37.telemetry().truePeakGuardActivePct, st37.telemetry().truePeakGuardMaxRedDb,
            st37.lowLimiterActivePct(), st37.lowLimiterMaxRedDb()))
        println("LOWLIM tp36=%.4f tp37=%.4f voiceStep36=%.3f voiceStep37=%.3f bassDelta37=%.3f voiceDelta37=%.3f".format(
            tp36, tp37, vStep36.voiceStepMax, vStep37.voiceStepMax,
            outBass37.rmsDb - inBass.rmsDb, outVoice37.rmsDb - inVoice.rmsDb))
        assertTrue("V0.37 true peak ≤ 1.000 (%.4f)".format(tp37), tp37 <= 1.000)
        assertTrue("V0.37 0 hard clip", vStep37.hardClipSamples == 0)
        assertTrue("limiteur basses actif", st37.lowLimiterActivePct() > 1f)
        assertTrue("garde pleine bande moins sollicité que V0.36 (%.1f%% < %.1f%%)".format(
            st37.telemetry().truePeakGuardActivePct, st36.telemetry().truePeakGuardActivePct),
            st37.telemetry().truePeakGuardActivePct < st36.telemetry().truePeakGuardActivePct)
        assertTrue("voix stable ≤ V0.36 (%.3f ≤ %.3f)".format(vStep37.voiceStepMax, vStep36.voiceStepMax),
            vStep37.voiceStepMax <= vStep36.voiceStepMax + 0.05)
        assertTrue("basses conservées (Δ %.3f dB)".format(outBass37.rmsDb - inBass.rmsDb), outBass37.rmsDb - inBass.rmsDb >= -0.60)
        assertTrue("voix conservée (Δ %.3f dB)".format(outVoice37.rmsDb - inVoice.rmsDb), outVoice37.rmsDb - inVoice.rmsDb >= -0.30)
    }

    private fun renderBoth36(stage: MusicSpatialStageV036, l: FloatArray, r: FloatArray, d: SpatialDirectiveV035): Pair<FloatArray, FloatArray> {
        val n = l.size
        val outL = FloatArray(n); val outR = FloatArray(n)
        val sl = FloatArray(block); val srh = FloatArray(block)
        for (b in 0 until n / block) {
            System.arraycopy(l, b * block, sl, 0, block); System.arraycopy(r, b * block, srh, 0, block)
            stage.process(sl, srh, block, d)
            System.arraycopy(sl, 0, outL, b * block, block); System.arraycopy(srh, 0, outR, b * block, block)
        }
        return outL to outR
    }

    @Test
    fun inactiveDirectiveIsBitExactPassthroughAndResetClearsState() {
        val stage = MusicSpatialStageV037(sr, 2048)
        val n = 4 * block
        val l = FloatArray(n) { (0.3 * sin(2.0 * PI * 330.0 * it / sr)).toFloat() }
        val r = FloatArray(n) { (0.25 * sin(2.0 * PI * 550.0 * it / sr)).toFloat() }
        val oL = FloatArray(n); val oR = FloatArray(n)
        val sl = FloatArray(block); val srh = FloatArray(block)
        val inactive = SpatialDirectiveV035(style = AtmosphereStyle.DIRECTOR, active = false, neutral = true)
        for (b in 0 until n / block) {
            System.arraycopy(l, b * block, sl, 0, block); System.arraycopy(r, b * block, srh, 0, block)
            stage.process(sl, srh, block, inactive)
            System.arraycopy(sl, 0, oL, b * block, block); System.arraycopy(srh, 0, oR, b * block, block)
        }
        for (i in 0 until n) { assertEquals(l[i], oL[i], 0f); assertEquals(r[i], oR[i], 0f) }
        stage.reset()
        assertEquals(0L, stage.blocksProcessed())
        assertTrue(!stage.isActive)
        assertTrue(stage.telemetry().base.outPeak == 0f)
    }

    @Test
    fun stageV037PerformanceNotBelowV036() {
        val (l, r) = bassKickVoice(8.0)
        val d = fullDirective()
        repeat(2) { renderBoth(MusicSpatialStageV037(sr, 2048), l, r, d) }
        fun bench(make: () -> Any): Double {
            val times = ArrayList<Double>()
            repeat(5) {
                val it0 = l.copyOf(); val it1 = r.copyOf()
                val s = make()
                val t0 = System.nanoTime()
                when (s) {
                    is MusicSpatialStageV037 -> renderBoth(s, it0, it1, d)
                    is MusicSpatialStageV036 -> renderBoth36(s, it0, it1, d)
                }
                times += (System.nanoTime() - t0) / 1e6
            }
            times.sort()
            return times[times.size / 2]
        }
        val ms36 = bench { MusicSpatialStageV036(sr, 2048) }
        val ms37 = bench { MusicSpatialStageV037(sr, 2048) }
        val rt36 = 8000.0 / ms36; val rt37 = 8000.0 / ms37
        println("V037_PERF ms36=%.2f rt36=%.1fx ms37=%.2f rt37=%.1fx ratio=%.2f".format(ms36, rt36, ms37, rt37, rt36 / rt37))
        assertTrue("V0.37 pas plus de 1.35x plus lent que V0.36 (ratio %.2f)".format(rt36 / rt37), rt37 >= rt36 / 1.35)
    }
}
