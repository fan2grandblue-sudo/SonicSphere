# Audit V0.34 — base de la mission corrective V0.35

Date : 31 décembre 2026. Audit effectué sur le code réel de la branche `main`
(commit `c66e22f`, V0.34 publiée), avant toute modification V0.35, puis confronté aux
corrections V0.35. Aucun test d'écoute ni de Pixel 6a n'est revendiqué.

## 1. Ce qui était réellement présent et connecté en V0.34

| Élément annoncé | État réel dans le code V0.34 | Verdict |
|---|---|---|
| `MusicSpatialStageV034` | Présent, instancié dans `EngineCore` (`musicStageV034`), appelé dans `render()` si `musicSpatialV034Pending != null` | **connecté** |
| `StereoBalanceV034` | Utilisé par `MusicSpatialStageV034` (balance wet + servo final par bandes) | **connecté** |
| `SpatialEngineV034` | Utilisé par `MusicSpatialStageV034` (orbite/voix/ouvert, largeur, air) | **connecté** |
| `SmartSpatialDirectorV034` | Utilisé par `SmartSpatialSystemV034`, alimenté par `SmartEngine` (`enableSpatialV034 = true` dans `EngineHub`) | **connecté** |
| Buffer circulaire de prélecture | `LookaheadBufferV034` + `FutureFeatureAnalyzerV034` dans `EngineCore`, poussés par `EngineHub` pour les sources **sans** piste locale uniquement | **connecté, mais partiel** |
| Spatial Score SSSCORE2 | `SpatialScoreV030` (texte + checksum FNV-1a 64), suivi `SpatialScoreFollowerV030`, chargé par `EngineHub` | **connecté** |
| Analyseurs musicaux | `MusicIntelligenceV034` / `PcmPreanalyzerV034` : chargement du PCM **complet** en mémoire (`analyzePcm`), trames 250 ms | **connecté, mémoire non bornée** |
| Protection audio | `ProtectionCoordinatorV034`, gardiens largeur/corrélation/dynamique/voix/basses + limiteur de crête par échantillon | **connecté** |
| Raccordement `EngineCore` / `SmartEngine` / `EngineHub` | `EngineHub.smart = SmartEngine(..., enableSpatialV034 = true)` ; push directive → télémétrie à chaque tick ; `setMusicSpatialV034` dans `EngineCore` | **connecté** |

Conclusion : la V0.34 n'était pas « fictive ». Les défauts constatés viennent de l'algorithme
lui-même et de limites de raccordement précises, listées ci-dessous.

## 2. Causes du déséquilibre DREAMSCAPE restant (−0,88 dB sur signal centré)

1. **Boucle de servo biaisée** : `StereoBalanceV034.updateFinal()` mesurait
   `out − in` (qui contient déjà la correction appliquée) puis visait `-bias`. Un intégrateur
   qui poursuit une cible qui contient sa propre action converge à **la moitié** de l'erreur :
   `correction = −engineBias / 2`, d'où un résidu de ~−0,88 dB en DREAMSCAPE (mode aux
   mouvements les plus amples, donc à l'erreur moteur la plus forte).
2. **Correction basse bande incomplète** : la correction `corrLowDb` n'était appliquée qu'au
   bus « reste » (rest limiter), pas au bus basses. La bande < 1,4 kHz gardait donc une partie
   de son biais moteur, et l'erreur mesurée ne correspondait pas à la correction réellement
   appliquée au signal final.
3. **Estimation non lissée** : le biais était estimé sur des blocs de 5 ms (256 échantillons
   à 48 kHz). Le balance par bande d'un bloc de 5 ms saute de plusieurs dizaines de dB quand
   un canal est momentanément pauvre dans la bande ; l'intégrateur est bruité et oscille.
4. **Gel du quiet gate** : l'estimation était figée dès que |azimut| ≥ 0,30 ; en DREAMSCAPE
   (mouvement quasi permanent), le servo ne s'actualisait presque jamais.

## 3. Causes de l'instabilité de balance

- Absence de lissage des énergies par bande avant le calcul du balance (cf. §2.3).
- Gate binaire (figé / actif) qui produit des reprises brutales de l'intégrateur après un
  mouvement, sans continuité.
- Les corrections finales pouvaient être appliquées sur une mesure instantanée alors que le
  limiteur de repos modifiait la crête juste après.
