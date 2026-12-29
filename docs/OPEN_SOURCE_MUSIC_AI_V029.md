# Audit des modèles open source d'analyse musicale — v0.29

**Avertissement de méthode.** La recherche web n'était pas disponible pendant cette session : cet audit est établi à partir des connaissances du modèle sur les projets cités (état connu à la date de rédaction, 29 décembre 2026). **Les licences, tailles, versions et maintenances doivent être revérifiées** sur les dépôts officiels avant toute intégration (`à vérifier` ci-dessous). Aucun de ces projets n'a été téléchargé, compilé ni mesuré ici. Aucun modèle n'est embarqué dans la v0.29.

## 1. Grille d'évaluation (demandée par la mission)

Structure/sections · changements de section · émotion · instruments · voix · densité · énergie · transitions ; puis : licence · maintenance · Android · hors ligne · taille · RAM · CPU · latence · énergie (consommation) · **gain réel** pour Sonic Sphere.

## 2. Tableau des candidats

Légende : ✔ favorable · ~ moyen / incertain · ✘ défavorable · « à vérifier » = non confirmé ici.

| Projet / modèle | Ce qu'il donne | Licence (à vérifier) | Maintenance (à vérifier) | Android / embarqué | Hors ligne | Taille / RAM / CPU | Latence | Gain réel pour nous |
|---|---|---|---|---|---|---|---|---|
| **Heuristique `MusicIntelligenceV029`** (nous) | sections (7 + instrumental/inconnu), transitions, énergie, densité, voix (indice), tendance | code du projet | — | ✔ Kotlin, 0 détail natif | ✔ | ~0 (tampons préalloués) ; µs/bloc | 64 ms (tick) | **Référence actuelle** : léger, mais pas d'instruments ni d'émotion, libellés approximatifs |
| **Essentia** (+ modèles MSD-MusiCNN, EffNet, Discogs-EffNet, TempoCNN, KeyCNN) | embeddings, genre, humeur (modèles « mood »), instruments (discogs-effnet), tempo, tonalité ; **pas** de sections directement | bibliothèque **AGPLv3** ; modèles souvent **CC BY-NC-SA 4.0** (non commercial) — à vérifier | active (MTG/UPF) | C++/Python, NDK possible ; modèles 5–50 Mo ; portage lourd | ✔ | ~50–300 Mo RAM selon modèle ; CPU plusieurs % d'un cœur par analyse | analyse par blocs, pas temps réel embarqué | ✘ licence NC/AGPL + taille ; ✔ utile en **outil PC hors ligne** pour pré-analyser (si usage non commercial) |
| **All-In-One** (mir-aidj, `allin1`) | **structure musicale** (segments + étiquettes), tempo, beats/downbeats, instruments, mélodie/basse, accords ; app iOS « on-device » | probablement **CC BY-NC-SA 4.0** (poids) — à vérifier | actif (recherche) | PyTorch ; iOS CoreML ; **pas de portage Android connu** | ✔ | centaines de Mo (PyTorch + poids) ; RAM > 1 Go ; CPU élevé | analyse hors ligne (secondes par minute) | ✘ trop lourd / licence NC pour embarqué ; ✔ **le meilleur candidat niveau B sur PC** pour produire des Spatial Scores (structure + instruments) |
| **Beat This!** (CPJKU) | battements et downbeats SOTA | poids souvent **CC BY-NC-SA** ou recherche — à vérifier | récent | PyTorch ; TorchScript/ONNX possible mais non éprouvé Android | ✔ | dizaines de Mo | hors ligne | ~ seulement rythme ; pas de sections |
| **madmom** | beats, downbeats, onset, accords, tonalité (CRNN) | licence académique type BSD modifiée (non commercial ?) — à vérifier | **peu actif** (Python ancien, numpy < 1.24) | ✘ Python/Cython, pas de portage mobile | ✔ | moyen | hors ligne | ✘ |
| **BeatNet** | beats/downbeats temps réel (CRNN + filtre particulaire) | à vérifier | recherche | Python ; portage difficile | ✔ | petit modèle | temps réel (PC) | ✘ |
| **Demucs v4** (`htdemucs`) | séparation 4–6 pistes (voix, basse, batterie, autres) | **MIT** | actif (Meta) | PyTorch ; lourd ; pas d'usage temps réel mobile | ✔ | ~80 M paramètres ; > 300 Mo ; RAM > 1 Go ; CPU très élevé | hors ligne | ✘ trop lourd ; ✔ en PC pour fabriquer des vérités de séparation |
| **Spleeter** (Deezer) | séparation 2/4/5 pistes | **MIT** | **arrêté** (2022–2023) | TensorFlow ; APK > 100 Mo ; obsolète | ✔ | moyens | hors ligne | ✘ |
| **Open-Unmix** | séparation 3–4 pistes (UMX-L) | **MIT** | ralenti | PyTorch, export ONNX possible | ✔ | ~10–30 M paramètres | hors ligne | ~ séparation ; pas de structure |
| **YAMNet** | 521 classes AudioSet (sons, pas structure ni humeur musicale) | **Apache-2.0** | stable | **TFLite**, ~3,7 Mo | ✔ | petit, RAM faible | temps réel | ~ détection d'événements sonores (applaudissements, foule) ; **déjà présent dans l'app** pour l'atmosphère ; pas de gain pour les sections |
| **Silero VAD** | activité vocale (voix parlée/chants ?) | **MIT** | actif | ONNX/TFLite, < 2 Mo | ✔ | très petit, temps réel | ms | ✔ **candidat léger et permissif** pour renforcer l'indice « voix » (niveau B ou A) ; à vérifier sur voix chantée |
| **basic-pitch** (Spotify) | transcription de notes (mélodie, basse) ; événements de notes | **Apache-2.0** | actif | TFLite/ONNX, quelques Mo | ✔ | petit/moyen | quasi temps réel | ✔ candidat permissif pour « densité mélodique » / présence de basse ; pas de sections |
| **PANNs** (CNN14 etc.) | étiquetage audio, embeddings | code **Apache-2.0**, poids à vérifier | actif | lourd (CNN14 ~80 M) | ✔ | 300 Mo | hors ligne | ✘ |
| **librosa** | outils d'analyse (STFT, chroma, tempo, **nouveauté de Foote**, auto-similarité) | **ISC** | actif | ✘ Python seulement | ✔ | dépend de numpy/scipy | hors ligne | ✔ **outil de référence PC** pour segments/transitions ; pas embarquable |
| **aubio** | onset, pitch, tempo | **GPL-3.0** | ralenti | C, cross-compilable | ✔ | petit | temps réel | ✘ GPL (contamination) |
| **Spleeter/Demucs like « 6-stem »** | voix/instruments | — | — | — | — | — | — | — |
| **Modèles d'émotion musicale** (ex. CNN sur spectrogrammes, MTG-Jamendo mood/theme) | humeur, thème | souvent **CC BY-NC-SA** ou recherche — à vérifier | variable | variables | ✔ | variables | hors ligne | ✘ pour embarqué ; ~ en PC |

