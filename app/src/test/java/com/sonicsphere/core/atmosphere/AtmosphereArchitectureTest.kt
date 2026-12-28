package com.sonicsphere.core.atmosphere

import com.sonicsphere.core.engine.EffectType
import com.sonicsphere.core.engine.EngineCore
import com.sonicsphere.core.engine.EngineParams
import com.sonicsphere.core.engine.LayerConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sin

/**
 * v0.15 tests for the SMART Artistic Atmosphere architecture (JVM only, atmosphere NOT enabled
 * in playback). They prove the contracts: bounded library and licences, style limits, voice
 * masking, hysteresis, progressive crossfades, immediate disable, headroom, mono compatibility
 * and independence from the original DSP chain.
 */
class AtmosphereArchitectureTest {
    private val sr = 48000
    private val block = 256

    private fun cue(
        valence: Float = 0.7f, arousal: Float = 0.3f, energy: Float = 0.3f, confidence: Float = 0.9f,
        transition: Boolean = false, voice: Boolean = false, silence: Boolean = false, clipping: Boolean = false,
        t: Long = 0L,
    ) = AtmosphereCue(valence, arousal, energy, confidence, "CONTEMPLATIVE", transition, "VERSE", silence, clipping, voice, t)

    @Test
    fun libraryIsSmallLicenceTrackedAndUnique() {
        // v0.19: 12 original procedural textures (v0.18 had 4; the v0.15 contract test is updated
        // to the new bounded library, with the same licence/provenance/bounds requirements).
        assertEquals(12, AtmosphereLibrary.SIZE)
        assertEquals(AtmosphereLibrary.SIZE, AtmosphereLibrary.textures.size)
        assertEquals(AtmosphereLibrary.SIZE, AtmosphereLibrary.textures.map { it.id }.toSet().size)
        assertEquals(10, AtmosphereLibrary.events.size) // 3 legacy + 4 cinematic + 3 dreamscape
        for (t in AtmosphereLibrary.textures) {
            assertTrue("${t.id} licence", t.license.contains("Apache-2.0"))
            assertTrue("${t.id} provenance", t.provenance.isNotBlank())
            assertTrue("${t.id} band", t.bandLowHz in 20f..20000f && t.bandHighHz > t.bandLowHz)
            assertTrue("${t.id} base peak bounded", t.basePeak > 0f && t.basePeak <= 1f)
            assertTrue("${t.id} coherence", t.stereoCoherence in 0f..1f)
            assertTrue("${t.id} category", t.category.label.isNotBlank())
            assertTrue("${t.id} tags", t.tags.isNotEmpty())
            assertTrue("${t.id} source", t.sourceType.isNotBlank() && t.attribution.isNotBlank())
        }
    }

    @Test
    fun stylesRespectTheirBudgetsAndOrdering() {
        val d = AtmosphereDirector()
        val c = cue(valence = 0.8f, arousal = 0.25f, energy = 0.25f, confidence = 1f)
        val director = d.plan(c, AtmosphereStyle.DIRECTOR).copyOf()
        val cinematic = d.plan(c, AtmosphereStyle.CINEMATIC).copyOf()
        val dream = d.plan(c, AtmosphereStyle.DREAMSCAPE).copyOf()
        assertEquals("Director: at most one texture", 1, director.count { it > 1e-4f })
        assertTrue("Director: <= 2 textures", cinematic.count { it > 1e-4f } <= 2)
        assertTrue("Dreamscape: <= 3 textures", dream.count { it > 1e-4f } <= 3)
        for (style in AtmosphereStyle.values()) {
            val target = d.plan(c, style)
            assertTrue("${style.name} target bounded by style max (${target.max()})", target.max() <= style.maxBedLevel + 1e-5f)
            assertTrue("${style.name} target positive", target.max() > 0f)
            assertTrue("${style.name} finite", target.all { it.isFinite() && it >= 0f })
        }
        assertTrue(director.max() < cinematic.max())
        assertTrue(cinematic.max() < dream.max())
    }

    @Test
    fun directorRefusesToGuessWithoutReliableEmotionOrUsableAudio() {
        val d = AtmosphereDirector()
        val styles = AtmosphereStyle.values()
        val cases = listOf(
            cue(confidence = 0.10f),
            AtmosphereCue(valence = Float.NaN, arousal = 0.4f, confidence = 0.9f),
            AtmosphereCue(valence = 0.4f, arousal = Float.NaN, confidence = 0.9f),
            cue(silence = true),
            cue(clipping = true),
        )
        for (c in cases) for (s in styles) {
            val t = d.plan(c, s)
            assertTrue("no atmosphere for unreliable cue under ${s.name}", t.all { it == 0f })
        }
    }

