# Prélecture musicale (True Lookahead) V0.34

## Trois mécanismes distincts

| Mécanisme | Source | Ce que le moteur voit réellement | Latence ajoutée |
|---|---|---|---|
| 1. Préanalyse de fichier | WAV PCM local accessible (MediaStore/ContentResolver) | tout le fichier, hors ligne, hors thread audio | 0 ms |
| 2. Prélecture tampon circulaire | sources externes capturées (YouTube, Musicolet, tout flux AudioPlaybackCapture) | les échantillons **déjà capturés** dans le buffer d'avance D | D = 0,5 / 1 / 2 / 3 s (recommandé 1,0 s) |
| 3. Temps réel | tout le reste (DRM, flux non capturables, format non WAV pour la préanalyse, mode dégradé) | le passé uniquement | 0 ms |

Règle absolue : **le moteur ne prétend jamais voir des échantillons qui n'ont pas été capturés**.
La « prélecture » d'une source externe est un **retard contrôlé** : on joue ce qui a été capturé
D échantillons plus tôt et on analyse ce qui est encore en avance dans le buffer.

## 1. Préanalyse des fichiers accessibles

`SpatialScoreAnalyzerV034.analyzeWav(InputStream, trackKey)` (nouveau) lit le WAV via
`WavStreamV030.Reader`, accumule le PCM par blocs sur un thread d'arrière-plan
(`sonic-score-preview` dans `EngineHub`, jamais le thread audio), puis appelle
`PcmPreanalyzerV034.analyzePcm(...)` :
- trames de 250 ms, énergies par bandes (sub, bass, corps, voix, aigu), flux d'attaques, part
  side, corrélation ;
- étiquetage des rôles (intro, couplet, pré-refrain, refrain, pont, instrumental, transition,
  montée, drop, climax, outro), lissage médian 5 trames, fusion des segments courts ;
- événements `SECTION`, `TRANSITION` (BUILD_UP / DROP / BREAK / RELEASE), `ENERGY`, `DENSITY`,
  `CLIMAX`, `CONTENT`, `GESTURE` et **`CUE ANTICIPATE_DROP` placé ~1 s avant le drop**
  (`targetAtMs`) ;
- production d'une `PredictiveTimelineV034` (indexée en ms) **et** d'un `SpatialScoreV030`
  SSSCORE2 (source `preanalysis-v034`, compatible avec le follower V0.30 existant).

`EngineHub` charge les deux dans `SmartEngine` (`loadSpatialScoreV034`, `loadTimelineV034`) quand
le morceau local change ; un changement de piste efface le tout (clé de piste vérifiée).

**Limite réelle** : seuls les WAV PCM sont prédécodés hors ligne. MP3/AAC/FLAC/OGG locaux ne
sont pas décodés par ce chemin (pas de décodeur MediaCodec hors ligne branché en V0.34) et
restent en temps réel (ou en prélecture tampon si la capture externe les fournit).

## 2. Prélecture pour sources externes : `LookaheadBufferV034`

Architecture (dans `PredictiveLookaheadV034.kt`, appelée par `EngineCore.render()` **avant** la
sanitisation et le plan utilisateur) :

```
inL/inR ──► push (ring, dernier bloc) ──► pull (bloc retardé de D) ──► inL/inR traités
                    │
                    └─► FutureFeatureAnalyzerV034 (échantillons capturés en avance, ≥ 0 et ≤ D)
inL/inR = 0 pendant les D premiers échantillons (amorçage), puis signal complet retardé de D
```

- **Ring lock-free**, capacité fixe 2 MiB (`nextPow2(3 s + 2 blocs + 64)`), aucune allocation,
  aucun I/O dans le thread audio ; état publié par `@Volatile`.
- **D = 0 (OFF)** : passthrough bit-exact (test dédié).
- **Changement de profil** (0/0,5/1/2/3 s) : demandé par le thread contrôle, appliqué au bloc
  suivant avec remise à zéro du buffer (amorçage silencieux de D échantillons).
