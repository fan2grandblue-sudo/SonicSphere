# Comparatif open source — intelligence musicale v0.30

Date : 29 décembre 2026. **Recherche en ligne indisponible pendant cette session** : les dates de
dernière activité, commits exacts et licences des poids sont signalés « à re-vérifier en ligne »
lorsqu'ils ne sont pas certains. Les licences de **code** et de **poids** sont séparées. Aucun de ces
projets n'a été ajouté au dépôt : aucun nouveau modèle, aucune nouvelle bibliothèque, aucune taille
d'APK ajoutée pour « faire évoluer » la version. Le choix retenu est l'architecture hybride légère
déjà présente (DSP déterministe, niveau A) + politique documentaire hors ligne.

| # | Projet | Dépôt / doc officiels | Activité / maintenance | Licence code | Licence poids / modèles | Taille modèles | Android | Hors ligne | RAM / ressources | Latence estimée | Effort d'intégration | Limites démontrées |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| 1 | Essentia (+ Essentia models) | github.com/MTG/essentia ; essentia.upf.edu | Active, à re-vérifier en ligne | AGPL-3.0 (contaminant) | Modèles séparés, souvent CC BY-NC / licences propres à vérifier | quelques Mo à centaines de Mo | NDK possible mais lourd | Oui après portage | Élevée (C++/Python/TF) | 100 ms–plusieurs s | Très élevé (AGPL + natif + modèles) | AGPL incompatible avec une app propriétaire ; pas de preuve Pixel 6a |
| 2 | YAMNet (Google) | github.com/tensorflow/models/tree/master/research/audioset/yamnet | Maintenance ralentie (à re-vérifier) | Apache-2.0 | Poids AudioSet : licence à vérifier séparément (non vérifiée ici) | ~3,7 M paramètres, ~15 Mo TFLite | TFLite Android OK | Oui | ~0,3–0,6 Go pic possible selon runtime | ~10–30 ms/fenêtre (estimation non mesurée) | Moyen (déjà utilisé dans versions antérieures) | AudioSet 527 classes ≠ sections/émotions musicales ; pas de ground truth musicale |
| 3 | MERT | github.com/yizhilll/MERT ; Hugging Face | De recherche, à re-vérifier | Rapporté MIT (non vérifié) | Poids HF rapportés CC BY-NC-4.0 (non vérifié) | ~95–330 M paramètres, ~350 Mo–1,3 Go | Difficile (PyTorch/ONNX lourd) | Oui mais coûteux | > 1 Go RAM | ~0,5–2 s/fenêtre | Très élevé | Licence NC probable sur les poids ; taille/latence incompatibles avec un usage mobile léger |
| 4 | Music2Emo | Référentiel exact à confirmer (publications académiques) | Existence/dépôt à vérifier en ligne | Non vérifiée | Non vérifiée | Non vérifiée | Non démontrée | Inconnue | Inconnue | Inconnue | Non recommandé sans dépôt/licence vérifiables | Données limitées ; risque de licence ; aucune validation Android |
| 5 | CLAP (LAION / Microsoft) | github.com/LAION-AI/CLAP ; github.com/microsoft/CLAP | Actif (à re-vérifier) | MIT rapporté | Poids : licences distinctes selon dépôt (à vérifier) | ~120 M+ paramètres, ~500 Mo+ | ONNX/TFLite possible, lourd | Oui | > 1 Go RAM | ~0,2–1 s/fenêtre | Élevé | Embeddings audio-texte ; pas de sortie sections/émotions fiable sans calibrage |
| 6 | EfficientAT | github.com/MML-0818/EfficientAT (à confirmer) | Recherche récente, à re-vérifier | MIT rapporté (à vérifier) | Poids à vérifier séparément | ~4,8 M (MN10) | TFLite possible | Oui | ~100–300 Mo | ~20–60 ms/fenêtre (estimation) | Moyen | AudioSet mais pas musique/sections ; licences poids non vérifiées ; pas de test Pixel |
| 7 | Open-Unmix | github.com/sigsep/open-unmix | Maintenu (à re-vérifier) | MIT | Poids MUSDB18 : usage recherche/non commercial typique (à vérifier) | ~10–30 Mo par modèle | ONNX possible, séparation temps réel lourde | Oui | ~300 Mo–1 Go | > 100 ms | Élevé | Nécessite plusieurs modèles ; licences d'entraînement restrictives ; CPU mobile non prouvé |
| 8 | Demucs | github.com/facebookresearch/demucs | Actif (à re-vérifier) | MIT | Poids MUSDB18 : licence recherche à vérifier | 80–300 Mo+ | Difficile (PyTorch) | Oui hors ligne | > 1 Go | secondes | Très élevé | Qualité desktop mais inadapté au temps réel Android léger ; poids lourds |
| 9 | Spleeter | github.com/deezer/spleeter | Maintenance ralentie (à re-vérifier) | MIT | Poids entraînés sur datasets à licences à vérifier | dizaines de Mo | Non natif Android ; TensorFlow lourd | Oui | > 500 Mo | secondes | Élevé | Déprécié/limité ; pas de temps réel mobile démontré ; séparation non fiable |
| 10 | Basic Pitch | github.com/spotify/basic-pitch | Actif (à re-vérifier) | Apache-2.0 | Poids : licence à vérifier séparément | ~17 Mo TFLite | TFLite Android possible | Oui | ~150–400 Mo | ~100–300 ms | Moyen | Transcription notes/onset, pas sections/émotions ; licence poids à confirmer |
| 11 | CREPE | github.com/marl/crepe | Maintenu (à re-vérifier) | MIT | Poids à vérifier | ~2–30 Mo | TFLite possible | Oui | ~100–300 Mo | ~100 ms/fenêtre | Faible/moyen | Pitch uniquement ; non utilisé (pas de modèle de hauteur) |

