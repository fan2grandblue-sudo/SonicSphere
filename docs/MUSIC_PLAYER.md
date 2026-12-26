# Lecteur de musique local et pipeline DSP — Sonic Sphere v0.5 / v0.5.1 / v0.6

> **Mise à jour v0.6.0-alpha01** : (1) `MusicSnapshot.isActive` (`playing || (playWhenReady && !ended)`) —
> Media3 conserve `playWhenReady = true` à `STATE_ENDED` ; avant, le bouton Lecture du widget et
> celui du mini-lecteur appelaient `pause()` après la fin de la file. Désormais `togglePlay`,
> `musicPlayPause`, `togglePlayPause` et `musicPreparing` utilisent `isActive`, et `play()` après
> `STATE_ENDED` repart du **premier morceau** de la file (`seekTo(0, 0)`). Vérifié sur émulateur
> (APK Release) : file terminée sur « Wide Stereo » → `STOPPED` → un appui sur Lecture (mini-lecteur
> ou widget 4×2) → `PLAYING` sur « Acoustic Sketch » (1/9). (2) En SMART et MIX, les couches rapides
> de l'accueil (Bass/Clarity/Space) sont ajoutées au plan réel (`AutomationStack`) et le drapeau A/B
> est transmis à `EngineCore` (`stateBypass = plan.bypass`) : l'A/B fonctionne dans tous les modes.
> (3) `PcmDspStage.configure()/reset()` appellent `smart.resetAnalysis()` (réinitialisation de la
> fenêtre d'analyse sûre pour le thread audio) au lieu de `SmartEngine.reset()`. (4) `requestPlay()`
> route le bouton Play principal vers la musique locale si `musicPreferred` est vrai, sinon vers le
> générateur de démo. Tests : `MusicSnapshotTest` (6), `AutomationStackTest` (6), `SmartEngineTest`
> (+2) → 259 tests JVM / 29 suites.


Ce document décrit l'architecture réelle du lecteur de musique locale introduit en v0.5.0-alpha01
(mis à jour en v0.5.1-alpha01 : fondu de changement de plan, récupération d'erreur, seuil de
confiance SMART sur voix seule ; Media3 1.9.5 en v0.5.1.1-alpha01 ; voir §10)
(`com.sonicsphere.music.*`, `com.sonicsphere.core.music.*`, `MusicSheet.kt`). Aucune page HTML
supplémentaire n'a été créée : la bibliothèque s'ouvre dans un panneau Compose déjà dans la même
fenêtre (`ModalBottomSheet`), accessible depuis le tiroir « Outils » (appui long sur le logo), et
un mini-lecteur est injecté par `bridge.js` sur `home.html` sans modifier le fichier HTML.

## 1. Chaîne audio réelle

```
Fichier local (URI SAF, sans copie)
  → Media3 ExoPlayer 1.9.5 (décodeur Android : MP3, AAC/M4A, FLAC, OGG Vorbis, Opus, WAV…)
  → PCM brut du décodeur (entier 16 bits ou flottant, mono ou stéréo, 8–384 kHz)
  → DspAudioProcessor (BaseAudioProcessor, maillon de la chaîne custom du DefaultAudioSink)
  → PcmDspStage :
        rééchantillonnage sinc fenêtré 48 taps / 512 phases vers 48 kHz stéréo flottant
        (copie bit-exacte si le taux est déjà 48 kHz)
        → analyse SMART sur le PCM pré-DSP (donc sur la musique réelle)
        → EngineCore (EQ, basses, sub-harmonic, clarté, widener, warmth, spatial 3D/4D/8D/16D/360,
          MIX, presets, A/B, limiteur de sécurité)
        → PCM 16 bits stéréo 48 kHz (arrondi ×32768)
  → sortie audio Android (AudioTrack du DefaultAudioSink, 48 kHz, stéréo, PCM 16 bits)
```

- La sortie est **toujours** 48 kHz / stéréo / PCM 16 bits ; le rendu flottant du `AudioSink` est
  désactivé pour que le chemin entier passe par `DspAudioProcessor`.
- `SincResampler` : filtre passe-bas 48 taps (fenêtre de Blackman, marge 4 %, coupure 0,96×min(1,
  out/in)), SNR mesuré > 55 dB, réjection d'alias > 45 dB (test JVM).
- `PcmDspStage` ne réalise **aucune allocation** après `configure()` (tampons préalloués, blocs DSP
  ≤ 1024 trames).
- Le générateur interne de démonstration (legacy `PlaybackThread` / `AudioService`) reste
  disponible ; il est **mutuellement exclusif** avec la musique : lancer la musique arrête le
  legacy (`stopLegacyForMusic()`), et inversement.

## 2. Import (Storage Access Framework)

- `ActivityResultContracts.OpenMultipleDocuments` avec MIME `audio/*`, `application/ogg`,
  `application/octet-stream`, `application/x-flac`.
- Aucune copie du fichier : l'URI est conservée et `takePersistableUriPermission` est demandé
  (lecture) ; le morceau reste lisible après redémarrage de l'application.
- Métadonnées réelles uniquement : `ContentResolver.query` (titre, artiste, album, durée, taille),
  puis `MediaMetadataRetriever` en complément ; si un champ est absent il reste vide (jamais
  inventé). La durée est aussi confirmée par le lecteur (`onPlaybackStateChanged`).
- Pochette : `MediaMetadataRetriever.embeddedPicture`, redimensionnée ≤ 384 px, stockée en JPEG
  dans `filesDir/artwork/<id>.jpg` et affichée dans la fiche « En cours ».
- Fichiers rejetés proprement : URI inaccessible, taille nulle, métadonnées illisibles ou durée
  nulle → message d'erreur, le morceau n'entre pas dans la bibliothèque.
- Formats : tous ceux que les décodeurs de la plateforme Android décodent (testés sur émulateur
  Android 15 : MP3, M4A/AAC, OGG Vorbis, FLAC). Un fichier supprimé ou illisible déclenche une
  erreur `Player.STATE_IDLE`/`PlaybackException`, est signalé et le lecteur passe au morceau
  suivant sans planter (vérifié sur émulateur avec un fichier supprimé après import).
- **Récupération d'erreur (v0.5.1)** : `MusicController.onPlayerError` s'appuie sur
  `PlaybackErrorPolicy.Tracker` (Kotlin pur, `core/music/PlaybackErrorPolicy.kt`). Le morceau en
  échec est mémorisé ; la lecture reprend sur le premier élément suivant de la file qui n'a pas
  encore échoué (`repeat ALL` boucle sur la file, `repeat ONE` ne réessaie pas le même fichier en
  boucle, `repeat OFF` s'arrête en fin de file). Si tous les morceaux échouent, le lecteur
  s'arrête proprement. Toute action explicite (lecture, suivant, précédent, nouvelle file,
  retrait) réinitialise la mémoire d'échec. Message affiché : « « titre » illisible — morceau
  suivant. » Vérifié sur émulateur : MP3 supprimé → `ERROR_CODE_IO_FILE_NOT_FOUND`, piste
  suivante lue jusqu'au bout, aucun crash.

## 3. Bibliothèque (`MusicLibrary`, `MusicController`)

- Champs : titre, artiste, album, durée (ms), URI, date d'ajout, dernière lecture, nombre
  d'écoutes, format.
- Tri : Titre, Artiste, Album, Durée, Récents, Ajoutés (`TrackSort`).
- Recherche insensible à la casse et aux accents sur titre, artiste et album.
- « Récents » : ordre par dernière lecture (`markPlayed` à chaque démarrage de piste).
- Persistance : JSON dans `SharedPreferences("sonic_sphere_music")` (bibliothèque + session de
  lecture : file, index, position, répétition, aléa, A/B égalisé, mode de tri, dernière piste).
  La file est reconstruite au démarrage et la session est restaurée en pause (sans lecture
  automatique).

## 4. Commandes et file d'attente (`PlaybackQueue`)

- Play, pause, reprise, morceau précédent/suivant, seek (ms ou fraction), progression, titre /
  artiste / album / pochette, répétition (non / file / un morceau), aléa, file d'attente
  (ajouter, retirer, vider), suppression de la bibliothèque, lecture directe d'un morceau.
- La file est gérée par Sonic Sphere (`PlaybackQueue`) : ordre de lecture, tirage aléatoire sans
  répétition immédiate, index après retrait, suivant/précédent avec historique. ExoPlayer reçoit
  la file complète (`setMediaItems(items, index, positionMs)`) ; `setShuffleModeEnabled(false)` et
  la répétition sont délégués à ExoPlayer (`REPEAT_MODE_OFF/ALL/ONE`).
- À la fin d'une piste, ExoPlayer enchaîne la suivante de la file (vérifié sur émulateur : 8
  morceaux lus successivement puis arrêt en fin de file / boucle avec « Répét. : file »).
