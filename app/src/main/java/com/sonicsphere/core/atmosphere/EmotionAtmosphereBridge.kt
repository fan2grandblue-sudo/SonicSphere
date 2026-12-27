package com.sonicsphere.core.atmosphere

import com.sonicsphere.core.musicai.MusicEmotionAnalysis
import com.sonicsphere.core.smart.AnalysisMetrics
import com.sonicsphere.core.smart.Atmosphere
import com.sonicsphere.core.smart.AtmosphereHypothesis
import kotlin.math.roundToInt

/**
 * Bridge from the real local model (CLAP2-M + emotion42) to SMART Artistic Atmosphere (v0.16).
 *
 * Honesty rules:
 *  - the model predicts 40 emotions + Arousal + Valence. Mapping those 40 names onto the 7 SMART
 *    `Atmosphere` hypotheses is a Sonic Sphere correspondence table, NOT a model prediction;
 *  - when no fresh, valid model result exists, the cue carries NaN valence/arousal and confidence 0:
 *    the atmosphere director then abstains (it never falls back to a DSP heuristic);
 *  - the model result is never applied to audio directly: it feeds [AtmosphereCue] → [AtmosphereConductor]
 *    whose plan is exposed for review only (not wired to the mixer in v0.16).
 */
object EmotionAtmosphereBridge {

    /** Correspondence table: emotion42 head name -> SMART atmosphere hypothesis. */
    private val BY_NAME: Map<String, Atmosphere> = mapOf(
        "Affection" to Atmosphere.WARM,
        "Amusement" to Atmosphere.PLAYFUL,
        "Anger" to Atmosphere.INTENSE,
        "Astonishment / Surprise" to Atmosphere.PLAYFUL,
        "Awe" to Atmosphere.EXPANSIVE,
        "Bitterness" to Atmosphere.INTIMATE,
        "Concentration" to Atmosphere.CONTEMPLATIVE,
        "Confusion" to Atmosphere.CONTEMPLATIVE,
        "Contemplation" to Atmosphere.CONTEMPLATIVE,
        "Contempt" to Atmosphere.INTENSE,
        "Contentment" to Atmosphere.WARM,
        "Disappointment" to Atmosphere.INTIMATE,
        "Disgust" to Atmosphere.INTENSE,
        "Distress" to Atmosphere.INTIMATE,
        "Doubt" to Atmosphere.CONTEMPLATIVE,
        "Elation" to Atmosphere.PLAYFUL,
        "Embarrassment" to Atmosphere.INTIMATE,
        "Emotional Numbness" to Atmosphere.CONTEMPLATIVE,
        "Fatigue / Exhaustion" to Atmosphere.CONTEMPLATIVE,
        "Fear" to Atmosphere.INTENSE,
        "Helplessness" to Atmosphere.INTIMATE,
        "Hope / Enthusiasm" to Atmosphere.EXPANSIVE,
        "Impatience / Irritability" to Atmosphere.INTENSE,
        "Infatuation" to Atmosphere.WARM,
        "Interest" to Atmosphere.AERIAL,
        "Altered States" to Atmosphere.AERIAL,
        "Jealousy / Envy" to Atmosphere.INTENSE,
        "Longing" to Atmosphere.INTIMATE,
        "Malevolence / Malice" to Atmosphere.INTENSE,
        "Pain" to Atmosphere.INTENSE,
        "Pleasure / Ecstasy" to Atmosphere.PLAYFUL,
        "Pride" to Atmosphere.EXPANSIVE,
        "Relief" to Atmosphere.WARM,
        "Sadness" to Atmosphere.INTIMATE,
        "Sexual Lust" to Atmosphere.WARM,
        "Shame" to Atmosphere.INTIMATE,
        "Sourness" to Atmosphere.INTENSE,
        "Teasing" to Atmosphere.PLAYFUL,
        "Gratitude" to Atmosphere.WARM,
        "Triumph" to Atmosphere.EXPANSIVE,
    )

    /** Name of the mapping used in docs / UI. */
    const val MAPPING_LABEL = "Table de correspondance Sonic Sphere (40 émotions → 7 atmosphères), non prédite par le modèle"

    /**
     * Bounded additive hypotheses for [com.sonicsphere.core.smart.MusicalUnderstandingEngine.estimate].
     * For each atmosphere: mean normalised score (0..1) of the mapped emotions, scaled by model confidence.
     * Empty when [analysis] is null or invalid (no hypothesis without a real prediction).
     */
    fun hypotheses(analysis: MusicEmotionAnalysis?): List<AtmosphereHypothesis> {
        if (analysis == null || !analysis.valid) return emptyList()
        val sum = FloatArray(Atmosphere.entries.size)
        val count = IntArray(Atmosphere.entries.size)
        for (m in analysis.moods) {
            val atmo = BY_NAME[m.name] ?: continue
            sum[atmo.ordinal] += m.normalized.coerceIn(0f, 1f)
            count[atmo.ordinal]++
        }
        val conf = analysis.confidence.coerceIn(0f, 1f)
        val out = ArrayList<AtmosphereHypothesis>(3)
        for (a in Atmosphere.entries) {
            if (a == Atmosphere.UNKNOWN || count[a.ordinal] == 0) continue
            val p = (sum[a.ordinal] / count[a.ordinal]) * (0.5f + 0.5f * conf)
            if (p >= 0.08f) out.add(AtmosphereHypothesis(a, p.coerceIn(0f, 1f)))
        }
        out.sortByDescending { it.probability }
        return out.take(3)
    }

    /**
     * Builds the [AtmosphereCue] handed to the atmosphere director. Uses ONLY the real model result
     * for valence/arousal/confidence; DSP metrics only bring energy, silence/clipping flags and the
     * voice anchor.
     */
    fun cue(
        m: AnalysisMetrics,
        emotion: MusicEmotionAnalysis?,
        voiceAnchor: Boolean,
        section: String,
        nowMs: Long,
    ): AtmosphereCue {
        val silent = m.silenceMs >= 1500L || m.rmsDb < -55f
        val clipping = m.clipping || m.peak >= 0.999f
        val energy = ((m.rmsDb + 42f) / 32f).coerceIn(0f, 1f)
        val em = if (emotion != null && emotion.valid) emotion else null
        return AtmosphereCue(
            valence = if (em != null) em.valence else Float.NaN,
            arousal = if (em != null) em.arousal else Float.NaN,
            energy = energy,
            confidence = if (em != null) em.confidence else 0f,
            atmosphere = if (em != null) (em.dominantMood ?: "UNKNOWN") else "UNKNOWN",
            transition = em != null && em.transition,
            section = section,
            silence = silent,
            clipping = clipping,
            voiceAnchor = voiceAnchor,
            timestampMs = nowMs,
        )
    }

    /** Human-readable percentage for a 0..1 value (UI helper). */
    fun percent(v: Float): Int = (v.coerceIn(0f, 1f) * 100f).roundToInt()
}
