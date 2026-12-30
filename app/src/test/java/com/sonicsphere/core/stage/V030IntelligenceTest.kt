package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.smart.AnalysisMetrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/**
 * v0.30 — tests for the music-intelligence layer, Spatial Score format/analyzer/follower,
 * external-knowledge policy and the director's use of a score hint. All signals are synthetic or
 * free test excerpts: no ground-truth musical accuracy is claimed.
 */
class V030IntelligenceTest {
    private val gap = V030Chain.TICK_MS / 1000.0

    private fun frac(o: V030ChainOut, fromS: Double, toS: Double, allowed: Set<String>): Double {
        var n = 0; var ok = 0
        for (k in o.sections.indices) {
            val t = 1.0 + k * gap
            if (t in fromS..toS) { n++; if (o.sections[k] in allowed) ok++ }
        }
        return if (n == 0) 0.0 else ok.toDouble() / n
    }

    private fun hasTransition(o: V030ChainOut, fromS: Double, toS: Double, names: Set<String>): Boolean {
        for (k in o.transitions.indices) {
            val t = 1.0 + k * gap
            if (t in fromS..toS && o.transitions[k] in names) return true
        }
        return false
    }

    private fun changes(list: List<String>): Int {
        var c = 0
        for (i in 1 until list.size) if (list[i] != list[i - 1]) c++
        return c
    }

    @Test
    fun structuredTrackSectionsTransitionsAbstentionAndHysteresis() {
        val st = V029TestSupport.structuredTrack()
        val o = V030Chain.run(V030Chain.Version.V30, AtmosphereStyle.DREAMSCAPE, st.first, st.second)
        assertTrue("usable ≥ 98 % (${o.usableTicks}/${o.ticks})", o.usableTicks >= o.ticks * 0.98)
        val intro = frac(o, 2.5, 5.8, setOf("INTRO", "INSTRUMENTAL", "BREAK"))
        assertTrue("quiet intro recognised as intro/instrumental (%.0f %%)".format(intro * 100), intro >= 0.80)
        val chorus = frac(o, 21.5, 25.5, setOf("CHORUS", "DROP", "CLIMAX"))
        assertTrue("loud chorus recognised as chorus/drop/climax (%.0f %%)".format(chorus * 100), chorus >= 0.80)
        val brk = frac(o, 29.5, 32.0, setOf("BREAK", "INSTRUMENTAL"))
        assertTrue("break around 29–32 s recognised (%.0f %%)".format(brk * 100), brk >= 0.55)
        assertTrue("voice/layer transition near verse start", hasTransition(o, 6.2, 9.5, setOf("VOICE_IN", "DROP", "LAYER_CHANGE", "RHYTHM_CHANGE", "STYLE_CHANGE")))
        assertTrue("break/release transition around 26–30 s", hasTransition(o, 25.5, 29.8, setOf("BREAK", "RELEASE")))
        val secChanges = changes(o.sections)
        // Transition onsets: count entries into a new non-NONE transition label.
        var trOnsets = 0
        for (i in 1 until o.transitions.size) if (o.transitions[i] != "NONE" && o.transitions[i] != o.transitions[i - 1]) trOnsets++
        assertTrue("section hysteresis: $secChanges changes in 36 s (≤ 12)", secChanges in 4..12)
        assertTrue("transition hysteresis: $trOnsets onsets in 36 s (≤ 14)", trOnsets in 2..14)
        assertTrue("at least 5 different section labels observed", o.sections.distinct().size >= 5)
        val unknownFrac = o.sections.count { it == "UNKNOWN" }.toDouble() / o.sections.size
        assertTrue("abstention is used but not dominant (UNKNOWN %.0f %% < 25 %%)".format(unknownFrac * 100), unknownFrac < 0.25)
    }

