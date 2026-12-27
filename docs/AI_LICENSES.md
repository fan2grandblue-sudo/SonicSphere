# LICENCES IA ET AUDIO (v0.11)

## Modèle retenu : YAMNet

- Code source : `tensorflow/models` (recherche AudioSet) — licence Apache 2.0.
- Modèle TFLite : `lite-model_yamnet_classification_tflite_1` — distribué par Google sous Apache 2.0 (voir TF Hub et MediaPipe).
- Ontologie AudioSet (labels) : CC BY 4.0 (attribution requise).
- Obligations : conserver les notices Apache 2.0 et CC BY 4.0 dans l'application et la documentation.
- Commercial : autorisé (Apache 2.0).

## Dépendance ajoutée

- `org.tensorflow:tensorflow-lite:2.16.1` — licence Apache 2.0.

## Projets étudiés et leur statut

| Projet | Licence code | Licence poids/données | Statut |
|---|---|---|---|
| Music2Emotion | MIT | MERT CC BY-NC 4.0 ; BTC checkpoint non licencié | Non intégré |
| MERT v1-95M | — | CC BY-NC 4.0 | Non intégré |
| EfficientAT | MIT (repo) ; checkpoint sans LICENSE séparée | À vérifier | Non intégré |
| PANNs | MIT (code) | CC BY 4.0 (poids Zenodo) | Alternative, non intégrée |
| YAMNet | Apache 2.0 | Apache 2.0 | Intégré |
| Essentia / MTG | AGPLv3 / CC BY-NC-SA 4.0 | Non commercial | Non intégré |

## Règle de provenance appliquée

- Aucun code GPL/AGPL n'a été copié.
- Aucun poids non commercial n'a été embarqué.
- L'inspiration architecturale (hôte IA asynchrone, fusion bornée) est une réimplémentation indépendante.