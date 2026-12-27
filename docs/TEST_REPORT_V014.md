# RAPPORT DE TEST (V0.14)

## Commandes exécutées

```
./gradlew testDebugUnitTest assembleDebug assembleRelease lintDebug
```

## Résultats

- Tests unitaires JVM : **431 tests, 0 échec, 0 ignoré** (52 suites ; +2 `V014SmartStabilityTest`).
- `assembleDebug` : BUILD SUCCESSFUL.
- `assembleRelease` : BUILD SUCCESSFUL.
- `lintDebug` : BUILD SUCCESSFUL (0 erreur).
- APK Release : `app/build/outputs/apk/release/app-release.apk`, 46 647 449 octets.
- SHA-256 : `28cf03cf678b173ad3369c7f7577be7521b0dadcc3f93ebbfa56d7591e14f74c`.

## Tests ajoutés / modifiés

- `V014SmartStabilityTest` (2 tests) : bascules de couches SMART Immersive (300 blocs, ~43 ms entre plans) → `swapFades = 0`, `limiterResets = 0`, aucun bloc silencieux, pas max échantillon < 0,06 FS ; le bypass conserve un fondu protégé.
- `V051RegressionTest.processingPathChangesAreFadedOnASmoothSignal` : 360 → 8D+widener passe de 0,07 FS à 0,01 FS.
- Les 429 tests antérieurs passent sans modification de leurs assertions.

## Non réalisé

- Tests sur appareil Pixel 6a / Android 16 : non réalisés (pas d'appareil).
- Tests instrumentés : non réalisés.
- Écoute réelle : non réalisée.
- Capture externe réelle YouTube/Musicolet : non réalisée.
- Entraînement IA musical : non réalisé.

Aucun résultat physique n'est inventé.
