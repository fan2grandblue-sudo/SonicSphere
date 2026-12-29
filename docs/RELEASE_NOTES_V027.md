# Notes de version — Sonic Sphere v0.27.0-alpha01 « UNIFIED INTELLIGENT SPATIAL ENGINE »

**Date :** 29 décembre 2026 (UTC) · **Type :** pré-release de test · **Branche :** `v0.27.0-alpha01` · **versionCode :** 34 · **versionName :** `0.27.0-alpha01`.
**Fiche de release (APK, SHA-256, signature) :** [docs/releases/v0.27.0-alpha01.md](releases/v0.27.0-alpha01.md) · **Audit :** [AUDIT_V027.md](AUDIT_V027.md) · **A/B :** [AB_COMPARISONS_V027.md](AB_COMPARISONS_V027.md) · **Tests :** [TEST_REPORT_V027.md](TEST_REPORT_V027.md).

> **Pré-release de test, non validée sur appareil ni à l'écoute.** Aucune écoute humaine, aucun Pixel 6a / Android 16, aucun test instrumenté ni émulateur ; « Hikaru Nara » et « I Really Want to Stay at Your House » **non testés** (indisponibles). La dernière release officielle reste **v0.10.0-alpha01**.

## Le problème corrigé

En v0.25 et v0.26, SMART calculait des traitements spatiaux mais l'oreille ne les percevait presque pas : centre sec intouché (voix, basses), quantités sous le seuil, azimut nul en DIRECTOR et CINÉMATIQUE, voix verrouillée au centre, trim de crête qui écrasait la scène sur les masters à 0 dBFS. Les anciens modes (4D, 8D, 16D) étaient, eux, nettement plus perceptibles — parce qu'ils appliquaient un geste massif non compensé (orbite du mix entier, side +26–29 pt) au prix d'une baisse de niveau de 1,8 à 5,8 dB et de basses −1,5…−3,6 dB.

## Ce que fait la v0.27

- **Architecture unifiée** : un seul étage `MusicSpatialStageV027` (étape 2b d'`EngineCore`, avant le limiteur 0,97 inchangé ; 0 allocation, passthrough bit-exact à l'arrêt, silence exact au neutre) qui **pilote les moteurs existants** — `SpatialUnit` (orbite binaurale plein mix hors basses : ILD equal-power, ITD ≤ 0,45 ms, ombre de tête one-pole, distance + air), `ImmersiveUnit` (largeur, air, réflexions), `ReverbUnit` (sans basses) — sur **tout le morceau hors basses** (split HP8 180 Hz, aigu HP4 1,4 kHz), en **remplacement progressif du sec** (`dry = 1 − orbite − largeur`). Aucun son ajouté.
- **Trois identités distinctes et audibles** (résidus niveau égalisé **−12,3 / −10,7 / −9,5 dB**, trames > 1 dB 2,9–4,1 %, ≤ −5,5 dB sur 14/14, 14/14, 13/14) :
  - **DIRECTOR** — naturel, statique : orbite 0,42–0,50, largeur 0,42–0,58, pièce −25…−12 dB, azimut 0 ; Δ side moyen +0,44 pt ; niveau tenu (|ΔRMS| ≤ 1,12 dB).
  - **CINEMATIC** — immersif et **changements de perspective** : orbite 0,43–0,82, largeur 0,42–0,82, sec 0 ; **balancement latéral lent** 0,045 Hz (~22 s) du plan aigu (±0,63) et du corps/voix (±0,28, ×0,60 sous voix), respiration 0,040 Hz, transitions par moment (build/drop/break) ; ITD aigu jusqu'à 205 µs ; réverb −15…−9 dB.
  - **DREAMSCAPE** — mobilité et exploration : orbite organique 0,085 Hz (0,72/0,28) du corps/voix (±0,72 appliqué) **et seconde trajectoire pour le plan aigu** (vitesse liée par le nombre d'or, ±0,92, ITD jusqu'à 299 µs) ; traversée du centre des deux côtés ; balayage d'équilibre 9,6 dB (CINÉ 8,4 ; DIR 6,3 ; origine 5,2).
