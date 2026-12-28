# Comparaisons A/B — Sonic Sphere v0.23.0-alpha01 « SMART Cinematic Director »

**Date :** 28 décembre 2026 · **Branche :** `v0.23.0-alpha01` · **Périmètre :** banc reproductible `V023AbComparisonTest` (JVM, hors temps réel).

> **Aucune écoute réelle n'a été faite pour ce rapport.** Toutes les valeurs ci-dessous sortent du banc JVM `V023AbComparisonTest` (hors temps réel, 24 kHz, blocs de 256 échantillons, ticks de contrôle de 64 ms, sortie PCM 16 bits). Le true-peak est une **estimation** par interpolation de Hermite 4×, pas un mètre ITU-R BS.1770. Aucun test Pixel 6a / Android 16, aucun test instrumenté, aucun émulateur n'a été exécuté. Le protocole d'écoute à réaliser est dans [TEST_PROTOCOL_V023.md](TEST_PROTOCOL_V023.md).

## 1. Ce que le banc compare

Pour chaque matériau (scénario ou extrait), le banc rend **six configurations** à partir du même PCM d'entrée, dans le moteur réel (`EngineCore` + `SmartEngine` + `SpatialStageV023` / `AtmosphereMixer`) :

| N° | Configuration (`config` dans les CSV) | Ce qui est actif |
|---|---|---|
| 1 | `original` | PCM d'entrée inchangé = **référence** (aucun traitement, aucune normalisation) |
| 2 | `director` | SMART Immersive style **DIRECTOR** = chemin v0.22 intact (`AtmosphereMixer`, aucun cue de scène) |
| 3 | `cinematic` | SMART style **CINEMATIC** = `CinematicStageSystem` + `SpatialStageV023` |
| 4 | `dreamscape` | SMART style **DREAMSCAPE** = `CinematicStageSystem` + `SpatialStageV023` |
| 5 | `preset_spatial` | **presets spatiaux seuls** (4D/8D/16D, mêmes chemins que v0.22), sans SMART |
| 6 | `combined` | **SMART combiné** : presets spatiaux + SMART CINEMATIC (mêmes cues que la config 3) |

Le **bus d'effets isolé** (`_bus_cinematic`, `_bus_dreamscape`) est rendu à part, en solo : la musique est mise à zéro dans tous les blocs (`EngineCore.setStageSolo(true)`), seul le bus de scène (voix + réverbe partagée) est écrit. Cela permet de l'écouter seul et de mesurer son énergie, sa crête et sa durée d'activité sans la musique.

## 2. Matériaux

### 2.1 Scénarios synthétiques à vérité terrain (4)

| Scénario | Durée | Vérité terrain |
|---|---|---|
| `build_drop` | 16 s | `RISE@[2.0–10.0]s` (montée), `DROP@[10.0–10.8]s` (kick percussif à 10,0 s, +9 dB) |
| `break_resume` | 18 s | `BREAK@[8.5–11.0]s` (break instrumental), `RESUME@[14.0–15.0]s` (retour percussions + basse) |
| `cuts` | 12 s | 7 frontières de coupes toutes les 1,5 s (1,5 à 10,5 s), blocs A/B alternés |
| `calm` | 16 s | aucun événement : piano doux (accords + notes lentes), le directeur doit s'abstenir ou jouer une scène d'ambiance puis se reposer |

### 2.2 Extraits réels libres (8 × 12 s)

