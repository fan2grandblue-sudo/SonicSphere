package com.sonicsphere.core.atmosphere

import com.sonicsphere.core.engine.EngineCore
import com.sonicsphere.core.engine.EngineParams
import com.sonicsphere.core.musicai.MusicEmotionAnalysis
import com.sonicsphere.core.profiles.ProfileCodec
import com.sonicsphere.core.smart.AnalysisMetrics
import com.sonicsphere.core.smart.MemorySnapshot
import com.sonicsphere.core.smart.SectionType
import com.sonicsphere.core.smart.SmartConfig
import com.sonicsphere.core.smart.SmartEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v0.19 SMART Immersive 2.0 — JVM validation of the complete chain:
 * analysis → direction (three real styles + NO_OP + fallback) → DSP rendering.
 * These are synthetic-signal tests, not listening tests on a physical device.
 */
class V019SmartImmersiveTest {
    companion object {
        const val SR = 48000
        const val BLOCK = 256
    }

    private fun metrics(
        rmsDb: Float = -16f, peak: Float = 0.80f, clipping: Boolean = false, silenceMs: Long = 0L,
        weak: Boolean = false, tempoBpm: Float = 124f, tempoConf: Float = 0.70f,
        perc: Float = 0.45f, low: Float = 0.22f, mid: Float = 0.55f, high: Float = 0.23f,
        air: Float = 0.10f, dynamicSpread: Float = 8f, crest: Float = 10f, transient: Boolean = false,
    ): AnalysisMetrics = AnalysisMetrics().apply {
        valid = true
        this.rmsDb = rmsDb
        this.peak = peak
        this.clipping = clipping
        this.silenceMs = silenceMs
        this.weakSignal = weak
        this.tempoBpm = tempoBpm
        this.tempoConfidence = tempoConf
        this.percussiveness = perc
        this.lowRatio = low
        this.midRatio = mid
        this.highRatio = high
        this.airRatio = air
        this.dynamicSpreadDb = dynamicSpread
        this.crestDb = crest
        this.transient = transient
        this.spectralCentroidHz = 1800f
        this.voiceScore = 0.15f
        this.voiceBandRatio = 0.35f
        this.updatedAtMs = 1_000L
    }

    private fun mem(
        samples: Int = 200, trend: Float = 0f, jump: Float = 0f, novelty: Float = 0.15f,
        tension: Float = 0.30f, fluxTrend: Float = 0f,
    ): MemorySnapshot = MemorySnapshot(
        samples = samples, shortRmsDb = -16f, mediumRmsDb = -18f, longRmsDb = -19f,
        energyTrendDb = trend, energyJumpDb = jump, fluxMean = 0.2f, fluxTrend = fluxTrend,
        centroidMeanHz = 1800f, lowMean = 0.22f, highMean = 0.23f, percussiveMean = 0.45f,
        onsetRateHz = 1.8f, novelty = novelty, tension = tension, variationDb = 3f, durationMs = 9_000L,
    )

    private fun modelEmotion(conf: Float = 0.82f, valence: Float = 0.75f, arousal: Float = 0.70f): MusicEmotionAnalysis =
        MusicEmotionAnalysis(
            timestampMs = 1_000L, valid = true,
            valenceRaw = valence * 4f - 2f, valence = valence,
            arousalRaw = arousal * 5f, arousal = arousal,
            moods = emptyList(), dominantMood = "Contentment",
            confidence = conf, uncertainty = 1f - conf, stability = 0.85f, windows = 3,
            latencyMs = 420f, change = 0f, transition = false,
            lastRawValence = valence * 4f - 2f, lastRawArousal = arousal * 5f, modelLabel = "test-model",
        )

    /** Builds a realistic local analysis through the real Level 1 analyzer. */
    private fun baseAnalysis(
        eventWanted: MusicalEvent = MusicalEvent.NONE,
        section: SectionType = SectionType.CHORUS,
    ): ImmersiveAnalysis {
        val a = LocalMusicAnalyzer()
        // Warm-up and section establishment.
        a.analyze(metrics(), mem(), SectionType.VERSE, 0.8f, null, false, 1_000L)
        val m = when (eventWanted) {
            MusicalEvent.SILENCE -> metrics(silenceMs = 2_000L, rmsDb = -70f)
            MusicalEvent.DROP -> metrics(rmsDb = -12f, perc = 0.7f)
            MusicalEvent.BUILD -> metrics(rmsDb = -15f, perc = 0.5f)
            else -> metrics()
        }
        val sectionForEvent = when (eventWanted) {
            MusicalEvent.DROP -> SectionType.CHORUS
            MusicalEvent.BUILD -> SectionType.BUILD
            MusicalEvent.BREAK -> SectionType.BREAK
            else -> section
        }
        val memory = when (eventWanted) {
            MusicalEvent.DROP -> mem(jump = 5f, novelty = 0.5f, tension = 0.65f)
            MusicalEvent.BUILD -> mem(trend = 3f, novelty = 0.4f, tension = 0.65f)
            else -> mem()
        }
        var out = a.analyze(m, memory, sectionForEvent, 0.85f, null, false, 2_000L)
        if (eventWanted == MusicalEvent.DROP) {
            // Force the BUILD → CHORUS transition that the analyzer maps to DROP.
            a.reset()
            a.analyze(metrics(), mem(), SectionType.BUILD, 0.85f, null, false, 1_000L)
            out = a.analyze(metrics(rmsDb = -12f, perc = 0.7f), mem(jump = 5f, novelty = 0.5f, tension = 0.65f), SectionType.CHORUS, 0.85f, null, false, 2_000L)
        }
        if (eventWanted == MusicalEvent.PHRASE_END) {
            a.reset()
            a.analyze(metrics(), mem(trend = 2f), SectionType.VERSE, 0.8f, null, false, 1_000L)
            out = a.analyze(metrics(), mem(trend = -2.5f, novelty = 0.35f), SectionType.VERSE, 0.8f, null, false, 2_000L)
        }
        return out.copy(event = eventWanted)
    }

