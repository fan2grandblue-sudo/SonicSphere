# Visualisations et latence — v0.7.3.1-alpha01

## Audit de la chaîne (lecture du code, aucune mesure physique)

| Étage | Implémentation constatée | Latence / cadence |
|---|---|---|
| PCM → analyse | `SignalAnalyzer.analyze()` appelé sur chaque bloc de 256 trames (5,3 ms à 48 kHz) ; hop interne 2048 trames (~43 ms) pour le spectre ; FFT dans `EngineCore` publie `spectrumSeq` | ~43 ms de fenêtre d'analyse |
| Analyse → bridge | `PlasmaScreen.kt` : boucle Kotlin, `delay(66 ms)` en lecture (≈ 15 Hz) puis `copySpectrum`/`copyWaveform`, construction `JSONObject`/`JSONArray` et `evaluateJavascript` sur le thread principal | **jusqu'à 66 ms d'attente + durée du POST JS** (cause évidente identifiée) |
| Bridge → canvas | `bridge.js` : `applyAudio()` stocke `A` ; boucle `requestAnimationFrame` plafonnée à 30 FPS en lecture (intervalle 33 ms) | jusqu'à 33 ms |
| Rendu | Canvas 2D ; lissage propre aux styles | non mesuré |

Cause principale identifiée : la fréquence de transfert Kotlin → WebView (15 Hz, 66 ms) était **deux fois plus lente** que la boucle de rendu (30 FPS) et que le hop d'analyse (~43 ms). Même avec un canvas parfait, les données arrivaient avec 0–66 ms de retard supplémentaire.

## Correction appliquée

- `PlasmaScreen.kt` : intervalle de lecture audio passé de **66 ms à 33 ms** (~30 Hz), aligné sur le plafond canvas 30 FPS et sur le hop d'analyse. En pause : 500 ms inchangé. Écran masqué ou recouvert : aucun envoi (comportement V0.7.2 conservé).
- Chaque trame JSON porte `sentAtMs` (horloge Android) ; `bridge.js` note `recvAtMs` (`performance.now()`), sans modifier le rendu. Ces horodatages permettront de mesurer la latence réelle lors de la validation appareil.
- Aucune allocation ajoutée dans le thread audio : `copySpectrum`/`copyWaveform` lisent des tampons publiés ; la construction JSON reste sur le thread principal, à 30 Hz.
- Les six styles existants (Sonic Core, Waveform, Spectrum, Particles, Orbital, Neural) sont inchangés et toujours alimentés par les données réelles du moteur (spectre 48 bandes, waveform, RMS, crête, beat).

## Latence logicielle estimée (non mesurée)

Somme des attentes maximales : hop d'analyse ~43 ms + transfert ≤ 33 ms + trame canvas ≤ 33 ms ≈ **80–110 ms** avant rendu, hors latence AudioTrack/écran et hors coût du POST JS. Avant correction, le transfert seul pouvait ajouter jusqu'à 66 ms (total ~110–145 ms). Aucune valeur n'est présentée comme mesurée.

## Mesures restant à faire sur Pixel 6a

- Fréquence réelle de `applyAudio` et de `requestAnimationFrame` (journaliser `sentAtMs`/`recvAtMs`/`performance.now()`).
- Latence perceptuelle attaque musicale → mouvement des particules (vidéo 240 fps ou protocole croisé).
- Pertes d'images (`lowFrames` déjà compté dans `bridge.js`), CPU, mémoire, comportement en arrière-plan.
- Validation que le passage à 30 Hz ne surcharge pas le thread principal sur Pixel 6a.

## Statut

- Correction de cadence : **JVM/compile only** (aucun test automate du rendu WebView).
- Latence réelle et fluidité : **NOT VERIFIED** (pas d'appareil, pas de sortie audio/écran).
