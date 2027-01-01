# Recherche préalable — décodeurs audio pour la préanalyse V0.35

Exigence §4.1 : comparer les solutions existantes avant d'implémenter un décodeur.
Recherche documentaire effectuée avant l'écriture du décodeur (documentation officielle
Android, dépôts des bibliothèques open source). Aucun téléchargement de bibliothèque dans
l'APK : la décision est d'utiliser **Android natif** pour l'application, et des décodeurs
**de test JVM uniquement** pour exécuter la chaîne sur de vrais fichiers sans appareil.

## Solutions examinées

| Solution | Licence | Maintenance | Android / ARM64 | Taille APK ajoutée | CPU / mémoire | VBR MP3 | AAC dans M4A | Précision temporelle | Intégration |
|---|---|---|---|---|---|---|---|---|---|
| **MediaExtractor + MediaCodec** (Android natif, API 16+/21+) | API plateforme (Apache 2.0 côté AOSP) | Maintenue par Google, liée à l'OS | Oui, natif, décodage matériel/logiciel ARM64 | **0 octet** (platform) | Faible : décodage souvent accéléré matériel, sortie par blocs | Oui : MediaExtractor lit les trames et MediaCodec décode ; position par comptage d'échantillons | Oui : AAC-LC via `audio/mp4a-latm`, `csd-0` fourni par le conteneur | Bonne : `sampleTime` extracteur + comptage d'échantillons ; clés `encoder-delay`/`encoder-padding` quand exposées | Moyenne : API asynchrone en mode bloquant, usage hors thread audio |
| **FFmpeg / FFmpegKit** (libavformat, libavcodec) | LGPL 2.1+ (GPL si builds activés) | Très active ; FFmpegKit retiré fin 2024 → forks/AndroidFFmpeg | Oui (plusieurs ABI) | **~10–25 Mo par ABI** (4–8 Mo par ABI en configuration minimale) | Plus élevé ; décodage logiciel | Excellent | Excellent, tous codecs | Excellente (PTS, gapless LAME, edit lists) | Lourde : NDK, CMake, ABI, licence à respecter |
| **Media3 / ExoPlayer** (déjà dans l'app pour la lecture) | Apache 2.0 | Très active | Oui | Déjà embarqué (~1–2 Mo) | Décodage via MediaCodec | Oui (lecture) | Oui (lecture) | Oui pour la lecture | **Ne fournit pas** simplement un flux PCM décodé hors lecture temps réel ; extraire le PCM impose un `AudioProcessor`/renderer custom, fragile |
| **mpg123** (libmpg123) | LGPL 2.1 | Active | JNI à écrire | ~0,3–0,8 Mo/ABI + JNI | Bon (C) | Oui | Non (MP3 seulement) | Bonne | Ajout natif + JNI |
| **LAME/lame** | LGPL, **encodeur** | — | — | — | — | — | non | — | Non pertinent (pas un décodeur) |
| **JLayer 1.0.1.4** (`com.googlecode.soundlibs:jlayer`) | LGPL | Ancienne (stable) | Java pur | ~140 Ko (jar) | Lent (Java pur, ~10–30× temps réel) | Oui (décode réellement) | Non | Comptage d'échantillons décodés (VBR correct) ; pas de trimming LAME | Simple, API `Bitstream`/`Decoder` |
| **JAAD 0.8.7** (`de.sfuhrm:jaad`) | Domaine public | Faible (stable) | Java pur | ~600 Ko (jar) | Moyen (~10–15× temps réel) | Non | AAC-LC/HE-AAC (décode le flux ADTS/MP4) | Retards/padding MP4 non trimmés par l'API de haut niveau | Simple, API `MP4Container`/`Decoder` |

## Décision

1. **Application Android : MediaExtractor + MediaCodec uniquement** (`AndroidAudioDecoderV035.kt`).
   Zéro bibliothèque native, **zéro octet ajouté à l'APK**, ARM64 natif, licence plateforme
   sans obligation de redistribution. Le WAV (PCM 16/24/32, float 32) reste lu par le lecteur
   de flux `WavPcmSourceV035` (aucun décodeur nécessaire).
2. **FFmpeg écarté** : sa taille (plusieurs Mo par ABI), sa charge CPU et l'absence de
   bénéfice démontré par rapport à MediaCodec pour MP3 + AAC-LC en font une dépendance
   disproportionnée pour l'objectif « Android natif d'abord ».
3. **Media3 écarté pour le décodage de préanalyse** : le flux PCM n'est pas exposé par une API
   stable de Media3 ; MediaCodec sous-jacent est déjà accessible directement.
4. **JLayer + JAAD en `testImplementation` seulement** : ils servent à exécuter la chaîne
   commune sur de vrais fichiers WAV/MP3/M4A dans les tests JVM de la mission (sans appareil).
   Ils ne sont **pas** embarqués dans l'APK (vérifié : `testImplementation` uniquement,
   dépendances non incluses dans le dex de release). Leurs limites (pas de trimming AAC,
   pas de cache) sont documentées dans `LIMITS_V035.md`.