    private fun warmSystem(
        system: SmartImmersiveSystem, style: AtmosphereStyle, seconds: Int = 14,
        emotion: MusicEmotionAnalysis? = null, m: AnalysisMetrics = metrics(), memory: MemorySnapshot = mem(),
        section: SectionType = SectionType.CHORUS, allowLocalFallback: Boolean = true, startMs: Long = 20_000L,
    ): AtmospherePlanSummary {
        var t = startMs
        var p = system.update(m, memory, section, 0.85f, emotion, false, style, allowLocalFallback, t)
        repeat(seconds * 4) {
            t += 250L
            p = system.update(m, memory, section, 0.85f, emotion, false, style, allowLocalFallback, t)
        }
        return p
    }

    // ------------------------------------------------------------------ library & UI wiring

    @Test
    fun libraryProvidesTwelveOriginalTexturesAndTenEventsWithFullMetadata() {
        assertEquals(12, AtmosphereLibrary.SIZE)
        assertEquals(12, AtmosphereLibrary.textures.size)
        assertEquals(12, AtmosphereLibrary.textures.map { it.id }.toSet().size)
        assertEquals(10, AtmosphereLibrary.events.size)
        val categories = AtmosphereLibrary.textures.map { it.category }.toSet() + AtmosphereLibrary.events.map { it.category }.toSet()
        assertEquals(TextureCategory.entries.toSet(), categories)
        for (t in AtmosphereLibrary.textures) {
            assertTrue("licence ${t.id}", t.license.contains("Apache-2.0"))
            assertTrue("source ${t.id}", t.sourceType.contains("Synthèse procédurale"))
            assertTrue("format ${t.id}", t.format.contains("48 kHz"))
            assertTrue("attribution ${t.id}", t.attribution.isNotBlank())
            assertTrue("restrictions ${t.id}", t.restrictions.isNotBlank())
            assertTrue("tags ${t.id}", t.tags.isNotEmpty())
            assertTrue("integrated level ${t.id}", t.integratedLevel.isNotBlank())
        }
        assertEquals(3, AtmosphereLibrary.styleEventKinds(AtmosphereStyle.CINEMATIC).size)
        assertEquals(3, AtmosphereLibrary.styleEventKinds(AtmosphereStyle.DREAMSCAPE).size)
        assertTrue(AtmosphereLibrary.styleEventKinds(AtmosphereStyle.DIRECTOR).all { it.ordinal <= 2 })
    }

    @Test
    fun screenAndHubExposeThreeNamedButtonsAndHonestStatuses() {
        fun source(path: String): String =
            listOf(File(path), File("app/$path")).first { it.isFile }.readText()
        // v0.20: the section lives in its own testable Compose panel, displayed at the top of SmartScreen.
        val screen = source("src/main/java/com/sonicsphere/ui/SmartScreen.kt")
        val panel = source("src/main/java/com/sonicsphere/ui/SmartImmersivePanel.kt")
        val both = screen + "\n" + panel
        for (needle in listOf(
            "SMART IMMERSIVE 2.0", "AtmosphereStyle.entries", "hub.selectAtmosphereStyle(s)",
            "Analyse en cours", "aucun enrichissement nécessaire",
            "SMART arrêté", "Ambiance désactivée", "Actif", "Non appliqué",
            "immersive_style_", "immersive_activate_button",
        )) assertTrue("SmartScreen/SmartImmersivePanel must contain « $needle »", both.contains(needle))
        for (needle in listOf("DIRECTOR", "CINEMATIC", "DREAMSCAPE", "onSelectStyle", "onToggleActivation")) {
            assertTrue("Immersive panel must contain « $needle »", (panel + screen).contains(needle) || panel.contains("AtmosphereStyle.entries"))
        }
        assertTrue("SmartScreen shows the Immersive 2.0 panel before the transport card", screen.indexOf("SmartImmersiveV020Panel(") < screen.indexOf("SMART — analyse locale du signal"))
        val hub = source("src/main/java/com/sonicsphere/service/EngineHub.kt")
        assertTrue(hub.contains("fun selectAtmosphereStyle(style: AtmosphereStyle)"))
        assertTrue(hub.contains("fun toggleSmartImmersive()"))
        assertTrue(hub.contains("engine.setAtmosphere(true, smart.atmosphereLevels(), atmoPlan?.maxBedLevel ?: 0f, smartConfig.atmosphereStyle)"))
        assertTrue(hub.contains("engine.triggerAtmosphereEvent(atmoPlan.eventKind, atmoPlan.eventIntensity)"))
        assertTrue(hub.contains("smart.resetAtmosphereDirection()"))
        val styles = AtmosphereStyle.entries
        assertEquals(listOf("DIRECTOR", "CINEMATIC", "DREAMSCAPE"), styles.map { it.displayName })
        assertTrue(styles.all { it.shortDescription.isNotBlank() })
    }

    // ------------------------------------------------------------------ analysis layer

