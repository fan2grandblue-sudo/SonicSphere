# RECHERCHE — CAPTURE AUDIO EXTERNE

## Objectif fonctionnel

Chaîne visée : application source → capture PCM → DSP Sonic Sphere → sortie traitée, sans entendre l'original.

## Ce que Android permet

- `AudioPlaybackCapture` / `MediaProjection` (Android 10+) : capture PCM des flux audio d'autres applications, avec consentement utilisateur et permission `RECORD_AUDIO`.
- L'application source conserve la lecture et continue d'émettre son propre son. La capture est une COPIE additive.
- Une application source peut refuser la capture (`allowAudioPlaybackCapture=false`, `ALLOW_CAPTURE_BY_NONE`, DRM). Aucun contournement n'est tenté.

## Ce que Android n'expose pas

- Aucune API publique ne permet de mettre en sourdine l'application source pendant la capture.
- `PLAY_AUDIO` / `OPSTR_PLAY_AUDIO` / `MUTED_BY_OP_PLAY_AUDIO` sont des opérations système masquées, pas une API tierce ordinaire. Utiliser des API cachées depuis l'application est interdit par cette mission.
- Une mise en sourdine assistée par ADB/Shizuku peut être étudiée uniquement si elle est facultative, explicitement autorisée par l'utilisateur, et restaurée exactement. Aucune implémentation silencieuse ou permanente n'est activée par défaut.

## AudioPipe (piste expérimentale)

- Dépôt : https://github.com/ishaan-sen/AudioPipe (GPL-3.0).
- Explore la mise en sourdine temporaire via l'opération système `PLAY_AUDIO` pendant la capture.
- Hypothèse à vérifier sur appareil, pas une garantie Android. Si la mise en sourdine fait disparaître le flux capturable, la méthode est déclarée non fonctionnelle.
- Conséquence licence : GPL-3.0. Aucun code AudioPipe n'a été copié dans Sonic Sphere ; seule l'inspiration architecturale est documentée. Une réutilisation directe exigerait une analyse de compatibilité et une décision explicite.

## Alternatives étudiées

- RootlessJamesDSP : traitement externe sans root, limites de capture et de coexistence avec Android 16 à vérifier sur appareil.
- allEQ : `AudioEffect` / `DynamicsProcessing`, session globale 0, avertissements de dépréciation. Pas équivalent à un routage PCM personnalisé.
- Tryptify : référence d'architecture (bus, DSP, Media3), licence GPL-3.0-or-later. Lecture intégrée et capture externe restent distinctes.
- Media3 : conservé comme voie fiable pour la lecture intégrée ; ne remplace pas la capture d'autres applications.

## État de Sonic Sphere

- Capture externe = copie additive (bêta). Le son original reste audible : la copie traitée s'ajoute avec une latence variable (risque d'écho).
- Aucun libellé « son remplacé » n'est affiché. Le diagnostic 9 étapes distingue PCM reçu, signal non silencieux, consommation DSP, rendu et sortie.
- Aucun test réel sur YouTube ni Musicolet n'a été réalisé (pas d'appareil). La compatibilité de chaque application doit être vérifiée séparément et documentée.

## Restauration des états temporaires

- Aucune modification AppOps n'est effectuée par défaut. Si une méthode expérimentale est un jour activée, l'état initial exact du package ciblé doit être lu, enregistré, puis restauré en fin normale, erreur, annulation et arrêt, avec récupération après crash/redémarrage. Si une restauration fiable ne peut pas être garantie, la méthode ne doit pas être activée automatiquement.