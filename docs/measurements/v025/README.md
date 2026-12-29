# Mesures — Sonic Sphere v0.25.0-alpha01

**Date :** 29 décembre 2026 (UTC) · **Branche :** `v0.25.0-alpha01` · **Commit de code :** voir [docs/releases/v0.25.0-alpha01.md](../../releases/v0.25.0-alpha01.md)
**Nature :** sorties du banc JVM hors ligne (`V025BenchQcTest`, `V025AbComparisonTest`), run du 29/12/2026 03:58–04:04 UTC. PCM 24 kHz (blocs de 256 échantillons, ticks de 50 ms) pour l'A/B ; 48 kHz pour les mouvements, la latence et la performance. **Aucune écoute humaine, aucun Pixel 6a / Android 16, aucun test instrumenté ni émulateur.**

> Les mesures v0.24 dans [../v024/](../v024/README.md) sont conservées intactes pour comparaison.

## 1. Fichiers (33 fichiers, 27 Mo, 1 957 lignes de mesures)

| Fichier | Lignes | Contenu |
|---|---|---|
| [ab_summary_v025.csv](ab_summary_v025.csv) | 126 (× 82 colonnes) | Banc A/B : 18 matériaux × 7 configurations (`original`, `director`, `cinematic`, `dreamscape`, `global_only`, `focus_only`, `bass_only`). Source et sortie : RMS, crête, true-peak estimé, équilibre, side, largeur, corrélation, parts basse / aigu / reste, bande vocale. Écarts : ΔRMS, Δ équilibre, Δ side, Δ largeur, Δ bande basse, Δ aigus, Δ bande voix, saut max, silence max. Directeur : ticks, % appliqués / neutres / veto, % focus, % focus de bande, % protection vocale, % basses lourdes, maxima appliqués. Télémétrie : side moyen/max, corrélation, équilibre, dérive, ΔRMS / Δ basses / Δ reste (moyenne, min, max absolu), crête, blocs, blocs neutres, blocs trimmés, réductions, true-peak du gardien, % ok, causes de veto (`guard_*_ticks`), µs/bloc, temps réel ×. |
| [ab_direction_v025.csv](ab_direction_v025.csv) | 54 (× 24 colonnes) | Une ligne par matériau × style (`DIRECTOR`, `CINEMATIC`, `DREAMSCAPE`) : ticks, % appliqués, moments musicaux et leur nombre, mouvements et leur nombre, élément de focus primaire, niveau / confiance de focus, % focus de bande, % protection vocale, % basses lourdes, maxima (largeur, profondeur, focus, sphérique, réverb, basses), ticks de veto, ticks avec drapeau, réductions. |
| [movements_focus_v025.csv](movements_focus_v025.csv) | 1 680 (× 20 colonnes) | Banc 48 kHz, 560 ticks de 50 ms (28 s) × 3 styles sur un morceau synthétique en 7 sections (INSTRUMENTAL, BUILD, DROP, CHORUS, BREAK, VERSE, CALM) : instant, section, moment + confiance, mouvement, élément / niveau / confiance de focus, largeur, profondeur, focus, focus de bande, sphérique, réverb, basses (dB), basses lourdes, protection vocale, veto, neutre. |
| [movements_focus_summary_v025.csv](movements_focus_summary_v025.csv) | 3 (× 28 colonnes) | Synthèse par style : moments et mouvements distincts, ticks de focus de bande, **chemin de focus** (somme des |Δ focus|), |focus| max, changements de signe, focus moyen au refrain, largeur / profondeur / sphérique au refrain, montée et retour au calme, protection vocale (49/49 ticks), pas max par tick (largeur, profondeur, focus), ticks neutres. |
| [performance_v025.csv](performance_v025.csv) | 89 (× 5 colonnes) | Rendu 48 kHz, 1 875 blocs de 256 éch. (10 s), budget 5 333,3 µs/bloc : étage seul, DIRECTOR, CINÉMATIQUE refrain, CINÉMATIQUE drop, DREAMSCAPE sphérique, DREAMSCAPE focus de bande, global seul, focus seul, basses seules, entrée chaude ; temps mur moyen / p95 / p99 / max, CPU moyen, **octets alloués par bloc** ; thread de contrôle 20 Hz (µs et octets par tick) ; latence du chemin direct ; tas JVM ; taille d'état de l'étage. **VM cloud partagée : pas une mesure Pixel 6a.** |
| `wav/` (28 fichiers) | — | 4 matériaux (`electro_dense`, `electronic_voice_bass`, `orchestral`, `piano_calme`) × 7 configurations = 28 WAV PCM 16 bits, 24 kHz, 10 s (960 044 octets chacun). Même tranche de 10 s, même source pour toutes les configurations ; `original` = PCM brut, les 6 autres passent par `EngineCore` (limiteur look-ahead : 64 échantillons de retard, 2,7 ms). |

