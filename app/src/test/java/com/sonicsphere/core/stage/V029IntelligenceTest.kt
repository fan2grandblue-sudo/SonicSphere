package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * v0.29 — musical intelligence tests: sections / transitions on a synthetic song with a known
 * broad structure (the generator is the ground truth; no commercial track), over-triggering
 * limits on real excerpts, gesture direction differences between the three modes, Spatial Score
 * round-trip + checksum + offline analyzer and the strict external-knowledge policy.
 */
class V029IntelligenceTest {
    private val gap = 0.064

    private fun frac(o: ChainOut, fromS: Double, toS: Double, allowed: Set<String>): Double {
        var n = 0; var ok = 0
        for (k in o.sections.indices) {
            val t = 1.0 + k * gap
            if (t in fromS..toS) { n++; if (o.sections[k] in allowed) ok++ }
        }
        return if (n == 0) 0.0 else ok.toDouble() / n
    }

    private fun hasTransition(o: ChainOut, fromS: Double, toS: Double, names: Set<String>): Boolean {
        for (k in o.transitions.indices) {
            val t = 1.0 + k * gap
            if (t in fromS..toS && o.transitions[k] in names) return true
        }
        return false
    }

    private fun transitionOnsets(o: ChainOut): Int {
        var c = 0
        for (k in 1 until o.transitions.size) {
            if (o.transitions[k] != "NONE" && o.transitions[k] != o.transitions[k - 1]) c++
        }
        return c
    }

    @Test
    fun structuredTrackSectionsTransitionsAndHysteresis() {
        val st = V029TestSupport.structuredTrack()
        val o = V029Chain.run(false, AtmosphereStyle.DREAMSCAPE, st.first, st.second)
        val ts = V029Chain.tickStats(o)
        assertTrue("usable ≥ 98 % (${ts.usablePct})", ts.usablePct >= 98.0)
        val intro = frac(o, 2.5, 5.8, setOf("INTRO", "INSTRUMENTAL", "BREAK"))
        assertTrue("quiet intro recognised as intro/instrumental (%.0f %%)".format(intro * 100), intro >= 0.85)
        val chorus = frac(o, 20.5, 25.5, setOf("CHORUS", "DROP", "CLIMAX"))
        assertTrue("loud chorus 18–26 s recognised as chorus/drop/climax (%.0f %%)".format(chorus * 100), chorus >= 0.80)
        val brk = frac(o, 29.5, 32.0, setOf("BREAK", "INSTRUMENTAL"))
        assertTrue("break around 26–30 s recognised (%.0f %%)".format(brk * 100), brk >= 0.55)
        assertTrue("voice entry transition near verse start (6–9 s)", hasTransition(o, 6.2, 9.0, setOf("VOICE_IN", "DROP", "LAYER_CHANGE")))
        assertTrue("break/release transition around 26–30 s", hasTransition(o, 26.0, 29.6, setOf("BREAK", "RELEASE")))
        val secChanges = V029Chain.changes(o.sections)
        val onsets = transitionOnsets(o)
        assertTrue("section hysteresis: $secChanges changes in 36 s (≤ 9)", secChanges in 4..9)
        assertTrue("transition hysteresis: $onsets transition onsets in 36 s (≤ 12)", onsets in 2..12)
        // Minimum duration of a held transition (hysteresis / anti-jitter).
        var minRun = Int.MAX_VALUE; var run = 0
        for (k in o.transitions.indices) {
            if (o.transitions[k] != "NONE" && (k == 0 || o.transitions[k] == o.transitions[k - 1] || o.transitions[k] != o.transitions[k - 1])) {
                if (o.transitions[k] != "NONE") run++ else run = 0
            } else run = 0
            if (k + 1 < o.transitions.size && o.transitions[k + 1] != o.transitions[k] && o.transitions[k] != "NONE") {
                minRun = min(minRun, run)
            }
        }
        if (minRun != Int.MAX_VALUE) assertTrue("shortest transition $minRun ticks (≥ 3 ticks = 192 ms)", minRun >= 3)
        // Very different musical material switches the analysis labels (the engine actually listens).
        assertTrue("at least 3 different section labels over the song", o.sections.distinct().size >= 3)
    }

