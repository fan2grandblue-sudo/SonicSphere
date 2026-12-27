package com.sonicsphere.core.engine

import com.sonicsphere.core.audio.CaptureReliability
import com.sonicsphere.core.audio.CaptureSnapshot
import com.sonicsphere.core.audio.CaptureStage
import com.sonicsphere.core.modes.ModeId
import com.sonicsphere.core.modes.Modes
import com.sonicsphere.core.smart.SmartConfig
import com.sonicsphere.core.smart.SmartDecision
import com.sonicsphere.core.smart.SmartEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

/** v0.7.3.1: capture state machine, Voice Anchor consistency, Dynamic Environment, spatial checks. */
class V0731StabilizationTest {

    // ------------------------------------------------------------------ capture reliability
    @Test fun captureStagesAreDistinct() {
        val base = CaptureSnapshot(sessionStarted = true, nowMs = 10_000L)
        assertEquals(CaptureStage.INACTIVE, CaptureReliability.evaluate(CaptureSnapshot(nowMs = 10_000L)))
        assertEquals(CaptureStage.ERROR, CaptureReliability.evaluate(base.copy(error = true, framesReceived = 100, lastFrameAtMs = 9_900)))
        assertEquals(CaptureStage.UNSUPPORTED, CaptureReliability.evaluate(base.copy(unsupported = true)))
        // AudioRecord started but nothing received yet.
        assertEquals(CaptureStage.SESSION_STARTED, CaptureReliability.evaluate(base))
        assertEquals(CaptureStage.NO_AUDIO, CaptureReliability.evaluate(base.copy(framesReceived = 100, lastFrameAtMs = 8_000)))
        // Fresh PCM, DSP has not consumed it yet: receiving vs silent.
        assertEquals(CaptureStage.PCM_RECEIVING, CaptureReliability.evaluate(base.copy(framesReceived = 100, lastFrameAtMs = 9_800, rmsDb = -20f)))
        assertEquals(CaptureStage.PCM_SILENT, CaptureReliability.evaluate(base.copy(framesReceived = 100, lastFrameAtMs = 9_800, rmsDb = -120f)))
        // Fresh PCM really consumed by the DSP.
        val dsp = base.copy(framesReceived = 100, lastFrameAtMs = 9_800, framesConsumed = 512, lastConsumedAtMs = 9_900, rmsDb = -20f)
        assertEquals(CaptureStage.DSP_PROCESSING, CaptureReliability.evaluate(dsp))
        assertTrue(CaptureReliability.isDspReallyActive(CaptureStage.DSP_PROCESSING))
        assertFalse(CaptureReliability.isDspReallyActive(CaptureStage.PCM_RECEIVING))
        assertFalse(CaptureReliability.isDspReallyActive(CaptureStage.PCM_SILENT))
        assertFalse(CaptureReliability.isDspReallyActive(CaptureStage.SESSION_STARTED))
        // Silence consumed by the DSP is reported separately: the stream is consumed but nothing audible is processed.
        assertEquals(CaptureStage.DSP_SILENT, CaptureReliability.evaluate(dsp.copy(rmsDb = -120f)))
        assertFalse(CaptureReliability.isDspReallyActive(CaptureStage.DSP_SILENT))
        // Session open, PCM stopped arriving: no audio even if frames were consumed before.
        assertEquals(CaptureStage.NO_AUDIO, CaptureReliability.evaluate(dsp.copy(nowMs = 15_000L, lastConsumedAtMs = 9_900)))
    }

    @Test fun silentPcmIsNotIncompatible() {
        val s = CaptureSnapshot(sessionStarted = true, framesReceived = 48_000, lastFrameAtMs = 9_900, nowMs = 10_000L, rmsDb = -100f)
        val stage = CaptureReliability.evaluate(s)
        assertEquals(CaptureStage.PCM_SILENT, stage)
        assertTrue(CaptureReliability.label(stage).contains("silence"))
        assertFalse(CaptureReliability.label(stage).contains("incompatible", ignoreCase = true))
    }

