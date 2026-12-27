package com.sonicsphere.core.smart

import com.sonicsphere.core.dsp.DspMath
import com.sonicsphere.core.engine.EffectType
import com.sonicsphere.core.engine.LayerConfig
import com.sonicsphere.core.musicai.MusicEmotionAnalysis
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

/** Gate used for layer hysteresis (on/off thresholds): (key, value, onThreshold, offThreshold). */
typealias ArtisticLayerGate = (key: String, value: Float, onThreshold: Float, offThreshold: Float) -> Boolean

/**
 * Musical atmospheres the director may hypothesise. These are NEVER objective truths: each one
 * is a probabilistic hypothesis with a confidence and an uncertainty.
 */
enum class Atmosphere(val label: String) {
    CONTEMPLATIVE("Contemplative"),
    INTIMATE("Intime"),
    AERIAL("Aérienne"),
    EXPANSIVE("Ample / expansive"),
    INTENSE("Intense"),
    WARM("Chaleureuse"),
    PLAYFUL("Joueuse"),
    UNKNOWN("Indéterminée"),
}

data class AtmosphereHypothesis(val atmosphere: Atmosphere, val probability: Float)

/**
 * Result of the probabilistic musical understanding (Level B).
 *
 * v0.9 ships NO embedded machine-learning model: [aiModel] is explicitly null and [estimator]
 * says so. Levels A (continuous DSP analysis) and B (probabilistic estimate built from the
 * measured features and temporal memory) are real and deterministic; the ML model slot is a
 * prepared extension point ([AiMusicModel]) left disabled.
 */
data class MusicalUnderstanding(
    val hypotheses: List<AtmosphereHypothesis>,
    val confidence: Float,
    val uncertainty: Float,
    val valid: Boolean,
    val summary: String,
    val aiModel: String? = null,
    val estimator: String = ESTIMATOR_LABEL,
) {
    val top: AtmosphereHypothesis get() = hypotheses.firstOrNull() ?: AtmosphereHypothesis(Atmosphere.UNKNOWN, 1f)

    companion object {
        const val ESTIMATOR_LABEL = "Analyse DSP probabiliste locale (aucun modèle ML embarqué)"
        const val MAX_CONFIDENCE = 0.78f

        val INVALID = MusicalUnderstanding(
            hypotheses = listOf(AtmosphereHypothesis(Atmosphere.UNKNOWN, 1f)),
            confidence = 0f,
            uncertainty = 1f,
            valid = false,
            summary = "Analyse insuffisante",
        )
    }
}

/**
 * Extension point for a future compact on-device model (TFLite/LiteRT or ONNX Runtime Mobile).
 * Deliberately NOT implemented in v0.9: no model met the size, licence and reliability criteria.
 * Any implementation must run off the audio thread and return hypotheses with confidences.
 */
interface AiMusicModel {
    val name: String
    val version: String
    fun isAvailable(): Boolean = false
    /**
     * Real inference. [audio] is a 16 kHz mono float waveform (range -1..1) covering ~0.975 s when
     * available; an empty array means "no audio available" and the model must return no hypotheses
     * rather than inventing any. Runs off the audio thread (called from AiAnalysisHost's worker).
     */
    fun infer(audio: FloatArray = FloatArray(0), sampleRate: Int = 16000,
              features: AnalysisMetrics, memory: MemorySnapshot, section: SectionType): List<AtmosphereHypothesis> = emptyList()
}

/**
 * Level B — probabilistic musical understanding from real DSP features and temporal memory.
 * Never returns a probability above [MusicalUnderstanding.MAX_CONFIDENCE], and reports the
 * normalised entropy as uncertainty.
 */
object MusicalUnderstandingEngine {
    private const val TEMPER = 0.70f
    private const val FLOOR_MIX = 0.30f
    /** Sharpens the logits so clear musical evidence yields a decisive (still bounded) hypothesis. */
    private const val SHARPNESS = 1.8f
    private val ORDER = listOf(
        Atmosphere.CONTEMPLATIVE, Atmosphere.INTIMATE, Atmosphere.AERIAL,
        Atmosphere.EXPANSIVE, Atmosphere.INTENSE, Atmosphere.WARM, Atmosphere.PLAYFUL,
    )

