package com.sonicsphere.core.engine

import com.sonicsphere.audio.CaptureTelemetry
import com.sonicsphere.core.modes.ModeId
import com.sonicsphere.core.modes.Modes
import com.sonicsphere.core.smart.SmartEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

/** v0.7.3 regression tests: new spatial modes, 360° gain staging, SMART explainability. */
class V073FeaturesTest {

    @Test
    fun horizonIsSpatialDistanceModeWithDampingAndNoMotion() {
        val spec = Modes.spec(ModeId.HORIZON)
        assertTrue(spec.layers.any { it.type == EffectType.BINAURAL })
        assertTrue(spec.layers.any { it.type == EffectType.REVERB })
        assertTrue("HORIZON must not rotate", spec.layers.none { it.type == EffectType.ORBIT_4D || it.type == EffectType.ORBIT_8D })
        val reverb = spec.layers.first { it.type == EffectType.REVERB }
        assertTrue("HORIZON reverb must be damped and subtle", reverb.param("damping", 0f) >= 0.6f && reverb.mix <= 0.25f)
    }

    @Test
    fun ambientIsEnvelopingWithoutPermanentOrbitAndFocusKeepsMid() {
        val ambient = Modes.spec(ModeId.AMBIENT)
        assertTrue(ambient.layers.none { it.type == EffectType.ORBIT_4D || it.type == EffectType.ORBIT_8D })
        assertTrue(ambient.layers.any { it.type == EffectType.IMMERSIVE })
        val focus = Modes.spec(ModeId.FOCUS)
        val immersive = focus.layers.first { it.type == EffectType.IMMERSIVE }
        assertTrue("FOCUS must stay mostly mid/center", immersive.param("width", 1f) <= 0.4f && immersive.mix <= 0.5f)
        val spatial = focus.layers.first { it.type == EffectType.SPATIAL_3D }
        assertTrue("FOCUS must keep stereo image", spatial.param("stereoKeep", 0f) >= 0.7f)
    }

    @Test
    fun immersive360KeepsHeadroomOnDenseStereoAndMono() {
        for (mono in listOf(false, true)) {
            val e = EngineCore(sampleRate = 48000, maxFrames = 256)
            e.setParams(EngineParams(layers = Modes.spec(ModeId.IMMERSIVE_360).layers, bypass = false, limiterCeiling = 0.97f, masterIntensity = 1.5f))
            val bl = FloatArray(256); val br = FloatArray(256)
            val ol = FloatArray(256); val or = FloatArray(256)
            var peak = 0f
            var sumSq = 0.0
            var n = 0
            for (block in 0 until 80) {
                for (i in 0 until 256) {
                    val t = (block * 256 + i) / 48000f
                    val l = 0.7f * sin(2f * PI.toFloat() * 220f * t) + 0.2f * sin(2f * PI.toFloat() * 1400f * t)
                    val r = if (mono) l else 0.7f * sin(2f * PI.toFloat() * 330f * t) + 0.2f * sin(2f * PI.toFloat() * 2100f * t)
                    bl[i] = l; br[i] = r
                }
                e.render(bl, br, ol, or, 256)
                if (block >= 10) {
                    for (i in 0 until 256) {
                        peak = maxOf(peak, abs(ol[i]), abs(or[i]))
                        sumSq += (ol[i] * ol[i] + or[i] * or[i]).toDouble()
                        n += 2
                    }
                }
            }
            assertTrue("360° peak must stay at/below the sample ceiling (mono=$mono, peak=$peak)", peak <= 0.9701f)
            val rms = sqrt(sumSq / n).toFloat()
            assertTrue("360° must not inflate dense material excessively (mono=$mono, rms=$rms)", rms <= 0.6f)
        }
    }

    @Test
    fun smartDecisionCarriesVoiceAnchorDynamicEnvironmentAndExplanation() {
        val smart = SmartEngine(48000)
        // Vocal-band amplitude-modulated tone: valid signal with syllabic modulation.
        val l = FloatArray(512); val r = FloatArray(512)
        var now = 1000L
        repeat(40) {
            for (i in 0 until 512) {
                val t = (it * 512 + i) / 48000f
                val mod = 0.55f + 0.35f * sin(2f * PI.toFloat() * 4f * t)
                l[i] = 0.25f * mod * sin(2f * PI.toFloat() * 900f * t)
                r[i] = l[i]
            }
            smart.analyze(l, r, 512)
            smart.tick(now); now += 400L
        }
        val d = smart.current()
        assertTrue("voice confidence must be bounded", d.voiceConfidence in 0f..1f)
        assertTrue("dynamic environment must be explained", d.dynamicEnvironment.isNotBlank())
        assertTrue("content class must be labelled", d.content.label.isNotBlank())
        assertTrue("last change reason must be available", d.lastChangeReason.isNotBlank())
    }

    @Test
    fun captureTelemetryDefaultsAreExplicitAndSourceAppUnknown() {
        val t = CaptureTelemetry()
        assertFalse(t.active)
        assertEquals(2, t.channels)
        assertEquals(48000, t.sampleRate)
        assertFalse("public Android APIs do not identify the source app", t.sourceAppIdentified)
        assertEquals(0L, t.capturedFrames)
    }

    @Test
    fun limiterPolicyIsSampleCeiling97WithTruePeakEstimateTolerance() {
        // Sample-peak ceiling is 0.97; the 0.975 allowance used in tests is for the 4x true-peak estimate.
        val p = EngineParams()
        assertEquals(0.97f, p.limiterCeiling, 1e-6f)
    }
}
