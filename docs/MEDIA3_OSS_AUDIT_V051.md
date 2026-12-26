# Audit Media3 et recherche open source — Sonic Sphere v0.5.1-alpha01

Date : 26/12/2026. Complète `docs/OPEN_SOURCE_RESEARCH_V05.md` (mêmes règles : aucune dépendance
sans licence claire, bénéfice démontré et mention dans `NOTICE` ; aucun code GPL copié).

> **Correction v0.5.1.1-alpha01 (26/12/2026)** — l'audit initial de v0.5.1 s'arrêtait à 1.9.3 et
> indiquait à tort que 1.9.3 était la dernière version stable compatible avec `compileSdk 35`.
> Deux versions correctives de la branche 1.9 ont été publiées depuis : **1.9.4** (mai 2026) et
> **1.9.5** (notes du 15/12/2026, publiée le 21/12/2026). Leur métadonnées AAR exigent toujours
> `minCompileSdk=35`. **Media3 1.9.5 est donc la dernière version stable compatible et elle est
> retenue pour v0.5.1.1-alpha01** (voir « Audit de Media3 1.9.5 » ci-dessous). Le reste du
> document est conservé comme historique de l'audit v0.5.1, avec les mises à jour 1.9.5.

## 1. Audit de la dépendance Media3

### État de départ et versions examinées

- Version du projet avant v0.5.1 : **AndroidX Media3 1.5.1** (`media3-exoplayer`, `media3-session`).
- Dernière version stable au 26/12/2026 : **1.11.2** (15/12/2026), après 1.10.2, 1.10.1 (12/05/2026),
  1.10.0 (25/03/2026), 1.9.5 (notes du 15/12/2026, publiée le 21/12/2026), 1.9.4 (mai 2026) et
  1.9.3 (13/03/2026).
- Les versions **1.10.0 et suivantes exigent `compileSdk 36`** (`minCompileSdk=36` dans les
  métadonnées AAR) ; le projet compile avec `compileSdk 35` (AGP 8.6.1, Kotlin 2.0.21). Les
  utiliser imposerait une montée de version d'AGP et de SDK hors du périmètre d'une release de
  stabilisation.
- **Dernière version stable compatible : 1.9.5** (l'audit v0.5.1 avait retenu 1.9.3 en omettant
  1.9.4 et 1.9.5). Voir l'audit détaillé de 1.9.5 ci-dessous.
- Toutes ces versions restent publiées par AndroidX sous **Apache-2.0** (`androidx.media3`),
  dépôt actif `https://github.com/androidx/media`.

### Changements utiles entre 1.5.1 et 1.9.5 (notes de version officielles)

| Version | Changements pertinents pour Sonic Sphere |
|---|---|
| 1.6.0 | Correctifs notification, MediaSession, service de premier plan, gestion des erreurs de lecture |
| 1.8.0 | Compteur d'underruns du `DefaultAudioSink`, récupération après la première erreur de lecture, correctif de `flush` dans `BaseAudioProcessor` |
| 1.9.0 | Index MP3 et seek CBR corrigés, `AudioProcessor` conscient du seek (réinitialisation correcte après déplacement), corrections de session |
| 1.9.1 | ReplayGain LAME pour MP3, correctifs MediaSession, correction d'un NPE au seek |
| 1.9.2 | `ProgressiveMediaSource` : la timeline obsolète ne supprime plus les périodes en file |
| 1.9.3 | Lecture bloquée sur une playlist gapless en mode offload compressé corrigée |
| 1.9.4 | Effets : réglage explicite de `GL_DRAW_BUFFER` / `GL_READ_BUFFER` à la sortie d'un contexte sans surface (aucun impact sur la lecture audio) |
| 1.9.5 | Audio : horodatage `AudioTrack` qui continuait à être interrogé toutes les 10 s lors d'une transition de piste en lecture offload consécutive (perte pouvant atteindre 10 s dans la position rapportée) |

### Audit de Media3 1.9.5 (correction v0.5.1.1)

Vérifié le 26/12/2026 sur les artefacts officiels (`dl.google.com/android/maven2`) et les notes de
version du dépôt `androidx/media` (tag `1.9.5`).

