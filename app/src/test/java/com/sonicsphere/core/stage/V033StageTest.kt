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
 * v0.33 — stage-level contract tests for MusicSpatialStageV033: delayed transparency (64-sample
 * look-ahead), look-ahead rest limiter (transparent on steady tones, smooth on transient peaks),
 * transient-selective bass tamer, adaptive stereo balance unit (progressive, bounded,
 * power-neutral, reversible), static voice protection (midWetScale = 1, voice/high wet trim never
 * reduced), extreme-signal robustness and clean reset. Synthetic signals only; no listening claim.
 */
class V033StageTest {
    private val sr = 48000
    private val block = 256

    private fun base(
        style: AtmosphereStyle = AtmosphereStyle.CINEMATIC,
        orbit: Float = 0.82f, wide: Float = 0.50f, airMix: Float = 0.25f,
        az: Float = 0f, azH: Float = 0f, azA: Float = 0f, dist: Float = 0.60f, elev: Float = 0.16f,
        width: Float = 0.90f, air: Float = 0.72f, refl: Float = 0.72f, rev: Float = -60f, side: Float = 6.0f,
    ) = SpatialDirectiveV033(
        style = style, active = true, orbitMix = orbit, wideMix = wide, airMix = airMix,
        azimuth = az, azimuthHigh = azH, azimuthAir = azA, distance = dist, elevation = elev,
        width = width, air = air, reflections = refl, reverbDb = rev, bassTrimDb = 0f, sideBoostDb = side, protectVoice = true,
    )

    private fun dryOnly(az: Float = 0f) = base(orbit = 0f, wide = 0f, airMix = 0f, width = 0.30f, air = 0f, refl = 0f, side = 0f, az = az)

    private class StageRun(val outL: FloatArray, val outR: FloatArray, val tel: List<StageTelemetryV033>)

