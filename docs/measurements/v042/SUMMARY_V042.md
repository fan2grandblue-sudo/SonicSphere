# Résumé automatique des mesures V0.42

Généré par `scripts/analysis_v042.py`. Mesures JVM desktop sur signaux synthétiques ; aucune écoute humaine, aucun Pixel 6a, aucun ART.

## Focus stéréo (balance_focus_v042.csv)

| style | version | err abs moy (dB) | err fenêtre moy (dB) | err fenêtre max (dB) | biais moteur moyen (dB) | side moyen (%) |
|---|---|---:|---:|---:|---:|---:|
| DIRECTOR | v040 | 8.012 | 0.193 | 5.890 | 0.094 | 28.9 |
| DIRECTOR | v041 | 7.965 | 0.126 | 1.737 | 0.041 | 27.7 |
| DIRECTOR | v042 | 8.006 | 0.143 | 3.314 | 0.052 | 27.9 |
| CINEMATIC | v040 | 8.188 | 0.300 | 8.593 | -0.040 | 30.9 |
| CINEMATIC | v041 | 8.048 | 0.159 | 2.406 | -0.104 | 28.4 |
| CINEMATIC | v042 | 8.123 | 0.199 | 5.454 | -0.090 | 29.0 |
| DREAMSCAPE | v040 | 8.233 | 0.338 | 8.339 | 0.026 | 31.1 |
| DREAMSCAPE | v041 | 8.109 | 0.207 | 1.992 | -0.040 | 28.8 |
| DREAMSCAPE | v042 | 8.189 | 0.247 | 6.959 | -0.011 | 29.3 |

Pire erreur de fenêtre V0.42 : circular_trajectory / DREAMSCAPE = 6.959 dB.

## Voix et basses (bass_vocal_v042.csv, moyennes 11 signaux)

| style | version | step steady dB | p05 dB | delta voix dB | delta basses dB | ducking dB | low lim actif % | low lim GR max dB | TP max |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|
| DIRECTOR | v034 | 2.127 | -0.407 | 0.706 | -0.278 | -0.417 | 0.0 | 0.00 | 1.0444 |
| DIRECTOR | v037 | 1.892 | 0.137 | 1.176 | -0.265 | -0.343 | 20.5 | -1.38 | 0.9796 |
| DIRECTOR | v038 | 1.872 | 0.075 | 1.163 | -0.273 | -0.329 | 14.9 | -1.46 | 0.9796 |
| DIRECTOR | v040 | 1.843 | 0.082 | 1.132 | -0.225 | -0.394 | 7.4 | -0.86 | 0.9796 |
| DIRECTOR | v041 | 1.977 | 0.083 | 1.487 | -0.200 | -0.434 | 7.5 | -0.87 | 0.9796 |
| DIRECTOR | v042 | 1.766 | 0.120 | 1.450 | -0.178 | -0.455 | 7.4 | -0.86 | 0.9796 |
| CINEMATIC | v034 | 2.614 | -0.553 | 0.913 | -0.383 | -0.649 | 0.0 | 0.00 | 1.0398 |
| CINEMATIC | v037 | 2.291 | -0.011 | 1.422 | -0.283 | -0.492 | 22.4 | -1.58 | 0.9797 |
| CINEMATIC | v038 | 2.321 | -0.002 | 1.430 | -0.259 | -0.533 | 15.3 | -1.70 | 0.9797 |
| CINEMATIC | v040 | 2.363 | -0.020 | 1.394 | -0.210 | -0.594 | 7.6 | -0.86 | 0.9797 |
| CINEMATIC | v041 | 2.577 | 0.023 | 1.721 | -0.351 | -0.584 | 8.1 | -0.91 | 0.9796 |
| CINEMATIC | v042 | 2.249 | -0.101 | 1.591 | -0.206 | -0.657 | 7.9 | -0.90 | 0.9796 |
| DREAMSCAPE | v034 | 3.166 | -0.473 | 1.099 | -0.351 | -0.601 | 0.0 | 0.00 | 1.0412 |
| DREAMSCAPE | v037 | 3.103 | 0.017 | 1.714 | -0.237 | -0.499 | 22.2 | -1.75 | 0.9797 |
| DREAMSCAPE | v038 | 3.110 | 0.077 | 1.678 | -0.246 | -0.495 | 15.6 | -1.69 | 0.9797 |
| DREAMSCAPE | v040 | 3.124 | 0.064 | 1.644 | -0.194 | -0.554 | 8.0 | -0.89 | 0.9797 |
| DREAMSCAPE | v041 | 3.403 | 0.006 | 1.977 | -0.386 | -0.504 | 8.4 | -0.95 | 0.9796 |
| DREAMSCAPE | v042 | 2.765 | 0.016 | 1.796 | -0.179 | -0.545 | 8.3 | -0.86 | 0.9796 |

