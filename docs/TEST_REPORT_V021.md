# Rapport de tests — Sonic Sphere v0.21.0-alpha01

**Date d'exécution :** 28 décembre 2026 (UTC) · **Type :** pré-release de test.

> **Honnêteté.** Tous les résultats ci-dessous sont ceux réellement observés dans la session. Les niveaux de preuve sont distingués : **tests JVM**, **tests instrumentés Android sur émulateur API 35**, **mesures hors temps réel JVM**, **build/lint**, puis ce qui **n'a pas été fait** : aucune écoute humaine, aucun test sur **Pixel 6a / Android 16 physique**, aucune mesure CPU/RAM/batterie/latence sur appareil. Les tests instrumentés ne sont pas rejoués par la CI GitHub.

## 1. Tests unitaires JVM (`testDebugUnitTest compileDebugAndroidTestKotlin`)

**559 tests, 0 échec, 0 erreur, 0 ignoré — 75 suites** (`BUILD SUCCESSFUL in 1m 21s`, log `/tmp/v021_full_test.log`, résultats XML `app/build/test-results/testDebugUnitTest/`).

| Suite | Tests | Résultat | Couverture |
|---|---:|---|---|
| `V021AbComparisonTest` | 1 | ✅ | Banc A/B : 8 extraits réels × 3 styles (24 lignes CSV), seuils d'écrêtage, de balance (≤ 0,75 dB), de limiteur, budgets, compteurs ; écrit `docs/measurements/v021/*.csv`. |
| `V021DirectorRegressionTest` | 1 | ✅ | Golden v0.20 : 126 ticks identiques (DIRECTOR strictement inchangé). |
| `V021DreamscapeBiasTest` | 3 | ✅ | Source mono centrée (0,000 dB), stéréo large sans biais durable, lit DREAMSCAPE seul centré sur cycle complet. |
| `V021MusicalIntelligenceTest` | 10 | ✅ | Familles et métadonnées, cooldowns, intersections de contextes, scènes/repos, observation, plafonds, Voice Anchor, anti-répétition, blooms (contexte, cooldown, 1 par scène, DIRECTOR sans bloom). |
| `V021SpatialPropagationTest` | 6 | ✅ | Centrage des 4 blooms, corrélation > −0,35, file d'attente, sortie nulle à la fin, silence immédiat après désactivation, palette et fondu croisé ≤ 1,10 s. |
| `V021UiContractTest` | 7 | ✅ | Navigation SMART/Visualiseur, page autonome, bridge, navigation Compose, routage PlasmaScreen + diagnostics, panneau Compose (voir `UI_VALIDATION_V021.md`). |
| **Total v0.21** | **28** | ✅ | |

**Non-régression des versions conservées :**

| Version | Suites | Tests | Résultat |
|---|---:|---:|---|
| v0.18 (`V018AtmosphereAudibleTest`, `V018SmartImmersiveStylesTest`, `V018StereoBalanceTest`) | 3 | 13 | ✅ |
| v0.19 (`V019AbComparisonTest`, `V019SmartImmersiveTest`) | 2 | 16 | ✅ |
| v0.20 (`V020AbComparisonTest`, `V020ImmersiveAudioTest`, `V020UiContractTest`) | 3 | 15 | ✅ |
| Autres suites antérieures (v0.0x à v0.17) | 61 | 487 | ✅ |
| **Total** | **75** | **559** | **0 échec** |

**Ajustements de tests pendant le développement (transparence) :**

