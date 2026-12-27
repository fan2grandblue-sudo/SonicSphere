package com.sonicsphere.core.smart

import com.sonicsphere.core.engine.AutomationStack
import com.sonicsphere.core.engine.EffectType
import com.sonicsphere.core.engine.EngineCore
import com.sonicsphere.core.engine.EngineParams
import com.sonicsphere.core.engine.LayerConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v0.9 ArtisticDirector JVM validation: probabilistic understanding (never certainties), sound
 * intention, non-preset effect combinations, safety caps, Voice Anchor, personality separation,
 * slow smoothing/hysteresis, invalid-analysis fallback, deliberate non-intervention, and DSP
 * audit of the generated stacks (pure JVM, synthetic signals — no Android, no listening test).
 */
class V090ArtisticDirectorTest {

    private companion object {
        const val SR = 48000
        val ALLOWED = setOf(
            EffectType.SPATIAL_3D, EffectType.IMMERSIVE, EffectType.REVERB, EffectType.HAAS_SPACE,
            EffectType.ORBIT_4D, EffectType.CROSSFEED, EffectType.VOCAL_CLARITY, EffectType.TREBLE_DETAIL,
            EffectType.BASS_ENHANCE,
        )
        val FORBIDDEN_IN_ART = setOf(
            EffectType.COMPRESSOR, EffectType.LOUDNESS_BALANCE, EffectType.NIGHT_MODE, EffectType.LIMITER,
            EffectType.STEREO_WIDENING, EffectType.ADAPTIVE, EffectType.ADAPTIVE_BASS, EffectType.CUSTOM_EQ,
            EffectType.ORBIT_8D, EffectType.LAYER_16D,
        )
    }

    // ------------------------------------------------------------------ helpers
    private fun metrics(
        rmsDb: Float = -20f,
        peak: Float = 0.5f,
        dynamicSpreadDb: Float = 6f,
        voiceScore: Float = 0f,
        lowRatio: Float = 0.25f,
        midRatio: Float = 0.50f,
        highRatio: Float = 0.25f,
        airRatio: Float = 0.02f,
        spectralCentroidHz: Float = 1500f,
        sideMidRatio: Float = 0.2f,
        percussiveness: Float = 0.2f,
        tempoConfidence: Float = 0.2f,
        tempoBpm: Float = 0f,
        fluxAverage: Float = 0.05f,
        silenceMs: Long = 0L,
        clipping: Boolean = false,
        voiceBandRatio: Float = 0.30f,
    ): AnalysisMetrics {
        val m = AnalysisMetrics()
        m.valid = true
        m.rmsDb = rmsDb
        m.peak = peak
        m.dynamicSpreadDb = dynamicSpreadDb
        m.voiceScore = voiceScore
        m.lowRatio = lowRatio
        m.midRatio = midRatio
        m.highRatio = highRatio
        m.airRatio = airRatio
        m.spectralCentroidHz = spectralCentroidHz
        m.sideMidRatio = sideMidRatio
        m.percussiveness = percussiveness
        m.tempoConfidence = tempoConfidence
        m.tempoBpm = tempoBpm
        m.fluxAverage = fluxAverage
        m.silenceMs = silenceMs
        m.clipping = clipping
        m.voiceBandRatio = voiceBandRatio
        return m
    }

    private fun mem(
        samples: Int = 40,
        energyTrendDb: Float = 0f,
        tension: Float = 0f,
        novelty: Float = 0f,
    ) = MemorySnapshot(samples = samples, energyTrendDb = energyTrendDb, tension = tension, novelty = novelty)

    private fun assertProbabilistic(u: MusicalUnderstanding, expectNoModel: Boolean = true) {
        assertEquals(7, u.hypotheses.size)
        val sum = u.hypotheses.sumOf { it.probability.toDouble() }
        assertEquals(1.0, sum, 1e-3)
        for (h in u.hypotheses) {
            assertTrue("probability bounded (${h.probability})", h.probability > 0f && h.probability <= MusicalUnderstanding.MAX_CONFIDENCE)
            assertFalse("no certainty", h.probability >= 0.95f)
        }
        val sorted = u.hypotheses.map { it.probability }
        assertEquals(sorted.sortedDescending(), sorted)
        assertTrue(u.confidence in 0f..MusicalUnderstanding.MAX_CONFIDENCE)
        assertTrue(u.uncertainty in 0f..1f)
        assertEquals(u.hypotheses, u.hypotheses.sortedByDescending { it.probability })
        if (expectNoModel) {
            assertEquals("AI must not be claimed", null, u.aiModel)
            assertTrue(u.estimator.contains("aucun modèle ML"))
        }
    }

    private fun richIntent() = ArtisticIntent(
        atmosphere = Atmosphere.EXPANSIVE, probability = 0.5f, confidence = 0.55f, uncertainty = 0.45f,
        proximity = 0.6f, depth = 0.9f, width = 0.85f, diffusion = 0.8f, ambience = 0.9f,
        envelopment = 0.9f, relief = 0.8f, textureAir = 0.6f, textureWarmth = 0.5f, dynamics = 0.6f,
        motion = 0.8f, motionSpeedHz = 0.09f, transitionMs = 5000, active = true, voiceAnchor = false,
    )

