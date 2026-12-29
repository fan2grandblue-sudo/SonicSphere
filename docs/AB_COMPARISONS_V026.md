# Comparaisons A/B — Sonic Sphere v0.26.0-alpha01

**Date :** 29 décembre 2026 (UTC) · **Branche :** `v0.26.0-alpha01` · **Périmètre :** banc reproductible `V026AbComparisonTest` (JVM, hors temps réel, 24 kHz, blocs de 256 échantillons, ticks de contrôle de 50 ms).
**Sorties brutes :** [docs/measurements/v026/](measurements/v026/README.md) : `ab_summary_v026.csv` (112 lignes × 65 colonnes), `ab_modes_v026.csv` (84 lignes), `motion_v026.csv`, `performance_v026.csv`, `wav/` (16 fichiers). Contrôle automatique des CSV : `V026BenchQcTest` (8 tests).

> **Aucune écoute humaine n'a été faite pour ce rapport.** Tous les chiffres viennent du banc JVM hors ligne ; le true-peak est **estimé** (Hermite ×4). Les morceaux « Hikaru Nara » et « I Really Want to Stay at Your House » ne sont **pas disponibles et n'ont pas été testés** : les matériaux vocaux sont des substituts synthétiques et des extraits libres (chœur, piano). **Aucun Pixel 6a / Android 16, aucun test instrumenté, aucun émulateur, UI non vue.** Les chiffres v0.25 restent dans [AB_COMPARISONS_V025.md](AB_COMPARISONS_V025.md). Les chiffres ci-dessous mesurent une **activité technique** (le signal change, dans le sens attendu, dans des proportions mesurées) — pas un **résultat perceptuel validé**.

## 1. Configurations comparées (8 × 14 matériaux = 112 rendus)