## 2. Chiffres clés (extraits des CSV, run du 29/12/2026)

### 2.1 Banc A/B (ab_summary_v025.csv)

| Config | Appliqué % | Veto % | ΔRMS dB | Δ équilibre dB | Δ side pt | Crête sortie dBFS | True-peak estimé dBTP |
|---|---|---|---|---|---|---|---|
| `original` | — | — | 0,00 | 0,00 | 0,00 | −16,04…0,00 | −16,03…+0,56 |
| `director` | 39,2–98,6 | 0–58,7 | −0,16…0,00 | −0,24…+0,06 | −0,29…+1,11 | −16,01…−0,26 | −16,00…+0,15 |
| `cinematic` | 38,1–98,6 | 0–59,8 | −0,34…+0,03 | −1,16…+0,37 | +0,02…+4,56 | −15,91…−0,26 | −15,90…+0,12 |
| `dreamscape` | 38,1–98,6 | 0–59,8 | −0,40…+0,04 | −1,75…+0,18 | +0,03…+3,93 | −15,84…−0,26 | −15,83…+0,27 |
| `global_only` | 38,1–98,6 | 0–59,8 | −0,32…+0,03 | −1,16…+0,37 | +0,02…+4,56 | −15,94…−0,26 | −15,94…+0,17 |
| `focus_only` | 7,9–98,6 | 0–89,9 | −0,14…0,00 | −0,07…+0,27 | −0,11…+0,07 | −16,03…−0,26 | −16,03…+0,29 |
| `bass_only` | 45,5–98,6 | 0–52,4 | −0,13…+0,01 | 0,00…+0,03 | −0,10…0,00 | −16,01…−0,26 | −16,01…+0,27 |

- **Causes de veto (126 rendus)** : crête 6 ticks (`real_electronic_dense`, configs `*_only`), true-peak 0, ΔRMS 0, Δ reste 0, **largeur 1 484** (matériaux déjà larges : `real_wide_decay_stereo` 663, `real_calm_piano` 581, `real_melancholic_nocturne` 132), focus 0, basses 0.
- **Dérive d'équilibre lissée max** : 2,73 dB (DREAMSCAPE, `instruments_separes`) < 3,5 dB ; **ΔRMS max** 1,46 dB < 1,8 ; **Δ basses max** 1,68 dB < 1,8 ; **Δ reste max** 2,02 dB < 2,2 ; **true-peak gardien max** ≤ +0,3 dBTP < +1,5.
- **Sur les 8 extraits réels** : |Δ équilibre| ≤ 0,24 dB (DIRECTOR), ≤ 0,11 dB (CINÉMATIQUE), ≤ 0,18 dB (DREAMSCAPE) ; les écarts plus grands sont sur des matériaux synthétiques (réverbération sur tonalité grave stationnaire, focus DREAMSCAPE).
- Détail par matériau : [AB_COMPARISONS_V025.md](../../AB_COMPARISONS_V025.md).

### 2.2 Mouvements et focus (movements_focus_summary_v025.csv, 48 kHz)

| Style | Moments | Mouvements | Ticks band-focus | Chemin focus | \|focus\| max | Changements de signe | Largeur refrain max | Profondeur refrain max | Sphérique max | Voix protégées | Pas max / tick |
|---|---|---|---|---|---|---|---|---|---|---|---|
| DIRECTOR | 7 | 5 (dont « Image stable ») | 0 | 0,000 | 0,000 | 0 | 0,140 | 0,100 | 0,060 | 49/49 | 0,025 |
| CINEMATIC | 7 | 7 | 0 | 0,370 | 0,190 | 0 | 0,555 | 0,457 | 0,584 | 49/49 | 0,025 |
| DREAMSCAPE | 7 | 7 | 80 | **4,919** | 0,542 | 4 | 0,476 | 0,377 | 0,456 | 49/49 | 0,025 |

