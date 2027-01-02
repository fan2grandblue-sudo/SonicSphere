package com.sonicsphere.core.smart

import com.sonicsphere.core.atmosphere.AtmospherePlanSummary
import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.atmosphere.EmotionAtmosphereBridge
import com.sonicsphere.core.atmosphere.SmartImmersiveSystem
import com.sonicsphere.core.stage.CinematicStageSystem
import com.sonicsphere.core.stage.StagePlan
import com.sonicsphere.core.dsp.DspMath
import com.sonicsphere.core.dsp.Fft
import com.sonicsphere.core.dsp.OnePole
import com.sonicsphere.core.modes.ModeId
import com.sonicsphere.core.musicai.MusicAiAnalyzer
import com.sonicsphere.core.musicai.MusicEmotionAnalysis
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

/** Content classes estimated locally by SMART. These are cautious estimates, not certainties. */
enum class ContentClass(val label: String) {
    UNKNOWN("Indéterminé"),
    SILENCE("Silence / pause"),
    SPEECH("Voix / parole"),
    CALM_MUSIC("Musique calme"),
    RHYTHMIC("Musique rythmée"),
    ENERGETIC("Passage énergique"),
    ORCHESTRAL("Orchestral / cinématique"),
}

/**
 * Immutable snapshot of the local signal measurements. Written on the audio
 * thread into a double-buffered instance, read by SMART tick on the control
 * thread. No allocation happens on the audio thread.
 */
class AnalysisMetrics {
    @Volatile var valid: Boolean = false
    @Volatile var rmsDb: Float = -90f
    @Volatile var peak: Float = 0f
    @Volatile var crestDb: Float = 0f
    @Volatile var dynamicSpreadDb: Float = 0f
    @Volatile var spectralCentroidHz: Float = 0f
    @Volatile var spectralFlux: Float = 0f
    @Volatile var fluxAverage: Float = 0f
    @Volatile var lowRatio: Float = 0f      // < 250 Hz
    @Volatile var midRatio: Float = 0f      // 250 Hz .. 4 kHz
    @Volatile var highRatio: Float = 0f     // > 4 kHz
    @Volatile var voiceBandRatio: Float = 0f // 300 Hz .. 3400 Hz
    @Volatile var voiceScore: Float = 0f    // 0..1 heuristic
    @Volatile var syllableRateHz: Float = 0f
    @Volatile var tempoBpm: Float = 0f
    @Volatile var tempoConfidence: Float = 0f
    @Volatile var transient: Boolean = false
    @Volatile var silenceMs: Long = 0
    @Volatile var clipping: Boolean = false
    @Volatile var weakSignal: Boolean = false
    @Volatile var updatedAtMs: Long = 0
    // v0.8 analysis extensions (Level 1 features for the Music Director).
    @Volatile var spectralRolloffHz: Float = 0f       // 85 % energy roll-off
    @Volatile var spectralFlatness: Float = 0f        // 0 = tonal, 1 = noise-like
    @Volatile var subBassRatio: Float = 0f            // < 120 Hz
    @Volatile var presenceRatio: Float = 0f           // 2–5 kHz
    @Volatile var airRatio: Float = 0f                // > 8 kHz
    @Volatile var stereoCorrelation: Float = 1f       // -1..1
    @Volatile var sideMidRatio: Float = 0f
    @Volatile var percussiveness: Float = 0f          // 0..1 (transient density + flux)
    @Volatile var onsetRateHz: Float = 0f             // onsets per second over the last 3 s
    @Volatile var dynamicRangeDb: Float = 0f          // p90 − p10 of the short-term RMS
    @Volatile var zeroCrossRate: Float = 0f

    /** Energy share of ten octave bands (31 Hz .. 16 kHz) in dB relative to total power; -90 when silent. */
    val bandShareDb: FloatArray = FloatArray(10) { -90f }

    /** Detached snapshot for asynchronous inference (v0.10): never shares mutable state. */
    fun copy(): AnalysisMetrics = AnalysisMetrics().also { it.copyFrom(this) }

    fun copyFrom(o: AnalysisMetrics) {
        valid = o.valid; rmsDb = o.rmsDb; peak = o.peak; crestDb = o.crestDb
        dynamicSpreadDb = o.dynamicSpreadDb; spectralCentroidHz = o.spectralCentroidHz
        spectralFlux = o.spectralFlux; fluxAverage = o.fluxAverage
        lowRatio = o.lowRatio; midRatio = o.midRatio; highRatio = o.highRatio
        voiceBandRatio = o.voiceBandRatio; voiceScore = o.voiceScore; syllableRateHz = o.syllableRateHz
        tempoBpm = o.tempoBpm; tempoConfidence = o.tempoConfidence; transient = o.transient
        silenceMs = o.silenceMs; clipping = o.clipping; weakSignal = o.weakSignal; updatedAtMs = o.updatedAtMs
        spectralRolloffHz = o.spectralRolloffHz; spectralFlatness = o.spectralFlatness
        subBassRatio = o.subBassRatio; presenceRatio = o.presenceRatio; airRatio = o.airRatio
        stereoCorrelation = o.stereoCorrelation; sideMidRatio = o.sideMidRatio
        percussiveness = o.percussiveness; onsetRateHz = o.onsetRateHz
        dynamicRangeDb = o.dynamicRangeDb; zeroCrossRate = o.zeroCrossRate
        System.arraycopy(o.bandShareDb, 0, bandShareDb, 0, bandShareDb.size)
    }
}

/**
 * Streaming signal analyzer. [analyze] runs on the audio thread and only uses
 * preallocated buffers; it publishes a snapshot every hop (2048 samples by
 * default, ~43 ms at 48 kHz).
 */
class SignalAnalyzer(val sampleRate: Int = 48000) {
    companion object {
        const val FFT_SIZE = 4096
        const val HOP = 2048
    }

    private val fft = Fft(FFT_SIZE)
    private val window = Fft.hann(FFT_SIZE)
    private val fftIn = FloatArray(FFT_SIZE)
    private val re = FloatArray(FFT_SIZE)
    private val im = FloatArray(FFT_SIZE)
    private val power = FloatArray(FFT_SIZE / 2 + 1)
    private val ringL = FloatArray(FFT_SIZE)
    private val ringR = FloatArray(FFT_SIZE)
    private var ringPos = 0
    private var hopCounter = 0
    private val prevMag = FloatArray(FFT_SIZE / 2 + 1)
    private val curMag = FloatArray(FFT_SIZE / 2 + 1)
    private var prevMagValid = false
    private val bandPower = FloatArray(10)
    private val bandIndex = IntArray(FFT_SIZE / 2 + 1)

    private val envFollower = OnePole()
    private var hopEnvSum = 0f
    private var hopEnvSqSum = 0f
    private var hopEnvCount = 0
    private val envHistory = FloatArray(64)
    private var envHistoryPos = 0
    private var envHistoryCount = 0

    private var hopPeak = 0f
    private var hopSqSum = 0.0
    private var hopCount = 0
    private var hopClip = 0
    private var hopZeroCross = 0
    private var hopPrevMono = 0f
    private var hopLR = 0.0
    private var hopLL = 0.0
    private var hopRR = 0.0
    private var hopMidSq = 0.0
    private var hopSideSq = 0.0
    private val transientHist = FloatArray(64)
    private var transientPos = 0
    private var transientCount = 0
    private val rmsScratch = FloatArray(64)
    private val rmsHistory = FloatArray(64)
    private var rmsHistoryPos = 0
    private var rmsHistoryCount = 0

    private var fluxAverage = 0.01f
    // Sub-hop onset refinement scratch state (no allocation on the audio thread).
    private var fluxPrev2 = 0f
    private var fluxPrev = 0f
    private var hopPrevSample = 0L
    private var prevWasTransient = false
    private var onsetSerial = 0
    private var refinedSerial = -1
    private var refinedPeriod = 0f
    private val onsetTimes = FloatArray(12)
    // Preallocated scratch arrays for tempo estimation (no allocation on the audio thread).
    private val tempoOrdered = FloatArray(12)
    private val tempoIntervals = FloatArray(12)
    private val tempoSorted = FloatArray(12)
    private var onsetPos = 0
    private var onsetCount = 0
    private var lastOnsetSample = -100000L
    private var totalSamples = 0L
    private var silenceSamples = 0L

    private val snapA = AnalysisMetrics()
    private val snapB = AnalysisMetrics()
    @Volatile private var published: AnalysisMetrics = snapA
    @Volatile private var publishedIsA = true
    @Volatile private var resetRequested = false
    private var sampleClockMs = 0L

    init {
        envFollower.setCutoff(sampleRate, 28f)
        // Octave-band edges matching the 10-band graphic EQ (31 Hz .. 16 kHz).
        val edges = floatArrayOf(22f, 44f, 88f, 177f, 354f, 707f, 1414f, 2828f, 5657f, 11314f, 20000f)
        val binHz = sampleRate.toFloat() / FFT_SIZE
        for (b in 0..FFT_SIZE / 2) {
            val f = b * binHz
            var idx = 9
            for (i in 0 until 10) {
                if (f < edges[i + 1]) { idx = i; break }
            }
            bandIndex[b] = if (f < edges[0]) -1 else idx
        }
    }

    /**
     * Requests a reset of the analysis window. Safe to call from any thread: the buffers are
     * cleared on the next [analyze] call (audio thread) and the published snapshot is marked
     * invalid immediately so the control thread never reads stale measurements.
     */
    fun reset() {
        resetRequested = true
        published.valid = false
    }

    /** Audio thread only: clears every analysis buffer and accumulator. */
    private fun resetBuffers() {
        ringPos = 0; hopCounter = 0; prevMagValid = false
        envFollower.reset()
        java.util.Arrays.fill(prevMag, 0f); java.util.Arrays.fill(envHistory, 0f); java.util.Arrays.fill(rmsHistory, 0f)
        envHistoryPos = 0; envHistoryCount = 0; rmsHistoryPos = 0; rmsHistoryCount = 0
        fluxAverage = 0.01f
        java.util.Arrays.fill(transientHist, 0f); transientPos = 0; transientCount = 0
        fluxPrev2 = 0f; fluxPrev = 0f; hopPrevSample = 0L; prevWasTransient = false
        onsetSerial = 0; refinedSerial = -1; refinedPeriod = 0f
        onsetPos = 0; onsetCount = 0; lastOnsetSample = -100000L
        totalSamples = 0; silenceSamples = 0
        sampleClockMs = 0L
        hopPeak = 0f; hopSqSum = 0.0; hopCount = 0; hopClip = 0
        hopEnvSum = 0f; hopEnvSqSum = 0f; hopEnvCount = 0
        hopZeroCross = 0; hopPrevMono = 0f; hopLR = 0.0; hopLL = 0.0; hopRR = 0.0; hopMidSq = 0.0; hopSideSq = 0.0
    }

    /** Latest published snapshot. Do not modify it. */
    fun current(): AnalysisMetrics = published

    /** Audio thread: feeds interleaved-free stereo samples. No allocation. */
    fun analyze(l: FloatArray, r: FloatArray, frames: Int) {
        if (resetRequested) {
            resetRequested = false
            resetBuffers()
        }
        for (n in 0 until frames) {
            val left = l[n]; val right = r[n]
            val safeL = if (DspMath.isFinite(left)) left else 0f
            val safeR = if (DspMath.isFinite(right)) right else 0f
            ringL[ringPos] = safeL
            ringR[ringPos] = safeR
            ringPos++
            if (ringPos >= FFT_SIZE) ringPos = 0

            val a = max(abs(safeL), abs(safeR))
            if (a > hopPeak) hopPeak = a
            if (a >= 0.985f) hopClip++
            val mono = 0.5f * (safeL + safeR)
            hopSqSum += mono.toDouble() * mono
            if (hopCount > 0 && (mono > 0f) != (hopPrevMono > 0f)) hopZeroCross++
            hopPrevMono = mono
            hopLR += safeL.toDouble() * safeR; hopLL += safeL.toDouble() * safeL; hopRR += safeR.toDouble() * safeR
            hopMidSq += mono.toDouble() * mono
            val sideM = 0.5f * (safeL - safeR)
            hopSideSq += sideM.toDouble() * sideM
            hopCount++
            val env = abs(envFollower.process(mono))
            hopEnvSum += env
            hopEnvSqSum += env * env
            hopEnvCount++
            totalSamples++
            if (a < 0.002f) silenceSamples++

            hopCounter++
            if (hopCounter >= HOP) {
                hopCounter = 0
                processHop()
            }
        }
    }

    /** Phase coherence (0..1) of the recorded onsets for a candidate period, in seconds. */
    private fun coherence(period: Float, count: Int): Float {
        var cr = 0f
        var ci = 0f
        for (i in 0 until count) {
            val ph = DspMath.TWO_PI * (tempoOrdered[i] / period)
            cr += kotlin.math.cos(ph.toDouble()).toFloat()
            ci += kotlin.math.sin(ph.toDouble()).toFloat()
        }
        return sqrt(cr * cr + ci * ci) / count
    }

