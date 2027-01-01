package com.sonicsphere.core.stage

import com.sonicsphere.core.dsp.Biquad
import com.sonicsphere.core.dsp.FilterType
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max

/**
 * v0.34 — true musical lookahead for audio sources that only deliver samples as they are
 * captured (external apps, streams, AudioRecord-style pipelines).
 *
 * What is REALLY possible: the engine cannot obtain samples that the source has not produced yet.
 * The only honest way to "see the future" of a stream is to delay playback by a fixed, bounded
 * amount D and analyse the D samples that are already captured but not yet rendered. This file
 * implements that circular buffer ([LookaheadBufferV035]) and a light future analyzer
 * ([FutureFeatureAnalyzerV035]). When the buffer is disabled or flushed, the pipeline falls back
 * to real-time (D = 0). It never claims access to future samples it does not hold.
 *
 * Metrics kept for the lookahead benchmark: configured delay, real latency, future samples
 * available (in ms), underruns, flushes, warm-up blocks, stable/fallback state.
 */
enum class LookaheadProfileV035(val delayMs: Int, val label: String) {
    OFF(0, "temps réel (0 ms)"),
    S0_5(500, "prélecture 0,5 s"),
    S1(1000, "prélecture 1,0 s"),
    S2(2000, "prélecture 2,0 s"),
    S3(3000, "prélecture 3,0 s");

    companion object {
        /** Compromise chosen for V0.34: 1.0 s gives a usable anticipation horizon without
         *  pushing the music more than one second behind the source. */
        val RECOMMENDED = S1
        fun ofMs(ms: Int): LookaheadProfileV035 = entries.minByOrNull { abs(it.delayMs - ms) } ?: OFF
    }
}

/** Immutable cue consumed by the director (control thread). Built on demand, never in the audio loop. */
data class LookaheadCueV035(
    /** "none", "stream" (buffered future samples) or "preanalysis" (file timeline). */
    val source: String = "none",
    val lookaheadMs: Int = 0,
    /** NONE, BUILD, DROP, ENERGY_RISE, ENERGY_FALL, DENSE, CALM, VOICE_ENTRY, HIGH_ENERGY. */
    val event: String = "NONE",
    /** Milliseconds from the current *output* position to the predicted event (0 = right now). */
    val timeToEventMs: Int = 0,
    val confidence: Float = 0f,
    /** Short-term RMS (linear) of the newest captured audio (future relative to output). */
    val futureRms: Float = 0f,
    /** Energy slope over the analysed window (dB/s). */
    val energySlopeDbPerS: Float = 0f,
    val futureVoice: Float = 0f,
    val futureBass: Float = 0f,
    val futurePerc: Float = 0f,
    /** Number of future milliseconds actually held in the buffer at cue build time. */
    val bufferedFutureMs: Int = 0,
    val stable: Boolean = true,
    val fallbackRealtime: Boolean = false,
)

data class LookaheadStatsV035(
    val configuredDelaySamples: Int = 0,
    val effectiveDelaySamples: Int = 0,
    val configuredDelayMs: Int = 0,
    val realLatencyMs: Float = 0f,
    val futureBufferedSamples: Int = 0,
    val futureBufferedMs: Float = 0f,
    val state: String = "off",
    val pushedSamples: Long = 0L,
    val pulledSamples: Long = 0L,
    val underrunBlocks: Long = 0L,
    val underrunSamples: Long = 0L,
    val overflowBlocks: Long = 0L,
    val warmupBlocks: Long = 0L,
    val flushCount: Long = 0L,
    val realtimeFallbackBlocks: Long = 0L,
    val memoryBytes: Int = 0,
)

/**
 * v0.34 — fixed-delay circular buffer (audio thread: no allocation, no lock, no I/O).
 *
 * Usage per audio block: `push(inL, inR, n)` then `pull(outL, outR, n)`; the outputs are the
 * inputs delayed by exactly D samples. D = 0 is a bit-exact passthrough. During the first D
 * samples (warm-up) the output is silence (pre-roll) and the samples held ahead of the output
 * are reported as "future" so the analyzer can study them. Flush/rearm resets the buffer (track
 * change, seek); a flush falls back to real time until the host re-arms the configured delay.
 */