- Précédent : piste précédente de la file (ou redémarrage de la piste courante selon l'historique
  de lecture).

## 5. Lecture en arrière-plan, MediaSession, notification

- `MusicService` étend `MediaSessionService` (Media3 1.9.5), déclaré dans le manifeste avec
  `foregroundServiceType="mediaPlayback"` et l'intent-filter
  `androidx.media3.session.MediaSessionService`.
- `ExoPlayer` configuré avec :
  - `MusicRenderersFactory` (chaîne DSP custom ci-dessus) ;
  - `AudioAttributes` `USAGE_MEDIA` / `CONTENT_TYPE_MUSIC`, `handleAudioFocus=true` (pause sur
    perte de focus, reprise sur gain durable, duckage sur perte transitoire — comportement
    standard Media3) ;
  - `handleAudioBecomingNoisy=true` (pause au débranchement casque / Bluetooth) ;
  - `setWakeMode(C.WAKE_MODE_LOCAL)` + permission `WAKE_LOCK` (lecture écran éteint, Wi-Fi/CPU
    en veille) ;
  - session `sonicsphere_music`, commandes Media3 par défaut (play/pause/seek/next/prev).
- Notification média : `DefaultMediaNotificationProvider`, identifiant 4102, canal
  `sonic_music` (« Lecture musique », importance basse), petite icône `ic_stat_sphere`, catégorie
  `transport`, actions précédent / lecture-pause / suivant, titre + artiste réels, pochette si
  disponible. La notification est émise par le service au premier plan
  (`isForeground=true`, `foregroundId=4102`).
