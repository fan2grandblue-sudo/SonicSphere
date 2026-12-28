# Validation UI — Sonic Sphere v0.21.0-alpha01

**Objet :** l'onglet **SMART** devient un espace autonome de premier niveau, remplace « Visualiseur » dans la navigation principale, et présente honnêtement ce que le directeur musical estime, choisit, applique et rend réellement. Le Visualiseur est déplacé dans **Réglages** ; l'écran **Modes** est allégé.

**Portée des vérifications :** contrat statique JVM (`V021UiContractTest`, 7/7), tests instrumentés sur **émulateur API 35** (`sonic35`, sans audio, sans fenêtre visible) : `ImmersiveWebViewInstrumentedTest` 1/1, `SmartImmersivePanelUiTest` 8/8, `EngineHubImmersiveInstrumentedTest` 1/1. **Aucun test sur Pixel 6a / Android 16 physique**, aucune revue visuelle humaine en dehors de la lecture des 3 captures ci-dessous.

## 1. Navigation

| Élément | v0.20 | v0.21 |
|---|---|---|
| Barre principale (5 onglets) | Home · Modes · Studio · Presets · **Visualiseur** | Home · Modes · Studio · Presets · **SMART** |
| Onglet SMART | — | `smart.html` : page autonome (titre compact « SMART », surtitre « MUSICAL INTELLIGENCE », sous-titre « Direction musicale, mise en scène et immersion. »). |
| Visualiseur | onglet principal | Déplacé dans **Réglages** → section « VISUALISATION » → entrée « Visualiseur » (`#st-open-visualizer` → `visualizer.html`), avec la description « Plasma harmonique, particules, spectre radial, anneaux, waveform, champ neuronal » et l'icône `equalizer`. |
| Modes | comportait des accès SMART / visualiseur | Allégé : les doublons SMART/visualiseur sont retirés ; la barre d'onglets pointe vers `smart.html`. |
| Compose (`SonicAppRoot`) | onglet Visualiseur | onglet **SMART** promu dans la navigation principale ; le Visualiseur reste un écran secondaire accessible depuis Réglages. |

Vérifié par `V021UiContractTest` : `smartTabReplacesVisualizerInEveryMainNavigation`, `visualizerIsRelocatedToSettingsSection`, `composeNavigationPromotesSmartAndKeepsVisualizerAsSecondaryScreen`. Les 5 pages HTML (`home`, `modes`, `studio`, `presets`, `smart`) portent la nouvelle barre ; aucun onglet principal ne pointe plus vers `visualizer.html`.

## 2. Page SMART (`app/src/main/assets/plasma/smart.html`)

De haut en bas :

1. **En-tête** : logo, « SONIC SPHERE », fréquence/état moteur (« 48 KHZ · STANDBY »), bouton Réglages.
2. **Titre** : surtitre rose « MUSICAL INTELLIGENCE », titre « SMART », sous-titre « Direction musicale, mise en scène et immersion. ».
3. **Carte « SMART IMMERSIVE 2.0 »** :
   - pastille d'état (`SMART ARRÊTÉ`, `ACTIF`…) et phrase d'état : par exemple « SMART Immersive actif · style appliqué : CINEMATIC · ajout audible rendu dans le moteur. Phase : maintien. » ou « SMART est arrêté. Style sélectionné : DIRECTOR. Choisissez un style puis activez SMART Immersive pour l'appliquer à l'audio. » ;
   - les **3 grandes cartes** DIRECTOR, CINEMATIC, DREAMSCAPE (sélection immédiate, sans prétendre que le style est appliqué) avec badges `SÉLECTIONNÉ`, `INACTIF`, `ACTIF · APPLIQUÉ` et une ligne d'état par carte (« Sélectionné — SMART arrêté, non appliqué », « Actif — rendu réellement dans le moteur »…) ;
   - **bouton unique explicite** : « DÉMARRER SMART + ACTIVER L'IMMERSIVE » quand arrêté, « DÉSACTIVER SMART IMMERSIVE » quand actif ; la sélection d'un style n'active jamais rien à elle seule ;
   - ligne technique : `SMART : actif · Style sélectionné : CINEMATIC · Style appliqué : CINEMATIC · Moteur : activé · Rendu audio : oui` ;
   - **DÉMARRAGE/DÉSACTIVATION** pilotés par `bridge.js` via des messages séparés (sélection, activation, désactivation) : le style affiché « appliqué » vient de l'état du moteur audio, pas de la sélection.
