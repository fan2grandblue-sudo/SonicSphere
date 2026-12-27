package com.sonicsphere.core.help

/**
 * In-app documentation. Every entry must match the real behaviour of the
 * code; a feature that is not implemented is never described as available.
 */
data class HelpTopic(
    val id: String,
    val name: String,
    val description: String,
    val howItWorks: String,
    val purpose: String,
    val parameters: List<String>,
    val compatibility: String,
    val limitations: List<String>,
)

data class DiscoverStep(val title: String, val text: String)

object HelpContent {

    val discoverSteps: List<DiscoverStep> = listOf(
        DiscoverStep(
            "1 · Le Sonic Core",
            "L'écran d'accueil est construit autour d'une sphère noire qui réagit au flux réellement traité par le moteur : spectre 48 bandes, niveau de sortie et sources spatiales actives. Appuyez sur Play pour lancer la source de démonstration, puis touchez « Réglages » sous la sphère pour ouvrir les réglages rapides.",
        ),
        DiscoverStep(
            "2 · Choisir un mode",
            "L'onglet Modes contient le catalogue complet (3D, 4D, 8D, 16D, Immersive, Binaural, Ambisonics, Original…). Chaque mode applique ses propres couches DSP. Le bouton Bypass renvoie immédiatement le signal original.",
        ),
        DiscoverStep(
            "3 · Façonner le son",
            "L'onglet Studio réunit l'égaliseur 10 bandes, le Bass Engine et le traitement de clarté, avec comparaison A/B et sauvegarde en profil. Les Préréglages ajoutent 10 profils audio (Music, Cinema, Gaming…) aux 32 modes, aux 2 modes Intelligence (SMART Balanced / SMART Immersive) et aux profils casque.",
        ),
        DiscoverStep(
            "4 · Contrôler et suivre",
            "L'onglet Appareils gère la source, la sortie, l'overlay flottant et le Head Tracking. Le suivi par capteurs du téléphone est une approximation honnête de l'orientation ; le suivi natif et la caméra ne sont pas disponibles dans cette version.",
        ),
        DiscoverStep(
            "5 · Voir le son",
            "L'onglet Visualiseur propose six rendus temps réel (Sonic Core, Waveform, Spectrum, Particle Field, Orbital, Neural) alimentés par les données réelles du moteur. Ils ne bloquent jamais le thread audio et s'allègent automatiquement si l'appareil peine.",
        ),
    )

