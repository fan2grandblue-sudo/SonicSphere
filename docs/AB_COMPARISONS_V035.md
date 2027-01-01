# Comparaisons A/B V0.30 / V0.33 / V0.34 / V0.35

Banc JVM 48 kHz : **16 matériaux × 4 versions × 3 modes SMART = 192 rendus** de 8 s, plus
10 signaux de balance × 3 versions × 3 modes (90 rendus) et la campagne de préanalyse
multi-format. Aucune écoute humaine, aucun Pixel 6a. Les sorties V0.35 sont alignées de leur
latence de garde true-peak (135 échantillons) pour les métriques de contenu.

Sources : `docs/measurements/v035/ab_v035.csv`, `ab_summary_v035.csv`, `tables_v035.md`,
`balance_v035.csv`, `preanalysis_v035.csv`, `performance_v035.csv`, `memory_v035.csv`,
WAV comparatifs dans `docs/measurements/v035/wav/`. Script : `scripts/analysis_v035.py`.

## 1. Synthèse A/B (moyennes 16 items)

## A/B V0.30 → V0.35 (moyennes 16 items × 3 modes)

| Métrique | DIR V30 | CIN V30 | DRE V30 | DIR V33 | CIN V33 | DRE V33 | DIR V34 | CIN V34 | DRE V34 | DIR V35 | CIN V35 | DRE V35 |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| True peak estimé (max) | 1.0395 | 1.0369 | 1.0718 | 1.0453 | 1.0415 | 1.0434 | 1.0532 | 1.0398 | 1.0412 | 0.9850 | 0.9850 | 0.9850 |
| Garde true peak actif % | 0.000 | 0.000 | 0.000 | 0.000 | 0.000 | 0.000 | 0.000 | 0.000 | 0.000 | 37.337 | 39.306 | 40.544 |
| Voix p05 (dB) | -0.830 | -1.012 | -1.114 | -0.639 | -0.838 | -0.781 | -0.566 | -0.566 | -0.571 | -0.591 | -0.474 | -0.447 |
| Variation vocale max (dB) | 1.821 | 2.424 | 2.774 | 2.199 | 2.769 | 3.274 | 2.343 | 3.123 | 3.502 | 2.786 | 3.552 | 3.758 |
| Oscillations voix / min | 99.938 | 136.188 | 153.125 | 126.812 | 161.938 | 179.438 | 130.125 | 169.125 | 180.562 | 126.375 | 170.812 | 171.938 |
| Biais balance 1 s (dB) | -0.024 | -0.189 | -0.189 | -0.026 | -0.039 | -0.030 | -0.017 | -0.066 | -0.033 | -0.024 | -0.238 | -0.022 |
| Erreur balance abs 1 s (dB) | 0.155 | 0.427 | 0.471 | 0.444 | 0.661 | 0.669 | 0.443 | 0.544 | 0.672 | 0.496 | 0.551 | 0.538 |
| |Biais lent final| (dB) | 0.000 | 0.000 | 0.000 | 0.000 | 0.000 | 0.000 | 1.603 | 2.102 | 2.030 | 0.428 | 0.582 | 0.610 |
| Pan excursion (dB) | 4.635 | 5.908 | 6.171 | 6.694 | 8.366 | 7.956 | 6.680 | 8.014 | 7.772 | 6.876 | 7.959 | 7.635 |
| Pan vitesse (dB/s) | 41.113 | 42.401 | 43.567 | 49.926 | 50.959 | 48.406 | 50.415 | 50.492 | 48.160 | 50.068 | 48.828 | 47.998 |
| Side out (%) | 16.294 | 19.244 | 20.406 | 18.656 | 23.419 | 25.244 | 19.219 | 25.575 | 26.500 | 19.350 | 26.231 | 26.756 |
| Corrélation sortie | 0.676 | 0.616 | 0.594 | 0.628 | 0.532 | 0.495 | 0.616 | 0.489 | 0.469 | 0.615 | 0.475 | 0.465 |
| Azimut |moyen| | 0.065 | 0.169 | 0.151 | 0.190 | 0.451 | 0.462 | 0.204 | 0.444 | 0.454 | 0.211 | 0.431 | 0.432 |
| Orbite moyenne | 0.552 | 0.652 | 0.725 | 0.542 | 0.555 | 0.546 | 0.548 | 0.551 | 0.545 | 0.548 | 0.548 | 0.543 |
| Largeur moyenne (wide) | 0.300 | 0.311 | 0.296 | 0.284 | 0.248 | 0.231 | 0.282 | 0.250 | 0.233 | 0.282 | 0.252 | 0.236 |
| Air moyen | 0.054 | 0.130 | 0.202 | 0.072 | 0.127 | 0.180 | 0.062 | 0.137 | 0.181 | 0.062 | 0.142 | 0.182 |
| Distance moyenne | 0.470 | 0.619 | 0.699 | 0.622 | 0.844 | 0.895 | 0.616 | 0.844 | 0.891 | 0.641 | 0.829 | 0.892 |
| Élévation moyenne | 0.004 | 0.003 | 0.007 | 0.012 | 0.013 | 0.035 | 0.014 | 0.015 | 0.046 | 0.014 | 0.018 | 0.045 |
| Gestes distincts | 3.750 | 4.750 | 3.688 | 4.000 | 5.938 | 5.125 | 4.062 | 6.688 | 5.562 | 4.062 | 7.500 | 5.625 |
| Gestes / 12 s | 4.750 | 5.750 | 4.500 | 5.250 | 7.312 | 6.125 | 5.375 | 8.188 | 6.688 | 5.375 | 9.250 | 7.062 |
| Durée moy. geste (s) | 1.900 | 1.465 | 1.964 | 1.681 | 1.147 | 1.436 | 1.652 | 1.028 | 1.265 | 1.652 | 0.909 | 1.186 |
| Trajectoires distinctes | 0.000 | 0.000 | 0.000 | 0.000 | 0.000 | 0.000 | 3.375 | 5.688 | 4.562 | 3.375 | 6.500 | 4.625 |
| Δ basses (dB) | -0.517 | -0.571 | -0.581 | -0.339 | -0.372 | -0.364 | -0.216 | -0.214 | -0.216 | -0.209 | -0.190 | -0.181 |
| Δ voix (dB) | 0.101 | 0.157 | 0.132 | 0.479 | 0.732 | 0.868 | 0.807 | 1.236 | 1.334 | 1.031 | 1.516 | 1.617 |
| Limiteur repos moy. (dB) | 0.000 | 0.000 | 0.000 | -0.126 | -0.193 | -0.223 | -0.151 | -0.268 | -0.275 | -0.134 | -0.280 | -0.259 |
| GR limiteur max moy. (dB) | 1.605 | 1.761 | 1.803 | 1.141 | 1.137 | 1.224 | 1.219 | 1.248 | 1.331 | 0.016 | 0.016 | 0.016 |

