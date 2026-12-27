package com.sonicsphere.core.modes

import com.sonicsphere.core.engine.EffectSpecs
import com.sonicsphere.core.engine.EffectType
import com.sonicsphere.core.engine.EngineParams
import com.sonicsphere.core.engine.LayerConfig
import com.sonicsphere.core.engine.OutputRoute
import kotlin.math.PI

/** Identifier of every static sound mode in the catalogue (MIX and SMART are automation modes). */
enum class ModeId {
    ORIGINAL, SPATIAL_3D, MOTION_4D, ORBIT_8D, MULTILAYER_16D, IMMERSIVE_360,
    BINAURAL, AMBISONICS,
    EQUALIZER, BASS, ADAPTIVE_BASS, TREBLE, VOCAL, DIALOGUE, COMPRESSOR, LIMITER, LOUDNESS, CROSSFEED, WIDENING,
    REVERB, CONCERT, CINEMA, GAMING, HORIZON, AMBIENT, FOCUS, NIGHT, HEADPHONE_ADAPT, ADAPTIVE, CUSTOM,
    MUSIC, INSTRUMENTAL,
}

enum class ModeCategory(val label: String) {
    CORE("Origine"),
    SPATIAL("Spatial"),
    TONE("Tonalité & dynamique"),
    DYNAMICS("Dynamique"),
    SPACE("Espace & ambiance"),
    ADAPTIVE("Adaptatif & libre"),
}

/**
 * Full definition of one sound mode. Every mode is a preset of real DSP layers
 * from [EffectType]; none of them is a cosmetic variation.
 */
data class ModeSpec(
    val id: ModeId,
    val name: String,
    val category: ModeCategory,
    val tagline: String,
    val description: String,
    val howItWorks: String,
    val limits: String,
    val layers: List<LayerConfig>,
    val bypass: Boolean = false,
    val disclaimer: String? = null,
) {
    /** V0.8 family from the product specification (Spatial, Immersion, Ambient / Space, Music…). */
    val family: ModeFamily get() = ModeMeta.family(id)
    /** 1..24 when this mode is one of the 24 modes required by the V0.8 specification. */
    val guideNumber: Int? get() = ModeMeta.guideNumber(id)
    val useCases: String get() = ModeMeta.info(id).useCases
    val voiceHandling: String get() = ModeMeta.info(id).voiceHandling
    val dynamicBehavior: String get() = ModeMeta.info(id).dynamicBehavior
}

/**
 * The Sonic Sphere static mode catalogue (32 modes: the 24 modes required by the V0.8
 * specification plus 8 complementary tools kept for continuity). SMART Balanced and SMART
 * Immersive are the two intelligence modes (see [ModeMeta.intelligence]).
 *
 * 3D, 4D, 8D and 16D are creative profile names. They do not describe physical
 * dimensions or a standardised format.
 */
object Modes {

    private fun layer(
        id: String,
        type: EffectType,
        mix: Float = 1f,
        gainDb: Float = 0f,
        vararg params: Pair<String, Float>,
    ): LayerConfig = LayerConfig(id = id, type = type, enabled = true, mix = mix, gainDb = gainDb, params = params.toMap())

    private val LIMITER_DEFAULT = layer("limiter_safety", EffectType.LIMITER, 1f, 0f, "ceiling" to 0.97f, "release" to 140f)

