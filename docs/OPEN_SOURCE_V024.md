# Open source, dépendances et licences — Sonic Sphere v0.24.0-alpha01

**Version :** `0.24.0-alpha01` · **Date :** 28 décembre 2026 (UTC) · **Périmètre :** nouveautés de la v0.24.
**Résumé :** **aucune nouvelle dépendance** (ni Gradle, ni native, ni modèle, ni banque audio) ; **aucun échantillon externe** n'entre dans l'application ; la licence du projet reste **Apache-2.0** (`LICENSE`, inchangé). Cette revue complète [OPEN_SOURCE_V023.md](OPEN_SOURCE_V023.md) et [OPEN_SOURCE_V021.md](OPEN_SOURCE_V021.md) sans les modifier.

## 1. Code original v0.24 (écrit pour ce dépôt, Apache-2.0)

| Fichier | Rôle |
|---|---|
| `core/stage/StageModels.kt` (modifié) | 59 `StageSound`, 20 `SoundEngine`, 47 `StageMovement`, `StageCueSpec.spatialGain`, champs v0.24 de `StagePlan`. |
| `core/stage/SoundMetadataV024.kt` (nouveau) | `MusicProfile`, `SoundTag`, `SoundMeta`, `MusicalContextV024`, `SoundIntent`, `SoundSelectionRulesV024` (refus durs, compatibilité, seuil 0,56), 59 fiches. |
| `core/stage/MusicProfileV024.kt` (nouveau) | `MusicProfileAnalyzerV024` (16 features, 8 profils, hystérésis), `SoundCandidateV024`, `SoundChoiceV024`, `SoundSelectorV024` (score, répétition, silence). |
| `core/stage/CinematicDirectorV024.kt` (nouveau) | `CinematicDirectorV024`, `CinematicStageSystemV024` (scènes, candidats, refus, gains spatiaux, diagnostics). |
| `core/stage/MovementLibraryV024.kt` (nouveau) | 47 trajectoires pleine échelle (`MovementTrajectoriesV024.pose`). |
| `core/stage/SpatialStageV024.kt` (nouveau) | Bus de scène v0.24 (voix, panner v0.24 par voix, réverbération partagée, plafonds, télémétrie spatiale). |
| `core/stage/StageBus.kt` (nouveau) | Interface commune aux étages v0.23 / v0.24. |
| `core/spatial/SpatialPannerV024.kt` (nouveau) | Panneur HRTF-lite paramétrique v0.24 (pan égal-puissance, ITD, ombre de tête, distance, air, élévation, indice arrière). |
| `core/stage/VoiceSynth.kt` (réécrit) | Synthèse procédurale des 59 sons (20 moteurs) ; `pluck()` corrigé. |
| `core/engine/EngineCore.kt` (modifié) | Deux étages (`stageOld` / `stageNew`), `mixStageV024`, `recordStageAfterLimiter`, `triggerStageCue(..., spatialGain)`, télémétrie spatiale. |
| `core/smart/SmartEngine.kt` (modifié) | `CinematicStageSystemV024`, `musicProfileContext`, compteurs de refus, option `legacyStageV023`. |
| `service/EngineHub.kt`, `core/atmosphere/AtmosphereDiagnostics.kt`, `ui/SmartImmersivePanel.kt`, `ui/PlasmaScreen.kt` (modifiés) | Transport du `spatialGain`, champs de diagnostic v0.24, section UI repliable, clés JSON `smartStage*`. |
| Tests : `V024StageTest.kt`, `V024AbComparisonTest.kt`, `V024BenchQcTest.kt` (nouveaux) | Tests unitaires, banc A/B (WAV + CSV), QC sons / panneur / mouvements / performance. |
| `scripts/measure_android_v024.sh` (nouveau) | Outil de relevé adb pour le test réel Pixel 6a (non exécuté). |