- Pas max par tick : 0,025 pour largeur / profondeur / focus / sphérique, 0,006 réverb, 0,08 dB basses ; neutre, veto et protection vocale immédiats ; bornes respectées dans les 3 styles.
- Au calme (dernier tick de la section CALM) : largeur −0,10 / +0,08 / −0,05 ; profondeur 0,04 / 0,12 / 0,10 ; focus 0.

### 2.3 Performance, latence, mémoire (performance_v025.csv, 48 kHz, budget 5 333,3 µs/bloc)

| Banc | Moyenne µs/bloc | p99 µs | Max µs | Alloc B/bloc |
|---|---|---|---|---|
| étage seul (sans directive) | 42,3 | 84,2 | 2 135,5 | 0,1 |
| DIRECTOR | 56,9 | 145,9 | 2 009,6 | 0,1 |
| CINÉMATIQUE refrain | 50,3 | 74,7 | 167,5 | 6,0 |
| CINÉMATIQUE drop | 53,8 | 82,5 | 101,5 | 5,3 |
| DREAMSCAPE sphérique | 76,0 | 142,9 | 16 895,2 | 0,1 |
| DREAMSCAPE focus de bande | 53,7 | 116,3 | 903,0 | 0,1 |
| global seul | 52,0 | 104,6 | 462,3 | 0,1 |
| focus seul | 39,8 | 67,8 | 108,4 | 0,1 |
| basses seules | 57,3 | 239,6 | 3 164,0 | 0,1 |
| entrée chaude (×2,2) | 52,0 | 89,9 | 249,4 | 0,1 |

- **Thread de contrôle 20 Hz** (gardien + instantané de télémétrie) : 22,6 µs/tick, **15 048 octets/tick** (hors thread audio).
- **Latence du chemin direct** : **0 échantillon** (0,000 ms) — impulsion + 1 kHz, pic entrée = pic sortie.
- **Mémoire** : état préalloué de l'étage ~50 Ko (ordre de grandeur), tas JVM 395 / 512 Mo.
- **Variabilité** : VM cloud partagée. Sur des runs précédents du même banc, les moyennes allaient de 100 à 370 µs/bloc (DIRECTOR 179–217 µs, étage seul 228 µs) et les maxima jusqu'à 9,7 ms : les maxima sont des préemptions de la VM, pas un coût du traitement.

### 2.4 Différence entre rendus (WAV, 16 bits, alignés de 64 échantillons)

Écart relatif vs `original` (dB) : plus c'est négatif, plus le rendu est proche de l'original.

| Matériau | DIRECTOR | CINEMATIC | DREAMSCAPE | global seul | focus seul | basses seules |
|---|---|---|---|---|---|---|
| `electro_dense` | −26,7 | −14,4 | −13,3 | −14,4 | −32,8 | −331,9 (identique) |
| `electronic_voice_bass` | −26,6 | −17,5 | −17,3 | −17,5 | −34,1 | −329,7 (identique) |
| `orchestral` | −27,6 | −15,4 | −13,7 | −16,2 | −41,8 | −25,4 |
| `piano_calme` | −33,9 | −26,9 | −26,5 | −27,3 | −62,8 | −42,7 |

Paires de styles (mélange mono) : DIRECTOR/CINEMATIC −16,4…−30,4 dB ; DIRECTOR/DREAMSCAPE −16,9…−29,2 dB ; CINEMATIC/DREAMSCAPE −13,1…−28,1 dB.

## 3. Limites de ces mesures

- JVM **hors temps réel** (PCM 24 kHz pour l'A/B, 48 kHz pour les mouvements et la performance) sur VM cloud partagée ; **aucune mesure sur Pixel 6a / Android 16**.
- True-peak **estimé** (interpolation de Hermite ×4 sur l'instantané du dernier bloc), pas mesuré par un true-peak-mètre certifié ; sous-estime ~1 dB à fs/4.
- Split M/S à **un pôle** (6 dB/octave) : fuite de bande mesurée (focus 60 Hz : −0,14 à −0,20 dB ; side 60 Hz extrême +0,6 dB ; focus de bande 8 kHz ≈ −3,1 dB au lieu de −4,55 dB).
- **Niveau 3 du Focus Engine (séparation de sources) non intégré** : aucune mesure.
- Le substitut `electronic_voice_bass` est un **mélange synthétique**, pas la chanson commerciale.
- 10 petits matériaux synthétiques + 8 extraits réels de 12 s : le comportement sur d'autres morceaux n'est pas garanti.
- Les chiffres de performance varient fortement d'un run à l'autre sur la VM partagée ; voir §2.3.
