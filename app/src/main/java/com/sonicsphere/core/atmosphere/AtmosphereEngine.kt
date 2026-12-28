package com.sonicsphere.core.atmosphere

import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Legacy v0.15 director of the atmosphere chain (control thread only), kept intact for its
 * dedicated regression tests. v0.19 uses [SoundDirectionEngine] + [SmartImmersiveSystem].
 */
class AtmosphereDirector(
    private val minConfidence: Float = 0.25f,
    private val holdMs: Long = 12_000L,
) {
    private val target = FloatArray(AtmosphereLibrary.SIZE)
    private val scores = FloatArray(AtmosphereLibrary.SIZE)
    private val order = IntArray(AtmosphereLibrary.SIZE)
    private val picked = IntArray(AtmosphereLibrary.SIZE)
    private val activeIdx = IntArray(AtmosphereLibrary.SIZE)
    private var activeCount = 0
    private var hasSwitched = false
    private var lastSwitchMs: Long = 0L
    private var lastEventMs: Long = Long.MIN_VALUE / 4

    var eventsEnabled: Boolean = false
        private set
    var eventPending: Boolean = false
        private set

    fun reset() {
        target.fill(0f)
        lastSwitchMs = 0L
        hasSwitched = false
        activeCount = 0
        activeIdx.fill(0)
        lastEventMs = Long.MIN_VALUE / 4
        eventPending = false
        eventsEnabled = false
    }

    fun plan(cue: AtmosphereCue, style: AtmosphereStyle): FloatArray {
        eventPending = false
        eventsEnabled = style.allowsEvents
        target.fill(0f)
        if (cue.silence || cue.clipping || cue.confidence < minConfidence) return target
        if (!cue.valence.isFinite() || !cue.arousal.isFinite()) return target

        val arousal = cue.arousal.coerceIn(0f, 1f)
        val valence = cue.valence.coerceIn(0f, 1f)
        val energy = (0.65f * arousal + 0.35f * cue.energy.coerceIn(0f, 1f)).coerceIn(0f, 1f)

        scores.fill(0f)
        scores[0] = (1f - energy) * 0.85f + (1f - valence) * 0.15f
        scores[1] = (0.45f + 0.55f * valence) * (1f - 0.5f * energy)
        scores[2] = (0.25f + 0.35f * (1f - valence)) * (0.35f + 0.65f * energy)
        scores[3] = (0.20f + 0.50f * valence) * (1f - abs(energy - 0.55f) * 1.2f).coerceAtLeast(0f)

        if (cue.voiceAnchor) {
            for (i in 0 until AtmosphereLibrary.SIZE) {
                if (AtmosphereLibrary.textures[i].masksVoice) scores[i] *= 0.05f
            }
        }

        for (i in 0 until AtmosphereLibrary.SIZE) order[i] = i
        for (a in 0 until AtmosphereLibrary.SIZE) {
            for (b in a + 1 until AtmosphereLibrary.SIZE) {
                if (scores[order[b]] > scores[order[a]]) {
                    val tmp = order[a]; order[a] = order[b]; order[b] = tmp
                }
            }
        }

        var candCount = 0
        for (k in 0 until min(style.maxTextures, AtmosphereLibrary.SIZE)) {
            val idx = order[k]
            if (scores[idx] < 0.30f) break
            picked[candCount++] = idx
        }

        val withinHold = hasSwitched && (cue.timestampMs - lastSwitchMs) in 0 until holdMs
        if (!withinHold) {
            var changed = candCount != activeCount
            if (!changed) {
                for (k in 0 until candCount) if (picked[k] != activeIdx[k]) { changed = true; break }
            }
            if (changed) {
                hasSwitched = true
                lastSwitchMs = cue.timestampMs
                activeCount = candCount
                for (k in 0 until candCount) activeIdx[k] = picked[k]
            }
        }

        val scale = style.maxBedLevel * (0.55f + 0.45f * cue.confidence.coerceIn(0f, 1f))
        for (k in 0 until activeCount) {
            val idx = activeIdx[k]
            target[idx] = scores[idx].coerceIn(0f, 1f) * scale
        }

        if (style.allowsEvents && cue.transition && (cue.timestampMs - lastEventMs) >= 8_000L) {
            eventPending = true
            lastEventMs = cue.timestampMs
        }
        return target
    }
}
