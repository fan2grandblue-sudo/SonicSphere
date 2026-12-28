# Validation UI — Sonic Sphere v0.20.0-alpha01

**Appareil de test :** émulateur Android **API 35** (`sonic35`, 1080×2400, densité 420 dpi, format Pixel 6a) — **pas un Pixel 6a physique, pas Android 16 physique**. Les tests sont des tests instrumentés Android réels (Compose et WebView), pas des captures maquettées.

## 1. Exigences visuelles vérifiées

- Section **« SMART IMMERSIVE 2.0 »** placée **en haut** de l'écran SMART, avant les réglages détaillés.
- **Trois grandes cartes** DIRECTOR / CINEMATIC / DREAMSCAPE, tenant avec leurs descriptions dans le premier écran en 1080×2400.
- Descriptions **imposées, caractère pour caractère** :
  - DIRECTOR : « Enrichissement subtil et naturel. Préservation maximale du morceau. »
  - CINEMATIC : « Profondeur, ampleur, tension musicale et accents cinématographiques. »
  - DREAMSCAPE : « Atmosphère aérienne, onirique et spatialisée. »
- **Sélection ≠ activation** : un clic sur une carte sélectionne le style (bordure/état sélectionné immédiat) et l'écrit dans l'état ; il **n'active jamais** SMART Immersive.
- **Bouton d'activation explicite** : ACTIVER / DÉSACTIVER SMART IMMERSIVE.
- **États distincts** : sélectionné (EN ATTENTE si non appliqué), actif · appliqué, actif mais ambiance désactivée, SMART arrêté, NO_OP, analyse en cours.
- **Bannière honnête** : ne revendique jamais un ajout en NO_OP ou pendant l'analyse ; en transition, indique le style sélectionné et la transition progressive.
- **WebView réelle** : panneau rendu en haut de la page Modes, clics gérant séparément sélection et activation, aucun message d'erreur console.

## 2. Tests instrumentés Compose — `SmartImmersivePanelUiTest` (8/8 PASS)

Exécution : `adb shell am instrument -w -e class com.sonicsphere.ui.SmartImmersivePanelUiTest com.sonicsphere.test/androidx.test.runner.AndroidJUnitRunner` → `OK (8 tests)`.

| Test | Ce qui est vérifié |
|---|---|
| `threeLargeCardsFitPixel6aFirstScreenWithImposedTextsAndSelectedState` | 3 cartes visibles dans le premier écran 1080×2400, textes imposés exacts, carte sélectionnée mise en évidence sans badge « appliqué » |
| `selectingStyleGivesImmediateVisualFeedbackWithoutPretendingApplied` | le clic sur une carte met à jour la sélection immédiatement, sans activer SMART ni afficher « appliqué » |
| `smartRunningWithDisabledAmbienceExplainsAndOffersExplicitActivation` | SMART actif + ambiance désactivée : explication claire, style non appliqué, bouton ACTIVER proposé |
| `activationButtonDrivesStoppedThenActiveThenDeactivatedFlow` | bouton explicite : arrêt → demande d'activation → actif/appliqué → désactivation |
| `activeAppliedDreamscapeShowsRealRenderedDiagnosticsAndCapturesScreenshot` | DREAMSCAPE actif appliqué : diagnostics réels (bus, textures, événements) affichés, capture réelle enregistrée |
| `noOpAndAnalyzingStatesNeverClaimAnAddition` | NO_OP et analyse en cours n'affichent jamais « ajout appliqué » |
| `analyzingStateIsHonest` | état d'analyse : libellé honnête, pas de style appliqué prématuré |
| `selectedStyleAndAppliedStyleAreDistinguishedDuringProgressiveChange` | pendant un changement progressif : badge « EN ATTENTE » et « Sélectionné — transition progressive en cours » tant que le style appliqué diffère |

## 3. Test instrumenté WebView — `ImmersiveWebViewInstrumentedTest` (1/1 PASS)

Exécution : `OK (1 test)`.

