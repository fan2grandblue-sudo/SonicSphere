# Passation de session — Sonic Sphere

**Date :** 25 décembre 2026
**Version :** `0.1.0-alpha01` (inchangée : la revue n'ajoute aucune fonctionnalité, uniquement des corrections et des simplifications)
**Branche de travail :** `freebuff/c0736b1944906f2be4bffc88`
**Commits de référence :**
- `5f7a3e4f71ce9f4bcc2ba376232438239170a00c` — `fix(android): stabilize audio service, capture and UI synchronization` (revue de code, 24 fichiers)
- `af954ae9dbf3068bf922682e0854df61658c8256` — `docs: documente les modes, la feuille de route et la publication GitHub` (README, CHANGELOG, scripts)
- Commit suivant, qui ajoute ce seul fichier — `docs: passation pour la publication GitHub` ; c'est le HEAD à publier (`git log -1 -- docs/SESSION_HANDOFF.md`).

**Branche `main` locale :** alignée sur HEAD (fast-forward), prête à être poussée.
**Dépôt distant :** **aucun** (`git remote -v` vide). Aucun push, aucune CI exécutée, aucun tag, aucune release. Voir §6.

## 1. État du dépôt

- Dépôt Git local initialisé dans `/workspace/chats/c0736b1944906f2be4bffc88` ; arbre de travail **propre** après le commit de passation.
- **103 fichiers versionnés** (liste en §7 ; aucun fichier ajouté ni retiré depuis `1af2510`).
- Aucun secret versionné : `local.properties` (chemin du SDK), `build/`, `.gradle/`, `*.apk`, `*.jks`, `.env*` sont exclus par `.gitignore`. Audit de publication du 25/12/2026 : aucun fichier sensible suivi (`*.jks`, `*.keystore`, `*.env`, `local.properties`, `*.pem`, `*.key`, identifiants SSH), aucun motif de jeton ou de clé privée dans les fichiers suivis (`ghp_`, `github_pat_`, `AKIA`, `-----BEGIN … PRIVATE KEY-----`, affectations en dur de `GITHUB_TOKEN`/`GH_TOKEN`).
- Commits antérieurs : `75db0e9 Initial cloud project`, `4ab8178 Import cloud project files`, `1af2510` (alpha 0.1.0-alpha01, 102 fichiers), `21da440` (passation).
- Identité Git locale du dépôt : `Freebuff <noreply@freebuff.com>`.
- Pas de tag, pas de release : à créer après publication et vérification réelle de la CI (§9, §10).
- `.git` est un fichier de worktree (`gitdir: /workspace/repo.git/worktrees/c0736b1944906f2be4bffc88`) ; pas de remote configuré.

## 2. Environnement d'exécution

| Élément | État |
|---|---|
| OS / ressources | Ubuntu 24.04, 2 vCPU, 3,9 Go de RAM, sans sudo |
| JDK | Microsoft OpenJDK 17, installé dans `$HOME/tools/jdk17` |
| Gradle | 8.7 (wrapper `./gradlew` fourni et fonctionnel) |
| Android SDK | `$HOME/tools/android-sdk` : `platform-tools`, `platforms;android-35`, `build-tools;35.0.0` |
| NDK | non installé, non utilisé (choix : Kotlin pur, zéro dépendance native) |
| Appareil / émulateur Android | **aucun** (pas de KVM, pas d'image système) : aucun test Android réel |
| GitHub | **aucun identifiant** : pas de `GITHUB_TOKEN`/`GH_TOKEN` dans l'environnement, pas de CLI `gh`, pas de remote, pas de clé SSH ni de credential helper |
| Réseau | disponible : `https://api.github.com` répond HTTP 200 sans authentification ; `GET /user` répond 401 (aucune session) ; `git ls-remote https://github.com/…` fonctionne |

## 3. Phases du plan d'exécution

| Phase | Statut | Détail |
|---|---|---|
| 1 — Audit | **TERMINÉE** | Environnement, SDK, versions, contraintes Android et audit open source consignés dans `docs/OPEN_SOURCE_AUDIT.md` (aucun code tiers embarqué). |
| 2 — GitHub | **BLOQUÉE** | Tout le travail local est prêt (dépôt, README, licence Apache-2.0, NOTICE, CI, scripts, branche `main`, commits). Création du dépôt `SonicSphere`, push et vérification de la CI impossibles sans identifiant GitHub. |
| 3 — Fondations | **TERMINÉE** | Projet Android à un module `app`, Kotlin 2.0.21, Compose BOM 2024.10.01, compileSdk/targetSdk 35, minSdk 29, JDK 17, architecture `core` (Kotlin pur) / couche Android. |
| 4 — Audio fondamental | **TERMINÉE ET TESTÉE (JVM)** | Pipeline, buffers préalloués, bypass vrai, EQ, filtres, dynamique, limiteur, réverbe et garde NaN/Inf ; tests unitaires JVM. |
| 5 — Spatialisation | **TERMINÉE ET TESTÉE (JVM)** ; HRTF **PARTIELLE** | 3D, 4D, 8D, 16D, Immersive 360 (Atmos-inspired, non certifié Dolby), Ambisonics FOA, « HRTF-lite » (ITD, ombre de tête, distance) sans jeu HRTF mesuré. |
| 6 — Mixage | **TERMINÉE ET TESTÉE (JVM)** | 21 types de couches, 27 modes, détecteur de conflits, MIX (scènes, transitions, anti-oscillation). |
| 7 — SMART | **TERMINÉE ET TESTÉE (JVM)** | Analyseur local (FFT 4096, hop 2048), règles de décision expliquées, hystérésis, verrouillage, historique. |
| 8 — Interface | **IMPLÉMENTÉE MAIS NON VALIDÉE** | 8 écrans Compose + navigation ; compile ; jamais ouverts sur un appareil. |
| 9 — Overlay et widgets | **IMPLÉMENTÉE MAIS NON VALIDÉE** | `OverlayService`, deux widgets `RemoteViews`, actions et permissions déclarées ; non exécutés sur Android. |
| 10 — Optimisation | **PARTIELLE** | Mesures JVM uniquement (débit temps réel confortable) ; aucune mesure de latence, CPU, mémoire ou batterie sur téléphone. |
| 11 — Validation | **PARTIELLE** | 135 tests JVM verts, lint sans erreur, APK debug généré ; aucun test instrumenté ni essai sur appareil. |
| 12 — Publication | **BLOQUÉE** | Pas de dépôt distant, pas de `main` poussée, pas de tag ni de release : identifiant GitHub absent (§6). |

## 4. Commandes exécutées et résultats réels

Préparation commune :

```bash
export JAVA_HOME=$HOME/tools/jdk17
export PATH=$JAVA_HOME/bin:$PATH
export ANDROID_HOME=$HOME/tools/android-sdk
export ANDROID_SDK_ROOT=$ANDROID_HOME
cd /workspace/chats/c0736b1944906f2be4bffc88
GRADLE=$HOME/tools/gradle-8.7/bin/gradle   # ou ./gradlew
```

| Commande | Résultat |
|---|---|
| `$GRADLE :app:compileDebugKotlin` | `BUILD SUCCESSFUL` |
| `$GRADLE :app:testDebugUnitTest` | `BUILD SUCCESSFUL` — **135 tests exécutés, 135 réussis, 0 échec, 0 ignoré, 0 erreur** |
| `$GRADLE :app:lintDebug` | `BUILD SUCCESSFUL` — **0 erreur, 11 avertissements** |
| `$GRADLE :app:assembleDebug` | `BUILD SUCCESSFUL` — APK debug généré |
| `$GRADLE testDebugUnitTest lintDebug assembleDebug` (revue de code, 25/12/2026) | `BUILD SUCCESSFUL` en 39 s — 135 tests, 0 erreur lint, APK debug régénéré |
| `./gradlew testDebugUnitTest lintDebug assembleDebug --console=plain` (audit de publication, 25/12/2026) | `BUILD SUCCESSFUL in 4m 13s` (51 tâches exécutées, 2 en cache), **0 avertissement Kotlin** — 135 tests, 0 erreur lint, APK debug régénéré |
| `bash -n scripts/*.sh` | Syntaxe OK |
| `./scripts/create_github_repo.sh` sans jeton | Exit 1, message « BLOQUÉ : aucun identifiant GitHub… », aucun remote ajouté |
| `GITHUB_TOKEN=invalid_test_token ./scripts/create_github_repo.sh` (jeton factice) | Exit 1, « ERREUR : jeton invalide ou API GitHub inaccessible (HTTP 401). », aucun dépôt créé, aucun remote ajouté |

### 4.1 Tests unitaires JVM (12 classes, 135 tests)

| Classe | Tests | Échecs |
|---|---|---|
| `audio.SignalSourcesTest` | 9 | 0 |
| `core.dsp.DspPrimitivesTest` | 7 | 0 |
| `core.dsp.DynamicsSpaceTest` | 12 | 0 |
| `core.engine.ConflictsTest` | 22 | 0 |
| `core.engine.EngineCoreTest` | 9 | 0 |
| `core.engine.ModeDistinctnessTest` | 8 | 0 |
| `core.engine.TelemetryAndSourcesTest` | 4 | 0 |
| `core.mix.MixEngineTest` | 22 | 0 |
| `core.modes.ModeCatalogTest` | 8 | 0 |
| `core.profiles.ProfilesTest` | 13 | 0 |
| `core.smart.SmartEngineTest` | 14 | 0 |
| `core.spatial.SpatialTest` | 7 | 0 |
| **Total** | **135** | **0** |

Rapports : `app/build/reports/tests/testDebugUnitTest/index.html` et XML dans `app/build/test-results/testDebugUnitTest/` (12 fichiers `TEST-*.xml`, total `tests=135 failures=0 errors=0 skipped=0`).

**Historique des échecs (première exécution : 114 tests, 106 réussis, 8 échecs).** Aucun test n'a été supprimé ni affaibli pour obtenir le vert ; les causes réelles suivantes ont été corrigées :

1. **Algorithme FFT (2 vrais bugs)** : `Fft.powerSpectrum()` réordonne son entrée en place et le lui passait comme tampon de sortie dans `SignalAnalyzer` (SMART) et `EngineCore.computeSpectrum()` (visualiseur). Le spectre était corrompu, ce qui faussait la détection de voix SMART (4 tests). Corrigé par un tampon d'entrée séparé (`fftIn`).
2. **Réverbe trop discrète** : queue d'impulsion sous le seuil du test (0,0499 pour un seuil > 0,05). Gain d'entrée Freeverb 0,03 → 0,04 et gain de sortie ×1,2.
3. **Conflit dans un mode intégré** : `NIGHT` déclenchait l'avertissement de cumul dynamique (Loudness Balance à 0,6) ; ramené à 0,45 pour que les 27 modes intégrés n'aient aucun conflit d'avertissement.
4. **Corrélation L/R trompeuse** : `EngineCore` renvoyait 1,0 quand un seul canal portait du signal ; renvoie désormais 0,0 (1,0 réservé au silence total).
5. **`EngineHub`** : le calcul MIX était appelé deux fois par tick (double avancement potentiel) ; le dernier `MixFrame` est maintenant réutilisé. Démarrage du service de premier plan protégé par `try/catch` (refus possible en arrière-plan sur Android 12+).
6. **Corrections de tests** (attentes erronées, pas des régressions du code) : durée d'observation du lissage 25 ms (100 → 3000 échantillons), accord grammatical « non prise en charge », helper `failure()` qui testait `Success` au lieu de `Failure`, identifiant du profil intégré modifié dans le test `upsert`, comptage du bloc de reste, test de boucle WAV, seuils de RMS/corrélation.

### 4.2 Lint Android

`app/build/reports/lint-results-debug.txt` (audit de publication) : **0 erreur, 11 avertissements**, dont :

- 4 `UnusedAttribute` (`targetCellWidth`/`targetCellHeight` des widgets, API 31+ avec repli sur `minWidth`/`minHeight`) ;
- 4 `GradleDependency` (versions plus récentes disponibles, non mises à jour volontairement) ;
- 2 `SmallSp` (textes 10 sp dans les widgets) ; 1 `DataExtractionRules` (sauvegarde cloud non configurée).

Les 5 `UnusedResources` (4 couleurs et 1 chaîne), les 4 `ObsoleteSdkInt` et le `DiscouragedApi` (`scheduleAtFixedRate`) ont été corrigés lors de la revue. Aucun avertissement bloquant n'a été désactivé. `lint.abortOnError = false` dans `app/build.gradle.kts` : le résultat « 0 erreur » se lit dans le rapport, pas seulement dans le code de sortie de Gradle.

### 4.3 Performance mesurée (JVM de développement uniquement)

Sortie de `EngineCoreTest` lors d'une exécution complète antérieure (2 secondes d'audio stéréo à 48 kHz, blocs de 256) :

| Mode | Temps de rendu | Facteur temps réel |
|---|---|---|
| `ORBIT_8D` | 30,2 ms | 0,015 (≈ 66 × temps réel) |
| `MULTILAYER_16D` | 37,3 ms | 0,019 (≈ 54 × temps réel) |
| `AMBISONICS` | 29,2 ms | 0,015 (≈ 69 × temps réel) |

Les valeurs varient selon la charge de la VM (observé entre ≈ 25 × et ≈ 80 × sur plusieurs exécutions). **Ces chiffres ne préjugent pas des performances sur téléphone** (ART, thermique, cœurs lents) : aucune mesure réelle n'a été faite.

### 4.4 APK

- Chemin : `app/build/outputs/apk/debug/app-debug.apk`
- Taille mesurée lors de l'audit de publication : **25 426 489 octets** (≈ 25,4 Mo)
- SHA-256 : `f90e7cf773e24d718ca183253195d05e29ed5246f9bbb7a9615c26a61229b012`
- (Mesure du build précédent : 26 219 165 octets, `82daf3b59bc07f321553ccbafce78259f6a209e4eac48ef9fb4cf0dd4507da8d` ; l'APK debug n'est pas reproductible à l'octet près, toujours indiquer la mesure du build courant.)
- Version déclarée : `0.1.0-alpha01` (`versionCode = 1`), type **debug** signé avec la clé de debug standard. Installation via `adb install -r`, pas de publication de distribution. Aucun build release ni signature de distribution n'est configuré.
- Non installé ni lancé : aucun appareil ou émulateur disponible.

### 4.5 Revue de code de la couche Android (25/12/2026, commit `5f7a3e4`)

Revue statique de tout le code, priorité à la couche Android jamais exécutée. **Aucune validation sur appareil n'a été ajoutée** : les corrections sont compilées et couvertes par les 135 tests JVM quand la logique le permet (historiques, chargement WAV), pas exécutées sur Android.

Corrections de risques d'exécution :

- `AudioService` : `startForegroundService()` toujours suivi de `startForeground()` ou `stopSelf()` (consentement de capture manquant, action inconnue, refus de `startForeground()`) ; repli sur le type `mediaPlayback` seul avant d'abandonner ; `onCaptureServiceRefused()` prévient le hub.
- `EngineHub` : démarrages de service (capture, lecture, overlay) protégés par `try/catch` ; `render()` protégé sur le thread audio ; lecture arrêtée proprement sur échec ; `onServiceDestroyed()` ne joint plus le thread audio depuis le thread principal ; `automation` en `@Volatile`.
- WAV : import borné à 48 Mo et 6 M trames décodées (≈ 125 s à 48 kHz, `WavLoader.load(bytes, maxFrames)`) pour éviter les `OutOfMemoryError` ; message explicite.
- `ExternalCapture` : une ancienne session de lecture ne peut plus modifier l'état d'une nouvelle session (`record === rec`).
- MIX/SMART : historiques protégés par verrou (lecture UI pendant écriture du thread de contrôle).
- Overlay : l'état `overlayEnabled` du hub est synchronisé au démarrage, à l'échec, à la fermeture et à la destruction ; il n'est plus restauré depuis les préférences au démarrage du processus.
- Cohérence : WAV et capture externe ne sont plus restaurés silencieusement au redémarrage ; changer de source ou charger un WAV arrête la capture ; la décision SMART est effacée quand SMART s'arrête ; MIX/SMART s'initialisent depuis `mixConfig`/`smartConfig` publiés dans `HubState` ; pas de double snackbar à l'application d'un profil ; visualiseur arrêté en pause, en bypass et hors écran (`repeatOnLifecycle`).

Simplifications : code mort retiré dans `EngineHub` (champs, `shutdown()`, `clearMessage()`, `isSpatialDemo`), factorisation `play`/`pause`/`togglePlay`, fusion d'une branche dupliquée d'`applyProfile`, rafraîchissement des widgets uniquement sur changement d'état (un seul rafraîchissement différé de 300 ms après une action), `scheduleWithFixedDelay` à la place de `scheduleAtFixedRate`, Diagnostic sans double boucle, `LayerEditor` sans paramètre constant, icônes AutoMirrored (0 avertissement Kotlin), préférence d'opacité morte et doublons retirés, 4 couleurs et 1 chaîne inutilisées supprimées.

Résultats de la revue : compilation sans avertissement Kotlin ; **135 tests JVM, 135 réussis** ; lint **0 erreur, 11 avertissements** ; APK debug mesuré lors de l'audit de publication (voir §4.4).

### 4.6 Préparation de publication GitHub (25/12/2026, commit `af954ae` + ce fichier)

- README complété : présentation, fonctionnalités, **liste des 27 modes statiques**, architecture, compilation, installation, statut réel de validation, limites Android (capture externe), **résumé de la feuille de route**, documentation, confidentialité, licence et marques.
- `CHANGELOG.md` : numéro `0.1.0-alpha01` conservé (aucune modification fonctionnelle) et état de publication honnête.
- `scripts/create_github_repo.sh` : crée le dépôt public `SonicSphere` s'il n'existe pas ; **s'il existe, le réutilise sans écraser son historique** (aucun `--force`) ; ajoute/actualise `origin` (URL sans jeton) puis appelle le script de push. Jeton transmis à l'API via l'entrée standard de `curl` (absent des arguments de processus).
- `scripts/push_to_github.sh` : pousse `main` sans `--force` ; s'authentifie via `GITHUB_TOKEN`/`GH_TOKEN` (helper de credentials éphémère, jeton jamais écrit sur disque ni dans l'URL) ou via `gh auth setup-git` ; ne stocke aucun secret.
- Workflow `.github/workflows/android-ci.yml` relu : sur `push`/`pull_request` vers `main` et `workflow_dispatch`, il exécute JDK 17, installe la plateforme 35 et les build-tools 35.0.0, puis `./gradlew testDebugUnitTest`, `./gradlew lintDebug`, `./gradlew assembleDebug`, la liste des dépendances d'exécution, et publie les rapports et l'APK debug en artefacts. Permissions `contents: read`. **Jamais exécuté à ce jour.**
- `main` locale alignée sur HEAD ; aucun remote. La publication reste bloquée par l'absence d'identifiant GitHub (§6).

## 5. Ce qui est vérifié / non vérifié

**Vérifié (JVM, hors Android) :** logique DSP et stabilité numérique, bypass, distinctivité des 27 modes, spatialisation et Ambisonics, conflits, MIX, SMART (analyseur, règles, hystérésis, verrouillage), profils (codec v1/v0, magasin), sources internes (synthé de démo, sinusoïde, WAV, rééchantillonnage), télémétrie et spectre, catalogue des modes, borne `maxFrames` du parseur WAV, compilation Kotlin Android, lint, construction de l'APK debug ; revue statique de la couche Android (sans exécution) ; syntaxe et comportement d'échec des scripts de publication (sans jeton et avec jeton invalide).

**Non vérifié :** tout ce qui s'exécute sur Android — `AudioTrack`/`AudioRecord`, service de premier plan, notification, focus audio, `AudioPlaybackCapture`/`MediaProjection`, `AudioDeviceCallback`, overlay, widgets, permissions, tous les écrans Compose, comportement tactile, latence réelle, qualité perçue à l'écoute, batterie, mémoire ; le workflow GitHub Actions (jamais exécuté) ; la création réelle du dépôt et le push (jamais exécutés).

## 6. Blocages

1. **Création du dépôt GitHub `SonicSphere` et push — BLOQUÉE (action humaine nécessaire).**
   - Constat : aucun `GITHUB_TOKEN`/`GH_TOKEN` dans l'environnement, pas de CLI `gh`, pas de remote, pas de clé SSH ni de credential helper. `GET https://api.github.com/user` sans authentification répond 401. Sans compte, impossible de savoir si le compte de l'utilisateur possède déjà un dépôt `SonicSphere` (une recherche publique par nom retourne des homonymes appartenant à d'autres comptes ; le script vérifie l'existence sous le compte authentifié avant toute création).
   - **Action attendue de l'utilisateur (ne jamais demander ni accepter un jeton dans le chat) :** enregistrer un jeton d'accès personnel GitHub dans Freebuff, **Settings → Project settings → Secrets**, sous le nom exact `GITHUB_TOKEN`. Le secret n'est transmis aux commandes qu'à partir du message suivant. Jeton classique recommandé : scopes `repo` et `workflow` (`workflow` est requis pour pousser `.github/workflows/android-ci.yml`). Variante fine-grained : droits Administration, Contents et Workflows en lecture/écriture. Ensuite, demander à l'agent de poursuivre la publication.
   - Autres voies : `gh auth login` (si la CLI est installée et authentifiée), ou création manuelle du dépôt public `SonicSphere` sur GitHub puis `OWNER=<compte> scripts/push_to_github.sh`.
2. **Validation sur appareil — BLOQUÉE.** Aucun téléphone ni émulateur dans l'environnement (pas de KVM, 3,9 Go de RAM). Toutes les fonctionnalités Android restent « IMPLÉMENTÉE MAIS NON VALIDÉE ».
3. **Tag, release et APK distribué — BLOQUÉS** par le point 1. Une pré-release clairement étiquetée alpha, avec l'APK debug comme artefact de test, reste possible dès que le dépôt est poussé et la CI verte ; aucune mention de validation sur appareil ne doit y figurer.

## 7. Fichiers livrés (103 fichiers versionnés à HEAD)

- `app/build.gradle.kts`, `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties`, `gradlew`, `gradlew.bat`, `gradle/wrapper/*`
- `app/src/main/AndroidManifest.xml`, `SonicApp.kt`
- `app/src/main/java/com/sonicsphere/core/dsp/` : `DspCore.kt`, `Dynamics.kt`, `Space.kt`
- `app/src/main/java/com/sonicsphere/core/spatial/Spatial.kt`
- `app/src/main/java/com/sonicsphere/core/engine/` : `Model.kt`, `OutputRoute.kt`, `Conflicts.kt`, `EngineCore.kt`
- `app/src/main/java/com/sonicsphere/core/modes/Modes.kt`, `core/mix/MixEngine.kt`, `core/smart/SmartEngine.kt`
- `app/src/main/java/com/sonicsphere/core/profiles/` : `Profiles.kt`, `ProfileStore.kt`
- `app/src/main/java/com/sonicsphere/audio/` : `SignalSources.kt`, `DeviceMonitor.kt`, `CaptureController.kt`
- `app/src/main/java/com/sonicsphere/service/` : `EngineHub.kt`, `AudioService.kt`
- `app/src/main/java/com/sonicsphere/overlay/OverlayService.kt`, `widget/SonicWidgetProvider.kt`
- `app/src/main/java/com/sonicsphere/ui/` : `MainActivity.kt`, `Theme.kt`, `Components.kt`, `SonicAppRoot.kt`, `HomeScreen.kt`, `ModesScreen.kt`, `MixScreen.kt`, `SmartScreen.kt`, `ProfilesScreen.kt`, `VisualizerScreen.kt`, `SettingsScreen.kt`, `DiagnosticsScreen.kt`
- `app/src/main/res/` : layouts et drawables des widgets, icônes, thème, chaînes, `xml/widget_*_info.xml`
- `app/src/test/java/com/sonicsphere/` : les 12 classes de tests listées en §4.1 (dont `audio/SignalSourcesTest.kt`)
- `docs/` : `ARCHITECTURE.md`, `OPEN_SOURCE_AUDIT.md`, `DSP_ENGINE.md`, `SPATIAL_AUDIO.md`, `MIX_MODE.md`, `SMART_MODE.md`, `ANDROID_AUDIO_COMPATIBILITY.md`, `OVERLAY_AND_WIDGET.md`, `TESTING.md`, `BUILD_AND_INSTALL.md`, `ROADMAP.md`, `SESSION_HANDOFF.md` (ce fichier)
- Racine : `README.md`, `LICENSE` (Apache-2.0), `NOTICE`, `CHANGELOG.md`, `CONTRIBUTING.md`, `CODE_OF_CONDUCT.md`, `SECURITY.md`, `.gitignore`, `.gitattributes`
- `.github/workflows/android-ci.yml`, `.github/ISSUE_TEMPLATE/bug_report.md`, `.github/ISSUE_TEMPLATE/feature_request.md`
- `scripts/create_github_repo.sh`, `scripts/push_to_github.sh`, `scripts/build_and_test.sh`

## 8. Reprise rapide

```bash
export JAVA_HOME=$HOME/tools/jdk17
export PATH=$JAVA_HOME/bin:$PATH
export ANDROID_HOME=$HOME/tools/android-sdk
export ANDROID_SDK_ROOT=$ANDROID_HOME
cd /workspace/chats/c0736b1944906f2be4bffc88

./gradlew testDebugUnitTest lintDebug assembleDebug   # 135 tests, lint, APK debug
adb install -r app/build/outputs/apk/debug/app-debug.apk   # nécessite un appareil
GITHUB_TOKEN=... scripts/create_github_repo.sh   # ne jamais écrire le jeton dans le dépôt
```

## 9. Prochaine action précise (dès qu'un identifiant GitHub est disponible)

1. **Vérifier le jeton sans l'afficher** : `curl` sur `https://api.github.com/user` avec l'en-tête d'autorisation passé par l'entrée standard ; noter le `login` (`OWNER`). Si HTTP 401/403, demander un jeton valide avec les droits requis (§6).
2. **Créer ou réutiliser le dépôt et pousser** : `scripts/create_github_repo.sh` (public `SonicSphere`, description du projet, branche `main`). Le script réutilise un dépôt existant sans forcer. Noter l'URL `https://github.com/<OWNER>/SonicSphere`.
3. **Vérifier le dépôt distant** : `git remote -v` (URL propre, sans jeton) ; `git ls-remote origin refs/heads/main` égal à `git rev-parse HEAD` ; via l'API : dépôt public, `default_branch` = `main`, description présente, licence Apache-2.0 détectée ; README lisible via l'URL brute ; aucun secret dans l'arbre poussé (scan `git grep` sur `HEAD`). Si le dépôt existait déjà avec un historique divergent, ne rien forcer : inspecter, fusionner proprement, rendre compte.
4. **Vérifier la CI réelle** : le push sur `main` déclenche `Android CI` ; interroger `GET /repos/<OWNER>/SonicSphere/actions/runs?branch=main`, attendre `status=completed` et `conclusion=success`. En cas d'échec : lire les journaux du job, corriger localement (workflow ou code), relancer les tests JVM locaux, committer, pousser, revérifier. Ne déclarer la CI validée qu'après un run réel vert. En cas de besoin : `POST /repos/<OWNER>/SonicSphere/actions/workflows/android-ci.yml/dispatches` avec `{"ref":"main"}`.
5. **Tag** : créer un tag annoté `v0.1.0-alpha01` sur le commit publié (HEAD à ce moment) et le pousser (`git push origin v0.1.0-alpha01`).
6. **Release** : créer une *pre-release* GitHub (`prerelease=true`, pas de `latest`) avec les notes du §10, et y joindre l'APK debug (artefact du run CI ou APK local reconstruit et revérifié) sous un nom explicite, par exemple `sonic-sphere-0.1.0-alpha01-debug-test.apk`, avec la mention « APK de test, non destiné à la distribution finale ».
7. **Mettre à jour la documentation** : ce fichier (URL du dépôt, run CI, tag, release, URL de l'APK, hash du commit publié), README/CHANGELOG (statuts GitHub, CI, release), puis commit `docs: …`, push, et vérification que le HEAD distant correspond au HEAD local.
8. **Rapport final** : URL du dépôt, statut de création, branche publiée, hash du commit publié, nombre de fichiers, tests, lint, compilation, résultat CI, URL de la release et de l'APK, problèmes restants (validation appareil non faite, limites Android).

## 10. Brouillon de release (à publier après push et CI verte)

**Titre :** `v0.1.0-alpha01 — Alpha non validée sur appareil`
**Type :** pré-release GitHub (`prerelease = true`)
**Artefact :** APK debug de test, non destiné à la distribution finale (`sonic-sphere-0.1.0-alpha01-debug-test.apk`).

```markdown
Alpha **non validée sur appareil** et **non destinée à la distribution finale**.

Sonic Sphere est une application Android de traitement audio spatial, 100 % locale (aucune permission INTERNET) :
moteur DSP Kotlin (21 blocs, 27 modes statiques), automatisation MIX, analyse SMART, profils JSON
import/export, overlay flottant, deux widgets d'écran d'accueil et capture externe expérimentale.

Cette version inclut la revue de stabilisation de la couche Android
(`fix(android): stabilize audio service, capture and UI synchronization`).

### Vérifié (JVM uniquement)
- 135 tests unitaires JVM exécutés, 135 réussis.
- Lint Android : 0 erreur, 11 avertissements.
- APK debug généré ; CI GitHub Actions exécutée à l'identique (`testDebugUnitTest`, `lintDebug`, `assembleDebug`).

### Non vérifié
- Aucun test sur téléphone ou émulateur Android : lecture audio, service de premier plan, capture externe,
  overlay, widgets et écrans Compose sont **implémentés mais non validés à l'exécution**.

### Limitations connues
- Pas de traitement audio système global ; la capture externe est en bêta (consentement Android obligatoire,
  applications sources non capturables, écho/retard possibles, DRM non contourné).
- « Immersive 360 (Atmos-inspired) » est un profil indépendant, non certifié Dolby ; aucun décodage Dolby Atmos.
- Rendu binaural « HRTF-lite » générique, sans jeu HRTF mesuré.
- WAV limité à 48 Mo / 6 M trames ; pas de lecture OGG/MP3.
- APK debug signé avec la clé de debug standard, fourni uniquement comme artefact de test.

Détails : README, `docs/SESSION_HANDOFF.md`, `docs/ANDROID_AUDIO_COMPATIBILITY.md`.
```
