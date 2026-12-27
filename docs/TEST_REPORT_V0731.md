# Rapport de tests — v0.7.3.1-alpha01

## Environnement

26 décembre 2026 (UTC), JDK 17, Android SDK/build-tools 35.0.0, Gradle hors ligne. Aucun appareil Pixel 6a, aucun émulateur, aucune sortie audio.

## Résultats

| Vérification | Commande | Résultat | Statut |
|---|---|---|---|
| Tests JVM complets | `./gradlew testDebugUnitTest lintDebug --offline` | **361 tests, 0 échec, 0 erreur, 0 ignoré** (352 V0.7.3 + 9 nouveaux `V0731StabilizationTest`) | VERIFIED (JVM) |
| Lint | idem `lintDebug` | **0 erreur, 14 avertissements** (inchangés V0.7.2/V0.7.3) | VERIFIED |
| Build Debug | `./gradlew assembleDebug assembleRelease --offline` | `app-debug.apk` 36 931 532 o | VERIFIED |
| Build Release | idem | `app-release.apk` 27 520 773 o, versionCode 13, versionName 0.7.3.1-alpha01 | VERIFIED |
| Signature | `apksigner verify --print-certs` | Signé localement, certificat CN=Sonic Sphere (SHA-256 `0d06d943…`), vérification réussie | VERIFIED |
| zipalign | `zipalign -c 4` | OK | VERIFIED |
| Tests instrumentés | — | Non exécutés (aucun émulateur/appareil) | NOT VERIFIED |
| Tests auditifs | — | Non exécutés | NOT VERIFIED |

## Nouveaux tests (`V0731StabilizationTest`, 9)

1. `captureStagesAreDistinct` : INACTIVE, SESSION_STARTED, PCM_RECEIVING, PCM_SILENT, DSP_PROCESSING, NO_AUDIO, ERROR, UNSUPPORTED ; silence consommé par le DSP = DSP_PROCESSING ; PCM arrêté = NO_AUDIO ; `isDspReallyActive` vrai seulement en DSP_PROCESSING.
2. `silentPcmIsNotIncompatible` : flux silencieux valide, libellé « Flux reçu — silence ».
3. `everyTickPathReturnsCoherentDecision` : analyse invalide initiale, première décision valide, voix stable, mode verrouillé, silence, reset ; décision retournée == `current()`, bornes, gel, ancre, cohérence.
4. `anchorReleasesAfterVoiceAndStaysOffForInstrumental`.
5. `anchorAttenuatesWidthAndDoesNotBlockEveryAdaptation` : largeur ≤ profondeur sous ancre, environnement non nul, couche `smart_dynamic_env` réellement produite par `AutomationStack.smartPlan`, absente si cibles nulles.
6. `smartDoesNotChangeProfileEveryTick` : alternance voix/batterie ~30 s → ≥ 1 changement et ≤ 8.
7. `mode360StaysSafeOnMonoStereoVoiceBassDenseAndDynamic` : mono, stéréo, voix, basses, dense à intensité 1,5 → crête ≤ 0,9701, centre préservé, audible.
8. `horizonDarkensHighsMoreThanBassAndStaysSubtle`.
9. `ambientKeepsCentreAndFocusPreservesCentralVoice`.

## Non-régression

Les 352 tests V0.7.3 restent verts : normalisation EBU R128, volume 0–150 %, limiteur, bypass bit-exact, MIX, SMART, 30 modes, `ModeDistinctnessTest`, `RealMusicDspTest` (7 morceaux), profils, persistance, visualisations (données), navigation/assets, lecteur interne, Auto EQ.

Les tests ont été exécutés avant la dernière modification de cadence des visualisations (`PlasmaScreen.kt` 66 → 33 ms, `bridge.js` horodatages) ; cette modification est couverte par la compilation Debug/Release et le lint, pas par un test JVM dédié (aucun test automate WebView).

## Non exécuté / limites

- Aucun test sur appareil : capture PCM réelle, lecture audio, latence, CPU, batterie, interruptions, rotation, Bluetooth.
- Aucun test comparatif d'écoute à volume perçu équivalent.
- Aucun test instrumenté.
