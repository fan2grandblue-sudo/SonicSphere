# Compatibilité audio Android — ce qui est possible, ce qui ne l'est pas

Ce document décrit précisément les limites d'Android et ce que Sonic Sphere fait à chaque niveau. Il ne confond jamais **capture**, **traitement** et **réinjection**. Les faits proviennent de la documentation officielle Android (consultée en décembre 2026, sources citées) ; aucune vérification sur appareil n'a pu être faite dans l'environnement de développement.

## 1. Les trois niveaux

| Niveau | Description | État dans Sonic Sphere |
|---|---|---|
| **A. Audio interne** | Flux produit ou lu par Sonic Sphere (synthé de démo, sinusoïde, WAV importé) | **Implémenté** — c'est le chemin de validation du moteur. Statut : IMPLÉMENTÉ MAIS NON VALIDÉ (pas de test sur appareil ; parseur WAV et sources testables en JVM). |
| **B. Sources externes compatibles** | Capture autorisée du son de certaines applications via `AudioPlaybackCapture`, puis traitement et réinjection | **Implémenté en bêta** — `ExternalCapture` + `EngineHub`. Statut : IMPLÉMENTÉ MAIS NON VALIDÉ. Consentement obligatoire à chaque session. |
| **C. Traitement système global** | Améliorer tout le son du téléphone, quelle que soit l'application | **NON FOURNI.** Android n'offre aucun mécanisme officiel à une application ordinaire pour s'insérer dans la sortie audio système. Sonic Sphere ne prétend jamais le faire. |

Pas de root, pas de contournement de DRM, de sandbox ou de permission. Aucun procédé de ce type n'est utilisé.

## 2. AudioPlaybackCapture (Android 10 / API 29+)

Sources : documentation Android « Capture video and audio playback » (`developer.android.com/media/platform/av-capture`), `AudioPlaybackCaptureConfiguration`, `AudioRecord.Builder`, `MediaProjectionManager`.

### 2.1 Conditions cumulatives

Pour qu'une application source soit capturable, il faut **toutes** ces conditions :

1. **Permission** `RECORD_AUDIO` accordée à Sonic Sphere.
2. **Consentement utilisateur** via la boîte de dialogue système `MediaProjectionManager.createScreenCaptureIntent()` (projection d'écran ; il n'existe pas de dialogue de consentement audio seul dans les API ciblées). Depuis Android 14, ce consentement est requis **à chaque session** ; un `Intent` de consentement mis en cache ou un `MediaProjection` réutilisé lève `SecurityException`.
3. **Même profil utilisateur** que l'application source.
4. L'application source doit lire avec un usage parmi **`USAGE_MEDIA`, `USAGE_GAME`, `USAGE_UNKNOWN`**. Les usages `VOICE_COMMUNICATION`, notifications, alarmes, système, assistant et appels ne sont pas capturables (les appels cellulaires exigent une permission privilégiée `CAPTURE_AUDIO_OUTPUT`).
5. La politique de capture effective de la source doit être **`ALLOW_CAPTURE_BY_ALL`** et son manifeste `android:allowAudioPlaybackCapture` doit être `true` ou absent (une application ciblant l'API 28 ou moins doit l'activer explicitement).

