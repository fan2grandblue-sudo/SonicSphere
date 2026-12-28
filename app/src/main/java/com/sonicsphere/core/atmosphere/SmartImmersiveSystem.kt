package com.sonicsphere.core.atmosphere

import com.sonicsphere.core.musicai.MusicEmotionAnalysis
import com.sonicsphere.core.smart.AnalysisMetrics
import com.sonicsphere.core.smart.MemorySnapshot
import com.sonicsphere.core.smart.SectionType
import com.sonicsphere.core.smart.SmartDirector
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/** Musical events estimated locally from the signal structure (no timer ever triggers an effect). */
enum class MusicalEvent(val label: String) {
    NONE("Aucun"),
    TRACK_START("Début de piste"),
    INTRO("Introduction"),
    VERSE("Couplet"),
    CHORUS("Refrain"),
    BUILD("Montée"),
    BREAK("Rupture"),
    DROP("Drop"),
    BRIDGE("Pont"),
    OUTRO("Conclusion"),
    TRANSITION("Transition"),
    SILENCE("Silence / pause"),
    RESUME("Reprise"),
    PHRASE_END("Fin de phrase musicale"),
}

/** Result of the Level 1 + Level 2 analysis handed to the sound-direction layer. */
data class ImmersiveAnalysis(
    val timestampMs: Long,
    val valid: Boolean,
    val silence: Boolean,
    val clipping: Boolean,
    val weakSignal: Boolean,
    val energy: Float,
    val density: Float,
    val dynamics: Float,
    val brightness: Float,
    val percussiveness: Float,
    val tension: Float,
    val novelty: Float,
    val richness: Float,
    val bpm: Float,
    val tempoConfidence: Float,
    val rhythmStability: Float,
    val section: SectionType,
    val sectionConfidence: Float,
    val event: MusicalEvent,
    val eventConfidence: Float,
    val valence: Float,
    val arousal: Float,
    val confidence: Float,
    val voiceAnchor: Boolean,
    val dominant: String,
    val usesLocalFallback: Boolean,
    val sourceIsModel: Boolean,
    val source: String,
    val phraseEnd: Boolean,
    val reason: String,
    // ---- v0.21 musical intelligence (explicit heuristics, never claimed as perfect emotion).
    /** Estimated musical context used to choose (or refuse) an artistic scene. */
    val character: MusicalContext = MusicalContext.NEUTRAL,
    val characterConfidence: Float = 0f,
    val characterReason: String = "",
    /** Normalised energy trend of the memory window (0 = stable/falling, 1 = strong rise). */
    val energySlope: Float = 0f,
    /** Normalised density / spectral flux trend (0 = stable or falling, 1 = rising). */
    val densitySlope: Float = 0f,
    /** Estimated energy jump (positive = sudden rise) normalised 0..1. */
    val energyJump: Float = 0f,
)

/**
 * Level 1 + Level 2 analysis (control thread only, no allocation in the audio thread).
 *
 * Level 1 (always on, offline): energy, spectrum, transients, tempo, density, dynamics, richness,
 * section changes, musical events and a v0.21 heuristic context (calm / melancholic / epic /
 * intense / build / break / transition). It is deterministic DSP, never presented as ML.
 * Level 2 (optional): when a fresh CLAP2-M + emotion42 result exists (confidence >= 0.25), its
 * valence/arousal/mood drive the direction.
 *
 * Honest limits: key/chords/instruments are NOT recognised (no reliable lightweight model); the
 * section tracker and the musical context are heuristics; local valence/arousal are explicit
 * fallback estimates. Uncertainty always favours a discreet scene or NO_OP.
 */
class LocalMusicAnalyzer {
    private var lastSection: SectionType = SectionType.UNKNOWN
    private var lastSilence: Boolean = true
    private var hadSignal: Boolean = false
    private var prevTrendDb: Float = 0f
    private var lastEvent: MusicalEvent = MusicalEvent.NONE
    private var lastEventMs: Long = 0L
    /** v0.20 diagnostics: last musical event really detected (empty until one occurs). */
    @Volatile var lastDetectedEventLabel: String = ""
        private set
    @Volatile var lastDetectedEventAtMs: Long = 0L
        private set
    /** v0.21 diagnostics: last estimated musical context (label + confidence). */
    @Volatile var lastCharacterLabel: String = ""
        private set
    @Volatile var lastCharacterConfidence: Float = 0f
        private set

    fun reset() {
        lastSection = SectionType.UNKNOWN
        lastSilence = true
        hadSignal = false
        prevTrendDb = 0f
        lastEvent = MusicalEvent.NONE
        lastEventMs = 0L
        lastDetectedEventLabel = ""
        lastDetectedEventAtMs = 0L
        lastCharacterLabel = ""
        lastCharacterConfidence = 0f
    }

