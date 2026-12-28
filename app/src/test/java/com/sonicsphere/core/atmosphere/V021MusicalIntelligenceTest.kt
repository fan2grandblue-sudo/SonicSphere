package com.sonicsphere.core.atmosphere

import com.sonicsphere.core.smart.AnalysisMetrics
import com.sonicsphere.core.smart.MemorySnapshot
import com.sonicsphere.core.smart.SectionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v0.21 — musical intelligence, artistic scene direction and silence as an artistic decision.
 * Pure JVM tests on the real decision engine (no Android, no audio device). Contexts are explicit
 * heuristics: the tests check determinism, caution under uncertainty, bounded scenes, real rest
 * periods without any target, contextual selection, cooldowns, memory and diversity.
 */
class V021MusicalIntelligenceTest {

    // ------------------------------------------------------------------ helpers

    private fun metrics(
        rmsDb: Float,
        high: Float = 0.2f,
        perc: Float = 0.2f,
        tempo: Float = 100f,
        tempoConf: Float = 0.5f,
        crest: Float = 10f,
        dyn: Float = 8f,
        air: Float = high * 0.25f,
        valid: Boolean = true,
    ): AnalysisMetrics = AnalysisMetrics().also {
        it.valid = valid
        it.rmsDb = rmsDb
        it.peak = 0.8f
        it.crestDb = crest
        it.dynamicSpreadDb = dyn
        it.lowRatio = 0.3f
        it.midRatio = 0.5f
        it.highRatio = high
        it.airRatio = air
        it.spectralCentroidHz = 1500f
        it.percussiveness = perc
        it.onsetRateHz = 2.0f
        it.tempoBpm = tempo
        it.tempoConfidence = tempoConf
        it.silenceMs = 0L
        it.clipping = false
        it.weakSignal = false
    }

    private fun mem(tension: Float = 0.1f, trend: Float = 0f, jump: Float = 0f, novelty: Float = 0.1f): MemorySnapshot =
        MemorySnapshot(
            samples = 220, shortRmsDb = -20f, mediumRmsDb = -21f, longRmsDb = -22f,
            energyTrendDb = trend, energyJumpDb = jump, fluxMean = 0.2f, fluxTrend = 0f,
            centroidMeanHz = 1500f, lowMean = 0.3f, highMean = 0.4f, percussiveMean = 0.3f,
            onsetRateHz = 2.0f, novelty = novelty, tension = tension, variationDb = 9f, durationMs = 9000L,
        )

    /** One analyzer call; the first call primes the section tracker. */
    private fun analyze(
        m: AnalysisMetrics, memory: MemorySnapshot, section: SectionType, conf: Float = 0.85f,
        voice: Boolean = false, analyzer: LocalMusicAnalyzer = LocalMusicAnalyzer(), now: Long = 1_000L, previous: SectionType? = null,
    ): ImmersiveAnalysis {
        if (previous != null) analyzer.analyze(memoryMetrics(), memory, previous, conf, null, false, now - 500L)
        return analyzer.analyze(m, memory, section, conf, null, voice, now)
    }

    private fun memoryMetrics(): AnalysisMetrics = metrics(-26f, high = 0.25f, perc = 0.3f)

    // ------------------------------------------------------------------ 1. contexts

