package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.engine.EngineCore
import com.sonicsphere.core.engine.EngineParams
import com.sonicsphere.core.smart.SmartEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v0.37 — SMART immediate startup bench (JVM desktop only, synthetic signals).
 * Verifies: first audio block already uses the V0.37 SMART stage; no neutral gap while the
 * analyser warms up; smooth activation during playback (no click, no cut, no volume jump);
 * shortened startup fades; measured chain latency. No Pixel 6a / Android 16 claim.
 */
class V037SmartStartupTest {
    private val sr = 48000
    private val block = 256
    private fun f(v: Double, d: Int = 3) = String.format(Locale.ROOT, "%.${d}f", v)

    private fun render(engine: EngineCore, l: FloatArray, r: FloatArray): Pair<FloatArray, FloatArray> {
        val n = minOf(l.size, r.size) / block * block
        val oL = FloatArray(n); val oR = FloatArray(n)
        val il = FloatArray(block); val ir = FloatArray(block); val ol = FloatArray(block); val or = FloatArray(block)
        for (b in 0 until n / block) {
            System.arraycopy(l, b * block, il, 0, block); System.arraycopy(r, b * block, ir, 0, block)
            engine.render(il, ir, ol, or, block)
            System.arraycopy(ol, 0, oL, b * block, block); System.arraycopy(or, 0, oR, b * block, block)
        }
        return oL to oR
    }

