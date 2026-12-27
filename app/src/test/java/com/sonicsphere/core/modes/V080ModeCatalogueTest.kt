package com.sonicsphere.core.modes

import com.sonicsphere.core.engine.EffectType
import com.sonicsphere.core.profiles.ProfileCodec
import com.sonicsphere.core.smart.SmartConfig
import com.sonicsphere.core.smart.SmartPersonality
import com.sonicsphere.ui.PlasmaControl
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * V0.8 catalogue, documentation, intelligence modes and persistence guarantees.
 */
class V080ModeCatalogueTest {

    @Test
    fun twentyFourSpecifiedModesArePresentAndDocumented() {
        val numbered = Modes.all.mapNotNull { spec -> ModeMeta.guideNumber(spec.id)?.let { it to spec } }
        assertEquals("22 static numbered modes", 22, numbered.size)
        assertEquals((1..22).toList(), numbered.map { it.first }.sorted())
        assertEquals("every guide number maps to a distinct mode", 22, numbered.map { it.second.id }.distinct().size)

        for ((number, spec) in numbered) {
            val info = ModeMeta.info(spec.id)
            assertTrue("#$number ${spec.id}: use cases documented", info.useCases.length > 10)
            assertTrue("#$number ${spec.id}: voice handling documented", info.voiceHandling.length > 10)
            assertTrue("#$number ${spec.id}: dynamic behaviour documented", info.dynamicBehavior.length > 10)
            assertTrue("#$number ${spec.id}: not a copy of another sheet", info.voiceHandling != "Aucun traitement.")
            assertTrue("#$number ${spec.id}: family set", spec.family != ModeFamily.INTELLIGENCE)
        }
        assertEquals(ModeFamily.SPATIAL, spec(1).family)
        assertEquals(ModeFamily.IMMERSION, spec(6).family)
        assertEquals(ModeFamily.AMBIENT_SPACE, spec(7).family)
        assertEquals(ModeFamily.MUSIC, spec(15).family)
        assertEquals(ModeFamily.ADAPTIVE, spec(19).family)
        assertEquals(ModeFamily.CUSTOM, spec(21).family)
        assertEquals(ModeFamily.PROTECTION, spec(22).family)
        assertEquals(ModeId.MUSIC, spec(15).id)
        assertEquals(ModeId.INSTRUMENTAL, spec(17).id)
        assertEquals(ModeId.LIMITER, spec(22).id)

        val intel = ModeMeta.intelligence
        assertEquals(listOf(23, 24), intel.map { it.number })
        assertEquals(listOf("SMART Balanced", "SMART Immersive"), intel.map { it.name })
        assertEquals(listOf("BALANCED", "IMMERSIVE"), intel.map { it.id })
        for (m in intel) {
            assertTrue("${m.name} tagline", m.tagline.length > 15)
            assertTrue("${m.name} description", m.description.length > 40)
            assertTrue("${m.name} howItWorks", m.howItWorks.length > 60)
            assertTrue("${m.name} limits", m.limits.length > 30)
            assertTrue("${m.name} useCases", m.useCases.length > 15)
        }
        assertEquals(ModeMeta.requiredNumbers(), (numbered.map { it.first } + intel.map { it.number }).sorted())

        // Display order: families in order, numbered modes ascending inside a family, extras last.
        val ordered = ModeMeta.ordered(Modes.all)
        assertEquals(32, ordered.size)
        assertEquals(ordered.map { it.id }.toSet(), Modes.all.map { it.id }.toSet())
        var prevFamily = -1
        var prevNumber = -1
        for (spec in ordered) {
            val info = ModeMeta.info(spec.id)
            assertTrue("families ordered", info.family.ordinal >= prevFamily)
            if (info.family.ordinal == prevFamily) {
                val n = info.guideNumber ?: 999
                assertTrue("numbers ascending inside ${info.family}", n >= prevNumber)
                prevNumber = n
            } else {
                prevFamily = info.family.ordinal
                prevNumber = info.guideNumber ?: 999
            }
        }
    }

    private fun spec(number: Int): ModeSpec = Modes.all.first { ModeMeta.guideNumber(it.id) == number }

    private fun signature(spec: ModeSpec): List<Any> =
        spec.layers.map { listOf(it.id, it.type, it.mix, it.gainDb, it.params.toSortedMap()) } + listOf(spec.bypass)

