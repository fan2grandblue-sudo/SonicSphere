# Intégration au moteur spatial — Sonic Sphere v0.23.0-alpha01

**Objet :** décrire comment le bus de scène v0.23 (`SpatialStageV023`) réutilise les primitives spatiales existantes, comment il est mixé dans `EngineCore` avant le limiteur, et comment il est piloté depuis `EngineHub` / `SmartEngine` jusqu'à l'UI.

**Version :** `0.23.0-alpha01` (versionCode 30) · **Date :** 28 décembre 2026.
**Nature des données :** mesures **hors temps réel en JVM** (24 kHz) ; **aucune écoute réelle, aucun test Pixel 6a / Android 16, aucun test instrumenté ni émulateur**. Voir [docs/measurements/v023/](measurements/v023/) et [TEST_PROTOCOL_V023.md](TEST_PROTOCOL_V023.md).

## 1. Vue d'ensemble

```
SmartEngine.update (fil de contrôle)
  └─ CinematicStageSystem : MusicEventDetectorV023 → CinematicDirectorV023 → StagePlan.cues
EngineHub (tick 50 ms)
  ├─ engine.setStage(true, style)                        (CINEMATIC / DREAMSCAPE)
  ├─ stageCueQueue (≤ 32 cues) : cues dues → engine.triggerStageCue(sound, movement, gain, phase, seed)
  └─ updateStageDiagnostics(plan)                        (plan vs réellement rendu)
EngineCore.render (fil audio)
  ├─ anneau SPSC 32 entrées → SpatialStageV023.trigger(...)
  ├─ SpatialStageV023.render(stageL, stageR, n)          (8 voix, SpatialUnit + ReverbUnit unique)
  ├─ mixStageBeforeLimiter(musicL, musicR, n)            (priorité musique, duck borné, AGC, solo)
  └─ limiter.process(...)                                (limiteur de sécurité inchangé)
```

Le style **DIRECTOR** n'entre pas dans ce chemin : `EngineHub` garde `engine.setAtmosphere(true, …)` (mixer v0.22 inchangé), `CinematicStageSystem.inactive` renvoie un plan désactivé (`reason = "Style DIRECTOR : chemin de référence v0.22 inchangé…"`). Le bus de scène est **désactivé par défaut** (`SpatialStageV023.enabled = false`, rendu = silence exact, `trigger` refusé).

## 2. `SpatialStageV023` — voix, espace, réverbération

Fichier : `app/src/main/java/com/sonicsphere/core/stage/SpatialStageV023.kt`. Contrat fil audio : pas d'allocation, pas de verrou, pas d'I/O dans `render` / `trigger` (tampons préalloués : `mono`, `panL`, `panR` en sous-blocs de 64 ; `sendBuf`, `dryL`, `dryR`, `wetL`, `wetR` sur `maxFrames`).

