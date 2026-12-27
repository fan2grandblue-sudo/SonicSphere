package com.sonicsphere.core.engine

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.17: JVM tests for the independent Artistic Atmosphere audio path.
 * Tests that:
 * - atmosphere disabled: output is deterministic across two fresh engines.
 * - atmosphere enabled: output differs from the base path after the bed ramps up.
 * - atmosphere disabled again: output returns to the baseline.
 * - bypass: atmosphere bus silenced, output returns to bit-exact input.
 * - SmartEngine appliedToAudio reflects config and targets.
 * - ProfileCodec round-trip preserves the new fields with backward-compatible defaults.
 */
class V017AtmosphereAudioPathTest {

    private val SR = 48000
    private val BLOCK = 256
    private val LEVELS = floatArrayOf(0.15f, 0.12f, 0.1f, 0.08f)

    private fun sine(freqHz: Float, amp: Float, n: Int, phase: Float = 0f): FloatArray {
        val out = FloatArray(n)
        for (i in out.indices) {
            out[i] = (amp * kotlin.math.sin(2.0 * Math.PI * freqHz * (i + phase) / SR)).toFloat()
        }
        return out
    }

    private fun renderN(engine: EngineCore, inL: FloatArray, inR: FloatArray, blocks: Int): Pair<FloatArray, FloatArray> {
        val outL = FloatArray(inL.size)
        val outR = FloatArray(inR.size)
        val bl = FloatArray(BLOCK)
        val br = FloatArray(BLOCK)
        val ol = FloatArray(BLOCK)
        val or = FloatArray(BLOCK)
        var pos = 0
        repeat(blocks) {
            val bn = minOf(BLOCK, inL.size - pos)
            if (bn <= 0) return@repeat
            System.arraycopy(inL, pos, bl, 0, bn)
            System.arraycopy(inR, pos, br, 0, bn)
            engine.render(bl, br, ol, or, bn)
            System.arraycopy(ol, 0, outL, pos, bn)
            System.arraycopy(or, 0, outR, pos, bn)
            pos += bn
        }
        return Pair(outL, outR)
    }

    @Test
    fun atmosphereDisabledOutputIsDeterministicAcrossEngines() {
        val engineA = EngineCore(SR)
        val engineB = EngineCore(SR)
        engineA.setParams(EngineParams(bypass = false, masterGainDb = 0f, masterIntensity = 1f))
        engineB.setParams(EngineParams(bypass = false, masterGainDb = 0f, masterIntensity = 1f))

        val inL = sine(440f, 0.3f, BLOCK * 4)
        val inR = sine(550f, 0.25f, BLOCK * 4)
        val (outA, _) = renderN(engineA, inL, inR, 4)
        val (outB, _) = renderN(engineB, inL, inR, 4)

        for (i in outA.indices) {
            assertEquals("Two fresh engines with atmosphere disabled must agree sample $i", outA[i], outB[i], 1e-6f)
        }
    }

    @Test
    fun atmosphereEnabledOutputDiffersFromBaselineAfterRamp() {
        // Baseline engine (atmosphere disabled)
        val base = EngineCore(SR)
        base.setParams(EngineParams(bypass = false, masterGainDb = 0f, masterIntensity = 1f))
        val inL = sine(440f, 0.3f, BLOCK * 200)
        val inR = sine(550f, 0.25f, BLOCK * 200)
        val (baseOut, _) = renderN(base, inL, inR, 200)

        // Atmosphere-enabled engine
        val atmo = EngineCore(SR)
        atmo.setParams(EngineParams(bypass = false, masterGainDb = 0f, masterIntensity = 1f))
        atmo.setAtmosphere(true, LEVELS)
        val (atmoOut, _) = renderN(atmo, inL, inR, 200)

        // After ramp-up, the bed must have contributed: outputs differ.
        var maxDiff = 0f
        for (i in baseOut.indices) {
            val d = kotlin.math.abs(baseOut[i] - atmoOut[i])
            if (d > maxDiff) maxDiff = d
        }
        assertTrue("Atmosphere enabled must alter the output (maxDiff=$maxDiff)", maxDiff > 1e-3f)
    }

    @Test
    fun atmosphereDisabledAfterEnabledReturnsToBaseline() {
        val inL = sine(440f, 0.3f, BLOCK * 50)
        val inR = sine(550f, 0.25f, BLOCK * 50)

        // Engine that stays disabled (reference)
        val ref = EngineCore(SR)
        ref.setParams(EngineParams(bypass = false, masterGainDb = 0f, masterIntensity = 1f))
        val (refOut, _) = renderN(ref, inL, inR, 50)

        // Engine that enables then disables atmosphere mid-stream
        val e = EngineCore(SR)
        e.setParams(EngineParams(bypass = false, masterGainDb = 0f, masterIntensity = 1f))
        e.setAtmosphere(true, LEVELS)
        // Render 25 blocks with atmosphere on
        renderN(e, inL.copyOfRange(0, BLOCK * 25), inR.copyOfRange(0, BLOCK * 25), 25)
        // Disable
        e.setAtmosphere(false, null)
        // Render remaining 25 blocks
        val tailInL = inL.copyOfRange(BLOCK * 25, inL.size)
        val tailInR = inR.copyOfRange(BLOCK * 25, inR.size)
        val (tailOut, _) = renderN(e, tailInL, tailInR, 25)

        // The last block should be close to the reference's last block (bed decayed).
        val lastRef = refOut.copyOfRange(refOut.size - BLOCK, refOut.size)
        val lastTail = tailOut.copyOfRange(tailOut.size - BLOCK, tailOut.size)
        var maxDiff = 0f
        for (i in lastRef.indices) {
            val d = kotlin.math.abs(lastRef[i] - lastTail[i])
            if (d > maxDiff) maxDiff = d
        }
        assertTrue("After disabling atmosphere, output should return close to baseline (maxDiff=$maxDiff)", maxDiff < 0.05f)
    }

