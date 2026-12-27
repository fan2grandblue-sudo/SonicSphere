package com.sonicsphere.core.profiles

import com.sonicsphere.core.atmosphere.AtmosphereStyle

import com.sonicsphere.core.engine.EffectSpecs
import com.sonicsphere.core.engine.EffectType
import com.sonicsphere.core.engine.LayerConfig
import com.sonicsphere.core.mix.MixConfig
import com.sonicsphere.core.mix.MixScene
import com.sonicsphere.core.mix.TransitionCurve
import com.sonicsphere.core.mix.MixTempo
import com.sonicsphere.core.modes.ModeId
import com.sonicsphere.core.modes.Modes
import com.sonicsphere.core.smart.SmartConfig
import com.sonicsphere.core.smart.SmartPersonality
import org.json.JSONArray
import org.json.JSONObject

/** A user profile: a named snapshot of layers, master settings and optional MIX/SMART rules. */
data class Profile(
    val id: String,
    val name: String,
    val description: String = "",
    val modeId: ModeId = ModeId.CUSTOM,
    val layers: List<LayerConfig> = emptyList(),
    val masterIntensity: Float = 1f,
    val masterGainDb: Float = 0f,
    val favorite: Boolean = false,
    val tags: List<String> = emptyList(),
    val mix: MixConfig? = null,
    val smart: SmartConfig? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val builtIn: Boolean = false,
)

/**
 * Persisted runtime state of the automation engines: MIX current scene, pause and lock.
 * Restoring this state restarts the automation configuration only; it never starts audio playback.
 */
data class AutomationRuntimeState(
    val mixSceneIndex: Int = 0,
    val mixPaused: Boolean = false,
    val mixLocked: Boolean = false,
)

/** Result of an import operation. Never throws for user input. */
sealed class ImportResult {
    data class Success(val profile: Profile, val warnings: List<String> = emptyList()) : ImportResult()
    data class Failure(val reason: String) : ImportResult()
}

/**
 * Versioned, validated JSON codec for profiles.
 *
 * Security: only data is parsed (org.json). No class names, reflexion, scripts
 * or expressions are evaluated. Every numeric value is clamped to the range
 * declared in [EffectSpecs]; unknown effect types or parameters are rejected or
 * dropped. Oversized payloads are rejected before parsing.
 *
 * Format history:
 *  - v0 (legacy draft): profile object without "format" / "formatVersion" wrapper.
 *  - v1 (current): {"format":"sonicsphere.profile","formatVersion":1,"profile":{...}}
 */
object ProfileCodec {
    const val FORMAT = "sonicsphere.profile"
    const val STORE_FORMAT = "sonicsphere.profile-store"
    const val LAYERS_FORMAT = "sonicsphere.layers"
    const val MIX_FORMAT = "sonicsphere.mix"
    const val SMART_FORMAT = "sonicsphere.smart"
    const val AUTOMATION_STATE_FORMAT = "sonicsphere.automation-state"
    const val CURRENT_VERSION = 1
    const val AUTOMATION_STATE_VERSION = 1
    const val MAX_PAYLOAD_CHARS = 200_000
    const val MAX_LAYERS = 24
    const val MAX_SCENES = 12
    const val MAX_NAME = 60

    // ------------------------------------------------------------------ encode

    fun encode(profile: Profile): String {
        val root = JSONObject()
        root.put("format", FORMAT)
        root.put("formatVersion", CURRENT_VERSION)
        root.put("profile", profileToJson(profile))
        return root.toString()
    }

    fun encodeMany(profiles: List<Profile>): String {
        val root = JSONObject()
        root.put("format", STORE_FORMAT)
        root.put("formatVersion", CURRENT_VERSION)
        val arr = JSONArray()
        for (p in profiles) arr.put(profileToJson(p))
        root.put("profiles", arr)
        return root.toString()
    }

