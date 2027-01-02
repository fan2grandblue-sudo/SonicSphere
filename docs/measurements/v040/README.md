# Mesures V0.40.0-alpha01 (26 CSV, 104 WAV, 14 SVG)

**Toutes les mesures de ce dossier sont des mesures JVM desktop sur fixtures synthétiques
déterministes (48 kHz, blocs 256, 8 s sauf mention).** Aucun Pixel 6a, aucun Android 16, aucun
émulateur, aucun décodeur Android, aucun morceau original, aucune écoute humaine. Les résultats ne
prouvent ni la perception, ni le comportement ART/AudioTrack/MediaCodec.

## CSV (générés par les tests JVM `V040*Test`)

| Fichier | Lignes | Contenu | Test source |
|---|---:|---|---|
| `ab_v040.csv` | 336 | 16 items × 7 versions (V0.34–V0.40) × 3 modes : voix, basses, balance, pan, side, gestes, TP, protections, latence | `V040AbComparisonTest` |
| `ab_summary_v040.csv` | 21 | Moyennes 16 items par version × mode | `V040AbComparisonTest` |
| `performance_v040.csv`, `memory_ab_v040.csv` | 21 / 1 | Temps, mémoire par version, tas avant/après | `V040AbComparisonTest` |
| `cpu_runs_v040.csv` | 360 | Passes CPU individuelles (4 versions × 3 modes × 6 matériaux × 5 passes) | `V040CpuTest` |
| `cpu_summary_v040.csv` (+ `_normal`, `_flag`) | 12 | Résumé CPU par version × mode ; copie normale et copie avec `-XX:-DontCompileHugeMethods` | `V040CpuTest` |
| `cpu_runs_v040_flag.csv` | 360 | Passes CPU avec `-XX:-DontCompileHugeMethods` | `V040CpuTest` flag |
| `cpu_ablation_v040.csv` | 27 | Ablation par composant vs scène complète | `V040CpuTest` |
| `micro_v040.csv` | 4 | Micro-benchs par composant, allocations | `V040CpuTest` |
| `memory_v040.csv` | 7 | Mémoire heap/allocations | `V040CpuTest` |
| `balance_v040.csv` | 36 | 12 signaux × 3 modes × V0.34–V0.40 : biais, erreur, excursion, side, corrélation, gain pan | `V040BalanceTest` |
| `balance_categories_v040.csv` | 6 | Même signal, directive fixe CINÉMATIC, servo ON vs OFF | `V040BalanceTest` |
| `bass_vocal_v040.csv` | 231 | 11 signaux × 7 versions × 3 modes : voix, basses, duck, limiteur basses, TP | `V040BassVocalTest` |
| `bass_vocal_stages_v040.csv` | 55 | 5 étapes × 11 signaux | `V040BassVocalTest` |
| `voice_limiter_corr_v040.csv` | 15 | 5 signaux × 3 modes : corrélations voix/protections | `V040BassVocalTest` |
| `ab_configs_v040.csv` | 17 | Configs A–J, une variable à la fois + interactions | `V040ProtectionTest` |
| `peak_guard_timeline_v040.csv` | 800 | Chronologie 10 ms : basses, limiteur basses, garde TP | `V040ProtectionTest` |
| `distortion_v040.csv` | 13 | THD/IMD garde, étage, chaîne, conditions séparées | `V040ProtectionTest` |
| `true_peak_estimator_v040.csv` | 8 | Estimateur 4× 12 taps vs référence 16× sinc | `V040ProtectionTest` |
| `spatial_v040.csv` | 168 | 8 items × 7 versions × 3 modes : pan, side, corr, largeur, azimut, distance, gestes | `V040SpatialTest` |
| `preanalysis_v040.csv` | 4 | WAV 16/24, MP3 JLayer, M4A JAAD : scores, cache, confiance | `V040PreanalysisTest` |
| `startup_v040.csv` | 3 | Démarrage SMART par mode : blocs neutres, fades, latence, gap | `V040SmartStartupTest` |
| `startup_midstream_v040.csv` | 1 | Activation en cours de lecture : pas, volume Δ, latence | `V040SmartStartupTest` |

