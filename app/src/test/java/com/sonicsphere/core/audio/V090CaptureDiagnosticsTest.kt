package com.sonicsphere.core.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.9: nine-step external capture diagnostic and anonymous playback activity (pure JVM). */
class V090CaptureDiagnosticsTest {

    private val now = 10_000L

    private fun nominal() = CaptureDiagInput(
        nowMs = now,
        requested = true,
        recordAudioGranted = true,
        consentGranted = true,
        serviceForeground = true,
        recordInitialized = true,
        recordActive = true,
        sessionStartedAtMs = 1_000L,
        capturedFrames = 48_000L,
        lastFrameAtMs = now - 20L,
        rmsDb = -22f,
        peak = 0.35f,
        nonSilentFrames = 48_000L,
        framesConsumed = 47_000L,
        lastConsumedAtMs = now - 10L,
        lastDspRenderAtMs = now - 15L,
        dspOutputPeak = 0.42f,
        lastOutputWriteAtMs = now - 12L,
        outputTrackReady = true,
        activePlayback = PlaybackActivity(total = 1, started = 1, mediaOrGame = 1, captureAllowed = 1, captureBlockedByPolicy = 0),
    )

    @Test fun nineStepsAreOrderedAndDistinct() {
        assertEquals(9, CaptureStep.entries.size)
        assertEquals((1..9).toList(), CaptureStep.entries.map { it.number })
        val d = CaptureDiagnosticsEngine.assess(nominal())
        assertEquals(9, d.steps.size)
        assertEquals(CaptureStep.entries, d.steps.map { it.step })
        for (s in d.steps) assertEquals(StepState.OK, s.state)
        assertEquals(CaptureVerdict.DSP_ACTIVE, d.verdict)
        assertTrue(d.advice.contains("traité", ignoreCase = true))
    }

    @Test fun existingServiceAndAudioRecordAreNotEnoughToBeActive() {
        val waiting = nominal().copy(
            capturedFrames = 0L, lastFrameAtMs = 0L, nonSilentFrames = 0L, framesConsumed = 0L, lastConsumedAtMs = 0L,
            lastDspRenderAtMs = 0L, lastOutputWriteAtMs = 0L, outputTrackReady = false, dspOutputPeak = 0f,
            sessionStartedAtMs = now - 300L,
        )
        val d = CaptureDiagnosticsEngine.assess(waiting)
        assertEquals(StepState.OK, d.steps[0].state) // consent
        assertEquals(StepState.OK, d.steps[1].state) // service
        assertEquals(StepState.OK, d.steps[2].state) // AudioRecord initialised
        assertEquals(StepState.OK, d.steps[3].state) // AudioRecord recording
        assertEquals(StepState.WAITING, d.steps[4].state) // PCM: still waiting before timeout
        assertEquals(StepState.WAITING, d.steps[5].state)
        assertEquals(StepState.WAITING, d.steps[6].state)
        assertEquals(StepState.WAITING, d.steps[7].state)
        assertEquals(StepState.WAITING, d.steps[8].state)
        assertEquals(CaptureVerdict.STARTING, d.verdict)

        // Same session after the no-audio timeout: no PCM ever arrived.
        val timedOut = CaptureDiagnosticsEngine.assess(waiting.copy(sessionStartedAtMs = now - 3_000L))
        assertEquals(StepState.FAILED, timedOut.steps[4].state)
        assertEquals(CaptureVerdict.WAITING_FOR_PCM, timedOut.verdict)
        assertEquals(StepState.OK, timedOut.steps[1].state)
    }

    @Test fun waitingForPcmExplainsPolicyAndMissingPlayback() {
        val base = nominal().copy(
            capturedFrames = 0L, lastFrameAtMs = 0L, nonSilentFrames = 0L, framesConsumed = 0L, lastConsumedAtMs = 0L,
            lastDspRenderAtMs = 0L, lastOutputWriteAtMs = 0L, outputTrackReady = false, sessionStartedAtMs = now - 4_000L,
        )
        val blocked = CaptureDiagnosticsEngine.assess(base.copy(
            activePlayback = PlaybackActivity(total = 1, started = 1, mediaOrGame = 1, captureAllowed = 0, captureBlockedByPolicy = 1),
        ))
        assertEquals(CaptureVerdict.WAITING_FOR_PCM, blocked.verdict)
        assertTrue(blocked.steps[4].detail.contains("politique"))
        assertTrue(blocked.advice.contains("refuse", ignoreCase = true))

        val none = CaptureDiagnosticsEngine.assess(base.copy(activePlayback = PlaybackActivity()))
        assertEquals(CaptureVerdict.WAITING_FOR_PCM, none.verdict)
        assertTrue(none.steps[4].detail.contains("Aucun lecteur actif"))
        assertTrue(none.advice.contains("aucun lecteur actif", ignoreCase = true))
    }