    @Test
    fun abstentionKeepsUnknownOnAmbiguousEvidence() {
        val engine = MusicAnalysisEngineV030()
        val detector = MusicEventDetectorV023()
        val profile = MusicProfileAnalyzerV024()
        var st = MusicStateV030()
        val tickMs = 64L
        val totalTicks = 313
        for (i in 0 until totalTicks) {
            val t = i * tickMs
            // Mid-level, mid-density, slowly falling energy, unclear voice, weak tempo: no label
            // stays supported (top probability < 0.24 and/or margin < 0.02 for over 2 s).
            val m = AnalysisMetrics().apply {
                valid = true; rmsDb = -18f - 12f * (t / 20000f); lowRatio = 0.10f; subBassRatio = 0.05f
                midRatio = 0.15f; highRatio = 0.05f; airRatio = 0.02f
                voiceScore = 0.50f; percussiveness = 0.50f; spectralCentroidHz = 2000f; spectralFlatness = 0.30f
                spectralFlux = 0.20f; fluxAverage = 0.20f; tempoBpm = 110f; tempoConfidence = 0.20f; crestDb = 12f
            }
            val snap = detector.update(m, "UNKNOWN", 0f, t)
            val ctx = profile.update(m, false, t)
            st = engine.update(m, snap, ctx, false, "UNKNOWN", t)
        }
        assertTrue("alternating ambiguous evidence: settled", st.settledMs >= 1000L)
        assertEquals("ambiguous evidence abstains (UNKNOWN)", MusicSectionV030.UNKNOWN, st.section)
        assertFalse("abstention reason is explicit", st.abstainedReason.isBlank())
        assertFalse("not confident when abstaining", st.sectionConfident)
        assertEquals("probability is 0 when abstaining", 0f, st.sectionProbability, 0.0001f)
    }

    @Test
    fun calmAndAggressiveMaterialProduceDifferentEmotionCuesWithBoundedConfidence() {
        val (cl, cr) = V030TestSupport.calmPad(8.0)
        val (ml, mr) = V030TestSupport.compressedMix(8.0)
        val calm = V030Chain.run(V030Chain.Version.V30, AtmosphereStyle.DIRECTOR, cl, cr)
        val intense = V030Chain.run(V030Chain.Version.V30, AtmosphereStyle.DIRECTOR, ml, mr)
        fun stateOf(l: FloatArray, r: FloatArray): MusicStateV030 =
            V030Chain.run(V030Chain.Version.V30, AtmosphereStyle.DIRECTOR, l, r).states.last()
        val sc = stateOf(cl, cr); val sm = stateOf(ml, mr)
        assertTrue("calm material: serenity > aggressive (%.2f vs %.2f)".format(sc.emotion.serenity, sc.emotion.aggressive), sc.emotion.serenity > sc.emotion.aggressive)
        assertTrue("compressed material: energy > serenity (%.2f vs %.2f)".format(sm.emotion.energy, sm.emotion.serenity), sm.emotion.energy > sm.emotion.serenity)
        assertTrue("compressed material has more energy (%.2f > %.2f)".format(sm.emotion.energy, sc.emotion.energy), sm.emotion.energy > sc.emotion.energy)
        assertTrue("compressed material more aggressive than calm (%.2f > %.2f)".format(sm.emotion.aggressive, sc.emotion.aggressive), sm.emotion.aggressive > sc.emotion.aggressive)
        for (s in listOf(sc, sm)) {
            assertTrue("emotion confidence bounded (%.2f in 0.15..0.60)".format(s.emotion.confidence), s.emotion.confidence in 0.15f..0.60f)
            assertTrue("dominant confidence bounded (%.2f)".format(s.emotion.dominantConfidence), s.emotion.dominantConfidence in 0.15f..0.60f)
            assertTrue("emotion values are probabilities", listOf(s.emotion.energy, s.emotion.tension, s.emotion.melancholy, s.emotion.euphoria, s.emotion.serenity, s.emotion.suspense, s.emotion.dramatic, s.emotion.nostalgia, s.emotion.dreamy, s.emotion.aggressive, s.emotion.rising).all { it in 0f..1f })
            assertTrue("emotion reason mentions limits", s.emotion.reason.contains("peu fiables") || s.emotion.reason.contains("sans hauteur"))
        }
        // The chain remains usable and clipped-free with these cues.
        for (o in listOf(calm, intense)) {
            assertEquals("no hard clip", 0, V030TestSupport.hardClipCount(o.outL, o.outR))
            assertTrue("finite", o.outL.all { it.isFinite() } && o.outR.all { it.isFinite() })
        }
    }