    fun estimate(
        m: AnalysisMetrics,
        mem: MemorySnapshot,
        section: SectionType,
        model: AiMusicModel? = null,
        aiHypotheses: List<AtmosphereHypothesis> = emptyList(),
        aiLabel: String? = null,
        /** v0.16: bounded hypotheses mapped from the real local model (CLAP2-M + emotion42). */
        emotionHypotheses: List<AtmosphereHypothesis> = emptyList(),
        emotionLabel: String? = null,
    ): MusicalUnderstanding {
        if (!m.valid) return MusicalUnderstanding.INVALID
        if (m.silenceMs >= 1500L || m.rmsDb < -55f) {
            return MusicalUnderstanding(
                hypotheses = listOf(AtmosphereHypothesis(Atmosphere.UNKNOWN, 1f)),
                confidence = 0.15f,
                uncertainty = 1f,
                valid = false,
                summary = "Silence ou pause : aucune hypothèse d'atmosphère",
            )
        }
        val energy = clamp01((m.rmsDb + 42f) / 32f)
        val dynamics = clamp01(m.dynamicSpreadDb / 14f)
        val calm = 1f - energy
        val flux = clamp01(m.fluxAverage / 0.12f)
        val brightness = clamp01(0.55f * clamp01(m.airRatio / 0.12f) + 0.45f * clamp01(m.spectralCentroidHz / 3500f))
        val bass = clamp01(m.lowRatio / 0.5f)
        val side = clamp01(m.sideMidRatio / 0.6f)
        val perc = clamp01(m.percussiveness)
        val tempo = clamp01(m.tempoConfidence)
        val voice = clamp01(m.voiceScore)
        val density = clamp01(m.midRatio + m.highRatio)
        val tension = clamp01(mem.tension)
        val novelty = clamp01(mem.novelty)
        val rising = DspMath.clamp(mem.energyTrendDb / 6f, -1f, 1f)
        val introBreak = section == SectionType.INTRO || section == SectionType.BREAK || section == SectionType.OUTRO
        val buildClimax = section == SectionType.BUILD || section == SectionType.CLIMAX
        val verse = section == SectionType.VERSE
        val chorus = section == SectionType.CHORUS
        val secConf = clamp01(mem.let { if (it.ready) 0.25f else 0f }) // sections only slightly trusted here

        val logits = LinkedHashMap<Atmosphere, Float>()
        logits[Atmosphere.CONTEMPLATIVE] =
            0.90f * calm + 0.80f * (1f - flux) + 0.50f * dynamics + 0.40f * (1f - perc) -
                0.50f * brightness - 0.40f * energy - 0.30f * abs(rising) + 0.20f * (1f - side) +
                (if (introBreak) 0.35f else 0f) + (if (verse) 0.15f else 0f) + 0.10f
        logits[Atmosphere.INTIMATE] =
            1.30f * voice + 0.50f * calm + 0.50f * (1f - side) + 0.30f * (1f - brightness) -
                0.60f * perc - 0.40f * novelty - 0.20f * energy + (if (verse) 0.45f * (0.4f + 0.6f * secConf * 4f) else 0f) +
                (if (chorus) -0.20f else 0f) - 0.30f
        logits[Atmosphere.AERIAL] =
            1.20f * brightness + 0.60f * (1f - bass) + 0.50f * (1f - perc) + 0.40f * side +
                0.30f * calm - 0.35f * energy - 0.20f * density * energy + (if (introBreak) 0.25f else 0f) - 0.20f
        logits[Atmosphere.EXPANSIVE] =
            0.80f * dynamics + 0.60f * energy + 1.00f * tension + 0.70f * maxOf(rising, 0f) + 0.40f * side +
                (if (buildClimax) 0.50f else 0f) + (if (chorus) 0.20f else 0f) - 0.30f * voice - 0.20f * perc
        logits[Atmosphere.INTENSE] =
            1.10f * energy + 0.90f * perc + 0.50f * tempo + 0.40f * novelty + 0.30f * flux -
                1.00f * (1f - energy) + (if (section == SectionType.CLIMAX) 0.40f else 0f) - 0.15f
        logits[Atmosphere.WARM] =
            0.70f * bass + 0.50f * (1f - brightness) + 0.40f * (1f - perc) + 0.30f * calm +
                0.30f * (1f - side) - 0.40f * novelty - 0.35f * abs(rising) - 0.30f
        logits[Atmosphere.PLAYFUL] =
            0.80f * perc + 0.70f * tempo + 0.60f * novelty + 0.40f * flux + 0.30f * energy +
                (if (chorus) 0.30f else 0f) - 0.45f

        // Optional ML models: kept strictly additive and bounded so a model can never dominate silently.
        val modelLabels = ArrayList<String>(2)
        if (model != null && model.isAvailable()) {
            val extra = runCatching { model.infer(FloatArray(0), 0, m, mem, section) }.getOrDefault(emptyList())
            for (h in extra) if (h.atmosphere in logits) logits[h.atmosphere] = logits.getValue(h.atmosphere) + 1.0f * clamp01(h.probability)
            modelLabels.add("${model.name} ${model.version}")
        }
        // v0.10: hypotheses already produced asynchronously by AiAnalysisHost (YAMNet tags).
        val asyncExtra = aiHypotheses.filter { it.atmosphere in logits && it.probability.isFinite() }
        for (h in asyncExtra) logits[h.atmosphere] = logits.getValue(h.atmosphere) + 1.0f * clamp01(h.probability)
        if (asyncExtra.isNotEmpty() && !aiLabel.isNullOrBlank()) modelLabels.add(aiLabel)
        // v0.16: hypotheses mapped from the real local music-emotion model (bounded weight 0.75).
        val mlExtra = emotionHypotheses.filter { it.atmosphere in logits && it.probability.isFinite() }
        for (h in mlExtra) logits[h.atmosphere] = logits.getValue(h.atmosphere) + 0.75f * clamp01(h.probability)
        if (mlExtra.isNotEmpty() && !emotionLabel.isNullOrBlank()) modelLabels.add(emotionLabel)
        val modelName: String? = if (modelLabels.isEmpty()) null else modelLabels.joinToString(" + ")

        val probs = softmax(ORDER, logits)
        // Tempering guarantees every hypothesis keeps a floor and the max stays well below certainty.
        val hypotheses = ORDER.map { a ->
            AtmosphereHypothesis(a, TEMPER * probs.getValue(a) + FLOOR_MIX / ORDER.size)
        }.sortedByDescending { it.probability }
        val top = hypotheses.first()
        val entropy = -hypotheses.sumOf { (it.probability * ln(it.probability.coerceAtLeast(1e-6f))).toDouble() }.toFloat()
        val normUncertainty = clamp01(entropy / ln(ORDER.size.toFloat()))
        val evidence = clamp01(0.55f + 0.45f * (mem.samples / 24f))
        val confidence = (top.probability * evidence).coerceIn(0f, MusicalUnderstanding.MAX_CONFIDENCE)
        val uncertainty = clamp01(maxOf(normUncertainty, 1f - confidence))
        val top3 = hypotheses.take(3).joinToString(", ") { "${it.atmosphere.label} ${(it.probability * 100).roundToInt()} %" }
        return MusicalUnderstanding(
            hypotheses = hypotheses,
            confidence = confidence,
            uncertainty = uncertainty,
            valid = true,
            summary = "Hypothèses : $top3",
            aiModel = modelName,
            estimator = if (modelName != null) "Analyse hybride locale ($modelName + DSP probabiliste)" else MusicalUnderstanding.ESTIMATOR_LABEL,
        )
    }

    private fun clamp01(v: Float): Float = if (v.isNaN()) 0f else v.coerceIn(0f, 1f)