    @Suppress("LongMethod", "CyclomaticComplexMethod")
    fun analyze(
        m: AnalysisMetrics,
        mem: MemorySnapshot,
        section: SectionType,
        sectionConfidence: Float,
        emotion: MusicEmotionAnalysis?,
        voiceAnchor: Boolean,
        nowMs: Long,
    ): ImmersiveAnalysis {
        val silence = m.silenceMs >= 1500L || m.rmsDb < -55f
        val clipping = m.clipping || m.peak >= 0.999f
        val valid = m.valid && !silence && !clipping
        val energy = clamp((m.rmsDb + 42f) / 32f)
        val density = clamp(m.midRatio + m.highRatio)
        val dynamics = clamp(m.dynamicSpreadDb / 14f)
        val brightness = clamp(m.highRatio * 2.4f + m.airRatio * 2.0f)
        val perc = clamp(m.percussiveness)
        val richness = clamp(0.36f * density + 0.30f * energy + 0.20f * perc + 0.14f * (1f - clamp(m.crestDb / 18f)))
        val tension = clamp(0.55f * mem.tension + 0.25f * clamp(mem.energyTrendDb / 8f) + 0.20f * clamp(mem.novelty))
        val novelty = clamp(mem.novelty)

        val localConfidence = when {
            !valid -> 0f
            else -> (0.30f + (if (mem.ready) 0.18f else 0f) + 0.18f * m.tempoConfidence +
                0.10f * clamp(mem.novelty) + (if (m.weakSignal) -0.12f else 0f)).coerceIn(0.24f, 0.66f)
        }
        val modelUsable = emotion != null && emotion.valid && emotion.confidence >= 0.25f
        val sourceIsModel = valid && modelUsable
        val usesFallback = !sourceIsModel
        val confidence = if (!valid) 0f else if (sourceIsModel) {
            max(emotion!!.confidence.coerceIn(0f, 1f), localConfidence * 0.75f).coerceIn(0f, 1f)
        } else localConfidence
        val source = when {
            sourceIsModel -> "IA locale CLAP2-M + emotion42"
            valid -> "Mode local de secours (analyse DSP légère)"
            else -> "Analyse indisponible"
        }

        // Local fallback estimates are explicit heuristics (never claimed as recognised emotion).
        val localValence = clamp01(0.50f + 0.28f * (brightness - 0.5f) - 0.16f * tension + 0.08f * (1f - energy))
        val localArousal = clamp01(0.16f + 0.42f * energy + 0.24f * perc + 0.18f * m.tempoConfidence)
        val valence = if (sourceIsModel) emotion!!.valence.coerceIn(0f, 1f) else localValence
        val arousal = if (sourceIsModel) emotion!!.arousal.coerceIn(0f, 1f) else localArousal

        // ---- Musical event detection (structure + energy + novelty, never a clock).
        var event = when {
            !m.valid -> MusicalEvent.NONE
            silence -> if (!lastSilence && hadSignal) MusicalEvent.SILENCE else MusicalEvent.NONE
            clipping -> MusicalEvent.NONE
            else -> MusicalEvent.NONE
        }
        if (valid) {
            val secUsable = section != SectionType.UNKNOWN && sectionConfidence >= 0.25f
            when {
                !hadSignal -> event = MusicalEvent.TRACK_START
                lastSilence -> event = MusicalEvent.RESUME
                secUsable && lastSection != SectionType.UNKNOWN && section != lastSection -> {
                    event = when {
                        lastSection == SectionType.BUILD && (section == SectionType.CHORUS || section == SectionType.CLIMAX) -> MusicalEvent.DROP
                        section == SectionType.BUILD -> MusicalEvent.BUILD
                        section == SectionType.CHORUS -> MusicalEvent.CHORUS
                        section == SectionType.BREAK -> MusicalEvent.BREAK
                        section == SectionType.BRIDGE -> MusicalEvent.BRIDGE
                        section == SectionType.INTRO -> MusicalEvent.INTRO
                        section == SectionType.OUTRO -> MusicalEvent.OUTRO
                        section == SectionType.CLIMAX -> if (mem.energyJumpDb > 2f || lastSection == SectionType.BUILD) MusicalEvent.DROP else MusicalEvent.CHORUS
                        else -> MusicalEvent.TRANSITION
                    }
                }
                mem.hasMedium && prevTrendDb > 0.8f && mem.energyTrendDb < -1.2f && novelty >= 0.20f -> event = MusicalEvent.PHRASE_END
                mem.hasMedium && mem.energyJumpDb > 4.0f && novelty >= 0.35f -> event = MusicalEvent.DROP
                mem.hasMedium && abs(mem.energyJumpDb) > 3.0f && novelty >= 0.45f -> event = MusicalEvent.TRANSITION
            }
            if (secUsable) lastSection = section
        }
        if (event != MusicalEvent.NONE) {
            lastEvent = event
            lastEventMs = nowMs
            lastDetectedEventLabel = event.label
            lastDetectedEventAtMs = nowMs
        }
        val phraseEnd = event == MusicalEvent.PHRASE_END
        lastSilence = silence || !m.valid
        hadSignal = hadSignal || valid
        prevTrendDb = mem.energyTrendDb

        val rhythmStability = clamp(0.35f + 0.65f * m.tempoConfidence - 0.25f * abs(mem.fluxTrend))
        val eventConfidence = when (event) {
            MusicalEvent.NONE -> 0f
            MusicalEvent.DROP, MusicalEvent.BUILD, MusicalEvent.BREAK, MusicalEvent.TRANSITION ->
                clamp(max(sectionConfidence, clamp(novelty + 0.25f)))
            MusicalEvent.SILENCE, MusicalEvent.RESUME, MusicalEvent.TRACK_START -> 0.95f
            else -> clamp(max(sectionConfidence, 0.30f))
        }
        val bpm = if (m.tempoConfidence >= 0.35f && m.tempoBpm in 40f..240f) m.tempoBpm else 0f

        // ---- v0.21 musical context estimation (heuristic, honest and bounded).
        val energySlope = clamp(mem.energyTrendDb / 6f)
        val densitySlope = clamp(mem.fluxTrend * 2f)
        val energyJump = clamp(mem.energyJumpDb / 8f)
        val ctx = estimateContext(
            valid, energy, perc, brightness, dynamics, tension, novelty, valence,
            mem.energyTrendDb, section, event, sourceIsModel, m.tempoConfidence,
        )
        lastCharacterLabel = ctx.first.label
        lastCharacterConfidence = ctx.second

        val fallbackReason = if (usesFallback && valid) " · modèle avancé absent ou confiance insuffisante : repli local" else ""
        val dominant = SmartDirector.dominantElement(m).label
        val reason = buildString {
            append("Énergie ").append((energy * 100f).toInt()).append(" %, densité ").append((density * 100f).toInt())
            append(" %, richesse ").append((richness * 100f).toInt()).append(" %")
            if (bpm > 0f) append(", tempo estimé ").append(bpm.toInt()).append(" BPM")
            if (section != SectionType.UNKNOWN) append(", section ").append(section.label.lowercase())
            append(" ; élément dominant : ").append(dominant)
            append(fallbackReason)
        }
        return ImmersiveAnalysis(
            timestampMs = nowMs, valid = valid, silence = silence, clipping = clipping,
            weakSignal = m.weakSignal, energy = energy, density = density, dynamics = dynamics,
            brightness = brightness, percussiveness = perc, tension = tension, novelty = novelty,
            richness = richness, bpm = bpm, tempoConfidence = m.tempoConfidence,
            rhythmStability = rhythmStability, section = section,
            sectionConfidence = if (section == SectionType.UNKNOWN) 0f else clamp(sectionConfidence),
            event = event, eventConfidence = eventConfidence, valence = valence, arousal = arousal,
            confidence = confidence, voiceAnchor = voiceAnchor, dominant = dominant,
            usesLocalFallback = usesFallback, sourceIsModel = sourceIsModel, source = source,
            phraseEnd = phraseEnd, reason = reason,
            character = ctx.first, characterConfidence = ctx.second, characterReason = ctx.third,
            energySlope = energySlope, densitySlope = densitySlope, energyJump = energyJump,
        )
    }

    /**
     * Heuristic musical context. Every rule is intentionally simple and explainable; the result is
     * an estimation used to choose a discreet scene, never a claimed emotion recognition.
     */
    @Suppress("LongParameterList", "CyclomaticComplexMethod")
    private fun estimateContext(
        valid: Boolean, energy: Float, perc: Float, brightness: Float, dynamics: Float,
        tension: Float, novelty: Float, valence: Float, energyTrendDb: Float,
        section: SectionType, event: MusicalEvent, fromModel: Boolean, tempoConfidence: Float,
    ): Triple<MusicalContext, Float, String> {
        if (!valid) return Triple(MusicalContext.NEUTRAL, 0f, "Analyse indisponible")
        val valSrc = if (fromModel) "valence modèle" else "valence estimée"
        val indices = "énergie ${(energy * 100).toInt()} %, dynamique ${(dynamics * 100).toInt()} %, " +
            "brillance ${(brightness * 100).toInt()} %, percussion ${(perc * 100).toInt()} %, $valSrc ${(valence * 100).toInt()} %"
        // 1. Build / rise: energy trend or dedicated section/event.
        if (section == SectionType.BUILD || event == MusicalEvent.BUILD || energyTrendDb > 2.0f) {
            val c = (0.45f + 0.25f * clamp(energyTrendDb / 6f) + if (section == SectionType.BUILD) 0.15f else 0f).coerceIn(0.35f, 0.85f)
            return Triple(MusicalContext.BUILD, c, "Montée en puissance estimée ($indices, tendance " + String.format(java.util.Locale.US, "%.1f", energyTrendDb) + " dB)")
        }
        // 2. Transition.
        if (event == MusicalEvent.TRANSITION || (section == SectionType.BRIDGE && novelty >= 0.35f)) {
            return Triple(MusicalContext.TRANSITION, (0.40f + 0.30f * novelty).coerceIn(0.35f, 0.80f), "Transition musicale estimée ($indices, nouveauté ${(novelty * 100).toInt()} %)")
        }
        // 3. Breathing / break.
        if (section == SectionType.BREAK) {
            return Triple(MusicalContext.BREAK, (0.50f + 0.25f * (1f - energy)).coerceIn(0.40f, 0.85f), "Respiration musicale estimée ($indices)")
        }
        // 4. Melancholic: low energy and low estimated valence (intimate, distant).
        if (valence < 0.46f && energy < 0.62f) {
            return Triple(MusicalContext.MELANCHOLIC, (0.42f + 0.30f * (0.62f - energy) / 0.62f + 0.18f * (0.46f - valence) / 0.46f).coerceIn(0.35f, 0.82f), "Passage intime / mélancolique estimé ($indices)")
        }
        // 5. Calm: low energy, low percussion.
        if ((energy < 0.42f && perc < 0.38f) || ((section == SectionType.INTRO || section == SectionType.OUTRO) && energy < 0.52f)) {
            return Triple(MusicalContext.CALM, (0.44f + 0.28f * (0.42f - energy) / 0.42f + 0.10f * (1f - perc)).coerceIn(0.35f, 0.82f), "Moment calme estimé ($indices)")
        }
        // 6. Epic / intense: high energy with a defining musical marker.
        val marker = section == SectionType.CHORUS || section == SectionType.CLIMAX || event == MusicalEvent.DROP ||
            event == MusicalEvent.CHORUS || tension >= 0.45f
        if (energy >= 0.55f && marker) {
            if (perc >= 0.60f && energy >= 0.65f && tempoConfidence >= 0.35f) {
                return Triple(MusicalContext.INTENSE, (0.46f + 0.24f * energy + 0.16f * perc).coerceIn(0.38f, 0.85f), "Passage intense estimé ($indices)")
            }
            return Triple(MusicalContext.EPIC, (0.44f + 0.22f * energy + 0.14f * clamp(tension + dynamics * 0.5f)).coerceIn(0.38f, 0.85f), "Passage épique estimé ($indices)")
        }
        if (energy >= 0.65f && perc >= 0.55f) {
            return Triple(MusicalContext.INTENSE, (0.42f + 0.22f * energy + 0.15f * perc).coerceIn(0.36f, 0.80f), "Passage intense estimé ($indices)")
        }
        if (energy < 0.50f) {
            return Triple(MusicalContext.CALM, (0.34f + 0.20f * (0.50f - energy) / 0.50f).coerceIn(0.30f, 0.65f), "Moment calme estimé ($indices)")
        }
        return Triple(MusicalContext.NEUTRAL, 0.32f, "Contexte musical neutre ou incertain ($indices) : intervention discrète ou aucune")
    }

