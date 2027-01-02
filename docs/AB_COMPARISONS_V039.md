# Comparaison des versions V0.34 → V0.39 et banc A/B

Banc `V039AbComparisonTest` : 16 items × 6 versions (V0.34, V0.35, V0.36, V0.37, V0.38, V0.39) × 3 modes
= **288 rendus** (`ab_v039.csv`, `ab_summary_v039.csv`), mêmes fixtures, même protocole que V0.38.
WAV A/B : `bench_*` dans `docs/measurements/v039/wav/`. Mesures **JVM synthétiques** uniquement.

## 1. Synthèse par version et mode (moyennes 16 items)

| Version | Mode | Voix step hors démarrage (dB) | Voix brute (dB) | p05 voix (dB) | Δ voix (dB) | Δ basses (dB) | TP max | Pan exc. (dB) | Side (%) | `|az|` | Gestes | Err. balance abs (dB) | Err. balance signée (dB) |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| V0.34 | DIRECTOR | 2,231 | — | — | — | −0,216 | 1,0532 | — | — | — | — | — | — |
| V0.36 | DIRECTOR | 1,966 | — | — | — | −0,064 | 0,9693 | — | — | — | — | — | — |
| V0.37 | DIRECTOR | 1,949 | 2,501 | −0,206 | +1,302 | −0,130 | 0,9803 | 6,822 | 19,819 | 0,240 | 5,375 | 0,486 | −0,005 |
| V0.38 | DIRECTOR | 1,976 | 2,524 | −0,209 | +1,318 | −0,127 | 0,9802 | 7,126 | 19,831 | 0,223 | 6,188 | 0,546 | −0,010 |
| **V0.39** | **DIRECTOR** | **1,963** | **2,518** | **−0,206** | **+1,302** | **−0,128** | **0,9804** | **7,053** | **19,800** | **0,223** | **6,188** | **0,521** | **−0,022** |
| V0.37 | CINEMATIC | 3,030 | 3,536 | −0,204 | +1,855 | −0,077 | 0,9803 | 8,281 | 27,350 | 0,441 | 9,312 | 0,521 | −0,049 |
| V0.38 | CINEMATIC | 3,046 | 3,524 | −0,163 | +1,861 | −0,052 | 0,9802 | 8,211 | 27,175 | 0,381 | 9,938 | 0,581 | +0,098 |
| **V0.39** | **CINEMATIC** | **3,051** | **3,529** | **−0,169** | **+1,857** | **−0,052** | **0,9804** | **8,186** | **27,169** | **0,381** | **9,938** | **0,566** | **+0,048** |
| V0.37 | DREAMSCAPE | 3,264 | 3,688 | −0,131 | +2,031 | −0,052 | 0,9803 | 7,817 | 28,244 | 0,439 | 7,062 | 0,541 | +0,122 |
| V0.38 | DREAMSCAPE | 3,278 | 3,685 | −0,087 | +2,024 | −0,041 | 0,9802 | 7,947 | 28,219 | 0,397 | 7,125 | 0,670 | +0,087 |
| **V0.39** | **DREAMSCAPE** | **3,276** | **3,684** | **−0,090** | **+2,019** | **−0,044** | **0,9804** | **7,873** | **28,200** | **0,397** | **7,125** | **0,638** | **+0,064** |

Autres versions (V0.34/V0.35/V0.36) complètes dans `ab_summary_v039.csv` ; V0.34 voix 2,231/3,065/3,396
et TP max 1,0532 (pas de garde TP). V0.35 : voix 2,180/3,028/3,314. V0.36 : voix 1,966/2,853/3,198,
TP 0,9693.

## 2. Lecture V0.38 → V0.39 (mêmes rendus)

- **Voix** : stable à ±0,005 dB en variation max hors démarrage (1,976→1,963 ; 3,046→3,051 ;
  3,278→3,276) ; p05 −0,209→−0,206 / −0,163→−0,169 / −0,088→−0,090 (écart ≤ 0,006 dB) ; Δ voix
  1,318→1,302 / 1,861→1,857 / 2,024→2,019 (écart ≤ 0,016 dB). V0.39 reste ≤ V0.34 dans les 3 modes.
