package com.sonicsphere.core.engine

import com.sonicsphere.core.modes.ModeId
import com.sonicsphere.core.modes.Modes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * v0.6 regression tests for the MIX / SMART automation plans built by [AutomationStack].
 *
 * These plans are what EngineHub sends to EngineCore while MIX or SMART drives the sound.
 * They prove, on the real [EngineCore] output:
 *  - the A/B bypass switch is carried by every automation plan (A/B used to be ignored while
 *    SMART or MIX was active because the bypass flag was hard-coded to false);
 *  - the Home Bass / Clarity / Space quick controls add real DSP layers in MIX and SMART too;
 *  - SMART's decision intensity scales every layer, quick layers included;
 *  - frozen motion (silence) stops the moving layers;
 *  - a bypassed automation plan renders the original signal bit-exact.
 */
class AutomationStackTest {

    private val sr = 48000
    private val block = 256

    private fun eightD(): List<LayerConfig> = Modes.spec(ModeId.ORBIT_8D).layers

    @Test
    fun bypassSwitchIsCarriedByMixAndSmartPlans() {
        val mixOff = AutomationStack.mixPlan(eightD(), "Orbite", bypass = false, bassDb = 0f, clarity = 0f, space = 0f)
        val mixOn = AutomationStack.mixPlan(eightD(), "Orbite", bypass = true, bassDb = 0f, clarity = 0f, space = 0f)
        assertFalse("MIX without bypass must process the signal", mixOff.bypass)
        assertTrue("MIX with bypass ON must return the original signal", mixOn.bypass)
        assertEquals("MIX · Orbite", mixOn.label)

        val smartOff = AutomationStack.smartPlan(eightD(), "8D Orbit", freezeMotion = false, bypass = false, 0f, 0f, 0f, 0.75f, 1f)
        val smartOn = AutomationStack.smartPlan(eightD(), "8D Orbit", freezeMotion = false, bypass = true, 0f, 0f, 0f, 0.75f, 1f)
        assertFalse("SMART without bypass must process the signal", smartOff.bypass)
        assertTrue("SMART with bypass ON must return the original signal", smartOn.bypass)
        assertEquals("SMART · 8D Orbit", smartOn.label)
    }

    @Test
    fun quickToneControlsAddRealLayersInMixAndSmart() {
        val base = eightD()
        val mix = AutomationStack.mixPlan(base, "Orbite", bypass = false, bassDb = 6f, clarity = 0.5f, space = 0.4f)
        assertEquals("quick layers must be appended to the scene layers", base.size + 3, mix.layers.size)
        val types = mix.layers.map { it.type }
        assertTrue(types.contains(EffectType.BASS_ENHANCE))
        assertTrue(types.contains(EffectType.VOCAL_CLARITY))
        assertTrue(types.contains(EffectType.SPATIAL_3D))
        assertEquals(6f, mix.layers.first { it.type == EffectType.BASS_ENHANCE }.param("boost", 0f), 1e-4f)
        assertEquals(3f, mix.layers.first { it.type == EffectType.VOCAL_CLARITY }.param("presence", 0f), 1e-4f)
        assertEquals("MIX does not rescale layers", mix.layers, mix.engineLayers)
        assertEquals("the base layer list must never be modified in place", eightD(), base)

        val smart = AutomationStack.smartPlan(base, "8D Orbit", freezeMotion = false, bypass = false, 6f, 0.5f, 0.4f, 0.75f, 1f)
        assertEquals(base.size + 3, smart.layers.size)
        assertEquals(smart.layers.size, smart.engineLayers.size)
        for (i in smart.layers.indices) {
            assertEquals(
                "SMART decision intensity must scale every layer, quick layers included",
                smart.layers[i].mix * 0.75f,
                smart.engineLayers[i].mix,
                1e-4f,
            )
        }
    }

    @Test
    fun quickToneControlsAreClampedAndIgnoredWhenOff() {
        val base = eightD()
        val off = AutomationStack.withQuickLayers(base, bassDb = 0f, clarity = 0f, space = 0f)
        assertEquals("no quick layer when all quick controls are at zero", base, off)
        val clamped = AutomationStack.withQuickLayers(base, bassDb = 99f, clarity = -2f, space = Float.NaN)
        assertEquals(base.size + 1, clamped.size)
        assertEquals(12f, clamped.last().param("boost", 0f), 1e-4f)
    }

