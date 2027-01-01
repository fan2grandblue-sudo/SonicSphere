# Comparaisons A/B V0.34 → V0.37

Fichiers : `docs/measurements/v037/ab_v037.csv` (192 lignes : 16 items × 4 versions × 3 modes),
`ab_summary_v037.csv`, WAV comparatifs `wav/bench_*_original|v034|v036|v037.wav` (6 items),
graphique `charts/ab_comparison_v037.svg`.

## 1. Protocole

16 items synthétiques de 8 s (musique structurée, électronique dense, basses + voix, voix seule,
impulsions, bruit, etc.), rendus dans les chaînes complètes V0.34, V0.35, V0.36 et V0.37 avec le
même directeur/analyse pour chaque version, en DIRECTOR, CINEMATIC et DREAMSCAPE. Mesures :
énergie par bandes, stabilité voix, équilibre, panoramique, side, azimut, garde TP, limiteur basses,
CPU. Aucun morceau original.

## 2. Synthèse par mode (moyenne 16 items)

| Métrique | V0.34 DIR / CINE / DREAM | V0.35 | V0.36 | **V0.37** |
|---|---|---|---|---|
| Variation voix max hors démarrage (dB) | 2,23 / 3,07 / 3,40 | 2,18 / 3,03 / 3,31 | 1,97 / 2,85 / 3,20 | **1,95 / 3,03 / 3,26** |
| Variation voix max brute (dB) | 2,34 / 3,12 / 3,50 | 2,79 / 3,55 / 3,76 | 2,50 / 3,30 / 3,54 | **2,50 / 3,54 / 3,69** |
| Voix p05 (dB) | −0,57 / −0,57 / −0,57 | −0,59 / −0,47 / −0,45 | −0,33 / −0,26 / −0,23 | **−0,21 / −0,20 / −0,13** |
| Δ voix (dB) | 0,81 / 1,24 / 1,33 | 1,03 / 1,52 / 1,62 | 1,24 / 1,64 / 1,75 | **1,30 / 1,86 / 2,03** |
| Δ basses (dB) | −0,216 / −0,214 / −0,216 | −0,209 / −0,190 / −0,181 | −0,064 / −0,021 / −0,014 | **−0,130 / −0,078 / −0,053** |
| Excursion panoramique (dB) | 6,68 / 8,01 / 7,77 | 6,88 / 7,96 / 7,64 | 6,27 / 7,83 / 7,30 | **6,82 / 8,28 / 7,82** |
| Part side (%) | 19,2 / 25,6 / 26,5 | 19,4 / 26,2 / 26,8 | 18,6 / 24,7 / 25,5 | **19,8 / 27,4 / 28,2** |
| Azimut |abs| | 0,204 / 0,444 / 0,454 | 0,211 / 0,431 / 0,432 | 0,211 / 0,431 / 0,432 | **0,240 / 0,441 / 0,439** |
| Corrélation intercanale | 0,616 / 0,489 / 0,469 | 0,615 / 0,475 / 0,465 | 0,628 / 0,505 / 0,489 | **0,604 / 0,453 / 0,436** |
| Garde TP active (%) | 0 | 37,3 / 39,3 / 40,5 | 18,0 / 18,8 / 18,4 | **16,3 / 17,5 / 17,3** |
| Garde TP réduction max (dB) | 0 | −1,31 / −1,46 / −1,49 | −1,30 / −1,40 / −1,47 | **−0,97 / −1,05 / −1,14** |
| Limiteur basses actif (%) | 0 | 0 | 0 | **18,5 / 21,0 / 20,4** |
| Limiteur basses réduction max (dB) | 0 | 0 | 0 | **−1,51 / −1,66 / −1,65** |
| Crête vraie estimée max | ≤ 1,053 | ~0,80 | ~0,80 | **0,9803** (pire item) |
| Hard clips | 0 | 0 | 0 | **0** |

## 3. Points clés

- **Voix** : variation max hors démarrage revenue au niveau V0.34 ou mieux ; en CINEMATIC/DREAMSCAPE
  elle reste 0,18 / 0,07 dB au-dessus de V0.36 (mais sous V0.34). La voix p05 progresse de +0,12 à
  +0,20 dB par rapport à V0.36 : la voix n'est plus atténuée par les basses.
- **Basses** : Δ basses reste au-dessus de V0.34 dans les trois modes (−0,053 à −0,130 dB) ;
  V0.36 était plus proche de 0 (−0,014 à −0,064 dB). Le limiteur basses prend ~20 % d'activité et
  jusqu'à −1,66 dB sur les crêtes.
- **Spatial** : excursion panoramique, part side et azimut dépassent V0.35 en CINEMATIC et
  DREAMSCAPE ; DIRECTOR reste légèrement sous V0.35 en panoramique (6,82 vs 6,88) mais au-dessus en
  side (19,8 vs 19,4 %) et azimut (0,240 vs 0,211).
- **Garde TP** : moins active qu'en V0.36 (−1,7 à −1,3 pp) et réductions max plus douces
  (−0,97 à −1,14 dB contre −1,30 à −1,47 dB), au prix d'une crête vraie max 0,9803 contre ~0,95.
- **CPU** : passage final en suite complète 25,05× temps réel moyen (23,3–26,6× par mode) contre
  30,43× pour V0.36, soit 0,823× en temps thread CPU (la VM partagée ralentit V0.37 mesuré en
  dernier) ; en passages isolés : 0,927–1,047× (moyenne 0,941–1,003×). Détail et limites dans
  `PERFORMANCE_V037.md`.
- **Mémoire** : tas JVM 206,9 → 241,2 Mo en suite complète (delta +34,4 Mo, partagé avec
  134 classes), 47,5 → 43,8 Mo en isolé ; pas une RSS Android.

## 4. Limites

- Banc synthétique de 16 items : ne remplace pas Grand Blue OP1 ni Cyberpunk OST.
- Les WAV fournis sont des signaux de test, pas des extraits de morceaux protégés.
- Aucun test d'écoute ; les critères « faible / fort / audible » ne sont pas évalués.
