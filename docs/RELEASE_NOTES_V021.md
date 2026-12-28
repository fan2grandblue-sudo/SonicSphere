# Notes de version — Sonic Sphere v0.21.0-alpha01

**Pré-release de test** · 28 décembre 2026 (UTC) · versionCode **28** · branche/tag `v0.21.0-alpha01` · APK Release signé `arm64-v8a`.

> ⚠️ **Pré-release, pas une version stable.** Refonte SMART issue de la mission « MISSION AUTONOME — SONIC SPHERE V0.21 ». **Aucune écoute humaine, aucun test sur Pixel 6a / Android 16 physique.** La validation sur appareil physique reste obligatoire avant toute release stable. Aucune nouvelle dépendance audio, aucun morceau commercial dans le dépôt.

## Ce qui change

### Correction des problèmes signalés en v0.20

- **Biais oreille droite (DREAMSCAPE)** : diagnostiqué et corrigé. En v0.20, DREAMSCAPE décalait les 8 extraits réels du banc vers la droite (−0,27 à **−1,75 dB**). Désormais, la musique ne subit plus de rotation gauche/droite : seul le canal *side* respire lentement (±4 %, mid intact) ; le lit ne subit plus de panoramique d'amplitude : seul son canal side passe par un allpass modulé (énergie conservée, mid/side indépendants). Résultat mesuré : **Δ balance ≤ 0,51 dB** en DREAMSCAPE (≤ 0,36 dB CINEMATIC, ≤ 0,17 dB DIRECTOR) ; source mono centrée : 0,000 dB.
- **Bruit de vagues / grésillement permanent** : à la source, le souffle aigu 3–7 kHz permanent est supprimé (`air_sheen` réécrite, `crystal_chimes` devient des grains rares), les LFO périodiques de vagues sont remplacés par des marches aléatoires, et plus aucun effet n'est joué en continu : scènes bornées puis **repos artistique** sans aucun effet.
- **Profondeur et mise en scène** : scènes par contexte (8 contextes × 2 styles), palettes dédiées, réverbération subtile, événements rares, et nouvelle **propagation sphérique**.

### Intelligence musicale et mise en scène (CINEMATIC, DREAMSCAPE)

- **Contexte musical estimé localement** par heuristiques explicites : calme, mélancolique, épique, intense, montée en puissance, rupture/respiration, transition, neutre — avec confiance et raison lisible. Aucune prétention de reconnaissance parfaite des émotions ; **l'incertitude donne une observation silencieuse (10–14,5 s), puis au pire une scène discrète à 1 couche**, ou rien (NO_OP).
- **Scènes bornées** : CINEMATIC 14–28 s (≤ 2 couches), DREAMSCAPE 16–28 s (≤ 3 couches), puis **repos artistique de 18–36 s sans aucun effet** (le morceau reste totalement intact). Un DROP ou un BUILD réel peut écourter le repos ; la musique reste prioritaire.
- **Sélection contextuelle** : contextes préférés/évités, intensité max, durée max, cooldown par texture et par événement, mémoire des scènes récentes, pénalité de répétition, incompatibilités, budgets stricts, Voice Anchor (textures masquant la voix ×0,05).
- **Propagation sphérique** : 4 blooms non tonaux (onde calme 7 s, propagation profonde 9,5 s, ouverture sphérique 10 s, dérive spatiale 8 s) : naissance centrée → déploiement → éloignement (passe-bas progressif) → diffusion (réflexions croisées symétriques) → disparition. Au plus 1 par scène, contextuel, jamais en DIRECTOR. **Illusion stéréo honnête, aucune prétention binaurale 3D.**

### Bibliothèque sonore

- **8 familles** : Nature, Aérien, Cristallin, Organique, Cinématographique, Spatial, Abstrait, Transition (les 12 textures existantes sont conservées, 2 réécrites, 4 blooms ajoutés ; les identifiants et palettes v0.20 sont inchangés).
- **Audit critère par critère** des 12 textures et 10 événements (utilité, qualité, répétitivité, contextes, niveau, spatial, risque de bruit parasite, coût, pertinence) dans `docs/SOUND_LIBRARY_V021.md`.
- **Qualité audio** : musique prioritaire inchangée (plafond RMS 0,35 / 0,45 / 0,50 ; ducking borné 0,8 / 1,2 / 1,5 dB ; headroom 0,955 ; limiteur de protection 0,97 avant sortie dans les deux chemins de rendu). Banc A/B : sorties sans écrêtage (−16,57 à −0,26 dBFS), limiteur actif sur 5 lignes seulement (max 0,35 dB), aucun événement ni bloom en DIRECTOR, aucun ajout après désactivation.

### DIRECTOR préservé

- **Strictement inchangé** : golden v0.20, **126 ticks identiques** ; 1 couche, aucun événement, aucun bloom, aucun traitement de la source ; 3 NO_OP sur 384 ticks du banc.

### Nouvelle interface : onglet SMART autonome

