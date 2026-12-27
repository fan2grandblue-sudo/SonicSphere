package com.sonicsphere.core.musicai

/** Lifecycle of the local music-emotion model (CLAP2-M + emotion42). */
enum class MusicAiState(val label: String) {
    /** No engine attached (e.g. assets missing or JVM-only usage). */
    NO_ENGINE("Aucun moteur IA musical"),
    /** The user disabled the local AI model in SMART settings. */
    DISABLED("Modèle IA local désactivé"),
    /** Model files are being loaded / first inference running. */
    LOADING("Chargement du modèle IA…"),
    /** Idle, ready for the next submission. */
    READY("Prêt"),
    /** A worker inference is running. */
    BUSY("Inférence en cours…"),
    /** Last inference failed (message in [MusicAiSnapshot.lastError]); retried automatically. */
    ERROR("Erreur d'inférence"),
    /** Last inference exceeded the timeout; its late result was discarded. */
    TIMEOUT("Inférence trop lente"),
    /** Analyzer closed. */
    CLOSED("Moteur IA fermé"),
}

/** One of the 40 emotion scores predicted by emotion42 (0..5 raw, z in the music-prediction domain). */
data class MoodScore(
    val name: String,
    /** Smoothed raw score in the model's calibration range 0..5. */
    val raw: Float,
    /** Normalised 0..1 value (= raw / 5). */
    val normalized: Float,
    /** z-score relative to the music-prediction distribution (music-domain z-score). */
    val z: Float,
)

/**
 * Fused, structured result of a real on-device inference (CLAP2-M audio tower + emotion42 heads).
 * All mood names come from the model's 42 heads; no category is invented.
 *
 * [confidence] is an explicit NON-calibrated index (0..1) built from temporal stability, score
 * decisiveness and input signal quality; it is not a probability. [dominantMood] is null when the
 * model has no salient emotion (abstention by hysteresis).
 */
data class MusicEmotionAnalysis(
    /** Wall-clock time (monotonic ms, same base as SMART tick) when the audio window ended. */
    val timestampMs: Long,
    val valid: Boolean,
    /** Valence raw −2..+2 and normalised 0..1 (smoothed). */
    val valenceRaw: Float,
    val valence: Float,
    /** Arousal raw 0..5 and normalised 0..1 (smoothed). Energy follows arousal. */
    val arousalRaw: Float,
    val arousal: Float,
    /** 40 emotions sorted by smoothed raw score (descending). */
    val moods: List<MoodScore>,
    /** Dominant emotion name after hysteresis, or null when abstaining. */
    val dominantMood: String?,
    /** Non-calibrated confidence index 0..1. */
    val confidence: Float,
    /** 1 - confidence (and model dispersion). */
    val uncertainty: Float,
    /** Temporal stability 0..1 (agreement between raw prediction and smoothed state). */
    val stability: Float,
    /** Number of fused windows since the last reset. */
    val windows: Int,
    /** Latency of the last inference on the worker thread (ms). */
    val latencyMs: Float,
    /** Normalised valence/arousal change vs the previous fused state (0..1 scale). */
    val change: Float,
    /** True when the last raw window shows a meaningful musical change. */
    val transition: Boolean,
    /** Raw (unsmoothed) heads for the last window: valence raw, arousal raw. */
    val lastRawValence: Float,
    val lastRawArousal: Float,
    val modelLabel: String,
) {
    /** Energy proxy in 0..1: the model only predicts arousal, so energy is not claimed separately. */
    val energy: Float get() = arousal
}

/** Immutable UI/diagnostic snapshot of the analyzer, published in HubState. */
data class MusicAiSnapshot(
    val state: MusicAiState = MusicAiState.NO_ENGINE,
    val statusLabel: String = MusicAiState.NO_ENGINE.label,
    val modelLabel: String = "",
    val runtimeInfo: String = "",
    val engineAttached: Boolean = false,
    /** Latest fused result (may be stale; compare [analysisAgeMs] with the cache TTL). */
    val analysis: MusicEmotionAnalysis? = null,
    /** now - analysis.timestampMs in ms, or -1 when there is no result. */
    val analysisAgeMs: Long = -1,
    val lastError: String = "",
    val lastSkipReason: String = "",
    val submissions: Long = 0,
    val successes: Long = 0,
    val failures: Long = 0,
    val timeouts: Long = 0,
    val lastLatencyMs: Float = 0f,
    /** Recent fused results, chronological (oldest first), at most 12. */
    val history: List<MusicEmotionAnalysis> = emptyList(),
)
