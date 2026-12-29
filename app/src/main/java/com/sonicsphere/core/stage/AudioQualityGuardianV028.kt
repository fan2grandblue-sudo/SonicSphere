package com.sonicsphere.core.stage

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * v0.28 — snapshot of the audio-thread telemetry of [MusicSpatialStageV028] (control thread reads
 * it once per tick; arrays are copies and never shared with the audio thread).
 */
data class StageTelemetryV028(
    val active: Boolean = false,
    val blocks: Long = 0L,
    val guardianReductions: Long = 0L,
    val neutralBlocks: Long = 0L,
    val trimmedBlocks: Long = 0L,
    val inputClipping: Boolean = false,
    /** Parameters really applied by the stage in the last block (after smoothing and guards). */
    val appliedOrbitMix: Float = 0f,
    val appliedWideMix: Float = 0f,
    /** v0.28: side (L-R)/2 gain of the bass-free scene really applied, in dB. */
    val appliedSideBoostDb: Float = 0f,
    val appliedDryGain: Float = 1f,
    val appliedAzimuth: Float = 0f,
    val appliedAzimuthHigh: Float = 0f,
    val appliedDistance: Float = 0f,
    val appliedElevation: Float = 0f,
    val appliedWidth: Float = 0f,
    val appliedAir: Float = 0f,
    val appliedReflections: Float = 0f,
    val appliedReverbDb: Float = -60f,
    val appliedBassDb: Float = 0f,
    val inPeak: Float = 0f,
    val outPeak: Float = 0f,
    val inRms: Float = 0f,
    val outRms: Float = 0f,
    val sidePct: Float = 0f,
    val balanceDb: Float = 0f,
    val correlation: Float = 1f,
    /** Side share / correlation of the INPUT (music before the stage), same ~0.35 s averaging. */
    val inSidePct: Float = 0f,
    val inCorrelation: Float = 1f,
    val rmsDeltaDb: Float = 0f,
    val bassBandDeltaDb: Float = 0f,
    /** Body / voice band (180–1400 Hz) energy delta: intelligibility band kept close to the input. */
    val bodyDeltaDb: Float = 0f,
    /** Balance drift (output minus input, 1.5 s), accumulated only when the requested azimuths are near zero. */
    val driftDb: Float = 0f,
    val peakTrim: Float = 1f,
    val rmsGain: Float = 1f,
    /** Inter-aural time difference applied to the main orbit layer (signed microseconds, + = source right). */
    val itdUs: Float = 0f,
    /** Inter-aural time difference applied to the high-band orbit layer (signed microseconds). */
    val itdHighUs: Float = 0f,
    /** Largest sample-to-sample step of the input in the last block (source reference for the jump check). */
    val inJump: Float = 0f,
    /** Last rendered samples (left / right), up to [MusicSpatialStageV028.SNAP_SIZE] each. */
    val snapshotL: FloatArray? = null,
    val snapshotR: FloatArray? = null,
)

/**
 * v0.28 — Audio Quality Guardian report (control thread, never on the audio thread).
 *
 * Audit of v0.27 (docs/AUDIT_V028.md, docs/DSP_DIAGNOSTICS_V028.md): the guardian vetoed only
 * 1.0 % of the ticks in the bench, but its limits and the stage trims it triggered were calibrated
 * on the wrong quantities: the v0.27 RMS rider compared inSceneRms/restRms (bands assumed
 * uncorrelated, -1 to -2 dB loss near the crossover), the peak trim snapped to its floor 0.40
 * (62-110 trimmed ticks of 221 in the bench) and the relative deltas were measured on noise
 * floors and phrase tails (voice_solo vetoed at every phrase end, Δbody +8 dB on a -26 dBFS tail).
 * v0.28 keeps the same protective goals with realistic limits:
 *  - clipping / peak: sample peak (violation only above the source peak too), 4x Hermite true-peak
 *    estimate on the last rendered samples;
 *  - stereo width / mono compatibility, RELATIVE to the source: soft flag when the output side
 *    share exceeds max(28 %, input + 7 points) or correlation falls below min(0.18, input − 0.12);
 *    hard veto when side exceeds max(44 %, input + 13 points) or correlation falls below
 *    min(0.00, input − 0.25). A soft width flag only lowers the scene mix and the side boost
 *    (adaptive trim), never switches the stage to neutral (the v0.27 "soft needs a known source"
 *    condition is removed);
 *  - balance drift (unintended L/R bias): measured only when both requested azimuths are near
 *    zero, soft from 4.0 dB, hard from 6.5 dB. The intentional orbit swing is not a defect;
 *  - dynamics: programme-level output/input RMS delta, ±2.2 dB (the stage RMS rider solves the
 *    exact output-RMS equation and keeps it near 0 dB);
 *  - bass (20-100 Hz, LP2 100 Hz) energy delta, ±1.8 dB, soft flag 3 ticks in a row → 450 ms hold
 *    (never a boost; the low path is outside the spatial mix);
 *  - body / voice band (180-1400 Hz) energy delta, ±3.5 dB (intelligibility band stays present);
 *  - gain transitions / cuts: maximum sample-to-sample jump (< 1.8), zero-run check, NaN check.
 *  - hard veto hold: 450 ms, then the stage restarts clean (gains reset, weights ramp from 0).
 *
 * Hard violations set [GuardianReportV028.veto] (short neutral hold); soft violations flag only
 * the responsible component (the director lowers its own request). This is a safety supervisor,
 * NOT a perceptual proof of quality.
 */
