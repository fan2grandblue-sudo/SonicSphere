package com.sonicsphere.core.modes

/** Families of the V0.8 mode catalogue. Order is the display order. */
enum class ModeFamily(val label: String) {
    SPATIAL("Spatial"),
    IMMERSION("Immersion"),
    AMBIENT_SPACE("Ambient / Space"),
    MUSIC("Music"),
    ADAPTIVE("Adaptive"),
    CUSTOM("Custom"),
    PROTECTION("Protection"),
    INTELLIGENCE("Intelligence"),
}

/** One of the two intelligence modes (SMART personalities). */
data class IntelligenceMode(
    val number: Int,
    val id: String,
    val name: String,
    val tagline: String,
    val description: String,
    val howItWorks: String,
    val limits: String,
    val useCases: String,
)

/**
 * Technical metadata of every catalogue mode: family, position in the V0.8 specification
 * (guide numbers 1..24) and the short sheet fields displayed in the mode details.
 */
object ModeMeta {
    data class Info(
        val family: ModeFamily,
        val guideNumber: Int?,
        val useCases: String,
        val voiceHandling: String,
        val dynamicBehavior: String,
    )

    private fun i(
        family: ModeFamily, number: Int?, useCases: String, voice: String, dynamics: String,
    ) = Info(family, number, useCases, voice, dynamics)