| Point vérifié | Résultat |
|---|---|
| Publication | Tag GitHub `1.9.5` du 21/12/2026 (notes de version datées du 15/12/2026), déjà présent sur Google Maven |
| Licence | Apache-2.0, inchangée |
| `minCompileSdk` (AAR `media3-exoplayer` 1.9.5 et `media3-session` 1.9.5) | **35** |
| `minAndroidGradlePluginVersion` | 1.0.0 (`aarMetadataVersion=1.0`, `coreLibraryDesugaringEnabled=false`) |
| Dépendances de `media3-exoplayer` 1.9.5 | identiques à 1.9.3 en dehors du numéro 1.9.5 : `media3-common/container/database/datasource/decoder/extractor` 1.9.5, `annotation` 1.6.0, `collection` 1.2.0, `core` 1.8.0, `exifinterface` 1.3.6, `kotlin-stdlib` 2.0.20 |
| Dépendances de `media3-session` 1.9.5 | identiques à 1.9.3 : `media3-common/datasource` 1.9.5, `collection` 1.2.0, `media` 1.7.0, `core` 1.8.0 |
| Nouveaux modules / permissions | aucun |
| Compatibilité projet | `compileSdk 35` ≥ 35, `targetSdk 35`, `minSdk 29`, AGP 8.6.1 ≥ 1.0.0, Gradle 8.7, Kotlin 2.0.21 (stdlib Media3 2.0.20) → **compatible** |
| Changements d'API | aucun (notes 1.9.4 et 1.9.5 : correctifs internes uniquement) ; aucune migration de code nécessaire |
| MP3 / décodage / seek | aucun changement dans 1.9.4–1.9.5 ; les correctifs MP3/seek de 1.9.0–1.9.3 restent acquis |
| Playlists / gapless | 1.9.5 corrige la position rapportée lors d'une transition de piste en lecture **offload compressé** ; Sonic Sphere n'utilise pas l'offload (chaîne `AudioProcessor` custom, sortie PCM 48 kHz), donc impact direct faible mais correctif sans risque |
| `AudioProcessor` | aucun changement d'API ni de comportement de `flush`/`seek` en 1.9.4–1.9.5 |
| MediaSession / service / focus audio | aucun changement dans les notes 1.9.4–1.9.5 ; correctifs 1.9.1–1.9.3 conservés |
| Paramètres de sortie / underruns | aucun changement ; le compteur d'underruns de 1.8.0 reste disponible |
| Décision | **Mise à jour 1.5.1 → 1.9.3 → 1.9.5 retenue** : dernière stable compatible, mêmes dépendances, aucun changement d'API, correctif audio mineur ; 1.10+ reste exclu (`compileSdk 36` requis) et 1.11.x n'est pas utilisé |

Bénéfice concret : meilleur seek sur les MP3 (format de la piste de référence), réinitialisation
correcte des `AudioProcessor` après seek, récupération d'erreur et comptage d'underruns côté
`AudioSink`, correctifs MediaSession/notification.

### Compatibilité et migrations nécessaires

- Aucun nouveau module : toujours `media3-exoplayer` et `media3-session` (mêmes modules
  transitifs `media3-common`, `media3-datasource`, `media3-decoder`, `media3-extractor`), licence
  inchangée, aucune dépendance ni permission supplémentaire.
- Deux migrations d'API compilées et validées :
  1. `DspAudioProcessor` (sous-classe de `BaseAudioProcessor`) surcharge désormais
     `onFlush(streamMetadata: AudioProcessor.StreamMetadata)` au lieu de `onFlush()`.
  2. `MusicRenderersFactory` appelle `setEnableAudioOutputPlaybackParameters(false)` (nouvelle
     signature) pour conserver la sortie PCM 48 kHz stéréo 16 bits dans `DspAudioProcessor`.
- Aucune autre adaptation : `MusicService` (`MediaSessionService`), `DefaultMediaNotificationProvider`,
  `MediaController`, `setWakeMode`, `handleAudioBecomingNoisy` restent compatibles.
- L'avertissement lint `GradleDependency` (versions plus récentes disponibles) est attendu : les
  versions 1.10+ ne sont pas compatibles avec `compileSdk 35`.

### Vérifications exécutées avec 1.9.3 (v0.5.1-alpha01)

- **Suite complète** : 231 tests existants passaient déjà avec 1.9.3 avant l'ajout des correctifs
  v0.5.1 ; **245 tests, 0 échec, 0 erreur, 0 ignoré** sur le build final.
- **Lint** : 0 erreur, 14 avertissements (dont `GradleDependency`).
- **Émulateur Android 15** avec l'APK Release 1.9.3 : import SAF, lecture MP3 (`c2.android.mp3.decoder`),
  seek, pause/reprise, avance automatique de file, fin de file, A/B, changement de mode en
  lecture, lecture en arrière-plan, écran éteint, notification (`mediaPlayback`, id 4102),
  MediaSession (pause/play/next), perte de focus audio sur appel simulé puis reprise, fichier
  supprimé → erreur rattrapée et piste suivante jouée. Aucun crash, aucune ANR.
- **Non vérifié** : comportement sur appareil physique (décodeurs matériels, sortie audio réelle,
  casque/Bluetooth) — voir `docs/releases/v0.5.1-alpha01.md`.

### Vérifications exécutées avec 1.9.5 (v0.5.1.1-alpha01)

- **Build** : `./gradlew --no-daemon :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
  :app:assembleRelease` → BUILD SUCCESSFUL, compilation sans changement de code.
