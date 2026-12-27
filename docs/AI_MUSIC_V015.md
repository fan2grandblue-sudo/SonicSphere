# IA MUSICALE V0.15 — MUSIC2EMO : ÉTUDE, INFÉRENCE RÉELLE, ONNX, LICENCES

## 1. Dépôt et architecture étudiés

- Dépôt : `https://github.com/AMAAI-Lab/Music2Emotion` (clone du 2026-12-27, commit `c5f7984f78d9928b841f25bd05a47377c12c58ca`). Licence du code : **MIT** (`LICENSE`).
- Poids Hugging Face : `amaai-lab/music2emo` (révision `b036e59471583c3d5b30c69e63e8c7323cc36c4a`, licence déclarée **Apache-2.0**) : 4 checkpoints `*_all.ckpt` (~12,9 Mo chacun ; `J_all.ckpt` = 12 958 092 o) et 4 `*_best.ckpt`. Le checkpoint contient bien le `state_dict` du tête + états d'optimiseur Lightning ; la tête seule = **1 072 282 paramètres** (~4,3 Mo fp32).
- Chaîne d'inférence (`music2emo.py`, classe `Music2emo`) :
  1. Audio → mono 24 kHz, découpage en segments de 30 s (`is_split=True`).
  2. **MERT-v1-95M** (`m-a-p/MERT-v1-95M`, révision `12af15fef9d0ac838c3f475bfbbf26d2060dd4f5`, téléchargé ~361 Mo) : moyenne temporelle des états cachés des couches 6 et 7 (indices 6 et 7 après l'embedding) → vecteur 1536-d par segment, moyenne sur les segments.
  3. **BTC-ISMIR19** (`btc_model_large_voca.pt`, 12 229 576 o, 3 036 842 paramètres, dépôt `jayg996/BTC-ISMIR19` **MIT**) : reconnaissance d'accords sur features CQT 144 bins (24 bins/octave, 22 050 Hz) → suite d'accords (classes 170).
  4. Accords → MIDI (pretty_midi) → tonalité via **music21** (`analyze('key')`) ; normalisation des accords dans la tonalité ; tokenisation racine (0..13) / attribut (0..13), **longueur fixe 100** (troncature/complétion), tonalité scalaire.
  5. Tête `FeedforwardModelMTAttnCK` : projection des embeddings d'accords + TransformerEncoder 2 couches (d_model 8, 8 têtes) → jeton CLS ; concaténation `[MERT 1536 | CLS 12 | tonalité 1]` → MLP 512 → branches classification (56 humeurs Jamendo) et régression (valence, arousal bruts normalisés ensuite sur 1..9).
  6. Sortie : valence 1..9, arousal 1..9, tags d'humeur au-dessus d'un seuil 0.5.

## 2. Licences (vérifiées séparément)

| Élément | Licence | Preuve | Utilisable dans l'APK Apache-2.0 ? |
|---|---|---|---|
| Code Music2Emotion | MIT | `LICENSE` du dépôt GitHub | Oui (attribution) |
| Poids de la tête Music2Emo (`saved_models/*.ckpt`) | Apache-2.0 | carte HF `amaai-lab/music2emo` ; `LICENSE-MUSIC2EMO.txt` (texte Apache-2.0) | **Oui** |
| Checkpoint BTC + code BTC-ISMIR19 | MIT (code) ; checkpoint distribué dans le dépôt Apache-2.0 Music2Emo | API GitHub `jayg996/BTC-ISMIR19` = MIT | Oui (attribution) |
| **MERT-v1-95M (poids)** | **CC-BY-NC-4.0** | carte HF `m-a-p/MERT-v1-95M` (`license: cc-by-nc-4.0`) ; `LICENSE-MERT.txt` = CC BY-NC 4.0 ; le bundle tiers `mementoor/music2emo-inference-assets` confirme que la restriction s'applique aux poids élagués (œuvre dérivée) | **NON — non commercial uniquement** |
| Datasets d'entraînement (MTG-Jamendo, DEAM, PMEmo, EmoMusic) | annotations recherche / non commerciales (Jamendo : CC BY-NC-SA) | README du dépôt | Non redistribués ; le checkpoint publié sous Apache-2.0 par les auteurs reste utilisable tel quel, sans réentraînement sur ces données |
| Dépendances | librosa ISC, music21 BSD-3, mir_eval MIT, pretty_midi MIT, chordparser MIT, transformers Apache-2.0, PyTorch BSD-3, onnxruntime MIT, gradio Apache-2.0 | métadonnées PyPI / dépôts | Oui pour le code ; l'inférence Python n'est pas embarquée dans l'APK |

**Blocage juridique précis** : l'application Sonic Sphere est distribuée sous Apache-2.0 (qui autorise l'usage commercial). MERT-v1-95M est sous CC-BY-NC-4.0 : ses poids (et toute version dérivée, y compris quantifiée/ONNX) ne peuvent pas être embarqués dans l'APK. La consigne « pas de modèle non commercial embarqué » s'applique. La tête Music2Emo (Apache-2.0) et BTC (MIT) sont, eux, embarquables.

