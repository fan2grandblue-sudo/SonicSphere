# Résumé automatique des mesures V0.41

Généré par `scripts/analysis_v041.py`. Mesures JVM desktop sur signaux synthétiques ; aucune écoute humaine, aucun Pixel 6a, aucun ART.

## Focus stéréo (balance_focus_v041.csv)

| style | version | err abs moy (dB) | err fenêtre moy (dB) | err fenêtre max (dB) | biais moteur moyen (dB) | side moyen (%) |
|---|---|---:|---:|---:|---:|---:|
| DIRECTOR | v040 | 8.370 | 0.187 | 4.336 | 0.096 | 30.1 |
| DIRECTOR | v041 | 8.323 | 0.127 | 1.737 | 0.046 | 28.8 |
| CINEMATIC | v040 | 8.558 | 0.297 | 8.582 | -0.047 | 32.1 |
| CINEMATIC | v041 | 8.412 | 0.162 | 2.406 | -0.108 | 29.5 |
| DREAMSCAPE | v040 | 8.601 | 0.320 | 8.339 | 0.023 | 32.4 |
| DREAMSCAPE | v041 | 8.475 | 0.209 | 2.649 | -0.039 | 30.0 |

Pire erreur de fenêtre V0.41 : fast_trajectory / DREAMSCAPE = 2.649 dB.

## Voix et basses (bass_vocal_v041.csv, moyennes 11 signaux)

| style | version | step steady dB | p05 dB | delta voix dB | delta basses dB | ducking dB | low lim actif % | low lim GR max dB | TP max |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|
| DIRECTOR | v034 | 2.127 | -0.407 | 0.706 | -0.278 | -0.417 | 0.0 | 0.00 | 1.0444 |
| DIRECTOR | v037 | 1.892 | 0.137 | 1.176 | -0.265 | -0.343 | 20.5 | -1.38 | 0.9796 |
| DIRECTOR | v038 | 1.872 | 0.075 | 1.163 | -0.273 | -0.329 | 14.9 | -1.46 | 0.9796 |
| DIRECTOR | v040 | 1.843 | 0.082 | 1.132 | -0.225 | -0.394 | 7.4 | -0.86 | 0.9796 |
| DIRECTOR | v041 | 1.977 | 0.083 | 1.487 | -0.200 | -0.434 | 7.5 | -0.87 | 0.9796 |
| CINEMATIC | v034 | 2.614 | -0.553 | 0.913 | -0.383 | -0.649 | 0.0 | 0.00 | 1.0398 |
| CINEMATIC | v037 | 2.291 | -0.011 | 1.422 | -0.283 | -0.492 | 22.4 | -1.58 | 0.9797 |
| CINEMATIC | v038 | 2.321 | -0.002 | 1.430 | -0.259 | -0.533 | 15.3 | -1.70 | 0.9797 |
| CINEMATIC | v040 | 2.363 | -0.020 | 1.394 | -0.210 | -0.594 | 7.6 | -0.86 | 0.9797 |
| CINEMATIC | v041 | 2.577 | 0.023 | 1.721 | -0.351 | -0.584 | 8.1 | -0.91 | 0.9796 |
| DREAMSCAPE | v034 | 3.166 | -0.473 | 1.099 | -0.351 | -0.601 | 0.0 | 0.00 | 1.0412 |
| DREAMSCAPE | v037 | 3.103 | 0.017 | 1.714 | -0.237 | -0.499 | 22.2 | -1.75 | 0.9797 |
| DREAMSCAPE | v038 | 3.110 | 0.077 | 1.678 | -0.246 | -0.495 | 15.6 | -1.69 | 0.9797 |
| DREAMSCAPE | v040 | 3.124 | 0.064 | 1.644 | -0.194 | -0.554 | 8.0 | -0.89 | 0.9797 |
| DREAMSCAPE | v041 | 3.403 | 0.006 | 1.977 | -0.386 | -0.504 | 8.4 | -0.95 | 0.9796 |

### Étapes voix/basses (bass_vocal_stagestaps_v041.csv, moyenne 5 signaux, CINEMATIC)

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

## Spatialisation (spatial_v041.csv, moyennes 8 items)

