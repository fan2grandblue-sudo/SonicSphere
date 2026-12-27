# Remplacement du son des applications externes — recherche et conclusion v0.10.0-alpha01

**Date :** 27 décembre 2026 · Complète [ANDROID_AUDIO_CAPTURE_RESEARCH_V073.md](ANDROID_AUDIO_CAPTURE_RESEARCH_V073.md)
et [EXTERNAL_AUDIO_COMPATIBILITY_V073.md](EXTERNAL_AUDIO_COMPATIBILITY_V073.md).

## 1. Question

Peut-on, avec les **API publiques** Android (10 à 16), faire bénéficier YouTube, Musicolet ou une
autre application du traitement Sonic Sphere **sans entendre simultanément son son original** ?

## 2. Tableau des solutions étudiées

| Solution | Capture | Remplacement du son original | API publique | Compatible Android 16 (déclaratif) | Limites / preuves |
|---|---|---|---|---|---|
| **AudioPlaybackCaptureConfiguration + AudioRecord** (utilisée) | Oui, si l'application source autorise la capture (`allowedCapturePolicy`) et usage média/jeu | **Non** : copie additive, l'application source continue de jouer | Oui (API 29+) | Oui sur le papier ; **non testé** ici | L'original et la copie traitée sortent ensemble (écho/latence) ; aucune API pour couper l'original |
| **MediaProjection** (obtention de la session de capture) | Oui, avec consentement écran à chaque session | **Non** | Oui | `MediaProjectionConfig.createConfigForDefaultDisplay()` API 34+ (utilisé) ; non testé | Ne donne aucun contrôle sur le volume/flux de l'application source ; refus de service FGS `mediaProjection` possible (Android 14–16) |
| **AudioTrack** | Non (lecture) | Non | Oui | Oui | Sert uniquement à restituer le signal traité par Sonic Sphere |
| **MediaSessionManager / MediaController** | Non (aucun accès au PCM) | Non (commandes transport seulement) | Oui, mais métadonnées d'autres apps = Notification Listener | Non applicable | Permissions sensibles non justifiées ; ne coupe pas le son source ; non utilisé |
| **Audio Focus** | Non | **Non** (et aggraverait : voler le focus met en pause l'application source depuis Android 12) | Oui | Oui | Sonic Sphere **ne demande pas** le focus en capture (corrigé en v0.9) |
| **AudioAttributes / AudioPolicy** | Non | Non : impossible de modifier les attributs d'une application tierce sans privilège système | Non modifiable pour autrui | — | Aucune API publique d'écriture |
| **AudioDeviceInfo** | Non | Non | Oui (lecture/enregistrement de dispositifs) | Oui | Utilisé pour l'état de sortie, pas pour remplacer un flux |
| **APIs de volume public** (`AudioManager.setStreamVolume`, `adjustStreamVolume`) | Non | **Non** : agit sur le volume du flux média de l'appareil, donc aussi sur celui de Sonic Sphere ; pas de volume par application | Oui, avec restriction « Ne pas déranger »/mode silencieux | Oui | Ne coupe pas sélectivement une application source ; non utilisé pour « remplacer » |
| **Capture d'un flux d'une app coopérante** (app qui truque un `AudioTrack` vers une session partagée) | Oui | Oui seulement si l'application source le permet explicitement | Oui | Oui | YouTube/Musicolet ne coopèrent pas ; ce n'est pas un remplacement général |
| **Root / ADB `appops` (ex. AudioPipe)** | Oui | Oui (coupe `PLAY_AUDIO` de l'app source) | **Non** (privilège/outil externe) | Non autorisé | Rejeté : contournement de restrictions, hors contrat de la mission |

## 3. Conclusion

- **Aucune API publique Android ne permet à une application ordinaire de remplacer le son original
  d'une application tierce.** Les seules voies observées exigent root, ADB, `appops` modifié ou
  une coopération de l'application source — toutes hors des règles du projet (pas de root, pas
  d'API cachée, pas de contournement, pas de permission système détournée).
- La capture externe reste donc une **fonctionnalité complémentaire en bêta** : elle ajoute un flux
  traité à côté de l'original, sans jamais voler le focus ni mettre l'application source en pause.
- L'interface et la documentation **ne disent jamais « son remplacé »** : elles distinguent
  consentement, service, capture, PCM reçu, signal traité, sortie, et limitation de l'application
  source ([diagnostic en 9 étapes](AUDIT_CAPTURE_V090.md)).
- **Alternative fiable : le lecteur intégré** (Media3 + `PcmDspStage` → `EngineCore` → `AudioTrack`)
  est l'unique chaîne de restitution pour les fichiers locaux : source → décodage → DSP → sortie,
  sans aucune copie non traitée. Voir [AUDIO_ARCHITECTURE_V010.md](AUDIO_ARCHITECTURE_V010.md).

## 4. Ce qui reste à vérifier sur appareil réel

Tester YouTube, Musicolet, un navigateur et un jeu sur Pixel 6a / Android 16 avec le diagnostic en
9 étapes : selon l'application, verdict attendu `DSP_ACTIVE` (si elle autorise la capture) ou
`WAITING_FOR_PCM` avec « un lecteur joue mais aucun PCM n'arrive » (politique de l'application).
**Ces tests ne sont pas exécutés** dans cet environnement (aucun appareil, aucun émulateur).
