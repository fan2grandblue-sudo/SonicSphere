# Audit Media3 et recherche open source — Sonic Sphere v0.5.1-alpha01

Date : 26/12/2026. Complète `docs/OPEN_SOURCE_RESEARCH_V05.md` (mêmes règles : aucune dépendance
sans licence claire, bénéfice démontré et mention dans `NOTICE` ; aucun code GPL copié).

## 1. Audit de la dépendance Media3

### État de départ et versions examinées

- Version du projet avant v0.5.1 : **AndroidX Media3 1.5.1** (`media3-exoplayer`, `media3-session`).
- Dernière version stable au 26/12/2026 : **1.11.2** (15/12/2026), après 1.10.1 (12/05/2026),
  1.10.0 (25/03/2026) et 1.9.3 (13/03/2026).
- Les versions **1.10.0 et suivantes exigent `compileSdk 36`** (`minCompileSdk=36` dans les
  métadonnées AAR) ; le projet compile avec `compileSdk 35` (AGP 8.6.1, Kotlin 2.0.21). Les
  utiliser imposerait une montée de version d'AGP et de SDK hors du périmètre d'une release de
  stabilisation.
- **Dernière version stable compatible : 1.9.3.** C'est celle qui est retenue.
- Toutes ces versions restent publiées par AndroidX sous **Apache-2.0** (`androidx.media3`),
  dépôt actif `https://github.com/androidx/media`.

### Changements utiles entre 1.5.1 et 1.9.3 (notes de version officielles)

| Version | Changements pertinents pour Sonic Sphere |
|---|---|
| 1.6.0 | Correctifs notification, MediaSession, service de premier plan, gestion des erreurs de lecture |
| 1.8.0 | Compteur d'underruns du `DefaultAudioSink`, récupération après la première erreur de lecture, correctif de `flush` dans `BaseAudioProcessor` |
| 1.9.0 | Index MP3 et seek CBR corrigés, `AudioProcessor` conscient du seek (réinitialisation correcte après déplacement), corrections de session |
| 1.9.1 | ReplayGain LAME pour MP3, correctifs MediaSession, correction d'un NPE au seek |
| 1.9.2 | `ProgressiveMediaSource` : la timeline obsolète ne supprime plus les périodes en file |
| 1.9.3 | Lecture bloquée sur une playlist gapless en mode offload compressé corrigée |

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

### Vérifications exécutées avec 1.9.3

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

### Décision

**Mise à jour 1.5.1 → 1.9.3 retenue** : dernière version stable compatible avec le SDK de
compilation du projet, correctifs utiles pour le seek MP3, les `AudioProcessor` et la session,
aucune dépendance supplémentaire, suite complète et parcours émulateur validés. Prochaine étape
envisageable : passer à Media3 1.11.x lors d'une montée `compileSdk 36` / AGP dédiée, hors
périmètre de v0.5.1.

## 2. Recherche open source — continuité v0.5.1

Aucun nouveau projet tiers n'a été intégré dans cette version. Les décisions v0.5 restent
valables (statistiques GitHub relevées le 26/12/2026 dans `docs/OPEN_SOURCE_RESEARCH_V05.md`) :

| Projet | Licence | Décision | Raison |
|---|---|---|---|
| AndroidX Media3 1.9.3 | Apache-2.0 | **Utilisé** (`media3-exoplayer`, `media3-session`) | Décodage, transport PCM, `MediaSession`, notification, service de premier plan ; aucun DSP délégué |
| ExoPlayer (ancien dépôt) | Apache-2.0 | Non utilisé | Déprécié au profit d'`androidx/media` |
| RetroMusicPlayer, Fossify Music Player, OuterTune, InnerTune, SimpMusic, RiMusic | GPL-3.0 | **Étude seule, aucune copie** | Copyleft fort incompatible avec Apache-2.0 ; aucun algorithme DSP réutilisable (tous s'appuient sur Media3) |
| TarsosDSP | GPL-3.0 | Exclu | GPL ; analyse tempo/flux/onsets déjà originale et testée |
| Oboe | Apache-2.0 | Non intégré, candidat | Sortie AudioTrack gérée par Media3 ; à reconsidérer seulement si la latence mesurée sur Pixel 6a est insuffisante |
| fxdsp, MWEngine | MIT | Non intégrés | Inactif / surdimensionné (NDK) ; le DSP Kotlin existant est sans allocation |
| SpeexDSP, libsamplerate | BSD | Non intégrés | `SincResampler` original (48 taps, SNR > 55 dB) suffisant |

- **Aucun code GPL n'a été copié.** Aucune nouvelle dépendance tierce n'a été ajoutée en v0.5.1.
- Le fichier `NOTICE` est mis à jour : Media3 **1.9.3** (Apache-2.0).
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
