# PROTOTYPE EXPÉRIMENTAL — CAPTURE ET REMPLACEMENT DU SON EXTERNE (V0.16)

## Conclusion

**DÉMONTRÉ en laboratoire (émulateur API 35, source autorisée avec opt-in explicite, sourdine globale du flux média) — PARTIEL pour Sonic Sphere.**

Ce qui est démontré, avec mesures à l'appui :
1. Le PCM d'une autre application est capturé correctement (48 kHz, stéréo, PCM flottant, 0 erreur, 0 lecture nulle, 0 lecture courte).
2. Le flux capturé est traité par un DSP puis restitué (autant d'échantillons rendus que capturés, 0 erreur d'écriture).
3. La sortie originale est neutralisée temporairement par une API publique (`AudioManager.adjustStreamVolume(STREAM_MUSIC, ADJUST_MUTE)`), **sans effet sur la capture** : RMS capturé −14,41 dBFS avant, **−14,42 dBFS pendant la sourdine**.
4. Le flux traité est restitué sur un autre flux (`USAGE_ALARM` → `STREAM_ALARM`, volume 6/7 non coupé) : il n'est ni coupé par la sourdine, ni recapturé (sortie capturée à −120 dBFS quand la source est arrêtée alors que la restitution continue).
5. L'état initial est restauré exactement (index 5 → 5, non muet), y compris après un **crash forcé** (`am force-stop`) pendant la sourdine : journal disque + restauration au démarrage suivant.

Ce qui **n'est pas** démontré / limites :
- **Aucun test sur Pixel 6a Android 16 physique**, aucune écoute réelle (l'émulateur n'a pas de transducteur ; « seule sortie audible » est établi par l'état AudioService/AudioFlinger et les mesures PCM, pas par l'oreille).
- La sourdine est **globale** (tout `STREAM_MUSIC` de tous les médias), pas par application ; le son traité contourne le réglage de volume média (il dépend de `STREAM_ALARM`). Ce n'est **pas** un remplacement transparent par application.
- **YouTube et Musicolet ne sont pas testés** : ils ne sont déclarés compatibles ni pour la capture ni pour le remplacement.
- Le prototype est une application isolée (`capturelab/`), **non intégrée à Sonic Sphere** ; l'APK Sonic Sphere et son lecteur sont inchangés.

## Prototype

| Module | Rôle |
|---|---|
| `capturelab-source/` (`com.sonicsphere.capturelab.source`) | Application source minimale : `allowAudioPlaybackCapture="true"`, `PlaybackService` joue un signal stéréo déterministe 48 kHz via `AudioTrack` `USAGE_MEDIA` (L : 220 + 880·m(t) Hz, R : 330 + 1320·m(t) Hz, m(t)=0,6+0,4·sin(2π·0,5·t)). |
| `capturelab/` (`com.sonicsphere.capturelab`) | Application de laboratoire, sans AndroidX, hors APK Sonic Sphere. `MainActivity` (boutons), `CaptureLabService` (MediaProjection + capture + DSP + restitution + test mute + journal/rapport), `CaptureLabDsp` (élargissement M/S ×1,35, shelf bas 160 Hz, gain −1,4 dB, limiteur doux 0,95). |

Chaîne : consentement `MediaProjection` (écran entier) + `RECORD_AUDIO` → service premier plan `mediaProjection` → `AudioPlaybackCaptureConfiguration` (`USAGE_MEDIA`, `USAGE_GAME`, `USAGE_UNKNOWN`, `excludeUid(Process.myUid())`) → `AudioRecord` 48 kHz stéréo `PCM_FLOAT` (tampon 3 072 trames) → DSP → `AudioTrack` `USAGE_ALARM`. Aucun root, aucune API cachée, aucun AppOps modifié, aucun contournement DRM ou de politique de capture.

## Résultats mesurés (émulateur API 35, `sdk_gphone64_x86_64`, 27/12/2026)

Session principale (66,6 s) : preuves `docs/evidence/v016/capturelab_report_main.json` et `capturelab_logcat_main.txt`.

| Mesure | Valeur |
|---|---|
| Format capturé | 48 000 Hz, 2 canaux, PCM_FLOAT, tampon 3 072 trames |
| Trames capturées / rendues | 3 196 800 / 3 196 800 (66,60 s / 66,60 s) |
| Lectures nulles / courtes / erreurs | 0 / 0 / 0 |
| Erreurs d'écriture AudioTrack / écritures courtes | 0 / 0 |
| Underruns AudioTrack | 2 sur 66,6 s (démarrage/arrêt ; 1 pendant la session) |
| PCM archivé | 12 787 200 o (16 bits, 66,6 s) |
| Baseline (11,7 s) | RMS −14,41 dBFS (L = R = −14,41), crête 0,38, 0,41 % de trames < −70 dBFS |
| **Pendant sourdine `STREAM_MUSIC` (6,12 s)** | `muteApplied=true`, volume média 0/15 ; **RMS −14,42 dBFS**, crête 0,38, 0,04 % silence, 293 760 trames |
| Restauration | `beforeRestoreIndex=0` → `initialIndex=5`, `restoredIndex=5`, `restoredMuted=false`, `exactRestore=true` ; vérifié par `cmd media_session volume` (avant 5, pendant 0, après 5) |
| Source arrêtée (capture + restitution actives) | fenêtres à −120 dBFS, 100 % silence, 0 lecture nulle ; restitution toujours à jour (rendu = capturé) → **la sortie traitée n'est pas recapturée** |
| Source relancée | retour à −14,41 dBFS en ~2 s |
| Test de crash (`am force-stop` pendant la sourdine) | volume 0/15 constaté, journal présent ; relance → `JOURNAL_FOUND_AT_START`, `VOLUME_RESTORED reason=startup_journal`, index 5, non muet, `exactRestore=true`, journal supprimé (`capturelab_report_crash_recovery.json`) |

