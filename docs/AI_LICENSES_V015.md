# LICENCES IA ET MODÈLES — V0.15

Distinction code / poids / données. Rien n'est supposé couvert par la licence du dépôt.

## Modèles étudiés

| Élément | Code | Poids / artefact | Données d'entraînement | Décision Sonic Sphere |
|---|---|---|---|---|
| YAMNet (v0.11) | Apache-2.0 (TensorFlow Models) | `yamnet.tflite` 4 126 810 o, Apache-2.0 | AudioSet (ontologie CC-BY 4.0) | **Embarqué** (inchangé) |
| Music2Emo (v0.15) | MIT (dépôt GitHub) | Têtes `*_all.ckpt` : Apache-2.0 (HF `amaai-lab/music2emo`) | MTG-Jamendo, DEAM, PMEmo, EmoMusic (non commercial / recherche) | Tête **exportée ONNX Apache-2.0** (`training/music2emo/artifacts/music2emo_head.onnx`, 4,33 Mo), **non embarquée dans l'APK** faute de MERT |
| MERT-v1-95M | — (poids seuls) | **CC-BY-NC-4.0** (`m-a-p/MERT-v1-95M`) | AudioSet, Music4All, etc. | **Non embarqué, non versionné** ; utilisation PC recherche uniquement (graphe ONNX 236 Mo testé puis laissé hors dépôt) |
| BTC-ISMIR19 | MIT (`jayg996/BTC-ISMIR19`) | `btc_model_large_voca.pt` 12 229 576 o (distribué dans le dépôt Apache-2.0 Music2Emo) | accords (Isophonics, etc.) | Embarquable, **non embarqué** (front-end non porté) |
| VibeNet (v0.15) | **GPL-3.0-or-later** | `efficientnet_model.onnx` 18 526 438 o (même dépôt, GPL-3.0-or-later) | FMA + labels Echonest, enseignant PANNs | **Non intégré** (GPL) ; référence externe seulement |
| CLAP2-M + emotion42 (alternative) | Apache-2.0 (`laion/clap2-medium-audioxl-s1B`) | Encodeur 611 Mo Apache-2.0 ; têtes `clap2m-emotion40` **CC-BY-4.0** (7,36 Mo bf16) | jeu interne LAION (14 972 clips) | Candidat v0.16, **non intégré** |

## Dépendances Python utilisées sur PC (hors APK)

torch 2.3.1+cpu / torchaudio 2.3.1+cpu (BSD-3), transformers 4.44.0 (Apache-2.0), librosa 0.10.2 (ISC), music21 9.3.0 (BSD-3), mir_eval (MIT), pretty_midi (MIT), chordparser (MIT), hydra-core (MIT), omegaconf (BSD-3), pytorch_lightning (Apache-2.0), gradio 5.15.0 (Apache-2.0), onnx (Apache-2.0), onnxruntime (MIT), scipy (BSD-3), numpy (BSD-3), soundfile (BSD-3), soxr (LGPL-2.1, outil PC uniquement).

## Dépendances Android

Aucune nouvelle dépendance en v0.15. TFLite 2.16.1 (Apache-2.0) déjà présente pour YAMNet. Aucun code GPL/AGPL n'est copié dans le projet.

## Ressources SMART Artistic Atmosphere (v0.15)

4 textures procédurales originales (`core/atmosphere/AtmosphereModels.kt`), aucune sample, aucun enregistrement tiers : **Apache-2.0 (Sonic Sphere)**, provenance déclarée dans le code et testée (`AtmosphereArchitectureTest.libraryIsSmallLicenceTrackedAndUnique`).

## Références d'architecture (aucun code repris)

Oboe (Apache-2.0), MWEngine (MIT), Nagare DSP (AGPL-3.0), AudioPipe (GPL-3.0), RootlessJamesDSP (GPL-3.0), allEQ (GPL-3.0), Shizuku (Apache-2.0).
