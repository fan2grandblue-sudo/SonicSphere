# Rapport de tests — Sonic Sphere v0.27.0-alpha01

**Date :** 29 décembre 2026 (UTC) · **Branche :** `v0.27.0-alpha01` · **Périmètre :** tests JVM, banc A/B, build Release, vérification APK.
**Voir aussi :** [AB_COMPARISONS_V027.md](AB_COMPARISONS_V027.md) · [AUDIT_V027.md](AUDIT_V027.md) · [PIXEL6A_VALIDATION_V027.md](PIXEL6A_VALIDATION_V027.md) · [RELEASE_NOTES_V027.md](RELEASE_NOTES_V027.md).

## 1. Suite de tests JVM

Commande : `./gradlew --no-daemon testDebugUnitTest` (caches Gradle reconstruits après remise à zéro de la VM : **sans** `--offline`).
Résultat : **BUILD SUCCESSFUL in 6m 49s** — **639 tests, 0 échec, 0 ignoré, 0 erreur** (89 suites).

| Suite | Tests | Résultat |
|---|---|---|
| `V027StageTest` (nouveau) | 6 | 6/6 |
| `V027BenchQcTest` (nouveau) | 8 | 8/8 |
| `V027AbComparisonTest` (nouveau, banc A/B) | 1 | 1/1 |
| `V026StageTest` / `V026BenchQcTest` / `V026AbComparisonTest` (v0.26 conservée) | 11 / 8 / 1 | tous verts |
| `V025StageTest` (v0.25 conservée) | 13 | 13/13 |
| `V023AbComparisonTest`, `V021UiContractTest`, autres suites v0.1–v0.26 | 591 | tous verts |
| **Total** | **639** | **0 échec** |

Delta : **+15 tests** par rapport à la v0.26 (624 tests, 86 suites) → 639 tests, 89 suites.

### Ce que les nouveaux tests vérifient

- **`V027StageTest` (6)** : passthrough bit-exact (inactif, neutre, sans composants) ; profil « type DIRECTOR » (spatialisation perceptible, |Δ low| ≤ 0,3 dB, |Δ corps| ≤ 1,6 dB, |ΔRMS| ≤ 1,0 dB, side en hausse) ; orbite DREAMSCAPE (balancement corps ≥ 3,5 dB, ITD ±20 µs, basses intactes) ; coupure de basses `bassTrim` seule (∈ [−1,3 ; −0,55] dB, jamais de boost, indépendante du mix spatial) ; gardien (veto souple → neutre, veto dur, clipping relatif) ; intégration `SmartEngine` + `EngineCore` (DIRECTOR side ≥ +0,25 pt, CINEMATIC az ∈ [0,05 ; 0,34] et aigu ≥ 0,20, DREAMSCAPE az ≥ 0,40 et ITD ≥ 120 µs).
- **`V027BenchQcTest` (8)** : relit les CSV et WAV livrés — 154 lignes / 238 paires / 8 679 lignes de mouvement / 154 perf / 22 WAV ; 7 anciens modes = `old_mode` ; sécurité (0 non-fini, crête ≤ 0,0 dBFS, TP ≤ +1,5 dBTP, saut ≤ 2,2, corrélation ≥ −0,25, ΔRMS ≤ 1,3 dB, aucun dépassement 0 dBFS, jamais neutre > 13,5 %) ; basses (sub ∈ [−1,0 ; +0,10] dB, spread inter-modes ≤ 0,35 dB, Δ low ≤ 1,1 dB) ; résidus des 3 identités (moyenne ≤ −8 dB, ≥ 12/14 ≤ −5,5 dB, `original|mode` > 0 dB) ; DIRECTOR (az/ITD = 0, side ∈ [−2 ; +2,2] pt, orbite > 0,2, sec ≤ 0,30) ; CINEMATIC (orbite > DIRECTOR sur 14/14, corps ≥ 0,03, aigu ≥ 0,08 et ≤ 0,66, aigu > 1,5× corps, ITD aigu 25–230 µs, plus large que DIRECTOR ≥ 9/14, balayage ≥ origine + 2 dB sur ≥ 6/14, réverb > DIRECTOR + 3 dB) ; DREAMSCAPE (corps ≥ 0,20, aigu ≥ 0,09, ITD corps ≥ 55 µs, ITD croise 0 des deux côtés, span aigu ≥ 60 µs p2p en moyenne, ITD/azimut/basses > CINEMATIC selon les cas).
- **`V027AbComparisonTest` (1)** : 14 matériaux × 11 configurations = 154 rendus ; produit `docs/measurements/v027/*.csv` et 22 WAV.

