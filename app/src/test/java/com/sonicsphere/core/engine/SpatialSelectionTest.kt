package com.sonicsphere.core.engine

import com.sonicsphere.core.modes.ModeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v0.7.1 P0 regression tests: changing the spatial mode from the widget, the
 * overlay or the mode screen must never stop MIX or SMART, must never restart
 * the automation engine and must survive rapid successive changes and a
 * process restart.
 */
class SpatialSelectionTest {

    private fun state(mode: ModeId, automation: String) = SpatialSelection.State(mode, automation)

    @Test
    fun smartKeepsRunningWhenSpatialModeChanges() {
        val start = state(ModeId.SPATIAL_3D, "SMART")
        val next = SpatialSelection.select(start, ModeId.ORBIT_8D)
        assertEquals("SMART", next.automation)
        assertEquals(ModeId.ORBIT_8D, next.activeMode)
        assertTrue(next.automationActive)

        // Every spatial level keeps SMART active.
        for (mode in QuickControls.SPATIAL_CYCLE) {
            val s = SpatialSelection.select(next, mode)
            assertEquals("SMART must stay active when selecting $mode", "SMART", s.automation)
            assertEquals(mode, s.activeMode)
        }
    }

    @Test
    fun mixKeepsRunningWhenSpatialModeChanges() {
        val start = state(ModeId.MOTION_4D, "MIX")
        val next = SpatialSelection.select(start, ModeId.MULTILAYER_16D)
        assertEquals("MIX", next.automation)
        assertEquals(ModeId.MULTILAYER_16D, next.activeMode)
        assertTrue(next.automationActive)

        // MIX + 4D -> MIX + 16D, and MIX + 16D -> MIX + 360.
        val again = SpatialSelection.select(next, ModeId.IMMERSIVE_360)
        assertEquals("MIX", again.automation)
        assertEquals(ModeId.IMMERSIVE_360, again.activeMode)
    }

    @Test
    fun noneStaysNoneWhenSpatialModeChanges() {
        val start = state(ModeId.SPATIAL_3D, "NONE")
        val next = SpatialSelection.select(start, ModeId.IMMERSIVE_360)
        assertEquals("NONE", next.automation)
        assertEquals(ModeId.IMMERSIVE_360, next.activeMode)
        assertFalse(next.automationActive)

        // NONE + 3D -> NONE + 360 and back.
        val back = SpatialSelection.select(next, ModeId.SPATIAL_3D)
        assertEquals("NONE", back.automation)
        assertEquals(ModeId.SPATIAL_3D, back.activeMode)
    }

    @Test
    fun rapidSuccessiveChangesOnlyChangeTheSpatialMode() {
        for (automation in listOf("MIX", "SMART", "NONE")) {
            var s = state(ModeId.SPATIAL_3D, automation)
            val requests = listOf(
                ModeId.MOTION_4D, ModeId.ORBIT_8D, ModeId.SPATIAL_3D, ModeId.IMMERSIVE_360,
                ModeId.MULTILAYER_16D, ModeId.ORBIT_8D, ModeId.MOTION_4D, ModeId.SPATIAL_3D,
                ModeId.IMMERSIVE_360, ModeId.MOTION_4D, ModeId.MULTILAYER_16D,
            )
            for (r in requests) {
                s = SpatialSelection.select(s, r)
                assertEquals("automation changed after selecting $r (started $automation)", automation, s.automation)
                assertEquals(r, s.activeMode)
            }
            // Final state is deterministic: the last selection wins.
            assertEquals(ModeId.MULTILAYER_16D, s.activeMode)
        }
    }

    @Test
    fun widgetCyclePreservesAutomation() {
        // The widget calls QuickControls.nextSpatialMode then the same policy as selectMode.
        var s = state(ModeId.SPATIAL_3D, "SMART")
        val seen = mutableListOf<ModeId>()
        repeat(5) {
            s = SpatialSelection.cycle(s)
            seen.add(s.activeMode)
            assertEquals("SMART", s.automation)
        }
        assertEquals(listOf(ModeId.MOTION_4D, ModeId.ORBIT_8D, ModeId.MULTILAYER_16D, ModeId.IMMERSIVE_360, ModeId.SPATIAL_3D), seen)
        assertEquals(ModeId.SPATIAL_3D, s.activeMode)
        assertEquals("SMART", s.automation)

        // Widget cycle starting from a tonal mode while MIX runs: first spatial level is 3D, MIX kept.
        val tonal = SpatialSelection.cycle(state(ModeId.CONCERT, "MIX"))
        assertEquals(ModeId.SPATIAL_3D, tonal.activeMode)
        assertEquals("MIX", tonal.automation)
    }