- Télémétrie : `out − in` par tick était moyenné sans lissage, ce qui masquait la vraie
  dérive lente (bruit de mesure important sur les blocs courts).

## 4. Causes des variations vocales maximales (V0.33 → V0.34)

1. La V0.34 a élargi et accéléré les gestes (azimut, orbite, largeur, air) et introduit la
   protection voix par facteur de mouvement ; mais le **wet voice-carrier** reste pané selon
   l'azimut et la largeur : un pan rapide du wet voice-carrier change le niveau de la bande
   400–3000 Hz dans chaque oreille (mesure `voiceStepMax` = variation max du gain de bande voix
   entre trames de 100 ms).
2. Le niveau dry est couplé à l'énergie wet lissée (`dryBase`) ; quand les gestes V0.34
   accélèrent, la fraction wet/dry de la bande voix varie plus vite, ce qui module le niveau
   de la voix sans qu'aucun garde-fou de niveau voix n'existe dans V0.34.
3. L'augmentation du côté (side) et de l'air sur les couches ouvertes ajoute de l'énergie
   dans 400–3000 Hz autour de la voix, variable selon le geste.
4. Constat V0.35 (mesuré) : un AGC rapide (τ 60 ms, ±2 dB) sur le wet voice-carrier **aggrave**
   la variation (pompage) au lieu de la réduire ; la solution retenue est un lissage lent et
   étroit (±0,7 dB, τ 0,6 s) + un pan voice-carrier ralenti (τ 65 ms) + une réduction d'azimut
   de la couche voix seule (jusqu'à −32 % en voix soutenue), les autres couches conservant
   tout leur mouvement.

## 5. Limitations de la spatialisation V0.34

- Profondeur : surtout gain + filtre d'absorption (l'air coupait à 3,2 kHz) ; pas de délai
  d'oreille lointaine décorrélant, pas de transitoire de profondeur dédié.
- Indices d'élévation : simple basculement spectral > 6 kHz, sans variation de bande pinna.
- Gestes : ORBIT, SPIRAL, SWEEP, EXPAND, CONVERGE, ARC, etc., mais pas de trajectoire
  hélicoïdale combinant azimut + élévation + distance, ni d'aller-retour rapide borné
  (PING_PONG).
- Durées de gestes CINE/DREAM longues et priorités d'anticipation faibles : peu de
  changements de trajectoire mesurables sur 8 s (gesture_runs V0.34 : 5,4 / 8,2 / 6,7).

## 6. Limites du système de prélecture externe V0.34

1. `LookaheadProfileV034.RECOMMENDED` (1 s) était imposé en dur dans `EngineHub` : aucun réglage
   utilisateur, aucune exposition UI de l'état (actif / retard / anticipation / temps réel).
2. `EngineCore.lookaheadFallbackV034()` existait mais **n'était jamais appelé** par `EngineHub` :
   aucun repli automatique sur instabilité de capture (underruns). Seuls un changement de
   piste, un seek ou un changement de route déclenchaient flush + réarmement.
3. Aucune politique de réarmement automatique après repli (cooldown).
4. En cas de repli, la cue était quand même construite (`engine.lookaheadCueV034()`) et poussée
   au directeur, sans réinitialisation des rampes d'anticipation (risque de commande obsolète).
5. Le buffer ne contient que les échantillons **déjà capturés** (plafond 3 s, 2 MiB) ; une
   source non capturable (DRM, sortie protégée) reste en temps réel — limite Android définitive.

## 7. Pourquoi la préanalyse était limitée aux WAV

- `EngineHub.scheduleScorePreanalysis()` ouvrait n'importe quel fichier local mais appelait
  `SpatialScoreAnalyzerV034.analyzeWav(InputStream, trackKey)`, qui lit un en-tête RIFF WAV et
  retourne `null` pour tout autre format.
- Aucun décodeur MP3/AAC n'existait dans le module : pas de `MediaExtractor`/`MediaCodec`, pas
  de lecture des boîtes MP4, pas de gestion des retards d'encodeur AAC.
- `PcmPreanalyzerV034.analyzePcm()` chargeait **tout** le PCM en mémoire ; inadapté aux
  fichiers longs (un morceau de 10 min stéréo 48 kHz = ~230 Mo en Float).
- Aucun cache : chaque lecture relançait l'analyse ; aucune empreinte de contenu, donc aucun
  moyen d'invalider proprement si le fichier change.
