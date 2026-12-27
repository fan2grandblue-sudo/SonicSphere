package com.sonicsphere.core.musicai

import java.util.ArrayDeque
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Asynchronous host of the real music-emotion model (CLAP2-M + emotion42), v0.16.
 *
 * Runs on the SMART control thread side only: [submit] never blocks and is never called from the
 * audio thread. A single low-priority daemon worker performs the inference. The analyzer provides:
 *  - adaptive cadence: 6 s normally, 3.5 s for a few windows after a musical change, 12 s in economy mode;
 *  - cache: [fresh] returns the latest fused result for [cacheTtlMs] ms, then null (never a guess);
 *  - timeout: an inference slower than [timeoutMs] is discarded and reported as [MusicAiState.TIMEOUT];
 *  - cancellation: results from an older generation (reset / re-attach / close) are ignored;
 *  - recovery: errors set [MusicAiState.ERROR] and are retried on the next cadence; three consecutive
 *    failures reset the engine (native session dropped) with a 30 s cooldown;
 *  - temporal smoothing: EMA on the 42 heads; history bounded to [maxHistory] results;
 *  - hysteresis: the dominant mood only switches after a margin / persistence;
 *  - invalid input: the caller passes signalOk=false for silence or clipping (no inference, no guess).
 *
 * When no engine is attached the state is explicitly [MusicAiState.NO_ENGINE]; no heuristic ever
 * replaces the real inference.
 */
