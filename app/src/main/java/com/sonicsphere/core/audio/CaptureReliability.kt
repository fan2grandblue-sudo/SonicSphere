package com.sonicsphere.core.audio

/** Real external-capture stages. Never collapsed into a single "active" boolean. */
enum class CaptureStage {
    INACTIVE,
    SESSION_STARTED,
    PCM_RECEIVING,
    PCM_SILENT,
    DSP_PROCESSING,
    DSP_SILENT,
    NO_AUDIO,
    ERROR,
    UNSUPPORTED,
}

/** Pure inputs of the capture state machine (telemetry only, no Android types). */
data class CaptureSnapshot(
    val sessionStarted: Boolean = false,
    val error: Boolean = false,
    val unsupported: Boolean = false,
    val framesReceived: Long = 0L,
    val lastFrameAtMs: Long = 0L,
    val framesConsumed: Long = 0L,
    val lastConsumedAtMs: Long = 0L,
    val nowMs: Long = 0L,
    val rmsDb: Float = -120f,
    val noAudioTimeoutMs: Long = 1500L,
    val stallTimeoutMs: Long = 1500L,
)

/**
 * Deterministic state machine separating:
 *  - session open (AudioRecord started),
 *  - PCM really received,
 *  - PCM silent vs PCM with sound,
 *  - DSP really consuming non-silent frames ([DSP_PROCESSING]) or only a silent stream ([DSP_SILENT]),
 *  - no PCM at all,
 *  - error / unsupported.
 *
 * A silent digital stream is valid PCM: [CaptureStage.PCM_SILENT] / [CaptureStage.DSP_SILENT] are
 * not "no audio" and never claim an audible processing.
 */
object CaptureReliability {
    const val SILENCE_DB = -75f

    fun evaluate(s: CaptureSnapshot): CaptureStage {
        if (s.unsupported) return CaptureStage.UNSUPPORTED
        if (s.error) return CaptureStage.ERROR
        if (!s.sessionStarted) return CaptureStage.INACTIVE
        if (s.framesReceived <= 0L || s.lastFrameAtMs <= 0L) return CaptureStage.SESSION_STARTED
        val freshRx = s.nowMs - s.lastFrameAtMs <= s.noAudioTimeoutMs
        if (!freshRx) return CaptureStage.NO_AUDIO
        val freshConsumed = s.framesConsumed > 0L && s.lastConsumedAtMs > 0L &&
            s.nowMs - s.lastConsumedAtMs <= s.stallTimeoutMs
        if (freshConsumed) {
            return if (s.rmsDb <= SILENCE_DB) CaptureStage.DSP_SILENT else CaptureStage.DSP_PROCESSING
        }
        return if (s.rmsDb <= SILENCE_DB) CaptureStage.PCM_SILENT else CaptureStage.PCM_RECEIVING
    }

    fun label(stage: CaptureStage): String = when (stage) {
        CaptureStage.INACTIVE -> "Capture inactive"
        CaptureStage.SESSION_STARTED -> "Session ouverte — aucun PCM reçu"
        CaptureStage.PCM_RECEIVING -> "Flux reçu — en attente du moteur"
        CaptureStage.PCM_SILENT -> "Flux reçu — silence (non traité)"
        CaptureStage.DSP_PROCESSING -> "Signal traité par le DSP"
        CaptureStage.DSP_SILENT -> "Flux silencieux traité — aucun signal audible"
        CaptureStage.NO_AUDIO -> "Aucun flux reçu"
        CaptureStage.ERROR -> "Erreur de capture"
        CaptureStage.UNSUPPORTED -> "Capture non prise en charge"
    }

    /** True only when the DSP engine is really consuming fresh, non-silent external PCM. */
    fun isDspReallyActive(stage: CaptureStage): Boolean = stage == CaptureStage.DSP_PROCESSING
}
