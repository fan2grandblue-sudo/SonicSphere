# Pipeline audio — Sonic Sphere v0.23.0-alpha01

**Version :** `v0.23.0-alpha01` · **Date :** 28 décembre 2026 (UTC) · **Périmètre :** bus de scène « SMART Cinematic Director » (styles CINEMATIC et DREAMSCAPE), chemins DIRECTOR et presets spatiaux, mixage et limiteur dans `EngineCore`. 100 % Kotlin procédural original, **aucune nouvelle dépendance audio**, aucun échantillon dans l'application.

## 1. Vue d'ensemble du chemin du signal

```
source stéréo (lecture locale / générateur / capture)
   │
   ├─► SmartEngine : analyse par blocs (AnalysisMetrics : rmsDb, flux, high, transient,
   │      PERCUSSIVENESS, ONSET_RATE, VOICE, WIDTH, section, caractère musical)
   │      └─► MusicEventDetectorV023 ──► DetectorSnapshot (événement, confiance, latence mesurée)
   │      └─► CinematicDirectorV023 ───► StagePlan.cues (sons + mouvements + gain + graine + atMs)
   │
   ├─► EngineHub (thread de contrôle, tick 50 ms) : file de cues (≤ 32)
   │      └─► à l'échéance (atMs ≤ now) : EngineCore.triggerStageCue(...) dans un anneau SPSC de 32 places
   │
   ├─► EngineCore (thread audio, à la frontière de bloc) : vide l'anneau ──► SpatialStageV023.trigger()
   │
   ├─► SpatialStageV023.render()  (bus de scène, 8 voix one-shot maximum)
   │      ├─ par voix : VoiceSynth.sample() → MovementTrajectories.pose() → SpatialUnit (HRTF-lite)
   │      │      pan equal-power, ITD ≤ 0,45 ms, ombre de tête, distance (atténuation + air), spread
   │      ├─ send par voix ──► UNE ReverbUnit partagée (Freeverb : 8 combs + 4 allpass / canal)
   │      │      roomSize 0,80 CIN / 0,88 DREAM · damping 0,44 / 0,34 · width 0,94 · preDelay 26 / 42 ms
   │      │      retour wet × 0,85, envoyé uniquement par le bus (jamais la musique)
   │      ├─ plafond de bus à genou : 0,34 CIN / 0,32 DREAM (genou à 80 %, tanh sur les 20 % restants)
   │      └─ drain gate : sendRms < 1e-6 et wetPeak < 3e-5 → reverb.reset() → silence numérique exact
   │
   └─► EngineCore.mixStageBeforeLimiter()  (avant le limiteur, sur les deux chemins de rendu)
          ├─ plafond RMS du bus relatif à la musique : 0,42 × RMS musique (CINEMATIC),
          │      0,38 (DREAMSCAPE), 0,35 sinon ; AGC attaque 35 ms / relâchement 250 ms, planché 0,10
          ├─ ducking musique borné : ≤ 1,0 dB (CINEMATIC) / ≤ 1,2 dB (DREAMSCAPE), attaque 12 ms, retour 220 ms
          ├─ garde de crête pré-limiteur (0,97 × 0,985 ≈ 0,955) : seul le bus est réduit si besoin
          └─ somme musique + bus ──► LIMITEUR de sécurité unique (plafond 0,97, release 140 ms) ──► sortie
```

Le bus de scène est rendu et mixé **avant** le limiteur de sécurité ; le limiteur n'est jamais utilisé pour « rattraper » le bus (règle : la musique reste prioritaire, le bus est réduit, pas la musique au-delà du duck borné). Le mode A/B « source » (bypass) n'appelle pas le bus : `silenceStageForBypass()` désactive le bus, vide l'anneau de cues et remet le duck et l'AGC à 1.

## 2. Détection → direction → cues (thread de contrôle)

