package com.sonicsphere.core.smart

import kotlin.math.abs

/**
 * Real temporal fusion for the musical understanding (v0.12).
 *
 * This is NOT a machine-learning model: it is a deterministic, multi-scale fusion that
 * stabilises the (acoustic or ML) hypotheses produced by [MusicalUnderstandingEngine].
 * It keeps a short and a long history, applies confidence-weighted exponential smoothing,
 * detects genuine transitions vs. point noise, resolves contradictory predictions and
 * exposes a hysteresis gate so the Artistic Director never chases a single frame.
 *
 * It runs on the control thread only and never blocks the audio thread.
 */
data class TemporalSnapshot(
    val timestampMs: Long,
    val hypotheses: List<AtmosphereHypothesis>,
    val energy: Float,
    val confidence: Float,
)

data class TemporalFusionResult(
    val hypotheses: List<AtmosphereHypothesis>,
    val transition: Boolean,
    val transitionStrength: Float,
    val stableTop: Atmosphere,
    val confidence: Float,
    val shortScale: Map<Atmosphere, Float>,
    val longScale: Map<Atmosphere, Float>,
)

class TemporalFusion(
    private val shortWindowMs: Long = 3_000L,
    private val longWindowMs: Long = 15_000L,
    private val transitionThreshold: Float = 0.35f,
    private val minConfidence: Float = 0.05f,
) {
    private val history = ArrayDeque<TemporalSnapshot>()
    private val smoothedShort = LinkedHashMap<Atmosphere, Float>()
    private val smoothedLong = LinkedHashMap<Atmosphere, Float>()
    private var lastTop: Atmosphere = Atmosphere.UNKNOWN
    private var lastTopMs: Long = 0L
    private var transitionCooldownMs: Long = 0L

    fun reset() {
        history.clear()
        smoothedShort.clear()
        smoothedLong.clear()
        lastTop = Atmosphere.UNKNOWN
        lastTopMs = 0L
        transitionCooldownMs = 0L
    }

    fun update(s: TemporalSnapshot): TemporalFusionResult {
        val ts = if (s.timestampMs > 0L) s.timestampMs else System.currentTimeMillis()
        // Drop stale entries outside the long window.
        while (history.isNotEmpty() && ts - history.first().timestampMs > longWindowMs) {
            history.removeFirst()
        }
        history.addLast(s)

        // Confidence-weighted alpha: low confidence → slow adaptation.
        val conf = s.confidence.coerceIn(0f, 1f)
        val alphaShort = (0.18f + 0.32f * conf).coerceIn(0.05f, 0.55f)
        val alphaLong = (0.05f + 0.12f * conf).coerceIn(0.02f, 0.25f)

        // Ensure all atmospheres present.
        for (a in Atmosphere.values()) {
            if (a == Atmosphere.UNKNOWN) continue
            if (a !in smoothedShort) smoothedShort[a] = 0f
            if (a !in smoothedLong) smoothedLong[a] = 0f
        }

        // Apply EMA per atmosphere from the incoming hypotheses.
        val incoming = LinkedHashMap<Atmosphere, Float>()
        for (a in Atmosphere.values()) if (a != Atmosphere.UNKNOWN) incoming[a] = 0f
        for (h in s.hypotheses) {
            if (h.atmosphere in incoming && h.probability.isFinite()) {
                incoming[h.atmosphere] = (incoming[h.atmosphere] ?: 0f) + h.probability.coerceIn(0f, 1f)
            }
        }
        // Normalise incoming to a distribution (defensive).
        val inSum = incoming.values.sum().coerceAtLeast(1e-6f)
        for (a in incoming.keys) incoming[a] = (incoming[a] ?: 0f) / inSum

        for (a in incoming.keys) {
            val target = incoming.getValue(a)
            val prevS = smoothedShort.getValue(a)
            val prevL = smoothedLong.getValue(a)
            smoothedShort[a] = prevS + alphaShort * (target - prevS)
            smoothedLong[a] = prevL + alphaLong * (target - prevL)
        }

        // Multi-scale fusion: short for reactivity, long for stability.
        val fused = LinkedHashMap<Atmosphere, Float>()
        for (a in incoming.keys) {
            val sh = smoothedShort.getValue(a)
            val ln = smoothedLong.getValue(a)
            // Weight short more when energy is rising (novelty), long otherwise.
            val energyTrend = s.energy.coerceIn(0f, 1f)
            val wShort = (0.45f + 0.25f * energyTrend).coerceIn(0.30f, 0.75f)
            val wLong = 1f - wShort
            fused[a] = (wShort * sh + wLong * ln).coerceAtLeast(0f)
        }
        // Re-normalise fused.
        val fSum = fused.values.sum().coerceAtLeast(1e-6f)
        for (a in fused.keys) fused[a] = fused.getValue(a) / fSum

        // Transition detection: compare top of short vs. long scale.
        val shortTop = fused.maxByOrNull { it.value }?.key ?: Atmosphere.UNKNOWN
        val longTop = smoothedLong.maxByOrNull { it.value }?.key ?: Atmosphere.UNKNOWN
        val disagreement = if (shortTop != longTop && shortTop != Atmosphere.UNKNOWN && longTop != Atmosphere.UNKNOWN) {
            abs(fused.getValue(shortTop) - smoothedLong.getValue(shortTop))
        } else 0f
        val recentSwitch = ts - lastTopMs
        val transition = shortTop != lastTop && recentSwitch >= transitionCooldownMs &&
            (fused.getValue(shortTop) - (smoothedLong[shortTop] ?: 0f)) >= transitionThreshold
        if (transition) {
            lastTop = shortTop
            lastTopMs = ts
            transitionCooldownMs = 1_500L
        } else {
            transitionCooldownMs = (transitionCooldownMs - (ts - (lastTopMs.coerceAtLeast(ts - 1000L)))).coerceAtLeast(0L)
        }
        val transitionStrength = disagreement.coerceIn(0f, 1f)

        // Conflict resolution: if short and long disagree strongly, reduce confidence.
        val conflict = if (shortTop != longTop) 1f - (fused.getValue(shortTop) * (smoothedLong[longTop] ?: 0f)) else 0f
        val outConf = (conf * (1f - 0.4f * conflict.coerceIn(0f, 1f))).coerceIn(minConfidence, 1f)

        // Build output hypotheses sorted desc.
        val outHyps = fused.entries
            .filter { it.key != Atmosphere.UNKNOWN }
            .map { AtmosphereHypothesis(it.key, it.value.coerceIn(0f, 1f)) }
            .sortedByDescending { it.probability }

        return TemporalFusionResult(
            hypotheses = outHyps,
            transition = transition,
            transitionStrength = transitionStrength,
            stableTop = if (transition) shortTop else (if (lastTop != Atmosphere.UNKNOWN) lastTop else shortTop),
            confidence = outConf,
            shortScale = LinkedHashMap(smoothedShort),
            longScale = LinkedHashMap(smoothedLong),
        )
    }
}
