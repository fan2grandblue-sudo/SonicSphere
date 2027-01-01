# Spatialisation V0.35 — immersion, mouvements et profondeur

Toute la spatialisation est appliquée à la musique elle-même, sans aucun son ajouté.
Les indices sont des indices paramétriques de type « HRTF-lite » (pas de HRTF mesuré, pas de
convolution, pas de rendu vertical véritable). Les affirmations ci-dessous sont appuyées par
les mesures de signaux (`docs/measurements/v035/ab_v035.csv`), pas par une écoute humaine.

## 1. Moteur de scène (`MusicSpatialStageV035`)

- 3 unités binauraux (`BinauralExpansionUnitV035`) : voix (mid, `voiceCarrier = true`),
  aigus ouverts, air ouverts ; largeur M/S (`wide`) ; réverbération de salle à queue
  préservée ; bus basses séparé (LR4, < 140 Hz).
- Aucun ajout sonore : le bus d'ambiance historique n'est pas exécuté sur le chemin SMART.
- **Correction de profondeur multi-indices** (pas seulement une baisse de volume) :
  - absorption de l'air portée à **2,4 kHz** sur les couches ouvertes (la voix garde un
    adoucissement plus doux, 19 → 12 kHz) ;
  - ombre d'oreille lointaine renforcée à **3,2 kHz** ;
  - **délai décorrélant d'oreille lointaine 0,30 ms** (couches ouvertes uniquement, la voix
    n'en reçoit jamais) ;
  - ITD ouverte portée à **0,78 ms** (voix 0,48 ms) ;
  - atténuation de distance adoucie (1/(1+0,45·dist)) pour que la profondeur ne soit pas
    qu'une baisse de niveau ;
  - lissage de pan **18 ms** sur les couches ouvertes ; **65 ms** sur la couche voix
    (anti-pompage, voir `AUDIO_PROTECTION_V035.md`).
- **Élévation** : indice spectral (bascule > 6 kHz + creux pinna 3,2–5,2 kHz), présenté
  comme un indice d'élévation, **pas** une spatialisation verticale réelle.
- **Largeur** : conservation du stéréo d'origine (`stereoKeep`), boost side ajouté de façon
  cohérente en phase, correspondance de puissance par couche (voix 100 %, couches ouvertes 65 %).

## 2. Directeur artistique (`SmartSpatialDirectorV035`)

Différences entre les trois modes, fixées par le directeur puis rendues par le moteur :

| Paramètre | DIRECTOR | CINEMATIC | DREAMSCAPE |
|---|---|---|---|
| Gain de scène `gScale` | 0,70 | 1,22 | 1,09 |
| Boost side de base | 3,6 dB | 7,8 dB | 7,3 dB |
| Plafond orbite | — | 0,98 | 0,94 |
| Plafond largeur (`wide`) | — | 0,60 | 0,56 |
| Plafond air (`airMix`) | — | 0,38 | 0,48 |
| Plafond élévation | — | 0,56 | 0,50 |
| Distance de base | 0,42 | 0,60 | 0,66 |
| Orbite de base | 0,66 | 0,92 | 0,86 |
| Largeur de base | 0,84 | 0,98 | 0,92 |
| Air de base | 0,54 | 0,82 | 0,76 |
| Réflexions de base | 0,56 | 0,86 | 0,84 |
| Durées de gestes | — | 1,05–1,90 s | 1,75–3,15 s |
| Priorité d'anticipation | — | 1,9–2,6 s | 1,3–2,0 s |

- **DIRECTOR** : naturel, stable, précis, mouvement contrôlé, profondeur cohérente.
- **CINEMATIC** : plus spectaculaire, gestes plus rapides et plus amples, transitions plus
  marquées, convergence/expansion renforcées.
- **DREAMSCAPE** : plus organique, trajectoires complexes, orbites/spirales, variations de
  profondeur, mouvements plus libres.

### Nouveaux gestes V0.35

- `GestureKindV035.HELIX` : trajectoire hélicoïdale combinant azimut, élévation et distance
  (mouvement circulaire + montée/descente + approche/éloignement).
- `GestureKindV035.PING_PONG` : aller-retour latéral rapide et borné, pour les alternances
  gauche/droite dynamiques.
