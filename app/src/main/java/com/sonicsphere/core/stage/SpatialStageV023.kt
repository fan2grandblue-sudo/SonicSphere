package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.dsp.DspMath
import com.sonicsphere.core.dsp.ReverbUnit
import com.sonicsphere.core.spatial.SpatialUnit
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * v0.23 — SMART Cinematic stage bus (audio-thread contract: no allocation, no lock, no I/O).
 *
 * A small polyphonic one-shot stage: every voice synthesises one [StageSound] through
 * [VoiceSynth] and places it in space with the EXISTING spatial primitives of Sonic Sphere:
 *  - [SpatialUnit]: HRTF-lite panner (equal-power pan with a far-ear bed, inter-aural delay,
 *    head-shadow low-pass, distance attenuation and air absorption);
 *  - [StageMovement.pose]: deterministic trajectories (also based on the orbit family used by
 *    4D/8D/16D layers);
 *  - [ReverbUnit]: ONE shared Freeverb-style reverb fed by a per-voice send (no cascade, no
 *    double reverb; the reverb only returns the stage sends, never the music).
 *
 * There is NO continuous bed in this bus: if no cue is active and the reverb tail is silent,
 * the output is exact digital silence. This is what removes the permanent hiss of v0.22.
 * The stage bus is mixed BEFORE the final safety limiter by EngineCore, under a music-priority
 * headroom rule (the music is never degraded to make room for an effect).
 */
class SpatialStageV023(val sampleRate: Int, val maxFrames: Int = 2048) : StageBus {
    companion object {
        const val MAX_VOICES = 8
        const val SUB_BLOCK = 64
        const val STAGE_CEILING_CINEMATIC = 0.34f
        const val STAGE_CEILING_DREAMSCAPE = 0.32f
        const val STAGE_CEILING_DEFAULT = 0.32f
    }

    private inner class Voice {
        var active = false
        var soundOrdinal = 0
        var movementOrdinal = 0
        var pos = 0
        var len = 1
        var gain = 1f
        var phase = 0f
        var seed = 1
        var reverbSend = 0.5f
        var startOrder = 0L
        val unit = SpatialUnit(sampleRate, SUB_BLOCK)
        val synth = VoiceState()
    }

    private val voices = Array(MAX_VOICES) { Voice() }
    private val mono = FloatArray(SUB_BLOCK)
    private val panL = FloatArray(SUB_BLOCK)
    private val panR = FloatArray(SUB_BLOCK)
    private val sendBuf = FloatArray(maxFrames)
    private val dryL = FloatArray(maxFrames)
    private val dryR = FloatArray(maxFrames)
    private val wetL = FloatArray(maxFrames)
    private val wetR = FloatArray(maxFrames)
    private val pose = FloatArray(5)
    private val reverb = ReverbUnit(sampleRate, maxFrames)

    @Volatile private var enabled = false
    @Volatile private var styleOrdinal = -1
    private var orderCounter = 0L
    private var tailEnergy = 0f
    private var blockPeak = 0f
    private var blockRms = 0f
    @Volatile private var lastSoundOrdinal = -1
    @Volatile private var lastMovementOrdinal = -1
    @Volatile private var cuesPlayed = 0L
    @Volatile private var cuesCompleted = 0L
    @Volatile private var cuesDropped = 0L
    @Volatile private var activeCount = 0
    @Volatile private var renderedCueMask = 0
    @Volatile private var lastCueSound: IntArray = IntArray(0)

    override val isEnabled: Boolean get() = enabled

    override fun style(): AtmosphereStyle? = AtmosphereStyle.entries.getOrNull(styleOrdinal)

    override fun setStyle(style: AtmosphereStyle?) {
        styleOrdinal = style?.ordinal ?: -1
    }

    /** Enabling starts the stage; disabling is immediate (next block is exact digital silence). */
    override fun setEnabled(on: Boolean) {
        enabled = on
        if (!on) clearState()
    }

    override fun reset() = clearState()

    private fun clearState() {
        for (v in voices) {
            v.active = false; v.pos = 0; v.len = 1
            v.unit.reset(); v.synth.reset(1)
        }
        reverb.reset()
        tailEnergy = 0f
        blockPeak = 0f; blockRms = 0f
        activeCount = 0
        renderedCueMask = 0
    }

