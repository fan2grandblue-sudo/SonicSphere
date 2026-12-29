# Mesures — Sonic Sphere v0.26.0-alpha01

**Date :** 29 décembre 2026 (UTC) · **Branche :** `v0.26.0-alpha01` · **Commit de code :** voir [docs/releases/v0.26.0-alpha01.md](../../releases/v0.26.0-alpha01.md)
**Nature :** sorties du banc JVM hors ligne (`V026AbComparisonTest`), run du 29/12/2026 ≈ 06:33–06:38 UTC (le même run que la suite complète `testDebugUnitTest`). PCM 24 kHz (blocs de 256 échantillons, ticks de 50 ms). **Aucune écoute humaine, aucun Pixel 6a / Android 16, aucun test instrumenté ni émulateur.** Les morceaux « Hikaru Nara » et « I Really Want to Stay at Your House » **n'ont pas été testés** (non disponibles) : 6 substituts synthétiques + 8 extraits libres.

> **Activité technique mesurée ≠ perception validée.** Les CSV et les WAV de ce dossier prouvent que les échantillons changent, dans le sens attendu et dans des proportions mesurées (largeur, profondeur, position binaurale ITD/ILD/ombre de tête, mouvement du champ, basses jamais augmentées, niveau et crêtes tenus). Ils ne disent **rien** de ce que l'oreille perçoit : ni la perceptibilité, ni le naturel, ni l'agrément. Cette validation demande la campagne d'écoute de [docs/PIXEL6A_VALIDATION_V026.md](../../PIXEL6A_VALIDATION_V026.md).

