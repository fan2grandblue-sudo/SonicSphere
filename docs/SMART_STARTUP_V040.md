# SMART : démarrage, cycle de vie et réactivité V0.40

## 1. Résultats (`V040SmartStartupTest`, 3 tests, `startup_v040.csv`, `startup_midstream_v040.csv`)

| Style | Premier bloc actif | Blocs neutres avant utilisable | Fade démarrage | Wet | Latence | Gap |
|---|---|---|---|---|---|---|
| DIRECTOR | oui | 0 | 10 ms | 30 ms | 263 éch. = 5,479 ms | 0,000 ms |
| CINEMATIC | oui | 0 | 10 ms | 30 ms | 263 éch. = 5,479 ms | 0,000 ms |
| DREAMSCAPE | oui | 0 | 10 ms | 30 ms | 263 éch. = 5,479 ms | 0,000 ms |

**Mesuré** : démarrage immédiat conservé (premier bloc actif, 0 neutre, pas de silence) ; activation en
cours de lecture bloc 281 : `step_before = 0,0199`, `step_around = 0,0231`, `step_after = 0,0365`,
`volume_delta = 1,850 dB`, `gap = 0,021 ms`, latence 263 échantillons = 5,479 ms. Aucun clic ni coupure
mesurés sur le signal stationnaire. Le `volume_delta` de 1,85 dB est la différence de niveau avant/après
activation (fondu + wet), pas un saut instantané. **Non écouté, non testé sur AudioTrack réel.**

## 2. Cycle de vie vérifié

| État | Comportement V0.40 | Preuve / limite |
|---|---|---|
| Activation avant lecture | Directeur V0.40 actif dès le premier bloc utilisable, 0 bloc neutre, scène V0.40 au premier bloc, fade 10 ms | `smartPreActivatedUsesV040OnFirstBlockWithoutNeutralGapAllStyles` |
| Activation pendant lecture | Crossfade 30 ms, délai pipeline 263 éch., pas de clic mesuré | `v040ActivatedDuringPlaybackIsSmoothThenPauseResumeModeAndSourceChanges` |
| Désactivation pendant lecture | `stop()` efface la directive V0.40, fade de sortie, retour au neutre sans clic | même test + suite existante |
| Changement de mode | `setMode` commute DIRECTOR/CINEMATIC/DREAMSCAPE, la scène redémarre sans bloc neutre ; `spatialSystemV040.reset()` remet `accentUntilMs` et `lastPolarity` à 0 | test + `V040SpatialTest` reset accent |
| Changement de morceau | `clearSpatialScoreV035()` / `clearScore()` effacent score V0.40, indice et cue ; reset des gestes | `V040PreanalysisTest`, suite existante |
| Pause / reprise | Gel puis reprise des enveloppes/fades, pas de saut de gain brusque mesuré | test V0.40 ; pas d'AudioTrack réel |
| Seek | `seekResetV035()` appelle aussi `seekResetV040()` : les cues V0.40 périmés sont supprimés (source « none », hint non chargé) | `seekTrackChangeAndFallbackDropStaleV040AnticipationAndRespectTimelineCoherence` |
| Changement de source | Bascule capture externe ↔ locale ; perte de source : directive inactive ; retour : scène active immédiate (`active && !neutral`) | test V0.40 ; fallback temps réel conservé |
| Réinitialisation d'analyse | `clearScore()` remet raison « aucun score chargé », source de prélecture « none », score non chargé | `V040PreanalysisTest` |
| Cohérence UI / moteur | L'UI lit `spatialDirectiveV040` / `spatialTelemetryV040` du même système V0.40 via `EngineHub` | revue de code ; **UI non vue / non testée sur appareil** |

## 3. Ce qui change depuis V0.39

- Chemin de démarrage et latence **inchangés** (263 éch. = 5,479 ms, fades 10/30 ms).
- `SmartSpatialSystemV040` devient le système actif (`enableSpatialV040 = true` dans `EngineHub`,
  `enableSpatialV039 = false` et tous les anciens flags à `false`) ; un seul système pilote la scène.
- `SmartEngine.kt` : hooks `loadSpatialScoreV035` / `loadTimelineV035` / `clearSpatialScoreV035` /
  `seekResetV035` / reset étendus à V0.40.
- `EngineHub.kt` : télémétrie, lookahead et diagnostic poussés sur V0.40 ; `EngineCore` reçoit
  `setMusicSpatialV040` et le rendu V0.40 est prioritaire.
- `SmartSpatialDirectorV040.reset()` efface `accentUntilMs` (acquis V0.39) **et** `lastPolarity`
  (nouvel état d'alternance DREAMSCAPE), pour qu'un seek/changement de piste ne conserve ni accent
  périmé ni polarité d'expansion périmée.
- `accentUntilMs` / `clearScore()` / transitions de mode : testés par `V040SpatialTest` (reset) et
  `V040SmartStartupTest` ; aucune différence de comportement de démarrage observée.

## 4. Limites

- **JVM uniquement** : pas de vrai `AudioTrack`, pas de route Bluetooth/casque, pas de cycle de vie
  Android réel (arrière-plan, appel, écran verrouillé), pas de seek d'application réelle.
- Le test de non-clic midstream utilise un signal stationnaire ; un transitoire musical réel peut
  différer. **Aucune écoute.**
- L'interface n'a pas été ouverte ni capturée : correspondance UI/moteur vérifiée dans le code et
  les tests d'état, pas visuellement.

## Fichiers

`SmartEngine.kt`, `EngineHub.kt`, `EngineCore.kt`, `SmartSpatialDirectorV040.kt`,
`SmartSpatialSystemV040`, `V040SmartStartupTest.kt`, `startup_v040.csv`, `startup_midstream_v040.csv`.
