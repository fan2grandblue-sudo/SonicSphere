# Mesures V0.38

Toutes les mesures de ce dossier sont **synthétiques et JVM desktop** (48 kHz, blocs 256, OpenJDK 17).
Elles ne proviennent pas d'un Pixel 6a, d'Android 16, d'une écoute réelle ni de morceaux originaux
(Grand Blue OP1, Cyberpunk OST, Black Sorrow). Les décodeurs Android MediaExtractor/MediaCodec n'ont
pas été exécutés (MP3 = JLayer JVM, M4A = JAAD JVM).

## Contenu

| Fichier | Origine | Description |
|---|---|---|
| `ab_v038.csv`, `ab_summary_v038.csv` | `V038AbComparisonTest` | 16 items × 5 versions (V0.34–V0.38) × 3 modes = 240 lignes ; synthèse par version/mode |
| `performance_v038.csv`, `memory_v038.csv` | `V038AbComparisonTest` | Débit temps réel JVM par version/mode ; tas JVM (pas RSS) |
| `bass_vocal_v038.csv`, `bass_vocal_stages_v038.csv` | `V038BassVocalTest` | 11 signaux × 4 versions × 3 modes = 165 lignes ; 5 étages × 11 signaux = 55 lignes |
| `balance_v038.csv` | `V038BalanceTest` | 10 signaux × 3 modes × V0.34–V0.38 ; gate, biais, erreur, dérive, pan |
| `peak_guard_ab_v038.csv`, `peak_guard_timeline_v038.csv` | `V038PeakGuardTest` | Configs A/B/Bs/C/D/E/F/G/H (isolations et combinaisons) ; chronologie 10 ms (800 lignes) |
| `spatial_v038.csv` | `V038SpatialTest` | 8 items × 5 versions × 3 modes = 120 lignes |
| `startup_v038.csv`, `startup_midstream_v038.csv` | `V038SmartStartupTest` | Premier bloc actif, 0 neutre, fades, latence 263 éch. ; activation en cours |
| `preanalysis_v038.csv` | `V038PreanalysisTest` | WAV stéréo 44,1 kHz, WAV mono 48 kHz, MP3, M4A ; cache et événements |
| `wav/` | tests V0.38 | WAV A/B (`bench_*`), basses/voix (`bv_*`), Peak Guard (`pg_*`), démarrage |
| `charts/*.svg` | `scripts/analysis_v038.py` | Graphiques : protection, chronologie, balance, basses/voix, limiteur basses, voix A/B, spatial A/B, spatial, side |

## Reproduction

```bash
export JAVA_HOME=$HOME/tools/jdk17 ANDROID_HOME=$HOME/tools/android-sdk
export PATH=$JAVA_HOME/bin:$PATH
$HOME/tools/gradle-8.7/bin/gradle --offline :app:testDebugUnitTest \
  --tests "com.sonicsphere.core.stage.V038*Test" --console=plain
python3 scripts/analysis_v038.py   # régénère les 9 graphiques et vérifie les CSV
```

Notes : les CSV contiennent aussi les versions antérieures recalculées avec la même chaîne de test ;
de petits écarts avec les CSV d'époque sont possibles. Les CSV/WAV V0.37 restent dans
`docs/measurements/v037/`. La colonne `tp_guard_touched_pct` V0.38 correspond à l'ancien seuil 0,999
(touché) ; `true_peak_guard_active_pct` au seuil honnête ≥ 0,05 dB.
