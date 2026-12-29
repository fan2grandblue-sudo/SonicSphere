package com.sonicsphere.core.stage

import com.sonicsphere.core.smart.AnalysisMetrics

/**
 * v0.25 — estimated focus element of the music (control thread only).
 *
 * Honest limit: SMART does NOT separate sources. These elements are priority estimates computed
 * from the existing analysis metrics (voice-band heuristic, sub/low energy, transient density,
 * presence band, stereo width, spectral flatness). They are never a source separation claim and
 * never identify an instrument: the focus engine only decides how much of a perspective change
 * is reasonable and which frequency band (level 2) may carry it.
 */
enum class FocusElement(val label: String) {
    NONE("Aucun élément dominant"),
    VOICE("Voix principale"),
    BASS("Basse / graves"),
    DRUMS("Batterie / percussions"),
    MELODY("Mélodie principale"),
    INSTRUMENTS("Instruments"),
    AMBIENCE("Ambiances instrumentales"),
}

/** Focus estimate for one control tick. [level] 1 = global, 2 = frequency-band focus allowed. */
data class FocusEstimate(
    val primary: FocusElement = FocusElement.NONE,
    val secondary: FocusElement = FocusElement.NONE,
    val confidence: Float = 0f,
    val level: Int = 1,
    val bandFocusAllowed: Boolean = false,
    val voice: Float = 0f,
    val bass: Float = 0f,
    val drums: Float = 0f,
    val melody: Float = 0f,
    val instruments: Float = 0f,
    val ambience: Float = 0f,
    val reason: String = "Analyse en cours",
)

/**
 * v0.25 Focus Engine — priority hierarchy (voice, melody, secondary instruments, drums, bass,
 * rhythmic elements, instrumental ambiences), adaptive and explainable.
 *
 * Level 1 (global): always available, used by every mode.
 * Level 2 (frequency bands): allowed only when the estimate is confident (>= 0.60) and the
 *   primary element is melodic / instrumental / rhythmic; the stage then moves only the band above
 *   [MusicSpatialStageV025.HIGH_SPLIT_HZ] (presence / air), never bass or low-mids. A band is not
 *   an instrument: the reason text always says "bande > 2,5 kHz", never an instrument name.
 * Level 3 (source separation): NOT implemented — see docs/FOCUS_ENGINE_V025.md (study only).
 *
 * The estimate is smoothed (EMA) with a confirmation hold (900 ms) so a single beat or syllable
 * never flips the focus.
 */
class FocusEngineV025 {
    companion object {
        const val HOLD_MS = 900L
        const val FIRST_HOLD_MS = 350L
        const val EMA = 0.14f
        const val BAND_FOCUS_CONFIDENCE = 0.60f
        const val MIN_PRIMARY_SCORE = 0.30f
        private val ORDER = arrayOf(
            FocusElement.VOICE, FocusElement.MELODY, FocusElement.INSTRUMENTS,
            FocusElement.DRUMS, FocusElement.BASS, FocusElement.AMBIENCE,
        )
    }

    private val smoothed = FloatArray(FocusElement.entries.size)
    private val raw = FloatArray(FocusElement.entries.size)
    private var ticks = 0
    private var current = FocusElement.NONE
    private var candidate = FocusElement.NONE
    private var candidateSinceMs = 0L
    private var lastConfidence = 0f
    private var lastReason = "Analyse en cours"

    var last: FocusEstimate = FocusEstimate()
        private set

    fun reset() {
        smoothed.fill(0f)
        ticks = 0
        current = FocusElement.NONE
        candidate = FocusElement.NONE
        candidateSinceMs = 0L
        lastConfidence = 0f
        lastReason = "Analyse en cours"
        last = FocusEstimate()
    }

