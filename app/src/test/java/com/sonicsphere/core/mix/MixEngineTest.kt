package com.sonicsphere.core.mix

import com.sonicsphere.core.engine.EffectType
import com.sonicsphere.core.engine.LayerConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * JVM unit tests for the MIX automation engine (state machine, crossfades,
 * anti-oscillation, pause/lock/manual return, tempo presets, history).
 * Pure Kotlin, deterministic Random seeds, no Android dependency, no sleeps.
 */
class MixEngineTest {

    private fun engine(seed: Long = 42L) = MixEngine(Random(seed))

    private fun detConfig(
        unpredictability: Float = 0f,
        tempo: MixTempo = MixTempo.BALANCED,
        loop: Boolean = true,
    ) = MixConfig(unpredictability = unpredictability, tempo = tempo, loop = loop)

    private fun orbit(id: String, mix: Float, speed: Float, gainDb: Float = 0f) =
        LayerConfig(id = id, type = EffectType.ORBIT_4D, mix = mix, gainDb = gainDb, params = mapOf("speed" to speed))

    private fun layerMix(frame: MixFrame, type: EffectType): Float =
        frame.layers.firstOrNull { it.type == type }?.mix ?: 0f

    /** Scene names in the order they become active (transition frames report the outgoing scene). */
    private fun sceneTimeline(eng: MixEngine, endMs: Long, stepMs: Long = 50L): List<Pair<Long, String>> {
        val out = ArrayList<Pair<Long, String>>()
        var t = 0L
        while (t <= endMs) {
            val f = eng.frame(t)
            if (!f.inTransition && (out.isEmpty() || out.last().second != f.sceneName)) out.add(t to f.sceneName)
            t += stepMs
        }
        return out
    }

    // ------------------------------------------------------------------ catalogue

    @Test
    fun defaultConfigHasDocumentedScenes() {
        val scenes = MixConfig.defaultScenes()
        assertEquals(listOf("Calme 3D", "Rythmé 4D", "Refrain 8D", "Retour calme"), scenes.map { it.name })
        assertTrue(scenes.all { it.layers.isNotEmpty() })
        assertEquals(scenes, MixConfig().scenes)
        assertEquals("Calme 3D", MixScene("Calme 3D", emptyList()).name)
    }

    @Test
    fun frameBeforeStartAndAfterStopIsEmpty() {
        val eng = engine()
        val idle = eng.frame(0)
        assertEquals("—", idle.sceneName)
        assertTrue(idle.layers.isEmpty())
        assertFalse(idle.inTransition)
        assertFalse(eng.isRunning)

        eng.updateConfig(detConfig())
        eng.start(0, 1)
        assertTrue(eng.isRunning)
        assertEquals("Rythmé 4D", eng.frame(0).sceneName)
        eng.stop()
        assertFalse(eng.isRunning)
        assertTrue(eng.frame(100).layers.isEmpty())
    }

    // ------------------------------------------------------------------ dwell & transitions

    @Test
    fun firstSceneStaysForDwellThenTransitionStarts() {
        val eng = engine()
        eng.updateConfig(detConfig())
        eng.start(0)

        val f0 = eng.frame(0)
        assertEquals("Calme 3D", f0.sceneName)
        assertFalse(f0.inTransition)
        assertEquals(10_000L, f0.dwellMs)
        assertEquals("Rythmé 4D", f0.nextSceneName)
        assertEquals(0.55f, f0.intensity, 1e-4f)
        assertEquals(0.55f * 0.55f, layerMix(f0, EffectType.SPATIAL_3D), 1e-4f)

        assertFalse(eng.frame(5_000).inTransition)
        assertFalse(eng.frame(9_900).inTransition)

        val start = eng.frame(10_000)
        assertTrue(start.inTransition)
        assertEquals("Calme 3D", start.sceneName)
        assertEquals("Rythmé 4D", start.nextSceneName)
        assertEquals(0f, start.transitionProgress, 1e-5f)
        assertEquals(1f, start.intensity, 1e-4f)
        assertTrue(eng.history.any { it.reason.startsWith("Transition") && it.from == "Calme 3D" && it.to == "Rythmé 4D" })
    }

