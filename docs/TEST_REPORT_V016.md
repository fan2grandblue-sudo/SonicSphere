# RAPPORT DE TESTS, BUILDS ET PERFORMANCES — V0.16.0-alpha01

Date : 2026-12-27. Version : `0.16.0-alpha01`, versionCode 23. Aucune release publiée.

## 1. Outils et configuration

| Élément | Valeur |
|---|---|
| JDK | 17 (`$HOME/tools/jdk17`) |
| Gradle | 8.7 (wrapper) ; AGP 8.6.1 ; Kotlin 2.0.21 |
| SDK | compileSdk 35, targetSdk 35, minSdk 29 ; build-tools 34.0.0 |
| Runtime IA | ONNX Runtime Android 1.32.0 (arm64-v8a en release ; + x86_64 en debug) ; TFLite 2.16.1 (YAMNet, inchangé) |
| Émulateur | AVD `sonic35`, Android 15 / API 35, x86_64 (`sdk_gphone64_x86_64`), KVM |
| Appareil physique | **aucun Pixel 6a / Android 16 disponible** |

### targetSdk 35 : pas de changement en v0.16

Le dépôt reste sur `targetSdk = 35` (Android 15). Android 16 (API 36) exécute les applications ciblant 35. Passer à 36 imposerait d'installer `platforms;android-36`, de retester les comportements imposés aux apps ciblant 36 (bord à bord, redimensionnement, retour prédictif, changements de politiques audio/notifications) et de vérifier chaque dépendance ; cette mise à niveau n'est pas nécessaire pour les fonctions v0.16 et n'a donc pas été faite dans cet environnement (SDK 35 installé). À planifier avec une validation Pixel 6a.

## 2. Tests JVM (PC) — tous exécutés

`./gradlew testDebugUnitTest` → **481 tests, 0 échec, 0 erreur, 0 ignoré** (60 suites), contre **446 tests / 0 échec** en v0.15 : **+35 tests**.

| Nouveau groupe | Tests | Contenu |
|---|---|---|
| Parité front-end + têtes (Kotlin vs références PyTorch) | 5 | front-end : écart max 0,121 dB / 0,111 dB, moyenne 0,00067 / 0,00084 dB, 85/46 échantillons > 0,05 dB sur 129 024 (tolérance 0,25 dB / 0,002 / 258) ; têtes : écart max 6e-7 (aléatoire), 4e-7 (embeddings PC) |
| `MusicAiAnalyzerTest` | 16 | cadence adaptative, cache, timeout, annulation, reprise après échec, hystérésis, confiance, silence, états explicites |
| `AtmosphereV016BridgeTest` | 7 | table 40 émotions → 7 atmosphères, bornes, cue sans modèle, montée/retrait, arrêt immédiat, abstention, styles, `appliedToAudio=false` |
| `V016SmartMusicAiTest` | 4 | intégration `SmartEngine`/`ArtisticDirector`, modulation bornée ±0,05, mode sans modèle |
| `V016SmartStabilityTest` | 3 | sauts extrêmes de paramètres (pas max 0,0341 FS), silence ↔ burst 0,94 FS, entrée écrêtée + impulsions (crête 0,97, 0 fini) |

Tous les tests existants (446) restent verts : aucune régression.

### Évaluation PC du corpus (60 extraits = 20 morceaux × 3 fenêtres de 10 s)

Corpus : 20 titres Kevin MacLeod (incompetech.com), CC BY 4.0, styles variés (classique, électronique, rock, funk, piano calme, orchestre, percussif…). Détail : `training/musicai_v016/artifacts/corpus_manifest_v016.json`, `corpus_results_v016.json`. Mesures PC (VM 4 cœurs, ORT CPU) — **pas des mesures Android** :

| Modèle | Chargement | Latence médiane | p95 | Max | Parité vs fp32 |
|---|---|---|---|---|---|
| fp32 (référence, non livré) | 0,38 s | 449,8 ms | 600,2 ms | 638,0 ms | — |
| fp16 (non livré) | 0,59 s | 496,7 ms | 698,7 ms | 786,4 ms | cos 1,0 ; MAE V/A 0,0003 |
| **int8 (livré)** | 0,30 s | **244,2 ms** | 309,1 ms | 432,2 ms | cos min 0,99391 / moyen 0,99728 ; MAE V/A 0,048 (max 0,193) ; MAE émotions 0,036 (max 0,592) |

