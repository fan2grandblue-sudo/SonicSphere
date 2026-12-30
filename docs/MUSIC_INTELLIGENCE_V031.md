# Intelligence musicale, adaptation et Spatial Score (v0.31)

## 1. Ce qui est conservé de V030

`MusicAnalysisEngineV030` (fichier V030 non modifié) reste le moteur d'analyse utilisé par `SmartSpatialSystemV031`. Il fournit à chaque tick 64 ms :

- **14 sections** : INTRO, VERSE, PRECHORUS, BUILD, CHORUS, BREAK, DROP, CLIMAX, BRIDGE, INSTRUMENTAL, OUTRO, TRANSITION, SILENCE, UNKNOWN (abstention si probabilité < 0,24 ou marge < 0,02 ; hystérésis) ;
- **10 transitions** : VOICE_IN, DROP, BREAK, RELEASE, BUILD_UP, CLIMAX_ENTRY, LAYER_CHANGE, RHYTHM_CHANGE, STYLE_CHANGE, NONE ;
- **11 émotions** avec confiance et **8 instruments** avec fiabilité honnête (synthés/cordes/guitares/pianos explicitement indéterminés) ;
- mémoire 20 s, anticipation de drop, tempo estimé.

Sur le banc V031, `usable` (état musical exploitable, hors UNKNOWN/SILENCE) est de **99 %** des ticks en moyenne sur les 9 matériaux.

La séparation des responsabilités est inchangée :

| Couche | Rôle |
|---|---|
| **Music Intelligence** (`MusicAnalysisEngineV030`) | Propose une lecture : section, transition, émotion, instrumentation, anticipation. Ne décide d'aucun gain. |
| **Music Knowledge** | Connaissances externes facultatives, hors ligne uniquement, jamais utilisées comme règle DSP. |
| **Artistic Director** (`SmartSpatialDirectorV031`) | Choisit le geste, l'intensité, la profondeur et la politique de reverb selon le mode et l'état musical. |
| **Spatial Engine** (`MusicSpatialStageV031`) | Exécute sous contraintes de protection audio (voix > basses > reste > wet) et de saturation. |

## 2. Adaptation musicale renforcée en V031

Le directeur V031 mappe les sections et transitions vers des gestes **propres à chaque mode** :

| Événement musical | DIRECTOR | CINEMATIC | DREAMSCAPE |
|---|---|---|---|
| INTRO | ARC | ARC | ARC |
| CHORUS | ARC | DISPERSION | ORBIT_FULL ou ELLIPSE |
| DROP | SWEEP_LR/RL | ALTERNATE | SPIRAL_UP |
| CLIMAX | ARC | ALTERNATE | FIGURE8 |
| BREAK | HOLD | GATHER | DEPTH |
| BUILD / PRECHORUS | ARC | GATHER | DEPTH |
| BRIDGE | HOLD | CONVERGE | SPIRAL |
| INSTRUMENTAL | ORBIT_CW | FIGURE8 | FIGURE8 ou ELLIPSE |
| TRANSITION | ARC | ORIENTATION | SPIRAL_UP |
| OUTRO | DEPTH | DEPTH | DEPTH |

- **Une montée ouvre l'espace** : `BUILD/PRECHORUS` → GATHER (CINE), DEPTH (DREAM) ; le directeur module `baseOrbit`, `baseDist`, `baseSide` selon `buildLike`, `chorusLike`, `dropLike`, `climaxLike`, `breakLike`, `bridgeLike`.
- **Un refrain étend** : `chorusLike` augmente orbite, largeur, distance et side (CINE/DREAM), politique reverb plus profonde.
- **Une transition déclenche un déplacement marqué** : priorité `TRANSITION`/`DROP` avec cooldown réduit (1,4 s), geste dédié.
- **Un passage instrumental autorise une trajectoire complexe** : FIGURE8/ELLIPSE/ORBIT_FULL en CINE/DREAM, ORBIT_CW en DIRECTOR.
- **Voix principale stable** : `voiceProtect` (ancre voix ou présence > 0,42) réduit les mix orbite/largeur, l'azimut corps (×0,45), tempère les gestes (`voiceMoveScale` 0,88 DIRECTOR, 0,82 CINE/DREAM) et active la protection conservatrice `VoiceFirstProtectionV031`.
- **Incertitude maintenue** : la section reste UNKNOWN en cas de doute ; le score n'est utilisé que comme indice non contraignant.

Changements de comportement mesurés sur `structured_track` 8 s : 7 changements de geste en V031 (DIRECTOR et CINE) contre 4 et 5 en V030 ; 6 en DREAM contre 4. Sur l'ensemble des 9 items : 4,89 / 6,22 / 6,00 (V031) contre 4,56 / 5,78 / 4,67 (V030).

## 3. Spatial Score SSSCORE2 : intégration réelle, périmètre honnête

- Format inchangé : `SSSCORE 2`, checksum FNV-1a 64, import v1, `SpatialScoreAnalyzerV030.analyzeWav/analyzeOffline`, `WavStreamV030`, suivi pause/seek/dérive/fallback temps réel.
- **Branché** : `EngineHub` charge le score du morceau et l'injecte via `smart.loadSpatialScoreV031(pendingScore, trackId)` ; `EngineCore` reçoit les directives V031. `SmartSpatialSystemV031` (copie adaptée du système V030) transmet le `ScoreHintV030` au directeur.
- **Influence prouvée** par `V031AbComparisonTest.spatialScorePreanalysisInfluencesV031Staging` : la course avec score pré-analysé produit des sections exploitables et une scène différente (gestes et/ou échantillons) de la course sans score ; crête ≤ 0,970, 0 écrêtage.
- **Nouveaux gestes mappés** : `mapScoreGesture` reconnaît aussi `ORBIT_FULL`, `ELLIPSE`, `SPIRAL_UP`, `SPIRAL_DOWN`, `FRONT_BACK` (repli vers gestes V030 en DIRECTOR).
- **Ce qui n'est pas fait en V031** : l'analyseur `SpatialScoreAnalyzerV030` n'a **pas** été étendu pour émettre de nouvelles catégories d'événements (zones de protection vocale, zones d'adaptation des basses, intensité spatiale planifiée, mouvements prévus détaillés). Le format SSSCORE2 existant porte déjà sections, transitions, gestes, événements et anticipation de drop, et cela suffit à influencer la scène ; les champs plus riches demandés par la mission restent **non implémentés** et sont listés dans [LIMITS_V031.md](LIMITS_V031.md).
- **Sources externes (YouTube, Musicolet)** : pas de pré-analyse complète, fonctionnement **temps réel uniquement** conservé ; aucune permission Internet ajoutée (garantie hors ligne maintenue).
- **Latence** : la pré-analyse est hors ligne/en arrière-plan sur le fichier WAV ; elle n'ajoute aucune latence au flux audio temps réel. Aucun test sur appareil n'a mesuré la latence réelle.

## 4. Limites

- Heuristiques non calibrées sur morceaux commerciaux ; retards de détection possibles (~1–2 s) ; biais INTRO < 14 s déjà connus en V030.
- Aucun modèle open source ajouté (voir [OPEN_SOURCE_AUDIO_V031.md](OPEN_SOURCE_AUDIO_V031.md)).
- Les trois références demandées (« I Really Want to Stay at Your House », « Grand Blue — Opening 1 », « Black Sorrow — Alien Stage ») n'étaient pas disponibles : l'adaptation aux transitions/refrains/drops réels de ces morceaux **n'a pas été testée**.
