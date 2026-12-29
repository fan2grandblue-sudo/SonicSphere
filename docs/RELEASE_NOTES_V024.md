# Notes de version — Sonic Sphere v0.24.0-alpha01 « Spatialisation SMART réelle + refonte de la direction artistique sonore »

**Date :** 28 décembre 2026 (travaux) · publication le 29 décembre 2026 à 01:47 UTC · **Type :** pré-release de test GitHub · **versionCode :** 31 · **versionName :** `0.24.0-alpha01`
**APK :** `SonicSphere.apk`, **144 558 045 octets**, SHA-256 `e48609168bba2c892455546ee94786f3ae7edb029fc42bed3f144b3f09eadcf2` (Release signé v2, `arm64-v8a`, Android 10–15 / API 29–35).
**Fiche complète :** [docs/releases/v0.24.0-alpha01.md](releases/v0.24.0-alpha01.md) · **Audit :** [docs/AUDIT_V024.md](AUDIT_V024.md) · **Tests :** [docs/TEST_REPORT_V024.md](TEST_REPORT_V024.md).

> **Pré-release alpha, aucune écoute réelle, aucun Pixel 6a / Android 16, aucun test instrumenté ni émulateur.** Toutes les mesures sont JVM hors ligne (24 kHz pour l'A/B, 48 kHz pour le panner/les mouvements/la performance), true-peak estimé (Hermite 4×).

## Pourquoi v0.24

Deux problèmes constatés à l'écoute en v0.23 : **la spatialisation SMART restait inaudible** et **la sélection des sons manquait de cohérence** (cloches sur un morceau électronique). L'audit du chemin audio ([AUDIT_SPATIAL_V024.md](AUDIT_SPATIAL_V024.md)) a trouvé cinq causes cumulées :

1. **Aucun gain spatial dédié** : `SpatialUnit` n'était appelé qu'avec `width`/`depth` sans panoramique par voix — aucun paramètre de position n'était transmis (gain « spatial » inexistant, pas seulement à zéro).
2. **Mute de scène sur musique chaude** : le garde-fou de mixage v0.23 mettait la scène à zéro dès que la musique était dense ou forte (cause directe du silence).
3. **`stageOutPeak` faux** : la télémétrie recopiait le pic du lit d'ambiance au lieu de la sortie de scène.
4. **Mouvements trop faibles** : mouvements d'amplitude réduite, peu de profondeur, pas de vraie propagation sphérique.
5. **`VoiceSynth.pluck()` cassé** : cordes pincées à ~12 Hz (rétroaction sur 4 096 échantillons) au lieu de la note.

## Ce qui change

### 1. Spatialisation réelle (`SpatialPannerV024`, `SpatialStageV024`)
- **Panneur paramétrique dédié** : equal-power + plancher, **ILD jusqu'à ±29,5 dB**, **ITD signé jusqu'à ±729 µs**, **ombre de tête dépendante de la fréquence** (−26 dB à 300 Hz, −38 dB à 6 kHz sur l'oreille cachée), **atténuation de distance** (−13,7 dB de 0 à 1), filtre d'élévation, avant/arrière ; `spatial = 0` → **mono exact** (corrélation 1,0000).
- **Gain spatial explicite par voix** : `spatialGain` demandé × force du style (CINÉMATIQUE 0,92, DREAMSCAPE 1,0, défaut 0,85), borné 0..1, avec télémétrie « demandé / appliqué » ; la scène n'est **plus jamais coupée** sur musique chaude — plafonds RMS de scène 0,55 / 0,60 / 0,45, duck borné 2,0 / 2,5 / 1,5 dB, garde 0,10, limiteur non utilisé pour compenser.
- **47 mouvements** (dont `STONE_IN_WATER` : centre → expansion → 2 tours autour de l'auditeur → éloignement → dissolution) ; **excursion, balayage de panorama, ILD, énergie spatiale** mesurés par cue, par bloc et dans l'UI.
- **Réverbération** : envoi dépendant de la distance (`reverbSend × (0,55 + 0,55 × spread) × gain × (1 − 0,85 × dist × spatialAmount)`), retour 0,66 — le direct spatialisé domine le retour.
- **`stageOutPeak`** reflète la vraie sortie de scène ; le diagnostic distingue mouvement demandé / accepté, paramètres transmis, traitement appliqué, gain effectif, énergie spatiale, cause d'un gain nul.
- **Compatibilité v0.23** : `setLegacyStageV023(true)` / `SmartEngine(sr, legacyStageV023 = true)` rejoue l'étage de scène et le directeur v0.23 d'origine (tests `V023StageTest` 10/10 et `V023AbComparisonTest` 1/1 verts ; la synthèse partagée des sons ayant été retravaillée en v0.24, rejouer le banc A/B v0.23 donne de légers écarts sur le bus et la sortie — Δ RMS jusqu'à 0,25 dB sur un cas — les CSV/WAV publiés dans `docs/measurements/v023/` sont conservés tels quels et font foi pour v0.23).

### 2. Bibliothèque : 59 sons, 20 moteurs
- **39 sons existants retravaillés** (audit son par son dans [SOUND_LIBRARY_V024.md](SOUND_LIBRARY_V024.md)) : `pluck()` réécrit, enveloppes et transitoires retravaillés, `PAD`/`STRING`/`BELL` adoucis, fins propres, zéro clic (48 premiers échantillons ≤ 0,133 ; 6 dernières ms ≤ 0,043).
- **20 nouveaux sons** et **7 nouveaux moteurs** : `PLOP` (gouttes), `LIQUID` (eau), `STREAM` (ruisseau/feuilles), `BREATH` (vent/souffle), `GLASS` (verre/harpe), `CHIME` (cloches douces, usage restreint), `GLITCH` (glitch musical discret) — 59 sons procéduraux, aucun échantillon, 100 % locaux.

### 3. Sélection artistique contextuelle
- **Profil musical local** (`MusicProfileAnalyzerV024`, 8 profils : électronique dense / avec voix / ambient, orchestral, rock, acoustique calme, mélancolique, ambiant ; + inconnu) à partir des seules métriques SMART existantes, avec preuves (classique = dynamique + largeur, rock = attaques + médiums/aigus + corps + peu de sub), hystérésis 700 ms, silence qui conserve le profil, raison lisible.
- **Métadonnées artistiques des 59 sons** : affinités, acceptables, refusés, 28 tags, rôle de fin de phrase.
- **Règles dures** ([MUSICAL_COMPATIBILITY_V024.md](MUSICAL_COMPATIBILITY_V024.md)) : **cloches et cristallins refusés** sur profil électronique **et** rock, y compris en fin de phrase ; **aucune note mélodique sous voix** sur électronique/rock ; aucun `SUB`/`BASS` sur passage chargé en basses ; aucun impact/riser/glitch sur passage calme ; **voix retenue par l'ancre de voix ou l'événement `VOICE_IN`** (verrou conservateur) ; **silence préféré** sous le seuil de compatibilité 0,56 ; anti-répétition (même son + même mouvement < 2,5 s) ; cooldowns.
- **Directeur v0.24** : les scènes existantes sont conservées et adaptées au profil/contexte ; CUT DREAM = sphères/orbites (pas de whoosh) ; DROP DREAM sur électronique chargé en basses = pierre dans l'eau (`WATER_DROP`/`SPHERICAL_PROPAGATION`, acceptables même sur ROCK, sans cloche) ; DROP CINÉ sur basses chargées = `REVERSE_IMPACT`.

### 4. Trois identités
- **DIRECTOR** : référence v0.22 intacte (0 cue, lit d'ambiance discret, Δ RMS −0,14…+0,33 dB, Δ balance ≤ 0,16 dB).
- **CINÉMATIQUE** : montées, impacts contrôlés, whoosh alternés L→R / R→L sur les coupes, expansion ; spatialisation 0,92.
- **DREAMSCAPE** : pierre dans l'eau, sphères, spirales, dispersion/convergence, scènes séparées par des **repos explicites** (calme : 13 cues sur 34 s, 32,3 % de repos, jamais de lit continu) ; spatialisation 1,0.

### 5. Diagnostics et onglet SMART
- Profil détecté + raison (features mesurées), événement, contexte, son sélectionné + raison + compatibilité, **raisons de refus** (« cloche interdite… », « passage déjà chargé en basses… »), mouvement, **gain spatial demandé / réellement appliqué**, état du moteur spatial, énergie spatiale, ILD max, balayage, excursion, état du bus, raison d'un NO_OP.

## Validation (mesures JVM)

- **Tests : 588 tests JVM, 0 échec** (`./gradlew --no-daemon testDebugUnitTest`, BUILD SUCCESSFUL) dont `V024StageTest` 13/13, `V024BenchQcTest` 4/4, `V024AbComparisonTest` 1/1, `V023StageTest` 10/10, `V023AbComparisonTest` 1/1 (aucune régression).
- **Panneur** : ILD ±29,46 dB, ITD ±729,2 µs, distance −13,68 dB, ombre 300 Hz −26,08 dB / 6 kHz −38,14 dB, mono exact à `spatial = 0` ([panner_v024.csv](measurements/v024/panner_v024.csv)).
- **Mouvements (14 mesurés à 48 kHz)** : balayage fenêtré 2,96–23,96 dB, énergie latérale ON ≥ OFF, excursion 0,37–0,92, corrélation ON/OFF 0,57–0,98, OFF immobile ([spatial_movements.csv](measurements/v024/spatial_movements.csv)).
- **Banc A/B (15 matériaux × 6 configs, 90 rendus)** : **0 cue abandonné**, profils **15/15** acceptés, **0 cloche** sur `electronic_voice_bass`/`electronic_dense`/`wide_stereo_electronic`/`rock`, `calm`/CINÉ 0 cue et bus à −240 dBFS, DROP CINÉ/DREAM disjoints, Δ RMS sortie −0,26…+0,84 dB, Δ balance −0,47…+0,25 dB, vrai-peak estimé ≤ +0,22 dBTP, limiteur ≤ 0,26 dB, énergie spatiale 12–24 % des sorties ON, `same_sound_within_2s = 0` partout ([AB_COMPARISONS_V024.md](AB_COMPARISONS_V024.md)).
- **Performances (JVM hors ligne, 48 kHz, budget 5 333 µs/bloc)** : étage OFF 34 µs/bloc, CINÉ typique 421 µs, DREAM typique 568 µs, stress 8 voix 666 µs ; **allocations 0,2 / 276–513 octets par bloc — pas zéro strict** ([PERFORMANCE_V024.md](PERFORMANCE_V024.md)).
- **APK** : Release signé v2, RSA 4096, non debuggable, `com.sonicsphere` 0.24.0-alpha01 (31), `arm64-v8a`, 144 558 045 octets, SHA-256 `e48609168bba2c892455546ee94786f3ae7edb029fc42bed3f144b3f09eadcf2` ; `apksigner verify` et `aapt2 dump badging` OK.

## Limites restantes (non masquées)

- **Aucune écoute humaine** : les mesures prouvent que les échantillons changent, que le balayage L/R existe, que ON diffère de OFF — pas que l'effet « tourne autour de la tête » à l'oreille. **À écouter sur Pixel 6a / Android 16** ([TEST_PROTOCOL_V024.md](TEST_PROTOCOL_V024.md)).
- **Aucun test Pixel 6a / Android 16, instrumenté, ni émulateur** ; aucune mesure temps réel sur appareil (ART, GC, latence de sortie, chauffe, batterie).
- **HRTF-lite paramétrique** (ILD/ITD/ombre/élévation), pas une HRTF mesurée ; true-peak **estimé** (Hermite 4×).
- **Chanson commerciale non testée** : scénario synthétique `electronic_voice_bass` (substitut explicite).
- **Allocations résiduelles** 276–513 octets/bloc avec l'étage actif (pas zéro strict) ; maxima p99/max du banc de perf pollués par la VM partagée.
- **Heuristique de profil** calée sur 15 matériaux (24 kHz) : confiances 0,57–0,68 sur `calm_piano`/`rock`/`melancholic_nocturne`, 1–5 bascules par morceau, `calm` lu `ORCHESTRAL` ; d'autres morceaux peuvent être mal classés.
- **Faux positifs du détecteur v0.23** : `calm_piano` en CINÉ reçoit une Montée + un Impact (3 cues, 14,3 % de l'énergie du bus) ; `melancholic_nocturne` 11–13 cues ; 1re coupe de `cuts` manquée (6/7) ; DROP final de `orchestral_build` manqué (11/13 événements de vérité).
- **1 cue transitoire** : sur `cuts`/DREAM, `orbital_resonance` (cristallin) est joué à 6,21 s sur un `VOICE_IN` avant la bascule du profil vers `ELECTRONIC_VOCAL` ; les coupes (`CUT`) ne reçoivent aucune cloche.
- **44 des 47 mouvements** non exercés par le banc « mouvements » (14 mesurés, 1 par famille) ; **`lintDebug` non relancé** ; **PR GitHub impossible** (jeton sans `pull_requests: write`, 403) → merge `--no-ff` sur `main` (voir [AUDIT_V024.md](AUDIT_V024.md)).
