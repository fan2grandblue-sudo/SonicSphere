# LICENCES IA (V0.12)

## Modèle intégré : YAMNet

- Code : `tensorflow/models` — Apache 2.0.
- Modèle TFLite : `lite-model_yamnet_classification_tflite_1` — Apache 2.0.
- Ontologie AudioSet (labels) : CC BY 4.0 (attribution requise).
- Dépendance : `org.tensorflow:tensorflow-lite:2.16.1` — Apache 2.0.
- Commercial : autorisé.

## Projets étudiés (non intégrés)

| Projet | Licence code | Licence poids/données | Statut |
|---|---|---|---|
| Music2Emotion | MIT | MERT CC BY-NC 4.0 ; BTC non licencié | Non intégré |
| MERT v1-95M | — | CC BY-NC 4.0 | Non intégré |
| EfficientAT | MIT (repo) ; checkpoint sans LICENSE | À vérifier | Non intégré |
| CLAP | MIT | À vérifier | Non intégré |
| Essentia / MTG | AGPLv3 / CC BY-NC-SA 4.0 | Non commercial | Non intégré |
| StanislavKo28/music_moods | Apache 2.0 (déclaré) | Apache 2.0 (déclaré) | Non intégré (trop lourd) |
| guyPerry/audio-mood-classifier | Apache 2.0 (déclaré) | Apache 2.0 (déclaré) | Non intégré (trop lourd) |
| lvw-musictag | À vérifier | À vérifier | Non intégré |

## Règle appliquée

- Aucun code GPL/AGPL copié.
- Aucun poids non commercial embarqué.
- L'inspiration architecturale est une réimplémentation indépendante.
- Les nouveaux composants (TemporalFusion, MusicStructureAnalyzer) sont du code original, licence du projet.