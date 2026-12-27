package com.sonicsphere.core.profiles

import com.sonicsphere.core.engine.EffectType
import com.sonicsphere.core.engine.LayerConfig
import com.sonicsphere.core.mix.MixConfig
import com.sonicsphere.core.mix.MixScene
import com.sonicsphere.core.mix.MixTempo
import com.sonicsphere.core.mix.TransitionCurve
import com.sonicsphere.core.modes.ModeId
import com.sonicsphere.core.modes.Modes
import com.sonicsphere.core.smart.SmartConfig
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

/**
 * JVM unit tests for profile serialisation (versioned JSON codec, validation,
 * clamping, migrations) and the local profile store. org.json is provided by
 * the test classpath artifact; no Android dependency.
 */
class ProfilesTest {

    // ------------------------------------------------------------------ helpers

    private fun success(json: String): ImportResult.Success {
        val r = ProfileCodec.decode(json)
        assertTrue("expected Success but was $r", r is ImportResult.Success)
        return r as ImportResult.Success
    }

    private fun failure(json: String): ImportResult.Failure {
        val r = ProfileCodec.decode(json)
        assertTrue("expected Failure but was $r", r is ImportResult.Failure)
        return r as ImportResult.Failure
    }

    private fun richProfile(): Profile = Profile(
        id = "p_test01",
        name = "Mon profil",
        description = "Profil de test complet",
        modeId = ModeId.CUSTOM,
        layers = listOf(
            LayerConfig(
                id = "s8", type = EffectType.ORBIT_8D, enabled = true, mix = 0.8f, gainDb = -1.5f,
                params = mapOf("speed" to 0.2f, "radius" to 0.9f, "hrtf" to 0.7f), order = 0,
            ),
            LayerConfig(
                id = "rev", type = EffectType.REVERB, enabled = false, mix = 0.25f, gainDb = 2f,
                params = mapOf("room" to 0.6f, "preDelay" to 22f), order = 1,
            ),
        ),
        masterIntensity = 0.85f,
        masterGainDb = -2f,
        favorite = true,
        tags = listOf("soir", "test"),
        mix = MixConfig(
            scenes = listOf(
                MixScene("Scene A", listOf(LayerConfig("a", EffectType.SPATIAL_3D, mix = 0.5f, params = mapOf("width" to 0.4f)))),
                MixScene("Scene B", listOf(LayerConfig("b", EffectType.REVERB, mix = 0.2f, params = mapOf("room" to 0.5f)))),
            ),
            allowedTypes = setOf(EffectType.SPATIAL_3D, EffectType.REVERB),
            forbiddenTypes = setOf(EffectType.CROSSFEED),
            minDwellMs = 8_000L,
            transitionMs = 2_000L,
            curve = TransitionCurve.S_CURVE,
            intensityMin = 0.4f,
            intensityMax = 0.9f,
            unpredictability = 0.3f,
            tempo = MixTempo.DYNAMIC,
            allowedTransitions = setOf("Scene A>Scene B", "Scene B>Scene A"),
            loop = false,
        ),
        smart = SmartConfig(
            sensitivity = 0.7f,
            enabledProfiles = setOf(ModeId.VOCAL, ModeId.NIGHT),
            minConfidence = 0.5f,
            holdMs = 900L,
            minDwellMs = 3_000L,
            locked = false,
            lockedProfile = null,
            adaptiveIntensity = false,
            historyLimit = 12,
        ),
        createdAt = 1_234L,
        updatedAt = 5_678L,
        builtIn = false,
    )

    private fun simpleProfile(id: String, name: String): Profile = Profile(
        id = id,
        name = name,
        description = "desc de $name",
        modeId = ModeId.CUSTOM,
        layers = listOf(
            LayerConfig("orb", EffectType.ORBIT_4D, enabled = true, mix = 0.7f, params = mapOf("speed" to 0.12f)),
            LayerConfig("rev", EffectType.REVERB, enabled = true, mix = 0.2f, params = mapOf("room" to 0.6f, "preDelay" to 20f)),
        ),
        masterIntensity = 0.9f,
        masterGainDb = -1f,
        tags = listOf("test"),
    )

