# Capture audio externe et overlay — limites, messages et état V0.8

> Version **0.8.0-alpha01**. Ce document décrit ce qui est **implémenté** dans le code, ce qui
> a été **vérifié en JVM**, et ce qui reste **non vérifié sur appareil** (aucun téléphone ni
> sortie audio dans l'environnement). Aucune capture universelle n'est promise.

## 1. Voies de capture d'une autre application

| Voie | Prérequis Android | Ce que la plateforme autorise | Ce que l'application ne peut pas faire |
|---|---|---|---|
| **AudioPlaybackCapture** (API 29+) | Consentement explicite de l'utilisateur (`MediaProjection`) ; l'application source doit autoriser la capture (`allowAudioPlaybackCapture=true`, `targetSdk ≥ 29`, politique `ALLOW_CAPTURE_BY_ALL` ou `SYSTEM`) | Capturer l'audio d'une application qui **autorise** la relecture par capture | Forcer la capture d'une application qui l'interdit (`ALLOW_CAPTURE_BY_NONE` ou `usage` exclu : communications, sons système masqués) |
| **MediaProjection audio** (API 34+) | Consentement utilisateur par session | Enregistrement de l'audio du système selon la politique | Capturer les flux protégés (`DRM`, `USAGE_CALL`), ou les apps qui se déclarent non capturables ; pas de capture continue sans session active |
| Applications typiques | — | Les lecteurs locaux et la plupart des lecteurs de musique/streaming grand public autorisent selon leur politique et leur version | Spotify, YouTube, jeux, apps de banque/paiement : comportement **variable** ; certains bloquent ou renvoient du silence. **Non testés ici** |

### Ce qui est implémenté
- Demande de consentement `MediaProjection` avant toute capture, avec message expliquant que
  l'audio dépend des applications sources.
- Statuts explicites de capture (`captureStatus`, `captureMessage`) exposés à l'interface.
- Détection des cas d'échec/refus et messages correspondants, sans relance automatique.
- Aucun contournement : pas de tentative de capturer les flux interdits, pas de service caché.
- La capture passe par le même `PcmDspStage` que la lecture locale (donc les modes, MIX et
  SMART s'appliquent au flux capturé quand il est disponible).

### Messages prévus (extraits du code)
- Consentement refusé : la capture ne démarre pas, l'application reste utilisable en lecture
  locale ou générateur interne.
- Application source qui interdit la capture : le message indique que l'application source
  bloque la capture et invite à utiliser une source autorisée ; le flux peut être silencieux.
- Fin de partage d'écran / session : la capture s'arrête et l'état revient à l'état réel.
- Dans l'interface Paramètres, la carte de capture distingue l'état réel (active, refusée,
  indisponible, permission requise) et rappelle que la compatibilité dépend des applications.

### Statut de validation
- **JVM** : `CaptureReliability` et les messages sont couverts par les tests existants
  (`V0731`, `V074`) ; les tests V0.8 ne modifient pas la capture.
- **Appareil (Pixel 6a)** : **NON VÉRIFIÉ** — Spotify, YouTube, lecteurs locaux, applications
  musicales, jeux, haut-parleurs, Bluetooth, casque filaire n'ont pas pu être testés.
- **Documentation** : limites détaillées dans `ANDROID_AUDIO_CAPTURE_RESEARCH_V073.md`,
  `EXTERNAL_AUDIO_COMPATIBILITY_V073.md`, `EXTERNAL_CAPTURE_RELIABILITY_V0731.md`.

## 2. Overlay facultatif

### Restriction Android 16 (Pixel 6a) — ce que dit le guide
- Sur Android 16, les **paramètres sensibles** (« Afficher par-dessus les autres
  applications ») sont restreints pour les applications installées depuis des sources non
  fiables (sideload), via les protections contre les contournements d'interface (Enhanced
  Confirmation Mode / restricted settings).
- **Aucun contournement n'est tenté** par Sonic Sphere.
- Voies légitimes : installation via un magasin d'applications (Google Play, F-Droid/Magasin
  selon politique), ou déverrouillage manuel prévu par Android si l'utilisateur y a droit —
  l'application se contente d'ouvrir la page système et d'expliquer.

### Comportement V0.8 (corrigé)
1. **Overlay facultatif** : aucune dépendance entre le moteur audio et l'overlay ; l'application
   fonctionne pleinement sans lui.
2. **Permission d'abord** : si « Afficher par-dessus » n'est pas accordée, le hub n'active rien,
   affiche la raison et ouvre les réglages système.
3. **Jamais « actif » avant confirmation** :
   - `setOverlayEnabled(true)` passe par un état **`overlayStarting = true`** (« DÉMARRAGE… »)
     et `overlayEnabled = false` ;
   - `OverlayService` ne signale le succès (`hub.onOverlayServiceState(true)`) qu'**après**
     `showOverlay()` et le démarrage des collecteurs ;
   - en cas de permission absente, de refus système ou d'échec d'affichage, le service appelle
     `onOverlayServiceState(false, message)` avec un message explicite (permission retirée ou
     restriction système, par exemple Android 16) ; l'état revient à « INACTIF » avec le message.
4. **Dégradation propre** : si Android refuse le démarrage du service de premier plan
   (`ForegroundServiceStartNotAllowedException` ou autre), l'exception est capturée, l'état
   reste inactif et un message clair est affiché ; l'application n'est pas bloquée.
5. **Carte Overlay (Paramètres)** : états « PERMISSION REQUISE », « DÉMARRAGE… », « ACTIF »,
   « INACTIF » ; rappel de la restriction Android 16 et de l'absence de contournement ; le
   bouton reste utilisable pour arrêter un démarrage ou un overlay actif.
6. **Fermeture par l'utilisateur** : `onOverlayClosedByUser()` remet `overlayEnabled` et
   `overlayStarting` à faux.

### Fichiers concernés
- `app/src/main/java/com/sonicsphere/overlay/OverlayService.kt` : service de premier plan
  `specialUse`, vérification `Settings.canDrawOverlays`, `showOverlay()`, collecteurs, appels
  `onOverlayServiceState`.
- `app/src/main/java/com/sonicsphere/service/EngineHub.kt` : `overlayStarting`,
  `setOverlayEnabled`, `onOverlayServiceState`, `onOverlayClosedByUser`, `HubState`.
- `app/src/main/java/com/sonicsphere/ui/PlasmaScreen.kt` : export JSON `overlayStarting`.
- `app/src/main/assets/plasma/bridge.js` : `renderOverlayCard` (états et textes).

### Statut de validation
- **JVM** : build et tests existants verts ; l'état `overlayStarting` et la confirmation par le
  service ne sont pas testables en JVM sans Android (aucun test Robolectric ajouté pour le
  service).
- **Syntaxe JS** : `node --check` OK.
- **Appareil** : **NON VÉRIFIÉ** — l'affichage réel de la bulle, la confirmation de service, le
  comportement sous Android 16 avec permission bloquée, la notification et la fermeture par
  l'utilisateur restent à tester sur Pixel 6a.
- **Conclusion honnête** : le code ne peut plus afficher « ACTIF » sans confirmation du service ;
  ce comportement est **implémenté et compilé**, pas observé sur appareil.