    @Test
    fun transitionBlendsLayersAndFinishesOnNextScene() {
        val eng = engine()
        eng.updateConfig(detConfig())
        eng.start(0)

        eng.frame(10_000) // starts the transition 0 -> 1
        val early = eng.frame(10_250)
        assertTrue(early.inTransition)

        val mid = eng.frame(11_250)
        assertTrue(mid.inTransition)
        assertEquals(0.5f, mid.transitionProgress, 1e-3f)
        assertEquals("Calme 3D", mid.sceneName)
        assertEquals("Rythmé 4D", mid.nextSceneName)
        val expectedSpatial = 0.55f * cos((PI / 4).toFloat())
        val expectedOrbit = 0.75f * 0.55f * sin((PI / 4).toFloat())
        val expectedBass = 0.30f * 0.55f * sin((PI / 4).toFloat())
        assertEquals(expectedSpatial, layerMix(mid, EffectType.SPATIAL_3D), 1e-4f)
        assertEquals(expectedOrbit, layerMix(mid, EffectType.ORBIT_4D), 1e-4f)
        assertEquals(expectedBass, layerMix(mid, EffectType.BASS_ENHANCE), 1e-4f)
        assertTrue(mid.layers.isNotEmpty())
        assertTrue(mid.intensity >= 0.55f && mid.intensity <= 1f)

        val late = eng.frame(12_250)
        assertTrue(late.inTransition)
        assertTrue(layerMix(late, EffectType.ORBIT_4D) > layerMix(early, EffectType.ORBIT_4D))
        assertTrue(layerMix(late, EffectType.SPATIAL_3D) < layerMix(early, EffectType.SPATIAL_3D))
        assertFalse("no empty blend mid-transition", late.layers.isEmpty())

        val done = eng.frame(12_500)
        assertFalse(done.inTransition)
        assertEquals("Rythmé 4D", done.sceneName)
        assertEquals(0L, done.sceneElapsedMs)
        assertEquals(0.55f, done.intensity, 1e-4f)
        assertEquals(0.75f * 0.55f, layerMix(done, EffectType.ORBIT_4D), 1e-4f)
        assertEquals(0.30f * 0.55f, layerMix(done, EffectType.BASS_ENHANCE), 1e-4f)
        assertTrue(done.layers.none { it.type == EffectType.SPATIAL_3D })
        // Layer ids are normalised for automation layers.
        assertTrue(done.layers.all { it.id == "mix_${it.type.name.lowercase()}" })
    }

    // ------------------------------------------------------------------ blendLayers (internal, visible in tests)

    @Test
    fun blendLayersLinearAverageAndParamInterpolation() {
        val eng = engine()
        val a = listOf(orbit("a", 0.8f, 0.1f, gainDb = 2f))
        val b = listOf(orbit("b", 0.4f, 0.3f, gainDb = -2f))
        val out = eng.blendLayers(a, b, 0.5f, TransitionCurve.LINEAR, 1f, 1f)
        assertEquals(1, out.size)
        val l = out[0]
        assertEquals(EffectType.ORBIT_4D, l.type)
        assertEquals("mix_orbit_4d", l.id)
        assertTrue(l.enabled)
        assertEquals(0.6f, l.mix, 1e-4f)
        assertEquals(0f, l.gainDb, 1e-4f)
        assertEquals(0.2f, l.param("speed", -1f), 1e-4f)
        // Spec keys missing from both inputs fall back to their documented defaults.
        assertEquals(0.8f, l.param("radius", -1f), 1e-4f)
        assertEquals(0, l.order)
    }

    @Test
    fun blendLayersEqualPowerCurve() {
        val eng = engine()
        val a = listOf(orbit("a", 0.8f, 0.1f))
        val b = listOf(orbit("b", 0.4f, 0.1f))
        val out = eng.blendLayers(a, b, 0.5f, TransitionCurve.EQUAL_POWER, 1f, 1f)
        val expected = 0.8f * cos((PI / 4).toFloat()) + 0.4f * sin((PI / 4).toFloat())
        assertEquals(1, out.size)
        assertEquals(expected, out[0].mix, 1e-3f)
        // Equal power keeps constant energy for two equal layers.
        val ea = eng.blendLayers(listOf(orbit("a", 1f, 0.1f)), listOf(orbit("b", 1f, 0.1f)), 0.5f, TransitionCurve.EQUAL_POWER, 1f, 1f)
        assertEquals(1f, ea[0].mix, 1e-3f) // 1.414 clamped to 1.0 (wet amount cannot exceed 1)
    }

