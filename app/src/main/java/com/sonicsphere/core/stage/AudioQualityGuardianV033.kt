package com.sonicsphere.core.stage

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * v0.33 — audio-thread telemetry of [MusicSpatialStageV033] (control thread reads copies once
 * per tick). Extends [StageTelemetryV031] with the voice-first / guard coordination data:
 * voice confidence, mid-layer wet scale, applied dry gain (fixed sqrt(1 − wetEff)), actual layer
 * power, pre-limiter component peaks, rest-bus protector telemetry and the 300–3400 Hz raw
 * voice-band delta.
 */
data class StageTelemetryV033(
    val active: Boolean = false,
    val blocks: Long = 0L,
    val peakOverUnityBlocks: Long = 0L,
    val neutralBlocks: Long = 0L,
    val inputClipping: Boolean = false,
    val appliedOrbitMix: Float = 0f,
    val appliedWideMix: Float = 0f,
    val appliedAirMix: Float = 0f,
    val appliedSideBoostDb: Float = 0f,
    val appliedDryGain: Float = 1f,
    val appliedAzimuth: Float = 0f,
    val appliedAzimuthHigh: Float = 0f,
    val appliedAzimuthAir: Float = 0f,
    val appliedDistance: Float = 0f,
    val appliedElevation: Float = 0f,
    val appliedWidth: Float = 0f,
    val appliedAir: Float = 0f,
    val appliedReflections: Float = 0f,
    val appliedReverbDb: Float = -60f,
    val appliedRevWetDb: Float = -120f,
    val revTailHeld: Boolean = false,
    val reverbActive: Boolean = false,
    val appliedBassDb: Float = 0f,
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
    /** Whole-render voice band 300–3400 Hz gain (smoothed), same definition as the A/B bench. */
    val voiceBandRawDeltaDb: Float = 0f,
    val driftDb: Float = 0f,
    val rmsGain: Float = 1f,
    val itdUs: Float = 0f,
    val itdHighUs: Float = 0f,
    val itdAirUs: Float = 0f,
    val inJump: Float = 0f,
    // ---- v0.31 voice-first / saturation guard telemetry
    val wetGuardGainDb: Float = 0f,
    val wetGuardActiveBlocks: Long = 0L,
    val wetGuardMaxReductionDb: Float = 0f,
    val coreGuardGainDb: Float = 1f,
    val bassGuardGainDb: Float = 1f,
    val bassGuardActiveBlocks: Long = 0L,
    val bassGuardMaxReductionDb: Float = 0f,
    val preLimiterPeak: Float = 0f,
    val estimatedPeak: Float = 0f,
    // ---- v0.33 voice-first recovery / coordination
    val voiceConfidence: Float = 0f,
    val midWetScale: Float = 1f,
    val appliedWetPower: Float = 0f,
    /** Trim applied to the voice-carrier wet part (mid orbit) by the headroom guard. */
    val appliedVoiceWetTrim: Float = 1f,
    /** Trim applied to the high-orbit wet layer by the headroom guard. */
    val appliedHighWetTrim: Float = 1f,
    /** Trim applied to the texture wet layers (wide + air + reverb) by the headroom guard. */
    val appliedTextureWetTrim: Float = 1f,
    val preLimiterLowPeak: Float = 0f,
    val preLimiterRestPeak: Float = 0f,
    /** Diagnostic: peak of the dry + orbit wet part of the rest (post makeup/rider, pre limiter). */
    val preLimiterOrbitPeak: Float = 0f,
    /** Diagnostic: peak of the texture wet (wide + air + reverb) part of the rest. */
    val preLimiterTexturePeak: Float = 0f,
    /** Stage rest-bus peak protector: cumulative mean gain reduction (dB, negative). */
    val restLimiterMeanDb: Float = 0f,
    /** Stage rest-bus peak protector: cumulative share of blocks where it engaged (%). */
    val restLimiterActivePct: Float = 0f,
    /** Stage rest-bus peak protector: worst gain reduction seen (dB, negative). */
    val restLimiterMaxReductionDb: Float = 0f,
    val lowBlockPeak: Float = 0f,
    val lowSlowRms: Float = 0f,
    // ---- v0.33 adaptive stereo balance + look-ahead rest limiter
    /** Slow wet-layer balance estimate (dB, positive = wet left-heavy). */
    val wetBalanceDb: Float = 0f,
    /** Instantaneous wet balance of the last block (dB, positive = left-heavy). */
    val wetBalanceInstDb: Float = 0f,
    /** Power-neutral counter-weight applied to the wet layers (dB: >0 raises L, lowers R). */
    val balanceCorrectionDb: Float = 0f,
    /** Share of blocks where the balance estimator was updated (pan quiet, %). */
    val balanceQuietPct: Float = 0f,
    /** Share of blocks where a non-zero counter-weight was applied (%). */
    val balanceActivePct: Float = 0f,
    /** Slow rendered L/R balance error vs input (dB, positive = rendered left-heavier). */
    val engineBiasDb: Float = 0f,
    /** Per-unit slow L/R bias of the wet layers (dB, positive = left-heavy). */
    val layerVoiceBiasDb: Float = 0f,
    val layerHighBiasDb: Float = 0f,
    val layerTextureBiasDb: Float = 0f,
    /** Look-ahead rest limiter: share of blocks skipped by the crest gate (%). */
    val restLimiterGatedPct: Float = 0f,
    val snapshotL: FloatArray? = null,
    val snapshotR: FloatArray? = null,
)

