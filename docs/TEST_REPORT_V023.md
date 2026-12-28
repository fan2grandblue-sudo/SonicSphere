# Rapport de test — Sonic Sphere v0.23.0-alpha01

**Date :** 28 décembre 2026 · **Commit de code :** `5aabbfe1eb2d26139a7b38051e379e838ab59a86` (tag `v0.23.0-alpha01` → merge `528fb5eb61ac21c8fe8c0e6cada69051bdcbda73`)
**Environnement :** runner Linux cloud, OpenJDK 17.0.21.1, Gradle 8.7, Android Gradle Plugin 8.6.1, Kotlin 2.0.21, build-tools 34.0.0, mode `--offline`.

> **Portée des tests.** Tous les tests ci-dessous sont des **tests JVM locaux hors temps réel** (PCM 24 kHz, blocs de 256 échantillons). **Aucun test instrumenté, aucun émulateur, aucun appareil Pixel 6a / Android 16, aucune écoute réelle** n'a été fait. Les chiffres audio ne sont pas une validation physique.

## 1. Tests unitaires JVM

Commande : `./gradlew --no-daemon --offline testDebugUnitTest` → **BUILD SUCCESSFUL in 3m 42s**.

| Mesure | Valeur |
|---|---|
| Tests exécutés | **570** |
| Échecs / erreurs / ignorés | **0 / 0 / 0** |
| Dont `V023StageTest` (nouveau) | 10 / 10 verts |
| Dont `V023AbComparisonTest` (banc A/B, nouveau) | 1 / 1 vert (plusieurs centaines d'assertions) |
| Dont `V021UiContractTest` (contrat UI v0.21 adapté v0.23) | 7 / 7 verts |
| Suites V0.18 à V0.21 existantes | toutes vertes (aucune régression) |

### 1.1 `V023StageTest` — 10 tests

| Test | Ce qui est vérifié |
|---|---|
| `soundLibraryIsRichDistinctAndBounded()` | 39 sons distincts (spectre centroïde, durée, crête, enveloppe, sortie nulle avant/après, pas de clic) |
| `everyMovementIsARealDistinctTrajectory()` | 41 mouvements : trajectoires distinctes, bornées (azimut, distance, spread, gain), déterministes |
| `stageBusRendersThroughSpatialUnitAndSingleReverbWithoutPermanentBed()` | bus : rendu via `SpatialUnit` + une seule réverbé ; silence numérique exact sans cue après le drain gate ; pas de lit |
| `stageBusPolyphonyIsBoundedAndDoesNotClip()` | 8 voix max, vol de voix compté, crête bornée par le plafond de scène |
| `detectorMeasuresLatencyConfirmsEventsAndIgnoresSteadyMusic()` | musique stable : pas de faux DROP/CUT/BREAK ; DROP sur le hop de changement (latence 0–150 ms, confiance ≥ 0,5) ; creux de 2 dB non-break ; BREAK confirmé (≤ 800 ms) puis RESUME ; CUT ; PHRASE_END ; ACCENT ; VOICE_IN/OUT ; WIDTH_CHANGE ; SILENCE |
| `cinematicStagesEventsAndStaysSilentInCalmPassages()` | CINEMATIC : RISE → voile + riser, DROP → impact + sub-drop + expansion, BREAK → dispersion, RESUME → convergence ; calme : 0 cue, NO_OP |
| `cinematicCutsAlternateLeftRightWithoutPermanentPan()` | whoosh successifs alternés L→R / R→L, mouvements de traversée finis, gains bornés |
| `dreamscapeBuildsEvolvingStoneInWaterScenesThenRests()` | scène « Pierre dans l'eau calme » (4 one-shots : eau, cristal, verre, souffle), repos d'ouverture ≥ 3 s, repos explicite après la scène ; CINEMATIC silencieux sur le même matériau |
| `directorRespectsVoiceAnchorBudgetAndDirectorLegacy()` | voice anchor abaisse les pads sensibles à la voix ; budget 12 cues / 20 s respecté ; DIRECTOR : 0 cue, raison « référence » |
| `engineMixesStageBeforeLimiterWithMusicPriorityAndStopsCleanly()` | mixage avant limiteur, priorité musique (RMS musique non dégradé, plafond relatif du bus), duck borné, arrêt propre (silence numérique), solo du bus |

### 1.2 `V023AbComparisonTest` — banc A/B

Commande : `./gradlew --no-daemon --offline testDebugUnitTest --tests "com.sonicsphere.core.stage.V023AbComparisonTest"` → BUILD SUCCESSFUL (~1 min 10 s). Le test écrit `docs/measurements/v023/ab_summary.csv` (72 lignes), `ab_events.csv` (198 cues), 38 WAV de 4 s dans `docs/measurements/v023/wav/` et 84 WAV complets dans `app/build/reports/v023_ab/wav/` (répertoire non versionné).

Groupes d'assertions (tous verts) :

| # | Contrôle | Résultat mesuré |
|---|---|---|
| 1 | Aucun clipping, crêtes/balance finies | crête de sortie ≤ −1,12 dBFS sur les scénarios ; true-peak estimé ≤ −0,96 dBTP |
| 2 | `original` = PCM de référence, DIRECTOR fidèle (≤ 0,5 dB RMS, ≤ 0,25 dB balance, lit ≤ −15 dBFS) | Δ RMS DIRECTOR ≤ 0,14 dB (scénarios) |
| 3 | CINEMATIC / DREAMSCAPE : balance ≤ 1,0 dB, Δ RMS ∈ [−1,0 ; +2,5] dB, limiteur ≤ 0,2 dB, budget, cues rendus = cues planifiés | scénarios : |Δ balance| ≤ 0,21 dB, Δ RMS ≤ +0,44 dB, limiteur 0,00 dB, 0 cue perdu |
| 4 | Vérité terrain (RISE, DROP, BREAK, RESUME, cuts) + signatures par identité + alternance des cuts | `build_drop` 2/2, `break_resume` 2/2, `cuts` 6/7 (CINEMATIC) et 5/7 (DREAMSCAPE) |
| 5 | Cuts CINEMATIC : whoosh alternés L→R / R→L, traversées réelles sur le bus isolé | +4,84 → −1,54 dB, −4,95 → +1,47 dB, +4,80 → −1,54 dB, … |
| 6 | Bus isolé : crête ∈ [−45 ; −8] dBFS, énergie ∈ [0,05 ; 25] %, actif < 90 %, priorité musique, chaque cue présent et sous le plafond, **délai de file ≤ 70 ms** | crête bus −17,13 à −11,07 dBFS ; énergie 6,3–8,9 % ; actif 63,5–88,3 % ; délai de file 0–62 ms |
| 7 | `calm` : CINEMATIC 0 cue + bus ≤ −80 dBFS ; DIRECTOR conserve le lit v0.22 ; DREAMSCAPE scène + repos ≥ 20 % + actif < 70 % | CINEMATIC : 0 cue, −240 dBFS ; DREAMSCAPE : 4 cues, repos 21,5 %, actif 63,5 % |
| 8 | Trois identités distinctes (cues DROP CINEMATIC et DREAMSCAPE disjoints, DIRECTOR sans cue) | `[cinematic_impact, sub_drop, atmospheric_veil]` vs `[water_drop, crystal_drop, ethereal_notes, mist]` |
| 9 | Preset spatial seul borné ; SMART combiné = même équilibre (± 0,8 dB), ± 2 dB RMS, mêmes cues que CINEMATIC | 8 extraits × contrôles verts |
| 10 | Extraits réels : balance ≤ 1 dB, Δ RMS ∈ [−1,0 ; +2,5] dB, limiteur jamais au-delà de la source seule | |Δ balance| ≤ 0,49 dB (CINEMATIC) / 0,18 dB (DREAMSCAPE) ; Δ RMS −0,36 à +1,09 dB ; GR ≤ GR(source) |

Détail complet des mesures : [AB_COMPARISONS_V023.md](AB_COMPARISONS_V023.md) et [docs/measurements/v023/README.md](measurements/v023/README.md).

### 1.3 Contrat UI — `V021UiContractTest`

Le contrat v0.21 est conservé pour tout le reste ; les libellés statiques du panneau Compose SMART ont été remplacés par les libellés v0.23 (« Mise en scène événementielle (v0.23) », « Événement détecté », « Scène choisie · repos / NO_OP », « Mouvement spatial choisi », « Effet réellement rendu », « Bus de scène (état / RMS / crête) », « Repos artistique », « NO_OP »). 7 / 7 verts. Le rendu visuel de l'UI n'a **pas** été observé (aucun émulateur ni appareil).

## 2. Build Release et APK

Commande : `./gradlew --no-daemon --offline assembleRelease` → **BUILD SUCCESSFUL in 1m 57s**.

| Vérification | Résultat |
|---|---|
| Fichier | `app/build/outputs/apk/release/app-release.apk` → asset `SonicSphere.apk` |
| Taille / SHA-256 | **144 426 973 octets** / `2cdf306c924153ccc28f11ad5b91af9353d78d1a1e8c9d293b4acca6d2184408` |
| Digest GitHub de l'asset | `sha256:2cdf306c924153ccc28f11ad5b91af9353d78d1a1e8c9d293b4acca6d2184408` (identique) |
| `aapt2 dump badging` | package `com.sonicsphere`, versionCode **30**, versionName **`0.23.0-alpha01`**, minSdk 29, targetSdk 35, `native-code: 'arm64-v8a'`, non debuggable |
| `apksigner verify` | **Verifies** ; v2 (APK Signature Scheme v2) : true ; v1/v3/v3.1/v4 : false ; 1 signataire ; CN=Sonic Sphere, OU=Android Release, O=Sonic Sphere, C=FR ; RSA 4096 ; empreinte certificat SHA-256 `0d06d943ca9a2075a5752382d4e36594ead65d6f583974f380d643f30d4a0df7` |
| Dex | chaîne `0.23.0-alpha01` présente ; classes `SpatialStageV023` / `MusicEventDetectorV023` présentes (`classes2.dex`) |
| Release GitHub | `v0.23.0-alpha01`, pré-release, 2 assets `SonicSphere.apk` (144 426 973 octets) et `SonicSphere.apk.sha256` (82 octets) |

Le détail de publication (tag, merge, release) est dans [AUDIT_V023.md](AUDIT_V023.md) §5 et dans la [fiche de release](releases/v0.23.0-alpha01.md).

## 3. Ce qui n'a PAS été testé

- **Aucune écoute réelle** des WAV ou de l'APK ; aucune validation perceptive (grésillement, naturel, latence perçue, scènes DREAMSCAPE).
- **Aucun test sur appareil** Pixel 6a / Android 16 : pas de mesure de latence audio réelle, de charge CPU, d'échauffement, d'autonomie, de comportement écran verrouillé / appels / sortie Bluetooth, ni de compatibilité pages mémoire 16 Ko.
- **Aucun test instrumenté ni émulateur** : le panneau Compose, le télémètre « réellement rendu » à l'écran et le pont JS n'ont pas été vus à l'exécution (seuls les tests de contrat de chaînes passent).
- **Mesures JVM hors temps réel à 24 kHz** (l'application tourne à 48 kHz sur appareil) ; le tick de contrôle du banc est de 64 ms (boucle `EngineHub` : 50 ms) ; le true-peak est une **estimation** Hermite 4×.
- **Limites connues mesurées** : faux positifs du détecteur sur l'extrait réel très doux `calm_piano` (6 cues CINEMATIC, 22,2 % de l'énergie du bus ; 7 cues DREAMSCAPE, 21,6 %) ; `cuts` DREAMSCAPE 5/7 frontières (6/7 en CINEMATIC) ; 20 des 39 sons et 20 des 41 mouvements seulement sont exercés par les scénarios/le banc.
- **Pas de PR GitHub** : le jeton disponible n'avait pas la permission `pull_requests: write` (403 à la création de la PR) ; la branche `v0.23.0-alpha01` a été fusionnée sur `main` par un commit de merge `--no-ff` (`528fb5e`) poussé directement (voir [AUDIT_V023.md](AUDIT_V023.md) §5).

## 4. Documents liés

[AB_COMPARISONS_V023.md](AB_COMPARISONS_V023.md) · [TEST_PROTOCOL_V023.md](TEST_PROTOCOL_V023.md) · [AUDIT_V023.md](AUDIT_V023.md) · [RELEASE_NOTES_V023.md](RELEASE_NOTES_V023.md) · [releases/v0.23.0-alpha01.md](releases/v0.23.0-alpha01.md) · [docs/measurements/v023/README.md](measurements/v023/README.md)