4. **Panneau « SMART MUSIC DIRECTOR »** (sous la carte) :
   - **ANALYSE MUSICALE** (`smart-an-char-badge`, `smart-an-char`, `smart-an-reason`, `smart-an-metrics`) : contexte estimé (ex. « Calme », « Épique »), indice de confiance, raison lisible (« Moment calme estimé (…) »), métriques ;
   - **MISE EN SCÈNE** (`smart-scene-panel`, `smart-scene-badge`, `smart-scene-line`, `smart-scene-rest`) : nom de la scène, couches, temps restant avant repos, état du repos artistique (« Repos artistique : aucun effet pendant encore N s — le morceau reste totalement intact (silence choisi, pas une panne) », « Observation (contexte incertain) ») ;
   - **ÉTAT RÉEL DES EFFETS** (`smart-state-panel`, `smart-state-badge`, `smart-state-textures`, `smart-state-events`, `smart-state-bus`, `smart-state-note`) : textures et événements **rendus** (compteurs du moteur), état du bus ; affiche « Aucun enrichissement nécessaire » en NO_OP, « Analyse en cours… » sans revendiquer d'ajout ;
   - **SPATIALISATION SPHÉRIQUE** (`smart-spatial-panel`, `smart-sphere-badge`, `smart-sphere-line`) : dernier bloom sélectionné vs dernier bloom réellement joué (`spheresPlayed` / `spheresCompleted`), mention explicite d'illusion stéréo sans rendu binaural ;
   - **RÉGLAGES DES STYLES** (`smart-styles-panel`), diagnostic audio repliable (`smart-advanced-panel`), avertissement de non-superposition et rappel que les valeurs viennent du moteur.
5. **Barre d'onglets** : Home, Modes, Studio, Presets, SMART (actif en teal).

**Honnêteté des états :** le bouton et les badges distinguent toujours sélection, application, activation et rendu réel ; les états `NO_OP`, `repos` et `observation` affichent un message explicite sans revendiquer d'ajout ; la phase « transition progressive » est signalée quand le style appliqué diffère du style sélectionné.

## 3. Pont et diagnostics (`bridge.js`, `PlasmaScreen.kt`, `SmartImmersivePanel.kt`)

- `plasma/bridge.js` (vérifié par `node --check`) pilote la page SMART et laisse Modes léger : `plasmaBridgeDrivesTheSmartPageAndLeavesModesLight`.
- `PlasmaScreen` route `smart.html` dans la WebView et publie les diagnostics v0.21 hors temps réel : `smartAtmoCharacter`, `smartAtmoCharacterConfidence`, `smartAtmoCharacterReason`, `smartAtmoScene`, `smartAtmoSceneRemainingSec`, `smartAtmoRest`, `smartAtmoRestRemainingSec`, `smartAtmoSphereSelected`, `smartAtmoSphereRendered`, `smartAtmoSpheresPlayed`, `smartAtmoSpheresCompleted`, `smartAtmoSphereKind`. Vérifié par `plasmaScreenRoutesSmartHtmlAndPublishesV021Diagnostics`.
- `SmartImmersivePanel` (Compose, panneau intégré) ajoute les blocs v0.21 **après** les diagnostics existants et conserve les tags v0.20 : `composeSmartPanelAddsV021BlocksAfterExistingDiagnosticsAndKeepsV020Tags`. `V020UiContractTest` reste vert (chaînes exactes v0.20 préservées).
- `EngineHub` n'applique un bloom que si `appliedToAudio && spherePending && sphereKind ≥ 0` ; les compteurs `diagLastSpherePlayed`, `diagLastRenderedSphere`, `diagLastRenderedSphereAtMs` ne sont mis à jour que sur retour réel du mixer.

## 4. Captures d'écran v0.21

Captures produites par `ImmersiveWebViewInstrumentedTest` sur l'émulateur API 35 (rendu WebView 1080×2160, PNG), récupérées depuis l'émulateur après la campagne finale :