## 3. Ce qui n'existe pas (ou mal)

- **Aucune bibliothèque légère, permissive, prête à l'emploi pour la détection de « drop », de « break » ou de sections en temps réel sur téléphone** : les modèles de structure (All-In-One, approches auto-similaires) sont lourds et hors ligne ; les modèles légers permissifs (YAMNet, Silero VAD, basic-pitch) ne donnent pas de structure.
- **Aucune détection de « transition » sémantique** (build-up, release, drop) clé en main : la littérature passe par la nouveauté de Foote / auto-similarité (librosa) ou des annotateurs manuels (Harmonix Set, SALAMI, Billboard) pour entraîner un modèle — datasets à licence de recherche.
- **Émotion** : modèles de recherche, souvent non commerciaux, et peu fiables pour guider un directeur sans écoute.

## 4. Recommandations

1. **Garder le niveau A heuristique** comme cœur temps réel (0 réseau, 0 modèle, coût négligeable, aucune licence tierce).
2. **Niveau B — outil PC hors ligne (pas l'application)** : All-In-One (structure + instruments) et/ou librosa (nouveauté de Foote) pour produire des **Spatial Scores** `SSSCORE 1` importables ; usage à vérifier selon la licence (probablement non commercial) ; format déjà prêt (`SpatialScoreV029`).
3. **Niveau B — embarqué, uniquement si vérifié** : Silero VAD (MIT) pour l'indice voix ; basic-pitch (Apache-2.0) pour la densité mélodique/basse. Aucun n'apporte la structure.
4. **Ne pas embarquer** Essentia, All-In-One, Demucs, Spleeter, PANNs, madmom, aubio : licence (AGPL/NC/GPL), taille, maintenance ou absence de portage Android.
5. **Émotion** : ne pas intégrer de modèle ; l'émotion perçue reste déduite d'indices acoustiques simples (énergie, densité, tension) — et non d'une étiquette « triste/joyeux » non vérifiée à l'écoute.

## 5. Limites de cet audit

- Sources non revérifiées en ligne (outils de recherche indisponibles) : licences, tailles, dates et activités sont **à vérifier** avant réutilisation.
- Aucun modèle n'a été exécuté ni mesuré (pas de RAM/CPU/latence réels).
- Les « gains réels » sont des appréciations, pas des mesures.
