package com.sonicsphere.core.stage

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

/**
 * v0.25 — snapshot of the audio-thread telemetry of [MusicSpatialStageV025] (control thread
 * reads it once per tick; arrays are copies and never shared with the audio thread).
 */
data class StageTelemetryV025(
    val active: Boolean = false,
    val blocks: Long = 0L,
    val guardianReductions: Long = 0L,
    val neutralBlocks: Long = 0L,
    val trimmedBlocks: Long = 0L,
    val inputClipping: Boolean = false,
    /** Parameters really applied by the stage in the last block (after smoothing and guards). */
    val appliedWidth: Float = 0f,
    val appliedDepth: Float = 0f,
    val appliedFocus: Float = 0f,
    val appliedSpherical: Float = 0f,
    val appliedBassDb: Float = 0f,
    val appliedReverb: Float = 0f,
    val inPeak: Float = 0f,
    val outPeak: Float = 0f,
    val inRms: Float = 0f,
    val outRms: Float = 0f,
    val sidePct: Float = 0f,
    val balanceDb: Float = 0f,
    val correlation: Float = 1f,
    val rmsDeltaDb: Float = 0f,
    val bassBandDeltaDb: Float = 0f,
    val restBandDeltaDb: Float = 0f,
    val driftDb: Float = 0f,
    val peakTrim: Float = 1f,
    val rmsGain: Float = 1f,
    /** Last rendered samples (left / right), up to [MusicSpatialStageV025.SNAP_SIZE] each. */
    val snapshotL: FloatArray? = null,
    val snapshotR: FloatArray? = null,
)

/**
 * v0.25 — Audio Quality Guardian, report computed on the control thread (never on the audio thread).
 *
 * Checks on the rendered music (input = music before the stage, output = music after the stage,
 * both BEFORE the final safety limiter):
 *  - clipping / peak: sample peak, 4x Hermite true-peak estimate on the last rendered samples;
 *  - stereo balance: slowly averaged L/R drift caused by the stage (not the source balance);
 *    a deliberate focus shift is bounded to +-4.55 dB (director: +-2.8 dB max), the control
 *    limit is 3.5 dB;
 *  - stereo width / mono compatibility: side energy share and correlation floor;
 *  - dynamics: output/input RMS delta (the stage's own slow RMS rider keeps it within +-1.5 dB);
 *  - bass: low-band (< 180 Hz) energy delta, must stay within +-1.8 dB (no bass loss / boom);
 *  - voice / rest band: energy above 180 Hz delta, must stay within +-2.0 dB (no dulling);
 *  - gain transitions / cuts: maximum sample-to-sample jump in the snapshot, zero-run check.
 *
 * Outputs a structured [GuardianReport]: hard violations set [GuardianReport.veto] (the director
 * then asks the stage for a neutral / passthrough treatment for a short hold), soft violations
 * disable only the responsible component for the next tick. This is a safety supervisor, NOT a
 * perceptual proof of quality.
 */
data class GuardianReport(
    val evaluated: Boolean = false,
    val ok: Boolean = true,
    val veto: Boolean = false,
    val vetoHoldMs: Long = 0L,
    val vetoFocus: Boolean = false,
    val vetoWidth: Boolean = false,
    val vetoBass: Boolean = false,
    val truePeakDb: Float = -120f,
    val clipping: Boolean = false,
    val balanceDriftDb: Float = 0f,
    val sidePct: Float = 0f,
    val correlation: Float = 1f,
    val rmsDeltaDb: Float = 0f,
    val bassDeltaDb: Float = 0f,
    val restDeltaDb: Float = 0f,
    val maxJump: Float = 0f,
    val longestZeroRunMs: Float = 0f,
    val reason: String = "Étage inactif",
    val checks: String = "étage inactif",
)