    // ------------------------------------------------------------------ Voice Anchor consistency
    private fun feedVocal(e: SmartEngine, blocks: Int, amp: Float = 0.25f, baseFreq: Float = 900f) {
        val l = FloatArray(512); val r = FloatArray(512)
        for (b in 0 until blocks) {
            val t0 = (b * 512) / 48000f
            for (i in 0 until 512) {
                val t = t0 + i / 48000f
                val mod = 0.55f + 0.35f * sin(2f * PI.toFloat() * 4f * t)
                l[i] = amp * mod * sin(2f * PI.toFloat() * baseFreq * t)
                r[i] = l[i]
            }
            e.analyze(l, r, 512)
        }
    }

    private fun feedInstrumental(e: SmartEngine, blocks: Int, amp: Float = 0.25f) {
        val l = FloatArray(512); val r = FloatArray(512)
        for (b in 0 until blocks) {
            val t0 = (b * 512) / 48000f
            for (i in 0 until 512) {
                val t = t0 + i / 48000f
                l[i] = amp * (sin(2f * PI.toFloat() * 80f * t) + 0.4f * sin(2f * PI.toFloat() * 6000f * t))
                r[i] = amp * (sin(2f * PI.toFloat() * 110f * t) + 0.4f * sin(2f * PI.toFloat() * 7500f * t))
            }
            e.analyze(l, r, 512)
        }
    }

    private fun feedSilence(e: SmartEngine, blocks: Int) {
        val z = FloatArray(512)
        repeat(blocks) { e.analyze(z, z, 512) }
    }

    private fun assertCoherent(d: SmartDecision, e: SmartEngine, label: String) {
        assertEquals("$label: returned decision must be the current decision", d, e.current())
        assertTrue("$label: voiceConfidence bounded (${d.voiceConfidence})", d.voiceConfidence in 0f..1f)
        assertTrue("$label: confidence bounded", d.confidence in 0f..1f)
        assertTrue("$label: environment values bounded", d.environmentDepth in 0f..1f && d.environmentWidth in 0f..1f && d.environmentDiffusion in 0f..1f)
        if (d.voiceAnchor) assertTrue("$label: active anchor must freeze motion", d.freezeMotion)
        if (!d.metrics.valid) {
            assertFalse("$label: invalid analysis cannot claim an active anchor", d.voiceAnchor)
            assertEquals("$label: invalid analysis cannot claim voice confidence", 0f, d.voiceConfidence, 1e-6f)
            assertEquals("Analyse insuffisante", d.dynamicEnvironment)
        }
        if (d.pendingProfile != null) assertTrue("$label: current profile cannot also be pending", d.pendingProfile != d.profile)
        if (d.lastChangeReason.startsWith("Changement") || d.lastChangeReason.startsWith("Première")) {
            assertTrue("$label: change must leave a reason", d.lastChangeReason.isNotBlank())
        }
    }

    @Test fun everyTickPathReturnsCoherentDecision() {
        val e = SmartEngine(48000)
        var now = 1_000L
        // Invalid initial analysis.
        var d = e.tick(now); now += 400; assertCoherent(d, e, "invalid-first")
        // First valid decision.
        feedVocal(e, 6); d = e.tick(now); now += 400; assertCoherent(d, e, "first-valid")
        // Same profile, anchor gradually builds up.
        var sawAnchor = false
        repeat(40) {
            feedVocal(e, 4); d = e.tick(now); now += 400
            assertCoherent(d, e, "vocal-$it")
            if (d.voiceAnchor) sawAnchor = true
        }
        assertTrue("stable vocal signal must activate Voice Anchor", sawAnchor)
        // Locked mode keeps coherent, fresh values.
        e.updateConfig(e.config.copy(locked = true, lockedProfile = ModeId.VOCAL))
        feedVocal(e, 4); d = e.tick(now); now += 400; assertCoherent(d, e, "locked")
        assertEquals(ModeId.VOCAL, d.profile)
        assertNotNull(d.lastChangeReason)
        // Unlock and send silence -> valid but silent, then full invalid window reset.
        e.updateConfig(e.config.copy(locked = false, lockedProfile = null))
        feedSilence(e, 20); d = e.tick(now); now += 400; assertCoherent(d, e, "silence")
        e.resetAnalysis(); d = e.tick(now); now += 400; assertCoherent(d, e, "invalid-after-voice")
        assertFalse(d.voiceAnchor)
    }