`modesPageRendersImmersive2AtTopAndPostsSeparateSelectionAndActivation` :
- charge la vraie page `assets/plasma/` dans une **WebView Android réelle** (1080×2160, moteur Chromium de l'émulateur) ;
- vérifie que le panneau SMART IMMERSIVE 2.0 est présent **en tête** de la page Modes, avec les 3 cartes et les 3 descriptions imposées ;
- vérifie l'absence d'erreur JavaScript (console) après le correctif d'ordre de déclaration `IMMERSIVE2_STYLES` ;
- effectue de vrais clics JS : sélection d'une carte → message `smartImmersiveStyle` sans activation ; clic ACTIVER → message `smartImmersive` distinct ; états arrêté / actif / désactivé correctement rendus.

Ce test a mis en évidence puis validé la correction du bug réel v0.19 (panneau jamais créé à cause d'un `TypeError` dans `setupModesExtras`, branche de clic `smartImmersive` absente).

## 4. Test instrumenté hub — `EngineHubImmersiveInstrumentedTest` (1/1 PASS)

Exécution : `OK (1 test)`.

`explicitSelectionActivationAndDeactivationThroughRealHub` : à travers le vrai `EngineHub` (threads et état réels), vérifie qu'une sélection de style ne modifie pas `smartImmersiveEnabled`, que l'activation explicite applique le style et publie un diagnostic cohérent, et que la désactivation coupe l'ambiance sans laisser SMART actif par erreur.

## 5. Captures réelles (émulateur API 35, 28 décembre 2026)

| Capture | Contenu | SHA-256 |
|---|---|---|
| [`smart_immersive_compose_active.png`](screenshots/v020/smart_immersive_compose_active.png) | Compose, 1080×2400 : DREAMSCAPE actif · appliqué, diagnostics réels, capture produite par le test Compose | `ffb0929f1469f24b145d726b1c0dd5d898cd3d72f3a074c1ac951009f4bd7ffd` |
| [`smart_immersive_webview_stopped.png`](screenshots/v020/smart_immersive_webview_stopped.png) | WebView 1080×2160 : SMART arrêté, DIRECTOR sélectionné (non appliqué), bouton ACTIVER | `c8cbb4079bb99173ae0b56e3478ab7d9adcb936fd574fc0fe4f448142e9ed98a` |
| [`smart_immersive_webview_active.png`](screenshots/v020/smart_immersive_webview_active.png) | WebView : CINEMATIC ACTIF · APPLIQUÉ, bannière et diagnostics | `c6bc0c5a65162db3ff7e1d67b4d5c185055b5e178a9963b60ba1c6094030113d` |
| [`smart_immersive_webview_disabled.png`](screenshots/v020/smart_immersive_webview_disabled.png) | WebView : SMART actif, ambiance désactivée, DREAMSCAPE sélectionné mais non appliqué, bouton ACTIVER | `2efd1971390fc53d161906b29a87cc018aa18fd78a6d4b737f09df2dd3f2138c` |

Les captures ont été relues visuellement lors de la session (présence des 3 cartes, textes, badges, hiérarchie). Elles prouvent la mise en page sur émulateur API 35 ; **elles ne remplacent pas une vérification sur Pixel 6a / Android 16 physique** (encoches, barre de navigation gestuelle, taille de police système, thème constructeur).

## 6. Contrat UI statique (JVM)

`V020UiContractTest` (7 tests) verrouille par lecture de sources le contrat de texte et de structure (présence et ordre des descriptions imposées dans Compose et `bridge.js`, déclaration de `IMMERSIVE2_STYLES` avant usage, gestion du clic `smartImmersive`, séparation des libellés sélection/actif/appliqué, absence de revendication d'ajout en NO_OP, textes de bannière, etc.). Complément rapide aux tests instrumentés.

## 7. Non vérifié

- Rendu sur **Pixel 6a physique / Android 16** (format, police système agrandie, encoche, mode sombre constructeur, retour haptique).
- Accessibilité complète (TalkBack, contrastes mesurés) : non auditée.
- Comportement de la WebView avec un vrai chargement de bibliothèque musicale et un écran verrouillé.
- Les tests instrumentés ne sont pas exécutés par la CI GitHub (nécessitent un émulateur KVM) ; ils sont reproductibles localement selon `docs/TEST_PROTOCOL_V020.md`.
