# Sonic Sphere

[![Android CI](https://github.com/fan2grandblue-sudo/SonicSphere/actions/workflows/android-ci.yml/badge.svg?branch=main)](https://github.com/fan2grandblue-sudo/SonicSphere/actions/workflows/android-ci.yml)

Application Android d'amélioration sonore, de spatialisation audio, de mixage dynamique et d'analyse locale du signal.

Sonic Sphere est un **moteur DSP réel** écrit en Kotlin : 21 blocs de traitement, 27 modes statiques, 2 modes d'automatisation (MIX et SMART), des profils import/export, un overlay flottant et deux widgets d'écran d'accueil. Le traitement est **100 % local** : l'application ne demande même pas la permission `INTERNET`.

**Dépôt public :** [github.com/fan2grandblue-sudo/SonicSphere](https://github.com/fan2grandblue-sudo/SonicSphere) — **pré-release de test :** [v0.1.0-alpha01](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/v0.1.0-alpha01) (APK debug non destiné à la distribution finale).

> **État du projet : alpha `0.1.0-alpha01`.** Le noyau DSP, MIX, SMART, les profils et la couche Android sont implémentés. Les tests unitaires JVM couvrent le cœur ; l'application n'a **pas encore été validée sur un appareil ou un émulateur Android** (aucun appareil dans l'environnement de développement). Voir la table de statut ci-dessous et [docs/SESSION_HANDOFF.md](docs/SESSION_HANDOFF.md) pour les résultats réels d'exécution.

## Statut honnête par fonctionnalité

Statuts utilisés : **TERMINÉE ET TESTÉE** (validée par des tests automatisés exécutés), **IMPLÉMENTÉE MAIS NON VALIDÉE** (code écrit, compile, mais pas testé sur appareil), **PARTIELLE**, **NON COMMENCÉE**, **BLOQUÉE**.

> Résultats réels du 25/12/2026 (après revue de code de la couche Android) : **135 tests JVM exécutés, 135 réussis, 0 échec, 0 ignoré** ; lint **0 erreur, 11 avertissements** en local (12 sur le runner CI, qui ajoute `OldTargetApi`) ; APK debug de 25,4 Mo généré. La CI GitHub Actions [`Android CI`](https://github.com/fan2grandblue-sudo/SonicSphere/actions/runs/51848391495) est **verte** sur `main` (run `51848391495` : `testDebugUnitTest`, `lintDebug`, `assembleDebug`). Les corrections de la revue sont dans le commit `fix(android): stabilize audio service, capture and UI synchronization`. Détails et limites dans [docs/SESSION_HANDOFF.md](docs/SESSION_HANDOFF.md).

| Fonctionnalité | Statut | Remarque |
|---|---|---|
| Moteur DSP (filtres, EQ, compresseur, limiteur, réverbe, widening, crossfeed, basses, Haas) | TERMINÉE ET TESTÉE (JVM) | Tests unitaires sur signaux synthétiques ; pas de mesure sur appareil réel |
| Bypass A/B | TERMINÉE ET TESTÉE (JVM) | Bypass vrai : sortie = entrée une fois le fondu terminé |
| Modes 3D, 4D, 8D, 16D, Immersive 360 | TERMINÉE ET TESTÉE (JVM) | Comportements distincts mesurés dans les tests ; à écouter sur appareil |
| Profil immersif « Atmos-inspired » | TERMINÉE ET TESTÉE (JVM) | Profil indépendant, **non certifié Dolby**, aucun décodage Dolby Atmos |
| Ambisonics FOA (W/X/Y) | TERMINÉE ET TESTÉE (JVM) | Ordre 1, 2D, sortie stéréo/binaurale ; pas de lecture de fichiers AmbiX |
| Binaural / HRTF | PARTIELLE | Modèle « HRTF-lite » (ITD, ombre de tête, distance) ; pas de jeu HRTF mesuré (SOFA) |
| 21 types de couches, 27 modes | TERMINÉE ET TESTÉE (JVM) | Voir [docs/DSP_ENGINE.md](docs/DSP_ENGINE.md) |
| Mixage libre de couches + détection de conflits | TERMINÉE ET TESTÉE (JVM) | Avertit et propose une correction, ne modifie jamais silencieusement |
| MIX (automatisation par règles) | TERMINÉE ET TESTÉE (JVM) | Crossfades, anti-oscillation, pause, verrou, retour manuel, historique |
| SMART (analyse locale + décisions expliquées) | TERMINÉE ET TESTÉE (JVM) | Règles déterministes, hystérésis, confiance, historique, verrouillage |
| Profils (sauvegarde, favoris, import/export JSON versionné) | TERMINÉE ET TESTÉE (JVM) | Format v1, migration v0, validation stricte |
| Interface Compose (8 écrans) | IMPLÉMENTÉE MAIS NON VALIDÉE | Compile ; non ouverte sur appareil |
| Lecture audio interne (synthé de démo, sinusoïde, WAV) | IMPLÉMENTÉE MAIS NON VALIDÉE | `AudioTrack` 48 kHz, blocs de 256 échantillons ; parseur WAV testé en JVM |
| Capture externe (`AudioPlaybackCapture`, bêta) | IMPLÉMENTÉE MAIS NON VALIDÉE | Consentement obligatoire ; restrictions Android documentées ; latence/écho non mesurés |
| Overlay flottant | IMPLÉMENTÉE MAIS NON VALIDÉE | Permission `SYSTEM_ALERT_WINDOW`, bulle/panneau, déplacement mémorisé |
| Widgets d'écran d'accueil (compact + étendu) | IMPLÉMENTÉE MAIS NON VALIDÉE | `RemoteViews`, 2 fournisseurs, actions directes |
| Service de premier plan | IMPLÉMENTÉE MAIS NON VALIDÉE | Types `mediaPlayback` et `mediaProjection` |
| Tests instrumentés Android / validation sur appareil | NON COMMENCÉE | Pas d'appareil ni d'émulateur dans l'environnement |
| CI GitHub Actions | TERMINÉE ET TESTÉE | Workflow `.github/workflows/android-ci.yml` exécuté sur GitHub : [run `51848391495`](https://github.com/fan2grandblue-sudo/SonicSphere/actions/runs/51848391495) **réussi** (`testDebugUnitTest`, `lintDebug`, `assembleDebug`, artefacts publiés ; 135 tests, 0 échec, lint 0 erreur) |
| Dépôt GitHub `SonicSphere`, tag et pré-release | TERMINÉE | Dépôt public [fan2grandblue-sudo/SonicSphere](https://github.com/fan2grandblue-sudo/SonicSphere), branche `main` ([`bccc8df`](https://github.com/fan2grandblue-sudo/SonicSphere/commit/bccc8df6b7b685de8a38ced8a1e9f22cbe037b16)), tag annoté `v0.1.0-alpha01`, [pré-release de test](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/v0.1.0-alpha01) avec APK debug clairement étiqueté |

## Fonctionnalités principales

- **Moteur temps réel** : graphe DSP préalloué, zéro allocation dans le rendu, paramètres lissés, limiteur de sécurité obligatoire, garde NaN/Inf.
- **Modes centraux** : Original/Bypass, 3D Spatial, 4D Motion, 8D Orbit, 16D Multilayer (4 couches spatiales réelles), Immersive 360 (Atmos-inspired), Binaural, Ambisonics FOA.
- **Tonalité et dynamique** : EQ graphique 10 bandes, Bass Enhancement (shelf + harmoniques), Treble/Detail, Vocal Clarity, Dialogue/Podcast, Compressor, Limiter/Peak Guard, Loudness Balance, Crossfeed, Stereo Widening.
- **Espace et ambiance** : Reverb/Room, Concert/Live, Cinema, Ambient/Atmosphere, Focus, Night/Low-level.
- **Adaptatif et libre** : Headphone Adapt (selon le type de sortie détecté), Adaptive Audio, Custom.
- **MIX** : scènes ordonnées ou aléatoires contrôlées, tempo (stable → expérimental), intensités min/max, durée de transition, courbe (linéaire, puissance constante, S), imprévisibilité, transitions autorisées/interdites, pause, verrouillage, retour manuel.
- **SMART** : RMS, crête, crête facteur, énergie par bandes, centroïde spectral, flux spectral, transitoires, tempo estimé, silences, modulation syllabique, heuristique de voix, clipping, signal faible → décision expliquée avec confiance, hystérésis et anti-oscillation.
- **Profils** : favoris, création, duplication, renommage, suppression, export/import JSON validé (aucune exécution de code).
- **Visualiseur** : sources virtuelles et positions réelles du moteur, spectre FFT du signal de sortie, niveaux et réduction de gain.

## Les 27 modes statiques

Chaque mode est un préréglage de couches DSP réelles (`core/modes/Modes.kt`). Détail des couches : [docs/DSP_ENGINE.md](docs/DSP_ENGINE.md).

- **Origine (1)** : Original / Bypass.
- **Spatial (7)** : 3D Spatial, 4D Motion, 8D Orbit, 16D Multilayer (4 couches spatiales réelles), Immersive 360 (Atmos-inspired, non certifié Dolby), Binaural / Headphone 3D, Ambisonics FOA.
- **Tonalité (5)** : Graphic EQ, Bass Enhancement, Treble / Detail, Vocal Clarity, Dialogue / Podcast.
- **Dynamique (3)** : Compressor, Limiter / Peak Guard, Loudness Balance.
- **Stéréo (2)** : Crossfeed, Stereo Widening.
- **Espace (6)** : Reverb / Room, Concert / Live, Cinema, Ambient / Atmosphere, Focus, Night / Low-level.
- **Adaptatif et libre (3)** : Headphone Adapt, Adaptive Audio, Custom.

Deux modes d'automatisation s'ajoutent aux 27 modes statiques : **MIX** (scènes, transitions, anti-oscillation) et **SMART** (analyse locale et décisions expliquées).

## Architecture en un coup d'œil

```
app/src/main/java/com/sonicsphere/
├── core/                 Kotlin pur, testable sur JVM, aucune dépendance Android
│   ├── dsp/              Biquads, EQ, compresseur, limiteur, réverbe, widening, crossfeed, Haas, basses
│   ├── spatial/          Panneur binaural (ITD/ombre de tête), trajectoires, Ambisonics FOA, Immersive 360
│   ├── engine/           Modèle (21 types d'effets), EngineCore, détection de conflits
│   ├── modes/            27 modes statiques
│   ├── mix/              Moteur MIX (scènes, crossfades, anti-oscillation)
│   ├── smart/            Analyseur de signal + moteur de décision SMART
│   └── profiles/         Profils, codec JSON versionné, magasin local
├── audio/                Sources (synthé démo, sinusoïde, WAV), route de sortie, capture externe (bêta)
├── service/              EngineHub (cerveau), AudioService (service de premier plan)
├── overlay/              OverlayService (bulle + panneau flottant)
├── widget/               SonicWidgetProvider (compact) et SonicWidgetWideProvider (étendu)
└── ui/                   Interface Jetpack Compose (8 écrans)
```

Détails : [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Démarrage rapide

Prérequis : JDK 17, Android SDK (plateforme 35, build-tools 35.0.0), Gradle wrapper fourni.

```bash
# Tests unitaires JVM (cœur DSP, MIX, SMART, profils)
./gradlew testDebugUnitTest

# Lint + APK de debug
./gradlew lintDebug assembleDebug
# APK : app/build/outputs/apk/debug/app-debug.apk

# Installation (appareil avec débogage USB)
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Guide complet : [docs/BUILD_AND_INSTALL.md](docs/BUILD_AND_INSTALL.md).

## Télécharger l'alpha de test (APK debug)

- [Pré-release `v0.1.0-alpha01`](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/v0.1.0-alpha01) — **alpha non validée sur appareil, non destinée à la distribution finale**.
- APK : [`sonic-sphere-0.1.0-alpha01-debug-test.apk`](https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/v0.1.0-alpha01/sonic-sphere-0.1.0-alpha01-debug-test.apk) (25 426 489 octets, SHA-256 `d6de8ae702cbacd46a87ea6eae68af07c78d45d21b04b95f4e4a71c5e14bdee3`), construit par la CI.
- Installation : `adb install -r sonic-sphere-0.1.0-alpha01-debug-test.apk`.

## Feuille de route

1. **P0 — Publication** : **faite le 25/12/2026** — dépôt public [SonicSphere](https://github.com/fan2grandblue-sudo/SonicSphere), `main` publiée, CI verte ([run `51848391495`](https://github.com/fan2grandblue-sudo/SonicSphere/actions/runs/51848391495)), tag `v0.1.0-alpha01` et pré-release de test (APK debug non destiné à la distribution finale). La release finale reste conditionnée à la validation sur appareil (P1).
2. **P1 — Validation sur appareil** : checklist manuelle (sources internes, bypass, 27 modes, MIX longue durée, SMART, routes audio, focus/appels, overlay, widgets, capture externe, batterie) et tests instrumentés.
3. **P2 — Renforcement** : reconfiguration de route propre, HRTF mesuré, éditeur MIX, éditeur de profils, visualiseur enrichi, file de lecture WAV/OGG/MP3.
4. **P3 — Évolutions** : NDK/Oboe si les mesures le justifient, Ambisonics d'ordre supérieur, suivi de tête, client desktop, modules Gradle séparés.
5. **Non prévu** : traitement audio système global, décodage Dolby Atmos, séparation d'instruments, cloud, contournement DRM/sandbox/permissions.

Détails : [docs/ROADMAP.md](docs/ROADMAP.md).

## Documentation

- [Architecture](docs/ARCHITECTURE.md)
- [Moteur DSP](docs/DSP_ENGINE.md)
- [Audio spatial](docs/SPATIAL_AUDIO.md)
- [Mode MIX](docs/MIX_MODE.md)
- [Mode SMART](docs/SMART_MODE.md)
- [Compatibilité audio Android (limites honnêtes)](docs/ANDROID_AUDIO_COMPATIBILITY.md)
- [Overlay et widgets](docs/OVERLAY_AND_WIDGET.md)
- [Tests](docs/TESTING.md)
- [Compilation et installation](docs/BUILD_AND_INSTALL.md)
- [Audit open source et licences](docs/OPEN_SOURCE_AUDIT.md)
- [Feuille de route](docs/ROADMAP.md)
- [Passation de session](docs/SESSION_HANDOFF.md)
- [Journal des modifications](CHANGELOG.md)

## Limites Android (à lire avant d'utiliser la capture externe)

Sonic Sphere **ne peut pas** modifier globalement le son de toutes les applications Android sans restriction. Android ne fournit aucun moyen officiel à une application ordinaire de s'insérer dans la sortie audio système. L'application traite :

- **A. Ses propres flux** (synthé de démo, sinusoïde, WAV importé) : fonctionne toujours, c'est le chemin de validation du moteur.
- **B. Certaines sources externes compatibles** avec `AudioPlaybackCapture` (Android 10+, consentement à chaque session, applications sources qui autorisent la capture, usages `MEDIA`/`GAME`/`UNKNOWN`) : **bêta**, le son original continue d'être joué par l'application source, ce qui peut créer écho/retard ; aucun contournement de DRM, de sandbox ou de permission.
- **C. Traitement système global** : **non fourni**. Aucune promesse de ce type n'est faite.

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
