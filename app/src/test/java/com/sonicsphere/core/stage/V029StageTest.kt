package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max

/**
 * v0.29 — stage-level tests (MusicSpatialStageV029 driven by fixed directives, no SmartEngine).
 * They verify the stability contract of the stage: exact passthrough when inactive, no internal
 * clamp, smooth neutral transitions, natural reverb tail on pause, continuous style change, no
 * voice ducking by bass, bounded RMS rider / auto-level and finite output on extreme input.
 */
class V029StageTest {
    private val sr = 48000
    private val block = 256

    private fun base(style: AtmosphereStyle = AtmosphereStyle.DREAMSCAPE, reverbDb: Float = -10f) = SpatialDirectiveV029(
        style = style, active = true, orbitMix = 0.50f, wideMix = 0.38f, azimuth = 0.45f, azimuthHigh = 0.45f,
        distance = 0.35f, elevation = 0.10f, width = 0.60f, air = 0.50f, reflections = 0.50f, reverbDb = reverbDb,
        bassTrimDb = 0f, sideBoostDb = 3.5f,
    )

    private class StageRun(val outL: FloatArray, val outR: FloatArray, val tel: List<StageTelemetryV029>)

    private fun runStage(l: FloatArray, r: FloatArray, d: (Int, Int) -> SpatialDirectiveV029?): StageRun {
        val stage = MusicSpatialStageV029(sr)
        val n = minOf(l.size, r.size)
        val outL = l.copyOf(n); val outR = r.copyOf(n)
        val tels = ArrayList<StageTelemetryV029>()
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

    private fun windowRmsDb(x: FloatArray, y: FloatArray, fromS: Double, toS: Double): Double {
        val a = (fromS * sr).toInt().coerceIn(0, x.size - 1); val b = (toS * sr).toInt().coerceIn(a + 1, x.size)
        return V029TestSupport.db(V029TestSupport.stereoRms(x, y, a, b))
    }

    private fun maxJump(x: FloatArray, y: FloatArray, fromS: Double, toS: Double): Double {
        val a = (fromS * sr).toInt().coerceAtLeast(1); val b = (toS * sr).toInt().coerceAtMost(x.size)
        var m = 0.0
        for (i in a until b) {
            m = maxOf(m, abs(x[i].toDouble() - x[i - 1]), abs(y[i].toDouble() - y[i - 1]))
        }
        return m
    }

    @Test
    fun inactiveDirectiveIsBitExactPassthrough() {
        val (l, r) = V029TestSupport.hotBassVoice()
        val n = 2 * sr
        val runNull = runStage(l.copyOf(n), r.copyOf(n)) { _, _ -> null }
        val runInactive = runStage(l.copyOf(n), r.copyOf(n)) { _, _ -> base().copy(active = false) }
        var diffNull = 0; var diffInactive = 0
        for (i in 0 until n) {
            if (runNull.outL[i] != l[i] || runNull.outR[i] != r[i]) diffNull++
            if (runInactive.outL[i] != l[i] || runInactive.outR[i] != r[i]) diffInactive++
        }
        assertEquals("null directive: exact passthrough", 0, diffNull)
        assertEquals("inactive directive: exact passthrough", 0, diffInactive)
        assertEquals(-120f, runNull.tel.last().appliedRevWetDb, 0f)
        assertFalse(runInactive.tel.last().active)
    }

    @Test
    fun noInternalClampOnHotMaster() {
        val (l, r) = V029TestSupport.hotBassVoice() // peak 0.999
        val d = base().copy(reverbDb = -8f, sideBoostDb = 5f, azimuth = 0.8f, azimuthHigh = 0.8f)
        val run = runStage(l, r) { _, _ -> d }
        val st = V029TestSupport.stability(l, r, run.outL, run.outR)
        assertTrue("finite output", st.finite)
        // The stage must NOT clamp: the raw stage output exceeds 1.0 FS and the engine limiter
        // (downstream) is the only peak control. A 1.0 clamp would cap the peak at 1.0.
        assertTrue("raw stage peak exceeds 1.0 (peak=${st.maxPeak})", st.maxPeak > 1.02)
        assertTrue("raw stage peak stays bounded (peak=${st.maxPeak})", st.maxPeak < 1.6)
        assertTrue("over-unity blocks counted", run.tel.last().peakOverUnityBlocks > 0L)
        assertEquals(0L, run.tel.last().neutralBlocks)
    }

    @Test
    fun neutralTransitionIsContinuousAndLeavesBassUntouched() {
        val (l, r) = V029TestSupport.hotBassVoice()
        val n = 8 * sr
        val d = base(reverbDb = -8f)
        val run = runStage(l.copyOf(n), r.copyOf(n)) { pos, _ ->
            if (pos in 3 * sr until (4.5 * sr).toInt()) d.copy(neutral = true) else d
        }
        val steady = maxJump(run.outL, run.outR, 1.4, 2.6)
        val enter = maxJump(run.outL, run.outR, 2.96, 3.10)
        val leave = maxJump(run.outL, run.outR, 4.46, 4.60)
        assertTrue("enter neutral: jump $enter vs steady $steady", enter <= steady * 2.2 + 0.02)
        assertTrue("leave neutral: jump $leave vs steady $steady", leave <= steady * 2.2 + 0.02)
        val st = V029TestSupport.stability(l.copyOf(n), r.copyOf(n), run.outL, run.outR)
        assertEquals("zero output gap", 0.0, st.zeroGapMs, 1.0)
        assertTrue("bass preserved (Δsub=${st.deltaSub})", st.deltaSub in -0.4..0.4)
        // The neutral period is really a dry pass (within the smooth 350 ms ramp).
        assertEquals(1f, run.tel[(4.2 * sr / block).toInt()].appliedDryGain, 0.01f)
        assertEquals(0f, run.tel[(4.2 * sr / block).toInt()].appliedOrbitMix, 0.01f)
        // No reverb mute / reset during the playback: neutral keeps the wet gain held, the tail
        // decays with the music instead of being switched off.
        val mid = run.tel[(3.2 * sr / block).toInt()]
        assertTrue("reverb wet held during neutral (wet=${mid.appliedRevWetDb})", mid.appliedRevWetDb > -40f)
    }

    @Test
    fun reverbTailIsPreservedOnPauseAndDecaysNaturally() {
        val (hl, hr) = V029TestSupport.hotBassVoice()
        val n = 11 * sr
        val l = FloatArray(n); val r = FloatArray(n)
        System.arraycopy(hl, 0, l, 0, 6 * sr); System.arraycopy(hr, 0, r, 0, 6 * sr)
        val d = base(style = AtmosphereStyle.DREAMSCAPE, reverbDb = -8f)
        // Pause: the director requests neutral (real silence) with reverb off (-60).
        val run = runStage(l, r) { pos, _ -> if (pos < 6 * sr) d else d.copy(neutral = true, reverbDb = -60f) }
        val music = windowRmsDb(run.outL, run.outR, 5.5, 6.0)
        val w1 = windowRmsDb(run.outL, run.outR, 6.15, 6.35)
        val w2 = windowRmsDb(run.outL, run.outR, 6.45, 6.75)
        val w3 = windowRmsDb(run.outL, run.outR, 7.0, 7.5)
        val w4 = windowRmsDb(run.outL, run.outR, 8.2, 8.9)
        println("TAIL stage: music=%.1f w1=%.1f w2=%.1f w3=%.1f w4=%.1f".format(music, w1, w2, w3, w4))
        assertTrue("tail present 0.25 s after pause (%.1f dBFS, music %.1f)".format(w1, music), w1 > music - 22.0)
        assertTrue("tail present 0.6 s after pause (%.1f dBFS)".format(w2), w2 > music - 30.0 && w2 > -55.0)
        assertTrue("tail still present 1.3 s after pause (%.1f dBFS)".format(w3), w3 > -65.0)
        assertTrue("tail decays naturally: %.1f > %.1f > %.1f > %.1f".format(w1, w2, w3, w4), w1 > w2 && w2 > w3 && w3 > w4)
        assertTrue("decay is gradual (w1-w2 = %.1f dB)".format(w1 - w2), w1 - w2 < 14.0)
        assertTrue("decay is not a mute (w2-w4 = %.1f dB)".format(w2 - w4), w2 - w4 < 45.0)
        val held = run.tel.count { it.revTailHeld }
        assertTrue("wet gain held while tail decays ($held blocks)", held > 5)
        // Wet gain must stay constant during the hold (no ramp / no switch).
        val heldWets = run.tel.filter { it.revTailHeld }.map { it.appliedRevWetDb }
        assertTrue("held wet gain is constant", heldWets.isNotEmpty() && (heldWets.max() - heldWets.min()) < 0.01f)
    }

    @Test
    fun reverbRoomResetsOnlyAfterTailIsGone() {
        val (hl, hr) = V029TestSupport.hotBassVoice()
        val n = 17 * sr
        val l = FloatArray(n); val r = FloatArray(n)
        System.arraycopy(hl, 0, l, 0, 3 * sr); System.arraycopy(hr, 0, r, 0, 3 * sr)
        val d = base(style = AtmosphereStyle.DIRECTOR, reverbDb = -9f)
        val run = runStage(l, r) { pos, _ -> if (pos < 3 * sr) d else d.copy(neutral = true, reverbDb = -60f) }
        val last = run.tel.last()
        println("RESET stage: lastHeld=${last.revTailHeld} wet=%.1f end=%.1f mid=%.1f".format(last.appliedRevWetDb, windowRmsDb(run.outL, run.outR, 16.3, 16.9), windowRmsDb(run.outL, run.outR, 3.4, 3.7)))
        assertFalse("tail held released after decay", last.revTailHeld)
        assertEquals("room parked after decay (wet -120 dB)", -120f, last.appliedRevWetDb, 0f)
        assertTrue("end is silent (%.1f dBFS)".format(windowRmsDb(run.outL, run.outR, 16.3, 16.9)), windowRmsDb(run.outL, run.outR, 16.3, 16.9) < -80.0)
        // mid tail not cut: energy 0.6 s after pause is far above digital silence
        assertTrue("tail not cut 0.6 s after pause (%.1f dBFS)".format(windowRmsDb(run.outL, run.outR, 3.4, 3.7)), windowRmsDb(run.outL, run.outR, 3.4, 3.7) > -55.0)
    }

    @Test
    fun styleChangeDuringPlaybackIsContinuous() {
        val (l, r) = V029TestSupport.hotBassVoice()
        val n = 7 * sr
        val run = runStage(l.copyOf(n), r.copyOf(n)) { pos, _ ->
            if (pos < 3 * sr) base(AtmosphereStyle.DREAMSCAPE, -9f) else base(AtmosphereStyle.DIRECTOR, -11f)
        }
        val steady = maxJump(run.outL, run.outR, 1.4, 2.6)
        val around = maxJump(run.outL, run.outR, 2.96, 3.12)
        assertTrue("style change jump $around vs steady $steady", around <= steady * 2.2 + 0.02)
        val st = V029TestSupport.stability(l.copyOf(n), r.copyOf(n), run.outL, run.outR)
        assertTrue("finite", st.finite)
        assertEquals("no zero gap", 0.0, st.zeroGapMs, 1.0)
    }

    @Test
    fun voiceIsNotDuckedByBassAndRiderStaysBounded() {
        val (l, r) = V029TestSupport.hotBassVoice()
        val run = runStage(l, r) { _, _ -> base(AtmosphereStyle.DREAMSCAPE, -9f) }
        val st = V029TestSupport.stability(l, r, run.outL, run.outR)
        assertTrue("voice 5th percentile gain ${"%.2f".format(st.voiceP05)} dB > -3.5", st.voiceP05 > -3.5)
        assertTrue("voice/bass correlation ${"%.2f".format(st.voiceBassCorr)} > -0.60", st.voiceBassCorr > -0.60)
        assertTrue("voice whole gain ${"%.2f".format(st.deltaVoice)} dB > -2.5", st.deltaVoice > -2.5)
        assertTrue("voice gain steps ${"%.2f".format(st.voiceStepMax)} dB < 4", st.voiceStepMax < 4.0)
        assertTrue("bass not boosted (Δsub=${"%.2f".format(st.deltaSub)})", st.deltaSub <= 0.3)
        assertTrue("RMS preserved (Δ=${"%.2f".format(st.deltaRms)} dB)", abs(st.deltaRms) < 1.2)
        var rmsMin = 1f; var rmsMax = 1f; var mkMin = 10f; var mkMax = 0f
        for (t in run.tel) {
            rmsMin = minOf(rmsMin, t.rmsGain); rmsMax = maxOf(rmsMax, t.rmsGain)
            if (t.blocks > 20) { mkMin = minOf(mkMin, t.restMakeup); mkMax = maxOf(mkMax, t.restMakeup) }
        }
        assertTrue("rmsGain in 0.80..1.30 ($rmsMin..$rmsMax)", rmsMin >= 0.799f && rmsMax <= 1.301f)
        assertTrue("applied makeup bounded ($mkMin..$mkMax)", mkMin >= 0.10f && mkMax <= 3.05f)
    }

    @Test
    fun stereoImageIsKeptAndWidenedNotCollapsed() {
        // Stereo material (structured synthetic song, 6 s): the spatial stage must keep and widen
        // the stereo image (correlation lowered, side energy raised), never collapse it to mono.
        val (fl, fr) = V029TestSupport.structuredTrack()
        val n = 6 * sr
        val l = fl.copyOf(n); val r = fr.copyOf(n)
        val inCorr = V029TestSupport.stability(l, r, l, r).let { corrOf(l, r, n) }
        val inSide = sidePct(l, r, n)
        val run = runStage(l, r) { _, _ -> base(AtmosphereStyle.DREAMSCAPE, -9f) }
        val outCorr = corrOf(run.outL, run.outR, n)
        val outSide = sidePct(run.outL, run.outR, n)
        val last = run.tel[(4.2 * sr / block).toInt()]
        println("STEREO stage: inCorr=%.3f outCorr=%.3f inSide=%.2f%% outSide=%.2f%% dry=%.2f orb=%.2f wide=%.2f sideBoost=%.1f".format(inCorr, outCorr, inSide, outSide, last.appliedDryGain, last.appliedOrbitMix, last.appliedWideMix, last.appliedSideBoostDb))
        assertTrue("stereo image not collapsed (outCorr %.3f < inCorr %.3f + 0.05)".format(outCorr, inCorr), outCorr < inCorr + 0.05)
        assertTrue("side energy raised vs source (%.2f %% > %.2f %%)".format(outSide, inSide), outSide > inSide)
        assertTrue("side energy stays natural (< 40 %%)", outSide < 40.0)
    }

    private fun corrOf(l: FloatArray, r: FloatArray, n: Int): Double {
        var ll = 0.0; var rr = 0.0; var lr = 0.0
        for (i in 0 until n) { val a = l[i].toDouble(); val b = r[i].toDouble(); ll += a * a; rr += b * b; lr += a * b }
        return if (ll > 1e-15 && rr > 1e-15) lr / kotlin.math.sqrt(ll * rr) else 1.0
    }

    private fun sidePct(l: FloatArray, r: FloatArray, n: Int): Double {
        var s2 = 0.0; var tot = 0.0
        for (i in 0 until n) { val d = (l[i].toDouble() - r[i]) * 0.5; s2 += d * d; tot += l[i].toDouble() * l[i] + r[i].toDouble() * r[i] }
        return if (tot > 1e-12) 100.0 * s2 / tot else 0.0
    }

    @Test
    fun extremeInputStaysFinite() {
        val n = 2 * sr
        val l = FloatArray(n) { i -> if (i == 1000) Float.NaN else if (i == 2000) Float.POSITIVE_INFINITY else (if (i % 4800 < 240) 4f else 0.2f) * kotlin.math.sin(i * 0.05).toFloat() }
        val r = FloatArray(n) { i -> if (i == 1500) Float.NEGATIVE_INFINITY else (if (i % 4800 < 240) -3.5f else 0.2f) * kotlin.math.cos(i * 0.04).toFloat() }
        val run = runStage(l, r) { _, _ -> base(reverbDb = -8f).copy(sideBoostDb = 5f) }
        var peak = 0.0; var finite = true
        for (i in 0 until n) {
            if (!run.outL[i].isFinite() || !run.outR[i].isFinite()) { finite = false; break }
            peak = maxOf(peak, abs(run.outL[i].toDouble()), abs(run.outR[i].toDouble()))
        }
        assertTrue("all output samples finite", finite)
        assertTrue("extreme input peak stays bounded ($peak)", peak < 12.0)
    }
}