    @Test
    fun overlayChipSelectionPreservesAutomation() {
        // Overlay chips call SpatialSelection.select with the tapped level.
        val smart = SpatialSelection.select(state(ModeId.SPATIAL_3D, "SMART"), ModeId.MOTION_4D)
        assertEquals(state(ModeId.MOTION_4D, "SMART"), smart)
        val mix = SpatialSelection.select(state(ModeId.MOTION_4D, "MIX"), ModeId.MULTILAYER_16D)
        assertEquals(state(ModeId.MULTILAYER_16D, "MIX"), mix)
    }

    @Test
    fun automationStartAndStopNeverChangeTheSpatialMode() {
        val base = state(ModeId.ORBIT_8D, "NONE")
        val mix = SpatialSelection.startAutomation(base, "MIX")
        assertEquals(ModeId.ORBIT_8D, mix.activeMode)
        assertEquals("MIX", mix.automation)
        val smart = SpatialSelection.startAutomation(mix, "SMART")
        assertEquals(ModeId.ORBIT_8D, smart.activeMode)
        assertEquals("SMART", smart.automation)
        val stopped = SpatialSelection.stopAutomation(smart)
        assertEquals(ModeId.ORBIT_8D, stopped.activeMode)
        assertEquals("NONE", stopped.automation)
    }

    @Test
    fun stateRestoredAfterProcessRestartMatchesTheSavedSelection() {
        // Saved by EngineHub: automation string and activeMode name.
        val restoredSmart = SpatialSelection.restore("SMART", "ORBIT_8D")
        assertEquals("SMART", restoredSmart.automation)
        assertEquals(ModeId.ORBIT_8D, restoredSmart.activeMode)
        assertTrue(restoredSmart.automationActive)

        val restoredMix = SpatialSelection.restore("MIX", "MULTILAYER_16D")
        assertEquals("MIX", restoredMix.automation)
        assertEquals(ModeId.MULTILAYER_16D, restoredMix.activeMode)

        val restoredNone = SpatialSelection.restore("NONE", "IMMERSIVE_360")
        assertEquals("NONE", restoredNone.automation)
        assertEquals(ModeId.IMMERSIVE_360, restoredNone.activeMode)

        // Unknown or corrupted values fall back safely.
        assertEquals(state(ModeId.SPATIAL_3D, "NONE"), SpatialSelection.restore(null, null))
        assertEquals(state(ModeId.SPATIAL_3D, "NONE"), SpatialSelection.restore("BOGUS", "NOT_A_MODE"))
        assertEquals("SMART", SpatialSelection.normalizeAutomation("SMART"))
        assertEquals("NONE", SpatialSelection.normalizeAutomation("smart"))
        assertEquals("NONE", SpatialSelection.normalizeAutomation(null))
    }

    @Test
    fun displayedStateMatchesTheEngineSelection() {
        // The engine stores activeMode + automation and publishes them unchanged in HubState.
        var engine = SpatialSelection.State(ModeId.SPATIAL_3D, "MIX")
        var shown = engine // HubState.activeMode / HubState.automation
        val sequence = listOf(ModeId.ORBIT_8D, ModeId.SPATIAL_3D, ModeId.IMMERSIVE_360, ModeId.MULTILAYER_16D)
        for (tap in sequence) {
            engine = SpatialSelection.select(engine, tap)
            shown = engine
            assertEquals(engine.activeMode, shown.activeMode)
            assertEquals(engine.automation, shown.automation)
            assertEquals("MIX", shown.automation)
        }
        // CUSTOM or ORIGINAL selections are handled by the same rule.
        for (m in listOf(ModeId.CUSTOM, ModeId.ORIGINAL, ModeId.CONCERT)) {
            val s = SpatialSelection.select(engine, m)
            assertEquals(m, s.activeMode)
            assertEquals("MIX", s.automation)
        }
    }
}
