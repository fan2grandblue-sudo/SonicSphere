# Balance stéréo adaptative — V0.33 (§2 de la mission)

## 1. Principe

La V0.33 ne recentre **jamais** l'original. Elle compense uniquement le déséquilibre que Sonic
Sphere introduit lui-même, sur les seules couches spatialisées (wet), de façon progressive, bornée,
réversible et cohérente en puissance. Le dry (noyau de l'original) traverse la scène sans
contre-poids.

### 1.1 Analyse permanente (`StereoBalanceV033`)

- Entrées : puissances L/R du wet **après side boost** (ce qui est réellement entendu), recalculées
  à chaque bloc de 256 échantillons.
- Estimation lente de la balance wet : `wetBalanceDb = 10·log10(wetL²/wetR²)` (τ 1,2 s).
- Estimation du **pan calme** : l'estimateur n'est mis à jour que lorsque les trois azimuts
  appliqués sont < 0,30 (τ 2,0 s). Les gestes intentionnels (mouvements, balayages) ne sont donc
  pas interprétés comme un biais.
- Mise à jour continue quand du wet est présent ; sans wet, la correction revient à 0.
- Diagnostic : `wetBalanceInstDb` (dernier bloc), part de blocs calmes (`balanceQuietPct`).

### 1.2 Contre-poids

- Cible : `correction = wetBalanceDb` (positif = wet gauche → baisse L, monte R), lissée τ 0,5 s,
  slew ≤ 0,80 dB/s, bornée **±2,0 dB**.
- Gains **power-neutral** : `gainL = 10^(+corr/40)`, `gainR = 10^(−corr/40)` → `gainL·gainR = 1`
  exactement (aucun gain ou perte de puissance wet).
- Appliqué au wet après le side boost ; le dry et les basses ne sont jamais touchés.
- Le side boost est appliqué séparément au dry et au wet (`dm ± ds`, `wm ± ws`) pour que le
  contre-poids porte sur une balance wet exacte.

### 1.3 Suppression du biais à la source (étage)

- `azBiasMid/High/Air` : moyenne lente (τ 2,0 s) de la commande d'azimut par couche, bornée
  ±0,60, soustraite avant le moteur binaural (`azApply = curAz − azBias`, borné ±1,05).
- Un geste symétrique complet (moyenne nulle, durée ≥ quelques τ) n'est pas modifié ; seul le
  résidu d'un geste partiel ou interrompu est annulé, progressivement et de façon réversible
  (la moyenne décroît vers 0 quand la commande revient à 0).
- Les gestes V033 sont à moyenne nulle (`m1/m2` centrés), la télémétrie `tAz` publie l'azimut
  réellement appliqué.

## 2. Résultats — 10 signaux de balance (6 s, mono/stéréo, 4 versions, 3 modes)

Banc `V033BalanceTest` : 10 signaux × 4 versions × 3 modes = **120 rendus** via `V033Chain`
(`SmartEngine → EngineCore → étage → limiteur 0,97`), mesure sur le signal **final** (fenêtres
50 ms / 0,5 s), `balance_v033.csv`.

| Signal | Intention | Sortie V0.33 DIR / CINE / DREAM (dB) | |Biais| moyen V0.33 (dB) | Corr. sortie | Side sortie | Traj. (corr.) |
|---|---|---|---|---|---|---|
| `centered` | centre | −0,09 / −0,23 / −1,07 | 0,07 / 0,31 / 1,50 | 0,94 / 0,79 / 0,67 | 2,9 / 10,5 / 16,7 % | — |
| `mono_music` | centre | +0,08 / −0,47 / −0,28 | 0,09 / 0,10 / 0,75 | 0,97 / 0,85 / 0,68 | 1,8 / 7,7 / 15,8 % | — |
| `correlated_strong` | centre | +0,20 / +0,14 / −0,72 | 0,05 / 0,43 / 1,43 | 0,94 / 0,79 / 0,68 | 2,9 / 10,5 / 16,3 % | — |
| `pan_left_hard` | pan dur G | +19,9 / +17,4 / +15,4 | (entrée +160,6) | −0,30 / −0,34 / −0,28 | 53 / 55 / 55 % | conservé G |
| `pan_right_hard` | pan dur D | −20,2 / −17,1 / −14,3 | (entrée −160,6) | −0,34 / −0,43 / −0,50 | 53 / 56 / 59 % | conservé D |
| `pan_left_soft` | pan doux G (+8,87) | +10,5 / +10,2 / +9,0 | 1,93 / 1,52 / 0,51 | 0,83 / 0,32 / 0,35 | 27 / 41 / 39 % | signe conservé |
| `voice_center_inst_off` | voix centre, instr. décentrés (+3,23) | +2,87 / +3,20 / +2,92 | 0,50 / 0,45 / 0,69 | 0,59 / 0,43 / 0,33 | 22 / 30 / 34 % | 0,88 / 0,77 / 0,72 |
| `voice_offcenter_instruments` | voix centre, instr. décentrés (+3,61) | +3,21 / +3,18 / +2,70 | 0,49 / 0,19 / 0,84 | 0,70 / 0,62 / 0,58 | 17 / 21 / 22 % | 0,84 / 0,74 / 0,74 |
| `stereo_movement` | mouvement original (−0,68, exc. 27,6) | −0,83 / −0,55 / −1,36 | 0,48 / 0,24 / 0,62 | 0,51 / 0,24 / 0,26 | 24 / 38 / 37 % | **0,99 / 0,97 / 0,97** (exc. 31 / 34 / 30) |
| `phase_diff` | quadrature (corr. entrée ≈ 0) | +0,10 / −0,01 / +0,70 | 0,19 / 0,11 / 0,84 | **−0,14 / −0,16 / −0,23** | **57 / 58 / 61 %** | — |

Synthèse (moyenne 30 rendus par version) : |balance| moyen 5,90 (V030) / 6,00 (V032) / **5,30 dB
(V033)** ; sur les 8 signaux hors pans durs, |biais| moyen 0,696 (V030) / 0,749 (V031) / 0,629
(V032) / **0,596 dB (V033)**.

### Contre-poids observé (télémétrie)

- Correction maximale par rendu : **1,00–2,00 dB** (plafond ±2,0 respecté, moyenne max 1,27 / 1,35 /
  1,20 dB) ; active sur **30/30** rendus V0.33 (> 0,05 dB).
- Balance wet moyenne : −0,05 / −0,28 / −0,15 dB ; biais moteur résiduel (sortie − entrée, wet
  seul) : −0,06 / −0,07 / −0,01 dB.

## 3. Ce qui est préservé (et vérifié par tests)

- **Pans durs** : même côté, ≥ 14 dB (entrée 160 dB → la scène ajoute du wet dans l'oreille
  opposée, sans jamais rapprocher du centre ni inverser le signe).
- **Pan doux gauche** : reste à gauche (≥ 9 dB), écart à l'entrée ≤ 2,0 dB (10,5 / 10,2 / 9,0 vs
  8,87 — le mode DREAMSCAPE est le plus proche de l'entrée).
- **Mouvement stéréo original** : corrélation de trajectoire **0,97–0,99**, excursion conservée
  (29,9–34,2 dB vs 27,6 en entrée) ; le mouvement n'est pas récentré.
- **Voix centrée + instruments décentrés** : biais |≤ 0,84 dB|, trajectoire 0,72–0,88 ; la voix
  n'est pas verrouillée au centre (elle suit les gestes), le déséquilibre d'ensemble est borné.
- **Mono / fortement corrélé** : |balance| ≤ 0,72 dB hors DREAMSCAPE centré ; pas de focus
  artificiel ajouté (V033 fait mieux que V032 sur `centered` : 0,23 vs 0,68 dB en CINEMATIC).
- **Différences de phase** : aucune recentrage forcé — corrélation finale −0,14 / −0,16 / −0,23,
  énergie side 57–61 %, |balance| ≤ 0,70 dB.

## 4. Limites

- **DREAMSCAPE biais résiduel** sur les signaux centrés : |biais| moyen 1,50 dB (`centered`) et
  1,43 dB (`correlated_strong`), V0.32 faisait 1,47 / 1,44 dB. Le contre-poids est volontairement
  borné à 2 dB et l'estimateur n'agit que sur le wet : le biais propre du mode (orbites amples,
  side 6 dB, air) n'est pas annulé. Documenté dans `LIMITS_V033.md`.
- **Pans durs** : la balance d'entrée (160 dB) n'est pas une cible réaliste ; la sortie reste très
  latéralisée (14–20 dB).
- Le contre-poids agit sur le wet uniquement : un déséquilibre entièrement porté par le dry n'est
  pas corrigé (choix : ne jamais modifier l'image stéréo originale).
- Mesures JVM desktop, sans écoute humaine, sans séparation de sources.
