package com.sonicsphere.core.musicai

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * Reader and forward pass of the emotion42 heads (`emotion42_heads_int8.bin`, custom "SSA1" format).
 *
 * Source weights: laion/clap2m-music-emotion40-arousal-valence (CC-BY-4.0), 42 independent 3-layer
 * MLPs (LayerNorm over the 640-d embedding with per-head affine weights, GELU, 640->128->32->1,
 * per-output-row int8 weights with float32 scales, output clipped to the calibrated range).
 * Output order: 40 emotion scores 0..5, then Arousal 0..5 (index 40), Valence -2..+2 (index 41).
 *
 * Pure Kotlin (no ONNX): the heads are tiny (3.88 MB) and this keeps the whole classifier on-device
 * with a deterministic, testable implementation. Not thread-safe (single worker).
 */
class EmotionHeads private constructor(
    val names: List<String>,
    private val lnW: FloatArray, private val lnB: FloatArray,
    private val w1: ByteArray, private val s1: FloatArray, private val b1: FloatArray,
    private val w2: ByteArray, private val s2: FloatArray, private val b2: FloatArray,
    private val w3: ByteArray, private val s3: FloatArray, private val b3: FloatArray,
    private val clipMin: FloatArray, private val clipMax: FloatArray,
    private val zMean: FloatArray, private val zStd: FloatArray,
) {
    private val norm = FloatArray(INPUT_DIM)
    private val hidden1 = FloatArray(HIDDEN1)
    private val hidden2 = FloatArray(HIDDEN2)

    companion object {
        const val HEAD_COUNT = 42
        const val EMOTION_COUNT = 40
        const val AROUSAL_INDEX = 40
        const val VALENCE_INDEX = 41
        const val INPUT_DIM = 640
        const val HIDDEN1 = 128
        const val HIDDEN2 = 32
        const val LAYERNORM_EPS = 1e-5f
        /** Exact size in bytes of the shipped emotion42_heads_int8.bin asset. */
        const val BYTES = 3_884_371

        fun load(input: InputStream): EmotionHeads = fromBytes(input.readBytes())

        /** Parses and validates the SSA1 binary (little-endian). */
        fun fromBytes(raw: ByteArray): EmotionHeads {
            require(raw.size >= 24 && raw[0] == 'S'.code.toByte() && raw[1] == 'S'.code.toByte() &&
                raw[2] == 'A'.code.toByte() && raw[3] == '1'.code.toByte()) { "En-tête emotion42 invalide" }
            val bb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
            bb.position(4)
            val version = bb.int; val nh = bb.int; val din = bb.int; val h1 = bb.int; val h2 = bb.int
            require(version == 1 && nh == HEAD_COUNT && din == INPUT_DIM && h1 == HIDDEN1 && h2 == HIDDEN2) {
                "Format emotion42 incompatible (version $version, têtes $nh, dims $din/$h1/$h2)"
            }
            val names = ArrayList<String>(nh)
            for (i in 0 until nh) {
                val len = bb.short.toInt() and 0xFFFF
                val b = ByteArray(len)
                bb.get(b)
                names.add(String(b, Charsets.UTF_8))
            }
            fun floats(count: Int): FloatArray = FloatArray(count) { bb.float }
            fun int8(count: Int): ByteArray = ByteArray(count) { bb.get() }

            val lnW = floats(nh * din)
            val lnB = floats(nh * din)
            val w1 = int8(nh * h1 * din); val s1 = floats(nh * h1); val b1 = floats(nh * h1)
            val w2 = int8(nh * h2 * h1); val s2 = floats(nh * h2); val b2 = floats(nh * h2)
            val w3 = int8(nh * h2); val s3 = floats(nh); val b3 = floats(nh)
            val clipMin = floats(nh); val clipMax = floats(nh)
            val zMean = floats(nh); val zStd = floats(nh)
            require(bb.position() == raw.size) { "Taille emotion42 inattendue (${raw.size} octets, lu ${bb.position()})" }
            return EmotionHeads(names, lnW, lnB, w1, s1, b1, w2, s2, b2, w3, s3, b3, clipMin, clipMax, zMean, zStd)
        }

        /** Abramowitz & Stegun 7.1.26 erf approximation (|erreur| < 1.5e-7). */
        private fun erf(x: Float): Float {
            val sign = if (x < 0f) -1f else 1f
            val ax = abs(x)
            val t = 1f / (1f + 0.3275911f * ax)
            val y = 1f - (((((1.061405429f * t - 1.453152027f) * t + 1.421413741f) * t - 0.284496736f) * t +
                0.254829592f) * t) * exp(-ax * ax)
            return sign * y
        }

        private fun gelu(x: Float): Float = 0.5f * x * (1f + erf(x * 0.70710677f))
    }

    /**
     * Real forward pass: [embedding] (640 floats, not L2-normalised) -> 42 clipped raw scores.
     * [out] must hold 42 floats. Returns [out].
     */
    fun infer(embedding: FloatArray, out: FloatArray = FloatArray(HEAD_COUNT)): FloatArray {
        require(embedding.size >= INPUT_DIM) { "embedding must hold $INPUT_DIM floats" }
        require(out.size >= HEAD_COUNT) { "out must hold $HEAD_COUNT floats" }

        // LayerNorm without affine (biased variance, eps 1e-5), then per-head affine weights.
        var mean = 0f
        for (i in 0 until INPUT_DIM) mean += embedding[i]
        mean /= INPUT_DIM
        var variance = 0f
        for (i in 0 until INPUT_DIM) { val d = embedding[i] - mean; variance += d * d }
        val inv = 1f / sqrt(variance / INPUT_DIM + LAYERNORM_EPS)
        for (i in 0 until INPUT_DIM) norm[i] = (embedding[i] - mean) * inv

        for (h in 0 until HEAD_COUNT) {
            val lw = h * INPUT_DIM
            val b1Off = h * HIDDEN1
            // Layer 1: 640 -> 128
            for (j in 0 until HIDDEN1) {
                val wBase = (h * HIDDEN1 + j) * INPUT_DIM
                var acc = 0f
                for (i in 0 until INPUT_DIM) acc += w1[wBase + i] * (norm[i] * lnW[lw + i] + lnB[lw + i])
                hidden1[j] = gelu(acc * s1[b1Off + j] + b1[b1Off + j])
            }
            // Layer 2: 128 -> 32
            val b2Off = h * HIDDEN2
            for (j in 0 until HIDDEN2) {
                val wBase = (h * HIDDEN2 + j) * HIDDEN1
                var acc = 0f
                for (i in 0 until HIDDEN1) acc += w2[wBase + i] * hidden1[i]
                hidden2[j] = gelu(acc * s2[b2Off + j] + b2[b2Off + j])
            }
            // Layer 3: 32 -> 1
            val wBase = h * HIDDEN2
            var acc = 0f
            for (i in 0 until HIDDEN2) acc += w3[wBase + i] * hidden2[i]
            val v = acc * s3[h] + b3[h]
            out[h] = v.coerceIn(clipMin[h], clipMax[h])
        }
        return out
    }

    /** z-scores in the music-prediction domain: (raw - mean) / std. [out] must hold 42 floats. */
    fun zScore(raw: FloatArray, out: FloatArray = FloatArray(HEAD_COUNT)): FloatArray {
        for (i in 0 until HEAD_COUNT) {
            val sd = if (zStd[i] > 1e-6f) zStd[i] else 1e-4f
            out[i] = (raw[i] - zMean[i]) / sd
        }
        return out
    }

    /** Name of head [index] (0..39 emotion, 40 Arousal, 41 Valence). */
    fun name(index: Int): String = names.getOrElse(index) { "head$index" }
}