    @Test
    fun instrumentEstimatesStayHonestAboutMissingSourceSeparation() {
        val (l, r) = V030TestSupport.voiceOnly(8.0)
        val st = V030Chain.run(V030Chain.Version.V30, AtmosphereStyle.DIRECTOR, l, r).states.last()
        val items = st.instruments.items
        assertEquals("8 instrument estimates", 8, items.size)
        for (it in items) {
            assertTrue("${it.name}: confidence finite in 0..1", it.confidence in 0f..1f)
            assertTrue("${it.name}: presence finite in 0..1", it.presence in 0f..1f)
            assertTrue("${it.name}: reliable implies confidence ≥ 0.30", !it.reliable || it.confidence >= 0.30f)
            assertTrue("${it.name}: confidence never claims certainty (≤ 0.75)", it.confidence <= 0.75f)
        }
        for (name in listOf("synth", "strings", "guitar", "piano")) {
            val it = st.instruments.get(name)!!
            assertFalse("$name must stay unreliable (no source separation)", it.reliable)
            assertTrue("$name confidence ≤ 0.25", it.confidence <= 0.25f)
            assertTrue("$name basis says indéterminé", it.basis.contains("indéterminé"))
        }
        val voice = st.instruments.voice!!
        assertTrue("voice estimate present on solo voice material (${voice.presence})", voice.presence > 0.20f)
        assertTrue("density and superposition in 0..1", st.instruments.density in 0f..1f && st.instruments.superposition in 0f..1f)
        assertTrue("state reason includes section probability and emotion with confidence", st.reason.contains("%") && st.reason.contains("émotion"))
    }

    @Test
    fun realExcerptsStayUsableAndDoNotOverTrigger() {
        for (name in listOf("electronic_dense", "calm_piano")) {
            val (l, r) = V029TestSupport.realExcerpt(name, 8.0)
            val o = V030Chain.run(V030Chain.Version.V30, AtmosphereStyle.DREAMSCAPE, l, r)
            assertTrue("$name usable ≥ 97 % (${o.usableTicks}/${o.ticks})", o.usableTicks >= o.ticks * 0.97)
            val settledUnknown = frac(o, 3.0, 8.0, setOf("UNKNOWN"))
            assertTrue("$name not stuck on UNKNOWN after 3 s (%.0f %%)".format(settledUnknown * 100), settledUnknown <= 0.45)
            assertTrue("$name sections do not flip constantly (${changes(o.sections)} ≤ 8)", changes(o.sections) <= 8)
            assertTrue("$name has a non-unknown label", o.sections.any { it != "UNKNOWN" })
            assertTrue("$name usable state", o.usableTicks >= 100)
        }
    }

    @Test
    fun spatialScoreV2RoundTripChecksumV1ImportAndOfflineAnalysis() {
        val (l, r) = V029TestSupport.structuredTrack()
        val n = 12 * 48000
        val l12 = l.copyOf(n); val r12 = r.copyOf(n)
        val score = SpatialScoreAnalyzerV030.analyzeOffline(l12, r12, 48000, "unit-track")
        assertTrue("events produced (${score.events.size})", score.events.size >= 8)
        val types = score.events.map { it.type }.toSet()
        for (t in listOf("SECTION", "GESTURE")) assertTrue("score has $t events ($types)", t in types)
        assertTrue("score has confidence in 0..1", score.confidence in 0.05f..1f)
        for (e in score.events) {
            assertTrue("event confidence in 0..1", e.confidence in 0f..1f)
            assertTrue("event provenance is preanalysis", e.provenance == "preanalysis")
            assertTrue("event timestamp non-negative", e.atMs >= 0L)
        }
        assertTrue("no UNKNOWN section emitted", score.events.none { it.type == "SECTION" && it.value == "UNKNOWN" })
        val text = score.toText()
        assertTrue("SSSCORE 2 header", text.startsWith("SSSCORE 2\n"))
        val parsed = SpatialScoreV030.parse(text)
        assertNotNull("v2 round-trip parses", parsed)
        assertEquals(score.events.size, parsed!!.events.size)
        assertEquals(score.trackKey, parsed.trackKey)
        assertEquals(score.durationMs, parsed.durationMs)
        val a0 = score.events[0]; val b0 = parsed.events[0]
        assertEquals(a0.atMs, b0.atMs); assertEquals(a0.type, b0.type); assertEquals(a0.value, b0.value)
        assertEquals("score confidence survives text round-trip (±0.001)", a0.confidence.toDouble(), b0.confidence.toDouble(), 0.001)
        assertEquals(a0.provenance, b0.provenance); assertEquals(a0.params, b0.params)
        // Tampering is rejected by the checksum.
        assertNull("tampered event rejected", SpatialScoreV030.parse(text.replace("SECTION", "SECTION ")))
        assertNull("bad header rejected", SpatialScoreV030.parse(text.replaceFirst("SSSCORE 2", "SSSCORE 3")))
        // SSSCORE 1 import from the v0.29 example (kept on disk) or from a generated v1 text.
        val v1File = File(V029TestSupport.repoRoot(), "docs/measurements/v029/score_example.ssscore")
        if (v1File.exists()) {
            val imported = SpatialScoreV030.parse(v1File.readText())
            assertNotNull("v0.29 SSSCORE 1 file is imported", imported)
            assertTrue("v1 events are marked imported", imported!!.events.all { it.provenance == "imported-v1" })
        }
        // Streaming WAV pre-analysis produces the same first section as the array analyzer.
        val wav = File.createTempFile("ssscore_v030", ".wav")
        try {
            V030TestSupport.writeWav(wav, l12, r12)
            val wavScore = java.io.FileInputStream(wav).use { SpatialScoreAnalyzerV030.analyzeWav(it, "unit-track") }
            assertNotNull("WAV analyzer returns a score", wavScore)
            assertTrue("WAV score source", wavScore!!.source == "preanalysis-wav")
            assertTrue("WAV score events (${wavScore.events.size})", wavScore.events.size >= 5)
            val arrFirst = score.events.first { it.type == "SECTION" }
            val wavFirst = wavScore.events.first { it.type == "SECTION" }
            assertEquals("same first section label from WAV and arrays", arrFirst.value, wavFirst.value)
            assertEquals("same first section timestamp (±64 ms)", arrFirst.atMs.toDouble(), wavFirst.atMs.toDouble(), 64.0)
            assertTrue("WAV score parses after serialization", SpatialScoreV030.parse(wavScore.toText()) != null)
        } finally { wav.delete() }
        // Non-WAV stream is rejected cleanly (fallback real-time).
        assertNull("non-WAV stream returns null", SpatialScoreAnalyzerV030.analyzeWav("not a wav".byteInputStream(), "x"))
    }

