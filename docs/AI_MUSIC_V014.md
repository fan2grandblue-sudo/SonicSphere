# IA MUSICALE (V0.14)

## État réel

- Modèle embarqué : YAMNet (Google, Apache 2.0, ~4 Mo TFLite), classifieur acoustique 521 classes AudioSet.
- Compréhension complémentaire : `MusicalUnderstandingEngine` (DSP probabiliste), `TemporalFusion`, `MusicStructureAnalyzer` — déterministes, explicitement hors IA.
- Aucun modèle d'émotion musicale (valence/arousal) n'est embarqué.

## Outils examinés

- Music2Emotion / Music2Emo (AMAAI) : code MIT, poids MERT CC BY-NC 4.0, BTC non licencié. PyTorch uniquement, pas de TFLite/ONNX prêt. Non commercial.
- EfficientAT (MIT, usage commercial des checkpoints accordé par l'auteur) : acoustique, pas émotion ; ONNX, pas TFLite.
- Transformers / Datasets : nécessitent téléchargement de poids/données ; pas de modèle émotion commercial compact.
- LiteRT / LiteRT-LM : runtime cible ; aucun modèle musical émotion disponible sous licence compatible.
- Recherche complémentaire (v0.13) : aucun modèle valence/arousal commercial, compact, TFLite/ONNX, disponible. LvW-MusicTag (Apache 2.0, 9,25 Mo ONNX) fait du tag de mood mais échoue son propre critère (ROC-AUC 0,706 < 0,75) et n'est pas de la valence/arousal.

## Pourquoi aucun entraînement n'a été exécuté

- Pas de GPU (nvidia-smi absent), 4 vCPU, pas de PyTorch/TensorFlow/librosa installés.
- Pas de jeu de données musical émotionnel local avec licences commerciales claires (DEAM, PMEmo, MTG-Jamendo sont des données de recherche ; vérification de licence nécessaire).
- L'enseignant Music2Emo repose sur MERT (CC BY-NC) : un étudiant distillé en hériterait les restrictions.
- Aucune source d'entraînement gratuite et immédiatement accessible sans compte/API n'a été trouvée.

## Reprise possible

Le squelette `training/distill_music2emo.py` documente le pipeline (enseignant → étudiant compact CNN/TCN, mel 16 kHz, fenêtre 1 s, quantification INT8, conversion TFLite). Prérequis : GPU, bibliothèques ML, datasets licenciés, résolution licence MERT.

## Intégration SMART

Inchangée : les hypothèses YAMNet (additives, bornées) + fusion temporelle influencent déjà les cibles artistiques (profondeur, largeur, diffusion, enveloppement). Aucune nouvelle IA n'a été ajoutée ; aucune amélioration sonore n'est revendiquée.

## Licences

YAMNet : code et poids Apache 2.0, données AudioSet CC BY 4.0. TFLite : Apache 2.0. Aucun composant non commercial embarqué, aucun code GPL copié. Voir AI_LICENSES_V013.md et AI_MODEL_COMPARISON_V013.md.

## Conclusion honnête

Aucun véritable modèle d'émotion musicale n'a été exécuté ni intégré en v0.14. Le code existant (YAMNet + fusion) est conservé. Aucune note ne doit récompenser un modèle inexistant.
