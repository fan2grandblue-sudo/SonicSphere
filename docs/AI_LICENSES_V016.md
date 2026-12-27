# LICENCES IA ET MODÈLES — V0.16

Règle : la licence d'un dépôt ne couvre jamais automatiquement ses poids ou ses données. Chaque élément est vérifié séparément.

## Éléments embarqués dans l'APK Sonic Sphere

| Élément | Fichier / taille | SHA-256 | Code | Poids | Données d'entraînement | Compatibilité |
|---|---|---|---|---|---|---|
| Encodeur audio CLAP2-M (`laion/clap2-medium-audioxl-s1B`) converti ONNX int8 | `app/src/main/assets/models/clap2m_audio_10s_int8.onnx` — 68 614 608 o | `0c0559b71232b5dd0a289858b4dc3dda6e35f5f43971e680cbd56dcf2d0adbfb` | Apache-2.0 (`LAION-AI/clap2`) ; `open_clip_torch` MIT (outils PC) | **Apache-2.0** (carte modèle HF) | LAION-Audio-XL (licences par source ; poids publiés Apache-2.0 par LAION) | OK Apache-2.0 |
| Têtes emotion42 (`laion/clap2m-music-emotion40-arousal-valence`) converties en binaire int8 `SSA1` | `app/src/main/assets/models/emotion42_heads_int8.bin` — 3 884 371 o | `1cae8efb335615564fc6e3557d0285d27acaaa2528e9a83f3bf3aef75b2d5424` | — (poids seuls ; lecture Kotlin écrite pour Sonic Sphere) | **CC-BY-4.0** (carte modèle HF) — **attribution requise** | Jeu interne LAION (14 972 clips musicaux, stratifié par style), poids publiés CC-BY-4.0 | OK avec attribution (voir ci-dessous) |
| ONNX Runtime Android 1.32.0 (`com.microsoft.onnxruntime:onnxruntime-android`) | `libonnxruntime.so` + classes Java (dans l'APK) | — (dépendance Maven) | MIT | — | — | OK MIT |
| YAMNet (déjà embarqué depuis v0.11, inchangé) | `yamnet.tflite` 4 126 810 o | — | Apache-2.0 (TensorFlow Models) | Apache-2.0 | AudioSet (ontologie CC-BY 4.0) | OK Apache-2.0 |
| TFLite 2.16.1 (déjà présent) | dans l'APK | — | Apache-2.0 | — | — | OK |

**Total modèles embarqués v0.16 : 72 498 979 octets.**

### Attribution CC-BY-4.0 obligatoire (têtes emotion42)

> Modèle dérivé de « laion/clap2m-music-emotion40-arousal-valence » (LAION), publié sous licence Creative Commons Attribution 4.0 International (CC-BY-4.0), https://creativecommons.org/licenses/by/4.0/. Conversion et quantification int8 réalisées pour Sonic Sphere ; aucune modification du sens des prédictions.

L'attribution est reprise dans `NOTICE`, dans `app/src/main/assets/models/NOTICE.txt` (livré dans l'APK) et dans l'écran SMART.

## Éléments NON embarqués (études PC / références)

| Élément | Licence | Statut |
|---|---|---|
| Music2Emo (code) | MIT | Étude v0.15, tête ONNX non embarquée |
| Music2Emo (têtes) | Apache-2.0 | Non embarquées |
| MERT-v1-95M | **CC-BY-NC-4.0** | Non embarqué, non versionné ; PC recherche uniquement |
| VibeNet (code + ONNX) | **GPL-3.0-or-later** | Non intégré, aucun code repris |
| EfficientAT | MIT (code) / checkpoints usage commercial accordé | Non intégré |
| CLAP original (Microsoft) | MIT (code) ; poids séparés | Non retenu |
| AudioPipe, RootlessJamesDSP, allEQ | **GPL-3.0** | Étudiés, aucun code repris |
| Shizuku | Apache-2.0 | Non intégré ; toute manipulation AppOps/ADB reste hors app |

## Corpus d'évaluation (PC, non livré)

20 morceaux de Kevin MacLeod (incompetech.com), licence **CC BY 4.0**, téléchargés par `training/musicai_v016/fetch_corpus.py` ; audio non versionné, empreintes SHA-256 dans `training/musicai_v016/artifacts/corpus_manifest_v016.json`. Références de parité générées avec `open_clip` (MIT) et PyTorch (BSD-3) sur PC ; les fichiers `app/src/test/resources/musicai/ref_*.f32` sont des sorties dérivées de ces modèles, utilisées uniquement par les tests (non livrées dans l'APK).

## Outils PC (hors APK)

Python 3.12, torch, open_clip 4.2.1, onnx, onnxruntime, numpy, scipy, soundfile, librosa/soxr (outils d'export et d'évaluation uniquement). Aucun de ces paquets n'est embarqué dans l'application.

## Textures SMART Artistic Atmosphere

4 textures procédurales originales (`core/atmosphere/AtmosphereModels.kt`), aucune sample tierce : Apache-2.0 (Sonic Sphere). La table 40 émotions → 7 atmosphères (`EmotionAtmosphereBridge`) est une heuristique documentée de Sonic Sphere, pas une sortie du modèle.

## Apps du laboratoire de capture (`capturelab/`, `capturelab-source/`)

Applications de test isolées, non livrées dans l'APK Sonic Sphere, aucun code tiers : Apache-2.0 (Sonic Sphere).