### Étapes voix/basses (bass_vocal_stagestaps_v042.csv, moyenne 5 signaux, CINEMATIC)

| étape | delta voix dB | p05 voix dB | delta basses dB | TP |
|---|---:|---:|---:|---:|
| 01_input | 0.000 | 0.000 | 0.000 | 0.9703 |
| 03_low_bus_after_split | -21.050 | -35.172 | -0.864 | 1.0235 |
| 04_dry_core | -1.884 | -11.938 | -14.037 | 1.2716 |
| 05_wet_sources | -1.744 | -8.065 | -17.183 | 0.9252 |
| 06_spatial_pre_balance | 5.397 | 2.170 | -9.181 | 2.7268 |
| 07_rest_pre_limiter | 2.714 | 0.394 | -11.661 | 1.3011 |
| 08_low_post_limiter | -21.155 | -35.486 | -0.977 | 0.9906 |
| 09_rest_post_limiter | 2.482 | -1.802 | -11.912 | 1.0118 |
| 10_pre_guard | 2.818 | -1.399 | 0.035 | 1.8267 |
| 11_final_guard | 2.261 | -4.406 | -0.565 | 0.9815 |

## Spatialisation (spatial_v042.csv, moyennes 8 items)

| style | version | pan exc dB | vitesse dB/s | side % | side exc % | width exc % | corr | az abs |
|---|---|---:|---:|---:|---:|---:|---:|---:|
| DIRECTOR | v037 | 9.14 | 76.37 | 19.91 | 32.94 | 33.56 | 0.621 | 0.221 |
| DIRECTOR | v039 | 9.43 | 76.10 | 19.91 | 33.24 | 33.97 | 0.620 | 0.206 |
| DIRECTOR | v040 | 9.36 | 76.55 | 19.79 | 33.38 | 34.00 | 0.623 | 0.205 |
| DIRECTOR | v041 | 10.58 | 73.96 | 22.84 | 37.84 | 36.97 | 0.574 | 0.205 |
| DIRECTOR | v042 | 8.82 | 59.38 | 16.59 | 26.90 | 27.23 | 0.707 | 0.217 |
| CINEMATIC | v037 | 10.58 | 70.09 | 31.61 | 47.39 | 49.15 | 0.379 | 0.416 |
| CINEMATIC | v039 | 10.61 | 68.55 | 31.30 | 46.73 | 49.92 | 0.385 | 0.378 |
| CINEMATIC | v040 | 10.55 | 69.35 | 31.02 | 46.63 | 49.73 | 0.391 | 0.377 |
| CINEMATIC | v041 | 13.12 | 74.13 | 33.10 | 52.22 | 53.50 | 0.361 | 0.377 |
| CINEMATIC | v042 | 12.23 | 68.79 | 26.19 | 44.17 | 45.07 | 0.516 | 0.387 |
| DREAMSCAPE | v037 | 9.92 | 67.26 | 33.55 | 49.68 | 52.35 | 0.336 | 0.418 |
| DREAMSCAPE | v039 | 10.12 | 65.11 | 33.61 | 49.57 | 52.47 | 0.336 | 0.371 |
| DREAMSCAPE | v040 | 10.15 | 65.10 | 33.40 | 49.40 | 52.28 | 0.341 | 0.371 |
| DREAMSCAPE | v041 | 13.08 | 76.26 | 36.94 | 53.38 | 53.55 | 0.281 | 0.371 |
| DREAMSCAPE | v042 | 12.32 | 70.93 | 28.18 | 45.81 | 46.95 | 0.473 | 0.386 |

