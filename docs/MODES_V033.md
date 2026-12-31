# Les trois modes V0.33 — DIRECTOR, CINEMATIC, DREAMSCAPE (§5)

## 1. Identités programmées (`SmartSpatialDirectorV033`)

Vocabulaire commun : **20 gestes** à moyenne nulle (`HOLD`, `SWEEP_LR/RL`, `ARC`, `ORBIT_CW/CCW`,
`SPIRAL`, `FIGURE8`, `CONVERGE/DIVERGE`, `GATHER/DISPERSION`, `DEPTH`, `ORIENTATION`,
`ALTERNATE`, `ORBIT_FULL`, `ELLIPSE`, `SPIRAL_UP/DOWN`, `FRONT_BACK`).

| Paramètre | DIRECTOR | CINEMATIC | DREAMSCAPE |
|---|---|---|---|
| `gScale` (amplitude des gestes) | **0,66** | **1,02** | **0,97** |
| `baseSide` (dB) | **3,2** | **5,8** | **6,0** |
| Side max (dB) | 7,5 | 7,5 | 7,5 |
| Orbit max / base | 0,68 / 0,50 | 0,90 / 0,80 | 0,86 / 0,78 |
| Wide max / base | 0,48 / 0,34 | 0,56 / 0,50 | 0,50 / 0,46 |
| Air mix max / base | 0,14 / 0,06 | 0,34 / 0,25 | 0,42 / 0,33 |
| Azimut corps max | 0,60 | 1,00 | 0,96 |
| Azimut high / air max | 0,86 / 0,90 | 1,00 / 1,00 | 1,00 / 1,00 |
| Élévation max | 0,22 | 0,46 | 0,36 |
| Réverbération unitaire (dB) | 0,9 | 2,6 | 2,9 |
| Slew azimut / tick 50 ms | 0,420 | 0,420 | 0,420 |
| Mouvement quand voix présente | 0,96 | 0,94 | 0,94 |

Répertoire : DIRECTOR évite les gestes spectaculaires ; CINEMATIC privilégie balayages, alternance,
convergence/dispersion, montées ; DREAMSCAPE privilégie orbites complètes, ellipses, spirales,
huit, profondeur. Les gestes sont modulés à moyenne nulle (`m1/m2` centrés) et le biais d'azimut
lent est soustrait dans l'étage.

## 2. Différences mesurées dans le signal final (16 items × 3 modes, moyenne)

| Indicateur | DIRECTOR | CINEMATIC | DREAMSCAPE |
|---|---|---|---|
| Excursion de pan (dB) | 6,69 | **8,37** | 7,96 |
| Vitesse de pan (dB/s) | 49,9 | **51,0** | 48,4 |
| Énergie side (%) | **18,7** | 23,4 | **25,2** |
| Corrélation L/R | **0,627** | 0,532 | **0,495** |
| `az_abs` | **0,19** | 0,45 | **0,46** |
| Excursion de largeur (pt) | 35,0 | 41,5 | **44,2** |
| Gestes distincts (moyenne / rendu) | 4,00 | **5,94** | 5,13 |
| Changements de geste / rendu | 5,25 | **7,31** | 6,13 |
| Durée moyenne d'un geste (s) | 1,68 | **1,15** | 1,44 |
| Delta sub (dB) | −0,38 | −0,40 | −0,43 |
| Dry moyen | 0,853 | 0,850 | 0,850 |

Sous-ensemble 4 items (mêmes mesures, `spatial_v033.csv`) : DIRECTOR reste le plus retenu
(`az_abs` 0,17, side 13,5 %, corrélation 0,825, gestes distincts 4,25) ; CINEMATIC a la plus
grande excursion de pan (12,9 dB) et les gestes les plus rapides (0,98 s) ; DREAMSCAPE a la plus
grande excursion de largeur (47,8 pt), le plus de side (25,7 %), la corrélation la plus basse
(0,619) et un vocabulaire plus riche que DIRECTOR (5,50 vs 4,25 gestes distincts).

## 3. Tests de différenciation

`V033SpatialTest.finalSignalSpatialGainsAndModeDistinctness` vérifie, sur 24 rendus réels
(4 items × 2 versions × 3 modes) : DIRECTOR `az_abs` et side les plus bas ; CINEMATIC excursion de
pan maximale, gestes plus rapides que DIRECTOR et DREAMSCAPE ; DREAMSCAPE largeur, side et
vocabulaire maximal(e), corrélation la plus basse ; aucune crête > 0,971 ni true-peak > 1,02.
`V033AbComparisonTest` vérifie sur 192 rendus les mêmes ordres (CINEMATIC > DIRECTOR en pan,
DREAMSCAPE > CINEMATIC en side) et que les trois modes conservent la voix (p05 ≥ V0.30 + 0,10 et
≥ V0.32 + 0,10).

## 4. Limites

- La distinction est mesurée sur le signal final mais **non écoutée**.
- CINEMATIC et DREAMSCAPE partagent une énergie side proche (23,4 vs 25,2 %) ; ce qui les sépare
  surtout est la largeur (44,2 vs 41,5 pt), la corrélation (0,532 vs 0,495), le vocabulaire
  (7,31 vs 6,13 changements) et la durée des gestes (1,15 vs 1,44 s).
- L'élévation reste une bascule spectrale simulée, pas une élévation HRTF mesurée.