    /**
     * Starts one cue on the audio thread. [gain] is clamped to 0.2..1.25. Returns true when the
     * cue was accepted. If all voices are busy the oldest voice is stolen (bounded polyphony,
     * never a denial of a musical event; the stolen voice is counted).
     */
    override fun trigger(soundOrdinal: Int, movementOrdinal: Int, gain: Float, phase: Float, seed: Int): Boolean {
        if (!enabled) return false
        val sound = StageSound.entries.getOrNull(soundOrdinal) ?: return false
        val movement = StageMovement.entries.getOrNull(movementOrdinal) ?: StageMovement.CENTER_BURST
        var slot = -1
        for (i in 0 until MAX_VOICES) if (!voices[i].active) { slot = i; break }
        if (slot < 0) {
            var oldest = Long.MAX_VALUE
            for (i in 0 until MAX_VOICES) {
                if (voices[i].startOrder < oldest) { oldest = voices[i].startOrder; slot = i }
            }
            cuesDropped++
        }
        val v = voices[slot]
        v.active = true
        v.soundOrdinal = sound.ordinal
        v.movementOrdinal = movement.ordinal
        v.pos = 0
        v.len = (sound.durationSec * sampleRate).toInt().coerceAtLeast(64)
        v.gain = if (gain.isFinite()) gain.coerceIn(0.2f, 1.25f) else 1f
        v.phase = if (phase.isFinite()) phase.coerceIn(0f, 1f) else 0f
        v.seed = seed
        v.reverbSend = sound.reverbSend
        v.startOrder = ++orderCounter
        v.unit.reset()
        v.synth.reset(seed)
        lastSoundOrdinal = sound.ordinal
        lastMovementOrdinal = movement.ordinal
        cuesPlayed++
        return true
    }

    private fun ceilingForStyle(): Float = when (style()) {
        AtmosphereStyle.CINEMATIC -> STAGE_CEILING_CINEMATIC
        AtmosphereStyle.DREAMSCAPE -> STAGE_CEILING_DREAMSCAPE
        else -> STAGE_CEILING_DEFAULT
    }

