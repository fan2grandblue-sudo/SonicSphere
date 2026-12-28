# Audit correctif — Sonic Sphere v0.20.0-alpha01 (SMART Immersive 2.0)

**Date :** 28 décembre 2026 (UTC) · **Base :** `origin/main` = `bfe0731` (v0.19.0-alpha01) · **Branche :** `v0.20.0-alpha01` · **Type :** pré-release de test, non stable.

> **Portée et honnêteté.** Cet audit corrige les écarts constatés dans la v0.19.0-alpha01 par rapport à la mission « SMART IMMERSIVE 2.0 » (PDF *MISSION MAJEURE — SONIC SPHERE (1).pdf*). Il s'appuie sur le code, les tests JVM, des tests instrumentés Android sur un **émulateur API 35** et un banc de mesure hors temps réel. **Aucune écoute humaine, aucun test sur Pixel 6a / Android 16 physique, aucune mesure CPU/RAM/batterie en conditions réelles** n'ont été réalisés pour cette version : la validation finale sur appareil physique reste obligatoire (voir `docs/TEST_PROTOCOL_V020.md`).

## 1. Écarts constatés en v0.19.0-alpha01

| # | Exigence de la mission | Constat v0.19 | Correction v0.20 |
|---|---|---|---|
| 1 | Section « SMART IMMERSIVE 2.0 » **en haut** de l'écran SMART, 3 **grandes** cartes, descriptions imposées | Carte existante mais boutons compacts, mises en page à revoir, pas de hiérarchie visuelle claire sur mobile | Refonte `SmartImmersivePanel.kt` : 3 grandes cartes verticales en tête de l'écran SMART, textes imposés au caractère près, badges d'état, état sélectionné distinct, bouton d'activation explicite |
| 2 | Séparer **style sélectionné / SMART activé / moteur actif / style réellement appliqué** | Le clic sur un style activait SMART et Immersive ; l'état affiché pouvait laisser croire que le style était appliqué | Modèle d'état à 4 dimensions (`selectedStyle`, `smartEnabled`, `engineActive`, `appliedStyle`) ; choisir un style ne fait que le sélectionner et le persister ; badge « EN ATTENTE » et libellé « Sélectionné — transition progressive en cours » tant que `selectedStyle != appliedStyle` |
| 3 | Bouton d'activation explicite + bannière honnête | Activation implicite au clic du style ; bannière ambiguë quand SMART tourne sans enrichissement | Bouton explicite **ACTIVER SMART IMMERSIVE** / **DÉSACTIVER** ; bannière distinguant clairement « sélectionné », « actif », « désactivé » et « NO_OP » ; aucun « ajout » revendiqué en NO_OP ou pendant l'analyse |
| 4 | Retour visuel immédiat, portrait Pixel 6a | Défilement et retours visuels incomplets | Cartes grandes, contrastées, sélection immédiate sans attendre le moteur ; test Compose sur 1080×2400 (densité 420, format Pixel 6a) vérifiant que les 3 cartes + descriptions tiennent dans le premier écran |
| 5 | WebView : le panneau doit exister et être cliquable | Bug JS réel : `IMMERSIVE2_STYLES` était déclaré **après** `setupModesExtras()` → `TypeError` et panneau jamais créé ; branche `smartImmersive` absente du gestionnaire de clics | Déclaration de `IMMERSIVE2_STYLES` en tête de `bridge.js`, ajout de `else if (act === 'smartImmersive') post('smartImmersive', '')` ; test instrumenté WebView réel 1080×2160 |
| 6 | Changement de style progressif **sans coupure** | Risque de clic/secousse au changement et à la désactivation | Fondu de style et fondu de gain lissés ; ducking relâché progressivement (220 ms) à la désactivation ; caractère source fondu en 100–120 ms ; aucun reset dur |
| 7 | Textures **non tonales**, aucun oscillateur/accord fixe | Certaines textures pouvaient présenter une composante quasi tonale | 12 textures reconstruites à partir de bruit filtré (formants, modulations lentes, grain), normalisation automatique `TARGET_TEX_RMS = 0,82` ; test JVM de non-tonalité (pureté spectrale, absence de pics stables) sur les 12 textures et les 7 nouveaux événements |
| 8 | Ambiance réellement **rendue** et audible, NO_OP possible | Ambiance parfois « active » à l'écran sans contribuer audiblement ; un événement préchauffé pouvait être compté à tort | Télémétrie audio réelle (`busRms`, `musicRms`, `duckMinDb`, `renderedMask`, `eventsRendered`, `eventsCompleted`, `limiterBlocks`) ; NO_OP explicite sans ajout ; événements synchronisés/rares (1 par transition, cooldown 8–10 s) |
| 9 | **Musique prioritaire**, ducking borné, limiteur = protection non permanente | Ambiance ajoutée en aval du limiteur (pouvait dépasser le plafond) ; limiteur sollicité de façon durable sur extraits denses | Mixage **avant** limiteur dans les deux chemins ; étage de gain « music-priority » (plafond RMS relatif 0,35 / 0,45 / 0,50) + ducking borné 0,8 / 1,2 / 1,5 dB ; HEADROOM pré-limiteur 0,955 ; limiteur en dernier recours (≤ 0,7 % des blocs mesurés, aucun bloc sur 14/15 cas stylés) |
| 10 | Pas de biais oreille droite, réverbération subtile | Ancienne banque FDN unique dégénérée (lignes 1–3 identiques, biais gauche mesuré −4,63 dB) ; largeur CINEMATIC 10 % | Double banque FDN symétrique 4 lignes par canal (gauche/droite), wet 1,4 ; largeur CINEMATIC ramenée à **+5 %** ; DREAMSCAPE en rotation d'énergie conservée ±0,18 rad à 0,045 Hz (cycle 22,2 s) ; balance A/B mesurée ≤ 0,02 dB (CINEMATIC), 0,00 dB (DIRECTOR), ≤ 2,18 dB sur extrait partiel DREAMSCAPE (rotation lente, plein cycle < 0,05 dB) |
| 11 | Diagnostics hors temps réel, mesures A/B CSV | Diagnostics partiels, pas de CSV A/B v0.19 exploitable | `AtmosphereDiagnostics.kt` : instantané immuable publié hors thread audio ; banc `V020AbComparisonTest` : 5 extraits × 3 styles + SOURCE = 20 lignes CSV (`docs/measurements/v020/ab_measurements.csv`) |
| 12 | Tests UI **réels** Compose + WebView | Aucun test instrumenté Android en v0.19 | 3 classes instrumentées : `SmartImmersivePanelUiTest` (8 tests Compose), `ImmersiveWebViewInstrumentedTest` (1 test WebView réel), `EngineHubImmersiveInstrumentedTest` (1 test hub réel) — exécutées sur émulateur API 35, captures réelles dans `docs/screenshots/v020/` |
| 13 | Préservation v0.18 / v0.19 | — | 531 tests JVM passent (dont les tests v0.18 et v0.19 existants), API et modes conservés, ancien test V018 de hiérarchie des lits préservé sans affaiblissement |

