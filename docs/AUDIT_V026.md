# Audit v0.26 — « MISSION SONIC SPHERE V0.26 — TRUE 3D SPATIAL PERCEPTION » (pré-release `v0.26.0-alpha01`)

**Date :** 29 décembre 2026 (UTC) · **Branche :** `v0.26.0-alpha01` (depuis `main` `0a5b43c`) · **Statut :** pré-release de test.
**Documents liés :** [SPATIAL_ENGINE_V026.md](SPATIAL_ENGINE_V026.md) · [BINAURAL_SPATIALIZATION_V026.md](BINAURAL_SPATIALIZATION_V026.md) · [AB_COMPARISONS_V026.md](AB_COMPARISONS_V026.md) · [TEST_REPORT_V026.md](TEST_REPORT_V026.md).

## 1. Objet

La mission v0.26 demande que la spatialisation musicale de SMART soit **perceptible** — largeur, profondeur, position binaurale (ITD / ILD / ombre de tête), mouvements — **sans ajouter de son**, avec **trois identités réellement différentes** :

- **DIRECTOR** : naturel, subtil, immobile ;
- **CINEMATIC** : large et profond, audible par rapport à DIRECTOR, sans focus ni mouvement ;
- **DREAMSCAPE** : focus et perspective en mouvement (orbite, Depth Journey, Perspective Shifting, Focus Rotation, Organic Motion), la voix n'étant jamais décentrée, sans séparation de sources inventée.

Cet audit fixe le **diagnostic de la v0.25**, les causes, les décisions d'architecture v0.26 et les limites déclarées.

## 2. Diagnostic de la v0.25 (état livré, commit `0a5b43c`)

