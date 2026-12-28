# SMART Cinematic Director — Sonic Sphere v0.23.0-alpha01

**Objet :** décrire le fonctionnement réel du directeur de mise en scène v0.23 : « la musique dicte la mise en scène » (événements musicaux → scènes, textures et mouvements spatiaux réels via le moteur spatial existant), les trois identités DIRECTOR / CINEMATIC / DREAMSCAPE, et ce qui est vérifié.

**Version :** `0.23.0-alpha01` (versionCode 30) · **Date :** 28 décembre 2026.
**Nature des données :** mesures **hors temps réel en JVM** (tests `V023StageTest`, `V023AbComparisonTest`) ; **aucune écoute réelle, aucun test Pixel 6a / Android 16, aucun test instrumenté ni émulateur** n'a été effectué. Les chiffres cités viennent de [`docs/measurements/v023/`](measurements/v023/).

## 1. Principe

- **Aucune minuterie ne déclenche d'effet** : le directeur ne réagit qu'aux événements produits par `MusicEventDetectorV023` (et à l'état courant : caractère musical, validité du signal). Une piste calme ou incertaine donne **NO_OP** (le morceau reste seul).
- **Aucun lit continu** : plus de nappe de bruit permanente. Chaque son est un **one-shot synthétisé** (`VoiceSynth`), placé dans l'espace par `SpatialUnit` et envoyé dans **une seule** réverbération (`ReverbUnit`). Sans cue ni queue de réverbération, la sortie du bus est un **silence numérique exact**.
- **« Le silence est une décision artistique valide »** : le repos explicite fait partie de la partition (repos après scène, ouverture sans scène, NO_OP en contexte calme).

## 2. Trois identités

| Identité | Chemin réel | Comportement |
|---|---|---|
| **DIRECTOR** | `AtmosphereMixer` v0.22 **inchangé** (`CinematicStageSystem.inactive` renvoie seulement un plan désactivé, raison « chemin de référence v0.22 inchangé ») | Bus d'ambiance discret d'origine, **aucun cue cinématique** (0 cue sur tous les scénarios et extraits du banc). |
| **CINEMATIC** | `CinematicStageSystem` = `MusicEventDetectorV023` + `CinematicDirectorV023` → `StagePlan.cues` → file de cues `EngineHub` → `SpatialStageV023` (dans `EngineCore`) | Gestes de partition de film : voile + riser en montée, impact + sub-drop + ouverture au drop, brume en dispersion au break, montée inversée à la reprise, whoosh traversant alterné aux cuts, cloche qui se dissout en fin de phrase. **Aucun ajout en passage calme.** |
| **DREAMSCAPE** | Même chaîne `CinematicStageSystem` → `SpatialStageV023` | Scènes évolutives « pierre dans l'eau calme » : goutte centrale → anneau qui s'élargit → verre en orbite → souffle en profondeur, suivies d'un **repos explicite**. Palette verre / cordes frottées / aérien, trajectoires complexes, queues plus longues ; moins de cues par scène, plus de respiration. |

Dans les styles CINEMATIC et DREAMSCAPE, l'ancien mixer de nappe (`AtmosphereMixer`) est **arrêté** : `EngineHub` bascule sur `engine.setStage(true, style)` et coupe `engine.setAtmosphere(false, null)`.

## 3. Chaîne de décision

1. **Analyse** (fil de contrôle, ticks ~50 ms dans l'application ; 64 ms dans le banc) : `AnalysisMetrics` existant (RMS, flux spectral, ratios de bandes, transitoire, percussivité, side/mid, score de voix, section).
2. **Détection** : `MusicEventDetectorV023.update(...)` → `DetectorSnapshot` (événement, confiance, latence mesurée, raison, état `rising` / `inBreak`, `stepDb`). Détail : [MUSIC_EVENT_DETECTION_V023.md](MUSIC_EVENT_DETECTION_V023.md).
3. **Direction** : `CinematicDirectorV023.decide(...)` → `StagePlan` (scène, repos, `noOp`, son/mouvement choisis, `cues: List<StageCueSpec>`, raison lisible, compteurs de budget).
4. **File de cues** : `EngineHub` ajoute `stagePlan.cues` à `stageCueQueue` (file **triée par `atMs`**, `seed` départage, plafond 32 cues) et déclenche, à chaque tick, toutes les cues dont `atMs <= now` via `engine.triggerStageCue(...)` ; une cue en retard de plus de 2,5 s est abandonnée. `phase` de chaque cue est dérivée du `seed` (décorrélation déterministe des trajectoires).
5. **Rendu audio** : `EngineCore` pousse la requête dans un anneau SPSC (32 entrées, sans verrou) → `SpatialStageV023.trigger(...)` sur le fil audio → `render(...)` → mixage avant le limiteur. Détail : [SPATIAL_ENGINE_INTEGRATION_V023.md](SPATIAL_ENGINE_INTEGRATION_V023.md).

`SmartEngine` expose `stagePlan`, `lastStageSnapshot` (`DetectorSnapshot`) ; `EngineHub` fusionne le plan et la télémétrie audio dans `AtmosphereDiagnostics` (voir §8).

## 4. Événements → réaction

`CinematicDirectorV023` traite un événement **une seule fois** (`eventSerial`), avec un contexte actif pour ACCENT et PHRASE_END.

| Événement | CINEMATIC | DREAMSCAPE |
|---|---|---|
| **DROP** | Scene « Impact cinématique : expansion » : `CINEMATIC_IMPACT` / `CENTER_BURST` (+0 ms), `SUB_DROP` / `SPHERICAL_FADE` (+40 ms), `ATMOSPHERIC_VEIL` / `EXPANDING_RING` (+130 ms). Durée de scène 7,5 s, repos +12 s. Anti-répétition 1,5 s (`lastDropAtMs`). | Scene « Drop : pierre dans l'eau » : `WATER_DROP` / `CENTER_BURST` (0), `CRYSTAL_DROP` / `EXPANDING_RING` (+330 ms), `ETHEREAL_NOTES` / `SPIRAL_OUT` (+1 250 ms), `MIST` / `RADIAL_DIFFUSION` (+3 300 ms). Durée 8,2 s, repos +13 s. |
| **RISE** | Scene « Montée : voile et expansion (build) » : `ATMOSPHERIC_VEIL` / `SPIRAL_OUT` (0). Si la montée tient ≥ 2,2 s de plus et que le dernier événement a < 5 s : scene « Montée : souffle ascendant », `RISER` / `ASCENDING`. Durée 6 s puis 5,2 s. | Scene « Montée intérieure (build) » : `BOWED_STRINGS` / `SPIRAL_IN` (0). Continuation : scene « Montée onirique : spirale », `HARMONIC_WAVES` / `HELIX`, 5,2 s. |
| **BREAK** | Scene « Respiration : dispersion (break) » : `MIST` / `RADIAL_DIFFUSION` (0), `GLASS_RESONANCE` / `RECEDING_ECHO` (+280 ms), 4,6 s. Repos remis à 0 (un break n'est pas un repos). | Scene « Dispersion onirique (break) » : `WATER_DROP` / `SPHERICAL_FADE` (0), `ETHEREAL_BREATH` / `RADIAL_DIFFUSION` (+300 ms), `MIST` / `SPHERICAL_FADE` (+950 ms), 5,4 s. |
| **RESUME** | Scene « Retour : convergence (reprise) » : `REVERSE_RISE` / `FAR_TO_NEAR` (0), `CINEMATIC_SWELL` / `EXPANDING_RING` (+140 ms), 4,4 s, repos +10 s. | Scene « Retour de l'eau (reprise) » : `CRYSTAL_DROP` / `FAR_TO_NEAR` (0), `GLASS_RESONANCE` / `SPHERICAL_WAVE` (+220 ms), `ETHEREAL_BREATH` / `SPIRAL_IN` (+900 ms), 5,2 s, repos +11 s. |
| **CUT** | Scene « Traversée rapide (cut) » (1 s) : `WHOOSH` / `LEFT_TO_RIGHT` ou `RIGHT_TO_LEFT` en **alternance stricte** ; tous les 4 cuts : `REVERSE_IMPACT` / `SPHERICAL_ORBIT`. Repos remis à 0. | Scene « Traversée cristalline (cut) » (1,3–1,5 s) : `CRYSTAL_DROP` / `PASSING_SPHERE` ou `DOUBLE_ORBIT` en alternance ; 1 cut sur 3 : `DIGITAL_SPARKLES` / `CROSS_ORBIT`. |
| **PHRASE_END** | **Contexte actif seulement.** Scene « Résolution de phrase : cloche qui se dissout » : `SOFT_BELL` / `RECEDING_ECHO`, 3,6 s, repos +8 s. | **Contexte actif seulement.** Scene « Résolution de phrase : verre qui s'éloigne » : `GLASS_RESONANCE` / `RECEDING_ECHO`, 4,2 s, repos +9 s. |
| **TRANSITION** | Si aucune scène en cours et ≥ 6 s depuis le dernier cue de transition : scene « Transition : piano qui s'éloigne », `LOW_PIANO` / `NEAR_TO_FAR`, 4,6 s. | Scene « Transition : corde qui tourne », `PLUCKED_STRING` / `WAVE_SPIRAL`, 3 s. |
| **ACCENT** | **Contexte actif seulement**, si aucune scène, hors repos, ≥ 3 s depuis le dernier accent : `SOFT_PERCUSSION` / `PASSING_SPHERE` (cue hors scène, gain 0,46). | `CIRCULAR_RESONANCE` / `EXPANDING_RING` (gain 0,44). |
| **VOICE_IN / VOICE_OUT / WIDTH_CHANGE** | Information seule : pas de cue ; `voiceAnchor` réduit le gain des sons sensibles à la voix (× 0,55) et des nappes (`PAD`, × 0,80). | Idem. |
| **SILENCE / NONE** | Arrêt immédiat : plan `noOp`, scène vidée, aucune cue (`Silence ou pause : arrêt immédiat, aucun ajout`). | Idem. |

### Contexte actif

`activeContext = EPIC || INTENSE || BUILD || TRANSITION`. En **CALM, MELANCHOLIC, NEUTRAL, BREAK**, `ACCENT` et `PHRASE_END` ne programment rien (NO_OP) ; les événements structurels (DROP, RISE, CUT, BREAK, RESUME) restent traités.

### Scènes d'ambiance (sans événement)

Une scène d'ambiance ne démarre que si le directeur est **libre et reposé** : aucune scène en cours, `now >= restUntilMs`, ≥ 1,6 s sans événement, ≥ 1,2 s sans cue, **musique non montante** (`!snap.rising`), et **≥ 3 s d'observation valide** (repos d'ouverture explicite). En CINEMATIC, elle n'existe qu'en contexte EPIC/INTENSE (`CINEMATIC_SWELL` / `EXPANDING_RING` + `LOW_PIANO` / `CENTER_BURST`, scene « Ouverture cinématographique », 6 s, repos +11 s) ; en calme, CINEMATIC n'ajoute rien.

| Scène d'ambiance DREAMSCAPE | Contexte | Cues | Durée / repos |
|---|---|---|---|
| **Pierre dans l'eau calme** | calme, mélancolique, neutre (et par défaut) | `WATER_DROP` / `CENTER_BURST` (0), `CRYSTAL_DROP` / `EXPANDING_RING` (+380 ms), `GLASS_RESONANCE` / `SPIRAL_OUT` (+1 250 ms), `ETHEREAL_BREATH` / `DEPTH_ORBIT` (+2 900 ms) | 8,6 s + repos 11 s |
| **Œil du cyclone** | EPIC, INTENSE | `LOW_PIANO` / `CENTER_BURST` (0), `BOWED_STRINGS` / `SPIRAL_IN` (+450 ms), `GLASS_RESONANCE` / `DOUBLE_ORBIT` (+2 100 ms), `HARMONIC_WAVES` / `SPHERICAL_ORBIT` (+4 300 ms) | 9,5 s + repos 12 s |
| — | BUILD, TRANSITION | aucune scène d'ambiance (la montée ou la transition appartient aux événements) | — |

Le repos après scène est de **10 s en CINEMATIC** et **11 s en DREAMSCAPE** (`restAfterSceneMs`), 12 s après « Œil du cyclone » et 13 s après un drop DREAMSCAPE. Pendant le repos, le plan porte `rest = true`, `restRemainingMs`, `scene = "Repos artistique"` et la raison « Repos artistique : aucun ajout pendant encore N s — le morceau reste seul (silence choisi) ».

## 5. Budgets, gains et garde-fous

| Règle | Valeur codée |
|---|---|
| Budget de cues / fenêtre glissante 20 s | **12** en CINEMATIC, **14** en DREAMSCAPE (`budgetAllows`) |
| Réservation de voix (diagnostic) | `voicesBudget` = 2 (CINEMATIC) / 3 (DREAMSCAPE) |
| Délai minimal entre deux DROP | 1 500 ms (`lastDropAtMs`) |
| Délai minimal entre deux cues de transition | 6 000 ms |
| Délai minimal entre deux cues d'accent | 3 000 ms |
| Anti-répétition par son | 180 ms (`CRYSTAL_DROP`) à 3 000 ms (`RISER`, `HARMONIC_WAVES`) ; p.ex. `WHOOSH` 200 ms, `WATER_DROP` 700 ms, `MIST` 1 000 ms, `CINEMATIC_IMPACT` 2 000 ms, `ATMOSPHERIC_VEIL` / `BOWED_STRINGS` 2 500 ms |
| Échelle de confiance | `gain = gain nominal × (0,80 + 0,20 × confiance d'analyse)`, borné 0,20–1,0 |
| Ancrage voix | sons `voiceSensitive` × 0,55 ; nappes `PAD` × 0,80 |
| Observation initiale | CINEMATIC 1 500 ms, DREAMSCAPE 700 ms avant toute réaction ; 3 000 ms avant une scène d'ambiance |

## 6. Alternance des cuts (CINEMATIC)

- `cutSide` n'avance **que si le whoosh a réellement été émis** (`emitSeq(...) > 0`) : deux whoosh successifs ne partent jamais du même côté, même si un `REVERSE_IMPACT` (1 cut sur 4) interrompt la série.
- Un cut émet un seul whoosh (durée 1,1 s, traversée filtrée 260 → 2 800 Hz) ; aucun panoramique permanent n'est appliqué à la musique.
- Vérifié en unitaire (`cinematicCutsAlternateLeftRightWithoutPermanentPan`) et dans le banc : sur l'extrait solo du bus (`ab_events.csv`, colonnes `measured_balance_first_half_db` / `measured_balance_second_half_db`), les whoosh CINEMATIC donnent +4,84 → −1,54 dB, −4,95 → +1,47 dB, +4,80 → −1,54 dB, −2,02 → +1,60 dB, +4,56 → −1,36 dB : le traversant est **réellement** à gauche puis à droite.

## 7. Mesures du banc (dernier relevé, [`ab_summary.csv`](measurements/v023/ab_summary.csv) / [`ab_events.csv`](measurements/v023/ab_events.csv))

Scénarios à vérité terrain (16 s, 18 s, 12 s, 16 s ; ticks de contrôle 64 ms, blocs de 256 échantillons à 24 kHz) :

| Scénario / style | Cues prévues / rendues / refusées | Vérité terrain (retard cue vs vérité, latence détecteur) | Bus : actif %, énergie %, crête dBFS | Duck max / limiteur GR max |
|---|---|---|---|---|
| `build_drop` / CINEMATIC | 5 / 5 / 0 | RISE ☑ à 4,16 s (+2 160 ms, latence 1 024 ms) ; DROP ☑ à 10,24 s (+240 ms, latence 128 ms) | 73,9 % / 8,87 % / −15,32 | 0,00 dB / 0,00 dB |
| `build_drop` / DREAMSCAPE | 10 / 10 / 0 | RISE ☑ à 4,16 s (*bowed_strings*, délai de file 0 ms) ; DROP ☑ à 10,24 s (+240 ms, latence 128 ms) | 76,4 % / 7,50 % / −15,66 | 0,00 dB / 0,00 dB |
| `break_resume` / CINEMATIC | 7 / 7 / 0 | BREAK ☑ à 9,41 s (+908 ms, latence 704 ms) ; RESUME ☑ à 14,46 s (+464 ms, latence 64 ms) | 88,1 % / 6,63 % / −12,95 | 0,00 dB / 0,00 dB |
| `break_resume` / DREAMSCAPE | 9 / 9 / 0 | BREAK ☑ à 9,41 s ; RESUME ☑ à 14,46 s | 88,3 % / 6,32 % / −16,05 | 0,00 dB / 0,00 dB |
| `cuts` / CINEMATIC | 6 / 6 / 0 | **6 / 7** frontières vraies retrouvées (3,26 / 4,74 / 6,34 / 7,81 / 9,34 / 10,75 s ; latences 128–256 ms) ; la frontière à 1,5 s tombe dans le warm-up | 73,1 % / 6,59 % / −11,07 | 0,00 dB / 0,00 dB |
| `cuts` / DREAMSCAPE | 9 / 9 / 0 | **5 / 7** frontières (4,74 / 6,34 / 7,81 / 9,34 / 10,75 s ; les deux premières coupes tombent pendant l'observation / la scène d'ambiance) | 73,9 % / 6,46 % / −13,85 | 0,00 dB / 0,00 dB |
| `calm` / CINEMATIC | 0 / 0 / 0 | aucun cue, **NO_OP 100 %** ; bus à −240 dBFS (silence numérique) | 0 % / 0,00 % / −240 | 0,00 dB / 0,00 dB |
| `calm` / DREAMSCAPE | 4 / 4 / 0 | 1 scène « Pierre dans l'eau calme » (début 3,97 s), puis repos ; **21,5 %** de ticks en repos explicite | 63,5 % / 7,50 % / −17,13 | 0,00 dB / 0,00 dB |

Extraits réels (8 extraits libres de 12 s × 6 configurations) : 0 cue refusée, aucune cue DROP/RISE/etc. en DIRECTOR (référence), `Δ RMS` CINEMATIC/DREAMSCAPE de −0,36 à +1,09 dB, `|Δ balance|` ≤ 0,49 dB (voir [AB_COMPARISONS_V023.md](AB_COMPARISONS_V023.md)). Point relevé : sur l'extrait réel `calm_piano`, le détecteur a relevé des événements (RISE, DROP, CUT, TRANSITION) et CINEMATIC a donc programmé 6 cues (bus 22,2 % de l'énergie) — limite connue du détecteur heuristique sur un morceau doux réel, à écouter.

## 8. Diagnostic UI

`AtmosphereDiagnostics` (rempli par `EngineHub.updateStageDiagnostics`) distingue :

| Information | Champ |
|---|---|
| Mode sélectionné / voie de rendu active | `stageMode` |
| Événement détecté, confiance, latence, raison | `stageDetectedEvent`, `stageEventConfidence`, `stageEventLatencyMs`, `stageEventReason` |
| Scène en cours (+ secondes restantes), repos (+ secondes), NO_OP | `stageScene`, `stageSceneRemainingSec`, `stageRest`, `stageRestRemainingSec`, `stageNoOp`, `stageReason` |
| Son / mouvement **choisis** (plan) | `stageSoundSelected`, `stageMovementSelected`, `stageSoundFamily` |
| Son / mouvement **réellement rendus** (télémétrie du fil audio, `stageCuesPlayed` / `stageLastSoundKind()` / `stageLastMovementKind()`) | `stageSoundRendered`, `stageMovementRendered`, `stageRenderedAgeMs` |
| État du bus | `stageBusEnabled`, `stageBusActive`, `stageBedRmsDb`, `stageBedPeak`, `stageDuckDb`, `stageActiveVoices`, `stageCuesPlayed`, `stageCuesCompleted`, `stageCuesDropped` |

Le panneau SMART (`SmartImmersivePanel.kt`, section v0.23) affiche ces lignes (« Voie de rendu active », « Événement détecté », « Scène / repos / NO_OP », « Texture choisie (son) », « Mouvement spatial choisi », « Son / mouvement réellement rendus », « État du bus », « Cues », « Musique crête · ducking · limiteur », raison). Le HUD de la plasma (`PlasmaScreen.kt` → `bridge.js`, `smart-state-note`) affiche « événement / scène / repos / NO_OP / son choisi / mouvement / rendu / bus / raison ». **« Spatialisation active » n'est affiché que lorsque `stageBusActive` est vrai** (voix actives ou pic de bus > 1e-5, ou cue rendue depuis < 2,5 s) ; sinon le bus est affiché « silencieux » ou « désactivé ».

## 9. Vérifications

- **`V023StageTest` (10 tests, verts)** : richesse et bornes de la bibliothèque de sons ; 41 trajectoires réelles distinctes ; rendu du bus via `SpatialUnit` + réverbération unique sans lit permanent ; polyphonie bornée sans écrêtage ; latences, confirmation et silence sur musique stable du détecteur ; mise en scène CINEMATIC + silence en calme ; alternance L→R / R→L des cuts ; scènes « pierre dans l'eau » puis repos DREAMSCAPE ; ancrage voix, budget et chemin DIRECTOR ; mixage avant limiteur, priorité musique et arrêt propre dans `EngineCore`.
- **`V023AbComparisonTest` (banc, vert)** : scénarios à vérité terrain, 8 extraits réels × 6 configurations, WAV + CSV, contrôle de latence de mise en scène, budget, absence de lit, équilibre L/R, limiteur.
- Contrat UI mis à jour : `V021UiContractTest` (v0.23).

## 10. Limites et vérifications

- **Aucune écoute réelle** : toutes les mesures sont **JVM hors temps réel** (24 kHz, blocs de 256 échantillons, ticks de contrôle 64 ms dans le banc / 50 ms dans l'application). Elles ne remplacent pas une validation sur appareil.
- **Aucun test Pixel 6a / Android 16**, aucun test instrumenté, aucun émulateur : le protocole d'écoute est fourni dans [TEST_PROTOCOL_V023.md](TEST_PROTOCOL_V023.md).
- **Détecteur heuristique** : les événements sont des estimations avec confiance (pas de vérité structurelle) ; sur de vrais extraits doux, des événements peuvent être déclenchés à tort (voir `calm_piano`). Les cuts DREAMSCAPE ne retrouvent que 5 / 7 frontières du scénario (contre 6 / 7 en CINEMATIC).
- **Latence de mise en scène** : la file de cues de `EngineHub` et celle du banc sont triées par `atMs` (`PriorityQueue`, `seed` départage) depuis le correctif de cette version : une cue programmée n'attend plus derrière les cues futures d'une scène d'ambiance. Délai de file mesuré sur les 198 cues des scénarios (`ab_events.csv`) : **0 à 62 ms** (≤ 1 tick de 64 ms), vérifié par assertion du banc (`queue delay <= 70 ms`).
- Le VU-mètre « rendu » est une télémétrie du fil audio (dernier son déclenché et voix actives), pas une preuve d'audibilité perceptive.

## 11. Documents liés

[MUSIC_EVENT_DETECTION_V023.md](MUSIC_EVENT_DETECTION_V023.md) · [SPATIAL_ENGINE_INTEGRATION_V023.md](SPATIAL_ENGINE_INTEGRATION_V023.md) · [SOUND_LIBRARY_V023.md](SOUND_LIBRARY_V023.md) · [AUDIO_PIPELINE_V023.md](AUDIO_PIPELINE_V023.md) · [AB_COMPARISONS_V023.md](AB_COMPARISONS_V023.md) · [TEST_REPORT_V023.md](TEST_REPORT_V023.md) · [TEST_PROTOCOL_V023.md](TEST_PROTOCOL_V023.md) · [docs/measurements/v023/README.md](measurements/v023/README.md)
