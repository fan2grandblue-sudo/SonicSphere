package com.sonicsphere.core.stage

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/**
 * v0.23 — real DSP trajectories for the 40 [StageMovement]s. Allocation-free, deterministic.
 *
 * out[0] azimuth rad (the SpatialUnit maps sin(azimuth) to a bounded equal-power pan)
 * out[1] elevation cue (-1..1)
 * out[2] distance (0..1, drives the SpatialUnit distance attenuation + air absorption)
 * out[3] spread (0..1, stage openness: extra reverb send and wide gain)
 * out[4] gain multiplier (0..1)
 */
object MovementTrajectories {
    private const val HALF_PI = (PI / 2.0).toFloat()

    fun pose(m: StageMovement, p: Float, phase: Float, out: FloatArray) {
        val ph = phase * TWO_PI_F
        val s = smooth(p)
        val tri = 1f - abs(2f * p - 1f)        // 0 → 1 → 0
        val half = 1f - abs(2f * p - 1f)       // same, explicit name for clarity
        var az = 0f; var el = 0f; var dist = 0.25f; var spread = 0f; var gain = 1f

        fun pan(x: Float) { az = asin(clamp(x, -0.999f, 0.999f)) }

        when (m) {
            StageMovement.LEFT_TO_RIGHT -> { pan(-1.6f + 3.2f * s); dist = 0.18f; spread = 0.25f; gain = 0.55f + 0.45f * half }
            StageMovement.RIGHT_TO_LEFT -> { pan(1.6f - 3.2f * s); dist = 0.18f; spread = 0.25f; gain = 0.55f + 0.45f * half }
            StageMovement.CENTER_TO_LEFT -> { pan(-1.55f * s); dist = 0.20f + 0.25f * p; spread = 0.3f * s; gain = 1f - 0.25f * p }
            StageMovement.CENTER_TO_RIGHT -> { pan(1.55f * s); dist = 0.20f + 0.25f * p; spread = 0.3f * s; gain = 1f - 0.25f * p }
            StageMovement.ROUND_TRIP -> { pan(1.45f * sin(TWO_PI_F * p)); dist = 0.22f; spread = 0.2f; gain = 0.75f + 0.25f * half }
            StageMovement.PENDULUM -> { pan(1.25f * sin(3f * TWO_PI_F * p + ph)); dist = 0.25f; spread = 0.15f; gain = 0.85f }
            StageMovement.HORIZONTAL_ORBIT -> {
                pan(sin(TWO_PI_F * p + ph)); dist = 0.30f + 0.20f * (0.5f + 0.5f * sin(TWO_PI_F * p + ph + 1.2f))
                spread = 0.35f; gain = 1f
            }
            StageMovement.CENTER_BURST -> {
                pan(0.25f * sin(6f * TWO_PI_F * p)); dist = 0.05f + 0.55f * s; spread = s
                gain = (1f - 0.55f * p).coerceAtLeast(0f)
            }
            StageMovement.SPHERICAL_WAVE -> {
                pan(0.55f * sin(3f * TWO_PI_F * p + ph)); dist = 0.08f + 0.80f * s; spread = sin(PI * p).toFloat()
                gain = (1f - 0.45f * p) * (0.35f + 0.65f * sin(PI * p).toFloat())
            }
            StageMovement.EXPANDING_RING -> {
                pan(sin(2f * TWO_PI_F * p + ph)); dist = 0.15f + 0.55f * s; spread = s
                gain = (1f - 0.30f * p).coerceAtLeast(0f)
            }
            StageMovement.DOUBLE_WAVE -> {
                val a = if (p < 0.5f) p * 2f else (p - 0.5f) * 2f
                pan(0.6f * sin(TWO_PI_F * a + ph)); dist = 0.08f + 0.68f * smooth(a); spread = sin(PI * a).toFloat()
                gain = (1f - 0.25f * a) * (0.55f + 0.45f * sin(PI * a).toFloat())
            }
            StageMovement.RIPPLE -> {
                dist = 0.14f + 0.10f * p + 0.03f * sin(8f * PI * p).toFloat(); pan(0.35f * sin(4f * TWO_PI_F * p + ph))
                spread = 0.6f * sin(PI * p).toFloat(); gain = (1f - 0.35f * p).coerceAtLeast(0f)
            }
            StageMovement.RIPPLE_CASCADE -> {
                val k = (p * 5f).toInt().toFloat() / 5f
                dist = 0.10f + 0.72f * k + 0.04f * sin(10f * PI * p).toFloat(); pan(0.8f * sin(3f * TWO_PI_F * p + ph))
                spread = 0.8f * (1f - k); gain = (1f - 0.5f * k).coerceAtLeast(0f)
            }
            StageMovement.WATER_DROP -> {
                dist = 0.08f + 0.10f * p; pan(0.12f * sin(5f * TWO_PI_F * p)); spread = s
                gain = (1f - 0.55f * p).coerceAtLeast(0f)
            }
            StageMovement.RADIAL_DIFFUSION -> {
                pan(1.15f * sin(3f * TWO_PI_F * p + ph)); dist = 0.18f + 0.78f * s; spread = s
                gain = (1f - 0.60f * p).coerceAtLeast(0f)
            }
            StageMovement.SPHERICAL_FADE -> {
                pan(0.45f * sin(2f * TWO_PI_F * p + ph)); dist = 0.12f + 0.80f * s; spread = sin(PI * p).toFloat()
                gain = (1f - p).pow(1.5f)
            }
            StageMovement.INFINITE_WAVE -> {
                pan(sin(TWO_PI_F * p + ph) * (0.4f + 0.6f * sin(PI * p).toFloat())); dist = 0.25f + 0.35f * (0.5f - 0.5f * cos(2f * TWO_PI_F * p).toFloat())
                spread = 0.5f; gain = 0.65f + 0.35f * sin(PI * p).toFloat()
            }
            StageMovement.WAVE_COLLISION -> {
                val a = abs(2f * p - 1f)
                pan((if (p < 0.5f) -1.2f else 1.2f) * (1f - a)); dist = 0.12f + 0.5f * a; spread = 1f - a
                gain = 0.45f + 0.55f * a
            }
            StageMovement.WAVE_REFLECTION -> {
                pan(sin(TWO_PI_F * p + ph) * s); dist = 0.15f + 0.4f * sin(PI * p).toFloat() + 0.25f * (1f - p)
                spread = sin(PI * p).toFloat(); gain = (1f - 0.35f * p).coerceAtLeast(0f)
            }
            StageMovement.NEAR_TO_FAR -> { pan(0.20f * sin(TWO_PI_F * p + ph)); dist = 0.05f + 0.85f * s; spread = 0.3f * s; gain = 1f - 0.30f * p }
            StageMovement.FAR_TO_NEAR -> { pan(0.20f * sin(TWO_PI_F * p + ph)); dist = 0.90f - 0.80f * s; spread = 0.3f * (1f - s); gain = 0.70f + 0.30f * p }
            StageMovement.FLYBY -> {
                pan(-1.6f + 3.2f * s); dist = 0.08f + 0.80f * half; spread = 0.35f * half
                gain = 0.55f + 0.45f * half
            }
            StageMovement.DEPTH_ORBIT -> {
                val th = TWO_PI_F * p + ph
                pan(sin(th)); dist = 0.50f - 0.35f * cos(th).toFloat().coerceIn(-1f, 1f); spread = 0.4f; gain = 0.9f + 0.1f * sin(th)
            }
            StageMovement.RECEDING_ECHO -> { pan(0.3f * sin(4f * TWO_PI_F * p)); dist = 0.15f + 0.82f * s; spread = 0.5f * s; gain = (1f - 0.70f * p).coerceAtLeast(0f) }
            StageMovement.APPROACHING_PULSE -> { pan(0.15f * sin(3f * TWO_PI_F * p)); dist = 0.88f * (1f - s) + 0.05f; spread = 0.25f; gain = 0.60f + 0.40f * s }
            StageMovement.FOREGROUND_TO_BACKGROUND -> { pan(0.35f * sin(2f * TWO_PI_F * p + ph)); dist = 0.06f + 0.90f * s; spread = 0.6f * s; gain = (1f - 0.55f * p).coerceAtLeast(0f) }
            StageMovement.ASCENDING -> { pan(0.55f * sin(PI * p).toFloat() + 0.15f * sin(3f * TWO_PI_F * p + ph)); el = -0.85f + 1.7f * s; dist = 0.28f + 0.2f * p; spread = 0.3f; gain = 0.8f + 0.2f * sin(PI * p).toFloat() }
            StageMovement.DESCENDING -> { pan(0.55f * sin(PI * p).toFloat() - 0.15f * sin(3f * TWO_PI_F * p + ph)); el = 0.85f - 1.7f * s; dist = 0.28f + 0.2f * p; spread = 0.3f; gain = 0.8f + 0.2f * sin(PI * p).toFloat() }
            StageMovement.FLOATING -> { pan(0.45f * sin(2f * TWO_PI_F * p + ph)); el = 0.35f * sin(3f * PI * p + ph).toFloat(); dist = 0.35f + 0.15f * (0.5f + 0.5f * sin(TWO_PI_F * p)); spread = 0.4f; gain = 0.85f + 0.15f * sin(PI * p).toFloat() }
            StageMovement.FALLING_PARTICLES -> { pan(0.9f * sin(4f * TWO_PI_F * p + ph)); el = 0.75f - 1.4f * p; dist = 0.18f + 0.55f * p; spread = 0.5f; gain = (1f - 0.4f * p).coerceAtLeast(0f) }
            StageMovement.RISING_PARTICLES -> { pan(0.9f * sin(4f * TWO_PI_F * p + ph + 1.3f)); el = -0.75f + 1.4f * p; dist = 0.18f + 0.55f * p; spread = 0.5f; gain = (1f - 0.4f * p).coerceAtLeast(0f) }
            StageMovement.SPIRAL_IN -> {
                pan(sin(2f * TWO_PI_F * p + ph) * (1f - 0.75f * s)); dist = 0.88f - 0.76f * s; el = -0.45f + 0.9f * p
                spread = 0.7f + 0.3f * (1f - s); gain = 0.55f + 0.45f * s
            }
            StageMovement.SPIRAL_OUT -> {
                pan(sin(2f * TWO_PI_F * p + ph) * (0.25f + 0.75f * s)); dist = 0.10f + 0.72f * s; el = 0.45f - 0.9f * p
                spread = 0.4f + 0.6f * s; gain = (1f - 0.30f * p).coerceAtLeast(0f)
            }
            StageMovement.HELIX -> { pan(sin(2f * TWO_PI_F * p + ph)); el = -0.8f + 1.6f * p; dist = 0.25f + 0.30f * (0.5f + 0.5f * sin(2f * TWO_PI_F * p + ph + 2f)); spread = 0.45f; gain = 1f }
            StageMovement.DOUBLE_ORBIT -> { pan(0.6f * sin(2f * TWO_PI_F * p + ph) + 0.4f * sin(TWO_PI_F * p + ph * 0.5f)); dist = 0.35f + 0.2f * cos(2f * TWO_PI_F * p).toFloat(); el = 0.3f * sin(TWO_PI_F * p); spread = 0.5f; gain = 0.9f + 0.1f * sin(PI * p).toFloat() }
            StageMovement.CROSS_ORBIT -> { pan(sin(TWO_PI_F * p + ph) * (0.55f + 0.45f * cos(2f * TWO_PI_F * p).toFloat())); dist = 0.30f + 0.25f * (1f - abs(sin(TWO_PI_F * p))); el = 0.25f * sin(4f * PI * p + ph).toFloat(); spread = 0.5f; gain = 1f }
            StageMovement.SPHERICAL_ORBIT -> { pan(sin(TWO_PI_F * p + ph)); dist = 0.48f + 0.32f * sin(TWO_PI_F * p + ph + HALF_PI).toFloat(); el = 0.45f * sin(TWO_PI_F * p + ph); spread = 0.6f; gain = 0.9f + 0.1f * sin(TWO_PI_F * p).toFloat() }
            StageMovement.WAVE_SPIRAL -> { pan(sin(3f * TWO_PI_F * p + ph) * (0.30f + 0.70f * s)); dist = 0.15f + 0.62f * s; el = 0.35f * sin(4f * PI * p).toFloat(); spread = 0.3f + 0.5f * s; gain = (1f - 0.25f * p).coerceAtLeast(0f) }
            StageMovement.EXPANDING_GALAXY -> { pan(sin(4f * TWO_PI_F * p + ph) * s); dist = 0.08f + 0.82f * s; el = 0.4f * sin(6f * PI * p + ph).toFloat(); spread = s; gain = (1f - 0.25f * p).coerceAtLeast(0f) }
            StageMovement.SURROUNDING_PULSE -> { pan(sin(4f * TWO_PI_F * p + ph)); dist = 0.35f; spread = 0.5f + 0.4f * sin(PI * p).toFloat(); gain = 0.50f + 0.50f * (0.5f + 0.5f * sin(8f * PI * p).toFloat()) }
            StageMovement.PASSING_SPHERE -> { pan(sin(TWO_PI_F * p + ph) * (0.35f + 0.65f * sin(PI * p).toFloat())); dist = 0.14f + 0.62f * abs(sin(2f * TWO_PI_F * p)).toFloat(); el = 0.3f * (1f - 2f * p); spread = 0.5f * sin(PI * p).toFloat(); gain = 0.6f + 0.4f * half }
            // v0.24 movements — v0.23-compatible 5-value projection (the v0.24 director uses MovementTrajectoriesV024).
            StageMovement.STONE_IN_WATER -> { pan(0.85f * sin(2f * TWO_PI_F * p + ph)); dist = 0.05f + 0.85f * s; el = 0.35f * sin(2f * TWO_PI_F * p + ph).toFloat(); spread = 0.7f * sin(PI * p).toFloat(); gain = (1f - 0.25f * p).coerceAtLeast(0f) }
            StageMovement.CIRCULAR_PROPAGATION -> { pan(sin(TWO_PI_F * p + ph)); dist = 0.18f + 0.62f * s; el = 0.30f * sin(TWO_PI_F * p + ph + 0.7f).toFloat(); spread = 0.5f; gain = (1f - 0.2f * p).coerceAtLeast(0f) }
            StageMovement.SURROUND_SWEEP -> { pan(sin(2f * TWO_PI_F * p + ph)); dist = 0.28f + 0.25f * (0.5f + 0.5f * sin(TWO_PI_F * p).toFloat()); el = 0.35f * sin(3f * TWO_PI_F * p + ph).toFloat(); spread = 0.5f; gain = 0.9f }
            StageMovement.CONVERGENCE_SPIRAL -> { pan(sin(2f * TWO_PI_F * p + ph) * (1f - 0.88f * s)); dist = 0.94f - 0.86f * s; el = 0.5f - 1.0f * p; spread = 0.6f; gain = 0.85f + 0.15f * s }
            StageMovement.SPHERE_FRONT_TO_BACK -> { pan(0.4f * sin(TWO_PI_F * p + ph)); dist = 0.06f + 0.88f * s; el = 0.30f * sin(PI * p).toFloat(); spread = 0.4f; gain = 1f - 0.15f * p }
            StageMovement.SPHERE_BACK_TO_FRONT -> { pan(0.4f * sin(TWO_PI_F * p + ph)); dist = 0.94f - 0.86f * s; el = 0.30f * sin(PI * p).toFloat(); spread = 0.4f; gain = 0.85f + 0.15f * p }
        }
        out[0] = clamp(az, -HALF_PI, HALF_PI)
        out[1] = clamp(el, -1f, 1f)
        out[2] = clamp(dist, 0f, 1f)
        out[3] = clamp(spread, 0f, 1f)
        out[4] = clamp(gain, 0f, 1.2f)
    }

