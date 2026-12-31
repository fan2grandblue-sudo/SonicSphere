package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * v0.34 — stage-level contract tests for MusicSpatialStageV034 and StereoBalanceV034:
 *  - inactive/null directive = bit-exact passthrough; active dry path = exact 64-sample look-ahead;
 *  - final adaptive balance servo: progressive (slew ≤ 0.60 dB/s), bounded (±2.4 dB), per band
 *    (< 1.4 kHz / > 1.4 kHz), power-neutral, only while the pan is quiet, reversible, reset clean;
 *  - wet balance unit and stage telemetry bounds, voice-motion guard, extreme-signal robustness.
 * Synthetic signals only; no listening claim.
 */
class V034StageTest {
    private val sr = 48000
    private val block = 256

    private fun base(
        style: AtmosphereStyle = AtmosphereStyle.CINEMATIC,
        orbit: Float = 0.82f, wide: Float = 0.50f, airMix: Float = 0.25f,
        az: Float = 0f, azH: Float = 0f, azA: Float = 0f, dist: Float = 0.60f, elev: Float = 0.16f,
        width: Float = 0.90f, air: Float = 0.72f, refl: Float = 0.72f, rev: Float = -60f, side: Float = 6.0f,
    ) = SpatialDirectiveV034(
        style = style, active = true, orbitMix = orbit, wideMix = wide, airMix = airMix,
        azimuth = az, azimuthHigh = azH, azimuthAir = azA, distance = dist, elevation = elev,
        width = width, air = air, reflections = refl, reverbDb = rev, bassTrimDb = 0f, sideBoostDb = side, protectVoice = true,
    )

    private fun dryOnly(az: Float = 0f) = base(orbit = 0f, wide = 0f, airMix = 0f, width = 0.30f, air = 0f, refl = 0f, side = 0f, az = az)

    private class StageRun(val outL: FloatArray, val outR: FloatArray, val tel: List<StageTelemetryV034>)

    private fun runStage(l: FloatArray, r: FloatArray, stage: MusicSpatialStageV034 = MusicSpatialStageV034(sr), d: (Int) -> SpatialDirectiveV034?): StageRun {
        val n = min(l.size, r.size)
        val outL = l.copyOf(n); val outR = r.copyOf(n)
        val tels = ArrayList<StageTelemetryV034>()
        val bl = FloatArray(block); val br = FloatArray(block)
        var pos = 0
        while (pos + block <= n) {
            System.arraycopy(l, pos, bl, 0, block); System.arraycopy(r, pos, br, 0, block)
            stage.process(bl, br, block, d(pos / block))
            System.arraycopy(bl, 0, outL, pos, block); System.arraycopy(br, 0, outR, pos, block)
            tels.add(stage.telemetry())
            pos += block
        }
        return StageRun(outL, outR, tels)
    }

    private fun sine(n: Int, f: Double, amp: Double, phase: Double = 0.0) = FloatArray(n) { (amp * sin(2.0 * PI * f * it / sr + phase)).toFloat() }

    @Test
    fun inactiveIsBitExactAndActiveDryPathKeeps64SampleLatency() {
        val n = 2 * sr
        val l = sine(n, 330.0, 0.4); val r = sine(n, 520.0, 0.3, 0.7)
        val off = runStage(l, r) { null }
        for (i in 0 until n) {
            assertEquals("inactive: L bit exact at $i", l[i], off.outL[i], 0f)
            assertEquals("inactive: R bit exact at $i", r[i], off.outR[i], 0f)
        }
        val dc = FloatArray(n) { 0.1f }
        val dry = runStage(dc, dc) { dryOnly() }
        for (i in 0 until 64) assertEquals("look-ahead latency: out[$i] = 0", 0f, dry.outL[i], 0f)
        var late = 0.0
        for (i in sr until n) late = max(late, abs(dry.outL[i] - 0.1).toDouble())
        assertTrue("DC gain of the dry path ≈ 1 after settling (max err %.4f)".format(late), late < 5e-3)
        val mono = sine(n, 440.0, 0.35)
        val sd = runStage(mono, mono) { dryOnly() }
        val gIn = V034TestSupport.bandStats(mono, mono, 300.0, 3400.0).rmsDb
        val gOut = V034TestSupport.bandStats(sd.outL, sd.outR, 300.0, 3400.0).rmsDb
        assertTrue("dry path voice-band gain %.2f dB within ±0.1".format(gOut - gIn), abs(gOut - gIn) <= 0.1)
        val tl = sd.tel.last()
        assertTrue("dry mono: no added side (%.2f%% < 1%% and < input+0.5)".format(tl.base.sidePct), tl.base.sidePct < 1f + 0.5f)
        assertTrue("v0.34 telemetry finite", listOf(tl.finalBalanceDb, tl.inputBalanceDb, tl.biasLowDb, tl.biasHighDb, tl.corrLowDb, tl.corrHighDb).all { it.isFinite() })
    }

