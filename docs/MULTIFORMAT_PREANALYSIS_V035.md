# Préanalyse multi-format V0.35 — WAV, MP3, M4A

Chaîne unique (aucune intelligence musicale par format) :

```
WAV / MP3 / M4A → Decoder (PcmSourceV035) → PCM stéréo float normalisé (échelle d'origine, sans
normalisation de niveau) → FrameCollectorV035 (blocs, trames 250 ms) → Music Analyzer
(PcmPreanalyzerV035) → PredictiveTimelineV035 + Spatial Score SSSCORE2 → cache → Artistic Director
```

## 1. Formats et décodeurs

| Format | Codec | Décodeur application (APK) | Décodeur tests JVM (hors APK) | État vérifié |
|---|---|---|---|---|
| WAV | PCM 16 bits, PCM 24 bits, PCM 32 bits, IEEE float 32 bits ; mono/stéréo ; 8–192 kHz | `WavPcmSourceV035` (lecture RIFF streaming) | idem (même classe de production) | **décodé et analysé** sur fixtures réelles |
| MP3 | MPEG Layer III, CBR et VBR, 32/44,1/48 kHz, mono/stéréo, ID3 | `AndroidMediaPcmSourceV035` (`MediaExtractor` + `MediaCodec` `audio/mpeg`) | `JLayerMp3Source` (JLayer 1.0.1.4) | **décodé et analysé** via JLayer ; chemin MediaCodec compilé, non exécuté |
| M4A / MP4 | AAC-LC (`audio/mp4a-latm`), 44,1/48 kHz, mono/stéréo, métadonnées | `AndroidMediaPcmSourceV035` (`MediaExtractor` + `MediaCodec` `audio/mp4a-latm`, `csd-0`, `encoder-delay`/`encoder-padding`, bornage `KEY_DURATION`) | `JaadM4aSource` (JAAD 0.8.7, AAC-LC) | **décodé et analysé** via JAAD ; chemin MediaCodec compilé, non exécuté |
| M4A autre codec | ALAC (`audio/alac`), Opus, AC-3… | `UnsupportedAudioCodecV035` avec le codec nommé | rejet clair (testé sur `unsupported_alac.m4a`) | **rejet testé** (côté JVM) |
| Fichiers corrompus | MP3/M4A tronqués ou aléatoires | erreur claire, aucun score inventé | erreur claire | **testé** |

Le décodeur Android est volontairement limité à `audio/mpeg` et `audio/mp4a-latm` : un M4A
ALAC n'est pas décodé silencieusement, il produit un message explicite
(ex. « codec non pris en charge : audio/alac (ALAC) »).

## 2. PCM normalisé

- Échelle PCM d'origine : `short / 32768`, `int24 / 8388608`, `int32 / 2147483648`,
  `float` tel quel, `8 bits (v−128)/128` — **aucune normalisation de niveau**, aucun AGC,
  aucun limitateur dans le décodeur.
- Mono dupliqué sur L et R ; > 2 canaux : les deux premiers canaux sont utilisés (limite documentée).
- Sortie par blocs : `PreanalysisPipelineV035.BLOCK_FRAMES = 8192` trames (≈ 171 ms à 48 kHz).
- Le WAV est lu en streaming ; WAV 24 bits signé packé 3 octets, float 32 format 3 accepté
  (en-tête `fmt` de 18 octets avec `cbSize`).

## 3. Analyse complète et streaming

- `PcmPreanalyzerV035.FrameCollectorV035` consomme les blocs et ne conserve qu'**une trame
  de 250 ms** par hop (11 mesures : RMS, sub, bass, body, voice, high, flux, side%, corrélation,
  crest, silence). Mémoire ≈ 60–70 octets par trame, soit ~0,17 Mo pour 12 minutes, au lieu
  de ~230 Mo pour 10 min de PCM stéréo 48 kHz en Float.
- `MAX_ANALYSIS_MS = 1 800 000` (30 min) : au-delà, l'analyse s'arrête proprement à 30 min
  (limite explicite).
