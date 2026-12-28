# Rapport de tests — Sonic Sphere v0.20.0-alpha01

**Date d'exécution :** 28 décembre 2026 (UTC) · **Branche :** `v0.20.0-alpha01` (depuis `origin/main` `bfe0731`) · **Type :** pré-release de test.

> **Honnêteté.** Tous les résultats ci-dessous sont ceux réellement observés dans la session : tests JVM, lint, build Release signé local, tests instrumentés sur **émulateur API 35**, banc A/B hors temps réel. **Aucun Pixel 6a / Android 16 physique, aucune écoute humaine, aucune mesure CPU/RAM/batterie réelle.** Les tests instrumentés ne sont pas rejoués par la CI GitHub.

## 1. Tests unitaires JVM (`testDebugUnitTest`)

**531 tests, 0 échec, 0 erreur** — commande : `./gradlew --no-daemon --offline testDebugUnitTest`.

| Ajout / évolution v0.20 | Tests | Résultat |
|---|---:|---|
| `V020ImmersiveAudioTest` — non-tonalité des 12 textures et 7 nouveaux événements, ducking borné, limiteur, désactivation sans clic, DIRECTOR no-op, largeur CINEMATIC ≤ +5 %, DREAMSCAPE plein cycle < 0,05 dB, diagnostics hors temps réel | 7 | ✅ |
| `V020UiContractTest` — descriptions imposées, ordre de déclaration JS, clic `smartImmersive`, séparation sélection/activation/appliqué, bannière NO_OP/analyse, libellés de transition | 7 | ✅ |
| `V020AbComparisonTest` — banc 5 extraits × (SOURCE + 3 styles), 20 lignes CSV, télémétrie réelle | 1 | ✅ |
| `V019SmartImmersiveTest` (15 tests v0.19 conservés, contrat UI adapté à la nouvelle structure) | 15 | ✅ |
| Suite v0.18 / antérieure (dont `V018SmartImmersiveStylesTest`) | 501 | ✅ |

**Point de régression corrigé :** `V018SmartImmersiveStylesTest.threeStylesProduceThreeDistinctAudibleBedsWithoutClipping` échouait après le nouveau gain staging (DREAMSCAPE −37,75 dB < CINEMATIC −38,08 dB, écart < 0,5 dB) parce que l'appel legacy sans style recevait le même plafond RMS et un headroom qui égalisait les deux lits. Correction dans `EngineCore.kt` (sans modifier le test ni affaiblir l'assertion) : pour les appelants sans style, plafond RMS relatif dérivé du plafond de lit (`0,23 + bedCap`, borné 0,30–0,55) et ducking générique borné à 1,2 dB. Résultat : DIRECTOR −35,5 dB < CINEMATIC −23,1 dB < DREAMSCAPE −22,0 dB, test vert. Les styles réels de l'application gardent leurs propres plafonds (0,35 / 0,45 / 0,50).

## 2. Tests instrumentés Android (émulateur API 35 `sonic35`)

AVD : API 35, 1080×2400, densité 420 dpi (format Pixel 6a), KVM, sans audio restitué. APK debug + androidTest installés par `adb install -r -t`.

| Classe | Tests | Résultat | Log |
|---|---:|---|---|
| `com.sonicsphere.ui.SmartImmersivePanelUiTest` (Compose réel) | 8 | ✅ `OK (8 tests)` | `/tmp/compose_ui_test.log` |
| `com.sonicsphere.ui.ImmersiveWebViewInstrumentedTest` (WebView réelle) | 1 | ✅ `OK (1 test)` | `/tmp/webview_test.log` |
| `com.sonicsphere.core.atmosphere.EngineHubImmersiveInstrumentedTest` (hub réel) | 1 | ✅ `OK (1 test)` | `/tmp/hub_test.log` |

Détail des vérifications et captures : `docs/UI_VALIDATION_V020.md`. Les tests instrumentés ont été exécutés **après** les correctifs UI/bridge ; les derniers ajustements audio (gain staging/repli legacy) ne touchent pas l'UI ni le hub. L'APK debug n'a pas été réinstallé après ces derniers ajustements audio : aucune conclusion d'écoute n'en est tirée, et les tests instrumentés restent valables pour le contrat UI.

## 3. Lint et build Release

- `./gradlew --no-daemon --offline lintDebug` : **BUILD SUCCESSFUL**, **0 erreur, 19 avertissements** (rapport `app/build/reports/lint-results-debug.html`).
- `./gradlew --no-daemon --offline assembleRelease` : **BUILD SUCCESSFUL**.
- APK Release signé local : `app/build/outputs/apk/release/app-release.apk`.

### Vérifications APK (aapt2, apksigner, sha256sum, unzip)

