# Mesures v0.32 — banc A/B, garde-fous et distorsion

Banc JVM 48 kHz, `V032Chain` (vrai chemin `SmartEngine → EngineCore → MusicSpatialStageV030/V031/V032 → limiteur`). 16 matériaux × 3 versions × 3 modes = **144 rendus** de 8 s. Aucun morceau commercial, aucun appareil physique, aucune écoute humaine.

## Fichiers

| Fichier | Contenu |
|---|---|
| `ab_v032.csv` | 144 lignes × 67 colonnes : qualité signal, voix, basses, spatialisation, gestes, GR limiteur, crêtes pré-limiteur, garde-fou wet, protecteur du bus reste (moyenne / max / actif), trims texture/high/voix, tasseur de basses, confiance voix, `midWetScale`, dry, équilibre. |
| `mode_differences_v032.csv` | Synthèse par version et mode (16 items) : moyennes et pires cas voix, GR, crêtes, wet, reste, basses, spatial, dry. |
| `guard_summary_v032.csv` | Synthèse par item et mode pour V032 (48 lignes) : voix, garde-fou wet, trims, protecteur reste, crête pré-limiteur, GR, tasseur, Δ sub / 60–180, `voiceConfidence`, `midWetScale`, dry. |
| `performance_v032.csv` | Temps réel moyen / pire par configuration (9 × 16 rendus de 8 s). |
| `memory_v032.csv` | Delta de tas JVM pour 144 rendus (pas une RSS appareil). |
| `distortion_v032.csv` | Banc de distorsion étage seul (18 lignes) : THD, THD+N (dominé par la dérive AGC), IMD, crête de sortie, pour V030/V031/V032, sinus 440 Hz et deux tons (1,00 + 1,35 kHz ; 80 Hz + 1 kHz) à niveaux modéré et chaud. |
| `wav/` | 32 WAV PCM 48 kHz 16 bits, niveau égalisé à 0,10 RMS (−20 dBFS), crête ≤ 0,98 : 6 originaux (`structured_track`, `hot_bass_voice`, `electronic_dense`, `brickwall_pop`, `voice_only`, `powerful_bass`), 6 rendus V031 DREAMSCAPE, 2 rendus V031 CINEMATIC (`brickwall_pop`, `hot_bass_voice`), 18 rendus V032 (6 items × 3 modes). Aucun WAV V030 ici. |

## Colonnes clés de `ab_v032.csv`

- Signal : `max_peak`, `hard_clip`, `delta_rms_db`, `limiter_gr_mean_db`, `limiter_gr_max_db`, `limiter_gr_active_pct`, `prelimiter_peak_max`, `rms_step_max_db`, `usable_pct`.
- Voix : `voice_p05_db`, `voice_step_max_db`, `voice_osc_per_min`, `voice_bass_corr`, `delta_voice_db`, `voice_band_delta_mean_db`, `voice_band_delta_min_db`, `voice_raw_delta_mean_db`, `voice_raw_delta_min_db`, `voice_conf_mean`, `mid_wet_scale_mean`.
- Basses : `delta_sub_db`, `delta_subbass_20_60_db`, `delta_bass_60_180_db`, `bass_crest_delta_db`, `bass_guard_min_db`, `bass_guard_max_red_db`, `bass_guard_active_pct`.
- Garde-fou wet : `wet_guard_min_db`, `wet_guard_max_red_db`, `wet_guard_active_pct`, `wet_tex_min`, `wet_high_min`, `wet_voice_min`, `dry_gain_mean`.
- Protecteur du bus reste : `rest_lim_mean_db`, `rest_lim_max_red_db`, `rest_lim_active_pct`.
- Spatial : `az_mean`, `az_abs`, `az_max`, `az_high_abs`, `az_air_abs`, `mean_orbit`, `mean_wide`, `mean_air`, `side_out_pct`, `corr_out`, `gesture_distinct`, `gesture_runs`, `mean_gesture_s`.
- Équilibre : `balance_in_db`, `balance_out_db`, `balance_abs_mean_db`, `balance_drift_db`.

## Analyse et contrôles

```bash
python3 scripts/analysis_v032.py
```

Le script lit `ab_v032.csv`, écrit `mode_differences_v032.csv` et `guard_summary_v032.csv`, affiche les moyennes par version/mode, les pires cas et les items restant sous V030, puis vérifie : 144 lignes, 16 items, 0 écrêtage dur, crête ≤ 0,971, valeurs finies, `wet_tex_min` ≥ 0,55, `wet_guard_min_db` ≥ −4,2 dB, `rest_lim_max_red_db` ≥ −8 dB, crête pré-limiteur max et GR max V032 ≤ celles de V031.

Résultat attendu : `OK : 144 lignes, 0 écrêtage dur, crête ≤ 0,971, garde-fous bornés, crête/GR max v0.32 ≤ v0.31`.

## Réserves

- Mesures desktop JVM sur VM partagée ; pas de Pixel 6a, pas d'écoute humaine.
- `prelimiter_peak_max` peut dépasser 1,0 FS (jusqu'à 1,703 FS sur `compressed_mix` DREAMSCAPE) : le limiteur aval garantit 0,970 FS en sortie.
- `memory_v032.csv` mesure le tas JVM, pas la mémoire native ni la RSS Android.
- `thdn_db` du banc de distorsion inclut la dérive lente de l'AGC (≈ −25 à −28 dB sur toutes les versions, y compris V030) : il ne doit pas être lu comme une distorsion harmonique ; utiliser `thd_db` et `imd_db`.
- Les WAV sont normalisés à 0,10 RMS pour l'écoute ; ils ne servent pas à mesurer les niveaux absolus (utiliser les CSV).