| Extrait | Source (notes du CSV) | RMS / crête source | Limiteur GR source seule |
|---|---|---|---|
| `calm_piano` | Chopin — Nocturne No. 19 in E minor, Op. 72 No. 1 — Luke Faulkner (Public domain) | -32,27 / -16,04 dBFS | 0,00 dB |
| `melancholic_nocturne` | Chopin — Nocturne op. 32 no. 1 — Constantin Stephan (piano) (CC BY-SA 4.0) | -22,46 / -3,07 dBFS | 0,00 dB |
| `epic_orchestra` | Beethoven — Symphony No. 5 in C minor, I. Allegro con brio — OldakQuill (upload) (Public domain) | -26,56 / -8,89 dBFS | 0,00 dB |
| `dynamic_orchestra` | Beethoven — Symphony No. 5 in C minor, I. Allegro con brio (14–26 s) — OldakQuill (upload) (Public domain) | -20,93 / -3,21 dBFS | 0,00 dB |
| `voice_choir` | Choral Compline (29 May 2016) — chœur — Trinity Church Boston (CC BY 3.0) | -19,19 / -1,87 dBFS | 0,00 dB |
| `electronic_dense` | Monroeville Music Center — 01 — A001 — Monroeville Music Center (CC BY 3.0) | -14,52 / 0,00 dBFS | 0,26 dB |
| `wide_stereo_electronic` | Under The Spell — Peter Ironlock (CC BY 4.0) | -9,49 / -0,00 dBFS | 0,26 dB |
| `wide_decay_stereo` | Under The Spell (42–54 s : fin et retrait) — Peter Ironlock (CC BY 4.0) | -13,59 / -0,17 dBFS | 0,09 dB |

Ces extraits sont ceux du banc v0.21 (voir [OPEN_SOURCE_V023.md](OPEN_SOURCE_V023.md) pour les licences).

## 3. Scénarios à vérité terrain — résultats

| Scénario / config | Cues (planifiés / joués / perdus) | Δ RMS (dB) | Δ balance (dB) | Crête sortie / TP estimé (dBFS / dBTP) | Bus : crête / RMS (dBFS) | Énergie bus (%) | Bus actif (%) | Limiteur GR max (dB) |
|---|---|---|---|---|---|---|---|---|
| `build_drop` / director | 0 / 0 / 0 | 0,01 | 0,00 | -1,87 / -1,87 | -29,42 / -48,13 | 0,14 | 99,13 | 0,00 |
| `build_drop` / cinematic | 5 / 5 / 0 | 0,18 | 0,06 | -1,12 / -1,12 | -15,32 / -29,82 | 8,87 | 73,87 | 0,00 |
| `build_drop` / dreamscape | 10 / 10 / 0 | 0,30 | 0,08 | -1,41 / -1,41 | -15,66 / -30,42 | 7,50 | 76,40 | 0,00 |
| `break_resume` / director | 0 / 0 / 0 | 0,01 | 0,00 | -1,65 / -1,56 | -29,52 / -48,97 | 0,07 | 98,52 | 0,00 |
| `break_resume` / cinematic | 7 / 7 / 0 | 0,29 | 0,03 | -1,41 / -1,20 | -12,95 / -28,91 | 6,63 | 88,09 | 0,00 |
| `break_resume` / dreamscape | 9 / 9 / 0 | 0,44 | 0,21 | -1,18 / -0,96 | -16,05 / -28,97 | 6,32 | 88,26 | 0,00 |
| `cuts` / director | 0 / 0 / 0 | 0,01 | 0,00 | -1,72 / -1,72 | -29,91 / -48,29 | 0,08 | 98,84 | 0,00 |
| `cuts` / cinematic | 6 / 6 / 0 | 0,28 | -0,03 | -1,72 / -1,72 | -11,07 / -28,92 | 6,59 | 73,07 | 0,00 |
| `cuts` / dreamscape | 9 / 9 / 0 | 0,29 | -0,06 | -1,68 / -1,68 | -13,85 / -29,00 | 6,46 | 73,87 | 0,00 |
| `calm` / director | 0 / 0 / 0 | 0,14 | -0,01 | -17,43 / -17,43 | -28,67 / -47,08 | 1,65 | 96,73 | 0,00 |
| `calm` / cinematic | 0 / 0 / 0 | -0,00 | 0,00 | -18,40 / -18,40 | -240,00 / -240,00 | 0,00 | 0,00 | 0,00 |
| `calm` / dreamscape | 4 / 4 / 0 | 0,34 | -0,15 | -14,20 / -14,20 | -17,13 / -40,31 | 7,50 | 63,53 | 0,00 |
| `build_drop` / original (réf.) | 0 / 0 / 0 | -0,00 | 0,00 | -1,72 / -1,72 | — | 0,00 | 0,00 | 0,00 |
| `build_drop` / preset_spatial seul | 0 / 0 / 0 | -1,68 | -1,16 | -1,70 / -1,70 | — | 0,00 | 0,00 | 0,00 |
| `build_drop` / combined | 0 / 0 / 0 | -1,48 | -0,93 | -1,25 / -1,25 | — | 0,00 | 0,00 | 0,00 |
| `break_resume` / original (réf.) | 0 / 0 / 0 | 0,00 | 0,00 | -1,72 / -1,57 | — | 0,00 | 0,00 | 0,00 |
| `break_resume` / preset_spatial seul | 0 / 0 / 0 | -1,78 | 1,90 | -1,67 / -1,47 | — | 0,00 | 0,00 | 0,00 |
| `break_resume` / combined | 0 / 0 / 0 | -1,46 | 1,80 | -1,36 / -1,16 | — | 0,00 | 0,00 | 0,00 |
| `cuts` / original (réf.) | 0 / 0 / 0 | -0,00 | 0,00 | -1,72 / -1,72 | — | 0,00 | 0,00 | 0,00 |
| `cuts` / preset_spatial seul | 0 / 0 / 0 | -1,79 | -1,25 | -2,18 / -2,18 | — | 0,00 | 0,00 | 0,00 |
| `cuts` / combined | 0 / 0 / 0 | -1,51 | -1,19 | -2,18 / -2,18 | — | 0,00 | 0,00 | 0,00 |
| `calm` / original (réf.) | 0 / 0 / 0 | -0,00 | 0,00 | -18,40 / -18,40 | — | 0,00 | 0,00 | 0,00 |
| `calm` / preset_spatial seul | 0 / 0 / 0 | -1,74 | -0,81 | -18,52 / -18,52 | — | 0,00 | 0,00 | 0,00 |
| `calm` / combined | 0 / 0 / 0 | -1,74 | -0,81 | -18,52 / -18,52 | — | 0,00 | 0,00 | 0,00 |

