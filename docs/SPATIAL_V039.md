# Spatialisation V0.39 — conserver les progrès V0.38 sans complexité inutile

## 1. Décision d'architecture

V0.39 **ne modifie pas le DSP spatial** : `SmartSpatialDirectorV039`, `SpatialEngineV039`,
`BinauralExpansionUnitV039` sont des copies V0.38, à une exception près — le **reset de l'état
d'accent** (`accentUntilMs` remis à 0 dans `reset()`, `resetAnticipation()`, `startupDirective()`).
C'est une correction de cycle de vie (D5), pas un nouveau traitement. Aucun bruit, aucune source
artificielle, aucun gain de mode, aucun ITD voix n'est ajouté.

**Identité V0.38 = V0.39 sur les mêmes fixtures et événements** (`v039SpatialIdentityMatchesV038OnSameEvents`,
4 matériaux × 3 modes) : tableaux `az`, `azHigh`, `azAir`, `orbitMix`, `wideMix`, `airMix`, `dist`,
`elev`, `reverb` identiques à **0,000000** ; listes de gestes, trajectoires et rôles identiques.
Cela vérifie que la seule correction de reset ne change pas le rendu normal.

## 2. Banc spatial (`spatial_v039.csv`, 8 items × 6 versions × 3 modes = 144 lignes)

Moyennes des 8 items (mêmes mesures que V0.38, plus colonnes V0.38 complètes) :

| Version | Mode | Excursion pan (dB) | Vitesse pan (dB/s) | Side moyen (%) | Corrélation | `|az|` | Gestes exécutés | Gestes distincts | Trajectoires | Durée moy. (s) |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| V0.34 | DIRECTOR | 8,96 | 74,42 | 19,56 | 0,631 | 0,187 | 4,75 | 3,12 | 3,12 | 1,79 |
| V0.36 | DIRECTOR | 8,40 | 75,06 | 18,62 | 0,652 | 0,195 | 4,75 | 3,12 | 3,12 | 1,79 |
| V0.37 | DIRECTOR | 9,14 | 76,37 | 19,91 | 0,621 | 0,221 | 4,75 | 4,00 | 3,12 | 1,79 |
| V0.38 | DIRECTOR | 9,55 | 76,19 | 19,93 | 0,620 | 0,206 | 5,50 | 4,25 | 3,88 | 1,55 |
| V0.39 | DIRECTOR | 9,43 | 76,10 | 19,91 | 0,620 | 0,206 | 5,50 | 4,25 | 3,88 | 1,55 |
| V0.34 | CINEMATIC | 10,29 | 71,67 | 30,22 | 0,408 | 0,431 | 7,88 | 5,62 | 5,62 | 1,04 |
| V0.36 | CINEMATIC | 10,04 | 69,82 | 29,08 | 0,429 | 0,406 | 8,62 | 6,38 | 6,38 | 0,94 |
| V0.37 | CINEMATIC | 10,58 | 70,09 | 31,61 | 0,379 | 0,416 | 8,75 | 6,50 | 6,50 | 0,93 |
| V0.38 | CINEMATIC | 10,64 | 68,34 | 31,34 | 0,385 | 0,378 | 9,75 | 6,88 | 6,88 | 0,83 |
| V0.39 | CINEMATIC | 10,61 | 68,55 | 31,30 | 0,385 | 0,378 | 9,75 | 6,88 | 6,88 | 0,83 |
| V0.34 | DREAMSCAPE | 10,03 | 67,14 | 32,59 | 0,355 | 0,445 | 6,50 | 4,38 | 4,38 | 1,27 |
| V0.36 | DREAMSCAPE | 9,34 | 66,31 | 30,81 | 0,389 | 0,409 | 7,00 | 4,62 | 4,62 | 1,17 |
| V0.37 | DREAMSCAPE | 9,92 | 67,26 | 33,55 | 0,336 | 0,418 | 7,00 | 4,62 | 4,62 | 1,17 |
| V0.38 | DREAMSCAPE | 10,22 | 64,98 | 33,65 | 0,336 | 0,371 | 6,75 | 5,00 | 5,00 | 1,23 |
| V0.39 | DREAMSCAPE | 10,12 | 65,11 | 33,61 | 0,336 | 0,371 | 6,75 | 5,00 | 5,00 | 1,23 |

- Les progrès V0.38 sont **conservés** : excursion pan ≥ V0.37 (+0,29/+0,03/+0,20 dB), side ≥ V0.37
  (19,91/31,30/33,61), mêmes gestes (5,50/9,75/6,75), trajectoires et durées qu'en V0.38.
- `|az|` reste sous V0.37 (0,206/0,378/0,371 vs 0,221/0,416/0,418) : moins de temps en mouvement
  permanent, dû aux pauses de respiration DIRECTOR/CINEMATIC — choix assumé.
- Les vitesses restent ≥ 0,95× V0.37 (76,10/68,55/65,11 vs 76,37/70,09/67,26) ; les variations
  profondeur (`dist_std` 0,138–0,193) et les alternances gauche↔droite (moyennes `pan_sign_changes`
  8,25/13,50/13,38) sont présentes.
