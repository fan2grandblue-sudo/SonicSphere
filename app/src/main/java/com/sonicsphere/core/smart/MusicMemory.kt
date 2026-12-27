package com.sonicsphere.core.smart

import com.sonicsphere.core.dsp.DspMath
import com.sonicsphere.core.modes.ModeId
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sqrt

/** The two SMART personalities (intelligence modes #23 and #24 of the V0.8 specification). */
enum class SmartPersonality(val label: String) {
    BALANCED("SMART Balanced"),
    IMMERSIVE("SMART Immersive");

    companion object {
        fun parse(text: String?): SmartPersonality =
            entries.firstOrNull { it.name.equals(text?.trim(), ignoreCase = true) } ?: BALANCED
    }
}

/** Estimated musical section. Always a probabilistic hypothesis, never a certainty. */
enum class SectionType(val label: String) {
    UNKNOWN("Indéterminé"),
    INTRO("Introduction"),
    VERSE("Couplet"),
    CHORUS("Refrain"),
    BRIDGE("Pont"),
    BREAK("Break / pause"),
    BUILD("Montée"),
    CLIMAX("Climax"),
    OUTRO("Conclusion"),
}

/** Estimated dominant element of the signal (heuristic, no source separation). */
enum class DominantElement(val label: String) {
    UNKNOWN("Indéterminé"),
    VOICE("voix estimée"),
    BASS("basses dominantes"),
    PERCUSSION("percussions estimées"),
    INSTRUMENTS("instruments / médiums-aigus"),
    MIXED("mix équilibré"),
}

/** One timed segment of the estimated structure. */
data class SectionSegment(val startMs: Long, val endMs: Long?, val section: SectionType, val confidence: Float)

/** Multi-window summary computed by [TemporalMemory]. All values are derived from real measurements. */
data class MemorySnapshot(
    val samples: Int = 0,
    val shortRmsDb: Float = -90f,
    val mediumRmsDb: Float = -90f,
    val longRmsDb: Float = -90f,
    /** Energy difference between the two halves of the last ~4 s (dB): positive = rising. */
    val energyTrendDb: Float = 0f,
    /** Short-term mean minus medium-window mean (dB): positive = sudden rise. */
    val energyJumpDb: Float = 0f,
    val fluxMean: Float = 0f,
    val fluxTrend: Float = 0f,
    val centroidMeanHz: Float = 0f,
    val lowMean: Float = 0f,
    val highMean: Float = 0f,
    val percussiveMean: Float = 0f,
    val onsetRateHz: Float = 0f,
    /** 0..1: how much the last ~1.3 s differs from the older ~2.5–6.5 s (feature distance). */
    val novelty: Float = 0f,
    /** 0..1: build-up pressure (rising energy, flux, centroid and level). */
    val tension: Float = 0f,
    val variationDb: Float = 0f,
    val durationMs: Long = 0L,
) {
    val ready: Boolean get() = samples >= 8
    val hasMedium: Boolean get() = samples >= TemporalMemory.MEDIUM
}

/**
 * Temporal memory of SMART: a bounded ring buffer fed once per analyzer hop (~43 ms at 48 kHz,
 * ~30 s of history) from which short (~1.3 s), medium (~8 s) and long (~20 s) windows are
 * compared. No allocation happens in [push]; [snapshot] allocates only its small result object.
 */
class TemporalMemory(val capacity: Int = 720) {
    companion object {
        const val SHORT = 30       // ~1.3 s
        const val MEDIUM = 186     // ~8 s
        const val LONG = 480       // ~20.5 s
        const val HOP_MS = 42.67f
    }

    private val rms = FloatArray(capacity) { -90f }
    private val flux = FloatArray(capacity)
    private val centroid = FloatArray(capacity)
    private val low = FloatArray(capacity)
    private val high = FloatArray(capacity)
    private val perc = FloatArray(capacity)
    private val onset = FloatArray(capacity)
    private var pos = 0
    private var count = 0
    private var lastStamp = Long.MIN_VALUE

