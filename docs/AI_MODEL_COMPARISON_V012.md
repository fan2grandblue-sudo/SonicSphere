# COMPARATIF DES MODÈLES IA AUDIO (V0.12)

## Candidats étudiés

| Modèle / projet | Usage | Taille | Licence code | Licence poids | Android prêt | Décision |
|---|---|---|---|---|---|---|
| YAMNet (Google) | Tags audio (521 classes AudioSet) | ~4 Mo TFLite | Apache 2.0 | Apache 2.0 | Oui | **Conservé (couche 1)** |
| Music2Emo (AMAAI) | Émotion musicale (valence/arousal + catégories) | Têtes ~13 Mo + MERT 95 M params | MIT | MERT CC BY-NC 4.0 ; BTC non licencié | Non (Python/torch) | Piste prioritaire pour distillation, non intégré |
| MERT v1-95M | Représentation musicale | ~95 M params (~180 Mo fp16) | — | CC BY-NC 4.0 | Non | Non intégré (non commercial, trop lourd) |
| huyleit/mert-v1-95m-music-emotion-int8 | Valence/arousal (ONNX INT8) | ~111 Mo RAM | Apache 2.0 (déclaré) | Dérivé de MERT (CC BY-NC) | Partiel (ONNX) | Non intégré : poids lourds, dépendance MERT non commerciale |
| EfficientAT (DyMN) | Caractéristiques acoustiques complémentaires | mn10 ~24 Mo (ONNX) | MIT (repo) ; checkpoint sans LICENSE séparée | À vérifier | Partiel (ONNX) | Piste future pour complément acoustique |
| CLAP (Microsoft) | Représentation audio/sémantique | Lourd | MIT | À vérifier | Partiel | Non intégré : coût disproportionné |
| Essentia / MTG (mood) | Émotion musicale | Variable | AGPLv3 | CC BY-NC-SA 4.0 | Non (TF non supporté Android) | Non intégré (non commercial) |
| StanislavKo28/music_moods (wav2vec2) | Mood (14 classes) | 94.6 M params | Apache 2.0 | Apache 2.0 (déclaré) | Non (PyTorch) | Trop lourd, non mobile |
| guyPerry/audio-mood-classifier (AST) | Mood | ~87 M params | Apache 2.0 | Apache 2.0 (déclaré) | Non (PyTorch) | Trop lourd |
| lvw-musictag | Tempo/clé/mood/genre | 9.25 Mo ONNX | À vérifier | À vérifier | Partiel (ONNX) | Échec de son propre critère de release (mood manqué) ; non retenu |

## Conclusion v0.12

Aucun modèle complémentaire ne remplit simultanément : licence commerciale claire, taille mobile, artefact Android prêt, et capacité d'émotion musicale démontrée. YAMNet est conservé comme couche acoustique réelle. La compréhension musicale complémentaire est fournie par :

- `TemporalFusion` (déterministe, multi-échelle) pour stabiliser et contextualiser les hypothèses.
- `MusicStructureAnalyzer` (déterministe, DSP) pour l'enveloppe d'énergie, la densité et les transitions.

Ces deux composants sont explicitement étiquetés comme analyse déterministe, pas comme IA. La piste de distillation (Music2Emo enseignant → étudiant compact) est préparée et documentée, mais aucun entraînement n'a été exécuté (pas de calculateur). Voir `AI_ARCHITECTURE_V012.md` et la section distillation.