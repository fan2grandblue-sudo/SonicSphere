package com.sonicsphere.core.dsp

import kotlin.math.abs

/**
 * Auto EQ: rule-based automatic tonal balance.
 *
 * Input is the ten octave-band energy shares measured by [com.sonicsphere.core.smart.SignalAnalyzer]
 * (dB relative to total power, same bands as the graphic EQ). Each band is
 * compared with a smoothed local trend (triangular 5-band average) and the
 * deviation is corrected by a bounded negative feedback. Corrections are
 * centred so the average gain stays neutral, then lightly smoothed. No machine
 * learning, no audio leaves the device; the result is deterministic and bounded
 * to +/- [MAX_CORRECTION_DB].
 *
 * Limits: this balances the spectrum of what is playing. It is not a measured
 * headphone calibration (Android does not expose a measurement microphone or a
 * headset model) and it cannot create missing frequencies.
 */
object AutoEq {
    const val BANDS = 10
    const val MAX_CORRECTION_DB = 3.5f
    private const val FEEDBACK = 0.6f
    private const val SILENCE_MAX_DB = -45f

    /** Frequency labels matching the 10-band graphic EQ (band0..band9). */
    val FREQ_LABELS = arrayOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")

    // Triangular weights for the 5-band local trend.
    private val TREND_WEIGHTS = intArrayOf(1, 2, 3, 2, 1)

    /**
     * Returns ten EQ gains in dB (band0..band9) for the measured band shares.
     * Flat input, silence, invalid or non-finite input produce all zeros.
     */
    fun compute(bandShareDb: FloatArray, valid: Boolean, maxCorrectionDb: Float = MAX_CORRECTION_DB): FloatArray {
        val out = FloatArray(BANDS)
        val limit = maxCorrectionDb.coerceIn(0f, MAX_CORRECTION_DB)
        if (!valid || limit <= 0f || bandShareDb.size < BANDS) return out
        var maxDb = -120f
        for (i in 0 until BANDS) {
            val v = bandShareDb[i]
            if (!v.isFinite()) return out
            if (v > maxDb) maxDb = v
        }
        // Every band below -45 dB of the total power means silence or no usable measurement.
        if (maxDb < SILENCE_MAX_DB) return out

        val trend = FloatArray(BANDS)
        for (i in 0 until BANDS) {
            var acc = 0f
            var wsum = 0f
            for (k in -2..2) {
                val j = (i + k).coerceIn(0, BANDS - 1)
                val w = TREND_WEIGHTS[k + 2].toFloat()
                acc += bandShareDb[j] * w
                wsum += w
            }
            trend[i] = acc / wsum
        }

        // Negative feedback: a band above its local trend is cut, a band below is boosted.
        var mean = 0f
        for (i in 0 until BANDS) {
            val dev = bandShareDb[i] - trend[i]
            out[i] = (-FEEDBACK * dev).coerceIn(-limit, limit)
            mean += out[i]
        }
        mean /= BANDS
        for (i in 0 until BANDS) {
            out[i] = (out[i] - mean).coerceIn(-limit, limit)
        }
        // Light neighbour smoothing avoids sharp band-to-band steps.
        val smoothed = FloatArray(BANDS)
        for (i in 0 until BANDS) {
            val a = out[(i - 1).coerceAtLeast(0)]
            val b = out[i]
            val c = out[(i + 1).coerceAtMost(BANDS - 1)]
            smoothed[i] = (0.25f * a + 0.5f * b + 0.25f * c).coerceIn(-limit, limit)
        }
        return smoothed
    }

    /** True when at least one band gets a meaningful correction. */
    fun hasCorrection(gains: FloatArray): Boolean = gains.any { abs(it) >= 0.1f }

    /** Short human-readable summary of the corrections (French UI). */
    fun describe(gains: FloatArray): String {
        val parts = ArrayList<String>()
        for (i in 0 until minOf(BANDS, gains.size)) {
            val g = gains[i]
            if (abs(g) >= 0.1f) {
                val sign = if (g > 0f) "+" else "−"
                parts += "${FREQ_LABELS[i]} Hz $sign${"%.1f".format(abs(g)).replace('.', ',')} dB"
            }
        }
        return if (parts.isEmpty()) "aucune correction (spectre déjà équilibré)"
        else parts.joinToString(" · ")
    }
}