- Contrôles : écran verrouillé, boutons casque/Bluetooth et commandes système passent par la
  MediaSession (API publique Android). Non testés sur matériel réel (pas de Pixel 6a ni de casque).
- `MusicController` (thread principal) pilote un `MediaController` asynchrone et publie un
  `MusicSnapshot` volatile lu par `EngineHub`/Compose ; durée et états (playing, buffering,
  preparing, erreur) sont mis à jour par `Player.Listener`.
- Permission `POST_NOTIFICATIONS` demandée au premier lancement de lecture (Android 13+).

## 6. A/B fiable

- **A = PCM décodé original**, **B = PCM traité**, un seul flux, un seul moteur, pas de second
  lecteur.
- Le limiteur de sécurité d'`EngineCore` a une avance de 64 trames (1,33 ms à 48 kHz) : le chemin
  traité (B) est donc retardé de 64 trames. `PcmDspStage` retarde le chemin contourné (A) de
  **64 trames** également (`BYPASS_ALIGN_FRAMES`) : A reste le PCM décodé **bit-exact**, simplement
  aligné en temps sur B. Sans cet alignement, basculer A↔B décalait la forme d'onde de 1,33 ms.
- Le contournement est celui d'`EngineCore` (`EngineParams.bypass`) : une fois le fondu terminé,
  la sortie est la copie exacte de l'entrée (hors délai d'alignement) ; le passage A↔B est un
  fondu croisé court, suivi d'une rampe d'alignement de 32 échantillons.
