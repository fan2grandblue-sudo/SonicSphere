package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle

/**
 * Common contract of the SMART stage buses (v0.23 [SpatialStageV023] and v0.24
 * [SpatialStageV024]). EngineCore keeps both so that the v0.23 A/B bench can still replay the
 * historical engine bit for bit (legacy mode), while the live application uses v0.24.
 */
interface StageBus {
    val isEnabled: Boolean
    fun style(): AtmosphereStyle?
    fun setStyle(style: AtmosphereStyle?)
    fun setEnabled(on: Boolean)
    fun reset()
    fun trigger(soundOrdinal: Int, movementOrdinal: Int, gain: Float, phase: Float, seed: Int): Boolean
    /** v0.24: explicit spatial gain (0..1). The v0.23 stage ignores it (no spatial gain existed). */
    fun triggerWithSpatial(soundOrdinal: Int, movementOrdinal: Int, gain: Float, phase: Float, seed: Int, spatialGain: Float): Boolean =
        trigger(soundOrdinal, movementOrdinal, gain, phase, seed)
    fun render(outL: FloatArray, outR: FloatArray, frames: Int): Float
    fun activeVoices(): Int
    fun lastBlockPeak(): Float
    fun lastBlockRms(): Float
    fun lastSoundKind(): Int
    fun lastMovementKind(): Int
    fun cuesPlayedCount(): Long
    fun cuesCompletedCount(): Long
    fun cuesDroppedCount(): Long
    fun renderedSoundMask(): Int
}
