package com.sonicsphere.core.smart

import com.sonicsphere.core.modes.ModeId
import com.sonicsphere.core.musicai.MusicAiEngine
import com.sonicsphere.core.musicai.MusicAiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

/**
 * JVM integration test (v0.16): SmartEngine feeds its 10 s ring to the asynchronous analyzer, uses a
 * real (fake on JVM) model result in the artistic understanding and publishes an atmosphere preview.
 * The real ONNX inference is exercised by the instrumented test on the emulator.
 */
class V016SmartMusicAiTest {

    private class FakeEngine : MusicAiEngine {
        private val names: List<String> = List(40) { "E$it" }.toMutableList().also { it[10] = "Contentment" } + listOf("Arousal", "Valence")
        override val label: String = "FakeCLAP2(test)"
        override val headNames: List<String> = names
        override val available: Boolean = true
        var calls = 0

        override fun predict(pcm48k: FloatArray): FloatArray {
            calls++
            val r = FloatArray(42) { 0.2f }
            r[10] = 3.5f          // Contentment
            r[40] = 4.0f          // Arousal
            r[41] = 1.2f          // Valence -> normalised 0.8
            return r
        }
    }

    private fun feed(engine: SmartEngine, seconds: Double) {
        val block = 256
        val l = FloatArray(block)
        val r = FloatArray(block)
        val total = (48000 * seconds).toInt()
        var sample = 0
        while (sample < total) {
            for (i in 0 until block) {
                val v = (0.25 * sin(2.0 * PI * 330.0 * (sample + i) / 48000.0)).toFloat()
                l[i] = v; r[i] = v
            }
            engine.analyze(l, r, block)
            sample += block
        }
    }

