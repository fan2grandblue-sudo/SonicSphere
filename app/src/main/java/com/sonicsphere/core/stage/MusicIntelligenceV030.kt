package com.sonicsphere.core.stage

import com.sonicsphere.core.smart.AnalysisMetrics
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** v0.30 — probabilistic musical section labels (heuristic, never a certainty). */
enum class MusicSectionV030(val label: String) {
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
    TRANSITION("transition d'ambiance"),
}

/** v0.30 — short musical transitions detected in real time. */
enum class MusicTransitionV030(val label: String) {
    NONE("aucune"),
    BUILD_UP("montée (build-up)"),
    DROP("drop"),
    BREAK("break"),
    RELEASE("relâchement"),
    LAYER_CHANGE("changement d'instrumentation"),
    RHYTHM_CHANGE("changement de rythme"),
    STYLE_CHANGE("changement de style"),
    VOICE_IN("entrée de voix"),
    VOICE_OUT("sortie de voix"),
}

enum class EmotionLabelV030(val label: String) {
    ENERGY("énergie"),
    TENSION("tension"),
    MELANCHOLY("mélancolie"),
    EUPHORIA("euphorie"),
    SERENITY("sérénité"),
    SUSPENSE("suspense"),
    DRAMATIC("intensité dramatique"),
    NOSTALGIA("nostalgie"),
    DREAMY("atmosphère rêveuse"),
    AGGRESSIVE("atmosphère agressive"),
    RISING("montée / libération"),
}

/**
 * v0.30 — estimated emotional vector (0..1 heuristics) with explicit confidence. These values
 * are cues for the artistic director, NOT a claim to read emotions reliably. No pitch/key/mode
 * model is used, so melancholy / nostalgia / dreamy stay low confidence by design.
 */
data class MusicEmotionV030(
    val energy: Float = 0f,
    val tension: Float = 0f,
    val melancholy: Float = 0f,
    val euphoria: Float = 0f,
    val serenity: Float = 0f,
    val suspense: Float = 0f,
    val dramatic: Float = 0f,
    val nostalgia: Float = 0f,
    val dreamy: Float = 0f,
    val aggressive: Float = 0f,
    val rising: Float = 0f,
    val dominant: EmotionLabelV030 = EmotionLabelV030.ENERGY,
    val dominantConfidence: Float = 0f,
    val confidence: Float = 0f,
    val reason: String = "analyse en cours",
) {
    fun value(label: EmotionLabelV030): Float = when (label) {
        EmotionLabelV030.ENERGY -> energy
        EmotionLabelV030.TENSION -> tension
        EmotionLabelV030.MELANCHOLY -> melancholy
        EmotionLabelV030.EUPHORIA -> euphoria
        EmotionLabelV030.SERENITY -> serenity
        EmotionLabelV030.SUSPENSE -> suspense
        EmotionLabelV030.DRAMATIC -> dramatic
        EmotionLabelV030.NOSTALGIA -> nostalgia
        EmotionLabelV030.DREAMY -> dreamy
        EmotionLabelV030.AGGRESSIVE -> aggressive
        EmotionLabelV030.RISING -> rising
    }
}

/** One estimated instrument/voice presence. [reliable] is false for unseparated categories. */
data class InstrumentEstimateV030(
    val name: String,
    val label: String,
    val presence: Float,
    val confidence: Float,
    val reliable: Boolean,
    val basis: String,
)

/**
 * v0.30 — instrument estimates. Only voice / bass / percussion / electronic texture have a
 * modest confidence because they map to measurable band/transient features. Synths, strings,
 * guitars and pianos are NOT identified (no source separation): reported as low-confidence
 * "indéterminé" and never used to drive independent DSP.
 */
data class MusicInstrumentsV030(
    val items: List<InstrumentEstimateV030> = emptyList(),
    val density: Float = 0f,
    val superposition: Float = 0f,
    val note: String = "aucune séparation de sources : catégories non fiables laissées indéterminées",
) {
    fun get(name: String): InstrumentEstimateV030? = items.firstOrNull { it.name == name }
    val voice: InstrumentEstimateV030? get() = get("voice")
    val bass: InstrumentEstimateV030? get() = get("bass")
    val percussion: InstrumentEstimateV030? get() = get("percussion")
    val electronic: InstrumentEstimateV030? get() = get("electronic")
}

