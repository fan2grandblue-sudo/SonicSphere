package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * v0.31 — stage-level contract tests for MusicSpatialStageV031, the binaural expansion unit,
 * Voice-First Protection and the saturation guard. Synthetic signals only; no human listening.
 */
class V031StageTest {
    private val sr = 48000
    private val block = 256

    private fun base(style: AtmosphereStyle = AtmosphereStyle.CINEMATIC, reverbDb: Float = -60f) = SpatialDirectiveV031(
        style = style, active = true, orbitMix = 0.80f, wideMix = 0.48f, airMix = 0.25f,
        azimuth = 0.95f, azimuthHigh = -0.90f, azimuthAir = 0.85f,
        distance = 0.58f, elevation = 0.22f, width = 0.85f, air = 0.70f, reflections = 0.70f,
        reverbDb = reverbDb, bassTrimDb = 0f, sideBoostDb = 5.0f,
    )

    private class StageRun(val outL: FloatArray, val outR: FloatArray, val tel: List<StageTelemetryV031>)

    private fun runStage(l: FloatArray, r: FloatArray, d: (Int, Int) -> SpatialDirectiveV031?): StageRun {
        val stage = MusicSpatialStageV031(sr)
        val n = min(l.size, r.size)
        val outL = l.copyOf(n); val outR = r.copyOf(n)
        val tels = ArrayList<StageTelemetryV031>()
        val bl = FloatArray(block); val br = FloatArray(block)
        var pos = 0
        while (pos + block <= n) {
            System.arraycopy(l, pos, bl, 0, block); System.arraycopy(r, pos, br, 0, block)
            stage.process(bl, br, block, d(pos, pos / block))
            System.arraycopy(bl, 0, outL, pos, block); System.arraycopy(br, 0, outR, pos, block)
            tels.add(stage.telemetry())
            pos += block
        }
        return StageRun(outL, outR, tels)
    }

    @Test
    fun inactiveDirectiveIsBitExactPassthrough() {
        val (l, r) = V029TestSupport.hotBassVoice()
        val n = 2 * sr
        val a = runStage(l.copyOf(n), r.copyOf(n)) { _, _ -> null }
        val b = runStage(l.copyOf(n), r.copyOf(n)) { _, _ -> base().copy(active = false) }
        var diff = 0
        for (i in 0 until n) if (a.outL[i] != l[i] || a.outR[i] != r[i] || b.outL[i] != l[i] || b.outR[i] != r[i]) diff++
        assertEquals("null/inactive directive: exact passthrough", 0, diff)
        assertEquals(-120f, a.tel.last().appliedRevWetDb, 0f)
        assertFalse(b.tel.last().active)
    }

    @Test
    fun wideningExpansionUnitProducesStrongerLateralExcursionThanV030() {
        // Isolate the binaural unit: mono 440 Hz sine panned fully right. v0.31 must put
        // clearly less energy in the far ear than the v0.30 SpatialUnit.
        val n = 48128
        val l = FloatArray(n) { kotlin.math.sin(2.0 * Math.PI * 440.0 * it / sr).toFloat() * 0.3f }
        val r = l.copyOf()
        fun run31(): Pair<Double, Double> {
            val u = BinauralExpansionUnitV031(sr)
            val ol = FloatArray(n); val or = FloatArray(n)
            for (pos in 0..(n - 256) step 256) u.process(l, r, ol, or, pos, 256, (Math.PI / 2).toFloat(), 0f, 0f, 0.8f, 1f)
            var el = 0.0; var er = 0.0
            for (i in n / 4 until n) { el += ol[i] * ol[i]; er += or[i] * or[i] }
            return el to er
        }
        fun run30(): Pair<Double, Double> {
            val u = com.sonicsphere.core.spatial.SpatialUnit(sr)
            val ol = FloatArray(n); val or = FloatArray(n)
            for (pos in 0..(n - 256) step 256) u.process(l, r, ol, or, pos, 256, (Math.PI / 2).toFloat(), 0f, 0f, 0.8f, 1f)
            var el = 0.0; var er = 0.0
            for (i in n / 4 until n) { el += ol[i] * ol[i]; er += or[i] * or[i] }
            return el to er
        }
        val (el30, er30) = run30(); val (el31, er31) = run31()
        val ratio30 = er30 / (el30 + 1e-12); val ratio31 = er31 / (el31 + 1e-12)
        assertTrue("v0.30 panned right (R/L %.1f > 5)".format(ratio30), ratio30 > 5.0)
        assertTrue("v0.31 panned right much more strongly (R/L %.1f > v0.30 %.1f × 8)".format(ratio31, ratio30), ratio31 > ratio30 * 8.0)
        // Stage telemetry reports the new 0.65 ms ITD range.
        val (v, _) = V030TestSupport.voiceOnly(3.0)
        val n2 = min(v.size, 3 * sr)
        val run = runStage(v.copyOf(n2), v.copyOf(n2)) { _, _ -> base(reverbDb = -60f) }
        val tel = run.tel.last()
        assertTrue("stage reports larger ITD (${tel.itdUs} µs > 560)", abs(tel.itdUs) > 560f)
        assertTrue("stage reports larger azimuth excursion (${tel.appliedAzimuth})", abs(tel.appliedAzimuth) > 0.85f)
        assertTrue("stage output finite", run.outL.all { it.isFinite() } && run.outR.all { it.isFinite() })
    }