    private fun assertLayerCaps(layers: List<LayerConfig>) {
        var spatial = 0f
        for (l in layers) {
            assertTrue("layer ${l.id} must be allowed in the artistic stack (${l.type})", l.type in ALLOWED)
            assertFalse("forbidden effect ${l.type}", l.type in FORBIDDEN_IN_ART)
            assertTrue("mix finite and bounded (${l.mix})", l.mix.isFinite() && l.mix in 0f..1f)
            assertTrue("gain bounded", l.gainDb.isFinite() && l.gainDb in -24f..12f)
            for ((k, v) in l.params) assertTrue("param $k=$v must be finite", v.isFinite())
            when (l.type) {
                EffectType.SPATIAL_3D, EffectType.IMMERSIVE, EffectType.ORBIT_4D -> spatial += l.mix
                EffectType.REVERB -> assertTrue("reverb mix ≤ 10 % (${l.mix})", l.mix <= ArtisticDirector.MAX_REVERB_MIX + 1e-4f)
                EffectType.IMMERSIVE -> assertTrue("envelop mix ≤ 32 %", l.mix <= ArtisticDirector.MAX_ENVELOP_MIX + 1e-4f)
                EffectType.ORBIT_4D -> {
                    assertTrue("motion mix ≤ 18 %", l.mix <= ArtisticDirector.MAX_MOTION_MIX + 1e-4f)
                    assertTrue("speed ≤ 0.10 Hz", (l.params["speed"] ?: 0f) <= ArtisticDirector.MAX_MOTION_SPEED_HZ + 1e-4f)
                    assertTrue("speed > 0", (l.params["speed"] ?: 0f) > 0f)
                }
                EffectType.VOCAL_CLARITY -> assertTrue("presence ≤ 2.4 dB", (l.params["presence"] ?: 0f) <= ArtisticDirector.MAX_VOICE_PRESENCE_DB + 1e-3f)
                EffectType.TREBLE_DETAIL -> assertTrue("air ≤ 3 dB", (l.params["air"] ?: 0f) <= ArtisticDirector.MAX_AIR_DB + 1e-3f)
                EffectType.BASS_ENHANCE -> assertTrue("boost ≤ 3 dB", (l.params["boost"] ?: 0f) <= ArtisticDirector.MAX_WARMTH_DB + 1e-3f)
                else -> {}
            }
        }
        assertTrue("total spatial wet ≤ 0.85 ($spatial)", spatial <= ArtisticDirector.MAX_SPATIAL_MIX + 1e-4f)
    }

    // ------------------------------------------------------------------ Level B
    @Test fun understandingIsProbabilisticBoundedAndHonest() {
        val cases = listOf(
            metrics() to mem(),
            metrics(rmsDb = -18f, dynamicSpreadDb = 10f, percussiveness = 0.8f, tempoConfidence = 0.8f) to mem(tension = 0.7f, novelty = 0.4f),
            metrics(voiceScore = 0.9f, voiceBandRatio = 0.6f, rmsDb = -28f, sideMidRatio = 0.05f, spectralCentroidHz = 900f, airRatio = 0.005f) to mem(novelty = 0.1f),
        )
        for ((m, me) in cases) {
            val u = MusicalUnderstandingEngine.estimate(m, me, SectionType.VERSE)
            assertTrue(u.valid)
            assertProbabilistic(u)
            assertNotNull(u.summary)
            assertTrue(u.summary.startsWith("Hypothèses"))
        }
        // Invalid or silent material never invents an atmosphere.
        val invalid = MusicalUnderstandingEngine.estimate(AnalysisMetrics(), mem(), SectionType.UNKNOWN)
        assertFalse(invalid.valid)
        assertEquals(Atmosphere.UNKNOWN, invalid.top.atmosphere)
        assertEquals(0f, invalid.confidence, 1e-6f)
        val silent = MusicalUnderstandingEngine.estimate(metrics(silenceMs = 2500L, rmsDb = -80f), mem(), SectionType.UNKNOWN)
        assertFalse(silent.valid)
        assertEquals(Atmosphere.UNKNOWN, silent.top.atmosphere)
        // Little evidence lowers confidence and raises uncertainty.
        val many = MusicalUnderstandingEngine.estimate(metrics(rmsDb = -18f, percussiveness = 0.8f, tempoConfidence = 0.8f), mem(samples = 60, novelty = 0.3f), SectionType.CLIMAX)
        val few = MusicalUnderstandingEngine.estimate(metrics(rmsDb = -18f, percussiveness = 0.8f, tempoConfidence = 0.8f), mem(samples = 0, novelty = 0.3f), SectionType.CLIMAX)
        assertTrue(few.confidence < many.confidence)
        assertTrue(few.uncertainty >= many.uncertainty)
        // An optional ML model is additive and still bounded by the tempering.
        val fake = object : AiMusicModel {
            override val name = "FakeModel"; override val version = "1"
            override fun isAvailable() = true
            override fun infer(audio: FloatArray, sampleRate: Int, features: AnalysisMetrics, memory: MemorySnapshot, section: SectionType) =
                listOf(AtmosphereHypothesis(Atmosphere.WARM, 1f))
        }
        val withModel = MusicalUnderstandingEngine.estimate(metrics(), mem(), SectionType.VERSE, fake)
        assertProbabilistic(withModel, expectNoModel = false)
        assertEquals("FakeModel 1", withModel.aiModel)
    }

    @Test fun atmospheresFollowMusicalSignals() {
        fun top(m: AnalysisMetrics, me: MemorySnapshot, s: SectionType) = MusicalUnderstandingEngine.estimate(m, me, s).top.atmosphere

        // Calm, low, smooth pad → contemplative.
        assertEquals(Atmosphere.CONTEMPLATIVE, top(
            metrics(rmsDb = -27f, fluxAverage = 0.02f, dynamicSpreadDb = 5f, percussiveness = 0.05f, airRatio = 0.005f, spectralCentroidHz = 600f, sideMidRatio = 0.15f, tempoConfidence = 0.1f),
            mem(samples = 60), SectionType.VERSE,
        ))
        // Bright, airy, no bass, soft transients → aerial.
        assertEquals(Atmosphere.AERIAL, top(
            metrics(rmsDb = -24f, airRatio = 0.14f, spectralCentroidHz = 3200f, lowRatio = 0.05f, percussiveness = 0.1f, sideMidRatio = 0.5f, tempoConfidence = 0.1f, highRatio = 0.45f, midRatio = 0.5f),
            mem(samples = 60), SectionType.BREAK,
        ))
        // Loud, percussive, rhythmic climax → intense.
        assertEquals(Atmosphere.INTENSE, top(
            metrics(rmsDb = -10f, percussiveness = 0.85f, tempoConfidence = 0.85f, tempoBpm = 128f, dynamicSpreadDb = 5f, airRatio = 0.05f, lowRatio = 0.35f, sideMidRatio = 0.2f),
            mem(samples = 60, novelty = 0.5f), SectionType.CLIMAX,
        ))
        // Loud, wide, dynamic, rising build-up → expansive.
        assertEquals(Atmosphere.EXPANSIVE, top(
            metrics(rmsDb = -14f, dynamicSpreadDb = 11f, percussiveness = 0.3f, sideMidRatio = 0.55f, tempoConfidence = 0.25f, airRatio = 0.04f, lowRatio = 0.25f),
            mem(samples = 60, energyTrendDb = 5f, tension = 0.75f), SectionType.BUILD,
        ))
        // Quiet, close, voice-dominant verse → intimate.
        assertEquals(Atmosphere.INTIMATE, top(
            metrics(rmsDb = -28f, voiceScore = 0.9f, voiceBandRatio = 0.62f, sideMidRatio = 0.08f, spectralCentroidHz = 900f, airRatio = 0.004f, percussiveness = 0.08f, dynamicSpreadDb = 5f, lowRatio = 0.18f),
            mem(samples = 60, novelty = 0.1f), SectionType.VERSE,
        ))
    }