    @Test fun silentPcmIsReportedAsSilentNotEmptyProcessing() {
        val silent = nominal().copy(rmsDb = -110f, peak = 0f, nonSilentFrames = 0L)
        val d = CaptureDiagnosticsEngine.assess(silent)
        assertEquals(StepState.OK, d.steps[4].state) // PCM received
        assertEquals(StepState.WARNING, d.steps[5].state) // silent
        assertEquals(StepState.WARNING, d.steps[7].state) // DSP consumes but silent
        assertEquals(CaptureVerdict.SILENT_PCM, d.verdict)
        assertTrue(d.steps[5].detail.contains("silencieux"))
        assertFalse(d.verdict == CaptureVerdict.DSP_ACTIVE)
        // With a blocked-policy player the hint explains the DRM / opt-out limitation.
        val blocked = CaptureDiagnosticsEngine.assess(silent.copy(
            activePlayback = PlaybackActivity(total = 1, started = 1, mediaOrGame = 1, captureAllowed = 0, captureBlockedByPolicy = 1),
        ))
        assertTrue(blocked.steps[5].detail.contains("politique de capture bloquée"))
    }

    @Test fun pcmReceivedButNotConsumedByEngine() {
        val d = CaptureDiagnosticsEngine.assess(nominal().copy(framesConsumed = 0L, lastConsumedAtMs = 0L, lastDspRenderAtMs = 0L, lastOutputWriteAtMs = 0L, outputTrackReady = false))
        assertEquals(StepState.OK, d.steps[4].state)
        assertEquals(StepState.OK, d.steps[5].state)
        assertEquals(StepState.FAILED, d.steps[6].state)
        assertEquals(CaptureVerdict.PCM_NOT_PROCESSED, d.verdict)
    }

    @Test fun consumedButDspStoppedAndOutputMissingAreSeparate() {
        val noDsp = CaptureDiagnosticsEngine.assess(nominal().copy(lastDspRenderAtMs = 0L, lastOutputWriteAtMs = 0L))
        assertEquals(StepState.OK, noDsp.steps[6].state)
        assertEquals(StepState.FAILED, noDsp.steps[7].state)
        assertEquals(CaptureVerdict.PCM_NOT_PROCESSED, noDsp.verdict)

        val noOut = CaptureDiagnosticsEngine.assess(nominal().copy(lastOutputWriteAtMs = 0L))
        assertEquals(StepState.OK, noOut.steps[7].state)
        assertEquals(StepState.FAILED, noOut.steps[8].state)
        assertEquals(CaptureVerdict.NO_OUTPUT, noOut.verdict)

        val silentOut = CaptureDiagnosticsEngine.assess(nominal().copy(dspOutputPeak = 0.00001f))
        assertEquals(StepState.FAILED, silentOut.steps[8].state)
        assertEquals(CaptureVerdict.NO_OUTPUT, silentOut.verdict)
    }

    @Test fun streamStoppedAndInterruptedAreReportedHonestly() {
        val stopped = CaptureDiagnosticsEngine.assess(nominal().copy(lastFrameAtMs = now - 5_000L, lastConsumedAtMs = now - 5_000L, lastDspRenderAtMs = now - 5_000L, lastOutputWriteAtMs = now - 5_000L))
        assertEquals(StepState.FAILED, stopped.steps[4].state)
        assertEquals(CaptureVerdict.PCM_STOPPED, stopped.verdict)

        val interrupted = CaptureDiagnosticsEngine.assess(nominal().copy(
            recordActive = false, serviceForeground = false, interrupted = true,
            recordError = "Projection arrêtée par Android (partage d'écran interrompu).",
        ))
        assertEquals(StepState.OK, interrupted.steps[0].state)
        assertEquals(StepState.FAILED, interrupted.steps[1].state)
        assertEquals(StepState.FAILED, interrupted.steps[3].state)
        assertTrue(interrupted.steps[3].detail.contains("Projection arrêtée"))
        assertEquals(CaptureVerdict.INTERRUPTED, interrupted.verdict)
        assertTrue(interrupted.advice.contains("interrompue"))
    }

