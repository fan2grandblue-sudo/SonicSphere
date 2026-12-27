# Télémétrie PCM (v0.7.3.1-alpha01)

## Grandeurs exposées (`CaptureTelemetry`)

| Champ | Origine | Thread | Fiabilité |
|---|---|---|---|
| `active` | état `AudioRecord` | capture | session démarrée, ne prouve pas la réception |
| `sampleRate`, `channels`, `encoding` | format demandé (48 kHz, stéréo, PCM16) | configuration | certain ; le format du flux source est rééchantillonné par Android |
| `estimatedLatencyMs` | `bufferFrames / sampleRate + 30 ms` | configuration | **estimation** du tampon de capture, pas une mesure bout-en-bout |
| `capturedFrames` | trames lues par `AudioRecord.read()` | capture | exact, incrémenté après lecture réelle |
| `lastFrameAtMs` | `SystemClock.elapsedRealtime()` après lecture | capture | monotone, sert à `NO_AUDIO` |
| `rmsDb`, `peak` | RMS/crête du dernier bloc reçu (~512 trames) | capture | valeur récente, pas une moyenne longue |
| `underrunFrames` | trames manquantes comblées par zéro dans `read()` | playback | exact |
| `overrunFrames` | trames anciennes jetées quand le ring est plein | capture | exact |
| `framesConsumed` | trames copiées vers le moteur par `read()` | playback | exact ; preuve d'alimentation DSP |
| `lastConsumedAtMs` | horodatage de la dernière copie non nulle | playback | sert à `DSP_PROCESSING` |
| `bufferOccupancyFrames` / `bufferCapacityFrames` | occupation du ring (96 000 trames) | partagé | instantané sous verrou |
| `sourceAppIdentified` | toujours `false` | — | aucune API publique ne fournit l'app source |

## Ce que la télémétrie permet de distinguer

1. **Aucune donnée** : `framesReceived = 0` (SESSION_STARTED) ou dernière trame > 1500 ms (NO_AUDIO).
2. **Données silencieuses** : trames fraîches, RMS ≤ −75 dBFS → PCM_SILENT (ou DSP_PROCESSING si consommées).
3. **Données avec son** : trames fraîches, RMS > −75 dBFS → PCM_RECEIVING / DSP_PROCESSING.
4. **DSP réellement alimenté** : `framesConsumed > 0` et dernière consommation < 1500 ms.

## Diagnostic affiché

L'écran « Compatibilité audio externe » affiche : état réel du pipeline, session, état DSP, source, format/fréquence/canaux, latence estimée, trames PCM reçues, trames consommées DSP, âge de la dernière trame, RMS/crête PCM, occupation du ring, underruns, overruns, permissions, consentement. Le bouton diagnostic produit un texte local (aucune donnée personnelle, aucun enregistrement audio, aucun réseau ; l'application n'a pas la permission INTERNET).

## Limites

- Le RMS affiché est celui du dernier bloc reçu (~11 ms) : il peut fluctuer fortement.
- La latence estimée n'inclut ni la latence AudioTrack, ni le buffer audio Android, ni le Bluetooth ; la latence réelle n'est pas mesurée.
- Les compteurs sont remis à zéro à chaque nouvelle session.
- Validation : **JVM ONLY** pour la machine à états ; **NOT VERIFIED** sur appareil.
