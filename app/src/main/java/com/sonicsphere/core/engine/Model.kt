package com.sonicsphere.core.engine

/** High level group of an effect layer, used by the catalogue and the MIX editor. */
enum class EffectCategory(val label: String) {
    SPATIAL("Spatial"),
    TONE("Tonalité"),
    DYNAMICS("Dynamique"),
    SPACE("Espace"),
    STEREO("Stéréo"),
    ADAPTIVE("Adaptatif"),
}

/**
 * Every real processing block the DSP graph can instantiate.
 *
 * 3D / 4D / 8D / 16D are creative Sonic Sphere profile names. They do not
 * describe physical dimensions or a standardised format.
 */
enum class EffectType(
    val label: String,
    val category: EffectCategory,
    /** Relative CPU cost, 1 (light) to 4 (heavy). Used for default suggestions, not marketing. */
    val cpuCost: Int,
    val summary: String,
) {
    SPATIAL_3D(
        "3D Spatial", EffectCategory.SPATIAL, 2,
        "Placement statique gauche/droite, largeur, profondeur virtuelle et crossfeed contrôlé."
    ),
    ORBIT_4D(
        "4D Motion", EffectCategory.SPATIAL, 2,
        "Mouvement lent de la source autour de l'auditeur : trajectoire, profondeur et élévation simulée."
    ),
    ORBIT_8D(
        "8D Orbit", EffectCategory.SPATIAL, 2,
        "Orbite prononcée autour de l'auditeur avec variation de profondeur et synchronisation rythmique facultative."
    ),
    LAYER_16D(
        "16D Layer", EffectCategory.SPATIAL, 2,
        "Couche de trajectoire indépendante. Plusieurs couches 16D créent un rendu multicouche (pas 16 dimensions physiques)."
    ),
    IMMERSIVE(
        "Immersive 360", EffectCategory.SPATIAL, 2,
        "Champ large et enveloppant : graves centrés, médiums élargis, aigus élargis, réflexions précoces. Profil indépendant, non certifié Dolby."
    ),
    BINAURAL(
        "Binaural Headphone", EffectCategory.SPATIAL, 2,
        "Rendu binaural au casque avec ITD, ombre de tête et distance réglable (modèle HRTF-lite local)."
    ),
    AMBISONICS(
        "Ambisonics FOA", EffectCategory.SPATIAL, 3,
        "Encodage/décodage Ambisonics du premier ordre (B-format W/X/Y), rotation et décodage binaural ou stéréo."
    ),
    CUSTOM_EQ(
        "Graphic EQ", EffectCategory.TONE, 1,
        "Égaliseur graphique 10 bandes, ±12 dB par bande."
    ),
    BASS_ENHANCE(
        "Bass Enhancement", EffectCategory.TONE, 1,
        "Shelf basse borné (+9 dB max à 90 Hz) et harmoniques de basses générées pour les petits haut-parleurs."
    ),
    ADAPTIVE_BASS(
        "Adaptive Bass", EffectCategory.TONE, 1,
        "Renfort de basses dynamique : shelf basse qui monte quand le contenu manque de graves et s'efface quand les basses sont déjà dominantes."
    ),
    TREBLE_DETAIL(
        "Treble / Detail", EffectCategory.TONE, 1,
        "Aigus et présence : shelf aigu et cloche de présence. N'invente pas d'aigus absents."
    ),
    VOCAL_CLARITY(
        "Vocal Clarity", EffectCategory.TONE, 1,
        "EQ ciblée sur la présence vocale (2,8 kHz) et réduction de l'agressivité (6,5 kHz)."
    ),
    DIALOGUE(
        "Dialogue / Podcast", EffectCategory.TONE, 1,
        "Intelligibilité prioritaire : présence 2–4 kHz, basses allégées, chaleur contrôlée."
    ),
    COMPRESSOR(
        "Compressor", EffectCategory.DYNAMICS, 1,
        "Compresseur stéréo lié : seuil, ratio, attaque, relâchement, knee et gain de compensation."
    ),
    LIMITER(
        "Peak Guard", EffectCategory.DYNAMICS, 1,
        "Limiteur à préécoute : plafond de sortie réglable. Le garde-fou global reste toujours actif."
    ),
    LOUDNESS_BALANCE(
        "Loudness Balance", EffectCategory.DYNAMICS, 1,
        "Régulation lente du niveau perçu, bornée en gain. Ne touche jamais au volume matériel."
    ),
    NIGHT_MODE(
        "Night / Low-level", EffectCategory.DYNAMICS, 1,
        "Réduction des écarts dynamiques pour une écoute à faible niveau."
    ),
    ADAPTIVE(
        "Adaptive Audio", EffectCategory.ADAPTIVE, 1,
        "Ouverture douce des passages calmes et retrait sur les passages denses, d'après l'enveloppe locale."
    ),
    CROSSFEED(
        "Crossfeed", EffectCategory.STEREO, 1,
        "Mélange croisé retardé et filtré entre oreilles pour une écoute casque moins séparée."
    ),
    STEREO_WIDENING(
        "Stereo Widening", EffectCategory.STEREO, 1,
        "Élargissement mid/side avec graves mono et protection de corrélation."
    ),
    REVERB(
        "Reverb / Room", EffectCategory.SPACE, 3,
        "Réverbération algorithmique (8 combs + 4 allpass par canal), pré-délai et largeur réglables."
    ),
    HAAS_SPACE(
        "Space / Ambience", EffectCategory.SPACE, 2,
        "Envoi croisé retardé et amorti (effet Haas borné, sans réinjection)."
    );

    /** True when a single layer of this type can carry a complete static mode. */
    val isSpatialProducer: Boolean
        get() = this == SPATIAL_3D || this == ORBIT_4D || this == ORBIT_8D || this == LAYER_16D || this == BINAURAL

    /** True for layers that participate in the parallel spatial stage. */
    val isSpatialStage: Boolean
        get() = isSpatialProducer || this == IMMERSIVE || this == AMBISONICS

    val isTonal: Boolean
        get() = this == CUSTOM_EQ || this == BASS_ENHANCE || this == TREBLE_DETAIL || this == VOCAL_CLARITY || this == DIALOGUE
}

