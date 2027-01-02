# SMART : démarrage, cycle de vie et réactivité V0.39

## 1. Résultats (`V039SmartStartupTest`, 3 tests, `startup_v039.csv`, `startup_midstream_v039.csv`)

| Style | Premier bloc actif | Blocs neutres avant utilisable | Fade démarrage | Wet | Latence | Gap |
|---|---|---|---|---|---|---|
| DIRECTOR | oui | 0 | 10 ms | 30 ms | 263 éch. = 5,479 ms | 0,000 ms |
| CINEMATIC | oui | 0 | 10 ms | 30 ms | 263 éch. = 5,479 ms | 0,000 ms |
| DREAMSCAPE | oui | 0 | 10 ms | 30 ms | 263 éch. = 5,479 ms | 0,000 ms |

Variation d'activation au démarrage : fondu 10/30 ms, 0 bloc neutre, pas de silence (héritage V0.38
conservé). Activation en cours de lecture (bloc 281) : `step_before = 0,0199`, `step_around = 0,0231`,
`step_after = 0,0365`, `volume_delta = 1,850 dB`, `gap = 0,021 ms` ; pas de clic ni de coupure mesurés
sur le signal stationnaire. Le `volume_delta` de 1,85 dB est la différence de niveau avant/après
activation (fondu + wet), pas un saut instantané ; non écouté.

## 2. Cycle de vie vérifié

| État | Comportement V0.39 | Preuve / limite |
|---|---|---|
| Activation avant lecture | Directeur actif dès le premier bloc utilisable, 0 bloc neutre, scène V0.39 au premier bloc, fade 10 ms | `smartPreActivatedUsesV039OnFirstBlockWithoutNeutralGapAllStyles` |
| Activation pendant lecture | Crossfade 30 ms, délai pipeline 263 éch., pas de clic mesuré | `v039ActivatedDuringPlaybackIsSmoothThenPauseResumeModeAndSourceChanges` |
| Désactivation pendant lecture | `stop()` efface la directive V0.39, fade de sortie, retour au neutre sans clic | même test + suite existante |
| Changement de mode | `setMode` commute DIRECTOR/CINEMATIC/DREAMSCAPE, la scène redémarre sans bloc neutre ; `spatialSystemV039.reset()` remet aussi `accentUntilMs` à 0 | test + `V039SpatialTest` reset accent |
| Changement de morceau | `clearSpatialScoreV035()` / `clearScore()` effacent score V0.39, indice et cue ; reset des gestes | `V039PreanalysisTest`, suite existante |
| Pause / reprise | Gel puis reprise des enveloppes/fades, pas de saut de gain brusque mesuré | test V0.39 (pause/resume) ; pas d'AudioTrack réel |
| Seek | `seekResetV035()` appelle aussi `seekResetV039()` : les cues V0.39 périmés sont supprimés (source « none », hint non chargé) | `seekTrackChangeAndFallbackDropStaleV039AnticipationAndRespectTimelineCoherence` |
| Changement de source | Bascule capture externe ↔ locale ; perte de source : directive inactive ; retour : scène active immédiate (`active && !neutral`) | test V0.39 ; fallback temps réel conservé |
| Réinitialisation d'analyse | `clearScore()` remet raison « aucun score chargé », source de prélecture « none », score non chargé | `V039PreanalysisTest` |
| Cohérence UI / moteur | L'UI lit `spatialDirectiveV039` / `spatialTelemetryV039` du même système V0.39 ; états `active`, `neutral`, source de prélecture proviennent du moteur | revue de code `EngineHub` ; **UI non vue / non testée sur appareil** |

## 3. Ce qui change depuis V0.38

- Aucun changement du chemin de démarrage ni de la latence (5,479 ms) : le démarrage immédiat V0.38
  est conservé à l'identique.
- `SmartSpatialSystemV039` est le système actif (`enableSpatialV039 = true` dans `EngineHub`, tous les
  anciens flags `enableSpatialVxxx` désactivés) ; un seul système pilote la scène.
- `seekResetV035()` et `clearSpatialScoreV035()` pilotent le système V0.39 (pas de stale cue).
- Correction D5 : `accentUntilMs` remis à 0 lors des resets/redémarrages (V0.38 pouvait garder
  l'échelle d'accent jusqu'à 5 s après un seek/changement de piste).
- Télémétrie : `spatialTelemetryV039` alimentée par la scène V0.39 à chaque bloc ; `lookaheadStreamV039`
  pointe le flux V0.35 commun.

## 4. Limites

- Tests d'état JVM uniquement : pas de vrai `AudioTrack`, pas de route audio Bluetooth/casque, pas de
  cycle de vie Android réel (arrière-plan, appel, verrou d'écran), pas de seek d'application réelle.
- Le test de non-clic midstream utilise un signal stationnaire ; un transitoire musical réel peut
  différer. Aucune écoute.
- L'interface n'a pas été ouverte ni capturée : la correspondance UI/moteur est vérifiée dans le code
  et les tests d'état, pas visuellement.

## Fichiers

`SmartEngine.kt`, `EngineHub.kt`, `EngineCore.kt`, `SmartSpatialDirectorV039.kt`,
`SmartSpatialSystemV039`, `V039SmartStartupTest.kt`, `startup_v039.csv`, `startup_midstream_v039.csv`.