| style | version | pan exc dB | vitesse dB/s | side % | side exc % | width exc % | corr | az abs |
|---|---|---:|---:|---:|---:|---:|---:|---:|
| DIRECTOR | v037 | 9.14 | 76.37 | 19.91 | 32.94 | 33.56 | 0.621 | 0.221 |
| DIRECTOR | v039 | 9.43 | 76.10 | 19.91 | 33.24 | 33.97 | 0.620 | 0.206 |
| DIRECTOR | v040 | 9.36 | 76.55 | 19.79 | 33.38 | 34.00 | 0.623 | 0.205 |
| DIRECTOR | v041 | 10.58 | 73.96 | 22.84 | 37.84 | 36.97 | 0.574 | 0.205 |
| CINEMATIC | v037 | 10.58 | 70.09 | 31.61 | 47.39 | 49.15 | 0.379 | 0.416 |
| CINEMATIC | v039 | 10.61 | 68.55 | 31.30 | 46.73 | 49.92 | 0.385 | 0.378 |
| CINEMATIC | v040 | 10.55 | 69.35 | 31.02 | 46.63 | 49.73 | 0.391 | 0.377 |
| CINEMATIC | v041 | 13.12 | 74.13 | 33.10 | 52.22 | 53.50 | 0.361 | 0.377 |
| DREAMSCAPE | v037 | 9.92 | 67.26 | 33.55 | 49.68 | 52.35 | 0.336 | 0.418 |
| DREAMSCAPE | v039 | 10.12 | 65.11 | 33.61 | 49.57 | 52.47 | 0.336 | 0.371 |
| DREAMSCAPE | v040 | 10.15 | 65.10 | 33.40 | 49.40 | 52.28 | 0.341 | 0.371 |
| DREAMSCAPE | v041 | 13.08 | 76.26 | 36.94 | 53.38 | 53.55 | 0.281 | 0.371 |

## Protections A/B (ab_configs_v041.csv)

| config | variable | TP estimé | max peak | hard clip | voix delta dB | basses delta dB | voix step dB | voix p05 dB | duck dB | low lim % | low GR max dB | TP guard % | rest lim dB |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| A41_full_v041 | ref | 0.9798 | 0.9798 | 0 | 3.663 | -0.281 | 0.858 | 3.015 | -0.411 | 26.0 | -2.83 | 0.9 | 0.00 |
| A39_full_v040 | ref | 0.9752 | 0.9752 | 0 | 3.189 | -0.295 | 0.875 | 2.529 | -0.384 | 25.3 | -2.80 | 0.7 | 0.00 |
| A38_full_v038 | ref | 0.9752 | 0.9752 | 0 | 3.198 | -0.282 | 0.889 | 2.536 | -0.382 | 24.7 | -2.72 | 0.7 | 0.00 |
| B_no_low_limiter | B | 0.9777 | 0.9771 | 0 | 3.635 | -0.107 | 0.854 | 2.881 | -0.595 | 0.0 | 0.00 | 7.4 | 0.00 |
| C_no_rider_agc | C | 0.9800 | 0.9788 | 0 | 5.594 | -0.574 | 1.278 | 3.957 | -0.669 | 35.7 | -5.12 | 4.2 | 0.00 |
| D_no_spatialisation | D | 0.9588 | 0.9588 | 0 | -0.108 | -0.116 | 0.157 | -0.230 | 0.023 | 10.9 | -0.81 | 0.0 | 0.00 |
| E_no_balance | E | 0.9799 | 0.9799 | 0 | 3.676 | -0.302 | 0.890 | 3.018 | -0.392 | 27.3 | -2.70 | 0.4 | 0.00 |
| F_no_tpguard_no_safety | F | 1.0037 | 1.0037 | 1 | 3.665 | -0.275 | 0.858 | 3.015 | -0.402 | 26.0 | -2.83 | 0.0 | 0.00 |
| F_no_tpguard_safety | F | 0.9516 | 0.9500 | 0 | 3.662 | -0.305 | 0.860 | 3.006 | -0.425 | 26.0 | -2.83 | 0.0 | 0.00 |
| G_tp_guard_only | G | 0.9770 | 0.9754 | 0 | -0.010 | -0.060 | 0.167 | -0.129 | -0.005 | 0.0 | 0.00 | 2.2 | 0.00 |
| H_low_limiter_only | H | 0.9603 | 0.9603 | 0 | -0.005 | -0.122 | 0.166 | -0.129 | 0.014 | 11.8 | -0.87 | 0.0 | 0.00 |
| I_rider_only | I | 1.0135 | 1.0135 | 5 | -0.107 | -0.042 | 0.157 | -0.230 | 0.029 | 0.0 | 0.00 | 0.0 | 0.00 |
| J1_low_tp | J (combinaison) | 0.9603 | 0.9603 | 0 | -0.005 | -0.122 | 0.166 | -0.129 | 0.014 | 11.8 | -0.87 | 0.0 | 0.00 |
| J2_rider_low | J (combinaison) | 0.9590 | 0.9590 | 0 | -0.107 | -0.116 | 0.157 | -0.230 | 0.023 | 10.9 | -0.81 | 0.0 | 0.00 |
| J3_spatial_balance | J (combinaison) | 1.3116 | 1.3116 | 263 | 5.603 | 0.172 | 1.271 | 3.957 | -0.597 | 0.0 | 0.00 | 0.0 | 0.00 |
| J4_spatial_balance_tp | J (combinaison) | 0.9773 | 0.9773 | 0 | 5.546 | -0.210 | 1.401 | 3.957 | -1.049 | 0.0 | 0.00 | 10.9 | 0.00 |
| J5_rest_tp | J (combinaison) | 0.9770 | 0.9754 | 0 | -0.010 | -0.060 | 0.167 | -0.129 | -0.005 | 0.0 | 0.00 | 2.2 | 0.00 |
| J6_protections_no_spatial_balance | J (combinaison) | 0.9590 | 0.9590 | 0 | -0.107 | -0.116 | 0.157 | -0.230 | 0.023 | 10.9 | -0.81 | 0.0 | 0.00 |
| K_no_spatial_directive_v041 | K | 0.9588 | 0.9588 | 0 | -0.108 | -0.116 | 0.157 | -0.230 | 0.023 | 10.9 | -0.81 | 0.0 | 0.00 |
| L_no_reverb_v041 | L | 0.9752 | 0.9751 | 0 | 2.899 | -0.280 | 0.377 | 2.170 | -0.262 | 26.5 | -2.54 | 0.7 | 0.00 |

