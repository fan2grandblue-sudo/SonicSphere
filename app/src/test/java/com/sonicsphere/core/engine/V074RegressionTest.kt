package com.sonicsphere.core.engine

import com.sonicsphere.core.modes.ModeId
import com.sonicsphere.core.modes.Modes
import com.sonicsphere.core.smart.SmartEngine
import com.sonicsphere.ui.PlasmaControl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v0.7.4 regression tests. These are JVM measurements on synthetic signals. They check
 * objective properties (no dead ear, ceiling respected, SMART does not revert on silence,
 * smoothed intensity, visualizer key mapping). They do NOT replace a real listening test.
 */
class V074RegressionTest {

    private companion object {
        const val SR = 48000
        const val BLOCK = 256
        const val SECONDS = 9
        val TWO_PI = 2.0 * PI
    }

    private fun params(id: ModeId) = EngineParams(
        layers = Modes.spec(id).layers,
        bypass = false,
        limiterCeiling = 0.97f,
        limiterReleaseMs = 140f,
    )

    private fun render(id: ModeId, l: FloatArray, r: FloatArray): Pair<FloatArray, FloatArray> {
        val e = EngineCore(SR)
        e.setParams(params(id))
        val n = l.size
        val outL = FloatArray(n)
        val outR = FloatArray(n)
        val iL = FloatArray(BLOCK); val iR = FloatArray(BLOCK)
        val oL = FloatArray(BLOCK); val oR = FloatArray(BLOCK)
        var pos = 0
        while (pos < n) {
            val bn = minOf(BLOCK, n - pos)
            System.arraycopy(l, pos, iL, 0, bn)
            System.arraycopy(r, pos, iR, 0, bn)
            e.render(iL, iR, oL, oR, bn)
            System.arraycopy(oL, 0, outL, pos, bn)
            System.arraycopy(oR, 0, outR, pos, bn)
            pos += bn
        }
        return outL to outR
    }