    // ------------------------------------------------------------------ Level C
    @Test fun directorBuildsBoundedNonPresetCombinations() {
        val layers = ArtisticDirector.buildLayers(SmartPersonality.IMMERSIVE, richIntent(), lowRatio = 0.15f)
        val ids = layers.map { it.id }
        assertTrue("should combine many effects: $ids", layers.size >= 6)
        assertTrue(ids.containsAll(listOf("art_space", "art_envelop", "art_ambience", "art_relief", "art_motion", "art_air", "art_warmth")))
        assertLayerCaps(layers)
        assertTrue(layers.first { it.id == "art_motion" }.params["speed"]!! in 0.02f..ArtisticDirector.MAX_MOTION_SPEED_HZ)
        // Warmth layer is skipped when the material already has enough bass.
        val bassy = ArtisticDirector.buildLayers(SmartPersonality.IMMERSIVE, richIntent(), lowRatio = 0.5f)
        assertTrue(bassy.none { it.id == "art_warmth" })
        assertLayerCaps(bassy)
        // Different contexts produce different effect sets (not one fixed preset).
        val calmVoice = metrics(rmsDb = -28f, voiceScore = 0.9f, voiceBandRatio = 0.62f, sideMidRatio = 0.08f, spectralCentroidHz = 900f, airRatio = 0.004f, percussiveness = 0.08f, lowRatio = 0.15f)
        val uVoice = MusicalUnderstandingEngine.estimate(calmVoice, mem(samples = 60, novelty = 0.1f), SectionType.VERSE)
        val rawVoice = ArtisticDirector.compose(calmVoice, mem(samples = 60, novelty = 0.1f), SectionType.VERSE, uVoice, SmartPersonality.IMMERSIVE, voiceAnchor = true, intervene = true)
        val voiceLayers = ArtisticDirector.buildLayers(SmartPersonality.IMMERSIVE, rawVoice.copy(voiceAnchor = true), lowRatio = 0.15f)
        assertLayerCaps(voiceLayers)
        assertTrue("voice protection layer", voiceLayers.any { it.type == EffectType.VOCAL_CLARITY })
        assertTrue("no orbit under Voice Anchor", voiceLayers.none { it.type == EffectType.ORBIT_4D })
        val intense = metrics(rmsDb = -10f, percussiveness = 0.85f, tempoConfidence = 0.85f, dynamicSpreadDb = 6f, lowRatio = 0.3f, sideMidRatio = 0.35f, fluxAverage = 0.08f)
        val uIntense = MusicalUnderstandingEngine.estimate(intense, mem(samples = 60, novelty = 0.5f, tension = 0.5f), SectionType.CLIMAX)
        val rawIntense = ArtisticDirector.compose(intense, mem(samples = 60, novelty = 0.5f, tension = 0.5f), SectionType.CLIMAX, uIntense, SmartPersonality.IMMERSIVE, voiceAnchor = false, intervene = true)
        val intenseLayers = ArtisticDirector.buildLayers(SmartPersonality.IMMERSIVE, rawIntense, lowRatio = 0.3f)
        assertLayerCaps(intenseLayers)
        assertNotEquals(voiceLayers.map { it.type }.toSet(), intenseLayers.map { it.type }.toSet())
        // Composed raw intention is bounded and coherent.
        val art = ArtisticDirector.compose(intense, mem(samples = 60, novelty = 0.5f, tension = 0.5f), SectionType.CLIMAX, uIntense, SmartPersonality.IMMERSIVE, false, true)
        assertTrue(art.active)
        assertEquals(MusicalUnderstanding.ESTIMATOR_LABEL, art.estimator)
        assertFalse(art.aiAvailable)
        assertTrue(art.hypotheses.isNotEmpty())
        for (v in listOf(art.proximity, art.depth, art.width, art.diffusion, art.ambience, art.envelopment, art.relief, art.textureAir, art.textureWarmth, art.dynamics, art.motion)) {
            assertTrue("target bounded ($v)", v.isFinite() && v in 0f..1f)
        }
    }

    @Test fun voiceAnchorProtectsVoiceAndSuspendsMotion() {
        val m = metrics(rmsDb = -24f, voiceScore = 0.9f, voiceBandRatio = 0.6f, sideMidRatio = 0.35f, dynamicSpreadDb = 8f, percussiveness = 0.2f, lowRatio = 0.2f)
        val me = mem(samples = 60, tension = 0.4f, novelty = 0.25f)
        val u = MusicalUnderstandingEngine.estimate(m, me, SectionType.VERSE)
        val free = ArtisticDirector.compose(m, me, SectionType.VERSE, u, SmartPersonality.IMMERSIVE, voiceAnchor = false, intervene = true)
        val anchored = ArtisticDirector.compose(m, me, SectionType.VERSE, u, SmartPersonality.IMMERSIVE, voiceAnchor = true, intervene = true)
        assertTrue(anchored.width < free.width)
        assertTrue(anchored.ambience < free.ambience)
        assertTrue(anchored.envelopment < free.envelopment)
        assertEquals(0f, anchored.motion, 1e-6f)
        assertEquals(0f, anchored.motionSpeedHz, 1e-6f)
        assertTrue(anchored.voiceAnchor)
        val layers = ArtisticDirector.buildLayers(SmartPersonality.IMMERSIVE, anchored, lowRatio = 0.2f)
        assertLayerCaps(layers)
        assertTrue(layers.none { it.type == EffectType.ORBIT_4D })
        assertTrue(layers.none { it.type == EffectType.TREBLE_DETAIL })
        val voice = layers.firstOrNull { it.type == EffectType.VOCAL_CLARITY }
        assertNotNull("voice preservation layer expected", voice)
        assertTrue((voice!!.params["presence"] ?: 0f) <= ArtisticDirector.MAX_VOICE_PRESENCE_DB + 1e-3f)
        assertTrue(voice.mix <= 0.35f + 1e-4f)
    }