## Protections A/B (ab_configs_v042.csv)

| config | variable | TP estimé | max peak | hard clip | voix delta dB | basses delta dB | voix step dB | voix p05 dB | duck dB | low lim % | low GR max dB | TP guard % | rest lim dB |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| A41_full_v042 | ref | 0.9753 | 0.9753 | 0 | 3.532 | -0.224 | 0.918 | 2.748 | -0.430 | 25.4 | -2.64 | 1.9 | 0.00 |
| A39_full_v040 | ref | 0.9752 | 0.9752 | 0 | 3.189 | -0.295 | 0.875 | 2.529 | -0.384 | 25.3 | -2.80 | 0.7 | 0.00 |
| A38_full_v038 | ref | 0.9752 | 0.9752 | 0 | 3.198 | -0.282 | 0.889 | 2.536 | -0.382 | 24.7 | -2.72 | 0.7 | 0.00 |
| B_no_low_limiter | B | 0.9762 | 0.9762 | 0 | 3.514 | -0.056 | 0.940 | 2.748 | -0.571 | 0.0 | 0.00 | 6.9 | 0.00 |
| C_no_rider_agc | C | 0.9766 | 0.9766 | 0 | 5.431 | -0.491 | 1.371 | 3.981 | -0.700 | 35.0 | -4.73 | 5.1 | 0.00 |
| D_no_spatialisation | D | 0.9588 | 0.9588 | 0 | -0.108 | -0.116 | 0.157 | -0.230 | 0.023 | 10.9 | -0.81 | 0.0 | 0.00 |
| E_no_balance | E | 0.9787 | 0.9787 | 0 | 3.782 | -0.320 | 0.941 | 3.190 | -0.392 | 28.0 | -2.97 | 0.4 | 0.00 |
| F_no_tpguard_no_safety | F | 1.0096 | 1.0096 | 6 | 3.535 | -0.203 | 0.918 | 2.771 | -0.406 | 25.4 | -2.64 | 0.0 | 0.00 |
| F_no_tpguard_safety | F | 0.9513 | 0.9500 | 0 | 3.532 | -0.243 | 0.920 | 2.748 | -0.432 | 25.4 | -2.64 | 0.0 | 0.00 |
| G_tp_guard_only | G | 0.9770 | 0.9754 | 0 | -0.010 | -0.060 | 0.167 | -0.129 | -0.005 | 0.0 | 0.00 | 2.2 | 0.00 |
| H_low_limiter_only | H | 0.9603 | 0.9603 | 0 | -0.005 | -0.122 | 0.166 | -0.129 | 0.014 | 11.8 | -0.87 | 0.0 | 0.00 |
| I_rider_only | I | 1.0135 | 1.0135 | 5 | -0.107 | -0.042 | 0.157 | -0.230 | 0.029 | 0.0 | 0.00 | 0.0 | 0.00 |
| J1_low_tp | J (combinaison) | 0.9603 | 0.9603 | 0 | -0.005 | -0.122 | 0.166 | -0.129 | 0.014 | 11.8 | -0.87 | 0.0 | 0.00 |
| J2_rider_low | J (combinaison) | 0.9590 | 0.9590 | 0 | -0.107 | -0.116 | 0.157 | -0.230 | 0.023 | 10.9 | -0.81 | 0.0 | 0.00 |
| J3_spatial_balance | J (combinaison) | 1.2628 | 1.2628 | 256 | 5.454 | 0.220 | 1.321 | 3.981 | -0.598 | 0.0 | 0.00 | 0.0 | 0.00 |
| J4_spatial_balance_tp | J (combinaison) | 0.9770 | 0.9770 | 0 | 5.399 | -0.158 | 1.457 | 3.981 | -1.039 | 0.0 | 0.00 | 10.7 | 0.00 |
| J5_rest_tp | J (combinaison) | 0.9770 | 0.9754 | 0 | -0.010 | -0.060 | 0.167 | -0.129 | -0.005 | 0.0 | 0.00 | 2.2 | 0.00 |
| J6_protections_no_spatial_balance | J (combinaison) | 0.9590 | 0.9590 | 0 | -0.107 | -0.116 | 0.157 | -0.230 | 0.023 | 10.9 | -0.81 | 0.0 | 0.00 |
| K_no_spatial_directive_v042 | K | 0.9588 | 0.9588 | 0 | -0.108 | -0.116 | 0.157 | -0.230 | 0.023 | 10.9 | -0.81 | 0.0 | 0.00 |
| L_no_reverb_v042 | L | 0.9814 | 0.9814 | 0 | 2.800 | -0.219 | 0.373 | 2.194 | -0.260 | 23.3 | -2.50 | 1.5 | 0.00 |