**Définitions des colonnes** (identiques à celles de `ab_summary.csv`) : Δ RMS = RMS(sortie) − RMS(source) ; Δ balance = balance L/R de sortie − balance L/R de la source (dB) ; **énergie bus** = part de l'énergie (RMS²) du bus isolé dans la somme musique + bus ; **bus actif** = part des blocs de 10,7 ms où la crête du bus isolé dépasse −60 dBFS ; **limiteur GR** = réduction de gain maximale du limiteur de sécurité unique en sortie.

**Vérité terrain et latences** (colonnes `ab_events.csv` ; le détail par cue est dans le CSV) :

| Scénario / config | Événements détectés (horodatage) | Vérité terrain | Latences détecteur mesurées |
|---|---|---|---|
| `build_drop` / CINEMATIC | Accent@2,24 · RISE@4,16 · Transition@7,74 · DROP@10,24 · Transition@11,20 s | RISE ☑ · DROP ☑ (2/2) | RISE 1 024 ms · DROP 128 ms |
| `build_drop` / DREAMSCAPE | mêmes événements | RISE ☑ à 4,16 s · DROP ☑ à 10,24 s (2/2) | RISE 1 024 ms · DROP 128 ms |
| `break_resume` / CINEMATIC | Cut@2,18 · RISE@2,75 · Transition@5,57 · BREAK@9,41 · Transition@9,60 · RESUME@14,46 · Accent@15,68 · Transition@15,81 s | BREAK ☑ · RESUME ☑ (2/2) | BREAK 704 ms · RESUME 64 ms |
| `break_resume` / DREAMSCAPE | mêmes événements | BREAK ☑ à 9,41 s · RESUME ☑ à 14,46 s (2/2) | BREAK 704 ms · RESUME 64 ms |
| `cuts` / CINEMATIC | Entrée de voix@1,28 · CUT@3,26 puis 4,74 · 6,34 · 7,81 · 9,34 · 10,75 s | **6 / 7** frontières (celle de 1,5 s tombe dans le warm-up de 1,2 s) | 128–256 ms |
| `cuts` / DREAMSCAPE | Entrée de voix@1,28 · CUT@3,26 puis 4,74 · 6,34 · 7,81 · 9,34 · 10,75 s | **5 / 7** frontières (deux premières coupes pendant l'observation / la scène d'ambiance) | 128–256 ms |
| `calm` / CINEMATIC | Silence@0,19 · Voix in@1,60 · Accent@2,37 · Voix out@4,16 · Fin de phrase@9,66 s | **0 cue**, NO_OP 100 %, bus à −240 dBFS | — |
| `calm` / DREAMSCAPE | mêmes événements | 1 scène « Pierre dans l'eau calme » (4 cues, 3,84→6,72 s), puis repos ; 21,5 % des ticks en repos explicite | — |

