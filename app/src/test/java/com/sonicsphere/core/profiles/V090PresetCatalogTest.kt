package com.sonicsphere.core.profiles

import com.sonicsphere.core.engine.EffectType
import com.sonicsphere.core.engine.LayerConfig
import com.sonicsphere.core.modes.ModeId
import com.sonicsphere.core.modes.Modes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

/**
 * v0.9 catalogue decisions: the 32 modes (including Instrumental) are preserved, the 9 technical
 * presets are removed from the built-in profiles, the spatial presets are byte-for-byte unchanged
 * and existing user profiles are never touched.
 */
class V090PresetCatalogTest {

    private val removedIds = listOf(
        "mode_binaural", "mode_ambisonics", "mode_instrumental", "mode_bass", "mode_crossfeed",
        "mode_equalizer", "mode_treble", "mode_compressor", "mode_loudness",
    )

    @Test fun nineTechnicalPresetsAreRemovedFromBuiltIns() {
        val store = ProfileStore(null, nowMs = { 1_000L }, random = Random(1))
        val all = store.all()
        assertEquals(9, ProfileStore.REMOVED_TECHNICAL_PRESET_IDS.size)
        for (id in removedIds) {
            assertNull("removed preset $id must not exist", store.byId(id))
            assertTrue("no built-in with id $id", ProfileStore.builtInProfiles().none { it.id == id })
            assertTrue("no built-in profile in store with id $id", all.none { it.id == id })
        }
        // 32 mode profiles - 9 removed = 23; other categories unchanged.
        assertEquals(23, ProfileStore.builtInProfiles().size)
        assertEquals(10, ProfileStore.audioProfiles().size)
        assertEquals(4, ProfileStore.demoProfiles().size)
        assertEquals(5, ProfileStore.headphoneProfiles().size)
        assertEquals(42, all.size)
        assertEquals(all.size, all.map { it.id }.distinct().size)
    }

    @Test fun modeCatalogueIsPreservedIncludingInstrumental() {
        assertEquals(32, Modes.all.size)
        assertEquals(ModeId.entries.size, Modes.all.size)
        // The Instrumental MODE stays available (only its technical profile was removed).
        assertNotNull(Modes.spec(ModeId.INSTRUMENTAL))
        assertTrue(Modes.spec(ModeId.INSTRUMENTAL).layers.isNotEmpty())
        assertTrue(Modes.all.any { it.id == ModeId.INSTRUMENTAL && it.name.contains("Instrumental", ignoreCase = true) })
        // Modes behind the removed technical presets are still part of the catalogue.
        for (id in listOf(ModeId.BINAURAL, ModeId.AMBISONICS, ModeId.BASS, ModeId.CROSSFEED, ModeId.EQUALIZER, ModeId.TREBLE, ModeId.COMPRESSOR, ModeId.LOUDNESS)) {
            assertNotNull("mode $id must remain in the catalogue", Modes.all.firstOrNull { it.id == id })
            assertTrue(Modes.spec(id).layers.isNotEmpty())
        }
        // The 24 modes of MODES_V080 = 22 numbered catalogue modes + the 2 SMART intelligence modes
        // (SMART Balanced / SMART Immersive, not in Modes.all): the 22 numbered modes stay present.
        assertEquals(22, Modes.all.count { it.guideNumber != null })
    }

    @Test fun spatialPresetsArePreservedUntouched() {
        val store = ProfileStore(null, nowMs = { 1_000L }, random = Random(1))
        val spatialModes = listOf(
            ModeId.SPATIAL_3D, ModeId.MOTION_4D, ModeId.ORBIT_8D, ModeId.MULTILAYER_16D,
            ModeId.IMMERSIVE_360, ModeId.REVERB, ModeId.CONCERT,
        )
        for (id in spatialModes) {
            val profileId = "mode_${id.name.lowercase()}"
            val p = store.byId(profileId)
            assertNotNull("spatial preset $profileId must stay available", p)
            assertEquals(Modes.spec(id).name, p!!.name)
            assertEquals(id, p.modeId)
            assertEquals("spatial preset $profileId layers must be unchanged", Modes.spec(id).layers, p.layers)
            assertTrue(p.builtIn)
            assertTrue(p.layers.isNotEmpty())
        }
        // The other untouched built-ins (non-spatial, non-removed) are still exact copies of their mode.
        for (spec in Modes.all) {
            val pid = "mode_${spec.id.name.lowercase()}"
            if (pid in ProfileStore.REMOVED_TECHNICAL_PRESET_IDS) continue
            val p = store.byId(pid)
            assertNotNull(pid, p)
            assertEquals(spec.layers, p!!.layers)
            assertEquals(spec.name, p.name)
        }
    }

    @Test fun userProfilesSurvivePresetRemoval() {
        // User profiles whose names mention removed presets (including a BINAURAL layer).
        val p1 = Profile(
            id = "p_user1", name = "Mon Instrumental", modeId = ModeId.CUSTOM,
            layers = listOf(LayerConfig(id = "l1", type = EffectType.REVERB, enabled = true, mix = 0.2f, params = mapOf("room" to 0.5f, "damping" to 0.5f, "width" to 1f, "preDelay" to 20f))),
        )
        val p2 = Profile(
            id = "p_user2", name = "Mon Binaural", modeId = ModeId.BINAURAL,
            layers = listOf(LayerConfig(id = "l1", type = EffectType.BINAURAL, enabled = true, mix = 0.5f, params = mapOf("distance" to 0.3f))),
        )
        var saved = ProfileCodec.encodeMany(listOf(p1, p2))
        val store = ProfileStore(object : ProfilePersistence {
            override fun load(): String = saved
            override fun save(json: String) { saved = json }
        }, nowMs = { 2_000L }, random = Random(2))
        val u1 = store.byId("p_user1")
        val u2 = store.byId("p_user2")
        assertNotNull("user profile must survive", u1)
        assertNotNull("user profile must survive", u2)
        assertEquals("Mon Instrumental", u1!!.name)
        assertEquals("Mon Binaural", u2!!.name)
        assertFalse(u1.builtIn)
        assertFalse(u2.builtIn)
        assertEquals(42 + 2, store.all().size)
        // User profiles are persisted, removed built-ins are not re-added even after a reload.
        val reloaded = ProfileStore(object : ProfilePersistence {
            override fun load(): String = saved
            override fun save(json: String) { saved = json }
        }, nowMs = { 3_000L }, random = Random(3))
        assertEquals(42 + 2, reloaded.all().size)
        assertNull(reloaded.byId("mode_instrumental"))
        assertNotNull(reloaded.byId("p_user1"))
        // Favourites still work on surviving built-ins.
        val fav = store.setFavorite("mode_spatial_3d", true)
        assertNotNull(fav)
        assertTrue(store.byId("mode_spatial_3d")!!.favorite)
    }
}