    val all: List<ModeSpec> = listOf(
        ModeSpec(
            id = ModeId.ORIGINAL, name = "Stereo Reference", category = ModeCategory.CORE,
            tagline = "Référence A/B, aucun traitement.",
            description = "Désactive tous les traitements Sonic Sphere et renvoie le signal d'origine.",
            howItWorks = "Le moteur court-circuite complètement le graphe DSP : la sortie est une copie du signal d'entrée, sans latence ajoutée.",
            limits = "Aucun. C'est la référence de comparaison.",
            layers = emptyList(), bypass = true,
        ),
        ModeSpec(
            id = ModeId.SPATIAL_3D, name = "3D Spatial", category = ModeCategory.SPATIAL,
            tagline = "Largeur, placement et profondeur statiques.",
            description = "Ouvre l'image stéréo avec un placement gauche/droite réglable (via MIX/CUSTOM), une profondeur virtuelle douce, un rendu binaural léger et un crossfeed contrôlé.",
            howItWorks = "Placement statique centré (focus 0 : aucun décalage vers une oreille, réglable via MIX/CUSTOM) sans aucun mouvement : étage d'enveloppement symétrique (largeur, air, réflexions douces), réverbération courte discrète (10 %), puis panneur stéréo à puissance constante borné. Panneur stéréo à puissance constante borné : l'oreille opposée conserve toujours au moins ~28 % du centre (jamais de canal coupé) et la composante latérale d'origine est conservée à 75 %. ITD ≤ 0,45 ms, ombre de tête douce (passe-bas 18 → 6 kHz au maximum), atténuation de distance ≤ 4,5 dB, puis crossfeed casque discret.",
            limits = "Rendu binaural léger (HRTF-lite paramétrique), pas un jeu de mesures HRTF. La profondeur est simulée par une légère atténuation et un adoucissement des aigus, pas par une vraie synthèse de champ. Sortie stéréo uniquement.",
            layers = listOf(
                layer("spatial_3d", EffectType.SPATIAL_3D, 0.6f, 0f, "focus" to 0f, "width" to 0.6f, "depth" to 0.25f, "elevation" to 0f, "hrtf" to 0.45f, "stereoKeep" to 0.75f),
                // v0.18: the old right focus (0.25) was the only audible spatial cue of this preset.
                // A centred, symmetric enveloping stage restores the intended width/depth without bias.
                layer("immersive_3d", EffectType.IMMERSIVE, 0.65f, 0f, "width" to 0.65f, "air" to 0.5f, "reflections" to 0.5f),
                layer("reverb_3d", EffectType.REVERB, 0.10f, 0f, "room" to 0.60f, "damping" to 0.55f, "width" to 1f, "preDelay" to 24f),
                layer("cross_3d", EffectType.CROSSFEED, 0.25f, 0f, "level" to 0.3f),
            ),
        ),
        ModeSpec(
            id = ModeId.MOTION_4D, name = "4D Motion", category = ModeCategory.SPATIAL,
            tagline = "La source se déplace lentement autour de vous.",
            description = "Mouvement temporel contrôlé : rotation, trajectoire, vitesse, profondeur avant/arrière et élévation simulée.",
            howItWorks = "Trajectoire orbitale lente (0,11 Hz par défaut, rayon 70 %) : panoramique mobile borné (l'oreille opposée n'est jamais coupée), ITD et ombre de tête douces, distance modulée légèrement (≤ 4,5 dB), composante latérale conservée à 70 %, léger envoi d'ambiance.",
            limits = "Le mouvement est appliqué au mix stéréo entier : les instruments ne sont pas séparés. Sortie binaurale stéréo, pas multicanale.",
            layers = listOf(
                layer("motion_4d", EffectType.ORBIT_4D, 1f, 0f, "speed" to 0.11f, "radius" to 0.7f, "depth" to 0.3f, "elevation" to 0.2f, "distance" to 0.3f, "hrtf" to 0.55f, "stereoKeep" to 0.72f, "wobble" to 0.1f),
                layer("space_4d", EffectType.HAAS_SPACE, 0.12f, 0f, "delay" to 15f, "mix" to 0.15f),
                LIMITER_DEFAULT.copy(id = "limiter_4d"),
            ),
        ),
        ModeSpec(
            id = ModeId.ORBIT_8D, name = "8D Orbit", category = ModeCategory.SPATIAL,
            tagline = "Orbite prononcée autour de l'auditeur.",
            description = "Mouvement plus marqué, trajectoire complète, variation de profondeur et synchronisation rythmique facultative.",
            howItWorks = "Orbite à 0,18 Hz (rayon 100 %) avec profondeur modulée douce, élévation légère, composante latérale conservée à 70 %, réverbération courte discrète (10 %, amortie) et synchronisation rythmique optionnelle sur les pulsations détectées. Aucun canal n'est coupé et le niveau reste stable grâce au panneau à puissance constante borné.",
            limits = "La synchronisation rythmique dépend de l'estimation de tempo de l'analyseur ; sans tempo fiable, elle reste inactive. Sortie binaurale stéréo, pas 8 canaux physiques.",
            layers = listOf(
                layer("orbit_8d", EffectType.ORBIT_8D, 1f, 0f, "speed" to 0.18f, "radius" to 1f, "depth" to 0.4f, "elevation" to 0.25f, "distance" to 0.3f, "hrtf" to 0.65f, "stereoKeep" to 0.7f, "wobble" to 0.15f, "rhythm" to 0.25f),
                layer("reverb_8d", EffectType.REVERB, 0.1f, 0f, "room" to 0.7f, "damping" to 0.5f, "width" to 1f, "preDelay" to 35f),
                layer("cross_8d", EffectType.CROSSFEED, 0.15f, 0f, "level" to 0.2f),
            ),
        ),
        ModeSpec(
            id = ModeId.MULTILAYER_16D, name = "16D Multilayer", category = ModeCategory.SPATIAL,
            tagline = "Quatre trajectoires simultanées, vitesses et profondeurs différentes.",
            description = "Rendu multicouche : plusieurs sources virtuelles tournent à des vitesses, phases et profondeurs distinctes autour de l'auditeur.",
            howItWorks = "Quatre couches spatiales indépendantes (0,07 / 0,13 / 0,21 / 0,31 Hz ; mix 30/25/18/14 %) mélangées en parallèle, chacune avec panneau borné, ITD, ombre de tête douce et 70 % de la composante latérale conservée, plus une réverbération courte discrète (8 %).",
            limits = "« 16D » est un nom de profil créatif : il n'y a pas seize dimensions physiques, mais quatre couches spatiales réelles en sortie stéréo. Coût CPU plus élevé que 4D/8D.",
            layers = listOf(
                layer("layer16_a", EffectType.LAYER_16D, 0.32f, 0f, "speed" to 0.07f, "radius" to 0.9f, "depth" to 0.25f, "elevation" to 0.4f, "distance" to 0.3f, "hrtf" to 0.6f, "stereoKeep" to 0.7f, "phase" to 0f, "wobble" to 0.08f),
                layer("layer16_b", EffectType.LAYER_16D, 0.25f, 0f, "speed" to 0.13f, "radius" to 1f, "depth" to 0.35f, "elevation" to 0.25f, "distance" to 0.32f, "hrtf" to 0.6f, "stereoKeep" to 0.7f, "phase" to 0.25f, "wobble" to 0.12f),
                layer("layer16_c", EffectType.LAYER_16D, 0.18f, 0f, "speed" to 0.21f, "radius" to 0.75f, "depth" to 0.45f, "elevation" to 0.45f, "distance" to 0.35f, "hrtf" to 0.55f, "stereoKeep" to 0.7f, "phase" to 0.5f, "wobble" to 0.3f),
                layer("layer16_d", EffectType.LAYER_16D, 0.16f, 0f, "speed" to 0.31f, "radius" to 1f, "depth" to 0.2f, "elevation" to 0.15f, "distance" to 0.28f, "hrtf" to 0.55f, "stereoKeep" to 0.7f, "phase" to 0.75f, "wobble" to 0.25f),
                layer("reverb_16d", EffectType.REVERB, 0.08f, 0f, "room" to 0.72f, "damping" to 0.5f, "width" to 1f, "preDelay" to 30f),
            ),
        ),
        ModeSpec(
            id = ModeId.IMMERSIVE_360, name = "360° Immersive (Atmos-inspired)", category = ModeCategory.SPATIAL,
            tagline = "Champ large et enveloppant, graves centrés.",
            description = "Profil immersif indépendant : largeur contrôlée par bandes, air dans les aigus et réflexions précoces pour une sensation d'espace.",
            howItWorks = "Séparation 3 bandes : graves (< 220 Hz) laissés au centre, médiums élargis (×1,24), aigus élargis (×1,47) avec lift plafonné à +2,4 dB, compensation de gain sur les composantes latérales/air uniquement (le centre reste intact), réflexions précoces amorties et asymétriques (12,5 ms à gauche, 21,3 ms à droite, sans copie hors phase du centre) et réverbération très discrète (6 %). L'intensité globale règle le taux d'effet de 0 à 100 % ; le limiteur final garde le plafond.",
            limits = "Profil NON certifié Dolby et sans affiliation avec Dolby Laboratories. Ne décode aucun flux Dolby Atmos et ne sépare aucun objet sonore : il traite le mix stéréo disponible.",
            disclaimer = "Profil indépendant « Atmos-inspired », non certifié Dolby. Aucun décodage Dolby Atmos.",
            layers = listOf(
                layer("immersive_360", EffectType.IMMERSIVE, 1f, 0f, "width" to 0.85f, "air" to 0.45f, "reflections" to 0.4f),
                layer("cross_immersive", EffectType.CROSSFEED, 0.08f, 0f, "level" to 0.2f),
                layer("reverb_immersive", EffectType.REVERB, 0.06f, 0f, "room" to 0.74f, "damping" to 0.5f, "width" to 1f, "preDelay" to 24f),
            ),
        ),
        ModeSpec(
            id = ModeId.BINAURAL, name = "Binaural / Headphone 3D", category = ModeCategory.SPATIAL,
            tagline = "Rendu binaural au casque, largeur et distance réglables.",
            description = "Place une source virtuelle devant l'auditeur avec un maximum d'indices binauriaux et une distance réglable.",
            howItWorks = "Pan centre, ITD jusqu'à 0,45 ms, ombre de tête pleine (passe-bas 18 → 6 kHz sur l'oreille opposée), absorption dans l'air douce selon la distance (7,5–18 kHz), 72 % de la composante latérale conservée, élévation réglable et réverbération très discrète (8 %).",
            limits = "HRTF-lite paramétrique générique sans jeu de mesures : la localisation avant/arrière reste imparfaite et dépend de la morphologie de l'auditeur.",
            layers = listOf(
                layer("binaural", EffectType.BINAURAL, 1f, 0f, "hrtf" to 1f, "width" to 0.72f, "stereoKeep" to 0.72f, "distance" to 0.3f, "elevation" to 0f, "focus" to 0f),
                layer("reverb_bin", EffectType.REVERB, 0.08f, 0f, "room" to 0.68f, "damping" to 0.5f, "width" to 1f, "preDelay" to 18f),
            ),
        ),
        ModeSpec(
            id = ModeId.AMBISONICS, name = "Ambisonics FOA", category = ModeCategory.SPATIAL,
            tagline = "Encodage/décodage Ambisonics du premier ordre (B-format W/X/Y).",
            description = "Encode le stéréo en Ambisonics d'ordre 1, fait tourner le champ autour de l'auditeur et le décode vers deux enceintes virtuelles rendues en binaural.",
            howItWorks = "Encodage FOA (deux ondes planes à ±45°), rotation matricielle autour de l'axe vertical, décodage première order vers deux enceintes virtuelles (ouverture réglable) rendues par le panneur binaural.",
            limits = "Ordre 1, 2D (W/X/Y, pas de Z). Sortie stéréo uniquement. Pas de lecture de fichiers AmbiX ni de décodage de contenu multicanal.",
            layers = listOf(
                layer("ambisonics", EffectType.AMBISONICS, 1f, 0f, "rotationSpeed" to 0.05f, "speakerAngle" to 1.1f, "binaural" to 1f),
                layer("reverb_ambi", EffectType.REVERB, 0.12f, 0f, "room" to 0.72f, "damping" to 0.4f, "width" to 1f, "preDelay" to 20f),
            ),
        ),
        ModeSpec(
            id = ModeId.EQUALIZER, name = "Graphic EQ", category = ModeCategory.TONE,
            tagline = "Égaliseur graphique 10 bandes, ±12 dB.",
            description = "Courbe de référence douce avec accents sur les extrêmes, entièrement réglable bande par bande.",
            howItWorks = "Dix biquads en cascade : shelf basse à 31 Hz, cloches de 62 Hz à 8 kHz (Q 1,4), shelf aigu à 16 kHz.",
            limits = "Les bandes sont fixes (31 Hz à 16 kHz). EQ paramétrique libre : les bandes sont réglables en gain uniquement.",
            layers = listOf(
                layer(
                    "eq_graphic", EffectType.CUSTOM_EQ, 1f, 0f,
                    "band0" to 1.5f, "band1" to 1.5f, "band2" to 0.5f, "band3" to 0f, "band4" to 0f,
                    "band5" to 0f, "band6" to 0.5f, "band7" to 1f, "band8" to 1.5f, "band9" to 2f,
                ),
            ),
        ),
        ModeSpec(
            id = ModeId.BASS, name = "Bass Enhancement", category = ModeCategory.TONE,
            tagline = "Basses plus présentes, sans clipping.",
            description = "Renfort des basses contrôlé et génération d'harmoniques pour les petits haut-parleurs.",
            howItWorks = "Shelf +5,5 dB à 90 Hz (max +9 dB) et génération d'harmoniques par saturation douce du canal basse (< 120 Hz), filtrées au-dessus de 75 Hz. Le limiteur global reste actif.",
            limits = "Ne crée pas de sous-basses absentes : les harmoniques améliorent la perception sur petits haut-parleurs, pas la réponse physique sous 50 Hz.",
            layers = listOf(
                layer("bass", EffectType.BASS_ENHANCE, 1f, 0f, "boost" to 5.5f, "harmonics" to 0.35f),
                LIMITER_DEFAULT.copy(id = "limiter_bass"),
            ),
        ),
        ModeSpec(
            id = ModeId.ADAPTIVE_BASS, name = "Adaptive Bass", category = ModeCategory.TONE,
            tagline = "Basses ajustées au contenu, sans excès.",
            description = "Renfort des basses qui s'adapte en continu : il augmente quand le contenu manque de graves et s'efface quand les basses sont déjà dominantes.",
            howItWorks = "La part d'énergie sous 120 Hz est mesurée en continu et comparée à la part visée (35 % par défaut). Si les basses sont faibles, un shelf basse à 90 Hz monte progressivement (jusqu'à +6 dB, attaque 0,4 s) ; si elles sont déjà fortes, le renfort revient vers 0 dB (relâchement 0,8 s). Le limiteur global reste actif.",
            limits = "Ne crée pas de sous-basses absentes : sur un signal sans composante basse, le shelf n'a rien à amplifier. Le réglage est intentionnellement lent (0,4–0,8 s) : il lisse les morceaux, il ne suit pas les transitoires.",
            layers = listOf(
                layer("adaptive_bass", EffectType.ADAPTIVE_BASS, 1f, 0f, "maxBoost" to 6f, "target" to 0.35f),
                LIMITER_DEFAULT.copy(id = "limiter_adaptive_bass"),
            ),
        ),
        ModeSpec(
            id = ModeId.TREBLE, name = "Treble / Detail", category = ModeCategory.TONE,
            tagline = "Aigus et présence plus lisibles.",
            description = "Souligne les aigus et la zone de présence sans inventer d'information absente.",
            howItWorks = "Cloche de présence +2 dB à 3,5 kHz et shelf aigu +3,5 dB à 8,5 kHz (bornes : +6 et +8 dB).",
            limits = "Un enregistrement mat ou compressé reste mat : aucun décodeur ne peut recréer des aigus perdus.",
            layers = listOf(
                layer("treble", EffectType.TREBLE_DETAIL, 1f, 0f, "air" to 3.5f, "presence" to 2f),
            ),
        ),
        ModeSpec(
            id = ModeId.VOCAL, name = "Vocal Clarity", category = ModeCategory.TONE,
            tagline = "Voix plus lisibles, sans dureté.",
            description = "EQ ciblée voix : présence à 2,8 kHz, chaleur contrôlée et réduction de l'agressivité à 6,5 kHz.",
            howItWorks = "Cloche +3,5 dB à 2,8 kHz, cloche douce +0,8 dB à 250 Hz, cloche −2,7 dB à 6,5 kHz (selon le réglage anti-agressivité).",
            limits = "Fonctionne mieux sur de la voix déjà présente dans le mix ; ne sépare pas la voix des instruments.",
            layers = listOf(
                layer("vocal", EffectType.VOCAL_CLARITY, 1f, 0f, "presence" to 3.5f, "warmth" to 1f, "deharsh" to 0.6f),
            ),
        ),
        ModeSpec(
            id = ModeId.DIALOGUE, name = "Dialogue / Podcast", category = ModeCategory.TONE,
            tagline = "Intelligibilité prioritaire, voix stable.",
            description = "Rend la parole plus claire : présence 2–4 kHz, basses allégées, compression douce et spatialisation discrète.",
            howItWorks = "EQ dialogue (présence +2,8 dB à 2 kHz et +2,1 dB à 4 kHz, basses −2,1 dB, aigus +1,4 dB), compresseur 2,5:1 à seuil −22 dB et placement stéréo discret.",
            limits = "La compression douce réduit les écarts ; sur une voix déjà très compressée, l'effet reste limité.",
            layers = listOf(
                layer("dialogue", EffectType.DIALOGUE, 1f, 0f, "intelligibility" to 0.7f, "warmth" to 0.3f),
                layer("comp_dialogue", EffectType.COMPRESSOR, 0.55f, 0f, "threshold" to -22f, "ratio" to 2.5f, "attack" to 12f, "release" to 180f, "knee" to 8f, "makeup" to 1.5f),
                layer("space_dialogue", EffectType.SPATIAL_3D, 0.22f, 0f, "focus" to 0f, "width" to 0.3f, "depth" to 0.1f, "elevation" to 0f, "hrtf" to 0.3f, "stereoKeep" to 0.35f),
            ),
        ),
        ModeSpec(
            id = ModeId.COMPRESSOR, name = "Compressor / Dynamic Range", category = ModeCategory.DYNAMICS,
            tagline = "Écarts dynamiques maîtrisés.",
            description = "Compresseur stéréo lié complet : seuil, ratio, attaque, relâchement, knee et compensation.",
            howItWorks = "Détecteur de crête stéréo lié, loi à knee doux (6 dB), attaque 12 ms, relâchement 180 ms, ratio 4:1, seuil −20 dB, compensation +3 dB.",
            limits = "Une compression trop forte peut pomper ; la compensation est bornée à +12 dB et le limiteur global protège la sortie.",
            layers = listOf(
                layer("compressor", EffectType.COMPRESSOR, 1f, 0f, "threshold" to -20f, "ratio" to 4f, "attack" to 12f, "release" to 180f, "knee" to 6f, "makeup" to 3f),
            ),
        ),
        ModeSpec(
            id = ModeId.LIMITER, name = "Peak Guard", category = ModeCategory.DYNAMICS,
            tagline = "Protection des crêtes, plafond réglable.",
            description = "Limiteur à préécoute avec plafond réglable (89 % par défaut) et relâchement court.",
            howItWorks = "Détecteur de crête avec préécoute de 64 échantillons, rampe de gain sur la fenêtre de préécoute, maintien puis relâchement exponentiel, écrêtage de sécurité au plafond.",
            limits = "Un limiteur ne restaure pas un signal déjà écrêté à la source ; le plafond est borné à 98 %.",
            layers = listOf(
                layer("limiter", EffectType.LIMITER, 1f, 0f, "ceiling" to 0.89f, "release" to 120f),
            ),
        ),
        ModeSpec(
            id = ModeId.LOUDNESS, name = "Loudness Balance", category = ModeCategory.DYNAMICS,
            tagline = "Niveau perçu plus régulier, sans toucher au volume.",
            description = "Régule lentement le niveau pour compenser les passages trop faibles ou trop forts.",
            howItWorks = "Mesure RMS lissée (300 ms), cible −19 dBFS, gain borné de −12 à +6 dB, vitesse 0,9 s, gelé sous le seuil de silence.",
            limits = "Ne modifie jamais le volume matériel de l'appareil et n'augmente pas le gain de plus de 6 dB.",
            layers = listOf(
                layer("loudness", EffectType.LOUDNESS_BALANCE, 1f, 0f, "target" to -19f, "maxBoost" to 6f),
            ),
        ),
        ModeSpec(
            id = ModeId.CROSSFEED, name = "Crossfeed", category = ModeCategory.TONE,
            tagline = "Écoute casque moins séparée.",
            description = "Mélange une copie retardée et filtrée de chaque canal vers l'oreille opposée.",
            howItWorks = "Retard de 0,32 ms, filtre passe-bas 0,8–1,2 kHz sur le canal croisé, niveau réglable (45 % par défaut).",
            limits = "Conçu pour le casque ; sur haut-parleurs, l'effet est inutile voire néfaste.",
            layers = listOf(
                layer("crossfeed", EffectType.CROSSFEED, 1f, 0f, "level" to 0.55f),
            ),
        ),
        ModeSpec(
            id = ModeId.WIDENING, name = "Stereo Widening", category = ModeCategory.TONE,
            tagline = "Image stéréo élargie, compatible mono.",
            description = "Élargit le canal latéral tout en gardant les graves au centre et en surveillant la corrélation.",
            howItWorks = "Traitement mid/side : côté multiplié par 1,6 (max 2,5), graves du côté coupés sous 150 Hz, réduction automatique de l'élargissement si la corrélation L/R descend sous 0,65.",
            limits = "Sur un signal déjà très large ou hors phase, la protection mono limite l'effet.",
            layers = listOf(
                layer("widening", EffectType.STEREO_WIDENING, 1f, 0f, "width" to 1.6f, "bassMono" to 150f, "protectMono" to 1f),
            ),
        ),
        ModeSpec(
            id = ModeId.REVERB, name = "Reverb / Room", category = ModeCategory.SPACE,
            tagline = "Simulation d'espace ajoutée, maîtrisée.",
            description = "Réverbération algorithmique désactivable avec taille de salle, amortissement, largeur et pré-délai.",
            howItWorks = "8 filtres comb amortis en parallèle + 4 filtres allpass en série par canal (structure Freeverb, ré-implémentée en Kotlin), pré-délai 18 ms, 35 % d'envoi.",
            limits = "Ce n'est pas une réverbération à convolution : pas de réponse impulsionnelle mesurée.",
            layers = listOf(
                layer("reverb", EffectType.REVERB, 0.35f, 0f, "room" to 0.72f, "damping" to 0.38f, "width" to 1f, "preDelay" to 18f),
            ),
        ),
        ModeSpec(
            id = ModeId.CONCERT, name = "Concert / Live", category = ModeCategory.SPACE,
            tagline = "Rendu ample et vivant, comme en salle.",
            description = "Ambiance de salle modérée, scène légèrement élargie et présence vocale.",
            howItWorks = "Spatialisation 3D douce (55 %), réverbération de salle (22 %, pré-délai 28 ms), élargissement stéréo léger et une touche de clarté vocale.",
            limits = "Ajoute de la réverbération : à éviter sur des sources déjà très réverbérées.",
            layers = listOf(
                layer("spatial_concert", EffectType.SPATIAL_3D, 0.55f, 0f, "focus" to 0f, "width" to 0.7f, "depth" to 0.35f, "elevation" to 0f, "hrtf" to 0.35f, "stereoKeep" to 0.55f),
                layer("reverb_concert", EffectType.REVERB, 0.22f, 0f, "room" to 0.78f, "damping" to 0.3f, "width" to 1f, "preDelay" to 28f),
                layer("widen_concert", EffectType.STEREO_WIDENING, 0.35f, 0f, "width" to 1.35f, "bassMono" to 150f, "protectMono" to 1f),
                layer("vocal_concert", EffectType.VOCAL_CLARITY, 0.25f, 0f, "presence" to 1.5f, "warmth" to 0f, "deharsh" to 0f),
            ),
        ),
        ModeSpec(
            id = ModeId.CINEMA, name = "Cinema", category = ModeCategory.SPACE,
            tagline = "Films et vidéos : dialogue clair, scène large.",
            description = "Rendu orienté films : dialogue intelligible, champ large et profond, dynamique contrôlée.",
            howItWorks = "Spatialisation 3D (60 %) + champ immersif (35 %), EQ dialogue (50 %), compresseur 3:1 à seuil −24 dB et réverbération de pièce courte.",
            limits = "Sur une bande-son multicanale ou un flux codé, seul le mix stéréo accessible est traité.",
            layers = listOf(
                layer("spatial_cinema", EffectType.SPATIAL_3D, 0.6f, 0f, "focus" to 0f, "width" to 0.8f, "depth" to 0.3f, "elevation" to 0f, "hrtf" to 0.5f, "stereoKeep" to 0.45f),
                layer("immersive_cinema", EffectType.IMMERSIVE, 0.35f, 0f, "width" to 0.6f, "air" to 0.5f, "reflections" to 0.55f),
                layer("dialogue_cinema", EffectType.DIALOGUE, 0.5f, 0f, "intelligibility" to 0.6f, "warmth" to 0.2f),
                layer("comp_cinema", EffectType.COMPRESSOR, 0.5f, 0f, "threshold" to -24f, "ratio" to 3f, "attack" to 18f, "release" to 220f, "knee" to 8f, "makeup" to 2f),
                layer("reverb_cinema", EffectType.REVERB, 0.16f, 0f, "room" to 0.72f, "damping" to 0.5f, "width" to 1f, "preDelay" to 22f),
            ),
        ),
        ModeSpec(
            id = ModeId.GAMING, name = "Gaming", category = ModeCategory.SPACE,
            tagline = "Repères directionnels et détails de jeu.",
            description = "Orientation des sons dans l'espace, lisibilité des pas et des détails, sans réverbération qui brouille les repères.",
            howItWorks = "Rendu binaural (ITD + ombre de tête, effet 90 %) pour placer les sons autour de la tête, présence à 3,5 kHz (couche Treble à 50 %) pour les pas et les rechargements, compresseur doux 2,5:1 à seuil −24 dB (attaque 8 ms) pour remonter les sons discrets, crossfeed discret pour garder la direction. Aucune réverbération.",
            limits = "HRTF-lite générique sans jeu de mesures : la localisation avant/arrière reste imparfaite et dépend de la morphologie. L'application traite le mix stéréo du jeu, pas les objets 3D d'un moteur de jeu. Les sons surround ne sont pas décodés comme des canaux séparés.",
            layers = listOf(
                layer("game_binaural", EffectType.BINAURAL, 0.75f, 0f, "hrtf" to 0.9f, "width" to 0.45f, "distance" to 0.12f, "elevation" to 0f, "focus" to 0f),
                layer("game_detail", EffectType.TREBLE_DETAIL, 0.5f, 0f, "air" to 2f, "presence" to 4f),
                layer("game_comp", EffectType.COMPRESSOR, 0.45f, 0f, "threshold" to -24f, "ratio" to 2.5f, "attack" to 8f, "release" to 140f, "knee" to 8f, "makeup" to 1.5f),
                layer("game_cross", EffectType.CROSSFEED, 0.2f, 0f, "level" to 0.2f),
            ),
        ),
        ModeSpec(
            id = ModeId.HORIZON, name = "Horizon", category = ModeCategory.SPACE,
            tagline = "Paysage lointain : distance, air et douceur.",
            description = "Comme un son entendu depuis une plage ou une clairière : plus lointain, plus doux dans les aigus, large sans être artificiel.",
            howItWorks = "Distance binaurale légère (absorption dans l'air et atténuation, 55 %), réverbération courte très amortie dans les aigus (16 %, pré-délai 42 ms), diffusion Haas discrète (10 %) et crossfeed pour garder la voix lisible.",
            limits = "Effet psychoacoustique sur un mix stéréo : aucune séparation de sources et aucune simulation physiquement exacte d'un lieu. La voix reste centrale et intelligible par construction (pas de modulation).",
            layers = listOf(
                layer("distance_horizon", EffectType.BINAURAL, 0.55f, -1f, "hrtf" to 0.4f, "width" to 0.72f, "stereoKeep" to 0.8f, "distance" to 0.55f, "elevation" to 0.04f, "focus" to 0f),
                layer("air_horizon", EffectType.HAAS_SPACE, 0.1f, 0f, "delay" to 24f, "mix" to 0.12f),
                layer("reverb_horizon", EffectType.REVERB, 0.16f, 0f, "room" to 0.7f, "damping" to 0.72f, "width" to 0.85f, "preDelay" to 42f),
                layer("cross_horizon", EffectType.CROSSFEED, 0.2f, 0f, "level" to 0.25f),
            ),
        ),
        ModeSpec(
            id = ModeId.AMBIENT, name = "Ambient / Enveloppant", category = ModeCategory.SPACE,
            tagline = "Le son remplit l'espace autour de vous, sans rotation.",
            description = "Atmosphère enveloppante : largeur et profondeur équilibrées, position stable, aucune rotation artificielle permanente.",
            howItWorks = "Champ immersif à largeur contrôlée par bandes (60 %), spatialisation 3D statique discrète (35 %, largeur 45 %, profondeur 20 %) et réverbération naturelle limitée (16 %, pré-délai 30 ms). Aucun LFO de position.",
            limits = "La réverbération reste un ajout synthétique discret ; l'enveloppement repose sur le mix stéréo existant.",
            layers = listOf(
                layer("immersive_ambient", EffectType.IMMERSIVE, 0.6f, 0f, "width" to 0.72f, "air" to 0.35f, "reflections" to 0.42f),
                layer("spatial_ambient", EffectType.SPATIAL_3D, 0.35f, 0f, "focus" to 0f, "width" to 0.45f, "depth" to 0.2f, "elevation" to 0.05f, "hrtf" to 0.3f, "stereoKeep" to 0.6f),
                layer("reverb_ambient", EffectType.REVERB, 0.16f, 0f, "room" to 0.74f, "damping" to 0.5f, "width" to 0.9f, "preDelay" to 30f),
            ),
        ),
        ModeSpec(
            id = ModeId.FOCUS, name = "Focus", category = ModeCategory.SPACE,
            tagline = "Voix stable au centre, accompagnement légèrement élargi.",
            description = "Priorité à l'intelligibilité et à la stabilité de la voix : le centre reste ancré, seuls les côtés sont spatialisés avec parcimonie.",
            howItWorks = "Approche mid/side : la composante médiane (centre, où se trouve le plus souvent la voix) reste quasi intacte, la composante latérale est élargie modérément (Immersive 35 %, largeur 32 %) ; spatialisation 3D à fort maintien stéréo (25 %), clarté vocale légère (40 %), compression douce et crossfeed.",
            limits = "Le signal PCM stéréo ne permet pas une séparation voix/instruments réelle : la voix est préservée par heuristique mid/side, sans prétendre l'isoler. Les voix très panoramisées ou les mixages monophoniques ne sont pas séparés.",
            layers = listOf(
                layer("immersive_focus", EffectType.IMMERSIVE, 0.35f, 0f, "width" to 0.32f, "air" to 0.2f, "reflections" to 0.25f),
                layer("spatial_focus", EffectType.SPATIAL_3D, 0.25f, 0f, "focus" to 0f, "width" to 0.18f, "depth" to 0.1f, "elevation" to 0f, "hrtf" to 0.15f, "stereoKeep" to 0.82f),
                layer("vocal_focus", EffectType.VOCAL_CLARITY, 0.4f, 0f, "presence" to 2f, "warmth" to 0.4f, "deharsh" to 0.35f),
                layer("comp_focus", EffectType.COMPRESSOR, 0.25f, 0f, "threshold" to -24f, "ratio" to 2f, "attack" to 25f, "release" to 250f, "knee" to 8f, "makeup" to 1f),
                layer("cross_focus", EffectType.CROSSFEED, 0.3f, 0f, "level" to 0.3f),
            ),
        ),
        ModeSpec(
            id = ModeId.NIGHT, name = "Night / Low-level", category = ModeCategory.SPACE,
            tagline = "Écoute nocturne : écarts réduits, plafond plus bas.",
            description = "Compresse les écarts pour entendre les dialogues sans monter le volume.",
            howItWorks = "Compression Night dédiée (seuil ≈ −29 dB, ratio ≈ 4:1), Loudness Balance limité à +5 dB, plafond du limiteur à 85 % et crossfeed discret.",
            limits = "Ne dépasse jamais +5 dB de renfort et ne modifie pas le volume du système.",
            layers = listOf(
                layer("night", EffectType.NIGHT_MODE, 1f, 0f, "amount" to 0.7f),
                layer("loud_night", EffectType.LOUDNESS_BALANCE, 0.45f, 0f, "target" to -22f, "maxBoost" to 5f),
                layer("limiter_night", EffectType.LIMITER, 1f, 0f, "ceiling" to 0.85f, "release" to 160f),
                layer("cross_night", EffectType.CROSSFEED, 0.25f, 0f, "level" to 0.3f),
            ),
        ),
        ModeSpec(
            id = ModeId.HEADPHONE_ADAPT, name = "Headphone Adapt", category = ModeCategory.ADAPTIVE,
            tagline = "Réglages adaptés au type de sortie détecté.",
            description = "Ajuste le rendu selon la sortie Android détectée (casque filaire, Bluetooth, USB, haut-parleur).",
            howItWorks = "Casque : binaural + crossfeed + léger élargissement. Haut-parleur : le crossfeed est retiré, le binaural devient une spatialisation douce et les basses sont renforcées (+3 dB).",
            limits = "Android ne donne pas le modèle exact du casque : la détection se limite au type de périphérique (et ne prétend pas identifier un modèle).",
            layers = listOf(
                layer("binaural_adapt", EffectType.BINAURAL, 0.6f, 0f, "hrtf" to 0.85f, "width" to 0.7f, "distance" to 0.25f, "elevation" to 0f, "focus" to 0f),
                layer("cross_adapt", EffectType.CROSSFEED, 0.45f, 0f, "level" to 0.35f),
                layer("widen_adapt", EffectType.STEREO_WIDENING, 0.3f, 0f, "width" to 1.3f, "bassMono" to 150f, "protectMono" to 1f),
                layer("comp_adapt", EffectType.COMPRESSOR, 0.25f, 0f, "threshold" to -22f, "ratio" to 2f, "attack" to 20f, "release" to 200f, "knee" to 8f, "makeup" to 1f),
            ),
        ),
        ModeSpec(
            id = ModeId.ADAPTIVE, name = "Adaptive Audio", category = ModeCategory.ADAPTIVE,
            tagline = "Les paramètres suivent l'énergie du signal.",
            description = "Ouvre doucement les passages calmes et se retire sur les passages denses, avec une spatialisation légère.",
            howItWorks = "Enveloppe rapide (25 ms) → renfort jusqu'à +5 dB quand le signal est sous 35 % de la pleine échelle, retour à 0 dB sur les passages forts ; spatialisation 3D douce à 35 %.",
            limits = "Adaptation interne au graphe (sans machine à états) ; pour une adaptation par analyse complète du contenu, utilisez SMART.",
            layers = listOf(
                layer("adaptive", EffectType.ADAPTIVE, 1f, 0f, "amount" to 0.6f, "maxBoost" to 5f),
                layer("spatial_adaptive", EffectType.SPATIAL_3D, 0.35f, 0f, "focus" to 0f, "width" to 0.7f, "depth" to 0.2f, "elevation" to 0f, "hrtf" to 0.4f, "stereoKeep" to 0.5f),
            ),
        ),
        ModeSpec(
            id = ModeId.MUSIC, name = "Music", category = ModeCategory.TONE,
            tagline = "Rendu musical équilibré, sans coloration forte.",
            description = "Réglage généraliste pour l'écoute musicale : légère présence et air, image stéréo tenue, niveau perçu plus régulier, sans réverbération ajoutée ni mouvement.",
            howItWorks = "EQ 10 bandes en courbe douce (+1 dB à 31/62 Hz, +0,5 dB à 1 kHz, +1 dB à 2 kHz, +0,75 dB à 4 kHz, +1,5 dB à 8 kHz, +1 dB à 16 kHz), élargissement stéréo contenu (25 %, largeur ×1,25, graves mono sous 150 Hz, protection mono), crossfeed discret (20 %, niveau 0,25) et Loudness Balance borné (cible −19 dBFS, renfort max +3 dB, 30 %). Le limiteur global reste actif.",
            limits = "N'est pas neutre : la courbe et l'élargissement modifient légèrement le timbre. Pour une référence stricte, utiliser Stereo Reference. Pas de correction pièce ni de profils de casque mesurés.",
            layers = listOf(
                layer("eq_music", EffectType.CUSTOM_EQ, 1f, 0f, "band0" to 1f, "band1" to 1f, "band2" to 0f, "band3" to 0f, "band4" to 0f, "band5" to 0.5f, "band6" to 1f, "band7" to 0.75f, "band8" to 1.5f, "band9" to 1f),
                layer("widen_music", EffectType.STEREO_WIDENING, 0.25f, 0f, "width" to 1.25f, "bassMono" to 150f, "protectMono" to 1f),
                layer("cross_music", EffectType.CROSSFEED, 0.2f, 0f, "level" to 0.25f),
                layer("loud_music", EffectType.LOUDNESS_BALANCE, 0.3f, 0f, "target" to -19f, "maxBoost" to 3f),
            ),
        ),
        ModeSpec(
            id = ModeId.INSTRUMENTAL, name = "Instrumental", category = ModeCategory.TONE,
            tagline = "Lisibilité et séparation des instruments, transitoires préservés.",
            description = "Met en avant la lecture des instruments d'un mix instrumental : nettoyage léger du bas-médium, présence mesurée, image stéréo élargie sans toucher aux graves, dynamique peu modifiée.",
            howItWorks = "EQ 10 bandes : −1,5 dB à 250 Hz, +1,5 dB à 2 kHz, +1,5 dB à 4 kHz, +1 dB à 8 kHz ; élargissement mid/side 45 % (largeur ×1,4, graves mono sous 140 Hz, protection de corrélation) ; compresseur transparent 1,8:1 (seuil −18 dB, attaque lente 30 ms pour laisser passer les transitoires, relâchement 250 ms, knee 8 dB, compensation 0 dB). Aucune réverbération, aucun boost vocal.",
            limits = "Pas de séparation de sources réelle : la lisibilité vient d'EQ, de largeur et d'une compression douce sur le mix stéréo. Sur un morceau avec voix, aucun traitement spécifique de la voix n'est appliqué.",
            layers = listOf(
                layer("eq_instrumental", EffectType.CUSTOM_EQ, 1f, 0f, "band0" to 0f, "band1" to 0f, "band2" to 0f, "band3" to -1.5f, "band4" to 0f, "band5" to 0f, "band6" to 1.5f, "band7" to 1.5f, "band8" to 1f, "band9" to 0f),
                layer("widen_instrumental", EffectType.STEREO_WIDENING, 0.45f, 0f, "width" to 1.4f, "bassMono" to 140f, "protectMono" to 1f),
                layer("comp_instrumental", EffectType.COMPRESSOR, 0.3f, 0f, "threshold" to -18f, "ratio" to 1.8f, "attack" to 30f, "release" to 250f, "knee" to 8f, "makeup" to 0f),
            ),
        ),
        ModeSpec(
            id = ModeId.CUSTOM, name = "Custom", category = ModeCategory.ADAPTIVE,
            tagline = "Profil libre construit avec les couches disponibles.",
            description = "Assemblez librement les couches disponibles dans l'éditeur MIX, puis enregistrez-les dans un profil.",
            howItWorks = "Le moteur exécute exactement les couches actives de votre profil, dans l'ordre documenté du graphe (tonal → spatial → espace → stéréo → dynamique → limiteur).",
            limits = "Le détecteur de conflits signale les combinaisons risquées sans jamais modifier vos choix.",
            layers = emptyList(),
        ),
    )

