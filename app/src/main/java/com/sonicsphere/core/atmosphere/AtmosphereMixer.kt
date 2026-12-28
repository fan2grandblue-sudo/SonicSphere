package com.sonicsphere.core.atmosphere

import com.sonicsphere.core.dsp.Biquad
import com.sonicsphere.core.dsp.FilterType
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * SMART Immersive 2.0 — independent atmosphere bus (audio thread contract: no allocation, no lock,
 * no I/O). Every texture is non-tonal shaped noise (no fixed oscillator, no fixed chord), so the
 * bus never fights the harmony of the song. It is mixed BEFORE the final safety limiter by
 * [com.sonicsphere.core.engine.EngineCore]:
 *  - DIRECTOR: no source-processing, no reverb, one soft texture, rare or no events;
 *  - CINEMATIC: gentle side opening, short source-derived diffusion, low brass/string/air noise,
 *    synchronized soft swell;
 *  - DREAMSCAPE: slow symmetric orbital movement, longer source-derived space, airy formants.
 * Music stays the priority: the optional duck is bounded to < 1.5 dB and smoothed, the limiter is
 * only a safety net (no post-limiter gain boost, no hard sample clamp here).
 */
class AtmosphereMixer(val sampleRate: Int, val ceiling: Float = 0.97f) {
    private val n = AtmosphereLibrary.SIZE
    private val mix = FloatArray(n)
    private val targetMix = FloatArray(n)

    private val smoothCoeff = (1f - exp(-1.0 / (sampleRate * 0.8))).toFloat()

    // Deterministic per-texture noise sources: one common generator (correlated part) and two
    // independent generators (decorrelated part), giving exact L/R energy symmetry.
    private val noiseState = LongArray(3 * n) { 0x9E3779B97F4A7C15uL.toLong() + it * 0x100000001B3L }

    // Three biquads per channel per texture: formants, band limits and low-pass noise shaping.
    private val f1L = Array(n) { Biquad() }
    private val f1R = Array(n) { Biquad() }
    private val f2L = Array(n) { Biquad() }
    private val f2R = Array(n) { Biquad() }
    private val f3L = Array(n) { Biquad() }
    private val f3R = Array(n) { Biquad() }

    private val coherence = FloatArray(n) { AtmosphereLibrary.textures[it].stereoCoherence }
    private val indepCoherence = FloatArray(n) { sqrt(max(0f, 1f - coherence[it] * coherence[it])) }
    private val lfoPhase = DoubleArray(n)
    private val lfoRate = floatArrayOf(
        0.06f, 0.09f, 0.13f, 0.07f, 0.11f, 0.08f, 1f / 32f, 0.085f, 0.11f, 0.07f, 0.05f, 0.22f,
    )
    private val rawSq = FloatArray(n)
    private val renderedThisBlock = BooleanArray(n)

    // Per-texture automatic level normalisation (keeps every texture at TARGET_TEX_RMS before the
    // style level). Linear interpolation over each block avoids any gain step.
    @Volatile private var normCurrent = FloatArray(n) { 0.10f }
    @Volatile private var normRampTo = FloatArray(n) { 0.10f }
    private val normStep = FloatArray(n)

    @Volatile private var enabled = false
    private var bedPeak = 0f
    @Volatile private var bedRms = 0f
    @Volatile private var renderedMask = 0
    @Volatile private var bedCap = 0.35f
    private var capSmoothed = 0.35f
    private var capInitialized = false
    @Volatile private var styleOrdinal = -1 // -1 = legacy / no style (default v0.18/.19 contract)

    var processedBlocks: Long = 0L
        private set
    @Volatile var eventsPlayed: Long = 0L
        private set
    @Volatile private var eventsCompleted: Long = 0L
    @Volatile private var lastEventOrdinal: Int = -1

    // Bed motion for Dreamscape (slow, symmetric, zero mean) and source character (smoothing).
    private var bedMotionPhase = 0.0
    private var characterAmount = 0f
    private var spacePresence = 0f
    private var sourceMotionPhase = 0.0
    private var characterFrozenPresence = 0f

    // Source-derived diffusion network (4 orthogonal feedback delay lines, damped). Zero input
    // when no source is passed (standalone mixer tests stay event/texture only).
    private val roomDelay = IntArray(4) { idx ->
        ((floatArrayOf(0.0297f, 0.0371f, 0.0411f, 0.0437f)[idx] * sampleRate).toInt()).coerceAtLeast(8)
    }
    // v0.20: two identical 4-line FDNs, one per stereo channel, fed with mid +/- 0.25*side.
    // They are bit-identical for a mono/centre source (exact L/R energy symmetry, no left or
    // right bias) and stay subtly decorrelated for real stereo music.
    private val roomAL = Array(4) { j -> FloatArray(roomDelay[j] + 1) }
    private val roomAR = Array(4) { j -> FloatArray(roomDelay[j] + 1) }
    private val roomPosA = IntArray(4)
    private val roomDampAL = FloatArray(4)
    private val roomDampAR = FloatArray(4)
    private val roomDA = FloatArray(4)
    private val roomDB = FloatArray(4)
    private val roomHA = FloatArray(4)
    private val roomHB = FloatArray(4)
    private var roomWetLevel = 0f

