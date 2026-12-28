package com.sonicsphere.core.atmosphere

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sonicsphere.service.EngineHub
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * v0.20 — instrumented state-machine test of EngineHub: selecting a style never activates the
 * ambience or starts SMART silently; the explicit button does; deactivation is immediate.
 */
@RunWith(AndroidJUnit4::class)
class EngineHubImmersiveInstrumentedTest {
    private fun waitUntil(what: String, timeoutMs: Long = 4000, cond: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            if (cond()) return
            Thread.sleep(25)
        }
        assertTrue("Timed out waiting for: $what", cond())
    }

    @Test
    fun explicitSelectionActivationAndDeactivationThroughRealHub() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        EngineHub.init(ctx)
        val hub = EngineHub.get()
        hub.stopSmart()
        waitUntil("SMART stopped") { hub.state.value.automation != "SMART" }
        hub.updateSmartConfig(hub.state.value.smartConfig.copy(atmosphereEnabled = false))
        waitUntil("ambience disabled") { !hub.state.value.smartConfig.atmosphereEnabled }

        // 1. Selecting a style neither starts SMART nor enables the ambience.
        // Deterministic baseline: the style persisted by a previous run may already be CINEMATIC.
        hub.selectAtmosphereStyle(AtmosphereStyle.DIRECTOR)
        waitUntil("baseline style selected") { hub.state.value.smartConfig.atmosphereStyle == AtmosphereStyle.DIRECTOR }
        hub.selectAtmosphereStyle(AtmosphereStyle.CINEMATIC)
        waitUntil("style selected") {
            hub.state.value.smartConfig.atmosphereStyle == AtmosphereStyle.CINEMATIC &&
                hub.state.value.atmosphereDiag.selectedStyle == AtmosphereStyle.CINEMATIC &&
                (hub.state.value.message.contains("Activez SMART Immersive", ignoreCase = true) ||
                    hub.state.value.message.contains("Démarrez SMART Immersive", ignoreCase = true))
        }
        assertEquals("SMART must stay stopped on style selection", "NONE", hub.state.value.automation)
        assertFalse("Ambience must stay disabled on style selection", hub.state.value.smartConfig.atmosphereEnabled)
        assertFalse("Diagnostics must not pretend active", hub.state.value.atmosphereDiag.requestedActive)
        assertFalse("No bus activity requested", hub.state.value.atmosphereDiag.busActive)
        val selMsg = hub.state.value.message
        assertTrue("Selection message explains explicit activation is needed (message='$selMsg')", selMsg.contains("Activez SMART Immersive", ignoreCase = true) || selMsg.contains("Démarrez SMART Immersive", ignoreCase = true))

        // 2. Starting SMART alone does not enable the ambience.
        hub.startSmart()
        waitUntil("SMART running") { hub.state.value.automation == "SMART" }
        assertFalse("START SMART alone must not enable the ambience", hub.state.value.smartConfig.atmosphereEnabled)
        assertFalse(hub.state.value.atmosphereDiag.requestedActive)
        hub.stopSmart()
        waitUntil("SMART stopped again") { hub.state.value.automation != "SMART" }

        // 3. Explicit command from stopped state starts SMART and enables the requested style.
        hub.selectAtmosphereStyle(AtmosphereStyle.DREAMSCAPE)
        waitUntil("DREAMSCAPE selected") { hub.state.value.smartConfig.atmosphereStyle == AtmosphereStyle.DREAMSCAPE }
        hub.toggleSmartImmersive()
        waitUntil("SMART + immersif active") {
            hub.state.value.automation == "SMART" && hub.state.value.smartConfig.atmosphereEnabled &&
                hub.state.value.atmosphereDiag.requestedActive &&
                hub.state.value.atmosphereDiag.selectedStyle == AtmosphereStyle.DREAMSCAPE
        }
        assertEquals("No silent style substitution", AtmosphereStyle.DREAMSCAPE, hub.state.value.atmosphereDiag.selectedStyle)

        // 4. Changing the style while active keeps SMART running and does not cut the bus.
        hub.selectAtmosphereStyle(AtmosphereStyle.CINEMATIC)
        waitUntil("live style change") {
            hub.state.value.smartConfig.atmosphereStyle == AtmosphereStyle.CINEMATIC &&
                hub.state.value.smartConfig.atmosphereEnabled && hub.state.value.automation == "SMART"
        }

        // 5. Explicit deactivation (SMART stays running, ambience disabled immediately).
        hub.toggleSmartImmersive()
        waitUntil("ambience disabled") {
            !hub.state.value.smartConfig.atmosphereEnabled &&
                !hub.state.value.atmosphereDiag.requestedActive &&
                !hub.state.value.atmosphereDiag.busEnabled
        }
        assertEquals("SMART keeps running after disabling the ambience only", "SMART", hub.state.value.automation)

        // 6. Re-activation while SMART is already running (no restart).
        hub.toggleSmartImmersive()
        waitUntil("reactivated") {
            hub.state.value.smartConfig.atmosphereEnabled && hub.state.value.atmosphereDiag.requestedActive
        }
        assertTrue(hub.state.value.message.contains("SMART Immersive activé", ignoreCase = true))

        // Cleanup for other tests / app state.
        hub.toggleSmartImmersive()
        waitUntil("cleanup disabled") { !hub.state.value.smartConfig.atmosphereEnabled }
        hub.stopSmart()
        waitUntil("cleanup stopped") { hub.state.value.automation != "SMART" }
    }
}
