# Audit de la capture audio externe — Sonic Sphere v0.9.0-alpha01

**Date :** 27 décembre 2026 · **Base :** `v0.8.0-alpha01` (`688adfc`) · **Branche :** `v0.9.0-alpha01`

## 1. Périmètre et méthode

Audit du code réel de la chaîne de capture externe (MediaProjection → service de premier plan →
`AudioRecord` → PCM → `EngineHub` → DSP → sortie), motivé par le constat sur Pixel 6a (Android 16) :
YouTube et Musicolet ne sont pas détectés, et « Aucun flux traité » s'affiche même pendant une lecture.

Chaque anomalie est classée par niveau de preuve :

- **CODE** : défaut démontré par la lecture du code source (avant/après).
- **COMPILÉ** : correctif compilé (`assembleDebug`, `assembleRelease`).
- **TESTÉ JVM** : couvert par un test JVM (`V090CaptureDiagnosticsTest`, `V0731StabilizationTest`).
- **NON TESTÉ APPAREIL** : aucun téléphone ni émulateur dans l'environnement de travail.

> **Constat honnête :** le symptôme « Aucun flux traité » n'a **pas** été reproduit sur appareil.
> Les défauts ci-dessous sont réels dans le code v0.8 et peuvent expliquer le symptôme. La part
> restante dépend des applications sources et doit être confirmée sur Pixel 6a avec le diagnostic
> en 9 étapes (section 5).

## 2. Défauts trouvés et corrections

| # | Défaut dans v0.8 | Effet observable | Correction v0.9 | Preuve | Statut |
|---|---|---|---|---|---|
| C1 | `requestExternalCapture(resultCode, data)` ne vérifiait pas `resultCode == Activity.RESULT_OK` ; l'intent utilisait `createScreenCaptureIntent()` sans forcer l'écran par défaut sur API 34+ | Consentement refusé ou annulé pouvait être traité comme accordé ; sur Android 14–16 le sélecteur système pouvait capturer une autre cible | Vérification stricte `RESULT_OK` ; `mediaProjectionConsentIntent(mpm)` utilise `MediaProjectionConfig.createConfigForDefaultDisplay()` à partir de l'API 34 | `EngineHub.requestExternalCapture`, `CaptureController.mediaProjectionConsentIntent`, `ToolsScreensV073`, `DevicesScreen` | CODE, COMPILÉ, TESTÉ JVM (partiel) |
| C2 | `AudioService` pouvait démarrer `ACTION_START_CAPTURE` avec le type de service de premier plan `mediaPlayback` en secours si `mediaProjection` était refusé, sans remonter l'échec | Service « existant » mais `getMediaProjection()` refuse (Android 14+ exige un FGS `mediaProjection` actif) : `SecurityException` ou capture morte, état affiché actif à tort | Aucun secours pour la capture (`allowPlaybackFallback = false`) ; le service refuse et renvoie l'exception exacte ; `EngineHub` enregistre `serviceError`, prévient l'UI (`onCaptureServiceRefused`) et n'ouvre pas `AudioRecord` | `AudioService.kt`, `EngineHub.beginCaptureInternal` | CODE, COMPILÉ, TESTÉ JVM (partiel) |
| C3 | Callback `MediaProjection.Callback` enregistré **après** la configuration et la création d'`AudioRecord` | Arrêt de la projection (verrouillage, « Arrêter le partage ») manqué ; `AudioRecord` continuait sur une session morte | Callback enregistré **avant** la configuration et `AudioRecord` ; `onStop` interrompt la session avec un message explicite | `CaptureController.kt` | CODE, COMPILÉ |
| C4 | En mode `EXTERNAL_CAPTURE`, `EngineHub` demandait / abandonnait le focus audio et `startPlayback` exigeait le focus | Depuis Android 12, prendre le focus met en pause l'application source (YouTube, Musicolet) : Sonic Sphere coupait la lecture qu'il voulait capturer → silence réel | Aucune demande ni abandon de focus en capture ; pertes de focus ignorées en capture ; lecture démarrée sans focus dans ce mode | `EngineHub` (`requestAudioFocus`, `abandonAudioFocus`, `onFocusLoss`, `startPlayback`) | CODE, COMPILÉ |
| C5 | L'arrêt de la capture relançait la lecture de démonstration | Après « Arrêter la capture », l'orbe / l'overlay paraissait encore actif sur un flux qui n'existait plus | Arrêter la capture arrête la lecture (pas de bascule démo) | `EngineHub.stopExternalCapture` | CODE, COMPILÉ |
| C6 | `CaptureReliability` ne distinguait pas un flux silencieux d'un flux réellement traité | Des trames PCM silencieuses (zéro) comptaient comme « DSP actif » | États distincts `DSP_PROCESSING` et `DSP_SILENT` ; `isDspReallyActive()` n'est vrai que pour `DSP_PROCESSING` | `core/audio/CaptureReliability.kt`, `V0731StabilizationTest`, `V090CaptureDiagnosticsTest` | CODE, COMPILÉ, TESTÉ JVM |
| C7 | Aucune observation de l'activité de lecture côté Android | Impossible de dire « aucun lecteur ne joue » ou « un lecteur joue mais refuse la capture » | `PlaybackMonitor` lit `AudioManager.activePlaybackConfigurations` (API publique, anonyme, **aucune permission**) : usage, lecture/en pause, `allowedCapturePolicy` seulement | `audio/PlaybackMonitor.kt`, `CaptureDiagnostics.kt` | CODE, COMPILÉ, TESTÉ JVM |
| C8 | Indicateur « Aucun flux traité » unique, sans étape fautive | L'utilisateur ne pouvait pas savoir où la chaîne cassait | Diagnostic en 9 étapes distinctes + verdict explicite + conseil + journal technique (anneau de 160 lignes, jamais persisté, sans échantillons audio) | `core/audio/CaptureDiagnostics.kt`, `ToolsScreensV073`, `DevicesScreen`, `DiagnosticsScreen` | CODE, COMPILÉ, TESTÉ JVM |