    @Test
    fun frozenMotionStopsOrbitLayersAndKeepsOtherLayers() {
        val eq = LayerConfig(id = "eq", type = EffectType.CUSTOM_EQ, params = mapOf("band3" to 4f))
        val base = eightD() + eq
        val plan = AutomationStack.smartPlan(base, "8D Orbit", freezeMotion = true, bypass = false, 0f, 0f, 0f, 0.75f, 1f)
        val orbit = plan.layers.first { it.type == EffectType.ORBIT_8D }
        assertEquals("speed must be zero when motion is frozen", 0f, orbit.param("speed", 1f), 0f)
        assertEquals("rhythm sync must be zero when motion is frozen", 0f, orbit.param("rhythm", 1f), 0f)
        // Non-moving layers keep their parameters, and the layer list is unchanged.
        assertEquals(base.size, plan.layers.size)
        val eqAfter = plan.layers.first { it.type == EffectType.CUSTOM_EQ }
        assertEquals(eq.params, eqAfter.params)
    }

    @Test
    fun bypassedSmartAndMixPlansRenderTheOriginalSignalBitExact() {
        val plans = listOf(
            AutomationStack.smartPlan(eightD(), "8D Orbit", freezeMotion = false, bypass = true, 6f, 0.5f, 0.4f, 0.75f, 1f),
            AutomationStack.mixPlan(eightD(), "Orbite", bypass = true, bassDb = 6f, clarity = 0.5f, space = 0.4f),
        )
        for (plan in plans) {
            val engine = EngineCore(sr)
            engine.setParams(
                EngineParams(
                    layers = plan.engineLayers,
                    bypass = plan.bypass,
                    masterGainDb = 6f,
                    masterIntensity = 1.5f,
                ),
            )
            val inL = FloatArray(block); val inR = FloatArray(block); val outL = FloatArray(block); val outR = FloatArray(block)
            var state = 987654321L
            for (b in 0 until 40) {
                for (i in 0 until block) {
                    state = state * 6364136223846793005L + 1442695040888963407L
                    inL[i] = ((state shr 40).toInt() / 8388608f) * 0.4f
                    state = state * 6364136223846793005L + 1442695040888963407L
                    inR[i] = ((state shr 40).toInt() / 8388608f) * 0.4f
                }
                val srcL = inL.copyOf(); val srcR = inR.copyOf()
                engine.render(inL, inR, outL, outR, block)
                if (b >= 10) for (i in 0 until block) {
                    assertEquals("${plan.label}: bypass must be bit-exact on L", srcL[i], outL[i], 0f)
                    assertEquals("${plan.label}: bypass must be bit-exact on R", srcR[i], outR[i], 0f)
                }
            }
        }
    }

    @Test
    fun processedSmartPlanIsRealDspAndNeverClips() {
        val plan = AutomationStack.smartPlan(eightD(), "8D Orbit", freezeMotion = false, bypass = false, 6f, 0.5f, 0.4f, 0.75f, 1f)
        val engine = EngineCore(sr)
        engine.setParams(EngineParams(layers = plan.engineLayers, bypass = plan.bypass, masterGainDb = 0f, masterIntensity = 1f))
        val inL = FloatArray(block); val inR = FloatArray(block); val outL = FloatArray(block); val outR = FloatArray(block)
        var phase = 0.0
        var maxDiff = 0.0
        var peak = 0f
        for (b in 0 until 160) {
            for (i in 0 until block) {
                val v = (0.35 * sin(phase) + 0.15 * sin(phase * 2.0)).toFloat()
                phase += 2.0 * PI * 440.0 / sr
                inL[i] = v; inR[i] = v
            }
            engine.render(inL, inR, outL, outR, block)
            if (b >= 20) for (i in 0 until block) {
                assertTrue("non-finite output", outL[i].isFinite() && outR[i].isFinite())
                maxDiff = maxOf(maxDiff, abs(outL[i] - inL[i]).toDouble(), abs(outR[i] - inR[i]).toDouble())
                peak = maxOf(peak, abs(outL[i]), abs(outR[i]))
            }
        }
        assertTrue("the processed plan must really change the signal (maxDiff=$maxDiff)", maxDiff > 0.02)
        assertTrue("output must stay inside 0 dBFS (peak=$peak)", peak <= 1.0f)
    }
}