/** v0.30 — immutable musical state (control thread, probabilistic and honest about uncertainty). */
data class MusicStateV030(
    val usable: Boolean = false,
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
    val changeScore: Float = 0f,
    val tempoBpm: Float = 0f,
    val tempoConfidence: Float = 0f,
    val calm: Boolean = false,
    val intense: Boolean = false,
    val section: MusicSectionV030 = MusicSectionV030.UNKNOWN,
    val sectionProbability: Float = 0f,
    val runnerUp: MusicSectionV030 = MusicSectionV030.UNKNOWN,
    val runnerUpProbability: Float = 0f,
    val sectionMargin: Float = 0f,
    val sectionConfident: Boolean = false,
    val sectionAgeMs: Long = 0L,
    val abstainedReason: String = "",
    val transition: MusicTransitionV030 = MusicTransitionV030.NONE,
    val transitionProbability: Float = 0f,
    val transitionAgeMs: Long = 0L,
    val dropAnticipation: Float = 0f,
    val emotion: MusicEmotionV030 = MusicEmotionV030(),
    val instruments: MusicInstrumentsV030 = MusicInstrumentsV030(),
    /** Legibility of the state for the director; always an estimate. */
    val reason: String = "Analyse en cours",
)

/**
 * v0.30 — real-time Music Intelligence engine (Level A: no trained model, no source separation,
 * deterministic DSP features, control thread only).
 *
 * Improvements over v0.29:
 *  - 14 section labels including bridge, break, build-up, drop, climax, outro, instrumental and
 *    an explicit "transition d'ambiance" label, with softmax probabilities, hysteresis and an
 *    ABSTENTION mechanism: when the top-1 probability or its margin is too low, the state becomes
 *    UNKNOWN instead of forcing a label;
 *  - additional rhythm and style change transitions from tempo tracking and spectral-drift scores;
 *  - emotional vector (11 labels) with a separately computed confidence, deliberately low for
 *    labels that cannot be observed without key/pitch/timbre models;
 *  - instrument estimates where only voice, bass, percussion and electronic texture are flagged
 *    with modest confidence; synths/strings/guitars/pianos are explicitly "indéterminé";
 *  - temporal memory of 20 s with multi-window (0.6/2.4/8 s) cues and drop anticipation.
 *
 * Honest limits: these remain heuristics. No ground-truth accuracy is claimed; section and
 * emotion confidences are self-reported consistency scores, not calibrated probabilities.
 */
class MusicAnalysisEngineV030 {
    companion object {
        const val SILENCE_HOP_DB = -68f
        const val SILENCE_HOLD_MS = 600L
        const val RING = 512
        const val SOFTMAX_T = 0.18f
        const val SECTION_DWELL_MS = 1_200L
        const val DROP_DWELL_MS = 250L
        const val BREAK_DWELL_MS = 300L
        const val TRANSITION_HOLD_MS = 700L
        const val VOICE_FLOOR = 0.32f
        const val VOICE_CEIL = 0.45f
        const val UNKNOWN_DWELL_MS = 1_800L
        const val UNKNOWN_MIN_PROB = 0.24f
        const val UNKNOWN_MIN_MARGIN = 0.020f
        const val BACK_TO_UNKNOWN_MS = 2_000L
        const val TEMPO_CHANGE_MS = 1_200L
    }