    @Test fun clippingReducesInterventionAndNeverAggravates() {
        val m = metrics(rmsDb = -12f, peak = 1.0f, clipping = true, percussiveness = 0.6f, dynamicSpreadDb = 6f, airRatio = 0.08f, lowRatio = 0.15f)
        val me = mem(samples = 60, tension = 0.6f)
        val u = MusicalUnderstandingEngine.estimate(m, me, SectionType.CLIMAX)
        val art = ArtisticDirector.compose(m, me, SectionType.CLIMAX, u, SmartPersonality.IMMERSIVE, voiceAnchor = false, intervene = true)
        assertTrue(art.clipping)
        assertFalse(art.active)
        assertEquals(0f, art.motion, 1e-6f)
        assertTrue(art.reason.contains("crêtes"))
        val cleanMetrics = metrics(rmsDb = -12f, peak = 0.6f, clipping = false, percussiveness = 0.6f, dynamicSpreadDb = 6f, airRatio = 0.08f, lowRatio = 0.15f)
        val clean = ArtisticDirector.compose(cleanMetrics, me, SectionType.CLIMAX, u, SmartPersonality.IMMERSIVE, false, true)
        assertTrue(art.depth < clean.depth && art.width < clean.width && art.ambience < clean.ambience && art.envelopment < clean.envelopment)
        val layers = ArtisticDirector.buildLayers(SmartPersonality.IMMERSIVE, art.copy(ambience = 0.9f, textureAir = 0.9f, textureWarmth = 0.9f, proximity = 0.9f, relief = 0.9f, envelopment = 0.9f, motion = 0.9f), lowRatio = 0.1f)
        assertLayerCaps(layers)
        assertTrue(layers.none { it.type == EffectType.TREBLE_DETAIL })
        assertTrue(layers.none { it.type == EffectType.BASS_ENHANCE })
        assertTrue(layers.none { it.type == EffectType.HAAS_SPACE })
        assertTrue(layers.none { it.type == EffectType.CROSSFEED })
    }

    @Test fun balancedIsSubtleFaithfulAndClearlyDistinctFromImmersive() {
        val m = metrics(rmsDb = -16f, dynamicSpreadDb = 10f, percussiveness = 0.5f, sideMidRatio = 0.45f, tempoConfidence = 0.5f, lowRatio = 0.25f, airRatio = 0.05f)
        val me = mem(samples = 60, tension = 0.5f, energyTrendDb = 3f, novelty = 0.3f)
        val u = MusicalUnderstandingEngine.estimate(m, me, SectionType.BUILD)
        val imm = ArtisticDirector.compose(m, me, SectionType.BUILD, u, SmartPersonality.IMMERSIVE, voiceAnchor = false, intervene = true)
        val bal = ArtisticDirector.compose(m, me, SectionType.BUILD, u, SmartPersonality.BALANCED, voiceAnchor = false, intervene = true)
        val big = maxOf(imm.depth, imm.width, imm.diffusion, imm.ambience, imm.envelopment, imm.relief, imm.textureAir, imm.textureWarmth)
        val small = maxOf(bal.depth, bal.width, bal.diffusion, bal.ambience, bal.envelopment, bal.relief, bal.textureAir, bal.textureWarmth)
        assertTrue("Balanced must stay much smaller than Immersive ($small vs $big)", small < big * 0.6f)
        assertEquals(0f, bal.motion, 1e-6f)
        assertEquals(0f, bal.motionSpeedHz, 1e-6f)
        assertTrue(bal.transitionMs > imm.transitionMs)
        val balLayers = ArtisticDirector.buildLayers(SmartPersonality.BALANCED, bal, lowRatio = 0.25f)
        assertTrue(balLayers.all { it.type == EffectType.SPATIAL_3D || it.type == EffectType.REVERB })
        for (l in balLayers) {
            if (l.type == EffectType.SPATIAL_3D) assertTrue(l.mix <= 0.12f + 1e-4f)
            if (l.type == EffectType.REVERB) assertTrue(l.mix <= 0.03f + 1e-4f)
        }
        val immLayers = ArtisticDirector.buildLayers(SmartPersonality.IMMERSIVE, imm, lowRatio = 0.25f)
        assertLayerCaps(immLayers)
        assertTrue(immLayers.sumOf { it.mix.toDouble() } > balLayers.sumOf { it.mix.toDouble() })
        // Balanced with extreme intent still never emits motion, crossfeed, tone shaping or big wet.
        val extreme = richIntent()
        val balExtreme = ArtisticDirector.buildLayers(SmartPersonality.BALANCED, extreme, lowRatio = 0.1f)
        assertTrue(balExtreme.all { it.type == EffectType.SPATIAL_3D || it.type == EffectType.REVERB })
        assertTrue(balExtreme.all { it.mix <= 0.12f + 1e-4f })
    }

