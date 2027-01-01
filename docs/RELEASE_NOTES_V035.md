# Notes de version — Sonic Sphere v0.35.0-alpha01

**Corrective Spatial Engine — Adaptive Balance, Immersion & WAV/MP3/M4A Predictive Analysis**

Pré-release de test (pas une release stable). package `com.sonicsphere`, versionCode 42,
versionName `0.35.0-alpha01`, ARM64, même clé de signature que les versions précédentes.
Aucune validation Pixel 6a / Android 16, aucune écoute humaine.

## Ce qui change

### 1. Préanalyse multi-format WAV / MP3 / M4A (priorité 1)
- Chaîne commune unique : `WAV/MP3/M4A → Decoder → PCM normalisé → Music Analyzer → Spatial
  Score → Artistic Director` (`MultiformatPreanalysisV035.kt`).
- **WAV** : `WavPcmSourceV035` (PCM 8/16/24/32, float 32, mono → stéréo, 44,1/48 kHz testés).
- **MP3** : Android `MediaExtractor + MediaCodec` (`AndroidMediaPcmSourceV035`) ; tests JVM
  réels avec **JLayer 1.0.1.4** : CBR 128k 44,1k stéréo + ID3v2, VBR mono 44,1k, court 96k 48k,
  long 120 s VBR.
- **M4A AAC-LC** : Android `MediaExtractor + MediaCodec` ; tests JVM réels avec **JAAD 0.8.7** :
  AAC-LC stéréo 48k, mono 44,1k, long 120 s. Codec non supporté (ALAC testé) → erreur claire
  nommant le codec. Délais encodeur/padding lus (`encoder-delay`/`encoder-padding`).
- Cache disque (`filesDir/preanalysis_v035`, 32 entrées LRU, empreinte SHA-256 taille +
  128 KiB tête/queue), invalidation sur changement de fichier, annulation, analyse hors thread
  audio, aucune allocation lourde dans le thread audio, aucun réseau.
- 10 fixtures analysées : durées PCM 8,00 à 120,02 s, 10 à 512 événements, confiance 0,36–0,40,
  analyse 29–779 ms (JVM). Spatial Score + timeline chargés par `SmartEngine` V035 et utilisés
  par le directeur (test `realPreanalysisScoreAndTimelineDriveTheV035Director`).

### 2. Balance stéréo adaptative (priorité 2)
- `StereoBalanceV035` : estimateur non biaisé `(out − in) − correction`, intégrateur borné
  ±6 dB, bandes < 1,4 kHz / > 1,4 kHz à énergies lissées τ 0,20 s, gate continu, correction
  basse appliquée à tout le bas (basses + reste), power-neutral, ≤ 0,60 dB/s, ±2,4 dB.
- Résultats : |biais| moyen banc balance (8 signaux doux) **0,368 dB DIRECTOR** (V0.34 0,452),
  **0,647 dB DREAMSCAPE** (V0.34 0,721), **0,516 dB CINEMATIC** (V0.34 0,278 — dégradé) ;
  télémétrie |biais lent final| A/B 0,43 / 0,58 / 0,61 dB (V0.34 1,60 / 2,10 / 2,03).
  **Résidu signal centré : −0,56 / −0,68 / −1,15 dB (V0.34 −0,34 / −0,03 / −1,32) — objectif
  ≤ 0,45 dB non atteint.** Panoramiques intentionnels préservés (+8,87 → +9,49 / +9,49 /
  +7,58 dB) ; pans durs conservés ; mouvement stéréo non aplati.

### 3. Spatialisation (priorité 3)
- `SpatialEngineV035` : air 2,4 kHz, ombre lointaine 3,2 kHz, délai décorrélant 0,30 ms,
  ITD 0,78 ms, pan 18 ms (voix 100 ms).
- `SmartSpatialDirectorV035` : deux nouveaux gestes `HELIX` (hélicoïde) et `PING_PONG`,
  caps CINE/DREAM accrus, gestes plus rapides, `seekReset()`.