    private val eventPending = AtomicReference<EventRequest?>(null)
    private var eventActive = false
    private var eventPos = 0
    private var eventKind = 0
    private var eventLen = (EVENT_SECONDS * sampleRate).toInt()
    private var eventGain = 1f
    private var eventNoiseState = 0x2545F4914F6CDD1DL
    private var eventNoiseLp = 0f
    private var eventNoiseLp2 = 0f
    private var eventNoiseFast = 0f
    private var eventNoiseVar = 0f
    private var eventCount = 0L

    private data class EventRequest(val kind: Int, val gain: Float)

    init {
        configureStaticFilters()
    }

    private fun setPair(fL: Biquad, fR: Biquad, type: FilterType, freq: Float, q: Float) {
        fL.set(type, sampleRate, freq.coerceIn(20f, sampleRate * 0.45f), q)
        fR.set(type, sampleRate, freq.coerceIn(20f, sampleRate * 0.45f), q)
    }

    private fun setIdentity(fL: Biquad, fR: Biquad) {
        fL.setIdentity(); fR.setIdentity()
    }

    /** Static filter layout of each texture (TENSION_RISER is re-tuned slowly during render). */
    private fun configureStaticFilters() {
        for (t in 0 until n) {
            val a = f1L[t]; val b = f1R[t]; val c = f2L[t]; val d = f2R[t]; val e = f3L[t]; val f = f3R[t]
            when (AtmosphereLibrary.textures[t].kind) {
                TextureKind.SUB_DRONE -> {
                    setPair(a, b, FilterType.LOWPASS, 130f, 0.707f)
                    setPair(c, d, FilterType.LOWPASS, 95f, 0.707f)
                    setIdentity(e, f)
                }
                TextureKind.AIR_SHEEN -> {
                    setPair(a, b, FilterType.BANDPASS, 3000f, 0.6f)
                    setPair(c, d, FilterType.BANDPASS, 5000f, 0.9f)
                    setPair(e, f, FilterType.BANDPASS, 7200f, 1.6f)
                }
                TextureKind.NIGHT_HAZE -> {
                    setPair(a, b, FilterType.BANDPASS, 850f, 0.55f)
                    setPair(c, d, FilterType.BANDPASS, 1900f, 0.8f)
                    setPair(e, f, FilterType.BANDPASS, 1400f, 0.6f)
                }
                TextureKind.DISTANT_CHOIR -> {
                    setPair(a, b, FilterType.BANDPASS, 320f, 1.3f)
                    setPair(c, d, FilterType.BANDPASS, 640f, 1.5f)
                    setPair(e, f, FilterType.BANDPASS, 980f, 1.4f)
                }
                TextureKind.CINEMA_STRINGS -> {
                    setPair(a, b, FilterType.BANDPASS, 180f, 0.6f)
                    setPair(c, d, FilterType.BANDPASS, 520f, 0.8f)
                    setPair(e, f, FilterType.BANDPASS, 1100f, 1.0f)
                }
                TextureKind.DEEP_BRASS -> {
                    setPair(a, b, FilterType.LOWPASS, 520f, 0.707f)
                    setPair(c, d, FilterType.BANDPASS, 140f, 0.9f)
                    setPair(e, f, FilterType.LOWPASS, 320f, 0.6f)
                }
                TextureKind.TENSION_RISER -> {
                    setPair(a, b, FilterType.BANDPASS, 160f, 1.2f)
                    setPair(c, d, FilterType.BANDPASS, 256f, 1.4f)
                    setPair(e, f, FilterType.LOWPASS, 430f, 0.7f)
                }
                TextureKind.CRYSTAL_CHIMES -> {
                    setPair(a, b, FilterType.BANDPASS, 3400f, 1.0f)
                    setPair(c, d, FilterType.BANDPASS, 5600f, 1.2f)
                    setPair(e, f, FilterType.BANDPASS, 7600f, 2.0f)
                }
                TextureKind.ORGANIC_BREATH -> {
                    setPair(a, b, FilterType.BANDPASS, 650f, 0.6f)
                    setPair(c, d, FilterType.BANDPASS, 1500f, 0.9f)
                    setPair(e, f, FilterType.BANDPASS, 350f, 0.7f)
                }
                TextureKind.ETHEREAL_CHOIR -> {
                    setPair(a, b, FilterType.BANDPASS, 450f, 1.1f)
                    setPair(c, d, FilterType.BANDPASS, 820f, 1.3f)
                    setPair(e, f, FilterType.BANDPASS, 1350f, 1.2f)
                }
                TextureKind.NOCTURNAL_PAD -> {
                    setPair(a, b, FilterType.LOWPASS, 380f, 0.707f)
                    setPair(c, d, FilterType.BANDPASS, 90f, 0.8f)
                    setPair(e, f, FilterType.LOWPASS, 250f, 0.6f)
                }
                TextureKind.SUB_PULSE -> {
                    setPair(a, b, FilterType.LOWPASS, 48f, 0.707f)
                    setPair(c, d, FilterType.LOWPASS, 60f, 0.707f)
                    setPair(e, f, FilterType.LOWPASS, 80f, 0.707f)
                }
            }
        }
    }

    private fun updateRiserFilters(t: Int, phase: Double) {
        val frac = (0.5 - 0.5 * cos(phase)).toFloat().coerceIn(0f, 1f)
        val f0 = 160f + 940f * frac
        setPair(f1L[t], f1R[t], FilterType.BANDPASS, f0, 1.2f)
        setPair(f2L[t], f2R[t], FilterType.BANDPASS, f0 * 1.6f, 1.4f)
        setPair(f3L[t], f3R[t], FilterType.LOWPASS, f0 * 2.2f, 0.7f)
    }

