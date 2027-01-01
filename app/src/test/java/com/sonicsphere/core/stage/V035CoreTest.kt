package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.FileInputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * v0.35 — focused unit/integration tests: true-peak guard, automatic real-time fallback policy,
 * lookahead buffer fallback/re-arm, new gestures, and a real pre-analysis result loaded into the
 * V0.35 director (score + timeline → anticipation). JVM desktop only; no listening claim.
 */
class V035CoreTest {
    private val sr = 48000
    private val block = 256

    @Test
    fun truePeakGuardLimitsInterSamplePeaksAndPreservesLowLevelSignal() {
        val g = TruePeakGuardV035(sr)
        assertEquals(TruePeakGuardV035.EST_DELAY + TruePeakGuardV035.LOOKAHEAD, TruePeakGuardV035.OUT_DELAY)
        // fs/4 sine with 45° phase: sample peak = 0.707, true peak = 1.000 (inter-sample).
        val n = 4096
        val l = FloatArray(n) { sin(2.0 * PI * (sr / 4.0) * it / sr + PI / 4.0).toFloat() }
        val r = FloatArray(n) { -l[it] }
        val inTp = V033TestSupport.truePeak(l, r)
        assertTrue("signal de test : true peak entrée ≈ 1.0 ($inTp)", inTp > 0.97)
        var maxSample = 0f
        for (b in 0 until n / block) {
            val sl = l.copyOfRange(b * block, (b + 1) * block); val sr2 = r.copyOfRange(b * block, (b + 1) * block)
            maxSample = maxOf(maxSample, g.process(sl, sr2, block))
            System.arraycopy(sl, 0, l, b * block, block); System.arraycopy(sr2, 0, r, b * block, block)
        }
        val outTp = V033TestSupport.truePeak(l.copyOfRange(256, n), r.copyOfRange(256, n))
        assertTrue("true peak sortie %.4f ≤ 1.005".format(outTp), outTp <= 1.005)
        assertTrue("crête échantillon sortie %.4f ≤ 0.95".format(maxSample), maxSample <= 0.95f + 1e-4f)
        assertTrue("garde active (%.2f %%)".format(g.activePct()), g.activePct() > 1f)
        assertTrue("réduction max ≤ −0.2 dB (%.3f)".format(g.maxReductionDb()), g.maxReductionDb() <= -0.2f)
        // Low-level signal well below the ceiling: untouched, only the documented look-ahead delay.
        val g2 = TruePeakGuardV035(sr)
        val n2 = 1024
        val a = FloatArray(n2) { (0.25 * sin(2.0 * PI * 440.0 * it / sr)).toFloat() }
        val b2 = FloatArray(n2) { (0.20 * sin(2.0 * PI * 660.0 * it / sr)).toFloat() }
        val origA = a.copyOf(); val origB = b2.copyOf()
        for (bl in 0 until n2 / block) {
            val sl = a.copyOfRange(bl * block, (bl + 1) * block); val sr2 = b2.copyOfRange(bl * block, (bl + 1) * block)
            g2.process(sl, sr2, block)
            System.arraycopy(sl, 0, a, bl * block, block); System.arraycopy(sr2, 0, b2, bl * block, block)
        }
        assertEquals("garde inactive sous le seuil", 0f, g2.activePct(), 0f)
        for (i in 0 until TruePeakGuardV035.OUT_DELAY) { assertEquals(0f, a[i], 0f); assertEquals(0f, b2[i], 0f) }
        for (i in TruePeakGuardV035.OUT_DELAY until n2) {
            assertEquals("passthrough L i=$i", origA[i - TruePeakGuardV035.OUT_DELAY], a[i], 0f)
            assertEquals("passthrough R i=$i", origB[i - TruePeakGuardV035.OUT_DELAY], b2[i], 0f)
        }
    }

    private fun stats(pulled: Long, underruns: Long, eff: Int = 48000, state: String = "actif") = LookaheadStatsV035(
        configuredDelaySamples = 48000, effectiveDelaySamples = eff, configuredDelayMs = 1000, realLatencyMs = 1000f,
        futureBufferedSamples = 48000, futureBufferedMs = 1000f, state = state, pushedSamples = pulled, pulledSamples = pulled,
        underrunBlocks = underruns,
    )