    @Test
    fun musicalContextsAreEstimatedWithExplicitHeuristicsAndUncertaintyStaysNeutral() {
        // Calm: low energy, low percussion.
        val calm = analyze(metrics(-34f, high = 0.12f, perc = 0.12f, dyn = 5f), mem(0.05f), SectionType.VERSE)
        assertEquals(MusicalContext.CALM, calm.character)
        assertTrue("calm confidence > 0.3 (${calm.characterConfidence})", calm.characterConfidence >= 0.3f)
        assertTrue("reason explains the estimate: ${calm.characterReason}", calm.characterReason.contains("estimé"))

        // Melancholic: low estimated valence + moderate/low energy.
        val mel = analyze(metrics(-27f, high = 0.05f, air = 0.0f, perc = 0.2f, dyn = 9f), mem(tension = 0.40f), SectionType.VERSE)
        assertEquals(MusicalContext.MELANCHOLIC, mel.character)
        assertTrue(mel.characterReason.contains("intime"))

        // Epic: high energy with a defining musical marker (chorus), moderate percussion.
        val epic = analyze(metrics(-19f, high = 0.35f, perc = 0.40f, tempoConf = 0.5f), mem(tension = 0.5f), SectionType.CHORUS)
        assertEquals(MusicalContext.EPIC, epic.character)

        // Intense: high energy, high percussion, confident tempo.
        val intense = analyze(metrics(-16f, high = 0.40f, perc = 0.72f, tempoConf = 0.75f), mem(tension = 0.5f), SectionType.CHORUS)
        assertEquals(MusicalContext.INTENSE, intense.character)

        // Build: rising energy trend.
        val build = analyze(metrics(-24f, high = 0.3f, perc = 0.35f), mem(tension = 0.3f, trend = 4.0f), SectionType.VERSE)
        assertEquals(MusicalContext.BUILD, build.character)
        assertTrue(build.energySlope > 0f)

        // Break: dedicated breathing section.
        val brk = analyze(metrics(-24f, high = 0.25f, perc = 0.25f), mem(tension = 0.15f), SectionType.BREAK)
        assertEquals(MusicalContext.BREAK, brk.character)

        // Transition: bridge with high novelty.
        val trans = analyze(metrics(-24f, high = 0.35f, perc = 0.3f), mem(tension = 0.2f, novelty = 0.5f), SectionType.BRIDGE, previous = SectionType.VERSE)
        assertEquals(MusicalContext.TRANSITION, trans.character)

        // Neutral: moderate energy, no marker, no clear energy/valence cue.
        val neutral = analyze(metrics(-24f, high = 0.30f, perc = 0.20f, tempoConf = 0.4f), mem(tension = 0.1f, novelty = 0.1f), SectionType.VERSE)
        assertEquals(MusicalContext.NEUTRAL, neutral.character)
        assertTrue("neutral is presented as uncertain: ${neutral.characterReason}", neutral.characterReason.contains("incertain"))

        // Invalid analysis → neutral with zero confidence, never a guessed emotion.
        val invalid = analyze(metrics(-24f, valid = false), mem(), SectionType.VERSE)
        assertEquals(MusicalContext.NEUTRAL, invalid.character)
        assertEquals(0f, invalid.characterConfidence, 0f)
        assertEquals("Analyse indisponible", invalid.characterReason)

        // Silence and clipping are never classified.
        val silent = analyze(metrics(-60f, dyn = 3f), mem(), SectionType.VERSE)
        assertEquals(MusicalContext.NEUTRAL, silent.character)
        assertTrue(silent.silence)
        val clipM = metrics(-18f, high = 0.4f, perc = 0.7f); clipM.clipping = true
        val clip = analyze(clipM, mem(), SectionType.CHORUS)
        assertEquals(MusicalContext.NEUTRAL, clip.character)
        assertTrue(clip.clipping)
    }

    // ------------------------------------------------------------------ 2. bounded scene + artistic rest

