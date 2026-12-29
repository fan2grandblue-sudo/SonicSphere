package com.sonicsphere.core.stage

import com.sonicsphere.core.smart.AnalysisMetrics
import com.sonicsphere.core.smart.SignalAnalyzer
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** v0.29 — probabilistic musical section labels (Level A analysis; never a certainty). */
enum class MusicSectionV029(val label: String) {
    UNKNOWN("indéterminé"),
    INTRO("introduction"),
    VERSE("couplet"),
    PRECHORUS("pré-refrain"),
    CHORUS("refrain"),
    BRIDGE("pont"),
    BREAK("break"),
    BUILD("build-up"),
    DROP("drop"),
    CLIMAX("climax"),
    OUTRO("outro"),
    INSTRUMENTAL("passage instrumental"),
    VOCAL("passage vocal"),
}

/** v0.29 — short musical transitions detected in real time (probabilistic, with hysteresis). */
enum class MusicTransitionV029(val label: String) {
    NONE("aucune"),
    BUILD_UP("montée (build-up)"),
    DROP("drop"),
    BREAK("break"),
    RELEASE("relâchement"),
    LAYER_CHANGE("changement d'instrumentation"),
    VOICE_IN("entrée de voix"),
    VOICE_OUT("sortie de voix"),
}

/**
 * v0.29 — immutable musical state produced by [MusicAnalysisEngineV029] on the control thread.
 * Every classification is probabilistic: [sectionProbability] is the model's own confidence, never
 * a ground truth; [usable] stays true on hot / clipped sources (the music is still analysed).
 */
data class MusicStateV029(
    val usable: Boolean = false,
    /** True only for a real near-digital silence (below -68 dBFS for 600 ms). */
    val silence: Boolean = false,
    val settledMs: Long = 0L,
    val energy: Float = 0f,
    val energyTrendDb: Float = 0f,
    val density: Float = 0f,
    val densityTrend: Float = 0f,
    val percussiveness: Float = 0f,
    val rhythmicStability: Float = 0f,
    val voicePresence: Float = 0f,
    val voiceStability: Float = 0f,
    val bassPresence: Float = 0f,
    val bassTrend: Float = 0f,
    val instrumentationChange: Float = 0f,
    val calm: Boolean = false,
    val intense: Boolean = false,
    val section: MusicSectionV029 = MusicSectionV029.UNKNOWN,
    val sectionProbability: Float = 0f,
    val runnerUp: MusicSectionV029 = MusicSectionV029.UNKNOWN,
    val runnerUpProbability: Float = 0f,
    val sectionAgeMs: Long = 0L,
    val transition: MusicTransitionV029 = MusicTransitionV029.NONE,
    val transitionProbability: Float = 0f,
    val transitionAgeMs: Long = 0L,
    val reason: String = "Analyse en cours",
)

/**
 * v0.29 — Music Analysis Engine, Level A (real-time, control thread only, deterministic).
 *
 * It does NOT perform any DSP: it consumes the existing [AnalysisMetrics], the v0.23 event snapshot
 * and the v0.24 musical context, and estimates the musical unfolding with explicit heuristics:
 * density, rhythm stability, transients, voice presence/stability, bass evolution, energy changes,
 * calm/intense passages, instrumentation changes, probabilistic section labels (introduction,
 * verse, pre-chorus, chorus, bridge, break, build-up, drop, climax, outro, instrumental, vocal)
 * and transitions (build-up, drop, break, release, layer change, voice in/out).
 *
 * Safeguards against over-triggering: EMA smoothing of every feature, 0.6–2 s–8 s sliding windows,
 * softmax probabilities (temperature 0.18), a candidate section must stay top-1 for 1.2 s (0.25 s
 * for a confirmed drop, 0.4 s for a break) and beat the current label by 0.08 before a switch;
 * transitions are held at least 0.7 s. A hot or clipped source (peak >= 0.999 / clipping) never
 * marks the state unusable: only the audio signal is taken into account, not the master level.
 *
 * Honest limits: these are DSP heuristics with probabilities, not a trained structure model; they
 * cannot claim ground-truth sections and they do not separate sources.
 */
class MusicAnalysisEngineV029 {
    companion object {
        const val SILENCE_HOP_DB = -68f
        const val SILENCE_HOLD_MS = 600L
        const val RING = 256
        const val SOFTMAX_T = 0.18f
        const val SECTION_DWELL_MS = 1_200L
        const val DROP_DWELL_MS = 250L
        const val BREAK_DWELL_MS = 300L
        const val TRANSITION_HOLD_MS = 700L
        const val VOICE_FLOOR = 0.32f
        const val VOICE_CEIL = 0.45f
    }

    private class Tick(
        val t: Long, val rms: Float, val density: Float, val voice: Float, val bass: Float,
        val perc: Float, val energy: Float, val flux: Float, val centroid: Float,
    )

    private val ring = arrayOfNulls<Tick>(RING)
    private var head = 0
    private var count = 0