    @Test
    fun blendLayersSCurve() {
        val eng = engine()
        val a = listOf(orbit("a", 0.8f, 0.1f))
        val b = listOf(orbit("b", 0.4f, 0.3f))
        val out = eng.blendLayers(a, b, 0.25f, TransitionCurve.S_CURVE, 1f, 1f)
        // s = t^2 (3 - 2t) = 0.0625 * 2.5 = 0.15625
        val s = 0.15625f
        assertEquals(1, out.size)
        assertEquals(0.8f * (1f - s) + 0.4f * s, out[0].mix, 1e-4f)
        assertEquals(0.7375f, out[0].mix, 1e-4f)
        assertEquals(0.1f + 0.2f * s, out[0].param("speed", -1f), 1e-4f)
    }

    @Test
    fun blendLayersOneSidedLayersFadeAndRespectIntensity() {
        val eng = engine()
        val a = listOf(
            orbit("a", 0.8f, 0.1f),
            LayerConfig("r", EffectType.REVERB, mix = 0.3f, params = mapOf("room" to 0.6f)),
        )
        val b = listOf(
            orbit("b", 0.4f, 0.3f),
            LayerConfig("bass", EffectType.BASS_ENHANCE, mix = 0.5f, params = mapOf("boost" to 4f)),
        )

        val atStart = eng.blendLayers(a, b, 0f, TransitionCurve.LINEAR, 1f, 1f)
        assertEquals(setOf(EffectType.ORBIT_4D, EffectType.REVERB), atStart.map { it.type }.toSet())
        assertEquals(0.8f, layerMixOf(atStart, EffectType.ORBIT_4D), 1e-4f)
        assertEquals(0.3f, layerMixOf(atStart, EffectType.REVERB), 1e-4f)

        val atEnd = eng.blendLayers(a, b, 1f, TransitionCurve.LINEAR, 1f, 1f)
        assertEquals(setOf(EffectType.ORBIT_4D, EffectType.BASS_ENHANCE), atEnd.map { it.type }.toSet())
        assertEquals(0.4f, layerMixOf(atEnd, EffectType.ORBIT_4D), 1e-4f)
        assertEquals(0.5f, layerMixOf(atEnd, EffectType.BASS_ENHANCE), 1e-4f)

        val withIntensity = eng.blendLayers(a, b, 0.5f, TransitionCurve.EQUAL_POWER, 0.5f, 1f)
        val c = cos((PI / 4).toFloat())
        val s = sin((PI / 4).toFloat())
        assertEquals(0.8f * 0.5f * c + 0.4f * 1f * s, layerMixOf(withIntensity, EffectType.ORBIT_4D), 1e-4f)
        assertEquals(0.3f * 0.5f * c, layerMixOf(withIntensity, EffectType.REVERB), 1e-4f)
        assertEquals(0.5f * 1f * s, layerMixOf(withIntensity, EffectType.BASS_ENHANCE), 1e-4f)
        // Ordering is contiguous.
        assertEquals(withIntensity.indices.toList(), withIntensity.map { it.order })
    }

    @Test
    fun blendLayersClampsMixAndSkipsForbiddenOrDisallowedTypes() {
        val eng = engine()
        val a = listOf(
            orbit("a", 0.8f, 0.1f),
            LayerConfig("r", EffectType.REVERB, mix = 0.3f, params = mapOf("room" to 0.6f)),
        )
        val b = listOf(
            orbit("b", 0.4f, 0.3f),
            LayerConfig("bass", EffectType.BASS_ENHANCE, mix = 0.5f, params = mapOf("boost" to 4f)),
        )
        // Clamping of the wet amount.
        val clamped = eng.blendLayers(listOf(orbit("x", 1f, 0.1f)), listOf(orbit("y", 1f, 0.1f)), 0.5f, TransitionCurve.EQUAL_POWER, 1f, 1f)
        assertEquals(1f, clamped[0].mix, 0f)

        // forbiddenTypes removes REVERB, allowedTypes removes everything except ORBIT_4D.
        eng.updateConfig(
            MixConfig(
                forbiddenTypes = setOf(EffectType.REVERB),
                allowedTypes = EffectType.entries.toSet() - EffectType.BASS_ENHANCE,
            )
        )
        val filtered = eng.blendLayers(a, b, 0.5f, TransitionCurve.LINEAR, 1f, 1f)
        assertEquals(listOf(EffectType.ORBIT_4D), filtered.map { it.type })
        assertEquals(0.6f, filtered[0].mix, 1e-4f)
    }

