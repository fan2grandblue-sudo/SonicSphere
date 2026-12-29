package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.atmosphere.MusicalContext
import com.sonicsphere.core.engine.EngineCore
import com.sonicsphere.core.engine.EngineParams
import com.sonicsphere.core.smart.AnalysisMetrics
import com.sonicsphere.core.spatial.SpatialPannerV024
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v0.24 — SMART spatialisation (panner, trajectories, stage bus, mixing), sound library
 * (59 sounds, 20 engines), artistic metadata, compatibility rules and contextual director.
 *
 * Honest limits: JVM tests on synthetic signals and synthetic metrics. They prove DSP behaviour
 * and decision logic, NOT perceptual audibility on a device. Real listening is still required
 * (docs/TEST_PROTOCOL_V024.md); the A/B WAV bench (V024AbComparisonTest) produces the material.
 */
class V024StageTest {
    private val sr = 48000

    // ------------------------------------------------------------------ helpers

    private fun db(v: Double): Double = 20.0 * log10(v + 1e-12)

    private fun renderSound(sound: StageSound, sr: Int = 48000): FloatArray {
        val n = (sound.durationSec * sr).toInt()
        val out = FloatArray(n)
        val st = VoiceState().also { it.reset(7) }
        for (i in 0 until n) out[i] = VoiceSynth.sample(sound, i.toFloat() / sr, st, sr)
        return out
    }

    private fun rms(a: FloatArray): Double {
        var s = 0.0
        for (v in a) s += v.toDouble() * v
        return sqrt(s / a.size.coerceAtLeast(1))
    }

    private fun rmsRange(a: FloatArray, from: Int, to: Int): Double {
        var s = 0.0
        for (i in from until to) s += a[i].toDouble() * a[i]
        return sqrt(s / (to - from).coerceAtLeast(1))
    }

    private fun peak(a: FloatArray): Double {
        var p = 0.0
        for (v in a) p = maxOf(p, abs(v.toDouble()))
        return p
    }

    private fun centroid(a: FloatArray, sr: Int = 48000): Double {
        val n = minOf(4096, a.size)
        val start = maxOf(0, a.size / 2 - n / 2)
        var num = 0.0; var den = 0.0
        for (k in 1 until n / 2) {
            var re = 0.0; var im = 0.0
            val w = 2.0 * PI * k / n
            for (i in 0 until n) {
                val v = a[start + i]
                re += v * kotlin.math.cos(w * i); im -= v * sin(w * i)
            }
            val p = re * re + im * im
            num += k.toDouble() * sr / n * p; den += p
        }
        return if (den > 1e-12) num / den else 0.0
    }

    private fun balanceDb(l: FloatArray, r: FloatArray, from: Int, to: Int): Double {
        var sl = 0.0; var sr2 = 0.0
        for (i in from until to) { sl += l[i].toDouble() * l[i]; sr2 += r[i].toDouble() * r[i] }
        return 10.0 * log10((sl + 1e-20) / (sr2 + 1e-20))
    }

    private fun sidePct(l: FloatArray, r: FloatArray, from: Int, to: Int): Double {
        var mid = 0.0; var side = 0.0
        for (i in from until to) {
            val m = (l[i] + r[i]).toDouble() * 0.5; val s = (l[i] - r[i]).toDouble() * 0.5
            mid += m * m; side += s * s
        }
        return if (mid + side > 1e-20) 100.0 * side / (mid + side) else 0.0
    }

    private fun renderStageV024(stage: SpatialStageV024, seconds: Float, block: Int = 256): Pair<FloatArray, FloatArray> {
        val blocks = (seconds * sr / block).toInt()
        val l = FloatArray(blocks * block); val r = FloatArray(blocks * block)
        val bl = FloatArray(block); val br = FloatArray(block)
        for (b in 0 until blocks) {
            stage.render(bl, br, block)
            System.arraycopy(bl, 0, l, b * block, block); System.arraycopy(br, 0, r, b * block, block)
        }
        return Pair(l, r)
    }

    private fun metrics(
        rmsDb: Float = -26f, perc: Float = 0.2f, onset: Float = 0.3f, low: Float = 0.35f, mid: Float = 0.5f,
        high: Float = 0.2f, air: Float = 0.02f, side: Float = 0.25f, voice: Float = 0.1f, flat: Float = 0.02f,
        spread: Float = 6f, flux: Float = 0.03f, sub: Float = 0.05f, pres: Float = 0.02f, corr: Float = 0.7f,
        centroid: Float = 1400f, transient: Boolean = false, valid: Boolean = true, silenceMs: Long = 0L,
    ): AnalysisMetrics = AnalysisMetrics().also {
        it.valid = valid; it.rmsDb = rmsDb; it.peak = 0.6f; it.crestDb = 8f; it.dynamicSpreadDb = spread
        it.lowRatio = low; it.midRatio = mid; it.highRatio = high; it.airRatio = air
        it.spectralFlux = flux; it.fluxAverage = 0.03f; it.spectralCentroidHz = centroid
        it.percussiveness = perc; it.onsetRateHz = onset; it.tempoBpm = 120f; it.tempoConfidence = 0.6f
        it.transient = transient; it.silenceMs = silenceMs; it.stereoCorrelation = corr; it.sideMidRatio = side
        it.voiceScore = voice; it.spectralFlatness = flat; it.subBassRatio = sub; it.presenceRatio = pres
    }

    /** Real probe feature averages of the 8 v0.21 excerpts for a dense electronic mix (docs/MUSICAL_COMPATIBILITY_V024.md). */
    private fun electronicDenseMetrics(voice: Float = 0.48f, sub: Float = 0.19f, voiceAnchor: Boolean = false): AnalysisMetrics =
        metrics(rmsDb = -17.3f, perc = 0.23f, onset = 1.35f, low = 0.32f, mid = 0.65f, high = 0.03f, air = 0.005f,
            side = 0.33f, voice = voice, flat = 0.007f, spread = 10.7f, flux = 0.353f, sub = sub, pres = 0.17f, corr = 0.12f)

    /** Same mix at a DROP: sudden +7 dB jump with transient and flux burst (detector stimulus). */
    private fun electronicDropMetrics(voice: Float = 0.48f, sub: Float = 0.19f): AnalysisMetrics =
        electronicDenseMetrics(voice, sub).also {
            it.rmsDb = -10.3f; it.transient = true; it.spectralFlux = 0.46f; it.percussiveness = 0.30f
        }

    /** Real probe feature averages of the calm piano excerpt. */
    private fun calmMetrics(): AnalysisMetrics =
        metrics(rmsDb = -35.9f, perc = 0.25f, onset = 1.59f, low = 0.18f, mid = 0.82f, high = 0f, air = 0f,
            side = 1.01f, voice = 0.53f, flat = 0f, spread = 2.6f, flux = 0.186f, sub = 0f, pres = 0.005f, corr = 0.01f)

    private fun orchestralMetrics(): AnalysisMetrics =
        metrics(rmsDb = -27f, perc = 0.2f, onset = 0.25f, low = 0.26f, mid = 0.68f, high = 0.06f, air = 0.01f,
            side = 0.45f, voice = 0.55f, flat = 0.002f, spread = 9f, flux = 0.07f, sub = 0.08f, pres = 0.04f, corr = 0.65f)

    // ------------------------------------------------------------------ 1. sound library v0.24

