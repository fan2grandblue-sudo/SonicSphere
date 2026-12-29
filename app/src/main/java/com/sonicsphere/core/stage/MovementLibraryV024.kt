package com.sonicsphere.core.stage

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * v0.24 — real full-excursion trajectories for the 47 [StageMovement]s, written for the
 * v0.24 point-source binaural stage ([SpatialStageV024] + [SpatialPannerV024]).
 *
 * Why a second trajectory table? The v0.23 table was tuned for a panner with a 25 % far-ear bed
 * and small lateral excursions (0.12–0.55 of the pan range): a cue measured a few dB of L/R
 * swing at best, which was not audible under music. Here [out] has SIX values:
 *   out[0] azimuth in radians, whose sine is the lateral position x in -1..1 (full left..right);
 *   out[1] elevation cue -1..1 (spectral tilt, simulated);
 *   out[2] distance 0..1 (real attenuation + air absorption in the v0.24 panner);
 *   out[3] spread 0..1 (reverb openness);
 *   out[4] gain multiplier 0.55..1 (bounded, never zero mid-cue unless fading out);
 *   out[5] rear 0..1 (rear cue: HF attenuation + early reflection; simulated, not true front/back).
 *
 * Allocation-free, deterministic. `phase` decorrelates repeated cues.
 */
object MovementTrajectoriesV024 {
    private const val TWO_PI = (2.0 * PI).toFloat()
    private const val HALF_PI = (PI / 2.0).toFloat()