Politiques de capture (la plus restrictive s'applique) :

| `allowAudioPlaybackCapture` (manifeste) | Politique du lecteur | Résultat |
|---|---|---|
| `true` | `ALLOW_CAPTURE_BY_ALL` | capturable par toute application |
| `true` | `ALLOW_CAPTURE_BY_SYSTEM` | système uniquement |
| `true` | `ALLOW_CAPTURE_BY_NONE` | non capturable |
| `false` | toutes | système uniquement (ou aucune si `BY_NONE`) |

Une application source peut donc **refuser** la capture : Sonic Sphere reçoit alors du silence et ne peut pas le savoir avec certitude (aucune API ne liste les applications capturables). L'interface l'explique et affiche « Capture active (bêta) » sans promettre que tel ou tel lecteur est capturé.

### 2.2 DRM et contenus protégés

La documentation officielle consultée liste les critères d'éligibilité ci-dessus (usage, politique, manifeste, profil). Elle n'énonce pas explicitement que tout flux DRM est automatiquement exclu. En pratique, les applications de contenu protégé désactivent souvent la capture ou utilisent des chemins protégés. **Conclusion honnête** : Sonic Sphere ne contourne aucune protection DRM et ne peut pas garantir la capture d'un flux protégé ; considérez qu'un contenu DRM-protégé n'est pas capturable.

### 2.3 Capture ≠ remplacement : écho, double audio, focus

- `AudioPlaybackCapture` renvoie une **copie PCM** du flux ; l'application source **continue de jouer son propre son** sur la sortie. Il n'existe aucune API publique pour couper ou remplacer le son original.
- Le chemin complet est : source → `AudioRecord` (tampon de capture) → anneau Sonic Sphere → DSP → `AudioTrack` (tampon de sortie) → sortie. Le résultat traité arrive **en retard** par rapport au son original, avec un décalage variable selon l'appareil et la sortie (surtout Bluetooth). Les deux sons se superposent : **risque d'écho, de double audio et de filtrage en peigne**. C'est une limite intrinsèque de l'approche, pas un défaut réglable dans cette alpha.
- L'`AcousticEchoCanceler` d'Android traite l'écho acoustique du micro dans les appels : il **n'annule pas** ce doublon.
- **Focus audio** : si Sonic Sphere demande le focus (`AUDIOFOCUS_GAIN`), une application source bien élevée doit se mettre en pause ou baisser son volume, ce qui peut arrêter… le son capturé. Inversement, une autre application peut faire perdre le focus à Sonic Sphere (le hub met alors la lecture en pause).
- **Auto-capture** : la sortie de Sonic Sphere utilise `CAPTURE_POLICY_BY_NONE` et la capture exclut son propre UID (`excludeUid(Process.myUid())`) : il n'y a pas de boucle de recapture.

### 2.4 Latence

- Android indique que `AudioPlaybackCapture` n'affecte pas la latence de l'application dont le son est capturé. Cela **ne signifie pas** que le trajet capture → DSP → réinjection est faible latence.
- Aucune API Android ne donne la latence réelle de bout en bout d'un tel trajet ; les drapeaux matériels (`FEATURE_AUDIO_LOW_LATENCY` ≤ 45 ms en sortie continue, `FEATURE_AUDIO_PRO` ≤ 20 ms en aller-retour) ne la bornent pas.
- **Aucune mesure de latence de bout en bout n'a été faite** dans cette alpha. Le seul chiffre affiché (`estimatedLatencyMs`) est une estimation de la sortie `AudioTrack` (`latency` de la piste + taille du tampon), pas la latence de capture.

### 2.5 Évolutions Android 14 / 15 / 16

- **Android 14** : consentement par session ; `MediaProjection` à usage unique ; service de premier plan `mediaProjection` obligatoire, démarré **avant** `getMediaProjection()` (sinon `SecurityException`). C'est l'ordre implémenté dans `AudioService` (`ACTION_START_CAPTURE`).
- **Android 15** : une puce dans la barre d'état permet d'arrêter la projection ; la projection s'arrête aussi à l'extinction de l'écran. `MediaProjection.Callback.onStop()` est enregistré par `ExternalCapture` pour arrêter proprement la capture (sinon silence). Impossible de démarrer un service `mediaProjection` depuis `BOOT_COMPLETED`.
- **Android 16** : aucun changement spécifique à `AudioPlaybackCapture` relevé dans les pages de comportement ciblées. L'API 37 introduit des options de consentement audio (`MediaProjectionConfig.setAudioRequested()`) non utilisées ici (hors cible 35).

## 3. Services de premier plan (Android 14+, cible 35)

| Type | Permission requise | Prérequis | Utilisation dans Sonic Sphere |
|---|---|---|---|
| `mediaPlayback` | `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | aucun prérequis spécial ; pas de lancement depuis `BOOT_COMPLETED` (cible 35) | lecture continue en arrière-plan, focus audio |
| `mediaProjection` | `FOREGROUND_SERVICE_MEDIA_PROJECTION` | consentement `createScreenCaptureIntent()` obtenu, service démarré en premier plan **avant** `getMediaProjection()` | capture externe uniquement |

- `AudioService` déclare `android:foregroundServiceType="mediaPlayback|mediaProjection"` et démarre avec `mediaPlayback` en fonctionnement normal. Pour la capture, il appelle `startForeground` avec les deux types puis `EngineHub.onCaptureServiceReady(resultCode, data)`.
- Depuis Android 12, un service de premier plan ne peut pas être démarré depuis l'arrière-plan sans exemption : l'application démarre le service depuis une action visible de l'utilisateur (bouton Lecture, capture, widget, overlay).
- Depuis Android 15 (cible 35), demander le focus audio exige d'être l'application au premier plan **ou** d'exécuter un service de premier plan : c'est pourquoi `ensureService()` est appelé avant `requestAudioFocus()`.
- **Notifications** : Android 13+ exige `POST_NOTIFICATIONS` (permission d'exécution) pour afficher la notification ; le service de premier plan démarre même si l'utilisateur refuse, mais la notification n'apparaît pas dans le tiroir. L'application ne se fie jamais à la notification pour connaître l'état du service.

## 4. Sortie audio, format et latence

- Sortie : `AudioTrack` en mode flux, 48 kHz, stéréo, PCM flottant 32 bits si `getMinBufferSize` le permet, sinon PCM 16 bits. Taille de tampon : `max(minBuffer, 2 blocs de 256 échantillons)`.
- `AudioAttributes` : `USAGE_MEDIA`, `CONTENT_TYPE_MUSIC`, `CAPTURE_POLICY_BY_NONE`.
- `PERFORMANCE_MODE_LOW_LATENCY` est demandé si l'option est active ; c'est une **demande** que le système peut ignorer (surtout avec effets ou rééchantillonnage). `AudioTrack.performanceMode` indique si le mode a été accordé ; l'information est affichée dans le diagnostic.
- **Bluetooth A2DP** : aucune garantie de faible latence. La latence Android côté sortie est souvent de l'ordre de 30 à 100 ms, et la majeure partie vient du casque ; des rapports récents (2026) mesurent 250–320 ms sur certains appareils. Pour la capture externe, le Bluetooth rend le décalage avec le son original encore plus audible. À utiliser de préférence en filaire pour la capture.
- **Détection des sorties** : `AudioManager.getDevices(GET_DEVICES_OUTPUTS)` + `AudioDeviceCallback` (ajout/retrait). Types reconnus : haut-parleur/écouteur intégré → `SPEAKER` ; filaire/casque → `WIRED` ; Bluetooth (A2DP, BLE) → `BLUETOOTH` ; USB → `USB`. Android ne révèle pas le **modèle** exact du casque de façon fiable : Sonic Sphere ne prétend jamais identifier un modèle ; il affiche le type et, si Android le fournit, le nom produit exposé (`ProductName`).
- Le mode `HEADPHONE_ADAPT` adapte ses couches au type détecté (ou à la sortie forcée manuellement dans les réglages).
- **Changement de route en cours de lecture** : `PlaybackThread` recrée la piste `AudioTrack` si une écriture échoue (périphérique retiré). La reconfiguration planifiée par `AudioRouting` n'est pas encore implémentée (voir `docs/ROADMAP.md`).

## 5. Permissions déclarées

| Permission | Type | Pourquoi | Quand |
|---|---|---|---|
| `FOREGROUND_SERVICE` | normale | service de premier plan | — |
| `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | normale | type `mediaPlayback` | — |
| `FOREGROUND_SERVICE_MEDIA_PROJECTION` | normale | type `mediaProjection` | — |
| `POST_NOTIFICATIONS` | dangereuse (Android 13+) | notification du service | demandée à la demande |
| `RECORD_AUDIO` | dangereuse | capture externe uniquement | demandée au moment de démarrer la capture |
| `SYSTEM_ALERT_WINDOW` | spéciale | overlay flottant | réglages Android dédiés, à l'initiative de l'utilisateur |

Aucune permission réseau (`INTERNET`, `ACCESS_NETWORK_STATE`) n'est demandée. Aucune permission de stockage : l'import WAV passe par le sélecteur système (SAF, `OpenDocument`).

## 6. Scénarios testés (et non testés)

| Scénario | Statut |
|---|---|
| Traitement DSP interne, bypass, modes, MIX, SMART, profils sur signaux synthétiques | Testé en JVM |
| Lecture `AudioTrack` réelle (synthé, sinusoïde, WAV) | **Non testée sur appareil** |
| Capture externe d'une application tierce (YouTube, Spotify, lecteur local…) | **Non testée** ; dépend de l'application source et de l'appareil |
| Comportement DRM | **Non vérifié** ; aucun contournement |
| Latence capture → sortie, écho perçu | **Non mesurés** |
| Changement de sortie (casque, Bluetooth) en cours de lecture | **Non testé sur appareil** |
| Service de premier plan, notification, consentement `MediaProjection` | **Non testés sur appareil** |
| Android 10, 11, 12, 13, 14, 15, 16 | Seule la compilation avec `compileSdk`/`targetSdk` 35 est vérifiée ; aucune exécution |

## 7. Sources principales

- https://developer.android.com/media/platform/av-capture
- https://developer.android.com/reference/android/media/audiofx/AudioPlaybackCaptureConfiguration
- https://developer.android.com/reference/android/media/projection/MediaProjectionManager
- https://developer.android.com/develop/background-work/services/fgs/service-types
- https://developer.android.com/media/optimize/audio-focus
- https://developer.android.com/reference/android/media/AudioTrack
- https://developer.android.com/develop/ui/views/appwidgets
- https://developer.android.com/about/versions/14/behavior-changes-14
- https://developer.android.com/about/versions/15/behavior-changes-15
- https://developer.android.com/about/versions/16/behavior-changes-16
- https://developer.android.com/develop/ui/views/notifications/notification-permission
- https://github.com/google/oboe/wiki/TechNote_BluetoothAudio