## 3. Causes racines probables du symptôme

1. **C4 (focus audio)** : en v0.8, Sonic Sphere pouvait mettre en pause le lecteur qu'il capturait au
   moment du démarrage ou de la reprise. Le flux reçu devenait alors réellement silencieux.
2. **C2 (service de capture)** : sur Android 14–16, un service de premier plan du mauvais type ne
   permet pas d'obtenir `MediaProjection`. La capture échouait sans message clair.
3. **Politique de capture des applications sources** : YouTube ou Musicolet peuvent refuser la
   capture (`AudioAttributes.setAllowedCapturePolicy(ALLOW_CAPTURE_BY_SYSTEM)` ou usage non
   capturable). Aucune API publique ne permet de passer outre. Cette cause ne peut être distinguée
   des précédentes **que sur appareil**, avec le diagnostic en 9 étapes.

## 4. Identification des applications

- **Aucune identification d'application n'est ajoutée.** L'API publique
  `AudioManager.activePlaybackConfigurations` renvoie une liste **anonymisée** : ni UID, ni paquet,
  ni identité ; seuls l'usage, l'état lecture/pause et `allowedCapturePolicy` sont disponibles.
- `MediaSessionManager` peut décrire des sessions de lecture, mais **ne capture aucun audio** et
  exige une permission (Notification Listener) pour lire les métadonnées des autres applications.
- **Aucune permission Notification Listener ou Usage Access n'est demandée.** La nécessité n'est pas
  démontrée : ces permissions ne débloqueraient ni le PCM ni la sortie audio.
- Aucun contournement DRM, aucune interception de politique de capture, aucune modification de
  `AudioAttributes` des applications tierces.

## 5. Diagnostic en 9 étapes

Étapes distinctes (`CaptureStep`) :

