# RAPPORT D'ENTRAÎNEMENT IA (V0.13)

## Résultat

Aucun entraînement n'a été exécuté. Aucun modèle étudiant n'est livré. Aucun résultat de performance n'est inventé.

## Pourquoi l'entraînement est impossible dans cet environnement

- Pas de GPU disponible (`nvidia-smi` absent).
- Pas de bibliothèques ML installées (ni PyTorch, ni TensorFlow, ni ONNX Runtime, ni librosa, ni transformers).
- Pas de jeux de données musicaux annotés (DEAM, PMEmo, MTG-Jamendo, EmoMusic) présents localement.
- Pas de calculateur externe ni de clé API payante (contrainte du projet : aucune permission INTERNET, aucune clé payante).

## Enseignant envisagé

Music2Emo (AMAAI-Lab) : MERT v1-95M + têtes BTC. Licence code MIT, mais poids MERT en CC BY-NC 4.0 et BTC non licencié. Valence/arousal + catégories. Non commercial : ne peut pas être embarqué dans une application commerciale sans accord.

## Étudiant compact visé (si un calculateur devient disponible)

- Entrée : spectrogramme mel, 16 kHz, fenêtre ~1 s (15600 échantillons alignés sur YAMNet).
- Architecture : petit CNN/TCN (~1–3 M paramètres, cible < 5 Mo quantifié INT8).
- Sorties : valence, arousal, énergie, 7 atmosphères, tension/détente, montées/passages calmes, scores de confiance.
- Quantification INT8, conversion LiteRT (TFLite) ou ONNX Runtime Mobile.
- Prédications probabilistes et stables (jamais des étiquettes artificiellement certaines).

## Scripts reproductibles

Un squelette est fourni dans `training/distill_music2emo.py`. Il documente les étapes et les dépendances, mais n'a pas été exécuté. Il nécessite :

1. Python 3.10+ avec : torch, torchaudio, librosa, numpy, onnx, onnxruntime, tensorflow (pour la conversion TFLite), datasets (DEAM/PMEmo/MTG-Jamendo).
2. Un GPU recommandé (entraînement sur CPU possible mais long).
3. Les jeux de données musicaux annotés (licences à vérifier avant usage commercial).
4. L'enseignant Music2Emo (cloner le dépôt, télécharger les poids MERT — non commercial).

## Éléments manquants pour exécuter

- Calculateur avec GPU (ou temps CPU suffisant).
- Bibliothèques ML installées.
- Jeux de données musicaux annotés légalement utilisables.
- Résolution de la licence MERT (CC BY-NC 4.0) pour tout usage commercial.
- Validation physique sur Pixel 6a Android 16 (latence, RAM, CPU, énergie).

## Comparaison enseignant/étudiant

Non réalisable sans entraînement. À faire si un calculateur est disponible : corrélation des prédictions, latence sur Pixel 6a, taille de l'APK, consommation RAM/CPU.

## Conclusion honnête

Aucune IA musicale réelle au-delà de YAMNet (acoustique) n'est embarquée. La compréhension musicale complémentaire reste déterministe. Aucune note ne doit être accordée pour du code non fonctionnel.