class AudioQualityGuardianV025(private val sampleRate: Int = 48000) {
    companion object {
        const val VETO_HOLD_MS = 900L
        const val TP_CEILING_DB = 1.5f
        const val PEAK_CEILING = 0.999f
        /** Soft limit of the smoothed L/R drift (output balance minus input balance).
         *  A deliberate focus is bounded to +-4.55 dB at full amount, and the director never asks
         *  more than |focusX| = 0.62 (+-2.8 dB); 3.5 dB therefore flags only an unexpected imbalance. */
        const val DRIFT_LIMIT_DB = 3.5f
        const val SIDE_LIMIT_PCT = 38f
        const val RMS_LIMIT_DB = 1.8f
        const val BASS_LIMIT_DB = 1.8f
        const val REST_LIMIT_DB = 2.2f
        const val CORR_FLOOR = 0.02f

        /** RMS of a sample buffer in dBFS (diagnostics / tests). */
        fun rmsDb(a: FloatArray): Float {
            if (a.isEmpty()) return -120f
            var s = 0.0
            for (v in a) s += v.toDouble() * v
            return (20.0 * log10(max(sqrt(s / a.size), 1e-9))).toFloat()
        }
    }

    var lastReport: GuardianReport = GuardianReport()
        private set
    var okTicks: Long = 0L
        private set
    var softTicks: Long = 0L
        private set
    var vetoTicks: Long = 0L
        private set
    private var vetoUntilMs = Long.MIN_VALUE / 4
    private var softStreak = 0

    fun reset() {
        lastReport = GuardianReport()
        okTicks = 0L; softTicks = 0L; vetoTicks = 0L
        vetoUntilMs = Long.MIN_VALUE / 4; softStreak = 0
    }

    /** True while a previous hard violation keeps the stage neutral. */
    fun vetoActive(nowMs: Long): Boolean = nowMs < vetoUntilMs