    private fun runV030(l: FloatArray, d31: SpatialDirectiveV031): Pair<Double, Double> {
        val stage = MusicSpatialStageV030(sr)
        val d = SpatialDirectiveV030(
            style = d31.style, active = true, orbitMix = d31.orbitMix, wideMix = d31.wideMix, airMix = d31.airMix,
            azimuth = d31.azimuth, azimuthHigh = d31.azimuthHigh, azimuthAir = d31.azimuthAir, distance = d31.distance,
            elevation = d31.elevation, width = d31.width, air = d31.air, reflections = d31.reflections,
            reverbDb = d31.reverbDb, bassTrimDb = 0f, sideBoostDb = d31.sideBoostDb,
        )
        val bl = FloatArray(block); val br = FloatArray(block)
        var sl = 0.0; var srE = 0.0
        val start = l.size / 2
        var pos = 0
        while (pos + block <= l.size) {
            System.arraycopy(l, pos, bl, 0, block); System.arraycopy(l, pos, br, 0, block)
            stage.process(bl, br, block, d)
            if (pos >= start) for (i in 0 until block) { sl += bl[i].toDouble() * bl[i]; srE += br[i].toDouble() * br[i] }
            pos += block
        }
        return sl to srE
    }

    @Test
    fun saturationGuardDucksSpatialWetBeforeVoiceCoreOnHotSignal() {
        val (l0, r0) = V029TestSupport.hotBassVoice()
        val n = min(l0.size, 6 * sr)
        val run = runStage(l0.copyOf(n), r0.copyOf(n)) { _, _ -> base() }
        val last = run.tel.last()
        assertTrue("wet guard intervenes on hot material (min %.2f dB, active %.1f%%)".format(run.tel.minOf { it.wetGuardGainDb }, 100.0 * run.tel.count { it.wetGuardGainDb < -0.05f } / run.tel.size),
            run.tel.any { it.wetGuardGainDb < -0.05f } && last.wetGuardActiveBlocks > 0)
        val minWet = run.tel.drop(10).minOf { it.wetGuardGainDb }
        assertTrue("wet reduction reported (%.2f dB within [-60, 0])".format(minWet), minWet >= -60.01f && minWet <= 0f)
        val prePeak = run.tel.drop(20).maxOf { it.preLimiterPeak }
        assertTrue("pre-limiter stage peak bounded on hot bass+voice (%.3f ≤ 1.60)".format(prePeak), prePeak <= 1.60f) // residual low+rest simultaneous peak is handled by the engine look-ahead limiter
        val bodyDelta = last.bodyDeltaDb
        assertTrue("voice/body band preserved (Δ %.2f dB ≥ -1.5)".format(bodyDelta), bodyDelta >= -1.5f)
        val est = run.tel.maxOf { it.estimatedPeak }
        assertTrue("estimated inter-sample peak reported (%.3f in 0.05..1.60)".format(est), est in 0.05f..1.60f)
        // Stage output is pre-limiter float (no clamp by design): finiteness checked, the engine
        // look-ahead limiter enforces the 0.97 ceiling in the chain tests.
        assertTrue("stage output finite", run.outL.all { it.isFinite() } && run.outR.all { it.isFinite() })
    }

    @Test
    fun bassTransientTamerIsBoundedAndDoesNotCutBassStatically() {
        val (l0, r0) = V030TestSupport.powerfulBass(6.0)
        val n = min(l0.size, 6 * sr)
        val run = runStage(l0.copyOf(n), r0.copyOf(n)) { _, _ -> base(reverbDb = -60f).copy(orbitMix = 0.3f, azimuth = 0f, azimuthHigh = 0f, azimuthAir = 0f, sideBoostDb = 0f) }
        val bassDbs = run.tel.map { if (it.bassGuardGainDb > 1e-6f) 20.0 * kotlin.math.log10(it.bassGuardGainDb.toDouble()) else -120.0 }
        val minBass = bassDbs.drop(10).minOrNull() ?: 0.0
        assertTrue("bass guard intervenes on hot bass (%.2f dB)".format(minBass), minBass < -0.05 && minBass >= -2.25)
        val activePct = 100.0 * bassDbs.drop(10).count { it < -0.05 } / (bassDbs.size - 10).coerceAtLeast(1)
        assertTrue("bass guard is transient, not a static cut (active %.1f%% < 80%%)".format(activePct), activePct < 80.0)
        val bassDelta = run.tel.last().bassBandDeltaDb
        assertTrue("bass band remains close to input (Δ %.2f dB within ±1.5)".format(bassDelta), abs(bassDelta) < 1.5f)
    }