    @Test fun permissionServiceRefusalUnsupportedAndInactiveVerdicts() {
        val noPerm = CaptureDiagnosticsEngine.assess(nominal().copy(recordAudioGranted = false, recordInitialized = false, recordActive = false, capturedFrames = 0L))
        assertEquals(CaptureVerdict.NEEDS_PERMISSION, noPerm.verdict)
        assertEquals(StepState.FAILED, noPerm.steps[0].state)

        val refused = CaptureDiagnosticsEngine.assess(nominal().copy(
            serviceForeground = false, serviceError = "startForeground(types=...) refusé : SecurityException: ...",
            recordInitialized = false, recordActive = false, capturedFrames = 0L, lastFrameAtMs = 0L, error = true,
        ))
        assertEquals(StepState.OK, refused.steps[0].state)
        assertEquals(StepState.FAILED, refused.steps[1].state)
        assertTrue(refused.steps[1].detail.contains("SecurityException"))
        assertEquals(CaptureVerdict.ERROR, refused.verdict)

        val initFailed = CaptureDiagnosticsEngine.assess(nominal().copy(
            recordInitialized = false, recordActive = false, recordInitError = "AudioRecord non initialisé",
            capturedFrames = 0L, lastFrameAtMs = 0L,
        ))
        assertEquals(StepState.FAILED, initFailed.steps[2].state)
        assertEquals(CaptureVerdict.ERROR, initFailed.verdict)

        val unsupported = CaptureDiagnosticsEngine.assess(nominal().copy(unsupported = true, recordInitialized = false, recordActive = false, capturedFrames = 0L))
        assertEquals(CaptureVerdict.UNSUPPORTED, unsupported.verdict)

        val inactive = CaptureDiagnosticsEngine.assess(CaptureDiagInput(nowMs = now, recordAudioGranted = true))
        assertEquals(CaptureVerdict.INACTIVE, inactive.verdict)
        assertTrue(inactive.steps.all { it.state == StepState.WAITING })
    }

    @Test fun staleTimestampsNeverCountAsProcessed() {
        val stale = nominal().copy(lastConsumedAtMs = now - 5_000L, lastDspRenderAtMs = now - 5_000L, lastOutputWriteAtMs = now - 5_000L)
        val d = CaptureDiagnosticsEngine.assess(stale)
        assertEquals(StepState.FAILED, d.steps[6].state)
        assertEquals(StepState.WAITING, d.steps[7].state)
        assertFalse(d.verdict == CaptureVerdict.DSP_ACTIVE)
    }

    @Test fun playbackActivityIsAggregatedAnonymously() {
        val list = listOf(
            ActivePlaybackInfo("média", "lecture", captureAllowed = true, started = true),
            ActivePlaybackInfo("média", "lecture", captureAllowed = false, started = true),
            ActivePlaybackInfo("jeu", "pause", captureAllowed = true, started = false),
            ActivePlaybackInfo("autre (4)", "arrêté", captureAllowed = true, started = false),
        )
        val a = PlaybackActivityAnalyzer.analyze(list)
        assertEquals(3, a.total)
        assertEquals(2, a.started)
        assertEquals(3, a.mediaOrGame)
        assertEquals(2, a.captureAllowed)
        assertEquals(1, a.captureBlockedByPolicy)
        val s = a.summary()
        assertTrue(s.contains("2 lecteur(s) en lecture"))
        assertTrue(s.contains("1 bloquée"))
        assertFalse(s.contains("YouTube", ignoreCase = true))
        assertFalse(s.contains("Musicolet", ignoreCase = true))
        assertEquals("Aucun lecteur actif détecté par Android", PlaybackActivity().summary())
    }

    @Test fun captureJournalIsBoundedAndNeverStoresAudio() {
        CaptureJournal.clear()
        for (i in 0 until 300) CaptureJournal.add("Test", "ligne $i")
        val lines = CaptureJournal.snapshot()
        assertEquals(160, lines.size)
        assertTrue(lines.last().endsWith("ligne 299"))
        assertTrue(lines.first().contains("[Test]"))
        CaptureJournal.clear()
        assertTrue(CaptureJournal.snapshot().isEmpty())
    }
}