    private val table: Map<ModeId, Info> = mapOf(
        // ---- A. Spatial (1..5)
        ModeId.ORIGINAL to i(ModeFamily.SPATIAL, 1, "Référence A/B, comparaison avant/après, test de transparence.", "Aucune modification : voix et centre strictement identiques à la source.", "Aucune dynamique ajoutée ; le limiteur de sécurité est contourné (sortie bit-exacte)."),
        ModeId.SPATIAL_3D to i(ModeFamily.SPATIAL, 2, "Écoute au casque ou haut-parleurs pour élargir une scène stéréo sans mouvement.", "Voix centrale préservée : placement statique fixe, 75 % de la composante latérale conservée, aucun LFO.", "Aucune compression ; limiteur de sécurité 0,97."),
        ModeId.MOTION_4D to i(ModeFamily.SPATIAL, 3, "Morceaux lents à modérés où un léger déplacement ajoute de la vie sans distraire.", "Voix non isolée : le mouvement s'applique au mix ; Voice Anchor (SMART) peut geler la trajectoire.", "Aucune compression ; distance modulée ≤ 4,5 dB, limiteur 0,97."),
        ModeId.ORBIT_8D to i(ModeFamily.SPATIAL, 4, "Écoute immersive au casque, démonstrations, musiques électroniques ou pop.", "Voix non isolée : le mouvement s'applique au mix ; Voice Anchor (SMART) peut geler la trajectoire.", "Aucune compression ; réverbération courte 10 %, limiteur 0,97."),
        ModeId.MULTILAYER_16D to i(ModeFamily.SPATIAL, 5, "Casques, écoute attentive d'ambiances ou de musiques denses.", "Voix non isolée : quatre trajectoires s'appliquent au mix ; Voice Anchor (SMART) peut geler le mouvement.", "Aucune compression ; réverbération 8 %, limiteur 0,97 ; coût CPU le plus élevé du catalogue."),
        // ---- B. Immersion (6)
        ModeId.IMMERSIVE_360 to i(ModeFamily.IMMERSION, 6, "Cinéma, jeux, musique : champ large et enveloppant au casque ou sur enceintes.", "Centre et graves (< 220 Hz) intacts ; seuls médiums/aigus latéraux sont élargis, réflexions découplées sans copie hors phase.", "Compensation de gain sur le côté uniquement, lift plafonné +2,4 dB, limiteur 0,97."),
        // ---- C. Ambient / Space (7..14)
        ModeId.REVERB to i(ModeFamily.AMBIENT_SPACE, 7, "Simuler une pièce sur un enregistrement sec, créer de l'espace.", "Aucun traitement spécifique de la voix ; l'envoi réverbère aussi la voix (réduire l'intensité si besoin).", "Aucune compression ; réverbération 35 % (max conseillé), limiteur 0,97."),
        ModeId.CONCERT to i(ModeFamily.AMBIENT_SPACE, 8, "Albums live, concerts, musique acoustique.", "Légère clarté vocale (25 %) et centre préservé ; réverbération de salle 22 %.", "Aucune compression ; limiteur de sécurité 0,97."),
        ModeId.CINEMA to i(ModeFamily.AMBIENT_SPACE, 9, "Films, séries, vidéos, dialogues sur enceintes ou casque.", "EQ dialogue 50 % et compresseur 3:1 pour l'intelligibilité des dialogues.", "Compression 3:1 à seuil −24 dB (attaque 18 ms), compensation +2 dB, limiteur 0,97."),
        ModeId.GAMING to i(ModeFamily.AMBIENT_SPACE, 10, "Jeux vidéo, repérage des pas et effets, casque recommandé.", "Aucun boost vocal ; binaural pour la direction, compresseur doux pour les sons discrets.", "Compression 2,5:1 à seuil −24 dB (attaque 8 ms), sans réverbération, limiteur 0,97."),
        ModeId.HORIZON to i(ModeFamily.AMBIENT_SPACE, 11, "Ambiances, musique d'ambiance, paysages sonores.", "Voix centrale conservée (pas de modulation), crossfeed 20 % pour la lisibilité.", "Aucune compression ; atténuation douce de distance, réverbération 16 %, limiteur 0,97."),
        ModeId.AMBIENT to i(ModeFamily.AMBIENT_SPACE, 12, "Musique d'ambiance, méditation, fond sonore au casque.", "Voix non isolée ; aucun LFO de position, centre stable.", "Aucune compression ; réverbération 16 %, limiteur 0,97."),
        ModeId.FOCUS to i(ModeFamily.AMBIENT_SPACE, 13, "Podcasts, musique avec voix, écoute prolongée au casque.", "Priorité au centre : composante médiane quasi intacte, clarté vocale 40 %, compression douce 2:1.", "Compression douce 2:1 (attaque 25 ms), limiteur 0,97."),
        ModeId.NIGHT to i(ModeFamily.AMBIENT_SPACE, 14, "Écoute nocturne, faible volume, films et musique la nuit.", "Voix ramenée au premier plan par compression et Loudness Balance borné.", "Mode Night + Loudness Balance (+5 dB max) + plafond 0,85 : écarts réduits sans écraser."),
        // ---- D. Music (15..18)
        ModeId.MUSIC to i(ModeFamily.MUSIC, 15, "Écoute musicale quotidienne, casque ou haut-parleurs.", "Centre préservé (graves mono < 150 Hz, côté seul élargi) ; pas de boost vocal.", "Loudness Balance lent ±3 dB max, limiteur 0,97."),
        ModeId.VOCAL to i(ModeFamily.MUSIC, 16, "Musique vocale, karaoké, podcasts musicaux.", "Boost de présence 2,8 kHz (+3,5 dB), chaleur 250 Hz, anti-agressivité 6,5 kHz.", "Aucune compression ; limiteur 0,97."),
        ModeId.INSTRUMENTAL to i(ModeFamily.MUSIC, 17, "Jazz, classique, musique de chambre, bandes originales instrumentales.", "Aucun traitement vocal ; le centre reste inchangé par l'élargissement.", "Compression transparente 1,8:1 à attaque lente 30 ms ; limiteur 0,97."),
        ModeId.BASS to i(ModeFamily.MUSIC, 18, "Petits haut-parleurs, casques, musique manquant de basses.", "Pas d'effet sur la voix au-dessus de 120 Hz ; harmoniques filtrées > 75 Hz.", "Shelf +5,5 dB (max +9 dB) et harmoniques ; limiteur global, plafond 0,97."),
        // ---- E. Adaptive (19..20)
        ModeId.HEADPHONE_ADAPT to i(ModeFamily.ADAPTIVE, 19, "Bascule casque/haut-parleur selon la sortie détectée.", "Voix non isolée ; le crossfeed est retiré sur haut-parleur.", "Compression douce 2:1, limiteur 0,97."),
        ModeId.ADAPTIVE to i(ModeFamily.ADAPTIVE, 20, "Écoute de sources de niveaux très variables.", "Voix non isolée ; le renfort suit l'enveloppe (25 ms).", "Renfort jusqu'à +5 dB sur passages faibles, retour à 0 dB sur passages forts, limiteur 0,97."),
        // ---- F. Custom (21)
        ModeId.CUSTOM to i(ModeFamily.CUSTOM, 21, "Construire un traitement sur mesure avec les couches disponibles (MIX/Studio).", "Dépend des couches choisies ; le détecteur de conflits signale les risques.", "Dépend des couches ; le limiteur global 0,97 reste toujours actif."),
        // ---- G. Protection (22)
        ModeId.LIMITER to i(ModeFamily.PROTECTION, 22, "Protection des crêtes avant enregistrement, diffusion ou écoute forte.", "Transparent sous le seuil ; aucun traitement tonal.", "Limiteur à préécoute 64 échantillons, plafond 0,89 réglable, écrêtage de sécurité au plafond."),
        // ---- Complementary tools kept in the catalogue (not part of the 24 numbered modes)
        ModeId.BINAURAL to i(ModeFamily.SPATIAL, null, "Casque : source virtuelle frontale, distance et élévation réglables.", "Voix centrale peu déplacée (focus 0) ; largeur et ITD paramétrables.", "Aucune compression ; absorption dans l'air ≤ 4,5 dB, limiteur 0,97."),
        ModeId.AMBISONICS to i(ModeFamily.SPATIAL, null, "Écoute au casque d'un champ tournant, expérimentations ambisoniques.", "Encodage deux ondes planes ±45° : le centre reste au centre à rotation nulle.", "Aucune compression ; réverbération 12 %, limiteur 0,97."),
        ModeId.EQUALIZER to i(ModeFamily.MUSIC, null, "Correction manuelle de courbe, comparaison de réglages.", "Selon la courbe choisie par l'utilisateur.", "Aucune compression ; limiteur 0,97."),
        ModeId.ADAPTIVE_BASS to i(ModeFamily.MUSIC, null, "Morceaux dont la part de basses varie fortement (radio, playlists).", "Shelf < 120 Hz uniquement, voix non modifiée.", "Renfort lent (0,4–0,8 s) borné à +6 dB, limiteur 0,97."),
        ModeId.TREBLE to i(ModeFamily.MUSIC, null, "Enregistrements mats, écoute à faible volume.", "Présence +2 dB à 3,5 kHz, sans dégrader la voix.", "Aucune compression ; limiteur 0,97."),
        ModeId.DIALOGUE to i(ModeFamily.MUSIC, null, "Podcasts, films, vidéos, conférences.", "Cœur du mode : présence 2–4 kHz, basses −2,1 dB, compresseur 2,5:1.", "Compression 2,5:1 à seuil −22 dB, limiteur 0,97."),
        ModeId.CROSSFEED to i(ModeFamily.MUSIC, null, "Écoute casque d'enregistrements très séparés (années 60, binaural).", "Centre inchangé ; mélange croisé filtré 0,8–1,2 kHz.", "Aucune compression ; limiteur 0,97."),
        ModeId.WIDENING to i(ModeFamily.MUSIC, null, "Élargir un mix stéréo trop étroit sans perdre le mono.", "Centre préservé ; graves du côté coupés sous 150 Hz, protection mono.", "Réduction automatique de largeur si corrélation < 0,65 ; limiteur 0,97."),
        ModeId.COMPRESSOR to i(ModeFamily.PROTECTION, null, "Réduire les écarts dynamiques (voix, instruments, mix).", "Détecteur stéréo lié : la voix reste centrée.", "Compresseur 4:1, seuil −20 dB, knee 6 dB, compensation +3 dB, limiteur 0,97."),
        ModeId.LOUDNESS to i(ModeFamily.PROTECTION, null, "Écouter des sources de niveaux différents sans toucher au volume.", "Aucun traitement tonal.", "RMS lissé 300 ms, cible −19 dBFS, gain borné −12/+6 dB, gelé sous le silence."),
    )