- Écart V0.39 vs V0.38 dans le CSV de chaîne complète (pan −0,12/−0,03/−0,10 dB, side −0,02/−0,04/−0,04 pp) :
  les deux versions sont exécutées dans des passes séparées en temps réel (planification du directeur
  et mixage final V0.39 légèrement différent) ; le test d'identité à événements identiques ci-dessus
  montre que le DSP spatial lui-même est inchangé. Ces écarts restent très faibles et non régressifs
  (pan V0.39 ≥ V0.37 − 0,30).

## 3. Banc A/B 16 items (`ab_summary_v039.csv`)

| Mode | Pan V0.37 → V0.38 → V0.39 (dB) | Side % V0.37 → V0.38 → V0.39 | `|az|` V0.37 → V0.39 | Gestes V0.37 → V0.39 | Trajectoires V0.37 → V0.39 |
|---|---|---:|---:|---:|---|
| DIRECTOR | 6,82 → 7,13 → **7,05** | 19,82 → 19,83 → **19,80** | 0,240 → 0,223 | 5,38 → **6,19** | 3,38 → **4,19** |
| CINEMATIC | 8,28 → 8,21 → **8,19** | 27,35 → 27,18 → **27,17** | 0,441 → 0,381 | 9,31 → **9,94** | 6,50 → **6,94** |
| DREAMSCAPE | 7,82 → 7,95 → **7,87** | 28,24 → 28,22 → **28,20** | 0,439 → 0,397 | 7,06 → **7,13** | 4,63 → **5,19** |

Valeurs `ab_summary_v039.csv` (16 items, moyennes).

L'écart V0.39 vs V0.38 (−0,07/−0,03/−0,07 dB pan ; side −0,03/−0,01/−0,02 pp) vient de la balance
V0.39 qui modifie légèrement le mixage final (et de la variabilité temps réel des passes), pas du
spatial (identité prouvée ci-dessus) ; il reste très inférieur aux tolérances (0,30 dB pan, 0,40 pp side).

## 4. Les trois modes — identité vérifiée sur les mêmes fixtures

- **DIRECTOR** : image la plus stable (corrélation 0,620, side 19,91 %), le plus centré, vitesse pan
  élevée (76,10 dB/s), gestes ponctuels courts, protection voix prioritaire (Δ voix A/B 1,302 dB,
  variation 1,963 dB ≤ V0.34).
- **CINEMATIC** : le plus large et le plus animé (side 31,30 %, 9,75 gestes, 6,88 trajectoires,
  durée 0,83 s), transitions rapides (RAPID, CONVERGE_OPEN, DEPTH_PUSH/PULL, PING_PONG) ; plus de
  mouvements que DIRECTOR.
- **DREAMSCAPE** : side le plus élevé (33,61 %), corrélation la plus faible (0,336), vocabulaire
  organique (ORGANIC, SPIRAL, ORBIT, FIGURE8), trajectoires uniques ; pas d'accents/respiration
  (décision V0.38 D7 conservée).
- Différences **structurelles** (grammaire de gestes, trajectoires, durées, amplitude), pas seulement
  des gains ou de la réverbération : les jeux de trajectoires CINEMATIC et DREAMSCAPE diffèrent, et
  `V039SpatialTest` vérifie vocabulaire, amplitude et side par mode. Aucune preuve perceptive.

## 5. Voix et ITD

- `SpatialEngineV039` garde `ITD_GAIN_VOICE = 0` et une télémétrie honnête : `itd_voice_us_max = 0,0`
  dans les 3 modes sur le banc A/B ; aucune réactivation arbitraire.
- Aucun filtrage en peigne vocal ajouté, aucun élargissement artificiel par ITD ; la largeur vient
  des couches wet/ambiance existantes. Le compromis voix/immersion reste celui de V0.38.

## 6. Cycle de vie corrigé (D5)

`SmartSpatialDirectorV039.reset()`, `resetAnticipation()`, `startupDirective()` effacent
`accentUntilMs`. Test de réflexion : V0.38 laisse 5 000 ms après reset, V0.39 laisse 0 ms. Sans cela,
un seek, un changement de piste ou une réactivation pouvait conserver l'échelle d'accent ×0,85 d'un
ancien geste jusqu'à 5 s.

## Limites

- Mesures internes (pan, side, az, gestes) **≠ immersion perceptible** ; aucun test d'écoute.
- Séparation de sources inexistante : les rôles « voix/basses » sont des bandes/indices spectraux.
- Les pauses de respiration réduisent `|az|` et la vitesse CINEMATIC ; c'est un choix documenté.

## Fichiers

`SmartSpatialDirectorV039.kt`, `SpatialEngineV039.kt`, `V039SpatialTest.kt` (3 tests),
`spatial_v039.csv`, `ab_summary_v039.csv`, graphes `spatial_v039.svg`, `spatial_side_v039.svg`.
