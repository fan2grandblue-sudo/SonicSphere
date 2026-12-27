package com.sonicsphere.core.profiles

import com.sonicsphere.core.engine.EffectType
import com.sonicsphere.core.engine.LayerConfig
import com.sonicsphere.core.mix.MixConfig
import com.sonicsphere.core.mix.MixEngine
import com.sonicsphere.core.mix.MixScene
import com.sonicsphere.core.mix.MixTempo
import com.sonicsphere.core.mix.TransitionCurve
import com.sonicsphere.core.modes.ModeId
import com.sonicsphere.core.smart.SmartConfig
import com.sonicsphere.core.smart.SmartEngine
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

/**
 * v0.7.1 P0 persistence tests: complete MIX/SMART configuration round trip,
 * version/corruption handling, MIX runtime state (scene, pause, lock) and
 * behavioral restoration on fresh engines.
 */
class AutomationPersistenceTest {

    private fun richMix(): MixConfig = MixConfig(
        scenes = listOf(
            MixScene(
                "Ouverture 3D",
                listOf(
                    LayerConfig("s3d", EffectType.SPATIAL_3D, mix = 0.62f, params = mapOf("width" to 0.55f, "depth" to 0.25f, "hrtf" to 0.5f)),
                    LayerConfig("rev", EffectType.REVERB, mix = 0.18f, params = mapOf("room" to 0.7f, "preDelay" to 22f)),
                ),
            ),
            MixScene(
                "Montée 8D",
                listOf(
                    LayerConfig("o8", EffectType.ORBIT_8D, mix = 0.88f, params = mapOf("speed" to 0.19f, "radius" to 0.95f, "depth" to 0.5f)),
                    LayerConfig("bass", EffectType.BASS_ENHANCE, mix = 0.35f, params = mapOf("boost" to 4f, "harmonics" to 0.3f)),
                ),
            ),
            MixScene("Retour calme", listOf(LayerConfig("p", EffectType.SPATIAL_3D, mix = 0.45f, params = mapOf("width" to 0.4f)))),
        ),
        allowedTypes = setOf(EffectType.SPATIAL_3D, EffectType.ORBIT_8D, EffectType.REVERB, EffectType.BASS_ENHANCE),
        forbiddenTypes = setOf(EffectType.HAAS_SPACE),
        minDwellMs = 14_500L,
        transitionMs = 3_750L,
        curve = TransitionCurve.S_CURVE,
        intensityMin = 0.42f,
        intensityMax = 0.93f,
        unpredictability = 0.28f,
        tempo = MixTempo.EXPERIMENTAL,
        allowedTransitions = setOf("Ouverture 3D>Montée 8D", "Montée 8D>Retour calme", "Retour calme>Ouverture 3D"),
        loop = false,
    )

    private fun richSmart(): SmartConfig = SmartConfig(
        sensitivity = 0.73f,
        enabledProfiles = setOf(ModeId.SPATIAL_3D, ModeId.MOTION_4D, ModeId.ORBIT_8D, ModeId.CINEMA, ModeId.NIGHT),
        minConfidence = 0.52f,
        holdMs = 1_650L,
        minDwellMs = 5_200L,
        locked = true,
        lockedProfile = ModeId.CINEMA,
        adaptiveIntensity = false,
        historyLimit = 27,
    )

    @Test
    fun mixConfigRoundTripsCompletely() {
        val cfg = richMix()
        val json = ProfileCodec.encodeMix(cfg)
        val decoded = ProfileCodec.decodeMixStored(json)
        assertNotNull(decoded)
        assertEquals(cfg, decoded)
        // Spot checks on the fields that define the MIX behavior.
        val d = decoded!!
        assertEquals(3, d.scenes.size)
        assertEquals("Ouverture 3D", d.scenes[0].name)
        assertEquals(mapOf("width" to 0.55f, "depth" to 0.25f, "hrtf" to 0.5f), d.scenes[0].layers[0].params)
        assertEquals(14_500L, d.minDwellMs)
        assertEquals(3_750L, d.transitionMs)
        assertEquals(TransitionCurve.S_CURVE, d.curve)
        assertEquals(MixTempo.EXPERIMENTAL, d.tempo)
        assertEquals(setOf("Ouverture 3D>Montée 8D", "Montée 8D>Retour calme", "Retour calme>Ouverture 3D"), d.allowedTransitions)
        assertFalse(d.loop)
    }

    @Test
    fun smartConfigRoundTripsCompletely() {
        val cfg = richSmart()
        val decoded = ProfileCodec.decodeSmartStored(ProfileCodec.encodeSmart(cfg))
        assertEquals(cfg, decoded)
        // Activation, user parameters and locked behavior profile survive.
        val d = decoded!!
        assertEquals(0.73f, d.sensitivity, 0f)
        assertEquals(0.52f, d.minConfidence, 0f)
        assertEquals(1_650L, d.holdMs)
        assertEquals(5_200L, d.minDwellMs)
        assertTrue(d.locked)
        assertEquals(ModeId.CINEMA, d.lockedProfile)
        assertFalse(d.adaptiveIntensity)
        assertEquals(27, d.historyLimit)
        assertEquals(cfg.enabledProfiles, d.enabledProfiles)
    }

