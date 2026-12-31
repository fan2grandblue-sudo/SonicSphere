# Audit V0.34 — état réel de V0.33 avant modification

Date : 31 décembre 2026. Périmètre : code V0.27 → V0.33 du dépôt (`MusicSpatialStageV033`,
`StereoBalanceV033`, `SpatialEngineV033`, `SmartSpatialDirectorV033`, `ProtectionCoordinatorV033`,
`AudioQualityGuardianV033`, `SaturationGuardV033`, `VoiceFirstProtectionV033`, câblage
`EngineCore` / `SmartEngine` / `EngineHub`, `SpatialScoreV030`, `MusicIntelligenceV030`).
Cet audit est fondé sur la lecture du code et sur les mesures réelles rejouées par les tests
(pas sur les seuls rapports V0.33).

## 1. Chaîne audio réelle (ce qui est mesuré, ce qui est envoyé)

```
source ──► EngineCore.render()
            ├─ (v0.34) LookaheadBufferV034 : retard fixe D (0 si OFF)
            ├─ sanitisation → dryL/R (copie de l'entrée)
            ├─ plan utilisateur (layers) → sp + acc
            ├─ 2b. MusicSpatialStageV033/034.process(workL/workR, n, directive)
            │      ├─ cœur dry (voix/basses) + wet spatial (orbit/wide/air)
            │      ├─ engagements/limiteur de repos/apprivoiseur de basses
            │      ├─ (v0.34) servo de balance final par bandes
            │      └─ limiteur look-ahead 64 échantillons + headroom
            ├─ espace / réverb / dynamique / normalisation
            └─ limiteur d'engine (plafond 0,97) ──► sortie
```