    private fun processHop() {
        val hopMs = 1000f * HOP / sampleRate
        sampleClockMs += hopMs.toLong()
        val frames = max(1, hopCount)
        val rms = sqrt((hopSqSum / frames).toFloat())
        val rmsDb = 20f * log10(max(rms, 1e-7f))
        val peak = hopPeak
        val crest = peak / max(rms, 1e-6f)
        val crestDb = 20f * log10(max(crest, 1f))
        val envMean = hopEnvSum / max(1, hopEnvCount)
        val envVar = max(0f, hopEnvSqSum / max(1, hopEnvCount) - envMean * envMean)
        val envStd = sqrt(envVar)

        // FFT of the latest FFT_SIZE samples (chronological order from ringPos).
        for (i in 0 until FFT_SIZE) {
            val idx = ringPos + i
            val j = if (idx >= FFT_SIZE) idx - FFT_SIZE else idx
            fftIn[i] = 0.5f * (ringL[j] + ringR[j])
        }
        // fftIn is a separate buffer: powerSpectrum() reorders its input in place.
        fft.powerSpectrum(fftIn, window, re, im, power)

        val half = FFT_SIZE / 2
        val binHz = sampleRate.toFloat() / FFT_SIZE
        for (i in 0 until 10) bandPower[i] = 0f
        var totalPower = 0f
        var weightedFreq = 0f
        var lowP = 0f; var midP = 0f; var highP = 0f; var voiceP = 0f
        var subP = 0f; var presP = 0f; var airP = 0f
        var logP = 0.0; var flatN = 0
        var flux = 0f
        for (b in 1..half) {
            val p = power[b]
            val mag = sqrt(p)
            curMag[b] = mag
            val f = b * binHz
            totalPower += p
            weightedFreq += f * p
            if (f < 120f) subP += p
            if (f in 2000f..5000f) presP += p
            if (f > 8000f) airP += p
            logP += kotlin.math.ln(p.toDouble() + 1e-12); flatN++
            val bi = bandIndex[b]
            if (bi >= 0) bandPower[bi] += p
            when {
                f < 250f -> lowP += p
                f < 4000f -> midP += p
                else -> highP += p
            }
            if (f in 300f..3400f) voiceP += p
            if (prevMagValid) {
                val d = mag - prevMag[b]
                if (d > 0f) flux += d
            }
        }
        var magSum = 0f
        for (b in 1..half) { magSum += curMag[b]; prevMag[b] = curMag[b] }
        prevMagValid = true
        val normFlux = if (magSum > 1e-6f) flux / magSum else 0f
        fluxAverage = fluxAverage * 0.9f + normFlux * 0.1f
        val centroid = if (totalPower > 1e-9f) weightedFreq / totalPower else 0f
        val safeTotal = max(totalPower, 1e-12f)
        val lowRatio = lowP / safeTotal
        val midRatio = midP / safeTotal
        val highRatio = highP / safeTotal
        val voiceBandRatio = voiceP / safeTotal
        val subBassRatio = subP / safeTotal
        val presenceRatio = presP / safeTotal
        val airRatio = airP / safeTotal
        // 85 % spectral roll-off.
        var rollAcc = 0f
        var rolloffHz = 0f
        val rollTarget = totalPower * 0.85f
        for (b in 1..half) {
            rollAcc += power[b]
            if (rollAcc >= rollTarget) { rolloffHz = b * binHz; break }
        }
        val flatness = if (totalPower > 1e-9f && flatN > 0) {
            (kotlin.math.exp(logP / flatN) / (totalPower / flatN)).toFloat().coerceIn(0f, 1f)
        } else 0f

        // Envelope / syllable modulation history.
        envHistory[envHistoryPos] = envMean
        envHistoryPos = (envHistoryPos + 1) % envHistory.size
        if (envHistoryCount < envHistory.size) envHistoryCount++
        var modulationDepth = 0f
        var syllableRate = 0f
        if (envHistoryCount >= 8) {
            var m = 0f
            for (i in 0 until envHistoryCount) m += envHistory[i]
            m /= envHistoryCount
            var v = 0f
            for (i in 0 until envHistoryCount) { val d = envHistory[i] - m; v += d * d }
            v /= envHistoryCount
            modulationDepth = if (m > 1e-5f) sqrt(v) / m else 0f
            // Count upward threshold crossings around the mean (hop rate = 1000/hopMs).
            var crossings = 0
            val thr = m * 0.25f
            var wasAbove = envHistory[0] > m + thr
            for (i in 1 until envHistoryCount) {
                val above = envHistory[i] > m + thr
                if (above && !wasAbove) crossings++
                wasAbove = above
            }
            val seconds = envHistoryCount * hopMs / 1000f
            syllableRate = crossings / max(seconds, 0.01f) / 2f // full cycles = 2 crossings
        }

        // Speech heuristic: voice-band dominance + syllabic modulation (2..9 Hz).
        var voiceScore = 0f
        if (rmsDb > -48f) {
            val bandScore = DspMath.clamp((voiceBandRatio - 0.42f) / 0.33f, 0f, 1f)
            val modScore = DspMath.clamp((modulationDepth - 0.12f) / 0.4f, 0f, 1f)
            val sylScore = if (syllableRate in 1.2f..9f) 1f else DspMath.clamp(1f - abs(syllableRate - 4.5f) / 6f, 0f, 1f)
            voiceScore = DspMath.clamp(0.45f * bandScore + 0.35f * modScore + 0.2f * sylScore * bandScore, 0f, 1f)
        }

        // Onset detection and tempo estimation. An onset is confirmed one hop later and refined
        // with a parabolic interpolation of the spectral-flux peak (sub-hop timing): this removes
        // most of the 42.7 ms quantisation of the 2048-sample hop from the tempo estimate.
        val transient = normFlux > fluxAverage * 1.8f + 0.015f && rmsDb > -42f
        transientHist[transientPos] = if (transient) 1f else 0f
        transientPos = (transientPos + 1) % transientHist.size
        if (transientCount < transientHist.size) transientCount++
        var transientSum = 0f
        for (i in 0 until transientCount) transientSum += transientHist[i]
        val transientDensity = transientSum / max(1, transientCount)
        if (prevWasTransient && fluxPrev >= fluxPrev2 && fluxPrev > normFlux) {
            val denom = fluxPrev2 - 2f * fluxPrev + normFlux
            val delta = if (denom < -1e-9f) DspMath.clamp(0.5f * (fluxPrev2 - normFlux) / denom, -0.75f, 0.75f) else 0f
            val onset = hopPrevSample + (delta * HOP).toLong()
            if (onset - lastOnsetSample > (sampleRate * 0.16f).toLong()) {
                lastOnsetSample = onset
                onsetTimes[onsetPos] = onset.toFloat() / sampleRate
                onsetPos = (onsetPos + 1) % onsetTimes.size
                if (onsetCount < onsetTimes.size) onsetCount++
                onsetSerial++
            }
        }
        fluxPrev2 = fluxPrev
        fluxPrev = normFlux
        hopPrevSample = totalSamples
        prevWasTransient = transient
        var tempoBpm = 0f
        var tempoConfidence = 0f
        if (onsetCount >= 4) {
            val count = onsetCount - 1
            // Reconstruct chronological order: oldest = onsetPos (when full) or 0.
            val start = if (onsetCount == onsetTimes.size) onsetPos else 0
            for (i in 0 until onsetCount) tempoOrdered[i] = onsetTimes[(start + i) % onsetTimes.size]
            for (i in 0 until count) tempoIntervals[i] = tempoOrdered[i + 1] - tempoOrdered[i]
            for (i in 0 until count) tempoSorted[i] = tempoIntervals[i]
            java.util.Arrays.sort(tempoSorted, 0, count)
            val median = tempoSorted[count / 2]
            if (median > 0.12f) {
                // Refine the period by maximizing the phase coherence of the onsets around the
                // median interval (computed once per new onset, never on every hop).
                if (refinedSerial != onsetSerial) {
                    refinedSerial = onsetSerial
                    var bestP = median
                    var bestS = -1f
                    for (st in 0..48) {
                        val cand = median * (0.82f + 0.36f * st / 48f)
                        val sc = coherence(cand, onsetCount)
                        if (sc > bestS) { bestS = sc; bestP = cand }
                    }
                    val step = median * 0.36f / 48f
                    val sL = coherence(bestP - step, onsetCount)
                    val sR = coherence(bestP + step, onsetCount)
                    val den = sL - 2f * bestS + sR
                    val off = if (den < -1e-9f) DspMath.clamp(0.5f * (sL - sR) / den, -0.5f, 0.5f) else 0f
                    refinedPeriod = bestP + off * step
                }
                val period = if (refinedPeriod > 0.12f) refinedPeriod else median
                var bpm = 60f / period
                while (bpm < 60f) bpm *= 2f
                while (bpm > 190f) bpm /= 2f
                var mean = 0f
                for (i in 0 until count) mean += tempoIntervals[i]
                mean /= count
                var var0 = 0f
                for (i in 0 until count) { val d = tempoIntervals[i] - mean; var0 += d * d }
                val cv = sqrt(var0 / count) / max(mean, 1e-3f)
                val regularity = DspMath.clamp(1f - cv * 1.6f, 0f, 1f)
                // Count intervals close to the median.
                var close = 0
                for (i in 0 until count) if (abs(tempoIntervals[i] - median) <= median * 0.2f) close++
                val consistency = close.toFloat() / count
                tempoBpm = bpm
                var confidence = DspMath.clamp(0.5f * regularity + 0.5f * consistency, 0f, 1f) * DspMath.clamp(onsetCount / 5f, 0.3f, 1f)
                // Voice-dominant material without a low-frequency pulse (speech, a cappella, solo
                // voice, midrange-only passages): syllables and strums create periodic onsets but
                // no reliable musical beat. Keep the estimate as a weak measurement only so the
                // UI never shows an invented BPM for this content (confidence stays below 0.60).
                if (voiceScore >= 0.70f && lowRatio < 0.10f) confidence *= 0.35f
                tempoConfidence = confidence
            }
        }

        // Silence and weak signal tracking.
        if (rmsDb < -55f) silenceSamples += HOP else silenceSamples = 0
        val silenceMs = silenceSamples * 1000L / sampleRate

        // Dynamic spread from the last 32 RMS values (dB standard deviation).
        rmsHistory[rmsHistoryPos] = rmsDb
        rmsHistoryPos = (rmsHistoryPos + 1) % rmsHistory.size
        if (rmsHistoryCount < rmsHistory.size) rmsHistoryCount++
        var spread = 0f
        if (rmsHistoryCount >= 8) {
            var m = 0f
            for (i in 0 until rmsHistoryCount) m += rmsHistory[i]
            m /= rmsHistoryCount
            var v = 0f
            for (i in 0 until rmsHistoryCount) { val d = rmsHistory[i] - m; v += d * d }
            spread = sqrt(v / rmsHistoryCount)
        }

        // v0.8 Level 1 features: onset rate, percussiveness, stereo image, dynamic range, ZCR.
        val nowSec = totalSamples.toFloat() / sampleRate
        var onsets3s = 0
        for (i in 0 until onsetCount) if (onsetTimes[i] >= nowSec - 3f) onsets3s++
        val onsetRate = onsets3s / 3f
        val corr = if (hopLL > 1e-12 && hopRR > 1e-12) (hopLR / sqrt(hopLL * hopRR)).toFloat().coerceIn(-1f, 1f)
        else if (hopLL <= 1e-12 && hopRR <= 1e-12) 1f else 0f
        val sideMid = if (hopMidSq > 1e-12) sqrt(hopSideSq / hopMidSq).toFloat() else 0f
        val percussive = (0.55f * transientDensity + 0.45f * DspMath.clamp(normFlux / max(fluxAverage * 3f, 0.03f), 0f, 1f)).coerceIn(0f, 1f)
        val zcr = hopZeroCross * sampleRate.toFloat() / max(1, frames)
        var dynamicRange = 0f
        if (rmsHistoryCount >= 8) {
            for (i in 0 until rmsHistoryCount) rmsScratch[i] = rmsHistory[i]
            java.util.Arrays.sort(rmsScratch, 0, rmsHistoryCount)
            val lo = rmsScratch[(rmsHistoryCount * 0.1f).toInt().coerceIn(0, rmsHistoryCount - 1)]
            val hi = rmsScratch[(rmsHistoryCount * 0.9f).toInt().coerceIn(0, rmsHistoryCount - 1)]
            dynamicRange = hi - lo
        }

        val clipping = hopClip > max(2, frames / 500)
        val weak = !clipping && rmsDb in -55f..-40f

        // Publish into the inactive snapshot, then swap.
        val dst = if (publishedIsA) snapB else snapA
        dst.valid = true
        dst.rmsDb = rmsDb
        dst.peak = peak
        dst.crestDb = crestDb
        dst.dynamicSpreadDb = spread
        dst.spectralCentroidHz = centroid
        dst.spectralFlux = normFlux
        dst.fluxAverage = fluxAverage
        dst.lowRatio = lowRatio
        dst.midRatio = midRatio
        dst.highRatio = highRatio
        dst.voiceBandRatio = voiceBandRatio
        dst.voiceScore = voiceScore
        dst.syllableRateHz = syllableRate
        dst.tempoBpm = tempoBpm
        dst.tempoConfidence = tempoConfidence
        dst.transient = transient
        dst.silenceMs = silenceMs
        dst.clipping = clipping
        dst.weakSignal = weak
        dst.updatedAtMs = sampleClockMs
        dst.spectralRolloffHz = rolloffHz
        dst.spectralFlatness = flatness
        dst.subBassRatio = subBassRatio
        dst.presenceRatio = presenceRatio
        dst.airRatio = airRatio
        dst.stereoCorrelation = corr
        dst.sideMidRatio = sideMid
        dst.percussiveness = percussive
        dst.onsetRateHz = onsetRate
        dst.dynamicRangeDb = dynamicRange
        dst.zeroCrossRate = zcr
        if (rmsDb < -60f) {
            for (i in 0 until 10) dst.bandShareDb[i] = -90f
        } else {
            for (i in 0 until 10) dst.bandShareDb[i] = 10f * log10(max(bandPower[i] / safeTotal, 1e-6f))
        }
        publishedIsA = !publishedIsA
        published = dst

        // Reset per-hop accumulators.
        hopPeak = 0f; hopSqSum = 0.0; hopCount = 0; hopClip = 0
        hopEnvSum = 0f; hopEnvSqSum = 0f; hopEnvCount = 0
        hopZeroCross = 0; hopPrevMono = 0f; hopLR = 0.0; hopLL = 0.0; hopRR = 0.0; hopMidSq = 0.0; hopSideSq = 0.0
    }
}