    private val byId: Map<ModeId, ModeSpec> = all.associateBy { it.id }

    fun spec(id: ModeId): ModeSpec = byId.getValue(id)

    /** Layers of [spec] adapted to the detected output route (only HEADPHONE_ADAPT changes). */
    fun adaptForRoute(spec: ModeSpec, route: OutputRoute): List<LayerConfig> {
        if (spec.id != ModeId.HEADPHONE_ADAPT) return spec.layers
        return when (route) {
            OutputRoute.SPEAKER -> {
                val out = ArrayList<LayerConfig>()
                for (l in spec.layers) {
                    when (l.type) {
                        EffectType.BINAURAL -> out += layer(
                            "spatial_adapt_speaker", EffectType.SPATIAL_3D, 0.5f, 0f,
                            "focus" to 0f, "width" to 0.6f, "depth" to 0.2f, "elevation" to 0f, "hrtf" to 0.2f, "stereoKeep" to 0.6f,
                        )
                        EffectType.CROSSFEED -> out += l.copy(mix = 0.05f)
                        EffectType.STEREO_WIDENING -> out += l.copy(params = l.params + ("width" to 1.35f))
                        else -> out += l
                    }
                }
                out += layer("bass_adapt_speaker", EffectType.BASS_ENHANCE, 0.35f, 0f, "boost" to 3f, "harmonics" to 0.25f)
                out
            }
            else -> spec.layers
        }
    }

