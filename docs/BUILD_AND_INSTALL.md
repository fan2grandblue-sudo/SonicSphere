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

# 5. APK de release (signé si une clé est configurée, sinon non signé)
./gradlew assembleRelease
# → app/build/outputs/apk/release/app-release.apk (signé)
#   ou app-release-unsigned.apk (aucune clé configurée)

# 6. Tout enchaîner (tests, lint, debug, release)
./scripts/build_and_test.sh
```

Notes :

- `org.gradle.jvmargs=-Xmx1536m` et `kotlin.daemon.jvmargs=-Xmx1024m` : la compilation fonctionne avec ~4 Go de RAM.
- `lint` a `abortOnError = false` en alpha (les avertissements sont produits mais ne bloquent pas la génération de l'APK) ; la CI exécute quand même `lintDebug` et publie le rapport.
- `assembleRelease` produit un APK **non signé** (`app-release-unsigned.apk`) si aucune clé n'est configurée ; aucune clé de signature n'est versionnée. Avec une clé (voir §4), il produit `app-release.apk` **signé** (schéma APK v2).
- Aucune variante d'ABI : l'application est 100 % Kotlin/Java (aucun `.so`), donc un seul APK universel.
- R8/ProGuard n'est pas activé (`isMinifyEnabled = false`) : l'APK release v0.19.0-alpha01 fait **144 171 179 octets** (≈ 137,5 Mio, modèles IA embarqués inclus ; v0.18.0-alpha01 : 144 089 347 octets ; v0.8.0-alpha01 : 27 608 937 octets).

## 4. Signature de la release

### Fonctionnement

`app/build.gradle.kts` lit la configuration de signature depuis, par ordre de priorité :

1. `keystore.properties` à la racine du projet (fichier **ignoré par Git**) ;
2. les variables d'environnement `RELEASE_KEYSTORE_FILE`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`.

Si la clé et les trois autres valeurs sont présentes, `assembleRelease` signe l'APK (`app-release.apk`). Sinon il produit un APK non signé (`app-release-unsigned.apk`). Aucun mot de passe n'est écrit dans un fichier versionné.

Format de `keystore.properties` (permis 600 recommandé) :

```properties
storeFile=signing/sonicsphere-release.jks
storePassword=<mot de passe>
keyAlias=sonicsphere
keyPassword=<mot de passe>
```

### Clé utilisée pour la version 0.2.0-alpha01

- Un keystore PKCS12 a été généré localement : `signing/sonicsphere-release.jks` (alias `sonicsphere`, RSA 4096, validité 10 000 jours), avec `keystore.properties` à la racine. Les deux sont **hors du dépôt** (ignorés par `.gitignore`, non publiés).
- Certificat : `CN=Sonic Sphere, OU=Android Release, O=Sonic Sphere, C=FR` ; empreinte SHA-256 `0d06d943ca9a2075a5752382d4e36594ead65d6f583974f380d643f30d4a0df7`.
- **À faire par le mainteneur** : sauvegarder ces deux fichiers en lieu sûr (gestionnaire de mots de passe). Sans cette clé, les mises à jour ne peuvent pas s'installer par-dessus (il faut désinstaller puis réinstaller).

Pour créer une nouvelle clé soi-même (sans afficher le mot de passe) :

```bash
mkdir -p signing && chmod 700 signing
keytool -genkeypair -keystore signing/sonicsphere-release.jks -storetype PKCS12 \
  -alias sonicsphere -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Sonic Sphere, OU=Android Release, O=Sonic Sphere, C=FR"
# keytool demande le mot de passe ; recopiez-le dans keystore.properties (chmod 600).
```

### Signature automatisée (GitHub Actions)

Ajouter 4 secrets dans GitHub → Settings → Secrets and variables → Actions :

| Secret | Contenu |
|---|---|
| `RELEASE_KEYSTORE_BASE64` | `base64 -w0 signing/sonicsphere-release.jks` (sous Windows : `certutil -encode signing\sonicsphere-release.jks jks.b64`, retirer les deux premières et la dernière ligne) |
| `RELEASE_KEYSTORE_PASSWORD` | mot de passe du keystore |
| `RELEASE_KEY_ALIAS` | `sonicsphere` (ou votre alias) |
| `RELEASE_KEY_PASSWORD` | mot de passe de la clé (identique au keystore pour PKCS12) |

- `Android CI` : décode le keystore s'il existe, construit l'APK release signé, vérifie la présence de l'artefact ; sans secrets, il construit un APK release **non signé** clairement nommé `SonicSphere-unsigned-release.apk` (vérification de compilation uniquement).
- `Android Release` (`.github/workflows/android-release.yml`) : déclenché par un tag `v*` ou manuellement (`workflow_dispatch` avec le tag). Il exécute tests, lint et `assembleRelease` signé, vérifie la signature avec `apksigner`, puis crée ou met à jour la release GitHub avec `SonicSphere.apk` et `SonicSphere.apk.sha256`. Sans secrets configurés, le workflow s'arrête proprement avec une notice (aucune release non signée n'est publiée). Déclenché par le tag `v0.2.0-alpha01`, il s'est terminé avec succès en s'arrêtant à cette étape (notice) : **il n'a donc pas encore tourné en mode signé** (secrets absents dans l'environnement de développement).
- L'APK de la release `v0.2.0-alpha01` a été signé localement avec la clé décrite ci-dessus, puis joint à la release.

