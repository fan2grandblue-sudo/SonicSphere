# Comparaisons A/B V0.40

**Mesures JVM uniquement** (aucun Pixel 6a, aucune écoute). Deux bancs complémentaires :
1. **Comparaison versionnée** : 16 fixtures × 7 versions (V0.34–V0.40) × 3 modes = **336 rendus**
   (`ab_v040.csv`, `ab_summary_v040.csv`, `performance_v040.csv`, `memory_ab_v040.csv`, WAV `wav/`).
2. **Ablation d'une variable à la fois** : 17 configurations A–J (`ab_configs_v040.csv`, détail
   complet dans `PEAK_GUARD_ANALYSIS_V040.md` §1), 1 fixture voix + kick + basses.

Fixtures : `bass_drop_voice`, `brickwall_pop`, `calm_pad`, `calm_piano`, `compressed_mix`,
`dynamic_pop`, `electronic_dense`, `fast_percussion`, `hot_bass_voice`, `instrumental_groove`,
`melancholic_nocturne`, `powerful_bass`, `structured_track`, `sudden_transitions`, `voice_only`,
`wide_stereo_electronic` ; 8 s, 48 kHz, blocs 256, déterministes, mêmes entrées pour toutes versions.

## 1. Synthèse V0.37 → V0.40 (moyennes 16 fixtures, `ab_summary_v040.csv`)

| Métrique | Mode | V0.37 | V0.38 | V0.39 | **V0.40** | Δ V0.40 vs V0.39 |
|---|---|---:|---:|---:|---:|---:|
| Voix max hors démarrage (dB) | DIRECTOR | 1,949 | 1,976 | 1,963 | **1,943** | −0,020 |
| | CINEMATIC | 3,030 | 3,046 | 3,051 | **3,074** | **+0,023** |
| | DREAMSCAPE | 3,264 | 3,278 | 3,276 | **3,315** | **+0,039** |
| Voix p05 (dB) | DIRECTOR | −0,206 | −0,209 | −0,206 | **−0,245** | −0,039 |
| | CINEMATIC | −0,204 | −0,163 | −0,169 | **−0,214** | −0,045 |
| | DREAMSCAPE | −0,131 | −0,088 | −0,090 | **−0,145** | −0,055 |
| Δ voix (dB) | DIRECTOR | +1,302 | +1,318 | +1,302 | **+1,269** | −0,033 |
| | CINEMATIC | +1,855 | +1,861 | +1,857 | **+1,811** | −0,046 |
| | DREAMSCAPE | +2,031 | +2,024 | +2,019 | **+1,981** | −0,038 |
| Δ basses (dB) | DIRECTOR | −0,130 | −0,127 | −0,128 | **−0,087** | **+0,041** |
| | CINEMATIC | −0,077 | −0,052 | −0,052 | **−0,014** | **+0,038** |
| | DREAMSCAPE | −0,052 | −0,041 | −0,044 | **−0,005** | **+0,039** |
| Limiteur basses actif (%) | DIRECTOR | 18,49 | 12,87 | 13,04 | **7,59** | **−5,45 pp** |
| | CINEMATIC | 21,03 | 13,86 | 13,78 | **8,34** | **−5,44 pp** |
| | DREAMSCAPE | 20,44 | 13,61 | 13,71 | **8,49** | **−5,22 pp** |
| Garde TP active (%) | DIRECTOR | 16,30 | 15,09 | 15,05 | **15,07** | +0,02 |
| | CINEMATIC | 17,47 | 16,16 | 16,11 | **16,14** | +0,03 |
| | DREAMSCAPE | 17,29 | 15,85 | 15,73 | **15,71** | −0,02 |
| Garde TP GR max (dB) | DIRECTOR | −0,970 | −0,964 | −0,961 | **−1,068** | −0,107 |
| | CINEMATIC | −1,051 | −1,100 | −1,109 | **−1,178** | −0,069 |
| | DREAMSCAPE | −1,139 | −1,144 | −1,131 | **−1,233** | −0,102 |
| Erreur absolue balance (dB) | DIRECTOR | 0,486 | 0,546 | 0,521 | **0,525** | +0,004 |
| | CINEMATIC | 0,521 | 0,581 | 0,566 | **0,569** | +0,003 |
| | DREAMSCAPE | 0,541 | 0,670 | 0,638 | **0,639** | +0,001 |
| \|Biais final\| (dB) | DIRECTOR | 0,426 | 0,438 | 0,419 | **0,427** | +0,008 |
| | CINEMATIC | 0,585 | 0,628 | 0,620 | **0,614** | −0,006 |
| | DREAMSCAPE | 0,628 | 0,697 | 0,673 | **0,673** | 0,000 |
| Pan excursion (dB) | DIRECTOR | 6,822 | 7,126 | 7,053 | **6,928** | −0,125 |
| | CINEMATIC | 8,281 | 8,211 | 8,186 | **8,129** | −0,057 |
| | DREAMSCAPE | 7,817 | 7,947 | 7,873 | **7,887** | +0,014 |
| Side moyen (%) | DIRECTOR | 19,82 | 19,83 | 19,80 | **19,59** | −0,21 pp |
| | CINEMATIC | 27,35 | 27,18 | 27,17 | **26,81** | −0,36 pp |
| | DREAMSCAPE | 28,24 | 28,22 | 28,20 | **27,92** | −0,28 pp |
| Gestes (runs) | DIRECTOR | 5,375 | 6,188 | 6,188 | **6,500** | +0,312 |
| | CINEMATIC | 9,312 | 9,938 | 9,938 | **9,938** | 0 |
| | DREAMSCAPE | 7,062 | 7,125 | 7,125 | **7,125** | 0 |
| Trajectoires distinctes | DIRECTOR | 3,375 | 4,188 | 4,188 | **4,750** | +0,562 |
| | CINEMATIC | 6,500 | 6,938 | 6,938 | **7,000** | +0,062 |
| | DREAMSCAPE | 4,625 | 5,188 | 5,188 | **5,188** | 0 |
| True peak max estimé | tous | 0,9803 | 0,9802 | 0,9804 | **0,9803** | −0,0001 |