| Fichier | État montré |
|---|---|
| [`docs/screenshots/v021/smart_immersive_webview_stopped.png`](screenshots/v021/smart_immersive_webview_stopped.png) | SMART arrêté, DIRECTOR sélectionné (bordure rose du système de design), badge `SÉLECTIONNÉ` + `INACTIF`, bouton « DÉMARRER SMART + ACTIVER L'IMMERSIVE », ligne `Moteur : désactivé · Rendu audio : non`, onglet SMART actif. |
| [`docs/screenshots/v021/smart_immersive_webview_active.png`](screenshots/v021/smart_immersive_webview_active.png) | SMART actif, CINEMATIC sélectionné **et** appliqué (`ACTIF · APPLIQUÉ`), pastille `ACTIF`, texte « ajout audible rendu dans le moteur. Phase : maintien. », bouton « DÉSACTIVER SMART IMMERSIVE », ligne `Moteur : activé · Rendu audio : oui`. |
| [`docs/screenshots/v021/smart_immersive_webview_disabled.png`](screenshots/v021/smart_immersive_webview_disabled.png) | Retour à l'état désactivé (bouton « DÉMARRER SMART + ACTIVER L'IMMERSIVE »). |

**Ce que les captures montrent et ne montrent pas :** elles montrent le haut de la page SMART (en-tête, carte SMART IMMERSIVE 2.0, 3 cartes de style, bouton, ligne d'état) et le début du panneau SMART MUSIC DIRECTOR coupé par la barre d'onglets fixe, qui est un élément de la page (le contenu défile dessous pour atteindre les sections ANALYSE MUSICALE, MISE EN SCÈNE, ÉTAT RÉEL DES EFFETS, SPATIALISATION SPHÉRIQUE, RÉGLAGES DES STYLES). Elles ont été relues visuellement après extraction. Elles ne remplacent pas une vérification sur Pixel 6a (taille réelle, encoches, barres système, lecteur d'écran, contraste réel).

## 5. Tests

**JVM — `V021UiContractTest` (7/7, BUILD SUCCESSFUL) :**

1. `smartTabReplacesVisualizerInEveryMainNavigation`
2. `visualizerIsRelocatedToSettingsSection`
3. `smartHtmlPageIsAutonomousWithCompactTitleAndAllV021Sections`
4. `plasmaBridgeDrivesTheSmartPageAndLeavesModesLight`
5. `composeNavigationPromotesSmartAndKeepsVisualizerAsSecondaryScreen`
6. `plasmaScreenRoutesSmartHtmlAndPublishesV021Diagnostics`
7. `composeSmartPanelAddsV021BlocksAfterExistingDiagnosticsAndKeepsV020Tags`

**Instrumentés — émulateur API 35 (`sonic35`), campagne finale 13/13, 0 échec, 0 ignoré :**

- `ImmersiveWebViewInstrumentedTest.smartPageRendersImmersive2AtTopAndPostsSeparateSelectionAndActivation` — 1/1.
- `SmartImmersivePanelUiTest` — 8/8 : `threeLargeCardsFitPixel6aFirstScreenWithImposedTextsAndSelectedState`, `selectingStyleGivesImmediateVisualFeedbackWithoutPretendingApplied`, `activationButtonDrivesStoppedThenActiveThenDeactivatedFlow`, `selectedStyleAndAppliedStyleAreDistinguishedDuringProgressiveChange`, `analyzingStateIsHonest`, `noOpAndAnalyzingStatesNeverClaimAnAddition`, `smartRunningWithDisabledAmbienceExplainsAndOffersExplicitActivation`, `activeAppliedDreamscapeShowsRealRenderedDiagnosticsAndCapturesScreenshot`.
- `EngineHubImmersiveInstrumentedTest.explicitSelectionActivationAndDeactivationThroughRealHub` — 1/1 (après correction d'une course de test : le style CINEMATIC persisté d'un test précédent faisait passer l'attente avant la fin de la publication ; le test sélectionne désormais DIRECTOR en base et attend le message « Activez/Démarrez SMART Immersive »).
- `Clap2AndroidInferenceTest` — 3/3 (non modifié, vérifie que le chemin SMART réel d'inférence reste intact).

## 6. Limites

- Pas de Pixel 6a ni d'Android 16 physique : la mise en page est vérifiée sur émulateur API 35 en 1080×2160 + tests de contrat Compose, pas sur les tailles/encoches réelles.
- Pas de test d'accessibilité (TalkBack, contrastes, tailles de police système) ni de test multi-langues : l'UI est en français.
- Les captures ne montrent pas les sections basses de la page SMART ; elles sont couvertes par les tests instrumentés et le contrat HTML, pas par une capture dédiée.
- Aucun test visuel du panneau Compose v0.21 n'a été refait dans cette campagne (le test `activeAppliedDreamscapeShowsRealRenderedDiagnosticsAndCapturesScreenshot` a été exécuté et passe ; sa capture n'a pas été extraite pour ce dossier).