    fun clear() {
        pos = 0
        count = 0
        lastStamp = Long.MIN_VALUE
        rms.fill(-90f)
        flux.fill(0f)
        centroid.fill(0f)
        low.fill(0f)
        high.fill(0f)
        perc.fill(0f)
        onset.fill(0f)
    }

    /** Stores one analyzer snapshot. Duplicate snapshots (same timestamp) are ignored. */
    fun push(m: AnalysisMetrics): Boolean {
        if (!m.valid || m.updatedAtMs == lastStamp) return false
        lastStamp = m.updatedAtMs
        rms[pos] = m.rmsDb
        flux[pos] = m.spectralFlux
        centroid[pos] = m.spectralCentroidHz
        low[pos] = m.lowRatio
        high[pos] = m.highRatio
        perc[pos] = m.percussiveness
        onset[pos] = m.onsetRateHz
        pos = (pos + 1) % capacity
        if (count < capacity) count++
        return true
    }

    private fun idx(back: Int): Int {
        var i = (pos - 1 - back) % capacity
        if (i < 0) i += capacity
        return i
    }

    /** Mean of the last [n] samples (clamped to the stored count). */
    private fun mean(arr: FloatArray, n: Int): Float {
        val k = n.coerceAtMost(count)
        if (k <= 0) return 0f
        var s = 0f
        for (b in 0 until k) s += arr[idx(b)]
        return s / k
    }

    /** Mean of samples in [fromBack, toBack) (0 = newest). */
    private fun meanRange(arr: FloatArray, fromBack: Int, toBack: Int): Float {
        val from = fromBack.coerceAtMost(count)
        val to = toBack.coerceAtMost(count)
        if (to <= from) return 0f
        var s = 0f
        for (b in from until to) s += arr[idx(b)]
        return s / (to - from)
    }

    fun snapshot(): MemorySnapshot {
        if (count == 0) return MemorySnapshot()
        val shortN = SHORT.coerceAtMost(count)
        val medN = MEDIUM.coerceAtMost(count)
        val shortRms = mean(rms, shortN)
        val mediumRms = mean(rms, medN)
        val longRms = mean(rms, LONG.coerceAtMost(count))
        val half = 24
        val energyTrend = if (count >= 2 * half) mean(rms, half) - meanRange(rms, half, 2 * half) else 0f
        val energyJump = if (count >= MEDIUM) shortRms - mediumRms else 0f
        val fluxRecent = mean(flux, shortN)
        val fluxOld = meanRange(flux, shortN, (SHORT * 3).coerceAtMost(count))
        val fluxMean = meanRange(flux, 0, MEDIUM.coerceAtMost(count))
        val centRecent = mean(centroid, shortN)
        val centOld = meanRange(centroid, shortN, (SHORT * 3).coerceAtMost(count))

        // Novelty: distance between the last ~1.3 s and the older ~2.5–6.5 s window.
        var novelty = 0f
        if (count >= SHORT * 3) {
            fun d(a: Float, b: Float, scale: Float): Float {
                val x = (a - b) / scale
                return x * x
            }
            val dRms = d(mean(rms, shortN), meanRange(rms, shortN, SHORT * 3), 8f)
            val dFlux = d(fluxRecent, fluxOld, 0.05f)
            val dCent = d(ln(max(centRecent, 80f)), ln(max(centOld, 80f)), 0.55f)
            val dLow = d(mean(low, shortN), meanRange(low, shortN, SHORT * 3), 0.22f)
            val dHigh = d(mean(high, shortN), meanRange(high, shortN, SHORT * 3), 0.16f)
            val dPerc = d(mean(perc, shortN), meanRange(perc, shortN, SHORT * 3), 0.35f)
            novelty = DspMath.clamp(sqrt((dRms + dFlux + dCent + dLow + dHigh + dPerc) / 6f), 0f, 1f)
        }

        val rise = DspMath.clamp(energyTrend / 9f, 0f, 1f)
        val fluxRise = DspMath.clamp((fluxRecent - fluxOld) * 25f, 0f, 1f)
        val centRise = DspMath.clamp(ln(max(centRecent, 80f) / max(centOld, 80f)) / 0.7f, 0f, 1f)
        val loud = DspMath.clamp((shortRms + 30f) / 24f, 0f, 1f)
        val tension = DspMath.clamp(0.40f * rise + 0.20f * fluxRise + 0.20f * centRise + 0.20f * loud, 0f, 1f)

        // Variation of the RMS over the long window (standard deviation, dB).
        val longN = LONG.coerceAtMost(count)
        var variation = 0f
        if (longN >= 16) {
            val m = mean(rms, longN)
            var v = 0f
            for (b in 0 until longN) { val dd = rms[idx(b)] - m; v += dd * dd }
            variation = sqrt(v / longN)
        }

        return MemorySnapshot(
            samples = count,
            shortRmsDb = shortRms,
            mediumRmsDb = mediumRms,
            longRmsDb = longRms,
            energyTrendDb = energyTrend,
            energyJumpDb = energyJump,
            fluxMean = fluxMean,
            fluxTrend = fluxRecent - fluxOld,
            centroidMeanHz = mean(centroid, medN),
            lowMean = mean(low, medN),
            highMean = mean(high, medN),
            percussiveMean = mean(perc, medN),
            onsetRateHz = mean(onset, shortN),
            novelty = novelty,
            tension = tension,
            variationDb = variation,
            durationMs = (count * HOP_MS).toLong(),
        )
    }
}