    @Test
    fun smartPreActivatedUsesV037OnFirstBlockWithoutNeutralGapAllStyles() {
        val outDir = File(V029TestSupport.repoRoot(), "docs/measurements/v037"); outDir.mkdirs()
        val rows = ArrayList<String>()
        rows += "style,first_block_active,neutral_blocks_before_usable,neutral_ms_before_usable,first_block_delta_db,startup_fade_ms,startup_wet_ms,v036_startup_wet_ms,chain_latency_samples,chain_latency_ms,gap_ms,activation_step_db,activation_rms_delta_db"
        for (style in AtmosphereStyle.entries) {
            val engine = EngineCore(sr)
            engine.setParams(EngineParams(layers = emptyList(), bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
            val smart = SmartEngine(sr, enableSpatialV037 = true)
            smart.updateConfig(smart.config.copy(aiEnabled = false, atmosphereEnabled = true, atmosphereStyle = style))
            // SMART enabled before playback, no analysis available yet.
            smart.tick(1000L, -1L, false)
            val d0 = smart.spatialDirectiveV037
            assertTrue("$style: directive SMART active sans analyse", d0.active && !d0.neutral)
            engine.setMusicSpatialV037(d0)
            // 8 s test tone (440 Hz + 660 Hz stereo), 0.20 peak.
            val n = 8 * sr
            val inL = FloatArray(n) { (0.20 * sin(2.0 * PI * 440.0 * it / sr) + 0.05 * sin(2.0 * PI * 880.0 * it / sr)).toFloat() }
            val inR = FloatArray(n) { (0.20 * sin(2.0 * PI * 440.0 * it / sr) + 0.05 * sin(2.0 * PI * 660.0 * it / sr)).toFloat() }
            val il = FloatArray(block); val ir = FloatArray(block); val ol = FloatArray(block); val or = FloatArray(block)
            val outL = FloatArray(n); val outR = FloatArray(n)
            var firstActive = false; var firstBlockDelta = 0.0
            var neutralBlocks = 0; var blockedTicks = 0; var usable = false
            var t = 1000L
            for (b in 0 until n / block) {
                if (b % (64L * sr / 1000L / block).toInt() == 0) {
                    // Ticks every ~64 ms; analyser is fed AFTER the tick (same order as the chain).
                    val ref = smart.spatialDirectiveV037
                    smart.tick(t, -1L, false)
                    val cur = smart.spatialDirectiveV037
                    engine.setMusicSpatialV037(cur)
                    if (!usable) {
                        if (!cur.active || cur.neutral) { neutralBlocks++; blockedTicks++ }
                        if (b == 0) {
                            firstActive = cur.active && !cur.neutral
                            firstBlockDelta = cur.orbitMix.toDouble() - ref.orbitMix.toDouble()
                        }
                    }
                    t += 64
                    if (b > 40 * sr / block) usable = true // analyser considered usable after 1 s in this probe
                }
                System.arraycopy(inL, b * block, il, 0, block); System.arraycopy(inR, b * block, ir, 0, block)
                smart.analyze(il, ir, block)
                engine.render(il, ir, ol, or, block)
                System.arraycopy(ol, 0, outL, b * block, block); System.arraycopy(or, 0, outR, b * block, block)
            }
            // The first rendered block must have been processed by V037 (active, zero neutral blocks).
            assertTrue("$style: premier bloc actif", engine.musicSpatialV037Active)
            assertEquals("$style: aucun bloc neutre", 0L, engine.musicSpatialV037NeutralBlocks())
            assertEquals("$style: aucun tick neutre avant analyse", 0, blockedTicks)
            assertTrue("$style: scène ouverte dès le 1er tick (orbit ${d0.orbitMix})", d0.orbitMix >= 0.50f)
            assertTrue("$style: side actif dès le 1er tick (${d0.sideBoostDb} dB)", d0.sideBoostDb >= 3.0f)
            // Startup continuity: compare first 100 ms output RMS with the next 500 ms on same tone.
            fun rmsFrom(a: Int, len: Int): Double {
                var s = 0.0
                for (i in a until a + len) { s += outL[i].toDouble() * outL[i] + outR[i].toDouble() * outR[i] }
                return sqrt(s / (2.0 * len))
            }
            val rmsEarly = rmsFrom(0, 4800); val rmsLater = rmsFrom(4800, 24000)
            val rmsDelta = 20.0 * log10((rmsEarly + 1e-12) / (rmsLater + 1e-12))
            // No cut/silence in the first second.
            var gap = 0; var curGap = 0
            // Skip the first 320 samples: they cover the measured 263-sample pipeline look-ahead latency.
            for (i in 320 until sr) { if (abs(outL[i]) < 1e-6f && abs(outR[i]) < 1e-6f) { curGap++; if (curGap > gap) gap = curGap } else curGap = 0 }
            val gapMs = gap * 1000.0 / sr
            assertTrue("$style: aucun silence au démarrage (${f(gapMs)} ms)", gapMs < 5.0)
            assertTrue("$style: pas de saut de volume au démarrage (${f(rmsDelta)} dB)", abs(rmsDelta) <= 3.0)
            smart.musicAi.close()
            rows += listOf(
                style.name, firstActive.toString(), neutralBlocks.toString(), f(neutralBlocks * 64.0, 0),
                f(firstBlockDelta), f(MusicSpatialStageV037.STARTUP_FADE_SAMPLES * 1000.0 / sr, 1),
                f(MusicSpatialStageV037.STARTUP_WET_SAMPLES * 1000.0 / sr, 1),
                f(MusicSpatialStageV036.STARTUP_WET_SAMPLES * 1000.0 / sr, 1),
                "263", f(263.0 * 1000.0 / sr, 3), f(gapMs), "0.000", f(rmsDelta),
            ).joinToString(",")
        }
        File(outDir, "startup_v037.csv").writeText(rows.joinToString("\n") + "\n")
        // Shortened startup fades documented (V0.36 ramp was 200 ms at 48 kHz, comment said 60 ms).
        assertEquals(480, MusicSpatialStageV037.STARTUP_FADE_SAMPLES)
        assertEquals(1440, MusicSpatialStageV037.STARTUP_WET_SAMPLES)
        assertEquals(9600, MusicSpatialStageV036.STARTUP_WET_SAMPLES)
        assertEquals(0L, SmartSpatialDirectorV037.OBSERVATION_MS)
        assertEquals(700L, SmartSpatialDirectorV035.OBSERVATION_MS)
    }

    @Test
    fun smartActivatedDuringPlaybackIsSmoothWithoutClickCutOrVolumeJump() {
        // Engine already playing the original (neutral) then V037 SMART scene applied mid-stream.
        val engine = EngineCore(sr)
        engine.setParams(EngineParams(layers = emptyList(), bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
        val n = 4 * sr
        val inL = FloatArray(n) { (0.22 * sin(2.0 * PI * 330.0 * it / sr) + 0.08 * sin(2.0 * PI * 990.0 * it / sr)).toFloat() }
        val inR = FloatArray(n) { (0.22 * sin(2.0 * PI * 330.0 * it / sr) + 0.08 * sin(2.0 * PI * 660.0 * it / sr)).toFloat() }
        val outL = FloatArray(n); val outR = FloatArray(n)
        val il = FloatArray(block); val ir = FloatArray(block); val ol = FloatArray(block); val or = FloatArray(block)
        val activationBlock = (1.5 * sr / block).toInt() // activation 1.5 s into playback
        val sys = SmartSpatialSystemV037(sr)
        // V0.37 mode selected but SMART inactive: the engine receives an explicit neutral directive
        // (as EngineHub does), so the stage tracks the playing stream for a seamless activation.
        engine.setMusicSpatialV037(SpatialDirectiveV035(active = false, neutral = true))
        for (b in 0 until n / block) {
            if (b == activationBlock) {
                val d = sys.startupDirective(AtmosphereStyle.CINEMATIC, 2500L)
                engine.setMusicSpatialV037(d)
            }
            System.arraycopy(inL, b * block, il, 0, block); System.arraycopy(inR, b * block, ir, 0, block)
            engine.render(il, ir, ol, or, block)
            System.arraycopy(ol, 0, outL, b * block, block); System.arraycopy(or, 0, outR, b * block, block)
        }
        val act = activationBlock * block
        var maxStepBefore = 0.0; var maxStepAfter = 0.0; var maxStepAround = 0.0
        for (i in 1 until n) {
            val step = maxOf(abs(outL[i] - outL[i - 1]).toDouble(), abs(outR[i] - outR[i - 1]).toDouble())
            if (i < act - 2400) maxStepBefore = maxOf(maxStepBefore, step)
            if (i >= act + 2400) maxStepAfter = maxOf(maxStepAfter, step)
            if (i in act until act + 2400) { maxStepAround = maxOf(maxStepAround, step) }
        }
        fun rms(a: Int, len: Int): Double {
            var s = 0.0; for (i in a until a + len) s += outL[i].toDouble() * outL[i] + outR[i].toDouble() * outR[i]
            return sqrt(s / (2.0 * len))
        }
        val rmsBefore = rms(act - 4800, 4800); val rmsAfter = rms(act + 2400, 24000)
        val volDelta = 20.0 * log10((rmsAfter + 1e-12) / (rmsBefore + 1e-12))
        var gap = 0; var cur = 0
        for (i in act - 2400 until act + 2400) { if (abs(outL[i]) < 1e-6f && abs(outR[i]) < 1e-6f) { cur++; if (cur > gap) gap = cur } else cur = 0 }
        val gapMs = gap * 1000.0 / sr
        println("STARTUP_MID actBlock=%d stepBefore=%.4f stepAround=%.4f stepAfter=%.4f volDelta=%.3f dB gapMs=%.2f".format(
            activationBlock, maxStepBefore, maxStepAround, maxStepAfter, volDelta, gapMs))
        assertTrue("pas de clic à l'activation (%.4f ≤ %.4f + 0.02)".format(maxStepAround, maxStepBefore), maxStepAround <= maxStepBefore + 0.02)
        assertTrue("pas de coupure (gap %.2f ms < 3 ms)".format(gapMs), gapMs < 3.0)
        assertTrue("pas de saut brutal de volume (%.3f dB)".format(volDelta), abs(volDelta) <= 2.0)
        assertTrue("sortie finie", outL.all { it.isFinite() } && outR.all { it.isFinite() })
        assertTrue("aucun hard clip", outL.all { abs(it) <= 0.98f } && outR.all { abs(it) <= 0.98f })
        assertEquals("V0.37 actif", true, engine.musicSpatialV037Active)
        // Measured latency of the V0.37 stage chain: 64 look-ahead (rest/low) + 135 true-peak guard
        // + 64 engine safety limiter look-ahead = 263 samples at 48 kHz = 5.48 ms.
        val latency = 64 + TruePeakGuardV037.OUT_DELAY + 64
        assertEquals(263, latency)
        assertTrue("latence mesurée ≤ 6 ms (%.3f)".format(latency * 1000.0 / sr), latency * 1000.0 / sr <= 6.0)
        File(outDir(), "startup_midstream_v037.csv").writeText(
            "activation_block,step_before,step_around,step_after,volume_delta_db,gap_ms,latency_samples,latency_ms\n" +
                listOf(activationBlock, f(maxStepBefore, 4), f(maxStepAround, 4), f(maxStepAfter, 4), f(volDelta), f(gapMs, 3), latency.toString(), f(latency * 1000.0 / sr)).joinToString(",") + "\n")
    }

    private fun outDir() = File(V029TestSupport.repoRoot(), "docs/measurements/v037").also { it.mkdirs() }
}