/**
 * v0.33 — Audio Quality Guardian report. Technical safety only; musical width/body/bass
 * variations are diagnostic and never trim the spatial scene. Adds the voice-first fields and
 * the coordinated owner assigned by [ProtectionCoordinatorV033].
 */
data class GuardianReportV033(
    val evaluated: Boolean = false,
    val ok: Boolean = true,
    /** Out-of-range output before the engine limiter (non-finite or > 2.5 FS). */
    val emergency: Boolean = false,
    /** Suggested multiplier for the spatial request (1 = no trim, floor 0.70). */
    val trimTarget: Float = 1f,
    /** Technical flags only (FLAG_DRIFT, FLAG_DYNAMICS, FLAG_CUT, FLAG_EMERGENCY). */
    val flags: Int = 0,
    /** Diagnostic musical flags (width, body, bass): logged, never applied as a trim. */
    val diagFlags: Int = 0,
    val truePeakDb: Float = -120f,
    val balanceDriftDb: Float = 0f,
    val sidePct: Float = 0f,
    val correlation: Float = 1f,
    val rmsDeltaDb: Float = 0f,
    val bassDeltaDb: Float = 0f,
    val bodyDeltaDb: Float = 0f,
    val maxJump: Float = 0f,
    val longestZeroRunMs: Float = 0f,
    // ---- v0.31 / v0.33
    val wetDuckDb: Float = 0f,
    val bassGuardDb: Float = 0f,
    val estimatedPeak: Float = 0f,
    val saturationStatus: String = "OK",
    val voiceConfidence: Float = 0f,
    val midWetScale: Float = 1f,
    val preLimiterLowPeak: Float = 0f,
    val preLimiterRestPeak: Float = 0f,
    val voiceBandRawDeltaDb: Float = 0f,
    val reason: String = "Étage inactif",
    val checks: String = "étage inactif",
)

/**
 * v0.33 — guardian/security supervisor (control thread, never the audio thread).
 *
 * Responsibilities (coordinated with [VoiceFirstProtectionV033] and [SaturationGuardV033] by
 * [ProtectionCoordinatorV033]):
 *  - technical faults only: non-finite / > 2.5 FS before the limiter → emergency neutral;
 *    output discontinuity, persistent L/R drift and programme RMS drift → bounded trim (floor
 *    0.70);
 *  - musical width, body (180–1400 Hz), voice band (300–3400 Hz) and bass variations are
 *    measured and reported as diagnostics only — they never trim the scene;
 *  - the saturation and wet/bass guards own the stage-level corrections; the guardian never
 *    duplicates them and never issues a second simultaneous correction.
 */
