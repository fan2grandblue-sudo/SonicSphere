# Mesures V0.33 — Adaptive Stereo Balance, True Spatial Immersion & Audio Fidelity

Banc JVM desktop 48 kHz, blocs de 256 échantillons, vrai chemin `SmartEngine → EngineCore →
MusicSpatialStageV030/V031/V032/V033 → limiteur 0,97`. **Aucune écoute humaine, aucun Pixel 6a.**
Tous les WAV sont normalisés à 0,10 RMS (−20 dBFS), crête ≤ 0,98.

## Fichiers

| Fichier | Contenu |
|---|---|
| `ab_v033.csv` | **192 rendus** = 16 matériaux × 4 versions (v030, v031, v032, v033) × 3 modes, 8 s ; 87 colonnes : voix (p05, pas max, bande), limiteur (GR, crêtes, true-peak), protecteur du reste, basses (Δ sub, Δ 60–180, crêtes), balance (bials, contre-poids, biais moteur/couches), spatial (pan, largeur, side, corrélation, `az_abs`), gestes, dry, usable |
| `mode_differences_v033.csv` | **12 lignes** = 4 versions × 3 modes, moyennes et pires cas par mode (47 colonnes) |
| `guard_summary_v033.csv` | **48 lignes** = 16 items × 3 modes, télémétrie des garde-fous V0.33 par rendu |
| `distortion_v033.csv` | **28 lignes** = 7 cas (sinus 440 Hz 0,35/0,90/0,98 ; deux-tons 1,00+1,35 kHz 0,30/0,42 ; 80 Hz+1 kHz 0,30/0,45) × 4 versions : THD, THD+N, IMD, crête, true-peak estimé 4× — étage seul |
| `balance_v033.csv` | **120 lignes** = 10 signaux de balance (centré, pans durs G/D, pan doux G, voix centrée + instruments décentrés, mouvement stéréo, mono, fortement corrélé, phase, voix/instruments asymétriques) × 4 versions × 3 modes : balance entrée/sortie, biais, corrélation, side, excursion/vitesse de pan, corrélation de trajectoire, contre-poids, dry, crêtes |
| `spatial_v033.csv` | **24 lignes** = 4 items × 2 versions (v032, v033) × 3 modes : pan, largeur, side, corrélation, `az_abs`, gestes, true-peak |
| `performance_v033.csv` | 12 configurations (4 versions × 3 modes) : audio total, temps mural, temps réel moyen, pire item |
| `memory_v033.csv` | Tasse hébergée JVM avant/après les 192 rendus (desktop, pas RSS Pixel) |
| `wav/` | **36 WAV** PCM 48 kHz 16 bits : pour 6 items (`structured_track`, `hot_bass_voice`, `electronic_dense`, `brickwall_pop`, `voice_only`, `powerful_bass`) — original + v030 cinematic + v032 cinematic + v033 DIRECTOR/CINEMATIC/DREAMSCAPE |

## Analyse

```bash
python3 scripts/analysis_v033.py
```

Lit `ab_v033.csv`, écrit `mode_differences_v033.csv` et `guard_summary_v033.csv`, affiche la
synthèse par version/mode, les écarts de voix, la spatialisation/balance et les items restant sous
V0.30, puis vérifie les invariants (192 lignes, 0 écrêtage, crête ≤ 0,971, true-peak ≤ 1,05,
wet voix/aigu = 1, contre-poids ≤ 2 dB, voix restaurée par mode, GR moyen ≤ V0.30).

## Tests qui produisent ces fichiers

- `V033AbComparisonTest` (1 test) : `ab_v033.csv`, `performance_v033.csv`, `memory_v033.csv`, WAV.
- `V033BalanceTest` (1 test) : `balance_v033.csv`.
- `V033DistortionTest` (1 test) : `distortion_v033.csv`.
- `V033SpatialTest` (3 tests) : `spatial_v033.csv` + tests cinématiques et de différenciation des
  modes + suivi du Spatial Score.
- `V033StageTest` (6 tests) : invariants d'étage (latence, limiteur, basses, balance, voix
  statique, robustesse/reset).

Commande : `./gradlew :app:testDebugUnitTest --offline --tests "com.sonicsphere.core.stage.V033*"`.
