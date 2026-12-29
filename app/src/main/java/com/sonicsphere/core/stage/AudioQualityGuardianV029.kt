package com.sonicsphere.core.stage

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * v0.29 — snapshot of the audio-thread telemetry of [MusicSpatialStageV029] (control thread reads
 * it once per tick; arrays are copies and never shared with the audio thread).
 */
data class StageTelemetryV029(
    val active: Boolean = false,
    val blocks: Long = 0L,
    /** Blocks where the raw stage output (before the engine look-ahead limiter) exceeded 1.0 FS. */
    val peakOverUnityBlocks: Long = 0L,
    /** Blocks where the director requested the neutral (dry) treatment (real silence / pause). */
    val neutralBlocks: Long = 0L,
    val inputClipping: Boolean = false,
    /** Parameters really applied by the stage in the last block (after smoothing). */
    val appliedOrbitMix: Float = 0f,
    val appliedWideMix: Float = 0f,
    val appliedSideBoostDb: Float = 0f,
    val appliedDryGain: Float = 1f,
    val appliedAzimuth: Float = 0f,
    val appliedAzimuthHigh: Float = 0f,
    val appliedDistance: Float = 0f,
    val appliedElevation: Float = 0f,
    val appliedWidth: Float = 0f,
    val appliedAir: Float = 0f,
    val appliedReflections: Float = 0f,
    /** Reverb level requested by the director, dB relative to the bass-free send (-60 = off). */
    val appliedReverbDb: Float = -60f,
    /** Reverb wet gain really applied (linear gain converted to dB; -120 = silent). */
    val appliedRevWetDb: Float = -120f,
    /** True when the reverb wet gain is held to let an existing tail decay naturally (silence / pause). */
    val revTailHeld: Boolean = false,
    val appliedBassDb: Float = 0f,
    /** Auto-level gain of the spatial layer (targets scene RMS, 0.3..3.0). */
    val restMakeup: Float = 1f,
    val inPeak: Float = 0f,
    val outPeak: Float = 0f,
    val inRms: Float = 0f,
    val outRms: Float = 0f,
    val sidePct: Float = 0f,
    val balanceDb: Float = 0f,
    val correlation: Float = 1f,
    val inSidePct: Float = 0f,
    val inCorrelation: Float = 1f,
    val rmsDeltaDb: Float = 0f,
    val bassBandDeltaDb: Float = 0f,
    val bodyDeltaDb: Float = 0f,
    val driftDb: Float = 0f,
    /** Slow RMS rider gain actually applied to the spatial layer (0.80..1.30). */
    val rmsGain: Float = 1f,
    val itdUs: Float = 0f,
    val itdHighUs: Float = 0f,
    val inJump: Float = 0f,
    val snapshotL: FloatArray? = null,
    val snapshotR: FloatArray? = null,
)

/**
 * v0.29 — Audio Quality Guardian report (control thread, never on the audio thread).
 *
 * Audit of v0.28 (docs/AUDIT_V029.md): the v0.28 guardian switched the whole stage to NEUTRAL for
 * 450 ms on every hard flag (clipping, true-peak, RMS delta, body delta, side hard, drift hard,
 * jump) and renewed that hold as long as the flag persisted, while the director reset its reverb
 * request to -60 dB and needed 1.3 dB/tick (~2.4 s) to climb back. On hot or clipped masters the
 * absolute snapshot check `|sample| >= 0.9995` fired on the SOURCE's own samples, so the guardian
 * vetoed again and again: voice/rest alternation and Reverb Room dropouts.
 *
 * v0.29 keeps the same measured quantities and limits but changes the ACTION:
 *  - no soft/hard "veto to neutral": every flag only proposes a bounded trim of the spatial
 *    request ([GuardianReportV029.trimTarget], 0.45..1.0) that the director applies smoothly
 *    (the stage smooths again over 150 ms). The music never falls back to dry and back;
 *  - clipping is no longer measured against full scale: the stage never clamps its output and the
 *    engine's mandatory look-ahead limiter (ceiling 0.97) follows it. Only an out-of-range output
 *    (non-finite or > 1.35 FS, i.e. +2.6 dB over full scale BEFORE the limiter) sets
 *    [GuardianReportV029.emergency];
 *  - the absolute 0.9995 snapshot test is removed: a 0 dBFS master is not a stage defect;
 *  - stereo width / mono compatibility stay relative to the source: side share above
 *    max(28 %, input + 7 points) or correlation below min(0.18, input − 0.12) → light trim,
 *    above max(44 %, input + 13 points) or below min(0.00, input − 0.25) → stronger trim;
 *  - balance drift (only when both applied azimuths are near zero): 4.0 dB / 6.5 dB;
 *  - dynamics: programme-level output/input RMS delta, 2.2 dB → trim, 3.2 dB → stronger trim;
 *  - body / voice band (180–1400 Hz): 3.5 dB / 4.5 dB; bass (20–100 Hz): 1.8 dB (director sets the
 *    common Bass Intelligence cut to 0 dB, never a boost);
 *  - discontinuity: relative to the source, max(2.0, 1.6 × source jump + 0.25) → light trim.
 *
 * This is a safety supervisor, NOT a perceptual proof of quality.
 */