    @Test fun anchorReleasesAfterVoiceAndStaysOffForInstrumental() {
        val e = SmartEngine(48000)
        var now = 1_000L
        feedVocal(e, 4); e.tick(now); now += 400
        repeat(40) { feedVocal(e, 4); e.tick(now); now += 400 }
        assertTrue("anchor active on stable voice", e.current().voiceAnchor)
        e.resetAnalysis(); feedInstrumental(e, 12)
        repeat(30) { feedInstrumental(e, 4); e.tick(now); now += 400 }
        assertFalse("anchor must release on instrumental signal", e.current().voiceAnchor)
        assertTrue("anchor confidence must decay", e.current().voiceConfidence < 0.5f)
    }

    @Test fun anchorAttenuatesWidthAndDoesNotBlockEveryAdaptation() {
        val e = SmartEngine(48000)
        var now = 1_000L
        repeat(50) { feedVocal(e, 4); e.tick(now); now += 400 }
        val vocal = e.current()
        assertTrue(vocal.voiceAnchor)
        // Voice Anchor reduces width relative to depth and keeps a non-zero ambience.
        assertTrue("width must be reduced under anchor (${vocal.environmentWidth})", vocal.environmentWidth <= vocal.environmentDepth + 1e-4f)
        assertTrue("anchor must not freeze all environment adaptation", vocal.environmentDepth > 0f && vocal.environmentDiffusion > 0f)
        // Dynamic Environment produces a real layer when non-zero.
        val plan = AutomationStack.smartPlan(emptyList(), "test", false, false, 0f, 0f, 0f, 0.8f, 1f,
            vocal.environmentDepth, vocal.environmentWidth, vocal.environmentDiffusion)
        val envLayer = plan.engineLayers.firstOrNull { it.id == "smart_dynamic_env" }
        assertNotNull("Dynamic Environment must render a real layer", envLayer)
        assertTrue(envLayer!!.mix in 0.001f..0.30f)
        val empty = AutomationStack.smartPlan(emptyList(), "test", false, false, 0f, 0f, 0f, 0.8f, 1f, 0f, 0f, 0f)
        assertTrue(empty.engineLayers.none { it.id == "smart_dynamic_env" })
    }

    @Test fun smartDoesNotChangeProfileEveryTick() {
        val e = SmartEngine(48000)
        var now = 1_000L
        val profiles = ArrayList<ModeId>()
        // Alternating voice / loud drums every 2 seconds for 30 s.
        for (cycle in 0 until 15) {
            if (cycle % 2 == 0) { feedInstrumental(e, 20, amp = 0.75f) } else { feedVocal(e, 20, amp = 0.3f) }
            repeat(5) { feedInstrumental(e, 4, amp = if (cycle % 2 == 0) 0.75f else 0.15f); val d = e.tick(now); now += 400; profiles += d.profile }
        }
        val switches = profiles.zipWithNext().count { it.first != it.second }
        assertTrue("SMART must produce some profile changes", switches >= 1)
        assertTrue("SMART must not switch profiles at every tick ($switches)", switches <= 8)
    }