class LookaheadBufferV035(
    private val sampleRate: Int,
    private val maxBlockFrames: Int = 2048,
    initialProfile: LookaheadProfileV035 = LookaheadProfileV035.OFF,
) {
    private val maxDelaySamples = (3.0 * sampleRate).toInt() + 16
    private val capacity = nextPow2(maxDelaySamples + 2 * maxBlockFrames + 64)
    private val mask = capacity - 1
    private val ringL = FloatArray(capacity)
    private val ringR = FloatArray(capacity)

    // Audio-thread owned state.
    private var writeTotal = 0L
    private var readTotal = 0L
    private var configuredDelay = samplesFor(initialProfile)
    private var delaySamples = configuredDelay
    private var fallbackRealtime = false
    private var underrunBlocks = 0L
    private var underrunSamples = 0L
    private var overflowBlocks = 0L
    private var warmupBlocks = 0L
    private var flushCount = 0L
    private var fallbackBlocks = 0L
    private var lastFutureMs = 0f
    private var lastFutureSamples = 0

    // Control-thread requests (volatile).
    @Volatile private var requestedProfile: LookaheadProfileV035? = null
    @Volatile private var requestedFallback = false
    @Volatile private var flushRequested = false
    @Volatile private var rearmRequested = false
    @Volatile private var statDelaySamples = 0
    @Volatile private var statDelayMs = 0
    @Volatile private var statFutureSamples = 0
    @Volatile private var statFutureMs = 0f
    @Volatile private var statUnderrunBlocks = 0L
    @Volatile private var statUnderrunSamples = 0L
    @Volatile private var statOverflowBlocks = 0L
    @Volatile private var statWarmupBlocks = 0L
    @Volatile private var statFlushCount = 0L
    @Volatile private var statFallbackBlocks = 0L
    @Volatile private var statState = "off"
    init { publishStats() }

    private fun nextPow2(v: Int): Int { var p = 1; while (p < v) p = p shl 1; return p }
    private fun samplesFor(profile: LookaheadProfileV035): Int = profile.delayMs * sampleRate / 1000

    val isEnabled: Boolean get() = configuredDelay > 0 && !fallbackRealtime
    fun memoryBytes(): Int = capacity * 2 * 4
    fun delaySamples(): Int = delaySamples
    fun futureBufferedSamples(): Int = statFutureSamples

    /** Control thread: change the delay profile. Applied on the next audio block (with flush). */
    fun requestProfile(profile: LookaheadProfileV035) { requestedProfile = profile }
    /** Control thread: switch to real time immediately (degraded mode, no audio cut). */
    fun requestRealtimeFallback() { requestedFallback = true }
    /** Control thread: re-enable the configured delay (warm-up restarts). */
    fun requestRearm() { rearmRequested = true }
    /** Control thread: drop buffered content (track change / seek) and restart warm-up. */
    fun requestFlush() { flushRequested = true }

    private fun resetBuffers(newDelay: Int) {
        writeTotal = 0L; readTotal = 0L
        // The ring content is never read before being written again (index guard below).
        delaySamples = newDelay
        configuredDelay = newDelay
        lastFutureMs = 0f
    }

    /** Audio thread: consume control requests (no allocation). */
    private fun applyRequests() {
        val rp = requestedProfile
        if (rp != null) {
            requestedProfile = null
            val newDelay = samplesFor(rp)
            if (newDelay != configuredDelay) {
                flushCount++
                resetBuffers(newDelay)
            }
        }
        if (rearmRequested) {
            rearmRequested = false
            fallbackRealtime = false
            if (delaySamples != configuredDelay) { flushCount++; resetBuffers(configuredDelay) }
            else { writeTotal = 0L; readTotal = 0L; flushCount++ }
        }
        if (flushRequested) {
            flushRequested = false
            flushCount++
            // Real-time fallback until re-armed: the buffer content of the previous track/seek
            // must never be played after the jump.
            fallbackRealtime = configuredDelay > 0
            resetBuffers(configuredDelay)
        }
        if (requestedFallback) {
            requestedFallback = false
            if (!fallbackRealtime) { fallbackRealtime = true; resetBuffers(configuredDelay) }
        }
    }

    /**
     * Audio thread: store [n] new input frames, then read the frames that are due now
     * (delayed by the effective delay). The new block is pushed before the pull so D = 0 copies
     * the input exactly and D > 0 can use the current block as future data.
     */
    fun pushAndPull(inL: FloatArray, inR: FloatArray, outL: FloatArray, outR: FloatArray, n: Int) {
        applyRequests()
        val m = n.coerceAtMost(maxBlockFrames)
        val eff = if (fallbackRealtime) 0 else delaySamples
        // push (sanitised)
        for (i in 0 until m) {
            var l = inL[i]; var r = inR[i]
            if (!l.isFinite()) l = 0f
            if (!r.isFinite()) r = 0f
            val idx = ((writeTotal + i) and mask.toLong()).toInt()
            ringL[idx] = l; ringR[idx] = r
        }
        writeTotal += m
        // pull
        if (fallbackRealtime) fallbackBlocks++
        for (i in 0 until m) {
            val src = readTotal + i - eff
            if (src >= 0L && src < writeTotal) {
                val idx = (src and mask.toLong()).toInt()
                outL[i] = ringL[idx]; outR[i] = ringR[idx]
            } else {
                outL[i] = 0f; outR[i] = 0f
                underrunSamples++
                if (eff > 0) warmupBlocks++ // warm-up silence is expected, counted separately
            }
        }
        readTotal += m
        // Future data really held ahead of the OUTPUT position: the heard input position is
        // (readTotal - eff); during pre-roll (negative) everything captured so far is still ahead.
        // Capped to the configured delay: the analyzer can never see further than D.
        val heard = (readTotal - eff).coerceAtLeast(0L)
        var ahead = (writeTotal - heard).coerceAtLeast(0L)
        if (ahead > eff.toLong()) ahead = eff.toLong()
        lastFutureSamples = ahead.toInt()
        lastFutureMs = ahead * 1000f / sampleRate
        if (eff > 0 && ahead < eff) {
            // real underrun once warm-up is over
            if (writeTotal > eff.toLong() + maxBlockFrames) { underrunBlocks++ }
        }
        val idx = ((writeTotal - 1) and mask.toLong()).toInt()
        if (idx < 0 || idx >= capacity) overflowBlocks++
        publishStats()
    }

    /** Read the newest captured sample (future relative to the output) for the analyzer. */
    fun newestSample(offsetFromEnd: Int): Float {
        val idx = ((writeTotal - 1 - offsetFromEnd) and mask.toLong()).toInt()
        return if (idx in 0 until capacity) ringL[idx] else 0f
    }

    /** Read a slice of already captured samples (absolute sample index). Used by the analyzer. */
    fun copyFutureRange(fromAbs: Long, dstL: FloatArray, dstR: FloatArray, n: Int): Int {
        var c = 0
        for (i in 0 until n) {
            val a = fromAbs + i
            if (a < 0L || a >= writeTotal) { dstL[i] = 0f; dstR[i] = 0f } else {
                val idx = (a and mask.toLong()).toInt()
                dstL[i] = ringL[idx]; dstR[i] = ringR[idx]; c++
            }
        }
        return c
    }

    private fun publishStats() {
        statDelaySamples = delaySamples
        statDelayMs = delaySamples * 1000 / sampleRate
        statFutureSamples = lastFutureSamples
        statFutureMs = lastFutureMs
        statUnderrunBlocks = underrunBlocks; statUnderrunSamples = underrunSamples
        statOverflowBlocks = overflowBlocks; statWarmupBlocks = warmupBlocks
        statFlushCount = flushCount; statFallbackBlocks = fallbackBlocks
        statState = when {
            configuredDelay == 0 -> "off"
            fallbackRealtime -> "repli temps réel"
            statFutureSamples == 0 -> "amorçage"
            statFutureSamples < delaySamples -> "amorçage"
            else -> "actif"
        }
    }

    /** Control thread: snapshot of the buffer state (allocates). */
    fun stats(): LookaheadStatsV035 {
        val eff = if (fallbackRealtime) 0 else delaySamples
        return LookaheadStatsV035(
            configuredDelaySamples = configuredDelay,
            effectiveDelaySamples = eff,
            configuredDelayMs = configuredDelay * 1000 / sampleRate,
            realLatencyMs = eff * 1000f / sampleRate,
            futureBufferedSamples = statFutureSamples,
            futureBufferedMs = statFutureMs,
            state = statState,
            pushedSamples = writeTotal,
            pulledSamples = readTotal,
            underrunBlocks = statUnderrunBlocks,
            underrunSamples = statUnderrunSamples,
            overflowBlocks = statOverflowBlocks,
            warmupBlocks = statWarmupBlocks,
            flushCount = statFlushCount,
            realtimeFallbackBlocks = statFallbackBlocks,
            memoryBytes = memoryBytes(),
        )
    }

    /** Audio-thread accessor of the absolute number of rendered (pulled) samples. */
    fun pulledSamples(): Long = readTotal
    fun writtenSamples(): Long = writeTotal
}