    private class MemoryPersistence : ProfilePersistence {
        var json: String? = null
        var saves: Int = 0
        override fun load(): String? = json
        override fun save(json: String) {
            this.json = json
            saves++
        }
    }

    // ------------------------------------------------------------------ codec: roundtrip

    @Test
    fun roundTripPreservesFullProfile() {
        val profile = richProfile()
        val encoded = ProfileCodec.encode(profile)
        assertTrue(encoded.contains("\"format\":\"sonicsphere.profile\""))
        assertTrue(encoded.contains("\"formatVersion\":1"))

        val res = success(encoded)
        assertTrue("no warnings expected on a clean round trip: ${res.warnings}", res.warnings.isEmpty())
        val p = res.profile
        assertEquals(profile.id, p.id)
        assertEquals(profile.name, p.name)
        assertEquals(profile.description, p.description)
        assertEquals(profile.modeId, p.modeId)
        assertEquals(profile.masterIntensity, p.masterIntensity, 0f)
        assertEquals(profile.masterGainDb, p.masterGainDb, 0f)
        assertEquals(profile.favorite, p.favorite)
        assertEquals(profile.tags, p.tags)
        assertEquals(profile.createdAt, p.createdAt)
        assertEquals(profile.updatedAt, p.updatedAt)
        assertFalse(p.builtIn)
        assertEquals(profile.layers, p.layers)
        assertEquals(profile.mix, p.mix)
        assertEquals(profile.smart, p.smart)
    }

    @Test
    fun roundTripWithDefaultMixAndWithoutSmart() {
        val profile = simpleProfile("p_mixdef", "Avec MIX par défaut").copy(mix = MixConfig(), smart = null)
        val p = success(ProfileCodec.encode(profile)).profile
        assertNotNull(p.mix)
        val mix = p.mix!!
        assertEquals(MixConfig.defaultScenes().map { it.name }, mix.scenes.map { it.name })
        assertEquals(EffectType.entries.toSet(), mix.allowedTypes)
        assertTrue(mix.forbiddenTypes.isEmpty())
        assertEquals(MixTempo.BALANCED, mix.tempo)
        assertEquals(TransitionCurve.EQUAL_POWER, mix.curve)
        assertTrue(mix.loop)
        assertNull(p.smart)
        assertEquals(profile.layers, p.layers)
    }

    // ------------------------------------------------------------------ codec: rejections

    @Test
    fun decodeRejectsInvalidPayloads() {
        val bad = listOf(
            "not json at all" to "JSON invalide",
            "[]" to "JSON invalide",
            "{broken" to "JSON invalide",
            """{"format":"other","formatVersion":1,"profile":{}}""" to "Format inconnu",
            """{"format":"sonicsphere.profile","formatVersion":99,"profile":{"name":"x","modeId":"SPATIAL_3D"}}""" to "non prise en charge",
            """{"format":"sonicsphere.profile","profile":{"name":"x","modeId":"SPATIAL_3D"}}""" to "Version de format absente",
            """{"format":"sonicsphere.profile","formatVersion":1}""" to "profile",
            """{"format":"sonicsphere.profile","formatVersion":1,"profile":{"name":"x","modeId":"NOT_A_MODE"}}""" to "Mode inconnu",
            """{"format":"sonicsphere.profile","formatVersion":1,"profile":{"name":"   ","modeId":"SPATIAL_3D"}}""" to "nom valide",
            """{"format":"sonicsphere.profile","formatVersion":1,"profile":{"modeId":"SPATIAL_3D"}}""" to "nom valide",
            "x".repeat(ProfileCodec.MAX_PAYLOAD_CHARS + 1) to "trop volumineux",
        )
        for ((json, expected) in bad) {
            val f = failure(json)
            assertTrue(
                "reason for '${json.take(70)}' was '${f.reason}', expected to contain '$expected'",
                f.reason.contains(expected, ignoreCase = true),
            )
        }
        // An empty JSON object is treated as a legacy v0 profile, which lacks a valid mode.
        val empty = failure("{}")
        assertTrue(empty.reason.contains("Mode inconnu"))
    }

    // ------------------------------------------------------------------ codec: clamping & sanitising

