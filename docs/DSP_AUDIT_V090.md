# Audit du moteur DSP — Sonic Sphere v0.9.0-alpha01

**Date :** 27 décembre 2026 · Base : `v0.8.0-alpha01` (`688adfc`)

## 1. Périmètre

Vérifier que l'arrivée de l'ArtisticDirector ne dégrade pas le moteur existant : séparation
gauche/droite, aucun canal ne disparaît, cohérence stéréo, stabilité du niveau de sortie,
protection contre les pics, transitions entre effets, artefacts, latence, stabilité lors des
changements de mode, comportement en cas de perte du flux entrant, absence de conflit entre
composants qui modifient les mêmes paramètres.

**Statut global :** revue de code + tests JVM. **Aucune mesure sur appareil, aucune écoute réelle.**

## 2. Revue de code

| Point audité | Constat | Statut |
|---|---|---|
| Un seul plan DSP par bloc | Le thread audio compile un seul `EngineParams` à partir du plan d'automatisation (`AutomationStack`) ou du mode statique ; MIX et SMART sont exclusifs ; les couches rapides (Bass/Clarity/Space) sont ajoutées une fois par `withQuickLayers` | CODE |
| SMART Immersive vs Balanced | En Immersive, `artisticPlan` remplace `smartPlan` (pas de double pilotage) ; en Balanced, `smartPlan` v0.8 est conservé | CODE |
| Couches contradictoires | `ArtisticDirector.buildLayers` n'émet ni `COMPRESSOR`, ni `LOUDNESS_BALANCE`, ni `NIGHT_MODE`, ni `LIMITER`, ni `STEREO_WIDENING`, ni `ADAPTIVE`, ni `ADAPTIVE_BASS`, ni `CUSTOM_EQ`, ni `ORBIT_8D`, ni `LAYER_16D` ; un seul `art_space` est émis selon le chemin ; plafonds de mix par type | CODE + TEST JVM |
| Limiteur et crêtes | Le limiteur reste en sortie du moteur (plafond 0,97) ; les piles artistiques testées restent sous 0,9702 même avec `masterIntensity = 1,3` et une entrée à 0,5 | TEST JVM |
| Changement de plan | A/B (`bypass`) et fondu court du moteur conservés ; `artisticPlan` respecte `bypass` ; la commutation entre deux plans artistiques testée ne produit ni pic ni effondrement | CODE + TEST JVM |
| Silence / pause | `freezeMotion` gèle le mouvement ; le SMART Director gèle le mouvement et abaisse l'intensité ; le directeur relâche ses cibles à 0 | CODE + TEST JVM |
| Perte du flux entrant | Capture : arrêt de projection/`AudioRecord` → arrêt propre de la lecture (pas de démo) ; musique : `PlaybackErrorPolicy` v0.5 conservé ; analyse invalide → `hold()` conserve la configuration précédente | CODE + TEST JVM |
| Changement de mode | La sélection de mode ne touche pas l'automation (`SpatialSelection`, v0.7.1, conservé) ; les tests V074/V071/V080 existants passent (415 tests, 0 échec) | TEST JVM |
| Thread audio | `ArtisticState.step` est borné (pas d'allocation, pas d'appel bloquant, pas d'IA) ; l'analyse reste dans le SMART Director | CODE |

## 3. Tests JVM d'audit DSP (nouveaux, `V090ArtisticDirectorTest`)

- **`dspAuditArtisticStacksStaySafeStereoStableAndBounded`** : pile Immersive riche rendue par
  `EngineCore` (48 kHz, 256 trames) sur quatre entrées : dual-mono 440 Hz, stéréo 220/330 Hz,
  basses 70/110 Hz, voix 900 Hz, avec master 1,3. Vérifie : pic ≤ 0,9702, canal gauche et droit
  audibles (RMS > 0,01), sortie finie, écart L/R < 12 dB, centre non supprimé sur mono (side
  < 1,20 × RMS), gain de sortie borné (0,35× à 2,2× l'entrée).
- **`dspAuditModeSwitchBetweenArtisticPlansIsClickFreeAndBounded`** : 160 blocs, commutation
  plan riche → plan intime/voix → plan riche. Vérifie : sortie finie, pic ≤ 0,9702, delta
  échantillon max < 1,2 (pas de discontinuité), RMS de bloc jamais < 0,005 (pas d'effondrement),
  couches conformes aux plafonds.
- **`clippingReducesInterventionAndNeverAggravates`** : sous clipping, cibles × 0,35, mouvement 0,
  aucune nouvelle couche, sortie bornée.
- **`voiceAnchorProtectsVoiceAndSuspendsMotion`** : Voice Anchor réduit largeur/ambiance/
  enveloppement/mouvement, augmente la proximité, présence vocale ≤ 2,4 dB.
- **`balancedIsSubtleFaithfulAndClearlyDistinctFromImmersive`** : Balanced × 0,42, sans mouvement,
  SPATIAL_3D ≤ 0,12, REVERB ≤ 0,03, pas d'enveloppement ; Immersive clairement plus large.
- **`smoothingIsSlowContinuousAndHysteretic`** : vitesse 0,12/s Immersive, 0,05/s Balanced,
  aucun saut, hystérésis par couche.
- **`robustToDegenerateInputsAndNaNs`** : entrées NaN/dégénérées → analyse invalide, aucune
  propagation de NaN dans les couches.

Tests existants conservés et verts : `V080DspSignalTest` (11), `DspValidationTest`,
`SpatialValidationTest`, `V074RegressionTest`, `RealMusicDspTest`, `V0731StabilizationTest`
(adapté à `DSP_SILENT`), etc.

## 4. Limites et réserves

- **Latence** : non mesurée en v0.9. Les mesures JVM v0.8 (bypass 0, non-bypass < 5 ms) n'ont pas
  été refaites ; la latence réelle sur Pixel 6a (AudioRecord + tampon + DSP + AudioTrack) reste
  inconnue.
- **Qualité perçue** : les tests numériques ne démontrent ni naturel, ni absence de fatigue
  auditive, ni absence d'artefacts de réverbération/Haas à l'oreille. C'est l'objet du protocole
  d'écoute [LISTENING_PROTOCOL_V090.md](LISTENING_PROTOCOL_V090.md), **non exécuté**.
- **Haut-parleurs, casque, Bluetooth** : aucun test de routage réel.
- **Charge CPU/mémoire/thermique** sur Pixel 6a : non mesurée.