/** Configuration of SMART: sensitivity, allowed categories, hysteresis and locking. */
data class SmartConfig(
    /** 0..1: raises or lowers detection thresholds. */
    val sensitivity: Float = 0.5f,
    /** Profiles SMART is allowed to select. */
    val enabledProfiles: Set<ModeId> = DEFAULT_PROFILES,
    /** Confidence below which SMART keeps its current choice. */
    val minConfidence: Float = 0.45f,
    /** How long a new candidate must stay stable before it is applied. */
    val holdMs: Long = 1500L,
    /** Minimum time between two profile switches. */
    val minDwellMs: Long = 6000L,
    /** When true, SMART keeps the locked profile and only explains measurements. */
    val locked: Boolean = false,
    /** Manual profile lock (overrides decisions when set and [locked] is true). */
    val lockedProfile: ModeId? = null,
    /** Adapt intensity continuously to energy (0..1) or keep fixed intensities. */
    val adaptiveIntensity: Boolean = true,
    /** Maximum number of history entries kept. */
    val historyLimit: Int = 40,
    /** V0.8: SMART personality (Balanced = discreet and faithful, Immersive = wider and more theatrical). */
    val personality: SmartPersonality = SmartPersonality.BALANCED,
    /** V0.10: user may disable the optional local AI model (no effect while no model is attached). */
    val aiEnabled: Boolean = true,
    /** V0.10: resource-saving mode: inference spaced further apart (no model attached today). */
    val aiEconomyMode: Boolean = false,
    /** v0.17: enables the real Artistic Atmosphere bus in audio (independent, opt-in, off by default). */
    val atmosphereEnabled: Boolean = false,
    /** v0.17: style of the Artistic Atmosphere bus (Director / Cinematic / Dreamscape). */
    val atmosphereStyle: AtmosphereStyle = AtmosphereStyle.DIRECTOR,
) {
    companion object {
        val DEFAULT_PROFILES: Set<ModeId> = setOf(
            ModeId.SPATIAL_3D, ModeId.MOTION_4D, ModeId.ORBIT_8D, ModeId.IMMERSIVE_360,
            ModeId.VOCAL, ModeId.DIALOGUE, ModeId.CONCERT, ModeId.CINEMA, ModeId.NIGHT, ModeId.BASS, ModeId.LOUDNESS,
        )
    }
}

/** One explained SMART decision. */
data class SmartDecision(
    val profile: ModeId,
    val intensity: Float,
    val reason: String,
    val confidence: Float,
    val content: ContentClass,
    val freezeMotion: Boolean,
    val clippingWarning: Boolean,
    val weakSignal: Boolean,
    val timestampMs: Long,
    val metrics: AnalysisMetrics,
    /** Voice Anchor: true while a stable vocal passage keeps spatial motion restrained. */
    val voiceAnchor: Boolean = false,
    /** 0..1 confidence of the vocal estimate (energy + temporal stability heuristic). */
    val voiceConfidence: Float = 0f,
    /** Plain-language Dynamic Environment state derived from energy and dynamics. */
    val dynamicEnvironment: String = "Analyse en cours",
    /** Profile active before the last accepted change (null before the first change). */
    val previousProfile: ModeId? = null,
    /** Cause of the last accepted change, for the explainability panel. */
    val lastChangeReason: String = "",
    /** Dynamic Environment targets (0..1, already smoothed and attenuated under Voice Anchor). */
    val environmentDepth: Float = 0f,
    val environmentWidth: Float = 0f,
    val environmentDiffusion: Float = 0f,
    /** Profile currently waiting for hysteresis, if any (for explainability). */
    val pendingProfile: ModeId? = null,
    /** How long the pending candidate has been stable (0 when none is pending). */
    val stableForMs: Long = 0L,
    /** Number of accepted profile switches during the last 60 s (anti-oscillation indicator). */
    val recentSwitches: Int = 0,
    // v0.8 Music Director fields (all optional, default to the neutral values).
    val personality: SmartPersonality = SmartPersonality.BALANCED,
    val section: SectionType = SectionType.UNKNOWN,
    val sectionConfidence: Float = 0f,
    val dominantElement: DominantElement = DominantElement.UNKNOWN,
    /** False when SMART deliberately does nothing new on this tick. */
    val intervene: Boolean = true,
    /** Target transition duration advised by the director (ms). */
    val transitionMs: Int = 1000,
    val energyTrendDb: Float = 0f,
    val tension: Float = 0f,
    val novelty: Float = 0f,
    val environmentAmbience: Float = 0f,
    /** v0.9: smoothed intention and effect layers built by the independent ArtisticDirector. */
    val artistic: ArtisticIntent = ArtisticIntent.NEUTRAL,
    /** v0.16: real local music-emotion result (CLAP2-M int8 + emotion42), null when absent or stale. */
    val emotion: MusicEmotionAnalysis? = null,
    /** v0.16: Artistic Atmosphere preview computed from the model result; never applied to audio. */
    val atmospherePlan: AtmospherePlanSummary? = null,
)

/** Entry of the local SMART history. */
data class SmartEvent(val timestampMs: Long, val profile: ModeId, val content: ContentClass, val reason: String, val confidence: Float)

/**
 * SMART: local, deterministic, explainable decision engine.
 *
 * Pipeline: [SignalAnalyzer] measures → weighted rules produce a candidate
 * [SmartDecision] with a confidence → a hysteresis state machine applies it
 * only after it has been stable for [SmartConfig.holdMs] and after
 * [SmartConfig.minDwellMs] since the last switch. Anti-oscillation: repeated
 * switches in a short window extend the hold time and raise the confidence bar.
 * No audio ever leaves the device.
 */
/**
 * @param legacyStageV023 false (default) = v0.24 contextual director and spatial stage;
 * true = historical v0.23 stage system, kept only to reproduce the v0.23 A/B bench bit for bit.
 */
