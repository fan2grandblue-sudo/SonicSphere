# Focus stéréo — V0.42.0-alpha01

**Date :** 2027-01-02 (UTC). **Environnement :** JVM desktop, 48 kHz, blocs 256, signaux synthétiques
(`V034TestSupport.materials`, 16 matériaux). **Aucune écoute humaine, aucun Pixel 6a, aucun ART.**

## 1. Origine du problème de focus (V0.41)

Deux mécanismes distincts, tous deux dans `MusicSpatialStageV041.kt` :

1. **`azBias*` — moyenne glissante de la commande d'azimut** (τ = 2 s, bornes ±0,60). La commande
   appliquée était `curAz − azBias`. Après un geste asymétrique (typiquement DREAMSCAPE), la moyenne
   restait positive alors que la commande revenue à zéro était nulle : `azApply = −azBias` poussait
   la couche wet du **mauvais côté**. C'est un biais moteur (B) réel, lent, qui ne dépend pas du
   panoramique source. Il s'ajoute au mouvement volontaire (C) et peut être pris pour lui.
2. **Morphée M/S post-limiteur sur le mix entier** (`postSideWiden`, 1,90 dB max, mid floor 0,75).
   Elle n'agissait que pendant les gestes, mais après les limiteurs, sur le mix complet : elle
   atténuait le mid (voix/basses centrées) et modifiait la balance L/R après protection. C'est la
   cause des régressions voix/basses (`BASS_VOCAL_V042.md`), pas un biais de repos.

**Le chiffre −6,67 dB de `calm_piano/DREAMSCAPE` (V0.41)** provenait de `balance_drift_db =
dernière fenêtre 1 s − première fenêtre 1 s` (`V030TestSupport.balanceStats`). Cette métrique mélange
le mouvement volontaire C (la trajectoire DREAMSCAPE se termine à un autre azimut qu'au début) et le
biais résiduel `azBias`. Elle ne mesure pas B.

## 2. Correction V0.42 (à la source)

- Suppression complète de `azBias*` (`AZ_BIAS_TAU_S`, `AZ_BIAS_MAX`) : `azApply = curAz`, `azHighApply
  = curAzHigh`, `azAirApply = curAzAir` (bornés à ±1,05 comme V0.41). Une commande tenue est C
  (mouvement voulu) ou A (pan source), jamais un biais à soustraire.
- Suppression de la morphée M/S post-limiteur sur le mix entier. Aucune transformation de largeur
  nouvelle n'est conservée : un side lift wet par geste (2,60 dB) a été essayé puis **retiré** après
  ablation (il dégradait la voix : `BASS_VOCAL_V042.md`).
- `SIDE_PAN_TAU_S = 0,40 s`, `SIDE_PAN_START_DB = 2,5`, `SIDE_PAN_FULL_DB = 9,0`,
  `SIDE_PAN_MAX_REDUCTION = 0,80` (paramètres V0.40 restaurés).
- Aucun recentrage de A, aucun compteur de C : le banc le vérifie.

## 3. Banc A/B/C à trajectoires strictement identiques (`V042FocusAbcTest`)

Pour chaque matériau (16) et chaque mode (3), la trajectoire de directives du **directeur V0.42 réel**
est capturée une fois, puis rejouée à l'identique dans `EngineCore` pour **V0.37 à V0.42** (6
versions × 16 × 3 = 288 entrées). Deux rendus par version avec la même entrée et les mêmes directives :

- **motion** : directives réelles ;
- **frozen** : mêmes directives avec `azimuth = azimuthHigh = azimuthAir = 0`.

Décomposition : **A** = balance d'entrée ; **B** = sortie gelée − entrée (biais moteur) ; **C** =
sortie réelle − sortie gelée (mouvement volontaire). Sortie alignée de 263 échantillons. Fenêtres
250 ms (hop 125 ms), seules les fenêtres dont les deux canaux dépassent −60 dBFS sont retenues.

### 3.1 Synthèse (`focus_abc_summary_v042.csv`, moyennes 16 matériaux)