    private fun softmax(keys: List<Atmosphere>, logits: Map<Atmosphere, Float>): Map<Atmosphere, Float> {
        var maxLogit = Float.NEGATIVE_INFINITY
        for (k in keys) { val v = logits[k] ?: 0f; if (v > maxLogit) maxLogit = v }
        var sum = 0f
        val exps = FloatArray(keys.size)
        for (i in keys.indices) {
            val v = logits[keys[i]] ?: 0f
            val e = exp((SHARPNESS * (v - maxLogit)).toDouble()).toFloat()
            exps[i] = e
            sum += e
        }
        val out = HashMap<Atmosphere, Float>(keys.size * 2)
        for (i in keys.indices) out[keys[i]] = if (sum > 0f) exps[i] / sum else 1f / keys.size
        return out
    }
}

/**
 * Sound intention produced by [ArtisticDirector]. Targets are normalised 0..1 (distance/proximity,
 * depth, width, diffusion, ambience, envelopment, relief, textures, dynamics, motion) plus a slow
 * motion speed in Hz. [active] is false when the director deliberately does nothing new.
 * [layers] is the concrete combination of DSP effects built for the smoothed intention.
 */
data class ArtisticIntent(
    val atmosphere: Atmosphere = Atmosphere.UNKNOWN,
    val probability: Float = 0f,
    val confidence: Float = 0f,
    val uncertainty: Float = 1f,
    /** Top probabilistic atmosphere hypotheses (never certainties; empty before the first analysis). */
    val hypotheses: List<AtmosphereHypothesis> = emptyList(),
    val proximity: Float = 0f,
    val depth: Float = 0f,
    val width: Float = 0f,
    val diffusion: Float = 0f,
    val ambience: Float = 0f,
    val envelopment: Float = 0f,
    val relief: Float = 0f,
    val textureAir: Float = 0f,
    val textureWarmth: Float = 0f,
    val dynamics: Float = 0f,
    /** v0.10: look-ahead intensity for rising passages (bounded 0..1, smoothed like other targets). */
    val anticipation: Float = 0f,
    val motion: Float = 0f,
    val motionSpeedHz: Float = 0f,
    val transitionMs: Int = 8000,
    val active: Boolean = false,
    val silent: Boolean = false,
    val clipping: Boolean = false,
    val voiceAnchor: Boolean = false,
    val held: Boolean = false,
    val aiAvailable: Boolean = false,
    val estimator: String = MusicalUnderstanding.ESTIMATOR_LABEL,
    // v0.16: real local model result carried for the UI / atmosphere bridge (NaN / null when absent).
    val emotionValence: Float = Float.NaN,
    val emotionArousal: Float = Float.NaN,
    val emotionMood: String? = null,
    val emotionConfidence: Float = 0f,
    val reason: String = "Direction artistique en veille",
    val layers: List<LayerConfig> = emptyList(),
) {
    companion object {
        val NEUTRAL = ArtisticIntent()
    }
}

/**
 * Level C — ArtisticDirector: turns analysis + probabilistic understanding into a sound intention
 * and a combination of DSP effect layers. It is NOT bound to presets: no profile layers are used
 * for SMART Immersive, only the bounded layers built here. Pure, deterministic, JVM-testable.
 */
object ArtisticDirector {

    /** Safety caps, also asserted by the DSP audit tests. */
    const val MAX_SPATIAL_MIX = 0.85f
    const val MAX_REVERB_MIX = 0.10f
    const val MAX_ENVELOP_MIX = 0.32f
    const val MAX_MOTION_MIX = 0.18f
    const val MAX_MOTION_SPEED_HZ = 0.10f
    const val MAX_VOICE_PRESENCE_DB = 2.4f
    const val MAX_AIR_DB = 3.0f
    const val MAX_WARMTH_DB = 3.0f