    /** Style used by the mixer; null keeps the legacy contract (legacy events, no motion/space). */
    fun setStyle(style: AtmosphereStyle?) {
        styleOrdinal = style?.ordinal ?: -1
    }

    fun style(): AtmosphereStyle? = AtmosphereStyle.entries.getOrNull(styleOrdinal)

    /** Hard peak ceiling of the whole bed for the current style, clamped to 0.05..0.35 FS. */
    fun setBedCap(cap: Float) {
        bedCap = if (cap.isFinite() && cap > 0f) cap.coerceIn(0.05f, 0.35f) else 0.35f
    }

    /** Hard peak ceiling currently configured for the bed (linear FS). */
    fun bedCap(): Float = bedCap

    /** Enables the bed. Disabling is immediate: the next rendered block is exact digital silence. */
    fun setEnabled(on: Boolean) {
        enabled = on
        if (!on) disableImmediate()
    }

    val isEnabled: Boolean get() = enabled

    /**
     * Requests one short atmospheric event. Lock-free and allocation-free on the audio thread.
     * [kind] is an [AtmosphereEventKind] ordinal, or -1 to use the style's automatic cycle.
     */
    fun triggerEvent(kind: Int = -1, gain: Float = 1f) {
        if (enabled) eventPending.set(EventRequest(kind, if (gain.isFinite()) gain.coerceIn(0.25f, 1.25f) else 1f))
    }

    /** Copies a director target (copy, no shared mutable state across threads). */
    fun setTarget(mixes: FloatArray) {
        val count = min(mixes.size, n)
        for (i in 0 until count) targetMix[i] = max(0f, mixes[i])
        for (i in count until n) targetMix[i] = 0f
    }

    /** Immediate deactivation: clears the whole bed and room state; next block is silent. */
    fun disableImmediate() {
        mix.fill(0f); targetMix.fill(0f)
        for (i in 0 until n) {
            f1L[i].reset(); f1R[i].reset(); f2L[i].reset(); f2R[i].reset(); f3L[i].reset(); f3R[i].reset()
            lfoPhase[i] = 0.0
            noiseState[i] = SEED + i * 0x100000001B3L
            noiseState[n + i] = SEED + (n + i) * 0x100000001B3L
            noiseState[2 * n + i] = SEED + (2 * n + i) * 0x100000001B3L
            normCurrent[i] = 0.10f; normRampTo[i] = 0.10f; normStep[i] = 0f
        }
        configureStaticFilters()
        for (j in 0 until 4) {
            roomAL[j].fill(0f); roomAR[j].fill(0f); roomPosA[j] = 0
            roomDampAL[j] = 0f; roomDampAR[j] = 0f; roomDA[j] = 0f; roomDB[j] = 0f; roomHA[j] = 0f; roomHB[j] = 0f
        }
        roomWetLevel = 0f
        eventPending.set(null); eventActive = false; eventPos = 0; eventGain = 1f
        eventNoiseState = 0x2545F4914F6CDD1DL; eventNoiseLp = 0f; eventNoiseLp2 = 0f; eventNoiseFast = 0f; eventNoiseVar = 0f
        bedPeak = 0f; bedRms = 0f; renderedMask = 0
        bedMotionPhase = 0.0; spacePresence = 0f
    }

    fun reset() = disableImmediate()

    /**
     * Standalone bed rendering (v0.17–v0.19 tests, no music source). Overwrites [outL]/[outR].
     */
    fun render(outL: FloatArray, outR: FloatArray, frames: Int, musicPeak: Float): Float =
        renderInternal(outL, outR, frames, null, null)

    /**
     * Engine path: renders the bed plus source-derived diffusion into [outL]/[outR]. [srcL]/[srcR]
     * are read-only (they must not alias the outputs) and feed only the room network when the
     * style is CINEMATIC or DREAMSCAPE.
     */
    fun renderWithSource(
        outL: FloatArray, outR: FloatArray, frames: Int, srcL: FloatArray, srcR: FloatArray,
    ): Float = renderInternal(outL, outR, frames, srcL, srcR)