## 2. Recherche open source préalable (rappel)

La v0.19 avait déjà étudié les projets ouverts de référence (Oboe, MWEngine, Klarinet, Freeverb/verblib, DaisySP, STK, Q DSP, barelymusician, DSPark) et écarté JUCE (taille/licence), TarsosDSP, Faust (intégration), DaisySP (LGPL), ainsi que les banques Mixkit/Sonniss/CC0 non vérifiables. La v0.20 ne change pas cette conclusion :

- **Aucune nouvelle dépendance audio** n'est ajoutée (100 % Kotlin procédural original, licence Apache-2.0 du projet).
- Aucun échantillon, boucle ou morceau commercial n'est embarqué ; les 12 textures, les 10 événements et la réverbération sont synthétisés à l'exécution avec des graines fixes.
- Les seuls ajouts de dépendances sont **de test uniquement** : Compose UI Test (`androidTestImplementation`, BOM Compose, `ui-test-junit4`, `debugImplementation ui-test-manifest`).
- Détail des licences et attributions : `docs/OPEN_SOURCE_V019.md` (inchangé) et `docs/OPEN_SOURCE_V020.md`.

## 3. Fichiers modifiés / créés

**Audio / moteur**
- `app/src/main/java/com/sonicsphere/core/atmosphere/AtmosphereMixer.kt` (nouveau) : 12 textures bruit, normalisation RMS, double FDN symétrique, rotation DREAMSCAPE, largeur CINEMATIC +5 %, événements centrés, fondu de style, télémétrie.
- `AtmosphereDiagnostics.kt` (nouveau) : instantané de diagnostic hors temps réel.
- `AtmosphereModels.kt` : 7 nouveaux événements non tonaux, métadonnées de provenance, description des 3 styles.
- `AtmosphereEngine.kt`, `SmartImmersiveSystem.kt` : plan de direction, événements, états, budgets, `SoundDirectionEngine`.
- `EngineCore.kt` : mixage avant limiteur (2 chemins), gain « music-priority », ducking borné, relâchement progressif, télémétrie, repli legacy borné (1,2 dB).
- `SmartEngine.kt`, `EngineHub.kt` : séparation sélection / activation / style appliqué, API `selectAtmosphereStyle` / `toggleSmartImmersive`, diagnostics.
- `app/src/main/assets/plasma/bridge.js` : panneau WebView en tête, descriptions imposées, séparation sélection/activation, correctif d'ordre de déclaration et gestion du clic.
- `PlasmaScreen.kt`, `SmartScreen.kt`, `SmartImmersivePanel.kt` (nouveau) : UI Compose alignée sur le contrat.

