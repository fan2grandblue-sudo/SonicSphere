# Spatialisation V0.34 — mouvements, profondeur, convergence, verticalité

## Ce qui change par rapport à V0.33

### 1. Directeur : 27 gestes, 10 nouveaux

`SmartSpatialDirectorV034` conserve le vocabulaire V0.33 (sweeps, arc, orbite, spirale,
figure-8, convergence, dispersion, rassemblement, profondeur, élévation…) et ajoute :

| Geste | Trajectoire (toutes nulles en p=0 et p=1, moyenne nulle) |
|---|---|
| `RAPID_LR` / `RAPID_RL` | 3 demi-cycles rapides (sin 6πp), corps/aigu/air opposés, side ±0,70 |
| `SPIRAL_IN` | spirale + `dist = −0,22·env` (approche), air/elev, réverbe réduite |
| `SPIRAL_OUT` | spirale + `dist = +0,22·env` (éloignement), air/elev, ouverture |
| `ORGANIC` | somme irrégulière de sinus (4π, 6π, 8π, 10π, 12π) sur corps/aigu/air/distance/élévation |
| `CONVERGE_OPEN` | rassemblement (side/width négatifs, distance proche) puis ouverture spatiale |
| `DEPTH_PUSH` / `DEPTH_PULL` | approche / éloignement : distance, air, réverbe, shade pinna |
| `ELEVATE` / `DESCEND` | arcs d'élévation sin³(πp) (indice pinna + tilt), retour à 0 |

Le side boost global passe de 7,5 à **9,0 dB max** ; les plafonds d'azimut et d'élévation sont
relevés (CINEMATIC : az 1,00, elev 0,52, orbit 0,94, wide 0,58 ; DREAMSCAPE : orbit 0,90, wide
0,54 ; DIRECTOR inchangé dans son esprit : az 0,62, elev 0,24). Le wet reçoit 100 % du side
boost ; le cœur dry reçoit un élargissement symétrique partiel (puissance 0,90 du boost, proche
du boost complet appliqué au dry en V0.33) : l'image reste large et dynamique sans recentrer
le signal (le servo de balance final corrige le biais éventuel). Le lissage d'azimut passe de 0,42/0,45 à 0,46/0,48 et
celui de portée de 0,08 à 0,10.

### 2. Échelles de mode (identité renforcée)

| Paramètre | DIRECTOR | CINEMATIC | DREAMSCAPE |
|---|---|---|---|
| `gScale` (amplitude du geste) | 0,68 | 1,16 | 1,03 |
| `baseOrbit / baseWide / baseAirMix` | 0,66 / 0,46 / 0,10 | 0,90 / 0,56 / 0,30 | 0,84 / 0,50 / 0,36 |
| `baseWidth / baseAir / baseRefl` | 0,84 / 0,52 / 0,54 | 0,96 / 0,78 / 0,84 | 0,90 / 0,72 / 0,80 |
| `baseSide` (dB) | 3,6 | 7,2 | 7,0 |
| Durée geste prioritaire | 2,0–2,8 s | 1,0–1,6 s | 1,4–2,2 s |
| Durée geste normal | 3,0–4,8 s | 1,15–2,1 s | 1,9–3,4 s |

- **DIRECTOR** : gestes lents, peu nombreux, scène stable ; vocabulaire naturel (sweeps, arc,
  orbite, profondeur douce).
- **CINEMATIC** : passes rapides (`RAPID_*`), `ALTERNATE`, `DISPERSION`, `CONVERGE_OPEN`,
  `DEPTH_PUSH/PULL`, cycles courts, forte amplitude.
- **DREAMSCAPE** : `ORGANIC`, `SPIRAL_IN/OUT`, `ORBIT_FULL`, `FIGURE8`, `ELLIPSE`, profondeur et
  élévation plus présentes ; pas « CINEMATIC + réverbe ».

### 3. Profondeur multi-indices (`SpatialEngineV034`)