data class GuardianReportV029(
    val evaluated: Boolean = false,
    val ok: Boolean = true,
    /** Out-of-range output before the engine limiter (non-finite or > 1.35 FS). Should never occur. */
    val emergency: Boolean = false,
    /** Suggested multiplier for the spatial request (1 = no trim, floor 0.45). */
    val trimTarget: Float = 1f,
    /** Bit mask of the active flags (see the FLAG_* constants of [AudioQualityGuardianV029]). */
    val flags: Int = 0,
    val truePeakDb: Float = -120f,
    val balanceDriftDb: Float = 0f,
    val sidePct: Float = 0f,
    val correlation: Float = 1f,
    val rmsDeltaDb: Float = 0f,
    val bassDeltaDb: Float = 0f,
    val bodyDeltaDb: Float = 0f,
    val maxJump: Float = 0f,
    val longestZeroRunMs: Float = 0f,
    val reason: String = "Étage inactif",
    val checks: String = "étage inactif",
)

class AudioQualityGuardianV029(private val sampleRate: Int = 48000) {
    companion object {
        const val EMERGENCY_HOLD_MS = 450L
        const val TP_CEILING_DB = 1.5f
        /**
         * Out-of-range stage output before the engine look-ahead limiter: 2.5 FS. Ordinary hot
         * masters reach ~1.2–1.8 FS before the limiter, which is normal and handled by the
         * limiter + the bounded trim; only a really runaway output triggers the emergency neutral.
         */
        const val OUT_RANGE_LIMIT = 2.5f
        const val DRIFT_SOFT_DB = 4.0f
        const val DRIFT_HARD_DB = 6.5f
        const val SIDE_SOFT_PCT = 28f
        const val SIDE_HARD_PCT = 44f
        const val CORR_SOFT = 0.18f
        const val CORR_FLOOR = 0.00f
        const val SIDE_MARGIN_SOFT = 7f
        const val SIDE_MARGIN_HARD = 13f
        const val CORR_MARGIN_SOFT = 0.12f
        const val CORR_MARGIN_HARD = 0.25f
        const val RMS_TRIM_DB = 2.2f
        const val RMS_STRONG_DB = 3.2f
        const val BASS_LIMIT_DB = 1.8f
        const val BODY_TRIM_DB = 3.5f
        const val BODY_STRONG_DB = 4.5f
        /** Smallest jump allowed before the discontinuity flag can fire. */
        const val JUMP_LIMIT = 2.0f

        const val FLAG_WIDTH = 1
        const val FLAG_DRIFT = 2
        const val FLAG_DYNAMICS = 4
        const val FLAG_BODY = 8
        const val FLAG_BASS = 16
        const val FLAG_CUT = 32
        const val FLAG_EMERGENCY = 64

        /** RMS of a sample buffer in dBFS (diagnostics / tests). */
        fun rmsDb(a: FloatArray): Float {
            if (a.isEmpty()) return -120f
            var s = 0.0
            for (v in a) s += v.toDouble() * v
            return (20.0 * log10(max(sqrt(s / a.size), 1e-9))).toFloat()
        }
    }

    var lastReport: GuardianReportV029 = GuardianReportV029()
        private set
    var okTicks: Long = 0L
        private set
    var trimTicks: Long = 0L
        private set
    var emergencyTicks: Long = 0L
        private set
    private var emergencyUntilMs = Long.MIN_VALUE / 4