- `buildFromFrames(frames, n, sampleRate, trackKey)` produit la timeline et le score à partir
  des seules trames.
- Sections/rôles, transitions, événements anticipés, confiance : voir `MUSIC_INTELLIGENCE_V035.md`.
- `MAX_EVENTS = 512` (Spatial Score SSSCORE2) : les fichiers longs saturent le nombre
  d'événements (la timeline 120 s testée retourne 512 événements, pas plus).

## 4. Synchronisation

- **MP3 VBR** : la durée et les positions viennent du **nombre d'échantillons décodés**
  (`decodedFrames * 1000 / sampleRate`), jamais d'un débit moyen.
- **M4A AAC** : côté Android, le décodeur saute `encoder-delay` échantillons quand la clé est
  exposée, puis borne la sortie à `KEY_DURATION × sampleRate` (les primings/padding du
  conteneur ne décalent pas la timeline). Côté JVM (JAAD), le trimming n'est pas appliqué :
  les durées mesurées sont 30,02–30,07 s pour 30 s nominales (écart ≤ 70 ms), 120,02 s pour
  120 s — l'écart résiduel est documenté dans `LIMITS_V035.md`.
- La timeline est indexée en millisecondes depuis le début du PCM décodé ; les événements
  portent `atMs`, `durationMs`, `kind`, `value`, `confidence`, `spatialCommand`, `params`.
- En lecture locale, `EngineHub` transmet `positionMs` de Media3 à `SmartEngine` ; la timeline
  ne fait pas d'hypothèse sur le format d'origine.

## 5. Cache et invalidation

- Dossier applicatif `filesDir/preanalysis_v035` (`MultiformatPreanalysisV035.CACHE_DIR_NAME`).
- Trois fichiers par entrée : `<sha256(trackKey)>.meta`, `.score` (SSSCORE2), `.tl`
  (`SSTIMELINE 1`, checksum FNV-1a 64).
- Le `.meta` contient : empreinte du contenu, `CACHE_VERSION = v035-1`, `trackKey`, date.
- **Empreinte** (`AudioFingerprintV035`) : fichier régulier = SHA-256(taille + 128 KiB de tête
  + 128 KiB de queue) ; URI de contenu = SHA-256(taille + 128 KiB lues + trackKey). Toute
  modification du fichier change l'empreinte → l'entrée est ignorée puis remplacée.
- Générateur enregistré dans le score et la timeline : `SonicSphere 0.35.0-alpha01 preanalysis-v035` ;
  un changement de générateur ou de `CACHE_VERSION` invalide aussi l'entrée.
- Cache LRU borné à **32 entrées** (éviction des `.meta/.score/.tl` les plus anciens) ; chaque
  entrée pèse quelques dizaines de Ko au maximum (512 événements + timeline plafonnée 4096).
- `MultiformatPreanalysisV035.analyzeOrLoad(trackKey, fingerprint, cache, sourceProvider, …)`
  retourne l'entrée en cache **sans ouvrir le décodeur** (testé : le fournisseur ne doit pas
  être appelé).

## 6. Analyse en arrière-plan, annulation, erreurs

- `EngineHub` planifie l'analyse sur un thread dédié `sonic-score-preview` (jamais le thread
  audio, jamais le tick de contrôle).
- Un nouveau `scheduleScorePreanalysis` incrémente `scoreRequestId` : l'analyse précédente
  voit `cancelled() == true` au bloc suivant et lève `PreanalysisCancelledV035` (testé : arrêt
  en < 50 blocs sur un MP3 de 120 s).
- Progression 0..1 affichée (statut « pré-analyse en cours (fichier) NN % ») ; le résultat
  n'est appliqué qu'au tick suivant si la requête est toujours la requête courante.
- Erreurs : codec non pris en charge (message avec le codec), fichier illisible, score vide →
  « analyse temps réel » ; jamais de score factice.
- Hors ligne : aucun accès réseau dans le décodeur, l'analyseur ou le cache.

## 7. Résultats mesurés sur fixtures réelles (JVM, décodeurs de test)