## WAV (104 fichiers)

`wav/` : originaux et sorties de comparaison (normalisés pour l'écoute, pas pour la mesure dBFS) :

- `bench_*_original/v034/v036/v037/v038/v039/v040_cinematic.wav` — 3 items A/B (`brickwall_pop`,
  `hot_bass_voice`, `structured_track`).
- `bv_*_original/v034/v037/v040_cinematic.wav` — 11 signaux du banc voix/basses (V0.34/V0.37/V0.40
  pour 4 signaux clés, V0.40 pour tous).
- `stage_*_1_source/3_spatial_et_gardes_internes/4_apres_true_peak_guard/5_finale_chaine_v040.wav` —
  5 signaux × 4 étapes.
- `pg39_*.wav` — 11 configurations de protection A–J + original.

## Graphiques SVG (`charts/`, générés par `scripts/analysis_v040.py`)

`cpu_v040.svg`, `cpu_ablation_v040.svg`, `bass_vocal_v040.svg`, `low_limiter_v040.svg`,
`voice_corr_v040.svg`, `balance_v040.svg`, `balance_categories_v040.svg`, `ab_voice_v040.svg`,
`ab_balance_v040.svg`, `spatial_v040.svg`, `spatial_side_v040.svg`, `protection_v040.svg`,
`peak_guard_timeline_v040.svg`, `distortion_v040.svg`.

## Reproduction

```bash
export JAVA_HOME=$HOME/tools/jdk17 ANDROID_HOME=$HOME/tools/android-sdk
export PATH=$HOME/tools/jdk17/bin:$PATH GRADLE_USER_HOME=$HOME/.gradle
$HOME/tools/gradle-8.7/bin/gradle --offline \
  -Dorg.gradle.jvmargs='-Xmx3072m -XX:MaxMetaspaceSize=768m' \
  -Pkotlin.daemon.jvmargs='-Xmx3072m' :app:testDebugUnitTest \
  --tests 'com.sonicsphere.core.stage.V040*Test'
# copie CPU normale / drapeau JIT
cp docs/measurements/v040/cpu_summary_v040.csv docs/measurements/v040/cpu_summary_v040_normal.csv
JAVA_TOOL_OPTIONS='-XX:-DontCompileHugeMethods' $HOME/tools/gradle-8.7/bin/gradle --offline \
  -Dorg.gradle.jvmargs='-Xmx3072m -XX:MaxMetaspaceSize=768m' \
  -Pkotlin.daemon.jvmargs='-Xmx3072m' :app:testDebugUnitTest \
  --tests 'com.sonicsphere.core.stage.V040CpuTest'
cp docs/measurements/v040/cpu_summary_v040.csv docs/measurements/v040/cpu_summary_v040_flag.csv
# restauration de la copie normale si besoin, puis contrôles + SVG
python3 scripts/analysis_v040.py
```

## Comment lire

- Chaque CSV contient **tous** les signaux et **tous** les modes ; les moyennes des rapports ne
  remplacent jamais les lignes individuelles.
- Les résultats contradictoires sont conservés (voix CINE/DREAM, `compressed_mix`,
  `rich_voice_bass`, side CINÉMATIC, biais DREAM, pans durs, `spectral_diff`).
- Les fichiers `*_v039` historiques ne sont pas dans ce dossier ; les colonnes V0.34–V0.39 sont
  recalculées dans les CSV V0.40 avec la même chaîne de test. Les CSV `docs/measurements/v023…v039`
  sont restaurés après la suite complète (les anciens tests les réécrivent).
- Distinction mesuré / déduit / hypothèse / non testé / non validé : voir
  `docs/LIMITS_V040.md`, `docs/AUDIT_V040.md`, `docs/SECOND_AUDIT_V040.md`.
