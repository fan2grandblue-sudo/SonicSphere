# Spatialisation et identités SMART — V0.41.0-alpha01

**Portée :** banc `V041SpatialTest` (8 items × 3 modes, rendu chaîne réelle `EngineCore`/`V036Chain`),
télémétrie et mesures du signal final. Les mouvements sont mesurés **sur le signal de sortie**
(pan, vitesse, largeur, corrélation, side), pas seulement comptés dans la télémétrie. JVM desktop,
signaux synthétiques ; aucune écoute, aucun Pixel 6a.

## 1. Ce qui est conservé de V0.40

- `SmartSpatialSystemV040` / `SmartSpatialDirectorV040` sont **réutilisés sans modification** : même
  grammaire de gestes, mêmes trajectoires, mêmes accents, même intelligence musicale causale.
- Les trois identités restent distinctes et sont vérifiées par `v040ModesProduceDistinctDspCommands`
  (flux de commandes DSP distincts sur les mêmes items) et par les mesures finales ci-dessous.
- Les améliorations V0.40 (profondeur, élévation, gestes liés aux transitions, vitesse, modes) sont
  conservées ; la correction du focus ne les a pas supprimées.

## 2. Ce qui change dans le moteur spatial V0.41

- `BinauralExpansionUnitV041` traite **L et R séparément** (filtres, anneaux, ITD, ombre, air,
  pinna, distance) au lieu d'écraser en mono mid ; l'image source est préservée à azimut 0 et les
  gains de pan déplacent toute l'image (C). `STEREO_KEEP_* = 1.0`.
- Power-match sur l'image stéréo complète.
- Largeur : le dry core n'est plus élargi ; la largeur perdue est restaurée **uniquement pendant les
  mouvements d'azimut SMART** par une morphée M/S à puissance égale (1,90 dB max, vitesse ≥ 0,20
  rad/s, atténuée par le pan source ; gain 1,90 dB max, mid floor 0,75, fraction side brute bornée à 0,45 ; après limiteurs, avant garde TP). Au repos
  ou azimut fixe : aucune morphée (focus inchangé).
- Aucune réverbération ni largeur ajoutée « gratuite » : les gestes restent pilotés par les
  descripteurs musicaux de V0.40.

## 3. Résultats mesurés (moyennes 8 items)

Source : `docs/measurements/v041/spatial_v041.csv`.

| Mode | Version | Pan exc. (dB) | Vitesse (dB/s) | Side moyen (%) | Side exc. (%) | Width exc. (%) | Corr. moy. | Corr. min |
|---|---|---:|---:|---:|---:|---:|---:|---:|
| DIRECTOR | V0.37 | 9.14 | 76.37 | 19.91 | 32.94 | 33.56 | 0.621 | −0.107 |
| DIRECTOR | V0.40 | 9.36 | 76.55 | 19.79 | 33.38 | 34.00 | 0.623 | −0.073 |
| DIRECTOR | **V0.41** | **10.58** | **73.96** | **22.84** | **37.84** | **36.97** | 0.574 | −0.145 |
| CINEMATIC | V0.37 | 10.58 | 70.09 | 31.61 | 47.39 | 49.15 | 0.379 | −0.446 |
| CINEMATIC | V0.40 | 10.55 | 69.35 | 31.02 | 46.63 | 49.73 | 0.391 | −0.468 |
| CINEMATIC | **V0.41** | **13.12** | **74.13** | **33.10** | **52.22** | **53.50** | 0.361 | −0.615 |
| DREAMSCAPE | V0.37 | 9.92 | 67.26 | 33.55 | 49.68 | 52.35 | 0.336 | −0.510 |
| DREAMSCAPE | V0.40 | 10.15 | 65.10 | 33.40 | 49.40 | 52.28 | 0.341 | −0.529 |
| DREAMSCAPE | **V0.41** | **13.08** | **76.26** | **36.94** | **53.38** | **53.55** | 0.281 | −0.673 |

- **Mouvement réel** : +1,2 à +2,9 dB d'excursion de pan vs V0.40 ; vitesse ≥ 0,95 × V0.37 dans
  les trois modes (DIR 73,96 ≥ 72,55 ; CINE 74,13 ≥ 66,58 ; DREAM 76,26 ≥ 63,90) ; 8,8 / 11,9 /
  12,6 changements de signe gauche/droite par item.