/**
 * v0.34 — light future analyzer (audio thread: no allocation, no lock, no I/O).
 *
 * It analyses the newest captured blocks (the "future" samples held in [LookaheadBufferV035]).
 * Features: short-term RMS (80 ms), 180–1400 Hz body ratio, 300–3400 Hz voice band ratio,
 * low band (<= 180 Hz) and high band (>= 4 kHz) shares, spectral-flux-like onset indicator and a
 * long-term RMS (1.2 s). It publishes a prediction: rising energy (BUILD), energy jump after a
 * calmer period (DROP), DENSE, CALM, VOICE_ENTRY, HIGH_ENERGY, ENERGY_FALL. Confidence grows
 * with the measured slope / contrast. It is a signal-level heuristic: it does not recognise
 * instruments and does not claim to.
 */
class FutureFeatureAnalyzerV035(private val sampleRate: Int) {
    companion object {
        const val SHORT_TAU_S = 0.080f
        const val LONG_TAU_S = 1.200f
        const val SLOPE_TAU_S = 0.250f
        const val BUILD_SLOPE_DB_S = 2.5f
        const val DROP_SLOPE_DB_S = 5.0f
        const val DROP_JUMP_DB = 4.0f
        const val DENSE_RMS = 0.22f
        const val CALM_RMS = 0.035f
        const val VOICE_ENTRY_RATIO = 0.42f
        const val MIN_RMS = 1e-4f
        const val QUIET_PAN_WINDOW = 0.25f
    }

