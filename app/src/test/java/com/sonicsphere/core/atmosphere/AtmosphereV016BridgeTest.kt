package com.sonicsphere.core.atmosphere

import com.sonicsphere.core.musicai.MoodScore
import com.sonicsphere.core.musicai.MusicEmotionAnalysis
import com.sonicsphere.core.smart.AnalysisMetrics
import com.sonicsphere.core.smart.Atmosphere
import com.sonicsphere.core.smart.AtmosphereHypothesis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM tests (v0.16) of the model → Artistic Atmosphere bridge and of the evolution conductor.
 * The v0.15 [AtmosphereDirector] behaviour is kept intact; [AtmosphereConductor] adds progressive
 * rise/removal, abstention and immediate stop. Nothing here touches audio.
 */
class AtmosphereV016BridgeTest {

    private fun metrics(rmsDb: Float = -18f, silenceMs: Long = 0L, clipping: Boolean = false): AnalysisMetrics =
        AnalysisMetrics().apply {
            valid = true
            this.rmsDb = rmsDb
            this.silenceMs = silenceMs
            this.clipping = clipping
            peak = 0.8f
        }

    private fun analysis(
        valenceRaw: Float,
        arousalRaw: Float,
        confidence: Float,
        dominant: String?,
        top: List<Pair<String, Float>> = emptyList(),
    ): MusicEmotionAnalysis {
        val moods = (0 until 40).map { i ->
            val (n, v) = top.getOrNull(i) ?: ("E$i" to 0.1f)
            MoodScore(n, v, (v / 5f).coerceIn(0f, 1f), v)
        }
        return MusicEmotionAnalysis(
            timestampMs = 1_000L, valid = true,
            valenceRaw = valenceRaw, valence = ((valenceRaw + 2f) / 4f).coerceIn(0f, 1f),
            arousalRaw = arousalRaw, arousal = (arousalRaw / 5f).coerceIn(0f, 1f),
            moods = moods, dominantMood = dominant,
            confidence = confidence, uncertainty = 1f - confidence, stability = 0.9f, windows = 3,
            latencyMs = 450f, change = 0f, transition = false,
            lastRawValence = valenceRaw, lastRawArousal = arousalRaw, modelLabel = "test",
        )
    }

    @Test
    fun withoutModelResultTheDirectorAbstains() {
        val cue = EmotionAtmosphereBridge.cue(metrics(), null, voiceAnchor = false, section = "VERSE", nowMs = 1_000L)
        assertTrue(cue.valence.isNaN())
        assertTrue(cue.arousal.isNaN())
        assertEquals(0f, cue.confidence, 0f)
        assertEquals("UNKNOWN", cue.atmosphere)
        assertFalse(cue.silence)
        val c = AtmosphereConductor()
        val s = c.update(cue, AtmosphereStyle.DIRECTOR)
        assertTrue(s.targets.isEmpty())
        assertEquals("abstention", s.phase)
        assertEquals(0f, s.peakLevel, 0f)
        assertFalse(s.appliedToAudio)
    }

    @Test
    fun hypothesesMapOnlyPredictedEmotionsAndStayBounded() {
        val em = analysis(
            valenceRaw = 1.0f, arousalRaw = 2.0f, confidence = 0.8f, dominant = "Contentment",
            top = listOf("Contentment" to 3.0f, "Sadness" to 1.0f, "Amusement" to 0.5f),
        )
        val h = EmotionAtmosphereBridge.hypotheses(em)
        val byName = h.associate { it.atmosphere to it.probability }
        // WARM: Contentment 0.6 * (0.5 + 0.5*0.8) = 0.54 ; INTIMATE: Sadness 0.2 * 0.9 = 0.18 ; PLAYFUL: 0.1*0.9 = 0.09
        assertEquals(0.54f, byName[Atmosphere.WARM]!!, 1e-4f)
        assertEquals(0.18f, byName[Atmosphere.INTIMATE]!!, 1e-4f)
        assertEquals(0.09f, byName[Atmosphere.PLAYFUL]!!, 1e-4f)
        assertEquals(Atmosphere.WARM, h[0].atmosphere)
        assertTrue(h.size <= 3)
        for (x in h) assertTrue(x.probability in 0f..1f)
        // No prediction -> no hypothesis at all (the bridge never invents one).
        assertTrue(EmotionAtmosphereBridge.hypotheses(null).isEmpty())
        assertTrue(EmotionAtmosphereBridge.hypotheses(em.copy(valid = false)).isEmpty())
        // Unknown names are ignored.
        val unknown = em.copy(moods = listOf(MoodScore("Inconnue", 5f, 1f, 5f)))
        assertTrue(EmotionAtmosphereBridge.hypotheses(unknown).isEmpty())
    }

