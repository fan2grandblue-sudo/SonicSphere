# Architecture SMART v0.28.0-alpha01

**Date :** 29 décembre 2026 (UTC) · **Objet :** comment SMART traite la musique en v0.28, de l'analyse à la sortie.
**Voir aussi :** [AUDIT_V028.md](AUDIT_V028.md) · [DSP_DIAGNOSTICS_V028.md](DSP_DIAGNOSTICS_V028.md) · [SPATIAL_ENGINE_COMPARISON_V028.md](SPATIAL_ENGINE_COMPARISON_V028.md) · [DIRECTOR_V028.md](DIRECTOR_V028.md) · [CINEMATIC_V028.md](CINEMATIC_V028.md) · [DREAMSCAPE_V028.md](DREAMSCAPE_V028.md) · [mesures](../measurements/v028/README.md).

## 1. Vue d'ensemble

```
SmartEngine (48 kHz, enableSpatialV028 = true)
  ├─ analyse locale légère (fenêtres 64 ms / ticks 64 ms) : RMS, crête, side, corrélation, bandes graves/corps/voix/aigu,
  │   score de voix (voiceScore), densité, largeur source (sideMidRatio), moment musical (CALM, INTRO, VERSE, BUILD,
  │   CHORUS, DROP, BREAK, RESUME, INSTRUMENTAL, PHRASE_END, TRANSITION)
  ├─ SmartSpatialDirectorV028.plan(analyse) → SpatialDirectiveV028 (immuable) :
  │   style, active, neutral, composants (6 bits), orbitMix, wideMix, azimuth, azimuthHigh, distance, elevation,
  │   width, air, reflections, reverbDb, bassTrimDb, sideBoostDb, + champs de diagnostic (demandé / plafonné / raison)
  ├─ gardien AudioQualityGuardianV028.evaluate(StageTelemetryV028, tMs) → verdict (veto 450 ms, drapeaux, raison)
  ├─ AudioTrack / lecture PCM → EngineCore.setMusicSpatialV028(directive) → MusicSpatialStageV028 à l'étape 2b
  │   (après les couches/SpatialUnit de mode, avant le limiteur 0,97) → sortie
  └─ EngineCore.musicSpatialTelemetryV028() → retour au SmartEngine (boucle de télémétrie : appliqué / mesuré / veto)
```

- **Un seul étage spatial** actif à la fois : `MusicSpatialStageV028` remplace v0.27 s'il est installé (`setMusicSpatialV027` conservé mais désactivé dans l'application).
- **Aucun son ajouté**, aucune séparation de sources : uniquement les moteurs existants (`SpatialUnit` ×2, `ImmersiveUnit`, `ReverbUnit`) sur le signal réel.
- **Passthrough bit-exact** si `d == null || !d.active`, `d.neutral`, ou `d.components == 0` (test `V028StageTest.inactiveAndNeutralAreExactPassthrough`).
- 0 allocation sur le thread audio : buffers préalloués, `process()` en place.

## 2. Composants de la directive (`SpatialDirectiveV028`)

| Bit | Composant | Ce qu'il pilote |
|---|---|---|
| 1 | `COMPONENT_LATERAL` | azimut corps + aigu (si orbite active) |
| 2 | `COMPONENT_WIDE` | `ImmersiveUnit` (largeur, air, réflexions) |
| 4 | `COMPONENT_DEPTH` | distance, réflexions, réverbération |
| 8 | `COMPONENT_ORBIT` | `SpatialUnit` ×2 (orbite binaurale plein mix hors basses) + élévation |
| 16 | `COMPONENT_BASS` | coupure Bass Intelligence (jamais de boost) |
| 32 | `COMPONENT_WIDTH` | étage de largeur (side boost de la couche sans basses) |

`COMPONENT_ALL = 63` par défaut. Valeurs par style (bornes du directeur) :

