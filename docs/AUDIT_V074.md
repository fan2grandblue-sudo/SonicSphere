# Audit V0.7.4 — diagnostic avant correction

Date : 27 décembre 2026. Cet audit a été rédigé à partir du dépôt local (branche `v0.7.3.1-alpha01`,
HEAD `0904674`, remote `origin/main` = `d6130b7`, tags distants `v0.7.3-alpha01` = `f933015`,
`v0.7.3.1-alpha01` = `6d14dc7`). Les tests JVM cités sont des mesures sur signaux synthétiques :
ils ne constituent **pas** une validation audio réelle.

## 1. État Git et comparaison historique

- Branche locale de travail : `v0.7.3.1-alpha01` (HEAD `0904674`), remote `main` = `d6130b7`.
- Seule entrée non suivie au départ : `ops_tmp/` (artefacts de publication).
- Commits examinés :
  - `1eb0c82` — pages HTML Plasma et pont `bridge.js` (mapping `VISUAL_KEYS` / `visualKey`).
  - `1af2510` — commit initial 0.1.0 : `SpatialUnit`, `EngineCore.compile`, `Modes`, `SmartEngine`.
  - `0e0950c`, `36295e0`, `0c29b5b` — v0.7.2 (normalisation, volume, visualisations, navigation).
  - `03a8785` — v0.7.3 : HORIZON/AMBIENT/FOCUS, gain staging 360, Voice Anchor, analyseur.
  - `0904674` — v0.7.3.1 : Voice Anchor, machine à états capture, Dynamic Environment, cadence visu.
- **Constat historique important** : les défauts de spatialisation (pan non borné, distance
  `1/(1+1.7·d)`, filtre d'air 19 kHz → 3,2 kHz, ITD 0,68 ms, `stereoKeep` 0,15–0,28, BINAURAL
  ×0,35) proviennent du commit initial `1af2510` et n'ont **pas** été introduits par v0.7.3 ni
  v0.7.3.1. Ces versions ont ajouté des couches (Voice Anchor, Dynamic Environment, HORIZON,
  360, SMART) et des textes les présentant comme améliorées sans corriger le cœur spatial.
  L'expérience utilisateur de v0.7.3.1 en a hérité telle quelle.
- Le défaut d'inertie de trois visualiseurs (`VISUAL_KEYS` incompatible avec `visualKey`) existe
  depuis `1eb0c82` (pages Plasma) et n'avait jamais été détecté par les tests.
- `0904674` a modifié `SmartEngine.kt` (+173 lignes) sans corriger les défauts de stabilité de
  base (hold 1200 ms, dwell 4500 ms, retour au profil neutre en silence).

## 2. Matrice de diagnostic