data class GuardianReportV028(
    val evaluated: Boolean = false,
    val ok: Boolean = true,
    val veto: Boolean = false,
    val vetoHoldMs: Long = 0L,
    val vetoScene: Boolean = false,
    val vetoSide: Boolean = false,
    val vetoBass: Boolean = false,
    val truePeakDb: Float = -120f,
    val clipping: Boolean = false,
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

class AudioQualityGuardianV028(private val sampleRate: Int = 48000) {
    companion object {
        const val VETO_HOLD_MS = 450L
        const val TP_CEILING_DB = 1.5f
        const val PEAK_CEILING = 0.999f
        const val DRIFT_SOFT_DB = 4.0f
        const val DRIFT_HARD_DB = 6.5f
        /** Absolute soft/hard side-share limits (side energy / total energy, 0..50 %). */
        const val SIDE_SOFT_PCT = 28f
        const val SIDE_HARD_PCT = 44f
        const val CORR_SOFT = 0.18f
        const val CORR_FLOOR = 0.00f
        /** The limits move with the source: the stage may add at most these margins over the input's own values. */
        const val SIDE_MARGIN_SOFT = 7f
        const val SIDE_MARGIN_HARD = 13f
        const val CORR_MARGIN_SOFT = 0.12f
        const val CORR_MARGIN_HARD = 0.25f
        const val RMS_LIMIT_DB = 2.2f
        const val BASS_LIMIT_DB = 1.8f
        const val BODY_LIMIT_DB = 3.5f
        /** Smallest jump allowed before the discontinuity check can fire (a +25 dBFS step). */
        const val JUMP_LIMIT = 1.8f

        /** RMS of a sample buffer in dBFS (diagnostics / tests). */
        fun rmsDb(a: FloatArray): Float {
            if (a.isEmpty()) return -120f
            var s = 0.0
            for (v in a) s += v.toDouble() * v
            return (20.0 * log10(max(sqrt(s / a.size), 1e-9))).toFloat()
        }
    }

    var lastReport: GuardianReportV028 = GuardianReportV028()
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
        lastReport = GuardianReportV028()
        okTicks = 0L; softTicks = 0L; vetoTicks = 0L
        vetoUntilMs = Long.MIN_VALUE / 4; softStreak = 0
    }

    /** True while a previous hard violation keeps the stage neutral. */
    fun vetoActive(nowMs: Long): Boolean = nowMs < vetoUntilMs

    fun evaluate(t: StageTelemetryV028?, nowMs: Long): GuardianReportV028 {
        if (t == null || !t.active) {
            val r = GuardianReportV028(evaluated = false, ok = true, reason = "Étage spatial musique inactif", checks = "étage inactif")
            lastReport = r
            return r
        }
        val snapL = t.snapshotL
        val snapR = t.snapshotR
        val truePeakDb = if (snapL != null && snapR != null && snapL.isNotEmpty()) estimateTruePeakDb(snapL, snapR) else db(t.outPeak.toDouble())
        // Clipping is attributed to the stage only when the output exceeds BOTH the ceiling and the
        // source's own peak: a 0 dBFS master left untouched by the bass is not a stage defect.
        var clipping = !t.outPeak.isFinite() || (t.outPeak > PEAK_CEILING && t.outPeak > t.inPeak + 2e-3f)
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
        // Unintended balance drift. The telemetry only accumulates it while the requested azimuths
        // are near zero, so an intentional orbit is never flagged.
        val drift = if (abs(t.appliedAzimuth) <= MusicSpatialStageV028.DRIFT_AZ_WINDOW &&
            abs(t.appliedAzimuthHigh) <= MusicSpatialStageV028.DRIFT_AZ_WINDOW) t.driftDb else 0f
        val driftSoft = abs(drift) > DRIFT_SOFT_DB
        val driftHard = abs(drift) > DRIFT_HARD_DB
        val sideSoftLimit = max(SIDE_SOFT_PCT, t.inSidePct + SIDE_MARGIN_SOFT)
        val sideHardLimit = max(SIDE_HARD_PCT, t.inSidePct + SIDE_MARGIN_HARD)
        val corrSoftLimit = min(CORR_SOFT, t.inCorrelation - CORR_MARGIN_SOFT)
        val corrHardLimit = min(CORR_FLOOR, t.inCorrelation - CORR_MARGIN_HARD)
        val vetoSideHard = t.sidePct > sideHardLimit || t.correlation < corrHardLimit
        val vetoSideSoft = (t.sidePct > sideSoftLimit || t.correlation < corrSoftLimit) && !vetoSideHard
        val vetoBass = abs(t.bassBandDeltaDb) > BASS_LIMIT_DB
        val bodyExcess = abs(t.bodyDeltaDb) > BODY_LIMIT_DB
        val rmsExcess = abs(t.rmsDeltaDb) > RMS_LIMIT_DB
        val tpExcess = truePeakDb > TP_CEILING_DB
        // Discontinuity check relative to the source: dense noise-like music already steps up to ~1.9
        // per sample (measured on orchestra_crescendo / dynamic_transitions: false vetoes at 1.81-1.97
        // with the fixed 1.8 limit of v0.27), and the spatial layer legitimately re-amplifies that
        // step by up to ~1.5x (RMS rider + pan/side stage). The stage is flagged only when it adds a
        // step beyond 1.5 x source + 0.20 (at least 1.8).
        val cut = maxJump > max(JUMP_LIMIT, t.inJump * 1.5f + 0.20f)
        val hard = clipping || tpExcess || bodyExcess || rmsExcess || vetoSideHard || driftHard || cut
        val soft = driftSoft || vetoSideSoft || vetoBass

        if (hard) {
            vetoUntilMs = max(vetoUntilMs, nowMs + VETO_HOLD_MS)
            vetoTicks++
            softStreak = 0
        } else if (soft) {
            softTicks++
            // A width soft flag with a known source is handled by the director's slow adaptive trim
            // (350 ms steps): it must never switch the stage to neutral (that would pump). Other soft
            // flags — or a width flag without input reference — ask for a short neutral fallback
            // after 3 ticks in a row (~150 ms).
            val widthOnlySoft = vetoSideSoft && !driftSoft && !vetoBass
            if (widthOnlySoft) {
                softStreak = 0
            } else {
                softStreak++
                if (softStreak >= 3) vetoUntilMs = max(vetoUntilMs, nowMs + 450L)
            }
        } else {
            okTicks++
            softStreak = 0
        }
        val veto = nowMs < vetoUntilMs
        val reasons = ArrayList<String>(5)
        if (clipping) reasons += "crête de sortie %.3f FS au-dessus de la source".format(t.outPeak)
        if (tpExcess) reasons += "true-peak estimé %.2f dBTP > %.1f".format(truePeakDb, TP_CEILING_DB)
        if (rmsExcess) reasons += "ΔRMS %.2f dB > %.1f".format(t.rmsDeltaDb, RMS_LIMIT_DB)
        if (bodyExcess) reasons += "bande corps/voix (180–1400 Hz) Δ %.2f dB".format(t.bodyDeltaDb)
        if (vetoSideHard) reasons += "largeur : side %.1f %% / corrélation %.2f".format(t.sidePct, t.correlation)
        if (cut) reasons += "saut d'échantillon %.2f".format(maxJump)
        if (driftHard) reasons += "dérive d'équilibre %.2f dB (azimut ~ 0)".format(drift)
        if (vetoSideSoft) reasons += "largeur élevée : side %.1f %% / corrélation %.2f (source %.1f %% / %.2f ; réduction adaptative)".format(
            t.sidePct, t.correlation, t.inSidePct, t.inCorrelation)
        if (driftSoft && !driftHard) reasons += "dérive d'équilibre %.2f dB (azimut ~ 0)".format(drift)
        if (vetoBass) reasons += "basses Δ %.2f dB".format(t.bassBandDeltaDb)

        val checks = ("crête %.3f FS · TP estimé %+.2f dBTP · équilibre Δ %+.2f dB · largeur side %.1f %% (corr %.2f) · " +
            "ΔRMS %+.2f dB · Δbasses %+.2f dB · Δcorps %+.2f dB · saut max %.3f · silence max %.0f ms · " +
            "ITD %+.0f/%+.0f µs · garde : %d réductions").format(
            t.outPeak, truePeakDb, drift, t.sidePct, t.correlation, t.rmsDeltaDb, t.bassBandDeltaDb, t.bodyDeltaDb,
            maxJump, longestZeroRunMs, t.itdUs, t.itdHighUs, t.guardianReductions,
        )
        val r = GuardianReportV028(
            evaluated = true,
            ok = !hard && !soft && !veto,
            veto = veto,
            vetoHoldMs = (vetoUntilMs - nowMs).coerceAtLeast(0L),
            vetoScene = driftSoft || vetoSideSoft,
            vetoSide = vetoSideHard || vetoSideSoft,
            vetoBass = vetoBass,
            truePeakDb = truePeakDb,
            clipping = clipping,
            balanceDriftDb = drift,
            sidePct = t.sidePct,
            correlation = t.correlation,
            rmsDeltaDb = t.rmsDeltaDb,
            bassDeltaDb = t.bassBandDeltaDb,
            bodyDeltaDb = t.bodyDeltaDb,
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

    /** 4x Hermite interpolation true-peak estimate (same estimator as the v0.24–v0.26 benches; not ITU BS.1770). */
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
