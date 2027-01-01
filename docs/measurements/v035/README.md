# Mesures V0.35 (`docs/measurements/v035/`)

Toutes les mesures sont issues des tests JVM desktop (`./gradlew :app:testDebugUnitTest`),
pas d'un Pixel 6a. Fixtures : `app/src/test/resources/v035/` générées par
`scripts/gen_v035_fixtures.py` (13 fichiers WAV/MP3/M4A, ~7,1 Mo, ffmpeg).

| Fichier | Contenu |
|---|---|
| `preanalysis_v035.csv`, `preanalysis_v035.txt` | 10 fixtures analysées par la chaîne commune (WAV 16/24/32f, MP3 CBR/VBR/court, M4A AAC-LC stéréo/mono/longs 120 s) : durées PCM, trames, événements, sections, confiance, temps d'analyse, codecs |
| `ab_v035.csv` | 192 rendus : 16 matériaux × 4 versions (v030/v033/v034/v035) × 3 modes, toutes métriques (true peak, voix, basses, balance, spatialisation, gestes, télémétrie) |
| `ab_summary_v035.csv` | Moyennes par version × mode des métriques clés |
| `tables_v035.md` | Tableaux Markdown générés par `scripts/analysis_v035.py --markdown` |
| `balance_v035.csv` | 30 rendus : 10 signaux × 3 modes, V0.33/V0.34/V0.35 (biais, erreur 1 s, résidus par bande, panoramique, excursion) |
| `performance_v035.csv` | Temps réel × par config (16 items × 4 versions × 3 modes) |
| `memory_v035.csv` | Δ tas JVM (desktop, pas RSS Android) |
| `wav/` | WAV comparatifs V0.34/V0.35 par item et mode (`ab_v035_<item>_<mode>_v034/v035.wav`, 48 kHz) |

Non inclus / non produit : aucun WAV de prélecture externe (pas de capture réelle sans
appareil), aucune mesure Pixel 6a, aucune écoute.

Script d'analyse : `python3 scripts/analysis_v035.py [--markdown]` (vérifie 0 écrêtage,
crête ≤ 0,971 FS, colonnes finies, résume les CSV).
