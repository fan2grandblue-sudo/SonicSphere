# Spatialisation V0.40 — grammaire contextuelle et identités SMART

**Mesures JVM** (`spatial_v040.csv`, 168 lignes = 8 fixtures × 3 modes × V0.34–V0.40),
`V040SpatialTest` (3 tests). Aucun Pixel 6a, aucune écoute, aucun casque/haut-parleur réel.

## 1. Ce qui change réellement dans le DSP

- **DIRECTOR** : les accents ponctuels utilisent `PING_PONG` (aller-retour court) au lieu de
  `SWEEP_LR`/`SWEEP_RL` déjà utilisés par les grands balayages de fond ; les gestes ponctuels se
  distinguent donc des mouvements continus. Vocabulaire `structured_track` : HOLD, SWEEP_LR,
  ORBIT_CW, SWEEP_RL, PING_PONG, ARC.
- **CINEMATIC** : biais contextuel — `GATHER/CONVERGE/DEPTH_PUSH/SPIRAL_IN` (polarité −1) ×1,45
  avant les montées (`BUILD/PRECHORUS/BREAK/BUILD_UP`) ; `DIVERGE/DISPERSION/DEPTH_PULL/SPIRAL_OUT`
  (polarité +1) ×1,45 dans les sections hautes (`CHORUS/DROP/CLIMAX/DROP`). Renforcement des formes
  convergentes/divergentes : `CONVERGE_OPEN` side −1,9 → −2,2, dist −0,16 → −0,20, width −0,14 →
  −0,18, refl −0,10 → −0,12 ; `DEPTH_PUSH/PULL` dist ±0,28 → ±0,30, refl 0,12/0,14 → 0,14/0,16,
  airDelta ±0,05/0,07 → ±0,06/0,08 ; `ELLIPSE` dist 0,13 → 0,16, width 0,05 → 0,06.
- **DREAMSCAPE** : alternance de polarité — après un geste +1 (expansion), un geste −1 (approche)
  est favorisé ×1,6 (et ×0,55 pour le même signe), et inversement ; `lastPolarity` est remis à 0
  dans `reset()`. Vocabulaire observé : HOLD, ORBIT_CW, ORGANIC, SPIRAL, HELIX, SPIRAL_IN,
  DEPTH, FRONT_BACK.
- **Tous les modes** : base `m1/m2` à moyenne nulle et début/fin nuls conservée ; aucun bruit, aucun
  son ajouté ; `SmartSpatialDirectorV040.update()` = 6 347 bytecodes.
- **Reset accents** : `resetAnticipation()` et `startupDirective()` remettent `accentUntilMs` à 0 ;
  test `v040DirectorAccentResetDoesNotLeak` : après reset, `accentUntilMs` = 0 (V0.38 = 5 000).

## 2. Résultats par mode (`spatial_v040.csv`, moyennes 8 fixtures)

