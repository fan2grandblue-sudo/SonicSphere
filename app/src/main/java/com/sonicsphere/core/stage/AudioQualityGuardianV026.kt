package com.sonicsphere.core.stage

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * v0.26 — snapshot of the audio-thread telemetry of [MusicSpatialStageV026] (control thread reads
 * it once per tick; arrays are copies and never shared with the audio thread).
 */
data class StageTelemetryV026(
    val active: Boolean = false,
    val blocks: Long = 0L,
    val guardianReductions: Long = 0L,
    val neutralBlocks: Long = 0L,
    val trimmedBlocks: Long = 0L,
    val inputClipping: Boolean = false,
    /** Parameters really applied by the stage in the last block (after smoothing and guards). */
    val appliedWidth: Float = 0f,
    val appliedDepth: Float = 0f,
    val appliedAzimuth: Float = 0f,
    val appliedSpread: Float = 0f,
    val appliedBassDb: Float = 0f,
    val appliedReverbDb: Float = -60f,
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
    /** Centre (mid above 180 Hz) energy delta: must stay close to the RMS rider (the centre is intact). */
    val centreDeltaDb: Float = 0f,
    val driftDb: Float = 0f,
    val peakTrim: Float = 1f,
    val rmsGain: Float = 1f,
    /** L/R balance of the positioned field added by the stage (dB, positive = field to the left). */
    val fieldBalanceDb: Float = 0f,
    /** Field / dry centre energy ratio (dB): how much scene surrounds the centre. */
    val fieldToDryDb: Float = -120f,
    /** Early reflections / dry centre ratio (dB). */
    val reflToDryDb: Float = -120f,
    /** Reverb return / dry centre ratio (dB). */
    val reverbToDryDb: Float = -120f,
    /** Inter-aural time difference applied to the field in the last block (signed microseconds). */
    val itdUs: Float = 0f,
    /** Last rendered samples (left / right), up to [MusicSpatialStageV026.SNAP_SIZE] each. */
    val snapshotL: FloatArray? = null,
    val snapshotR: FloatArray? = null,
)

/**
 * v0.26 — Audio Quality Guardian report (control thread, never on the audio thread).
 *
 * Checks on the rendered music (input = music before the stage, output = after the stage, both
 * BEFORE the final safety limiter):
 *  - clipping / peak: sample peak, 4x Hermite true-peak estimate on the last rendered samples;
 *  - stereo balance drift (output balance minus input balance, smoothed 1.5 s): the width path
 *    is balance-neutral by construction (orthogonal side projection in the stage); a deliberate
 *    DREAMSCAPE orbit of the field gives at most ~+-4.5 dB; the control limit is 4.5 dB;
 *  - stereo width / mono compatibility: side share of the energy (sidePct = side energy / total
 *    energy, range 0..50 %) and correlation, both averaged over ~0.35 s (a single 5 ms block is
 *    meaningless) and compared with the INPUT's own values: soft flag when the output exceeds
 *    20 % side (or correlation < 0.20) by more than 6 points (0.12) over the source -> the
 *    director lowers its own width request with a slow adaptive trim (never a neutral fallback);
 *    hard veto when side exceeds 26 % (+10 points over the source) or correlation falls below 0
 *    (-0.22 under the source). A naturally wide / decorrelated master is therefore not treated
 *    as a defect of the stage; a narrow master is still capped near the absolute limits;
 *  - dynamics: output/input RMS delta (the stage RMS rider keeps it near 0 dB), +-1.8 dB;
 *  - bass: low band (< 180 Hz) energy delta, +-1.8 dB (no bass added by the scene: the room is
 *    never fed by the bass band);
 *  - centre (mid above 180 Hz: voice, lead) energy delta: +-2.5 dB (the centre must stay intact);
 *  - gain transitions / cuts: maximum sample-to-sample jump, zero-run check, NaN check.
 *
 * Hard violations set [GuardianReportV026.veto] (the director asks the stage for a neutral
 * treatment during a short hold); soft violations flag only the responsible component. This is a
 * safety supervisor, NOT a perceptual proof of quality.
 */
