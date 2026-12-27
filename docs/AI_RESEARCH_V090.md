# Étude comparative des solutions IA pour l'analyse musicale — v0.9.0-alpha01

**Date :** 27 décembre 2026 · Recherche web sur les dépôts et pages officielles (licences, modèles,
poids, runtimes). Les chiffres de taille sont ceux publiés par les projets ; aucun modèle n'a été
téléchargé ni benchmarké sur Pixel 6a.

## 1. Projets demandés par la mission

| Projet | Activité / nature | Licence | Dépendances | Modèles et taille | Android / inférence locale | Redistribution | Verdict |
|---|---|---|---|---|---|---|---|
| [MTG/essentia](https://github.com/MTG/essentia) | Bibliothèque C++ d'analyse audio (très active) | **AGPL-3.0** | Eigen, ffmpeg, TagLib, Python… | Modèles pré-entraînés Essentia (classification, humeur, genre, tempo) souvent en **CC BY-NC-SA 4.0** | Build Android non officiel (cross-compilation lourde) ; pas de runtime Android officiel | AGPL impose de publier le code de l'application liée ; modèles non commerciaux | **Écarté** : licence incompatible avec une distribution fermée, poids lourds |
| [audeering/opensmile](https://github.com/audeering/opensmile) | Extraction de caractéristiques audio (active) | **Licence audeering non commerciale** (usage recherche/évaluation gratuit, usage commercial payant) | C++ autonome, Python | Modèles légers (eGeMAPS, ComParE) mais orientés parole/émotion vocale, pas musique | Portage Android possible mais effort élevé | Interdit pour une application distribuée commercialement | **Écarté** : licence non commerciale |
| [AMAAI-Lab/Music2Emotion](https://github.com/AMAAI-Lab/Music2Emotion) | Recherche « musique → émotion perçue » (activité faible) | Code **MIT** (à vérifier selon composants) | PyTorch, MERT, modèles d'audio lourds | Modèles de type MERT (centaines de millions de paramètres), GPU recommandé | Non embarquable sur téléphone | Poids des modèles soumis à leurs propres licences | **Écarté** : dépendances lourdes |
| [OpenMOSS/MOSS-Music](https://github.com/OpenMOSS/MOSS-Music) | Modèle génératif / compréhension musicale | **Apache-2.0** | PyTorch, CUDA | Environ **9,1 milliards de paramètres** (plusieurs Go) | GPU indispensable ; impossible sur Pixel 6a | Licence permissive mais taille rédhibitoire | **Écarté** : ironie de la mission — pas d'IA gadget |

## 2. Autres pistes évaluées

| Piste | Licence | Format / taille | Rôle | Limites |
|---|---|---|---|---|
| YAMNet (Google) | Apache-2.0 | TFLite ~4,1 Mo | Événements AudioSet (521 classes : parole, musique, instruments, bruits) | Pas des émotions ; classes souvent hors sujet musical |
| PANNs CNN14 | Apache-2.0 (poids) | ~162 Mo (ONNX/PyTorch) | Tagging audio (AudioSet) | Trop lourd pour un usage embarqué sobre |
| EfficientAT mn04 | MIT | ONNX ~4–5 Mo | Tagging d'événements sonores | Même limite : événements, pas atmosphère musicale |
| Essentia Models | CC BY-NC-SA 4.0 | Variable | Humeur/genre (MSD, MTG-Jamendo) | Interdit commercialement, dépendance Essentia AGPL |
| Runtimes | — | LiteRT/TFLite, ONNX Runtime Mobile | Exécution locale de petits modèles | Ajouteraient une dépendance native et de nouveaux poids sans bénéfice démontré ici |

## 3. Décision

**Aucun modèle ML n'est embarqué dans v0.9.0-alpha01.**

- Aucune dépendance TFLite, LiteRT, ONNX Runtime ou native n'est ajoutée.
- Aucune licence incompatible ou non commerciale n'entre dans le projet.
- L'analyse musicale reste une **estimation DSP probabiliste locale** (niveau B), explicitement
  présentée comme telle : « Analyse DSP probabiliste locale (aucun modèle ML embarqué) ».
- Point d'extension prévu : `AiMusicModel` (dans `core/smart/ArtisticDirector.kt`), disponible mais
  **désactivé** (`available = false`). Une intégration future devra fournir : modèle compact
  (≤ quelques Mo), licence compatible, test sur Pixel 6a (CPU, mémoire, latence), validation à
  l'écoute. L'application fonctionne intégralement sans ce point d'extension.

## 4. Ce qu'apporterait un modèle « léger » réaliste (pour plus tard)

- YAMNet ou EfficientAT pourraient détecter parole/percussions/instruments, mais leur sortie ne
  mesure pas l'émotion ou l'atmosphère musicale ; ce serait un complément d'indices, pas un
  « directeur IA ».
- Un classifieur d'humeur entraîné localement (données libres, licence compatible) serait la seule
  voie crédible ; il demanderait un travail de collecte, d'entraînement et d'évaluation hors
  périmètre de cette version.

## 5. Limites de cette étude

- Travail documentaire : aucune exécution des projets sur Android, aucun benchmark Pixel 6a.
- Les licences évoluent : revérifier les dépôts et les fiches de modèles avant toute intégration.
- La décision n'est pas une condamnation de ces projets : elle reflète le contrat « léger, local,
  licite, utile » fixé par la mission.