## 5. Installation sur un appareil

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

## 6. Dépannage

| Symptôme | Cause probable | Solution |
|---|---|---|
| `SDK location not found` | `ANDROID_HOME` et `local.properties` absents | définir l'un des deux |
| `Unsupported class file major version` | JDK ≠ 17 | installer JDK 17 et régler `JAVA_HOME` |
| `Failed to install ... build-tools;34.0.0` | téléchargement SDK | vérifier le réseau, relancer `sdkmanager` |
| Pas de son | volume multimédia à zéro, autre application prioritaire, piste audio indisponible | vérifier le volume, consulter l'écran Diagnostic (format de piste, route, blocs rendus) |
| L'overlay ne s'affiche pas | permission non accordée ou écran protégé (banque) | Réglages → autoriser « Afficher par-dessus », revenir à l'application |
| Capture externe silencieuse | application source non capturable (politique, usage non média, DRM) ou focus audio | tester avec un lecteur local ciblant l'API 29+ sans opt-out ; voir `docs/ANDROID_AUDIO_COMPATIBILITY.md` |
| `Signature verification failed` | ancienne version avec une autre clé | désinstaller puis réinstaller |

## 7. Intégration continue et publication

Le workflow `.github/workflows/android-ci.yml` exécute sur `ubuntu-latest` (push/pull_request sur `main`, `workflow_dispatch`) : JDK 17, SDK Android 35, `./gradlew testDebugUnitTest`, `lintDebug`, `assembleDebug`, `assembleRelease` (signé si les 4 secrets de signature sont présents, sinon non signé), liste des dépendances d'exécution pour revue de licences, et publication des rapports et des APK debug et release en artefacts (`sonic-sphere-debug-apk`, `sonic-sphere-release-apk`). Permissions : `contents: read`.

- Version `0.1.0-alpha01` : run [`51848391495`](https://github.com/fan2grandblue-sudo/SonicSphere/actions/runs/51848391495) **réussi** sur `main` (commit `bccc8df`) — 135 tests, 0 échec, lint 0 erreur, APK debug en artefact.
- Version `0.2.0-alpha01` : le workflow étendu (tests, lint, APK debug, APK release, artefacts) est exécuté sur `main` — run [`51856202874`](https://github.com/fan2grandblue-sudo/SonicSphere/actions/runs/51856202874) vert sur `5c793b3`, puis dernier run vert sur le commit de tête après les correctifs de la revue finale (onglet [Actions](https://github.com/fan2grandblue-sudo/SonicSphere/actions/workflows/android-ci.yml)).

Le workflow `.github/workflows/android-release.yml` prépare la publication automatique d'une release signée à partir d'un tag `v*` (voir §4). Pour publier une version depuis l'environnement de développement sans jeton Git dans le terminal, l'APK est signé localement, joint à la release créée via l'API GitHub, puis vérifié (téléchargement réel + SHA-256).

### 7.1 Synchronisation du README et des liens de téléchargement (règle permanente)

Règle permanente détaillée et checklist : [docs/RELEASE_MAINTENANCE.md](RELEASE_MAINTENANCE.md).
**Aucune release (alpha, bêta ou stable) n'est considérée comme correctement documentée tant que le README de `main` et tous les liens de téléchargement principaux ne correspondent pas à la dernière version effectivement publiée sur GitHub, avec un APK présent et vérifié.**

À chaque publication :

1. identifier la dernière release publiée sur GitHub (pré-release incluse, `draft=false`, tri par `published_at`) et vérifier ses assets `SonicSphere.apk` + `SonicSphere.apk.sha256` (SHA-256 du `.sha256` = `digest` GitHub = APK téléchargé) ;
2. mettre à jour le README : bloc entre `<!-- RELEASE-CURRENT-START -->` et `<!-- RELEASE-CURRENT-END -->` (version, date UTC, `versionCode`, lien APK, SHA-256, taille, release GitHub, notes), section « Installer sur Android », nouveautés, interface/UX, moteur audio/DSP, limites et fonctionnalités non vérifiées ;
3. mettre à jour les autres documents courants (`CHANGELOG.md`, `docs/SESSION_HANDOFF.md`, `docs/releases/<tag>.md`) sans modifier les liens historiques (`docs/releases/*`, anciennes sections « Nouveautés » / « Validation ») ;
4. publier les modifications documentaires sur la branche de release **et sur `main`** (sans fusionner le code si la branche n'est pas fusionnée) ;
5. vérifier avec `python3 scripts/check_readme_release.py --repo fan2grandblue-sudo/SonicSphere --download-apk` ou le workflow `.github/workflows/readme-release-check.yml` (`README Release Check`), puis relire le README distant sur `main`.

En cas d'échec ou d'APK absent : conserver le dernier lien fonctionnel, ne pas publier de lien cassé et signaler clairement le problème.
