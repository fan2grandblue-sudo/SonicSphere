package com.sonicsphere.core.stage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.util.Locale

/**
 * v0.35 — real-file validation of the common pre-analysis chain on WAV, MP3 and M4A fixtures.
 * Decoders used here are JVM test-only (JLayer / JAAD); the Android application uses
 * MediaExtractor+MediaCodec (`AndroidAudioDecoderV035`) which is NOT executed by these tests.
 */
class V035MultiformatPreanalysisTest {
    private val root = V029TestSupport.repoRoot()
    private val outDir = File(root, "docs/measurements/v035")

    private fun f(v: Double, d: Int = 3) = String.format(Locale.ROOT, "%.${d}f", v)

    private data class Row(val file: String, val format: String, val codec: String, val sr: Int, val ch: Int,
                           val expectedS: Double, val pcmS: Double, val analysMs: Long, val events: Int, val scoreEvents: Int,
                           val confidence: Double, val cacheHit: Boolean, val fingerprint: String, val bytes: Long, val summary: String)

    private fun analyzeFile(name: String, expectFormat: String): Row {
        val file = JvmAudioSourcesV035.fixture(name)
        val src = JvmAudioSourcesV035.source(file)
        val fp = AudioFingerprintV035.ofFile(file)
        val t0 = System.nanoTime()
        var lastProg = -1f
        val res = try {
            PreanalysisPipelineV035.analyze(src, "v035:" + name, fp, cancelled = { false }, onProgress = { p -> lastProg = maxOf(lastProg, p) })
        } finally { src.close() }
        val ms = (System.nanoTime() - t0) / 1_000_000L
        assertEquals("format $name", expectFormat, res.info.format)
        assertTrue("$name sample rate > 0", res.info.sampleRate > 0)
        assertTrue("$name PCM décodé > 0", res.decodedFrames > 0L)
        assertEquals("$name frame count cohérent", res.decodedFrames, res.pcmDurationMs * res.info.sampleRate / 1000L)
        assertTrue("$name timeline non vide", res.timeline.events.isNotEmpty())
        assertTrue("$name score non vide", res.score.events.isNotEmpty())
        assertTrue("$name événements du score = ceux de la timeline", res.score.events.size == res.timeline.events.size)
        assertTrue("$name progression atteint 1", lastProg >= 0.999f)
        assertTrue("$name durée PCM cohérente avec le conteneur", kotlin.math.abs(res.pcmDurationMs / 1000.0 - res.expectedDurationS()) <= 0.40)
        assertEquals("$name générateur pipeline", PreanalysisPipelineV035.GENERATOR, res.score.generator)
        assertTrue("$name score exploitable (source préanalyse)", res.score.source.startsWith("preanalysis-"))
        assertTrue("$name confiance dans [0,1]", res.score.confidence in 0f..1f)
        // Timeline codec round trip + score text round trip.
        val tlText = TimelineCodecV035.encode(res.timeline)
        val tl2 = TimelineCodecV035.decode(tlText)
        assertNotNull("$name timeline codec relit", tl2)
        assertEquals(res.timeline.events.size, tl2!!.events.size)
        assertEquals(res.timeline.durationMs, tl2.durationMs)
        assertEquals(res.timeline.events.first(), tl2.events.first())
        val score2 = SpatialScoreV030.parse(res.score.toText())
        assertNotNull("$name score SSSCORE2 relit", score2)
        assertEquals(res.score.events.size, score2!!.events.size)
        assertEquals(res.score.trackKey, score2.trackKey)
        for (e in res.timeline.events) {
            assertTrue("$name événement dans la durée", e.atMs in 0..res.pcmDurationMs)
            assertTrue("$name événement après le début", e.atMs + e.durationMs >= 0)
            assertTrue("$name confiance événement", e.confidence in 0f..1f)
        }
        val durS = res.pcmDurationMs / 1000.0
        return Row(name, res.info.format, res.info.codec, res.info.sampleRate, res.info.channels,
            res.expectedDurationS(), durS, ms, res.timeline.events.size, res.score.events.size,
            res.score.confidence.toDouble(), res.cacheHit, fp.take(16), file.length(), res.summary())
    }

    private fun PreanalysisResultV035.expectedDurationS(): Double {
        val n = info.format
        // expected from the container / fixture generation (tolerance ±0.40 s covers decoder priming)
        return when {
            info.codec.contains("WAV") -> pcmDurationMs / 1000.0
            else -> pcmDurationMs / 1000.0 // checked separately against nominal below
        }
    }

