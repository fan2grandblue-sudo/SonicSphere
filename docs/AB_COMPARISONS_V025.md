# Comparaisons A/B — Sonic Sphere v0.25.0-alpha01

**Date :** 29 décembre 2026 (UTC) · **Branche :** `v0.25.0-alpha01` · **Périmètre :** banc reproductible `V025AbComparisonTest` (JVM, hors temps réel, 24 kHz, blocs de 256 échantillons, ticks de contrôle de 50 ms).
**Sorties brutes :** [docs/measurements/v025/](measurements/v025/README.md) (`ab_summary_v025.csv` 126 lignes × 82 colonnes, `ab_direction_v025.csv` 54 lignes, 28 WAV de 10 s dans `wav/`).

> **Aucune écoute humaine n'a été faite pour ce rapport.** Tous les chiffres viennent du banc JVM hors ligne. Le true-peak est **estimé** (Hermite ×4). Le morceau commercial n'est pas disponible : il est remplacé par le scénario synthétique `electronic_voice_bass`. **Aucun Pixel 6a / Android 16, aucun test instrumenté, aucun émulateur.** Les chiffres v0.24 restent dans [AB_COMPARISONS_V024.md](AB_COMPARISONS_V024.md).

## 1. Configurations comparées (7 × 18 matériaux = 126 rendus)

