# Rapport de tests V0.33

## 1. Suite complète

Commande : `./gradlew :app:testDebugUnitTest --offline --rerun` (JVM desktop, JUnit 4, Robolectric
pour les tests Android existants).

| Indicateur | Valeur |
|---|---|
| Résultat | **BUILD SUCCESSFUL en 13m 51s** |
| Suites | **112** (V0.32 : 107) |
| Tests | **736** (V0.32 : 724), **0 échec, 0 erreur, 0 ignoré** |
| Nouveaux tests V0.33 | **12** dans 5 classes |

Aucun test existant supprimé, désactivé ou affaibli. Les fichiers de mesures historiques
(`docs/measurements/v023..v032`) réécrits par les anciens tests ont été restaurés par
`git checkout --` après la suite (les tests V033 écrivent uniquement dans
`docs/measurements/v033/`).

## 2. Tests V0.33

| Classe | Tests | Ce qui est vérifié |
|---|---|---|
| `V033StageTest` | 6 | **Passthrough bit-exact** (directive inactive) ; **latence 64 échantillons** (DC : 64 premiers échantillons nuls, gain DC ≈ 1, équilibre) ; chemin sec : gain bande voix ±0,1 dB, THD ≤ −80 dB, pas de side ajouté ; **limiteur look-ahead** : sinus 0,98 tenu → porte fermée (aucune activation après 2 s), THD < −70 dB ; clics 1,4 FS sur lit calme → porte ouverte, réduction bornée ≥ −6 dB, crête ≤ 1,02 FS, > 50 % blocs skippés, relâche après les clics ; **tasseur de basses** : 100 Hz 0,70 tenu → 0 bloc actif, gain ±0,1 dB, THD ≤ −80 dB ; burst 80 Hz 0,98 → précoce ≤ 0,925 FS, tenu relâché ≥ 0,95 FS, sub 20–60 Hz intact (|Δ| ≤ 0,2 dB) ; **balance** : slew ≤ 0,80 dB/s, borne ±2 dB, gainL×gainR = 1 ± 1e−4, signe correct, réversible (retour < 0,35 dB puis < 0,02 dB sans wet), reset ; **voix statique** : `midWetScale == 1`, trims voix/aigu ≥ 0,9999, texture ≥ 0,55, dry ∈ [0,836, 1], contre-poids ≤ 2 dB, crête ≤ 1,15, 0 clipping ; **robustesse** : carré 1,35 FS + impulsions 2,2 FS + DC + bruit → sortie finie < 4 FS, télémétrie bornée, reset == état initial (1e−6), passthrough bit-exact après reset |
| `V033AbComparisonTest` | 1 | **192 rendus réels** (16 items × 4 versions × 3 modes) : 0 écrêtage, crête ≤ 0,971, biais de balance ≤ 6 dB, |balance| ≤ 3,5 dB ; par mode : voix p05 ≥ V0.30 + 0,10 et ≥ V0.32 + 0,10, pas vocal ≤ V0.32 + 0,35 et ≤ V0.30 + 0,55, pan excursion ≥ 1,25× V0.32, vitesse ≥ 1,10×, side ≥ +1,0 pt, corrélation ≤ −0,03, `az_abs` ≥ 2×, largeur ≥ 0,97×, |biais| ≤ 0,40 dB, |erreur| ≤ 0,90 dB, dérive ≤ 1,0 dB, GR limiteur moyenne et max ≤ V0.30, limiteur reste doux (−0,60 dB), borné (−6 dB), non permanent (< 45 %), wet guard ≥ −4 dB, texture ≥ 0,55, **voix et aigu wet = 1,000**, contre-poids ≤ 2 dB, dry ≥ 0,83, Δ sub et Δ 60–180 ≥ V0.30 − 0,02, tasseur < 15 %, 100 % ticks ; global : true-peak ≤ 1,05 et ≤ min(V0.30, V0.32) + 0,005, crête pré-limiteur ≤ V0.30 − 0,10, GR max ≤ V0.30 et ≤ 5,5, wet guard ≥ −4, limiteur reste ≥ −6,5 et ≥ V0.32, facteur temps réel ≥ 10× |
| `V033DistortionTest` | 1 | 7 cas × 4 versions : THD sinus ≤ −60 dB, IMD ≤ −55 dB, V0.33 bat V0.32 de ≥ 3 dB sur sinus 0,90/0,98 et 1,00+1,35 kHz chaud, 80 Hz+1 kHz chaud ≤ V0.30 + 8 dB, pire IMD V0.33 ≤ pire V0.32 − 10 dB, niveaux modérés ≤ −50 dB pour toutes versions |
| `V033BalanceTest` | 1 | **120 rendus** (10 signaux × 4 versions × 3 modes) : 0 écrêtage, crête ≤ 0,971, true-peak ≤ 1,02 ; centrés |balance| ≤ 1,35 dB, |biais| ≤ 1,55 dB (DREAM limite), ≤ V0.32 + 0,35 ; pans durs ≥ 8 dB même côté ; pan doux ≥ 6 dB et ±2 dB de l'entrée ; mouvement original traj ≥ 0,90 et excursion ≥ 0,90× ; voix centrée + instruments décentrés |biais| ≤ 1,1 dB, traj ≥ 0,65 ; phase |balance| ≤ 1,0 dB, corr ≤ 0,10, side ≥ 45 % ; contre-poids ≤ 2 dB et actif ≥ 60 % des rendus ; |biais| moyen hors pans durs ≤ V0.32 + 0,05 ; |balance| moyen ≤ V0.30 + 0,5 |
| `V033SpatialTest` | 3 | **Cinématique d'étage** : orbite (excursion ≥ 4 dB, vitesse ≥ 10 dB/s, ≥ 4 croisements ; référence scène fermée = pan d'origine), convergence (corr ≥ 0,70, ≥ 5 pt), profondeur (aigu ≤ −0,15 dB, sub |Δ| ≤ 0,25 dB), élévation (|Δ| ≥ 0,03 dB) ; **modes** : 24 rendus (4 items × V0.32/V0.33 × 3 modes), gains V0.33 ≥ 1,20× / 1,08× / +1 pt / 2× vs V0.32, DIRECTOR az/side les plus bas, CINEMATIC pan max et gestes les plus rapides, DREAMSCAPE largeur/side/vocabulaire max et corrélation la plus basse, crêtes bornées ; **Spatial Score** pré-analysé suivi par V033 (ticks en synchronisation, gestes DROP/ALTERNATE/GATHER, score conservé) |

## 3. Autres validations

- `scripts/analysis_v033.py` → **OK** : 192 lignes, 0 écrêtage, crête ≤ 0,971, true-peak ≤ 1,05,
  wet voix/aigu intacts, contre-poids borné, voix restaurée par mode, GR moyen ≤ V0.30.
- `V033StageTest` / `V033SpatialTest` / `V033DistortionTest` : 11 tests passés en 17 s avant la
  suite complète ; `V033BalanceTest` : BUILD SUCCESSFUL en 28 s ; `V033AbComparisonTest` :
  BUILD SUCCESSFUL en 1m 14s.
- APK Release : voir la fiche de release `docs/releases/v0.33.0-alpha01.md` (build, signature,
  SHA-256, symboles V033).

## 4. Non testé

- Aucune écoute humaine, aucun Pixel 6a / Android 16, aucun émulateur, aucun test instrumenté,
  UI non vue, `lintDebug` non relancé, YouTube/Musicolet et morceaux commerciaux non testés.
- Les WAV produits (36) n'ont pas été écoutés.
