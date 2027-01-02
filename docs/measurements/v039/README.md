# Mesures V0.39

Toutes les mesures de ce dossier sont **synthétiques et JVM desktop** (48 kHz, blocs 256, OpenJDK 17).
Elles ne proviennent pas d'un Pixel 6a, d'Android 16, d'une écoute réelle ni de morceaux originaux
(Grand Blue OP1 « Grand Blue » de Shōnan no Kaze, Cyberpunk OST, Black Sorrow). Les décodeurs Android
MediaExtractor/MediaCodec n'ont pas été exécutés (MP3 = JLayer JVM, M4A = JAAD JVM).

## Contenu

| Fichier | Origine | Description |
|---|---|---|
| `ab_v039.csv`, `ab_summary_v039.csv` | `V039AbComparisonTest` | 16 items × 6 versions (V0.34–V0.39) × 3 modes = **288 lignes** ; synthèse par version/mode |
| `performance_v039.csv`, `memory_ab_v039.csv` | `V039AbComparisonTest` | Débit temps réel JVM par version/mode ; tas JVM du banc A/B (pas RSS) |
| `bass_vocal_v039.csv`, `bass_vocal_stages_v039.csv`, `voice_limiter_corr_v039.csv` | `V039BassVocalTest` | 11 signaux × 6 versions × 3 modes = 198 lignes ; 5 étages × 11 = 55 ; corrélations voix/protections 15 lignes (5 signaux × 3 modes) |
| `balance_v039.csv`, `balance_categories_v039.csv` | `V039BalanceTest` | 12 signaux × 3 modes = **36 lignes** (V0.34–V0.39 en colonnes) ; catégories ON/OFF (6 signaux) |
| `ab_configs_v039.csv`, `peak_guard_timeline_v039.csv`, `distortion_v039.csv`, `true_peak_estimator_v039.csv` | `V039ProtectionTest` | 17 configs A–J ; chronologie 10 ms (800 lignes) ; 13 mesures THD/IMD ; estimateur 4× vs 16× (8 lignes) |
| `spatial_v039.csv` | `V039SpatialTest` | 8 items × 6 versions × 3 modes = **144 lignes** |
| `startup_v039.csv`, `startup_midstream_v039.csv` | `V039SmartStartupTest` | Premier bloc actif, 0 neutre, fades, latence 263 éch. ; activation en cours |
| `preanalysis_v039.csv` | `V039PreanalysisTest` | WAV 44,1 kHz, WAV mono 48 kHz, MP3, M4A ; cache réel, score/invalidation |
| `cpu_runs_v039.csv`, `cpu_summary_v039.csv`, `cpu_runs_v039_flag.csv`, `cpu_summary_v039_flag.csv` | `V039CpuTest` | 270 rendus mesurés (5 passes) en mode JVM normal et avec `-XX:-DontCompileHugeMethods` |
| `cpu_ablation_v039.csv`, `micro_v039.csv`, `memory_v039.csv` | `V039CpuTest` | Ablation par composant (5 tours entrelacés), micro-benchs, tas/allocations |
| `wav/` | tests V0.39 | WAV A/B (`bench_*`), basses/voix (`bv39_*`), Peak Guard (`pg39_*`), démarrage |
| `charts/*.svg` | `scripts/analysis_v039.py` | Graphiques : CPU, ablation, voix, limiteur basses, corrélations, balance, catégories, A/B voix, A/B balance, spatial, side, protection, chronologie, distorsion |

## Reproduction

```bash
export JAVA_HOME=$HOME/tools/jdk17 ANDROID_HOME=$HOME/tools/android-sdk
export PATH=$JAVA_HOME/bin:$PATH
$HOME/tools/gradle-8.7/bin/gradle --offline :app:testDebugUnitTest \
  --tests "com.sonicsphere.core.stage.V039*Test" --console=plain
python3 scripts/analysis_v039.py   # contrôle les CSV et régénère les graphiques SVG

# Preuve du drapeau JIT (même test, limite DontCompileHugeMethods retirée) :
$HOME/tools/gradle-8.7/bin/gradle --stop
JAVA_TOOL_OPTIONS="-XX:-DontCompileHugeMethods" $HOME/tools/gradle-8.7/bin/gradle --offline \
  -Dorg.gradle.jvmargs="-Xmx3072m -XX:MaxMetaspaceSize=768m" -Pkotlin.daemon.jvmargs="-Xmx3072m" \
  :app:testDebugUnitTest --tests "com.sonicsphere.core.stage.V039CpuTest" --rerun
# puis comparer cpu_summary_v039_flag.csv (écart V0.38/V0.39 ≈ 1,0×) et cpu_summary_v039.csv (≈ 1,9×).
```

Notes : les CSV contiennent les versions antérieures recalculées avec la même chaîne de test ; de
petits écarts avec les CSV d'époque sont possibles. Les CSV V0.34–V0.38 restent dans
`docs/measurements/v034…v038/`. `cpu_summary_v039.csv`/`cpu_runs_v039.csv` sont le passage **normal** ;
les fichiers `*_flag.csv` sont le passage avec `-XX:-DontCompileHugeMethods`. Les mesures `true_peak_est`
sont des estimations 4× 12 taps, pas des true-peak certifiés.
