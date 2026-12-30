# Spatial Score v0.30 — format SSSCORE 2, analyse hors ligne et suivi

## Format SSSCORE 2
Texte en lignes, séparateur tabulation, en-tête `SSSCORE 2`, champs : `track`, `duration_ms`, `source`,
`confidence`, `created_at_ms`, `generator`, `events`, puis une ligne par événement :
`atMs, type, value, confidence, durationMs, provenance, params`, et une ligne finale
`checksum <FNV-1a 64 hexadécimal>` calculée sur tout le texte précédent. Types : `SECTION`,
`TRANSITION`, `CLIMAX`, `EMOTION`, `INSTRUMENT`, `ENERGY`, `GESTURE`, `CUE`. Provenances :
`preanalysis`, `preanalysis-wav`, `realtime`, `external`, `hybrid`, `imported-v1`. Maximum 512
événements. Toute altération du texte invalide le checksum et `parse()` renvoie `null`.
**Compatibilité** : un fichier `SSSCORE 1` valide (checksum v0.29) est importé et converti en v2 avec
provenance `imported-v1`. Exemple : `docs/measurements/v030/score_example.ssscore`.

## Pré-analyse hors ligne
`SpatialScoreAnalyzerV030.analyzeOffline(l, r, sr, key)` et `analyzeWav(InputStream, key)` :
lecture RIFF/WAVE en flux (`WavStreamV030`) PCM 16/24/32 bits et flottant 32 bits, mono ou stéréo,
par ticks de 64 ms, sans charger tout le fichier ; durée maximale 10 min ; mêmes features que le temps
réel via un mini-chaîne hors ligne. Événements émis : sections (jamais UNKNOWN), transitions, climax,
émotions dominantes avec confiance, instruments fiables, énergie, gestes suggérés. Un flux non-WAV
renvoie `null` proprement (repli temps réel). `EngineHub` planifie l'analyse des sources locales
`file://`/`content://` sur un exécuteur d'arrière-plan, sans bloquer ni couper l'audio ; le score en
attente est chargé au tick de contrôle suivant.

## Suivi (`SpatialScoreFollowerV030`)
Appelé une fois par tick (64 ms) avec `positionMs`, `playing`, horloge murale et section live.
- Position < 0 (capture externe sans position) → hint `realtime`, pas de suivi.
- Pause : curseur figé, pas de saut ; reprise au même endroit = synchronisé.
- Saut/seek > 1,6 s (ou dérive > 1,6 s) : resynchronisation, compteur `seekCount` incrémenté.
- Contradiction persistante section live confiante (≥ 0,45) vs section du score pendant 2,5 s :
  repli `realtime`, `fallbackCount++`, raison explicite.
- Récupération quand la section live redevient cohérente pendant 1,5 s.
- `load(score, expectedTrackKey)` refuse un score d'une autre piste ; `clear()` décharge. Le hint
  contient section, confiance, geste, drop imminent ≤ 4 s, énergie, dérive ; il est **non contraignant**.
- Le directeur n'utilise le hint que si l'état live est incertain ou cohérent ; l'observation audio
  live gagne toujours en cas de conflit (test `scoreHintCanAnticipateOnlyWhenLiveStateIsUncertain`).

## Limites
- La pré-analyse complète n'est possible que si le fichier source est réellement accessible et
  décodable (WAV dans cette version ; pas d'analyse MP3/FLAC/OGG/AAC complète dans le pré-analyseur).
- **Aucun test avec YouTube ou Musicolet** : selon Android, la capture externe ne donne pas le
  fichier complet ni de position fiable → mode temps réel uniquement, sans revendication de score.
- Aucun morceau commercial n'a été analysé ; les événements sont des estimations heuristiques.
- Le score ne remplace jamais l'audio : en cas de désaccord prolongé, le moteur revient au temps réel.
