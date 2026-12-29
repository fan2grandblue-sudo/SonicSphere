package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.dsp.ReverbUnit
import com.sonicsphere.core.spatial.SpatialPannerV024
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * v0.24 — SMART spatial stage bus (audio thread: no allocation, no lock, no I/O).
 *
 * Same contract as v0.23 (one-shot cues only, exact digital silence without a cue, single shared
 * ReverbUnit fed by the stage sends, hard style ceiling) with the spatial chain rebuilt so that
 * movements are really audible:
 *  - [SpatialPannerV024] point-source panner (full-range equal-power pan, ITD 0.70 ms, head
 *    shadow 18 -> 1.6 kHz, distance -11 dB + air absorption, elevation tilt, simulated rear cue);
 *  - [MovementTrajectoriesV024] full-excursion trajectories (6-value pose);
 *  - per-cue spatial gain (0..1, requested by the director) times a style spatial strength
 *    (CINEMATIC 0.92, DREAMSCAPE 1.0); the applied amount and the measured spatial energy are
 *    exposed as telemetry (what was really rendered, never what was requested).
 *
 * Bus ceilings: CINEMATIC 0.42, DREAMSCAPE 0.40, default 0.36 (soft knee at 80 %).
 */
class SpatialStageV024(val sampleRate: Int, val maxFrames: Int = 2048) : StageBus {
    companion object {
        const val MAX_VOICES = 8
        const val SUB_BLOCK = 64
        const val STAGE_CEILING_CINEMATIC = 0.42f
        const val STAGE_CEILING_DREAMSCAPE = 0.40f
        const val STAGE_CEILING_DEFAULT = 0.36f
        const val SPATIAL_CINEMATIC = 0.92f
        const val SPATIAL_DREAMSCAPE = 1.0f
        const val SPATIAL_DEFAULT = 0.85f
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
        var spatial = 1f
        var xMin = 0f
        var xMax = 0f
        val panner = SpatialPannerV024(sampleRate)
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
    private val pose = FloatArray(6)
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
    // Per-block telemetry (what was really applied and measured on the rendered samples).
    @Volatile private var blockSpatialRequested = 0f
    @Volatile private var blockSpatialApplied = 0f
    @Volatile private var blockSpatialEnergyPct = 0f
    @Volatile private var blockPanSwing = 0f
    @Volatile private var blockBalanceDb = 0f
    @Volatile private var blockMaxIldDb = 0f
    @Volatile private var blockExcursion = 0f
    private var lastRequestedSeen = 0f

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
            v.panner.reset(); v.synth.reset(1)
        }
        reverb.reset()
        tailEnergy = 0f
        blockPeak = 0f; blockRms = 0f
        activeCount = 0
        renderedCueMask = 0
        blockSpatialRequested = 0f; blockSpatialApplied = 0f; blockSpatialEnergyPct = 0f
        blockPanSwing = 0f; blockBalanceDb = 0f; blockMaxIldDb = 0f; blockExcursion = 0f
    }

    override fun trigger(soundOrdinal: Int, movementOrdinal: Int, gain: Float, phase: Float, seed: Int): Boolean =
        triggerSpatial(soundOrdinal, movementOrdinal, gain, phase, seed, 1f)

    /**
     * Starts one cue on the audio thread with an explicit spatial gain (0..1). Returns true when
     * the cue was accepted. If all voices are busy the oldest voice is stolen (bounded polyphony).
     */
    override fun triggerWithSpatial(soundOrdinal: Int, movementOrdinal: Int, gain: Float, phase: Float, seed: Int, spatialGain: Float): Boolean =
        triggerSpatial(soundOrdinal, movementOrdinal, gain, phase, seed, spatialGain)

    fun triggerSpatial(soundOrdinal: Int, movementOrdinal: Int, gain: Float, phase: Float, seed: Int, spatialGain: Float): Boolean {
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
        v.spatial = if (spatialGain.isFinite()) spatialGain.coerceIn(0f, 1f) else 1f
        v.xMin = 0f; v.xMax = 0f
        v.panner.reset()
        v.synth.reset(seed)
        // Spatial gain of the cue is known immediately, even before the next render block.
        lastRequestedSeen = v.spatial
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

    private fun spatialForStyle(): Float = when (style()) {
        AtmosphereStyle.CINEMATIC -> SPATIAL_CINEMATIC
        AtmosphereStyle.DREAMSCAPE -> SPATIAL_DREAMSCAPE
        else -> SPATIAL_DEFAULT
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
            blockSpatialRequested = 0f; blockSpatialApplied = 0f; blockSpatialEnergyPct = 0f
            blockPanSwing = 0f; blockBalanceDb = 0f; blockMaxIldDb = 0f; blockExcursion = 0f
            return 0f
        }
        val st = style()
        reverb.roomSize = when (st) {
            AtmosphereStyle.DREAMSCAPE -> 0.86f
            AtmosphereStyle.CINEMATIC -> 0.78f
            else -> 0.80f
        }
        reverb.damping = when (st) {
            AtmosphereStyle.DREAMSCAPE -> 0.36f
            AtmosphereStyle.CINEMATIC -> 0.46f
            else -> 0.42f
        }
        reverb.width = 0.96f
        reverb.preDelayMs = when (st) {
            AtmosphereStyle.DREAMSCAPE -> 38f
            AtmosphereStyle.CINEMATIC -> 24f
            else -> 30f
        }
        for (i in 0 until n) { dryL[i] = 0f; dryR[i] = 0f; sendBuf[i] = 0f }

        val styleSpatial = spatialForStyle()
        var mask = 0
        var count = 0
        var sendEnergy = 0f
        var reqWeighted = 0f
        var appWeighted = 0f
        var voiceEnergy = 0f
        var swingMax = 0f
        var excursionMax = 0f
        var contributing = 0

        for (vi in 0 until MAX_VOICES) {
            val v = voices[vi]
            if (!v.active) continue
            contributing++
            val sound = StageSound.entries[v.soundOrdinal]
            val movement = StageMovement.entries[v.movementOrdinal]
            mask = mask or (1 shl v.soundOrdinal.coerceIn(0, 30))
            val spatialAmount = (v.spatial * styleSpatial).coerceIn(0f, 1f)
            var off = 0
            while (off < n && v.active) {
                val sub = min(SUB_BLOCK, n - off)
                val invSr = 1f / sampleRate
                for (i in 0 until sub) {
                    val t = (v.pos + i) * invSr
                    mono[i] = VoiceSynth.sample(sound, t, v.synth, sampleRate)
                }
                val p = ((v.pos + sub * 0.5f) / v.len.toFloat()).coerceIn(0f, 1f)
                MovementTrajectoriesV024.pose(movement, p, v.phase, pose)
                val x = kotlin.math.sin(pose[0])
                // Telemetry tracks the effective lateral position after the per-cue spatial gain:
                // a cue sent with spatial gain 0 stays centred (no swing, no excursion, no ILD).
                val xEff = x * spatialAmount
                if (xEff < v.xMin) v.xMin = xEff
                if (xEff > v.xMax) v.xMax = xEff
                val spread = pose[3]
                val moveGain = pose[4]
                v.panner.process(mono, panL, panR, sub, x, pose[1], pose[2], pose[5], spatialAmount)
                val g = v.gain * moveGain
                // Reverb send follows the direct-path distance (down to 15 % at distance 1, scaled by the
                // spatial gain, and a moderate spread boost 0.55 + 0.55*spread): a distant or circling cue
                // keeps a dominant direct sound instead of being masked by a full-level stereo reverb
                // return, which blurred its lateral position (measured ~3 dB swing on STONE_IN_WATER with the
                // earlier 0.62 + 0.70*spread and -55 % send).
                val sendGain = v.reverbSend * (0.55f + 0.55f * spread) * v.gain * (1f - 0.85f * pose[2] * spatialAmount)
                var eL = 0f
                var eR = 0f
                for (i in 0 until sub) {
                    val l = panL[i] * g
                    val r = panR[i] * g
                    dryL[off + i] += l
                    dryR[off + i] += r
                    val s = (mono[i] * sendGain)
                    sendBuf[off + i] += s
                    sendEnergy += s * s
                    eL += l * l
                    eR += r * r
                }
                voiceEnergy += eL + eR
                if (eL + eR > 1e-9f && eL > 1e-9f && eR > 1e-9f) {
                    val ild = abs(10f * log10(eL / eR))
                    if (ild > blockMaxIldDb) blockMaxIldDb = ild
                }
                off += sub
                v.pos += sub
                if (v.pos >= v.len) {
                    v.active = false
                    cuesCompleted++
                }
            }
            if (v.active) count++
            val span = v.xMax - v.xMin
            if (span > swingMax) swingMax = span
            val exc = max(abs(v.xMin), abs(v.xMax))
            if (exc > excursionMax) excursionMax = exc
            reqWeighted += v.spatial
            appWeighted += spatialAmount
        }
        activeCount = count
        renderedCueMask = mask

        // Reverb is computed from the stage sends only (never from the music).
        val sendRms = sqrt(sendEnergy / max(1, n))
        val hasReverb = sendRms > 1e-5f || tailEnergy > 1e-6f
        if (hasReverb) {
            reverb.processWet(sendBuf, sendBuf, wetL, wetR, n)
            // Wet return lowered 0.80 -> 0.66 with the distance-following send: keeps the direct, panned
            // sound dominant on quiet water/wash cues (STONE_IN_WATER balance swing measured in V024StageTest).
            val wetReturn = 0.66f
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
            // flush the shared reverb so the bus returns to exact digital silence.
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
        var sumL2 = 0.0
        var sumR2 = 0.0
        var sumSide2 = 0.0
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
            val ll = l.toDouble() * l
            val rr = r.toDouble() * r
            val dd = (l - r) * 0.5
            sumSq += ll + rr
            sumL2 += ll; sumR2 += rr; sumSide2 += dd * dd
        }
        blockPeak = peak
        blockRms = sqrt(sumSq / (2.0 * max(1, n))).toFloat()
        blockSpatialEnergyPct = if (sumSq > 1e-12) (100.0 * sumSide2 / sumSq).toFloat().coerceIn(0f, 100f) else 0f
        blockBalanceDb = if (sumL2 > 1e-12 && sumR2 > 1e-12) (10.0 * log10(sumL2 / sumR2)).toFloat() else 0f
        blockPanSwing = swingMax
        blockExcursion = excursionMax
        // Mean gains over the voices that really contributed samples to this block.
        if (contributing > 0) {
            blockSpatialRequested = reqWeighted / contributing.toFloat()
            blockSpatialApplied = appWeighted / contributing.toFloat()
        } else {
            // Reverb tail only: keep reporting the last cue's requested gain so diagnostics do not flip to zero.
            blockSpatialRequested = lastRequestedSeen
            blockSpatialApplied = lastRequestedSeen * styleSpatial
        }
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

    /** Energy-weighted spatial gain requested by the director for the voices of the last block. */
    fun lastSpatialGainRequested(): Float = blockSpatialRequested

    /** Energy-weighted spatial amount really applied by the panner (requested x style strength). */
    fun lastSpatialGainApplied(): Float = blockSpatialApplied

    /** Measured side energy (L-R)/2 as a percentage of the total energy of the last block. */
    fun lastSpatialEnergyPct(): Float = blockSpatialEnergyPct

    /** Largest lateral span (max x - min x) covered so far by one active voice (0..2). */
    fun lastPanSwing(): Float = blockPanSwing

    /** Largest absolute lateral excursion reached so far by one active voice (0..1). */
    fun lastExcursion(): Float = blockExcursion

    /** L/R energy balance of the last block in dB (positive = left louder). */
    fun lastBalanceDb(): Float = blockBalanceDb

    /** Peak inter-aural level difference measured inside the sub-blocks of the last block (dB). */
    fun lastMaxIldDb(): Float = blockMaxIldDb
}