    @Test
    fun automaticRealtimeFallbackAndRearmPolicy() {
        val p = LookaheadAutoFallbackV035(cooldownMs = 12_000L, underrunDelta = 2L, warmupMs = 2000L)
        assertEquals("source locale → aucune action", LookaheadAutoFallbackV035.Action.NONE, p.update(0, false, 1000, true, stats(200_000, 10), sr))
        // Warm-up not finished (pulled ≤ D + 2 s): instability ignored until the buffer has really run.
        assertEquals(LookaheadAutoFallbackV035.Action.NONE, p.update(0, true, 1000, true, stats(100_000, 10), sr))
        assertFalse(p.fallbackActive)
        // Warm and 1 underrun more: not enough (threshold > last + 2).
        assertEquals(LookaheadAutoFallbackV035.Action.NONE, p.update(1000, true, 1000, true, stats(200_000, 1), sr))
        assertEquals(LookaheadAutoFallbackV035.Action.NONE, p.update(1200, true, 1000, true, stats(200_000, 2), sr))
        // 3rd underrun (delta 2 above last counted 0? last was 1 → 3 > 1+2 is false; 4 > 3) → fallback.
        assertEquals(LookaheadAutoFallbackV035.Action.NONE, p.update(1300, true, 1000, true, stats(200_000, 3), sr))
        assertEquals("instabilité détectée → repli automatique", LookaheadAutoFallbackV035.Action.FALLBACK, p.update(1400, true, 1000, true, stats(200_000, 4), sr))
        assertTrue(p.fallbackActive)
        // Fallback holds during cooldown, no repeated action.
        assertEquals(LookaheadAutoFallbackV035.Action.NONE, p.update(5_000, true, 1000, true, stats(300_000, 4), sr))
        assertEquals(LookaheadAutoFallbackV035.Action.NONE, p.update(13_399, true, 1000, true, stats(400_000, 4), sr))
        // Paused at cooldown end: wait; re-arm only while playing.
        assertEquals(LookaheadAutoFallbackV035.Action.NONE, p.update(14_000, true, 1000, false, stats(400_000, 4), sr))
        assertEquals("réarmement automatique après 12 s", LookaheadAutoFallbackV035.Action.REARM, p.update(14_500, true, 1000, true, stats(400_000, 4), sr))
        assertFalse(p.fallbackActive)
        // After re-arm a fresh instability episode can trigger fallback again.
        assertEquals(LookaheadAutoFallbackV035.Action.NONE, p.update(20_000, true, 1000, true, stats(500_000, 5), sr))
        assertEquals(LookaheadAutoFallbackV035.Action.FALLBACK, p.update(20_100, true, 1000, true, stats(500_000, 8), sr))
        // OFF profile / non-external source resets the fallback.
        assertEquals(LookaheadAutoFallbackV035.Action.NONE, p.update(21_000, true, 0, true, stats(500_000, 8), sr))
        assertFalse(p.fallbackActive)
    }

    @Test
    fun lookaheadBufferV035FallbackIsBitExactAndRearms() {
        val buf = LookaheadBufferV035(sr, block, LookaheadProfileV035.S1)
        val rng = java.util.Random(35)
        val iL = FloatArray(block) { rng.nextFloat() * 2f - 1f }
        val iR = FloatArray(block) { rng.nextFloat() * 2f - 1f }
        val oL = FloatArray(block); val oR = FloatArray(block)
        // Warm up past 1 s + margin.
        repeat(260) { buf.pushAndPull(iL, iR, oL, oR, block) }
        assertEquals("actif", buf.stats().state)
        assertEquals(48000, buf.stats().effectiveDelaySamples)
        buf.requestRealtimeFallback()
        buf.pushAndPull(iL, iR, oL, oR, block)
        val stFb = buf.stats()
        assertEquals("repli temps réel", stFb.state)
        assertEquals(0, stFb.effectiveDelaySamples)
        for (i in 0 until block) {
            assertEquals("repli bit-exact L $i", iL[i], oL[i], 0f)
            assertEquals("repli bit-exact R $i", iR[i], oR[i], 0f)
        }
        buf.requestRearm()
        repeat(260) { buf.pushAndPull(iL, iR, oL, oR, block) }
        assertEquals("réarmé actif", "actif", buf.stats().state)
        assertEquals(48000, buf.stats().effectiveDelaySamples)
        buf.requestFlush()
        buf.pushAndPull(iL, iR, oL, oR, block)
        assertEquals("flush → temps réel", "repli temps réel", buf.stats().state)
        buf.requestRearm()
        repeat(260) { buf.pushAndPull(iL, iR, oL, oR, block) }
        assertEquals("réarmé après flush", "actif", buf.stats().state)
        assertTrue("mémoire buffer bornée (2 anneaux)", buf.stats().memoryBytes > 0 && buf.stats().memoryBytes < 4 * 1024 * 1024)
    }