    private val hpVoiceL = Biquad(); private val hpVoiceR = Biquad()
    private val lpVoiceL = Biquad(); private val lpVoiceR = Biquad()
    private val hpVoice2L = Biquad(); private val hpVoice2R = Biquad()
    private val lpVoice2L = Biquad(); private val lpVoice2R = Biquad()
    private val hpHighL = Biquad(); private val hpHighR = Biquad()
    private val lpLowL = Biquad(); private val lpLowR = Biquad()
    private val hpLowL = Biquad(); private val hpLowR = Biquad()
    private val cenL = Biquad(); private val cenR = Biquad()

    private var shortPow = 0.0; private var longPow = 0.0; private var prevShortPow = 0.0
    private var voicePow = 0.0; private var bassPow = 0.0; private var highPow = 0.0; private var bodyPow = 0.0
    private var totalPow = 0.0
    private var slopeDbS = 0f
    private var slopeSmooth = 0f
    private var jumpHoldMs = 0f
    private var jumpDb = 0f
    private var prevMidEnv = 0f
    private var flux = 0f; private var fluxSmooth = 0f
    private var initialized = false
    private var samplesFed = 0L
    private var lastShortRms = 0f
    private var lastLongRms = 0f
    private var lastVoiceRatio = 0f; private var lastBassRatio = 0f; private var lastHighRatio = 0f
    private var lastBodyRatio = 0f; private var lastFlux = 0f
    private var eventName = "NONE"
    private var eventConf = 0f
    private var eventSlope = 0f
    private var eventAtAbsSample = -1L
    private var silenceMs = 0f

