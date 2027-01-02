# Fichiers modifiés et ajoutés — V0.39.0-alpha01

Base : `main` à `891af80` (V0.38.0-alpha01). Tous les fichiers ci-dessous sont commités sur la branche
`v0.39.0-alpha01`. Les archives non suivies préexistantes (`release_assets_v0.18…v0.38`, `backup_v0.17`,
`SonicSphere_v0.17*.zip`) restent hors dépôt ; `release_assets_v0.39/` est créé hors dépôt (APK + SHA-256).

## Code de production (modifié)

| Fichier | Changement |
|---|---|
| `app/src/main/java/com/sonicsphere/core/engine/EngineCore.kt` | Branchement V0.39 ; extraction `renderSpatialLayers()` (render 9 133 → 7 258 bytecodes) ; accès télémétrie V0.39 |
| `app/src/main/java/com/sonicsphere/core/smart/SmartEngine.kt` | `enableSpatialV039`, `spatialSystemV039`, chargement/seek/reset V0.39, accesseurs |
| `app/src/main/java/com/sonicsphere/service/EngineHub.kt` | Moteur V0.39 par défaut (`enableSpatialV039=true`), télémétrie UI V0.39 |
| `app/build.gradle.kts` | `versionCode` 45 → 46, `versionName` `0.39.0-alpha01` |

## Code de production (nouveau, copies V0.38 avec correctifs ciblés)

| Fichier | Changement vs V0.38 |
|---|---|
| `app/src/main/java/com/sonicsphere/core/stage/MusicSpatialStageV039.kt` | `process()` découpé en helpers (8 167 → 7 173 bytecodes), DSP identique ; `lastTpGuardGain()` |
| `app/src/main/java/com/sonicsphere/core/stage/StereoBalanceV039.kt` | τ biais 0,80 → 3,00 s si source centrée (`|inBal| < 3 dB`) et mouvement (`azMove` 0,15–0,85) ; `lastBiasMove` |
| `app/src/main/java/com/sonicsphere/core/stage/TruePeakGuardV039.kt` | Copie V0.38 + `lastBlockMinGain()` (diagnostic) |
| `app/src/main/java/com/sonicsphere/core/stage/SmartSpatialDirectorV039.kt` | Copie V0.38 + remise à zéro d'`accentUntilMs` (reset, resetAnticipation, startupDirective) |
| `app/src/main/java/com/sonicsphere/core/stage/SpatialEngineV039.kt` | Copie V0.38 (ITD voix 0 µs) |

## Tests (modifié / nouveau)

| Fichier | Rôle |
|---|---|
| `app/src/test/java/com/sonicsphere/core/stage/V036Chain.kt` | Support `Version.V39` + `balanceMoveMean` |
| `app/src/test/java/com/sonicsphere/core/stage/V039CoreTest.kt` | Bytecode, ITD 0, stress, invariants |
| `app/src/test/java/com/sonicsphere/core/stage/V039AbComparisonTest.kt` | 16 items × 6 versions × 3 modes (288 lignes), CPU A/B |
| `app/src/test/java/com/sonicsphere/core/stage/V039BassVocalTest.kt` | 11 signaux × 6 versions × 3 modes (198 lignes), 5 étages, corrélations |
| `app/src/test/java/com/sonicsphere/core/stage/V039BalanceTest.kt` | 12 signaux × 3 modes, catégories ON/OFF, test unitaire boucle fermée |
| `app/src/test/java/com/sonicsphere/core/stage/V039SpatialTest.kt` | 8 items × 6 versions × 3 modes (144 lignes), identité V0.38=V0.39, reset accent |
| `app/src/test/java/com/sonicsphere/core/stage/V039ProtectionTest.kt` | Configs A–J (17), chronologie, THD/IMD, estimateur true peak |
| `app/src/test/java/com/sonicsphere/core/stage/V039SmartStartupTest.kt` | Démarrage, activation en cours, seek/piste/fallback/pause |
| `app/src/test/java/com/sonicsphere/core/stage/V039CpuTest.kt` | Banc CPU 5 passes × 6 matériaux × 3 modes × 3 versions, ablation, micro-benchs, drapeau JIT |
| `app/src/test/java/com/sonicsphere/core/stage/V039PreanalysisTest.kt` | Préanalyse WAV/MP3/M4A V0.39, cache, invalidation, annulation |

## Documentation (nouveau)

`docs/AUDIT_V039.md`, `docs/SECOND_AUDIT_V039.md`, `docs/PERFORMANCE_V039.md`,
`docs/BASS_VOCAL_STABILITY_V039.md`, `docs/PEAK_GUARD_ANALYSIS_V039.md`, `docs/STEREO_BALANCE_V039.md`,
`docs/SPATIAL_V039.md`, `docs/SMART_STARTUP_V039.md`, `docs/PREANALYSIS_V039.md`,
`docs/OPEN_SOURCE_RESEARCH_V039.md`, `docs/AB_COMPARISONS_V039.md`, `docs/AUDIO_SIGNAL_PATH_V039.md`,
`docs/LIMITS_V039.md`, `docs/TEST_REPORT_V039.md`, `docs/MODIFIED_FILES_V039.md`,
`docs/RELEASE_NOTES_V039.md`, `docs/measurements/v039/README.md` ; fiche de release
`docs/releases/v0.39.0-alpha01.md` (commit de synchronisation après publication).

## Mesures (nouveau, `docs/measurements/v039/`)

CSV : `ab_v039`, `ab_summary_v039`, `performance_v039`, `memory_v039`, `memory_ab_v039`,
`cpu_runs_v039`, `cpu_summary_v039`, `cpu_runs_v039_flag`, `cpu_summary_v039_flag`, `cpu_ablation_v039`,
`micro_v039`, `balance_v039`, `balance_categories_v039`, `bass_vocal_v039`, `bass_vocal_stages_v039`,
`voice_limiter_corr_v039`, `ab_configs_v039`, `peak_guard_timeline_v039`, `distortion_v039`,
`true_peak_estimator_v039`, `spatial_v039`, `preanalysis_v039`, `startup_v039`, `startup_midstream_v039`
(+ copies `*_normal.csv` / `*_flag.csv` du banc CPU). WAV (`wav/`, 98 fichiers), graphiques SVG
(`charts/`, générés par `scripts/analysis_v039.py`).

## Scripts (nouveau)

`scripts/analysis_v039.py` (contrôles + 14 SVG), `scripts/update_readme_v039.py` (mise à jour README,
historique conservé).

## README

`README.md` : version publiée, lien APK, SHA-256, documentation, notes V0.39 ; toutes les sections
historiques V0.38 et antérieures sont conservées.