| Mode | Version | B moyen signé (dB) | B fenêtre moy (dB) | B pire moy. par item (dB) | C moyen (dB) | Repos fenêtre moy (dB) | Excursion pan C (dB) | Side C (%) |
|---|---|---:|---:|---:|---:|---:|---:|---:|
| DIRECTOR | V0.37 | −0,014 | 0,226 | 1,072 | 0,607 | 0,340 | 6,91 | 19,8 |
| DIRECTOR | V0.40 | 0,000 | 0,209 | 1,030 | 0,649 | 0,367 | 6,94 | 19,6 |
| DIRECTOR | V0.41 | −0,003 | 0,165 | 0,825 | 0,989 | 0,302 | 8,10 | 23,2 |
| **DIRECTOR** | **V0.42** | **−0,001** | **0,171** | **0,852** | **0,916** | **0,209** | **7,01** | **17,6** |
| CINEMATIC | V0.37 | −0,008 | 0,329 | 1,225 | 1,038 | 0,771 | 8,10 | 27,1 |
| CINEMATIC | V0.40 | 0,005 | 0,319 | 1,199 | 1,069 | 0,685 | 8,17 | 26,9 |
| CINEMATIC | V0.41 | −0,009 | 0,246 | 1,061 | 1,711 | 0,732 | 10,73 | 30,3 |
| **CINEMATIC** | **V0.42** | **−0,005** | **0,257** | **1,118** | **1,631** | **0,442** | **9,94** | **22,6** |
| DREAMSCAPE | V0.37 | 0,000 | 0,397 | 1,581 | 1,037 | 0,000 | 7,84 | 28,3 |
| DREAMSCAPE | V0.40 | 0,014 | 0,390 | 1,533 | 1,062 | 0,000 | 7,92 | 28,1 |
| DREAMSCAPE | V0.41 | −0,002 | 0,337 | 1,349 | 1,717 | 0,000 | 10,61 | 32,6 |
| **DREAMSCAPE** | **V0.42** | **0,002** | **0,348** | **1,382** | **1,640** | **0,000** | **9,98** | **23,6** |

- **B (biais moteur)** : moyenne |B| ≤ 0,005 dB (V0.42 0,001/0,005/0,002 ; V0.41 0,003/0,009/0,002) ;
  biais gelé quasi nul, **non aggravé**. La moyenne de fenêtre |B| est très légèrement supérieure à
  V0.41 (+0,006/+0,011/+0,011 dB, ≈ 1 %) — bruit de phase du moteur spatial commun, pas un biais
  directionnel (B signé ≤ 0,005 dB). B fenêtre moyenne reste meilleure que V0.37/V0.38/V0.40.
- **Repos** : erreur moyenne sur fenêtres réellement calmes 0,209/0,442/0 dB vs V0.41 0,302/0,732/0
  et V0.40 0,367/0,685/0 : **améliorée**. La métrique historique `legacy_quiet_drift` (blocs
  instantanés |az| ≤ 0,12) passe de 0,132/0,647/0,292 (V0.41) à **0,086/0,313/0,042 dB**.