class AudioQualityGuardianV033(private val sampleRate: Int = 48000) {
    companion object {
        const val FLAG_NONE = 0
        const val FLAG_WIDTH = 1
        const val FLAG_DRIFT = 2
        const val FLAG_DYNAMICS = 4
        const val FLAG_BODY = 8
        const val FLAG_BASS = 16
        const val FLAG_CUT = 32
        const val FLAG_EMERGENCY = 64

        const val EMERGENCY_HOLD_MS = 450L
        const val OUT_RANGE_LIMIT = 2.5f
        const val TRIM_FLOOR = 0.70f
        const val DRIFT_MILD_DB = 2.0f
        const val DRIFT_STRONG_DB = 3.5f
        const val RMS_MILD_DB = 3.2f
        const val RMS_STRONG_DB = 5.0f
        const val CUT_ABS = 2.4f
        const val CUT_SOURCE_FACTOR = 1.8f
        const val CUT_SOURCE_MARGIN = 0.8f
        /** Diagnostic only: values outside these ranges are reported, never trimmed. */
        const val DIAG_WIDTH_PCT = 55f
        const val DIAG_BODY_DB = 4.0f
        const val DIAG_BASS_DB = 2.0f
        const val DIAG_VOICE_RAW_DB = 3.5f

        fun rmsDb(a: FloatArray): Float {
            if (a.isEmpty()) return -120f
            var s = 0.0
            for (v in a) s += v.toDouble() * v
            return (20.0 * kotlin.math.log10(max(sqrt(s / a.size), 1e-9))).toFloat()
        }
    }

    var lastReport: GuardianReportV033 = GuardianReportV033()
        private set
    var okTicks: Long = 0L
        private set
    var trimmedTicks: Long = 0L
        private set
    var emergencyTicks: Long = 0L
        private set
    var diagnosticTicks: Long = 0L
        private set
    var totalTrim: Double = 0.0
        private set
    private var emergencyUntilMs = Long.MIN_VALUE / 4

    fun reset() {
        lastReport = GuardianReportV033()
        okTicks = 0L; trimmedTicks = 0L; emergencyTicks = 0L; diagnosticTicks = 0L; totalTrim = 0.0
        emergencyUntilMs = Long.MIN_VALUE / 4
    }

    fun emergencyActive(nowMs: Long): Boolean = nowMs < emergencyUntilMs