Primitives maison réutilisées telles quelles : `DspMath`, `ReverbUnit` (famille Freeverb, ré-écrite en Kotlin dans les versions précédentes, aucun code copié), `SpatialUnit` (v0.22, utilisé par l'étage v0.23 conservé), `AtmosphereLibrary`, `EngineCore` (limiteur, anneau SPSC, télémétrie). La v0.23 (`SpatialStageV023`, `MovementLibrary`, `CinematicDirectorV023`, `MusicEventDetectorV023`) est conservée intacte pour la reproductibilité des mesures v0.23.

## 2. Aucune ressource sonore externe dans l'application

Les 59 sons de scène sont **entièrement synthétisés** par `VoiceSynth` (procédural). La v0.24 n'ajoute ni échantillon, ni banque, ni modèle. Aucune banque sonore n'a été téléchargée.

## 3. Extraits musicaux réels du banc de test (hors application, déjà présents depuis la v0.21)

Les 8 extraits de `app/src/test/resources/v021/audio/` (24 kHz stéréo, 12 s) sont des extraits libres de Wikimedia Commons, déjà utilisés par les bancs v0.21 et v0.23 ; rien n'a été ajouté ni modifié côté ressources. Licences (source : `app/src/test/resources/v021/manifest.json`) :

| Fichier | Œuvre | Auteur / interprète | Licence | Source |
|---|---|---|---|---|
| `calm_piano.wav` | Chopin — Nocturne n° 19 en mi mineur, op. 72 n° 1 | Luke Faulkner | Domaine public | [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:Chopin_-_Nocturne_No._19_in_E_minor,_Op._72_No._1_(Luke_Faulkner).flac) |
| `melancholic_nocturne.wav` | Chopin — Nocturne op. 32 n° 1 | Constantin Stephan (piano) | CC BY-SA 4.0 | [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:Chopin,_Nocturne_op_32_no_1.ogg) |
| `epic_orchestra.wav` | Beethoven — Symphonie n° 5, I. Allegro con brio | OldakQuill (téléversement) | Domaine public | [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:Ludwig_van_Beethoven_-_Symphonie_5_c-moll_-_1._Allegro_con_brio.ogg) |
| `dynamic_orchestra.wav` | Beethoven — Symphonie n° 5, I. Allegro con brio (14–26 s) | OldakQuill (téléversement) | Domaine public | idem |
| `voice_choir.wav` | Choral Compline (29 mai 2016) — chœur | Trinity Church Boston | CC BY 3.0 | [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:Choral_Compline_29_May_2016.ogg) |
| `electronic_dense.wav` | Monroeville Music Center — 01 — A001 | Monroeville Music Center | CC BY 3.0 | [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:Monroeville_Music_Center_-_01_-_A001.ogg) |
| `wide_stereo_electronic.wav` | Under The Spell | Peter Ironlock | CC BY 4.0 | [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:Under_The_Spell.wav) |
| `wide_decay_stereo.wav` | Under The Spell (42–54 s : fin et retrait) | Peter Ironlock | CC BY 4.0 | idem |

Ces fichiers ne sont utilisés que par les tests JVM (`V021*`, `V023AbComparisonTest`, `V024AbComparisonTest`) et les WAV de démonstration du dossier `docs/measurements/` ; ils ne sont pas embarqués dans l'APK. Les attributions ci-dessus valent pour toute rediffusion des WAV de démonstration qui les contiennent.

## 4. Mixages de référence synthétiques (créés pour ce dépôt)

Les 7 scénarios (`build_drop`, `break_resume`, `cuts`, `calm`, `electronic_voice_bass`, `rock`, `orchestral_build`) sont **générés par code** dans `V024AbComparisonTest.kt` (partiels sinusoïdaux, bruits pseudo-aléatoires déterministes, filtres, enveloppes). Ils sont originaux (Apache-2.0) et servent à mesurer sans question de droits.

**Chanson commerciale non utilisée** : « I Really Want to Stay at Your House » (identité électronique + voix + basses citée par la mission) n'est ni libre de droits ni distribuable ; elle n'est **pas** incluse. Le scénario `electronic_voice_bass` est un **substitut synthétique** assumé (électro 124 BPM, basse, nappe, arpège, lead « voix » à formants). Les extraits réels `electronic_dense` et `wide_stereo_electronic` complètent ce contexte.

## 5. HRTF, modèles et services

- **Aucun jeu de données HRTF** (CIPIC, KEMAR, SOFA, etc.) n'est utilisé : le panneur v0.24 est paramétrique (ILD, ITD, ombre de tête, distance, indices spectraux). Voir [AUDIT_SPATIAL_V024.md](AUDIT_SPATIAL_V024.md).
- Aucun service tiers, aucune télémétrie, aucun appel réseau ajouté par la v0.24.
- Les dépendances Gradle/Android sont celles de la v0.23 (voir `app/build.gradle.kts` et [OPEN_SOURCE_V021.md](OPEN_SOURCE_V021.md)).