    private fun layerMixOf(layers: List<LayerConfig>, type: EffectType): Float =
        layers.firstOrNull { it.type == type }?.mix ?: 0f

    // ------------------------------------------------------------------ continuity & anti-oscillation

    @Test
    fun tickLoopHasNoMixJumpsAndNoImmediateReturn() {
        val eng = engine(7)
        eng.updateConfig(MixConfig(unpredictability = 0.5f, tempo = MixTempo.DYNAMIC, minDwellMs = 4_000L, transitionMs = 1_500L))
        eng.start(0)
        var prev: MixFrame? = null
        val finished = ArrayList<Int>()
        var wasTransition = false
        var maxDelta = 0f
        var t = 0L
        while (t <= 60_000L) {
            val f = eng.frame(t)
            prev?.let { p ->
                for (type in EffectType.entries) {
                    val d = abs(layerMix(f, type) - layerMix(p, type))
                    if (d > maxDelta) maxDelta = d
                }
            }
            if (wasTransition && !f.inTransition) finished.add(f.sceneIndex)
            wasTransition = f.inTransition
            prev = f
            t += 20
        }
        assertTrue("mix jump between two 20 ms ticks was $maxDelta", maxDelta <= 0.25f)
        assertTrue("expected several transitions, got $finished", finished.size >= 4)
        for (i in 1 until finished.size) {
            assertNotEquals("two consecutive transitions went to the same scene: $finished", finished[i - 1], finished[i])
        }
        // Anti-oscillation: A -> B -> A is never chosen while other scenes exist (4 scenes here).
        for (i in 2 until finished.size) {
            assertFalse("immediate return to a previous scene: $finished", finished[i] == finished[i - 2])
        }
    }

    @Test
    fun identicalSceneSignaturesAreNeverChained() {
        // Scene B has the same effect set as scene A (SPATIAL_3D only): A -> B must be skipped.
        val scenes = listOf(
            MixScene("A 3D", listOf(LayerConfig("s", EffectType.SPATIAL_3D, mix = 0.5f, params = mapOf("width" to 0.5f)))),
            MixScene("B 3D bis", listOf(LayerConfig("s2", EffectType.SPATIAL_3D, mix = 0.9f, params = mapOf("width" to 0.9f)))),
            MixScene("C Reverb", listOf(LayerConfig("r", EffectType.REVERB, mix = 0.3f, params = mapOf("room" to 0.6f)))),
        )
        val eng = engine()
        eng.updateConfig(MixConfig(scenes = scenes, unpredictability = 0f, minDwellMs = 2_000L, transitionMs = 500L))
        eng.start(0)
        val timeline = sceneTimeline(eng, 20_000L)
        val names = timeline.map { it.second }
        assertFalse("A and B share the same signature and must not follow each other: $names",
            names.zipWithNext().any { (a, b) -> (a == "A 3D" && b == "B 3D bis") || (a == "B 3D bis" && b == "A 3D") })
        assertTrue(names.contains("C Reverb"))
    }

    // ------------------------------------------------------------------ pause / lock / manual return

    @Test
    fun pauseFreezesAndResumeContinuesWithoutJump() {
        val eng = engine()
        eng.updateConfig(detConfig())
        eng.start(0)
        eng.frame(0)
        eng.frame(2_000)
        val before = eng.frame(4_000)
        eng.pause(4_000)
        assertTrue(eng.isPaused)
        val p1 = eng.frame(4_000)
        val p2 = eng.frame(9_000)
        assertTrue(p1.paused)
        assertTrue(p2.paused)
        assertEquals(p1, p2)
        assertEquals(before.sceneName, p2.sceneName)
        assertEquals(before.intensity, p2.intensity, 1e-5f)
        assertEquals(before.layers, p2.layers)

        eng.resume(9_000)
        assertFalse(eng.isPaused)
        val r = eng.frame(9_000)
        assertFalse(r.paused)
        assertEquals(before.sceneElapsedMs, r.sceneElapsedMs)
        assertEquals(before.layers, r.layers)
        assertFalse(r.inTransition)
        assertFalse(eng.frame(14_900).inTransition)
        assertTrue(eng.frame(15_000).inTransition) // sceneStartMs was shifted by the 5 s pause
        assertTrue(eng.history.any { it.reason == "Pause" })
        assertTrue(eng.history.any { it.reason == "Reprise" })
    }

