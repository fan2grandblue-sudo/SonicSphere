package com.sonicsphere.core.profiles

import com.sonicsphere.core.engine.EffectType
import com.sonicsphere.core.engine.LayerConfig
import com.sonicsphere.core.mix.MixConfig
import com.sonicsphere.core.modes.ModeId
import com.sonicsphere.core.modes.Modes
import com.sonicsphere.core.smart.SmartConfig
import java.util.Random

/** Storage backend for the profile store. The Android layer implements it with a private file. */
interface ProfilePersistence {
    fun load(): String?
    fun save(json: String)
}

/**
 * Local profile repository: built-in mode profiles, demo presets and user
 * profiles with favourites. All data stays on the device; export is explicit.
 */
class ProfileStore(
    private val persistence: ProfilePersistence? = null,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
    private val random: Random = Random(),
) {
    private val items = ArrayList<Profile>()

    init {
        load()
    }

    @Synchronized
    fun all(): List<Profile> = items.toList()

    @Synchronized
    fun byId(id: String): Profile? = items.firstOrNull { it.id == id }

    @Synchronized
    fun favorites(): List<Profile> = items.filter { it.favorite }

    @Synchronized
    fun setFavorite(id: String, favorite: Boolean): Profile? {
        val idx = items.indexOfFirst { it.id == id }
        if (idx < 0) return null
        val updated = items[idx].copy(favorite = favorite, updatedAt = nowMs())
        items[idx] = updated
        persist()
        return updated
    }

    @Synchronized
    fun upsert(profile: Profile): Profile {
        val now = nowMs()
        var p = profile.copy(updatedAt = now, createdAt = if (profile.createdAt > 0) profile.createdAt else now)
        val idx = items.indexOfFirst { it.id == p.id }
        if (idx >= 0) {
            if (items[idx].builtIn) p = p.copy(builtIn = true, id = items[idx].id)
            items[idx] = p
        } else {
            if (p.id.isEmpty() || items.any { it.id == p.id }) p = p.copy(id = newId())
            items.add(p)
        }
        persist()
        return p
    }

    /**
     * Saves the layers of a static mode (or custom layers) as a user profile
     * named [name]. Creates a new profile or replaces [existingId].
     */
    @Synchronized
    fun saveAsProfile(
        existingId: String?,
        name: String,
        description: String,
        modeId: ModeId,
        layers: List<LayerConfig>,
        masterIntensity: Float = 1f,
        masterGainDb: Float = 0f,
        mix: MixConfig? = null,
        smart: SmartConfig? = null,
        tags: List<String> = emptyList(),
    ): Profile {
        val cleanName = name.trim().take(ProfileCodec.MAX_NAME).ifEmpty { "Profil" }
        val existing = existingId?.let { byId(it) }
        val base = existing ?: Profile(id = newId(), name = cleanName, createdAt = nowMs())
        val saved = base.copy(
            name = cleanName,
            description = description.trim().take(280),
            modeId = modeId,
            layers = layers.map { it.copy(params = com.sonicsphere.core.engine.EffectSpecs.sanitize(it.type, it.params)) },
            masterIntensity = masterIntensity.coerceIn(0f, 1.5f),
            masterGainDb = masterGainDb.coerceIn(-24f, 12f),
            mix = mix,
            smart = smart,
            tags = tags.take(10),
        )
        return upsert(saved)
    }

    @Synchronized
    fun duplicate(id: String, newName: String? = null): Profile? {
        val src = byId(id) ?: return null
        val baseName = newName?.trim()?.take(ProfileCodec.MAX_NAME)?.ifEmpty { null } ?: "${src.name} (copie)"
        val now = nowMs()
        val copy = src.copy(
            id = newId(), name = baseName, builtIn = false, favorite = false,
            createdAt = now, updatedAt = now,
        )
        items.add(copy)
        persist()
        return copy
    }

    @Synchronized
    fun rename(id: String, newName: String): Profile? {
        val idx = items.indexOfFirst { it.id == id }
        if (idx < 0) return null
        val clean = newName.trim().take(ProfileCodec.MAX_NAME)
        if (clean.isEmpty()) return null
        val updated = items[idx].copy(name = clean, updatedAt = nowMs())
        items[idx] = updated
        persist()
        return updated
    }

    @Synchronized
    fun delete(id: String): Boolean {
        val idx = items.indexOfFirst { it.id == id }
        if (idx < 0) return false
        if (items[idx].builtIn) return false
        items.removeAt(idx)
        persist()
        return true
    }

    /** Imports one exported profile. Collisions get a new id; built-in flag is cleared. */
    @Synchronized
    fun importProfile(json: String): ImportResult {
        val result = ProfileCodec.decode(json)
        if (result is ImportResult.Success) {
            var p = result.profile.copy(builtIn = false)
            if (p.id.isEmpty() || items.any { it.id == p.id }) p = p.copy(id = newId())
            // Avoid identical display names: append a suffix.
            var name = p.name
            var n = 2
            while (items.any { it.name.equals(name, ignoreCase = true) && !it.builtIn }) {
                name = "${p.name.take(ProfileCodec.MAX_NAME - 5)} ($n)"
                n++
            }
            p = p.copy(name = name)
            val now = nowMs()
            p = p.copy(createdAt = if (p.createdAt > 0) p.createdAt else now, updatedAt = now)
            items.add(p)
            persist()
            return ImportResult.Success(p, result.warnings)
        }
        return result
    }

    /** Imports a store export (multiple profiles). Returns number imported. */
    @Synchronized
    fun importMany(json: String): Int {
        val profiles = ProfileCodec.decodeStore(json)
        var count = 0
        for (p in profiles) {
            if (p.builtIn) continue
            var np = p
            if (np.id.isEmpty() || items.any { it.id == np.id }) np = np.copy(id = newId())
            if (items.none { it.name.equals(np.name, ignoreCase = true) && !it.builtIn }) {
                items.add(np)
                count++
            } else {
                val renamed = np.copy(name = "${np.name.take(ProfileCodec.MAX_NAME - 5)} (${count + 2})", id = newId())
                items.add(renamed)
                count++
            }
        }
        if (count > 0) persist()
        return count
    }

    @Synchronized
    fun exportProfile(id: String): String? = byId(id)?.let { ProfileCodec.encode(it) }

    @Synchronized
    fun exportAll(): String = ProfileCodec.encodeMany(items.filter { !it.builtIn })

    /** Re-adds built-in profiles introduced by an app update, without touching user profiles. */
    private fun mergeBuiltIns() {
        for (b in builtInProfiles()) {
            if (items.none { it.id == b.id }) items.add(b)
        }
    }

    private fun persist() {
        val p = persistence ?: return
        try {
            p.save(ProfileCodec.encodeMany(items.filter { !it.builtIn }))
        } catch (_: Exception) {
            // Storage failure must never crash the app; the in-memory list stays valid.
        }
    }

    private fun load() {
        items.clear()
        val stored = try { persistence?.load() } catch (_: Exception) { null }
        if (!stored.isNullOrBlank()) {
            for (p in ProfileCodec.decodeStore(stored)) {
                if (p.builtIn) continue
                if (items.none { it.id == p.id }) items.add(p)
            }
        }
        items.addAll(builtInProfiles())
        items.addAll(demoProfiles())
        items.addAll(headphoneProfiles())
        mergeBuiltIns()
    }

    private fun newId(): String {
        val alphabet = "abcdefghijklmnopqrstuvwxyz0123456789"
        while (true) {
            val sb = StringBuilder("p_")
            repeat(10) { sb.append(alphabet[random.nextInt(alphabet.length)]) }
            val id = sb.toString()
            if (items.none { it.id == id }) return id
        }
    }

    companion object {
        /** One built-in profile per catalogue mode. */
        fun builtInProfiles(): List<Profile> = Modes.all.map { spec ->
            Profile(
                id = "mode_${spec.id.name.lowercase()}",
                name = spec.name,
                description = spec.tagline,
                modeId = spec.id,
                layers = spec.layers,
                builtIn = true,
                tags = listOf("mode", spec.category.label),
            )
        }

        /**
         * Generic headphone-category profiles (ids hp_*). Android never reports
         * the exact headset model, so these are broad category tunings, not
         * measured correction curves for a specific model.
         */
        fun headphoneProfiles(): List<Profile> {
            fun eq(vararg g: Float): Map<String, Float> = g.mapIndexed { i, v -> "band$i" to v }.toMap()
            fun l(id: String, type: EffectType, mix: Float, vararg params: Pair<String, Float>) =
                LayerConfig(id = id, type = type, enabled = true, mix = mix, params = params.toMap())
            val generic = "Profil générique de catégorie (Android ne donne pas le modèle du casque), pas une courbe mesurée."
            return listOf(
                Profile(
                    id = "hp_neutral", name = "Casque — Référence neutre",
                    description = "Base équilibrée pour casque : crossfeed modéré et léger lift de présence. Point de départ avant d'essayer les autres profils casque. $generic",
                    modeId = ModeId.CUSTOM,
                    layers = listOf(
                        LayerConfig(id = "hp_eq", type = EffectType.CUSTOM_EQ, mix = 1f, params = eq(0f, 0f, 0f, 0f, 0f, 0.5f, 0.5f, 1f, 0.5f, 0f)),
                        l("hp_cross", EffectType.CROSSFEED, 0.35f, "level" to 0.35f),
                    ),
                    tags = listOf("casque", "neutre"), builtIn = true,
                ),
                Profile(
                    id = "hp_inear", name = "Intra-auriculaires — basses maîtrisées",
                    description = "Écouteurs intra-auriculaires : léger retrait des basses et des aigus extrêmes, crossfeed discret (l'isolation réduit déjà le mélange entre oreilles). $generic",
                    modeId = ModeId.CUSTOM,
                    layers = listOf(
                        LayerConfig(id = "hp_eq", type = EffectType.CUSTOM_EQ, mix = 1f, params = eq(-2.5f, -2f, -0.5f, 0f, 0f, 0f, 0.5f, 1f, 0.5f, -0.5f)),
                        l("hp_cross", EffectType.CROSSFEED, 0.25f, "level" to 0.25f),
                    ),
                    tags = listOf("casque", "intra"), builtIn = true,
                ),
                Profile(
                    id = "hp_overear", name = "Casque circum-auriculaire — scène large",
                    description = "Casque fermé ou circum-auriculaire : présence et ouverture, crossfeed modéré et léger élargissement avec protection mono. $generic",
                    modeId = ModeId.CUSTOM,
                    layers = listOf(
                        LayerConfig(id = "hp_eq", type = EffectType.CUSTOM_EQ, mix = 1f, params = eq(0.5f, 0.5f, 0f, 0f, 0f, 0.5f, 0.5f, 1f, 1f, 0.5f)),
                        l("hp_wide", EffectType.STEREO_WIDENING, 0.25f, "width" to 1.25f, "bassMono" to 140f, "protectMono" to 1f),
                        l("hp_cross", EffectType.CROSSFEED, 0.35f, "level" to 0.35f),
                    ),
                    tags = listOf("casque", "circum"), builtIn = true,
                ),
                Profile(
                    id = "hp_anc", name = "Casque Bluetooth ANC — compensation douce",
                    description = "La réduction de bruit active atténue souvent les extrêmes : léger renfort des basses, des aigus et de la présence, crossfeed modéré. $generic",
                    modeId = ModeId.CUSTOM,
                    layers = listOf(
                        l("hp_bass", EffectType.BASS_ENHANCE, 0.6f, "boost" to 3f, "harmonics" to 0.25f),
                        l("hp_treble", EffectType.TREBLE_DETAIL, 0.5f, "air" to 2.5f, "presence" to 1f),
                        l("hp_cross", EffectType.CROSSFEED, 0.3f, "level" to 0.3f),
                    ),
                    tags = listOf("casque", "bluetooth", "anc"), builtIn = true,
                ),
                Profile(
                    id = "hp_earbuds", name = "Écouteurs d'oreillette — graves renforcés",
                    description = "Écouteurs ouverts ou semi-ouverts : les graves se perdent facilement ; renfort des basses avec harmoniques pour les petits transducteurs. $generic",
                    modeId = ModeId.CUSTOM,
                    layers = listOf(
                        l("hp_bass", EffectType.BASS_ENHANCE, 0.85f, "boost" to 5f, "harmonics" to 0.4f),
                        LayerConfig(id = "hp_eq", type = EffectType.CUSTOM_EQ, mix = 1f, params = eq(1.5f, 1f, 0f, 0f, 0f, 0f, 0.5f, 0.5f, 0f, 0f)),
                        l("hp_cross", EffectType.CROSSFEED, 0.15f, "level" to 0.15f),
                    ),
                    tags = listOf("casque", "oreillette"), builtIn = true,
                ),
            )
        }

        /** Demonstration presets that combine layers freely. */
        fun demoProfiles(): List<Profile> {
            fun l(id: String, type: EffectType, mix: Float, vararg params: Pair<String, Float>, gainDb: Float = 0f) =
                LayerConfig(id = id, type = type, enabled = true, mix = mix, gainDb = gainDb, params = params.toMap())
            return listOf(
                Profile(
                    id = "demo_cinema_nuit", name = "Cinéma nocturne (démo)",
                    description = "Film tard le soir : champ large, dialogue clair, dynamique contenue et plafond prudent.",
                    modeId = ModeId.CUSTOM,
                    layers = listOf(
                        l("imm", EffectType.IMMERSIVE, 0.4f, "width" to 0.7f, "air" to 0.5f, "reflections" to 0.5f),
                        l("dlg", EffectType.DIALOGUE, 0.55f, "intelligibility" to 0.65f, "warmth" to 0.25f),
                        l("night", EffectType.NIGHT_MODE, 0.55f, "amount" to 0.7f),
                        l("rev", EffectType.REVERB, 0.12f, "room" to 0.7f, "damping" to 0.5f, "width" to 1f, "preDelay" to 20f),
                        l("lim", EffectType.LIMITER, 1f, "ceiling" to 0.86f, "release" to 160f),
                    ),
                    tags = listOf("démo", "film", "nuit"), builtIn = true,
                ),
                Profile(
                    id = "demo_podcast_focus", name = "Podcast Focus (démo)",
                    description = "Parole stable, légère compression et confort casque sans mouvement.",
                    modeId = ModeId.CUSTOM,
                    layers = listOf(
                        l("dlg", EffectType.DIALOGUE, 0.7f, "intelligibility" to 0.7f, "warmth" to 0.35f),
                        l("comp", EffectType.COMPRESSOR, 0.55f, "threshold" to -22f, "ratio" to 2.5f, "attack" to 15f, "release" to 200f, "knee" to 8f, "makeup" to 1.5f),
                        l("cross", EffectType.CROSSFEED, 0.35f, "level" to 0.35f),
                        l("s3d", EffectType.SPATIAL_3D, 0.15f, "focus" to 0f, "width" to 0.3f, "depth" to 0.08f, "elevation" to 0f, "hrtf" to 0.3f, "stereoKeep" to 0.4f),
                    ),
                    tags = listOf("démo", "voix", "podcast"), builtIn = true,
                ),
                Profile(
                    id = "demo_orbit_bass", name = "Orbite 8D + Basses (démo)",
                    description = "Orbite 8D, basses renforcées et réverbération courte pour une écoute énergique.",
                    modeId = ModeId.CUSTOM,
                    layers = listOf(
                        l("o8", EffectType.ORBIT_8D, 0.85f, "speed" to 0.16f, "radius" to 1f, "depth" to 0.5f, "elevation" to 0.3f, "distance" to 0.3f, "hrtf" to 0.72f, "stereoKeep" to 0.15f, "wobble" to 0.2f, "rhythm" to 0.3f),
                        l("bass", EffectType.BASS_ENHANCE, 0.6f, "boost" to 4f, "harmonics" to 0.3f),
                        l("rev", EffectType.REVERB, 0.15f, "room" to 0.72f, "damping" to 0.4f, "width" to 1f, "preDelay" to 22f),
                        l("cross", EffectType.CROSSFEED, 0.3f, "level" to 0.3f),
                    ),
                    tags = listOf("démo", "8D", "basses"), builtIn = true,
                ),
                Profile(
                    id = "demo_concert_plus", name = "Concert Live+ (démo)",
                    description = "Salle de concert avec scène élargie, voix présentes et MIX prêt à l'emploi.",
                    modeId = ModeId.CUSTOM,
                    layers = listOf(
                        l("s3d", EffectType.SPATIAL_3D, 0.5f, "focus" to 0f, "width" to 0.7f, "depth" to 0.35f, "elevation" to 0f, "hrtf" to 0.35f, "stereoKeep" to 0.55f),
                        l("rev", EffectType.REVERB, 0.25f, "room" to 0.8f, "damping" to 0.32f, "width" to 1f, "preDelay" to 30f),
                        l("wide", EffectType.STEREO_WIDENING, 0.35f, "width" to 1.3f, "bassMono" to 150f, "protectMono" to 1f),
                        l("vocal", EffectType.VOCAL_CLARITY, 0.3f, "presence" to 2f, "warmth" to 0.4f, "deharsh" to 0.3f),
                        l("comp", EffectType.COMPRESSOR, 0.3f, "threshold" to -22f, "ratio" to 2.5f, "attack" to 20f, "release" to 220f, "knee" to 8f, "makeup" to 1.5f),
                    ),
                    mix = MixConfig(),
                    smart = SmartConfig(),
                    tags = listOf("démo", "concert"), builtIn = true,
                ),
            )
        }
    }
}