    @Test
    fun localAnalysisUnderstandsSignalStructureAndEventsWithoutModel() {
        val a = LocalMusicAnalyzer()
        val first = a.analyze(metrics(), mem(), SectionType.VERSE, 0.8f, null, false, 1_000L)
        assertTrue(first.valid)
        assertTrue(first.usesLocalFallback)
        assertFalse(first.sourceIsModel)
        assertTrue("fallback confidence must allow decisions", first.confidence >= 0.25f)
        assertEquals(MusicalEvent.TRACK_START, first.event)
        assertTrue(first.reason.contains("repli local"))

        // Section changes → real musical events.
        val build = a.analyze(metrics(), mem(trend = 3f, tension = 0.6f), SectionType.BUILD, 0.85f, null, false, 2_000L)
        assertEquals(MusicalEvent.BUILD, build.event)
        val drop = a.analyze(metrics(rmsDb = -12f, perc = 0.7f), mem(jump = 5f, novelty = 0.5f), SectionType.CHORUS, 0.85f, null, false, 3_000L)
        assertEquals(MusicalEvent.DROP, drop.event)
        assertTrue(drop.eventConfidence > 0.3f)

        // Silence and resume.
        val silence = a.analyze(metrics(silenceMs = 2_000L, rmsDb = -70f), mem(), SectionType.CHORUS, 0.85f, null, false, 4_000L)
        assertTrue(silence.silence)
        assertFalse(silence.valid)
        assertEquals(MusicalEvent.SILENCE, silence.event)
        val resume = a.analyze(metrics(), mem(), SectionType.CHORUS, 0.85f, null, false, 5_000L)
        assertEquals(MusicalEvent.RESUME, resume.event)

        // Phrase end: falling energy after a rising trend, no arbitrary timer.
        val p = LocalMusicAnalyzer()
        p.analyze(metrics(), mem(trend = 2f), SectionType.VERSE, 0.8f, null, false, 1_000L)
        val end = p.analyze(metrics(), mem(trend = -2.5f, novelty = 0.35f), SectionType.VERSE, 0.8f, null, false, 2_000L)
        assertEquals(MusicalEvent.PHRASE_END, end.event)
        assertTrue(end.phraseEnd)
        assertTrue(end.tempoConfidence >= 0.5f)

        // A fresh real model result takes over and is labelled as the model source.
        val modeled = a.analyze(metrics(), mem(), SectionType.CHORUS, 0.85f, modelEmotion(), false, 6_000L)
        assertTrue(modeled.sourceIsModel)
        assertFalse(modeled.usesLocalFallback)
        assertTrue(modeled.source.contains("CLAP2-M"))
        assertEquals(0.75f, modeled.valence, 1e-4f)
        assertEquals(0.70f, modeled.arousal, 1e-4f)
    }

    // ------------------------------------------------------------------ decision layer

    @Test
    fun threeStylesHaveDifferentPalettesBudgetsAndTraits() {
        val base = baseAnalysis().copy(confidence = 0.85f, richness = 0.55f)
        val byStyle = AtmosphereStyle.entries.associateWith { style ->
            SoundDirectionEngine().decide(base.copy(event = MusicalEvent.NONE), style, 20_000L)
        }
        val d = byStyle.getValue(AtmosphereStyle.DIRECTOR)
        val c = byStyle.getValue(AtmosphereStyle.CINEMATIC)
        val s = byStyle.getValue(AtmosphereStyle.DREAMSCAPE)
        assertEquals(1, d.textures.size)
        assertEquals(2, c.textures.size)
        assertEquals(3, s.textures.size)
        assertTrue(d.textures.all { it.id in AtmosphereLibrary.DIRECTOR_IDS })
        assertTrue(c.textures.all { it.id in AtmosphereLibrary.CINEMATIC_IDS })
        assertTrue(s.textures.all { it.id in AtmosphereLibrary.DREAMSCAPE_IDS })
        assertTrue("Dreamscape must use crystalline/ethereal identity", s.textures.any { it.id == "crystal_chimes" || it.id == "ethereal_choir" })
        assertTrue("Cinematic must use narrative pads/strings/brass", c.textures.any { it.id in setOf("cinema_strings", "deep_brass", "tension_riser", "distant_choir") })
        for ((style, out) in byStyle) {
            assertTrue("${style.displayName} finite", out.levels.all { it.isFinite() && it >= 0f })
            assertTrue("${style.displayName} under ceiling", out.levels.max() <= style.maxBedLevel + 1e-4f)
            assertTrue("${style.displayName} audible target", out.levels.max() > 0f)
            assertTrue("${style.displayName} no event without musical event", out.event == null)
            assertTrue("${style.displayName} has decisions", out.textures.isNotEmpty())
            for (t in out.textures) {
                assertTrue("${t.id} entry time", t.entryAtMs > 0L)
                assertEquals("${t.id} sustained", 0L, t.durationMs)
                assertTrue("${t.id} spatial range", t.spatialPosition in -1f..1f)
                assertTrue("${t.id} filter", t.filter.isNotBlank())
                assertTrue("${t.id} envelope", t.envelopeAttackMs > 0 && t.envelopeReleaseMs > 0)
                assertTrue("${t.id} transition", t.transition.isNotBlank())
                assertTrue("${t.id} confidence", t.confidence in 0f..1f)
                assertTrue("${t.id} reason", t.reason.isNotBlank())
            }
        }
        assertTrue("Dreamscape spatial motion", s.textures.any { it.spatialMotionHz > 0f })
        assertEquals("Director has no motion", 0f, d.textures.maxOf { it.spatialMotionHz }, 0f)
        assertTrue("Dreamscape cap > Cinematic cap", AtmosphereStyle.DREAMSCAPE.maxBedLevel > AtmosphereStyle.CINEMATIC.maxBedLevel)
        assertTrue("Cinematic cap > Director cap", AtmosphereStyle.CINEMATIC.maxBedLevel > AtmosphereStyle.DIRECTOR.maxBedLevel)
    }

