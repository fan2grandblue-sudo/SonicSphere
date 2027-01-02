# Stabilité voix et basses V0.40

**Portée** : mesures JVM déterministes, 11 fixtures × 3 modes × V0.34–V0.40 = 231 lignes
(`bass_vocal_v040.csv`) ; 5 étapes × 11 fixtures (`bass_vocal_stages_v040.csv`) ; corrélations par
bloc (`voice_limiter_corr_v040.csv`) ; WAV de comparaison dans `docs/measurements/v040/`.
Aucun morceau réel, aucun Pixel 6a, aucune écoute.

## 1. Défauts visés et causes démontrées

1. **Limiteur basses sur basses soutenues** : en V0.39, la porte de crête seule
   (`blockPeak > LOW_CREST_GATE × slowRms`, sans distinction de transitoire) s'ouvrait sur les
   basses tenues (crest ≈ 1,41) et le limiteur agissait 46,7–48,0 % du temps sur
   `voice_sustained_bass`, avec jusqu'à −2,97/−3,26/−3,32 dB de réduction et −0,40/−0,44 dB de
   basses coupées. **Mesuré**.
2. **Basses coupées sur maîtres denses** : sur `compressed_mix`, le limiteur basses restait actif
   70,1–70,2 % (GR max −6,021 dB) et coupait −3,72/−3,76/−3,77 dB de basses. **Mesuré**.
3. **Présence vocale dépendante des basses** : la corrélation gain voix / activité basses était
   négative (−0,23/−0,35/−0,35 en V0.40, −0,34/−0,39/−0,38 en V0.39) et le ducking moyen restait
   négatif (−0,33/−0,53/−0,50 dB en V0.39). **Mesuré**, **cause non entièrement supprimée** : le
   rider/AGC et la garde TP réagissent au mélange, pas à une séparation de voix (aucune séparation
   de sources).

## 2. Correction V0.40 : porte d'onset du limiteur basses

`MusicSpatialStageV040.computeLowLimiterGains()` : en plus de la porte de crête et de la dominance
(`|low| > 0,85 × |rest|`, `restPeak < LOW_MIX_CEIL`), la condition d'ouverture exige désormais un
**transitoire d'onset** : `fastRms > LOW_ONSET_RATIO × slowBefore` avec `LOW_ONSET_RATIO = 1,35`,
enveloppe rapide RMS τ = 20 ms (`LOW_ONSET_TAU_S`), enveloppe lente τ = 0,3 s. Les 120 premiers blocs
(≈ 0,64 s) restent confiés à la garde finale. Aucun seuil global de niveau, aucune baisse globale
des basses, aucun changement du rider, de la garde TP ni du tueur de transitoires (`BASS_TAMER_*`).

## 3. Résultat par mode (moyenne sur 11 signaux ; `bass_vocal_v040.csv`)

