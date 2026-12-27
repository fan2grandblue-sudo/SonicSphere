package com.sonicsphere.core.musicai

import android.content.Context
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.FloatBuffer
import java.nio.channels.FileChannel

/**
 * Contract of a real audio-signal music-emotion model used by [MusicAiAnalyzer].
 * Implementations run off the audio thread (single low-priority daemon worker) and return the
 * 42 raw emotion42 heads (40 emotions 0..5, Arousal 0..5, Valence −2..+2).
 */
interface MusicAiEngine {
    /** Human-readable model label shown in the UI and stored in results. */
    val label: String

    /** Runtime details available after the first load (e.g. ONNX Runtime version). */
    val runtimeInfo: String get() = ""

    /** Names of the 42 heads (index 0..39 emotions, 40 Arousal, 41 Valence); empty if unknown. */
    val headNames: List<String> get() = emptyList()

    /** True when the model files are present and readable. Must not load the model. */
    val available: Boolean

    /** Blocking inference on 10 s of 48 kHz mono PCM. Returns 42 finite raw scores. */
    fun predict(pcm48k: FloatArray): FloatArray

    /** Music-domain z-scores for the 42 raw scores (identity when no calibration is available). */
    fun zScore(raw: FloatArray): FloatArray = raw.copyOf()

    /** Drops loaded native state so that the next [predict] reloads it (recovery after failures). */
    fun reset() {}

    fun close() {}
}

/**
 * Real on-device inference engine (v0.16): CLAP2-M audio tower (int8, ONNX Runtime Android) +
 * emotion42 heads (pure Kotlin, int8). Both model files ship in `assets/models/` and are loaded
 * from the APK without any network access.
 *
 * Threading: [predict] is blocking and must only be called from the analyzer worker. The first
 * call loads the ONNX session (mmap of the un-compressed 68.6 MB asset) and the heads.
 */
class Clap2EmotionEngine(
    context: Context,
    private val threads: Int = 2,
    private val modelAsset: String = "models/clap2m_audio_10s_int8.onnx",
    private val headsAsset: String = "models/emotion42_heads_int8.bin",
) : MusicAiEngine {
    private val appContext = context.applicationContext
    private val frontend = Clap2Frontend()
    private val patches = FloatArray(Clap2Frontend.PATCH_FLOATS)
    private val embedding = FloatArray(EMBEDDING_DIM)
    private val inputShape = longArrayOf(1L, Clap2Frontend.TOKEN_COUNT.toLong(), Clap2Frontend.PATCH_DIM.toLong())

    private var env: OrtEnvironment? = null
    private var session: OrtSession? = null
    private var heads: EmotionHeads? = null

    @Volatile private var loaded = false
    @Volatile private var runtime: String = ""
    @Volatile private var names: List<String> = emptyList()
    /** Thread that owns the native session (ORT sessions are not required to be thread-safe). */
    private var ownerThread: Thread? = null

    val isLoaded: Boolean get() = loaded

    override val label: String = "CLAP2-M int8 + têtes emotion42 (ONNX Runtime, local)"
    override val runtimeInfo: String get() = runtime
    override val headNames: List<String> get() = names

    override val available: Boolean
        get() = runCatching { appContext.assets.openFd(modelAsset).use { true } }.getOrDefault(false) &&
            runCatching { appContext.assets.open(headsAsset).use { it.read() >= 0 } }.getOrDefault(false)

    private fun ensureLoaded() {
        synchronized(this) {
            if (loaded && session != null && heads != null) return
            val e = OrtEnvironment.getEnvironment()
            val opts = OrtSession.SessionOptions()
            try {
                opts.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                opts.setIntraOpNumThreads(threads)
                opts.setInterOpNumThreads(1)
                val model = mapAsset(modelAsset)
                val s = e.createSession(model, opts)
                val h = appContext.assets.open(headsAsset).use { EmotionHeads.load(it) }
                session = s
                heads = h
                env = e
                names = h.names
                runtime = "ONNX Runtime ${e.version} · $threads threads intra-op · modèle ${model.capacity() / 1_000_000} Mo (mmap)"
                ownerThread = Thread.currentThread()
                loaded = true
            } finally {
                runCatching { opts.close() }
            }
        }
    }

    override fun predict(pcm48k: FloatArray): FloatArray {
        runEncoder(pcm48k)
        val h = heads ?: throw IllegalStateException("Têtes emotion42 non chargées")
        return h.infer(embedding)
    }

    /** Diagnostic / tests: returns a copy of the 640-d embedding produced by the ONNX audio tower. */
    fun encode(pcm48k: FloatArray): FloatArray {
        runEncoder(pcm48k)
        return embedding.copyOf()
    }

    /** Front-end (Kotlin log-mel patches) + real ONNX Runtime inference -> [embedding]. */
    private fun runEncoder(pcm48k: FloatArray) {
        ensureLoaded()
        val s = session ?: throw IllegalStateException("Session ONNX non chargée")
        val e = env ?: throw IllegalStateException("Environnement ONNX indisponible")
        if (ownerThread !== Thread.currentThread()) throw IllegalStateException("Clap2EmotionEngine utilisé hors de son thread")
        frontend.extractPatches(pcm48k, patches)
        OnnxTensor.createTensor(e, FloatBuffer.wrap(patches), inputShape).use { input ->
            s.run(mapOf("patches" to input)).use { result ->
                val out = result.get(0) as? OnnxTensor ?: throw IllegalStateException("Sortie ONNX inattendue")
                val fb = out.floatBuffer
                require(fb.remaining() == EMBEDDING_DIM) { "Sortie ONNX ${fb.remaining()} != $EMBEDDING_DIM" }
                fb.get(embedding, 0, EMBEDDING_DIM)
            }
        }
    }

    override fun zScore(raw: FloatArray): FloatArray = heads?.zScore(raw) ?: raw.copyOf()

    @Synchronized
    override fun reset() {
        runCatching { session?.close() }
        session = null
        heads = null
        loaded = false
        ownerThread = null
    }

    override fun close() = reset()

    private fun mapAsset(name: String): ByteBuffer {
        val afd = appContext.assets.openFd(name)
        try {
            return FileInputStream(afd.fileDescriptor).use { fis ->
                fis.channel.map(FileChannel.MapMode.READ_ONLY, afd.startOffset, afd.declaredLength)
            }
        } finally {
            runCatching { afd.close() }
        }
    }

    companion object {
        const val EMBEDDING_DIM = 640
    }
}