> Les mesures v0.25 dans [../v025/](../v025/README.md) sont conservées intactes pour comparaison (réécrites par l'ancienne suite puis restaurées via `git checkout`).

## 1. Fichiers (20 fichiers + 16 WAV)

| Fichier | Lignes | Contenu |
|---|---|---|
| [ab_summary_v026.csv](ab_summary_v026.csv) | 112 (× 65 colonnes) | Banc A/B : 14 matériaux × 8 configurations (`original`, `director`, `cinematic`, `dreamscape`, `width_only`, `depth_only`, `focus_only`, `bass_only`). Même extrait, même fenêtre (`from_s`, `to_s`), même niveau de source. Source et sortie : RMS, crête, true-peak estimé, équilibre, side %, largeur, corrélation, Δ basse / aigus / bande voix / centre, saut max, silences, finitude. Directeur : ticks, % actifs / neutres / veto, drapeaux largeur, maxima appliqués (largeur, profondeur, \|azimut\|, réverb, spread), % focus aigu, balayage du champ (toute la durée), basses demandées. Télémétrie : side max, corrélation min/moy, dérive, ΔRMS / Δ basses / Δ centre max abs, rapports champ/centre, réflexions/centre, réverb/centre, ITD max, crête, trim min, réductions, µs/bloc, temps réel. |
| [ab_modes_v026.csv](ab_modes_v026.csv) | 84 (× 31 colonnes) | 14 matériaux × 6 paires (`original|director`, `original|cinematic`, `original|dreamscape`, `director|cinematic`, `director|dreamscape`, `cinematic|dreamscape`) : résidu brut et **niveau égalisé** (global, et par bande < 180 Hz / 180–1400 Hz / > 1400 Hz), % de trames de 0,5 s où A et B diffèrent de > 1 dB, côté, largeur, corrélation, balayage d'équilibre (normal et aigus), **balayage du champ, fréquence dominante, amplitude à 0,095 Hz**, ΔRMS. Les paires `original|mode` ne sont pas interprétables (latence de 64 échantillons du limiteur non compensée) ; les paires mode↔mode le sont. |
| [motion_v026.csv](motion_v026.csv) | 3 946 | Série par tick de 50 ms dès 0,13 s (789 ticks × 5 configs) pour `original`, `director`, `cinematic`, `dreamscape`, `focus_only` : temps, équilibre large bande et aigus (dB), side %, corrélation, **équilibre du champ** (dB, positif = champ à gauche), **ITD** (µs signés). Les analyses de mouvement (balayage, fréquence dominante) portent sur la série après le démarrage (≥ 2,5 s). |
| [performance_v026.csv](performance_v026.csv) | 112 (× 5 colonnes) | µs/bloc, temps réel ×, nombre de blocs, par matériau × configuration (rendu de la chaîne `EngineCore` + `SmartEngine` à 24 kHz ; `original` non mesuré). |
| `wav/` (16 fichiers) | — | `pop_voice_stereo_{original,director,cinematic,dreamscape,width_only,depth_only,focus_only,bass_only}.wav` et `calm_piano_*` : PCM 16 bits, 24 kHz, stéréo, extraits de 20 s et 19 s à partir de 2,5 s. `original` = PCM brut ; les 3 modes passent par `EngineCore` + `SmartEngine` (limiteur look-ahead : 64 échantillons de retard, 2,7 ms à 24 kHz) ; les 4 composants passent par l'étage seul avec une directive forcée (sans directeur ni gardien). |

## 2. Chiffres clés (extraits des CSV, run du 29/12/2026)

### 2.1 Les 3 modes (42 rendus)

| Config | Actif % | Veto % | Largeur max | Profondeur max | \|azimut\| max | ΔRMS dB | Δ basses dB | Crête sortie dBFS | TP estimé dBTP |
|---|---|---|---|---|---|---|---|---|---|
| `director` | 90,1–98,9 | 0–5,3 | 0,06–0,16 | 0,06–0,12 | **0** | −0,67…+0,02 | −0,98…−0,02 | −15,83…−0,26 | −15,83…+0,27 |
| `cinematic` | 77,1–98,8 | 0–21,3 | 0,14–0,84 | **0,34–0,78** | **0** | −0,90…+0,23 | −1,31…−0,03 | −16,05…−0,26 | −16,05…−0,10 |
| `dreamscape` | 83,0–98,9 | 0–15,4 | 0,12–0,76 | 0,29–0,64 | **0,14–0,64** | −0,83…+0,17 | −1,21…−0,08 | −15,51…−0,26 | −15,51…−0,19 |

- **Veto (42 rendus)** : 151 ticks / 9 300 (1,6 %) — largeur relative à la source (masters déjà larges) et 13 ticks de dérive > 4,5 dB (`calm_piano` DIRECTOR, `wide_stereo_electronic` DIRECTOR) ; aucun veto crête, true-peak, ΔRMS, basses, centre ou saut.
- **CINÉMATIQUE vs DIRECTOR** : Δ largeur supérieur de +2,2 à +4,5 dB sur 9 matériaux, +0,3 à +0,8 dB sur 5 matériaux déjà larges/orchestraux réels ; profondeur max > DIRECTOR + 0,15 sur les 14 ; azimut 0.
- **DREAMSCAPE** : seul mode à déplacer le champ — ITD 39–239 µs (série), balayage du champ 3,2–16,8 dB (série après 2,5 s), fréquence dominante 0,075–0,320 Hz (résolution ≈ 0,1 Hz), amplitude à 0,095 Hz −28,1…+7,2 dB ; focus aigu actif 0–95 % des ticks.
- **Résidus niveau égalisé entre modes** : DIR↔CINE −8,85…−24,0 dB ; DIR↔DREAM −9,54…−26,4 dB ; CINE↔DREAM −10,05…−21,0 dB.
- **Équilibre** : +3,4 à +3,9 dB sur `wide_stereo_electronic` / `wide_decay_stereo` (trim de crête sur master à 0 dBFS), jusqu'à +2,98 dB sur `voice_choir` DIRECTOR, −1,2 à −1,7 dB sur `calm_piano` ; ≤ ±1,5 dB sur les 11 autres matériaux.

### 2.2 Composants isolés (directive forcée, sans directeur ni gardien)

| Config | Δ side pt | Δ largeur dB | Δ basses dB | \|azimut\| max | Balayage du champ dB | ΔRMS dB |
|---|---|---|---|---|---|---|
| `width_only` (largeur 0,80, spread 0,25) | +0,2…+8,7 | +0,2…+23,8 (ou +212 à +228 depuis side 0) | −2,13…−0,03 | 0 | 0 | −1,25…+0,21 |
| `depth_only` (profondeur 0,70, réverb −12,8 dB) | −0,1…+4,8 | −0,0…+21,9 | −1,35…**+0,13** | 0 | 0 | −0,88…+1,04 |
| `focus_only` (azimut ±0,80 sin 0,095 Hz, champ aigu) | −1,6…0,0 | −1,6…+0,1 | −0,20…+0,05 | **0,80** | 2,5–17,0 (13/14 ; 0 sur `narrow_mono`) | −0,26…+0,04 |
| `bass_only` (coupure −1,2 dB si chargé, sinon 0) | −0,6…+0,2 | −0,6…+0,8 | −1,07…0,00 | 0 | 0 | −0,84…0,00 |

### 2.3 Performance (JVM 24 kHz, bloc de 256 éch. = 10,67 ms)

| Config | µs/bloc min–max | Moyenne | Temps réel |
|---|---|---|---|
| DIRECTOR | 55–104 | 69 | ×102–×195 |
| CINEMATIC | 54–120 | 74 | ×89–×196 |
| DREAMSCAPE | 55–174 | 82 | ×61–×194 |
| `width_only` / `depth_only` / `focus_only` / `bass_only` | 15–40 / 24–65 / 13–50 / 0–26 | 24 / 38 / 23 / 6 | ×266–×719 / ×163–×451 / ×213–×831 / ×415–×53 031 |

**VM cloud partagée** : les moyennes varient d'un run à l'autre ; ce n'est pas une mesure Pixel 6a. `V026StageTest.performanceSmoke` (48 kHz) : 90,9 µs/bloc ce run (43–91 µs selon le run), budget 5 333 µs/bloc.

## 3. Limites de ces mesures

- JVM **hors temps réel** (24 kHz) sur VM cloud partagée ; **aucune mesure sur Pixel 6a / Android 16**, aucune écoute humaine.
- True-peak **estimé** (Hermite ×4 sur l'instantané du dernier bloc de 256 échantillons), pas mesuré par un true-peak-mètre certifié ; sous-estime ~1 dB à fs/4.
- **Pas de HRTF mesurée** : position binaurale paramétrique (ILD 1,2 dB à |az| = 1, ITD ≤ 0,42 ms, ombre de tête one-pole 16 → 2,2 kHz sur le canal opposé).
- **Pas de séparation de sources** (niveau 3 = étude).
- Fenêtre d'analyse de 9,5 s pour les extraits réels : la fréquence dominante du mouvement a une résolution ≈ 0,1 Hz ; l'ITD maximale échantillonnée à 50 ms (39–239 µs) sous-estime le pic par bloc (≤ 357 µs en DREAMSCAPE).
- Les préfixes `original|mode` de `ab_modes_v026.csv` ne sont pas interprétables (latence de 64 échantillons du limiteur non compensée) ; seules les paires mode↔mode et les comparaisons de composants (`ab_summary_v026.csv`) le sont.
- **« Hikaru Nara » et « I Really Want to Stay at Your House » n'ont pas été testés** ; 6 matériaux synthétiques + 8 extraits libres de 24 kHz : le comportement sur d'autres morceaux n'est pas garanti.
- Les chiffres de performance varient fortement d'un run à l'autre sur la VM partagée ; voir §2.3.