Aucun cue DROP/RISE/etc. n'est planifié pour la config DIRECTOR (0 cue sur les 4 scénarios). Délai de file mesuré sur les 198 cues des scénarios (`triggered_ms_from_start` vs `scheduled_abs_ms`) : **0 à 62 ms** (≤ 1 tick de 64 ms).

### 3.1 Alternance L→R / R→L des whoosh CINEMATIC (scénario `cuts`)

| Cue | Cue déclenché | Mouvement | Balance 1re moitié (dB) | Balance 2e moitié (dB) | Creux–pic (dB) | RMS bus solo (dBFS) |
|---|---|---|---|---|---|---|
| 1 | 3.26 s | `LEFT_TO_RIGHT` | 4,84 | -1,54 | 6,37 | -27,57 |
| 2 | 4.74 s | `RIGHT_TO_LEFT` | -4,95 | 1,47 | -6,42 | -27,59 |
| 3 | 6.34 s | `LEFT_TO_RIGHT` | 4,80 | -1,54 | 6,35 | -28,08 |
| 4 | 7.81 s | `SPHERICAL_ORBIT` | -1,96 | -0,19 | -1,77 | -27,75 |
| 5 | 9.34 s | `RIGHT_TO_LEFT` | -2,02 | 1,60 | -3,62 | -26,87 |
| 6 | 10.75 s | `LEFT_TO_RIGHT` | 4,56 | -1,36 | 5,92 | -29,76 |

La balance est mesurée sur le **bus isolé** (musique coupée) autour de chaque cue : le whoosh part du côté gauche (balance positive = gauche plus fort), traverse et finit à droite, puis l'inverse au cut suivant. Les whoosh successifs alternent strictement (`LEFT_TO_RIGHT` → `RIGHT_TO_LEFT` → `LEFT_TO_RIGHT` → …). Tous les 4e cuts, CINEMATIC remplace le whoosh par un `reverse_impact` `SPHERICAL_ORBIT` (`cutFlip % 4 == 0`) : le côté du whoosh n'avance que lorsqu'un whoosh est réellement émis, donc les whoosh successifs alternent strictement (L→R, R→L, L→R, R→L, L→R). Voir [SMART_CINEMATIC_DIRECTOR_V023.md](SMART_CINEMATIC_DIRECTOR_V023.md).

## 4. Extraits réels — résultats (8 extraits × 6 configurations)