| Métrique | Mode | V0.37 | V0.38 | V0.39 | **V0.40** | Δ V0.40 vs V0.39 |
|---|---|---:|---:|---:|---:|---:|
| Voix max hors démarrage (dB) | DIRECTOR | 1,892 | 1,872 | 1,867 | **1,843** | −0,024 |
| | CINEMATIC | 2,291 | 2,321 | 2,308 | **2,363** | +0,055 |
| | DREAMSCAPE | 3,103 | 3,110 | 3,098 | **3,124** | +0,026 |
| Voix p05 (dB) | DIRECTOR | 0,137 | 0,075 | 0,082 | **0,082** | 0,000 |
| | CINEMATIC | −0,011 | −0,002 | −0,006 | **−0,020** | −0,014 |
| | DREAMSCAPE | 0,017 | 0,077 | 0,078 | **0,064** | −0,014 |
| Δ voix (dB) | DIRECTOR | +1,176 | +1,163 | +1,163 | **+1,132** | −0,031 |
| | CINEMATIC | +1,422 | +1,430 | +1,432 | **+1,394** | −0,038 |
| | DREAMSCAPE | +1,714 | +1,678 | +1,677 | **+1,644** | −0,033 |
| Δ basses (dB) | DIRECTOR | −0,265 | −0,273 | −0,274 | **−0,225** | **+0,049** |
| | CINEMATIC | −0,283 | −0,259 | −0,261 | **−0,210** | **+0,051** |
| | DREAMSCAPE | −0,237 | −0,246 | −0,250 | **−0,194** | **+0,056** |
| Limiteur basses actif (%) | DIRECTOR | 20,48 | 14,86 | 14,87 | **7,37** | **−7,50 pp** |
| | CINEMATIC | 22,38 | 15,26 | 15,22 | **7,65** | **−7,57 pp** |
| | DREAMSCAPE | 22,24 | 15,56 | 15,50 | **7,96** | **−7,54 pp** |
| GR max limiteur basses (dB) | DIRECTOR | −1,384 | −1,457 | −1,482 | **−0,857** | +0,625 |
| | CINEMATIC | −1,584 | −1,697 | −1,666 | **−0,861** | +0,805 |
| | DREAMSCAPE | −1,753 | −1,686 | −1,651 | **−0,894** | +0,757 |
| Ducking voix/basses (dB) | DIRECTOR | −0,343 | −0,329 | −0,329 | **−0,394** | **−0,065** |
| | CINEMATIC | −0,492 | −0,533 | −0,532 | **−0,594** | **−0,062** |
| | DREAMSCAPE | −0,499 | −0,495 | −0,497 | **−0,554** | **−0,057** |
| Oscillations voix/min | DIRECTOR | 115,6 | 123,8 | 121,1 | **119,7** | −1,4 |
| | CINEMATIC | 132,6 | 124,5 | 122,5 | **121,8** | −0,6 |
| | DREAMSCAPE | 134,1 | 139,5 | 136,1 | **130,6** | −5,5 |

**Mesuré** : limiteur basses deux fois moins actif, réduction max divisée par ~2, basses mieux
préservées (+0,05 dB), voix stable/oscillations en baisse ; **mais** ducking voix/basses légèrement
plus négatif (−0,06 dB vs V0.38/V0.39) et Δ voix moyen −0,03 dB. Le seuil V0.39 de ducking (0,05 dB)
a été porté à 0,08 dB avec justification et ancienne valeur conservée (voir AUDIT_V040.md §4).

## 4. Détail par signal (CINEMATIC ; les 3 modes sont dans le CSV)

| Signal | Δ voix V39 → V40 | Δ basses V39 → V40 | Voix steady V39 → V40 | p05 V39 → V40 | Lim. basses % V39 → V40 | GR max V39 → V40 |
|---|---|---|---|---|---|---|
| `voice_only` | 1,380 → 1,380 | +0,206 → +0,210 | 0,969 → 1,005 | −0,198 → −0,133 | 0 → 0 | 0 → 0 |
| `bass_only` | 0,390 → 0,387 | −0,019 → −0,019 | 0,827 → 0,827 | −0,135 → −0,135 | 0 → 0 | 0 → 0 |
| `voice_bass_sync` | 2,091 → 2,088 | −0,130 → −0,112 | 1,341 → 1,345 | 0,725 → 0,729 | 21,8 → **18,3** | −2,181 → −2,239 |
| `voice_kicks` | 2,383 → 2,375 | −0,059 → −0,059 | 0,953 → 0,962 | 1,304 → 1,304 | 13,2 → 12,7 | −0,736 → −0,779 |
| **`voice_sustained_bass`** | 2,021 → **1,974** | −0,397 → **−0,294** | 0,954 → 0,962 | 0,927 → **0,833** | **47,6 → 0,0** | −3,324 → **0,000** |
| `strong_bass_transients` | 0,879 → 0,869 | −0,137 → −0,135 | 2,968 → 3,018 | −0,175 → −0,195 | 0 → 0 | 0 → 0 |
| `electronic_drop` | 2,706 → 2,697 | +0,076 → +0,077 | 2,320 → 2,298 | 0,834 → 0,834 | 4,5 → 4,3 | −0,238 → −0,224 |
| `fast_transition` | 1,019 → 1,011 | +0,465 → +0,462 | 6,775 → 6,759 | −1,330 → −1,338 | 0 → 0 | 0 → 0 |
| **`compressed_mix`** | **−3,643 → −3,882** | −3,769 → **−3,348** | **1,876 → 2,223** | **−4,975 → −5,092** | 70,1 → **47,6** | −6,021 → −6,021 |
| `dynamic_mix` | 3,880 → 3,793 | +0,817 → +0,795 | 5,435 → 5,437 | 1,591 → 1,599 | 0 → 0 | 0 → 0 |
| **`rich_voice_bass`** | 2,648 → 2,639 | +0,076 → **+0,116** | **0,972 → 1,154** | 1,370 → 1,372 | 10,2 → **1,2** | −5,823 → **−0,208** |