1. Autorisation MediaProjection (consentement `RESULT_OK`).
2. Service de capture (`mediaProjection`) démarré et confirmé.
3. Initialisation `AudioRecord` (`RECORD_AUDIO`, format, taille de tampon, erreur éventuelle).
4. Capture active (`AudioRecord` en lecture).
5. Échantillons PCM reçus (trames > 0, horodatage frais).
6. Signal non silencieux (RMS > −75 dBFS).
7. PCM transmis au moteur DSP (trames consommées par le thread audio).
8. Signal traité par le DSP (rendu frais, pic de sortie).
9. Sortie audio fonctionnelle (écriture `AudioTrack` fraîche, pic audible).

Verdicts (`CaptureVerdict`) : `INACTIVE`, `NEEDS_PERMISSION`, `STARTING`, `WAITING_FOR_PCM`,
`INTERRUPTED`, `PCM_STOPPED`, `SILENT_PCM`, `PCM_NOT_PROCESSED`, `DSP_ACTIVE`, `NO_OUTPUT`,
`ERROR`, `UNSUPPORTED`.

Règles de fraîcheur : un horodatage ancien (défaut 1,5 s ; 2 s pour la sortie) ne compte jamais comme
traité. `DSP_ACTIVE` exige : trame fraîche **et** non silencieuse **et** consommée **et** rendue par
le DSP **et** sortie fraîche avec pic > 0,0002.

Détail complet de la chaîne : [CAPTURE_PIPELINE_V090.md](CAPTURE_PIPELINE_V090.md).

## 6. Matrice de tests par application (Pixel 6a / Android 16)

**Aucun test sur appareil n'a été exécuté** (pas de téléphone ni d'émulateur dans l'environnement).
Le tableau fixe ce qui doit être mesuré et le résultat attendu.

| Application | Identifiée ? | Lecture détectée (anonyme) | Capture autorisée | PCM reçu | Non silencieux | DSP confirmé | Effets audibles |
|---|---|---|---|---|---|---|---|
| YouTube | Non (API publique) | **NON TESTÉ** — `activePlaybackConfigurations` doit voir « lecture » usage média | **NON TESTÉ** — dépend de la politique de YouTube (souvent refus) | **NON TESTÉ** | **NON TESTÉ** | **NON TESTÉ** | **NON TESTÉ** |
| Musicolet | Non (API publique) | **NON TESTÉ** | **NON TESTÉ** | **NON TESTÉ** | **NON TESTÉ** | **NON TESTÉ** | **NON TESTÉ** |
| Lecteur local supplémentaire (ex. fichier PCM Sonic Sphere) | Non | **NON TESTÉ** | **NON TESTÉ** | **NON TESTÉ** | **NON TESTÉ** | **NON TESTÉ** | **NON TESTÉ** |
| Navigateur | Non | **NON TESTÉ** | **NON TESTÉ** | **NON TESTÉ** | **NON TESTÉ** | **NON TESTÉ** | **NON TESTÉ** |
| Application `USAGE_MEDIA` | Non | **NON TESTÉ** | **NON TESTÉ** | **NON TESTÉ** | **NON TESTÉ** | **NON TESTÉ** | **NON TESTÉ** |
| Application `USAGE_GAME` (ou autre usage pertinent) | Non | **NON TESTÉ** | **NON TESTÉ** | **NON TESTÉ** | **NON TESTÉ** | **NON TESTÉ** | **NON TESTÉ** |

Si une application refuse la capture, le verdict attendu est `WAITING_FOR_PCM` avec l'analyse
« un lecteur joue mais aucun PCM n'arrive » : la limitation vient de l'application source ou
d'Android, pas d'un contournement de Sonic Sphere.

## 7. Ce qui reste à vérifier sur Pixel 6a

1. Demander la capture et noter les 9 étapes pour YouTube, Musicolet, un navigateur, un jeu.
2. Si verdict `WAITING_FOR_PCM` : vérifier que la lecture n'est pas mise en pause par Sonic Sphere
   (C4 corrigé) et que l'application source autorise la capture.
3. Si verdict `SILENT_PCM` : volume source, protection DRM éventuelle.
4. Si verdict `PCM_NOT_PROCESSED` ou `NO_OUTPUT` : lire le journal technique et la sortie audio.
5. Rappel : le son source continue d'être joué par l'application ; la copie traitée s'ajoute
   (écho possible si les deux sortent sur le même appareil).
