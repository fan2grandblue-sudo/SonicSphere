package com.sonicsphere.core.atmosphere

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Artistic director of the atmosphere chain (control thread only).
 *
 * Maps fused [AtmosphereCue] + [AtmosphereStyle] to a target mix per library texture. Rules:
 *  - never guess: low confidence, unknown emotion, silence or clipping -> no atmosphere;
 *  - respect the song: Director selects at most one texture and no events;
 *  - minimise masking: textures that occupy the voice band duck when a voice anchor is detected;
 *  - avoid permanent, useless changes: minimum hold time between active-set changes.
 *
 * All working arrays are preallocated: [plan] never allocates.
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

    /** True when the style allows atmospheric events (Cinematic, Dreamscape). */
    var eventsEnabled: Boolean = false
        private set

    /** True when an atmospheric transition event is proposed on the last [plan] call. */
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

    /**
     * Computes the target mixes for [cue] under [style]. Returns the internal array (valid until
     * the next call; copy it if needed). Never allocates.
     */
    fun plan(cue: AtmosphereCue, style: AtmosphereStyle): FloatArray {
        eventPending = false
        eventsEnabled = style.allowsEvents
        target.fill(0f)
        if (cue.silence || cue.clipping || cue.confidence < minConfidence) return target
        if (!cue.valence.isFinite() || !cue.arousal.isFinite()) return target

        val arousal = cue.arousal.coerceIn(0f, 1f)
        val valence = cue.valence.coerceIn(0f, 1f)
        val energy = (0.65f * arousal + 0.35f * cue.energy.coerceIn(0f, 1f)).coerceIn(0f, 1f)

        // Candidate scores in 0..1 per texture (deterministic, explainable).
        scores[0] = (1f - energy) * 0.85f + (1f - valence) * 0.15f                    // sub_drone
        scores[1] = (0.45f + 0.55f * valence) * (1f - 0.5f * energy)                  // air_sheen
        scores[2] = (0.25f + 0.35f * (1f - valence)) * (0.35f + 0.65f * energy)       // night_haze
        scores[3] = (0.20f + 0.50f * valence) * (1f - abs(energy - 0.55f) * 1.2f).coerceAtLeast(0f) // distant_choir

        // Voice protection: duck textures that share the 300 Hz - 4 kHz vocal band.
        if (cue.voiceAnchor) {
            for (i in 0 until AtmosphereLibrary.SIZE) {
                if (AtmosphereLibrary.textures[i].masksVoice) scores[i] *= 0.05f
            }
        }

        // Rank indices by score (deterministic selection sort, index tie-break).
        for (i in 0 until AtmosphereLibrary.SIZE) order[i] = i
        for (a in 0 until AtmosphereLibrary.SIZE) {
            for (b in a + 1 until AtmosphereLibrary.SIZE) {
                if (scores[order[b]] > scores[order[a]]) {
                    val tmp = order[a]; order[a] = order[b]; order[b] = tmp
                }
            }
        }

        // Candidate set: highest scores above threshold, limited by the style.
        var candCount = 0
        for (k in 0 until min(style.maxTextures, AtmosphereLibrary.SIZE)) {
            val idx = order[k]
            if (scores[idx] < 0.30f) break
            picked[candCount++] = idx
        }

        // Hysteresis: the active set only changes after holdMs (avoids endless layer churn).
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

        // Transition events (Cinematic / Dreamscape only, bounded rate).
        if (style.allowsEvents && cue.transition && (cue.timestampMs - lastEventMs) >= 8_000L) {
            eventPending = true
            lastEventMs = cue.timestampMs
        }
        return target
    }
}

/**
 * Independent atmosphere bus (audio thread contract: no allocation, no lock, no I/O).
 *
 * It synthesises the library textures locally and renders them into its own buffers. The
 * original DSP chain is never restarted or rebuilt: the caller simply mixes this bus on top of
 * the music (or feeds it into the existing master stage). Textures are phase-coherent between
 * channels (mono compatible), band-limited and peak-bounded. A sidechain [musicPeak] keeps the
 * sum below [ceiling].
 */
class AtmosphereMixer(val sampleRate: Int, val ceiling: Float = 0.97f) {
    private val n = AtmosphereLibrary.SIZE
    private val mix = FloatArray(n)
    private val targetMix = FloatArray(n)
    private val smoothCoeff = (1f - exp(-1.0 / (sampleRate * 0.8))).toFloat() // ~0.8 s crossfade

    // Per-texture synthesis state (all preallocated).
    private val phase = DoubleArray(n)
    private val noiseState = LongArray(n) { 0x9E3779B97F4A7C15uL.toLong() + it * 0x100000001B3L }
    private val lpL = FloatArray(n)
    private val lpR = FloatArray(n)
    private val modPhase = DoubleArray(n)

    private var enabled = false
    private var bedPeak = 0f
    var processedBlocks: Long = 0L
        private set

    /** Enables or disables the whole bed. Disabling is immediate (next block is silent). */
    fun setEnabled(on: Boolean) {
        enabled = on
        if (!on) disableImmediate()
    }

    val isEnabled: Boolean get() = enabled

    /** Copies a director target (copy, no shared mutable state across threads). */
    fun setTarget(mixes: FloatArray) {
        val count = min(mixes.size, n)
        for (i in 0 until count) targetMix[i] = max(0f, mixes[i])
        for (i in count until n) targetMix[i] = 0f
    }

    /** Immediate deactivation: clears all texture state; the next rendered block is digital silence. */
    fun disableImmediate() {
        mix.fill(0f); targetMix.fill(0f)
        lpL.fill(0f); lpR.fill(0f)
        for (i in 0 until n) {
            phase[i] = 0.0; modPhase[i] = 0.0
            noiseState[i] = 0x9E3779B97F4A7C15uL.toLong() + i * 0x100000001B3L
        }
        bedPeak = 0f
    }