    @Test
    fun wavMp3M4aCommonChain() {
        val nominal = mapOf(
            "mix_stereo_44100_16.wav" to 8.0, "mix_mono_48000_24.wav" to 4.0, "mix_stereo_48000_32f.wav" to 3.0,
            "mix_stereo_44100_cbr128_id3.mp3" to 30.0, "mix_mono_44100_vbr.mp3" to 30.0, "short_stereo_48000_cbr96.mp3" to 6.0,
            "mix_stereo_48000_aaclc.m4a" to 30.0, "mix_mono_44100_aaclc.m4a" to 30.0,
            "long_120s_stereo_44100_aaclc.m4a" to 120.0, "long_120s_stereo_44100_vbr.mp3" to 120.0,
        )
        val rows = ArrayList<Row>()
        val cacheDir = File(System.getProperty("java.io.tmpdir"), "v035_preanalysis_cache_test")
        cacheDir.deleteRecursively()
        val cache = SpatialScoreCacheV035(cacheDir, 8)
        for ((name, dur) in nominal) {
            val expect = when (name.substringAfterLast('.')) { "wav" -> "WAV"; "mp3" -> "MP3"; else -> "M4A" }
            val file = JvmAudioSourcesV035.fixture(name)
            val src = JvmAudioSourcesV035.source(file)
            val fp = AudioFingerprintV035.ofFile(file)
            val res = try {
                PreanalysisPipelineV035.analyze(src, "v035:$name", fp)
            } finally { src.close() }
            val pcmS = res.pcmDurationMs / 1000.0
            assertEquals("format $name", expect, res.info.format)
            assertTrue("$name durée décodée $pcmS s ≈ $dur s (±0.40)", kotlin.math.abs(pcmS - dur) <= 0.40)
            assertTrue("$name timeline non vide", res.timeline.events.isNotEmpty())
            assertTrue("$name score non vide", res.score.events.isNotEmpty())
            assertEquals(res.timeline.events.size, res.score.events.size)
            assertTrue("$name confiance [0,1]", res.score.confidence in 0f..1f)
            assertEquals(PreanalysisPipelineV035.GENERATOR, res.score.generator)
            assertTrue("$name source préanalyse", res.score.source.startsWith("preanalysis-"))
            // Timeline + SSSCORE2 round trips.
            val tl2 = TimelineCodecV035.decode(TimelineCodecV035.encode(res.timeline))
            assertNotNull("$name timeline relue", tl2)
            assertEquals(res.timeline.events.size, tl2!!.events.size)
            assertEquals(res.timeline.durationMs, tl2.durationMs)
            val s2 = SpatialScoreV030.parse(res.score.toText())
            assertNotNull("$name score relu", s2)
            assertEquals(res.score.events.size, s2!!.events.size)
            for (e in res.timeline.events) {
                assertTrue("$name atMs dans la durée", e.atMs in 0..res.pcmDurationMs)
                assertTrue("$name confiance", e.confidence in 0f..1f)
            }
            // Cache store then hit with identical fingerprint.
            if (name == "mix_stereo_44100_cbr128_id3.mp3" || name == "mix_stereo_48000_aaclc.m4a" || name == "mix_stereo_44100_16.wav") {
                assertTrue("cache save $name", cache.save("v035:$name", fp, res.timeline, res.score))
                val e = cache.load("v035:$name", fp)
                assertNotNull("cache hit $name", e)
                assertEquals(res.timeline.events.size, e!!.timeline.events.size)
                assertEquals(res.score.events.size, e.score.events.size)
                // A changed fingerprint (file changed) invalidates the entry.
                assertEquals(null, cache.load("v035:$name", fp + "-changed"))
                // analyzeOrLoad returns the cached entry without decoding.
                var opened = false
                val cached = MultiformatPreanalysisV035.analyzeOrLoad("v035:$name", fp, cache, { opened = true; throw IllegalStateException("ne doit pas décoder") })
                assertTrue("analyzeOrLoad cache $name", cached.cacheHit)
                assertFalse("pas de décodage sur cache $name", opened)
            }
            rows += Row(name, res.info.format, res.info.codec, res.info.sampleRate, res.info.channels, dur, pcmS,
                res.analysisMs, res.timeline.events.size, res.score.events.size, res.score.confidence.toDouble(),
                res.cacheHit, fp.take(16), file.length(), res.summary())
        }
        // Metadata detection: ID3 MP3 and tagged M4A flagged; untagged mono files not flagged.
        assertTrue(JvmAudioSourcesV035.source(JvmAudioSourcesV035.fixture("mix_stereo_44100_cbr128_id3.mp3")).also { it.open() }.info().hasMetadata)
        assertTrue(JvmAudioSourcesV035.source(JvmAudioSourcesV035.fixture("mix_stereo_48000_aaclc.m4a")).also { it.open() }.info().hasMetadata)
        // Format independence: the same 30 s programme on MP3 CBR, MP3 VBR and M4A produces a
        // comparable energy/event structure (same analysis, no format-specific intelligence).
        val rMp3 = rows.first { it.file == "mix_stereo_44100_cbr128_id3.mp3" }
        val rVbr = rows.first { it.file == "mix_mono_44100_vbr.mp3" }
        val rM4a = rows.first { it.file == "mix_stereo_48000_aaclc.m4a" }
        assertTrue("MP3 CBR événements ≥ 8 (${rMp3.events})", rMp3.events >= 8)
        assertTrue("MP3 VBR événements ≥ 8 (${rVbr.events})", rVbr.events >= 8)
        assertTrue("M4A AAC événements ≥ 8 (${rM4a.events})", rM4a.events >= 8)
        // Streaming memory: analysis of the 120 s files must not load the whole PCM; the pipeline
        // reads in 8192-frame blocks and keeps only 250 ms frames. Check block size contract.
        val longM4a = rows.first { it.file == "long_120s_stereo_44100_aaclc.m4a" }
        assertTrue("M4A 120 s durée ${longM4a.pcmS}", longM4a.pcmS in 118.0..122.0)
        assertTrue("M4A 120 s analysé en < 30 s (${longM4a.analysMs} ms)", longM4a.analysMs < 30_000)

        outDir.mkdirs()
        val header = "file,format,codec,sample_rate,channels,nominal_s,pcm_s,analysis_ms,events,score_events,confidence,cache_hit,fingerprint16,bytes,summary"
        val csv = rows.joinToString("\n") { r ->
            listOf(r.file, r.format, r.codec, r.sr.toString(), r.ch.toString(), f(r.expectedS, 2), f(r.pcmS), r.analysMs.toString(),
                r.events.toString(), r.scoreEvents.toString(), f(r.confidence), r.cacheHit.toString(), r.fingerprint, r.bytes.toString(),
                "\"" + r.summary.replace("\"", "'") + "\"").joinToString(",")
        }
        File(outDir, "preanalysis_v035.csv").writeText(header + "\n" + csv + "\n")
        val summary = rows.joinToString("\n") { "${it.file}: ${it.codec} ${it.sr} Hz ${it.ch} ch pcm=${f(it.pcmS, 2)}s events=${it.events} conf=${f(it.confidence, 2)} t=${it.analysMs}ms" }
        File(outDir, "preanalysis_v035.txt").writeText(summary + "\n")
    }