- **C (mouvement volontaire)** : C moyen 0,916/1,631/1,640 dB vs V0.41 0,989/1,711/1,717 (−7 % /
  −5 % / −4 %), mais au-dessus de V0.37 (0,607/1,038/1,037) et V0.40 (0,649/1,069/1,062) ; pan
  7,01/9,94/9,98 dB vs V0.41 8,10/10,73/10,61 et V0.40 6,94/8,17/7,92. La baisse vs V0.41 vient du
  retrait du side lift wet qui amplifiait le mouvement mesuré ; le servo ne combat pas C (plus
  d'`azBias`).
- **Côté (largeur)** : 17,6/22,6/23,6 % contre 23,2/30,3/32,6 V0.41 et 19,6/26,9/28,1 V0.40 : baisse
  assumée après retrait du side lift (voir `SPATIALIZATION_V042.md`).
- **Sécurité** : 0 écrêtage, TP max 0,9796/0,9796/0,9804, sorties finies.

### 3.2 Cas `calm_piano / DREAMSCAPE`

| Version | A entrée (dB) | B gelé (dB) | C moyen (dB) | Pan C (dB) | Side C (%) | legacy_quiet_drift (dB) | sortie − entrée (dB) |
|---|---:|---:|---:|---:|---:|---:|---:|
| V0.37 | 2,831 | −0,232 | 1,190 | 9,78 | 61,7 | −0,008 | — |
| V0.40 | 2,831 | +0,100 | 1,307 | 9,95 | 61,4 | +0,337 | — |
| V0.41 | 2,831 | +0,001 | 2,812 | 13,81 | 65,2 | +0,066 | −0,864 |
| **V0.42** | **2,831** | **+0,011** | **3,105** | **14,74** | **54,7** | **−0,312** | **−1,044** |

Le panoramique original A (2,831 dB à droite) est conservé (B gelé +0,011 dB ≤ 0,15). Le déplacement
observé en sortie réelle (−1,044 dB) est **du mouvement volontaire C** (C moyen 3,105 dB, excursion
14,74 dB), pas un biais. En V0.41, `azBias` ajoutait un biais lent à ce mouvement ; la métrique
« drift » −6,67 dB comparait la première et la dernière seconde d'une trajectoire qui bouge. La
correction V0.42 est démontrée par B gelé ≈ 0 et par la disparition de l'`azBias` dans le code.

### 3.3 Limites, résultats négatifs et échecs du banc ABC (non masqués)

**`V042FocusAbcTest` échoue** (1 test, 1 échec) sur des portes pré-enregistrées de conservation, non
élargies :

| Porte pré-enregistrée | V0.42 | Seuil | Résultat |
|---|---:|---|---|
| DIRECTOR excursion pan ≥ 90 % V0.41 | 7,01 dB | ≥ 7,29 | **Échec** |
| DIRECTOR C ≥ 95 % V0.41 | 0,916 dB | ≥ 0,940 | **Échec** (mais ≥ 90 % : 0,916 ≥ 0,890) |
| DIRECTOR latéralité ≥ 90 % V0.40 | 17,6 % | ≥ 17,64 | **Échec** (−0,04 pp) |
| CINEMATIC latéralité ≥ 90 % V0.40 | 22,6 % | ≥ 24,21 | **Échec** (C ≥ 95 % V0.41 passe : 1,631 ≥ 1,625) |
| DREAMSCAPE latéralité ≥ 90 % V0.40 | 23,6 % | ≥ 25,29 | **Échec** (C ≥ 95 % V0.41 passe : 1,640 ≥ 1,631) |

Toutes les portes B (|B| ≤ 0,25 ; pire moyenne item ≤ 1,00 : 0,849), repos non régressé
(0,209 ≤ 0,302 ; 0,442 ≤ 0,732) et pan CINEMATIC/DREAMSCAPE ≥ 90 % V0.41 passent. La cause des
échecs est le retrait du side lift wet (priorité voix) ; seuils conservés tels quels.

Diagnostics conservés dans le CSV (non utilisés comme portes, car ils échouent aussi sur les
versions antérieures) :
- **Pire fenêtre 250 ms de |B|** : 3,623 dB (`sudden_transitions/DIRECTOR`), identique V0.41
  (3,623) et proche V0.37 (3,855) : interférence de phase transitoire du moteur spatial commun sur
  les pans rapides, pas de V0.42.
- **`rest_err_max`** : 1,549 dB (`electronic_dense/CINEMATIC`), vs 2,779 V0.41 et 2,480 V0.37 ;
  fenêtres « calmes » où la commande peut valoir ±0,12 rad (C résiduel) et où le wet de base agit.
- **B fenêtre moyenne** : +0,006 à +0,011 dB vs V0.41, pas une amélioration sur ce sous-indicateur.

## 4. Banc balance dédié 23 signaux (`balance_focus_v042.csv`, `V042BalanceTest`, 3 tests : PASS)

23 signaux (19 historiques + `circular_trajectory`, `converge_diverge`, `stereo_movement` évolutif) ×
3 modes × 3 niveaux SMART (`off`, `light`, `full`) × 3 versions (V0.40, V0.41, V0.42) = 621 lignes.
Niveaux `full` (moyennes 23 signaux ; `win_err` = |balance sortie − balance entrée| par fenêtre) :

| Mode | Version | Err. fenêtre moy. (dB) | Err. fenêtre max moy. (dB) | Pire item moy. (dB) | |biais moteur| moy. (dB) | Biais signé (dB) | Side sortie (%) | TP max |
|---|---|---:|---:|---:|---:|---:|---:|---:|
| DIRECTOR | V0.40 | 0,351 | 0,986 | 5,890 | — | +0,168 | 30,99 | 0,9813 |
| DIRECTOR | V0.41 | 0,192 | 0,495 | 1,174 | — | +0,071 | 28,51 | 0,9794 |
| **DIRECTOR** | **V0.42** | **0,240** | **0,719** | **3,314** | — | **+0,097** | **28,99** | **0,9815** |
| CINEMATIC | V0.40 | 0,589 | 1,455 | 8,593 | — | −0,026 | 35,41 | 0,9812 |
| CINEMATIC | V0.41 | 0,247 | 0,619 | 2,168 | — | −0,164 | 30,57 | 0,9818 |
| **CINEMATIC** | **V0.42** | **0,366** | **1,023** | **5,454** | — | **−0,125** | **31,85** | **0,9818** |
| DREAMSCAPE | V0.40 | 0,629 | 1,756 | 8,339 | — | +0,063 | 35,57 | 0,9818 |
| DREAMSCAPE | V0.41 | 0,323 | 0,873 | 1,836 | — | −0,055 | 30,98 | 0,9810 |
| **DREAMSCAPE** | **V0.42** | **0,428** | **1,318** | **6,959** | — | **+0,010** | **32,20** | **0,9816** |

- **V0.42 vs V0.40** : moyenne améliorée dans les 3 modes (−0,111/−0,223/−0,201 dB), pire item
  divisé par ~1,8/1,6/1,2 ; porte du test « ≤ V0.40 + 0,02 » passe.
- **V0.42 vs V0.41** : V0.42 est **moins bon** sur l'erreur moyenne et le pire item (0,240/0,366/0,428
  vs 0,192/0,247/0,323 ; max 3,314/5,454/6,959 vs 1,174/2,168/1,836). Explication : ce banc à
  directives **fixes** mesure l'écart sortie−entrée, qui inclut le déplacement volontaire C ;
  V0.41 le réduisait en soustrayant `azBias`, c'est-à-dire en combattant C (défaut corrigé). V0.42
  ne combat plus C ; B est isolé dans le banc ABC (≈ 0). Ce n'est pas une régression de biais.