    fun update(m: AnalysisMetrics, ctx: MusicalContextV024, voiceAnchor: Boolean, nowMs: Long): FocusEstimate {
        if (!m.valid || m.silenceMs > 1_200L) {
            // Silence / pause: keep the last estimate, lose confidence, claim nothing new.
            last = last.copy(
                confidence = last.confidence * 0.85f,
                reason = "Silence ou pause : aucune priorité de focus (confiance en baisse)",
            )
            return last
        }
        val voiceEv = if (voiceAnchor || ctx.voice) 1f else 0f
        val v = (0.55f * m.voiceScore.coerceIn(0f, 1f) + 0.45f * voiceEv).coerceIn(0f, 1f)
        val bass = (0.60f * (m.subBassRatio / 0.30f).coerceIn(0f, 1f) + 0.55f * (m.lowRatio / 0.45f).coerceIn(0f, 1f)).coerceIn(0f, 1f)
        val drums = (0.60f * ((m.percussiveness - 0.20f) / 0.45f).coerceIn(0f, 1f) +
            0.40f * ((m.onsetRateHz - 0.40f) / 2.40f).coerceIn(0f, 1f)).coerceIn(0f, 1f)
        val tonal = (1f - m.spectralFlatness.coerceIn(0f, 1f)).coerceIn(0f, 1f)
        val melody = ((0.40f * ((m.presenceRatio - 0.05f) / 0.16f).coerceIn(0f, 1f) +
            0.35f * tonal +
            0.25f * ((m.midRatio - 0.30f) / 0.35f).coerceIn(0f, 1f)) * (1f - 0.55f * v)).coerceIn(0f, 1f)
        val energy = ((m.rmsDb + 45f) / 30f).coerceIn(0f, 1f)
        val instruments = ((0.45f * energy +
            0.35f * ((m.midRatio + m.highRatio - 0.40f) / 0.40f).coerceIn(0f, 1f) +
            0.20f * tonal) * (1f - 0.40f * v) * (1f - 0.35f * drums)).coerceIn(0f, 1f)
        val ambience = ((0.45f * ((m.sideMidRatio - 0.45f) / 0.60f).coerceIn(0f, 1f) +
            0.35f * ((m.airRatio - 0.01f) / 0.06f).coerceIn(0f, 1f) +
            0.25f * (1f - ((m.percussiveness - 0.20f) / 0.50f).coerceIn(0f, 1f))) *
            (0.55f + 0.45f * if (ctx.calm) 1f else 0f)).coerceIn(0f, 1f)
        // Indexed by enum ordinal (NONE, VOICE, BASS, DRUMS, MELODY, INSTRUMENTS, AMBIENCE).
        raw[FocusElement.NONE.ordinal] = 0f
        raw[FocusElement.VOICE.ordinal] = v
        raw[FocusElement.BASS.ordinal] = bass
        raw[FocusElement.DRUMS.ordinal] = drums
        raw[FocusElement.MELODY.ordinal] = melody
        raw[FocusElement.INSTRUMENTS.ordinal] = instruments
        raw[FocusElement.AMBIENCE.ordinal] = ambience
        ticks++
        if (ticks == 1) {
            for (i in 1 until smoothed.size) smoothed[i] = raw[i]
        } else {
            for (i in 1 until smoothed.size) smoothed[i] += (raw[i] - smoothed[i]) * EMA
        }

        var best = FocusElement.NONE
        var bestScore = 0f
        var second = FocusElement.NONE
        var secondScore = 0f
        for (e in ORDER) {
            val sc = smoothed[e.ordinal]
            if (sc > bestScore) {
                second = best; secondScore = bestScore; best = e; bestScore = sc
            } else if (sc > secondScore) {
                second = e; secondScore = sc
            }
        }
        lastConfidence = if (bestScore < MIN_PRIMARY_SCORE) 0f else
            (0.34f + 0.36f * bestScore + 1.50f * (bestScore - secondScore)).coerceIn(0f, 1f)

        // Hysteresis: a new primary element must hold before it replaces the current one.
        val proposed = if (bestScore < MIN_PRIMARY_SCORE || lastConfidence < 0.32f) FocusElement.NONE else best
        if (proposed != current) {
            if (proposed != candidate) {
                candidate = proposed
                candidateSinceMs = nowMs
            }
            val hold = if (current == FocusElement.NONE) FIRST_HOLD_MS else HOLD_MS
            if (nowMs - candidateSinceMs >= hold) {
                current = proposed
                candidateSinceMs = nowMs
            }
        } else {
            candidate = current
        }

        // Voice protection is absolute: under a sung voice the band focus is never allowed.
        val bandAllowed = current != FocusElement.NONE && current != FocusElement.VOICE &&
            lastConfidence >= BAND_FOCUS_CONFIDENCE && v < 0.55f
        val level = if (bandAllowed) 2 else 1
        lastReason = "voix %.2f · mélodie %.2f · instr %.2f · perc %.2f · basse %.2f · ambre %.2f → %s (%.2f, %s)".format(
            smoothed[FocusElement.VOICE.ordinal], smoothed[FocusElement.MELODY.ordinal],
            smoothed[FocusElement.INSTRUMENTS.ordinal], smoothed[FocusElement.DRUMS.ordinal],
            smoothed[FocusElement.BASS.ordinal], smoothed[FocusElement.AMBIENCE.ordinal],
            current.label, lastConfidence, if (bandAllowed) "niveau 2 : bande > 2,5 kHz" else "niveau 1 : global",
        )
        last = FocusEstimate(
            primary = current,
            secondary = if (second == current) FocusElement.NONE else second,
            confidence = lastConfidence,
            level = level,
            bandFocusAllowed = bandAllowed,
            voice = smoothed[FocusElement.VOICE.ordinal],
            bass = smoothed[FocusElement.BASS.ordinal],
            drums = smoothed[FocusElement.DRUMS.ordinal],
            melody = smoothed[FocusElement.MELODY.ordinal],
            instruments = smoothed[FocusElement.INSTRUMENTS.ordinal],
            ambience = smoothed[FocusElement.AMBIENCE.ordinal],
            reason = lastReason,
        )
        return last
    }
}
