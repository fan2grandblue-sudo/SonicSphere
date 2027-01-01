# Mesures V0.37

Toutes les mesures de ce dossier sont **synthétiques et JVM desktop** (48 kHz, blocs 256,
OpenJDK 17). Elles ne proviennent pas d'un Pixel 6a, d'Android 16, d'une écoute réelle, ni de
morceaux originaux (Grand Blue OP1, Cyberpunk OST).

## Contenu

| Fichier | Origine | Description |
|---|---|---|
| `peak_guard_ab_v037.csv` | `V037PeakGuardTest` | Configs A (original) / B (garde seule) / C (spatial sans garde) / D (V0.36 complète) / E (V0.37 complète) |
| `peak_guard_timeline_v037.csv` | `V037PeakGuardTest` | Chronologie 10 ms : énergie basses, énergie voix, gain limiteur basses, gains garde V0.36/V0.37, déclenchements |
| `ab_v037.csv`, `ab_summary_v037.csv` | `V037AbComparisonTest` | 16 items × 4 versions × 3 modes ; synthèse par version/mode |
| `bass_vocal_v037.csv`, `bass_vocal_stages_v037.csv` | `V037BassVocalTest` | 11 signaux × 4 versions × 3 modes ; audit par étage V0.37 |
| `balance_v037.csv` | `V037BalanceTest` | 10 signaux × 3 modes × V0.34–V0.37 |
| `balance_stages_v037.csv`, `balance_stages_summary_v037.csv` | `V037BalanceStagesTest` | Audit par étage CINEMATIC (split basses/dry, spatial, pré-TP, après TP, finale) |
| `performance_v037.csv` | `V037AbComparisonTest` | Débit temps réel par version/mode |
| `memory_v037.csv` | `V037AbComparisonTest` | Tas JVM desktop début/fin (pas RSS Android) |
| `startup_v037.csv`, `startup_midstream_v037.csv` | `V037SmartStartupTest` | Premier bloc actif, zéro neutre, fades, latence 263 éch. = 5,479 ms, activation en cours de lecture |
| `wav/` | tests V0.37 | 75 WAV : `pg_original/A/B/C/D/E` (Peak Guard), `bv_*` (basses/voix + étages), `bench_*_original/v034/v036/v037` (A/B) |
| `charts/*.svg` | `scripts/analysis_v037.py` | Graphiques : chronologie garde, configs A–E, A/B, basses/voix, équilibre, étages, performance, démarrage |

## Reproduction

```bash
export JAVA_HOME=$HOME/tools/jdk17 ANDROID_HOME=$HOME/tools/android-sdk
export PATH=$JAVA_HOME/bin:$PATH
$HOME/tools/gradle-8.7/bin/gradle :app:testDebugUnitTest \
  --tests "com.sonicsphere.core.stage.V037*Test" --console=plain
python3 scripts/analysis_v037.py   # doit afficher « Contrôles V0.37 OK »
```

Les WAV et CSV sont des sorties de bancs de test ; les SVG sont régénérés par le script d'analyse.
