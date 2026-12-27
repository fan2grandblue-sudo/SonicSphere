# Recherche capture audio Android et projets open source — v0.7.3-alpha01

Recherche effectuée le 26 décembre 2026 (recherche web/GitHub). Aucune bibliothèque tierce n'a été intégrée : l'architecture existante (`MediaProjection` + `AudioPlaybackCaptureConfiguration` + `AudioRecord` + `ForegroundService`) couvre déjà le besoin avec les seules API Android officielles.

## API et contraintes (Android 10 / API 29 → Android 15 / API 35)

| Sujet | Constat |
|---|---|
| `AudioPlaybackCapture` | Disponible API 29+. Capture les flux des usages MEDIA, GAME, UNKNOWN. Nécessite `RECORD_AUDIO` et un consentement `MediaProjection`. Les apps peuvent se déclarer non capturables ou filtrer par politique ; contenus protégés (DRM), notifications, alarmes, appels exclus. |
| Service de premier plan | Type `mediaProjection` requis (et `mediaPlayback` pour la restitution). Le service doit passer au premier plan **avant** `getMediaProjection()` sur Android 10+ ; sur Android 14+ le type doit être déclaré et la permission `FOREGROUND_SERVICE_MEDIA_PROJECTION` accordée. |
| Consentement | `MediaProjection` est accordé par session et peut être révoqué (Android 15 : puce de partage, verrouillage d'écran). `MediaProjection.Callback.onStop` doit arrêter proprement capture et source externe. |
| Format | Android rééchantillonne vers la fréquence demandée ; format PCM 16 bits. Les apps ne choisissent pas le format du flux source. |
| Latence | Inévitablement supérieure au lecteur interne : tampon `AudioRecord` + ring + sortie. RootlessJamesDSP annonce ~150–170 ms en mode MediaProjection standard et 20–80 ms en mode optimisé ; Poise annonce ~95 ms jusqu'aux oreilles. Aucune mesure n'a été faite sur Pixel 6a dans cette version. |
| Écho | Le son original continue : Poise indique explicitement mixer le son original avec le son isolé (−6 à −60 dB). Sans privilège, Sonic Sphere ne peut pas couper la source. |
| AudioFocus | La capture et la lecture Sonic Sphere demandent le focus ; les apps sources peuvent poursuivre selon leur propre gestion. Ne pas boucler la sortie de Sonic Sphere dans sa propre capture : UID exclu. |
| Routage / privilèges | Les solutions « rootless » complètes (RootlessJamesDSP, AudioPipe) utilisent root, Shizuku/ADB ou modification d'`appops` pour couper/rerouter la source : hors périmètre (contournement de restrictions, dépendance externe). |

## Projets examinés

| Projet | Licence | Activité / état | Architecture | Intégration dans Sonic Sphere | Décision |
|---|---|---|---|---|---|
| [julioz/AudioCaptureSample](https://github.com/julioz/AudioCaptureSample) | non vérifiée dans l'extrait | exemple de référence Android 10 | Service de premier plan + thread de capture + écriture fichier | Référence de bonnes pratiques ; pas de DSP temps réel | Rejeté comme dépendance (exemple), concepts déjà présents |
| [chabandou/poise-android](https://github.com/chabandou/poise-android) | MIT | page mise à jour 2026-11 | `AudioPlaybackCapture` mono float, cadres 10,7 ms, isolation vocale DeepFilterNet3/GTCRN, mix original (−6 à −60 dB), ~95 ms | Modèle voisin (mix copie + original), mais dépendances ML lourdes et mono ; pas de séparation de sources dans Sonic Sphere | Rejeté pour intégration ; confirme la limite copie/écho |
| [music-assistant/mobile-app — PlaybackCapture.kt](https://github.com/music-assistant/mobile-app/blob/main/composeApp/src/androidMain/kotlin/io/music_assistant/client/share/PlaybackCapture.kt) | dépôt open source (licence non vérifiée) | actif, Kotlin multiplateforme | Thread capture priorité `URGENT_AUDIO`, flux tamponné avec `DROP_OLDEST` pour l'encodeur, format paramétré | Idée utile : file bornée qui jette le plus ancien sans bloquer la lecture ; Sonic Sphere utilise déjà un ring 2 s sans I/O | Rejeté comme dépendance ; concept déjà couvert par le ring |
| [goken-bit/Vex](https://github.com/goken-bit/Vex) | Apache-2.0 | page 2026-08 | Enregistreur écran : `MediaProjection`, mixeur PCM, `AudioPlaybackCapture` + micro, + ALSA root | Orienté enregistrement vidéo, inclut une voie root | Rejeté (périmètre et root) |
| [evoeram/Loundess-PEQ-RootlessJamesDSP](https://github.com/evoeram/Loundess-PEQ-RootlessJamesDSP) | GPLv3 | actif | Moteur JamesDSP complet ; captation MediaProjection (150–170 ms) ou boucle privilégiée Shizuku ; modes EQ via `DynamicsProcessing` | Très riche mais lourd, GPLv3 (contamination licence à vérifier), nécessite Shizuku/root pour le mode sans capture | Rejeté (licence, taille, privilèges) |
| [ishaan-sen/AudioPipe](https://github.com/ishaan-sen/AudioPipe) | non vérifiée | page 2026-01 | Capture par app, routage sortie, `appops` modifié via ADB sans fil pour couper `PLAY_AUDIO` | Obtient le vrai remplacement du son original, mais via ADB/appops (non autorisé dans une app grand public) | Rejeté (contournement de restrictions) |
| [GenericJam/mob_audio_capture](https://github.com/GenericJam/mob_audio_capture) | non vérifiée | plugin de test | MediaProjection/AudioPlaybackCapture pour sonde de test | Outil de test, pas une brique de production | Rejeté |

## Recommandations retenues

1. Garder l'implémentation directe actuelle (API officielles, zéro dépendance).
2. Ne pas ajouter de séparation de sources ML (DeepFilterNet/GTCRN) : CPU, taille, latence et licence incompatibles avec la contrainte « qualité et faible latence » ; la préservation vocale repose sur mid/side.
3. Améliorations futures possibles : réduction du tampon `AudioRecord` (latence), détection de silence/flux nul pour distinguer « app silencieuse » de « app non capturable », notification avec état de capture.
4. Toute communication d'application source (nom) reste impossible avec les API publiques.