    private fun profileToJson(p: Profile): JSONObject {
        val o = JSONObject()
        o.put("id", p.id)
        o.put("name", p.name)
        o.put("description", p.description)
        o.put("modeId", p.modeId.name)
        o.put("masterIntensity", p.masterIntensity.toDouble())
        o.put("masterGainDb", p.masterGainDb.toDouble())
        o.put("favorite", p.favorite)
        o.put("tags", JSONArray(p.tags))
        o.put("layers", layersToJson(p.layers))
        o.put("createdAt", p.createdAt)
        o.put("updatedAt", p.updatedAt)
        p.mix?.let { o.put("mix", mixToJson(it)) }
        p.smart?.let { o.put("smart", smartToJson(it)) }
        return o
    }

    private fun layersToJson(layers: List<LayerConfig>): JSONArray {
        val arr = JSONArray()
        for (l in layers) {
            val o = JSONObject()
            o.put("id", l.id)
            o.put("type", l.type.name)
            o.put("enabled", l.enabled)
            o.put("mix", l.mix.toDouble())
            o.put("gainDb", l.gainDb.toDouble())
            o.put("order", l.order)
            val params = JSONObject()
            for ((k, v) in l.params) params.put(k, v.toDouble())
            o.put("params", params)
            arr.put(o)
        }
        return arr
    }

    private fun mixToJson(m: MixConfig): JSONObject {
        val o = JSONObject()
        val scenes = JSONArray()
        for (s in m.scenes) {
            val so = JSONObject()
            so.put("name", s.name)
            so.put("layers", layersToJson(s.layers))
            scenes.put(so)
        }
        o.put("scenes", scenes)
        o.put("allowedTypes", JSONArray(m.allowedTypes.map { it.name }))
        o.put("forbiddenTypes", JSONArray(m.forbiddenTypes.map { it.name }))
        o.put("minDwellMs", m.minDwellMs)
        o.put("transitionMs", m.transitionMs)
        o.put("curve", m.curve.name)
        o.put("intensityMin", m.intensityMin.toDouble())
        o.put("intensityMax", m.intensityMax.toDouble())
        o.put("unpredictability", m.unpredictability.toDouble())
        o.put("tempo", m.tempo.name)
        o.put("allowedTransitions", JSONArray(m.allowedTransitions.toList()))
        o.put("loop", m.loop)
        return o
    }

    private fun smartToJson(s: SmartConfig): JSONObject {
        val o = JSONObject()
        o.put("sensitivity", s.sensitivity.toDouble())
        o.put("enabledProfiles", JSONArray(s.enabledProfiles.map { it.name }))
        o.put("minConfidence", s.minConfidence.toDouble())
        o.put("holdMs", s.holdMs)
        o.put("minDwellMs", s.minDwellMs)
        o.put("locked", s.locked)
        s.lockedProfile?.let { o.put("lockedProfile", it.name) }
        o.put("adaptiveIntensity", s.adaptiveIntensity)
        o.put("historyLimit", s.historyLimit)
        o.put("personality", s.personality.name)
        // v0.10 optional local AI preferences (backward compatible: defaults when absent).
        o.put("aiEnabled", s.aiEnabled)
        o.put("aiEconomyMode", s.aiEconomyMode)
        o.put("atmosphereEnabled", s.atmosphereEnabled)
        o.put("atmosphereStyle", s.atmosphereStyle.name)
        return o
    }

    // ------------------------------------------------------------------ decode

    /** Decodes a single exported profile (v0 or v1 envelope). */
    fun decode(text: String): ImportResult {
        if (text.length > MAX_PAYLOAD_CHARS) return ImportResult.Failure("Fichier trop volumineux (limite ${MAX_PAYLOAD_CHARS / 1000} ko).")
        val root = try {
            JSONObject(text)
        } catch (e: Exception) {
            return ImportResult.Failure("JSON invalide : ${e.message?.take(80) ?: "syntaxe incorrecte"}")
        }
        return decodeRoot(root)
    }

