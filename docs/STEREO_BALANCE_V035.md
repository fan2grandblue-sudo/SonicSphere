# Balance stéréo adaptative V0.35

Objectif : corriger les déséquilibres **créés par le moteur** (spatialisation, side boost,
réverbération, couplage dry/wet) sans jamais recentrer un panoramique intentionnel du morceau,
et sans supprimer la largeur stéréo. La correction est appliquée dans les trois modes SMART.

## 1. Ce qui mesurait la V0.34 et pourquoi elle convergait à moitié

- Deux points de mesure : balance du wet (contre-poids ±2 dB) et balance finale par bandes
  (< 1,4 kHz / > 1,4 kHz) sur le bus « reste ».
- Le servo final calculait `out − in` (qui **contient déjà** la correction appliquée) et
  visait `−bias`. Un intégrateur dont la mesure contient sa propre action converge à
  `correction = −engineBias / 2` : résidu ≈ −0,88 dB en DREAMSCAPE sur signal centré.
- La correction basse bande n'était appliquée qu'au bus reste : le bus basses n'était pas
  corrigé, donc la bande basse gardait une partie du biais et l'effet réel ne correspondait
  pas à `corrLowDb`.
- L'estimation utilisait le balance d'un bloc de 5 ms par bande (très bruité : ±30 dB quand
  un canal est pauvre dans une bande) et un quiet gate binaire figé dès |az| ≥ 0,30.

## 2. Architecture V0.35 (`StereoBalanceV035` + `MusicSpatialStageV035`)

Quatre mesures séparées :

1. **Entrée originale** : balance L/R et énergies par bande du signal entrant (avant moteur).
2. **Wet** : contre-poids wet V0.33 conservé (±2 dB, power-neutral, seulement pendant les
   commandes calmes).
3. **Biais moteur estimé par bande** : `res = (out − in) − correction_appliquée`, où `out`
   est le signal final (basses + reste corrigés, avant limiteur de repos) et `in` l'entrée
   originale. Les énergies par bande sont **lissées τ 0,20 s** avant de prendre le ratio
   (estimation stable, insensible aux blocs courts).
4. **Sortie finale** : balance lente L/R (sommes lissées τ 0,35 s) pour la télémétrie.

Boucle non biaisée :

```
biasLowDb  += ((outLow − inLow) − corrLowDb  − biasLowDb)  × k(τ 0,80 s) × gate   (borné ±6 dB)
corrLowDb   → slew vers −biasLowDb   (τ 0,35 s, pente max 0,60 dB/s, borné ±2,4 dB)
idem bande haute (> 1,4 kHz)
```

- **Gate continu** : `quietGate = clamp((0,55 − max|azimut|)/0,55, 0..1)` ; mise à jour
  pondérée en continu (pleine au repos, nulle pendant les gestes ≥ 0,55) au lieu du gel
  binaire ; les rampes d'anticipation ne sont jamais touchées.
- **Correction appliquée à toute la bande basse** : dans `renderDelayedAndMeasure`, le bus
  basses reçoit `balLowL/R = 10^(±corrLowDb/40)` et la partie basse du bus reste reçoit
  `glL/R = 10^(±corrLowDb/40)` ; la bande haute du reste reçoit `ghL/R`. Ainsi le décalage
  de balance produit par `corrLowDb` est exactement `corrLowDb` sur toute la bande basse.
- **Power-neutral** : chaque paire de gains est `10^(+c/40)` / `10^(−c/40)` : le produit des
  puissances L×R est inchangé, la largeur n'est pas réduite.
- **Préservation du panoramique intentionnel** : la cible est `(out − in)` ; pour un
  panoramique volontaire, l'entrée et la sortie sont déjà du même côté → erreur ≈ 0 →
  aucune correction. Seul le biais ajouté par le moteur est compensé.
- **Pas d'oscillation** : lissage 0,20/0,80/0,35 s, pente max 0,60 dB/s, borne ±2,4 dB,
  intégrateur sans action directe dans l'erreur.
- **Silence / programme inaudible** : relâchement lent des corrections vers 0 (τ 2 s).
- Télémétrie : `finalBalanceDb` et `inputBalanceDb` proviennent des sommes lentes (~0,35 s)
  et non plus d'un bloc de 5 ms ; `balanceResidualLowDb/HighDb` exposent le résidu
  `(out − in) − correction` après lissage.

## 3. Tests de balance (`V035BalanceTest`)

