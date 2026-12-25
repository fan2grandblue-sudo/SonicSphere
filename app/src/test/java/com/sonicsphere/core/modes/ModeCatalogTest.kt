package com.sonicsphere.core.modes

import com.sonicsphere.core.engine.ConflictDetector
import com.sonicsphere.core.engine.EffectSpecs
import com.sonicsphere.core.engine.EffectType
import com.sonicsphere.core.engine.OutputRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Documentation-level guarantees of the mode catalogue and the parameter metadata. */
class ModeCatalogTest {

    @Test
    fun catalogueCoversAllModesWithCompleteDocumentation() {
        assertEquals("27 static modes", 27, Modes.all.size)
        assertEquals(ModeId.entries.size, Modes.all.size)
        assertEquals(ModeId.entries.toSet(), Modes.all.map { it.id }.toSet())
        assertEquals(21, EffectType.entries.size)
        for (spec in Modes.all) {
            assertTrue("${spec.id} name", spec.name.isNotBlank())
            assertTrue("${spec.id} tagline", spec.tagline.isNotBlank())
            assertTrue("${spec.id} description", spec.description.length > 20)
            assertTrue("${spec.id} howItWorks", spec.howItWorks.length > 20)
            assertTrue("${spec.id} limits", spec.limits.length > 10)
            assertEquals("spec(id) must return the same object", spec, Modes.spec(spec.id))
        }
    }

    @Test
    fun everyLayerParameterIsKnownAndInsideSpecRanges() {
        for (spec in Modes.all) {
            assertTrue("${spec.id}: max 4 spatial producers enforced at compile time", spec.layers.count { it.type.isSpatialProducer } <= 4)
            for (layer in spec.layers) {
                assertTrue("${spec.id}/${layer.id}: mix in 0..1", layer.mix in 0f..1f)
                assertTrue("${spec.id}/${layer.id}: gainDb bounded", layer.gainDb in -24f..12f)
                val known = EffectSpecs.specsFor(layer.type).map { it.key }.toSet()
                for ((k, v) in layer.params) {
                    val s = EffectSpecs.spec(layer.type, k)
                    assertNotNull("${spec.id}/${layer.id}: unknown param $k for ${layer.type}", s)
                    assertTrue("${spec.id}/${layer.id}: param $k=$v outside ${s!!.min}..${s.max}", v.isFinite() && v in s.min..s.max)
                }
                // Every declared parameter is documented in the layer params (defaults are allowed to be implicit).
                assertTrue("${spec.id}/${layer.id}: no stray empty keys", layer.params.keys.all { it in known })
            }
        }
    }

    @Test
    fun effectSpecsDefaultsAndSanitizeBehaveAsDocumented() {
        for (type in EffectType.entries) {
            val specs = EffectSpecs.specsFor(type)
            assertTrue("$type must expose parameters (or EQ bands)", specs.isNotEmpty())
            assertEquals("$type summary", true, type.summary.length > 20)
            assertTrue("$type cpuCost", type.cpuCost in 1..4)
            for (s in specs) {
                assertTrue("$type/${s.key}: default in range", s.default in s.min..s.max)
                assertTrue("$type/${s.key}: min < max", s.min < s.max)
                val sanitized = EffectSpecs.sanitize(type, mapOf(s.key to (s.max + 100f), "unknown_key" to 1f))
                assertEquals("$type/${s.key}: clamped to max", s.max, sanitized[s.key]!!, 0f)
                assertFalse("unknown keys are dropped", sanitized.containsKey("unknown_key"))
                val nan = EffectSpecs.sanitize(type, mapOf(s.key to Float.NaN))
                assertEquals("NaN falls back to default", s.default, nan[s.key]!!, 0f)
            }
            assertEquals("resolved() fills all defaults", specs.size, EffectSpecs.resolved(type, emptyMap()).size)
        }
    }

    @Test
    fun immersiveProfileCarriesClearNonDolbyDisclaimer() {
        val spec = Modes.spec(ModeId.IMMERSIVE_360)
        val disclaimer = spec.disclaimer
        assertNotNull("disclaimer required", disclaimer)
        assertTrue("disclaimer mentions Dolby", disclaimer!!.contains("Dolby", ignoreCase = true))
        assertTrue("disclaimer says non certifié", disclaimer.contains("non certifié", ignoreCase = true))
        assertTrue("name carries Atmos-inspired", spec.name.contains("Atmos-inspired"))
        assertTrue("limits repeat non-affiliation", spec.limits.contains("NON certifié"))
        // The profile is a real DSP chain, not a bypass.
        assertFalse(spec.bypass)
        assertTrue(spec.layers.any { it.type == EffectType.IMMERSIVE })
    }