    private fun decodeRoot(root: JSONObject): ImportResult {
        val warnings = ArrayList<String>()
        // Migration v0: raw profile object without envelope.
        val version: Int
        val profileObj: JSONObject
        if (!root.has("format")) {
            // Legacy v0: either {"profile": {...}} or a bare profile object.
            version = 0
            profileObj = root.optJSONObject("profile") ?: root
            warnings += "Profil migré depuis l'ancien format v0."
        } else {
            if (root.optString("format") != FORMAT) return ImportResult.Failure("Format inconnu : « ${root.optString("format").take(40)} ».")
            version = root.optInt("formatVersion", -1)
            if (version < 0) return ImportResult.Failure("Version de format absente.")
            if (version > CURRENT_VERSION) return ImportResult.Failure("Version de format $version non prise en charge par cette version de l'application (max $CURRENT_VERSION).")
            profileObj = root.optJSONObject("profile") ?: return ImportResult.Failure("Champ « profile » manquant.")
        }
        return decodeProfile(profileObj, version, warnings)
    }

    fun decodeProfile(o: JSONObject, version: Int = CURRENT_VERSION, warnings: MutableList<String> = ArrayList()): ImportResult {
        val modeName = o.optString("modeId", "")
        val modeId = ModeId.entries.firstOrNull { it.name == modeName }
            ?: return ImportResult.Failure("Mode inconnu : « ${modeName.take(30)} ».")
        val rawName = o.optString("name", "")
        val name = sanitizeText(rawName, MAX_NAME)
        if (name.isEmpty()) return ImportResult.Failure("Le profil n'a pas de nom valide.")
        val id = sanitizeId(o.optString("id", ""))
        val layers = decodeLayers(o.optJSONArray("layers"), "layers", maxCount = MAX_LAYERS, warnings = warnings)
            ?: return ImportResult.Failure("Liste de couches invalide.")
        val mix = o.optJSONObject("mix")?.let { decodeMix(it, warnings) }
        val smart = o.optJSONObject("smart")?.let { decodeSmart(it, warnings) }
        val tags = ArrayList<String>()
        o.optJSONArray("tags")?.let { arr ->
            for (i in 0 until minOf(arr.length(), 10)) {
                val t = sanitizeText(arr.optString(i, ""), 24)
                if (t.isNotEmpty()) tags.add(t)
            }
        }
        val createdAt = o.optLong("createdAt", 0L).coerceAtLeast(0L)
        val updatedAt = o.optLong("updatedAt", createdAt).coerceAtLeast(0L)
        val p = Profile(
            id = id,
            name = name,
            description = sanitizeText(o.optString("description", ""), 280),
            modeId = modeId,
            layers = layers,
            masterIntensity = clampFloat(o.optDouble("masterIntensity", 1.0), 0f, 1.5f, 1f),
            masterGainDb = clampFloat(o.optDouble("masterGainDb", 0.0), -24f, 12f, 0f),
            favorite = o.optBoolean("favorite", false),
            tags = tags,
            mix = mix,
            smart = smart,
            createdAt = createdAt,
            updatedAt = updatedAt,
            builtIn = false,
        )
        return ImportResult.Success(p, warnings)
    }