## 2. Lecture

- **True peak** : pire estimé 0,9850 (`brickwall_pop`, DIRECTOR) contre 1,0532 en V0.34
  (`fast_percussion`), 1,0453 V0.33, 1,0718 V0.30 ; 0 écrêtage, crête max 0,9698 FS.
- **Voix** : p05 −0,59 / −0,47 / −0,45 dB (V0.34 −0,57 / −0,57 / −0,57 ; V0.33 −0,64 /
  −0,84 / −0,78) : niveau restauré en CINE/DREAM, DIR à −0,025 dB de V0.34. Oscillations
  126 / 171 / 172 /min (V0.34 130 / 169 / 181). **Variation vocale max : 2,79 / 3,55 / 3,76 dB
  contre 2,34 / 3,12 / 3,50 en V0.34 — résidu non résolu (+0,44 / +0,43 / +0,26 dB).**
- **Basses** : Δ 60–180 Hz −0,21 / −0,19 / −0,18 dB (V0.34 −0,22 / −0,21 / −0,22),
  Δ voix +1,03 / +1,52 / +1,62 dB (V0.34 +0,81 / +1,24 / +1,33).
- **Balance** (banc 10 signaux) : voir `docs/STEREO_BALANCE_V035.md` — |biais| moyen amélioré
  en DIRECTOR (0,368 vs 0,452) et DREAMSCAPE (0,647 vs 0,721), dégradé en CINEMATIC (0,516
  vs 0,278) ; centré −0,56 / −0,68 / −1,15 dB (V0.34 −0,34 / −0,03 / −1,32) — objectif non
  atteint.