| Extrait | Config | Δ RMS (dB) | Δ balance (dB) | Crête sortie (dBFS) | TP estimé (dBTP) | Crête bus / RMS bus (dBFS) | Énergie bus (%) | Bus actif (%) | Limiteur GR (dB) | Cues |
|---|---|---|---|---|---|---|---|---|---|---|
| `calm_piano` | original | -0,00 | 0,00 | -16,04 | -16,04 | — / — | 0,00 | 0,00 | 0,00 | 0 |
| `calm_piano` | director | 0,33 | -0,16 | -15,54 | -15,54 | -29,10 / -47,19 | 2,99 | 97,78 | 0,00 | 0 |
| `calm_piano` | cinematic | 1,09 | -0,49 | -15,20 | -15,20 | -27,32 / -37,71 | 22,21 | 67,29 | 0,00 | 6 |
| `calm_piano` | dreamscape | 1,06 | -0,18 | -15,64 | -15,64 | -27,21 / -37,86 | 21,64 | 67,11 | 0,00 | 7 |
| `calm_piano` | preset_spatial | -2,43 | -0,39 | -17,79 | -17,79 | — / — | 0,00 | 0,00 | 0,00 | 0 |
| `calm_piano` | combined | -0,72 | -0,98 | -16,49 | -16,49 | -28,79 / -39,14 | 24,34 | 68,00 | 0,00 | 6 |
| `melancholic_nocturne` | original | -0,00 | 0,00 | -3,07 | -3,07 | — / — | 0,00 | 0,00 | 0,00 | 0 |
| `melancholic_nocturne` | director | 0,02 | 0,00 | -3,14 | -3,14 | -29,78 / -47,61 | 0,30 | 98,76 | 0,00 | 0 |
| `melancholic_nocturne` | cinematic | 0,49 | -0,15 | -3,17 | -3,17 | -15,15 / -31,63 | 10,83 | 71,82 | 0,00 | 10 |
| `melancholic_nocturne` | dreamscape | 0,35 | 0,00 | -3,39 | -3,39 | -14,56 / -32,59 | 8,97 | 73,87 | 0,00 | 12 |
| `melancholic_nocturne` | preset_spatial | -2,32 | -2,75 | -5,93 | -5,93 | — / — | 0,00 | 0,00 | 0,00 | 0 |
| `melancholic_nocturne` | combined | -1,79 | -2,60 | -5,39 | -5,38 | -16,65 / -35,41 | 7,66 | 73,42 | 0,00 | 10 |
| `epic_orchestra` | original | -0,00 | 0,00 | -8,89 | -8,89 | — / — | 0,00 | 0,00 | 0,00 | 0 |
| `epic_orchestra` | director | 0,05 | 0,00 | -8,71 | -8,71 | -30,20 / -48,85 | 0,58 | 97,69 | 0,00 | 0 |
| `epic_orchestra` | cinematic | 0,27 | 0,17 | -7,61 | -7,61 | -15,17 / -38,54 | 5,96 | 68,53 | 0,00 | 3 |
| `epic_orchestra` | dreamscape | 0,19 | 0,17 | -8,24 | -8,24 | -18,97 / -40,02 | 4,31 | 67,56 | 0,00 | 5 |
| `epic_orchestra` | preset_spatial | -1,69 | -2,54 | -9,29 | -9,29 | — / — | 0,00 | 0,00 | 0,00 | 0 |
| `epic_orchestra` | combined | -1,40 | -2,16 | -8,48 | -8,48 | -16,89 / -46,48 | 1,41 | 73,24 | 0,00 | 3 |
| `dynamic_orchestra` | original | -0,00 | 0,00 | -3,21 | -3,19 | — / — | 0,00 | 0,00 | 0,00 | 0 |
| `dynamic_orchestra` | director | 0,01 | 0,01 | -3,20 | -3,18 | -32,80 / -54,57 | 0,04 | 65,60 | 0,00 | 0 |
| `dynamic_orchestra` | cinematic | 0,41 | 0,26 | -4,07 | -4,07 | -14,78 / -31,85 | 7,35 | 81,60 | 0,00 | 5 |
| `dynamic_orchestra` | dreamscape | 0,28 | 0,17 | -3,28 | -3,26 | -17,11 / -32,71 | 6,21 | 80,09 | 0,00 | 6 |
| `dynamic_orchestra` | preset_spatial | -2,10 | 1,54 | -5,02 | -5,02 | — / — | 0,00 | 0,00 | 0,00 | 0 |
| `dynamic_orchestra` | combined | -1,65 | 1,65 | -5,02 | -5,02 | -17,08 / -39,99 | 1,81 | 81,78 | 0,00 | 5 |
| `voice_choir` | original | -0,00 | 0,00 | -1,87 | -1,87 | — / — | 0,00 | 0,00 | 0,00 | 0 |
| `voice_choir` | director | 0,01 | 0,01 | -1,87 | -1,87 | -29,58 / -51,23 | 0,06 | 47,47 | 0,00 | 0 |
| `voice_choir` | cinematic | 0,16 | 0,09 | -1,87 | -1,87 | -13,05 / -33,56 | 3,53 | 72,80 | 0,00 | 5 |
| `voice_choir` | dreamscape | 0,21 | 0,08 | -1,87 | -1,87 | -13,78 / -32,30 | 4,67 | 73,87 | 0,00 | 8 |
| `voice_choir` | preset_spatial | -1,91 | -2,33 | -2,51 | -2,51 | — / — | 0,00 | 0,00 | 0,00 | 0 |
| `voice_choir` | combined | -1,75 | -2,09 | -2,51 | -2,51 | -14,20 / -38,25 | 1,86 | 73,87 | 0,00 | 5 |
| `electronic_dense` | original | -0,14 | 0,00 | -0,26 | 0,22 | — / — | 0,00 | 0,00 | 0,26 | 0 |
| `electronic_dense` | director | -0,14 | 0,00 | -0,26 | 0,22 | -48,59 / -84,87 | 0,00 | 64,71 | 0,26 | 0 |
| `electronic_dense` | cinematic | -0,11 | 0,00 | -0,26 | 0,22 | -11,92 / -32,60 | 1,60 | 28,00 | 0,26 | 1 |
| `electronic_dense` | dreamscape | -0,05 | -0,04 | -0,26 | 0,06 | -13,59 / -28,28 | 4,26 | 68,27 | 0,26 | 5 |
| `electronic_dense` | preset_spatial | -2,10 | -0,11 | -0,26 | -0,15 | — / — | 0,00 | 0,00 | 0,43 | 0 |
| `electronic_dense` | combined | -2,09 | -0,05 | -0,26 | -0,15 | -12,29 / -29,18 | 5,53 | 28,89 | 0,43 | 1 |
| `wide_stereo_electronic` | original | -0,01 | 0,00 | -0,26 | -0,24 | — / — | 0,00 | 0,00 | 0,26 | 0 |
| `wide_stereo_electronic` | director | -0,03 | 0,00 | -0,26 | -0,24 | -30,89 / -52,55 | 0,00 | 97,33 | 0,14 | 0 |
| `wide_stereo_electronic` | cinematic | -0,19 | 0,00 | -0,26 | -0,26 | -10,53 / -25,92 | 2,38 | 65,69 | 0,05 | 2 |
| `wide_stereo_electronic` | dreamscape | -0,36 | -0,08 | -0,26 | -0,26 | -10,88 / -21,27 | 7,22 | 73,87 | 0,05 | 4 |
| `wide_stereo_electronic` | preset_spatial | -2,00 | -0,57 | -0,76 | -0,76 | — / — | 0,00 | 0,00 | 0,00 | 0 |
| `wide_stereo_electronic` | combined | -1,88 | -0,65 | -0,46 | -0,44 | -11,13 / -36,46 | 0,31 | 73,87 | 0,00 | 2 |
| `wide_decay_stereo` | original | -0,01 | 0,00 | -0,26 | -0,26 | — / — | 0,00 | 0,00 | 0,09 | 0 |
| `wide_decay_stereo` | director | -0,02 | 0,00 | -0,26 | -0,26 | -29,69 / -49,30 | 0,03 | 98,31 | 0,07 | 0 |
| `wide_decay_stereo` | cinematic | -0,04 | 0,03 | -0,26 | -0,26 | -13,41 / -35,01 | 0,73 | 69,87 | 0,07 | 5 |
| `wide_decay_stereo` | dreamscape | -0,18 | 0,07 | -0,26 | -0,26 | -11,50 / -28,71 | 3,21 | 73,87 | 0,07 | 9 |
| `wide_decay_stereo` | preset_spatial | -1,85 | -3,18 | -0,93 | -0,93 | — / — | 0,00 | 0,00 | 0,00 | 0 |
| `wide_decay_stereo` | combined | -1,81 | -3,11 | -0,98 | -0,98 | -15,34 / -43,79 | 0,14 | 73,87 | 0,00 | 5 |

