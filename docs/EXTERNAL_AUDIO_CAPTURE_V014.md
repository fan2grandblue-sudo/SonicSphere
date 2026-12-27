# CAPTURE ET REMPLACEMENT AUDIO EXTERNE (V0.14)

## Projets examinés

- AudioPipe (GPL-3.0) : MediaProjection + AudioPlaybackCapture + AudioTrack + ADB/AppOps. Problèmes connus : AppOps asynchrone, restauration incorrecte, crash. Aucun code copié.
- RootlessJamesDSP : traitement global sans root ; limites de capture/coexistence non vérifiables sans appareil.
- Shizuku / Shizuku-API : exécution d'opérations privilégiées via ADB ; non intégré, aucune dépendance ajoutée, aucune permission cachée.
- MediaProjection / AudioPlaybackCapture : capture PCM additive uniquement.

## Expérimentation

Aucune expérimentation physique possible : pas d'appareil Pixel 6a / Android 16, pas de YouTube/Musicolet testables. Aucun test réel n'est inventé.

## Conclusion remplacement audio

Aucune API publique ne permet de supprimer le son original d'une application tierce tout en capturant son PCM. La capture Sonic Sphere reste une copie additive (bêta) : le son original reste audible (risque d'écho). Aucun libellé « son remplacé » n'est affiché.

Une mise en sourdine via AppOps/Shizuku serait expérimentale, consentie, temporaire et réversible ; elle n'est pas livrée (risque de laisser une source muette, restauration non validée).

## Tests séparés (à faire sur appareil)

YouTube, Musicolet, application autorisant explicitement la capture : capture PCM, signal non silencieux, traitement EngineCore, sortie AudioTrack, absence de doublage, latence, stabilité, restauration. Non réalisés.
