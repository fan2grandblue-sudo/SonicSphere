package com.sonicsphere.capturelab

import kotlin.math.exp
import kotlin.math.tanh

/**
 * Minimal deterministic DSP used by the external-capture lab to prove that captured PCM can be
 * processed before restitution: mid/side widening (x1.35) + one-pole low shelf (160 Hz, +0.8) +
 * -1.4 dB gain + soft limiter at 0.95. State kept between blocks (one-pole low-pass memory).
 */
class CaptureLabDsp(sampleRate: Int) {
    private var lpL = 0f
    private var lpR = 0f
    private val a = (1.0 - exp(-2.0 * Math.PI * 160.0 / sampleRate)).toFloat()

    fun process(input: FloatArray, frames: Int, out: FloatArray) {
        for (i in 0 until frames) {
            val l = input[2 * i]
            val r = input[2 * i + 1]
            lpL += a * (l - lpL)
            lpR += a * (r - lpR)
            val l2 = l + 0.8f * lpL
            val r2 = r + 0.8f * lpR
            val m = (l2 + r2) * 0.5f
            val s = (l2 - r2) * 0.5f
            val yl = (m + s * WIDTH) * 0.85f
            val yr = (m - s * WIDTH) * 0.85f
            out[2 * i] = soft(yl)
            out[2 * i + 1] = soft(yr)
        }
    }

    private fun soft(x: Float): Float = when {
        x > 0.95f -> 0.95f + 0.05f * tanh((x - 0.95f) * 20f)
        x < -0.95f -> -0.95f - 0.05f * tanh((-x - 0.95f) * 20f)
        else -> x
    }

    companion object {
        const val WIDTH = 1.35f
    }
}
