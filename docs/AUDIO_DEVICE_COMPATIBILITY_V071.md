# Sonic Sphere v0.7.1-alpha01 — Compatibilité audio et routage

Date: 26/12/2026. Ce document distingue strictement :
- **Vérifié JVM** : tests unitaires automatisés.
- **Vérifié code** : comportement déduit du code et des documentations Android/Media3.
- **Non vérifié** : exige un appareil physique (Pixel 6a, casque, Bluetooth) — aucun appareil
  n'était disponible pendant cette session. Aucune affirmation d'écoute réelle n'est faite.

## 1. Chemins de lecture

| Source | Pipeline | Sortie |
|---|---|---|
| Musique locale (Media3 ExoPlayer 1.9.5) | MediaCodec → `DspAudioProcessor` (48 kHz stéréo) → `EngineCore.render` | `AudioTrack` géré par ExoPlayer |
| Source interne (démo, test, WAV importé sans Media3) | `PlaybackThread` (`THREAD_PRIORITY_URGENT_AUDIO`, 256 frames) → `EngineCore.render` | `AudioTrack` PCM float, repli PCM 16 bits |
| Capture externe (bêta, §5) | `AudioPlaybackCapture` → anneau → `EngineCore.render` | idem |

- Fréquence interne : **48 000 Hz**, stéréo, blocs de 256 frames (5,33 ms).
- `AudioTrack` : `USAGE_MEDIA`, `CONTENT_TYPE_MUSIC`, politique de capture
  `ALLOW_CAPTURE_BY_NONE` (notre sortie ne peut pas être capturée, donc pas de boucle).
  Tampon = `max(minBufferSize, 512 frames)` arrondi en octets. Le mode
  `PERFORMANCE_MODE_LOW_LATENCY` n'est demandé que si l'option existante est active et si le
  périphérique l'accepte (`performanceMode` revérifié après construction).
- En cas d'erreur `AudioTrack.write` (< 0) sur le chemin interne (ex. périphérique retiré), la
  piste est libérée puis reconstruite une fois ; si la reconstruction échoue, attente 50 ms et
  nouvelle tentative au bloc suivant. **Vérifié code**, non exercé sur matériel.

## 2. Focus audio et interruptions (Media3)

`MusicService` construit ExoPlayer avec :
- `AudioAttributes` : `USAGE_MEDIA`, `CONTENT_TYPE_MUSIC` ;
- `setAudioAttributes(attributes, handleAudioFocus = true)` → ExoPlayer gère le focus ;
- `setHandleAudioBecomingNoisy(true)` → mise en pause sur `ACTION_AUDIO_BECOMING_NOISY`
  (débranchement casque filaire).

Comportement attendu (documentation Media3 `AudioFocusManager`, **non vérifié appareil**) :

| Événement | Comportement attendu |
|---|---|
| Appel entrant / autre app audio | `AUDIOFOCUS_LOSS_TRANSIENT` → pause ; reprise à `AUDIOFOCUS_GAIN` si l'utilisateur n'a pas mis en pause entre-temps |
| Autre app en arrière-plan (perte durable) | `AUDIOFOCUS_LOSS` → pause, pas de reprise automatique |
| Notification / navigation (duck) | `AUDIOFOCUS_CAN_DUCK` → baisse temporaire du volume de lecture par ExoPlayer |
| Débranchement casque/BT | `becoming noisy` → pause |

Le chemin interne (`EngineHub.PlaybackThread`, démo/test) possède sa propre demande de focus
`AUDIOFOCUS_GAIN` : toute perte `LOSS` ou `LOSS_TRANSIENT` arrête la lecture et affiche
« Lecture mise en pause (focus audio perdu) » ; il n'y a pas de reprise automatique.

## 3. Périphériques et routage

