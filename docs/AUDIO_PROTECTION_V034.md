# Protection audio V0.34 — voix, basses, protecteur

## Héritage V0.33 conservé tel quel

`ProtectionCoordinatorV034` **enveloppe** les gardiens V0.33 sans les modifier :
`AudioQualityGuardianV033` (gardien technique, seul autorisé à réduire/neutraliser),
`SaturationGuardV033` (limiteur de crête wet), `VoiceFirstProtectionV033` (voix d'abord) et leur
coordination à droits disjoints (`ProtectionCoordinatorV033`). Ils travaillent sur la vue `base`
de `StageTelemetryV034` : toutes les mesures V0.33 restent disponibles et comparables.

## Ajouts V0.34

### 1. Voix : garde lente de mouvement + protections inchangées

- `voiceMoveSlow` (dans `MusicSpatialStageV034`) : quand la voix est présente (`voiceSafe`),
  l'azimut de la couche médiane est réduit d'au plus **18 %** avec une constante de temps lente
  de **0,45 s** (`VOICE_MOTION_TAU_S`, `VOICE_MOTION_MAX_REDUCTION`). La voix garde donc un
  mouvement spatial (la mission refuse la suppression totale), mais son déplacement est lissé et
  borné pour limiter les variations rapides. Exposé par `voiceMotionScale` (1 = mouvement plein,
  0,82 = réduction maximale) ; testé dans `V034StageTest` (≥ 0,80).
- `midWetScale` reste statique à 1 (comme V0.33) : pas de ducking dynamique du wet voix.
- **Gain du cœur dry lissé** (`DRY_GAIN_TAU_S = 3,0 s`) : le gain dry `sqrt(1 − wetEff + 0,10)` suit
  désormais une énergie wet lissée sur 3 s au lieu de la valeur instantanée du mix orbit/wide/air.
  Un geste n'imprime donc plus de pompage de niveau à la voix et aux basses du cœur dry ; les
  couches wet, elles, conservent leur niveau instantané.
- Les trims wet voix/aigu ne descendent jamais sous 0,9999 (vérifié par les tests A/B).
- Le cœur dry (voix + basses) conserve son image et son gain (plancher 0,83).

### 2. Basses

- Inchangées : hors scène spatiale, 0 dB ; apprivoiseur de transitoires uniquement
  (`BASS_TAMER_CEIL 0,88`, `FLOOR 0,84`, `CREST 2,40`), relâche 20 ms. Les tests A/B vérifient
  `delta_sub` et `delta_bass_60_180` ≥ V0.30 − 0,02 dB et un engagement < 15 % des blocs.
- Le limiteur d'engine et le limiteur de repos V0.33 (look-ahead 64 échantillons, plafond 0,92,
  porte de crête 1,65, relâche 120 ms) restent actifs.

### 3. Protecteur : moins d'interventions inutiles

- Les rampes de niveau sont **ralenties** par rapport à V0.33 (RMS τ 0,8 → 1,4 s ; delta τ 0,4
  → 0,8 s ; makeup τ 1,2 → 1,8 s et 1,5 → 2,0 s) pour réduire le pompage sur les matériaux
  compressés.
- Le garde de tête (`wet guard`) est conservé : niveaux `WET_LEVELS {1, 0.85, 0.72, 0.62, 0.55}`,
  seul le wet texture peut être réduit (voix/aigu protégés).
- Le servo de balance final (`StereoBalanceV034`) est un simple gain par bande, puissance
  neutre, pente ≤ 0,60 dB/s, borné ±2,4 dB : il n'ajoute pas de non-linéarité (THD/IMD mesurés
  dans `distortion_v034.csv`).
- **Préparation à l'avance** : `ProtectionCoordinatorV034` signale `predictiveWatch` quand une
  cue fiable (DROP/BUILD/DENSE/HIGH_ENERGY, confiance ≥ 0,5) approche. Aucune réduction
  spéculative n'est appliquée à l'audio : le directeur borne seulement ses offsets. C'est un
  choix délibéré (pas de ducking préventif non mesurable).

## Résultats mesurés (JVM, 16 matériaux × 3 modes)

Voir `docs/AB_COMPARISONS_V034.md`, `docs/measurements/v034/ab_v034.csv` et
`docs/measurements/v034/distortion_v034.csv`. Points de contrôle du test A/B :
voix p05 ≥ V0.33 − 0,10 dB et ≥ V0.30 + 0,10 dB ; pas vocal max ≤ V0.33 + 0,25 dB et ≤ V0.30 +
0,55 dB ; wet voix/aigu ≥ 0,99 ; GR moyen/max ≤ V0.30 ; pas de clipping dur ; crête pré-limiteur
et true-peak estimé bornés. Les chiffres exacts et les écarts éventuels sont reportés sans
masquage dans `AB_COMPARISONS_V034.md`.

## Limites

- Aucune écoute humaine : les protections sont validées par mesures (niveau voix, pas, GR, THD,
  IMD, crête, balance) et par les invariants de rendu, pas par une écoute sur Pixel 6a.
- `voiceMoveSlow` repose sur la détection de voix par bandes (pas de séparation de sources) : il
  peut ralentir le mouvement d'un instrument médian lors d'un passage sans voix.
- Le protecteur peut encore réduire le wet sur les signaux très compressés (borné par le
  plancher 0,55) ; le compromis GR/distorsion est mesuré mais non validé à l'oreille.