    @Test
    fun newMusicModesHaveRealGraphsAndAreNotDuplicates() {
        val music = Modes.spec(ModeId.MUSIC)
        val instr = Modes.spec(ModeId.INSTRUMENTAL)
        for (s in listOf(music, instr)) {
            assertFalse("${s.id} is not bypass", s.bypass)
            assertTrue("${s.id} has real layers", s.layers.size >= 3)
            assertTrue("${s.id} layers enabled", s.layers.all { it.enabled })
            assertTrue("${s.id} has a real EQ", s.layers.any { it.type == EffectType.CUSTOM_EQ })
            assertTrue("${s.id} has stereo widening", s.layers.any { it.type == EffectType.STEREO_WIDENING })
        }
        assertTrue("MUSIC has crossfeed", music.layers.any { it.type == EffectType.CROSSFEED })
        assertTrue("MUSIC has loudness balance", music.layers.any { it.type == EffectType.LOUDNESS_BALANCE })
        assertTrue("INSTRUMENTAL has gentle compression", instr.layers.any { it.type == EffectType.COMPRESSOR })
        assertFalse("INSTRUMENTAL has no reverb", instr.layers.any { it.type == EffectType.REVERB })
        assertNotEquals(signature(music), signature(instr))
        for (other in Modes.all) {
            if (other.id == ModeId.MUSIC || other.id == ModeId.INSTRUMENTAL) continue
            assertNotEquals("MUSIC must differ from ${other.id}", signature(music), signature(other))
            assertNotEquals("INSTRUMENTAL must differ from ${other.id}", signature(instr), signature(other))
        }
        // Legacy names kept explicit for users.
        assertEquals("Stereo Reference", Modes.spec(ModeId.ORIGINAL).name)
        assertEquals("360° Immersive (Atmos-inspired)", Modes.spec(ModeId.IMMERSIVE_360).name)
        assertEquals("Peak Guard", Modes.spec(ModeId.LIMITER).name)
        assertTrue("Peak Guard is independent protection", Modes.spec(ModeId.LIMITER).layers.any { it.type == EffectType.LIMITER })
    }

    @Test
    fun smartPersonalityIsParsedAndPersisted() {
        assertEquals(SmartPersonality.BALANCED, SmartPersonality.parse(null))
        assertEquals(SmartPersonality.BALANCED, SmartPersonality.parse(""))
        assertEquals(SmartPersonality.BALANCED, SmartPersonality.parse("inconnu"))
        assertEquals(SmartPersonality.BALANCED, SmartPersonality.parse("balanced"))
        assertEquals(SmartPersonality.IMMERSIVE, SmartPersonality.parse("immersive"))
        assertEquals(SmartPersonality.IMMERSIVE, SmartPersonality.parse(" IMMERSIVE "))
        assertEquals(SmartPersonality.BALANCED, SmartConfig().personality)

        assertEquals(SmartPersonality.BALANCED, PlasmaControl.personalityFor("BALANCED"))
        assertEquals(SmartPersonality.BALANCED, PlasmaControl.personalityFor("smart balanced"))
        assertEquals(SmartPersonality.IMMERSIVE, PlasmaControl.personalityFor("IMMERSIVE"))
        assertEquals(SmartPersonality.IMMERSIVE, PlasmaControl.personalityFor("SMART Immersive"))
        assertNull(PlasmaControl.personalityFor("autre"))

        // Round-trip of the two personalities through the stored JSON codec.
        for (p in SmartPersonality.entries) {
            val cfg = SmartConfig(personality = p, sensitivity = 0.7f, locked = true, lockedProfile = ModeId.CONCERT, holdMs = 1800L)
            val decoded = ProfileCodec.decodeSmartStored(ProfileCodec.encodeSmart(cfg))
            assertEquals("round-trip $p", cfg, decoded)
            assertEquals(p, decoded!!.personality)
        }
        // A configuration saved before V0.8 (no "personality" key) decodes to SMART Balanced.
        val legacyRoot = JSONObject(ProfileCodec.encodeSmart(SmartConfig(sensitivity = 0.8f, holdMs = 2000L)))
        legacyRoot.getJSONObject("smart").remove("personality")
        val legacy = ProfileCodec.decodeSmartStored(legacyRoot.toString())
        assertEquals(SmartPersonality.BALANCED, legacy?.personality)
        assertEquals(0.8f, legacy!!.sensitivity, 0.0001f)
    }
}
