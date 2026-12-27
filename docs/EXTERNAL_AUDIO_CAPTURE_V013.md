# CAPTURE AUDIO EXTERNE (V0.13)

## État de l'art Android 16

- `AudioPlaybackCapture` / `MediaProjection` : capture PCM des flux d'autres applications, avec consentement utilisateur + permission `RECORD_AUDIO`. La source continue de jouer son propre son : la capture est une COPIE additive.
- L'application source peut refuser la capture (`allowAudioPlaybackCapture=false`, `ALLOW_CAPTURE_BY_NONE`, DRM). Aucun contournement n'est tenté.
- Aucune API publique ne permet de mettre en sourdine la source pendant la capture. `PLAY_AUDIO` / `OPSTR_PLAY_AUDIO` sont des opérations système masquées, pas une API tierce accessible à une application tierce.
- Une mise en sourdine assistée par ADB/Shizuku/AppOps est étudiée uniquement si elle est facultative, explicitement autorisée et restaurée exactement. Elle n'est PAS livrée dans cette version.

## Projets étudiés

- AudioPipe (GPL-3.0) : MediaProjection + AudioPlaybackCapture + AudioTrack + ADB + AppOps temporaire. Problèmes connus : course sur AppOps asynchrone, restauration systématique à `allow` sans restaurer l'état original, gestion insuffisante des crashs. Aucun code copié (licence GPL non compatible sans évaluation).
- RootlessJamesDSP : traitement global sans root, limites de capture et de coexistence à vérifier sur appareil.
- allEQ : `AudioEffect` / `DynamicsProcessing`, session globale 0, avertissements de dépréciation. Pas équivalent à un routage PCM personnalisé.
- Tryptify : référence d'architecture (bus, DSP, Media3), GPL-3.0-or-later. Lecture intégrée et capture externe restent distinctes.
- Media3 : conservé pour la lecture intégrée ; ne remplace pas la capture d'autres applications.

## Piste AudioPipe / AppOps

Étudiée, non implémentée, non testée :

1. Lire l'état AppOps original de la source (`OPSTR_PLAY_AUDIO`).
2. Le conserver de façon fiable.
3. Appliquer uniquement une modification temporaire explicitement autorisée par l'utilisateur.
4. Vérifier immédiatement le résultat (capture PCM non silencieuse, sortie AudioTrack effective, absence de doublage).
5. Restaurer exactement l'état précédent à l'arrêt.
6. Prévoir la restauration après erreur ou interruption.
7. Prévoir un mécanisme de récupération après fermeture ou crash.
8. Ne jamais laisser volontairement une application externe muette.

Si l'état précédent ne peut pas être récupéré de façon fiable, ne pas lancer la manipulation. Aucun code de ce type n'est livré dans v0.13 : les risques (application source laissée muette, restauration incorrecte, incompatibilité Android 16) ne sont pas validés.

## YouTube et Musicolet

Non testés sur appareil dans cette version. Évaluation à faire séparément pour chaque application :

- Capture autorisée ou non.
- PCM réellement récupérable.
- Possibilité autorisée de supprimer le son original (aucune API publique).
- Rejeu traité sans doublage.
- Latence et stabilité.
- Autorisations nécessaires.

Aucun résultat physique n'est inventé.

## État de Sonic Sphere

- Capture externe = copie additive (bêta). Le son original reste audible : la copie traitée s'ajoute avec une latence variable (risque d'écho).
- Aucun libellé « son remplacé » n'est affiché.
- Le diagnostic 9 étapes distingue PCM reçu, signal non silencieux, consommation DSP, rendu et sortie.
- Télémétrie disponible : RMS, pic, trames non silencieuses, premier/dernier signal, état `RECORDSTATE_RECORDING`, erreurs.

## Restrictions respectées

- Pas de contournement DRM, pas d'API cachée, pas de root obligatoire, pas de modification silencieuse des réglages système, pas de modification AppOps permanente.
- Bloquer une sortie ne donne pas le droit de capturer un flux interdit.
- Si une application refuse la capture, la raison est documentée.