    @Test
    fun realExcerptsStayUsableAndDoNotOverTrigger() {
        for (name in listOf("electronic_dense", "calm_piano")) {
            val (l, r) = V029TestSupport.realExcerpt(name, 8.0)
            val o = V029Chain.run(false, AtmosphereStyle.DREAMSCAPE, l, r)
            val ts = V029Chain.tickStats(o)
            assertTrue("$name usable ≥ 97 % (${ts.usablePct})", ts.usablePct >= 97.0)
            val unknown = frac(o, 2.5, 8.0, setOf("UNKNOWN"))
            assertTrue("$name settled after 2.5 s (UNKNOWN %.0f %%)".format(unknown * 100), unknown <= 0.15)
            val sc = V029Chain.changes(o.sections)
            assertTrue("$name section changes ≤ 6 in 8 s ($sc)", sc <= 6)
            val on = transitionOnsets(o)
            assertTrue("$name transition onsets ≤ 8 in 8 s ($on)", on <= 8)
            assertTrue("$name has a section label", o.sections.any { it != "UNKNOWN" })
        }
    }

    private fun gestureRuns(o: ChainOut): List<Pair<String, Int>> {
        val out = ArrayList<Pair<String, Int>>()
        var cur = ""; var n = 0
        for (g in o.gestures) {
            val gg = if (g.isBlank()) "HOLD" else g
            if (gg == cur) n++ else { if (cur.isNotEmpty()) out += cur to n; cur = gg; n = 1 }
        }
        if (cur.isNotEmpty()) out += cur to n
        // The very first and the very last gestures are truncated by the excerpt boundaries:
        // ignore them for duration stats.
        return if (out.size > 2) out.drop(1).dropLast(1) else out
    }

    @Test
    fun gesturesAreSlowModeDependentAndFollowTransitions() {
        val full = V029TestSupport.structuredTrack()
        val runs = LinkedHashMap<AtmosphereStyle, ChainOut>()
        for (style in listOf(AtmosphereStyle.DIRECTOR, AtmosphereStyle.CINEMATIC, AtmosphereStyle.DREAMSCAPE)) {
            runs[style] = V029Chain.run(false, style, full.first, full.second)
        }
        val dir = runs[AtmosphereStyle.DIRECTOR]!!; val cine = runs[AtmosphereStyle.CINEMATIC]!!; val dream = runs[AtmosphereStyle.DREAMSCAPE]!!
        for ((style, o) in runs) {
            val g = gestureRuns(o)
            val durs = g.map { it.second * gap }
            assertTrue("$style gesture count ${g.size}", g.size >= 3)
            assertTrue("$style shortest gesture %.1f s ≥ 1.0 s".format(durs.min()), durs.min() >= 1.0)
            assertTrue("$style average gesture %.1f s ≥ 2.0 s".format(durs.average()), durs.average() >= 2.0)
            assertTrue("$style gestures stay in the known set: ${g.map { it.first }.distinct()}", g.all { (name, _) -> name in setOf("HOLD", "tenue", "balayage gauche → droite", "balayage droite → gauche", "arc", "convergence", "divergence", "voyage de profondeur", "changement d'orientation", "spirale", "huit") })
            var maxStep = 0.0
            for (k in 1 until o.az.size) maxStep = max(maxStep, abs(o.az[k] - o.az[k - 1]))
            assertTrue("$style azimuth moves smoothly (max step/tick %.3f < 0.35)".format(maxStep), maxStep < 0.35)
            fun hasGesture(fromS: Double, toS: Double, allowed: Set<String>): Boolean {
                for (k in o.gestures.indices) {
                    val t = 1.0 + k * gap
                    if (t in fromS..toS && o.gestures[k] in allowed) return true
                }
                return false
            }
            assertTrue("$style follows the DROP transition (divergence/spirale/huit in 8.5–12 s)", hasGesture(8.5, 12.0, setOf("divergence", "spirale", "huit")))
            assertTrue("$style follows the BREAK transition (convergence/tenue/profondeur in 28–33 s)", hasGesture(28.0, 33.0, setOf("convergence", "tenue", "voyage de profondeur")))
        }
        // Mode differences (audible direction): amplitude, side boost, gesture variety.
        assertTrue("CINEMATIC side boost > DIRECTOR (%.2f > %.2f)".format(cine.sideDb.average(), dir.sideDb.average()), cine.sideDb.average() > dir.sideDb.average() + 0.5)
        assertTrue("DREAMSCAPE side boost ≥ DIRECTOR", dream.sideDb.average() >= dir.sideDb.average())
        assertTrue("CINEMATIC azimuth amplitude > DIRECTOR", cine.az.maxOf { abs(it) } > dir.az.maxOf { abs(it) } + 0.1)
        assertTrue("DREAMSCAPE azimuth amplitude > DIRECTOR", dream.az.maxOf { abs(it) } > dir.az.maxOf { abs(it) } + 0.2)
        assertTrue("DREAMSCAPE gesture variety ≥ 3 (${gestureRuns(dream).map { it.first }.distinct()})", gestureRuns(dream).map { it.first }.distinct().size >= 3)
        assertTrue("CINEMATIC gesture variety ≥ 3", gestureRuns(cine).map { it.first }.distinct().size >= 3)
        assertTrue("DIRECTOR gesture variety ≥ 2", gestureRuns(dir).map { it.first }.distinct().size >= 2)
        // Reverb is mode-dependent and always present during the music (never -60 dB while playing).
        for ((style, o) in runs) {
            val active = (60 until o.revDb.size).map { o.revDb[it] }
            assertTrue("$style reverb present during music (min %.1f dB > -22)".format(active.min()), active.min() > -22.0)
        }
    }

