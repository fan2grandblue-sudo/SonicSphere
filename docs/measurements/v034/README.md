# Mesures V0.34 — mode d'emploi et inventaire

Toutes les mesures sont **desktop JVM** (48 kHz, blocs de 256 échantillons, chaîne réelle
`SmartEngine` + `EngineCore`), générées par les tests `V034*`. Ce ne sont **ni des écoutes
humaines ni des mesures sur Pixel 6a / Android 16**.

## Fichiers

| Fichier | Contenu | Producteur |
|---|---|---|
| `ab_v034.csv` | 192 rendus : 16 matériaux × 4 versions (v030, v032, v033, v034) × 3 modes SMART ; ~110 colonnes (voix, basses, distorsion, balance, pan, side, corrélation, largeur, azimut, gardiens, compresseur, corrélation finale, rôles, anticipation, prélecture) | `V034AbComparisonTest` |
| `balance_v034.csv` | 30 lignes : 10 signaux de balance × 3 modes, avant/après v0.33/v0.34, biais par bande, corrections max, excursion de pan | `V034BalanceTest` |
| `spatial_v034.csv` | 48 lignes : 8 items × 2 versions (v033/v034) × 3 modes ; pan, vitesse, croisements, side, corrélation, largeur, azimuts, profondeur, élévation, gestes, trajectoires | `V034SpatialTest` |
| `distortion_v034.csv` | THD/IMD/true-peak estimé sur sinus, paire chaude, paire 80 Hz+1 kHz et signal complexe, v030/v032/v033/v034 | `V034DistortionTest` |
| `lookahead_profiles_v034.csv` | Profils OFF / 0,5 s / 1 s / 2 s / 3 s : latence réelle, futur bufferisé, mémoire, blocs d'amorçage, CPU sur 6 s, facteur temps réel | `V034LookaheadTest` |
| `performance_v034.csv` | Débit temps réel par configuration (moyenne et pire item) | `V034AbComparisonTest` |
| `memory_v034.csv` | Delta de tas JVM sur le banc (pas la RSS Android) | `V034AbComparisonTest` |
| `wav/` | 54 fichiers WAV 16 bits / 48 kHz : `bench_<item>_<version>_<mode>.wav` pour v0.33 et v0.34 dans les 3 modes + v0.30/v0.32 en CINEMATIC (6 items), `chain_v034_<mode>_voice_only.wav` (3), `lookahead_off.wav`, `lookahead_s1.wav`, `lookahead_fallback.wav` | tests V034 |

## Régénérer

```bash
export JAVA_HOME=$HOME/tools/jdk17 ANDROID_HOME=$HOME/tools/android-sdk
export PATH=$HOME/tools/jdk17/bin:$PATH
./gradlew :app:testDebugUnitTest --offline --rerun \
  --tests "com.sonicsphere.core.stage.V034*"
python3 scripts/analysis_v034.py
```

Durée indicative : ~3 min sur la JVM de la VM. Les CSV sont réécrits dans ce dossier ; les WAV
sont régénérés à l'identique (pas de source aléatoire).

## Lire les colonnes clés de `ab_v034.csv`

- Voix : `voice_p05_db` (5e percentile du niveau voix par rapport à l'entrée), `voice_step_max_db`
  (plus grand saut de niveau voix entre fenêtres de 1 s), `wet_voice_min`, `wet_high_min`.
- Basses : `delta_subbass_20_60_db`, `delta_bass_60_180_db`, `bass_guard_active_pct`.
- Balance : `balance_in_db`, `balance_out_db`, `balance_err_bias_db` (biais signé sortie − entrée),
  `balance_err_abs_db` (erreur absolue moyenne par fenêtre de 1 s), `final_balance_bias_db`,
  `corr_low_max_abs_db`, `corr_high_max_abs_db`, `final_corr_active_pct`.
- Spatial : `pan_excursion_db`, `pan_speed_db_s`, `pan_sign_changes`, `side_out_pct`, `corr_out`,
  `width_excursion_pct`, `az_abs`, `az_max`, `az_high_abs`, `az_air_abs`, `mean_gesture_s`,
  `gesture_distinct`, `trajectory_distinct`.
- Gardiens : `limiter_gr_mean_db`, `limiter_gr_max_db`, `wet_guard_min_db`, `rest_lim_mean_db`,
  `rest_lim_active_pct`, `rest_lim_gated_pct`, `prelimiter_peak_max`, `true_peak_est`, `max_peak`,
  `hard_clip`.
- V0.34 : `anticipation_mean`, `anticipation_ticks`, `lookahead_*_ticks`, `role_distinct`,
  `voice_motion_scale_min`, `bias_low_db`, `bias_high_db`, `usable_pct`.

## Limites de lecture

- Les niveaux `pan_excursion_db` et `side_out_pct` mesurent le signal, pas la perception.
- `true_peak_est` est une estimation par suréchantillonnage 4× (inter-échantillons), pas une mesure
  d'un DAC réel.
- `wav/` ne couvre que 6 matériaux (pour limiter la taille du dépôt) ; les 16 matériaux sont
  couverts par les CSV.
- Les mesures de latence/CPU/mémoire de prélecture sont JVM ; la latence audio réelle sur
  téléphone dépend du chemin AudioPlaybackCapture / AudioTrack (non mesurée ici).
