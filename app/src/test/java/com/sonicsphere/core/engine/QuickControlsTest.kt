package com.sonicsphere.core.engine

import com.sonicsphere.core.modes.ModeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickControlsTest {
    @Test
    fun cycleWalksThroughAllFiveSpatialModes() {
        var m = ModeId.SPATIAL_3D
        val seen = mutableListOf<ModeId>()
        repeat(5) { seen.add(m); m = QuickControls.nextSpatialMode(m) }
        assertEquals(QuickControls.SPATIAL_CYCLE, seen)
        // Back to start after a full cycle.
        assertEquals(ModeId.SPATIAL_3D, QuickControls.nextSpatialMode(ModeId.IMMERSIVE_360))
    }

    @Test
    fun nonSpatialModeRestartsCycleAt3D() {
        assertEquals(ModeId.SPATIAL_3D, QuickControls.nextSpatialMode(ModeId.ORIGINAL))
        assertEquals(ModeId.SPATIAL_3D, QuickControls.nextSpatialMode(ModeId.CUSTOM))
        assertEquals(ModeId.SPATIAL_3D, QuickControls.nextSpatialMode(ModeId.BASS))
    }

    @Test
    fun intensityStepsClampAndRound() {
        assertEquals(1.1f, QuickControls.stepIntensity(1.0f, 0.1f), 1e-6f)
        assertEquals(1.5f, QuickControls.stepIntensity(1.45f, 0.1f), 1e-6f)
        assertEquals(0f, QuickControls.stepIntensity(0.05f, -0.1f), 1e-6f)
        assertEquals(1f, QuickControls.clampIntensity(Float.NaN), 1e-6f)
        assertTrue(QuickControls.clampIntensity(2f) <= 1.5f)
    }
}