    @Test
    fun decodeClampsOutOfRangeValuesAndSkipsUnknownContent() {
        val json = """
            {
              "format": "sonicsphere.profile",
              "formatVersion": 1,
              "profile": {
                "id": "p_clamp-1!",
                "name": "  Profil limite  ",
                "modeId": "CUSTOM",
                "masterIntensity": 9.0,
                "masterGainDb": -100.0,
                "favorite": true,
                "tags": ["ok", ""],
                "layers": [
                  {"id": "l1", "type": "ORBIT_8D", "enabled": true, "mix": 3.0, "gainDb": -99.0, "order": 0,
                   "params": {"speed": 5.0, "radius": -3.0, "bogus": 1.0, "hrtf": 0.5}},
                  {"id": "l2", "type": "TELEPORT", "enabled": true, "mix": 1.0, "params": {}},
                  {"id": "l1", "type": "REVERB", "enabled": true, "mix": 0.2, "params": {"room": 2.0, "unknownKey": 7.0}}
                ]
              }
            }
        """.trimIndent()
        val res = success(json)
        val p = res.profile
        assertEquals("p_clamp-1", p.id)
        assertEquals("Profil limite", p.name)
        assertEquals(1.5f, p.masterIntensity, 0f)
        assertEquals(-24f, p.masterGainDb, 0f)
        assertTrue(p.favorite)
        assertEquals(listOf("ok"), p.tags)
        assertEquals(2, p.layers.size)

        val l1 = p.layers[0]
        assertEquals("l1", l1.id)
        assertEquals(EffectType.ORBIT_8D, l1.type)
        assertEquals(1f, l1.mix, 0f)
        assertEquals(-24f, l1.gainDb, 0f)
        assertEquals(mapOf("speed" to 1f, "radius" to 0f, "hrtf" to 0.5f), l1.params)

        // Duplicate id is regenerated, unknown params are dropped, known param is clamped.
        val l3 = p.layers[1]
        assertEquals("reverb_1", l3.id)
        assertEquals(EffectType.REVERB, l3.type)
        assertEquals(mapOf("room" to 1f), l3.params)

        assertTrue("unknown effect type must be reported: ${res.warnings}", res.warnings.any { it.contains("TELEPORT") })
        assertFalse("only the unknown type is reported", res.warnings.any { it.contains("bogus") })
    }

    @Test
    fun decodeTruncatesExcessiveLayerCountWithWarning() {
        val layers = JSONArray()
        for (i in 0 until 30) {
            layers.put(
                JSONObject()
                    .put("id", "l$i")
                    .put("type", "CUSTOM_EQ")
                    .put("mix", 0.4)
                    .put("params", JSONObject().put("band0", 1.0).put("band1", -1.0))
            )
        }
        val prof = JSONObject()
            .put("id", "p_many").put("name", "Beaucoup").put("modeId", "CUSTOM").put("layers", layers)
        val root = JSONObject().put("format", ProfileCodec.FORMAT).put("formatVersion", 1).put("profile", prof)

        val res = success(root.toString())
        assertEquals(ProfileCodec.MAX_LAYERS, res.profile.layers.size)
        assertEquals("l0", res.profile.layers.first().id)
        assertEquals("l23", res.profile.layers.last().id)
        assertTrue(res.warnings.any { it.contains("24") })
    }

    // ------------------------------------------------------------------ codec: migrations

    @Test
    fun v0LegacyProfileIsMigratedWithWarning() {
        val legacy = """
            {"name":"Ancien profil","modeId":"SPATIAL_3D","masterIntensity":1.0,
             "layers":[{"type":"SPATIAL_3D","mix":0.9,"params":{"focus":0.2}}]}
        """.trimIndent()
        val res = success(legacy)
        assertTrue("migration warning expected: ${res.warnings}", res.warnings.any { it.contains("v0") || it.contains("migré") })
        val p = res.profile
        assertEquals("Ancien profil", p.name)
        assertEquals(ModeId.SPATIAL_3D, p.modeId)
        assertEquals(1, p.layers.size)
        assertEquals(EffectType.SPATIAL_3D, p.layers[0].type)
        assertEquals("spatial_3d_1", p.layers[0].id)
        assertEquals(0.9f, p.layers[0].mix, 1e-6f)
        assertEquals(0.2f, p.layers[0].param("focus", 0f), 1e-6f)
        assertFalse(p.builtIn)

        // Legacy envelope without "format" but with a "profile" object.
        val wrapped = """{"profile":{"name":"Enveloppe v0","modeId":"BINAURAL","layers":[]}}"""
        val res2 = success(wrapped)
        assertEquals("Enveloppe v0", res2.profile.name)
        assertEquals(ModeId.BINAURAL, res2.profile.modeId)
        assertTrue(res2.warnings.isNotEmpty())

        // Format version 0 is accepted and decoded as v1 data.
        val v0 = """{"format":"sonicsphere.profile","formatVersion":0,"profile":{"name":"Version zéro","modeId":"CONCERT","layers":[]}}"""
        val res3 = success(v0)
        assertEquals("Version zéro", res3.profile.name)
        assertEquals(ModeId.CONCERT, res3.profile.modeId)
    }