- **Spatialisation** : excursion 6,88 / 7,96 / 7,64 dB (V0.34 6,68 / 8,01 / 7,77) ; side
  19,35 / 26,23 / 26,76 % (V0.34 19,22 / 25,58 / 26,50) ; gestes 5,38 / 9,25 / 7,06 par 12 s
  (V0.34 5,38 / 8,19 / 6,69), 4,06 / 7,50 / 5,63 gestes distincts (V0.34 4,06 / 6,69 / 5,56),
  durée moyenne 1,65 / 0,91 / 1,19 s (V0.34 1,65 / 1,03 / 1,27) ; azimut 0,211 / 0,431 / 0,432
  (V0.34 0,204 / 0,444 / 0,454).
- **Prélecture / préanalyse** : voir `docs/MULTIFORMAT_PREANALYSIS_V035.md` (10 fixtures
  WAV/MP3/M4A analysées, 0 échec sur les formats supportés, ALAC et fichiers corrompus
  rejetés clairement).

## 3. Performance et mémoire (JVM desktop, indicatif — pas Pixel 6a)

| Config | Version | Mode | Items | Audio total (s) | Mur total (ms) | Temps réel moyen × | Pire item × |
|---|---|---|---|---|---|---|---|
| v030_director | v030 | DIRECTOR | 16 | 132.0 | 6017.5 | 21.9 | 9.2 |
| v030_cinematic | v030 | CINEMATIC | 16 | 132.0 | 5475.1 | 24.1 | 17.7 |
| v030_dreamscape | v030 | DREAMSCAPE | 16 | 132.0 | 5335.4 | 24.7 | 10.2 |
| v033_director | v033 | DIRECTOR | 16 | 132.0 | 6762.5 | 19.5 | 12.7 |
| v033_cinematic | v033 | CINEMATIC | 16 | 132.0 | 6597.7 | 20.0 | 9.8 |
| v033_dreamscape | v033 | DREAMSCAPE | 16 | 132.0 | 6028.9 | 21.9 | 15.1 |
| v034_director | v034 | DIRECTOR | 16 | 132.0 | 6952.6 | 19.0 | 10.2 |
| v034_cinematic | v034 | CINEMATIC | 16 | 132.0 | 6492.0 | 20.3 | 13.6 |
| v034_dreamscape | v034 | DREAMSCAPE | 16 | 132.0 | 5961.6 | 22.1 | 13.7 |
| v035_director | v035 | DIRECTOR | 16 | 132.0 | 18073.9 | 7.3 | 5.8 |
| v035_cinematic | v035 | CINEMATIC | 16 | 132.0 | 17583.7 | 7.5 | 6.4 |
| v035_dreamscape | v035 | DREAMSCAPE | 16 | 132.0 | 17704.9 | 7.5 | 6.4 |

Mémoire : 192,47.5,73.0,25.6,JVM desktop heap delta, not Pixel 6a RSS (Δ tas JVM desktop, 192 rendus).

La mémoire JVM est un tas desktop, pas la RSS Android ; l'anneau de prélecture est de
2 097 152 octets (2 MiB) alloué une fois. Aucune allocation dans le thread audio.

## 4. Protocole d'écoute restant à faire (Pixel 6a / Android 16)

Non exécuté : comparer V0.34 et V0.35 à volume égal sur écouteurs filaires et Bluetooth,
morceaux calmes, denses, voix seule, basses puissantes, vérifier absence de pompage voix,
stabilité du centre, naturel des mouvements CINEMATIC/DREAMSCAPE, absence de clic, et
comportement de la prélecture externe (YouTube/Musicolet) avec changement de piste/route.
