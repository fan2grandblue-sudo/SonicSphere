# Mesures V0.42.0-alpha01

**Environnement : JVM desktop uniquement** (HotSpot OpenJDK 17), 48 kHz, blocs 256, signaux
synthétiques. **Aucune écoute humaine, aucun Pixel 6a, aucun ART, aucun morceau réel.**
Tous les fichiers sont régénérés par les tests JUnit V0.42 (`app/src/test/java/com/sonicsphere/core/stage/V042*Test.kt`)
et `scripts/analysis_v042.py` (résumé + graphiques).

## Résumé et graphiques

- `SUMMARY_V042.md` — résumé automatique (`python3 scripts/analysis_v042.py`).
- `charts/*.svg` — 9 graphiques : `balance_focus`, `bass_vocal`, `bass_duck`, `spatial_pan`,
  `spatial_width`, `protection`, `distortion`, `cpu`, `focus_abc`.
- `wav/` — 139 fichiers WAV (captures de chaînes, scènes, gardes, WAV/M4A/MP3 de préanalyse).

## CSV (28)

| Fichier | Contenu | Test |
|---|---|---|
| `focus_abc_v042.csv`, `focus_abc_summary_v042.csv` | Banque A/B/C à trajectoires identiques V0.37–V0.42, 16 matériaux × 3 modes (dont `calm_piano/DREAMSCAPE`) | `V042FocusAbcTest` |
| `balance_focus_v042.csv` | 23 signaux × 3 modes × 3 niveaux SMART × V0.40/V0.41/V0.42 (621 lignes) | `V042BalanceTest` |
| `balance_stages_v042.csv`, `balance_time_v042.csv` | Capture par étage et évolution temporelle de la balance | `V042BalanceTest` |
| `bass_vocal_v042.csv`, `bass_vocal_stages_v042.csv`, `bass_vocal_stagestaps_v042.csv`, `voice_limiter_corr_v042.csv` | Voix/basses : 11 signaux × modes × V0.34–V0.42 ; étapes ; corrélations voix/protections | `V042BassVocalTest` |
| `ab_v042.csv`, `ab_summary_v042.csv` | 16 matériaux × 9 versions V0.34–V0.42 × 3 modes (432 lignes) + agrégats | `V042AbComparisonTest` |
| `spatial_v042.csv` | 8 items × modes × V0.37–V0.42 : pan, vitesse, side, width, gestes, modes | `V042SpatialTest` |
| `ab_configs_v042.csv` | Matrice protections A–L (20 configurations, 1 variable à la fois) | `V042ProtectionTest` |
| `distortion_v042.csv`, `true_peak_estimator_v042.csv`, `chain_tp_v042.csv`, `peak_guard_timeline_v042.csv` | THD/IMD garde/scène/chaîne, erreur estimateur 4×, preuve de l'artefact de zéro-remplissage 263 éch., timeline garde | `V042ProtectionTest` |
| `performance_v042.csv`, `cpu_runs_v042.csv`, `cpu_summary_v042.csv`, `cpu_ablation_v042.csv`, `micro_v042.csv`, `memory_v042.csv`, `memory_ab_v042.csv` | CPU JVM : 30 passes × 5 versions × 3 modes, ablation d'étages, micro-mesures, allocations, heap | `V042CpuTest` |
| `startup_v042.csv`, `startup_midstream_v042.csv`, `preanalysis_v042.csv` | Démarrage SMART, activation en cours, préanalyse WAV/MP3/M4A/cache | `V042SmartStartupTest`, `V042PreanalysisTest` |

## Reproduction

```
./gradlew :app:testDebugUnitTest --tests "com.sonicsphere.core.stage.V042*Test"
python3 scripts/analysis_v042.py
```

Le script échoue (code 2) si un CSV attendu manque. Les sorties de test sont dans
`app/build/test-results/testDebugUnitTest/` (écrasées à chaque exécution Gradle).

## Limites de lecture

- Les chiffres sont **JVM desktop** ; aucune extrapolation ART/Pixel 6a.
- `V042SpatialTest`, `V042BassVocalTest`, `V042AbComparisonTest` et `V042FocusAbcTest` échouent sur
  des seuils pré-enregistrés non élargis (voir `docs/TEST_REPORT_V042.md` et `docs/LIMITS_V042.md`) ;
  les CSV contiennent les valeurs réelles, y compris les cas défavorables.
- Les métriques « voix » portent sur la bande 300–3400 Hz du mix, pas sur un stem séparé.
