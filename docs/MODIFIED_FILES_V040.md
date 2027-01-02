# Fichiers modifiés et créés — V0.40.0-alpha01

Base : `main` à `3bcba1c` (V0.39.0-alpha01, commit de synchronisation README). Branche :
`v0.40.0-alpha01`. Aucun fichier historique de mesure `docs/measurements/v023…v039/` n'est modifié
volontairement ; les CSV historiques réécrits par la suite complète sont restaurés après celle-ci.

## Code applicatif (Kotlin)

| Fichier | Statut | Rôle V0.40 |
|---|---|---|
| `app/src/main/java/com/sonicsphere/core/stage/MusicSpatialStageV040.kt` | **Nouveau** | Étage V0.40 : side boost adapté au pan source (`SIDE_PAN_TAU_S=0.40`, 2,5→9 dB, réduction max 80 %), porte d'onset du limiteur basses (RMS rapide 20 ms / lente 300 ms, ratio 1,35, en plus de la porte de crête), composants V040 ; `process()` = 7 279 bytecodes (< 8 000) |
| `app/src/main/java/com/sonicsphere/core/stage/StereoBalanceV040.kt` | **Nouveau** | Copie V0.39 avec `BIAS_TAU_MOVE_S` 3,00 → 1,80 s et `update(..., targetWetBalDb)` (contrepoids wet au pan source) ; servo always-on, bornes ±2,4 dB, slew 1,50 dB/s inchangés |
| `app/src/main/java/com/sonicsphere/core/stage/SpatialEngineV040.kt` | **Nouveau** | Copie V0.39 ; ITD voix 0 µs honnête, aucun DSP inventé |
| `app/src/main/java/com/sonicsphere/core/stage/TruePeakGuardV040.kt` | **Nouveau** | Copie V0.39 ; seuils et look-ahead 135 éch. inchangés |
| `app/src/main/java/com/sonicsphere/core/stage/SmartSpatialDirectorV040.kt` | **Nouveau** | Directeur + `SmartSpatialSystemV040` : accents DIRECTOR = PING_PONG ponctuels ; CINEMATIC renforce expansion/convergence selon section ; DREAMSCAPE alterne expansion/approche (suivi de polarité) ; formes convergent/divergent/spirale/profondeur renforcées ; reset efface `accentUntilMs` et `lastPolarity` |
| `app/src/main/java/com/sonicsphere/core/engine/EngineCore.kt` | Modifié | Pending/stage/accesseurs V040, reset, branche de rendu V040 prioritaire, `predictiveAttack` inclut V040 ; V0.39 conservé pour A/B |
| `app/src/main/java/com/sonicsphere/core/smart/SmartEngine.kt` | Modifié | `enableSpatialV040`, `spatialSystemV040`, télémétrie/lookahead V040, hooks score/timeline/clear/seek/reset, tick et démarrage/repli V040 |
| `app/src/main/java/com/sonicsphere/service/EngineHub.kt` | Modifié | Chemin applicatif basculé sur V040 (`enableSpatialV040=true`), télémétrie, lookahead et diagnostics V040 ; anciens flags V0.39 à `false` |
| `app/build.gradle.kts` | Modifié | `versionCode 46 → 47`, `versionName 0.39.0-alpha01 → 0.40.0-alpha01` |

Aucune dépendance ajoutée. Aucune permission ajoutée. Aucun asset audio ajouté.

## Tests (JVM)