    private fun clamp(v: Float): Float = if (v.isFinite()) v.coerceIn(0f, 1f) else 0f
    private fun clamp01(v: Float): Float = clamp(v)
}

/** Decision layer output: texture targets + optional one-shot event + a plain-language reason. */
data class DirectionOutcome(
    val levels: FloatArray,
    val textures: List<TextureDecision>,
    val event: EventDecision?,
    val noOp: Boolean,
    val reason: String,
    /** Label of the current artistic scene ("" when none, "Repos artistique" during a rest). */
    val scene: String = "",
    /** Optional spherical propagation bloom to play now. */
    val sphere: SphereDecision? = null,
)

/**
 * Level 3 sound-direction layer (control thread only). Turns [ImmersiveAnalysis] into concrete
 * decisions for a given [AtmosphereStyle].
 *
 * v0.21:
 *  - DIRECTOR: the v0.20 code path is preserved unchanged (reference mode: one soft texture,
 *    no source character, no event, continuous, NO_OP on already-rich music).
 *  - CINEMATIC / DREAMSCAPE: the direction now builds bounded artistic SCENES chosen from the
 *    estimated musical context (calm, melancholic, epic, intense, build, break, transition).
 *    Every scene lasts 14–28 s, then the director enters an ARTISTIC REST of 18–36 s during which
 *    nothing is added at all (NO_OP, the music stays totally intact). Scenes are selected with a
 *    contextual scoring, per-texture cooldowns, recent-use memory, repetition penalty,
 *    incompatibilities, a strict layer cap and the Voice Anchor rule. A spherical propagation
 *    bloom may accompany a scene when the context justifies it.
 */
