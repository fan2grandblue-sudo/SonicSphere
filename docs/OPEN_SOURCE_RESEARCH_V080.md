# Recherche open source V0.8 — composants étudiés, licences et décision

> Date des vérifications : 27 décembre 2026. Recherche documentaire (dépôts officiels, pages de
> licences, fiches de modèles). **Aucune nouvelle dépendance n'a été intégrée dans
> v0.8.0-alpha01** : le DSP Kotlin existant couvre les besoins de cette alpha et aucun prototype
> n'a pu être mesuré sur appareil. Ce document sert de référence pour les décisions futures.

## 1. Synthèse des décisions

| Composant | Licence du code | Licence des poids / données | Android / ARM64 | Poids / coût | Décision V0.8 |
|---|---|---|---|---|---|
| **LinkSeg-web** | MIT | Poids **CC BY 4.0** (attribution requise) | ONNX Runtime Mobile possible ; **exige un beat tracker en amont** | Modèle ONNX ≈ 1,5 Mo ; proche du temps réel sur mobile (à confirmer) | **Piste future** pour la segmentation ; non intégré (pas de beat tracker ni de ONNX Runtime dans l'app) |
| **YAMNet** | Apache-2.0 (code TF Models) | Poids Apache-2.0 ; **ontologie AudioSet CC BY-SA 4.0** | TFLite/LiteRT possible | ≈ 4,1 Mo, ≈ 12 ms par fenêtre sur Pixel 6 (ordre de grandeur publié) | **Piste future** comme classificateur d'ambiance complémentaire ; **pas** un détecteur de structure |
| **MOSS-Music** | Non vérifiée ici | Non vérifiée | Non embarquable | Modèle 8B (plusieurs Go) | **Écarté** pour mobile ; référence de recherche seulement |
| **Demucs ONNX** | MIT | **Poids non commerciaux** / restrictifs | ONNX possible mais lourd | ≈ 169 Mo ; minutes par morceau sur mobile | **Écarté** (licence des poids + coût) |
| **Charon Audio** | À vérifier | — | Rust/NDK, pas d'intégration Android prête | — | **Écarté** (moteur DSP, pas analyseur ; pas de cible Android) |
| **MWEngine** | MIT | — | Android (NDK/C++) | Moteur audio complet | **Écarté** : moteur DSP, pas analyseur ; remplacer `EngineCore` n'apporte rien sans mesure |
| **TarsosDSP** | GPL-3.0 (à vérifier) | — | Java | Léger | **Écarté** pour compatibilité de licence ; nos mesures couvrent le besoin |
| **Essentia** | **AGPL-3.0** | Modèles séparés (licences diverses, parfois non commerciales) | NDK possible | Bibliothèque + modèles | **Référence de recherche uniquement** ; AGPL incompatible avec une distribution fermée |
| **PANNs (CNN14)** | Apache-2.0 (code) | Poids séparés (souvent CC BY) | LiteRT, lourd | ≈ 162 Mo, GPU conseillé | **Écarté** (taille, redondant avec YAMNet) |
| **BEATs** | Code MIT (à vérifier) | **Licence des poids non vérifiée** | LiteRT possible | Modèle ~90 M paramètres | **Écarté** tant que la licence des poids n'est pas clarifiée |
| **Steam Audio** | Apache-2.0 | — | NDK C/C++, ARM64 OK | Bibliothèque native, HRTF SOFA séparées | **Piste future** : prototype et mesures indispensables avant toute intégration ; v4.8.1 active |
| **libmysofa** | BSD-3-Clause | **Banques HRTF séparées** (ex. MIT KEMAR, Sonarworks, etc.) | C, NDK possible | Léger | **Piste future** ; ne pas confondre licence du lecteur et licence des données HRTF |
| **Oboe** | Apache-2.0 | — | Android natif | Faible surcoût | **Piste future** ; ne remplace pas AudioTrack/Media3 sans prototype démontrant latence/stabilité |
| **libmysofa / Steam Audio / Oboe** | voir ci-dessus | — | — | — | Retenus pour étude future, hors périmètre de cette alpha |
| **SpeexDSP** (étude v0.7.4) | BSD-3 | — | NDK | Léger | Piste future (écho/réverbération), non intégré |

## 2. Détail par composant

### LinkSeg-web — segmentation musicale (piste la plus prometteuse)
- Dépôt : `elicwhite/LinkSeg-web`. Licence du **code : MIT** ; **poids annoncés CC BY 4.0** —
  l'attribution serait obligatoire dans l'application et la documentation.
- Pipeline : le modèle segmente un morceau **à partir d'une grille de temps** ; il nécessite donc
  un détecteur de temps (beat tracker) en amont. Notre analyseur estime un tempo et une confiance
  rythmique (`SignalAnalyzer`), mais ce n'est pas un beat tracker exploitable tel quel.
- Format : export **ONNX** (≈ 1,5 Mo), exécutable via ONNX Runtime Mobile. Latence et mémoire
  annoncées compatibles avec un usage mobile, à re-vérifier sur Pixel 6a.
- Intégration éventuelle : `onnxruntime-android` (Apache-2.0) + beat tracker + attribution
  CC BY 4.0. Ce serait une **aide** à la segmentation, pas une vérité ; la nôtre reste heuristique
  et fonctionne sans modèle.
- Décision : non intégré en v0.8.0-alpha01 ; documenté comme prochaine étape.

### YAMNet — classificateur d'événements sonores
- Dépôt : `tensorflow/models` (`research/audioset/yamnet`). Code **Apache-2.0** ; poids
  **Apache-2.0** ; **ontologie AudioSet en CC BY-SA 4.0** (partage à l'identique des
  annotations).
- Rôle possible : classe d'ambiance (musique, parole, bruit, jeu…) en complément des mesures
  DSP. **Ce n'est pas un système de compréhension de structure musicale** ; ne pas le présenter
  comme tel.
- Coût indicatif : ≈ 4,1 Mo de poids, ≈ 12 ms par fenêtre sur Pixel 6 selon les ordres de
  grandeur publics ; à mesurer. Nécessiterait TFLite/LiteRT (déjà absent du projet).
- Décision : non intégré ; piste d'enrichissement du niveau 2 (éléments) si un besoin réel est
  démontré.

### MOSS-Music
- Dépôt : `OpenMOSS/MOSS-Music`. Référence intéressante pour l'analyse musicale, mais modèle de
  l'ordre de **8 milliards de paramètres** (plusieurs Go) : incompatible avec un traitement
  mobile local temps réel. Licence du code et des poids non vérifiées dans cette étude.
- Décision : **ne pas embarquer** ; aucune dépendance.

### Demucs ONNX
- Dépôt : `HRSadeghi/demucs-onnx`. Code **MIT**, mais **poids sous licence non commerciale /
  restrictive** ; ≈ 169 Mo ; traitement de l'ordre de plusieurs minutes par morceau sur mobile.
- Décision : **écarté** (licence + coût). La séparation de sources n'est pas nécessaire aux
  modes actuels ; Voice Anchor reste une heuristique de bande vocale.

### Charon Audio, MWEngine, TarsosDSP
- `Valkyra-Labs/charon-audio` : bibliothèque Rust/NDK, pas de cible Android prête ; moteur DSP
  et non analyseur.
- `igorski/MWEngine` : moteur audio C++/NDK sous MIT ; remplacer notre graphe Kotlin n'est pas
  justifié sans mesure de latence ou de qualité.
- `JorenSix/TarsosDSP` : bibliothèque Java d'analyse ; licence GPL-3.0 à vérifier, incompatible
  avec une distribution propriétaire ; nos mesures maison couvrent les besoins actuels.
- Décision : **aucune intégration**.

### Essentia
- Dépôt : `MTG/essentia`. **AGPL-3.0** (code) ; modèles et jeux de données sous licences
  distinctes, parfois non commerciales.
- Utile comme **référence de méthodes** (extraction de caractéristiques, segmentation) ; pas
  d'intégration tant que la question AGPL n'est pas résolue.

### PANNs, BEATs
- PANNs (CNN14) : code Apache-2.0, poids séparés ; ≈ 162 Mo, GPU conseillé → écarté (taille,
  doublon avec YAMNet).
- BEATs : code généralement MIT, **licence des poids non vérifiée** → écarté par prudence tant
  que ce point n'est pas clarifié.

### Steam Audio, libmysofa, Oboe (spatialisation et sortie)
- **Steam Audio** `ValveSoftware/steam-audio` : **Apache-2.0**, v4.8.1 active, NDK C/C++ ARM64.
  Apporterait HRTF, occlusion, réverbération par rayons ; nécessite un prototype NDK et des
  mesures avant toute intégration. Les banques HRTF/SOFA utilisées avec lui ont leurs propres
  licences.
- **libmysofa** `hoene/libmysofa` : **BSD-3-Clause**, v1.3.5, lecture de fichiers SOFA. La
  licence du **lecteur** ne couvre pas les **données HRTF** ; toute banque intégrée devrait
  être libre et attribuée.
- **Oboe** `google/oboe` : **Apache-2.0**, v1.11.2. Avantages : faible latence native. Mais
  notre sortie passe par Media3/ExoPlayer et `AudioTrack` ; une migration n'est justifiée que
  par un prototype mesurant latence, stabilité et compatibilité Bluetooth/filaire. Aucun
  prototype réalisable dans cet environnement (pas d'appareil).
- Décision : **aucune migration** en v0.8.0-alpha01 ; pistes conservées pour une version
  ultérieure.

## 3. Conformité et attribution

- Aucune nouvelle dépendance : la liste des licences du projet est inchangée
  (`docs/OPEN_SOURCE_AUDIT.md`).
- Aucun poids de modèle, aucune banque HRTF, aucune donnée sous licence restrictive n'est
  distribué dans l'APK.
- Pour toute future intégration : vérifier séparément licence du code, licence des poids,
  licence des données ; tenir à jour un fichier d'attributions ; refuser AGPL/GPL et les poids
  non commerciaux dans l'APK distribué.