## Distorsion (distortion_v042.csv)

| test | condition | THD dB | IMD dB | TP estimé |
|---|---|---:|---:|---:|
| guard_thd | v040_1k_over_ceiling | -159.44 | 0.00 | 0.9578 |
| guard_thd | v038_1k_over_ceiling | -159.44 | 0.00 | 0.9578 |
| guard_thd | v037_1k_over_ceiling | -159.44 | 0.00 | 0.9578 |
| guard_imd | v040_two_tone_over_ceiling | 0.00 | -161.61 | 0.9554 |
| guard_imd | v040_two_tone_bypass | 0.00 | -166.35 | 1.0573 |
| stage_thd | v042_hot_1k | -113.81 | 0.00 | 0.9361 |
| stage_thd | v042_low_1k | -111.20 | 0.00 | 0.3642 |
| stage_imd | v042_hot_two_tone | 0.00 | -99.54 | 0.9246 |
| stage_imd | v042_low_two_tone | 0.00 | -99.13 | 0.3628 |
| chain_thd | v040_hot_1k | -83.26 | 0.00 | 1.0238 |
| chain_thd | v040_low_1k | -81.70 | 0.00 | 0.5610 |
| chain_imd | v040_hot_two_tone | 0.00 | -71.46 | 0.9387 |
| chain_imd | v040_low_two_tone | 0.00 | -83.91 | 0.6724 |
| chain_thd | v041_hot_1k | -84.38 | 0.00 | 0.9742 |
| chain_thd | v041_low_1k | -82.32 | 0.00 | 0.6505 |
| chain_imd | v041_hot_two_tone | 0.00 | -74.56 | 0.9725 |
| chain_imd | v041_low_two_tone | 0.00 | -78.86 | 0.7767 |
| chain_thd | v042_hot_1k | -87.73 | 0.00 | 0.9714 |
| chain_thd | v042_low_1k | -85.63 | 0.00 | 0.6184 |
| chain_imd | v042_hot_two_tone | 0.00 | -68.57 | 0.9377 |
| chain_imd | v042_low_two_tone | 0.00 | -71.05 | 0.7210 |

## Estimateur true-peak (true_peak_estimator_v042.csv)

| signal | sample peak | 4× 12 taps | réf. 16× sinc | erreur est/réf dB |
|---|---:|---:|---:|---:|
| 1k_phase45_0.95 | 0.9500 | 0.9500 | 0.9500 | 0.00 |
| 11.3k_0.90 | 0.9000 | 0.9000 | 0.9007 | -0.01 |
| 17k_0.80 | 0.7985 | 0.7985 | 0.8051 | -0.07 |
| two_tone_hot | 1.0567 | 1.0573 | 1.0572 | 0.00 |
| hot_signal_input | 0.8111 | 0.8149 | 0.8151 | -0.00 |
| guard_out_1k_0.96 | 0.9500 | 0.9500 | 0.9500 | 0.00 |
| stage_out_hot_1k | 0.9303 | 0.9303 | 0.9303 | 0.00 |
| chain_out_hot_1k | 0.9213 | 0.9220 | 0.9220 | -0.00 |
| chain_v041_out_hot_1k | 0.9580 | 0.9580 | 0.9582 | -0.00 |
| stage_v042_out_hot_1k | 0.9303 | 0.9303 | 0.9303 | 0.00 |
| chain_v042_full_array | 0.9698 | 1.0141 | 1.0314 | -0.15 |
| chain_v042_interior | 0.9698 | 0.9714 | 0.9713 | 0.00 |

## CPU JVM (cpu_summary_v042.csv)