| Constat mesuré en v0.25 | Preuve (documents v0.25) |
|---|---|
| **Les trois modes étaient quasi identiques à l'oreille** | Sur les extraits réels : \|Δ équilibre\| ≤ 0,18 dB (DREAMSCAPE), ≤ 0,11 dB (CINÉMATIQUE) ; Δ side +0,1 à +0,6 pt en typical ; focus DREAMSCAPE = ±0,6 à ±1,5 dB sur l'équilibre large bande (mesuré −0,07…+0,27 dB en moyenne par matériau) ; seul le focus de bande > 2,5 kHz et la réverbération (wet ≤ 0,20, rarement > 0,10) changeaient réellement les échantillons ([AB_COMPARISONS_V025.md](AB_COMPARISONS_V025.md)). |
| **Cause n° 1 — verrouillage par la protection vocale** | Dès que voix, ancre voix ou `voiceScore ≥ 0,62` : largeur ≤ 0,05–0,08, profondeur ≤ 0,08, sphérique ≤ 0,06, réverb ≤ 0,03, focus ×0,25 (≤ ±0,6 dB). Sur le banc v0.25, les matériaux vocaux (pop, électro avec voix, rock, chœurs) déclenchaient cette protection **60 à 96 % du temps** → les trois identités convergeaient vers le même micro-traitement. |
| **Cause n° 2 — « DREAMSCAPE ajoute des basses » (Hikaru Nara)** | Deux mécanismes cumulés : (a) `BassIntelligenceV025` **boostait** les basses de **+1,0 dB** (CINÉMATIQUE) et **+0,75 dB** (DREAMSCAPE, jusqu'à +0,9) quand la bande basse n'était pas jugée « chargée » ; (b) la réverbération partagée `ReverbUnit` était **nourrie par le mid complet, basses comprises** (wet ≤ 0,20, pièce 0,66/0,74) → la pièce ajoutait de l'énergie sous 180 Hz. Sur un morceau pop à basses modérées, DREAMSCAPE (réverb la plus forte + boost bass) était donc perçu comme « plus de basses », pas comme plus d'espace. |
| **Cause n° 3 — des amplitudes sous le seuil de perception** | Largeur : side aigu ×(1 + 0,70·largeur) avec largeur ≤ 0,16 en DIRECTOR → +0,3 dB ; focus : panoramique equal-power de tout le signal > 180 Hz, donc un déplacement d'équilibre de quelques dixièmes de dB noyé dans le mix ; profondeur : 2 réflexions à 24 % × profondeur (≤ 0,10 en DIRECTOR, 0,34–0,46 en CINÉMATIQUE) et une réverbération dont le retour restait sous −14 dB du centre. |
| **Cause n° 4 — pas de position binaurale sur la musique** | La v0.25 ne produisait **ni ITD, ni ILD, ni ombre de tête** sur le signal musical : le « focus » était un simple panoramique d'amplitude. Les indices binauraux n'existaient que dans `SpatialPannerV024`, réservé aux sons ajoutés (déconnectés du chemin SMART depuis v0.25). |
| **Conservé de la v0.25** | Étages et garde-fous : passthrough bit-exact à l'arrêt, étape 2b d'`EngineCore` avant le limiteur 0,97, Focus Engine honnête (niveaux 1/2, niveau 3 en étude), Audio Quality Guardian avec veto et retour au neutre, aucun son ajouté (bibliothèque 59 sons déconnectée du chemin SMART), UI inchangée. |

**Rappel de portée.** Le morceau « Hikaru Nara » n'était pas et n'est pas disponible dans l'environnement de travail : le diagnostic ci-dessus vient de la **lecture du code v0.25** et des **mesures du banc v0.25** (matériaux vocaux synthétiques et extraits libres), pas d'une écoute du morceau. « I Really Want to Stay at Your House » n'a pas non plus été testé.

## 3. Décisions d'architecture v0.26

| Décision | Justification |
|---|---|
| **Séparer le centre sec et le champ** : le centre (mid complet, basses comprises) reste sec, centré, aligné et non filtré ; la scène est construite autour de lui à partir du **side** et d'une copie décorrélée du mid aigu. | La voix, la caisse claire et la basse ne bougent et ne s'élargissent **jamais par construction** → plus besoin de brider toute la scène sous voix ; les trois identités peuvent différer même sur un morceau vocal. |
| **Largeur neutre en équilibre** : `Sf = gLm·lmS + gH·hS + leak·freeM`, `leak` choisi pour que `E[freeM·Sf] = E[freeM·restS]` (statistiques lissées τ 0,60 s, borné ±1,5 ; `leak = 0` si gains = 1). | Élargir le side corrélé au mid déplaçait l'équilibre L/R (image d'une voix panoramisée) ; la projection orthogonale n'élargit que l'ambiance stéréo non corrélée. |
| **Position binaurale du champ seul** : azimut −1…+1 → ILD (constante `AZ_ILD_DB` = 1,2 dB à |az| = 1), ITD (retard fractionnaire du canal opposé, ≤ 0,42 ms), ombre de tête (one-pole 16 kHz → 2,2 kHz sur le canal opposé), appliqués au **champ** (side + spread). | Ce sont les trois indices que le système auditif utilise pour localiser une source ; appliqués au centre, ils décentreraient la voix ; appliqués au champ, ils font « bouger la scène autour de la voix ». |
| **Profondeur** : 7 réflexions précoces équilibrées en énergie (11,7–58,7 ms, LP 4,8 kHz, alimentées par le signal sans basses), réverbération `ReverbUnit` **nourrie par le signal sans basses** (wet demandé en dB relatif à l'envoi : −31 + 26·profondeur, ≤ 0 dB), absorption de l'air sur le champ seul (LP 17 → 5,2 kHz). | Une pièce ne doit jamais recevoir les basses (cause n° 2) ; la profondeur perçue vient du rapport direct/diffus et de l'assombrissement du champ lointain, pas d'un niveau global. |
| **Pseudo-spread** : deux all-pass (magnitude plate) sur le mid aigu (0,80·hM + 0,30·lmM) ajoutés au champ, ×2,2·spread (≤ 0,50 ; ≤ 0,12 sous voix). | Donner une scène large et décorrélée aux masters étroits/mono sans toucher le centre ; sous voix, réduit sans être annulé. |
| **Bass Intelligence commune, correction seule** : 0 dB ou coupure ≤ 1,2 dB (bande < 180 Hz, mid **et** side ensemble), jamais de boost ; la bande basse n'est ni élargie, ni panoramisée, ni envoyée aux réflexions ou à la pièce. | Les modes ne doivent plus jamais différer par le niveau de basses ; la coupure est un garde-fou de réserve, lissée sur ~3,5 s. |
| **Directeur v0.26** : DIRECTOR (largeur 0,05–0,16, profondeur 0,06–0,14, azimut 0) ; CINÉMATIQUE (largeur jusqu'à 0,85, profondeur 0,80, spread 0,45, respiration lente 0,04 Hz, azimut 0) ; DREAMSCAPE (orbite binaire du champ à ~0,095 Hz, Depth Journey, Perspective Shifting, Focus Rotation, Organic Motion, azimut ≤ 0,85). | Trois identités distinctes par la **quantité** et par la **nature** du traitement ; CINÉMATIQUE audiblement plus large et profond que DIRECTOR ; DREAMSCAPE seul à déplacer la scène. |
| **Gardien relatif à la source** : seuils de largeur `sideSoft = max(20 %, side source + 6)`, `sideHard = max(26 %, side source + 10)`, `corrSoft = min(0,20, corr source − 0,12)`, `corrHard = min(0, corr source − 0,22)` ; dérive d'équilibre 4,5 dB ; ΔRMS 1,8 dB ; Δ basses 1,8 dB ; Δ centre 2,5 dB ; true-peak estimé +1,5 dBTP. | Un master déjà large (piano seul, side 24 %) n'est plus signalé comme un défaut de l'étage ; un master étroit reste plafonné près des limites absolues. Un drapeau souple de largeur seul avec référence source ne déclenche plus le neutre (trim adaptatif 350 ms du directeur). |
| **Télémétrie lissée** : side, corrélation et références d'entrée en moyennes d'énergie τ 0,35 s ; ΔRMS, Δ basses, Δ centre lissés τ 0,4 s (centre = `core²`, donc gain du rider/limiteur seul). | Un bloc de 5 ms n'est pas significatif ; la télémétrie doit refléter la tendance, pas un transitoire. |
| **Intégration** : `EngineCore.setMusicSpatialV026` / `musicStageV026` (étape 2b ; si non nul, remplace l'étage v0.25) ; `SmartEngine(enableSpatialV026 = true)` ; `EngineHub` pousse `smart.spatialDirectiveV026` et `engine.musicSpatialTelemetryV026()` ; `enableSpatialV025 = false` dans l'application (code et tests v0.25 conservés). | Un seul étage actif sur le chemin SMART ; v0.25 reste compilable et testé (aucune régression). |
| **Version** : `versionCode 33`, `versionName 0.26.0-alpha01`. | Une pré-release = un versionCode de plus. |

## 4. Fichiers ajoutés / modifiés

| Fichier | Rôle |
|---|---|
| `core/stage/MusicSpatialStageV026.kt` | Étage audio : centre sec + champ, largeur équilibrée, spread, position binaurale, réflexions, réverbération sans basses, air, basses (coupure seule), garde audio, télémétrie v0.26. |
| `core/stage/SmartSpatialDirectorV026.kt` | `SpatialDirectiveV026`, `SpatialMomentV026`, directeur v0.26 (3 identités), `SmartSpatialSystemV026`. |
| `core/stage/FocusEngineV026.kt` | Priorité de focus (niveau 1 champ complet > 180 Hz ; niveau 2 champ aigu > 1,4 kHz ; niveau 3 = étude). |
| `core/stage/BassIntelligenceV026.kt` | Évaluation et correction de basses commune (0 ou coupure ≤ 1,2 dB, jamais de boost). |
| `core/stage/AudioQualityGuardianV026.kt` | `StageTelemetryV026`, `GuardianReportV026`, gardien relatif à la source. |
| `core/engine/EngineCore.kt` | `setMusicSpatialV026`, `musicStageV026`, télémétrie, `clear()` / `reset()`. |
| `core/smart/SmartEngine.kt` | `enableSpatialV026`, `spatialSystemV026`, `spatialDirectiveV026`, `spatialTelemetryV026`. |
| `service/EngineHub.kt` | Chemin SMART v0.26 (`setMusicSpatialV026`), diagnostics v0.26 dans les champs existants (`v025FocusRequested` = azimut, `v025SphericalRequested` = spread, `v025RestDeltaDb` = Δ centre), textes mis à jour. |
| `ui/SmartImmersivePanel.kt` | Texte de la section « Identités musicales » mis à jour (v0.26) ; aucun nouvel écran. |
| `app/src/test/.../V026StageTest.kt`, `V026AbComparisonTest.kt`, `V026BenchQcTest.kt` | 11 + 1 + 8 tests (étage, banc A/B, contrôle des CSV livrés). |

## 5. Risques et limites déclarés

1. **Pas de HRTF mesurée** : la position binaurale est paramétrique (ILD 1,2 dB + ITD ≤ 0,42 ms + ombre de tête one-pole). C'est un modèle d'indices, pas une réponse impulsionnelle de tête mesurée ; la perception exacte (avant/arrière, élévation) n'est pas revendiquée.
2. **Pas de séparation de sources** : le « focus » est la position du **champ** ; le Focus Engine estime une priorité (niveau 2 : champ aigu > 1,4 kHz seulement), il ne nomme ni n'isole un instrument.
3. **Largeur** : l'élargissement du side augmente l'énergie latérale sur les masters étroits (jusqu'à +8,7 pt de side mesuré en largeur seule) ; le gardien plafonne selon la source et le mode (max 21 % de ticks en veto sur `wide_stereo_electronic` CINÉMATIQUE).
4. **Matériaux à 0 dBFS** : `wide_stereo_electronic` et `wide_decay_stereo` (crête source 0 dBFS) déclenchent le trim de crête de l'étage (outTrim 0,63–0,79 mesuré) → ΔRMS −0,8 dB et Δ équilibre +3,4 à +3,9 dB sur ces deux extraits ; c'est l'effet du limiteur sur un master déjà saturé, **pas** un effet spatial.
5. **Mesures** : banc JVM hors ligne (24 kHz, 14 matériaux), VM cloud partagée ; true-peak estimé (Hermite ×4) ; **aucune écoute humaine, aucun Pixel 6a / Android 16, aucun test instrumenté ni émulateur, UI non vue**.
6. **Chansons commerciales** : « Hikaru Nara » et « I Really Want to Stay at Your House » ne sont pas disponibles et **n'ont pas été testées** ; substituts synthétiques : `pop_voice_stereo`, `piano_ballad_voice`, `electro_dance`, `rock_guitars`, `orchestra_crescendo`, `narrow_mono`.
7. **Publication** : PR GitHub attendue en HTTP 403 (jeton sans `pull_requests: write`) → merge `--no-ff` sur `main` comme en v0.24/v0.25.

## 6. Vérifications dues à la publication

- `./gradlew --offline --no-daemon testDebugUnitTest` : voir [TEST_REPORT_V026.md](TEST_REPORT_V026.md).
- `./gradlew --offline --no-daemon assembleRelease` : APK Release signé, vérifié (`apksigner`, `aapt2`, `sha256sum`).
- `GITHUB_TOKEN=$GH_TOKEN python3 scripts/check_readme_release.py --apk-file app/build/outputs/apk/release/app-release.apk` après publication.
