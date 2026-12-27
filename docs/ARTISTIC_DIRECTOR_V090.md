# Architecture ArtisticDirector — Sonic Sphere v0.9.0-alpha01

**Date :** 27 décembre 2026 · Fichier : `app/src/main/java/com/sonicsphere/core/smart/ArtisticDirector.kt`
· Tests : `app/src/test/java/com/sonicsphere/core/smart/V090ArtisticDirectorTest.kt` (14 tests)

## 1. Principe : quatre niveaux

| Niveau | Rôle | Implémentation v0.9 | Statut |
|---|---|---|---|
| A — Analyse audio continue | Mesures du signal réutilisées | `SignalAnalyzer`, `MusicMemory`, `SmartEngine` (v0.8, inchangés dans leur cœur) : spectre, dynamique, percussivité, onset rate, tempo, corrélation, side/mid, rolloff, flatness, énergie | TESTÉ JVM (existant), non validé à l'écoute |
| B — Compréhension musicale | Hypothèses probabilistes d'atmosphère | `MusicalUnderstandingEngine.estimate` (DSP, **aucun ML**) | TESTÉ JVM |
| C — Directeur artistique | Intention sonore → combinaisons d'effets adaptatives | `ArtisticDirector.compose` + `buildLayers` | TESTÉ JVM |
| D — Exécution DSP | Rendu temps réel, lissage, sécurité | `EngineCore` existant + `ArtisticState.step` | TESTÉ JVM |

Le niveau B ne calcule pas de nouvelles mesures : il consomme `SmartMetrics` + contexte mémoire
(`MusicMemory.trajectory`, section estimée, élément dominant, énergie vocale, `voiceAnchor`).

## 2. Niveau B — compréhension probabiliste honnête

- **Sept atmosphères** : `CONTEMPLATIVE`, `AERIAL`, `INTENSE`, `INTIMATE`, `PLAYFUL`, `EXPANSIVE`,
  `WARM` (libellés français : Contemplative, Aérienne, Intense, Intime, Ludique / dansante,
  Ample / expansive, Chaleureuse).
- Chaque atmosphère reçoit un score logit à partir d'indices mesurés (énergie, dynamique,
  basses/rolloff, percussivité, tempo, side/mid, brillance, `voiceRatio`, tension, nouveauté,
  entropie…).