| Paramètre | DIRECTOR | CINEMATIC | DREAMSCAPE |
|---|---|---|---|
| `orbitMix` | 0,46–0,60 (plafond 0,62) | 0,52–0,66 (plafond 0,68) | 0,52–0,68 (plafond 0,72) |
| `wideMix` | 0,36–0,42 (plafond 0,46) | 0,36–0,44 (plafond 0,46) | 0,32–0,44 (plafond 0,46) |
| `sideBoostDb` | 2,8 dB | 4,2 dB | 4,6 dB |
| `azimuth` corps (≤) | 0,22 (voix ×0,70 ; plafond 0,24) | 0,80 × crête (voix ×0,55) | 1,0 × trajectoire (voix ×0,55) |
| `azimuthHigh` (≤) | 0,42 (plafond 0,46) | 1,0 × crête (voix ×0,88) | 1,0 × trajectoire (voix ×0,90) |
| `distance` | 0,28–0,38 (+0,07·ds2) | 0,30–0,68 | 0,38–0,68 × modulation |
| `elevation` | 0,05 × ds | 0,02–0,18 | 0,20 × s3 |
| `reverbDb` | −12 dB (plage −22…−6) | −15,6…−8,2 (selon moment) | −11,1…−7,3 |
| `wideSource` (source déjà large, `sideMidRatio ≥ 0,70`) | atténue orbite/largeur et azimut (`wideScale` 0,22–1) | idem | idem |
| Voix (`voiceScore ≥ 0,62` ou ancre voix) | az corps ×0,70 | orbite ×0,92, largeur ×0,94, az corps ×0,55, az aigu ×0,88 | orbite ×0,97, largeur ×0,95, az corps ×0,55, az aigu ×0,90 |

Détail des trajectoires : [DIRECTOR_V028.md](DIRECTOR_V028.md), [CINEMATIC_V028.md](CINEMATIC_V028.md), [DREAMSCAPE_V028.md](DREAMSCAPE_V028.md).

## 3. Le gardien (`AudioQualityGuardianV028`)

Évalué à chaque tick (64 ms) sur `StageTelemetryV028` (valeurs lissées de l'étage : RMS delta τ 0,4 s, bande basse 20–100 Hz, corps/voix 180 Hz–1,4 kHz, side %, corrélation, équilibre L/R, saut d'entrée, crête de sortie, non-fini, blocs neutres).

| Règle | Seuil | Effet |
|---|---|---|
| Non-fini / NaN | — | veto dur |
| Crête | > 0,999 **et** > crête source + 0,002 | veto dur |
| True-peak estimé (Hermite ×4) | > 1,5 dBTP | veto dur |
| Saut d'échantillon | > max(1,8 ; 1,5·inJump + 0,20) | veto dur (relatif à la source depuis v0.28) |
| Side | souple > max(28 %, source+7) ; dur > max(44 %, source+13) | souple (3 ticks → neutre 450 ms) / dur |
| Corrélation | souple < min(0,18, source−0,12) ; dure < min(0,00, source−0,25) | souple / dur |
| ΔRMS | > 2,2 dB | dur |
| Basses 20–100 Hz | > 1,8 dB | dur |
| Corps/voix | > 3,5 dB | dur |
| Dérive d'équilibre L/R | souple > 4,0 dB, dur > 6,5 dB **si |az corps| et |az aigu| ≤ 0,12** | souple / dur (une orbite voulue n'est jamais une dérive) |
| Drapeau largeur/volume/instruments | drapeaux de diagnostic | **ne veto jamais seuls** ; 3 ticks souples → neutre 450 ms |

Verdict : `veto = true` → l'étage reçoit `neutral = true` pendant `VETO_HOLD_MS = 450 ms` ; le compteur de veto est exposé (`smartV028VetoPct`). Mesuré sur le banc : veto moyen **0,06 / 0,80 / 1,37 %**, max **1,10 / 5,90 / 11,70 %** ; cause principale des vetos : `melancholic_nocturne` DREAMSCAPE (corrélation / side sur les fins de notes, 22 ticks sur 188).