    // ------------------------------------------------------------------ spatial regression
    private fun render(layers: List<LayerConfig>, mono: Boolean, amp: Float, f: Float, master: Float = 1f): Pair<FloatArray, FloatArray> {
        val e = EngineCore(48000, 256)
        e.setParams(EngineParams(layers = layers, bypass = false, limiterCeiling = 0.97f, masterIntensity = master))
        val bl = FloatArray(256); val br = FloatArray(256); val ol = FloatArray(256); val or = FloatArray(256)
        val outL = FloatArray(256 * 70); val outR = FloatArray(256 * 70)
        for (b in 0 until 110) {
            for (i in 0 until 256) {
                val t = (b * 256 + i) / 48000f
                bl[i] = amp * sin(2f * PI.toFloat() * f * t)
                br[i] = if (mono) bl[i] else amp * sin(2f * PI.toFloat() * (f * 1.5f) * t)
            }
            e.render(bl, br, ol, or, 256)
            if (b >= 40) { System.arraycopy(ol, 0, outL, (b - 40) * 256, 256); System.arraycopy(or, 0, outR, (b - 40) * 256, 256) }
        }
        return Pair(outL, outR)
    }

    private fun rms(a: FloatArray): Float { var s = 0.0; for (v in a) s += v * v; return sqrt(s / a.size).toFloat() }
    private fun peak(a: FloatArray, b: FloatArray): Float { var p = 0f; for (v in a) p = maxOf(p, abs(v)); for (v in b) p = maxOf(p, abs(v)); return p }

    @Test fun mode360StaysSafeOnMonoStereoVoiceBassDenseAndDynamic() {
        val layers = Modes.spec(ModeId.IMMERSIVE_360).layers
        val cases = listOf(
            Triple("mono", true, 440f), Triple("stereo", false, 440f),
            Triple("voice", false, 900f), Triple("bass", true, 80f),
        )
        for ((name, mono, f) in cases) {
            val (l, r) = render(layers, mono, 0.55f, f, master = 1.5f)
            assertTrue("360 $name peak ${peak(l, r)} must be <= 0.9701", peak(l, r) <= 0.9701f)
            assertTrue("360 $name must stay audible (rms=${rms(l)})", rms(l) > 0.02f && rms(r) > 0.02f)
            if (mono) {
                val diff = FloatArray(l.size) { l[it] - r[it] }
                assertTrue("360 dual-mono must keep centre (diffRms=${rms(diff)} vs ${rms(l)})", rms(diff) < rms(l) * 0.35f)
            }
        }
        val (dl, dr) = render(layers, false, 0.7f, 220f, master = 1.5f)
        assertTrue("360 dense peak", peak(dl, dr) <= 0.9701f)
    }

    @Test fun horizonDarkensHighsMoreThanBassAndStaysSubtle() {
        val layers = Modes.spec(ModeId.HORIZON).layers
        val (lowL, _) = render(layers, true, 0.35f, 120f)
        val (highL, _) = render(layers, true, 0.35f, 8000f)
        assertTrue("HORIZON must stay below ceiling", peak(lowL, lowL) <= 0.9701f && peak(highL, highL) <= 0.9701f)
        assertTrue("HORIZON must keep bass audible (${rms(lowL)})", rms(lowL) > 0.05f)
        assertTrue("HORIZON must not be overly bright on 8 kHz (${rms(highL)})", rms(highL) < 0.22f)
    }

    @Test fun ambientKeepsCentreAndFocusPreservesCentralVoice() {
        val voice = 0.4f
        val (al, ar) = render(Modes.spec(ModeId.AMBIENT).layers, true, voice, 500f)
        assertTrue("AMBIENT must keep centre (rms=${rms(al)})", rms(al) > 0.08f && peak(al, ar) <= 0.9701f)
        val (fl, fr) = render(Modes.spec(ModeId.FOCUS).layers, true, voice, 900f)
        assertTrue("FOCUS must keep central voice stable", rms(fl) > voice * 0.45f)
        val diff = FloatArray(fl.size) { fl[it] - fr[it] }
        assertTrue("FOCUS dual-mono centre must remain centred", rms(diff) < rms(fl) * 0.25f)
        assertTrue("FOCUS peak", peak(fl, fr) <= 0.9701f)
    }
}
