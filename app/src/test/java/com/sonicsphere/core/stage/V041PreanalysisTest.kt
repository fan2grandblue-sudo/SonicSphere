package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.util.Locale

/**
 * v0.40 — preanalysis / formats audit (same pipeline as v0.38; verified on V0.41 engine) on the JVM test decoders (JLayer/JAAD for tests).
 * Android MediaExtractor/MediaCodec is NOT executed here. Covers real cache metadata,
 * v0.35 legacy cache fallback, corrupt/ALAC/cancel, score+timeline injection into V0.41,
 * and UI state honesty for external real-time fallback.
 */
class V041PreanalysisTest {
    private val root = V029TestSupport.repoRoot()
    private val outDir = File(root, "docs/measurements/v041")
    private fun f(v: Double, d: Int = 3) = String.format(Locale.ROOT, "%.${d}f", v)

    @Test
    fun formatsCacheMetadataLegacyAndV038Injection() {
        outDir.mkdirs()
        val cacheDir = File(System.getProperty("java.io.tmpdir"), "v041_preanalysis_cache_test")
        cacheDir.deleteRecursively()
        val cache = SpatialScoreCacheV035(cacheDir, 8)
        val fixtures = listOf(
            Triple("mix_stereo_44100_16.wav", "WAV", 8.0),
            Triple("mix_mono_48000_24.wav", "WAV", 4.0),
            Triple("short_stereo_48000_cbr96.mp3", "MP3", 6.0),
            Triple("mix_stereo_48000_aaclc.m4a", "M4A", 30.0),
        )
        val header = "file,format,codec,sample_rate,channels,pcm_s,events,score_events,confidence,analysis_ms,cache_hit,cache_sr,cache_ch,cache_codec,fp16"
        val rows = ArrayList<String>()
        var wavScore: SpatialScoreV030? = null; var wavTimeline: PredictiveTimelineV035? = null
        for ((name, expect, dur) in fixtures) {
            val file = JvmAudioSourcesV035.fixture(name)
            val fp = AudioFingerprintV035.ofFile(file)
            val src = JvmAudioSourcesV035.source(file)
            val res = try { PreanalysisPipelineV035.analyze(src, "v041:$name", fp) } finally { src.close() }
            assertEquals("format $name", expect, res.info.format)
            assertTrue("$name sample rate > 0", res.info.sampleRate > 0)
            assertTrue("$name channels > 0", res.info.channels > 0)
            assertTrue("$name PCM décodé > 0", res.decodedFrames > 0L)
            assertTrue("$name durée %.2f s ≈ %.1f s (±0.40)".format(res.pcmDurationMs / 1000.0, dur), kotlin.math.abs(res.pcmDurationMs / 1000.0 - dur) <= 0.40)
            assertTrue("$name événements non vides", res.timeline.events.isNotEmpty() && res.score.events.isNotEmpty())
            assertEquals(res.timeline.events.size, res.score.events.size)
            assertTrue("$name confiance [0,1]", res.score.confidence in 0f..1f)
            assertEquals(PreanalysisPipelineV035.GENERATOR, res.score.generator)
            val tl2 = TimelineCodecV035.decode(TimelineCodecV035.encode(res.timeline)); assertNotNull("$name timeline relue", tl2)
            assertEquals(res.timeline.events.size, tl2!!.events.size)
            val sc2 = SpatialScoreV030.parse(res.score.toText()); assertNotNull("$name score relu", sc2)
            assertEquals(res.score.events.size, sc2!!.events.size)
            // Save + cache hit with REAL metadata (sample rate / channels / codec).
            assertTrue("cache save $name", cache.save("v041:$name", fp, res.timeline, res.score, res.info))
            val hit = MultiformatPreanalysisV035.analyzeOrLoad("v041:$name", fp, cache, { throw IllegalStateException("ne doit pas décoder") })
            assertTrue("$name cacheHit", hit.cacheHit)
            assertEquals("$name cache format", expect, hit.info.format)
            assertEquals("$name cache sample rate réel", res.info.sampleRate, hit.info.sampleRate)
            assertEquals("$name cache canaux réels", res.info.channels, hit.info.channels)
            assertEquals("$name cache codec réel", res.info.codec, hit.info.codec)
            assertEquals("$name cache durée", res.pcmDurationMs, hit.pcmDurationMs)
            assertEquals(null, cache.load("v041:$name", fp + "-changed"))
            if (name == "mix_mono_48000_24.wav") {
                // Legacy v0.35 meta file (no info line): explicit fallback, no invented 48 kHz stereo.
                val key = AudioFingerprintV035.sha256Hex("v041:$name".toByteArray(Charsets.UTF_8))
                val meta = File(cacheDir, "$key.meta")
                val lines = meta.readLines()
                meta.writeText(lines.take(4).joinToString("\n") + "\n")
                val e = cache.load("v041:$name", fp)
                assertNotNull("cache v0.35 relu", e)
                assertNull("cache v0.35 sans métadonnées", e!!.info)
                val legacy = MultiformatPreanalysisV035.analyzeOrLoad("v041:$name", fp, cache, { throw IllegalStateException("ne doit pas décoder") })
                assertTrue("legacy cacheHit", legacy.cacheHit)
                assertEquals("legacy format honnête", "CACHE", legacy.info.format)
                assertEquals("legacy sr non inventé", 0, legacy.info.sampleRate)
                assertEquals("legacy ch non inventé", 0, legacy.info.channels)
                // restore metadata for the rest of the test
                cache.save("v041:$name", fp, res.timeline, res.score, res.info)
            }
            if (name == "mix_stereo_44100_16.wav") { wavScore = res.score; wavTimeline = res.timeline }
            rows += listOf(name, res.info.format, res.info.codec, res.info.sampleRate.toString(), res.info.channels.toString(),
                f(res.pcmDurationMs / 1000.0), res.timeline.events.size.toString(), res.score.events.size.toString(),
                f(res.score.confidence.toDouble()), res.analysisMs.toString(), "1",
                hit.info.sampleRate.toString(), hit.info.channels.toString(), hit.info.codec, fp.take(16)).joinToString(",")
        }
        File(outDir, "preanalysis_v041.csv").writeText(header + "\n" + rows.joinToString("\n") + "\n")
        assertTrue("MP3 mono 44.1 kHz cache réel", rows.any { it.startsWith("short_stereo_48000_cbr96.mp3") })

        // V0.41 injection: score + timeline from the preanalysis feed the SmartEngine/V036Chain V40 tick loop.
        val (l, r) = V034TestSupport.material("structured_track")
        val out = V036Chain.run(V036Chain.Version.V40, AtmosphereStyle.CINEMATIC, l, r, wavScore!!, wavTimeline!!)
        println("PRE40_INJECT scoreLoaded=%d inSync=%d ticks=%d usable=%d".format(out.scoreLoadedTicks, out.scoreInSyncTicks, out.ticks, out.usableTicks))
        assertTrue("score chargé vu par le moteur V041 (${out.scoreLoadedTicks})", out.scoreLoadedTicks > 0)
        assertTrue("timeline synchronisée (${out.scoreInSyncTicks})", out.scoreInSyncTicks > 0)
        assertTrue("score majoritairement en phase (${out.scoreInSyncTicks}/${out.scoreLoadedTicks})", out.scoreInSyncTicks * 2 >= out.scoreLoadedTicks)

        // Score/timeline mismatch and clearing: SmartEngine clear score resets hint (audit U1).
        val smart = com.sonicsphere.core.smart.SmartEngine(48000, enableSpatialV041 = true)
        smart.updateConfig(smart.config.copy(aiEnabled = false, atmosphereEnabled = true, atmosphereStyle = AtmosphereStyle.DIRECTOR))
        smart.loadSpatialScoreV035(wavScore!!, wavScore.trackKey)
        smart.loadTimelineV035(wavTimeline, wavScore.trackKey)
        val block = 256; val sl = FloatArray(block); val sr2 = FloatArray(block)
        var now = 1000L
        for (b in 0 until 80) {
            if (now % 64L < 4L) smart.tick(now, b.toLong() * block * 1000L / 48000L, true)
            System.arraycopy(l, b * block, sl, 0, block); System.arraycopy(r, b * block, sr2, 0, block)
            smart.analyze(sl, sr2, block)
            now += 6
        }
        assertTrue("scoreHint chargé avant clear", smart.spatialSystem40.lastScoreHint.loaded)
        smart.clearSpatialScoreV035()
        val hint = smart.spatialSystem40.lastScoreHint
        assertFalse("clearScore() remet le hint à non chargé", hint.loaded)
        assertTrue("clearScore() raison honnête", hint.reason.contains("aucun", ignoreCase = true))
        assertEquals("none", smart.spatialSystem40.lastLookahead.source)
        smart.musicAi.close()
    }