    @Test
    fun spatialScoreRoundTripChecksumAndOfflineAnalyzer() {
        val full = V029TestSupport.structuredTrack()
        val n = 16 * V029TestSupport.SR
        val l = full.first.copyOf(n); val r = full.second.copyOf(n)
        val score = SpatialScoreAnalyzerV029.analyzeOffline(l, r, V029TestSupport.SR, "structured_track_16s")
        assertEquals(1, score.formatVersion)
        assertEquals("preanalysis", score.source)
        assertEquals(16000L, score.durationMs)
        assertTrue("confidence in 0..1 (${score.confidence})", score.confidence in 0f..1f)
        assertTrue("events produced (${score.events.size})", score.events.size >= 3)
        assertTrue("section events present", score.events.any { it.type == "SECTION" })
        assertTrue("events sorted by time", score.events.zipWithNext().all { it.first.atMs <= it.second.atMs })
        assertTrue("events bounded (≤ ${SpatialScoreV029.MAX_EVENTS})", score.events.size <= SpatialScoreV029.MAX_EVENTS)
        assertTrue("events have provenance", score.events.all { it.provenance.isNotBlank() && it.confidence in 0f..1f })
        val text = score.toText()
        assertTrue("starts with SSSCORE 1", text.startsWith("SSSCORE 1\n"))
        assertTrue("ends with checksum line", text.trimEnd('\n').lines().last().startsWith("checksum\t"))
        val parsed = SpatialScoreV029.parse(text)
        assertNotNull("round-trip parse", parsed)
        assertEquals(score.trackKey, parsed!!.trackKey)
        assertEquals(score.durationMs, parsed.durationMs)
        assertEquals(score.events.size, parsed.events.size)
        assertEquals(score.events.map { Triple(it.atMs, it.type, it.value) }, parsed.events.map { Triple(it.atMs, it.type, it.value) })
        // Tampered score (one character flipped) must be rejected by the checksum.
        val tampered = text.replaceFirst("duration_ms\t16000", "duration_ms\t16001")
        assertNull("tampered checksum rejected", SpatialScoreV029.parse(tampered))
        assertNull("bad header rejected", SpatialScoreV029.parse(text.replaceFirst("SSSCORE 1", "SSSCORE 2")))
        // Format is light, text, versioned; events from a real excerpt also work.
        val (rl, rr) = V029TestSupport.realExcerpt("electronic_dense", 8.0)
        val real = SpatialScoreAnalyzerV029.analyzeOffline(rl, rr, V029TestSupport.SR, "electronic_dense_8s")
        assertTrue("real excerpt score events (${real.events.size})", real.events.isNotEmpty())
        assertNotNull(SpatialScoreV029.parse(real.toText()))
        val dir = File(V029TestSupport.repoRoot(), "docs/measurements/v029"); dir.mkdirs()
        File(dir, "score_example.ssscore").writeText(text)
    }

