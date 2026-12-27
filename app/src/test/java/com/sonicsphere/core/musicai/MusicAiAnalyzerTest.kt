package com.sonicsphere.core.musicai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM tests of [MusicAiAnalyzer] with a fake deterministic engine (no native library on the JVM).
 * Real ONNX inference is covered by the instrumented test on the Android emulator.
 */
class MusicAiAnalyzerTest {

    private class FakeEngine(
        raw: FloatArray = FloatArray(42) { 0.2f },
        var delayMs: Long = 0L,
        var failuresLeft: Int = 0,
    ) : MusicAiEngine {
        private val names: List<String> = List(40) { "E$it" } + listOf("Arousal", "Valence")
        @Volatile var raw: FloatArray = raw
        override val label: String = "FakeMusicEngine(test)"
        override val headNames: List<String> = names
        override val available: Boolean = true
        var predictCalls = 0
        var resets = 0
        var closes = 0
        var lastWindowSize = 0

        override fun predict(pcm48k: FloatArray): FloatArray {
            predictCalls++
            lastWindowSize = pcm48k.size
            if (delayMs > 0) Thread.sleep(delayMs)
            if (failuresLeft > 0) { failuresLeft--; throw IllegalStateException("échec simulé") }
            return raw.copyOf()
        }

        override fun reset() { resets++ }
        override fun close() { closes++ }
    }

    private fun raw(top: Int = -1, topRaw: Float = 0.2f, second: Int = -1, secondRaw: Float = 0.2f,
                    arousal: Float = 2.5f, valence: Float = 0f): FloatArray {
        val r = FloatArray(42) { 0.2f }
        r[40] = arousal
        r[41] = valence
        if (top >= 0) r[top] = topRaw
        if (second >= 0) r[second] = secondRaw
        return r
    }

    private val window = FloatArray(MusicAiAnalyzer.WINDOW_SAMPLES) { 0.01f }

    private fun submit(a: MusicAiAnalyzer, nowMs: Long, economy: Boolean = false, signalOk: Boolean = true,
                       quality: Float = 1f, windowProvider: () -> FloatArray = { window }) {
        a.submit(nowMs, enabled = true, economy = economy, signalOk = signalOk, quality = quality,
            skipReason = "silence simulé") { windowProvider() }
    }