/**
 * Heuristic structure tracker. It segments the stream with a novelty-based classifier and a
 * hold time, and keeps a bounded segment history. Outputs are estimates with a confidence.
 */
class StructureTracker {
    var current: SectionType = SectionType.UNKNOWN
        private set
    var confidence: Float = 0f
        private set
    var sinceMs: Long = 0L
        private set
    private var candidate: SectionType = SectionType.UNKNOWN
    private var candidateSinceMs = -1_000_000L
    private val segments = ArrayDeque<SectionSegment>()
    val history: List<SectionSegment> get() = segments.toList()

    fun reset() {
        current = SectionType.UNKNOWN
        confidence = 0f
        sinceMs = 0L
        candidate = SectionType.UNKNOWN
        candidateSinceMs = -1_000_000L
        segments.clear()
    }

    /** Pure classification of the current measurement against the temporal memory. */
    fun classify(m: AnalysisMetrics, mem: MemorySnapshot): SectionType {
        if (!m.valid) return SectionType.UNKNOWN
        if (m.silenceMs >= 1500L || m.rmsDb < -52f) return SectionType.BREAK
        val rhythmic = m.tempoConfidence >= 0.45f && m.tempoBpm >= 55f
        val dense = m.percussiveness >= 0.45f || m.onsetRateHz >= 1.6f || m.spectralFlux >= 0.10f
        val rising = mem.energyTrendDb >= 2.5f || mem.energyJumpDb >= 3f
        val falling = mem.energyTrendDb <= -2.5f || mem.energyJumpDb <= -3f
        val high = m.rmsDb > -19f && (!mem.hasMedium || m.rmsDb >= mem.mediumRmsDb + 1.0f)
        val early = mem.durationMs in 1..12_000L && mem.samples < 300
        if (rising && mem.tension >= 0.40f) return SectionType.BUILD
        if (falling) return if (mem.durationMs > 40_000L && m.rmsDb < mem.mediumRmsDb - 2f) SectionType.OUTRO else SectionType.BREAK
        if (early && m.rmsDb < -24f && !high) return SectionType.INTRO
        if (high && (rhythmic || dense || mem.tension >= 0.55f)) return SectionType.CLIMAX
        if (rhythmic && m.rmsDb >= -26f) {
            val fuller = mem.hasMedium && (m.rmsDb >= mem.longRmsDb + 0.5f || mem.highMean >= 0.06f)
            return if (fuller && (dense || m.crestDb < 14f)) SectionType.CHORUS else SectionType.VERSE
        }
        if (mem.novelty >= 0.45f && mem.hasMedium) return SectionType.BRIDGE
        if (early && rising) return SectionType.INTRO
        return SectionType.UNKNOWN
    }