    @Test
    fun corruptedOrFutureDataReturnsNullSoDefaultsAreUsed() {
        val bad = listOf(
            "not json", "{}", "[]", "{broken",
            "\"\"",
            ProfileCodec.encodeMix(richMix()).replace("\"formatVersion\":1", "\"formatVersion\":99"),
            ProfileCodec.encodeSmart(richSmart()).replace("\"formatVersion\":1", "\"formatVersion\":99"),
            ProfileCodec.encodeMix(richMix()).replace("sonicsphere.mix", "other.format"),
            ProfileCodec.encodeSmart(richSmart()).replace("sonicsphere.smart", "other.format"),
            "x".repeat(ProfileCodec.MAX_PAYLOAD_CHARS + 1),
        )
        for (text in bad) {
            assertNull("MIX must be rejected: ${text.take(40)}", ProfileCodec.decodeMixStored(text))
            assertNull("SMART must be rejected: ${text.take(40)}", ProfileCodec.decodeSmartStored(text))
        }
        // A null decode falls back to the documented defaults.
        val mix = ProfileCodec.decodeMixStored("broken") ?: MixConfig()
        val smart = ProfileCodec.decodeSmartStored("broken") ?: SmartConfig()
        assertEquals(MixConfig.defaultScenes().map { it.name }, mix.scenes.map { it.name })
        assertEquals(MixTempo.BALANCED, mix.tempo)
        assertEquals(TransitionCurve.EQUAL_POWER, mix.curve)
        assertEquals(SmartConfig.DEFAULT_PROFILES, smart.enabledProfiles)
        assertEquals(0.5f, smart.sensitivity, 0f)
        assertFalse(smart.locked)
    }

    @Test
    fun olderPayloadWithoutRecentFieldsFallsBackToDefaults() {
        // Data written by an older build only contains the original fields.
        val oldMix = """{"format":"sonicsphere.mix","formatVersion":1,"mix":{"minDwellMs":12000,"transitionMs":3000,"tempo":"DYNAMIC"}}"""
        val mix = ProfileCodec.decodeMixStored(oldMix)
        assertNotNull(mix)
        assertEquals(12_000L, mix!!.minDwellMs)
        assertEquals(3_000L, mix.transitionMs)
        assertEquals(MixTempo.DYNAMIC, mix.tempo)
        // Missing scenes, curve, intensities, loop... keep the defaults.
        assertEquals(MixConfig.defaultScenes().map { it.name }, mix.scenes.map { it.name })
        assertEquals(TransitionCurve.EQUAL_POWER, mix.curve)
        assertTrue(mix.loop)
        assertEquals(EffectType.entries.toSet(), mix.allowedTypes)

        val oldSmart = """{"format":"sonicsphere.smart","formatVersion":1,"smart":{"sensitivity":0.8}}"""
        val smart = ProfileCodec.decodeSmartStored(oldSmart)
        assertNotNull(smart)
        assertEquals(0.8f, smart!!.sensitivity, 0f)
        assertEquals(SmartConfig.DEFAULT_PROFILES, smart.enabledProfiles)
        assertTrue(smart.adaptiveIntensity)
        assertFalse(smart.locked)
        assertNull(smart.lockedProfile)
        assertEquals(SmartConfig().historyLimit, smart.historyLimit)
    }

    @Test
    fun outOfRangeValuesAreClampedOnDecode() {
        val mixJson = JSONObject(
            """{"format":"sonicsphere.mix","formatVersion":1,"mix":{"minDwellMs":5,"transitionMs":999999,"intensityMin":0.9,"intensityMax":0.2,"unpredictability":4,"loop":"nope"}}"""
        )
        val mix = ProfileCodec.decodeMixStored(mixJson.toString())
        assertNotNull(mix)
        assertEquals(1_000L, mix!!.minDwellMs)
        assertEquals(15_000L, mix.transitionMs)
        assertEquals(0.2f, mix.intensityMin, 0f)
        assertEquals(0.9f, mix.intensityMax, 0f)
        assertEquals(1f, mix.unpredictability, 0f)

        val smartJson = """{"format":"sonicsphere.smart","formatVersion":1,"smart":{"sensitivity":9,"minConfidence":-2,"holdMs":999999,"historyLimit":9999,"enabledProfiles":["CINEMA","NOPE"]}}"""
        val smart = ProfileCodec.decodeSmartStored(smartJson)
        assertNotNull(smart)
        assertEquals(1f, smart!!.sensitivity, 0f)
        assertEquals(0f, smart.minConfidence, 0f)
        assertEquals(10_000L, smart.holdMs)
        assertEquals(200, smart.historyLimit)
        assertEquals(setOf(ModeId.CINEMA), smart.enabledProfiles)
    }