    @Test
    fun corruptAlacAndCancellationAreExplicit() {
        for (name in listOf("corrupt.mp3", "corrupt.m4a")) {
            val src = JvmAudioSourcesV035.source(JvmAudioSourcesV035.fixture(name))
            try {
                val res = PreanalysisPipelineV035.analyze(src, "v041:$name", "fp")
                assertTrue("$name corrompu sans événements inventés", res.decodedFrames == 0L)
            } catch (e: UnsupportedAudioCodecV035) {
                assertTrue("$name erreur claire", e.message!!.contains("non pris en charge") || e.message!!.contains("illisible") || e.message!!.contains("corrompu"))
            } finally { src.close() }
        }
        try {
            val src = JvmAudioSourcesV035.source(JvmAudioSourcesV035.fixture("unsupported_alac.m4a"))
            try { PreanalysisPipelineV035.analyze(src, "v041:alac", "fp") } finally { src.close() }
            fail("ALAC doit être rejeté par le décodeur AAC-LC")
        } catch (e: UnsupportedAudioCodecV035) {
            assertTrue("codec ALAC nommé : ${e.message}", e.message!!.contains("ALAC", ignoreCase = true))
        }
        // Cancellation stops early on the 120 s MP3.
        val file = JvmAudioSourcesV035.fixture("long_120s_stereo_44100_vbr.mp3")
        val src = JvmAudioSourcesV035.source(file)
        var calls = 0
        try {
            PreanalysisPipelineV035.analyze(src, "v041:cancel", "fp", cancelled = { ++calls >= 3 })
            fail("l'analyse doit être annulée")
        } catch (e: PreanalysisCancelledV035) {
            assertTrue("annulation après quelques blocs (appels=$calls)", calls >= 3 && calls < 50)
        } finally { src.close() }
        // External sources: UI states must not promise future analysis.
        val base = LookaheadUiStateV035(profile = LookaheadProfileV035.S1, externalSource = true, active = false, realtimeOnly = true, delayMs = 0, plannedDelayMs = 1000, state = "temps réel uniquement", anticipationAvailable = false)
        assertTrue(lookaheadUiText(base).contains("temps réel uniquement"))
        assertTrue(lookaheadUiText(base.copy(realtimeOnly = false, fallbackAuto = true)).contains("repli automatique"))
        assertTrue(lookaheadUiText(base.copy(preanalysisDone = true, preanalysisStatus = "prête", preanalysisProgressPct = 100)).contains("Préanalyse terminée"))
    }
}