    /** Stereo programme: shared bass + different mid/high partials on each side. */
    private fun stereoProgram(seconds: Int, amp: Float = 1f): Pair<FloatArray, FloatArray> {
        val n = SR * seconds
        val l = FloatArray(n)
        val r = FloatArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / SR
            l[i] = amp * (0.35 * sin(TWO_PI * 220.0 * t) + 0.20 * sin(TWO_PI * 660.0 * t) + 0.08 * sin(TWO_PI * 2200.0 * t)).toFloat()
            r[i] = amp * (0.35 * sin(TWO_PI * 220.0 * t) + 0.20 * sin(TWO_PI * 880.0 * t) + 0.07 * sin(TWO_PI * 3300.0 * t)).toFloat()
        }
        return l to r
    }

    private fun rmsWindow(x: FloatArray, from: Int, len: Int): Float {
        var s = 0.0
        for (i in from until from + len) s += x[i] * x[i]
        return sqrt(s / len).toFloat()
    }

    @Test
    fun noSpatialModeEverDropsAnEar() {
        val modes = listOf(
            ModeId.SPATIAL_3D, ModeId.MOTION_4D, ModeId.ORBIT_8D, ModeId.MULTILAYER_16D,
            ModeId.IMMERSIVE_360, ModeId.BINAURAL, ModeId.HORIZON,
        )
        val (inL, inR) = stereoProgram(SECONDS)
        val win = SR / 10 // 100 ms
        for (id in modes) {
            val (outL, outR) = render(id, inL, inR)
            var worstMin = Float.MAX_VALUE
            var worstRatio = Float.MAX_VALUE
            var start = SR / 2 // skip warm-up
            while (start + win <= outL.size) {
                val a = rmsWindow(outL, start, win)
                val b = rmsWindow(outR, start, win)
                worstMin = min(worstMin, min(a, b))
                worstRatio = min(worstRatio, min(a, b) / max(max(a, b), 1e-6f))
                start += win
            }
            println("V074 ear $id worstMinRms=$worstMin worstEarRatio=$worstRatio")
            assertTrue("$id : weakest ear RMS too low ($worstMin)", worstMin > 0.07f)
            assertTrue("$id : an ear nearly disappears (ratio $worstRatio < 0.15)", worstRatio > 0.15f)
        }
    }

    @Test
    fun spatialModesRespectLimiterCeilingAndKeepLevel() {
        val modes = listOf(
            ModeId.SPATIAL_3D, ModeId.MOTION_4D, ModeId.ORBIT_8D, ModeId.MULTILAYER_16D, ModeId.IMMERSIVE_360,
        )
        val (inL, inR) = stereoProgram(4, amp = 2.2f) // loud input, forces the limiter
        for (id in modes) {
            val (outL, outR) = render(id, inL, inR)
            var peak = 0f
            var sum = 0.0
            for (i in inL.indices) {
                peak = max(peak, max(abs(outL[i]), abs(outR[i])))
                sum += outL[i] * outL[i] + outR[i] * outR[i]
                assertTrue("$id produced NaN", !outL[i].isNaN() && !outR[i].isNaN())
            }
            val rms = sqrt(sum / (2.0 * inL.size)).toFloat()
            println("V074 ceiling $id peak=$peak rms=$rms")
            assertTrue("$id : peak $peak exceeds limiter ceiling", peak <= 0.9705f)
            assertTrue("$id : output level collapsed (rms $rms)", rms > 0.05f)
        }
    }

    @Test
    fun visualKeysAcceptButtonLabelsAndBridgeEngineKeys() {
        // Button labels (existing behaviour).
        assertEquals("sonic_core", PlasmaControl.visualKey("plasma"))
        assertEquals("spectrum", PlasmaControl.visualKey("bars"))
        assertEquals("orbital", PlasmaControl.visualKey("rings"))
        // Engine keys sent by bridge.js VISUAL_KEYS (the v0.7.3 regression).
        assertEquals("sonic_core", PlasmaControl.visualKey("sonic_core"))
        assertEquals("spectrum", PlasmaControl.visualKey("spectrum"))
        assertEquals("orbital", PlasmaControl.visualKey("orbital"))
        assertEquals("particles", PlasmaControl.visualKey("particles"))
        assertEquals("waveform", PlasmaControl.visualKey("waveform"))
        assertEquals("neural", PlasmaControl.visualKey("neural"))
        // Mode id resolution sent by the Modes page.
        assertEquals(ModeId.SPATIAL_3D, PlasmaControl.modeIdFor("SPATIAL_3D"))
        assertEquals(ModeId.ORBIT_8D, PlasmaControl.modeIdFor("ORBIT_8D"))
        assertEquals(ModeId.MULTILAYER_16D, PlasmaControl.modeIdFor("MULTILAYER_16D"))
        assertEquals(null, PlasmaControl.modeIdFor("NOT_A_MODE"))
    }

    private fun feedSmart(engine: SmartEngine, l: FloatArray, r: FloatArray) {
        val bl = FloatArray(256)
        val br = FloatArray(256)
        var off = 0
        while (off < l.size) {
            val n = minOf(256, l.size - off)
            System.arraycopy(l, off, bl, 0, n)
            System.arraycopy(r, off, br, 0, n)
            engine.analyze(bl, br, n)
            off += n
        }
    }

    private fun clippingSignal(seconds: Int): Pair<FloatArray, FloatArray> {
        val n = SR * seconds
        val l = FloatArray(n)
        val r = FloatArray(n)
        for (i in 0 until n) {
            val v = (1.4 * sin(TWO_PI * 110.0 * i / SR)).toFloat()
            l[i] = v
            r[i] = v
        }
        return l to r
    }

    @Test
    fun smartHoldsProfileOnSilenceAndExposesStability() {
        val engine = SmartEngine()
        val (cl, cr) = clippingSignal(1)
        feedSmart(engine, cl, cr)
        val first = engine.tick(1_000L)
        println("V074 smart first profile=${first.profile} intensity=${first.intensity} clip=${first.clippingWarning} reason=${first.reason}")
        assertTrue("clipping signal must be flagged", first.clippingWarning)
        assertNotEquals("clipping must move away from the neutral 3D profile", ModeId.SPATIAL_3D, first.profile)

        // Silence after a decision: keep the chosen processing, freeze motion, never revert to 3D.
        val silent = FloatArray(SR * 2)
        feedSmart(engine, silent, silent.copyOf())
        val held1 = engine.tick(2_000L)
        println("V074 smart silence1 profile=${held1.profile} intensity=${held1.intensity} freeze=${held1.freezeMotion} recent=${held1.recentSwitches}")
        assertEquals("silence must not switch profile", first.profile, held1.profile)
        assertTrue("silence must freeze motion", held1.freezeMotion)
        assertTrue("intensity must decrease gently", held1.intensity <= first.intensity + 1e-4f)
        assertTrue("silence keeps intensity bounded", held1.intensity >= 0.3f)
        assertTrue("recentSwitches must be exposed", held1.recentSwitches >= 0)
        assertTrue("stableForMs must be exposed", held1.stableForMs >= 0L)

        feedSmart(engine, silent, silent.copyOf())
        val held2 = engine.tick(5_000L)
        assertEquals("silence must stay stable over time", first.profile, held2.profile)
        assertTrue(held2.freezeMotion)
        assertEquals("no new switch event on silence", held1.recentSwitches, held2.recentSwitches)
    }

    @Test
    fun smartIntensityIsSmoothedBetweenTicks() {
        val engine = SmartEngine()
        val n = SR / 2
        fun tone(amp: Double): Pair<FloatArray, FloatArray> {
            val l = FloatArray(n); val r = FloatArray(n)
            for (i in 0 until n) {
                val v = (amp * sin(TWO_PI * 300.0 * i / SR)).toFloat()
                l[i] = v; r[i] = v
            }
            return l to r
        }
        // Start with a moderate tone.
        val (l1, r1) = tone(0.10)
        feedSmart(engine, l1, r1)
        var prev = engine.tick(1_000L)
        // Then a louder non-clipping tone of the same family: target intensity rises.
        val (l2, r2) = tone(0.35)
        var now = 1_500L
        var maxStep = 0f
        repeat(12) {
            feedSmart(engine, l2, r2)
            val d = engine.tick(now)
            if (d.profile == prev.profile) {
                maxStep = max(maxStep, abs(d.intensity - prev.intensity))
            }
            prev = d
            now += 50L
        }
        println("V074 smart smoothing maxStep=$maxStep finalIntensity=${prev.intensity} profile=${prev.profile}")
        assertTrue("intensity step per tick must stay smooth (maxStep=$maxStep)", maxStep <= 0.081f)
    }
}
