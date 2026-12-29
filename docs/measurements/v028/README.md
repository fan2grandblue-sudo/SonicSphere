# Mesures v0.28.0-alpha01 — banc A/B `V028AbComparisonTest`

**Date :** 29 décembre 2026 (UTC) · **Généré par :** `app/src/test/java/com/sonicsphere/core/stage/V028AbComparisonTest.kt` (JVM, **48 kHz**, blocs de 256, ticks du gardien 64 ms, pré-roll 1 s, durée rendue 12 s pour les synthétiques / 15 s pour les extraits réels) via
`./gradlew --no-daemon testDebugUnitTest --tests "com.sonicsphere.core.stage.V028AbComparisonTest"`.
**Contrôle automatique :** `V028BenchQcTest` (10 tests, relit ces 5 CSV et ces 25 WAV). **Aucune écoute humaine n'a été faite.**
**Analyse :** `python3 scripts/analysis_v028.py` réimprime tous les chiffres cités dans les documents v0.28.

## Fichiers

| Fichier | Contenu |
|---|---|
| `ab_summary_v028.csv` | **220 lignes** (20 matériaux × 11 configurations) × 73 colonnes : niveaux source/sortie, ΔRMS, Δ side, largeur, **Δ low 20–180 Hz**, **Δ sub 20–100 Hz**, Δ aigu 2,5–10 kHz, Δ voix 300–3400 Hz, Δ corps 180 Hz–1,4 kHz, Δ mid, balayages L/R (large, aigu 2,5–8 kHz, corps, bas 40–180 Hz), saut max, zero-run, ticks actif/neutre/veto, demandes max du directeur, télémétrie appliquée (orbite, largeur, azimuts, ITD, dry, side boost, trim), µs/bloc, temps réel |
| `ab_modes_v028.csv` | **340 lignes** = 20 matériaux × 17 paires : résidus brut, **égalisé en niveau**, low/mid/high, % de trames > 1 dB (dont bande voix), Δ side/largeur/corrélation/balayages/corps/bas/aigu/RMS |
| `motion_v028.csv` | **9 504 lignes** = 20 matériaux × 11 configurations × 40–50 fenêtres de 0,25 s : équilibre L/R (large, aigu 2,5–8 kHz, corps 180–1400 Hz, bas 40–180 Hz), side %, corrélation, équilibre télémétrique, ITD corps et aigu (µs) |
| `ab_intensity_v028.csv` | **96 lignes** = 4 matériaux × 2 anciens modes (4D, 8D) × 4 intensités (0,40 / 0,60 / 0,80 / 1,00) × 3 styles SMART : balayage, side, largeur, ΔRMS, corrélation, ratio de balayage, `best_match_for` |
| `performance_v028.csv` | **220 lignes** : µs/bloc, facteur temps réel, nombre de blocs (2 025 par matériau) |
| `wav/` | **25 WAV PCM 16 bits, 48 kHz, stéréo** (voir ci-dessous) |

## Configurations (11)

`original` (aucun traitement) · `3d` (`SPATIAL_3D`) · `4d` (`MOTION_4D`) · `8d` (`ORBIT_8D`) · `16d` (`MULTILAYER_16D`) · `atmos_360` (`IMMERSIVE_360` — seul moteur « Atmos » du dépôt, non certifié Dolby ; couvre « Dolby Atmos » et « 360 ») · `reverb_room` (`REVERB`) · `binaural` (`BINAURAL`) — les 7 anciens modes via le vrai `EngineCore` + `Modes.paramsFor` · `director`, `cinematic`, `dreamscape` via `SmartEngine(enableSpatialV028 = true)` → `EngineCore` → `MusicSpatialStageV028`.

## Matériaux (20)

12 profils **synthétiques** générés à 48 kHz dans le banc :