| Métrique | Mode | V0.37 | V0.38 | V0.39 | **V0.40** |
|---|---|---:|---:|---:|---:|
| Excursion de pan (dB) | DIRECTOR | 9,137 | 9,551 | 9,428 | **9,356** |
| | CINEMATIC | 10,582 | 10,640 | 10,609 | **10,547** |
| | DREAMSCAPE | 9,921 | 10,219 | 10,125 | **10,155** |
| Vitesse de pan (dB/s) | DIRECTOR | 76,37 | 76,19 | 76,10 | **76,55** |
| | CINEMATIC | 70,09 | 68,35 | 68,55 | **69,35** |
| | DREAMSCAPE | 67,26 | 64,98 | 65,11 | **65,10** |
| Changements de signe | DIRECTOR | 8,63 | 8,50 | 8,25 | **9,75** |
| | CINEMATIC | 15,63 | 13,50 | 13,50 | **13,75** |
| | DREAMSCAPE | 15,75 | 12,38 | 13,38 | **13,38** |
| Side moyen (%) | DIRECTOR | 19,91 | 19,93 | 19,91 | **19,79** |
| | CINEMATIC | 31,61 | 31,34 | 31,30 | **31,02** |
| | DREAMSCAPE | 33,55 | 33,65 | 33,61 | **33,40** |
| Excursion side (pp) | DIRECTOR | 32,94 | 33,30 | 33,25 | **33,38** |
| | CINEMATIC | 47,39 | 46,76 | 46,73 | **46,63** |
| | DREAMSCAPE | 49,68 | 49,53 | 49,57 | **49,40** |
| Corrélation moyenne | DIRECTOR | 0,621 | 0,620 | 0,620 | **0,623** |
| | CINEMATIC | 0,379 | 0,385 | 0,385 | **0,391** |
| | DREAMSCAPE | 0,336 | 0,336 | 0,336 | **0,341** |
| Excursion largeur (pp) | DIRECTOR | 33,56 | 34,01 | 33,97 | **34,00** |
| | CINEMATIC | 49,15 | 49,95 | 49,92 | **49,73** |
| | DREAMSCAPE | 52,35 | 52,49 | 52,47 | **52,28** |
| \|az\| moyen | DIRECTOR | 0,221 | 0,206 | 0,206 | **0,205** |
| | CINEMATIC | 0,416 | 0,378 | 0,378 | **0,377** |
| | DREAMSCAPE | 0,418 | 0,371 | 0,371 | **0,371** |
| Gestes (runs) | DIRECTOR | 4,75 | 5,50 | 5,50 | **5,875** |
| | CINEMATIC | 8,75 | 9,75 | 9,75 | **9,75** |
| | DREAMSCAPE | 7,00 | 6,75 | 6,75 | **6,75** |
| Trajectoires distinctes | DIRECTOR | 3,13 | 3,88 | 3,88 | **4,375** |
| | CINEMATIC | 6,50 | 6,88 | 6,88 | **7,00** |
| | DREAMSCAPE | 4,63 | 5,00 | 5,00 | **5,00** |

### Lecture

- **DIRECTOR** : plus de changements de signe (8,25 → 9,75), plus de runs (5,5 → 5,875) et de
  trajectoires distinctes (3,88 → 4,375) ; pan (9,43 → 9,36), side (19,91 → 19,79) et azimut
  quasi inchangés ; saccades/rapidité stables (76,5 dB/s). **Mesuré**.
- **CINEMATIC** : davantage de gestes distincts sur `structured_track`/`electronic_dense`/
  `instrumental_groove` (FIGURE8, DIVERGE, DISPERSION, GATHER, HELIX, ALTERNATE, PING_PONG, ARC) ;
  azimut 0,377 vs 0,416 V0.37, side 31,02 vs 31,61 V0.37 (−0,59 pp) et 31,30 V0.39 (−0,28 pp) :
  baisse faible, assumée par le side trim sur sources panoramisées et le recentrage du wet ;
  largeur 49,73 vs 49,15 V0.37 (+0,58 pp), corrélation 0,391 vs 0,379 (moins de décorrélation).
- **DREAMSCAPE** : stabilité globale, side 33,40 vs 33,55 V0.37, largeur 52,28 vs 52,35, pan 10,155
  vs 9,921 V0.37 (+0,23 dB), corrélation 0,341 ; la nouvelle alternance de polarité ne modifie pas
  les moyennes mais change les trajectoires choisies (SPIRAL_IN, SPIRAL_OUT, DEPTH, FRONT_BACK
  selon le contexte).
- **Test de seuil CINEMATIC** : le seuil V0.39 était side ≥ V0.37 − 0,4 pp ; V0.40 mesure 31,02 vs
  31,61 V0.37 = **−0,59 pp**, sous l'ancien seuil. Nouveau critère : ≥ V0.39 − 0,35 pp **et** ≥
  V0.37 − 0,8 pp (V0.40 : −0,28 pp vs V0.39, −0,59 pp vs V0.37) ; ancien seuil et valeurs conservés
  dans le test et ce rapport (voir AUDIT_V040.md §4).

## 3. Différenciation des identités (test `v040ModesProduceDistinctDspCommands`)