- **Détecteur** (`MusicEventDetectorV023`, appelé à chaque tick de contrôle : 50 ms en production, 64 ms dans le banc) : seuils adaptatifs sur une base glissante de 3 s, hystérésis, confiance, et **latence mesurée** entre le bloc de changement (`eventAtMs`) et la décision ; `NO_OP` en incertitude. Détail complet : [MUSIC_EVENT_DETECTION_V023.md](MUSIC_EVENT_DETECTION_V023.md).
- **Directeur** (`CinematicDirectorV023`) : transforme l'événement en scène (label, durée, repos) et en cues `StageCueSpec(atMs, sound, movement, gain, seed, sceneCue)` ; budgets 12 cues / 20 s (CINEMATIC) et 14 (DREAMSCAPE) ; observation initiale puis repos d'ouverture (aucune scène d'ambiance avant 3 s, hors montée). Détail : [SMART_CINEMATIC_DIRECTOR_V023.md](SMART_CINEMATIC_DIRECTOR_V023.md).
- **EngineHub** (`service/EngineHub.kt`, tick 50 ms) : quand SMART et l'atmosphère sont activés et que le style n'est pas DIRECTOR, il **coupe l'ancien mixer de bruit** (`engine.setAtmosphere(false, null)`), pousse `engine.setStage(true, style)`, empile les cues du `StagePlan` dans une file de priorité bornée à 32 (ordre `atMs`, puis `seed`), déclenche celles dont `atMs ≤ now` avec `phase = ((seed × 2654435761) & 0xFFFF) / 65536`, et jette les cues en retard de plus de 2,5 s. Un changement de style vide la file.
- **EngineCore** : `setStage` / style passent par un `AtomicReference` (`stagePending`) ; `triggerStageCue` écrit dans un anneau SPSC de 32 places (sans verrou) ; le thread audio vide l'anneau à la frontière de bloc et appelle `SpatialStageV023.trigger(...)` (gain borné 0,2–1,25, graine conservée).

## 3. Bus de scène (`SpatialStageV023`)

| Élément | Valeur réelle (code) |
|---|---|
| Voix | 8 maximum (`MAX_VOICES = 8`) ; si toutes sont occupées, la plus ancienne est volée et `cuesDropped` est incrémenté |
| Synthèse | `VoiceSynth.sample(sound, t, voiceState, sampleRate)` : 13 moteurs distincts, sortie nulle hors `[0, durée]`, enveloppe d'attaque ≥ 4 ms et relâchement 45 ms (ou 25 % de la durée) |
| Découpage | sous-blocs de 64 échantillons (`SUB_BLOCK`) pour recalculer la pose du mouvement et lisser les paramètres du panner |
| Spatialisation | `SpatialUnit` existant, un par voix : `process(mono, mono, panL, panR, 0, sub, azimut, élévation, distance, stereoKeep = 0, hrtf = 0,85)` — pan equal-power, ITD ≤ 0,45 ms, ombre de tête (passe-bas oreille opposée ≥ 6 kHz), atténuation et absorption de l'air ; lissage des paramètres ~35 ms |
| Mouvement | `MovementTrajectories.pose(movement, p, phase, out)` : azimut, élévation, distance, spread, gain ; `p` = position dans la durée du cue |
| Envoi réverbe | `send = mono × reverbSend × (0,72 + 0,75 × spread) × gain` ; retour wet × 0,85 ; **une seule** `ReverbUnit` partagée par le bus (pas de cascade) |
| Réverbe | Freeverb (8 combs amortis + 4 allpass en série par canal, `stereoSpread = 23`, pré-retard ≤ 120 ms) ; `roomSize` 0,80 CIN / 0,88 DREAM, `damping` 0,44 / 0,34, `width` 0,94, `preDelayMs` 26 / 42 |
| Plafond de bus | 0,34 (CINEMATIC) / 0,32 (DREAMSCAPE et défaut) ; genou à 80 % du plafond, courbe `tanh` sur les 20 % restants (arrondi transparent, pas un limiteur) |
| Queue de réverbe | `tailEnergy` décroît avec une constante de 1,6 s ; réverbe calculée seulement si `sendRms > 1e-5` ou `tailEnergy > 1e-6` |
| Drain gate | `sendRms < 1e-6` **et** `wetPeak < 3e-5` (−90 dBFS) → `tailEnergy = 0` et `reverb.reset()` : le bus revient au silence numérique, sans résidu |
| Désactivation | `setEnabled(false)` vide voix, réverbe et compteurs : le bloc suivant est exactement nul |
| Télémétrie | `activeVoices`, `lastBlockPeak/Rms`, `lastSoundKind`, `lastMovementKind`, `cuesPlayed/Completed/Dropped`, `renderedSoundMask` ; lus par `EngineCore` pour les diagnostics |

## 4. Mixage dans `EngineCore` (`mixStageBeforeLimiter`)

Appelé avant le limiteur sur les deux chemins de rendu (`EngineCore.kt` : chemin DSP principal et chemin direct).

1. `stage.render(stageL, stageR, n)`. Si `bedPeak < 1e-6` et `bedRms < 1e-6` : aucun contenu de bus ; en solo, la musique est mise à zéro dans **tous** les blocs (y compris silencieux) ; sinon le duck éventuel est relâché (220 ms).
2. **Plafond RMS relatif à la musique** : `relCeiling` = 0,42 (CINEMATIC, ≈ −7,5 dB), 0,38 (DREAMSCAPE, ≈ −8,4 dB), 0,35 sinon (≈ −9,1 dB). Si `bedRms > relCeiling × musicRms`, la cible de niveau du bus vaut `(relCeiling × musicRms) / bedRms` (bornée 0,10–1,00).
3. **AGC du bus** : `stageLevelGain` rejoint cette cible avec une attaque rapide de **35 ms** (quand la cible baisse) et un relâchement de **250 ms** (quand elle remonte) — le plafond RMS tient même sur un cue d'impact.
4. **Ducking borné de la musique** : seulement si `musicPeak + bedPeak × levelGain` dépasse la garde de crête 0,955 ; le duck est borné à **1,0 dB** (CINEMATIC) / **1,2 dB** (DREAMSCAPE), attaque 12 ms / retour 220 ms (`stageDuckDb` télémesuré ≤ 0).
5. **Garde de crête pré-limiteur** : après duck, si la somme dépasse encore 0,955, seul le bus est réduit (`peakGain ∈ [0, 1]`) ; si la musique seule atteint déjà la garde, le bus est coupé pour ce bloc (`peakGain = 0`).
6. Somme : `sortie = musique × duck + bus × levelGain × peakGain` (ou `0 + bus × …` en solo), puis **limiteur de sécurité unique** (plafond 0,97, release 140 ms) sur le signal final.
7. **Solo bus** (`setStageSolo(true)`) : la musique est remplacée par `0` dans la sortie, mais elle continue d'alimenter la référence de niveau et l'AGC : le bus solo a exactement le niveau qu'il a dans le mix réel, jamais gonflé.

## 5. Chemins et identités

| Chemin | Traitement | Bus de scène |
|---|---|---|
| **DIRECTOR** | `AtmosphereMixer` v0.22 inchangé (lit + textures + blooms, `relCeiling` 0,35 / 0,45 / 0,50 selon le style interne, mixage avant limiteur) | désactivé, aucun cue |
| **CINEMATIC** | `CinematicStageSystem` + `SpatialStageV023` (bibliothèque one-shot, `relCeiling` 0,42, duck ≤ 1,0 dB) | actif |
| **DREAMSCAPE** | `CinematicStageSystem` + `SpatialStageV023` (`relCeiling` 0,38, duck ≤ 1,2 dB) | actif |
| **Preset spatial seul** | spatialiseur du mode (inchangé), aucun bus | inactif (0 cue, bus à −120 dBFS dans le CSV) |
| **SMART combiné** | preset spatial + `CinematicStageSystem` CINEMATIC | actif, mêmes cues que CINEMATIC seul |

Quand le style passe à DIRECTOR ou que SMART est désactivé, `EngineHub` appelle `engine.setStage(false)`, vide la file de cues et remet le mixer v0.22 en service (`setAtmosphere(true, style)`).

## 6. Threads, mémoire et allocation

- **Thread de contrôle** (EngineHub, tick 50 ms) : analyse, détecteur, directeur, plan ; aucune opération audio.
- **Thread audio** : `SpatialStageV023` est construit avec tous ses tampons préalloués (voix, `VoiceState`, `SpatialUnit`, `ReverbUnit`, tampons dry/wet/send jusqu'à `maxFrames`). Le rendu du bus ne prend ni verrou, ni I/O, ni allocation dans `SpatialStageV023` et `MovementTrajectories`.
- **`VoiceSynth`** : les tables de partiels sont des constantes préallouées (`private val` de l'objet `VoiceSynth`) ; les multiplicateurs modaux dépendant du ratio sont calculés scalairement. Aucune allocation par échantillon dans le chemin audio (voix, `SpatialUnit`, `ReverbUnit`, `VoiceSynth`).
- **Chaînes de caractères** : le directeur construit des labels de scène et des raisons (allocation sur le thread de contrôle uniquement, jamais dans le thread audio).

## 7. Chiffres mesurés (banc A/B, JVM hors temps réel, 24 kHz)

Scénarios synthétiques à vérité terrain (`ab_summary.csv`, bus isolé en solo) :

| Scénario / style | Δ RMS musique | Crête bus | RMS bus | Bus actif | Énergie bus | Duck max | Limiteur GR | Cues (émis / rendus / perdus) |
|---|---|---|---|---|---|---|---|---|
| `build_drop` / CINEMATIC | +0,18 dB | −15,32 dBFS | −29,82 dBFS | 73,9 % | 8,87 % | 0,00 dB | 0,00 dB | 5 / 5 / 0 |
| `build_drop` / DREAMSCAPE | +0,30 dB | −15,66 dBFS | −30,42 dBFS | 76,4 % | 7,50 % | 0,00 dB | 0,00 dB | 10 / 10 / 0 |
| `break_resume` / CINEMATIC | +0,29 dB | −12,95 dBFS | −28,91 dBFS | 88,1 % | 6,63 % | 0,00 dB | 0,00 dB | 7 / 7 / 0 |
| `break_resume` / DREAMSCAPE | +0,44 dB | −16,05 dBFS | −28,97 dBFS | 88,3 % | 6,32 % | 0,00 dB | 0,00 dB | 9 / 9 / 0 |
| `cuts` / CINEMATIC | +0,28 dB | −11,07 dBFS | −28,92 dBFS | 73,1 % | 6,59 % | 0,00 dB | 0,00 dB | 6 / 6 / 0 |
| `cuts` / DREAMSCAPE | +0,29 dB | −13,85 dBFS | −29,00 dBFS | 73,9 % | 6,46 % | 0,00 dB | 0,00 dB | 9 / 9 / 0 |
| `calm` / CINEMATIC | 0,00 dB | −240 dBFS | −240 dBFS | 0 % | 0 % | 0,00 dB | 0,00 dB | 0 / 0 / 0 |
| `calm` / DREAMSCAPE | +0,34 dB | −17,13 dBFS | −40,31 dBFS | 63,5 % | 7,50 % | 0,00 dB | 0,00 dB | 4 / 4 / 0 |

- « Bus actif » = pourcentage de blocs de 10,7 ms (256 échantillons à 24 kHz) où la crête du bus isolé dépasse −60 dBFS ; « énergie bus » = part de l'énergie (RMS²) du bus dans la somme musique + bus ; « duck max » = `duck_max_db` (0 partout : le bus est réduit par l'AGC avant que la garde de crête ne sollicite le duck) ; « limiteur GR » = réduction de gain maximale du limiteur de sécurité.
- Sur les 8 extraits réels (`ab_summary.csv`) : Δ RMS musique de −0,36 à +1,09 dB (CINEMATIC/DREAMSCAPE), 0,7–22,2 % d'énergie bus, crête bus −27,3 à −10,5 dBFS, bus actif 28–82 %.
- **Limiteur** : 0,00 dB de réduction sur tous les scénarios. Sur les extraits, le limiteur ne travaille que sur les trois morceaux dont la source culmine à 0,00 ou −0,17 dBFS (`electronic_dense`, `wide_stereo_electronic`, `wide_decay_stereo`) : la source seule y subit 0,09–0,26 dB de réduction, DIRECTOR 0,07–0,26 dB, CINEMATIC/DREAMSCAPE 0,05–0,26 dB — jamais plus que la source seule. Les presets spatiaux seuls (inchangés v0.22) atteignent 0,00–0,43 dB sur ces mêmes extraits. Le bus de scène n'ajoute donc aucune réduction de gain au-delà de celle de la source.
- True Peak : **estimation** Hermite 4× (pas un true-peak normalisé BS.1770).

Protocole et comparaisons complètes : [AB_COMPARISONS_V023.md](AB_COMPARISONS_V023.md).

## 8. Ce qui reste hors de portée

- **Aucun test sur appareil** (Pixel 6a, Android 16), aucun test instrumenté, aucun émulateur : le pipeline réel Android (AudioTrack, périphériques, charge thermique) n'est pas validé par ces mesures. Protocole d'écoute : [TEST_PROTOCOL_V023.md](TEST_PROTOCOL_V023.md).
- **Aucune écoute réelle** : les niveaux, crêtes et équilibres sont mesurés, pas jugés à l'oreille.
- Mesures **JVM hors temps réel** (24 kHz, offline) : le ratio « temps réel » du CSV (`render_realtime_x`) ne dit rien de la latence ou du coût CPU sur téléphone.
- La latence de mise en scène mesurée (détecteur + tick 64 ms du banc : 64–1 024 ms selon l'événement) est une latence **de banc** ; en production, s'ajoutent le tick EngineHub de 50 ms et la quantification au bloc audio.
- Le coût mémoire et CPU de `ReverbUnit` + 8 `SpatialUnit` sur mobile n'est pas mesuré.

Docs liées : [SOUND_LIBRARY_V023.md](SOUND_LIBRARY_V023.md) · [SPATIAL_ENGINE_INTEGRATION_V023.md](SPATIAL_ENGINE_INTEGRATION_V023.md) · [MUSIC_EVENT_DETECTION_V023.md](MUSIC_EVENT_DETECTION_V023.md) · [SMART_CINEMATIC_DIRECTOR_V023.md](SMART_CINEMATIC_DIRECTOR_V023.md) · [AB_COMPARISONS_V023.md](AB_COMPARISONS_V023.md) · [mesures v023](measurements/v023/README.md)