Chaque rendu traverse le vrai chemin : `EngineCore` (étage 2b `MusicSpatialStageV025`, espace, stéréo, dynamique, master, limiteur 0,97) + `SmartEngine` (analyse musicale, directeur v0.25, gardien) avec `atmosphereEnabled = true` (lit SMART 2.0 du style, comme en v0.24 ; aucun cue de scène v0.23/v0.24 n'est déclenché dans ce banc).

| Config (`config`) | Ce qui est actif |
|---|---|
| `original` | PCM d'entrée inchangé (référence, aucun moteur) |
| `director` | **DIRECTOR** : largeur ≤ 0,16, profondeur ≤ 0,10, sphérique ≤ 0,06, réverb ≤ 0,03, basses ±0,4 dB, **aucun focus** |
| `cinematic` | **CINEMATIC** : largeur / profondeur / sphérique / basses / réverb ; focus rare et borné (≤ 0,22), pas de focus de bande |
| `dreamscape` | **DREAMSCAPE** : + focus (≤ 0,62) et **focus de bande > 2,5 kHz** (niveau 2) |
| `global_only` | même directive que le style, **seule la composante globale** transmise (largeur, profondeur, sphérique, réverb, basses) |
| `focus_only` | même directive, **seul le focus** transmis (pan equal-power, global ou bande) |
| `bass_only` | même directive, **seules les basses** transmises (Bass Intelligence) |

`only(mask)` sur `SpatialDirectiveV025` : `global_only` = directive CINEMATIC limitée à `COMPONENT_GLOBAL`, `focus_only` = directive DREAMSCAPE limitée à `COMPONENT_FOCUS`, `bass_only` = directive CINEMATIC limitée à `COMPONENT_BASS`.

## 2. Matériaux

| Matériau | Type | Durée | RMS source | Side source | Note |
|---|---|---|---|---|---|
| `electro_dense` | synthétique | 18,0 s | −12,2 dBFS | 0,20 % | électro dense, basses dominantes (sub + low 93,6 %) |
| `electronic_voice_bass` | synthétique | 18,0 s | −14,6 dBFS | 0,10 % | **substitut de la chanson commerciale** (battement + sub + nappe + lead « voix ») |
| `rock` | synthétique | 16,0 s | −20,2 dBFS | 2,75 % | guitares saturées, batterie |
| `pop` | synthétique | 16,0 s | −15,9 dBFS | 0,04 % | mix pop quasi mono |
| `orchestral` | synthétique | 20,0 s | −15,4 dBFS | 1,01 % | tutti orchestral |
| `acoustic` | synthétique | 16,0 s | −25,2 dBFS | 0,42 % | guitare + voix douce |
| `piano_calme` | synthétique | 20,0 s | −28,5 dBFS | 0,40 % | piano seul, silences internes (200 ms) |
| `basses_tres_presentes` | synthétique | 16,0 s | −10,9 dBFS | 0,00 % | basses très présentes (low 96,8 %), côté ~0 |
| `voix_dominante` | synthétique | 16,0 s | −14,5 dBFS | 0,01 % | voix dominante |
| `instruments_separes` | synthétique | 16,0 s | −17,9 dBFS | 0,92 % | instruments séparés dans le temps (et équilibre L/R 1,26 dB) |
| `real_calm_piano` | extrait réel libre | 12,0 s | −32,3 dBFS | 24,5 % | piano très doux, **déjà large** |
| `real_melancholic_nocturne` | extrait réel libre | 12,0 s | −22,5 dBFS | 15,1 % | nocturne |
| `real_epic_orchestra` | extrait réel libre | 12,0 s | −26,6 dBFS | 4,6 % | orchestre épique |
| `real_dynamic_orchestra` | extrait réel libre | 12,0 s | −20,9 dBFS | 6,0 % | orchestre dynamique |
| `real_voice_choir` | extrait réel libre | 12,0 s | −19,2 dBFS | 6,8 % | chœur |
| `real_electronic_dense` | extrait réel libre | 12,0 s | −14,5 dBFS | 2,6 % | **source à 0,00 dBFS** |
| `real_wide_stereo_electronic` | extrait réel libre | 12,0 s | −9,5 dBFS | 11,0 % | stéréo large |
| `real_wide_decay_stereo` | extrait réel libre | 12,0 s | −13,6 dBFS | 11,2 % | décroissance large (réverbérante) |

Extraits réels : 24 kHz, crédits dans [docs/measurements/v021/manifest.json](measurements/v021/manifest.json).

## 3. Synthèse par configuration (18 matériaux chacun)

| Config | Appliqué (% ticks) | Veto gardien (% ticks) | ΔRMS sortie vs source | Δ équilibre (dB) | Δ side (points) | Crête sortie | True-peak estimé | Δ bande voix |
|---|---|---|---|---|---|---|---|---|
| `original` | — | — | 0,00 | 0,00 | 0,00 | −16,04…0,00 dBFS | −16,03…**+0,56** dBTP | 0,00 |
| `director` | 39,2–98,6 | 0–58,7 | −0,16…0,00 dB | −0,24…+0,06 | −0,29…+1,11 | −16,01…−0,26 | −16,00…+0,15 | −0,24…+0,23 |
| `cinematic` | 38,1–98,6 | 0–59,8 | −0,34…+0,03 dB | −1,16…+0,37 | +0,02…+4,56 | −15,91…−0,26 | −15,90…+0,12 | −0,28…+0,60 |
| `dreamscape` | 38,1–98,6 | 0–59,8 | −0,40…+0,04 dB | −1,75…+0,18 | +0,03…+3,93 | −15,84…−0,26 | −15,83…+0,27 | −0,67…+0,52 |
| `global_only` | 38,1–98,6 | 0–59,8 | −0,32…+0,03 dB | −1,16…+0,37 | +0,02…+4,56 | −15,94…−0,26 | −15,94…+0,17 | −0,28…+0,60 |
| `focus_only` | 7,9–98,6 | 0–89,9 | −0,14…0,00 dB | **−0,07…+0,27** | **−0,11…+0,07** | −16,03…−0,26 | −16,03…+0,29 | 0,00…+0,02 |
| `bass_only` | 45,5–98,6 | 0–52,4 | −0,13…+0,01 dB | **0,00…+0,03** | −0,10…0,00 | −16,01…−0,26 | −16,01…+0,27 | −0,19…0,00 |

Lecture :
- **`original`** : le true-peak estimé de `real_electronic_dense` (source écrêtée à 0,00 dBFS) atteint +0,56 dBTP (crête inter-échantillon de la source elle-même) ; toutes les sorties traitées passent par le limiteur 0,97 de `EngineCore` et redescendent à ≤ +0,27 dBTP.
- **Focus seul** : n'altère ni le niveau (−0,14 dB max), ni le ton (Δ aigus ±0,02 dB), ni l'énergie latérale (±0,11 pt) ; il ne déplace que l'équilibre L/R (**−0,07…+0,27 dB** en moyenne par matériau).
- **Basses seules** : équilibre inchangé (≤ 0,03 dB), bande basse +1,96 pt au plus, aigus −0,28 dB au plus (compensation du rider RMS).
- **CINÉMATIQUE ≈ global seul** : le focus apporté par CINÉMATIQUE est marginal (≤ 0,17) ; **DREAMSCAPE se distingue** par le focus (jusqu'à 0,54) et le focus de bande.

## 4. Résultats par matériau et par style

### 4.1 DIRECTOR

| Matériau | Appliqué % | Veto % | ΔRMS dB | Δ équilibre dB | Δ side pt | Δ aigus dB | True-peak dBTP | Silence max |
|---|---|---|---|---|---|---|---|---|
| `electro_dense` | 98,6 | 0,0 | −0,05 | −0,15 | 0,08 | −0,56 | −1,28 | 2,7 ms |
| `electronic_voice_bass` | 98,6 | 0,0 | −0,01 | −0,04 | 0,04 | 0,02 | −1,15 | 2,7 ms |
| `rock` | 77,3 | 0,0 | −0,06 | 0,01 | 0,05 | −0,31 | −1,20 | 2,7 ms |
| `pop` | 95,2 | 0,0 | −0,05 | −0,02 | 0,02 | −0,09 | −1,16 | 2,7 ms |
| `orchestral` | 98,4 | 0,0 | −0,01 | 0,03 | 0,03 | −0,24 | −3,18 | 2,7 ms |
| `acoustic` | 95,2 | 0,0 | 0,00 | 0,03 | −0,02 | −0,06 | −12,51 | 2,7 ms |
| `piano_calme` | 80,3 | 0,0 | −0,00 | −0,00 | 0,00 | −0,03 | −14,64 | 202,7 ms |
| `basses_tres_presentes` | 98,4 | 0,0 | −0,04 | −0,24 | 0,03 | −0,78 | −1,30 | 2,7 ms |
| `voix_dominante` | 95,2 | 0,0 | −0,01 | 0,01 | 0,01 | −0,11 | −1,37 | 2,7 ms |
| `instruments_separes` | 95,2 | 0,0 | −0,06 | −0,23 | 0,10 | 0,03 | −7,48 | 2,7 ms |
| `real_calm_piano` | 60,3 | 37,6 | 0,00 | −0,01 | −0,29 | −0,04 | −16,00 | 2,7 ms |
| `real_melancholic_nocturne` | 77,2 | 20,6 | 0,00 | 0,06 | −0,14 | −0,03 | −3,03 | 2,7 ms |
| `real_epic_orchestra` | 92,6 | 0,0 | −0,03 | 0,04 | 0,14 | −0,08 | −8,96 | 2,9 ms |
| `real_dynamic_orchestra` | 92,1 | 0,0 | −0,01 | 0,01 | −0,03 | −0,12 | −3,26 | 2,7 ms |
| `real_voice_choir` | 97,9 | 0,0 | −0,01 | 0,04 | 0,03 | −0,08 | −1,90 | 2,7 ms |
| `real_electronic_dense` | 88,4 | 0,0 | −0,16 | 0,02 | 0,05 | −0,10 | 0,15 | 18,6 ms |
| `real_wide_stereo_electronic` | 97,9 | 0,0 | −0,04 | 0,04 | 1,11 | 0,03 | −0,22 | 2,7 ms |
| `real_wide_decay_stereo` | 39,2 | 58,7 | −0,04 | 0,03 | 0,80 | −0,05 | −0,26 | 2,7 ms |

### 4.2 CINEMATIC

| Matériau | Appliqué % | Veto % | Focus % | ΔRMS dB | Δ équilibre dB | Δ side pt | True-peak dBTP | Silence max |
|---|---|---|---|---|---|---|---|---|
| `electro_dense` | 98,6 | 0,0 | 0,0 (0,0) | −0,01 | −1,02 | 1,10 | −1,03 | 2,7 ms |
| `electronic_voice_bass` | 98,6 | 0,0 | 8,8 (0,0) | −0,00 | 0,01 | 0,30 | −1,38 | 2,7 ms |
| `rock` | 77,3 | 0,0 | 0,0 (0,0) | −0,34 | 0,06 | 0,25 | −1,57 | 2,7 ms |
| `pop` | 95,2 | 0,0 | 1,2 (0,0) | −0,09 | 0,02 | 0,09 | −1,53 | 2,7 ms |
| `orchestral` | 98,4 | 0,0 | 0,0 (0,0) | −0,01 | 0,06 | 0,53 | −3,85 | 2,7 ms |
| `acoustic` | 95,2 | 0,0 | 0,0 (0,0) | −0,03 | 0,05 | 0,02 | −12,65 | 2,7 ms |
| `piano_calme` | 80,3 | 0,0 | 0,0 (0,0) | −0,01 | 0,01 | 0,12 | −14,41 | 202,7 ms |
| `basses_tres_presentes` | 98,4 | 0,0 | 0,0 (0,0) | 0,03 | −1,16 | 0,88 | −0,26 | 2,7 ms |
| `voix_dominante` | 95,2 | 0,0 | 0,0 (0,0) | −0,06 | 0,04 | 0,05 | −1,47 | 2,7 ms |
| `instruments_separes` | 95,2 | 0,0 | 0,0 (0,0) | −0,16 | 0,37 | 0,74 | −7,18 | 2,7 ms |
| `real_calm_piano` | 56,6 | 41,3 | 0,0 (0,0) | 0,01 | −0,06 | 0,32 | −15,90 | 2,7 ms |
| `real_melancholic_nocturne` | 77,2 | 20,6 | 0,0 (0,0) | −0,01 | 0,10 | 0,58 | −2,92 | 2,7 ms |
| `real_epic_orchestra` | 92,6 | 0,0 | 0,0 (0,0) | −0,02 | −0,04 | 0,40 | −8,94 | 2,9 ms |
| `real_dynamic_orchestra` | 92,1 | 0,0 | 0,0 (0,0) | −0,01 | −0,01 | 0,26 | −3,26 | 2,7 ms |
| `real_voice_choir` | 97,9 | 0,0 | 0,0 (0,0) | −0,02 | −0,04 | 0,58 | −1,94 | 2,7 ms |
| `real_electronic_dense` | 88,4 | 0,0 | 0,0 (0,0) | −0,18 | 0,03 | 0,28 | 0,12 | 18,6 ms |
| `real_wide_stereo_electronic` | 97,9 | 0,0 | 0,0 (0,0) | −0,09 | −0,09 | 4,56 | −0,16 | 2,7 ms |
| `real_wide_decay_stereo` | 38,1 | 59,8 | 0,0 (0,0) | −0,07 | −0,11 | 3,10 | −0,16 | 2,7 ms |

### 4.3 DREAMSCAPE

| Matériau | Appliqué % | Veto % | Focus % (bande %) | ΔRMS dB | Δ équilibre dB | Δ side pt | True-peak dBTP | Silence max |
|---|---|---|---|---|---|---|---|---|
| `electro_dense` | 98,6 | 0,0 | 98,6 (15,9) | −0,08 | −0,73 | 1,07 | −1,54 | 2,7 ms |
| `electronic_voice_bass` | 98,6 | 0,0 | 38,2 (15,9) | −0,03 | −0,20 | 0,32 | −1,10 | 2,7 ms |
| `rock` | 77,3 | 0,0 | 6,0 (0,0) | −0,40 | 0,04 | 0,23 | −1,70 | 2,7 ms |
| `pop` | 95,2 | 0,0 | 23,9 (12,0) | −0,08 | −0,05 | 0,09 | −1,19 | 2,7 ms |
| `orchestral` | 98,4 | 0,0 | 76,8 (50,0) | −0,02 | −0,65 | 1,22 | −2,57 | 2,7 ms |
| `acoustic` | 95,2 | 0,0 | 9,2 (0,0) | 0,00 | −0,03 | 0,03 | −12,55 | 2,7 ms |
| `piano_calme` | 80,3 | 0,0 | 1,0 (0,0) | −0,02 | −0,22 | 0,08 | −14,60 | 202,7 ms |
| `basses_tres_presentes` | 98,4 | 0,0 | 98,4 (8,0) | 0,04 | −1,66 | 0,87 | −0,49 | 2,7 ms |
| `voix_dominante` | 95,2 | 0,0 | 2,8 (0,0) | −0,02 | −0,05 | 0,06 | −1,41 | 2,7 ms |
| `instruments_separes` | 95,2 | 0,0 | 95,2 (74,9) | −0,20 | −1,75 | 1,24 | −7,93 | 2,7 ms |
| `real_calm_piano` | 58,2 | 39,7 | 0,0 (0,0) | 0,02 | −0,09 | 0,12 | −15,83 | 2,7 ms |
| `real_melancholic_nocturne` | 75,7 | 22,2 | 3,2 (0,0) | 0,02 | −0,03 | 0,27 | −3,15 | 2,7 ms |
| `real_epic_orchestra` | 92,6 | 0,0 | 6,3 (0,0) | −0,03 | 0,02 | 0,36 | −8,92 | 2,9 ms |
| `real_dynamic_orchestra` | 92,1 | 0,0 | 7,9 (0,0) | −0,04 | −0,05 | 0,81 | −3,23 | 2,7 ms |
| `real_voice_choir` | 97,9 | 0,0 | 7,4 (0,0) | −0,02 | −0,00 | 0,49 | −2,02 | 2,7 ms |
| `real_electronic_dense` | 88,4 | 0,0 | 20,6 (3,7) | −0,19 | −0,01 | 0,29 | 0,27 | 18,6 ms |
| `real_wide_stereo_electronic` | 97,9 | 0,0 | 97,9 (1,1) | −0,13 | −0,10 | 3,93 | −0,15 | 2,7 ms |
| `real_wide_decay_stereo` | 38,1 | 59,8 | 38,1 (1,1) | −0,08 | 0,18 | 1,75 | −0,04 | 2,7 ms |

* `piano_calme` contient des silences internes de 200 ms dans la source (identique en `original`).

### 4.4 Ce que les tableaux montrent

- **Les trois identités agissent réellement sur la musique** : ticks appliqués 38–99 % (le reste = observation initiale 1,2 s, calme, veto largeur sur matériaux déjà larges) ; largeur max 0,14 (DIRECTOR) / 0,73 (CINEMATIC) / 0,54 (DREAMSCAPE) ; profondeur max 0,10 / 0,46 / 0,50 ; sphérique max 0,06 / 0,63 / 0,70 ; basses max 0,40 / 1,00 / 0,83 dB.
- **DREAMSCAPE est le seul à déplacer l'image** : focus actif jusqu'à 98,6 % des ticks, **focus de bande > 2,5 kHz jusqu'à 74,9 %** (`instruments_separes` : 74,9 ; `orchestral` : 50,0 ; `electro_dense` : 15,9) ; CINEMATIC : focus ≤ 8,8 % et aucun focus de bande ; DIRECTOR : 0.
- **Niveau tenu** : |ΔRMS| ≤ 0,40 dB sur les 54 rendus des 3 styles (rider RMS 0,6 s) ; crête de sortie ≤ −0,26 dBFS partout.
- **Équilibre** : sur les 8 extraits réels, |Δ équilibre| ≤ 0,11 dB (CINÉMATIQUE) et ≤ 0,18 dB (DREAMSCAPE), ≤ 0,24 dB (DIRECTOR). Les écarts plus grands sont sur des **matériaux synthétiques** : `basses_tres_presentes` (CINÉ −1,16 / DREAM −1,66 dB) et `electro_dense` (−1,02 / −0,73 dB) — queue de réverbération `ReverbUnit` dont les peignes L/R sont décalés de 23 échantillons, énergétiquement asymétrique sur une tonalité grave stationnaire — et `instruments_separes` en DREAMSCAPE (−1,75 dB, focus actif 95 % du temps, pan equal-power des médiums). La dérive lissée mesurée reste ≤ 2,73 dB (seuil de veto 3,5 dB, jamais atteint).
- **Largeur** : sur les extraits réels déjà larges, le side augmente de +4,56 pt au plus (`real_wide_stereo_electronic` CINÉ, 11,0 → 15,6 %) ; le gardien annule la largeur dès que le side dépasse 38 % (voir §5).
- **Silence** : run le plus long sans signal = 202,7 ms (`piano_calme`, silences de la source) ; 18,6 ms pour `real_electronic_dense` ; 2,7–2,9 ms partout ailleurs → **aucune coupure ajoutée**.

## 5. Le gardien qualité dans le banc A/B

Causes de veto comptées sur les **126 rendus** (colonnes `guard_clip_ticks`, `guard_tp_ticks`, `guard_rms_ticks`, `guard_rest_ticks`, `guard_width_ticks`, `guard_focus_ticks`, `guard_bass_ticks`) :

| Cause | Ticks | Détail |
|---|---|---|
| Crête de sortie > 0,999 FS | **6** | `real_electronic_dense` (source déjà à 0,00 dBFS), uniquement dans les configs `*_only` (0 tick dans les 3 styles) |
| True-peak estimé > +1,5 dBTP | 0 | — |
| ΔRMS (lissé τ 0,4 s) > 1,8 dB | 0 | max mesuré 1,46 dB |
| Δ reste (bande > 180 Hz) > 2,2 dB | 0 | max mesuré 2,02 dB |
| Énergie latérale > 38 % | **1 484** | matériaux déjà larges : `real_wide_decay_stereo` 663 ticks, `real_calm_piano` 581, `real_melancholic_nocturne` 132, `real_dynamic_orchestra` 45, `real_wide_stereo_electronic` 37, autres ≤ 8 (toutes configs ; **730** dans les 3 styles) |
| Dérive d'équilibre > 3,5 dB | 0 | max lissé 2,73 dB |
| Δ basses > 1,8 dB | 0 | max mesuré 1,68 dB |

- Veto = 900 ms de neutre par tick dur, 500 ms après 3 ticks souples : sur `real_wide_decay_stereo` (side source 11 % mais réverbérant), le traitement n'est appliqué que 38–39 % du temps ; sur `real_calm_piano` (side source 24,5 %), 57–60 % ; sur `real_melancholic_nocturne`, 76–77 % ; `real_wide_stereo_electronic` reste à 98 % (1 à 13 ticks souples, jamais 3 consécutifs → aucun veto).
- **Aucun** tick de veto pour ΔRMS, Δ reste, Δ basses, dérive ou true-peak.
- Trim de crête actif sur 154 blocs (DIRECTOR), 323 (CINÉMATIQUE), 321 (DREAMSCAPE) ; réductions d'effet (`guardScale`) 0 / 40 / 57 blocs ; blocs neutres 208 / 164 / 186 (hors observation initiale).
- Sur `basses_tres_presentes` et `electro_dense`, le veto est **nul** (98,4–98,6 % de ticks appliqués) : la mesure des bandes sur signaux reconstruits a supprimé l'artefact qui annulait le traitement (voir [TEST_REPORT_V025.md](TEST_REPORT_V025.md) §5).

## 6. Différence entre rendus (WAV 16 bits, 10 s, 24 kHz)

Écart relatif d'énergie `10·log10(Σ(sortie − référence)² / Σ(référence²))` : plus il est **négatif**, plus le rendu est proche de la référence. Les sorties traitées par `EngineCore` sont retardées de **64 échantillons** par le limiteur look-ahead existant (2,7 ms à 24 kHz) ; `original` est le PCM brut, la comparaison est alignée de 64 échantillons.

| Matériau | DIRECTOR | CINEMATIC | DREAMSCAPE | global seul | focus seul | basses seules |
|---|---|---|---|---|---|---|
| `electro_dense` | −26,7 dB | −14,4 dB | −13,3 dB | −14,4 dB | −32,8 dB | **−331,9 dB (identique)** |
| `electronic_voice_bass` | −26,6 dB | −17,5 dB | −17,3 dB | −17,5 dB | −34,1 dB | **−329,7 dB (identique)** |
| `orchestral` | −27,6 dB | −15,4 dB | −13,7 dB | −16,2 dB | −41,8 dB | −25,4 dB |
| `piano_calme` | −33,9 dB | −26,9 dB | −26,5 dB | −27,3 dB | −62,8 dB | −42,7 dB |

- **Paires** (mélange mono, même alignement) : DIRECTOR/CINEMATIC −16,4…−30,4 dB ; DIRECTOR/DREAMSCAPE −16,9…−29,2 dB ; CINEMATIC/DREAMSCAPE **−13,1…−28,1 dB** → les trois identités produisent des **échantillons différents**.
- **`basses seules` sur `electro_dense` et `electronic_voice_bass`** : identique à l'original (écart −330 dB = quantification 16 bits) — les basses y sont lourdes, Bass Intelligence n'applique **aucun gain** : le chemin neutre est bit-exact.
- Origine de l'écart CINÉMATIQUE/DREAMSCAPE vs `global_only` : le focus (et le focus de bande) ; sur `orchestral`, DREAMSCAPE (−13,7) diffère de `global_only` (−16,2) et de CINÉMATIQUE (−15,4).

## 7. Ce que ces chiffres ne démontrent pas

- Que le traitement est **perceptible et agréable** à l'oreille : aucune écoute n'a eu lieu. Les mesures prouvent que les échantillons changent, que les 3 styles diffèrent, que le focus et le focus de bande déplacent réellement l'image, que le niveau et la crête sont tenus — pas la qualité artistique ressentie.
- Que le comportement sur d'autres morceaux que ces 18 matériaux est identique (seuils du directeur et du gardien calés sur ce banc).
- Que le comportement temps réel sur Pixel 6a / Android 16 est tenu : mesures JVM sur VM partagée ([measurements/v025/README.md](measurements/v025/README.md) §2.4).
- Que le substitut `electronic_voice_bass` représente la chanson commerciale.
- Que la séparation de sources (niveau 3) fonctionne : elle n'est **pas intégrée** (étude seule).