    private const val TWO_PI_F = (2.0 * PI).toFloat()

    private fun smooth(x: Float): Float = x * x * (3f - 2f * x)
    private fun clamp(v: Float, lo: Float, hi: Float): Float = if (v < lo) lo else if (v > hi) hi else v

    /** True when the movement is a directional pass (deliberately asymmetric over one cue). */
    fun isDirectional(m: StageMovement): Boolean = m == StageMovement.LEFT_TO_RIGHT || m == StageMovement.RIGHT_TO_LEFT ||
        m == StageMovement.CENTER_TO_LEFT || m == StageMovement.CENTER_TO_RIGHT || m == StageMovement.FLYBY ||
        m == StageMovement.NEAR_TO_FAR || m == StageMovement.FAR_TO_NEAR || m == StageMovement.FOREGROUND_TO_BACKGROUND ||
        m == StageMovement.RECEDING_ECHO || m == StageMovement.APPROACHING_PULSE || m == StageMovement.ASCENDING ||
        m == StageMovement.DESCENDING || m == StageMovement.FALLING_PARTICLES || m == StageMovement.RISING_PARTICLES ||
        m == StageMovement.SPIRAL_IN || m == StageMovement.SPIRAL_OUT || m == StageMovement.CENTER_BURST ||
        m == StageMovement.SPHERICAL_FADE || m == StageMovement.RADIAL_DIFFUSION || m == StageMovement.WATER_DROP ||
        m == StageMovement.SPHERE_FRONT_TO_BACK || m == StageMovement.SPHERE_BACK_TO_FRONT

    /** Unused helper kept for tests: exponential fade shape. */
    fun fade(p: Float): Float = exp(-3f * p)
}
