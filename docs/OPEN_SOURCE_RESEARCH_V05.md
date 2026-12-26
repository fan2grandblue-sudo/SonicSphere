# Recherche open source v0.5 — lecteur de musique, Media3 et décodeurs

Date : 26/12/2026. Complète `docs/OPEN_SOURCE_RESEARCH_V04.md` (mêmes règles : aucune dépendance
ajoutée sans licence claire, bénéfice démontré et report dans `NOTICE`). Statistiques GitHub
relevées le 26/12/2026 via l'API publique (`api.github.com/repos/{owner}/{repo}`) ; elles évoluent.

**Conclusion v0.5 : une seule nouvelle dépendance, AndroidX Media3 1.5.1 (Apache-2.0)** —
`androidx.media3:media3-exoplayer` et `androidx.media3:media3-session` — utilisée uniquement pour
le décodage, le transport PCM vers `DspAudioProcessor`, la MediaSession, la notification et le
service de premier plan. Le DSP reste `EngineCore` (Kotlin original). Aucun code de projet
musical tiers n'est copié.

---

## 1. Nouveaux projets examinés en v0.5

| Projet | URL | Licence (SPDX) | Étoiles | Dernier push | Langage | Rôle | Compatibilité Apache-2.0 | Décision |
|---|---|---|---|---|---|---|---|---|
| **AndroidX Media3** (ExoPlayer, Session) | https://github.com/androidx/media | **Apache-2.0** | 3144 | 24/12/2026 | Java/Kotlin | Bibliothèque média Android officielle : ExoPlayer (décodeurs plateforme, `AudioSink` avec chaîne `AudioProcessor` custom), `MediaSession`, `MediaSessionService`, notification média, focus audio, `becoming noisy` | Oui (même écosystème) | **Intégrée** (1.5.1 : `media3-exoplayer`, `media3-session`). Modules `media3-ui`/`media3-ui-compose` non ajoutés (l'interface reste le WebView + Compose existants). |
| ExoPlayer (ancien dépôt) | https://github.com/google/ExoPlayer | Apache-2.0 | 21924 | 23/12/2025 | Java | Déprécié au profit d'androidx/media | Oui | **Non utilisé** : le code actif est dans `androidx/media`. |
| **RetroMusicPlayer** | https://github.com/RetroMusicPlayer/RetroMusicPlayer | **GPL-3.0** | 5452 | 01/12/2026 | Kotlin | Lecteur local Material You (MediaStore, file, lecture) | **Non** (copyleft fort) | **Étude seule**, aucune copie. |
| **Fossify Music Player** | https://github.com/FossifyOrg/Music-Player | **GPL-3.0** | 1004 | 25/12/2026 | Kotlin | Lecteur local sans pub, widget configurable | **Non** | **Étude seule**. |
| **OuterTune** | https://github.com/OuterTune/OuterTune | **GPL-3.0** | 5496 | 12/10/2026 | Kotlin | Lecteur Material 3 (local + YouTube Music) | **Non** | **Étude seule**. |
| **InnerTune** | https://github.com/z-huang/InnerTune | **GPL-3.0** | 6171 | 13/11/2025 | Kotlin | Client YouTube Music Material 3 | **Non** | **Étude seule**. |
| **SimpMusic** | https://github.com/maxrave-dev/SimpMusic | **GPL-3.0** | 15180 | 25/12/2026 | Kotlin | Application musicale multi-plateforme (backend YouTube Music) | **Non** | **Étude seule**. |
| **RiMusic** | https://github.com/fast4x/RiMusic | **GPL-3.0** | 3886 | 30/07/2025 | Kotlin | Application musicale multilingue | **Non** | **Étude seule**. |

Ces lecteurs GPL-3.0 reposent tous, comme Sonic Sphere, sur **Media3/ExoPlayer** pour la lecture et
l'URI SAF/MediaStore pour l'indexation : les lire n'apporte pas d'algorithme DSP réutilisable, et
leur code ne peut pas être copié dans un projet Apache-2.0. Ils confirment le choix
d'architecture (Media3 + file maison + `MediaSessionService`).

## 2. Projets de la recherche v0.4 (statut confirmé, aucun changement)

