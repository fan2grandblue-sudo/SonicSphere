package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.dsp.Limiter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * v0.30 — stage-level contract tests (MusicSpatialStageV030, music spatial director v0.30 and the
 * shared look-ahead limiter). Synthetic signals only; no human listening claim.
 */
class V030StageTest {
    private val sr = 48000
    private val block = 256

    private fun base(style: AtmosphereStyle = AtmosphereStyle.DREAMSCAPE, reverbDb: Float = -60f) = SpatialDirectiveV030(
        style = style, active = true, orbitMix = 0.55f, wideMix = 0.34f, airMix = 0.16f,
        azimuth = 0.55f, azimuthHigh = 0.55f, azimuthAir = -0.50f,
        distance = 0.38f, elevation = 0.10f, width = 0.60f, air = 0.50f, reflections = 0.50f,
        reverbDb = reverbDb, bassTrimDb = 0f, sideBoostDb = 3.0f,
    )

    private class StageRun(val outL: FloatArray, val outR: FloatArray, val tel: List<StageTelemetryV030>)

    private fun runStage(l: FloatArray, r: FloatArray, d: (Int, Int) -> SpatialDirectiveV030?): StageRun {
        val stage = MusicSpatialStageV030(sr)
        val n = min(l.size, r.size)
        val outL = l.copyOf(n); val outR = r.copyOf(n)
        val tels = ArrayList<StageTelemetryV030>()
        val bl = FloatArray(block); val br = FloatArray(block)
        var pos = 0; var idx = 0
        while (pos + block <= n) {
            System.arraycopy(l, pos, bl, 0, block); System.arraycopy(r, pos, br, 0, block)
            stage.process(bl, br, block, d(pos, idx))
            System.arraycopy(bl, 0, outL, pos, block); System.arraycopy(br, 0, outR, pos, block)
            tels.add(stage.telemetry())
            pos += block; idx++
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
    fun airLayerIsActiveCounterPhaseAndAddsEnvelopment() {
        val (l0, r0) = V030TestSupport.voiceOnly(3.0)
        val n = min(l0.size, r0.size)
        val l = l0.copyOf(n); val r = r0.copyOf(n)
        val off = runStage(l.copyOf(), r.copyOf()) { _, _ -> base().copy(airMix = 0f, azimuthAir = 0f, components = SpatialDirectiveV030.COMPONENT_ALL and SpatialDirectiveV030.COMPONENT_AIR.inv()) }
        val on = runStage(l.copyOf(), r.copyOf()) { _, _ -> base() }
        val te = on.tel.last()
        assertTrue("air mix applied (${te.appliedAirMix})", te.appliedAirMix > 0.05f)
        assertTrue("air azimuth is opposite to body (${te.appliedAzimuthAir} vs ${te.appliedAzimuth})", te.appliedAzimuthAir * te.appliedAzimuth < 0f)
        assertTrue("air ITD is reported (${te.itdAirUs} µs)", abs(te.itdAirUs) > 50f)
        assertTrue("air layer changes the output", V030TestSupport.rmsDb(off.outL, off.outR) != V030TestSupport.rmsDb(on.outL, on.outR))
        assertTrue("air layer adds side energy (${V030TestSupport.sidePct(on.outL, on.outR)} vs ${V030TestSupport.sidePct(off.outL, off.outR)})",
            V030TestSupport.sidePct(on.outL, on.outR) > V030TestSupport.sidePct(off.outL, off.outR) * 0.98)
        val offTel = off.tel.last()
        assertTrue("air disabled → no air mix (${offTel.appliedAirMix})", abs(offTel.appliedAirMix) < 1e-3f)
    }

    @Test
    fun reverbRoomIsReallyOffWhenNotRequestedAndOnWhenRequested() {
        val (l0, r0) = V029TestSupport.dynamicPop()
        val n = 3 * sr
        val l = l0.copyOf(n); val r = r0.copyOf(n)
        val off = runStage(l.copyOf(), r.copyOf()) { _, _ -> base(reverbDb = -60f) }
        val on = runStage(l.copyOf(), r.copyOf()) { _, _ -> base(reverbDb = -9f) }
        val offTel = off.tel.last()
        assertFalse("room components engaged but -60 dB request: reverb inactive", offTel.reverbActive)
        assertEquals("wet gain silent when room off", -120f, offTel.appliedRevWetDb, 0.5f)
        assertTrue("room ON: wet gain present (${on.tel.last().appliedRevWetDb} dB)", on.tel.last().appliedRevWetDb > -40f)
        assertTrue("room ON: active", on.tel.last().reverbActive)
        // Room off output must be measurably different from room on (proof the switch acts on audio).
        var diff = 0.0; var ref = 0.0
        for (i in 0 until n) {
            val dl = off.outL[i] - on.outL[i]; val dr = off.outR[i] - on.outR[i]
            diff += dl * dl + dr * dr; ref += on.outL[i] * on.outL[i] + on.outR[i] * on.outR[i]
        }
        assertTrue("room on/off audio difference > -40 dB", 10.0 * kotlin.math.log10(diff / (ref + 1e-12) + 1e-12) > -40.0)
    }

    @Test
    fun reverbSwitchingOffWhilePlayingFadesSmoothlyWithoutCut() {
        val (l0, r0) = V029TestSupport.dynamicPop()
        val n = 5 * sr
        val l = l0.copyOf(n); val r = r0.copyOf(n)
        val switchBlock = (2.0 * sr / block).toInt()
        val run = runStage(l.copyOf(), r.copyOf()) { pos, _ ->
            if (pos / block < switchBlock) base(reverbDb = -9f) else base(reverbDb = -60f)
        }
        val wet = run.tel.map { it.appliedRevWetDb.toDouble() }
        val atSwitch = wet.getOrNull(switchBlock) ?: -120.0
        var maxDrop = 0.0
        for (k in switchBlock + 1 until wet.size) {
            if (wet[k - 1] > -110.0) maxDrop = max(maxDrop, wet[k - 1] - wet[k])
        }
        assertTrue("no abrupt reverb cut (max drop per 5.3 ms block %.2f dB < 1.0 dB)".format(maxDrop), maxDrop < 1.0)
        assertTrue("reverb wet gain still > -60 dB after 200 ms of fade (%.1f dB)".format(wet.getOrElse(switchBlock + 37) { -120.0 }), wet.getOrElse(switchBlock + 37) { -120.0 } > -60.0)
        val after1s = wet.getOrElse(switchBlock + 187) { -120.0 }
        assertTrue("reverb faded by ≥ 5 dB after 1 s (%.1f → %.1f dB)".format(atSwitch, after1s), after1s <= atSwitch - 5.0)
        var maxJump = 0.0
        for (i in 1 until n) maxJump = max(maxJump, abs(run.outL[i] - run.outL[i - 1]).toDouble())
        assertTrue("no sample discontinuity at room switch (%.3f < 0.75)".format(maxJump), maxJump < 0.75)
    }

    @Test
    fun reverbTailIsHeldAtPauseAndDecaysNaturally() {
        val (l0, r0) = V029TestSupport.structuredTrack()
        val n = (2.5 + 3.0).toFloat() * sr
        val nn = n.toInt()
        val l = FloatArray(nn); val r = FloatArray(nn)
        val stopPos = (2.5 * sr).toInt()
        val copyN = min(stopPos, min(l0.size, r0.size))
        System.arraycopy(l0, 0, l, 0, copyN)
        System.arraycopy(r0, 0, r, 0, copyN)
        val run = runStage(l, r) { pos, _ ->
            if (pos < stopPos) base(reverbDb = -8f)
            else base(reverbDb = -60f).copy(neutral = true)
        }
        val heldTicks = run.tel.count { it.revTailHeld }
        assertTrue("wet gain held during pause tail ($heldTicks blocks)", heldTicks >= 10)
        fun rmsWindow(fromS: Double, toS: Double): Double {
            val a = (stopPos + fromS * sr).toInt().coerceIn(0, nn - 1)
            val b = (stopPos + toS * sr).toInt().coerceIn(a + 1, nn)
            return 20.0 * kotlin.math.log10(V029TestSupport.stereoRms(run.outL, run.outR, a, b) + 1e-12)
        }
        val early = rmsWindow(0.20, 0.45); val mid = rmsWindow(0.70, 1.0); val late = rmsWindow(2.2, 2.6)
        assertTrue("tail present after pause (0.2–0.45 s: %.1f dBFS > -66)".format(early), early > -66.0)
        assertTrue("tail decays naturally (%.1f → %.1f → %.1f dBFS)".format(early, mid, late), early > mid && mid > late)
    }

    @Test
    fun limiterAnticipatesPeaksWithoutSafetyClamp() {
        val lim = Limiter(64, 2048)
        lim.predictiveAttack = true
        lim.ceiling = 0.97f
        lim.reset()
        val frames = 2 * sr
        val l = FloatArray(frames); val r = FloatArray(frames)
        for (i in 0 until frames) {
            val t = i.toDouble() / sr
            val burst = if ((i / 4800) % 2 == 0) 1.8 else 0.25
            val s = (sin(2.0 * kotlin.math.PI * 110.0 * t) * burst).toFloat()
            l[i] = s; r[i] = s * 0.95f
        }
        val bl = FloatArray(block); val br = FloatArray(block)
        var peak = 0.0
        for (pos in 0 until frames step block) {
            System.arraycopy(l, pos, bl, 0, block); System.arraycopy(r, pos, br, 0, block)
            lim.process(bl, br, block, sr)
            for (i in 0 until block) { peak = max(peak, abs(bl[i]).toDouble()); peak = max(peak, abs(br[i]).toDouble()) }
        }
        assertEquals("look-ahead attack reaches the needed gain before the peak exits: no safety clamp", 0L, lim.clampedSamples)
        assertTrue("output never exceeds ceiling (%.4f)".format(peak), peak <= 0.9701)
        assertTrue("limiter really reduced hot bursts (%.2f dB)".format(lim.meterMaxGrDb), lim.meterMaxGrDb > 4.0)
    }

    @Test
    fun finiteOutputOnNonFiniteInputAndProtectionKept() {
        val (l, r) = V029TestSupport.hotBassVoice()
        val n = 2 * sr
        val a = l.copyOf(n); val b = r.copyOf(n)
        for (i in 1000 until 1100) { a[i] = Float.NaN; b[i] = Float.POSITIVE_INFINITY }
        val run = runStage(a, b) { _, _ -> base(reverbDb = -9f) }
        var finite = true; var peak = 0.0
        for (i in 0 until n) {
            if (!run.outL[i].isFinite() || !run.outR[i].isFinite()) finite = false
            peak = max(peak, abs(run.outL[i]).toDouble()); peak = max(peak, abs(run.outR[i]).toDouble())
        }
        assertTrue("non-finite input produces finite output", finite)
        assertTrue("stage does not clamp internally (peak can exceed 0.97: %.2f) and stays bounded (< 4 FS)".format(peak), peak < 4.0)
    }

    @Test
    fun zeroCentredGestureMeansOnMonoSourceNoChannelCompensation() {
        // Mono source: any mean L/R imbalance can only come from the spatial trajectory itself.
        val (v, _) = V030TestSupport.voiceOnly(24.0)
        val n = min(v.size, 24 * sr)
        val l = v.copyOf(n); val r = v.copyOf(n)
        for (style in AtmosphereStyle.entries) {
            val o = V030Chain.run(V030Chain.Version.V30, style, l, r)
            val bal = V030TestSupport.balanceStats(o.outL, o.outR, skipS = 3.0, windowS = 2.0)
            val az = V030TestSupport.azStats(o, warmup = 25)
            assertTrue("$style: mean signed azimuth is centred (${az.meanSigned})", abs(az.meanSigned) < 0.08)
            assertTrue("$style: mean absolute azimuth is controlled (${az.meanAbs})", az.meanAbs < 0.45)
            assertTrue("$style: mean balance close to centre (${bal.meanDb} dB, |.| < 0.9)", abs(bal.meanDb) < 0.9)
            assertTrue("$style: median/window balance without systematic side (max |window| ${bal.maxAbsDb} dB < 4.0)", bal.maxAbsDb < 4.0)
            assertTrue("$style: no hard clip", V030TestSupport.hardClipCount(o.outL, o.outR) == 0)
            assertTrue("$style: output finite", o.outL.all { it.isFinite() } && o.outR.all { it.isFinite() })
        }
    }
}