class SoundDirectionEngine(
    private val holdMs: Long = 9_000L,
) {
    private enum class SceneState { NONE, ACTIVE, REST }

    private val scores = FloatArray(AtmosphereLibrary.SIZE)
    private val order = IntArray(AtmosphereLibrary.SIZE)
    private val picked = IntArray(AtmosphereLibrary.SIZE)
    private val activeIdx = IntArray(AtmosphereLibrary.SIZE)
    private val entryMs = LongArray(AtmosphereLibrary.SIZE)
    private val outLevels = FloatArray(AtmosphereLibrary.SIZE)
    private var activeCount = 0
    private var hasSwitched = false
    private var lastSwitchMs = 0L
    private var lastStyle: AtmosphereStyle? = null
    private var lastEventMs = Long.MIN_VALUE / 4
    private var lastEventKind: AtmosphereEventKind? = null
    private var eventCount = 0

    // ---- v0.21 scene state (CINEMATIC / DREAMSCAPE only).
    private var sceneState = SceneState.NONE
    private var sceneIsObservation = false
    private var neutralObserved = false
    private var sceneStartMs = 0L
    private var sceneEndMs = 0L
    private var restEndMs = 0L
    private var sceneLabel = ""
    private var sceneFactor = 0.8f
    private var scenePicked = IntArray(0)
    private val sceneLevels = FloatArray(AtmosphereLibrary.SIZE)
    private var sceneSphereDone = false
    private var sceneIndex = 0
    private var trackRotation = 0
    private val recentSceneUse = FloatArray(AtmosphereLibrary.SIZE)
    private val trackUseCount = IntArray(AtmosphereLibrary.SIZE)
    private var lastSphereMs = Long.MIN_VALUE / 4
    private var lastSphereKind: SpatialBloomKind? = null
    private var sphereCount = 0

    /** Full reset (called on stop and on track change). Rotates the per-track scene seed. */
    fun reset() {
        activeCount = 0
        hasSwitched = false
        lastSwitchMs = 0L
        lastStyle = null
        lastEventMs = Long.MIN_VALUE / 4
        lastEventKind = null
        eventCount = 0
        picked.fill(0); activeIdx.fill(0); entryMs.fill(0L); outLevels.fill(0f)
        scores.fill(0f)
        sceneState = SceneState.NONE
        sceneIsObservation = false; neutralObserved = false
        sceneStartMs = 0L; sceneEndMs = 0L; restEndMs = 0L
        sceneLabel = ""; scenePicked = IntArray(0); sceneLevels.fill(0f); sceneSphereDone = false
        sceneIndex = 0
        recentSceneUse.fill(0f)
        lastSphereMs = Long.MIN_VALUE / 4
        lastSphereKind = null
        sphereCount = 0
        trackRotation = (trackRotation + 1) and 15
    }

    /** Current active texture ids (for tests / diagnostics). */
    fun activeIds(): List<String> =
        if (lastStyle == AtmosphereStyle.DIRECTOR || lastStyle == null) {
            (0 until activeCount).map { AtmosphereLibrary.textures[activeIdx[it]].id }
        } else {
            scenePicked.map { AtmosphereLibrary.textures[it].id }
        }

    /** Current scene label ("" when none, "Repos artistique" during a rest). */
    fun currentSceneLabel(): String = when (sceneState) {
        SceneState.ACTIVE -> sceneLabel
        SceneState.REST -> "Repos artistique"
        SceneState.NONE -> ""
    }

    fun currentSceneEndsAtMs(): Long = if (sceneState == SceneState.ACTIVE) sceneEndMs else if (sceneState == SceneState.REST) restEndMs else 0L

    fun isResting(): Boolean = sceneState == SceneState.REST

    fun restRemainingMs(nowMs: Long): Long = if (sceneState == SceneState.REST) (restEndMs - nowMs).coerceAtLeast(0L) else 0L

    /** Number of scenes started since the last reset (diagnostics/tests). */
    fun sceneCount(): Int = sceneIndex

    @Suppress("LongMethod", "CyclomaticComplexMethod")
    fun decide(a: ImmersiveAnalysis, style: AtmosphereStyle, nowMs: Long): DirectionOutcome {
        outLevels.fill(0f)
        if (lastStyle != style) {
            val previous = lastStyle
            lastStyle = style
            hasSwitched = false
            activeCount = 0
            picked.fill(0); activeIdx.fill(0); entryMs.fill(0L)
            scores.fill(0f)
            // Style change: drop the current scene so the new style starts its own progressive scene.
            if (previous != null) resetSceneState(keepLabel = false)
        }
        if (!a.valid || a.silence || a.clipping) {
            activeCount = 0
            resetSceneState(keepLabel = false)
            val why = when {
                a.silence -> "Silence ou pause : aucune texture, aucun bruitage"
                a.clipping -> "Signal saturé : aucune texture, aucun bruitage"
                else -> "Analyse en cours : aucune décision"
            }
            return DirectionOutcome(outLevels, emptyList(), null, noOp = true, reason = why, scene = "")
        }
        if (a.confidence < 0.25f) {
            activeCount = 0
            resetSceneState(keepLabel = false)
            return DirectionOutcome(outLevels, emptyList(), null, noOp = true,
                reason = "Confiance insuffisante (${(a.confidence * 100f).toInt()} %) : le directeur s'abstient", scene = "")
        }
        // Explicit NO_OP / DO_NOT_ENRICH: a rich mix must not be buried under Director textures.
        if (style == AtmosphereStyle.DIRECTOR && a.richness >= 0.78f && a.energy >= 0.55f) {
            activeCount = 0
            return DirectionOutcome(outLevels, emptyList(), null, noOp = true,
                reason = "Morceau déjà riche (richesse ${(a.richness * 100f).toInt()} %, énergie ${(a.energy * 100f).toInt()} %) : aucun enrichissement nécessaire",
                scene = "Abstention (morceau déjà riche)")
        }
        if (style == AtmosphereStyle.DIRECTOR) {
            // v0.20 reference path — preserved unchanged (Director must not be degraded).
            return decideDirector(a, style, nowMs)
        }
        return decideScene(a, style, nowMs)
    }

    // ------------------------------------------------------------------ DIRECTOR (v0.20, untouched)

    @Suppress("LongMethod", "CyclomaticComplexMethod")
    private fun decideDirector(a: ImmersiveAnalysis, style: AtmosphereStyle, nowMs: Long): DirectionOutcome {
        scoreForStyle(a, style)
        // Voice Anchor: voice-band textures are de-ranked BEFORE selection (not only attenuated).
        if (a.voiceAnchor) {
            for (i in 0 until AtmosphereLibrary.SIZE) {
                if (AtmosphereLibrary.textures[i].masksVoice) scores[i] *= 0.05f
            }
        }
        for (i in 0 until AtmosphereLibrary.SIZE) order[i] = i
        for (x in 0 until AtmosphereLibrary.SIZE - 1) {
            for (y in x + 1 until AtmosphereLibrary.SIZE) {
                if (scores[order[y]] > scores[order[x]] || (scores[order[y]] == scores[order[x]] && order[y] < order[x])) {
                    val t = order[x]; order[x] = order[y]; order[y] = t
                }
            }
        }
        var candCount = 0
        val threshold = 0.26f
        val candidates = IntArray(style.maxTextures)
        for (k in 0 until min(style.maxTextures, AtmosphereLibrary.SIZE)) {
            val idx = order[k]
            if (scores[idx] < threshold) break
            candidates[candCount++] = idx
        }
        val withinHold = hasSwitched && (nowMs - lastSwitchMs) in 0 until holdMs
        val strongStructuralEvent = a.event == MusicalEvent.DROP || a.event == MusicalEvent.BREAK
        if (!withinHold || strongStructuralEvent || candCount == 0) {
            var changed = candCount != activeCount
            if (!changed) {
                for (k in 0 until candCount) if (candidates[k] != activeIdx[k]) { changed = true; break }
            }
            if (changed) {
                hasSwitched = true
                lastSwitchMs = nowMs
                activeCount = candCount
                for (k in 0 until candCount) {
                    val idx = candidates[k]
                    activeIdx[k] = idx
                    if (entryMs[idx] == 0L) entryMs[idx] = nowMs
                }
            }
        }
        if (candCount == 0 && activeCount == 0) {
            return DirectionOutcome(outLevels, emptyList(), null, noOp = true,
                reason = "Aucune texture pertinente pour ce passage : aucun enrichissement nécessaire",
                scene = "Abstention (aucune texture pertinente)")
        }
        val confScale = 0.58f + 0.42f * a.confidence.coerceIn(0f, 1f)
        val styleFactor = 1.0f
        val richDamp = if (a.richness >= 0.86f) 0.72f else 1f
        val hasVoice = a.voiceAnchor
        val decisions = ArrayList<TextureDecision>(activeCount)
        for (k in 0 until activeCount) {
            val idx = activeIdx[k]
            val tex = AtmosphereLibrary.textures[idx]
            val score = scores[idx].coerceIn(0f, 1f)
            val target = (score * style.maxBedLevel * confScale * styleFactor * richDamp).coerceIn(0f, style.maxBedLevel)
            if (target < 1e-4f) continue
            outLevels[idx] = target
            val why = "Texture discrète choisie pour sa discrétion (valence ${(a.valence * 100f).toInt()} %, énergie ${(a.energy * 100f).toInt()} %) sans masquer le morceau"
            decisions.add(
                TextureDecision(
                    id = tex.id, name = tex.name, category = tex.category,
                    entryAtMs = if (entryMs[idx] == 0L) nowMs else entryMs[idx],
                    durationMs = 0L, intensity = (target / style.maxBedLevel).coerceIn(0f, 1f), targetLevel = target,
                    spatialPosition = 0f, spatialMotionHz = 0f,
                    filter = tex.filterDescription,
                    envelopeAttackMs = (style.riseTauSec * 1000f).toInt(),
                    envelopeReleaseMs = (style.releaseTauSec * 1000f).toInt(),
                    transition = "Fondu progressif (constante ${style.riseTauSec} s), plafond ${(style.maxBedLevel * 100f).toInt()} % FS",
                    confidence = a.confidence, reason = why,
                )
            )
        }
        // Director never fires an event and never uses a spherical bloom (preserved v0.20 contract).
        val bits = ArrayList<String>(3)
        bits += "Style ${style.displayName} (${decisions.size} couche${if (decisions.size > 1) "s" else ""})"
        if (a.richness >= 0.86f) bits += "mix dense : intensité réduite"
        if (hasVoice) bits += "voix protégée"
        return DirectionOutcome(outLevels, decisions, null, noOp = false, reason = bits.joinToString(" · "),
            scene = "Direction continue discrète", sphere = null)
    }

    private fun resetSceneState(keepLabel: Boolean) {
        sceneState = SceneState.NONE
        sceneStartMs = 0L; sceneEndMs = 0L; restEndMs = 0L
        if (!keepLabel) sceneLabel = ""
        scenePicked = IntArray(0)
        sceneLevels.fill(0f)
        sceneSphereDone = false
        sceneIsObservation = false
        recentSceneUse.fill(0f)
        activeCount = 0
    }

    // ------------------------------------------------------------------ CINEMATIC / DREAMSCAPE scenes

    @Suppress("LongMethod", "CyclomaticComplexMethod")
    private fun decideScene(a: ImmersiveAnalysis, style: AtmosphereStyle, nowMs: Long): DirectionOutcome {
        // 0. A clear musical event (drop / build) may end an artistic rest early: music is priority.
        if (sceneState == SceneState.REST && !sceneIsObservation &&
            (a.event == MusicalEvent.DROP || a.event == MusicalEvent.BUILD) && a.eventConfidence >= 0.45f
        ) {
            sceneState = SceneState.NONE
        }
        // 1. End of the active scene -> artistic rest (no effect at all for 18–36 s).
        if (sceneState == SceneState.ACTIVE && nowMs >= sceneEndMs) {
            sceneState = SceneState.REST
            sceneIsObservation = false
            restEndMs = nowMs + restDurationMs(style)
            sceneLabel = "Repos artistique"
            scenePicked = IntArray(0)
            sceneLevels.fill(0f)
            if (lastStyle == style) activeCount = 0
        }
        if (sceneState == SceneState.REST && nowMs >= restEndMs) {
            sceneState = SceneState.NONE
            sceneLabel = ""
            sceneIsObservation = false
        }
        // 2. Start a new scene when the director is free.
        if (sceneState == SceneState.NONE) {
            // First contact with an uncertain context: observe only (no effect at all) for 10–14.5 s.
            // If the context is still uncertain afterwards, a discreet scene (1 layer, low level) is allowed.
            if (a.character == MusicalContext.NEUTRAL && !neutralObserved) {
                neutralObserved = true
                sceneState = SceneState.REST
                sceneIsObservation = true
                sceneStartMs = nowMs
                restEndMs = nowMs + (10_000L + (hash01(trackRotation + 5, sceneIndex, 3) * 4_500f).toLong())
                sceneLabel = "Observation (contexte incertain)"
                scenePicked = IntArray(0)
                sceneLevels.fill(0f)
                val rem = ((restEndMs - nowMs + 999) / 1000).coerceAtLeast(0)
                return DirectionOutcome(outLevels, emptyList(), null, noOp = true,
                    reason = "Contexte musical incertain (${a.character.label.lowercase()}) : aucune intervention pendant $rem s — le morceau reste intact",
                    scene = sceneLabel, sphere = null)
            }
            val started = startScene(a, style, nowMs)
            if (!started) {
                // No texture passed the cooldown / fit filters: stay silent until the next tick.
                return DirectionOutcome(outLevels, emptyList(), null, noOp = true,
                    reason = "Aucune texture pertinente pour ce passage : aucun enrichissement nécessaire",
                    scene = sceneLabel, sphere = null)
            }
            sceneIsObservation = false
        }
        // 3. Artistic rest: nothing is added at all (silence is an artistic decision).
        if (sceneState == SceneState.REST) {
            val rem = ((restEndMs - nowMs + 999) / 1000).coerceAtLeast(0)
            return DirectionOutcome(outLevels, emptyList(), null, noOp = true,
                reason = "Repos artistique : aucun effet pendant encore $rem s — le morceau reste totalement intact (silence choisi, pas une panne)",
                scene = "Repos artistique", sphere = null)
        }
        // 4. Active scene: targets follow the scene, smoothed in SmartImmersiveSystem and the mixer.
        if (scenePicked.isEmpty()) {
            return DirectionOutcome(outLevels, emptyList(), null, noOp = true,
                reason = "Aucune texture pertinente pour ce passage : aucun enrichissement nécessaire",
                scene = sceneLabel, sphere = null)
        }
        val confScale = 0.58f + 0.42f * a.confidence.coerceIn(0f, 1f)
        val decisions = ArrayList<TextureDecision>(scenePicked.size)
        val bits = ArrayList<String>(4)
        bits += "Scène « $sceneLabel » (${a.character.label.lowercase()})"
        for (k in scenePicked.indices) {
            val idx = scenePicked[k]
            val tex = AtmosphereLibrary.textures[idx]
            val target = (sceneLevels[idx] * confScale).coerceIn(0f, style.maxBedLevel)
            if (target < 1e-4f) continue
            outLevels[idx] = target
            val motion = if (style == AtmosphereStyle.DREAMSCAPE && !tex.masksVoice) 0.035f + 0.006f * k else 0f
            val position = if (style == AtmosphereStyle.DREAMSCAPE) (if (k % 2 == 0) -0.18f else 0.18f) else 0f
            val intensity = (target / style.maxBedLevel).coerceIn(0f, 1f)
            val why = when (style) {
                AtmosphereStyle.CINEMATIC -> "Couche cinématographique ${tex.name.lowercase()} : ${tex.role.lowercase()} (${a.character.label.lowercase()}, section ${a.section.label.lowercase()})"
                else -> "Couche onirique ${tex.name.lowercase()} : ${tex.role.lowercase()} (${a.character.label.lowercase()}, valence ${(a.valence * 100f).toInt()} %, brillance ${(a.brightness * 100f).toInt()} %)"
            }
            decisions.add(
                TextureDecision(
                    id = tex.id, name = tex.name, category = tex.category,
                    entryAtMs = if (entryMs[idx] == 0L) nowMs else entryMs[idx],
                    durationMs = 0L, intensity = intensity, targetLevel = target,
                    spatialPosition = position, spatialMotionHz = motion,
                    filter = tex.filterDescription,
                    envelopeAttackMs = (style.riseTauSec * 1000f).toInt(),
                    envelopeReleaseMs = (style.releaseTauSec * 1000f).toInt(),
                    transition = "Scène bornée (${((sceneEndMs - sceneStartMs) / 1000L)} s) puis repos artistique ; plafond ${(style.maxBedLevel * 100f).toInt()} % FS",
                    confidence = a.confidence, reason = why,
                )
            )
        }
        val event = decideEvent(a, style, nowMs)
        if (event != null) bits += "événement ${event.kind.label.lowercase()} sur ${a.event.label.lowercase()}"
        val sphere = decideSphere(a, style, nowMs)
        if (sphere != null) bits += "propagation sphérique ${sphere.kind.label.lowercase()}"
        if (a.voiceAnchor) bits += "voix protégée"
        val remaining = ((sceneEndMs - nowMs + 999) / 1000).coerceAtLeast(0)
        bits += "encore ${remaining} s avant repos artistique"
        return DirectionOutcome(outLevels, decisions, event, noOp = false, reason = bits.joinToString(" · "),
            scene = sceneLabel, sphere = sphere)
    }

    private fun restDurationMs(style: AtmosphereStyle): Long {
        val base = if (style == AtmosphereStyle.DREAMSCAPE) 18_000f else 20_000f
        return base.toLong() + (hash01(trackRotation + 3, sceneIndex, 17) * 16_000f).toLong()
    }

    /**
     * Builds one bounded artistic scene from the estimated context: palette, layer count,
     * duration, intended intensity. Selection obeys contextual fit, anti-repetition memory,
     * per-texture cooldowns, incompatibilities, strict layer cap and Voice Anchor.
     */
    @Suppress("LongMethod", "CyclomaticComplexMethod")
    private fun startScene(a: ImmersiveAnalysis, style: AtmosphereStyle, nowMs: Long): Boolean {
        val character = a.character
        val plan = scenePlan(style, character) ?: return false
        // Palette ids for this context (strictly inside the style's identity palette).
        val paletteIds = plan.palette
        // Recent-use memory decays at each new scene (keeps a trace of the last ~3 scenes).
        for (i in 0 until AtmosphereLibrary.SIZE) recentSceneUse[i] *= 0.60f

        val candidates = ArrayList<Int>(paletteIds.size)
        val candScores = ArrayList<Float>(paletteIds.size)
        val candOrder = ArrayList<Int>(paletteIds.size)
        for (id in paletteIds) {
            val idx = AtmosphereLibrary.indexOf(id)
            if (idx < 0 || !AtmosphereLibrary.isPreferredForStyle(idx, style)) continue
            val tex = AtmosphereLibrary.textures[idx]
            // Per-texture cooldown: never reselect a texture that just played.
            val since = nowMs - lastUsedAt(idx)
            if (since in 0 until (tex.cooldownSeconds * 1000f).toLong() && lastUsedAt(idx) > 0L) continue
            val fit = when {
                character in tex.avoidedContexts -> -0.36f
                character in tex.preferredContexts -> 0.24f
                else -> 0f
            }
            var score = 0.62f + fit
            when (tex.kind) {
                TextureKind.CRYSTAL_CHIMES -> score += 0.12f * a.brightness
                TextureKind.TENSION_RISER -> score += 0.20f * a.tension
                TextureKind.ORGANIC_BREATH -> score += 0.10f * a.valence
                TextureKind.SUB_PULSE -> score += 0.10f * a.percussiveness
                TextureKind.DEEP_BRASS -> score += 0.10f * a.energy
                TextureKind.CINEMA_STRINGS -> score += 0.10f * a.tension
                TextureKind.ETHEREAL_CHOIR -> score += 0.08f * a.brightness
                else -> Unit
            }
            if (a.voiceAnchor && tex.masksVoice) score *= 0.05f
            // Repetition penalty: recent scenes + global use across tracks + deterministic jitter.
            score *= 1f / (1f + 0.85f * recentSceneUse[idx])
            score *= 1f / (1f + 0.12f * trackUseCount[idx])
            score += 0.06f * hash01(trackRotation + 11, sceneIndex, idx) - 0.03f
            candidates.add(idx)
            candScores.add(score)
            candOrder.add(candScores.size - 1)
        }
        // Insertion sort by descending score (small palette, deterministic tie-break by index).
        for (x in 0 until candOrder.size - 1) {
            for (y in x + 1 until candOrder.size) {
                val a1 = candOrder[x]; val b1 = candOrder[y]
                val sa = candScores[a1]; val sb = candScores[b1]
                if (sb > sa || (sb == sa && candidates[b1] < candidates[a1])) {
                    candOrder[x] = b1; candOrder[y] = a1
                }
            }
        }
        val chosen = ArrayList<Int>(3)
        val threshold = 0.26f
        for (pos in candOrder) {
            if (chosen.size >= min(plan.layers, style.maxTextures)) break
            val idx = candidates[pos]
            if (candScores[pos] < threshold) continue
            val tex = AtmosphereLibrary.textures[idx]
            if (chosen.any { other -> tex.incompatibleWith.contains(AtmosphereLibrary.textures[other].id) || AtmosphereLibrary.textures[other].incompatibleWith.contains(tex.id) }) continue
            chosen.add(idx)
        }
        if (chosen.isEmpty()) return false

        val weights = floatArrayOf(1.0f, 0.82f, 0.68f)
        sceneLevels.fill(0f)
        for (k in chosen.indices) {
            val idx = chosen[k]
            val w = weights.getOrElse(k) { 0.6f }
            sceneLevels[idx] = (style.maxBedLevel * plan.factor * w).coerceIn(0f, style.maxBedLevel)
            entryMs[idx] = nowMs
            recentSceneUse[idx] += 1f
            trackUseCount[idx]++
        }
        scenePicked = chosen.toIntArray()
        sceneState = SceneState.ACTIVE
        sceneStartMs = nowMs
        val durMs = (plan.baseSeconds + plan.spanSeconds * hash01(trackRotation + 7, sceneIndex, 11)) * 1000f
        sceneEndMs = nowMs + durMs.toLong().coerceAtLeast(10_000L)
        sceneLabel = plan.label
        sceneFactor = plan.factor
        sceneSphereDone = false
        sceneIndex++
        return true
    }

    private data class ScenePlan(
        val label: String,
        val palette: List<String>,
        val layers: Int,
        val factor: Float,
        val baseSeconds: Float,
        val spanSeconds: Float,
    )

    private fun scenePlan(style: AtmosphereStyle, character: MusicalContext): ScenePlan? = when (style) {
        AtmosphereStyle.CINEMATIC -> when (character) {
            MusicalContext.EPIC -> ScenePlan(
                "Ouverture cinématographique",
                listOf("cinema_strings", "deep_brass", "distant_choir", "nocturnal_pad", "sub_drone"),
                2, 0.92f, 22f, 6f,
            )
            MusicalContext.INTENSE -> ScenePlan(
                "Tension cinématographique",
                listOf("cinema_strings", "deep_brass", "sub_pulse", "tension_riser", "sub_drone"),
                2, 0.90f, 22f, 5f,
            )
            MusicalContext.BUILD -> ScenePlan(
                "Montée cinématographique",
                listOf("tension_riser", "cinema_strings", "deep_brass", "distant_choir"),
                2, 0.86f, 18f, 6f,
            )
            MusicalContext.CALM -> ScenePlan(
                "Profondeur calme",
                listOf("sub_drone", "nocturnal_pad", "distant_choir", "air_sheen"),
                2, 0.72f, 20f, 6f,
            )
            MusicalContext.MELANCHOLIC -> ScenePlan(
                "Intimité mélancolique",
                listOf("distant_choir", "nocturnal_pad", "air_sheen", "sub_drone"),
                2, 0.74f, 20f, 6f,
            )
            MusicalContext.BREAK -> ScenePlan(
                "Respiration cinématographique",
                listOf("air_sheen", "nocturnal_pad", "sub_drone", "distant_choir", "deep_brass"),
                1, 0.62f, 16f, 6f,
            )
            MusicalContext.TRANSITION -> ScenePlan(
                "Transition cinématographique",
                listOf("cinema_strings", "tension_riser", "nocturnal_pad", "distant_choir", "deep_brass"),
                2, 0.78f, 14f, 6f,
            )
            MusicalContext.NEUTRAL -> ScenePlan(
                "Présence discrète",
                listOf("sub_drone", "nocturnal_pad", "air_sheen", "distant_choir"),
                1, 0.42f, 16f, 6f,
            )
        }
        AtmosphereStyle.DREAMSCAPE -> when (character) {
            MusicalContext.EPIC -> ScenePlan(
                "Ouverture onirique",
                listOf("crystal_chimes", "ethereal_choir", "air_sheen", "organic_breath", "nocturnal_pad"),
                3, 0.98f, 22f, 6f,
            )
            MusicalContext.INTENSE -> ScenePlan(
                "Ampleur onirique",
                listOf("ethereal_choir", "air_sheen", "organic_breath", "nocturnal_pad", "crystal_chimes"),
                3, 0.94f, 20f, 6f,
            )
            MusicalContext.BUILD -> ScenePlan(
                "Montée onirique",
                listOf("organic_breath", "air_sheen", "ethereal_choir", "crystal_chimes", "nocturnal_pad"),
                3, 0.86f, 18f, 6f,
            )
            MusicalContext.CALM -> ScenePlan(
                "Horizon calme",
                listOf("air_sheen", "ethereal_choir", "crystal_chimes", "nocturnal_pad", "organic_breath"),
                3, 0.76f, 22f, 6f,
            )
            MusicalContext.MELANCHOLIC -> ScenePlan(
                "Éloignement intime",
                listOf("organic_breath", "ethereal_choir", "nocturnal_pad", "air_sheen", "night_haze"),
                3, 0.76f, 20f, 6f,
            )
            MusicalContext.BREAK -> ScenePlan(
                "Respiration onirique",
                listOf("air_sheen", "organic_breath", "crystal_chimes", "nocturnal_pad", "ethereal_choir"),
                2, 0.66f, 16f, 6f,
            )
            MusicalContext.TRANSITION -> ScenePlan(
                "Glissement spatial",
                listOf("ethereal_choir", "air_sheen", "organic_breath", "crystal_chimes", "night_haze"),
                3, 0.82f, 16f, 6f,
            )
            MusicalContext.NEUTRAL -> ScenePlan(
                "Voile discret",
                listOf("air_sheen", "organic_breath", "nocturnal_pad", "crystal_chimes"),
                1, 0.50f, 18f, 6f,
            )
        }
        AtmosphereStyle.DIRECTOR -> null
    }

    private fun lastUsedAt(idx: Int): Long {
        // Track the last scene-start timestamp in a small array built from entryMs (set at selection).
        return entryMs[idx]
    }

    /**
     * Decides whether a spherical propagation bloom should accompany the current scene.
     * At most one bloom per scene, only when the estimated context justifies it, with cooldown
     * and anti-repetition. Director never uses any bloom (handled by decideDirector).
     */
    @Suppress("CyclomaticComplexMethod")
    private fun decideSphere(a: ImmersiveAnalysis, style: AtmosphereStyle, nowMs: Long): SphereDecision? {
        if (style == AtmosphereStyle.DIRECTOR || sceneSphereDone) return null
        if (a.confidence < 0.40f) return null
        val elapsed = nowMs - sceneStartMs
        val strongStart = a.event == MusicalEvent.DROP || a.event == MusicalEvent.BUILD ||
            a.event == MusicalEvent.TRANSITION || a.event == MusicalEvent.CHORUS
        // The bloom is born at the beginning of the scene (or right after a strong musical event).
        if (elapsed > 1_200L && !strongStart) return null
        val kind = when (a.character) {
            MusicalContext.EPIC -> SpatialBloomKind.EPIC_BLOOM
            MusicalContext.INTENSE, MusicalContext.BUILD -> SpatialBloomKind.DEEP_BLOOM
            MusicalContext.CALM, MusicalContext.MELANCHOLIC -> SpatialBloomKind.CALM_BLOOM
            MusicalContext.BREAK, MusicalContext.TRANSITION -> SpatialBloomKind.SHIFT_BLOOM
            MusicalContext.NEUTRAL -> null
        } ?: return null
        val bloom = AtmosphereLibrary.bloom(kind)
        if (a.character in bloom.avoidedContexts) return null
        if (nowMs - lastSphereMs < (bloom.cooldownSeconds * 1000f).toLong()) return null
        // Not on every scene: about two scenes out of three, and never the same bloom twice in a row
        // when the rotation allows a pause.
        val rotation = (trackRotation + sceneIndex) % 3
        val forced = a.event == MusicalEvent.DROP || a.event == MusicalEvent.TRANSITION
        if (!forced && rotation == 2) return null
        if (!forced && kind == lastSphereKind && ((trackRotation + sceneIndex) % 2 == 0)) return null
        sceneSphereDone = true
        lastSphereMs = nowMs
        lastSphereKind = kind
        sphereCount++
        val intensity = (0.62f + 0.30f * a.confidence.coerceIn(0f, 1f) + (if (a.character == MusicalContext.EPIC) 0.08f else 0f)).coerceIn(0.4f, 1f)
        val why = "Propagation sphérique « ${kind.label} » : source centrée, élargissement puis éloignement, adaptée au contexte ${a.character.label.lowercase()}"
        return SphereDecision(kind = kind, atMs = nowMs, durationMs = (kind.durationSec * 1000f).toLong(), intensity = intensity, confidence = a.confidence, reason = why)
    }

    private fun clamp(v: Float): Float = if (v.isFinite()) v.coerceIn(0f, 1f) else 0f

    private fun hash01(seed: Int, a: Int, b: Int): Float {
        var h = seed * 374761393 + a * 668265263 + b * 1274126177
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return (h and 0x7FFFFFFF).toFloat() / 0x7FFFFFFF.toFloat()
    }

    /** DIRECTOR scoring (unchanged v0.20 formula; kept for the reference mode). */
    private fun scoreForStyle(a: ImmersiveAnalysis, style: AtmosphereStyle) {
        scores.fill(0f)
        val v = a.valence.coerceIn(0f, 1f)
        val ar = a.arousal.coerceIn(0f, 1f)
        val e = (0.65f * ar + 0.35f * a.energy).coerceIn(0f, 1f)
        val calm = 1f - e
        if (style == AtmosphereStyle.DIRECTOR) {
            // Keep the v0.18 preference for air_sheen with warm/high-valence music (legacy tests).
            scores[0] = ((1f - e) * 0.85f + (1f - v) * 0.15f) * 0.85f
            scores[1] = (0.45f + 0.55f * v) * (1f - 0.5f * e)
            scores[2] = 0.10f
            scores[3] = 0.12f
            scores[10] = (0.25f + 0.35f * v) * (1f - 0.55f * e) + 0.06f
            scores[11] = (0.18f + 0.42f * calm) * (0.75f + 0.25f * (1f - abs(e - 0.35f))) * 0.9f
            for (i in 4..9) scores[i] = 0f
        }
    }

    @Suppress("CyclomaticComplexMethod")
    private fun decideEvent(a: ImmersiveAnalysis, style: AtmosphereStyle, nowMs: Long): EventDecision? {
        if (!style.allowsEvents || a.event == MusicalEvent.NONE || a.event == MusicalEvent.SILENCE) return null
        val cooldown = style.eventCooldownMs
        if (nowMs - lastEventMs < cooldown) return null
        if (a.confidence < 0.30f) return null
        val desired: AtmosphereEventKind = when (style) {
            AtmosphereStyle.CINEMATIC -> when (a.event) {
                MusicalEvent.DROP -> AtmosphereEventKind.SOFT_IMPACT
                MusicalEvent.BUILD -> AtmosphereEventKind.CINEMATIC_RISER
                MusicalEvent.CHORUS, MusicalEvent.BRIDGE, MusicalEvent.BREAK, MusicalEvent.INTRO, MusicalEvent.RESUME, MusicalEvent.TRACK_START -> AtmosphereEventKind.CINEMATIC_SWELL
                MusicalEvent.TRANSITION -> if (a.energy >= 0.55f && a.tension >= 0.35f) AtmosphereEventKind.SOFT_IMPACT else AtmosphereEventKind.CINEMATIC_SWELL
                MusicalEvent.PHRASE_END -> AtmosphereEventKind.CINEMATIC_MARK
                else -> AtmosphereEventKind.CINEMATIC_SWELL
            }
            AtmosphereStyle.DREAMSCAPE -> when (a.event) {
                MusicalEvent.DROP, MusicalEvent.BUILD, MusicalEvent.BRIDGE -> AtmosphereEventKind.DREAM_SWEEP
                MusicalEvent.CHORUS, MusicalEvent.PHRASE_END -> AtmosphereEventKind.CRYSTAL_SHOWER
                MusicalEvent.BREAK -> AtmosphereEventKind.ORGANIC_BLOOM
                MusicalEvent.TRANSITION -> if (a.brightness >= 0.45f) AtmosphereEventKind.CRYSTAL_SHOWER else AtmosphereEventKind.ORGANIC_BLOOM
                else -> AtmosphereEventKind.ORGANIC_BLOOM
            }
            AtmosphereStyle.DIRECTOR -> return null
        }
        // v0.21: avoid absurd associations — no epic impact or riser during an intimate or
        // breathing passage (a real DROP stays an exception: the music itself jumped there).
        if (a.character == MusicalContext.NEUTRAL && a.event != MusicalEvent.DROP) return null
        val intimate = a.character == MusicalContext.MELANCHOLIC || a.character == MusicalContext.BREAK ||
            a.character == MusicalContext.CALM
        if (intimate && a.event != MusicalEvent.DROP &&
            (desired == AtmosphereEventKind.SOFT_IMPACT || desired == AtmosphereEventKind.CINEMATIC_RISER)
        ) {
            return null
        }
        // Anti-repetition: never the same one-shot twice in a row; rotate to another style kind.
        val cycle = when (style) {
            AtmosphereStyle.CINEMATIC -> listOf(
                AtmosphereEventKind.SOFT_IMPACT, AtmosphereEventKind.CINEMATIC_SWELL,
                AtmosphereEventKind.CINEMATIC_RISER, AtmosphereEventKind.CINEMATIC_MARK,
            )
            else -> listOf(
                AtmosphereEventKind.CRYSTAL_SHOWER, AtmosphereEventKind.DREAM_SWEEP, AtmosphereEventKind.ORGANIC_BLOOM,
            )
        }
        var kind = desired
        if (kind == lastEventKind) {
            val start = (eventCount + 1) % cycle.size
            for (n in cycle.indices) {
                val alt = cycle[(start + n) % cycle.size]
                if (alt != lastEventKind) { kind = alt; break }
            }
        }
        val base = when (a.event) {
            MusicalEvent.DROP -> 1.00f
            MusicalEvent.CHORUS -> 0.82f
            MusicalEvent.BUILD -> 0.76f
            MusicalEvent.BREAK -> 0.58f
            MusicalEvent.BRIDGE -> 0.62f
            MusicalEvent.PHRASE_END -> 0.50f
            else -> 0.64f
        }
        val value = (base * (0.65f + 0.35f * a.confidence) * (0.70f + 0.30f * a.eventConfidence)).coerceIn(0.35f, 1f)
        lastEventMs = nowMs
        lastEventKind = kind
        eventCount++
        val why = "Événement musical « ${a.event.label} » détecté (confiance ${(a.eventConfidence * 100f).toInt()} %, section ${a.section.label.lowercase()}) : accent ${kind.label.lowercase()} synchronisé, sans délai arbitraire"
        return EventDecision(
            kind = kind, atMs = nowMs, durationMs = (kind.durationSec * 1000f).toLong(),
            intensity = value, spatialPosition = 0f, confidence = a.confidence, reason = why,
        )
    }
}

