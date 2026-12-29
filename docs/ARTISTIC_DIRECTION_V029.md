# Direction artistique v0.29 — gestes expressifs guidés par la musique

Code : `SmartSpatialDirectorV029.kt` (960 lignes) ; tests : `V029IntelligenceTest.gesturesAreSlowModeDependentAndFollowTransitions`, `V029BenchQcTest.modesAndGesturesDifferAndStaySmooth`. **Aucune écoute humaine** : les différences décrites sont mesurées, pas entendues.

## 1. Principe

La v0.28 animait la scène avec des **oscillations sinusoïdales continues** (orbite, bascule, souffle) : mouvement permanent mais « mécanique », identique du début à la fin. La v0.29 ajoute une **grammaire de gestes** : des épisodes courts (quelques secondes) qui ont un **début, une forme et une fin**, choisis selon l'état musical (section, transition, énergie, moment), liés en fondu, et **synchronisés aux transitions** détectées par `MusicAnalysisEngineV029`.

Aucun son n'est ajouté : les gestes ne pilotent que les mêmes quantités physiques que la v0.28 (poids d'orbite et de largeur, azimuts corps/aigu dont ITD, side boost, distance/élévation, réverbération dans `ReverbUnit` sans basses).

## 2. Les 10 gestes (`GestureKindV029`)

| Geste | Libellé affiché | Forme (ce que font les commandes) |
|---|---|---|
| `HOLD` | tenue | Scène stable, aucun mouvement de geste (les oscillations lentes de base du style continuent, très atténuées) |
| `SWEEP_LR` | balayage gauche → droite | Traversée latérale rapide et lisible : azimut corps + aigu de −1 → +1 sur la durée, avec montée/descente d'un côté puis de l'autre (orbite/largeur suivent légèrement) |
| `SWEEP_RL` | balayage droite → gauche | Idem en sens inverse |
| `ARC` | arc | Traversée en arche : azimut latéral + léger voyage de profondeur (distance), retour au centre en fin de geste |
| `CONVERGE` | convergence | Les deux plans (corps et aigu) partent des côtés opposés et **se rejoignent au centre** ; largeur d'orbite réduite au centre, réverbération légèrement plus présente à l'arrivée |
| `DIVERGE` | divergence | L'inverse : les plans **s'écartent** du centre vers les côtés ; side boost et largeur augmentent |
| `DEPTH` | voyage de profondeur | Distance/élévation : la scène s'éloigne puis revient (profondeur, air, réflexions, réverbération) avec un léger balancement latéral |
| `ORIENTATION` | changement d'orientation | Rotation du plan aigu (azimut aigu opposé au corps, ITD cohérent) : la « perspective » tourne sans que la voix ne soit déplacée |
| `SPIRAL` | spirale | Cercle : azimut et profondeur en quadrature (cos/sin) — un tour lent, la profondeur et le côté tournent ensemble |
| `FIGURE8` | huit | Deux boucles latérales en huit (sin/cos déphasés), la plus complexe des trajectoires |

Chaque geste est évalué par une fonction pure `GestureOut(azCorps, azAigu, depth, width, side, …)` lissée par un fondu de **350 ms** (`GESTURE_BLEND_MS`) à chaque changement ; la fin d'un geste revient vers HOLD avant le suivant ; l'azimut appliqué est borné par les plafonds du style et la mobilité de la voix (×0,55 corps).

## 3. Poids et durées par style (`gestureTable`)

| Style | Durée d'un geste | Amplitude | Gestes et poids |
|---|---|---|---|
| **DIRECTOR** — naturel, équilibré | 6–11 s | ×0,78 | HOLD .16 · SWEEP_LR .24 · SWEEP_RL .24 · ARC .16 · CONVERGE .12 · DIVERGE .08 |
| **CINEMATIC** — ample, mis en scène, expressif | 3,5–7 s | ×1,0 | HOLD .04 · SWEEP_LR .17 · SWEEP_RL .17 · ARC .10 · CONVERGE .19 · DIVERGE .23 · ORIENTATION .10 |
| **DREAMSCAPE** — libre, organique, Reverb Room stable | 4–9 s | ×1,0 | **Calme** : ARC .35 · DEPTH .30 · SWEEP_LR .15 · SPIRAL .20 ; **sinon** : SWEEP_LR .09 · SWEEP_RL .09 · ARC .16 · FIGURE8 .23 · SPIRAL .19 · DEPTH .16 · DIVERGE .08 |

Lecture : DIRECTOR privilégie les **balayages lents et la tenue** ; CINEMATIC privilégie les **convergences/divergences et changements d'orientation** (drame, mise en scène) ; DREAMSCAPE privilégie les **trajectoires organiques et complexes** (huit, spirale, profondeur, arc), jamais les gestes trop « droits », et bascule sur un sous-ensemble calme quand le moment est calme.

## 4. Synchronisation musicale