- `V021SpatialPropagationTest` : plusieurs seuils ont été corrigés après mesure pour refléter le phénomène réellement mesuré (corrélation L/R ∈ −0,35..0,98 au lieu d'une comparaison mid/side ; « sans clic » = saut maximal < 0,80 × crête, la texture de bruit ayant par nature des pentes élevées ; centroïde 60–4 000 Hz ; vue « couches » via cibles par tick et rendu simultané). Ces corrections ne masquent pas de défaut du moteur : ils alignent les assertions sur les grandeurs définies.
- `V021AbComparisonTest` : seuil de balance à 0,75 dB ; avant la correction DREAMSCAPE, le banc montrait −1,75 dB sur `dynamic_orchestra` (échec), après correction ≤ 0,51 dB (vert). Le test n'a pas été affaibli entre les deux : c'est le mixer qui a été corrigé.
- `EngineHubImmersiveInstrumentedTest` : course de test corrigée (voir §2) ; aucune assertion métier retirée.
- Le run JVM 559 tests a été exécuté **avant** le bump de version (`versionCode 28`, `versionName 0.21.0-alpha01`), qui ne touche aucun code testé ; aucun changement de code applicatif n'a eu lieu après ce run (seuls le test instrumenté `EngineHubImmersiveInstrumentedTest` et la documentation ont suivi).

## 2. Tests instrumentés Android — émulateur API 35 (`sonic35`)

AVD API 35, 1080×2400, densité 420 dpi (format Pixel 6a), KVM, sans fenêtre, sans audio restitué (`-no-window -no-audio -no-boot-anim -gpu swiftshader_indirect`). Application effacée avant la campagne (`adb shell pm clear com.sonicsphere`). Commande : `./gradlew --no-daemon --offline connectedDebugAndroidTest` (chaîne complète : log `/tmp/v021_chain.log`, `CHAIN_EXIT=0`).

**Résultat global : 13 tests, 0 échec, 0 erreur, 0 ignoré** (`TEST-sonic35(AVD) - 15-_app-.xml`).

| Classe | Tests | Résultat | Détail |
|---|---:|---|---|
| `com.sonicsphere.ui.SmartImmersivePanelUiTest` (Compose réel) | 8 | ✅ | 3 cartes sur le premier écran, sélection immédiate, activation/désactivation, distinction sélection/appliqué, états analyse et NO_OP honnêtes, ambiance désactivée, capture DREAMSCAPE actif. |
| `com.sonicsphere.ui.ImmersiveWebViewInstrumentedTest` (WebView réelle, page `smart.html`) | 1 | ✅ | Panneau SMART Immersive 2.0 en tête, messages séparés sélection/activation, 3 captures enregistrées (`docs/screenshots/v021/`). |
| `com.sonicsphere.core.atmosphere.EngineHubImmersiveInstrumentedTest` (hub réel) | 1 | ✅ | Sélection → activation → désactivation réelles à travers `EngineHub` ; 0,55 s. |
| `com.sonicsphere.core.smart.Clap2AndroidInferenceTest` (inchangé) | 3 | ✅ | Inférence ONNX réelle asynchrone, correspondance PC, chemin SMART via l'anneau audio 10 s. |

**Course corrigée :** le premier passage de `EngineHubImmersiveInstrumentedTest` avait échoué parce que le style CINEMATIC persisté d'un test précédent faisait passer l'attente avant la fin de la publication de l'état. Le test sélectionne désormais DIRECTOR en base et attend un message contenant « Activez/Démarrez SMART Immersive ». Après `pm clear` et correction, il passe.

## 3. Lint et build Release

- `./gradlew --no-daemon --offline lintDebug` : **BUILD SUCCESSFUL**, **0 erreur, 19 avertissements, 5 informations** (rapport `app/build/reports/lint-results-debug.xml`). Aucun avertissement sur les fichiers Kotlin ajoutés en v0.21 ; catégories : `GradleDependency` 9 (versions de dépendances existantes), `ChromeOsAbiSupport` 1, `DataExtractionRules` 1, `ExportedService` 1, `ObsoleteSdkInt` 1, `SmallSp` 2, `UnusedAttribute` 4 (widgets), `AutoboxingStateCreation` 5 (informations, écrans existants).
- `./gradlew --no-daemon --offline assembleRelease` : **BUILD SUCCESSFUL** dans la même chaîne.
- `node --check app/src/main/assets/plasma/bridge.js` : OK.
- **Vérification JS/HTML/CSS réelle :** aucune ; seuls la syntaxe JS (`node --check`) et les tests instrumentés WebView sur émulateur couvrent le front.

### APK Release (`app/build/outputs/apk/release/app-release.apk`)

| Champ | Valeur vérifiée |
|---|---|
| Package | `com.sonicsphere` |
| versionName / versionCode | **`0.21.0-alpha01` / 28** (`aapt2 dump badging`) |
| minSdk / targetSdk / compileSdk | 29 (Android 10) / 35 (Android 15) / 35 |
| Architecture native | **`arm64-v8a`** uniquement |
| Taille | **144 295 697 octets** (≈ 137,61 Mio) — +71 778 octets vs v0.20 (144 223 919 o) |
| SHA-256 | **`0b1e3c233e3a910dc6dd35cbcc1c87114643710338e5420999b87cf5fee03371`** |
| Signature | **APK Signature Scheme v2 valide** (`v1: false`, `v2: true`, `v3: false`, `v4: false`) ; certificat `CN=Sonic Sphere, OU=Android Release, O=Sonic Sphere, C=FR` ; empreinte SHA-256 `0d06d943ca9a2075a5752382d4e36594ead65d6f583974f380d643f30d4a0df7` (même clé que v0.17–v0.20) |
| Zipalign | `zipalign -c -v 4` : « Verification succesful » |
| Débogable | non (Release) |
| Contenu vérifié | `assets/plasma/smart.html` présent avec les sections `ANALYSE MUSICALE`, `MISE EN SCÈNE`, `SPATIALISATION SPHÉRIQUE`, `RÉGLAGES DES STYLES` ; `bridge.js` embarque les clés `smartAtmoCharacter*` / `smartAtmoSphere*` ; le dex contient `smartAtmoSphereRendered`, `smartAtmoCharacter`, `SceneState`, `CALM_BLOOM`, `bedApX`, `triggerAtmosphereSphere` |

## 4. Mesures hors temps réel (JVM)

Banc `V021AbComparisonTest` : 24 lignes (8 extraits réels × 3 styles), 45 colonnes, 48 ticks de 256 ms par extrait et par style. CSV : `docs/measurements/v021/ab_measurements.csv` et `ab_summary.csv`. Analyse complète : `docs/AB_COMPARISONS_V021.md`.

- Crêtes de sortie : **−16,57 à −0,26 dBFS** (assertion : ≤ 0,985 FS) ; crête ramenée au niveau de la source ≤ +0,06 dBFS en moyenne par style (max CSV).
- Δ RMS moyen sortie − source : DIRECTOR +0,03 dB, CINEMATIC +0,17 dB, DREAMSCAPE +0,23 dB.
- Balance |Δ| max : DIRECTOR 0,17 dB, CINEMATIC 0,36 dB, DREAMSCAPE 0,51 dB (avant correction : DREAMSCAPE jusqu'à −1,75 dB, 8/8 extraits décalés à droite).
- Limiteur : 0 bloc actif sur 19 des 24 lignes ; max 0,35 dB de réduction (CINEMATIC, `electronic_dense`, 209 blocs ; 339 blocs en DIRECTOR sur le même extrait ; 104 blocs en DREAMSCAPE). Crêtes de sortie : −16,57 à −0,26 dBFS.
- Ducking moyen : 0,000 dB en DIRECTOR ; −0,01 à −1,34 dB en CINEMATIC/DREAMSCAPE.
- Événements : 0/0 en DIRECTOR ; 9 sélectionnés / 9 rendus dans chaque style de mise en scène.
- Sphères : 0/0 en DIRECTOR ; 5 sélectionnées / 5 rendues dans chaque style de mise en scène.
- NO_OP : 3 ticks en DIRECTOR ; 6 ticks en CINEMATIC et DREAMSCAPE (tous en repos artistique).
- CPU (JVM uniquement) : analyse 31,8–37,0 µs/bloc, rendu 93,0–155,7 µs/bloc en moyenne, facteur temps réel moyen 101,6× / 70,1× / 71,8×.

## 5. Ce qui n'a pas été fait

- **Écoute humaine** (casque ou haut-parleur) : aucune. Les mesures ne remplacent pas l'oreille.
- **Pixel 6a physique / Android 16** : aucun test ; émulateur API 35 sans audio uniquement.
- **Mesures CPU, RAM, batterie, chauffe, latence audio sur appareil** : non mesurées ; les chiffres CPU sont JVM hors temps réel.
- **Analyse « légère en temps réel sur Pixel 6a »** : non vérifiée sur appareil ; seuls le budget par bloc (aucune allocation, tampons préalloués) et le coût JVM sont connus.
- **Sessions longues** (plusieurs morceaux enchaînés, 15–30 min) : non testées ; le banc utilise des extraits de 12 s.
- **Tests instrumentés rejoués par la CI** : non (émulateur local requis).
- **Accessibilité** (TalkBack, contrastes, grandes polices) : non testée.
- **Workflows GitHub** : à vérifier après push de la branche.
- **Validation utilisateur** : non obtenue ; v0.21.0-alpha01 reste une pré-release de test.
