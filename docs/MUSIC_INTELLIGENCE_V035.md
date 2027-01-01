# Intelligence musicale V0.35

## 1. Ce que fait l'analyse (et ce qu'elle ne prétend pas faire)

L'analyse musicale V0.35 est une analyse de **caractéristiques du signal** (énergie, bandes,
flux spectral, stéréo, crest) produite sur le PCM décodé, tous formats confondus. Elle est
**plus riche** qu'une simple courbe d'énergie (trames de 250 ms × 11 mesures, lissage médian,
transitions, rôles, confiance), mais elle ne constitue **pas** une transcription, une
détection de paroles ou une compréhension sémantique réelle. Les rôles sont des **estimations
avec confiance** ; `UNKNOWN` est retourné quand les données ne permettent pas de trancher.

## 2. Chaîne musicale commune

```
PcmSourceV035 (WAV/MP3/M4A) → FrameCollectorV035 (trames 250 ms, ~60–70 octets/trame)
  → PcmPreanalyzerV035.buildFromFrames → PredictiveTimelineV035 + SpatialScoreV030 (SSSCORE2)
  → SpatialScoreCacheV035 → EngineHub → SmartEngine → SmartSpatialSystemV035
  → SmartSpatialDirectorV035 → SpatialDirectiveV035 → MusicSpatialStageV035
```

Le collecteur applique les mêmes filtres que la V0.34 (10 bandes, enveloppe, hystérésis) mais
sur des blocs de taille quelconque : il ne charge jamais le PCM complet.

## 3. Mesures par trame (250 ms)

| Mesure | Rôle |
|---|---|
| `rmsDb` | niveau global de la trame |
| `sub` (20–60 Hz), `bass` (60–180 Hz), `body` (180–400 Hz), `voice` (400–3000 Hz), `high` (4–10 kHz) | répartition spectrale |
| `flux` | flux spectral normalisé (percussions / transitoires) |
| `sidePct`, `corr` | largeur et corrélation stéréo d'origine |
| `crestDb` | crête / RMS (dynamique locale) |
| `silence` | trame sous le seuil de silence |

## 4. Timeline prédictive (`PredictiveTimelineV035`)

- `trackKey`, `durationMs`, `frameMs = 250`, `generator`, liste d'événements.
- `TimelineEventV035(atMs, durationMs, kind, value, confidence, spatialCommand, params)`.
- Types : sections (avec label et confiance), transitions (`BUILD_UP`, `DROP`, `BREAK`,
  `RELEASE`), `CLIMAX`, événements énergétiques, `VOICE_ENTRY`.
- `MAX_EVENTS = 512` événements ; au-delà la timeline est plafonnée (pas de troncature
  silencieuse : le score et la timeline portent le même nombre d'événements).
- Confiance : 0..1 ; sous les seuils d'anticipation du directeur (0,42 / 0,48), une cue n'est
  pas utilisée pour anticiper. Les événements de faible confiance restent dans la timeline
  avec leur confiance, sans déclencher de geste.
- Encodage : `SSTIMELINE 1`, une ligne par événement, checksum FNV-1a 64 en dernière ligne,
  rejet si le checksum ou le format ne correspond pas.

## 5. Spatial Score SSSCORE2 (`SpatialScoreV030`)

- Format texte `SSSCORE 2` (compatible V0.30–V0.34), checksum FNV-1a 64, `trackKey`,
  `source` = `preanalysis-wav` / `preanalysis-mp3` / `preanalysis-m4a`, `generator`,
  `createdAtMs`, `confidence`, `durationMs`.
- Contenu : événements avec commande spatiale proposée (`SpatialCommandsV035`), position
  temporelle, durée, rôle musical associé ; séparé de la timeline (les deux sont écrits
  dans le cache).
- Indépendant du format d'origine : seul `source` mentionne le format, jamais l'algorithme
  d'analyse.
- Validation à la lecture : `SpatialScoreV030.parse` vérifie le checksum ; `trackKey`
  comparé à la piste courante avant chargement (aucune association incorrecte d'un score à
  une autre piste).

## 6. Rôles musicaux (`MusicalRoleV035`) et niveau de confiance

Les rôles sont dérivés des profils spectraux/temporels (voice, bass, percussion, melodic,
full, calm, intro, outro, unknown…). Chaque classification porte une confiance ; les
situations ambiguës retournent `UNKNOWN`. `MusicUnderstandingV035` expose aussi des
estimations de contenu (voix, basses, percussions, densité, tempo, émotion) avec confiance,
utilisées par le directeur pour moduler les gestes sans jamais remplacer les mesures.

## 7. Synchronisation avec la lecture

- `SmartSpatialSystemV035.update(playbackPositionMs, playing, …)` alimente
  `SpatialScoreFollowerV030` et la timeline : la position vient du lecteur (Media3) pour
  les fichiers locaux ; elle est indépendante du format (WAV/MP3/M4A).
- Un `trackKey` différent de la piste en cours rejette le score/timeline (chargement refusé).
- Sur seek / changement de piste / flush de prélecture : `SmartSpatialSystemV035.seekReset()`
  remet à zéro les rampes d'anticipation (`openBurst`, `expansionRamp`, `calmRamp`,
  `denseRamp`, cue) — aucune commande obsolète n'est rejouée après le saut.
- La timeline reste indicative : le directeur combine la cue de timeline, la cue de flux
  (prélecture externe) et l'analyse temps réel ; la confiance la plus élevée l'emporte.

## 8. Résultats observés

Sur les fixtures réelles (voir `MULTIFORMAT_PREANALYSIS_V035.md`), les trois formats
produisent 10 à 512 événements pour 3–120 s de musique synthétique, avec une confiance
globale de 0,36 à 0,40. Dans le test d'intégration `V035CoreTest`, un WAV de 8 s analysé
puis rendu dans la chaîne V0.35 réelle donne : score chargé, score synchronisé, cue de
timeline utilisée (`lookaheadPreanalysisTicks > 0`), au moins un rôle et plusieurs
trajectoires.

## 9. Limites

- Analyse de signal, pas de modèle sémantique lourd dans le chemin de préanalyse ; les
  étiquettes de sections sont des estimations prudentes.
- Plafonds : 512 événements, 4096 événements de timeline au décodage, 30 min d'analyse.
- Sur les morceaux réels très longs, la timeline sature à 512 événements ; la résolution
  temporelle reste 250 ms.
- Aucune validation d'écoute ni de correspondance perceptive des rôles n'a été effectuée.