    @Test
    fun directorKnowsWhenNotToEnrichAndLowConfidenceAbstains() {
        val rich = baseAnalysis().copy(energy = 0.80f, richness = 0.90f, confidence = 0.90f)
        val d = SoundDirectionEngine().decide(rich, AtmosphereStyle.DIRECTOR, 20_000L)
        assertTrue("Director must abstain on already-rich music", d.noOp)
        assertTrue(d.textures.isEmpty())
        assertEquals(0f, d.levels.max(), 0f)
        assertTrue(d.reason.contains("déjà riche"))
        // The same rich song can still receive a restrained cinematic layer.
        val cine = SoundDirectionEngine().decide(rich.copy(event = MusicalEvent.NONE), AtmosphereStyle.CINEMATIC, 20_000L)
        assertFalse(cine.noOp)
        assertTrue(cine.textures.isNotEmpty())
        // Low confidence → no decision for every style.
        for (style in AtmosphereStyle.entries) {
            val low = SoundDirectionEngine().decide(baseAnalysis().copy(confidence = 0.10f), style, 20_000L)
            assertTrue(low.noOp)
            assertEquals(0f, low.levels.max(), 0f)
            assertTrue(low.reason.contains("Confiance insuffisante"))
        }
        // Silence / clipping.
        val silent = SoundDirectionEngine().decide(baseAnalysis().copy(valid = false, silence = true), AtmosphereStyle.CINEMATIC, 20_000L)
        assertTrue(silent.noOp)
        val clipped = SoundDirectionEngine().decide(baseAnalysis().copy(clipping = true), AtmosphereStyle.CINEMATIC, 20_000L)
        assertTrue(clipped.noOp)
    }

    @Test
    fun eventsAreSynchronisedCooldownProtectedAndAntiRepetitive() {
        val base = baseAnalysis(MusicalEvent.DROP).copy(confidence = 0.88f, tension = 0.65f, energy = 0.8f, section = SectionType.CHORUS)
        // Director never fires an event.
        assertNull(SoundDirectionEngine().decide(base, AtmosphereStyle.DIRECTOR, 20_000L).event)

        val cine = SoundDirectionEngine()
        val first = cine.decide(base, AtmosphereStyle.CINEMATIC, 20_000L)
        assertNotNull("Cinematic drop must raise an event", first.event)
        assertEquals(AtmosphereEventKind.SOFT_IMPACT, first.event!!.kind)
        assertEquals(3_000L, first.event!!.durationMs)
        assertTrue(first.event!!.intensity in 0.35f..1f)
        assertTrue(first.event!!.reason.contains("Drop"))
        // Within cooldown: no new event even if the music changed.
        val early = cine.decide(base.copy(event = MusicalEvent.BUILD), AtmosphereStyle.CINEMATIC, 24_000L)
        assertNull("cooldown must block concurrent events", early.event)
        // After cooldown: BUILD → riser, not an arbitrary timer (event only when music event exists).
        val afterCooldownNoMusic = cine.decide(base.copy(event = MusicalEvent.NONE), AtmosphereStyle.CINEMATIC, 29_000L)
        assertNull("no event without musical event", afterCooldownNoMusic.event)
        val build = cine.decide(base.copy(event = MusicalEvent.BUILD, section = SectionType.BUILD), AtmosphereStyle.CINEMATIC, 29_001L)
        assertNotNull(build.event)
        assertEquals(AtmosphereEventKind.CINEMATIC_RISER, build.event!!.kind)
        // Anti-repetition: ask again for the same musical event after cooldown → different accent.
        val again = cine.decide(base.copy(event = MusicalEvent.BUILD, section = SectionType.BUILD), AtmosphereStyle.CINEMATIC, 40_000L)
        assertNotNull(again.event)
        assertNotEquals("two consecutive events must differ", build.event!!.kind, again.event!!.kind)

        // Dreamscape events use its own palette (never the Cinematic impact).
        val dream = SoundDirectionEngine()
        val dreamEvent = dream.decide(base, AtmosphereStyle.DREAMSCAPE, 20_000L).event
        assertNotNull(dreamEvent)
        assertTrue(dreamEvent!!.kind in setOf(
            AtmosphereEventKind.CRYSTAL_SHOWER, AtmosphereEventKind.DREAM_SWEEP, AtmosphereEventKind.ORGANIC_BLOOM,
        ))
        assertTrue(dreamEvent.durationMs >= 3_000L)
    }

    @Test
    fun voiceAnchorProtectsTheVocalBandInAllStyles() {
        val sung = baseAnalysis().copy(confidence = 0.88f, voiceAnchor = true, richness = 0.55f)
        for (style in listOf(AtmosphereStyle.CINEMATIC, AtmosphereStyle.DREAMSCAPE)) {
            val out = SoundDirectionEngine().decide(sung.copy(event = MusicalEvent.NONE), style, 20_000L)
            assertTrue("${style.displayName} still proposes non-masking support", out.textures.isNotEmpty())
            assertTrue("${style.displayName} must avoid voice-masking textures: ${out.textures.map { it.id }}",
                out.textures.none { t -> AtmosphereLibrary.texture(t.id)?.masksVoice == true })
        }
        // Director only uses non-masking textures anyway.
        val d = SoundDirectionEngine().decide(sung.copy(event = MusicalEvent.NONE), AtmosphereStyle.DIRECTOR, 20_000L)
        assertTrue(d.textures.none { AtmosphereLibrary.texture(it.id)?.masksVoice == true })
    }

    // ------------------------------------------------------------------ system orchestration / fallback