    private var lastMs = -1L
    private var firstUsableMs = -1L
    private var quietMs = 0L
    private var voiceSm = 0f
    private var voiceVar = 0f
    private var densitySm = 0f
    private var bassSm = 0f
    private var percSm = 0f
    private var energySm = 0f
    private var fluxSm = 0f
    private var centroidLong = 0f
    private var instrChangeSm = 0f
    private var maxRmsShort = -90f
    private var maxRmsLong = -90f

    private var lastEventSerial = 0L
    private var lastDropAtMs = Long.MIN_VALUE / 4
    private var lastBreakAtMs = Long.MIN_VALUE / 4
    private var lastTransitionEventAtMs = Long.MIN_VALUE / 4

    private var section = MusicSectionV029.UNKNOWN
    private var sectionChangedAtMs = 0L
    private var candidate = MusicSectionV029.UNKNOWN
    private var candidateSinceMs = 0L

    private var transition = MusicTransitionV029.NONE
    private var transitionAtMs = 0L
    private var transitionProb = 0f
    private var wasBuilding = false
    private var voiceAboveSinceMs = -1L
    private var voiceBelowSinceMs = -1L

    var lastState: MusicStateV029 = MusicStateV029()
        private set

    fun reset() {
        ring.fill(null); head = 0; count = 0
        lastMs = -1L; firstUsableMs = -1L; quietMs = 0L
        voiceSm = 0f; voiceVar = 0f; densitySm = 0f; bassSm = 0f; percSm = 0f; energySm = 0f
        fluxSm = 0f; centroidLong = 0f; instrChangeSm = 0f
        maxRmsShort = -90f; maxRmsLong = -90f
        lastEventSerial = 0L
        lastDropAtMs = Long.MIN_VALUE / 4; lastBreakAtMs = Long.MIN_VALUE / 4; lastTransitionEventAtMs = Long.MIN_VALUE / 4
        section = MusicSectionV029.UNKNOWN; sectionChangedAtMs = 0L
        candidate = MusicSectionV029.UNKNOWN; candidateSinceMs = 0L
        transition = MusicTransitionV029.NONE; transitionAtMs = 0L; transitionProb = 0f
        wasBuilding = false; voiceAboveSinceMs = -1L; voiceBelowSinceMs = -1L
        lastState = MusicStateV029()
    }

    private fun push(t: Tick) {
        ring[head] = t; head = (head + 1) % RING
        if (count < RING) count++
    }

    private fun avg(nowMs: Long, fromAgoMs: Long, toAgoMs: Long, f: (Tick) -> Float): Float {
        var sum = 0f; var n = 0
        for (k in 0 until count) {
            val s = ring[k] ?: continue
            val age = nowMs - s.t
            if (age in fromAgoMs..toAgoMs) { sum += f(s); n++ }
        }
        return if (n > 0) sum / n else Float.NaN
    }

    private fun prior(engineSection: String, label: MusicSectionV029): Float {
        val s = engineSection.uppercase()
        if (s.isEmpty() || s == "UNKNOWN") return 0f
        val hit = when (label) {
            MusicSectionV029.INTRO -> s.contains("INTRO")
            MusicSectionV029.VERSE -> s.contains("VERSE")
            MusicSectionV029.PRECHORUS, MusicSectionV029.BUILD -> s.contains("BUILD")
            MusicSectionV029.CHORUS, MusicSectionV029.CLIMAX -> s.contains("CHORUS") || s.contains("CLIMAX")
            MusicSectionV029.BRIDGE -> s.contains("BRIDGE")
            MusicSectionV029.BREAK -> s.contains("BREAK")
            MusicSectionV029.OUTRO -> s.contains("OUTRO")
            else -> false
        }
        return if (hit) 0.15f else 0f
    }

    private fun env(atMs: Long, nowMs: Long, tauS: Float): Float =
        if (atMs <= Long.MIN_VALUE / 8) 0f else exp(-((nowMs - atMs).coerceAtLeast(0L) / 1000f) / tauS).coerceIn(0f, 1f)