## 4. Boucle de télémétrie et intégration

- `EngineCore.setMusicSpatialV028(d)` / `musicSpatialTelemetryV028()` / `musicSpatialV028Active`.
- `SmartEngine(enableSpatialV028 = true)` : `spatialDirectiveV028`, `spatialTelemetryV028`, `applySpatialGuardianV028(...)`.
- `EngineHub` pousse la directive et les diagnostics ; le panneau SMART affiche demandé → appliqué (orbite, largeur, side boost, azimuts, ITD, élévation, réverb, dry) et le dernier verdict du gardien.
- Chaîne vérifiée par `V028StageTest.integrationSmartEngineDrivesTheThreeIdentities` (vrai `SmartEngine` + vrai `EngineCore` + vrai étage, 14 s de mix synthétique) :

| Style | Δ side | Orbite appl. | Largeur appl. | Side boost | Azimut corps / aigu | ITD corps / aigu | Élévation | Veto |
|---|---|---|---|---|---|---|---|---|
| DIRECTOR | +1,01 pt | 0,60 | 0,40 | 2,8 dB | 0,21 / 0,40 | 96 / 179 µs | 0,05 | 0 / 204 ticks |
| CINEMATIC | +3,36 pt | 0,64 | 0,36 | 4,2 dB | 0,57 / 0,72 | 259 / 325 µs | 0,12 | 0 / 204 ticks |
| DREAMSCAPE | +3,13 pt | 0,66 | 0,34 | 4,6 dB | 0,48 / 0,78 | 215 / 352 µs | 0,19 | 0 / 204 ticks |

## 5. Différences avec v0.27 (résumé)

| Sujet | v0.27 | v0.28 |
|---|---|---|
| Étage | `MusicSpatialStageV027` | `MusicSpatialStageV028` (nouveau, v0.27 intact) |
| Crossover | 4 HP identiques (faux HP8) | LR4 180 Hz |
| Mix | additif, `dry = 1 − orb − largeur` | en puissance, `dry = sqrt(1 − wetP)` |
| Niveau couche spatiale | dépendait de la corrélation ; rider 0,75–1,30 | auto-level du rest (0,3–3,0) + rider exact 0,65–1,45 |
| Côté | non traité | side boost 2,8 / 4,2 / 4,6 dB sur couche sans basses |
| Crossover peak trim | trim de `rest` seul, pompait 1,00 ↔ 0,40 | peak guard lisse sur le mix réel |
| Directeur | silence : `silenceMs ≥ 1500` ou `rmsDb < −55` ; DIRECTOR immobile | porte −68 dBFS / 600 ms ; DIRECTOR mobile 0,060 Hz |
| Gardien | saut absolu 1,8 ; côté dur 40 % | saut relatif à la source ; côté souple 28 % / dur 44 % ; drapeau largeur non veto |
| Azimut / ITD corps max | 0 / 0 ; 75 / 205 ; 196 / 299 µs | 85 / 177 ; 203 / 294 ; 195 / 299 µs (moyennes) |
| Δ side moyen | +0,44 / +1,42 / +1,80 pt | **+2,83 / +4,18 / +5,04 pt** |

## 6. Ce qui n'est pas dans SMART v0.28

- Pas de séparation de sources (pas de « voix isolée ») : le « focus mobile » est la rotation indépendante de la bande aiguë (> 1,4 kHz) par rapport au corps/voix.
- Pas de HRTF mesurée ni de rendu avant/arrière ; élévation = indice léger (ITD/ILD + distance).
- Le détecteur d'événements v0.23, le directeur de scènes v0.24 et les 59 sons ne sont **pas** sur le chemin SMART (historiques, désactivés depuis v0.25).
- Étages v0.25, v0.26, v0.27 conservés dans le code et les tests, désactivés dans l'application.
