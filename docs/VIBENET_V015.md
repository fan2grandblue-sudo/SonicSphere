# ÉVALUATION VIBENET — V0.15

## Dépôt, architecture, licence

- Dépôt : `https://github.com/jaeheonshim/vibenet` (clone du 2026-12-27).
- **Licence : GPL-3.0-or-later** (`LICENSE` = GNU GPL v3 ; `pyproject.toml` : `license = "GPL-3.0-or-later"`). Le dépôt contient l'artefact `vibenet/artifacts/efficientnet_model.onnx` (18 526 438 o) sous la même licence de dépôt (aucune licence séparée pour l'artefact).
- Architecture : étudiant **EfficientNet-B0** distillés (entrée mel 16 kHz ; backbone 1280 → LayerNorm → Linear 256 → GELU ; 7 têtes linéaires) entraîné sur FMA avec un enseignant PANNs utilisant les labels Echonest (README, scripts `scripts/train_test_split_distill.py`). 7 sorties : valence, énergie, dansabilité, speechiness (continues) ; acousticness, instrumentalness, liveness (probabilités sigmoïdes).
- Environnement d'exécution : Python + onnxruntime (CPU, 1 thread), librosa/soxr/pydub. Installation dans un venv séparé (`/tmp/vibe-venv`) sans conflit avec Music2Emo.

## Prédictions réellement exécutées (PC)

Mêmes 8 extraits de 10 s que Music2Emo (voir `docs/AI_MUSIC_V015.md`). Script : exécution de `vibenet.core` (reproduite hors dépôt, non copiée dans Sonic Sphere).

| Extrait | valence | energy | danceability | acousticness | instrumentalness | liveness | speechiness |
|---|---|---|---|---|---|---|---|
| clip_0 | 0,276 | 0,208 | 0,644 | 0,604 | 0,786 | 0,112 | 0,063 |
| clip_20 | 0,146 | 0,108 | 0,538 | 0,841 | 0,855 | 0,105 | 0,054 |
| clip_40 | 0,109 | 0,039 | 0,489 | 0,909 | 0,861 | 0,112 | 0,067 |
| clip_60 | 0,113 | 0,075 | 0,558 | 0,845 | 0,865 | 0,104 | 0,062 |
| clip_80 | 0,225 | 0,077 | 0,625 | 0,817 | 0,865 | 0,099 | 0,067 |
| clip_100 | 0,237 | 0,068 | 0,606 | 0,905 | 0,876 | 0,092 | 0,062 |
| clip_120 | 0,121 | 0,072 | 0,495 | 0,872 | 0,862 | 0,112 | 0,061 |
| clip_140 | 0,084 | 0,068 | 0,485 | 0,861 | 0,849 | 0,110 | 0,065 |

Mesures PC : chargement 1,01 s, RSS ~189 Mo après chargement puis ~292–304 Mo ; inférence **0,02 à 0,28 s** par extrait de 10 s (0,02–0,06 s en régime établi), 1 thread ONNX. Taille artefact : **18,53 Mo**.

## Comparaison avec Music2Emo sur le corpus commun (n = 8, un seul morceau)

Music2Emo (valence/arousal 1..9) normalisé en (x−1)/8 ; VibeNet valence 0..1, énergie 0..1.

| Paire | Spearman | Pearson |
|---|---|---|
| Valence Music2Emo ↔ valence VibeNet | −0,167 | −0,432 |
| Arousal Music2Emo ↔ énergie VibeNet | −0,429 | −0,768 |
| Arousal Music2Emo ↔ danceability VibeNet | −0,810 | −0,817 |

Limites : n = 8 extraits d'un même morceau (extraits calmes, énergie VibeNet très basse 0,04–0,21, Music2Emo arousal resserré 3,2–4,5/9). Ces corrélations ne sont **pas** une évaluation de précision et ne se généralisent pas ; elles montrent seulement que les deux modèles ne mesurent pas la même chose et ne sont pas interchangeables. Les métriques publiées des auteurs n'ont pas été reproduites (pas de dataset labellisé ici).

## Décision

- **Ne pas intégrer VibeNet** : code et artefact ONNX sous GPL-3.0-or-later. Copier le code ou l'artefact dans Sonic Sphere (Apache-2.0) imposerait la GPL-3.0 à l'ensemble distribué ; l'analyse de compatibilité est défavorable sans changement de licence du projet.
- **Rôle retenu : référence externe** de comparaison (comme ci-dessus) et inspiration méthodologique (étudiant EfficientNet-B0 ONNX de 18 Mo, pré-traitement mel maison). Aucune distillation depuis VibeNet n'est faite : ses sorties dériveraient d'un modèle GPL et de labels Echonest/FMA de licences hétérogènes.
- Candidat de remplacement : non (licence + désaccord observé avec Music2Emo) ; l'alternative permissive étudiée est CLAP2-M + têtes emotion42 (CC-BY-4.0 / Apache-2.0, voir `docs/AI_MUSIC_V015.md` §5).
