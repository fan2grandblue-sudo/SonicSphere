# Fiabilité de la capture externe (v0.7.3.1-alpha01)

## API conservées (aucun contournement)

`MediaProjection` + `AudioPlaybackCaptureConfiguration` (usages MEDIA/GAME/UNKNOWN, UID propre exclu) + `AudioRecord` PCM 16 bits stéréo + service de premier plan `mediaPlayback|mediaProjection`. Aucun root, ADB, `appops`, DRM, ni accès privilégié à la sortie système.

## Défaut corrigé

En V0.7.3, l'écran assimilait « capture active » au démarrage d'`AudioRecord`. Or `AudioRecord` peut démarrer sans qu'aucune trame PCM n'arrive (application non capturable, silence de politique, erreur de routage).

## Machine à états réelle (`core/audio/CaptureReliability.kt`)

| État | Condition | Affichage |
|---|---|---|
| `INACTIVE` | session non ouverte | Capture inactive |
| `SESSION_STARTED` | `AudioRecord` démarré, aucune trame reçue | Session ouverte — aucun PCM reçu |
| `PCM_RECEIVING` | PCM frais (< 1500 ms), RMS > −75 dBFS, DSP pas encore consommateur | Flux reçu |
| `PCM_SILENT` | PCM frais, RMS ≤ −75 dBFS, DSP pas encore consommateur | Flux reçu — silence |
| `DSP_PROCESSING` | PCM frais **et** trames consommées par `ExternalCapture.read()` depuis < 1500 ms | Traitement DSP actif |
| `NO_AUDIO` | session ouverte, aucune trame fraîche depuis > 1500 ms | Aucun flux reçu |
| `ERROR` | erreur de capture / arrêt anormal | Erreur de capture |
| `UNSUPPORTED` | API ou format non pris en charge | Capture non prise en charge |

Un flux silencieux est du PCM valide : il n'est jamais classé « incompatible ». « DSP actif » exige une consommation réelle par le thread de lecture audio, elle-même déclenchée uniquement quand `sourceKind == EXTERNAL_CAPTURE` dans `PlaybackThread`.

## Ring buffer et concurrence

- Producteur : thread `sonic-capture` (priorité audio), lit `AudioRecord.read()` par blocs de 512 trames stéréo et pousse dans un ring de 96 000 trames (~2 s à 48 kHz) sous un verrou court.
- Consommateur : thread `sonic-playback` ; `read()` copie les trames disponibles, zéro-remplit le reste, incrémente `framesConsumed` et `lastConsumedAtMs` seulement si `copied > 0`. Aucune allocation, aucune E/S, aucun `join()` dans `read()`.
- Débordement : si le ring est plein, la trame la plus ancienne est jetée et `overrunFrames` est incrémenté ; la latence reste bornée à 2 s.
- Sous-alimentation : `underrunFrames` compte les trames manquantes comblées par des zéros.
- Arrêt/remplacement : `stop()` marque `stopRequested`, stoppe `AudioRecord`, retire le callback `MediaProjection`, joint le thread (600 ms max), libère `AudioRecord` ; le thread vérifie `record === rec` pour ne pas écraser une nouvelle session. `onProjectionStopped` et `failFromReader` notifient `STOPPED` et coupent la source externe.
- Télémétrie : compteurs et niveaux sont calculés côté thread capture (RMS/crête sur le bloc reçu, ~512 trames) ou sous le verrou court ; aucune donnée audio n'est conservée ni transmise.

## Différence avec V0.7.3

- `CaptureTelemetry` ajoute : overruns, trames consommées, occupation/capacité du ring, RMS, crête, horodatage dernière trame, horodatage dernière consommation.
- `EngineHub.captureStage()` et `captureSnapshot()` exposent l'état dérivé ; l'écran et le diagnostic utilisent `CaptureReliability.label(stage)`.
- `isDspReallyActive` n'est vrai qu'en `DSP_PROCESSING`.

## Validation

- **JVM ONLY** : `V0731StabilizationTest.captureStagesAreDistinct` et `silentPcmIsNotIncompatible` couvrent tous les états, les délais, le silence valide et le cas « session ouverte sans PCM ».
- **NOT VERIFIED** : réception PCM réelle avec Musicolet/streaming, comportement ring en charge, révocation Android 15, latence réelle (aucun appareil).
- **BLOCKED** : identité de l'application source (non exposée par l'API publique) ; suppression du son original (pas d'API publique sans privilège).
