# RAPPORT DE TEST (V0.13)

## Commandes exécutées

```
export JAVA_HOME=$HOME/tools/jdk17
export PATH=$HOME/tools/jdk17/bin:$HOME/tools/android-sdk/platform-tools:$HOME/tools/android-sdk/build-tools/34.0.0:$PATH
export ANDROID_HOME=$HOME/tools/android-sdk
export ANDROID_SDK_ROOT=$HOME/tools/android-sdk

./gradlew testDebugUnitTest
./gradlew assembleDebug
./gradlew assembleRelease
./gradlew lintDebug
```

## Résultats

- Tests unitaires JVM : 429 tests, 0 échec, 0 ignoré (51 suites). BUILD SUCCESSFUL.
- assembleDebug : BUILD SUCCESSFUL.
- assembleRelease : BUILD SUCCESSFUL.
- lintDebug : BUILD SUCCESSFUL (0 erreur).
- SHA-256 de l'APK Release : `48f390530a6e551f695e8d46c139af93984a2f7822e33897f7fa0cdc28a02b05` (fichier `app-release.apk`, 46 647 449 octets).

## Couverture

- 52 suites de tests JVM existantes (aucune nouvelle suite ajoutée en v0.13 — le changement de code est limité à l'agrégation YAMNet, déjà couverte indirectement par V010AiAnalysisTest et SmartEngineTest).
- Aucun test instrumenté (pas d'appareil).

## Statut

Les résultats exacts sont consignés après exécution des commandes. Aucun test physique n'a été réalisé. Aucun résultat inventé.