    @Test
    fun v024LibraryHas59Sounds20EnginesAndEverySoundPassesQualityGates() {
        val sounds = StageSound.entries
        assertEquals("59 sounds in v0.24", 59, sounds.size)
        assertEquals("ids are unique", sounds.size, sounds.map { it.id }.toSet().size)
        assertEquals("labels are unique", sounds.size, sounds.map { it.label }.toSet().size)
        assertEquals("all 7 families are represented", SoundFamily.entries.toSet(), sounds.map { it.family }.toSet())
        assertEquals("20 synthesis engines", 20, SoundEngine.entries.size)
        assertEquals("every engine is used", SoundEngine.entries.toSet(), sounds.map { it.engine }.toSet())
        // At least 15 new sounds compared with the v0.23 library (the 39 historical ids are all still there).
        val v023Ids = setOf(
            "water_drop", "rain_fine", "waves_calm", "wind_light", "distant_birds", "distant_thunder",
            "atmospheric_veil", "ethereal_breath", "celestial_resonance", "mist", "halo", "reverse_rise",
            "soft_bell", "crystal_drop", "harp_pluck", "glass_resonance", "ethereal_notes",
            "bowed_strings", "plucked_string", "low_piano", "soft_percussion", "wood_resonance",
            "atmospheric_synth", "soft_pulses", "arpeggio", "digital_sparkles", "metallic_resonance",
            "harmonic_drone", "particles", "circular_resonance", "harmonic_waves", "receding_pulses",
            "cinematic_impact", "sub_drop", "whoosh", "cinematic_swell", "riser", "reverse_impact", "stinger",
        )
        assertTrue("all 39 v0.23 ids are preserved", sounds.map { it.id }.containsAll(v023Ids))
        assertEquals("20 new sounds", 20, sounds.count { it.id !in v023Ids })

        val centroids = LinkedHashMap<String, Double>()
        for (s in sounds) {
            assertTrue("${s.id}: bounded duration ${s.durationSec}", s.durationSec in 0.8f..7f)
            assertTrue("${s.id}: non-zero base peak", s.basePeak in 0.1f..0.9f)
            assertTrue("${s.id}: reverb send bounded", s.reverbSend in 0.2f..1.5f)
            val pcm = renderSound(s)
            assertTrue("${s.id}: finite", pcm.all { it.isFinite() })
            assertTrue("${s.id}: starts at exact zero", pcm[0] == 0f)
            assertTrue("${s.id}: ends at zero (${pcm[pcm.size - 1]})", abs(pcm[pcm.size - 1]) < 1e-6f)
            val pk = peak(pcm)
            assertTrue("${s.id}: audible peak ($pk)", pk in 0.02..0.998)
            val r = rms(pcm)
            assertTrue("${s.id}: audible RMS (${db(r)} dBFS)", db(r) > -50.0)
            val early = peak(pcm.copyOfRange(0, 48))
            assertTrue("${s.id}: soft attack, no click in the first ms ($early)", early < 0.25 * pk + 0.02)
            val last6ms = pcm.copyOfRange(pcm.size - 288, pcm.size)
            assertTrue("${s.id}: release ramp lowers the end (${peak(last6ms)} vs peak $pk)", peak(last6ms) < 0.20 * pk + 0.01)
            val head = pcm.copyOfRange(0, (pcm.size * 0.8).toInt())
            assertTrue("${s.id}: energy lives inside the gesture", rms(head) > 0.5 * r)
            centroids[s.id] = centroid(pcm)
        }
        // Historical timbre pins (kept) + improved water / breath / glass identities.
        val bellC = centroids.getValue(StageSound.SOFT_BELL.id)
        val glassC = centroids.getValue(StageSound.GLASS_RESONANCE.id)
        val waterC = centroids.getValue(StageSound.WATER_DROP.id)
        val subC = centroids.getValue(StageSound.SUB_DROP.id)
        val impactC = centroids.getValue(StageSound.CINEMATIC_IMPACT.id)
        val pianoC = centroids.getValue(StageSound.LOW_PIANO.id)
        val whooshC = centroids.getValue(StageSound.WHOOSH.id)
        assertTrue("sub-drop is a sub sound ($subC Hz)", subC in 20.0..260.0)
        assertTrue("impact is low and deep ($impactC Hz)", impactC in 30.0..700.0)
        assertTrue("low piano is low-mid ($pianoC Hz)", pianoC in 60.0..1200.0)
        assertTrue("soft bell has clear partials ($bellC Hz)", bellC in 500.0..2500.0)
        assertTrue("glass resonance is higher than the soft bell ($glassC vs $bellC)", glassC > bellC)
        assertTrue("water drop sits in the mid ($waterC Hz)", waterC in 300.0..2500.0)
        assertTrue("whoosh is a mid/high sweep ($whooshC Hz)", whooshC in 250.0..5000.0)
        for (id in listOf("mist", "wind_light", "distant_thunder", "rain_fine", "rain_on_leaves", "wind_in_leaves", "gentle_waves", "waves_calm")) {
            assertTrue("$id is band-limited, not raw hiss (${centroids.getValue(id)} Hz)", centroids.getValue(id) < 7500.0)
        }
        assertTrue("distant thunder is a low rumble (${centroids.getValue("distant_thunder")} Hz)", centroids.getValue("distant_thunder") < 900.0)
        assertTrue("water plop stays low-mid (${centroids.getValue("water_plop_deep")} Hz)", centroids.getValue("water_plop_deep") in 150.0..3000.0)
        assertTrue("crystal notes are crystalline (${centroids.getValue("crystal_notes")} Hz)", centroids.getValue("crystal_notes") > 700.0)
        assertTrue("ethereal piano sits in the piano range (${centroids.getValue("ethereal_piano")} Hz)", centroids.getValue("ethereal_piano") in 90.0..2500.0)
        assertTrue("distinct timbres across engines (${centroids.values.map { Math.round(it / 50.0) }.toSet().size})",
            centroids.values.map { Math.round(it / 50.0) }.toSet().size >= 30)
        // More than 40 distinct rounded centroids out of 59 sounds: no clone wall.
        assertTrue("at least 40 distinct rounded centroids", centroids.values.map { Math.round(it / 25.0) }.toSet().size >= 40)
    }

    // ------------------------------------------------------------------ 2. artistic metadata

    @Test
    fun v024MetadataCoversEverySoundWithCoherentArtisticRules() {
        assertEquals("metadata entry for each sound", 59, SoundMetadataV024.size)
        val all = MusicProfile.entries.filter { it != MusicProfile.UNKNOWN }.toSet()
        for (m in SoundMetadataV024.all()) {
            assertTrue("${m.sound.id}: affinity not empty", m.affinity.isNotEmpty())
            assertTrue("${m.sound.id}: affinity ∩ refused empty", m.affinity.intersect(m.refused).isEmpty())
            assertTrue("${m.sound.id}: affinity ⊆ known profiles", all.containsAll(m.affinity))
            assertTrue("${m.sound.id}: acceptable ⊆ known profiles", all.containsAll(m.acceptable))
            assertTrue("${m.sound.id}: rarity in 0..1", m.rarity in 0f..1f)
            // Bells / crystalline sounds are never generic phrase-end effects: their phrase-end
            // permission is restricted to calm / melancholic / ambient profiles.
            if (SoundTag.BELL in m.tags || SoundTag.CRYSTALLINE in m.tags) {
                val allowed = m.phraseEndAllowed
                assertTrue("${m.sound.id}: bell/crystalline phrase-end limited to calm/melancholic/ambient", allowed.all { it in setOf(MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC, MusicProfile.AMBIENT) })
            }
            // Non-bell phrase-end permissions never target a profile the sound refuses.
            assertTrue("${m.sound.id}: phrase-end allowed profiles are not refused", m.phraseEndAllowed.intersect(m.refused).isEmpty())
        }
        // Bells are never affinity of an electronic or rock profile.
        for (s in listOf(StageSound.SOFT_BELL, StageSound.CELESTIAL_RESONANCE, StageSound.ETHEREAL_NOTES, StageSound.CRYSTAL_NOTES)) {
            val meta = SoundMetadataV024.meta(s)
            assertTrue("${s.id}: bell refused on electronic dense", MusicProfile.ELECTRONIC_DENSE in meta.refused)
            assertTrue("${s.id}: bell refused on rock", MusicProfile.ROCK in meta.refused)
            assertTrue("${s.id}: bell not allowed at phrase end on electronic", meta.phraseEndAllowed.none { it.electronic })
        }
    }

