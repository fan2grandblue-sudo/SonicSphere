# AUDIT INITIAL ET ÉTAT GIT — V0.16

Date d'audit : 2026-12-27. Aucune fusion, réécriture d'historique, ni push n'a été effectué.

## 1. État Git de référence

| Élément | Valeur |
|---|---|
| Référence v0.15 | commit `123980f5f74710ac7b7511c36d7c92f2e8a0284a` — « v0.15.0-alpha01: SMART Immersive slot/param fixes + Music2Emo ONNX study + VibeNet eval + Artistic Atmosphere architecture » |
| Branche de travail | `v0.9.0-alpha01` (suivi `origin/v0.8.0-alpha01`, ahead 7 avant v0.16) |
| Branches locales | `main` (`217e9eb`), `v0.9.0-alpha01`, `v0.5.0`→`v0.9.0` (historique), `freebuff-base` (`75db0e9`), `freebuff/c0736b1944906f2be4bffc88` (`1eb0c82`, créée par l'environnement, non utilisée pour v0.16) |
| Branches distantes connues | `origin/main` = `de46dcf` (« docs(v0.10.0): sync README, docs and changelog with published release »), `origin/v0.8.0-alpha01` |
| Tags | jusqu'à `v0.9.0-alpha01` |
| Version dans le dépôt à l'audit | `0.15.0-alpha01`, versionCode 22 (v0.16 : versionCode 23, `0.16.0-alpha01`) |

## 2. Comparaison avec `main`

- `git rev-list --count origin/main..HEAD` : **23 commits d'avance** (et non 58 comme annoncé dans un rapport antérieur).
- `git rev-list --count HEAD..origin/main` : **62 commits de retard**.
- `merge-base` : `e23ed8d62c21af078ba366f457ecb1ae1d64b0f0`.
- Divergence : commits distants = publication/documentation `main` (v0.9/v0.10) ; commits locaux = v0.11 → v0.15 (développement alpha non fusionné). La branche locale `main` est elle-même divergente (`217e9eb`, ahead 3 / behind 71 de `origin/main`).
- Risques de conflit : élevés sur `README.md`, `CHANGELOG.md`, `docs/` et `app/build.gradle.kts` si une fusion était tentée (les deux historiques touchent la documentation et le numéro de version). Aucune fusion n'est faite.
- Stratégie retenue : poursuivre sur `v0.9.0-alpha01` à partir de `123980f`, commit local unique v0.16, aucun push, aucune réécriture. `README.md` n'est pas modifié (aucune release publiée).

## 3. Clarification de la contradiction du rapport v0.15

Le rapport v0.15 indiquait « No changes to existing files » tout en listant des fichiers modifiés. Vérification sur le commit `123980f` : **21 fichiers changés — 17 ajoutés (A) et 4 modifiés (M)** (`+1872 / −61` lignes). L'affirmation « aucun fichier existant modifié » était donc **fausse** : des fichiers existants (moteur, SMART, etc.) ont bien été modifiés en v0.15. Le présent audit rétablit l'inventaire réel.

## 4. Inventaire des modifications v0.16 (avant commit)

### Fichiers existants modifiés (8)

| Fichier | Nature |
|---|---|
| `CHANGELOG.md` | entrée 0.16.0-alpha01 |
| `NOTICE` | attribution des modèles embarqués (CLAP2-M Apache-2.0, emotion42 CC-BY-4.0, ONNX Runtime MIT) |
| `app/build.gradle.kts` | versionCode 23 / 0.16.0-alpha01, ONNX Runtime 1.32.0, `abiFilters` debug/release, `noCompress` onnx, sourceSets/deps androidTest |
| `app/src/main/java/com/sonicsphere/core/smart/SmartEngine.kt` | ring 10 s, `musicAi`, `atmosphereConductor`, `lastEmotion`/`lastAtmospherePlan`, soumission dans `tick`, `SmartDecision.emotion`/`atmospherePlan`, decorate |
| `app/src/main/java/com/sonicsphere/core/smart/ArtisticDirector.kt` | estimation hybride, `compose(..., emotion)`, modulation bornée ±0,05, champs d'intention/état |
| `app/src/main/java/com/sonicsphere/service/EngineHub.kt` | `HubState.musicAi`, `attach(Clap2EmotionEngine(appContext))`, publication |
| `app/src/main/java/com/sonicsphere/ui/SmartScreen.kt` | carte « IA musicale locale — CLAP2-M + emotion42 » (prévisualisation) |
| `settings.gradle.kts` | inclusion des modules de laboratoire `:capturelab`, `:capturelab-source` |

### Fichiers ajoutés

- **Application** : `app/src/main/assets/models/clap2m_audio_10s_int8.onnx` (68 614 608 o), `emotion42_heads_int8.bin` (3 884 371 o), `NOTICE.txt` ; `core/musicai/{Clap2Frontend,EmotionHeads,MusicEmotionModels,Clap2EmotionEngine,MusicAiAnalyzer}.kt` ; `core/atmosphere/{EmotionAtmosphereBridge,AtmosphereConductor}.kt`.
- **Tests JVM** : `core/musicai/{Clap2FrontendParityTest,EmotionHeadsParityTest,MusicAiAnalyzerTest}.kt`, `core/atmosphere/AtmosphereV016BridgeTest.kt`, `core/smart/V016SmartMusicAiTest.kt`, `core/engine/V016SmartStabilityTest.kt` ; ressources `app/src/test/resources/musicai/ref_*.f32`.
- **Test instrumenté** : `app/src/androidTest/java/com/sonicsphere/core/musicai/Clap2AndroidInferenceTest.kt`.
- **Laboratoire de capture** : modules `capturelab/` et `capturelab-source/` (hors APK Sonic Sphere).
- **Entraînement/export PC** : `training/musicai_v016/{export_clap2_emotion.py,extract_reference.py,fetch_corpus.py,eval_corpus_pc.py,summarize_corpus.py}` et `artifacts/{manifest_v016.json,frontend_reference_v016.json,corpus_manifest_v016.json,eval_quant_results.json,corpus_results_v016.json}`.
- **Documentation** (16 fichiers) : `docs/AUDIT_V016.md`, `AI_MUSIC_V016.md`, `AI_LICENSES_V016.md`, `MODEL_COMPARISON_V016.md`, `EXTERNAL_CAPTURE_PROTOTYPE_V016.md`, `SMART_STABILITY_V016.md`, `ARTISTIC_ATMOSPHERE_V016.md`, `TEST_REPORT_V016.md`, `RELEASE_NOTES_V016.md` ; preuves `docs/evidence/v016/*`.

Bilan du commit v0.16 : **70 fichiers — 62 ajoutés (A), 8 modifiés (M), 0 supprimé (D)**.

### Fichiers supprimés

**Aucun.** Aucun mode, profil, preset, réglage, migration ni code existant n'a été supprimé ou réinitialisé. Le lecteur musical, la file d'attente, les contrôles, les notifications et l'interface plasma HTML/JS ne sont pas modifiés.

## 5. Périmètre préservé

- Aucune modification de `app/src/main/java/com/sonicsphere/music/`, `audio/`, `service/PlaybackService*`, des écrans de lecture, de la file, des notifications ou de `assets/plasma*`.
- Les seules interfaces touchées sont l'écran SMART et `EngineHub` (état publié).
- L'APK Sonic Sphere ne contient pas les modules `capturelab*` (applications séparées).