    /** The two intelligence modes of the V0.8 specification (#23 SMART Balanced, #24 SMART Immersive). */
    val intelligence: List<IntelligenceMode> = listOf(
        IntelligenceMode(
            number = 23, id = "BALANCED", name = "SMART Balanced",
            tagline = "Directeur discret : fidélité, naturel, capacité à ne rien faire.",
            description = "Personnalité de SMART tournée vers la fidélité : elle n'intervient que lorsque l'analyse multi-niveaux le justifie, garde les réglages proches du neutre et privilégie les profils statiques ou peu mobiles.",
            howItWorks = "Analyse continue (énergie, bandes, centroïde, flux, transitoires, onsets, tempo) + mémoire temporelle (1,3 s / 8 s / 30 s) + estimation de section (couplet, refrain, montée, climax, break…) et de trajectoire. Le directeur applique un budget d'intervention réduit : profils spatiaux calmes, intensité plafonnée à 85 %, espace (profondeur/largeur/diffusion) borné, aucune réverbération ajoutée, mouvement 4D lent au plus. En cas de stabilité ou de doute, il ne change rien.",
            limits = "Estimations heuristiques locales (pas de modèle ML embarqué) ; les sections et la voix sont des hypothèses probabilistes, jamais des certitudes. Validation à l'écoute réelle non réalisée.",
            useCases = "Écoute quotidienne, musiques déjà bien masterisées, fond sonore, casque ou enceintes.",
        ),
        IntelligenceMode(
            number = 24, id = "IMMERSIVE", name = "SMART Immersive",
            tagline = "Directeur spectaculaire : profondeur, ampleur, montées et climax.",
            description = "Personnalité de SMART tournée vers l'immersion : elle ouvre le champ sur les passages calmes denses, suit les montées, marque les climax et ajoute une ambiance discrète pilotée par la diffusion estimée.",
            howItWorks = "Même analyse que SMART Balanced, avec un budget d'intervention élargi : profils 360/8D/4D selon l'énergie et la section, largeur/profondeur/diffusion jusqu'à 85/75/65 %, intensité jusqu'à 95 % en montée et climax, et une couche de réverbération courte (≤ 8 %) dosée par la diffusion. Sous Voice Anchor, la largeur est fortement réduite pour garder la voix au centre.",
            limits = "Ne transforme pas la musique en démonstration d'effets : les changements restent soumis à hystérésis (1,5 s), durée minimale (6 s) et anti-oscillation. Pas de séparation de sources ni de ML embarqué. Validation à l'écoute réelle non réalisée.",
            useCases = "Casque, musiques immersives, films, jeux, découverte des modes spatiaux.",
        ),
    )

    private val FALLBACK = Info(ModeFamily.AMBIENT_SPACE, null, "", "", "")

    fun info(id: ModeId): Info = table[id] ?: FALLBACK
    fun family(id: ModeId): ModeFamily = info(id).family
    fun guideNumber(id: ModeId): Int? = info(id).guideNumber

    /** Modes ordered by family then by specification number (extras last). */
    fun ordered(modes: List<ModeSpec>): List<ModeSpec> =
        modes.sortedWith(compareBy({ it.family.ordinal }, { it.guideNumber ?: 999 }, { it.name.lowercase() }))

    /** The 24 numbered modes required by the V0.8 specification (static 1..22 + intelligence 23..24). */
    fun requiredNumbers(): List<Int> = (1..24).toList()
}