**Tests**
- `app/src/test/.../V020ImmersiveAudioTest.kt` (7 tests), `V020UiContractTest.kt` (7 tests), `V020AbComparisonTest.kt` (banc A/B + CSV).
- `app/src/androidTest/.../SmartImmersivePanelUiTest.kt` (8 tests), `ImmersiveWebViewInstrumentedTest.kt` (1 test), `EngineHubImmersiveInstrumentedTest.kt` (1 test), `ScreenshotSaver.kt`.
- `V019SmartImmersiveTest.kt` : contrat UI adapté à la nouvelle structure (les 15 tests v0.19 restent couverts).

**Documentation / release**
- `docs/AUDIT_V020_CORRECTIVE.md`, `AUDIO_PIPELINE_V020.md`, `AB_COMPARISONS_V020.md`, `UI_VALIDATION_V020.md`, `TEST_REPORT_V020.md`, `TEST_PROTOCOL_V020.md`, `RELEASE_NOTES_V020.md`, `OPEN_SOURCE_V020.md`.
- `docs/measurements/v020/ab_measurements.csv`, `docs/screenshots/v020/*.png`, `docs/releases/v0.20.0-alpha01.md`.
- `README.md`, `CHANGELOG.md`, `app/build.gradle.kts` (versionCode 27 / `0.20.0-alpha01`).

## 4. Limites connues et risques résiduels

- **Pas d'écoute humaine** : les mesures prouvent niveaux, enveloppes, balance, coloration, non-tonalité et absence de coupure numérique ; elles ne prouvent pas le jugement esthétique final.
- **Pas de Pixel 6a / Android 16 physique** : les tests instrumentés tournent sur un émulateur API 35 (KVM, logiciel, sans audio restitué) ; latence audio, décrochage à l'écran et confort d'écoute restent à valider sur appareil.
- **DREAMSCAPE** : la rotation stéréo lente (±0,18 rad, 22,2 s) produit par construction un écart de balance instantané jusqu'à 2,18 dB sur un extrait de 16 s ; le plein cycle est symétrique (< 0,05 dB, test JVM dédié). C'est assumé et documenté, pas un biais permanent.
- **Événements** : le banc A/B ne déclenche qu'un événement par extrait (le premier prévu) ; le directeur en propose 2 sur les extraits de transition, d'où `eventsSelected = 6` et `eventsRendered = 5` par style. L'écart est visible dans le CSV et non masqué.
- **Tests instrumentés** : dépendants d'un émulateur lancé localement, non exécutables dans la CI GitHub sans KVM ; ils ne sont donc pas rejoués par les workflows.
- **Workflows GitHub** : la CI reconstruit/tests JVM ; les secrets de signature n'étant pas configurés dans Actions, l'APK Release publié est le build Release signé local des sources du tag (même procédure que v0.18/v0.19).

## 5. Checklist de conformité

- [x] Section SMART Immersive 2.0 en haut de l'écran SMART, 3 grandes cartes.
- [x] Descriptions imposées mot pour mot (Compose + bridge.js).
- [x] Sélection ≠ activation ≠ moteur actif ≠ style appliqué.
- [x] Bouton d'activation explicite ; choisir un style n'active jamais SMART.
- [x] Bannière honnête, NO_OP et analyse sans revendication d'ajout.
- [x] Changement de style progressif sans coupure ; désactivation sans clic.
- [x] Textures non tonales ; aucun oscillateur ni accord fixe.
- [x] Événements synchronisés et rares ; nombre sélectionné/rendu/terminé tracé.
- [x] Musique prioritaire ; ducking borné ; limiteur non permanent ; mix avant limiteur.
- [x] Réverbération subtile symétrique ; pas de biais oreille droite.
- [x] Diagnostics hors temps réel ; CSV A/B complet.
- [x] Tests UI réels Compose + WebView exécutés (émulateur) et captures réelles.
- [x] 531 tests JVM verts ; lint 0 erreur ; APK Release arm64-v8a signé v2 vérifié.
- [ ] **Écoute humaine sur Pixel 6a / Android 16 physique** — non réalisée, à faire par l'utilisateur.
- [x] Pré-release GitHub uniquement ; aucune release stable publiée.