Signaux du banc (10, identiques V0.34, `V034TestSupport.balanceSignals()`) : centré, légèrement
décentré, panoramique volontaire gauche/droite (y compris dur), voix centrée + instruments
panoramisés, basses centrées + aigus panoramisés, mouvement intentionnel rapide, déséquilibre
créé par la spatialisation, mix dense, etc. Chaque signal est rendu en V0.33, V0.34 et V0.35
dans les trois modes ; la mesure de balance est calculée sur le **signal final**.
Résultats : `docs/measurements/v035/balance_v035.csv`.

| Mesure (8 signaux doux, hors pans durs) | DIR V33 | DIR V34 | DIR V35 | CINE V33 | CINE V34 | CINE V35 | DREAM V33 | DREAM V34 | DREAM V35 |
|---|---|---|---|---|---|---|---|---|---|
| |biais| moyen (dB) | 0.493 | 0.452 | 0.368 | 0.474 | 0.278 | 0.516 | 0.836 | 0.721 | 0.647 |
| Erreur abs. fenêtres 1 s (dB) | 1.175 | 1.236 | 1.269 | 1.477 | 1.295 | 1.251 | 1.357 | 1.318 | 1.283 |

| Signal centré (biais signé, dB) | DIR V33 | DIR V34 | DIR V35 | CINE V33 | CINE V34 | CINE V35 | DREAM V33 | DREAM V34 | DREAM V35 |
|---|---|---|---|---|---|---|---|---|---|
| `centered` | -0.03 | -0.34 | -0.56 | +0.19 | -0.03 | -0.68 | -1.53 | -1.32 | -1.15 |

| Panoramique doux gauche (dB) | DIR V34 | DIR V35 | CINE V34 | CINE V35 | DREAM V34 | DREAM V35 |
|---|---|---|---|---|---|---|
| `pan_left_soft` (entrée +8,87) | +10.16 | +9.49 | +9.88 | +9.49 | +8.69 | +7.58 |

| Panoramique dur gauche (dB) | DIR V35 | CINE V35 | DREAM V35 |
|---|---|---|---|
| `pan_left_hard` | +18.0 | +15.8 | +13.2 |

## 4. Interprétation et limites

- Le biais mesuré est `out − in` par fenêtres de 1 s (métrique indépendante du servo) ;
  les colonnes `v035_bias_*` sont la télémétrie interne.
- Un panoramique dur (un canal muet) donne un balance de ±30 dB non significatif pour un
  « biais moteur » : ces signaux sont contrôlés séparément pour la **préservation du
  panoramique** (signe conservé, amplitude ≥ 0,8 dB) et exclus des moyennes de biais.
- La correction finale reste bornée à ±2,4 dB par bande et 0,60 dB/s : elle ne peut pas
  retourner un panoramique ni rattraper un morceau mixé très asymétrique.
- Ces tests sont des mesures de signal JVM ; aucune écoute n'a validé l'absence de
  coloration.


## 5. Résultat honnête V0.35

- La **télémétrie** de biais lent final est fortement réduite (|biais lent| moyen 1,60 / 2,10 /
  2,03 dB en V0.34 → **0,43 / 0,58 / 0,61 dB** en V0.35 sur le banc A/B).
- Sur le banc balance (8 signaux doux) : |biais| moyen **0,368 dB en DIRECTOR** (V0.34 0,452,
  V0.33 0,493 — amélioré) et **0,647 dB en DREAMSCAPE** (V0.34 0,721, V0.33 0,836 — amélioré),
  mais **0,516 dB en CINEMATIC** (V0.34 0,278 — dégradé) ; erreur absolue 1 s : 1,269 / 1,251 /
  1,283 dB (V0.34 1,236 / 1,295 / 1,318).
- Signal centré : biais signé **−0,56 / −0,68 / −1,15 dB** en V0.35 contre −0,34 / −0,03 /
  −1,32 dB en V0.34 : le biais DREAMSCAPE diminue de 0,17 dB mais reste à −1,15 dB, et
  DIRECTOR/CINEMATIC se dégradent. **L'objectif « centre stable ≤ 0,45 dB » n'est pas atteint.**
- Panoramique doux gauche préservé (+8,87 → +9,49 / +9,49 / +7,58 dB) ; pans durs conservés
  dans leur signe ; `stereo_movement` non aplati.
- Les corrections finales restent bornées (±2,4 dB, ≤ 0,60 dB/s) et power-neutral.
- Cause probable du résidu centré : la correction est gelée pendant les gestes (gate continu
  qui tombe à 0 dès |az| ≥ 0,55) et les gestes ne sont pas parfaitement symétriques en durée ;
  un biais résiduel de pan subsiste à l'échelle du morceau. Piste V0.36 : intégrateur de
  biais global hors gestes avec moyenne nulle garantie des gestes.
