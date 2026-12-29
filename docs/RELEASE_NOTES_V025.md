# Notes de version — Sonic Sphere v0.25.0-alpha01 « SMART traite la musique : largeur, profondeur, focus, transitions, basses, dynamique »

**Date :** 29 décembre 2026 (travaux ; publication le 29 décembre 2026 à 04:24 UTC) · **Type :** pré-release de test GitHub · **versionCode :** 32 · **versionName :** `0.25.0-alpha01`
**APK :** `SonicSphere.apk`, **144 689 117 octets**, SHA-256 `62abe0909f812529f69d1e17a11d45a0b5cb10f08222ad5e7e951c46ab00e2d1` (Release signé v2, `arm64-v8a`, Android 10–15 / API 29–35).
**Fiche complète :** [docs/releases/v0.25.0-alpha01.md](releases/v0.25.0-alpha01.md) · **Audit :** [docs/AUDIT_V025.md](AUDIT_V025.md) · **Tests :** [docs/TEST_REPORT_V025.md](TEST_REPORT_V025.md) · **A/B :** [docs/AB_COMPARISONS_V025.md](AB_COMPARISONS_V025.md) · **Mesures :** [docs/measurements/v025/](measurements/v025/README.md).

> **Pré-release alpha, aucune écoute humaine, aucun Pixel 6a / Android 16, aucun test instrumenté ni émulateur, UI non vue.** Toutes les mesures sont JVM hors ligne (24 kHz pour l'A/B, 48 kHz pour les mouvements et la performance) sur VM cloud partagée ; true-peak estimé (Hermite ×4).

## Pourquoi v0.25

La v0.24 ajoutait des **sons** spatiaux et une spatialisation par voix. La mission v0.25 demande que **SMART traite la musique elle-même** — largeur, profondeur, focus, transitions, basses, dynamique — dans les **3 modes** (DIRECTOR / CINEMATIC / DREAMSCAPE), avec **3 identités réellement différentes**, **sans ajouter de son** (ni bruitage, ni texture, ni nappe), en réutilisant l'existant v0.24 / legacy, en **conservant l'UI** et la bibliothèque **59 sons / 20 moteurs** (code conservé, déconnectée du chemin SMART).

## Ce qui change

### 1. Étage audio dédié à la musique (`MusicSpatialStageV025`)
- Inséré dans `EngineCore.render` à l'étape **2b** : **après** les couches du preset utilisateur et **avant** espace, stéréo, dynamique, master et le **limiteur 0,97 inchangé**. Stéréo → stéréo, en place, **0 allocation** sur le thread audio, passthrough **bit-exact** quand le directeur est inactif.
- **Split M/S 3 bandes** par filtres à un pôle : basses < 180 Hz, bas-médium 180 Hz–2,5 kHz, aigus > 2,5 kHz.
- **Largeur** : seul le **side > 180 Hz** est élargi (side aigu ×1 + 0,70·largeur + 0,55·sphérique au plus ; côté maximal borné ×2,5) ; le **mid est compensé** pour limiter le grossissement ; **les basses ne sont jamais élargies**.
- **Profondeur / sphérique** : deux réflexions précoces amorties (12,5 ms et 21,3 ms, LP 5,2 kHz, prises sur le mid post-largeur), absorption de l'air (LP 17 kHz → ~7 kHz), atténuation de distance −1,5 dB max, **réverbération partagée** `ReverbUnit` (wet ≤ 0,20 ; pièce 0,56 / 0,66 / 0,74 ; prédélai 18 / 26 / 34 ms selon le style).
- **Focus** : panoramique **equal-power** des médiums/aigus (l'énergie est conservée), déplacement borné **±4,55 dB** (directeur : ±2,8 dB max), **jamais sous 180 Hz** ; **focus de bande** (niveau 2) : seule la bande **> 2,5 kHz** est panoramisée.
- **Garde audio** : lissage 150 ms par bloc ; **rider RMS** lent (τ 0,6 s, gain 0,80–1,25 vers le RMS d'entrée) ; **trim de crête** (cible 0,985 FS, plafond dur 0,998 FS) ; garde de largeur (side > 38 % → réduction, min 0,25) ; garde d'échelle si la crête brute dépasse 1,25 × la crête d'entrée au-dessus de 0,5 FS ; **silence numérique exact** quand tout est revenu au neutre.

### 2. Focus Engine (`FocusEngineV025`)
- **Niveau 1 — global** : largeur / profondeur / sphérique / basses sur toute la musique.
- **Niveau 2 — bande** : focus prudent de la seule bande > 2,5 kHz, autorisé **seulement avec une confiance suffisante** (DREAMSCAPE : `Instrument Journey`), désactivé sous protection vocale.
- **Niveau 3 — séparation de sources** : **étude seule, non intégré** (documenté dans [FOCUS_ENGINE_V025.md](FOCUS_ENGINE_V025.md)).
- Éléments évalués : NONE, VOICE, BASS, DRUMS, MELODY, INSTRUMENTS, AMBIENCE (table indexée par `ordinal`, bug corrigé) ; la voix est le seul élément jamais déplacé.

### 3. Bass Intelligence commune (`BassIntelligenceV025`)
- Mesure sub / grave / niveau basse ; **basses lourdes → aucun boost**, coupure légère si les basses envahissent, boost discret sinon ; gain borné **±1,5 dB** (DIRECTOR ±0,4 dB), lissé ; mêmes règles dans les 3 modes ([BASS_INTELLIGENCE_V025.md](BASS_INTELLIGENCE_V025.md)).

### 4. Directeur v0.25 (`SmartSpatialDirectorV025`) et Audio Quality Guardian
- **Observation initiale 1,2 s** puis porte de prudence `gate = clamp((confiance − 0,32)/0,28, 0, 1)` ; moments musicaux (CALM, INTRO, VERSE, BUILD, DROP, CHORUS, BREAK, RESUME, INSTRUMENTAL, PHRASE_END, TRANSITION) ; enveloppes DROP 2,4 s, BREAK 1,4 s, PHRASE_END 1,6 s, RESUME 1,6 s.
- **DIRECTOR** : borné sans focus (largeur ≤ 0,16, profondeur ≤ 0,10, sphérique ≤ 0,06, réverb ≤ 0,03, basses ±0,4 dB) — 5 libellés de mouvement, focus toujours 0 ([DIRECTOR_V025.md](DIRECTOR_V025.md)).
- **CINEMATIC** : événementiel (montée, impact, refrain, break, reprise, fin de phrase) — 7 mouvements, largeur ≤ 0,82, profondeur ≤ 0,60, sphérique ≤ 0,63, basses ≤ 1,0 dB, réverb ≤ 0,12, focus rare ≤ 0,22, **jamais de focus de bande** ([CINEMATIC_V025.md](CINEMATIC_V025.md)).
- **DREAMSCAPE** : mouvements de focus — `Spherical Focus` (centre → sphère → côtés → retour), `Focus Rotation`, `Instrument Journey` (bande > 2,5 kHz), `Perspective Shifting`, `Recentrage` — focus ≤ 0,62, sphérique ≤ 0,70, basses ≤ 0,9 dB, phase organique pilotée par l'énergie ([DREAMSCAPE_V025.md](DREAMSCAPE_V025.md)).
- **Lissage de sortie** : pas max par tick de 50 ms : 0,025 (largeur, profondeur, focus, sphérique), 0,006 (réverb), 0,08 dB (basses) ; le neutre, le veto et la protection vocale s'appliquent **immédiatement**.
- **Protection vocale** : voix détectée → largeur ≤ 0,08, profondeur ≤ 0,08, sphérique ≤ 0,06, réverb ≤ 0,03, focus ×0,25, pas de focus de bande.
- **Audio Quality Guardian** ([AUDIO_QUALITY_V025.md](AUDIO_QUALITY_V025.md)) : veto **dur** (crête > 0,999 FS, true-peak estimé > +1,5 dBTP, ΔRMS lissé > 1,8 dB, Δ bande > 180 Hz > 2,2 dB) → neutre 900 ms ; drapeaux **souples** (dérive d'équilibre > 3,5 dB, side > 38 % ou corrélation < 0,02, Δ basses > 1,8 dB) ; 3 ticks souples → neutre 500 ms ; mesures des bandes sur signaux reconstruits (non applicables si la bande porte < 2 % de l'énergie).
- **Diagnostics** : onglet SMART conservé ; la section technique expose composantes appliquées, focus / bande, basses, état du gardien, télémétrie de l'étage, raison d'un neutre ou d'un veto.

### 5. Conservé sans changement fonctionnel
- **UI actuelle** (aucun nouvel écran ; `V021UiContractTest` 7/7).
- **Bibliothèque 59 sons / 20 moteurs**, détecteur d'événements v0.23, directeur de scènes v0.24, panneur v0.24 : code conservé, **déconnecté du chemin SMART** quand `enableSpatialV025` est actif ; tests v0.23 et v0.24 toujours verts.
- **Version** : versionCode **32**, versionName `0.25.0-alpha01`.

## Validation (mesures JVM)

- **Tests : 604 tests JVM, 0 échec** (`./gradlew --offline --no-daemon testDebugUnitTest`, BUILD SUCCESSFUL in 6m 01s) dont `V025StageTest` 13/13, `V025BenchQcTest` 2/2, `V025AbComparisonTest` 1/1, `V024*` 18 tests, `V023*` 11 tests, `V021UiContractTest` 7/7 ([TEST_REPORT_V025.md](TEST_REPORT_V025.md)).
- **Banc A/B (18 matériaux × 7 configs = 126 rendus, 54 lignes de direction, 28 WAV)** : ticks appliqués 38–99 % ; taux de sortie ≤ −0,26 dBFS et true-peak estimé ≤ +0,27 dBTP sur les 3 styles ; |ΔRMS| ≤ 0,40 dB ; équilibre des extraits réels : |Δ| ≤ 0,11 dB (CINÉMATIQUE) / 0,18 dB (DREAMSCAPE) / 0,24 dB (DIRECTOR) ; DREAMSCAPE focus actif jusqu'à 98,6 % des ticks et focus de bande jusqu'à 74,9 % ; CINÉMATIQUE 0 tick de focus de bande ; DIRECTOR focus = 0 ; les 3 styles donnent des échantillons différents (écart vs original −26,5 à −14,4 dB, paires −13,1 à −30,4 dB) ; veto dû aux matériaux déjà larges (side > 38 %) et 6 ticks de crête sur une source à 0 dBFS ; 0 veto ΔRMS / Δ reste / Δ basses ([AB_COMPARISONS_V025.md](AB_COMPARISONS_V025.md)).
- **Mouvements / focus (48 kHz, 28 s, 7 sections)** : DIRECTOR 5 mouvements, largeur max 0,140 ; CINEMATIC 7 mouvements, largeur refrain 0,555, chemin focus 0,370 ; DREAMSCAPE 7 mouvements, **chemin de focus 4,919**, |focus| max 0,542, 4 changements de signe, 80 ticks de focus de bande ; 49/49 ticks de voix protégés dans les 3 styles ; pas max/tick respectés.
- **Performance (JVM 48 kHz, budget 5 333 µs/bloc)** : 42–76 µs/bloc en moyenne sur le dernier run (étage seul 42, étage actif 50–76), allocations **0,1–6,0 octets/bloc** (thread audio), thread de contrôle 22,6 µs et 15 048 octets par tick, **latence du chemin direct 0 échantillon** ; fortes variations selon la charge de la VM partagée ([measurements/v025/README.md](measurements/v025/README.md)).
- **APK** : Release signé v2 (RSA 4096, CN=Sonic Sphere, empreinte cert SHA-256 `0d06d943ca9a2075a5752382d4e36594ead65d6f583974f380d643f30d4a0df7`), non debuggable, `com.sonicsphere` 0.25.0-alpha01 (32), `arm64-v8a`, 144 689 117 octets, SHA-256 `62abe0909f812529f69d1e17a11d45a0b5cb10f08222ad5e7e951c46ab00e2d1` ; `apksigner verify` et `aapt2 dump badging` OK.

## Limites restantes (non masquées)

- **Aucune écoute humaine** : les mesures prouvent que les échantillons changent, que les styles diffèrent, que le focus déplace l'image, que le niveau et la crête sont tenus — pas que le rendu est perceptible ou agréable. **À écouter sur Pixel 6a / Android 16** ([PIXEL6A_VALIDATION_V025.md](PIXEL6A_VALIDATION_V025.md), `scripts/measure_android_v025.sh`).
- **Aucun test Pixel 6a / Android 16, instrumenté, ni émulateur** ; UI non vue ; aucune mesure temps réel sur appareil (ART, GC, latence de sortie, chauffe, batterie).
- **True-peak estimé** (Hermite ×4), sous-estime ~1 dB à fs/4 ; **split à un pôle** (focus 60 Hz : −0,14 à −0,20 dB ; side 60 Hz extrême +0,6 dB ; focus de bande 8 kHz ≈ −3,1 dB au lieu de −4,55 dB).
- **Niveau 3 du Focus Engine (séparation de sources) non intégré** (étude seule).
- **Chanson commerciale non testée** : substitut synthétique `electronic_voice_bass`.
- **Équilibre sur matériaux synthétiques** : queue de réverbération asymétrique sur tonalité grave stationnaire (`basses_tres_presentes` : −1,16 dB CINÉ / −1,66 dB DREAM) et focus DREAM sur `instruments_separes` (−1,75 dB) ; dérive lissée max 2,73 dB < seuil 3,5 dB ; extraits réels ≤ 0,18 dB.
- **Matériaux déjà larges** : le gardien annule la largeur une partie du temps (`real_wide_decay_stereo` : 38–39 % du temps appliqué ; `real_calm_piano` : 57–60 %) — comportement voulu, mais le traitement y est peu actif.
- **Thread de contrôle** : ~15 Ko alloués par tick (20 Hz) pour la télémétrie et le gardien.
- **`lintDebug` non relancé** ; **PR GitHub impossible** (jeton sans `pull_requests: write`, HTTP 403) → merge `--no-ff` sur `main` (voir [AUDIT_V025.md](AUDIT_V025.md)).