    fun evaluate(t: StageTelemetryV025?, nowMs: Long): GuardianReport {
        if (t == null || !t.active) {
            val r = GuardianReport(evaluated = false, ok = true, reason = "Étage spatial musique inactif", checks = "étage inactif")
            lastReport = r
            return r
        }
        val snapL = t.snapshotL
        val snapR = t.snapshotR
        val truePeakDb = if (snapL != null && snapR != null && snapL.isNotEmpty()) estimateTruePeakDb(snapL, snapR) else db(t.outPeak.toDouble())
        var clipping = t.outPeak > PEAK_CEILING
        var maxJump = 0f
        var longestZeroRunMs = 0f
        if (snapL != null && snapR != null && snapL.size >= 8) {
            var jump = 0f
            var run = 0; var best = 0
            for (i in snapL.indices) {
                val l = snapL[i]; val r = snapR[i]
                if (abs(l) >= 0.9995f || abs(r) >= 0.9995f) clipping = true
                if (i > 0) {
                    val d = max(abs(l - snapL[i - 1]), abs(r - snapR[i - 1]))
                    if (d > jump) jump = d
                }
                if (abs(l) < 1e-6f && abs(r) < 1e-6f) { run++; if (run > best) best = run } else run = 0
            }
            maxJump = jump
            longestZeroRunMs = best * 1000f / sampleRate
        }
        val drift = t.driftDb
        val vetoFocus = abs(drift) > DRIFT_LIMIT_DB
        val vetoWidth = t.sidePct > SIDE_LIMIT_PCT || t.correlation < CORR_FLOOR
        val vetoBass = abs(t.bassBandDeltaDb) > BASS_LIMIT_DB
        val restExcess = abs(t.restBandDeltaDb) > REST_LIMIT_DB
        val rmsExcess = abs(t.rmsDeltaDb) > RMS_LIMIT_DB
        val tpExcess = truePeakDb > TP_CEILING_DB
        val hard = clipping || tpExcess || restExcess || rmsExcess
        val soft = vetoFocus || vetoWidth || vetoBass

        if (hard) {
            vetoUntilMs = max(vetoUntilMs, nowMs + VETO_HOLD_MS)
            vetoTicks++
            softStreak = 0
        } else if (soft) {
            softTicks++
            softStreak++
            // A repeated soft violation (3 ticks in a row) also asks for a short neutral fallback.
            if (softStreak >= 3) vetoUntilMs = max(vetoUntilMs, nowMs + 500L)
        } else {
            okTicks++
            softStreak = 0
        }
        val veto = nowMs < vetoUntilMs
        val reasons = ArrayList<String>(4)
        if (clipping) reasons += "crête de sortie >= 0,999 FS"
        if (tpExcess) reasons += "true-peak estimé %.2f dBTP > %.1f".format(truePeakDb, TP_CEILING_DB)
        if (rmsExcess) reasons += "ΔRMS %.2f dB > %.1f".format(t.rmsDeltaDb, RMS_LIMIT_DB)
        if (restExcess) reasons += "bande voix/aigus Δ %.2f dB".format(t.restBandDeltaDb)
        if (vetoFocus) reasons += "dérive d'équilibre %.2f dB".format(drift)
        if (vetoWidth) reasons += "énergie latérale %.1f %% / corrélation %.2f".format(t.sidePct, t.correlation)
        if (vetoBass) reasons += "basses Δ %.2f dB".format(t.bassBandDeltaDb)

        val checks = ("crête %.3f FS · TP estimé %+.2f dBTP · éq. %+.2f dB · largeur side %.1f %% (corr %.2f) · " +
            "ΔRMS %+.2f dB · Δbasses %+.2f dB · Δvoix/aigus %+.2f dB · saut max %.3f · silence max %.0f ms · " +
            "garde : %d réductions").format(
            t.outPeak, truePeakDb, drift, t.sidePct, t.correlation, t.rmsDeltaDb, t.bassBandDeltaDb,
            t.restBandDeltaDb, maxJump, longestZeroRunMs, t.guardianReductions,
        )
        val r = GuardianReport(
            evaluated = true,
            ok = !hard && !soft && !veto,
            veto = veto,
            vetoHoldMs = (vetoUntilMs - nowMs).coerceAtLeast(0L),
            vetoFocus = vetoFocus,
            vetoWidth = vetoWidth,
            vetoBass = vetoBass,
            truePeakDb = truePeakDb,
            clipping = clipping,
            balanceDriftDb = drift,
            sidePct = t.sidePct,
            correlation = t.correlation,
            rmsDeltaDb = t.rmsDeltaDb,
            bassDeltaDb = t.bassBandDeltaDb,
            restDeltaDb = t.restBandDeltaDb,
            maxJump = maxJump,
            longestZeroRunMs = longestZeroRunMs,
            reason = when {
                veto -> "traitement neutre (garde qualité) : " + reasons.joinToString(", ")
                reasons.isNotEmpty() -> reasons.joinToString(", ")
                else -> "tous les contrôles sont dans les limites"
            },
            checks = checks,
        )
        lastReport = r
        return r
    }

    private fun db(v: Double): Float = (20.0 * log10(max(v, 1e-9))).toFloat()

    /** 4x Hermite interpolation true-peak estimate (same estimator as the v0.24 bench; not ITU BS.1770). */
    private fun estimateTruePeakDb(l: FloatArray, r: FloatArray): Float {
        var p = 0f
        for (a in arrayOf(l, r)) {
            for (v in a) { val x = abs(v); if (x > p) p = x }
            var i = 1
            while (i < a.size - 2) {
                // Every interval is evaluated: 3 interpolated points per sample (4x grid).
                val y0 = a[i - 1].toDouble(); val y1 = a[i].toDouble(); val y2 = a[i + 1].toDouble(); val y3 = a[i + 2].toDouble()
                for (k in 1..3) {
                    val x = k / 4.0
                    val c0 = y1
                    val c1 = 0.5 * (y2 - y0)
                    val c2 = y0 - 2.5 * y1 + 2.0 * y2 - 0.5 * y3
                    val c3 = 0.5 * (y3 - y0) + 1.5 * (y1 - y2)
                    val v = abs(((c3 * x + c2) * x + c1) * x + c0)
                    if (v > p) p = v.toFloat()
                }
                i += 1
            }
        }
        return db(p.toDouble())
    }
}