    private fun awaitSettled(a: MusicAiAnalyzer, timeoutMs: Long = 4000): MusicAiState {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            val s = a.state
            if (s != MusicAiState.LOADING && s != MusicAiState.BUSY) {
                Thread.sleep(25)
                val s2 = a.state
                if (s2 != MusicAiState.LOADING && s2 != MusicAiState.BUSY) return s2
            }
            Thread.sleep(5)
        }
        error("worker non terminé, état=${a.state}")
    }

    @Test
    fun noEngineIsExplicitAndNeverGuesses() {
        val a = MusicAiAnalyzer()
        try {
            assertEquals(MusicAiState.NO_ENGINE, a.state)
            submit(a, 10_000L)
            assertEquals(MusicAiState.NO_ENGINE, a.state)
            assertNull(a.fresh(10_000L))
            val snap = a.snapshot(10_000L)
            assertFalse(snap.engineAttached)
            assertNull(snap.analysis)
            assertTrue(snap.statusLabel.contains("Aucun modèle"))
        } finally { a.close() }
    }

    @Test
    fun disabledModelRunsNoInference() {
        val fake = FakeEngine(raw(0, 4f))
        val a = MusicAiAnalyzer()
        try {
            a.attach(fake)
            assertEquals(MusicAiState.READY, a.state)
            a.submit(10_000L, enabled = false, economy = false, signalOk = true) { window }
            assertEquals(MusicAiState.DISABLED, a.state)
            Thread.sleep(60)
            assertEquals(0, fake.predictCalls)
            assertTrue(a.snapshot(10_000L).statusLabel.contains("désactivé"))
            // Re-enabling resumes immediately.
            submit(a, 10_500L)
            assertEquals(MusicAiState.READY, awaitSettled(a))
            assertEquals(1, fake.predictCalls)
        } finally { a.close() }
    }

    @Test
    fun successfulInferenceProducesStructuredResult() {
        val fake = FakeEngine(raw(top = 7, topRaw = 3.5f, second = 2, secondRaw = 1.2f, arousal = 2.5f, valence = 0.8f))
        val a = MusicAiAnalyzer()
        try {
            a.attach(fake)
            submit(a, 10_000L)
            assertEquals(MusicAiState.READY, awaitSettled(a))
            assertEquals(1, fake.predictCalls)
            assertEquals(MusicAiAnalyzer.WINDOW_SAMPLES, fake.lastWindowSize)
            val r = assertNotNull(a.fresh(10_000L)).let { a.fresh(10_000L)!! }
            assertTrue(r.valid)
            assertEquals(0.7f, r.valence, 1e-4f)          // (0.8 + 2) / 4
            assertEquals(0.5f, r.arousal, 1e-4f)          // 2.5 / 5
            assertEquals(0.5f, r.energy, 1e-4f)          // l'énergie suit l'arousal
            assertEquals("E7", r.dominantMood)
            assertEquals(40, r.moods.size)
            assertEquals("E7", r.moods[0].name)
            assertEquals(3.5f, r.moods[0].raw, 1e-4f)
            assertEquals(0.7f, r.moods[0].normalized, 1e-4f)
            assertEquals("E2", r.moods[1].name)
            for (i in 1 until r.moods.size) assertTrue(r.moods[i - 1].raw >= r.moods[i].raw)
            assertTrue(r.confidence in 0f..1f)
            assertEquals(1f, r.confidence + r.uncertainty, 1e-5f)
            assertEquals(1, r.windows)
            assertEquals("FakeMusicEngine(test)", r.modelLabel)
            // Cache TTL: fresh for 20 s, then null (never a stale result presented as current).
            assertNotNull(a.fresh(10_000L + 19_999L))
            assertNull(a.fresh(10_000L + 20_001L))
        } finally { a.close() }
    }

    @Test
    fun cadenceIsRespectedAndFastAfterMusicalChange() {
        val fake = FakeEngine(raw(top = 0, topRaw = 1.0f, valence = -2f))
        val a = MusicAiAnalyzer(normalIntervalMs = 6_000L, fastIntervalMs = 3_500L)
        try {
            a.attach(fake)
            submit(a, 10_000L)
            assertEquals(MusicAiState.READY, awaitSettled(a))
            assertEquals(1, fake.predictCalls)
            submit(a, 15_999L)                                  // too early
            assertEquals(1, fake.predictCalls)
            fake.raw = raw(top = 0, topRaw = 1.0f, valence = 2f) // big valence shift -> transition
            submit(a, 16_000L)
            assertEquals(MusicAiState.READY, awaitSettled(a))
            assertEquals(2, fake.predictCalls)
            val r = a.latest!!
            assertTrue("changement détecté", r.transition)
            assertTrue(r.stability < 0.6f)
            // Fast cadence for the next window (3.5 s instead of 6 s).
            submit(a, 16_000L + 3_600L)
            assertEquals(MusicAiState.READY, awaitSettled(a))
            assertEquals(3, fake.predictCalls)
        } finally { a.close() }
    }

    @Test
    fun economyModeSpacesInferences() {
        val fake = FakeEngine(raw(top = 0, topRaw = 2f))
        val a = MusicAiAnalyzer(normalIntervalMs = 6_000L, economyIntervalMs = 12_000L)
        try {
            a.attach(fake)
            submit(a, 10_000L, economy = true)
            assertEquals(MusicAiState.READY, awaitSettled(a))
            assertEquals(1, fake.predictCalls)
            submit(a, 16_000L, economy = true)                  // normal cadence would allow it; economy does not
            Thread.sleep(50)
            assertEquals(1, fake.predictCalls)
            submit(a, 22_000L, economy = true)
            assertEquals(MusicAiState.READY, awaitSettled(a))
            assertEquals(2, fake.predictCalls)
        } finally { a.close() }
    }

    @Test
    fun emaSmoothingReducesJitter() {
        val fake = FakeEngine(raw(top = 3, topRaw = 2.0f, valence = 0f, arousal = 1f))
        val a = MusicAiAnalyzer(emaAlpha = 0.45f)
        try {
            a.attach(fake)
            submit(a, 10_000L)
            assertEquals(MusicAiState.READY, awaitSettled(a))
            assertEquals(0f, a.latest!!.valenceRaw, 1e-4f)
            fake.raw = raw(top = 3, topRaw = 2.0f, valence = 2f, arousal = 2f)
            submit(a, 30_000L)
            assertEquals(MusicAiState.READY, awaitSettled(a))
            val r = a.latest!!
            // EMA: raw valence 0 -> 0.45 * 2 = 0.9 (not the full raw jump).
            assertEquals(0.9f, r.valenceRaw, 1e-4f)
            assertEquals((0.9f + 2f) / 4f, r.valence, 1e-4f)
            assertEquals(2.0f, r.lastRawValence, 1e-4f)
            assertTrue(r.transition)
            assertEquals(2, r.windows)
        } finally { a.close() }
    }

    @Test
    fun dominantMoodHysteresisKeepsCurrentMoodThenSwitches() {
        val fake = FakeEngine(raw(top = 5, topRaw = 3.0f))
        val a = MusicAiAnalyzer()
        try {
            a.attach(fake)
            var t = 10_000L
            submit(a, t); assertEquals(MusicAiState.READY, awaitSettled(a))
            assertEquals("E5", a.latest!!.dominantMood)
            t += 20_000L
            submit(a, t); assertEquals(MusicAiState.READY, awaitSettled(a))
            assertEquals("E5", a.latest!!.dominantMood)
            // Challenger E9 rises but stays within the hysteresis margin of the current mood E5.
            fake.raw = raw(top = 9, topRaw = 2.4f, second = 5, secondRaw = 2.3f)
            t += 20_000L
            submit(a, t); assertEquals(MusicAiState.READY, awaitSettled(a))
            assertEquals("E5", a.latest!!.dominantMood)
            // Strong challenge: E9 at 5.0, E5 collapses to 0.5 -> needs two consecutive windows.
            fake.raw = raw(top = 9, topRaw = 5.0f, second = 5, secondRaw = 0.5f)
            t += 20_000L
            submit(a, t); assertEquals(MusicAiState.READY, awaitSettled(a))
            assertEquals("E9", a.latest!!.moods[0].name)
            assertEquals("E5", a.latest!!.dominantMood)          // streak 1: still the previous mood
            t += 20_000L
            submit(a, t); assertEquals(MusicAiState.READY, awaitSettled(a))
            assertEquals("E9", a.latest!!.dominantMood)          // streak 2: switch accepted
        } finally { a.close() }
    }

    @Test
    fun weakPredictionAbstainsInsteadOfInventingAMood() {
        val fake = FakeEngine(raw(top = 0, topRaw = 0.4f))
        val a = MusicAiAnalyzer()
        try {
            a.attach(fake)
            submit(a, 10_000L)
            assertEquals(MusicAiState.READY, awaitSettled(a))
            assertNull(a.latest!!.dominantMood)
            assertEquals(0, a.latest!!.moods.count { it.raw >= MusicAiAnalyzer.MOOD_MIN_RAW && it.z >= MusicAiAnalyzer.MOOD_MIN_Z })
        } finally { a.close() }
    }

    @Test
    fun silenceOrClippingIsSkippedWithoutInference() {
        val fake = FakeEngine(raw(top = 0, topRaw = 4f))
        val a = MusicAiAnalyzer()
        try {
            a.attach(fake)
            submit(a, 10_000L, signalOk = false)
            Thread.sleep(60)
            assertEquals(0, fake.predictCalls)
            assertEquals(MusicAiState.READY, a.state)
            assertNull(a.latest)
            assertTrue(a.snapshot(10_000L).statusLabel.contains("En attente de musique"))
            // Incomplete window: the provider is called but nothing is inferred.
            submit(a, 11_000L) { FloatArray(1000) }
            Thread.sleep(60)
            assertEquals(0, fake.predictCalls)
            assertEquals(MusicAiState.READY, a.state)
            assertEquals("fenêtre audio incomplète", a.snapshot(11_000L).lastSkipReason)
            assertEquals(0, a.snapshot(11_000L).submissions)
        } finally { a.close() }
    }

    @Test
    fun errorIsReportedThenRecoveredOnNextAttempt() {
        val fake = FakeEngine(raw(top = 0, topRaw = 4f), failuresLeft = 1)
        val a = MusicAiAnalyzer()
        try {
            a.attach(fake)
            submit(a, 10_000L)
            assertEquals(MusicAiState.ERROR, awaitSettled(a))
            assertNull(a.latest)
            assertTrue(a.snapshot(10_000L).lastError.contains("échec simulé"))
            assertEquals(1, a.snapshot(10_000L).failures)
            a.retryNow()
            assertEquals(MusicAiState.READY, a.state)
            submit(a, 10_200L)
            assertEquals(MusicAiState.READY, awaitSettled(a))
            assertEquals(2, fake.predictCalls)
            assertNotNull(a.latest)
            assertEquals(0, fake.resets)
            assertEquals(1, a.snapshot(10_200L).successes)
        } finally { a.close() }
    }

    @Test
    fun threeConsecutiveErrorsResetTheEngineThenRecover() {
        val fake = FakeEngine(raw(top = 0, topRaw = 4f), failuresLeft = 3)
        val a = MusicAiAnalyzer()
        try {
            a.attach(fake)
            var t = 10_000L
            repeat(3) { i ->
                submit(a, t)
                assertEquals(MusicAiState.ERROR, awaitSettled(a))
                if (i < 2) { assertNull(a.latest); a.retryNow() }
                t += 20_000L
            }
            assertEquals("le moteur doit être réinitialisé après 3 échecs", 1, fake.resets)
            assertEquals(3, a.snapshot(t).failures)
            // After the reset the next success reloads the engine and resumes.
            a.retryNow()
            submit(a, t)
            assertEquals(MusicAiState.READY, awaitSettled(a))
            assertNotNull(a.latest)
        } finally { a.close() }
    }

    @Test
    fun timeoutDiscardsTheLateResultThenRecovers() {
        val fake = FakeEngine(raw(top = 0, topRaw = 4f), delayMs = 90L)
        val a = MusicAiAnalyzer(timeoutMs = 25L)
        try {
            a.attach(fake)
            submit(a, 10_000L)
            assertEquals(MusicAiState.TIMEOUT, awaitSettled(a))
            assertNull("un résultat trop lent doit être jeté", a.latest)
            assertEquals(1, a.snapshot(10_000L).timeouts)
            assertTrue(a.snapshot(10_000L).lastError.contains("rejetée"))
            fake.delayMs = 0L
            a.retryNow()
            submit(a, 10_500L)
            assertEquals(MusicAiState.READY, awaitSettled(a))
            assertNotNull(a.latest)
            assertEquals(0, a.snapshot(10_500L).timeouts - 1)
        } finally { a.close() }
    }

    @Test
    fun resetCancelsInFlightResultAndClearsHistory() {
        val fake = FakeEngine(raw(top = 0, topRaw = 4f), delayMs = 80L)
        val a = MusicAiAnalyzer()
        try {
            a.attach(fake)
            submit(a, 10_000L)
            a.reset()                                    // generation++ while the worker is running
            assertEquals(MusicAiState.READY, a.state)
            Thread.sleep(250)
            assertNull("le résultat de l'ancienne génération doit être ignoré", a.latest)
            assertTrue(a.snapshot(10_000L).history.isEmpty())
            fake.delayMs = 0L
            submit(a, 11_000L)
            assertEquals(MusicAiState.READY, awaitSettled(a))
            assertEquals(1, a.latest!!.windows)
        } finally { a.close() }
    }

    @Test
    fun historyIsBoundedAndAttachNullDetaches() {
        val fake = FakeEngine(raw(top = 0, topRaw = 4f))
        val a = MusicAiAnalyzer(maxHistory = 5)
        try {
            a.attach(fake)
            var t = 10_000L
            repeat(7) {
                submit(a, t)
                assertEquals(MusicAiState.READY, awaitSettled(a))
                t += 20_000L
            }
            val snap = a.snapshot(t)
            assertEquals(5, snap.history.size)
            assertEquals(7, snap.analysis!!.windows)
            assertEquals(7, snap.successes)
            // Snapshot history is a copy: mutating the analyzer later does not touch it.
            submit(a, t)
            assertEquals(MusicAiState.READY, awaitSettled(a))
            assertEquals(5, snap.history.size)
            a.attach(null)
            assertEquals(MusicAiState.NO_ENGINE, a.state)
            assertNull(a.fresh(t + 20_000L))
            assertEquals(0, fake.closes)
        } finally { a.close() }
    }

    @Test
    fun closeIsTerminalAndReleasesTheEngine() {
        val fake = FakeEngine(raw(top = 0, topRaw = 4f))
        val a = MusicAiAnalyzer()
        a.attach(fake)
        submit(a, 10_000L)
        assertEquals(MusicAiState.READY, awaitSettled(a))
        a.close()
        assertEquals(MusicAiState.CLOSED, a.state)
        assertEquals(1, fake.closes)
        val calls = fake.predictCalls
        submit(a, 40_000L)
        Thread.sleep(50)
        assertEquals(calls, fake.predictCalls)
        assertEquals(MusicAiState.CLOSED, a.state)
        assertNull(a.fresh(10_000L))
    }
}