`BinauralExpansionUnitV034` (nouveau, remplace l'unité V0.33) pilote la profondeur par :
- **ITD dépendante de la distance** : 0,48 ms (proche) → 0,72 ms (loin), par couche (corps/aigu/air) ;
- **filtre d'air** : 19 kHz → 3,2 kHz en scène ouverte, 19 kHz → 12 kHz sur la voix protégée ;
- **ombre portée / retard lointain** : pôle à 2,5 kHz et retard 0,22 ms à distance élevée ;
- **gain de distance** : `1/(1 + 0,45·d)` (pas un simple gain : associé aux indices ci-dessus) ;
- **indices pinna** 3,2–5,2 kHz + tilt > 6 kHz pour l'élévation ;
- **compensation de puissance** 1,0 / 0,65 bornée [0,82 ; 1,24] pour l'expansion binaurale.
La réverbe (`reverbDb`) reste pilotée par la politique de pièce V0.30 et contribue au plan
lointain, sans être le seul indice.

### 4. Convergence / dispersion pilotées par la musique

- Geste `CONVERGE_OPEN` : `side = −1,9·sin(2πp)·env` (side boost réduit puis augmenté),
  `width = −0,14·sin(2πp)`, `dist = −0,16·sin(2πp)` → rassemblement puis ouverture.
- `GATHER` / `CONVERGE` / `DIVERGE` / `DISPERSION` existants sont conservés et renforcés.
- Déclenchement par section/transition (BUILD → `GATHER` ou `SPIRAL_IN`, DROP → `DIVERGE`,
  `ALTERNATE` ou `CONVERGE_OPEN`, CHORUS → `DISPERSION`, BREAK → `HOLD`/`GATHER`/`DEPTH_PULL`),
  jamais aléatoire pour les événements de structure ; les gestes normaux sont tirés au sort
  pondérés par mode dans le vocabulaire ci-dessus.

### 5. Élévation et verticalité : ce qui est réellement fait

L'étage sort en **stéréo 2 canaux**. Il n'y a **ni HRTF personnalisée, ni transauralisation, ni
canaux hauts**. L'élévation repose sur des indices spectraux (pins) et une variation conjointe de
distance/air/réverbe, appliqués de façon bornée. C'est une **illusion partielle documentée** :
elle ne donne pas une localisation verticale fiable, en particulier au casque non mesuré. Aucun
canal ni bruit n'est ajouté. Voir `docs/LIMITS_V034.md`.

## Préservation du signal

- Aucun bruit, texture ou son décoratif n'est ajouté ; seul le signal musical est transformé.
- Voix : le garde de mouvement ralentit l'azimut médian (`voiceMoveSlow`, τ 0,45 s, réduction
  max 0,18) quand la voix est détectée ; les wet voix/aigu ne sont jamais atténués par le gardien.
- Basses : hors scène spatiale, 0 dB ; l'apprivoiseur reste sélectif sur les transitoires.
- Transitoires : limiteur look-ahead 64 échantillons (attaque 0,5 ms), garde-fou wet déclenché
  au-dessus d'un headroom de 1,03 (réduction de la texture seule, voix/aigu intacts jusqu'au
  plancher 0,55), limiteur de repos 0,92 FS.

## Tests et mesures

- `V034SpatialTest.spatialMotionDepthAndModeIdentity` : 8 matériaux × 3 modes, V0.33 vs V0.34,
  mesures sur le signal final (excursion/vitesse de pan, side, corrélation, azimut, variation de
  distance et d'élévation, vocabulaire de trajectoires, identité des modes).
  CSV : `docs/measurements/v034/spatial_v034.csv`.
- `V034AbComparisonTest` : 192 rendus, CSV `docs/measurements/v034/ab_v034.csv`.
- `V034StageTest` : bornes du servo, garde de mouvement voix, reset, passthrough bit-exact.
- Résultats : voir `docs/AB_COMPARISONS_V034.md`. Aucune écoute humaine ; les mesures ne
  remplacent pas une validation perceptive sur Pixel 6a.