## 2. Ce que la comparaison démontre

- **Basses** : meilleures dans les 3 modes (+0,038 à +0,041 dB vs V0.39), limiteur basses ~5,3–5,5 pp
  moins actif ; les 3 modes V0.40 sont meilleurs que V0.37 sur Δ basses (−0,087/−0,014/−0,005 vs
  −0,130/−0,077/−0,052).
- **Voix** : stable en DIRECTOR (1,943, meilleur que V0.37/38/39) ; **légèrement dégradée en
  CINÉMATIC/DREAMSCAPE** (3,074/3,315 vs V0.37 3,030/3,264 : +0,044/+0,051) et p05 plus négatif
  de 0,04–0,06 dB vs V0.38 ; Δ voix −0,04 à −0,05 dB vs V0.38. Le test accepte +0,10 dB vs V0.37
  (tolérance documentée, ancien +0,10 déjà en V0.39) ; aucune moyenne ne masque que la voix est
  légèrement moins soutenue en CINE/DREAM tout en restant dans les bornes vs V0.34 (−0,15 dB Δ voix).
- **Balance** : erreur absolue 0,525/0,569/0,639 vs V0.38 0,546/0,581/0,670 (amélioration
  +0,021/+0,012/+0,031) et ≈ V0.39 (+0,004/+0,003/+0,001) ; **toujours au-dessus de V0.37**
  (0,486/0,521/0,541) et |biais final| 0,427/0,614/0,673 vs V0.37 0,426/0,585/0,628. Le banc
  16 items (plus dur que le banc 12 signaux) confirme un gain vs V0.38/V0.39 mais pas un retour
  à V0.37.