    @Suppress("LongMethod", "CyclomaticComplexMethod")
    fun update(
        m: AnalysisMetrics,
        snap: DetectorSnapshot,
        ctx: MusicalContextV024,
        voiceAnchor: Boolean,
        engineSection: String,
        nowMs: Long,
    ): MusicStateV029 {
        val dtMs = if (lastMs >= 0L && nowMs > lastMs) min(nowMs - lastMs, 250L) else 0L
        lastMs = nowMs
        val usable = m.valid
        if (m.rmsDb < SILENCE_HOP_DB) quietMs = min(4000L, quietMs + dtMs) else quietMs = 0L
        val silence = quietMs >= SILENCE_HOLD_MS
        if (usable && firstUsableMs < 0L) firstUsableMs = nowMs
        if (!usable) {
            val prev = lastState
            val st = prev.copy(usable = false, silence = silence, settledMs = if (firstUsableMs >= 0L) nowMs - firstUsableMs else 0L, reason = "Analyse indisponible")
            lastState = st
            return st
        }

        // ---------- events -> envelopes
        if (snap.eventSerial > 0L && snap.eventSerial != lastEventSerial && snap.event != StageEvent.NONE) {
            lastEventSerial = snap.eventSerial
            when (snap.event) {
                StageEvent.DROP -> { lastDropAtMs = nowMs; lastTransitionEventAtMs = nowMs }
                StageEvent.BREAK -> { lastBreakAtMs = nowMs; lastTransitionEventAtMs = nowMs }
                StageEvent.TRANSITION -> lastTransitionEventAtMs = nowMs
                else -> Unit
            }
        }
        val dropEnv = env(lastDropAtMs, nowMs, 1.6f)
        val breakEnv = env(lastBreakAtMs, nowMs, 1.4f)

        // ---------- instantaneous features
        val voiceInst = (0.65f * m.voiceScore.coerceIn(0f, 1f) + 0.35f * (if (voiceAnchor || ctx.voice) 1f else 0f)).coerceIn(0f, 1f)
        val bassInst = (0.60f * (m.lowRatio / 0.45f).coerceIn(0f, 1f) + 0.55f * (m.subBassRatio / 0.30f).coerceIn(0f, 1f)).coerceIn(0f, 1f)
        val densityInst = (0.55f * (m.midRatio + m.highRatio).coerceIn(0f, 1f) + 0.45f * m.percussiveness.coerceIn(0f, 1f)).coerceIn(0f, 1f)
        val percInst = m.percussiveness.coerceIn(0f, 1f)
        val energyInst = ((m.rmsDb + 48f) / 36f).coerceIn(0f, 1f)
        val fluxInst = m.spectralFlux.coerceIn(0f, 4f)
        val alpha = 0.14f
        voiceSm += (voiceInst - voiceSm) * 0.12f
        val dv = voiceInst - voiceSm
        voiceVar += (1f - 0.12f) * (voiceVar + 0.12f * dv * dv)
        densitySm += (densityInst - densitySm) * alpha
        bassSm += (bassInst - bassSm) * 0.10f
        percSm += (percInst - percSm) * alpha
        energySm += (energyInst - energySm) * alpha
        fluxSm += (fluxInst - fluxSm) * 0.10f
        if (count == 0) centroidLong = m.spectralCentroidHz else centroidLong += (m.spectralCentroidHz - centroidLong) * 0.02f
        val fluxRatio = fluxInst / max(m.fluxAverage, 0.01f)
        val centroidDelta = (abs(m.spectralCentroidHz - centroidLong) / 1500f).coerceIn(0f, 1f)
        val instrInst = (0.55f * ((fluxRatio - 1f) / 2.5f).coerceIn(0f, 1f) + 0.45f * centroidDelta).coerceIn(0f, 1f)
        instrChangeSm += (instrInst - instrChangeSm) * 0.12f

        push(Tick(nowMs, m.rmsDb, densitySm, voiceSm, bassSm, percSm, energySm, fluxInst, m.spectralCentroidHz))

        // ---------- windows (0.6 s, 2.4 s, 8 s)
        val rmsShort = avg(nowMs, 0L, 600L) { it.rms }.let { if (it.isNaN()) m.rmsDb else it }
        val rmsMid = avg(nowMs, 600L, 2400L) { it.rms }.let { if (it.isNaN()) rmsShort else it }
        val rmsLong = avg(nowMs, 0L, 8000L) { it.rms }.let { if (it.isNaN()) rmsShort else it }
        val densityShort = avg(nowMs, 0L, 800L) { it.density }.let { if (it.isNaN()) densitySm else it }
        val densityLong = avg(nowMs, 0L, 8000L) { it.density }.let { if (it.isNaN()) densitySm else it }
        val voiceLong = avg(nowMs, 0L, 6000L) { it.voice }.let { if (it.isNaN()) voiceSm else it }
        val bassLong = avg(nowMs, 0L, 8000L) { it.bass }.let { if (it.isNaN()) bassSm else it }
        val rmsPrev = avg(nowMs, 2400L, 6000L) { it.rms }.let { if (it.isNaN()) rmsLong else it }
        val eTrend = rmsShort - rmsLong
        // Energy trend compared with itself 1.4-2.4 s ago: a real build-up is still RISING, not a
        // plateau that merely follows a quiet passage (rolling 8 s average catch-up).
        val rmsShortThen = avg(nowMs, 1400L, 2400L) { it.rms }.let { if (it.isNaN()) rmsShort else it }
        val rmsLongThen = avg(nowMs, 1400L, 9400L) { it.rms }.let { if (it.isNaN()) rmsLong else it }
        val trendRise = eTrend - (rmsShortThen - rmsLongThen)
        val dTrend = densityShort - densityLong
        val voiceStab = (1f - sqrt(max(0f, voiceVar)) * 3.5f).coerceIn(0f, 1f)
        val rhyStab = (m.tempoConfidence.coerceIn(0f, 1f) * 0.7f + (1f - (abs(percSm - percInst) * 2f).coerceIn(0f, 1f)) * 0.3f).coerceIn(0f, 1f)
        val settledMs = if (firstUsableMs >= 0L) nowMs - firstUsableMs else 0L
        if (rmsShort > maxRmsShort) maxRmsShort = rmsShort
        maxRmsShort = max(maxRmsShort - 0.002f * dtMs, rmsLong)
        if (rmsLong > maxRmsLong) maxRmsLong = rmsLong
        val E = energySm; val D = densitySm; val V = voiceSm; val P = percSm

        // ---------- section scores (heuristic, 0..1) -> softmax probabilities
        val sinceChange = if (section == MusicSectionV029.UNKNOWN) settledMs else nowMs - sectionChangedAtMs
        val scores = FloatArray(MusicSectionV029.entries.size)
        scores[MusicSectionV029.UNKNOWN.ordinal] = 0.10f
        scores[MusicSectionV029.INTRO.ordinal] =
            if (settledMs < 14000L) 0.46f - 0.40f * (settledMs / 14000f) + 0.30f * (1f - E) + 0.20f * (1f - D) else 0.06f * (1f - E)
        scores[MusicSectionV029.VERSE.ordinal] = 0.42f * V + 0.30f * (1f - (abs(E - 0.55f) * 2.0f).coerceIn(0f, 1f)) + 0.18f * (1f - D) + 0.16f * prior(engineSection, MusicSectionV029.VERSE)
        scores[MusicSectionV029.PRECHORUS.ordinal] = 0.40f * ((eTrend - 0.5f) / 4f).coerceIn(0f, 1f) + 0.15f * ((D - 0.30f) / 0.40f).coerceIn(0f, 1f) + 0.30f * V + 0.15f * prior(engineSection, MusicSectionV029.PRECHORUS)
        scores[MusicSectionV029.CHORUS.ordinal] = 0.42f * E + 0.26f * D + 0.18f * V + 0.10f * (1f - (abs(eTrend) / 6f).coerceIn(0f, 1f)) + 0.14f * prior(engineSection, MusicSectionV029.CHORUS)
        scores[MusicSectionV029.BRIDGE.ordinal] = if (sinceChange > 8000L) 0.30f * (1f - (abs(E - 0.5f) * 2f).coerceIn(0f, 1f)) + 0.22f * (1f - 0.6f * V) + 0.20f * instrChangeSm + 0.28f * prior(engineSection, MusicSectionV029.BRIDGE) else 0.05f
        scores[MusicSectionV029.BREAK.ordinal] = 0.62f * ((-eTrend - 0.8f) / 3.5f).coerceIn(0f, 1f) + 0.20f * (1f - D) + (if (snap.inBreak) 0.40f else 0f) + 0.10f * (1f - V)
        scores[MusicSectionV029.BUILD.ordinal] = (if (rmsShort < -12f || settledMs < 12000L) 0.45f * ((eTrend - 0.8f) / 4f).coerceIn(0f, 1f) + 0.25f * ((trendRise - 0.3f) / 2f).coerceIn(0f, 1f) + 0.16f * ((dTrend + 0.05f) / 0.25f).coerceIn(0f, 1f) else 0f) + 0.14f * prior(engineSection, MusicSectionV029.BUILD)
        scores[MusicSectionV029.DROP.ordinal] = 0.55f * dropEnv + 0.25f * E + 0.12f * D + (if (snap.event == StageEvent.DROP) 0.15f else 0f)
        scores[MusicSectionV029.CLIMAX.ordinal] = if (settledMs > 12000L && rmsShort > maxRmsLong - 1.2f && rmsShort > -12f) 0.42f * ((rmsShort - (maxRmsLong - 1.6f)) / 1.6f).coerceIn(0f, 1f) + 0.30f * D + 0.16f * E + 0.12f * P else 0.04f
        scores[MusicSectionV029.OUTRO.ordinal] = if (settledMs > 25000L) 0.48f * ((-eTrend - 0.8f) / 4f).coerceIn(0f, 1f) + 0.22f * (1f - D) + 0.16f * (1f - V) else 0.04f
        scores[MusicSectionV029.INSTRUMENTAL.ordinal] = 0.55f * (1f - V) + 0.22f * E + 0.12f * D + (if (voiceLong < 0.30f) 0.11f else 0f)
        scores[MusicSectionV029.VOCAL.ordinal] = (0.58f * V + 0.18f * voiceStab + 0.12f * E + 0.12f * D - 0.06f).coerceAtLeast(0f)
        var maxScore = -1e9f
        for (s in scores) if (s > maxScore) maxScore = s
        var sum = 0.0
        val probs = FloatArray(scores.size)
        for (i in scores.indices) { val e = exp(((scores[i] - maxScore) / SOFTMAX_T).toDouble()); probs[i] = e.toFloat(); sum += e }
        var top1 = 0; var top2 = 0
        for (i in probs.indices) probs[i] = (probs[i] / sum).toFloat()
        for (i in probs.indices) if (probs[i] > probs[top1]) top1 = i
        for (i in probs.indices) if (i != top1 && probs[i] > probs[top2]) top2 = i
        val top1Label = MusicSectionV029.entries[top1]

        // ---------- section hysteresis
        if (section == MusicSectionV029.UNKNOWN && settledMs >= 600L) {
            section = top1Label; sectionChangedAtMs = nowMs; candidate = top1Label; candidateSinceMs = nowMs
        } else if (top1Label != section) {
            if (top1Label != candidate) { candidate = top1Label; candidateSinceMs = nowMs }
            val dwell = when (top1Label) {
                MusicSectionV029.DROP -> DROP_DWELL_MS
                MusicSectionV029.BREAK -> BREAK_DWELL_MS
                else -> SECTION_DWELL_MS
            }
            if (nowMs - candidateSinceMs >= dwell && probs[top1] > probs[section.ordinal] + 0.08f) {
                section = top1Label; sectionChangedAtMs = nowMs; candidate = top1Label; candidateSinceMs = nowMs
            }
        } else { candidate = section; candidateSinceMs = nowMs }
        val runner = MusicSectionV029.entries[top2].let { if (it == section) MusicSectionV029.entries[top1] else it }

        // ---------- transitions (one at a time, hysteresis, hold 0.7 s)
        val buildScore = 0.42f * ((eTrend - 1.2f) / 3.5f).coerceIn(0f, 1f) + 0.28f * ((trendRise - 0.3f) / 2f).coerceIn(0f, 1f) + 0.15f * (snap.risingForMs / 3000f).coerceIn(0f, 1f) + 0.15f * ((dTrend + 0.03f) / 0.2f).coerceIn(0f, 1f)
        val releaseScore = 0.55f * ((-eTrend - 1.2f) / 3.5f).coerceIn(0f, 1f) + 0.25f * (1f - V) * 0.5f + 0.20f * ((-dTrend + 0.03f) / 0.2f).coerceIn(0f, 1f)
        val changeScore = (0.55f * instrChangeSm + 0.45f * ((fluxRatio - 1.2f) / 2.0f).coerceIn(0f, 1f)).coerceIn(0f, 1f)
        if (voiceSm > VOICE_CEIL) { if (voiceAboveSinceMs < 0L) voiceAboveSinceMs = nowMs; voiceBelowSinceMs = -1L } else if (voiceSm < VOICE_FLOOR) { if (voiceBelowSinceMs < 0L) voiceBelowSinceMs = nowMs; voiceAboveSinceMs = -1L }
        var raw = MusicTransitionV029.NONE; var rawProb = 0f
        when {
            dropEnv > 0.55f || (snap.event == StageEvent.DROP && snap.eventConfidence >= 0.6f) -> { raw = MusicTransitionV029.DROP; rawProb = (0.70f + 0.25f * dropEnv).coerceAtMost(0.95f) }
            (snap.inBreak && snap.breakForMs >= 350L) || breakEnv > 0.70f -> { raw = MusicTransitionV029.BREAK; rawProb = 0.72f + 0.18f * max(breakEnv, if (snap.inBreak) 1f else 0f) }
            buildScore > 0.50f && eTrend > 1.2f && trendRise > 0.25f -> { raw = MusicTransitionV029.BUILD_UP; rawProb = (0.60f + 0.35f * buildScore).coerceAtMost(0.95f) }
            (wasBuilding && eTrend < -1.5f && releaseScore > 0.35f) || (eTrend < -3.2f && releaseScore > 0.50f) -> { raw = MusicTransitionV029.RELEASE; rawProb = (0.55f + 0.3f * releaseScore).coerceAtMost(0.85f) }
            changeScore > 0.55f && abs(eTrend) < 2.5f && m.rmsDb > -40f -> { raw = MusicTransitionV029.LAYER_CHANGE; rawProb = (0.50f + 0.35f * changeScore).coerceAtMost(0.85f) }
            transition == MusicTransitionV029.NONE && voiceAboveSinceMs > 0 && nowMs - voiceAboveSinceMs >= 450L && voiceLong < 0.40f -> { raw = MusicTransitionV029.VOICE_IN; rawProb = 0.60f + 0.25f * V }
            transition == MusicTransitionV029.NONE && voiceBelowSinceMs > 0 && nowMs - voiceBelowSinceMs >= 600L && voiceLong > 0.50f -> { raw = MusicTransitionV029.VOICE_OUT; rawProb = 0.60f + 0.25f * (1f - V) }
        }
        val holdOver = nowMs - transitionAtMs >= TRANSITION_HOLD_MS
        if (raw != MusicTransitionV029.NONE) {
            val stronger = rawProb > transitionProb + 0.10f
            if (transition == MusicTransitionV029.NONE || (holdOver && (raw == transition || stronger))) {
                if (raw != transition) { transitionAtMs = nowMs }
                transition = raw; transitionProb = rawProb
            }
        } else if (transition != MusicTransitionV029.NONE && nowMs - transitionAtMs >= max(TRANSITION_HOLD_MS, 900L)) {
            transition = MusicTransitionV029.NONE; transitionProb = 0f
        }
        wasBuilding = transition == MusicTransitionV029.BUILD_UP || buildScore > 0.60f

        val calm = E < 0.34f && D < 0.45f && rmsShort < -27f
        val intense = E > 0.58f && (D > 0.42f || rmsShort > -15f)
        val sectionProb = probs[section.ordinal].coerceIn(0f, 1f)
        val secLabel = section.label
        val transLabel = if (transition == MusicTransitionV029.NONE) "" else " · ${transition.label} (${(transitionProb * 100).toInt()} %)"
        val reason = "Section estimée : %s (%d %%, 2e %s %d %%) · densité %.2f · énergie %.2f · voix %.2f%s".format(
            java.util.Locale.ROOT, secLabel, (sectionProb * 100).toInt(), runner.label, (probs[runner.ordinal] * 100).toInt(), D, E, V, transLabel,
        )
        val st = MusicStateV029(
            usable = true, silence = silence, settledMs = settledMs,
            energy = E, energyTrendDb = eTrend, density = D, densityTrend = dTrend,
            percussiveness = percSm, rhythmicStability = rhyStab,
            voicePresence = V, voiceStability = voiceStab,
            bassPresence = bassSm, bassTrend = bassSm - bassLong,
            instrumentationChange = instrChangeSm, calm = calm, intense = intense,
            section = section, sectionProbability = sectionProb,
            runnerUp = runner, runnerUpProbability = probs[runner.ordinal],
            sectionAgeMs = if (section == MusicSectionV029.UNKNOWN) 0L else nowMs - sectionChangedAtMs,
            transition = transition, transitionProbability = transitionProb,
            transitionAgeMs = if (transition == MusicTransitionV029.NONE) 0L else nowMs - transitionAtMs,
            reason = reason,
        )
        lastState = st
        return st
    }
}

