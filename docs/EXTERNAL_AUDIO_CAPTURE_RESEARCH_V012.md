# RECHERCHE — CAPTURE AUDIO EXTERNE (V0.12)

## État de l'art Android 16

- `AudioPlaybackCapture` / `MediaProjection` : capture PCM des flux d'autres applications, consentement utilisateur + `RECORD_AUDIO`. La source continue de jouer son propre son : la capture est une COPIE additive.
- L'application source peut refuser la capture (`allowAudioPlaybackCapture=false`, `ALLOW_CAPTURE_BY_NONE`, DRM). Aucun contournement n'est tenté.
- Aucune API publique ne permet de mettre en sourdine la source pendant la capture. `PLAY_AUDIO` / `OPSTR_PLAY_AUDIO` sont des opérations système masquées, pas une API tierce.
- Une mise en sourdine assistée par ADB/Shizuku est étudiée uniquement si elle est facultative, explicitement autorisée et restaurée exactement.

## Projets étudiés

- AudioPipe (GPL-3.0) : MediaProjection + AudioPlaybackCapture + AudioTrack + ADB + AppOps temporaire. Problèmes connus : course sur AppOps asynchrone, restauration systématique à `allow` sans restaurer l'état original, gestion insuffisante des crashs. Aucun code copié.
- RootlessJamesDSP : traitement global sans root, limites de capture et de coexistence à vérifier sur appareil.
- allEQ : `AudioEffect` / `DynamicsProcessing`, session globale 0, avertissements de dépréciation. Pas équivalent à un routage PCM personnalisé.
- Tryptify : référence d'architecture (bus, DSP, Media3), GPL-3.0-or-later. Lecture intégrée et capture externe restent distinctes.
- Media3 : conservé pour la lecture intégrée ; ne remplace pas la capture d'autres applications.

## État de Sonic Sphere

- Capture externe = copie additive (bêta). Le son original reste audible : la copie traitée s'ajoute avec une latence variable (risque d'écho).
- Aucun libellé « son remplacé » n'est affiché. Le diagnostic 9 étapes distingue PCM reçu, signal non silencieux, consommation DSP, rendu et sortie.
- Telemetry disponible : RMS, pic, trames non silencieuses, premier/dernier signal, état `RECORDSTATE_RECORDING`, erreurs.
- Aucun test réel sur YouTube ni Musicolet (pas d'appareil). La compatibilité de chaque application doit être vérifiée séparément.

## Protection de l'état original (AppOps)

Si une expérimentation AppOps est un jour retenue :
1. Lire l'état AppOps original.
2. Le conserver de façon fiable.
3. Appliquer uniquement une modification temporaire explicitement autorisée par l'utilisateur.
4. Vérifier immédiatement le résultat.
5. Restaurer exactement l'état précédent à l'arrêt.
6. Prévoir la restauration après erreur ou interruption.
7. Prévoir un mécanisme de récupération après fermeture ou crash.
8. Ne jamais laisser volontairement une application externe muette.

Si l'état précédent ne peut pas être récupéré de façon fiable, ne pas lancer la manipulation.

## Restrictions respectées

- Pas de contournement DRM, pas d'API cachée, pas de root obligatoire, pas de modification silencieuse des réglages système, pas de modification AppOps permanente.
- Si YouTube ou une autre application refuse la capture, la raison est documentée (limitation API, politique de capture, type de contenu, permission, implémentation).