    /**
     * Style character on the music (in place, linear, centred):
     *  - DIRECTOR: none;
     *  - CINEMATIC: very gentle side opening (+10 % side max, no L/R bias);
     *  - DREAMSCAPE: slow orbital stereo movement, symmetric over one full cycle (no ear bias).
     * Fades smoothly in/out when the bed appears or when SMART is disabled.
     */
    fun applySourceCharacter(l: FloatArray, r: FloatArray, frames: Int) {
        val s = style()
        val wants = enabled && hasBedTarget() && (s == AtmosphereStyle.CINEMATIC || s == AtmosphereStyle.DREAMSCAPE)
        val target = if (wants) 1f else 0f
        val tau = if (target > characterAmount) 0.12f else 0.10f
        characterAmount += (target - characterAmount) * (1f - exp(-frames.toFloat() / (sampleRate * tau)))
        if (characterAmount < 1e-3f) { characterAmount = if (target == 0f) 0f else characterAmount; return }
        val depth = characterAmount
        when (s) {
            AtmosphereStyle.CINEMATIC -> {
                // +5 % side only: audible stereo opening while keeping L/R balance shift < 1 dB
                // even on highly correlated (near-mono) dense mixes.
                val w = 0.05f * depth
                for (i in 0 until frames) {
                    val lv = l[i]; val rv = r[i]
                    val m = (lv + rv) * 0.5f
                    val side = (lv - rv) * 0.5f * (1f + w)
                    l[i] = m + side; r[i] = m - side
                }
            }
            AtmosphereStyle.DREAMSCAPE -> {
                // Energy-preserving stereo rotation (L' = cL - sR, R' = sL + cR): the angle
                // oscillates slowly and symmetrically around zero, so both ears receive the
                // same average energy with zero DC bias and no gain pumping.
                val step = 2.0 * PI * 0.045 / sampleRate
                var ph = sourceMotionPhase
                for (i in 0 until frames) {
                    val ang = (0.18f * depth * sin(ph)).toFloat()
                    val c = kotlin.math.cos(ang); val sn = kotlin.math.sin(ang)
                    val lv = l[i]; val rv = r[i]
                    l[i] = lv * c - rv * sn
                    r[i] = lv * sn + rv * c
                    ph += step
                }
                sourceMotionPhase = ph
                if (sourceMotionPhase > 2.0 * PI) sourceMotionPhase -= 2.0 * PI
            }
            else -> Unit
        }
    }

    /** Hard-resets the source-character smoothing (used when bypass restores the raw signal). */
    fun clearSourceCharacter() {
        characterAmount = 0f
        sourceMotionPhase = 0.0
        spacePresence = 0f
    }

    /** Max gentle duck of the music allowed for the current style (dB, always < 1.5 dB). */
    fun maxMusicDuckDb(): Float = when (style()) {
        AtmosphereStyle.DIRECTOR -> 0.8f
        AtmosphereStyle.CINEMATIC -> 1.2f
        AtmosphereStyle.DREAMSCAPE -> 1.5f
        else -> 0f
    }

    /** True when at least one continuous texture is requested (events alone do not count). */
    fun hasActiveTarget(): Boolean = hasBedTarget()

    private fun hasBedTarget(): Boolean {
        for (i in 0 until n) if (targetMix[i] > 1e-4f) return true
        return false
    }