    @Test
    fun finalBalanceServoIsPerBandBoundedProgressiveQuietGatedAndReversible() {
        val b = StereoBalanceV034(sr)
        val n = block
        val blkPerS = sr / n
        // Engine-induced imbalance: low band gets an artificial +3.98 dB left bias (out low L=2.5, R=1.0
        // for a balanced input), high band stays balanced; overall output balanced.
        var prevLow = b.corrLowDb
        for (k in 0 until 8 * blkPerS) {
            b.updateFinal(n, quiet = true, programme = true, inLowL2 = 1.0, inLowR2 = 1.0, inHighL2 = 1.0, inHighR2 = 1.0,
                outLowL2 = 2.5, outLowR2 = 1.0, outHighL2 = 1.0, outHighR2 = 1.0, outL2 = 3.5, outR2 = 2.0)
            val step = abs(b.corrLowDb - prevLow); prevLow = b.corrLowDb
            assertTrue("slew ≤ 0.60 dB/s (step %.5f)".format(step), step <= 0.60 * n / sr + 1e-4)
            assertTrue("correction bounded ±2.4 dB (%.3f)".format(b.corrLowDb), abs(b.corrLowDb) <= StereoBalanceV034.FINAL_MAX_DB + 1e-4f)
            val prod = b.finalLowGainL() * b.finalLowGainR()
            assertTrue("power-neutral pair gainL×gainR = %.6f ≈ 1".format(prod), abs(prod - 1f) < 1e-4f)
        }
        assertTrue("left-heavy engine bias: correction lowers L / raises R (%.3f)".format(b.corrLowDb), b.corrLowDb < -0.1f)
        assertTrue("bias estimated near +3.98 dB (%.2f)".format(b.biasLowDb), b.biasLowDb in 3.7f..4.1f)
        assertTrue("correction reached its −2.4 dB bound (%.3f)".format(b.corrLowDb), b.corrLowDb in -2.42f..-2.30f)
        assertTrue("high band untouched (bias %.3f, corr %.3f)".format(b.biasHighDb, b.corrHighDb), abs(b.biasHighDb) < 0.01f && abs(b.corrHighDb) < 0.01f)
        assertTrue("correction activity recorded (%.1f%% > 90%%)".format(b.finalActivePct()), b.finalActivePct() > 90f)
        // Non-quiet pan (director is moving): bias is NOT updated — deliberate movement is not cancelled.
        val biasBefore = b.biasLowDb; val corrBefore = b.corrLowDb
        for (k in 0 until 2 * blkPerS) {
            b.updateFinal(n, quiet = false, programme = true, inLowL2 = 1.0, inLowR2 = 1.0, inHighL2 = 1.0, inHighR2 = 1.0,
                outLowL2 = 2.5, outLowR2 = 1.0, outHighL2 = 1.0, outHighR2 = 1.0, outL2 = 3.5, outR2 = 2.0)
        }
        assertEquals("bias frozen while pan is not quiet", biasBefore, b.biasLowDb, 1e-5f)
        assertTrue("correction held while pan is not quiet (drift %.2e)".format(abs(b.corrLowDb - corrBefore)), abs(b.corrLowDb - corrBefore) < 1e-3f)
        // Back to quiet and balanced: bias and correction relax towards 0 (reversible).
        for (k in 0 until 16 * blkPerS) {
            b.updateFinal(n, quiet = true, programme = true, inLowL2 = 1.0, inLowR2 = 1.0, inHighL2 = 1.0, inHighR2 = 1.0,
                outLowL2 = 1.0, outLowR2 = 1.0, outHighL2 = 1.0, outHighR2 = 1.0, outL2 = 2.0, outR2 = 2.0)
        }
        assertTrue("reversible: bias back near 0 (%.3f)".format(b.biasLowDb), abs(b.biasLowDb) < 0.2f)
        assertTrue("reversible: correction back near 0 (%.3f)".format(b.corrLowDb), abs(b.corrLowDb) < 0.25f)
        // Silence (no programme): correction relaxes to 0.
        for (k in 0 until 3 * blkPerS) b.updateFinal(n, quiet = true, programme = false, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0)
        assertTrue("silence relaxes correction", abs(b.corrLowDb) < 0.15f)
        // Symmetric sign check on the high band: right-heavy high band → positive correction.
        for (k in 0 until 8 * blkPerS) {
            b.updateFinal(n, quiet = true, programme = true, inLowL2 = 1.0, inLowR2 = 1.0, inHighL2 = 1.0, inHighR2 = 1.0,
                outLowL2 = 1.0, outLowR2 = 1.0, outHighL2 = 0.5, outHighR2 = 1.0, outL2 = 1.5, outR2 = 2.0)
        }
        assertTrue("high band bias estimated near −3 dB (%.2f)".format(b.biasHighDb), b.biasHighDb in -3.3f..-2.7f)
        assertTrue("high band correction positive (%.2f)".format(b.corrHighDb), b.corrHighDb in 2.3f..2.4f)
        assertTrue("low band stayed neutral (%.3f)".format(b.corrLowDb), abs(b.corrLowDb) < 0.1f)
        b.reset()
        assertEquals("reset clears low correction", 0f, b.corrLowDb, 0f)
        assertEquals("reset clears high correction", 0f, b.corrHighDb, 0f)
        assertEquals("reset clears low bias", 0f, b.biasLowDb, 0f)
        assertEquals("reset clears high bias", 0f, b.biasHighDb, 0f)
    }

