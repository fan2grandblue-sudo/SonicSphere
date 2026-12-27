# Architecture audio du lecteur intégré — Sonic Sphere v0.10.0-alpha01

**Date :** 27 décembre 2026 · Voir aussi [MUSIC_PLAYER.md](MUSIC_PLAYER.md) (v0.5–v0.6),
[CAPTURE_PIPELINE_V090.md](CAPTURE_PIPELINE_V090.md),
[AUDIO_REPLACEMENT_V010.md](AUDIO_REPLACEMENT_V010.md).

## 1. Vue d'ensemble : une seule chaîne par source, un seul moteur DSP

```
SOURCE                     ACQUISITION / DÉCODAGE            ANALYSE           MOTEUR DSP        RESTITUTION
Fichier local (URI SAF) → Media3 ExoPlayer 1.9.5        → analyse SMART   → PcmDspStage      → AudioTrack (48 kHz,
  (MP3, AAC, FLAC, OGG,    → DspAudioProcessor (BaseAudio  (PCM pré-DSP)      → EngineCore        stéréo, 16 bits)
   Opus, WAV)                 Processor) → PcmDspStage                         (22 blocs)            du DefaultAudioSink
                               rééchantillonnage sinc 48 kHz
Capture externe (app tierce) → MediaProjection + AudioRecord PCM 16 bits 48 kHz stéréo
  (copie additive, bêta)      → tampon borné → EngineHub.tick() → analyse SMART → EngineCore → AudioTrack
Générateur de démo (legacy)  → PlaybackThread 48 kHz → analyse SMART → EngineCore → AudioTrack
```

- **Un seul moteur DSP** (`EngineCore`) pour les trois sources ; il ne dépend pas de l'origine du
  signal. Les chemins sont **mutuellement exclusifs** : lancer la musique arrête le legacy
  (`stopLegacyForMusic()`), lancer la capture passe la source à `EXTERNAL_CAPTURE`, arrêter la
  capture arrête la lecture (pas de bascule démo).
- **Aucune double restitution** : le lecteur local n'ouvre que l'`AudioTrack` de Media3 ; la
  capture n'ouvre qu'une `AudioTrack` dans `EngineHub` ; le legacy est arrêté avant.
- **Analyse SMART** : le PCM pré-DSP est analysé (fenêtre 4096, hop 2048) sur le thread audio sans
  allocation ; le thread de contrôle lit des snapshots. Aucune inférence dans le thread audio
  (voir [AI_ARCHITECTURE_V010.md](AI_ARCHITECTURE_V010.md)).
- **Qualité** : rééchantillonneur sinc 48 taps (SNR > 55 dB, alias > 45 dB, test JVM), copie
  bit-exacte à 48 kHz, limiteur de sécurité du moteur, bypass A/B transmis au moteur.

## 2. Lecteur intégré (AndroidX Media3, Apache-2.0)

| Exigence | État v0.10 | Preuve |
|---|---|---|
| Navigation dans les fichiers locaux | Import multi-documents SAF, recherche, tri (titre, artiste, album, durée…) | `MusicLibrary.kt`, `MusicSheet.kt`, `MusicLibraryTest` |
| Accès aux dossiers autorisés par l'utilisateur | URI SAF persistées (`takePersistableUriPermission`), aucune copie ; sélection de fichiers/dossiers via le sélecteur système | `MusicController.kt`, `MUSIC_PLAYER.md` §2 |
| Formats courants | Décodeurs plateforme : MP3, M4A/AAC, OGG Vorbis, FLAC, Opus, WAV | `MUSIC_PLAYER.md` §2 |
| Lecture en arrière-plan | `MusicService` : `MediaSessionService` + service premier plan `mediaPlayback` | `MusicService.kt` |
| Commandes de notification | `DefaultMediaNotificationProvider` (canal `sonic_music`, id 4102, 3 actions) | `MusicService.kt` |
| Écran verrouillé | `MediaSession` (commandes média système) | `MusicService.kt` |
| File d'attente | Ajout, retrait, vidage, lecture depuis la file | `PlaybackQueue.kt`, `PlaybackQueueTest` |
| Aléa / répétition | OFF / ALL / ONE, aléa | `MusicController.kt`, tests v0.5 |
| Pistes précédente / suivante, seek | Boutons, barre de progression, incréments 10 s / 30 s | `MusicSheet.kt`, `MusicController.kt` |
| Titre, artiste, album, pochette | Métadonnées réelles uniquement (jamais inventées), pochette ≤ 384 px en cache local | `MusicMetadataReader.kt`, `MusicModel.kt` |
| Reprise de lecture | Position/état persistés et restaurés | `MusicController.kt` |
| Interruptions audio | Focus géré par Media3 (`handleAudioFocus = true`), perte → pause, reprise après gain ; « becoming noisy » (débranchement casque) géré par Media3 | `MusicService.kt` (`setHandleAudioBecomingNoisy(true)`) |
| Changements de sortie audio | Gérés par le routage Android/Media3 + `DeviceMonitor` ; **non testé sur appareil** | `audio/DeviceMonitor.kt` |
| Erreur de fichier | `PlaybackErrorPolicy` : morceau suivant, pas de crash | `PlaybackErrorPolicyTest` |
| **Accès aux modes et réglages audio (v0.10)** | Bouton **« Modes & son »** dans l'en-tête du panneau Musique locale → ouvre l'écran Modes (catalogue, couches, intensité) | `MusicSheet.kt`, `PlasmaScreen.kt` |

**Limites** : pas de navigation par arborescence de dossiers (sélection SAF de fichiers
uniquement) ; pas de lecture réseau (hors-ligne) ; validations v0.5 sur émulateur Android 15
seulement, **aucun test Pixel 6a / Android 16** ; latence, batterie, Bluetooth et écran verrouillé
réel non mesurés.

## 3. Capture externe (bêta, complémentaire)

Le détail (consentement, service `mediaProjection`, `AudioRecord`, focus, diagnostic 9 étapes,
journal sans audio) est dans [CAPTURE_PIPELINE_V090.md](CAPTURE_PIPELINE_V090.md) et
[AUDIT_CAPTURE_V090.md](AUDIT_CAPTURE_V090.md). En v0.10, aucun code de capture n'est modifié.
Rappels : la capture est une **copie additive** ; Sonic Sphere ne vole pas le focus audio ; aucune
identification d'application ; « ACTIF » uniquement sur verdict `DSP_ACTIVE`.

## 4. Diagnostic et état

`HubState` expose l'état réel (source, lecture, capture, décision SMART, plan artistique) ;
l'écran de compatibilité audio externe affiche les 9 étapes et le verdict ; le JSON Plasma expose
`smartAtmosphere*`, `smartArtistic*`, `smartAiAvailable`, `smartEstimator`.
