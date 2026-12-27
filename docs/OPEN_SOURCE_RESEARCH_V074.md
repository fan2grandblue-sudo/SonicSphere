# Recherche open source V0.7.4

Étudiée le 27 décembre 2026 (sources GitHub / documentation officielle via recherche web).
Objectif : vérifier licence, activité, compatibilité Android et effort d'intégration avant de
remplacer ou compléter le DSP Kotlin maison. **Aucune nouvelle dépendance n'est intégrée dans
cette alpha** : le projet n'a pas de chaîne NDK/JNI configurée, aucun appareil n'est disponible
pour valider latence/CPU/écoute, et les défauts de la V0.7.3.1 ont été corrigés dans le moteur
existant (voir `docs/AUDIT_V074.md`).

## Bibliothèques évaluées

| Projet | Licence | Activité (fin 2026) | Android | Verdict V0.7.4 |
|---|---|---|---|---|
| **libmysofa** (lecture SOFA / HRTF mesurée) | BSD-3-Clause | Très actif (v1.3.5 juil. 2026, pré-release oct. 2026) | C/CMake, pas d'AAR ni de JNI fourni ; cross-compilation NDK à écrire | **Retenu pour étude future** (permissif, petite API). Apporterait de vraies HRTF ; nécessite NDK + JNI + jeux SOFA + tests d'écoute. Non intégré ici |
| **Steam Audio** (Valve) | Apache-2.0 (+ droits de marque) | Actif (v4.8.1 févr. 2026 ; correctif 16 Ko pages en 4.7.0) | C API Android 5.0+, toolchains NDK ; pas d'AAR/JNI ; intégrations officielles Unity/Unreal/FMOD/Wwise seulement | **Retenu pour étude future** (qualité de référence, permissif). Effort JNI important ; non intégré ici |
| **Resonance Audio** (Google) | Apache-2.0 | **Archivé** nov. 2023 ; dernier Android `gvr-android-sdk` archivé 2019, toolchain NDK ancienne, pas de pages 16 Ko | Obsolète | **Rejeté** (maintenance arrêtée, risque Play 16 Ko) |
| **OpenAL Soft** | LGPL-2.0-or-later (données HRTF Apache-2.0) | Très actif (1.25.2 mai 2026, pré-releases déc. 2026) | NDK, backends OpenSL/Oboe, pas d'AAR | **Risque** : LGPL impose liaison dynamique + licence + possibilité de reliage ; lourd pour une app mono-APK. Non retenu |
| **libspatialaudio** (Ambisonics HOA, AllRAD, binauraliseur) | LGPL-2.1-or-later (+ licence commerciale VideoLabs) | Actif (0.4.1 juil. 2026, PR fusionnées déc. 2026) | C++/CMake, pas d'AAR/JNI | **Risque LGPL** ; pertinent si HOA > ordre 1 requis. Le mode FOA actuel reste maison. Non retenu |
| **IEM Plug-in Suite** | GPL-3.0-or-later | Actif (v1.16.0 sept. 2026) | Plug-ins JUCE desktop uniquement, aucun Android | **Rejeté** (GPL, pas de cible Android ; utile comme référence mathématique AllRAD) |
| **Essentia** | AGPL-3.0 (+ licence commerciale payante) | Code actif mais pas de tag stable depuis 2019 (`2.1-beta6-dev`) | Cross-compilation Android « partielle », pas d'AAR | **Rejeté** (AGPL incompatible avec une distribution non AGPL, pas de release stable) |
| **aubio** | GPL-3.0-or-later | Dernière release 0.4.9 (févr. 2019) ; commits 2026 espacés | NDK script ancien, pas d'AAR | **Rejeté** (GPL) |
| **TarsosDSP** | GPL-3.0 | Actif (v2.6.0 déc. 2026) | Module Java `core` sur Maven ; module audio Android retiré depuis 2.5 | **Rejeté** (GPL, I/O Android à réécrire) |
| **Oboe** | Apache-2.0 | Très actif (1.11.x, fin 2026) | AAR/prefab Google Maven, API 16+, AAudio dès 27 | **Retenu pour étude future** (faible latence native). Sans objet tant que la sortie reste `AudioTrack` Kotlin ; nécessite NDK/CMake/prefab |
| **SoundTouch** | LGPL-2.1 (une licence commerciale existe) | Maintenu (2.4.1 mars 2026, dépôt Codeberg) | Exemple NDK/JNI ancien, pas d'AAR | **Risque LGPL** ; utile pour tempo/tonalité (hors périmètre V0.7.4) |
| **SpeexDSP** | BSD-3-Clause | Tag 1.2.1, commits 2026 | CMake/NDK communautaire, pas d'AAR | **Retenu pour étude future** (AEC/NS/resampler, permissif). Pas d'annulation d'écho actuellement dans la capture externe |
| **AndroidX Media3 (ExoPlayer)** | Apache-2.0 | Très actif (1.11.2 déc. 2026, 1.12 rc) | AAR officiel AndroidX, API 23+, routage `Spatializer` plateforme | **Recommandé** si le lecteur interne est refondu (le lecteur actuel est maison et couvert par les tests). Non intégré ici |

