# Notes de version — Sonic Sphere v0.28.0-alpha01 « AUDIBLE SPATIALIZATION BREAKTHROUGH »

**Date :** 29 décembre 2026 (UTC) · **Type :** pré-release de test · **Branche :** `v0.28.0-alpha01` · **Version :** versionCode 35, versionName `0.28.0-alpha01`.
**Statut :** **non validée à l'écoute** (aucune écoute humaine, aucun Pixel 6a / Android 16, aucun test instrumenté, aucun émulateur). « Hikaru Nara » et « I Really Want to Stay at Your House » **non testés** (indisponibles).
**Documents :** [AUDIT_V028.md](AUDIT_V028.md) · [DSP_DIAGNOSTICS_V028.md](DSP_DIAGNOSTICS_V028.md) · [SPATIAL_ENGINE_COMPARISON_V028.md](SPATIAL_ENGINE_COMPARISON_V028.md) · [SMART_ARCHITECTURE_V028.md](SMART_ARCHITECTURE_V028.md) · [DIRECTOR_V028.md](DIRECTOR_V028.md) · [CINEMATIC_V028.md](CINEMATIC_V028.md) · [DREAMSCAPE_V028.md](DREAMSCAPE_V028.md) · [VOICE_SPATIALIZATION_V028.md](VOICE_SPATIALIZATION_V028.md) · [BASS_PROCESSING_V028.md](BASS_PROCESSING_V028.md) · [AB_COMPARISONS_V028.md](AB_COMPARISONS_V028.md) · [TEST_REPORT_V028.md](TEST_REPORT_V028.md) · [PIXEL6A_VALIDATION_V028.md](PIXEL6A_VALIDATION_V028.md) · [mesures](measurements/v028/README.md) · [fiche de release](releases/v0.28.0-alpha01.md).

## Pourquoi cette version

Retour utilisateur v0.27 : spatialisation sans intensité, DIRECTOR / CINEMATIC / DREAMSCAPE quasi indistinguables, mouvements inaudibles, anciens presets beaucoup plus puissants. L'audit v0.28 a identifié dix causes mesurées ([AUDIT_V028.md](AUDIT_V028.md) §3), dont :

1. **faux crossover** : 4 biquads HP identiques (au lieu d'un LR4) → −9,4 dB sur la fondamentale voix à 196 Hz, +2,4 dB vers 300 Hz, `low = entrée − scène` culminant à 1,10 FS pour 0,88 FS d'entrée ;
2. **mix additif** avec couches wet 3–5 dB sous leur envoi → rider RMS saturé, pertes de niveau ;
3. **bascule d'égalisation** sur matériaux à basses dominantes (voix +4,3 dB sur `heavy_bass` après un premier correctif d'auto-level du wet seul) ;
4. **côté non traité** (+0,44 pt de side en DIRECTOR v0.27) ;
5. **DIRECTOR immobile** (azimut 0, ITD 0 µs) ;
6. **directeur qui se neutralisait** 40–70 % du temps sur passages calmes / batteries espacées (mesures sur le bruit de fond et la queue de réverb) ;
7. **faux vetos** du gardien (sauts de samples sur transitoires amplifiés, deltas mesurés en fin de phrase) ;
8. **peak trim qui pompait** (1,00 ↔ 0,40) parce que `low` et `rest` partagent 180–300 Hz.

Les anciens modes sont perceptibles parce qu'ils appliquent un **geste massif non compensé** : rotation du mix entier basses comprises (orbite 0,11–0,18 Hz), side +7,9 à +9,1 pt, balayage 22–23 dB, corrélation 0,43–0,49 — **au prix de −3,0 dB de niveau et −2,1 à −2,2 dB de sub** (mesuré sur 20 matériaux à 48 kHz).

## Ce qui change en v0.28

### Étages (nouveaux fichiers, v0.25–v0.27 conservés intacts)

