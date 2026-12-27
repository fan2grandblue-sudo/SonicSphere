# LICENCES IA (V0.13)

## Composants embarqués

| Composant | Licence code | Licence poids | Licence données | Usage |
|---|---|---|---|---|
| YAMNet (Google) | Apache 2.0 | Apache 2.0 | AudioSet (CC BY 4.0) | Commercial OK |
| TensorFlow Lite 2.16.1 | Apache 2.0 | Apache 2.0 | — | Commercial OK |

## Composants non embarqués (étudiés)

| Composant | Licence code | Licence poids | Licence données | Restriction |
|---|---|---|---|---|
| Music2Emo | MIT | MERT CC BY-NC 4.0 ; BTC non licencié | MTG-Jamendo / DEAM / PMEmo (recherche) | Non commercial (poids) |
| MERT v1-95M | — | CC BY-NC 4.0 | — | Non commercial |
| EfficientAT | MIT (repo) | Checkpoint sans LICENSE séparée ; auteur accorde usage commercial | AudioSet (CC BY 4.0) | À vérifier par écrit |
| CLAP | MIT | À vérifier | — | À vérifier |
| Essentia / MTG | AGPLv3 | CC BY-NC-SA 4.0 | — | Non commercial |
| wav2vec2-how-to | — | CC BY-NC-SA | — | Non commercial |
| lvw-musictag | Apache 2.0 | Apache 2.0 (FMA CC BY/CC0) | MTG-Jamendo (éval) | Commercial OK mais qualité insuffisante |
| Divi19/vibe-embed | Apache 2.0 | Apache 2.0 (CC0/CC BY) | — | Commercial OK mais pas de scores V/A |

## Règle appliquée

La licence du code, des poids et des données est toujours distinguée. Aucun composant non commercial n'est embarqué. Aucun code GPL n'est copié. Le seul modèle embarqué (YAMNet) reste Apache 2.0 pour le code et les poids.

## Note sur la distillation

Tout modèle étudiant entraîné sur des données non commerciales (MERT, DEAM, PMEmo) hériterait de ces restrictions. La licence des données d'entraînement doit être auditée avant tout usage commercial. Aucun entraînement n'a été exécuté dans cette version.
