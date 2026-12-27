# COMPARATIF DES MODÈLES IA AUDIO

## Candidats étudiés

| Modèle | Usage visé | Taille | Licence (poids) | Android prêt | Décision |
|---|---|---|---|---|---|
| Music2Emotion (AMAAI) | Émotion musicale (valence/arousal + tags) | Têtes ~13 Mo + MERT 95 M params | Code MIT, HF apache-2.0 ; **MERT CC BY-NC 4.0** ; BTC checkpoint non licencié | Non (Python/torch/transformers) | Non retenu : dépendance MERT non commerciale et absence d'artefact Android |
| MERT v1-95M | Représentations musicales (enseignant) | ~95 M params (~180 Mo fp16) | **CC BY-NC 4.0** | Non | Non retenu : non commercial, trop lourd pour Pixel 6a |
| EfficientAT (DyMN) | Caractéristiques acoustiques complémentaires | mn10 ~24 Mo (ONNX) | Repo MIT ; checkpoint sans LICENSE séparée (auteur : oui en issue #44, via tiers) | Partiel (ONNX) | Piste future pour complément acoustique ; non intégré faute d'artefact vérifié |
| CLAP | Représentation audio/sémantique | Lourd | À vérifier | Non | Non retenu : coût et pertinence musicale non démontrés |
| YAMNet (Google) | Tags audio (521 classes AudioSet, dont moods musicaux) | ~4 Mo TFLite | **Apache 2.0** (modèle + code) | Oui (TFLite, Pixel 6 ~12 ms) | **Retenu** |
| PANNs (CNN6/Cnn10/MobileNet) | Tags audio 527 classes | 20–25 Mo | Code MIT, poids CC BY 4.0 | Oui (LiteRT sample) | Alternative crédible ; non intégré (YAMNet plus léger) |
| Essentia/MTG mood | Émotion musicale | Variable | **CC BY-NC-SA 4.0** + Essentia AGPLv3 | Non (TF non supporté Android) | Non retenu : non commercial |

## Choix retenu : YAMNet (Apache 2.0)

- Justification : seul modèle avec licence commerciale claire, artefact TFLite officiel, taille raisonnable (~4 Mo), inférence mesurée sur Pixel 6 (~12 ms par trame), exécution locale sans réseau, sans permission INTERNET.
- Ce que YAMNet fait réellement : classification de tags AudioSet (événements et moods musicaux). Ce n'est PAS une compréhension émotionnelle en valence/arousal. Les hypothèses Atmosphere dérivées sont des hypothèses acoustiques, jamais présentées comme une vérité émotionnelle.
- Limites : pas de valence/arousal calibré ; couverture musicale limitée aux classes AudioSet (6 moods musicaux + genres) ; fenêtre de 0,975 s à 16 kHz.

## Ce qui n'a pas été mesuré

- Latence réelle sur Pixel 6a : non mesurée (pas d'appareil). Estimation Google : ~12 ms/trame sur Pixel 6.
- RAM/CPU/énergie : non mesurées.
- Qualité musicale sur corpus représentatif : non mesurée. Les tests JVM valident uniquement l'intégration, le filtrage et la fusion bornée.