    /** Advances the state machine. [nowMs] is the control-thread clock. */
    fun update(m: AnalysisMetrics, mem: MemorySnapshot, nowMs: Long): SectionType {
        if (!m.valid) return current
        val cand = classify(m, mem)
        if (cand != candidate) {
            candidate = cand
            candidateSinceMs = nowMs
        }
        val stableFor = nowMs - candidateSinceMs
        val hold = if (mem.novelty >= 0.55f || cand == SectionType.BREAK) 700L else 1400L
        if (cand != current && stableFor >= hold) {
            if (current != SectionType.UNKNOWN && segments.isNotEmpty()) {
                val last = segments.last()
                if (last.endMs == null) segments[segments.size - 1] = last.copy(endMs = nowMs)
            }
            current = cand
            sinceMs = nowMs
            confidence = DspMath.clamp(0.35f + 0.45f * mem.novelty + 0.2f * DspMath.clamp(mem.samples / 300f, 0f, 1f), 0.3f, 0.9f)
            if (cand != SectionType.UNKNOWN) {
                if (segments.size >= 16) segments.removeFirst()
                segments.addLast(SectionSegment(nowMs, null, cand, confidence))
            }
        }
        return current
    }
}

/** Director output: the concrete treatment advice for the current tick. */
data class DirectorAdvice(
    val profile: ModeId,
    val intensity: Float,
    val intervene: Boolean,
    val transitionMs: Int,
    val depthTarget: Float,
    val widthTarget: Float,
    val diffusionTarget: Float,
    val ambienceTarget: Float,
    val reasonSuffix: String,
    val personality: SmartPersonality,
    val section: SectionType,
    val sectionConfidence: Float,
    val dominant: DominantElement,
    val energyTrendDb: Float,
    val tension: Float,
    val novelty: Float,
)

/**
 * SMART Music Director: turns the base signal classification, the temporal memory and the
 * estimated section into a treatment decision according to the selected personality.
 *
 * Rules are deterministic and side-effect free. "Doing nothing" is an explicit outcome:
 * [DirectorAdvice.intervene] is false when nothing new is justified.
 */
object SmartDirector {

    fun dominantElement(m: AnalysisMetrics): DominantElement {
        if (!m.valid || m.rmsDb < -50f) return DominantElement.UNKNOWN
        return when {
            m.voiceScore >= 0.55f && m.voiceBandRatio >= 0.45f -> DominantElement.VOICE
            m.lowRatio >= 0.45f -> DominantElement.BASS
            (m.percussiveness >= 0.45f || m.onsetRateHz >= 1.8f) && m.highRatio + 0.5f * m.midRatio >= 0.45f -> DominantElement.PERCUSSION
            m.highRatio >= 0.18f || m.midRatio >= 0.6f -> DominantElement.INSTRUMENTS
            else -> DominantElement.MIXED
        }
    }