/** Description of one user-facing parameter of an effect layer. */
data class ParamSpec(
    val key: String,
    val label: String,
    val min: Float,
    val max: Float,
    val default: Float,
    val unit: String = "",
    val stepCount: Int = 0,
)

/**
 * One processing layer in the graph. [mix] is the wet amount (0..1), [gainDb] a
 * bounded relative gain, [params] the layer-specific values described by
 * [EffectSpecs].
 */
data class LayerConfig(
    val id: String,
    val type: EffectType,
    val enabled: Boolean = true,
    val mix: Float = 1f,
    val gainDb: Float = 0f,
    val params: Map<String, Float> = emptyMap(),
    val order: Int = 0,
) {
    fun param(key: String, default: Float): Float = params[key] ?: default
}

/** Automation layer: MIX drives the graph from rules, SMART from signal analysis. */
enum class AutomationMode(val label: String) {
    NONE("Manuel"),
    MIX("MIX"),
    SMART("SMART"),
}

/**
 * Complete description of what the DSP graph must render. Immutable: the
 * controller builds a new instance on its own thread and hands it to
 * [EngineCore.setParams].
 */
data class EngineParams(
    val layers: List<LayerConfig> = emptyList(),
    val bypass: Boolean = false,
    val masterGainDb: Float = 0f,
    /** Global intensity, 0..1.5, multiplies every layer mix. */
    val masterIntensity: Float = 1f,
    /** Ceiling of the mandatory master safety limiter (0.5..0.98). */
    val limiterCeiling: Float = 0.97f,
    val limiterReleaseMs: Float = 140f,
    /** Optional label of what produced this configuration (mode name, MIX scene, SMART decision). */
    val sourceLabel: String = "",
    /** Optional loudness-matched A/B validation mode (off by default: bypass stays bit-exact). */
    val abLoudnessMatch: Boolean = false,
)

/** Parameter metadata, defaults and clamping for every effect type. */
object EffectSpecs {