## Choix de conception du décodeur Android natif

- **WAV** : `WavPcmSourceV035` (lecture streaming par blocs, PCM 16/24/32 bits et IEEE float
  32 bits, mono dupliqué en stéréo, 8–192 kHz) — pas de changement de comportement pour WAV.
- **MP3** : `MediaExtractor` (`audio/mpeg`) → `MediaCodec.createDecoderByType("audio/mpeg")`.
  Le conteneur VBR est lu trame par trame par l'extracteur ; la position temporelle ne dépend
  jamais d'un débit moyen : le pipeline compte les échantillons PCM réellement décodés.
  Les tags ID3 sont lus par `MediaMetadataRetriever` (titre/artiste → `hasMetadata`).
- **M4A / MP4 AAC** : `MediaExtractor` sélectionne la piste `audio/mp4a-latm` (AAC-LC),
  `MediaCodec` configure avec `csd-0`. Les clés `encoder-delay` / `encoder-padding` sont lues
  dans le format de piste lorsqu'elles existent ; les échantillons de priming sont sautés et
  la sortie est bornée à la durée du conteneur (`KEY_DURATION * sampleRate`). La position
  est exacte au comptage d'échantillons.
- **Codec non pris en charge dans un M4A** (ALAC `audio/alac`, Opus, AC-3…) : le décodeur
  Android lève `UnsupportedAudioCodecV035` avec le libellé du codec (ex. « audio/alac (ALAC) ») ;
  l'interface affiche « codec non pris en charge (…) : analyse temps réel ».
- **Conversion PCM normalisée** : sortie MediaCodec (`PCM_16BIT`, `PCM_FLOAT`, `PCM_8BIT`,
  `PCM_24BIT_PACKED`, `PCM_32BIT` selon l'appareil/API) → float stéréo dans [−1, 1] à l'échelle
  PCM d'origine, **sans normalisation de niveau** : dynamique, niveaux relatifs, transitoires,
  caractéristiques stéréo et structure temporelle sont préservés. Mono dupliqué L=R.

## Limites connues et non vérifiées

- Le chemin MediaExtractor/MediaCodec **n'a pas été exécuté** (pas de Pixel 6a ni d'émulateur
  dans cet environnement). Il compile et son contrat `PcmSourceV035` est identique à celui des
  décodeurs de test.
- Les clés `encoder-delay`/`encoder-padding` ne sont pas exposées par tous les extracteurs
  Android ; quand elles manquent, le décalage résiduel est celui du conteneur (quelques
  millisecondes à ~45 ms) et la durée est bornée par `KEY_DURATION`. Ce point doit être
  vérifié sur appareil avec des M4A AAC-LC.
- Les flux DRM ou non capturables restent hors prélecture (limite Android, pas de contournement).

## Références consultées

- Android Developers — `MediaExtractor`, `MediaCodec`, `MediaFormat` (`KEY_PCM_ENCODING`,
  `KEY_DURATION`, `KEY_SAMPLE_RATE`, `KEY_CHANNEL_COUNT`) et `MediaMetadataRetriever`.
- Documentation FFmpeg (licences LGPL/GPL, formats, Android) ; annonce d'archivage de FFmpegKit.
- Dépôts JLayer (`javazoom.net/jlayer`, artefact `com.googlecode.soundlibs:jlayer`) et JAAD
  (`github.com/sfuhrm/jaad`, artefact `de.sfuhrm:jaad`).
- AndroidX Media3 — architecture ExoPlayer/MediaCodec (constat : pas de flux PCM public simple).
