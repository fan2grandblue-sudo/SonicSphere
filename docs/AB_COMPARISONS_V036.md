# Comparaisons A/B V0.34 / V0.35 / V0.36

## Protocole

`V036AbComparisonTest` : 16 matériaux synthétiques/contrôlés (voix, basses, kicks, drops, percussion rapide,
mix compressé, dynamique, bruit, pop, etc.) × 3 versions (v034, v035, v036) × 3 modes (DIRECTOR, CINEMATIC,
DREAMSCAPE) = **144 rendus**, 8 s à 48 kHz, alignés à 135 échantillons. Sorties : `ab_v036.csv`,
`ab_summary_v036.csv`, `performance_v036.csv`, `memory_v036.csv`, WAV comparatifs `wav/bench_*` (V0.34/V0.36),
et `tables_v036.md` généré par `scripts/analysis_v036.py --markdown` (analyse indépendante).
Signal d'essai : aucun morceau original (Grand Blue / Cyberpunk absents).

## Synthèse (moyennes 16 matériaux par mode)

| Métrique | DIR V0.34 | DIR V0.35 | **DIR V0.36** | CIN V0.34 | CIN V0.35 | **CIN V0.36** | DRE V0.34 | DRE V0.35 | **DRE V0.36** |
|---|---|---|---|---|---|---|---|---|---|
| Voix step max hors démarrage (dB) | 2,231 | 2,180 | **1,966** | 3,065 | 3,027 | **2,853** | 3,396 | 3,314 | **3,197** |
| Voix step max brut (dB) | 2,343 | 2,786 | **2,501** | 3,123 | 3,552 | **3,304** | 3,502 | 3,758 | **3,544** |
| Voix p05 (dB) | −0,566 | −0,591 | **−0,332** | −0,566 | −0,474 | **−0,261** | −0,571 | −0,447 | **−0,225** |
| Δ voix (dB) | 0,807 | 1,031 | **1,241** | 1,236 | 1,516 | **1,644** | 1,334 | 1,617 | **1,749** |
| Δ basses (dB) | −0,216 | −0,209 | **−0,064** | −0,214 | −0,190 | **−0,021** | −0,216 | −0,181 | **−0,014** |
| True peak max | 1,053 | 0,985 | **0,985** | 1,040 | 0,985 | **0,985** | 1,041 | 0,985 | **0,985** |
| Pan excursion (dB) | 6,680 | 6,876 | **6,268** | 8,014 | 7,959 | **7,831** | 7,772 | 7,635 | **7,301** |
| Side (%) | 19,219 | 19,350 | **18,562** | 25,575 | 26,231 | **24,694** | 26,500 | 26,756 | **25,469** |
| Corrélation | 0,616 | 0,615 | **0,628** | 0,489 | 0,475 | **0,505** | 0,469 | 0,465 | **0,489** |
| Az |moy| | 0,204 | 0,211 | **0,211** | 0,444 | 0,431 | **0,431** | 0,454 | 0,432 | **0,432** |
| |Biais balance final| (dB) | 1,603 | 0,428 | **0,343** | 2,102 | 0,582 | **0,505** | 2,030 | 0,610 | **0,527** |
| Temps réel moyen (JVM) | 27,69× | 8,50× | **25,28×** | — | — | — | — | — | — |

## Analyse

- **Voix** : V0.36 est le meilleur des trois en stabilité hors démarrage dans les 3 modes et en p05. Le brut
  reste au-dessus de V0.34 mais sous V0.34 + 0,5 dB (limite de fade de démarrage identifiée et documentée).
- **Basses** : perte quasi nulle (−0,01 à −0,06 dB) contre −0,18 à −0,22 dB en V0.34/V0.35 ; pas de baisse
  globale.
- **Spatialisation** : gestes identiques (az_abs), mais side et pan excursion légèrement inférieurs à V0.35
  (−0,8 à −1,5 pp side ; −1,6 à −8,9 % pan excursion) ; voir [SPATIALIZATION_V036.md](SPATIALIZATION_V036.md)
  et [LIMITS_V036.md](LIMITS_V036.md).
- **Balance** : amélioration des trois modes en A/B (CINE 0,582 → 0,505 ; DREAM 0,610 → 0,527 ; DIR 0,428 →
  0,343). Banc balance dédié : CINE 0,516 → 0,482 ; DREAM 0,648 → 0,477 ; DIR 0,368 → 0,409 (+0,041,
  sous le seuil révisé +0,12 dB) ; centré DREAM −1,149 → −0,798.
- **CPU** : 25,28× vs 8,50× (**2,97×**) ; V0.34 27,69× ; garde 1,95× plus rapide (379,0× vs 194,5×).
- **True-peak** : 0,985 constamment, aucun hard clip.

## WAV et CSV

- WAV : `docs/measurements/v036/wav/` — `bench_<item>_<mode>_v034.wav` / `_v036.wav` (comparaisons),
  `bv_<signal>_original.wav` / `_v036_cinematic.wav`, `stage_<signal>_<étage>.wav` pour 5 signaux clés.
- CSV : `ab_v036.csv`, `ab_summary_v036.csv`, `balance_v036.csv`, `bass_vocal_v036.csv`,
  `bass_vocal_stages_v036.csv`, `performance_v036.csv`, `memory_v036.csv`, `truepeak_perf_v036.csv`,
  synthèse `tables_v036.md`, index `docs/measurements/v036/README.md`.
- Analyse indépendante : `python3 scripts/analysis_v036.py --markdown` vérifie comptes, 0 hard clip,
  crêtes ≤ 0,971, true-peak V0.36 ≤ 1,0, colonnes finies.