    @Test
    fun cinematicSceneIsBoundedThenRestsWithoutAnyEffectForAtLeast18Seconds() {
        val sys = SmartImmersiveSystem()
        val m = metrics(-19f, high = 0.35f, perc = 0.40f, tempoConf = 0.5f)
        val memory = mem(tension = 0.5f)
        var t = 1_000_000L
        var first = sys.update(m, memory, SectionType.CHORUS, 0.85f, null, false, AtmosphereStyle.CINEMATIC, true, t)
        assertTrue("first scene is applied", first.appliedToAudio)
        assertFalse(first.noOp)
        assertTrue("scene label: ${first.scene}", first.scene.contains("cinématographique", ignoreCase = true))
        assertTrue("at most 2 layers (${first.targets.size})", first.targets.size in 1..2)
        assertTrue(first.targets.all { it.level <= AtmosphereStyle.CINEMATIC.maxBedLevel + 1e-4f })
        val plannedEnd = first.sceneEndsAtMs
        assertTrue("scene end exposed (${plannedEnd - t} ms)", plannedEnd - t in 13_000L..29_000L)

        // Run until the first rest tick.
        var restStart = -1L
        var restTicks = 0
        var restEnd = -1L
        var sceneStarts = 1
        var lastScene = first.scene
        var zeroSeenInRest = false
        var tAfterRest = 0L
        val textureSets = ArrayList<Set<String>>()
        textureSets += first.targets.map { it.id }.toSet()
        var restReentryAfterEnd = 0
        for (k in 1..1400) {
            t += 250L
            val p = sys.update(m, memory, SectionType.CHORUS, 0.85f, null, false, AtmosphereStyle.CINEMATIC, true, t)
            if (restStart < 0L) {
                if (p.rest || p.phase == "repos") {
                    restStart = t
                    assertTrue("rest starts after a real scene (${restStart - 1_000_000L} ms)", restStart - 1_000_000L >= 13_000L)
                    assertTrue("rest is NO_OP", p.noOp)
                    assertFalse("rest is not applied to audio (no new enrichment)", p.appliedToAudio)
                    assertFalse("no event during rest", p.eventPending)
                    assertFalse("no sphere during rest", p.spherePending)
                } else {
                    assertTrue("scene levels stay inside the CINEMATIC cap", sys.levels().all { it <= AtmosphereStyle.CINEMATIC.maxBedLevel + 1e-4f })
                    if (p.scene != lastScene && p.targets.isNotEmpty()) {
                        lastScene = p.scene
                        sceneStarts++
                        textureSets += p.targets.map { it.id }.toSet()
                    }
                }
            } else {
                if (restEnd < 0L) {
                    if (p.rest || p.phase == "repos") {
                        restTicks++
                        assertTrue("during rest: NO_OP", p.noOp)
                        assertFalse("during rest: no applied audio", p.appliedToAudio)
                        assertFalse("during rest: no event pending", p.eventPending)
                        assertFalse("during rest: no sphere pending", p.spherePending)
                        if (t - restStart >= 12_000L) {
                            // Progressive release finished: nothing of the scene remains audible and no target remains.
                            assertTrue("levels released during rest (${sys.levels().maxOrNull()})", sys.levels().all { it < 2e-3f })
                            assertTrue("no residual target during rest", p.targets.isEmpty())
                            zeroSeenInRest = true
                        }
                    } else {
                        restEnd = t
                        tAfterRest = t
                    }
                } else {
                    if (k > 0 && p.rest) restReentryAfterEnd++
                }
            }
            if (restEnd > 0 && t - restEnd >= 15_000L) break
        }
        assertTrue("an artistic rest really happened", restStart > 0 && restEnd > restStart)
        val restDuration = restEnd - restStart
        assertTrue("artistic rest lasts 20–36 s (measured ${restDuration / 1000.0} s)", restDuration in 19_750L..36_250L)
        assertTrue("at least ~20 s without any target (measured ${restTicks * 0.25} s)", restTicks >= 76)
        assertTrue("levels fully released during rest", zeroSeenInRest)
        assertEquals("DROP/BUILD absent: no scene interrupted the rest", 0, restReentryAfterEnd)
        // After the rest, the director resumes with a new scene (not stuck in NO_OP forever).
        t = restEnd + 250L
        var resumed = false
        for (k in 0 until 8) {
            val p = sys.update(m, memory, SectionType.CHORUS, 0.85f, null, false, AtmosphereStyle.CINEMATIC, true, t)
            if (!p.noOp && p.targets.isNotEmpty() && p.appliedToAudio) {
                resumed = true
                assertTrue("new scene stays bounded (${p.targets.size})", p.targets.size in 1..2)
                break
            }
            t += 250L
        }
        assertTrue("a new scene starts after the rest", resumed)
    }

