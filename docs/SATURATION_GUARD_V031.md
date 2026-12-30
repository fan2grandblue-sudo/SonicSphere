# Garde-fou de saturation et de distorsion (v0.31)

## 1. Objectif et principe

Surveiller et prévenir la saturation **avant** que le limiteur moteur n'ait à réduire fortement tout le morceau. Ordre d'action appliqué dans `MusicSpatialStageV031` (thread audio) :

1. **Réduire localement la couche spatiale wet** (orbite + largeur + air + reverb wet) — variable d'ajustement prioritaire.
2. **Tasser localement les transitoires de basses** (bande < 180 Hz uniquement, borné −1,94 dB) — jamais une baisse statique des basses.
3. Trim lent du reste du mix (`restTrim` plafond 0,86 FS, `restMakeup` max 1,10, rider max 1,05) — déjà en place, conservé.
4. Trim de noyau sec borné (voir §4) — pratiquement désactivé par défaut.
5. **Limiteur look-ahead 0,97** d'`EngineCore` — dernier recours seulement.

Le limiteur ne doit pas compenser un mauvais calibrage : le garde-fou de l'étage maintient le pic pré-limiteur sous **1,03 FS**, laissant au limiteur une réduction typique de 0–3,5 dB au lieu de 4–6 dB.

## 2. Seuils et justification

| Seuil | Valeur | Justification |
|---|---|---|
| Cible de crête pré-limiteur `STAGE_HEADROOM` | **1,03 FS** | Le limiteur aval garantit 0,97 FS sans écrêtage (`clampedSamples = 0`). Une cible antérieure à 0,94 FS faisait intervenir le garde-fou wet sur 26–94 % des blocs dès qu'un morceau dépassait modestement 0,94, supprimant la spatialisation ; 1,03 FS intercepte les vraies excursions de saturation (au-delà de l'unité) tout en laissant le limiteur travailler modérément. |
| Plancher de trim wet `SPACE_TRIM_FLOOR` | **0,5** (−6 dB) | Le wet ne peut jamais être totalement supprimé par le garde-fou : la spatialisation est réduite, pas anéantie. Un plancher 0,0 dégradait l'immersion et la voix sur les masters chauds. |
| Attaque / relâche wet | descente immédiate par bloc, remontée τ = 120 ms | Le pic du bloc est connu avant le mix ; une descente lissée laisserait passer la crête. La rampe linéaire intra-bloc évite les clics ; la remontée lente évite le pompage. |
| Tasseur basses plafond / plancher | **0,88 FS** / **0,80** (−1,94 dB) | Agit sur les crêtes de la bande basse avec au plus ~2 dB de réduction ; ne coupe jamais les basses en continu (relâche 120 ms). Un plafond 0,80 déclenchait 60–94 % du temps sur les masters denses. |
| Pic estimé inter-échantillon `INTERSAMPLE_WARN / HARD` | **0,99 / 1,02 FS** | Estimation conservatrice par moyenne des échantillons adjacents (pas un vrai true-peak 4×) ; au-dessus de 1,0 FS un dépassement inter-échantillon est probable. |
| GR limiteur `LIMITER_GR_WARN / HARD` | **3,0 / 5,0 dB** | Une crête musicale normale demande < 1–2 dB ; > 3 dB signale une source déjà saturée ou un étage mal calibré ; > 5 dB est le niveau où la dynamique et la voix payent. |
| Δ bande voix / basses `WARN / HARD` | **−1,5 / −3,0 dB** | Tolérance de variation musicale de ±1,5 dB ; au-delà de −3 dB le timbre/la présence est menacé. |
| `REST_PEAK_CEIL`, `RMS_MAX_GAIN`, `MAKEUP_MAX` | 0,86 ; 1,05 ; 1,10 | Réduction du budget de gain du reste du mix pour que le limiteur n'ait plus à corriger un niveau surévalué (V030 : 1,06 ; 1,20 ; 1,50). |

Ces seuils sont **diagnostiques et correctifs dans l'étage** ; `SaturationGuardV031` (thread contrôle) ne modifie pas l'audio, il qualifie l'état (`OK`, `VIGILANCE`, `ALERTE`) et le responsable.

## 3. Télémétrie et transparence

`StageTelemetryV031` expose en plus de V030 :

- `wetGuardGainDb` (gain wet appliqué, dB), `wetGuardActiveBlocks`, `wetGuardMaxReductionDb` ;
- `coreGuardGainDb` (trim de dernier recours du noyau sec) ;
- `bassGuardGainDb`, `bassGuardActiveBlocks`, `bassGuardMaxReductionDb` ;
- `preLimiterPeak` (crête échantillon pré-limiteur), `estimatedPeak` (estimation inter-échantillon par moyenne des voisins) ;
- `bodyDeltaDb`, `bassBandDeltaDb` (écarts de bande voix/corps et basses).