    private fun decodeLayers(arr: JSONArray?, field: String, maxCount: Int, warnings: MutableList<String>): List<LayerConfig>? {
        if (arr == null) return emptyList()
        if (arr.length() > maxCount) {
            warnings += "$field : ${arr.length()} entrées, limité à $maxCount."
        }
        val out = ArrayList<LayerConfig>()
        val usedIds = HashSet<String>()
        val limit = minOf(arr.length(), maxCount)
        for (i in 0 until limit) {
            val lo = arr.optJSONObject(i) ?: continue
            val typeName = lo.optString("type", "")
            val type = EffectType.entries.firstOrNull { it.name == typeName }
            if (type == null) {
                warnings += "Couche ignorée : type inconnu « ${typeName.take(24)} »."
                continue
            }
            var id = sanitizeId(lo.optString("id", ""))
            if (id.isEmpty() || !usedIds.add(id)) {
                var n = 1
                var candidate = "${type.name.lowercase()}_$n"
                while (!usedIds.add(candidate)) { n++; candidate = "${type.name.lowercase()}_$n" }
                id = candidate
            }
            val params = HashMap<String, Float>()
            lo.optJSONObject("params")?.let { po ->
                val keys = po.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val spec = EffectSpecs.spec(type, k)
                    if (spec == null) continue // unknown params are dropped
                    val raw = po.optDouble(k, Double.NaN)
                    if (raw.isNaN()) continue
                    params[k] = raw.toFloat().coerceIn(spec.min, spec.max)
                }
            }
            val mix = clampFloat(lo.optDouble("mix", 1.0), 0f, 1f, 1f)
            val gain = clampFloat(lo.optDouble("gainDb", 0.0), -24f, 12f, 0f)
            out.add(
                LayerConfig(
                    id = id, type = type, enabled = lo.optBoolean("enabled", true),
                    mix = mix, gainDb = gain, params = params, order = lo.optInt("order", i).coerceIn(0, 999),
                )
            )
        }
        return out
    }

    private fun decodeMix(o: JSONObject, warnings: MutableList<String>): MixConfig? {
        val defaults = MixConfig()
        val scenes = ArrayList<MixScene>()
        o.optJSONArray("scenes")?.let { arr ->
            val limit = minOf(arr.length(), MAX_SCENES)
            if (arr.length() > MAX_SCENES) warnings += "MIX : ${arr.length()} scènes, limité à $MAX_SCENES."
            for (i in 0 until limit) {
                val so = arr.optJSONObject(i) ?: continue
                val name = sanitizeText(so.optString("name", "Scène ${i + 1}"), 40).ifEmpty { "Scène ${i + 1}" }
                val layers = decodeLayers(so.optJSONArray("layers"), "mix.scenes[$i].layers", 12, warnings) ?: emptyList()
                scenes.add(MixScene(name, layers))
            }
        }
        val allowed = effectSet(o.optJSONArray("allowedTypes"), EffectType.entries.toSet())
        val forbidden = effectSet(o.optJSONArray("forbiddenTypes"), emptySet())
        val transitions = HashSet<String>()
        o.optJSONArray("allowedTransitions")?.let { arr ->
            for (i in 0 until minOf(arr.length(), 60)) {
                val s = arr.optString(i, "")
                if (s.length in 3..100 && s.contains('>')) transitions.add(s)
            }
        }
        val minI = clampFloat(o.optDouble("intensityMin", defaults.intensityMin.toDouble()), 0f, 1f, defaults.intensityMin)
        val maxI = clampFloat(o.optDouble("intensityMax", defaults.intensityMax.toDouble()), 0f, 1f, defaults.intensityMax)
        return MixConfig(
            scenes = if (scenes.isEmpty()) defaults.scenes else scenes,
            allowedTypes = allowed.ifEmpty { EffectType.entries.toSet() },
            forbiddenTypes = forbidden,
            minDwellMs = o.optLong("minDwellMs", defaults.minDwellMs).coerceIn(1000L, 120_000L),
            transitionMs = o.optLong("transitionMs", defaults.transitionMs).coerceIn(250L, 15_000L),
            curve = TransitionCurve.entries.firstOrNull { it.name == o.optString("curve") } ?: defaults.curve,
            intensityMin = minOf(minI, maxI),
            intensityMax = maxOf(minI, maxI),
            unpredictability = clampFloat(o.optDouble("unpredictability", defaults.unpredictability.toDouble()), 0f, 1f, defaults.unpredictability),
            tempo = MixTempo.entries.firstOrNull { it.name == o.optString("tempo") } ?: defaults.tempo,
            allowedTransitions = transitions,
            loop = o.optBoolean("loop", true),
        )
    }

    private fun decodeSmart(o: JSONObject, warnings: MutableList<String>): SmartConfig {
        val defaults = SmartConfig()
        val profiles = HashSet<ModeId>()
        o.optJSONArray("enabledProfiles")?.let { arr ->
            val names = (0 until arr.length()).map { arr.optString(it, "") }
            for (n in names) {
                val id = ModeId.entries.firstOrNull { it.name == n }
                if (id != null) profiles.add(id) else if (n.isNotEmpty()) warnings += "SMART : profil ignoré « ${n.take(24)} »."
            }
        }
        val lockedProfile = o.optString("lockedProfile", "").let { n -> ModeId.entries.firstOrNull { it.name == n } }
        return SmartConfig(
            sensitivity = clampFloat(o.optDouble("sensitivity", defaults.sensitivity.toDouble()), 0f, 1f, defaults.sensitivity),
            enabledProfiles = profiles.ifEmpty { SmartConfig.DEFAULT_PROFILES },
            minConfidence = clampFloat(o.optDouble("minConfidence", defaults.minConfidence.toDouble()), 0f, 1f, defaults.minConfidence),
            holdMs = o.optLong("holdMs", defaults.holdMs).coerceIn(0L, 10_000L),
            minDwellMs = o.optLong("minDwellMs", defaults.minDwellMs).coerceIn(0L, 60_000L),
            locked = o.optBoolean("locked", false),
            lockedProfile = lockedProfile,
            adaptiveIntensity = o.optBoolean("adaptiveIntensity", true),
            historyLimit = o.optInt("historyLimit", defaults.historyLimit).coerceIn(0, 200),
            personality = SmartPersonality.parse(o.optString("personality", defaults.personality.name)),
            aiEnabled = o.optBoolean("aiEnabled", defaults.aiEnabled),
            aiEconomyMode = o.optBoolean("aiEconomyMode", defaults.aiEconomyMode),
            atmosphereEnabled = o.optBoolean("atmosphereEnabled", defaults.atmosphereEnabled),
            atmosphereStyle = AtmosphereStyle.entries.firstOrNull { it.name == o.optString("atmosphereStyle", defaults.atmosphereStyle.name) } ?: defaults.atmosphereStyle,
        )
    }

    /** Encodes a layer list only (used to persist the CUSTOM draft across restarts). */
    fun encodeLayers(layers: List<LayerConfig>): String {
        val root = JSONObject()
        root.put("format", LAYERS_FORMAT)
        root.put("formatVersion", CURRENT_VERSION)
        root.put("layers", layersToJson(layers))
        return root.toString()
    }

    /** Decodes a layer list produced by [encodeLayers]; null when invalid or oversized. */
    fun decodeLayers(text: String): List<LayerConfig>? {
        if (text.length > MAX_PAYLOAD_CHARS) return null
        val root = try { JSONObject(text) } catch (_: Exception) { return null }
        if (root.optString("format") != LAYERS_FORMAT) return null
        if (root.optInt("formatVersion", 0) !in 1..CURRENT_VERSION) return null
        val warnings = ArrayList<String>()
        return decodeLayers(root.optJSONArray("layers"), "layers", maxCount = MAX_LAYERS, warnings = warnings)
    }

    /** Encodes the MIX configuration for local persistence. */
    fun encodeMix(m: MixConfig): String {
        val root = JSONObject()
        root.put("format", MIX_FORMAT)
        root.put("formatVersion", CURRENT_VERSION)
        root.put("mix", mixToJson(m))
        return root.toString()
    }

    /** Decodes a stored MIX configuration; null when invalid. */
    fun decodeMixStored(text: String): MixConfig? {
        if (text.length > MAX_PAYLOAD_CHARS) return null
        val root = try { JSONObject(text) } catch (_: Exception) { return null }
        if (root.optString("format") != MIX_FORMAT) return null
        if (root.optInt("formatVersion", 0) !in 1..CURRENT_VERSION) return null
        val o = root.optJSONObject("mix") ?: return null
        return decodeMix(o, ArrayList())
    }

    /** Encodes the SMART configuration for local persistence. */
    fun encodeSmart(s: SmartConfig): String {
        val root = JSONObject()
        root.put("format", SMART_FORMAT)
        root.put("formatVersion", CURRENT_VERSION)
        root.put("smart", smartToJson(s))
        return root.toString()
    }

    /** Decodes a stored SMART configuration; null when invalid. */
    fun decodeSmartStored(text: String): SmartConfig? {
        if (text.length > MAX_PAYLOAD_CHARS) return null
        val root = try { JSONObject(text) } catch (_: Exception) { return null }
        if (root.optString("format") != SMART_FORMAT) return null
        if (root.optInt("formatVersion", 0) !in 1..CURRENT_VERSION) return null
        val o = root.optJSONObject("smart") ?: return null
        return decodeSmart(o, ArrayList())
    }

    /** Encodes the runtime state of MIX (current scene, pause, lock) for local persistence. */
    fun encodeAutomationState(s: AutomationRuntimeState): String {
        val root = JSONObject()
        root.put("format", AUTOMATION_STATE_FORMAT)
        root.put("formatVersion", AUTOMATION_STATE_VERSION)
        val mix = JSONObject()
        mix.put("sceneIndex", s.mixSceneIndex)
        mix.put("paused", s.mixPaused)
        mix.put("locked", s.mixLocked)
        root.put("mix", mix)
        return root.toString()
    }

    /** Decodes the stored automation runtime state; null when invalid or from a newer version. */
    fun decodeAutomationState(text: String): AutomationRuntimeState? {
        if (text.length > MAX_PAYLOAD_CHARS) return null
        val root = try { JSONObject(text) } catch (_: Exception) { return null }
        if (root.optString("format") != AUTOMATION_STATE_FORMAT) return null
        if (root.optInt("formatVersion", 0) !in 1..AUTOMATION_STATE_VERSION) return null
        val mix = root.optJSONObject("mix") ?: return AutomationRuntimeState()
        return AutomationRuntimeState(
            mixSceneIndex = mix.optInt("sceneIndex", 0).coerceIn(0, MAX_SCENES - 1),
            mixPaused = mix.optBoolean("paused", false),
            mixLocked = mix.optBoolean("locked", false),
        )
    }

    /** Decodes a full store export produced by [encodeMany]. */
    fun decodeStore(text: String): List<Profile> {
        if (text.length > MAX_PAYLOAD_CHARS * 5) return emptyList()
        val root = try { JSONObject(text) } catch (e: Exception) { return emptyList() }
        if (root.optString("format") != STORE_FORMAT) return emptyList()
        if (root.optInt("formatVersion", 0) > CURRENT_VERSION) return emptyList()
        val arr = root.optJSONArray("profiles") ?: return emptyList()
        val out = ArrayList<Profile>()
        val warnings = ArrayList<String>()
        for (i in 0 until minOf(arr.length(), 200)) {
            val po = arr.optJSONObject(i) ?: continue
            val res = decodeProfile(po, warnings = warnings)
            if (res is ImportResult.Success) out.add(res.profile)
        }
        return out
    }

    // ------------------------------------------------------------------ helpers

    private fun effectSet(arr: JSONArray?, fallback: Set<EffectType>): Set<EffectType> {
        if (arr == null) return fallback
        val names = HashSet<String>()
        for (i in 0 until minOf(arr.length(), 64)) names.add(arr.optString(i, ""))
        val out = HashSet<EffectType>()
        for (e in EffectType.entries) if (e.name in names) out.add(e)
        if (out.isEmpty()) return fallback
        return out
    }

    private fun sanitizeText(s: String, maxLen: Int): String {
        val sb = StringBuilder()
        for (ch in s) {
            if (ch == '\n' || ch == '\t' || ch.code >= 32) sb.append(ch)
            if (sb.length >= maxLen) break
        }
        return sb.toString().trim()
    }

    private fun sanitizeId(s: String): String {
        val sb = StringBuilder()
        for (ch in s) {
            if (ch.isLetterOrDigit() || ch == '_' || ch == '-') sb.append(ch)
            if (sb.length >= 48) break
        }
        return sb.toString()
    }

    private fun clampFloat(v: Double, lo: Float, hi: Float, default: Float): Float {
        if (v.isNaN() || v.isInfinite()) return default
        return v.toFloat().coerceIn(lo, hi)
    }
}