class MusicAiAnalyzer(
    private val normalIntervalMs: Long = 6_000L,
    private val fastIntervalMs: Long = 3_500L,
    private val economyIntervalMs: Long = 12_000L,
    private val cacheTtlMs: Long = 20_000L,
    private val timeoutMs: Long = 20_000L,
    private val maxHistory: Int = 32,
    private val emaAlpha: Float = 0.45f,
) {
    companion object {
        const val WINDOW_SAMPLES = Clap2Frontend.WINDOW_SAMPLES
        const val HEAD_COUNT = EmotionHeads.HEAD_COUNT
        const val EMOTION_COUNT = EmotionHeads.EMOTION_COUNT
        const val AROUSAL_INDEX = EmotionHeads.AROUSAL_INDEX
        const val VALENCE_INDEX = EmotionHeads.VALENCE_INDEX

        /** Minimum smoothed raw score (0..5) for a mood to be considered salient. */
        const val MOOD_MIN_RAW = 1.0f
        /** Minimum music-domain z-score for a mood to be considered salient. */
        const val MOOD_MIN_Z = 0.25f
        /** While the current mood stays above this score it is kept unless clearly challenged. */
        const val MOOD_KEEP_RAW = 0.9f
        /** The challenger must exceed the current mood by this raw margin to replace it. */
        const val MOOD_HYSTERESIS = 0.20f
        /** Valence/arousal distance (normalised) above which a window counts as a musical change. */
        const val CHANGE_VA_THRESHOLD = 0.08f
        /** Mean emotion distance (normalised 0..1) above which a window counts as a musical change. */
        const val CHANGE_EMO_THRESHOLD = 0.05f
    }

    private val lock = Any()
    private val history = ArrayDeque<MusicEmotionAnalysis>()
    private val workerThreadId = AtomicInteger(0)
    private val worker = Executors.newSingleThreadExecutor { r ->
        Thread(r, "sonic-musicai-${workerThreadId.incrementAndGet()}").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY
            runCatching { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND) }
        }
    }

    @Volatile private var engine: MusicAiEngine? = null
    @Volatile private var _state: MusicAiState = MusicAiState.NO_ENGINE
    @Volatile private var _lastError: String = ""
    @Volatile private var _lastSkipReason: String = ""
    @Volatile private var _nextDueMs: Long = 0L
    @Volatile private var _busy: Boolean = false
    @Volatile private var _latest: MusicEmotionAnalysis? = null
    @Volatile private var _lastLatencyMs: Float = 0f
    @Volatile private var _engineLoaded: Boolean = false
    @Volatile private var _runtimeInfo: String = ""
    @Volatile private var _submissions: Long = 0L
    @Volatile private var _successes: Long = 0L
    @Volatile private var _failures: Long = 0L
    @Volatile private var _timeouts: Long = 0L
    @Volatile private var _generation: Int = 0

    // Fusion state (guarded by [lock], mutated on the worker only).
    private val emaRaw = FloatArray(HEAD_COUNT)
    private val rawSane = FloatArray(HEAD_COUNT)
    private val zBuf = FloatArray(HEAD_COUNT)
    private val order = IntArray(EMOTION_COUNT)
    private var emaInit = false
    private var windows = 0
    private var currentMood = -1
    private var moodCandidate = -1
    private var moodStreak = 0
    private var belowStreak = 0
    private var consecutiveErrors = 0
    private var fastMode = false

    /** Current lifecycle state (never blocks). */
    val state: MusicAiState get() = _state
    /** Latest fused result regardless of its age (may be null). */
    val latest: MusicEmotionAnalysis? get() = _latest
    /** True when an engine object is attached. */
    val engineAttached: Boolean get() = engine != null

    /**
     * Attaches (or detaches with null) the real model engine. Clears fusion state and results.
     * Safe to call from the control thread while an inference is running: its result is discarded.
     */
    fun attach(newEngine: MusicAiEngine?) {
        synchronized(lock) {
            if (_state == MusicAiState.CLOSED) return
            engine = newEngine
            _generation++
            clearFusionLocked()
            _nextDueMs = 0L
            _lastError = ""; _lastSkipReason = ""
            _engineLoaded = false; _runtimeInfo = ""
            consecutiveErrors = 0
            _state = when {
                newEngine == null -> MusicAiState.NO_ENGINE
                !newEngine.available -> { _lastError = "Fichiers du modèle introuvables dans les assets"; MusicAiState.ERROR }
                else -> MusicAiState.READY
            }
        }
    }

    /** Clears fusion state, history and the cached result; keeps the engine attached. */
    fun reset() {
        synchronized(lock) {
            if (_state == MusicAiState.CLOSED) return
            _generation++
            clearFusionLocked()
            _nextDueMs = 0L
            _lastError = ""; _lastSkipReason = ""
            consecutiveErrors = 0
            if (engine != null) _state = if (_state == MusicAiState.DISABLED) MusicAiState.DISABLED else MusicAiState.READY
        }
    }

    private fun clearFusionLocked() {
        emaRaw.fill(0f); rawSane.fill(0f); zBuf.fill(0f)
        emaInit = false
        windows = 0
        currentMood = -1; moodCandidate = -1; moodStreak = 0; belowStreak = 0
        fastMode = false
        history.clear()
        _latest = null
    }

    /** Forces the next cycle to run now (e.g. after an error) without waiting for the cadence. */
    fun retryNow() {
        synchronized(lock) {
            if (_state == MusicAiState.CLOSED) return
            // Manual retry: makes the next cycle due now; the consecutive-error counter is only
            // cleared by a success, so three failures still trigger the engine reset.
            _nextDueMs = 0L
            _lastError = ""
            if (engine != null && (_state == MusicAiState.ERROR || _state == MusicAiState.TIMEOUT)) _state = MusicAiState.READY
        }
    }

    /**
     * Control thread, non-blocking. Submits a 10 s window when an inference is due and the worker is
     * idle; [supplyWindow] is called only in that case. When [signalOk] is false (silence, clipping,
     * window not full) nothing is inferred and [skipReason] is recorded for the UI.
     */
    fun submit(
        nowMs: Long,
        enabled: Boolean,
        economy: Boolean,
        signalOk: Boolean,
        quality: Float = 1f,
        skipReason: String = "silence ou saturation",
        supplyWindow: () -> FloatArray,
    ) {
        val eng: MusicAiEngine
        val gen: Int
        synchronized(lock) {
            if (_state == MusicAiState.CLOSED) return
            val e = engine ?: run { _state = MusicAiState.NO_ENGINE; return }
            eng = e
            if (!enabled) { _state = MusicAiState.DISABLED; return }
            if (_state == MusicAiState.DISABLED) {
                _state = if (eng.available) MusicAiState.READY else { _lastError = "Fichiers du modèle introuvables dans les assets"; MusicAiState.ERROR }
                _nextDueMs = 0L
            }
            if (!signalOk) { _lastSkipReason = skipReason; return }
            if (_busy) return
            if (nowMs < _nextDueMs) return
            gen = _generation
            _busy = true
            _lastSkipReason = ""
            _state = if (!_engineLoaded) MusicAiState.LOADING else MusicAiState.BUSY
        }
        val window = try { supplyWindow() } catch (t: Throwable) { null }
        if (window == null || window.size < WINDOW_SAMPLES) {
            synchronized(lock) {
                _busy = false
                _nextDueMs = nowMs + 1_000L
                _lastSkipReason = "fenêtre audio incomplète"
                if (_state == MusicAiState.LOADING || _state == MusicAiState.BUSY) _state = MusicAiState.READY
            }
            return
        }
        val q = if (quality.isFinite()) quality.coerceIn(0f, 1f) else 0f
        synchronized(lock) {
            if (gen != _generation) { _busy = false; return }
            _submissions++
        }
        try {
            worker.execute { runInference(eng, gen, window, nowMs, economy, q) }
        } catch (t: Throwable) {
            synchronized(lock) { _busy = false }
        }
    }

    private fun intervalFor(economy: Boolean, fast: Boolean): Long = when {
        economy -> economyIntervalMs
        fast -> fastIntervalMs
        else -> normalIntervalMs
    }

    private fun runInference(eng: MusicAiEngine, gen: Int, window: FloatArray, submittedAtMs: Long, economy: Boolean, quality: Float) {
        val t0 = System.nanoTime()
        try {
            val raw = eng.predict(window)
            val latencyMs = (System.nanoTime() - t0) / 1_000_000f
            synchronized(lock) {
                try {
                    if (gen != _generation || engine !== eng || _state == MusicAiState.CLOSED) return
                    _lastLatencyMs = latencyMs
                    if (latencyMs > timeoutMs) {
                        _timeouts++
                        _lastError = "Inférence rejetée : ${latencyMs.toInt()} ms > ${timeoutMs} ms"
                        if (_state != MusicAiState.DISABLED) _state = MusicAiState.TIMEOUT
                        _nextDueMs = submittedAtMs + intervalFor(economy, fast = false)
                        return
                    }
                    val result = fuseLocked(eng, raw, latencyMs, submittedAtMs, quality)
                    _engineLoaded = true
                    _runtimeInfo = eng.runtimeInfo
                    _latest = result
                    history.addLast(result)
                    while (history.size > maxHistory) history.removeFirst()
                    _successes++
                    consecutiveErrors = 0
                    _lastError = ""
                    if (_state != MusicAiState.DISABLED) _state = MusicAiState.READY
                    fastMode = result.transition || result.stability < 0.60f
                    _nextDueMs = submittedAtMs + intervalFor(economy, fastMode)
                } finally {
                    _busy = false
                }
            }
        } catch (t: Throwable) {
            synchronized(lock) {
                if (gen == _generation && engine === eng && _state != MusicAiState.CLOSED) {
                    _failures++
                    consecutiveErrors++
                    _lastError = ((t.javaClass.simpleName + ": " + (t.message ?: "échec")).take(160))
                    if (_state != MusicAiState.DISABLED) _state = MusicAiState.ERROR
                    if (consecutiveErrors >= 3) {
                        runCatching { eng.reset() }
                        _engineLoaded = false
                        consecutiveErrors = 0
                        _nextDueMs = submittedAtMs + 30_000L
                    } else {
                        _nextDueMs = submittedAtMs + intervalFor(economy, fast = true)
                    }
                }
                _busy = false
            }
        }
    }

    /** Fuses one raw prediction into the smoothed public result (called under [lock]). */
    private fun fuseLocked(eng: MusicAiEngine, raw: FloatArray, latencyMs: Float, nowMs: Long, quality: Float): MusicEmotionAnalysis {
        require(raw.size >= HEAD_COUNT) { "Sortie du modèle de taille ${raw.size} (attendu $HEAD_COUNT)" }
        for (i in 0 until HEAD_COUNT) rawSane[i] = if (raw[i].isFinite()) raw[i] else 0f
        for (i in 0 until EMOTION_COUNT) rawSane[i] = rawSane[i].coerceIn(0f, 5f)
        rawSane[AROUSAL_INDEX] = rawSane[AROUSAL_INDEX].coerceIn(0f, 5f)
        rawSane[VALENCE_INDEX] = rawSane[VALENCE_INDEX].coerceIn(-2f, 2f)
        val rawV = (rawSane[VALENCE_INDEX] + 2f) / 4f
        val rawA = rawSane[AROUSAL_INDEX] / 5f
        val hadPrev = emaInit
        var dVA = 0f
        var dEmo = 0f
        if (hadPrev) {
            val pv = (emaRaw[VALENCE_INDEX] + 2f) / 4f
            val pa = emaRaw[AROUSAL_INDEX] / 5f
            dVA = sqrt((rawV - pv) * (rawV - pv) + (rawA - pa) * (rawA - pa))
            var s = 0f
            for (i in 0 until EMOTION_COUNT) s += abs(rawSane[i] - emaRaw[i])
            dEmo = s / (EMOTION_COUNT * 5f)
            for (i in 0 until HEAD_COUNT) emaRaw[i] += emaAlpha * (rawSane[i] - emaRaw[i])
        } else {
            System.arraycopy(rawSane, 0, emaRaw, 0, HEAD_COUNT)
            emaInit = true
        }
        val transition = hadPrev && (dVA >= CHANGE_VA_THRESHOLD || dEmo >= CHANGE_EMO_THRESHOLD)
        val stability = if (!hadPrev) 1f else clamp01(1f - dVA * 3.0f - dEmo * 1.5f)

        val names = eng.headNames
        fun nameOf(i: Int): String = names.getOrElse(i) { "head$i" }

        // z-scores in the music-prediction domain for the smoothed heads.
        val z = eng.zScore(emaRaw)
        if (z.size >= HEAD_COUNT) System.arraycopy(z, 0, zBuf, 0, HEAD_COUNT) else zBuf.fill(0f)

        // Rank the 40 emotions by smoothed raw score (descending, index tie-break).
        for (i in 0 until EMOTION_COUNT) order[i] = i
        for (a in 0 until EMOTION_COUNT - 1) {
            var best = a
            for (b in a + 1 until EMOTION_COUNT) {
                val ib = order[b]; val ibest = order[best]
                if (emaRaw[ib] > emaRaw[ibest] || (emaRaw[ib] == emaRaw[ibest] && ib < ibest)) best = b
            }
            if (best != a) { val tmp = order[a]; order[a] = order[best]; order[best] = tmp }
        }
        val moods = ArrayList<MoodScore>(EMOTION_COUNT)
        for (k in 0 until EMOTION_COUNT) {
            val i = order[k]
            moods.add(MoodScore(nameOf(i), emaRaw[i], (emaRaw[i] / 5f).coerceIn(0f, 1f), zBuf[i]))
        }
        val top1 = order[0]; val top2 = order[1]

        // Dominant mood with eligibility (raw + z) and hysteresis (margin + persistence).
        val cand = if (emaRaw[top1] >= MOOD_MIN_RAW && zBuf[top1] >= MOOD_MIN_Z) top1 else -1
        when {
            cand == currentMood -> { moodCandidate = -1; moodStreak = 0; belowStreak = 0 }
            cand < 0 -> {
                if (currentMood >= 0 && emaRaw[currentMood] >= MOOD_KEEP_RAW) {
                    moodCandidate = -1; moodStreak = 0; belowStreak = 0
                } else {
                    moodCandidate = -1; moodStreak = 0
                    belowStreak++
                    if (belowStreak >= 2) { currentMood = -1; belowStreak = 0 }
                }
            }
            else -> {
                belowStreak = 0
                val currentStrong = currentMood >= 0 && emaRaw[currentMood] >= MOOD_KEEP_RAW &&
                    emaRaw[cand] < emaRaw[currentMood] + MOOD_HYSTERESIS
                if (currentStrong) {
                    moodCandidate = -1; moodStreak = 0
                } else if (cand == moodCandidate) {
                    moodStreak++
                    if (moodStreak >= if (currentMood < 0) 1 else 2) {
                        currentMood = cand; moodCandidate = -1; moodStreak = 0
                    }
                } else {
                    moodCandidate = cand; moodStreak = 1
                    if (currentMood < 0) { currentMood = cand; moodCandidate = -1; moodStreak = 0 }
                }
            }
        }

        // Non-calibrated confidence index: stability + decisiveness + signal quality, ramped while warming up.
        val margin = (emaRaw[top1] - emaRaw[top2]).coerceAtLeast(0f)
        val decisiveness = clamp01(margin / 1.5f)
        val ramp = when {
            !hadPrev -> 0.60f
            windows < 2 -> 0.80f
            else -> 1f
        }
        val confidence = clamp01(0.50f * stability + 0.30f * decisiveness + 0.20f * quality) * ramp
        val uncertainty = clamp01(1f - confidence)
        windows++

        return MusicEmotionAnalysis(
            timestampMs = nowMs,
            valid = true,
            valenceRaw = emaRaw[VALENCE_INDEX],
            valence = clamp01((emaRaw[VALENCE_INDEX] + 2f) / 4f),
            arousalRaw = emaRaw[AROUSAL_INDEX],
            arousal = clamp01(emaRaw[AROUSAL_INDEX] / 5f),
            moods = moods,
            dominantMood = if (currentMood >= 0) nameOf(currentMood) else null,
            confidence = confidence,
            uncertainty = uncertainty,
            stability = stability,
            windows = windows,
            latencyMs = latencyMs,
            change = dVA,
            transition = transition,
            lastRawValence = rawSane[VALENCE_INDEX],
            lastRawArousal = rawSane[AROUSAL_INDEX],
            modelLabel = eng.label,
        )
    }

    /** Latest fused result if it is fresh (age <= [cacheTtlMs]), otherwise null. Never guesses. */
    fun fresh(nowMs: Long): MusicEmotionAnalysis? {
        val l = _latest ?: return null
        if (_state == MusicAiState.CLOSED || _state == MusicAiState.NO_ENGINE) return null
        val age = nowMs - l.timestampMs
        return if (age in 0..cacheTtlMs) l else null
    }

    /** Coherent snapshot for the UI (bounded history copy, never blocks on the worker). */
    fun snapshot(nowMs: Long): MusicAiSnapshot {
        synchronized(lock) {
            val l = _latest
            val age = if (l != null) nowMs - l.timestampMs else -1L
            val recent = if (history.isEmpty()) emptyList() else history.toList().let { if (it.size > 12) it.subList(it.size - 12, it.size) else it }
            val st = _state
            val eng = engine
            val status = when (st) {
                MusicAiState.NO_ENGINE -> "Aucun modèle IA musical attaché"
                MusicAiState.DISABLED -> "Modèle IA local désactivé dans les réglages SMART"
                MusicAiState.LOADING -> "Chargement du modèle CLAP2-M (68,6 Mo) et première analyse…"
                MusicAiState.BUSY -> "Analyse IA en cours…"
                MusicAiState.READY -> when {
                    l == null -> if (_lastSkipReason.isNotBlank()) "En attente de musique (${_lastSkipReason})" else "En attente de 10 s de musique"
                    age > cacheTtlMs -> "Analyse en pause : dernière inférence il y a ${(age / 1000L).coerceAtLeast(0L)} s" +
                        (if (_lastSkipReason.isNotBlank()) " (${_lastSkipReason})" else "")
                    else -> "Analyse IA active · dernière inférence il y a ${(age / 1000L).coerceAtLeast(0L)} s"
                }
                MusicAiState.ERROR -> "Erreur du modèle IA : ${_lastError.ifBlank { "inconnue" }} — nouvelle tentative automatique"
                MusicAiState.TIMEOUT -> "Inférence trop lente (${_lastLatencyMs.toInt()} ms) : résultat ignoré — nouvelle tentative automatique"
                MusicAiState.CLOSED -> "Moteur IA fermé"
            }
            return MusicAiSnapshot(
                state = st,
                statusLabel = status,
                modelLabel = eng?.label ?: "",
                runtimeInfo = _runtimeInfo,
                engineAttached = eng != null,
                analysis = l,
                analysisAgeMs = age,
                lastError = _lastError,
                lastSkipReason = _lastSkipReason,
                submissions = _submissions,
                successes = _successes,
                failures = _failures,
                timeouts = _timeouts,
                lastLatencyMs = _lastLatencyMs,
                history = recent,
            )
        }
    }

    /** Stops the worker and releases the native model. Terminal. */
    fun close() {
        val eng: MusicAiEngine?
        synchronized(lock) {
            if (_state == MusicAiState.CLOSED) return
            _state = MusicAiState.CLOSED
            _generation++
            eng = engine
            engine = null
        }
        worker.shutdownNow()
        runCatching { eng?.close() }
    }

    private fun clamp01(v: Float): Float = if (v.isNaN()) 0f else v.coerceIn(0f, 1f)
}