- La navigation principale devient **Home · Modes · Studio · Presets · SMART** : l'onglet **SMART** remplace « Visualiseur » et donne accès, en un appui, à SMART Immersive 2.0 (3 grandes cartes DIRECTOR / CINEMATIC / DREAMSCAPE, sélection distincte de l'activation, bouton explicite), à SMART Music Director et aux panneaux **Analyse musicale**, **Mise en scène**, **État réel des effets**, **Spatialisation sphérique**, **Réglages des styles**, diagnostic audio replié.
- **Visualiseur déplacé dans Réglages** → section « VISUALISATION » (les 6 visualiseurs restent accessibles) ; **Modes allégé** des fonctions SMART.
- États honnêtes : sélection ≠ SMART activé ≠ moteur actif ≠ style appliqué ≠ effet réellement rendu ; NO_OP, repos et observation affichés sans revendiquer d'ajout.

### Recherche open source, tests et mesures

- **Recherche open source obligatoire** : 28 dépôts GitHub examinés le 28 décembre 2026 (activité, licence, taille, langage, compatibilité Android, décisions) dans **8 domaines** → `docs/OPEN_SOURCE_V021.md`. **Aucune nouvelle dépendance** : le moteur Kotlin maison reste plus léger et sans obligation de licence (AGPL/GPL écartées : Essentia, aubio, pedalboard…).
- **Banc A/B sur 8 extraits musicaux réels libres** (6 sources Wikimedia Commons, licences vérifiées, aucun morceau commercial) couvrant calme, mélancolique, épique/orchestral, changements de dynamique, voix, électronique, stéréo large et retrait : **24 lignes CSV, 45 colonnes** (`docs/measurements/v021/`). 9 événements sélectionnés / 9 rendus et 5 blooms / 5 rendus par style de mise en scène ; 0 répétition entre scènes en CINEMATIC/DREAMSCAPE.
- **559 tests JVM, 0 échec** (75 suites, dont 28 nouveaux tests v0.21) ; suites v0.18, v0.19, v0.20 conservées vertes.
- **13 tests instrumentés Android sur émulateur API 35, 0 échec** : 8 Compose, 1 WebView réelle (`smart.html`), 1 hub réel (`EngineHub`), 3 inférence CLAP2 existants.
- **Captures réelles** extraites de l'émulateur : `docs/screenshots/v021/` (WebView arrêté / actif / désactivé).
- **Lint** : 0 erreur, 19 avertissements (aucun sur les fichiers v0.21).
- **APK Release** : `com.sonicsphere`, versionCode **28**, `0.21.0-alpha01`, `arm64-v8a`, signature v2 valide (même clé que v0.17–v0.20), 144 295 697 octets, SHA-256 `0b1e3c233e3a910dc6dd35cbcc1c87114643710338e5420999b87cf5fee03371`.
- Documentation : `AUDIT_V021.md`, `AUDIO_PIPELINE_V021.md`, `SOUND_LIBRARY_V021.md`, `AB_COMPARISONS_V021.md`, `UI_VALIDATION_V021.md`, `TEST_REPORT_V021.md`, `TEST_PROTOCOL_V021.md`, `OPEN_SOURCE_V021.md`, fiche `releases/v0.21.0-alpha01.md`.

## Compatibilité et conservation

- v0.18, v0.19 et v0.20 préservées (tags, releases, tests, modes) ; aucune régression connue sur les 559 tests JVM.
- Même clé de signature que v0.17–v0.20 : installation par-dessus possible (versionCode 28 > 27).
- Android 10 à 15 (minSdk 29, target/compile 35), `arm64-v8a` uniquement.
- Aucune nouvelle permission ; traitement 100 % local, aucune permission `INTERNET` ; aucun service cloud, aucun compte, aucune clé API.

## Non fait / limites (honnêteté)

- **Aucune écoute humaine.** Les mesures prouvent niveaux, balance, stéréo, limiteur et activité ; elles ne prouvent pas le confort ni la profondeur perçue.
- **Aucun test sur Pixel 6a / Android 16 physique** : émulateur API 35 sans audio uniquement ; protocole manuel comparatif V0.20 vs V0.21 fourni (`docs/TEST_PROTOCOL_V021.md`) avec les 3 morceaux de référence (références manuelles, absents du dépôt).
- **Aucune mesure CPU/RAM/batterie/latence sur appareil** : les coûts CPU (analyse ≈ 32–37 µs/bloc, rendu ≈ 93–156 µs/bloc, facteur ≥ 70× en moyenne) sont **JVM hors temps réel**.
- **Niveau isolé des événements** non enregistré dans le CSV (crête nominale dans les métadonnées, RMS du bus complet mesuré).
- 5 familles sur 8 n'ont qu'une texture ; bloom non déclenché sur les extraits courts sans contexte favorable (choix assumé).
- **Accessibilité** (TalkBack, contrastes, grandes polices) non testée ; **sessions longues** non mesurées ; **tests instrumentés** non rejoués en CI.
- **Workflows GitHub** à vérifier après publication ; l'APK publié est le build Release signé local (secrets de signature absents d'Actions).
- Le texte du PDF de mission fourni s'arrête au milieu du §11 : les sections suivantes, si elles existent, n'ont pas été lues.

## Téléchargement

- Release : `https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/v0.21.0-alpha01`
- APK : `https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/v0.21.0-alpha01/SonicSphere.apk`
- Somme de contrôle : `SonicSphere.apk.sha256` (asset joint) — SHA-256 `0b1e3c233e3a910dc6dd35cbcc1c87114643710338e5420999b87cf5fee03371`.