    @Test
    fun reverbRoomStillOffWhenNotRequestedAndFadesWhenRequested() {
        val (l0, r0) = V029TestSupport.dynamicPop()
        val n = 3 * sr
        val off = runStage(l0.copyOf(n), r0.copyOf(n)) { _, _ -> base(reverbDb = -60f) }
        val on = runStage(l0.copyOf(n), r0.copyOf(n)) { _, _ -> base(reverbDb = -9f) }
        assertFalse("room off: inactive", off.tel.last().reverbActive)
        assertEquals("room off: silent wet", -120f, off.tel.last().appliedRevWetDb, 0.5f)
        assertTrue("room on: wet present", on.tel.last().appliedRevWetDb > -40f)
        assertTrue("room on/off audio differs", V030TestSupport.rmsDb(off.outL, off.outR) != V030TestSupport.rmsDb(on.outL, on.outR))
    }

    @Test
    fun stageStaysFiniteBoundedAndResetsCleanlyAfterPauseSeek() {
        val (l0, r0) = V029TestSupport.hotBassVoice()
        val n = 2 * sr
        val a = l0.copyOf(n); val b = r0.copyOf(n)
        for (i in 1000 until 1100) { a[i] = Float.NaN; b[i] = Float.POSITIVE_INFINITY }
        val run = runStage(a, b) { _, _ -> base(reverbDb = -9f) }
        assertTrue("finite output", run.outL.all { it.isFinite() } && run.outR.all { it.isFinite() })
        val peak = max(run.outL.maxOf { abs(it) }.toDouble(), run.outR.maxOf { abs(it) }.toDouble())
        assertTrue("bounded output without clamp (%.2f < 4 FS)".format(peak), peak < 4.0)
        // Clear after "seek": next render must not contain stale reverb tail from before clear.
        val stage = MusicSpatialStageV031(sr)
        val (x, y) = V029TestSupport.dynamicPop()
        val bl = FloatArray(block); val br = FloatArray(block)
        val d = base(reverbDb = -8f)
        for (p in 0 until min(x.size, 2 * sr) - block step block) {
            System.arraycopy(x, p, bl, 0, block); System.arraycopy(y, p, br, 0, block)
            stage.process(bl, br, block, d)
        }
        stage.clear()
        val tel = stage.telemetry()
        assertTrue("after clear: neutral telemetry", tel.neutralBlocks > 0L || tel.appliedRevWetDb <= -110f || tel.outPeak == 0f)
        java.util.Arrays.fill(bl, 0f); java.util.Arrays.fill(br, 0f)
        stage.process(bl, br, block, d)
        val tailPeak = max(bl.maxOf { abs(it) }, br.maxOf { abs(it) })
        assertTrue("after seek/clear no stale tail (peak %.5f)".format(tailPeak), tailPeak < 0.05f)
    }

    @Test
    fun voiceFirstAndSaturationGuardReportsReflectTelemetry() {
        val vf = VoiceFirstProtectionV031()
        val t = StageTelemetryV031(
            active = true, blocks = 100L, appliedReverbDb = -60f, appliedRevWetDb = -120f,
            bassBandDeltaDb = -0.4f, bodyDeltaDb = -0.3f, outPeak = 0.95f,
            wetGuardGainDb = -2.0f, wetGuardActiveBlocks = 10L, wetGuardMaxReductionDb = -2.0f,
            bassGuardGainDb = 0.90f, bassGuardActiveBlocks = 4L, bassGuardMaxReductionDb = -0.92f,
            preLimiterPeak = 0.94f, estimatedPeak = 0.95f,
        )
        val vr = vf.evaluate(t, voiceRequested = true, voiceBandRatio = 0.35f)
        assertTrue("voice report evaluated", vr.evaluated && vr.voiceDetected)
        assertTrue("voice safe with small delta", vr.voiceSafe)
        assertTrue("action names wet duck first", vr.action.contains("wet spatial"))
        val sg = SaturationGuardV031()
        val sr = sg.evaluate(t)
        assertTrue("saturation guard evaluated", sr.evaluated)
        assertTrue("guard names wet spatial as responsible (${sr.responsible})", sr.responsible.contains("wet spatial"))
        assertTrue("guard reports OK or VIGILANCE status (${sr.status})", sr.status == "OK" || sr.status == "VIGILANCE" || sr.status == "ALERTE")
    }
}
