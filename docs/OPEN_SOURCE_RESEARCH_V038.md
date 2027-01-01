# Recherche open source V0.38

Date : 2027-01-01. Recherche refaite avant de figer l'architecture V0.38, en complément de
[OPEN_SOURCE_RESEARCH_V036.md](OPEN_SOURCE_RESEARCH_V036.md). **Aucune dépendance ajoutée** : chaque
candidat est évalué ; les correctifs V0.38 sont internes au graphe DSP existant.

| Projet | Licence | Maintenance (constatée) | Android / hors ligne | CPU / RAM / latence | Taille ajoutée | Intégration | Intérêt pour V0.38 | Décision |
|---|---|---|---|---|---|---|---|---|
| **Oboe** | Apache-2.0 | Active (Google, release 1.11.2, 23/11/2026) | Oui NDK C++, AAudio API 27+, OpenSL ES avant ; hors ligne | I/O basse latence, surcoût faible ; ne traite pas le DSP | ~0,1–0,3 Mo | Remplace AudioTrack, refactor natif | Aucun : le problème V0.38 est DSP (voix/basses, gestes, équilibre), pas la latence d'E/S | Non intégré |
| **Android Audio APIs (AAudio / AudioTrack / AudioPlaybackCapture)** | API Android | Active (Google) | Oui, natif | Déjà utilisées | 0 | Existant | Pas de correctif DSP | Conservé |
| **FFmpeg** | LGPL/GPL selon build | Active | Oui NDK, lourd | Décodage/filtres variables, allocations, latence | 5–20+ Mo | NDK + licence | Décodage déjà couvert par MediaExtractor/MediaCodec ; pas de gain démontré pour le graphe temps réel | Non intégré |
| **libebur128** | MIT | Stable, maintenance ponctuelle | Portable C, hors ligne | Très léger ; mesure LUFS/true-peak | <0,1 Mo | NDK/JNI | Mesure normalisée, pas protection à latence fixe ; notre estimateur 4× est conservé | Non intégré |
| **SpeexDSP** | BSD-3 | Stable 1.2.1, maintenance lente | Oui NDK/port | Préprocesseur léger, orienté parole mono | ~0,2–0,5 Mo | NDK+JNI | AGC/denoise créent pompage et artefacts sur musique stéréo | Non intégré |
| **SoundTouch** | LGPL-2.1 | 2.4.1 (Codeberg), maintenance faible | Oui | Modéré | ~0,2 Mo | NDK | Tempo/hauteur hors besoin | Non intégré |
| **OpenAL Soft** | LGPL-2.0 | Active | Oui natif | Spatialisation 3D complète | ~1 Mo | Remplace le moteur spatial Kotlin | Changement d'identité des 3 modes et des tests A/B ; pas de HRTF sans données | Non intégré |
| **Steam Audio** | Apache-2.0 | Active (Valve, SDK 4.8.1) | Oui NDK, hors ligne | HRTF/occlusion/ray tracing coûteux | Plusieurs Mo | NDK + données HRTF, gros refactor | Surdimensionné pour Pixel 6a ; change complètement le rendu | Non intégré |
| **Resonance Audio** | Apache-2.0 | Maintenance réduite (archive/legacy) | Oui SDK | Ambisonique/HRTF, coût modéré | Plusieurs Mo | NDK | Même limite : refonte du rendu et validation d'écoute impossible ici | Non intégré |
| **libmysofa** | BSD-3 | Stable | Portable C, hors ligne | Lecture SOFA légère ; données 0,5–5 Mo | 0,5–5 Mo | NDK + jeux HRTF | Nécessite convolution/partitionnement et choix HRTF ; pas de validation d'écoute | Non intégré |
| **libspatialaudio** | LGPL-2.1 (ou commercial) | Active (0.4.0 déc. 2025, 0.4.1 juil. 2026, VideoLAN) | Oui C++ hors ligne | Rendu HOA/objets/binaural, CPU modéré à élevé | Plusieurs Mo | Remplace le rendu spatial | Ambitieux mais change l'architecture, les gestes et l'identité des modes ; aucune écoute pour valider | Non intégré |
| **Séparation/analyse musicale Android (ex. modèles ONNX/TFLite, Essentia, aubio)** | Variables (souvent GPL/AGPL ou licences modèles) | Variable | Possible hors ligne | CPU/RAM élevés, latence, modèles | Mo | Modèle + NDK | Aucune preuve d'apport sur appareil ; heuristiques actuelles suffisent pour les seuils de confiance ; risque de fausse « compréhension musicale » | Non intégré |

## Pourquoi aucun ajout de dépendance

1. Les défauts V0.38 confirmés sont des **interactions internes** : métriques trompeuses (ITD, porte,
   activité TP), gestes DREAM trop résiduels, cache de préanalyse `m[4]`, reset de score incomplet.
   Aucune bibliothèque externe ne les corrige.
2. Les moteurs open source de spatialisation (Steam Audio, libspatialaudio, OpenAL Soft) imposeraient
   une refonte du rendu et des trois identités, sans possibilité de validation d'écoute ni de mesure
   Pixel 6a dans cet environnement.
3. Les bibliothèques de mesure (libebur128) ou de parole (SpeexDSP/WebRTC APM) ne remplacent pas le
   couple protection true-peak + look-ahead + absence d'allocation déjà en place.
4. La préanalyse conserve les décodeurs Android natifs ; FFmpeg ajouterait 5–20+ Mo et des questions de
   licence sans bénéfice démontré.

## Limites de cette recherche

- Les maintenances/licences sont un constat indicatif au 2027-01-01 (sources : pages GitHub/éditeurs) ;
  aucune revue juridique n'a été lancée puisqu'aucune intégration n'est retenue.
- Aucune mesure CPU/RAM Android réelle des candidats.
- Cette recherche ne conclut pas à l'inutilité de ces projets pour d'autres usages (Oboe pour la latence
  d'E/S, libebur128 pour la normalisation LUFS, modèles de séparation pour une future version).
