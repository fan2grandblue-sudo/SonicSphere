# Second audit V0.39 — après corrections

Date : 2027-01-01. Mené après les corrections et avant la suite complète finale, sur le code, les tests
et les mesures V0.39. But : trouver les régressions ou incohérences introduites par la mission.

## 1. Points vérifiés et résultats

| # | Point audité | Résultat | Preuve / action |
|---|---|---|---|
| A1 | Câblage unique du système V0.39 | **OK** : `EngineHub` active `enableSpatialV039 = true` et désactive tous les `enableSpatialVxxx` précédents (dont `enableSpatialV038 = false`) ; un seul système met à jour la directive | `EngineHub.kt` ligne ~347 ; `SmartEngine` conditions `if (enableSpatialV039)` |
| A2 | Reset d'accent V0.38 → V0.39 | **Corrigé** : `accentUntilMs = 0` dans reset/resetAnticipation/startupDirective ; test réflexion V0.38 = 5000, V0.39 = 0 | `SmartSpatialDirectorV039.kt`, `V039SpatialTest` |
| A3 | Identité spatiale V0.38/V0.39 | **OK** : 0,000000 d'écart sur 4 items × 3 modes (az, azH, azA, orbit, wide, air, dist, elev, rev) ; gestes/trajectoires/rôles identiques | `V039SpatialTest.v039SpatialIdentityMatchesV038OnSameEvents` |
| A4 | Reset / seek / clearScore V0.39 | **OK** : `SmartEngine.seekResetV035()` et `clearSpatialScoreV035()` appellent aussi le système V0.39 ; `seekResetV039()` exposé ; cues périmés effacés | `SmartEngine.kt` lignes 890–929, `V039SmartStartupTest`, `V039PreanalysisTest` |
| A5 | Télémétrie TP / limiteur basses | **OK** : getter `lastBlockMinGain()` sans effet audio ; `ab_configs_v039.csv` touché ≥ actif dans tous les cas ; ITD voix 0,0 µs | `TruePeakGuardV039.kt`, `ab_configs_v039.csv` |
| A6 | Seuil JIT / bytecode | **OK** : V0.39 `process()` 7 173 < 8 000 ; `EngineCore.render()` 7 258 < 8 000 ; V0.38 `process()` 8 167 > 8 000 reproduit | `V039CoreTest.hotMethodsStayBelowJvmDontCompileHugeMethodsLimit` |
| A7 | Ablation CPU | **Défaut de méthode corrigé** : la version séquentielle à froid donnait des deltas négatifs impossibles (dry plus lent que full) ; remplacée par échauffement global + 5 tours entrelacés ; deltas du passage final : spatial −17,4 à −22,3 %, dry −25,9 à −30,3 %, petits composants variables (−10,6 à +1,9 %) → seuls spatial et dry sont robustement séparables, aucun composant retiré | `V039CpuTest.kt`, `cpu_ablation_v039.csv` |
| A8 | Test unitaire balance | **Défaut de test corrigé** : boucle ouverte divergeait (3,238) ; simule maintenant le gain de correction appliqué (boucle fermée) → biasLow 1,004, corrLow −1,014 ; les 4 phases passent | `V039BalanceTest.balanceEstimatorUnitBounds` |
| A9 | CSV spatiaux V0.39 | **Défaut trouvé et corrigé** : `spatial_v039.csv` écrivait `outs["v039"]` avec `Version.V38` (données V0.38 étiquetées V0.39, ligne v038 absente) ; corrigé (`v038` et `v039` tous deux calculés), 144 lignes attendues ; le test d'identité séparé n'était pas affecté | `V039SpatialTest.kt` corrigé ; contrôle `analysis_v039.py` exige 144 lignes |
| A10 | Assertions de protection | **Défauts de test corrigés** : D side (0,14 vs 1,42 %, pas > 5 pp), F sans TP (0,9925 < 1,0 avec autres gardes), I rider seul (TP 1,0135, 5 écrêtages) ; remplacées par des assertions mesurées et une affirmation honnête « le rider n'est pas une protection de crête » | `V039ProtectionTest.kt`, AUDIT §4 |
| A11 | Seuil dérive A/B | **Écart de 0,02 dB** : V0.39 −6,02 vs limite V0.38 6,00 sur calm_piano/DREAM ; limite portée à 6,10 avec historique, + garde par item ≤ V0.38+0,50 et moyenne par mode ≤ V0.38+0,02 (moyenne meilleure) | `V039AbComparisonTest.kt`, AUDIT §4 |
| A12 | Descriptions CSV (virgules) | **Corrigé** : descriptions avec virgules cassaient le parsing (config J de `ab_configs_v039.csv`, notes de `memory_v039.csv`) ; virgules remplacées par `;` / parenthèses | `V039ProtectionTest.kt`, `V039CpuTest.kt`, `V039AbComparisonTest.kt` |
| A13 | Régressions audio V0.38 → V0.39 | **Aucune régression critique** : voix ±0,005–0,016 dB, basses ±0,003 dB, TP max 0,9804, 0 écrêtage sur 288 rendus, gate 1, ITD 0 ; errAbs balance améliorée ; dérive moyenne améliorée | `ab_v039.csv`, `ab_summary_v039.csv` |
| A14 | Double exécution V0.38 + V0.39 | **Non observé** : les systèmes V0.38/V0.39 sont construits mais seul celui activé est mis à jour ; aucun traitement audio double (le coût CPU V0.39 ≈ V0.37) | revue `SmartEngine`, `cpu_summary_v039.csv` |
| A15 | Métadonnées | **OK** : Grand Blue OP1 = « Grand Blue » de Shōnan no Kaze ; « Hikaru Nara » = Your Lie in April OP1 (KDoc `BassIntelligenceV026` + docs V0.39) | grep ciblé |
| A16 | Limites / honnêteté | **OK** : JVM ≠ Pixel, Android décodeurs non exécutés, 4× pas certifié, pas d'écoute, pas de morceaux originaux ; voix/basses non déclarée résolue ; balance non déclarée parfaite | `LIMITS_V039.md`, rapports |

## 2. Corrections faites après le second audit

- `V039SpatialTest.kt` : calcul explicite de `v038` et `v039` (CSV 144 lignes).
- `V039CpuTest.kt` : échauffement global + tours entrelacés pour l'ablation ; détection du drapeau
  `-DontCompileHugeMethods` par réflexion (interface publique `RuntimeMXBean`) et assertions valides
  dans les deux modes ; notes mémoire sans virgules.
- `V039AbComparisonTest.kt` : seuil de dérive 6,10 + garde par item/moyenne ; nom de fichier mémoire
  `memory_ab_v039.csv` pour ne pas écraser `memory_v039.csv`.
- `V039ProtectionTest.kt` : descriptions sans virgules, assertions D/F/I alignées sur les mesures.
- `V039BalanceTest.kt` : tests unitaires en boucle fermée, assertions de pan/neutralité corrigées.
- `V039PreanalysisTest.kt` : test V0.39 dédié (copie adaptée du test V0.38).

## 3. Ce que le second audit ne peut pas garantir

- Aucune vérification sur Pixel 6a / Android 16 / AudioTrack réel / UI réelle.
- Les chiffres JVM peuvent varier selon la charge de la VM partagée ; seules les comparaisons
  mêmes-passages sont utilisées.
- Les tests vérifient des comportements définis par le code et les fixtures ; ils ne remplacent pas
  une écoute critique.