    // ------------------------------------------------------------------ store bundle (encodeMany / decodeStore)

    @Test
    fun storeBundleRoundTripsAndSkipsInvalidEntries() {
        val p1 = simpleProfile("p_one", "Un")
        val p2 = simpleProfile("p_two", "Deux")
        val bundle = ProfileCodec.encodeMany(listOf(p1, p2))
        val decoded = ProfileCodec.decodeStore(bundle)
        assertEquals(2, decoded.size)
        assertEquals(listOf("Un", "Deux"), decoded.map { it.name })
        assertEquals(listOf(p1.layers, p2.layers), decoded.map { it.layers })
        assertTrue(decoded.none { it.builtIn })

        // Invalid payloads yield an empty list, never an exception.
        assertTrue(ProfileCodec.decodeStore("{}").isEmpty())
        assertTrue(ProfileCodec.decodeStore("garbage").isEmpty())
        assertTrue(ProfileCodec.decodeStore("[]").isEmpty())

        // A future store version is refused.
        assertTrue(ProfileCodec.decodeStore("""{"format":"sonicsphere.profile-store","formatVersion":99,"profiles":[]}""").isEmpty())

        // Invalid entries inside a valid bundle are skipped silently.
        val root = JSONObject().put("format", ProfileCodec.STORE_FORMAT).put("formatVersion", 1)
        val arr = JSONArray()
        arr.put(JSONObject().put("id", "p_ok").put("name", "Valide").put("modeId", "SPATIAL_3D"))
        arr.put(JSONObject().put("id", "p_bad").put("name", "Invalide").put("modeId", "NOPE"))
        arr.put(JSONObject().put("id", "p_ok2").put("name", "Valide 2").put("modeId", "CUSTOM"))
        root.put("profiles", arr)
        val mixed = ProfileCodec.decodeStore(root.toString())
        assertEquals(listOf("Valide", "Valide 2"), mixed.map { it.name })
    }

    // ------------------------------------------------------------------ ProfileStore