    fun pose(m: StageMovement, pIn: Float, phase: Float, out: FloatArray) {
        val p = pIn.coerceIn(0f, 1f)
        val ph = phase * TWO_PI
        val s = smooth(p)
        val tri = 1f - abs(2f * p - 1f)
        var x = 0f; var el = 0f; var dist = 0.25f; var spread = 0f; var gain = 1f; var rear = 0f

        fun pan(v: Float) { x = clamp(v, -1f, 1f) }

        when (m) {
            // ---------------- Horizontal
            StageMovement.LEFT_TO_RIGHT -> { pan(-1f + 2f * s); dist = 0.10f; spread = 0.25f; gain = 0.9f + 0.1f * tri }
            StageMovement.RIGHT_TO_LEFT -> { pan(1f - 2f * s); dist = 0.10f; spread = 0.25f; gain = 0.9f + 0.1f * tri }
            StageMovement.CENTER_TO_LEFT -> { pan(-s); dist = 0.08f + 0.38f * p; spread = 0.3f * s; gain = 1f - 0.15f * p }
            StageMovement.CENTER_TO_RIGHT -> { pan(s); dist = 0.08f + 0.38f * p; spread = 0.3f * s; gain = 1f - 0.15f * p }
            StageMovement.ROUND_TRIP -> { pan(sin(TWO_PI * p)); dist = 0.14f; spread = 0.2f; gain = 0.88f + 0.12f * tri }
            StageMovement.PENDULUM -> { pan(0.92f * sin(3f * TWO_PI * p + ph)); dist = 0.18f; spread = 0.15f; gain = 0.9f }
            StageMovement.HORIZONTAL_ORBIT -> {
                val th = TWO_PI * p + ph
                pan(sin(th)); dist = 0.25f + 0.25f * (0.5f + 0.5f * sin(th + HALF_PI))
                spread = 0.35f; gain = 1f; rear = 0.70f * (0.5f - 0.5f * cos(th))
            }
            // ---------------- Spherical / aquatic
            StageMovement.CENTER_BURST -> {
                pan(0.55f * sin(2f * TWO_PI * p + ph) * s); dist = 0.03f + 0.88f * s; spread = s
                gain = 1f - 0.22f * p; el = 0.25f * s * sin(TWO_PI * p + ph)
            }
            StageMovement.SPHERICAL_WAVE -> {
                val th = 2f * TWO_PI * p + ph
                pan(sin(th) * (0.20f + 0.80f * s)); dist = 0.05f + 0.88f * s; spread = s
                el = 0.35f * sin(th); gain = 1f - 0.18f * p
            }
            StageMovement.EXPANDING_RING -> {
                val th = 2f * TWO_PI * p + ph
                pan(sin(th) * (0.15f + 0.85f * s)); dist = 0.06f + 0.88f * s; spread = s
                rear = 0.55f * s * (0.5f - 0.5f * cos(th)); gain = 1f - 0.18f * p
            }
            StageMovement.DOUBLE_WAVE -> {
                val a = if (p < 0.5f) p * 2f else (p - 0.5f) * 2f
                val sa = smooth(a); val th = TWO_PI * a + ph
                pan(sin(th) * (0.20f + 0.80f * sa)); dist = 0.05f + 0.80f * sa; spread = sin(PI * a).toFloat()
                gain = 1f - 0.16f * a; rear = 0.45f * sa * (0.5f - 0.5f * cos(th))
            }
            StageMovement.RIPPLE -> {
                pan(sin(2f * TWO_PI * p + ph) * (0.55f + 0.45f * sin(PI * p).toFloat())); dist = 0.07f + 0.55f * s + 0.05f * sin(6f * PI * p).toFloat()
                spread = 0.6f * sin(PI * p).toFloat(); gain = 1f - 0.20f * p
            }
            StageMovement.RIPPLE_CASCADE -> {
                val f = p * 3f; val k = f.toInt().coerceAtMost(2); val local = f - k
                val sl = smooth(local); val th = TWO_PI * local + ph + k * 1.3f
                pan(sin(th) * (0.30f + 0.70f * sl)); dist = (0.06f + 0.30f * k + 0.55f * sl).coerceAtMost(1f)
                spread = 0.8f * (1f - local); gain = (1f - 0.16f * k) * (1f - 0.18f * local)
            }
            StageMovement.WATER_DROP -> {
                pan(0.60f * sin(3f * TWO_PI * p + ph) * s); dist = 0.03f + 0.42f * s; spread = s
                el = 0.2f * s; gain = 1f - 0.28f * p
            }
            StageMovement.RADIAL_DIFFUSION -> {
                val th = 3f * TWO_PI * p + ph
                pan(sin(th) * (0.20f + 0.80f * s)); dist = 0.08f + 0.90f * s; spread = s
                el = 0.40f * sin(2f * TWO_PI * p); gain = 1f - 0.28f * p; rear = 0.5f * s * (0.5f - 0.5f * cos(th))
            }
            StageMovement.SPHERICAL_FADE -> {
                pan(sin(2f * TWO_PI * p + ph) * s); dist = 0.05f + 0.92f * s; spread = sin(PI * p).toFloat()
                gain = (1f - p).pow(1.25f); el = 0.3f * s
            }
            StageMovement.INFINITE_WAVE -> {
                val th = TWO_PI * p + ph
                pan(sin(th)); dist = 0.14f + 0.58f * (0.5f - 0.5f * cos(2f * TWO_PI * p))
                spread = 0.5f; gain = 0.82f + 0.18f * sin(PI * p).toFloat(); rear = 0.6f * (0.5f - 0.5f * cos(th))
            }
            StageMovement.WAVE_COLLISION -> {
                pan(-cos(PI * p).toFloat()); dist = 0.10f + 0.48f * sin(PI * p).toFloat(); spread = sin(PI * p).toFloat()
                gain = 0.75f + 0.25f * sin(PI * p).toFloat()
            }
            StageMovement.WAVE_REFLECTION -> {
                val th = TWO_PI * p + ph
                pan(sin(th) * (1f - 0.45f * s)); dist = 0.08f + 0.75f * sin(PI * p).toFloat() + 0.12f * (1f - p)
                spread = sin(PI * p).toFloat(); gain = 1f - 0.18f * p
            }
            StageMovement.STONE_IN_WATER -> {
                // Centre → expanding sphere → propagation around the listener → receding → dissolve.
                // Starts exactly at the centre (s(0) = 0) whatever the decorrelation phase, then the
                // wave expands and circles the listener while receding.
                // Two turns while the wave expands (s rises 0 -> 1): whatever the decorrelation phase, two
                // opposite extremes happen while the wave is wide. |sin|^0.55 shapes the circle so the
                // wave dwells near the lateral extremes: on a diffuse, reverb-rich water texture the L/R
                // balance really swings across the sphere (measured in V024StageTest); it then recedes
                // (distance 0.92) and dissolves.
                val th = 2f * TWO_PI * p + ph
                val s0 = sin(th)
                val shaped = (if (s0 < 0f) -1f else 1f) * abs(s0).pow(0.55f)
                pan(shaped * 1.0f * s); dist = 0.02f + 0.88f * s
                el = 0.50f * s * sin(th + 0.8f); spread = s; gain = 1f - 0.20f * p
                rear = 0.85f * s * (0.5f - 0.5f * cos(th))
            }
            StageMovement.CIRCULAR_PROPAGATION -> {
                val th = TWO_PI * p + ph
                pan(sin(th)); dist = 0.12f + 0.78f * p; el = 0.30f * sin(th + 0.7f); spread = 0.5f
                gain = 1f - 0.18f * p; rear = 0.80f * (0.5f - 0.5f * cos(th))
            }
            // ---------------- Depth
            StageMovement.NEAR_TO_FAR -> { pan(0.40f * sin(TWO_PI * p + ph)); dist = 0.02f + 0.95f * s; spread = 0.25f * s; gain = 1f - 0.10f * p }
            StageMovement.FAR_TO_NEAR -> { pan(0.40f * sin(TWO_PI * p + ph)); dist = 0.97f - 0.93f * s; spread = 0.25f * (1f - s); gain = 1f }
            StageMovement.FLYBY -> {
                pan(-1f + 2f * s); dist = 0.04f + 0.80f * sin(PI * p).toFloat(); el = 0.35f * sin(PI * p).toFloat()
                spread = 0.35f * sin(PI * p).toFloat(); gain = 0.92f + 0.08f * tri
            }
            StageMovement.DEPTH_ORBIT -> {
                val th = TWO_PI * p + ph
                pan(sin(th)); dist = 0.48f - 0.42f * cos(th); el = 0.25f * sin(th); spread = 0.4f; gain = 1f
                rear = 0.55f * (0.5f - 0.5f * cos(th))
            }
            StageMovement.RECEDING_ECHO -> {
                pan(0.60f * sin(2f * TWO_PI * p + ph)); dist = 0.08f + 0.90f * s; spread = 0.5f * s
                gain = 1f - 0.28f * p; el = 0.2f * s
            }
            StageMovement.APPROACHING_PULSE -> {
                pan(0.45f * sin(3f * TWO_PI * p + ph)); dist = 0.94f - 0.90f * s; spread = 0.25f
                gain = 1f - 0.12f * p; el = -0.15f * s
            }
            StageMovement.FOREGROUND_TO_BACKGROUND -> { pan(0.65f * sin(2f * TWO_PI * p + ph)); dist = 0.02f + 0.96f * s; spread = 0.6f * s; gain = 1f - 0.20f * p }
            StageMovement.SPHERE_FRONT_TO_BACK -> { pan(0.50f * sin(TWO_PI * p + ph)); dist = 0.05f + 0.90f * s; el = 0.30f * sin(PI * p).toFloat(); spread = 0.4f; gain = 1f - 0.12f * p; rear = s }
            StageMovement.SPHERE_BACK_TO_FRONT -> { pan(0.50f * sin(TWO_PI * p + ph)); dist = 0.95f - 0.88f * s; el = 0.30f * sin(PI * p).toFloat(); spread = 0.4f; gain = 0.9f + 0.1f * p; rear = 1f - s }
            // ---------------- Simulated vertical
            StageMovement.ASCENDING -> { pan(0.55f * sin(TWO_PI * p + ph)); el = -1f + 2f * s; dist = 0.12f + 0.45f * p; spread = 0.3f; gain = 1f }
            StageMovement.DESCENDING -> { pan(0.55f * sin(TWO_PI * p + ph)); el = 1f - 2f * s; dist = 0.12f + 0.45f * p; spread = 0.3f; gain = 1f }
            StageMovement.FLOATING -> { pan(0.75f * sin(TWO_PI * p + ph)); el = 0.60f * sin(2f * TWO_PI * p + ph); dist = 0.25f + 0.20f * sin(TWO_PI * p).toFloat(); spread = 0.4f; gain = 0.9f + 0.1f * sin(PI * p).toFloat() }
            StageMovement.FALLING_PARTICLES -> { pan(0.85f * sin(3f * TWO_PI * p + ph)); el = 0.9f - 1.8f * p; dist = 0.08f + 0.65f * p; spread = 0.5f; gain = 1f - 0.18f * p }
            StageMovement.RISING_PARTICLES -> { pan(0.85f * sin(3f * TWO_PI * p + ph + 1.3f)); el = -0.9f + 1.8f * p; dist = 0.08f + 0.65f * p; spread = 0.5f; gain = 1f - 0.18f * p }
            // ---------------- Complex
            StageMovement.SPIRAL_IN -> {
                val th = 2f * TWO_PI * p + ph
                pan(sin(th) * (1f - 0.88f * s)); dist = 0.95f - 0.90f * s; el = -0.5f + 1.0f * p
                spread = 0.7f + 0.3f * (1f - s); gain = 0.85f + 0.15f * s
            }
            StageMovement.SPIRAL_OUT -> {
                val th = 2f * TWO_PI * p + ph
                pan(sin(th) * (0.12f + 0.88f * s)); dist = 0.04f + 0.92f * s; el = 0.5f - 1.0f * p
                spread = 0.4f + 0.6f * s; gain = 1f - 0.18f * p
            }
            StageMovement.HELIX -> {
                val th = 2f * TWO_PI * p + ph
                pan(sin(th)); el = -0.9f + 1.8f * p; dist = 0.24f + 0.36f * (0.5f + 0.5f * sin(th + 2f))
                spread = 0.45f; gain = 1f
            }
            StageMovement.DOUBLE_ORBIT -> {
                val th = TWO_PI * p + ph
                pan(0.62f * sin(2f * TWO_PI * p + ph) + 0.38f * sin(th * 0.5f)); dist = 0.38f + 0.30f * cos(2f * TWO_PI * p + ph)
                el = 0.40f * sin(th); spread = 0.5f; gain = 0.92f + 0.08f * sin(PI * p).toFloat()
            }
            StageMovement.CROSS_ORBIT -> {
                val th = TWO_PI * p + ph
                pan(sin(th) * (0.50f + 0.50f * cos(2f * TWO_PI * p))); dist = 0.20f + 0.55f * (1f - abs(sin(th)))
                el = 0.45f * sin(2f * TWO_PI * p + ph); spread = 0.5f; gain = 1f
            }
            StageMovement.SPHERICAL_ORBIT -> {
                val th = TWO_PI * p + ph
                pan(sin(th)); dist = 0.45f + 0.40f * sin(th + HALF_PI); el = 0.55f * sin(th)
                spread = 0.6f; gain = 0.95f; rear = 0.75f * (0.5f - 0.5f * cos(th))
            }
            StageMovement.WAVE_SPIRAL -> {
                val th = 3f * TWO_PI * p + ph
                pan(sin(th) * (0.20f + 0.80f * s)); dist = 0.05f + 0.90f * s; el = 0.45f * sin(2f * TWO_PI * p + ph)
                spread = 0.3f + 0.5f * s; gain = 1f - 0.18f * p
            }
            StageMovement.EXPANDING_GALAXY -> {
                val th = 4f * TWO_PI * p + ph
                pan(sin(th) * s); dist = 0.03f + 0.93f * s; el = 0.55f * sin(3f * TWO_PI * p + ph)
                spread = s; gain = 1f - 0.20f * p
            }
            StageMovement.SURROUNDING_PULSE -> {
                val th = 4f * TWO_PI * p + ph
                pan(0.95f * sin(th)); dist = 0.22f + 0.30f * (0.5f + 0.5f * sin(th))
                spread = 0.6f; gain = 0.80f + 0.20f * (0.5f + 0.5f * sin(8f * PI * p).toFloat())
            }
            StageMovement.PASSING_SPHERE -> {
                val th = TWO_PI * p + ph
                pan(sin(th) * (0.25f + 0.75f * sin(PI * p).toFloat())); dist = 0.06f + 0.78f * abs(sin(2f * PI * p)).toFloat()
                el = 0.35f * (1f - 2f * p); spread = 0.5f * sin(PI * p).toFloat(); gain = 0.85f + 0.15f * tri
            }
            StageMovement.SURROUND_SWEEP -> {
                val th = 2f * TWO_PI * p + ph
                pan(sin(th)); dist = 0.28f + 0.25f * (0.5f + 0.5f * sin(TWO_PI * p).toFloat()); el = 0.35f * sin(3f * TWO_PI * p + ph)
                spread = 0.5f; gain = 0.92f; rear = 0.78f * (0.5f - 0.5f * cos(th))
            }
            StageMovement.CONVERGENCE_SPIRAL -> {
                val th = 2f * TWO_PI * p + ph
                pan(sin(th) * (1f - 0.90f * s)); dist = 0.95f - 0.92f * s; el = 0.6f - 1.2f * p
                spread = 0.6f; gain = 0.85f + 0.15f * s
            }
        }
        out[0] = asin(clamp(x, -0.995f, 0.995f)).coerceIn(-HALF_PI, HALF_PI)
        out[1] = clamp(el, -1f, 1f)
        out[2] = clamp(dist, 0f, 1f)
        out[3] = clamp(spread, 0f, 1f)
        out[4] = clamp(gain, 0.55f, 1f)
        if (out.size > 5) out[5] = clamp(rear, 0f, 1f)
    }

    private fun smooth(x: Float): Float = x * x * (3f - 2f * x)
    private fun clamp(v: Float, lo: Float, hi: Float): Float = if (v < lo) lo else if (v > hi) hi else v
}
