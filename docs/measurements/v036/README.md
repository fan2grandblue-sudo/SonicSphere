# Mesures V0.36 (`docs/measurements/v036/`)

Toutes les mesures sont issues des tests JVM desktop (`./gradlew :app:testDebugUnitTest`), pas d'un Pixel 6a.
Aucun morceau original (Grand Blue OP1, OST Cyberpunk) n'est utilisé : matériaux synthétiques/contrôlés.

| Fichier | Contenu |
|---|---|
| `ab_v036.csv` | 144 rendus : 16 matériaux × 3 versions (v034/v035/v036) × 3 modes, toutes métriques |
| `ab_summary_v036.csv` | Moyennes par version × mode |
| `balance_v036.csv` | 30 rendus : 10 signaux × 3 modes (biais, erreur, résidus low/high, panoramique) |
| `bass_vocal_v036.csv` | 99 rendus : 11 signaux ciblés × 3 versions × 3 modes |
| `bass_vocal_stages_v036.csv` | 55 lignes : 11 signaux × 5 étages (source → bandes dry → spatial+gardes internes → après true-peak → finale) |
| `performance_v036.csv` | Temps réel × par configuration (16 items × 3 versions × 3 modes) |
| `memory_v036.csv` | Δ tas JVM sur 144 rendus (+180,2 Mo en run suite complète ; +14,4 Mo isolé) — desktop, pas RSS Android |
| `truepeak_perf_v036.csv` | Garde seul 8 s : V0.35 41,13 ms (194,5×) vs V0.36 21,11 ms (379,0×), speedup 1,949× |
| `tables_v036.md` | Tableaux Markdown générés par `scripts/analysis_v036.py --markdown` |
| `wav/` | 55 WAV 48 kHz : `bench_*` A/B v034/v036, `bv_*` originaux + v036 CINEMATIC, `stage_*` 3 étages pour 5 signaux clés |

Analyse indépendante : `python3 scripts/analysis_v036.py [--markdown]` vérifie les comptes, 0 hard clip,
crête ≤ 0,971, colonnes finies, true-peak V0.36 ≤ 1,0.

Non produit : aucun WAV de capture externe, aucune mesure Pixel 6a, aucune écoute humaine.