Autres projets cités (BeatNet, All-In-One, etc.) : dépôts/licences non vérifiés en ligne le 29/12/2026,
non retenus faute de preuve Android/temps réel/licence.

## Décision argumentée
- **Aucun modèle embarqué en v0.30** : les candidats sérieux sections/émotions (MERT, CLAP, Music2Emo)
  sont lourds (> 0,5–1 Go), souvent sous licence de poids non commerciale ou non vérifiée, et aucun
  n'offre de sortie « section/émotion » calibrée sans entraînement spécifique. Les modèles AudioSet
  (YAMNet, EfficientAT) reconnaissent des sons génériques, pas la structure musicale.
- **Séparation de sources** (Demucs, Open-Unmix, Spleeter) : qualité desktop non transposable en temps
  réel léger ; licences d'entraînement restrictives ; la mission interdit d'inventer une séparation.
  Les catégories synthés/cordes/guitares/pianos sont donc explicitement laissées « indéterminé ».
- **Architecture retenue** : hybride légère niveau A (DSP + heuristiques probabilistes, 0 modèle,
  0 allocation dans le thread audio, 0 réseau) + **Spatial Score** pré-calculé hors ligne pour les
  fichiers accessibles. Mesurable, testable hors ligne, sans risque de licence.
- **Connaissances externes** : politique stricte (`ExternalKnowledgePolicyV030`), cache local
  uniquement, aucun appel réseau, aucune permission INTERNET ; Google n'est pas branché et ne peut pas
  piloter le DSP. Voir `docs/MUSIC_INTELLIGENCE_V030.md`.

## Coût réel
- Modèles intégrés v0.30 : **aucun** (0 paramètre, 0 Mo de poids, 0 nouvelle bibliothèque).
- Coût CPU : étage DSP + analyse mesurés sur JVM desktop (voir `performance_v030.csv`) ; aucun
  benchmark Pixel 6a / Android 16 n'a été exécuté.
