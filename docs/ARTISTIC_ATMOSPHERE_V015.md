# SMART ARTISTIC ATMOSPHERE — ARCHITECTURE V0.15 (PRÉPARÉE, NON ACTIVÉE)

## Objectif

Faire de SMART un directeur artistique : révéler des dimensions émotionnelles, spatiales et
atmosphériques sans perdre l'identité du morceau. En v0.15, **seules l'architecture, les
interfaces et les tests sont livrés** ; rien n'est branché sur la lecture audio, car la
stabilité SMART Immersive n'est pas encore validée sur le Pixel 6a.

## Les cinq blocs séparés

| Bloc | Emplacement | Rôle |
|---|---|---|
| 1. Analyse musicale | `core/smart` (YAMNet, hôte IA), futurs modèles (Music2Emo / CLAP2-M) | Tags acoustiques, émotion (valence, arousal), humeurs, énergie |
| 2. Fusion | `TemporalFusion`, `MusicStructureAnalyzer` → `AtmosphereCue` | Émotion normalisée 0..1, énergie, tendance, transition, section, confiance ; `NaN` = inconnu |
| 3. Directeur artistique | `core/atmosphere/AtmosphereDirector` | Choisit jusqu'à N textures selon le style, avec hystérésis (12 s), seuil de confiance 0,25, protection des voix, événements bornés (8 s) |
| 4. Bibliothèque d'ambiances | `AtmosphereLibrary` (4 textures procédurales) | `sub_drone`, `air_sheen`, `night_haze`, `distant_choir` ; bande fréquentielle, cohérence stéréo, provenance + licence Apache-2.0 |
| 5. Moteur de mixage des ambiances | `AtmosphereMixer` | Bus stéréo indépendant, synthèse locale, crossfade ~0,8 s, limite de niveau + headroom, arrêt immédiat |

Le DSP d'origine (`EngineCore`) n'est **jamais** reconstruit ni redémarré : le bus d'ambiance est
rendu dans ses propres tampons (`render(outL, outR, frames, musicPeak)`), additionnable en aval ou
avant l'étage maître. Test `atmosphereBusNeverChangesTheOriginalEngineOutput` : sortie du moteur
bit-à-bit identique avec ou sans rendu d'ambiance.

## Styles

| Style | Plafond du lit (FS) | Textures max | Événements | Intention |
|---|---|---|---|---|
| **Director** | 0,10 | 1 | non | Interventions discrètes, respect maximal du morceau |
| **Cinematic** | 0,18 | 2 | oui (transition, ≥ 8 s) | Atmosphères et textures de bande originale |
| **Dreamscape** | 0,26 | 3 | oui | Liberté artistique plus large |

Le niveau cible est en plus pondéré par la confiance : `maxBedLevel × (0,55 + 0,45 × confiance)`.

## Contraintes impératives et réponse architecturale

- **Bus indépendant** : `AtmosphereMixer` isolé, tampons préalloués, aucun appel à `EngineCore`.
- **Ne jamais reconstruire/redémarrer la chaîne DSP** : aucune interaction avec `EngineCore` ; test d'indépendance bit-à-bit.
- **Préchargement/cache** : textures 100 % procédurales (aucun échantillon à charger) ; état préalloué à la construction.
- **Crossfades progressifs** : lissage par échantillon (~0,8 s) ; test : premier bloc < 0,01 FS, croissance monotone, pas max < 0,01 FS.
- **Masquage fréquentiel / protection des voix** : chaque texture déclare sa bande ; `masksVoice` (brume 1,4–3,8 kHz, chœur 220–660 Hz) est réduit ×0,05 quand `voiceAnchor` est vrai ; test dédié.
- **Limitation du niveau et true peak** : plafond de style + `room = min(plafond − musicPeak, 0,35)` ; test : musique à 0,95 FS → lit ≤ 0,02 FS, somme ≤ 0,97 FS.
- **Mono et cohérence spatiale** : canaux corrélés (jamais anti-phase) ; test de corrélation ≥ 0,25 pour chaque texture.
- **Désactivation immédiate** : `setEnabled(false)` / `disableImmediate()` vide mixes et états ; le bloc suivant est un zéro numérique exact (testé).
- **Aucun décrochage de la musique** : le bus n'écrit jamais dans les tampons musique ; headroom calculé à partir du pic musique.
- **Ressources** : procédurales, originales, Apache-2.0, provenance dans `AtmosphereTexture`.

## Quand intervenir / ne rien ajouter

- Confiance < 0,25, émotion inconnue (`NaN`), silence ou clipping → cible nulle (testé).
- Le Directeur ne maintient jamais un changement permanent : jeu actif figé 12 s minimum avant tout changement d'ensemble de textures (testé).
- Les événements ne concernent que Cinematic/Dreamscape et sont espacés d'au moins 8 s (testé) ; aucun événement n'est encore rendu (architecture seulement).

## Ce qui reste à faire avant activation

1. Valider SMART Immersive sur Pixel 6a (protocole `docs/SMART_STABILITY_V015.md`).
2. Brancher `AtmosphereCue` sur la fusion réelle (aujourd'hui YAMNet + DSP ; émotion quand un modèle licencié sera intégré).
3. Choisir le point d'insertion du bus (avant limiteur maître ou après, avec un limiteur dédié) et mesurer la charge CPU/RAM sur appareil.
4. Ajouter une UI de choix de style + interrupteur, désactivé par défaut, et un test d'écoute.
5. Tests instrumentés et écoute réelle : non réalisés en v0.15.

## Tests livrés (`AtmosphereArchitectureTest`, 10 tests JVM, 0 échec)

Bibliothèque bornée/licences ; budgets et ordre des styles ; refus de deviner ; atténuation des textures masquant la voix ; hystérésis 12 s ; événements bornés ; crossfade progressif + arrêt immédiat ; headroom/plafond ; compatibilité mono + déterminisme ; indépendance bit-à-bit du moteur d'origine.
