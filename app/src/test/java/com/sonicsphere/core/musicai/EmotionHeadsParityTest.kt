package com.sonicsphere.core.musicai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import kotlin.math.abs

/**
 * JVM parity test (v0.16) of the pure-Kotlin emotion42 heads against the PC reference
 * (training/musicai_v016/extract_reference.py, numpy float32 implementation of the same SSA1 file).
 */
class EmotionHeadsParityTest {

    private fun assetFile(): File =
        listOf(
            File("src/main/assets/models/emotion42_heads_int8.bin"),
            File("app/src/main/assets/models/emotion42_heads_int8.bin"),
        ).first { it.isFile }

    private fun refFile(name: String): File =
        listOf(File("src/test/resources/musicai/$name"), File("app/src/test/resources/musicai/$name")).first { it.isFile }

    private fun floats(name: String, count: Int): FloatArray {
        val bytes = refFile(name).readBytes()
        assertEquals("taille de $name", count * 4, bytes.size)
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val out = FloatArray(count)
        bb.asFloatBuffer().get(out)
        return out
    }

    @Test
    fun shippedSsa1AssetHasExpectedLayoutAndHash() {
        val raw = assetFile().readBytes()
        assertEquals(EmotionHeads.BYTES, raw.size)
        val sha = MessageDigest.getInstance("SHA-256").digest(raw).joinToString("") { "%02x".format(it) }
        assertEquals("1cae8efb335615564fc6e3557d0285d27acaaa2528e9a83f3bf3aef75b2d5424", sha)
        val heads = EmotionHeads.fromBytes(raw)
        assertEquals(42, heads.names.size)
        assertEquals("Affection", heads.names[0])
        assertEquals("Contentment", heads.names[10])
        assertEquals("Sadness", heads.names[33])
        assertEquals("Triumph", heads.names[39])
        assertEquals("Arousal", heads.names[40])
        assertEquals("Valence", heads.names[41])
    }

    @Test
    fun headsMatchPcReferenceOnDeterministicEmbeddings() {
        val heads = EmotionHeads.fromBytes(assetFile().readBytes())
        val emb = floats("ref_random_embeddings.f32", 8 * EmotionHeads.INPUT_DIM)
        val ref = floats("ref_random_heads.f32", 8 * EmotionHeads.HEAD_COUNT)
        var maxAbs = 0f
        for (b in 0 until 8) {
            val out = heads.infer(emb.copyOfRange(b * 640, (b + 1) * 640))
            for (h in 0 until EmotionHeads.HEAD_COUNT) maxAbs = maxOf(maxAbs, abs(out[h] - ref[b * 42 + h]))
        }
        println("HEADS random maxAbs=$maxAbs")
        assertTrue("écart Kotlin vs numpy : $maxAbs > 0,002", maxAbs <= 0.002f)
    }

    @Test
    fun headsMatchPcReferenceOnPcEmbeddingsAndKeepCalibrationRanges() {
        val heads = EmotionHeads.fromBytes(assetFile().readBytes())
        for (clip in listOf("electronic_48k", "dynamic_48k")) {
            val emb = floats("ref_${clip}_embedding.f32", 640)
            val ref = floats("ref_${clip}_heads.f32", 42)
            val out = heads.infer(emb)
            var maxAbs = 0f
            for (h in 0 until 42) maxAbs = maxOf(maxAbs, abs(out[h] - ref[h]))
            println("HEADS $clip maxAbs=$maxAbs valence=${out[41]} arousal=${out[40]}")
            assertTrue("$clip : écart têtes $maxAbs > 0,005", maxAbs <= 0.005f)
            for (i in 0 until 40) assertTrue("émotion $i hors 0..5", out[i] in 0f..5f)
            assertTrue("arousal hors 0..5", out[40] in 0f..5f)
            assertTrue("valence hors −2..+2", out[41] in -2f..2f)
            val z = heads.zScore(out)
            for (v in z) assertTrue("z non fini", v.isFinite())
            assertEquals("Arousal", heads.name(40))
            assertEquals("Valence", heads.name(41))
        }
    }
}