/**
 * Orchestration of the three layers: analysis -> direction -> smoothed target levels.
 * Control thread only. [appliedToAudio] is computed by SmartEngine from the real user setting.
 */
class SmartImmersiveSystem {
    private val analyzer = LocalMusicAnalyzer()
    private val director = SoundDirectionEngine()
    private val current = FloatArray(AtmosphereLibrary.SIZE)
    private var lastMs = 0L
    private var lastStyle: AtmosphereStyle? = null
    private var lastSummary: AtmospherePlanSummary? = null

    val analysisEngine: LocalMusicAnalyzer get() = analyzer
    val directionEngine: SoundDirectionEngine get() = director
    /** v0.20: label of the last detected musical event (diagnostics). */
    val detectedEventLabel: String get() = analyzer.lastDetectedEventLabel
    /** v0.21: last estimated musical context label (diagnostics). */
    val characterLabel: String get() = analyzer.lastCharacterLabel

    fun levels(): FloatArray = current.copyOf()
    fun reset() {
        analyzer.reset(); director.reset(); current.fill(0f); lastMs = 0L; lastStyle = null; lastSummary = null
    }

    fun stop(nowMs: Long, reason: String, style: AtmosphereStyle = lastStyle ?: AtmosphereStyle.DIRECTOR): AtmospherePlanSummary {
        analyzer.reset(); director.reset(); current.fill(0f); lastMs = nowMs; lastStyle = style
        val s = AtmospherePlanSummary(
            timestampMs = nowMs, style = style, targets = emptyList(), peakLevel = 0f, confidence = 0f,
            phase = "arret", reason = "$reason : arrêt du plan d'ambiance", appliedToAudio = false,
            maxBedLevel = style.maxBedLevel, status = DirectionStatus.STOPPED,
            source = "Analyse indisponible", usesLocalFallback = true, analysisConfidence = 0f,
            sourceIsModel = false, noOp = false, justification = reason,
        )
        lastSummary = s
        return s
    }

