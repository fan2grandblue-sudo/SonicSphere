# Inventaire open source et licences — v0.19.0-alpha01

Vérification effectuée le **28 décembre 2026** sur les pages officielles (dépôts GitHub, cartes Hugging Face, pages de licences). Règle : la licence du code ne couvre jamais les poids, les données ni les fichiers audio. **Aucun code, modèle ou fichier audio de tiers n'a été ajouté en v0.19.** Les modèles déjà embarqués (CLAP2-M, emotion42, YAMNet) et leurs licences sont inchangés (voir `docs/AI_LICENSES_V016.md`, `NOTICE`).

## 1. Analyse et compréhension musicale

| Ressource | Existe / activité | Licence code | Licence poids | Données / audio | Restrictions | Android / coût | Décision v0.19 |
|---|---|---|---|---|---|---|---|
| [OpenMOSS/MOSS-Music](https://github.com/OpenMOSS/MOSS-Music) | Oui ; MAJ 3–14 déc. 2026 | **Absente / inconnue** (pas de fichier LICENSE ; issue #8 ouverte) | Apache-2.0 (MOSS-Music-8B/9B Instruct/Thinking) | Jeu d'entraînement non publié ; question de licence d'annotation ouverte (#10) | Droit du code et des données incertain | GPU Linux, ~17 Gio BF16 ; pas d'Android hors ligne | **Rejeté** : taille, licence code/données incertaine. |
| [LAION-AI/CLAP](https://github.com/LAION-AI/CLAP) | Oui ; code MAJ 15 mai 2025 | CC0-1.0 | CC0-1.0 (dépôt canonique) / Apache-2.0 selon carte HF | LAION-Audio-630K : recherche seule, licences par clip dont NC | Corpus recherche seule, usage commercial non résolu | ONNX ~0,6 Go CPU ; pas de natif Android | **Non intégré ici** ; Sonic Sphere garde son CLAP2-M int8 déjà embarqué (72 Mo, licence vérifiée v0.16). |
| [MTG/essentia](https://github.com/MTG/essentia) | Oui ; MAJ 18 nov. 2026 | **AGPL-3.0** | Modèles **CC BY-NC-SA 4.0** ou licence propriétaire | — | AGPL + NC-SA | Android possible, léger | **Rejeté** : AGPL incompatibile avec Apache-2.0 sans obfuscation de l'app ; modèles NC. |
| [mtg-upf/omar-rq-base-freesound-small](https://huggingface.co/mtg-upf/omar-rq-base-freesound-small) | Oui ; HF 3 sept. 2025, code 7 avr. 2026 | AGPL-3.0 ([MTG/omar-rq](https://github.com/MTG/omar-rq)) | **CC BY-NC-SA 4.0** | Freesound : licence de redistribution non précisée | AGPL + NC-SA | 86 M paramètres, ~0,35 Go fp32 ; pas d'Android | **Rejeté** : AGPL/NC et provenance audio incertaine. |
| [microsoft/fadtk](https://github.com/microsoft/fadtk) | Oui ; v1.1.0 mai 2025, MAJ août 2025 | MIT | Pas de poids propres ; MERT optionnel **CC BY-NC 4.0** | CSV seulement, aucun audio | Poids optionnels NC | Python/PyTorch, pas d'Android | **Rejeté pour l'app** : outil d'évaluation, pas de modèle Android ; MERT NC. |
| [Stability-AI/stable-audio-metrics](https://github.com/Stability-AI/stable-audio-metrics) | Oui ; MAJ 22 déc. 2026 | MIT | OpenL3 CC BY 4.0, PaSST Apache-2.0, CLAP-LAION CC0 (corpus recherche seule) | Aucun audio | Conditions tierces ; GPU only | GPU, pas d'Android | **Rejeté pour l'app** : banc d'évaluation GPU, pas un composant temps réel. |

## 2. Synthèse et moteurs audio

| Ressource | Existe / activité | Licence code / poids | Android / coût | Décision v0.19 |
|---|---|---|---|---|
| [robertolupi/deep-cuts](https://github.com/robertolupi/deep-cuts) | Oui ; v0.1.8 juin 2026 | **AGPL-3.0** ; têtes Essentia **CC BY-NC-ND/SA** ; Qwen2-Audio séparé | Desktop Tauri, pas Android ; ~0,7 Go+ | **Rejeté** : AGPL, modèles NC. |
| [philburk/ksyn](https://github.com/philburk/ksyn) | Oui ; MAJ 27 déc. 2026 | Apache-2.0, pas de poids | Bibliothèque Kotlin pure, Android minSdk 24, temps réel | **Non intégré** (synthèse existante suffisante) ; étude future possible. |
| [igorski/MWEngine](https://github.com/igorski/MWEngine) | Oui ; MAJ mars 2026, tag 2.0 | MIT, pas de poids | C++/JNI Android, OpenSL/AAudio | **Non intégré** : aucun besoin, notre moteur Kotlin reste la référence. |
| [NadeemIqbal/soundscape](https://github.com/NadeemIqbal/soundscape) | Oui ; v0.4.0 mai 2026 | Apache-2.0 ; pas de modèle embarqué | KMP Android, Media3 ; module desktop Whisper séparé ; avertissement FFmpeg GPL sur un module desktop | **Non intégré** : recoupe le lecteur/Media3 déjà présent. |

## 3. Bibliothèques sonores

| Ressource | Existe / activité | Licence des sons | Licence du code / plateforme | Redistribution dans l'APK ? | Décision v0.19 |
|---|---|---|---|---|---|
| [Robj1925/free-sfx-library](https://github.com/Robj1925/free-sfx-library) | Oui ; créé nov. 2026, MAJ 7 déc. 2026 | CC0-1.0 / domaine public / Unlicense (7 863 fichiers, ~2,07 Go) | Racine CC0-1.0 ; scripts non nommés explicitement | Oui, sans attribution obligatoire | **Non intégré** : volume et traçabilité par fichier hétérogènes ; préféré 100 % procédural. |
| [Lots of Sounds](https://www.lotsofsounds.com/sounds) | Actif déc. 2026 ; ~19 000 sons MP3 | **CC0-1.0** (usage commercial et redistribution autorisés, attribution non requise) | Site/API/outils : **pas CC0**, sujets aux CGU ; exemples API MIT séparés | Oui pour les sons uniquement | **Non intégré** : téléchargement authentifié, pas de gain jugé nécessaire face aux sons procéduraux. |
| [Barty-Bart/motion-graphics](https://github.com/Barty-Bart/motion-graphics) | Oui ; MAJ 13 oct. 2026 | 109 fichiers OGG **CC0-1.0** ; **Mixkit exclu** (redistribution autonome interdite, téléchargement runtime seulement) | MIT | Oui pour les 109 CC0 seulement | **Non intégré** : aurait exigé un suivi fin des exclusions Mixkit ; aucun besoin. |

### Sources complémentaires examinées (non intégrées)

| Ressource | Licence audio | Intérêt | Décision |
|---|---|---|---|
| [romainsimon/uisfx](https://github.com/romainsimon/uisfx) | CC0-1.0 (936 sons procéduraux, OGG/MP3, MAJ juil. 2026) ; code MIT | Sons UI/textures prêts | Non intégré : nos 12 textures + 10 événements procéduraux suffisent. |
| [rudqlsdla/foleykit](https://github.com/rudqlsdla/foleykit) | CC0-1.0 (sons générés, WAV, MAJ déc. 2026) ; code MIT | Génération d'ambiances | Non intégré : aucun fichier binaire à embarquer. |
| [Leminno-org/ambient-sounds-library](https://github.com/Leminno-org/ambient-sounds-library) | CC0-1.0 pour les WAV générés (aperçu v0.4.0, oct. 2026) | Nappes ambiantes 48 kHz | Non intégré : statut « preview », licence du générateur absente. |
| [laion/clap2m-music-emotion40-arousal-valence](https://huggingface.co/laion/clap2m-music-emotion40-arousal-valence) | Poids **CC-BY-4.0**, attribution requise | Déjà embarqué v0.16 (3,88 Mo) | **Conservé** ; attribution dans `NOTICE` et `assets/models/NOTICE.txt`. |

## 4. Décision globale

- **Aucun fichier audio tiers**, **aucun modèle supplémentaire**, **aucune dépendance** ajoutés.
- Toutes les textures et tous les événements v0.19 sont **synthétisés originalement** en Kotlin (Apache-2.0, Sonic Sphere) : droits vérifiés, taille APK quasi inchangée, fonctionnement hors ligne, aucun téléchargement en arrière-plan.
- Les projets AGPL/GPL, non commerciaux (NC/ND) ou à licence de code/données incertaine sont écartés. Les ressources CC0 utiles restent documentées pour une intégration future si un besoin sonore précis apparaît.