- Probabilités = softmax adouci : `exp(1.8 × (logit − max))` normalisé, puis mélange
  `0.30 × uniforme + 0.70 × softmax` (plancher d'incertitude), plafond max ≤ 0,743.
- **Confiance** = `probabilité du top × evidence` ; `evidence` combine la validité, le nombre de
  mesures fiables et la qualité du signal ; plafond `MAX_CONFIDENCE = 0.78`.
- **Incertitude** = entropie normalisée de la distribution (0 = certain, 1 = uniforme).
- Sortie : `MusicalUnderstanding` (hypothèses triées, `top`, `confidence`, `uncertainty`,
  `evidence`, `valid`, `summary`). Les émotions ne sont **jamais** présentées comme des vérités :
  l'UI affiche « Hypothèses » avec des pourcentages, la confiance et l'incertitude.
- Analyse invalide (`!valid`, `NaN`) → `valid = false`, aucune nouvelle hypothèse.

### Point d'extension IA

`interface AiMusicModel` (entrée : `SmartMetrics` + contexte ; sortie optionnelle : probabilités
d'atmosphère) est défini mais **désactivé** : aucun modèle n'est fourni (`aiModel = null` dans
`MusicalUnderstanding`), donc `aiAvailable = false` partout. La sortie porte
`ESTIMATOR_LABEL = "Analyse DSP probabiliste locale (aucun modèle ML embarqué)"`. Aucun modèle,
aucun runtime d'inférence, aucune dépendance. L'UI indique explicitement que l'IA est absente.
Voir [AI_RESEARCH_V090.md](AI_RESEARCH_V090.md).

## 3. Niveau C — intention artistique (`ArtisticIntent`)

Champs de cible (tous normalisés 0..1, sauf dB/Hz) :

`depth`, `width`, `proximity`, `diffusion`, `ambience`, `envelopment`, `relief`, `textureAir`,
`textureWarmth`, `dynamics`, `motion`, `motionSpeedHz`, plus `atmosphere`, `probability`,
`confidence`, `uncertainty`, `hypotheses`, `voiceAnchor`, `active`, `held`, `reason`.

**Décision d'intervention** (`active = true` seulement si) :

- l'analyse est valide et `evidence` suffisante ;
- la confiance atteint le seuil (0,30 en Immersive, 0,36 en Balanced) — en dessous, le directeur écrit
  « compréhension trop incertaine : le directeur ne modifie rien » ;
- `intervene` du SMART Director est vrai (sinon « aucune nouvelle intervention justifiée :
  intention maintenue ») — c'est le « savoir ne rien faire » ;
- pas de silence (`energyDb` suffisante) et pas de clipping ;
- les cibles dépassent réellement la zone morte (sinon rien à ajouter).

**Modulation par atmosphère** : chaque atmosphère pousse un sous-ensemble de cibles (ex. Intime :
proximité ↑, largeur/diffusion ↓ ; Ample : profondeur, largeur, enveloppement ↑ ; Aérienne :
air, diffusion, mouvement lent ↑ ; Contemplative : profondeur, réverbération douce ↑ ; Intense :
largeur, relief, dynamique ↑ sans agressivité ; Chaleureuse : warmth ↑, air ↓ ; Ludique :
mouvement et relief modérés). Les cibles sont pondérées par la confiance et la probabilité.

**Garde-fous dans `compose`** :

- **Voix (`voiceAnchor`)** : réduit largeur, ambiance, enveloppement et mouvement ; augmente la
  proximité ; la présence vocale est plafonnée (`MAX_VOICE_PRESENCE_DB = 2.4 dB`).
- **Clipping** : cibles × 0,30, mouvement = 0, aucune nouvelle intervention.
- **Silence** : cibles = 0 (aucun effet).
- **Balanced** : multiplicateur global × 0,42, **aucun mouvement** ; seule une petite part
  spatiale et une réverbération minime sont possibles (voir [SMART_IMMERSIVE_V090.md](SMART_IMMERSIVE_V090.md)).
- **Immersive** : cibles complètes sous les plafonds ci-dessous.

## 4. Couches DSP construites (`buildLayers`)

Le directeur **construit une combinaison** de couches à partir de l'intention ; ce n'est pas un
preset.

| Couche | Type d'effet |
|---|---|
| `art_space` | `SPATIAL_3D` |
| `art_envelop` | `IMMERSIVE` |
| `art_ambience` | `REVERB` |
| `art_relief` | `HAAS_SPACE` (relief doux) |
| `art_motion` | `ORBIT_4D` |
| `art_proximity` | `CROSSFEED` |
| `art_voice` | `VOCAL_CLARITY` |
| `art_air` | `TREBLE_DETAIL` |
| `art_warmth` | `BASS_ENHANCE` |

Plafonds de sécurité (constantes `ArtisticDirector`) :

| Paramètre | Plafond |
|---|---|
| Somme des mixes spatiaux | ≤ 0,85 |
| `SPATIAL_3D` (art_space / proximity) | ≤ 0,46 |
| `IMMERSIVE` (enveloppement) | ≤ 0,32 |
| `REVERB` (ambiance) | ≤ 0,10 |
| `ORBIT_4D` (mouvement) | ≤ 0,18 |
| Vitesse de mouvement | ≤ 0,10 Hz |
| Présence vocale (`art_voice`) | ≤ 2,4 dB |
| Air (`art_air`) | ≤ 3 dB |
| Chaleur (`art_warmth`) | ≤ 3 dB, seulement si `lowRatio < 0,32` |

Interdits dans les piles artistiques (`FORBIDDEN_IN_ART` dans les tests) : `COMPRESSOR`,
`LOUDNESS_BALANCE`, `NIGHT_MODE`, `LIMITER`, `STEREO_WIDENING`, `ADAPTIVE`, `ADAPTIVE_BASS`,
`CUSTOM_EQ`, `ORBIT_8D`, `LAYER_16D`. Aucune couche ne modifie le gain master.

## 5. Niveau D — lissage, hystérésis, repli (`ArtisticState`)

- **Lissage** : vitesse 0,12/s en Immersive, 0,05/s en Balanced, bornée par `dt ≤ 0,25 s` ;
  zone morte 0,003 ; jamais de saut.
- **Hystérésis par couche** (latch on/off) : une couche s'active au-dessus d'un seuil et ne
  s'éteint qu'en dessous d'un seuil plus bas, ce qui évite le scintillement.
- **Limitation de vitesse** : la variation par seconde est plafonnée ; les transitions restent
  continues (test `smoothingIsSlowContinuousAndHysteretic`).
- **Analyse invalide** : `hold()` — la configuration précédente est conservée (`held = true`),
  aucune cible n'est inventée (test `invalidAnalysisFallsBackToPreviousConfiguration`).
- **Non-intervention** : les cibles sont maintenues à `prev × 0,985` (elles ne poursuivent pas les
  cibles brutes) ; le directeur ne change rien.
- **Silence** : cibles relâchées vers 0.
- **Clipping** : cibles brutes × 0,35, mouvement forcé à 0, aucune nouvelle couche.
- **Entrées dégénérées / NaN** : traitées comme invalides (test `robustToDegenerateInputsAndNaNs`).
- **Thread audio** : `step()` est une fonction pure et bornée (pas d'allocation, pas d'appel
  bloquant, pas d'inférence) ; elle n'attend jamais de modèle.

## 6. Intégration au moteur

- `SmartEngine.decorate(decision, metrics, …)` copie `ArtisticIntent` dans
  `SmartDecision.artistic` ; branche invalide → `ArtisticState.hold()` ; `reset()` réinitialise
  l'état.
- `AutomationStack.artisticPlan(layers, label, freezeMotion, bypass, bassDb, clarity, space,
  decisionIntensity, masterIntensity)` : applique les couches rapides (Bass/Clarity/Space),
  gèle le mouvement sur pause/silence, respecte A/B (`bypass`) et met à l'échelle par l'intensité.
- `EngineHub`, branche SMART :
  - **IMMERSIVE** : `artisticPlan(art.layers, "SMART Immersive · <atmosphère>")` ;
  - **BALANCED** : `smartPlan` v0.8 conservé (discret, sans mouvement) ;
  - `artisticSignature` (quantifiée) entre dans l'état et la signature de plan pour éviter les
    recompilations inutiles.
- **SMART reste désactivable** : hors SMART (ou dans les modes statiques, MIX, AES), le moteur
  n'utilise pas `ArtisticDirector`. Le traitement audio ne dépend jamais de l'IA.

## 7. Interface et télémétrie

- `SmartScreen` : carte « Direction artistique » avec hypothèses (%), confiance, incertitude,
  état intervention / veille / maintien, cibles, couches, mention « IA absente ».
- `PlasmaScreen` (JSON état) : `smartAtmosphere`, `smartAtmosphereConfidence`, `smartUncertainty`,
  `smartArtisticActive`, `smartArtisticHeld`, `smartArtisticLayers`, `smartArtisticReason`,
  `smartAiAvailable`, `smartEstimator` ; `bridge.js` affiche ces informations.

## 8. Tests et limites

14 tests JVM couvrent : bornes probabilistes, suivi des signaux musicaux, combinaisons non-preset
et plafonnées, protection de la voix, clipping, Balanced discret et distinct, non-intervention,
lissage/hystérésis, repli sur analyse invalide, entrées dégénérées, intégration SmartEngine,
plan d'automatisation, audit DSP des piles artistiques (deux canaux audibles, pas de perte de
canal, crêtes sous le limiteur, sortie bornée) et commutation de plans sans discontinuité.

**Non vérifiés** : écoute réelle, pertinence artistique perçue, comportement sur vrai Pixel 6a.
Une hypothèse probabiliste n'est pas une vérité émotionnelle : la validation finale appartient à
l'écoute ([LISTENING_PROTOCOL_V090.md](LISTENING_PROTOCOL_V090.md)).