// =====================================================================================================
// Spatial Score — versioned, light, verifiable, reusable
// =====================================================================================================

/** One timed item of a Spatial Score. */
data class ScoreEventV029(
    val atMs: Long,
    /** SECTION, TRANSITION, CLIMAX, VOICE, BASS, ENERGY, CUE… */
    val type: String,
    val value: String,
    val confidence: Float,
    val durationMs: Long = 0L,
    /** preanalysis, realtime, external, hybrid. */
    val provenance: String = "preanalysis",
)

/**
 * v0.29 — Spatial Score: a light, versioned text score of estimated sections, transitions, energy
 * changes and voice activity, synchronized with a track. It is produced either by the offline
 * analyzer [SpatialScoreAnalyzerV029] (when a complete PCM file is available) or by the real-time
 * engine (source from another application). The format is line-based (tabs), starts with
 * `SSSCORE 1` and ends with an FNV-1a 64 checksum line so the content can be verified.
 */
data class SpatialScoreV029(
    val formatVersion: Int = 1,
    val trackKey: String,
    val durationMs: Long,
    val source: String,
    val confidence: Float,
    val events: List<ScoreEventV029>,
) {
    fun toText(): String {
        val body = StringBuilder()
        body.append("SSSCORE ").append(formatVersion).append('\n')
        body.append("track\t").append(sanitize(trackKey)).append('\n')
        body.append("duration_ms\t").append(durationMs).append('\n')
        body.append("source\t").append(sanitize(source)).append('\n')
        body.append("confidence\t").append(String.format(java.util.Locale.ROOT, "%.3f", confidence)).append('\n')
        body.append("events\t").append(events.size).append('\n')
        for (e in events) {
            body.append(e.atMs).append('\t').append(sanitize(e.type)).append('\t').append(sanitize(e.value)).append('\t')
                .append(String.format(java.util.Locale.ROOT, "%.3f", e.confidence)).append('\t').append(e.durationMs).append('\t')
                .append(sanitize(e.provenance)).append('\n')
        }
        val text = body.toString()
        return text + "checksum\t" + java.lang.Long.toHexString(fnv1a64(text)) + "\n"
    }

    fun summary(): String = "Spatial Score v$formatVersion · $trackKey · ${durationMs / 1000} s · $source · confiance moyenne %.2f · ${events.size} événements".format(confidence)

    companion object {
        const val MAX_EVENTS = 512
        private fun sanitize(s: String): String = s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim()

        internal fun fnv1a64(s: String): Long {
            var h = -3750763034362895579L
            for (c in s) { h = h xor c.code.toLong(); h *= 1099511628211L }
            return h
        }

        /** Parses and verifies a Spatial Score text. Returns null when malformed or checksum mismatch. */
        fun parse(text: String): SpatialScoreV029? {
            val lines = text.split('\n').filter { it.isNotEmpty() }
            if (lines.size < 7) return null
            if (lines.first() != "SSSCORE 1") return null
            val check = lines.last().split('\t')
            if (check.size != 2 || check[0] != "checksum") return null
            val body = lines.subList(0, lines.size - 1).joinToString("\n") + "\n"
            if (java.lang.Long.toHexString(fnv1a64(body)) != check[1]) return null
            var track = ""; var duration = 0L; var source = ""; var conf = 0f; var n = 0
            var i = 1
            while (i < lines.size - 1) {
                val p = lines[i].split('\t')
                when (p[0]) {
                    "track" -> track = p.getOrElse(1) { "" }
                    "duration_ms" -> duration = p.getOrElse(1) { "0" }.toLongOrNull() ?: return null
                    "source" -> source = p.getOrElse(1) { "" }
                    "confidence" -> conf = p.getOrElse(1) { "0" }.toFloatOrNull() ?: return null
                    "events" -> { n = p.getOrElse(1) { "0" }.toIntOrNull() ?: return null; i++; break }
                }
                i++
            }
            if (n < 0 || n > MAX_EVENTS || lines.size - 1 - i != n) return null
            val events = ArrayList<ScoreEventV029>(n)
            while (i < lines.size - 1) {
                val p = lines[i].split('\t')
                if (p.size != 6) return null
                val at = p[0].toLongOrNull() ?: return null
                val c = p[3].toFloatOrNull() ?: return null
                val d = p[4].toLongOrNull() ?: return null
                events += ScoreEventV029(at, p[1], p[2], c.coerceIn(0f, 1f), d, p[5])
                i++
            }
            return SpatialScoreV029(1, track, duration, source, conf, events)
        }
    }
}

