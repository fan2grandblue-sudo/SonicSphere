package com.sonicsphere.core.engine

/** A detected interaction between layers. Informational only: nothing is changed silently. */
data class Conflict(
    val code: String,
    val severity: Severity,
    val title: String,
    val message: String,
    val suggestion: String,
    val layerIds: List<String> = emptyList(),
) {
    enum class Severity(val label: String) { INFO("Info"), WARNING("Attention"), RISK("Risque") }
}

/**
 * Analyses a layer list for destructive combinations (stacked reverb, excessive
 * widening, cumulative compression, phase risks, merged duplicate layers...).
 * The engine applies documented deterministic merge rules for singleton
 * blocks; this detector tells the user about them and proposes a fix.
 */
object ConflictDetector {

    private val singletonTypes = setOf(
        EffectType.IMMERSIVE, EffectType.AMBISONICS, EffectType.BASS_ENHANCE, EffectType.ADAPTIVE_BASS,
        EffectType.REVERB, EffectType.HAAS_SPACE, EffectType.STEREO_WIDENING,
        EffectType.CROSSFEED, EffectType.COMPRESSOR, EffectType.NIGHT_MODE,
        EffectType.LOUDNESS_BALANCE, EffectType.ADAPTIVE, EffectType.LIMITER,
    )

