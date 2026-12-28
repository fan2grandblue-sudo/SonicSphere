# Recherche open source, dépendances et licences — Sonic Sphere v0.21.0-alpha01

**Date de la revue :** 28 décembre 2026 (UTC). **Aucune nouvelle dépendance** n'est ajoutée par la v0.21 (ni Gradle, ni native, ni modèle). Toutes les données ci-dessous proviennent de l'API GitHub (`GET /search/repositories`, `GET /repos/{owner}/{repo}`, `GET /repos/{owner}/{repo}/commits?per_page=1`) interrogée à cette date, et du manifeste `app/src/test/resources/v021/manifest.json` pour les extraits audio. Les tailles sont celles du champ GitHub `size` (Ko, dépôt compressé), pas une mesure mémoire ou CPU.

## 1. Méthode

1. Requêtes GitHub par domaine (analyse musicale locale, détection de transitions/énergie, émotion/ambiance, DSP Android, spatialisation stéréo/psychoacoustique, réverbération/propagation, textures procédurales, bibliothèques d'échantillons libres), tri par étoiles, puis vérification directe des dépôts cités (URL, dernier commit, licence SPDX, langage, taille, archivage).
2. Pour chaque candidat : compatibilité Android (langage/NDK/dépendances), poids, coût CPU/mémoire (qualitatif ou « non mesuré » quand aucune mesure n'existe), conditions de redistribution, et comparaison avec le moteur Kotlin existant.
3. Décision : **intégré**, **étudié non intégré**, ou **écarté (licence / hors périmètre)**. Une bibliothèque n'est intégrée que si elle remplace le moteur maison par un gain net ; aucune ne l'a emporté cette version (voir §3).

## 2. Candidats évalués

### 2.1 Analyse musicale locale

| Projet | URL | Activité (dernier commit, API) | Licence | Langage / taille | Android | Dépendances | Décision |
|---|---|---|---|---|---|---|---|
| `librosa/librosa` ★10 565 | https://github.com/librosa/librosa | 2026-12-14 | ISC | Python / 46 146 Ko | Non (Python/NumPy) | NumPy, SciPy, numba… | Étudié, non intégré : référence algorithmique précieuse (spectral flux, centroïde) mais inutilisable sur l'appareil sans Python embarqué. Nos heuristiques Kotlin (FFT maison, ratios de bandes, flux) couvrent le besoin sans dépendance. |
| `MTG/essentia` ★3 871 | https://github.com/MTG/essentia | 2026-11-18 | **AGPL-3.0** | C++ / 314 153 Ko | NDK possible | Eigen, FFmpeg, TagLib… | Écarté : AGPL-3.0 incompatible avec la redistribution de l'APK propriétaire ; binaire lourd. |
| `aubio/aubio` ★3 836 | https://github.com/aubio/aubio | 2026-04-10 | **GPL-3.0** | C / 11 871 Ko | NDK possible | aucune (C) | Écarté : GPL-3.0 contagieuse pour un APK propriétaire ; l'onset/beat maison suffit. |
| `vmkononenko/music-dsp` ★16 | https://github.com/vmkononenko/music-dsp | 2022-04-21 | LGPL-3.0 | C++ / 2 989 Ko | NDK possible | — | Étudié, non intégré : inactif depuis 2022, LGPL (obligations de reliaison), apport inférieur au code Kotlin existant. |

### 2.2 Transitions et changements d'énergie

| Projet | URL | Activité | Licence | Langage / taille | Décision |
|---|---|---|---|---|---|
| `aubio/aubio` (onset) | https://github.com/aubio/aubio | 2026-04-10 | GPL-3.0 | C / 11 871 Ko | Écarté (licence). |
| `efishocean/BeatTracker` ★3 | https://github.com/efishocean/BeatTracker | 2025-12-21 | MIT | JavaScript / 19 Ko | Étudié, non intégré : navigateur uniquement, pas d'usage Android. |
| Maison : `LocalMusicAnalyzer` / `TemporalMemory` | `app/src/main/java/com/sonicsphere/core/smart/` | v0.21 | Apache-2.0 (projet) | Kotlin, 0 Ko ajouté | **Retenu** : flux spectral, tendance d'énergie (1 s / 8 s / 30 s), nouveauté, détection DROP/BUILD/phrase, hystérésis et incertitude → NO_OP. |

### 2.3 Émotion / classification d'ambiance musicale

| Projet | URL | Activité | Licence | Langage / taille | Décision |
|---|---|---|---|---|---|
| `Jungjee/DcaseNet` ★45 | https://github.com/Jungjee/DcaseNet | 2021-11-10 | MIT | Python / 238 384 Ko | Étudié, non intégré : réseau lourd (TensorFlow), classes « scènes acoustiques » générales, pas de classes musicales utiles ; inactif. |
| `seungheondoh/audio-lyrics-emotion-recognition` ★113 | https://github.com/seungheondoh/audio-lyrics-emotion-recognition | 2019-11-10 | aucune licence | Python / 18 509 Ko | Écarté : sans licence, inactif ; reconnaissance d'émotion non fiable revendiquée. |
| `Sayak…/Music-Emotion-Recognition-using-Python` ★12 | https://github.com/sayakbanerjee1999/Music-Emotion-Recognition-using-Python | 2020-06-07 | aucune licence | Python / 460 Ko | Écarté : prototype k-NN, sans licence. |
| `AMAAI-Lab/JamendoMaxCaps` ★54 | https://github.com/AMAAI-Lab/JamendoMaxCaps | 2025-05-24 | MIT (code) | Python / 178 Ko | Étudié, non intégré : jeu de données de recherche (362 000 instrumentaux CC) pour l'entraînement de légendes, pas un classifieur embarqué ; l'APK garde ses heuristiques explicites et les modèles déjà embarqués. |

**Décision de principe v0.21 :** pas de nouveau classifieur d'émotion. Les contextes (`CALM`, `MELANCHOLIC`, `EPIC`, `INTENSE`, `BUILD`, `BREAK`, `TRANSITION`, `NEUTRAL`) sont des **heuristiques explicites** (énergie, brillance, dynamique, percussivité, tendance, nouveauté, mémoire) ; l'incertitude donne une observation silencieuse ou un NO_OP, jamais une émotion affirmée.

### 2.4 DSP audio Android

| Projet | URL | Activité | Licence | Langage / taille | Android | Décision |
|---|---|---|---|---|---|---|
| `google/oboe` ★4 154 | https://github.com/google/oboe | 2026-12-11 | Apache-2.0 | C++ / 137 620 Ko | Oui (NDK) | Étudié, non intégré : l'application utilise déjà `AudioTrack`/Media3/`EngineCore` Kotlin ; Oboe améliorerait la latence de sortie mais imposerait un NDK, un binaire natif de plus et une refonte du chemin audio, hors périmètre v0.21. |
| `igorski/MWEngine` ★283 | https://github.com/igorski/MWEngine | 2026-03-14 | MIT | C++ / 2 176 Ko | Oui (NDK) | Étudié, non intégré : moteur DSP complet alternatif (remplacerait `EngineCore`), coût de migration et de non-régression trop élevé pour cette version. |
| `coreline-ai/kotlin_smart_adaptive_sound` ★1 | https://github.com/coreline-ai/kotlin_smart_adaptive_sound | 2026-05-03 | **AGPL-3.0** | 68 Ko | Kotlin | Écarté : AGPL-3.0, projet isolé (1 étoile), simple EQ adaptatif. |
| Maison : `EngineCore`, `AtmosphereMixer`, `Biquad` | `app/src/main/java/com/sonicsphere/core/` | v0.21 | Apache-2.0 | Kotlin, aucune dépendance audio | — | **Retenu** : zéro allocation dans la boucle audio, aucun modèle, aucun NDK supplémentaire. |

### 2.5 Spatialisation stéréo et psychoacoustique

| Projet | URL | Activité | Licence | Langage / taille | Décision |
|---|---|---|---|---|---|
| `resonance-audio/resonance-audio` ★543 | https://github.com/resonance-audio/resonance-audio | 2022-09-08 (archivé) | Apache-2.0 | C++ / 30 874 Ko | Étudié, non intégré : moteur 3D avec HRTF binaural, archivé, gros ; la mission v0.21 demande une **illusion stéréo honnête** (pas de prétention binaurale) et un centrage strict. |
| `google/oboe` | voir 2.4 | 2026-12-11 | Apache-2.0 | C++ | Non intégré (voir 2.4). |

**Maison (v0.21) :** propagation sphérique par bloom non tonal (bruit filtré passe-bas progressif, enveloppe naissance → déploiement → éloignement → diffusion → disparition, délais croisés symétriques 9,3/17,1 ms) ; textures strictement centrées ; mouvement DREAMSCAPE sans biais (voir `AUDIO_PIPELINE_V021.md` §5). Aucune bibliothèque n'offre ce contrat de centrage vérifié par mesures.

### 2.6 Réverbération et propagation sonore

| Projet | URL | Activité | Licence | Langage / taille | Décision |
|---|---|---|---|---|---|
| `juce-framework/JUCE` ★9 282 | https://github.com/juce-framework/JUCE | 2026-12-19 | double GPL/commercial (SPDX « NOASSERTION ») | C++ / 293 841 Ko | Écarté : licences complexes, framework complet, poids majeur. |
| `vinniefalco/DSPFilters` ★2 085 | https://github.com/vinniefalco/DSPFilters | 2017-03-09 | aucune licence au dépôt | C++ / 22 006 Ko | Écarté : sans licence explicite, inactif. |
| Maison : réseau FDN 4 lignes × 2 banques symétriques | `AtmosphereMixer.kt` | v0.21 | Apache-2.0 | Kotlin, tampons préalloués | **Retenu** : wet dérivé du morceau (0,16 CINEMATIC / 0,26 DREAMSCAPE), topologie identique gauche/droite. |

### 2.7 Génération procédurale de textures

| Projet | URL | Activité | Licence | Langage / taille | Décision |
|---|---|---|---|---|---|
| `sonic-pi-net/sonic-pi` ★12 360 | https://github.com/sonic-pi-net/sonic-pi | 2026-12-28 | double (SPDX « NOASSERTION ») | C++ / 486 530 Ko | Écarté : environnement de live coding, pas une bibliothèque embarquable. |
| `g200kg/webaudio-tinysynth` ★274 | https://github.com/g200kg/webaudio-tinysynth | 2022-12-20 | Apache-2.0 | JavaScript / 2 058 Ko | Étudié, non intégré : synthèse tonale MIDI (oscillateurs), contraire au choix v0.20/v0.21 de textures **non tonales**. |
| Maison : 12 textures procédurales non tonales (bruit filtré, formants, marche aléatoire lente) | `AtmosphereMixer.kt`, `AtmosphereModels.kt` | v0.21 | Apache-2.0 | Kotlin, 0 échantillon | **Retenu** : aucune harmonie inventée, aucun échantillon à licencier, empreinte nulle. |

### 2.8 Bibliothèques d'échantillons / extraits libres

| Source | URL | Licence | Taille | Décision |
|---|---|---|---|---|
| Wikimedia Commons (fichiers audio) | https://commons.wikimedia.org/ | Variable par fichier (domaine public, CC BY, CC BY-SA, CC0), vérifiée via l'API `extmetadata` | Extraits seuls : 8 × 1,15 Mo = 8,9 Mo dans `app/src/test/resources/v021/` (jamais dans l'APK) | **Retenu pour le banc A/B de test uniquement** : 6 enregistrements sources → 8 extraits WAV 24 kHz stéréo 12 s (voir §4). |
| `SoundSafari/CC0-1.0-Music` ★90 | https://github.com/SoundSafari/CC0-1.0-Music | CC0-1.0 | dépôt 72 669 779 Ko | Étudié, non intégré : corpus CC0 intéressant pour de futurs tests, mais 72 Go et aucun extrait vérifié individuellement ici. |
| `mdeff/fma` ★2 709 | https://github.com/mdeff/fma | MIT (code) ; audio sous licences variées dont CC NC | 4 182 Ko | Écarté : licences non commerciales incompatibles avec un usage ouvert. |
| `pnlong/PDMX` ★194 | https://github.com/pnlong/PDMX | MIT | 56 016 Ko | Étudié, non intégré : données symboliques MusicXML (pas d'audio). |

## 3. Décisions

- **Aucune nouvelle dépendance** (vérifiable : `app/build.gradle.kts` et `gradle/libs.versions.toml` inchangés côté dépendances ; `git diff` ne touche pas ces blocs).
- Moteur maison conservé pour les 8 domaines : il est plus léger, sans modèle supplémentaire, sans NDK, sans obligation de licence, et il permet les garanties de centrage et de priorité musique mesurées en v0.21.
- Les dépôts AGPL/GPL (Essentia, aubio, pedalboard, kotlin_smart_adaptive_sound) et les dépôts sans licence sont **écartés** pour la redistribution.
- Les extraits Wikimedia Commons sont **des ressources de test** (licences vérifiées, attribution dans le manifeste et ci-dessous) ; ils ne sont pas embarqués dans l'APK. Les trois morceaux commerciaux cités par l'utilisateur (voir `TEST_PROTOCOL_V021.md`) ne sont **pas** dans le dépôt.

## 4. Extraits réels du banc A/B (`app/src/test/resources/v021/manifest.json`)

Format : WAV PCM 16 bits, 24 kHz, stéréo, 12 s, fondus de 20 ms, 1 152 078 octets chacun. 6 enregistrements sources → 8 extraits.

| Extrait | Profil | Œuvre | Auteur / uploader | Licence | Fenêtre source | SHA-256 |
|---|---|---|---|---|---|---|
| `calm_piano.wav` | calme | Chopin — Nocturne n° 19 en mi mineur, op. 72 n° 1 | Luke Faulkner | Domaine public | 2–14 s | `26f89ec30064f6167a51181d8a15e89bdc634c0c36c08329c25f2b321862d555` |
| `melancholic_nocturne.wav` | mélancolique | Chopin — Nocturne op. 32 n° 1 | Constantin Stephan (piano) | CC BY-SA 4.0 | 10–22 s | `b3b51c845d5a80209522f86cf8bd61844565c129cd58a9edabb36f26e0acc39d` |
| `epic_orchestra.wav` | épique / orchestral | Beethoven — Symphonie n° 5, I. Allegro con brio | OldakQuill (upload) | Domaine public | 0–12 s | `283e16755ed620f7a8515bf25fab6ff0a382e477eef5823c10ca0765baa4af22` |
| `dynamic_orchestra.wav` | changements de dynamique / orchestral | Beethoven — Symphonie n° 5, I. Allegro con brio | OldakQuill (upload) | Domaine public | 14–26 s | `307b1685fb5c6b59a7d4374a052220b1b46f3d478780235dd4148c04f52ad81a` |
| `voice_choir.wav` | avec voix | Choral Compline (29 mai 2016) — chœur | Trinity Church Boston | CC BY 3.0 | 42–54 s | `fb9f5f16ecba59dbf3cd9b51713bf8491c4f874a48e09d4a0900efd68800c54d` |
| `electronic_dense.wav` | électronique | Monroeville Music Center — 01 — A001 | Monroeville Music Center | CC BY 3.0 | 0–12 s | `a313b8f6786a458b8e96367d04e870db9548875b8179767c55265e354abb2efb` |
| `wide_stereo_electronic.wav` | électronique / stéréo large | Under The Spell | Peter Ironlock | CC BY 4.0 | 4–16 s | `26724ff4081b5e55a86eb9a24fcfb98ac0236fc3184a5bb879cb5bc1bf84ea74` |
| `wide_decay_stereo.wav` | forte séparation stéréo / retrait dynamique | Under The Spell (fin et retrait) | Peter Ironlock | CC BY 4.0 | 42–54 s | `c9331bbe1499908f226b4782e1ed9e730ecfb9cb188293c0666017a7509b9b87` |

URL sources (Commons) :

- `calm_piano` : https://commons.wikimedia.org/wiki/File:Chopin_-_Nocturne_No._19_in_E_minor,_Op._72_No._1_(Luke_Faulkner).flac
- `melancholic_nocturne` : https://commons.wikimedia.org/wiki/File:Chopin,_Nocturne_op_32_no_1.ogg
- `epic_orchestra` et `dynamic_orchestra` : https://commons.wikimedia.org/wiki/File:Ludwig_van_Beethoven_-_Symphonie_5_c-moll_-_1._Allegro_con_brio.ogg
- `voice_choir` : https://commons.wikimedia.org/wiki/File:Choral_Compline_29_May_2016.ogg
- `electronic_dense` : https://commons.wikimedia.org/wiki/File:Monroeville_Music_Center_-_01_-_A001.ogg
- `wide_stereo_electronic` et `wide_decay_stereo` : https://commons.wikimedia.org/wiki/File:Under_The_Spell.wav

**Attribution requise (CC BY / CC BY-SA) :** Luke Faulkner (domaine public), Constantin Stephan (CC BY-SA 4.0), OldakQuill (domaine public), Trinity Church Boston (CC BY 3.0), Monroeville Music Center (CC BY 3.0), Peter Ironlock (CC BY 4.0). Les conversions WAV et découpes sont des œuvres dérivées techniques ; elles ne sont utilisées que par les tests JVM, jamais distribuées dans l'APK ni dans les assets de l'application.

**Limite de la recherche :** 2 téléchargements de secours (TheFatRat, Beethoven 9) ont été abandonnés (API Wikimedia en HTTP 429) ; les 6 sources retenues couvrent les 8 profils demandés. Les licences ont été relues dans `extmetadata` le 2026-12-28 ; toute redistribution publique des extraits hors dépôt de test exigerait de re-vérifier les pages Commons.

## 5. Vérifications effectuées

- `app/build.gradle.kts` : aucune dépendance ajoutée ; seules `versionCode` (28) et `versionName` (`0.21.0-alpha01`) changent.
- Aucun fichier audio dans `app/src/main/` (donc aucun extrait dans l'APK) ; les 8 WAV sont sous `app/src/test/resources/v021/audio/`.
- SHA-256 des 8 extraits conforme au manifeste ; format vérifié par le lecteur WAV du test (`PCM 16 bits, 2 canaux, 24 000 Hz`).
- Les poids « CPU / mémoire » des bibliothèques tierces ne sont pas mesurés ici : la décision de ne pas les intégrer les rend sans objet ; les seules mesures CPU sont celles du moteur maison en JVM (`docs/AB_COMPARISONS_V021.md`).
