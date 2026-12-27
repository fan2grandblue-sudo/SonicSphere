# Stabilisation SMART (v0.7.3.1-alpha01)

## Audit des métriques → influence réelle sur le DSP

| Métrique | Origine / calcul | Mise à jour | Fiabilité | Influence DSP V0.7.3.1 |
|---|---|---|---|---|
| BPM + confiance | `SignalAnalyzer` : autocorrélation d'enveloppe d'onsets | ~43 ms (hop 2048) | estimation, confiance affichée | pulse visuel (`beatPulse`) ; pas de modulation DSP directe |
| Onset / transitoire | flux spectral | ~43 ms | moyenne | `beatPulse`, règle énergie |
| RMS / énergie | RMS par hop | ~43 ms | bonne sur signal actif | choix de contenu, intensité SMART, cibles Dynamic Environment |
| Écart dynamique | spread RMS sur fenêtre | ~43 ms | indicative | cibles profondeur/diffusion, règle calme vs énergique |
| Ratios low/mid/high | énergie bandes FFT | ~43 ms | indicative | règle encombrement grave, cible largeur |
| Score vocal | énergie 300–3400 Hz × modulation syllabique | ~43 ms | heuristique (pas une séparation) | Voice Anchor, cibles d'environnement atténuées |
| Stabilité vocale | moyenne/variance exponentielles du score | tick 20 Hz | heuristique | ancre, gel du mouvement |
| Silence / clipping | RMS, crête | ~43 ms | fiable | gel / réduction d'intensité |
| Confiance de décision | règles pondérées | tick 20 Hz | indicative | hystérésis (`minConfidence`, `holdMs`, `minDwellMs`) |

## Changements V0.7.3.1

1. **Cohérence Voice Anchor** : toutes les décisions passent par `decorate()` (voir `VOICE_ANCHOR_VALIDATION_V0731.md`).
2. **Dynamic Environment n'est plus seulement descriptif** : `updateEnvironmentTargets()` calcule des cibles lissées (15 % par tick) de profondeur, largeur et diffusion :
   - énergie = `clamp((rmsDb + 42) / 32)` ; dynamique = `clamp(dynamicSpreadDb / 14)` ; densité = `highRatio + 0,5·midRatio` ; transition si variation RMS > 6 dB ;
   - `depth = 0,25 + 0,35·énergie + 0,15·dynamique` (max 0,80) ;
   - `width = 0,22 + 0,28·énergie + 0,22·densité − 0,15·lowRatio` (max 0,80) ;
   - `diffusion = 0,12 + 0,25·dynamique + 0,18·transition` (max 0,70) ;
   - clipping : profondeur ×0,5, largeur ×0,4, diffusion ×0,5 ; Voice Anchor : largeur ×0,35, profondeur ×0,65, diffusion ×0,6 ; silence : décroissance douce.
   - Rendu réel : `AutomationStack.smartPlan()` ajoute une couche `SPATIAL_3D` discrète (`smart_dynamic_env`, mix ≤ 0,30, largeur, profondeur, HRTF léger, `stereoKeep`). La signature de recompilation dans `EngineHub` inclut les trois valeurs (quantifiées à 2 %) pour que le DSP soit réellement recompilé quand l'environnement change.
3. **Explicabilité** : `pendingProfile` (prochaine évolution en attente d'hystérésis) ; l'Analyseur affiche aussi profondeur/largeur/diffusion et la prochaine évolution possible.
4. **Marche aléatoire maîtrisée** : hold 1200 ms, dwell 4500 ms, anti-oscillation (≥ 3 changements en 20 s → hold doublé, confiance +0,08 par excès), urgence clipping/silence 250 ms.

## Validation JVM (`V0731StabilizationTest`)

- `smartDoesNotChangeProfileEveryTick` : alternance voix/batterie sur ~30 s → au moins un changement, au plus 8 (pas de blocage total, pas d'oscillation à chaque tick).
- `everyTickPathReturnsCoherentDecision`, `anchorAttenuatesWidthAndDoesNotBlockEveryAdaptation`, `anchorReleasesAfterVoiceAndStaysOffForInstrumental`.
- Non-régression : tests SMART V0.7.2/V0.7.3, `ModeDistinctnessTest`, `RealMusicDspTest`.

## Limites

- Les cibles d'environnement sont globales (pas de séparation voix/instrument) ; sous Voice Anchor, elles réduisent la largeur mais ne séparent rien.
- Aucune écoute réelle ; l'équilibre subjectif des couches `smart_dynamic_env` (mix ≤ 0,30) reste à valider sur Pixel 6a.
- Statut : **JVM ONLY** ; validation auditive **NOT VERIFIED**.
