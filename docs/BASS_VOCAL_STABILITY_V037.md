# Stabilité basses / voix V0.37

Fichiers : `docs/measurements/v037/bass_vocal_v037.csv`,
`bass_vocal_stages_v037.csv`, WAV `bv_*` (11 signaux × modes), graphiques
`charts/bass_vocal_v037.svg` et `charts/bass_vocal_stages_v037.svg`.

## 1. Cause de la voix « derrière les basses »

1. **Garde de crête pleine bande** : chaque transitoire de basses déclenchait une baisse de gain
   appliquée à tout le spectre, donc à la voix (voir `PEAK_GUARD_ANALYSIS_V037.md`, config D :
   −1,334 dB, 111 déclenchements).
2. **Limiteur de repos (rest bus)** : le limiteur pleine bande réagissait aussi aux crêtes basses
   avant recombination.
3. **Spatialisation de la voix** : l'ITD voix créait des creux de niveau ; la réduction de mouvement
   voix jusqu'à −32 % en V0.36 ne suffisait pas à stabiliser le timbre.

## 2. Corrections

- **Limiteur basses à look-ahead** sur le bus basses avant recombinaison :
  `LOW_MIX_CEIL = 0.94`, `LOW_CREST_GATE = 2.00` sur RMS lente 0,3 s, `LOW_LIMIT_FLOOR = 0.50`,
  attaque 1 ms, relâchement 50 ms, look-ahead 64 échantillons. Il n'agit que si la basse domine la
  somme (`|low| > 0,85·|rest|`) et que la crête du reste est sous le plafond : la voix n'est pas
  atténuée avec la basse.
- **ITD voix désactivé** (`ITD_GAIN_VOICE = 0.0`), panoramique voix 40 ms.
- **Échelles voix** : `VOICE_BODY_SCALE=0.93`, `VOICE_HIGH_SCALE=0.62`, `VOICE_AIR_SCALE=0.72`,
  `VOICE_ORBIT_SCALE=0.98`, `VOICE_WIDE_SCALE=0.96`, `VOICE_MOTION_MAX_REDUCTION=0.30`.

## 3. Résultats par mode (11 signaux synthétiques)

| Mode | Variation voix hors démarrage V0.34 / V0.36 / **V0.37** (dB) | Variation voix brute V0.34 / V0.36 / **V0.37** (dB) | Δ voix V0.37 (dB) | Δ basses V0.34 / V0.36 / **V0.37** (dB) | TP V0.37 | Limiteur basses V0.37 |
|---|---|---|---|---|---|---|
| DIRECTOR | 2,127 / 1,927 / **1,875** | 2,224 / 2,498 / **2,117** | — | −0,278 / −0,175 / **−0,266** | 0,9796 | 20,4 % max −1,38 dB |
| CINEMATIC | 2,614 / 2,208 / **2,291** | 2,676 / 2,738 / **2,461** | — | −0,383 / −0,207 / **−0,283** | 0,9797 | 22,4 % max −1,58 dB |
| DREAMSCAPE | 3,166 / 3,158 / **3,103** | 3,179 / 3,529 / **3,231** | — | −0,351 / −0,163 / **−0,237** | 0,9797 | 22,2 % max −1,75 dB |

- La stabilité voix V0.37 est **meilleure que V0.34 dans les trois modes** (critère P0) et meilleure
  que V0.36 en brut ; en CINEMATIC/DREAMSCAPE la variation lissée est légèrement au-dessus de V0.36
  (2,291 vs 2,208 ; 3,103 vs 3,158 — DREAM meilleur que V0.36), mais sous V0.34.
- Les basses sont **mieux conservées que V0.34** dans les trois modes (Δ −0,237 à −0,283 dB contre
  −0,351 à −0,383 dB), mais un peu moins qu'en V0.36 (écart 0,05 à 0,09 dB) : le limiteur basses
  échange une petite part de niveau contre la stabilité de la voix et la restauration spatiale.

## 4. Audit par étage (moyenne 11 signaux, chaîne V0.37)

| Étage | Δ voix (dB) | Δ basses (dB) | Variation voix (dB) | TP max |
|---|---|---|---|---|
| 1 source | 0,000 | 0,000 | 0,000 | 0,5511 |
| 2 bandes dry (filtres) | −0,494 | −0,433 | 2,091 | 0,9809 |
| 3 spatial + gardes internes (pré-TP) | +1,457 | +0,048 | 2,625 | 1,7925 |
| 4 après garde TP / limiteur | +1,222 | −0,192 | 2,877 | 0,9816 |
| 5 finale chaîne | +1,331 | −0,207 | 2,208 | 0,9693 |

L'étage 3 montre que la spatialisation rajoute de l'énergie voix (+1,46 dB) mais crée des crêtes
pré-garde (1,79) que la garde finale et le limiteur ramènent sous 1,0 ; l'étage 2 montre la perte
des filtres de séparation dry (−0,43 dB basses).

## 5. Limites

- Banc synthétique ; pas de voix chantée réelle ni de morceaux originaux.
- Le limiteur basses reste actif 20–22 % du temps sur ces signaux riches en basses ; sur un mix
  très compressé il peut réduire davantage (voir `LIMITS_V037.md`).
- CINEMATIC et DREAMSCAPE : variation voix lissée 0,08 dB au-dessus de V0.36 (mais sous V0.34).