data class GuardianReportV026(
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
    val centreDeltaDb: Float = 0f,
    val maxJump: Float = 0f,
    val longestZeroRunMs: Float = 0f,
    val reason: String = "Étage inactif",
    val checks: String = "étage inactif",
)

class AudioQualityGuardianV026(private val sampleRate: Int = 48000) {
    companion object {
        const val VETO_HOLD_MS = 900L
        const val TP_CEILING_DB = 1.5f
        const val PEAK_CEILING = 0.999f
        const val DRIFT_LIMIT_DB = 4.5f
        /** Soft side-share limit (side energy / total energy, 0..50 %): correlation ~0.20. */
        const val SIDE_SOFT_PCT = 20f
        /** Hard mono-compatibility limit: side ~ mid (correlation <= 0), stage forced neutral. */
        const val SIDE_HARD_PCT = 26f
        const val CORR_SOFT = 0.20f
        const val CORR_FLOOR = 0.0f
        /** The limits move with the source: the stage may add at most these margins over the input's own side share / correlation. */
        const val SIDE_MARGIN_SOFT = 6f
        const val SIDE_MARGIN_HARD = 10f
        const val CORR_MARGIN_SOFT = 0.12f
        const val CORR_MARGIN_HARD = 0.22f
        const val RMS_LIMIT_DB = 1.8f
        const val BASS_LIMIT_DB = 1.8f
        const val CENTRE_LIMIT_DB = 2.5f
        /** Smallest jump allowed before the discontinuity check can fire (a +26 dBFS step). */
        const val JUMP_LIMIT = 1.8f

        /** RMS of a sample buffer in dBFS (diagnostics / tests). */
        fun rmsDb(a: FloatArray): Float {
            if (a.isEmpty()) return -120f
            var s = 0.0
            for (v in a) s += v.toDouble() * v
            return (20.0 * log10(max(sqrt(s / a.size), 1e-9))).toFloat()
        }
    }