Lecture CINEMATIC ; les 3 modes et V0.34–V0.40 sont dans le CSV.

### Résultats contradictoires à signaler

- **`compressed_mix`** : les basses gagnent +0,42 dB et le limiteur basses passe de 70,1 % à 47,6 %,
  mais la voix perd **−0,239 dB** de gain moyen, son pas max se dégrade de **1,876 → 2,223 dB**
  (+0,35) et p05 de −4,975 → −5,092. Le ducking mesuré s'améliore (1,065 → 0,472 dB) mais la voix
  baisse globalement plus fort. **C'est une régression relative sur ce signal dense**, compensée
  dans la moyenne 11 signaux par les autres fixtures ; elle n'est pas masquée.
- **`voice_sustained_bass`** : basses +0,10 dB, limiteur 0 %, mais voix −0,047 dB et p05 CINEMATIC
  −0,094 dB. Léger compromis, contraire à l'objectif « voix devant ».
- **`voice_kicks`** : quasi identique (voix −0,008 dB, basses −0,0004 dB, limiteur 12,7 % vs 13,2 %).
- **`rich_voice_bass`** : gros gain sur les basses (limiteur 10,2 → 1,2 %, GR max −5,82 → −0,21 dB,
  basses +0,04 dB) et p05 vocal stable (+0,002 dB), **mais** pas max voix dégradé de 0,972 →
  1,154 dB (+0,18) ; les deux constats sont conservés.

## 5. Basses soutenues vs transitoires (test `lowLimiterIgnoresSustainedBassButStillCatchesTransients`)

| Fixture | V0.39 actif % / GR max | **V0.40 actif % / GR max** |
|---|---|---|
| `voice_sustained_bass` DIRECTOR | 46,7 % / −3,260 dB | **0,0 % / 0,000 dB** |
| `voice_sustained_bass` CINEMATIC | 47,6 % / −3,324 dB | **0,0 % / 0,000 dB** |
| `voice_sustained_bass` DREAMSCAPE | 48,0 % / −2,972 dB | **0,0 % / 0,000 dB** |
| `voice_kicks` DIRECTOR | 13,7 % / −1,048 dB | 13,5 % / −1,029 dB |
| `voice_kicks` CINEMATIC | 13,2 % / −0,736 dB | 12,7 % / −0,779 dB |
| `voice_kicks` DREAMSCAPE | 13,2 % / −0,828 dB | 13,5 % / −0,848 dB |

**Mesuré** : la porte d'onset élimine totalement l'action sur les basses tenues sans désarmer les
kicks.

**Fixture étage direct isolé** (directive sèche, composants 0) : à l'amplitude normalisée 0,90
initiale, les basses soutenues et les kicks restent sous `LOW_MIX_CEIL` 0,94 → **0,00 %/0,00 dB
pour V0.39 et V0.40** (ancien résultat conservé ; ce test ne mesurait rien). En mettant la même
forme à ×1,35 dans la plage du limiteur : basses soutenues **V0.39 91,87 %/−2,12 dB → V0.40
0,00 %/0,00 dB** ; kicks **V0.39 27,27 %/−1,13 dB → V0.40 27,20 %/−1,13 dB**. La fixture 0,90 non
modifiée reste couverte par le banc complet (`voice_kicks` 12,7–13,5 %, `voice_sustained_bass` 0 %).

## 6. Corrélations voix / protections (`voice_limiter_corr_v040.csv`, 5 signaux × 3 modes)

Moyennes (DIRECTOR / CINEMATIC / DREAMSCAPE) :