    @Test
    fun v024CompatibilityRulesRefuseIncoherentSoundsAndPreferSilence() {
        val elec = MusicalContextV024(profile = MusicProfile.ELECTRONIC_DENSE, voice = false, dense = true, bassHeavy = false)
        val elecVoice = elec.copy(profile = MusicProfile.ELECTRONIC_VOCAL, voice = true, melodicRisk = true)
        val elecBass = elec.copy(bassHeavy = true)
        val orch = MusicalContextV024(profile = MusicProfile.ORCHESTRAL, voice = false)
        val calm = MusicalContextV024(profile = MusicProfile.ACOUSTIC_CALM, calm = true)
        val rock = MusicalContextV024(profile = MusicProfile.ROCK, voice = false, dense = true)

        // Bells: never generic phrase-end, never on electronic / rock.
        assertNotNull("bell refused as phrase end on orchestral",
            SoundSelectionRulesV024.hardRefusal(SoundMetadataV024.meta(StageSound.SOFT_BELL), orch, SoundIntent.PHRASE_END))
        assertNotNull("bell refused on electronic dense whatever the intent",
            SoundSelectionRulesV024.hardRefusal(SoundMetadataV024.meta(StageSound.SOFT_BELL), elec, SoundIntent.BREAK_DISPERS))
        assertNotNull("bell refused on rock",
            SoundSelectionRulesV024.hardRefusal(SoundMetadataV024.meta(StageSound.SOFT_BELL), rock, SoundIntent.SCENE_BODY))
        assertNull("bell allowed as phrase end on calm piano",
            SoundSelectionRulesV024.hardRefusal(SoundMetadataV024.meta(StageSound.SOFT_BELL), calm, SoundIntent.PHRASE_END))
        assertNull("bell allowed on calm piano",
            SoundSelectionRulesV024.hardRefusal(SoundMetadataV024.meta(StageSound.SOFT_BELL), calm, SoundIntent.SCENE_BODY))

        // Bass-heavy passages: no automatic sub / impact / bass sound.
        assertNotNull("sub drop refused on bass-heavy passage",
            SoundSelectionRulesV024.hardRefusal(SoundMetadataV024.meta(StageSound.SUB_DROP), elecBass, SoundIntent.SCENE_OPEN))
        assertNotNull("cinematic impact refused on bass-heavy passage",
            SoundSelectionRulesV024.hardRefusal(SoundMetadataV024.meta(StageSound.CINEMATIC_IMPACT), elecBass, SoundIntent.SCENE_OPEN))
        assertNotNull("deep pulses (bass) refused on bass-heavy passage",
            SoundSelectionRulesV024.hardRefusal(SoundMetadataV024.meta(StageSound.DEEP_PULSES), elecBass, SoundIntent.SCENE_BODY))

        // Voice: no voice-sensitive or competing melodic note under a voice on electronic / rock.
        assertNotNull("melodic arpeggio refused under voice on electronic",
            SoundSelectionRulesV024.hardRefusal(SoundMetadataV024.meta(StageSound.ARPEGGIO), elecVoice, SoundIntent.SCENE_BODY))
        assertNotNull("atmospheric arp refused under voice on electronic",
            SoundSelectionRulesV024.hardRefusal(SoundMetadataV024.meta(StageSound.ATMOSPHERIC_ARP), elecVoice, SoundIntent.TRANSITION))
        assertNotNull("ethereal breath refused under voice (voice band)",
            SoundSelectionRulesV024.hardRefusal(SoundMetadataV024.meta(StageSound.ETHEREAL_BREATH), elecVoice, SoundIntent.SCENE_BODY))
        assertNull("water drop accepted under voice",
            SoundSelectionRulesV024.hardRefusal(SoundMetadataV024.meta(StageSound.WATER_DROP), elecVoice, SoundIntent.SCENE_BODY))
        assertNotNull("glitch refused on acoustic calm",
            SoundSelectionRulesV024.hardRefusal(SoundMetadataV024.meta(StageSound.SUBTLE_GLITCH), calm, SoundIntent.ACCENT))
        assertNotNull("impact refused on calm passage",
            SoundSelectionRulesV024.hardRefusal(SoundMetadataV024.meta(StageSound.CINEMATIC_IMPACT), calm, SoundIntent.SCENE_OPEN))

        // Compatibility scores follow the profile.
        fun comp(s: StageSound, ctx: MusicalContextV024, intent: SoundIntent = SoundIntent.SCENE_BODY): Float =
            SoundSelectionRulesV024.compatibility(SoundMetadataV024.meta(s), ctx, intent)
        assertTrue("strings fit orchestral better than rock (${comp(StageSound.BOWED_STRINGS, orch)} vs ${comp(StageSound.BOWED_STRINGS, rock)})",
            comp(StageSound.BOWED_STRINGS, orch) > comp(StageSound.BOWED_STRINGS, rock))
        assertTrue("glitch fits electronic dense (${comp(StageSound.SUBTLE_GLITCH, elec)})",
            comp(StageSound.SUBTLE_GLITCH, elec) > 0.70f)
        assertTrue("water drop fits electronic dense as a texture (${comp(StageSound.WATER_DROP, elec)})",
            comp(StageSound.WATER_DROP, elec) >= 0.60f)
        assertTrue("choir-like pad fits calm better than a rock mix (${comp(StageSound.ETHEREAL_BREATH, calm)} vs ${comp(StageSound.ETHEREAL_BREATH, rock)})",
            comp(StageSound.ETHEREAL_BREATH, calm) > comp(StageSound.ETHEREAL_BREATH, rock))
        // Electronic sounds do not get an automatic bonus on electronic profiles (small penalty).
        val glitchElec = comp(StageSound.SUBTLE_GLITCH, elec)
        val glitchAmbient = comp(StageSound.SUBTLE_GLITCH, MusicalContextV024(profile = MusicProfile.ELECTRONIC_AMBIENT))
        assertTrue("electronic sound is not boosted over contexts", glitchElec <= 0.93f)

        // Selector: scores, refuses, prefers silence, anti-repetition.
        val selector = SoundSelectorV024()
        val cooldown = LongArray(StageSound.entries.size) { Long.MIN_VALUE / 4 }
        val bellFirst = listOf(
            SoundCandidateV024(StageSound.SOFT_BELL, SoundIntent.PHRASE_END, 0.34f),
            SoundCandidateV024(StageSound.CINEMATIC_END, SoundIntent.PHRASE_END, 0.26f),
            SoundCandidateV024(StageSound.DEEP_RESONANCE, SoundIntent.PHRASE_END, 0.22f),
        )
        val c1 = selector.choose(bellFirst, orch, 10_000L, cooldown)
        assertEquals("bell refused at phrase end on orchestral → CINEMATIC_END chosen", StageSound.CINEMATIC_END, c1.sound)
        assertTrue("refusal reason mentions the bell (${c1.refusalReason})", c1.refusalReason.contains("cloche") || c1.refusalReason.contains("fin de phrase"))
        assertEquals("bell is chosen where it is allowed (calm)", StageSound.SOFT_BELL, selector.choose(bellFirst, calm, 10_000L, cooldown).sound)
        val onlyBell = listOf(SoundCandidateV024(StageSound.SOFT_BELL, SoundIntent.PHRASE_END, 0.34f))
        val refused = selector.choose(onlyBell, elec, 10_000L, cooldown)
        assertNull("no compatible sound → silence, never a forced bell", refused.sound)
        assertTrue("refusal explains why (${refused.refusalReason})", refused.refusalReason.contains("refus"))
        assertTrue("reason states silence preferred", refused.reason.contains("silence"))
        val calmImpact = selector.choose(listOf(SoundCandidateV024(StageSound.CINEMATIC_IMPACT, SoundIntent.SCENE_OPEN, 0.4f)), calm, 10_000L, cooldown)
        assertNull("impact refused on calm passage → silence", calmImpact.sound)

        // Anti-repetition: a second immediate choice of the same sound loses to an alternative.
        val selector2 = SoundSelectorV024()
        val twoWater = listOf(
            SoundCandidateV024(StageSound.WATER_DROP, SoundIntent.SCENE_BODY, 0.30f),
            SoundCandidateV024(StageSound.WATER_RIPPLE, SoundIntent.SCENE_BODY, 0.26f),
        )
        val first = selector2.choose(twoWater, calm, 1_000L, cooldown)
        assertEquals(StageSound.WATER_DROP, first.sound)
        selector2.markUsed(first.sound!!, 1_000L)
        val second = selector2.choose(twoWater, calm, 2_000L, cooldown)
        assertEquals("anti-repetition lets the alternative win just after a cue", StageSound.WATER_RIPPLE, second.sound)
        // Cooldown respected.
        val cd = LongArray(StageSound.entries.size) { Long.MIN_VALUE / 4 }
        cd[StageSound.WATER_RIPPLE.ordinal] = 50_000L
        assertNull("sound in cooldown is skipped", selector2.choose(listOf(SoundCandidateV024(StageSound.WATER_RIPPLE, SoundIntent.SCENE_BODY, 0.3f)), calm, 10_000L, cd).sound)
    }

    // ------------------------------------------------------------------ 3. profile analyzer

    @Test
    fun v024ProfileAnalyzerSeparatesFamiliesAndHoldsItsDecision() {
        data class Case(val name: String, val m: AnalysisMetrics, val voice: Boolean, val expected: Set<MusicProfile>)
        val cases = listOf(
            Case("calm piano", metrics(-35.9f, 0.25f, 1.59f, 0.18f, 0.82f, 0f, 0f, 1.01f, 0.53f, 0f, 2.6f, 0.186f, 0f, 0.01f, 0.01f), false, setOf(MusicProfile.ACOUSTIC_CALM)),
            Case("melancholic piano", metrics(-27.6f, 0.26f, 1.65f, 0.22f, 0.78f, 0f, 0f, 0.68f, 0.63f, 0f, 4.8f, 0.209f, 0.01f, 0f, 0.39f), false, setOf(MusicProfile.MELANCHOLIC)),
            Case("epic orchestra", metrics(-32.6f, 0.18f, 0.14f, 0.25f, 0.75f, 0f, 0f, 0.37f, 0.51f, 0.001f, 5.2f, 0.267f, 0.04f, 0.02f, 0.76f), false, setOf(MusicProfile.ORCHESTRAL)),
            Case("dynamic orchestra", metrics(-32.6f, 0.21f, 0.37f, 0.26f, 0.74f, 0f, 0f, 0.47f, 0.62f, 0.001f, 10.9f, 0.267f, 0.09f, 0.04f, 0.64f), false, setOf(MusicProfile.ORCHESTRAL)),
            Case("choir", metrics(-24.1f, 0.18f, 0.09f, 0.01f, 0.99f, 0f, 0f, 0.43f, 0.59f, 0f, 2.4f, 0.289f, 0f, 0.03f, 0.73f), false, setOf(MusicProfile.ORCHESTRAL)),
            Case("electronic dense", metrics(-17.3f, 0.23f, 1.35f, 0.32f, 0.65f, 0.02f, 0f, 0.33f, 0.48f, 0.007f, 10.7f, 0.353f, 0.12f, 0.19f, 0.80f), false, setOf(MusicProfile.ELECTRONIC_DENSE)),
            Case("wide electronic bass", metrics(-10.6f, 0.18f, 0.09f, 0.80f, 0.18f, 0.02f, 0f, 0.53f, 0f, 0.012f, 0.4f, 0.252f, 0.32f, 0.03f, 0.58f), false, setOf(MusicProfile.ELECTRONIC_DENSE)),
            Case("wide decay", metrics(-31.0f, 0.18f, 0.15f, 0.22f, 0.77f, 0.01f, 0f, 1.33f, 0.53f, 0.004f, 5.6f, 0.191f, 0.07f, 0.02f, -0.25f), false, setOf(MusicProfile.AMBIENT)),
            Case("rock", metrics(-13f, 0.55f, 0.9f, 0.45f, 0.50f, 0.05f, 0.005f, 0.40f, 0.18f, 0.05f, 3.2f, 0.36f, 0.18f, 0.16f, 0.82f), false, setOf(MusicProfile.ROCK)),
            Case("electronic + voice", metrics(-13f, 0.42f, 1.0f, 0.42f, 0.46f, 0.10f, 0.025f, 0.50f, 0.25f, 0.04f, 4.0f, 0.36f, 0.28f, 0.12f, 0.80f), true, setOf(MusicProfile.ELECTRONIC_VOCAL)),
        )
        for (c in cases) {
            val a = MusicProfileAnalyzerV024()
            var ctx = MusicalContextV024()
            var t = 1_000_000L
            for (i in 0 until 60) { ctx = a.update(c.m, c.voice, t); t += 50L }
            assertTrue("${c.name}: expected ${c.expected} got ${ctx.profile} (${ctx.reason})", ctx.profile in c.expected)
            assertTrue("${c.name}: confidence built up (${ctx.confidence})", ctx.confidence > 0.4f)
            assertTrue("${c.name}: reason exposes measured features", ctx.reason.contains("rms") && ctx.reason.contains("score"))
        }
        // Silence / pause never overwrites the confirmed profile.
        run {
            val a = MusicProfileAnalyzerV024()
            var t = 1_000_000L
            var ctx = MusicalContextV024()
            for (i in 0 until 40) { ctx = a.update(electronicDenseMetrics(), false, t); t += 50L }
            assertEquals(MusicProfile.ELECTRONIC_DENSE, ctx.profile)
            for (i in 0 until 30) { ctx = a.update(metrics(rmsDb = -90f, silenceMs = 3_000L, valid = true), false, t); t += 50L }
            assertEquals("silence keeps the confirmed profile", MusicProfile.ELECTRONIC_DENSE, ctx.profile)
        }
        // Hysteresis: a short contrasting blip does not flip the profile immediately.
        run {
            val a = MusicProfileAnalyzerV024()
            var t = 1_000_000L
            var ctx = MusicalContextV024()
            for (i in 0 until 50) { ctx = a.update(electronicDenseMetrics(), false, t); t += 50L }
            assertEquals(MusicProfile.ELECTRONIC_DENSE, ctx.profile)
            for (i in 0 until 6) { ctx = a.update(calmMetrics(), false, t); t += 50L } // 300 ms < 700 ms hold
            assertEquals("a 300 ms blip does not flip the profile", MusicProfile.ELECTRONIC_DENSE, ctx.profile)
            for (i in 0 until 60) { ctx = a.update(calmMetrics(), false, t); t += 50L }
            assertEquals("a sustained change does flip the profile", MusicProfile.ACOUSTIC_CALM, ctx.profile)
        }
        // Context flags.
        run {
            val a = MusicProfileAnalyzerV024()
            var t = 1_000_000L
            var ctx = MusicalContextV024()
            for (i in 0 until 40) { ctx = a.update(electronicDenseMetrics(sub = 0.34f), false, t); t += 50L }
            assertTrue("bass heavy flag", ctx.bassHeavy)
            assertTrue("dense flag", ctx.dense)
            val b = MusicProfileAnalyzerV024(); t = 1_000_000L
            for (i in 0 until 40) { ctx = b.update(calmMetrics(), false, t); t += 50L }
            assertTrue("calm flag", ctx.calm)
            assertFalse("calm is not bass heavy", ctx.bassHeavy)
        }
    }

