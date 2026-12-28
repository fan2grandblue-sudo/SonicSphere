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
)

/**
 * Level 1 + Level 2 analysis (control thread only, no allocation in the audio thread).
 *
 * Level 1 (always on, offline): energy, spectrum, transients, tempo, density, dynamics, richness,
 * section changes and musical events. It is deterministic DSP, never presented as ML.
 * Level 2 (optional): when a fresh CLAP2-M + emotion42 result exists (confidence >= 0.25), its
 * valence/arousal/mood drive the direction. Otherwise the lightweight local estimates take over
 * so the direction never stays silent just because the advanced model is absent or loading.
 *
 * Honest limits: key/chords/instruments are NOT recognised (no reliable lightweight model); the
 * section tracker is heuristic; local valence/arousal are explicitly fallback estimates.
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

    fun reset() {
        lastSection = SectionType.UNKNOWN
        lastSilence = true
        hadSignal = false
        prevTrendDb = 0f
        lastEvent = MusicalEvent.NONE
        lastEventMs = 0L
        lastDetectedEventLabel = ""
        lastDetectedEventAtMs = 0L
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
        )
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
)

/**
 * Level 3 sound-direction layer (control thread only). Turns [ImmersiveAnalysis] into concrete
 * decisions for a given [AtmosphereStyle]. The three styles do not share the same palette or the
 * same score: DIRECTOR is restrained (1 texture, no event, NO_OP on already-rich music),
 * CINEMATIC narrates with strings/brass/tension and synchronized accents, DREAMSCAPE floats with
 * crystalline/ethereal/organic layers and slow motion. It can always decide to add nothing.
 */