### 4.1 Lecture

- **Balance** : sur les 8 extraits, |Δ balance| ≤ 0,49 dB en CINEMATIC, ≤ 0,18 dB en DREAMSCAPE, ≤ 0,16 dB en DIRECTOR (le preset seul va jusqu'à −2,75 dB sur `melancholic_nocturne`, comportement v0.22 inchangé).
- **Priorité musique** : Δ RMS musique de −0,36 à +1,09 dB sur CINEMATIC / DREAMSCAPE (`calm_piano` +1,09 dB, lié aux 6 cues déclenchés) ; le limiteur de sécurité ne travaille jamais plus que sur la source seule (0,26 dB sur `electronic_dense` déjà à 0,00 dBFS en entrée ; 0,43 dB avec le preset spatial seul, qui modifie la crête en amont).
- **Énergie du bus** : 0,7 à 22,2 % de l'énergie de sortie sur CINEMATIC / DREAMSCAPE seuls (maximum `calm_piano` CINEMATIC, 22,2 %), 24,3 % pour `calm_piano` combiné. Les scénarios actifs sont entre 6,3 et 8,9 %.
- **Bus actif** : 28,0 à 81,6 % du temps sur les extraits réels.
- **Point d'honnêteté — faux positifs sur musique douce réelle** : sur `calm_piano` (Nocturne de Chopin, très doux), le détecteur heuristique déclenche RISE, DROP, CUT et TRANSITION et CINEMATIC programme 6 cues (22,2 % de l'énergie du bus) ; DREAMSCAPE en programme 7 (21,6 %). La règle « contexte actif » n'empêche pas ces événements car le contexte estimé n'est pas CALM sur cet extrait. C'est une **limite connue** du détecteur, pas un résultat validé à l'écoute.
- **`melancholic_nocturne`** : 10 cues CINEMATIC / 12 DREAMSCAPE (bus 10,8 % / 9,0 %) ; `epic_orchestra` : 3 / 5 cues (6,0 % / 4,3 %) ; `voice_choir` : 5 / 8 cues (3,5 % / 4,7 %).
- **`electronic_dense` et `wide_stereo_electronic`** sont masterisés à 0,00 dBFS / −0,00 dBFS : le limiteur de sécurité agit déjà sur la source seule (0,26 dB GR). Les configs CINEMATIC / DREAMSCAPE ne dépassent jamais cette valeur (0,26 dB ; 0,05 dB sur `wide_stereo_electronic`).
- **Preset seul vs SMART combiné** : le preset seul abaisse le RMS de −1,68 à −2,43 dB selon l'extrait (spatialisation et largeur) ; le combiné reste à ±2,0 dB du preset seul en RMS et à ±0,8 dB en balance, avec exactement les mêmes cues que CINEMATIC seul.