    init {
        hpVoiceL.set(FilterType.HIGHPASS, sampleRate, 300f); hpVoiceR.set(FilterType.HIGHPASS, sampleRate, 300f)
        lpVoiceL.set(FilterType.LOWPASS, sampleRate, 3400f); lpVoiceR.set(FilterType.LOWPASS, sampleRate, 3400f)
        hpVoice2L.set(FilterType.HIGHPASS, sampleRate, 180f); hpVoice2R.set(FilterType.HIGHPASS, sampleRate, 180f)
        lpVoice2L.set(FilterType.LOWPASS, sampleRate, 1400f); lpVoice2R.set(FilterType.LOWPASS, sampleRate, 1400f)
        hpHighL.set(FilterType.HIGHPASS, sampleRate, 4000f); hpHighR.set(FilterType.HIGHPASS, sampleRate, 4000f)
        lpLowL.set(FilterType.LOWPASS, sampleRate, 180f); lpLowR.set(FilterType.LOWPASS, sampleRate, 180f)
        hpLowL.set(FilterType.HIGHPASS, sampleRate, 20f); hpLowR.set(FilterType.HIGHPASS, sampleRate, 20f)
        cenL.set(FilterType.HIGHPASS, sampleRate, 150f); cenR.set(FilterType.HIGHPASS, sampleRate, 150f)
    }

    fun reset() {
        hpVoiceL.reset(); hpVoiceR.reset(); lpVoiceL.reset(); lpVoiceR.reset()
        hpVoice2L.reset(); hpVoice2R.reset(); lpVoice2L.reset(); lpVoice2R.reset()
        hpHighL.reset(); hpHighR.reset(); lpLowL.reset(); lpLowR.reset()
        hpLowL.reset(); hpLowR.reset(); cenL.reset(); cenR.reset()
        shortPow = 0.0; longPow = 0.0; prevShortPow = 0.0
        voicePow = 0.0; bassPow = 0.0; highPow = 0.0; bodyPow = 0.0; totalPow = 0.0
        slopeDbS = 0f; slopeSmooth = 0f; jumpHoldMs = 0f; jumpDb = 0f; prevMidEnv = 0f
        flux = 0f; fluxSmooth = 0f; initialized = false; samplesFed = 0L
        lastShortRms = 0f; lastLongRms = 0f; lastVoiceRatio = 0f; lastBassRatio = 0f; lastHighRatio = 0f
        lastBodyRatio = 0f; lastFlux = 0f; eventName = "NONE"; eventConf = 0f; eventSlope = 0f
        eventAtAbsSample = -1L; silenceMs = 0f
    }