    @Test
    fun lockPreventsTransitionsUntilUnlocked() {
        val eng = engine()
        eng.updateConfig(detConfig())
        eng.start(0)
        eng.lock(0)
        assertTrue(eng.isLocked)
        var t = 0L
        while (t <= 30_000L) {
            val f = eng.frame(t)
            assertFalse("transition started while locked at t=$t", f.inTransition)
            assertEquals("Calme 3D", f.sceneName)
            assertTrue(f.locked)
            t += 100
        }
        eng.unlock(30_000)
        assertFalse(eng.isLocked)
        assertFalse(eng.frame(30_000).inTransition)
        assertFalse(eng.frame(39_900).inTransition)
        assertTrue(eng.frame(40_000).inTransition)
        assertTrue(eng.history.any { it.reason == "Verrouillage temporaire" })
        assertTrue(eng.history.any { it.reason == "Déverrouillage" })
    }

    @Test
    fun forceSceneCrossfadesQuicklyAndLogsManualReturn() {
        val eng = engine()
        eng.updateConfig(detConfig())
        eng.start(0)
        eng.frame(1_000)
        eng.forceScene(1_000, 2)
        val f = eng.frame(1_000)
        assertTrue(f.inTransition)
        assertEquals("Calme 3D", f.sceneName)
        assertEquals("Refrain 8D", f.nextSceneName)
        assertEquals(0f, f.transitionProgress, 1e-5f)
        assertTrue(eng.frame(1_350).inTransition)
        val done = eng.frame(1_700)
        assertFalse(done.inTransition)
        assertEquals("Refrain 8D", done.sceneName)
        assertTrue(eng.history.any { it.reason == "Retour manuel" && it.from == "Calme 3D" && it.to == "Refrain 8D" })
    }

    @Test
    fun forceSceneToCurrentRestartsDwellWithoutTransition() {
        val eng = engine()
        eng.updateConfig(detConfig())
        eng.start(0)
        eng.frame(5_000)
        eng.forceScene(5_000, 0)
        val f = eng.frame(5_000)
        assertFalse(f.inTransition)
        assertEquals(0L, f.sceneElapsedMs)
        assertFalse(eng.frame(14_900).inTransition)
        assertTrue(eng.frame(15_000).inTransition)
    }

    // ------------------------------------------------------------------ configuration rules

    @Test
    fun nonLoopingMixStopsOnLastScene() {
        val eng = engine()
        eng.updateConfig(detConfig(loop = false))
        eng.start(0)
        val timeline = sceneTimeline(eng, 90_000)
        assertEquals(
            listOf("Calme 3D", "Rythmé 4D", "Refrain 8D", "Retour calme"),
            timeline.map { it.second },
        )
        val late = eng.frame(120_000)
        assertEquals("Retour calme", late.sceneName)
        assertFalse(late.inTransition)
    }

    @Test
    fun allowedTransitionsRestrictsNextScene() {
        val eng = engine()
        eng.updateConfig(detConfig().copy(allowedTransitions = setOf("Calme 3D>Refrain 8D")))
        eng.start(0)
        eng.frame(9_900)
        val start = eng.frame(10_000)
        assertTrue(start.inTransition)
        assertEquals("Refrain 8D", start.nextSceneName)
        val done = eng.frame(12_600)
        assertFalse(done.inTransition)
        assertEquals("Refrain 8D", done.sceneName)
        var t = 12_700L
        while (t <= 40_000L) {
            val f = eng.frame(t)
            assertFalse("no other transition is allowed from Refrain 8D (t=$t)", f.inTransition)
            assertEquals("Refrain 8D", f.sceneName)
            t += 100
        }
    }

    @Test
    fun forbiddenTypesAreRemovedFromScenesAndTransitions() {
        val eng = engine()
        eng.updateConfig(MixConfig(unpredictability = 0f, forbiddenTypes = setOf(EffectType.BASS_ENHANCE)))
        eng.start(0)
        eng.frame(10_000) // transition 0 -> 1 starts
        val mid = eng.frame(11_250)
        assertTrue(mid.inTransition)
        assertTrue(mid.layers.none { it.type == EffectType.BASS_ENHANCE })
        val scene1 = eng.frame(12_500)
        assertFalse(scene1.inTransition)
        assertEquals("Rythmé 4D", scene1.sceneName)
        assertEquals(listOf(EffectType.ORBIT_4D), scene1.layers.map { it.type })
        assertEquals(0.75f * 0.55f, scene1.layers[0].mix, 1e-4f)
    }

