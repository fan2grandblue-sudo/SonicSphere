# Mesures V0.41.0-alpha01

**Environnement :** JVM desktop OpenJDK 17, 48 kHz, blocs 256 (sauf mention), signaux synthétiques.
**Aucun Pixel 6a, aucun Android 16, aucun ART, aucune écoute humaine, aucun morceau réel.**
Toutes les valeurs sont reproductibles par les tests `com.sonicsphere.core.stage.V041*Test`
(voir `docs/TEST_REPORT_V041.md`). Les mesures historiques V0.23–V0.40 restent dans les dossiers
`v023` à `v040`.

## Contenu

- **24 fichiers CSV** : `balance_focus_v041.csv` (22 signaux × 3 modes × 3 niveaux, V0.40/V0.41),
  `balance_stages_v041.csv` (10 étapes), `balance_time_v041.csv` (40 points, 10 ms),
  `bass_vocal_v041.csv` (11 signaux × modes × V0.34–V0.41), `bass_vocal_stages_v041.csv`,
  `bass_vocal_stagestaps_v041.csv` (10 étapes), `voice_limiter_corr_v041.csv`,
  `spatial_v041.csv` (8 items × 3 modes × V0.34–V0.41), `ab_configs_v041.csv` (20 configurations
  A–L sur la scène V0.41 + références A39/A38), `distortion_v041.csv` (THD/IMD),
  `true_peak_estimator_v041.csv` (4× vs 16× sinc), `peak_guard_timeline_v041.csv` (800 points),
  `ab_v041.csv` (384 rendus : 16 items × 8 versions × 3 modes), `ab_summary_v041.csv`,
  `performance_v041.csv`, `memory_ab_v041.csv`, `cpu_runs_v041.csv`, `cpu_summary_v041.csv`,
  `cpu_ablation_v041.csv`, `micro_v041.csv`, `memory_v041.csv`, `preanalysis_v041.csv`,
  `startup_v041.csv`, `startup_midstream_v041.csv`.
- **105 WAV** dans `wav/` : originaux et sorties de référence (banc A/B 16 matériaux, banc
  voix/basses, banc protections A–L, banc spatial), niveaux normalisés pour écoute comparative
  (non écoutés dans cette mission).
- **`SUMMARY_V041.md`** : résumé généré par `python3 scripts/analysis_v041.py` à partir des CSV.
- **`charts/`** : 8 graphiques SVG générés (`balance_focus`, `bass_vocal`, `bass_duck`,
  `spatial_pan`, `spatial_width`, `protection`, `distortion`, `cpu`). Il n'y a pas de graphique
  dédié pour `peak_guard_timeline_v041.csv` ni pour l'ablation CPU (données CSV seulement).

## Précautions de lecture

- `balance_focus_v041.csv` : `abs_err_db` est trompeuse sur les pans durs (dénominateur dB, ~160 dB) ;
  utiliser `win_err_mean_db`, `win_err_max_db` et les cas individuels. Les directives de ce banc
  sont fixes (azimut 0) : `balance_move_mean = 0` y est attendu ; le gel en mouvement est mesuré
  par `V041CoreTest.stageWiresMovementFreezeIntoBalanceObserver` et par `ab_v041.csv`
  (`balance_move_mean` V0.41 0,39/0,68/0,74 vs V0.40 0,20/0,35/0,41).
- `bass_vocal_v041.csv` : les anciennes versions V0.34 peuvent dépasser TP 1,0 (1,044) ; V0.41
  reste ≤ 0,982 sur ce banc et ≤ 0,980 sur le banc A/B. Les étapes 03–05 sont des bus parallèles.
- `true_peak_estimator_v041.csv` : l'estimateur 4× n'est pas certifié ITU-R BS.1770.
- `distortion_v041.csv` : `chain_thd v041_hot_1k` mesure TP 1,0184 en sortie du harnais `V036Chain`
  (limite ouverte documentée dans `LIMITS_V041.md`) ; la scène A41 est à 0,9798.
- `cpu_*_v041.csv` : JVM HotSpot uniquement ; ne pas présenter comme des performances Pixel 6a.
- `ab_configs_v041.csv` : les lignes B–L sont des ablations de la **scène V0.41** (défaut corrigé
  après le second audit) ; A39/A38 sont les références V0.40/V0.38.