- **Largeur / enveloppe** : side 22,84 / 33,10 / 36,94 % (vs V0.40 +3,0 / +2,1 / +3,5 pp) ;
  side excursion 37,84 / 52,22 / 53,38 % ; width excursion 36,97 / 53,50 / 53,55 % (vs V0.40
  +3,0 / +3,8 / +1,3 pp) — les seuils historiques (≥ V0.37 − 0,5 pp) sont respectés **sans
  modification**. Corrélations 0,574 / 0,361 / 0,281, un peu plus basses que V0.40.
- **Profondeur / élévation** : `dist_std` 0,164 / 0,166 / 0,149 (≥ 0,015), `elev_std` 0,025 / 0,044 /
  0,093 ; azimut moyen 0,205 / 0,377 / 0,371 rad ; distance moyenne 0,587 / 0,795 / 0,881.
- **Gestes et trajectoires** : 5,9 / 9,8 / 6,8 gestes par item, durée moyenne 1,47 / 0,83 / 1,23 s ;
  vocabulaire total ≥ 10 trajectoires distinctes ; CINEMATIC contient `RAPID*`, `CONVERGE_OPEN`,
  `DEPTH_PUSH`, `DEPTH_PULL`, `PING_PONG` ; DREAMSCAPE contient `ORGANIC`, `SPIRAL*`, `ORBIT*`,
  `FIGURE8` ; les ensembles CINEMATIC et DREAMSCAPE diffèrent.
- **Identité** : CINEMATIC pan 13,12 > DIRECTOR 10,58 × 1,05 ; side CINEMATIC 33,10 > DIRECTOR
  22,84 + 1,0 et DREAMSCAPE 36,94 > DIRECTOR + 1,0 ; largeur/profondeur plus amples en CINE/DREAM.

## 4. Mouvements requis par la mission

Le directeur V0.40 fournit et applique : gauche→droite / droite→gauche (changements de signe
mesurés), alternances rapides (`PING_PONG`, `RAPID`), arcs/cercles/spirales (`ORBIT*`, `SPIRAL*`),
figure-eight (`FIGURE8`), convergence/dispersion (`CONVERGE_OPEN`), rassemblement/expansion,
variations de profondeur (`DEPTH_PUSH/PULL`, `dist_std`), liés aux transitions musicales
(`V040Director...`, accents et contexte). Les mesures finales (pan, side, width, distance) prouvent
que ces commandes modifient réellement le signal.

## 5. Intelligence musicale : ce qui est fiable vs estimé

- **Mesuré causalement** : énergie, bandes basses/corps/voix/haut, onsets/sauts, enveloppe RMS,
  panoramique source lent, confiance voix (`voiceSafe`). Ces descripteurs déclenchent/adaptent les
  gestes (accents, build/drop par énergie et onset, ralentissement du pan voix).
- **Non revendiqué** : le système ne « comprend » pas les couplets/refrains/bridges/climax comme un
  analyseur de structure symbolique ; aucune détection de section sémantique n'est ajoutée en V0.41.
  Les « émotions estimées » ne sont pas utilisées comme telles. Les gestes sont donc musicaux au sens
  descripteurs causaux, pas au sens compréhension de structure.

## 6. Compromis et régressions honnêtes

- **Largeur légèrement supérieure à V0.40** : side moyen +3,0 pp (DIR), +2,1 pp (CINE), +3,5 pp
  (DREAM) ; corrélations un peu plus basses (0,574/0,361/0,281 vs 0,623/0,391/0,341). La morphée M/S
  à puissance égale par bloc (1,90 dB max, active seulement pendant les mouvements d'azimut) produit
  un rendu un peu plus large ; à surveiller à l'écoute (non réalisée).
- **Vitesse DIRECTOR** : 73,96 vs 76,55 dB/s V0.40 (−2,6 dB/s, −3,4 %), mais ≥ 0,95 × V0.37 (72,55)
  et pan excursion +1,2 dB. CINE/DREAM gagnent +4,8 / +11,2 dB/s vs V0.40.
- **Width excursion DREAMSCAPE** : 53,55 % en V0.41 vs 52,28 % V0.40 (+1,27 pp) et 52,35 % V0.37 :
  seuil historique −0,5 pp respecté sans changement (une itération intermédiaire à 51,10 % avait
  conduit à un ajustement de seuil, abandonné après stabilisation du gain par bloc).
- **Step vocal CINE/DREAM** : voir `BASS_VOCAL_V041.md` ; l'effet de la morphée à 1,90 dB par bloc est
  mesuré dans le banc voix/basses.
- **Pas de HRTF mesuré** : modèle paramétrique ; aucune validation perceptive ni test sur appareil.
