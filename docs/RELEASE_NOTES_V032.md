# Notes de version — Sonic Sphere v0.32.0-alpha01

**VOICE-FIRST RECOVERY, DSP STABILITY & INTELLIGENT SPATIAL PROTECTION**
Pré-release de test · 30 décembre 2026 · versionCode 39 · paquet `com.sonicsphere` · Android 10–15 (API 29–35), `arm64-v8a`.

## En bref

La v0.32 récupère la stabilité vocale perdue en v0.31 **sans sacrifier les progrès spatiaux** (20 gestes, 3 modes, mêmes directives qu'en v0.31), allège fortement le garde-fou wet, rend le tasseur de basses sélectif aux transitoires, ajoute une protection de crête look-ahead sur le bus reste avant le limiteur, et coordonne les garde-fous sous un propriétaire unique par tick. Aucune écoute humaine ni validation Pixel 6a : les résultats sont des mesures de banc JVM 48 kHz.

## Ce qui change

### 1. Voix d'abord (`VOICE_FIRST_RECOVERY_V032.md`)

- `BinauralExpansionUnitV032` : **profil porteur voix** dédié à la bande 180–1400 Hz (pan 0,985 conservé, gain oreille proche plafonné ×1,18 au lieu de ×1,389, ombre de tête 17 → 9 kHz, **aucune atténuation de distance ni filtre d'air** sur le mid, élévation 0,40, ITD 0,45 ms × (1 − 0,35·voiceSafe), lissage 32–48 ms, **power matching** borné 0,82–1,22) et **profil ouvert** pour high/air (ITD 0,65 ms × (1 − 0,20·voiceSafe), distance réduite jusqu'à 35 % avec la voix, power matching 0,25 + 0,60 · voiceSafe).
- Confiance voix `voiceSafe` (part d'énergie 180–1400 Hz + ancrage conservateur du directeur) → `midWetScale = 1 − 0,30·voiceSafe` (poids wet du porteur voix jusqu'à 0,70) et budget wet corrigé.
- Hiérarchie 1 voix > 2 basses > 3 reste > 4 wet appliquée par l'étage, l'unité binaurale et le garde-fou.

### 2. Garde-fou wet ciblé (`WET_GUARD_V032.md`)

- Budget wet `orbit² + wide² + air²` (l'orbite comptée une fois), dry **fixe** `sqrt(1 − wetEff)` — jamais de power-complément (le dry ne remonte pas quand le wet baisse).
- Déclencheur 1,06 FS, niveaux progressifs : texture (largeur + air + réverbération) 0,85 → 0,72 → 0,62 → **0,55**, puis high **0,90**, puis voix **0,88** ; attaque 10 ms, relâche 180 ms ; n'agit que si ça baisse le pic.
- Mesuré : réduction efficace moyenne **−0,51 / −0,58 / −0,64 dB** (v0.31 : −2,26 / −2,26 / −2,63), pire cas **−2,13 dB** (v0.31 : −6,02) ; trims high et voix jamais déclenchés sur le banc.

### 3. Basses stables (`BASS_STABILITY_V032.md`)

- Tasseur **sélectif transitoires** : 0,88 FS, plancher 0,82 (−1,72 dB), critère de crête > 2,2 × RMS lente (τ 0,30 s), relâche 20 ms ; actif **7,6 %** des blocs (v0.31 : 17,3 %).
- Rider RMS résolu sur le low **non tassé** : le tassement des basses ne module jamais la voix.
- Δ sub **−0,39 / −0,41 / −0,43 dB** (v0.30 : −0,47 / −0,50 / −0,51) ; Δ 60–180 Hz −0,47 / −0,53 / −0,52 dB (v0.30 : −0,52 / −0,57 / −0,58).

### 4. Crêtes maîtrisées avant le limiteur (`PEAK_PROTECTION_V032.md`)

- **Protecteur look-ahead du bus reste** : plafond 0,84 FS, 32 échantillons, rampe linéaire, relâche 30 ms par échantillon, gain stéréo partagé, basses jamais touchées, 0 allocation.
- Crête pré-limiteur moyenne **0,883 / 0,907 / 0,908 FS** (v0.31 : 0,918 / 0,951 / 0,948 ; v0.30 : 0,999 / 1,035 / 1,043), max **1,703 FS** (v0.31 : 1,762 ; v0.30 : 2,03).
- GR limiteur max moyenne **0,93 / 1,04 / 1,02 dB** (v0.31 : 1,17 / 1,27 / 1,26 ; v0.30 : 1,61 / 1,76 / 1,80), max globale **4,89 dB** (v0.31 : 5,18 ; v0.30 : 6,42) ; GR moyenne 0,311 / 0,333 / 0,333 dB (v0.31 : 0,270 / 0,256 / 0,261). **0 écrêtage, sortie ≤ 0,970 FS.**
- Distorsion mesurable (étage seul) : linéaire aux niveaux modérés (THD/IMD < −62 dB, toutes versions) ; sur signaux tenus chauds, le protecteur ajoute une modulation faible : THD 440 Hz à 0,90 → −54,9 dB (v0.31 : −66,7), IMD 1,00 + 1,35 kHz à 0,42 → −45,1 dB (v0.31 : −67,4), crête de sortie 0,900 FS (v0.30 : 1,163).

### 5. Garde-fous coordonnés

- `ProtectionCoordinatorV032` : un seul propriétaire par tick — sécurité technique (gardien) > trim technique > alerte saturation (étage) > risque voix > vigilance saturation > aucun ; les gardes qui auraient agi sur un problème déjà détenu sont consignés dans `deferred` et n'appliquent aucune correction.
- `AudioQualityGuardianV032` : sécurité technique seule (non-fini / > 2,5 FS avant limiteur, sauts, dérive L/R, dérive RMS) ; largeur, corps, voix et basses sont diagnostiques et ne triment plus la scène.
- `SaturationGuardV032` et `VoiceFirstProtectionV032` : rapports de surveillance, seuils documentés (veille GR > 2,5 dB, alerte > 4,5 dB, veille voix < −1,2 dB, etc.).

### 6. Résultats voix (moyenne 16 items, 3 modes)

| Voix p05 | DIRECTOR | CINEMATIC | DREAMSCAPE |
|---|---|---|---|
| v0.30 | −0,830 | −1,012 | −1,114 |
| v0.31 | −1,209 | −1,829 | −2,065 |
| **v0.32** | **−1,011** | **−1,115** | **−1,096** |
| Écart v0.32 − v0.31 | **+0,199 dB** | **+0,714 dB** | **+0,969 dB** |
| Écart v0.32 − v0.30 | −0,181 dB | −0,103 dB | **+0,018 dB** |

Pas vocal max (DIR / CINE / DREAM) : v0.30 1,82 / 2,42 / 2,77 dB → v0.31 1,96 / 3,19 / 3,61 → **v0.32 1,86 / 2,74 / 3,11 dB**. Δ bande voix min à l'étage (CINE) : −0,968 → **−0,421 dB**.

### 7. Espace V031 conservé

Directives, gestes et mixes identiques à v0.31 : `az_abs` 0,076 / 0,172 / 0,162, `mean_orbit` 0,595 / 0,787 / 0,761, `mean_wide` 0,325 / 0,365 / 0,335, `mean_air` 0,084 / 0,191 / 0,267, gestes distincts 3,81 / 5,25 / 4,94, 4,75 / 6,50 / 5,81 changements par rendu. Écarts stéréo mineurs (`side_out_pct` ≤ +0,62 pt, corrélation ≥ −0,012) dus au profil porteur voix.

### 8. Performance

- Étage `process` découpé en 4 méthodes chaudes pour que le JIT compile (méthode monolithique > 8 000 octets interprétée : la chaîne était à 4,6× temps réel). Sorties **identiques** après découpage (0 différence hors temps sur les 144 rendus).
- Banc JVM : **20,6 / 21,1 / 24,4× temps réel** (v0.31 : 23,4 / 24,8 / 27,0 ; v0.30 : 22,3 / 26,3 / 29,3), pire item 11,2×.

## Validation

- Tests V032 : `V032AbComparisonTest` (144 rendus, critères de réussite voix/GR/crêtes/wet/basses/espace), `V032StageTest` (10 tests), `V032DistortionTest`. Suite complète V024–V032 : voir [TEST_REPORT_V032.md](TEST_REPORT_V032.md) et la fiche de release.
- `scripts/analysis_v032.py` : OK, 144 lignes, 0 écrêtage, crête ≤ 0,971, garde-fous bornés.
- Mesures : [docs/measurements/v032/README.md](measurements/v032/README.md) — 6 CSV, 32 WAV.

## Limites (honnêtes)

- **Aucune écoute humaine, aucun Pixel 6a / Android 16, UI non vue, lint non relancé.**
- DIRECTOR reste 0,18 dB sous v0.30 ; CINEMATIC 0,10 dB ; matériaux chauds / voix seule encore sous v0.30 (`voice_only` −0,69, `compressed_mix` −0,67, `hot_bass_voice` −0,65, `bass_drop_voice` −0,39, `brickwall_pop` −0,32 dB en p05 CINE).
- `compressed_mix` DREAMSCAPE : protecteur reste actif 99,2 % des blocs, GR limiteur moyenne 3,27 dB / max 4,89 dB, crête pré-limiteur 1,703 FS.
- GR moyenne du limiteur +0,04 à +0,08 dB vs v0.31.
- Distorsion ajoutée faible mais mesurable sur signaux tenus chauds (−54,9 dB THD, −45,1 dB IMD).
- Pas de séparation de sources, pas de HRTF mesurée, `estimatedPeak` non normalisé true-peak.
- Recherche open source indisponible le 30/12/2026 : aucune dépendance ajoutée, licences non revérifiées.
- YouTube/Musicolet et morceaux commerciaux non testés.

Détails : [AUDIT_V032.md](AUDIT_V032.md), [VOICE_FIRST_RECOVERY_V032.md](VOICE_FIRST_RECOVERY_V032.md), [WET_GUARD_V032.md](WET_GUARD_V032.md), [BASS_STABILITY_V032.md](BASS_STABILITY_V032.md), [PEAK_PROTECTION_V032.md](PEAK_PROTECTION_V032.md), [AB_COMPARISONS_V032.md](AB_COMPARISONS_V032.md), [LIMITS_V032.md](LIMITS_V032.md), [OPEN_SOURCE_AUDIO_V032.md](OPEN_SOURCE_AUDIO_V032.md), [TEST_REPORT_V032.md](TEST_REPORT_V032.md).
