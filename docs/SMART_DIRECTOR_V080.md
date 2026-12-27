# SMART Music Director V0.8 — architecture, personnalités et validation

> Version **0.8.0-alpha01**. Implémenté dans `core/smart/SmartEngine.kt` et
> `core/smart/MusicMemory.kt`. Fonctionnement **local et hors ligne**, sans modèle ML.
> Validation : tests JVM uniquement ; **aucune écoute réelle**.

## 1. Vue d'ensemble

```
Signal audio (thread audio)
   └─ SignalAnalyzer ──► AnalysisMetrics (snapshot immuable)
                              │
Thread de contrôle : SmartEngine.tick(nowMs)
   1. evaluate() ───────────► décision de base (conservée de v0.7.4)
   2. TemporalMemory.push() ─► MemorySnapshot (1,3 s / 8 s / 20,5 s)
   3. StructureTracker.update() ► section estimée + confiance + historique (16 segments)
   4. SmartDirector.advise() ──► DirectorAdvice
        • personnalité (BALANCED / IMMERSIVE)
        • profil, intensité, durée de transition
        • cibles profondeur / largeur / diffusion / ambiance
        • intervene (« intervenir » ou « ne rien faire »)
   5. Hystérésis existante (maintien 1,5 s, durée min 6 s, anti-oscillation)
   6. Lissage des cibles d'environnement (0,14 Balanced / 0,18 Immersive par tick)
   7. SmartDecision (décision + explication en clair)
```

`evaluate()` et la machine à hystérésis v0.7.4 restent **intacts** : le directeur ajoute une
couche de conseil autour d'eux. Les décisions de base historiques (profil, intensité) restent
donc compatibles avec les tests existants (`SmartEngineTest`, `V0731StabilizationTest`,
`V074RegressionTest`).

## 2. Niveau 1 — analyse continue (compléments V0.8)

`SignalAnalyzer` (FFT 4096, hop 2048) produisait déjà : RMS, crête, crête/RMS, enveloppe, silence,
clipping, signal faible, 10 bandes, centroïde, flux spectral, confiance rythmique, BPM, densité
de transitoires, score de voix, modulation, débit de syllabes.

Nouveaux champs `AnalysisMetrics` mesurés en continu :

