package com.sonicsphere.core.stage

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** v0.32 — shared test helpers for the A/B campaign (bands, transients, materials). */
object V032TestSupport {
    const val SR = 48000

    data class BandStats(val rmsDb: Double, val peakDb: Double, val crestDb: Double)

    /** Stereo RMS/peak/crest of a band [lo, hi] (biquad HP + LP, as V029TestSupport.band). */
    fun bandStats(l: FloatArray, r: FloatArray, lo: Double, hi: Double): BandStats {
        val bl = V029TestSupport.band(l, lo, hi)
        val br = V029TestSupport.band(r, lo, hi)
        val n = min(bl.size, br.size)
        var s = 0.0; var p = 0.0
        for (i in 0 until n) {
            val a = bl[i].toDouble(); val b = br[i].toDouble()
            s += a * a + b * b
            val pa = abs(a); val pb = abs(b)
            if (pa > p) p = pa
            if (pb > p) p = pb
        }
        val rms = sqrt(s / (2.0 * n.coerceAtLeast(1)))
        val rmsDb = 20.0 * log10(rms + 1e-12)
        val peakDb = 20.0 * log10(p + 1e-12)
        return BandStats(rmsDb, peakDb, peakDb - rmsDb)
    }

    /** Broadband stereo crest factor (dB, peak − RMS). */
    fun crestDb(l: FloatArray, r: FloatArray): Double {
        val n = min(l.size, r.size)
        var s = 0.0; var p = 0.0
        for (i in 0 until n) {
            val a = l[i].toDouble(); val b = r[i].toDouble()
            s += a * a + b * b
            val pa = abs(a); val pb = abs(b)
            if (pa > p) p = pa
            if (pb > p) p = pb
        }
        val rms = sqrt(s / (2.0 * n.coerceAtLeast(1)))
        return 20.0 * log10((p + 1e-12) / (rms + 1e-12))
    }

    /** Material names of the v0.32 campaign (v0.30/v0.31 panel + complementary cases). */
    val materials = listOf(
        // v0.30/v0.31 core panel (9)
        "structured_track", "hot_bass_voice", "brickwall_pop", "dynamic_pop", "electronic_dense",
        "melancholic_nocturne", "calm_piano", "instrumental_groove", "powerful_bass",
        // complementary cases required by the v0.32 campaign
        "voice_only", "bass_drop_voice", "compressed_mix", "fast_percussion",
        "wide_stereo_electronic", "calm_pad", "sudden_transitions",
    )

    fun material(name: String): Pair<FloatArray, FloatArray> {
        val (l, r) = V030TestSupport.panelSignal(name, 8.0)
        val maxN = if (name == "sudden_transitions") 12 * SR else 8 * SR
        val n = min(min(l.size, r.size), maxN)
        return l.copyOf(n) to r.copyOf(n)
    }
}
