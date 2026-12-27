package com.sonicsphere.core.smart

import com.sonicsphere.core.profiles.ProfileCodec
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Executor

/**
 * v0.10 JVM validation of the optional local AI host: explicit availability without a model,
 * user disable switch, non-blocking asynchronous inference, throttling/economy, cache TTL,
 * error containment, bounded merge with the DSP estimate, and backward-compatible preferences.
 * No ML model is embedded; no Android, no listening test.
 */
class V010AiAnalysisTest {

    private class QueueExecutor : Executor {
        private val tasks = ArrayDeque<Runnable>()
        override fun execute(command: Runnable) { tasks.addLast(command) }
        fun runAll() { while (tasks.isNotEmpty()) tasks.removeFirst().run() }
        val pending: Int get() = tasks.size
    }

    private class FakeModel(
        override val name: String = "FakeModel",
        override val version: String = "1.0",
        private val available: Boolean = true,
        private val output: List<AtmosphereHypothesis> = listOf(AtmosphereHypothesis(Atmosphere.WARM, 0.8f)),
        private val fail: Boolean = false,
    ) : AiMusicModel {
        var calls = 0
        override fun isAvailable(): Boolean = available
        override fun infer(audio: FloatArray, sampleRate: Int, features: AnalysisMetrics, memory: MemorySnapshot, section: SectionType): List<AtmosphereHypothesis> {
            calls++
            if (fail) throw IllegalStateException("modèle défaillant")
            return output
        }
    }

    private fun metrics(rmsDb: Float = -20f, voice: Float = 0f): AnalysisMetrics {
        val m = AnalysisMetrics()
        m.valid = true
        m.rmsDb = rmsDb
        m.peak = 0.4f
        m.dynamicSpreadDb = 7f
        m.voiceScore = voice
        m.lowRatio = 0.25f
        m.midRatio = 0.5f
        m.highRatio = 0.25f
        m.airRatio = 0.02f
        m.spectralCentroidHz = 1500f
        m.sideMidRatio = 0.2f
        m.percussiveness = 0.3f
        m.fluxAverage = 0.05f
        return m
    }

    private fun mem() = MemorySnapshot(samples = 40, energyTrendDb = 0f, tension = 0.2f, novelty = 0.1f)

    @Test fun withoutModelAiIsExplicitlyAbsentAndNeverClaimed() {
        val host = AiAnalysisHost()
        assertEquals(AiAvailability.NO_MODEL, host.state)
        host.submit(metrics(), mem(), SectionType.VERSE, 1_000L, enabled = true, economy = false)
        assertEquals(AiAvailability.NO_MODEL, host.state)
        assertNull(host.fresh(1_000L))
        assertTrue(host.statusLabel(1_000L, enabled = true).contains("Aucun modèle"))
        val u = MusicalUnderstandingEngine.estimate(metrics(), mem(), SectionType.VERSE)
        assertNull(u.aiModel)
        assertEquals(MusicalUnderstanding.ESTIMATOR_LABEL, u.estimator)
        assertTrue(u.estimator.contains("aucun modèle ML"))
    }

    @Test fun disabledAiIsNeverCalled() {
        val model = FakeModel()
        val host = AiAnalysisHost(executorFactory = { Executor { it.run() } })
        host.attach(model)
        assertEquals(AiAvailability.READY, host.state)
        host.submit(metrics(), mem(), SectionType.VERSE, 1_000L, enabled = false, economy = false)
        assertEquals(AiAvailability.DISABLED, host.state)
        assertEquals(0, model.calls)
        assertNull(host.fresh(1_000L))
        // Re-enabled: the model is called again.
        host.submit(metrics(), mem(), SectionType.VERSE, 2_000L, enabled = true, economy = false)
        assertEquals(1, model.calls)
        assertNotNull(host.fresh(2_100L))
    }