- Un geste **prioritaire** peut être imposé par une transition (`BUILD_UP`, `DROP`, `BREAK`, `RELEASE`, `CLIMAX_ENTRY`, `VOICE_IN`) ou une section forte, avec un choix par style (ex. DROP → convergence en CINEMATIC, tenue en DIRECTOR, profondeur en DREAMSCAPE ; BREAK → convergence/tenue/profondeur ; etc. — table `priorityGesture`).
- **Anti-jitter** : cooldown de 1,8 s (`PRIORITY_COOLDOWN_MS`) **et** `nowMs − gStartMs ≥ 1 200 ms` : un geste fraîchement commencé n'est jamais coupé par une détection.
- Hors priorité, le prochain geste est tiré selon les poids du style, avec une durée aléatoire dans la plage du style ; un geste **ne se répète pas indéfiniment** (tirage pondéré, HOLD fréquent en DIRECTOR).
- **Pas de rotation mécanique permanente** : pas de sinusoïde continue dominante ; le mouvement est fait d'épisodes séparés par des tenues (HOLD) ; en DIRECTOR, `bascule latérale`/`orbite` de base sont fortement atténuées pendant un geste (le geste remplace le mouvement de fond).
- **Porte et observation** : `gate = (0,50 + 0,50·confiance du moment)·obsRamp` ; `obsRamp` passe de 0,55 à 1 une seule fois par morceau après 800 ms d'observation (`OBSERVATION_MS`) ; plancher de porte : le directeur ne « s'éteint » jamais complètement tant que la musique joue (pas de neutre).
- **Réverbération stable** : DIRECTOR bornée à `min(revDb, −11 dB)` ; DREAMSCAPE garde sa Reverb Room ouverte (jamais coupée par un geste — la réverbération ne change qu'en douceur, et les paramètres physiques ne sont appliqués qu'au silence, voir [AUDIO_STABILITY_V029.md](AUDIO_STABILITY_V029.md)) ; récupération rapide après un silence.

## 5. Différences mesurées entre styles (banc, 10 matériaux × 12 s, `modes_v029.csv`)

| Indicateur | DIRECTOR | CINEMATIC | DREAMSCAPE |
|---|---|---|---|
| Side boost moyen | 2,25 dB | 3,33 dB | **3,71 dB** |
| Δ side (vs source) | +2,59 pt | +4,00 pt | **+4,62 pt** |
| Azimut appliqué moyen | 0,071 | 0,180 | **0,235** |
| Azimut appliqué max (moyenne des max) | 0,148 | 0,518 | **0,658** |
| Corrélation de sortie | 0,65 | 0,59 | **0,57** |
| Réverbération moyenne | −14,5 dB | −12,5 dB | **−10,9 dB** |
| Changements de gestes (12 s) | 4,1 | **4,8** | 3,7 |
| Types de gestes distincts | 2,7 | **3,6** | 2,6 |
| Durée moyenne d'un geste | 4,5 s | 3,1 s | 4,4 s |

- **CINEMATIC > DIRECTOR** : side boost sur 10/10 matériaux, |az| max sur 10/10, Δ side sur 10/10.
- **DREAMSCAPE > DIRECTOR** : |az| max sur 10/10, side boost ≥ DIRECTOR sur 10/10, réverbération plus présente (moy. −10,9 vs −14,5 dB) sur tous les matériaux.
- **DREAMSCAPE vs CINEMATIC** : DREAMSCAPE élargit et bouge un peu plus, avec une réverb. plus forte ; CINEMATIC change plus souvent de geste et utilise plus de types (convergence/divergence/orientation). Sur `structured_track`, CINEMATIC enchaîne 8 gestes (dont 3 changements d'orientation, 2 divergences, 2 convergences), DREAMSCAPE 5 (profondeur, spirale 12 s, huit, arc), DIRECTOR 7 (balayages, divergences, convergences, tenues).
- **Suivi des transitions** (test d'intelligence, `structured_track`) : les 3 styles déclenchent un geste cohérent avec le DROP (divergence/spirale/huit entre 8,5 et 12 s) et avec le BREAK (convergence/tenue/profondeur entre 28 et 33 s).
- **Douceur** : pas max de l'azimut appliqué < 0,35 par tick (64 ms) ; gestes ≥ 1,0 s (hors extrémités tronquées de l'extrait) ; durée moyenne ≥ 2,0 s ; réverbération toujours > −22 dB pendant la musique (min mesuré −17,0 dB).

## 6. Limites

- **Aucune écoute** : impossible de dire si les gestes « tombent juste » ou si CINEMATIC/DREAMSCAPE sont assez distincts à l'oreille ; les écarts mesurés (side, azimut, réverb) sont réels mais leur perception n'est pas vérifiée.
- Les gestes sont dans le plan horizontal (azimut) + profondeur/élévation légère : pas de vraie élévation HRTF (modèle d'indices paramétrique, pas de HRTF mesurée).
- Les gestes durent 3,5–11 s : sur un extrait de 12 s, un seul geste peut apparaître (ex. `brickwall_pop` DIRECTOR : 1 geste de 12 s) ; l'évaluation des enchaînements repose sur `structured_track` (36 s) uniquement.
- La synchronisation dépend du classifieur heuristique : sur le morceau synthétique, le break est détecté avec ~2 s de retard, donc le geste prioritaire correspondant aussi.
- Aucune mesure sur appareil ; latence de la chaîne de contrôle (bloc 256 à 48 kHz ≈ 5,3 ms) non mesurée bout en bout.
