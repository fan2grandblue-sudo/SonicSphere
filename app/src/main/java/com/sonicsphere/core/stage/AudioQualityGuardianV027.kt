package com.sonicsphere.core.stage

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * v0.27 — snapshot of the audio-thread telemetry of [MusicSpatialStageV027] (control thread reads
 * it once per tick; arrays are copies and never shared with the audio thread).
 */
data class StageTelemetryV027(
    val active: Boolean = false,
    val blocks: Long = 0L,
    val guardianReductions: Long = 0L,
    val neutralBlocks: Long = 0L,
    val trimmedBlocks: Long = 0L,
    val inputClipping: Boolean = false,
    /** Parameters really applied by the stage in the last block (after smoothing and guards). */
    val appliedOrbitMix: Float = 0f,
    val appliedWideMix: Float = 0f,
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
    /** Last rendered samples (left / right), up to [MusicSpatialStageV027.SNAP_SIZE] each. */
    val snapshotL: FloatArray? = null,
    val snapshotR: FloatArray? = null,
)

/**
 * v0.27 — Audio Quality Guardian report (control thread, never on the audio thread).
 *
 * Audit of v0.26: the guardian itself was not the main cause (1.6 % veto ticks), but its balance
 * drift veto (4.5 dB) is incompatible with a DELIBERATE full-mix orbit (±8–12 dB ILD at the
 * extremes) and its absolute side limits treated naturally wide masters as defects. v0.27 keeps
 * the same protective goals with limits adapted to a whole-mix scene:
 *  - clipping / peak: sample peak (violation only above the source peak too), 4x Hermite true-peak
 *    estimate on the last rendered samples;
 *  - stereo width / mono compatibility, RELATIVE to the source: soft flag when the output side
 *    share exceeds max(22 %, input + 6 points) or correlation falls below min(0.15, input − 0.12);
 *    hard veto when side exceeds max(40 %, input + 12 points) or correlation falls below
 *    min(−0.10, input − 0.25). A soft width flag only lowers the scene mix (adaptive trim), never
 *    switches the stage to neutral;
 *  - balance drift (unintended L/R bias): measured only when both requested azimuths are near
 *    zero (DIRECTOR, CINEMATIC, and the zero crossings of DREAMSCAPE), soft from 4.0 dB, hard from
 *    6.5 dB. The intentional orbit swing is not treated as a defect;
 *  - dynamics: output/input RMS delta, ±1.8 dB (the stage RMS rider keeps it near 0 dB);
 *  - bass (< 180 Hz) energy delta, ±1.8 dB (never a boost);
 *  - body / voice band (180–1400 Hz) energy delta, ±2.8 dB (intelligibility band stays present);
 *  - gain transitions / cuts: maximum sample-to-sample jump (< 1.8), zero-run check, NaN check.
 *
 * Hard violations set [GuardianReportV027.veto] (short neutral hold); soft violations flag only
 * the responsible component (the director lowers its own request). This is a safety supervisor,
 * NOT a perceptual proof of quality.
 */
data class GuardianReportV027(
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

class AudioQualityGuardianV027(private val sampleRate: Int = 48000) {
    companion object {
        const val VETO_HOLD_MS = 650L
        const val TP_CEILING_DB = 1.5f
        const val PEAK_CEILING = 0.999f
        const val DRIFT_SOFT_DB = 4.0f
        const val DRIFT_HARD_DB = 6.5f
        /** Absolute soft/hard side-share limits (side energy / total energy, 0..50 %). */
        const val SIDE_SOFT_PCT = 22f
        const val SIDE_HARD_PCT = 40f
        const val CORR_SOFT = 0.15f
        const val CORR_FLOOR = -0.10f
        /** The limits move with the source: the stage may add at most these margins over the input's own values. */
        const val SIDE_MARGIN_SOFT = 6f
        const val SIDE_MARGIN_HARD = 12f
        const val CORR_MARGIN_SOFT = 0.12f
        const val CORR_MARGIN_HARD = 0.25f
        const val RMS_LIMIT_DB = 1.8f
        const val BASS_LIMIT_DB = 1.8f
        const val BODY_LIMIT_DB = 2.8f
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

    var lastReport: GuardianReportV027 = GuardianReportV027()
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
        lastReport = GuardianReportV027()
        okTicks = 0L; softTicks = 0L; vetoTicks = 0L
        vetoUntilMs = Long.MIN_VALUE / 4; softStreak = 0
    }

    /** True while a previous hard violation keeps the stage neutral. */
    fun vetoActive(nowMs: Long): Boolean = nowMs < vetoUntilMs

    fun evaluate(t: StageTelemetryV027?, nowMs: Long): GuardianReportV027 {
        if (t == null || !t.active) {
            val r = GuardianReportV027(evaluated = false, ok = true, reason = "Étage spatial musique inactif", checks = "étage inactif")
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
        val drift = if (abs(t.appliedAzimuth) <= MusicSpatialStageV027.DRIFT_AZ_WINDOW &&
            abs(t.appliedAzimuthHigh) <= MusicSpatialStageV027.DRIFT_AZ_WINDOW) t.driftDb else 0f
        val driftSoft = abs(drift) > DRIFT_SOFT_DB
        val driftHard = abs(drift) > DRIFT_HARD_DB
        val hasRef = t.inSidePct > 0f || t.inCorrelation < 0.999f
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
        val cut = maxJump > JUMP_LIMIT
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
            if (widthOnlySoft && hasRef) {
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
        val r = GuardianReportV027(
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
