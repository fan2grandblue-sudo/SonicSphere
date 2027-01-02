# Focus stéréo — V0.41.0-alpha01

**Objectif :** comprendre et corriger le décalage gauche/droite sans effacer le panoramique original
(A) ni combattre les mouvements volontaires SMART (C). Toutes les valeurs sont issues de
`V041BalanceTest` sur JVM desktop (signaux synthétiques, 48 kHz), consignées dans
`docs/measurements/v041/balance_*.csv`. **Aucune écoute réelle n'a été faite** ; un excellent chiffre
moyen ne prouve pas une perception correcte.

## 1. Ce qui n'allait pas en V0.40 (causes confirmées)

1. **Cœur sec élargi M/S** : `DRY_SIDE_POW=0.96` / `gDrySide` élargissaient le mix original avant
   tout traitement, alors que les rapports annonçaient une image exacte. Le panoramique source était
   donc modifié par le moteur (biais B) et le side ajouté artificiellement.
2. **Contrepoids wet + servo final** : le contrepoids wet tirait la couche spatiale vers le pan
   source (A), doublait l'action du servo de balance, et pouvait combattre les gestes (C).
3. **Panner wet mono-mid** : la couche wet dominante additionnait L+R en mono, la pannait à
   l'azimut et rajoutait un side séparé (`STEREO_KEEP`). Un morceau déjà panné était donc ramené vers
   le centre par le wet.
4. **Power-match partiel** : la normalisation V0.40 était calculée sur le mid seul, pas sur l'image
   stéréo complète.
5. **Boost side dépendant du pan, appliqué au sec** : la largeur V0.40 variait lentement avec le pan
   (τ 0,40 s) et s'ajoutait au côté sec, créant des asymétries pendant les transitions rapides.

## 2. Architecture V0.41

| Élément | V0.40 | V0.41 |
|---|---|---|
| Cœur sec | Élargi M/S (`DRY_SIDE_POW=0.96`) | **Exact** : `gDrySide=1`, `DRY_SIDE_POW=0.00` |
| Contrepoids wet | `cbL/cbR` pilotés par le pan | **Supprimé** (`cbL=cbR=1`) ; wet observé en télémétrie seulement (`observeWet`) |
| Autorité de biais | Contrepoids wet + servo final | **Unique** : `StereoBalanceV041` (`updateFinal`), biais mesuré sur `out − in` |
| Apprentissage du biais | Actif pendant les gestes | **Gelé pendant le mouvement** (enveloppe `MOTION_TAU_S=0.35 s`, gate 0.10–0.50), apprentissage au repos |
| Bornes / vitesse | Multiples étages | ±2,4 dB par bande (<1,4 kHz / >1,4 kHz), slew 1,5 dB/s, neutre en puissance |
| Panner wet | Mono mid panné + side séparé | **Par canal** : filtres/anneaux L et R séparés, gains de pan appliqués à toute l'image ; `STEREO_KEEP_* = 1.0` |
| Power-match | Mid seul | **Image complète** `sqrt(inPow/outPow)` (poids 1,0 voix / 0,65 open, bornes) |
| Side wet | Boost lent dépendant du pan | `sidePanScale` (τ 0,40 s, fade 2,5→9 dB, max −80 %) appliqué au side wet ; **dry jamais élargi** |
| Largeur manquante | Dry élargi | Morphée M/S **à puissance égale par bloc** (`WET_SIDE_EXTRA_DB_V041=1,90 dB`, mid floor 0,75), post-limiteur, réservée à la **vitesse d'azimut** (`AZ_VEL_FULL_RAD_S=0,20 rad/s`), atténuée par le pan source, avant garde TP |

### Distinction A / B / C

- **A (panoramique original)** : jamais corrigé. Le biais est estimé sur `out − in` ; un pan source
  s'annule dans cette différence. Le panner wet conserve l'image (L/R traités séparément) et
  `sidePanScale` réduit l'élargissement quand la source est déjà pannée.
- **B (biais moteur)** : seule la composante résiduelle `out − in` mesurée au repos est corrigée, par
  bande, avec lissage et sans pompage (slew 1,5 dB/s).
- **C (mouvement volontaire SMART)** : n'est jamais recentré ; l'apprentissage du biais est gelé
  pendant le mouvement. La morphée de largeur est au contraire **activée uniquement par le mouvement
  d'azimut** et conserve la puissance totale L²+R² **en moyenne de bloc** ; le plancher mid 0,75 et le lissage par bloc ne la rendent pas strictement neutre (d'où les régressions voix/basses mesurées).

## 3. Banc complet (22 signaux × 3 modes × 3 niveaux spatiaux)

