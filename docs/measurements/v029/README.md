# Mesures v0.29.0-alpha01 — stabilité, Reverb Room, banc A/B, modes, gestes

**Date :** 29 décembre 2026 (UTC) · **Généré par :**
`app/src/test/java/com/sonicsphere/core/stage/V029StabilityTest.kt` (stabilité + queue de réverb.) et `V029AbComparisonTest.kt` (banc A/B, modes, gestes, performance) via
`./gradlew --no-daemon testDebugUnitTest --tests "com.sonicsphere.core.stage.V029StabilityTest" --tests "com.sonicsphere.core.stage.V029AbComparisonTest"`.
**Contrôle automatique :** `V029BenchQcTest` (4 tests, relit les 5 CSV + la timeline + le score et applique les seuils). **Aucune écoute humaine.**
**Analyse :** `python3 scripts/analysis_v029.py` réimprime tous les chiffres cités dans les documents v0.29.

## Fichiers

| Fichier | Contenu |
|---|---|
| `stability_v029.csv` | **22 lignes** (11 matériaux × v028 / v029) × 43 colonnes : écrêtage, crête, crête d'étage, ΔRMS, Δsub, Δcorps, Δvoix, p05/p95/min voix, pas max voix, oscillations voix/min, corrélation voix/basses, pas RMS max, Δ plage dynamique, GR limiteur, neutre %, trim %, veto %, coupures rév., ticks wet tenus, rév. min/max, usable %, sections, transitions, etc. |
| `tail_v029.csv` | **2 lignes** (v028, v029) : queue de réverbération après pause (0,15–0,35 / 0,5–0,85 / 1,1–1,6 / 2,5–3,0 s), coupures, ticks tenus, neutre % |
| `ab_summary_v029.csv` | **70 lignes** (10 originaux + 10 matériaux × 6 configs `v028_*`/`v029_*`) × 34 colonnes |
| `modes_v029.csv` | **70 lignes** (10 matériaux × 7 configs) : side boost moyen, Δ side, corrélation, |az| moyen/max, orbite/largeur, réverb. moyenne/plage, gestes (changements, types, durée), sections, transitions |
| `gestures_structured_track_v029.csv` | **1 690 lignes** = 3 styles × 563 ticks (36 s + pré-roll, pas 64 ms) : geste, section, transition, azimut appliqué, side, orbite, largeur, réverb. |
| `performance_v029.csv` | **6 lignes** (3 styles × 2 versions) : 148 s audio, ms réels, facteur temps réel moyen / pire matériau |
| `score_example.ssscore` | Spatial Score `SSSCORE 1` de 16 s (12 événements, checksum `615c8ed5f6c02e6`) |
| `wav/` | **23 WAV** PCM 16 bits, 48 kHz, stéréo (voir ci-dessous) |

## WAV (`wav/`, 23 fichiers)

**Avant/après v0.28 → v0.29** (12 fichiers, même source, même départ, aucun nivellement séparé) :

| Paire | Matériau | Style | Durée |
|---|---|---|---|
| `before_after_hot_bass_voice_dreamscape_{v028,v029}.wav` | sub + kick 0,999 FS + voix | DREAMSCAPE | 12 s |
| `before_after_brickwall_pop_dreamscape_{v028,v029}.wav` | master écrasé 0,999 FS | DREAMSCAPE | 12 s |
| `before_after_dynamic_pop_dreamscape_{v028,v029}.wav` | dynamique + voix | DREAMSCAPE | 16 s |
| `before_after_melancholic_nocturne_dreamscape_{v028,v029}.wav` | extrait réel (Chopin, nocturne) | DREAMSCAPE | 12 s |
| `before_after_electronic_dense_dreamscape_{v028,v029}.wav` | extrait réel (Monroeville, 0 dBFS) | DREAMSCAPE | 12 s |
| `before_after_reverb_tail_{v028,v029}.wav` | musique 3 s → pause 2 s → reprise | DREAMSCAPE | 7 s |

**Banc A/B** (11 fichiers) :

- `bench_structured_track_original.wav` + `bench_structured_track_v028_{director,cinematic,dreamscape}.wav` + `bench_structured_track_v029_{director,cinematic,dreamscape}.wav` : 12 premiers s du morceau synthétique de 36 s (7 fichiers).
- `bench_hot_bass_voice_{v028,v029}_{director,cinematic}.wav` : 4 fichiers, 12 s.

Ce sont des **rendus réels de la chaîne** (`EngineHub` → `SmartEngine` → `EngineCore` → étage `MusicSpatialStageV02x`), pas des signaux simulant un effet. Le code est celui de l'APK (symbole `MusicSpatialStageV029` vérifié dans le dex).

## Matériaux (11)

