package com.sonicsphere.core.engine

import com.sonicsphere.core.modes.ModeId

/**
 * Pure rules shared by the home-screen widget and the floating overlay so both
 * quick controls behave the same way and can be unit-tested on the JVM.
 */
object QuickControls {

    /** The five spatial levels exposed by the quick controls, in increasing order. */
    val SPATIAL_CYCLE: List<ModeId> = listOf(
        ModeId.SPATIAL_3D,
        ModeId.MOTION_4D,
        ModeId.ORBIT_8D,
        ModeId.MULTILAYER_16D,
        ModeId.IMMERSIVE_360,
    )

    /** Intensity step of the +/- quick buttons (10 % of the 0..150 % range). */
    const val INTENSITY_STEP = 0.1f
    const val INTENSITY_MIN = 0f
    const val INTENSITY_MAX = 1.5f

    /**
     * Next spatial level after [current]. A mode outside the five spatial levels
     * (ORIGINAL, CUSTOM, a tonal profile...) starts the cycle at 3D.
     */
    fun nextSpatialMode(current: ModeId): ModeId {
        val i = SPATIAL_CYCLE.indexOf(current)
        return if (i < 0) SPATIAL_CYCLE.first() else SPATIAL_CYCLE[(i + 1) % SPATIAL_CYCLE.size]
    }

    /** Clamps [value] to the supported master intensity range; NaN becomes 1.0 (neutral). */
    fun clampIntensity(value: Float): Float {
        if (value.isNaN()) return 1f
        return value.coerceIn(INTENSITY_MIN, INTENSITY_MAX)
    }

    /** Adds [delta] to [current] and clamps the result to 0..1.5. */
    fun stepIntensity(current: Float, delta: Float): Float {
        val base = clampIntensity(current)
        if (delta.isNaN()) return base
        // Round to 0.01 to avoid float drift after many taps.
        return (kotlin.math.round((base + delta) * 100f) / 100f).coerceIn(INTENSITY_MIN, INTENSITY_MAX)
    }
}