    @Suppress("LongMethod", "CyclomaticComplexMethod")
    private fun renderInternal(
        outL: FloatArray, outR: FloatArray, frames: Int, srcL: FloatArray?, srcR: FloatArray?,
    ): Float {
        if (!enabled) {
            for (i in 0 until frames) { outL[i] = 0f; outR[i] = 0f }
            bedPeak = 0f; bedRms = 0f; renderedMask = 0
            processedBlocks++
            return 0f
        }
        val targetCap = min(min(0.35f, ceiling), bedCap)
        if (!capInitialized) {
            capSmoothed = targetCap
            capInitialized = true
        } else if (capSmoothed != targetCap) {
            val coeff = (1f - exp(-frames.toFloat() / (sampleRate * 1.5f))).toFloat()
            capSmoothed += (targetCap - capSmoothed) * coeff
            if (abs(targetCap - capSmoothed) < 1e-4f) capSmoothed = targetCap
        }
        val levelCap = capSmoothed.coerceIn(0.01f, targetCap.coerceAtLeast(0.01f))
        val style = AtmosphereStyle.entries.getOrNull(styleOrdinal)
        val hasSpace = style == AtmosphereStyle.CINEMATIC || style == AtmosphereStyle.DREAMSCAPE
        val wetSend = when (style) {
            AtmosphereStyle.CINEMATIC -> 0.16f
            AtmosphereStyle.DREAMSCAPE -> 0.26f
            else -> 0f
        }
        val bedMotionDepth = if (style == AtmosphereStyle.DREAMSCAPE) 0.07f else 0f
        val bedMotionStep = 2.0 * PI * 0.045 / sampleRate

        val presenceTarget = if (hasSpace && hasBedTarget()) 1f else 0f
        val presenceTau = if (presenceTarget > spacePresence) 0.8f else 1.4f
        spacePresence += (presenceTarget - spacePresence) * (1f - exp(-frames.toFloat() / (sampleRate * presenceTau)))

        val req = eventPending.getAndSet(null)
        if (req != null && !eventActive) startEvent(req, style)

        // Prepare per-texture normalisation ramp for this block: advance to the value reached
        // at the end of the previous block (continuous), then a new ramp is planned at the end.
        for (t in 0 until n) {
            normCurrent[t] = normRampTo[t]
            normStep[t] = 0f
            rawSq[t] = 0f
            renderedThisBlock[t] = false
        }
        var mask = 0
        var peak = 0f
        var sumSq = 0.0
        var roomWetMax = 0f
        val invFrames = 1f / frames

        for (s in 0 until frames) {
            val ramp = s * invFrames
            var l = 0f
            var r = 0f
            for (t in 0 until n) {
                val target = targetMix[t]
                val cur = mix[t] + (target - mix[t]) * smoothCoeff
                mix[t] = cur
                val m = cur
                if (m < 1e-5f) continue
                renderedThisBlock[t] = true
                mask = mask or (1 shl t)
                val tex = AtmosphereLibrary.textures[t]

                val common = nextNoise(t)
                val ownL = nextNoise(n + t)
                val ownR = nextNoise(2 * n + t)
                val coh = coherence[t]; val indep = indepCoherence[t]
                val inL = common * coh + ownL * indep
                val inR = common * coh + ownR * indep

                lfoPhase[t] += 2.0 * PI * lfoRate[t] / sampleRate
                if (lfoPhase[t] > 2.0 * PI) lfoPhase[t] -= 2.0 * PI
                val ph = lfoPhase[t]

                var rawL: Float
                var rawR: Float
                var mod: Float
                when (tex.kind) {
                    TextureKind.SUB_DRONE -> {
                        rawL = f2L[t].process(f1L[t].process(inL))
                        rawR = f2R[t].process(f1R[t].process(inR))
                        mod = (0.78 + 0.22 * sin(ph)).toFloat()
                    }
                    TextureKind.AIR_SHEEN -> {
                        rawL = 0.65f * f1L[t].process(inL) + 0.35f * f2L[t].process(inL) + 0.20f * f3L[t].process(inL)
                        rawR = 0.65f * f1R[t].process(inR) + 0.35f * f2R[t].process(inR) + 0.20f * f3R[t].process(inR)
                        mod = (0.76 + 0.24 * sin(ph)).toFloat()
                    }
                    TextureKind.NIGHT_HAZE -> {
                        rawL = 0.50f * f1L[t].process(inL) + 0.35f * f2L[t].process(inL) + 0.30f * f3L[t].process(inL)
                        rawR = 0.50f * f1R[t].process(inR) + 0.35f * f2R[t].process(inR) + 0.30f * f3R[t].process(inR)
                        mod = (0.62 + 0.38 * sin(ph)).toFloat()
                    }
                    TextureKind.DISTANT_CHOIR -> {
                        rawL = 0.55f * f1L[t].process(inL) + 0.30f * f2L[t].process(inL) + 0.20f * f3L[t].process(inL)
                        rawR = 0.55f * f1R[t].process(inR) + 0.30f * f2R[t].process(inR) + 0.20f * f3R[t].process(inR)
                        mod = (0.80 + 0.20 * sin(ph)).toFloat()
                    }
                    TextureKind.CINEMA_STRINGS -> {
                        rawL = 0.45f * f1L[t].process(inL) + 0.40f * f2L[t].process(inL) + 0.20f * f3L[t].process(inL)
                        rawR = 0.45f * f1R[t].process(inR) + 0.40f * f2R[t].process(inR) + 0.20f * f3R[t].process(inR)
                        mod = (0.68 + 0.32 * sin(ph)).toFloat()
                    }
                    TextureKind.DEEP_BRASS -> {
                        val lowL = f1L[t].process(f3L[t].process(inL))
                        val lowR = f1R[t].process(f3R[t].process(inR))
                        rawL = 0.70f * lowL + 0.40f * f2L[t].process(inL)
                        rawR = 0.70f * lowR + 0.40f * f2R[t].process(inR)
                        mod = (0.74 + 0.26 * sin(ph)).toFloat()
                    }
                    TextureKind.TENSION_RISER -> {
                        if ((s and 127) == 0) updateRiserFilters(t, ph)
                        val frac = (0.5 - 0.5 * cos(ph)).toFloat()
                        rawL = 0.55f * f1L[t].process(inL) + 0.35f * f2L[t].process(inL) + 0.25f * f3L[t].process(inL)
                        rawR = 0.55f * f1R[t].process(inR) + 0.35f * f2R[t].process(inR) + 0.25f * f3R[t].process(inR)
                        mod = 0.45f + 0.55f * frac
                    }
                    TextureKind.CRYSTAL_CHIMES -> {
                        rawL = 0.55f * f1L[t].process(inL) + 0.35f * f2L[t].process(inL) + 0.22f * f3L[t].process(inL)
                        rawR = 0.55f * f1R[t].process(inR) + 0.35f * f2R[t].process(inR) + 0.22f * f3R[t].process(inR)
                        val sh = 0.55 + 0.30 * sin(ph) + 0.15 * sin(2.7 * ph + 0.6)
                        mod = sh.coerceIn(0.10, 1.0).toFloat()
                    }
                    TextureKind.ORGANIC_BREATH -> {
                        rawL = 0.50f * f1L[t].process(inL) + 0.35f * f2L[t].process(inL) + 0.30f * f3L[t].process(inL)
                        rawR = 0.50f * f1R[t].process(inR) + 0.35f * f2R[t].process(inR) + 0.30f * f3R[t].process(inR)
                        val b = 0.5 + 0.5 * sin(ph)
                        mod = (0.30 + 0.70 * b * b).toFloat()
                    }
                    TextureKind.ETHEREAL_CHOIR -> {
                        rawL = 0.50f * f1L[t].process(inL) + 0.35f * f2L[t].process(inL) + 0.20f * f3L[t].process(inL)
                        rawR = 0.50f * f1R[t].process(inR) + 0.35f * f2R[t].process(inR) + 0.20f * f3R[t].process(inR)
                        mod = (0.76 + 0.24 * sin(ph)).toFloat()
                    }
                    TextureKind.NOCTURNAL_PAD -> {
                        val lowL = f1L[t].process(f3L[t].process(inL))
                        val lowR = f1R[t].process(f3R[t].process(inR))
                        rawL = 0.70f * lowL + 0.30f * f2L[t].process(inL)
                        rawR = 0.70f * lowR + 0.30f * f2R[t].process(inR)
                        mod = (0.78 + 0.22 * sin(ph)).toFloat()
                    }
                    TextureKind.SUB_PULSE -> {
                        rawL = f1L[t].process(f2L[t].process(f3L[t].process(inL)))
                        rawR = f1R[t].process(f2R[t].process(f3R[t].process(inR)))
                        mod = (0.72 + 0.28 * sin(ph)).toFloat()
                    }
                }
                rawSq[t] += rawL * rawL + rawR * rawR
                val g = (normCurrent[t] + normStep[t] * s) * tex.basePeak * mod
                l += rawL * g * m
                r += rawR * g * m
            }

            // Source-derived diffusion (CINEMATIC / DREAMSCAPE only). Fed by the music, so the
            // ambience shares the song's real spectrum and never invents harmony.
            if (hasSpace && srcL != null && srcR != null && spacePresence > 1e-4f) {
                val mid = (srcL[s] + srcR[s]) * 0.5f * spacePresence
                val side = (srcL[s] - srcR[s]) * 0.25f * spacePresence
                val xL = mid + side
                val xR = mid - side
                // Bank A (left wet channel).
                for (j in 0 until 4) {
                    val arr = roomAL[j]
                    val d = arr[roomPosA[j]]
                    roomDA[j] = d
                    roomDampAL[j] += (d - roomDampAL[j]) * 0.42f
                    val next = roomPosA[j] + 1
                    roomPosA[j] = if (next >= arr.size) 0 else next
                }
                val p0 = roomDampAL[0]; val p1 = roomDampAL[1]; val p2 = roomDampAL[2]; val p3 = roomDampAL[3]
                roomHA[0] = 0.5f * (p0 + p1 + p2 + p3)
                roomHA[1] = 0.5f * (p0 - p1 + p2 - p3)
                roomHA[2] = 0.5f * (p0 + p1 - p2 - p3)
                roomHA[3] = 0.5f * (p0 - p1 - p2 + p3)
                for (j in 0 until 4) {
                    roomAL[j][roomPosA[j]] = (xL + 0.70f * roomHA[j]).coerceIn(-2f, 2f)
                }
                // Bank B (right wet channel): identical topology, input xR.
                for (j in 0 until 4) {
                    val arr = roomAR[j]
                    val d = arr[roomPosA[j]]
                    roomDB[j] = d
                    roomDampAR[j] += (d - roomDampAR[j]) * 0.42f
                    val next = roomPosA[j] + 1
                    roomPosA[j] = if (next >= arr.size) 0 else next
                }
                val q0 = roomDampAR[0]; val q1 = roomDampAR[1]; val q2 = roomDampAR[2]; val q3 = roomDampAR[3]
                roomHB[0] = 0.5f * (q0 + q1 + q2 + q3)
                roomHB[1] = 0.5f * (q0 - q1 + q2 - q3)
                roomHB[2] = 0.5f * (q0 + q1 - q2 - q3)
                roomHB[3] = 0.5f * (q0 - q1 - q2 + q3)
                for (j in 0 until 4) {
                    roomAR[j][roomPosA[j]] = (xR + 0.70f * roomHB[j]).coerceIn(-2f, 2f)
                }
                // 1.4x restores the wet energy that the old single (asymmetric) bank produced on
                // its loud side, now split symmetrically between L and R.
                val wl = (p0 + 0.35f * p1) * wetSend * 1.4f
                val wr = (q0 + 0.35f * q1) * wetSend * 1.4f
                l += wl; r += wr
                val aw = max(abs(wl), abs(wr))
                if (aw > roomWetMax) roomWetMax = aw
            }

            // Dreamscape bed motion: slow, symmetric, zero-mean pan over a full cycle.
            // Applied to the bed and source-derived room before the one-shot event so that
            // accents stay strictly centred (identical L/R, zero ear bias).
            if (bedMotionDepth > 0f) {
                bedMotionPhase += bedMotionStep
                if (bedMotionPhase > 2.0 * PI) bedMotionPhase -= 2.0 * PI
                val pan = (bedMotionDepth * sin(bedMotionPhase)).toFloat()
                l *= sqrt(1f - pan)
                r *= sqrt(1f + pan)
            }

            // Sparse one-shot event, centred (identical L/R, zero ear bias).
            if (eventActive) {
                val ev = eventSample(eventKind, eventPos)
                l += ev; r += ev
                eventPos++
                if (eventPos >= eventLen) {
                    eventActive = false
                    eventPos = 0
                    eventsCompleted++
                }
            }

            // Transparent safety ceiling of the bed itself (smooth knee at 80 % of the style cap).
            l = softLimit(l, levelCap)
            r = softLimit(r, levelCap)
            outL[s] = l; outR[s] = r
            val a = max(abs(l), abs(r))
            if (a > peak) peak = a
            sumSq += l.toDouble() * l + r.toDouble() * r
        }

        // Per-texture automatic gain for the next block (smoothed ramp in the next render call).
        for (t in 0 until n) {
            if (rawSq[t] > 1e-12f && renderedThisBlock[t]) {
                val rms = sqrt(rawSq[t] / (2f * frames))
                if (rms > 1e-6f) {
                    val targetGain = (TARGET_TEX_RMS / rms).coerceIn(0.001f, 60f)
                    val c = if (targetGain < normCurrent[t]) 0.45f else 0.06f
                    val g = normCurrent[t] + (targetGain - normCurrent[t]) * c
                    normRampTo[t] = g
                    normStep[t] = (g - normCurrent[t]) * invFrames
                }
            }
        }

        bedPeak = peak
        bedRms = sqrt(sumSq / (2.0 * frames)).toFloat()
        renderedMask = mask
        roomWetLevel = roomWetMax
        processedBlocks++
        // Auto-disable once the fade-out, event and room tail have become inaudible.
        if (!eventActive && !hasBedTarget() && roomWetLevel < 1e-4f) {
            var quiet = true
            for (i in 0 until n) if (mix[i] >= 1e-4f) { quiet = false; break }
            if (quiet) {
                enabled = false
                bedPeak = 0f; bedRms = 0f; renderedMask = 0
            }
        }
        return peak
    }