    @Test
    fun conductorRisesProgressivelyThenReleasesProgressively() {
        val c = AtmosphereConductor()
        val em = analysis(valenceRaw = 1.6f, arousalRaw = 4.0f, confidence = 0.8f, dominant = "Contentment")
        // Warm-up: director needs a timestamp base; first call at t=1000 ms.
        val cue0 = EmotionAtmosphereBridge.cue(metrics(), em, false, "VERSE", 1_000L)
        val first = c.update(cue0, AtmosphereStyle.DIRECTOR)
        assertEquals("montee", first.phase)
        assertTrue(first.targets.size == 1)
        assertTrue(first.targets[0].level > 0f)
        var peak1s = 0f
        for (t in 1_100L..2_000L step 100L) {
            peak1s = c.update(EmotionAtmosphereBridge.cue(metrics(), em, false, "VERSE", t), AtmosphereStyle.DIRECTOR).peakLevel
        }
        var full = 0f
        for (t in 2_100L..20_000L step 100L) {
            full = c.update(EmotionAtmosphereBridge.cue(metrics(), em, false, "VERSE", t), AtmosphereStyle.DIRECTOR).peakLevel
        }
        assertTrue("la montée doit être progressive (1 s: $peak1s < cible $full)", peak1s > 0f && peak1s < full * 0.6f)
        assertTrue("la cible doit être atteinte après ~18 s (obtenu $full)", full > 0.05f)
        val held = c.update(EmotionAtmosphereBridge.cue(metrics(), em, false, "VERSE", 20_100L), AtmosphereStyle.DIRECTOR)
        assertEquals("maintien", held.phase)
        assertEquals("air_sheen", held.targets[0].id)
        assertEquals(0.8f, held.confidence, 1e-4f)
        assertFalse(held.appliedToAudio)

        // Model result disappears -> progressive removal (~12 s), no guess, no abrupt cut.
        var mid = 0f
        var t = 20_100L
        for (i in 1..150) {
            t += 100L
            val s = c.update(EmotionAtmosphereBridge.cue(metrics(), null, false, "VERSE", t), AtmosphereStyle.DIRECTOR)
            if (i == 5) { mid = s.peakLevel; assertEquals("retrait", s.phase); assertTrue(s.targets.isNotEmpty()) }
        }
        assertTrue("le retrait doit être progressif ($mid doit rester > 0 et < cible)", mid > 0f && mid < full)
        val end = c.update(EmotionAtmosphereBridge.cue(metrics(), null, false, "VERSE", t + 100L), AtmosphereStyle.DIRECTOR)
        assertEquals("abstention", end.phase)
        assertTrue(end.targets.isEmpty())
        assertEquals(0f, c.level(0), 0f)
    }

    @Test
    fun conductorStopsImmediatelyOnSilenceOrClippingAndOnStop() {
        val c = AtmosphereConductor()
        val em = analysis(valenceRaw = 1.6f, arousalRaw = 4.0f, confidence = 0.8f, dominant = "Contentment")
        var t = 1_000L
        repeat(120) { c.update(EmotionAtmosphereBridge.cue(metrics(), em, false, "VERSE", t), AtmosphereStyle.DIRECTOR); t += 100L }
        assertTrue(c.summary!!.peakLevel > 0f)
        val silent = c.update(EmotionAtmosphereBridge.cue(metrics(silenceMs = 2000L), em, false, "VERSE", t), AtmosphereStyle.DIRECTOR)
        assertEquals("arret", silent.phase)
        assertTrue(silent.targets.isEmpty())
        assertEquals(0f, c.level(0), 0f)
        t += 100L
        repeat(120) { c.update(EmotionAtmosphereBridge.cue(metrics(), em, false, "VERSE", t), AtmosphereStyle.DIRECTOR); t += 100L }
        assertTrue(c.summary!!.peakLevel > 0f)
        val clip = c.update(EmotionAtmosphereBridge.cue(metrics(clipping = true), em, false, "VERSE", t), AtmosphereStyle.DIRECTOR)
        assertEquals("arret", clip.phase)
        assertEquals(0f, clip.peakLevel, 0f)
        t += 100L
        repeat(120) { c.update(EmotionAtmosphereBridge.cue(metrics(), em, false, "VERSE", t), AtmosphereStyle.DIRECTOR); t += 100L }
        val stop = c.stop(t, "Analyse indisponible")
        assertEquals("arret", stop.phase)
        assertTrue(stop.targets.isEmpty())
        assertEquals(0f, c.level(0), 0f)
        assertEquals(0f, AtmosphereConductor().apply { reset() }.level(0), 0f)
    }