- Poids par mode et mapping score (`SpatialCommandsV035`) ; utilisés dans les sections
  instrumentales DREAMSCAPE et les passages CINEMATIC.
- Gestes existants conservés : ORBIT, SPIRAL, SWEEP, EXPAND, CONVERGE, ARC, etc.
- `SWEEP` (gauche→droite / droite→gauche), `ORBIT`/`SPIRAL` (trajectoires circulaires),
  `CONVERGE`/`EXPAND` (rassemblement/ouverture), transitions entre plans via `distance`.
- En cas de seek / flush / repli : `seekReset()` remet à zéro les rampes d'anticipation
  (`openBurst`, `expansionRamp`, `calmRamp`, `denseRamp`, cue) — aucune commande obsolète.

## 3. Résultats mesurés (16 matériaux × 3 modes, rendu final)

Source : `docs/measurements/v035/ab_summary_v035.csv` et `ab_v035.csv` (moyennes par mode ;
D = DIRECTOR, C = CINEMATIC, M = DREAMSCAPE). Les WAV comparatifs sont dans
`docs/measurements/v035/wav/`.

| Métrique (moyenne 16 items) | DIR V34 | CINE V34 | DREAM V34 | DIR V35 | CINE V35 | DREAM V35 |
|---|---|---|---|---|---|---|
| Excursion panoramique | Pan excursion (dB) | 4.635 | 5.908 | 7.772 | 6.876 | 7.959 |
| Vitesse panoramique | Pan vitesse (dB/s) | 41.113 | 42.401 | 48.160 | 50.068 | 48.828 |
| Side de sortie (%) | Side out (%) | 16.294 | 19.244 | 26.500 | 19.350 | 26.231 |
| Corrélation L/R | Corrélation sortie | 0.676 | 0.616 | 0.469 | 0.615 | 0.475 |
| Azimut |moyen| | Azimut | moyen |  | 0.204 | 0.444 | 0.454 |
| Orbite (demandée) | Orbite moyenne | 0.552 | 0.652 | 0.545 | 0.548 | 0.548 |
| Largeur wet | Largeur moyenne (wide) | 0.300 | 0.311 | 0.233 | 0.282 | 0.252 |
| Air wet | Air moyen | 0.054 | 0.130 | 0.181 | 0.062 | 0.142 |
| Distance | Distance moyenne | 0.470 | 0.619 | 0.891 | 0.641 | 0.829 |
| Élévation | Élévation moyenne | 0.004 | 0.003 | 0.046 | 0.014 | 0.018 |
| Gestes distincts | Gestes distincts | 3.750 | 4.750 | 5.562 | 4.062 | 7.500 |
| Gestes / 12 s | Gestes / 12 s | 4.750 | 5.750 | 6.688 | 5.375 | 9.250 |
| Durée moy. geste (s) | Durée moy. geste (s) | 1.900 | 1.465 | 1.265 | 1.652 | 0.909 |
| Trajectoires distinctes | Trajectoires distinctes | 0.000 | 0.000 | 4.562 | 3.375 | 6.500 |

Sources : `docs/measurements/v035/ab_v035.csv`, `ab_summary_v035.csv`, `tables_v035.md`. Les sorties V0.35 sont alignées de leur latence de garde true-peak (135 échantillons) pour les métriques de contenu ; la latence réelle reste de 2,81 ms à 48 kHz.

## 4. Interprétation honnête

- Les mouvements sont mesurés sur le signal de sortie : excursion panoramique
  (`pan_excursion_db`), vitesse (`pan_speed_db_s`), nombre de changements de signe,
  largeur (`side_out_pct`), corrélation, azimut appliqué par le directeur (`az_abs`), et
  richesse des gestes (`gesture_runs`, `mean_gesture_s`, `trajectory_distinct`).
- L'anticipation (cue de timeline/drop) est mesurée par `anticipation_ticks`.
- Ces métriques démontrent des différences réelles entre les modes et une évolution par
  rapport à V0.34, mais **ne remplacent pas une écoute** : la perception d'immersion, de
  profondeur ou d'élévation sur un Pixel 6a avec des écouteurs donnés n'a pas été évaluée.
- La profondeur reste une simulation paramétrique ; l'élévation reste un indice spectral.
