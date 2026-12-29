# Focus Engine v0.25 — hiérarchie de priorité, niveaux 1 / 2 / 3

**Fichier :** `app/src/main/java/com/sonicsphere/core/stage/FocusEngineV025.kt` (thread de contrôle uniquement).

**Ce que le Focus Engine n'est pas :** un séparateur de sources. SMART ne sépare pas les voix, les instruments ni la batterie. Le Focus Engine estime **quelle partie de la musique mérite la priorité** et **quelle bande de fréquence peut porter un déplacement** à partir des métriques d'analyse existantes (v0.24). Il ne nomme jamais un instrument dans un mouvement : au niveau 2, la raison dit toujours « bande > 2,5 kHz ».

## Entrées

- `AnalysisMetrics` : `valid`, `silenceMs`, `voiceScore`, `subBassRatio`, `lowRatio`, `midRatio`, `highRatio`, `presenceRatio`, `percussiveness`, `onsetRateHz`, `spectralFlatness`, `rmsDb`…
- `MusicalContextV024` : `voice`, `calm`, `dense`, `bright`, `energy`, profil.
- `voiceAnchor` (le détecteur v0.23 a vu une voix), horodatage.

## Estimation (toutes les 50 ms)

| Élément | Formule (bornée 0–1) |
|---|---|
| Voix `v` | 0,55·`voiceScore` + 0,45·(ancre ou contexte voix) |
| Basses | 0,60·(sub / 0,30) + 0,55·(low / 0,45) |
| Batterie | 0,60·((percussivité − 0,20)/0,45) + 0,40·((onsets/s − 0,40)/2,40) |
| Tonalité | 1 − platitude spectrale |
| Mélodie | [0,40·((présence − 0,05)/0,16) + 0,35·tonalité + 0,25·((mid − 0,30)/0,35)] × (1 − 0,55·`v`) |
| Instruments | [0,45·énergie + 0,35·((mid + high − 0,40)/0,40) + 0,20·tonalité] × (1 − 0,40·`v`) × (1 − 0,35·batterie) |
| Ambiances | 0,50·((air − 0,01)/0,08) + 0,50·(1 − `v`)·faible densité d'onsets |

- Lissage **EMA 0,14** par tick et par élément ; **hystérésis** : un nouveau candidat doit rester dominant `HOLD_MS = 900 ms` (350 ms pour la première estimation) avant de devenir l'élément courant. Un coup de batterie ou une syllabe ne retourne pas le focus.
- `confidence` = 0,34 + 0,36·score principal + 1,5·(score principal − second) ; l'élément principal doit dépasser `MIN_PRIMARY_SCORE = 0,30`.
- **Silence / pause** (`!valid` ou `silenceMs > 1 200 ms`) : confiance ×0,85, aucune nouvelle priorité affirmée.
- Ordre de priorité en cas de quasi-égalité : VOIX > MÉLODIE > INSTRUMENTS > BATTERIE > BASSES > AMBIANCES.

Sortie : `FocusEstimate(primary, secondary, confidence, level, bandFocusAllowed, scores…, reason)`.

## Niveaux de focus

| Niveau | Quand | Ce que l'étage audio fait | Limite |
|---|---|---|---|
| **1 — global** | toujours disponible | panoramique equal-power de tout ce qui est **au-dessus de 180 Hz** (±4,55 dB max) | les basses (< 180 Hz) ne bougent jamais ; la voix réduit le focus |
| **2 — bande de fréquence** | `confidence ≥ 0,60` **et** élément principal MÉLODIE, INSTRUMENTS ou BATTERIE, **hors voix**, **et** moment VERSE / RESUME / INSTRUMENTAL (DREAMSCAPE : « Instrument Journey ») | panoramique de la **seule bande > 2,5 kHz** (split à un pôle) ; basses et bas-médias restent centrés | une bande n'est pas un instrument ; le split à un pôle laisse une fuite en bas-média (mesurée : 8 kHz → −3,1 dB d'équilibre à fond, 1 kHz → −0,3 dB) |
| **3 — séparation de sources** | **non implémenté** | rien | étude seule (§ suivant) |

La protection vocale est prioritaire : sous voix (`ctx.voice`, `voiceAnchor` ou `voiceScore ≥ 0,62`), `bandFocusAllowed = false` et le focus est réduit (voir [DIRECTOR_V025.md](DIRECTOR_V025.md), [CINEMATIC_V025.md](CINEMATIC_V025.md), [DREAMSCAPE_V025.md](DREAMSCAPE_V025.md)).

## Niveau 3 — étude (non intégré)

Une vraie séparation de sources (voix / batterie / basses / autres) demanderait un modèle temps réel embarqué (type U-Net / Demucs distillé, ou séparation par masques spectraux à faible latence) :

- **Coût** : plusieurs centaines de MO par modèle, quelques dizaines à quelques centaines de ms de latence, charge CPU/GPU mobile élevée, batterie et chaleur.
- **Risque qualité** : artefacts de séparation (voix fantômes, souffle musical, pré-écho) — contraires à l'exigence « ne jamais dégrader ».
- **Gouvernance** : licences des modèles et des jeux de données à vérifier (voir `AI_LICENSES*.md`).
- **Décision v0.25** : aucun modèle de séparation n'est embarqué ni appelé. Le niveau 3 reste une étude ; le niveau 2 (bande > 2,5 kHz) est la réponse prudente retenue.

## Limites mesurées / déclarées

- Les scores sont des heuristiques énergétiques : sur des passages ambigus (piano seul, voix douce), l'élément principal peut hésiter ; l'hystérésis 900 ms et la porte de prudence du directeur limitent l'effet plutôt que de risquer un mauvais focus.
- Le focus de bande ne « cible » pas la voix ou la mélodie : il ne touche que des fréquences.
- Aucun test d'écoute réelle.
