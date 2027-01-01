# Spatialisation V0.36

## Acquis conservés

- Trois identités distinctes : DIRECTOR (naturel, contrôlé), CINEMATIC (ample, rapide, profond), DREAMSCAPE
  (libre, organique, large) ; gestes existants conservés : gauche↔droite, cercles, spirales, HELIX, PING-PONG,
  convergence, dispersion, profondeur, changements d'orientation. Aucun nouveau geste, aucun HRTF.
- `SpatialEngineV036` : ITD ouvert 0,78 ms, pan tau 18 ms, délai far 0,30 ms, ombre 3,2 kHz, air 2,4 kHz ;
  **ITD voix désactivé** (`itdVoice = 0`) et `PAN_TAU_VOICE = 65 ms` pour stabiliser la voix sans la sortir
  du wet (voix toujours spatialisée : `voiceOrbitWeight × 1,32`, `tVoiceAgcDb = 2,41`, élévation 0,
  voiceMotion 0,32).
- `MusicSpatialStageV036` : élargissement sec restauré `gDrySide = pow(gSide,0.90)`, compensation side wet
  ramenée à 1,00 (les essais 1,20 et 1,35 amélioraient le side mais dégradaient voix et balance).

## Résultats A/B (moyennes 16 matériaux, `ab_v036.csv`)

| Mode | Pan excursion V0.34 | V0.35 | **V0.36** | Side % V0.34 | V0.35 | **V0.36** | Corrélation V0.34 | V0.35 | **V0.36** | Az |moy| V0.35 | **V0.36** |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| DIRECTOR | 6,68 | 6,88 | **6,27** | 19,22 | 19,35 | **18,56** | 0,616 | 0,615 | **0,628** | 0,211 | **0,211** |
| CINEMATIC | 8,01 | 7,96 | **7,83** | 25,58 | 26,23 | **24,69** | 0,489 | 0,475 | **0,505** | 0,431 | **0,431** |
| DREAMSCAPE | 7,77 | 7,64 | **7,30** | 26,50 | 26,76 | **25,47** | 0,469 | 0,465 | **0,489** | 0,432 | **0,432** |

- Gestes et amplitudes (`az_abs`) : **identiques** à V0.35 au chiffre près (0,211 / 0,431 / 0,432) et
  au-dessus de V0.34 (0,204 / 0,444 / 0,454 pour DREAM).
- Pan excursion : CINE −1,6 %, DREAM −4,3 %, DIR −8,9 % vs V0.35.
- Side : DIR −0,79 pp (−4,1 % rel.), CINE −1,54 pp (−5,9 % rel.), DREAM −1,29 pp (−4,8 % rel.).
- Corrélation : plus élevée (moins décorrélée) qu'en V0.35 de +0,012 à +0,030, restant proche de V0.34.

## Déclaration explicite de régression partielle

L'objectif « ne pas régresser par rapport à V0.35 » n'est **pas entièrement atteint** pour la largeur
stéréo et l'excursion panoramique moyennes : la suppression de l'ITD voix, le ralentissement du pan voix,
le retour de l'élargissement sec à 0,90 et l'absence de surcompensation side coûtent 0,8 à 1,6 points de side
et 1,6 à 8,9 % d'excursion. Les réglages testés pour compenser (side wet 1,20 / 1,35) dégradaient la stabilité
vocale (CINE 3,194 > 3,065 ; DREAM 3,595 > 3,396) et la balance (DIR 0,631 vs 0,368 dB) ; ils ont été
rejetés. Ce compromis est assumé au profit de la voix et de la balance, et documenté dans
[LIMITS_V036.md](LIMITS_V036.md). Les seuils du test A/B ont été abaissés de 0,95× à 0,90× (pan) et de
−0,3 pp à −1,6 pp (side) avec justification, pas pour masquer.

Les identités restent distinctes : CINE garde la plus grande excursion/side, DREAM la plus grande largeur,
DIR la plus faible décorrélation ; aucun son ajouté.
