# COMPARAISON DES MODÈLES IA MUSICALE — V0.16

Recherche : dépôts GitHub et Hugging Face officiels des auteurs ; licences vérifiées séparément pour le code, les poids et les données (voir `docs/AI_LICENSES_V016.md`). Les mesures de latence PC sont indiquées à titre comparatif ; les mesures Android réelles sont dans `docs/TEST_REPORT_V016.md`.

## Tableau comparatif

| Modèle / projet | Capacité réelle | Taille | Licence code | Licence poids | Licence données | Android / format | Latence mesurée | Décision v0.16 |
|---|---|---|---|---|---|---|---|---|
| **CLAP2-M + têtes emotion42** (`laion/clap2-medium-audioxl-s1B`, `laion/clap2m-music-emotion40-arousal-valence`) | Compréhension audio-musicale (embedding 640-d) + 40 émotions, arousal, valence, z-score | **68,6 Mo** (ONNX int8) + **3,9 Mo** (têtes int8) = 72,5 Mo | Apache-2.0 (LAION-AI/clap2) ; open_clip MIT | **Apache-2.0** (encodeur) ; **CC-BY-4.0** (têtes) | LAION-Audio-XL (licences par source, poids publiés Apache-2.0) ; jeu interne LAION 14 972 clips (poids CC-BY-4.0) | ONNX opset 18, ORT Android 1.32.0, arm64-v8a (+x86_64 debug) | PC 4 threads : médiane 244 ms (p95 309 ms). Émulateur x86_64 : médiane 0,97–1,01 s, froid 2,41 s | **MODÈLE PRINCIPAL — intégré et exécuté dans l'app** |
| **YAMNet** (Google) | 521 tags d'événements AudioSet (proxy acoustique, pas d'émotion musicale) | 4,1 Mo TFLite | Apache-2.0 | Apache-2.0 | AudioSet (ontologie CC-BY 4.0) | TFLite 2.16.1 (déjà embarqué) | déjà mesuré (v0.11–v0.15) | **SECONDAIRE — conservé** (couche acoustique existante, inchangée) |
| Music2Emo (AMAAI-Lab) | Émotion (V/A + catégories) via enregistreur MERT + tête | Tête ONNX 4,33 Mo ; **MERT-v1-95M 236 Mo ONNX requis** | MIT | Têtes Apache-2.0 ; **MERT CC-BY-NC-4.0** | MTG-Jamendo, DEAM, PMEmo, EmoMusic (non commercial / recherche) | Tête seule inutilisable sans MERT ; MERT non commercial | PC 1,02–1,35 s/extrait | **Rejeté pour l'embarquement** : dépendance non commerciale + taille + pas de front-end Android |
| VibeNet | Valence, énergie, danceability, acousticness… | 18,5 Mo ONNX | **GPL-3.0-or-later** | GPL-3.0-or-later (artefact du dépôt) | FMA + labels Echonest, enseignant PANNs | ONNX possible, licence incompatible | PC 0,02–0,28 s | **Rejeté** : GPL-3.0 contaminante pour un projet Apache-2.0 |
| EfficientAT (MN10/MN20) | Étiquettes acoustiques (pas d'émotion) | ~24 Mo (mn10 ONNX) | MIT (dépôt) | Checkpoints pré-entraînés : usage commercial accordé par l'auteur | AudioSet | ONNX, pas de TFLite | non mesuré ici | **Non intégré** : capacités acoustiques déjà couvertes par YAMNet/DSP ; reste piste de repli |
| Microsoft CLAP | Embedding audio/texte | lourd | MIT | Poids d'origine : licence à vérifier séparément | — | PyTorch | — | **Non retenu** au profit de LAION CLAP2-M (poids Apache-2.0 explicites) |
| MERT-v1-95M | Représentation musicale | ~95 M params | — (poids seuls) | CC-BY-NC-4.0 | AudioSet, Music4All… | PyTorch/ONNX lourd | PC ~1 s+ | **Non embarqué** (non commercial) |
| Essentia / MTG mood, wav2vec2 moods, AST moods, lvw-musictag, vibe-embed, abook-music-student | Divers (mood, tags) | 9–100+ Mo | AGPL / Apache | souvent non commercial ou dérivé MuQ NC | variables | aucun prêt Android commercial | — | **Écartés** (licences, taille ou qualité insuffisante ; détail v0.13) |

## Pourquoi CLAP2-M + emotion42 et pas un autre

1. **Licences compatibles** avec Sonic Sphere (Apache-2.0) : encodeur Apache-2.0, têtes CC-BY-4.0 (attribution obligatoire, usage commercial et redistribution autorisés), code d'export open_clip MIT. Aucun poids non commercial.
2. **Vraie compréhension musicale** : l'encodeur produit un embedding audio de 640 dimensions à partir de l'audio brut ; les têtes prédisent 40 émotions + arousal + valence + z-score. Ce n'est ni une heuristique DSP, ni une liste de tags d'événements.
3. **Taille compatible mobile** : 72,5 Mo embarqués (int8), ordre de grandeur comparable à l'encodeur MERT seul mais sans dépendance non commerciale.
4. **Qualité vérifiée** : parité int8/fp32 (cos 0,99783 ; 60 clips : cos min 0,99391, MAE V/A 0,048, MAE émotions 0,036) ; parité PC/Android mesurée sur l'émulateur (cos 0,99990, écart V/A < 0,01).
5. **Exécution Android réelle** démontrée sur émulateur API 35 (x86_64) via ONNX Runtime (mmap de l'asset, session `createSession(ByteBuffer, …)`).

## Solution de repli

- Si le modèle est absent, illisible ou en échec répété (3 erreurs consécutives → `reset()` + cooldown 30 s), `MusicAiAnalyzer` expose explicitement l'état (`NO_ENGINE`, `ERROR`, `COOLDOWN`…) et **n'invente aucune émotion** : la direction artistique revient aux hypothèses heuristiques existantes, clairement étiquetées comme non-IA musicale.
- Le repli « IA » disponible sans modèle embarqué est la couche YAMNet existante (tags acoustiques), qui ne prétend pas prédire valence/arousal musicaux.
- Aucun modèle importable par l'utilisateur n'est implémenté en v0.16.

## Limites

- Latences Android mesurées sur **émulateur x86_64** (pas de Pixel 6a / ARM64 réel) ; latence PC sur VM 4 cœurs.
- Les têtes emotion42 sont un modèle de recherche : la confiance affichée n'est pas calibrée.
- YouTube/Musicolet n'ont aucun rapport avec ces modèles.