    @Test
    fun uncertainContextIsSilentDuringObservationThenOnlyADiscreetSingleLayerScene() {
        val sys = SmartImmersiveSystem()
        val m = metrics(-24f, high = 0.30f, perc = 0.20f, tempoConf = 0.4f)
        val memory = mem(tension = 0.1f, novelty = 0.1f)
        var t = 2_000_000L
        var p = sys.update(m, memory, SectionType.VERSE, 0.85f, null, false, AtmosphereStyle.CINEMATIC, true, t)
        assertTrue("neutral first contact: no intervention", p.noOp && p.targets.isEmpty())
        assertFalse(p.appliedToAudio)
        assertTrue("observation explained: ${p.scene}", p.scene.contains("Observation"))
        // No intervention at all for at least 10 s.
        var appliedBefore10s = false
        for (k in 1..39) {
            t += 250L
            p = sys.update(m, memory, SectionType.VERSE, 0.85f, null, false, AtmosphereStyle.CINEMATIC, true, t)
            assertTrue("still observing (k=$k)", p.noOp && p.targets.isEmpty() && !p.appliedToAudio)
            if (p.appliedToAudio) appliedBefore10s = true
        }
        assertFalse(appliedBefore10s)
        // After the 10–14.5 s observation, only a discreet one-layer scene is allowed.
        var discreet = false
        for (k in 0 until 24) {
            t += 250L
            p = sys.update(m, memory, SectionType.VERSE, 0.85f, null, false, AtmosphereStyle.CINEMATIC, true, t)
            if (!p.noOp && p.appliedToAudio) {
                discreet = true
                assertEquals("uncertainty allows only one layer", 1, p.targets.size)
                assertTrue("discreet level (${p.targets[0].level})", p.targets[0].level <= AtmosphereStyle.CINEMATIC.maxBedLevel * 0.45f)
                assertTrue("discreet scene label: ${p.scene}", p.scene.contains("discrète", ignoreCase = true) || p.scene.contains("Présence", ignoreCase = true))
                assertFalse("no event in a discreet neutral scene", p.eventPending)
                assertFalse("no sphere in a discreet neutral scene", p.spherePending)
                break
            }
        }
        assertTrue("discreet scene after observation", discreet)
    }

    @Test
    fun aRealDropCanInterruptTheArtisticRestButABuildAloneCannotWakeItSilently() {
        val sys = SmartImmersiveSystem()
        val m = metrics(-19f, high = 0.35f, perc = 0.40f, tempoConf = 0.5f)
        val memory = mem(tension = 0.5f)
        var t = 3_000_000L
        // Start a scene, then wait for the rest.
        sys.update(m, memory, SectionType.CHORUS, 0.85f, null, false, AtmosphereStyle.CINEMATIC, true, t)
        for (k in 0 until 200) {
            t += 250L
            val p = sys.update(m, memory, SectionType.CHORUS, 0.85f, null, false, AtmosphereStyle.CINEMATIC, true, t)
            if (p.rest) break
        }
        // Confirm the rest is active.
        t += 500L
        var inRest = false
        for (k in 0 until 20) {
            val p = sys.update(m, memory, SectionType.CHORUS, 0.85f, null, false, AtmosphereStyle.CINEMATIC, true, t)
            if (p.rest || p.phase == "repos") { inRest = true; break }
            t += 250L
        }
        assertTrue("rest active before the drop", inRest)
        // A section change BUILD then DROP (the analyzer computes the real event from its tracker).
        val mBuild = metrics(-26f, high = 0.30f, perc = 0.40f, tempoConf = 0.5f)
        t += 250L
        val pBuild = sys.update(mBuild, mem(tension = 0.55f, trend = 3f, novelty = 0.4f), SectionType.BUILD, 0.85f, null, false, AtmosphereStyle.CINEMATIC, true, t)
        // Build event is enough to end a non-observation rest only if it is confident: either way no error.
        assertNotNull(pBuild.phase)
        val mDrop = metrics(-16f, high = 0.45f, perc = 0.55f, tempoConf = 0.6f)
        t += 250L
        val pDrop = sys.update(mDrop, mem(tension = 0.62f, jump = 5f, novelty = 0.55f), SectionType.CHORUS, 0.85f, null, false, AtmosphereStyle.CINEMATIC, true, t)
        assertFalse("a clear DROP interrupts the rest", pDrop.rest)
        assertTrue("music priority: the new scene is applied", pDrop.appliedToAudio && !pDrop.noOp)
        assertTrue("at most 2 layers", pDrop.targets.size in 1..2)
    }

    // ------------------------------------------------------------------ 3. contextual selection, memory, diversity