    fun analyze(layers: List<LayerConfig>): List<Conflict> {
        val active = layers.filter { it.enabled && it.mix > 0.001f }
        val out = ArrayList<Conflict>()
        if (active.isEmpty()) return out

        val spatial = active.filter { it.type.isSpatialStage }
        val spatialSum = spatial.sumOf { it.mix.toDouble() }.toFloat()
        val spatialProducers = active.filter { it.type.isSpatialProducer }

        if (spatialProducers.size > 4) {
            val extras = spatialProducers.drop(4)
            out += Conflict(
                "SPATIAL_LIMIT", Conflict.Severity.WARNING,
                "Limite de 4 couches spatiales",
                "Le moteur rend au maximum 4 couches spatiales en parallèle. ${extras.size} couche(s) supplémentaire(s) seraient ignorées.",
                "Désactivez ou fusionnez les couches en trop (${extras.joinToString { it.id }}).",
                extras.map { it.id },
            )
        }
        if (spatialSum > 1.25f) {
            out += Conflict(
                "SPATIAL_STACK", Conflict.Severity.WARNING,
                "Spatialisation cumulée excessive",
                "La somme des intensités spatiales atteint ${"%.2f".format(spatialSum)} : le signal direct disparaît et les traitements se cumulent.",
                "Réduisez les intensités pour que leur somme reste autour de 1.0.",
                spatial.map { it.id },
            )
        }

        val duplicateGroups = active.groupBy { it.type }.filter { (type, list) -> type in singletonTypes && list.size > 1 }
        for ((type, list) in duplicateGroups) {
            out += Conflict(
                "DUPLICATE_${type.name}", Conflict.Severity.INFO,
                "${type.label} en double",
                "${list.size} couches ${type.label} sont actives. Le moteur n'en applique qu'une (la plus forte) pour éviter les accumulations destructrices.",
                "Gardez une seule couche ${type.label}.",
                list.map { it.id },
            )
        }

        val reverbs = active.filter { it.type == EffectType.REVERB }
        if (reverbs.size == 1 && reverbs[0].mix > 0.45f) {
            out += Conflict(
                "REVERB_HIGH", Conflict.Severity.INFO,
                "Réverbération forte",
                "Au-delà de 45 % de réverbération, l'intelligibilité et la precisions des transitoires baissent.",
                "Restez sous 40 % pour un rendu naturel.",
                reverbs.map { it.id },
            )
        }

        val widener = active.firstOrNull { it.type == EffectType.STEREO_WIDENING }
        val immersive = active.firstOrNull { it.type == EffectType.IMMERSIVE }
        val reverb = reverbs.maxByOrNull { it.mix }
        if (widener != null) {
            val w = widener.param("width", 1.5f)
            val monoProtected = widener.param("protectMono", 1f) >= 0.5f
            val risky = w > 1.8f && (immersive != null && immersive.param("width", 0.75f) > 0.6f || reverb != null && reverb.mix > 0.2f)
            if (risky) {
                out += Conflict(
                    "PHASE_RISK", Conflict.Severity.RISK,
                    "Risque de décorrélation et d'annulation mono",
                    "Un élargissement > 1.8x combiné à un champ immersif ou à une réverbération peut rendre le mix instable en mono.",
                    if (monoProtected) "Réduisez la largeur à 1.5x maximum." else "Réduisez la largeur à 1.5x et activez la protection mono.",
                    listOfNotNull(widener.id, immersive?.id, reverb?.id),
                )
            }
            if (!monoProtected && w > 1.0f) {
                out += Conflict(
                    "MONO_UNPROTECTED", Conflict.Severity.WARNING,
                    "Protection mono désactivée",
                    "L'élargissement stéréo sans protection mono ni graves mono peut faire disparaître des éléments en lecture mono.",
                    "Activez la protection mono et gardez les graves mono vers 140 Hz.",
                    listOf(widener.id),
                )
            }
        }

        val dynamics = active.filter {
            it.type == EffectType.COMPRESSOR || it.type == EffectType.NIGHT_MODE || it.type == EffectType.LOUDNESS_BALANCE
        }
        val strongDyn = dynamics.count { it.type != EffectType.LOUDNESS_BALANCE && it.mix > 0.5f }
        if (strongDyn >= 2 || (strongDyn >= 1 && dynamics.any { it.type == EffectType.LOUDNESS_BALANCE && it.mix > 0.5f })) {
            out += Conflict(
                "DYNAMICS_STACK", Conflict.Severity.WARNING,
                "Compression cumulée",
                "Compresseur, mode Night et Loudness Balance se superposent et peuvent écraser la dynamique ou pomper.",
                "Gardez un seul étage de compression actif, ou baissez la compensation de 3 dB.",
                dynamics.map { it.id },
            )
        }

        val gainSum = active.sumOf { it.gainDb.toDouble() }.toFloat()
        if (gainSum > 9f) {
            out += Conflict(
                "GAIN_STACK", Conflict.Severity.WARNING,
                "Gain cumulé élevé",
                "La somme des gains relatifs atteint +${"%.1f".format(gainSum)} dB : le limiteur travaillerait en permanence.",
                "Répartissez le gain sur une seule couche (max +6 dB).",
                active.filter { it.gainDb > 0f }.map { it.id },
            )
        }

        val bass = active.firstOrNull { it.type == EffectType.BASS_ENHANCE }
        val loud = active.firstOrNull { it.type == EffectType.LOUDNESS_BALANCE }
        if (bass != null && loud != null && bass.param("boost", 5f) > 7f && loud.param("maxBoost", 6f) > 6f) {
            out += Conflict(
                "BASS_CLIP_RISK", Conflict.Severity.RISK,
                "Risque de saturation des basses",
                "Renfort de basses > 7 dB et renfort de loudness > 6 dB ensemble peuvent saturer le limiteur.",
                "Baissez le renfort de basses à 6 dB ou la compensation loudness à 4 dB.",
                listOf(bass.id, loud.id),
            )
        }

        val ambisonics = active.firstOrNull { it.type == EffectType.AMBISONICS }
        if (ambisonics != null && (widener != null || active.any { it.type == EffectType.ORBIT_8D || it.type == EffectType.LAYER_16D })) {
            out += Conflict(
                "AMBISONICS_PHASE", Conflict.Severity.INFO,
                "Ambisonics avec élargissement",
                "Le décodage Ambisonics est déjà large ; l'ajouter à un élargisseur stéréo ou à plusieurs orbites peut créer des annulations de phase.",
                "Utilisez Ambisonics seul ou avec une seule couche de mouvement à faible intensité.",
                listOfNotNull(ambisonics.id, widener?.id),
            )
        }

        val orbit8 = active.firstOrNull { it.type == EffectType.ORBIT_8D }
        val orbit4 = active.firstOrNull { it.type == EffectType.ORBIT_4D }
        if (orbit8 != null && orbit4 != null && spatialSum > 1f) {
            out += Conflict(
                "MOTION_CONFLICT", Conflict.Severity.INFO,
                "Deux trajectoires concurrentes",
                "4D Motion et 8D Orbit tournent en parallèle : le mouvement peut devenir confus si leur somme dépasse 1.0.",
                "Baissez l'intensité de 4D Motion à 30 % ou moins.",
                listOf(orbit8.id, orbit4.id),
            )
        }
        return out
    }

