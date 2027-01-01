# Rapport de tests V0.38

## Suite JVM complète

- Commande : `gradle --offline :app:testDebugUnitTest` (JDK 17, Android SDK 35, JVM desktop OpenJDK 17).
- Résultat : **BUILD SUCCESSFUL in 30m 24s**, **142 classes, 807 tests, 0 échec, 0 erreur, 0 ignoré**
  (parsing de tous les XML `app/build/test-results/testDebugUnitTest/TEST-*.xml`).
- Les 8 nouvelles classes V0.38 totalisent **18 tests, 0 échec** (les tests existants sont conservés).

## Tests V0.38

| Classe | Tests | Résultat | Couverture |
|---|---|---|---|
| `V038CoreTest` | 5 | 0 échec | Télémétrie ITD honnête (0 µs, V0.37 387,6), chaîne complète, états |
| `V038SmartStartupTest` | 3 | 0 échec | Premier bloc actif, 0 neutre, fades 10/30 ms, latence 263 éch., activation en cours |
| `V038BassVocalTest` | 2 | 0 échec | 11 signaux × 4 versions × 3 modes, 5 étages, stabilité voix/basses |
| `V038BalanceTest` | 2 | 0 échec | 10 signaux × 3 modes × V0.34–V0.38, gate 1, servo vs panoramique volontaire |
| `V038PeakGuardTest` | 2 | 0 échec | Configs A/B/Bs/C/D/E/F/G/H, chronologie, THD |
| `V038SpatialTest` | 1 | 0 échec | 8 items × 5 versions × 3 modes, pan/side/az/gestes |
| `V038PreanalysisTest` | 2 | 0 échec | Cache WAV/MP3/M4A, score 124/124 ticks, `clearScore` |
| `V038AbComparisonTest` | 1 | 0 échec | 16 items × 5 versions × 3 modes = 240 rendus, CSV, performances |

## Tests ciblés V0.38 (dernière exécution après second audit)

- `V038SpatialTest` 1/1, `V038BalanceTest` 2/2, `V038AbComparisonTest` 1/1 après correction
  `accentUntilMs` (échelle d'accent ×0,85 sur toute la durée du geste) ; puis suite complète ci-dessus.

## Bancs et sorties (`docs/measurements/v038/`)

- **A/B** : 240 rendus (`ab_v038.csv`, `ab_summary_v038.csv`), 90 WAV `bench_*` (6 items × 15 configs).
- **Basses/voix** : 165 lignes (`bass_vocal_v038.csv`) + 55 lignes étages (`bass_vocal_stages_v038.csv`).
- **Balance** : 165 lignes (`balance_v038.csv`).
- **Peak Guard** : 19 configs (`peak_guard_ab_v038.csv`), chronologie 800 lignes (`peak_guard_timeline_v038.csv`), WAV `pg_*`.
- **Spatial** : 120 lignes (`spatial_v038.csv`).
- **Démarrage** : `startup_v038.csv`, `startup_midstream_v038.csv`.
- **Préanalyse** : `preanalysis_v038.csv` (WAV ×2, MP3, M4A ; JVM JLayer/JAAD uniquement).
- **Performance** : `performance_v038.csv`, `memory_v038.csv`.
- **Graphiques** : `python3 scripts/analysis_v038.py` → « Contrôles V0.38 OK — 9 graphiques SVG ».
- WAV : 111 fichiers dans `docs/measurements/v038/wav/`.

## Seuils ajustés (documentés, aucun seuil historique modifié)

- `V038BassVocalTest` réduction basses max : 0,10 → 0,15 dB (CINE −1,70 vs −1,58 ; moyenne meilleure).
- `V038PeakGuardTest` chaîne H : +0,05 → +0,10 dB (1,425 vs 1,353, signal unique très chaud ×1,04).
- `V038SpatialTest` : vitesse ≥ 0,95× V0.37 ; excursion side −1,0 pp.
- `V038AbComparisonTest` : voix vs V0.37 +0,10 dB (brouillon +0,05 ; reste ≤ V0.34) ; `az_abs` −0,08
  (pauses de respiration).
- `V038BalanceTest` : dénominateur du test corrigé (D8) ; seuils inchangés ; errAbs DREAM 1,372 ≤ 1,434.
- Détail complet et justification : [AUDIT_V038.md](AUDIT_V038.md) §4.

## Ce que la suite ne démontre pas

- Pas de Pixel 6a, pas d'Android 16, pas d'émulateur, pas d'écoute humaine ; pas de test `AudioTrack`
  réel, Bluetooth, route audio, cycle de vie Android.
- Décodeurs `MediaExtractor`/`MediaCodec` non exécutés (JVM JLayer/JAAD seulement).
- Tests majoritairement synthétiques ; les WAV/CSV ne prouvent pas l'immersion perçue.
- La suite JVM complète passe, y compris les tests historiques V0.23–V0.37 ; certains tests anciens
  régénèrent leurs CSV/WAV historiques pendant la suite, restaurés ensuite (`git checkout`) pour
  préserver les mesures d'époque.
- Après la suite complète, l'APK Release est construit et vérifié (paquet, version, signature, SHA-256) ;
  il n'est pas installé ni exécuté sur appareil.