    /**
     * Raw (unsmoothed) intention. [intervene] comes from the SmartDirector "do nothing new" policy;
     * personality scales the amplitude and forbids theatrical effects in Balanced mode.
     */
    fun compose(
        m: AnalysisMetrics,
        mem: MemorySnapshot,
        section: SectionType,
        understanding: MusicalUnderstanding,
        personality: SmartPersonality,
        voiceAnchor: Boolean,
        intervene: Boolean,
        /** v0.16: real local model result (CLAP2-M + emotion42); null keeps the v0.15 behaviour. */
        emotion: MusicEmotionAnalysis? = null,
    ): ArtisticIntent {
        val emInput = if (emotion != null && emotion.valid) emotion else null
        if (!understanding.valid || !m.valid) {
            return ArtisticIntent(
                atmosphere = Atmosphere.UNKNOWN,
                confidence = 0f,
                uncertainty = 1f,
                hypotheses = understanding.hypotheses.take(4),
                silent = m.valid && (m.silenceMs >= 1500L || m.rmsDb < -55f),
                voiceAnchor = voiceAnchor,
                active = false,
                reason = "Analyse indisponible : intention précédente conservée",
                estimator = understanding.estimator,
                aiAvailable = understanding.aiModel != null,
                emotionValence = if (emInput != null) emInput.valence else Float.NaN,
                emotionArousal = if (emInput != null) emInput.arousal else Float.NaN,
                emotionMood = emInput?.dominantMood,
                emotionConfidence = emInput?.confidence ?: 0f,
            )
        }
        val p = understanding.top.probability
        val atmo = understanding.top.atmosphere
        val silent = m.silenceMs >= 1500L || m.rmsDb < -55f
        val clipping = m.clipping || m.peak >= 0.999f
        val energy = clamp01((m.rmsDb + 42f) / 32f)
        val dynamics = clamp01(m.dynamicSpreadDb / 14f)
        val calm = 1f - energy
        val brightness = clamp01(0.55f * clamp01(m.airRatio / 0.12f) + 0.45f * clamp01(m.spectralCentroidHz / 3500f))
        val bass = clamp01(m.lowRatio / 0.5f)
        val side = clamp01(m.sideMidRatio / 0.6f)
        val perc = clamp01(m.percussiveness)
        val voice = clamp01(m.voiceScore)
        val density = clamp01(m.midRatio + m.highRatio)
        val tension = clamp01(mem.tension)
        val novelty = clamp01(mem.novelty)
        val rising = DspMath.clamp(mem.energyTrendDb / 6f, -1f, 1f)
        val build = section == SectionType.BUILD || section == SectionType.CLIMAX
        val intro = section == SectionType.INTRO || section == SectionType.BREAK || section == SectionType.OUTRO

        val wCalm = if (atmo == Atmosphere.CONTEMPLATIVE) 1f else 0f
        val wIntimate = if (atmo == Atmosphere.INTIMATE) 1f else 0f
        val wAerial = if (atmo == Atmosphere.AERIAL) 1f else 0f
        val wExpansive = if (atmo == Atmosphere.EXPANSIVE) 1f else 0f
        val wIntense = if (atmo == Atmosphere.INTENSE) 1f else 0f
        val wWarm = if (atmo == Atmosphere.WARM) 1f else 0f
        val wPlayful = if (atmo == Atmosphere.PLAYFUL) 1f else 0f

        // Raw (Immersive-scale) targets: deliberately moderate; spectral wet caps are applied in buildLayers.
        val rawProximity = clamp01(0.15f + 0.50f * voice + 0.30f * calm - 0.25f * side + 0.20f * wIntimate - 0.20f * energy)
        val rawDepth = clamp01(
            0.28f + 0.28f * energy + 0.20f * dynamics + 0.25f * tension + 0.18f * maxOf(rising, 0f) +
                0.12f * wCalm + 0.15f * wAerial + 0.15f * wExpansive + 0.10f * wIntense - 0.20f * wPlayful,
        )
        val rawWidth = clamp01(
            0.22f + 0.28f * energy + 0.22f * density + 0.18f * side - 0.22f * bass + 0.12f * wExpansive +
                0.10f * wIntense + 0.08f * wPlayful - 0.12f * wIntimate,
        )
        val rawDiffusion = clamp01(
            0.16f + 0.26f * dynamics + 0.24f * tension + 0.12f * maxOf(rising, 0f) + 0.15f * wCalm +
                0.15f * (wAerial + wExpansive) + 0.05f * wIntimate,
        )
        val rawAmbience = clamp01(
            0.22f + 0.30f * dynamics + 0.22f * tension + 0.20f * calm + 0.18f * wCalm + 0.20f * wAerial +
                0.12f * wExpansive + 0.08f * wWarm - 0.10f * wIntense - 0.06f * wPlayful,
        )
        val rawEnvelopment = clamp01(
            0.16f + 0.32f * dynamics + 0.24f * tension + 0.16f * energy + 0.15f * (wExpansive + wAerial) +
                0.12f * wIntense + 0.06f * wCalm,
        )
        val rawRelief = clamp01(
            0.12f + 0.30f * side + 0.22f * dynamics + 0.18f * brightness + 0.15f * perc + 0.10f * wAerial,
        )
        val rawAir = clamp01(
            0.10f + 0.55f * brightness + 0.25f * wAerial + 0.10f * wPlayful - 0.25f * bass - 0.15f * energy * density,
        )
        val rawWarmth = clamp01(0.12f + 0.55f * bass + 0.25f * wWarm + 0.10f * wIntimate - 0.20f * brightness)
        val rawDyn = clamp01(0.25f + 0.55f * dynamics + 0.15f * tension + 0.10f * calm)

        // Motion: slow, meaningful only in lively/tense passages, never under Voice Anchor.
        val motionBase = clamp01(0.80f * energy + 0.50f * tension + 0.35f * novelty + 0.30f * perc - 0.55f * calm +
            0.25f * (wIntense + wExpansive + wPlayful) - 0.15f)
        val rawMotion = if (voiceAnchor || silent || clipping) 0f else clamp01(motionBase + 0.20f * maxOf(rising, 0f) - 0.10f)
        val rawSpeed = if (rawMotion <= 0.02f) 0f else (0.035f + 0.060f * rawMotion).coerceAtMost(MAX_MOTION_SPEED_HZ)

        // v0.10 anticipation: a rising passage before/during a build opens space progressively.
        // It is bounded, never honoured under Voice Anchor (reduced), clipping or silence.
        val anticipation = if (silent || clipping) 0f else clamp01(
            0.55f * maxOf(rising, 0f) + 0.35f * novelty + 0.10f * tension,
        ) * when {
            build -> 1f
            section == SectionType.VERSE || section == SectionType.CHORUS -> 0.6f
            else -> 0.35f
        } * (if (voiceAnchor) 0.5f else 1f)

        // Voice Anchor: protect the voice (closer, narrower, drier, less motion, presence kept).
        val vaDepth = if (voiceAnchor) 0.72f else 1f
        val vaWidth = if (voiceAnchor) 0.42f else 1f
        val vaDiff = if (voiceAnchor) 0.50f else 1f
        val vaAmb = if (voiceAnchor) 0.38f else 1f
        val vaEnv = if (voiceAnchor) 0.45f else 1f
        val vaAir = if (voiceAnchor) 0.40f else 1f

        val bal = personality == SmartPersonality.BALANCED
        // v0.16: real model modulation factors (valence/arousal normalised 0..1, confidence-weighted,
        // attenuated on clipping). Zero when no valid model result is available.
        val em = emInput
        val emVal = if (em != null) em.valence.coerceIn(0f, 1f) else 0.5f
        val emAro = if (em != null) em.arousal.coerceIn(0f, 1f) else 0.5f
        val emConf = if (em != null) em.confidence.coerceIn(0f, 1f) * (if (clipping) 0.25f else 1f) else 0f

        // Deliberate non-intervention: stable, low-novelty passage where nothing justifies a change,
        // or low-confidence understanding. The director then does not move its targets.
        val confidentEnough = understanding.confidence >= if (bal) 0.36f else 0.30f
        val worthIt = tension >= 0.15f || abs(mem.energyTrendDb) >= 1.4f || build || intro ||
            section == SectionType.BRIDGE || novelty >= 0.18f || (atmo != Atmosphere.UNKNOWN && p >= 0.42f)
        val active = !silent && !clipping && intervene && confidentEnough && worthIt

        val dClip = if (clipping) 0.30f else 1f
        val depth: Float
        val width: Float
        val diffusion: Float
        val ambience: Float
        val envelopment: Float
        val relief: Float
        val air: Float
        val warmth: Float
        val pros: Float
        val motion: Float
        val speed: Float
        if (bal) {
            // v0.10 Balanced pursues its OWN objective: fidelity, natural timbre, stable stereo and
            // preserved dynamics. It is NOT a scaled-down Immersive: space is only a small by-product
            // of calm/dynamics, never a theatrical expansion, never movement, relief or tone shaping.
            // v0.16: tiny confidence-weighted model modulation (Balanced stays discreet).
            val k = emConf * 0.25f
            depth = clamp01((0.06f + 0.14f * dynamics + 0.10f * calm + 0.05f * maxOf(rising, 0f) - 0.06f * energy) * vaDepth * dClip + k * 0.05f * (emAro - 0.5f))
            width = clamp01((0.05f + 0.08f * side + 0.05f * dynamics - 0.06f * bass) * vaWidth * dClip)
            diffusion = clamp01((0.05f + 0.10f * dynamics + 0.06f * calm) * vaDiff * dClip + k * 0.04f * (0.5f - emVal))
            ambience = clamp01((0.06f + 0.12f * calm + 0.10f * dynamics + 0.05f * wCalm - 0.04f * energy) * vaAmb * dClip + k * 0.06f * (0.5f - emVal))
            envelopment = clamp01((0.04f + 0.09f * dynamics + 0.05f * calm + 0.04f * tension) * vaEnv * dClip)
            relief = 0f
            air = 0f
            warmth = 0f
            pros = clamp01((0.10f + 0.28f * voice + 0.10f * calm - 0.08f * energy) * (if (voiceAnchor) 1.15f else 1f) * (if (clipping) 0.6f else 1f) + k * 0.05f * (0.5f - emAro))
            motion = 0f
            speed = 0f
        } else {
            // v0.16: bounded model modulation (+/- 0.05 max, zero without a valid model result).
            depth = clamp01(clamp01(rawDepth + 0.10f * anticipation) * vaDepth * dClip + emConf * 0.08f * (emAro - 0.5f))
            width = clamp01((rawWidth + 0.05f * anticipation) * vaWidth * dClip)
            diffusion = clamp01((rawDiffusion + 0.08f * anticipation) * vaDiff * dClip + emConf * 0.08f * (0.5f - emVal))
            ambience = clamp01(rawAmbience * vaAmb * dClip + emConf * 0.12f * (0.5f - emVal))
            envelopment = clamp01((rawEnvelopment + 0.08f * anticipation) * vaEnv * dClip)
            relief = clamp01(rawRelief * (if (voiceAnchor) 0.6f else 1f) * dClip)
            air = clamp01((rawAir + emConf * 0.08f * (emVal - 0.5f)) * vaAir * (if (clipping) 0.2f else 1f))
            warmth = clamp01((rawWarmth + emConf * 0.10f * (0.5f - emVal)) * (if (clipping) 0.25f else 1f))
            pros = clamp01((rawProximity + emConf * 0.08f * (0.5f - emAro)) * (if (voiceAnchor) 1.15f else 1f) * (if (clipping) 0.6f else 1f))
            motion = clamp01(rawMotion * (if (clipping) 0.2f else 1f))
            speed = if (motion <= 0f) 0f else rawSpeed * (0.5f + 0.5f * motion)
        }

        val transitionMs = when {
            bal -> 14000
            build || clipping -> 5000
            else -> 8000
        }
        val reason = buildString {
            append(understanding.summary)
            append(" · ")
            when {
                silent -> append("silence : le directeur se retire")
                clipping -> append("crêtes élevées : intervention réduite")
                !active && !intervene -> append("aucune nouvelle intervention justifiée : intention maintenue")
                !active && !confidentEnough -> append("compréhension trop incertaine : le directeur ne modifie rien")
                !active -> append("passage stable : le directeur choisit de ne rien modifier")
                voiceAnchor -> append("voix ancrée : proximité et clarté, espace contenu, mouvement suspendu")
                else -> {
                    append("intervention ${personality.label} : profondeur, largeur, diffusion et relief ajustés")
                    if (anticipation >= 0.35f) append(" · anticipation de la montée : espace ouvert progressivement")
                }
            }
            if (em != null) {
                append(" · IA locale CLAP2-M : valence ${"%.2f".format(em.valenceRaw)} / arousal ${"%.2f".format(em.arousalRaw)}")
                append(if (em.dominantMood != null) " · humeur ${em.dominantMood}" else " · aucune humeur saillante")
                append(" (confiance non calibrée ${(em.confidence * 100).roundToInt()} %)")
            }
        }
        return ArtisticIntent(
            atmosphere = atmo,
            probability = p,
            confidence = understanding.confidence,
            uncertainty = understanding.uncertainty,
            hypotheses = understanding.hypotheses.take(4),
            proximity = pros,
            depth = depth,
            width = width,
            diffusion = diffusion,
            ambience = ambience,
            envelopment = envelopment,
            relief = relief,
            textureAir = air,
            textureWarmth = warmth,
            dynamics = clamp01(rawDyn),
            anticipation = anticipation,
            motion = motion,
            motionSpeedHz = speed,
            transitionMs = transitionMs,
            active = active,
            silent = silent,
            clipping = clipping,
            voiceAnchor = voiceAnchor,
            aiAvailable = understanding.aiModel != null,
            estimator = understanding.estimator,
            emotionValence = if (em != null) em.valence else Float.NaN,
            emotionArousal = if (em != null) em.arousal else Float.NaN,
            emotionMood = em?.dominantMood,
            emotionConfidence = em?.confidence ?: 0f,
            reason = reason,
        )
    }