5 signaux de stress synthétiques générés à 48 kHz : `structured_track` (36 s, structure connue : intro / couplet / montée / refrain / break / reprise), `hot_bass_voice` (12 s), `brickwall_pop` (12 s), `bass_drop_voice` (12 s), `dynamic_pop` (16 s) — plus `reverb_tail` (7 s, musique → pause → reprise) pour la queue de réverb.

6 extraits réels libres du corpus v0.21 (24 kHz suréchantillonnés ×2 à 48 kHz ; crédits : `../v021/manifest.json`) : `electronic_dense` (Monroeville Music Center — A001, 12 s), `wide_stereo_electronic` (Under The Spell, 12 s), `melancholic_nocturne` (Chopin — Nocturne op. 32 n° 1, 12 s), `dynamic_orchestra` (Beethoven — Symphonie n° 5, I, 12 s), `calm_piano` (Chopin — Nocturne op. 72 n° 1, 12 s).

**Aucun morceau commercial.** « Hikaru Nara » (Goose house), « Black Sorrow », « Cyberpunk OST » ne sont pas disponibles et n'ont pas été testés.

## Chiffres clés (détail : `scripts/analysis_v029.py`)

- **Protections** (panel stabilité) : v028 → v029 : neutre max 40,0 → **0,8 %** ; veto max 57,6 → **0,0 %** ; coupures rév. 2 → **0** ; usable min — → **99,2 %** ; écrêtage 0 → 0.
- **Panneau basses lourdes (3 styles)** : pas max voix 1,69 → **1,20 dB** ; oscillations 121,7 → **55,0/min** ; Δ dynamique −0,87 → **−0,67 dB** ; voix p05 +0,20 → +0,18 dB ; Δsub −0,77 → −0,89 dB ; corrélation voix/basses −0,38 → −0,47 ; GR limiteur max 0,24 → 1,55 dB.
- **Tous matériaux** : Δ dynamique −0,63 → −0,75 dB ; GR max 0,14 → 1,52 dB (max 5,23 sur `electronic_dense`) ; trim moyen 13,7 → 19,0 % ; pas max voix 2,61 → 2,25 dB.
- **Queue de réverb.** : 0,5–0,85 s −50,0 → **−41,6 dBFS** ; 1,1–1,6 s −240 → **−54,9 dBFS** ; 2,5–3,0 s −240 → **−79,7 dBFS** ; 56 ticks de wet tenu.
- **Banc A/B v0.29** : ΔRMS −1,55…+0,09 dB ; Δsub −1,93…−0,11 dB ; voix p05 min −3,38 dB ; GR max 5,2 dB ; neutre ≤ 0,5 % ; veto 0 ; coupures 0 ; rév. −17,0…−6,6 dB ; usable ≥ 99,5 % ; crête ≤ 0,971.
- **Modes** : DIRECTOR / CINEMATIC / DREAMSCAPE : side boost 2,25 / 3,33 / 3,71 dB ; Δ side +2,59 / +4,00 / +4,62 pt ; |az| max moyen 0,148 / 0,518 / 0,658 ; réverb. moy. −14,5 / −12,5 / −10,9 dB ; gestes 4,1 / 4,8 / 3,7 changements par 12 s, durée moy. 4,5 / 3,1 / 4,4 s.
- **Performance JVM desktop** : 34,6 / 35,4 / 37,3× temps réel (v028 : 35,5 / 38,1 / 37,1×), pire matériau ≥ 22,9×.

## Limites du banc

1. **Aucune écoute humaine** : les mesures ne remplacent pas l'écoute ; les critères perceptifs ne sont pas validés.
2. 5 des 10 matériaux du banc A/B sont synthétiques ; 5 sont de vrais extraits libres à 24 kHz suréchantillonnés ; **aucune chanson commerciale**.
3. Mesures JVM hors temps réel sur VM partagée ; facteur temps réel non représentatif d'un appareil ; **aucun test Pixel 6a / Android 16**.
4. Durée 12 s (sauf `structured_track` 36 s) : un seul geste peut apparaître sur certains matériaux.
5. L'analyseur musical est heuristique : libellés approximatifs, retards de ~2 s sur certaines transitions.
6. `trim` élevé sur `calm_piano` (94 %) et `melancholic_nocturne` (78–80 %) : scène réduite, non écoutée.
7. True-peak non recalculé dans ce banc (crête échantillon ≤ 0,971) ; pas de HRTF mesurée.

Interprétation et limites détaillées : [AUDIT_V029.md](../../AUDIT_V029.md), [AUDIO_STABILITY_V029.md](../../AUDIO_STABILITY_V029.md), [AB_COMPARISONS_V029.md](../../AB_COMPARISONS_V029.md), [ARTISTIC_DIRECTION_V029.md](../../ARTISTIC_DIRECTION_V029.md).
