# Open source, dépendances et licences — Sonic Sphere v0.23.0-alpha01

**Version :** `v0.23.0-alpha01` · **Date :** 28 décembre 2026 (UTC) · **Revue :** périmètre de la v0.23 « SMART Cinematic Director ». **Aucune nouvelle dépendance** n'est ajoutée (ni Gradle, ni native, ni modèle, ni bibliothèque audio) ; **aucun échantillon audio** n'entre dans l'application ; la licence du projet reste **Apache-2.0** (`LICENSE` à la racine, inchangé). Cette revue complète [OPEN_SOURCE_V021.md](OPEN_SOURCE_V021.md) (recherche et audit des bibliothèques tierces) sans la modifier.

## 1. Ce qui est original dans la v0.23

Tout le code de la v0.23 a été écrit pour ce dépôt, en Kotlin, sous Apache-2.0 :

| Fichier (nouveau) | Rôle | Lignes |
|---|---|---|
| `app/src/main/java/com/sonicsphere/core/stage/StageModels.kt` | catalogue des 39 `StageSound`, 41 `StageMovement`, 13 `SoundEngine`, 7 `SoundFamily`, `StageEvent`, `StageCueSpec`, `StagePlan` | 287 |
| `app/src/main/java/com/sonicsphere/core/stage/MovementLibrary.kt` | trajectoires DSP des 41 mouvements (`MovementTrajectories.pose`) | 152 |
| `app/src/main/java/com/sonicsphere/core/stage/VoiceSynth.kt` | synthèse procédurale des 39 sons (13 moteurs) | 365 |
| `app/src/main/java/com/sonicsphere/core/stage/SpatialStageV023.kt` | bus de scène 8 voix, `SpatialUnit` par voix, `ReverbUnit` partagée, plafond, drain gate | 298 |
| `app/src/main/java/com/sonicsphere/core/stage/MusicEventDetectorV023.kt` | détecteur d'événements musicaux (seuils adaptatifs, hystérésis, confiance, latence) | 418 |
| `app/src/main/java/com/sonicsphere/core/stage/CinematicDirectorV023.kt` | directeur de scènes (CINEMATIC / DREAMSCAPE), budgets, repos, `CinematicStageSystem` | 565 |
| `app/src/test/java/com/sonicsphere/core/stage/V023StageTest.kt` | 10 tests unitaires (bibliothèque, mouvements, détecteur, directeur, bus) | 602 |
| `app/src/test/java/com/sonicsphere/core/stage/V023AbComparisonTest.kt` | banc A/B reproductible (scénarios, 8 extraits, WAV + CSV, assertions) | 1008 |