    @Test fun directorCanDeliberatelyDoNothing() {
        val m = metrics(rmsDb = -24f, dynamicSpreadDb = 5f, voiceScore = 0.3f, percussiveness = 0.1f, lowRatio = 0.25f, sideMidRatio = 0.2f)
        val me = mem(samples = 80, energyTrendDb = 0.2f, tension = 0.05f, novelty = 0.03f)
        val u = MusicalUnderstandingEngine.estimate(m, me, SectionType.VERSE)
        val art = ArtisticDirector.compose(m, me, SectionType.VERSE, u, SmartPersonality.IMMERSIVE, voiceAnchor = false, intervene = false)
        assertFalse(art.active)
        assertFalse(art.held)
        assertTrue(art.reason.contains("ne rien modifier") || art.reason.contains("aucune nouvelle intervention"))
        val layers = ArtisticDirector.buildLayers(SmartPersonality.IMMERSIVE, art, lowRatio = 0.25f)
        assertLayerCaps(layers)
        // Low-confidence reading also refrains from intervening.
        val lowConf = ArtisticDirector.compose(
            m, mem(samples = 0, energyTrendDb = 0f, tension = 0f, novelty = 0f), SectionType.UNKNOWN,
            MusicalUnderstanding(hypsFlat(), confidence = 0.20f, uncertainty = 0.9f, valid = true, summary = "incertain"),
            SmartPersonality.IMMERSIVE, voiceAnchor = false, intervene = true,
        )
        assertFalse(lowConf.active)
        assertTrue(lowConf.reason.contains("incertaine") || lowConf.reason.contains("ne rien") || lowConf.reason.contains("aucune"))
        // State: a non-active intention does not move targets (only a 1.5 % settling drift per tick).
        val state = ArtisticState()
        var t = 1_000L
        val active = richIntent().copy(hypotheses = hypsFlat())
        repeat(60) { t += 50; state.step(active, t, SmartPersonality.IMMERSIVE, 0.2f) }
        val before = state.value
        val passive = active.copy(active = false, reason = "passage stable : le directeur choisit de ne rien modifier")
        var last = before
        var prevTickDepth = before.depth
        repeat(60) {
            t += 50
            last = state.step(passive, t, SmartPersonality.IMMERSIVE, 0.2f)
            assertTrue("non-intervention must not jump", abs(last.depth - prevTickDepth) <= 0.006f + 1e-4f)
            assertTrue("non-intervention holds or settles, never chases the raw target", last.depth <= prevTickDepth + 1e-5f)
            prevTickDepth = last.depth
        }
        assertTrue(last.depth < before.depth)
        for (l in last.layers) {
            val b = before.layers.firstOrNull { it.id == l.id }
            assertTrue("non-intervention must not add wet", b == null || l.mix <= b.mix + 1e-3f)
        }
    }

    private fun hypsFlat() = listOf(
        AtmosphereHypothesis(Atmosphere.CONTEMPLATIVE, 0.2f), AtmosphereHypothesis(Atmosphere.INTIMATE, 0.2f),
        AtmosphereHypothesis(Atmosphere.AERIAL, 0.2f), AtmosphereHypothesis(Atmosphere.EXPANSIVE, 0.2f),
    )

    // ------------------------------------------------------------------ Level D
    @Test fun smoothingIsSlowContinuousAndHysteretic() {
        val state = ArtisticState()
        var t = 1_000L
        val raw = richIntent()
        var prev = state.value
        var maxStep = 0f
        var sawSpace = false
        var prevDepth = 0f
        repeat(400) { // 20 s at 20 Hz
            t += 50
            val cur = state.step(raw, t, SmartPersonality.IMMERSIVE, 0.2f)
            maxStep = maxOf(maxStep, abs(cur.depth - prev.depth), abs(cur.width - prev.width), abs(cur.ambience - prev.ambience), abs(cur.motion - prev.motion), abs(cur.envelopment - prev.envelopment))
            assertTrue("depth must not decrease while target is high", cur.depth >= prevDepth - 1e-5f)
            prevDepth = cur.depth
            if (cur.layers.any { it.id == "art_space" }) sawSpace = true
            prev = cur
        }
        assertTrue("slew rate limited (max step $maxStep)", maxStep <= 0.12f * 0.05f + 1e-4f)
        assertTrue("layers must appear progressively", sawSpace)
        assertTrue(prev.depth in 0.85f..0.91f)
        assertLayerCaps(prev.layers)

        // Rapidly alternating targets can never produce a jump.
        var altPrev = prev
        repeat(200) { i ->
            t += 50
            val target = if (i % 2 == 0) richIntent().copy(depth = 0f, width = 0f, ambience = 0f) else richIntent().copy(depth = 1f, width = 1f, ambience = 1f)
            val cur = state.step(target, t, SmartPersonality.IMMERSIVE, 0.2f)
            assertTrue(abs(cur.depth - altPrev.depth) <= 0.006f + 1e-4f)
            assertTrue(abs(cur.ambience - altPrev.ambience) <= 0.12f * 0.65f * 0.05f + 1e-4f)
            altPrev = cur
        }

        // Hysteresis: after activation the SPATIAL layer stays on between off (0.07) and on (0.12).
        val h = ArtisticState()
        var ht = 1_000L
        val on = richIntent().copy(depth = 0.4f, width = 0.4f, motion = 0f, motionSpeedHz = 0f)
        repeat(120) { ht += 50; h.step(on, ht, SmartPersonality.IMMERSIVE, 0.2f) }
        assertTrue("art_space on at high level", h.value.layers.any { it.id == "art_space" })
        val middle = richIntent().copy(depth = 0.09f, width = 0.09f, motion = 0f, motionSpeedHz = 0f)
        repeat(140) { ht += 50; h.step(middle, ht, SmartPersonality.IMMERSIVE, 0.2f) }
        val depthW = 0.55f * h.value.depth + 0.45f * h.value.width
        assertTrue("state settled between on/off thresholds ($depthW)", depthW in 0.075f..0.115f)
        assertTrue("hysteresis keeps the layer on between thresholds", h.value.layers.any { it.id == "art_space" })
        val below = richIntent().copy(depth = 0.03f, width = 0.03f, motion = 0f, motionSpeedHz = 0f)
        repeat(140) { ht += 50; h.step(below, ht, SmartPersonality.IMMERSIVE, 0.2f) }
        assertTrue("layer released below the off threshold", h.value.layers.none { it.id == "art_space" })

        // Silence: targets return smoothly to zero and every layer disappears.
        repeat(500) { t += 50; state.step(ArtisticIntent(silent = true, active = false, reason = "silence"), t, SmartPersonality.IMMERSIVE, 0.2f) }
        val end = state.value
        assertTrue(end.depth < 0.02f && end.width < 0.02f && end.ambience < 0.02f && end.motion < 0.02f)
        assertTrue("all layers released on silence", end.layers.isEmpty())
        assertFalse(end.active)
    }