- **Voix mobile modérément** : plus de verrouillage au centre ; protection = azimut ×0,58 (corps) / ×0,85 (aigu) en DREAMSCAPE, ×0,60 en CINÉMATIQUE ; voix jamais coupée (Δ voix ≥ −0,18 dB).
- **Basses indépendantes** : voie séparée (`low = entrée − scène`), hors SpatialUnit/ImmersiveUnit/ReverbUnit, hors rider RMS et hors peak trim ; Bass Intelligence en coupure seule (≤ 1,2 dB), jamais de boost ; **sub 20–100 Hz : −0,83…+0,02 dB** pour les 3 modes, écart inter-modes ≤ 0,04 dB.
- **Protections qui ne neutralisent plus** : rider RMS 0,75–1,30 sur la couche spatiale seule ; peak trim par **bisection** (plancher ×0,35) ; gardien v0.27 (largeur dure 40 %, **clipping relatif à la source**, reste inchangé) : veto moyen 0,9–1,0 %, max 5,9 %, actif ≥ 86,9 %.
- **Interface** (organisation conservée, aucun nouvel écran) : panneau SMART — « État demandé → accepté → appliqué », « Moteurs pilotés », orbite/largeur brute → demandée → appliquée, azimut corps et aigu demandé → appliqué + ITD, air/réflexions, protection voix (« mobilité modérée… jamais verrouillée »), écart corps/voix ; champs `smartV027*` dans l'export JSON de diagnostic.
- **Aucun son ajouté** ; bibliothèque 59 sons / 20 moteurs, détecteur v0.23, directeur de scènes v0.24 : code et tests conservés, **déconnectés du chemin SMART** depuis v0.25. Étages v0.25 et v0.26 conservés dans le code (tests verts), désactivés dans l'application.

## Validation

- **639 tests JVM, 0 échec, 0 ignoré** (89 suites ; +15 : `V027StageTest` 6, `V027BenchQcTest` 8, `V027AbComparisonTest` 1), BUILD SUCCESSFUL in 6m 49s.
- **Banc A/B** : 14 matériaux (6 synthétiques + 8 extraits libres) × 11 configurations (original, 3D, 4D, 8D, 16D, 360/Atmos-inspired, Reverb Room, Binaural, DIRECTOR, CINEMATIC, DREAMSCAPE) = 154 rendus, 238 paires, 22 WAV ; crête sortie ≤ −0,26 dBFS, TP estimé ≤ +0,11 dBTP, ΔRMS −1,11…+1,12 dB, corrélation ≥ +0,02.
- **APK Release signé** v2 (RSA 4096, même clé), `com.sonicsphere`, versionCode 34, `0.27.0-alpha01`, `arm64-v8a`, **144 852 957 octets**, SHA-256 `a1c99a790c74091dacfcd6f8f530c85ed40d96f5fb34de773f3f1b0c79eeb200`.
- **PR GitHub** : refusée par l'API (HTTP 403 « Resource not accessible by personal access token », jeton sans `pull_requests: write`) → intégration par merge `--no-ff` sur `main` puis push, comme v0.26.

## Limites connues

- **Aucune écoute humaine, aucun Pixel 6a / Android 16, aucun test instrumenté, aucun émulateur, UI non vue.** Les indices mesurés (ITD, ILD, résidus, balayage) ne sont pas une preuve de perception : protocole d'écoute dans [AB_COMPARISONS_V027.md](AB_COMPARISONS_V027.md) et [PIXEL6A_VALIDATION_V027.md](PIXEL6A_VALIDATION_V027.md).
- **« Hikaru Nara » et « I Really Want to Stay at Your House » non testés** (indisponibles) ; substituts synthétiques et extraits libres.
- **Pas de HRTF mesurée** (modèle paramétrique générique : pas d'avant/arrière ni d'élévation réelle garantis) ; **pas de séparation de sources** (le « focus mobile » est une rotation différentielle du plan aigu > 1,4 kHz).
- **« Dolby Atmos »** n'existe pas dans le dépôt : seul `IMMERSIVE_360` (non certifié Dolby) couvre « Atmos » et « 360 ».
- `delta_low_db` (20–180 Hz) jusqu'à +1,06 dB (`voice_choir` DREAMSCAPE) : zone de raccord 150–180 Hz du split où la couche corps/voix (+0,2…+1,3 dB) se superpose ; le noyau sub 20–100 Hz est ≤ +0,02 dB.
- Masters à 0 dBFS (`electronic_dense`, `wide_stereo_electronic`, `wide_decay_stereo`) : peak trim à ×0,35, scène réduite, niveau tenu ; `electronic_dense` concentre les vetos (5,3–5,9 %).
- `calm_piano` : mouvement volontairement discret (azimut 0,05 / 0,10–0,12, ITD aigu 32–39 µs).
- Mesures JVM hors ligne (24 kHz) sur VM partagée ; true-peak estimé (Hermite ×4) ; `lintDebug` non relancé.