/**
 * v0.29 — offline analyzer: turns a complete stereo PCM signal into a [SpatialScoreV029] using the
 * SAME real-time analysis components (SignalAnalyzer → event detector v0.23 → profile v0.24 →
 * [MusicAnalysisEngineV029]) stepped every 64 ms. Deterministic, no network, no file access.
 *
 * Scope: this is the pre-analysis building block (usable when a file is accessible). In v0.29 it
 * is used by tests and benches and is NOT yet connected to the in-app media reader (documented
 * remaining step, docs/SPATIAL_SCORE_V029.md); playback keeps the autonomous real-time analysis.
 */
object SpatialScoreAnalyzerV029 {
    const val TICK_MS = 64L

    @Suppress("LongMethod")
    fun analyzeOffline(l: FloatArray, r: FloatArray, sampleRate: Int, trackKey: String, maxEvents: Int = SpatialScoreV029.MAX_EVENTS): SpatialScoreV029 {
        val total = min(l.size, r.size)
        val analyzer = SignalAnalyzer(sampleRate)
        val detector = MusicEventDetectorV023()
        val context = MusicProfileAnalyzerV024()
        val engine = MusicAnalysisEngineV029()
        val tickSamples = max(1, sampleRate * TICK_MS.toInt() / 1000)
        val tmpL = FloatArray(tickSamples); val tmpR = FloatArray(tickSamples)
        val events = ArrayList<ScoreEventV029>()
        var lastSection: MusicSectionV029? = null
        var lastTrans: MusicTransitionV029? = null
        var sawClimax = false
        var confSum = 0.0; var confN = 0
        var pos = 0; var tMs = 0L
        while (pos + tickSamples <= total) {
            System.arraycopy(l, pos, tmpL, 0, tickSamples); System.arraycopy(r, pos, tmpR, 0, tickSamples)
            analyzer.analyze(tmpL, tmpR, tickSamples)
            val m = analyzer.current().copy()
            m.updatedAtMs = tMs
            val snap = detector.update(m, "UNKNOWN", 0.5f, tMs)
            val ctx = context.update(m, false, tMs)
            val st = engine.update(m, snap, ctx, false, "UNKNOWN", tMs)
            if (st.usable) {
                if (st.section != MusicSectionV029.UNKNOWN && st.section != lastSection) {
                    if (events.size < maxEvents) events += ScoreEventV029(tMs, "SECTION", st.section.name, st.sectionProbability, provenance = "preanalysis")
                    lastSection = st.section
                    if (st.section == MusicSectionV029.CLIMAX && !sawClimax) {
                        sawClimax = true
                        if (events.size < maxEvents) events += ScoreEventV029(tMs, "CLIMAX", "CLIMAX", st.sectionProbability, provenance = "preanalysis")
                    }
                }
                if (st.transition != MusicTransitionV029.NONE && st.transition != lastTrans) {
                    if (events.size < maxEvents) events += ScoreEventV029(tMs, "TRANSITION", st.transition.name, st.transitionProbability, provenance = "preanalysis")
                    lastTrans = st.transition
                } else if (st.transition == MusicTransitionV029.NONE) lastTrans = null
                if (abs(st.energyTrendDb) >= 3.0f && st.sectionAgeMs in 0..200L && events.size < maxEvents) {
                    events += ScoreEventV029(tMs, "ENERGY", if (st.energyTrendDb > 0) "RISE" else "FALL", (abs(st.energyTrendDb) / 9f).coerceIn(0f, 1f), provenance = "preanalysis")
                }
                confSum += st.sectionProbability; confN++
            }
            pos += tickSamples; tMs += TICK_MS
        }
        return SpatialScoreV029(
            formatVersion = 1, trackKey = trackKey, durationMs = total * 1000L / sampleRate, source = "preanalysis",
            confidence = (if (confN > 0) confSum / confN else 0.0).toFloat(), events = events,
        )
    }
}