## 2. Banc A/B (résumé ; détail dans [AB_COMPARISONS_V027.md](AB_COMPARISONS_V027.md) et [measurements/v027/](measurements/v027/README.md))

- 154 rendus, 238 paires ; crête sortie ≤ **−0,26 dBFS**, TP estimé ≤ **+0,11 dBTP** (SMART), aucun non-fini.
- SMART : ΔRMS −1,11…+1,12 dB ; side moyen +0,44 / +1,42 / +1,80 pt ; **sub 20–100 Hz −0,83…+0,02 dB** (écart inter-modes ≤ 0,04 dB) ; veto moyen 0,97 / 0,91 / 0,89 % (max 5,3 / 5,3 / 5,9 %) ; actif ≥ 86,9 %.
- Identités (résidu niveau égalisé) : dir|cin **−12,3 dB** [−18,4 ; −7,9] (14/14 ≤ −5,5) ; dir|dre **−10,7 dB** [−14,9 ; −5,9] (14/14) ; cin|dre **−9,5 dB** [−14,3 ; −3,6] (13/14 ; `orchestra_crescendo` −3,6).
- Mouvement : ITD max corps/aigu — 0/0 ; 75/205 ; 196/299 µs ; azimut max corps/aigu — 0/0 ; 0,28/0,63 ; 0,72/0,92.
- Basses des anciens modes : 4D/8D/16D −1,5…−3,6 dB (sub) et niveau −1,8…−5,8 dB ; SMART ne perd pas de niveau et ne baisse pas le sub au-delà de −0,83 dB.
- Performance (VM JVM partagée, 24 kHz) : DIRECTOR 123,7 µs/bloc, CINEMATIC 113,2, DREAMSCAPE 118,9 en moyenne ; ≥ 48× temps réel (min 48,3× pour DREAMSCAPE).

## 3. Build Release et vérification de l'APK

- `./gradlew --no-daemon assembleRelease` → **BUILD SUCCESSFUL in 2m 45s** (caches reconstruits, sans `--offline`).
- `app/build/outputs/apk/release/app-release.apk` : **144 852 957 octets**.
- SHA-256 : `a1c99a790c74091dacfcd6f8f530c85ed40d96f5fb34de773f3f1b0c79eeb200`.
- `aapt2 dump badging` (build-tools 34.0.0) : package `com.sonicsphere`, **versionCode 34**, **versionName `0.27.0-alpha01`**, minSdk 29, targetSdk 35, `native-code: 'arm64-v8a'`, label « Sonic Sphere ».
- `apksigner verify` : **Verifies** ; v2 (APK Signature Scheme v2) = true ; v1/v3/v3.1/v4 = false ; 1 signataire ; DN `CN=Sonic Sphere, OU=Android Release, O=Sonic Sphere, C=FR` ; empreinte certificat SHA-256 `0d06d943ca9a2075a5752382d4e36594ead65d6f583974f380d643f30d4a0df7` (même clé que v0.24–v0.26).
- Dex : 3 fichiers `classes*.dex` ; symbole `MusicSpatialStageV027` présent (8 occurrences).
- `arm64-v8a` : `libonnxruntime.so`, `libonnxruntime4j_jni.so`, `libtensorflowlite_jni.so`, `libandroidx.graphics.path.so` (inchangés).

## 4. Ce qui n'a pas été fait

- **Aucune écoute humaine** ; **aucun test Pixel 6a / Android 16**, aucun test instrumenté, aucun émulateur, **UI non vue**.
- `lintDebug` non relancé.
- « Hikaru Nara » et « I Really Want to Stay at Your House » **non testés** (indisponibles).
- Mesures JVM hors temps réel sur VM partagée (24 kHz) ; true-peak estimé (Hermite ×4) ; pas de HRTF mesurée ; niveau 3 du Focus Engine non intégré.
- Détail des limites : [AUDIT_V027.md](AUDIT_V027.md) §5, [RELEASE_NOTES_V027.md](RELEASE_NOTES_V027.md), [PIXEL6A_VALIDATION_V027.md](PIXEL6A_VALIDATION_V027.md).