Fichiers existants modifiés pour brancher le bus (tous maison, Apache-2.0) : `core/engine/EngineCore.kt` (mixage avant limiteur, AGC, duck, solo, anneau de cues), `core/smart/SmartEngine.kt` (`stageSystem`, `stagePlan`, `lastStageSnapshot`), `service/EngineHub.kt` (file de cues, tick 50 ms, coupure de l'ancien mixer en CINEMATIC/DREAMSCAPE), `core/atmosphere/AtmosphereDiagnostics.kt`, `ui/SmartImmersivePanel.kt`, `ui/PlasmaScreen.kt`, `assets/plasma/bridge.js` (diagnostic UI), `app/build.gradle.kts` (uniquement `versionCode = 30` et `versionName = "0.23.0-alpha01"`), `test/.../ui/V021UiContractTest.kt` (contrat UI v0.23).

## 2. Primitives réutilisées (pas de code tiers ajouté)

| Primitive existante | Origine | Usage v0.23 |
|---|---|---|
| `SpatialUnit` (`core/spatial/Spatial.kt`) | maison, versions précédentes | panner « HRTF-lite » par voix : pan equal-power, ITD ≤ 0,45 ms, ombre de tête, distance + absorption de l'air, élévation (inclinaison HF) ; `stereoKeep = 0`, `hrtf = 0,85` |
| `ReverbUnit` (`core/dsp/Space.kt`) | maison (famille Freeverb : 8 combs + 4 allpass par canal, ré-écrite en Kotlin, aucun code copié) | **une** réverbe partagée par le bus, alimentée par les sends du bus uniquement |
| `DspMath` (`core/dsp/`) | maison | bornes et conversions |
| `EngineCore` (limiteur, télémétrie, A/B) | maison | mixage avant limiteur, solo bus, garde de crête |
| `CinematicStageSystem` / `StagePlan` | maison (v0.23) | sortie du directeur consommée par `EngineHub` et par le banc |

Aucun code n'est copié d'une bibliothèque tierce : Karplus-Strong, résonateurs modaux, additif, bruit filtré, Freeverb et HRTF-lite sont des techniques DSP classiques réimplémentées à la main dans le style du projet. `AtmosphereMixer` (v0.22) n'est pas modifié et reste le chemin du style DIRECTOR.

## 3. Vérification « aucune nouvelle dépendance »

- `git diff app/build.gradle.kts` : seules les lignes `versionCode` (29 → 30) et `versionName` (`0.22.0-alpha01` → `0.23.0-alpha01`) changent ; aucun bloc `dependencies` ni plugin ajouté.
- Aucun fichier audio, aucun modèle, aucun jeu de données n'est ajouté sous `app/src/main/` : la bibliothèque de sons est 100 % procédurale (`VoiceSynth`), les WAV du banc sont sous `docs/measurements/` et `app/src/test/resources/v021/audio/` uniquement.
- Aucun service, SDK, moteur d'inférence ou runtime tiers n'est appelé.

## 4. Extraits réels du banc A/B (tests JVM uniquement)

Le banc v0.23 réutilise **les 8 extraits réels** déjà présents depuis la v0.21 dans `app/src/test/resources/v021/audio/` (manifeste `app/src/test/resources/v021/manifest.json`, décrits dans [OPEN_SOURCE_V021.md](OPEN_SOURCE_V021.md) §4) :

| Extrait | Œuvre | Auteur | Licence |
|---|---|---|---|
| `calm_piano` | Chopin — Nocturne No. 19 in E minor, Op. 72 No. 1 | Luke Faulkner | Domaine public |
| `melancholic_nocturne` | Chopin — Nocturne op. 32 no. 1 | Constantin Stephan (piano) | CC BY-SA 4.0 |
| `epic_orchestra` | Beethoven — Symphonie n° 5, I. Allegro con brio | OldakQuill (téléversement) | Domaine public |
| `dynamic_orchestra` | Beethoven — Symphonie n° 5, I. Allegro con brio (14–26 s) | OldakQuill (téléversement) | Domaine public |
| `voice_choir` | Choral Compline (29 mai 2016) | Trinity Church Boston | CC BY 3.0 |
| `electronic_dense` | Monroeville Music Center — 01 — A001 | Monroeville Music Center | CC BY 3.0 |
| `wide_stereo_electronic` | Under The Spell (4–16 s) | Peter Ironlock | CC BY 4.0 |
| `wide_decay_stereo` | Under The Spell (42–54 s) | Peter Ironlock | CC BY 4.0 |

- **Origine :** Wikimedia Commons (URL des pages de fichiers dans [OPEN_SOURCE_V021.md](OPEN_SOURCE_V021.md) §4), conversions WAV 24 kHz stéréo PCM 16 bits et découpes faites localement ; licences relues via l'API `extmetadata` le 28 décembre 2026.
- **Attribution :** requise pour les CC BY / CC BY-SA (Constantin Stephan, Trinity Church Boston, Monroeville Music Center, Peter Ironlock) ; les conversions et découpes sont des œuvres dérivées techniques à but de test.
- **Usage :** tests JVM seulement (banc `V023AbComparisonTest`, chargement via le manifeste v021) ; jamais dans l'APK, jamais dans les assets de l'application.

## 5. Nouveaux fichiers de mesures versionnés (`docs/measurements/v023/`)

| Élément | Contenu | Taille |
|---|---|---|
| `ab_summary.csv` | 72 lignes : 4 scénarios × 6 configurations + 8 extraits × 6 configurations (mesures PCM, bus, limiteur, cues, latences) | 34 975 octets |
| `ab_events.csv` | 198 lignes : chaque cue émis (scénario, config, horodatage, événement, scène, son, mouvement, gain, graine, début/fin, RMS/crête mesurés, balayage L/R) | 39 448 octets |
| `wav/` | **38 extraits de 4 s** (24 kHz, stéréo, PCM 16 bits, 384 044 octets chacun) : 4 scénarios × 8 fichiers (`source`, `director`, `cinematic`, `dreamscape`, `preset_spatial`, `combined`, `bus_cinematic`, `bus_dreamscape`) + 6 configurations de l'extrait `calm_piano` | ≈ 14 Mo au total |

- **Pas de WAV de morceaux complets versionnés** : les rendus complets (16–20 s) sont régénérés par le banc dans `app/build/reports/v023_ab/wav/` (84 fichiers, ≈ 105 Mo, hors dépôt, non versionnés).
- Les WAV versionnés sont des extraits de 4 s : pour chaque scénario, la fenêtre est centrée sur l'événement clé (départ 8,6 s pour `build_drop`, 12,8 s pour `break_resume`, 2,4 s pour `cuts`, 5,0 s pour `calm`) ; pour l'extrait réel `calm_piano`, de 4,0 à 8,0 s.
- Aucun nouvel extrait réel n'est ajouté : les 8 sources v0.21 suffisent au banc.

## 6. Licence du projet et rappel des audits précédents

- **Sonic Sphere : Apache-2.0** — aucun changement de licence, aucun fichier `NOTICE` ou de licence tierce ajouté.
- Les bibliothèques tierces évaluées en v0.21 (JUCE, DSPFilters, oboe, Essentia, openSMILE, Sonic Pi, webaudio-tinysynth, SoundSafari, etc.) restent **non intégrées** : voir [OPEN_SOURCE_V021.md](OPEN_SOURCE_V021.md), [OPEN_SOURCE_AUDIT.md](OPEN_SOURCE_AUDIT.md), [OPEN_SOURCE_AI_AUDIO_AUDIT.md](OPEN_SOURCE_AI_AUDIO_AUDIT.md). La v0.23 ne rouvre aucun de ces dossiers : elle n'ajoute ni ML, ni échantillon, ni dépendance.
- Aucun modèle d'IA, aucun poids, aucun jeu de données n'est embarqué ou téléchargé ; la v0.23 reste 100 % locale (aucune permission `INTERNET` dans l'application).

## 7. Vérifications effectuées et limites

- Vérifié : `git diff app/build.gradle.kts` (version seulement), absence de fichier audio sous `app/src/main/`, présence des 8 extraits v0.21 avec manifeste, décompte des 38 WAV de 4 s sous `docs/measurements/v023/wav/` (384 044 octets chacun, format WAV PCM 16 bits 2 canaux 24 000 Hz), présence des CSV `ab_summary.csv` (72 lignes) et `ab_events.csv` (198 lignes).
- **Non vérifié dans ce dépôt :** les poids « CPU / mémoire » et la charge réelle sur appareil (aucun test Pixel 6a / Android 16, aucun test instrumenté, aucun émulateur) ; les licences Commons sont celles relues le 28 décembre 2026 lors de la v0.21, non relues à nouveau ici ; toute redistribution publique des extraits hors du dépôt de test exigerait de re-vérifier les pages Commons.
- Les SHA-256 des 8 extraits v0.21 sont contrôlés par le manifeste ; les WAV de `docs/measurements/v023/wav/` sont reproductibles par le banc (`V023AbComparisonTest`), voir [mesures v023](measurements/v023/README.md).

Docs liées : [SOUND_LIBRARY_V023.md](SOUND_LIBRARY_V023.md) · [AUDIO_PIPELINE_V023.md](AUDIO_PIPELINE_V023.md) · [AB_COMPARISONS_V023.md](AB_COMPARISONS_V023.md) · [TEST_REPORT_V023.md](TEST_REPORT_V023.md) · [OPEN_SOURCE_V021.md](OPEN_SOURCE_V021.md)