    var lastReport: GuardianReportV026 = GuardianReportV026()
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
        lastReport = GuardianReportV026()
        okTicks = 0L; softTicks = 0L; vetoTicks = 0L
        vetoUntilMs = Long.MIN_VALUE / 4; softStreak = 0
    }

    /** True while a previous hard violation keeps the stage neutral. */
    fun vetoActive(nowMs: Long): Boolean = nowMs < vetoUntilMs

    fun evaluate(t: StageTelemetryV026?, nowMs: Long): GuardianReportV026 {
        if (t == null || !t.active) {
            val r = GuardianReportV026(evaluated = false, ok = true, reason = "Étage spatial musique inactif", checks = "étage inactif")
            lastReport = r
            return r
        }
        val snapL = t.snapshotL
        val snapR = t.snapshotR
        val truePeakDb = if (snapL != null && snapR != null && snapL.isNotEmpty()) estimateTruePeakDb(snapL, snapR) else db(t.outPeak.toDouble())
        var clipping = t.outPeak > PEAK_CEILING || !t.outPeak.isFinite()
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
        // Relative to the source: a naturally wide / decorrelated master (e.g. solo piano, side 24 %,
        // correlation 0.04) must not be permanently flagged for what it already is. The stage is
        // flagged only when it pushes the output beyond the absolute limit OR beyond the input's own
        // value by a margin. With no input reference (inSidePct 0, inCorrelation 1) this is the
        // plain absolute limit.
        val hasRef = t.inSidePct > 0f || t.inCorrelation < 0.999f
        val sideSoftLimit = max(SIDE_SOFT_PCT, t.inSidePct + SIDE_MARGIN_SOFT)
        val sideHardLimit = max(SIDE_HARD_PCT, t.inSidePct + SIDE_MARGIN_HARD)
        val corrSoftLimit = min(CORR_SOFT, t.inCorrelation - CORR_MARGIN_SOFT)
        val corrHardLimit = min(CORR_FLOOR, t.inCorrelation - CORR_MARGIN_HARD)
        val vetoWidthHard = t.sidePct > sideHardLimit || t.correlation < corrHardLimit
        val vetoWidthSoft = (t.sidePct > sideSoftLimit || t.correlation < corrSoftLimit) && !vetoWidthHard
        val vetoBass = abs(t.bassBandDeltaDb) > BASS_LIMIT_DB
        val centreExcess = abs(t.centreDeltaDb) > CENTRE_LIMIT_DB
        val rmsExcess = abs(t.rmsDeltaDb) > RMS_LIMIT_DB
        val tpExcess = truePeakDb > TP_CEILING_DB
        val cut = maxJump > JUMP_LIMIT
        val hard = clipping || tpExcess || centreExcess || rmsExcess || vetoWidthHard || cut
        val soft = vetoFocus || vetoWidthSoft || vetoBass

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
            val widthOnlySoft = vetoWidthSoft && !vetoFocus && !vetoBass
            if (widthOnlySoft && hasRef) {
                softStreak = 0
            } else {
                softStreak++
                if (softStreak >= 3) vetoUntilMs = max(vetoUntilMs, nowMs + 500L)
            }
        } else {
            okTicks++
            softStreak = 0
        }
        val veto = nowMs < vetoUntilMs
        val reasons = ArrayList<String>(4)
        if (clipping) reasons += "crête de sortie >= 0,999 FS"
        if (tpExcess) reasons += "true-peak estimé %.2f dBTP > %.1f".format(truePeakDb, TP_CEILING_DB)
        if (rmsExcess) reasons += "ΔRMS %.2f dB > %.1f".format(t.rmsDeltaDb, RMS_LIMIT_DB)
        if (centreExcess) reasons += "centre (voix/aigus médians) Δ %.2f dB".format(t.centreDeltaDb)
        if (vetoWidthHard) reasons += "largeur : side %.1f %% / corrélation %.2f".format(t.sidePct, t.correlation)
        if (cut) reasons += "saut d'échantillon %.2f".format(maxJump)
        if (vetoFocus) reasons += "dérive d'équilibre %.2f dB".format(drift)
        if (vetoWidthSoft) reasons += "largeur élevée : side %.1f %% / corrélation %.2f (source %.1f %% / %.2f ; réduction adaptative)".format(t.sidePct, t.correlation, t.inSidePct, t.inCorrelation)
        if (vetoBass) reasons += "basses Δ %.2f dB".format(t.bassBandDeltaDb)

        val checks = ("crête %.3f FS · TP estimé %+.2f dBTP · équilibre Δ %+.2f dB · largeur side %.1f %% (corr %.2f) · " +
            "ΔRMS %+.2f dB · Δbasses %+.2f dB · Δcentre %+.2f dB · saut max %.3f · silence max %.0f ms · " +
            "champ/centre %.1f dB · réflexions/centre %.1f dB · réverb/centre %.1f dB · ITD %+.0f µs · garde : %d réductions").format(
            t.outPeak, truePeakDb, drift, t.sidePct, t.correlation, t.rmsDeltaDb, t.bassBandDeltaDb, t.centreDeltaDb,
            maxJump, longestZeroRunMs, t.fieldToDryDb, t.reflToDryDb, t.reverbToDryDb, t.itdUs, t.guardianReductions,
        )
        val r = GuardianReportV026(
            evaluated = true,
            ok = !hard && !soft && !veto,
            veto = veto,
            vetoHoldMs = (vetoUntilMs - nowMs).coerceAtLeast(0L),
            vetoFocus = vetoFocus,
            vetoWidth = vetoWidthHard || vetoWidthSoft,
            vetoBass = vetoBass,
            truePeakDb = truePeakDb,
            clipping = clipping,
            balanceDriftDb = drift,
            sidePct = t.sidePct,
            correlation = t.correlation,
            rmsDeltaDb = t.rmsDeltaDb,
            bassDeltaDb = t.bassBandDeltaDb,
            centreDeltaDb = t.centreDeltaDb,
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

    /** 4x Hermite interpolation true-peak estimate (same estimator as the v0.24/v0.25 benches; not ITU BS.1770). */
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