    @Test
    fun voiceAnchorDucksTexturesThatMaskVocals() {
        val d = AtmosphereDirector()
        val voiceIdx = AtmosphereLibrary.textures.indices.filter { AtmosphereLibrary.textures[it].masksVoice }
        val freeIdx = AtmosphereLibrary.textures.indices.filter { !AtmosphereLibrary.textures[it].masksVoice }
        assertTrue("library has voice-masking textures", voiceIdx.isNotEmpty())
        assertTrue("library has non-masking textures", freeIdx.isNotEmpty())
        // Arousal/valence chosen so that a masking texture is selected without voice.
        val noisy = cue(valence = 0.55f, arousal = 0.55f, energy = 0.55f, confidence = 1f, voice = false)
        val sung = noisy.copy(voiceAnchor = true)
        for (style in listOf(AtmosphereStyle.CINEMATIC, AtmosphereStyle.DREAMSCAPE)) {
            val a = d.plan(noisy, style).copyOf()
            d.reset()
            val b = d.plan(sung, style).copyOf()
            for (i in voiceIdx) assertTrue("voice-masking texture ${AtmosphereLibrary.textures[i].id} ducked", b[i] <= a[i] * 0.06f + 1e-5f)
            assertTrue("some atmosphere remains with voice", b.max() > 0f)
        }
    }

    @Test
    fun activeSetIsHeldForTheMinimumHoldTime() {
        val d = AtmosphereDirector()
        val calm = cue(valence = 0.85f, arousal = 0.15f, energy = 0.15f, confidence = 1f, t = 0L)
        val energetic = cue(valence = 0.2f, arousal = 0.95f, energy = 0.95f, confidence = 1f, t = 0L)
        val first = d.plan(calm, AtmosphereStyle.DREAMSCAPE).copyOf()
        val firstIdx = first.indices.filter { first[it] > 1e-4f }
        assertTrue(firstIdx.isNotEmpty())
        // 3 s later, opposite mood: hold prevents a layer switch.
        val held = d.plan(energetic.copy(timestampMs = 3_000L), AtmosphereStyle.DREAMSCAPE).copyOf()
        assertEquals("same texture set during hold", firstIdx, held.indices.filter { held[it] > 1e-4f })
        // After 13 s the new mood can take over.
        val freed = d.plan(energetic.copy(timestampMs = 13_000L), AtmosphereStyle.DREAMSCAPE).copyOf()
        val freedIdx = freed.indices.filter { freed[it] > 1e-4f }
        assertTrue("set changes after hold", freedIdx != firstIdx)
    }

    @Test
    fun eventsOnlyForCinematicAndDreamscapeAtBoundedRate() {
        val d = AtmosphereDirector()
        val c = cue(transition = true, t = 0L)
        d.plan(c, AtmosphereStyle.DIRECTOR)
        assertFalse("Director has no events", d.eventsEnabled)
        assertFalse(d.eventPending)
        d.reset()
        d.plan(c, AtmosphereStyle.CINEMATIC)
        assertTrue(d.eventsEnabled)
        assertTrue("first transition raises an event", d.eventPending)
        d.plan(c.copy(timestampMs = 2_000L), AtmosphereStyle.CINEMATIC)
        assertFalse("events are rate-limited", d.eventPending)
        d.plan(c.copy(timestampMs = 9_000L), AtmosphereStyle.CINEMATIC)
        assertTrue("event allowed again after 8 s", d.eventPending)
    }

    @Test
    fun mixerCrossfadesProgressivelyAndDisablesImmediately() {
        val mixer = AtmosphereMixer(sr)
        val outL = FloatArray(block); val outR = FloatArray(block)
        val target = FloatArray(AtmosphereLibrary.SIZE); target[0] = 0.10f
        mixer.setTarget(target)
        mixer.setEnabled(true)
        var prevL = 0f; var prevR = 0f
        var maxStep = 0f
        var peakAt = FloatArray(60)
        for (b in 0 until 60) {
            val p = mixer.render(outL, outR, block, 0f)
            peakAt[b] = p
            if (b > 0) {
                for (i in 0 until block) {
                    maxStep = maxOf(maxStep, abs(outL[i] - prevL), abs(outR[i] - prevR))
                    prevL = outL[i]; prevR = outR[i]
                }
            } else {
                prevL = outL[block - 1]; prevR = outR[block - 1]
            }
            assertTrue("finite samples", outL.all { it.isFinite() } && outR.all { it.isFinite() })
        }
        // 60 blocks = 320 ms: soft start (no jump to full level in the first block).
        assertTrue("first block is quiet (${peakAt[0]})", peakAt[0] < 0.01f)
        assertTrue("level grows progressively", peakAt[59] > peakAt[5] && peakAt[5] > peakAt[0])
        assertTrue("no click during fade-in (maxStep=$maxStep)", maxStep < 0.01f)
        // Immediate disable: next block is exact digital silence.
        mixer.setEnabled(false)
        val p = mixer.render(outL, outR, block, 0f)
        assertEquals(0f, p, 0f)
        assertTrue(outL.all { it == 0f } && outR.all { it == 0f })
        assertTrue("disabled mixer emits nothing", mixer.render(outL, outR, block, 0f) == 0f)
    }