| Problème constaté | Cause identifiée | Preuve dans le code (avant correction) | Correction prévue / appliquée |
|---|---|---|---|
| 3D/4D/8D/16D distants, artificiels, « électrisés » | Confirmée : pan equal-power **non borné** (à ±90°, `cos(π/2)=0` → un canal à zéro), side d'origine conservé seulement à 15–28 %, boîte à effets lourde : `distGain = 1/(1+1.7·dist)` jusqu'à −8,6 dB, low-pass air `19000→3200 Hz`, ombre de tête, ITD jusqu'à 0,68 ms, Haas et réverbérations 15–18 % | `Spatial.kt` HEAD : `gL = cos(angle)*1.414`, `gR = sin(angle)*1.414` (l. 150-156), `airCut = 19000*(1-dist)+3200*dist` (l. 180), `distGain` (l. 187), `maxItdSamples = 0.00068*sr` (l. 101) ; `Modes.kt` : `stereoKeep` 0,15 (8D), 0,20 (16D), 0,28 (4D) | `SpatialUnit` v0.7.4 réécrit : pan borné `PAN_LIMIT=0,9` + lit constant `PAN_BED=0,25` (centre = 1,0 ; oreille opposée ≥ ~28 %), side d'origine ×0,70–0,75 non filtré, distance `1/(1+0,5·d)` (≤ −4,5 dB) + air 18→7,5 kHz sur le mid seul, ITD ≤ 0,45 ms, ombre 18→6 kHz, lissage par blocs ; modes retunés (4D/8D/16D/BINAURAL) |
| Son dans une oreille puis l'autre canal « ne fonctionne plus » | Confirmée : même pan non borné à ±90° (gL ou gR = 0), aggravé par `stereoKeep` 0,15–0,28 qui laisse l'oreille opposée presque muette ; côté BINAURAL, `stereoKeep = width × 0,35` effondre la stéréo | `Spatial.kt` l. 150-156/220-222 ; `EngineCore.kt` l. 525 (`SPATIAL_3D` ignorait `stereoKeep`), l. 534 (`BINAURAL` ×0,35), l. 544 (défaut 0,25) | Pan borné + lit constant ; `EngineCore` lit `stereoKeep` pour SPATIAL_3D et BINAURAL sans ×0,35 ; side ×0,70–0,75. Mesure V074 : ratio oreille faible/forte ≥ 0,32 sur 9 s pour 3D/4D/8D/16D/360/BINAURAL/HORIZON |
| Le mode 3D n'a pas d'identité statique propre | Confirmée : `EngineCore` compile SPATIAL_3D avec `radius=0`, `phaseRad=0`, et `computePose` non-mobile utilise `focus` ; `focus=0` par défaut → aucun placement | `EngineCore.kt` l. 520-528, `computePose` l. 1139-1147 ; `Modes.kt` l. 78 `"focus" to 0f` | 3D = placement statique fixe `focus=0,25` (~2,5 dB L/R), aucun mouvement, pas de rayon/phase, crossfeed discret 0,25 ; 4D/8D/16D gardent des trajectoires réelles distinctes |
| Binaural à l'image stéréo écrasée | Confirmée | `EngineCore.kt` l. 534 : `stereoKeep = l.param("width", 0.7f) * 0.35f` | `stereoKeep = l.param("stereoKeep", l.param("width", 0.7f))`, défaut 0,72 dans `Model.kt` |
| 360 « phaser » / métallique | Cause identifiée et corrigée : `ImmersiveUnit` ajoutait une copie du mid à retard court en opposition de phase (peigne) | `Spatial.kt` HEAD `ImmersiveUnit.process` (réflexions = mid + mid filtré décalé, soustrait d'un côté) | Réflexions précoces découplées gauche 12,5 ms / droite 21,3 ms, amorties séparément, **sans** copie anti-phase du mid ; réverbe 6 % ; lift plafonné +2,4 dB conservé |
| SMART : changements permanents, imprévisible, ne suit pas la musique | Confirmée en partie : hold 1200 ms / dwell 4500 ms trop courts, le silence renvoyait le profil neutre (`SPATIAL_3D`) après hystérésis, l'intensité sautait à la valeur cible, états de stabilité non exposés ; Voice Anchor/Dynamic Env ajoutés en v0.7.3.1 sans corriger cela | `SmartEngine.kt` HEAD l. 469/471 (holdMs/minDwellMs), `evaluate()` branche silence `return decision(defaultProfile, 0.35f, …)`, branche même profil `intensity = candidate.intensity` | Défauts hold 1500 ms / dwell 6000 ms ; en silence après une décision : **profil maintenu**, `freezeMotion=true`, intensité −0,06/tick plancher 0,35, aucun switch ; même profil : intensité lissée ≤ 0,08/tick avec bande morte 0,015 ; nouveaux champs `stableForMs`, `recentSwitches` ; raison silence honnête |
| Harmonic Plasma, Radial Spectrum, Sonar Rings ne changent rien au clic | Confirmée : `bridge.js` envoie `sonic_core` / `spectrum` / `orbital` (`VISUAL_KEYS`) mais `PlasmaControl.visualKey()` n'acceptait que `plasma` / `bars` / `rings` → `null` → clic ignoré | `bridge.js` `VISUAL_KEYS = { plasma: 'sonic_core', bars: 'spectrum', rings: 'orbital' }` ; `PlasmaScreen.kt` `visualKey` | `visualKey` accepte les deux jeux de clés (libellés et clés moteur) ; test `V074RegressionTest.visualKeysAcceptButtonLabelsAndBridgeEngineKeys` |
| « Certains presets ne peuvent pas être renommés ou supprimés » | Confirmée : la page HTML Presets n'exposait **aucune** action renommer/supprimer/dupliquer (cartes utilisateur sans boutons, seuls les presets intégrés `ap_*` étaient listés) ; pas de kind `bridge` ; `EngineHub.renameProfile` ne mettait pas à jour `activeProfileName` et `deleteProfile` laissait un profil actif supprimé | `bridge.js` `renderPresets` (cartes `<button>` sans actions) ; `PlasmaControl.handle` sans kinds preset ; `EngineHub.kt` `renameProfile`/`deleteProfile` (l. 1366 et voisines) ; `ProfileStore` protège les `builtIn` (voulu) | Page Presets : création nommée, renommage inline, duplication, suppression avec confirmation ; presets système (`ap_*`) listés comme protégés (chargement/duplication seulement) ; nouveaux kinds `savePresetNamed`, `renamePreset`, `deletePreset`, `duplicatePreset` ; `EngineHub` met à jour le profil actif et republie l'état ; `savePresetQuick(name?)` |
| Accueil surchargé et données factices | Confirmée : panneau SPATIAL MATRIX + grille BASS/CLARITY/SPACE avec valeurs codées en dur (+6 dB, 78 %, 92 %), labels d'orbe statiques (« LOW END +7.2 dB », « 6 WAVES »), carte SMART, panneau volume + normalisation complète | `home.html` l. 213-285 ; `bridge.js` `renderHome` lisait ces éléments | Home épuré : header, mini-lecteur, titre/orbe ON-OFF, carte PRESET, carte **Contrôle du son** (lien Studio), volume compact uniquement ; normalisation/limiteur restent dans Paramètres ; valeurs statiques supprimées |
| Contrôle du son dispersé | Confirmée : volume/normalisation dans Home et Settings, tons rapides seulement sur Home, pas de panneau cohérent dans Studio | `bridge.js` `setupOutputControls` (`home`/`settings` seulement), `PlasmaControl.handle` sans `masterIntensity` | Panneau « CONTRÔLE DU SON » injecté dans Studio : volume 0–150 %, basses 0–12 dB, clarté, spatialisation/espace, intensité globale 0–150 % ; bypass A/B existant conservé ; normalisation/limiteur/protection crêtes dans Paramètres |
| Catalogue de modes incomplet, modes spatiaux/automatisation confondus | Confirmée : `modes.html` ne contenait que 5 cartes statiques, sans intensité ni SMART/MIX ; 24 autres modes uniquement dans le tiroir Compose | `modes.html` `#mode-list` ; `buildPlasmaStateJson` sans `modes` | `modes` (30 modes réels : id, nom, catégorie, tagline, description, fonctionnement, limites) injecté dans le JSON ; page Modes groupée par catégorie, cartes activables (`modeId`), panneau Automatisation distinct SMART / MIX, curseur d'intensité globale |
| Overlay « ne fonctionne pas » | Confirmée : `EngineHub.setOverlayEnabled` appelait `startService` sans vérifier `Settings.canDrawOverlays` ni promouvoir le service en premier plan ; l'overlay n'était accessible que par appui long sur le logo → Outils → Appareils ; aucun contrôle dans Paramètres HTML | `EngineHub.kt` l. 1689-1710 ; `AndroidManifest.xml` service sans type ; `OverlayService.kt` sans notification | Service `OverlayService` en **premier plan** `specialUse` (permission `FOREGROUND_SERVICE_SPECIAL_USE`, propriété de sous-type, notification basse priorité, `stopForeground` à la destruction) ; vérification de permission avant démarrage et ouverture de `ACTION_MANAGE_OVERLAY_PERMISSION` ; carte Overlay dans Paramètres (autoriser / activer / désactiver) |
| SMART et MIX confondus | Confirmée dans l'UI HTML : aucun contrôle MIX ni SMART sur la page Modes ; SMART seulement sur Home, MIX seulement via Outils | `bridge.js` kinds existants (`smart` mais pas `mix`, pas `modeId`, `masterIntensity`) | Panneau Automatisation dans Modes : deux boutons distincts (SMART = analyse/adaptation ; MIX = enchaînement de scènes), état `NONE/SMART/MIX`, intensité globale |

## 3. Chaîne audio (revue statique)

Ordre dans `EngineCore.render` (inchangé) : entrée PCM stéréo → analyse pré-DSP (BPM, RMS, crête,
spectre, Voice Anchor) → spatialisation / Immersive 360 / Ambisonics → réverbération, Haas,
widener, crossfeed, compresseur, night, loudness, adaptatif → EQ 10 bandes + tons →
bass/clarity → gain master → normalisation → volume logiciel → limiteur `0,97` → sortie
(`AudioTrack`), avec chemin bypass bit-exact (`EngineParams.bypass`). La lecture externe
(`ExternalCapture`) fournit des paires stéréo L/R par trame lue dans un ring de 2 s avec
zéro-remplissage des manques (`CaptureController.read`) : aucune inversion ni désynchro de canal
n'a été trouvée. Aucun double gain n'a été identifié dans la revue statique ; les tests DSP
existants (bypass bit-exact, gain master, plafond limiteur, THD, etc.) restent verts.

## 4. Limites de cet audit

- Aucun appareil Android, émulateur ou sortie audio n'est disponible dans cet environnement :
  aucune écoute réelle n'a été faite. Les corrections sont vérifiées par compilation, tests JVM
  et mesures numériques uniquement.
- L'overlay, la capture externe et le rendu WebView réel ne peuvent pas être exécutés ici.
- La mission fournie est tronquée après la section 10 (« CAPTURE AUDIO EXTERNE — Vérifie :
  AudioPlaybackCapture »). Les sections suivantes probables (release, rapport) ont été traitées
  selon le format des versions précédentes.