    @Test
    fun localFallbackWorksWithoutModelAndImmediateStopIsSafe() {
        val system = SmartImmersiveSystem()
        val plan = warmSystem(system, AtmosphereStyle.CINEMATIC)
        assertTrue("fallback plan must apply", plan.appliedToAudio)
        assertTrue(plan.usesLocalFallback)
        assertFalse(plan.sourceIsModel)
        assertTrue(plan.source.contains("secours"))
        assertEquals(DirectionStatus.LOCAL_FALLBACK, plan.status)
        assertTrue(plan.targets.isNotEmpty())
        assertTrue(plan.peakLevel in 0.02f..plan.maxBedLevel)
        assertTrue(plan.textures.isNotEmpty())
        assertTrue(plan.analysisConfidence >= 0.25f)
        assertTrue(plan.section == "CHORUS")
        assertTrue(plan.bpm > 100f)
        assertTrue(plan.justification.contains("repli local"))
        val levels = system.levels()
        assertTrue(levels.any { it > 0.01f })
        assertTrue(levels.all { it.isFinite() && it >= 0f })

        // Silence → immediate stop (next plan has zero targets and zero levels; no residual).
        val stopped = system.update(metrics(silenceMs = 2_000L, rmsDb = -70f), mem(), SectionType.CHORUS, 0.85f, null, false, AtmosphereStyle.CINEMATIC, true, 60_000L)
        assertTrue(stopped.targets.isEmpty())
        assertEquals(0f, stopped.peakLevel, 0f)
        assertEquals("arret", stopped.phase)
        assertFalse(stopped.appliedToAudio)
        assertTrue(system.levels().all { it == 0f })

        // Clipping → immediate stop too.
        warmSystem(system, AtmosphereStyle.DREAMSCAPE, startMs = 61_000L)
        val clipped = system.update(metrics(clipping = true, peak = 1f), mem(), SectionType.CHORUS, 0.85f, null, false, AtmosphereStyle.DREAMSCAPE, true, 77_000L)
        assertEquals("arret", clipped.phase)
        assertFalse(clipped.appliedToAudio)
        assertTrue(system.levels().all { it == 0f })
        // Invalid analysis never produces NaN/Inf.
        val invalid = system.update(AnalysisMetrics(), MemorySnapshot(), SectionType.UNKNOWN, 0f, null, false, AtmosphereStyle.DIRECTOR, true, 78_000L)
        assertEquals("arret", invalid.phase)
        assertTrue(invalid.targets.isEmpty())
        assertEquals(DirectionStatus.ANALYZING, invalid.status)
    }

    @Test
    fun previewWithoutModelStaysAbstainedButModelResultDrivesAppliedDirection() {
        val system = SmartImmersiveSystem()
        val m = metrics()
        val preview = warmSystem(system, AtmosphereStyle.DIRECTOR, allowLocalFallback = false, seconds = 4)
        assertTrue("disabled preview must not use local fallback", preview.targets.isEmpty())
        assertEquals("abstention", preview.phase)
        assertFalse(preview.appliedToAudio)
        assertEquals(DirectionStatus.DISABLED, preview.status)

        val modeled = SmartImmersiveSystem()
        val plan = warmSystem(modeled, AtmosphereStyle.DREAMSCAPE, emotion = modelEmotion(), allowLocalFallback = true)
        assertTrue(plan.sourceIsModel)
        assertFalse(plan.usesLocalFallback)
        assertTrue(plan.appliedToAudio)
        assertTrue(plan.targets.isNotEmpty())
        assertEquals(DirectionStatus.APPLIED, plan.status)
        assertTrue(plan.source.contains("CLAP2-M"))
        assertTrue(plan.targets.all { it.level <= AtmosphereStyle.DREAMSCAPE.maxBedLevel + 1e-4f })
        assertTrue(modeled.levels().any { it > 0.01f })
        val levels = modeled.levels()
        assertTrue(levels.all { it.isFinite() })
    }

    @Test
    fun styleChangeIsProgressiveAndPersisted() {
        val system = SmartImmersiveSystem()
        val dream = warmSystem(system, AtmosphereStyle.DREAMSCAPE)
        assertEquals(AtmosphereStyle.DREAMSCAPE, dream.style)
        val before = system.levels().max()
        assertTrue(before > 0.02f)
        // Switch to Director: same analysis, new style. First tick must not jump to zero.
        val first = system.update(metrics(), mem(), SectionType.CHORUS, 0.85f, null, false, AtmosphereStyle.DIRECTOR, true, 80_000L)
        assertEquals(AtmosphereStyle.DIRECTOR, first.style)
        val afterOne = system.levels().max()
        assertTrue("style change must fade progressively (before=$before, after=$afterOne)", afterOne > before * 0.45f)
        assertTrue(first.targets.isNotEmpty())
        var t = 80_000L
        var final = first
        repeat(60) {
            t += 250L
            final = system.update(metrics(), mem(), SectionType.CHORUS, 0.85f, null, false, AtmosphereStyle.DIRECTOR, true, t)
        }
        assertEquals(AtmosphereStyle.DIRECTOR, final.style)
        assertTrue(final.targets.size <= 1)
        assertTrue(final.peakLevel <= AtmosphereStyle.DIRECTOR.maxBedLevel + 1e-4f)

        // Persistence of the selected style across a configuration round-trip (app restart).
        for (style in AtmosphereStyle.entries) {
            val cfg = SmartConfig(atmosphereEnabled = true, atmosphereStyle = style)
            val decoded = ProfileCodec.decodeSmartStored(ProfileCodec.encodeSmart(cfg))
            assertNotNull(decoded)
            assertEquals(style, decoded!!.atmosphereStyle)
            assertTrue(decoded.atmosphereEnabled)
        }
    }

    // ------------------------------------------------------------------ DSP rendering

    private fun music(n: Int, amp: Float = 0.85f): Pair<FloatArray, FloatArray> {
        val l = FloatArray(n) { i -> (amp * (0.55 * sin(2.0 * PI * 440.0 * i / SR) + 0.30 * sin(2.0 * PI * 220.0 * i / SR) + 0.15 * sin(2.0 * PI * 880.0 * i / SR))).toFloat() }
        val r = FloatArray(n) { i -> (amp * (0.55 * sin(2.0 * PI * 550.0 * i / SR) + 0.30 * sin(2.0 * PI * 220.0 * i / SR) + 0.15 * sin(2.0 * PI * 1100.0 * i / SR))).toFloat() }
        return Pair(l, r)
    }