## Points Android vérifiés

- **Visualizer API** : exige `RECORD_AUDIO` même pour son propre `AudioTrack` ; il faut un
  `audioSessionId` non nul. Non documenté pour un `AudioRecord` de capture de lecture. Le projet
  calcule donc sa propre FFT sur le PCM réel (aucune dépendance, pas de permission micro pour les
  visualisations internes) — choix confirmé.
- **AudioPlaybackCapture** : la capture n'est possible que si l'application source autorise la
  capture (`allowAudioPlaybackCapture`, politique `ALLOW_CAPTURE_BY_ALL`, usage
  `USAGE_MEDIA`/`USAGE_GAME`/`USAGE_UNKNOWN`, même profil). Les apps qui se déclarent
  non capturables (banque, lecteurs protégés) produisent du silence : aucun contournement n'est
  tenté ni possible avec les API publiques. Le jeton `MediaProjection` peut être révoqué à tout
  moment.

## Sources principales

- https://github.com/hoene/libmysofa (LICENSE, releases)
- https://github.com/ValveSoftware/steam-audio (LICENSE.md, releases v4.8.1, doc C API)
- https://github.com/resonance-audio/resonance-audio et https://github.com/googlevr/gvr-android-sdk
- https://github.com/kcat/openal-soft (COPYING, releases, issue #187 licence)
- https://github.com/videolan/libspatialaudio (LICENSE, releases)
- https://plugins.iem.at/ (version 1.16.0 ; paquet Arch GPL-3.0-or-later)
- https://essentia.upf.edu/licensing_information.html et https://github.com/MTG/essentia
- https://aubio.org/manual/latest/about.html et https://github.com/aubio/aubio
- https://github.com/JorenSix/TarsosDSP (LICENSE, release v2.6.0, issue #213)
- https://github.com/google/oboe (LICENSE, releases, GettingStarted)
- https://soundtouch.surina.net/ et https://codeberg.org/soundtouch/soundtouch
- https://github.com/xiph/speexdsp (COPYING, releases)
- https://developer.android.com/jetpack/androidx/releases/media3
- https://developer.android.com/reference/android/media/audiofx/Visualizer
- https://developer.android.com/media/platform/av-capture et https://developer.android.com/reference/android/media/AudioPlaybackCaptureConfiguration

## Décision d'intégration

Le moteur DSP reste en Kotlin : les corrections V0.7.4 (pan borné, distance douce, side
préservé, réflexions découplées, SMART stabilisé) sont mesurables et testables sans NDK.
Les candidats permissifs à forte valeur (HRTF mesurée via **libmysofa** ou **Steam Audio**,
latence via **Oboe**, **Media3**, **SpeexDSP** pour l'AEC) sont documentés comme évolution
ultérieure ; ils exigent une chaîne native, des pages mémoire 16 Ko et une validation sur
appareil réel — non réalisable dans cet environnement.