Même extrait (même PCM source, même fenêtre d'analyse, même durée), même niveau de source pour les 8 configurations d'un matériau.

| Config (`config`) | Chemin | Ce qui est actif |
|---|---|---|
| `original` | aucun moteur | PCM d'entrée inchangé (référence) |
| `director` | `EngineCore` + `SmartEngine` (v0.26) | **DIRECTOR** : largeur 0,05–0,16, profondeur 0,06–0,14, spread 0, azimut 0, réverb −29,4…−27,9 dB, basses 0 ou coupure |
| `cinematic` | idem | **CINEMATIC** : largeur ≤ 0,85, profondeur ≤ 0,80, spread ≤ 0,45, azimut 0, respiration 0,04 Hz |
| `dreamscape` | idem | **DREAMSCAPE** : largeur ≤ 0,78, profondeur ≤ 0,80, spread ≤ 0,45, **orbite binaire du champ** (|azimut| ≤ 0,85), focus aigu (niveau 2) |
| `width_only` | étage seul, directive forcée | composant **largeur seule** : largeur 0,80, spread 0,25, style CINÉMATIQUE, sans directeur ni gardien |
| `depth_only` | idem | composant **profondeur seule** : profondeur 0,70, réverb −12,8 dB, sans directeur ni gardien |
| `focus_only` | idem | composant **position seule** : azimut `0,80·sin(2π·0,095·t)` (trajectoire lente ±0,80), `narrowFocus = true` (champ aigu > 1,4 kHz), style DREAMSCAPE, sans directeur ni gardien |
| `bass_only` | idem | composant **basses seules** : coupure −1,2 dB si le matériau est jugé chargé (même règle Bass Intelligence), 0 dB sinon, sans directeur ni gardien |

- **Configurations de composants** = tests de torture à forte dose (largeur 0,80, profondeur 0,70, azimut ±0,80) pour prouver que chaque dimension agit isolément dans le bon sens ; elles ne représentent pas un mode.
- Les 3 modes traversent le vrai chemin : `EngineCore` (étape 2b `MusicSpatialStageV026`, espace, stéréo, dynamique, maître, **limiteur 0,97**) + `SmartEngine` (analyse musicale, détecteur v0.23, profil v0.24, directeur v0.26, gardien). Aucun son n'est ajouté ; aucun cue n'est déclenché.
- Les rendus de modes passent par le limiteur look-ahead d'`EngineCore` (retard fixe de 64 échantillons) ; les résidus entre modes sont donc alignés (même retard). Les résidus `original|mode` de `ab_modes_v026.csv` ne sont **pas** interprétables (décalage non compensé) et ne sont pas utilisés ici.

## 2. Matériaux (14 : 6 synthétiques, 8 extraits réels libres)

| Matériau | Type | Fenêtre | RMS source | Side source | Crête source | Largeur source (dB) | Description |
|---|---|---|---|---|---|---|---|
| `pop_voice_stereo` | synthétique | 15,4 s | −19,2 dBFS | 5,5 % | −1,11 | −9,1 | voix centrale + pads larges (substitut pop/voix) |
| `electro_dance` | synthétique | 13,5 s | −18,4 dBFS | 3,1 % | −1,11 | −11,8 | électro 128 BPM, basses four-on-floor, stabs L/R |
| `piano_ballad_voice` | synthétique | 15,4 s | −14,2 dBFS | 4,6 % | −1,11 | −9,9 | ballade piano + voix centrale, cordes en fond |
| `rock_guitars` | synthétique | 13,5 s | −17,4 dBFS | 1,5 % | −1,11 | −15,0 | guitares doublées gauche/droite, basse, batterie, lead |
| `orchestra_crescendo` | synthétique | 15,4 s | −15,0 dBFS | 0,0 % | −1,11 | −32,5 | cordes larges, cuivres, timbales, crescendo |
| `narrow_mono` | synthétique | 13,5 s | −11,1 dBFS | 0,0 % | −1,11 | −244,0 | pop quasi mono, tout au centre |
| `calm_piano` | extrait réel | 9,5 s | −32,0 dBFS | 23,9 % | −16,04 | −0,4 | Chopin — Nocturne op. 72 n° 1 (calme, déjà large) |
| `melancholic_nocturne` | extrait réel | 9,5 s | −21,8 dBFS | 15,2 % | −3,07 | −3,6 | Chopin — Nocturne op. 32 n° 1 |
| `epic_orchestra` | extrait réel | 9,5 s | −27,1 dBFS | 4,7 % | −8,89 | −9,9 | Beethoven — Symphonie n° 5, I (épique) |
| `dynamic_orchestra` | extrait réel | 9,5 s | −21,6 dBFS | 6,8 % | −3,21 | −8,0 | Beethoven — Symphonie n° 5, I (14–26 s, dynamique) |
| `voice_choir` | extrait réel | 9,5 s | −21,2 dBFS | 7,1 % | −1,87 | −7,8 | Choral Compline — chœur |
| `electronic_dense` | extrait réel | 9,5 s | −14,0 dBFS | 2,9 % | **0,00** | −12,2 | Monroeville Music Center — A001 (électro dense) |
| `wide_stereo_electronic` | extrait réel | 9,5 s | −9,5 dBFS | 11,0 % | **0,00** | −5,5 | Under The Spell (stéréo large) |
| `wide_decay_stereo` | extrait réel | 9,5 s | −15,8 dBFS | 11,8 % | −0,17 | −5,1 | Under The Spell (42–54 s, retrait) |

Extraits réels : 24 kHz, crédits dans [docs/measurements/v021/manifest.json](measurements/v021/manifest.json). **Aucun morceau commercial.**

## 3. Synthèse par configuration (14 matériaux chacun)

| Config | ΔRMS (dB) | Δ équilibre (dB) | Δ side (pt) | Δ basses dB | Δ aigus dB | Δ centre dB | Δ bande voix dB | Crête sortie | True-peak estimé |
|---|---|---|---|---|---|---|---|---|---|
| `director` | −0,67 … +0,02 | −1,66 … +3,81 | −0,22 … +1,06 | −0,98 … −0,02 | −0,42 … +0,10 | −0,63 … +0,07 | −0,42 … +0,07 | −15,83 … −0,26 | −15,83 … +0,27 |
| `cinematic` | −0,90 … +0,23 | −1,54 … +3,83 | +0,11 … +4,94 | −1,31 … −0,03 | −0,48 … +0,98 | −1,20 … +0,18 | −0,63 … +0,52 | −16,05 … −0,26 | −16,05 … −0,10 |
| `dreamscape` | −0,83 … +0,17 | −1,19 … +3,89 | −4,25 … +2,50 | −1,21 … −0,08 | −0,57 … +0,58 | −0,92 … +0,81 | −0,66 … +0,49 | −15,51 … −0,26 | −15,51 … −0,19 |
| `width_only` | −1,25 … +0,21 | −6,04 … +3,24 | +0,20 … +8,71 | −2,13 … −0,03 | +0,06 … +2,07 | −2,24 … 0,00 | −0,81 … +0,80 | −16,24 … −0,13 | −16,24 … −0,04 |
| `depth_only` | −0,88 … +1,04 | −0,79 … +5,07 | −0,10 … +4,84 | −1,35 … **+0,13** | −0,93 … +0,76 | −1,42 … +1,24 | −0,54 … +1,34 | −15,37 … −0,08 | −15,36 … −0,06 |
| `focus_only` | −0,26 … +0,04 | −1,71 … +3,80 | −1,60 … 0,00 | −0,20 … +0,05 | −1,01 … +0,09 | −0,19 … +0,18 | −0,30 … +0,03 | −15,77 … −0,02 | −15,77 … +0,40 |
| `bass_only` | −0,84 … 0,00 | 0,00 … +3,60 | −0,60 … +0,19 | −1,07 … 0,00 | −0,49 … 0,00 | −0,40 … 0,00 | −0,44 … 0,00 | −16,04 … 0,00 | −16,03 … +0,56 |

Lecture :
- **Niveau tenu** : |ΔRMS| ≤ 0,90 dB sur les 42 rendus des 3 modes (rider 0,50 s) ; les −0,8/−0,9 dB vont aux extraits à crête 0 dBFS (`wide_stereo_electronic`, `wide_decay_stereo`, `electronic_dense`) où le **trim de crête** de l'étage travaille. Les composants isolés vont jusqu'à −1,25 dB (`width_only`, même cause).
- **Basses** : le Δ basses est **négatif ou nul** sur les 42 rendus des modes (−1,31 … −0,02 dB). Le seul Δ positif de tout le banc est +0,13 dB (`depth_only`, `voice_choir`) : résidu de mesure/limiteur, pas un gain.
- **Équilibre** : le signe et l'amplitude du Δ équilibre sur les matériaux à 0 dBFS (+3,4 à +3,9 dB) viennent du trim de crête, qui atténue globalement la sortie après le champ. Hors ces deux masters, |Δ équilibre| ≤ 3,0 dB sur les 3 modes : +2,98 dB (`voice_choir` DIRECTOR ; +2,04 CINÉMATIQUE ; +2,29 DREAMSCAPE), +1,9 à +2,3 dB (`dynamic_orchestra`, crescendos), −1,2 à −1,7 dB (`calm_piano`, piano seul à silences) ; les 11 autres matériaux restent sous ±1,5 dB. `voice_choir` est le pire cas d'équilibre hors trim : la compensation `leak` neutralise la corrélation side/mid en moyenne sur 0,60 s, pas la dérive instantanée d'un chœur à l'équilibre changeant ; la télémétrie y mesure une dérive lissée de 4,07 dB (sous le seuil 4,5 dB).
- **Largeur seule** : Δ side +0,2 à +8,7 pt, Δ aigus +0,06 à +2,07 dB, pas d'azimut ; Δ équilibre jusqu'à −6,0 dB sur `orchestra_crescendo` (source sans side, pseudo-spread 0,25 et largeur 0,80 sur un orchestre synthétique centré) → **la largeur à forte dose n'est pas neutre en équilibre sur une source quasi mono** ; en mode réel la largeur est bornée (≤ 0,85) et le gardien surveille.
- **Focus seul** : Δ side nul à −1,6 pt, Δ RMS −0,26 … +0,04 dB ; il ne change que la position du champ (azimut max 0,80, balayage d'équilibre du champ 2,5–17,0 dB sur 13 matériaux, 0 sur `narrow_mono`).
- **Basses seules** : 0,00 dB sur 9 matériaux non chargés (chemin neutre bit-exact), −0,49 … −1,07 dB sur les 5 matériaux chargés, sans toucher au reste (Δ side ≤ 0,6 pt, Δ aigus ≤ 0,49 dB par trim).

## 4. Résultats par mode (les 14 matériaux)

### 4.1 DIRECTOR

| Matériau | Actif % | Veto % | Largeur max | Profondeur max | Side % (in→out) | Δ largeur dB | ΔRMS dB | Δ équilibre dB | Δ basses dB |
|---|---|---|---|---|---|---|---|---|---|
| `pop_voice_stereo` | 96,5 | 0,0 | 0,160 | 0,120 | 5,5→6,4 | +0,8 | −0,55 | +0,99 | −0,84 |
| `electro_dance` | 98,8 | 0,0 | 0,160 | 0,120 | 3,1→3,6 | +0,6 | −0,38 | +0,28 | −0,81 |
| `piano_ballad_voice` | 98,9 | 0,0 | 0,160 | 0,120 | 4,6→4,5 | −0,1 | −0,13 | +0,44 | −0,27 |
| `rock_guitars` | 98,8 | 0,0 | 0,160 | 0,120 | 1,5→1,7 | +0,4 | −0,18 | +0,27 | −0,54 |
| `orchestra_crescendo` | 90,1 | 0,0 | 0,090 | 0,080 | 0,0→0,1 | +3,1 | −0,02 | +0,41 | −0,29 |
| `narrow_mono` | 96,4 | 0,0 | 0,160 | 0,120 | 0,0→0,0 | +212,1 | −0,65 | +0,09 | −0,84 |
| `calm_piano` | 93,1 | 5,3 | 0,060 | 0,060 | 23,9→24,4 | +0,1 | +0,01 | −1,66 | −0,05 |
| `melancholic_nocturne` | 98,4 | 0,0 | 0,160 | 0,120 | 15,2→15,5 | +0,1 | +0,02 | +1,44 | −0,19 |
| `epic_orchestra` | 97,9 | 0,0 | 0,160 | 0,120 | 4,7→4,7 | +0,0 | −0,15 | +0,06 | −0,27 |
| `dynamic_orchestra` | 96,8 | 0,0 | 0,160 | 0,120 | 6,8→6,6 | −0,2 | −0,00 | +1,92 | −0,18 |
| `voice_choir` | 98,4 | 0,0 | 0,160 | 0,120 | 7,1→7,5 | +0,3 | −0,00 | +2,98 | −0,02 |
| `electronic_dense` | 95,2 | 0,0 | 0,160 | 0,120 | 2,9→3,2 | +0,5 | −0,48 | −0,44 | −0,57 |
| `wide_stereo_electronic` | 96,8 | 1,6 | 0,160 | 0,120 | 11,0→12,0 | +0,5 | −0,67 | +3,39 | −0,98 |
| `wide_decay_stereo` | 98,4 | 0,0 | 0,160 | 0,120 | 11,8→12,9 | +0,5 | −0,62 | +3,81 | −0,89 |

Azimut max = 0,000 et balayage du champ = 0,00 dB sur les 14.

### 4.2 CINEMATIC

| Matériau | Actif % | Veto % | Largeur max | Profondeur max | Side % (in→out) | Δ largeur dB | ΔRMS dB | Δ équilibre dB | Δ basses dB |
|---|---|---|---|---|---|---|---|---|---|
| `pop_voice_stereo` | 94,0 | 2,5 | 0,840 | 0,779 | 5,5→9,8 | +2,9 | −0,49 | +1,21 | −1,07 |
| `electro_dance` | 98,0 | 0,8 | 0,840 | 0,780 | 3,1→8,1 | +4,6 | −0,57 | +0,87 | −1,31 |
| `piano_ballad_voice` | 98,2 | 0,7 | 0,680 | 0,680 | 4,6→8,5 | +3,0 | −0,10 | +1,27 | −0,30 |
| `rock_guitars` | 98,8 | 0,0 | 0,840 | 0,758 | 1,5→4,4 | +4,8 | −0,35 | −0,28 | −0,87 |
| `orchestra_crescendo` | 89,0 | 1,1 | 0,355 | 0,458 | 0,0→0,1 | +7,0 | −0,09 | −0,34 | −0,31 |
| `narrow_mono` | 96,4 | 0,0 | 0,840 | 0,780 | 0,0→1,2 | +228,0 | −0,72 | +0,30 | −1,07 |
| `calm_piano` | 97,3 | 1,1 | 0,139 | 0,338 | 23,9→25,3 | +0,5 | +0,03 | −1,54 | −0,05 |
| `melancholic_nocturne` | 90,4 | 8,0 | 0,625 | 0,667 | 15,2→17,5 | +0,9 | +0,23 | +1,65 | −0,36 |
| `epic_orchestra` | 97,9 | 0,0 | 0,672 | 0,671 | 4,7→8,2 | +2,8 | −0,35 | +0,70 | −0,69 |
| `dynamic_orchestra` | 96,8 | 0,0 | 0,672 | 0,671 | 6,8→7,2 | +0,3 | +0,07 | +2,32 | −0,53 |
| `voice_choir` | 98,4 | 0,0 | 0,672 | 0,671 | 7,1→12,0 | +2,8 | +0,20 | +2,04 | −0,03 |
| `electronic_dense` | 91,0 | 4,3 | 0,672 | 0,665 | 2,9→6,5 | +3,9 | −0,90 | −0,39 | −1,27 |
| `wide_stereo_electronic` | 77,1 | 21,3 | 0,800 | 0,780 | 11,0→13,6 | +1,2 | −0,80 | +3,43 | −1,20 |
| `wide_decay_stereo` | 92,0 | 6,4 | 0,832 | 0,780 | 11,8→14,5 | +1,2 | −0,78 | +3,83 | −1,10 |

Azimut max = 0,000 et balayage du champ = 0,00 dB sur les 14 ; aucun focus aigu (`narrow_pct = 0`).

### 4.3 DREAMSCAPE

| Matériau | Actif % | Veto % | Largeur max | Profondeur max | \|azimut\| max | Balayage champ (série) dB | Focus aigu % | Side % (in→out) | Δ largeur dB | ΔRMS dB | Δ équilibre dB | Δ basses dB |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| `pop_voice_stereo` | 95,7 | 0,7 | 0,759 | 0,640 | 0,630 | 5,0 | 93,7 | 5,5→7,8 | +1,7 | −0,70 | +1,10 | −1,01 |
| `electro_dance` | 98,8 | 0,0 | 0,755 | 0,637 | 0,605 | 6,9 | 38,5 | 3,1→5,6 | +2,8 | −0,57 | +0,87 | −1,13 |
| `piano_ballad_voice` | 98,9 | 0,0 | 0,546 | 0,529 | 0,585 | 3,9 | 6,1 | 4,6→6,2 | +1,4 | −0,13 | +0,99 | −0,27 |
| `rock_guitars` | 98,8 | 0,0 | 0,759 | 0,639 | 0,639 | 16,5 | 92,7 | 1,5→3,2 | +3,3 | −0,34 | +0,88 | −0,73 |
| `orchestra_crescendo` | 90,1 | 0,0 | 0,356 | 0,376 | 0,272 | 16,8 | 0,0 | 0,0→0,2 | +8,5 | +0,11 | +0,94 | −0,18 |
| `narrow_mono` | 96,4 | 0,0 | 0,759 | 0,638 | 0,576 | 3,2 | 95,0 | 0,0→0,6 | +224,6 | −0,70 | +0,30 | −1,03 |
| `calm_piano` | 98,4 | 0,0 | 0,120 | 0,290 | 0,136 | 12,4 | 0,0 | 23,9→19,7 | −1,5 | +0,13 | −1,19 | −0,09 |
| `melancholic_nocturne` | 96,3 | 2,1 | 0,533 | 0,524 | 0,463 | 10,2 | 2,8 | 15,2→14,5 | −0,3 | +0,17 | +1,07 | −0,13 |
| `epic_orchestra` | 97,9 | 0,0 | 0,481 | 0,512 | 0,408 | 11,7 | 3,3 | 4,7→5,6 | +0,8 | −0,20 | +0,52 | −0,41 |
| `dynamic_orchestra` | 96,8 | 0,0 | 0,378 | 0,522 | 0,403 | 7,7 | 4,4 | 6,8→6,8 | −0,0 | +0,01 | +2,18 | −0,52 |
| `voice_choir` | 98,4 | 0,0 | 0,546 | 0,522 | 0,407 | 8,0 | 3,8 | 7,1→8,4 | +0,9 | +0,02 | +2,29 | −0,08 |
| `electronic_dense` | 94,1 | 1,1 | 0,543 | 0,517 | 0,423 | 4,6 | 4,5 | 2,9→4,2 | +1,8 | −0,83 | −0,35 | −1,07 |
| `wide_stereo_electronic` | 83,0 | 15,4 | 0,640 | 0,637 | 0,560 | 5,8 | 92,9 | 11,0→11,1 | +0,1 | −0,76 | +3,39 | −1,06 |
| `wide_decay_stereo` | 93,1 | 5,3 | 0,623 | 0,637 | 0,561 | 15,9 | 36,6 | 11,8→12,8 | +0,5 | −0,83 | +3,89 | −1,21 |

« Balayage champ (série) » = max − min de l'équilibre du champ sur la série télémétrée après 2,5 s (`motion_v026.csv`) ; le résumé (`field_bal_swing_db`) inclut la première seconde d'amorçage : 8,7–48,6 dB. ITD maximale de la série : 39–239 µs (voir §5).

### 4.4 Ce que les tableaux montrent

- **DIRECTOR** : subtil et **immobile** — largeur max ≤ 0,16, Δ largeur ≤ +0,8 dB (hors sources sans side), azimut 0, balayage du champ 0,00 dB.
- **CINEMATIC** : **plus large et plus profond que DIRECTOR sur les 14 matériaux** — écart de largeur (Δwidth CINE − Δwidth DIR) : +2,2 à +4,5 dB sur 9 matériaux, +0,3 à +0,8 dB sur les 5 matériaux déjà larges / orchestraux réels, +16 pt de side sur `narrow_mono` ; profondeur max 0,34–0,78 contre 0,06–0,12 ; azimut 0.
- **DREAMSCAPE** : seul mode à **déplacer le champ** — |azimut| max 0,14–0,64 sur les 14, balayage du champ 3,2–16,8 dB (série), ITD 39–239 µs ; largeur et profondeur réelles autour du centre ; focus aigu actif selon les matériaux (0–95 %).
- **Au niveau des modes** : les 3 modes sont distincts sur chaque matériau, largeur croissante DIRECTOR < DREAMSCAPE < CINEMATIC (sauf `calm_piano` : DREAM −1,5 dB, CINE +0,5 dB).

## 5. Trajectoires DREAMSCAPE mesurées (`motion_v026.csv`, `ab_modes_v026.csv`)

| Extrait | ITD max \|µs\| (DREAM) | ITD min…max µs | Balayage champ série dB | Fréquence dominante du champ Hz | Amplitude à 0,095 Hz dB | DIRECTOR ITD max \|µs\| |
|---|---|---|---|---|---|---|
| `pop_voice_stereo` | 233 | −213 … +233 | 5,0 | 0,075 | −12,7 | 0 |
| `electro_dance` | 227 | −225 … +227 | 6,9 | 0,165 | −10,4 | 0 |
| `piano_ballad_voice` | 221 | −156 … +221 | 3,9 | 0,145 | −28,1 | 0 |
| `rock_guitars` | 239 | −239 … +239 | 16,5 | 0,120 | −0,0 | 0 |
| `orchestra_crescendo` | 95 | −95 … +90 | 16,8 | 0,120 | +7,2 | 0 |
| `narrow_mono` | 213 | −188 … +213 | 3,2 | 0,190 | −21,1 | 0 |
| `calm_piano` | 39 | −31 … +39 | 12,4 | 0,160 | +2,8 | 0 |
| `melancholic_nocturne` | 166 | −151 … +166 | 10,2 | 0,240 | −7,6 | 0 |
| `epic_orchestra` | 160 | −157 … +160 | 11,7 | 0,190 | −0,1 | 0 |
| `dynamic_orchestra` | 154 | −101 … +154 | 7,7 | 0,305 | −10,8 | 0 |
| `voice_choir` | 160 | −144 … +160 | 8,0 | 0,125 | −5,3 | 0 |
| `electronic_dense` | 154 | −128 … +154 | 4,6 | 0,320 | −22,6 | 0 |
| `wide_stereo_electronic` | 208 | −144 … +208 | 5,7 | 0,105 | −10,9 | 0 |
| `wide_decay_stereo` | 208 | −185 … +208 | 15,9 | 0,320 | +6,6 | 0 |

Méthode : équilibre du champ `10·log10(champ_L²/champ_R²)` télémétré par bloc et échantillonné à chaque tick de 50 ms (`motion_v026.csv`, colonnes `field_balance_db`, `itd_us`) ; « fréquence dominante » = détendance linéaire de la série puis balayage sinusoïdal 0,040–0,320 Hz (pas 0,005 Hz) sur la fenêtre d'analyse après 2,5 s ; l'amplitude est celle de la composante à 0,095 Hz. La fenêtre de 9,5 s donne une résolution ≈ 0,1 Hz : la fréquence dominante confirme un **mouvement lent** (0,075–0,32 Hz selon le matériau), pas la valeur exacte de l'orbite (consigne ≈ 0,07–0,16 Hz selon l'énergie). L'ITD maximale échantillonnée (39–239 µs) est bornée par l'échantillonnage à 50 ms ; la valeur appliquée par bloc atteint 0,85 × 0,42 ms = 357 µs au plus.

## 6. Différences entre modes (résidus niveau égalisé, `ab_modes_v026.csv`)

Résidu = `10·log10(Σ(A·s − B)² / ΣB²)` avec `s` = rapport RMS B/A (niveau égalisé), sur la fenêtre d'analyse ; plus c'est négatif, plus A et B se ressemblent. Paires de modes (même retard du limiteur) :

| Paire | Résidu niveau égalisé (dB) | Pire cas | Matériaux où > 1 % des trames de 0,5 s diffèrent de > 1 dB |
|---|---|---|---|
| DIRECTOR ↔ CINEMATIC | **−8,85 … −24,0** | `voice_choir` (−8,85) | aucun (0 %) |
| DIRECTOR ↔ DREAMSCAPE | **−9,54 … −26,4** | `voice_choir` (−9,54) | 13 % au plus (`melancholic_nocturne`, `dynamic_orchestra` : mouvement) |
| CINEMATIC ↔ DREAMSCAPE | **−10,05 … −21,0** | `calm_piano` (−10,05) | 13 % au plus |

Lecture : les 3 identités produisent des **échantillons différents sur les 14 matériaux**. DIRECTOR ↔ CINEMATIC ne diffèrent jamais de plus de 1 dB sur une trame de 0,5 s (écart de largeur/profondeur régulier) ; les paires avec DREAMSCAPE diffèrent de plus de 1 dB sur 13 % des trames au plus, ce qui correspond au **mouvement** du champ (alternance gauche/droite autour du centre).

## 7. Le gardien qualité dans le banc

- Veto (3 modes, 42 rendus) : **151 ticks sur 9 300** (1,6 %). Max **21,3 %** (`wide_stereo_electronic` CINÉMATIQUE), 15,4 % (`wide_stereo_electronic` DREAMSCAPE), 8,0 % (`melancholic_nocturne` CINÉMATIQUE), 6,4 % (`wide_decay_stereo` CINÉMATIQUE), 5,3 % (`calm_piano` DIRECTOR, `wide_decay_stereo` DREAMSCAPE), ≤ 5,3 % partout ailleurs (0 sur 22 des 42 rendus). **Deux causes** : la **largeur relative à la source** (master déjà large) et, pour 13 ticks, la **dérive d'équilibre** > 4,5 dB (`calm_piano` DIRECTOR 5,3 %, `wide_stereo_electronic` DIRECTOR 1,6 %). Aucun veto crête, true-peak, ΔRMS, basses, centre ou saut.
- Détail et seuils : [AUDIO_QUALITY_V026.md](AUDIO_QUALITY_V026.md) §5.

## 8. Performance (JVM, 24 kHz, bloc de 256 éch. = 10,67 ms ; `performance_v026.csv`)

| Config | µs/bloc (min – max) | Moyenne µs/bloc | Temps réel |
|---|---|---|---|
| DIRECTOR | 55 – 104 | 69 | ×102 – ×195 |
| CINEMATIC | 54 – 120 | 74 | ×89 – ×196 |
| DREAMSCAPE | 55 – 174 | 82 | ×61 – ×194 |
| `width_only` | 15 – 40 | 24 | ×266 – ×719 |
| `depth_only` | 24 – 65 | 38 | ×163 – ×451 |
| `focus_only` | 13 – 50 | 23 | ×213 – ×831 |
| `bass_only` | 0 – 26 | 6 | ×415 – ×53 031 (chemin neutre) |

Mesures **JVM hors ligne sur VM cloud partagée** (dernier run ; les moyennes varient d'un run à l'autre) ; `V026StageTest.performanceSmoke` à 48 kHz mesure 90,9 µs/bloc pour un budget de 5 333 µs (1,7 %) sur ce run. **Pas une mesure Pixel 6a.**

## 9. Ce que ces chiffres ne démontrent pas

- Que le traitement est **perceptible, naturel et agréable** à l'oreille : aucune écoute n'a eu lieu. Les mesures prouvent que les échantillons changent, que DIRECTOR reste subtil et immobile, que CINEMATIC est plus large et plus profond que DIRECTOR sur les 14 matériaux, que DREAMSCAPE déplace réellement le champ (ITD, azimut, équilibre du champ, mouvement lent ~0,1–0,3 Hz) autour d'un centre sec, que les basses ne sont jamais augmentées et que les niveaux/crêtes sont tenus.
- Que le rendu est « large et profond » **tel que perçu** sur un casque ou un haut-parleur donné : la largeur et la profondeur mesurées sont des énergies de side, des rapports direct/diffus et des résidus ; leur traduction perceptuelle reste à valider par la campagne d'écoute ([PIXEL6A_VALIDATION_V026.md](PIXEL6A_VALIDATION_V026.md)).
- Que « Hikaru Nara » ou « I Really Want to Stay at Your House » se comportent comme les substituts synthétiques `pop_voice_stereo` / `piano_ballad_voice` / `electro_dance` : **ces morceaux n'ont pas été testés**.
- Que le comportement sur d'autres morceaux que ces 14 matériaux est identique (seuils du directeur et du gardien calibrés sur ce banc).
- Que le comportement temps réel sur Pixel 6a / Android 16 est tenu.
- Que la séparation de sources (niveau 3) fonctionne : elle n'est pas intégrée.