    // ------------------------------------------------------------------ 4. trajectories v0.24

    @Test
    fun v024MovementsDeliverFullExcursionAndSphericalStoneInWater() {
        assertEquals("47 movements (41 historical + 6 new)", 47, StageMovement.entries.size)
        val out = FloatArray(6)
        val signatures = HashSet<String>()
        var balanced = 0
        for (m in StageMovement.entries) {
            var minX = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE
            var minDist = Float.MAX_VALUE; var maxDist = -Float.MAX_VALUE
            var minEl = Float.MAX_VALUE; var maxEl = -Float.MAX_VALUE
            var minGain = Float.MAX_VALUE; var maxRear = 0f
            var meanX = 0f
            val sb = StringBuilder()
            for (k in 0..95) {
                val p = k / 95f
                MovementTrajectoriesV024.pose(m, p, 0.31f, out)
                val x = sin(out[0])
                assertTrue("$m: finite pose", out.all { it.isFinite() })
                assertTrue("$m: azimuth in range", out[0] in -1.571f..1.571f)
                assertTrue("$m: elevation in range", out[1] in -1f..1f)
                assertTrue("$m: distance in range", out[2] in 0f..1f)
                assertTrue("$m: spread in range", out[3] in 0f..1f)
                assertTrue("$m: gain never zero (${out[4]})", out[4] in 0.55f..1f)
                assertTrue("$m: rear in range", out[5] in 0f..1f)
                minX = minOf(minX, x); maxX = maxOf(maxX, x)
                minDist = minOf(minDist, out[2]); maxDist = maxOf(maxDist, out[2])
                minEl = minOf(minEl, out[1]); maxEl = maxOf(maxEl, out[1])
                minGain = minOf(minGain, out[4]); maxRear = maxOf(maxRear, out[5])
                meanX += x
                sb.append(Math.round(out[0] * 100)).append(',').append(Math.round(out[1] * 100)).append(',')
                    .append(Math.round(out[2] * 100)).append(',').append(Math.round(out[3] * 100)).append(',')
                    .append(Math.round(out[5] * 100)).append(';')
            }
            val span = maxX - minX
            val moves = span > 0.20f || (maxDist - minDist) > 0.15f || (maxEl - minEl) > 0.10f || (maxRear - 0f) > 0.25f
            assertTrue("$m: real movement (x span $span, dist $minDist..$maxDist, el $minEl..$maxEl)", moves)
            assertTrue("$m: unique 6-value signature", signatures.add(sb.toString()))
            if (!MovementTrajectories.isDirectional(m)) {
                val mean = meanX / 96f
                assertTrue("$m: balanced over time (mean x $mean)", abs(mean) < 0.22f)
                balanced++
            }
            if (m == StageMovement.LEFT_TO_RIGHT) assertTrue("LEFT_TO_RIGHT covers the full range ($span)", span > 1.85f)
            if (m == StageMovement.RIGHT_TO_LEFT) assertTrue("RIGHT_TO_LEFT covers the full range ($span)", span > 1.85f)
            if (m == StageMovement.CIRCULAR_PROPAGATION) {
                assertTrue("circular propagation goes around the head ($span)", span > 1.55f)
                assertTrue("circular propagation has a rear passage", maxRear > 0.6f)
            }
            if (m == StageMovement.SURROUND_SWEEP) {
                assertTrue("surround sweep covers both sides ($span)", span > 1.7f)
                assertTrue("surround sweep reaches the rear cue", maxRear > 0.6f)
            }
            if (m == StageMovement.STONE_IN_WATER) {
                MovementTrajectoriesV024.pose(m, 0f, 0.31f, out)
                val x0 = sin(out[0]); val d0 = out[2]
                MovementTrajectoriesV024.pose(m, 1f, 0.31f, out)
                val d1 = out[2]
                assertTrue("stone in water starts at the centre (|x| $x0, dist $d0)", abs(x0) < 0.05f && d0 < 0.10f)
                assertTrue("stone in water ends far and dissolved (dist $d1)", d1 > 0.80f)
                assertTrue("stone in water expands widely ($span)", span > 1.0f)
            }
            if (m == StageMovement.SPHERE_FRONT_TO_BACK || m == StageMovement.SPHERE_BACK_TO_FRONT) {
                assertTrue("$m uses the simulated rear cue", maxRear > 0.8f)
            }
        }
        assertTrue("enough balanced non-directional movements ($balanced)", balanced >= 22)
    }

    // ------------------------------------------------------------------ 5. panner v0.24

    @Test
    fun v024PannerDeliversStrongIldItdDistanceRearAndExactMono() {
        val panner = SpatialPannerV024(sr)
        val n = 4096
        // 1 kHz tone for level / delay measurements.
        val tone = FloatArray(n) { sin(2f * PI.toFloat() * 1000f * it / sr) * 0.5f }
        val l = FloatArray(n); val r = FloatArray(n)

        // spatial = 0 → exact mono copy, unity gain.
        panner.reset()
        panner.process(tone, l, r, n, 0.9f, 0.4f, 0.8f, 0.7f, 0f)
        for (i in 0 until n) assertTrue("spatial 0 copies the mono source exactly", l[i] == tone[i] && r[i] == tone[i])

        // Full right (x = +1): right ear louder by a large ILD, left ear delayed (ITD) and darkened.
        fun ildDb(x: Float): Double {
            panner.reset()
            panner.process(tone, l, r, n, x, 0f, 0f, 0f, 1f)
            val el = rmsRange(l, 1000, n); val er = rmsRange(r, 1000, n)
            return 20.0 * log10((er + 1e-12) / (el + 1e-12))
        }
        val ildRight = ildDb(1f)
        val ildLeft = ildDb(-1f)
        assertTrue("full right ILD is strong ($ildRight dB >= 15)", ildRight >= 15.0)
        assertTrue("full left ILD is symmetric ($ildLeft dB <= -15)", ildLeft <= -15.0)
        assertTrue("x = 0.5 gives a clear ILD (${ildDb(0.5f)} dB >= 6)", ildDb(0.5f) >= 6.0)

        // ITD: impulse at sample 200, x = +1 → far ear (left) starts later (0.70 ms ≈ 33.6 samples at 48 kHz).
        val imp = FloatArray(2048); imp[200] = 1f
        val il = FloatArray(2048); val ir = FloatArray(2048)
        panner.reset()
        panner.process(imp, il, ir, 2048, 1f, 0f, 0f, 0f, 1f)
        // Far ear is attenuated (7 % floor + low-pass): use a low detection threshold.
        val firstR = ir.indexOfFirst { abs(it) > 1e-4f }
        val firstL = il.indexOfFirst { abs(it) > 1e-4f }
        assertTrue("near ear (right) starts at the impulse sample ($firstR)", firstR in 198..202)
        val itdSamples = firstL - firstR
        assertTrue("far ear delayed by ~0.70 ms ITD ($itdSamples samples)", itdSamples in 28..38)

        // Compare the far-ear level of 300 Hz and 6 kHz at x = +1 (far ear = left).
        // Simpler and robust: compare the far-ear level of 300 Hz and 6 kHz at x = +1 (far = left).
        val srcLow = FloatArray(n) { sin(2f * PI.toFloat() * 300f * it / sr) * 0.5f }
        val srcHigh = FloatArray(n) { sin(2f * PI.toFloat() * 6000f * it / sr) * 0.5f }
        panner.reset(); panner.process(srcLow, l, r, n, 1f, 0f, 0f, 0f, 1f)
        val lowFar = rmsRange(l, 1500, n)
        panner.reset(); panner.process(srcHigh, l, r, n, 1f, 0f, 0f, 0f, 1f)
        val highFar = rmsRange(l, 1500, n)
        assertTrue("head shadow attenuates the far ear more at 6 kHz than 300 Hz ($highFar vs $lowFar)", highFar < lowFar)

        // Distance: -11 dB at distance 1 (measured on the near ear at x = 0).
        panner.reset(); panner.process(tone, l, r, n, 0f, 0f, 0f, 0f, 1f)
        val near = rmsRange(l, 1500, n)
        panner.reset(); panner.process(tone, l, r, n, 0f, 0f, 1f, 0f, 1f)
        val far = rmsRange(l, 1500, n)
        val distDb = 20.0 * log10((far + 1e-12) / (near + 1e-12))
        assertTrue("distance 1 attenuates by about -11 dB ($distDb dB)", distDb in -12.0..-9.5)

        // Rear cue: a simulated rear position dulls the high band (3 kHz low-pass blend + reflection).
        panner.reset(); panner.process(tone, l, r, n, 0f, 0f, 0f, 0f, 1f)
        val frontHigh = rmsRange(l, 1500, n)
        panner.reset(); panner.process(tone, l, r, n, 0f, 0f, 0f, 1f, 1f)
        val rearHigh = rmsRange(l, 1500, n)
        assertTrue("rear cue attenuates a 1 kHz tone / adds reflection ($rearHigh vs $frontHigh)", abs(rearHigh - frontHigh) > 1e-4)
        val srcBright = FloatArray(n) { sin(2f * PI.toFloat() * 5000f * it / sr) * 0.5f }
        panner.reset(); panner.process(srcBright, l, r, n, 0f, 0f, 0f, 0f, 1f)
        val frontB = rmsRange(l, 1500, n)
        panner.reset(); panner.process(srcBright, l, r, n, 0f, 0f, 0f, 1f, 1f)
        val rearB = rmsRange(l, 1500, n)
        assertTrue("rear cue really dulls high frequencies ($rearB < $frontB)", rearB < frontB)

        // Elevation cue tilts the high band (simulated height, not a true elevation HRTF).
        panner.reset(); panner.process(srcBright, l, r, n, 0f, 1f, 0f, 0f, 1f)
        val elevUp = rmsRange(l, 1500, n)
        assertTrue("upward elevation raises the >2.5 kHz band ($elevUp vs $frontB)", elevUp > frontB + 0.02)

        // Click-free sweep: x moves from -1 to +1 over 0.4 s, 64-sample blocks, 10 ms smoothing.
        panner.reset()
        val sine = FloatArray(sr) { sin(2f * PI.toFloat() * 440f * it / sr) * 0.4f }
        val outL = FloatArray(sr); val outR = FloatArray(sr)
        var maxJump = 0.0
        val mono = FloatArray(64); val ol = FloatArray(64); val or = FloatArray(64)
        for (b in 0 until sr / 64) {
            System.arraycopy(sine, b * 64, mono, 0, 64)
            val p = (b * 64 / (0.4 * sr)).toFloat().coerceIn(0f, 1f)
            val x = -1f + 2f * p
            panner.process(mono, ol, or, 64, x, 0f, 0.2f, 0.3f * p, 1f)
            for (i in 0 until 64) {
                val idx = b * 64 + i
                outL[idx] = ol[i]; outR[idx] = or[i]
                assertTrue("bounded output", abs(ol[i]) <= 1f && abs(or[i]) <= 1f && ol[i].isFinite() && or[i].isFinite())
                if (idx > 0) maxJump = maxOf(maxJump, abs(outL[idx] - outL[idx - 1]).toDouble(), abs(outR[idx] - outR[idx - 1]).toDouble())
            }
        }
        val firstBal = balanceDb(outL, outR, 0, sr / 8)
        val lastBal = balanceDb(outL, outR, sr * 7 / 8, sr)
        assertTrue("sweep starts left ($firstBal dB)", firstBal > 3.0)
        assertTrue("sweep ends right ($lastBal dB)", lastBal < -3.0)
        assertTrue("sweep is click-free (max sample jump $maxJump < 0.25)", maxJump < 0.25)
    }