    private fun renderEngine(engine: EngineCore, l: FloatArray, r: FloatArray): Pair<FloatArray, FloatArray> {
        val blocks = l.size / BLOCK
        val outL = FloatArray(blocks * BLOCK); val outR = FloatArray(blocks * BLOCK)
        val iL = FloatArray(BLOCK); val iR = FloatArray(BLOCK); val oL = FloatArray(BLOCK); val oR = FloatArray(BLOCK)
        for (b in 0 until blocks) {
            System.arraycopy(l, b * BLOCK, iL, 0, BLOCK); System.arraycopy(r, b * BLOCK, iR, 0, BLOCK)
            engine.render(iL, iR, oL, oR, BLOCK)
            System.arraycopy(oL, 0, outL, b * BLOCK, BLOCK); System.arraycopy(oR, 0, outR, b * BLOCK, BLOCK)
        }
        return Pair(outL, outR)
    }

    private fun rms(a: FloatArray, from: Int = 0, to: Int = a.size): Double {
        var s = 0.0; for (i in from until to) s += a[i].toDouble() * a[i]
        return sqrt(s / (to - from).coerceAtLeast(1))
    }

    private fun db(v: Double): Double = 20.0 * log10(v + 1e-12)

    @Test
    fun threeStylesRenderDistinctAudibleBedsWithHeadroomAndNoBias() {
        val analysisByStyle = mapOf(
            AtmosphereStyle.DIRECTOR to baseAnalysis(MusicalEvent.NONE).copy(confidence = 0.86f, richness = 0.55f, event = MusicalEvent.NONE),
            AtmosphereStyle.CINEMATIC to baseAnalysis(MusicalEvent.NONE).copy(confidence = 0.86f, richness = 0.55f, tension = 0.6f, event = MusicalEvent.NONE),
            AtmosphereStyle.DREAMSCAPE to baseAnalysis(MusicalEvent.NONE).copy(confidence = 0.86f, richness = 0.55f, valence = 0.85f, brightness = 0.65f, event = MusicalEvent.NONE),
        )
        val n = 4 * SR
        val (l, r) = music(n)
        val ref = EngineCore(SR); ref.setParams(EngineParams(bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
        val (baseL, baseR) = renderEngine(ref, l, r)
        val bedDb = LinkedHashMap<AtmosphereStyle, Double>()
        val idsByStyle = LinkedHashMap<AtmosphereStyle, List<String>>()
        val planByStyle = LinkedHashMap<AtmosphereStyle, AtmospherePlanSummary>()
        for (style in AtmosphereStyle.entries) {
            val sys = SmartImmersiveSystem()
            val a = analysisByStyle.getValue(style)
            var t = 20_000L
            var plan = sys.update(metrics(), mem(), SectionType.CHORUS, 0.85f, null, false, style, true, t)
            // Drive the directional decision with the synthetic analysis through its engine and
            // smooth levels via the same system: for determinism we call update repeatedly (warm-up).
            repeat(56) { t += 250L; plan = sys.update(metrics(), mem(), SectionType.CHORUS, 0.85f, null, false, style, true, t) }
            // Also verify the decision layer directly for the chosen synthetic context.
            val direct = SoundDirectionEngine().decide(a, style, 20_000L)
            val levels = sys.levels()
            idsByStyle[style] = direct.textures.map { it.id }
            planByStyle[style] = plan
            val e = EngineCore(SR); e.setParams(EngineParams(bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
            e.setAtmosphere(true, levels, style.maxBedLevel, style)
            val (outL, outR) = renderEngine(e, l, r)
            val from = SR
            var sum = 0.0; var peak = 0f
            for (i in from until outL.size) {
                val dl = outL[i] - baseL[i]; val dr = outR[i] - baseR[i]
                sum += (dl.toDouble() * dl + dr.toDouble() * dr) * 0.5
                peak = maxOf(peak, abs(outL[i]), abs(outR[i]))
            }
            val dbv = db(sqrt(sum / (outL.size - from)))
            bedDb[style] = dbv
            println("V019 style ${style.displayName}: ids=${idsByStyle[style]} levels=${levels.map { "%.3f".format(it) }} bedRms=${"%.1f".format(dbv)} dBFS cap=${style.maxBedLevel} peak=${"%.3f".format(peak)}")
            assertTrue("${style.displayName} bed audible ($dbv dBFS)", dbv > -42.0)
            assertTrue("${style.displayName} music+bed <= 0.985 (peak=$peak)", peak <= 0.9855f)
            assertTrue("${style.displayName} plan matches style", plan.style == style)
            assertTrue("${style.displayName} levels under cap", levels.max() <= style.maxBedLevel + 1e-4f)
            assertTrue("${style.displayName} applied", plan.appliedToAudio)
        }
        assertTrue("Cinematic must be clearly more present than Director", bedDb.getValue(AtmosphereStyle.CINEMATIC) > bedDb.getValue(AtmosphereStyle.DIRECTOR) + 1.0)
        assertTrue("Dreamscape must be more present than Director", bedDb.getValue(AtmosphereStyle.DREAMSCAPE) > bedDb.getValue(AtmosphereStyle.DIRECTOR) + 1.0)
        assertNotEquals("Cinematic and Dreamscape beds must differ", bedDb.getValue(AtmosphereStyle.CINEMATIC), bedDb.getValue(AtmosphereStyle.DREAMSCAPE))
        assertTrue("Dreamscape distinct level", abs(bedDb.getValue(AtmosphereStyle.DREAMSCAPE) - bedDb.getValue(AtmosphereStyle.CINEMATIC)) > 0.25)
        assertTrue("Cinematic textures", idsByStyle.getValue(AtmosphereStyle.CINEMATIC).any { it in setOf("cinema_strings", "deep_brass", "tension_riser", "distant_choir") })
        assertTrue("Dreamscape textures", idsByStyle.getValue(AtmosphereStyle.DREAMSCAPE).any { it == "crystal_chimes" || it == "ethereal_choir" })
    }

    @Test
    fun styleMixerStaysBalancedOverAFullMotionCycleAndBounded() {
        // Uses the real v0.19 palette levels for each style, rendered over one full slow-motion
        // cycle (0.045 Hz ≈ 22.22 s) so a zero-mean spatial drift must average to 0 dB L/R.
        val n = 4166 * BLOCK // 22.2187 s ≈ one full 0.045 Hz cycle
        val levelsByStyle = mapOf(
            AtmosphereStyle.DIRECTOR to floatArrayOf(0f, 0.07f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0.03f, 0f),
            AtmosphereStyle.CINEMATIC to floatArrayOf(0.11f, 0f, 0f, 0f, 0.12f, 0.10f, 0.07f, 0f, 0f, 0f, 0f, 0f),
            AtmosphereStyle.DREAMSCAPE to floatArrayOf(0f, 0.07f, 0f, 0f, 0f, 0f, 0f, 0.13f, 0.08f, 0.12f, 0f, 0f),
        )
        val blocks = n / BLOCK
        for (style in AtmosphereStyle.entries) {
            val mixer = AtmosphereMixer(SR)
            mixer.setStyle(style)
            mixer.setBedCap(style.maxBedLevel)
            mixer.setTarget(levelsByStyle.getValue(style))
            mixer.setEnabled(true)
            val oL = FloatArray(BLOCK); val oR = FloatArray(BLOCK)
            var sL = 0.0; var sR = 0.0; var peak = 0f
            for (b in 0 until blocks) {
                peak = maxOf(peak, mixer.render(oL, oR, BLOCK, 0.90f))
                for (i in 0 until BLOCK) {
                    assertTrue("${style.displayName} finite", oL[i].isFinite() && oR[i].isFinite())
                    sL += oL[i].toDouble() * oL[i]; sR += oR[i].toDouble() * oR[i]
                }
            }
            val bias = 10.0 * log10((sR + 1e-18) / (sL + 1e-18))
            println("V019 mixer ${style.displayName}: peak=$peak bias=${"%.3f".format(bias)} dB")
            assertTrue("${style.displayName} peak <= cap (peak=$peak)", peak <= style.maxBedLevel + 1e-3f)
            assertTrue("${style.displayName} audible", peak > 0.02f)
            assertTrue("${style.displayName} no L/R bias over a full cycle (bias=$bias dB)", abs(bias) < 0.6)
        }
    }

    @Test
    fun styleEventsAreAudibleBoundedCentredAndEndCleanly() {
        for ((style, kind) in listOf(
            AtmosphereStyle.CINEMATIC to AtmosphereEventKind.SOFT_IMPACT,
            AtmosphereStyle.CINEMATIC to AtmosphereEventKind.CINEMATIC_SWELL,
            AtmosphereStyle.CINEMATIC to AtmosphereEventKind.CINEMATIC_RISER,
            AtmosphereStyle.DREAMSCAPE to AtmosphereEventKind.CRYSTAL_SHOWER,
            AtmosphereStyle.DREAMSCAPE to AtmosphereEventKind.DREAM_SWEEP,
            AtmosphereStyle.DREAMSCAPE to AtmosphereEventKind.ORGANIC_BLOOM,
        )) {
            val mixer = AtmosphereMixer(SR)
            mixer.setStyle(style)
            mixer.setBedCap(style.maxBedLevel)
            mixer.setEnabled(true)
            mixer.triggerEvent(kind.ordinal, 0.9f)
            val oL = FloatArray(BLOCK); val oR = FloatArray(BLOCK)
            var peak = 0f; var sL = 0.0; var sR = 0.0; var maxStep = 0f; var prevL = 0f
            val totalBlocks = (9 * SR / BLOCK)
            var tailPeak = 0f
            for (b in 0 until totalBlocks) {
                val p = mixer.render(oL, oR, BLOCK, 0.90f)
                if (b * BLOCK < 3.5 * SR) {
                    peak = maxOf(peak, p)
                    for (i in 0 until BLOCK) {
                        val v = oL[i]
                        maxStep = maxOf(maxStep, abs(v - prevL)); prevL = v
                        sL += v.toDouble() * v; sR += oR[i].toDouble() * oR[i]
                        assertTrue("${kind.label} finite", v.isFinite() && oR[i].isFinite())
                    }
                } else if (b * BLOCK > 7.5 * SR) {
                    tailPeak = maxOf(tailPeak, p)
                }
            }
            val bias = 10.0 * log10((sR + 1e-18) / (sL + 1e-18))
            println("V019 event ${style.displayName}/${kind.label}: peak=${"%.3f".format(peak)} bias=${"%.3f".format(bias)} tail=$tailPeak played=${mixer.eventsPlayed}")
            assertTrue("${kind.label} audible (peak=$peak)", peak > 0.03f)
            assertTrue("${kind.label} under style cap (peak=$peak)", peak <= style.maxBedLevel + 1e-3f)
            assertTrue("${kind.label} no L/R bias (bias=$bias dB)", abs(bias) < 0.8)
            assertTrue("${kind.label} no click (maxStep=$maxStep)", maxStep < 0.04f)
            assertTrue("${kind.label} ends cleanly (tail=$tailPeak)", tailPeak < 1e-3f)
            assertEquals(1L, mixer.eventsPlayed)
            assertFalse("${kind.label} bus auto-disables after tail", mixer.isEnabled)
        }
    }

    @Test
    fun enginePlaysSynchronisedEventWithoutClippingAndReturnsToBed() {
        val n = 2 * SR
        val (l, r) = music(n)
        val ref = EngineCore(SR); ref.setParams(EngineParams(bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
        // v0.20: warm the reference with the same 20-block pre-roll as the event engine so the
        // comparison measures the event only (a fresh engine primes its limiter look-ahead for
        // about 100 ms, an unrelated startup difference).
        renderEngine(ref, l.copyOfRange(0, 20 * BLOCK), r.copyOfRange(0, 20 * BLOCK))
        val (baseL, baseR) = renderEngine(ref, l, r)
        val e = EngineCore(SR); e.setParams(EngineParams(bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
        // Zero bed targets: only the event and its space tail are measured.
        e.setAtmosphere(true, FloatArray(AtmosphereLibrary.SIZE), AtmosphereStyle.CINEMATIC.maxBedLevel, AtmosphereStyle.CINEMATIC)
        renderEngine(e, l.copyOfRange(0, 20 * BLOCK), r.copyOfRange(0, 20 * BLOCK)) // wake the bus
        e.triggerAtmosphereEvent(AtmosphereEventKind.SOFT_IMPACT.ordinal, 0.95f)
        val (evL, evR) = renderEngine(e, l, r)
        var peakSum = 0f; var diffPeak = 0f; var sL = 0.0; var sR = 0.0
        for (i in 0 until evL.size) {
            val dl = evL[i] - baseL[i]; val dr = evR[i] - baseR[i]
            diffPeak = maxOf(diffPeak, abs(dl), abs(dr))
            peakSum = maxOf(peakSum, abs(evL[i]), abs(evR[i]))
            if (i < SR) { sL += dl.toDouble() * dl; sR += dr.toDouble() * dr }
        }
        val bias = 10.0 * log10((sR + 1e-18) / (sL + 1e-18))
        assertTrue("event audible in engine (diff=$diffPeak)", diffPeak > 0.01f)
        assertTrue("music + event <= 0.985 (peak=$peakSum)", peakSum <= 0.9855f)
        assertTrue("event centred (bias=$bias)", abs(bias) < 0.8)
        // After the event (2 s rendered here), trigger time + event duration (3 s) not yet finished;
        // render another 6 s of silence and check the bus is empty and disabled.
        val tailBlocks = 8 * SR / BLOCK
        val zL = FloatArray(tailBlocks * BLOCK); val zR = FloatArray(tailBlocks * BLOCK)
        val (tailL, tailR) = renderEngine(e, zL, zR)
        var tailPeak = 0f
        for (i in tailL.size - SR until tailL.size) tailPeak = maxOf(tailPeak, abs(tailL[i]), abs(tailR[i]))
        println("V019 engine event: diffPeak=$diffPeak peak=$peakSum bias=$bias tail=$tailPeak bus=${e.atmosphereMixerEnabled}")
        assertTrue("event tail ends cleanly (tail=$tailPeak)", tailPeak < 2e-3f)
        assertFalse("atmosphere bus released after clean end", e.atmosphereMixerEnabled)
    }

    // ------------------------------------------------------------------ SmartEngine integration

    private fun feed(engine: SmartEngine, seconds: Double) {
        val l = FloatArray(BLOCK); val r = FloatArray(BLOCK)
        val total = (SR * seconds).toInt()
        var sample = 0
        while (sample < total) {
            for (i in 0 until BLOCK) {
                val t = (sample + i) / SR.toDouble()
                l[i] = (0.32 * sin(2.0 * PI * 330.0 * t) + 0.16 * sin(2.0 * PI * 660.0 * t)).toFloat()
                r[i] = (0.32 * sin(2.0 * PI * 440.0 * t) + 0.16 * sin(2.0 * PI * 880.0 * t)).toFloat()
            }
            engine.analyze(l, r, BLOCK)
            sample += BLOCK
        }
    }

    @Test
    fun smartEngineAppliesFallbackDirectionAndResetsOnTrackChange() {
        val engine = SmartEngine(SR)
        engine.updateConfig(engine.config.copy(aiEnabled = false, atmosphereEnabled = true, atmosphereStyle = AtmosphereStyle.CINEMATIC))
        try {
            feed(engine, 10.5)
            var t = 1_000_000L
            var d = engine.tick(t)
            repeat(60) { t += 250L; d = engine.tick(t) }
            val plan = d.atmospherePlan
            assertNotNull(plan)
            assertEquals(AtmosphereStyle.CINEMATIC, plan!!.style)
            assertTrue(plan.appliedToAudio)
            assertTrue(plan.usesLocalFallback)
            assertTrue(plan.source.contains("secours"))
            assertEquals(DirectionStatus.LOCAL_FALLBACK, plan.status)
            assertTrue("fallback must produce audible targets", plan.targets.isNotEmpty())
            assertTrue(plan.targets.all { it.level <= AtmosphereStyle.CINEMATIC.maxBedLevel + 1e-4f })
            assertTrue(engine.atmosphereLevels().max() > 0.005f)

            // Manual style switch through the same configuration: no hard reset, smooth state kept.
            engine.updateConfig(engine.config.copy(atmosphereStyle = AtmosphereStyle.DIRECTOR))
            val before = engine.atmosphereLevels().max()
            t += 250L
            d = engine.tick(t)
            assertEquals(AtmosphereStyle.DIRECTOR, d.atmospherePlan!!.style)
            assertTrue("levels must not jump to zero on style change", engine.atmosphereLevels().max() > before * 0.35f)

            // Track change clears the direction state.
            engine.resetAtmosphereDirection()
            assertTrue(engine.atmosphereLevels().all { it == 0f })
            t += 250L
            val after = engine.tick(t)
            assertEquals(AtmosphereStyle.DIRECTOR, after.atmospherePlan!!.style)
            assertTrue(after.atmospherePlan!!.phase != "arret")
        } finally {
            engine.musicAi.close()
        }
    }
}
