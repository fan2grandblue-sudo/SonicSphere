# Notes de version — Sonic Sphere v0.34.0-alpha01

**PREDICTIVE SPATIAL ENGINE — ADAPTIVE BALANCE, TRUE LOOKAHEAD & IMMERSIVE MOTION**
Pré-release de test · 31 décembre 2026 · versionCode 41 · paquet `com.sonicsphere` · Android 10–15
(API 29–35), `arm64-v8a`.

## En bref

V0.34 est une évolution majeure du moteur spatial : **balance adaptative mesurée sur le signal
final** (biais moteur divisé par ~1,7 en CINEMATIC et ~1,2 en DREAMSCAPE sur le banc dédié),
**spatialisation plus large et plus variée** (side +0,6 à +2,2 pts, corrélation −0,01 à −0,04,
27 gestes dont 10 nouveaux, 3 modes plus distincts), **vraie prélecture** (préanalyse de fichiers
WAV + buffer circulaire à retard contrôlé 0,5/1/2/3 s pour les sources externes, 1,0 s
recommandé), **intelligence musicale hybride** (rôles, contenus, densité/rythme/ambiance avec
confiance et UNKNOWN), **voix p05 nettement améliorée** (−0,57 dB dans les 3 modes contre
−0,64/−0,84/−0,78 en V0.33). Code V0.34 en **nouveaux fichiers** ; V030–V033 intacts ; aucune
dépendance ajoutée ; aucune permission Internet. **Aucune écoute humaine, aucun Pixel 6a.**

## Ce qui change

### 1. Balance adaptative (`STEREO_BALANCE_V034.md`)
- `StereoBalanceV034` : 4 points de mesure (entrée, wet, sortie finale réelle, biais par bande) ;
  servo final par bande (< 1,4 kHz / > 1,4 kHz) puissance-neutre, borné **±2,4 dB**, pente
  **≤ 0,60 dB/s**, estimation τ 1,0 s, lissage τ 0,35 s, gelé hors pan calme (|az| > 0,30),
  réversible, mesuré sur la **sortie réelle** (basses + reste limité) vs l'entrée d'origine.
- Correction de deux bugs de mesure du banc : filtres d'entrée gauche/droite désormais séparés
  (un même biquad servait L et R) et filtre d'entrée identique (2e ordre) au filtre de sortie.
- Dry core : élargissement symétrique partiel (puissance 0,90 du side boost) au lieu de « aucun
  side boost » ; l'image reste large et le panoramique original est conservé.
- Résultats (8 signaux doubles, 3 modes) : |biais| moyen **0,452 / 0,278 / 0,721 dB** (v0.33
  0,493 / 0,474 / 0,836) ; erreur abs. 1 s 1,236 / 1,295 / 1,318 (v0.33 1,175 / 1,477 / 1,357) ;
  DREAM centré −1,07 → −0,88 dB ; pan doux gauche conservé (10,16 / 9,88 / 8,69 dB pour 8,87 en
  entrée) ; corrections max observées 2,30 dB.

### 2. Spatialisation et mouvements (`SPATIALIZATION_V034.md`)
- **27 gestes** (20 hérités + `RAPID_LR`, `RAPID_RL`, `SPIRAL_IN`, `SPIRAL_OUT`, `ORGANIC`,
  `CONVERGE_OPEN`, `DEPTH_PUSH`, `DEPTH_PULL`, `ELEVATE`, `DESCEND`), plafonds relevés, side boost
  jusqu'à 9,0 dB, réverbe/distance/élévation pilotées par les nouveaux gestes.
- Identités : DIRECTOR `gScale` 0,68 / `baseSide` 3,6 dB / gestes 1,79 s ; CINEMATIC 1,16 / 7,2 dB
  / 1,04 s (le plus de croisements 12,6 et de gestes distincts 6,6) ; DREAMSCAPE 1,03 / 7,0 dB /
  1,27 s (le plus large : side 26,5 %, corr 0,469 ; élévation 0,062).