| Nom | Profil | RMS source | Crête source |
|---|---|---|---|
| `voice_solo` | Voix seule : phrases chantées centrées (196 / 233 / 175 Hz) | −9,52 dBFS | −1,11 dBFS |
| `voice_band` | Voix + accompagnement (voix dominante au centre, basse/batterie/pad large) | −18,23 | −1,11 |
| `piano_solo` | Piano seul : arpèges et accords, léger étalement stéréo | −12,71 | −1,11 |
| `guitar_solo` | Guitare seule : accords plaqués et arpèges | −8,68 | −1,11 |
| `strings_ensemble` | Cordes : accords tenus, vibrato, soufflets | −13,27 | −1,11 |
| `drums_perc` | Batterie / percussions : kick, caisse claire, charleston, toms, 120 BPM | −21,08 | −1,11 |
| `orchestra_crescendo` | Orchestre : crescendo centré vers un climax fort (timpani, cymbales) | −9,01 | −1,11 |
| `electro_dance` | Électro dansante : kick quatre temps, basse, supersaw large, arpège | −13,67 | −1,18 |
| `wide_mix` | Mix déjà très large : notes gauche/droite indépendantes, pads désaccordés, bruit stéréo | −14,29 | −1,11 |
| `centered_mix` | Mix centré : canaux gauche/droit identiques (groupe mono) | −18,55 | −1,11 |
| `heavy_bass` | Basses lourdes : sub 45–55 Hz et kick dominants sous un synthé mid discret | −11,96 | −1,11 |
| `dynamic_transitions` | Transitions dynamiques : intro calme, montée, drop fort, break | −18,89 | −1,11 |

8 **extraits réels libres** du corpus v0.21 (24 kHz suréchantillonnés ×2 à 48 kHz ; crédits et licences : `../v021/manifest.json`) :

| Nom | Source (titre / profil) | RMS source | Crête source |
|---|---|---|---|
| `calm_piano` | Chopin — Nocturne No. 19 en mi mineur, Op. 72 n° 1 (calme) | −32,03 dBFS | −16,04 dBFS |
| `melancholic_nocturne` | Chopin — Nocturne op. 32 n° 1 (mélancolique) | −21,82 | −3,07 |
| `epic_orchestra` | Beethoven — Symphonie n° 5, I. Allegro con brio (épique / orchestral) | −27,06 | −8,89 |
| `dynamic_orchestra` | Beethoven — Symphonie n° 5, I. Allegro con brio (14–26 s : dynamique) | −21,65 | −3,21 |
| `voice_choir` | Choral Compline (29 mai 2016) — chœur (avec voix) | −21,22 | −1,87 |
| `electronic_dense` | Monroeville Music Center — 01 — A001 (électronique) | −14,12 | 0,00 |
| `wide_stereo_electronic` | Under The Spell (électronique / stéréo large) | −9,54 | −0,00 |
| `wide_decay_stereo` | Under The Spell (42–54 s : fin et retrait) | −15,82 | −0,17 |

**Aucun morceau commercial.** « Hikaru Nara » (Goose house) et « I Really Want to Stay at Your House » (Rosa Walton / Hallie Coggins) **ne sont pas disponibles et n'ont pas été testés**.

## WAV (25 fichiers, `wav/`)