    private fun nextNoise(slot: Int): Float {
        var x = noiseState[slot]
        x = x xor (x shl 13); x = x xor (x ushr 7); x = x xor (x shl 17)
        noiseState[slot] = x
        return (((x ushr 40) and 0xFFFFFF).toInt() / 8388608f - 1f).coerceIn(-1f, 1f)
    }

    /** Smooth ceiling: transparent below 80 % of [room], asymptotic to [room] above. */
    private fun softLimit(x: Float, room: Float): Float {
        if (!x.isFinite()) return 0f
        if (room <= 1e-5f) return 0f
        val ax = abs(x)
        val knee = room * 0.80f
        if (ax <= knee) return x
        val span = room * 0.20f
        val y = knee + span * tanh((ax - knee) / span)
        return if (x < 0f) -y else y
    }

    /** Sample peak of the last rendered block. */
    fun lastBlockPeak(): Float = bedPeak

    /** RMS of the last rendered block (bed + room wet + event). */
    fun lastBlockRms(): Float = bedRms

    /** Bit mask of textures that contributed during the last rendered block. */
    fun renderedMaskCopy(): Int = renderedMask

    /** Event kind ordinal playing at this instant, or -1. */
    fun activeEventKind(): Int = if (eventActive) eventKind else -1

    /** Last event kind that was triggered (kept after completion for diagnostics). */
    fun lastEventKind(): Int = lastEventOrdinal