| Élément | Valeur codée |
|---|---|
| Polyphonie | `MAX_VOICES = 8` voix préallouées ; si toutes occupées, la plus ancienne est volée et `cuesDropped++` (jamais de refus d'un événement musical) |
| Sous-bloc | `SUB_BLOCK = 64` échantillons |
| Gain de cue | borné 0,20–1,25 dans `trigger` |
| Plafond du bus (limiteur interne doux) | `STAGE_CEILING_CINEMATIC = 0.34`, `STAGE_CEILING_DREAMSCAPE = 0.32` ; genou à 80 % du plafond, `tanh` sur les 20 % restants (jamais un écrêtage dur) |
| Sortie | échantillons non finis remplacés par 0 ; `blockPeak` / `blockRms` mesurés par bloc |

### 2.1 `SpatialUnit` (panner HRTF-lite existant) — une instance par voix

Chaque voix possède son `SpatialUnit(sampleRate, SUB_BLOCK)` et son `VoiceState` (synthèse `VoiceSynth`). À chaque sous-bloc :

1. `VoiceSynth.sample(sound, t, synth, sampleRate)` synthétise le mono de la cue (voir [SOUND_LIBRARY_V023.md](SOUND_LIBRARY_V023.md)).
2. `movement.pose(p, phase, pose)` calcule la trajectoire réelle (p = avancement 0→1 de la cue) : `pose[0]` azimut (rad), `pose[1]` indice d'élévation, `pose[2]` distance, `pose[3]` ouverture (`spread`), `pose[4]` gain de mouvement. Les 41 trajectoires sont dans `MovementLibrary.kt` (`MovementTrajectories.pose`).
3. `v.unit.process(mono, mono, panL, panR, 0, sub, pose[0], pose[1], pose[2], stereoKeep = 0f, hrtf = 0.85f)` : le **même** `SpatialUnit` que les couches spatiales de l'application (pan égalitaire borné sur `sin(azimut)`, délai inter-aural, ombre de tête par filtre un pôle, atténuation de distance, absorption de l'air). `stereoKeep = 0` car la cue est une source ponctuelle.
4. Gain : `g = gain_cue × pose[4]` ; envoi réverbe : `reverbSend_son × (0,72 + 0,75 × spread) × gain_cue` (un `spread` élevé ouvre l'envoi, sans jamais dépasser le plafond du bus).

### 2.2 `ReverbUnit` unique (Freeverb) — paramètres par identité

Une **seule** instance `ReverbUnit(sampleRate, maxFrames)` est partagée par toutes les voix ; elle ne reçoit **que** les envois du bus de scène, jamais la musique. Elle est calculée via `processWet(sendBuf, sendBuf, wetL, wetR, n)` puis renvoyée à `wetReturn = 0.85`.

| Paramètre | CINEMATIC | DREAMSCAPE | Défaut (autre style) |
|---|---|---|---|
| `roomSize` | 0,80 | 0,88 | 0,82 |
| `damping` | 0,44 | 0,34 | 0,40 |
| `preDelayMs` | 26 ms | 42 ms | 32 ms |
| `width` | 0,94 | 0,94 | 0,94 |

### 2.3 Silence numérique exact (pas de lit, pas de résidu)

- Sans aucune voix et sans envoi : `hasReverb = false` → sortie **exactement 0** (aucune nappe, aucun souffle).
- **Drain gate** : quand `sendRms < 1e-6` **et** `wetPeak < 3e-5` (−90 dBFS), la réverbe est remise à zéro (`reverb.reset()`, `tailEnergy = 0`) : le bus retourne au silence numérique au lieu de laisser une queue inaudible maintenir le bus « actif ». `tailEnergy` suit une décroissance `exp(−n / (sampleRate × 1,6 s))`.
- Désactivation (`setEnabled(false)`) : état vidé immédiatement, bloc suivant = silence exact.

### 2.4 Télémétrie du bus

`activeVoices()`, `lastBlockPeak()`, `lastBlockRms()`, `lastSoundKind()`, `lastMovementKind()`, `cuesPlayedCount()`, `cuesCompletedCount()`, `cuesDroppedCount()`, `renderedSoundMask()` (bit `i` = le son d'ordinal `i` a contribué au dernier bloc). `EngineCore` expose les mêmes compteurs (`stageCuesPlayed()`, `stageCuesCompleted()`, `stageCuesDropped()`, `stageLastSoundKind()`, `stageLastMovementKind()`, `stageBusEnabled`, `stageBusStyle()`).

## 3. Mixage dans `EngineCore` — avant le limiteur

Fichier : `app/src/main/java/com/sonicsphere/core/engine/EngineCore.kt`.

1. **Transfert fil de contrôle → fil audio** : `setStage(enabled, style)` publie un `StageUpdate` (l'`AtomicReference` consommée une fois par bloc) ; `triggerStageCue(...)` écrit dans un **anneau SPSC de 32 entrées** (`stageCueRing`, index `write % 32`, `lazySet`). Le fil audio vide l'anneau dans `SpatialStageV023.trigger(...)` avant le rendu. Anneau plein : cue ignorée côté appelant (le plan garde la comptabilité).
2. **Rendu** : `SpatialStageV023.render(stageL, stageR, n)`.
3. **`mixStageBeforeLimiter(musicL, musicR, n)`** — appelé dans les **deux** chemins de sortie (chemin avec fondu de bypass et chemin normal), **avant** `limiter.process(...)`. Il n'y a **aucun ajout après le limiteur**.

| Règle | Valeur codée |
|---|---|
| Priorité musique — plafond RMS du bus relatif à la RMS musique | `relCeiling` = **0,42** (CINEMATIC, ≈ −7,5 dB), **0,38** (DREAMSCAPE, ≈ −8,4 dB), 0,35 (défaut). Si `bedRms > musicRms × relCeiling`, la cible de gain est `maxBed / bedRms` (bornée 0,10–1,0) |
| AGC du niveau de bus | constante de temps **35 ms à l'attaque** (quand la cible baisse) et **250 ms au relâchement** (`levelTau`) : le plafond RMS tient même sur une attaque d'impact |
| Ducking musique (borne) | max **1,0 dB** (CINEMATIC) / **1,2 dB** (DREAMSCAPE) ; `duckLimit = 0,97 × 0,985 ≈ 0,955 FS` ; attaque 12 ms, relâchement 220 ms ; le duck n'est calculé que si `musicPeak < 0,97` ; un `peakGain` borné 0–1 réduit le bus si `musique × duck + bus` dépassait encore `duckLimit` |
| Duck en pratique (banc) | **0,00 dB** sur tous les scénarios et extraits (`duck_max_db`) : le plafond RMS relatif suffit, la musique n'est pas baissée |
| Limiteur de sécurité | `limiter_max_gr_db = 0,00` sur tous les scénarios ; sur extraits réels, la GR maximale du chemin scène est celle de la source seule (0,26 dB sur `electronic_dense` et `wide_stereo_electronic`, sources masterisées à 0 dBFS) : le limiteur n'est jamais sollicité pour faire de la place au bus |
| Bus au silence | branche `bedPeak < 1e-6 && bedRms < 1e-6` : seul le relâchement du duck est appliqué (220 ms) ; en solo, la musique est **quand même mise à zéro** dans tous les blocs |
| **Écoute du bus isolé (solo)** | `setStageSolo(true)` (usage banc / diagnostic) : la musique continue d'être analysée pour la référence de niveau, puis est remplacée dans la sortie par `0 + bus × bedGain`, dans tous les blocs y compris les blocs silencieux |
| Bypass | `silenceStageForBypass()` : bus désactivé, anneau vidé, duck/gain remis à 1, `stageSolo = false`, télémétrie remise à zéro |
| Télémétrie par bloc | `stageBlocks++` quand le bus est actif ; `stageLimiterBlocks++` si le limiteur applique > 0,05 dB pendant que le bus est audible ; `stageDuckDb`, `stageBedPeak`, `stageBedRms`, `stageMusicPeak`, `stageActiveVoices`, `stageLastBlockNanos` |

## 4. `EngineHub` — file de cues et diagnostic

Fichier : `app/src/main/java/com/sonicsphere/service/EngineHub.kt` (boucle de contrôle `control.scheduleWithFixedDelay({ safeTick() }, 0, 50, TimeUnit.MILLISECONDS)`).

- Si SMART tourne, que l'ambiance est activée et que le style n'est pas DIRECTOR : `engine.setAtmosphere(false, null)` (arrêt de l'ancien mixer de nappe, télémétrie d'atmosphère remise à zéro), `engine.setStage(true, style)`. Changement de style → file vidée.
- `stagePlan.cues` est ajouté à `stageCueQueue` (`java.util.PriorityQueue`, ordre `atMs` puis `seed`, plafond 32). Chaque tick : toutes les cues de tête dont `atMs <= now` sont retirées et envoyées à `engine.triggerStageCue(sound.ordinal, movement.ordinal, gain, phase, seed)` avec `phase = ((seed × 2654435761) & 0xFFFF) / 65536` ; les cues en retard de plus de 2,5 s sont abandonnées.
- **File triée (correctif de cette version)** : la file était FIFO dans les premiers relevés ; une cue programmée à `nowMs` pouvait alors attendre derrière les cues futures d'une scène d'ambiance (cue `RISE` DREAMSCAPE programmée à 4,16 s et déclenchée à 6,78 s). `EngineHub.stageCueQueue` et la file du banc sont maintenant des files de priorité ordonnées par `atMs` (`seed` départage). Délai de file mesuré sur les 198 cues des scénarios (`ab_events.csv`) : **0 à 62 ms** (≤ 1 tick de 64 ms) ; le banc l'impose par assertion (`queue delay <= 70 ms`).
- `updateStageDiagnostics(plan, now)` fusionne plan et télémétrie (`AtmosphereDiagnostics`, champs `stage*`) :
  - **choisi** = `plan.sound` / `plan.movement` (dernier cue programmé de la scène) ;
  - **réellement rendu** = dernier son/mouvement dont `stageCuesPlayed()` a augmenté (`engine.stageLastSoundKind()` / `stageLastMovementKind()`), conservé 8 s (`stageRenderedAgeMs`), affiché seulement si le bus est activé et qu'une voix ou un pic > 1e-5 est présent (ou cue rendue depuis < 5 s) ;
  - **état du bus** : `stageBusEnabled` (activé/désactivé) et `stageBusActive` (rendu actif / silence) ; `stageBedRmsDb` (−120 quand silence), `stageBedPeak`, `stageActiveVoices`, `stageCuesInWindow` ;
  - **événement / scène / repos / NO_OP** : `stageDetectedEvent`, `stageEventConfidence`, `stageEventLatencyMs`, `stageEventReason`, `stageScene`, `stageSceneRemainingSec`, `stageRest`, `stageRestRemainingSec`, `stageNoOp`, `stageReason`, `stageMode`.

### UI

- `SmartImmersivePanel.kt` (onglet SMART) : lignes « Voie de rendu active », « Événement détecté » (confiance, latence), « Scène » (ou « Repos artistique · encore N s sans aucun ajout », ou « NO_OP · le morceau reste seul »), « Texture choisie (son) » (+ famille), « Mouvement spatial choisi », « Son / mouvement réellement rendus » (« Aucun (silence sur le bus de scène) » sinon), « État du bus » (activé/désactivé · rendu actif/silence · dBFS/FS), « Cues (jouées / terminées / refusées) · fenêtre 20 s », « Musique crête · ducking · limiteur », et la raison détaillée.
- `PlasmaScreen.kt` → `bridge.js` : le HUD (`smart-state-note`) reprend `smartStageMode`, `smartStageDetectedEvent`, `smartStageScene`, `smartStageRest`, `smartStageNoOp`, `smartStageSoundSelected`, `smartStageMovementSelected`, `smartStageSoundRendered` / `smartStageMovementRendered`, `smartStageBusActive` / `smartStageBusEnabled`, `smartStageReason`. Aucun libellé « spatialisation active » n'est émis sans mouvement réellement rendu.

## 5. Ce qui n'est pas fait

- **Pas de validation physique** : pas d'écoute sur Pixel 6a / Android 16, pas de test instrumenté, pas de mesure de latence audio réelle (la latence « détecteur » est celle des fenêtres d'analyse, pas celle du chemin de sortie audio du téléphone).
- Le rendu du bus n'est pas évalué en temps réel : le banc JVM mesure un facteur de rendu hors ligne (18–139× selon les scénarios) qui ne préjuge pas de la charge sur appareil.
- Le HRTF reste le panner « HRTF-lite » existant (pas de vrai HRTF mesuré, pas de suivi de tête dans ce chemin).
- Pas de nouvelles primitives spatiales : `SpatialUnit`, `ReverbUnit` et les familles de trajectoires sont ceux du moteur existant ; les 41 mouvements v0.23 sont de nouvelles trajectoires déterministes passées à `SpatialUnit`.

## 6. Limites et vérifications

- Vérifié en unitaire (`V023StageTest`) : silence exact bus désactivé / bus activé sans cue ; cue `WHOOSH` `LEFT_TO_RIGHT` réellement à gauche puis à droite (balance mesurée) ; plafond de style respecté ; réverbe unique ; polyphonie bornée sans écrêtage ; mixage avant limiteur avec priorité musique et arrêt propre.
- Vérifié dans le banc ([`ab_summary.csv`](measurements/v023/ab_summary.csv)) : `duck_max_db = 0,00` partout ; `limiter_max_gr_db = 0,00` sur les scénarios ; crête du bus isolé de −17,13 à −11,07 dBFS ; énergie du bus de 6,3 à 8,9 % de l'énergie de sortie sur les scénarios actifs (calme CINEMATIC : 0 %, bus à −240 dBFS) ; sur extraits réels, énergie du bus de 0,14 à 24,34 % (maximum sur `calm_piano` combiné), `|Δ balance|` ≤ 1,0 dB (voir [AB_COMPARISONS_V023.md](AB_COMPARISONS_V023.md)).
- **Mesures JVM hors temps réel uniquement** ; le solo du banc coupe bien la musique dans tous les blocs (vérifié par la mesure du bus isolé : RMS −120 dBFS quand aucune cue n'est en cours).

## 7. Documents liés

[SMART_CINEMATIC_DIRECTOR_V023.md](SMART_CINEMATIC_DIRECTOR_V023.md) · [MUSIC_EVENT_DETECTION_V023.md](MUSIC_EVENT_DETECTION_V023.md) · [SOUND_LIBRARY_V023.md](SOUND_LIBRARY_V023.md) · [AUDIO_PIPELINE_V023.md](AUDIO_PIPELINE_V023.md) · [AB_COMPARISONS_V023.md](AB_COMPARISONS_V023.md) · [docs/measurements/v023/README.md](measurements/v023/README.md)