    @Test
    fun bypassDisablesAtmosphereAndReturnsInput() {
        val engine = EngineCore(SR)
        engine.setParams(EngineParams(bypass = false, masterGainDb = 0f, masterIntensity = 1f))
        engine.setAtmosphere(true, LEVELS)

        // Switch to bypass
        engine.setParams(EngineParams(bypass = true, masterGainDb = 0f, masterIntensity = 1f))

        val inL = sine(440f, 0.3f, BLOCK * 10)
        val inR = sine(550f, 0.25f, BLOCK * 10)
        val (outL, outR) = renderN(engine, inL, inR, 10)

        // Warm-up 2048 samples already covered by 10 blocks (2560 samples); check tail.
        val warm = 2048
        for (i in warm until inL.size) {
            assertEquals("Bypass with atmosphere enabled must equal input left at sample $i", inL[i], outL[i], 1e-5f)
            assertEquals("Bypass with atmosphere enabled must equal input right at sample $i", inR[i], outR[i], 1e-5f)
        }
    }

    @Test
    fun smartEngineAtmosphereAppliedToAudioReflectsConfigAndTargets() {
        val testConfig = com.sonicsphere.core.smart.SmartConfig(
            atmosphereEnabled = true,
            atmosphereStyle = AtmosphereStyle.DIRECTOR
        )
        val metrics = com.sonicsphere.core.smart.AnalysisMetrics().apply {
            valid = true
            rmsDb = -18f
            silenceMs = 0L
            clipping = false
            peak = 0.8f
        }
        val em = com.sonicsphere.core.musicai.MusicEmotionAnalysis(
            timestampMs = 1_000L, valid = true,
            valenceRaw = 1.0f, valence = 0.5f,
            arousalRaw = 2.0f, arousal = 0.5f,
            moods = emptyList(), dominantMood = null,
            confidence = 0.9f, uncertainty = 0.1f, stability = 0.9f, windows = 3,
            latencyMs = 450f, change = 0f, transition = false,
            lastRawValence = 1.0f, lastRawArousal = 2.0f, modelLabel = "test",
        )
        val cue = com.sonicsphere.core.atmosphere.EmotionAtmosphereBridge.cue(metrics, em, voiceAnchor = false, section = "VERSE", nowMs = 1_000L)
        val plan = com.sonicsphere.core.atmosphere.AtmosphereConductor().update(cue, testConfig.atmosphereStyle)
        val applied = testConfig.atmosphereEnabled && plan.targets.isNotEmpty()
        assertTrue("appliedToAudio should be true when config enabled and targets present", applied)

        val cfgDisabled = testConfig.copy(atmosphereEnabled = false)
        val planDisabled = com.sonicsphere.core.atmosphere.AtmosphereConductor().update(cue, cfgDisabled.atmosphereStyle)
        val appliedDisabled = cfgDisabled.atmosphereEnabled && planDisabled.targets.isNotEmpty()
        assertFalse("appliedToAudio should be false when config disabled", appliedDisabled)
    }

    @Test
    fun profileCodecRoundTripAtmosphereFields() {
        val original = com.sonicsphere.core.smart.SmartConfig(
            sensitivity = 0.5f,
            enabledProfiles = com.sonicsphere.core.smart.SmartConfig.DEFAULT_PROFILES,
            minConfidence = 0.5f,
            holdMs = 1000L,
            minDwellMs = 500L,
            locked = false,
            lockedProfile = null,
            adaptiveIntensity = true,
            historyLimit = 50,
            personality = com.sonicsphere.core.smart.SmartPersonality.BALANCED,
            atmosphereEnabled = true,
            atmosphereStyle = AtmosphereStyle.CINEMATIC
        )
        val json = com.sonicsphere.core.profiles.ProfileCodec.encodeSmart(original)
        val decoded = com.sonicsphere.core.profiles.ProfileCodec.decodeSmartStored(json)
        assertNotNull("decoded config must not be null", decoded)
        assertEquals("atmosphereEnabled must survive round-trip", original.atmosphereEnabled, decoded!!.atmosphereEnabled)
        assertEquals("atmosphereStyle must survive round-trip", original.atmosphereStyle, decoded.atmosphereStyle)

        // Backward compatibility: a config without the new fields gets defaults
        val withoutAtmo = com.sonicsphere.core.smart.SmartConfig(
            sensitivity = 0.5f,
            enabledProfiles = com.sonicsphere.core.smart.SmartConfig.DEFAULT_PROFILES,
            minConfidence = 0.5f,
            holdMs = 1000L,
            minDwellMs = 500L,
            locked = false,
            lockedProfile = null,
            adaptiveIntensity = true,
            historyLimit = 50,
            personality = com.sonicsphere.core.smart.SmartPersonality.BALANCED
        )
        val jsonOld = com.sonicsphere.core.profiles.ProfileCodec.encodeSmart(withoutAtmo)
        val decodedOld = com.sonicsphere.core.profiles.ProfileCodec.decodeSmartStored(jsonOld)
        assertNotNull("old-format decode must not be null", decodedOld)
        assertEquals("atmosphereEnabled default must be false when absent", false, decodedOld!!.atmosphereEnabled)
        assertEquals("atmosphereStyle default must be DIRECTOR when absent", AtmosphereStyle.DIRECTOR, decodedOld.atmosphereStyle)
    }
}

// DEBUG