// =====================================================================================================
// External Music Knowledge — strict policy (no network code in v0.29)
// =====================================================================================================

/** v0.29 — documented external hint about a track (structure point, context), with provenance. */
data class ExternalSectionHintV029(val label: String, val atMs: Long, val confidence: Float, val source: String)
data class ExternalKnowledgeEntryV029(
    val trackKey: String = "",
    val title: String = "",
    val source: String = "",
    val url: String = "",
    val retrievedAtMs: Long = 0L,
    val matchConfidence: Float = 0f,
    val confidence: Float = 0f,
    val sectionHints: List<ExternalSectionHintV029> = emptyList(),
    val notes: String = "",
    val license: String = "",
)
/** Bounded influence of an external hint: an index, never a spatial rule. */
data class KnowledgeBiasV029(
    val accepted: Boolean = false,
    val dropAnticipation: Float = 0f,
    val sectionHint: String = "",
    val reason: String = "aucune information externe retenue",
)

/**
 * v0.29 — decision and rules for a possible optional Internet enrichment (docs/MUSIC_INTELLIGENCE_V029.md).
 *
 * DECISION v0.29: NOT activated. No network permission is added, no request is made, no audio path
 * can wait for the network. This object only encodes the rules a future enrichment MUST satisfy:
 *  1. never search continuously during playback; 2. never block or slow the audio path;
 *  3. no search when track identification is too uncertain (match < 0.90); 4. reliable, crossed
 *  sources with URL + date + license; 5. provenance and confidence kept; 6. no undocumented or
 *  fanciful descriptions; 7. an external fact never contradicts what the audio analysis observes;
 *  8. a found description never becomes a rigid spatialization rule (bounded bias <= 0.10).
 */