    /** Default gate: a simple upper threshold (no hysteresis). */
    private val alwaysOn: ArtisticLayerGate = { _, value, on, _ -> value >= on }

    /**
     * Builds the bounded combination of effects for a smoothed intention.
     *
     * Immersive: SPATIAL_3D + IMMERSIVE + REVERB (≤ 10 % wet) + HAAS_SPACE + ORBIT_4D (≤ 0.10 Hz) +
     * CROSSFEED + VOCAL_CLARITY + TREBLE_DETAIL + BASS_ENHANCE, each driven by its own target.
     * Balanced: at most one subtle SPATIAL_3D layer and, only in long dynamic passages, a very
     * short reverb (≤ 3 % wet); no motion, no crossfeed, no tone shaping.
     * Total spatial wet is budgeted below [MAX_SPATIAL_MIX]; [freezeMotion] removes all orbit speed.
     */
    fun buildLayers(
        personality: SmartPersonality,
        v: ArtisticIntent,
        lowRatio: Float,
        voiceAnchor: Boolean = v.voiceAnchor,
        clipping: Boolean = v.clipping,
        freezeMotion: Boolean = false,
        gate: ArtisticLayerGate = alwaysOn,
    ): List<LayerConfig> {
        // Sanitise targets first: NaN/Inf or out-of-range values can never leak into a layer.
        val vi = v.copy(
            proximity = safe01(v.proximity), depth = safe01(v.depth), width = safe01(v.width),
            diffusion = safe01(v.diffusion), ambience = safe01(v.ambience), envelopment = safe01(v.envelopment),
            relief = safe01(v.relief), textureAir = safe01(v.textureAir), textureWarmth = safe01(v.textureWarmth),
            dynamics = safe01(v.dynamics), anticipation = safe01(v.anticipation), motion = safe01(v.motion), motionSpeedHz = safeSpeed(v.motionSpeedHz),
        )
        val low = if (lowRatio.isFinite()) lowRatio.coerceIn(0f, 1f) else 0f
        val out = ArrayList<LayerConfig>(10)
        if (vi.silent) return out
        if (personality == SmartPersonality.BALANCED) {
            val spaceMix = (0.11f * (0.55f * vi.depth + 0.45f * vi.width)).coerceAtMost(0.12f)
            if (spaceMix >= 0.02f && gate("art_space", maxOf(vi.depth, vi.width), 0.14f, 0.09f)) {
                out += LayerConfig(
                    id = "art_space", type = EffectType.SPATIAL_3D, enabled = true,
                    mix = spaceMix, gainDb = 0f,
                    params = mapOf(
                        "focus" to 0f,
                        "width" to (0.35f + 0.35f * vi.width).coerceIn(0f, 0.75f),
                        "depth" to (0.15f + 0.40f * vi.depth).coerceIn(0f, 0.60f),
                        "elevation" to 0f,
                        "hrtf" to (0.15f + 0.15f * vi.envelopment).coerceIn(0f, 0.28f),
                        "stereoKeep" to (0.92f - 0.08f * vi.width).coerceIn(0.82f, 1f),
                    ),
                )
            }
            val revMix = (0.03f * vi.ambience).coerceAtMost(0.03f)
            if (revMix >= 0.008f && gate("art_ambience", vi.ambience, 0.30f, 0.20f)) {
                out += LayerConfig(
                    id = "art_ambience", type = EffectType.REVERB, enabled = true,
                    mix = revMix, gainDb = 0f,
                    params = mapOf("room" to 0.42f, "damping" to 0.72f, "width" to 0.80f, "preDelay" to 24f),
                )
            }
            return out.mapIndexed { i, l -> l.copy(order = i) }
        }

        // ---- Immersive: budgeted spatial stage --------------------------------------------
        var remaining = MAX_SPATIAL_MIX
        val depthW = 0.55f * vi.depth + 0.45f * vi.width
        if (depthW >= 0.06f && gate("art_space", depthW, 0.12f, 0.07f)) {
            val mix = (0.10f + 0.46f * depthW).coerceIn(0f, 0.46f).coerceAtMost(remaining)
            if (mix >= 0.02f) {
                remaining -= mix
                out += LayerConfig(
                    id = "art_space", type = EffectType.SPATIAL_3D, enabled = true,
                    mix = mix, gainDb = 0f,
                    params = mapOf(
                        "focus" to 0f,
                        "width" to (0.32f + 0.48f * vi.width).coerceIn(0f, 0.82f),
                        "depth" to (0.22f + 0.60f * vi.depth + 0.08f * vi.anticipation).coerceIn(0f, 0.85f),
                        "elevation" to (0.08f + 0.22f * vi.envelopment).coerceIn(0f, 0.32f),
                        "hrtf" to (0.28f + 0.25f * vi.envelopment).coerceIn(0f, 0.55f),
                        "stereoKeep" to (0.86f - 0.30f * vi.width).coerceIn(0.56f, 0.92f),
                    ),
                )
            }
        }
        if (vi.envelopment >= 0.10f && gate("art_envelop", vi.envelopment, 0.14f, 0.08f) && remaining > 0.05f) {
            val mix = (0.34f * vi.envelopment).coerceIn(0f, MAX_ENVELOP_MIX).coerceAtMost(remaining)
            remaining -= mix
            out += LayerConfig(
                id = "art_envelop", type = EffectType.IMMERSIVE, enabled = true,
                mix = mix, gainDb = 0f,
                params = mapOf(
                    "width" to (0.50f + 0.40f * vi.width).coerceIn(0f, 0.95f),
                    "air" to (0.20f + 0.50f * vi.textureAir).coerceIn(0f, 0.75f),
                    "reflections" to (0.25f + 0.45f * vi.envelopment).coerceIn(0f, 0.75f),
                ),
            )
        }
        if (!voiceAnchor && !freezeMotion && vi.motion >= 0.14f && gate("art_motion", vi.motion, 0.16f, 0.09f) && remaining > 0.04f) {
            val mix = (0.24f * vi.motion).coerceIn(0f, MAX_MOTION_MIX).coerceAtMost(remaining)
            remaining -= mix
            out += LayerConfig(
                id = "art_motion", type = EffectType.ORBIT_4D, enabled = true,
                mix = mix, gainDb = 0f,
                params = mapOf(
                    "speed" to vi.motionSpeedHz.coerceIn(0.02f, MAX_MOTION_SPEED_HZ),
                    "radius" to (0.35f + 0.30f * vi.width).coerceIn(0f, 0.70f),
                    "depth" to (0.18f + 0.30f * vi.depth).coerceIn(0f, 0.50f),
                    "elevation" to 0.10f,
                    "distance" to (0.32f + 0.18f * vi.depth).coerceIn(0f, 0.55f),
                    "stereoKeep" to 0.72f,
                    "hrtf" to 0.38f,
                    "wobble" to 0.08f,
                    "rhythm" to 0f,
                ),
            )
        }

        // ---- Space stage: short reverb, ≤ 10 % wet ----------------------------------------
        if (vi.ambience >= 0.12f && gate("art_ambience", vi.ambience, 0.14f, 0.08f)) {
            val mix = (0.10f * vi.ambience).coerceIn(0f, MAX_REVERB_MIX)
            if (mix >= 0.008f) {
                out += LayerConfig(
                    id = "art_ambience", type = EffectType.REVERB, enabled = true,
                    mix = mix, gainDb = 0f,
                    params = mapOf(
                        "room" to (0.40f + 0.28f * vi.diffusion).coerceIn(0.30f, 0.72f),
                        "damping" to (0.68f - 0.18f * vi.textureAir + 0.10f * voiceAnchor.let { if (it) 1f else 0f }).coerceIn(0.45f, 0.85f),
                        "width" to (0.72f + 0.20f * vi.width).coerceIn(0f, 1f),
                        "preDelay" to (16f + 20f * (1f - vi.proximity)).coerceIn(12f, 38f),
                    ),
                )
            }
        }

        // ---- Relief: subtle Haas widening (send kept very low) -----------------------------
        if (!clipping && vi.relief >= 0.15f && gate("art_relief", vi.relief, 0.18f, 0.10f)) {
            out += LayerConfig(
                id = "art_relief", type = EffectType.HAAS_SPACE, enabled = true,
                mix = (0.22f * vi.relief).coerceIn(0f, 0.22f), gainDb = 0f,
                params = mapOf("mix" to (0.45f * vi.relief).coerceIn(0f, 0.45f), "delay" to (10f + 8f * vi.width).coerceIn(8f, 20f)),
            )
        }

        // ---- Proximity: gentle crossfeed only when the intention is intimate/close ----------
        if (!clipping && vi.proximity >= 0.30f && (voiceAnchor || vi.atmosphere == Atmosphere.INTIMATE) &&
            gate("art_proximity", vi.proximity, 0.28f, 0.18f)
        ) {
            out += LayerConfig(
                id = "art_proximity", type = EffectType.CROSSFEED, enabled = true,
                mix = (0.30f * vi.proximity).coerceIn(0f, 0.30f), gainDb = 0f,
                params = mapOf("level" to (0.25f + 0.25f * vi.proximity).coerceIn(0f, 0.55f)),
            )
        }

        // ---- Voice preservation: bounded presence / de-harsh, only when voice is anchored ----
        if (voiceAnchor && gate("art_voice", vi.proximity, 0.25f, 0.15f)) {
            out += LayerConfig(
                id = "art_voice", type = EffectType.VOCAL_CLARITY, enabled = true,
                mix = (0.35f * (0.45f + 0.55f * vi.proximity)).coerceIn(0f, 0.35f), gainDb = 0f,
                params = mapOf(
                    "presence" to (0.8f + 1.6f * vi.proximity).coerceIn(0f, MAX_VOICE_PRESENCE_DB),
                    "warmth" to 0.7f,
                    "deharsh" to 0.75f,
                ),
            )
        }

        // ---- Texture: air / detail on aerial passages, warmth on bass-light material ---------
        if (!clipping && !voiceAnchor && vi.textureAir >= 0.18f && gate("art_air", vi.textureAir, 0.20f, 0.12f)) {
            out += LayerConfig(
                id = "art_air", type = EffectType.TREBLE_DETAIL, enabled = true,
                mix = (0.30f * vi.textureAir).coerceIn(0f, 0.30f), gainDb = 0f,
                params = mapOf("presence" to (0.5f * vi.textureAir).coerceIn(0f, 1.0f), "air" to (MAX_AIR_DB * vi.textureAir).coerceIn(0f, MAX_AIR_DB)),
            )
        }
        if (!clipping && low < 0.32f && vi.textureWarmth >= 0.18f && gate("art_warmth", vi.textureWarmth, 0.22f, 0.13f)) {
            out += LayerConfig(
                id = "art_warmth", type = EffectType.BASS_ENHANCE, enabled = true,
                mix = (0.60f * vi.textureWarmth).coerceIn(0f, 0.60f), gainDb = 0f,
                params = mapOf("boost" to (MAX_WARMTH_DB * vi.textureWarmth).coerceIn(0f, MAX_WARMTH_DB), "harmonics" to 0.18f),
            )
        }
        return out.mapIndexed { i, l -> l.copy(order = i) }
    }

