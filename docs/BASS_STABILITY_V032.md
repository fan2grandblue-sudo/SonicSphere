# Stabilité des basses V0.32 — tasseur sélectif de transitoires

## 1. Problème V031

En V031, le tasseur de basses agissait sur **tout bloc** dont le pic de la bande basse dépassait 0,88 FS (plafond 0,88, plancher 0,80 = −1,94 dB, relâche 120 ms), sans distinguer un transitoire d'un grave tenu. Sur le banc 16 items : actif **17,3 %** des blocs, et jusqu'à 99,7 % sur `brickwall_pop`, 68,3 % sur `powerful_bass`, 13,3 % sur `hot_bass_voice`. Le tassement modulait aussi le niveau du reste par le rider RMS (résolu sur le low tassé).

## 2. Mécanisme V032 (`MusicSpatialStageV032`)

- **Split et bus bas inchangés** : LR4 180 Hz (scène = 2 HP, bas = 2 LP, somme plate), `lowOut = LP4(180) + (bassF − 1)·LP2(100)` avec `bassF ≤ 1` : **coupure seule**, trim statique 0 dB dans les directives V032.
- **Tasseur sélectif** :
  - seuil de crête `BASS_TAMER_CEIL = 0,88 FS` sur le pic du bloc de `lowOut` ;
  - critère de transitoire : `lowPeakBlock > BASS_TAMER_CREST (2,20) × slowRms`, où `slowRms = sqrt(lowSlow2)` est la RMS lente du low (τ 0,30 s) **avant** le bloc ; un master brickwall dont le low est continuellement chaud ne déclenche donc plus le tasseur ;
  - gain cible `(0,88 / lowPeakBlock)` borné au plancher `BASS_TAMER_FLOOR = 0,82` (−1,72 dB) ; attaque immédiate (le gain du bloc s'applique avec rampe intra-bloc depuis le gain précédent), relâche τ 20 ms par bloc.
- **Rider RMS résolu sur le low NON tassé** : le gain `g` du rider (0,86–1,03, τ 0,5 s) est solutionné contre `lowTot` avant tassement et le low tassé n'entre pas dans le calcul ; sortie = `low_tassé + g · reste`. Le tassement des basses ne module donc jamais le niveau du reste (voix comprise).
- **Basses jamais touchées par le garde-fou wet ni par le protecteur de crête du bus reste** : ces deux mécanismes n'agissent que sur `lowOut` exclu (bus reste = dry + orbite + texture).

## 3. Résultats mesurés (moyenne 16 items)

| Indicateur | V030 DIR / CINE / DREAM | V031 DIR / CINE / DREAM | V032 DIR / CINE / DREAM |
|---|---|---|---|
| Δ sub 20–60 Hz (sortie − entrée) | −0,467 / −0,502 / −0,508 dB | −0,388 / −0,388 / −0,405 dB | **−0,388 / −0,414 / −0,426 dB** |
| Δ basses 60–180 Hz | −0,517 / −0,571 / −0,581 dB | −0,489 / −0,567 / −0,558 dB | **−0,474 / −0,527 / −0,516 dB** |
| Δ crête basses (sortie − entrée) | +0,165 / +0,242 / +0,241 dB | +0,079 / +0,174 / +0,175 dB | +0,095 / +0,211 / +0,186 dB |
| Tasseur actif (% blocs) | 0 % | 17,3 % | **7,6 %** |
| Tasseur : réductions actives | — | — | `brickwall_pop` 66,7 % (V031 99,7 %), `powerful_bass` 17,6 % (V031 68,3 %), `hot_bass_voice` 2,5 % (V031 13,3 %) |
| Tassement max | — | −1,94 dB (plancher 0,80) | −1,72 dB (plancher 0,82) |

Lecture : le sub et le grave 60–180 Hz sont **mieux préservés que V030** dans les trois modes (−0,39/−0,41/−0,43 vs −0,47/−0,50/−0,51 dB en sub ; −0,47/−0,53/−0,52 vs −0,52/−0,57/−0,58 dB en 60–180 Hz), et le tasseur agit deux fois moins souvent qu'en V031, presque exclusivement sur les vrais transitoires.

## 4. Limites

- Le critère de crête (> 2,2 × RMS lente) est une heuristique : sur un morceau dont le grave est déjà très dynamique et fort, le tasseur peut encore agir plusieurs blocs de suite ; sur `brickwall_pop` il agit 66,7 % des blocs (contre 99,7 % en V031).
- Le plancher 0,82 (−1,72 dB) est volontairement modeste ; un transitoire extrême au-delà est laissé au limiteur moteur.
- Aucune mesure d'écoute : la conservation du niveau sub/grave ne garantit pas l'absence de perception de pompage sur les cas extrêmes.