- **Suite complète** : **245 tests, 0 échec, 0 erreur, 0 ignoré** (27 suites, inchangées ; aucun
  test JVM ne référence directement les classes Media3, le comportement Media3 est couvert par
  l'émulateur).
- **Lint** : 0 erreur, 14 avertissements (dont `GradleDependency`, attendu tant que 1.10+ exige
  `compileSdk 36`).
- **APK** : Release 27 337 949 octets, SHA-256
  `38894bfa236d4e7bc64611dd66a31f7d1076ab1b6946efd8cac0cd393bfefcb9`, versionCode 7,
  versionName `0.5.1.1-alpha01`, signature v2, zipalign OK.
- **Émulateur Android 15** (APK Release 1.9.5 installé en mise à jour de v0.5.1) : import SAF
  M4A/OGG/FLAC/MP3, décodage `c2.android.aac.decoder`, `c2.android.flac.decoder`,
  `c2.android.mp3.decoder`, `c2.android.vorbis.decoder` et WAV, MP3 CC0 3:30
  (« DSP : 44100 Hz · 2 canaux · PCM 16 bits »), seek 0:38 → 2:44, pause/reprise, avance de file
  inter-formats 1/5 → 5/5 puis arrêt, répétition non/fichier/morceau, aléa (3/5 → 2/5), lecture
  en arrière-plan et écran éteint (PLAYING), notification pause/play/suivant, MediaSession
  pause/play/next, appel entrant simulé (PAUSED sur perte de focus, reprise après annulation),
  fichier supprimé → `ERROR_CODE_IO_FILE_NOT_FOUND`, piste suivante jouée, A/B TRAITÉ ↔ ORIGINAL
  et « A/B égalisé » (⚖), 360 → 8D et Spatial Widener en lecture, SMART sur PCM réel, 0 crash,
  0 ANR.
- **Non vérifié** : sortie audio réelle et écoute (émulateur `-no-audio`), appareil physique
  (décodeurs matériels, casque/Bluetooth, underruns), et correctif offload de 1.9.5 (l'offload
  n'est pas utilisé par Sonic Sphere).

### Décision

**Décision v0.5.1 : 1.5.1 → 1.9.3 retenue** ; **corrigée en v0.5.1.1 : 1.9.5 retenue**
(dernière version stable compatible avec le SDK de compilation du projet, correctifs seek MP3 /
`AudioProcessor` / session conservés, aucune dépendance supplémentaire, pas de changement d'API).
Prochaine étape envisageable : passer à Media3 1.11.x lors d'une montée `compileSdk 36` / AGP
dédiée, hors périmètre de cette maintenance.

## 2. Recherche open source — continuité v0.5.1

Aucun nouveau projet tiers n'a été intégré dans cette version. Les décisions v0.5 restent
valables (statistiques GitHub relevées le 26/12/2026 dans `docs/OPEN_SOURCE_RESEARCH_V05.md`) :

| Projet | Licence | Décision | Raison |
|---|---|---|---|
| AndroidX Media3 1.9.5 | Apache-2.0 | **Utilisé** (`media3-exoplayer`, `media3-session`) | Décodage, transport PCM, `MediaSession`, notification, service de premier plan ; aucun DSP délégué |
| ExoPlayer (ancien dépôt) | Apache-2.0 | Non utilisé | Déprécié au profit d'`androidx/media` |
| RetroMusicPlayer, Fossify Music Player, OuterTune, InnerTune, SimpMusic, RiMusic | GPL-3.0 | **Étude seule, aucune copie** | Copyleft fort incompatible avec Apache-2.0 ; aucun algorithme DSP réutilisable (tous s'appuient sur Media3) |
| TarsosDSP | GPL-3.0 | Exclu | GPL ; analyse tempo/flux/onsets déjà originale et testée |
| Oboe | Apache-2.0 | Non intégré, candidat | Sortie AudioTrack gérée par Media3 ; à reconsidérer seulement si la latence mesurée sur Pixel 6a est insuffisante |
| fxdsp, MWEngine | MIT | Non intégrés | Inactif / surdimensionné (NDK) ; le DSP Kotlin existant est sans allocation |
| SpeexDSP, libsamplerate | BSD | Non intégrés | `SincResampler` original (48 taps, SNR > 55 dB) suffisant |

- **Aucun code GPL n'a été copié.** Aucune nouvelle dépendance tierce n'a été ajoutée en v0.5.1.
- Le fichier `NOTICE` est mis à jour : Media3 **1.9.5** (Apache-2.0).
- Les pistes de test (`app/src/test/resources/music/*.wav`) et le médley MP3 de validation
  (`reference_cc0_medley.mp3`, hors dépôt) sont du contenu original CC0 du projet ; la vidéo
  YouTube fournie par le propriétaire n'a été ni téléchargée ni redistribuée.

## 3. Modèle de compatibilité audio externe (inchangé)

| Chemin | Statut v0.5.1 |
|---|---|
| A — lecture interne Sonic Sphere | **Actif** : musique locale importée via SAF + générateur interne, traités par `EngineCore` |
| B — `AudioEffect` sur la session d'une application tierce | Non supporté (identifiant de session non exposé) |
| C — effet système global | Non supporté sans root / privilège / contournement |
| D — `AudioPlaybackCapture` | Copie expérimentale uniquement (consentement `MediaProjection`), jamais présentée comme un traitement en place |

Aucune promesse n'est faite sur le traitement de Musicolet ou d'une autre application.