    fun eventsCompletedCount(): Long = eventsCompleted

    /** Copies the currently requested style-level mix (control thread diagnostic snapshot). */
    fun copyTargetMix(dest: FloatArray): Int {
        val count = min(dest.size, n)
        var active = 0
        for (i in 0 until count) {
            dest[i] = targetMix[i]
            if (targetMix[i] > 0.002f) active++
        }
        return active
    }

    /** Copies the smoothed rendered mix estimate (control thread diagnostic snapshot). */
    fun copySmoothMix(dest: FloatArray): Int {
        val count = min(dest.size, n)
        var active = 0
        for (i in 0 until count) {
            dest[i] = mix[i]
            if (mix[i] > 0.002f) active++
        }
        return active
    }

    private fun startEvent(req: EventRequest, style: AtmosphereStyle?) {
        val styleKinds = AtmosphereLibrary.styleEventKinds(style)
        val kind: AtmosphereEventKind = when {
            req.kind in AtmosphereEventKind.entries.indices -> AtmosphereEventKind.entries[req.kind]
            else -> styleKinds[(eventCount % styleKinds.size).toInt()]
        }
        eventKind = kind.ordinal
        lastEventOrdinal = kind.ordinal
        eventLen = (kind.durationSec * sampleRate).toInt().coerceAtLeast(1)
        eventGain = req.gain
        eventActive = true
        eventPos = 0
        eventNoiseState = 0x2545F4914F6CDD1DL
        eventNoiseLp = 0f; eventNoiseLp2 = 0f; eventNoiseFast = 0f; eventNoiseVar = 0f
        eventCount++
        eventsPlayed++
    }