    /**
     * Deterministic fix for a reported conflict. Only called on explicit user
     * action ("Appliquer la correction"); returns a new list and never mutates
     * the input.
     */
    fun applyFix(layers: List<LayerConfig>, conflict: Conflict): List<LayerConfig> {
        val ids = conflict.layerIds.toSet()
        return when {
            conflict.code == "SPATIAL_LIMIT" -> layers.map { if (it.id in ids) it.copy(enabled = false) else it }
            conflict.code == "SPATIAL_STACK" -> {
                val total = layers.filter { it.enabled && it.type.isSpatialStage }.sumOf { it.mix.toDouble() }.toFloat()
                if (total <= 0f) layers else {
                    val f = 1f / total
                    layers.map { if (it.enabled && it.type.isSpatialStage) it.copy(mix = (it.mix * f).coerceIn(0f, 1f)) else it }
                }
            }
            conflict.code.startsWith("DUPLICATE_") -> {
                var kept = false
                val sorted = layers.filter { it.id in ids }.sortedByDescending { it.mix }
                val keepId = sorted.firstOrNull()?.id
                layers.map { l ->
                    if (l.id in ids && l.id != keepId) l.copy(enabled = false) else if (l.id == keepId && !kept) { kept = true; l } else l
                }
            }
            conflict.code == "REVERB_HIGH" -> layers.map { if (it.id in ids) it.copy(mix = 0.35f) else it }
            conflict.code == "PHASE_RISK" -> layers.map {
                when {
                    it.id in ids && it.type == EffectType.STEREO_WIDENING -> it.copy(
                        params = it.params + ("width" to minOf(it.param("width", 1.5f), 1.5f)) + ("protectMono" to 1f)
                    )
                    else -> it
                }
            }
            conflict.code == "MONO_UNPROTECTED" -> layers.map {
                if (it.id in ids) it.copy(params = it.params + ("protectMono" to 1f) + ("bassMono" to maxOf(it.param("bassMono", 140f), 140f))) else it
            }
            conflict.code == "DYNAMICS_STACK" -> {
                // Keep the first strong dynamics layer, soften the others.
                val strong = layers.filter { it.id in ids && it.enabled && it.mix > 0.001f }
                val keep = strong.firstOrNull { it.type == EffectType.COMPRESSOR } ?: strong.firstOrNull { it.type == EffectType.NIGHT_MODE }
                layers.map { l ->
                    if (l.id in ids && l.id != keep?.id && l.enabled) {
                        if (l.type == EffectType.LOUDNESS_BALANCE) l.copy(mix = 0.25f)
                        else if (l.type == EffectType.COMPRESSOR) l.copy(params = l.params + ("makeup" to 0f))
                        else l.copy(mix = 0.35f)
                    } else l
                }
            }
            conflict.code == "GAIN_STACK" -> layers.map { if (it.id in ids) it.copy(gainDb = 0f) else it }
            conflict.code == "BASS_CLIP_RISK" -> layers.map {
                when {
                    it.id in ids && it.type == EffectType.BASS_ENHANCE -> it.copy(params = it.params + ("boost" to 6f))
                    it.id in ids && it.type == EffectType.LOUDNESS_BALANCE -> it.copy(params = it.params + ("maxBoost" to 4f))
                    else -> it
                }
            }
            conflict.code == "AMBISONICS_PHASE" -> layers.map {
                if (it.id in ids && it.type == EffectType.STEREO_WIDENING) it.copy(enabled = false) else it
            }
            conflict.code == "MOTION_CONFLICT" -> layers.map {
                if (it.id in ids && it.type == EffectType.ORBIT_4D) it.copy(mix = minOf(it.mix, 0.3f)) else it
            }
            else -> layers
        }
    }
}
