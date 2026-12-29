# Directeur artistique et trois identités SMART — v0.24

**Objet :** décrire le directeur contextuel v0.24 (`CinematicDirectorV024`, `CinematicStageSystemV024`), les trois identités (DIRECTOR, CINÉMATIQUE, DREAMSCAPE), les scènes, le silence, l'anti-répétition et les diagnostics.
**Fichiers :** `core/stage/CinematicDirectorV024.kt`, `core/stage/CinematicStageSystemV024` (dans le même fichier), `core/stage/SoundMetadataV024.kt`, `core/stage/MusicProfileV024.kt`, `core/smart/SmartEngine.kt`, `core/engine/EngineCore.kt`, `service/EngineHub.kt`, `core/atmosphere/AtmosphereDiagnostics.kt`, `ui/SmartImmersivePanel.kt`, `ui/PlasmaScreen.kt`.
**Version :** `0.24.0-alpha01` (versionCode 31) · **Date :** 28 décembre 2026.
**Limites :** aucune écoute humaine, aucun test Pixel 6a / Android 16. Voir [TEST_PROTOCOL_V024.md](TEST_PROTOCOL_V024.md).

---

## 1. Trois identités distinctes

| | DIRECTOR | CINÉMATIQUE | DREAMSCAPE |
|---|---|---|---|
| Chemin | **v0.22 inchangé** : `AtmosphereMixer` via `EngineHub.setAtmosphere`, `SmartEngine.stagePlan` = plan désactivé (`reason` explicite). | `CinematicStageSystemV024` → `SpatialStageV024` (panner v0.24 + réverbération). | Idem, autre grammaire de scènes et de sons. |
| Cues de scène | **aucun** (le bus de scène reste éteint). | oui, contextuels. | oui, contextuels, plus immersifs. |
| Force spatiale | — (spatialisation discrète d'origine) | **0,92** | **1,0** |
| Plafond du bus | — | 0,42 | 0,40 |
| Duck max / plafond RMS rel. musique | — | 2,0 dB / 0,55 | 2,5 dB / 0,60 |
| Voix max simultanées | — | 2 | 3 |
| Scène calme | aucun ajout | **NO_OP** (aucune scène, aucun cue) | **« Pierre dans l'eau calme »** (12 s) puis repos 11 s |
| Identité sonore | référence musicale | impacts, sub-drop, whoosh, cordes, nappes, riser, piano, cloches **uniquement** en fin de phrase calme/mélancolique/ambiant. | eau, verre, souffles, ondes, spirales, sphère, résonances profondes, nuages. |

Le chemin DIRECTOR n'est pas « CINÉMATIQUE allégé » : il ne passe pas par le directeur v0.24 ni par le bus de scène. Les tests `V023StageTest` / `V023AbComparisonTest` (épinglés sur l'étage v0.23) et les lignes `director` de `ab_summary.csv` vérifient que ce chemin reste la référence (écart RMS ≤ 0,5 dB vs source, équilibre ≤ 0,25 dB, aucun cue, lit d'ambiance discret).

## 2. Fonctionnement du directeur v0.24

À chaque tick de contrôle (≈ 50 ms dans l'application, 64 ms dans le banc) :

1. **Détecteur** : `MusicEventDetectorV023` (inchangé depuis la v0.23) fournit l'événement, sa confiance et sa latence de détection.
2. **Analyseur de profil** : `MusicProfileAnalyzerV024` met à jour le profil musical et le contexte (`MusicalContextV024` : voix, basses, densité, brillance, calme). Voir [MUSICAL_COMPATIBILITY_V024.md](MUSICAL_COMPATIBILITY_V024.md).
3. **Observation** : fenêtre d'observation initiale avant toute scène (le profil et le morceau s'installent).
4. **Événement** : DROP, BREAK, RESUME, CUT, RISE, PHRASE_END, TRANSITION, ACCENT. Pour chaque emplacement, le directeur fournit une **liste ordonnée de candidats** `(son, intention, bonus de rôle)` au sélecteur contextuel.
5. **Sélection** : `SoundSelectorV024` applique refus durs → compatibilité → pénalité de répétition → seuil 0,56. Si rien ne passe : **aucun cue**, refus compté et expliqué (`refusalReason`). Le silence est une décision artistique, pas un échec.
6. **Scènes** : chaque scène a une durée de vie et un repos associé (CINÉMATIQUE 10 s, DREAMSCAPE 11 s) ; le directeur ne démarre pas de nouvelle scène pendant le repos. Les cues ont des cooldowns par son (renforcés pour les cloches / cristallins) et un budget de voix par style.
7. **Gain spatial** : chaque cue porte un `spatialGain` (0–1) choisi par le directeur ; le gain appliqué par l'étage vaut `spatialGain × force du style` (voir [AUDIT_SPATIAL_V024.md](AUDIT_SPATIAL_V024.md)).

### 2.1 Rôles et intentions

`SoundIntent` : `SCENE_OPEN`, `SCENE_BODY`, `SCENE_VEIL`, `BREAK_DISPERS`, `RESUME_CONVERGE`, `CUT_CROSS`, `RISE_BUILD`, `RISE_CRESCENDO`, `PHRASE_END`, `TRANSITION`, `ACCENT`, `AMBIENT_DROP`, `AMBIENT_BODY`.

Exemples de listes de candidats (l'ordre exact et les bonus sont dans `CinematicDirectorV024.kt`) :

| Événement | CINÉMATIQUE | DREAMSCAPE |
|---|---|---|
| RISE | `BOWED_STRINGS`, `DEEP_RESONANCE`, `ATMOSPHERIC_SYNTH`, `WATER_PLOP_DEEP` | `ATMOSPHERIC_VEIL`, `CINEMATIC_SWELL`, `BOWED_STRINGS`, `ATMOSPHERIC_SYNTH` |
| RISE soutenu (montée continue) | `HARMONIC_WAVES`, `CINEMATIC_SWELL`, `RISER`, `ATMOSPHERIC_VEIL`, `DEEP_RESONANCE` | `RISER`, `CINEMATIC_SWELL`, `BOWED_STRINGS`, `REVERSE_RISE` |
| PHRASE_END | `SOFT_BELL` (0,34), `CINEMATIC_END` (0,26), `DEEP_RESONANCE` (0,22), `BOWED_STRINGS` (0,16) | `GLASS_RESONANCE`, `ORBITAL_RESONANCE`, `SUSPENDED_RESONANCE`, `SOFT_BELL` |
| TRANSITION | `LOW_PIANO`, `PLUCKED_STRING`, `BOWED_STRINGS`, `ATMOSPHERIC_SYNTH`, `ETHEREAL_PIANO` | `WATER_RIPPLE`, `ATMOSPHERIC_ARP`, `PLUCKED_STRING`, `SUSPENDED_RESONANCE` |
| ACCENT | `SOFT_PERCUSSION`, `WOOD_RESONANCE`, `SUBTLE_GLITCH`, `SOFT_PULSES`, `DIGITAL_SPARKLES` | `CIRCULAR_RESONANCE`, `WATER_RIPPLE`, `SOFT_PULSES`, `GLASS_RESONANCE` |

Sur un profil électronique / rock / voix, les refus durs éliminent les cloches et les notes mélodiques ; sur un passage chargé en basses, `SUB_DROP` et `CINEMATIC_IMPACT` sont refusés ; le directeur bascule alors sur les autres candidats ou reste silencieux.

### 2.2 Scènes DREAMSCAPE

- **« Pierre dans l'eau calme »** (scène d'ambiance calme, 12 s, puis repos 11 s) : `WATER_DROP` + `CENTER_BURST` (apparition au centre), `CRYSTAL_DROP` / `WATER_RIPPLE` + `EXPANDING_RING` (expansion), `GENTLE_WAVES` + `STONE_IN_WATER` (propagation autour de l'auditeur), `GLASS_RESONANCE` / `ORBITAL_RESONANCE` + `SPHERICAL_ORBIT` (orbite), `ETHEREAL_BREATH` / `AIR_VEIL` / `ETHEREAL_HALO` + `CIRCULAR_PROPAGATION` (propagation circulaire), `MIST` / `RAIN_ON_LEAVES` / `WIND_IN_LEAVES` / `DIFFUSE_CLOUD` + `RADIAL_DIFFUSION` (dispersion), `ETHEREAL_HALO` / `DIFFUSE_CLOUD` + `SPHERICAL_FADE` (dissolution). Chaque emplacement passe par le sélecteur contextuel : un candidat refusé est remplacé ou laissé vide.
- **« Œil du cyclone »** : autre scène d'ambiance (textures aquatiques et aériennes, mouvements circulaires et de profondeur).
- **DROP / BREAK / RESUME / CUT / RISE / PHRASE_END / TRANSITION / ACCENT** : grammaire DREAMSCAPE (eau, verre, ondes, sphère, spirales) définie dans `CinematicDirectorV024.kt` ; les jeux de sons DROP CINÉMATIQUE et DREAMSCAPE sont **disjoints** (vérifié par `V024AbComparisonTest`).
- **CUT DREAMSCAPE** : pas de `WHOOSH` (réservé à CINÉMATIQUE) ; la coupe est une **sphère / orbite** (`PASSING_SPHERE` puis `DOUBLE_ORBIT`, et `CROSS_ORBIT` une coupe sur trois) avec `CRYSTAL_DROP`, `WATER_RIPPLE`, `CRYSTAL_NOTES` ou `DIGITAL_SPARKLES`. Sur un profil électronique ou rock, les candidats cristallins sont refusés (seuls `WATER_RIPPLE` / `DIGITAL_SPARKLES` restent, ou silence).

### 2.3 Scènes CINÉMATIQUE

- **DROP** : `CINEMATIC_IMPACT`, `SUB_DROP` (refusés si basses saturées → repli sur nappe / halo / voile), anneau en expansion (`EXPANDING_RING`).
- **BREAK** : dispersion (`ATMOSPHERIC_VEIL` / `MIST` / `RADIAL_DIFFUSION`), texture adaptée au profil.
- **RESUME** : convergence (`REVERSE_RISE` + `SPHERE_BACK_TO_FRONT`, `CINEMATIC_SWELL` + `CONVERGENCE_SPIRAL`).
- **CUT** : `WHOOSH` alterné gauche → droite / droite → gauche (toutes les 4 coupes : `REVERSE_IMPACT` + `SPHERICAL_ORBIT`), jamais deux fois le même sens de suite. Une répétition s'entend comme le même son **avec le même mouvement** à moins de 2,5 s ; l'alternance gauche/droite voulue n'est pas une répétition.
- **RISE** : montée progressive (`ATMOSPHERIC_VEIL` + `SPIRAL_OUT`, cordes / crescendo sur profil orchestral), puis riser si la montée se prolonge.
- **PHRASE_END / TRANSITION / ACCENT** : voir tableau ci-dessus.
- **Scène d'ambiance épique** : « Ouverture cinématographique » (nappes, cordes, mouvements d'expansion), soumise au repos et au budget.

## 3. Intégration et transport

```
SmartEngine.update (contrôle)
  └─ CinematicStageSystemV024.update → StagePlan (cues + profil + contexte + raisons + gains spatiaux)
EngineHub (tick ~50 ms)
  ├─ engine.setStage(true, style)
  ├─ file de cues (≤ 32) : à l'échéance → engine.triggerStageCue(sound, movement, gain, phase, seed, spatialGain)
  └─ updateStageDiagnostics(plan) : remplit AtmosphereDiagnostics (plan + télémétrie audio)
EngineCore.render (audio)
  ├─ anneau SPSC → SpatialStageV024.trigger(..., spatialGain)
  ├─ SpatialStageV024.render → panner v0.24 par voix + ReverbUnit partagé
  └─ mixStageV024 (priorité musique) → limiteur de sécurité inchangé
```

Un cue planifié pour une échéance précise (`atMs`) n'est jamais bloqué derrière un cue plus tardif (file triée par `atMs`). Un cue périmé (> 2,5 s de retard) est abandonné. Voir [AUDIO_PIPELINE_V024.md](AUDIO_PIPELINE_V024.md).

## 4. Diagnostics (onglet SMART, section v0.24)

Ajoutés dans `AtmosphereDiagnostics`, remplis par `EngineHub.updateStageDiagnostics`, affichés dans `SmartImmersivePanel` (« Mise en scène contextuelle et spatialisation (v0.24) ») et exportés dans le JSON de `PlasmaScreen` :

| Information demandée | Champ diagnostic | Clé JSON |
|---|---|---|
| Profil musical détecté | `stageProfile` | `smartStageProfile` |
| Confiance du profil | `stageProfileConfidence` | `smartStageProfileConfidence` |
| Raison du profil (features résumées) | `stageProfileReason` | `smartStageProfileReason` |
| Contexte musical | `stageContext` | `smartStageContext` |
| Voix présente / basses dominantes | `stageVoicePresent`, `stageBassHeavy` | `smartStageVoicePresent`, `smartStageBassHeavy` |
| Compatibilité du son | `stageSoundCompatibility` | `smartStageSoundCompatibility` |
| Raison du choix | `stageSoundReason` | `smartStageSoundReason` |
| Raison du refus d'un son | `stageRefusalReason`, `stageRefusalsTotal` | `smartStageRefusalReason`, `smartStageRefusalsTotal` |
| Gain spatial demandé | `stageSpatialGainRequested` | `smartStageSpatialGainRequested` |
| **Gain spatial réellement appliqué** (télémétrie) | `stageSpatialGainApplied` | `smartStageSpatialGainApplied` |
| Énergie spatiale mesurée à la sortie | `stageSpatialEnergyPct` | `smartStageSpatialEnergyPct` |
| Amplitude du mouvement (balayage, excursion, ILD max) | `stagePanSwing`, `stageExcursion`, `stageMaxIldDb` | `smartStagePanSwing`, `smartStageExcursion`, `smartStageMaxIldDb` |
| Équilibre L/R du bus / niveau de sortie | `stageBalanceDb`, `stageOutputLevelDb` | `smartStageBalanceDb`, `smartStageOutputLevelDb` |
| État du moteur spatial | `stageSpatialEngine` | `smartStageSpatialEngine` |
| État du bus (RMS, crête, voix, duck) | champs `stageBus*` (v0.23 conservés) | `smartStageBus*` |
| Événement détecté, mouvement choisi, son sélectionné, NO_OP | champs v0.23 conservés (`stageEventLabel`, `stageMovementLabel`, `stageSoundLabel`, `stageNoopReason`…) | `smartStage*` |

Les informations v0.23 restent affichées (« Mise en scène événementielle (v0.23) », « Événement détecté », « Scène choisie · repos / NO_OP », « Mouvement spatial choisi », « Effet réellement rendu », « Bus de scène (état / RMS / crête) », « Repos artistique », « NO_OP »). La section v0.24 est repliable ; le panneau n'a pas été réorganisé.

**Lecture des diagnostics** : si `stageSpatialGainApplied` est nul alors qu'un cue est audible → anomalie. Si aucun cue n'est joué : `stageNoopReason` ou `stageRefusalReason` doit expliquer pourquoi (profil, refus, cooldown, repos, silence). La télémétrie vient du fil audio (dernier bloc rendu), pas du plan de contrôle : elle montre ce qui est **réellement** appliqué.

## 5. Limites

- Les diagnostics affichent la valeur du **dernier bloc audio rendu** : pendant un repos ou un silence, ils retombent à 0 / état inactif.
- L'interface v0.24 **n'a pas été ouverte ni relue visuellement** (pas d'émulateur ni d'appareil) : seuls les tests de contrat UI (`V021UiContractTest`) vérifient la présence des libellés et des clés JSON.
- Les scènes et listes de candidats sont des choix artistiques codés, vérifiés par mesures (refus, absence de cloches, cohérence de profil) — pas par une écoute humaine.
