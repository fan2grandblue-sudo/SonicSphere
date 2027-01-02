# Second audit indépendant — V0.42.0-alpha01

**Date :** 2027-01-02 (UTC). **Mode :** lecture seule, avant commit/publication, pendant l'exécution
de la suite JVM historique complète. **Périmètre :** code V0.42 final (`MusicSpatialStageV042`,
`SpatialEngineV042`, `StereoBalanceV042`, `EngineCore`, `SmartEngine`, `EngineHub`, `V036Chain`,
tests `V042*`), documentation V0.42, CSV `docs/measurements/v042`. **Aucune écoute, aucun Pixel 6a.**

## 1. Synthèse de l'auditeur

Notes à l'instant de l'audit (avant corrections) : **SPEC 4/10, DESIGN 3/10, CORRECTNESS 3/10,
QUALITY 2/10**. Motif principal : la correction DSP était mesurée mais **pas livrée dans
l'application** (câblage `EngineHub`), et plusieurs livrables étaient encore en cours (suite,
placeholders, README, APK). Les chiffres docs ↔ CSV ont été vérifiés cohérents, avec quelques
affirmations inexactes sur les seuils et les signaux.

## 2. Constats et traitement

| # | Gravité | Constat | Preuve | Traitement V0.42 |
|---|---|---|---|---|
| C1 | **Critique** | **V0.42 non câblée dans le chemin de production** : `EngineHub` activait `enableSpatialV041 = true` et appelait `setMusicSpatialV041(...)` / `musicSpatialTelemetryV041()` (5 + 3 points) ; `EngineCore.render` n'exécute `musicStageV042` que si `musicSpatialV042Pending != null`. L'APK versionCode 49 aurait exécuté le DSP V0.41. Aucun test ne traversait `EngineHub` | `EngineHub.kt:347,1577,1653,2197,2275,2298` ; `EngineCore.kt:1760` | **Corrigé avant commit** : `enableSpatialV041 = false`, `enableSpatialV042 = true`, 5 × `setMusicSpatialV042(...)`, 3 × `musicSpatialTelemetryV042()`. Test `V042SmartStartupTest.engineHubWiringSelectsV042StageOnTheProductionPath` (assertions source + EngineCore/SmartEngine réel : scène V042 active, blocs V042 > 0, blocs V041 = 0). APK reconstruit **après** ce correctif. Documenté `AUDIT_V042.md` A13 |
| C2 | Moyenne | **Affirmations de seuils inexactes** : « bornes V0.37–V0.41 telles quelles » alors que `V042SpatialTest` utilise vitesse ≥ 0,85 × V0.37 (V041 : ≥ 0,95) et side réf V0.40 (V041 : réf V0.39) ; « 23 signaux = 19 historiques + 3 » faux (23 = 22 V0.41 − `fast_trajectory` + `circular_trajectory` + `converge_diverge`) ; A11 disait `fast_trajectory` inexistant alors qu'il existait dans le banc V0.41 | `V042SpatialTest.kt:84,87` vs `V041SpatialTest.kt:82,88` ; `V041BalanceTest.kt:148` ; CSV v041 | **Corrigé dans la documentation** : `TEST_REPORT_V042.md` §2 trace les deux bornes différentes et précise qu'aucune borne n'a changé après le run final ; comptage des signaux corrigé (`STEREO_FOCUS_V042.md`) ; A11 réécrit |
| C3 | Moyenne | **Livrables incomplets à l'instant de l'audit** : `SECOND_AUDIT_V042.md` absent alors que `TEST_REPORT` le marquait atteint ; placeholders `FULL_SUITE_PLACEHOLDER`/`{{…}}` ; README non synchronisé ; APK non construit ; suite en cours ; 43 fichiers suivis de `docs/measurements/v023…v041` salis par la suite | Audit en direct | **Résolu avant/après publication** : ce document existe ; suite complète terminée (179 classes, 898 tests, 892 pass / 6 échecs : 4 V042 connus + V016 flaky + V041CpuTest timing) rapportée dans `TEST_REPORT_V042.md` §3 ; mesures historiques restaurées (`git checkout -- docs/measurements`) ; APK construit/vérifié ; README synchronisé et contrôlé (`check_readme_release.py`) |
| C4 | Moyenne | **Monolithe dupliqué** : `MusicSpatialStageV042.kt` = 2 042 lignes, copie de V041 ; `SpatialEngineV042` (265 l.) et `StereoBalanceV042` (212 l.) quasi identiques à V041 ; chaînes `if (is42) … else if (is41)` dans `EngineCore`/`V036Chain` | Diff V041/V042 | **Non refactoré** (règle : pas de réécriture d'architecture) ; dette documentée dans `LIMITS_V042.md`. Aucun changement DSP n'a été introduit par la copie hors suppression d'`azBias`/morphée mix/side lift |
| C5 | Faible | **Résidus de commentaires** : `EngineCore.kt:541` annonçait encore un « wet-only gesture side lift » retiré ; en-têtes V042 citant des classes/numéros historiques | Lecture code | Commentaire `EngineCore` corrigé ; résidus historiques sans effet DSP laissés et signalés comme dette |
| C6 | Moyenne | **Chemin de production non exercé par les tests** : 20/24 tests verts mesuraient l'étage V042 appelé directement | Audit tests | Test de câblage ajouté (C1) ; la suite complète et le test dédié sont relancés/rapportés ; les mesures DSP restent des mesures d'étage, pas d'UI |
| C7 | Moyenne | **4 tests V0.42 en échec** (ducking, 11 bornes spatiales, dérive `melancholic_nocturne/DREAM`, portes pan/C/latéralité) ; critères 7 et 9 partiels | `TEST_REPORT_V042.md` §1, §4 | **Conservés en échec**, seuils non élargis, pré-release **expérimentale** uniquement ; aucune revendication de correction complète |
| C9 | Moyenne | **Timeout CI non applicable avec le jeton disponible** : le correctif `.github/workflows/android-ci.yml` (40 → 90 min) est refusé au push (PAT sans scope `workflow`) et à l'API (403) ; seul le heap `gradle.properties` est poussé | `git push`, API 403 | **Documenté** dans `AUDIT_V042.md` A3 et `LIMITS_V042.md` §11 ; timeout workflow laissé à 40 min, à corriger via l'UI GitHub |
| C8 | Faible | **Documentation redondante** (10 docs V042 répètent des tableaux) | Revue docs | Assumé pour traçabilité de mission ; `SUMMARY_V042.md` généré automatiquement depuis les CSV comme source de vérité |

## 3. Vérification des chiffres (échantillon)

L'auditeur a recoupé docs ↔ CSV et confirmé cohérents : voix/basses (`bass_vocal_v042.csv` :
step 1,766/2,249/2,765 ; basses −0,178/−0,206/−0,179 ; ducking −0,455/−0,657/−0,545), ABC
(`focus_abc_summary_v042.csv` : B −0,001/−0,005/0,002 ; C 0,916/1,631/1,640 ; repos 0,209/0,442/0),
spatial (`spatial_v042.csv` : pan 8,82/12,23/12,32 ; side 16,59/26,19/28,18), CPU
(`cpu_summary_v042.csv` : médianes 174,62/189,11/172,00 ms), `chain_tp_v042.csv` (complet 1,01414,
intérieur 0,97139, crête 0,96981). Les corrections C2 n'ont pas changé les CSV.