| style | version | médiane ms | moyenne ms | pire ms |
|---|---|---:|---:|---:|
| DIRECTOR | v037 | 167.1 | 169.5 | 206.8 |
| DIRECTOR | v038 | 319.8 | 319.0 | 332.3 |
| DIRECTOR | v039 | 161.7 | 163.7 | 179.7 |
| DIRECTOR | v040 | 163.2 | 166.4 | 186.9 |
| DIRECTOR | v041 | 175.9 | 179.6 | 227.8 |
| DIRECTOR | v042 | 174.6 | 177.8 | 229.4 |
| CINEMATIC | v037 | 172.9 | 174.8 | 194.3 |
| CINEMATIC | v038 | 329.0 | 333.1 | 367.3 |
| CINEMATIC | v039 | 177.6 | 176.4 | 241.3 |
| CINEMATIC | v040 | 178.1 | 180.0 | 230.3 |
| CINEMATIC | v041 | 193.2 | 192.5 | 248.7 |
| CINEMATIC | v042 | 189.1 | 187.3 | 218.4 |
| DREAMSCAPE | v037 | 167.4 | 172.6 | 205.4 |
| DREAMSCAPE | v038 | 322.0 | 331.1 | 389.9 |
| DREAMSCAPE | v039 | 168.8 | 169.9 | 183.4 |
| DREAMSCAPE | v040 | 167.9 | 182.4 | 345.7 |
| DREAMSCAPE | v041 | 178.8 | 178.1 | 197.9 |
| DREAMSCAPE | v042 | 172.0 | 175.3 | 205.2 |

## Micro-benchmarks (micro_v042.csv)

| composant | travail | médiane ms | métrique | valeur |
|---|---|---:|---|---:|
| TruePeakGuardV040 | 8s stereo | 12.223 | realtime_x | 654.50 |
| BinauralExpansionUnitV042 | 8s stereo | 5.378 | realtime_x | 1487.40 |
| StereoBalanceV042 | 200k updateFinal | 26.164 | ns_per_call | 130.80 |
| SmartEngine_control_V042 | 8s analyze+tick | 46.169 | realtime_x | 173.30 |

## Ablation CPU par étage (cpu_ablation_v042.csv, ms médianes)

| matériau | config | ms médiane | delta ms | delta % | temps réel × |
|---|---|---:|---:|---:|---:|
| hot_bass_voice | full | 120.31 | +0.00 | +0.0 | 66.5 |
| hot_bass_voice | no_low_limiter | 114.03 | -6.28 | -5.2 | 70.2 |
| hot_bass_voice | no_rest_limiter | 114.62 | -5.69 | -4.7 | 69.8 |
| hot_bass_voice | no_rider_agc | 121.02 | +0.71 | +0.6 | 66.1 |
| hot_bass_voice | no_balance | 117.39 | -2.92 | -2.4 | 68.2 |
| hot_bass_voice | no_tp_guard | 121.20 | +0.89 | +0.7 | 66.0 |
| hot_bass_voice | no_spatial | 97.49 | -22.82 | -19.0 | 82.1 |
| hot_bass_voice | no_bass_tamer | 124.26 | +3.95 | +3.3 | 64.4 |
| hot_bass_voice | dry_all_off | 87.73 | -32.58 | -27.1 | 91.2 |
| structured_track | full | 120.50 | +0.00 | +0.0 | 66.4 |
| structured_track | no_low_limiter | 109.74 | -10.76 | -8.9 | 72.9 |
| structured_track | no_rest_limiter | 110.10 | -10.41 | -8.6 | 72.7 |
| structured_track | no_rider_agc | 115.22 | -5.28 | -4.4 | 69.4 |
| structured_track | no_balance | 114.57 | -5.93 | -4.9 | 69.8 |
| structured_track | no_tp_guard | 117.02 | -3.49 | -2.9 | 68.4 |
| structured_track | no_spatial | 96.92 | -23.58 | -19.6 | 82.5 |
| structured_track | no_bass_tamer | 115.78 | -4.72 | -3.9 | 69.1 |
| structured_track | dry_all_off | 86.83 | -33.68 | -27.9 | 92.1 |
| brickwall_pop | full | 129.01 | +0.00 | +0.0 | 62.0 |
| brickwall_pop | no_low_limiter | 125.92 | -3.09 | -2.4 | 63.5 |
| brickwall_pop | no_rest_limiter | 125.45 | -3.56 | -2.8 | 63.8 |
| brickwall_pop | no_rider_agc | 129.04 | +0.03 | +0.0 | 62.0 |
| brickwall_pop | no_balance | 130.31 | +1.30 | +1.0 | 61.4 |
| brickwall_pop | no_tp_guard | 128.27 | -0.74 | -0.6 | 62.4 |
| brickwall_pop | no_spatial | 103.04 | -25.97 | -20.1 | 77.6 |
| brickwall_pop | no_bass_tamer | 130.96 | +1.95 | +1.5 | 61.1 |
| brickwall_pop | dry_all_off | 95.74 | -33.27 | -25.8 | 83.6 |