    @Test
    fun wetBalanceUnitStaysProgressiveBoundedPowerNeutralAndReversible() {
        val g = StereoBalanceV034(sr)
        val n = block
        val blkPerS = sr / n
        var prevCorr = g.correctionDb()
        for (k in 0 until 6 * blkPerS) {
            g.update(n, 0.5, 1.0, quiet = false, wetPresent = true)
            val step = abs(g.correctionDb() - prevCorr); prevCorr = g.correctionDb()
            assertTrue("wet slew ≤ 0.80 dB/s (step %.4f)".format(step), step <= 0.80 * n / sr + 1e-4)
            assertTrue("wet correction bounded ±2 dB (%.3f)".format(g.correctionDb()), abs(g.correctionDb()) <= 2.0f + 1e-4f)
            assertTrue("wet power-neutral", abs(g.gainL() * g.gainR() - 1f) < 1e-4f)
        }
        assertTrue("wet bias estimated near −3 dB (%.2f)".format(g.wetBalanceDb), g.wetBalanceDb in -3.4f..-2.6f)
        assertTrue("wet correction near +2 dB (%.3f)".format(g.correctionDb()), g.correctionDb() in 1.8f..2.0f)
        for (k in 0 until 14 * blkPerS) g.update(n, 1.0, 1.0, quiet = true, wetPresent = true)
        assertTrue("wet reversible (corr %.3f)".format(g.correctionDb()), abs(g.correctionDb()) < 0.35f)
        g.reset()
        assertEquals("wet reset", 0f, g.correctionDb(), 1e-6f)
    }

