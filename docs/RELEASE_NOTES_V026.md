# Notes de version — Sonic Sphere v0.26.0-alpha01 « TRUE 3D SPATIAL PERCEPTION : centre sec + champ binaural »

**Date :** 29 décembre 2026 (travaux ; publication le 29 décembre 2026 à PUBTIME UTC) · **Type :** pré-release de test GitHub · **versionCode :** 33 · **versionName :** `0.26.0-alpha01`
**APK :** `SonicSphere.apk`, **144 771 037 octets**, SHA-256 `9a79e9d2959406fb20a77c91c455e599338c3c16cfce46b5fa85cf7e9bd061b1` (Release signé v2, `arm64-v8a`, Android 10–15 / API 29–35).
**Fiche complète :** [docs/releases/v0.26.0-alpha01.md](releases/v0.26.0-alpha01.md) · **Audit :** [docs/AUDIT_V026.md](AUDIT_V026.md) · **Tests :** [docs/TEST_REPORT_V026.md](TEST_REPORT_V026.md) · **A/B :** [docs/AB_COMPARISONS_V026.md](AB_COMPARISONS_V026.md) · **Mesures :** [docs/measurements/v026/](measurements/v026/README.md) · **Écoute / Pixel 6a :** [docs/PIXEL6A_VALIDATION_V026.md](PIXEL6A_VALIDATION_V026.md).

> **Pré-release alpha, aucune écoute humaine, aucun Pixel 6a / Android 16, aucun test instrumenté ni émulateur, UI non vue.** Toutes les mesures sont JVM hors ligne (24 kHz pour l'A/B, 48 kHz pour l'étage, la chaîne et la performance) sur VM cloud partagée ; true-peak estimé (Hermite ×4). **« Hikaru Nara » et « I Really Want to Stay at Your House » n'ont pas été testés** (morceaux non disponibles).

## Pourquoi v0.26

La mission « TRUE 3D SPATIAL PERCEPTION » exige une spatialisation musicale **perceptible** (largeur, profondeur, position binaurale ITD/ILD/ombre de tête, mouvements) **sans ajouter de son**, avec **trois identités distinctes** : DIRECTOR subtil et immobile ; CINEMATIC large et profond, audible par rapport à DIRECTOR, sans focus ni mouvement ; DREAMSCAPE avec focus et perspective en mouvement, **voix jamais décentrée**, sans séparation de sources inventée. La **Bass Intelligence** est commune et **ne booste jamais** les basses.

## Diagnostic de la v0.25 (état livré, commit `0a5b43c`)