## Mémoire (memory_v042.csv)

| mesure | valeur | unité | note |
|---|---:|---|---|
| jvm_heap_used_start | 18.2 | MB | JVM desktop heap (not Pixel 6a RSS) |
| jvm_heap_used_end | 139.2 | MB | after CPU + ablation + micro benches |
| jvm_heap_delta | 121.0 | MB | includes test data; no leak inference |
| stage_audio_alloc_8s | 48 | bytes | V042 stage direct 8s render; HotSpot getThreadAllocatedBytes |
| stage_audio_alloc_per_s | 6.000 | bytes/s | audio path allocation (0 expected) |
| chain_v042_alloc_8s | 37806400 | bytes | V036Chain V042 8s render including control thread |
| chain_v042_alloc_per_s | 4725800.0 | bytes/s | full chain incl. director/analyzer allocations |

## Mémoire banc A/B (memory_ab_v042.csv)

| runs | heap début MB | heap fin MB | delta MB | note |
|---:|---:|---:|---:|---|
| 432 | 55.5 | 53.5 | -1.9 | JVM desktop heap delta (not Pixel 6a RSS) |

## Préanalyse (preanalysis_v042.csv)

| fichier | format | codec | SR | canaux | PCM s | événements | score | analyse ms | cache |
|---|---|---|---:|---:|---:|---:|---:|---:|---|
| mix_stereo_44100_16.wav | WAV | PCM 16-bit | 44100 | 2 | 8.000 | 39 | 39 | 271 | 1 |
| mix_mono_48000_24.wav | WAV | PCM 24-bit | 48000 | 1 | 3.675 | 19 | 19 | 44 | 1 |
| short_stereo_48000_cbr96.mp3 | MP3 | MPEG Layer III (JLayer JVM) | 48000 | 2 | 6.048 | 31 | 31 | 137 | 1 |
| mix_stereo_48000_aaclc.m4a | M4A | AAC-LC (JAAD JVM) | 48000 | 2 | 30.037 | 116 | 116 | 620 | 1 |

## Démarrage (startup_v042.csv)

| style | 1er bloc actif | blocs neutres | ms neutres | delta 1er bloc dB | fade ms | wet ms | latence samples | latence ms | gap ms |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|
| DIRECTOR | true | 0 | 0 | 0.000 | 10.0 | 30.0 | 263 | 5.479 | 0.000 |
| CINEMATIC | true | 0 | 0 | 0.000 | 10.0 | 30.0 | 263 | 5.479 | 0.000 |
| DREAMSCAPE | true | 0 | 0 | 0.000 | 10.0 | 30.0 | 263 | 5.479 | 0.000 |

## Activation en cours de lecture (startup_midstream_v042.csv)

| bloc activation | step avant dB | autour dB | après dB | volume delta dB | gap ms | latence ms |
|---|---:|---:|---:|---:|---:|---:|
| 281 | 0.0199 | 0.0203 | 0.0314 | 1.406 | 0.021 | 5.479 |

## Focus A/B/C, mêmes trajectoires (focus_abc_summary_v042.csv)

