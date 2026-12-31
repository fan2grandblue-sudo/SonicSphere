# Comparaisons A/B V0.30 / V0.31 / V0.32 / V0.33

## 1. Protocole

- **Banc :** JVM desktop, 48 kHz, blocs de 256 échantillons, `V033Chain` (vrai chemin
  `SmartEngine → EngineCore → MusicSpatialStageV030/V031/V032/V033 → limiteur 0,97`).
- **Matériaux (16) :** `structured_track`, `voice_only`, `hot_bass_voice`, `bass_drop_voice`,
  `powerful_bass`, `brickwall_pop`, `compressed_mix`, `electronic_dense`, `wide_stereo_electronic`,
  `calm_piano`, `calm_pad`, `melancholic_nocturne`, `fast_percussion`, `dynamic_pop`,
  `instrumental_groove`, `sudden_transitions` (synthétiques / substituts, aucun morceau commercial).
- **Versions (4) :** v0.30, v0.31, v0.32, v0.33. **Modes (3) :** DIRECTOR, CINEMATIC, DREAMSCAPE.
  **Rendus :** 16 × 4 × 3 = **192**, 8 s chacun (1 344 s d'audio).
- **Directive :** chaque version reçoit ses propres directives du directeur (V030, V031, V032 ou
  V033) ; même matériau, même flux d'analyse `smart.analyze`.
- **Fichiers :** `docs/measurements/v033/ab_v033.csv` (192 lignes, 87 colonnes),
  `mode_differences_v033.csv` (12 lignes), `guard_summary_v033.csv` (48 lignes V033),
  `performance_v033.csv`, `memory_v033.csv`, `distortion_v033.csv` (28 lignes),
  `balance_v033.csv` (120 lignes), `spatial_v033.csv` (24 lignes), `wav/` (**36 WAV** PCM 48 kHz
  16 bits : original + v030 cinematic + v032 cinematic + v033 DIRECTOR/CINEMATIC/DREAMSCAPE pour
  6 items), `scripts/analysis_v033.py`.
- **Aucune écoute humaine, aucun Pixel 6a.** Les WAV sont normalisés à 0,10 RMS (−20 dBFS),
  crête ≤ 0,98, pour une écoute ultérieure (protocole d'écoute de `AB_COMPARISONS_V032.md` §6).

## 2. Synthèse par version et mode (moyenne 16 items, sauf pires cas)

| Version | Mode | Voix p05 (dB) | Pas voix max (dB) | GR moy (dB) | GR max moy (dB) | Crête pré-lim. moy (FS) | Wet efficace pire (dB) | Reste moy (dB) | Reste pire moy (dB) | Reste actif % | Texte min | Tasseur actif | Δ sub (dB) | Δ 60–180 (dB) | Dry |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| v030 | DIRECTOR | −0,830 | 1,82 | 0,47 | 1,60 | 0,999 | 0,00 | 0 | 0 | 0 | 1,00 | 0,0 % | −0,47 | −0,52 | 0,786 |
| v030 | CINEMATIC | −1,012 | 2,42 | 0,50 | 1,76 | 1,035 | 0,00 | 0 | 0 | 0 | 1,00 | 0,0 % | −0,50 | −0,57 | 0,698 |
| v030 | DREAMSCAPE | −1,114 | 2,77 | 0,49 | 1,80 | 1,043 | 0,00 | 0 | 0 | 0 | 1,00 | 0,0 % | −0,51 | −0,58 | 0,611 |
| v031 | DIRECTOR | −1,209 | 1,96 | 0,27 | 1,17 | 0,918 | −2,06 | 0 | 0 | 0 | 1,00 | 17,3 % | −0,39 | −0,49 | 0,733 |
| v031 | CINEMATIC | −1,829 | 3,19 | 0,26 | 1,27 | 0,951 | −2,15 | 0 | 0 | 0 | 1,00 | 17,3 % | −0,39 | −0,57 | 0,439 |
| v031 | DREAMSCAPE | −2,065 | 3,61 | 0,26 | 1,26 | 0,948 | −2,57 | 0 | 0 | 0 | 1,00 | 17,3 % | −0,41 | −0,56 | 0,448 |
| v032 | DIRECTOR | −1,011 | 1,86 | 0,31 | 0,93 | 0,883 | −0,45 | −0,081 | −0,87 | 14,6 | 0,88 | 7,6 % | −0,39 | −0,47 | 0,769 |
| v032 | CINEMATIC | −1,115 | 2,74 | 0,33 | 1,04 | 0,908 | −0,52 | −0,110 | −1,24 | 18,5 | 0,87 | 7,6 % | −0,41 | −0,53 | 0,541 |
| v032 | DREAMSCAPE | −1,096 | 3,11 | 0,33 | 1,01 | 0,908 | −0,57 | −0,114 | −1,19 | 18,0 | 0,87 | 7,6 % | −0,43 | −0,52 | 0,546 |
| **v033** | **DIRECTOR** | **−0,639** | **2,20** | **0,38** | **1,14** | **0,940** | **−0,50** | −0,126 | −0,81 | 22,2 | 0,86 | **7,4 %** | −0,38 | **−0,34** | 0,853 |
| **v033** | **CINEMATIC** | **−0,838** | **2,77** | **0,40** | **1,14** | **0,952** | **−0,63** | −0,193 | −1,31 | 25,8 | 0,84 | **7,4 %** | −0,40 | **−0,37** | 0,850 |
| **v033** | **DREAMSCAPE** | **−0,781** | **3,27** | **0,41** | **1,22** | **0,971** | **−0,65** | −0,223 | −1,29 | 25,8 | 0,84 | **7,4 %** | −0,43 | **−0,36** | 0,850 |

« Wet efficace pire » = pire réduction du garde-fou wet par rendu (`wet_guard_min_db`, moyenne des
items) ; « Reste » = limiteur look-ahead V0.33 du bus reste (GR moyen cumulé / pire GR par rendu,
moyenne des items) ; « Reste actif % » = blocs où le limiteur agit ; « Texte min » = trim minimum
de la texture ; Δ = sortie − entrée. Détail par mode : `mode_differences_v033.csv`.

### Pires cas globaux (un rendu parmi 192)

| Indicateur | V0.30 | V0.31 | V0.32 | **V0.33** |
|---|---|---|---|---|
| Crête pré-limiteur max | 2,030 FS | 1,762 | 1,702 | 1,805 FS |
| True-peak estimé max (4×) | 1,0718 | 1,0347 | 1,0493 | **1,0453** |
| GR limiteur max | 6,42 dB | 5,18 | 4,89 | 5,40 dB |
| GR limiteur moyenne max | 4,54 dB | 2,76 | 3,27 | 3,50 dB |
| Garde-fou wet pire | — | −6,02 dB | −2,13 | −2,54 dB |
| Limiteur reste pire | — | — | −6,15 dB | **−6,09 dB** |
| Crête de sortie max | 0,970 | 0,970 | 0,970 | 0,970 FS |
| Écrêtage dur | 0 | 0 | 0 | **0** |

Le pire cas est porté par `compressed_mix` (mix « brickwall ») pour toutes les versions.
`analysis_v033.py` : **OK**, 192 lignes, 0 écrêtage, crête ≤ 0,971, true-peak ≤ 1,05, voix
restaurée, wet voix/aigu intacts, contre-poids ≤ 2 dB.

## 3. Voix

| Écart de voix p05 | DIRECTOR | CINEMATIC | DREAMSCAPE |
|---|---|---|---|
| V0.33 − V0.30 | **+0,191 dB** | **+0,174 dB** | **+0,333 dB** |
| V0.33 − V0.32 | **+0,371 dB** | **+0,277 dB** | **+0,315 dB** |
| Pas vocal max V0.33 vs V0.32 | 2,20 vs 1,86 (+0,34) | 2,77 vs 2,74 (+0,03) | 3,27 vs 3,11 (+0,17) |
| Pas vocal max V0.33 vs V0.30 | +0,38 | +0,35 | +0,50 |
| Δ bande voix min (étage) V0.33 vs V0.32 | −0,276 vs −0,371 | −0,321 vs −0,421 | −0,328 vs −0,433 |

Détail par matériau (CINEMATIC, voix p05) :

| Matériau | V0.30 | V0.32 | V0.33 | Écart V0.33 − V0.30 |
|---|---|---|---|---|
| `compressed_mix` | −5,31 | −5,98 | −6,43 | −1,12 |
| `electronic_dense` | −3,19 | −2,69 | −3,76 | −0,57 |
| `sudden_transitions` | −1,60 | −1,56 | −2,02 | −0,42 |
| `voice_only` | +0,04 | −0,65 | −0,16 | −0,20 |

(liste complète dans `ab_v033.csv` ; seuls ces 4 items sont sous V0.30 − 0,05 dB en CINEMATIC).

## 4. Spatialisation et balance (signal final, moyenne 16 items)

| Indicateur | V0.32 DIR / CINE / DREAM | **V0.33 DIR / CINE / DREAM** |
|---|---|---|
| Excursion de pan (dB) | 5,01 / 6,13 / 6,12 | **6,69 / 8,37 / 7,96** |
| Vitesse de pan (dB/s) | 43,4 / 41,0 / 41,1 | **49,9 / 51,0 / 48,4** |
| Side (%) | 16,6 / 20,4 / 21,6 | **18,7 / 23,4 / 25,2** |
| Corrélation | 0,669 / 0,591 / 0,568 | **0,627 / 0,532 / 0,495** |
| Excursion de largeur (pt) | 32,0 / 41,3 / 42,7 | **35,0 / 41,5 / 44,2** |
| `az_abs` | 0,08 / 0,17 / 0,16 | **0,19 / 0,45 / 0,46** |
| \|biais\| de balance (dB) | 0,44 / 0,50 / 0,47 | 0,44 / 0,66 / 0,67 |
| Contre-poids max (dB) | 0 | 1,27 / 1,35 / 1,20 |

## 5. Distorsion (étage seul, 7 cas × 4 versions)

Voir `PROTECTOR_V033.md` §2 et `distortion_v033.csv` : THD sinus 0,90/0,98 FS −71,8/−71,4 dB
(V0.32 −54,9/−54,9), IMD 1,00+1,35 kHz chaud −67,6 dB (V0.32 −45,1, V0.31 −67,4) ; limite connue
80 Hz + 1 kHz −57,0 dB (V0.32 −64,3, V0.30 −63,0). Pire cas IMD : **−57,0 (V0.33)** vs −45,1
(V0.32).

## 6. Signaux de balance et de spatialisation

- `balance_v033.csv` (10 signaux × 4 versions × 3 modes = 120 rendus) : voir `STEREO_BALANCE_V033.md`.
- `spatial_v033.csv` (4 items × 2 versions × 3 modes = 24 rendus) + tests cinématiques de l'étage :
  voir `SPATIALIZATION_V033.md`.

## 7. Protocole d'écoute (non exécuté)

Écouter à volume égal (WAV normalisés −20 dBFS) les paires `bench_<item>_original.wav` vs
`v033_<mode>.wav`, puis `v030_cinematic` vs `v032_cinematic` vs `v033_cinematic` :
1) voix : niveau perçu, stabilité, côté ; 2) mouvement : gauche/droite, orbites, convergence ;
3) basses : impact, continuité ; 4) artefacts : dureté, souffle, pompage ; 5) les trois modes
sont-ils distincts ? **Aucune de ces écoutes n'a été réalisée.**