class SoundDirectionEngine(
    private val holdMs: Long = 9_000L,
) {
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

    fun reset() {
        activeCount = 0
        hasSwitched = false
        lastSwitchMs = 0L
        lastStyle = null
        lastEventMs = Long.MIN_VALUE / 4
        lastEventKind = null
        eventCount = 0
        picked.fill(0); activeIdx.fill(0); entryMs.fill(0L); outLevels.fill(0f)
    }

    /** Current active texture ids (for tests / diagnostics). */
    fun activeIds(): List<String> = (0 until activeCount).map { AtmosphereLibrary.textures[activeIdx[it]].id }

    @Suppress("LongMethod", "CyclomaticComplexMethod")
    fun decide(a: ImmersiveAnalysis, style: AtmosphereStyle, nowMs: Long): DirectionOutcome {
        outLevels.fill(0f)
        if (lastStyle != style) {
            lastStyle = style
            hasSwitched = false
            activeCount = 0
            picked.fill(0); activeIdx.fill(0); entryMs.fill(0L)
        }
        if (!a.valid || a.silence || a.clipping) {
            activeCount = 0
            val why = when {
                a.silence -> "Silence ou pause : aucune texture, aucun bruitage"
                a.clipping -> "Signal saturé : aucune texture, aucun bruitage"
                else -> "Analyse en cours : aucune décision"
            }
            return DirectionOutcome(outLevels, emptyList(), null, noOp = true, reason = why)
        }
        if (a.confidence < 0.25f) {
            activeCount = 0
            return DirectionOutcome(outLevels, emptyList(), null, noOp = true,
                reason = "Confiance insuffisante (${(a.confidence * 100f).toInt()} %) : le directeur s'abstient")
        }
        // Explicit NO_OP / DO_NOT_ENRICH: a rich mix must not be buried under Director textures.
        if (style == AtmosphereStyle.DIRECTOR && a.richness >= 0.78f && a.energy >= 0.55f) {
            activeCount = 0
            return DirectionOutcome(outLevels, emptyList(), null, noOp = true,
                reason = "Morceau déjà riche (richesse ${(a.richness * 100f).toInt()} %, énergie ${(a.energy * 100f).toInt()} %) : aucun enrichissement nécessaire")
        }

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
        val threshold = if (style == AtmosphereStyle.DIRECTOR) 0.26f else 0.27f
        val candidates = IntArray(style.maxTextures)
        for (k in 0 until min(style.maxTextures, AtmosphereLibrary.SIZE)) {
            val idx = order[k]
            if (scores[idx] < threshold) break
            candidates[candCount++] = idx
        }

        // Hysteresis: keep the active set for holdMs to avoid churning textures every tick.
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
                    if (k < 0 || entryMs[idx] == 0L) entryMs[idx] = nowMs
                }
            }
        }
        if (candCount == 0 && activeCount == 0) {
            return DirectionOutcome(outLevels, emptyList(), null, noOp = true,
                reason = "Aucune texture pertinente pour ce passage : aucun enrichissement nécessaire")
        }

        val confScale = 0.58f + 0.42f * a.confidence.coerceIn(0f, 1f)
        val styleFactor = when (style) {
            AtmosphereStyle.DIRECTOR -> 1.0f
            AtmosphereStyle.CINEMATIC -> 1.00f
            AtmosphereStyle.DREAMSCAPE -> 0.90f
        }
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
            val motion = if (style == AtmosphereStyle.DREAMSCAPE && !tex.masksVoice) 0.035f + 0.006f * k else 0f
            val position = if (style == AtmosphereStyle.DREAMSCAPE) (if (k % 2 == 0) -0.18f else 0.18f) else 0f
            val intensity = (target / style.maxBedLevel).coerceIn(0f, 1f)
            val why = when (style) {
                AtmosphereStyle.DIRECTOR -> "Texture discrète choisie pour sa discrétion (valence ${(a.valence * 100f).toInt()} %, énergie ${(a.energy * 100f).toInt()} %) sans masquer le morceau"
                AtmosphereStyle.CINEMATIC -> "Couche narrative ${tex.name.lowercase()} retenue pour la section ${a.section.label.lowercase()} (tension ${(a.tension * 100f).toInt()} %, énergie ${(a.energy * 100f).toInt()} %)"
                AtmosphereStyle.DREAMSCAPE -> "Couche onirique ${tex.name.lowercase()} retenue pour créer flottement et mystère (valence ${(a.valence * 100f).toInt()} %, brillance ${(a.brightness * 100f).toInt()} %)"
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
                    transition = "Fondu progressif (constante ${style.riseTauSec} s), plafond ${(style.maxBedLevel * 100f).toInt()} % FS",
                    confidence = a.confidence, reason = why,
                )
            )
        }
        val event = decideEvent(a, style, nowMs)
        val bits = ArrayList<String>(3)
        bits += "Style ${style.displayName} (${decisions.size} couche${if (decisions.size > 1) "s" else ""})"
        if (event != null) bits += "événement ${event.kind.label.lowercase()} sur ${a.event.label.lowercase()}"
        if (a.richness >= 0.86f) bits += "mix dense : intensité réduite"
        if (hasVoice) bits += "voix protégée"
        return DirectionOutcome(outLevels, decisions, event, noOp = false, reason = bits.joinToString(" · "))
    }

    private fun scoreForStyle(a: ImmersiveAnalysis, style: AtmosphereStyle) {
        scores.fill(0f)
        val v = a.valence.coerceIn(0f, 1f)
        val ar = a.arousal.coerceIn(0f, 1f)
        val e = (0.65f * ar + 0.35f * a.energy).coerceIn(0f, 1f)
        val calm = 1f - e
        val sec = a.section
        when (style) {
            AtmosphereStyle.DIRECTOR -> {
                // Keep the v0.18 preference for air_sheen with warm/high-valence music (legacy tests).
                scores[0] = ((1f - e) * 0.85f + (1f - v) * 0.15f) * 0.85f
                scores[1] = (0.45f + 0.55f * v) * (1f - 0.5f * e)
                scores[2] = 0.10f
                scores[3] = 0.12f
                scores[10] = (0.25f + 0.35f * v) * (1f - 0.55f * e) + 0.06f
                scores[11] = (0.18f + 0.42f * calm) * (0.75f + 0.25f * (1f - abs(e - 0.35f))) * 0.9f
                for (i in 4..9) scores[i] = 0f
            }
            AtmosphereStyle.CINEMATIC -> {
                val climax = sec == SectionType.CHORUS || sec == SectionType.CLIMAX || a.event == MusicalEvent.DROP
                val build = sec == SectionType.BUILD || a.event == MusicalEvent.BUILD
                val quiet = sec == SectionType.BREAK || sec == SectionType.BRIDGE
                scores[0] = 0.28f + 0.30f * calm + 0.16f * (1f - v) + 0.12f * (if (quiet || climax) 1f else 0f)
                scores[1] = 0.14f + 0.18f * v + 0.10f * a.brightness
                scores[3] = 0.22f + 0.24f * v + 0.22f * (if (climax) 1f else 0f) + 0.16f * (if (quiet) 1f else 0f) + 0.10f * a.dynamics
                scores[4] = 0.30f + 0.22f * a.tension + 0.18f * e + 0.18f * (if (build || climax) 1f else 0f) + 0.10f * a.dynamics
                scores[5] = 0.20f + 0.22f * e + 0.24f * (if (climax) 1f else 0f) + 0.14f * (if (build) 1f else 0f) + 0.12f * (1f - abs(v - 0.55f))
                scores[6] = 0.16f + 0.34f * a.tension + 0.28f * (if (build) 1f else 0f) + 0.18f * (if (quiet) 1f else 0f) + 0.12f * clamp(a.novelty * 2f)
                scores[10] = 0.10f + 0.26f * calm + 0.14f * v
                for (i in listOf(2, 7, 8, 9, 11)) scores[i] = 0f
            }
            AtmosphereStyle.DREAMSCAPE -> {
                val quiet = sec == SectionType.BREAK || sec == SectionType.BRIDGE || sec == SectionType.INTRO
                val lift = sec == SectionType.CHORUS || sec == SectionType.CLIMAX || a.event == MusicalEvent.DROP
                scores[1] = 0.16f + 0.20f * v + 0.16f * calm + 0.08f * a.brightness
                scores[2] = 0.14f + 0.22f * (1f - v) + 0.18f * e + 0.14f * a.novelty
                scores[3] = 0.12f + 0.20f * calm + 0.16f * v + 0.10f * (if (quiet) 1f else 0f)
                for (i in 4..6) scores[i] = 0f
                scores[7] = 0.32f + 0.26f * v + 0.18f * a.brightness + 0.14f * calm + 0.14f * (if (lift) 1f else 0f)
                scores[8] = 0.26f + 0.18f * e + 0.20f * calm + 0.14f * (1f - v) + 0.12f * a.novelty
                scores[9] = 0.28f + 0.24f * calm + 0.18f * v + 0.12f * a.dynamics + 0.10f * (if (quiet) 1f else 0f)
                scores[10] = 0.14f + 0.24f * calm + 0.16f * (1f - v)
                scores[11] = 0f
            }
        }
    }

    private fun clamp(v: Float): Float = if (v.isFinite()) v.coerceIn(0f, 1f) else 0f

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
 * v0.19 orchestration of the three layers: analysis → direction → smoothed target levels.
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
            )
            lastSummary = s
            return s
        }

        val outcome = director.decide(a, style, nowMs)
        var rising = false
        var falling = false
        for (i in 0 until AtmosphereLibrary.SIZE) {
            val target = if (outcome.noOp) 0f else outcome.levels[i]
            val cur = current[i]
            val next = when {
                target > cur -> { rising = true; rise(cur, target, dt, style.riseTauSec) }
                target < cur -> { falling = true; release(cur, target, dt, style.releaseTauSec) }
                else -> cur
            }
            current[i] = next
        }
        val any = current.any { it > 1e-4f }
        val active = activeTargets(style)
        val phase = when {
            !any -> "abstention"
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
        val s = AtmospherePlanSummary(
            timestampMs = nowMs, style = style, targets = active, peakLevel = peak,
            confidence = a.confidence, phase = phase, reason = reason,
            eventPending = event != null && !outcome.noOp, appliedToAudio = applied,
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