    @Test fun unavailableModelIsReportedAndNotCalled() {
        val model = FakeModel(available = false)
        val host = AiAnalysisHost(executorFactory = { Executor { it.run() } })
        host.attach(model)
        assertEquals(AiAvailability.UNAVAILABLE, host.state)
        host.submit(metrics(), mem(), SectionType.VERSE, 1_000L, enabled = true, economy = false)
        assertEquals(AiAvailability.UNAVAILABLE, host.state)
        assertEquals(0, model.calls)
        assertNull(host.fresh(1_000L))
    }

    @Test fun inferenceIsAsynchronousNonBlockingCachedAndExpires() {
        val queue = QueueExecutor()
        val model = FakeModel(output = listOf(AtmosphereHypothesis(Atmosphere.CONTEMPLATIVE, 0.7f)))
        val host = AiAnalysisHost(minIntervalMs = 0L, economyIntervalMs = 0L, resultTtlMs = 1_000L, executorFactory = { queue })
        host.attach(model)
        val m = metrics()
        host.submit(m, mem(), SectionType.VERSE, 5_000L, enabled = true, economy = false)
        // submit returned immediately: inference is queued, not executed on the caller thread.
        assertEquals(0, model.calls)
        assertEquals(1, queue.pending)
        assertEquals(AiAvailability.BUSY, host.state)
        assertNull(host.fresh(5_000L))
        // A second request while one is in flight is skipped.
        host.submit(m, mem(), SectionType.VERSE, 5_100L, enabled = true, economy = false)
        assertEquals(1, queue.pending)
        queue.runAll()
        assertEquals(1, model.calls)
        assertEquals(AiAvailability.READY, host.state)
        val fresh = host.fresh(5_500L)
        assertNotNull(fresh)
        assertEquals("FakeModel 1.0", fresh!!.modelLabel)
        assertEquals(Atmosphere.CONTEMPLATIVE, fresh.hypotheses.first().atmosphere)
        // Cached result expires.
        assertNull(host.fresh(6_001L))
        assertTrue(host.statusLabel(5_100L, enabled = true).contains("fraîches"))
        // Detaching restores the explicit NO_MODEL state.
        host.attach(null)
        assertEquals(AiAvailability.NO_MODEL, host.state)
        assertNull(host.fresh(5_100L))
    }

    @Test fun throttlingAndEconomySpacingLimitInferenceRate() {
        val model = FakeModel()
        val host = AiAnalysisHost(minIntervalMs = 2_500L, economyIntervalMs = 7_000L, executorFactory = { Executor { it.run() } })
        host.attach(model)
        val m = metrics()
        host.submit(m, mem(), SectionType.VERSE, 1_000L, enabled = true, economy = false)
        assertEquals(1, model.calls)
        host.submit(m, mem(), SectionType.VERSE, 2_000L, enabled = true, economy = false)
        assertEquals("rate limited", 1, model.calls)
        host.submit(m, mem(), SectionType.VERSE, 3_600L, enabled = true, economy = false)
        assertEquals(2, model.calls)
        // Economy mode: the next call must wait the economy interval.
        host.submit(m, mem(), SectionType.VERSE, 3_700L, enabled = true, economy = true)
        assertEquals("economy spacing", 2, model.calls)
        host.submit(m, mem(), SectionType.VERSE, 10_600L, enabled = true, economy = true)
        assertEquals(3, model.calls)
        // Cached result of the last accepted call is fresh even when a request is skipped.
        assertNotNull(host.fresh(10_700L))
    }

    @Test fun modelErrorsAreContainedAndDspContinues() {
        val bad = FakeModel(fail = true)
        val host = AiAnalysisHost(executorFactory = { Executor { it.run() } })
        host.attach(bad)
        host.submit(metrics(), mem(), SectionType.VERSE, 1_000L, enabled = true, economy = false)
        assertEquals(1, bad.calls)
        assertEquals(AiAvailability.ERROR, host.state)
        assertNull(host.fresh(1_000L))
        // The DSP estimate remains valid, bounded and never claims a model.
        val u = MusicalUnderstandingEngine.estimate(metrics(), mem(), SectionType.VERSE)
        assertTrue(u.valid)
        assertNull(u.aiModel)
        assertEquals(7, u.hypotheses.size)
        assertEquals(1.0, u.hypotheses.sumOf { it.probability.toDouble() }, 1e-3)
        assertTrue(u.hypotheses.all { it.probability in 0f..MusicalUnderstanding.MAX_CONFIDENCE })
    }