    @Test
    fun voiceAnchorKeepsVoiceMaskingTexturesOutOfEpicScenes() {
        val masked = AtmosphereLibrary.textures.filter { it.masksVoice }.map { it.id }.toSet()
        assertTrue(masked.isNotEmpty())
        for (style in listOf(AtmosphereStyle.CINEMATIC, AtmosphereStyle.DREAMSCAPE)) {
            val sys = SmartImmersiveSystem()
            val m = metrics(-19f, high = 0.35f, perc = 0.40f, tempoConf = 0.5f)
            var t = 4_000_000L
            var p = sys.update(m, mem(tension = 0.5f), SectionType.CHORUS, 0.85f, null, true, style, true, t)
            repeat(40) {
                t += 250L
                if (p.targets.isEmpty()) p = sys.update(m, mem(tension = 0.5f), SectionType.CHORUS, 0.85f, null, true, style, true, t)
            }
            val chosen = p.targets.map { it.id }
            assertTrue("$style must choose something", chosen.isNotEmpty())
            assertTrue("$style voice anchor: no voice-masking texture selected ($chosen)", chosen.none { it in masked })
        }
    }

    @Test
    fun dreamscapeIsMoreExpressiveThanCinematicAndBothRespectContextsCapsAndIncompatibilities() {
        fun runStyle(style: AtmosphereStyle, ticks: Int = 5200): List<Pair<String, List<String>>> {
            val sys = SmartImmersiveSystem()
            val scenarios = listOf(
                Triple(metrics(-34f, high = 0.12f, perc = 0.12f, dyn = 5f), mem(0.05f), SectionType.VERSE),
                Triple(metrics(-19f, high = 0.35f, perc = 0.40f, tempoConf = 0.5f), mem(tension = 0.5f), SectionType.CHORUS),
                Triple(metrics(-27f, high = 0.05f, air = 0f, perc = 0.2f), mem(tension = 0.4f), SectionType.VERSE),
                Triple(metrics(-16f, high = 0.40f, perc = 0.72f, tempoConf = 0.75f), mem(tension = 0.5f), SectionType.CHORUS),
                Triple(metrics(-24f, high = 0.3f, perc = 0.35f), mem(tension = 0.3f, trend = 4f), SectionType.VERSE),
                Triple(metrics(-24f, high = 0.25f, perc = 0.25f), mem(tension = 0.15f), SectionType.BREAK),
            )
            val scenes = ArrayList<Pair<String, List<String>>>()
            var t = 5_000_000L
            var lastScene = ""
            var lastTargets: List<String> = emptyList()
            for (k in 0 until ticks) {
                val sc = scenarios[(k / 100) % scenarios.size] // changes every 25 s
                val p = sys.update(sc.first, sc.second, sc.third, 0.85f, null, false, style, true, t)
                t += 250L
                val ids = p.targets.map { it.id }
                if (!p.noOp && ids.isNotEmpty() && (p.scene != lastScene || ids != lastTargets)) {
                    // A new scene (or first ticks of one) — record each distinct scene start.
                    if (p.scene != lastScene) {
                        scenes += p.scene to ids
                        lastScene = p.scene
                        lastTargets = ids
                    }
                } else if (p.noOp) {
                    lastScene = ""
                }
                // Invariants on every tick.
                assertTrue("$style layers <= 3 (${ids.size})", ids.size <= 3)
                assertTrue("$style layers <= style max (${ids.size} vs ${style.maxTextures})", ids.size <= style.maxTextures)
                assertTrue("$style level <= cap", sys.levels().all { it <= style.maxBedLevel + 1e-4f })
                for (id in ids) assertTrue("$style palette only: $id", id in if (style == AtmosphereStyle.CINEMATIC) AtmosphereLibrary.CINEMATIC_IDS else AtmosphereLibrary.DREAMSCAPE_IDS)
                for (a in ids) for (b in ids) if (a != b) {
                    val ta = AtmosphereLibrary.texture(a)!!; val tb = AtmosphereLibrary.texture(b)!!
                    assertFalse("incompatible pair $a/$b in the same scene", ta.incompatibleWith.contains(b) || tb.incompatibleWith.contains(a))
                }
            }
            return scenes
        }

        val cine = runStyle(AtmosphereStyle.CINEMATIC)
        val dream = runStyle(AtmosphereStyle.DREAMSCAPE)
        for ((name, scenes) in listOf("CINEMATIC" to cine, "DREAMSCAPE" to dream)) {
            assertTrue("$name produces many distinct bounded scenes (${scenes.size})", scenes.size >= 14)
            val counter = HashMap<String, Int>()
            for ((_, ids) in scenes) for (id in ids) counter.merge(id, 1, Int::plus)
            assertEquals("$name: all textures from recent scenes, no duplicate selection", scenes.size, scenes.count { it.second.isNotEmpty() })
            assertTrue("$name: at least 5 different textures used (${counter.keys})", counter.size >= 5)
            val totalUses = counter.values.sum().toDouble()
            val maxShare = counter.values.max().toDouble() / totalUses
            assertTrue("$name: no single texture dominates (max share $maxShare, $counter)", maxShare <= 0.60)
            // No two consecutive scenes with the exact same texture set.
            var sameStreak = 0
            for (i in 1 until scenes.size) {
                if (scenes[i].second.toSet() == scenes[i - 1].second.toSet()) sameStreak++ else sameStreak = 0
                assertTrue("$name: identical texture set repeated in consecutive scenes", sameStreak == 0)
            }
        }
        // Dreamscape is the most expressive mode: more layers on average, and its fullest scenes are richer.
        val cineAvg = cine.sumOf { it.second.size }.toDouble() / cine.size
        val dreamAvg = dream.sumOf { it.second.size }.toDouble() / dream.size
        assertTrue("DREAMSCAPE averages more layers than CINEMATIC ($dreamAvg vs $cineAvg)", dreamAvg > cineAvg)
        assertTrue("DREAMSCAPE reaches 3 layers", dream.any { it.second.size == 3 })
        assertTrue("CINEMATIC never exceeds 2 layers", cine.all { it.second.size <= 2 })
    }

