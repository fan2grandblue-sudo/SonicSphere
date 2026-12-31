# Balance stéréo adaptative V0.34

## Problème (audit V0.34)

En V0.33, la balance n'était corrigée que sur le **bus wet**. Le cœur dry (voix, basses), les
filtres finaux, le limiteur et la réverbération pouvaient laisser un biais final résiduel,
variable selon le mode et le matériau. Aucune mesure ne séparait le biais d'origine (panoramique
volontaire) du biais introduit par le moteur.

## Principe : 4 points de mesure, 2 bandes, 1 servo final

`StereoBalanceV034` (nouveau, utilisé par `MusicSpatialStageV034`) mesure à chaque bloc :

| Point | Grandeur | Utilisation |
|---|---|---|
| 1. Original | `inputBalanceDb = 10·log10(ΣL²/ΣR²)` sur les échantillons d'entrée | référence, jamais corrigée |
| 2. Wet | `wetBalanceDb` (bus spatial seul) | correction wet V0.33 conservée (`±2,0 dB`, puissance neutre) |
| 3. Traitements | énergies L/R par bande de la **sortie finale réelle** (basses + reste limité) comparées à l'entrée d'origine | estimation du biais moteur (out − in) |
| 4. Sortie finale | `finalBalanceDb = 10·log10(ΣL²/ΣR²)` de la sortie finale réelle | télémétrie |

Deux bandes : **basse/médium < 1,4 kHz** et **aigu > 1,4 kHz** (filtres IIR 2×2 sur les canaux
d'entrée et de sortie du mix). Pour chaque bande :

```
biais_bande   += (k_biais) · clamp(10·log10(outL²/outR²) − 10·log10(inL²/inR²), −12, +12 dB)
cible_bande    = clamp(−biais_bande, ±2,4 dB)
correction     = slew_limit(correction → cible_bande, lissage τ = 0,35 s, pente ≤ 0,60 dB/s)
gains finaux   : L × 10^(+correction/40), R × 10^(−correction/40)   (puissance neutre)
```

Points clés :
- **Seuil de bande** : une bande n'alimente le biais que si son énergie représente ≥ 2 % de la
  sortie (évite d'estimer du bruit de quantification dans une bande vide).
- **Garde de quietude** : le biais n'est mis à jour que si **toutes** les commandes d'azimut sont
  dans `|az| ≤ 0,30` (`QUIET_PAN`, pan « calme ») et que la scène spatiale est active. Quand le
  directeur déplace volontairement la scène, le biais et la correction sont **gelés** : un
  mouvement volontaire n'est jamais annulé.
- **Mesure sur le signal final réel** : l'entrée est mesurée par deux filtres passe-haut 2e ordre
  1,4 kHz indépendants (L et R), identiques au filtre de séparation de la sortie ; la sortie est
  mesurée après le mélange dry/wet, le limiteur de repos et l'ajout des basses (basses + reste
  limité), donc sur ce qui part réellement vers la sortie. La correction s'applique au bus reste
  (le grave non traité n'est pas modifié) et boucle en un bloc (5,3 ms à 48 kHz / 256) :
  estimation τ = 1,0 s (`BIAS_TAU_S`), lissage τ = 0,35 s, relaxation 2 s en silence.
- **Bandes de fréquence** : le servo corrige séparément basse/médium et aigu, ce qui laisse
  intacte une voix décentrée (médium) tout en recentrant un biais de haut-parleur artificiel, et
  inversement.
- **Progressif, borné, réversible** : pente maximale 0,60 dB/s (soit ~7 s pour atteindre ±2,4 dB),
  borne ±2,4 dB, relaxation vers 0 en silence (constante 2 s) et remise à zéro complète sur
  `reset()`. La correction est un simple gain par bande, puissance neutre (`gainL × gainR = 1`).
- **Côté wet** : la correction V0.33 reste active (`±2,0 dB`, pente 0,80 dB/s) et s'ajoute au
  servo final ; le side boost V0.34 est appliqué à 100 % au wet et à puissance 0,90 au cœur dry
  (élargissement symétrique, sans déplacement du centre).
- **Télémétrie** (`StageTelemetryV034`) : `finalBalanceDb`, `inputBalanceDb`, `in/outLow|HighBalDb`,
  `biasLow|HighDb`, `corrLow|HighDb`, `finalCorrectionActivePct`, `finalQuietPct`,
  `voiceMotionScale`.

## Ce que la V0.34 ne fait pas

- Elle ne recentre **pas** un panoramique volontaire : si le morceau est à gauche, l'entrée et la
  sortie restent à gauche (seul le biais *sortie − entrée* est corrigé).
- Elle ne prétend pas connaître l'intention du mixage : elle corrige uniquement un écart
  *introduit par le moteur* (sortie − entrée), mesuré quand la scène est calme.
- En cas de mouvement permanent (azimut jamais calmé), le biais n'est pas appris : le servo n'agit
  pas. C'est une limite assumée, vérifiée par `V034StageTest` (gel du biais hors quietude).

## Tests et mesures

- `V034StageTest.finalBalanceServoIsPerBandBoundedProgressiveQuietGatedAndReversible` : biais
  artificiel +3,98 dB dans la bande basse → correction → −2,4 dB bornée, pente respectée,
  puissance neutre, bande aiguë non touchée, gel hors quietude, réversibilité, silence, signe
  opposé sur la bande aiguë, reset.
- `V034BalanceTest.balanceSignalsBeforeAfterAllModes` : 10 signaux exigés (§2.3), 3 modes,
  V0.33 vs V0.34, rendu réel par `EngineCore`. CSV : `docs/measurements/v034/balance_v034.csv`.
- `V034AbComparisonTest` : colonnes `balance_*`, `final_balance_*`, `bias_*`, `corr_*` pour les
  16 matériaux × 4 versions × 3 modes (`docs/measurements/v034/ab_v034.csv`).

Résultats mesurés : voir `docs/AB_COMPARISONS_V034.md` et `docs/measurements/v034/balance_v034.csv`.
Aucune écoute humaine n'a été réalisée ; ces chiffres ne sont pas une validation perceptive.