| Projet | Licence | Décision v0.5 | Raison |
|---|---|---|---|
| **Eigentone** (Dragjon/eigentone) | GPL-3.0 | **Étude seule** | Copyleft fort ; contournement « shell access » non repris ; aucune ligne copiée. |
| **fxdsp** (kdrag0n/fxdsp) | MIT | Non intégré | Inactif depuis 2023, pas de spatialisation ; nos filtres biquad suffisent. |
| **MWEngine** (igorski/MWEngine) | MIT | Non intégré | Surdimensionné (NDK/SWIG/CMake) pour traiter un flux de lecture ; notre DSP Kotlin est déjà allocation-free. |
| **Oboe** (google/oboe) | Apache-2.0 | Non intégré, candidat | Couche d'E/S native basse latence ; ExoPlayer/AudioTrack gère déjà la sortie. À reconsidérer si la latence mesurée sur Pixel 6a s'avère insuffisante (nécessiterait un moteur natif ou un `AudioProcessor` JNI). |
| **TarsosDSP** | GPL-3.0 | Exclu | GPL ; FFT/flux/onsets/tempo déjà implémentés et testés sur musique réelle. |
| **SpeexDSP / libsamplerate** | BSD-3 / BSD-2 | Non intégrés | Rééchantillonnage fait par `SincResampler` (48 taps, SNR > 55 dB, alias < −45 dB mesurés). |
| **miniaudio / webrtc-audio-processing / Superpowered** | divers | Écartés | Hors besoin / capture micro / commercial. |

## 3. Ce que Media3 apporte réellement (et ce qu'il n'apporte pas)

- **Apporte** : décodage matériel/logiciel des formats de la plateforme (MP3, AAC, FLAC, Vorbis,
  Opus, WAV…), lecture fiable avec buffering, `MediaSession`/`MediaSessionService` conformes
  (notification, écran verrouillé, commandes média, focus audio, `becoming noisy`), `AudioSink`
  avec `AudioProcessor` custom, transitions et seek gérés.
- **N'apporte pas** : DSP, bibliothèque, file d'attente avec aléa/répétition (gérée par
  `PlaybackQueue`), analyse SMART, égalisation. `EngineParams.bypass`/`EngineCore` restent la
  seule chaîne de traitement.
- **Coût** : APK Release passé d'environ 21 Mo (v0.4) à la taille indiquée dans
  `docs/releases/v0.5.0-alpha01.md` (Media3 + décodeurs de la plateforme sont déjà dans Android ;
  le surcoût vient des classes Media3/ExoPlayer). Permission `WAKE_LOCK` ajoutée (requise par
  `setWakeMode`), aucune permission `INTERNET`.

## 4. Modèle de compatibilité audio externe (inchangé)

Le modèle A/B/C/D de `docs/OPEN_SOURCE_RESEARCH_V04.md` §4 est conservé sans modification :

| Chemin | Statut v0.5 |
|---|---|
| A — lecture interne Sonic Sphere | **Actif** : musique locale importée via SAF + générateur interne, tous deux traités par `EngineCore` |
| B — `AudioEffect` sur la session d'une app tierce | Non supporté (identifiant de session non exposé) ; aucun faux interrupteur |
| C — effet système global | Non supporté sans root / privilège / contournement |
| D — `AudioPlaybackCapture` | Copie expérimentale uniquement (consentement `MediaProjection`), jamais présentée comme un traitement en place |

Aucune promesse n'est faite sur le traitement de Musicolet ou d'une autre application.

## 5. Décisions finales v0.5

1. **Ajouter Media3 1.5.1** (`media3-exoplayer`, `media3-session`) : Apache-2.0, projet officiel
   AndroidX actif, seul moyen propre d'obtenir décodeurs + MediaSession + notification + focus
   sans réécrire un lecteur.
2. **Ne pas ajouter** `media3-ui`, `media3-ui-compose`, `media3-exoplayer-dash/hls/smoothstreaming`,
   ni aucun lecteur GPL, ni Oboe, ni bibliothèque de rééchantillonnage.
3. **Tout le DSP reste original** (`com.sonicsphere.core.*`) ; Media3 ne traite aucun échantillon.
4. Toute future dépendance devra rester MIT/Apache-2.0/BSD, justifiée et reportée dans `NOTICE`.