Interprétation : le point de capture `AudioPlaybackCapture` est situé **avant** la sourdine de flux ; couper `STREAM_MUSIC` rend donc la source silencieuse côté sortie sans interrompre la capture. La restitution sur `USAGE_ALARM` reste indépendante. C'est un mécanisme de remplacement réel mais **global et non transparent**.

## Références étudiées (état, architecture, licence, compatibilité)

| Projet | Licence | Mécanisme | État / compatibilité | Décision |
|---|---|---|---|---|
| AudioPipe (`ishaan-sen/AudioPipe`) | GPL-3.0 | Capture par application, autorisations via ADB sans fil (AppOps) | Expérimental, référencé par la mission ; risques de course et de restauration AppOps | Étudié, **aucun code repris** |
| RootlessJamesDSP (`timschneeb/RootlessJamesDSP`) | GPL-3.0 | Shizuku + API internes `AudioPolicy` (mix `LOOPBACK` d'`AudioMixer`) | Contourne les restrictions de capture publique (API cachées) | **Interdit par la mission** |
| allEQ (`omixin/allEQ`) | GPL-3.0 | Égaliseur système via Shizuku/AppOps | Dépend de Shizuku | Non retenu |
| Shizuku (`RikkaApps/Shizuku`) | Apache-2.0 | Exécution d'appels privilégiés avec consentement | Non intégré ; toute action resterait soumise aux politiques de capture | Option documentée seulement |

AppOps / ADB / Shizuku : aucune modification n'est faite par le prototype. Toute modification d'AppOps d'une autre application serait non publique, non garantie dans le temps et contraire à l'exigence de restauration exacte garantie ; elle n'est donc pas proposée comme fonctionnalité.

## Protocole Pixel 6a Android 16 (à exécuter, non réalisé)

Matériel : Pixel 6a, Android 16 (build public), mode avion ou Wi-Fi coupé, volume média à 5/15, volume alarme > 0, aucune autre application média active.
Installation : `./gradlew :capturelab:assembleDebug :capturelab-source:assembleDebug` puis `adb install -r` des deux APK ; `adb shell pm grant com.sonicsphere.capturelab android.permission.RECORD_AUDIO`.

| Étape | Action | Critère d'acceptation |
|---|---|---|
| P1 | Relever `adb shell cmd media_session volume --stream 3 --get` et `--stream 4 --get` | valeurs initiales notées (index + muet) |
| P2 | Lancer CaptureLab Source, puis CaptureLab, bouton 2, consentement « Entire screen » | `CAPTURE_STARTED sr=48000 ch=2`, `RECORDING_START` |
| P3 | Écouter 30 s la source seule, puis avec capture et restitution | noter : double son audible ? niveau, latence perçue, clics |
| P4 | Lire le rapport (bouton 0) / `run-as com.sonicsphere.capturelab cat files/capture_lab/report.json` | `zeroReads=0`, `readErrors=0`, `shortWrites=0`, `trackErrors=0`, ratio rendu/capturé = 1 |
| P5 | Bouton 3 (test mute 6 s) ; pendant : vérifier volume média 0 et écouter | la source originale disparaît, le flux traité (sur alarme) reste audible ; relevé RMS onglet `mutedPhase` |
| P6 | Après le test : vérifier volume et état muet | identiques à P1 (`exactRestore=true`) |
| P7 | Bouton 5 (arrêter la source) pendant 10 s | `winRmsDb=-120` ; le flux traité se tait aussi (plus d'entrée) ; aucune boucle |
| P8 | Relancer la source | retour RMS ≈ −14,4 dBFS |
| P9 | Optionnel : test sourdine puis `adb shell am force-stop com.sonicsphere.capturelab` ; relancer l'app | volume média restauré à l'index initial, journal supprimé |
| P10 | Mesures : `adb shell dumpsys media.audio_flinger` / `dumpsys audio` avant, pendant, après | underruns, latence, état des sorties ; comparer au volume |
| P11 | Sources réelles (YouTube, Musicolet) — **uniquement** si l'app affiche sa politique de capture | aucun contournement ; consigner refus ou flux ; ne rien déclarer compatible sans ces tests |

Critères de sécurité : consentement utilisateur à chaque session ; aucun réglage modifié sans journal ; restauration vérifiée après chaque essai ; si la latence ou les clics sont inacceptables à l'écoute, le remplacement n'est pas retenu comme fonctionnalité.