    private val spatialPan = listOf(
        ParamSpec("speed", "Vitesse (Hz)", 0f, 1f, 0.15f, "Hz"),
        ParamSpec("radius", "Rayon / amplitude", 0f, 1f, 0.8f),
        ParamSpec("depth", "Profondeur", 0f, 1f, 0.35f),
        ParamSpec("elevation", "Élévation", -1f, 1f, 0.25f),
        ParamSpec("distance", "Distance de base", 0f, 1f, 0.35f),
        ParamSpec("width", "Largeur", 0f, 1f, 0.6f),
        ParamSpec("hrtf", "Effet binaural", 0f, 1f, 0.65f),
        ParamSpec("stereoKeep", "Stéréo conservée", 0f, 1f, 0.25f),
        ParamSpec("phase", "Phase (0–1 tour)", 0f, 1f, 0f),
        ParamSpec("wobble", "Irrégularité", 0f, 1f, 0.15f),
        ParamSpec("rhythm", "Synchro rythmique", 0f, 1f, 0f),
    )

    val specs: Map<EffectType, List<ParamSpec>> = mapOf(
        EffectType.SPATIAL_3D to listOf(
            ParamSpec("focus", "Placement gauche/droite", -1f, 1f, 0f),
            ParamSpec("width", "Largeur", 0f, 1f, 0.6f),
            ParamSpec("depth", "Profondeur", 0f, 1f, 0.25f),
            ParamSpec("elevation", "Élévation", -1f, 1f, 0f),
            ParamSpec("hrtf", "Effet binaural", 0f, 1f, 0.45f),
            ParamSpec("stereoKeep", "Stéréo conservée", 0f, 1f, 0.55f),
        ),
        EffectType.ORBIT_4D to spatialPan.map { if (it.key == "speed") it.copy(default = 0.11f) else it },
        EffectType.ORBIT_8D to spatialPan.map {
            when (it.key) {
                "speed" -> it.copy(default = 0.18f)
                "rhythm" -> it.copy(default = 0.25f)
                "stereoKeep" -> it.copy(default = 0.15f)
                else -> it
            }
        },
        EffectType.LAYER_16D to spatialPan.map { if (it.key == "stereoKeep") it.copy(default = 0.2f) else it },
        EffectType.IMMERSIVE to listOf(
            ParamSpec("width", "Largeur", 0f, 1f, 0.75f),
            ParamSpec("air", "Air / hauteur", 0f, 1f, 0.6f),
            ParamSpec("reflections", "Réflexions précoces", 0f, 1f, 0.6f),
        ),
        EffectType.BINAURAL to listOf(
            ParamSpec("hrtf", "Effet binaural", 0f, 1f, 1f),
            ParamSpec("width", "Largeur", 0f, 1f, 0.7f),
            ParamSpec("distance", "Distance", 0f, 1f, 0.3f),
            ParamSpec("elevation", "Élévation", -1f, 1f, 0f),
            ParamSpec("focus", "Placement gauche/droite", -1f, 1f, 0f),
        ),
        EffectType.AMBISONICS to listOf(
            ParamSpec("rotationSpeed", "Rotation (Hz)", 0f, 0.5f, 0.05f, "Hz"),
            ParamSpec("speakerAngle", "Ouverture des enceintes virtuelles", 0.35f, 2.2f, 1.1f, "rad"),
            ParamSpec("binaural", "Décodage binaural (0/1)", 0f, 1f, 1f, "", 2),
        ),
        EffectType.CUSTOM_EQ to (0 until 10).map {
            val freqs = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")
            ParamSpec("band$it", "${freqs[it]} Hz", -12f, 12f, 0f, "dB")
        },
        EffectType.BASS_ENHANCE to listOf(
            ParamSpec("boost", "Renfort basses", 0f, 9f, 5f, "dB"),
            ParamSpec("harmonics", "Harmoniques", 0f, 1f, 0.35f),
        ),
        EffectType.ADAPTIVE_BASS to listOf(
            ParamSpec("maxBoost", "Renfort max", 0f, 9f, 6f, "dB"),
            ParamSpec("target", "Part de basses visée", 0.15f, 0.6f, 0.35f),
        ),
        EffectType.TREBLE_DETAIL to listOf(
            ParamSpec("air", "Aigus", 0f, 8f, 3.5f, "dB"),
            ParamSpec("presence", "Présence", 0f, 6f, 2f, "dB"),
        ),
        EffectType.VOCAL_CLARITY to listOf(
            ParamSpec("presence", "Présence vocale", 0f, 6f, 3.5f, "dB"),
            ParamSpec("warmth", "Chaleur", -4f, 4f, 1f, "dB"),
            ParamSpec("deharsh", "Anti-agressivité", 0f, 1f, 0.6f),
        ),
        EffectType.DIALOGUE to listOf(
            ParamSpec("intelligibility", "Intelligibilité", 0f, 1f, 0.7f),
            ParamSpec("warmth", "Chaleur", 0f, 1f, 0.3f),
        ),
        EffectType.COMPRESSOR to listOf(
            ParamSpec("threshold", "Seuil", -40f, 0f, -20f, "dB"),
            ParamSpec("ratio", "Ratio", 1f, 12f, 4f, ":1"),
            ParamSpec("attack", "Attaque", 1f, 80f, 12f, "ms"),
            ParamSpec("release", "Relâchement", 40f, 600f, 180f, "ms"),
            ParamSpec("knee", "Knee", 0f, 12f, 6f, "dB"),
            ParamSpec("makeup", "Compensation", 0f, 12f, 3f, "dB"),
        ),
        EffectType.LIMITER to listOf(
            ParamSpec("ceiling", "Plafond", 0.5f, 0.98f, 0.89f, "", 0),
            ParamSpec("release", "Relâchement", 30f, 400f, 120f, "ms"),
        ),
        EffectType.LOUDNESS_BALANCE to listOf(
            ParamSpec("target", "Cible RMS", -30f, -12f, -19f, "dB"),
            ParamSpec("maxBoost", "Renfort max", 0f, 9f, 6f, "dB"),
        ),
        EffectType.NIGHT_MODE to listOf(
            ParamSpec("amount", "Intensité", 0f, 1f, 0.7f),
        ),
        EffectType.ADAPTIVE to listOf(
            ParamSpec("amount", "Intensité", 0f, 1f, 0.6f),
            ParamSpec("maxBoost", "Renfort max", 0f, 6f, 5f, "dB"),
        ),
        EffectType.CROSSFEED to listOf(
            ParamSpec("level", "Niveau", 0f, 1f, 0.45f),
        ),
        EffectType.STEREO_WIDENING to listOf(
            ParamSpec("width", "Largeur", 1f, 2.5f, 1.5f, "x"),
            ParamSpec("bassMono", "Graves mono jusqu'à", 60f, 300f, 140f, "Hz"),
            ParamSpec("protectMono", "Protection mono (0/1)", 0f, 1f, 1f, "", 2),
        ),
        EffectType.REVERB to listOf(
            ParamSpec("room", "Taille de la salle", 0f, 1f, 0.72f),
            ParamSpec("damping", "Amortissement", 0f, 1f, 0.35f),
            ParamSpec("width", "Largeur", 0f, 1f, 1f),
            ParamSpec("preDelay", "Pré-délai", 0f, 100f, 18f, "ms"),
        ),
        EffectType.HAAS_SPACE to listOf(
            ParamSpec("delay", "Délai", 5f, 35f, 14f, "ms"),
            ParamSpec("mix", "Envoi", 0f, 0.5f, 0.25f),
        ),
    )