    private fun clamp01(v: Float): Float = if (v.isNaN()) 0f else v.coerceIn(0f, 1f)
    private fun safe01(v: Float): Float = if (v.isFinite()) v.coerceIn(0f, 1f) else 0f
    private fun safeSpeed(v: Float): Float = if (v.isFinite()) v.coerceIn(0f, MAX_MOTION_SPEED_HZ) else 0f
}

/**
 * Level D state helper (control thread): smooths the director's targets with slew-rate limits and
 * hysteresis, keeps the previous configuration when analysis is unavailable, and returns an
 * [ArtisticIntent] carrying the layers to render. It never blocks the audio thread.
 */
class ArtisticState {
    private var current: ArtisticIntent = ArtisticIntent.NEUTRAL
    private var lastStepMs: Long = 0L
    private val onLayers = HashSet<String>()

    /** Latest smoothed intent (read by SmartEngine and the UI). */
    val value: ArtisticIntent get() = current

    fun reset() {
        current = ArtisticIntent.NEUTRAL
        lastStepMs = 0L
        onLayers.clear()
    }

    /** Invalid analysis: keep the previous intention and its layers unchanged (safe fallback). */
    fun hold(reason: String = "Analyse indisponible : intention précédente conservée"): ArtisticIntent {
        val held = current.copy(
            active = false,
            held = true,
            reason = reason,
            layers = current.layers,
        )
        current = held
        return held
    }

