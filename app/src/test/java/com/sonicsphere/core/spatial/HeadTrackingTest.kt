package com.sonicsphere.core.spatial

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HeadTrackingTest {

    private fun settle(p: HeadTrackingProcessor, rawYaw: Float, rawPitch: Float, iterations: Int = 400, dt: Float = 0.02f) {
        for (i in 0 until iterations) p.process(rawYaw, rawPitch, dt)
    }

    @Test
    fun wrapDegWrapsIntoMinus180ExclusiveTo180Inclusive() {
        assertEquals(0f, HeadTrackingProcessor.wrapDeg(0f), 0f)
        assertEquals(170f, HeadTrackingProcessor.wrapDeg(170f), 1e-4f)
        assertEquals(-170f, HeadTrackingProcessor.wrapDeg(190f), 1e-4f)
        assertEquals(-10f, HeadTrackingProcessor.wrapDeg(350f), 1e-4f)
        assertEquals(180f, HeadTrackingProcessor.wrapDeg(180f), 1e-4f)
        assertEquals(180f, HeadTrackingProcessor.wrapDeg(-180f), 1e-4f)
        assertEquals(10f, HeadTrackingProcessor.wrapDeg(-350f), 1e-4f)
    }

    @Test
    fun firstSampleIsReferenceAndProducesNoMovement() {
        val p = HeadTrackingProcessor()
        p.process(123f, 20f, 0.02f)
        assertEquals(0f, p.yawDeg, 0f)
        assertEquals(0f, p.pitchDeg, 0f)
    }

    @Test
    fun deadZoneSuppressesSmallMovements() {
        val p = HeadTrackingProcessor()
        p.process(0f, 0f, 0.02f)
        settle(p, 0.4f, -0.5f)
        assertEquals(0f, p.yawDeg, 1e-4f)
        assertEquals(0f, p.pitchDeg, 1e-4f)
    }

    @Test
    fun sensitivityScalesThePose() {
        val p1 = HeadTrackingProcessor().apply { sensitivity = 1f }
        val p2 = HeadTrackingProcessor().apply { sensitivity = 2f }
        p1.process(0f, 0f, 0.02f); p2.process(0f, 0f, 0.02f)
        settle(p1, 10f, 0f); settle(p2, 10f, 0f)
        assertEquals(9.4f, p1.yawDeg, 0.05f) // 10° minus the 0.6° dead zone
        assertEquals(18.8f, p2.yawDeg, 0.1f)
    }

    @Test
    fun sensitivityIsClampedToSafeRange() {
        val p = HeadTrackingProcessor()
        p.sensitivity = 99f
        assertEquals(HeadTrackingProcessor.MAX_SENSITIVITY, p.sensitivity, 0f)
        p.sensitivity = -5f
        assertEquals(HeadTrackingProcessor.MIN_SENSITIVITY, p.sensitivity, 0f)
    }

    @Test
    fun poseIsClampedForLargeRotationsAndNeverFlips() {
        val p = HeadTrackingProcessor().apply { sensitivity = 2.5f }
        p.process(0f, 0f, 0.02f)
        settle(p, 120f, 80f)
        assertEquals(HeadTrackingProcessor.MAX_YAW_DEG, p.yawDeg, 0.05f)
        assertEquals(HeadTrackingProcessor.MAX_PITCH_DEG, p.pitchDeg, 0.05f)
        settle(p, -120f, -80f)
        assertEquals(-HeadTrackingProcessor.MAX_YAW_DEG, p.yawDeg, 0.05f)
        assertEquals(-HeadTrackingProcessor.MAX_PITCH_DEG, p.pitchDeg, 0.05f)
    }

    @Test
    fun smoothingIsProgressiveWithoutOvershoot() {
        val p = HeadTrackingProcessor()
        p.process(0f, 0f, 0.02f)
        p.process(20f, 0f, 0.02f)
        // alpha = 0.02 / (0.09 + 0.02) ≈ 0.18 → ~3.5°, far below the 19.4° target.
        assertTrue("first step must be smooth, was ${p.yawDeg}", p.yawDeg in 2f..5f)
        var previous = p.yawDeg
        for (i in 0 until 60) {
            p.process(20f, 0f, 0.02f)
            assertTrue("pose must not overshoot: ${p.yawDeg}", p.yawDeg >= previous - 1e-4f)
            assertTrue("pose must stay below target: ${p.yawDeg}", p.yawDeg <= 19.4f + 1e-3f)
            previous = p.yawDeg
        }
        assertEquals(19.4f, p.yawDeg, 0.1f)
    }

    @Test
    fun yawWrapsAcrossPlusMinus180() {
        val p = HeadTrackingProcessor()
        p.process(178f, 0f, 0.02f)
        settle(p, -179f, 0f) // +3° across the wrap
        assertEquals(2.4f, p.yawDeg, 0.1f)
    }

    @Test
    fun recenterDropsPoseAndAnchorsOnNextSample() {
        val p = HeadTrackingProcessor()
        p.process(0f, 0f, 0.02f)
        settle(p, 15f, 5f)
        assertTrue(p.yawDeg > 10f)
        p.recenter()
        assertEquals(0f, p.yawDeg, 0f)
        assertEquals(0f, p.pitchDeg, 0f)
        p.process(15f, 5f, 0.02f) // new reference
        settle(p, 15f, 5f, 50)
        assertEquals(0f, p.yawDeg, 1e-4f)
        settle(p, 20f, 5f, 400)
        assertEquals(4.4f, p.yawDeg, 0.1f)
    }

    @Test
    fun nonFiniteSamplesAreIgnored() {
        val p = HeadTrackingProcessor()
        p.process(0f, 0f, 0.02f)
        settle(p, 10f, 0f)
        val before = p.yawDeg
        p.process(Float.NaN, 0f, 0.02f)
        p.process(0f, Float.POSITIVE_INFINITY, 0.02f)
        assertEquals(before, p.yawDeg, 0f)
        assertEquals(0f, p.pitchDeg, 0f)
    }

    @Test
    fun verySmallOrHugeDeltaTimesStayStable() {
        val p = HeadTrackingProcessor()
        p.process(0f, 0f, 0f)
        for (i in 0 until 50) p.process(10f, 0f, 0f)
        assertTrue(p.yawDeg.isFinite() && p.yawDeg <= 9.4f + 0.01f)
        for (i in 0 until 50) p.process(10f, 0f, 10f)
        assertTrue(p.yawDeg.isFinite() && p.yawDeg <= 9.4f + 0.01f)
    }

    @Test
    fun methodsReflectRealHardwareAvailability() {
        val withSensor = HeadTracking.methods("Capteur disponible")
        assertEquals(HeadTrackingMethod.entries.toList(), withSensor.map { it.method })
        assertTrue(withSensor.first { it.method == HeadTrackingMethod.SIMULATED }.available)
        assertTrue(withSensor.first { it.method == HeadTrackingMethod.PHONE_SENSOR }.available)
        assertFalse(withSensor.first { it.method == HeadTrackingMethod.CAMERA }.available)
        assertFalse(withSensor.first { it.method == HeadTrackingMethod.NATIVE_DEVICE }.available)

        val noSensor = HeadTracking.methods(null)
        assertFalse(noSensor.first { it.method == HeadTrackingMethod.PHONE_SENSOR }.available)
        assertTrue(noSensor.first { it.method == HeadTrackingMethod.PHONE_SENSOR }.detail.contains("Aucun capteur"))
    }

    @Test
    fun effectiveMethodFallsBackToSimulatedWhenDisabledOrUnavailable() {
        val cfg = HeadTrackingConfig(enabled = true, method = HeadTrackingMethod.PHONE_SENSOR, sensitivity = 1f)
        assertEquals(HeadTrackingMethod.PHONE_SENSOR, HeadTracking.effectiveMethod(cfg, "ok"))
        assertEquals(HeadTrackingMethod.SIMULATED, HeadTracking.effectiveMethod(cfg, null))
        assertEquals(HeadTrackingMethod.SIMULATED, HeadTracking.effectiveMethod(cfg.copy(enabled = false), "ok"))
        assertEquals(HeadTrackingMethod.SIMULATED, HeadTracking.effectiveMethod(HeadTrackingConfig(enabled = true, method = HeadTrackingMethod.CAMERA), "ok"))
        assertEquals(HeadTrackingMethod.SIMULATED, HeadTracking.effectiveMethod(HeadTrackingConfig(enabled = true, method = HeadTrackingMethod.NATIVE_DEVICE), "ok"))
    }

    @Test
    fun methodKeysRoundTrip() {
        for (m in HeadTrackingMethod.entries) assertEquals(m, HeadTrackingMethod.fromKey(m.key))
        assertEquals(HeadTrackingMethod.SIMULATED, HeadTrackingMethod.fromKey("unknown"))
        assertEquals(HeadTrackingMethod.SIMULATED, HeadTrackingMethod.fromKey(null))
    }
}