- **Flush** (changement de piste, seek détecté par saut de position > 2,5 s, changement de route
  audio) : le buffer est vidé et le pipeline bascule **immédiatement en temps réel** (aucun
  échantillon de l'ancienne piste ne peut être rejoué) ; `rearm` réactive ensuite le retard avec
  un nouvel amorçage.
- **Perte de capture / ressources insuffisantes** : `lookaheadFallbackV034()` ou
  `fallbackRealtime` → sortie temps réel sans coupure ; les NaN/Inf sont neutralisés à l'entrée
  du ring.
- **Mémoire** : 2 MiB fixes quel que soit le profil (allocation unique) ; `memoryBytes()` et
  `stats()` exposent l'état.

### Ce que voit l'analyseur futur

`FutureFeatureAnalyzerV034` traite les échantillons **capturés en avance** (le bloc qui vient
d'être poussé, situé D échantillons devant la sortie) : RMS court (80 ms) / long (1,2 s), pente
dB/s, seuils voix/basses/aigus, flux d'attaques. Il publie un événement (`BUILD`, `DROP`,
`DENSE`, `CALM`, `VOICE_ENTRY`, `HIGH_ENERGY`, `ENERGY_FALL`, `NONE`) avec confiance et
`timeToEventMs = (échantillon_événement + D − échantillons_sortis) / fs`.
`EngineHub` pousse `engine.lookaheadCueV034()` vers `SmartEngine.lookaheadStreamV034` à chaque
tick contrôle ; `SmartSpatialSystemV034` fusionne : timeline fiable > score fiable > flux >
aucun.

Attention : c'est un **détecteur de signaux** (énergie, pente, saut), pas une reconnaissance
d'instruments ni de sections. La confiance est une marge, pas une probabilité calibrée.

## 3. Anticipation dans le directeur

`SmartSpatialDirectorV034.update(..., lookahead, playbackPositionMs)` :
- une `CUE ANTICIPATE_DROP` à moins de 1,15 s (ou un `DROP` dans la fenêtre) déclenche une
  ouverture (`DIVERGE`, `ALTERNATE`, `SPIRAL_OUT`, `CONVERGE_OPEN`) **avant/au début** du drop,
  avec `openBurst` (réouverture ~0,9 s) et majoration bornée d'orbit/wide/dist/air/side ;
- une `BUILD` dans les 1,6 s prépare une expansion progressive (`expansionRamp`, τ 0,45 s) et un
  geste de rassemblement (`ARC`/`GATHER`/`SPIRAL_IN`) ;
- `DENSE`/`HIGH_ENERGY`/`VOICE_ENTRY` : légère ouverture ; `ENERGY_FALL`/`CALM`/`OUTRO` :
  retour progressif à une scène naturelle (`calmRamp`, τ 0,8 s) ;
- **seuils de confiance** : `CUE_MIN_CONF = 0,42` (expansion/calme/densité), `CUE_DROP_CONF =
  0,48` ; en dessous, la commande est ignorée (testé : une cue à confiance 0,2 ne produit aucune
  anticipation) ;
- **continuité** : temporisations (cooldown geste 850 ms, burst drop 700 ms), rampes
  exponentielles, aucun saut ; les gestes restent nuls en début/fin ;
- **synchronisation** : `playbackPositionMs` (position réelle du lecteur) est utilisée pour la
  timeline ; pause = plus de tick/position figée → pas de cue ; seek = saut de position →
  `EngineHub` flushe le buffer et la timeline suit la nouvelle position ; changement de piste =
  `clearSpatialScoreV034()` + flush ; changement de sortie = flush + réamorçage ; panne de
  capture = repli temps réel.

## 4. Choix de la latence

`LookaheadProfileV034.RECOMMENDED = S1` (1,0 s) : compromis retenu entre horizon
d'anticipation (assez pour 1 geste de préparation et un burst) et retard musical. Les profils
0,5/2/3 s restent sélectionnables via `EngineCore.setLookaheadV034()`. Mesures JVM
(`lookahead_profiles_v034.csv`) et limites (pas de mesure Pixel 6a) : voir
`docs/AB_COMPARISONS_V034.md` et `docs/LIMITS_V034.md`.

## 5. Restrictions respectées

- Aucun contournement de capture : si Android refuse la capture (DRM, app exclue, politique
  `allowAudioPlaybackCapture=false`), aucune donnée n'arrive et le moteur reste en temps réel.
- Aucun accès réseau, aucun enregistrement sur disque, aucune donnée conservée après le flux.
- La prélecture ne s'active dans `EngineHub` que lorsque `musicSnap.trackId == null` (source
  externe / capture) et que la lecture est active ; les fichiers locaux utilisent la timeline
  sans latence ajoutée.