| Fichier | Statut | Rôle |
|---|---|---|
| `app/src/test/java/com/sonicsphere/core/stage/V036Chain.kt` | Modifié | `Version.V40`, accesseurs V040, moyennes `sidePanScaleMean` / `sourcePanDbMean` |
| `app/src/test/java/com/sonicsphere/core/stage/V040CoreTest.kt` | Nouveau | Bytecode (< 8 000), passthrough, ITD 0, stress |
| `app/src/test/java/com/sonicsphere/core/stage/V040AbComparisonTest.kt` | Nouveau | 16 items × 7 versions (V34–V40) × 3 modes = 336 rendus |
| `app/src/test/java/com/sonicsphere/core/stage/V040BassVocalTest.kt` | Nouveau | 11 signaux × 7 versions × 3 modes = 231 lignes ; porte d'onset sur basses soutenues vs kicks ; 5 étages ; corrélations voix/protections |
| `app/src/test/java/com/sonicsphere/core/stage/V040BalanceTest.kt` | Nouveau | 12 signaux × 3 modes, V34–V40, catégories ON/OFF, boucle fermée |
| `app/src/test/java/com/sonicsphere/core/stage/V040SpatialTest.kt` | Nouveau | 8 items × 7 versions × 3 modes = 168 lignes, identité des 3 modes en DSP, reset accent |
| `app/src/test/java/com/sonicsphere/core/stage/V040ProtectionTest.kt` | Nouveau | Configs A–J (17), chronologie, THD/IMD, estimateur true peak |
| `app/src/test/java/com/sonicsphere/core/stage/V040SmartStartupTest.kt` | Nouveau | Démarrage, activation en cours, seek/piste/fallback/pause |
| `app/src/test/java/com/sonicsphere/core/stage/V040CpuTest.kt` | Nouveau | CPU 5 passes × 6 matériaux × 3 modes × 4 versions, ablation, micro-benchs, drapeau JIT |
| `app/src/test/java/com/sonicsphere/core/stage/V040PreanalysisTest.kt` | Nouveau | Préanalyse WAV/MP3/M4A V0.40, cache, invalidation, annulation |
| `V039*Test.kt` | Conservés | Historique V0.39 (non modifiés) |

## Documentation (nouvelle)

`docs/AUDIT_V040.md`, `docs/SECOND_AUDIT_V040.md`, `docs/AUDIO_SIGNAL_PATH_V040.md`,
`docs/BASS_VOCAL_STABILITY_V040.md`, `docs/PEAK_GUARD_ANALYSIS_V040.md`,
`docs/STEREO_BALANCE_V040.md`, `docs/SPATIAL_V040.md`, `docs/SMART_STARTUP_V040.md`,
`docs/PREANALYSIS_V040.md`, `docs/PERFORMANCE_V040.md`,
`docs/OPEN_SOURCE_RESEARCH_V040.md`, `docs/AB_COMPARISONS_V040.md`, `docs/TEST_REPORT_V040.md`,
`docs/LIMITS_V040.md`, `docs/MODIFIED_FILES_V040.md`, `docs/RELEASE_NOTES_V040.md`,
`docs/releases/v0.40.0-alpha01.md`, `docs/measurements/v040/README.md`.

## Mesures (nouvelles, `docs/measurements/v040/`)

CSV de bancs (`ab_v040`, `ab_summary_v040`, `performance_v040`, `memory_v040`, `memory_ab_v040`,
`cpu_runs_v040`, `cpu_summary_v040`, `cpu_runs_v040_flag`, `cpu_summary_v040_flag`,
`cpu_ablation_v040`, `micro_v040`, `balance_v040`, `balance_categories_v040`, `bass_vocal_v040`,
`bass_vocal_stages_v040`, `voice_limiter_corr_v040`, `ab_configs_v040`,
`peak_guard_timeline_v040`, `distortion_v040`, `true_peak_estimator_v040`, `spatial_v040`,
`preanalysis_v040`, `startup_v040`, `startup_midstream_v040`, copies `*_normal.csv` / `*_flag.csv`),
WAV de comparaison (`wav/`) et graphiques SVG (`charts/`, générés par `scripts/analysis_v040.py`).

## Scripts (nouveaux)

- `scripts/analysis_v040.py` — contrôles de cohérence et génération des SVG V0.40.
- `scripts/update_readme_v040.py` — mise à jour README (historique conservé).