    /**
     * Renders the stage bus (dry stage voices + single reverb return) into [outL]/[outR].
     * Returns the sample peak of the block. Allocation-free.
     */
    override fun render(outL: FloatArray, outR: FloatArray, frames: Int): Float {
        val n = min(frames, maxFrames)
        if (!enabled) {
            for (i in 0 until n) { outL[i] = 0f; outR[i] = 0f }
            blockPeak = 0f; blockRms = 0f; activeCount = 0; renderedCueMask = 0
            return 0f
        }
        val st = style()
        // One shared reverb; parameters follow the style identity (never stacked).
        reverb.roomSize = when (st) {
            AtmosphereStyle.DREAMSCAPE -> 0.88f
            AtmosphereStyle.CINEMATIC -> 0.80f
            else -> 0.82f
        }
        reverb.damping = when (st) {
            AtmosphereStyle.DREAMSCAPE -> 0.34f
            AtmosphereStyle.CINEMATIC -> 0.44f
            else -> 0.40f
        }
        reverb.width = 0.94f
        reverb.preDelayMs = when (st) {
            AtmosphereStyle.DREAMSCAPE -> 42f
            AtmosphereStyle.CINEMATIC -> 26f
            else -> 32f
        }
        for (i in 0 until n) { dryL[i] = 0f; dryR[i] = 0f; sendBuf[i] = 0f }

        var mask = 0
        var count = 0
        var sendEnergy = 0f
        for (vi in 0 until MAX_VOICES) {
            val v = voices[vi]
            if (!v.active) continue
            val sound = StageSound.entries[v.soundOrdinal]
            val movement = StageMovement.entries[v.movementOrdinal]
            mask = mask or (1 shl v.soundOrdinal.coerceIn(0, 30))
            var off = 0
            while (off < n && v.active) {
                val sub = min(SUB_BLOCK, n - off)
                val invSr = 1f / sampleRate
                for (i in 0 until sub) {
                    val t = (v.pos + i) * invSr
                    mono[i] = VoiceSynth.sample(sound, t, v.synth, sampleRate)
                }
                val p = ((v.pos + sub * 0.5f) / v.len.toFloat()).coerceIn(0f, 1f)
                movement.pose(p, v.phase, pose)
                val spread = pose[3]
                val moveGain = pose[4]
                // Reuse of the existing HRTF-lite panner: mono cue, bounded pan, ITD, head shadow,
                // distance air absorption. stereoKeep = 0 because the cue is a point source.
                v.unit.process(mono, mono, panL, panR, 0, sub, pose[0], pose[1], pose[2], 0f, 0.85f)
                val g = v.gain * moveGain
                val sendGain = v.reverbSend * (0.72f + 0.75f * spread) * v.gain
                for (i in 0 until sub) {
                    val l = panL[i] * g
                    val r = panR[i] * g
                    dryL[off + i] += l
                    dryR[off + i] += r
                    val s = (mono[i] * sendGain)
                    sendBuf[off + i] += s
                    sendEnergy += s * s
                }
                off += sub
                v.pos += sub
                if (v.pos >= v.len) {
                    v.active = false
                    cuesCompleted++
                }
            }
            if (v.active) count++
        }
        activeCount = count
        renderedCueMask = mask

        // Reverb is computed from the stage sends only (never from the music).
        val sendRms = sqrt(sendEnergy / max(1, n))
        val hasReverb = sendRms > 1e-5f || tailEnergy > 1e-6f
        if (hasReverb) {
            reverb.processWet(sendBuf, sendBuf, wetL, wetR, n)
            val wetReturn = 0.85f
            var wetPeak = 0f
            for (i in 0 until n) {
                val wl = wetL[i] * wetReturn
                val wr = wetR[i] * wetReturn
                dryL[i] += wl
                dryR[i] += wr
                val aw = max(abs(wl), abs(wr))
                if (aw > wetPeak) wetPeak = aw
            }
            val decay = exp(-n.toFloat() / (sampleRate * 1.6f)).toFloat()
            tailEnergy = tailEnergy * decay + sendRms
            // Drain gate: once the tail block is below -90 dBFS and nothing is sent any more,
            // flush the shared reverb so the bus returns to exact digital silence (no residue
            // holding the bus "active", never a permanent bed).
            if (sendRms < 1e-6f && wetPeak < 3e-5f) {
                tailEnergy = 0f
                reverb.reset()
            } else if (tailEnergy < 1e-6f && sendRms < 1e-6f) {
                tailEnergy = 0f
                reverb.reset()
            }
        }

        // Transparent safety ceiling of the bus itself (knee at 80 % of the style ceiling).
        val cap = ceilingForStyle()
        val knee = cap * 0.80f
        val span = cap * 0.20f
        var peak = 0f
        var sumSq = 0.0
        for (i in 0 until n) {
            var l = dryL[i]
            var r = dryR[i]
            if (!l.isFinite()) l = 0f
            if (!r.isFinite()) r = 0f
            val al = abs(l); val ar = abs(r)
            if (al > knee) l = (if (l < 0f) -1f else 1f) * (knee + span * tanh((al - knee) / span))
            if (ar > knee) r = (if (r < 0f) -1f else 1f) * (knee + span * tanh((ar - knee) / span))
            outL[i] = l; outR[i] = r
            val a = max(abs(l), abs(r))
            if (a > peak) peak = a
            sumSq += l.toDouble() * l + r.toDouble() * r
        }
        blockPeak = peak
        blockRms = sqrt(sumSq / (2.0 * max(1, n))).toFloat()
        return peak
    }

    override fun activeVoices(): Int = activeCount
    override fun lastBlockPeak(): Float = blockPeak
    override fun lastBlockRms(): Float = blockRms
    override fun lastSoundKind(): Int = lastSoundOrdinal
    override fun lastMovementKind(): Int = lastMovementOrdinal
    override fun cuesPlayedCount(): Long = cuesPlayed
    override fun cuesCompletedCount(): Long = cuesCompleted
    override fun cuesDroppedCount(): Long = cuesDropped

    /** Bit mask (bit i = StageSound ordinal i) of the sounds that contributed in the last block. */
    override fun renderedSoundMask(): Int = renderedCueMask

    /** Distance / air-absorption helper used by tests (reuses the same SpatialUnit bounds). */
    fun distanceGain(distance: Float): Float = 1f / (1f + 0.5f * DspMath.clamp(distance, 0f, 1f))
}