`audio/DeviceMonitor.kt` (Vérifié code, testé JVM via `OutputRoute`/mapping) :
- `AudioManager.getDevices(GET_DEVICES_OUTPUTS)` + `AudioDeviceCallback` (ajout/retrait) ;
- priorité d'affichage : filaire > USB > Bluetooth > haut-parleur intégré ;
- types reconnus : `WIRED_HEADSET`, `WIRED_HEADPHONES`, `USB_DEVICE`, `USB_HEADSET`,
  `USB_ACCESSORY`, `BLUETOOTH_A2DP`, `BLUETOOTH_SCO`, `BLE_HEADSET`, `BLE_SPEAKER`,
  `BLE_BROADCAST`, `BUILTIN_SPEAKER` ; tout le reste → `UNKNOWN`.
- Android ne donne pas de modèle fiable : l'interface n'affiche que la catégorie.

Le moteur ne force aucun périphérique (`setPreferredDevice` non utilisé) : il suit la route
choisie par Android. Conséquences :

- **Haut-parleur intégré** : stéréo possible sur la plupart des téléphones, mais les modes
  spatiaux (largeur, crossfeed, délais) sont conçus pour un casque ; sur haut-parleur, la
  séparation peut être faible et le grave atténué par le transducteur, indépendamment du moteur.
- **Casque filaire** : route la plus prévisible ; pas de latence Bluetooth ; `becoming noisy`
  gère le débranchement. Non testé sur Pixel 6a.
- **Bluetooth A2DP** : le codec (SBC/AAC/aptX/LDAC) et le casque ajoutent leur propre latence
  (typiquement 100–250 ms, variable) et peuvent modifier le rendu (compression, traitement
  interne). Sonic Sphere n'ajoute ni compensation ni synchronisation labiale ; le mode A/B et les
  transitions ne sont pas affectés. Non testé.
- **Bluetooth SCO / BLE** : formats et fréquences différents (8/16 kHz, mono) ; Media3 rééchan-
  tillonne avant `DspAudioProcessor`. La spatialisation binaurale sur un flux mono SCO n'est pas
  vérifiée ; risque de rendu dégradé documenté.
- **USB** : reconnu et affiché ; non testé.
- **Changement de périphérique pendant la lecture** : ExoPlayer suit le routage par défaut
  d'Android (recréation de la sortie en interne) ; le DSP étant dans le pipeline PCM en amont, la
  configuration MIX/SMART/spatiale n'est pas réinitialisée. Sur le chemin interne, un échec
  d'écriture déclenche la reconstruction décrite au §1. **Vérifié code uniquement.**

## 4. Limites connues et non promises

- Aucune compatibilité Bluetooth universelle n'est promise : le rendu dépend du codec, du casque
  et du constructeur.
- La latence n'est pas mesurée sur appareil ; le buffer AudioTrack et la latence Bluetooth
  s'additionnent.
- `AudioPlaybackCapture` exige Android 10+, une consentement `MediaProjection` et une source
  capturable ; les apps qui posent `ALLOW_CAPTURE_BY_NONE` (ou utilisent des attributs non
  capturables, ou une sortie protégée) produisent du silence. Ce n'est pas une intégration
  universelle et ne modifie jamais le son original (voir §5).

## 5. Audio externe (Musicolet et autres lecteurs) — statut BLOCKED

Inchangé depuis v0.7 : **aucune intégration universelle n'est possible avec les API publiques.**

| Piste | Résultat |
|---|---|
| Effets audio globaux / sessions d'une autre app | `AudioEffect` sur une session tierce nécessite `MODIFY_AUDIO_ROUTING` (signature/priv-app) et la session n'est pas exposée |
| `AudioPlaybackCapture` (Android 10+) | Capture une **copie** du flux des apps qui l'autorisent, via `MediaProjection` ; ne traite pas le son original ; l'app doit être lisible en capture ; bande passante/qualité dépendantes de la source ; pas de capture des sorties protégées (`USAGE_*` / DRM). Sonic Sphere l'expose en bêta, avec double lecture possible si l'app source n'est pas mise en pause → ce n'est pas un traitement « in-place » |
| Rôle « préféré » pour l'assistant / suppression audio | Pas d'API publique pour s'insérer dans le chemin audio d'une autre app |
| Musicolet en particulier | Lecteur local sans API d'effets ; non modifiable ; statut **BLOCKED** |

Conclusion : traiter le son original de Musicolet reste **BLOCKED**. La seule option sans root est
la capture bêta (copie, app compatible), documentée avec ses limites ; aucune revendication de
traitement du son original n'est faite.