    /** Feed [n] frames of the newest captured audio; [absStart] is its absolute sample index. */
    fun feed(l: FloatArray, r: FloatArray, n: Int, absStart: Long) {
        if (n <= 0) return
        val kS = (1f - exp(-n.toDouble() / (sampleRate * SHORT_TAU_S))).toFloat()
        val kL = (1f - exp(-n.toDouble() / (sampleRate * LONG_TAU_S))).toFloat()
        val kSl = (1f - exp(-n.toDouble() / (sampleRate * SLOPE_TAU_S))).toFloat()
        var sp = 0.0; var vp = 0.0; var bp = 0.0; var hp = 0.0; var bd = 0.0; var tp = 0.0; var fx = 0.0
        for (i in 0 until n) {
            val a = l[i]; val b = r[i]
            val m = (a + b) * 0.5f
            val v = lpVoiceL.process(hpVoiceL.process(a)); val vr = lpVoiceR.process(hpVoiceR.process(b))
            val bdL = lpVoice2L.process(hpVoice2L.process(a)); val bdR = lpVoice2R.process(hpVoice2R.process(b))
            val hiL = hpHighL.process(a); var hiR = hpHighR.process(b)
            val loL = hpLowL.process(lpLowL.process(a)); val loR = hpLowR.process(lpLowR.process(b))
            val ce = cenL.process(a) + cenR.process(b)
            val da = a.toDouble(); val db = b.toDouble()
            sp += da * da + db * db; tp += da * da + db * db
            vp += v.toDouble() * v + vr.toDouble() * vr
            bp += loL.toDouble() * loL + loR.toDouble() * loR
            hp += hiL.toDouble() * hiL + hiR.toDouble() * hiR
            bd += bdL.toDouble() * bdL + bdR.toDouble() * bdR
            val env = abs(ce)
            val d = env - prevMidEnv
            if (d > 0f) fx += d.toDouble()
            prevMidEnv = env
        }
        val inv = 1.0 / (2.0 * n)
        totalPow += tp * inv
        shortPow += (sp * inv - shortPow) * kS
        longPow += (sp * inv - longPow) * kL
        voicePow += (vp * inv - voicePow) * kS
        bassPow += (bp * inv - bassPow) * kS
        highPow += (hp * inv - highPow) * kS
        bodyPow += (bd * inv - bodyPow) * kS
        fluxSmooth += ((fx * inv).toFloat() - fluxSmooth) * kS
        val shortRms = kotlin.math.sqrt(shortPow.toFloat() + 1e-18f)
        val longRms = kotlin.math.sqrt(longPow.toFloat() + 1e-18f)
        val dtS = n.toDouble() / sampleRate
        if (!initialized) {
            prevShortPow = shortPow; initialized = true
            lastShortRms = shortRms; lastLongRms = longRms
        }
        val dDb = 10.0 * log10((shortPow + 1e-18) / (prevShortPow + 1e-18))
        val instSlope = (dDb / dtS).toFloat().coerceIn(-60f, 60f)
        slopeDbS += (instSlope - slopeDbS) * kSl
        slopeSmooth = slopeDbS
        prevShortPow = shortPow
        lastShortRms = shortRms; lastLongRms = longRms
        val tot = totalPow + 1e-18
        lastVoiceRatio = (voicePow / tot).toFloat().coerceIn(0f, 1f)
        lastBassRatio = (bassPow / tot).toFloat().coerceIn(0f, 1f)
        lastHighRatio = (highPow / tot).toFloat().coerceIn(0f, 1f)
        lastBodyRatio = (bodyPow / tot).toFloat().coerceIn(0f, 1f)
        lastFlux = fluxSmooth
        samplesFed += n
        val rms = shortRms
        // Event detection on the future audio.
        val longDb = 20.0 * log10(longRms + 1e-9)
        val shortDb = 20.0 * log10(rms + 1e-9)
        if (rms < MIN_RMS) {
            silenceMs += (dtS * 1000.0).toFloat()
            if (silenceMs >= 250f) { eventName = "CALM"; eventConf = 0.70f; eventAtAbsSample = absStart + n }
        } else {
            silenceMs = 0f
            // Jump detector: short-term energy exceeds the long-term memory by >= DROP_JUMP_DB.
            val jump = (shortDb - longDb).toFloat()
            if (jump > jumpDb) { jumpDb = jump; jumpHoldMs = 0f }
            jumpHoldMs += (dtS * 1000.0).toFloat()
            if (jumpDb >= DROP_JUMP_DB && jumpHoldMs <= 120f) {
                eventName = "DROP"; eventConf = ((jumpDb - DROP_JUMP_DB) / 8f + 0.45f).coerceIn(0.3f, 0.95f)
                eventAtAbsSample = absStart + n
            } else if (slopeDbS >= DROP_SLOPE_DB_S && jumpHoldMs > 120f) {
                eventName = "BUILD"; eventConf = ((slopeDbS - BUILD_SLOPE_DB_S) / 10f + 0.35f).coerceIn(0.25f, 0.9f)
                eventAtAbsSample = absStart + n
            } else if (slopeDbS >= BUILD_SLOPE_DB_S) {
                eventName = "BUILD"; eventConf = ((slopeDbS - BUILD_SLOPE_DB_S) / 12f + 0.25f).coerceIn(0.2f, 0.85f)
                eventAtAbsSample = absStart + n
            } else if (slopeDbS <= -BUILD_SLOPE_DB_S) {
                eventName = "ENERGY_FALL"; eventConf = ((-slopeDbS - BUILD_SLOPE_DB_S) / 12f + 0.25f).coerceIn(0.2f, 0.85f)
                eventAtAbsSample = absStart + n
            } else if (rms > DENSE_RMS) {
                eventName = "DENSE"; eventConf = 0.55f; eventAtAbsSample = absStart + n
            } else if (lastVoiceRatio >= VOICE_ENTRY_RATIO && lastBodyRatio >= 0.40f) {
                eventName = "VOICE_ENTRY"; eventConf = 0.45f; eventAtAbsSample = absStart + n
            } else if (rms < CALM_RMS) {
                eventName = "CALM"; eventConf = 0.50f; eventAtAbsSample = absStart + n
            } else if (rms > 0.30f) {
                eventName = "HIGH_ENERGY"; eventConf = 0.50f; eventAtAbsSample = absStart + n
            } else {
                eventName = "NONE"; eventConf = 0f; eventAtAbsSample = -1L
            }
        }
        eventSlope = slopeDbS
    }