    @Test fun invalidAnalysisFallsBackToPreviousConfiguration() {
        val state = ArtisticState()
        var t = 1_000L
        val raw = richIntent()
        repeat(200) { t += 50; state.step(raw, t, SmartPersonality.IMMERSIVE, 0.2f) }
        val before = state.value
        assertTrue(before.layers.isNotEmpty())
        val held = state.hold()
        assertTrue(held.held)
        assertFalse(held.active)
        assertEquals(before.layers, held.layers)
        assertEquals(before.depth, held.depth, 1e-6f)
        assertEquals(before.ambience, held.ambience, 1e-6f)
        assertEquals(held, state.value)
        // A held raw intention is ignored by step (no movement).
        val after = state.step(ArtisticIntent(held = true, depth = 0f), t + 50, SmartPersonality.IMMERSIVE, 0.2f)
        assertEquals(held, after)
        // compose with invalid understanding never claims an atmosphere nor an intervention.
        val inv = ArtisticDirector.compose(metrics(), mem(), SectionType.UNKNOWN, MusicalUnderstanding.INVALID, SmartPersonality.IMMERSIVE, false, true)
        assertFalse(inv.active)
        assertEquals(Atmosphere.UNKNOWN, inv.atmosphere)
        assertTrue(inv.reason.contains("précédente conservée"))
    }

    @Test fun smartEngineIntegratesDirectorSafelyAndFallsBack() {
        val e = SmartEngine(SR)
        e.updateConfig(e.config.copy(personality = SmartPersonality.IMMERSIVE))
        var now = 1_000L
        val l = FloatArray(512); val r = FloatArray(512)
        fun feed(engine: SmartEngine, blocks: Int, amp: Float, kind: Int) {
            for (b in 0 until blocks) {
                val base = (b * 512)
                for (i in 0 until 512) {
                    val tt = (base + i) / SR.toFloat()
                    if (kind == 1) { // loud, bass-heavy, rhythmic 120 BPM material
                        val beat = tt % 0.5f
                        val kickEnv = if (beat < 0.14f) kotlin.math.exp(-(beat / 0.05f)) else 0f
                        val kick = kickEnv * sin(2f * PI.toFloat() * (55f + 55f * kotlin.math.exp(-beat * 28f)) * beat)
                        l[i] = amp * (0.95f * kick + 0.35f * sin(2f * PI.toFloat() * 80f * tt) + 0.18f * sin(2f * PI.toFloat() * 300f * tt) + 0.06f * sin(2f * PI.toFloat() * 2500f * tt))
                        r[i] = amp * (0.95f * kick + 0.35f * sin(2f * PI.toFloat() * 80f * tt + 0.3f) + 0.18f * sin(2f * PI.toFloat() * 430f * tt) + 0.06f * sin(2f * PI.toFloat() * 3000f * tt))
                    } else {
                        l[i] = amp * sin(2f * PI.toFloat() * 220f * tt)
                        r[i] = l[i]
                    }
                }
                engine.analyze(l, r, 512)
            }
        }
        var sawLayers = false
        var lastValid: SmartDecision? = null
        repeat(60) {
            feed(e, 12, 0.65f, 1)
            now += 400
            val d = e.tick(now)
            assertTrue(d.artistic.confidence in 0f..MusicalUnderstanding.MAX_CONFIDENCE)
            assertTrue(d.artistic.uncertainty in 0f..1f)
            assertFalse("no ML model may be claimed", d.artistic.aiAvailable)
            assertEquals(MusicalUnderstanding.ESTIMATOR_LABEL, d.artistic.estimator)
            for (v in listOf(d.artistic.proximity, d.artistic.depth, d.artistic.width, d.artistic.diffusion, d.artistic.ambience, d.artistic.envelopment, d.artistic.relief, d.artistic.textureAir, d.artistic.textureWarmth, d.artistic.dynamics, d.artistic.motion)) {
                assertTrue("bounded $v", v.isFinite() && v in 0f..1f)
            }
            if (d.metrics.valid) {
                assertLayerCaps(d.artistic.layers)
                if (d.artistic.layers.isNotEmpty()) sawLayers = true
                assertTrue(d.artistic.layers.none { it.id.startsWith("quick_") })
                lastValid = d
            }
        }
        assertTrue("artistic layers should be built on energetic material", sawLayers)
        val previousArt = e.artistic
        // Invalid analysis: previous artistic configuration is held, not zeroed or invented.
        e.resetAnalysis()
        now += 400
        val invalid = e.tick(now)
        assertFalse(invalid.metrics.valid)
        assertTrue(invalid.artistic.held)
        assertFalse(invalid.artistic.active)
        assertEquals(previousArt.layers, e.artistic.layers)
        assertEquals(previousArt.depth, e.artistic.depth, 1e-6f)
        // Reset clears everything.
        e.reset()
        assertEquals(ArtisticIntent.NEUTRAL, e.artistic)
        assertNotNull(lastValid)

        // Balanced: never theatrical layers, never motion.
        val b = SmartEngine(SR)
        b.updateConfig(b.config.copy(personality = SmartPersonality.BALANCED))
        var bt = 1_000L
        repeat(40) {
            feed(b, 12, 0.65f, 1)
            bt += 400
            val d = b.tick(bt)
            assertEquals(0f, d.artistic.motion, 1e-6f)
            assertEquals(0f, d.artistic.motionSpeedHz, 1e-6f)
            for (l in d.artistic.layers) {
                assertTrue("Balanced layer ${l.type}", l.type == EffectType.SPATIAL_3D || l.type == EffectType.REVERB)
                assertTrue("Balanced wet stays tiny (${l.mix})", l.mix <= 0.12f + 1e-4f)
            }
        }
        // Switching personality goes through step() and never throws.
        b.updateConfig(b.config.copy(personality = SmartPersonality.IMMERSIVE))
        feed(b, 12, 0.4f, 2); bt += 400
        val switched = b.tick(bt)
        assertTrue(switched.artistic.reason.isNotBlank())
    }

