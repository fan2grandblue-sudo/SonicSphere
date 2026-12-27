# Compatibilité audio externe — v0.7.3-alpha01

## Principe

Sonic Sphere utilise uniquement les API publiques Android : `MediaProjection` (consentement utilisateur à chaque session), `AudioPlaybackCaptureConfiguration` (usages MEDIA, GAME, UNKNOWN ; UID propre exclu) et `AudioRecord` (PCM 16 bits stéréo, 48 kHz demandé). Aucun root, aucun ADB, aucun contournement des protections d'applications.

**Limite fondamentale :** la capture est une copie. L'application source continue de diffuser son propre son ; Sonic Sphere ajoute le signal traité. Sans API privilégiée, il n'est pas possible de couper le son original. Le résultat réel est donc un doublon avec écho/latence, pas un remplacement propre du flux. C'est pourquoi le traitement externe est marqué **bêta** et pourquoi aucun mode n'est affiché actif sans capture réelle.

## Règle d'affichage

`DSP externe actif` est vrai **uniquement** si `captureStatus == ACTIVE` **et** `sourceKind == EXTERNAL_CAPTURE`. Sinon l'écran indique « Inactif — aucun flux externe traité », avec le motif (permission manquante, consentement refusé, erreur, arrêt, source interne active).

## Matrice de compatibilité

Aucun appareil n'étant disponible, **aucune application n'a été testée en conditions réelles**. Toute case « Résultat » est donc NON TESTÉ ; aucune compatibilité n'est déduite de la seule détection.

| Application | Version | Android | Détection | Capture | DSP | Restitution | Latence | Interruptions | Résultat |
|---|---|---|---|---|---|---|---|---|---|
| Musicolet | non testée | non testé | non testée | non testée | non testée | non testée | non mesurée | non testées | NON TESTÉ |
| Spotify / Deezer / YouTube Music | non testées | non testé | non testée | non testée | non testée | non testée | non mesurée | non testées | NON TESTÉ (capture souvent refusée par policy, à vérifier) |
| Lecteur local Android / YouTube | non testés | non testé | non testée | non testée | non testée | non testée | non mesurée | non testées | NON TESTÉ |
| Sonic Sphere (lecteur interne) | 0.7.3 | — | source interne | non concernée | oui (moteur commun) | oui | buffer sortie | — | HORS PÉRIMÈTRE EXTERNE |

### Ce qui est identifiable par les API publiques

- **Oui** : présence d'une session de capture active, format imposé (PCM16 stéréo), fréquence, trames capturées, underruns, latence estimée du tampon de capture (`bufferFrames / sampleRate + 30 ms`), état du service, route de sortie.
- **Non** : le nom, le package ou l'UID de l'application source. `AudioManager.getActivePlaybackConfigurations()` n'expose pas l'identité de l'app. L'écran l'écrit explicitement (« application non identifiable via l'API publique ») au lieu d'inventer un nom.
- **Non** : la raison exacte d'un refus silencieux d'une app (policy interne non exposée). Le diagnostic indique seulement qu'aucun flux n'arrive (0 trame / underruns) et liste les causes possibles.

## Diagnostic intégré

Bouton « Lancer le diagnostic » dans `Compatibilité audio externe` : version Android, appareil, statut de capture, source active, DSP externe actif, format, latence estimée (capture + sortie), trames capturées, underruns, route de sortie, CPU, permissions, consentement, et rappel des limites. Le diagnostic est affiché à l'écran (pas de fichier ni de réseau).

## Checklist de test réel (Pixel 6a)

1. Accorder RECORD_AUDIO, démarrer la capture, accepter MediaProjection.
2. Lancer Musicolet (ou une app autorisant la capture), vérifier que « DSP externe actif » devient actif et que le compteur de trames augmente.
3. Si les trames restent à 0 : l'application refuse la capture ou utilise un usage non capturable → noter « incompatibles ».
4. Écouter avec puis sans effets : documenter écho, latence, stabilité, interruption (appel, verrouillage, révocation MediaProjection).
5. Ne cocher « compatible » que si le flux capturé est réellement traité et restitué.