- Aucune gestion d'annulation (un changement de piste laissait l'analyse précédente finir).

## 8. Problèmes de synchronisation potentiels (analyse ↔ buffer ↔ restitution)

1. **VBR MP3** : toute estimation de position par débit moyen est fausse ; la position doit
   venir du nombre d'échantillons réellement décodés.
2. **AAC/M4A** : le conteneur MP4 contient des `priming samples` (retard d'encodeur, souvent
   1024/2112 échantillons) et du padding ; sans les retrancher, la timeline dérive de ~20–50 ms
   et la durée PCM ne correspond pas à la durée réelle.
3. **Timeline indexée en ms** : les événements sont produits par trames de 250 ms sur le PCM
   décodé ; la lecture doit fournir `positionMs` de la piste locale. En cas de seek, les
   rampes d'anticipation (openBurst, expansionRamp, cue) doivent être remises à zéro sinon une
   commande « drop » obsolète peut s'appliquer après le saut.
4. **Prélecture externe** : après flush/seek/changement de route, les échantillons en buffer
   appartiennent à l'ancien instant ; ne pas vider le buffer recréerait un décalage.
5. **Chargement complet** : les coupures/dépassements mémoire d'un gros PCM pouvaient
   interrompre l'analyse sans message clair.

## 9. Corrections V0.35 apportées (traçabilité)

| Problème audité | Correction V0.35 | Document |
|---|---|---|
| Servo biaisé (−engineBias/2) | Estimateur `res = (out − in) − correction appliquée`, intégrateur non biaisé | `STEREO_BALANCE_V035.md` |
| Correction basse bande absente du bus basses | `corrLowDb` appliqué à **tout le bas** (basses + reste bas) dans `renderDelayedAndMeasure` | `STEREO_BALANCE_V035.md` |
| Estimation bruitée / gate figé | Énergies de bande lissées τ 0,20 s, gate continu de largeur 0,55, biais borné ±6 dB | `STEREO_BALANCE_V035.md` |
| Télémétrie non représentative | `finalBalanceDb` / `inputBalanceDb` issus des sommes lentes (~1 s) ; `balanceResidualLow/HighDb` | `STEREO_BALANCE_V035.md` |
| Variations vocales max | AGC wet voix lent et étroit (0,92–1,08, τ 0,6 s) ; pan voice-carrier τ 65 ms ; réduction azimut voix seule −32 % | `AUDIO_PROTECTION_V035.md` |
| True peak > 1,0 | `TruePeakGuardV035` 4× oversampling, lookahead 64, seuil 0,95 FS en sortie d'étage | `AUDIO_PROTECTION_V035.md` |
| Immersion limitée | Indices de profondeur renforcés (air 2,4 kHz, shadow 3,2 kHz, délai lointain 0,30 ms, ITD 0,78 ms) ; gestes `HELIX`, `PING_PONG` ; caps/vitesses CINE/DREAM accrus | `SPATIALIZATION_V035.md` |
| Préanalyse WAV seule | Chaîne commune `Decoder → PCM normalisé → Music Analyzer → Spatial Score` (WAV/MP3/M4A), streaming par blocs, cache + empreinte | `MULTIFORMAT_PREANALYSIS_V035.md` |
| Repli prélecture non connecté | `LookaheadAutoFallbackV035` connecté dans `EngineHub` (underruns → repli temps réel, réarmement après 12 s), testé JVM | `PREDICTIVE_LOOKAHEAD_V035.md` |
| Pas d'état UI prélecture | Carte discrète « Prélecture & préanalyse » dans l'écran SMART existant (état, retard, anticipation, temps réel, préanalyse) + choix 0/0,5/1/2/3 s | `PREDICTIVE_LOOKAHEAD_V035.md` |

## 10. Ce qui n'a pas pu être exécuté

- Aucun appareil Android / Pixel 6a disponible : le chemin `AndroidMediaPcmSourceV035`
  (`MediaExtractor` + `MediaCodec`) **compile** contre le SDK Android mais n'a pas été exécuté.
  Les tests de formats réels utilisent des décodeurs JVM de test uniquement (JLayer, JAAD).
- Aucune écoute humaine : toutes les affirmations d'immersion sont des mesures de signal
  (pan, side, azimut, trajectoires), pas des jugements perceptifs.