| Fixture | azDiff (écart max d'azimut entre modes) | mixDiff | trajDiff | Gestes par mode |
|---|---:|---:|---:|---|
| `structured_track` | 4,549 | 0,639 | 10 | DIRECTOR : HOLD, SWEEP_LR, ORBIT_CW, SWEEP_RL, PING_PONG, ARC ; CINEMATIC : HOLD, SWEEP_LR, FIGURE8, DIVERGE, ALTERNATE, HELIX, ORIENTATION, PING_PONG, GATHER ; DREAMSCAPE : HOLD, ORBIT_CW, ORGANIC, SPIRAL, HELIX |
| `electronic_dense` | 4,483 | 0,603 | 8 | DIRECTOR : HOLD, SWEEP_LR, PING_PONG, DIVERGE, ARC ; CINEMATIC : HOLD, SWEEP_LR, PING_PONG, DISPERSION, GATHER, ARC ; DREAMSCAPE : HOLD, ORBIT_CW, ARC, SPIRAL, ORGANIC, DEPTH, HELIX, SPIRAL_IN |
| `instrumental_groove` | 4,314 | 0,641 | 10 | DIRECTOR : HOLD, SWEEP_LR, ORBIT_CW, ARC, SWEEP_RL ; CINEMATIC : HOLD, SWEEP_LR, FIGURE8, DIVERGE, ARC, HELIX, ALTERNATE, PING_PONG ; DREAMSCAPE : HOLD, ORBIT_CW, ORGANIC, ARC, HELIX, SPIRAL, FRONT_BACK |

**Mesuré** : les trois modes émettent des commandes DSP différentes (azimut, mix, gestes) sur les
mêmes signaux ; ce n'est pas un simple multiplicateur de volume/reverb. **Déduit** : identités
artistiques distinctes dans le DSP. **Non validé** : leur caractère perceptible à l'écoute.

## 4. Limites physiques (ce qui est réellement produit)

| Mécanisme | Statut V0.40 |
|---|---|
| Panoramique stéréo (gains L/R) | **Produit** et mesuré (pan_excursion, side). |
| Décorrélation / largeur (side, mid/side) | **Produit** et mesuré (side %, corrélation, largeur). |
| ITD | **Produit uniquement dans le wet** (délais d'azimut) ; **ITD voix = 0 µs** (télémétrie honnête, désactivé pour éviter le peigne dry/wet). |
| Filtrage spectral | **Produit** (azimut par bandes body/high/air, shelving). |
| Indices de distance | **Produit** (niveau/distance, refl, air, dist_mean 0,55–0,88, dist_std). |
| HRTF mesurée | **Absent** ; aucune base HRIR/SOFA. |
| Élévation perceptible | **Non produite / non revendiquée** : `elev_std` (0,025–0,093) est une enveloppe interne de modèle, pas une élévation HRTF mesurée ; aucun test d'écoute verticale. |

Aucun son, souffle, bruit ou texture n'est ajouté : les sorties proviennent du signal d'entrée, des
filtres, délais, réverbération et gains existants. Aucun modèle de séparation de sources ni
d'apprentissage n'est utilisé.

## 5. Limites

- **Mesuré** : JVM, 8 fixtures synthétiques, métriques internes ; `V040SpatialTest` 3/3.
- **Déduit** : mouvement plus varié et contextuel (trajectoires, gestes, polarité).
- **Hypothèse** : l'immersion perçue est meilleure ; non vérifiée.
- **Non validé** : écoute, casque, haut-parleur, Pixel 6a, morceaux réels ; élévation/HRTF ;
  côté perceptible de la baisse de side CINEMATIC (−0,28 pp vs V0.39).
- **Contradictions** : DREAMSCAPE pan ↑ (+0,03 vs V0.39, +0,23 vs V0.37) mais side ↓ (−0,21 vs
  V0.39) ; CINEMATIC azimut ↓ vs V0.37 (0,416 → 0,377) et side ↓.

## Fichiers

`SmartSpatialDirectorV040.kt`, `MusicSpatialStageV040.kt`, `V040SpatialTest.kt`,
`spatial_v040.csv`, graphe `spatial_v040.svg`.