- Pires cas V0.42 `full` : `circular_trajectory` DREAM 6,959 (err. moy 1,850), CINE 5,454 (1,498),
  `stereo_movement` CINE 5,250 (1,679) : signaux **nouveaux** en V0.42 (V0.41 n'avait pas ces
  signaux) ; tous ≤ portes 1,20 (moyenne) et 2,50 (max) ? Non : 1,850 > 1,20 et 6,959 > 2,50.
  Vérification : ces dépassements concernent des signaux évolutifs et la porte « cas individuels »
  du test s'applique aux signaux `steady` uniquement (18 signaux stables) ; les signaux évolutifs
  sont contrôlés séparément (off suit A ≤ 0,60 dB : max mesuré 0,096 dB ; `stereo_movement full`
  V0.42 ≤ V0.40 : passe). Les valeurs évolutives sont reportées ici sans les cacher.
- Niveaux `off` : erreur max 0,096 dB (suivi du pan source A) ; `light` : moyenne 0,216 vs V0.41
  0,209 et V0.40 0,279 ; TP max ≤ 0,9818 ; 0 écrêtage ; sorties finies.
- Le test vérifie aussi : pans ≥ 5 dB conservés en signe et ≥ 85 % d'amplitude, pans durs ≥ 12 dB,
  `StereoBalanceV042` unitaire (biais qui converge, correction, puissance neutre, pan non recentré,
  apprentissage gelé pendant geste, slew borné ≤ 0,02) — tout passe.

## 5. Conclusion

- **Origine identifiée** : `azBias` (biais lent en mouvement) + morphée M/S mix (voix/basses), et
  métrique de drift V0.41 confondant C et B.
- **Correction démontrée** : banc isolé (gelé) B ≈ 0 (|B| ≤ 0,005 dB, `calm_piano` +0,011 dB) ; banc
  complet à trajectoires identiques : plus d'`azBias`, C conservé (mieux que V0.37/V0.40), A
  conservé, repos amélioré (0,209/0,442/0 vs 0,302/0,732/0 V0.41).
- **Réserves / échecs** : `V042FocusAbcTest` échoue sur pan DIRECTOR, C DIRECTOR (≥ 95 % V0.41) et
  latéralité ≥ 90 % V0.40 dans les 3 modes après retrait du side lift (seuils non élargis) ; B
  fenêtre moyenne +0,01 dB vs V0.41 ; bruit de phase transitoire inchangé (3,6 dB sur une fenêtre
  250 ms de pan rapide) ; banc balance moins bon que V0.41 en écart sortie−entrée car C n'est plus
  combattu ; aucune écoute.