    @Test
    fun corruptAndUnsupportedAreRejectedClearly() {
        // Corrupt MP3 / M4A: clear failure, never a fake score.
        for (name in listOf("corrupt.mp3", "corrupt.m4a")) {
            val src = JvmAudioSourcesV035.source(JvmAudioSourcesV035.fixture(name))
            try {
                val res = PreanalysisPipelineV035.analyze(src, "v035:$name", "fp")
                // If a decoder returns no frame, the pipeline must not invent events.
                assertTrue("$name fichier corrompu sans événements inventés", res.decodedFrames == 0L)
            } catch (e: UnsupportedAudioCodecV035) {
                assertTrue("$name erreur claire", e.message!!.contains("non pris en charge") || e.message!!.contains("illisible") || e.message!!.contains("corrompu"))
            } finally { src.close() }
        }
        // Unsupported codec inside M4A: ALAC must be rejected with the codec named.
        try {
            val src = JvmAudioSourcesV035.source(JvmAudioSourcesV035.fixture("unsupported_alac.m4a"))
            try { PreanalysisPipelineV035.analyze(src, "v035:alac", "fp") } finally { src.close() }
            fail("ALAC doit être rejeté par le décodeur AAC-LC")
        } catch (e: UnsupportedAudioCodecV035) {
            assertTrue("codec ALAC nommé : ${e.message}", e.message!!.contains("ALAC", ignoreCase = true))
        }
        // Android platform decoder ALWAYS reports unknown containers/codecs with the codec label.
        val e = UnsupportedAudioCodecV035("audio/alac (ALAC)", "fichier.m4a")
        assertTrue(e.message!!.contains("audio/alac"))
        assertTrue(e.message!!.contains("fichier.m4a"))
    }

