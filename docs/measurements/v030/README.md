# Mesures v0.30 — index

Date : 29 décembre 2026. Banc JVM 48 kHz (`V030AbComparisonTest`, `V030StabilityTest`,
`V030BenchQcTest`). Aucune écoute humaine, aucun Pixel 6a.

## Fichiers
| Fichier | Contenu |
|---|---|
| `stability_v030.csv` | 12 items × v029/v030 : 24 rendus (écrêtage, crête, RMS/sub/corps/voix, p05/p95 voix, pas voix, oscillations/min, couplage voix/basses, GR limiteur, neutre/trim/veto, reverb off/tail, équilibre, azimut, side, corrélation, fini) |
| `tail_v030.csv` | Queue de reverb après arrêt : fenêtres 0,15–0,35 / 0,5–0,85 / 1,1–1,6 / 2,5–3,0 s ; ticks tenus ; v029 vs v030 |
| `ab_versions_v030.csv` | 10 items × 6 configs (v027/v028/v029 DREAMSCAPE, v030 DIRECTOR/CINÉMATIQUE/DREAMSCAPE) : 60 rendus |
| `modes_v030.csv` | 10 items × 3 modes v0.30 : 30 rendus (azimut, side boost, reverb off/moyenne, gestes, GR, sections) |
| `reverb_ab_v030.csv` | 5 items × Reverb ON/OFF (DREAMSCAPE), deltas OFF vs ON, pas de voix, couplage, GR, diff RMS |
| `presets_v030.csv` | 2 items × 8 presets/configs (3D, 4D, 8D, 16D, atmos_360, SMART ×3) : 16 rendus |
| `performance_v030.csv` | Temps réel × sur 10 items (88 s audio) par version/mode ; JVM desktop |
| `memory_v030.csv` | Tas JVM avant/après 60 rendus (20,8 → 179,3 Mo, +158,5 Mo) ; **pas** la RSS Android |
| `score_example.ssscore` | Exemple SSSCORE 2 (généré par le test, checksum valide) |
| `wav/` | 67 WAV PCM 48 kHz : sources, paires avant/après, rendus par version/mode/reverb/preset |

## Reproduire
```
./gradlew :app:testDebugUnitTest --offline --tests 'com.sonicsphere.audio.V030AbComparisonTest' \
  --tests 'com.sonicsphere.audio.V030StabilityTest' --tests 'com.sonicsphere.audio.V030BenchQcTest'
python3 scripts/analysis_v030.py docs/measurements/v030
```
Les CSV sont écrasés par le banc à chaque exécution complète ; les nombres publiés dans les rapports
correspondent au run du 29/12/2026.

## Lecture
- `delta_*_vs_on_db` (reverb) : OFF moins ON.
- `az_*` : azimut normalisé −1..1 ; `mean_phi`/orbite : 0..1 ; `side_db` : boost de side en dB.
- `limiter_gr_max_db` : réduction maximale du limiteur de sortie ; `hard_clip` : échantillons
  écrêtés après limiteur.
- `neutral_pct`, `trim_pct`, `veto_pct` : états du gardien (neutre, trim, veto).
- `rev_off_pct` : % de ticks où la Reverb Room est demandée à −60 dB.
- `usable_pct` : ticks hors silence/stale.
Les mesures JVM ne sont pas une preuve d'écoute ni de performance mobile.