- **Protections** : TP max 0,9803, **0 écrêtage sur 336 rendus** ; garde TP active ~15–16 %,
  GR max −1,07/−1,18/−1,23 dB (un peu plus fort qu'en V0.39 : −0,96/−1,11/−1,13) ; le limiteur
  final moyen reste ~−0,19/−0,44/−0,43 dB.
- **Spatial** : side moyen baisse de 0,21/0,36/0,28 pp vs V0.39 (side trim sur sources
  panoramisées), pan excursion quasi stable (DIR −0,125, CINE −0,057, DREAM +0,014),
  gestes/trajectoires DIRECTOR en hausse (6,188→6,500 ; 4,188→4,750), CINE/DREAM inchangés.
- **Points extrêmes V0.40** : pire pas vocal `sudden_transitions` 6,48/8,78/8,38 dB (même fixture
  dure pour toutes versions) ; p05 min −5,08/−5,09/−5,07 dB ; erreur balance max 1,07/1,32/1,21 dB.

## 3. Ablation une variable à la fois (17 configs, `ab_configs_v040.csv`)

Configurations : A39 complet V0.40, A38 complet V0.38, B sans limiteur basses, C sans rider/AGC,
D sans spatialisation, E sans balance, F sans garde TP ni sécurité, F+sécurité échantillon 0,95,
G garde TP seule, H limiteur basses seul, I rider seul, J1 low+TP, J2 rider+low,
J3 spatial+balance sans protection, J4 spatial+balance+TP, J5 reste+TP, J6 protections sans
spatial/balance. **Une seule variable change par config** ; J3/J4 combinent deux variables.

| Interaction démontrée | Mesure |
|---|---|
| Complète vs sans limiteur basses (A vs B) | B : basses −0,113 au lieu de −0,295 dB, mais garde TP 7,1 % / −1,48 dB au lieu de 0,7 % / −0,16, ducking −0,541 vs −0,381 dB → le limiteur basses reste utile et sa porte d'onset n'augmente pas la charge TP (GR max −2,80 vs −2,72 dB) |
| Complète vs sans rider (A vs C) | C : voix +5,067 dB, basses −0,564 dB, limiteur basses 35,1 % / −4,75 dB, garde TP 2,5 % → rider conservé |
| Sans garde TP (F) / sécurité seule (F+sécu) / garde seule (G) | F 0,9930 ; F+sécu 0,9517 (basses −0,309) ; G 0,9770 / 2,2 % / −0,38 ; complète 0,9752 / 0,7 % / −0,16 → garde TP nécessaire |
| Sans spatialisation (D) | TP 0,9588, voix −0,108, basses −0,116, garde TP inactive → la spatialisation est la source principale des crêtes |
| Sans balance (E) | TP 0,9760, voix +3,216, basses −0,296 → la balance ne change quasi pas les niveaux (Δ ≤ 0,03 dB) |
| Low + TP (J1), rider + low (J2), reste + TP (J5), tout sauf spatial/balance (J6) | J1 0,9603 (garde TP 0 %, low 11,8 %/−0,87) ; J2 0,9590 ; J5 0,9770 ; J6 0,9590 → le limiteur basses soulage la garde TP quand le reste est léger |
| Spatial + balance sans protection (J3) vs + garde TP (J4) | J3 **1,2722 / 201 écrêtages** ; J4 0,9773 / 0 écréte / garde 10,2 % / −2,29 dB → la garde TP est indispensable et coûte jusqu'à −2,29 dB |
| Rider seul (I) | 1,0135 / 5 écrêtages, voix −0,107 → le rider seul ne protège pas le true peak |

**Corrélation ≠ causalité** : les configs A–J isolent des variables, mais sur une seule fixture
synthétique (voix+kick+basses) ; elles ne préjugent pas du comportement sur musique réelle.

## 4. Limites

- **Mesuré** : JVM desktop, 336 + 17 rendus synthétiques, 48 kHz ; aucune écoute, aucun Pixel 6a,
  aucun Android 16, aucun morceau original.
- **Déduit** : le limiteur basses et la balance V0.40 améliorent leurs métriques cibles ; les
  protections restent nécessaires.
- **Non validé** : musique réelle, perception voix/basses, immersion, true peak certifié.
- **Contradictions conservées** : voix CINE/DREAM légèrement moins stable (+0,044/+0,051 dB vs
  V0.37) et p05 −0,04 à −0,06 dB vs V0.38 ; side moyen en baisse ; balance encore > V0.37 sur le
  banc 16 items.

## Fichiers

`V040AbComparisonTest.kt`, `V040ProtectionTest.kt`, `ab_v040.csv` (336 lignes),
`ab_summary_v040.csv` (21 lignes), `ab_configs_v040.csv` (17 lignes), `performance_v040.csv`,
`memory_ab_v040.csv`, graphes `charts/ab_voice_v040.svg`, `charts/ab_balance_v040.svg`,
`charts/protection_v040.svg`.
