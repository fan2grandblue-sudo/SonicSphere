# Voix et basses — V0.33 (§7, §8)

## 1. Voix : protection statique restaurée

### 1.1 Ce qui change

- **`midWetScale = 1` constant** : la modulation V0.32 `1 − 0,30·voiceSafe` du poids wet du porteur
  voix est supprimée ; `voiceSafe` reste calculé pour la télémétrie et la coordination mais ne
  module plus le wet voix (télémétrie `midWetScaleMean = 1,000` sur les 192 rendus).
- **Trims wet voix et aigu jamais réduits** : le garde-fou de crête ne baisse que la texture
  (largeur + air + réverbération) ; `wet_voice_min = 1,000` et `wet_high_min = 1,000` sur tous les
  rendus V0.33.
- **Dry core renforcé et fixe** : `dryBase = sqrt((1 − wetEff + 0,10).clamp(0,1))` (0,84–1,00) au
  lieu de `sqrt(1 − wetEff)` (0,54 en V0.32) : la voix est portée par un noyau sec présent à niveau
  constant, indépendant des gestes wet.
- **Moteur binaural d'origine restauré** (`BinauralExpansionUnitV033`) : ITD voix 0,45 ms, ITD
  ouvert 0,65 ms, power matching τ 40 ms borné 0,85–1,18, plafonds d'oreille proche 1,22/1,34,
  `voiceSafe` n'intervient plus dans l'ITD ni la distance ; l'essai de diffuseur allpass a été
  retiré (il dégradait la stabilité vocale).
- **Mouvements en présence de voix** : réduction 0,96 (DIRECTOR) / 0,94 (CINEMATIC, DREAMSCAPE)
  au lieu de 0,82 → la spatialisation n'est plus sacrifiée pour protéger la voix.
- **Directeur** : gestes à moyenne nulle → moins de dérive lente de la voix.

### 1.2 Résultats (16 items × 3 modes, moyenne)

| Voix p05 (dB) | DIRECTOR | CINEMATIC | DREAMSCAPE |
|---|---|---|---|
| V0.30 | −0,830 | −1,012 | −1,114 |
| V0.31 | −1,209 | −1,829 | −2,065 |
| V0.32 | −1,011 | −1,115 | −1,096 |
| **V0.33** | **−0,639** | **−0,838** | **−0,781** |
| Écart V0.33 − V0.30 | **+0,191 dB** | **+0,174 dB** | **+0,333 dB** |
| Écart V0.33 − V0.32 | **+0,371 dB** | **+0,277 dB** | **+0,315 dB** |

- Δ bande voix 300–3400 Hz (étage) : moyenne **+0,59 / +0,77 / +0,91 dB** (V0.32 : +0,09 / +0,25 /
  +0,36 ; V0.30 : +0,35 / +0,43 / +0,45) ; minimum par rendu **−0,28 / −0,32 / −0,33 dB**
  (V0.32 : −0,37 / −0,42 / −0,43 ; V0.30 : −0,12 / −0,19 / −0,25). La V0.33 fait mieux que V0.32
  sur la moyenne et le minimum, et mieux que V0.30 en moyenne et en p05 ; sur le pire rendu isolé
  de la bande voix, V0.30 reste 0,08–0,16 dB au-dessus (limite documentée).
- Δ bande voix brute (gain global, sans normalisation) : +0,77 / +1,04 / +1,22 dB.
- Pas vocal max (100 ms) : **2,20 / 2,77 / 3,27 dB** (V0.32 : 1,86 / 2,74 / 3,11 ; V0.30 : 1,82 /
  2,42 / 2,77). Écart résiduel assumé : la V0.33 garde des gestes plus amples et aucune
  modulation `midWetScale` ; les tests bornent à V0.32 + 0,35 dB et V0.30 + 0,55 dB par mode
  (réel : +0,34/+0,03/+0,17 et +0,38/+0,35/+0,50).
- Pire voix p05 par item (CINEMATIC) : −6,43 dB (`compressed_mix`), −3,76 (`electronic_dense`),
  −2,02 (`sudden_transitions`), −0,16 (`voice_only`, V0.32 −0,65, V0.30 +0,04).

### 1.3 Matériaux encore sous V0.30 en p05 (CINEMATIC)

| Matériau | V0.30 | V0.32 | V0.33 | Écart V0.33 − V0.30 |
|---|---|---|---|---|
| `compressed_mix` | −5,31 | −5,98 | −6,43 | −1,12 |
| `electronic_dense` | −3,19 | −2,69 | −3,76 | −0,57 |
| `sudden_transitions` | −1,60 | −1,56 | −2,02 | −0,42 |
| `voice_only` | +0,04 | −0,65 | −0,16 | −0,20 |

Ces quatre matériaux restent sous V0.30 sur ce critère local alors que la moyenne par mode bat
V0.30 et V0.32 ; limite documentée dans `LIMITS_V033.md`.

## 2. Basses : impact et continuité

- Bus basse `< 180 Hz` (LR4) hors wet, hors côté, hors réverbération, hors trim de reste.
- Tasseur transitoire uniquement (0,88 FS, plancher 0,84 = −1,51 dB, crête > 2,40 × RMS lente
  τ 0,30 s, relâche 20 ms) : actif **7,4 %** des blocs (V0.32 7,6 %), pire réduction par rendu
  −1,51 dB en moyenne (V0.32 −1,72 dB).
- Δ sub 20–60 Hz : **−0,38 / −0,40 / −0,43 dB** (V0.30 : −0,47 / −0,50 / −0,51 ; V0.32 : −0,39 /
  −0,41 / −0,43) → mieux que V0.30, égal à V0.32.
- Δ 60–180 Hz : **−0,34 / −0,37 / −0,36 dB** (V0.30 : −0,52 / −0,57 / −0,58 ; V0.32 : −0,47 /
  −0,53 / −0,52) → **+0,13 à +0,17 dB** de mieux qu'en V0.32, +0,19 à +0,22 dB de mieux qu'en
  V0.30.
- Crête de la bande 60–180 Hz : delta +0,21 / +0,32 / +0,34 dB par rapport à l'entrée (le dry core
  plus présent restitue mieux les crêtes de basses) ; crête large bande +0,87 / +1,03 / +1,08 dB
  (mix plus plein, crête finale bornée à 0,970 FS).
- Basses jamais tassées par le limiteur du bus reste (route séparée) ; sous-bande 20–60 Hz non
  affectée par la profondeur simulée (test de profondeur : |Δ| 0,21 dB).
- Tests : `V033StageTest.bassTamerIsTransientSelectiveNotAStaticCut` (basse tenue intacte, burst
  tassé puis relâché), `V033AbComparisonTest` (Δ sub et Δ 60–180 ≥ V0.30 − 0,02, tasseur < 15 %
  des blocs), `V033SpatialTest` (sub insensible à la distance).
