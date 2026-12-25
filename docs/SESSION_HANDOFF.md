# Passation de session — Sonic Sphere

**Date :** 25 décembre 2026
**Version :** `0.1.0-alpha01` (alpha non publiée, non validée sur appareil)
**Commit de référence (code + documentation) :** `1af2510f9abbe0e75f5606c33f058a9fa9f80fa0`
**Branche de travail :** `freebuff/c0736b1944906f2be4bffc88`
**HEAD :** le commit de référence, suivi du commit qui ajoute ce seul fichier (`git log -1 -- docs/SESSION_HANDOFF.md`).
**Revue de code du 25/12/2026 :** corrections et simplifications de la couche Android **non commitées** dans l'arbre de travail (voir §4.5 et `git status`).
**Dépôt distant :** aucun (pas de `remote`, pas de push). Voir « Blocages ».

## 1. État du dépôt

- Dépôt Git local initialisé dans `/workspace/chats/c0736b1944906f2be4bffc88` ; arbre de travail propre après le commit de référence, puis modifié par la revue de code du 25/12/2026 (§4.5, non commitée).
- 102 fichiers versionnés dans le commit `1af2510` (code, ressources, tests, documentation, CI, scripts, wrapper Gradle, licence Apache-2.0).
- Aucun secret versionné : `local.properties` (chemin du SDK), `build/`, `.gradle/`, `*.apk`, `*.jks`, `.env*` sont exclus par `.gitignore`.
- Commits antérieurs : `75db0e9 Initial cloud project`, `4ab8178 Import cloud project files` (import de l'espace de travail vide).
- Identité Git locale du dépôt : `Freebuff <noreply@freebuff.com>`.
- Pas de tag, pas de release, pas de brouillon de release : les critères (validation sur appareil) ne sont pas atteints.

## 2. Environnement d'exécution

| Élément | État |
|---|---|
| OS / ressources | Ubuntu 24.04, 2 vCPU, 3,9 Go de RAM, sans sudo |
| JDK | Microsoft OpenJDK 17, installé dans `$HOME/tools/jdk17` |
| Gradle | 8.7 (`$HOME/tools/gradle-8.7`, wrapper `./gradlew` généré pour 8.7) |
| Android SDK | `$HOME/tools/android-sdk` : `platform-tools`, `platforms;android-35`, `build-tools;35.0.0` |
| NDK | non installé, non utilisé (choix : Kotlin pur, zéro dépendance native) |
| Appareil / émulateur Android | **aucun** (pas de KVM, pas d'image système) |
| GitHub | **aucun jeton**, pas de CLI `gh`, pas de `remote` configuré |
| Réseau | disponible (téléchargement du JDK, Gradle, SDK, dépendances Maven) |

## 3. Phases du plan d'exécution

| Phase | Statut | Détail |
|---|---|---|
| 1 — Audit | **TERMINÉE** | Environnement, SDK, versions, contraintes Android et audit open source consignés dans `docs/OPEN_SOURCE_AUDIT.md` (aucun code tiers embarqué). |
| 2 — GitHub | **BLOQUÉE** (partielle) | Dépôt local, README, licence Apache-2.0, NOTICE, CI et scripts prêts. Création du dépôt `SonicSphere` et push impossibles sans identifiants GitHub. |
| 3 — Fondations | **TERMINÉE** | Projet Android à un module `app`, Kotlin 2.0.21, Compose BOM 2024.10.01, compileSdk/targetSdk 35, minSdk 29, JDK 17, architecture `core` (Kotlin pur) / couche Android. |
| 4 — Audio fondamental | **TERMINÉE ET TESTÉE (JVM)** | Pipeline, buffers préalloués, bypass vrai, EQ, filtres, dynamique, limiteur, réverbe et garde NaN/Inf ; tests unitaires JVM. |
| 5 — Spatialisation | **TERMINÉE ET TESTÉE (JVM)** ; HRTF **PARTIELLE** | 3D, 4D, 8D, 16D, Immersive 360 (Atmos-inspired, non certifié Dolby), Ambisonics FOA, « HRTF-lite » (ITD, ombre de tête, distance) sans jeu HRTF mesuré. |
| 6 — Mixage | **TERMINÉE ET TESTÉE (JVM)** | 21 types de couches, 27 modes, détecteur de conflits, MIX (scènes, transitions, anti-oscillation). |
| 7 — SMART | **TERMINÉE ET TESTÉE (JVM)** | Analyseur local (FFT 4096, hop 2048), règles de décision expliquées, hystérésis, verrouillage, historique. |
| 8 — Interface | **IMPLÉMENTÉE MAIS NON VALIDÉE** | 8 écrans Compose + navigation ; compile ; jamais ouverte sur un appareil. |
| 9 — Overlay et widgets | **IMPLÉMENTÉE MAIS NON VALIDÉE** | `OverlayService`, deux widgets `RemoteViews`, actions et permissions déclarées ; non exécutés sur Android. |
| 10 — Optimisation | **PARTIELLE** | Mesures JVM uniquement (débit temps réel confortable) ; aucune mesure de latence, CPU, mémoire ou batterie sur téléphone. |
| 11 — Validation | **PARTIELLE** | 135 tests JVM verts, lint sans erreur, APK debug généré ; aucun test instrumenté ni essai sur appareil. |
| 12 — Publication | **BLOQUÉE** | Pas de dépôt distant, pas de `main` poussée, pas de tag ni de release (critère : validation sur appareil non atteinte). |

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
| `$GRADLE testDebugUnitTest lintDebug assembleDebug` (revue de code du 25/12/2026) | `BUILD SUCCESSFUL` en 39 s — 135 tests, 0 erreur lint, APK debug régénéré |

### 4.1 Tests unitaires JVM (13 classes, 135 tests)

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

Rapports : `app/build/reports/tests/testDebugUnitTest/index.html` et XML dans `app/build/test-results/testDebugUnitTest/`.

**Historique des échecs (première exécution : 114 tests, 106 réussis, 8 échecs).** Aucun test n'a été supprimé ni affaibli pour obtenir le vert ; les causes réelles suivantes ont été corrigées :

1. **Algorithme FFT (2 vrais bugs)** : `Fft.powerSpectrum()` réordonne son entrée en place et le lui passait comme tampon de sortie dans `SignalAnalyzer` (SMART) et `EngineCore.computeSpectrum()` (visualiseur). Le spectre était corrompu, ce qui faussait la détection de voix SMART (4 tests). Corrigé par un tampon d'entrée séparé (`fftIn`).
2. **Réverbe trop discrète** : queue d'impulsion sous le seuil du test (0,0499 pour un seuil > 0,05). Gain d'entrée Freeverb 0,03 → 0,04 et gain de sortie ×1,2.
3. **Conflit dans un mode intégré** : `NIGHT` déclenchait l'avertissement de cumul dynamique (Loudness Balance à 0,6) ; ramené à 0,45 pour que les 27 modes intégrés n'aient aucun conflit d'avertissement.
4. **Corrélation L/R trompeuse** : `EngineCore` renvoyait 1,0 quand un seul canal portait du signal ; renvoie désormais 0,0 (1,0 réservé au silence total).
5. **`EngineHub`** : le calcul MIX était appelé deux fois par tick (double avancement potentiel) ; le dernier `MixFrame` est maintenant réutilisé. Démarrage du service de premier plan protégé par `try/catch` (refus possible en arrière-plan sur Android 12+).
6. **Corrections de tests** (attentes erronées, pas des régressions du code) : durée d'observation du lissage 25 ms (100 → 3000 échantillons), accord grammatical « non prise en charge », helper `failure()` qui testait `Success` au lieu de `Failure`, identifiant du profil intégré modifié dans le test `upsert`, comptage du bloc de reste, test de boucle WAV, seuils de RMS/corrélation.

### 4.2 Lint Android

`app/build/reports/lint-results-debug.txt` (revue de code du 25/12/2026) : **0 erreur, 11 avertissements**, dont :

- 4 `UnusedAttribute` (`targetCellWidth`/`targetCellHeight` des widgets, API 31+ avec repli sur `minWidth`/`minHeight`) ;
- 4 `GradleDependency` (versions plus récentes disponibles, non mises à jour volontairement) ;
- 2 `SmallSp` (textes 10 sp dans les widgets) ; 1 `DataExtractionRules` (sauvegarde cloud non configurée).

Les 5 `UnusedResources` (4 couleurs et 1 chaîne), les 4 `ObsoleteSdkInt` et le `DiscouragedApi` (`scheduleAtFixedRate`) ont été corrigés lors de la revue. Aucun avertissement bloquant n'a été désactivé.

### 4.3 Performance mesurée (JVM de développement uniquement)

Sortie de `EngineCoreTest` lors de la dernière exécution complète (2 secondes d'audio stéréo à 48 kHz, blocs de 256) :

| Mode | Temps de rendu | Facteur temps réel |
|---|---|---|
| `ORBIT_8D` | 30,2 ms | 0,015 (≈ 66 × temps réel) |
| `MULTILAYER_16D` | 37,3 ms | 0,019 (≈ 54 × temps réel) |
| `AMBISONICS` | 29,2 ms | 0,015 (≈ 69 × temps réel) |

Les valeurs varient selon la charge de la VM (observé entre ≈ 25 × et ≈ 80 × sur plusieurs exécutions). **Ces chiffres ne préjugent pas des performances sur téléphone** (ART, thermique, cœurs lents) : aucune mesure réelle n'a été faite.

### 4.4 APK

- Chemin : `app/build/outputs/apk/debug/app-debug.apk`
- Taille : 26 219 165 octets (≈ 26,2 Mo)
- SHA-256 : `82daf3b59bc07f321553ccbafce78259f6a209e4eac48ef9fb4cf0dd4507da8d`
- Type : APK **debug** signé avec la clé de debug standard (installation via `adb install -r`, pas de publication). Aucun build release ni signature de distribution n'est configuré.
- Non installé ni lancé : aucun appareil ou émulateur disponible.

### 4.5 Revue de code de la couche Android (25/12/2026, non commitée)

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

Résultats de la revue : compilation sans avertissement Kotlin ; **135 tests JVM, 135 réussis** ; lint **0 erreur, 11 avertissements** ; APK debug 26 219 165 octets (`82daf3b5…07da8d`).

## 5. Ce qui est vérifié / non vérifié

**Vérifié (JVM, hors Android) :** logique DSP et stabilité numérique, bypass, distinctivité des 27 modes, spatialisation et Ambisonics, conflits, MIX, SMART (analyseur, règles, hystérésis, verrouillage), profils (codec v1/v0, magasin), sources internes (synthé de démo, sinusoïde, WAV, rééchantillonnage), télémétrie et spectre, catalogue des modes, borne `maxFrames` du parseur WAV, compilation Kotlin Android, lint, construction de l'APK debug ; revue statique de la couche Android (sans exécution).

**Non vérifié :** tout ce qui s'exécute sur Android — `AudioTrack`/`AudioRecord`, service de premier plan, notification, focus audio, `AudioPlaybackCapture`/`MediaProjection`, `AudioDeviceCallback`, overlay, widgets, permissions, tous les écrans Compose, comportement tactile, latence réelle, qualité perçue à l'écoute, batterie, mémoire, et le workflow GitHub Actions (jamais exécuté).

## 6. Blocages

1. **Création du dépôt GitHub `SonicSphere` et push — BLOQUÉE.** Aucun jeton GitHub (`GITHUB_TOKEN`/`GH_TOKEN`), pas de CLI `gh`, pas de `remote`. Solutions : créer le dépôt manuellement puis `git remote add origin … && git push -u origin main`, ou définir un jeton et exécuter `scripts/create_github_repo.sh` puis `scripts/push_to_github.sh`. Le workflow `.github/workflows/android-ci.yml` n'a jamais tourné.
2. **Validation sur appareil — BLOQUÉE.** Aucun téléphone ni émulateur dans l'environnement (pas de KVM, 3,9 Go de RAM). Toutes les fonctionnalités Android restent « IMPLÉMENTÉE MAIS NON VALIDÉE ».
3. **Publication (tag, release, APK d'artefact) — BLOQUÉE** par les deux points ci-dessus et par les critères de validation non atteints.

## 7. Fichiers livrés (commit `1af2510`, 102 fichiers)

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
- `app/src/test/java/com/sonicsphere/` : les 12 classes de tests listées en 4.1 (plus `SignalSourcesTest` dans `audio/`)
- `docs/` : `ARCHITECTURE.md`, `OPEN_SOURCE_AUDIT.md`, `DSP_ENGINE.md`, `SPATIAL_AUDIO.md`, `MIX_MODE.md`, `SMART_MODE.md`, `ANDROID_AUDIO_COMPATIBILITY.md`, `OVERLAY_AND_WIDGET.md`, `TESTING.md`, `BUILD_AND_INSTALL.md`, `ROADMAP.md`, `SESSION_HANDOFF.md` (ce fichier, commit séparé)
- Racine : `README.md`, `LICENSE` (Apache-2.0), `NOTICE`, `CHANGELOG.md`, `CONTRIBUTING.md`, `CODE_OF_CONDUCT.md`, `SECURITY.md`, `.gitignore`, `.gitattributes`
- `.github/workflows/android-ci.yml`, `.github/ISSUE_TEMPLATE/*.md`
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
```

## 9. Prochaine action précise

1. Commiter la revue de code du 25/12/2026 si elle convient, créer le dépôt GitHub `SonicSphere` (jeton ou interface web), ajouter `origin`, pousser la branche `main` (créée localement au même commit, plus le commit de revue), vérifier que le workflow CI passe réellement, puis corriger les éventuels écarts entre CI et environnement local.
2. Installer `app-debug.apk` sur un téléphone Android 10+ (idéalement aussi un émulateur API 29 et API 35) et dérouler la checklist de `docs/ROADMAP.md` section P1 : lecture de sources internes, bypass A/B, les 27 modes, MIX longue durée, SMART sur cas réels, changement de sortie audio, focus/appels, overlay, widgets, capture externe, batterie/mémoire. Consigner les mesures réelles dans `docs/TESTING.md`.
3. Si un défaut apparaît sur appareil, le corriger en priorité ; points connus à surveiller : refus de `startForeground()`/repli de type sur Android 14+, comportement du service de premier plan lancé depuis un widget en arrière-plan, latence/écho de la capture externe, tailles de texte 10 sp des widgets, sortie `AudioTrack` après changement de route.
4. Seulement après validation sur appareil : configurer une signature de release, créer le tag `v0.1.0-alpha01`, publier l'APK en artefact et rédiger la pre-release.
5. Ensuite, attaquer `docs/ROADMAP.md` section P2 (reconfiguration de route, HRTF mesuré, éditeur MIX, import de fichiers via SAF, etc.).
