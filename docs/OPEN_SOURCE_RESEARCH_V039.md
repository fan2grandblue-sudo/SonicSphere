# Recherche open source V0.39

Date : 2027-01-01. Recherche refaite avant de figer V0.39, en complément de
[OPEN_SOURCE_RESEARCH_V038.md](OPEN_SOURCE_RESEARCH_V038.md) et
[OPEN_SOURCE_RESEARCH_V036.md](OPEN_SOURCE_RESEARCH_V036.md). **Aucune dépendance ajoutée** : les
corrections V0.39 sont internes (split JIT sans changement DSP, τ de balance conditionnel, reset
d'accent, outillage de mesure).

| Projet | Licence | Maintenance (constatée au 2027-01-01) | Android / hors ligne | CPU / RAM / latence | Taille ajoutée | Intégration | Intérêt pour V0.39 | Décision |
|---|---|---|---|---|---|---|---|---|
| **Oboe** | Apache-2.0 | Active (Google, 1.11.x) | Oui NDK C++, AAudio API 27+, OpenSL ES avant ; hors ligne | I/O basse latence, surcoût faible ; ne traite pas le DSP | ~0,1–0,3 Mo | Remplace AudioTrack, refactor natif | Aucun : la régression V0.38 est un seuil JIT HotSpot interne, pas l'I/O ; non testable sur Pixel ici | Non intégré |
| **Android Audio APIs (AAudio / AudioTrack / AudioPlaybackCapture)** | API Android | Active | Oui, natif | Déjà utilisées | 0 | Existant | Pas de correctif DSP ; validation appareil impossible ici | Conservé |
| **FFmpeg** | LGPL/GPL selon build | Active | Oui NDK, lourd | Décodage/filtres variables, allocations, latence | 5–20+ Mo | NDK + licence | Décodeurs Android déjà en place ; aucun gain démontré pour le graphe temps réel | Non intégré |
| **libebur128** | MIT | Stable, maintenance ponctuelle | Portable C, hors ligne | Très léger ; mesure LUFS/true-peak | <0,1 Mo | NDK/JNI | Mesure normalisée utile pour un futur banc, ne remplace pas la garde à latence fixe ; V0.39 mesure THD/IMD et compare 4× à 16× hors ligne | Non intégré |
| **SpeexDSP** | BSD-3 | Stable 1.2.1, maintenance lente | Oui NDK/port | Préprocesseur léger, parole mono | ~0,2–0,5 Mo | NDK+JNI | AGC/denoise créent pompage et artefacts sur musique stéréo ; V0.39 cherche à ne pas ajouter de modulation voix | Non intégré |
| **SoundTouch** | LGPL-2.1 | 2.4.1 (Codeberg), maintenance faible | Oui | Modéré | ~0,2 Mo | NDK | Tempo/hauteur hors besoin | Non intégré |
| **OpenAL Soft** | LGPL-2.0 | Active | Oui natif | Spatialisation 3D complète | ~1 Mo | Remplace le moteur spatial Kotlin | Change l'identité des 3 modes et les tests A/B ; pas de HRTF sans données | Non intégré |
| **Steam Audio** | Apache-2.0 | Active (Valve) | Oui NDK, hors ligne | HRTF/occlusion/ray tracing coûteux | Plusieurs Mo | NDK + données HRTF, gros refactor | Surdimensionné pour Pixel 6a ; change complètement le rendu ; aucune écoute pour valider | Non intégré |
| **Resonance Audio** | Apache-2.0 | Maintenance réduite (legacy) | Oui SDK | Ambisonique/HRTF, coût modéré | Plusieurs Mo | NDK | Refonte du rendu et validation d'écoute impossible ici | Non intégré |
| **libmysofa** | BSD-3 | Stable | Portable C, hors ligne | Lecture SOFA légère ; données 0,5–5 Mo | 0,5–5 Mo | NDK + jeux HRTF | Nécessite convolution/partitionnement et choix HRTF ; pas de validation d'écoute | Non intégré |
| **libspatialaudio** | LGPL-2.1 (ou commercial) | Active (VideoLAN, 0.4.x) | Oui C++ hors ligne | Rendu HOA/objets/binaural, CPU modéré à élevé | Plusieurs Mo | Remplace le rendu spatial | Change l'architecture, les gestes et l'identité des modes ; aucune écoute | Non intégré |
| **Séparation/analyse musicale Android (ONNX/TFLite, Essentia, aubio, Demucs…)*** | Variables (GPL/AGPL ou licences modèles) | Variable | Possible hors ligne | CPU/RAM élevés, latence, modèles | Mo | Modèle + NDK | Aucune preuve d'apport sur appareil ; V0.39 documente que la séparation de sources n'existe pas (simple split 200 Hz) ; risque de fausse « compréhension musicale » | Non intégré |

\* Exemples de familles : aucune évaluation de licence modèle n'a été lancée puisqu'aucune intégration
n'est retenue.

## Pourquoi aucun ajout de dépendance en V0.39

1. **Régression CPU V0.38** : cause interne prouvée (méthode > 8 000 bytecodes, JIT HotSpot) ; le split
   interne corrige sans bibliothèque. Oboe/FFmpeg ne touchent pas ce mécanisme.
2. **Voix/basses** : le besoin restant est une meilleure séparation de sources ou une écoute réelle,
   pas un AGC générique (SpeexDSP aggraverait le pompage). Aucune preuve d'apport mesurable ici.
3. **Protection / mesure** : libebur128 ou FFmpeg n'ajouteraient pas de sécurité à latence fixe ;
   l'estimation true peak 4× reste documentée avec ses limites (sous-estimation ≤ 0,072 dB à 17 kHz).
4. **Spatialisation** : les progrès V0.38 sont conservés à l'identique ; changer de moteur (OpenAL Soft,
   Steam Audio, libspatialaudio, Resonance Audio) imposerait une refonte et une validation d'écoute
   indisponibles.
5. **Préanalyse** : les décodeurs Android natifs restent la référence ; FFmpeg ajouterait 5–20+ Mo et
   des questions de licence sans bénéfice démontré.

## Limites de cette recherche

- Constat indicatif de maintenance/licence au 2027-01-01 (pages projets/éditeurs) ; aucune revue
  juridique puisqu'aucune intégration n'est retenue.
- Aucune mesure CPU/RAM Android réelle de ces candidats.
- Cette recherche ne conclut pas à l'inutilité de ces projets pour d'autres usages (Oboe pour la
  latence d'E/S, libebur128 pour la normalisation LUFS, modèles de séparation pour une future version).