- Mesuré (16 items) : pan excursion 6,88 / 7,96 / 7,64 dB (V0.34 6,68 / 8,01 / 7,77) ; side
  19,35 / 26,23 / 26,76 % (V0.34 19,22 / 25,58 / 26,50) ; gestes 5,38 / 9,25 / 7,06 par 12 s
  (V0.34 5,38 / 8,19 / 6,69) ; durée moyenne 1,65 / 0,91 / 1,19 s ; DREAM az_abs 0,432 vs
  0,454 en V0.34 (−5 %) ; élévation/side/profondeur par indices paramétriques (pas de HRTF).

### 4. Voix, basses, true peak (priorité 4)
- Voix : pan ralenti 100 ms, azimut −32 %, poids wet voix lissé 1,5 s (+2,4 dB statique),
  poids high/wide/air lissés 0,6/0,8 s ; aucun gain dynamique voix (trois AGC testés et
  écartés, voir audit). Voix p05 **−0,59 / −0,47 / −0,45 dB** (V0.34 −0,57 / −0,57 / −0,57) ;
  oscillations **126 / 171 / 172** par min (V0.34 130 / 169 / 181).
  **Variation vocale max : 2,79 / 3,55 / 3,76 dB vs V0.34 2,34 / 3,12 / 3,50 — objectif non
  atteint (+0,44 / +0,43 / +0,26 dB), documenté.**
- Basses : Δ 60–180 Hz −0,21 / −0,19 / −0,18 dB (V0.34 −0,22 / −0,21 / −0,22) ; Δ voix
  +1,03 / +1,52 / +1,62 dB.
- True peak : `TruePeakGuardV035` 4× (12 taps Blackman-sinc, 3 phases), seuil 0,95 FS,
  lookahead 128, attaque 0,6 ms, relâchement 120 ms, bande morte 0,7 %, gain commun L/R,
  latence 135 éch. (2,81 ms). Pire true peak **0,9850** (V0.34 1,0532), 0 écrêtage, crête
  0,9698 FS. Limiteur moteur : GR max moyenne 0,016 dB (V0.34 1,22–1,33 dB).

### 5. Prélecture externe (priorité 5)
- Buffer circulaire 2 MiB, profils 0 / 0,5 / 1 / 2 / 3 s (1 s recommandé), OFF bit-exact.
- `LookaheadAutoFallbackV035` connecté : underruns cumulés > 2 après warm-up → repli temps
  réel bit-exact ; réarmement automatique après 12 s de lecture ; reset sur piste/seek/route.
- Carte UI discrète « Prélecture & préanalyse » dans SMART (état, retard, anticipation,
  temps réel, progression/état préanalyse, boutons de profil) ; textes testés.
- Sources non capturables/DRM : temps réel uniquement, aucun contournement.

### 6. Performance (JVM desktop, indicatif)
- **7,4× / 7,5× / 7,4× temps réel** (V0.34 19,5 / 18,4 / 22,1×), pire item 5,2–5,7× : le
  garde true-peak 4× coûte ~2,6× de CPU. Δ tas JVM −12,3 Mo sur 192 rendus (desktop, pas
  RSS Android). Zéro allocation audio, anneau 2 MiB.

### 7. Tests
- 4 classes V0.35 (`V035CoreTest` 5, `V035MultiformatPreanalysisTest` 6, `V035BalanceTest` 1,
  `V035AbComparisonTest` 1) ; campagne A/B 192 rendus, balance 30 rendus, 10 fixtures
  préanalyse, 18 WAV comparatifs, 8 CSV. Voir `docs/TEST_REPORT_V035.md`.

## Limites (honnêtes)
- Aucune écoute, aucun Pixel 6a / Android 16, UI non vue, APK non installé.
- Décodeur Android MP3/M4A **compile mais n'est pas exécuté** ; seuls les chemins JVM
  JLayer/JAAD sont validés sur fixtures réelles.
- Objectifs non atteints : variations vocales max (+0,44/+0,43/+0,26 dB vs V0.34), biais
  centré (−0,56/−0,68/−1,15 dB), |biais| CINEMATIC (0,516 vs 0,278), DREAM az_abs (−5,0 %).
- Prélecture externe réelle (MediaProjection/AudioTrack) non testée sur appareil ; pas de
  compatibilité DRM ; pas de prédiction d'échantillons non capturés.
- Budget CPU du garde true-peak non mesuré sur appareil.