    @Test
    fun intensityAlwaysWithinConfiguredBounds() {
        val eng = engine(11)
        eng.updateConfig(
            MixConfig(
                unpredictability = 0.6f, intensityMin = 0.4f, intensityMax = 0.85f,
                minDwellMs = 3_000L, transitionMs = 1_000L,
            )
        )
        eng.start(0)
        var t = 0L
        var worst = ""
        while (t <= 45_000L) {
            val f = eng.frame(t)
            if (f.intensity < 0.4f - 1e-4f || f.intensity > 0.85f + 1e-4f) {
                worst = "t=$t intensity=${f.intensity}"
                break
            }
            t += 50
        }
        assertEquals("", worst)
    }

    @Test
    fun tempoPresetsScaleDwellAndTransition() {
        // STABLE: dwell = 10000 * 1.6 = 16000 ms, transition = 2000 * 1.4 = 2800 ms.
        val stable = engine()
        stable.updateConfig(MixConfig(unpredictability = 0f, tempo = MixTempo.STABLE, minDwellMs = 10_000L, transitionMs = 2_000L))
        stable.start(0)
        assertEquals(16_000L, stable.frame(0).dwellMs)
        assertFalse(stable.frame(15_900).inTransition)
        assertTrue(stable.frame(16_000).inTransition)
        assertTrue(stable.frame(18_700).inTransition)
        assertFalse(stable.frame(18_800).inTransition)

        // DYNAMIC: dwell = 6000 ms, transition = 1600 ms.
        val dynamic = engine()
        dynamic.updateConfig(MixConfig(unpredictability = 0f, tempo = MixTempo.DYNAMIC, minDwellMs = 10_000L, transitionMs = 2_000L))
        dynamic.start(0)
        assertEquals(6_000L, dynamic.frame(0).dwellMs)
        assertFalse(dynamic.frame(5_900).inTransition)
        assertTrue(dynamic.frame(6_000).inTransition)
        assertTrue(dynamic.frame(7_500).inTransition)
        assertFalse(dynamic.frame(7_600).inTransition)

        // EXPERIMENTAL: dwell = 4000 ms.
        val experimental = engine()
        experimental.updateConfig(MixConfig(unpredictability = 0f, tempo = MixTempo.EXPERIMENTAL, minDwellMs = 10_000L, transitionMs = 2_000L))
        experimental.start(0)
        assertEquals(4_000L, experimental.frame(0).dwellMs)
        assertFalse(experimental.frame(3_900).inTransition)
        assertTrue(experimental.frame(4_000).inTransition)

        // Transitions are never shorter than the 250 ms floor, dwell never shorter than 500 ms.
        val short = engine()
        short.updateConfig(MixConfig(unpredictability = 0f, transitionMs = 10L, minDwellMs = 100L))
        short.start(0)
        assertEquals(500L, short.frame(0).dwellMs)
        assertFalse(short.frame(499).inTransition)
        assertTrue(short.frame(500).inTransition)
        assertTrue(short.frame(749).inTransition)
        assertFalse(short.frame(750).inTransition)
    }

    // ------------------------------------------------------------------ history

    @Test
    fun historyRecordsEventsAndCanBeCleared() {
        val eng = engine()
        eng.updateConfig(detConfig())
        eng.start(0)
        assertEquals(1, eng.history.size)
        assertEquals("Démarrage MIX", eng.history[0].reason)
        eng.frame(10_000)
        eng.frame(12_500)
        eng.frame(22_500)
        assertTrue(eng.history.size >= 3)
        assertTrue(eng.history.all { it.reason.isNotBlank() })
        assertTrue(eng.history.any { it.reason.startsWith("Transition") && it.from == "Rythmé 4D" && it.to == "Refrain 8D" })
        eng.clearHistory()
        assertTrue(eng.history.isEmpty())
        // start() adds a fresh event after a manual clear.
        eng.start(50_000)
        assertEquals(1, eng.history.size)
        assertEquals("Démarrage MIX", eng.history[0].reason)
    }

    @Test
    fun historyIsBoundedToFiftyEvents() {
        val eng = engine()
        eng.updateConfig(MixConfig(unpredictability = 0f, minDwellMs = 500L, transitionMs = 250L))
        eng.start(0)
        var t = 0L
        while (t <= 120_000L) {
            eng.frame(t)
            t += 50
        }
        assertEquals(50, eng.history.size)
        assertNotNull(eng.history.last())
    }
}