    @Test
    fun stylesCapLayerCountAndCinematicCanCombineTwoLayers() {
        val em = analysis(valenceRaw = 1.2f, arousalRaw = 4.5f, confidence = 0.9f, dominant = "Elation")
        val cue = EmotionAtmosphereBridge.cue(metrics(rmsDb = -14f), em, false, "CHORUS", 1_000L)
        val director = AtmosphereConductor()
        var t = 1_000L
        repeat(150) { director.update(cue.copy(timestampMs = t), AtmosphereStyle.DIRECTOR); t += 100L }
        val dPlan = director.summary!!
        assertEquals(AtmosphereStyle.DIRECTOR, dPlan.style)
        assertTrue("Director : au plus une texture", dPlan.targets.size == 1)
        assertTrue(dPlan.peakLevel <= AtmosphereStyle.DIRECTOR.maxBedLevel + 1e-5f)
        assertFalse(dPlan.appliedToAudio)

        val cine = AtmosphereConductor()
        t = 1_000L
        repeat(150) { cine.update(cue.copy(timestampMs = t), AtmosphereStyle.CINEMATIC); t += 100L }
        val cPlan = cine.summary!!
        assertEquals("Cinematic peut combiner deux couches", 2, cPlan.targets.size)
        assertTrue(cPlan.targets[0].level >= cPlan.targets[1].level)
        assertTrue(cPlan.peakLevel <= AtmosphereStyle.CINEMATIC.maxBedLevel + 1e-5f)
        assertTrue(cPlan.targets.all { it.level > 0f })

        // Dreamscape: never more than its cap (3), and never above its ceiling.
        val dream = AtmosphereConductor()
        t = 1_000L
        val dreamCue = EmotionAtmosphereBridge.cue(metrics(rmsDb = -12f), em, false, "CHORUS", t)
        repeat(150) { dream.update(dreamCue.copy(timestampMs = t), AtmosphereStyle.DREAMSCAPE); t += 100L }
        val drPlan = dream.summary!!
        assertTrue(drPlan.targets.size in 1..3)
        assertTrue(drPlan.peakLevel <= AtmosphereStyle.DREAMSCAPE.maxBedLevel + 1e-5f)
    }

    @Test
    fun voiceAnchorDucksVoiceBandTextures() {
        // Calm, low-valence-ish cue that would otherwise prefer night_haze / distant_choir.
        val em = analysis(valenceRaw = -0.4f, arousalRaw = 2.0f, confidence = 0.9f, dominant = "Contemplation")
        val m = metrics(rmsDb = -22f)
        val without = AtmosphereConductor()
        var t = 1_000L
        repeat(150) { without.update(EmotionAtmosphereBridge.cue(m, em, false, "VERSE", t), AtmosphereStyle.DIRECTOR); t += 100L }
        val idWithout = without.summary!!.targets.first().id
        val with = AtmosphereConductor()
        t = 1_000L
        repeat(150) { with.update(EmotionAtmosphereBridge.cue(m, em, true, "VERSE", t), AtmosphereStyle.DIRECTOR); t += 100L }
        val idWith = with.summary!!.targets.firstOrNull()?.id
        assertTrue("texture sans voix : $idWithout", idWithout in setOf("night_haze", "distant_choir", "sub_drone"))
        assertTrue("sous Voice Anchor, une texture de la bande voix est évitée (obtenu $idWith)", idWith == null || idWith == "sub_drone" || idWith == "air_sheen")
    }

    @Test
    fun directorStillRequiresMinimumConfidence() {
        val em = analysis(valenceRaw = 1.6f, arousalRaw = 4.0f, confidence = 0.10f, dominant = "Contentment")
        val cue = EmotionAtmosphereBridge.cue(metrics(), em, false, "VERSE", 1_000L)
        val c = AtmosphereConductor(minConfidence = 0.25f)
        val s = c.update(cue, AtmosphereStyle.DIRECTOR)
        assertTrue(s.targets.isEmpty())
        assertEquals("abstention", s.phase)
        // Low-confidence hypotheses stay bounded (no hypothesis under 0.08).
        val h = EmotionAtmosphereBridge.hypotheses(em.copy(confidence = 0.01f))
        for (x: AtmosphereHypothesis in h) assertTrue(x.probability >= 0.08f)
    }
}