    @Test
    fun freshStoreContainsBuiltInsDemosAndModeProfiles() {
        val store = ProfileStore(null, nowMs = { 1_000L }, random = Random(1))
        val all = store.all()
        assertEquals(ProfileStore.builtInProfiles().size + ProfileStore.audioProfiles().size + ProfileStore.demoProfiles().size + ProfileStore.headphoneProfiles().size, all.size)
        // v0.9: 23 built-in mode profiles left (9 technical presets removed) + 10 audio + 4 démos + 5 casques
        assertEquals(23 + 10 + 4 + 5, all.size)
        assertEquals(42, all.size)

        // v0.3: ten audio profiles (Music, Cinema, Gaming, Podcast, Classical, Electronic, Rock, Acoustic, Night, Neutral).
        val audio = all.filter { it.id.startsWith("ap_") }
        assertEquals(10, audio.size)
        assertEquals(listOf("Music", "Cinema", "Gaming", "Podcast", "Classical", "Electronic", "Rock", "Acoustic", "Night", "Neutral"), audio.map { it.name })
        assertTrue(audio.all { it.builtIn && it.modeId == ModeId.CUSTOM && it.layers.isNotEmpty() })
        assertTrue(audio.map { it.id }.distinct().size == 10)
        assertTrue(all.all { it.builtIn })
        assertEquals(all.size, all.map { it.id }.distinct().size)

        for (spec in Modes.all) {
            val pid = "mode_${spec.id.name.lowercase()}"
            if (pid in ProfileStore.REMOVED_TECHNICAL_PRESET_IDS) {
                // v0.9: nine technical presets are removed from the built-in profiles (modes stay).
                assertNull("removed technical preset $pid must be absent", store.byId(pid))
                continue
            }
            val p = store.byId(pid)
            assertNotNull("missing built-in profile for ${spec.id}", p)
            assertEquals(spec.name, p!!.name)
            assertEquals(spec.id, p.modeId)
            assertEquals(spec.layers, p.layers)
            assertTrue(p.builtIn)
        }
        val demos = all.filter { it.id.startsWith("demo_") }
        assertEquals(4, demos.size)
        assertTrue(demos.all { it.modeId == ModeId.CUSTOM && it.layers.isNotEmpty() && it.name.contains("démo") })
        // The Concert demo ships with MIX and SMART rules.
        val concert = store.byId("demo_concert_plus")!!
        assertNotNull(concert.mix)
        assertNotNull(concert.smart)
        // The immersive built-in keeps its non-certification disclaimer in the mode catalogue.
        assertTrue(Modes.spec(ModeId.IMMERSIVE_360).disclaimer!!.contains("non certifié Dolby"))
    }

    @Test
    fun userProfileLifecycle() {
        val store = ProfileStore(null, nowMs = { 1_000L }, random = Random(3))
        val initialCount = store.all().size

        // Create through saveAsProfile (name trimmed, layers sanitised).
        val dirtyLayers = listOf(
            LayerConfig("orb", EffectType.ORBIT_4D, mix = 0.7f, params = mapOf("speed" to 0.12f, "unknown" to 1f)),
            LayerConfig("bad", EffectType.REVERB, mix = 0.2f, params = mapOf("room" to 99f)),
        )
        val created = store.saveAsProfile(null, "  Mon mix  ", " desc ", ModeId.CUSTOM, dirtyLayers, 0.9f, -1f)
        assertEquals("Mon mix", created.name)
        assertEquals("desc", created.description)
        assertTrue("ids start with p_: ${created.id}", created.id.startsWith("p_"))
        assertFalse(created.builtIn)
        assertFalse(created.favorite)
        assertEquals(0.9f, created.masterIntensity, 0f)
        assertEquals(-1f, created.masterGainDb, 0f)
        assertEquals(1_000L, created.createdAt)
        assertEquals(1_000L, created.updatedAt)
        assertEquals(mapOf("speed" to 0.12f), created.layers[0].params)
        assertEquals(mapOf("room" to 1f), created.layers[1].params)
        assertEquals(initialCount + 1, store.all().size)

        // upsert on same id replaces in place.
        val updated = store.upsert(created.copy(name = "Mon mix v2", masterGainDb = 2f, favorite = true))
        assertEquals(created.id, updated.id)
        assertEquals("Mon mix v2", store.byId(created.id)!!.name)
        assertEquals(2f, store.byId(created.id)!!.masterGainDb, 0f)
        assertTrue(store.byId(created.id)!!.favorite)
        assertEquals(initialCount + 1, store.all().size)
        assertEquals(listOf(created.id), store.favorites().map { it.id })

        // saveAsProfile with existingId overwrites the same profile.
        val overwritten = store.saveAsProfile(created.id, "Mon mix v3", "d3", ModeId.CUSTOM, dirtyLayers.first().let { listOf(it) }, 0.5f, 0f)
        assertEquals(created.id, overwritten.id)
        assertEquals("Mon mix v3", store.byId(created.id)!!.name)
        assertEquals(1, store.byId(created.id)!!.layers.size)
        assertEquals(0.5f, store.byId(created.id)!!.masterIntensity, 0f)
        assertEquals(initialCount + 1, store.all().size)

        // duplicate creates an independent user copy.
        val dup = store.duplicate(created.id, "Copie")!!
        assertNotEquals(created.id, dup.id)
        assertEquals("Copie", dup.name)
        assertFalse(dup.builtIn)
        assertFalse(dup.favorite)
        assertEquals(store.byId(created.id)!!.layers, dup.layers)
        assertEquals(initialCount + 2, store.all().size)

        // duplicating a built-in produces a user copy and leaves the built-in untouched.
        val dupBuilt = store.duplicate("mode_spatial_3d")!!
        assertNotEquals("mode_spatial_3d", dupBuilt.id)
        assertEquals("3D Spatial (copie)", dupBuilt.name)
        assertFalse(dupBuilt.builtIn)
        assertTrue(store.byId("mode_spatial_3d")!!.builtIn)
        assertEquals(initialCount + 3, store.all().size)

        // rename.
        assertEquals("Nouveau nom", store.rename(created.id, "  Nouveau nom ")!!.name)
        assertEquals("Nouveau nom", store.byId(created.id)!!.name)
        assertNull(store.rename(created.id, "   "))
        assertNull(store.rename("p_unknown", "x"))
        assertEquals("Nouveau nom", store.byId(created.id)!!.name)

        // favourites. Note: saveAsProfile keeps the favourite flag of the overwritten profile.
        assertNull(store.setFavorite("p_unknown", true))
        val fav = store.setFavorite(dup.id, true)!!
        assertTrue(fav.favorite)
        assertTrue(store.favorites().any { it.id == dup.id })
        assertTrue(store.byId(created.id)!!.favorite)
        store.setFavorite(created.id, false)
        store.setFavorite(dup.id, false)
        assertTrue(store.favorites().isEmpty())

        // delete: built-ins are protected, user profiles are removed.
        assertFalse(store.delete("mode_spatial_3d"))
        assertNotNull(store.byId("mode_spatial_3d"))
        assertTrue(store.delete(dup.id))
        assertNull(store.byId(dup.id))
        assertFalse(store.delete(dup.id))
        assertFalse(store.delete("p_unknown"))
        assertEquals(initialCount + 2, store.all().size)

        // Every generated id is unique and well-formed.
        val ids = store.all().map { it.id }
        assertEquals(ids.size, ids.distinct().size)
        assertTrue(store.all().filter { !it.builtIn }.all { it.id.matches(Regex("p_[a-z0-9]{10}")) })
    }

