# Rapport de tests V0.32

## 1. Suite complète

Commande : `./gradlew :app:testDebugUnitTest --offline --rerun` (JDK 17, Gradle 8.7, Android SDK 35).

- **BUILD SUCCESSFUL in 18m 15s** — 24 tâches, 1 exécutée.
- **107 suites, 724 tests, 0 échec, 0 erreur, 0 ignoré** (V031 : 104 suites, 712 tests).
- Nouveaux tests V032 : **+3 suites, +12 tests** — `V032AbComparisonTest` (1), `V032StageTest` (10), `V032DistortionTest` (1).
- Non-régression : toutes les suites V024 à V031 existantes sont vertes (dans la même exécution), y compris `V031StageTest`, `V031AbComparisonTest` et les suites UI.
- Remarque : la suite réécrit en passant des mesures historiques suivies (`docs/measurements/v023` à `v031`, WAV compris) ; ces modifications automatiques ont été **annulées** après le test (`git checkout --`) et ne sont pas commitées. Seul `docs/measurements/v032/` (nouveau) est conservé.

## 2. Tests V032

### `V032StageTest` (10 tests, étape seule, 48 kHz)

| Test | Ce qui est vérifié |
|---|---|
| `inactiveDirectiveIsBitExactPassthrough` | passthrough bit-exact à l'arrêt, télémétrie neutre |
| `voiceCarrierProfileKeepsVoiceBandMoreStableThanV031UnderMovement` | profil porteur voix vs `MusicSpatialStageV031` sous mouvement : bande voix plus stable, pas de perte de niveau |
| `wetGuardDucksTextureFirstProtectsVoiceCarrierAndStaysBounded` | garde-fou ciblé : texture réduite en premier, plancher 0,55, dry conservé, jamais de dépassement |
| `restPeakProtectorBoundsRestWithoutSustainedCompressionAndLeavesBassToItsOwnGuard` | protecteur du bus reste : borne le pic du reste, réduction moyenne faible, basses non touchées |
| `bassTamerIsTransientSelectiveNotAStaticCutAndBounded` | tasseur sélectif : n'agit que sur les transitoires, borné à 0,82, aucun cut statique |
| `reverbRoomStillOffWhenNotRequestedAndFadesWhenRequested` | Reverb Room éteinte à −60 dB, fondu quand demandée |
| `stageStaysFiniteBoundedAndResetsCleanlyAfterPauseSeek` | sorties finies, reset propre après pause/seek, pas d'état résiduel |
| `coordinatorSelectsSingleOwnerAndDefersOverlappingGuards` | `ProtectionCoordinatorV032` : un seul propriétaire, actions déléguées, priorités |
| `voiceFirstAndSaturationReportsReflectTelemetry` | rapports `VoiceFirstProtectionV032` / `SaturationGuardV032` cohérents avec la télémétrie |
| `threeModesAreBehaviourallyDistinctAndSafeInV032` | 3 modes distincts et sûrs (directives, gestes, intelligence ≥ 80 % exploitable) |

### `V032AbComparisonTest` (1 test, 144 rendus)

- 16 matériaux × 3 versions × 3 modes, 8 s, 48 kHz ; CSV/WAV écrits dans `docs/measurements/v032/`.
- Invariants (144 lignes) : `hard_clip = 0`, crête ≤ 0,971 FS, sorties finies, |dérive de balance| ≤ 6 dB, |balance| moyen ≤ 3,5 dB.
- Critères de réussite par mode (moyenne 16 items) :
  - voix p05 V032 ≥ V031 + 0,15 dB, et ≥ V030 − 0,30 (DIRECTOR) / − 0,20 (CINEMATIC) / − 0,05 (DREAMSCAPE) ;
  - pas vocal max V032 ≤ V031 ; Δ bande voix min à l'étage ≥ V031 + 0,03 dB ; dry V032 > V031 ;
  - GR limiteur max V032 < V031 ; GR moyenne V032 ≤ V031 + 0,10 dB ; crête pré-limiteur V032 < V031 ; GR moyenne du protecteur reste > −0,20 dB ;
  - garde-fou wet : réduction efficace ≥ −1,0 dB et ≥ 1,0 dB plus léger que V031 ; trims voix et high jamais déclenchés (≥ 0,99) ;
  - basses : Δ sub et Δ 60–180 Hz ≥ V030 − 0,02 dB ; tasseur actif < 60 % de V031 ;
  - espace : `az_abs`, `mean_orbit`, `mean_wide`, `mean_air`, `gesture_runs`, `gesture_distinct` identiques à V031 (1e-6), `side_out_pct` à ±1,0 pt, `corr_out` à ±0,02 ;
  - bornes globales : `wet_guard_min_db` ≥ −4,2 dB, `rest_lim_max_red_db` ≥ −8 dB, `wet_tex_min` ≥ 0,55, crête pré-limiteur max et GR max V032 ≤ V031.
