package com.sonicsphere.core.studio

import com.sonicsphere.core.engine.EffectSpecs
import com.sonicsphere.core.engine.EffectType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioPresetTest {

    @Test
    fun defaultStudioProducesNoLayer() {
        assertTrue(StudioState().toLayers().isEmpty())
        assertEquals("Aucun traitement", StudioState().summary())
    }

    @Test
    fun flatEqualToLayersProducesNoEqLayer() {
        val s = StudioState(eqBands = List(10) { 0.02f })
        assertTrue(s.toLayers().none { it.type == EffectType.CUSTOM_EQ })
    }

    @Test
    fun eqProducesTenBandLayerWithSanitizedValues() {
        val s = StudioState(eqBands = listOf(3f, -2f, 1f, 0f, 0f, 0.5f, 1f, 4f, 9f, 12f))
        val layers = s.toLayers()
        assertEquals(1, layers.size)
        val eq = layers[0]
        assertEquals(EffectType.CUSTOM_EQ, eq.type)
        assertEquals(1f, eq.mix, 0f)
        assertEquals(3f, eq.params["band0"]!!, 0f)
        assertEquals(9f, eq.params["band8"]!!, 0f)
        // 12 dB is clamped to the Studio's ±9 dB ceiling before reaching the engine.
        assertEquals(StudioState.MAX_EQ_GAIN_DB, eq.params["band9"]!!, 0f)
        // Every emitted parameter is accepted by the engine parameter specs.
        for ((k, v) in eq.params) {
            assertEquals(v, EffectSpecs.clamp(EffectType.CUSTOM_EQ, k, v), 0f)
        }
    }

    @Test
    fun eqDisabledSkipsLayerEvenWithGains() {
        val s = StudioState(eqBands = List(10) { 3f }, eqEnabled = false)
        assertTrue(s.toLayers().isEmpty())
    }

    @Test
    fun bassModesMapToRealEngineEffects() {
        val boost = StudioState(bassMode = BassMode.BOOST, bassIntensity = 0.8f, bassDepth = 6f, bassHarmonics = 0.9f).toLayers().single()
        assertEquals(EffectType.BASS_ENHANCE, boost.type)
        assertEquals(0.8f, boost.mix, 0f)
        assertEquals(6f, boost.params["boost"]!!, 0f)
        assertEquals(0f, boost.params["harmonics"]!!, 0f) // Boost = no added harmonics

        val enhance = StudioState(bassMode = BassMode.ENHANCE, bassIntensity = 0.6f, bassDepth = 4f, bassHarmonics = 0.5f).toLayers().single()
        assertEquals(EffectType.BASS_ENHANCE, enhance.type)
        assertEquals(0.5f, enhance.params["harmonics"]!!, 0f)

        val adaptive = StudioState(bassMode = BassMode.ADAPTIVE, bassIntensity = 0.7f, bassDepth = 5f).toLayers().single()
        assertEquals(EffectType.ADAPTIVE_BASS, adaptive.type)
        assertEquals(5f, adaptive.params["maxBoost"]!!, 0f)
        assertEquals(0.35f, adaptive.params["target"]!!, 0f)
    }

    @Test
    fun bassDepthIsClampedToPreventSaturation() {
        val s = StudioState(bassMode = BassMode.BOOST, bassIntensity = 5f, bassDepth = 40f, bassHarmonics = -2f)
        val l = s.toLayers().single()
        assertEquals(1f, l.mix, 0f)
        assertEquals(StudioState.MAX_BASS_DB, l.params["boost"]!!, 0f)
        assertEquals(0f, l.params["harmonics"]!!, 0f)
        val clean = StudioState(bassMode = BassMode.OFF, bassIntensity = Float.NaN, bassDepth = Float.NaN).sanitized()
        assertTrue(clean.bassIntensity.isFinite() && clean.bassDepth.isFinite())
    }

    @Test
    fun clarityModesMapToRealEngineEffects() {
        val vocal = StudioState(
            clarityMode = ClarityMode.VOCAL, clarityIntensity = 0.65f,
            clarityPresence = 4f, clarityDeharsh = 0.7f,
        ).toLayers().single()
        assertEquals(EffectType.VOCAL_CLARITY, vocal.type)
        assertEquals(0.65f, vocal.mix, 0f)
        assertEquals(4f, vocal.params["presence"]!!, 0f)
        assertEquals(0.7f, vocal.params["deharsh"]!!, 0f)

        val dialogue = StudioState(
            clarityMode = ClarityMode.DIALOGUE, clarityIntensity = 0.8f, clarityPresence = 3f,
        ).toLayers().single()
        assertEquals(EffectType.DIALOGUE, dialogue.type)
        assertEquals(0.8f, dialogue.mix, 0f)
        assertEquals(0.5f, dialogue.params["intelligibility"]!!, 1e-4f) // 3 / 6
        assertEquals(0.3f, dialogue.params["warmth"]!!, 1e-4f)

        val over = StudioState(clarityMode = ClarityMode.DIALOGUE, clarityPresence = 99f).toLayers().single()
        assertEquals(1f, over.params["intelligibility"]!!, 0f)
    }

    @Test
    fun combinedStudioBuildsThreeOrderedLayersWithUniqueIds() {
        val s = StudioState(
            eqBands = EqPresets.presets.first { it.first == "Rock" }.second,
            bassMode = BassMode.ENHANCE,
            clarityMode = ClarityMode.VOCAL,
        )
        val layers = s.toLayers()
        assertEquals(listOf(EffectType.CUSTOM_EQ, EffectType.BASS_ENHANCE, EffectType.VOCAL_CLARITY), layers.map { it.type })
        assertEquals(listOf(0, 1, 2), layers.map { it.order })
        assertEquals(layers.size, layers.map { it.id }.distinct().size)
        assertEquals("EQ · Bass Enhancement · Voix / présence", s.summary())
        // All layers sanitize cleanly in the engine.
        for (l in layers) {
            val clean = EffectSpecs.sanitize(l.type, l.params)
            for ((k, v) in clean) assertEquals(v, EffectSpecs.clamp(l.type, k, v), 0f)
        }
    }

    @Test
    fun eqPresetsAreAllTenBandsWithinSafeRange() {
        assertTrue(EqPresets.presets.size >= 7)
        assertEquals(EqPresets.FLAT_NAME, EqPresets.presets[0].first)
        for ((name, bands) in EqPresets.presets) {
            assertEquals("preset $name must have 10 bands", 10, bands.size)
            assertTrue("preset $name out of range", bands.all { it in -StudioState.MAX_EQ_GAIN_DB..StudioState.MAX_EQ_GAIN_DB })
        }
        assertTrue(EqPresets.presets.any { it.first == "Voix" })
        assertTrue(EqPresets.presets.any { it.first == "Nuit" })
        assertFalse(EqPresets.presets.map { it.first }.distinct().size != EqPresets.presets.size)
    }

    @Test
    fun studioSessionRoundTripsThroughEncodeDecode() {
        val original = StudioState(
            eqBands = listOf(4f, 3.5f, 2.5f, 1f, 0f, 0f, 0.5f, 1f, 1.5f, 2f),
            eqEnabled = true,
            bassMode = BassMode.ENHANCE,
            bassIntensity = 0.65f,
            bassDepth = 5.5f,
            bassHarmonics = 0.4f,
            clarityMode = ClarityMode.DIALOGUE,
            clarityIntensity = 0.8f,
            clarityPresence = 2.4f,
            clarityDeharsh = 0.55f,
        )
        val decoded = StudioState.decode(original.encode())
        assertEquals(original.sanitized().eqBands, decoded.eqBands)
        assertEquals(original.eqEnabled, decoded.eqEnabled)
        assertEquals(original.bassMode, decoded.bassMode)
        assertEquals(original.bassIntensity, decoded.bassIntensity, 0.001f)
        assertEquals(original.bassDepth, decoded.bassDepth, 0.001f)
        assertEquals(original.bassHarmonics, decoded.bassHarmonics, 0.001f)
        assertEquals(original.clarityMode, decoded.clarityMode)
        assertEquals(original.clarityIntensity, decoded.clarityIntensity, 0.001f)
        assertEquals(original.clarityPresence, decoded.clarityPresence, 0.001f)
        assertEquals(original.clarityDeharsh, decoded.clarityDeharsh, 0.001f)
        // Encoding uses a dot decimal separator regardless of the device locale.
        assertTrue(original.encode().contains("0.650"))
    }

    @Test
    fun malformedStudioSessionFallsBackToNeutralStudio() {
        assertEquals(StudioState(), StudioState.decode(null))
        assertEquals(StudioState(), StudioState.decode(""))
        assertEquals(StudioState(), StudioState.decode("1;1;1,2,3"))
        assertEquals(StudioState(), StudioState.decode("9;1;" + List(10) { "0.000" }.joinToString(",") + ";OFF;0.700;6.000;0.350;OFF;0.600;3.500;0.600"))
        assertEquals(StudioState(), StudioState.decode("1;1;" + List(10) { "0.000" }.joinToString(",") + ";INCONNU;0.700;6.000;0.350;OFF;0.600;3.500;0.600"))
        // Out-of-range values are clamped on decode, never trusted as-is.
        val clamped = StudioState.decode("1;0;" + List(10) { "99.000" }.joinToString(",") + ";BOOST;5.000;99.000;-3.000;VOCAL;5.000;99.000;-1.000")
        assertTrue(clamped.eqBands.all { it == StudioState.MAX_EQ_GAIN_DB })
        assertFalse(clamped.eqEnabled)
        assertEquals(1f, clamped.bassIntensity, 0f)
        assertEquals(StudioState.MAX_BASS_DB, clamped.bassDepth, 0f)
        assertEquals(0f, clamped.bassHarmonics, 0f)
        assertEquals(StudioState.MAX_CLARITY_PRESENCE_DB, clamped.clarityPresence, 0f)
        assertEquals(0f, clamped.clarityDeharsh, 0f)
    }
}
