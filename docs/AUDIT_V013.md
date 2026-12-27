# AUDIT — MISSION V0.13 (IA MUSICALE ET REMPLACEMENT AUDIO EXTERNE)

Branche de travail : `v0.9.0-alpha01`, HEAD au départ `370df66` (v0.12.0-alpha01). Tag publié le plus récent : `v0.10.0-alpha01` (`20e0c81`). Aucune modification non commitée au départ (working tree clean).

## 1. État Git

- Branche courante : `v0.9.0-alpha01`.
- HEAD au départ : `370df66` (v0.12.0-alpha01).
- Modifications non commitées au départ : aucune.
- Divergence avec `main` : non fusionnée ; `main` reste en retard (v0.8 docs).

## 2. Composants conservés (v0.11 / v0.12)

| Composant | État |
|---|---|
| YAMNet TFLite (~4 Mo, Apache 2.0) | Fonctionnel, couche acoustique uniquement |
| YamnetMusicModel | Fonctionnel (tags acoustiques → hypothèses d'atmosphère) |
| AiAnalysisHost | Fonctionnel (hôte asynchrone) |
| TemporalFusion | Fonctionnel (déterministe, multi-échelle) |
| MusicStructureAnalyzer | Fonctionnel (déterministe, DSP) |
| MusicalUnderstandingEngine | Fonctionnel (DSP probabiliste + hypothèses YAMNet additives) |
| ArtisticDirector / ArtisticState | Fonctionnel |
| SmartEngine | Fonctionnel |
| ExternalCapture (AudioPlaybackCapture) | Fonctionnel en copie additive (bêta) |

## 3. Ce qui a changé en v0.13

- `app/build.gradle.kts` : versionCode 20, versionName 0.13.0-alpha01.
- `YamnetMusicModel.kt` : agrégation élargie (plus de tags AudioSet comme priors faibles) ; le modèle reste un classificateur acoustique, jamais présenté comme compréhension émotionnelle.
- Documents de livraison v0.13 (voir liste).
- Script de distillation reproductible ajouté dans `training/` (non exécuté — voir AI_TRAINING_REPORT_V013.md).
- Aucun nouveau modèle ML embarqué. Aucun changement du lecteur musical ni de son interface.

## 4. Limites connues (inchangées)

- Aucun appareil Pixel 6a / Android 16 disponible : tests physiques, capture externe, mesures de performances et écoute comparative non réalisés.
- Aucun entraînement de modèle distillé exécuté (pas de GPU, pas de bibliothèques ML installées).
- Aucun remplacement audio externe possible via API publique : la capture reste une copie additive.

## 5. Ce qui n'est PAS implémenté (et ne doit pas être présenté comme tel)

- Aucun modèle d'émotion musicale compact (valence/arousal) n'est embarqué.
- Aucune distillation Music2Emo/MERT n'a été exécutée.
- Aucune mise en sourdine autorisée de la source externe (AppOps) n'est livrée — piste étudiée, non testée, non livrée.
- Aucun test physique n'a été réalisé.