    @Test
    fun mixRuntimeStateRoundTripsAndClamps() {
        val s = AutomationRuntimeState(mixSceneIndex = 2, mixPaused = true, mixLocked = false)
        val decoded = ProfileCodec.decodeAutomationState(ProfileCodec.encodeAutomationState(s))
        assertEquals(s, decoded)

        val high = ProfileCodec.decodeAutomationState(
            """{"format":"sonicsphere.automation-state","formatVersion":1,"mix":{"sceneIndex":99,"paused":true,"locked":true}}"""
        )
        assertEquals(ProfileCodec.MAX_SCENES - 1, high!!.mixSceneIndex)
        assertTrue(high.mixPaused)
        assertTrue(high.mixLocked)

        val low = ProfileCodec.decodeAutomationState(
            """{"format":"sonicsphere.automation-state","formatVersion":1,"mix":{"sceneIndex":-4}}"""
        )
        assertEquals(0, low!!.mixSceneIndex)
        assertFalse(low.mixPaused)
        assertFalse(low.mixLocked)

        // Corruption, unknown version or unknown format -> null (defaults are used).
        assertNull(ProfileCodec.decodeAutomationState("garbage"))
        assertNull(ProfileCodec.decodeAutomationState("{}"))
        assertNull(ProfileCodec.decodeAutomationState(
            """{"format":"sonicsphere.automation-state","formatVersion":2,"mix":{"sceneIndex":1}}"""
        ))
        assertNull(ProfileCodec.decodeAutomationState(
            """{"format":"other","formatVersion":1,"mix":{"sceneIndex":1}}"""
        ))
        assertNull(ProfileCodec.decodeAutomationState(ProfileCodec.encodeAutomationState(s).replace("automation-state", "x")))
    }

    @Test
    fun restoredMixConfigReproducesTheSameBehaviorOnAFreshEngine() {
        val cfg = richMix()
        val decoded = ProfileCodec.decodeMixStored(ProfileCodec.encodeMix(cfg))!!

        val original = MixEngine(Random(42))
        original.updateConfig(cfg)
        original.start(1_000L)

        val restored = MixEngine(Random(42))
        restored.updateConfig(decoded)
        restored.start(1_000L, AutomationRuntimeState(mixSceneIndex = 0).mixSceneIndex)

        // Same frames at the same times: timing, scenes, layers, transitions and intensity all match.
        for (t in longArrayOf(1_000L, 5_000L, 12_000L, 15_000L, 16_200L, 18_000L, 30_000L)) {
            val a = original.frame(t)
            val b = restored.frame(t)
            assertEquals("scene at $t", a.sceneName, b.sceneName)
            assertEquals("next scene at $t", a.nextSceneName, b.nextSceneName)
            assertEquals("transition at $t", a.inTransition, b.inTransition)
            assertEquals("progress at $t", a.transitionProgress, b.transitionProgress, 1e-6f)
            assertEquals("dwell at $t", a.dwellMs, b.dwellMs)
            assertEquals("layers at $t", a.layers, b.layers)
            assertEquals("intensity at $t", a.intensity, b.intensity, 1e-6f)
        }
    }

    @Test
    fun mixRestoresScenePauseAndLockOnAFreshEngine() {
        val cfg = richMix()
        val persisted = ProfileCodec.decodeAutomationState(
            ProfileCodec.encodeAutomationState(AutomationRuntimeState(mixSceneIndex = 1, mixPaused = true, mixLocked = true))
        )!!

        val engine = MixEngine(Random(7))
        engine.updateConfig(cfg)
        val now = 50_000L
        val scene = persisted.mixSceneIndex.coerceIn(0, cfg.scenes.size - 1)
        engine.start(now, scene)
        if (persisted.mixPaused) engine.pause(now)
        if (persisted.mixLocked) engine.lock(now)

        assertEquals(1, engine.currentSceneIndex)
        assertTrue(engine.isPaused)
        assertTrue(engine.isLocked)
        val frame = engine.frame(now + 60_000L)
        assertEquals("Montée 8D", frame.sceneName)
        assertTrue(frame.paused)
        assertTrue(frame.locked)
        assertFalse(frame.inTransition)
    }

    @Test
    fun smartStaysLockedOnThePersistedProfileAfterRestart() {
        val cfg = richSmart()
        val decoded = ProfileCodec.decodeSmartStored(ProfileCodec.encodeSmart(cfg))!!

        // Fresh engine after a process restart: same locked profile, no content decision needed.
        val engine = SmartEngine(48000)
        engine.updateConfig(decoded)
        engine.reset()
        assertTrue(decoded.locked)
        assertEquals(ModeId.CINEMA, decoded.lockedProfile)
        assertEquals(ModeId.CINEMA, engine.current().profile)
    }
}