## 3. Inférence réellement exécutée (PC)

Environnement : VM cloud Linux 4 vCPU, Python 3.12, venv isolé `/tmp/m2e-venv` : torch 2.3.1+cpu, torchaudio 2.3.1+cpu, transformers 4.44.0, librosa 0.10.2.post1, music21 9.3.0, mir_eval 0.7 (commit 1fed532), pretty_midi 0.2.10, chordparser 0.4.2, hydra-core 1.3.2, omegaconf 2.3.0, pytorch_lightning 2.4.0, gradio 5.15.0. (torch 2.16/torchaudio 2.11 a d'abord échoué faute de bibliothèques FFmpeg partagées pour TorchCodec ; retour à 2.3.1+cpu, chargement WAV/MP3 OK.)

Corpus : 8 extraits de 10 s prélevés toutes les 20 s dans `inference/input/test.mp3` du dépôt (204,85 s, mono 24 kHz). Script : `training/music2emo/run_pc_inference.py`.

| Extrait | Valence (1..9) | Arousal (1..9) | Humeurs prédites (seuil 0.5) |
|---|---|---|---|
| clip_0 | 5,09 | 3,21 | calm, happy, hopeful, love, meditative, melancholic, melodic, nature, relaxing, romantic, sad, soft |
| clip_20 | 6,00 | 4,48 | calm, film, funny, happy, love, melodic, sad |
| clip_40 | 5,63 | 4,41 | calm, film, happy, love, soft |
| clip_60 | 5,53 | 3,89 | calm, commercial, happy, love, sad, soft |
| clip_80 | 5,82 | 3,83 | calm, children, commercial, documentary, drama, dream, film, happy, hopeful, love, melodic, nature, romantic, sad, soft |
| clip_100 | 5,83 | 4,13 | calm, children, fun, funny, happy, holiday, hopeful, inspiring, love, sad, soft |
| clip_120 | 5,73 | 4,28 | calm, film, fun, funny, happy, love, romantic, soft |
| clip_140 | 5,90 | 4,39 | happy, love, sad |

Mesures PC (reproductibles, `training/music2emo/artifacts/manifest_v015.json`) :
- Chargement du pipeline (MERT + BTC + tête) : **5,27 à 5,82 s** ; RSS après chargement 563–842 Mo.
- Inférence : 1er extrait **2,28 s** (initialisation paresseuse), puis **1,02 à 1,35 s** par extrait de 10 s ; RSS maximal 1 225–1 487 Mo (fuite non évaluée, mesure max).
- 2 extraits de 12 s (premier test) : 5,35/3,43 puis 5,61/3,98 ; 12,23 s au premier appel (init), 1,29 s ensuite.
- Fichier `temp_out/…` : la tête ré-exécutée en ONNX avec les features MERT réelles et des accords nuls donne [5,90 ; 4,39] pour clip_140, identique à la sortie complète [5,90 ; 4,39] sur cet exemple **unique** (la contribution accords/tonalité n'est pas généralisable à partir d'un cas).

## 4. Conversion ONNX (exécutée et vérifiée sur PC)

Script : `training/music2emo/export_onnx.py` (relancé après nettoyage : tête identique octet pour octet).

| Graphe | Taille | SHA-256 | Parité vs PyTorch | Latence PC CPU |
|---|---|---|---|---|
| `music2emo_head.onnx` (entrées fixes 1×1536, 1×100, 1×100, 1×1) | **4 328 431 o** (4,13 Mio) | `a6aeefca954c902a590055e34dd79eecc71796edd53aad7e605574e380c87ad7` | logits humeurs 6,68e-6 ; VA 2,38e-6 | **0,178 ms/appel** |
| `music2emo_head_int8.onnx` | 1 148 836 o | `38773f88e548584c0d2d4da3b25845dd2e1d127104dce15ac6b3916c93d5b7f5` | logits 0,2345 ; VA 0,0398 | non retenu (dégradation) |
| `mert_v1_95m_layers6_7.onnx` (longueur dynamique) | **235 857 289 o** (~225 Mio) | `be43f6a9991eeffe7692e246f945fb81bff2bc19635a58c0bf817138a8069d1b` | 1,31e-6 | 0,53–0,54 s / 10 s ; 1,11 s / 12 s |
| `mert_v1_95m_layers6_7_int8.onnx` | 59 405 797 o | — | cosinus 0,827 ; max abs 0,779 | 3,42 s (plus lent) — **rejeté** |

Notes : `torch.onnx.export` trace la longueur d'accords ; la tête est donc exportée avec la longueur fixe 100 utilisée par le code amont. Le TransformerEncoder ne s'exporte pas dynamiquement en tracing ; l'exporter en mode script a échoué (indexation par dictionnaire dans la classe amont). L'artefact versionné dans le dépôt est `training/music2emo/artifacts/music2emo_head.onnx` (Apache-2.0, 4,33 Mo). Le graphe MERT (CC-BY-NC) n'est **pas** versionné dans le dépôt.

## 5. Intégration Android — état réel

**Non intégrée en v0.15.** Raisons précises :

1. **Licence** : MERT (le cœur de Music2Emo, 95 M paramètres, embeddings 1536-d) est CC-BY-NC-4.0 → interdit d'embarquement dans l'APK Apache-2.0. Sans MERT, la tête seule ne produit rien de valide.
2. **Taille** : même si la licence l'autorisait, 236 Mo fp32 (59 Mo int8 dégradé) + 12 Mo BTC + 4,3 Mo tête + pipeline d'accords/tonalité représenteraient ~5× la taille actuelle de l'APK (46,6 Mo).
3. **Front-end non porté** : la reconnaissance d'accords BTC (CQT 144 bins 22,05 kHz, Transformer 8 couches, lissage des accords) et l'estimation de tonalité music21 (Krumhansl + normalisation) sont du code Python complexe, non converti en Kotlin/TFLite. Le seul ONNX de la tête ne suffit pas à une inférence de bout en bout.
4. **Pas de Pixel 6a** : aucune exécution on-device n'est vérifiable ici.

**Alternatives techniques concrètes (pour v0.16)** :

- **Option A — bundle utilisateur non commercial** : l'app embarque la tête Apache-2.0 (4,3 Mo) et le graphe BTC ; l'utilisateur importe son propre `mert_v1_95m.onnx` (usage personnel non commercial autorisé par CC-BY-NC). Nécessite le portage Kotlin du front-end accords/tonalité + ONNX Runtime Mobile (~15 Mo/ABI) ; l'app reste Apache-2.0, les poids NC ne sont pas redistribués.
- **Option B — alternative 100 % réutilisable sous licence permissive** : `laion/clap2-medium-audioxl-s1B` (Apache-2.0, safetensors 611 Mo, encodeur audio CLAP) + `laion/clap2m-music-emotion40-arousal-valence` (**CC-BY-4.0**, 42 têtes de régression, 7,36 Mo bf16, 175 Ko/tête ; métriques publiées : arousal ρ=0,852, valence ρ=0,770, 40 émotions médiane ρ=0,547 sur validation interne). Encodeur trop gros pour l'APK → téléchargement à la demande puis inférence hors ligne ; conversion ONNX de la branche audio à faire. Avantage : aucune clause non commerciale.
- **Option C — distillation** : non exécutée. Un étudiant distillé depuis MERT hérite du statut dérivé CC-BY-NC ; un étudiant entraîné sur les datasets émotion (MTG-Jamendo/DEAM/PMEmo/EmoMusic) reste non commercial. Aucun dataset émotion librement réutilisable commercialement n'est disponible ici, et aucun GPU n'est présent (4 vCPU). Une distillation ne serait donc pas livrable sous Apache-2.0 sans base légale claire.

Aucun wrapper vide, aucune heuristique présentée comme un modèle, aucun résultat simulé n'a été ajouté au code de l'application.