`SpatialDirectiveV031` ajoute `wetGuardDb`, `bassGuardDb`, `saturationStatus`, `voiceAction`. `AudioQualityGuardianV031` expose `wetDuckDb`, `bassGuardDb`, `estimatedPeak`, `saturationStatus` dans `GuardianReportV031` et dans le texte `checks`.

`SaturationGuardV031.evaluate(telemetry, limiterGrDb)` produit `SaturationReportV031` :

- `evaluated`, `ok`, `preLimiterPeak`, `estimatedPeak` ;
- `wetDuckActivePct`, `wetDuckMaxDb`, `bassTamerActivePct`, `bassTamerMaxDb` ;
- `limiterGrDb`, `voiceBandDeltaDb`, `bassBandDeltaDb` ;
- `responsible` : « wet spatial (orbite/largeur/air/reverb) + crêtes du mix », « transitoires de basses », « limiteur moteur (source déjà chaude) » ou « aucun » ;
- `status` : `OK`, `VIGILANCE`, `ALERTE`.

## 4. Trim de noyau sec (dernier recours, désactivé en pratique)

Prévu dans le code (`coreGuard`, fonction `mixPeakV031`, télémétrie `coreGuardGainDb`) pour le cas où le wet est déjà au plancher et où le pic dépasse encore 1,03 FS. En V0.31, `CORE_GUARD_FLOOR = 1,0` : le trim est **inactif** car les essais montraient qu'un trim du noyau sec à −3 dB dégradait la voix (`bodyDeltaDb` jusqu'à −3 dB) sur `hot_bass_voice`. Le limiteur aval absorbe le résidu de crête (low + reste simultanés). Cette décision est cohérente avec la hiérarchie : on ne réduit pas la voix pour éviter le limiteur.

## 5. Résultats mesurés (9 matériaux × 3 modes, 8 s, 48 kHz)

Source : [docs/measurements/v031/guard_summary_v031.csv](measurements/v031/guard_summary_v031.csv), [ab_v031.csv](measurements/v031/ab_v031.csv).

| Indicateur (moyenne 9 items) | v0.30 DIR / CINE / DREAM | v0.31 DIR / CINE / DREAM |
|---|---|---|
| GR limiteur moyenne (dB) | 1,27 / 1,36 / 1,38 | **0,88 / 0,97 / 0,99** |
| GR limiteur max (pire item, dB) | 5,37 / 5,82 / 6,09 | **3,48 / 3,99 / 3,91** |
| Crête de sortie max | 0,970 | 0,970 |
| Écrêtage dur (échantillons) | 0 | **0** |
| Blocs avec garde-fou wet actif | 0 % | 18,1 / 21,1 / 20,4 % |
| Réduction wet : moyenne des minima / pire item | — | −1,75 / −1,82 / −1,91 dB ; pire **−6,02 dB** (plancher 0,5) |
| Blocs avec tasseur basses actif | 0 % | 12,8 % (moyenne) ; pire 82,4 % (`brickwall_pop`, min −1,92 dB) |
| Crête pré-limiteur max (pire item) | non instrumentée | 1,54 FS (`brickwall_pop`) |
| Statut saturation (contrôle) | non instrumenté | `VIGILANCE` sur masters chauds, `OK` sur les autres |

- GR limiteur max par item (v0.30 → v0.31, DIRECTOR / CINEMATIC / DREAMSCAPE) : `brickwall_pop` 3,89/3,87/4,00 → **2,81/2,96/2,76 dB** ; `electronic_dense` 5,37/5,82/6,09 → **3,48/3,99/3,91 dB** ; `hot_bass_voice` 2,06/2,42/2,28 → **1,66/1,75/2,21 dB** ; `structured_track`, `calm_piano`, `dynamic_pop`, `instrumental_groove` : 0 dB avant comme après. La GR n'augmente sur aucun item en V031.
- **Limites** : la crête pré-limiteur peut encore atteindre **1,54 FS** (`structured_track` v0.30 ; en V031 : 1,408 FS max sur `hot_bass_voice` CINÉMATIQUE, 1,236 sur `brickwall_pop`) et le limiteur la ramène à 0,970 ; le garde-fou n'est donc pas un limiteur de crête absolu. L'estimation inter-échantillon est une approximation par moyenne (pas un oversampling 4×). Sur les masters saturés, le garde-fou wet agit sur une majorité de blocs (**76,8 %** sur `brickwall_pop`, 68–75 % sur `electronic_dense`, pire −6,02 dB), ce qui réduit fortement l'immersion : compromis assumé de la hiérarchie, à valider à l'écoute.
