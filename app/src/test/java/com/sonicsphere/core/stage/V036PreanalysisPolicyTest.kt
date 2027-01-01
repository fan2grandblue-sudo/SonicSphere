package com.sonicsphere.core.stage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.36 capture-health policy tests: failure detection not limited to underruns. */
class V036PreanalysisPolicyTest {
    private val sr = 48000
    private fun stats(pulled: Long, pushed: Long = pulled, underruns: Long = 0, overflows: Long = 0,
        flushes: Long = 0, future: Int = 48000, eff: Int = 48000, state: String = "actif") = LookaheadStatsV035(
        configuredDelaySamples = 48000, effectiveDelaySamples = eff, configuredDelayMs = 1000, realLatencyMs = 1000f,
        futureBufferedSamples = future, futureBufferedMs = future / 48f, state = state,
        pushedSamples = pushed, pulledSamples = pulled, underrunBlocks = underruns, overflowBlocks = overflows,
        flushCount = flushes,
    )
    private val warmPulled = 48000L * 4 // > D + 2 s warm-up

    @Test
    fun underrunsStillTriggerAndHealthyCaptureRearms() {
        val p = LookaheadAutoFallbackV036(cooldownMs = 10_000L)
        // Warm-up not finished: ignored, reference counter recorded.
        assertEquals(LookaheadAutoFallbackV036.Action.NONE, p.update(1000, true, 1000, true, stats(90_000, underruns = 10), sr))
        // Warm baseline, no new underruns.
        assertEquals(LookaheadAutoFallbackV036.Action.NONE, p.update(2000, true, 1000, true, stats(warmPulled, pushed = warmPulled, underruns = 10), sr))
        // Warm and 3 underruns above reference -> fallback.
        assertEquals(LookaheadAutoFallbackV036.Action.FALLBACK, p.update(3000, true, 1000, true, stats(warmPulled, pushed = warmPulled, underruns = 13), sr))
        assertTrue(p.fallbackActive); assertEquals("underruns", p.reason)
        // Healthy capture: no rearm before cooldown.
        assertEquals(LookaheadAutoFallbackV036.Action.NONE, p.update(9000, true, 1000, true, stats(warmPulled + 48000, pushed = warmPulled + 48000, underruns = 13), sr))
        assertEquals(LookaheadAutoFallbackV036.Action.REARM, p.update(13001, true, 1000, true, stats(warmPulled + 96000, pushed = warmPulled + 96000, underruns = 13), sr))
        assertFalse(p.fallbackActive)
    }

    @Test
    fun captureStallTriggersFallbackWithoutAnyUnderrun() {
        val p = LookaheadAutoFallbackV036()
        assertEquals(LookaheadAutoFallbackV036.Action.NONE, p.update(10_000, true, 1000, true, stats(warmPulled, pushed = 500_000), sr))
        // pushedSamples frozen for 1.5 s, zero underruns.
        assertEquals(LookaheadAutoFallbackV036.Action.NONE, p.update(11_000, true, 1000, true, stats(warmPulled, pushed = 500_000), sr))
        assertEquals(LookaheadAutoFallbackV036.Action.FALLBACK, p.update(11_500, true, 1000, true, stats(warmPulled, pushed = 500_000), sr))
        assertEquals("capture_stall", p.reason)
    }

    @Test
    fun futureBufferDepletionTriggersBeforeUnderruns() {
        val p = LookaheadAutoFallbackV036()
        var t = 10_000L; var pushed = 500_000L
        assertEquals(LookaheadAutoFallbackV036.Action.NONE, p.update(t, true, 1000, true, stats(warmPulled, pushed = pushed, future = 10_000), sr))
        t += 300; pushed += 14_400
        assertEquals(LookaheadAutoFallbackV036.Action.NONE, p.update(t, true, 1000, true, stats(warmPulled, pushed = pushed, future = 10_000), sr))
        t += 350; pushed += 16_800
        assertEquals(LookaheadAutoFallbackV036.Action.FALLBACK, p.update(t, true, 1000, true, stats(warmPulled, pushed = pushed, future = 10_000), sr))
        assertEquals("buffer_depletion", p.reason)
        // Still depleting: no immediate rearm even after cooldown unless capture is healthy.
        // (Pushed keeps advancing here; recent progress alone is required, but fresh depletion resets after fallback.)
    }

    @Test
    fun flushStormAndOverflowTriggerWithoutUnderruns() {
        val p1 = LookaheadAutoFallbackV036()
        assertEquals(LookaheadAutoFallbackV036.Action.NONE, p1.update(10_000, true, 1000, true, stats(warmPulled, flushes = 1, pushed = 500_000), sr))
        assertEquals(LookaheadAutoFallbackV036.Action.NONE, p1.update(10_100, true, 1000, true, stats(warmPulled, flushes = 2, pushed = 510_000), sr))
        assertEquals(LookaheadAutoFallbackV036.Action.FALLBACK, p1.update(10_200, true, 1000, true, stats(warmPulled, flushes = 3, pushed = 520_000), sr))
        assertEquals("flush_storm", p1.reason)
        val p2 = LookaheadAutoFallbackV036()
        assertEquals(LookaheadAutoFallbackV036.Action.FALLBACK, p2.update(10_300, true, 1000, true, stats(warmPulled, overflows = 4, pushed = 500_000), sr))
        assertEquals("overflow", p2.reason)
    }

    @Test
    fun localSourceAndDisabledLookaheadNeverFallbackAndUiTextIsExplicit() {
        val p = LookaheadAutoFallbackV036()
        assertEquals(LookaheadAutoFallbackV036.Action.NONE, p.update(10_000, false, 1000, true, stats(0, underruns = 99), sr))
        assertEquals(LookaheadAutoFallbackV036.Action.NONE, p.update(10_000, true, 0, true, stats(0, underruns = 99), sr))
        // UI card labels: real-time, active pre-read, fallback/rearm, unavailable source.
        val rt = lookaheadUiText(LookaheadUiStateV035(externalSource = true, realtimeOnly = true, plannedDelayMs = 0))
        assertTrue(rt.contains("temps réel"))
        val act = lookaheadUiText(LookaheadUiStateV035(externalSource = true, active = true, delayMs = 1000, plannedDelayMs = 1000, profile = LookaheadProfileV035.S1))
        assertTrue(act.contains("Prélecture active"))
        val fb = lookaheadUiText(LookaheadUiStateV035(externalSource = true, fallbackAuto = true, plannedDelayMs = 500))
        assertTrue(fb.contains("repli automatique") && fb.contains("réarmement"))
        val rearm = lookaheadUiText(LookaheadUiStateV035(externalSource = true, rearming = true, plannedDelayMs = 500))
        assertTrue(rearm.contains("réarmement"))
        val na = lookaheadUiText(LookaheadUiStateV035(captureUnavailable = true))
        assertTrue(na.contains("non capturable"))
        val pa = lookaheadUiText(LookaheadUiStateV035(preanalysisDone = true, preanalysisStatus = "analyse disponible"))
        assertTrue(pa.contains("Préanalyse terminée"))
    }
}