- **Fondu de changement de plan (v0.5.1)** : quand un nouveau plan change réellement le chemin de
  traitement (bypass, mode spatial, types d'effets, A/B égalisé), `EngineCore` baisse la sortie
  à zéro en 4 ms (192 trames à 48 kHz), applique le nouveau plan à zéro, remet à zéro l'avance du
  limiteur (64 trames, pour que l'ancien plan ne se mélange pas au nouveau), puis remonte en
  4 ms. Sans allocation sur le thread audio. Mesures JVM sur sinusoïde 220 Hz (raccord sans fondu
  → avec fondu) : 8D→360 0,07 → 0,02 FS ; 8D→bypass 0,07 → 0,01 FS ; 360→8D+widener 0,19 →
  0,01 FS. Le saut important de l'ancienne bascule instantanée est donc supprimé.
- **A/B égalisé en mode ORIGINAL (v0.5.1)** : `EngineHub` transmet désormais `abLoudnessMatch` au
  chemin ORIGINAL ; auparavant, passer en A avec « A/B égalisé » actif perdait l'appariement de
  niveau.
- **Mode séparé de validation « A/B égalisé »** (`abLoudnessMatch`, désactivé par défaut, bascule
  « A/B égalisé » dans le panneau Musique et le mini-lecteur) : les deux chemins restent rendus en
  parallèle ; leur RMS glissant (400 ms) est comparé et chaque côté reçoit un gain lent (80 ms)
  vers la puissance de la source la plus faible (gain borné 0,25–1). Mesure JVM sur 7 morceaux :
  écart RMS B égalisé vs A ≤ 0,27 dB ; écart A égalisé vs B égalisé 0,18 dB ; le signal reste
  traité (différence vs A > −25 dB). Hors de ce mode, A est bit-exact et non atténué.
- L'interface reflète l'état réel : « A/B égalisé » / « A/B ⚖ » seulement quand le mode est actif.

## 7. SMART sur PCM réel

- `SmartEngine.analyze` reçoit le PCM pré-DSP de chaque bloc de la musique (48 kHz stéréo),
  jamais un générateur ni une valeur simulée.
- Mesures : RMS, pic, facteur de crête, enveloppe lissée 28 Hz + profondeur de modulation
  (syllabique), spectre FFT 4096 / hop 2048 (10 bandes d'octave, centroïde, ratios < 250 Hz /
  250–4 kHz / > 4 kHz, bande voix 300–3 400 Hz), flux spectral, détection d'onsets avec
  interpolation parabolique du pic de flux (précision infra-hop) puis affinage de la période par
  cohérence de phase des onsets, tempo + confiance, silence, signal faible, écrêtage.
- BPM affiché uniquement si `tempoConfidence ≥ 0,60` (seuil EngineHub et bridge) ; sinon
  `LIVE` / `STANDBY` / `BYPASS`. L'ancien 124 BPM codé en dur n'est plus utilisé.
- **Voix seule (v0.5.1)** : quand le contenu est dominé par la voix (`voiceScore ≥ 0,70`) sans
  énergie basse (`lowRatio < 0,10`), la confiance de tempo est multipliée par 0,35. Résultats :
  voix 180,07 BPM → confiance 0,25 (masqué) ; acoustique 179,90 → 0,34 (masqué) ; électronique
  128,02 BPM / 0,74 et basses 100,02 / 0,74 inchangés ; dynamique 120,40 / 0,74 inchangé.
- Automatisation (`SmartEngine.tick`, toutes les ~400 ms) : règles pondérées → profil candidat,
  hystérésis (maintien 1,2 s, séjour minimal 4,5 s, anti-oscillation), intensité adaptative
  bornée 0,2–1, gel du mouvement sur silence, réduction d'intensité sur écrêtage. Les réglages
  manuels (couches EQ/Studio/mode) ne sont **pas** modifiés : SMART ne pilote le graphe que
  lorsque le mode d'automatisation SMART est actif.
- Résultats mesurés (tables complètes dans `docs/DSP_MUSIC_VALIDATION_V05.md`) : électronique
  128,02 BPM (confiance 0,74), basses 100,02 (0,74), acoustique 179,90 = double temps de 90
  (0,34 en v0.5.1, BPM masqué), voix 180,07 (0,25 en v0.5.1, BPM masqué), orchestral 127,63
  mais confiance 0,27 → BPM masqué, large stéréo 119,97 (0,98), dynamique 120,40 (0,74).
- Limites connues : ambiguïté d'octave réduite (le double temps sur l'acoustique et le rythme
  syllabique de la voix sont désormais masqués par le seuil de confiance) sans être résolue,
  motifs ambient réguliers (pings) détectés comme tempo ; le tempo estimé n'est pas un tempo
  musical garanti.

## 8. Performance

- WebView : `window.Sonic.setForeground(bool)` (cycle de vie Compose + panneaux/overlay) ;
  boucle de rendu `requestAnimationFrame` limitée à 30 FPS en lecture, 8 FPS au repos, 0 quand
  l'application est en arrière-plan ; `applyState` ignoré si le JSON est identique ; `applyAudio`
  plafonné à 15 Hz en lecture / 2 Hz en pause / 0 en arrière-plan ; position arrondie à 500 ms
  pour réduire les mises à jour ; dessin sans `shadowBlur` (double trait) ; qualité adaptative
  (120 → 72 pas) si un dessin dépasse 8 ms.
- Audio : aucune allocation dans `PcmDspStage.render`, `EngineCore.render`, `SignalAnalyzer.analyze`
  ni dans la boucle de pose spatiale ; un seul thread audio (celui d'ExoPlayer) ; verrous absents
  du chemin audio (télémétrie volatile).
- Débit mesuré côté JVM (hôte CI, pas le téléphone) : voir §8 du rapport de validation.
- Émulateur logiciel Android 15 : lecture en arrière-plan (file de 8 morceaux en boucle, WebView
  en pause) → ~19 % d'un cœur CPU, 319 Mo de RSS pour le processus (SwiftShader + décodeurs
  logiciels + WebView) ; non représentatif d'un Pixel 6a.

## 9. Limites honnêtes

- Aucun appareil physique (Pixel 6a) : latence réelle, qualité d'écoute au casque, autonomie,
  boutons casque/Bluetooth, verrouillage d'écran et interruptions d'appels ne sont pas mesurés.
- L'émulateur est configuré sans sortie audio (`-no-audio`) : la validation porte sur les états
  MediaSession, la notification, le format négocié, les tests JVM de sortie PCM et les captures,
  pas sur une écoute réelle.
- Le traitement des applications tierces (Musicolet, etc.) reste hors de portée des API publiques
  Android : le modèle A/B/C/D de `docs/OPEN_SOURCE_RESEARCH_V04.md` est conservé tel quel.
- Formats limités aux décodeurs présents sur l'appareil (pas de décodeur tiers embarqué).
- Le mode A/B égalisé est un mode de validation ; il atténue le signal, il n'est pas destiné à
  l'écoute normale.

## 10. Mise à jour v0.5.1-alpha01

- **Media3 1.5.1 → 1.9.3** (Apache-2.0) en v0.5.1, puis **1.9.5** en v0.5.1.1 : dernière version
  stable compatible `compileSdk 35` (1.10+ exigent `compileSdk 36`). Migrations (faites en v0.5.1) :
  `onFlush(StreamMetadata)` dans
  `DspAudioProcessor`, `setEnableAudioOutputPlaybackParameters(false)` dans
  `MusicRenderersFactory`. Détail : `docs/MEDIA3_OSS_AUDIT_V051.md`.
- **Fondu de changement de plan** dans `EngineCore.render()` (`applySwapFade`, `needsSwapFade`,
  `limiter.reset()` + maintien de 64 trames avant le fondu entrant) : voir §6.
- **Récupération d'erreur** : `PlaybackErrorPolicy` + `MusicController.onPlayerError` : voir §2.
- **SMART** : seuil de confiance sur voix seule (`SmartEngine.processHop`) : voir §7.
- **A/B** : `abLoudnessMatch` transmis au chemin ORIGINAL : voir §6.
- **Validation** : 245 tests JVM (14 nouveaux), émulateur Android 15 avec le MP3 de référence CC0
  de 3:30 (import, décodage, lecture, seek, file, A/B, modes, arrière-plan, écran éteint, appel
  simulé, fichier supprimé, SMART). **Non vérifié** : écoute réelle au casque, mesures Pixel 6a,
  casque/Bluetooth, appels réels. Voir `docs/releases/v0.5.1-alpha01.md` et
  `docs/DSP_MUSIC_VALIDATION_V051.md`.