    private fun awaitMusicAi(engine: SmartEngine, timeoutMs: Long = 4000): MusicAiState {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            val s = engine.musicAi.state
            if (s == MusicAiState.READY && engine.musicAi.latest != null) return s
            if (s == MusicAiState.ERROR || s == MusicAiState.TIMEOUT) return s
            Thread.sleep(10)
        }
        return engine.musicAi.state
    }

    @Test
    fun smartEngineUsesModelResultAndPublishesAtmospherePreview() {
        val engine = SmartEngine(48000)
        val fake = FakeEngine()
        engine.musicAi.attach(fake)
        try {
            feed(engine, 10.5)
            assertTrue("anneau 10 s plein", engine.musicAiWindowReady)
            val snap = engine.audioSnapshot48k()
            assertEquals(480000, snap.size)
            assertTrue("le snapshot contient le signal", snap.maxOf { kotlin.math.abs(it) } > 0.2f)

            // First tick: submits the window (non-blocking) and commits a first decision without AI result.
            val d0 = engine.tick(1_000_000L)
            assertNull(d0.emotion)
            assertNotNull(d0.atmospherePlan)
            assertTrue(d0.atmospherePlan!!.targets.isEmpty())
            assertEquals(MusicAiState.READY, awaitMusicAi(engine))
            assertEquals(1, fake.calls)

            // Second tick: the fresh model result is consumed.
            val t0 = System.currentTimeMillis()
            val d1 = engine.tick(1_010_000L)
            assertTrue("tick non bloquant", System.currentTimeMillis() - t0 < 500)
            val em = d1.emotion
            assertNotNull("résultat IA local présent", em)
            assertEquals("Contentment", em!!.dominantMood)
            assertEquals(0.8f, em.valence, 1e-4f)
            assertEquals(0.8f, em.arousal, 1e-4f)
            assertEquals("FakeCLAP2(test)", em.modelLabel)

            // Artistic director receives the model result.
            assertTrue(d1.artistic.aiAvailable)
            assertTrue("modèle affiché : ${d1.artistic.estimator}", d1.artistic.estimator.contains("CLAP2-M + emotion42"))
            assertEquals("Contentment", d1.artistic.emotionMood)
            assertEquals(0.8f, d1.artistic.emotionValence, 1e-4f)
            assertTrue(d1.artistic.reason.contains("CLAP2-M"))

            // Atmosphere preview: real model → cue → conductor; never applied to audio.
            val plan = d1.atmospherePlan
            assertNotNull(plan)
            assertFalse(plan!!.appliedToAudio)
            assertTrue("le plan doit proposer une texture (phase=${plan.phase})", plan.targets.isNotEmpty())
            assertEquals("montee", plan.phase)
            assertEquals("air_sheen", plan.targets[0].id)
            assertTrue(plan.peakLevel > 0f && plan.peakLevel <= plan.maxBedLevel + 1e-5f)

            // The applied layers remain those of the v0.15 ArtisticDirector (atmosphere not wired).
            assertTrue(d1.artistic.layers.none { it.id.startsWith("atmo") })
            assertTrue(d1.profile in SmartConfig.DEFAULT_PROFILES)
        } finally {
            engine.musicAi.close()
        }
    }

    @Test
    fun withoutModelNoEmotionNoGuessAndExplicitState() {
        val engine = SmartEngine(48000)
        try {
            feed(engine, 10.5)
            engine.tick(1_000_000L)
            val d = engine.tick(1_010_000L)
            assertNull(d.emotion)
            assertEquals(MusicAiState.NO_ENGINE, engine.musicAi.state)
            assertNotNull(d.atmospherePlan)
            assertTrue(d.atmospherePlan!!.targets.isEmpty())
            assertEquals("abstention", d.atmospherePlan!!.phase)
            assertNull(d.artistic.emotionMood)
            assertTrue(d.artistic.emotionValence.isNaN())
            assertFalse(d.artistic.aiAvailable)
        } finally {
            engine.musicAi.close()
        }
    }

    @Test
    fun disabledAiRunsNoInferenceAndKeepsDspBehaviour() {
        val engine = SmartEngine(48000)
        val fake = FakeEngine()
        engine.musicAi.attach(fake)
        engine.updateConfig(engine.config.copy(aiEnabled = false))
        try {
            feed(engine, 10.5)
            engine.tick(1_000_000L)
            Thread.sleep(100)
            val d = engine.tick(1_010_000L)
            assertEquals(0, fake.calls)
            assertEquals(MusicAiState.DISABLED, engine.musicAi.state)
            assertNull(d.emotion)
            assertTrue(d.atmospherePlan!!.targets.isEmpty())
            assertTrue(d.profile in SmartConfig.DEFAULT_PROFILES)
            assertTrue(d.artistic.estimator.isNotBlank())
        } finally {
            engine.musicAi.close()
        }
    }

    @Test
    fun understandingUsesEmotionHypothesesWithinConfidenceCaps() {
        val m = AnalysisMetrics().apply {
            valid = true; rmsDb = -18f; peak = 0.7f; dynamicSpreadDb = 5f; lowRatio = 0.2f; midRatio = 0.5f
            highRatio = 0.1f; tempoConfidence = 0.5f; voiceScore = 0.1f; updatedAtMs = 1000L
        }
        val mem = MemorySnapshot()
        val hyps = listOf(AtmosphereHypothesis(Atmosphere.WARM, 0.6f), AtmosphereHypothesis(Atmosphere.INTIMATE, 0.2f))
        val without = MusicalUnderstandingEngine.estimate(m, mem, SectionType.UNKNOWN)
        val with = MusicalUnderstandingEngine.estimate(
            m, mem, SectionType.UNKNOWN,
            emotionHypotheses = hyps, emotionLabel = "CLAP2-M + emotion42",
        )
        assertNull(without.aiModel)
        assertEquals("CLAP2-M + emotion42", with.aiModel)
        assertTrue(with.estimator.contains("CLAP2-M + emotion42"))
        assertTrue(with.confidence <= MusicalUnderstanding.MAX_CONFIDENCE + 1e-6f)
        assertTrue(with.hypotheses.all { it.probability in 0f..1f && it.atmosphere != Atmosphere.UNKNOWN })
        assertTrue(with.valid)
        // Same estimator inputs without emotion hypotheses are unchanged (v0.15 non-regression).
        val again = MusicalUnderstandingEngine.estimate(m, mem, SectionType.UNKNOWN)
        assertEquals(without.hypotheses, again.hypotheses)
        assertEquals(without.confidence, again.confidence, 0f)
        assertEquals(without.summary, again.summary)
    }
}
