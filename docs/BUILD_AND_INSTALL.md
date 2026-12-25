# Compilation et installation

## 1. Prérequis

| Outil | Version | Remarque |
|---|---|---|
| JDK | 17 (Temurin, Microsoft OpenJDK ou autre) | obligatoire pour AGP 8.6.1 et Kotlin 2.0.21 |
| Android SDK | plateforme **Android 35**, **build-tools 35.0.0**, `platform-tools` | `compileSdk = 35`, `targetSdk = 35`, `minSdk = 29` |
| Gradle | 8.7 | fourni via le wrapper (`./gradlew`) — aucune installation locale nécessaire |
| NDK / CMake | aucun | le projet n'utilise pas de code natif |

Le projet n'a été compilé qu'avec **OpenJDK 17** et le **Android SDK 35** dans un environnement Linux sans Android Studio. Android Studio (Ladybug ou plus récent) peut ouvrir le dossier tel quel.

## 2. Variables d'environnement

```bash
export JAVA_HOME=/chemin/vers/jdk-17
export PATH="$JAVA_HOME/bin:$PATH"
export ANDROID_HOME=/chemin/vers/android-sdk
export ANDROID_SDK_ROOT="$ANDROID_HOME"
```

Ou créez `local.properties` à la racine (fichier ignoré par Git) :

```properties
sdk.dir=/chemin/vers/android-sdk
```

Installation des paquets SDK sans Android Studio (outils en ligne de commande) :

```bash
sdkmanager --licenses
sdkmanager "platform-tools" "platforms;android-35" "build-tools;35.0.0"
```

## 3. Commandes

```bash
# 1. Vérifier le wrapper (télécharge Gradle 8.7 au premier appel)
./gradlew --version

# 2. Tests unitaires JVM
./gradlew testDebugUnitTest

# 3. Lint Android (rapport dans app/build/reports/lint-results-debug.html)
./gradlew lintDebug

# 4. APK de debug
./gradlew assembleDebug
# → app/build/outputs/apk/debug/app-debug.apk

# 5. Tout enchaîner
./scripts/build_and_test.sh
```

Notes :

- `org.gradle.jvmargs=-Xmx1536m` et `kotlin.daemon.jvmargs=-Xmx1024m` : la compilation fonctionne avec ~4 Go de RAM.
- `lint` a `abortOnError = false` en alpha (les avertissements sont produits mais ne bloquent pas la génération de l'APK) ; la CI exécute quand même `lintDebug` et publie le rapport.
- `assembleRelease` produit un APK **non signé** (`app-release-unsigned.apk`) : aucune clé de signature n'est versionnée. Pour une release, créez votre keystore localement (`keystore.properties` et `*.jks` sont ignorés par `.gitignore`).
- Aucune variante d'ABI : l'application est 100 % Kotlin/Java (aucun `.so`), donc un seul APK universel.

## 4. Installation sur un appareil

1. Activer les options de développeur et le débogage USB sur le téléphone (Android 10 ou plus récent).
2. Brancher, autoriser l'ordinateur, puis :

```bash
adb devices
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

3. Lancer « Sonic Sphere ». Au premier démarrage :
   - appuyer sur **Lecture** pour entendre le morceau de démonstration interne (aucune permission nécessaire) ;
   - autoriser les notifications si demandé (Android 13+) pour voir la notification du service ;
   - pour l'overlay : Réglages → « Activer l'overlay » → autoriser « Afficher par-dessus les autres applications » ;
   - pour un WAV : Réglages → Source → « Choisir un WAV » (stockage accessible via le sélecteur système, aucune permission de stockage requise) ;
   - pour la capture externe (bêta) : Réglages → Source → « Capture externe » → accorder `RECORD_AUDIO` → accepter le dialogue de consentement Android, puis lancer la lecture dans une autre application compatible.

Désinstallation : `adb uninstall com.sonicsphere` (ou via les réglages Android).

## 5. Dépannage

| Symptôme | Cause probable | Solution |
|---|---|---|
| `SDK location not found` | `ANDROID_HOME` et `local.properties` absents | définir l'un des deux |
| `Unsupported class file major version` | JDK ≠ 17 | installer JDK 17 et régler `JAVA_HOME` |
| `Failed to install ... build-tools;34.0.0` | téléchargement SDK | vérifier le réseau, relancer `sdkmanager` |
| Pas de son | volume multimédia à zéro, autre application prioritaire, piste audio indisponible | vérifier le volume, consulter l'écran Diagnostic (format de piste, route, blocs rendus) |
| L'overlay ne s'affiche pas | permission non accordée ou écran protégé (banque) | Réglages → autoriser « Afficher par-dessus », revenir à l'application |
| Capture externe silencieuse | application source non capturable (politique, usage non média, DRM) ou focus audio | tester avec un lecteur local ciblant l'API 29+ sans opt-out ; voir `docs/ANDROID_AUDIO_COMPATIBILITY.md` |
| `Signature verification failed` | ancienne version avec une autre clé | désinstaller puis réinstaller |

## 6. Intégration continue

Le workflow `.github/workflows/android-ci.yml` exécute sur `ubuntu-latest` : JDK 17, SDK Android 35, `./gradlew testDebugUnitTest lintDebug assembleDebug`, liste des dépendances d'exécution pour revue de licences, et publication de l'APK de debug en artefact. Permissions : `contents: read` uniquement, aucun secret.

**Le workflow est exécuté sur GitHub** : run [`51848391495`](https://github.com/fan2grandblue-sudo/SonicSphere/actions/runs/51848391495) **réussi** sur `main` (commit `bccc8df`) — 135 tests, 0 échec, lint 0 erreur, APK debug publié en artefact. Détails dans `docs/SESSION_HANDOFF.md`. Un premier essai avait échoué sur `android-actions/setup-android@v3` (acceptation des licences SDK) ; le workflow utilise désormais le `sdkmanager` préinstallé du runner `ubuntu-latest`.