## 6. Protocole de validation Pixel 6a (à exécuter quand un appareil est disponible)

Matériel : Pixel 6a (Android à jour), casque filaire, casque Bluetooth. Outils : `adb`,
`dumpsys media.audio_flinger`, `dumpsys audio`, `dumpsys meminfo`, `dumpsys batterystats`,
Perfetto (`trace_config_detailed.textproto`), `logcat`.

1. Préparer : build release signé, `adb install -r SonicSphere.apk` (ou APK v0.7.1), Wi-Fi et
   notifications coupés pour la mesure, luminosité fixe, batterie > 50 %, température
   `adb shell dumpsys battery | grep temperature`.
2. Scénarios fonctionnels (checklist, cocher OK/KO) :
   - lecture musique locale (MP3/AAC/FLAC/OGG/WAV) 3 min ; pause/reprise ; seek ;
   - 3D, 4D, 8D, 16D, 360 : 30 s chacun, noter différence spatiale, niveau, artefacts ;
   - empilement d'effets (basses + EQ + réverbération + largeur + compresseur) ;
   - MIX : 3 scènes, transitions, pause, reprise, verrouillage ; MIX + changement de mode spatial
     depuis l'overlay, le widget et l'écran Modes ;
   - SMART : verrouillage d'un profil, changement de mode spatial sous SMART, redémarrage de
     l'app (config restaurée, aucune lecture relancée automatiquement) ;
   - changement de mode pendant la lecture (3D→8D→16D), vérifier continuité (pas de clic, pas
     d'arrêt) ;
   - appel entrant (numéro de test) et retour ; autre app audio ; sonnerie ;
   - arrière-plan, écran éteint, notification (pause/play), retour dans l'app ;
   - casque filaire : brancher/débrancher pendant la lecture ; Bluetooth : connecter, changer de
     volume, éloigner le téléphone, déconnecter, reconnecter ;
   - capture externe (bêta) avec une app lectrice autorisant la capture.
3. Mesures :
   - latence : Perfetto trace (tracks `audio`, `mm_audio`, `hal`), ou tone test + enregistrement ;
     reporter la latence de sortie de l'`AudioTrack` (`dumpsys media.audio_flinger`, section
     « Output thread »), plus latence Bluetooth estimée ;
   - CPU : `adb shell top -H -p <pid>` ou Perfetto `sched`/`cpufreq` pendant 60 s de lecture par
     mode ; reporter % CPU et fréquence ;
   - mémoire : `adb shell dumpsys meminfo com.sonicsphere` (PSS total, natif, Java) avant / après
     10 min ; chercher une croissance ;
   - stabilité : `logcat -b crash`, `adb shell dumpsys activity processes | grep sonicsphere`,
     chercher `underrun`/`xrun` dans `dumpsys media.audio_flinger` ;
   - thermique : `dumpsys battery` (température) et `dumpsys thermalservice` après 15 min ;
   - coupures : Perfetto `expected_frame_timeline` / underruns, ou comptage manuel à l'écoute.
4. Résultats attendus :
   - aucun crash/ANR ; lecture fluide ; pas de clic aux transitions ;
   - MIX et SMART restent actifs après un changement de mode spatial (overlay/widget/Modes) ;
   - après redémarrage : mode de base, automatisation, config MIX (scène, pause, verrou),
     config SMART (profil verrouillé) restaurés, aucune lecture audio démarrée ;
   - changement de route sans arrêt ni réinitialisation de configuration ;
   - CPU JVM de référence : 0,6–1,2 % du temps réel par mode (voir `DSP_VALIDATION_V071.md`) ;
     sur appareil, s'attendre à plusieurs pourcents, à mesurer.
5. Consigner chaque mesure dans `docs/TEST_REPORT_V071.md` (section « appareil réel ») avec
   modèle, build, date, résultat OK/KO/NON TESTÉ.

Statut actuel : protocole **non exécuté** (aucun appareil physique). Tous les scénarios
Pixel 6a / filaire / Bluetooth / appels / latence réelle sont **NOT VERIFIED**.