    fun evaluate(t: StageTelemetryV033?, nowMs: Long): GuardianReportV033 {
        if (t == null || !t.active) {
            val r = GuardianReportV033(evaluated = false, ok = true, reason = "Étage spatial musique inactif", checks = "étage inactif")
            lastReport = r
            return r
        }
        val snapL = t.snapshotL
        val snapR = t.snapshotR
        val finite = t.outPeak.isFinite() && t.inPeak.isFinite() && t.rmsDeltaDb.isFinite() && t.driftDb.isFinite()
        var emergency = !finite || t.outPeak > OUT_RANGE_LIMIT
        var cut = false
        var maxJump = 0f
        var longestZeroRunMs = 0f
        if (snapL != null && snapR != null && snapL.size >= 8) {
            var jump = 0f
            var run = 0
            var best = 0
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
            val srcJump = if (t.inJump.isFinite()) max(t.inJump, 0.8f) else 0.8f
            val cutLimit = max(CUT_ABS, CUT_SOURCE_FACTOR * srcJump + CUT_SOURCE_MARGIN)
            if (jump > cutLimit) cut = true
        }
        val azQuiet = abs(t.appliedAzimuth) <= 0.14f && abs(t.appliedAzimuthHigh) <= 0.14f && abs(t.appliedAzimuthAir) <= 0.14f
        val drift = if (azQuiet) abs(t.driftDb) else 0f
        val driftMild = drift > DRIFT_MILD_DB
        val driftStrong = drift > DRIFT_STRONG_DB
        val rmsAbs = abs(t.rmsDeltaDb)
        val rmsMild = rmsAbs > RMS_MILD_DB
        val rmsStrong = rmsAbs > RMS_STRONG_DB
        val diagWidth = t.sidePct > DIAG_WIDTH_PCT
        val diagBody = abs(t.bodyDeltaDb) > DIAG_BODY_DB
        val diagBass = abs(t.bassBandDeltaDb) > DIAG_BASS_DB
        val diagVoiceRaw = abs(t.voiceBandRawDeltaDb) > DIAG_VOICE_RAW_DB
        val estPeak = max(t.estimatedPeak, t.preLimiterPeak)
        val saturationWarn = estPeak > SaturationGuardV033.INTERSAMPLE_WARN

        var trim = 1f
        var flags = 0
        if (emergency) flags = flags or FLAG_EMERGENCY
        if (cut) { flags = flags or FLAG_CUT; trim = minOf(trim, 0.75f) }
        if (driftMild) { flags = flags or FLAG_DRIFT; trim = minOf(trim, if (driftStrong) 0.75f else 0.85f) }
        if (rmsMild) { flags = flags or FLAG_DYNAMICS; trim = minOf(trim, if (rmsStrong) 0.75f else 0.85f) }
        var diag = 0
        if (diagWidth) diag = diag or FLAG_WIDTH
        if (diagBody) diag = diag or FLAG_BODY
        if (diagBass) diag = diag or FLAG_BASS

        if (emergency) {
            emergencyUntilMs = max(emergencyUntilMs, nowMs + EMERGENCY_HOLD_MS)
            emergencyTicks++
            trim = 0f
        }
        if (diag != 0) diagnosticTicks++
        val techFlags = flags and (FLAG_DRIFT or FLAG_DYNAMICS or FLAG_CUT)
        if (techFlags != 0 && !emergency) {
            trimmedTicks++
            totalTrim += trim
        } else if (techFlags == 0 && !emergency) okTicks++
        val parts = ArrayList<String>(4)
        if (emergency) parts.add("sortie hors plage")
        if (cut) parts.add("discontinuité")
        if (driftMild) parts.add("dérive d'équilibre")
        if (rmsMild) parts.add("écart RMS")
        val diagParts = ArrayList<String>(4)
        if (diagWidth) diagParts.add("largeur")
        if (diagBody) diagParts.add("corps")
        if (diagBass) diagParts.add("basses")
        if (diagVoiceRaw) diagParts.add("voix 300–3400")
        val reason = when {
            parts.isNotEmpty() -> parts.joinToString(", ")
            diagParts.isNotEmpty() -> "diagnostic seulement : " + diagParts.joinToString(", ")
            else -> "OK"
        }
        val checks = "sortie ${"%.2f".format(t.outPeak)} FS · crête source ${"%.2f".format(t.inPeak)} · " +
            "RMS ${"%+.2f".format(t.rmsDeltaDb)} dB · dérive ${"%+.2f".format(drift)} dB · " +
            "saut max ${"%.2f".format(maxJump)} · largeur ${"%.1f".format(t.sidePct)} % · " +
            "corps ${"%+.2f".format(t.bodyDeltaDb)} dB · voix ${"%+.2f".format(t.voiceBandRawDeltaDb)} dB · " +
            "basses ${"%+.2f".format(t.bassBandDeltaDb)} dB · " +
            "wet ${"%+.2f".format(t.wetGuardGainDb)} dB · basses garde ${if (t.bassGuardGainDb > 1e-6f) 20f * kotlin.math.log10(t.bassGuardGainDb) else -120f} dB · " +
            "confiance voix ${"%.2f".format(t.voiceConfidence)} · crête estimée ${"%.3f".format(estPeak)} FS"
        val r = GuardianReportV033(
            evaluated = true, ok = emergencyUntilMs > nowMs || techFlags == 0, emergency = emergency,
            trimTarget = trim.coerceIn(TRIM_FLOOR, 1f), flags = flags, diagFlags = diag,
            truePeakDb = t.outPeak, balanceDriftDb = drift, sidePct = t.sidePct, correlation = t.correlation,
            rmsDeltaDb = t.rmsDeltaDb, bassDeltaDb = t.bassBandDeltaDb, bodyDeltaDb = t.bodyDeltaDb,
            maxJump = maxJump, longestZeroRunMs = longestZeroRunMs,
            wetDuckDb = t.wetGuardGainDb, bassGuardDb = if (t.bassGuardGainDb > 1e-6f) 20f * kotlin.math.log10(t.bassGuardGainDb) else -120f,
            estimatedPeak = estPeak, saturationStatus = if (saturationWarn) "VIGILANCE" else "OK",
            voiceConfidence = t.voiceConfidence, midWetScale = t.midWetScale,
            preLimiterLowPeak = t.preLimiterLowPeak, preLimiterRestPeak = t.preLimiterRestPeak,
            voiceBandRawDeltaDb = t.voiceBandRawDeltaDb,
            reason = reason, checks = checks,
        )
        lastReport = r
        return r
    }

    fun trimMean(): Float = if (trimmedTicks == 0L) 1f else (totalTrim / trimmedTicks).toFloat()
}
