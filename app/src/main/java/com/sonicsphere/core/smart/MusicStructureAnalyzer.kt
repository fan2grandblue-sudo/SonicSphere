package com.sonicsphere.core.smart

import kotlin.math.abs

/**
 * Deterministic music-structure analysis (v0.12).
 *
 * This is NOT machine learning and is not presented as AI. It extracts a small set of
 * objective, DSP-derived descriptors from the analysis metrics and the temporal memory:
 * energy envelope, density, rising/falling trend, section boundary likelihood and a
 * transition flag. It complements YAMNet (which provides acoustic tags) and feeds the
 * Artistic Director with stable, explainable cues.
 */
data class MusicStructureSnapshot(
    val energy: Float,
    val density: Float,
    val trendDb: Float,
    val section: SectionType,
    val transitionLikelihood: Float,
    val isTransition: Boolean,
    val rising: Boolean,
    val falling: Boolean,
)

class MusicStructureAnalyzer(
    private val transitionThresholdDb: Float = 2.5f,
    private val historySize: Int = 12,
) {
    private val energyHistory = ArrayDeque<Float>()
    private var lastEnergy: Float = 0f
    private var lastSection: SectionType = SectionType.UNKNOWN

    fun reset() {
        energyHistory.clear()
        lastEnergy = 0f
        lastSection = SectionType.UNKNOWN
    }

    fun update(m: AnalysisMetrics, mem: MemorySnapshot, section: SectionType, nowMs: Long): MusicStructureSnapshot {
        val energy = if (m.valid) clamp01((m.rmsDb + 42f) / 32f) else 0f
        val density = if (m.valid) clamp01(m.midRatio + m.highRatio) else 0f
        energyHistory.addLast(energy)
        while (energyHistory.size > historySize) energyHistory.removeFirst()

        val avgEnergy = if (energyHistory.isNotEmpty()) energyHistory.average().toFloat() else energy
        val trend = mem.energyTrendDb
        val rising = trend >= transitionThresholdDb
        val falling = trend <= -transitionThresholdDb

        // Transition likelihood: combines energy delta, novelty and section change.
        val energyDelta = energy - lastEnergy
        val novelty = clamp01(mem.novelty)
        val sectionChanged = section != lastSection && section != SectionType.UNKNOWN && lastSection != SectionType.UNKNOWN
        val likelihood = clamp01(
            0.4f * clamp01(abs(energyDelta) / 0.25f) +
            0.35f * novelty +
            0.25f * (if (sectionChanged) 1f else 0f)
        )
        val isTransition = likelihood >= 0.55f

        lastEnergy = energy
        lastSection = section

        return MusicStructureSnapshot(
            energy = energy,
            density = density,
            trendDb = trend,
            section = section,
            transitionLikelihood = likelihood,
            isTransition = isTransition,
            rising = rising,
            falling = falling,
        )
    }

    private fun clamp01(v: Float): Float = if (v.isNaN()) 0f else v.coerceIn(0f, 1f)
}