- **22 clips de 7,50 s** (360 000 trames, 1 440 044 octets, PCM 16 bits, 48 kHz, stéréo), extraits à partir de 2,5 s du rendu : `voice_band_<config>.wav` et `electro_dance_<config>.wav` pour les 11 configurations (`original`, `3d`, `4d`, `8d`, `16d`, `atmos_360`, `reverb_room`, `binaural`, `director`, `cinematic`, `dreamscape`). Même extrait, même départ, même niveau source ; aucune normalisation indépendante.
- **3 clips d'appariement de 8,00 s** (384 000 trames, 1 536 044 octets) : `voice_band_director_then_cinematic_level_matched.wav`, `voice_band_director_then_dreamscape_level_matched.wav`, `voice_band_cinematic_then_dreamscape_level_matched.wav` — 4 s de A (depuis 2,5 s), 10 ms de fondu, 4 s de B (depuis 2,5 s) **ramené au RMS de A** (écart mesuré 0,035 / 0,038 / 0,040 dB), 10 ms de fondu.
- Ce sont des **rendus réels du moteur** (le même étage `MusicSpatialStageV028` que l'application), pas des signaux simulant un effet.

## Niveaux de sortie (voir `ab_summary_v028.csv` pour chaque ligne)

- SMART : crête ≤ **−0,26 dBFS**, TP estimé ≤ **−0,05 dBTP**, ΔRMS −1,37…+0,14 dB (moyenne −0,25 / −0,29 / −0,33 dB).
- Anciens modes : crête ≤ −0,26 dBFS ; ΔRMS −0,20…+2,4 dB (selon mode : 4D −2,95, 8D −3,01, 16D −3,68, atmos_360 −2,85, reverb_room +0,97…).
- Source la plus chaude : `electronic_dense` (crête 0,00 dBFS, TP estimé +0,28 dBTP) ; `wide_stereo_electronic` (0,00 dBFS).

## Résultats clés (moyennes 20 matériaux ; détail dans les CSV)

| Config | Δ side (pt) | Largeur (dB) | Balayage (dB) | ΔRMS (dB) | Δ sub (dB) | Corr. | Veto | ITD max corps / aigu |
|---|---|---|---|---|---|---|---|---|
| original | 0,00 | 0 | 3,32 | 0,00 | 0,00 | 0,79 | — | — |
| 3d | −0,20 | +24,35 | 3,84 | −0,67 | −0,14 | 0,80 | — | — |
| 4d | +7,87 | +36,18 | 21,97 | −2,95 | −2,08 | 0,49 | — | — |
| 8d | +9,13 | +36,95 | 23,11 | −3,01 | −2,20 | 0,43 | — | — |
| 16d | +0,49 | +29,95 | 11,24 | −3,68 | −2,64 | 0,78 | — | — |
| atmos_360 | +2,48 | +25,49 | 4,20 | −2,85 | −2,47 | 0,69 | — | — |
| reverb_room | +2,45 | +30,41 | 5,56 | +0,97 | +0,39 | 0,69 | — | — |
| binaural | −1,93 | +22,93 | 3,86 | −1,98 | −1,49 | 0,87 | — | — |
| **director** | **+2,83** | +31,09 | 5,88 | −0,25 | −0,40 | 0,68 | 0,06 % | 85 / 177 µs |
| **cinematic** | **+4,18** | +32,51 | 7,13 | −0,29 | −0,40 | 0,62 | 0,80 % | 203 / 294 µs |
| **dreamscape** | **+5,04** | +33,25 | 7,56 | −0,33 | −0,47 | 0,59 | 1,37 % | 195 / 299 µs |

- Résidus niveau égalisé : dir|cin **−10,69 dB**, dir|dre **−11,15 dB**, cin|dre **−10,10 dB** ; trames > 1 dB : 1,49 / 1,61 / 1,05 %.
- Comparaison B (4D/8D à 0,40–0,60, meilleurs appariements) : DIRECTOR ratio de balayage 0,62 (ΔRMS −1,39 → −0,09), CINEMATIC 0,89 (−1,46 → −0,12), DREAMSCAPE 1,03 (−1,39 → −0,17).
- Performance (VM JVM, 48 kHz) : DIRECTOR 165,3 µs/bloc, CINEMATIC 178,2, DREAMSCAPE 149,7 en moyenne ; ≥ 6,8× temps réel (min), ~38× en moyenne.
- Gardien : veto moyen 0,06 / 0,80 / 1,37 %, max 1,10 / 5,90 / 11,70 % (`melancholic_nocturne` DREAMSCAPE) ; actif ≥ 87,2 %.

## Limites du banc

1. **Aucune écoute humaine** : les mesures ne prouvent pas la perception (critères 1, 2, 4, 5 « à l'écoute » non validés).
2. 12 des 20 matériaux sont **synthétiques** (profilés pour couvrir la demande : voix, piano, guitare, cordes, percussions, orchestre, électro, large, centré, basses, transitions) ; 8 sont de vrais extraits libres à 24 kHz suréchantillonnés.
3. **Pas de chansons commerciales** : « Hikaru Nara » et « I Really Want to Stay at Your House » non testées.
4. `atmos_360` n'est pas Dolby Atmos (seul `IMMERSIVE_360` existe, non certifié).
5. Mesures JVM hors temps réel sur VM partagée ; true-peak estimé (Hermite ×4) ; pas de HRTF mesurée ; les ITD des anciens 4D/8D ne sont pas exposés (`motion_v028.csv` : 0 pour ces configs).
6. Les rendus sont produits par le code de l'étage compilé pour la JVM (le même que celui embarqué dans l'APK, vérifié par le symbole `MusicSpatialStageV028` dans le dex) ; aucun rendu sur appareil.

Interprétation, protocole d'écoute et limites détaillées : [AB_COMPARISONS_V028.md](../../AB_COMPARISONS_V028.md), [AUDIT_V028.md](../../AUDIT_V028.md).