object ExternalKnowledgePolicyV029 {
    const val MIN_MATCH_CONFIDENCE = 0.90f
    const val MIN_INFO_CONFIDENCE = 0.60f
    const val MAX_BIAS = 0.10f
    const val MAX_AGE_MS = 30L * 24 * 3600 * 1000

    /** Returns the entry only when it is admissible; null otherwise (too uncertain, stale, unsourced). */
    fun accept(entry: ExternalKnowledgeEntryV029?, audioTitleConfidence: Float, nowMs: Long): ExternalKnowledgeEntryV029? {
        if (entry == null) return null
        if (audioTitleConfidence < MIN_MATCH_CONFIDENCE || entry.matchConfidence < MIN_MATCH_CONFIDENCE) return null
        if (entry.confidence < MIN_INFO_CONFIDENCE) return null
        if (entry.source.isBlank() || entry.url.isBlank()) return null
        if (entry.retrievedAtMs <= 0L || nowMs - entry.retrievedAtMs > MAX_AGE_MS || entry.retrievedAtMs > nowMs + 1000L) return null
        return entry
    }

    /** True when the entry describes something the audio analysis does not currently observe. */
    fun conflictsWithAudio(entry: ExternalKnowledgeEntryV029?, audio: MusicStateV029): Boolean {
        if (entry == null || !audio.usable || audio.section == MusicSectionV029.UNKNOWN) return false
        return entry.sectionHints.any { it.label.equals(audio.section.name, true).not() && it.atMs <= 1000L && it.confidence >= MIN_INFO_CONFIDENCE }
    }