    fun specsFor(type: EffectType): List<ParamSpec> = specs[type] ?: emptyList()

    fun spec(type: EffectType, key: String): ParamSpec? = specs[type]?.firstOrNull { it.key == key }

    fun defaultFor(type: EffectType, key: String, fallback: Float = 0f): Float =
        spec(type, key)?.default ?: fallback

    fun defaults(type: EffectType): Map<String, Float> =
        specsFor(type).associate { it.key to it.default }

    fun clamp(type: EffectType, key: String, value: Float): Float {
        val s = spec(type, key) ?: return value
        if (value.isNaN()) return s.default
        return value.coerceIn(s.min, s.max)
    }

    /** Returns a clean copy of [params]: known keys only, clamped to their range, no NaN. */
    fun sanitize(type: EffectType, params: Map<String, Float>): Map<String, Float> {
        val out = LinkedHashMap<String, Float>()
        for (s in specsFor(type)) {
            val v = params[s.key] ?: continue
            out[s.key] = if (v.isNaN()) s.default else v.coerceIn(s.min, s.max)
        }
        return out
    }

    /** Returns the effective value of every parameter, filling defaults. */
    fun resolved(type: EffectType, params: Map<String, Float>): Map<String, Float> {
        val out = LinkedHashMap<String, Float>()
        for (s in specsFor(type)) {
            val v = params[s.key] ?: s.default
            out[s.key] = if (v.isNaN()) s.default else v.coerceIn(s.min, s.max)
        }
        return out
    }
}
