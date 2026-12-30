# Recherche open source — spatialisation, protection audio et analyse (v0.31)

Date : 30 décembre 2026. **La recherche web en ligne était indisponible lors de cette session** (outil de recherche en erreur). Les licences et statuts ci-dessous reposent sur la connaissance documentaire générale de ces projets à cette date ; **ils n'ont pas été revérifiés en ligne aujourd'hui** et doivent être confirmés sur les dépôts officiels avant toute intégration. Aucune bibliothèque n'a été ajoutée en v0.31 : le bilan mesuré ne justifiait pas de dépendance lourde.

## Tableau comparatif

| Projet | Rôle | Licence (à revérifier en ligne) | Android | Intégration Sonic Sphere | CPU / mémoire | Latence | Risque audio | Coût d'intégration | Décision v0.31 |
|---|---|---|---|---|---|---|---|---|---|
| **OpenAL Soft** | Moteur 3D spatial, HRTF, EFX, réverbération | LGPL-2.0-or-later (builds alternatifs GPL-2.0) | Possible via NDK, pas d'API Java officielle | Faible pour du **traitement de flux musical** : conçu pour voix/sources 3D individuelles, pas pour spatialiser un mix stéréo déjà mêlé ; nécessiterait JNI, gestion de buffers | C++ lourd, dizaines de Mo de lib, HRTF + réverb | Tampon audio Oboe/OpenSL, latence maîtrisable mais surcoût de buffer | Réverbération/HRTF non maîtrisée sur mix complet, risque de dégradation et de « fake 8D » | Élevé (JNI, build CMake, licence LGPL, ABI arm64) | **Non intégré** : notre `BinauralExpansionUnitV031` reproduit ce qui est utile ici (ILD/ITD/ombre/absorption) sans dépendance ni latence ajoutée |
| **Google Oboe** | API audio bas niveau Android (AAudio/OpenSL ES) | Apache-2.0 | Oui, officiel Android (API 16+) | Le projet possède déjà son chemin audio Android ; Oboe améliorerait la latence du flux de sortie, pas le DSP musical | C++ léger (~quelques centaines de Ko) | Faible latence (AAudio), mais le moteur Kotlin doit rester en aval | Faible sur le DSP ; changement de plomberie audio à haut risque | Moyen à élevé (NDK, refonte du flux, tests appareil) | **Non intégré** : aucun gain mesurable démontré sans appareil physique ; le budget de latence n'a pas été mesuré sur Pixel 6a |
| **RNNoise** | Réduction de bruit / suivi vocal par réseau récurrent | BSD-3-Clause | Oui (C porté NDK, JNI ou binding) | Utile surtout pour la **prise de voix**, pas pour la musique mêlée ; ne sépare pas la voix du mix | Très léger (~100 Ko, quelques % CPU) | 10–20 ms par trame | Détruit les transitoires musicaux si appliqué à un mix ; risque de pompage | Moyen | **Non intégré** : n'isole pas la voix d'un mix musical ; la protection V031 reste conservatrice par bandes |
| **Demucs** | Séparation de sources par réseau profond | MIT (code) ; **poids à licence séparée**, souvent recherche/CC | Possible avec PyTorch Mobile/ONNX, mais lourd | Séparation réelle voix/basses/autres hors ligne ou en temps réel | Très lourd (centaines de Mo, CPU/GPU) ; sur mobile, latence et batterie rédhibitoires | Plusieurs secondes hors ligne, incompatible temps réel | Artefacts de séparation, latence, chauffe | Très élevé | **Non intégré** ; toute séparation de sources reste hors du périmètre et n'est pas revendiquée |
| **Spleeter / Open-Unmix** | Séparation de sources | MIT (Spleeter) ; MIT (Open-Unmix code, poids à vérifier) | Difficile sur appareil (TensorFlow/ONNX lourds) | Mêmes limites que Demucs | Lourds | Latence et charge élevées | Artefacts | Élevé | **Non intégré** |
| **WebRTC AEC/AGC/NS** | Traitement vocal temps réel | BSD-3-Clause (WebRTC) | Oui via NDK | Conçu pour la voix parlée, pas la musique ; AGC dégrade la dynamique musicale | Moyen | Faible | AGC/NS nuisibles à la musique | Moyen | **Non intégré** |
| **Rubber Band / SoundTouch** | Time-stretch, pitch-shift | GPL-2.0 (Rubber Band) ; LGPL-2.1 (SoundTouch) | Possible NDK | Hors sujet pour la spatialisation | Moyen | Faible | Artefacts si utilisé hors pitch | Moyen | **Non intégré** |
| **Essentia / BTrack / aubio** | Analyse musicale (tempo, tonalité, sections, onsets) | AGPL-3.0 (Essentia) ; GPL-3.0 (BTrack) ; GPL-3.0 (aubio) | Essentia possible mais lourd ; BTrack/aubio C/C++ portables | Nos heuristiques `MusicAnalysisEngineV030` sont déjà locales, testées, sans GPL | Moyen | Faible | Faible à moyen | Moyen à élevé (licences copyleft) | **Non intégré** : licence copyleft et aucun bénéfice mesurable identifié sur nos tests |
| **TensorFlow Lite / YAMNet / CLAP** | Classification audio/émotion | Apache-2.0 (TFLite) ; licences modèles séparées | Oui (déjà étudié en v0.30, aucun modèle embarqué) | Coût mémoire et taille APK élevés ; dégradation possible sur téléphone moyen | Élevé | Moyen | Faux labels si confiance non calibrée | Élevé | **Non intégré** (décision v0.30 conservée) |

## Pourquoi aucune dépendance ajoutée

- **Spatialisation** : les limites mesurées de V030 venaient de **constantes internes** (`PAN_BED`, `PAN_LIMIT`, ITD max, plafonds du directeur), pas d'un manque d'algorithme. Étendre notre unité paramétrique existante a produit un gain mesurable (rapport oreille opposée/oreille proche ×22 sur sinus 440 Hz, ITD 0→650 µs) sans ajouter un octet ni une latence.
- **Protection voix/basses** : le besoin est un **garde-fou hiérarchique et transparent**, pas une séparation de sources. RNNoise/WebRTC sont pensés pour la parole ; Demucs/Spleeter ajouteraient des centaines de Mo et une latence incompatible.
- **Analyse musicale** : `MusicAnalysisEngineV030` est déjà embarqué, testé (702 tests V030) et suffisant ; les projets plus riches sont copyleft ou lourds.
- **Latence et CPU** : aucune mesure sur Pixel 6a n'est disponible ; ajouter une bibliothèque C++/JNI sans appareil de validation aurait augmenté le risque sans preuve de bénéfice.

## Éléments qui pourraient être réévalués plus tard

1. **Oboe** : uniquement si des mesures de latence sur appareil montrent un problème de sortie audio (hors périmètre DSP V031).
2. **BTrack** ou un détecteur d'onsets C léger : seulement si la licence GPL est acceptable pour le projet et si les sections/transitions s'améliorent sur les références commerciales.
3. **HRTF mesurée** (jeu de filtres libres type MIT KEMAR / SOFA) : nécessiterait une convolution par FFT et une validation à l'écoute ; notre modèle paramétrique reste volontairement « HRTF-lite » et ne revendique pas un avant/arrière réel.
4. **Séparation de sources embarquée** : aucun modèle ne tient aujourd'hui le budget temps réel/mémoire d'un Pixel 6a sans validation matérielle.

**Statut honnête** : recherche documentaire non revérifiée en ligne le 30 décembre 2026 ; intégration = aucune. Voir [LIMITS_V031.md](LIMITS_V031.md).