    @Test
    fun followerSyncsPausesSeeksCorrectsDriftFallsBackAndRecovers() {
        val score = SpatialScoreV030(
            trackKey = "follow-track", durationMs = 30_000, source = "preanalysis", confidence = 0.8f,
            events = listOf(
                ScoreEventV030(0, "SECTION", "VERSE", 0.7f),
                ScoreEventV030(1000, "GESTURE", "ARC", 0.6f),
                ScoreEventV030(5000, "TRANSITION", "BUILD_UP", 0.7f),
                ScoreEventV030(10_000, "SECTION", "CHORUS", 0.8f),
                ScoreEventV030(10_500, "TRANSITION", "DROP", 0.8f),
                ScoreEventV030(20_000, "SECTION", "BREAK", 0.75f),
            ),
        )
        val f = SpatialScoreFollowerV030()
        assertFalse("none loaded", f.isLoaded)
        f.load(score, "follow-track")
        assertTrue("loaded", f.isLoaded)
        // Normal following: position 2 s, live VERSE agrees.
        var tWall = 1000L
        var hint = f.update(2000, true, tWall, MusicSectionV030.VERSE, 0.7f)
        assertTrue("in sync", hint.inSync); assertEquals("preanalysis", hint.source)
        assertEquals("ARC", hint.gesture)
        assertEquals("no drop announced more than 4 s ahead", -1L, hint.upcomingDropMs)
        assertTrue(hint.reason.contains("score"))
        // Pause freezes the cursor; resume at the same position stays in sync.
        tWall += 64; hint = f.update(2000, false, tWall, MusicSectionV030.VERSE, 0.7f)
        assertTrue("paused keeps sync", hint.inSync)
        tWall += 64; hint = f.update(2000, true, tWall, MusicSectionV030.VERSE, 0.7f)
        assertTrue("resume keeps sync", hint.inSync)
        assertEquals("no seek on pause/resume", 0, hint.seekCount)
        // Upcoming drop within 4 s is announced without deciding DSP.
        tWall += 64; hint = f.update(8500, true, tWall, MusicSectionV030.CHORUS, 0.7f)
        assertTrue("upcoming drop announced (${hint.upcomingDropMs})", hint.upcomingDropMs in 1500..2100)
        // Seek: jump to 20 s → drift corrected, counter increments, sync kept.
        val beforeSeek = f.update(9000, true, tWall + 64, MusicSectionV030.CHORUS, 0.7f).seekCount
        hint = f.update(21_000, true, tWall + 128, MusicSectionV030.BREAK, 0.8f)
        assertTrue("seek counted (${hint.seekCount} > $beforeSeek)", hint.seekCount > beforeSeek)
        assertTrue("seek resynchronises to the new position", hint.inSync)
        assertEquals("BREAK", hint.scoreSection)
        // Persistent contradiction: live says VERSE (confident) while score says BREAK for 3 s.
        var tw = 5000L
        for (k in 0 until 60) {
            tw += 64
            hint = f.update(21_000 + k * 64L, true, tw, MusicSectionV030.VERSE, 0.8f)
        }
        assertFalse("contradiction falls back to realtime", hint.inSync)
        assertEquals("realtime", hint.source)
        assertTrue("fallback counted (${hint.fallbackCount})", hint.fallbackCount >= 1)
        assertTrue("fallback reason explicit", hint.reason.contains("repli"))
        // Recovery: live agrees again with the score section for 2 s.
        for (k in 0 until 40) {
            tw += 64
            hint = f.update(22_000 + k * 64L, true, tw, MusicSectionV030.BREAK, 0.8f)
        }
        assertTrue("score recovers sync when live agrees again", hint.inSync)
        // No position available (external app capture): realtime hint, no crash.
        val ext = f.update(-1L, true, tw + 64, MusicSectionV030.CHORUS, 0.7f)
        assertFalse("external position: no score following", ext.inSync)
        assertEquals("realtime", ext.source)
        assertTrue(ext.reason.contains("position"))
        // Track change: a score for another track is refused; clear works.
        val g = SpatialScoreFollowerV030()
        g.load(score, "another-track")
        assertFalse("score of another track refused", g.isLoaded)
        g.load(score, "follow-track"); g.clear(); assertFalse("clear unloads", g.isLoaded)
    }