    @Test
    fun upsertOnBuiltInKeepsBuiltInFlagAndId() {
        val store = ProfileStore(null, nowMs = { 1_000L }, random = Random(4))
        val original = store.byId("mode_spatial_3d")!!
        val modified = store.upsert(original.copy(description = "modifié", builtIn = false))
        assertTrue(modified.builtIn)
        assertEquals("mode_spatial_3d", modified.id)
        assertEquals("modifié", store.byId("mode_spatial_3d")!!.description)
        // A profile claiming an unknown id is not stored under that id by a built-in update.
        assertNull(store.byId("p_hack"))
    }

    @Test
    fun exportImportRestoresProfileAndHandlesCollisions() {
        val store = ProfileStore(null, nowMs = { 2_000L }, random = Random(6))
        val created = store.saveAsProfile(null, "Mon mix", "desc", ModeId.CUSTOM, simpleProfile("x", "x").layers, 0.9f, -1f)

        val exported = store.exportProfile(created.id)!!
        assertTrue(exported.contains("sonicsphere.profile"))
        assertNull(store.exportProfile("p_unknown"))

        // Export -> delete -> import restores the exact profile (same id, name and layers).
        val countWithProfile = store.all().size
        assertTrue(store.delete(created.id))
        val restoredRes = store.importProfile(exported)
        assertTrue(restoredRes is ImportResult.Success)
        val restored = (restoredRes as ImportResult.Success).profile
        assertEquals(created.id, restored.id)
        assertEquals("Mon mix", restored.name)
        assertEquals(created.layers, restored.layers)
        assertEquals(created.masterIntensity, restored.masterIntensity, 0f)
        assertFalse(restored.builtIn)
        assertNotNull(store.byId(created.id))
        assertEquals(countWithProfile, store.all().size)

        // Importing the same payload again while it exists: new id, suffixed display name.
        val again = store.importProfile(exported) as ImportResult.Success
        assertNotEquals(created.id, again.profile.id)
        assertEquals("Mon mix (2)", again.profile.name)
        assertEquals(created.layers, again.profile.layers)
        val third = store.importProfile(exported) as ImportResult.Success
        assertEquals("Mon mix (3)", third.profile.name)
        assertNotEquals(again.profile.id, third.profile.id)
        assertEquals(countWithProfile + 2, store.all().size)

        // Invalid payloads come back as Failure and leave the store untouched.
        val before = store.all().size
        val bad = store.importProfile("{ not json")
        assertTrue(bad is ImportResult.Failure)
        assertEquals(before, store.all().size)

        // A profile importing with a built-in's display name is allowed (built-ins are exempt from renaming).
        val sameNameAsBuiltIn = ProfileCodec.encode(simpleProfile("p_sp", "3D Spatial"))
        val builtInNameImport = store.importProfile(sameNameAsBuiltIn) as ImportResult.Success
        assertEquals("3D Spatial", builtInNameImport.profile.name)
        assertFalse(builtInNameImport.profile.builtIn)
    }

