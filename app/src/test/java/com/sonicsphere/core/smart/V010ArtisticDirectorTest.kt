package com.sonicsphere.core.smart

import com.sonicsphere.core.engine.EffectType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * v0.10 ArtisticDirector JVM validation: Balanced pursues its own fidelity objective (it is not
 * a scaled-down Immersive), look-ahead anticipation on rising builds is bounded and smoothed,
 * and the asynchronous model path stays bounded, labelled and honest. Pure JVM, synthetic
 * metrics — no Android, no listening test.
 */
class V010ArtisticDirectorTest {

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
        fluxAverage: Float = 0.05f,
        silenceMs: Long = 0L,
        clipping: Boolean = false,
    ): AnalysisMetrics {
        val m = AnalysisMetrics()
        m.valid = true
        m.rmsDb = rmsDb; m.peak = peak; m.dynamicSpreadDb = dynamicSpreadDb; m.voiceScore = voiceScore
        m.lowRatio = lowRatio; m.midRatio = midRatio; m.highRatio = highRatio; m.airRatio = airRatio
        m.spectralCentroidHz = spectralCentroidHz; m.sideMidRatio = sideMidRatio
        m.percussiveness = percussiveness; m.tempoConfidence = tempoConfidence; m.fluxAverage = fluxAverage
        m.silenceMs = silenceMs; m.clipping = clipping; m.voiceBandRatio = 0.30f
        return m
    }

    private fun mem(samples: Int = 60, energyTrendDb: Float = 0f, tension: Float = 0f, novelty: Float = 0f) =
        MemorySnapshot(samples = samples, energyTrendDb = energyTrendDb, tension = tension, novelty = novelty)

    private fun targets(v: ArtisticIntent) = listOf(
        v.proximity, v.depth, v.width, v.diffusion, v.ambience, v.envelopment, v.relief,
        v.textureAir, v.textureWarmth, v.dynamics, v.anticipation, v.motion, v.motionSpeedHz,
    ).also { list -> list.forEach { assertTrue("target finite and bounded ($it)", it.isFinite() && it in 0f..1f) } }

    @Test fun balancedPursuesItsOwnFidelityObjectiveNotAScaledImmersive() {
        val loudBright = metrics(
            rmsDb = -12f, dynamicSpreadDb = 10f, percussiveness = 0.6f, sideMidRatio = 0.5f,
            tempoConfidence = 0.5f, lowRatio = 0.15f, airRatio = 0.08f, spectralCentroidHz = 3200f,
            midRatio = 0.45f, highRatio = 0.40f,
        )
        val me = mem(energyTrendDb = 4f, tension = 0.6f, novelty = 0.35f)
        val u = MusicalUnderstandingEngine.estimate(loudBright, me, SectionType.BUILD)
        val imm = ArtisticDirector.compose(loudBright, me, SectionType.BUILD, u, SmartPersonality.IMMERSIVE, voiceAnchor = false, intervene = true)
        val bal = ArtisticDirector.compose(loudBright, me, SectionType.BUILD, u, SmartPersonality.BALANCED, voiceAnchor = false, intervene = true)
        targets(imm); targets(bal)
        // Immersive shapes relief/air/warmth/motion; Balanced refuses all of them.
        assertTrue(imm.relief > 0.1f)
        assertTrue(imm.textureAir > 0.1f)
        assertTrue(imm.motion > 0f)
        assertEquals(0f, bal.relief, 1e-6f)
        assertEquals(0f, bal.textureAir, 1e-6f)
        assertEquals(0f, bal.textureWarmth, 1e-6f)
        assertEquals(0f, bal.motion, 1e-6f)
        assertEquals(0f, bal.motionSpeedHz, 1e-6f)
        // Same dynamics objective (preserve the music) and both propose space, but Balanced stays
        // much smaller and the ratio is not a uniform scalar (air = 0 while depth > 0).
        assertEquals(imm.dynamics, bal.dynamics, 1e-6f)
        assertTrue(bal.depth > 0.02f && bal.ambience > 0.02f && bal.width > 0.02f)
        assertTrue(bal.depth < imm.depth * 0.6f)
        assertTrue(bal.envelopment < imm.envelopment * 0.6f)
        assertTrue(bal.ambience < imm.ambience * 0.7f)
        // Balanced layers stay restricted to a small SPATIAL_3D and an optional micro-REVERB.
        val balLayers = ArtisticDirector.buildLayers(SmartPersonality.BALANCED, bal, lowRatio = 0.15f)
        assertTrue(balLayers.all { it.type == EffectType.SPATIAL_3D || it.type == EffectType.REVERB })
        assertTrue(balLayers.all { it.mix <= 0.12f + 1e-4f })
        assertTrue("no reverb in Balanced beyond 3 %", balLayers.filter { it.type == EffectType.REVERB }.all { it.mix <= 0.03f + 1e-4f })
        // Calm voice: Balanced protects closeness (higher relative proximity) and stays natural.
        val calmVoice = metrics(rmsDb = -28f, voiceScore = 0.9f, sideMidRatio = 0.08f, lowRatio = 0.15f, airRatio = 0.004f, spectralCentroidHz = 900f, percussiveness = 0.08f, dynamicSpreadDb = 5f)
        val mv = mem(novelty = 0.1f)
        val uv = MusicalUnderstandingEngine.estimate(calmVoice, mv, SectionType.VERSE)
        val immV = ArtisticDirector.compose(calmVoice, mv, SectionType.VERSE, uv, SmartPersonality.IMMERSIVE, voiceAnchor = true, intervene = true)
        val balV = ArtisticDirector.compose(calmVoice, mv, SectionType.VERSE, uv, SmartPersonality.BALANCED, voiceAnchor = true, intervene = true)
        targets(immV); targets(balV)
        assertEquals(0f, balV.motion, 1e-6f)
        // Balanced responds to voice presence with a close, un-widened image (fidelity objective).
        val balNoVoiceM = metrics(rmsDb = -28f, voiceScore = 0.05f, sideMidRatio = 0.08f, lowRatio = 0.15f, airRatio = 0.004f, spectralCentroidHz = 900f, percussiveness = 0.08f, dynamicSpreadDb = 5f)
        val balNoVoice = ArtisticDirector.compose(balNoVoiceM, mv, SectionType.VERSE, uv, SmartPersonality.BALANCED, voiceAnchor = false, intervene = true)
        assertTrue("Balanced keeps the voice close (${balV.proximity})", balV.proximity >= 0.40f)
        assertTrue("Balanced raises proximity when a voice is present", balV.proximity > balNoVoice.proximity)
        assertTrue("Balanced does not widen a voice", balV.width < immV.width)
        assertTrue(ArtisticDirector.buildLayers(SmartPersonality.BALANCED, balV, lowRatio = 0.15f).none { it.type == EffectType.VOCAL_CLARITY || it.type == EffectType.CROSSFEED })
    }

    @Test fun anticipationOpensSpaceOnRisingBuildsAndIsBounded() {
        val m = metrics(rmsDb = -14f, dynamicSpreadDb = 10f, percussiveness = 0.4f, sideMidRatio = 0.5f, tempoConfidence = 0.3f, lowRatio = 0.25f, airRatio = 0.04f)
        val risingMem = mem(energyTrendDb = 5f, tension = 0.7f, novelty = 0.4f)
        val flatMem = mem(energyTrendDb = 0f, tension = 0f, novelty = 0f)
        val u = MusicalUnderstandingEngine.estimate(m, risingMem, SectionType.BUILD)
        val rising = ArtisticDirector.compose(m, risingMem, SectionType.BUILD, u, SmartPersonality.IMMERSIVE, voiceAnchor = false, intervene = true)
        val flat = ArtisticDirector.compose(m, flatMem, SectionType.BUILD, u, SmartPersonality.IMMERSIVE, voiceAnchor = false, intervene = true)
        targets(rising); targets(flat)
        assertTrue("rising build anticipates (${rising.anticipation})", rising.anticipation > 0.5f)
        assertEquals(0f, flat.anticipation, 1e-6f)
        assertTrue(rising.depth > flat.depth)
        assertTrue(rising.width > flat.width)
        assertTrue(rising.diffusion > flat.diffusion)
        assertTrue(rising.envelopment > flat.envelopment)
        // Still bounded by the usual safety caps.
        val layers = ArtisticDirector.buildLayers(SmartPersonality.IMMERSIVE, rising, lowRatio = 0.2f)
        var spatial = 0f
        for (l in layers) {
            assertTrue(l.mix.isFinite() && l.mix in 0f..1f)
            if (l.type == EffectType.SPATIAL_3D || l.type == EffectType.IMMERSIVE || l.type == EffectType.ORBIT_4D) spatial += l.mix
            if (l.type == EffectType.SPATIAL_3D) assertTrue("space depth cap", (l.params["depth"] ?: 0f) <= 0.85f + 1e-4f)
            if (l.type == EffectType.REVERB) assertTrue("reverb cap", l.mix <= ArtisticDirector.MAX_REVERB_MIX + 1e-4f)
        }
        assertTrue("total spatial wet cap ($spatial)", spatial <= ArtisticDirector.MAX_SPATIAL_MIX + 1e-4f)
        // Voice Anchor and clipping reduce or remove anticipation; silence removes it.
        val anchored = ArtisticDirector.compose(m, risingMem, SectionType.BUILD, u, SmartPersonality.IMMERSIVE, voiceAnchor = true, intervene = true)
        targets(anchored)
        assertTrue(anchored.anticipation < rising.anticipation)
        assertEquals(0f, anchored.motion, 1e-6f)
        val clipped = ArtisticDirector.compose(metrics(rmsDb = -12f, peak = 1f, clipping = true), risingMem, SectionType.BUILD, u, SmartPersonality.IMMERSIVE, false, true)
        assertEquals(0f, clipped.anticipation, 1e-6f)
        assertFalse(clipped.active)
        val silent = ArtisticDirector.compose(metrics(silenceMs = 2500L, rmsDb = -80f), risingMem, SectionType.BUILD, u, SmartPersonality.IMMERSIVE, false, true)
        assertEquals(0f, silent.anticipation, 1e-6f)
        // Balanced has no anticipation (it never opens space theatrically).
        val bal = ArtisticDirector.compose(m, risingMem, SectionType.BUILD, u, SmartPersonality.BALANCED, false, true)
        targets(bal)
        assertTrue(bal.anticipation <= rising.anticipation)
    }

    @Test fun anticipationSmoothingIsRateLimitedHeldAndReset() {
        val state = ArtisticState()
        var t = 1_000L
        val active = ArtisticIntent(anticipation = 1f, depth = 0.5f, active = true, reason = "montée")
        var prev = state.value.anticipation
        repeat(320) {
            t += 50
            val cur = state.step(active, t, SmartPersonality.IMMERSIVE, 0.2f)
            val delta = abs(cur.anticipation - prev)
            assertTrue("anticipation slew limited ($delta)", delta <= 0.12f * 0.65f * 0.05f + 1e-4f)
            prev = cur.anticipation
        }
        val settled = state.value.anticipation
        assertTrue("anticipation rises progressively ($settled)", settled in 0.90f..1f)
        // Hold keeps the previous anticipation untouched.
        val held = state.hold()
        assertEquals(settled, state.value.anticipation, 1e-6f)
        assertEquals(settled, held.anticipation, 1e-6f)
        // An active=false intention settles slowly, never jumps.
        val passive = active.copy(active = false, anticipation = 0f)
        prev = state.value.anticipation
        repeat(20) {
            t += 50
            val cur = state.step(passive, t, SmartPersonality.IMMERSIVE, 0.2f)
            val delta = cur.anticipation - prev
            assertTrue("non-intervention holds or settles ($delta)", delta <= 0f && delta >= -0.12f * 0.65f * 0.05f - 1e-4f)
            prev = cur.anticipation
        }
        // Reset clears it.
        state.reset()
        assertEquals(0f, state.value.anticipation, 1e-6f)
    }

    @Test fun asyncModelHypothesesAreBoundedLabelledAndHonest() {
        val m = metrics(rmsDb = -18f, dynamicSpreadDb = 9f, percussiveness = 0.6f, tempoConfidence = 0.6f)
        val me = mem(energyTrendDb = 2f, tension = 0.4f, novelty = 0.2f)
        val hyps = listOf(
            AtmosphereHypothesis(Atmosphere.INTENSE, 0.8f),
            AtmosphereHypothesis(Atmosphere.UNKNOWN, 0.9f),
            AtmosphereHypothesis(Atmosphere.WARM, Float.NaN),
            AtmosphereHypothesis(Atmosphere.AERIAL, -1f),
            AtmosphereHypothesis(Atmosphere.CONTEMPLATIVE, 3f),
        )
        val withAi = MusicalUnderstandingEngine.estimate(m, me, SectionType.CLIMAX, aiHypotheses = hyps, aiLabel = "LocalModel 0.1")
        assertEquals("LocalModel 0.1", withAi.aiModel)
        assertTrue(withAi.estimator.contains("hybride locale"))
        assertTrue(withAi.valid)
        assertEquals(7, withAi.hypotheses.size)
        assertEquals(1.0, withAi.hypotheses.sumOf { it.probability.toDouble() }, 1e-3)
        assertTrue(withAi.hypotheses.all { it.probability > 0f && it.probability <= MusicalUnderstanding.MAX_CONFIDENCE })
        assertTrue(withAi.confidence in 0f..MusicalUnderstanding.MAX_CONFIDENCE)
        assertTrue(withAi.uncertainty in 0f..1f)
        // A label alone (no usable hypothesis) is never presented as an active model.
        val labelOnly = MusicalUnderstandingEngine.estimate(m, me, SectionType.CLIMAX, aiHypotheses = emptyList(), aiLabel = "LocalModel 0.1")
        assertEquals(null, labelOnly.aiModel)
        assertEquals(MusicalUnderstanding.ESTIMATOR_LABEL, labelOnly.estimator)
        // With a real model result, the director reports aiAvailable honestly and still intervenes safely.
        val uAi = MusicalUnderstandingEngine.estimate(m, me, SectionType.CLIMAX, aiHypotheses = listOf(AtmosphereHypothesis(Atmosphere.INTENSE, 0.8f)), aiLabel = "LocalModel 0.1")
        val art = ArtisticDirector.compose(m, me, SectionType.CLIMAX, uAi, SmartPersonality.IMMERSIVE, false, true)
        targets(art)
        assertTrue(art.aiAvailable)
        assertTrue(art.estimator.contains("hybride"))
        // Without any model the default remains honest and absent.
        val plain = MusicalUnderstandingEngine.estimate(m, me, SectionType.CLIMAX)
        assertEquals(null, plain.aiModel)
        assertTrue(plain.estimator.contains("aucun modèle ML"))
        val artPlain = ArtisticDirector.compose(m, me, SectionType.CLIMAX, plain, SmartPersonality.IMMERSIVE, false, true)
        assertFalse(artPlain.aiAvailable)
        assertEquals(MusicalUnderstanding.ESTIMATOR_LABEL, artPlain.estimator)
    }
}
