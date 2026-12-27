package com.sonicsphere.core.musicai

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sonicsphere.core.smart.SmartEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Instrumented test (v0.16) run on the Android emulator (API 35, x86_64) via
 * `connectedDebugAndroidTest`: proves that the APK's real ONNX model (CLAP2-M int8) and the
 * emotion42 heads run inside the Android app process (not on a PC) and measures load time,
 * inference latency and memory.
 *
 * NOTE: emulator results are NOT a Pixel 6a / Android 16 validation.
 */
@RunWith(AndroidJUnit4::class)
class Clap2AndroidInferenceTest {

    private val instr = InstrumentationRegistry.getInstrumentation()
    private val target: Context = instr.targetContext
    private val testAssets: Context = instr.context

    private fun floatsFromTestAssets(name: String, count: Int): FloatArray {
        val bytes = testAssets.assets.open(name).use { it.readBytes() }
        assertEquals("taille $name", count * 4, bytes.size)
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val out = FloatArray(count)
        bb.asFloatBuffer().get(out)
        return out
    }

    private fun rssKb(): Long = runCatching {
        val status = java.io.File("/proc/self/status").readLines()
        val line = status.firstOrNull { it.startsWith("VmRSS:") } ?: return@runCatching -1L
        line.trim().split(Regex("\\s+"))[1].toLong()
    }.getOrDefault(-1L)

    private fun nowMs(): Long = System.nanoTime() / 1_000_000L