    @Test
    fun externalKnowledgePolicyIsStrictOfflineAndBounded() {
        assertEquals("no continuous search / matching threshold", 0.90f, ExternalKnowledgePolicyV029.MIN_MATCH_CONFIDENCE, 0f)
        assertTrue("bounded bias ≤ 0.10", ExternalKnowledgePolicyV029.MAX_BIAS <= 0.10f)
        val now = 1_000_000_000L
        val hints = listOf(ExternalSectionHintV029("CHORUS", 0L, 0.9f, "source"))
        val valid = ExternalKnowledgeEntryV029(
            trackKey = "k", title = "t", source = "base fiable", url = "https://example.org/x", retrievedAtMs = now - 1000L,
            matchConfidence = 0.95f, confidence = 0.80f, sectionHints = hints,
        )
        assertNull("uncertain track match rejected", ExternalKnowledgePolicyV029.accept(valid, 0.80f, now))
        assertNull("entry match < 0.90 rejected", ExternalKnowledgePolicyV029.accept(valid.copy(matchConfidence = 0.85f), 0.95f, now))
        assertNull("no source rejected", ExternalKnowledgePolicyV029.accept(valid.copy(source = ""), 0.95f, now))
        assertNull("no URL rejected", ExternalKnowledgePolicyV029.accept(valid.copy(url = ""), 0.95f, now))
        assertNull("stale entry rejected (> 30 j)", ExternalKnowledgePolicyV029.accept(valid.copy(retrievedAtMs = now - 40L * 24 * 3600 * 1000), 0.95f, now))
        assertNull("low confidence rejected", ExternalKnowledgePolicyV029.accept(valid.copy(confidence = 0.50f), 0.95f, now))
        val ok = ExternalKnowledgePolicyV029.accept(valid, 0.95f, now)
        assertNotNull("source + date + confidence + match accepted", ok)

        val chorus = MusicStateV029(usable = true, section = MusicSectionV029.CHORUS, sectionProbability = 0.70f)
        val unsure = MusicStateV029(usable = true, section = MusicSectionV029.CHORUS, sectionProbability = 0.30f)
        val other = ExternalKnowledgeEntryV029(source = "s", url = "u", confidence = 0.8f, sectionHints = listOf(ExternalSectionHintV029("VERSE", 0L, 0.9f, "s")))
        assertTrue("contradiction detected", ExternalKnowledgePolicyV029.conflictsWithAudio(other, chorus))
        assertFalse("agreement is not a conflict", ExternalKnowledgePolicyV029.conflictsWithAudio(valid, chorus))
        // Bias: never when the audio is clearly sure or when the hint just agrees.
        assertFalse("certain audio wins: no bias", ExternalKnowledgePolicyV029.bias(other, chorus, other.sectionHints[0]).accepted)
        assertFalse("agreeing hint ignored", ExternalKnowledgePolicyV029.bias(valid, chorus, valid.sectionHints[0]).accepted)
        assertFalse("no hint: no bias", ExternalKnowledgePolicyV029.bias(valid, chorus, null).accepted)
        assertFalse("uncertain hint ignored", ExternalKnowledgePolicyV029.bias(valid, unsure, ExternalSectionHintV029("VERSE", 0L, 0.40f, "s")).accepted)
        assertFalse("audio unavailable: hint ignored", ExternalKnowledgePolicyV029.bias(other, MusicStateV029(usable = false), other.sectionHints[0]).accepted)
        val b = ExternalKnowledgePolicyV029.bias(other, unsure, other.sectionHints[0])
        assertTrue("bounded anticipation accepted when audio is unsure", b.accepted)
        assertTrue("bias bounded to 0.10 (${b.dropAnticipation})", b.dropAnticipation in 0.0001f..0.10f)
        assertFalse("bias is an anticipation index, never a spatial rule", b.seasonedAsRule())
    }

    private fun KnowledgeBiasV029.seasonedAsRule(): Boolean = accepted && dropAnticipation > ExternalKnowledgePolicyV029.MAX_BIAS
}