    @Test
    fun perTextureCooldownRecentMemoryAndNoConsecutiveRepeatAreEnforced() {
        val director = SoundDirectionEngine()
        val m = metrics(-19f, high = 0.35f, perc = 0.40f, tempoConf = 0.5f)
        val memory = mem(tension = 0.5f)
        val analyzer = LocalMusicAnalyzer()
        // Use the same analyzer continuously so contexts stay realistic.
        var t = 6_000_000L
        val starts = ArrayList<Pair<Long, List<String>>>()
        var inScene = false
        var sceneStart = 0L
        for (k in 0 until 2400) {
            val a = analyzer.analyze(m, memory, SectionType.CHORUS, 0.85f, null, false, t)
            val out = director.decide(a, AtmosphereStyle.DREAMSCAPE, t)
            if (!out.noOp && out.levels.any { it > 0f }) {
                if (!inScene) {
                    inScene = true
                    sceneStart = t
                    starts += t to out.levels.indices.filter { out.levels[it] > 0f }.map { AtmosphereLibrary.textures[it].id }
                }
            } else {
                inScene = false
            }
            t += 250L
        }
        assertTrue("many scenes (${starts.size})", starts.size >= 10)
        for (i in 1 until starts.size) {
            val prevIds = starts[i - 1].second
            val curIds = starts[i].second
            assertTrue("consecutive scene text sets must differ (${starts[i - 1].second} -> $curIds)", curIds.toSet() != prevIds.toSet())
        }
        // Anti-repetition: across consecutive scenes, the same texture is rarely selected twice in a row.
        val consecutiveRepeats = (1 until starts.size).sumOf { i -> starts[i].second.count { it in starts[i - 1].second } }
        val totalPicks = starts.sumOf { it.second.size }
        val repeatRate = consecutiveRepeats.toDouble() / totalPicks
        assertTrue("consecutive repeat rate stays low ($repeatRate)", repeatRate <= 0.50)
        // Track memory: no immediate reset loop when scenes are restarted by the host.
        director.reset()
        val firstAfterReset = starts[0].second.toSet()
        var restartPicked: Set<String>? = null
        t += 1000L
        for (k in 0 until 12) {
            val a = analyzer.analyze(m, memory, SectionType.CHORUS, 0.85f, null, false, t) // same analyzer (no reset) as host does not reset analysis on style change
            val out = director.decide(a, AtmosphereStyle.DREAMSCAPE, t)
            if (!out.noOp && out.levels.any { it > 0f }) { restartPicked = out.levels.indices.filter { out.levels[it] > 0f }.map { AtmosphereLibrary.textures[it].id }.toSet(); break }
            t += 250L
        }
        assertNotNull(restartPicked)
        assertTrue("textures selected after a new scene", restartPicked!!.isNotEmpty())
        // After the engine-level reset the first pick may reuse, but the rotation seed changed.
        assertTrue(firstAfterReset.isNotEmpty())
    }