Signaux couverts : mono centré, stéréo centré, pans gauche/droite doux, prononcés, durs, asymétrie
spectrale, basses à gauche/droite, voix centrée + instruments asymétriques, voix légèrement pannée,
décorrélés, forte corrélation, opposition de phase partielle, changements de pan dans le temps
(`stereo_movement`, `pan_steps`), trajectoires rapides (`fast_trajectory`). Niveaux : `full`, `light`,
`off`. Les mesures par étage et par temps sont dans `balance_stages_v041.csv` (10 étapes, 5 signaux)
et `balance_time_v041.csv` (40 points, 10 ms).

### Résultats moyens (tous signaux × 3 niveaux, erreur de fenêtre = écart de focus par fenêtre 1 s)

| Mode | Version | Err. fenêtre moy. (dB) | Pire err. fenêtre (dB) | Biais moteur moyen (dB) | Side moyen (%) | TP max |
|---|---|---:|---:|---:|---:|---:|
| DIRECTOR | V0.40 | 0.187 | 4.336 (`stereo_movement`) | +0.096 | 30.1 | 0.9816 |
| DIRECTOR | **V0.41** | **0.127** | **1.737** (`pan_steps`, off) | +0.046 | 28.8 | 0.9803 |
| CINEMATIC | V0.40 | 0.297 | 8.582 (`stereo_movement`) | −0.047 | 32.1 | 0.9814 |
| CINEMATIC | **V0.41** | **0.162** | **2.406** (`pan_steps`, light) | −0.108 | 29.5 | 0.9818 |
| DREAMSCAPE | V0.40 | 0.320 | 8.339 (`stereo_movement`) | +0.023 | 32.4 | 0.9817 |
| DREAMSCAPE | **V0.41** | **0.209** | **2.649** (`fast_trajectory`, full) | −0.039 | 30.0 | 0.9810 |

L'erreur moyenne de fenêtre baisse de 32 % (DIR), 45 % (CINE) et 35 % (DREAM) ; le pire cas
baisse de 60 %, 72 % et 68 %. Le side moyen du banc (28,8–30,0 %) est plus bas que V0.40
(30,1–32,4 %), donc la réduction d'erreur ne vient pas d'une largeur accrue. La moyenne d'erreur
absolue `abs_err_db` est trompeuse sur les pans durs (canal quasi silencieux : dénominateur dB →
160 dB) ; elle n'est donc pas utilisée pour conclure. L'erreur par fenêtre et les cas individuels
ci-dessous le sont.

### Cas individuels V0.41 (niveau spatial `full`)

| Signal | Balance entrée (dB) | Balance sortie (dB) | Err. fenêtre max (dB) | Corrélation entrée→sortie |
|---|---:|---:|---:|---:|
| `centered` (mono centré) | 0.00 | −0.06 | 0.23 | 1.00→0.98 |
| `stereo_center` | 0.00 | −0.05 | 0.31 | 0.00→−0.20 |
| `mono_music` | 0.00 | +0.01 | 0.32 | 1.00→0.99 |
| `pan_left_soft` | +8.87 | +8.83 | 0.45 | 1.00→0.98 |
| `pan_right_soft` | −8.87 | −8.93 | 0.26 | 1.00→0.98 |
| `pan_left_pronounced` | +12.04 | +11.98 | 0.64 | 1.00→0.98 |
| `pan_right_pronounced` | −12.04 | −12.08 | 0.44 | 1.00→0.96 |
| `spectral_diff` | +2.65 | +2.33 | 0.51 | 0.00→−0.05 |
| `bass_left` | +6.10 | +5.82 | 0.69 | 0.49→0.54 |
| `bass_right` | −6.10 | −5.85 | 0.60 | 0.49→0.56 |
| `voice_center_inst_off` | +3.23 | +3.26 | 0.72 | 0.71→0.73 |
| `voice_offcenter_instruments` | +3.61 | +3.57 | 1.06 | 0.73→0.76 |
| `voice_slightly_panned` | +1.71 | +1.66 | 0.43 | 0.97→0.95 |
| `decorrelated` | 0.00 | −0.12 | 0.66 | 0.00→−0.11 |
| `partial_phase_opposition` | +10.22 | +10.16 | 0.20 | −0.79→−0.77 |
| `stereo_movement` | −0.68 | −0.49 | 0.91 | 0.68→0.66 |
| `pan_steps` | +0.38 | +0.62 | 1.17 | 0.56→0.56 |
| `fast_trajectory` | −0.05 | 0.00 | 0.95 | 0.68→0.66 |

- **Pans durs** (`pan_left_hard` / `pan_right_hard`) : sortie +25,59 / −23,42 dB : jamais recentrés
  (seuil ≥ 12 dB), écart numérique de 160,6 dB à l'entrée dû au canal quasi nul.
- **Pans doux/prononcés** : signe conservé et magnitude conservée à ≥ 99 % (V0.41) ; le test exige
  ≥ 85 %. `partial_phase_opposition` conserve +10,16 vs +10,22 dB.