    @Test
    fun mixerStaysAudibleAndBoundedWithLoudMusic() {
        // v0.18: the bed is no longer muted by the post-limiter music peak. It renders at its own
        // bounded level (hard cap 0.35 FS); EngineCore ducks the music by the bed peak so that
        // music + bed <= 0.97 (covered by V018AtmosphereAudibleTest).
        val mixer = AtmosphereMixer(sr, ceiling = 0.97f)
        val outL = FloatArray(block); val outR = FloatArray(block)
        val target = FloatArray(AtmosphereLibrary.SIZE) { 0.10f }
        mixer.setTarget(target); mixer.setEnabled(true)
        var worst = 0f
        for (b in 0 until 400) { // ~2.1 s: mixes reach their targets
            mixer.render(outL, outR, block, 0.95f)
            for (i in 0 until block) {
                worst = maxOf(worst, abs(outL[i]), abs(outR[i]))
                assertTrue("bed never exceeds its hard cap", abs(outL[i]) <= 0.35f + 1e-4f && abs(outR[i]) <= 0.35f + 1e-4f)
            }
        }
        assertTrue("bed is audible with loud music (worst=$worst)", worst > 0.02f)
        // Saturated targets are still bounded by the hard cap.
        val hot = FloatArray(AtmosphereLibrary.SIZE) { 1f }
        mixer.setTarget(hot)
        var peak = 0f
        for (b in 0 until 100) peak = maxOf(peak, mixer.render(outL, outR, block, 0.95f))
        assertTrue("bed stays below hard cap (peak=$peak)", peak <= 0.35f + 1e-4f)
        assertTrue("hot bed is audible", peak > 0.02f)
    }

    @Test
    fun texturesAreMonoCompatibleAndDeterministic() {
        for (idx in 0 until AtmosphereLibrary.SIZE) {
            val m1 = AtmosphereMixer(sr); val m2 = AtmosphereMixer(sr)
            val out1L = FloatArray(block); val out1R = FloatArray(block)
            val out2L = FloatArray(block); val out2R = FloatArray(block)
            val target = FloatArray(AtmosphereLibrary.SIZE); target[idx] = 0.25f
            m1.setTarget(target); m1.setEnabled(true)
            m2.setTarget(target); m2.setEnabled(true)
            var sLL = 0.0; var sRR = 0.0; var sLR = 0.0
            for (b in 0 until 300) {
                m1.render(out1L, out1R, block, 0f)
                m2.render(out2L, out2R, block, 0f)
                for (i in 0 until block) {
                    sLL += out1L[i].toDouble() * out1L[i]
                    sRR += out1R[i].toDouble() * out1R[i]
                    sLR += out1L[i].toDouble() * out1R[i]
                    assertEquals("deterministic L ${AtmosphereLibrary.textures[idx].id}", out1L[i], out2L[i], 0f)
                    assertEquals("deterministic R ${AtmosphereLibrary.textures[idx].id}", out1R[i], out2R[i], 0f)
                }
            }
            val corr = (sLR / kotlin.math.sqrt(sLL * sRR)).toFloat()
            val tex = AtmosphereLibrary.textures[idx]
            assertTrue("${tex.id} mono compatible (corr=$corr)", corr >= 0.25f)
            assertTrue("${tex.id} energy present", sLL > 1e-6)
        }
    }

    @Test
    fun atmosphereBusNeverChangesTheOriginalEngineOutput() {
        fun run(withAtmosphere: Boolean): FloatArray {
            val engine = EngineCore(sr)
            val inL = FloatArray(block); val inR = FloatArray(block)
            val outL = FloatArray(block); val outR = FloatArray(block)
            val bedL = FloatArray(block); val bedR = FloatArray(block)
            val mixer = AtmosphereMixer(sr)
            val target = FloatArray(AtmosphereLibrary.SIZE) { 0.15f }
            mixer.setTarget(target); mixer.setEnabled(withAtmosphere)
            val layers = listOf(
                LayerConfig("space", EffectType.SPATIAL_3D, true, 0.3f, params = mapOf("focus" to 0.2f)),
                LayerConfig("rev", EffectType.REVERB, true, 0.1f, params = mapOf("room" to 0.5f)),
            )
            engine.setParams(EngineParams(layers = layers))
            val all = FloatArray(120 * block)
            for (b in 0 until 120) {
                for (i in 0 until block) {
                    val t = (b * block + i).toDouble() / sr
                    inL[i] = (0.3 * sin(2 * Math.PI * 220 * t)).toFloat()
                    inR[i] = (0.3 * sin(2 * Math.PI * 330 * t)).toFloat()
                }
                engine.render(inL, inR, outL, outR, block)
                if (withAtmosphere) mixer.render(bedL, bedR, block, engine.telemetry.outPeak)
                System.arraycopy(outL, 0, all, b * block, block)
            }
            return all
        }
        val a = run(false); val b = run(true)
        assertTrue("engine output is bit-identical with or without atmosphere", a.contentEquals(b))
    }
}