1. **Protection vocale trop large** : dès qu'une voix était détectée (60–96 % du temps sur les matériaux vocaux du banc v0.25), largeur ≤ 0,08, profondeur ≤ 0,08, sphère ≤ 0,06, réverb ≤ 0,03, focus ×0,25 → **les 3 modes convergeaient** vers le même micro-traitement (|Δ équilibre| ≤ 0,18 dB sur les extraits réels).
2. **« DREAMSCAPE ajoute des basses »** : `BassIntelligenceV025` boostait (+1,0 dB CINEMATIC, +0,75 à +0,9 dB DREAMSCAPE) et la réverbération `ReverbUnit` était **nourrie par le mid complet, basses comprises** (wet jusqu'à 0,20) → de l'énergie grasse ajoutée par la pièce.
3. **Amplitudes sous le seuil de perception** : largeur ≤ 0,16 ×0,70, 2 réflexions faibles, focus equal-power dont l'effet mesuré sur l'équilibre large bande était −0,07…+0,27 dB.
4. **Aucun indice binaural sur la musique** : ni ITD, ni ombre de tête ; le focus était un simple panoramique d'amplitude.

## Ce qui change

### 1. Étage audio `MusicSpatialStageV026` (étape 2b d'`EngineCore`, avant le limiteur 0,97 inchangé)

- **Centre sec intouché** : `core = M + (bassF − 1)·LP(180 Hz)` — la voix, la basse et le mid restent centrés, secs, sans ITD/ILD/réverbération. **Le champ** est construit autour : `Sf = gLm·lmS + gH·hS + leak·freeM + spread·AllPass₂(0,80·hM + 0,30·lmM)` (split LR4 à 180 Hz et 1,4 kHz).
- **Largeur neutre en équilibre** : `WIDTH_GAIN_LM` 0,60 sur le side < 1,4 kHz, `WIDTH_GAIN_H` 1,50 sur le side > 1,4 kHz, plafond de side ×2,5 ; compensation `leak` = projection orthogonale bornée ±1,5 (moyenne τ 0,60 s ; 0 si gains = 1) pour que l'élargissement du side corrélé ne déplace pas l'image. Basses jamis élargies.
- **Pseudo-spread** : deux all-pass sur le mid aigu, `SPREAD_GAIN` 2,2, plafond 0,50 (0,12 sous voix) — donne une scène décorrélée aux masters étroits, sans toucher le centre.
- **Position binaurale du champ seul** (azimut −1…+1) : **ILD** `10^(az·1,2/20)` (1,2 dB à |az| = 1, puissance constante), **ITD** ≤ 0,42 ms (retard fractionnaire du canal opposé, anneau 128), **ombre de tête** one-pole 16 → 2,2 kHz sur le canal opposé. Appliqués au champ (side + spread) uniquement → la scène se déplace **autour** de la voix immobile.
- **Profondeur** : 7 réflexions précoces équilibrées en énergie (11,7 à 58,7 ms, LP 4,8 kHz, alimentées par le signal sans basses), **réverbération `ReverbUnit` sans basses** (`reverbDb = −31 + 26·d`, pièce 0,62 / 0,82 / 0,84, damping 0,50 / 0,36 / 0,34, prédélai 16 / 26 / 34 ms), **air** LP 17 → 5,2 kHz sur le champ seul.
- **Basses** : `bassF` (Bass Intelligence, 0 dB ou coupure ≤ 1,2 dB) appliqué à **bM et bS** ensemble ; bande < 180 Hz jamais élargie, jamais panoramisée, jamais envoyée aux réflexions ni à la réverbération.
- **Garde audio** : lissage τ 120 ms, **rider** 0,82–1,25 (τ 0,50 s, référence ajustée de `bassF`), **trim de crête** 0,985 / plafond 0,998 FS, `PEAK_EXCESS_GUARD` 1,60 (déclenché seulement si la crête brute dépasse 1,60 × crête d'entrée au-dessus de 0,6 FS) ; pas de garde de largeur automatique (c'est le rôle du gardien, relatif à la source) ; **silence numérique exact** au retour au neutre ; **passthrough bit-exact** quand la directive est inactive ou nulle.
- **Télémétrie** : side %, corrélation et références d'entrée lissées τ 0,35 s ; ΔRMS / Δ basses / Δ centre lissés τ 0,4 s (centre = `core²`) ; dérive d'équilibre τ 1,5 s ; nouveaux champs `inSidePct`, `inCorrelation`, `itdUs`, `fieldBalanceDb`.

### 2. Directeur v0.26 (`SmartSpatialDirectorV026`) — trois identités

- **Observation 800 ms** puis porte `gate = clamp((confiance − 0,28)/0,27, 0, 1)`.
- **DIRECTOR** : largeur 0,05–0,16, profondeur 0,06–0,14, **azimut 0**, spread 0,04–0,10 → naturel, subtil, immobile ([DIRECTOR_V026.md](DIRECTOR_V026.md)).
- **CINEMATIC** : largeur jusqu'à 0,85, profondeur 0,80, spread 0,45, respiration lente 0,04 Hz, **azimut 0** ; sous voix : 0,80 / 0,86 / 0,50 → **large et profond, audiblement au-dessus de DIRECTOR, sans focus ni mouvement** ([CINEMATIC_V026.md](CINEMATIC_V026.md)).
- **DREAMSCAPE** : largeur jusqu'à 0,78, profondeur 0,80, spread 0,45, **azimut ≤ 0,85** par `az = azMax·(0,72·s1 + 0,28·s2)` — orbite du champ 0,095 Hz (ORBIT), Depth Journey, Perspective Shifting (0,031 Hz), Focus Rotation, Organic Motion ; sous voix : azimut 0,55×, largeur 0,72×, profondeur 0,82×, spread 0,35× (jamais annulé) ; **la voix n'est jamais décentrée** par construction (azimut appliqué au champ seul) ([DREAMSCAPE_V026.md](DREAMSCAPE_V026.md)).
- Rampe de largeur 0,040 / tick, profondeur 0,030, azimut 0,045, spread 0,045, basses 1,25 dB/tick ; `reverbDbForDepth = −31 + 26·d` (0 si d < 0,02) ; `wideScale` 1 sous 0,45 de side source, 0,22 à 1,30 (anti-surcharge des masters déjà larges).

### 3. Focus Engine (`FocusEngineV026`) — sans séparation de sources

- HOLD 700 ms, FIRST_HOLD 300 ms, EMA 0,16, `BAND_FOCUS_CONFIDENCE` 0,60.
- Niveau 1 (champ complet > 180 Hz) ; niveau 2 (champ aigu > 1,4 kHz seulement, si confiance ≥ 0,60 hors voix) ; **niveau 3 (séparation de sources) = étude seule, non intégré**. Le focus ne « nomme » aucun instrument ([FOCUS_ENGINE_V026.md](FOCUS_ENGINE_V026.md)).

### 4. Bass Intelligence commune (`BassIntelligenceV026`)

- Cible **toujours 0 dB** ; coupure seule, max −1,2 dB, si basses lourdes (sub ≥ 0,30 ou grave ≥ 0,42 ; relâche < 0,22 / 0,34), pas de 0,014 par tick (~3,5 s) ; `boostAllowed = false` ; mêmes règles dans les 3 modes ([BASS_INTELLIGENCE_V026.md](BASS_INTELLIGENCE_V026.md)).

### 5. Audio Quality Guardian (`AudioQualityGuardianV026`)

- **Seuils relatifs à la source** : `sideSoft = max(20 %, side source + 6 pt)`, `sideHard = max(26 %, side source + 10 pt)`, `corrSoft = min(0,20, corr source − 0,12)`, `corrHard = min(0, corr source − 0,22)`.
- **Vetos durs** (neutre 900 ms) : crête > 0,998 FS, true-peak estimé > +1,5 dBTP, ΔRMS > 1,8 dB, Δ basses > 1,8 dB, Δ centre > 2,5 dB, saut > 1,8. **Drapeaux souples** : dérive > 4,5 dB, saut, side, corrélation, basses ; 3 ticks souples non-largeur → neutre 500 ms ; **un drapeau de largeur seul avec référence source ne coupe pas la scène** (trim adaptatif ×0,82 toutes les 350 ms, jamais neutre) ; sans référence (`inSidePct = 0` et corrélation 1) → seuils absolus d'origine ([AUDIO_QUALITY_V026.md](AUDIO_QUALITY_V026.md)).

### 6. Intégration et conservé

- `EngineCore.setMusicSpatialV026` / `musicStageV026` (étape 2b ; s'il est installé, il remplace l'étage v0.25) ; `SmartEngine(enableSpatialV026 = true)` ; `EngineHub` : `SmartEngine(SAMPLE_RATE, enableSpatialV025 = false, enableSpatialV026 = true)`, pousse `smart.spatialDirectiveV026` et `engine.musicSpatialTelemetryV026()` ; diagnostics existants réutilisés (`v025Focus*` = azimut, `v025Spherical*` = spread, `v025Reverb*` = dB, `v025RestDeltaDb` = Δ centre).
- **UI inchangée** (aucun nouvel écran ; texte de la section « Identités musicales » du panneau SMART mis à jour : ILD 1,2 dB + ombre de tête 16 kHz → 2,2 kHz ; `V021UiContractTest` 7/7).
- **Aucun son ajouté** : la bibliothèque 59 sons / 20 moteurs, le détecteur d'événements v0.23 et le directeur de scènes v0.24 restent dans le code (tests v0.23/v0.24 verts) mais **déconnectés du chemin SMART** depuis v0.25 ; en v0.26 `enableSpatialV025 = false` et `enableSpatialV026 = true` dans l'application.
- **Version** : versionCode **33**, versionName `0.26.0-alpha01`.

## Validation (mesures JVM)

- **Tests : 624 tests JVM, 0 échec** (86 suites ; `./gradlew --offline --no-daemon testDebugUnitTest assembleRelease`, BUILD SUCCESSFUL in 5m 01s) dont `V026StageTest` 11/11, `V026BenchQcTest` 8/8, `V026AbComparisonTest` 1/1, `V025*` 16, `V024*` 18, `V023*` 11, `V021UiContractTest` 7/7 ([TEST_REPORT_V026.md](TEST_REPORT_V026.md)).
- **Banc A/B (14 matériaux × 8 configs = 112 rendus, 84 paires, 16 WAV)** : même extrait, même durée, même niveau ; 6 substituts synthétiques + 8 extraits réels libres ; configurations `original`, `director`, `cinematic`, `dreamscape`, `width_only`, `depth_only`, `focus_only`, `bass_only` ([AB_COMPARISONS_V026.md](AB_COMPARISONS_V026.md)).
  - **Tous modes** : |ΔRMS| ≤ 0,90 dB, crête sortie ≤ −0,26 dBFS, true-peak estimé ≤ +0,27 dBTP, **aucun boost de basses** (Δ basses −1,31…−0,03 dB sur les 3 modes ; +0,13 dB max en `depth_only`), dispersion inter-modes du Δ basses ≤ 0,70 dB par matériau, 151 ticks de veto / 9 300 (1,6 %) — largeur relative à la source et 13 ticks de dérive > 4,5 dB ; aucun veto crête, true-peak, ΔRMS, basses, centre ou saut.
  - **DIRECTOR** : largeur 0,06–0,16, profondeur 0,06–0,12, **azimut 0**, ITD 0 ; Δ side −0,22…+1,06 pt ; Δ équilibre (hors masters 0 dBFS) ≤ ±3,0 dB.
  - **CINEMATIC vs DIRECTOR** : largeur > DIRECTOR de +2,2 à +4,5 dB sur 9 matériaux (et +0,3 à +0,8 dB sur les 5 déjà larges/orchestraux), profondeur max > DIRECTOR + 0,15 sur les 14, **azimut 0**, balayage du champ 0,00 ; résidu niveau égalisé DIR↔CINE −8,85…−24,0 dB.
  - **DREAMSCAPE** : seul mode à déplacer le champ — ITD 39–239 µs (échantillonné à 50 ms), balayage du champ 3,2–16,8 dB après démarrage, fréquence dominante 0,075–0,320 Hz, |azimut| 0,14–0,64 (max 0,85 en chaîne 48 kHz : −0,37…+0,74), 0,075–0,32 Hz, focus aigu actif 0–95 % des ticks ; résidus DIR↔DREAM −9,54…−26,4 dB, CINE↔DREAM −10,05…−21,0 dB.
  - **Composants isolés** : `width_only` Δ side +0,2…+8,7 pt, 0 mouvement ; `depth_only` 0 mouvement, Δ basses ≤ +0,13 ; `focus_only` |azimut| 0,80, balayage du champ 2,5–17,0 dB sur 13/14 (0 sur source mono stricte `narrow_mono`) ; `bass_only` Δ basses −1,07…0,00 dB, 0 effet sur side/aigus/position.
  - **Chaîne complète 48 kHz (28 s)** : DIRECTOR az 0 / w 0,16 / d 0,12 / réverb −27,9 dB ; CINEMATIC az 0 / w 0,84 / d 0,78 / réverb −10,7 dB ; DREAMSCAPE az −0,37…+0,74 / w 0,67 / d 0,64 / réverb −14,4 dB ; écarts vs original −0,8 / −1,2 / −1,1 dB ; CINE−DREAM −19,0 dB ; DIR−CINE −13,2 dB.
- **Étage seul (48 kHz)** : passthrough bit-exact ; queue de réverbération sans basses −44,7 / −53,6 / −70,5 / −87,9 dBFS à 0,5 / 1 / 2 / 3 s puis silence exact ; **90,9 µs/bloc** (1,7 % du budget, 43–91 µs selon le run) ; mode `narrowFocus` vérifié (aigu déplacé 4,32 dB / 13 éch., bas-média non déplacé).
- **Performance banc (JVM 24 kHz, bloc 256 éch. = 10,67 ms)** : DIRECTOR 55–104 µs (moy. 69, ×102–×195), CINEMATIC 54–120 µs (moy. 74, ×89–×196), DREAMSCAPE 55–174 µs (moy. 82, ×61–×194) ; composants 6–38 µs en moyenne ; VM partagée → variations entre runs.
- **APK** : Release signé v2 (RSA 4096, CN=Sonic Sphere, empreinte cert SHA-256 `0d06d943ca9a2075a5752382d4e36594ead65d6f583974f380d643f30d4a0df7`), non debuggable, `com.sonicsphere` 0.26.0-alpha01 (33), `arm64-v8a` (4 libs), 144 771 037 octets, SHA-256 `9a79e9d2959406fb20a77c91c455e599338c3c16cfce46b5fa85cf7e9bd061b1` ; `apksigner verify` et `aapt2 dump badging` OK.

## Limites restantes (non masquées)

- **Aucune écoute humaine** : les mesures prouvent que les échantillons changent, que les 3 modes diffèrent (largeur, profondeur, mouvement, ITD), que la voix reste centrée et les basses jamais augmentées — **pas** que le rendu est perceptible, naturel ou agréable. **À écouter sur Pixel 6a / Android 16** ([PIXEL6A_VALIDATION_V026.md](PIXEL6A_VALIDATION_V026.md), `scripts/measure_android_v026.sh`).
- **Aucun test Pixel 6a / Android 16, instrumenté ni émulateur** ; UI non vue ; aucune mesure temps réel sur appareil (latence de sortie, CPU, GC, chauffe, batterie).
- **« Hikaru Nara » et « I Really Want to Stay at Your House » non testés** (morceaux non disponibles) : substituts synthétiques `pop_voice_stereo`, `piano_ballad_voice`, `electro_dance`, `rock_guitars`, `orchestra_crescendo`, `narrow_mono` + 8 extraits libres. Le diagnostic « DREAMSCAPE ajoutait des basses » vient du code et des mesures v0.25, pas d'une écoute de ces morceaux.
- **Pas de HRTF mesurée** : position binaurale paramétrique (ILD 1,2 dB, ITD ≤ 0,42 ms, ombre de tête one-pole 16 → 2,2 kHz sur le canal opposé) ; aucune prétention avant/arrière ni élévation ; la perception de l'ITD/ombre de tête n'existe qu'au casque (inexistante en mono/haut-parleur unique).
- **True-peak estimé** (Hermite ×4 sur l'instantané de 256 échantillons) ; **split LR4** (transitoire d'amplitude autour de 180 Hz / 1,4 kHz, phase non minimale).
- **Équilibre** : `wide_stereo_electronic` et `wide_decay_stereo` (crête source 0 dBFS) déclenchent le trim de crête (Δ équilibre +3,4 à +3,9 dB, ΔRMS −0,8 dB) : effet du limiteur sur un master déjà saturé, pas un effet spatial ; hors ces deux masters |Δ équilibre| ≤ 3,0 dB (`voice_choir` DIRECTOR +2,98 dB ; `dynamic_orchestra` +1,9 à +2,3 dB ; `calm_piano` −1,2 à −1,7 dB).
- **Mouvement du champ** : DREAMSCAPE 0,075–0,32 Hz (sous la résolution 0,1 Hz de la fenêtre d'analyse de 9,5 s pour les extraits réels) ; l'ITD max échantillonnée à 50 ms (39–239 µs) sous-estime le pic par bloc (≤ 357 µs). L'amplitude du balayage reste faible à l'oreille sur haut-parleur.
- **Matériaux déjà larges** : le gardien réduit la largeur une partie du temps (`wide_stereo_electronic` CINÉMATIQUE 21,3 %, DREAMSCAPE 15,4 %) ; `calm_piano` DIRECTOR met le mode neutre 5,3 % des ticks (dérive d'équilibre 4,63 dB > 4,5 dB sur un piano seul à silences).
- **Dérive de l'équilibre** sur `calm_piano` (4,61–4,63 dB) et `wide_stereo_electronic` (4,30–4,56 dB) : seuil 4,5 dB ponctuellement dépassé.
- **Niveau 3 du Focus Engine (séparation de sources) non intégré** (étude seule).
- **`lintDebug` non relancé** ; **PR GitHub impossible** (jeton sans `pull_requests: write`, HTTP 403) → merge `--no-ff` sur `main` (voir [AUDIT_V026.md](AUDIT_V026.md)).