| Champ | Valeur vérifiée |
|---|---|
| Package | `com.sonicsphere` |
| versionName / versionCode | `0.20.0-alpha01` / **27** |
| minSdk / targetSdk / compileSdk | 29 (Android 10) / 35 (Android 15) / 35 |
| Architecture native | **`arm64-v8a`** uniquement (libonnxruntime, libtensorflowlite_jni, libandroidx.graphics.path) |
| Taille | **144 223 919 octets** (≈ 137,54 Mio) — +52 740 octets vs v0.19 (144 171 179 o) |
| SHA-256 | `0b24abdf1e4366d8478e2e17adc1d2cc7b4b998b0d515a93dee51a9f428fce66` |
| Signature | **APK Signature Scheme v2 valide** (v1/v3 non utilisés, comme v0.18/v0.19) ; RSA 4096 ; DN `CN=Sonic Sphere, OU=Android Release, O=Sonic Sphere, C=FR` ; empreinte certificat SHA-256 `0d06d943ca9a2075a5752382d4e36594ead65d6f583974f380d643f30d4a0df7` (même clé que les versions précédentes) |
| Débogable | non (Release) |
| Contenu dex vérifié | `SMART IMMERSIVE 2.0`, `toggleSmartImmersive`, `smartImmersive`, `AtmosphereMixer`, `CRYSTAL_SHOWER`, `CINEMATIC_RISER`, `atmoRenderedMask` présents ; descriptions imposées présentes dans l'asset `assets/plasma/bridge.js` embarqué, avec `IMMERSIVE2_STYLES` déclaré en tête (ligne 51) et branche de clic `smartImmersive` (ligne 731) |

## 4. Banc A/B hors temps réel

CSV complet : `docs/measurements/v020/ab_measurements.csv` (20 lignes). Synthèse et lecture détaillée : `docs/AB_COMPARISONS_V020.md`.

- Crêtes de sortie : **−5,8 à −0,3 dBFS** ; aucune sortie au-dessus de −0,3 dBFS.
- Limiteur : **0,0 % des blocs sur 14/15 cas**, **0,7 %** maximum (DREAMSCAPE, extrait électronique dense) — protection brève, pas permanente.
- RMS de sortie vs source : DIRECTOR 0,0 à +0,1 dB ; CINEMATIC −0,3 à +0,8 dB ; DREAMSCAPE −0,6 à +0,8 dB.
- Bus d'ambiance : DIRECTOR −44,3 à −37,1 dBFS ; CINEMATIC −28,1 à −26,7 dBFS ; DREAMSCAPE −29,9 à −27,2 dBFS.
- Ducking : DIRECTOR 0,00 dB ; CINEMATIC −0,60 dB max ; DREAMSCAPE −0,72 dB max (plafonds 0,8 / 1,2 / 1,5 dB).
- Balance : DIRECTOR 0,00 dB ; CINEMATIC −0,01 à +0,02 dB ; DREAMSCAPE +0,56 à +2,18 dB sur extraits partiels (rotation lente, plein cycle < 0,05 dB testé).
- Coloration (centroïde) : DIRECTOR −0,2 à 4,0 % ; CINEMATIC 2,6 à 8,1 % ; DREAMSCAPE 14,5 à 29,2 % (seuils 10 / 15 / 40 %).
- Événements : DIRECTOR 0 ; CINEMATIC et DREAMSCAPE 6 sélectionnés / 5 rendus / 5 terminés (1 déclenchement par extrait dans le banc, expliqué dans `AB_COMPARISONS_V020.md`).
- Textures rendues : 1 / 2–3 / 3, contributions tracées dans le CSV.

## 5. Ce qui n'a pas été fait

- **Écoute humaine** (casque ou haut-parleur) : aucune. Les tests de non-tonalité et de niveaux ne remplacent pas l'oreille.
- **Pixel 6a physique / Android 16** : aucun test (émulateur API 35 uniquement). Protocole manuel : `docs/TEST_PROTOCOL_V020.md`.
- **Mesures CPU, RAM, batterie, latence audio réelle** : non mesurées sur appareil ; l'émulateur était sans audio.
- **Tests instrumentés après le dernier micro-ajustement audio** : non réinstallés (le changement est confiné à `EngineCore`/`AtmosphereMixer` pour appelants sans style ; UI inchangée depuis les tests verts).
- **Workflows GitHub** : le résultat final est vérifié après push de la branche (voir le rapport de session) ; le workflow `Android Release` ne reconstruit pas l'APK car les secrets de signature ne sont pas dans Actions (même situation que v0.18/v0.19).
- **Audit accessibilité** (TalkBack, contrastes) : non fait.
- **Validation utilisateur** : non obtenue ; la v0.20.0-alpha01 est une pré-release de test, pas une release stable.