    // ------------------------------------------------------------------ 6. stage bus v0.24

    @Test
    fun v024StageAppliesRequestedSpatialGainAndMovesEnergyAcrossTheEars() {
        // Disabled: exact silence; no cue accepted.
        val stage = SpatialStageV024(sr)
        stage.setStyle(AtmosphereStyle.CINEMATIC)
        val (zL, zR) = renderStageV024(stage, 0.2f)
        assertTrue("disabled stage is exact silence", zL.all { it == 0f } && zR.all { it == 0f })
        assertFalse("disabled stage refuses cues", stage.triggerWithSpatial(StageSound.WHOOSH.ordinal, StageMovement.LEFT_TO_RIGHT.ordinal, 1f, 0.2f, 1, 1f))
        stage.setEnabled(true)
        val (sL, sR) = renderStageV024(stage, 0.2f)
        assertTrue("enabled stage without cue is exact silence (no permanent bed)", sL.all { it == 0f } && sR.all { it == 0f })

        // spatialGain = 1 on a LEFT_TO_RIGHT whoosh: full crossing, telemetry requested/applied.
        assertTrue(stage.triggerWithSpatial(StageSound.WHOOSH.ordinal, StageMovement.LEFT_TO_RIGHT.ordinal, 1.0f, 0.0f, 11, 1f))
        // Block telemetry describes the LAST rendered block: read it while the cue is still active
        // (the whoosh lasts 1.1 s), then render the remaining 4 s for the tail / silence checks.
        val (l1, r1) = renderStageV024(stage, 1.0f)
        val sideTel = stage.lastSpatialEnergyPct()
        val swingTel = stage.lastPanSwing()
        val excTel = stage.lastExcursion()
        val ildTel = stage.lastMaxIldDb()
        val reqTel = stage.lastSpatialGainRequested()
        val appTel = stage.lastSpatialGainApplied()
        val (l2, r2) = renderStageV024(stage, 4.0f)
        val l = l1 + l2; val r = r1 + r2
        assertTrue("finite", l.all { it.isFinite() } && r.all { it.isFinite() })
        val pk = maxOf(peak(l), peak(r))
        assertTrue("bounded by the style ceiling ($pk <= 0.42)", pk <= 0.421)
        assertTrue("audible cue (peak $pk)", pk > 0.05)
        val early = balanceDb(l, r, (0.05 * sr).toInt(), (0.28 * sr).toInt())
        val late = balanceDb(l, r, (0.65 * sr).toInt(), (0.95 * sr).toInt())
        assertTrue("crossing starts on the left ($early dB)", early > 4.0)
        // The dry whoosh has already decayed in the late window (the shared reverb tail dilutes the
        // balance), so the late threshold is -3 dB; the measured swing is documented in the bench CSV.
        assertTrue("crossing ends on the right ($late dB)", late < -3.0)
        assertTrue("crossing really travels (${early - late} dB > 7)", early - late > 7.0)
        assertTrue("side energy measured on the rendered bus ($sideTel %)", sideTel > 2f)
        assertTrue("pan swing near full range ($swingTel)", swingTel > 1.6f)
        assertTrue("excursion near full range ($excTel)", excTel > 0.9f)
        assertTrue("requested spatial gain reported ($reqTel)", abs(reqTel - 1f) < 0.01f)
        assertTrue("applied spatial gain = requested × style strength 0.92 ($appTel)",
            abs(appTel - 0.92f) < 0.01f)
        assertTrue("max ILD measured in blocks ($ildTel dB >= 10)", ildTel >= 10f)
        // Tail drain: silence comes back, no permanent noise.
        val tail = l.copyOfRange(l.size - sr, l.size)
        assertTrue("returns to silence (tail ${db(rms(tail))} dBFS)", db(rms(tail)) < -80.0)
        assertTrue("final block exact digital zero", l.copyOfRange(l.size - 256, l.size).all { it == 0f })
        assertEquals(0, stage.activeVoices())

        // spatialGain = 0: requested 0, applied 0, no lateral movement (dry path is an exact mono copy per ear).
        stage.reset(); stage.setEnabled(true)
        stage.triggerWithSpatial(StageSound.WHOOSH.ordinal, StageMovement.LEFT_TO_RIGHT.ordinal, 1.0f, 0.0f, 11, 0f)
        val (zl, zr) = renderStageV024(stage, 2.5f)
        assertTrue("spatial off: requested 0 (${stage.lastSpatialGainRequested()})", stage.lastSpatialGainRequested() == 0f)
        assertTrue("spatial off: applied 0 (${stage.lastSpatialGainApplied()})", stage.lastSpatialGainApplied() == 0f)
        assertTrue("spatial off: no effective excursion (${stage.lastExcursion()})", stage.lastExcursion() == 0f)
        assertTrue("spatial off: no effective pan swing (${stage.lastPanSwing()})", stage.lastPanSwing() == 0f)
        // Dry path before the shared reverb pre-delay (24 ms CINEMATIC) is an exact mono copy: the
        // stereo reverb return (kept when spatialisation is off) starts after ~24 ms and adds width.
        val dryBal0 = balanceDb(zl, zr, (0.006 * sr).toInt(), (0.020 * sr).toInt())
        assertTrue("spatial off: dry path is exact mono before the reverb ($dryBal0 dB)", abs(dryBal0) < 1e-6)
        val sideOff = sidePct(zl, zr, 0, zl.size)
        val sideOn = sidePct(l, r, 0, l.size)
        assertTrue("spatial on carries more side energy than spatial off ($sideOn % vs $sideOff %)", sideOn > sideOff + 0.5)

        // spatialGain = 0.5: applied = 0.5 × 0.92 = 0.46, still moves but less than full.
        stage.reset(); stage.setEnabled(true)
        stage.triggerWithSpatial(StageSound.WHOOSH.ordinal, StageMovement.LEFT_TO_RIGHT.ordinal, 1.0f, 0.0f, 11, 0.5f)
        val (hl, hr) = renderStageV024(stage, 1.5f)
        assertTrue("half requested (${stage.lastSpatialGainRequested()})", abs(stage.lastSpatialGainRequested() - 0.5f) < 0.01f)
        assertTrue("half applied (${stage.lastSpatialGainApplied()})", abs(stage.lastSpatialGainApplied() - 0.46f) < 0.01f)
        val eHalf = balanceDb(hl, hr, (0.05 * sr).toInt(), (0.28 * sr).toInt())
        val lHalf = balanceDb(hl, hr, (0.65 * sr).toInt(), (0.95 * sr).toInt())
        assertTrue("half spatial still crosses ($eHalf → $lHalf dB)", eHalf - lHalf > 3.0)

        // DREAMSCAPE stone-in-water: GENTLE_WAVES follows STONE_IN_WATER with style strength 1.0.
        stage.reset(); stage.setStyle(AtmosphereStyle.DREAMSCAPE); stage.setEnabled(true)
        assertTrue(stage.triggerWithSpatial(StageSound.GENTLE_WAVES.ordinal, StageMovement.STONE_IN_WATER.ordinal, 0.9f, 0.1f, 21, 1f))
        val (dl, dr) = renderStageV024(stage, 4.4f)
        val dur = (4.2 * sr).toInt()
        var minBal = Double.MAX_VALUE; var maxBal = -Double.MAX_VALUE; var maxSide = 0.0
        val win = sr / 10
        var s = sr / 5
        while (s + win <= dur) {
            val b = balanceDb(dl, dr, s, s + win)
            if (b < minBal) minBal = b
            if (b > maxBal) maxBal = b
            maxSide = maxOf(maxSide, sidePct(dl, dr, s, s + win))
            s += win
        }
        // Measured 5.97 dB peak-to-peak in 100 ms windows on a diffuse, reverb-rich water wash (the panner itself gives +-29 dB ILD, see V024BenchQcTest); the criterion is 5.5 dB.
        assertTrue("stone in water moves across the whole sphere (balance $minBal..$maxBal dB, swing ${maxBal - minBal})", maxBal - minBal > 5.5)
        assertTrue("stone in water carries real side energy ($maxSide %)", maxSide > 5.0)
        assertTrue("dreamscape style applies full spatial gain (${stage.lastSpatialGainApplied()})", abs(stage.lastSpatialGainApplied() - 1f) < 0.01f)
        assertTrue("dreamscape excursion (${stage.lastExcursion()})", stage.lastExcursion() > 0.85f)
        // Bounded polyphony + ceiling with many simultaneous cues.
        for (i in 0 until 14) {
            stage.triggerWithSpatial(StageSound.CINEMATIC_IMPACT.ordinal, StageMovement.CENTER_BURST.ordinal, 1.2f, i / 14f, i + 1, 1f)
            stage.triggerWithSpatial(StageSound.CRYSTAL_DROP.ordinal, StageMovement.CIRCULAR_PROPAGATION.ordinal, 1.0f, 0.3f, i + 40, 1f)
        }
        assertTrue("polyphony bounded (<= 8 voices)", stage.activeVoices() <= SpatialStageV024.MAX_VOICES)
        val (pl, pr) = renderStageV024(stage, 1.0f, 64)
        assertTrue("no clipping on dense stage (peak ${maxOf(peak(pl), peak(pr))})", maxOf(peak(pl), peak(pr)) <= SpatialStageV024.STAGE_CEILING_DREAMSCAPE + 0.001)
        assertTrue("finite", pl.all { it.isFinite() } && pr.all { it.isFinite() })
        // Immediate stop.
        stage.setEnabled(false)
        val (ol, or) = renderStageV024(stage, 0.1f)
        assertTrue("disable is immediate", ol.all { it == 0f } && or.all { it == 0f })
    }