    @Test fun automationPlanKeepsQuickControlsBypassAndFreezesMotion() {
        val art = ArtisticDirector.buildLayers(SmartPersonality.IMMERSIVE, richIntent(), lowRatio = 0.15f)
        val plan = AutomationStack.artisticPlan(
            art, "SMART Immersive · Ample / expansive", freezeMotion = false, bypass = false,
            bassDb = 3f, clarity = 0.4f, space = 0.5f, decisionIntensity = 0.8f, masterIntensity = 1f,
        )
        val ids = plan.layers.map { it.id }
        assertTrue(ids.containsAll(listOf("quick_bass", "quick_clarity", "quick_space")))
        assertEquals(ids.size, ids.distinct().size)
        assertTrue(art.none { it.id.startsWith("quick_") })
        assertEquals("SMART Immersive · Ample / expansive", plan.label)
        assertFalse(plan.bypass)
        // Decision intensity scales the engine layers, never above the user-facing stack.
        for (i in plan.layers.indices) {
            assertTrue(plan.engineLayers[i].mix <= plan.layers[i].mix + 1e-4f)
            assertEquals(plan.layers[i].mix * 0.8f, plan.engineLayers[i].mix, 1e-3f)
        }
        // Frozen motion (silence) zeroes the orbit speed of the engine layers.
        val frozen = AutomationStack.artisticPlan(art, "x", freezeMotion = true, bypass = true, 0f, 0f, 0f, 0.8f, 1f)
        assertTrue(frozen.bypass)
        for (l in frozen.layers + frozen.engineLayers) {
            if (l.type == EffectType.ORBIT_4D || l.type == EffectType.ORBIT_8D || l.type == EffectType.LAYER_16D) {
                assertEquals(0f, l.params["speed"] ?: 0f, 1e-6f)
                assertEquals(0f, l.params["rhythm"] ?: 0f, 1e-6f)
            }
        }
        // High master intensity: the engine layers are compensated so final wet = mix × decisionIntensity.
        val high = AutomationStack.artisticPlan(art, "x", false, false, 0f, 0f, 0f, 0.8f, 1.5f)
        for (i in art.indices) assertEquals(art[i].mix * (0.8f / 1.5f), high.engineLayers[i].mix, 1e-3f)
        // No quick layers → stack equals the director layers.
        val bare = AutomationStack.artisticPlan(art, "x", false, false, 0f, 0f, 0f, 1f, 1f)
        assertEquals(art.map { it.id }, bare.layers.map { it.id })
    }

    @Test fun robustToDegenerateInputsAndNaNs() {
        val bad = metrics(
            rmsDb = Float.NaN, peak = Float.NaN, dynamicSpreadDb = Float.NaN, voiceScore = Float.NaN,
            lowRatio = Float.NaN, midRatio = Float.NaN, highRatio = Float.NaN, airRatio = Float.NaN,
            spectralCentroidHz = Float.NaN, sideMidRatio = Float.NaN, percussiveness = Float.NaN,
        )
        val u = MusicalUnderstandingEngine.estimate(bad, mem(samples = 10), SectionType.UNKNOWN)
        assertTrue("hypotheses remain bounded even with NaN metrics", u.hypotheses.all { it.probability.isFinite() && it.probability in 0f..1f })
        val art = ArtisticDirector.compose(bad, mem(samples = 10), SectionType.UNKNOWN, u, SmartPersonality.IMMERSIVE, false, true)
        for (v in listOf(art.depth, art.width, art.ambience, art.envelopment, art.relief, art.motion, art.motionSpeedHz, art.dynamics, art.textureAir, art.textureWarmth, art.proximity, art.diffusion)) {
            assertTrue("compose must clamp NaN ($v)", v.isFinite() && v >= 0f)
        }
        // Huge time jumps are clamped (dt ≤ 0.25 s): no jump in the smoothed state.
        val state = ArtisticState()
        state.step(richIntent(), 1_000L, SmartPersonality.IMMERSIVE, 0.2f)
        val before = state.value
        val after = state.step(richIntent(), 10_000_000L, SmartPersonality.IMMERSIVE, 0.2f)
        assertTrue(abs(after.depth - before.depth) <= 0.12f * 0.25f + 1e-4f)
        // NaN targets injected directly never produce invalid layer parameters.
        val nanIntent = richIntent().copy(depth = Float.NaN, width = Float.NaN, ambience = Float.NaN, motion = Float.NaN, motionSpeedHz = Float.NaN)
        val layers = ArtisticDirector.buildLayers(SmartPersonality.IMMERSIVE, nanIntent, lowRatio = Float.NaN)
        assertLayerCaps(layers)
    }

    // ------------------------------------------------------------------ DSP audit
    private fun renderArt(layers: List<LayerConfig>, mono: Boolean, amp: Float, fL: Float, fR: Float, master: Float, blocks: Int = 140): Triple<FloatArray, FloatArray, Array<FloatArray>> {
        val e = EngineCore(SR, 256)
        e.setParams(EngineParams(layers = layers, bypass = false, limiterCeiling = 0.97f, masterIntensity = master))
        val inL = FloatArray(256); val inR = FloatArray(256); val outL = FloatArray(256); val outR = FloatArray(256)
        val n = 256 * (blocks - 40)
        val recL = FloatArray(n); val recR = FloatArray(n)
        val raw = arrayOf(FloatArray(256 * blocks), FloatArray(256 * blocks))
        for (b in 0 until blocks) {
            for (i in 0 until 256) {
                val t = (b * 256 + i) / SR.toFloat()
                inL[i] = amp * sin(2f * PI.toFloat() * fL * t)
                inR[i] = if (mono) inL[i] else amp * sin(2f * PI.toFloat() * fR * t)
                raw[0][b * 256 + i] = inL[i]; raw[1][b * 256 + i] = inR[i]
            }
            e.render(inL, inR, outL, outR, 256)
            if (b >= 40) {
                System.arraycopy(outL, 0, recL, (b - 40) * 256, 256)
                System.arraycopy(outR, 0, recR, (b - 40) * 256, 256)
            }
        }
        return Triple(recL, recR, raw)
    }