    /**
     * Builds renderer parameters for a static mode.
     *
     * @param intensity 0..1.5 global intensity multiplier (clamped by [EngineParams])
     * @param customLayers layers to use when [id] is [ModeId.CUSTOM]
     * @param route detected output route (manual or automatic)
     */
    fun paramsFor(
        id: ModeId,
        intensity: Float = 1f,
        customLayers: List<LayerConfig> = emptyList(),
        route: OutputRoute = OutputRoute.UNKNOWN,
    ): EngineParams {
        val spec = spec(id)
        if (spec.bypass) return EngineParams(bypass = true, masterIntensity = 1f, sourceLabel = spec.name)
        val layers = if (id == ModeId.CUSTOM) customLayers else adaptForRoute(spec, route)
        val limiter = layers.firstOrNull { it.type == EffectType.LIMITER && it.enabled }
        val ceiling = limiter?.let { (0.97f + (it.param("ceiling", 0.97f) - 0.97f) * it.mix.coerceIn(0f, 1f)) } ?: 0.97f
        val release = limiter?.param("release", 140f) ?: 140f
        return EngineParams(
            layers = layers,
            bypass = false,
            masterGainDb = 0f,
            masterIntensity = intensity,
            limiterCeiling = ceiling.coerceIn(0.5f, 0.98f),
            limiterReleaseMs = release,
            sourceLabel = spec.name,
        )
    }

    /** Returns a copy of [layers] with a new layer appended at the end. */
    fun addLayer(layers: List<LayerConfig>, type: EffectType, mix: Float = 0.6f, params: Map<String, Float> = emptyMap()): List<LayerConfig> {
        val used = layers.map { it.id }.toSet()
        var n = 1
        var id = "${type.name.lowercase()}_$n"
        while (id in used) { n++; id = "${type.name.lowercase()}_$n" }
        val p = EffectSpecs.defaults(type) + params
        return layers + LayerConfig(id = id, type = type, enabled = true, mix = mix.coerceIn(0f, 1f), params = p, order = layers.size)
    }

    /** Two-pi constant used by trajectory defaults in UI previews. */
    const val TWO_PI_F: Float = (2.0 * PI).toFloat()
}