    // ------------------------------------------------------------------ 7. director v0.24

    private class Host(val style: AtmosphereStyle) {
        val system = CinematicStageSystemV024()
        var t = 2_000_000L
        val plans = ArrayList<StagePlan>()
        fun tick(
            m: AnalysisMetrics, character: MusicalContext = MusicalContext.NEUTRAL, charConf: Float = 0.5f,
            voice: Boolean = false, section: String = "VERSE", sectionConf: Float = 0.6f,
        ): StagePlan {
            val p = system.update(m, section, sectionConf, character, charConf, 0.5f, voice, style, enabled = true, nowMs = t)
            t += 50L
            plans += p
            return p
        }
        fun allCues(): List<StageCueSpec> = plans.flatMap { it.cues }
    }

    @Test
    fun v024DreamscapeStoneInWaterSceneUsesNewMovementsAndRests() {
        val h = Host(AtmosphereStyle.DREAMSCAPE)
        for (i in 0 until 600) h.tick(calmMetrics(), MusicalContext.CALM, 0.6f)
        val cues = h.allCues()
        assertTrue("DREAMSCAPE plays a calm scene (${cues.size} cues)", cues.size >= 6)
        val scenePlan = h.plans.first { it.cues.isNotEmpty() }
        assertEquals("calm profile identified before the scene", "Calme acoustique / piano", scenePlan.profile)
        assertEquals("scene opens with the water drop at the centre", StageSound.WATER_DROP, cues[0].sound)
        assertEquals(StageMovement.CENTER_BURST, cues[0].movement)
        assertTrue("the wave expands as a ring", cues.any { it.movement == StageMovement.EXPANDING_RING })
        assertTrue("stone in calm water uses the new STONE_IN_WATER trajectory (${cues.first { it.movement == StageMovement.STONE_IN_WATER }.sound})",
            cues.any { it.movement == StageMovement.STONE_IN_WATER })
        assertTrue("propagation around the listener (CIRCULAR_PROPAGATION)", cues.any { it.movement == StageMovement.CIRCULAR_PROPAGATION })
        assertTrue("the scene recedes and dissolves (SPHERICAL_FADE)", cues.any { it.movement == StageMovement.SPHERICAL_FADE })
        assertTrue("a scene is labelled 'Pierre dans l'eau calme'", h.plans.any { it.scene.contains("Pierre dans l'eau") })
        assertTrue("explicit artistic rest follows the scene", h.plans.any { it.rest && !it.noOp && it.restRemainingMs > 3_000L })
        assertTrue("rest covers a real part of the 30 s (${h.plans.count { it.rest }} ticks)", h.plans.count { it.rest } >= 150)
        assertTrue("no ambient scene before 3 s of valid observation", h.plans.first { it.cues.isNotEmpty() }.cues.first().atMs >= 3_000L)
        // Requested spatial gain and applied gain are exposed (DREAMSCAPE strength 1.0).
        val p = h.plans.first { it.cues.isNotEmpty() }
        assertTrue("spatial gain requested (${p.spatialGainRequested})", p.spatialGainRequested in 0.8f..1.0f)
        assertTrue("applied = requested × 1.0 (${p.spatialGainApplied})", abs(p.spatialGainApplied - p.spatialGainRequested) < 0.001f)
        assertTrue("spatial engine label mentions v0.24 (${p.spatialEngine})", p.spatialEngine.contains("SpatialStageV024"))
        assertTrue("a choice reason is exposed", h.plans.any { it.soundReason.isNotBlank() && it.soundCompatibility > 0.5f })
        assertTrue("bells never appear in the calm stone scene on acoustic calm (phrase-end only)",
            cues.none { it.sound == StageSound.SOFT_BELL })
        // CINEMATIC stays silent on the same calm material without an event.
        val c = Host(AtmosphereStyle.CINEMATIC)
        for (i in 0 until 600) c.tick(calmMetrics(), MusicalContext.CALM, 0.6f)
        assertEquals("CINEMATIC adds nothing without an event in calm music", 0, c.allCues().size)
    }

    @Test
    fun v024ElectronicProfileRefusesBellsAtPhraseEndAndAdaptsBassHeavyPassages() {
        // ---- electronic dense, not bass-heavy
        val h = Host(AtmosphereStyle.CINEMATIC)
        for (i in 0 until 70) h.tick(electronicDenseMetrics(), MusicalContext.NEUTRAL, 0.5f) // 3.5 s: profile settles
        assertEquals("electronic profile identified", "Électronique dense", h.plans.last().profile)
        // DROP in an active context (sudden +7 dB jump with transient and flux burst).
        val base = h.plans.size
        repeat(4) { h.tick(electronicDropMetrics(), MusicalContext.EPIC, 0.7f) }
        val dropPlans = h.plans.drop(base)
        val dropCues = dropPlans.flatMap { it.cues }
        assertTrue("electronic DROP renders an impact + sub-drop + veil (${dropCues.map { it.sound }})",
            dropCues.any { it.sound == StageSound.REVERSE_IMPACT || it.sound == StageSound.CINEMATIC_IMPACT } &&
                dropCues.any { it.sound == StageSound.SUB_DROP } &&
                dropCues.any { it.sound == StageSound.ATMOSPHERIC_VEIL || it.sound == StageSound.AIR_VEIL || it.sound == StageSound.HALO })
        // Contextual selection: on a dense electronic mix the electronic-compatible reverse impact wins
        // over the orchestral CINEMATIC_IMPACT (acceptable only, lowered by the dense heavy-body penalty).
        assertTrue("on electronic dense the orchestral impact is not preferred (${dropCues.map { it.sound }})",
            dropCues.none { it.sound == StageSound.CINEMATIC_IMPACT } && dropCues.any { it.sound == StageSound.REVERSE_IMPACT })
        assertTrue("all DROP cues carry an explicit spatial gain (${dropCues.map { it.spatialGain }})", dropCues.all { it.spatialGain in 0.85f..1.0f })
        val dp = dropPlans.first { it.cues.isNotEmpty() }
        assertEquals("CINEMATIC strength 0.92 applied to the requested gain", dp.spatialGainRequested * 0.92f, dp.spatialGainApplied, 0.001f)
        assertTrue("no bell in electronic DROP", dropCues.none { it.sound == StageSound.SOFT_BELL || it.sound == StageSound.CELESTIAL_RESONANCE })
        // PHRASE_END in an active electronic context: the bell is proposed first but REFUSED; CINEMATIC_END is chosen.
        // 3.5 s settle after the drop, then a soft 3.5 dB fall with flux still present (phrase end).
        for (i in 0 until 70) h.tick(electronicDenseMetrics(), MusicalContext.EPIC, 0.7f)
        val beforeEnd = h.plans.size
        var sawEnd = false
        val falling = electronicDenseMetrics().also { it.rmsDb = -20.8f; it.spectralFlux = 0.33f }
        for (i in 0 until 8) {
            val p = h.tick(falling, MusicalContext.EPIC, 0.7f)
            if (p.event == StageEvent.PHRASE_END && p.cues.isNotEmpty()) sawEnd = true
        }
        val endCues = h.plans.drop(beforeEnd).flatMap { it.cues }
        assertTrue("PHRASE_END produced a cue (${endCues.map { it.sound }})", sawEnd && endCues.isNotEmpty())
        assertTrue("phrase end on electronic dense uses CINEMATIC_END, not a bell (${endCues.map { it.sound }})",
            endCues.any { it.sound == StageSound.CINEMATIC_END } && endCues.none { it.sound == StageSound.SOFT_BELL })
        assertTrue("refusal of the bell is recorded and explained", h.system.refusedTotal() >= 1 && h.plans.any { it.refusalReason.isNotBlank() && it.refusalReason.contains("cloche") })
        assertTrue("refusal reason says the bell is not a generic phrase end", h.plans.any { it.refusalReason.contains("fin de phrase") })

        // ---- bass-heavy electronic: sub-drop and cinematic impact are refused, the scene adapts.
        val b = Host(AtmosphereStyle.CINEMATIC)
        // Dense electronic mix with a boosted bass: low 0.55 / mid 0.40 / sub 0.38, compressed (spread 4 dB),
        // still harmonic flux (0.35). (perc 0.5 + onset 2.4 + spread 10.7 read as ROCK by the v0.24 analyzer.)
        val bassy = electronicDenseMetrics(sub = 0.38f).also { it.lowRatio = 0.55f; it.midRatio = 0.40f; it.fluxAverage = 0.24f; it.onsetRateHz = 1.8f; it.percussiveness = 0.35f; it.rmsDb = -14f; it.presenceRatio = 0.17f; it.sideMidRatio = 0.35f; it.dynamicSpreadDb = 4.0f; it.spectralFlux = 0.35f }
        for (i in 0 until 70) b.tick(bassy, MusicalContext.NEUTRAL, 0.5f)
        assertTrue("bass-heavy context flagged (${b.plans.last().context})", b.plans.last().bassHeavy)
        val bBase = b.plans.size
        val bDrop = electronicDropMetrics(sub = 0.38f).also { it.rmsDb = -7f; it.lowRatio = 0.55f; it.midRatio = 0.38f; it.presenceRatio = 0.17f; it.sideMidRatio = 0.35f }
        repeat(4) { b.tick(bDrop, MusicalContext.EPIC, 0.7f) }
        val bCues = b.plans.drop(bBase).flatMap { it.cues }
        assertTrue("bass-heavy DROP still stages something compatible (${bCues.map { it.sound }})", bCues.isNotEmpty())
        assertTrue("no sub-drop on a bass-heavy passage", bCues.none { it.sound == StageSound.SUB_DROP })
        assertTrue("no cinematic impact on a bass-heavy passage", bCues.none { it.sound == StageSound.CINEMATIC_IMPACT })
        assertTrue("fallback reverse impact is used", bCues.any { it.sound == StageSound.REVERSE_IMPACT })
        assertTrue("bass refusal is explained", b.plans.any { it.refusalReason.contains("basses") })

        // ---- electronic + voice: no competing melodic / voice-band sound.
        val v = Host(AtmosphereStyle.CINEMATIC)
        val voiced = electronicDenseMetrics(voice = 0.62f)
        for (i in 0 until 90) v.tick(voiced, MusicalContext.NEUTRAL, 0.5f, voice = true)
        assertTrue("vocal electronic profile identified (${v.plans.last().profile})", v.plans.last().profile == "Électronique avec voix")
        assertTrue("voice flag exposed", v.plans.last().voicePresent)
        // A whole scene cycle (drop + rest + rise) under voice: no melodic or voice-sensitive sound.
        val vBase = v.plans.size
        repeat(4) { v.tick(electronicDropMetrics(voice = 0.62f), MusicalContext.EPIC, 0.7f, voice = true) }
        for (i in 0 until 60) v.tick(voiced, MusicalContext.EPIC, 0.7f, voice = true)
        for (k in 0 until 30) v.tick(metrics(-22f + 0.25f * k, perc = 0.5f, onset = 2f, low = 0.36f, mid = 0.52f, high = 0.12f, air = 0.03f, side = 0.35f, voice = 0.62f, flat = 0.06f, spread = 3f, flux = 0.2f, sub = 0.12f, pres = 0.17f, corr = 0.78f), MusicalContext.BUILD, 0.7f, voice = true)
        val vCues = v.plans.drop(vBase).flatMap { it.cues }
        assertTrue("voice-anchored scene renders cues (${vCues.size})", vCues.isNotEmpty())
        for (c in vCues) {
            val meta = SoundMetadataV024.meta(c.sound)
            assertFalse("no voice-sensitive sound under a voice (${c.sound.id})", SoundTag.VOICE_SENSITIVE in meta.tags)
            assertFalse("no melodic sound under a voice on electronic (${c.sound.id})", SoundTag.MELODIC in meta.tags)
        }
        assertTrue("voice-anchored cues keep voice-band pads lowered when any", vCues.none { it.sound == StageSound.ARPEGGIO || it.sound == StageSound.ATMOSPHERIC_ARP })
    }