- **`MusicSpatialStageV028`** (étape 2b d'`EngineCore`, avant le limiteur 0,97 inchangé ; stéréo en place, 0 allocation, passthrough bit-exact à l'arrêt) :
  - **LR4 180 Hz** (scène = 2 HP, bas = 2 LP, somme plate) ; split aigu HP4 1,4 kHz ; `lowOut = LP4(180) + (bassF−1)·LP2(100)` (coupure seule ≤ 1,5 dB, **jamais de boost**) ;
  - **moteurs existants pilotés** : `SpatialUnit` sur le corps/voix (azimut corps, `STEREO_KEEP` 0,84, `HRTF` 1,0, ITD ≤ 0,45 ms) et sur l'aigu > 1,4 kHz (azimut aigu) ; `ImmersiveUnit` (largeur, air, réflexions) ; `ReverbUnit` sans basses (wet = `reverbDb` + 0,9 / 2,6 / 2,9 dB) ;
  - **mix en puissance** : `wetP = orb² + larg²`, `dryG = sqrt(1 − wetP)` ; **auto-level du rest** (sec + orbite + largeur + réverb + side boost) au RMS de la scène (0,3–3,0, τ 120 ms) ;
  - **side boost** sur la couche sans basses : +2,8 / +4,2 / +4,6 dB (max 9) ;
  - **rider RMS exact** (équation quadratique, 0,65–1,45, τ 0,25 s), cible ajustée par le **peak guard lisse** sur le mix réel (0,985 FS, attaque 6 ms, relâche 220 ms, plancher 0,30), plafond dur 0,998 par bisection ;
  - **porte de programme** (deltas mesurés seulement sur `inRms > 0,10 × enveloppe 8 s`), **télémétrie `inJump`** (pas max d'entrée) pour le seuil de saut relatif.
- **`SmartSpatialDirectorV028`** :
  - **DIRECTOR** : orbite 0,46–0,60, largeur 0,36–0,42, side 2,8 dB, az corps ≤ 0,22 (voix ×0,70) / aigu ≤ 0,42, **mouvement réel** 0,060 Hz (corps + aigu déphasé), distance +0,07·ds2, élévation 0,05·ds, réverb −12,0 dB ; plafonds 0,62 / 0,46 / 0,24 / 0,46 ;
  - **CINEMATIC** : orbite 0,52–0,66, largeur 0,36–0,44, side 4,2 dB, az corps ≤ 0,80 / aigu ≤ 1,0 selon moment (BUILD → DROP → CHORUS → BREAK…), **bascule latérale** 0,068 Hz + 2ᵉ harmonique sur l'aigu, souffle 0,050 Hz, distance 0,30–0,68, élévation ≤ 0,18, réverb −15,6…−8,2 dB (moy. −9,1) ; voix ×0,55 (corps) / ×0,88 (aigu) ; plafonds 0,68 / 0,46 / 0,80 / 1,0 ;
  - **DREAMSCAPE** : orbite 0,52–0,68, largeur 0,32–0,44, side 4,6 dB, **trajectoires organiques** 0,125 Hz en ratio doré (corps `0,72·s1 + 0,28·s2`, aigu `0,58·s3 + 0,42·s2`), élévation 0,20·s3, depth journey ±24 %, réverb −11,1…−7,3 dB (moy. −8,1) ; voix ×0,55 (corps) / ×0,90 (aigu), jamais verrouillée ; plafonds 0,72 / 0,46 / 1,0 ;
  - **porte de silence** : neutre seulement après 600 ms sous −68 dBFS (au lieu de `silenceMs ≥ 1500` ou `rmsDb < −55`).
- **`AudioQualityGuardianV028`** : side souple 28 % / dur 44 % (marges 7 / 13 pt vs source), corrélation souple 0,18 / plancher 0,00 (marges 0,12 / 0,25), RMS 2,2 dB, basses 1,8 dB, corps 3,5 dB, dérive 4,0 / 6,5 dB (si |az| ≤ 0,12), TP 1,5 dBTP, saut relatif à la source `max(1,8 ; 1,5·inJump + 0,20)`, veto 450 ms, 3 drapeaux souples → neutre 450 ms, **un drapeau de largeur seul ne veto jamais**.

### Intégration

- `EngineCore.setMusicSpatialV028` / `musicSpatialTelemetryV028` / `musicSpatialV028Active` ; `SmartEngine(enableSpatialV028 = true)` ; `EngineHub` pousse la directive et les diagnostics `v028*`.
- v0.27 (`enableSpatialV027`) conservé dans le code et les tests, désactivé dans l'application ; aucun son ajouté.

### Banc A/B 48 kHz (nouveau)

- `V028AbComparisonTest` : **20 matériaux** (12 profils synthétiques + 8 extraits libres v0.21) × **11 configurations** = **220 rendus**, 48 kHz, même extrait, même fenêtre, même niveau source.
- **25 WAV PCM 48 kHz stéréo** dans `docs/measurements/v028/wav/` : 22 clips de 7,5 s (`voice_band`, `electro_dance` × 11 configurations) + 3 paires niveau égalisé de 8,0 s (DIRECTOR→CINEMATIC, DIRECTOR→DREAMSCAPE, CINEMATIC→DREAMSCAPE).
- 5 CSV : `ab_summary_v028.csv` (220 × 73), `ab_modes_v028.csv` (340), `motion_v028.csv` (9 504), `ab_intensity_v028.csv` (96), `performance_v028.csv` (220) ; `README.md` (sources, configs, niveaux, limites) ; `scripts/analysis_v028.py` (réimpression des chiffres) ; `V028BenchQcTest` (10 tests) relit et contrôle tout.
- **Deux comparaisons** : (A) niveau de sortie égalisé ; (B) intensité de traitement comparable (anciens 4D/8D à 0,40–1,00, meilleurs appariements sur le balayage).

## Résultats mesurés (20 matériaux, 48 kHz)

| Indicateur (moyenne) | v0.27 | **DIRECTOR** | **CINEMATIC** | **DREAMSCAPE** | 4D / 8D |
|---|---|---|---|---|---|
| Δ side | +0,44 / +1,42 / +1,80 pt | **+2,83 pt** | **+4,18 pt** | **+5,04 pt** | +7,87 / +9,13 pt |
| Largeur normalisée | — | +31,1 dB | +32,5 dB | +33,3 dB | +36,2 / +37,0 dB |
| Balayage L/R | 6,3 / 8,4 / 9,6 dB | 5,88 dB | 7,13 dB | 7,56 dB | 21,97 / 23,11 dB |
| ITD max corps / aigu | 0/0 · 75/205 · 196/299 µs | **85 / 177 µs** | **203 / 294 µs** | **195 / 299 µs** | orbite interne |
| ITD traversant 0 (corps / aigu) | — | 20/20 · 20/20 | 20/20 · 20/20 | 20/20 · 20/20 | — |
| ΔRMS | −1,11…+1,12 dB | −0,25 dB [−1,29 ; +0,14] | −0,29 dB [−1,35 ; +0,08] | −0,33 dB [−1,37 ; +0,04] | **−2,95 / −3,01 dB** |
| Δ sub 20–100 Hz | −0,83…+0,02 dB | −0,40 dB [−0,94 ; +0,01] | −0,40 dB [−1,06 ; +0,14] | −0,47 dB [−1,06 ; 0,00] | **−2,08 / −2,20 dB** |
| Corrélation | — | 0,68 | 0,62 | 0,59 | 0,49 / 0,43 |
| Veto moyen / max | 0,97 / 5,3 % | 0,06 / 1,10 % | 0,80 / 5,90 % | 1,37 / 11,70 % | — |
| Actif (min) | ≥ 86,9 % | 89,2 % | 89,2 % | 87,2 % | — |

- **Résidus niveau égalisé** : dir|cin **−10,69 dB** [−18,86 ; −6,27] (≤ −5,5 sur 20/20) ; dir|dre **−11,15 dB** [−21,03 ; −5,56] (20/20) ; cin|dre **−10,10 dB** [−17,87 ; −4,57] (17/20). Trames > 1 dB : 1,49 / 1,61 / 1,05 %.
- **Intensité comparable** (anciens 4D/8D à 0,40–0,60) : DIRECTOR ratio de balayage 0,62 (ΔRMS −1,39 → −0,09 ; side 1,78 → 2,29 %) ; CINEMATIC ratio 0,89 (−1,46 → −0,12 ; side 2,00 → 4,26 %) ; DREAMSCAPE ratio 1,03 (−1,39 → −0,17 ; side 1,78 → 5,35 %).
- **Sécurité** : crête ≤ −0,26 dBFS, TP estimé ≤ −0,05 dBTP (SMART), saut ≤ 1,94, corrélation SMART ≥ −0,12, aucun non-fini, aucun silence ajouté (≤ source + 3,4 ms).
- **Voix** : Δ voix −1,06…+1,43 (DIR), −1,26…+1,47 (CINE), −1,27…+1,49 dB (DREAM) ; mobile dans les 3 modes (az corps max 0,21 / 0,61 / 0,54).
- **Basses** : jamais boostées (`max_bass_req` = 0,000 sur 60 rendus SMART ; Δ sub max +0,14 dB sur `piano_solo` CINE), indépendantes de la scène, hors side/rider/réverb.
- **Performance** (VM JVM partagée, 48 kHz, blocs de 256) : 165,3 / 178,2 / 149,7 µs/bloc en moyenne (35–38× temps réel ; min 6,8× sur un pic isolé).
- **Tests** : **657 tests, 92 suites, 0 échec, 0 ignoré** (`BUILD SUCCESSFUL in 10m 31s`) dont `V028StageTest` 7/7, `V028BenchQcTest` 10/10, `V028AbComparisonTest` 1/1. Voir [TEST_REPORT_V028.md](TEST_REPORT_V028.md).

## Critères d'acceptation — état honnête

| Critère | Mesures | Statut |
|---|---|---|
| 1. Spatialisation perceptible | Δ side +2,8 / +4,2 / +5,0 pt, largeur +31–33 dB, ITD réels, mouvement traversant 0 | **Mesures oui ; écoute non faite → non validé** |
| 2. Trois modes différenciables à l'écoute | résidus −10,7 / −11,2 / −10,1 dB ; CINEMATIC > DIRECTOR sur 19/20 (az, ITD corps) et 20/20 (ITD aigu) ; **DREAMSCAPE vs CINEMATIC : amplitude proche** (balayage corps 7,74 vs 7,82 dB ; ITD corps 195 vs 203 µs), différence portée par side (+0,86 pt), aigu, élévation, réverb, trajectoire | **Partiel — non validé sans écoute** |
| 3. Capacités des anciens modes | CINE/DREAM rattrapent le balayage de 4D/8D@0,40–0,60 avec plus de side et sans perte de niveau ; DIRECTOR volontairement plus léger (ratio 0,62) ; 4D/8D pleine intensité restent plus spectaculaires (26 dB) mais perdent 3,3 dB et 2,2 dB de sub | **Oui pour CINE/DREAM ; non validé à l'écoute** |
| 4. Mobilité perceptible | spans ITD 162/342, 364/493, 330/500 µs ; azimut jusqu'à 0,21/0,42, 0,61/0,74, 0,54/0,78 | **Mesures oui ; perception non testée** |
| 5. Qualité musicale | voir sécurité, voix, basses ci-dessus | **Mesures oui ; écoute non faite** |
| 6. Preuves | 25 WAV 48 kHz PCM16 + 5 CSV + README + QC automatique ; chansons commerciales non testées | **Fourni** |

## Limites

1. **Aucune écoute humaine** : rien ne prouve que « plus de side, plus d'ITD, mouvement traversant 0 » s'entend comme une scène 3D. C'est l'hypothèse étayée par les mesures, à confirmer par l'utilisateur (protocole : [PIXEL6A_VALIDATION_V028.md](PIXEL6A_VALIDATION_V028.md)).
2. **DREAMSCAPE vs CINEMATIC** : point le plus fragile du critère 2 (écart d'amplitude faible ; 17/20 seulement sous −5,5 dB de résidu ; `orchestra_crescendo` −4,57 dB).
3. **DIRECTOR** : 5,9 dB de balayage contre 22–23 dB pour 4D/8D à pleine intensité ; peut encore paraître discret à un utilisateur habitué à 8D.
4. **Masters 0 dBFS** : peak guard → ΔRMS jusqu'à −1,37 dB (`electronic_dense`), scène un peu réduite.
5. **Vetos** : `melancholic_nocturne` DREAMSCAPE 11,7 % (22 ticks / 188), CINEMATIC 5,9 %, `voice_solo` DREAMSCAPE 4,5 %.
6. **`atmos_360`** = `IMMERSIVE_360` (non certifié Dolby) ; « Dolby Atmos » n'existe pas comme moteur distinct.
7. **Pas de HRTF mesurée, pas de séparation de sources** ; true-peak estimé (Hermite ×4) ; mesures JVM hors temps réel.
8. **Non fait** : Pixel 6a / Android 16, tests instrumentés, émulateur, UI non vue, `lintDebug` non relancé, « Hikaru Nara » et « I Really Want to Stay at Your House » non testés.
9. **Publication** : pré-release de test (pas « latest ») ; PR GitHub attendue en HTTP 403 (jeton sans `pull_requests: write`) → merge `--no-ff` sur `main` (voir [AUDIT_V028.md](AUDIT_V028.md)).

## Installer

- Télécharger `SonicSphere.apk` depuis la release `v0.28.0-alpha01` (lien et SHA-256 dans le README et la [fiche de release](releases/v0.28.0-alpha01.md)).
- Android 10–15 (minSdk 29, targetSdk 35), `arm64-v8a`, APK Release signé (v2, RSA 4096).
- `sha256sum SonicSphere.apk` doit afficher l'empreinte de la fiche de release.