    @Test
    fun importManyAndExportAllRoundTrip() {
        val store = ProfileStore(null, nowMs = { 2_000L }, random = Random(8))
        store.saveAsProfile(null, "Un", "d1", ModeId.CUSTOM, simpleProfile("a", "a").layers, 0.8f, 0f)
        store.saveAsProfile(null, "Deux", "d2", ModeId.CUSTOM, listOf(LayerConfig("s", EffectType.SPATIAL_3D, mix = 0.5f, params = mapOf("width" to 0.5f))))
        val bundle = store.exportAll()
        val userCount = store.all().count { !it.builtIn }
        assertEquals(2, userCount)

        val fresh = ProfileStore(null, nowMs = { 3_000L }, random = Random(9))
        assertEquals(2, fresh.importMany(bundle))
        val un = fresh.all().first { it.name == "Un" }
        val deux = fresh.all().first { it.name == "Deux" }
        assertFalse(un.builtIn)
        assertFalse(deux.builtIn)
        assertEquals(store.all().first { it.name == "Un" }.layers, un.layers)
        assertEquals(store.all().first { it.name == "Deux" }.layers, deux.layers)
        assertEquals(ProfileStore.builtInProfiles().size + ProfileStore.audioProfiles().size + ProfileStore.demoProfiles().size + ProfileStore.headphoneProfiles().size + 2, fresh.all().size)

        // Importing again keeps every profile but renames duplicates.
        assertEquals(2, fresh.importMany(bundle))
        val userNames = fresh.all().filter { !it.builtIn }.map { it.name }
        assertEquals(4, userNames.size)
        assertEquals(4, userNames.distinct().size)
        assertTrue(userNames.any { it == "Un (2)" })
        assertEquals(0, fresh.importMany("garbage"))
        assertEquals(0, fresh.importMany(ProfileCodec.encodeMany(emptyList())))
    }

    @Test
    fun persistenceRoundTripReloadsUserProfilesAndBuiltIns() {
        val mem = MemoryPersistence()
        val store1 = ProfileStore(mem, nowMs = { 5_000L }, random = Random(10))
        val created = store1.saveAsProfile(null, "Persistant", "d", ModeId.CUSTOM, simpleProfile("x", "x").layers, 0.8f, 0.5f)
        assertNotNull(mem.json)
        assertTrue(mem.saves >= 1)
        val savedJson = mem.json!!
        assertFalse("built-ins must not be persisted", savedJson.contains("mode_spatial_3d"))

        val store2 = ProfileStore(mem, nowMs = { 6_000L }, random = Random(11))
        val loaded = store2.byId(created.id)
        assertNotNull(loaded)
        loaded!!
        assertEquals("Persistant", loaded.name)
        assertEquals(ModeId.CUSTOM, loaded.modeId)
        assertEquals(0.8f, loaded.masterIntensity, 0f)
        assertEquals(0.5f, loaded.masterGainDb, 0f)
        assertEquals(created.layers, loaded.layers)
        assertFalse(loaded.builtIn)
        assertEquals(ProfileStore.builtInProfiles().size + ProfileStore.audioProfiles().size + ProfileStore.demoProfiles().size + ProfileStore.headphoneProfiles().size + 1, store2.all().size)
        assertNotNull(store2.byId("mode_orbit_8d"))

        // Deleting the user profile updates the persisted payload.
        assertTrue(store2.delete(created.id))
        val store3 = ProfileStore(mem, nowMs = { 7_000L }, random = Random(12))
        assertNull(store3.byId(created.id))
        assertEquals(ProfileStore.builtInProfiles().size + ProfileStore.audioProfiles().size + ProfileStore.demoProfiles().size + ProfileStore.headphoneProfiles().size, store3.all().size)

        // Corrupted storage is ignored gracefully (built-ins still load).
        val broken = MemoryPersistence().also { it.json = "not-a-store" }
        val store4 = ProfileStore(broken, nowMs = { 8_000L }, random = Random(13))
        assertEquals(ProfileStore.builtInProfiles().size + ProfileStore.audioProfiles().size + ProfileStore.demoProfiles().size + ProfileStore.headphoneProfiles().size, store4.all().size)
    }

