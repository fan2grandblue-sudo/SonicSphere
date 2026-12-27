package com.sonicsphere.core.smart

import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Explicit availability of the optional local ML model (v0.10).
 *
 * The application ships NO model: [NO_MODEL] is the normal state. The host below is ready to
 * receive a compact, licence-compatible model without ever presenting the DSP heuristic as AI.
 */
enum class AiAvailability(val label: String) {
    NO_MODEL("Aucun modèle local intégré"),
    UNAVAILABLE("Modèle local indisponible"),
    DISABLED("Analyse IA désactivée par l'utilisateur"),
    READY("Modèle local prêt"),
    BUSY("Inférence en cours"),
    ERROR("Modèle local en erreur"),
    CLOSED("Analyse IA arrêtée"),
}

/** Hypotheses produced asynchronously by the optional local model, with their timestamp. */
data class AiHypotheses(
    val hypotheses: List<AtmosphereHypothesis>,
    val modelLabel: String,
    val producedAtMs: Long,
)

/**
 * Asynchronous host for an optional [AiMusicModel] (v0.10).
 *
 * Contract:
 *  - [submit] is called on the SMART control thread and NEVER blocks: it copies the metrics
 *    snapshot and hands the inference to a single low-priority daemon worker.
 *  - Only one inference runs at a time; a new request is skipped while one is in flight.
 *  - The model is called at most once per [minIntervalMs] (or [economyIntervalMs] in economy
 *    mode), so the CPU is never monopolised and the audio thread is never involved.
 *  - Results are cached and expire after [resultTtlMs]; a stale result is never reused.
 *  - Any model error is caught: the state becomes [AiAvailability.ERROR] and the DSP pipeline
 *    continues unaffected.
 *  - Without a model the state stays [AiAvailability.NO_MODEL]; disabling the analysis sets
 *    [AiAvailability.DISABLED] without calling the model.
 */
class AiAnalysisHost(
    private val minIntervalMs: Long = 2_500L,
    private val economyIntervalMs: Long = 7_000L,
    private val resultTtlMs: Long = 4_500L,
    private val executorFactory: (() -> Executor)? = null,
) {
    @Volatile private var model: AiMusicModel? = null
    @Volatile private var availability: AiAvailability = AiAvailability.NO_MODEL
    @Volatile private var lastSubmittedMs: Long = Long.MIN_VALUE
    @Volatile private var latest: AiHypotheses? = null
    @Volatile private var closed: Boolean = false
    private val busy = AtomicBoolean(false)
    private var ownedExecutor: ExecutorService? = null

    private val worker: Executor by lazy {
        executorFactory?.invoke() ?: Executors.newSingleThreadExecutor { r ->
            Thread(r, "sonicsphere-ai").apply { isDaemon = true; priority = Thread.MIN_PRIORITY + 1 }
        }.also { ownedExecutor = it }
    }

    /** Current state, readable from any thread (UI / diagnostics). */
    val state: AiAvailability get() = availability

    /** Attaches (or removes, with null) an optional local model. No model is bundled by the app. */
    fun attach(m: AiMusicModel?) {
        if (closed) return
        model = m
        latest = null
        lastSubmittedMs = Long.MIN_VALUE
        availability = when {
            m == null -> AiAvailability.NO_MODEL
            !m.isAvailable() -> AiAvailability.UNAVAILABLE
            else -> AiAvailability.READY
        }
    }

    /** Clears cached results (SMART reset). The attached model and its state stay valid. */
    fun reset() {
        latest = null
        lastSubmittedMs = Long.MIN_VALUE
    }

    /**
     * Non-blocking request from the control thread. The model is only called when attached,
     * available, enabled by the user, not already running, and outside the throttling interval.
     */
    fun submit(
        metrics: AnalysisMetrics,
        memory: MemorySnapshot,
        section: SectionType,
        nowMs: Long,
        enabled: Boolean,
        economy: Boolean,
        audioSnapshot: FloatArray? = null,
    ) {
        if (closed) { availability = AiAvailability.CLOSED; return }
        val m = model
        if (m == null) { availability = AiAvailability.NO_MODEL; return }
        if (!m.isAvailable()) { availability = AiAvailability.UNAVAILABLE; return }
        if (!enabled) { availability = AiAvailability.DISABLED; return }
        if (busy.get()) return
        val interval = if (economy) economyIntervalMs else minIntervalMs
        val last = lastSubmittedMs
        if (last != Long.MIN_VALUE && nowMs >= last && nowMs - last < interval) return
        if (!busy.compareAndSet(false, true)) return
        lastSubmittedMs = nowMs
        availability = AiAvailability.BUSY
        val snapshot = metrics.copy()
        val mem = memory
        val sec = section
        val audio = audioSnapshot?.copyOf() ?: FloatArray(0)
        try {
            worker.execute {
                try {
                    val result = runCatching { m.infer(audio, 16000, snapshot, mem, sec) }
                    val raw = result.getOrNull()
                    if (raw == null) {
                        // Model failure: explicit error state, the previous result (if any) expires
                        // by TTL and the DSP pipeline continues unaffected.
                        if (!closed) availability = AiAvailability.ERROR
                    } else {
                        val valid = raw.filter {
                            it.atmosphere != Atmosphere.UNKNOWN && it.probability.isFinite() &&
                                it.probability in 0f..1f
                        }
                        if (valid.isNotEmpty()) {
                            latest = AiHypotheses(valid, "${m.name} ${m.version}", nowMs)
                        }
                        if (!closed) availability = AiAvailability.READY
                    }
                } catch (_: Throwable) {
                    if (!closed) availability = AiAvailability.ERROR
                } finally {
                    busy.set(false)
                }
            }
        } catch (_: Throwable) {
            busy.set(false)
            if (!closed) availability = AiAvailability.ERROR
        }
    }

    /** Fresh cached hypotheses for [nowMs], or null when absent, stale, or the model is missing. */
    fun fresh(nowMs: Long): AiHypotheses? {
        if (closed) return null
        val a = availability
        if (a == AiAvailability.DISABLED || a == AiAvailability.NO_MODEL || a == AiAvailability.UNAVAILABLE) return null
        val h = latest ?: return null
        val age = nowMs - h.producedAtMs
        return if (age in 0..resultTtlMs) h else null
    }

    /** Human-readable AI status for diagnostics (never claims AI when no model is attached). */
    fun statusLabel(nowMs: Long, enabled: Boolean): String {
        val a = when {
            closed -> AiAvailability.CLOSED
            !enabled && model != null -> AiAvailability.DISABLED
            else -> availability
        }
        val freshInfo = if (fresh(nowMs) != null) " · hypothèses fraîches" else ""
        return a.label + freshInfo
    }

    /** Releases the worker thread and detaches the model (service/engine shutdown). */
    fun close() {
        closed = true
        availability = AiAvailability.CLOSED
        latest = null
        model = null
        try { ownedExecutor?.shutdownNow() } catch (_: Throwable) {}
        ownedExecutor = null
    }
}
