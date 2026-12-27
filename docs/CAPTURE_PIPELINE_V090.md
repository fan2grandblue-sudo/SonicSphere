# Chaîne de capture externe — Sonic Sphere v0.9.0-alpha01

**Date :** 27 décembre 2026 · Voir aussi [AUDIT_CAPTURE_V090.md](AUDIT_CAPTURE_V090.md)

## 1. Vue d'ensemble

```
Demande utilisateur (UI)
  → EngineHub.requestExternalCapture(resultCode, data)      [RESULT_OK obligatoire]
  → AudioService ACTION_START_CAPTURE                        [FGS type mediaProjection]
  → CaptureController.start(projection, 48000 Hz)            [callback AVANT AudioRecord]
       MediaProjection.Callback.onStop → interruption propre
       AudioRecord (AudioPlaybackCaptureConfiguration, PCM 16 bits stéréo 48 kHz)
  → boucle de lecture (thread de capture) → tampon → PlaybackThread
  → EngineHub.tick() : source EXTERNAL_CAPTURE → EngineCore.render() → AudioTrack
  → SmartEngine analyse le PCM pré-DSP (capture incluse)
  → journal CaptureJournal (anneau 160 lignes, sans audio, non persisté)
```

## 2. Autorisation et consentement

- `mediaProjectionConsentIntent(mpm)` : à partir d'API 34,
  `mpm.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())` ; avant,
  `createScreenCaptureIntent()`. Toutes les UI (Appareils, Outils/ExternalAudio, Diagnostic)
  passent par cette fonction.
- `EngineHub.requestExternalCapture` refuse tout `resultCode != Activity.RESULT_OK` : le
  consentement est toujours redemandé par Android à chaque nouvelle session (aucune réutilisation
  d'un jeton expiré).
- `RECORD_AUDIO` reste nécessaire (exigence Android pour `AudioPlaybackCaptureConfiguration`).
  Aucune autre permission n'est ajoutée (ni Notification Listener, ni Usage Access).

## 3. Service de capture

- `AudioService` est démarré en premier plan avec le type `mediaProjection` (Android 10+).
- En cas de refus (restriction de démarrage en arrière-plan, Android 14–16, etc.), le service
  **n'utilise pas** de type de secours pour la capture : il renvoie l'exception exacte
  (`lastForegroundError`) et `EngineHub` notifie l'UI (`onCaptureServiceRefused`). Aucun
  `AudioRecord` n'est ouvert sans service confirmé.
- La libération de la projection (`MediaProjection.stop()`) et du service est faite dans
  `stopExternalCapture`, qui arrête aussi la lecture (pas de bascule vers la démo).

## 4. `AudioRecord`

- Configuration : `AudioPlaybackCaptureConfiguration.Builder(projection)` avec
  `USAGE_MEDIA`, `USAGE_GAME`, `USAGE_UNKNOWN` (aucun filtre UID).
- Format : PCM 16 bits, stéréo, 48 kHz ; taille de tampon calculée à partir de
  `getMinBufferSize` avec marge, lecture par blocs de 256 trames.
- Callback `MediaProjection.Callback` enregistré **avant** la création d'`AudioRecord` : un arrêt
  de projection est détecté immédiatement et remonte un message explicite.
- Erreurs et interruptions : `AudioRecord` non initialisé, code d'erreur de lecture, arrêt de
  projection, arrêt demandé par l'utilisateur → états distincts dans `CaptureController` et dans
  la télémétrie (`recording`, `lastError`, `firstFrameAtMs`, `lastNonSilentAtMs`).
- Le thread de capture ne bloque jamais le thread audio : il alimente un tampon borné consommé
  par la boucle de lecture.

## 5. Focus audio et cycle de vie

- En `EXTERNAL_CAPTURE`, Sonic Sphere **ne demande ni n'abandonne** le focus audio et ignore les
  pertes de focus : il ne met plus en pause l'application qu'il capture.
- La lecture est démarrée sans focus dans ce mode ; l'arrêt de la capture arrête la lecture.
- La télémétrie PCM (trames reçues, RMS, pic, trames non silencieuses, trames consommées) est
  mise à jour par le thread de capture et par le thread audio (horodatages de rendu DSP et
  d'écriture de sortie).

## 6. Diagnostic en 9 étapes (`core/audio/CaptureDiagnostics.kt`)

`CaptureDiagnosticsEngine.assess(CaptureDiagInput)` est une fonction pure, testée sur JVM
(`V090CaptureDiagnosticsTest`, 11 tests). Entrées principales : consentement, service, erreurs,
`AudioRecord`, trames reçues/consommées, RMS, pic, horodatages (début, dernière trame, dernier
rendu DSP, dernière écriture de sortie), activité de lecture anonyme.

| Étape | Condition OK |
|---|---|
| 1. Consentement MediaProjection | accordé (`RESULT_OK`) |
| 2. Service de capture | premier plan `mediaProjection` confirmé, sans erreur |
| 3. Initialisation `AudioRecord` | initialisé, sans erreur |
| 4. Capture active | `AudioRecord` en cours de lecture |
| 5. PCM reçu | trames > 0 et dernière trame fraîche |
| 6. Signal non silencieux | RMS > −75 dBFS et trames non silencieuses > 0 |
| 7. PCM transmis au DSP | trames consommées fraîches |
| 8. Signal traité | rendu DSP frais avec pic |
| 9. Sortie audio | écriture de sortie fraîche, `AudioTrack` prêt, pic > 0,0002 |

Un horodatage plus vieux que le seuil (1,5 s ; 2 s pour la sortie) est WAITING ou FAILED, jamais OK.
« ACTIF » n'est affiché que pour le verdict `DSP_ACTIVE`.

## 7. Lecteurs anonymes (`audio/PlaybackMonitor.kt`)

`PlaybackMonitor.snapshot()` lit `AudioManager.activePlaybackConfigurations` (API publique, sans
permission) et produit `PlaybackActivity` : nombre de lecteurs visibles, en lecture, usage
média/jeu, capture autorisée ou bloquée par politique. Aucune identité d'application n'est
exposée ni demandée. Le résumé sert à distinguer :

- `WAITING_FOR_PCM` + « aucun lecteur actif détecté » → lancer la lecture dans l'application ;
- `WAITING_FOR_PCM` + « un lecteur joue » → l'application refuse la capture ou le partage ne couvre
  pas l'écran ; aucun contournement n'est tenté.

## 8. Journal technique et vie privée

`CaptureJournal` conserve en mémoire un anneau de 160 lignes horodatées (états, compteurs, erreurs,
aucun échantillon audio). Il n'est jamais écrit sur disque, n'est pas envoyé sur le réseau
(aucune permission `INTERNET`) et peut être vidé depuis le diagnostic. Le rapport copiable de
l'écran de capture contient le verdict, les 9 étapes, les lecteurs anonymes et le journal.

## 9. Limites

- La capture dépend d'`AudioPlaybackCapture` : les applications qui l'interdisent restent non
  capturables par API publique.
- Aucune identification d'application source n'est possible sans permission sensible, et aucune
  n'est ajoutée.
- **Aucun test Android/Pixel 6a** de cette chaîne n'a été exécuté dans l'environnement de travail.