    @Test
    fun headphoneProfilesAreBuiltInCategoryTunings() {
        val store = ProfileStore(null, nowMs = { 1_000L }, random = Random(21))
        val hp = store.all().filter { it.id.startsWith("hp_") }
        assertEquals(5, hp.size)
        assertEquals(ProfileStore.headphoneProfiles().map { it.id }, hp.map { it.id })
        assertEquals(hp.size, hp.map { it.id }.toSet().size)
        val specs = com.sonicsphere.core.engine.EffectSpecs
        for (p in hp) {
            assertTrue("${p.id} must be built-in", p.builtIn)
            assertEquals(ModeId.CUSTOM, p.modeId)
            assertTrue("${p.id} layers", p.layers.isNotEmpty())
            assertTrue("${p.id} must contain a tonal layer", p.layers.any { it.type.isTonal })
            assertTrue("${p.id} description warns generic", p.description.contains("générique", ignoreCase = true))
            for (l in p.layers) {
                assertTrue("${p.id}/${l.id} mix", l.mix in 0f..1f)
                for ((k, v) in l.params) {
                    val s = specs.spec(l.type, k)
                    assertNotNull("${p.id}/${l.id}: unknown param $k", s)
                    assertTrue("${p.id}/${l.id}/$k out of spec", v in s!!.min..s.max)
                }
            }
            // Built-in category profiles cannot be deleted, but can be duplicated into a user profile.
            assertFalse(store.delete(p.id))
            val copy = store.duplicate(p.id, "Ma copie ${p.id}")
            assertNotNull(copy)
            assertFalse(copy!!.builtIn)
            assertEquals(p.layers, copy.layers)
        }
    }

    @Test
    fun storedLayersMixAndSmartRoundTrip() {
        val layers = listOf(
            LayerConfig("eq", EffectType.CUSTOM_EQ, mix = 0.8f, gainDb = -2f, params = (0 until 10).associate { "band$it" to (it - 4.5f) }),
            LayerConfig("ab", EffectType.ADAPTIVE_BASS, mix = 1f, params = mapOf("maxBoost" to 7f, "target" to 0.4f)),
        )
        assertEquals(layers, ProfileCodec.decodeLayers(ProfileCodec.encodeLayers(layers)))
        assertNull(ProfileCodec.decodeLayers("not json"))
        assertNull(ProfileCodec.decodeLayers("{\"format\":\"other\",\"formatVersion\":1}"))
        assertNull(ProfileCodec.decodeLayers(ProfileCodec.encodeLayers(layers).replace("\"formatVersion\":1", "\"formatVersion\":99")))

        val mix = MixConfig().copy(minDwellMs = 9000L, transitionMs = 3200L, tempo = MixTempo.DYNAMIC, loop = false)
        assertEquals(mix, ProfileCodec.decodeMixStored(ProfileCodec.encodeMix(mix)))
        assertNull(ProfileCodec.decodeMixStored("{}"))

        val smart = SmartConfig(sensitivity = 0.8f, enabledProfiles = setOf(ModeId.CINEMA, ModeId.GAMING), holdMs = 2000L, locked = false)
        assertEquals(smart, ProfileCodec.decodeSmartStored(ProfileCodec.encodeSmart(smart)))
        assertNull(ProfileCodec.decodeSmartStored("garbage"))
    }
}