- Signal final (16 items) : side **19,2 / 25,6 / 26,5 %** (v0.33 18,7 / 23,4 / 25,2) ; corrélation
  **0,616 / 0,489 / 0,469** (0,628 / 0,532 / 0,495) ; largeur +35,6 / 43,2 / 45,8 pt (35,0 / 41,5 /
  44,2) ; pan excursion 6,68 / 8,01 / 7,77 dB (v0.33 6,69 / 8,37 / 7,96 : léger recul CINE/DREAM
  dû à l'image plus diffuse, documenté) ; croisements G/D 9,4 / 12,6 / 11,5.
- Profondeur multi-indices (ITD 0,48–0,72 ms, filtre d'air, retard lointain, réverbe, shade) et
  élévation par indices pinna + tilt : **illusion partielle, pas de HRTF** — voir limites.

### 3. Prélecture réelle (`PREDICTIVE_LOOKAHEAD_V034.md`)
- **Préanalyse WAV locale** hors thread audio : `SpatialScoreAnalyzerV034` → timeline
  `PredictiveTimelineV034` + Spatial Score SSSCORE2 (rôles, transitions, montées/drops, climax,
  cues `ANTICIPATE_DROP` ~1 s avant).
- **Buffer circulaire externe** `LookaheadBufferV034` : anneau 2 MiB fixe, retard configurable
  OFF / 0,5 / 1 / 2 / 3 s (**1,0 s recommandé**), analyse des échantillons déjà capturés,
  `timeToEventMs` recalculé, OFF bit-exact, flush/seek/piste/route → temps réel puis réarm,
  repli `fallback` sans coupure, jamais d'échantillon non capturé.
- Directeur : anticipation à seuils de confiance (0,42 / 0,48), rampes d'expansion/calme,
  priorité de timeline DROP > BUILD > DENSE > CALM.
- Mesures JVM : latence réelle = D (500/1000/2000/3000 ms), 0 underrun, mémoire 2 MiB fixe.

### 4. Intelligence musicale (`MUSIC_INTELLIGENCE_V034.md`, `OPEN_SOURCE_RESEARCH_V034.md`)
- `MusicUnderstandingV034` (temps réel) : rôles avec confiance, densité/rythme/ambiance.
- `PcmPreanalyzerV034` : 11 rôles, contenus (voix, basses, percussions, synth, mélodique,
  atmosphérique, rythmique) avec confiance/`reliable`/`unknown` — `SYNTH` reste UNKNOWN.
- Recherche open source (MERT, YAMNet, CLAP, Music2Emo, EfficientAT, Essentia, Librosa,
  Open-Unmix, Demucs…) : aucun modèle ajouté (licences NC/GPL, taille/RAM incompatibles Pixel 6a,
  bénéfice non mesurable) ; piste future Open-Unmix.

### 5. Protection audio (`AUDIO_PROTECTION_V034.md`)
- Gardiens V0.33 conservés à l'identique (coordination, voix d'abord, saturation, qualité) ;
  `StageTelemetryV034` expose les mesures V0.33 + extras.
- Voix : p05 **−0,566 / −0,566 / −0,571 dB** (v0.33 −0,639 / −0,838 / −0,781 ; v0.30 −0,830 /
  −1,012 / −1,114) grâce au **gain dry lissé τ 3 s** ; wet voix/aigu jamais réduits (1,000) ;
  garde de mouvement voix ≤ 18 % (min 0,865).
- Basses : moyennes Δ sub −0,33 dB, Δ 60–180 Hz −0,22 dB ; tasseur sélectif actif 7,4 % en
  moyenne ; pires cas `compressed_mix`/`powerful_bass` documentés.
- Distorsion : THD 440 Hz 0,90 FS **−71,83 dB** ; IMD 1k+1,35k chaud **−67,58 dB** ; IMD
  80 Hz+1 kHz **−57,04 dB** (limite héritée de V0.33, V0.30 −62,95) ; 0 écrêtage ; sortie ≤ 0,970.
- Limiteur final : GR moyenne 0,389 / 0,412 / 0,416 dB (v0.30 0,471 / 0,496 / 0,487) ; GR max
  moyenne 1,22 / 1,25 / 1,33 dB (v0.30 1,61 / 1,76 / 1,80) ; pire GR max 5,33 dB.
- **Régression résiduelle** : pas vocal maximal +0,14 / +0,35 / +0,23 dB vs v0.33 ; reduction
  momentanée du limiteur de repos −7,07 dB sur `electronic_dense` CINEMATIC (v0.33 −6,09).

### 6. Performance
- Banc JVM : **19,6× / 20,0× / 21,4×** temps réel (v0.33 20,7 / 22,3 / 22,6×), pire item 11,4× ;
  tas JVM +107,8 Mo sur 192 rendus (pas la RSS Android) ; anneau 2 MiB ; zéro allocation audio.

## Validation

- 8 classes de tests V0.34 (16 tests) : `V034AbComparisonTest`, `V034BalanceTest`,
  `V034DistortionTest`, `V034LookaheadTest` (8), `V034SpatialTest`, `V034StageTest` (4), support
  `V034Chain`/`V034TestSupport` — **16/16 OK**.
- Suite complète JVM : voir [TEST_REPORT_V034.md](TEST_REPORT_V034.md).
- `scripts/analysis_v034.py` : OK (192 lignes, 0 écrêtage, crête 0,970, true-peak ≤ 1,053,
  wet voix/aigu 1,000, corrections ≤ 2,4 dB).
- Mesures : [docs/measurements/v034/README.md](measurements/v034/README.md) — 7 CSV, 54 WAV.
- APK Release signé, package `com.sonicsphere`, versionCode 41, ARM64 — **non installé ni
  écouté**.

## Limites (honnêtes)

- **Aucune écoute humaine, aucun Pixel 6a / Android 16, UI non vue** ; performances JVM non
  transposables au téléphone.
- Préanalyse fichier : **WAV PCM uniquement** ; MP3/AAC/FLAC/OGG locaux restent en temps réel.
  Prélecture externe = retard fixe de D sur échantillons déjà capturés, pas de vision du futur ;
  analyseur = détecteur de signaux, pas de reconnaissance d'instruments/sections ; seuils non
  calibrés. Profils 0,5/2/3 s et mode sans prélecture non exposés dans l'UI ; repli automatique
  sur charge CPU non branché (API seulement).
- Spatialisation : sortie stéréo 2 canaux, **pas de HRTF** ; élévation = illusion partielle ;
  profondeur approchée ; excursion de pan en dB −4,3 %/−2,4 % en CINE/DREAM malgré plus de side,
  de largeur et de croisements.
- Voix : pas vocal max en hausse ; biais DREAM centré résiduel −0,88 dB ; erreur abs. DIRECTOR
  +0,061 dB ; le panoramique est légèrement dilué par l'élargissement.
- Protecteur : reduction de repos −7,07 dB ponctuelle (`electronic_dense` CINE) ; true-peak
  estimé 1,053 sur `fast_percussion` DIRECTOR (> 1,0, comme V0.33 1,045) ; IMD 80 Hz+1 kHz −57 dB.
- Aucun modèle d'IA ajouté ; `SYNTH` UNKNOWN, `MELODIC` non fiable ; pas de séparation de sources.
- APK non installé, non lancé, non écouté ; YouTube/Musicolet non testés.

Détails : [AUDIT_V034.md](AUDIT_V034.md), [STEREO_BALANCE_V034.md](STEREO_BALANCE_V034.md),
[SPATIALIZATION_V034.md](SPATIALIZATION_V034.md), [PREDICTIVE_LOOKAHEAD_V034.md](PREDICTIVE_LOOKAHEAD_V034.md),
[MUSIC_INTELLIGENCE_V034.md](MUSIC_INTELLIGENCE_V034.md), [AUDIO_PROTECTION_V034.md](AUDIO_PROTECTION_V034.md),
[OPEN_SOURCE_RESEARCH_V034.md](OPEN_SOURCE_RESEARCH_V034.md), [AB_COMPARISONS_V034.md](AB_COMPARISONS_V034.md),
[LIMITS_V034.md](LIMITS_V034.md), [TEST_REPORT_V034.md](TEST_REPORT_V034.md),
[fiche de release](releases/v0.34.0-alpha01.md).