| Mesure | Usage par le directeur |
|---|---|
| `spectralRolloffHz` (85 % de l'énergie) | timbre, montée en brillance |
| `spectralFlatness` | bruité vs tonal |
| `subBassRatio`, `presenceRatio`, `airRatio` | équilibre spectral fin |
| `stereoCorrelation` | cohérence stéréo (diagnostic) |
| `sideMidRatio` | largeur réelle du mix |
| `percussiveness` (densité de transitoires) | densité rythmique |
| `onsetRateHz` (3 s) | activité rythmique |
| `dynamicRangeDb` (p10–p90) | dynamique du contenu |
| `zeroCrossRate` | brillance / bruit |

Tous les accumulateurs sont remis à zéro à chaque hop publié et à `reset()`.

## 3. Niveau 2 — éléments musicaux

`SmartDirector.dominantElement(m)` classe l'élément dominant à partir des mesures :
`VOIX` (score vocal et part de bande vocale), `BASSES`, `PERCUSSIONS`, `INSTRUMENTS` (médiums /
aigus), `MIX ÉQUILIBRÉ`, `INDÉTERMINÉ`. C'est une **hypothèse heuristique**, pas une séparation
de sources.

## 4. Niveau 3 — structure musicale

`StructureTracker` (classification + maintien) estime : `INTRODUCTION`, `COUPLET`, `REFRAIN`,
`PONT`, `BREAK / PAUSE`, `MONTÉE`, `CLIMAX`, `CONCLUSION`, `INDÉTERMINÉ`.

Règles principales (déterministes) :
- **Break** : silence ≥ 1,5 s ou RMS < −52 dB ; **chute** : tendance ≤ −2,5 dB ou saut ≤ −3 dB
  (conclusion après 40 s si le niveau reste bas).
- **Montée** : tendance ≥ +2,5 dB ou saut ≥ +3 dB **et** tension ≥ 0,40.
- **Climax** : niveau élevé (> −19 dB et ≥ moyenne 8 s + 1 dB) et signal rythmique/dense ou
  tension ≥ 0,55.
- **Refrain / Couplet** : signal rythmique ≥ −26 dB ; refrain si plus plein/dense que la
  mémoire 8 s, sinon couplet.
- **Pont** : nouveauté ≥ 0,45 avec mémoire 8 s remplie.
- **Confiance** : 0,35 + 0,45 × nouveauté + 0,20 × remplissage mémoire, bornée 0,30–0,90.
- **Anti-scintillement** : un candidat doit rester stable 1,4 s (0,7 s si break ou nouveauté
  ≥ 0,55) avant d'être accepté. Historique borné à 16 segments horodatés (début/fin).
- Incertitude assumée : une section est toujours présentée comme une **estimation**.

## 5. Niveau 4 — trajectoire musicale

`MemorySnapshot` (calculé depuis la mémoire) fournit : `shortRmsDb`, `mediumRmsDb`, `longRmsDb`,
`energyTrendDb` (1,3 s vs 1,3–2,6 s), `energyJumpDb` (1,3 s vs 8 s), `fluxMean`, `fluxTrend`,
`centroidMeanHz`, `lowMean`, `highMean`, `percussiveMean`, `onsetRateHz`, `novelty` (distance
entre la dernière 1,3 s et 2,5–6,5 s), `tension` (montée d'énergie, flux, centroïde, niveau),
`variationDb` (écart-type long), `durationMs`. Ce sont des indicateurs **probabilistes** ; aucune
émotion ressentie n'est prétendue détectée.

## 6. Mémoire temporelle

`TemporalMemory` : 720 entrées max (1 par hop, timestamps duplicates ignorés), soit ≈ 30,7 s à
48 kHz, 7 tableaux de flottants (~20 Ko). Fenêtres : `SHORT` 30 hops (≈ 1,3 s), `MEDIUM` 186
(≈ 8 s), `LONG` 480 (≈ 20,5 s). `reset()` et une analyse invalide vident mémoire et structure.

## 7. Direction artistique — `SmartDirector.advise()`

Entrées : décision de base, mesures, snapshot mémoire, section, confiance, personnalité,
configuration, décision précédente, Voice Anchor.

| Dimension | SMART Balanced | SMART Immersive |
|---|---|---|
| Philosophie | fidélité, naturel, discrétion | spectacle maîtrisé, ampleur |
| Profils énergiques/rythmés | MOTION_4D, CONCERT, SPATIAL_3D | ORBIT_8D, IMMERSIVE_360, MOTION_4D |
| Orchestral | CONCERT, IMMERSIVE_360, SPATIAL_3D | IMMERSIVE_360, CONCERT |
| Calme musical (hors voix) | profil de base | IMMERSIVE_360, AMBIENT, CONCERT, SPATIAL_3D (+0,04) |
| Intensité | ×0,94, plafond 0,82 ; climax +0,03 ≤ 0,85 ; calme ×0,90 | plancher 0,72, plafond 0,92 ; montée +0,08 ≤ 0,92 ; climax ≥ 0,85 +0,08 ≤ 0,95 |
| Clipping | ≤ 0,40 | ≤ 0,40 |
| Silence | 0,35 | 0,35 |
| Profondeur | 0,22–0,55 | 0,30–0,85 |
| Largeur | 0,18–0,45 | 0,26–0,75 |
| Diffusion | 0,10–0,32 | 0,16–0,65 |
| Ambiance (réverbération) | **0** (aucune couche) | 0,10–0,85 → couche REVERB, mix ≤ 8 % |
| Transition conseillée | 1 200 ms | 650 ms |
| Voice Anchor | largeur ×0,35, profondeur ×0,65, diffusion ×0,6 | idem + ambiance ×0,4 |
| Clipping / silence | cibles d'espace remises à 0 | idem |
| « Ne rien faire » | `intervene=false` si profil, contenu et section calmes sont stables et nouveauté < 0,16 et tendance < 2 dB | même règle, seuil de nouveauté 0,10 ; clipping et silence suspendent les nouvelles interventions |

Quand `intervene=false`, l'intensité est tirée à 40 % vers la valeur précédente pour éviter les
sauts. Chaque décision porte une explication en clair : personnalité, section estimée (si
confiance ≥ 0,25), élément dominant, mention « aucune nouvelle intervention ».

### Exécution par le moteur DSP

- `AutomationStack.smartPlan(..., envAmbience)` ajoute :
  - `smart_dynamic_env` : `SPATIAL_3D` (mix 0,35 × diffusion, max 0,30 ; width/depth/HRTF pilotés).
  - `smart_ambience` : `REVERB` (mix 0,08 × ambiance, max 0,08 ; room 0,62 ; damping 0,55 ;
    width 0,9 ; preDelay 30 ms), seulement si ambiance ≥ 0,08.
- `EngineHub` transmet `decision.environmentDepth/Width/Diffusion/Ambience` et inclut
  l'ambiance dans la signature de plan (recalcul réel).
- Ces couches respectent `freezeMotion` (Voice Anchor) et le plafond d'intensité.

## 8. Persistance et interface

- `SmartConfig.personality` (défaut `BALANCED`) est persisté par `Profiles.kt`
  (`smartToJson` / `decodeSmart`) ; une configuration enregistrée avant V0.8 (sans clé
  `personality`) se relit en `BALANCED`. Test : `V080ModeCatalogueTest.smartPersonalityIsParsedAndPersisted`.
- Pont HTML : action `smartPersonality` (`BALANCED` / `IMMERSIVE` via `PlasmaControl.personalityFor`) ;
  cartes #23/#24 dans la page Modes ; deux boutons dans le panneau Automatisation avec état
  (section estimée, élément, intervention ou non).
- Compose : l'écran SMART détaillé affiche la personnalité, des boutons de choix, la section
  estimée, l'élément dominant, la tendance (dB), la tension, la nouveauté et « aucune nouvelle
  intervention ».
- Aucune valeur n'est envoyée à un service distant.

## 9. Scénarios de test (`V080SmartDirectorTest`, 6 tests JVM)

Signaux synthétiques contrôlés, tick toutes les 50 ms de temps simulé :

1. **Climax dense 14 s** : Balanced vs Immersive → séquences reproductibles à l'identique,
   personnalités distinctes (intensité, largeur, profondeur, ambiance), plafonds 0,85 / 0,95
   respectés, Balanced sans ambiance, Immersive avec ambiance > 0,05.
2. **Nappe stable 24 s** : majorité de ticks tardifs `intervene=false`, profil stable, ≤ 1
   changement, mémoire prête + fenêtre moyenne remplie + durée ≥ 18 s.
3. **Scénario 30 s** couplet (0–8 s) → montée (8–16 s) → climax (16–24 s) → break (24–30 s) :
   climax et break estimés, ≥ 2 sections distinctes, ≤ 8 changements de section, confiance
   reportée, élément dominant, tension, tendance, historique de structure ordonné et borné.
4. **Même scénario en Immersive** : ≤ 6 changements de profil, durée minimale ≥ 5,9 s entre
   changements, espace ouvert en climax puis réduit en break ; **entrée écrêtée (1,4)** :
   avertissement de clipping, intensité ≤ 0,45, environnement fermé, nouvelles interventions
   suspendues.
5. **État neutre / reset** : section inconnue avant analyse, mémoire et structure vidées,
   personnalité configurée toujours rapportée, explication présente après analyse.
6. **Entrées extrêmes** (NaN, ±Infini, amplitudes ±2) : sortie finie, intensité et cibles dans
   leurs bornes, mémoire bornée.

## 10. Limites et non-vérifié

- Sections, élément dominant et voix sont des **heuristiques locales** ; aucune garantie de
  vérité musicale, pas de validation sur corpus réel ni d'écoute.
- Aucun modèle ML (YAMNet, LinkSeg, Demucs…) embarqué : voir
  [OPEN_SOURCE_RESEARCH_V080.md](OPEN_SOURCE_RESEARCH_V080.md).
- CPU, RAM, latence et thermie sur Pixel 6a : **non mesurés**.
- Les seuils (fenêtres, tensions, budgets d'intervention) sont fixés par conception et validés
  par tests synthétiques ; un réglage à l'oreille reste à faire (protocole :
  [LISTENING_PROTOCOL_V080.md](LISTENING_PROTOCOL_V080.md)).
- Les durées de transition conseillées (`transitionMs`) sont exposées dans la décision et la
  documentation ; le lissage réel des cibles reste celui par tick décrit ci-dessus.
