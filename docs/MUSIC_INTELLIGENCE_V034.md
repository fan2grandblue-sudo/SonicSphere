# Intelligence musicale V0.34

## Objectif et honnêteté

V0.34 ajoute une compréhension musicale **hybride** : légère en temps réel, plus profonde en
préanalyse quand le fichier est accessible. Aucun modèle d'IA n'est ajouté (voir
`docs/OPEN_SOURCE_RESEARCH_V034.md`) : les estimations reposent sur des heuristiques de bandes,
d'énergie, de flux et de largeur, avec **confiance explicite** et **UNKNOWN** quand les preuves
sont insuffisantes. Aucune séparation d'instruments n'est prétendue.

Deux composants distincts, volontairement séparés du traitement audio :

1. `MusicUnderstandingV034` (temps réel, thread contrôle) : rôles et contenus à partir de
   `MusicStateV030` (moteur de sections V0.30) + ancrage voix. Chaque tick, il publie un
   `UnderstandingV034` : rôle (`MusicalRoleV034`), confiance, variations de densité / rythme /
   ambiance, contenus avec `present`, `confidence`, `reliable`, `basis` et compteur `unknownContent`.
   Utilisé par le directeur pour `roleV034`, `roleLabelV034`, `roleConfidenceV034`,
   `densityChange`, `rhythmChange`, `ambienceChange`, `command` ; il **ne remplace pas** le moteur
   de sections V0.30 (qui continue d'alimenter le geste).
2. `PcmPreanalyzerV034` (préanalyse fichier, hors thread audio) : étiquette chaque trame de
   250 ms, produit la `PredictiveTimelineV034` et le `SpatialScoreV030` (voir
   `docs/PREDICTIVE_LOOKAHEAD_V034.md`).

## Rôles

`MusicalRoleV034` : `UNKNOWN`, `INTRO`, `VERSE` (couplet), `PRECHORUS` (pré-refrain), `CHORUS`
(refrain), `BRIDGE` (pont), `INSTRUMENTAL` (passage instrumental), `TRANSITION`, `BUILD`
(montée), `DROP`, `CLIMAX`, `OUTRO`.

En préanalyse, règles principales (sur percentiles d'énergie du morceau : p40/p50/p65/p70/p85/p90,
pente ±1 s, saut d'énergie sur 0,75 s vs 1,5 s précédentes) :

| Rôle | Indice |
|---|---|
| INTRO | début (< min(6 s, 12 %)) peu énergique, sans voix |
| VERSE | voix présente, énergie moyenne |
| PRECHORUS | voix + pente > +0,8 dB/s au-dessus de p50 |
| BUILD | pente ≥ +3 dB/s, énergie < p85, hors fin |
| DROP | saut ≥ 4 dB au-dessus des 1,5 s précédentes et énergie ≥ p70 |
| CHORUS | énergie ≥ p65 avec voix |
| CLIMAX | énergie ≥ p85 et ≥ p90 après 45 % du morceau, dense ou créstique |
| BRIDGE | chute (pente ≤ −2,5 dB/s) ou voix calme après la moitié |
| INSTRUMENTAL | énergie faible/moyenne sans voix |
| OUTRO | derniers 4,5 s, énergie ≤ p50, pente faible |

Lissage médian 5 trames, fusion des segments < 2 trames, confiance = marge par rapport aux
seuils (0,40–0,95), jamais une probabilité calibrée. `UNKNOWN` est renvoyé quand aucune règle ne
s'applique (silence, cas ambigu).

## Contenus (heuristiques de bandes, pas de séparation)

`ContentKindV034` : `VOICE`, `BASS`, `PERCUSSION`, `SYNTH`, `MELODIC`, `ATMOSPHERIC`, `RHYTHMIC`.
Chaque segment émet une estimation `CONTENT` avec `confidence`, `present`, et pour certains
`reliable=false` :
- VOICE : part de la bande 300–3400 Hz (seuil 0,55 de part) ;
- BASS : part < 180 Hz (seuil 0,15–0,50) ;
- PERCUSSION : densité d'attaques + aigus ;
- ATMOSPHERIC : part > 4 kHz + faible densité ;
- MELODIC : part corps 180–1400 Hz, **toujours `reliable=false`** ;
- SYNTH : **toujours `confidence=0`, `present=false`, `unknown=true`** — aucune estimation
  fiable possible avec ces indices ;
- RHYTHMIC : densité d'attaques.
En temps réel, `MusicUnderstandingV034` marque `reliable=false` pour MELODIC et SYNTH et compte
les contenus non fiables dans `unknownContent`.

## Différences densité / rythme / ambiance

`densityChange`, `rhythmChange`, `ambienceChange` dans [−1, 1] comparent une mémoire rapide
(≈ 0,8 s) à une mémoire lente (≈ 4 s) pour la densité d'attaques, le flux rythmique et la
brillance/largeur. Ils sont exposés dans la directive et servent au directeur (offsets bornés)
et au diagnostic.

## Ce que la V0.34 ne fait pas

- Pas de reconnaissance d'instruments, de genres, de paroles ni de tempo exact.
- Pas de modèle MERT/YAMNet/CLAP/EfficientAT/Demucs embarqué (décision justifiée dans
  `OPEN_SOURCE_RESEARCH_V034.md` : taille, RAM, licence, absence de bénéfice mesurable dans le
  budget Pixel 6a pour cette version).
- `SYNTH` reste UNKNOWN ; `MELODIC` n'est jamais fiable.

## Tests

- `V034LookaheadTest.preanalysisBuildsTimelineAndScoreForAccessibleFile` : morceau synthétique
  24 s (intro/build/drop/break/climax/outro) → sections attendues, confiances, cues, score.
- `V034LookaheadTest.preanalysisContentEstimatesHaveConfidenceAndUnknown` : tonalité 70 Hz seule
  → BASS présent/fiable, VOICE non fiable, SYNTH `unknown=true` ; commandes pour tous les rôles.
- `V034AbComparisonTest` : colonnes `role_distinct`, `anticipation_*` ; les rôles sont produits
  sur les 16 matériaux réels.