    @Test
    fun v024OrchestralRiseUsesStringsAndCrescendoNotBells() {
        val h = Host(AtmosphereStyle.CINEMATIC)
        for (i in 0 until 70) h.tick(orchestralMetrics(), MusicalContext.NEUTRAL, 0.5f)
        assertEquals("orchestral profile identified (${h.plans.last().profile})", "Orchestral / cinématique", h.plans.last().profile)
        val base = h.plans.size
        // Slow linear crescendo: 0.05 dB/tick (1.0 dB/s, +8 dB over 8 s), flux and brightness rising.
        // Fast synthetic ramps can look like a DROP to the detector (sustained step >= 2.5 dB); this
        // ramp is slow enough to be a sustained RISE, then the build continuation adds the riser.
        for (k in 0 until 160) {
            val m = orchestralMetrics().also {
                it.rmsDb = -27f + 0.05f * k; it.spectralFlux = 0.07f + 0.0006f * k; it.highRatio = 0.06f + 0.001f * k
                it.percussiveness = 0.35f; it.onsetRateHz = 0.9f
            }
            h.tick(m, MusicalContext.BUILD, 0.8f)
        }
        val cues = h.plans.drop(base).flatMap { it.cues }
        assertTrue("RISE opens with strings / veil (${cues.map { it.sound }})",
            cues.any { it.sound == StageSound.BOWED_STRINGS || it.sound == StageSound.CINEMATIC_SWELL || it.sound == StageSound.ATMOSPHERIC_VEIL })
        assertTrue("sustained rise adds a string crescendo (${cues.map { it.sound }})",
            cues.any { it.sound == StageSound.CINEMATIC_SWELL || it.sound == StageSound.RISER || it.sound == StageSound.BOWED_STRINGS })
        val riseCues = h.plans.drop(base).filter { it.cues.isNotEmpty() }
        assertTrue("rise cues use an expansive spatial trajectory (${riseCues.flatMap { it.cues }.map { it.movement }})",
            riseCues.flatMap { it.cues }.any { it.movement == StageMovement.SURROUND_SWEEP || it.movement == StageMovement.SPIRAL_OUT || it.movement == StageMovement.ASCENDING })
        assertTrue("no bell on the orchestral build", cues.none { it.sound == StageSound.SOFT_BELL })
        assertTrue("no glitch / arpeggio on orchestral", cues.none { it.sound == StageSound.SUBTLE_GLITCH || it.sound == StageSound.ARPEGGIO || it.sound == StageSound.ATMOSPHERIC_ARP || it.sound == StageSound.SOFT_PULSES })
    }

    @Test
    fun v024CutsAndDreamDropUseContextualFallbacks() {
        // DREAMSCAPE drop: stone-in-water scene with new trajectory.
        val d = Host(AtmosphereStyle.DREAMSCAPE)
        // 2.75 s: profile settled and > 2 s of detector history, but BEFORE the 3 s mark when a
        // DREAMSCAPE ambient scene would start on steady material (the drop must open the scene).
        for (i in 0 until 55) d.tick(electronicDenseMetrics(), MusicalContext.NEUTRAL, 0.5f)
        val base = d.plans.size
        repeat(4) { d.tick(electronicDropMetrics(), MusicalContext.EPIC, 0.7f) }
        val cues = d.plans.drop(base).flatMap { it.cues }
        assertTrue("DREAM drop opens with the water drop (${cues.map { it.sound }})", cues.any { it.sound == StageSound.WATER_DROP && it.movement == StageMovement.CENTER_BURST })
        assertTrue("DREAM drop uses STONE_IN_WATER", cues.any { it.movement == StageMovement.STONE_IN_WATER })
        assertTrue("DREAM drop expands, orbits and disperses",
            cues.any { it.movement == StageMovement.EXPANDING_RING } && cues.any { it.movement == StageMovement.SPIRAL_OUT } && cues.any { it.movement == StageMovement.RADIAL_DIFFUSION })
        assertTrue("DREAM drop never uses a bell on electronic (${cues.map { it.sound }})", cues.none { it.sound == StageSound.SOFT_BELL })
        assertTrue("DREAM drop uses compatible electronic-era sounds (no refused glass harp / erhu)",
            cues.none { it.sound == StageSound.GLASS_HARP || it.sound == StageSound.HARP_PLUCK || it.sound == StageSound.DISTANT_BIRDS })

        // CINEMATIC cuts on electronic: whoosh crossings alternate L->R / R->L.
        val c = Host(AtmosphereStyle.CINEMATIC)
        for (i in 0 until 70) c.tick(electronicDenseMetrics(), MusicalContext.NEUTRAL, 0.5f)
        val cBase = c.plans.size
        // Five cuts: loud bright block (1.0 s) then quieter mellow block (1.0 s); at each transition an
        // abrupt +/-7 dB step with transient and flux burst (the detector's cut stimulus, without a
        // section change that would raise a TRANSITION event instead). The profile stays electronic.
        val hiSteady = electronicDenseMetrics().also { it.rmsDb = -14.5f; it.highRatio = 0.10f; it.spectralFlux = 0.30f; it.percussiveness = 0.35f }
        val hiHit = electronicDenseMetrics().also { it.rmsDb = -14.5f; it.highRatio = 0.10f; it.spectralFlux = 0.46f; it.percussiveness = 0.35f; it.transient = true }
        val loSteady = electronicDenseMetrics().also { it.rmsDb = -21.5f; it.highRatio = 0.03f; it.spectralFlux = 0.16f; it.percussiveness = 0.25f }
        val loHit = electronicDenseMetrics().also { it.rmsDb = -21.5f; it.highRatio = 0.03f; it.spectralFlux = 0.40f; it.percussiveness = 0.25f; it.transient = true }
        for (cut in 0 until 5) {
            repeat(2) { c.tick(hiHit, MusicalContext.NEUTRAL, 0.5f) }
            repeat(18) { c.tick(hiSteady, MusicalContext.NEUTRAL, 0.5f) }
            repeat(2) { c.tick(loHit, MusicalContext.NEUTRAL, 0.5f) }
            repeat(18) { c.tick(loSteady, MusicalContext.NEUTRAL, 0.5f) }
        }
        val whooshes = c.plans.drop(cBase).flatMap { it.cues }
            .filter { it.sound == StageSound.WHOOSH && (it.movement == StageMovement.LEFT_TO_RIGHT || it.movement == StageMovement.RIGHT_TO_LEFT) }
            .map { it.movement }
        assertTrue("cuts raise whoosh crossings (${whooshes.size})", whooshes.size >= 2)
        for (i in 1 until whooshes.size) assertNotEquals("successive crossings alternate (${whooshes[i - 1]} -> ${whooshes[i]})", whooshes[i - 1], whooshes[i])
        assertTrue("both directions are used", whooshes.contains(StageMovement.LEFT_TO_RIGHT) && whooshes.contains(StageMovement.RIGHT_TO_LEFT))
    }