Conséquences vérifiées :
- Les tests V0.33 mesurent le signal **final rendu** (après étage et limiteur d'engine) ; les
  directives ne sont que des commandes. Le déséquilibre final = sortie − entrée est la seule
  référence valable.
- La latence de l'étage spatial est de **64 échantillons** (1,33 ms à 48 kHz), même en dry-only.
- Le bypass est bit-exact : directive nulle → copie exacte, aucun résidu du wet.
- `EngineHub` n'active qu'un seul étage à la fois : V0.33 active `enableSpatialV033 = true` et
  pousse `smart.spatialDirectiveV033` vers `engine.setMusicSpatialV033`. V0.30–V0.32 restent
  compilés et testés mais inactifs dans l'application.

## 2. Pourquoi le focus gauche/droite reste parfois déséquilibré

1. **Correction V0.33 appliquée au wet seul.** `StereoBalanceV033.update()` estime le biais du
   bus wet et corrige `gainL/gainR` du wet. Le cœur dry (qui porte la voix et les basses) n'est
   jamais rééquilibré. Or les transformations V0.33 (side boost, ITD, largeur, réverbe) agissent
   aussi sur le chemin final et sur les filtres ; un biais créé en aval du bus wet, ou par le
   mélange dry+wet, reste entier.
2. **Biais variable dans le temps.** L'estimateur wet utilise une seule constante de temps
   lente (2 s) et une seule bande : un morceau dont le déséquilibre change (couplet → refrain)
   laisse un résidu transitoire de plusieurs secondes.
3. **Aucune séparation original / moteur.** Rien ne distingue un biais du morceau (panoramique
   volontaire) d'un biais introduit par Sonic Sphere : impossible de corriger le second sans
   toucher au premier.
4. **Le gardien technique peut neutraliser l'étage** (`guardianVeto`, trim), ce qui change le
   mix dry/wet et donc la balance finale de façon non contrôlée par la balance.
5. **Dreamscape** combine le side boost le plus élevé (baseSide 6,0 dB) et la réverbe la plus
   forte : c'est le mode où le résidu de balance était le plus visible dans les mesures V0.33.

## 3. Pourquoi la spatialisation reste insuffisante

1. **Vocabulaire de gestes limité.** V0.33 ne connaît que 17 gestes (sweeps, orbite, spirale,
   figure-8, convergence/divergence, profondeur, élévation…) sans passage rapide, sans spirale
   convergente/divergente, sans trajectoire organique, sans « rassembler puis ouvrir ».
2. **Échelles de mode proches.** `gScale` 0,66/1,02/0,97 et `baseSide` 3,2/5,8/6,0 dB : les
   amplitudes restent bornées par des plafonds (az body 0,60/0,96/0,98) et les gestes normaux
   durent 1,4 à 5 s ; les cycles rapides sont rares.
3. **Profondeur surtout portée par le niveau/réverbe.** Le `distGain` et le filtre d'air
   existent, mais l'ITD/écart interaural n'évolue pas avec la distance ; la profondeur perçue
   reste dépendante du niveau, ce que la mission demande d'éviter.
4. **Élévation limitée à un indice pinna unique** (cue 3,2–5,2 kHz, tilt > 6 kHz) sans variation
   de profondeur associée : honnête mais peu différenciant entre CINEMATIC et DREAMSCAPE.
5. **Peu de liens avec la structure musicale** : les gestes de section existent (CHORUS, DROP,
   CLIMAX, BREAK…) mais aucun n'est préparé *avant* l'événement ; le drop déclenche le geste au
   moment où il est détecté, donc en retard d'un tick au mieux.

## 4. Pourquoi de bonnes mesures ne garantissent pas une perception convaincante

- `pan_excursion` et `side_pct` mesurent l'énergie : un side boost constant élargit la scène
  sans produire de mouvement perceptible.
- `az_abs` mesure la commande du directeur (avant plafonds et gardiens), pas ce qui sort.
- La corrélation basse peut venir d'un simple élargissement statique, pas d'une trajectoire.
- La vitesse de pan est calculée sur des fenêtres de 25 ms : elle ne dit rien de la direction, de
  la continuité ni de la coordination avec les sections.
- Aucun test V0.33 ne vérifie la **diversité des trajectoires** ni la **variation de
  profondeur** ; d'où l'ajout des tests V0.34 (`V034SpatialTest`, `V034LookaheadTest`).

## 5. Prélecture et compréhension musicale : état V0.33

- `EngineHub.scheduleScorePreanalysis()` analyse les **WAV locaux** via
  `SpatialScoreAnalyzerV030` (WAV PCM uniquement) et charge un `SpatialScoreV030` (SSSCORE2).
  Aucun décodeur non-WAV n'est branché : MP3/FLAC/AAC et sources externes restent en temps réel.
- `SpatialScoreFollowerV030` fournit une section et un `upcomingDropMs` (fenêtre 4 s) ; le
  directeur ne s'en sert qu'à 1,8 s et sans garantie de confiance fine.
- Sources externes (capture Android) : aucun buffer d'avance → aucun échantillon futur
  accessible. Toute « anticipation » V0.33 sur source externe est une heuristique sur le passé.
- `MusicIntelligenceV030` : sections/transitions/émotions par heuristiques ; pas de rôle
  « pré-refrain », « montée », « drop » distinct ni de contenus avec confiance/UNKNOWN explicites.
- `EngineCore.render()` ne comporte aucun mécanisme de retard contrôlé ; la latence totale est
  celle du chemin audio Android + limiteur.

## 6. Protection audio V0.33 : ce qui marche, ce qui reste

Confirmé par le code et les tests V0.33 :
- voix statique (wet voix/aigu non réduit, `midWetScale = 1`), THD/IMD nettement meilleures que
  V0.32 sur les signaux chauds ;
- limiteur de repos transparent sur tonalités stables, apprivoiseur de basses sélectif (impulsion
  seulement), gardien technique à droits disjoints.

Limites constatées :
- les variations vocales (`voice_step_max` ≈ 2,2 / 2,8 / 3,3 dB en V0.33) restent au-dessus de
  V0.30 sur certains matériaux ; aucune garde lente de mouvement de voix n'existait ;
- le protecteur peut encore réduire la wet sur les matériaux très compressés ;
- Harmony Dreamscape : résidu de balance (voir §2) ;
- les gardiens ne connaissent pas l'avenir : aucune préparation avant un pic.

## 7. Décisions V0.34 (conserver / corriger / remplacer)

| Élément | Décision | Raison |
|---|---|---|
| `MusicSpatialStageV033` | remplacé par `MusicSpatialStageV034` (copie évoluée) | conserver toutes les garanties et ajouter le servo final, le side boost wet, le garde de mouvement voix |
| `StereoBalanceV033` | conservé dans le bus wet + remplacé par `StereoBalanceV034` | ajouter la mesure 4 points et le servo final 2 bandes |
| `SpatialEngineV033` | conservé pour les tests ; remplacé par `SpatialEngineV034` (BinauralExpansionUnitV034) | ITD/ombrage/air liés à la distance + pins |
| `SmartSpatialDirectorV033` | remplacé par `SmartSpatialDirectorV034` | 10 nouveaux gestes, échelles de mode plus contrastées, anticipation |
| `ProtectionCoordinatorV033`, `AudioQualityGuardianV033`, `SaturationGuardV033`, `VoiceFirstProtectionV033` | conservés tels quels | droits disjoints validés ; V0.34 les enveloppe sans les modifier |
| `SpatialScoreAnalyzerV030` / `SpatialScoreFollowerV030` | conservés ; `SpatialScoreAnalyzerV034` + timeline ajoutés | le format SSSCORE2 reste compatible |
| `MusicIntelligenceV030` | conservé ; `MusicUnderstandingV034` + `PcmPreanalyzerV034` ajoutés | pas de régression du moteur de sections existant |
| `EngineCore`, `SmartEngine`, `EngineHub` | câblage V0.34 ajouté à côté du câblage V0.33 | V0.30–V0.33 restent exécutables par les tests A/B |
| Sources externes | `LookaheadBufferV034` + `FutureFeatureAnalyzerV034` | seule architecture honnête : retard D + analyse des échantillons déjà capturés |