- Résultat : **vert** en 90,2 s (les mesures détaillées sont dans [AB_COMPARISONS_V032.md](AB_COMPARISONS_V032.md)).

### `V032DistortionTest` (1 test)

- 6 cas × 3 versions = 18 lignes dans `docs/measurements/v032/distortion_v032.csv` (sinus 440 Hz à 0,35 et 0,90 ; deux tons 1,00 + 1,35 kHz et 80 Hz + 1 kHz à niveaux modéré et chaud).
- Vérifie : THD et IMD < −50 dB aux niveaux modérés sur les trois versions, métriques finies et crêtes de sortie < 4,0 aux niveaux chauds.
- Résultat : **vert**. Valeurs clés : THD 440 Hz à 0,90 : V030 −69,33 dB, V031 −66,70 dB, V032 −54,90 dB ; IMD 1,00 + 1,35 kHz à 0,42 : V030 −70,61, V031 −67,37, V032 −45,06 dB.

## 3. Analyse des mesures

`python3 scripts/analysis_v032.py` → **OK** (code de sortie 0) :

- 144 lignes, 16 items, 0 écrêtage dur, crête ≤ 0,971, valeurs finies ;
- `wet_tex_min` ≥ 0,55, `wet_guard_min_db` ≥ −4,2 dB, `rest_lim_max_red_db` ≥ −8 dB ;
- crête pré-limiteur max et GR max V032 ≤ V031 ;
- `mode_differences_v032.csv` et `guard_summary_v032.csv` régénérés.

## 4. APK Release

- Commande : `./gradlew :app:assembleRelease --offline` → **BUILD SUCCESSFUL in 2m 04s**.
- Asset : `release_assets_v0.32/SonicSphere.apk` — **145 623 005 octets** (138,9 Mio), SHA-256 `c3ad5712bd31a2fb211f84795a082fac67b8bf2d7d3f92100602a3584d64d17c`.
- Sidecar : `SonicSphere.apk.sha256` — 82 octets, SHA-256 `1d7789fae33ac410a6ccb6d4c03c6f74f8e35051d4896a776fcd7d3e7ba56aaf`.
- `aapt2 dump badging` : `com.sonicsphere`, versionCode **39**, versionName **0.32.0-alpha01**, minSdk 29, targetSdk 35, compileSdk 35, `arm64-v8a`.
- `apksigner verify` : **Verifies**, schéma v2 `true` (v1/v3/v3.1/v4 `false`), DN `CN=Sonic Sphere, OU=Android Release, O=Sonic Sphere, C=FR`, empreinte certificat SHA-256 `0d06d943ca9a2075a5752382d4e36594ead65d6f583974f380d643f30d4a0df7` (même clé que v0.24–v0.31).
- DEX : 3 fichiers ; `classes2.dex` contient **90 occurrences `V032`** (0 dans `classes.dex` et `classes3.dex`), 80 occurrences `V031`.
- **Non installé, non lancé sur appareil.**

## 5. Performance (banc JVM, 144 rendus de 8 s)

| Configuration | V030 (× temps réel) | V031 | V032 | Pire item V032 |
|---|---|---|---|---|
| DIRECTOR | 22,3 | 23,4 | **20,6** | 11,2 |
| CINEMATIC | 26,3 | 24,8 | **21,1** | 11,5 |
| DREAMSCAPE | 29,3 | 27,0 | **24,4** | 15,1 |

Mémoire (`memory_v032.csv`) : tas JVM 93,1 → 30,4 Mo (delta −62,7 Mo après GC) pour 144 rendus — **pas** une mesure de RSS Android. Avant le découpage de `process()` en 4 méthodes chaudes, la chaîne V032 mesurait 4,6× temps réel (méthode interprétée par HotSpot car > 8 000 octets) ; le découpage n'a changé aucune sortie (0 différence hors colonnes de temps sur les 144 rendus, CSV de distorsion identique).

## 6. Non testé

Écoute humaine, Pixel 6a / Android 16, tests instrumentés, émulateur, UI, `lintDebug`, YouTube/Musicolet, morceaux commerciaux, recherche open source en ligne (indisponible le 30/12/2026). Voir [LIMITS_V032.md](LIMITS_V032.md).
