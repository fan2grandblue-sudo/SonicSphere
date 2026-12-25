# Sonic Sphere

## [⬇️ Télécharger Sonic Sphere — APK Android](https://github.com/fan2grandblue-sudo/SonicSphere/releases/latest/download/SonicSphere.apk)

[![Dernière version](https://img.shields.io/github/v/release/fan2grandblue-sudo/SonicSphere?label=version&color=38bdf8)](https://github.com/fan2grandblue-sudo/SonicSphere/releases/latest)
[![Android CI](https://github.com/fan2grandblue-sudo/SonicSphere/actions/workflows/android-ci.yml/badge.svg?branch=main)](https://github.com/fan2grandblue-sudo/SonicSphere/actions/workflows/android-ci.yml)
[![Release](https://img.shields.io/badge/release-GitHub-8b5cf6)](https://github.com/fan2grandblue-sudo/SonicSphere/releases/latest)

**APK Release signé** (schéma de signature APK v2, non debuggable) · Android 10 à 15 (API 29–35) · 19 084 498 octets · paquet `com.sonicsphere` · version `0.2.0-alpha01` (versionCode 2).

**Sonic Sphere** est une application Android d'amélioration sonore, de spatialisation audio, de mixage dynamique et d'analyse locale du signal. C'est un **moteur DSP réel** écrit en Kotlin : 22 blocs de traitement, 29 modes statiques dont les quatre préréglages **Concert, Cinéma, Gaming et Focus**, 2 modes d'automatisation (MIX et SMART), Auto EQ, basses adaptatives, profils casques génériques, profils import/export, un overlay flottant et deux widgets d'écran d'accueil. Le traitement est **100 % local** : l'application ne demande même pas la permission `INTERNET`.

**Dépôt public :** [github.com/fan2grandblue-sudo/SonicSphere](https://github.com/fan2grandblue-sudo/SonicSphere) — **Dernière release :** [v0.2.0-alpha01](https://github.com/fan2grandblue-sudo/SonicSphere/releases/latest) — **Téléchargement direct :** [`SonicSphere.apk`](https://github.com/fan2grandblue-sudo/SonicSphere/releases/latest/download/SonicSphere.apk).

> ⚠️ **État du projet : alpha `0.2.0-alpha01`, non validée sur appareil.** L'APK release est construit, signé et vérifié statiquement (signature v2, package, version, activité de lancement, absence de `debuggable`). L'application n'a **pas encore été lancée sur un téléphone ou un émulateur Android** (aucun appareil dans l'environnement de développement) : le test physique d'installation et de démarrage reste à faire. La release `v0.2.0-alpha01` est publiée comme release GitHub normale (et non comme pré-release) uniquement pour que le lien stable `/releases/latest/download/SonicSphere.apk` fonctionne ; elle reste une **alpha** avec les limites listées ci-dessous. L'ancienne pré-release de test `v0.1.0-alpha01` (APK debug) est conservée dans l'historique.

## Installer sur Android

1. Touchez **[Télécharger Sonic Sphere — APK Android](https://github.com/fan2grandblue-sudo/SonicSphere/releases/latest/download/SonicSphere.apk)** : le téléchargement du fichier `SonicSphere.apk` démarre directement.
2. Ouvrez le fichier téléchargé (Notifications ou dossier Téléchargements). Si Android le demande, autorisez l'installation d'applications depuis cette source (navigateur ou gestionnaire de fichiers).
3. Touchez **Installer**, puis ouvrez **Sonic Sphere** depuis son icône.
4. Au premier lancement, appuyez sur **Lecture** pour entendre le morceau de démonstration interne (aucune permission nécessaire). Les autres sources (WAV, capture externe) et l'overlay se règlent dans l'onglet **Réglages**.

Mise à jour : installez le nouvel APK par-dessus l'ancien (même clé de signature). Désinstallation : appui long sur l'icône → Désinstaller. Compatibilité : Android 10 (API 29) à Android 15 (API 35) ; processeurs arm64-v8a, armeabi-v7a, x86 et x86_64. Vérification de l'empreinte : `SHA-256 = 5ac3b14622dfe032fc5a3ed9544d3ffb873ba5f09eb0c30e918ddd29e3eaf968` (le fichier `.sha256` est joint à la release).

## Statut honnête par fonctionnalité

Statuts utilisés : **TERMINÉE ET TESTÉE** (validée par des tests automatisés exécutés), **IMPLÉMENTÉE MAIS NON VALIDÉE** (code écrit, compile, mais pas testé sur appareil), **PARTIELLE**, **ABSENTE**, **IMPOSSIBLE OU LIMITÉE PAR ANDROID / LE MATÉRIEL**, **NON COMMENCÉE**.

> Résultats réels du 25/12/2026 (version `0.2.0-alpha01`) : **148 tests JVM exécutés, 148 réussis, 0 échec, 0 ignoré** (15 classes) ; lint **0 erreur, 11 avertissements** en local (3 informations) ; APK debug 25 475 641 octets ; **APK release signé** 19 084 498 octets (SHA-256 `5ac3b146…f968`), signature v2 vérifiée par `apksigner`, `zipalign` OK. Détails et limites dans [docs/FEATURE_AUDIT.md](docs/FEATURE_AUDIT.md) et [docs/SESSION_HANDOFF.md](docs/SESSION_HANDOFF.md).

| Fonctionnalité | Statut | Remarque |
|---|---|---|
| Moteur DSP (filtres, EQ, compresseur, limiteur, réverbe, widening, crossfeed, basses, Haas, Auto EQ) | TERMINÉE ET TESTÉE (JVM) | Tests unitaires sur signaux synthétiques ; pas de mesure sur appareil réel |
| Bypass A/B (original / traité) | TERMINÉE ET TESTÉE (JVM) | Bypass vrai avec fondu court : sortie = entrée une fois le fondu terminé ; bascule accessible depuis Accueil, Diagnostic, notification, overlay et widgets |
| Modes 3D, 4D, 8D, 16D, Immersive 360 | TERMINÉE ET TESTÉE (JVM) | Comportements distincts mesurés dans les tests ; à écouter sur appareil |
| Profil immersif « Atmos-inspired » | TERMINÉE ET TESTÉE (JVM) | Profil indépendant, **non certifié Dolby**, aucun décodage Dolby Atmos |
| Ambisonics FOA (W/X/Y) | TERMINÉE ET TESTÉE (JVM) | Ordre 1, 2D, sortie stéréo/binaurale ; pas de lecture de fichiers AmbiX |
| Binaural / HRTF | PARTIELLE | Modèle « HRTF-lite » (ITD, ombre de tête, distance) ; pas de jeu HRTF mesuré (SOFA) |
| Préréglages intégrés Concert, Cinéma, Gaming, Focus | TERMINÉE ET TESTÉE (JVM) | 4 préréglages accessibles en un toucher sur l'Accueil ; chacun applique de vraies couches DSP (tests dédiés `fourBuiltInPresetsCarryRealDspLayers` + distinctivité) ; à écouter sur appareil |
| 22 types de couches, 29 modes | TERMINÉE ET TESTÉE (JVM) | Voir [docs/DSP_ENGINE.md](docs/DSP_ENGINE.md) |
| Basses adaptatives (`ADAPTIVE_BASS`, mode Adaptive Bass) | TERMINÉE ET TESTÉE (JVM) | Shelf 90 Hz piloté par la part d'énergie sous 120 Hz (0,4 s / 0,8 s, +9 dB max) ; tests processeur + moteur ; pas d'écoute réelle |
| Auto EQ | TERMINÉE ET TESTÉE (JVM) pour l'algorithme ; IMPLÉMENTÉE MAIS NON VALIDÉE pour l'interface | Mesure 10 bandes du signal, correction bornée ±3,5 dB appliquée dans une couche Graphic EQ (mode CUSTOM) ; bouton dans SMART ; ce n'est pas une calibration de casque mesurée |
| Profils casques | TERMINÉE ET TESTÉE (JVM) | 5 profils génériques (`hp_*`) par catégorie de casque ; Android ne donne pas le modèle exact : ce ne sont pas des courbes mesurées |
| Mixage libre de couches + détection de conflits | TERMINÉE ET TESTÉE (JVM) | Avertit et propose une correction, ne modifie jamais silencieusement |
| MIX (automatisation par règles) | TERMINÉE ET TESTÉE (JVM) | Crossfades, anti-oscillation, pause, verrou, retour manuel, historique |
| SMART (analyse locale + décisions expliquées) | TERMINÉE ET TESTÉE (JVM) | Règles déterministes, hystérésis, confiance, historique, verrouillage |
| Profils : créer, modifier, renommer, supprimer (confirmation), favoris, export/import | TERMINÉE ET TESTÉE (JVM) | « Modifier » charge le profil dans Modes ; « Enregistrer l'état actuel » peut remplacer un profil ; export/import d'un profil ou de tous les profils ; JSON versionné validé |
| Conservation des réglages après redémarrage | TERMINÉE ET TESTÉE (JVM) pour le codec ; IMPLÉMENTÉE MAIS NON VALIDÉE pour le redémarrage réel | Profil, mode actif, intensité, gain, bypass, couches CUSTOM (enregistrées à chaque édition) et réglages MIX/SMART stockés dans les SharedPreferences privées ; redémarrage réel à vérifier sur appareil |
| Visualiseur audio « 3D » | IMPLÉMENTÉE MAIS NON VALIDÉE | Sphère 2D (Canvas) alimentée par les positions réelles des sources et le spectre FFT du moteur ; pas de rendu stéréoscopique |
| Suivi de tête (head tracking) | IMPOSSIBLE OU LIMITÉE PAR ANDROID / LE MATÉRIEL | Aucune API Android standard n'expose l'orientation d'un casque à suivi de tête ; nécessite un matériel compatible et un SDK propriétaire. Non simulé, non revendiqué |
| Interface Compose (8 écrans) | IMPLÉMENTÉE MAIS NON VALIDÉE | Compile ; non ouverte sur appareil |
| Lecture audio interne (synthé de démo, sinusoïde, WAV) | IMPLÉMENTÉE MAIS NON VALIDÉE | `AudioTrack` 48 kHz, blocs de 256 échantillons ; parseur WAV testé en JVM |
| Capture externe (`AudioPlaybackCapture`, bêta) | IMPLÉMENTÉE MAIS NON VALIDÉE | Consentement obligatoire ; restrictions Android documentées ; latence/écho non mesurés |
| Overlay flottant | IMPLÉMENTÉE MAIS NON VALIDÉE | Permission `SYSTEM_ALERT_WINDOW`, bulle/panneau, déplacement mémorisé |
| Widgets d'écran d'accueil (compact + étendu) | IMPLÉMENTÉE MAIS NON VALIDÉE | `RemoteViews`, 2 fournisseurs, actions directes |
| Service de premier plan | IMPLÉMENTÉE MAIS NON VALIDÉE | Types `mediaPlayback` et `mediaProjection` |
| APK Release signé | TERMINÉE (construction et vérification statique) | `./gradlew assembleRelease` avec clé locale ; signature v2, non debuggable, activité de lancement `com.sonicsphere.ui.MainActivity` vérifiés ; non installé sur appareil |
| Tests instrumentés Android / validation sur appareil | NON COMMENCÉE | Pas d'appareil ni d'émulateur dans l'environnement |
| CI GitHub Actions (`Android CI`) | TERMINÉE ET TESTÉE | `.github/workflows/android-ci.yml` : tests JVM, lint, APK debug, **APK release**, artefacts ; badge et onglet Actions |
| Workflow `Android Release` (tag → build signé → release) | PRÉPARÉ, NON EXÉCUTÉ EN MODE SIGNÉ | `.github/workflows/android-release.yml` prêt (checkout du tag, vérification `apksigner`, `gh release upload`) ; déclenché par le tag `v0.2.0-alpha01`, il s'est arrêté proprement avec une notice (4 secrets de signature GitHub absents ; voir docs/BUILD_AND_INSTALL.md §4 et §7) |
| Dépôt GitHub, tag, release `v0.2.0-alpha01` | TERMINÉE | Dépôt public [fan2grandblue-sudo/SonicSphere](https://github.com/fan2grandblue-sudo/SonicSphere), branche `main`, tag annoté `v0.2.0-alpha01`, release avec `SonicSphere.apk` et `.sha256` |

## Fonctionnalités principales

- **Moteur temps réel** : graphe DSP préalloué, zéro allocation dans le rendu, paramètres lissés, limiteur de sécurité obligatoire, garde NaN/Inf.
- **Préréglages intégrés** : **Concert** (spatialisation, réverbération de salle, élargissement léger, clarté vocale), **Cinéma** (spatialisation + champ immersif, EQ dialogue, compresseur 3:1, réverbération courte), **Gaming** (binaural, présence 3,5 kHz, compresseur doux, crossfeed discret, sans réverbération), **Focus** (clarté vocale, compression douce, crossfeed, sans mouvement). Un toucher sur l'Accueil, couches complètes dans Modes.
- **Modes centraux** : Original/Bypass, 3D Spatial, 4D Motion, 8D Orbit, 16D Multilayer (4 couches spatiales réelles), Immersive 360 (Atmos-inspired), Binaural, Ambisonics FOA.
- **Tonalité et dynamique** : EQ graphique 10 bandes, Bass Enhancement (shelf + harmoniques), **Adaptive Bass** (basses adaptatives), Treble/Detail, Vocal Clarity, Dialogue/Podcast, Compressor, Limiter/Peak Guard, Loudness Balance, Crossfeed, Stereo Widening.
- **Espace et ambiance** : Reverb/Room, Concert/Live, Cinema, **Gaming**, Ambient/Atmosphere, Focus, Night/Low-level.
- **Adaptatif et libre** : Headphone Adapt (selon le type de sortie détecté), Adaptive Audio, Custom.
- **MIX** : scènes ordonnées ou aléatoires contrôlées, tempo (stable → expérimental), intensités min/max, durée de transition, courbe (linéaire, puissance constante, S), imprévisibilité, transitions autorisées/interdites, pause, verrouillage, retour manuel.
- **SMART** : RMS, crête, crête facteur, énergie par bandes (10 bandes d'octave), centroïde spectral, flux spectral, transitoires, tempo estimé, silences, modulation syllabique, heuristique de voix, clipping, signal faible → décision expliquée avec confiance, hystérésis et anti-oscillation. **Auto EQ** : mesure 10 bandes puis correction bornée ±3,5 dB dans une couche Graphic EQ.
- **Profils** : favoris, création, **modification** (charger → éditer les couches → remplacer), duplication, renommage, suppression, **profils casques génériques**, export/import d'un profil ou de tous les profils (JSON versionné, aucune exécution de code), persistance des couches CUSTOM et des réglages MIX/SMART.
- **Visualiseur** : sources virtuelles et positions réelles du moteur, spectre FFT du signal de sortie, niveaux et réduction de gain.

## Les 29 modes statiques

Chaque mode est un préréglage de couches DSP réelles (`core/modes/Modes.kt`). Détail des couches : [docs/DSP_ENGINE.md](docs/DSP_ENGINE.md).

- **Origine (1)** : Original / Bypass.
- **Spatial (7)** : 3D Spatial, 4D Motion, 8D Orbit, 16D Multilayer (4 couches spatiales réelles), Immersive 360 (Atmos-inspired, non certifié Dolby), Binaural / Headphone 3D, Ambisonics FOA.
- **Tonalité (6)** : Graphic EQ, Bass Enhancement, Adaptive Bass, Treble / Detail, Vocal Clarity, Dialogue / Podcast.
- **Dynamique (3)** : Compressor, Limiter / Peak Guard, Loudness Balance.
- **Stéréo (2)** : Crossfeed, Stereo Widening.
- **Espace (7)** : Reverb / Room, Concert / Live, Cinema, Gaming, Ambient / Atmosphere, Focus, Night / Low-level.
- **Adaptatif et libre (3)** : Headphone Adapt, Adaptive Audio, Custom.

Deux modes d'automatisation s'ajoutent aux 29 modes statiques : **MIX** (scènes, transitions, anti-oscillation) et **SMART** (analyse locale, décisions expliquées, Auto EQ).

## Architecture en un coup d'œil

```
app/src/main/java/com/sonicsphere/
├── core/                 Kotlin pur, testable sur JVM, aucune dépendance Android
│   ├── dsp/              Biquads, EQ, compresseur, limiteur, réverbe, widening, crossfeed, Haas, basses, AdaptiveBass, AutoEq
│   ├── spatial/          Panneur binaural (ITD/ombre de tête), trajectoires, Ambisonics FOA, Immersive 360
│   ├── engine/           Modèle (22 types d'effets), EngineCore, détection de conflits
│   ├── modes/            29 modes statiques
│   ├── mix/              Moteur MIX (scènes, crossfades, anti-oscillation)
│   ├── smart/            Analyseur de signal (10 bandes) + moteur de décision SMART
│   └── profiles/         Profils, codec JSON versionné, magasin local (modes, démos, profils casques)
├── audio/                Sources (synthé démo, sinusoïde, WAV), route de sortie, capture externe (bêta)
├── service/              EngineHub (cerveau), AudioService (service de premier plan)
├── overlay/              OverlayService (bulle + panneau flottant)
├── widget/               SonicWidgetProvider (compact) et SonicWidgetWideProvider (étendu)
└── ui/                   Interface Jetpack Compose (8 écrans)
```

Détails : [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Démarrage rapide (développement)

Prérequis : JDK 17, Android SDK (plateforme 35, build-tools 35.0.0), Gradle wrapper fourni.

```bash
# Tests unitaires JVM (cœur DSP, MIX, SMART, Auto EQ, profils)
./gradlew testDebugUnitTest

# Lint + APK de debug + APK de release
./gradlew lintDebug assembleDebug assembleRelease
# APK debug   : app/build/outputs/apk/debug/app-debug.apk
# APK release : app/build/outputs/apk/release/app-release.apk (signé si keystore configuré)

# Installation (appareil avec débogage USB)
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Sans clé de signature configurée, `assembleRelease` produit `app-release-unsigned.apk` (non installable tel quel). Guide complet (signature, secrets CI, release) : [docs/BUILD_AND_INSTALL.md](docs/BUILD_AND_INSTALL.md).

## Télécharger l'alpha

- **Release actuelle : [v0.2.0-alpha01](https://github.com/fan2grandblue-sudo/SonicSphere/releases/latest)** — APK Release signé **[`SonicSphere.apk`](https://github.com/fan2grandblue-sudo/SonicSphere/releases/latest/download/SonicSphere.apk)** (19 084 498 octets, SHA-256 `5ac3b14622dfe032fc5a3ed9544d3ffb873ba5f09eb0c30e918ddd29e3eaf968`), plus `SonicSphere.apk.sha256`. **Alpha non validée sur appareil.**
- **Ancienne pré-release de test : [v0.1.0-alpha01](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/v0.1.0-alpha01)** — APK debug `sonic-sphere-0.1.0-alpha01-debug-test.apk` (25 426 489 octets, SHA-256 `d6de8ae702cbacd46a87ea6eae68af07c78d45d21b04b95f4e4a71c5e14bdee3`), conservée dans l'historique.
- Installation : voir [Installer sur Android](#installer-sur-android) ou `adb install -r SonicSphere.apk`.

## Feuille de route

1. **P0 — Publication** : **faite le 25/12/2026** — dépôt public [SonicSphere](https://github.com/fan2grandblue-sudo/SonicSphere), `main` publiée, CI verte, tag `v0.1.0-alpha01` et pré-release de test, puis `v0.2.0-alpha01` avec APK Release signé et lien de téléchargement stable.
2. **P1 — Validation sur appareil** : checklist manuelle (installation de l'APK release, lancement, sources internes, bypass, 29 modes, préréglages, MIX longue durée, SMART, Auto EQ, routes audio, focus/appels, overlay, widgets, capture externe, batterie) et tests instrumentés.
3. **P2 — Renforcement** : reconfiguration de route propre, HRTF mesuré, éditeur MIX, file de lecture WAV/OGG/MP3, profils casques mesurés, Auto EQ avec cible configurable, réduction de taille de l'APK release (R8).
4. **P3 — Évolutions** : NDK/Oboe si les mesures le justifient, Ambisonics d'ordre supérieur, suivi de tête si un matériel + SDK compatibles sont disponibles, client desktop, modules Gradle séparés.
5. **Non prévu** : traitement audio système global, décodage Dolby Atmos, séparation d'instruments, cloud, contournement DRM/sandbox/permissions, simulation factice du suivi de tête.

Détails : [docs/ROADMAP.md](docs/ROADMAP.md).

## Documentation

- [Audit fonctionnel et correctifs (0.2.0-alpha01)](docs/FEATURE_AUDIT.md)
- [Notes de version 0.2.0-alpha01](docs/releases/v0.2.0-alpha01.md)
- [Architecture](docs/ARCHITECTURE.md)
- [Moteur DSP](docs/DSP_ENGINE.md)
- [Audio spatial](docs/SPATIAL_AUDIO.md)
- [Mode MIX](docs/MIX_MODE.md)
- [Mode SMART](docs/SMART_MODE.md)
- [Compatibilité audio Android (limites honnêtes)](docs/ANDROID_AUDIO_COMPATIBILITY.md)
- [Overlay et widgets](docs/OVERLAY_AND_WIDGET.md)
- [Tests](docs/TESTING.md)
- [Compilation, signature et installation](docs/BUILD_AND_INSTALL.md)
- [Audit open source et licences](docs/OPEN_SOURCE_AUDIT.md)
- [Feuille de route](docs/ROADMAP.md)
- [Passation de session](docs/SESSION_HANDOFF.md)
- [Journal des modifications](CHANGELOG.md)

## Limites Android (à lire avant d'utiliser la capture externe)

Sonic Sphere **ne peut pas** modifier globalement le son de toutes les applications Android sans restriction. Android ne fournit aucun moyen officiel à une application ordinaire de s'insérer dans la sortie audio système. L'application traite :

- **A. Ses propres flux** (synthé de démo, sinusoïde, WAV importé) : fonctionne toujours, c'est le chemin de validation du moteur.
- **B. Certaines sources externes compatibles** avec `AudioPlaybackCapture` (Android 10+, consentement à chaque session, applications sources qui autorisent la capture, usages `MEDIA`/`GAME`/`UNKNOWN`) : **bêta**, le son original continue d'être joué par l'application source, ce qui peut créer écho/retard ; aucun contournement de DRM, de sandbox ou de permission.
- **C. Traitement système global** : **non fourni**. Aucune promesse de ce type n'est faite.

**Suivi de tête** : non fourni. Android n'expose aucune API standard pour l'orientation d'un casque à suivi de tête ; cela demande un matériel compatible et un SDK propriétaire. Le rendu binaural reste donc fixe par rapport à la tête de l'auditeur.

Tout est détaillé dans [docs/ANDROID_AUDIO_COMPATIBILITY.md](docs/ANDROID_AUDIO_COMPATIBILITY.md).

## Confidentialité

- Traitement 100 % local, aucune permission réseau demandée (`INTERNET` absente du manifeste).
- Aucun audio envoyé à un serveur, aucun enregistrement caché.
- Les profils et réglages restent dans le stockage privé de l'application ; l'export est explicite.
- La capture externe nécessite `RECORD_AUDIO` et le consentement système `MediaProjection` à chaque session.
- Le volume matériel n'est jamais modifié automatiquement.

## Licence et marques

Code sous licence [Apache License 2.0](LICENSE). Voir [NOTICE](NOTICE) pour les composants tiers.

**Dolby et Dolby Atmos sont des marques de Dolby Laboratories.** Sonic Sphere n'est ni affilié, ni certifié, ni approuvé par Dolby. Le mode « Immersive 360 (Atmos-inspired) » est un profil de traitement stéréo indépendant qui ne décode aucun flux Dolby Atmos.