class SmartEngine(
    val sampleRate: Int = 48000,
    val legacyStageV023: Boolean = false,
    /** v0.25: true = SMART music spatial identities (MusicSpatialStageV025 + director, no added sound). */
    val enableSpatialV025: Boolean = false,
    /** v0.26: true = true 3D spatial perception (MusicSpatialStageV026 + director v0.26, no added sound). */
    val enableSpatialV026: Boolean = false,
    /** v0.27: true = Unified Intelligent Spatial Engine (MusicSpatialStageV027 + director v0.27, existing spatial engines, no added sound). */
    val enableSpatialV027: Boolean = false,
    /** v0.28: true = Audible Spatialization Breakthrough (MusicSpatialStageV028 + director v0.28, no added sound). */
    val enableSpatialV028: Boolean = false,
    /** v0.29: true = Audio Stability, Musical Intelligence & Artistic Direction (MusicSpatialStageV029 + director v0.29). */
    val enableSpatialV029: Boolean = false,
    /** v0.30: true = Spatial Restoration, True Music Intelligence & Dynamic Direction (V030 stack). */
    val enableSpatialV030: Boolean = false,
    /** v0.31: Immersion intensive, Voice-First Protection and saturation guard (V031 stack). */
    val enableSpatialV031: Boolean = false,
    /** v0.32: Voice-First Recovery, DSP Stability & Intelligent Spatial Protection (V032 stack). */
    val enableSpatialV032: Boolean = false,
    /** v0.33: Adaptive Stereo Balance, True Spatial Immersion & Audio Fidelity (V033 stack). */
    val enableSpatialV033: Boolean = false,
    /** v0.34: Predictive Spatial Engine, Adaptive Balance, Music Intelligence & True Lookahead (V034 stack). */
    val enableSpatialV034: Boolean = false,
    /** v0.35: Corrective Spatial Engine, unbiased balance, true-peak guard, multiformat pre-analysis (V035 stack). */
    val enableSpatialV035: Boolean = false,
    /** v0.36: Audio Quality Recovery & Bass/Vocal Stability (V036 stage, same director). */
    val enableSpatialV036: Boolean = false,
    /** v0.37: Spatial Restoration & Audio Engine Correction (V037 stage + director V037). */
    val enableSpatialV037: Boolean = false,
    /** v0.38: audit fixes + accents ponctuels/respiration (V038 stage + director V038). */
    val enableSpatialV038: Boolean = false,
    /** v0.39: diagnostic, CPU JIT fix, voice/bass and balance coordination (V039 stack). */
    val enableSpatialV039: Boolean = false,
    /** v0.40: pan-aware stereo side, onset-selective bass limiter, contextual spatial grammar. */
    val enableSpatialV040: Boolean = false,
    /** v0.41: balance-neutral dry core, single engine-bias trim, bus instrumentation (V041 stage). */
    val enableSpatialV041: Boolean = false,
    /** v0.42: focus root-cause fix, no azBias, no whole-mix M/S morph (V042 stage). */
    val enableSpatialV042: Boolean = false,
) {
    val analyzer = SignalAnalyzer(sampleRate)
    var config: SmartConfig = SmartConfig()
        private set

    private var currentDecision: SmartDecision? = null
    private var candidateProfile: ModeId? = null
    private var candidateSinceMs: Long = 0L
    private var lastSwitchMs: Long = -1_000_000L
    private var voiceMean = 0f
    private var voiceVariance = 0f
    private var voiceConfidence = 0f
    private var voiceAnchorActive = false
    private var lastRmsDb = -90f
    private var scorePositionMs = -1L
    private var scorePlaying = false
    private var lastChangeReason = "Aucun changement accepté"
    private var previousProfile: ModeId? = null
    private var pendingCandidate: ModeId? = null
    private var envDepth = 0f
    private var envWidth = 0f
    private var envDiffusion = 0f
    private var envAmbience = 0f
    // v0.8 temporal memory (~30 s) and heuristic structure tracker (control thread only).
    private val memory = TemporalMemory()
    private val structure = StructureTracker()
    // v0.12 real temporal fusion of the musical understanding (control thread only).
    val temporalFusion = TemporalFusion()
    // v0.12 deterministic music-structure analysis (control thread only).
    val musicStructure = MusicStructureAnalyzer()
    // v0.9 independent artistic director state (control thread only).
    private val artisticState = ArtisticState()
    // v0.10 asynchronous host for YAMNet (acoustic AudioSet tags).
    val aiHost = AiAnalysisHost()
    // v0.16: real local music-emotion model (CLAP2-M int8 + emotion42), attached by EngineHub.
    val musicAi = MusicAiAnalyzer()
    // v0.19: SMART Immersive 2.0 — analysis → direction → smoothing (control thread only).
    private val immersiveSystem = SmartImmersiveSystem()
    // v0.23: event detection + Cinematic/Dreamscape stage director (control thread only).
    private val stageSystem = CinematicStageSystem()
    // v0.24: contextual profile analysis + sound selection + spatial gain (control thread only).
    private val stageSystemV024 = com.sonicsphere.core.stage.CinematicStageSystemV024()
    // v0.25: music-spatial identities (DIRECTOR / CINEMATIC / DREAMSCAPE) — transforms the music, adds no sound.
    private val spatialSystemV025 = com.sonicsphere.core.stage.SmartSpatialSystemV025(sampleRate)
    /** v0.25: latest audio-thread telemetry, injected by EngineHub before [tick] (null = control only). */
    @Volatile var spatialTelemetry: com.sonicsphere.core.stage.StageTelemetryV025? = null
    // v0.26: true 3D spatial perception (binaural field positioning, persistent dry centre).
    private val spatialSystemV026 = com.sonicsphere.core.stage.SmartSpatialSystemV026(sampleRate)
    @Volatile var spatialTelemetryV026: com.sonicsphere.core.stage.StageTelemetryV026? = null
    // v0.27: unified intelligent spatial engine (existing spatial engines driven on the whole bass-free music).
    private val spatialSystemV027 = com.sonicsphere.core.stage.SmartSpatialSystemV027(sampleRate)
    @Volatile var spatialTelemetryV027: com.sonicsphere.core.stage.StageTelemetryV027? = null
    // v0.28: audible spatialization breakthrough (strong HRTF orbit, side-boost width stage, distinct identities).
    private val spatialSystemV028 = com.sonicsphere.core.stage.SmartSpatialSystemV028(sampleRate)
    @Volatile var spatialTelemetryV028: com.sonicsphere.core.stage.StageTelemetryV028? = null
    // v0.29: audio stability + musical intelligence + gesture director.
    private val spatialSystemV029 = com.sonicsphere.core.stage.SmartSpatialSystemV029(sampleRate)
    @Volatile var spatialTelemetryV029: com.sonicsphere.core.stage.StageTelemetryV029? = null
    // v0.30: spatial restoration + true music intelligence + dynamic direction + Spatial Score follower.
    private val spatialSystemV030 = com.sonicsphere.core.stage.SmartSpatialSystemV030(sampleRate)
    @Volatile var spatialTelemetryV030: com.sonicsphere.core.stage.StageTelemetryV030? = null
    private val spatialSystemV031 = com.sonicsphere.core.stage.SmartSpatialSystemV031(sampleRate)
    @Volatile var spatialTelemetryV031: com.sonicsphere.core.stage.StageTelemetryV031? = null
    private val spatialSystemV032 = com.sonicsphere.core.stage.SmartSpatialSystemV032(sampleRate)
    @Volatile var spatialTelemetryV032: com.sonicsphere.core.stage.StageTelemetryV032? = null
    private val spatialSystemV033 = com.sonicsphere.core.stage.SmartSpatialSystemV033(sampleRate)
    @Volatile var spatialTelemetryV033: com.sonicsphere.core.stage.StageTelemetryV033? = null
    private val spatialSystemV034 = com.sonicsphere.core.stage.SmartSpatialSystemV034(sampleRate)
    @Volatile var spatialTelemetryV034: com.sonicsphere.core.stage.StageTelemetryV034? = null
    /** v0.34: live lookahead cue from the engine ring buffer (external sources), pushed each control tick. */
    @Volatile var lookaheadStreamV034: com.sonicsphere.core.stage.LookaheadCueV034? = null
    private val spatialSystemV035 = com.sonicsphere.core.stage.SmartSpatialSystemV035(sampleRate)
    @Volatile var spatialTelemetryV035: com.sonicsphere.core.stage.StageTelemetryV035? = null
    @Volatile var lookaheadStreamV035: com.sonicsphere.core.stage.LookaheadCueV035? = null
    // v0.37: spatial restoration + bass/vocal correction + immediate SMART startup.
    private val spatialSystemV037 = com.sonicsphere.core.stage.SmartSpatialSystemV037(sampleRate)
    @Volatile var spatialTelemetryV037: com.sonicsphere.core.stage.StageTelemetryV035? = null
    @Volatile var lookaheadStreamV037: com.sonicsphere.core.stage.LookaheadCueV035? = null
    // v0.38: corrected stage + director (accents ponctuels, respiration, gate d'équilibre réel).
    private val spatialSystemV038 = com.sonicsphere.core.stage.SmartSpatialSystemV038(sampleRate)
    @Volatile var spatialTelemetryV038: com.sonicsphere.core.stage.StageTelemetryV035? = null
    @Volatile var lookaheadStreamV038: com.sonicsphere.core.stage.LookaheadCueV035? = null
    // v0.39: diagnostic/CPU/voice-bass/balance coordinated stage + director.
    private val spatialSystemV039 = com.sonicsphere.core.stage.SmartSpatialSystemV039(sampleRate)
    @Volatile var spatialTelemetryV039: com.sonicsphere.core.stage.StageTelemetryV035? = null
    @Volatile var lookaheadStreamV039: com.sonicsphere.core.stage.LookaheadCueV035? = null
    // v0.40: contextual spatial grammar + pan-aware stereo + transient-selective bass protection.
    private val spatialSystemV040 = com.sonicsphere.core.stage.SmartSpatialSystemV040(sampleRate)
    @Volatile var spatialTelemetryV040: com.sonicsphere.core.stage.StageTelemetryV035? = null
    @Volatile var lookaheadStreamV040: com.sonicsphere.core.stage.LookaheadCueV035? = null
    private var lastStagePlan: StagePlan? = null
    private var lastEmotion: MusicEmotionAnalysis? = null
    private var lastAtmospherePlan: AtmospherePlanSummary? = null
    private val switchTimes = ArrayDeque<Long>()
    // Guarded because the UI reads the history while the control thread writes it.
    private val historyLock = Any()
    private val _history = ArrayDeque<SmartEvent>()
    val history: List<SmartEvent> get() = synchronized(historyLock) { _history.toList() }

    /** Current Voice Anchor state (control thread). */
    val isVoiceAnchorActive: Boolean get() = voiceAnchorActive

    /** Snapshot of the multi-window temporal memory (control thread / tests). */
    val memorySnapshot: MemorySnapshot get() = memory.snapshot()

    /** Latest artistic intention (Level C) with its smoothed targets and layers. */
    val artistic: ArtisticIntent get() = artisticState.value

    /** v0.19: smoothed levels of the independent atmosphere bus (copy, control thread only). */
    fun atmosphereLevels(): FloatArray = immersiveSystem.levels()

    /** v0.20 diagnostics: last musical event detected by the analysis (label, may be empty). */
    val detectedAtmosphereEvent: String get() = immersiveSystem.detectedEventLabel

    /** v0.23: last Cinematic stage plan (detected event, scene, scheduled cues). Control thread only. */
    val stagePlan: StagePlan? get() = lastStagePlan

    /** v0.25: last music-spatial directive (DIRECTOR / CINEMATIC / DREAMSCAPE). Control thread only. */
    val spatialDirective: com.sonicsphere.core.stage.SpatialDirectiveV025 get() = spatialSystemV025.lastDirective

    /** v0.25: current music-spatial system (tests / diagnostics; read on the control thread). */
    val spatialSystem: com.sonicsphere.core.stage.SmartSpatialSystemV025 get() = spatialSystemV025

    /** v0.26: last music-spatial directive (DIRECTOR / CINEMATIC / DREAMSCAPE). Control thread only. */
    val spatialDirectiveV026: com.sonicsphere.core.stage.SpatialDirectiveV026 get() = spatialSystemV026.lastDirective

    /** v0.26: current music-spatial system (tests / diagnostics; read on the control thread). */
    val spatialSystem26: com.sonicsphere.core.stage.SmartSpatialSystemV026 get() = spatialSystemV026

    /** v0.27: last music-spatial directive (DIRECTOR / CINEMATIC / DREAMSCAPE). Control thread only. */
    val spatialDirectiveV027: com.sonicsphere.core.stage.SpatialDirectiveV027 get() = spatialSystemV027.lastDirective

    /** v0.27: current music-spatial system (tests / diagnostics; read on the control thread). */
    val spatialSystem27: com.sonicsphere.core.stage.SmartSpatialSystemV027 get() = spatialSystemV027

    /** v0.28: last music-spatial directive (DIRECTOR / CINEMATIC / DREAMSCAPE). Control thread only. */
    val spatialDirectiveV028: com.sonicsphere.core.stage.SpatialDirectiveV028 get() = spatialSystemV028.lastDirective

    /** v0.28: current music-spatial system (tests / diagnostics; read on the control thread). */
    val spatialSystem28: com.sonicsphere.core.stage.SmartSpatialSystemV028 get() = spatialSystemV028

    /** v0.29: last music-spatial directive (DIRECTOR / CINEMATIC / DREAMSCAPE). Control thread only. */
    val spatialDirectiveV029: com.sonicsphere.core.stage.SpatialDirectiveV029 get() = spatialSystemV029.lastDirective

    /** v0.29: current music-spatial system (tests / diagnostics; read on the control thread). */
    val spatialSystem29: com.sonicsphere.core.stage.SmartSpatialSystemV029 get() = spatialSystemV029

    /** v0.30: last music-spatial directive (DIRECTOR / CINEMATIC / DREAMSCAPE). Control thread only. */
    val spatialDirectiveV030: com.sonicsphere.core.stage.SpatialDirectiveV030 get() = spatialSystemV030.lastDirective

    /** v0.30: current music-spatial system (tests / diagnostics; read on the control thread). */
    val spatialSystem30: com.sonicsphere.core.stage.SmartSpatialSystemV030 get() = spatialSystemV030

    /** v0.30: load a pre-analysed Spatial Score (null clears it). Control thread only. */
    fun loadSpatialScoreV030(score: com.sonicsphere.core.stage.SpatialScoreV030?, expectedTrackKey: String? = null) {
        spatialSystemV030.loadScore(score, expectedTrackKey)
    }

    fun clearSpatialScoreV030() { spatialSystemV030.clearScore() }
    val spatialDirectiveV031: com.sonicsphere.core.stage.SpatialDirectiveV031 get() = spatialSystemV031.lastDirective
    val spatialSystem31: com.sonicsphere.core.stage.SmartSpatialSystemV031 get() = spatialSystemV031
    fun loadSpatialScoreV031(score: com.sonicsphere.core.stage.SpatialScoreV030?, expectedTrackKey: String? = null) {
        spatialSystemV031.loadScore(score, expectedTrackKey)
    }
    fun clearSpatialScoreV031() { spatialSystemV031.clearScore() }
    val spatialDirectiveV032: com.sonicsphere.core.stage.SpatialDirectiveV032 get() = spatialSystemV032.lastDirective
    val spatialSystem32: com.sonicsphere.core.stage.SmartSpatialSystemV032 get() = spatialSystemV032
    fun loadSpatialScoreV032(score: com.sonicsphere.core.stage.SpatialScoreV030?, expectedTrackKey: String? = null) {
        spatialSystemV032.loadScore(score, expectedTrackKey)
    }
    fun clearSpatialScoreV032() { spatialSystemV032.clearScore() }
    val spatialDirectiveV033: com.sonicsphere.core.stage.SpatialDirectiveV033 get() = spatialSystemV033.lastDirective
    val spatialSystem33: com.sonicsphere.core.stage.SmartSpatialSystemV033 get() = spatialSystemV033
    fun loadSpatialScoreV033(score: com.sonicsphere.core.stage.SpatialScoreV030?, expectedTrackKey: String? = null) {
        spatialSystemV033.loadScore(score, expectedTrackKey)
    }
    fun clearSpatialScoreV033() { spatialSystemV033.clearScore() }
    val spatialDirectiveV034: com.sonicsphere.core.stage.SpatialDirectiveV034 get() = spatialSystemV034.lastDirective
    val spatialSystem34: com.sonicsphere.core.stage.SmartSpatialSystemV034 get() = spatialSystemV034
    fun loadSpatialScoreV034(score: com.sonicsphere.core.stage.SpatialScoreV030?, expectedTrackKey: String? = null) {
        spatialSystemV034.loadScore(score, expectedTrackKey)
    }
    fun loadTimelineV034(timeline: com.sonicsphere.core.stage.PredictiveTimelineV034?, expectedTrackKey: String? = null) {
        spatialSystemV034.loadTimeline(timeline, expectedTrackKey)
    }
    fun clearSpatialScoreV034() { spatialSystemV034.clearScore() }
    val spatialDirectiveV035: com.sonicsphere.core.stage.SpatialDirectiveV035 get() = spatialSystemV035.lastDirective
    val spatialSystem35: com.sonicsphere.core.stage.SmartSpatialSystemV035 get() = spatialSystemV035
    fun loadSpatialScoreV035(score: com.sonicsphere.core.stage.SpatialScoreV030?, expectedTrackKey: String? = null) {
        spatialSystemV035.loadScore(score, expectedTrackKey)
        if (enableSpatialV037) spatialSystemV037.loadScore(score, expectedTrackKey)
        if (enableSpatialV038) spatialSystemV038.loadScore(score, expectedTrackKey)
        if (enableSpatialV039) spatialSystemV039.loadScore(score, expectedTrackKey)
        if (enableSpatialV040 || enableSpatialV041 || enableSpatialV042) spatialSystemV040.loadScore(score, expectedTrackKey)
    }
    fun loadTimelineV035(timeline: com.sonicsphere.core.stage.PredictiveTimelineV035?, expectedTrackKey: String? = null) {
        spatialSystemV035.loadTimeline(timeline, expectedTrackKey)
        if (enableSpatialV037) spatialSystemV037.loadTimeline(timeline, expectedTrackKey)
        if (enableSpatialV038) spatialSystemV038.loadTimeline(timeline, expectedTrackKey)
        if (enableSpatialV039) spatialSystemV039.loadTimeline(timeline, expectedTrackKey)
        if (enableSpatialV040 || enableSpatialV041 || enableSpatialV042) spatialSystemV040.loadTimeline(timeline, expectedTrackKey)
    }
    fun clearSpatialScoreV035() {
        spatialSystemV035.clearScore()
        if (enableSpatialV037) spatialSystemV037.clearScore()
        if (enableSpatialV038) spatialSystemV038.clearScore()
        if (enableSpatialV039) spatialSystemV039.clearScore()
        if (enableSpatialV040 || enableSpatialV041 || enableSpatialV042) spatialSystemV040.clearScore()
    }
    /** v0.35: drop anticipation state after seek / track change / flush (no stale cues).
     *  v0.38 FIX: the V0.37 system was never reset here (EngineHub only calls seekResetV035),
     *  so stale anticipation/score hints survived seeks and track changes. All active systems
     *  are now reset together. */
    fun seekResetV035() {
        spatialSystemV035.seekReset()
        if (enableSpatialV037) spatialSystemV037.seekReset()
        if (enableSpatialV038) spatialSystemV038.seekReset()
        if (enableSpatialV039) spatialSystemV039.seekReset()
        if (enableSpatialV040 || enableSpatialV041 || enableSpatialV042) spatialSystemV040.seekReset()
    }
    // v0.37 accessors (same director contract as V0.35, upgraded director).
    val spatialDirectiveV037: com.sonicsphere.core.stage.SpatialDirectiveV035 get() = spatialSystemV037.lastDirective
    val spatialSystem37: com.sonicsphere.core.stage.SmartSpatialSystemV037 get() = spatialSystemV037
    fun seekResetV037() { spatialSystemV037.seekReset() }
    // v0.38 accessors + explicit seek reset (also included in seekResetV035).
    val spatialDirectiveV038: com.sonicsphere.core.stage.SpatialDirectiveV035 get() = spatialSystemV038.lastDirective
    val spatialSystem38: com.sonicsphere.core.stage.SmartSpatialSystemV038 get() = spatialSystemV038
    fun seekResetV038() { spatialSystemV038.seekReset() }
    // v0.39 accessors + explicit seek reset (also included in seekResetV035).
    val spatialDirectiveV039: com.sonicsphere.core.stage.SpatialDirectiveV035 get() = spatialSystemV039.lastDirective
    val spatialSystem39: com.sonicsphere.core.stage.SmartSpatialSystemV039 get() = spatialSystemV039
    fun seekResetV039() { spatialSystemV039.seekReset() }
    // v0.40 accessors + explicit seek reset (also included in seekResetV035).
    val spatialDirectiveV040: com.sonicsphere.core.stage.SpatialDirectiveV035 get() = spatialSystemV040.lastDirective
    val spatialDirectiveV041: com.sonicsphere.core.stage.SpatialDirectiveV035 get() = spatialSystemV040.lastDirective
    val spatialDirectiveV042: com.sonicsphere.core.stage.SpatialDirectiveV035 get() = spatialSystemV040.lastDirective
    val spatialSystem41: com.sonicsphere.core.stage.SmartSpatialSystemV040 get() = spatialSystemV040
    fun seekResetV041() { spatialSystemV040.seekReset() }
    val spatialSystem40: com.sonicsphere.core.stage.SmartSpatialSystemV040 get() = spatialSystemV040
    fun seekResetV040() { spatialSystemV040.seekReset() }

    /** v0.23: last detector snapshot (short/base levels, step, flux ratio, latency). Control thread only. */
    val lastStageSnapshot: com.sonicsphere.core.stage.DetectorSnapshot?
        get() = if (legacyStageV023) stageSystem.lastSnapshot else stageSystemV024.lastSnapshot

    /** v0.24: last detected musical context (profile, voice, bass, density...). Control thread only. */
    val musicProfileContext: com.sonicsphere.core.stage.MusicalContextV024
        get() = if (legacyStageV023) com.sonicsphere.core.stage.MusicalContextV024() else stageSystemV024.lastContext

    /** v0.24: cumulative number of cue slots refused by the contextual rules (legacy mode: 0). */
    fun stageV024RefusedTotal(): Int = if (legacyStageV023) 0 else stageSystemV024.refusedTotal()

    /** v0.24: refusals per first-candidate sound id (legacy mode: empty). */
    fun stageV024RefusedBySound(): Map<String, Int> = if (legacyStageV023) emptyMap() else stageSystemV024.refusedBySound()

    /** v0.19: clears direction state (track change, pause/resume reset by the host). */
    fun resetAtmosphereDirection() {
        immersiveSystem.reset()
        lastAtmospherePlan = null
        spatialSystemV025.reset()
        spatialTelemetry = null
        spatialSystemV026.reset()
        spatialTelemetryV026 = null
        spatialSystemV027.reset()
        spatialTelemetryV027 = null
        spatialSystemV028.reset()
        spatialTelemetryV028 = null
        spatialSystemV029.reset()
        spatialTelemetryV029 = null
        spatialSystemV030.reset()
        spatialTelemetryV030 = null
        spatialSystemV031.reset()
        spatialTelemetryV031 = null
        spatialSystemV032.reset()
        spatialTelemetryV032 = null
        spatialSystemV033.reset()
        spatialTelemetryV033 = null
        spatialSystemV034.reset()
        spatialTelemetryV034 = null
        lookaheadStreamV034 = null
        spatialSystemV035.reset()
        spatialTelemetryV035 = null
        lookaheadStreamV035 = null
        spatialSystemV037.reset()
        spatialTelemetryV037 = null
        lookaheadStreamV037 = null
        spatialSystemV038.reset()
        spatialTelemetryV038 = null
        lookaheadStreamV038 = null
        spatialSystemV039.reset()
        spatialTelemetryV039 = null
        lookaheadStreamV039 = null
        spatialSystemV040.reset()
        spatialTelemetryV040 = null
        lookaheadStreamV040 = null
    }

    /** v0.17: whether the atmosphere bus is enabled by the user settings. */
    val atmosphereEnabled: Boolean get() = config.atmosphereEnabled

    /** Estimated structure segments since the last reset (bounded to 16). */
    val structureHistory: List<SectionSegment> get() = structure.history

    // v0.11: rolling mono buffer at the source sample rate, downsampled to 16 kHz for YAMNet.
    private val yamnetFrameSamples = 15600
    private val yamnetSourceSamples = (sampleRate * yamnetFrameSamples) / 16000
    private val audioRing = FloatArray(if (yamnetSourceSamples > 0) yamnetSourceSamples else 1)
    private var audioRingPos = 0
    private var audioRingFilled = 0
    // v0.16: 10 s mono ring at 48 kHz feeding the CLAP2-M audio tower (written on the audio thread).
    private val musicAiRing = FloatArray(if (sampleRate == 48000) MusicAiAnalyzer.WINDOW_SAMPLES else 0)
    private var musicAiRingPos = 0
    private var musicAiRingFilled = 0

    /** Audio thread: feed the signal that is actually being processed. */
    fun analyze(l: FloatArray, r: FloatArray, frames: Int) {
        for (n in 0 until frames) {
            val lv = if (n < l.size) l[n] else 0f
            val rv = if (n < r.size) r[n] else 0f
            val safeL = if (lv.isFinite()) lv else 0f
            val safeR = if (rv.isFinite()) rv else 0f
            val mono = 0.5f * (safeL + safeR)
            audioRing[audioRingPos] = mono
            audioRingPos++
            if (audioRingPos >= audioRing.size) audioRingPos = 0
            if (audioRingFilled < audioRing.size) audioRingFilled++
            if (musicAiRing.isNotEmpty()) {
                musicAiRing[musicAiRingPos] = mono
                musicAiRingPos++
                if (musicAiRingPos >= musicAiRing.size) musicAiRingPos = 0
                if (musicAiRingFilled < musicAiRing.size) musicAiRingFilled++
            }
        }
        analyzer.analyze(l, r, frames)
    }

    /** True once the 10 s ring at 48 kHz is full (control-thread read, monotone counter). */
    val musicAiWindowReady: Boolean get() = musicAiRing.isNotEmpty() && musicAiRingFilled >= musicAiRing.size

    /** Control thread: the last 10 s of mono audio at 48 kHz in chronological order (fresh copy). */
    fun audioSnapshot48k(): FloatArray {
        if (musicAiRing.isEmpty()) return FloatArray(0)
        val out = FloatArray(musicAiRing.size)
        val first = musicAiRing.size - musicAiRingPos
        System.arraycopy(musicAiRing, musicAiRingPos, out, 0, first)
        System.arraycopy(musicAiRing, 0, out, first, musicAiRingPos)
        return out
    }

    /** Control thread: latest ~0.975 s of audio downsampled to 16 kHz, or empty if not enough yet. */
    fun audioSnapshot16k(): FloatArray {
        if (audioRingFilled < audioRing.size || audioRing.size % yamnetFrameSamples != 0) return FloatArray(0)
        val factor = audioRing.size / yamnetFrameSamples
        val out = FloatArray(yamnetFrameSamples)
        val start = (audioRingPos - audioRing.size + audioRing.size) % audioRing.size
        for (i in 0 until yamnetFrameSamples) {
            var sum = 0f
            for (j in 0 until factor) {
                val idx = (start + i * factor + j) % audioRing.size
                sum += audioRing[idx]
            }
            out[i] = (sum / factor).coerceIn(-1f, 1f)
        }
        return out
    }

    fun updateConfig(cfg: SmartConfig) {
        config = cfg
        synchronized(historyLock) {
            while (_history.size > cfg.historyLimit) _history.removeFirst()
        }
    }

    /**
     * Audio thread (seek, track change, format change): clears only the analysis window.
     * The current decision and its history belong to the control thread and stay untouched,
     * so a seek never mutates the decision state from the audio thread.
     */
    fun resetAnalysis() = analyzer.reset()

    fun reset() {
        analyzer.reset()
        audioRingPos = 0
        audioRingFilled = 0
        java.util.Arrays.fill(audioRing, 0f)
        musicAiRingPos = 0
        musicAiRingFilled = 0
        java.util.Arrays.fill(musicAiRing, 0f)
        musicAi.reset()
        immersiveSystem.reset()
        stageSystem.reset()
        stageSystemV024.reset()
        spatialSystemV025.reset()
        spatialTelemetry = null
        spatialSystemV026.reset()
        spatialTelemetryV026 = null
        spatialSystemV027.reset()
        spatialTelemetryV027 = null
        spatialSystemV028.reset()
        spatialTelemetryV028 = null
        spatialSystemV029.reset()
        spatialTelemetryV029 = null
        spatialSystemV030.reset()
        spatialTelemetryV030 = null
        spatialSystemV031.reset()
        spatialTelemetryV031 = null
        spatialSystemV032.reset()
        spatialTelemetryV032 = null
        spatialSystemV033.reset()
        spatialTelemetryV033 = null
        spatialSystemV034.reset()
        spatialTelemetryV034 = null
        lookaheadStreamV034 = null
        spatialSystemV035.reset()
        spatialTelemetryV035 = null
        lookaheadStreamV035 = null
        lastStagePlan = null
        lastEmotion = null
        lastAtmospherePlan = null
        currentDecision = null
        candidateProfile = null
        candidateSinceMs = 0L
        lastSwitchMs = -1_000_000L
        voiceMean = 0f; voiceVariance = 0f; voiceConfidence = 0f; voiceAnchorActive = false
        lastRmsDb = -90f
        lastChangeReason = "Aucun changement accepté"
        previousProfile = null
        pendingCandidate = null
        envDepth = 0f; envWidth = 0f; envDiffusion = 0f; envAmbience = 0f
        memory.clear(); structure.reset()
        temporalFusion.reset()
        musicStructure.reset()
        artisticState.reset()
        aiHost.reset()
        switchTimes.clear()
        synchronized(historyLock) { _history.clear() }
    }

    /** Clears the local history only. */
    fun clearHistory() { synchronized(historyLock) { _history.clear() } }

    /** Current decision, or a neutral one before the first tick. */
    fun current(): SmartDecision = currentDecision ?: SmartDecision(
        profile = config.lockedProfile ?: ModeId.SPATIAL_3D,
        intensity = 0.5f,
        reason = "Analyse en cours…",
        confidence = 0f,
        content = ContentClass.UNKNOWN,
        freezeMotion = false,
        clippingWarning = false,
        weakSignal = false,
        timestampMs = 0L,
        metrics = analyzer.current(),
        artistic = artisticState.value,
    )

    /**
     * Control thread: evaluates the rules and advances the state machine.
     * Call every 300–600 ms. Returns the active decision.
     */
    fun tick(nowMs: Long, playbackPositionMs: Long = -1L, playing: Boolean = false): SmartDecision {
        scorePositionMs = playbackPositionMs
        scorePlaying = playing
        val m = analyzer.current()
        val baseCandidate = evaluate(m, nowMs)
        // Temporal memory: one entry per analyzer hop (duplicate timestamps are ignored).
        if (m.valid) memory.push(m)

        // Voice Anchor analysis: control thread only. Exponential mean/variance of the vocal-band
        // heuristic. It is a conservative heuristic, not source separation.
        val v = if (m.valid) DspMath.clamp(m.voiceScore, 0f, 1f) else 0f
        val alpha = 0.12f
        val delta = v - voiceMean
        voiceMean += alpha * delta
        voiceVariance = (1f - alpha) * (voiceVariance + alpha * delta * delta)
        val voiceStability = DspMath.clamp(1f - sqrt(voiceVariance) * 3.5f, 0f, 1f)
        voiceConfidence = if (m.valid) voiceConfidence * 0.8f + (v * voiceStability) * 0.2f else 0f
        voiceAnchorActive = m.valid && ((v >= 0.42f && voiceStability >= 0.5f) || (voiceAnchorActive && v >= 0.30f))
        val env = describeEnvironment(m)
        lastRmsDb = m.rmsDb

        val prev = currentDecision

        // Invalid analysis: no vocal claim, explanation stays honest, previous state is preserved.
        if (!m.valid) {
            candidateProfile = null
            pendingCandidate = null
            envDepth = 0f; envWidth = 0f; envDiffusion = 0f; envAmbience = 0f
            memory.clear(); structure.reset()
            // Level D safe fallback: keep the previous artistic intention and its layers.
            artisticState.hold("Analyse indisponible : intention artistique précédente conservée")
            lastEmotion = null
            lastAtmospherePlan = immersiveSystem.stop(nowMs, "Analyse indisponible", config.atmosphereStyle)
            lastStagePlan = stageSystem.stop(nowMs, config.atmosphereStyle)
            if (enableSpatialV025) {
                spatialSystemV025.stop(nowMs, config.atmosphereStyle, "Analyse indisponible : aucun traitement spatial (musique d'origine)")
            }
            if (enableSpatialV026) {
                spatialSystemV026.stop(nowMs, config.atmosphereStyle, "Analyse indisponible : aucun traitement spatial (musique d'origine)")
            }
            if (enableSpatialV027) {
                spatialSystemV027.stop(nowMs, config.atmosphereStyle, "Analyse indisponible : aucun traitement spatial (musique d'origine)")
            }
            if (enableSpatialV028) {
                spatialSystemV028.stop(nowMs, config.atmosphereStyle, "Analyse indisponible : aucun traitement spatial (musique d'origine)")
            }
            if (enableSpatialV029) {
                spatialSystemV029.stop(nowMs, config.atmosphereStyle, "Analyse indisponible : traitement neutre, la queue de réverbération décroît naturellement")
            }
            if (enableSpatialV030) {
                spatialSystemV030.stop(nowMs, config.atmosphereStyle, "Analyse indisponible : musique d'origine, aucun traitement")
            }
            if (enableSpatialV031) {
                spatialSystemV031.stop(nowMs, config.atmosphereStyle, "Analyse indisponible : musique d'origine, aucun traitement")
            }
            if (enableSpatialV032) {
                spatialSystemV032.stop(nowMs, config.atmosphereStyle, "Analyse indisponible : musique d'origine, aucun traitement")
            }
            if (enableSpatialV033) {
                spatialSystemV033.stop(nowMs, config.atmosphereStyle, "Analyse indisponible : musique d'origine, aucun traitement")
            }
            if (enableSpatialV034) {
                spatialSystemV034.stop(nowMs, config.atmosphereStyle, "Analyse indisponible : musique d'origine, aucun traitement")
            }
            if (enableSpatialV035 || enableSpatialV036) {
                spatialSystemV035.stop(nowMs, config.atmosphereStyle, "Analyse indisponible : musique d'origine, aucun traitement")
            }
            if (enableSpatialV037) {
                // v0.37: never pass through neutral while SMART is enabled and the analyser is
                // still warming up. The safe startup scene is applied on the very first tick
                // (and kept while analysis is momentarily unavailable); only an explicit
                // disable (atmosphereEnabled == false) stops the stage.
                val cur = spatialSystemV037.lastDirective
                if (config.atmosphereEnabled) {
                    if (!cur.active || cur.neutral) spatialSystemV037.startupDirective(config.atmosphereStyle, nowMs)
                } else {
                    spatialSystemV037.stop(nowMs, config.atmosphereStyle, "Analyse indisponible : musique d'origine, aucun traitement")
                }
            }
            if (enableSpatialV038) {
                // v0.38: same immediate active startup; only an explicit disable stops the stage.
                val cur = spatialSystemV038.lastDirective
                if (config.atmosphereEnabled) {
                    if (!cur.active || cur.neutral) spatialSystemV038.startupDirective(config.atmosphereStyle, nowMs)
                } else {
                    spatialSystemV038.stop(nowMs, config.atmosphereStyle, "Analyse indisponible : musique d'origine, aucun traitement")
                }
            }
            if (enableSpatialV039) {
                // v0.39: same immediate active startup; only an explicit disable stops the stage.
                val cur = spatialSystemV039.lastDirective
                if (config.atmosphereEnabled) {
                    if (!cur.active || cur.neutral) spatialSystemV039.startupDirective(config.atmosphereStyle, nowMs)
                } else {
                    spatialSystemV039.stop(nowMs, config.atmosphereStyle, "Analyse indisponible : musique d'origine, aucun traitement")
                }
            }
            if (enableSpatialV040 || enableSpatialV041 || enableSpatialV042) {
                // v0.40: same immediate active startup; only an explicit disable stops the stage.
                val cur = spatialSystemV040.lastDirective
                if (config.atmosphereEnabled) {
                    if (!cur.active || cur.neutral) spatialSystemV040.startupDirective(config.atmosphereStyle, nowMs)
                } else {
                    spatialSystemV040.stop(nowMs, config.atmosphereStyle, "Analyse indisponible : musique d'origine, aucun traitement")
                }
            }
            val base = prev?.copy(timestampMs = nowMs, metrics = m, reason = "Analyse en cours…") ?: baseCandidate.copy(
                reason = "Analyse en cours…", confidence = 0f, freezeMotion = false, timestampMs = nowMs, metrics = m,
            )
            val out = decorate(base, m, "Analyse insuffisante", if (prev == null) "Analyse en cours" else lastChangeReason)
            currentDecision = out
            return out
        }

        // v0.8 Music Director: temporal memory + structure estimate + personality-aware advice.
        val mem = memory.snapshot()
        val section = structure.update(m, mem, nowMs)
        val advice = SmartDirector.advise(
            base = baseCandidate, m = m, mem = mem, section = section, sectionConfidence = structure.confidence,
            personality = config.personality, config = config, previous = prev, voiceAnchor = voiceAnchorActive,
        )
        updateEnvironmentTargets(m, advice)
        // ---- v0.9 Levels B/C/D: probabilistic understanding -> artistic intention -> smoothing.
        // Pure computation; any failure falls back to the previous intention (never crashes the tick
        // and never touches the audio thread).
        // v0.10: optional ML model runs asynchronously on a worker; this call never blocks and only
        // reads a fresh cached result. Without a model (the shipped state) nothing changes.
        aiHost.submit(m, mem, section, nowMs, config.aiEnabled, config.aiEconomyMode, audioSnapshot16k())
        val ai = if (config.aiEnabled) aiHost.fresh(nowMs) else null
        // v0.16: real local music-emotion model (CLAP2-M int8 + emotion42). Submission is
        // non-blocking; the ONNX inference runs on a low-priority daemon worker. Skipped while the
        // 10 s window is filling and on silence/clipping (no inference, no guess).
        val musicAiWindow = musicAiWindowReady
        val musicAiSignalOk = musicAiWindow && m.silenceMs < 1500L && m.rmsDb >= -55f && !(m.clipping || m.peak >= 0.999f)
        val musicAiQuality = DspMath.clamp((m.rmsDb + 50f) / 26f, 0f, 1f) * (if (m.clipping || m.peak >= 0.999f) 0.3f else 1f)
        musicAi.submit(
            nowMs = nowMs, enabled = config.aiEnabled, economy = config.aiEconomyMode,
            signalOk = musicAiSignalOk, quality = musicAiQuality,
            skipReason = if (!musicAiWindow) "fenêtre de 10 s en cours (${musicAiRingFilled / 4800} %)" else "silence ou saturation",
        ) { audioSnapshot48k() }
        val emotion = if (config.aiEnabled && musicAiSignalOk) musicAi.fresh(nowMs) else null
        lastEmotion = emotion
        // v0.12: temporal fusion stabilises the (acoustic or ML) hypotheses over multiple scales.
        val temporal = temporalFusion.update(
            TemporalSnapshot(
                timestampMs = nowMs,
                hypotheses = ai?.hypotheses ?: emptyList(),
                energy = DspMath.clamp((m.rmsDb + 42f) / 32f, 0f, 1f),
                confidence = 0.6f,
            )
        )
        // v0.12: deterministic music-structure analysis (complements YAMNet, not ML).
        val structSnap = musicStructure.update(m, mem, section, nowMs)
        @Suppress("UNUSED_VARIABLE") val _structSnap = structSnap
        val understanding = try {
            MusicalUnderstandingEngine.estimate(
                m, mem, section,
                aiHypotheses = temporal.hypotheses,
                aiLabel = ai?.modelLabel,
                emotionHypotheses = EmotionAtmosphereBridge.hypotheses(emotion),
                emotionLabel = if (emotion != null) "CLAP2-M + emotion42" else null,
            )
        } catch (t: Throwable) {
            MusicalUnderstanding.INVALID
        }
        if (understanding.valid || (m.silenceMs >= 1500L || m.rmsDb < -55f)) {
            val rawArt = try {
                ArtisticDirector.compose(m, mem, section, understanding, config.personality, voiceAnchorActive, advice.intervene, emotion)
            } catch (t: Throwable) {
                null
            }
            if (rawArt != null) {
                try {
                    artisticState.step(rawArt, nowMs, config.personality, m.lowRatio)
                } catch (t: Throwable) {
                    artisticState.hold("Erreur de lissage artistique : intention précédente conservée")
                }
            } else {
                artisticState.hold("Erreur du directeur artistique : intention précédente conservée")
            }
        } else {
            artisticState.hold("Compréhension musicale indisponible : intention précédente conservée")
        }
        // v0.19 SMART Immersive 2.0: Level 1 local analysis (always available offline) + optional
        // Level 2 model (CLAP2-M + emotion42) → Level 3 direction. Without a fresh model result
        // the local analysis drives the direction (never silent because of a missing prediction)
        // once the user enabled SMART Immersive. While disabled, only the model preview is kept
        // (legacy preview contract: no target without model).
        val plan = immersiveSystem.update(
            m = m, mem = mem, section = section, sectionConfidence = structure.confidence,
            emotion = emotion, voiceAnchor = voiceAnchorActive, style = config.atmosphereStyle,
            allowLocalFallback = config.atmosphereEnabled, nowMs = nowMs,
        )
        val atmoApplied = config.atmosphereEnabled && plan.targets.isNotEmpty() && !plan.noOp && plan.phase != "arret"
        lastAtmospherePlan = if (plan.appliedToAudio == atmoApplied) plan else plan.copy(appliedToAudio = atmoApplied)
        // v0.23/v0.24: music events -> staged cues (CINEMATIC / DREAMSCAPE). DIRECTOR keeps the v0.22 path.
        lastStagePlan = if (legacyStageV023) {
            stageSystem.update(
                m = m, section = section.name, sectionConfidence = structure.confidence,
                character = plan.character, characterConfidence = plan.characterConfidence,
                analysisConfidence = plan.analysisConfidence, voiceAnchor = voiceAnchorActive,
                style = config.atmosphereStyle, enabled = config.atmosphereEnabled, nowMs = nowMs,
            )
        } else {
            stageSystemV024.update(
                m = m, section = section.name, sectionConfidence = structure.confidence,
                character = plan.character, characterConfidence = plan.characterConfidence,
                analysisConfidence = plan.analysisConfidence, voiceAnchor = voiceAnchorActive,
                style = config.atmosphereStyle, enabled = config.atmosphereEnabled, nowMs = nowMs,
            )
        }
        // v0.25: music-spatial direction for the three identities. No cue, no sound: the music
        // itself is processed by the stage with the returned directive (or kept neutral).
        if (enableSpatialV025) {
            spatialSystemV025.update(
                m = m, voiceAnchor = voiceAnchorActive, section = section.name, sectionConfidence = structure.confidence,
                style = config.atmosphereStyle, enabled = config.atmosphereEnabled,
                telemetry = spatialTelemetry, nowMs = nowMs,
            )
        }
        // v0.26: true 3D spatial direction. No cue, no sound: the music itself is processed by
        // MusicSpatialStageV026 with the returned directive (or kept neutral).
        if (enableSpatialV026) {
            spatialSystemV026.update(
                m = m, voiceAnchor = voiceAnchorActive, section = section.name, sectionConfidence = structure.confidence,
                style = config.atmosphereStyle, enabled = config.atmosphereEnabled,
                telemetry = spatialTelemetryV026, nowMs = nowMs,
            )
        }
        // v0.27: unified spatial direction (existing engines on the whole bass-free music).
        if (enableSpatialV027) {
            spatialSystemV027.update(
                m = m, voiceAnchor = voiceAnchorActive, section = section.name, sectionConfidence = structure.confidence,
                style = config.atmosphereStyle, enabled = config.atmosphereEnabled,
                telemetry = spatialTelemetryV027, nowMs = nowMs,
            )
        }
        // v0.28: audible spatialization breakthrough (strong HRTF orbit, side-boost width stage, distinct identities).
        if (enableSpatialV028) {
            spatialSystemV028.update(
                m = m, voiceAnchor = voiceAnchorActive, section = section.name, sectionConfidence = structure.confidence,
                style = config.atmosphereStyle, enabled = config.atmosphereEnabled,
                telemetry = spatialTelemetryV028, nowMs = nowMs,
            )
        }
        // v0.29: audio stability, musical intelligence and gesture direction.
        if (enableSpatialV029) {
            spatialSystemV029.update(
                m = m, voiceAnchor = voiceAnchorActive, section = section.name, sectionConfidence = structure.confidence,
                style = config.atmosphereStyle, enabled = config.atmosphereEnabled,
                telemetry = spatialTelemetryV029, nowMs = nowMs,
            )
        }
        // v0.30: spatial restoration, true music intelligence, dynamic direction and score follower.
        if (enableSpatialV030) {
            spatialSystemV030.update(
                m = m, voiceAnchor = voiceAnchorActive, section = section.name, sectionConfidence = structure.confidence,
                style = config.atmosphereStyle, enabled = config.atmosphereEnabled,
                telemetry = spatialTelemetryV030, nowMs = nowMs,
                playbackPositionMs = scorePositionMs, playing = scorePlaying,
            )
        }
        // v0.31: immersion intensive, voice-first protection, saturation guard, score follower.
        if (enableSpatialV031) {
            spatialSystemV031.update(
                m = m, voiceAnchor = voiceAnchorActive, section = section.name, sectionConfidence = structure.confidence,
                style = config.atmosphereStyle, enabled = config.atmosphereEnabled,
                telemetry = spatialTelemetryV031, nowMs = nowMs,
                playbackPositionMs = scorePositionMs, playing = scorePlaying,
            )
        }
        // v0.32: voice-first recovery, DSP stability, intelligent spatial protection, score follower.
        if (enableSpatialV032) {
            spatialSystemV032.update(
                m = m, voiceAnchor = voiceAnchorActive, section = section.name, sectionConfidence = structure.confidence,
                style = config.atmosphereStyle, enabled = config.atmosphereEnabled,
                telemetry = spatialTelemetryV032, nowMs = nowMs,
                playbackPositionMs = scorePositionMs, playing = scorePlaying,
            )
        }
        // v0.33: adaptive stereo balance, spatial immersion amplifier, look-ahead peak protection.
        if (enableSpatialV033) {
            spatialSystemV033.update(
                m = m, voiceAnchor = voiceAnchorActive, section = section.name, sectionConfidence = structure.confidence,
                style = config.atmosphereStyle, enabled = config.atmosphereEnabled,
                telemetry = spatialTelemetryV033, nowMs = nowMs,
                playbackPositionMs = scorePositionMs, playing = scorePlaying,
            )
        }
        // v0.34: predictive spatial engine (timeline / stream lookahead cue merged in the system).
        if (enableSpatialV034) {
            spatialSystemV034.update(
                m = m, voiceAnchor = voiceAnchorActive, section = section.name, sectionConfidence = structure.confidence,
                style = config.atmosphereStyle, enabled = config.atmosphereEnabled,
                telemetry = spatialTelemetryV034, nowMs = nowMs,
                playbackPositionMs = scorePositionMs, playing = scorePlaying,
                lookaheadStream = lookaheadStreamV034,
            )
        }
        // v0.35: corrective spatial engine + multiformat pre-analysis timeline / stream lookahead.
        if (enableSpatialV035 || enableSpatialV036) {
            spatialSystemV035.update(
                m = m, voiceAnchor = voiceAnchorActive, section = section.name, sectionConfidence = structure.confidence,
                style = config.atmosphereStyle, enabled = config.atmosphereEnabled,
                telemetry = spatialTelemetryV035, nowMs = nowMs,
                playbackPositionMs = scorePositionMs, playing = scorePlaying,
                lookaheadStream = lookaheadStreamV035,
            )
        }
        // v0.37: spatial restoration + bass/vocal correction + immediate SMART startup.
        if (enableSpatialV037) {
            spatialSystemV037.update(
                m = m, voiceAnchor = voiceAnchorActive, section = section.name, sectionConfidence = structure.confidence,
                style = config.atmosphereStyle, enabled = config.atmosphereEnabled,
                telemetry = spatialTelemetryV037, nowMs = nowMs,
                playbackPositionMs = scorePositionMs, playing = scorePlaying,
                lookaheadStream = lookaheadStreamV037 ?: lookaheadStreamV035,
            )
        }
        // v0.38: audit fixes + musical accents/breathing.
        if (enableSpatialV038) {
            spatialSystemV038.update(
                m = m, voiceAnchor = voiceAnchorActive, section = section.name, sectionConfidence = structure.confidence,
                style = config.atmosphereStyle, enabled = config.atmosphereEnabled,
                telemetry = spatialTelemetryV038, nowMs = nowMs,
                playbackPositionMs = scorePositionMs, playing = scorePlaying,
                lookaheadStream = lookaheadStreamV038 ?: lookaheadStreamV035,
            )
        }
        // v0.40: contextual spatial grammar + pan-aware stereo + onset-selective bass limiter.
        if (enableSpatialV040 || enableSpatialV041 || enableSpatialV042) {
            spatialSystemV040.update(
                m = m, voiceAnchor = voiceAnchorActive, section = section.name, sectionConfidence = structure.confidence,
                style = config.atmosphereStyle, enabled = config.atmosphereEnabled,
                telemetry = spatialTelemetryV040, nowMs = nowMs,
                playbackPositionMs = scorePositionMs, playing = scorePlaying,
                lookaheadStream = lookaheadStreamV040 ?: lookaheadStreamV035,
            )
        }
        // v0.39: coordinated stage + director.
        if (enableSpatialV039) {
            spatialSystemV039.update(
                m = m, voiceAnchor = voiceAnchorActive, section = section.name, sectionConfidence = structure.confidence,
                style = config.atmosphereStyle, enabled = config.atmosphereEnabled,
                telemetry = spatialTelemetryV039, nowMs = nowMs,
                playbackPositionMs = scorePositionMs, playing = scorePlaying,
                lookaheadStream = lookaheadStreamV039 ?: lookaheadStreamV035,
            )
        }
        val candidate = baseCandidate.copy(
            profile = advice.profile,
            intensity = advice.intensity,
            reason = baseCandidate.reason + advice.reasonSuffix,
        )

        // First decision ever: commit so previousProfile/lastChangeReason are initialised once.
        if (prev == null) {
            return commit(decorate(candidate, m, env, "Première décision", advice), nowMs, "Première décision", advice)
        }

        // Locked: keep the chosen profile, keep explaining the signal with reduced intensity on clipping.
        if (config.locked) {
            val manual = config.lockedProfile
            val lockedProfile = manual ?: prev.profile
            val profileChanged = lockedProfile != prev.profile
            if (profileChanged) {
                previousProfile = prev.profile
                lastChangeReason = if (manual != null) "Profil verrouillé manuellement : ${manual.name}" else "Profil verrouillé"
                lastSwitchMs = nowMs
            }
            val base = prev.copy(
                profile = lockedProfile,
                reason = if (manual != null) "Profil verrouillé manuellement : ${manual.name}" else "Profil verrouillé : ${prev.reason}",
                content = candidate.content,
                clippingWarning = candidate.clippingWarning,
                weakSignal = candidate.weakSignal,
                freezeMotion = candidate.freezeMotion,
                intensity = if (candidate.clippingWarning) minOf(prev.intensity, 0.45f) else prev.intensity,
                confidence = candidate.confidence,
                timestampMs = nowMs,
                metrics = m,
            )
            val decided = decorate(base, m, env, lastChangeReason, advice)
            currentDecision = decided
            if (profileChanged) addEvent("Verrouillage", decided, nowMs)
            return decided
        }

        // Same profile as the current one: update explanation and smooth intensity in place
        // (no history noise, no abrupt parameter jumps; ~0.08 per 20 Hz tick max).
        if (candidate.profile == prev.profile) {
            candidateProfile = null
            pendingCandidate = null
            val targetIntensity = if (config.adaptiveIntensity) candidate.intensity else prev.intensity
            val delta = targetIntensity - prev.intensity
            val nextIntensity = when {
                abs(delta) < 0.015f -> prev.intensity
                delta > 0f -> prev.intensity + minOf(delta, 0.08f)
                else -> prev.intensity + maxOf(delta, -0.08f)
            }.coerceIn(0.2f, 1f)
            val updatedBase = prev.copy(
                intensity = nextIntensity,
                reason = candidate.reason,
                confidence = if (abs(nextIntensity - targetIntensity) < 0.08f) candidate.confidence else prev.confidence,
                content = candidate.content,
                freezeMotion = candidate.freezeMotion,
                clippingWarning = candidate.clippingWarning,
                weakSignal = candidate.weakSignal,
                timestampMs = nowMs,
                metrics = m,
            )
            val updated = decorate(updatedBase, m, env, lastChangeReason, advice)
            currentDecision = updated
            if (updated.content != prev.content || updated.clippingWarning != prev.clippingWarning) {
                addEvent("Maintien", updated, nowMs)
            }
            return updated
        }

        // Silence / pause: never switch profile just because the signal stopped. Keep the current
        // processing, freeze motion, lower the intensity gently and explain why.
        if (candidate.content == ContentClass.SILENCE) {
            candidateProfile = null
            pendingCandidate = null
            val calm = prev.copy(
                intensity = (prev.intensity - 0.06f).coerceAtLeast(0.35f),
                reason = "Silence ou pause détecté : profil maintenu, mouvement gelé, intensité réduite",
                confidence = candidate.confidence,
                content = candidate.content,
                freezeMotion = true,
                clippingWarning = candidate.clippingWarning,
                weakSignal = candidate.weakSignal,
                timestampMs = nowMs,
                metrics = m,
            )
            val held = decorate(calm, m, env, lastChangeReason, advice)
            currentDecision = held
            if (prev.content != held.content) addEvent("Maintien (silence)", held, nowMs)
            return held
        }

        // Hysteresis: a new candidate must stay stable before any change is accepted.
        if (candidateProfile != candidate.profile) {
            candidateProfile = candidate.profile
            pendingCandidate = candidate.profile
            candidateSinceMs = nowMs
            val pending = prev.copy(
                timestampMs = nowMs,
                metrics = m,
                reason = "${prev.reason} · évolution possible vers ${candidate.profile.name}…",
            )
            return decorate(pending, m, env, lastChangeReason, advice).also { currentDecision = it }
        }

        // Anti-oscillation: count switches in the last 20 s.
        val recent = switchTimes.count { nowMs - it < 20_000L }
        val extraHold = if (recent >= 3) config.holdMs else 0L
        val extraConfidence = if (recent >= 3) 0.08f * (recent - 2) else 0f
        val stableFor = nowMs - candidateSinceMs
        val dwellOk = nowMs - lastSwitchMs >= config.minDwellMs
        val holdOk = stableFor >= config.holdMs + extraHold
        val confident = candidate.confidence >= config.minConfidence + extraConfidence
        val urgent = candidate.clippingWarning || prev.content == ContentClass.SILENCE || candidate.content == ContentClass.SILENCE
        val motionProfile = candidate.profile == ModeId.MOTION_4D || candidate.profile == ModeId.ORBIT_8D || candidate.profile == ModeId.MULTILAYER_16D
        val motionBlocked = voiceAnchorActive && motionProfile && !urgent

        if (!motionBlocked && (holdOk && dwellOk || (urgent && stableFor >= 250L)) && confident) {
            val cause = when {
                candidate.clippingWarning -> "crêtes élevées (protection)"
                candidate.content == ContentClass.SPEECH -> "phrase vocale stable (Voice Anchor)"
                candidate.content == ContentClass.SILENCE -> "silence / pause"
                candidate.content == ContentClass.ENERGETIC -> "montée d'énergie détectée"
                candidate.content == ContentClass.CALM_MUSIC -> "passage calme détecté"
                else -> "évolution du contenu (${env})"
            }
            return commit(candidate.copy(lastChangeReason = cause), nowMs, "Changement de profil : $cause", advice)
        }

        // Deferred or still waiting: keep the profile, expose live intensity and honest reasons.
        val keepBase = prev.copy(
            intensity = if (config.adaptiveIntensity) lerp(prev.intensity, candidate.intensity, 0.25f) else prev.intensity,
            timestampMs = nowMs,
            metrics = m,
            clippingWarning = candidate.clippingWarning,
            weakSignal = candidate.weakSignal,
            freezeMotion = prev.freezeMotion || candidate.freezeMotion && candidate.content == ContentClass.SILENCE,
        )
        val keep = decorate(
            keepBase, m,
            environment = if (motionBlocked) "Voice Anchor : mouvement spatial suspendu" else env,
            reasonOverride = if (motionBlocked) "Voice Anchor : changement vers un profil en mouvement différé" else lastChangeReason,
            advice = advice,
        )
        currentDecision = keep
        return keep
    }

    /**
     * Single source of truth for every SmartDecision returned by [tick]: copies the current
     * Voice Anchor / Dynamic Environment / history fields and never keeps stale values.
     */
    private fun decorate(
        d: SmartDecision,
        m: AnalysisMetrics,
        environment: String,
        reasonOverride: String? = null,
        advice: DirectorAdvice? = null,
    ): SmartDecision = d.copy(
        voiceAnchor = voiceAnchorActive,
        voiceConfidence = if (m.valid) voiceConfidence else 0f,
        dynamicEnvironment = environment,
        previousProfile = previousProfile,
        lastChangeReason = reasonOverride ?: lastChangeReason,
        freezeMotion = d.freezeMotion || voiceAnchorActive,
        timestampMs = if (d.timestampMs != 0L) d.timestampMs else m.updatedAtMs,
        metrics = m,
        environmentDepth = envDepth,
        environmentWidth = envWidth,
        environmentDiffusion = envDiffusion,
        environmentAmbience = envAmbience,
        pendingProfile = pendingCandidate,
        stableForMs = if (pendingCandidate != null && d.timestampMs > 0L) (d.timestampMs - candidateSinceMs).coerceAtLeast(0L) else 0L,
        recentSwitches = switchTimes.count { d.timestampMs > 0L && d.timestampMs - it < 60_000L },
        personality = advice?.personality ?: config.personality,
        section = advice?.section ?: SectionType.UNKNOWN,
        sectionConfidence = advice?.sectionConfidence ?: 0f,
        dominantElement = advice?.dominant ?: DominantElement.UNKNOWN,
        intervene = advice?.intervene ?: true,
        transitionMs = advice?.transitionMs ?: 1000,
        energyTrendDb = advice?.energyTrendDb ?: 0f,
        tension = advice?.tension ?: 0f,
        novelty = advice?.novelty ?: 0f,
        artistic = artisticState.value,
        emotion = lastEmotion,
        atmospherePlan = lastAtmospherePlan,
    )

    private fun commit(candidate: SmartDecision, nowMs: Long, label: String, advice: DirectorAdvice? = null): SmartDecision {
        pendingCandidate = null
        val prev = currentDecision
        val changed = prev == null || prev.profile != candidate.profile
        if (changed) {
            previousProfile = prev?.profile
            lastChangeReason = candidate.lastChangeReason.ifBlank { label }
            lastSwitchMs = nowMs
            switchTimes.addLast(nowMs)
            while (switchTimes.isNotEmpty() && nowMs - switchTimes.first() > 60_000L) switchTimes.removeFirst()
        }
        val decided = decorate(
            candidate.copy(timestampMs = nowMs),
            candidate.metrics,
            candidate.dynamicEnvironment,
            if (changed) lastChangeReason else lastChangeReason,
            advice = advice,
        )
        currentDecision = decided
        candidateProfile = null
        if (changed || prev?.content != candidate.content || prev?.clippingWarning != candidate.clippingWarning) {
            addEvent(label, decided, nowMs)
        }
        return decided
    }

    private fun addEvent(label: String, d: SmartDecision, nowMs: Long) {
        synchronized(historyLock) {
            _history.addLast(SmartEvent(nowMs, d.profile, d.content, "$label : ${d.reason}", d.confidence))
            while (_history.size > config.historyLimit) _history.removeFirst()
        }
    }

    /**
     * Dynamic Environment targets: slow-moving depth/width/diffusion/ambience set-points computed
     * by [SmartDirector] from real measurements, temporal memory and section. They are smoothed
     * here and later rendered as subtle SPATIAL_3D (and, for SMART Immersive, short REVERB) layers
     * by AutomationStack.smartPlan. Under Voice Anchor, width is strongly reduced.
     */
    private fun updateEnvironmentTargets(m: AnalysisMetrics, advice: DirectorAdvice) {
        if (m.silenceMs >= 1500L || m.rmsDb < -55f) {
            envDepth *= 0.90f; envWidth *= 0.90f; envDiffusion *= 0.85f; envAmbience *= 0.80f
            return
        }
        val rate = if (advice.personality == SmartPersonality.IMMERSIVE) 0.18f else 0.14f
        envDepth = (envDepth + (advice.depthTarget - envDepth) * rate).coerceIn(0f, 1f)
        envWidth = (envWidth + (advice.widthTarget - envWidth) * rate).coerceIn(0f, 1f)
        envDiffusion = (envDiffusion + (advice.diffusionTarget - envDiffusion) * rate).coerceIn(0f, 1f)
        envAmbience = (envAmbience + (advice.ambienceTarget - envAmbience) * rate).coerceIn(0f, 1f)
    }

    /** Dynamic Environment label: describes energy and dynamics without changing audio directly. */
    private fun describeEnvironment(m: AnalysisMetrics): String {
        if (!m.valid) return "Analyse insuffisante"
        if (m.silenceMs >= 1500L || m.rmsDb < -55f) return "Silence"
        val energy = when {
            m.rmsDb < -30f -> "Calme"
            m.rmsDb < -18f -> "Modérée"
            else -> "Élevée"
        }
        val dyn = when {
            abs(m.rmsDb - lastRmsDb) > 6f -> "transition"
            m.dynamicSpreadDb > 9f -> "dynamique"
            m.dynamicSpreadDb < 3f -> "régulière"
            else -> "équilibrée"
        }
        return "Énergie $energy · dynamique $dyn"
    }

    // -----------------------------------------------------------------------
    // Rules
    // -----------------------------------------------------------------------

    private fun allowed(id: ModeId): Boolean = id in config.enabledProfiles

    private fun pick(vararg prefs: ModeId): ModeId? = prefs.firstOrNull { allowed(it) }

    /**
     * Weighted rules producing a candidate decision. Deterministic; exposed for
     * tests. [m] is never modified.
     */
    fun evaluate(m: AnalysisMetrics, nowMs: Long): SmartDecision {
        val sens = DspMath.clamp(config.sensitivity, 0f, 1f)
        // Sensitivity shifts thresholds: high sensitivity = easier detection.
        val shift = (sens - 0.5f) * 8f // dB, positive = more sensitive

        fun decision(profile: ModeId, intensity: Float, reason: String, confidence: Float, content: ContentClass, freeze: Boolean = false, clip: Boolean = false, weak: Boolean = false): SmartDecision =
            SmartDecision(
                profile = profile,
                intensity = DspMath.clamp(intensity, 0.2f, 1f),
                reason = reason,
                confidence = DspMath.clamp(confidence, 0f, 1f),
                content = content,
                freezeMotion = freeze,
                clippingWarning = clip,
                weakSignal = weak,
                timestampMs = nowMs,
                metrics = m,
            )

        val defaultProfile = pick(ModeId.SPATIAL_3D, ModeId.CONCERT, ModeId.NIGHT) ?: ModeId.SPATIAL_3D

        if (!m.valid) return decision(defaultProfile, 0.5f, "Analyse en cours…", 0f, ContentClass.UNKNOWN)

        // 1. Silence / pause.
        if (m.silenceMs >= 1500L || m.rmsDb < -55f + shift * 0.5f) {
            val conf = DspMath.clamp((m.silenceMs / 3000f).coerceAtLeast(0.3f) + 0.2f, 0.3f, 0.95f)
            return decision(defaultProfile, 0.35f, "Silence ou pause détecté : mouvement gelé, profil maintenu, intensité réduite", conf, ContentClass.SILENCE, freeze = true)
        }

        // 2. Clipping: never aggravate, reduce intensity.
        val clipRisk = m.clipping || m.peak >= 0.999f
        if (clipRisk) {
            val p = pick(ModeId.NIGHT, ModeId.LIMITER, ModeId.SPATIAL_3D) ?: defaultProfile
            return decision(p, 0.4f, "Signal saturé détecté (crêtes ≥ 99 %) : traitements aggravants évités, intensité réduite", 0.9f, ContentClass.UNKNOWN, clip = true, weak = m.weakSignal)
        }

        // 3. Speech / voice.
        val voiceThreshold = 0.55f - (sens - 0.5f) * 0.16f
        val speechLike = m.voiceScore >= voiceThreshold && (m.tempoConfidence < 0.55f || m.lowRatio < 0.22f) && m.dynamicSpreadDb > 3f
        if (speechLike) {
            val steady = m.dynamicSpreadDb < 7f && m.crestDb < 14f
            val p = if (steady) pick(ModeId.DIALOGUE, ModeId.VOCAL, ModeId.FOCUS) else pick(ModeId.VOCAL, ModeId.DIALOGUE, ModeId.FOCUS)
            if (p != null) {
                val conf = DspMath.clamp(0.45f + (m.voiceScore - voiceThreshold) * 1.3f, 0.35f, 0.95f)
                val reason = if (steady) "Voix dominante estimée (énergie 300–3 400 Hz, modulation syllabique) : priorité dialogue"
                else "Voix dominante estimée (énergie 300–3 400 Hz, modulation ${"%.1f".format(m.syllableRateHz)} Hz) : clarté vocale"
                return decision(p, if (steady) 0.75f else 0.7f, reason, conf, ContentClass.SPEECH)
            }
        }

        // 4. Weak signal.
        if (m.rmsDb < -40f + shift * 0.5f && m.rmsDb >= -55f) {
            val p = pick(ModeId.LOUDNESS, ModeId.NIGHT, defaultProfile) ?: defaultProfile
            val conf = DspMath.clamp(0.5f + (-40f - m.rmsDb) / 30f, 0.4f, 0.85f)
            return decision(p, 0.6f, "Signal faible (${"%.0f".format(m.rmsDb)} dBFS) : Loudness Balance borné, sans hausse excessive", conf, ContentClass.CALM_MUSIC, weak = true)
        }

        // 5. Rhythmic detection.
        val tempoOk = m.tempoConfidence >= 0.5f - (sens - 0.5f) * 0.2f && m.tempoBpm >= 60f
        val energetic = m.rmsDb > -14f + shift * 0.4f && (m.crestDb < 10.5f || (tempoOk && m.lowRatio > 0.2f))
        if (energetic) {
            val p = pick(ModeId.ORBIT_8D, ModeId.MOTION_4D, ModeId.CONCERT, defaultProfile) ?: defaultProfile
            val conf = DspMath.clamp(0.5f + (-14f - m.rmsDb) / 12f + (if (tempoOk) 0.15f else 0f), 0.4f, 0.92f)
            val bpm = if (tempoOk) " (≈ ${"%.0f".format(m.tempoBpm)} BPM)" else ""
            return decision(p, 0.85f, "Passage énergique détecté$bpm : dynamique spatiale augmentée", conf, ContentClass.ENERGETIC)
        }
        if (tempoOk && m.lowRatio > 0.16f) {
            val p = pick(ModeId.MOTION_4D, ModeId.ORBIT_8D, ModeId.CONCERT, defaultProfile) ?: defaultProfile
            val conf = DspMath.clamp(0.35f + m.tempoConfidence * 0.6f, 0.35f, 0.9f)
            return decision(p, 0.75f, "Pulsation rythmique estimée à ≈ ${"%.0f".format(m.tempoBpm)} BPM (confiance ${(m.tempoConfidence * 100).toInt()} %) : mouvement 4D", conf, ContentClass.RHYTHMIC)
        }

        // 6. Orchestral / cinematic: wide spectrum, high dynamics, non-rhythmic.
        val wideSpectrum = m.lowRatio > 0.12f && m.midRatio > 0.3f && m.highRatio > 0.06f
        if (wideSpectrum && m.dynamicSpreadDb > 8f && m.crestDb > 12f && !tempoOk) {
            val p = pick(ModeId.IMMERSIVE_360, ModeId.CONCERT, defaultProfile) ?: defaultProfile
            val conf = DspMath.clamp(0.4f + (m.dynamicSpreadDb - 8f) / 20f, 0.35f, 0.85f)
            return decision(p, 0.72f, "Contenu large et dynamique, peu rythmique : largeur et profondeur immersives, détails préservés", conf, ContentClass.ORCHESTRAL)
        }

        // 7. Calm music / default.
        val p = pick(ModeId.SPATIAL_3D, ModeId.AMBIENT, ModeId.CONCERT, defaultProfile) ?: defaultProfile
        val calmConf = DspMath.clamp(0.5f + (m.dynamicSpreadDb.coerceAtMost(8f) / 16f) + (1f - m.fluxAverage.coerceIn(0f, 1f) * 6f) * 0.2f, 0.35f, 0.8f)
        val reason = if (m.fluxAverage < 0.06f) "Ambiance calme et stable : 3D doux, mouvements lents"
        else "Musique modérée : 3D spatial équilibré, profondeur modérée"
        return decision(p, 0.5f + 0.15f * DspMath.clamp((m.rmsDb + 30f) / 20f, 0f, 1f), reason, calmConf, ContentClass.CALM_MUSIC)
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
}
