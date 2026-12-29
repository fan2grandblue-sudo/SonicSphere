# Spatial Score v0.29 — format et état

## 1. Objectif

Un résumé **léger, lisible, vérifiable, réutilisable et versionné** de ce que l'intelligence musicale a compris d'un morceau (sections, transitions, énergie), avec provenance et confiance pour chaque événement. Il peut être écrit par l'analyseur hors ligne (niveau B, réel ou heuristique) et relu plus tard (niveau A/C) ; il ne contient **aucun** échantillon audio.

## 2. Format `SSSCORE 1` (texte UTF-8, tabulations)

```
SSSCORE 1
track	structured_track_16s
duration_ms	16000
source	preanalysis
confidence	0.417
events	12
640	SECTION	INSTRUMENTAL	0.478	0	preanalysis
6208	TRANSITION	DROP	0.950	0	preanalysis
6464	SECTION	DROP	0.371	0	preanalysis
6464	ENERGY	RISE	0.695	0	preanalysis
...
checksum	615c8ed5f6c02e6
```

- Ligne 1 : en-tête `SSSCORE 1` (version de format `formatVersion = 1`). Une autre version est rejetée.
- En-tête clé/valeur : `track` (clé de morceau, pas le titre complet), `duration_ms`, `source` (`preanalysis` pour l'analyseur hors ligne), `confidence` (moyenne 0–1), `events` (nombre).
- `events` : une ligne par événement, **triés par temps croissant** : `atMs` · `type` · `value` · `confidence` (0–1, 3 décimales) · `sourceId` (index de provenance) · `provenance` (texte : `preanalysis`, `realtime`, nom de source…).
  - `type` : `SECTION` (valeur = libellé de section, ex. `INTRO`, `VERSE`, `DROP`), `TRANSITION` (ex. `DROP`, `BREAK`, `RELEASE`), `ENERGY` (`RISE`, `FALL`, `STEADY`), `TENSION`.
- Dernière ligne : `checksum\t<16 hex>` = **FNV-1a 64 bits** de tout le texte qui précède (lignes séparées par `\n`, sans la ligne de checksum).
- Bornes : `MAX_EVENTS` (événements tronqués au-delà), `MAX_TEXT_BYTES` (taille texte plafonnée), `MAX_FIELD_BYTES` (champs tronqués) — un score reste petit (quelques Ko).

## 3. Garanties (testées — `V029IntelligenceTest.spatialScoreRoundTripChecksumAndOfflineAnalyzer`)

| Propriété | Preuve |
|---|---|
| **Léger** | texte, ~200 octets pour 16 s / 12 événements ; aucune donnée audio |
| **Versionné** | en-tête `SSSCORE 1` ; `SSSCORE 2` rejeté |
| **Vérifiable** | checksum FNV-1a 64 ; une seule donnée modifiée (`duration_ms 16000 → 16001`) → `parse` renvoie `null` |
| **Aller-retour** | `toText()` → `parse()` → mêmes `trackKey`, `durationMs`, événements (temps, type, valeur) |
| **Provenance** | chaque événement porte `provenance` et `confidence` ∈ [0, 1] |
| **Ordonné et borné** | événements triés, nombre ≤ `MAX_EVENTS` |

Exemple réel produit par les tests : `docs/measurements/v029/score_example.ssscore` (16 s de `structured_track`, 12 événements, confiance 0,417, checksum `615c8ed5f6c02e6`). Un second score (extrait réel `electronic_dense`, 8 s) est parsé avec succès dans le même test.

## 4. `SpatialScoreAnalyzerV029.analyzeOffline`

- Signature : `analyzeOffline(l, r, sampleRate, trackKey, maxEvents)` ; alimente `MusicAnalysisEngineV029` hors ligne (pas de temps réel requis), regroupe les événements (changements de section, d'énergie, transitions), calcule une confiance moyenne, produit un `SpatialScoreV029` avec `source = "preanalysis"`.
- **État : fonctionne et testé, mais NON branché sur le lecteur média de l'application** (aucun appel depuis `EngineHub`/`PlayerService`) ; pas d'export/import UI ; le directeur ne consomme pas encore de score pré-analysé.
- Ce qu'il reste à faire (hors v0.29) : appel lors de l'import/lecture, stockage par morceau, et lecture des `SECTION`/`TRANSITION` par le directeur avec les mêmes garde-fous que le niveau C (`conflictsWithAudio`, biais borné).

## 5. Limites

- L'analyseur est le niveau A heuristique : la qualité du score est celle de l'heuristique (pas de modèle appris).
- Pas de test avec un score produit par un vrai modèle open source (niveau B non intégré).
- Le checksum protège l'intégrité, pas l'authenticité (pas de signature cryptographique).
