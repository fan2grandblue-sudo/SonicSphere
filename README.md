# Sonic Sphere

## ⬇️ [**TÉLÉCHARGER SONIC SPHERE**](https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/v0.18.0-alpha01/SonicSphere.apk)

[![Version publiée](https://img.shields.io/badge/version-0.18.0--alpha01-38bdf8)](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/v0.18.0-alpha01)
[![Android CI](https://github.com/fan2grandblue-sudo/SonicSphere/actions/workflows/android-ci.yml/badge.svg?branch=main)](https://github.com/fan2grandblue-sudo/SonicSphere/actions/workflows/android-ci.yml)
[![README Release Check](https://github.com/fan2grandblue-sudo/SonicSphere/actions/workflows/readme-release-check.yml/badge.svg?branch=main)](https://github.com/fan2grandblue-sudo/SonicSphere/actions/workflows/readme-release-check.yml)

<!-- HISTORICAL-START -->
## Version de test précédente — v0.17.0-alpha01

> **Version de test précédente (pré-release GitHub), remplacée par la v0.18.0-alpha01.** Ce n'est **pas** une release officielle. La dernière release officielle reste **v0.10.0-alpha01** ; la version de test en cours est la v0.18.0-alpha01 (voir ci-dessous).

| Information | Valeur |
|---|---|
| Version | `0.17.0-alpha01` |
| VersionCode | `24` |
| Application ID | `com.sonicsphere` |
| Branche | `v0.17.0-alpha01` (publiée sur GitHub) |
| Commit | `b6ed48db8324ae887da22fae1d24afe8305dbba6` |
| Taille de l'APK | `144 089 347 octets` |
| SHA-256 | `d8aece803905564b301144ba79fc9da2c4eafe730f0ccd71627bf35ed55a7916` |
| Architecture | `arm64-v8a` |
| Signature | APK Release, signature v2, RSA 4096 |
| Modèles IA embarqués | CLAP2-M, emotion42 et YAMNet |

**Nouveautés principales :**

- Bus audio indépendant **Artistic Atmosphere**, intégré au moteur audio.
- Trois styles : **Director**, **Cinematic** et **Dreamscape**.
- Activation facultative (désactivée par défaut).
- Intégration au moteur **SMART** (activation et style choisis dans SMART).

**Limitations et statut de validation :**

- Version de test **pré-release**, pas une release officielle.
- Tests automatisés réussis en local (tests JVM, build Debug et Release, lint).
- **Pas encore de validation physique sur Pixel 6a Android 16.**
- Compatibilité avec les pages mémoire de 16 Ko **non entièrement assurée**, notamment à cause de `libtensorflowlite_jni.so` (non aligné sur 16 Ko).
- Performances réelles, consommation mémoire, chauffe et autonomie **encore à mesurer**.

### Téléchargement

**Version de test v0.17.0-alpha01 (pré-release GitHub) :**  
👉 **[SonicSphere_v0.17.0-alpha01.apk](https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/v0.17.0-alpha01/SonicSphere_v0.17.0-alpha01.apk)** 👈  
Release : [v0.17.0-alpha01 — pré-release de test](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/v0.17.0-alpha01) · Somme de contrôle : [SonicSphere_v0.17.0-alpha01.apk.sha256](https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/v0.17.0-alpha01/SonicSphere_v0.17.0-alpha01.apk.sha256)

**Dernière release officielle publiée :** [Sonic Sphere v0.10.0-alpha01](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/v0.10.0-alpha01) — [APK `SonicSphere.apk`](https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/v0.10.0-alpha01/SonicSphere.apk) (27 756 565 octets, SHA-256 `43ddb3caf3e204a66055cd69052fdec1b6071ef038666215e8e93c112e13d7d4`).

Installation de la version de test :

1. Télécharger `SonicSphere_v0.17.0-alpha01.apk` avec le lien ci-dessus.
2. Vérifier le SHA-256 : `sha256sum SonicSphere_v0.17.0-alpha01.apk` doit afficher `d8aece803905564b301144ba79fc9da2c4eafe730f0ccd71627bf35ed55a7916`.
3. Autoriser l'installation depuis une source inconnue si Android le demande.
4. Installer l'APK sur un appareil `arm64-v8a` (Android 10 minimum, cible Android 15 / API 35).
5. Activer Artistic Atmosphere dans SMART si vous souhaitez tester cette fonction.
<!-- HISTORICAL-END -->

<!-- RELEASE-CURRENT-START -->
## Dernière version publiée

**Version publiée : `0.18.0-alpha01`** · **Date de publication : 2026-12-28** (28 décembre 2026, UTC) · **versionCode : 25**

**Release GitHub :** [v0.18.0-alpha01 — pré-release de test](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/v0.18.0-alpha01) · **Notes de version :** [notes détaillées](docs/RELEASE_NOTES_V018.md) · [fiche de release](docs/releases/v0.18.0-alpha01.md) · [protocole de test Pixel 6a](docs/TEST_PROTOCOL_V018.md) · [audit v0.18](docs/AUDIT_V018.md)

**Téléchargement direct (APK Release signé) :**  
👉 **[SonicSphere.apk — v0.18.0-alpha01](https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/v0.18.0-alpha01/SonicSphere.apk)** 👈

APK **Release signé** (schéma v2, non debuggable) · Android 10 à 15 (API 29–35) · paquet `com.sonicsphere` · version **`0.18.0-alpha01`** (versionCode 25) · **144 089 347 octets**  
SHA-256 : `727ae6168082474e85e95cc1ac994dd6f35afa74467d0b567ff0fb449ae0b04a` (fichier `SonicSphere.apk.sha256` joint à la release)
<!-- RELEASE-CURRENT-END -->

<!-- TEST-VERSION-START (non publiée) -->
## Version de test — v0.17.0-alpha01 (non publiée, non validée sur appareil)

> ⚠️ **Cette version est une pré-version de test.** Elle n'est **pas** une release officielle GitHub et aucun artefact GitHub Actions n'est disponible pour le moment. Le téléchargement s'effectue uniquement via l'archive fournie séparément (voir `SonicSphere_v0.17.0-alpha01_test.zip`).

- **Version :** `0.17.0-alpha01` · **versionCode :** `24`
- **applicationId :** `com.sonicsphere` · **minSdk :** 29 · **targetSdk :** 35 · **Architecture :** `arm64-v8a`
- **Commit local :** `b6ed48db8324ae887da22fae1d24afe8305dbba6` (branche locale `v0.17.0-alpha01`)
- **Taille APK :** 144 089 347 octets (≈ 137,4 Mo)
- **SHA-256 :** `d8aece803905564b301144ba79fc9da2c4eafe730f0ccd71627bf35ed55a7916`
- **Signature :** APK Signature Scheme v2, RSA 4096, `CN=Sonic Sphere` (vérifiée localement)
- **Modèles IA embarqués :** `clap2m_audio_10s_int8.onnx` (65,4 Mo), `emotion42_heads_int8.bin` (3,7 Mo), `yamnet.tflite` (3,9 Mo)
- **Validation :** `testDebugUnitTest`, `assembleDebug`, `assembleRelease`, `lintDebug` → BUILD SUCCESSFUL (JVM uniquement). **Pixel 6a / Android 16 : non testé sur appareil physique.**
- **Nouveauté principale :** bus Artistic Atmosphere indépendant (`AtmosphereMixer`) câblé dans le chemin audio, opt-in (désactivé par défaut), styles Director/Cinematic/Dreamscape. `appliedToAudio` reflète l'application réelle.
- **Limitations connues :** `libtensorflowlite_jni.so` aligné sur 4 Ko (non compatible pages de 16 Ko) ; aucun artefact GitHub Actions disponible tant que la branche n'est pas poussée.
- **Installation :** voir `INSTALL.txt` dans l'archive. Vérifier le SHA-256 avant installation.
<!-- TEST-VERSION-END -->

L'APK publié est le build Release signé local des mêmes sources applicatives que la branche/tag `v0.10.0-alpha01` : les secrets de signature ne sont pas configurés dans GitHub Actions, le workflow `Android Release` ne reconstruit donc pas l'APK (détail : [docs/releases/v0.10.0-alpha01.md](docs/releases/v0.10.0-alpha01.md) et [docs/TEST_REPORT_V010.md](docs/TEST_REPORT_V010.md)).

> **Pré-release alpha.** Les releases v0.5.1+ sont marquées **pré-release** sur GitHub : l'API « latest release » ne retient que les versions stables et pointe encore sur v0.5.0-alpha01. Le lien ci-dessus pointe directement sur le tag `v0.18.0-alpha01`, **dernière version effectivement publiée** (assets vérifiés : `SonicSphere.apk` et `SonicSphere.apk.sha256`, digest GitHub identique au SHA-256). La dernière release officielle reste **v0.10.0-alpha01** ; la v0.18.0-alpha01 est une pré-release de test, **non encore validée sur appareil physique**. Règle et contrôle automatique : [docs/RELEASE_MAINTENANCE.md](docs/RELEASE_MAINTENANCE.md).

**Sonic Sphere** est une application Android d'amélioration et de spatialisation audio : un **moteur DSP réel** en Kotlin (22 blocs, **32 modes** + 2 modes Intelligence, MIX, SMART Music Director à 2 personnalités et **direction artistique continue** `ArtisticDirector` — combinaisons d'effets adaptatives, analyse probabiliste locale sans ML, Auto EQ), un **lecteur de musique local** (import sans copie, file d'attente, lecture en arrière-plan avec MediaSession et notification, A/B fiable dans tous les modes, SMART sur PCM réel), un **Studio** (égaliseur 10 bandes, Bass Engine, Clarté, comparaison A/B), **10 profils audio**, le **Sonic Core** et **6 visualiseurs**, un **Head Tracking honnête** (capteurs du téléphone = approximation, natif/caméra non disponibles), un overlay flottant en service de premier plan (`specialUse`) et deux widgets. Traitement **100 % local** : aucune permission `INTERNET`.

**Dépôt :** [github.com/fan2grandblue-sudo/SonicSphere](https://github.com/fan2grandblue-sudo/SonicSphere) · **Release :** [v0.18.0-alpha01](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/v0.18.0-alpha01) · **Notes de version :** [docs/RELEASE_NOTES_V018.md](docs/RELEASE_NOTES_V018.md) · **Toutes les releases :** [Releases](https://github.com/fan2grandblue-sudo/SonicSphere/releases) (les anciennes versions sont conservées) · **Protocole de test Pixel 6a :** [docs/TEST_PROTOCOL_V018.md](docs/TEST_PROTOCOL_V018.md) · **Audit v0.18 :** [docs/AUDIT_V018.md](docs/AUDIT_V018.md) · **Maintenance README :** [docs/RELEASE_MAINTENANCE.md](docs/RELEASE_MAINTENANCE.md).

## Installer sur Android

1. Touchez **[TÉLÉCHARGER SONIC SPHERE](https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/v0.18.0-alpha01/SonicSphere.apk)** : le téléchargement de `SonicSphere.apk` démarre directement.
2. Ouvrez le fichier téléchargé. Si Android le demande, autorisez l'installation depuis cette source.
3. Touchez **Installer**, puis ouvrez **Sonic Sphere**.
4. Au premier lancement, l'accueil affiche la barre **« Importer de la musique — Appuyer pour importer »** : touchez-la → **+ Importer** → choisissez vos fichiers audio (MP3, M4A/AAC, OGG/Vorbis, FLAC, WAV ; aucune copie). Touchez un morceau pour l'écouter ; autorisez les notifications au premier lancement de la lecture pour voir les commandes média. Sans fichier importé, l'orbe **ON** lance le générateur interne (démo, aucune permission nécessaire). Appui long sur le logo → tiroir **Outils Sonic Sphere** (MIX, SMART détaillé, Appareils, Diagnostic, Guide, overlay, démo).

Mise à jour : installez le nouvel APK par-dessus l'ancien (même clé de signature, versionCode 25 > 24 ; mise à jour possible depuis la v0.17 comme depuis la v0.10). Vérification de l'intégrité : `sha256sum SonicSphere.apk` doit afficher `727ae6168082474e85e95cc1ac994dd6f35afa74467d0b567ff0fb449ae0b04a  SonicSphere.apk`, identique au fichier `SonicSphere.apk.sha256` joint à la release.

## Nouveautés v0.18.0-alpha01 (centrage corrigé, Artistic Atmosphere restaurée et audible, bruitages)

- **Retour vers l'oreille droite corrigé à la source** : suppression du `focus 0,25` du 3D Spatial (+5,57 dB mesurés) et du `focus 0,1` d'Horizon (+3,57 dB) ; décodage Ambisonics corrigé (double gain W supprimé, largeur de décodage 0,30) : biais ±16–18 dB → ±2,2 dB.
- **SMART Immersive — Artistic Atmosphere (3 modes)** : Director, Cinematic et Dreamscape restaurés, réellement audibles (plafonds 10 / 18 / 26 %, 1 / 2 / 3 textures) ; carte SMART renommée et documentée.
- **Bruitages et ambiances** : le lit d'atmosphère n'est plus coupé par la marge calculée sur la musique post-limiteur ; ducking musique 10 ms / 140 ms pour que musique + atmosphère restent ≤ 0,97 FS ; bruitages procéduraux de 2,6 s (carillon, nappe, étincelle), centrés, pic 0,16 FS, jamais de résidu après 3 s.
- **Validation** : 500 tests JVM, 0 échec ; nouveaux `V018StereoBalanceTest` (7), `V018AtmosphereAudibleTest` (4), `V018SmartImmersiveStylesTest` (2) ; builds Debug et Release réussis ; APK Release vérifié (SHA-256, versionCode 25, signature v2, chaînes v0.18 dans le dex).
- **Limites** : écoute réelle et validation physique Pixel 6a / Android 16 **non effectuées** — protocole fourni dans [docs/TEST_PROTOCOL_V018.md](docs/TEST_PROTOCOL_V018.md) ; sans prédiction IA fraîche (confiance ≥ 0,25), le directeur artistique s'abstient ; bruitages uniquement en Cinematic / Dreamscape sur transition détectée. Détails : [docs/RELEASE_NOTES_V018.md](docs/RELEASE_NOTES_V018.md), [docs/AUDIT_V018.md](docs/AUDIT_V018.md), [docs/releases/v0.18.0-alpha01.md](docs/releases/v0.18.0-alpha01.md).

## Nouveautés v0.10.0-alpha01 (IA locale prête, directeur artistique v2, lecteur et architecture audio)

### IA musicale locale — architecture prête, aucun modèle embarqué
- **`AiAnalysisHost`** (`core/smart/AiAnalysis.kt`) : hôte asynchrone pour un modèle local optionnel — worker daemon unique à priorité basse, `submit()` non bloquant (copie de snapshot), une seule inférence à la fois, cadence ≤ 1 / 2,5 s (≤ 1 / 7 s en mode économie), cache TTL 4,5 s, états explicites `NO_MODEL` / `UNAVAILABLE` / `DISABLED` / `READY` / `BUSY` / `ERROR` / `CLOSED`, erreurs contenues, `attach` / `reset` / `close`.
- **Fusion bornée** : hypothèses filtrées (UNKNOWN, NaN et hors [0,1] rejetés), softmax tempéré et plafond de confiance 0,78 inchangés ; libellé « Analyse hybride locale » seulement si un résultat réel est utilisé ; **aucune IA revendiquée sans modèle** (`aiAvailable = false`). **Aucun modèle ML, aucun runtime d'inférence, aucune dépendance ajoutée** : Essentia (AGPL), openSMILE (non commercial), MOSS-Music (~9,1 Md paramètres), YAMNet/PANNs/EfficientAT (événements, pas atmosphère) restent écartés ([docs/AI_ARCHITECTURE_V010.md](docs/AI_ARCHITECTURE_V010.md), [docs/AI_LICENSES_V010.md](docs/AI_LICENSES_V010.md)).
- **Préférences** : `SmartConfig.aiEnabled` (défaut vrai) et `aiEconomyMode` (défaut faux) persistées et rétrocompatibles ; interrupteurs dans SMART avec texte explicite « aucun modèle n'est intégré dans cette version ».

### Direction artistique et SMART
- **Balanced avec objectif propre** : cibles calculées par des formules distinctes d'Immersive (fidélité, naturel, stéréo stable, dynamique préservée) ; relief, air, chaleur et mouvement **nuls** ; espace < 60 % d'Immersive ; ce n'est plus un facteur × 0,42.
- **Anticipation des montées** (Immersive) : `ArtisticIntent.anticipation` pilotée par tendance d'énergie, tension et nouveauté ; ouvre progressivement profondeur, largeur, diffusion et enveloppement sous les plafonds v0.9 (spatial ≤ 0,85, `IMMERSIVE` ≤ 0,32, `REVERB` ≤ 0,10, mouvement ≤ 0,18 / ≤ 0,10 Hz, voix ≤ 2,4 dB, air/chaleur ≤ 3 dB) ; nulle en silence/clipping, réduite sous Voice Anchor, lissée à vitesse limitée, conservée par `hold()`.
- Lissage, hystérésis, repli sur analyse invalide, « savoir ne rien faire », Voice Anchor et audit DSP **inchangés et revalidés**. UI SMART : ligne anticipation, texte Balanced corrigé, mention IA explicite. Détail : [docs/ARTISTIC_DIRECTOR_V010.md](docs/ARTISTIC_DIRECTOR_V010.md).

### Lecteur et architecture audio
- **Bouton « Modes & son »** dans le panneau Musique locale → ouvre l'écran Modes (catalogue, couches, réglages audio).
- **Une seule chaîne par source** : lecteur local = Media3 ExoPlayer 1.9.5 → `DspAudioProcessor` → `PcmDspStage` → `EngineCore` → `AudioTrack` ; capture externe = MediaProjection/AudioRecord → `EngineHub` → `EngineCore` → `AudioTrack` ; générateur démo mutuellement exclusif. Aucune double restitution ([docs/AUDIO_ARCHITECTURE_V010.md](docs/AUDIO_ARCHITECTURE_V010.md)).
- **Remplacement du son externe** : aucune API publique ne permet de couper le son original d'une application tierce (AudioPlaybackCapture = copie additive ; focus interdit ; attributs/volume non modifiables pour autrui ; root/ADB/appops rejetés). La capture reste une bêta complémentaire sans vol de focus ; l'interface ne dit jamais « son remplacé » ; le lecteur intégré est la voie fiable ([docs/AUDIO_REPLACEMENT_V010.md](docs/AUDIO_REPLACEMENT_V010.md)).
- **Préservé** : 24 modes (dont Instrumental), 9 presets techniques toujours supprimés, 42 profils intégrés, presets spatiaux intacts, profils utilisateur, diagnostic de capture 9 étapes, aucune nouvelle permission, aucune permission `INTERNET`.

### Tests, build et limites
- **429 tests JVM, 0 échec, 0 ignoré** (51 suites, +14 : `V010AiAnalysisTest` 10, `V010ArtisticDirectorTest` 4) ; lint 0 erreur / 15 avertissements ; Debug 35 793 976 o, Release **27 756 565 o** signé v2, zipalign OK, versionCode 17 ; classes `AiAnalysisHost` / `AiAvailability` présentes dans l'APK.
- **Non vérifié** : appareil réel Pixel 6a / Android 16, tests instrumentés, capture réelle, WebView/Overlay/Display, latence/CPU/RAM/température/énergie, écoute comparative, compatibilité Android 16 (`targetSdk 35`). Voir [docs/TEST_REPORT_V010.md](docs/TEST_REPORT_V010.md), [docs/PERFORMANCE_V010.md](docs/PERFORMANCE_V010.md), [docs/LISTENING_PROTOCOL_V010.md](docs/LISTENING_PROTOCOL_V010.md), [docs/RELEASE_NOTES_V010.md](docs/RELEASE_NOTES_V010.md).

## Nouveautés v0.9.0-alpha01 (capture externe fiabilisée, direction artistique continue, presets)

### Capture audio externe (priorité 1)
- **Défauts corrigés** : consentement MediaProjection vérifié (`RESULT_OK`) et intent « écran par défaut » sur Android 14+ ; service `mediaProjection` obligatoire (plus de secours `mediaPlayback` silencieux, exception remontée) ; callback `MediaProjection` enregistré avant `AudioRecord` ; **plus de vol de focus audio** en capture (Sonic Sphere ne met plus YouTube/Musicolet en pause) ; arrêter la capture arrête la lecture ; flux silencieux (`DSP_SILENT`) distinct du flux traité.
- **Diagnostic en 9 étapes** : consentement, service, initialisation `AudioRecord`, capture active, PCM reçu, signal non silencieux, PCM transmis au DSP, signal traité, sortie audio — 12 verdicts explicites, horodatages de fraîcheur, **« ACTIF » seulement si `DSP_ACTIVE`**. Lecteurs anonymes (`activePlaybackConfigurations`, sans permission) pour distinguer « aucun lecteur » de « refuse la capture ». Journal mémoire de 160 lignes, sans audio, jamais persisté. **Aucune identification d'application, aucun Notification Listener / Usage Access, aucun contournement DRM.** Détail : [docs/AUDIT_CAPTURE_V090.md](docs/AUDIT_CAPTURE_V090.md), [docs/CAPTURE_PIPELINE_V090.md](docs/CAPTURE_PIPELINE_V090.md).

### Direction artistique et SMART
- **`ArtisticDirector`** (`core/smart/ArtisticDirector.kt`) : compréhension probabiliste honnête de 7 atmosphères (hypothèses %, confiance ≤ 0,78, incertitude), intention sonore et **combinaison adaptative de 9 couches DSP** sous plafonds (spatial ≤ 0,85, `SPATIAL_3D` ≤ 0,46, `IMMERSIVE` ≤ 0,32, `REVERB` ≤ 0,10, `ORBIT_4D` ≤ 0,18, mouvement ≤ 0,10 Hz, voix ≤ 2,4 dB, air/chaleur ≤ 3 dB) ; ni compresseur, ni loudness, ni élargissement stéréo.
- **« Savoir ne rien faire »** : pas d'intervention si incertitude, aucune nouvelle intervention justifiée, silence ou clipping ; lissage 0,12/s (Immersive) / 0,05/s (Balanced), hystérésis par couche, conservation de la configuration précédente sur analyse invalide, Voice Anchor protégé, aucune inférence dans le thread audio.
- **SMART Immersive** = plan artistique continu (`artisticPlan`) au lieu d'un simple changement de presets ; **SMART Balanced** = plan v0.8 discret conservé (× 0,42, sans mouvement, réverbération ≤ 0,03). **Aucun modèle IA embarqué** : estimation DSP locale, `AiMusicModel` point d'extension désactivé (`aiAvailable = false`). Étude et licences : [docs/AI_RESEARCH_V090.md](docs/AI_RESEARCH_V090.md). Détail : [docs/ARTISTIC_DIRECTOR_V090.md](docs/ARTISTIC_DIRECTOR_V090.md), [docs/SMART_IMMERSIVE_V090.md](docs/SMART_IMMERSIVE_V090.md).
- **UI** : carte « Direction artistique » (hypothèses, confiance, incertitude, intervention/veille, cibles, couches, « IA absente ») ; champs JSON Plasma (`smartAtmosphere`, `smartArtisticActive`, `smartArtisticHeld`, `smartArtisticLayers`, `smartAiAvailable`, `smartEstimator`).

### Catalogue, presets, audit DSP
- **24 modes préservés** (32 modes statiques + 2 modes Intelligence), **mode Instrumental conservé**. **9 presets techniques supprimés** (Binaural, Ambisonics, Instrumental, Bass Enhancement, Crossfeed, Graphic EQ, Treble, Compressor, Loudness) → **42 profils intégrés** ; **presets spatiaux inchangés** ; profils utilisateur conservés. Détail : [docs/MODES_V080.md](docs/MODES_V080.md).
- **Audit DSP** : piles artistiques bornées, deux canaux audibles, crêtes ≤ 0,9702, commutation de plans sans discontinuité, un seul plan par bloc, pas de couches contradictoires ([docs/DSP_AUDIT_V090.md](docs/DSP_AUDIT_V090.md)).

### Tests, build et limites
- **415 tests JVM, 0 échec, 0 ignoré** (49 suites, +29 : `V090CaptureDiagnosticsTest` 11, `V090ArtisticDirectorTest` 14, `V090PresetCatalogTest` 4) ; lint 0 erreur / 15 avertissements ; Debug 35 777 596 o, Release **27 740 185 o** signé v2, zipalign OK, versionCode 16 ; `node --check bridge.js` OK.
- **Non vérifié** : capture réelle YouTube/Musicolet/navigateur/jeu sur Pixel 6a / Android 16, Overlay/Display/WebView, latence/CPU/RAM/température/énergie, écoute comparative ([docs/LISTENING_PROTOCOL_V090.md](docs/LISTENING_PROTOCOL_V090.md)), tests instrumentés. Voir [docs/TEST_REPORT_V090.md](docs/TEST_REPORT_V090.md) et [docs/RELEASE_NOTES_V090.md](docs/RELEASE_NOTES_V090.md).

## Nouveautés v0.8.0-alpha01 (refonte audio, SMART Music Director, modes, presets, overlay)

### Catalogue et fiches
- **32 modes statiques réels + 2 modes Intelligence** : ajout de **Music (#15)** et **Instrumental (#17)** ; les 24 modes du guide sont présents (#1–#22 statiques, #23 SMART Balanced, #24 SMART Immersive) et aucun mode existant n'est supprimé. Familles du guide dans Modes : Spatial, Immersion, Ambient / Space, Music, Adaptive, Custom, Protection, Intelligence ; 10 outils complémentaires conservés.
- **Fiches enrichies** : famille, n° du guide, cas d'usage, gestion de la voix, comportement dynamique, objectif, fonctionnement, limites. Détail : [docs/MODES_V080.md](docs/MODES_V080.md).

### SMART Music Director
- **Analyse continue enrichie** : rolloff 85 %, flatness, sous-basses/présence/air, corrélation stéréo, side/mid, percussivité, débit d'onsets, plage dynamique p10–p90, passages par zéro.
- **Mémoire temporelle** 3 fenêtres (≈ 1,3 s / 8 s / 20,5 s, 720 entrées max), **structure estimée** (intro, couplet, refrain, pont, break, montée, climax, conclusion ; maintien 1,4 s / 0,7 s break ; historique 16 segments), **trajectoire** (tendance, tension, nouveauté), **élément dominant** estimé.
- **SMART Balanced** (discret : intensité ≤ 85 %, espace borné, aucune réverbération d'ambiance, « ne rien faire ») vs **SMART Immersive** (360/8D/4D selon section, intensité ≤ 95 %, ambiance réverbérante ≤ 8 % pilotée par la diffusion) : distincts, reproductibles, clip ≤ 0,40 et environnement fermé sous clipping. `evaluate()` et l'hystérésis v0.7.4 conservés. Détail : [docs/SMART_DIRECTOR_V080.md](docs/SMART_DIRECTOR_V080.md).

### Presets, overlay, interface
- **Presets** : « Mettre à jour » (écrase un preset personnel avec l'état courant), « Réinitialiser » (réglages du mode, confirmation en deux temps), panneau **Comparer deux configurations** (deux sélecteurs, tableau comparatif, différences surlignées) ; presets système protégés. Détail : [docs/PRESETS_V073.md](docs/PRESETS_V073.md).
- **Overlay honnête** : état « DÉMARRAGE… » (`overlayStarting`), « ACTIF » uniquement après confirmation réelle du service (`onOverlayServiceState`), messages explicites en cas de refus/permission/Android 16, aucun contournement. Détail : [docs/CAPTURE_OVERLAY_V080.md](docs/CAPTURE_OVERLAY_V080.md).
- **Interface** : page Modes groupée par familles avec cartes #23/#24 et panneau Automatisation (choix de personnalité, section estimée, élément, intervention ou non) ; écran SMART Compose (personnalité, section + confiance, élément dominant, tendance, tension, nouveauté, « aucune nouvelle intervention ») ; accueil inchangé.

### Tests, build et limites
- **386 tests JVM, 0 échec, 0 ignoré** (46 suites, +20 : `V080SmartDirectorTest` 6, `V080DspSignalTest` 11, `V080ModeCatalogueTest` 3) ; lint 0 erreur / 15 avertissements ; Debug 35 629 924 o, Release **27 608 937 o** signé v2, zipalign OK, versionCode 15.
- **Non vérifié** : écoute réelle, rendu WebView, overlay sur appareil (permission Android 16), capture externe réelle, latence/CPU/RAM/batterie, tests instrumentés et appareil physique. Voir [docs/TEST_REPORT_V080.md](docs/TEST_REPORT_V080.md), [docs/AUDIT_V080.md](docs/AUDIT_V080.md), [docs/LISTENING_PROTOCOL_V080.md](docs/LISTENING_PROTOCOL_V080.md).

## Nouveautés v0.7.4-alpha01 (restauration audio, régressions, refonte UX)

### Corrigé — moteur audio et DSP
- **Spatialisation réécrite (`SpatialUnit`)** : pan à puissance constante **borné** + lit constant (plus aucun canal muet à ±90°), composante latérale d'origine conservée à 70–75 % et non filtrée, distance douce ≤ −4,5 dB (au lieu de −8,6 dB), filtre d'air 18 → 7,5 kHz (au lieu de 3,2 kHz), ITD ≤ 0,45 ms (au lieu de 0,68 ms), lissage par blocs. BINAURAL ne réduit plus la stéréo ×0,35. Immersive 360 : réflexions précoces découplées L/R (12,5 / 21,3 ms) sans copie anti-phase du centre. 3D = placement statique (`focus 0,25`, aucun mouvement) ; 4D/8D/16D retunés avec leurs vraies trajectoires/layers.
- **SMART stabilisé** : maintien candidat 1,5 s, intervalle minimal 6 s (+ garde si ≥ 3 switches/60 s) ; le silence **maintient le profil**, gèle le mouvement et abaisse doucement l'intensité (plus de retour au neutre) ; intensité lissée ≤ 0,08/tick ; `stableForMs` et `recentSwitches` exposés. Voice Anchor reste une heuristique, MIX et SMART restent distincts.
- **Visualiseurs réparés** : `PlasmaControl.visualKey` accepte les clés moteur envoyées par `bridge.js` (`sonic_core`, `spectrum`, `orbital`) — Harmonic Plasma, Radial Spectrum et Sonar Rings répondent enfin au clic.

### Ajouté et amélioré — fonctionnalités
- **Presets gérables** : création nommée, renommage inline, duplication, suppression avec confirmation ; presets système `ap_*` distingués et protégés ; profil actif mis à jour après renommage/suppression ; persistance conservée.
- **Overlay** : `OverlayService` en service de premier plan `specialUse` (notification basse priorité, `PROPERTY_SPECIAL_USE_FGS_SUBTYPE`), vérification `Settings.canDrawOverlays` et ouverture des réglages si besoin, carte Overlay dans Paramètres.
- **Open source** : 13 projets étudiés ([docs/OPEN_SOURCE_RESEARCH_V074.md](docs/OPEN_SOURCE_RESEARCH_V074.md)) ; aucune nouvelle dépendance intégrée dans cette alpha ; libmysofa/Steam Audio/Oboe/Media3/SpeexDSP retenus pour une étude future.

### Interface et expérience utilisateur
- **Accueil épuré** : SPATIAL MATRIX, jauges factices et libellés statiques supprimés ; carte « Contrôle du son » vers Studio ; volume compact seulement sur Home.
- **Page Modes** : catalogue complet des **30 modes réels** groupé par catégorie avec description, fonctionnement et limites ; activation réelle (`modeId`), intensité globale 0–150 % et panneau Automatisation SMART/MIX distinct.
- **Studio / Paramètres** : panneau « Contrôle du son » cohérent dans Studio ; normalisation, limiteur et protection des crêtes dans Paramètres.

### Tests, build et limites de cette version
- **366 tests JVM, 0 échec** (dont `V074RegressionTest`) ; lint 0 erreur / 15 avertissements ; Debug 35 552 343 o, Release **27 524 705 o** signé v2 ; SHA-256 vérifié après téléchargement anonyme de l'asset de release.
- **Limites et non-vérifié** : aucune validation sur appareil réel ni écoute réelle (DSP validé par tests JVM et mesures numériques uniquement) ; overlay, capture externe réelle, rendu WebView réel, latence/CPU non vérifiés ; HRTF-lite paramétrique, pas de HRTF mesurée ni de certification Dolby Atmos. Voir [docs/TEST_REPORT_V074.md](docs/TEST_REPORT_V074.md), [docs/AUDIT_V074.md](docs/AUDIT_V074.md) et [Limites connues](#limites-connues).

## Nouveautés v0.7.3.1-alpha01 (mission « Audio Enhancement »)

- **Normalisation de loudness réelle (OFF / TRACK / SMART)** : mesure EBU R128 / ITU-R BS.1770 (K-weighting, blocs 400 ms gated, short-term 3 s), true peak estimé 4×, cible par défaut −16 LUFS, intensité, transition, protection des crêtes, boost max 12 dB / cut max 18 dB. Seeds **ReplayGain / R128** lus dans les tags, cache local de mesure par piste, sinon mesure progressive (2 s). Pas de mode ALBUM (pas de gain album fiable avec SAF). Agit uniquement sur le flux PCM de Sonic Sphere, jamais sur les apps externes.
- **Volume logiciel indépendant 0…150 %** : loi d'amplitude linéaire (150 % = +3,52 dB), pas de 5 %, curseur, mute, lissage 30 ms, limiteur anti-clipping après le gain, alerte de réduction. Indépendant des effets, de la spatialisation, MIX, SMART, EQ, normalisation et du volume Android. Persisté avec la configuration (`sonicsphere.output-state` v1), restauré sans lecture automatique. Contrôles dans l'accueil HTML, les Paramètres HTML, l'accueil Compose et les Paramètres Compose.
- **Paramètres accessibles partout** : liens réels sur les 7 pages HTML (dont Widget), pont corrigé (gestion avant le garde d'état), pile `NavigationHistory` sans doublon avec retour réel, bouton Retour Android et restauration d'état en HTML et en Compose ; bouton Paramètres dans la barre supérieure Compose.
- **Visualisations réparées** : scripts synthétiques supprimés, 6 styles réels en HTML et Compose (Waveform PCM + Neural Field ajoutés), réaction au flux en bypass, waveform réelle envoyée au pont, pause sans données périmées, états vides, allocations par image supprimées, FFT sautée quand l'écran n'est pas visible.
- **Documentation** : `docs/TEST_REPORT_V0731.md`, `ARCHITECTURE_V072.md`, `LOUDNESS_NORMALIZATION_V072.md`, `VOLUME_CONTROL_V072.md`, `VISUALIZATIONS_V072.md`, `NAVIGATION_VALIDATION_V072.md`, `TEST_REPORT_V072.md`, `PIXEL6A_VALIDATION_CHECKLIST.md`, `docs/releases/v0.7.3.1-alpha01.md`.
- **Tests** : **346 tests JVM, 0 échec** (40 suites ; +50) ; lint 0 erreur (14 avertissements) ; builds debug + release OK ; APK Release signé versionCode 13. Validation physique Pixel 6a : **non réalisée** (checklist fournie).

## Nouveautés v0.7.1-alpha01 (mission « consolidation, stabilité, validation audio réelle »)

- **P0 — changer le mode spatial ne coupe plus MIX ni SMART** : nouveau helper pur `SpatialSelection` ; `selectMode` et `setCustomLayers` ne touchent jamais l'automation ; sous MIX/SMART le moteur n'est pas recompilé et la transition n'est pas relancée (SMART + 3D → SMART + 8D, MIX + 4D → MIX + 16D, NONE + 3D → NONE + 360).
- **P0 — persistance complète MIX/SMART** : nouvel état runtime `sonicsphere.automation-state` v1 (scène, pause, verrou) ; MIX redémarre sur la scène persistée ; `lockSmart(true, null)` mémorise le profil réellement appliqué ; aucune lecture audio relancée automatiquement ; format MIX/SMART v1 conservé, données corrompues/versions futures → défauts.
- **UI** : surbrillance des puces overlay et liste Modes sur le mode de base ; ligne « SMART · base 8D » dans l'overlay et le widget 4×2 ; bannière Modes.
- **P1 — validation DSP** : 10 tests chiffrés à 48 kHz (bypass bit-exact, gain master, +12 dB plafonné à 0,970, faible niveau, THD ≤ 0,088 %, bruit blanc, impulsion, basses, transitoires, réponse fréquentielle, perf 0,03–0,15 ms/bloc JVM).
- **P1 — validation spatiale** : 6 tests comparatifs (modes distincts, largeur, centre, mono, transitions 0,0219, stabilité) ; limites documentées (stéréo binaurale, 8D → mono −11,3 dB sur basses).
- **HRTF** : 4 bibliothèques open source évaluées (Steam Audio Apache-2.0, libmysofa BSD-3-Clause, libspatialaudio LGPL-2.1+, Resonance Audio archivé) ; aucune intégrée, Steam Audio candidat futur.
- **Appareils / routage** : `AUDIO_DEVICE_COMPATIBILITY_V071.md` — focus audio, becoming noisy, DeviceMonitor, Bluetooth, protocole reproductible Pixel 6a ; tests physiques **non réalisés** (aucun appareil). Musicolet / audio externe : **BLOCKED**, inchangé.
- **Version** : `versionCode` 9 → **10**, `versionName` `0.7.1-alpha01`. Aucune nouvelle dépendance, permission, Activity, WebView ni page HTML.
- **Documentation** : `docs/PRODUCT_AUDIT_V071.md`, `ARCHITECTURE_V071.md`, `DSP_VALIDATION_V071.md`, `SPATIAL_VALIDATION_V071.md`, `AUDIO_DEVICE_COMPATIBILITY_V071.md`, `TEST_REPORT_V071.md`, `docs/releases/v0.7.1-alpha01.md`.
- **Tests** : **296 tests JVM, 0 échec** (34 suites ; +34 : `SpatialSelectionTest` 9, `AutomationPersistenceTest` 9, `DspValidationTest` 10, `SpatialValidationTest` 6) ; lint 0 erreur (14 avertissements) ; builds debug + release OK ; APK Release signé versionCode 10.

## Nouveautés v0.7.0 (mission « sound open source — développement complet »)

- **Persistance de l'automation** : le mode actif (NONE / MIX / SMART) est sauvegardé et restauré au redémarrage, moteurs MIX/SMART réinitialisés dans `init()`. `saveSettings()` appelé à chaque transition.
- **Widget 4×2** : bouton de cycle de mode spatial (3D → 4D → 8D → 16D → 360 → 3D) et boutons +/− d'intensité à côté de la barre existante ; nouvelles actions `WIDGET_CYCLE_MODE`, `WIDGET_INTENSITY_UP`, `WIDGET_INTENSITY_DOWN`.
- **Overlay flottant** : rangée de 5 puces de mode spatial (3D/4D/8D/16D/360) appelant `EngineHub.selectMode(...)` avec surbrillance de la puce active.
- **`QuickControls`** : helper pur testable sur JVM (`nextSpatialMode`, `stepIntensity`, `clampIntensity`).
- **Version** : `versionCode` 8 → **9**, `versionName` `0.7.0-alpha01`. Aucune nouvelle dépendance, permission, Activity, WebView ni page HTML.
- **Documentation** : `docs/PRODUCT_AUDIT_V07.md`, `ARCHITECTURE_V07.md`, `AUDIO_ENGINE_V07.md`, `SMART_ENGINE_V07.md`, `MIX_ENGINE_V07.md`, `ANDROID_COMPATIBILITY_V07.md`, `TEST_REPORT_V07.md`, `docs/releases/v0.7.0-alpha01.md`.
- **Tests** : **262 tests JVM, 0 échec** (30 suites ; +3 `QuickControlsTest`) ; lint 0 erreur (14 avertissements) ; builds debug + release OK ; APK Release signé, SHA-256 `1a7a218927c2b99cb315d528ec1433bfacadc6270583c7b87390b57b2d79cc16`. Smoke test émulateur OK.

## Nouveautés v0.6.0 (mission « product completion »)

- **A/B réparé en SMART et MIX (P0)** : `EngineHub` transmettait un bypass codé en dur à `false` dans ces deux modes — le bouton A/B changeait d'apparence sans changer l'audio (constaté en direct sur la v0.5.1.1 : la pastille Studio restait « B · TRAITÉ »). Désormais un constructeur de plan pur, `core/engine/AutomationStack.kt` (`mixPlan`, `smartPlan`, `withQuickLayers`, `freezeMotion`, `scaleForIntensity`), produit les couches effectives ; `compileParams(plan.engineLayers, plan.bypass, …)` et `stateBypass = plan.bypass` sont utilisés partout. Vérifié sur émulateur (APK Release) : sous SMART, Studio passe de `B · TRAITÉ` (`48 KHZ · LIVE`) à `A · ORIGINAL` (`48 KHZ · BYPASS`) et revient.
- **Couches rapides Bass / Clarity / Space actives aussi en SMART et MIX** : elles étaient ignorées dans ces modes ; elles sont maintenant ajoutées au plan réel et mises à l'échelle par l'intensité SMART.
- **Reset SMART sûr pour le thread audio** : `PcmDspStage.configure()/reset()` (seek, changement de piste, de format) appelaient `SmartEngine.reset()`, qui modifiait la décision, le candidat et l'historique depuis le thread audio. `SignalAnalyzer.reset()` ne pose plus qu'un drapeau `@Volatile` (buffers vidés au début de `analyze()`) et `SmartEngine.resetAnalysis()` ne réinitialise que la fenêtre d'analyse.
- **Interface Plasma honnête** : le titre affiche le profil réellement appliqué par SMART (`SMART · Dialogue / Podcast`…) ou `MIX · scène`, et `PRESET` affiche `SMART` / `MIX` (avant : le mode statique et l'ancien profil).
- **Premier lancement utilisable (P1)** : la barre musique de l'accueil était masquée tant que la bibliothèque était vide, et le tutoriel n'existe que dans l'ancien écran Compose. La barre est maintenant **toujours visible** (`bridge.js`) : « Importer de la musique — Appuyer pour importer » quand la bibliothèque est vide, nombre de morceaux sinon.
- **Bouton Paramètres des pages Modes / Studio / Presets / Visualiseur** : ces quatre pages contiennent un `<button aria-label="Settings">` sans action. `bridge.js` intercepte le clic et ouvre `settings.html` via `SonicBridge.nav` — **aucune page HTML modifiée**. Vérifié sur émulateur (Studio et Modes → Paramètres).
- **Lecture après la fin de la file (P1)** : Media3 garde `playWhenReady = true` à `STATE_ENDED` ; le bouton Lecture du widget et du mini-lecteur appelaient donc `pause()` au lieu de relancer. Nouveau `MusicSnapshot.isActive` (`playing || (playWhenReady && !ended)`) utilisé par `togglePlay`, `musicPlayPause`, `togglePlayPause` et `musicPreparing` ; `play()` après `STATE_ENDED` repart du **premier morceau** de la file. Vérifié sur émulateur (APK Release) : file terminée sur « Wide Stereo » (`STOPPED`) → un appui sur Lecture du mini-lecteur ou du widget 4×2 → `PLAYING` sur « Acoustic Sketch » (1/9).
- **Play principal** : `requestPlay()` reprend la musique locale si `musicPreferred` est vrai (dernière source choisie), sinon le générateur de démo.
- **Widget 4×2** : statut réel « En lecture · <titre> » pendant la lecture de musique locale (`overlay_widget_strings.xml`), au lieu d'une mention de démo. Vérifié sur le lanceur de l'émulateur (widget placé, statut, Pause/Play, relance après fin de file).
- **Version** : `versionCode` 7 → **8**, `versionName` `0.6.0-alpha01`. Aucune nouvelle dépendance (Media3 1.9.5 conservé), aucune permission, aucune Activity/WebView/fenêtre, aucune page HTML modifiée.
- **Validation** : **259 tests JVM, 0 échec, 0 ignoré** (29 suites ; nouveaux : `AutomationStackTest` 6, `MusicSnapshotTest` 6, `SmartEngineTest` +2) ; lint **0 erreur, 14 avertissements, 5 informations** ; `assembleDebug` + `assembleRelease` OK ; APK Release signé `27 339 117` octets, SHA-256 `f285900bb85a58d3ea1a3384513462e7bc1f0ad424d18a65f7bb1a62ad2ec5c3`. **Émulateur Android 15** (sans audio, APK Release, installation neuve + mise à jour depuis v0.5.1.1-alpha01) : barre d'import visible, import SAF de 10 fichiers (« 9 morceaux importés · 2 ignorés »), lecture PCM réelle (`44100 Hz · 2 canaux · PCM 16 bits`), répétition/aléa, 8D/360 en lecture, SMART (`SMART · Dialogue / Podcast`), A/B sous SMART, bouton Paramètres, arrière-plan, MediaSession pause/play, redémarrage (piste, position, bibliothèque, couches rapides restaurées ; orbe → musique locale), fichier supprimé ignoré, widget 4×2 (statut, Pause/Play, relance), file terminée → Lecture relance, 0 crash / 0 ANR sur l'APK Release. Un dialogue ANR est apparu une fois sur l'APK **debug** pendant une automatisation adb intensive avec compilations Gradle en fond sur l'émulateur à 2 vCPU ; non reproduit sur l'APK Release. **Non vérifié** : écoute réelle (émulateur sans audio), mesures Pixel 6a, casque/Bluetooth, appels réels, écran verrouillé réel, overlay, MIX lancé/arrêté de bout en bout sur l'APK Release (couvert par les tests JVM). Détails : [docs/PRODUCT_AUDIT_V06.md](docs/PRODUCT_AUDIT_V06.md) · [docs/releases/v0.6.0-alpha01.md](docs/releases/v0.6.0-alpha01.md). **Changements HTML manuels recommandés (propriétaire)** : voir §9 de `docs/PRODUCT_AUDIT_V06.md`.

## Nouveautés v0.5.1.1

- **Media3 1.9.3 → 1.9.5** (Apache-2.0) sur les deux modules (`media3-exoplayer`, `media3-session`) : audit des artefacts officiels (`minCompileSdk=35`, AGP ≥ 1.0.0, mêmes dépendances que 1.9.3, aucun changement d'API) ; 1.9.4 = correctif GL des effets, 1.9.5 = horodatage `AudioTrack` lors d'une transition de piste en lecture offload (non utilisée par Sonic Sphere). 1.10+ toujours exclu (`compileSdk 36` requis) ; 1.11.x non utilisé. Aucun code, aucune page HTML, aucune architecture modifiés.
- **Métadonnées de release corrigées** : `v0.5.1-alpha01` passe en **pré-release** (`prerelease=true`, même nom, même tag `560963be`, même description, mêmes assets) ; `v0.5.0-alpha01` inchangée. Nouvelle release **`v0.5.1.1-alpha01`** (pré-release), nouvelle branche `v0.5.1.1-alpha01`, `main` au même commit.
- **Intégrité** : versionCode 6 → **7**, versionName `0.5.1.1-alpha01`, nouvel APK Release signé (v2, zipalign OK) `27 337 949` octets, SHA-256 `38894bfa236d4e7bc64611dd66a31f7d1076ab1b6946efd8cac0cd393bfefcb9`, fichier `SonicSphere.apk.sha256` joint ; l'APK v0.5.1 d'origine n'est pas modifié.
- **Validation** : **245 tests JVM, 0 échec, 0 ignoré** (27 suites, inchangées) ; lint 0 erreur (14 avertissements) ; `assembleDebug` et `assembleRelease` OK ; émulateur Android 15 (APK Release installé en mise à jour de v0.5.1) : import M4A/OGG/FLAC/MP3, décodage AAC/FLAC/MP3/Vorbis/WAV, MP3 3:30, seek 0:38 → 2:44, pause/reprise, avance de file 1/5 → 5/5, répétition (non/fichier/morceau), aléa, arrière-plan + écran éteint, notification (pause/play/suivant), MediaSession, appel entrant simulé (pause puis reprise), fichier supprimé → piste suivante, A/B (TRAITÉ ↔ ORIGINAL, « A/B égalisé » ⚖), mode 360 → 8D et Spatial Widener en lecture, SMART sur PCM réel, 0 crash / 0 ANR. **Non vérifié** : écoute réelle (émulateur sans audio), mesures Pixel 6a, casque/Bluetooth, appels réels. Détails : [docs/releases/v0.5.1.1-alpha01.md](docs/releases/v0.5.1.1-alpha01.md).

## Nouveautés v0.5.1

- **Validation MP3 réelle** : piste de référence légale CC0 de 3:30 (44,1 kHz stéréo, ~114 kbps, métadonnées + pochette ; la vidéo YouTube fournie n'est pas utilisable — anti-robot et droits tiers). Décodage hôte sans erreur (10 080 000 trames à 48 kHz) ; sur émulateur Android 15 (APK Release) : import SAF sans copie, `c2.android.mp3.decoder`, « DSP : 44100 Hz · 2 canaux · PCM 16 bits », lecture, seek (1:56, 2:23), pause/reprise, avance de file, fin de file, SMART sur PCM réel. **Écoute réelle (15 modes) non vérifiée** : émulateur sans sortie audio, pas de Pixel 6a.
- **Media3 1.5.1 → 1.9.3** (Apache-2.0) : dernière stable compatible `compileSdk 35` (1.10+ exigent `compileSdk 36`) ; index/seek MP3, `AudioProcessor` conscient du seek, correctifs MediaSession/notification et récupération d'erreur ; aucune dépendance ni permission ajoutée.
- **Fiabilité de lecture** : nouveau `PlaybackErrorPolicy` — un fichier supprimé/illisible ou une erreur de décodeur mémorise le morceau en échec et passe au suivant non défaillant, sans boucle infinie ; vérifié sur émulateur (MP3 supprimé → `ERROR_CODE_IO_FILE_NOT_FOUND` → morceau suivant lu jusqu'au bout, 0 crash).
- **A/B et qualité DSP** : fondu de changement de plan (4 ms sortant, remise à zéro de l'avance du limiteur, 4 ms entrant) — pas maximal 0,01–0,02 FS contre 0,07–0,19 FS sans fondu ; le chemin ORIGINAL conserve `abLoudnessMatch` (A/B égalisé) ; A reste bit-exact et aligné à 64 trames.
- **SMART** : confiance de tempo ×0,35 pour une voix seule sans basses → voix 0,25 et acoustique 0,34 (BPM masqué) ; électronique 128,02 / 0,74 et basses 100,02 / 0,74 inchangés ; réglages manuels conservés quand SMART est arrêté ; sur émulateur, décision réelle « 3D Spatial · Musique calme · 80 % » sur le MP3.
- **Validation** : **245 tests JVM, 0 échec** (14 nouveaux : `V051RegressionTest` 7, `PlaybackErrorPolicyTest` 7), lint 0 erreur ; émulateur : lecture en arrière-plan, écran éteint, notification, touches média, appel entrant simulé (pause sur perte de focus puis reprise), A/B, 8D→360 en lecture, fichier supprimé. **Non vérifié** : écoute au casque, mesures Pixel 6a (CPU, batterie, latence, underruns, thermique), casque/Bluetooth, appels réels. Détails : [docs/releases/v0.5.1-alpha01.md](docs/releases/v0.5.1-alpha01.md) · [docs/DSP_MUSIC_VALIDATION_V051.md](docs/DSP_MUSIC_VALIDATION_V051.md) · [docs/MEDIA3_OSS_AUDIT_V051.md](docs/MEDIA3_OSS_AUDIT_V051.md).

## Nouveautés v0.5

- **Vrai lecteur de musique local** : import multi-fichiers par le Storage Access Framework **sans copie** (URI + permission persistable), métadonnées réelles et pochettes, bibliothèque (tri Titre/Artiste/Album/Durée/Récents/Ajoutés, recherche), play/pause/précédent/suivant/seek/progression, répétition (non/fichier/morceau), aléa, file d'attente (ajouter/retirer/vider), persistance de la bibliothèque et de la session. Le tout dans un panneau Compose existant (tiroir Outils → « Musique locale ») et un mini-lecteur injecté sur `home.html` ; **aucune nouvelle page HTML, activité ni fenêtre**.
- **Chaîne audio réelle** : fichier → décodeur Android (**Media3 ExoPlayer 1.5.1**, nouvelle dépendance Apache-2.0) → PCM → `DspAudioProcessor` → `PcmDspStage` (rééchantillonnage sinc 48 taps vers 48 kHz stéréo) → `EngineCore` (tous les effets existants : EQ 5/10 bandes, basses, sub-harmonic, clarté, widener, warmth, 3D/4D/8D/16D/360, MIX, presets, A/B, limiteur) → PCM 16 bits 48 kHz stéréo. Le DSP reste 100 % `EngineCore`.
- **Arrière-plan** : `MusicService` (`MediaSessionService`, `mediaPlayback`), notification média avec actions, MediaSession (écran verrouillé, boutons casque via l'API standard), focus audio, pause au débranchement casque/Bluetooth, `WAKE_LOCK`.
- **A/B fiable** : A = PCM décodé bit-exact **retardé de 64 trames** pour être aligné sur B (avance du limiteur) ; un seul flux, bascule en fondu court (saut max mesuré 0,01 FS) ; mode séparé « A/B égalisé » (RMS apparié, erreur ≤ 0,27 dB, ancien ratio de puissances corrigé en `sqrt`).
- **SMART sur PCM réel** : analyse du PCM pré-DSP (spectre 10 bandes, flux, onsets interpolés au sous-hop, tempo raffiné par cohérence de phase, silence/faible/écrêtage) ; BPM affiché seulement si la confiance ≥ 0,60 ; les réglages manuels ne sont pas écrasés. Mesures : 128,02 / 100,02 / 119,97 / 120,40 BPM sur pistes électronique/basses/large/dynamique, orchestral masqué (confiance 0,27).
- **Performance** : WebView 30 FPS max en lecture, 8 au repos, 0 en arrière-plan ; télémétrie audio 15 Hz en lecture, 0 en arrière-plan ; aucun rendu quand l'état n'a pas changé ; chemin audio sans allocation. Débit JVM : 0,14 % (bypass) à 3,20 % (16D+) d'un cœur.
- **Validation** : **231 tests JVM (0 échec)**, dont 32 nouveaux sur 7 pistes réelles (`RealMusicDspTest`, `MusicDspPipelineTest`, `MusicLibraryTest`, `PlaybackQueueTest`) ; émulateur Android 15 : import SAF, lecture réelle, file, aléa, répétition, A/B, seek, 3D→8D en lecture, notification, lecture en arrière-plan, relance, fichier supprimé géré proprement. Détails : [docs/releases/v0.5.0-alpha01.md](docs/releases/v0.5.0-alpha01.md) · [docs/MUSIC_PLAYER.md](docs/MUSIC_PLAYER.md) · [docs/DSP_MUSIC_VALIDATION_V05.md](docs/DSP_MUSIC_VALIDATION_V05.md) · [docs/OPEN_SOURCE_RESEARCH_V05.md](docs/OPEN_SOURCE_RESEARCH_V05.md).

## Nouveautés v0.4

- **Interface Plasma** : les 7 pages HTML fournies (Accueil orbe, Modes, Studio, Presets, Visualiseur, Paramètres, Widget 4×2) sont intégrées telles quelles dans **un seul WebView** (une seule fenêtre) et fonctionnent **hors-ligne** (Tailwind et polices embarqués, aucune permission `INTERNET`).
- **Contrôles réels** : chaque contrôle pilote le vrai moteur (modes 3D/4D/8D/16D/360, Power, Bass/Clarity/Space, SMART, presets audio, EQ 5 bandes, DSP, A/B, visualiseur, langue/thème/couleurs). Les valeurs codées en dur (124 BPM, 60 FPS, cartes fictives) sont remplacées par l'état et les mesures réelles (spectre, niveaux, onsets, tempo, FPS).
- **Outils** : appui long sur le logo → tiroir « Outils Sonic Sphere » (lecture, widget HTML, anciens écrans Compose : MIX, SMART, Appareils, Diagnostic, Guide…).
- **Moteur** : analyseur de flux toujours actif en lecture (tempo/onsets réels pour tous les modes), nouvelles commandes atomiques, détection casque Bluetooth optionnelle.
- **Preuves DSP** : 8 tests mesurés (`DspProofTest`) + 6 tests de mappage (`PlasmaControlTest`), soit **199 tests JVM**. Détails : [docs/releases/v0.5.0-alpha01.md](docs/releases/v0.5.0-alpha01.md) · [docs/MUSIC_PLAYER.md](docs/MUSIC_PLAYER.md) · [docs/DSP_MUSIC_VALIDATION_V05.md](docs/DSP_MUSIC_VALIDATION_V05.md) · [docs/OPEN_SOURCE_RESEARCH_V05.md](docs/OPEN_SOURCE_RESEARCH_V05.md) · [docs/releases/v0.4.0-alpha01.md](docs/releases/v0.4.0-alpha01.md) · [docs/PLASMA_INTERFACE.md](docs/PLASMA_INTERFACE.md) · [docs/OPEN_SOURCE_RESEARCH_V04.md](docs/OPEN_SOURCE_RESEARCH_V04.md).

## Nouveautés v0.3

- **Sonic Core** : sphère noire liquide qui réagit au flux réellement traité (basses, médiums, aigus, niveau de sortie, sources spatiales). Réagit aux changements de mode/profil, mode détaillé / léger / désactivé, adaptation automatique aux performances.
- **6 visualiseurs** : Sonic Core, Waveform (forme d'onde réelle), Spectrum (48 bandes), Particle Field, Orbital (sources spatiales réelles), Neural. Lecture sans verrou des tampons du moteur : le thread audio n'est jamais bloqué.
- **7 sections** : Accueil, Modes, Studio, Préréglages, Appareils, Visualiseur, Paramètres.
- **Studio** : égaliseur graphique 10 bandes (±9 dB, 7 préréglages), Bass Engine (Boost, Enhancement, Adaptive Bass), Clarté (Voix, Dialogues), comparaison A/B, sauvegarde en profil.
- **10 profils audio** : Music, Cinema, Gaming, Podcast, Classical, Electronic, Rock, Acoustic, Night, Neutral.
- **Head Tracking** : activation, méthode (simulée ou capteurs du téléphone), sensibilité, recentrage, compatibilité. Les capteurs du téléphone sont une **approximation de l'orientation de l'appareil**, pas un suivi de la tête. Le suivi natif (casque compatible) et la caméra ne sont **pas implémentés** et sont affichés comme indisponibles. La caméra n'est jamais ouverte ; le capteur s'arrête en pause.
- **Découvrir Sonic Sphere**, **Guide des fonctionnalités** (14 fiches : nom, description, fonctionnement, utilité, paramètres, compatibilité, limites) et **tutoriel** rejouable.
- **Personnalisation** : 4 couleurs d'accent, visualiseur par défaut, réinitialisation des paramètres (profils conservés).

## Validation de cette version

- **Validation v0.18.0-alpha01 (28/12/2026)** : `./gradlew --no-daemon --offline :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease` → **500 tests JVM, 0 échec** (dont `V018StereoBalanceTest` 7, `V018AtmosphereAudibleTest` 4, `V018SmartImmersiveStylesTest` 2) ; builds Debug et Release réussis ; APK Release **144 089 347 octets**, versionCode 25, SHA-256 `727ae6168082474e85e95cc1ac994dd6f35afa74467d0b567ff0fb449ae0b04a`, signature v2 valide, digest GitHub identique. Mesures numériques : 3D Spatial −0,00 dB (avant +5,57), Horizon +0,01 dB (avant +3,57), modes statiques ≤ 0,03 dB, Ambisonics ±2,2 dB (moyenne +0,04), 4D/8D/16D ≈ 0 sur un cycle, transition 8D → 3D 0,00 dB, bypass bit-à-bit identique ; atmosphère audible à 0,95 FS avec sortie ≤ 0,985 FS ; bruitages centrés, fin < 3 s. **Aucune écoute réelle ni validation Pixel 6a / Android 16** : voir [docs/TEST_PROTOCOL_V018.md](docs/TEST_PROTOCOL_V018.md) et [docs/AUDIT_V018.md](docs/AUDIT_V018.md).
- **Validation v0.10.0-alpha01 (27/12/2026)** : `./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease` (en ligne, cache hors ligne absent après restauration) → **429 tests JVM, 0 échec, 0 ignoré** (51 suites ; +14 `V010AiAnalysisTest`, `V010ArtisticDirectorTest`), lint 0 erreur / 15 avertissements ; Debug 35 793 976 o, Release **27 756 565 o** signé v2 (certificat `0d06d943…`, identique à v0.9), zipalign OK, versionCode 17 ; SHA-256 vérifié après téléchargement anonyme de l'asset de release. **Aucune validation sur appareil ni écoute réelle** : statuts `JVM ONLY` / `NON VÉRIFIÉ` dans [docs/TEST_REPORT_V010.md](docs/TEST_REPORT_V010.md), [docs/LISTENING_PROTOCOL_V010.md](docs/LISTENING_PROTOCOL_V010.md). Documentation/README : règle [docs/RELEASE_MAINTENANCE.md](docs/RELEASE_MAINTENANCE.md) et contrôle automatique `README Release Check`.
- **Validation v0.9.0-alpha01 (27/12/2026)** : `./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease --offline` → **415 tests JVM, 0 échec, 0 ignoré** (49 suites ; +29 `V090CaptureDiagnosticsTest`, `V090ArtisticDirectorTest`, `V090PresetCatalogTest`), lint 0 erreur / 15 avertissements ; Debug 35 777 596 o, Release **27 740 185 o** signé v2, zipalign OK, versionCode 16 ; `node --check bridge.js` OK ; SHA-256 vérifié après téléchargement anonyme de l'asset de release. **Aucune validation sur appareil ni écoute réelle** : statuts `JVM ONLY` / `NON VÉRIFIÉ` dans [docs/TEST_REPORT_V090.md](docs/TEST_REPORT_V090.md), [docs/LISTENING_PROTOCOL_V090.md](docs/LISTENING_PROTOCOL_V090.md). Documentation/README : règle [docs/RELEASE_MAINTENANCE.md](docs/RELEASE_MAINTENANCE.md) et contrôle automatique `README Release Check`.
- **Validation v0.8.0-alpha01 (27/12/2026)** : `./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease --offline` → **386 tests JVM, 0 échec, 0 ignoré** (46 suites ; +20 `V080SmartDirectorTest`, `V080DspSignalTest`, `V080ModeCatalogueTest`), lint 0 erreur / 15 avertissements ; Debug 35 629 924 o, Release **27 608 937 o** signé v2, zipalign OK, versionCode 15 ; `node --check bridge.js` OK ; SHA-256 vérifié après téléchargement anonyme de l'asset de release. **Aucune validation sur appareil ni écoute réelle** : statuts `JVM ONLY` / `NON VÉRIFIÉ` dans [docs/TEST_REPORT_V080.md](docs/TEST_REPORT_V080.md). Documentation/README : règle [docs/RELEASE_MAINTENANCE.md](docs/RELEASE_MAINTENANCE.md) et contrôle automatique `README Release Check`.
- **Validation v0.7.4-alpha01 (27/12/2026)** : `./gradlew testDebugUnitTest lintDebug --offline` → **366 tests JVM, 0 échec** (5 nouveaux `V074RegressionTest`), lint 0 erreur / 15 avertissements ; Debug 35 552 343 o, Release **27 524 705 o** signé v2, zipalign OK, versionCode 14 ; SHA-256 vérifié après téléchargement anonyme de l'asset de release. **Aucune validation sur appareil ni écoute réelle** : statuts `JVM ONLY` / `NON VÉRIFIÉ` dans [docs/TEST_REPORT_V074.md](docs/TEST_REPORT_V074.md). Documentation/README : règle [docs/RELEASE_MAINTENANCE.md](docs/RELEASE_MAINTENANCE.md) et contrôle automatique `README Release Check`.
- **Validation v0.6.0 (26/12/2026, mission product completion)** : `./gradlew --no-daemon :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease` → **259 tests JVM, 0 échec, 0 ignoré** (29 suites), lint 0 erreur (14 avertissements, 5 informations), APK Release signé 27 339 117 octets (SHA-256 `f285900bb85a58d3ea1a3384513462e7bc1f0ad424d18a65f7bb1a62ad2ec5c3`, v2, zipalign OK, non debuggable, versionCode 8). **Émulateur Android 15** (sans audio, APK Release) : installation neuve et mise à jour depuis v0.5.1.1, barre « Importer de la musique » visible, import SAF (9 morceaux, 2 rejetés avec message), lecture réelle (`44100 Hz · 2 canaux · PCM 16 bits`), répétition/aléa, 8D/360, SMART, **A/B sous SMART**, Paramètres depuis Modes/Studio, arrière-plan + MediaSession, redémarrage (état + musique locale), fichier supprimé, widget 4×2 (`En lecture · <titre>`, Pause/Play, relance après fin de file), file terminée → Lecture relance, 0 crash / 0 ANR (Release). **Non vérifié** : écoute réelle, Pixel 6a, casque/Bluetooth, appels réels, écran verrouillé réel. Détails : [docs/PRODUCT_AUDIT_V06.md](docs/PRODUCT_AUDIT_V06.md) · [docs/releases/v0.6.0-alpha01.md](docs/releases/v0.6.0-alpha01.md).
- **Validation v0.5.1.1 (26/12/2026, build final)** : `./gradlew --no-daemon :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease` → **245 tests JVM, 0 échec, 0 ignoré** (27 suites), lint 0 erreur (14 avertissements), APK Release signé 27 337 949 octets (SHA-256 `38894bfa236d4e7bc64611dd66a31f7d1076ab1b6946efd8cac0cd393bfefcb9`, v2, zipalign OK, non debuggable). **Émulateur Android 15** (sans audio, APK Release installé en mise à jour de la v0.5.1 sur versionCode 7) : import SAF M4A/OGG/FLAC/MP3, décodeurs `c2.android.aac.decoder`, `c2.android.flac.decoder`, `c2.android.mp3.decoder`, `c2.android.vorbis.decoder`, MP3 CC0 3:30 (44 100 Hz · 2 canaux), seek 0:38 → 2:44, pause/reprise (MediaSession + notification), avance de file 1/5 → 5/5, répétition non/fichier/morceau, aléa (3/5 → 2/5), écran éteint + arrière-plan (PLAYING), boutons notification pause/play/suivant, appel entrant simulé (PAUSED puis reprise), fichier supprimé → piste suivante (0 crash), A/B « B · TRAITÉ » (`48 KHZ · LIVE`) ↔ « A · ORIGINAL » (`48 KHZ · BYPASS`), « A/B égalisé » (badge ⚖), 360 → 8D et Spatial Widener en lecture, SMART sur PCM réel (« Dialogue / Podcast », voix, confiance 95 %, intensité 74 %, « SMART · 3D Spatial »), 0 crash / 0 ANR. **Non vérifié** : écoute réelle, mesures Pixel 6a, casque/Bluetooth, appels réels, écran verrouillé réel. Détails : [docs/releases/v0.5.1.1-alpha01.md](docs/releases/v0.5.1.1-alpha01.md).
- **Validation v0.5.1 (26/12/2026, build final)** : `./gradlew --no-daemon :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease` → **245 tests JVM, 0 échec, 0 ignoré** (27 suites), lint 0 erreur (14 avertissements), APK Release signé 27 337 949 octets (SHA-256 ci-dessus, v2, zipalign OK, non debuggable). **Émulateur Android 15** (sans audio, APK Release installé en mise à jour de la v0.5.0) : MP3 CC0 de 3:30 importé par SAF (métadonnées + pochette), décodé par `c2.android.mp3.decoder`, format « 44100 Hz · 2 canaux · PCM 16 bits », lecture, seek, pause/reprise, avance et fin de file, A/B « B · TRAITÉ » ↔ « A · ORIGINAL » et « A/B égalisé » (badge ⚖), 8D → 360 en lecture, SMART sur PCM réel (décision « 3D Spatial · Musique calme · 80 % »), lecture en arrière-plan 15 s et écran éteint 12 s (session PLAYING, service au premier plan, notification), touches média pause/play/next, appel entrant simulé (PAUSED sur perte de focus, reprise après annulation), fichier supprimé → erreur rattrapée et morceau suivant lu, 0 crash / 0 ANR. **Non vérifié** : 15 tests d'écoute, mesures Pixel 6a, casque/Bluetooth, appels réels, écran verrouillé réel. Détails : [docs/releases/v0.5.1-alpha01.md](docs/releases/v0.5.1-alpha01.md).
- **Validation v0.5 (26/12/2026, build final)** : `./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease` → **231 tests JVM, 0 échec, 0 ignoré**, lint 0 erreur (14 avertissements bénins), APK Release signé 27 124 937 octets (SHA-256 ci-dessus, signature v2, zipalign OK, non debuggable). **Émulateur Android 15** (audio désactivé) avec APK debug puis APK Release : import SAF de 8 morceaux (MP3/M4A/OGG/FLAC) sans copie, métadonnées réelles, lecture décodée (`c2.android.mp3.decoder`) affichée « DSP : 48000 Hz · 2 canaux · PCM 16 bits », auto-avance dans la file, pause/reprise, précédent/suivant, aléa, répétition file, A/B égalisé, seek, 3D→8D pendant la lecture, BPM réel 119, mini-lecteur sur Home, notification média (id 4102, 3 actions) visible, **lecture en arrière-plan 25 s** (session PLAYING, service au premier plan, ~19 % d'un cœur, 319 Mo RSS), relance avec état restauré, fichier supprimé → erreur journalisée sans crash et passage au morceau suivant. **Non testé faute de Pixel 6a physique** : latence, écoute au casque, batterie réelle, boutons casque/Bluetooth, écran verrouillé, appels. Détails : [docs/releases/v0.5.0-alpha01.md](docs/releases/v0.5.0-alpha01.md).
- **Validation v0.4 (26/12/2026, build final)** : `./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease` → **199 tests JVM, 0 échec**, lint 0 erreur (11 avertissements), APK Release signé 21 031 070 octets (SHA-256 ci-dessus, signature v2, zipalign OK). **Émulateur Android 15** (APK debug puis APK Release 0.4.0-alpha01 installé et lancé, 0 crash) : Accueil hors-ligne (`48 KHZ · STANDBY`, `3D Spatial`, `+0.0 dB`, `2 WAVES`), Power ON → lecture réelle et **117 BPM mesuré** (générateur interne), BASS +2 dB → `LOW END +2.0 dB` / `5 WAVES`, PRESET → `Music`, page Modes (état réel `CUSTOM`), Studio (EQ 60 Hz `+1`, Sub-Harmonic Bass `ON`, A/B → `A · ORIGINAL`), Presets (Cinema → `ACTIVE`, `CINEMA`, cartes fictives retirées), Visualiseur (`Harmonic Plasma`, FPS mesuré 7–11 sur émulateur logiciel), Paramètres (Ambre → `AMBER TITANIUM`, English → libellés traduits, retour → Accueil ambre conservé), Widget 4×2 dans le même WebView, tiroir Outils par appui long sur le logo. **Non testé** : appareil physique, Musicolet, casques Bluetooth, latence/CPU réels ; bascule visuelle d'un style du visualiseur non confirmée par capture. Détails : [docs/releases/v0.4.0-alpha01.md](docs/releases/v0.4.0-alpha01.md).
- **Validation v0.3 (conservée)** : **Validation réelle (26/12/2026, build final après correctifs d'audit)** : `./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease` → **185 tests JVM, 0 échec**, lint 0 erreur (11 avertissements), APK Release signé 19 379 414 octets (SHA-256 ci-dessus, signature v2, zipalign OK). **Émulateur Android 15** : installation, lancement, 7 onglets, lecture réelle (« Moteur actif »), Studio (EQ 10 bandes réelles, préréglage Basses appliqué → mode CUSTOM, réglages conservés après changement d'onglet et après fermeture/relance), A/B avec Bypass mémorisé/restauré, Modes (Binaural / Headphone 3D appliqué), SMART en lecture réelle (4D Motion, « Musique rythmée », confiance 90 %, ≈117 BPM), écran MIX, visualiseurs Waveform, Spectrum, Particle Field, Orbital et Neural alimentés par le signal réel, Head Tracking par capteurs (capteur de rotation actif à 50 Hz, lacet/tangage réels, recentrage, capteur arrêté en pause), Découvrir, Guide, Diagnostic (API 35, 48 kHz, bloc 256, CPU 1,8 %), réinitialisation (Studio → Plat 0,0 ; empreintes A/B conservées), overlay (activation, panneau, Pause, ✕, position mémorisée, retrait de permission → fermeture propre, 75 s en arrière-plan). Téléchargement anonyme du lien stable, SHA-256 et installation vérifiés après publication.
- **Non testé faute d'appareil physique** : casques filaire/Bluetooth, changements de route, appels et interruptions, latence et consommation réelles, redémarrage du téléphone. Head Tracking natif et caméra : non implémentés (affichés indisponibles). Détails : [docs/releases/v0.3.0-alpha01.md](docs/releases/v0.3.0-alpha01.md).

Détails : [docs/releases/v0.4.0-alpha01.md](docs/releases/v0.4.0-alpha01.md) · [docs/PLASMA_INTERFACE.md](docs/PLASMA_INTERFACE.md) · [docs/OPEN_SOURCE_RESEARCH_V04.md](docs/OPEN_SOURCE_RESEARCH_V04.md) · [docs/releases/v0.3.0-alpha01.md](docs/releases/v0.3.0-alpha01.md) · [docs/FEATURE_AUDIT.md](docs/FEATURE_AUDIT.md) · [docs/SESSION_HANDOFF.md](docs/SESSION_HANDOFF.md) · [CHANGELOG.md](CHANGELOG.md).

## Statut honnête par fonctionnalité

| Fonctionnalité | Statut | Remarque |
|---|---|---|
| Lecteur de musique local (import SAF sans copie, bibliothèque, file, seek, aléa, répétition, persistance, relance après fin de file) | TESTÉE JVM + ÉMULATEUR (v0.6.0) | Validé sur émulateur Android 15 en v0.6.0 ; non re-testé sur appareil depuis ; 429 tests JVM v0.10.0-alpha01 ; pas d'écoute réelle |
| Chaîne DSP sur musique réelle (décodeur → PCM → EngineCore → 48 kHz stéréo PCM16) | TESTÉE JVM (v0.10.0-alpha01) ; émulateur v0.6.0 | 429 tests JVM v0.10 dont `V080DspSignalTest` (crêtes, réponse fréquentielle, phase/latence, largeur, silences, transitoires, commutation sans clic), `RealMusicDspTest` (7 pistes synthétiques) et audit DSP des piles artistiques ; écoute réelle **non vérifiée** |
| Lecture en arrière-plan, MediaSession, notification | TESTÉE SUR ÉMULATEUR | Session PLAYING 25 s après touche Accueil, service au premier plan, notification visible ; écran verrouillé, casque et interruptions non testés (pas de matériel) |
| A/B fiable (A bit-exact aligné 64 trames, mode égalisé séparé, actif aussi en SMART/MIX) | TESTÉE JVM + ÉMULATEUR | Fondu de changement de plan 4 ms, écart égalisé ≤ 0,27 dB ; bascule A/B vérifiée en mode statique et **sous SMART** (v0.6.0 : le bypass était ignoré en SMART/MIX avant correction) ; v0.7.4 : bypass bit-exact et fondu couverts par les tests JVM ; écoute réelle non faite |
| SMART Music Director sur PCM réel (mémoire, structure, 2 personnalités, hystérésis, silence) | TESTÉE JVM (v0.10.0-alpha01) ; émulateur v0.6.0 | v0.8 : mémoire 3 fenêtres, sections estimées, « ne rien faire », clipping (`V080SmartDirectorTest`) ; v0.9 : `ArtisticDirector` intégré (`V090ArtisticDirectorTest` 14 tests) ; corrélation musicale réelle et écoute **non vérifiées** |
| Direction artistique (`ArtisticDirector` : compréhension probabiliste 7 atmosphères, intention, 9 couches adaptatives, lissage/hystérésis, repli) | TESTÉE JVM (v0.10.0-alpha01) ; NON TESTÉE APPAREIL | v0.10 : Balanced avec objectif propre (fidélité, sans relief/air/chaleur/mouvement), anticipation bornée des montées, hôte IA local asynchrone **sans modèle embarqué** (`aiAvailable = false`, 0 inférence) ; 18 tests JVM `V090`+`V010` + 10 `V010AiAnalysisTest` ; écoute réelle **non faite**, effet perçu non validé |
| Interface Plasma (7 pages HTML, 1 WebView, hors-ligne) | PARTIELLEMENT VÉRIFIÉE (v0.9.0-alpha01) | v0.10 : carte Direction artistique enrichie (anticipation, statut IA explicite, réglages IA), bouton « Modes & son » dans le lecteur ; `node --check bridge.js` OK ; rendu WebView réel **non vu** en v0.10 (validation émulateur partielle en v0.6.0) |
| Traitement de Musicolet / audio système | NON SUPPORTÉ (API publique) | AudioEffect sur session tierce et effet global impossibles ; AudioPlaybackCapture = copie seulement (traitée en v0.9, sous réserve de la politique de l'application source et de validation sur appareil) ; voir `docs/OPEN_SOURCE_RESEARCH_V04.md` et `docs/AUDIT_CAPTURE_V090.md` |
| Moteur DSP (22 blocs, 32 modes, MIX, SMART, Auto EQ) | TESTÉE JVM (v0.10.0-alpha01) | 429 tests JVM ; piles artistiques bornées (crêtes ≤ 0,9702, deux canaux audibles, commutation sans discontinuité), 32 modes bornés ≤ 1,0 sur entrée chaude, Peak Guard ≤ 0,92, latence bypass 0, latence non-bypass < 5 ms (JVM v0.8), modes Music distincts ; écoute réelle **non vérifiée** |
| 6 visualiseurs (Sonic Core, Waveform, Spectrum, Particle Field, Orbital, Neural) | PARTIELLEMENT VÉRIFIÉE (v0.7.4) | Mapping des clés réparé (`sonic_core`, `spectrum`, `orbital`) et testé JVM ; rendu réel dans la WebView **non vu** en v0.7.4 (vu sur émulateur en v0.4/v0.6) |
| Studio (EQ, Bass Engine, Clarté, A/B, Contrôle du son) | TESTÉE JVM + ÉMULATEUR (v0.6.0) | Couches réelles, session sauvegardée et A/B vérifiés sur émulateur en v0.6.0 ; panneau « Contrôle du son » ajouté en v0.7.4 (compilé, rendu non vu) |
| Presets : 10 profils audio (Music…Neutral), 9 presets techniques supprimés, presets spatiaux préservés | TERMINÉE ET TESTÉE (JVM) | 42 profils intégrés au total (23 modes restants + 10 audio + 4 démos + 5 casque) ; suppression des 9 presets techniques (`REMOVED_TECHNICAL_PRESET_IDS`), presets spatiaux inchangés, profils utilisateur conservés (`V090PresetCatalogTest`) |
| MIX / SMART (automatisation, panneau page Modes ; personnalités) | TESTÉE JVM (v0.10.0-alpha01) ; émulateur v0.6.0 | v0.9 : SMART Immersive = `artisticPlan` (couches adaptatives, plafonds, voix, clipping, hystérésis), SMART Balanced = `smartPlan` discret conservé (× 0,42, sans mouvement) ; v0.10 : Balanced compose ses propres cibles de fidélité, anticipation de montée lissée, préférences `aiEnabled`/`aiEconomyMode` persistées ; plans MIX/SMART, bypass, couches rapides, persistance de `personality` testés JVM ; rendu non vu |
| Modes (catalogue 32 modes + 2 Intelligence, application) | TESTÉE JVM (v0.10.0-alpha01) ; émulateur v0.6.0 | 24 modes préservés (dont Instrumental) + outils ; 32 modes réels avec fiches enrichies + cartes #23/#24 ; activation réelle via `modeId`, `smartPersonality` ; page non vue en v0.9 ; DSP couvert par les tests JVM |
| Découvrir, Guide 14 fiches, Diagnostic | TESTÉE JVM + ÉMULATEUR (écrans ouverts) | Guide ouvert depuis la tuile « Guide » de l'Accueil ; Découvrir et Diagnostic (valeurs réelles) ouverts depuis Paramètres ; contenu des 14 fiches vérifié par `HelpContentTest` |
| Accès rapide aux modes récents / historique des profils | NON IMPLÉMENTÉ | Absents de cette version (Phase 4 partielle) |
| Head Tracking par capteurs du téléphone | PARTIELLE, HONNÊTE, TESTÉE SUR ÉMULATEUR | Approximation de l'orientation (vecteur de rotation, lissage, recentrage) ; pas un suivi de tête. Lacet/tangage réels vérifiés par injection de capteurs émulés |
| Head Tracking natif / caméra | NON RÉALISABLE ICI | Non implémenté ; listé indisponible dans l'application |
| Overlay flottant | CODE + COMPILATION VÉRIFIÉS (v0.9.0-alpha01) ; NON TESTÉ SUR APPAREIL | Service de premier plan `specialUse`, permission `Settings.canDrawOverlays`, état `overlayStarting` (« DÉMARRAGE… ») et « ACTIF » seulement après confirmation `onOverlayServiceState` ; refus/permission/Android 16 → message et état inactif ; validation appareil non faite |
| Profils, import/export, persistance | TERMINÉE ET TESTÉE (JVM) | Format JSON versionné |
| Widgets, service de premier plan | TESTÉS SUR ÉMULATEUR (widget 4×2, v0.6.0) | Widget 4×2 placé sur le lanceur Android 15 : statut réel « En lecture · <titre> », boutons Pause/Play, relance après fin de file ; widget 2×1 listé mais non placé ; launcher réel non testé ; non re-testé en v0.7.4 |
| Capture externe (AudioPlaybackCapture / MediaProjection) | CODE + TESTS JVM (v0.9.0-alpha01) ; **NON TESTÉE SUR APPAREIL** | v0.9 : consentement vérifié, service `mediaProjection` obligatoire, callback précoce, plus de vol de focus en capture, arrêt propre, `DSP_SILENT` distinct, diagnostic 9 étapes (12 verdicts), lecteurs anonymes, journal 160 lignes sans audio ; aucune identification d'application, aucun Notification Listener / Usage Access ; capture réelle YouTube/Musicolet/navigateur/jeu **non vérifiée** — voir `docs/AUDIT_CAPTURE_V090.md` |
| Équilibre L/R, orbites 4D/8D/16D, Artistic Atmosphere et bruitages (v0.18.0-alpha01) | TESTÉE JVM ; ÉCOUTE NON VÉRIFIÉE | 500 tests JVM (dont `V018StereoBalanceTest`, `V018AtmosphereAudibleTest`, `V018SmartImmersiveStylesTest`) : biais centré ≤ 0,03 dB en statique, 3D −0,00 dB, Horizon +0,01 dB, Ambisonics ±2,2 dB, transition 8D → 3D 0,00 dB ; atmosphère audible (0,95 FS, sortie ≤ 0,985 FS) ; bruitages centrés de 2,6 s ; ressenti, confort des orbites et distinction des 3 styles à valider à l'écoute (`docs/TEST_PROTOCOL_V018.md`) |
| APK Release signé (v0.18.0-alpha01) | CONSTRUITE ET VÉRIFIÉE | Signature v2 valide, SHA-256 `727ae616…` (144 089 347 o, versionCode 25, versionName 0.18.0-alpha01), identique au digest GitHub de l'asset `SonicSphere.apk` ; validation physique Pixel 6a **non faite** |
| README, liens de téléchargement et notes de version | VÉRIFIÉ AUTOMATIQUEMENT | Bloc « Dernière version publiée » synchronisé avec la release `v0.18.0-alpha01` ; contrôle `README Release Check` (`.github/workflows/readme-release-check.yml`, `scripts/check_readme_release.py`) ; règle permanente `docs/RELEASE_MAINTENANCE.md` |
| Validation audio réelle / appareil physique (v0.18.0-alpha01) | NON VÉRIFIÉE | Aucun appareil ni sortie audio dans l'environnement : écoute, centrage perçu, confort des orbites, distinction des styles, bruitages, WebView réelle, overlay, latence/CPU/température/énergie et Android 16 non testés (voir `docs/TEST_PROTOCOL_V018.md`, `docs/AUDIT_V018.md`) |

## Limites connues

- Pas de traitement audio système global : Android ne le permet pas sans root ni contournement. Sonic Sphere traite ses propres sources et, en bêta, les flux d'applications qui autorisent la capture.
- **v0.18.0-alpha01 non vérifiée sur appareil** : aucun téléphone ni sortie audio dans l'environnement ; écoute réelle, centrage perçu, confort des orbites, distinction des styles, bruitages, rendu WebView réel, overlay, latence, CPU/RAM/énergie et compatibilité Android 16 (`targetSdk 35`) ne sont pas testés (DSP validé par tests JVM et mesures numériques uniquement). Protocole : [docs/TEST_PROTOCOL_V018.md](docs/TEST_PROTOCOL_V018.md) ; audit : [docs/AUDIT_V018.md](docs/AUDIT_V018.md). Les limites v0.10 ci-dessous restent valables.
- **Capture externe** : les correctifs v0.9 (consentement, service `mediaProjection`, callback, focus, arrêt) sont couverts par compilation et tests JVM, pas par une capture réelle sur Pixel 6a. Les applications qui interdisent `AudioPlaybackCapture` restent non capturables par API publique ; aucun contournement DRM n'est tenté. Le son source continue d'être joué par l'application source.
- **Direction artistique et limites IA (v0.18)** : l'analyse d'atmosphère est une **estimation DSP probabiliste locale** (7 hypothèses, confiance, incertitude) ; **sans prédiction IA fraîche** (CLAP2-M + emotion42, confiance ≥ 0,25, fenêtre 10 s), **le directeur artistique s'abstient volontairement** et Artistic Atmosphere reste silencieuse ; les bruitages n'existent qu'en Cinematic / Dreamscape sur transition détectée (jamais en Director) ; la pertinence musicale et l'effet perçu attendent l'écoute comparative (`docs/TEST_PROTOCOL_V018.md`). En v0.10, l'hôte IA asynchrone (`AiAnalysisHost`) était prêt mais désactivé faute de modèle ; Balanced a son propre objectif de fidélité et l'anticipation des montées est bornée/lissée (`docs/LISTENING_PROTOCOL_V010.md`).
- **SMART Music Director** : sections, élément dominant et voix sont des **estimations heuristiques locales** sans modèle ML ; les seuils sont validés par signaux synthétiques (`V080SmartDirectorTest`) et attendent une validation à l'écoute (`docs/LISTENING_PROTOCOL_V080.md`).
- **Overlay et Android 16** : sur Pixel 6a sous Android 16, l'autorisation « Afficher par-dessus » peut rester bloquée pour une installation hors magasin (paramètres sensibles) ; aucun contournement n'est tenté, l'application reste utilisable sans overlay.
- La spatialisation est un rendu binaire stéréo (HRTF-lite paramétrique local) : ce n'est pas un système multicanal physique ; pas de HRTF mesurée ni de décodage/certification Dolby Atmos (le profil « Atmos-inspired » reste non certifié).
- Le suivi de tête par capteurs est une approximation ; le vrai suivi natif nécessite un périphérique compatible et une API dédiée, absent de cette version.
- Les profils casque sont génériques par catégorie (Android ne révèle pas le modèle).
- L'égaliseur du Studio est graphique (pas de Q/fréquence libres).
- Pas de Pixel 6a physique : latence, qualité d'écoute au casque, autonomie réelle, boutons casque/Bluetooth et écran verrouillé ne sont pas mesurés ; l'émulateur est sans sortie audio.
- SMART peut confondre double temps et temps simple ; depuis v0.5.1 la voix seule (confiance 0,25) et l'acoustique (0,34) masquent leur BPM, qui n'est affiché que si la confiance est suffisante.
- Émulateur sans sortie audio : aucun test d'écoute n'a été fait ; les chiffres CPU/RSS de l'émulateur ne représentent pas un Pixel 6a.
- Illustration de notification : l'URI `file://` du stockage privé n'est pas lisible par SystemUI (journal ENOENT) ; la pochette s'affiche dans l'application (cosmétique, préexistant).
- Interface HTML (pages gérées par le propriétaire) : la langue et le thème clair ne couvrent que `settings.html` ; l'orbe Power est un interrupteur de traitement (ON = traité, OFF = bypass) et ne lance la lecture qu'au second appui depuis l'arrêt ; des valeurs d'exemple des pages sont visibles ~1 s avant le premier état sur appareil lent. Le panneau Automatisation SMART/MIX (avec choix de personnalité et état du directeur) et le panneau de comparaison des presets sont disponibles sur les pages Modes et Presets depuis v0.8 (rendu réel non vu).
- Après la fin de la file, l'état affiché par le widget peut rester « En pause » ~1 s pendant la reconnexion du service avant de passer à « En lecture · <titre> ».
- Persistance MIX/SMART : l'état runtime (`sonicsphere.automation-state` v1) est testé JVM ; la restauration réelle après redémarrage sur appareil n'est pas re-vérifiée en v0.7.4.

## Documentation

- [docs/RELEASE_NOTES_V018.md](docs/RELEASE_NOTES_V018.md) — notes de version détaillées v0.18.0-alpha01
- [docs/releases/v0.18.0-alpha01.md](docs/releases/v0.18.0-alpha01.md) — fiche de release v0.18.0-alpha01
- [docs/TEST_PROTOCOL_V018.md](docs/TEST_PROTOCOL_V018.md) — protocole de validation utilisateur Pixel 6a / Android 16
- [docs/AUDIT_V018.md](docs/AUDIT_V018.md) — audit audio v0.18 (centrage, orbites, Artistic Atmosphere, bruitages, mesures et rapport)
- [docs/RELEASE_NOTES_V090.md](docs/RELEASE_NOTES_V090.md) — notes de version détaillées v0.9.0-alpha01
- [docs/releases/v0.9.0-alpha01.md](docs/releases/v0.9.0-alpha01.md) — fiche de release v0.9.0-alpha01
- [docs/AUDIT_CAPTURE_V090.md](docs/AUDIT_CAPTURE_V090.md) — audit de la capture audio externe (défauts, causes, corrections, 9 étapes, matrice applications)
- [docs/CAPTURE_PIPELINE_V090.md](docs/CAPTURE_PIPELINE_V090.md) — chaîne de capture externe (consentement → service → AudioRecord → PCM → DSP → sortie)
- [docs/AI_RESEARCH_V090.md](docs/AI_RESEARCH_V090.md) — étude comparative des solutions IA et licences (aucun modèle intégré)
- [docs/ARTISTIC_DIRECTOR_V090.md](docs/ARTISTIC_DIRECTOR_V090.md) — architecture ArtisticDirector (niveaux A–D, probabilités, couches, repli)
- [docs/SMART_IMMERSIVE_V090.md](docs/SMART_IMMERSIVE_V090.md) — SMART Immersive continue et SMART Balanced
- [docs/DSP_AUDIT_V090.md](docs/DSP_AUDIT_V090.md) — audit DSP v0.9 (séparation, crêtes, transitions, limites)
- [docs/TEST_REPORT_V090.md](docs/TEST_REPORT_V090.md) — rapport de test et statuts honnêtes v0.9.0-alpha01
- [docs/LISTENING_PROTOCOL_V090.md](docs/LISTENING_PROTOCOL_V090.md) — protocole d'écoute comparative v0.9 (original / Balanced / Immersive v0.8 / Immersive v0.9)
- [docs/RELEASE_NOTES_V080.md](docs/RELEASE_NOTES_V080.md) — notes de version détaillées v0.8.0-alpha01 (historique)
- [docs/releases/v0.8.0-alpha01.md](docs/releases/v0.8.0-alpha01.md) — fiche de release v0.8.0-alpha01 (historique)
- [docs/AUDIT_V080.md](docs/AUDIT_V080.md) — audit v0.8 (état initial, écarts au guide, décisions)
- [docs/ARCHITECTURE_V080.md](docs/ARCHITECTURE_V080.md) — architecture V0.8 (chaîne audio, interfaces, performance)
- [docs/MODES_V080.md](docs/MODES_V080.md) — catalogue des 24 modes spécifiés + 10 outils, fiches techniques
- [docs/SMART_DIRECTOR_V080.md](docs/SMART_DIRECTOR_V080.md) — SMART Music Director (mémoire, structure, personnalités, tests)
- [docs/OPEN_SOURCE_RESEARCH_V080.md](docs/OPEN_SOURCE_RESEARCH_V080.md) — recherche open source v0.8 (13 projets, licences, aucune dépendance ajoutée)
- [docs/TEST_REPORT_V080.md](docs/TEST_REPORT_V080.md) — rapport de test et statuts honnêtes v0.8.0-alpha01
- [docs/LISTENING_PROTOCOL_V080.md](docs/LISTENING_PROTOCOL_V080.md) — protocole d'écoute comparative
- [docs/CAPTURE_OVERLAY_V080.md](docs/CAPTURE_OVERLAY_V080.md) — capture externe et overlay (limites, Android 16, états)
- [docs/RELEASE_MAINTENANCE.md](docs/RELEASE_MAINTENANCE.md) — **règle permanente** README / dernière release publiée, liens de téléchargement, checklist et contrôle automatique
- [docs/RELEASE_NOTES_V074.md](docs/RELEASE_NOTES_V074.md) — notes de version détaillées v0.7.4-alpha01
- [docs/releases/v0.7.4-alpha01.md](docs/releases/v0.7.4-alpha01.md) — fiche de release v0.7.4-alpha01
- [docs/AUDIT_V074.md](docs/AUDIT_V074.md) — audit v0.7.4 (matrice Problème / Cause / Preuve / Correction, historique Git)
- [docs/TEST_REPORT_V074.md](docs/TEST_REPORT_V074.md) — rapport de test et statuts honnêtes v0.7.4-alpha01
- [docs/OPEN_SOURCE_RESEARCH_V074.md](docs/OPEN_SOURCE_RESEARCH_V074.md) — recherche open source v0.7.4 (13 projets, aucune dépendance intégrée)
- [docs/PRODUCT_AUDIT_V07.md](docs/PRODUCT_AUDIT_V07.md) — audit produit complet v0.7.0 (écarts, corrections, tests, limites, validations restantes)
- [docs/PRODUCT_AUDIT_V06.md](docs/PRODUCT_AUDIT_V06.md) — audit produit complet v0.6.0
- [docs/TEST_REPORT_V0731.md](docs/TEST_REPORT_V0731.md) — audit produit et rapport de version v0.7.3.1-alpha01
- [docs/ARCHITECTURE_V072.md](docs/ARCHITECTURE_V072.md) — architecture v0.7.2 (loudness, volume, navigation, visualisations)
- [docs/LOUDNESS_NORMALIZATION_V072.md](docs/LOUDNESS_NORMALIZATION_V072.md) — normalisation EBU R128 / true peak / tags
- [docs/VOLUME_CONTROL_V072.md](docs/VOLUME_CONTROL_V072.md) — volume logiciel indépendant 0–150 %
- [docs/VISUALIZATIONS_V072.md](docs/VISUALIZATIONS_V072.md) — audit et réparation des 6 visualisations
- [docs/NAVIGATION_VALIDATION_V072.md](docs/NAVIGATION_VALIDATION_V072.md) — navigation et bouton Paramètres
- [docs/TEST_REPORT_V072.md](docs/TEST_REPORT_V072.md) — rapport de tests v0.7.2-alpha01 (historique)
- [docs/PIXEL6A_VALIDATION_CHECKLIST.md](docs/PIXEL6A_VALIDATION_CHECKLIST.md) — protocole de validation physique
- [docs/releases/v0.7.3.1-alpha01.md](docs/releases/v0.7.3.1-alpha01.md) — fiche de release v0.7.3.1-alpha01 (historique)
- [docs/releases/v0.7.3-alpha01.md](docs/releases/v0.7.3-alpha01.md) — fiche de release v0.7.3-alpha01 (historique)
- [docs/releases/v0.7.2-alpha01.md](docs/releases/v0.7.2-alpha01.md) — fiche de release v0.7.2-alpha01 (historique)
- [docs/PRODUCT_AUDIT_V071.md](docs/PRODUCT_AUDIT_V071.md) — audit produit et rapport de version v0.7.1-alpha01
- [docs/ARCHITECTURE_V071.md](docs/ARCHITECTURE_V071.md) — architecture v0.7.1 (séparation spatial/automation, persistance, DSP)
- [docs/DSP_VALIDATION_V071.md](docs/DSP_VALIDATION_V071.md) — validation DSP chiffrée (48 kHz)
- [docs/SPATIAL_VALIDATION_V071.md](docs/SPATIAL_VALIDATION_V071.md) — validation comparée des modes spatiaux et étude HRTF
- [docs/AUDIO_DEVICE_COMPATIBILITY_V071.md](docs/AUDIO_DEVICE_COMPATIBILITY_V071.md) — routage audio, Bluetooth, protocole Pixel 6a
- [docs/TEST_REPORT_V071.md](docs/TEST_REPORT_V071.md) — rapport de tests v0.7.1-alpha01
- [docs/releases/v0.7.1-alpha01.md](docs/releases/v0.7.1-alpha01.md) — notes de release v0.7.1-alpha01
- [docs/releases/v0.7.0-alpha01.md](docs/releases/v0.7.0-alpha01.md) — notes de release v0.7.0-alpha01
- [docs/releases/v0.6.0-alpha01.md](docs/releases/v0.6.0-alpha01.md) — notes de release v0.6.0-alpha01
- [docs/releases/v0.5.1.1-alpha01.md](docs/releases/v0.5.1.1-alpha01.md) — notes de release v0.5.1.1 (correction métadonnées, audit Media3 1.9.5, régressions)
- [docs/releases/v0.5.1-alpha01.md](docs/releases/v0.5.1-alpha01.md) — notes de release v0.5.1 (validation MP3, Media3 1.9.3, stabilisation ; historique)
- [docs/DSP_MUSIC_VALIDATION_V051.md](docs/DSP_MUSIC_VALIDATION_V051.md) — validation audio v0.5.1 (statuts, mesures, limites)
- [docs/MEDIA3_OSS_AUDIT_V051.md](docs/MEDIA3_OSS_AUDIT_V051.md) — audit Media3 1.5.1 → 1.9.5 et licences (corrigé en v0.5.1.1)
- [docs/releases/v0.5.0-alpha01.md](docs/releases/v0.5.0-alpha01.md) — notes de release v0.5 (lecteur, A/B, SMART, validation)
- [docs/MUSIC_PLAYER.md](docs/MUSIC_PLAYER.md) — architecture du lecteur, pipeline DSP, A/B, SMART, performances
- [docs/DSP_MUSIC_VALIDATION_V05.md](docs/DSP_MUSIC_VALIDATION_V05.md) — mesures sur 7 pistes réelles
- [docs/OPEN_SOURCE_RESEARCH_V05.md](docs/OPEN_SOURCE_RESEARCH_V05.md) — recherche open source v0.5 (Media3 intégré, lecteurs GPL étude seule)
- [docs/SESSION_HANDOFF.md](docs/SESSION_HANDOFF.md) — état du projet et passation
- [docs/FEATURE_AUDIT.md](docs/FEATURE_AUDIT.md) — audit des fonctionnalités
- [docs/BUILD_AND_INSTALL.md](docs/BUILD_AND_INSTALL.md) — compiler, signer, installer
- [docs/TESTING.md](docs/TESTING.md) — tests JVM, lint, CI
- [docs/DSP_ENGINE.md](docs/DSP_ENGINE.md), [docs/SPATIAL_AUDIO.md](docs/SPATIAL_AUDIO.md), [docs/OVERLAY_AND_WIDGET.md](docs/OVERLAY_AND_WIDGET.md)
- [docs/OPEN_SOURCE_RESEARCH.md](docs/OPEN_SOURCE_RESEARCH.md) — recherche open source v0.3 (aucun code tiers intégré)
- [docs/ROADMAP.md](docs/ROADMAP.md)

## Développement

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease
```

Sous Windows : `gradlew.bat testDebugUnitTest lintDebug assembleDebug assembleRelease`.  
JDK 17, Android SDK API 35. La signature de release utilise `keystore.properties` ou les variables `RELEASE_KEYSTORE_*` (voir [docs/BUILD_AND_INSTALL.md](docs/BUILD_AND_INSTALL.md)) ; aucun secret n'est stocké dans le dépôt.

### Règle permanente — README et téléchargement

À chaque version publiée (alpha, bêta ou stable), le README de `main` doit pointer vers l'APK de la dernière release réellement publiée (asset `SonicSphere.apk` vérifié), avec la date de publication, le `versionCode`, le SHA-256, les nouveautés et les liens vers les notes de version et la release. Règle complète, gestion des échecs et checklist : [docs/RELEASE_MAINTENANCE.md](docs/RELEASE_MAINTENANCE.md). Contrôle automatique : `python3 scripts/check_readme_release.py --repo fan2grandblue-sudo/SonicSphere --download-apk` et workflow `README Release Check` (`.github/workflows/readme-release-check.yml`).