    /**
     * Bounded bias. When the external hint agrees with the audio it is ignored (no double counting);
     * when it differs it is capped to MAX_BIAS × confidences and can only slightly anticipate a
     * transition — it never overrides the audio observation or the chosen section.
     */
    fun bias(entry: ExternalKnowledgeEntryV029?, audio: MusicStateV029, hint: ExternalSectionHintV029?): KnowledgeBiasV029 {
        if (entry == null || hint == null) return KnowledgeBiasV029(reason = "aucune information externe retenue")
        if (hint.confidence < MIN_INFO_CONFIDENCE || hint.source.isBlank()) return KnowledgeBiasV029(reason = "indice externe trop incertain")
        if (!audio.usable) return KnowledgeBiasV029(reason = "analyse audio indisponible : indice externe ignoré")
        if (hint.label.equals(audio.section.name, true)) return KnowledgeBiasV029(reason = "indice cohérent avec l'analyse audio (sans effet)")
        if (conflictsWithAudio(entry.copy(sectionHints = listOf(hint)), audio) && audio.sectionProbability >= 0.55f) {
            return KnowledgeBiasV029(reason = "conflit avec l'analyse audio : l'observation audio reste prioritaire")
        }
        val b = (MAX_BIAS * hint.confidence * entry.confidence).coerceIn(0f, MAX_BIAS)
        return KnowledgeBiasV029(accepted = true, dropAnticipation = b, sectionHint = hint.label, reason = "indice externe retenu comme anticipation bornée (%.2f) ; jamais une règle rigide".format(b))
    }
}