    private class Tick(
        val t: Long, val rms: Float, val density: Float, val voice: Float, val bass: Float,
        val perc: Float, val energy: Float, val flux: Float, val centroid: Float,
        val tempo: Float, val tempoConf: Float, val flatness: Float, val highRatio: Float,
        val airRatio: Float, val crestDb: Float,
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
    private var flatLong = 0f
    private var instrChangeSm = 0f
    private var maxRmsShort = -90f
    private var maxRmsLong = -90f

    private var lastEventSerial = 0L
    private var lastDropAtMs = Long.MIN_VALUE / 4
    private var lastBreakAtMs = Long.MIN_VALUE / 4
    private var lastTransitionEventAtMs = Long.MIN_VALUE / 4

    private var section = MusicSectionV030.UNKNOWN
    private var sectionChangedAtMs = 0L
    private var candidate = MusicSectionV030.UNKNOWN
    private var candidateSinceMs = 0L
    private var unknownSinceMs = 0L
    private var weakSinceMs = -1L

    private var transition = MusicTransitionV030.NONE
    private var transitionAtMs = Long.MIN_VALUE / 4
    private var transitionProb = 0f
    private var wasBuilding = false
    private var voiceAboveSinceMs = -1L
    private var voiceBelowSinceMs = -1L

    // Tempo / style change tracking.
    private var tempoRef = 0f
    private var tempoRefUpdatedAtMs = 0L
    private var tempoShiftSinceMs = -1L
    private var lastStyleEventAtMs = Long.MIN_VALUE / 4

    var lastState: MusicStateV030 = MusicStateV030()
        private set

    fun reset() {
        ring.fill(null); head = 0; count = 0
        lastMs = -1L; firstUsableMs = -1L; quietMs = 0L
        voiceSm = 0f; voiceVar = 0f; densitySm = 0f; bassSm = 0f; percSm = 0f; energySm = 0f
        fluxSm = 0f; centroidLong = 0f; flatLong = 0f; instrChangeSm = 0f
        maxRmsShort = -90f; maxRmsLong = -90f
        lastEventSerial = 0L
        lastDropAtMs = Long.MIN_VALUE / 4; lastBreakAtMs = Long.MIN_VALUE / 4; lastTransitionEventAtMs = Long.MIN_VALUE / 4
        section = MusicSectionV030.UNKNOWN; sectionChangedAtMs = 0L
        candidate = MusicSectionV030.UNKNOWN; candidateSinceMs = 0L; unknownSinceMs = 0L; weakSinceMs = -1L
        transition = MusicTransitionV030.NONE; transitionAtMs = Long.MIN_VALUE / 4; transitionProb = 0f
        wasBuilding = false; voiceAboveSinceMs = -1L; voiceBelowSinceMs = -1L
        tempoRef = 0f; tempoRefUpdatedAtMs = 0L; tempoShiftSinceMs = -1L; lastStyleEventAtMs = Long.MIN_VALUE / 4
        lastState = MusicStateV030()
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

    private fun prior(engineSection: String, label: MusicSectionV030): Float {
        val s = engineSection.uppercase()
        if (s.isEmpty() || s == "UNKNOWN") return 0f
        val hit = when (label) {
            MusicSectionV030.INTRO -> s.contains("INTRO")
            MusicSectionV030.VERSE -> s.contains("VERSE")
            MusicSectionV030.PRECHORUS, MusicSectionV030.BUILD -> s.contains("BUILD")
            MusicSectionV030.CHORUS, MusicSectionV030.CLIMAX -> s.contains("CHORUS") || s.contains("CLIMAX")
            MusicSectionV030.BRIDGE -> s.contains("BRIDGE")
            MusicSectionV030.BREAK -> s.contains("BREAK")
            MusicSectionV030.OUTRO -> s.contains("OUTRO")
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
    ): MusicStateV030 {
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

        // ---------- instantaneous features (same definitions as v0.29 for continuity)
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
        if (count == 0) { centroidLong = m.spectralCentroidHz; flatLong = m.spectralFlatness } else {
            centroidLong += (m.spectralCentroidHz - centroidLong) * 0.02f
            flatLong += (m.spectralFlatness - flatLong) * 0.02f
        }
        val fluxRatio = fluxInst / max(m.fluxAverage, 0.01f)
        val centroidDelta = (abs(m.spectralCentroidHz - centroidLong) / 1500f).coerceIn(0f, 1f)
        val flatDelta = abs(m.spectralFlatness - flatLong).coerceIn(0f, 1f)
        val instrInst = (0.45f * ((fluxRatio - 1f) / 2.5f).coerceIn(0f, 1f) + 0.35f * centroidDelta + 0.20f * flatDelta).coerceIn(0f, 1f)
        instrChangeSm += (instrInst - instrChangeSm) * 0.12f

        push(Tick(nowMs, m.rmsDb, densitySm, voiceSm, bassSm, percSm, energySm, fluxInst, m.spectralCentroidHz,
            m.tempoBpm, m.tempoConfidence, m.spectralFlatness, m.highRatio, m.airRatio, m.crestDb))

        // ---------- windows (0.6 s, 2.4 s, 8 s, 20 s)
        val rmsShort = avg(nowMs, 0L, 600L) { it.rms }.let { if (it.isNaN()) m.rmsDb else it }
        val rmsMid = avg(nowMs, 600L, 2400L) { it.rms }.let { if (it.isNaN()) rmsShort else it }
        val rmsLong = avg(nowMs, 0L, 8000L) { it.rms }.let { if (it.isNaN()) rmsShort else it }
        val densityShort = avg(nowMs, 0L, 800L) { it.density }.let { if (it.isNaN()) densitySm else it }
        val densityLong = avg(nowMs, 0L, 8000L) { it.density }.let { if (it.isNaN()) densitySm else it }
        val voiceLong = avg(nowMs, 0L, 6000L) { it.voice }.let { if (it.isNaN()) voiceSm else it }
        val bassLong = avg(nowMs, 0L, 8000L) { it.bass }.let { if (it.isNaN()) bassSm else it }
        val rmsLong20 = avg(nowMs, 0L, 20000L) { it.rms }.let { if (it.isNaN()) rmsLong else it }
        val centroidAvg = avg(nowMs, 0L, 20000L) { it.centroid }.let { if (it.isNaN()) m.spectralCentroidHz else it }
        val flatAvg = avg(nowMs, 0L, 12000L) { it.flatness }.let { if (it.isNaN()) m.spectralFlatness else it }
        val tempoAvg = avg(nowMs, 0L, 6000L) { it.tempo }.let { if (it.isNaN()) 0f else it }
        val tempoConfAvg = avg(nowMs, 0L, 6000L) { it.tempoConf }.let { if (it.isNaN()) 0f else it }
        val eTrend = rmsShort - rmsLong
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

        // ---------- tempo / style change tracking
        if (m.tempoConfidence > 0.38f && m.tempoBpm in 45f..200f) {
            if (tempoRef <= 0f) { tempoRef = m.tempoBpm; tempoRefUpdatedAtMs = nowMs }
            val delta = abs(m.tempoBpm - tempoRef)
            if (delta >= 7f) {
                if (tempoShiftSinceMs < 0L) tempoShiftSinceMs = nowMs
            } else {
                tempoShiftSinceMs = -1L
                if (nowMs - tempoRefUpdatedAtMs > 4000L) { tempoRef += (m.tempoBpm - tempoRef) * 0.08f; tempoRefUpdatedAtMs = nowMs }
            }
        }
        val tempoShiftHeld = tempoShiftSinceMs > 0L && nowMs - tempoShiftSinceMs >= TEMPO_CHANGE_MS
        val styleDrift = (0.45f * instrChangeSm + 0.30f * ((abs(m.spectralCentroidHz - centroidAvg) / max(centroidAvg, 800f)) / 0.8f).coerceIn(0f, 1f) + 0.25f * abs(m.spectralFlatness - flatAvg)).coerceIn(0f, 1f)
        val changeScore = (0.45f * instrChangeSm + 0.30f * ((fluxRatio - 1.2f) / 2.0f).coerceIn(0f, 1f) + 0.25f * styleDrift).coerceIn(0f, 1f)

        // ---------- section scores (heuristic, 0..1) -> softmax probabilities
        val sinceChange = if (section == MusicSectionV030.UNKNOWN) settledMs else nowMs - sectionChangedAtMs
        val scores = FloatArray(MusicSectionV030.entries.size)
        scores[MusicSectionV030.UNKNOWN.ordinal] = 0.10f
        scores[MusicSectionV030.INTRO.ordinal] =
            if (settledMs < 14000L) 0.46f - 0.40f * (settledMs / 14000f) + 0.30f * (1f - E) + 0.20f * (1f - D) else 0.06f * (1f - E)
        scores[MusicSectionV030.VERSE.ordinal] = 0.42f * V + 0.30f * (1f - (abs(E - 0.55f) * 2.0f).coerceIn(0f, 1f)) + 0.18f * (1f - D) + 0.16f * prior(engineSection, MusicSectionV030.VERSE)
        scores[MusicSectionV030.PRECHORUS.ordinal] = 0.40f * ((eTrend - 0.5f) / 4f).coerceIn(0f, 1f) + 0.15f * ((D - 0.30f) / 0.40f).coerceIn(0f, 1f) + 0.30f * V + 0.15f * prior(engineSection, MusicSectionV030.PRECHORUS)
        scores[MusicSectionV030.CHORUS.ordinal] = 0.42f * E + 0.26f * D + 0.18f * V + 0.10f * (1f - (abs(eTrend) / 6f).coerceIn(0f, 1f)) + 0.14f * prior(engineSection, MusicSectionV030.CHORUS)
        scores[MusicSectionV030.BRIDGE.ordinal] = if (sinceChange > 8000L) 0.30f * (1f - (abs(E - 0.5f) * 2f).coerceIn(0f, 1f)) + 0.22f * (1f - 0.6f * V) + 0.20f * instrChangeSm + 0.28f * prior(engineSection, MusicSectionV030.BRIDGE) else 0.05f
        scores[MusicSectionV030.BREAK.ordinal] = 0.62f * ((-eTrend - 0.8f) / 3.5f).coerceIn(0f, 1f) + 0.20f * (1f - D) + (if (snap.inBreak) 0.40f else 0f) + 0.10f * (1f - V)
        scores[MusicSectionV030.BUILD.ordinal] = (if (rmsShort < -12f || settledMs < 12000L) 0.45f * ((eTrend - 0.8f) / 4f).coerceIn(0f, 1f) + 0.25f * ((trendRise - 0.3f) / 2f).coerceIn(0f, 1f) + 0.16f * ((dTrend + 0.05f) / 0.25f).coerceIn(0f, 1f) else 0f) + 0.14f * prior(engineSection, MusicSectionV030.BUILD)
        scores[MusicSectionV030.DROP.ordinal] = 0.55f * dropEnv + 0.25f * E + 0.12f * D + (if (snap.event == StageEvent.DROP) 0.15f else 0f)
        scores[MusicSectionV030.CLIMAX.ordinal] = if (settledMs > 12000L && rmsShort > maxRmsLong - 1.2f && rmsShort > -12f) 0.42f * ((rmsShort - (maxRmsLong - 1.6f)) / 1.6f).coerceIn(0f, 1f) + 0.30f * D + 0.16f * E + 0.12f * P else 0.04f
        scores[MusicSectionV030.OUTRO.ordinal] = if (settledMs > 25000L) 0.48f * ((-eTrend - 0.8f) / 4f).coerceIn(0f, 1f) + 0.22f * (1f - D) + 0.16f * (1f - V) else 0.04f
        scores[MusicSectionV030.INSTRUMENTAL.ordinal] = 0.55f * (1f - V) + 0.22f * E + 0.12f * D + (if (voiceLong < 0.30f) 0.11f else 0f)
        scores[MusicSectionV030.VOCAL.ordinal] = (0.58f * V + 0.18f * voiceStab + 0.12f * E + 0.12f * D - 0.06f).coerceAtLeast(0f)
        scores[MusicSectionV030.TRANSITION.ordinal] = 0.22f * instrChangeSm + 0.20f * changeScore + (if (tempoShiftHeld) 0.15f else 0f) + 0.04f
        var maxScore = -1e9f
        for (s in scores) if (s > maxScore) maxScore = s
        var sum = 0.0
        val probs = FloatArray(scores.size)
        for (i in scores.indices) { val e = exp(((scores[i] - maxScore) / SOFTMAX_T).toDouble()); probs[i] = e.toFloat(); sum += e }
        var top1 = 0; var top2 = 0
        for (i in probs.indices) probs[i] = (probs[i] / sum).toFloat()
        for (i in probs.indices) if (probs[i] > probs[top1]) top1 = i
        for (i in probs.indices) if (i != top1 && probs[i] > probs[top2]) top2 = i
        // UNKNOWN is never "selected" as a section label: it is an abstention state reached only
        // when the evidence is genuinely too weak or ambiguous for long enough.
        var bestIdx = top1
        if (MusicSectionV030.entries[bestIdx] == MusicSectionV030.UNKNOWN) {
            bestIdx = top2
            for (i in probs.indices) if (i != top1 && probs[i] > probs[bestIdx]) bestIdx = i
        }
        val top1Label = MusicSectionV030.entries[top1]
        val bestLabel = MusicSectionV030.entries[bestIdx]
        val topProbAll = probs[top1]
        val bestProb = probs[bestIdx]
        val secondIdx = if (bestIdx == top1) top2 else top1
        val margin = (bestProb - probs[secondIdx]).coerceAtLeast(0f)

        // ---------- section hysteresis + explicit abstention (UNKNOWN)
        val minProb = UNKNOWN_MIN_PROB
        val minMargin = UNKNOWN_MIN_MARGIN
        fun labelMargin(idx: Int): Float {
            var other = 0f
            for (i in probs.indices) if (i != idx && probs[i] > other) other = probs[i]
            return (probs[idx] - other).coerceAtLeast(0f)
        }
        var switched = false
        if (section == MusicSectionV030.UNKNOWN) {
            if (bestLabel != candidate) { candidate = bestLabel; candidateSinceMs = nowMs }
            val confidentNow = bestLabel != MusicSectionV030.UNKNOWN && bestProb >= minProb && margin >= minMargin
            if (settledMs >= 600L && confidentNow && nowMs - candidateSinceMs >= 450L) {
                section = bestLabel; sectionChangedAtMs = nowMs; candidate = section; candidateSinceMs = nowMs
                unknownSinceMs = 0L; weakSinceMs = -1L
            } else if (unknownSinceMs == 0L) unknownSinceMs = nowMs
        } else {
            val currentProb0 = probs[section.ordinal]
            val currentMargin0 = labelMargin(section.ordinal)
            val currentConf0 = currentProb0 >= minProb && currentMargin0 >= minMargin
            if (bestLabel != section) {
                if (bestLabel != candidate) { candidate = bestLabel; candidateSinceMs = nowMs }
                val dwell = when (bestLabel) {
                    MusicSectionV030.DROP -> DROP_DWELL_MS
                    MusicSectionV030.BREAK -> BREAK_DWELL_MS
                    else -> SECTION_DWELL_MS
                }
                val challengerConf = bestProb >= minProb && margin >= minMargin
                if (nowMs - candidateSinceMs >= dwell && bestProb > currentProb0 + 0.06f && bestProb >= 0.20f) {
                    section = bestLabel; sectionChangedAtMs = nowMs; candidate = section; candidateSinceMs = nowMs
                    switched = true; weakSinceMs = -1L
                } else if (!currentConf0 && !challengerConf) {
                    // Neither the current label nor the best challenger has enough support:
                    // after BACK_TO_UNKNOWN_MS the engine abstains instead of forcing a label.
                    if (weakSinceMs < 0L) weakSinceMs = nowMs
                    if (nowMs - weakSinceMs >= BACK_TO_UNKNOWN_MS) {
                        section = MusicSectionV030.UNKNOWN; sectionChangedAtMs = nowMs; candidate = bestLabel
                        candidateSinceMs = nowMs; unknownSinceMs = nowMs; weakSinceMs = -1L
                    }
                } else weakSinceMs = -1L
            } else {
                candidate = section; candidateSinceMs = nowMs
                if (currentConf0) weakSinceMs = -1L
                else {
                    if (weakSinceMs < 0L) weakSinceMs = nowMs
                    if (nowMs - weakSinceMs >= BACK_TO_UNKNOWN_MS) {
                        section = MusicSectionV030.UNKNOWN; sectionChangedAtMs = nowMs; candidate = bestLabel
                        candidateSinceMs = nowMs; unknownSinceMs = nowMs; weakSinceMs = -1L
                    }
                }
            }
        }
        val runner = MusicSectionV030.entries[top2].let { if (it == section) top1Label else it }
        val sectionProb = if (section == MusicSectionV030.UNKNOWN) 0f else probs[section.ordinal].coerceIn(0f, 1f)
        val sectionMargin = if (section == MusicSectionV030.UNKNOWN) 0f else ((probs[section.ordinal] - probs[top2]).coerceAtLeast(0f))
        val sectionConfident = section != MusicSectionV030.UNKNOWN && sectionProb >= UNKNOWN_MIN_PROB && sectionMargin >= UNKNOWN_MIN_MARGIN

        // ---------- transitions (one at a time, hysteresis, hold 0.7 s)
        val buildScore = 0.42f * ((eTrend - 1.2f) / 3.5f).coerceIn(0f, 1f) + 0.28f * ((trendRise - 0.3f) / 2f).coerceIn(0f, 1f) + 0.15f * (snap.risingForMs / 3000f).coerceIn(0f, 1f) + 0.15f * ((dTrend + 0.03f) / 0.2f).coerceIn(0f, 1f)
        val releaseScore = 0.55f * ((-eTrend - 1.2f) / 3.5f).coerceIn(0f, 1f) + 0.25f * (1f - V) * 0.5f + 0.20f * ((-dTrend + 0.03f) / 0.2f).coerceIn(0f, 1f)
        if (voiceSm > VOICE_CEIL) { if (voiceAboveSinceMs < 0L) voiceAboveSinceMs = nowMs; voiceBelowSinceMs = -1L } else if (voiceSm < VOICE_FLOOR) { if (voiceBelowSinceMs < 0L) voiceBelowSinceMs = nowMs; voiceAboveSinceMs = -1L }
        var raw = MusicTransitionV030.NONE; var rawProb = 0f
        when {
            dropEnv > 0.55f || (snap.event == StageEvent.DROP && snap.eventConfidence >= 0.6f) -> { raw = MusicTransitionV030.DROP; rawProb = (0.70f + 0.25f * dropEnv).coerceAtMost(0.95f) }
            (snap.inBreak && snap.breakForMs >= 350L) || breakEnv > 0.70f -> { raw = MusicTransitionV030.BREAK; rawProb = 0.72f + 0.18f * max(breakEnv, if (snap.inBreak) 1f else 0f) }
            buildScore > 0.50f && eTrend > 1.2f && trendRise > 0.25f -> { raw = MusicTransitionV030.BUILD_UP; rawProb = (0.60f + 0.35f * buildScore).coerceAtMost(0.95f) }
            tempoShiftHeld && styleDrift > 0.55f && changeScore > 0.50f -> { raw = MusicTransitionV030.STYLE_CHANGE; rawProb = (0.55f + 0.30f * styleDrift).coerceAtMost(0.85f) }
            tempoShiftHeld -> { raw = MusicTransitionV030.RHYTHM_CHANGE; rawProb = (0.55f + 0.25f * ((abs(tempoAvg - tempoRef) / 20f).coerceIn(0f, 1f))).coerceAtMost(0.85f) }
            (wasBuilding && eTrend < -1.5f && releaseScore > 0.35f) || (eTrend < -3.2f && releaseScore > 0.50f) -> { raw = MusicTransitionV030.RELEASE; rawProb = (0.55f + 0.3f * releaseScore).coerceAtMost(0.85f) }
            changeScore > 0.55f && abs(eTrend) < 2.5f && m.rmsDb > -40f -> { raw = MusicTransitionV030.LAYER_CHANGE; rawProb = (0.50f + 0.35f * changeScore).coerceAtMost(0.85f) }
            transition == MusicTransitionV030.NONE && voiceAboveSinceMs > 0 && nowMs - voiceAboveSinceMs >= 450L && voiceLong < 0.40f -> { raw = MusicTransitionV030.VOICE_IN; rawProb = 0.60f + 0.25f * V }
            transition == MusicTransitionV030.NONE && voiceBelowSinceMs > 0 && nowMs - voiceBelowSinceMs >= 600L && voiceLong > 0.50f -> { raw = MusicTransitionV030.VOICE_OUT; rawProb = 0.60f + 0.25f * (1f - V) }
        }
        val holdOver = nowMs - transitionAtMs >= TRANSITION_HOLD_MS
        if (raw != MusicTransitionV030.NONE) {
            val stronger = rawProb > transitionProb + 0.10f
            if (transition == MusicTransitionV030.NONE || (holdOver && (raw == transition || stronger))) {
                if (raw != transition) { transitionAtMs = nowMs }
                transition = raw; transitionProb = rawProb
                if (raw == MusicTransitionV030.RHYTHM_CHANGE || raw == MusicTransitionV030.STYLE_CHANGE) {
                    // Re-anchor the tempo reference so one change is not announced repeatedly.
                    if (tempoShiftHeld && nowMs - lastStyleEventAtMs >= 4000L) {
                        tempoRef = if (m.tempoBpm in 45f..200f) m.tempoBpm else tempoRef
                        lastStyleEventAtMs = nowMs; tempoShiftSinceMs = -1L
                    }
                }
            }
        } else if (transition != MusicTransitionV030.NONE && nowMs - transitionAtMs >= max(TRANSITION_HOLD_MS, 900L)) {
            transition = MusicTransitionV030.NONE; transitionProb = 0f
        }
        wasBuilding = transition == MusicTransitionV030.BUILD_UP || buildScore > 0.60f

        val calm = E < 0.34f && D < 0.45f && rmsShort < -27f
        val intense = E > 0.58f && (D > 0.42f || rmsShort > -15f)
        val chromaKnown = false // no key/pitch model is used (documented limit)
        val bright = (centroidAvg / 4200f).coerceIn(0f, 1f)
        val dark = 1f - bright
        val rising = ((trendRise + 0.3f) / 3.0f).coerceIn(0f, 1f)
        val energyEmo = E
        val tensionEmo = (0.55f * buildScore + 0.30f * ((1f - P) * 0.5f + 0.5f * (1f - abs(E - 0.5f) * 2f).coerceIn(0f, 1f)) + 0.15f * D).coerceIn(0f, 1f)
        val dramaticEmo = (0.40f * E + 0.25f * D + 0.20f * P + 0.15f * ((m.crestDb / 22f).coerceIn(0f, 1f))).coerceIn(0f, 1f)
        val suspenseEmo = ((1f - D) * 0.45f * (1f - abs(E - 0.42f) * 1.6f).coerceIn(0f, 1f) + 0.30f * instrChangeSm + 0.20f * rising * (1f - D)).coerceIn(0f, 1f)
        val euphoriaEmo = (0.38f * E + 0.24f * D + 0.18f * P + 0.20f * bright * (tempoConfAvg.coerceIn(0f, 1f))).coerceIn(0f, 1f)
        val aggressiveEmo = (0.38f * P + 0.28f * (m.spectralFlatness.coerceIn(0f, 1f)) + 0.20f * E + 0.14f * ((fluxRatio - 1f) / 2f).coerceIn(0f, 1f)).coerceIn(0f, 1f)
        val serenityEmo = ((1f - E) * 0.45f + (1f - P) * 0.25f + (1f - D) * 0.15f + 0.15f * (if (calm) 1f else 0f) - 0.25f * rising).coerceIn(0f, 1f)
        val melancholyEmo = ((1f - E) * 0.32f + (1f - P) * 0.20f + 0.24f * dark + 0.14f * voiceLong + 0.10f * (1f - bright)).coerceIn(0f, 1f)
        val dreamyEmo = ((1f - P) * 0.30f + 0.25f * (1f - abs(E - 0.45f) * 2f).coerceIn(0f, 1f) + 0.20f * (centroidAvg / 3000f).coerceIn(0f, 1f) + 0.25f * (1f - tempoConfAvg.coerceIn(0f, 1f) * 0.7f)).coerceIn(0f, 1f)
        val nostalgiaEmo = (0.55f * melancholyEmo + 0.25f * dark + 0.20f * voiceLong).coerceIn(0f, 1f)
        val emoValues = floatArrayOf(energyEmo, tensionEmo, melancholyEmo, euphoriaEmo, serenityEmo, suspenseEmo, dramaticEmo, nostalgiaEmo, dreamyEmo, aggressiveEmo, rising)
        var domIdx = 0
        for (i in emoValues.indices) if (emoValues[i] > emoValues[domIdx]) domIdx = i
        var second = 0f
        for (i in emoValues.indices) if (i != domIdx && emoValues[i] > second) second = emoValues[i]
        val emoLabels = EmotionLabelV030.entries
        val domConf = (0.22f + 0.28f * (emoValues[domIdx] - second).coerceAtLeast(0f) + 0.12f * (settledMs / 10000f).coerceIn(0f, 1f)).coerceIn(0.15f, 0.55f)
        val emoConf = (0.25f + 0.25f * (settledMs / 8000f).coerceIn(0f, 1f)).coerceIn(0.20f, 0.50f)
        val emoReason = if (!chromaKnown) "sans hauteur/mode : mélancolie, nostalgie et rêveuse restent peu fiables" else "heuristique"
        val emotion = MusicEmotionV030(
            energy = energyEmo, tension = tensionEmo, melancholy = melancholyEmo, euphoria = euphoriaEmo,
            serenity = serenityEmo, suspense = suspenseEmo, dramatic = dramaticEmo, nostalgia = nostalgiaEmo,
            dreamy = dreamyEmo, aggressive = aggressiveEmo, rising = rising,
            dominant = emoLabels[domIdx], dominantConfidence = domConf, confidence = emoConf, reason = emoReason,
        )

        // ---------- instrument estimates (honest: no source separation)
        val highTex = (0.45f * (m.highRatio / 0.45f).coerceIn(0f, 1f) + 0.35f * (m.airRatio / 0.30f).coerceIn(0f, 1f) + 0.20f * m.spectralFlatness.coerceIn(0f, 1f)).coerceIn(0f, 1f)
        val items = listOf(
            InstrumentEstimateV030("voice", "voix", V, if (voiceAnchor || V > 0.42f) (0.42f + 0.35f * voiceStab * V).coerceIn(0f, 0.75f) else (0.18f + 0.30f * V).coerceIn(0f, 0.40f), V > 0.40f || voiceAnchor, "bande 300–3400 Hz + stabilité de voix (estimation, pas de séparation)"),
            InstrumentEstimateV030("bass", "basses", bassSm, if (bassSm > 0.25f) (0.48f + 0.22f * bassSm).coerceIn(0f, 0.72f) else 0.26f, bassSm > 0.28f, "part d'énergie < 120 Hz + 250 Hz"),
            InstrumentEstimateV030("percussion", "percussions", P, (0.32f + 0.35f * m.tempoConfidence.coerceIn(0f, 1f) + 0.18f * P).coerceIn(0f, 0.75f), P > 0.36f || m.tempoConfidence > 0.4f, "transitoires + flux + confiance de tempo"),
            InstrumentEstimateV030("electronic", "textures électroniques", highTex, if (highTex > 0.40f) 0.34f + 0.10f * highTex else 0.22f, highTex > 0.42f, "aigus/air + platitude spectrale (indice seulement)"),
            InstrumentEstimateV030("synth", "synthétiseurs", 0.30f * highTex + 0.15f * D, 0.22f, false, "indéterminé : pas de séparation de sources"),
            InstrumentEstimateV030("strings", "cordes", 0.22f * V + 0.12f * (1f - P), 0.20f, false, "indéterminé : pas de séparation de sources"),
            InstrumentEstimateV030("guitar", "guitares", 0.20f * P + 0.15f * bright, 0.20f, false, "indéterminé : pas de séparation de sources"),
            InstrumentEstimateV030("piano", "pianos", 0.18f * (1f - P) + 0.15f * (1f - D) * (1f - V), 0.20f, false, "indéterminé : pas de séparation de sources"),
        )
        val instruments = MusicInstrumentsV030(items = items, density = D, superposition = (D * 0.65f + V * 0.20f + highTex * 0.15f).coerceIn(0f, 1f))

        val dropAnticipation = (buildScore * 0.7f + (if (section == MusicSectionV030.BUILD || section == MusicSectionV030.PRECHORUS) 0.25f else 0f) + 0.15f * rising).coerceIn(0f, 1f)
        val abstain = if (section == MusicSectionV030.UNKNOWN) "abstention : confiance insuffisante (p %.2f, marge %.2f)".format(java.util.Locale.ROOT, bestProb, margin) else ""
        val transLabel = if (transition == MusicTransitionV030.NONE) "" else " · ${transition.label} (${(transitionProb * 100).toInt()} %)"
        val reason = "Section %s (%d %%, 2e %s %d %%, marge %.2f) · énergie %.2f · densité %.2f · tempo %.0f BPM (%.0f %%) · émotion dominante : %s (%.0f %%)%s%s".format(
            java.util.Locale.ROOT, section.label, (sectionProb * 100).toInt(), runner.label, (probs[runner.ordinal] * 100).toInt(), sectionMargin,
            E, D, m.tempoBpm, m.tempoConfidence * 100f, emotion.dominant.label, emoConf * 100f, transLabel,
            if (abstain.isNotEmpty()) " · $abstain" else "",
        )
        val st = MusicStateV030(
            usable = true, silence = silence, settledMs = settledMs,
            energy = E, energyTrendDb = eTrend, density = D, densityTrend = dTrend,
            percussiveness = percSm, rhythmicStability = rhyStab,
            voicePresence = V, voiceStability = voiceStab,
            bassPresence = bassSm, bassTrend = bassSm - bassLong,
            instrumentationChange = instrChangeSm, changeScore = changeScore,
            tempoBpm = if (m.tempoConfidence > 0.15f) m.tempoBpm else tempoAvg,
            tempoConfidence = m.tempoConfidence,
            calm = calm, intense = intense,
            section = section, sectionProbability = sectionProb,
            runnerUp = runner, runnerUpProbability = probs[runner.ordinal], sectionMargin = sectionMargin,
            sectionConfident = sectionConfident,
            sectionAgeMs = if (section == MusicSectionV030.UNKNOWN) 0L else nowMs - sectionChangedAtMs,
            abstainedReason = abstain,
            transition = transition, transitionProbability = transitionProb,
            transitionAgeMs = if (transition == MusicTransitionV030.NONE) 0L else nowMs - transitionAtMs,
            dropAnticipation = dropAnticipation, emotion = emotion, instruments = instruments, reason = reason,
        )
        lastState = st
        return st
    }
}
