# COMPARATIF DES MODÈLES IA AUDIO (V0.13)

Recherche effectuée sur GitHub et Hugging Face (modèles audio/music, émotion, mood, représentation). Vérification pour chaque candidat : activité, licence du code, licence des poids, taille, paramètres, dépendances, conversion LiteRT/TFLite/ONNX, compatibilité Android, RAM, coût d'inférence, restrictions commerciales. La licence du code, des poids et des données est toujours distinguée.

## Candidats étudiés

| Modèle / projet | Usage | Taille | Licence code | Licence poids | Android prêt | Décision |
|---|---|---|---|---|---|---|
| YAMNet (Google) | Tags audio (521 classes AudioSet) | ~4 Mo TFLite | Apache 2.0 | Apache 2.0 | Oui (TFLite) | **Conservé (couche 1)** |
| Music2Emo (AMAAI) | Émotion musicale (valence/arousal + catégories) | Têtes ~13 Mo + MERT 95 M params | MIT | MERT CC BY-NC 4.0 ; BTC non licencié | Non (Python/torch) | Piste prioritaire pour distillation, non intégré |
| MERT v1-95M | Représentation musicale | ~95 M params (~180 Mo fp16) | — | CC BY-NC 4.0 | Non | Non intégré (non commercial, trop lourd) |
| huyleit/mert-v1-95m-music-emotion-int8 | Valence/arousal (ONNX INT8) | ~95,6 Mo ONNX | apache-2.0 déclaré | Dérivé de MERT (CC BY-NC) | Partiel (ONNX) | Non intégré : poids lourds, dépendance MERT non commerciale ; licence amont non résolue |
| EfficientAT (DyMN) | Caractéristiques acoustiques complémentaires | mn10 ~24 Mo (ONNX) | MIT (repo) ; checkpoint sans LICENSE séparée | À vérifier ; auteur accorde usage commercial des checkpoints pré-entraînés | Partiel (ONNX) | Piste future (complément acoustique), non intégré (pas de TFLite, dépendance ONNX Runtime) |
| CLAP (Microsoft) | Représentation audio/sémantique | Lourd | MIT | À vérifier | Partiel | Non intégré : coût disproportionné |
| Essentia / MTG (mood) | Émotion musicale | Variable | AGPLv3 | CC BY-NC-SA 4.0 | Non (TF non supporté Android) | Non intégré (non commercial) |
| StanislavKo28/music_moods (wav2vec2) | Mood (14 classes) | 94,6 M params | Apache 2.0 | Apache 2.0 déclaré | Non (PyTorch) | Trop lourd, non mobile |
| guyPerry/audio-mood-classifier (AST) | Mood | ~87 M params | Apache 2.0 | Apache 2.0 déclaré | Non (PyTorch) | Trop lourd |
| lvw-musictag | Tempo/clé/mood/genre | 9,25 Mo ONNX | Apache 2.0 | Apache 2.0 (entraîné sur FMA CC BY/CC0) | Partiel (ONNX) | Non retenu : mood macro ROC-AUC 0,706 < 0,75 (échec de son propre critère de release) ; pas de TFLite |
| Divi19/vibe-embed | Embeddings vibe (512-d) | 35 Mo ONNX INT8 | Apache 2.0 | Apache 2.0 (CC0/CC BY uniquement) | Partiel (ONNX) | Non intégré : émet un vecteur, pas des scores V/A ; tour texte trop lourd pour l'appareil |
| audeering/w2v2-how-to | Émotion dimensionnelle | ~centaines de Mo | — | CC BY-NC-SA | Non | Non intégré (non commercial, lourd) |
| abook-music-student | Valence/énergie/tension + 13 émotions | CLAP audio tower fp16 (~28,2 M params) | mixed apache-2.0 + cc-by-nc-4.0 | Dérivé de MuQ (CC BY-NC 4.0) | Partiel (ONNX) | Non intégré : licence amont non commerciale non résolue ; taille probablement > 50 Mo |

## Nouveaux résultats de recherche (v0.13)

- Aucun modèle commercial prêt (TFLite/ONNX) produisant directement valence/arousal musicale n'a été trouvé sous licence commerciale claire et taille mobile.
- Le seul modèle commercial TFLite dans cet espace reste YAMNet (Apache 2.0, 521 événements AudioSet), utilisable uniquement comme proxy acoustique (tags d'humeur musicale).
- La piste la plus sérieuse pour une vraie IA musicale commerciale reste : backbone permissif (EfficientAT mnXX_as, MIT, usage commercial accordé par l'auteur ; ou tour audio CLAP, Apache 2.0) + tête entraînée sur des annotations dont la licence doit être auditée (DEAM/PMEmo sont des données de recherche).

## Conclusion v0.13

Aucun modèle complémentaire ne remplit simultanément : licence commerciale claire, taille mobile, artefact Android prêt (TFLite), et capacité d'émotion musicale démontrée. YAMNet est conservé comme couche acoustique réelle. La compréhension musicale complémentaire est fournie par :

- `TemporalFusion` (déterministe, multi-échelle) pour stabiliser et contextualiser les hypothèses.
- `MusicStructureAnalyzer` (déterministe, DSP) pour l'enveloppe d'énergie, la densité et les transitions.

Ces deux composants sont explicitement étiquetés comme analyse déterministe, pas comme IA. La piste de distillation (Music2Emo enseignant → étudiant compact) est préparée et documentée avec scripts reproductibles, mais aucun entraînement n'a été exécuté (pas de calculateur). Voir AI_TRAINING_REPORT_V013.md.