RSS du processus PC : ~2,2–2,5 Go (inclut PyTorch/open_clip, non représentatif d'Android).

Cohérence sur le corpus (prédictions fp32 ; les sorties sont des prédictions de modèle, pas une vérité terrain) :
- Valence moyenne par morceau de −0,61 (Prelude and Action) à +0,84 (Carefree) ; arousal de 1,29 (Relaxing Piano) à 3,57 (Future Gladiator) → plage exploitée, exemples conformes à l'intuition (Carefree : Contentment, V +0,84 ; Relaxing Piano : Contemplation, A 1,29 ; Future Gladiator : Fear, V −0,53, A 3,57).
- Stabilité : top-1 humeur identique sur les 3 fenêtres pour 8/20 morceaux ; plage médiane intra-morceau : valence 0,206, arousal 0,167 ; 11/20 morceaux montrent au moins un changement inter-fenêtres ≥ 0,08 (ex. Hall of the Mountain King : arousal 1,19 de plage ; Cyborg Ninja : valence 1,01).
- Erreurs manifestes : « Fear » prédit sur des morceaux funk/percussifs (Bass Walker) ; aucune précision chiffrée possible sans labels de référence. Le corpus est une bibliothèque d'un seul auteur : non représentatif de la musique commerciale.

## 3. Tests instrumentés Android (émulateur API 35 x86_64)

`./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.sonicsphere.core.musicai.Clap2AndroidInferenceTest` → **BUILD SUCCESSFUL, 3 tests / 0 échec** (2e exécution : 36 s ; XML dans `docs/evidence/v016/clap2_android_instrumented_test.xml`, journal `clap2_android_inference_logcat.txt`).

| Mesure (deux exécutions) | Exécution 1 | Exécution 2 |
|---|---|---|
| Similarité cosinus embedding Android vs PC (`electronic`) | 0,99990 | 0,99990 |
| Norme embedding | 15,4656 | 15,4656 |
| Écart max têtes vs PC (`electronic` / `dynamic`) | 0,0315 / 0,0347 | 0,0315 / 0,0347 |
| Chargement + 2 passes (froid) | 2 410 ms | 2 253 ms |
| 5 passes chaudes `electronic` médiane (min–max) | 971 ms (884–1 599) | 1 157 ms (1 098–1 686) |
| 5 passes chaudes `dynamic` médiane (min–max) | 1 008 ms (849–1 789) | 1 354 ms (1 121–1 492) |
| RSS processus avant chargement | 353 472 Ko | 353 660 Ko |
| RSS après chargement du modèle | 538 976 Ko | 539 532 Ko |
| RSS après les passes | 466 156 Ko | 466 748 Ko |
| `MusicAiAnalyzer.submit` (non bloquant) | 0,245 ms | 0,427 ms |
| 1re analyse (V ; A ; latence) | 0,4896 ; 2,7327 ; 2 223 ms | 0,4896 ; 2,7327 ; 1 824 ms |
| 2e analyse (V ; A ; transition) | 0,3684 ; 2,3306 ; `true` (Δ 0,191) ; 1 443 ms | idem |

- RSS : la variation après chargement (+185 Mo) inclut le mmap du modèle (68 Mo), la session ORT et les bibliothèques natives ; l'émulateur x86_64 et l'instrumentation ne représentent pas le coût réel sur Pixel 6a. `VmRSS` compte les pages partagées. **RAM réelle ARM64 non mesurée.**
- `SmartEngine` : état `READY`, `emotion` V = 0,565 / A = 2,555, humeur Concentration (conf 0,584), plan d'ambiance en prévisualisation `air_sheen` niveau 0,0085, estimateur « Analyse hybride locale (CLAP2-M + emotion42 + DSP probabiliste) ». Le résultat V/A diffère de la référence 10 s car la fenêtre analysée est une boucle de 7,5 s du fichier `dynamic` (≠ extrait de référence) : l'inférence réagit bien au signal fourni.
- Runtime confirmé dans le journal : « ONNX Runtime 1.32.0 · 2 threads intra-op · modèle 68 Mo (mmap) ».

## 4. Tests sur appareil physique et tests d'écoute

- **Pixel 6a / Android 16 : aucun test exécuté** (appareil absent). Latence ARM64, RAM, énergie, underruns AudioTrack, chauffe : non mesurés.
- **Écoute réelle : aucune** (ni JVM, ni émulateur, ni appareil). Les protocoles d'écoute A/B sont dans `docs/SMART_STABILITY_V016.md` et `docs/EXTERNAL_CAPTURE_PROTOTYPE_V016.md`.

## 5. Builds, lint, APK

| Tâche | Résultat |
|---|---|
| `:app:testDebugUnitTest` | OK — 481 tests, 0 échec |
| `:app:assembleDebug` | OK — `app/build/outputs/apk/debug/app-debug.apk`, **201 883 697 o**, SHA-256 `d90dfbde3814fde8fe6ffceaddf0592dfd3efdaf3ac7732f0de931b21f4bb9f9` |
| `:app:assembleRelease` | OK — `app/build/outputs/apk/release/app-release.apk`, **144 072 963 o**, SHA-256 `0ee8652e25f8ddf9c6e7e6ebf7894200a9b80304f9104c5e3a14315f098d0ab5` |
| `:app:lintDebug` | OK — **0 erreur, 19 avertissements** (v0.15 : 15) : 9 GradleDependency, 4 UnusedAttribute, 2 SmallSp, 1 ObsoleteSdkInt, 1 ExportedService, 1 DataExtractionRules, 1 ChromeOsAbiSupport (copie : `docs/evidence/v016/lint-results-debug-v016.txt`) |
| `:capturelab:assembleDebug`, `:capturelab-source:assembleDebug` | OK — APK de laboratoire (≈2,4 Mo chacun), hors APK Sonic Sphere |

### APK Release v0.16 (test local, non publié)

- `aapt2` : `com.sonicsphere`, versionCode 23, versionName `0.16.0-alpha01`, minSdk 29, targetSdk 35, `native-code: 'arm64-v8a'`.
- Signé avec la clé de release locale (`keystore.properties`, certificat CN=Sonic Sphere, empreinte SHA-256 `0d06d943…a0df7`). **Ce n'est pas une release GitHub publiée.**
- Contenu notable : `assets/models/clap2m_audio_10s_int8.onnx` **68 614 608 o stocké non compressé** (mmap) ; `assets/models/emotion42_heads_int8.bin` 3 884 371 o (3 459 230 o compressé) ; `assets/models/NOTICE.txt` 1 003 o ; `lib/arm64-v8a/libonnxruntime.so` 36 307 784 o + `libonnxruntime4j_jni.so` 122 192 o ; `libtensorflowlite_jni.so` 3 401 672 o.
- `libonnxruntime.so` (arm64) : segments `LOAD` alignés sur `0x4000` (16 Ko) → compatible pages mémoire 16 Ko.
- **Augmentation de taille** : v0.15 = 46 663 833 o → v0.16 = 144 072 963 o, soit **+97 409 130 o (+208,7 %)**. Payload ajouté dans l'archive : modèles 72 073 838 o + ONNX Runtime arm64 36 430 098 o ≈ **108,5 Mo** ; la release v0.16 ne contient plus que `arm64-v8a` (suppression des bibliothèques natives 32 bits/x86, dont TFLite), ce qui explique un net inférieur d'environ 11 Mo au payload ajouté.
- Debug (non distribué) : 201 883 697 o, contient en plus `lib/x86_64/libonnxruntime.so` (44 970 184 o) et `libonnxruntime4j_jni.so` (109 432 o) pour l'émulateur.

## 6. Preuves archivées (`docs/evidence/v016/`)

- `clap2_android_inference_logcat.txt`, `clap2_android_instrumented_test.xml` (inférence Android réelle).
- `capturelab_report_main.json`, `capturelab_logcat_main.txt` (expérience de capture/remplacement).
- `capturelab_report_crash_recovery.json`, `capturelab_logcat_crash_recovery.txt` (restauration après crash).
- `lint-results-debug-v016.txt`.

## 7. Limites non vérifiées

- Aucun Pixel 6a / Android 16 physique ; aucune écoute réelle ; aucune mesure d'énergie, de chauffe ou d'underrun sur appareil.
- YouTube / Musicolet : non testés.
- `targetSdk` 35 conservé ; pas de test API 36.
- Le corpus PC est mono-auteur et sans vérité terrain ; aucune précision chiffrée revendiquée.
- L'APK release locale n'est pas publié ; `README.md` n'est pas modifié.
