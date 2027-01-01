# Restauration spatiale V0.38 — amplitude, mouvements, gestes, trois modes

Mesures : `V038SpatialTest` (`docs/measurements/v038/spatial_v038.csv`, 8 items × 5 versions × 3 modes =
120 lignes) et `V038AbComparisonTest` (16 items × 5 versions × 3 modes, `ab_summary_v038.csv`).
Synthétiques JVM uniquement ; aucune écoute réelle : ces métriques ne prouvent pas une immersion perçue.

## Synthèse par mode (moyenne des 8 items structurés)

| Version | Mode | Excursion pan (dB) | Vitesse pan (dB/s) | Side moyen (%) | Excursion side (pp) | Corrélation | `|az|` moyen | Gestes exécutés | Trajectoires distinctes | Durée moy. geste (s) |
|---|---|---|---|---|---|---|---|---|---|---|
| V0.34 | DIRECTOR | 8,96 | 74,42 | 19,56 | 34,31 | 0,631 | 0,187 | 4,75 | 3,12 | 1,79 |
| V0.35 | DIRECTOR | 9,25 | 74,05 | 19,81 | 34,72 | 0,627 | 0,195 | 4,75 | 3,12 | 1,79 |
| V0.36 | DIRECTOR | 8,40 | 75,06 | 18,62 | 30,99 | 0,652 | 0,195 | 4,75 | 3,12 | 1,79 |
| V0.37 | DIRECTOR | 9,14 | 76,37 | 19,91 | 32,94 | 0,621 | 0,221 | 4,75 | 3,12 | 1,79 |
| **V0.38** | **DIRECTOR** | **9,55** | **76,19** | **19,93** | **33,30** | **0,620** | **0,206** | **5,50** | **3,88** | **1,55** |
| V0.34 | CINEMATIC | 10,29 | 71,67 | 30,22 | 46,04 | 0,408 | 0,431 | 7,88 | 5,62 | 1,04 |
| V0.35 | CINEMATIC | 10,14 | 68,91 | 31,38 | 49,11 | 0,381 | 0,406 | 8,62 | 6,38 | 0,94 |
| V0.36 | CINEMATIC | 10,04 | 69,82 | 29,08 | 45,16 | 0,429 | 0,406 | 8,62 | 6,38 | 0,94 |
| V0.37 | CINEMATIC | 10,58 | 70,09 | 31,61 | 47,39 | 0,379 | 0,416 | 8,75 | 6,50 | 0,93 |
| **V0.38** | **CINEMATIC** | **10,64** | **68,34** | **31,34** | **46,76** | **0,385** | **0,378** | **9,75** | **6,88** | **0,83** |
| V0.34 | DREAMSCAPE | 10,03 | 67,14 | 32,59 | 49,78 | 0,355 | 0,445 | 6,50 | 4,38 | 1,27 |
| V0.35 | DREAMSCAPE | 9,86 | 66,73 | 32,69 | 49,65 | 0,351 | 0,409 | 7,00 | 4,62 | 1,17 |
| V0.36 | DREAMSCAPE | 9,34 | 66,31 | 30,81 | 46,63 | 0,389 | 0,409 | 7,00 | 4,62 | 1,17 |
| V0.37 | DREAMSCAPE | 9,92 | 67,26 | 33,55 | 49,68 | 0,336 | 0,418 | 7,00 | 4,62 | 1,17 |
| **V0.38** | **DREAMSCAPE** | **10,22** | **64,98** | **33,65** | **49,52** | **0,336** | **0,371** | **6,75** | **5,00** | **1,23** |

Valeurs DREAMSCAPE finales après désactivation D7 des accents/respiration (le mode conserve le
vocabulaire organique V0.37 ; voir banc A/B : pan 7,95 dB vs V0.37 7,82, side 28,22 vs 28,24, az 0,397
vs 0,439, gestes 7,13 vs 7,06, trajectoires 5,19 vs 4,63, voix 3,278 vs 3,264 dB).

## Ce qui change réellement en V0.38

1. **Gestes ponctuels synchronisés** (`SmartSpatialDirectorV038`) : sur événement `ACCENT` confiance ≥ 0,40,
   cooldown 1,3 s, geste court (DIRECTOR 700–950 ms, CINEMATIC 600–850 ms, DREAM 650–950 ms), amplitude
   ×0,85 pendant toute la durée du geste (`accentUntilMs` ; le second audit a corrigé une version antérieure qui n'appliquait l'échelle qu'au premier tick). Les gestes sont plus nombreux et plus courts (tableau ci-dessus).
2. **Respiration/focalisation** : après 2 gestes de fond, HOLD de 1 100–1 800 ms (DIRECTOR) ou
   650–1 150 ms (CINEMATIC). Le temps moyen en mouvement (`|az|`) baisse de ~6–9 % : ce n'est pas une
   régression mais le but demandé (ne pas transformer toute la musique en mouvement permanent).
3. **DREAMSCAPE** : accents/respiration désactivés (D7) car ils dégradaient le résidu d'équilibre
   statique (1,456 → 1,372 dB) et la variation voix (+0,080 → +0,014 dB sur le banc A/B). Le mode
   conserve son vocabulaire organique/hold V0.37 ; le second audit a aussi corrigé l'échelle d'accent
   (×0,85 appliquée sur toute la durée du geste via `accentUntilMs`).
4. **Pas de son artificiel** : aucun bruit, aucune texture, aucun générateur ajouté ; seuls le signal
   musical, les filtres, l'ambiance et le panning existants sont pilotés.

## Identité des modes (V0.38)

- **DIRECTOR** : le plus centré (corrélation 0,620, side 19,9 %), le plus rapide en pan (76,3 dB/s),
  accentue ponctuellement sans excès ; voix ≤ V0.34.
- **CINEMATIC** : le plus large (side 31,3 %, excursion 46,8 pp), le plus de gestes (9,75) et de
  trajectoires (6,88), durées courtes (0,83 s), accentuation ample.
- **DREAMSCAPE** : side le plus élevé (33,7 %), corrélation la plus faible (0,334), comportement moins
  prévisible (trajectoires 5,75), mais sans les accents/respiration V0.38.

## Limites

- La séparation « voix / basses / batterie / instruments » n'existe pas : le moteur agit sur des bandes
  et des indices spectraux, pas sur des sources séparées. Aucune prétention de séparation parfaite.
- Aucune preuve perceptive : l'immersion réelle reste à valider sur Pixel 6a (protocole d'écoute dans
  `AB_COMPARISONS_V038.md`).
- CINEMATIC perd ~2,5 % de vitesse pan et ~6 % de `|az|` moyen contre V0.37 au profit des pauses.
