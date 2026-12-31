# Notes de version — Sonic Sphere v0.33.0-alpha01

**ADAPTIVE STEREO BALANCE, TRUE SPATIAL IMMERSION & AUDIO FIDELITY**
Pré-release de test · 31 décembre 2026 · versionCode 40 · paquet `com.sonicsphere` · Android 10–15 (API 29–35), `arm64-v8a`.

## En bref

La v0.33 corrige le focus artificiel gauche/droite, renforce nettement la spatialisation mesurée
dans le signal final (+30 à +36 % d'excursion de pan, +15 à +24 % de vitesse, +2 à +4 pt de side),
restaure la voix **au-dessus de V0.30 et de V0.32** en p05 (−0,64/−0,84/−0,78 dB), remplace le
protecteur de crêtes V0.32 (dent de scie) par un limiteur look-ahead lisse, allège le limiteur
final par rapport à V0.30 et préserve les basses. Code V0.33 en nouveaux fichiers uniquement ;
V030/V031/V032 intacts ; aucune dépendance ajoutée. **Aucune écoute humaine, aucun Pixel 6a.**

## Ce qui change

### 1. Balance stéréo adaptative (`STEREO_BALANCE_V033.md`)
- `StereoBalanceV033` : estimation lente de la balance **du wet seul** (après side boost), mise à
  jour seulement quand le pan est calme (|az| < 0,30 ; τ 2,0 s ; estimation τ 1,2 s ; correction
  τ 0,5 s ; slew ≤ 0,80 dB/s ; borné **±2,0 dB** ; gains power-neutral `10^(±corr/40)` ;
  réversible, revenu à 0 sans wet).
- Soustraction du biais d'azimut à la source (moyenne lente τ 2,0 s, ±0,60) : les gestes partiels
  ne laissent plus de côté préféré ; les gestes complets à moyenne nulle ne sont pas touchés.
- Résultats : |biais| moyen (8 signaux hors pans durs) **0,596 dB** (V0.32 0,629, V0.30 0,696) ;
  pan doux gauche 10,5/10,2/9,0 dB (entrée 8,87) ; mouvement original corr. 0,97–0,99 ; phase
  corr. −0,14/−0,16/−0,23, side 57–61 % ; DREAMSCAPE centré biais résiduel 1,50 dB (limite).

### 2. Spatialisation (`SPATIALIZATION_V033.md`, `MODES_V033.md`)
- Wet capé 0,40, dry core `sqrt(1 − wetEff + 0,10)` (0,84–1,00), side boost dry+wet, slew azimut
  0,42/tick, gestes 20 kinds à moyenne nulle, `gScale` 0,66/1,02/0,97, `baseSide` 3,2/5,8/6,0 dB,
  side des gestes ×1,3, réduction voix 0,94–0,96 (au lieu de 0,82).
- Signal final (16 items) V0.32 → V0.33 : pan excursion 5,01→6,69 / 6,13→8,37 / 6,12→7,96 dB ;
  vitesse 43,4→49,9 / 41,0→51,0 / 41,1→48,4 dB/s ; side 16,6→18,7 / 20,4→23,4 / 21,6→25,2 % ;
  corrélation 0,669→0,627 / 0,591→0,532 / 0,568→0,495 ; `az_abs` 0,08→0,19 / 0,17→0,45 /
  0,16→0,46.
- Tests d'étage : orbite circulaire 8,21 dB / 37,6 dB/s / 10 croisements ; convergence corr. 0,714,
  excursion side 72,8 pt ; profondeur aigu −0,36 dB, sub |Δ| 0,21 dB ; élévation +0,14 dB
  (profondeur/élévation **simulées**, pas de HRTF mesurée).

### 3. Voix et basses (`VOICE_BASS_V033.md`)
- Protection vocale **statique** : `midWetScale = 1`, trims wet voix et aigu jamais réduits
  (1,000 sur 192 rendus), dry core présent, profil binaural d'origine restauré, diffuseur allpass
  retiré.
- Voix p05 V0.33 **−0,639 / −0,838 / −0,781 dB** (V0.30 −0,830 / −1,012 / −1,114 ; V0.32 −1,011 /
  −1,115 / −1,096) : **+0,17 à +0,33 dB vs V0.30, +0,28 à +0,37 dB vs V0.32**.
- Pas vocal max 2,20 / 2,77 / 3,27 dB (V0.32 1,86 / 2,74 / 3,11 ; V0.30 1,82 / 2,42 / 2,77) —
  écart résiduel assumé.
- Basses : Δ sub −0,38 / −0,40 / −0,43 dB ; Δ 60–180 Hz **−0,34 / −0,37 / −0,36 dB** (V0.32
  −0,47 / −0,53 / −0,52 ; V0.30 −0,52 / −0,57 / −0,58) ; tasseur sélectif actif 7,4 % (0,88/0,84,
  crête > 2,40, relâche 20 ms).

### 4. Protecteur et distorsion (`PROTECTOR_V033.md`)
- Trim lent du reste 0,90 FS (plancher 0,55) puis **limiteur look-ahead** 0,92 FS : 64 échantillons
  d'avance, min glissant 65, attaque one-pole 0,5 ms, relâche **120 ms**, gain stéréo partagé,
  plancher 0,35, **porte de crête** (crête > 1,65 × RMS lente τ 0,25 s, ou > 1,00 FS) : 97,6–98,5 %
  des blocs skippés, actif 22,2 / 25,8 / 25,8 % des blocs.
- Distorsion (étage seul) : THD 440 Hz 0,90/0,98 FS **−71,8/−71,4 dB** (V0.32 −54,9/−54,9) ; IMD
  1,00+1,35 kHz chaud **−67,6 dB** (V0.32 −45,1) ; pire IMD −57,0 dB (V0.32 −45,1 ; V0.30 −63,0
  sur la paire 80 Hz+1 kHz : −57,0 vs −64,3 en V0.32, limite documentée).
- Limiteur final : GR moyenne 0,38/0,40/0,41 dB (V0.30 0,47/0,50/0,49 ; V0.32 0,31/0,33/0,33),
  GR max moyenne 1,14/1,14/1,22 dB (V0.30 1,60/1,76/1,80), pire GR max 5,40 dB (V0.30 6,42 ;
  V0.32 4,89, `compressed_mix`). True-peak estimé pire 1,0453 (V0.32 1,0493 ; V0.30 1,0718),
  0 écrêtage, sortie ≤ 0,970 FS.

### 5. Intelligence musicale et modes
- `MusicAnalysisEngineV030` conservé, 100 % de ticks exploitables ; Spatial Score pré-analysé
  suivi par V033 (test dédié).
- 20 gestes ; DIRECTOR retenu (az_abs 0,19, side 18,7 %, 1,68 s/geste) ; CINEMATIC ample et rapide
  (pan 8,37 dB, 51,0 dB/s, 1,15 s/geste) ; DREAMSCAPE organique et large (largeur 44,2 pt, side
  25,2 %, corr. 0,495, 1,44 s/geste).

### 6. Performance
- Banc JVM : **35,5 / 36,8 / 38,7× temps réel** (V0.32 37,6 / 35,3 / 37,5), pire item 21,9× ;
  zéro allocation sur le thread audio ; latence d'étage 64 échantillons (1,33 ms).

## Validation

- 5 nouvelles classes de tests V033 (12 tests) : `V033AbComparisonTest`, `V033StageTest` (6),
  `V033DistortionTest`, `V033BalanceTest`, `V033SpatialTest` (3). Suite complète : voir
  [TEST_REPORT_V033.md](TEST_REPORT_V033.md) et la fiche de release.
- `scripts/analysis_v033.py` : OK, 192 lignes, 0 écrêtage, crête ≤ 0,971, true-peak ≤ 1,05, garde-fous
  bornés, voix restaurée.
- Mesures : [docs/measurements/v033/README.md](measurements/v033/README.md) — 8 CSV, 36 WAV.

## Limites (honnêtes)

- **Aucune écoute humaine, aucun Pixel 6a / Android 16, UI non vue, lint non relancé.**
- Pas vocal max au-dessus de V0.32 (+0,34/+0,03/+0,17 dB) et de V0.30 (+0,38/+0,35/+0,50).
- 4 matériaux restent sous V0.30 en p05 CINEMATIC (`compressed_mix` −1,12, `electronic_dense`
  −0,57, `sudden_transitions` −0,42, `voice_only` −0,20 dB).
- DREAMSCAPE centré : |biais| 1,50 dB (V0.32 1,47).
- IMD 80 Hz + 1 kHz : −57,0 dB (V0.32 −64,3) ; pire cas `compressed_mix` : crête pré-limiteur
  1,805 FS, GR max 5,40 dB, GR moyenne 3,50 dB (V0.32 1,702 / 4,89 / 3,27) ; true-peak estimé
  1,0453 > 1,0 sur `compressed_mix`.
- Profondeur/élévation simulées, pas de HRTF mesurée, pas de séparation de sources.
- 36 WAV pour 6 items seulement ; performances JVM desktop non transposables au Pixel 6a.

Détails : [AUDIT_V033.md](AUDIT_V033.md), [STEREO_BALANCE_V033.md](STEREO_BALANCE_V033.md),
[SPATIALIZATION_V033.md](SPATIALIZATION_V033.md), [MODES_V033.md](MODES_V033.md),
[PROTECTOR_V033.md](PROTECTOR_V033.md), [VOICE_BASS_V033.md](VOICE_BASS_V033.md),
[OPEN_SOURCE_AUDIO_V033.md](OPEN_SOURCE_AUDIO_V033.md), [AB_COMPARISONS_V033.md](AB_COMPARISONS_V033.md),
[PERFORMANCE_V033.md](PERFORMANCE_V033.md), [LIMITS_V033.md](LIMITS_V033.md),
[TEST_REPORT_V033.md](TEST_REPORT_V033.md).