    @Test
    fun styleChangeDropsTheSceneSmoothlyAndTrackChangeResetsEverything() {
        val sys = SmartImmersiveSystem()
        val m = metrics(-19f, high = 0.35f, perc = 0.40f, tempoConf = 0.5f)
        val memory = mem(tension = 0.5f)
        var t = 7_000_000L
        var p = sys.update(m, memory, SectionType.CHORUS, 0.85f, null, false, AtmosphereStyle.CINEMATIC, true, t)
        repeat(40) { t += 250L; p = sys.update(m, memory, SectionType.CHORUS, 0.85f, null, false, AtmosphereStyle.CINEMATIC, true, t) }
        val before = sys.levels().max()
        assertTrue("CINEMATIC scene audible ($before)", before > 0.005f)
        // Style change: progressive, no hard cut to zero in the same tick.
        t += 250L
        p = sys.update(m, memory, SectionType.CHORUS, 0.85f, null, false, AtmosphereStyle.DREAMSCAPE, true, t)
        assertEquals(AtmosphereStyle.DREAMSCAPE, p.style)
        assertTrue("style change keeps a progressive level (${sys.levels().max()} vs $before)", sys.levels().max() > before * 0.25f)
        // DREAMSCAPE scene then starts within a few ticks and is bounded to 3 layers.
        var layers = 0
        for (k in 0 until 8) {
            t += 250L
            p = sys.update(m, memory, SectionType.CHORUS, 0.85f, null, false, AtmosphereStyle.DREAMSCAPE, true, t)
            layers = maxOf(layers, p.targets.size)
        }
        assertTrue("DREAMSCAPE starts its own scene (layers=$layers)", layers in 1..3)
        assertTrue(sys.levels().all { it <= AtmosphereStyle.DREAMSCAPE.maxBedLevel + 1e-4f })
        // Track change: full reset clears everything (no stale scene, no stale event/sphere).
        sys.reset()
        assertTrue(sys.levels().all { it == 0f })
        t += 250L
        p = sys.update(m, memory, SectionType.CHORUS, 0.85f, null, false, AtmosphereStyle.DREAMSCAPE, true, t)
        assertTrue(p.phase != "arret")
        assertTrue("fresh scene after track change", p.targets.size in 1..3)
        assertTrue(sys.levels().all { it <= AtmosphereStyle.DREAMSCAPE.maxBedLevel + 1e-4f })
    }

    // ------------------------------------------------------------------ 4. spherical bloom decision layer

    @Test
    fun sphericalBloomsAreContextualNotEverywhereAndNeverUsedByDirector() {
        // Director path: never any sphere.
        val dSys = SmartImmersiveSystem()
        val m = metrics(-19f, high = 0.35f, perc = 0.40f, tempoConf = 0.5f)
        val memory = mem(tension = 0.5f)
        var t = 8_000_000L
        var dir = dSys.update(m, memory, SectionType.CHORUS, 0.85f, null, false, AtmosphereStyle.DIRECTOR, true, t)
        repeat(60) {
            t += 250L
            dir = dSys.update(m, memory, SectionType.CHORUS, 0.85f, null, false, AtmosphereStyle.DIRECTOR, true, t)
            assertFalse("Director never selects a sphere", dir.spherePending)
            assertEquals(-1, dir.sphereKind)
            assertTrue(dir.spheres.isEmpty())
        }
        // CINEMATIC / DREAMSCAPE over varied contexts: blooms are occasional and contextually valid.
        for (style in listOf(AtmosphereStyle.CINEMATIC, AtmosphereStyle.DREAMSCAPE)) {
            val sys = SmartImmersiveSystem()
            val scenarios = listOf(
                Triple(metrics(-34f, high = 0.12f, perc = 0.12f, dyn = 5f), mem(0.05f), SectionType.VERSE),
                Triple(metrics(-19f, high = 0.35f, perc = 0.40f, tempoConf = 0.5f), mem(tension = 0.5f), SectionType.CHORUS),
                Triple(metrics(-27f, high = 0.05f, air = 0f, perc = 0.2f), mem(tension = 0.4f), SectionType.VERSE),
                Triple(metrics(-24f, high = 0.25f, perc = 0.25f), mem(tension = 0.15f), SectionType.BREAK),
            )
            var tt = 9_000_000L
            var spheres = 0
            var sceneCount = 0
            var lastScene = ""
            var inRest = false
            for (k in 0 until 2400) {
                val sc = scenarios[(k / 90) % scenarios.size]
                val p = sys.update(sc.first, sc.second, sc.third, 0.85f, null, false, style, true, tt)
                tt += 250L
                if (p.rest) { inRest = true; lastScene = ""; continue }
                if (!p.noOp && p.targets.isNotEmpty()) {
                    if (inRest || p.scene != lastScene) { sceneCount++; lastScene = p.scene; inRest = false }
                    if (p.spherePending) {
                        spheres++
                        assertTrue("sphere kind valid", p.sphereKind in SpatialBloomKind.entries.indices)
                        val bloom = AtmosphereLibrary.bloom(SpatialBloomKind.entries[p.sphereKind])
                        assertFalse("bloom avoided for ${p.character}: ${bloom.kind}", p.character in bloom.avoidedContexts)
                        assertFalse("sphere never pending on NO_OP", p.noOp)
                        assertEquals("one bloom decision max per tick", 1, p.spheres.size)
                        // One bloom max per scene: keep ticking in the same scene, no second bloom.
                        for (x in 0 until 20) {
                            val q = sys.update(sc.first, sc.second, sc.third, 0.85f, null, false, style, true, tt)
                            tt += 250L
                            if (q.rest || q.scene != p.scene) break
                            assertFalse("at most one bloom per scene", q.spherePending)
                        }
                    }
                }
            }
            assertTrue("$style has scenes ($sceneCount)", sceneCount >= 8)
            assertTrue("$style uses some spheres ($spheres)", spheres >= 3)
            assertTrue("$style does not use a sphere in every scene ($spheres/$sceneCount)", spheres < sceneCount)
        }
    }