## 4. Vérification post-correctif

- `EngineHub` : `enableSpatialV042 = true`, `enableSpatialV041 = false`, 5 × `setMusicSpatialV042`,
  3 × `musicSpatialTelemetryV042` (grep vérifié) ; test
  `V042SmartStartupTest.engineHubWiringSelectsV042StageOnTheProductionPath` **PASS** dans la suite
  complète (`V042SmartStartupTest` 4/4).
- Suite historique complète : 898 tests, 6 échecs (4 V042 pré-enregistrés + 2 historiques :
  `V016SmartMusicAiTest` course mock, PASS seul ; `V041CpuTest` timing, échoue aussi seul sur une
  autre borne, VM partagée). Aucun test supprimé, aucun seuil élargi.

## 5. Conclusion du second audit

- **Bloquant levé** : sans le correctif C1, rien de la V0.42 mesurée n'aurait été dans l'APK ; avec
  `EngineHub` câblé, testé et l'APK reconstruit après correctif, le DSP V0.42 est bien le chemin
  exécuté par l'application.
- **Reste ouvert et assumé** : 4 tests en échec (critères 7 et 9 partiels), largeur/mouvement
  DIRECTOR/CINE/DREAM en régression, ducking moyen dégradé, `compressed_mix` voix −3,8 à −4,1 dB
  sous garde TP, IMD de chaîne moins bonne que V0.41, bruit de phase transitoire 3,623 dB,
  asymétrie résiduelle des pans durs, dette de duplication, aucune écoute, aucun Pixel 6a/ART.
- **Décision** : publication autorisée uniquement en **pré-release expérimentale** avec les limites
  ci-dessus ; aucune release stable, aucun message de « correction complète ».