    val topics: List<HelpTopic> = listOf(
        HelpTopic(
            id = "modes",
            name = "Modes spatiaux (3D, 4D, 8D, 16D, Immersive, Binaural, Ambisonics)",
            description = "32 modes configurables (24 modes de la spécification V0.8 + 8 outils complémentaires) qui assemblent des couches DSP réelles : placement spatial, orbites, champ large, réverbération, largeur stéréo, dynamique.",
            howItWorks = "Chaque mode est une liste de couches (effet, intensité, paramètres) compilée en un plan de rendu par EngineCore. Les couches spatiales utilisent un moteur binaural léger local (ITD, ombre de tête, élévation, distance) ; Ambisonics traite un champ du premier ordre (W/X/Y) avec rotation. Le mode est rendu par blocs de 256 échantillons à 48 kHz.",
            purpose = "Transformer une écoute stéréo en scène spatiale réglable, avec des noms créatifs (3D/4D/8D/16D) qui ne désignent pas des formats normalisés.",
            parameters = listOf("Placement gauche/droite (focus)", "Vitesse, rayon, phase, irrégularité (orbites)", "Profondeur, élévation, distance", "Largeur / stéréo conservée", "Effet binaural (0–1)"),
            compatibility = "Tous les appareils Android 10+ (minSdk 29), tout casque ou haut-parleur. Les repères de scène sont plus convaincants au casque.",
            limitations = listOf(
                "Ce n'est pas un système multicanal physique : le rendu spatial est stéréo binaural.",
                "Le modèle HRTF-lite est une approximation locale, pas une base HRTF mesurée.",
                "4D/8D/16D sont des noms de modes : 16D n'est pas 16 dimensions physiques.",
            ),
        ),
        HelpTopic(
            id = "head_tracking",
            name = "Head Tracking",
            description = "Ajuste la position perçue des sources selon l'orientation de l'écoute. Trois niveaux sont prévus : natif (non disponible), caméra (non disponible), secours simulé ou capteurs du téléphone.",
            howItWorks = "En mode « Capteurs du téléphone », le vecteur de rotation Android (TYPE_ROTATION_VECTOR, repli TYPE_GAME_ROTATION_VECTOR) donne l'orientation du téléphone par rapport au monde. Le processeur applique zone morte, sensibilité, lissage (constante ≈ 90 ms) et recentrage, puis transmet l'angle au moteur qui décale l'azimut des sources (et la rotation Ambisonics).",
            purpose = "Donner une sensation de scène fixe dans l'espace quand on bouge le téléphone, et proposer un recentrage instantané.",
            parameters = listOf("Activer / désactiver", "Méthode (simulée, capteurs, caméra et natif indiqués indisponibles)", "Sensibilité 0,3× à 2,5×", "Recentrer la scène", "État de compatibilité des capteurs"),
            compatibility = "Le mode capteurs nécessite un vecteur de rotation (ou rotation sans magnétomètre). Sans capteur, seule la spatialisation simulée est proposée.",
            limitations = listOf(
                "Les capteurs du téléphone ne mesurent pas la tête : c'est une approximation de l'orientation de l'appareil, pas un vrai suivi de tête.",
                "Le suivi par caméra frontale et les périphériques natifs ne sont pas implémentés.",
                "L'azimut est borné à ±75° (et ±90° côté moteur) pour éviter les retournements ; aucune donnée ne quitte l'appareil, la caméra n'est jamais ouverte.",
            ),
        ),
        HelpTopic(
            id = "smart",
            name = "SMART (audio adaptatif)",
            description = "Analyse le signal en entrée et adapte progressivement le mode et les effets au contenu.",
            howItWorks = "Le SmartEngine mesure en continu enveloppe, dynamique, part de graves et brillance sur le signal source, estime une catégorie de contenu et choisit un mode adapté avec un score de confiance. Les changements sont lissés et limités par un verrou et une temporisation.",
            purpose = "Obtenir un rendu cohérent sans changer de mode manuellement, avec une explication lisible de chaque décision.",
            parameters = listOf("Démarrer / arrêter SMART", "Verrouiller la décision", "Sensibilité et règles (écran SMART)"),
            compatibility = "Fonctionne avec toutes les sources internes et la capture externe autorisée.",
            limitations = listOf(
                "La détection de catégorie est locale et heuristique : elle peut se tromper (elle n'utilise aucun modèle en ligne).",
                "L'analyse porte sur le flux traité par Sonic Sphere, pas sur les autres applications.",
            ),
        ),
        HelpTopic(
            id = "mix",
            name = "MIX (combinaisons et transitions)",
            description = "Combine plusieurs scènes de traitement avec priorités, durées et transitions fluides.",
            howItWorks = "Le MixEngine enchaîne des scènes (couches, intensités, gains) selon des règles (ordre, durée, pause, verrou). Chaque paramètre est interpolé sur la transition, sans à-coup.",
            purpose = "Créer des évolutions programmées du traitement (par exemple intro douce puis scène large).",
            parameters = listOf("Scènes et priorités", "Durée de chaque scène", "Durée et courbe de transition", "Pause / verrou"),
            compatibility = "Toutes les sources internes.",
            limitations = listOf("Les scènes ne changent pas de source sonore.", "Les paramètres discrets (activation d'effet) basculent en début de transition."),
        ),
        HelpTopic(
            id = "eq",
            name = "Égaliseur (Studio)",
            description = "Égaliseur graphique 10 bandes de 31 Hz à 16 kHz, avec préréglages et gains bornés à ±9 dB.",
            howItWorks = "Chaque bande pilote un filtre biquad (pic) en cascade dans EngineCore. Les gains sont cumulés puis limités à ±12 dB côté moteur ; le Studio borne la saisie à ±9 dB.",
            purpose = "Corriger l'équilibre tonal, adapter un casque ou une pièce.",
            parameters = listOf("10 bandes (31, 62, 125, 250, 500, 1k, 2k, 4k, 8k, 16k Hz)", "Préréglages : Plat, Basses, Voix, Live, Nuit, Rock, Classique", "Réinitialisation", "Activation / désactivation"),
            compatibility = "Tous appareils.",
            limitations = listOf(
                "L'égaliseur graphique n'offre pas de réglage libre de fréquence ou de Q (pas d'égaliseur paramétrique complet).",
                "Un égaliseur ne crée pas de fréquences absentes.",
            ),
        ),
        HelpTopic(
            id = "bass",
            name = "Bass Engine",
            description = "Renfort des basses avec quatre modes : Boost, Enhancement, Adaptive Bass, plus profondeur et intensité réglables.",
            howItWorks = "Boost et Enhancement utilisent BASS_ENHANCE (shelf basse à 90 Hz borné à +9 dB + génération d'harmoniques). Adaptive Bass utilise ADAPTIVE_BASS (renfort dynamique selon la part de graves mesurée). L'intensité module la couche, le limiteur de sortie global reste actif.",
            purpose = "Améliorer la perception des graves sur petits haut-parleurs ou casques, sans saturation.",
            parameters = listOf("Mode", "Intensité 0–100 %", "Profondeur 0–9 dB", "Harmoniques 0–100 % (Enhancement)"),
            compatibility = "Tous appareils. Les haut-parleurs de téléphone ne peuvent pas reproduire les sub-graves : les harmoniques les rendent perceptibles.",
            limitations = listOf(
                "L'adaptation au périphérique repose sur le type de sortie détecté (route audio), pas sur une mesure du modèle exact.",
                "Les harmoniques ajoutent du contenu : à forte dose elles peuvent colorer le son.",
            ),
        ),
        HelpTopic(
            id = "clarity",
            name = "Clarté audio",
            description = "Deux traitements : Voix / présence (Vocal Clarity) et Dialogues / podcast (Dialogue).",
            howItWorks = "Vocal Clarity applique une présence autour de 2,8 kHz, une légère chaleur et une atténuation de l'agressivité autour de 6,5 kHz. Dialogue privilégie 2–4 kHz, allège les basses et ajoute une chaleur contrôlée. Les gains par bande sont bornés à ±12 dB.",
            purpose = "Rendre les voix et dialogues plus intelligibles, notamment en podcast, film ou jeu.",
            parameters = listOf("Mode", "Intensité 0–100 %", "Présence 0–6 dB", "Anti-agressivité 0–100 % (Voix)"),
            compatibility = "Tous appareils.",
            limitations = listOf("Ne sépare pas physiquement les voix de la musique (pas de démixage).", "Trop de présence peut rendre le son fatigant : le limiteur ne corrige pas cet excès."),
        ),
        HelpTopic(
            id = "visualizers",
            name = "Visualiseurs (Sonic Core et 5 autres)",
            description = "Six visualisations temps réel : Sonic Core, Waveform, Spectrum, Particle Field, Orbital, Neural.",
            howItWorks = "Le moteur publie sans verrou le spectre 48 bandes, une forme d'onde décimée, les sources spatiales actives et les niveaux. Le visualiseur lit ces tampons à la fréquence d'affichage et ne fait aucun calcul sur le thread audio.",
            purpose = "Voir le traitement en action et choisir une ambiance visuelle.",
            parameters = listOf("Choix du visualiseur", "Visualiseur par défaut", "Mode détaillé / léger / désactivé", "Adaptation automatique aux performances"),
            compatibility = "Tous appareils. Le rendu Canvas fonctionne sans GPU dédié ; l'adaptation automatique réduit la cadence si nécessaire.",
            limitations = listOf(
                "Sans flux audio traité, les visualiseurs restent en veille : aucune animation n'est simulée à partir d'un faux signal.",
                "La forme d'onde est décimée (≈ 800 Hz) : elle montre l'enveloppe, pas un oscilloscope haute fréquence.",
            ),
        ),
        HelpTopic(
            id = "profiles",
            name = "Profils et préréglages",
            description = "32 profils de modes, 10 profils audio (Music, Cinema, Gaming, Podcast, Classical, Electronic, Rock, Acoustic, Night, Neutral), 4 démos, 5 profils casque, plus vos profils.",
            howItWorks = "Un profil est un instantané validé de couches, d'intensité et, en option, de configurations MIX/SMART. Il est stocké en JSON local (format versionné), exportable et importable par champ texte.",
            purpose = "Retrouver un réglage en un geste, partager ses réglages.",
            parameters = listOf("Appliquer", "Favori (affiché dans l'overlay)", "Dupliquer, renommer, supprimer, remplacer", "Exporter / importer"),
            compatibility = "Tous appareils. Les profils casque sont génériques par catégorie, car Android ne communique pas le modèle exact.",
            limitations = listOf("Les courbes casque ne sont pas des mesures individuelles.", "L'import refuse les fichiers trop gros ou mal formés."),
        ),
        HelpTopic(
            id = "widget",
            name = "Widget d'écran d'accueil",
            description = "Deux widgets Android natifs (compact 2×1 et étendu 4×2) pour piloter Sonic Sphere depuis le launcher.",
            howItWorks = "Les widgets lisent l'état réel du moteur et envoient des actions (lecture, bypass, mode) au service. Ils se rafraîchissent sur événement et après un changement d'état.",
            purpose = "Contrôler la lecture sans ouvrir l'application.",
            parameters = listOf("Widget compact 2×1", "Widget étendu 4×2", "Boutons lecture / bypass"),
            compatibility = "Tout Android 10+ avec un launcher compatible widgets.",
            limitations = listOf("Android limite la fréquence de mise à jour périodique (≥ 30 min) ; les boutons mettent à jour immédiatement."),
        ),
        HelpTopic(
            id = "overlay",
            name = "Overlay flottant",
            description = "Bulle compacte déplaçable et panneau de contrôle affichés au-dessus des autres applications.",
            howItWorks = "Un service Android lancé par l'application (sans service de premier plan dédié) ajoute une vue système avec la permission « Afficher par-dessus les autres applications ». La position est mémorisée ; le panneau indique l'état réel (lecture, mode, Bypass, MIX, SMART) et propose lecture, bypass, MIX, SMART, intensité et favoris. Si la permission est retirée pendant l'utilisation, l'overlay se ferme proprement.",
            purpose = "Changer de mode ou mettre en pause pendant qu'une autre application est au premier plan.",
            parameters = listOf("Activer / désactiver", "Déplacer la bulle", "Réduire / étendre", "Masquer 60 s", "Ouvrir Sonic Sphere"),
            compatibility = "Android 10 à 16. La permission est accordée dans les réglages système ; sans elle, l'overlay reste désactivé.",
            limitations = listOf(
                "Android peut masquer les overlays sur les écrans sensibles (banque, paiement, réglages de permission).",
                "Le système peut refuser un démarrage de service depuis l'arrière-plan ; passez par l'application.",
                "L'overlay ne traite aucun son : il pilote uniquement le moteur de Sonic Sphere.",
                "Le service n'est pas un service de premier plan : il reste actif en arrière-plan tant que le moteur audio tourne ; si le moteur est arrêté complètement, Android peut arrêter l'overlay en arrière-plan (rouvrez l'application pour le réafficher).",
            ),
        ),
        HelpTopic(
            id = "sources",
            name = "Sources audio",
            description = "Quatre sources : démo synthé locale, sinus de test, fichier WAV importé, capture externe (bêta).",
            howItWorks = "La démo et le sinus sont générés en local à 48 kHz. Un WAV PCM/flottant est chargé en mémoire (48 Mo max) et rééchantillonné. La capture externe utilise AudioPlaybackCapture (Android 10+) après consentement MediaProjection et permission micro.",
            purpose = "Tester, écouter ses fichiers, ou traiter le son d'autres applications quand Android l'autorise.",
            parameters = listOf("Choix de la source", "Fréquence du sinus (40–4000 Hz)", "Fichier WAV", "Démarrer / arrêter la capture"),
            compatibility = "La capture externe dépend de l'application source : elle peut refuser (APPLICATION_NOT_ALLOWED). Android 14+ peut exiger une politique de capture explicite.",
            limitations = listOf(
                "Aucun traitement audio système global n'est possible sans root ni contournement : les apps non capturables et les appels ne sont pas traités.",
                "En capture externe, le son original continue d'être joué : écho et latence possibles.",
                "Aucune permission INTERNET : rien n'est envoyé.",
            ),
        ),
        HelpTopic(
            id = "advanced",
            name = "Réglages avancés",
            description = "Route de sortie, basse latence, mode économie d'énergie, thème d'accent, visualiseur par défaut, réinitialisation.",
            howItWorks = "La route peut être forcée (Auto, Casque, Bluetooth, Haut-parleur…) pour adapter les réglages. La basse latence est demandée via AudioPerformanceMode et signalée comme accordée ou non par Android. Le mode économie publie l'état à 5 Hz et allège les visuels sans dégrader le DSP.",
            purpose = "Adapter l'application à l'appareil et à ses préférences.",
            parameters = listOf("Sortie : Auto ou route forcée", "Basse latence (demande)", "Économie d'énergie", "Couleur d'accent", "Visualiseur par défaut", "Réinitialiser les paramètres"),
            compatibility = "La latence réelle dépend de l'appareil et du périphérique Bluetooth.",
            limitations = listOf("La basse latence peut être refusée par Android ou par le périphérique.", "La réinitialisation remet les réglages à zéro mais conserve vos profils."),
        ),
        HelpTopic(
            id = "audio_limits",
            name = "Limites audio Android",
            description = "Ce que Sonic Sphere peut et ne peut pas traiter, sans contourner Android.",
            howItWorks = "Le moteur traite ce qu'il produit (démo, sinus, WAV) et, en bêta, les flux d'applications qui autorisent AudioPlaybackCapture. Tout le reste (appels, notifications, apps non capturables) reste hors de portée.",
            purpose = "Comprendre clairement le périmètre réel du traitement.",
            parameters = listOf("Flux interne Sonic Sphere", "Capture externe autorisée", "Traitement système global : indisponible"),
            compatibility = "Android 10+.",
            limitations = listOf(
                "Pas de traitement global du son de toutes les applications.",
                "Pas de contournement des protections DRM, pas de root.",
            ),
        ),
    )

    fun topic(id: String): HelpTopic? = topics.firstOrNull { it.id == id }
}