Fichiers : `app/src/test/resources/v035/` (générés par `scripts/gen_v035_fixtures.py` avec
ffmpeg ; programme synthétique de 30 s : intro/couplet/montée/drop/calme/refrain/outro, voix
et basses centrées, accords panoramisés, percussions). Résultats complets :
`docs/measurements/v035/preanalysis_v035.csv` et `.txt`.

| Fichier | Format / codec | Fréquence | Canaux | Durée PCM | Événements | Confiance | Temps d'analyse |
|---|---|---|---|---|---|---|---|
| `mix_stereo_44100_16.wav` | WAV · PCM 16 bits | 44 100 Hz | 2 | 8,00 s | 39 | 0,37 | 29 ms |
| `mix_mono_48000_24.wav` | WAV · PCM 24 bits | 48 000 Hz | 1 | 3,68 s | 19 | 0,37 | 29 ms |
| `mix_stereo_48000_32f.wav` | WAV · IEEE float 32 bits | 48 000 Hz | 2 | 2,76 s | 10 | 0,36 | 40 ms |
| `mix_stereo_44100_cbr128_id3.mp3` | MP3 CBR 128 kbps + ID3 | 44 100 Hz | 2 | 30,07 s | 94 | 0,39 | 333 ms |
| `mix_mono_44100_vbr.mp3` | MP3 VBR (q6), sans métadonnées | 44 100 Hz | 1 | 30,07 s | 94 | 0,40 | 152 ms |
| `short_stereo_48000_cbr96.mp3` | MP3 CBR 96 kbps, court | 48 000 Hz | 2 | 6,05 s | 31 | 0,39 | 51 ms |
| `mix_stereo_48000_aaclc.m4a` | M4A · AAC-LC 128 kbps + métadonnées | 48 000 Hz | 2 | 30,04 s | 116 | 0,39 | 510 ms |
| `mix_mono_44100_aaclc.m4a` | M4A · AAC-LC 64 kbps | 44 100 Hz | 1 | 30,02 s | 133 | 0,38 | 285 ms |
| `long_120s_stereo_44100_aaclc.m4a` | M4A · AAC-LC, long | 44 100 Hz | 2 | 120,02 s | 512 (plafond) | 0,38 | 779 ms |
| `long_120s_stereo_44100_vbr.mp3` | MP3 VBR, long | 44 100 Hz | 2 | 120,06 s | 415 | 0,40 | 549 ms |

- Les trois formats produisent un **Spatial Score SSSCORE2 exploitable** (relu par
  `SpatialScoreV030.parse`) et une **timeline relue** par `TimelineCodecV035.decode` avec
  le même nombre d'événements, la même durée et le même premier événement.
- Métadonnées : `hasMetadata = true` détecté pour le MP3 ID3 et le M4A taggé ; `false` pour
  le MP3 VBR mono non taggé.
- Limites : ces mesures valident la **chaîne d'analyse commune** et les codecs de test, pas
  le chemin Android MediaCodec. La confiance du score reste faible (0,36–0,40) sur ce
  programme synthétique : elle est publiée telle quelle, sans embellissement.

## 8. Fichiers de production

- `MultiformatPreanalysisV035.kt` : `AudioSourceInfoV035`, `PcmSourceV035`,
  `UnsupportedAudioCodecV035`, `PreanalysisCancelledV035`, `PreanalysisResultV035`,
  `WavPcmSourceV035`, `PreanalysisPipelineV035`, `TimelineCodecV035`, `AudioFingerprintV035`,
  `SpatialScoreCacheV035`, `MultiformatPreanalysisV035`.
- `AndroidAudioDecoderV035.kt` : `AndroidAudioSourceV035`, `AndroidMediaPcmSourceV035`
  (MediaExtractor/MediaCodec, conversion PCM 8/16/24/32/float, mono→stéréo, retard/padding,
  métadonnées).
- `MusicIntelligenceV035.kt` : `FrameCollectorV035`, `PcmPreanalyzerV035.buildFromFrames`,
  `SpatialScoreAnalyzerV035` (streaming WAV + source commune).
- `EngineHub.kt` : planification, annulation, progression, cache, application au directeur,
  statut.