    @Test
    fun stageStaysBoundedAndResetsCleanlyOnVoiceOnly() {
        val (l0, r0) = V034TestSupport.material("voice_only")
        val n = minOf(l0.size, r0.size, 8 * sr)
        val l = l0.copyOf(n); val r = r0.copyOf(n)
        val stage = MusicSpatialStageV034(sr)
        val run = runStage(l, r, stage) { blk ->
            val t = blk * block.toDouble() / sr
            val az = (0.8 * sin(2.0 * PI * 0.3 * t)).toFloat()
            base(az = az, azH = -0.7f * az, azA = 0.6f * az)
        }
        var corrLowMax = 0.0; var corrHighMax = 0.0; var vmsMin = 1.0; var active = 0
        for (tl in run.tel) {
            if (tl.base.blocks < 20) continue
            active++
            corrLowMax = max(corrLowMax, abs(tl.corrLowDb).toDouble()); corrHighMax = max(corrHighMax, abs(tl.corrHighDb).toDouble())
            vmsMin = min(vmsMin, tl.voiceMotionScale.toDouble())
            assertTrue("v0.34 telemetry finite", listOf(tl.finalBalanceDb, tl.inputBalanceDb, tl.biasLowDb, tl.biasHighDb, tl.corrLowDb, tl.corrHighDb).all { it.isFinite() })
            assertTrue("final band correction bounded ±2.4 (%.3f / %.3f)".format(tl.corrLowDb, tl.corrHighDb),
                abs(tl.corrLowDb) <= StereoBalanceV034.FINAL_MAX_DB + 1e-3f && abs(tl.corrHighDb) <= StereoBalanceV034.FINAL_MAX_DB + 1e-3f)
            assertTrue("voice-motion guard in [0.80, 1] (%.3f)".format(tl.voiceMotionScale), tl.voiceMotionScale in 0.80f..1.0001f)
            assertTrue("dry core in [0.83, 1] (%.3f)".format(tl.base.appliedDryGain), tl.base.appliedDryGain in 0.83f..1.0001f)
            assertTrue("wet voice trim untouched (%.3f)".format(tl.base.appliedVoiceWetTrim), tl.base.appliedVoiceWetTrim >= 0.9999f)
            assertTrue("wet high trim untouched (%.3f)".format(tl.base.appliedHighWetTrim), tl.base.appliedHighWetTrim >= 0.9999f)
        }
        assertTrue("active blocks checked ($active)", active > 100)
        assertTrue("final low correction stayed bounded (%.3f ≤ 2.4)".format(corrLowMax), corrLowMax <= StereoBalanceV034.FINAL_MAX_DB + 1e-3f)
        assertTrue("final high correction stayed bounded (%.3f ≤ 2.4)".format(corrHighMax), corrHighMax <= StereoBalanceV034.FINAL_MAX_DB + 1e-3f)
        assertTrue("voice-motion guard never below 0.80 (min %.3f)".format(vmsMin), vmsMin >= 0.80 - 1e-3)
        var peak = 0.0
        for (i in 0 until n) peak = max(peak, max(abs(run.outL[i]).toDouble(), abs(run.outR[i]).toDouble()))
        assertTrue("moving render finite & bounded peak (%.3f ≤ 1.15)".format(peak), peak.isFinite() && peak <= 1.15)
        assertEquals("no hard clip in stage output", 0, V029TestSupport.hardClipCount(run.outL, run.outR))
        // Reset restores the initial state bit-identically to a fresh stage.
        val probeL = sine(block * 40, 300.0, 0.4); val probeR = sine(block * 40, 450.0, 0.3)
        stage.reset()
        val afterReset = runStage(probeL, probeR, stage) { base(az = 0.3f) }
        val fresh = runStage(probeL, probeR, MusicSpatialStageV034(sr)) { base(az = 0.3f) }
        var diff = 0.0
        for (i in probeL.indices) diff = max(diff, abs(afterReset.outL[i] - fresh.outL[i]).toDouble())
        assertTrue("reset restores the initial state (max diff %.2e)".format(diff), diff < 1e-6)
        // Null directive after the extreme programme → immediate bit-exact passthrough.
        val bl = FloatArray(block) { 0.25f }; val br = FloatArray(block) { -0.25f }
        val l0p = bl.copyOf(); val r0p = br.copyOf()
        stage.process(bl, br, block, null)
        for (i in 0 until block) { assertEquals("passthrough after reset L $i", l0p[i], bl[i], 0f); assertEquals("passthrough after reset R $i", r0p[i], br[i], 0f) }
    }
}