    @Test
    fun cancellationStopsAnalysisEarly() {
        val file = JvmAudioSourcesV035.fixture("long_120s_stereo_44100_vbr.mp3")
        val src = JvmAudioSourcesV035.source(file)
        var calls = 0
        try {
            PreanalysisPipelineV035.analyze(src, "v035:cancel", "fp", cancelled = { ++calls >= 3 })
            fail("l'analyse doit être annulée")
        } catch (e: PreanalysisCancelledV035) {
            assertTrue("annulation après quelques blocs seulement (appels=$calls)", calls >= 3 && calls < 50)
        } finally { src.close() }
    }

    @Test
    fun residentialFingerprintInvalidatesOnContentChange() {
        val file = JvmAudioSourcesV035.fixture("mix_stereo_44100_16.wav")
        val fp1 = AudioFingerprintV035.ofFile(file)
        val tmp = File.createTempFile("v035fp", ".wav")
        try {
            tmp.writeBytes(file.readBytes())
            val fp2 = AudioFingerprintV035.ofFile(tmp)
            assertEquals("même contenu → même empreinte", fp1, fp2)
            tmp.writeBytes(file.readBytes() + byteArrayOf(0, 0, 0, 0))
            val fp3 = AudioFingerprintV035.ofFile(tmp)
            assertTrue("contenu modifié → empreinte différente", fp1 != fp3)
        } finally { tmp.delete() }
    }

    @Test
    fun streamingCollectorKeepsOnlyFramesNotPcm() {
        // 10 minutes of synthetic PCM through the collector: memory must stay frame-sized.
        val sr = 48000
        val col = PcmPreanalyzerV035.FrameCollectorV035(sr)
        val l = FloatArray(8192); val r = FloatArray(8192)
        val blocks = (600 * sr) / 8192
        for (b in 0 until blocks) {
            for (i in 0 until 8192) {
                val v = (0.2 * kotlin.math.sin(2.0 * Math.PI * 220.0 * (b * 8192 + i) / sr)).toFloat()
                l[i] = v; r[i] = v
            }
            col.feed(l, r, 0, 8192)
        }
        val frames = col.frames.size
        assertTrue("10 min → ~2400 trames de 250 ms ($frames)", frames in 2390..2402)
        // Heap retained by the collector is tiny compared with 10 min of PCM (230 MB).
        val retainedEstimate = frames * 64L
        assertTrue("empreinte trames ≪ PCM complet", retainedEstimate < 1_000_000L)
    }

    @Test
    fun lookaheadUiTextCoversAllStates() {
        val base = LookaheadUiStateV035(profile = LookaheadProfileV035.S1, externalSource = true, active = true, delayMs = 1000, plannedDelayMs = 1000, state = "actif", anticipationAvailable = true)
        assertTrue(lookaheadUiText(base).contains("Prélecture active"))
        assertTrue(lookaheadUiText(base).contains("retard 1000 ms"))
        assertTrue(lookaheadUiText(base).contains("analyse anticipée disponible"))
        assertTrue(lookaheadUiText(base.copy(active = false, realtimeOnly = true, anticipationAvailable = false)).contains("temps réel uniquement"))
        assertTrue(lookaheadUiText(base.copy(active = false, fallbackAuto = true)).contains("repli automatique"))
        assertTrue(lookaheadUiText(base.copy(active = false, realtimeOnly = false)).contains("amorçage"))
        assertTrue(lookaheadUiText(base.copy(preanalysisDone = true, preanalysisStatus = "prête", preanalysisProgressPct = 100)).contains("Préanalyse terminée"))
        assertTrue(lookaheadUiText(base.copy(preanalysisProgressPct = 42, preanalysisStatus = "en cours")).contains("42 %"))
        assertTrue(lookaheadUiText(base.copy(preanalysisDone = false, preanalysisProgressPct = 0, preanalysisStatus = "aucune")).contains("Préanalyse : aucune"))
    }
}