    /**
     * One bounded event sample. Kinds 0..2 are the exact v0.18 legacy chime/air/sparkle formulas;
     * kinds 3..9 (SMART Immersive 2.0) are non-tonal filtered-noise gestures with smooth attack
     * and release (no click, no fixed pitch/chord).
     */
    @Suppress("LongMethod", "CyclomaticComplexMethod")
    private fun eventSample(kind: Int, pos: Int): Float {
        val kindEnum = AtmosphereEventKind.entries.getOrElse(kind) { AtmosphereEventKind.CHIME }
        val dur = kindEnum.durationSec.toDouble()
        val peakLimit = kindEnum.peak
        val t = pos.toDouble() / sampleRate
        val attack = when (kindEnum) {
            AtmosphereEventKind.CINEMATIC_RISER -> 0.35
            AtmosphereEventKind.CINEMATIC_SWELL, AtmosphereEventKind.DREAM_SWEEP, AtmosphereEventKind.ORGANIC_BLOOM -> 0.55
            AtmosphereEventKind.CRYSTAL_SHOWER -> 0.25
            AtmosphereEventKind.SOFT_IMPACT -> 0.06
            AtmosphereEventKind.CINEMATIC_MARK -> 0.08
            else -> 0.12
        }.coerceAtMost(dur * 0.35)
        val release = when (kindEnum) {
            AtmosphereEventKind.DREAM_SWEEP, AtmosphereEventKind.ORGANIC_BLOOM, AtmosphereEventKind.CRYSTAL_SHOWER -> 1.3
            else -> 0.9
        }.coerceAtMost(dur * 0.45)
        val env = when {
            t < attack -> (t / attack).toFloat()
            t > dur - release -> ((dur - t) / release).coerceAtLeast(0.0).toFloat()
            else -> 1f
        }
        val decay = exp(-t / (dur * 0.46)).toFloat()

        eventNoiseState = eventNoiseState xor (eventNoiseState shl 13)
        eventNoiseState = eventNoiseState xor (eventNoiseState ushr 7)
        eventNoiseState = eventNoiseState xor (eventNoiseState shl 17)
        val rawNoise = (((eventNoiseState ushr 40) and 0xFFFFFF).toInt() / 8388608f - 1f).coerceIn(-1f, 1f)
        eventNoiseLp += (rawNoise - eventNoiseLp) * 0.035f
        eventNoiseLp2 += (rawNoise - eventNoiseLp2) * 0.010f
        eventNoiseFast += (rawNoise - eventNoiseFast) * 0.12f

        val v: Double = when (kindEnum) {
            AtmosphereEventKind.CHIME -> 0.55 * sin(2.0 * PI * 587.33 * t) + 0.30 * sin(2.0 * PI * 880.0 * t) +
                0.15 * sin(2.0 * PI * 1174.66 * t)
            AtmosphereEventKind.AIR_SWELL -> {
                val vib = 1.0 + 0.003 * sin(2.0 * PI * 0.7 * t)
                0.50 * sin(2.0 * PI * 220.0 * t * vib) + 0.32 * sin(2.0 * PI * 329.63 * t) +
                    0.18 * sin(2.0 * PI * 440.0 * t)
            }
            AtmosphereEventKind.SPARKLE -> {
                val sh = 0.75 + 0.25 * sin(2.0 * PI * 5.5 * t)
                0.45 * sin(2.0 * PI * 1318.5 * t) + 0.35 * sin(2.0 * PI * 1760.0 * t) +
                    0.20 * sin(2.0 * PI * 2637.0 * t) * sh
            }
            AtmosphereEventKind.SOFT_IMPACT -> {
                // Soft low thump of filtered noise (sub band), no sine sweep, no hard transient.
                (eventNoiseLp2 * 4.2 + eventNoiseLp * 1.1) * (0.55 + 0.45 * exp(-t * 1.8))
            }
            AtmosphereEventKind.CINEMATIC_SWELL -> {
                // Dark low-mid noise swell with a slow amplitude breath.
                val trem = 0.70 + 0.30 * sin(2.0 * PI * 0.22 * t)
                (eventNoiseLp2 * 2.8 + eventNoiseLp * 1.5) * trem
            }
            AtmosphereEventKind.CINEMATIC_RISER -> {
                // Rising air sweep: one-pole cutoff opens progressively, no tonal sweep.
                val x = (t / dur).coerceIn(0.0, 1.0)
                val k = 0.004 + 0.12 * x * x
                eventNoiseVar += ((rawNoise - eventNoiseVar) * k).toFloat()
                eventNoiseVar * 5.5 * (0.25 + 0.75 * x)
            }
            AtmosphereEventKind.CRYSTAL_SHOWER -> {
                // Airy shimmer: mid-high band noise (two smoothed noise taps, no raw jump) with
                // slow grain motion, never a pitched crystal tone.
                val band = eventNoiseFast - eventNoiseLp
                val grain = 0.55 + 0.45 * sin(2.0 * PI * 7.3 * t + 6.0 * sin(2.0 * PI * 0.37 * t))
                band * 1.6 * grain
            }
            AtmosphereEventKind.DREAM_SWEEP -> {
                // Mid band air crossing slowly from low-mid to upper-mid, non-tonal.
                val x = (t / dur).coerceIn(0.0, 1.0)
                val k = (2.0 * PI * (240.0 + 660.0 * x) / sampleRate).coerceIn(0.004, 0.16)
                eventNoiseVar += ((rawNoise - eventNoiseVar) * k).toFloat()
                eventNoiseVar * 1.8 * (0.5 + 0.5 * x) + eventNoiseLp * 1.2
            }
            AtmosphereEventKind.ORGANIC_BLOOM -> {
                // Breathy bloom with an asymmetric slow envelope.
                val breath = 0.5 + 0.5 * sin(2.0 * PI * 0.22 * t)
                val b = breath * breath
                (eventNoiseLp * 1.8 + (eventNoiseLp - eventNoiseLp2)) * (0.5 + 0.5 * b)
            }
            AtmosphereEventKind.CINEMATIC_MARK -> {
                // Short, soft low-mid breath for phrase ends (no pitched note).
                (eventNoiseLp * 2.3 + eventNoiseLp2 * 2.8) * exp(-t * 1.5)
            }
        }
        val out = (v * env * decay * peakLimit * eventGain).toFloat()
        return out.coerceIn(-peakLimit * eventGain * 1.05f, peakLimit * eventGain * 1.05f)
    }

    companion object {
        const val EVENT_SECONDS = 2.6
        const val EVENT_TYPES = 3
        const val EVENT_PEAK = 0.16f
        /** Target RMS of every texture before the style level (automatic normalisation). */
        const val TARGET_TEX_RMS = 0.82f
        private const val SEED = -7046029254386353131L // 0x9E3779B97F4A7C15
    }
}
