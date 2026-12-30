# Mesures v0.31 — banc A/B et garde-fous

Banc JVM 48 kHz, `V031Chain` (vrai chemin `SmartEngine → EngineCore → MusicSpatialStageV030/V031 → limiteur`). 9 matériaux × 2 versions × 3 modes = 54 rendus de 8 s. Aucun morceau commercial, aucun appareil physique, aucune écoute humaine.

## Fichiers

| Fichier | Contenu |
|---|---|
| `ab_v031.csv` | 54 lignes × 44 colonnes : qualité signal, voix, basses, spatialisation, gestes, garde-fous. |
| `mode_differences_v031.csv` | Synthèse par version et mode (9 items) : azimut, orbite, largeur, air, gestes, GR, voix, garde-fous. |
| `guard_summary_v031.csv` | Synthèse par item V031 : wet/bass guard, crête pré-limiteur, GR, voix. |
| `performance_v031.csv` | Temps réel moyen/pire par configuration (9 × 8 s). |
| `memory_v031.csv` | Delta de tas JVM pour 54 rendus (pas une RSS appareil). |
| `wav/` | 15 WAV PCM 48 kHz 16 bits, niveau égalisé à 0,10 RMS (−20 dBFS), crête ≤ 0,98 : 3 originaux (`structured_track`, `hot_bass_voice`, `electronic_dense`), 3 rendus v0.30 DREAMSCAPE et 9 rendus v0.31 (3 items × 3 modes) pour ces mêmes items. Aucun WAV v0.30 DIRECTOR/CINEMATIC, aucun WAV `sudden_transitions` ni pour les 6 autres items. |

## Colonnes clés de `ab_v031.csv`

- Signal : `max_peak`, `hard_clip`, `delta_rms_db`, `delta_sub_db`, `limiter_gr_max_db`, `rms_step_max_db`, `prelimiter_peak_max`.
- Voix : `voice_p05_db`, `voice_step_max_db`, `voice_osc_per_min`, `voice_bass_corr`, `delta_voice_db`, `voice_band_delta_mean_db`, `voice_band_delta_min_db`.
- Basses : `delta_sub_db`, `bass_band_delta_mean_db`, `bass_guard_min_db`, `bass_guard_active_pct`.
- Spatial : `az_mean`, `az_abs`, `az_max`, `az_high_abs`, `az_air_abs`, `mean_orbit`, `mean_wide`, `mean_air`, `side_out_pct`, `corr_out`, `gesture_distinct`, `gesture_runs`, `mean_gesture_s`.
- Équilibre : `balance_in_db`, `balance_out_db`, `balance_abs_mean_db`, `balance_drift_db`.
- Garde-fous : `wet_guard_min_db`, `wet_guard_active_pct`, `bass_guard_min_db`, `bass_guard_active_pct`, `prelimiter_peak_max`.
- Intelligence : `usable_pct` (état musical exploitable).

## Analyse rapide

```bash
python3 scripts/analysis_v031.py
```

Le script lit `ab_v031.csv`, affiche les moyennes par version/mode, les pires cas de voix/basses/GR et vérifie la cohérence (0 écrêtage, crête ≤ 0,971, 54 lignes).

## Réserves

- `wav/` : 15 fichiers (~22 Mo avec les CSV) ; les mesures sont desktop JVM, pas Pixel 6a.
- `prelimiter_peak_max` peut dépasser 1,0 FS (jusqu'à 1,408 FS) : le limiteur aval garantit 0,970.
- `memory_v031.csv` mesure le tas JVM, pas la mémoire native ni la RSS Android.