    @Test
    fun paramsForAppliesIntensityBypassAndLimiterCeiling() {
        val bypass = Modes.paramsFor(ModeId.ORIGINAL)
        assertTrue(bypass.bypass)
        assertTrue(bypass.layers.isEmpty())

        val orbit = Modes.paramsFor(ModeId.ORBIT_8D, intensity = 0.5f)
        assertEquals(0.5f, orbit.masterIntensity, 0f)
        assertFalse(orbit.bypass)
        assertTrue(orbit.layers.any { it.type == EffectType.ORBIT_8D })

        val limiter = Modes.paramsFor(ModeId.LIMITER)
        assertEquals(0.89f, limiter.limiterCeiling, 1e-3f)

        val night = Modes.paramsFor(ModeId.NIGHT)
        assertEquals(0.85f, night.limiterCeiling, 1e-3f)

        // Default master limiter when no LIMITER layer lowers it.
        val vocal = Modes.paramsFor(ModeId.VOCAL)
        assertEquals(0.97f, vocal.limiterCeiling, 1e-3f)

        // CUSTOM renders the provided layers.
        val custom = Modes.paramsFor(ModeId.CUSTOM, customLayers = Modes.spec(ModeId.BASS).layers)
        assertTrue(custom.layers.any { it.type == EffectType.BASS_ENHANCE })
    }

    @Test
    fun headphoneAdaptChangesWithDetectedOutputRoute() {
        val spec = Modes.spec(ModeId.HEADPHONE_ADAPT)
        val speaker = Modes.adaptForRoute(spec, OutputRoute.SPEAKER)
        assertFalse("speaker route removes binaural layer", speaker.any { it.type == EffectType.BINAURAL })
        assertTrue("speaker route uses gentle spatialisation", speaker.any { it.type == EffectType.SPATIAL_3D })
        assertTrue("speaker route adds bass compensation", speaker.any { it.type == EffectType.BASS_ENHANCE })
        val cf = speaker.first { it.type == EffectType.CROSSFEED }
        assertTrue("speaker crossfeed nearly disabled (mix=${cf.mix})", cf.mix <= 0.06f)

        for (route in listOf(OutputRoute.WIRED, OutputRoute.BLUETOOTH, OutputRoute.USB, OutputRoute.UNKNOWN)) {
            val headphones = Modes.adaptForRoute(spec, route)
            assertTrue("$route keeps binaural", headphones.any { it.type == EffectType.BINAURAL })
            assertEquals(spec.layers, headphones)
        }
        // Other modes are unaffected by the route.
        assertEquals(Modes.spec(ModeId.ORBIT_8D).layers, Modes.adaptForRoute(Modes.spec(ModeId.ORBIT_8D), OutputRoute.SPEAKER))
    }

    @Test
    fun addLayerCreatesUniqueIdWithSanitisedDefaults() {
        var layers = emptyList<com.sonicsphere.core.engine.LayerConfig>()
        layers = Modes.addLayer(layers, EffectType.REVERB, 0.4f)
        layers = Modes.addLayer(layers, EffectType.REVERB, 0.5f, mapOf("room" to 99f))
        assertEquals(2, layers.size)
        assertEquals(2, layers.map { it.id }.toSet().size)
        assertEquals(0.4f, layers[0].mix, 0f)
        assertEquals(EffectSpecs.defaultFor(EffectType.REVERB, "room"), layers[0].param("room", -1f), 0f)
        // Explicit params are stored as given here, and sanitised later by the engine / store.
        assertTrue(layers[1].params.containsKey("room"))
        assertEquals(0, layers[0].order)
        assertEquals(1, layers[1].order)
    }

    @Test
    fun allModesAreConflictFreeForBuiltInPresets() {
        // Reuses the detector to guarantee shipped presets never open with a warning.
        for (spec in Modes.all) {
            val issues = ConflictDetector.analyze(spec.layers).filter { it.severity != com.sonicsphere.core.engine.Conflict.Severity.INFO }
            assertTrue("${spec.id}: ${issues.map { it.code }}", issues.isEmpty())
        }
        // NIGHT includes Loudness Balance, kept under the stacking threshold.
        val loud = Modes.spec(ModeId.NIGHT).layers.first { it.type == EffectType.LOUDNESS_BALANCE }
        assertTrue("night loudness mix stays <= 0.5", loud.mix <= 0.5f)
    }
}