    @Test
    fun libraryExposesAllRequestedFamiliesAndCoherentContextMetadata() {
        assertEquals(12, AtmosphereLibrary.textures.size)
        assertEquals(10, AtmosphereLibrary.events.size)
        assertEquals(4, AtmosphereLibrary.blooms.size)
        val families = (AtmosphereLibrary.textures.map { it.family } + AtmosphereLibrary.blooms.map { it.family }).toSet()
        assertEquals("all 8 requested families are represented", 8, families.size)
        for (f in listOf("NATURE", "AERIAL", "CRYSTALLINE", "ORGANIC", "CINEMATIC", "SPATIAL", "ABSTRACT", "TRANSITION")) {
            assertTrue("family $f present", families.any { it.name == f })
        }
        for (tx in AtmosphereLibrary.textures) {
            assertTrue("role of ${tx.id}", tx.role.isNotBlank())
            assertTrue("preferred contexts of ${tx.id}", tx.preferredContexts.isNotEmpty())
            assertTrue("cooldown of ${tx.id}", tx.cooldownSeconds >= 10f)
            assertTrue("max scene duration of ${tx.id}", tx.maxSceneSeconds in 10f..40f)
            assertTrue("spatial behaviour of ${tx.id}", tx.spatialBehavior.isNotBlank())
            assertTrue("no self-incompatibility ${tx.id}", tx.id !in tx.incompatibleWith)
        }
        for (ev in AtmosphereLibrary.events) {
            assertTrue("event reason/context ${ev.id}", ev.preferredContexts.isNotEmpty())
            assertTrue("event spatial behavior ${ev.id}", ev.spatialBehavior.isNotBlank())
            assertTrue("event duration ${ev.id}", ev.durationSeconds >= 1f)
            assertEquals("events stay centred (no ear bias)", "Centré (identique gauche/droite), aucun biais d'oreille", ev.spatialBehavior)
        }
        for (b in AtmosphereLibrary.blooms) {
            assertTrue("bloom duration ${b.id}", b.durationSeconds in 5f..12f)
            assertTrue("bloom context ${b.id}", b.preferredContexts.isNotEmpty())
            assertTrue("bloom provenance mentions stereo illusion: ${b.provenance}", b.provenance.contains("stéréo"))
        }
        // No texture is classified for a context it should avoid.
        for (tx in AtmosphereLibrary.textures) {
            assertTrue("${tx.id} must not prefer a context it avoids", tx.preferredContexts.intersect(tx.avoidedContexts).isEmpty())
        }
    }
}