    fun reset() = disableImmediate()

    /**
     * Renders the atmosphere bed into [outL]/[outR] (overwrites them, does not read music).
     * [musicPeak] is the current sample peak of the music signal (0..1); the bed is ducked so
     * `musicPeak + bed <= ceiling`. Returns the bed sample peak actually written.
     */
    fun render(outL: FloatArray, outR: FloatArray, frames: Int, musicPeak: Float): Float {
        val mp = if (musicPeak.isFinite()) musicPeak.coerceIn(0f, 1f) else 0f
        if (!enabled) {
            for (i in 0 until frames) { outL[i] = 0f; outR[i] = 0f }
            bedPeak = 0f
            processedBlocks++
            return 0f
        }
        val headroom = max(0f, ceiling - mp)
        val room = min(headroom, 0.35f)
        var peak = 0f
        for (s in 0 until frames) {
            var l = 0f
            var r = 0f
            for (t in 0 until n) {
                // Per-sample smoothed mix (~0.8 s time constant): progressive crossfade.
                mix[t] += (targetMix[t] - mix[t]) * smoothCoeff
                val m = mix[t]
                if (m < 1e-5f) continue
                val tex = AtmosphereLibrary.textures[t]
                val sl: Float
                val sr: Float
                when (tex.kind) {
                    TextureKind.SUB_DRONE -> {
                        modPhase[t] += 2.0 * PI * 0.07 / sampleRate
                        val f1 = 55.0 + 4.0 * sin(modPhase[t])
                        phase[t] += 2.0 * PI * f1 / sampleRate
                        val v = (0.6 * sin(phase[t]) + 0.3 * sin(phase[t] * 1.5) + 0.1 * sin(phase[t] * 2.0)).toFloat()
                        val mono = v * tex.basePeak
                        val side = mono * (1f - tex.stereoCoherence) * 0.25f
                        sl = mono + side; sr = mono - side
                    }
                    TextureKind.AIR_SHEEN -> {
                        val c = correlatedNoise(t, tex.stereoCoherence)
                        val own = whiteNoise(t + 3 * n + 5)
                        lpL[t] += (c - lpL[t]) * 0.35f
                        val rIn = c * tex.stereoCoherence + own * sqrt(max(0f, 1f - tex.stereoCoherence * tex.stereoCoherence))
                        lpR[t] += (rIn - lpR[t]) * 0.35f
                        sl = ((c - lpL[t]) * tex.basePeak).coerceIn(-1f, 1f)
                        sr = ((rIn - lpR[t]) * tex.basePeak).coerceIn(-1f, 1f)
                    }
                    TextureKind.NIGHT_HAZE -> {
                        val c = correlatedNoise(t, tex.stereoCoherence)
                        val own = whiteNoise(t + 5 * n + 7)
                        lpL[t] += (c - lpL[t]) * 0.18f
                        val rIn = c * tex.stereoCoherence + own * sqrt(max(0f, 1f - tex.stereoCoherence * tex.stereoCoherence))
                        lpR[t] += (rIn - lpR[t]) * 0.18f
                        modPhase[t] += 2.0 * PI * 0.13 / sampleRate
                        val mod = (0.65 + 0.35 * sin(modPhase[t])).toFloat()
                        // Band-pass approximation: remove the low part and keep a low-passed top.
                        sl = ((lpL[t] - lpL[t] * 0.6f) * mod * tex.basePeak).coerceIn(-1f, 1f)
                        sr = ((lpR[t] - lpR[t] * 0.6f) * mod * tex.basePeak).coerceIn(-1f, 1f)
                    }
                    TextureKind.DISTANT_CHOIR -> {
                        modPhase[t] += 2.0 * PI * 4.2 / sampleRate
                        val vib = 1.0 + 0.004 * sin(modPhase[t])
                        phase[t] += 2.0 * PI * 261.63 * vib / sampleRate
                        val v = (0.42 * sin(phase[t]) + 0.22 * sin(phase[t] * 1.5)
                            + 0.14 * sin(phase[t] * 2.0) + 0.10 * sin(phase[t] * 2.5)).toFloat()
                        val mono = v * tex.basePeak * (0.8 + 0.2 * sin(modPhase[t] * 0.25)).toFloat()
                        val side = 0.08f * mono * sin(phase[t] * 0.5).toFloat() * (1f - tex.stereoCoherence)
                        sl = mono + side; sr = mono - side
                    }
                }
                l += sl * m
                r += sr * m
            }
            // Keep the bed strictly inside the available headroom (never masks or clips the music).
            if (l > room) l = room
            if (l < -room) l = -room
            if (r > room) r = room
            if (r < -room) r = -room
            outL[s] = l; outR[s] = r
            val a = max(abs(l), abs(r))
            if (a > peak) peak = a
        }
        bedPeak = peak
        processedBlocks++
        return peak
    }

    /** Sample peak of the last rendered block. */
    fun lastBlockPeak(): Float = bedPeak

    private fun whiteNoise(t: Int): Float {
        val slot = t % n
        var x = noiseState[slot]
        x = x xor (x shl 13); x = x xor (x ushr 7); x = x xor (x shl 17)
        noiseState[slot] = x
        return (((x ushr 40) and 0xFFFFFF).toInt() / 8388608f - 1f).coerceIn(-1f, 1f)
    }

    /** Noise with a controllable common component so channels stay correlated, never anti-phase. */
    private fun correlatedNoise(t: Int, coherence: Float): Float {
        val common = whiteNoise(t + 1)
        val own = whiteNoise(t + 11)
        return common * coherence + own * sqrt(max(0f, 1f - coherence * coherence))
    }
}