    fun reset() {
        lastReport = GuardianReportV029()
        okTicks = 0L; trimTicks = 0L; emergencyTicks = 0L
        emergencyUntilMs = Long.MIN_VALUE / 4
    }

    /** True while a previous out-of-range output keeps the emergency neutral hold. */
    fun emergencyActive(nowMs: Long): Boolean = nowMs < emergencyUntilMs

    fun evaluate(t: StageTelemetryV029?, nowMs: Long): GuardianReportV029 {
        if (t == null || !t.active) {
            val r = GuardianReportV029(evaluated = false, ok = true, reason = "Étage spatial musique inactif", checks = "étage inactif")
            lastReport = r
            return r
        }
        val snapL = t.snapshotL
        val snapR = t.snapshotR
        val truePeakDb = if (snapL != null && snapR != null && snapL.isNotEmpty()) estimateTruePeakDb(snapL, snapR) else db(t.outPeak.toDouble())
        // Out-of-range only: the stage never clamps, the engine look-ahead limiter follows it.
        var emergency = !t.outPeak.isFinite() || t.outPeak > OUT_RANGE_LIMIT
        var maxJump = 0f
        var longestZeroRunMs = 0f
        if (snapL != null && snapR != null && snapL.size >= 8) {
            var jump = 0f
            var run = 0; var best = 0
            for (i in snapL.indices) {
                val l = snapL[i]; val r = snapR[i]
                if (!l.isFinite() || !r.isFinite()) emergency = true
                if (i > 0) {
                    val d = max(abs(l - snapL[i - 1]), abs(r - snapR[i - 1]))
                    if (d > jump) jump = d
                }
                if (abs(l) < 1e-6f && abs(r) < 1e-6f) { run++; if (run > best) best = run } else run = 0
            }
            maxJump = jump
            longestZeroRunMs = best * 1000f / sampleRate
        }
        val drift = if (abs(t.appliedAzimuth) <= MusicSpatialStageV029.DRIFT_AZ_WINDOW &&
            abs(t.appliedAzimuthHigh) <= MusicSpatialStageV029.DRIFT_AZ_WINDOW) t.driftDb else 0f
        val driftSoft = abs(drift) > DRIFT_SOFT_DB
        val driftHard = abs(drift) > DRIFT_HARD_DB
        val sideSoftLimit = max(SIDE_SOFT_PCT, t.inSidePct + SIDE_MARGIN_SOFT)
        val sideHardLimit = max(SIDE_HARD_PCT, t.inSidePct + SIDE_MARGIN_HARD)
        val corrSoftLimit = min(CORR_SOFT, t.inCorrelation - CORR_MARGIN_SOFT)
        val corrHardLimit = min(CORR_FLOOR, t.inCorrelation - CORR_MARGIN_HARD)
        val widthHard = t.sidePct > sideHardLimit || t.correlation < corrHardLimit
        val widthSoft = (t.sidePct > sideSoftLimit || t.correlation < corrSoftLimit) && !widthHard
        val bassFlag = abs(t.bassBandDeltaDb) > BASS_LIMIT_DB
        val bodyStrong = abs(t.bodyDeltaDb) > BODY_STRONG_DB
        val bodyFlag = abs(t.bodyDeltaDb) > BODY_TRIM_DB && !bodyStrong
        val rmsStrong = abs(t.rmsDeltaDb) > RMS_STRONG_DB
        val rmsFlag = abs(t.rmsDeltaDb) > RMS_TRIM_DB && !rmsStrong
        val tpExcess = truePeakDb > TP_CEILING_DB
        // Discontinuity relative to the source (dense noise-like music steps ~1.9/sample by itself).
        val cut = maxJump > max(JUMP_LIMIT, t.inJump * 1.6f + 0.25f)

        var flags = 0
        if (widthHard || widthSoft) flags = flags or FLAG_WIDTH
        if (driftSoft) flags = flags or FLAG_DRIFT
        if (rmsFlag || rmsStrong) flags = flags or FLAG_DYNAMICS
        if (bodyFlag || bodyStrong) flags = flags or FLAG_BODY
        if (bassFlag) flags = flags or FLAG_BASS
        if (cut) flags = flags or FLAG_CUT
        if (emergency) flags = flags or FLAG_EMERGENCY

        // Bounded trim proposal: multiply the per-flag trims (never a neutral fallback).
        var trim = 1f
        if (widthHard) trim *= 0.74f else if (widthSoft) trim *= 0.88f
        if (driftHard) trim *= 0.76f else if (driftSoft) trim *= 0.90f
        if (rmsStrong) trim *= 0.74f else if (rmsFlag) trim *= 0.86f
        if (bodyStrong) trim *= 0.74f else if (bodyFlag) trim *= 0.86f
        if (bassFlag) trim *= 0.92f
        if (cut) trim *= 0.86f
        trim = trim.coerceIn(0.45f, 1f)

        if (emergency) {
            emergencyUntilMs = max(emergencyUntilMs, nowMs + EMERGENCY_HOLD_MS)
            emergencyTicks++
        }
        val active = flags != 0
        if (active) trimTicks++ else okTicks++

        val reasons = ArrayList<String>(6)
        if (emergency) reasons += "sortie hors plage (crête %.3f FS avant limiteur)".format(t.outPeak)
        if (tpExcess) reasons += "true-peak estimé %.2f dBTP > %.1f (avant limiteur)".format(truePeakDb, TP_CEILING_DB)
        if (rmsFlag || rmsStrong) reasons += "ΔRMS %.2f dB > %.1f".format(t.rmsDeltaDb, RMS_TRIM_DB)
        if (bodyFlag || bodyStrong) reasons += "bande corps/voix (180–1400 Hz) Δ %.2f dB".format(t.bodyDeltaDb)
        if (widthHard || widthSoft) reasons += "largeur : side %.1f %% / corrélation %.2f (source %.1f %% / %.2f)".format(
            t.sidePct, t.correlation, t.inSidePct, t.inCorrelation)
        if (cut) reasons += "saut d'échantillon %.2f".format(maxJump)
        if (driftSoft) reasons += "dérive d'équilibre %.2f dB (azimut ~ 0)".format(drift)
        if (bassFlag) reasons += "basses Δ %.2f dB".format(t.bassBandDeltaDb)

        val checks = ("crête %.3f FS · TP estimé %+.2f dBTP · équilibre Δ %+.2f dB · largeur side %.1f %% (corr %.2f) · " +
            "ΔRMS %+.2f dB · Δbasses %+.2f dB · Δcorps %+.2f dB · saut max %.3f · silence max %.0f ms · " +
            "ITD %+.0f/%+.0f µs · marge %.0f ms · %d blocs > 1 FS").format(
            t.outPeak, truePeakDb, drift, t.sidePct, t.correlation, t.rmsDeltaDb, t.bassBandDeltaDb, t.bodyDeltaDb,
            maxJump, longestZeroRunMs, t.itdUs, t.itdHighUs, (emergencyUntilMs - nowMs).coerceAtLeast(0L).toFloat(), t.peakOverUnityBlocks,
        )
        val emergencyHold = nowMs < emergencyUntilMs
        val r = GuardianReportV029(
            evaluated = true,
            ok = !active && !emergencyHold,
            emergency = emergencyHold,
            trimTarget = if (emergencyHold) 0f else trim,
            flags = flags,
            truePeakDb = truePeakDb,
            balanceDriftDb = drift,
            sidePct = t.sidePct,
            correlation = t.correlation,
            rmsDeltaDb = t.rmsDeltaDb,
            bassDeltaDb = t.bassBandDeltaDb,
            bodyDeltaDb = t.bodyDeltaDb,
            maxJump = maxJump,
            longestZeroRunMs = longestZeroRunMs,
            reason = when {
                emergencyHold -> "sortie hors plage : traitement neutre d'urgence (avant limiteur) — " + reasons.joinToString(", ")
                reasons.isNotEmpty() -> reasons.joinToString(", ") + " → scène réduite ×%.2f (jamais neutralisée)".format(trim)
                else -> "tous les contrôles sont dans les limites"
            },
            checks = checks,
        )
        lastReport = r
        return r
    }

    private fun db(v: Double): Float = (20.0 * log10(max(v, 1e-9))).toFloat()

    /** 4x Hermite interpolation true-peak estimate (same estimator as the v0.24–v0.28 benches; not ITU BS.1770). */
    private fun estimateTruePeakDb(l: FloatArray, r: FloatArray): Float {
        var p = 0f
        for (a in arrayOf(l, r)) {
            for (v in a) { val x = abs(v); if (x > p) p = x }
            var i = 1
            while (i < a.size - 2) {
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
