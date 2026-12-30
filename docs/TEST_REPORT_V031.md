# Rapport de tests — v0.31.0-alpha01

Date : 30 décembre 2026 (UTC). Environnement : JVM desktop, 48 kHz. Aucun test sur appareil, aucune écoute humaine.

## 1. Tests V031 ajoutés (10 tests, 2 suites)

### `V031StageTest` (7 tests)

| Test | Vérifie |
|---|---|
| `inactiveDirectiveIsBitExactPassthrough` | Directive nulle/inactive = passthrough échantillon par échantillon, télémétrie inactive. |
| `wideningExpansionUnitProducesStrongerLateralExcursionThanV030` | `BinauralExpansionUnitV031` : rapport oreille droite/gauche 342 vs 15,5 (×22) ; ITD ≥ 650 µs ; azimut ≥ 0,85 ; sortie finie. |
| `saturationGuardDucksSpatialWetBeforeVoiceCoreOnHotSignal` | Le garde-fou wet intervient sur `hot_bass_voice`, réduction bornée, crête pré-limiteur ≤ 1,60 FS, `bodyDeltaDb ≥ −1,5 dB`, pics estimés présents, sortie finie. |
| `bassTransientTamerIsBoundedAndDoesNotCutBassStatically` | Tasseur basses actif sur `powerful_bass`, minimum dans [−2,25 ; −0,05] dB, actif < 80 % des blocs, Δ bande basses < 1,5 dB. |
| `reverbRoomStillOffWhenNotRequestedAndFadesWhenRequested` | Reverb −60 dB réellement off (wet −120 dB) ; ON = wet > −40 dB ; audio différent. |
| `stageStaysFiniteBoundedAndResetsCleanlyAfterPauseSeek` | Entrées NaN/Inf → sortie finie bornée ; après `clear()` : télémétrie neutre, aucune queue résiduelle, sortie < 0,05. |
| `voiceFirstAndSaturationGuardReportsReflectTelemetry` | `VoiceFirstProtectionV031` et `SaturationGuardV031` évaluent la télémétrie, nomment le wet comme priorité/responsable. |

### `V031AbComparisonTest` (3 tests)

| Test | Vérifie |
|---|---|
| `abV030VsV031ModesAndSafety` | 54 rendus (9 items × 2 versions × 3 modes) : 0 écrêtage, crête ≤ 0,971, sorties finies, dérive de balance ≤ 4 dB, GR limiteur réduite sur `brickwall_pop` (3 modes), moyenne GR en baisse ≥ 0,3 dB. Écrit `ab_v031.csv`, `performance_v031.csv`, `memory_v031.csv` et les WAV. |
| `modesAreBehaviourallyDistinctInV031` | CINEMATIC : azimut > DIRECTOR ×1,15, vocabulaire exclusif (≥ 2 gestes), DIRECTOR n'emprunte aucun geste spectaculaire, orbite CINE > DIRECTOR ×1,15 ; DREAMSCAPE : azimut > 0,12, air ≥ CINE ×1,20, gestes organiques plus nombreux que CINE ; 0 écrêtage, crête ≤ 0,971, intelligence ≥ 80 % exploitable ; test mono : |balance moyenne| < 1 dB, |fenêtre| < 4,5 dB pour les 3 modes. |
| `spatialScorePreanalysisInfluencesV031Staging` | Score `SSSCORE 2` pré-analysé → sections exploitables et scène différente de la course sans score, sans écrêtage. |

## 2. Tests hérités

Les suites V024–V030 restent dans le dépôt et n'ont pas été modifiées. Le run complet final (712 tests) ne montre aucune régression. Les suites `V030*` testent les fichiers V030, non modifiés ; le changement de câblage `EngineHub` (V031 actif) n'a affecté aucun test d'intégration : 712 tests verts.

## 3. Run complet

- Commande : `./gradlew :app:testDebugUnitTest --offline`.
- Résultat : **BUILD SUCCESSFUL en 10m 58s, FULLEXIT=0** — **104 suites, 712 tests, 0 échec, 0 erreur, 0 ignoré** ; temps CPU cumulé des tests 655,1 s (dont `V031StageTest` 1,5 s et `V031AbComparisonTest` 21,9 s). Aucune régression des suites V024–V030 malgré le basculement de `EngineHub` vers V031.
- Build Release : `./gradlew :app:assembleRelease --offline` → BUILD SUCCESSFUL en 1m 11s ; APK 145 475 549 octets, SHA-256 `b143fce3966bacd1f97c7d1a701523b4ea3c975e62172bec9f98117575eeb10b` ; `aapt2 dump badging` : versionCode 38, versionName 0.31.0-alpha01, minSdk 29, targetSdk 35, arm64-v8a ; `apksigner verify` : v2 true, empreinte `0d06d943…a0df7` ; 79 symboles V031 dans `classes2.dex`. Non installé ni lancé sur appareil.

## 4. Non testé

- Aucun test instrumenté, aucun émulateur, aucun Pixel 6a / Android 16, UI non vue, lint non relancé.
- Aucun test d'écoute, aucun morceau commercial, aucun test YouTube/Musicolet, aucune mesure de latence/CPU/mémoire/batterie appareil.
- `scripts/analysis_v031.py` vérifie la cohérence des CSV (à exécuter après génération finale).

## 5. Incidents et corrections pendant le développement

- Le garde-fou wet à plancher 0,0 dégradait l'immersion et la voix → plancher remonté à 0,5 (−6,02 dB) et cible de crête pré-limiteur ajustée de 0,94 à 1,03 FS.
- Le trim de noyau sec à −3,1 dB faisait chuter la voix de 3 dB sur `hot_bass_voice` → désactivé (`CORE_GUARD_FLOOR = 1.0`), le limiteur aval absorbe le résidu de crête.
- Le tasseur basses à plafond 0,80 FS agissait 60–94 % du temps sur les masters denses → plafond 0,88 / plancher 0,80.
- Les sauts de gain wet par bloc créaient des pas vocaux jusqu'à 9 dB → rampe linéaire intra-bloc, `voiceMoveScale` 0,88/0,82 quand la voix est protégée.
- La pondération CINEMATIC diluait l'azimut par des gestes à faible composante corporelle → poids rééquilibrés et `gScale` CINEMATIC 1,14.