    private fun runStage(l: FloatArray, r: FloatArray, stage: MusicSpatialStageV033 = MusicSpatialStageV033(sr), d: (Int) -> SpatialDirectiveV033?): StageRun {
        val n = min(l.size, r.size)
        val outL = l.copyOf(n); val outR = r.copyOf(n)
        val tels = ArrayList<StageTelemetryV033>()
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

    /** DFT tone power (sum of both channels, normalised so a full-scale sine in one channel = amp²/2). */
    private fun tonePower(l: FloatArray, r: FloatArray, start: Int, len: Int, f: Double): Double {
        var re = 0.0; var im = 0.0
        val w = 2.0 * PI * f / sr
        for (i in 0 until len) {
            val c = cos(w * i); val s = sin(w * i)
            val a = l[start + i].toDouble(); val b = r[start + i].toDouble()
            re += a * c + b * c; im += a * s + b * s
        }
        return 2.0 * (re * re + im * im) / (len.toDouble() * len)
    }

    private fun thdDb(l: FloatArray, r: FloatArray, start: Int, len: Int, f: Double): Double {
        val p1 = tonePower(l, r, start, len, f)
        var h = 0.0
        for (k in 2..10) h += tonePower(l, r, start, len, f * k)
        return 10.0 * log10(max(h / max(p1, 1e-30), 1e-20))
    }

    private fun activeBlocks(tel: StageTelemetryV033): Double = tel.restLimiterActivePct * tel.blocks / 100.0

    @Test
    fun inactiveDirectiveIsBitExactAndActivePathAdds64SampleLatency() {
        val n = 2 * sr
        val l = sine(n, 330.0, 0.4); val r = sine(n, 520.0, 0.3, 0.7)
        val off = runStage(l, r) { null }
        for (i in 0 until n) {
            assertEquals("inactive: L bit exact at $i", l[i], off.outL[i], 0f)
            assertEquals("inactive: R bit exact at $i", r[i], off.outR[i], 0f)
        }
        // DC step through the dry-only path: the first 64 output samples must still be zero
        // (exact look-ahead latency), then the LR4 sum converges to unity DC gain.
        val dc = FloatArray(n) { 0.1f }
        val dry = runStage(dc, dc) { dryOnly() }
        for (i in 0 until 64) assertEquals("look-ahead latency: out[$i] = 0", 0f, dry.outL[i], 0f)
        var late = 0.0
        for (i in sr until n) late = max(late, abs(dry.outL[i] - 0.1).toDouble())
        assertTrue("DC gain of the dry path ≈ 1 after settling (max err %.4f)".format(late), late < 5e-3)
        assertTrue("DC output balanced (max |L−R| %.2e)".format(
            (sr until n).maxOf { abs(dry.outL[it] - dry.outR[it]).toDouble() }), (sr until n).maxOf { abs(dry.outL[it] - dry.outR[it]).toDouble() } < 1e-4)
        // Dry-only 440 Hz sine: level, balance and voice band preserved, no added side, no distortion.
        val mono = sine(n, 440.0, 0.35)
        val sd = runStage(mono, mono) { dryOnly() }
        val gIn = V033TestSupport.bandStats(mono, mono, 300.0, 3400.0).rmsDb
        val gOut = V033TestSupport.bandStats(sd.outL, sd.outR, 300.0, 3400.0).rmsDb
        assertTrue("dry path voice-band gain %.2f dB within ±0.1".format(gOut - gIn), abs(gOut - gIn) <= 0.1)
        assertTrue("dry path THD %.1f dB ≤ -80 (linear)".format(thdDb(sd.outL, sd.outR, sr, sr, 440.0)), thdDb(sd.outL, sd.outR, sr, sr, 440.0) <= -80.0)
        val tl = sd.tel.last()
        assertTrue("dry mono: no added side (%.2f%% < 1%%)".format(tl.sidePct), tl.sidePct < 1f)
        assertEquals("midWetScale static 1", 1f, tl.midWetScale, 0f)
        assertEquals("dry steady tone: rest limiter idle after warm-up", activeBlocks(sd.tel[sd.tel.size / 2]), activeBlocks(tl), 0.0)
    }

    @Test
    fun restLimiterIsTransparentOnSteadyTonesAndSmoothOnPeaks() {
        // Steady 0.98 sine through the dry path: the crest gate must keep the rest limiter idle
        // after warm-up (keeping the ceiling is the engine limiter's job); THD must be tiny.
        val n = 5 * sr
        val hot = sine(n, 440.0, 0.98)
        val run = runStage(hot, hot) { dryOnly() }
        val tel2s = run.tel[2 * sr / block]; val last = run.tel.last()
        assertEquals("steady 0.98 tone: rest limiter idle between 2 s and 5 s (active %.2f%%)".format(last.restLimiterActivePct),
            activeBlocks(tel2s), activeBlocks(last), 0.0)
        val thd = thdDb(run.outL, run.outR, 2 * sr, 3 * sr, 440.0)
        assertTrue("steady 0.98 sine: THD %.1f dB < -70 (no limiter teeth on a steady tone)".format(thd), thd < -70.0)

        // Crest-gated transient processing: quiet bed + large clicks → limiter engages, smooth
        // gain envelope (no sample-level sawtooth), output bounded below the unprocessed impulse.
        // Soft peaks (≤ ~0.95) are shaped by the slow rest trim; the look-ahead limiter only has
        // to catch peaks that outrun it (here 1.4 FS clicks on a quiet bed).
        val bed = sine(n, 220.0, 0.06)
        val clicks = bed.copyOf()
        for (k in 1..7) { val at = (k * 0.5 * sr).toInt(); for (j in 0 until 24) clicks[at + j] = (1.40 * sin(2.0 * PI * 950.0 * j / sr)).toFloat() }
        val tr = runStage(clicks, clicks) { dryOnly() }
        val tl = tr.tel.last()
        assertTrue("transient clicks: rest limiter active (%.1f%% > 0)".format(tl.restLimiterActivePct), tl.restLimiterActivePct > 0f)
        assertTrue("transient clicks: reduction bounded ≥ -6 dB (%.2f)".format(tl.restLimiterMaxReductionDb), tl.restLimiterMaxReductionDb >= -6f)
        assertTrue("transient clicks: mean reduction gentle (%.3f dB > -0.6)".format(tl.restLimiterMeanDb), tl.restLimiterMeanDb > -0.6f)
        assertTrue("transient clicks: crest gate skipped most blocks (%.1f%% > 50%%)".format(tl.restLimiterGatedPct), tl.restLimiterGatedPct > 50f)
        var peak = 0.0
        for (i in sr / 2 until n) peak = max(peak, max(abs(tr.outL[i]).toDouble(), abs(tr.outR[i]).toDouble()))
        assertTrue("transient clicks: output peak %.3f ≤ 1.02 (smooth look-ahead ceiling)".format(peak), peak <= 1.02)
        // The limiter releases after the last click (3.5 s): no new active block after 4.8 s.
        val t48 = tr.tel[(4.8 * sr / block).toInt()]; val tEnd = tr.tel.last()
        assertTrue("rest limiter releases after transients (Δactive blocks %.0f ≤ 1)".format(activeBlocks(tEnd) - activeBlocks(t48)),
            activeBlocks(tEnd) - activeBlocks(t48) <= 1.0)
    }

    @Test
    fun bassTamerIsTransientSelectiveNotAStaticCut() {
        val n = 5 * sr
        // 1. Steady 100 Hz bass at 0.70: never a transient → no bass gain reduction, level intact.
        val steady = sine(n, 100.0, 0.70)
        val runS = runStage(steady, steady) { dryOnly() }
        val tls = runS.tel.last()
        assertEquals("steady bass: bass tamer never engages", 0L, tls.bassGuardActiveBlocks)
        assertEquals("steady bass: bass trim 0 dB", 0f, tls.appliedBassDb, 1e-6f)
        val inB = V033TestSupport.bandStats(steady, steady, 60.0, 180.0).rmsDb
        val outB = V033TestSupport.bandStats(runS.outL, runS.outR, 60.0, 180.0).rmsDb
        assertTrue("steady bass 100 Hz: band gain %.3f dB within ±0.1".format(outB - inB), abs(outB - inB) <= 0.1)
        assertTrue("steady bass: THD %.1f dB ≤ -80".format(thdDb(runS.outL, runS.outR, sr, 2 * sr, 100.0)), thdDb(runS.outL, runS.outR, sr, 2 * sr, 100.0) <= -80.0)
        // 2. Hot 80 Hz burst (0.98) after silence: crest ratio > 2.4 → selective tamer engages, bounded.
        val burst = FloatArray(n) { i ->
            val t = i.toDouble() / sr
            val on = if (t in 2.0..2.4) 1.0 else 0.0
            (0.98 * on * sin(2.0 * PI * 80.0 * t)).toFloat()
        }
        val runB = runStage(burst, burst) { dryOnly() }
        val tlb = runB.tel.last()
        assertTrue("bass burst: tamer engaged (blocks ${tlb.bassGuardActiveBlocks})", tlb.bassGuardActiveBlocks > 0L)
        assertTrue("bass burst: reduction bounded in [-1.6 dB, 0] (%.2f dB)".format(tlb.bassGuardMaxReductionDb),
            tlb.bassGuardMaxReductionDb in -1.6f..0f)
        var peakB = 0.0
        for (i in (2 * sr) until (2.4 * sr).toInt() + 2048) peakB = max(peakB, abs(runB.outL[i]).toDouble())
        assertTrue("bass burst: first transient edge preserved (peak %.3f ≤ 1.0)".format(peakB), peakB <= 1.0)
        // The tamer is crest-gated: it holds the first ~100–150 ms of the burst down, then lets
        // the sustained bass back through (no static cut of steady bass).
        var peakEarly = 0.0
        for (i in (2.02 * sr).toInt() until (2.10 * sr).toInt()) peakEarly = max(peakEarly, abs(runB.outL[i]).toDouble())
        var peakLate = 0.0
        for (i in (2.30 * sr).toInt() until (2.40 * sr).toInt()) peakLate = max(peakLate, abs(runB.outL[i]).toDouble())
        assertTrue("bass burst: early transient tamed (peak %.3f ≤ 0.925)".format(peakEarly), peakEarly <= 0.925)
        assertTrue("bass burst: sustained bass released, not statically cut (late peak %.3f ≥ 0.95)".format(peakLate), peakLate in 0.95..1.0)
        assertEquals("bass directive stays 0 dB", 0f, tlb.appliedBassDb, 1e-6f)
        // The 80 Hz burst has no sub-band (20–60 Hz) content: band-selective, nothing added there.
        val subIn = V033TestSupport.bandStats(burst, burst, 20.0, 60.0).rmsDb
        val subOut = V033TestSupport.bandStats(runB.outL, runB.outR, 20.0, 60.0).rmsDb
        assertTrue("bass tamer is low-band only: sub delta %.3f dB".format(subOut - subIn), abs(subOut - subIn) <= 0.2)
        // Steady bass after the burst is not ducked further (no static cut): 3.5–4.8 s burst again at 0.6
        val steadyLate = sine(n, 100.0, 0.6)
        val runL = runStage(steadyLate, steadyLate) { dryOnly() }
        assertEquals("late steady bass: tamer idle", 0L, runL.tel.last().bassGuardActiveBlocks)
    }

    @Test
    fun adaptiveBalanceGuardIsProgressiveBoundedPowerNeutralAndReversible() {
        val g = StereoBalanceV033(sr)
        val n = block
        val blocksPerSecond = sr / n
        var prevCorr = g.correctionDb
        // 1. Right-heavy wet for 6 s (L² = 0.5, R² = 1.0 → balance −3.01 dB, above the ±2 dB bound).
        for (k in 0 until 6 * blocksPerSecond) {
            g.update(n, 0.5, 1.0, quiet = false, wetPresent = true)
            val step = abs(g.correctionDb - prevCorr); prevCorr = g.correctionDb
            assertTrue("slew ≤ 0.80 dB/s (step %.4f)".format(step), step <= 0.80 * n / sr + 1e-4)
            assertTrue("correction bounded ±2 dB (%.3f)".format(g.correctionDb), abs(g.correctionDb) <= 2.0f + 1e-4f)
            val prod = g.gainL() * g.gainR()
            assertTrue("power-neutral pair gainL×gainR = %.6f ≈ 1".format(prod), abs(prod - 1f) < 1e-4f)
            assertTrue("right-heavy wet: L raised, R lowered (%f/%f)".format(g.gainL(), g.gainR()), g.gainL() > 1f && g.gainR() < 1f)
        }
        assertTrue("bias estimated near −3 dB (%.2f)".format(g.wetBalanceDb), g.wetBalanceDb in -3.4f..-2.6f)
        assertTrue("correction reached its +2 dB bound (%.3f)".format(g.correctionDb), g.correctionDb in 1.8f..2.0f)
        assertTrue("active blocks recorded", g.activePct() > 90f)
        // 2. Balanced wet: estimate and correction relax towards 0 (reversible).
        for (k in 0 until 14 * blocksPerSecond) g.update(n, 1.0, 1.0, quiet = true, wetPresent = true)
        assertTrue("reversible: estimate back near 0 (%.3f)".format(g.wetBalanceDb), abs(g.wetBalanceDb) < 0.25f)
        assertTrue("reversible: correction back near 0 (%.3f)".format(g.correctionDb), abs(g.correctionDb) < 0.35f)
        assertTrue("quiet blocks counted (%.1f%%)".format(g.quietPct()), g.quietPct() > 5f)
        // 3. No wet: correction relaxes to 0.
        for (k in 0 until 8 * blocksPerSecond) g.update(n, 0.0, 0.0, quiet = true, wetPresent = false)
        assertTrue("silent wet: correction relaxes to 0 (%.4f)".format(g.correctionDb), abs(g.correctionDb) < 0.02f)
        // 4. Left-heavy wet gives the opposite sign (symmetric).
        for (k in 0 until 6 * blocksPerSecond) g.update(n, 1.0, 0.5, quiet = false, wetPresent = true)
        assertTrue("left-heavy wet → negative correction (%.2f)".format(g.correctionDb), g.correctionDb in -2.0f..-1.8f)
        g.reset()
        assertEquals("reset clears estimate", 0f, g.wetBalanceDb, 1e-6f)
        assertEquals("reset clears correction", 0f, g.correctionDb, 1e-6f)
    }

    @Test
    fun voiceProtectionIsStaticAndTelemetryStaysInDocumentedBounds() {
        val (l0, r0) = V033TestSupport.material("voice_only")
        val n = minOf(l0.size, r0.size, 8 * sr)
        val l = l0.copyOf(n); val r = r0.copyOf(n)
        // Moving directive (symmetric sweep 0.3 Hz) with full wet mix.
        val run = runStage(l, r) { blk ->
            val t = blk * block.toDouble() / sr
            val az = (0.8 * sin(2.0 * PI * 0.3 * t)).toFloat()
            base(az = az, azH = -0.7f * az, azA = 0.6f * az)
        }
        var corrMax = 0.0; var dryMin = 1.0; var dryMax = 0.0; var voiceTrimMin = 1f; var highTrimMin = 1f; var texTrimMin = 1f; var active = 0
        for (tl in run.tel) {
            if (tl.blocks < 20) continue
            active++
            corrMax = max(corrMax, abs(tl.balanceCorrectionDb).toDouble())
            dryMin = min(dryMin, tl.appliedDryGain.toDouble()); dryMax = max(dryMax, tl.appliedDryGain.toDouble())
            voiceTrimMin = min(voiceTrimMin, tl.appliedVoiceWetTrim); highTrimMin = min(highTrimMin, tl.appliedHighWetTrim); texTrimMin = min(texTrimMin, tl.appliedTextureWetTrim)
            assertEquals("static midWetScale = 1", 1f, tl.midWetScale, 0f)
            assertTrue("dry gain finite in [0.83, 1] (%.3f)".format(tl.appliedDryGain), tl.appliedDryGain in 0.83f..1.0001f)
            assertTrue("telemetry finite", listOf(tl.wetBalanceDb, tl.balanceCorrectionDb, tl.engineBiasDb, tl.restLimiterMeanDb).all { it.isFinite() })
        }
        assertTrue("active blocks checked ($active)", active > 100)
        assertTrue("balance correction never exceeds ±2 dB (%.3f)".format(corrMax), corrMax <= 2.0 + 1e-3)
        assertTrue("dry core floor respected (min %.3f ≥ 0.836)".format(dryMin), dryMin >= 0.836 - 1e-3)
        assertTrue("dry core never above 1 (max %.3f)".format(dryMax), dryMax <= 1.0001)
        assertTrue("voice wet trim never reduced (min %.3f)".format(voiceTrimMin), voiceTrimMin >= 0.9999f)
        assertTrue("high wet trim never reduced (min %.3f)".format(highTrimMin), highTrimMin >= 0.9999f)
        assertTrue("texture trim stays ≥ 0.55 floor (min %.3f)".format(texTrimMin), texTrimMin >= 0.55f - 1e-4f)
        var peak = 0.0
        for (i in 0 until n) peak = max(peak, max(abs(run.outL[i]).toDouble(), abs(run.outR[i]).toDouble()))
        assertTrue("moving render finite & bounded peak (%.3f ≤ 1.15)".format(peak), peak.isFinite() && peak <= 1.15)
        assertEquals("no hard clip in stage output", 0, V029TestSupport.hardClipCount(run.outL, run.outR))
    }

    @Test
    fun stageStaysFiniteBoundedAndResetsCleanlyAfterPauseSeek() {
        val n = 3 * sr
        // Extreme programme: alternating near-full-scale square, impulses, DC, silence, clipped noise.
        val l = FloatArray(n); val r = FloatArray(n)
        val rng = java.util.Random(33)
        for (i in 0 until n) {
            val t = i.toDouble() / sr
            val seg = (i / (sr / 2)) % 4
            val v = when (seg) {
                0 -> if (sin(2.0 * PI * 97.0 * t) >= 0) 1.35 else -1.35
                1 -> if (i % 4800 < 12) 2.2 else 0.02 * sin(2.0 * PI * 220.0 * t)
                2 -> 0.6 + 0.1 * sin(2.0 * PI * 60.0 * t)
                else -> rng.nextGaussian().coerceIn(-1.6, 1.6)
            }
            l[i] = v.toFloat(); r[i] = (v * 0.9 + 0.05 * rng.nextGaussian()).toFloat()
        }
        val stage = MusicSpatialStageV033(sr)
        val run = runStage(l, r, stage) { blk -> base(az = 0.6f * sin(blk * 0.11).toFloat(), azH = 0.5f * sin(blk * 0.17).toFloat(), azA = -0.4f * sin(blk * 0.13).toFloat(), rev = -24f, side = 9f) }
        var peak = 0.0; var finite = true
        for (i in 0 until n) {
            val a = run.outL[i].toDouble(); val b = run.outR[i].toDouble()
            if (!a.isFinite() || !b.isFinite()) { finite = false; break }
            peak = max(peak, max(abs(a), abs(b)))
        }
        assertTrue("extreme programme: output finite", finite)
        assertTrue("extreme programme: bounded peak (%.3f < 4)".format(peak), peak < 4.0)
        for (tl in run.tel.drop(10)) {
            assertTrue("telemetry bounded: blocks %d, wetbal %.2f, corr %.2f".format(tl.blocks, tl.wetBalanceDb, tl.balanceCorrectionDb),
                tl.appliedDryGain in 0.83f..1.0001f && abs(tl.balanceCorrectionDb) <= 2.0f + 1e-3f && tl.wetBalanceDb.isFinite())
            assertTrue("bass guard gain bounded [0.84, 1] (%.3f)".format(tl.bassGuardGainDb), tl.bassGuardGainDb in 0.84f - 1e-3f..1.0001f)
            assertTrue("rest limiter share in [0, 100] (%.1f)".format(tl.restLimiterActivePct), tl.restLimiterActivePct in 0f..100f)
        }
        // Reset after a pause/seek: a fresh stage and the reset stage must render the same blocks identically.
        val probeL = sine(block * 40, 300.0, 0.4); val probeR = sine(block * 40, 450.0, 0.3)
        stage.reset()
        val afterReset = runStage(probeL, probeR, stage) { base(az = 0.3f) }
        val fresh = runStage(probeL, probeR, MusicSpatialStageV033(sr)) { base(az = 0.3f) }
        var diff = 0.0
        for (i in probeL.indices) diff = max(diff, abs(afterReset.outL[i] - fresh.outL[i]).toDouble())
        assertTrue("reset restores the initial state (max diff %.2e)".format(diff), diff < 1e-6)
        // Null directive after the extreme programme → immediate bit-exact passthrough.
        val bl = FloatArray(block) { 0.25f }; val br = FloatArray(block) { -0.25f }
        val l0 = bl.copyOf(); val r0 = br.copyOf()
        stage.process(bl, br, block, null)
        for (i in 0 until block) { assertEquals("passthrough after reset L $i", l0[i], bl[i], 0f); assertEquals("passthrough after reset R $i", r0[i], br[i], 0f) }
    }
}