    @Test fun asyncHypothesesAreFilteredAndBoundedWithTheDspEstimate() {
        val host = AiAnalysisHost(executorFactory = { Executor { it.run() } })
        host.attach(FakeModel(output = listOf(
            AtmosphereHypothesis(Atmosphere.WARM, 0.9f),
            AtmosphereHypothesis(Atmosphere.UNKNOWN, 0.8f),
            AtmosphereHypothesis(Atmosphere.AERIAL, Float.NaN),
            AtmosphereHypothesis(Atmosphere.INTENSE, 5f),
        )))
        host.submit(metrics(), mem(), SectionType.VERSE, 2_000L, enabled = true, economy = false)
        val fresh = host.fresh(2_100L)
        assertNotNull(fresh)
        // Only WARM (0.9) is valid: UNKNOWN, NaN and out-of-range (> 1) are rejected.
        assertEquals(1, fresh!!.hypotheses.size)
        val u = MusicalUnderstandingEngine.estimate(metrics(), mem(), SectionType.VERSE, aiHypotheses = fresh.hypotheses, aiLabel = fresh.modelLabel)
        assertEquals("FakeModel 1.0", u.aiModel)
        assertTrue(u.estimator.contains("hybride"))
        assertTrue(u.valid)
        assertEquals(1.0, u.hypotheses.sumOf { it.probability.toDouble() }, 1e-3)
        assertTrue(u.hypotheses.all { it.probability > 0f && it.probability <= MusicalUnderstanding.MAX_CONFIDENCE })
        assertTrue(u.confidence <= MusicalUnderstanding.MAX_CONFIDENCE)
        assertTrue(u.uncertainty in 0f..1f)
        // No hypotheses/label → the plain DSP label is kept (never a fake model claim).
        val plain = MusicalUnderstandingEngine.estimate(metrics(), mem(), SectionType.VERSE, aiHypotheses = emptyList(), aiLabel = null)
        assertNull(plain.aiModel)
        assertEquals(MusicalUnderstanding.ESTIMATOR_LABEL, plain.estimator)
    }

    @Test fun closeStopsTheHostAndDetachesTheModel() {
        val model = FakeModel()
        val host = AiAnalysisHost(executorFactory = { Executor { it.run() } })
        host.attach(model)
        host.close()
        assertEquals(AiAvailability.CLOSED, host.state)
        host.submit(metrics(), mem(), SectionType.VERSE, 1_000L, enabled = true, economy = false)
        assertEquals(0, model.calls)
        assertNull(host.fresh(1_000L))
    }

    @Test fun metricsSnapshotIsDetachedFromTheAudioThreadObject() {
        val a = metrics(rmsDb = -18f)
        val b = a.copy()
        a.rmsDb = -60f
        a.bandShareDb[0] = -77f
        assertEquals(-18f, b.rmsDb, 1e-6f)
        assertFalse(b.bandShareDb[0] == -77f)
        b.valid = false
        assertTrue(a.valid)
    }

    @Test fun smartConfigAiPreferencesRoundTripAndLegacyDefaults() {
        val cfg = SmartConfig(aiEnabled = false, aiEconomyMode = true)
        val decoded = ProfileCodec.decodeSmartStored(ProfileCodec.encodeSmart(cfg))
        assertNotNull(decoded)
        assertFalse(decoded!!.aiEnabled)
        assertTrue(decoded.aiEconomyMode)
        // Legacy stored configuration without the v0.10 fields: safe defaults (AI allowed, no economy).
        val root = JSONObject(ProfileCodec.encodeSmart(SmartConfig()))
        root.getJSONObject("smart").remove("aiEnabled")
        root.getJSONObject("smart").remove("aiEconomyMode")
        val legacy = ProfileCodec.decodeSmartStored(root.toString())
        assertNotNull(legacy)
        assertTrue(legacy!!.aiEnabled)
        assertFalse(legacy.aiEconomyMode)
    }
}