## Distorsion (distortion_v041.csv)

| test | condition | THD dB | IMD dB | TP estimé |
|---|---|---:|---:|---:|
| guard_thd | v040_1k_over_ceiling | -159.44 | 0.00 | 0.9578 |
| guard_thd | v038_1k_over_ceiling | -159.44 | 0.00 | 0.9578 |
| guard_thd | v037_1k_over_ceiling | -159.44 | 0.00 | 0.9578 |
| guard_imd | v040_two_tone_over_ceiling | 0.00 | -161.61 | 0.9554 |
| guard_imd | v040_two_tone_bypass | 0.00 | -166.35 | 1.0573 |
| stage_thd | v040_hot_1k | -109.76 | 0.00 | 0.9297 |
| stage_thd | v040_low_1k | -105.19 | 0.00 | 0.3508 |
| stage_imd | v040_hot_two_tone | 0.00 | -96.55 | 0.9246 |
| stage_imd | v040_low_two_tone | 0.00 | -93.58 | 0.3482 |
| chain_thd | v040_hot_1k | -83.26 | 0.00 | 1.0238 |
| chain_thd | v040_low_1k | -81.70 | 0.00 | 0.5610 |
| chain_imd | v040_hot_two_tone | 0.00 | -71.46 | 0.9387 |
| chain_imd | v040_low_two_tone | 0.00 | -83.91 | 0.6724 |
| stage_thd | v041_hot_1k | -113.81 | 0.00 | 0.9361 |
| stage_thd | v041_low_1k | -111.20 | 0.00 | 0.3642 |
| stage_imd | v041_hot_two_tone | 0.00 | -99.54 | 0.9246 |
| stage_imd | v041_low_two_tone | 0.00 | -99.13 | 0.3628 |
| chain_thd | v041_hot_1k | -81.87 | 0.00 | 1.0184 |
| chain_thd | v041_low_1k | -80.46 | 0.00 | 0.6505 |
| chain_imd | v041_hot_two_tone | 0.00 | -70.44 | 0.9725 |
| chain_imd | v041_low_two_tone | 0.00 | -81.91 | 0.7767 |

## Estimateur true-peak (true_peak_estimator_v041.csv)