    private fun rms(a: FloatArray): Float { var s = 0.0; for (v in a) s += v.toDouble() * v; return sqrt(s / a.size).toFloat() }
    private fun peak(a: FloatArray, b: FloatArray): Float { var p = 0f; for (v in a) p = maxOf(p, abs(v)); for (v in b) p = maxOf(p, abs(v)); return p }

    @Test fun dspAuditArtisticStacksStaySafeStereoStableAndBounded() {
        val rich = richIntent()
        val layers = ArtisticDirector.buildLayers(SmartPersonality.IMMERSIVE, rich, lowRatio = 0.15f)
        assertLayerCaps(layers)
        val cases = listOf(
            Triple("dual-mono 440", true, 440f to 440f),
            Triple("stereo 220/330", false, 220f to 330f),
            Triple("bass 70/110", false, 70f to 110f),
            Triple("voice 900/900", true, 900f to 900f),
        )
        for ((name, mono, fr) in cases) {
            val (l, r, raw) = renderArt(layers, mono, 0.5f, fr.first, fr.second, master = 1.3f)
            val pk = peak(l, r)
            assertTrue("$name peak $pk ≤ limiter ceiling", pk <= 0.9702f)
            assertTrue("$name L channel must stay audible (rms=${rms(l)})", rms(l) > 0.01f)
            assertTrue("$name R channel must stay audible (rms=${rms(r)})", rms(r) > 0.01f)
            var finite = true
            for (i in l.indices) if (!l[i].isFinite() || !r[i].isFinite()) { finite = false; break }
            assertTrue("$name finite output", finite)
            // No channel loss: both channels carry energy comparable to the input (limiter aside).
            val lDb = 20f * kotlin.math.log10(rms(l).coerceAtLeast(1e-6f))
            val rDb = 20f * kotlin.math.log10(rms(r).coerceAtLeast(1e-6f))
            assertTrue("$name channel balance (L $lDb dB, R $rDb dB)", abs(lDb - rDb) < 12f)
            if (mono) {
                // A dual-mono input may be widened, but the centre must not vanish completely.
                val side = FloatArray(l.size) { l[it] - r[it] }
                assertTrue("$name centre preserved (side ${rms(side)} vs ${rms(l)})", rms(side) < rms(l) * 1.20f)
            }
            // The original signal is not buried: output level within a sane range of the input.
            val inRms = rms(raw[0])
            assertTrue("$name output gain sane (${rms(l)} vs input $inRms)", rms(l) > inRms * 0.35f && rms(l) < inRms * 2.2f)
        }
    }

    @Test fun dspAuditModeSwitchBetweenArtisticPlansIsClickFreeAndBounded() {
        val layersA = ArtisticDirector.buildLayers(SmartPersonality.IMMERSIVE, richIntent(), lowRatio = 0.15f)
        val calm = richIntent().copy(
            atmosphere = Atmosphere.INTIMATE, depth = 0.35f, width = 0.2f, diffusion = 0.3f, ambience = 0.4f,
            envelopment = 0.3f, relief = 0.2f, textureAir = 0.1f, textureWarmth = 0.3f, motion = 0.1f,
            motionSpeedHz = 0.04f, proximity = 0.8f, voiceAnchor = true,
        )
        val layersB = ArtisticDirector.buildLayers(SmartPersonality.IMMERSIVE, calm, lowRatio = 0.2f, voiceAnchor = true)
        assertLayerCaps(layersB)
        val e = EngineCore(SR, 256)
        e.setParams(EngineParams(layers = layersA, bypass = false, limiterCeiling = 0.97f, masterIntensity = 1.2f))
        val inL = FloatArray(256); val inR = FloatArray(256); val outL = FloatArray(256); val outR = FloatArray(256)
        var prevL = 0f; var prevR = 0f
        var maxDelta = 0f; var pk = 0f; var finite = true
        var minRms = Float.MAX_VALUE
        for (b in 0 until 160) {
            if (b == 60) e.setParams(EngineParams(layers = layersB, bypass = false, limiterCeiling = 0.97f, masterIntensity = 1.2f))
            if (b == 110) e.setParams(EngineParams(layers = layersA, bypass = false, limiterCeiling = 0.97f, masterIntensity = 1.2f))
            var sum = 0.0
            for (i in 0 until 256) {
                val t = (b * 256 + i) / SR.toFloat()
                inL[i] = 0.45f * sin(2f * PI.toFloat() * 220f * t) + 0.2f * sin(2f * PI.toFloat() * 880f * t)
                inR[i] = 0.45f * sin(2f * PI.toFloat() * 330f * t) + 0.2f * sin(2f * PI.toFloat() * 1320f * t)
            }
            e.render(inL, inR, outL, outR, 256)
            for (i in 0 until 256) {
                val l = outL[i]; val r = outR[i]
                if (!l.isFinite() || !r.isFinite()) finite = false
                pk = maxOf(pk, abs(l), abs(r))
                if (b >= 30) { maxDelta = maxOf(maxDelta, abs(l - prevL), abs(r - prevR)); sum += l.toDouble() * l + r.toDouble() * r }
                prevL = l; prevR = r
            }
            if (b >= 30) {
                val blockRms = sqrt((sum / 512).toFloat())
                if (blockRms < minRms) minRms = blockRms
            }
        }
        assertTrue("finite output across plan switches", finite)
        assertTrue("peak stays under the limiter ceiling ($pk)", pk <= 0.9702f)
        assertTrue("no hard discontinuity at switches (max sample delta $maxDelta)", maxDelta < 1.2f)
        assertTrue("output never collapses during transitions (min block RMS $minRms)", minRms > 0.005f)
        // No contradictory layers: spatial layers after switch B obey the caps (checked above).
        for (l in layersB + layersA) assertTrue(l.type !in FORBIDDEN_IN_ART)
    }
}