    @Suppress("LongParameterList", "LongMethod", "CyclomaticComplexMethod")
    fun update(
        m: AnalysisMetrics,
        mem: MemorySnapshot,
        section: SectionType,
        sectionConfidence: Float,
        emotion: MusicEmotionAnalysis?,
        voiceAnchor: Boolean,
        style: AtmosphereStyle,
        allowLocalFallback: Boolean,
        nowMs: Long,
    ): AtmospherePlanSummary {
        val dt = if (lastMs == 0L || nowMs <= lastMs) 0.05f else ((nowMs - lastMs) / 1000f).coerceIn(0.01f, 0.5f)
        lastMs = nowMs
        val a = analyzer.analyze(m, mem, section, sectionConfidence, emotion, voiceAnchor, nowMs)
        lastStyle = style

        // Immediate stop on silence, clipping or invalid analysis (safety contract).
        if (!m.valid || a.silence || a.clipping) {
            current.fill(0f)
            director.reset()
            val why = when {
                a.silence -> "Silence ou pause : arrêt immédiat du traitement"
                a.clipping -> "Signal saturé : arrêt immédiat du traitement"
                else -> "Analyse en cours… (signal insuffisant)"
            }
            val s = AtmospherePlanSummary(
                timestampMs = nowMs, style = style, targets = emptyList(), peakLevel = 0f,
                confidence = a.confidence, phase = "arret", reason = why, eventPending = false,
                appliedToAudio = false, maxBedLevel = style.maxBedLevel,
                status = if (!m.valid) DirectionStatus.ANALYZING else DirectionStatus.STOPPED,
                source = a.source, usesLocalFallback = a.usesLocalFallback, analysisConfidence = a.confidence,
                sourceIsModel = a.sourceIsModel, section = a.section.name, sectionConfidence = a.sectionConfidence,
                bpm = a.bpm, energy = a.energy, richness = a.richness, noOp = false,
                justification = why + " · " + a.reason,
                character = a.character, characterConfidence = a.characterConfidence, characterReason = a.characterReason,
            )
            lastSummary = s
            return s
        }

        // Preview without opt-in: the model-only legacy contract is preserved; local fallback is
        // used as soon as the user enables SMART Immersive (so the audio never depends on a model).
        if (!allowLocalFallback && !a.sourceIsModel) {
            var any = false
            for (i in 0 until AtmosphereLibrary.SIZE) {
                val next = current[i] * exp(-dt / style.releaseTauSec)
                current[i] = if (next < 1e-3f) 0f else next
                if (current[i] > 1e-4f) any = true
            }
            if (!any) director.reset()
            val active = activeTargets(style)
            val s = AtmospherePlanSummary(
                timestampMs = nowMs, style = style, targets = active, peakLevel = peakOf(current),
                confidence = a.confidence, phase = if (any) "retrait" else "abstention",
                reason = if (any) "Retrait progressif : modèle avancé indisponible"
                else "Abstention : modèle avancé indisponible (le mode local de secours s'active avec SMART Immersive)",
                eventPending = false, appliedToAudio = false, maxBedLevel = style.maxBedLevel,
                status = DirectionStatus.DISABLED, source = a.source, usesLocalFallback = a.usesLocalFallback,
                analysisConfidence = a.confidence, sourceIsModel = false, section = a.section.name,
                sectionConfidence = a.sectionConfidence, bpm = a.bpm, energy = a.energy, richness = a.richness,
                noOp = false, justification = a.reason,
                character = a.character, characterConfidence = a.characterConfidence, characterReason = a.characterReason,
            )
            lastSummary = s
            return s
        }

        val outcome = director.decide(a, style, nowMs)
        val resting = director.isResting()
        // During an artistic rest the scene is released progressively but faster than a normal
        // style change, so most of the rest is truly silent (no lingering bed for tens of seconds).
        val releaseTau = if (resting) min(style.releaseTauSec, 1.8f) else style.releaseTauSec
        var rising = false
        var falling = false
        for (i in 0 until AtmosphereLibrary.SIZE) {
            val target = if (outcome.noOp) 0f else outcome.levels[i]
            val cur = current[i]
            val next = when {
                target > cur -> { rising = true; rise(cur, target, dt, style.riseTauSec) }
                target < cur -> { falling = true; release(cur, target, dt, releaseTau) }
                else -> cur
            }
            current[i] = next
        }
        val any = current.any { it > 1e-4f }
        val active = activeTargets(style)
        val phase = when {
            !any -> if (resting) "repos" else "abstention"
            rising && falling -> "transition"
            rising -> "montee"
            falling -> "retrait"
            else -> "maintien"
        }
        val peak = peakOf(current)
        val applied = allowLocalFallback && any && !outcome.noOp && !a.silence && !a.clipping
        val status = when {
            outcome.noOp || !any -> DirectionStatus.NO_OP
            a.usesLocalFallback -> DirectionStatus.LOCAL_FALLBACK
            else -> DirectionStatus.APPLIED
        }
        val reason = when {
            outcome.noOp -> outcome.reason
            phase == "montee" -> "Montée progressive : ${active.joinToString(", ") { it.name }}"
            phase == "transition" -> "Transition progressive entre textures"
            phase == "retrait" -> "Retrait progressif (le directeur ne propose plus cette texture)"
            phase == "abstention" -> outcome.reason
            else -> outcome.reason
        }
        val event = outcome.event
        val sphere = outcome.sphere
        val s = AtmospherePlanSummary(
            timestampMs = nowMs, style = style, targets = active, peakLevel = peak,
            confidence = a.confidence, phase = phase, reason = reason,
            eventPending = event != null && !outcome.noOp && applied,
            appliedToAudio = applied,
            maxBedLevel = style.maxBedLevel, status = status, source = a.source,
            usesLocalFallback = a.usesLocalFallback, analysisConfidence = a.confidence,
            sourceIsModel = a.sourceIsModel, section = a.section.name,
            sectionConfidence = a.sectionConfidence, bpm = a.bpm, energy = a.energy,
            richness = a.richness, noOp = outcome.noOp,
            textures = outcome.textures, events = if (event != null) listOf(event) else emptyList(),
            eventKind = if (event != null && applied) event.kind.ordinal else -1,
            eventIntensity = event?.intensity ?: 0f,
            eventReason = event?.reason ?: "",
            justification = outcome.reason + " · " + a.reason,
            character = a.character, characterConfidence = a.characterConfidence, characterReason = a.characterReason,
            scene = outcome.scene,
            sceneEndsAtMs = director.currentSceneEndsAtMs(),
            rest = resting,
            restRemainingMs = director.restRemainingMs(nowMs),
            spherePending = sphere != null && applied,
            sphereKind = if (sphere != null && applied) sphere.kind.ordinal else -1,
            sphereIntensity = sphere?.intensity ?: 0f,
            sphereReason = sphere?.reason ?: "",
            spheres = if (sphere != null) listOf(sphere) else emptyList(),
        )
        lastSummary = s
        return s
    }

    private fun activeTargets(style: AtmosphereStyle): List<TextureTarget> {
        val idx = (0 until AtmosphereLibrary.SIZE).filter { current[it] > 1e-4f }.sortedByDescending { current[it] }
        return idx.take(style.maxTextures).map { i ->
            TextureTarget(AtmosphereLibrary.textures[i].id, AtmosphereLibrary.textures[i].name, current[i])
        }
    }

    private fun peakOf(a: FloatArray): Float {
        var p = 0f
        for (v in a) if (v > p) p = v
        return p
    }

    private fun rise(cur: Float, target: Float, dt: Float, tau: Float): Float {
        val next = cur + (target - cur) * (1f - exp(-dt / tau))
        val eps = max(1e-4f, 0.02f * target)
        return if (target - next <= eps) target else next
    }

    private fun release(cur: Float, target: Float, dt: Float, tau: Float): Float {
        if (cur <= 0f) return 0f
        val next = cur + (target - cur) * (1f - exp(-dt / tau))
        return if (target <= 0f && next < 1e-3f) 0f else if (cur - next <= 1e-4f) target else next
    }
}