    private fun waitFor(timeoutMs: Long, cond: () -> Boolean): Boolean {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            if (cond()) return true
            Thread.sleep(25)
        }
        return cond()
    }

    private fun cosine(a: FloatArray, b: FloatArray): Float {
        var dot = 0.0; var na = 0.0; var nb = 0.0
        for (i in a.indices) { dot += a[i].toDouble() * b[i]; na += a[i].toDouble() * a[i]; nb += b[i].toDouble() * b[i] }
        return (dot / sqrt(na * nb)).toFloat()
    }

    @Test
    fun realOnnxInferenceMatchesPcReferenceAndMeasuresPerformance() {
        assertTrue("asset modèle présent", target.assets.openFd("models/clap2m_audio_10s_int8.onnx").use { it.declaredLength == 68_614_608L })
        assertTrue("asset têtes présent", target.assets.open("models/emotion42_heads_int8.bin").use { it.read() >= 0 })
        val rssBefore = rssKb()
        val engine = Clap2EmotionEngine(target, threads = 2)
        assertTrue(engine.available)
        try {
            val inputA = floatsFromTestAssets("musicai/ref_electronic_48k_mono48k.f32", Clap2Frontend.WINDOW_SAMPLES)
            val refEmbA = floatsFromTestAssets("musicai/ref_electronic_48k_embedding.f32", 640)
            val refHeadsA = floatsFromTestAssets("musicai/ref_electronic_48k_heads.f32", 42)

            // Cold run: includes model load (68.6 MB mmap + ONNX session) + front-end + inference.
            val t0 = System.nanoTime()
            val embA = engine.encode(inputA)
            val rawA = engine.predict(inputA)
            val coldMs = (System.nanoTime() - t0) / 1_000_000f
            assertTrue(engine.isLoaded)
            val rssAfterLoad = rssKb()

            val cosA = cosine(embA, refEmbA)
            var norm = 0f; for (v in embA) norm += v * v
            norm = sqrt(norm)
            var maxHeadDiff = 0f
            for (h in 0 until 42) maxHeadDiff = maxOf(maxHeadDiff, abs(rawA[h] - refHeadsA[h]))
            println("CLAP2_ANDROID electronic cos=$cosA embNorm=$norm maxHeadDiff=$maxHeadDiff coldMs=$coldMs rssBeforeKb=$rssBefore rssAfterLoadKb=$rssAfterLoad runtime=${engine.runtimeInfo}")
            assertTrue("cos embedding Android/PC $cosA < 0,995", cosA >= 0.995f)
            assertTrue("écart têtes Android/PC $maxHeadDiff > 0,05", maxHeadDiff <= 0.05f)
            for (i in 0 until 40) assertTrue("émotion $i hors 0..5", rawA[i] in 0f..5f)
            assertTrue("arousal hors 0..5", rawA[40] in 0f..5f)
            assertTrue("valence hors −2..+2", rawA[41] in -2f..2f)
            assertTrue("runtime attendu ONNX Runtime : ${engine.runtimeInfo}", engine.runtimeInfo.contains("ONNX Runtime"))

            // Warm runs: front-end + ONNX inference + heads (5 measures per clip).
            val inputB = floatsFromTestAssets("musicai/ref_dynamic_48k_mono48k.f32", Clap2Frontend.WINDOW_SAMPLES)
            val refHeadsB = floatsFromTestAssets("musicai/ref_dynamic_48k_heads.f32", 42)
            val warmA = ArrayList<Float>(); val warmB = ArrayList<Float>()
            for (r in 0 until 5) {
                var t = System.nanoTime(); engine.predict(inputA); warmA.add((System.nanoTime() - t) / 1_000_000f)
                t = System.nanoTime(); engine.predict(inputB); warmB.add((System.nanoTime() - t) / 1_000_000f)
            }
            warmA.sort(); warmB.sort()
            val rawB = engine.predict(inputB)
            var maxHeadDiffB = 0f
            for (h in 0 until 42) maxHeadDiffB = maxOf(maxHeadDiffB, abs(rawB[h] - refHeadsB[h]))
            val rssAfterRuns = rssKb()
            println("CLAP2_ANDROID warm electronic medianMs=${warmA[2]} minMs=${warmA[0]} maxMs=${warmA[4]} ; dynamic medianMs=${warmB[2]} minMs=${warmB[0]} maxMs=${warmB[4]} ; maxHeadDiffDynamic=$maxHeadDiffB ; rssAfterRunsKb=$rssAfterRuns ; valenceA=${rawA[41]} arousalA=${rawA[40]} valenceB=${rawB[41]} arousalB=${rawB[40]}")
            assertTrue("latence chaude médiane anormale : ${warmA[2]}", warmA[2] in 10f..15_000f)
            assertTrue("écart têtes dynamic Android/PC $maxHeadDiffB > 0,05", maxHeadDiffB <= 0.05f)
            // Both test clips give different predictions (the model reacts to the signal).
            assertTrue("les deux extraits doivent différer", abs(rawA[41] - rawB[41]) + abs(rawA[40] - rawB[40]) > 0.1f)

            // Reset drops the native session and the next call reloads it (recovery path).
            engine.reset()
            assertFalse(engine.isLoaded)
            val rawReload = engine.predict(inputA)
            var maxReloadDiff = 0f
            for (h in 0 until 42) maxReloadDiff = maxOf(maxReloadDiff, abs(rawReload[h] - rawA[h]))
            assertEquals("même entrée => même sortie après rechargement", 0f, maxReloadDiff, 1e-5f)
            assertTrue(engine.isLoaded)
        } finally {
            engine.close()
            assertFalse(engine.isLoaded)
        }
    }


    @Test
    fun analyzerPipelineRunsRealInferenceAsynchronously() {
        val engine = Clap2EmotionEngine(target, threads = 2)
        val analyzer = MusicAiAnalyzer(cacheTtlMs = 60_000L)
        analyzer.attach(engine)
        assertEquals(MusicAiState.READY, analyzer.state)
        try {
            val inputA = floatsFromTestAssets("musicai/ref_electronic_48k_mono48k.f32", Clap2Frontend.WINDOW_SAMPLES)
            val inputB = floatsFromTestAssets("musicai/ref_dynamic_48k_mono48k.f32", Clap2Frontend.WINDOW_SAMPLES)
            // Silence / clipping is skipped: no inference is launched (state stays READY, no result).
            analyzer.submit(1_000_000L, enabled = true, economy = false, signalOk = false, quality = 0f, skipReason = "silence test") { inputA }
            Thread.sleep(100)
            assertNull(analyzer.latest)
            assertEquals(MusicAiState.READY, analyzer.state)
            assertEquals(0, analyzer.snapshot(1_000_000L).submissions)

            // Submission returns immediately (non-blocking); the worker loads the model and infers.
            val t0 = System.nanoTime()
            analyzer.submit(1_010_000L, enabled = true, economy = false, signalOk = true, quality = 0.9f) { inputA }
            val submitMs = (System.nanoTime() - t0) / 1_000_000f
            assertTrue("submit doit être non bloquant ($submitMs ms)", submitMs < 50f)
            assertTrue("état chargement/occupé", analyzer.state == MusicAiState.LOADING || analyzer.state == MusicAiState.BUSY || analyzer.state == MusicAiState.READY)
            assertTrue("inférence 1 non terminée", waitFor(60_000) { analyzer.state == MusicAiState.READY && analyzer.latest != null })
            val r1 = analyzer.latest!!
            assertTrue(r1.valid)
            assertEquals(1, r1.windows)
            assertTrue(r1.valence in 0f..1f && r1.arousal in 0f..1f)
            assertEquals(40, r1.moods.size)

            // Second window (dynamic clip): EMA fusion + transition detection on real predictions.
            analyzer.submit(1_020_000L, enabled = true, economy = false, signalOk = true, quality = 0.9f) { inputB }
            assertTrue("inférence 2 non terminée", waitFor(60_000) { analyzer.latest?.windows == 2 })
            val r2 = analyzer.latest!!
            assertEquals(40, r2.moods.size)
            assertTrue(r2.confidence in 0f..1f)
            assertTrue(r2.confidence + r2.uncertainty <= 1.0001f)
            val snap = analyzer.snapshot(1_020_000L)
            assertEquals(2, snap.successes)
            assertEquals(2, snap.history.size)
            assertTrue(snap.lastLatencyMs > 0f)
            println("CLAP2_ANDROID analyzer submitMs=$submitMs r1(V=${r1.valenceRaw} A=${r1.arousalRaw} top=${r1.moods.take(3).map { it.name + "=" + it.raw }} conf=${r1.confidence} mood=${r1.dominantMood} lat=${r1.latencyMs}) r2(V=${r2.valenceRaw} A=${r2.arousalRaw} top=${r2.moods.take(3).map { it.name + "=" + it.raw }} conf=${r2.confidence} mood=${r2.dominantMood} transition=${r2.transition} change=${r2.change} lat=${r2.latencyMs})")

            // Freshness TTL respected; stale result is never presented as fresh.
            assertNotNull(analyzer.fresh(1_020_000L))
            assertNull(analyzer.fresh(1_020_000L + 60_001L))
        } finally {
            analyzer.close()
            assertEquals(MusicAiState.CLOSED, analyzer.state)
        }
    }

    @Test
    fun smartEnginePathUsesRealInferenceThroughThe10sAudioRing() {
        val engine = SmartEngine(48000)
        engine.musicAi.attach(Clap2EmotionEngine(target, threads = 2))
        try {
            val clip = floatsFromTestAssets("musicai/ref_electronic_48k_mono48k.f32", Clap2Frontend.WINDOW_SAMPLES)
            // Feed 10.5 s of audio (the 6 s clip repeated to fill the 10 s ring with valid music) block by block.
            val block = 256
            val l = FloatArray(block); val r = FloatArray(block)
            val total = 48000 * 21 / 2   // 504 000 samples = 10.5 s
            var written = 0
            while (written < total) {
                for (i in 0 until block) {
                    val v = clip[(written + i) % 360_000]   // 7.5 s of the clip (loop inside musical part)
                    l[i] = v; r[i] = v
                }
                engine.analyze(l, r, block)
                written += block
            }
            assertTrue(engine.musicAiWindowReady)
            val t0 = nowMs()
            engine.tick(t0)
            val decided = waitFor(90_000) { engine.musicAi.state == MusicAiState.READY && engine.musicAi.latest != null }
            println("CLAP2_ANDROID smartEngine state=${engine.musicAi.state} latest=${engine.musicAi.latest?.valenceRaw}/${engine.musicAi.latest?.arousalRaw} err=${engine.musicAi.snapshot(nowMs()).lastError}")
            assertTrue("inférence réelle via SmartEngine non terminée", decided)
            val d0 = engine.tick(t0 + 1_000L)
            val em = d0.emotion
            assertNotNull("SmartDecision.emotion doit être renseigné par l'inférence réelle", em)
            assertEquals(40, em!!.moods.size)
            assertNotNull(d0.atmospherePlan)
            assertFalse(d0.atmospherePlan!!.appliedToAudio)
            assertTrue("modèle affiché : ${d0.artistic.estimator}", d0.artistic.estimator.contains("CLAP2-M + emotion42"))
            println("CLAP2_ANDROID smartDecision emotion(V=${em.valenceRaw} A=${em.arousalRaw} mood=${em.dominantMood} conf=${em.confidence}) top=${em.moods.take(3).map { it.name + "=" + it.raw }} plan=${d0.atmospherePlan!!.phase}/${d0.atmospherePlan!!.targets} artisticEstimator=${d0.artistic.estimator} layers=${d0.artistic.layers.map { it.id }}")
        } finally {
            engine.musicAi.close()
        }
    }
}