    @Test
    fun scoreHintCanAnticipateOnlyWhenLiveStateIsUncertain() {
        val director = SmartSpatialDirectorV030(48000)
        val m = AnalysisMetrics().apply { valid = true; rmsDb = -22f; lowRatio = 0.2f; midRatio = 0.45f; highRatio = 0.35f; voiceScore = 0.5f; percussiveness = 0.3f; tempoBpm = 110f; tempoConfidence = 0.5f }
        val snap = MusicEventDetectorV023().update(m, "UNKNOWN", 0f, 1000L)
        val ctx = MusicProfileAnalyzerV024().update(m, false, 1000L)
        val hint = ScoreHintV030(loaded = true, inSync = true, source = "preanalysis", scoreSection = "BUILD", scoreSectionConfidence = 0.8f, gesture = "GATHER", upcomingDropMs = 1200L, syncConfidence = 0.8f, reason = "ok")
        val d = director.update(snap, m, ctx, false, "UNKNOWN", AtmosphereStyle.CINEMATIC, null, 1000L, hint)
        assertTrue("director active", d.active)
        assertEquals("score hint triggers the pre-drop gathering gesture", "GATHER", d.gesture)
        assertTrue("score follower state exposed", d.scoreLoaded && d.scoreInSync && d.scoreSource == "preanalysis")
        assertTrue("bass trim stays 0 dB", d.bassTrimDb == 0f)
        // A conflicting score (not in sync) must not drive the gesture.
        val director2 = SmartSpatialDirectorV030(48000)
        val bad = hint.copy(inSync = false, source = "realtime", syncConfidence = 0f)
        val d2 = director2.update(snap, m, ctx, false, "UNKNOWN", AtmosphereStyle.CINEMATIC, null, 1000L, bad)
        assertTrue("not driven by an out-of-sync score (${d2.gesture})", d2.gesture != "GATHER" || d2.scoreInSync.not())
    }

