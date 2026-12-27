package com.sonicsphere.core.smart

import android.content.Context
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

/**
 * Real on-device AI model: YAMNet (Google, Apache 2.0) in its fixed-frame TFLite form.
 *
 * What it actually does: it classifies a ~0.975 s, 16 kHz mono waveform into 521 AudioSet
 * event classes, several of which are musical-mood tags (Happy/Sad/Tender/Exciting/Angry/
 * Scary music, Ambient/Electronic/Classical music, Vocal music). It is an acoustic/event
 * classifier, NOT a valence/arousal emotion model: its outputs are mapped cautiously to the
 * seven [Atmosphere] hypotheses and never presented as emotional understanding.
 *
 * The model file ships in assets/ (yamnet.tflite, ~4 MB) and the label map in
 * yamnet_class_map.csv. Inference runs only from [AiAnalysisHost]'s worker thread.
 */
class YamnetMusicModel(private val context: Context) : AiMusicModel {

    override val name: String = "YAMNet"
    override val version: String = "lite-classification-tflite-1"

    private val interpreter: Interpreter? = try {
        Interpreter(loadModelFile("yamnet.tflite"))
    } catch (t: Throwable) {
        null
    }

    override fun isAvailable(): Boolean = interpreter != null

    override fun infer(
        audio: FloatArray,
        sampleRate: Int,
        features: AnalysisMetrics,
        memory: MemorySnapshot,
        section: SectionType,
    ): List<AtmosphereHypothesis> {
        val interp = interpreter ?: return emptyList()
        if (audio.size < FRAME_SAMPLES) return emptyList()

        val slice = FloatArray(FRAME_SAMPLES)
        System.arraycopy(audio, audio.size - FRAME_SAMPLES, slice, 0, FRAME_SAMPLES)
        // Normalise defensively to [-1, 1].
        for (i in slice.indices) slice[i] = slice[i].coerceIn(-1f, 1f)

        val input = arrayOf(slice)
        val output = arrayOf(FloatArray(NUM_CLASSES))
        return try {
            interp.run(input, output)
            mapScores(output[0])
        } catch (t: Throwable) {
            emptyList()
        }
    }

    private fun mapScores(scores: FloatArray): List<AtmosphereHypothesis> {
        if (scores.size < NUM_CLASSES) return emptyList()
        // Aggregate musical-mood tag scores onto the seven atmospheres (max per atmosphere).
        val acc = LinkedHashMap<Atmosphere, Float>()
        fun add(atmo: Atmosphere, score: Float) {
            val s = score.coerceIn(0f, 1f)
            val cur = acc[atmo] ?: 0f
            if (s > cur) acc[atmo] = s
        }
        // Musical-mood tags (AudioSet mood classes, indices from yamnet_class_map.csv).
        // Aggregated by max per atmosphere: a single strong tag is enough to suggest an
        // atmosphere, but the resulting probability is never raised above the raw tag score.
        add(Atmosphere.PLAYFUL, scores[IDX_HAPPY])
        add(Atmosphere.PLAYFUL, scores[IDX_DANCE] * 0.6f)
        add(Atmosphere.CONTEMPLATIVE, scores[IDX_SAD])
        add(Atmosphere.CONTEMPLATIVE, scores[IDX_SCARY])
        add(Atmosphere.CONTEMPLATIVE, scores[IDX_LULLABY] * 0.7f)
        add(Atmosphere.INTIMATE, scores[IDX_TENDER])
        add(Atmosphere.INTIMATE, scores[IDX_VOCAL])
        add(Atmosphere.INTIMATE, scores[IDX_LULLABY] * 0.8f)
        add(Atmosphere.INTENSE, scores[IDX_EXCITING])
        add(Atmosphere.INTENSE, scores[IDX_ANGRY])
        add(Atmosphere.INTENSE, scores[IDX_DANCE] * 0.7f)
        // Genre/texture tags (weaker priors, scaled down so they never dominate a mood tag).
        add(Atmosphere.AERIAL, scores[IDX_AMBIENT] * 0.8f)
        add(Atmosphere.AERIAL, scores[IDX_NEW_AGE] * 0.6f)
        add(Atmosphere.EXPANSIVE, scores[IDX_ELECTRONIC] * 0.7f)
        add(Atmosphere.EXPANSIVE, scores[IDX_CLASSICAL] * 0.6f)
        add(Atmosphere.EXPANSIVE, scores[IDX_SOUNDTRACK] * 0.6f)

        val out = ArrayList<AtmosphereHypothesis>(acc.size)
        for ((atmo, sc) in acc) {
            if (sc >= MIN_TAG_SCORE) out += AtmosphereHypothesis(atmo, sc)
        }
        if (out.isEmpty()) return emptyList()
        // Sort by probability desc; MusicalUnderstandingEngine re-normalises via softmax anyway.
        return out.sortedByDescending { it.probability }
    }

    private fun loadModelFile(name: String): MappedByteBuffer {
        val fd = context.assets.openFd(name)
        val input = FileInputStream(fd.fileDescriptor)
        val channel = input.channel
        return channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
    }

    companion object {
        private const val FRAME_SAMPLES = 15600
        private const val NUM_CLASSES = 521
        private const val MIN_TAG_SCORE = 0.05f
        // Indices in the AudioSet class map (yamnet_class_map.csv, 0-based, header excluded).
        private const val IDX_HAPPY = 271
        private const val IDX_SAD = 272
        private const val IDX_TENDER = 273
        private const val IDX_EXCITING = 274
        private const val IDX_ANGRY = 275
        private const val IDX_SCARY = 276
        private const val IDX_AMBIENT = 241
        private const val IDX_ELECTRONIC = 234
        private const val IDX_CLASSICAL = 232
        private const val IDX_VOCAL = 249
        // Additional AudioSet indices used as weak priors (see yamnet_class_map.csv).
        private const val IDX_LULLABY = 266
        private const val IDX_DANCE = 269
        private const val IDX_SOUNDTRACK = 265
        private const val IDX_NEW_AGE = 248
    }
}
