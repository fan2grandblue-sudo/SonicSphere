# CAPTURE ET REMPLACEMENT AUDIO EXTERNE — V0.15

## Audit des API publiques Android 16

- `AudioPlaybackCaptureConfiguration` (API 29+, toujours inchangée dans le code source Android 16) :
  capture uniquement les lecteurs `USAGE_UNKNOWN`, `USAGE_GAME` ou `USAGE_MEDIA` ; politique de capture la plus stricte appliquée (`ALLOW_CAPTURE_BY_ALL` requis, via manifeste `allowAudioPlaybackCapture="true"`, `AudioManager.setAllowedCapturePolicy` ou `AudioAttributes.Builder`) ; même profil utilisateur ; consentement `MediaProjectionManager.createScreenCaptureIntent()` + permission `RECORD_AUDIO`.
- Applications ciblant Android Q+ : non capturables par défaut sauf opt-in explicite. Une application peut refuser (`ALLOW_CAPTURE_BY_NONE`, `allowAudioPlaybackCapture="false"`). Contenus protégés DRM et usages non média (voix, alarmes, sonneries) exclus.
- Android 16 ne fournit **aucune API publique** pour capter une application qui refuse, ni pour supprimer le son original de l'application source. La capture reste donc **additive** par API publique.

## Références étudiées

| Projet | Licence | Mécanisme | Décision |
|---|---|---|---|
| AudioPipe (`ishaan-sen/AudioPipe`) | GPL-3.0 | Capture par application (probablement `AudioPlaybackCapture` + routage), `appops` modifiés via ADB sans fil (auto-appairage) pour autoriser la capture | Étudié, **aucun code repris** (GPL + modification d'AppOps d'autres apps) |
| RootlessJamesDSP (`timschneeb/RootlessJamesDSP`) | GPL-3.0 | Shizuku + API internes `AudioPolicy` (mix `LOOPBACK` d'`AudioMixer`), contournant les restrictions de la capture publique | **Non retenu** : API cachées / contournement des politiques de capture, interdits par la mission |
| allEQ (`omixin/allEQ`) | GPL-3.0 | Égaliseur système via Shizuku/AppOps | Étudié, non repris (GPL) |
| Shizuku (`RikkaApps/Shizuku`) | Apache-2.0 | Exécution d'appels shell/API privilégiés avec consentement utilisateur | Licence compatible, mais toute action resterait soumise aux politiques de capture et à un consentement explicite ; **aucune intégration en v0.15** |

## AppOps, ADB, Shizuku : limites

- `AppOpsManager` n'expose pas d'op publique « autoriser la capture de l'app X » ; les noms d'opérations pertinents (`android:allow_audio_playback_capture` selon les versions) sont internes et liés à l'UID de l'application source.
- Modifier les réglages d'une autre application (AppOps) via ADB/Shizuku exige un consentement explicite, ne doit jamais être silencieux ni permanent, et ne doit pas contourner un refus (`ALLOW_CAPTURE_BY_NONE`) : une application qui interdit la capture doit être respectée.
- Shizuku ne donne pas de privilège système complet (pas de root) ; les API internes du mixer audio sont hors SDK public.

## Peut-on traiter puis restituer sans duplication ?

- API publique : **non**. Le son original continue d'être joué par l'application source ; aucune API publique ne permet de le couper ou de le remplacer. La capture DSP puis restitution reste une **copie additive** (bêta), avec latence et risque de double son.
- Pistes interdites ou non démontrées : mix `LOOPBACK` interne (RootlessJamesDSP) ou coupure du flux source (nécessite privilèges/root ou APIs cachées).
- Risques mesurables non évalués faute d'appareil : latence capture + traitement + restitution (typiquement > 50 ms), désynchronisation, boucle audio si la sortie de Sonic Sphere est elle-même recapturée (exclure son propre UID via `excludeUid` ou usage dédié), dérive d'horloge.

## Stratégie de restauration sûre (si une expérimentation modifiait des réglages)

1. N'utiliser que des réglages exposés publiquement ou son propre UID ; journaliser avant/après.
2. Consentement explicite à chaque changement ; aucun changement persistant.
3. Si un réglage système/AppOps d'une autre app est modifié via ADB/Shizuku : sauvegarder la valeur initiale (`cmd appops get <pkg> <op>`), la restaurer dans un `finally` + au démarrage suivant (journal de restauration), et vérifier par relecture.
4. En v0.15, **aucune** modification de réglage n'est effectuée par l'application : rien à restaurer.

## Tests préparés (à exécuter sur Pixel 6a, non réalisés)

| Test | Application | Attendu |
|---|---|---|
| T1 | Application autorisant explicitement la capture (manifeste `allowAudioPlaybackCapture=true`, usage média) | Flux capturé exploitable, latence mesurée, double son signalé comme attendu |
| T2 | YouTube | Si l'app refuse la capture → aucun flux, message explicite, pas de contournement ; si autorisée → même mesures |
| T3 | Musicolet | Idem ; vérifier selon la version l'opt-in de capture |
| T4 | Source DRM | Non capturable → vérifié et respecté |
| T5 | Sortie Sonic Sphere | Le flux traité n'est jamais recapturé (pas de boucle) |
| T6 | Arrêt / changement de sortie / verrouillage | Pas de blocage de la source, états restaurés |

## Conclusion v0.15

Aucune preuve de remplacement (source silencieuse, flux restitué, latence acceptable, état restauré) n'est apportée : ces critères sont **non démontrés** et non réalisables sans appareil. Aucun changement de code de capture n'est livré en v0.15 ; la capture reste une copie additive bêta via API publique, et le remplacement est impossible par API publique seule.