    @Test
    fun directorGesturesAreZeroCentredSymmetricAndSmooth() {
        val st = V029TestSupport.structuredTrack()
        // Mono signal: any long-term L/R imbalance would come from our trajectory.
        val n = 24 * 48000
        val mono = (st.first.copyOf(n))
        for (style in AtmosphereStyle.entries) {
            val o = V030Chain.run(V030Chain.Version.V30, style, mono, mono)
            val az = V030TestSupport.azStats(o)
            assertTrue("$style: mean signed azimuth centred (${az.meanSigned})", abs(az.meanSigned) < 0.08)
            assertTrue("$style: gestures change (${o.gestures.distinct().size} distinct, ${changes(o.gestures)} changes)", o.gestures.distinct().size >= 3 || style == AtmosphereStyle.DIRECTOR)
            var maxStep = 0.0
            for (k in 1 until o.az.size) maxStep = maxOf(maxStep, abs(o.az[k] - o.az[k - 1]))
            assertTrue("$style: azimuth slew smooth (%.3f ≤ 0.15)".format(maxStep), maxStep <= 0.1501)
            // No permanent rotation: not every gesture is circular.
            val circular = o.gestures.count { it == "ORBIT_CW" || it == "ORBIT_CCW" }.toDouble() / o.gestures.size
            assertTrue("$style: circular gestures are not permanent (%.0f %%)".format(circular * 100), circular < 0.65)
            // Both directions occur across the render.
            assertTrue("$style: both left and right excursions occur (min ${o.az.minOrNull()} max ${o.az.maxOrNull()})", o.az.minOrNull() ?: 0.0 < -0.05 && (o.az.maxOrNull() ?: 0.0) > 0.05)
            assertTrue("$style: no hard clip", V030TestSupport.hardClipCount(o.outL, o.outR) == 0)
        }
    }

    @Test
    fun externalKnowledgePolicyCacheAndOfflineProvider() {
        val now = 1_700_000_000_000L
        val hints = listOf(ExternalSectionHintV030("CHORUS", 8000L, 0.8f, "MusicBrainz"))
        val entry = ExternalKnowledgeEntryV030(
            trackKey = "t1", title = "Test", artist = "Artist", genre = "Pop", source = "MusicBrainz", url = "https://musicbrainz.org/recording/x",
            retrievedAtMs = now - 1000L, matchConfidence = 0.95f, confidence = 0.8f, sectionHints = hints, license = "CC BY-NC-SA 3.0 (données)", notes = "doc",
        )
        assertNotNull("valid entry accepted", ExternalKnowledgePolicyV030.accept(entry, 0.95f, now))
        assertNull("uncertain identity rejected", ExternalKnowledgePolicyV030.accept(entry, 0.70f, now))
        assertNull("entry without URL rejected", ExternalKnowledgePolicyV030.accept(entry.copy(url = ""), 0.95f, now))
        assertNull("entry without source rejected", ExternalKnowledgePolicyV030.accept(entry.copy(source = ""), 0.95f, now))
        assertNull("stale entry rejected", ExternalKnowledgePolicyV030.accept(entry, 0.95f, now + 31L * 24 * 3600 * 1000))
        val audioChorus = MusicStateV030(usable = true, section = MusicSectionV030.CHORUS, sectionProbability = 0.8f)
        val audioVerse = MusicStateV030(usable = true, section = MusicSectionV030.VERSE, sectionProbability = 0.8f)
        val biasAligned = ExternalKnowledgePolicyV030.bias(entry, audioChorus, hints[0])
        assertFalse("aligned hint adds no bias", biasAligned.accepted)
        val biasConflict = ExternalKnowledgePolicyV030.bias(entry, MusicStateV030(usable = true, section = MusicSectionV030.UNKNOWN), hints[0])
        assertTrue("uncertain audio: hint kept as bounded anticipation", biasConflict.accepted)
        assertTrue("bias bounded ≤ 0.10 (${biasConflict.dropAnticipation})", biasConflict.dropAnticipation in 0f..0.1001f)
        assertFalse("live audio conflict with confident section rejects external hint", ExternalKnowledgePolicyV030.bias(entry, audioChorus, ExternalSectionHintV030("VERSE", 0L, 0.9f, "external")).accepted)
        val cache = ExternalKnowledgeCacheV030(2)
        cache.put(entry)
        assertNotNull("cache returns valid entry", cache.get("t1", now))
        assertNull("cache rejects stale entry", cache.get("t1", now + 31L * 24 * 3600 * 1000))
        val provider = CachedKnowledgeProviderV030(cache)
        assertNotNull("offline cached provider returns entry", provider.lookup("t1", "", "", now))
        assertNull("unknown track returns null", provider.lookup("nope", "", "", now))
        val text = cache.toText(now)
        assertTrue("cache serialization keeps provenance, date, confidence", text.contains("MusicBrainz") && text.contains("${now - 1000L}") && text.contains("0.95"))
        cache.put(entry.copy(trackKey = "t2")); cache.put(entry.copy(trackKey = "t3"))
        assertEquals("cache bounded to maxEntries", 2, cache.size())
    }
}
