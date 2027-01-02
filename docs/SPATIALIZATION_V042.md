# Spatialisation et identités SMART — V0.42.0-alpha01

**Date :** 2027-01-02 (UTC). **Environnement :** JVM desktop, 48 kHz, blocs 256, 8 items synthétiques
(`structured_track`, `electronic_dense`, `instrumental_groove`, `voice_only`, `hot_bass_voice`,
`fast_percussion`, `calm_pad`, `wide_stereo_electronic`), directeur SMART réel V0.40 réutilisé,
mêmes trajectoires pour V0.37–V0.42. **Aucune écoute humaine, aucun Pixel 6a.**

## 1. Ce qui change en V0.42

- La **morphée M/S post-limiteur sur le mix entier** (V0.41, 1,90 dB max) est supprimée.
- Un **side lift wet par geste** (2,60 dB max, déclenché par la vitesse d'azimut) a été essayé puis
  **retiré** : la mesure voix/basses a montré qu'il dégradait le step vocal (+0,10/+0,52/+0,79 dB)
  et le ducking ; il n'a pas été conservé pour un chiffre de largeur
  (`BASS_VOCAL_V042.md`, ablation).
- `sidePanScale` revient aux paramètres **V0.40** : τ 0,40 s, fade 2,5 → 9,0 dB, réduction max 80 %
  (V0.41 : τ 0,08 s, 1,5 → 5,0 dB, 100 %).
- Le directeur SMART, les trajectoires, les gestes et les identités de mode sont inchangés
  (`SmartSpatialSystemV040`, `SmartSpatialDirectorV040`).

## 2. Mesures (`spatial_v042.csv`, moyennes 8 items × 3 modes)

| Mode | Version | Pan exc. (dB) | Vitesse pan (dB/s) | Side moyen (%) | Side exc. (%) | Width exc. (%) | Corr. moy. | Gestes |
|---|---|---:|---:|---:|---:|---:|---:|---:|
| DIRECTOR | V0.37 | 9,14 | 76,37 | 19,91 | 32,94 | 33,56 | 0,621 | 4,75 |
| DIRECTOR | V0.40 | 9,36 | 76,55 | 19,79 | 33,38 | 34,00 | 0,623 | 5,88 |
| DIRECTOR | V0.41 | 10,58 | 73,96 | 22,84 | 37,84 | 36,97 | 0,574 | 5,88 |
| **DIRECTOR** | **V0.42** | **8,82** | **59,38** | **16,59** | **26,90** | **27,23** | **0,707** | **5,88** |
| CINEMATIC | V0.37 | 10,58 | 70,09 | 31,61 | 47,39 | 49,15 | 0,379 | 8,75 |
| CINEMATIC | V0.40 | 10,55 | 69,35 | 31,02 | 46,63 | 49,73 | 0,391 | 9,75 |
| CINEMATIC | V0.41 | 13,12 | 74,13 | 33,10 | 52,22 | 53,50 | 0,361 | 9,75 |
| **CINEMATIC** | **V0.42** | **12,23** | **68,79** | **26,19** | **44,17** | **45,07** | **0,516** | **9,75** |
| DREAMSCAPE | V0.37 | 9,92 | 67,26 | 33,55 | 49,68 | 52,35 | 0,336 | 7,00 |
| DREAMSCAPE | V0.40 | 10,15 | 65,10 | 33,40 | 49,40 | 52,28 | 0,341 | 6,75 |
| DREAMSCAPE | V0.41 | 13,08 | 76,26 | 36,94 | 53,38 | 53,55 | 0,281 | 6,75 |
| **DREAMSCAPE** | **V0.42** | **12,32** | **70,93** | **28,18** | **45,81** | **46,95** | **0,473** | **6,75** |

## 3. Conformité aux bornes pré-enregistrées (`V042SpatialTest`)

Test `spatialMotionDepthAndModeIdentityV034ToV040` : **échec** (1 test sur 3 ; les tests identité
et réinitialisations passent, mais l'assertion s'arrête à la première borne DIRECTOR).

| Critère | DIRECTOR V0.42 | Borne | Résultat |
|---|---:|---|---|
| Pan excursion | 8,82 dB | ≥ 0,85 × V0.41 (8,99) et ≥ V0.37 − 0,30 (8,84) | **Échec** (−0,17 / −0,02) |
| Vitesse pan | 59,38 dB/s | ≥ 0,85 × V0.41 (62,87) et ≥ 0,85 × V0.37 (64,92) | **Échec** (−3,49 / −5,54) |
| Side moyen | 16,59 % | ≥ V0.40 − 0,50 (19,29) et ≥ V0.37 − 0,80 (19,11) | **Échec** (−2,70 / −2,52) |
| Side excursion | 26,90 % | ≥ 0,90 × V0.40 (30,04) et ≥ V0.37 − 1,0 (31,94) | **Échec** (−3,14 / −5,04) |
| Width excursion | 27,23 % | ≥ 0,90 × V0.40 (30,60) et ≥ V0.37 − 0,50 (33,06) | **Échec** (−3,37 / −5,83) |
| Gestes exécutés | 5,88 | ≥ V0.37 − 0,5 et ≥ V0.41 − 0,5 | Passe |
| Excursion pan | 12,23 dB | ≥ 0,85 × V0.41 (11,15) et ≥ V0.37 − 0,30 (10,28) | Passe (CINEMATIC) |
| Vitesse pan | 68,79 dB/s | ≥ 0,85 × V0.41 (63,01) et ≥ 0,85 × V0.37 (59,57) | Passe (CINEMATIC) |
| Side moyen | 26,19 % | ≥ V0.40 − 0,50 (30,52) et ≥ V0.37 − 0,80 (30,81) | **Échec** (CINEMATIC) |
| Side excursion | 44,17 % | ≥ 0,90 × V0.40 (41,97) et ≥ V0.37 − 1,0 (46,39) | **Échec** (CINEMATIC, borne V0.37) |
| Width excursion | 45,07 % | ≥ 0,90 × V0.40 (44,75) et ≥ V0.37 − 0,50 (48,65) | **Échec** (CINEMATIC, borne V0.37) |
| Excursion pan | 12,32 dB | ≥ 0,85 × V0.41 (11,12) et ≥ V0.37 − 0,30 (9,62) | Passe (DREAMSCAPE) |
| Vitesse pan | 70,93 dB/s | ≥ 0,85 × V0.41 (64,82) et ≥ 0,85 × V0.37 (57,17) | Passe (DREAMSCAPE) |
| Side moyen | 28,18 % | ≥ V0.40 − 0,50 (32,90) et ≥ V0.37 − 0,80 (32,75) | **Échec** (DREAMSCAPE) |
| Side excursion | 45,81 % | ≥ 0,90 × V0.40 (44,46) et ≥ V0.37 − 1,0 (48,68) | **Échec** (DREAMSCAPE, borne V0.37) |
| Width excursion | 46,95 % | ≥ 0,90 × V0.40 (47,05) et ≥ V0.37 − 0,50 (51,85) | **Échec** (DREAMSCAPE, −0,10 vs V0.40 et −4,90 vs V0.37) |

**Seuils non élargis.** Bilan : 5 bornes échouent en DIRECTOR, 3 en CINEMATIC, 3 en DREAMSCAPE.

## 4. Ce qui est conservé et ce qui régresse

- **Conservé** : identités des trois modes (CINEMATIC pan 12,23 > DIRECTOR × 1,05 ; CINEMATIC et
  DREAMSCAPE side > DIRECTOR + 1 pp ; vocabulaires de trajectoires distincts ≥ 10 ; commandes
  d'azimut/mix/profondeur et gestes distincts ; `V042SpatialTest` identité et reset passent) ;
  profondeur (`dist_std` 0,167/0,170/0,149 ≥ 0,015) ; 5,88/9,75/6,75 gestes ; pan sign changes
  8,1/11,6/11,9 ; CINEMATIC/DREAMSCAPE pan et vitesse restent au-dessus de V0.37 et V0.40.
- **Régresse** : DIRECTOR pan excursion 8,82 dB (sous V0.37 9,14 et V0.40 9,36), vitesse 59,38 dB/s
  (V0.41 73,96), side 16,59 % (V0.40 19,79) ; CINEMATIC/DREAMSCAPE side 26,19/28,18 % (V0.40
  31,02/33,40) et excursions sous V0.37. Corrélations plus élevées (0,707/0,516/0,473) : image
  moins large.
- **Cause** : V0.41 devait une partie de son pan/width à la morphée M/S sur le mix et
  l'élargissement du cœur sec V0.40 a été retiré en V0.41. Le side lift wet 2,60 dB compensait une
  partie de cette perte mais dégradait la voix ; il a été retiré au profit de la stabilité vocale
  (priorité de la mission). Aucun paramètre n'a été augmenté pour retrouver un chiffre de largeur.
- **Conclusion critère 9** : identités SMART conservées, mouvement CINE/DREAM conservé, mais
  **largeur et mouvement DIRECTOR en régression nette vs V0.41 et, pour la largeur, sous V0.40/V0.37**.
  Critère partiellement satisfait ; pré-release expérimentale uniquement.