    /** Control thread: build the immutable cue from the latest prediction (allocates). */
    fun buildCue(readTotalSamples: Long, delaySamples: Int, bufferedFutureMs: Int, sampleRate: Int, fallback: Boolean): LookaheadCueV035 {
        return LookaheadCueV035(
            source = if (delaySamples > 0 && !fallback) "stream" else "none",
            lookaheadMs = delaySamples * 1000 / sampleRate,
            event = eventName,
            // The output position corresponds to input sample (readTotal - eff); a future event at
            // input sample E happens (E + eff - readTotal) samples ahead of what is heard now.
            timeToEventMs = if (eventAtAbsSample >= 0) ((eventAtAbsSample + delaySamples - readTotalSamples).coerceAtLeast(0L) * 1000L / sampleRate).toInt() else 0,
            confidence = eventConf,
            futureRms = lastShortRms, energySlopeDbPerS = slopeSmooth,
            futureVoice = lastVoiceRatio, futureBass = lastBassRatio, futurePerc = lastFlux,
            bufferedFutureMs = bufferedFutureMs,
            stable = !fallback, fallbackRealtime = fallback,
        )
    }
    fun lastVoiceRatio(): Float = lastVoiceRatio
    fun lastBassRatio(): Float = lastBassRatio
    fun lastHighRatio(): Float = lastHighRatio
    fun lastShortRms(): Float = lastShortRms
    fun lastLongRms(): Float = lastLongRms
    fun currentEvent(): String = eventName
    fun currentEventConfidence(): Float = eventConf
    fun currentSlope(): Float = slopeSmooth
    fun lastFluxValue(): Float = lastFlux
}

/** v0.35 — UI/diagnostics snapshot of the external-source lookahead + pre-analysis state. */
data class LookaheadUiStateV035(
    val profile: LookaheadProfileV035 = LookaheadProfileV035.OFF,
    val externalSource: Boolean = false,
    val active: Boolean = false,
    val delayMs: Int = 0,
    val plannedDelayMs: Int = 0,
    val state: String = "off",
    val anticipationAvailable: Boolean = false,
    val realtimeOnly: Boolean = true,
    val fallbackAuto: Boolean = false,
    /** v0.36: external capture requested but unavailable (permission/unsupported/error). */
    val captureUnavailable: Boolean = false,
    /** v0.36: buffer flush + re-arm in progress after a fallback/track/seek. */
    val rearming: Boolean = false,
    val preanalysisDone: Boolean = false,
    val preanalysisStatus: String = "",
    val preanalysisProgressPct: Int = 0,
    val preanalysisEvents: Int = 0,
)

