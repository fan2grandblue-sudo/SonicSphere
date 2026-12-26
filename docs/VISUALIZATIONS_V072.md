# Audit et réparation des visualisations — v0.7.2-alpha01

## 1. Inventaire

| Visualisation | Emplacement | Source de données réelle | État v0.7.1 | Correction v0.7.2 |
|---|---|---|---|---|
| **Sonic Core** (5 anneaux Harmonie Plasma) | HTML `home.html` ; Compose `SonicCoreView(SONIC_CORE)` | spectre 48 bandes, RMS/peak, beat, énergie | HTML : boucle synthétique en boucle + rendu pont réel ; gelée en bypass (`!S.bypass`) ; Compose : exclue en bypass | HTML : script synthétique supprimé, dessin uniquement par `bridge.js` ; actif dès que `S.playing` même en bypass ; tampons vidés en pause |
| **Waveform** | HTML `visualizer.html` (nouveau style) ; Compose `WAVEFORM` | waveform PCM décimée 256 points (`EngineCore.waveA/B`) | absente du HTML (4 styles sur 6) ; trames audio HTML sans waveform | bouton Waveform + dessin `A.waveform` réel ; `PlasmaScreen` envoie `copyWaveform` à ~15 Hz |
| **Spectrum** (Radial Spectrum) | HTML `visualizer.html`, `modes.html` (mini), `widget.html` ; Compose `SPECTRUM` | spectre 48 bandes | 4 styles seulement ; même bug bypass ; canvas widget animé synthétique | mappé `bars` → `spectrum` ; 6 styles ; dessine le vrai spectre ; mini/widget pilotés par `bridge.js` |
| **Particles** (Particle Sphere) | HTML `visualizer.html` ; Compose `PARTICLES` | spectre réel bande par bande | actif seulement hors bypass ; HTML style mappé à tort | distinct de Neural ; sources réelles ; seeds préalloués (déjà en v0.7.1) |
| **Orbital / Sonar Rings** | HTML `visualizer.html` ; Compose `ORBITAL` | spectre, RMS, positions spatiales (azimut/élévation/distance des couches) | anneaux synthétiques de phase (`(phase*speed+i*28)%135`) côté HTML ; allocations dans `drawNeural`/`drawOrbital` | neuf styles distincts ; anneaux pilotés par l'énergie/spectre réels ; 6 styles HTML ; tampons de dessin réutilisés |
| **Neural Field** | HTML `visualizer.html` (nouveau style) ; Compose `NEURAL` | spectre (16 nœuds, liens selon l'activation) | absent du HTML ; `drawNeural` allouait 4 tableaux par image | bouton Neural Field + rendu déterministe piloté par `A.spectrum` ; buffers `neuralInner/Outer/…` préalloués dans `VisualFrame` |

Autres canvases : `plasmaCanvas` (accueil), `miniWave` (modes), `wCanvas` (widget), `visCanvas`
(visualiseur). Tous les scripts inline `requestAnimationFrame` synthétiques de ces 4 pages ont
été retirés ; le pont neutralise en plus tout dessin sur canvas détaché.

## 2. Problèmes identifiés et causes

1. **Boucles synthétiques** dans `home.html`, `modes.html`, `visualizer.html`, `widget.html` :
   animations indépendantes du son (beat calculé par `sin(t*3)`), continuant en arrière-plan
   (CPU/batterie) même si `bridge.js` clonait les canvas.
2. **Gel en bypass** : `drawHome/drawMini/drawWidget/drawVisualizer` utilisaient
   `S.playing && !S.bypass` ; en bypass le flux réel existe pourtant (spectre/waveform publiés
   par le moteur). Compose utilisait aussi `state.playing && !state.bypass`.
3. **4 styles sur 6 en HTML** : `waveform` et `neural` étaient redirigés vers `bars`/`particles` ;
   le test `PlasmaControlTest` n'en vérifiait que 4.
4. **Trames audio incomplètes** : `PlasmaScreen` n'envoyait que `spectrum`, `rms`, `peak`, `beat`
   — pas de waveform.
5. **Données périmées en pause (Compose)** : `VisualFrame.update()` recopiait les buffers du
   moteur et rien ne les vidait ; le badge « En veille » s'affichait sur des données figées.
   L'horloge d'animation continuait aussi d'avancer à 4 Hz, faisant dériver les particules.
6. **Allocations par image** : `drawNeural` allouait 2 tableaux d'`Offset` + 2 tableaux de
   floats ; `drawOrbital` construisait des listes/tableaux à chaque image.
7. **FFT/spectre inutiles en arrière-plan** : `EngineCore.publishMetersAndSpectrum` calculait
   FFT et waveform à chaque bloc même app en arrière-plan ou sur un écran sans canvas.
8. **Visualiseur Compose ne suivait pas le défaut** : `remember { mutableStateOf(defaultKind.key) }`
   ignorait un changement externe (Settings/HTML).

## 3. Corrections

- `EngineCore.visualizerActive` : FFT, spectre et waveform sautés quand aucun écran de
  visualisation n'est visible. `PlasmaScreen` : actif seulement pour `home`, `modes`,
  `visualizer`, `widget` visibles et non couverts par un sheet ; `LegacyAppRoot` : actif
  sur l'écran Visualiseur **et sur l'écran Accueil** (qui rend `SonicCoreView`). Remis à
  `false` à la sortie.
- `bridge.js` : 6 styles réels ; dessin de `waveform` depuis `A.waveform` uniquement pendant la
  lecture (aucune waveform périmée en pause) ; `neural` depuis le spectre ; `on = S.playing`
  partout ; état vide « EN VEILLE · EN ATTENTE DU FLUX AUDIO » quand rien n'est lu.
- `PlasmaScreen` : envoi de `waveform` (256 points) à chaque trame audio ; `visualKey` accepte
  `waveform` et `neural`.
- `VisualFrame` : `clearAudio()` en pause (spectre/waveform à zéro, 0 source), horloge
  `animTime` gelée en pause, tampons neuronaux préalloués et réutilisés.
- `VisualizerScreen` : `LaunchedEffect(defaultKind.key)` synchronise la sélection.
- Les visualisations ne tournent jamais sur le thread audio : copie lock-free des buffers
  publiés, dessin sur le thread UI/WebView.

## 4. Tests (JVM, VERIFIED)

`VisualizationDataTest` (6) et `NavigationAssetsTest` (2 tests visuels) :
- spectre/waveform réels non nuls après rendu, séquences qui avancent ;
- silence → énergie nulle ;
- `visualizerActive = false` → aucune analyse (`spectrumSeq = 0`, `waveSeq = 0`), reprise OK ;
- bypass + volume/normalisation → spectre et waveform réels toujours publiés ;
- sources spatiales finies et effacées au reset ;
- 6 clés de visualiseur et champs volume/normalisation présents dans le JSON HTML ;
- 6 boutons dans `visualizer.html`, plus aucun script synthétique, plus de `!S.bypass`,
  waveform réelle dans `bridge.js`, état vide présent.

## 5. Non vérifié

Aucun rendu réel WebView/Compose n'a été observé (pas d'appareil ni d'émulateur dans cette
session) : fluidité, FPS, qualité visuelle et absence de fuite mémoire **non vérifiés**.
Procédure dans `PIXEL6A_VALIDATION_CHECKLIST.md` (§6).