    @Test
    fun newGesturesExistAndAreDistinct() {
        val names = GestureKindV035.entries.map { it.name }
        assertTrue("HELIX existe", names.contains("HELIX"))
        assertTrue("PING_PONG existe", names.contains("PING_PONG"))
        assertTrue("spirales / orbites / convergence / dispersion", names.containsAll(listOf("SPIRAL", "ORBIT_CW", "ORBIT_CCW", "CONVERGE", "DIVERGE", "GATHER", "DISPERSION")))
    }

    @Test
    fun realPreanalysisScoreAndTimelineDriveTheV035Director() {
        // 8 s WAV fixture analysed by the common chain, then rendered through the real V0.35 chain.
        val file = JvmAudioSourcesV035.fixture("mix_stereo_44100_16.wav")
        val src = WavPcmSourceV035(FileInputStream(file))
        val res = try { PreanalysisPipelineV035.analyze(src, "v035:chain", "fp") } finally { src.close() }
        assertTrue("timeline non vide", res.timeline.events.isNotEmpty())
        // Read the same fixture into float arrays at the chain sample rate (44.1 kHz supported? chain SR = 48000)
        // V029TestSupport.SR is used by V035Chain; resample by linear interpolation for the render only.
        val rawL = FloatArray(8 * 44100); val rawR = FloatArray(8 * 44100)
        val s2 = WavPcmSourceV035(FileInputStream(file)); s2.open()
        var got = 0
        while (got < rawL.size) {
            val k = s2.read(rawL, rawR, got, rawL.size - got)
            if (k <= 0) break
            got += k
        }
        s2.close()
        val targetSr = V029TestSupport.SR
        val n = (got.toLong() * targetSr / 44100).toInt()
        val l = FloatArray(n) { i -> rawL[(i.toLong() * 44100 / targetSr).toInt().coerceAtMost(got - 1)] }
        val r = FloatArray(n) { i -> rawR[(i.toLong() * 44100 / targetSr).toInt().coerceAtMost(got - 1)] }
        val o = V035Chain.run(V035Chain.Version.V35, AtmosphereStyle.DREAMSCAPE, l, r, res.score, res.timeline)
        assertTrue("score chargé (${o.scoreLoadedTicks} ticks)", o.scoreLoadedTicks > 0)
        assertTrue("score synchronisé (${o.scoreInSyncTicks} ticks)", o.scoreInSyncTicks > 0)
        assertTrue("timeline pré-analysée utilisée par le lookahead (${o.lookaheadPreanalysisTicks} ticks)", o.lookaheadPreanalysisTicks > 0)
        assertTrue("rôles identifiés", o.roles.isNotEmpty())
        assertTrue("trajectoires non vides", o.trajectories.isNotEmpty())
        // Output really changed by the stage (not a passthrough) and stays clean.
        var diff = 0.0
        for (i in 0 until minOf(l.size, o.outL.size)) diff += abs(o.outL[i] - l[i]) + abs(o.outR[i] - r[i])
        assertTrue("scène appliquée (diff > 0)", diff > 0.0)
        assertTrue("pic de sortie ≤ 0.97", V029TestSupport.peakOf(o.outL, o.outR, 0, o.outL.size) <= 0.97f + 1e-4f)
    }
}