/** Pure text for the existing SMART screen (unit-testable, no Android dependency). */
fun lookaheadUiText(s: LookaheadUiStateV035): String {
    val la = when {
        s.captureUnavailable -> "Prélecture : source non capturable (capture externe indisponible) · temps réel"
        !s.externalSource && !s.active -> "Prélecture : inactive (source locale, timeline pré-analysée si disponible)"
        s.active -> "Prélecture active · retard ${s.delayMs} ms (${s.profile.label})" +
            if (s.anticipationAvailable) " · analyse anticipée disponible" else " · pas d'événement anticipé fiable"
        s.fallbackAuto -> "Prélecture : repli automatique temps réel (instabilité détectée), réarmement en cours"
        s.rearming -> "Prélecture : réarmement… (amorçage du tampon ${s.plannedDelayMs} ms)"
        s.realtimeOnly -> "Prélecture : temps réel uniquement (0 ms) · aucune analyse anticipée"
        else -> "Prélecture : amorçage… (retard prévu ${s.plannedDelayMs} ms)"
    }
    val pa = when {
        s.preanalysisDone -> "Préanalyse terminée · ${s.preanalysisStatus}"
        s.preanalysisProgressPct in 1..99 -> "Préanalyse en cours ${s.preanalysisProgressPct} % · ${s.preanalysisStatus}"
        else -> "Préanalyse : ${s.preanalysisStatus.ifBlank { "aucune" }}"
    }
    return "$la\n$pa"
}

/**
 * v0.35 — pure automatic real-time fallback / re-arm policy for external-source lookahead.
 * Connected to EngineHub: FALLBACK -> real-time passthrough (no audio cut), REARM -> flush +
 * re-arm the configured delay once the cooldown elapsed while playing.
 * Trigger: more than [underrunDelta] underrun blocks after the warm-up (capture instability).
 */
class LookaheadAutoFallbackV035(
    private val cooldownMs: Long = 12_000L,
    private val underrunDelta: Long = 2L,
    private val warmupMs: Long = 2_000L,
) {
    enum class Action { NONE, FALLBACK, REARM }
    var fallbackActive: Boolean = false
        private set
    private var fallbackAtMs: Long = 0L
    private var lastUnderruns: Long = 0L

    fun reset() { fallbackActive = false; fallbackAtMs = 0L; lastUnderruns = 0L }

    fun update(nowMs: Long, externalSource: Boolean, desiredDelayMs: Int, anyPlaying: Boolean, stats: LookaheadStatsV035, sampleRate: Int): Action {
        if (!externalSource || desiredDelayMs <= 0) {
            fallbackActive = false; fallbackAtMs = 0L; lastUnderruns = stats.underrunBlocks
            return Action.NONE
        }
        val delaySamples = desiredDelayMs.toLong() * sampleRate / 1000L
        val warm = stats.pulledSamples > delaySamples + sampleRate.toLong() * warmupMs / 1000L
        if (!warm) {
            // Before warm-up only follow the counter (reference for the first stable window).
            lastUnderruns = stats.underrunBlocks
            return Action.NONE
        }
        // Reference = underruns at warm-up completion (or counter reset); the fallback triggers
        // when the cumulative underrun count exceeds that reference by more than underrunDelta.
        if (stats.underrunBlocks < lastUnderruns) lastUnderruns = stats.underrunBlocks
        if (!fallbackActive && stats.underrunBlocks > lastUnderruns + underrunDelta) {
            fallbackActive = true; fallbackAtMs = nowMs; lastUnderruns = stats.underrunBlocks
            return Action.FALLBACK
        }
        if (fallbackActive && anyPlaying && nowMs - fallbackAtMs >= cooldownMs) {
            fallbackActive = false; fallbackAtMs = 0L; lastUnderruns = stats.underrunBlocks
            return Action.REARM
        }
        return Action.NONE
    }
}
