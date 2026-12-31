# Recherche open source V0.34 — modèles et bibliothèques d'analyse musicale

Recherche effectuée avant développement (31 décembre 2026). Critères : licence, maintenance,
compatibilité Android/ARM64, fonctionnement hors ligne, taille des modèles, RAM, CPU, latence,
facilité d'intégration, possibilité de préanalyse. Aucune dépendance ni aucun modèle n'a été
ajouté : la décision est justifiée pour chaque candidat.

| Projet | Licence | Taille / RAM | Android / ARM64 | Hors ligne | Force | Limite pour V0.34 |
|---|---|---|---|---|---|---|
| **YAMNet** (TF Hub / MediaPipe Audio Classifier TFLite) | Apache-2.0 | modèle ~4,1 Mo TFLite ; RAM ~50–100 Mo | TFLite Android oui (ARM64) | oui | 521 classes audio (événements, instruments grossiers) | pas de rôles musicaux (couplet/refrain/drop), classes orientées événements ; bénéfice limité pour le directeur |
| **EfficientAT** (mn04 / mn10, ONNX) | MIT | mn04 4,1 Mo, mn10 19,7 Mo ; RAM ~80–150 Mo | ONNX Runtime Android ARM64 (déjà dans l'app pour CLAP2) | oui | AudioSet fortes performances | classification d'événements sonores, pas de structure musicale ; 2e runtime/modèle à embarquer sans gain mesurable |
| **basic-pitch** (TFLite) | Apache-2.0 | ~204 Ko | TFLite Android | oui | transcription de notes (piano/mélodie) | utile pour partitions/MIDI, pas pour sections/drop ; dépendance additionnelle non justifiée |
| **Essentia** (+ modèles) | AGPL-3.0 (code), modèles CC-BY-NC-SA | plusieurs Mo–dizaines de Mo | Essentia Android existe mais intégration C++ lourde | oui | BPM, tonalité, descripteurs, prédiction de musique | AGPL-3.0 incompatible avec une distribution propriétaire sans ouverture ; modèles non commerciaux → **écarté** |
| **Librosa** | ISC | Python | non (desktop/serveur) | oui | référence d'analyse musicale | impossible sur Android ; utilisé comme référence conceptuelle seulement |
| **MERT** | Apache-2.0 (code), poids CC-BY-NC-4.0 | 95 Mo (base) à 1,26 Go ; RAM > 1 Go | PyTorch mobile lourd, ARM64 possible | oui | représentations musicales de très haut niveau (rôles, instruments) | taille, RAM et licence NC incompatibles avec l'APK ; non mesurable sur Pixel 6a |
| **LAION-CLAP** | CC0 (poids) | 1,86–2,35 Go ; RAM > 2 Go | lourd | oui | audio-texte zéro-shot | trop lourd ; l'app embarque déjà CLAP2-M int8 pour l'émotion (hors V0.34) |
| **MS-CLAP** | MIT / MS-PL (archivé) | 690 Mo–2,3 Go | lourd | oui | audio-texte | archivé, non maintenu, trop lourd |
| **Music2Emo** | MIT (code) + MERT (CC-BY-NC-4.0) | 85,7 Mo | PyTorch | oui | émotion musicale | hérite de MERT NC ; émotion déjà couverte par le modèle existant de l'app |
| **Open-Unmix** (umxhq) | MIT | ~136 Mo ; RAM ~300 Mo | ONNX possible | oui | séparation voix/batterie/basses/autres | poids umxl NC-BY-NC-SA ; bénéfice (séparation réelle) mais coût CPU/RAM et risque de latence ; non intégré en V0.34, piste future |
| **Demucs** | MIT (code), poids licence incertaine | 84 Mo (ONNX 169 Mo) ; RAM ~0,6 Go | très limite sur mobile | oui | séparation 4 tiges de qualité | RAM/CPU incompatibles avec le thread temps réel et le budget Pixel 6a ; poids ambigu |
| **aubio** | GPL-3.0 | léger | NDK | oui | onset, beat, pitch | GPL-3.0 → écarté |
| **BeatNet / madmom / All-in-One / Beat This!** | CC-BY-4.0 / BSD + CC-BY-NC-SA / MIT / MIT | 8–50 Mo | ONNX/TFLite possible | oui | détection de temps/beat | pas nécessaire au directeur V0.34 (pas de grille de beat) ; certains poids NC |

## Conclusion

- **Aucune dépendance ni aucun modèle ajouté en V0.34.** Les heuristiques DSP maison
  (`PcmPreanalyzerV034`, `MusicUnderstandingV034`, `FutureFeatureAnalyzerV034`) couvrent les
  besoins mesurables (sections, montées/drops, contenus grossiers avec confiance/UNKNOWN) pour
  un coût CPU/RAM quasi nul, sans nouvelle licence.
- **Piste future évaluable** : Open-Unmix (umxhq, MIT, ~136 Mo) pour une séparation réelle
  voix/basses en préanalyse fichier, si une mesure démontre un gain pour le directeur et si le
  budget RAM de l'appareil le permet. EfficientAT (MIT, 4,1 Mo) pourrait enrichir les contenus
  (percussions, voix) à faible coût ; aucun des deux n'a été intégré faute de bénéfice mesuré
  dans cette version.