| style | version | B moyen signé |B| (dB) | B fenêtre moy (dB) | B pire fenêtre moy (dB) | C moyen (dB) | repos fenêtre moy (dB) | quiet legacy (dB) | pan C (dB) | side C (%) | side gelé (%) | TP max |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| DIRECTOR | v037 | -0.014 | -0.014 | 0.226 | 1.072 | 0.607 | 0.340 | +0.061 | 6.91 | 19.8 | 19.2 | 0.9803 |
| DIRECTOR | v038 | -0.007 | -0.007 | 0.216 | 1.070 | 0.677 | 0.404 | +0.033 | 7.00 | 19.8 | 19.2 | 0.9796 |
| DIRECTOR | v039 | -0.007 | -0.007 | 0.213 | 1.066 | 0.650 | 0.380 | +0.039 | 6.96 | 19.8 | 19.2 | 0.9796 |
| DIRECTOR | v040 | +0.000 | 0.000 | 0.209 | 1.030 | 0.649 | 0.367 | +0.052 | 6.94 | 19.6 | 19.0 | 0.9796 |
| DIRECTOR | v041 | -0.003 | -0.003 | 0.165 | 0.825 | 0.989 | 0.302 | +0.132 | 8.10 | 23.2 | 16.9 | 0.9796 |
| DIRECTOR | v042 | -0.001 | -0.001 | 0.171 | 0.852 | 0.916 | 0.209 | +0.086 | 7.01 | 17.6 | 17.1 | 0.9796 |
| CINEMATIC | v037 | -0.008 | -0.008 | 0.329 | 1.225 | 1.038 | 0.771 | +0.450 | 8.10 | 27.1 | 25.1 | 0.9803 |
| CINEMATIC | v038 | -0.004 | -0.004 | 0.317 | 1.233 | 1.095 | 0.678 | +0.412 | 8.22 | 27.1 | 25.1 | 0.9797 |
| CINEMATIC | v039 | -0.004 | -0.004 | 0.317 | 1.231 | 1.078 | 0.661 | +0.375 | 8.19 | 27.1 | 25.1 | 0.9797 |
| CINEMATIC | v040 | +0.005 | 0.005 | 0.319 | 1.199 | 1.069 | 0.685 | +0.414 | 8.17 | 26.9 | 24.8 | 0.9797 |
| CINEMATIC | v041 | -0.009 | -0.009 | 0.246 | 1.061 | 1.711 | 0.732 | +0.647 | 10.73 | 30.3 | 19.9 | 0.9796 |
| CINEMATIC | v042 | -0.005 | -0.005 | 0.257 | 1.118 | 1.631 | 0.442 | +0.313 | 9.94 | 22.6 | 20.3 | 0.9796 |
| DREAMSCAPE | v037 | +0.000 | 0.000 | 0.397 | 1.581 | 1.037 | 0.000 | +0.268 | 7.84 | 28.3 | 26.4 | 0.9797 |
| DREAMSCAPE | v038 | +0.003 | 0.003 | 0.387 | 1.553 | 1.097 | 0.000 | +0.254 | 7.99 | 28.3 | 26.4 | 0.9801 |
| DREAMSCAPE | v039 | +0.003 | 0.003 | 0.387 | 1.550 | 1.070 | 0.000 | +0.248 | 7.92 | 28.3 | 26.4 | 0.9804 |
| DREAMSCAPE | v040 | +0.014 | 0.014 | 0.390 | 1.533 | 1.062 | 0.000 | +0.257 | 7.92 | 28.1 | 26.1 | 0.9803 |
| DREAMSCAPE | v041 | -0.002 | -0.002 | 0.337 | 1.349 | 1.717 | 0.000 | +0.292 | 10.61 | 32.6 | 21.3 | 0.9799 |
| DREAMSCAPE | v042 | +0.002 | 0.002 | 0.348 | 1.382 | 1.640 | 0.000 | +0.042 | 9.98 | 23.6 | 21.7 | 0.9804 |

## True peak chaîne V036Chain V0.42 — preuve de l'artefact de frontière (chain_tp_v042.csv)

| sortie | 4× tableau complet | 4× intérieur | crête échantillonnée | pré-limiteur max | GR limiteur max dB | GR garde TP max dB | zéros d'alignement |
|---|---:|---:|---:|---:|---:|---:|---:|
| V42_CINEMATIC_hot_1k | 1.01414 | 0.97139 | 0.96981 | 0.97890 | 0.081 | 0.000 | 263 |