    private fun latch(key: String, value: Float, on: Float, off: Float): Boolean {
        val was = key in onLayers
        val active = if (was) value >= off else value >= on
        if (active) onLayers.add(key) else onLayers.remove(key)
        return active
    }

    /**
     * Advances the smoothed intention from the raw [raw] targets. Slew rate is personality-dependent
     * (Immersive ~0.12/s, Balanced ~0.05/s), so transitions take several seconds. When [raw] is not
     * active, targets are held with a very slow settle (the director does nothing new).
     */
    fun step(raw: ArtisticIntent, nowMs: Long, personality: SmartPersonality, lowRatio: Float): ArtisticIntent {
        if (raw.held) return current
        val dt = if (lastStepMs == 0L || nowMs <= lastStepMs) 0.05f else ((nowMs - lastStepMs) / 1000f).coerceIn(0.01f, 0.25f)
        lastStepMs = nowMs
        val prev = current
        val rate = when (personality) {
            SmartPersonality.IMMERSIVE -> 0.12f
            SmartPersonality.BALANCED -> 0.05f
        }
        val slow = rate * 0.65f
        val slowest = rate * 0.45f

        fun move(cur: Float, target: Float, r: Float): Float {
            val diff = target - cur
            if (abs(diff) < 0.003f) return cur
            val maxStep = r * dt
            return cur + diff.coerceIn(-maxStep, maxStep)
        }

        val silent = raw.silent
        val clipping = raw.clipping
        val active = raw.active && !silent && !clipping
        // Deliberate non-intervention (active=false, no silence, no clipping): the director does
        // NOT chase the new raw targets; it holds its current intention with a very slow settle.
        val hold = !active && !silent && !clipping
        val clipK = 0.35f

        fun target(rawT: Float, cur: Float): Float = when {
            silent -> 0f
            clipping -> (if (rawT.isFinite()) rawT.coerceIn(0f, 1f) else 0f) * clipK
            hold -> cur * 0.985f
            else -> if (rawT.isFinite()) rawT.coerceIn(0f, 1f) else 0f
        }
        fun targetMotion(rawT: Float, cur: Float): Float = when {
            silent || clipping -> 0f
            hold -> cur * 0.985f
            else -> if (rawT.isFinite()) rawT.coerceIn(0f, 1f) else 0f
        }

        val tProx = target(raw.proximity, prev.proximity)
        val tDepth = target(raw.depth, prev.depth)
        val tWidth = target(raw.width, prev.width)
        val tDiff = target(raw.diffusion, prev.diffusion)
        val tAmb = target(raw.ambience, prev.ambience)
        val tEnv = target(raw.envelopment, prev.envelopment)
        val tRel = target(raw.relief, prev.relief)
        val tAir = target(raw.textureAir, prev.textureAir)
        val tWarm = target(raw.textureWarmth, prev.textureWarmth)
        val tDyn = target(raw.dynamics, prev.dynamics)
        val tAnt = target(raw.anticipation, prev.anticipation)
        val tMotion = if (personality == SmartPersonality.BALANCED) 0f else targetMotion(raw.motion, prev.motion)
        val tSpeed = when {
            personality == SmartPersonality.BALANCED || silent || clipping -> 0f
            hold -> prev.motionSpeedHz * 0.985f
            raw.motionSpeedHz.isFinite() -> raw.motionSpeedHz.coerceIn(0f, ArtisticDirector.MAX_MOTION_SPEED_HZ)
            else -> 0f
        }

        val next = prev.copy(
            atmosphere = raw.atmosphere,
            probability = raw.probability,
            confidence = raw.confidence,
            uncertainty = raw.uncertainty,
            hypotheses = raw.hypotheses,
            proximity = move(prev.proximity, tProx, rate),
            depth = move(prev.depth, tDepth, rate),
            width = move(prev.width, tWidth, rate),
            diffusion = move(prev.diffusion, tDiff, slow),
            ambience = move(prev.ambience, tAmb, slowest),
            envelopment = move(prev.envelopment, tEnv, slow),
            relief = move(prev.relief, tRel, slow),
            textureAir = move(prev.textureAir, tAir, slow),
            textureWarmth = move(prev.textureWarmth, tWarm, slow),
            dynamics = move(prev.dynamics, tDyn, slow),
            anticipation = move(prev.anticipation, tAnt, slow),
            motion = move(prev.motion, tMotion, slow),
            motionSpeedHz = move(prev.motionSpeedHz, tSpeed, (rate * 0.10f).coerceAtMost(0.02f)),
            transitionMs = raw.transitionMs,
            active = active,
            silent = silent,
            clipping = clipping,
            voiceAnchor = raw.voiceAnchor,
            held = false,
            aiAvailable = raw.aiAvailable,
            estimator = raw.estimator,
            emotionValence = raw.emotionValence,
            emotionArousal = raw.emotionArousal,
            emotionMood = raw.emotionMood,
            emotionConfidence = raw.emotionConfidence,
            reason = raw.reason,
        )
        // Layers are rebuilt from the smoothed values with on/off hysteresis latches.
        val layers = ArtisticDirector.buildLayers(
            personality = personality,
            v = next,
            lowRatio = lowRatio,
            voiceAnchor = raw.voiceAnchor,
            clipping = clipping,
            freezeMotion = silent || clipping,
            gate = { key, value, on, off -> latch(key, value, on, off) },
        )
        current = next.copy(layers = layers)
        return current
    }
}