    @Suppress("LongParameterList", "CyclomaticComplexMethod")
    fun advise(
        base: SmartDecision,
        m: AnalysisMetrics,
        mem: MemorySnapshot,
        section: SectionType,
        sectionConfidence: Float,
        personality: SmartPersonality,
        config: SmartConfig,
        previous: SmartDecision?,
        voiceAnchor: Boolean,
    ): DirectorAdvice {
        val allowed = config.enabledProfiles
        fun pick(vararg ids: ModeId): ModeId? = ids.firstOrNull { it in allowed && it != ModeId.CUSTOM }
        val content = base.content
        val clip = base.clippingWarning || m.clipping || m.peak >= 0.999f
        val silence = content == ContentClass.SILENCE
        val energy = DspMath.clamp((m.rmsDb + 42f) / 32f, 0f, 1f)
        val dynamics = DspMath.clamp(m.dynamicSpreadDb / 14f, 0f, 1f)
        val density = DspMath.clamp(m.highRatio + 0.5f * m.midRatio, 0f, 1f)

        // ---- 1. Profile palette (never forces a profile that is not in enabledProfiles)
        var profile = base.profile
        if (clip) {
            profile = pick(ModeId.NIGHT, ModeId.LIMITER, ModeId.SPATIAL_3D) ?: base.profile
        } else if (!silence && !base.weakSignal && base.profile != ModeId.CUSTOM) {
            profile = when (personality) {
                SmartPersonality.BALANCED -> when (content) {
                    ContentClass.ENERGETIC -> pick(ModeId.MOTION_4D, ModeId.CONCERT, ModeId.SPATIAL_3D) ?: base.profile
                    ContentClass.RHYTHMIC -> pick(ModeId.MOTION_4D, ModeId.CONCERT, ModeId.SPATIAL_3D) ?: base.profile
                    ContentClass.ORCHESTRAL -> pick(ModeId.CONCERT, ModeId.IMMERSIVE_360, ModeId.SPATIAL_3D) ?: base.profile
                    else -> base.profile
                }
                SmartPersonality.IMMERSIVE -> when {
                    content == ContentClass.ENERGETIC || section == SectionType.CLIMAX ->
                        pick(ModeId.ORBIT_8D, ModeId.IMMERSIVE_360, ModeId.MOTION_4D) ?: base.profile
                    content == ContentClass.RHYTHMIC && (section == SectionType.CHORUS || m.rmsDb > -17f) ->
                        pick(ModeId.ORBIT_8D, ModeId.MOTION_4D) ?: base.profile
                    content == ContentClass.RHYTHMIC -> pick(ModeId.MOTION_4D, ModeId.ORBIT_8D) ?: base.profile
                    content == ContentClass.ORCHESTRAL -> pick(ModeId.IMMERSIVE_360, ModeId.CONCERT) ?: base.profile
                    content == ContentClass.CALM_MUSIC && m.rmsDb in -34f..-11f && !voiceAnchor ->
                        pick(ModeId.IMMERSIVE_360, ModeId.AMBIENT, ModeId.CONCERT, ModeId.SPATIAL_3D) ?: base.profile
                    else -> base.profile
                }
            }
        }

        // ---- 2. Intensity & transition
        val baseIntensity = base.intensity
        var intensity = baseIntensity
        var transitionMs = 1000
        when (personality) {
            SmartPersonality.BALANCED -> {
                intensity = when {
                    clip -> minOf(baseIntensity, 0.40f)
                    silence -> 0.35f
                    section == SectionType.CLIMAX && !voiceAnchor -> minOf(baseIntensity + 0.03f, 0.85f)
                    section == SectionType.BUILD && !voiceAnchor -> minOf(baseIntensity + 0.02f, 0.82f)
                    content == ContentClass.CALM_MUSIC -> baseIntensity * 0.90f
                    else -> minOf(baseIntensity * 0.94f, 0.82f)
                }
                transitionMs = 1200
            }
            SmartPersonality.IMMERSIVE -> {
                intensity = when {
                    clip -> minOf(baseIntensity, 0.40f)
                    silence -> 0.35f
                    section == SectionType.CLIMAX -> minOf(maxOf(baseIntensity, 0.85f) + 0.08f, 0.95f)
                    section == SectionType.BUILD -> minOf(maxOf(baseIntensity, 0.72f) + 0.08f, 0.92f)
                    content == ContentClass.CALM_MUSIC && !base.weakSignal -> minOf(baseIntensity + 0.04f, 0.80f)
                    else -> minOf(maxOf(baseIntensity, 0.72f), 0.92f)
                }
                transitionMs = 650
            }
        }

        // ---- 3. Space targets (depth / width / diffusion / ambience)
        var tDepth = 0f
        var tWidth = 0f
        var tDiff = 0f
        var tAmb = 0f
        val calmSignal = m.silenceMs >= 1500L || m.rmsDb < -55f
        if (!calmSignal) {
            val transitionBoost = if (mem.hasMedium) DspMath.clamp((abs(mem.energyJumpDb) - 3f) / 9f, 0f, 1f) else 0f
            val tension = mem.tension
            if (personality == SmartPersonality.BALANCED) {
                tDepth = (0.22f + 0.24f * energy + 0.12f * dynamics + 0.08f * tension).coerceIn(0f, 0.52f)
                tWidth = (0.18f + 0.18f * energy + 0.16f * density - 0.12f * m.lowRatio + 0.05f * tension).coerceIn(0f, 0.42f)
                tDiff = (0.10f + 0.18f * dynamics + 0.12f * transitionBoost + 0.06f * tension).coerceIn(0f, 0.32f)
                if (section == SectionType.BUILD || section == SectionType.CLIMAX) {
                    tDepth = (tDepth + 0.04f).coerceAtMost(0.55f)
                    tWidth = (tWidth + 0.03f).coerceAtMost(0.45f)
                }
            } else {
                tDepth = (0.30f + 0.34f * energy + 0.16f * dynamics + 0.10f * tension + 0.06f * transitionBoost).coerceIn(0f, 0.85f)
                tWidth = (0.26f + 0.30f * energy + 0.24f * density - 0.14f * m.lowRatio + 0.08f * tension).coerceIn(0f, 0.75f)
                tDiff = (0.16f + 0.26f * dynamics + 0.20f * transitionBoost + 0.14f * tension).coerceIn(0f, 0.65f)
                tAmb = (0.10f + 0.35f * dynamics + 0.30f * transitionBoost + 0.25f * tension).coerceIn(0f, 0.85f)
            }
        }
        if (clip) { tDepth *= 0.5f; tWidth *= 0.4f; tDiff *= 0.5f; tAmb *= 0.3f }
        if (voiceAnchor) { tWidth *= 0.35f; tDepth *= 0.65f; tDiff *= 0.6f; tAmb *= 0.4f }
        if (clip || silence) { tDepth = 0f; tWidth = 0f; tDiff = 0f; tAmb = 0f }

        // ---- 4. Intervene or not ("savoir ne rien faire")
        val prevProfile = previous?.profile
        val sameProfile = previous != null && profile == prevProfile
        val sameContent = previous != null && previous.content == content
        val quietSection = section == SectionType.UNKNOWN || section == SectionType.VERSE || section == SectionType.CHORUS
        val noveltyLimit = if (personality == SmartPersonality.BALANCED) 0.16f else 0.10f
        val intervene = when {
            previous == null -> true
            clip || silence -> false
            sameProfile && sameContent && mem.ready && quietSection && mem.novelty < noveltyLimit && abs(mem.energyTrendDb) < 2.0f -> false
            else -> true
        }
        if (!intervene && previous != null && !clip && !silence) {
            // Do nothing new: keep the intensity close to the current one, let the smoothing do the rest.
            intensity = previous.intensity + (intensity - previous.intensity) * 0.4f
        }
        intensity = DspMath.clamp(intensity, 0.2f, 1f)

        val dominant = dominantElement(m)
        val bits = ArrayList<String>(4)
        bits += personality.label
        if (section != SectionType.UNKNOWN && sectionConfidence >= 0.25f) bits += "section estimée : ${section.label.lowercase()}"
        else if (mem.hasMedium) bits += "structure indéterminée"
        if (dominant != DominantElement.UNKNOWN) bits += dominant.label
        if (!intervene && previous != null && !clip && !silence) bits += "aucune nouvelle intervention"
        val suffix = " · " + bits.joinToString(" · ")

        return DirectorAdvice(
            profile = profile,
            intensity = intensity,
            intervene = intervene,
            transitionMs = transitionMs,
            depthTarget = tDepth,
            widthTarget = tWidth,
            diffusionTarget = tDiff,
            ambienceTarget = tAmb,
            reasonSuffix = suffix,
            personality = personality,
            section = section,
            sectionConfidence = if (section == SectionType.UNKNOWN) 0f else sectionConfidence,
            dominant = dominant,
            energyTrendDb = mem.energyTrendDb,
            tension = mem.tension,
            novelty = mem.novelty,
        )
    }
}
