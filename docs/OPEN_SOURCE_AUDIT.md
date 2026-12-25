# Audit open source et licences

Recherche effectuée en décembre 2026 (agents de recherche web) sur GitHub, Maven et la documentation officielle. Les versions et dates sont celles trouvées au moment de l'audit ; les éléments non vérifiables sont marqués **UNVERIFIED**. Ce document n'est pas un avis juridique.

## 1. Décision de licence du projet

**Apache License 2.0** est retenue :

- toutes les dépendances réellement intégrées (AndroidX, Kotlin, kotlinx-coroutines) sont sous Apache-2.0, compatible avec une redistribution Apache-2.0 ;
- aucun composant GPL/LGPL/AGPL n'est intégré ;
- `org.json` (licence JSON, non OSI) n'est utilisé qu'en `testImplementation` (jamais packagé dans l'application) ; le runtime Android fournit `org.json` ;
- aucun code source tiers n'est copié : les algorithmes sont réécrits à partir de descriptions publiques (voir `NOTICE`).

## 2. Dépendances effectivement utilisées

| Composant | Version | Licence | Usage |
|---|---|---|---|
| Android Gradle Plugin | 8.6.1 | Apache-2.0 | build |
| Kotlin (plugin + stdlib) | 2.0.21 | Apache-2.0 | langage |
| Gradle | 8.7 | Apache-2.0 | build (wrapper) |
| Jetpack Compose BOM | 2024.10.01 | Apache-2.0 | UI (`ui`, `foundation`, `material3`, `material-icons-core`, `ui-tooling-preview`) |
| androidx.activity:activity-compose | 1.9.3 | Apache-2.0 | activité Compose |
| androidx.core:core-ktx | 1.15.0 | Apache-2.0 | Compat, notifications |
| androidx.lifecycle (runtime-compose, service) | 2.8.7 | Apache-2.0 | état, cycle de vie |
| kotlinx-coroutines-android | 1.9.0 | Apache-2.0 | asynchronisme, `StateFlow` |
| org.json:json | 20240303 | Licence JSON (test uniquement) | tests JVM de `ProfileCodec` |
| JUnit | 4.13.2 | EPL-1.0 (test uniquement) | tests JVM |

Choix des versions : `compileSdk`/`targetSdk` 35 avec AGP 8.6.1, Kotlin 2.0.21 et Compose BOM 2024.10.01 (versions stables vérifiées sur Google Maven / Maven Central le 25/12/2026). Des versions plus récentes existent (AGP 8.13.x, Kotlin 2.5.0, Compose BOM 2026.12.00, Glance 1.2.0, Media3 1.11.2) mais n'ont pas été adoptées pour cette alpha (compatibilité API 35 et reproductibilité du build).

## 3. Projets open source examinés (non intégrés)

| Projet (lien) | Propriétaire | Licence | Dernière version / activité | Langages, Android/NDK | Ce qu'il fait réellement | Décision et raison |
|---|---|---|---|---|---|---|
| [google/oboe](https://github.com/google/oboe) | Google | Apache-2.0 | 1.11.2, 23 nov. 2026 | C++, API 16+, AAudio (27+)/OpenSL ES | Couche d'E/S audio basse latence (pas de DSP spatial) | **Inspiration uniquement / intégration partielle future.** Non intégré : le DSP est en Kotlin et `AudioTrack` suffit pour l'alpha ; Oboe est le candidat n°1 si un portage NDK est décidé. |
| [Spatial_Audio_Framework (SAF)](https://github.com/leomccormack/Spatial_Audio_Framework) | Leo McCormack | ISC pour le cœur ; modules optionnels à licences diverses (GPL-2.0 pour tracker/HADES) | tag v1.3.4 (date UNVERIFIED) | C, CMake ; cible Android/NDK non vérifiée | HOA, décodage binaural/haut-parleurs, HRTF, VBAP, simulation de salle | **Inspiration uniquement.** Non intégré : aucune chaîne NDK validée ici, licences par modules à vérifier, taille importante. |
| [SPARTA](https://github.com/leomccormack/SPARTA) | Leo McCormack | GPL-3.0-only | v1.8.2, 25 janv. 2026 | C++/JUCE, greffons desktop | Suite de production spatiale (Ambisonics, SOFA) | **Exclu** : GPL-3.0 incompatible avec une redistribution Apache-2.0, orientation desktop. |
| [videolan/libspatialaudio](https://github.com/videolan/libspatialaudio) | VideoLAN / VideoLabs | LGPL-2.1-or-later (ou commercial) | tag 0.4.1 (date UNVERIFIED) | C++, CMake/Meson ; Android non vérifié | Encodeur/décodeur HOA jusqu'à l'ordre 3, rendu binaural SOFA | **Non intégré.** Licence LGPL (obligations de liaison/redistribution) et build Android non vérifié ; a inspiré le choix FOA. |
| [PyrApple/ambisonicDecoder](https://github.com/PyrApple/ambisonicDecoder) | David Poirier-Quinot | MIT | 2 commits (date UNVERIFIED) | C++, Eigen/Boost, projet Xcode | Décodeur Ambisonics ACN/N3D | **Non pertinent** : petit projet ancien, dépendances lourdes, pas de support Android. |
| [iem-projects/ambix (libambix)](https://github.com/iem-projects/ambix) | IEM | LGPL-2.1 (variante SPDX UNVERIFIED) | README 0.0.1 / Debian 0.1.2 | C | Lecture/écriture de fichiers AmbiX (pas un décodeur) | **Exclu / non pertinent** : I/O de fichiers uniquement, LGPL, pas de besoin. |
| [IEM Plugin Suite](https://git.iem.at/audioplugins/IEMPluginSuite) | IEM | GPL-3.0-only | v1.15.0, 10 avr. 2025 | C++/JUCE desktop | Suite Ambisonics complète | **Exclu** : GPL-3.0, desktop. |
| [hoene/libmysofa](https://github.com/hoene/libmysofa) | Christian Hoene / Symonics | BSD-3-Clause | v1.3.5 (commit oct. 2026) | C, CMake ; Android non vérifié | Chargement/interpolation de fichiers SOFA (HRTF) | **Non intégré** : chargeur seul (pas de rendu), nécessite un jeu SOFA et une chaîne NDK ; candidat pour une future HRTF mesurée. |
| Jeux SOFA (MIT KEMAR, CIPIC, IRCAM LISTEN) | MIT Media Lab, UC Davis, IRCAM | Termes propres à chaque jeu (attribution/copyright) — pas de SPDX | — | données | Mesures HRIR | **Non embarqués.** À vérifier jeu par jeu et à créditer avant tout ajout. |
| [ValveSoftware/steam-audio](https://github.com/ValveSoftware/steam-audio) | Valve | Apache-2.0 (SDK C++ ; accord de licence/trademarks à vérifier) | 4.8.1, 11 févr. 2026 | C++, Android 5.0+ (ARM/x86) | Rendu binaural HRTF, Ambisonics, occlusion, réverbération | **Non intégré** : SDK lourd (JNI, NDK, taille), surdimensionné pour l'alpha ; option future. |
| [resonance-audio](https://github.com/resonance-audio/resonance-audio) | Resonance Audio (origine Google) | Apache-2.0 | archivé le 11 nov. 2023 | C++ | Spatialisation, Ambisonics, HRTF, salle | **Exclu** : non maintenu. |
| Freeverb (miroir [sinshu/freeverb](https://github.com/sinshu/freeverb)) | Jezar (public domain) | Domaine public (pas de SPDX) | — | C++ | Réverbération Schroeder/Moorer | **Inspiration uniquement** : structure et réglages réimplémentés en Kotlin, aucun fichier copié. |
| [Freeverb3](https://www.nongnu.org/freeverb3/) | Teru Kamogashira | GPL-2.0-or-later | 3.2.1, 19 mai 2018 | C++ | Réverbérations, convolution, dynamique | **Exclu** : GPL. |
| [zita-rev1](https://kokkinizita.linuxaudio.org/linuxaudio/downloads/) | Fons Adriaensen | GPL-3.0 | 0.2.2 | C++, Linux/JACK | Réverbération stéréo | **Exclu** : GPL, non Android. |
| [jpcima/fverb](https://github.com/jpcima/fverb) | JP Cimalando | BSD-2-Clause | 23 commits (date UNVERIFIED) | C++ | Réverbération Dattorro | **Non intégré** ; inspiration possible plus tard. |
| [bs2b / libbs2b](https://bs2b.sourceforge.net/) | Boris Mikhaylov | MIT (bibliothèque), autres composants GPL-2.0 | 3.1.0 (2009) | C | Crossfeed casque Bauer | **Inspiration uniquement** : crossfeed réimplémenté en Kotlin (retard + passe-bas). |
| [Superpowered SDK](https://github.com/superpoweredSDK/Low-Latency-Android-iOS-Linux-Windows-tvOS-macOS-Interactive-Audio-Platform) | Superpowered Inc. | Licence commerciale (pas open source) | arrêt annoncé, fin prévue 31 juil. 2027 | C++, NDK | E/S basse latence, effets | **Exclu** : non open source, disparition annoncée. |
| [androidx/media (Media3)](https://github.com/androidx/media) | AndroidX | Apache-2.0 | 1.11.2, 21 déc. 2026 | Kotlin/Java Android | Lecture, effets sur le média Media3 | **Non intégré** : ne capture pas le son des autres applications ; nos besoins d'E/S sont couverts par `AudioTrack`. |
| [MTG/essentia](https://github.com/MTG/essentia) | MTG-UPF | AGPL-3.0-or-later (ou commercial) | v2.1-beta5 (2019) | C++, bindings Python | Analyse musicale (MIR) | **Exclu** : AGPL. |
| [aubio](https://github.com/aubio/aubio) | aubio | GPL-3.0-or-later | 0.4.9, 27 févr. 2019 | C, Android NDK documenté | Onsets, tempo, pitch | **Exclu** : GPL ; tempo réimplémenté (flux + médiane des intervalles). |
| [librosa](https://github.com/librosa/librosa) | librosa | ISC | 1.1.0, 14 déc. 2026 | Python ≥ 3.13 | Analyse audio | **Non pertinent** pour Android temps réel. |
| [JorenSix/TarsosDSP](https://github.com/JorenSix/TarsosDSP) | Joren Six | GPL-3.0-only | v2.6.0, 20 déc. 2026 | Java 11+ | Pitch, onsets, FFT, filtres | **Exclu** : GPL-3.0. |
| [igorski/MWEngine](https://github.com/igorski/MWEngine) | igorski | MIT | date UNVERIFIED | C++ noyau, API Java/Kotlin, OpenSL/AAudio | Moteur musical (séquenceur, effets) | **Non intégré** : moteur complet surdimensionné, maintenance non vérifiée. |
| [vectencia/Klarinet](https://github.com/vectencia/Klarinet) | Vectencia | Apache-2.0 | v0.3.0 (année UNVERIFIED) | Kotlin Multiplatform + noyau Rust + Oboe | Lecture, effets, analyse | **À surveiller** : jeune, noyau Rust/Oboe non évalué ici. |
| [AndroidX Glance](https://developer.android.com/jetpack/androidx/releases/glance) | AndroidX | Apache-2.0 | 1.2.0, 26 août 2026 | Kotlin/Android | Widgets en API Compose (au-dessus de `RemoteViews`) | **Non utilisé** : `RemoteViews` retenu (moins de dépendances, rendu direct). |
| [Android Visualizer](https://developer.android.com/reference/android/media/audiofx/Visualizer) | API Android | — | — | Kotlin/Java | Spectre limité d'une session audio | **Non utilisé** : FFT interne sur le flux de sortie du moteur (aucune dépendance, pas de permission supplémentaire). |

## 4. Synthèse des décisions

- **Intégration directe** : aucune bibliothèque DSP tierce. Seules les dépendances AndroidX/Kotlin standard (Apache-2.0) sont utilisées.
- **Intégration partielle / inspiration** : Oboe (concepts d'E/S basse latence), SAF et libspatialaudio (idées de rendu), Freeverb (topologie et réglages de réverbération), bs2b (principe du crossfeed Bauer), RBJ (formules de biquads).
- **Exclus** : tous les projets GPL/AGPL (SPARTA, IEM, Freeverb3, zita-rev1, aubio, TarsosDSP, Essentia), Superpowered (commercial), Resonance Audio (archivé), librosa (Python), libambix (format de fichier), ambisonicDecoder (obsolète).
- **Non intégrés mais candidats futurs** : Oboe + NDK, libmysofa + jeu SOFA, Steam Audio, fverb, Klarinet.

## 5. Obligations respectées

- Apache-2.0 : conservation de `LICENSE` et `NOTICE` lors de la redistribution.
- Aucun code GPL/LGPL/AGPL dans le binaire.
- Attribution des algorithmes publics dans `NOTICE`.
- Marques : aucune utilisation de marque tierce dans le nom ou l'icône ; « Dolby Atmos » n'est cité que dans un avertissement de non-affiliation et dans le nom descriptif « Immersive 360 (Atmos-inspired) ».
