package com.sonicsphere.core.engine

import com.sonicsphere.core.modes.ModeId

/**
 * Pure rule that separates the base spatial mode from the automation mode.
 *
 * v0.7.0 reset the automation to NONE whenever a spatial mode was selected
 * (widget, overlay, mode screen), which silently stopped MIX or SMART.
 * v0.7.1 keeps both states independent: selecting 3D/4D/8D/16D/360 never
 * changes the automation mode. [com.sonicsphere.service.EngineHub] delegates
 * every spatial selection to [select] so the rule is unit-testable on the JVM.
 */
object SpatialSelection {
    val AUTOMATION_MODES: Set<String> = setOf("MIX", "SMART")

    /** Persisted/searched automation value; anything unknown falls back to NONE. */
    fun normalizeAutomation(value: String?): String =
        if (value != null && value in AUTOMATION_MODES) value else "NONE"

    /** Coherent pair (base spatial mode, automation mode) shown by the UI and applied by the engine. */
    data class State(val activeMode: ModeId, val automation: String = "NONE") {
        val automationActive: Boolean get() = automation in AUTOMATION_MODES
    }

    /**
     * Selects [mode] as the base spatial mode. The automation mode is carried
     * unchanged: SMART + 3D -> SMART + 8D, MIX + 4D -> MIX + 16D, NONE stays NONE.
     */
    fun select(state: State, mode: ModeId): State =
        State(activeMode = mode, automation = normalizeAutomation(state.automation))

    /** Widget MODE button: next level in the 3D -> 4D -> 8D -> 16D -> 360 cycle, automation unchanged. */
    fun cycle(state: State): State = select(state, QuickControls.nextSpatialMode(state.activeMode))

    /** Starts MIX or SMART without touching the base spatial mode. */
    fun startAutomation(state: State, automation: String): State =
        state.copy(automation = normalizeAutomation(automation))

    /** Stops the automation engine; the base spatial mode and its selections stay intact. */
    fun stopAutomation(state: State): State = state.copy(automation = "NONE")

    /**
     * State restored after a process restart: the persisted base mode and
     * automation value come back unchanged. Unknown modes fall back to 3D.
     */
    fun restore(persistedAutomation: String?, persistedMode: String?): State {
        val mode = try {
            if (persistedMode == null) ModeId.SPATIAL_3D else ModeId.valueOf(persistedMode)
        } catch (_: IllegalArgumentException) {
            ModeId.SPATIAL_3D
        }
        return State(activeMode = mode, automation = normalizeAutomation(persistedAutomation))
    }
}
