# Comparaisons A/B V0.30 / V0.31 / V0.32

## 1. Protocole

- **Banc :** JVM desktop, 48 kHz, blocs de 256 échantillons, `V032Chain` (vrai chemin `SmartEngine → EngineCore → MusicSpatialStageV030/V031/V032 → limiteur look-ahead 0.97`).
- **Matériaux (16) :** `structured_track`, `voice_only`, `hot_bass_voice`, `bass_drop_voice`, `powerful_bass`, `brickwall_pop`, `compressed_mix`, `electronic_dense`, `wide_stereo_electronic`, `calm_piano`, `calm_pad`, `melancholic_nocturne`, `fast_percussion`, `dynamic_pop`, `instrumental_groove`, `sudden_transitions` (synthétiques / substituts, aucun morceau commercial).
- **Versions (3) :** v0.30, v0.31, v0.32. **Modes (3) :** DIRECTOR, CINEMATIC, DREAMSCAPE. **Rendus :** 16 × 3 × 3 = **144**, 8 s chacun (1 152 s d'audio).
- **Directive :** chaque version reçoit ses propres directives du directeur (V030, V031 ou V032) ; le même matériau et le même flux d'analyse `smart.analyze` alimentent les trois.
- **Fichiers :** `docs/measurements/v032/ab_v032.csv` (144 lignes, 67 colonnes), `mode_differences_v032.csv` (9 lignes), `guard_summary_v032.csv` (48 lignes V032), `performance_v032.csv`, `memory_v032.csv`, `distortion_v032.csv` (18 lignes), `wav/` (32 WAV PCM 48 kHz 16 bits), `scripts/analysis_v032.py`.
- **Aucune écoute humaine, aucun Pixel 6a.** Les WAV sont fournis pour une écoute ultérieure ; ils sont normalisés à 0,10 RMS (−20 dBFS), crête ≤ 0,98.

## 2. Synthèse par version et mode (moyenne 16 items, sauf pires cas)

| Version | Mode | Voix p05 (dB) | Pas voix max (dB) | GR moy (dB) | GR max moy (dB) | Crête pré-lim. moy (FS) | Wet efficace moy (dB) | Wet pire (dB) | Reste moy (dB) | Reste pire (dB) | Texte min | Tasseur actif | Δ sub (dB) | Δ 60–180 (dB) | Dry |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| v030 | DIRECTOR | −0,830 | 1,82 | 0,47 | 1,60 | 0,999 | 0,00 | 0,00 | 0,000 | 0,00 | 1,00 | 0,0 % | −0,47 | −0,52 | 0,786 |
| v030 | CINEMATIC | −1,012 | 2,42 | 0,50 | 1,76 | 1,035 | 0,00 | 0,00 | 0,000 | 0,00 | 1,00 | 0,0 % | −0,50 | −0,57 | 0,698 |
| v030 | DREAMSCAPE | −1,114 | 2,77 | 0,49 | 1,80 | 1,043 | 0,00 | 0,00 | 0,000 | 0,00 | 1,00 | 0,0 % | −0,51 | −0,58 | 0,611 |
| v031 | DIRECTOR | −1,209 | 1,96 | 0,27 | 1,17 | 0,918 | −2,26 | −2,06 | 0,000 | 0,00 | 1,00 | 17,3 % | −0,39 | −0,49 | 0,733 |
| v031 | CINEMATIC | −1,829 | 3,19 | 0,26 | 1,27 | 0,951 | −2,26 | −2,15 | 0,000 | 0,00 | 1,00 | 17,3 % | −0,39 | −0,57 | 0,439 |
| v031 | DREAMSCAPE | −2,065 | 3,61 | 0,26 | 1,26 | 0,948 | −2,63 | −2,57 | 0,000 | 0,00 | 1,00 | 17,3 % | −0,41 | −0,56 | 0,448 |
| **v032** | **DIRECTOR** | **−1,011** | **1,86** | 0,31 | **0,93** | **0,883** | **−0,51** | **−0,45** | −0,041 | −0,87 | 0,88 | **7,6 %** | −0,39 | −0,47 | 0,769 |
| **v032** | **CINEMATIC** | **−1,115** | **2,74** | 0,33 | **1,04** | **0,907** | **−0,58** | **−0,52** | −0,073 | −1,24 | 0,87 | **7,6 %** | −0,41 | −0,53 | 0,541 |
| **v032** | **DREAMSCAPE** | **−1,096** | **3,11** | 0,33 | **1,01** | **0,908** | **−0,64** | **−0,57** | −0,069 | −1,19 | 0,87 | **7,6 %** | −0,43 | −0,52 | 0,546 |

Colonnes « Wet efficace moy » = réduction efficace moyenne de la puissance wet par le garde-fou (`wet_guard_max_red_db`, 0 pour V030) ; « Wet pire » = `wet_guard_min_db` (pire réduction d'un rendu, moyenne des items) ; « Reste » = protecteur du bus reste V032 (GR moyen cumulé / pire GR d'un rendu, moyenne des items) ; « Texte min » = trim minimum de la texture (moyenne des items, V032) ; Δ = sortie − entrée.

### Pires cas globaux (un rendu parmi 144)

| Indicateur | V030 | V031 | V032 |
|---|---|---|---|
| Crête pré-limiteur max | 2,03 FS | 1,762 FS | **1,703 FS** |
| GR limiteur max | 6,42 dB | 5,18 dB | **4,89 dB** |
| GR limiteur moyenne max | 4,54 dB | 2,76 dB | 3,27 dB |
| Garde-fou wet pire | — | −6,02 dB | **−2,13 dB** |
| Protecteur reste pire | — | — | −6,15 dB |
| Crête de sortie max | 0,970 FS | 0,970 FS | 0,970 FS |
| Écrêtage dur | 0 | 0 | **0** |

## 3. Voix : récupération V032

| Écart de voix p05 | DIRECTOR | CINEMATIC | DREAMSCAPE |
|---|---|---|---|
| V032 − V031 | **+0,199 dB** | **+0,714 dB** | **+0,969 dB** |
| V032 − V030 | −0,181 dB | −0,103 dB | **+0,018 dB** |
| V031 − V030 | −0,379 dB | −0,817 dB | −0,951 dB |
| Pas vocal max : V032 − V031 | −0,10 dB | −0,45 dB | −0,50 dB |
| Δ bande voix min (étage) : V032 vs V031 | −0,371 vs −0,487 dB | −0,421 vs −0,968 dB | −0,432 vs −1,080 dB |
| Δ bande voix brute 300–3400 Hz (moyenne) V032 | +0,228 dB | +0,495 dB | +0,659 dB |

Détail par matériau (CINEMATIC, voix p05) :

| Matériau | V030 | V031 | V032 | Écart V032 − V030 |
|---|---|---|---|---|
| `voice_only` | +0,04 | −1,28 | −0,65 | −0,69 |
| `compressed_mix` | −5,31 | −6,26 | −5,98 | −0,67 |
| `hot_bass_voice` | +0,02 | −2,48 | −0,63 | −0,65 |
| `bass_drop_voice` | +0,03 | −1,23 | −0,36 | −0,39 |
| `brickwall_pop` | −1,94 | −3,18 | −2,26 | −0,32 |
| `fast_percussion` | +0,32 | −0,59 | +0,11 | −0,21 |
| `melancholic_nocturne` | −0,74 | −0,90 | −0,85 | −0,11 |
| `wide_stereo_electronic` | −1,53 | −2,52 | −1,63 | −0,10 |
| `calm_piano` | −0,19 | −0,55 | −0,26 | −0,07 |
| `powerful_bass` | −0,39 | −0,47 | −0,41 | −0,02 |
| `sudden_transitions` | −1,60 | −2,92 | −1,56 | +0,04 |
| `calm_pad` | −0,53 | −0,65 | −0,41 | +0,12 |
| `structured_track` | −0,26 | −0,35 | −0,03 | +0,23 |
| `dynamic_pop` | −0,43 | −0,47 | −0,11 | +0,32 |
| `instrumental_groove` | −0,50 | −1,02 | −0,12 | +0,38 |
| `electronic_dense` | −3,19 | −4,40 | −2,69 | +0,50 |

## 4. Progrès spatiaux V031 préservés

| Indicateur (moyenne 16 items) | V031 DIR / CINE / DREAM | V032 DIR / CINE / DREAM |
|---|---|---|
| `az_abs` | 0,076 / 0,172 / 0,162 | **0,076 / 0,172 / 0,162** (identiques) |
| `mean_orbit` | 0,595 / 0,787 / 0,761 | **0,595 / 0,787 / 0,761** (identiques) |
| `mean_wide` | 0,325 / 0,365 / 0,335 | **0,325 / 0,365 / 0,335** (identiques) |
| `mean_air` | 0,084 / 0,191 / 0,267 | **0,084 / 0,191 / 0,267** (identiques) |
| Gestes distincts | 3,81 / 5,25 / 4,94 | identiques |
| Changements de geste | 4,75 / 6,50 / 5,81 | identiques |
| Durée moyenne d'un geste | 1,95 / 1,28 / 1,50 s | identiques |
| `side_out_pct` | 16,02 / 20,38 / 21,54 % | 16,64 / 20,41 / 21,63 % (écart ≤ 0,62 pt) |
| `corr_out` | 0,681 / 0,595 / 0,571 | 0,669 / 0,591 / 0,568 (écart ≤ 0,012) |
| `usable_pct` | 99,2 % | 99,2 % |
| `max_peak` moyen | 0,756 / 0,774 / 0,773 FS | 0,757 / 0,767 / 0,770 FS |
| |balance| moyenne | 0,574 / 0,829 / 0,813 dB | 0,559 / 0,804 / 0,759 dB |

Les directives sont identiques à V031 ; les seuls écarts stéréo viennent de l'unité binaurale V032 (profil porteur voix) et de `midWetScale`.

## 5. Performance et mémoire (JVM desktop, 144 rendus)

| Config | V030 moyenne (× temps réel) | V031 moyenne | V032 moyenne | Pire item V032 |
|---|---|---|---|---|
| DIRECTOR | 22,3 | 23,4 | **20,6** | 11,2 |
| CINEMATIC | 26,3 | 24,8 | **21,1** | 11,5 |
| DREAMSCAPE | 29,3 | 27,0 | **24,4** | 15,1 |

V032 est ~12–15 % plus coûteux que V031 en temps réel moyen, du même ordre que V030. (Avant le découpage de `process` en sous-méthodes, la chaîne V032 tombait à 4,6× temps réel ; voir [AUDIT_V032.md](AUDIT_V032.md) §3.) `memory_v032.csv` : delta de tas JVM −62,7 Mo après 144 rendus (GC), **pas** une RSS Android.

## 6. WAV fournis (32 fichiers, `docs/measurements/v032/wav/`)

- 6 originaux : `structured_track`, `hot_bass_voice`, `electronic_dense`, `brickwall_pop`, `voice_only`, `powerful_bass`.
- 18 rendus V032 : ces 6 items × 3 modes.
- 8 rendus V031 de référence : ces 6 items en DREAMSCAPE + `brickwall_pop` et `hot_bass_voice` en CINEMATIC.
- Aucun WAV V030 dans ce dossier (les WAV V030/V031 restent dans `docs/measurements/v030/` et `v031/`). Niveau égalisé à 0,10 RMS (−20 dBFS), crête ≤ 0,98.

## 7. Protocole d'écoute suggéré (non réalisé)

1. Écouter les paires `*_original.wav` vs `*_v032_dreamscape.wav` sur `hot_bass_voice`, `voice_only`, `brickwall_pop`.
2. Comparer `*_v031_dreamscape.wav` vs `*_v032_dreamscape.wav` : la voix doit paraître plus stable et moins « pompée » sur `hot_bass_voice` et `voice_only` ; l'ampleur spatiale doit rester perceptiblement équivalente.
3. Comparer les 3 modes V032 d'un même item (`brickwall_pop`, `structured_track`) : DIRECTOR plus sage, CINEMATIC ample, DREAMSCAPE organique.
4. Confirmer sur un appareil réel (Pixel 6a / Android 16) et sur les morceaux habituels (non disponibles ici : « I Really Want to Stay at Your House », « Hikaru Nara », « Black Sorrow »).