| Grandeur | V0.40 |
|---|---|
| corr(gain voix, activité basses) | −0,231 / −0,347 / −0,349 |
| corr(gain voix, limiteur basses) | **−0,054 / −0,064 / −0,069** |
| corr(gain voix, rider) | **+0,161 / +0,137 / +0,132** |
| corr(gain voix, reste limiteur final) | +0,015 / +0,077 / +0,004 |
| corr(gain voix, garde TP) | +0,181 / +0,150 / +0,146 |

V0.39 : corr limiteur basses −0,089/−0,093/−0,109 ; rider +0,163/+0,133/+0,126 ; reste
+0,011/+0,006/+0,010 ; garde TP +0,170/+0,155/+0,151. **Mesuré** : le limiteur basses est moins
corrélé à la voix ; le rider reste la protection la plus corrélée (positive : il monte la voix avec
le niveau) et la garde TP corrèle positivement. Corrélation ≠ causalité : ces coefficients ne
séparent pas les protections.

Points par signal (CINEMATIC) : `voice_sustained_bass` corr limiteur 0,000, corr rider +0,304,
corr TP +0,432 ; `compressed_mix` corr limiteur −0,218, corr rider +0,004, corr bass level −0,066 ;
`voice_kicks` corr bass level −0,401.

## 7. Cartographie du signal (5 étapes × 11 signaux, moyennes)

| Étape | Δ voix | Δ basses | TP max | Écrêtages cumulés | Voix p05 min |
|---|---:|---:|---:|---:|---:|
| 1_source | 0,000 | 0,000 | 0,9800 | 0 | 0,000 |
| 2_bandes_dry | −0,509 | −0,396 | 0,9809 | 0 | — |
| 3_spatial_et_gardes_internes | **+1,480** | +0,133 | **1,8187** | **39 259** | — |
| 4_apres_true_peak_guard | +1,209 | −0,145 | 0,9804 | **0** | — |
| 5_finale_chaine_v040 | +1,394 | −0,210 | **0,9797** | **0** | — |

`compressed_mix` étapes : dry Δvoix −3,942 / Δbasses −3,179, TP 0,9801 ; spatial+gardes internes
Δvoix −1,140 / Δbasses −0,702, **TP 1,8187**, **38 405 écrêtages flottants** ; après garde TP
Δvoix −3,741 / Δbasses −3,413, TP 0,9804, 0 écrêtage ; final Δvoix −3,882 / Δbasses −3,348,
TP 0,9797, 0 écrêtage. `rich_voice_bass` : étape 3 TP 1,1383 / 23 écrêtements, étape 4 0.
**Mesuré (déduit)** : la perte de présence sur `compressed_mix` naît surtout à l'étage spatial +
gardes internes (voix −1,14 dB avant garde TP) puis la garde TP/limiteur final retire encore
−2,6 dB de voix et −2,65 dB de basses ; la garde TP est indispensable pour ramener 1,8187 à 0,9804.
Le mécanisme exact (rider du wet guard, AGC, garde) n'est pas isolé par cette seule cartographie.

## 8. Limites

- **Mesuré** : JVM desktop, fixtures synthétiques ; aucun Pixel 6a, aucun Android 16, aucune écoute.
- **Déduit** : le limiteur basses est mieux ciblé ; le ducking, le rider et la garde TP restent des
  protecteurs de mélange, pas de voix.
- **Hypothèse** : la réduction du GR basses et l'augmentation des basses devraient se percevoir
  favorablement ; non vérifié.
- **Non validé** : musique réelle (3 titres absents), voix derrière basses résolue, pompage, casque.
- **Non fait** : aucune séparation de sources (ni modèle ni séparation classique) ; pas de
  revendication de séparation vocale ; pas de « voice priority » boostant artificiellement la voix.

## Fichiers

`MusicSpatialStageV040.kt`, `V040BassVocalTest.kt` (4 tests), `bass_vocal_v040.csv`,
`bass_vocal_stages_v040.csv`, `voice_limiter_corr_v040.csv`, WAV `bv_*` (original/V034/V037/V040
CINEMATIC), graphes `bass_vocal_v040.svg`, `bass_vocal_stages_v040.svg`.