- **Basses** : Δ −0,128/−0,052/−0,044 vs V0.38 −0,127/−0,052/−0,041 (écart ≤ 0,003 dB) ; pas de coupe.
- **Protection** : TP max 0,9804 vs 0,9802 (V0.34 1,0532) ; 0 écrêtage sur les 288 rendus.
- **Balance** : errAbs moyenne 0,521/0,566/0,638 vs V0.38 0,546/0,581/0,670 (amélioration
  −0,025/−0,015/−0,032 dB), mais encore > V0.37 0,486/0,521/0,541 ; biais d'erreur signé
  −0,022/+0,048/+0,064 vs V0.38 −0,010/+0,098/+0,087 (CINE/DREAM améliorés).
- **Dérive absolue moyenne** : 0,753/0,968/1,219 vs V0.38 0,772/0,999/1,262 (améliorée dans les 3
  modes) ; pires items : calm_piano/DREAM −6,02 vs V0.38 −5,97, voice_only/DREAM 1,11 vs 0,72
  (tolérance par item +0,50, limite absolue 6,10 tracée dans AUDIT §4).
- **Spatial** : pan 7,053/8,186/7,873 vs V0.38 7,126/8,211/7,947 (léger retrait dû à la balance, pas
  au spatial : identité V0.38=V0.39 prouvée à événements identiques) ; `|az|` (0,223/0,381/0,397),
  gestes (6,19/9,94/7,13) et trajectoires inchangés ; side quasi identique (−0,03/−0,01/−0,02 pp).
- **CPU** : V0.39 34,6 / 32,9 / 38,0× temps réel moyen sur ce banc (DIR/CINE/DREAM ; pire item
  14,6 / 12,8 / 20,3×) contre 23,3 / 22,1 / 22,6× pour V0.38 (pire item 20,5 / 19,7 / 17,9×) ;
  rapport 1,48 / 1,49 / 1,68× par mode (banc A/B), 1,91× sur le banc CPU dédié.
  Voir [PERFORMANCE_V039.md](PERFORMANCE_V039.md) (chiffres de référence).

## 3. Comparaison inter-versions (faits saillants)

- **V0.34** : pas de garde TP (TP max 1,0532), voix plus variable (2,231/3,065/3,396), pas de limiteur
  basses.
- **V0.35** : voix/basses dégradées (variation brute 2,734/3,189/3,763), TP sous 1 mais pas de garde
  dédiée ; préanalyse multiformat introduite.
- **V0.36** : garde TP + limiteur basses locaux, gros gain de stabilité ; voix 1,966/2,853/3,198.
- **V0.37** : télémétrie fausse (ITD, gate), activité TP gonflée, CPU ~32,6×.
- **V0.38** : audit et corrections (ITD honnête 0, seuil 0,05 dB, cache `m[4]`, `clearScore`), spatial
  enrichi (gestes/pan/side) ; régression CPU (~20×), balance errAbs en hausse, DREAM errAbs 1,372.
- **V0.39** : régression CPU V0.38 **expliquée et corrigée** (split JIT), balance améliorée vs V0.38
  sans recentrer les pans, spatial V0.38 conservé à l'identique + reset d'accent corrigé, protection
  et voix/basses inchangées, THD/IMD et true peak 4× vs 16× documentés.

## 4. Ce que la comparaison ne démontre pas

- Aucune écoute humaine : les chiffres ne prouvent ni l'intelligibilité vocale ni l'immersion.
- Aucun morceau original ; les 16 items sont synthétiques/libres.
- Aucune performance Pixel 6a/Android 16 ; JVM ≠ ART.
- V0.39 n'est **pas** déclarée « meilleure » sur tous les indicateurs : la balance DREAM signée et
  l'écart V0.37 restent des limites, et la voix/basses est comparable, pas transformée.

## Fichiers

`ab_v039.csv` (288 lignes), `ab_summary_v039.csv`, `performance_v039.csv`, `memory_ab_v039.csv`,
WAV `bench_*`, graphes `ab_voice_v039.svg`, `ab_balance_v039.svg`.