| signal | sample peak | 4× 12 taps | réf. 16× sinc | erreur est/réf dB |
|---|---:|---:|---:|---:|
| 1k_phase45_0.95 | 0.9500 | 0.9500 | 0.9500 | 0.00 |
| 11.3k_0.90 | 0.9000 | 0.9000 | 0.9007 | -0.01 |
| 17k_0.80 | 0.7985 | 0.7985 | 0.8051 | -0.07 |
| two_tone_hot | 1.0567 | 1.0573 | 1.0572 | 0.00 |
| hot_signal_input | 0.8111 | 0.8149 | 0.8151 | -0.00 |
| guard_out_1k_0.96 | 0.9500 | 0.9500 | 0.9500 | 0.00 |
| stage_out_hot_1k | 0.9284 | 0.9284 | 0.9284 | 0.00 |
| chain_out_hot_1k | 0.9213 | 0.9220 | 0.9220 | -0.00 |
| chain_v041_out_hot_1k | 0.9580 | 0.9580 | 0.9582 | -0.00 |
| stage_v041_out_hot_1k | 0.9303 | 0.9303 | 0.9303 | 0.00 |

## CPU JVM (cpu_summary_v041.csv)

| style | version | médiane ms | moyenne ms | pire ms |
|---|---|---:|---:|---:|
| DIRECTOR | v037 | 172.1 | 173.5 | 185.9 |
| DIRECTOR | v038 | 331.0 | 329.1 | 341.1 |
| DIRECTOR | v039 | 172.6 | 173.7 | 193.2 |
| DIRECTOR | v040 | 171.9 | 172.7 | 183.1 |
| DIRECTOR | v041 | 179.8 | 182.2 | 217.2 |
| CINEMATIC | v037 | 177.8 | 179.3 | 201.1 |
| CINEMATIC | v038 | 340.7 | 339.7 | 352.1 |
| CINEMATIC | v039 | 184.2 | 182.5 | 194.1 |
| CINEMATIC | v040 | 182.3 | 182.6 | 202.4 |
| CINEMATIC | v041 | 200.1 | 196.8 | 220.0 |
| DREAMSCAPE | v037 | 172.5 | 174.2 | 185.3 |
| DREAMSCAPE | v038 | 332.7 | 334.0 | 350.1 |
| DREAMSCAPE | v039 | 173.2 | 174.6 | 184.2 |
| DREAMSCAPE | v040 | 174.2 | 176.5 | 189.1 |
| DREAMSCAPE | v041 | 181.4 | 182.4 | 192.7 |

## Micro-benchmarks (micro_v041.csv)

| composant | travail | médiane ms | métrique | valeur |
|---|---|---:|---|---:|
| TruePeakGuardV040 | 8s stereo | 13.126 | realtime_x | 609.50 |
| BinauralExpansionUnitV041 | 8s stereo | 5.673 | realtime_x | 1410.10 |
| StereoBalanceV041 | 200k updateFinal | 27.049 | ns_per_call | 135.20 |
| SmartEngine_control_V041 | 8s analyze+tick | 38.491 | realtime_x | 207.80 |

## Ablation CPU par étage (cpu_ablation_v041.csv, ms médianes)

| matériau | config | ms médiane | delta ms | delta % | temps réel × |
|---|---|---:|---:|---:|---:|
| hot_bass_voice | full | 125.80 | +0.00 | +0.0 | 63.6 |
| hot_bass_voice | no_low_limiter | 120.79 | -5.01 | -4.0 | 66.2 |
| hot_bass_voice | no_rest_limiter | 121.86 | -3.93 | -3.1 | 65.7 |
| hot_bass_voice | no_rider_agc | 127.77 | +1.97 | +1.6 | 62.6 |
| hot_bass_voice | no_balance | 126.20 | +0.40 | +0.3 | 63.4 |
| hot_bass_voice | no_tp_guard | 126.67 | +0.87 | +0.7 | 63.2 |
| hot_bass_voice | no_spatial | 102.68 | -23.12 | -18.4 | 77.9 |
| hot_bass_voice | no_bass_tamer | 126.07 | +0.27 | +0.2 | 63.5 |
| hot_bass_voice | dry_all_off | 91.18 | -34.62 | -27.5 | 87.7 |
| structured_track | full | 122.83 | +0.00 | +0.0 | 65.1 |
| structured_track | no_low_limiter | 117.64 | -5.19 | -4.2 | 68.0 |
| structured_track | no_rest_limiter | 118.49 | -4.34 | -3.5 | 67.5 |
| structured_track | no_rider_agc | 124.18 | +1.35 | +1.1 | 64.4 |
| structured_track | no_balance | 122.67 | -0.16 | -0.1 | 65.2 |
| structured_track | no_tp_guard | 123.31 | +0.48 | +0.4 | 64.9 |
| structured_track | no_spatial | 102.62 | -20.21 | -16.5 | 78.0 |
| structured_track | no_bass_tamer | 123.59 | +0.76 | +0.6 | 64.7 |
| structured_track | dry_all_off | 92.52 | -30.31 | -24.7 | 86.5 |
| brickwall_pop | full | 130.89 | +0.00 | +0.0 | 61.1 |
| brickwall_pop | no_low_limiter | 125.78 | -5.11 | -3.9 | 63.6 |
| brickwall_pop | no_rest_limiter | 127.10 | -3.80 | -2.9 | 62.9 |
| brickwall_pop | no_rider_agc | 132.91 | +2.01 | +1.5 | 60.2 |
| brickwall_pop | no_balance | 132.29 | +1.39 | +1.1 | 60.5 |
| brickwall_pop | no_tp_guard | 133.86 | +2.96 | +2.3 | 59.8 |
| brickwall_pop | no_spatial | 106.65 | -24.24 | -18.5 | 75.0 |
| brickwall_pop | no_bass_tamer | 131.35 | +0.45 | +0.3 | 60.9 |
| brickwall_pop | dry_all_off | 95.92 | -34.97 | -26.7 | 83.4 |