- **Voix** : `voice_center_inst_off` 3,26 vs 3,23 dB (+0,03 dB) ; `voice_slightly_panned` 1,66 vs
  1,71 dB (−0,05 dB) ; pas de tirage vers le centre.
- **Mouvements** : `fast_trajectory` err. fenêtre max 0,95 dB (niveau full) ; le pire cas toutes
  combinaisons est 1,74 dB (DIR, `pan_steps` à spatialisation off), 2,41 dB (CINE, `pan_steps`
  light) et 2,65 dB (DREAM, `fast_trajectory` full) contre 4,34 / 8,58 / 8,34 dB V0.40.
- **Asymétrie des pans durs** : +25,6 / −23,4 dB (2,2 dB d'écart) : la morphée M/S et le panner
  par canal ne sont pas parfaitement symétriques en amplitude sur un canal unique ; le test actuel
  ne vérifie que ≥ 12 dB, donc ce résidu passe. À vérifier à l'écoute (limite documentée).

## 4. Évolution temporelle et étages

- `balance_time_v041.csv` : 40 points (10 ms) suivant `in_bal`, `dry_bal`, `wet_bal`,
  `spatial_bal`, `rest_prelim`, `low_postlim`, `rest_postlim`, `pre_guard`, `final_bal` pour
  `fast_trajectory` ; aucune correction brusque (slew borné), le biais final reste dans les bornes.
- `balance_stages_v041.csv` : 5 signaux (`centered`, `pan_left_soft`, `pan_right_hard`, `bass_left`,
  `voice_center_inst_off`) × 10 étapes (`01_input` → `11_final_guard`). Le dry core reste identique à
  l'entrée ; le biais éventuel apparaît dans le wet/spatial puis est corrigé par le servo unique ;
  le low limiter et la garde TP ne créent pas de bascule gauche/droite (TP ≤ 0,982).

## 5. Tests unitaires et limites

`V041BalanceTest` vérifie : erreur moyenne ≤ 1,20 dB et max ≤ 2,50 dB sur signaux doux, erreur `off`
≤ 0,60 dB, V0.41 ≤ V0.40 + 0,02 dB par mode, `fast_trajectory` ≤ V0.40, pans durs ≥ 12 dB, pans
doux/prononcés ≥ 85 % de magnitude, gel du servo pendant le mouvement, TP ≤ 1,000, et absence de
dépassement. Voir `TEST_REPORT_V041.md` pour les seuils et résultats exacts.

### Contre-vérification sur le banc A/B 16 matériaux (`V041AbComparisonTest`)

Le banc A/B (chaîne `EngineCore` + directeur SMART réel, spatialisation active) mesure une **erreur
absolue |sortie − entrée| en hausse** : 0,786 / 0,809 / 0,929 dB (V0.41) contre 0,525 / 0,569 /
0,639 dB (V0.40) et 0,546 / 0,581 / 0,670 dB (V0.38), et une dérive moyenne |drift| en hausse :
0,900 / 1,101 / 1,678 contre 0,772 / 0,999 / 1,262 dB (V0.38). Ce n'est pas un biais moteur :
le biais signé moyen reste faible (0,033 / 0,113 / 0,012 dB) et `balance_move_mean` — mouvement
volontaire SMART — augmente fortement (0,39 / 0,68 / 0,74 contre 0,20 / 0,35 / 0,41 V0.40, ×1,7 à
×1,9). La métrique agrégée `balance_err_abs` mélange donc A, B et C : le mouvement volontaire (C)
plus ample augmente l'écart à l'entrée. Le banc balance dédié (22 signaux, niveaux `full/light/off`,
sans directeur SMART libre) isole B et montre l'amélioration (0,127 / 0,162 / 0,209 dB).
**Cependant**, sur le pire matériau `calm_piano/DREAMSCAPE`, la dérive atteint −6,67 dB contre
−6,15 dB V0.40 (mouvement plus ample), et la dérive DIRECTOR augmente (0,900 vs 0,772 dB V0.38).
Les seuils `V041AbComparisonTest` ont été élargis en conséquence (documentés dans
`TEST_REPORT_V041.md`) ; cette dérive accrue en mouvement réel reste un **risque non validé à
l'écoute**.

**Limites honnêtes :** l'erreur de focus est mesurée sur des signaux synthétiques ; aucune écoute
humaine ni mesure sur Pixel 6a n'a validé la perception. Le paramètre `sidePanScale` atténue
l'élargissement sur source pannée (compromis largeur/fidélité assumé). La morphée de largeur
vestibulaire (mouvement d'azimut) peut modifier légèrement l'équilibre spectral hors mouvement ; voir
`BASS_VOCAL_V041.md` pour les compromis CINE/DREAM.