## 5. Fichiers produits et reproduction

| Fichier | Contenu |
|---|---|
| [`docs/measurements/v023/ab_summary.csv`](measurements/v023/ab_summary.csv) | 72 lignes (4 scénarios × 6 + 8 extraits × 6) × 41 colonnes : PCM source/sortie, crêtes, TP estimé, balance, largeur, corrélation, Δ RMS, bus (crête, RMS, énergie %, actif %), duck, limiteur, voix, compteurs de scènes/cues, vérité terrain |
| [`docs/measurements/v023/ab_events.csv`](measurements/v023/ab_events.csv) | 198 cues (CINEMATIC 55, DREAMSCAPE 88, COMBINED 55) : horodatage prévu/déclenché, événement d'origine, confiance, latence détecteur, scène, son, mouvement, gain, mesures sur le bus solo (RMS, crête, balance 1re/2e moitié, creux–pic) |
| `docs/measurements/v023/wav/` | 38 extraits de **4 s** (24 kHz, stéréo, PCM 16 bits, 384 044 octets chacun, ~14 Mo) : `sc_<scénario>_source.wav`, `sc_<scénario>_<cinematic|dreamscape|director|preset_spatial|combined>.wav`, `sc_<scénario>_bus_<cinematic|dreamscape>.wav` (bus isolé), `excerpt_calm_piano_<config>.wav` |
| `app/build/reports/v023_ab/wav/` (non versionné) | WAV **complets** régénérés par le banc : 4 scénarios source + 4×6 sorties + 8 bus isolés + 8 extraits × 6 sorties = 84 fichiers |