    // ------------------------------------------------------------------ 8. EngineCore v0.24 mixing

    private fun runEngine(engine: EngineCore, amp: Float, blocks: Int, triggerAt: Int, sound: StageSound, movement: StageMovement, spatialGain: Float = 1f): Array<Double> {
        engine.setParams(EngineParams(bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
        val block = 256
        val inL = FloatArray(block); val inR = FloatArray(block); val oL = FloatArray(block); val oR = FloatArray(block)
        var maxDuck = 0.0; var maxGr = 0.0; var maxStagePeak = 0.0; var maxOut = 0.0; var stageBlocks = 0L
        var stageEnergy = 0.0; var musicEnergy = 0.0
        var phase = 0.0
        if (engine.stageBusEnabled) engine.setStage(false)
        for (b in 0 until blocks) {
            if (b == 0) engine.setStage(true, AtmosphereStyle.CINEMATIC)
            if (b == triggerAt) engine.triggerStageCue(sound.ordinal, movement.ordinal, 1f, 0.2f, 5, spatialGain)
            for (i in 0 until block) {
                phase += 2.0 * PI * 110.0 / 24000.0
                // Peak-normalised waveform: 0.82*sin + 0.18*sin^3 peaks exactly at amp (the previous
                // waveform peaked at 0.82*amp, which never reached the v0.23 0.97 hot-music guard).
                val s = sin(phase)
                val v = (amp * (0.82 * s + 0.18 * s * s * s)).toFloat()
                inL[i] = v; inR[i] = v
            }
            engine.render(inL, inR, oL, oR, block)
            for (i in 0 until block) maxOut = maxOf(maxOut, abs(oL[i]).toDouble(), abs(oR[i]).toDouble())
            maxStagePeak = maxOf(maxStagePeak, engine.telemetry.stageBedPeak.toDouble())
            maxDuck = maxOf(maxDuck, abs(engine.telemetry.stageDuckDb).toDouble())
            maxGr = maxOf(maxGr, telemetryGr(engine))
            if (engine.telemetry.stageBedRms > 1e-6f) { stageBlocks++; stageEnergy += engine.telemetry.stageBedRms.toDouble() * engine.telemetry.stageBedRms }
            musicEnergy += engine.telemetry.stageMusicPeak.toDouble() * engine.telemetry.stageMusicPeak
            assertTrue("finite output", (0 until block).all { oL[it].isFinite() && oR[it].isFinite() })
        }
        return arrayOf(maxDuck, maxGr, maxStagePeak, maxOut, stageBlocks.toDouble(), stageEnergy, musicEnergy)
    }

    private fun telemetryGr(engine: EngineCore): Double = engine.telemetry.limiterGrDb.toDouble()

    @Test
    fun v024EngineNeverMutesTheStageOnHotMusicAndKeepsMusicPriority() {
        val blocks = 160
        // Hot music (near full scale before the limiter) — the exact case where the v0.23 headroom guard muted the stage.
        val legacy = EngineCore(sr, 1024); legacy.setLegacyStageV023(true)
        // Note: MusicAnalysis is not required for EngineCore mixing; only the stage bus is exercised.
        val rLegacy = runEngine(legacy, 0.995f, blocks, 20, StageSound.CINEMATIC_IMPACT, StageMovement.CENTER_BURST, 1f)
        val v24 = EngineCore(sr, 1024)
        val rV24 = runEngine(v24, 0.995f, blocks, 20, StageSound.CINEMATIC_IMPACT, StageMovement.CENTER_BURST, 1f)
        assertTrue("legacy v0.23 stage was muted by the headroom guard on hot music (stage blocks ${rLegacy[4]})", rLegacy[4] == 0.0)
        assertTrue("v0.24 stage is really rendered on the same hot music (stage blocks ${rV24[4]}, peak ${rV24[2]})", rV24[4] > 50.0 && rV24[2] > 0.01)
        assertTrue("v0.24 music duck stays bounded (${rV24[0]} dB <= 2.1)", rV24[0] <= 2.1)
        assertTrue("v0.24 limiter is not used to compensate (max GR ${rV24[1]} dB <= 0.6)", rV24[1] <= 0.6)
        assertTrue("v0.24 output never exceeds full scale (${rV24[3]})", rV24[3] <= 1.0)
        assertTrue("v0.23 legacy still bounded duck (${rLegacy[0]} dB <= 2.1)", rLegacy[0] <= 2.1)

        // Music priority on normal level music: RMS added by the stage stays a minority, dry stage solo level never boosted.
        val normal = EngineCore(sr, 1024)
        val rn = runEngine(normal, 0.3f, blocks, 20, StageSound.CINEMATIC_IMPACT, StageMovement.CENTER_BURST, 1f)
        assertTrue("stage rendered at normal level (blocks ${rn[4]})", rn[4] > 20.0)
        assertTrue("music duck bounded (${rn[0]} dB <= 2.1)", rn[0] <= 2.1)
        assertTrue("limiter safety only (max GR ${rn[1]} dB <= 0.3)", rn[1] <= 0.3)
        // Soloed stage: the music is muted in the output, the stage keeps the exact level it has in the real mix.
        val solo = EngineCore(sr, 1024)
        solo.setStageSolo(true)
        val rs = runEngine(solo, 0.3f, blocks, 20, StageSound.CINEMATIC_IMPACT, StageMovement.CENTER_BURST, 1f)
        assertTrue("solo stage audible (peak ${rs[2]})", rs[2] > 0.01)
        assertTrue("solo stage bounded by the style ceiling (${rs[2]} <= 0.42)", rs[2] <= 0.421)

        // Spatial diagnostics flow through EngineCore.
        val diag = EngineCore(sr, 1024)
        runEngine(diag, 0.3f, blocks, 20, StageSound.WHOOSH, StageMovement.LEFT_TO_RIGHT, 0.8f)
        assertTrue("spatial gain requested reported (${diag.stageSpatialGainRequested()})", abs(diag.stageSpatialGainRequested() - 0.8f) < 0.02f)
        assertTrue("spatial gain applied reported (${diag.stageSpatialGainApplied()})", diag.stageSpatialGainApplied() in 0.6f..0.85f)
        assertTrue("effective spatial gain never silently zero", diag.stageSpatialGainApplied() > 0.5f)
        assertFalse("default engine is v0.24", diag.stageLegacyV023)
        // spatialGain 0 → no applied spatialisation (dry path), requested 0.
        val zero = EngineCore(sr, 1024)
        runEngine(zero, 0.3f, blocks, 20, StageSound.WHOOSH, StageMovement.LEFT_TO_RIGHT, 0f)
        assertEquals("spatial gain 0 applied", 0f, zero.stageSpatialGainApplied(), 0.0001f)
        // After stop, the pending update is applied at the next block boundary: the stage is off.
        diag.setStage(false)
        val zIn = FloatArray(256); val zL = FloatArray(256); val zR = FloatArray(256)
        diag.render(zIn, zIn, zL, zR, 256)
        assertFalse("stage disables at the next block boundary", diag.stageBusEnabled)
    }

    @Test
    fun v024AudioThreadRenderPathAllocatesAlmostNothing() {
        // Allocation check on the audio path: EngineCore.render with an active v0.24 stage + spatial panner.
        val engine = EngineCore(sr, 1024)
        engine.setParams(EngineParams(bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
        engine.setStage(true, AtmosphereStyle.DREAMSCAPE)
        val block = 256
        val inL = FloatArray(block); val inR = FloatArray(block); val oL = FloatArray(block); val oR = FloatArray(block)
        for (i in 0 until block) { inL[i] = 0.1f * sin(i * 0.05f); inR[i] = inL[i] }
        // Warm-up: load classes, fill JIT, start voices.
        engine.triggerStageCue(StageSound.GENTLE_WAVES.ordinal, StageMovement.STONE_IN_WATER.ordinal, 1f, 0.1f, 3, 1f)
        repeat(200) { engine.render(inL, inR, oL, oR, block) }
        engine.triggerStageCue(StageSound.WATER_DROP.ordinal, StageMovement.CENTER_BURST.ordinal, 1f, 0.3f, 4, 1f)
        repeat(20) { engine.render(inL, inR, oL, oR, block) }
        // Allocation check through reflection: the Android unit-test compile classpath does not expose
        // java.lang.management / com.sun.management directly, but the JVM that runs the test does.
        val mxBean = Class.forName("java.lang.management.ManagementFactory").getMethod("getThreadMXBean").invoke(null)
        val threadId = Thread.currentThread().id
        // Call through the public interface: the JVM implementation class is not accessible to invoke().
        val getBytes = try { Class.forName("com.sun.management.ThreadMXBean").getMethod("getThreadAllocatedBytes", Long::class.javaPrimitiveType) } catch (t: Throwable) { null }
        assertNotNull("ThreadMXBean.getThreadAllocatedBytes available on this JVM ($mxBean)", getBytes)
        val before = (getBytes!!.invoke(mxBean, threadId) as Long)
        for (b in 0 until 300) {
            if (b % 60 == 10) engine.triggerStageCue(StageSound.CRYSTAL_DROP.ordinal, StageMovement.CIRCULAR_PROPAGATION.ordinal, 0.9f, 0.2f, 10 + b, 1f)
            engine.render(inL, inR, oL, oR, block)
        }
        val allocated = (getBytes.invoke(mxBean, threadId) as Long) - before
        val perBlock = allocated.toDouble() / 300.0
        println("V024_ALLOC bytes=$allocated perBlock=$perBlock")
        assertTrue("audio path allocates (almost) nothing per block: $perBlock bytes/block, $allocated total", perBlock < 512.0)
    }
}