## Mémoire (memory_v041.csv)

| mesure | valeur | unité | note |
|---|---:|---|---|
| jvm_heap_used_start | 18.2 | MB | JVM desktop heap (not Pixel 6a RSS) |
| jvm_heap_used_end | 134.7 | MB | after CPU + ablation + micro benches |
| jvm_heap_delta | 116.5 | MB | includes test data; no leak inference |
| stage_audio_alloc_8s | 48 | bytes | V041 stage direct 8s render; HotSpot getThreadAllocatedBytes |
| stage_audio_alloc_per_s | 6.000 | bytes/s | audio path allocation (0 expected) |
| chain_v040_alloc_8s | 37209008 | bytes | V036Chain V041 8s render including control thread |
| chain_v040_alloc_per_s | 4651126.0 | bytes/s | full chain incl. director/analyzer allocations |

## Mémoire banc A/B (memory_ab_v041.csv)

| runs | heap début MB | heap fin MB | delta MB | note |
|---:|---:|---:|---:|---|
| 384 | 54.0 | 47.5 | -6.4 | JVM desktop heap delta (not Pixel 6a RSS) |

## Préanalyse (preanalysis_v041.csv)

| fichier | format | codec | SR | canaux | PCM s | événements | score | analyse ms | cache |
|---|---|---|---:|---:|---:|---:|---:|---:|---|
| mix_stereo_44100_16.wav | WAV | PCM 16-bit | 44100 | 2 | 8.000 | 39 | 39 | 89 | 1 |
| mix_mono_48000_24.wav | WAV | PCM 24-bit | 48000 | 1 | 3.675 | 19 | 19 | 35 | 1 |
| short_stereo_48000_cbr96.mp3 | MP3 | MPEG Layer III (JLayer JVM) | 48000 | 2 | 6.048 | 31 | 31 | 104 | 1 |
| mix_stereo_48000_aaclc.m4a | M4A | AAC-LC (JAAD JVM) | 48000 | 2 | 30.037 | 116 | 116 | 306 | 1 |

## Démarrage (startup_v041.csv)

| style | 1er bloc actif | blocs neutres | ms neutres | delta 1er bloc dB | fade ms | wet ms | latence samples | latence ms | gap ms |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|
| DIRECTOR | true | 0 | 0 | 0.000 | 10.0 | 30.0 | 263 | 5.479 | 0.000 |
| CINEMATIC | true | 0 | 0 | 0.000 | 10.0 | 30.0 | 263 | 5.479 | 0.000 |
| DREAMSCAPE | true | 0 | 0 | 0.000 | 10.0 | 30.0 | 263 | 5.479 | 0.000 |

## Activation en cours de lecture (startup_midstream_v041.csv)

| bloc activation | step avant dB | autour dB | après dB | volume delta dB | gap ms | latence ms |
|---|---:|---:|---:|---:|---:|---:|
| 281 | 0.0199 | 0.0203 | 0.0314 | 1.406 | 0.021 | 5.479 |