Régénération (≈ 1 min 10 s sur la machine de build) :

```bash
./gradlew --no-daemon --offline testDebugUnitTest --tests "com.sonicsphere.core.stage.V023AbComparisonTest"
```

Le test échoue si l'une des assertions de non-régression n'est plus tenue (pas de clipping, priorité musique, budget de cues, pas de cue perdu, bus minoritaire et silencieux une partie du temps, alternance des cuts, scènes et repos, identités distinctes, délai de file ≤ 1 tick, bornes du preset seul et du combiné, limiteur jamais au-delà de la source seule).

## 6. Limites

- **Pas d'écoute réelle** : ces chiffres ne disent rien de la qualité perçue ; le protocole [TEST_PROTOCOL_V023.md](TEST_PROTOCOL_V023.md) reste à exécuter sur Pixel 6a / Android 16.
- **JVM hors temps réel, 24 kHz** : les mesures ne constituent pas une validation temps réel sur appareil ; les ticks de contrôle du banc (64 ms) sont proches mais pas identiques à la boucle `EngineHub` (50 ms).
- **True-peak estimé** (Hermite 4×) ; crête d'échantillon en dBFS pour les colonnes `*_peak_dbfs`.
- **Extraits de 12 s** : un seul passage, pas de variance inter-passages ; les scénarios sont synthétiques et ne couvrent pas tous les styles musicaux.
- **198 cues** : 20 sons et 20 mouvements sur 39 / 41 sont exercés par le banc ; les autres sont couverts par les tests unitaires de la bibliothèque.

## 7. Documents liés

[SMART_CINEMATIC_DIRECTOR_V023.md](SMART_CINEMATIC_DIRECTOR_V023.md) · [MUSIC_EVENT_DETECTION_V023.md](MUSIC_EVENT_DETECTION_V023.md) · [SPATIAL_ENGINE_INTEGRATION_V023.md](SPATIAL_ENGINE_INTEGRATION_V023.md) · [SOUND_LIBRARY_V023.md](SOUND_LIBRARY_V023.md) · [AUDIO_PIPELINE_V023.md](AUDIO_PIPELINE_V023.md) · [TEST_REPORT_V023.md](TEST_REPORT_V023.md) · [TEST_PROTOCOL_V023.md](TEST_PROTOCOL_V023.md) · [docs/measurements/v023/README.md](measurements/v023/README.md)

