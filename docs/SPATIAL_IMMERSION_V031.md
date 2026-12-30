# Immersion spatiale, mouvements et différenciation des modes (v0.31)

## 1. Nouvelle calibration de l'étage

### 1.1 `BinauralExpansionUnitV031` (`SpatialEngineV031.kt`)

Remplace `SpatialUnit` (V030, non modifié) pour les trois couches du stage V031. Même principe paramétrique « HRTF-lite » (ILD, ITD, ombre de tête, absorption d'air, élévation), sans allocation et sans son ajouté, mais des plages élargies :

| Paramètre | `SpatialUnit` V030 | `BinauralExpansionUnitV031` | Effet |
|---|---|---|---|
| `PAN_BED` (lit constant oreille opposée) | 0,25 | **0,06** | L'oreille opposée descend beaucoup plus bas |
| `PAN_LIMIT` | 0,90 | **0,985** | Excursion latérale quasi complète |
| ITD max (retard oreille opposée) | 0,45 ms | **0,65 ms** | Indice interaural plus lisible |
| Ombre de tête (passe-bas oreille opposée) | 18 000 → 6 000 Hz | **15 500 → 3 500 Hz** | Timbre plus directionnel |
| Absorption d'air (distance) | 18 000 → 7 500 Hz | **19 000 → 4 200 Hz** | Profondeur plus marquée |
| Atténuation de distance max | ≈ −4,5 dB | **≈ −5,3 dB** | Distance plus perceptible |
| Gain d'élévation | 0,30 | **0,55** | Inclinaison spectrale plus nette |
| Lissage des paramètres | 35 ms | **22 ms** | Gestes rapides plus nets |

Validation unitaire : sinus 440 Hz mono panné à droite, rapport d'énergie oreille droite/gauche **342** (V031) contre **15,5** (V030), soit ×22. Ce n'est pas une HRTF mesurée : aucun avant/arrière réel n'est revendiqué au-delà des indices distance/timbre/niveau.

### 1.2 Étage `MusicSpatialStageV031`

- Conservation du crossover **LR4 180 Hz**, du split **HP4 1,4 kHz**, des 3 couches (corps 180–1400 Hz, aigu > 1400 Hz, air contre-phase), de la largeur, de la reverb gate.
- **Séparation dry / wet** : `dryRest = dryG·scene` (noyau sec central) et `wetRest = appOrbit·(orbM+orbH) + appWide·wide + appAir·orbA (+ reverb)` sont conservés séparément jusqu'au mix final ; le garde-fou peut réduire le wet sans toucher le noyau.
- **Lissage des paramètres** : `PARAM_TAU_S` 150 → **90 ms** (les gestes rapides ne sont plus étouffés).
- **Budget de gain recalibré** : `REST_PEAK_CEIL` 1,06 → **0,86** ; `MAKEUP_MAX` 1,50 → **1,10** ; `RMS_MAX_GAIN` 1,20 → **1,05** ; rider 0,80–1,05. Objectif : moins de crêtes pré-limiteur, donc moins de réduction du limiteur, sans gain global plus élevé.
- `STEREO_KEEP` : 0,70 / 0,68 / 0,82 (V030 : 0,84 / 0,84 / 0,90) ; `HRTF_AIR` 0,96.
- Aucun boost, aucune saturation, aucun bruit, aucune réverbération permanente.

### 1.3 Nouveaux gestes (20 au total)

| Geste | Trajectoire | Forme (extraits) |
|---|---|---|
| `SWEEP_LR`, `SWEEP_RL` | balayage rapide gauche → droite / inverse | corps `±sin(2πp)`, aigu décalé 0,35 rad, air contre-phase, côté ±0,4 |
| `ARC` | arc | corps 0,82, aigu 0,90 décalé, air −0,85, distance 0,10 |
| `ORBIT_CW`, `ORBIT_CCW` | cercles | corps `sin`, aigu +1,0 rad, air +2,0 rad, distance 0,14 cos, élévation 0,14 |
| `ORBIT_FULL` | **orbite complète** (nouveau) | corps `sin`, aigu +2π/3, air +4π/3, distance/élévation/côté en quadrature |
| `ELLIPSE` | **orbite elliptique** (nouveau) | corps 0,94 sin, aigu −0,72 sin, air 0,92 cos, côté 0,65 cos |
| `SPIRAL` | spirale | corps/aigu/air en phases croissantes |
| `SPIRAL_UP`, `SPIRAL_DOWN` | **spirales ascendante / descendante** (nouveaux) | 2 tours corps/aigu/air, élévation ±0,22, distance ±0,14, côté ±0,60 |
| `FIGURE8` | huit | double fréquence, phases croisées |
| `FRONT_BACK` | **voyage avant ↔ arrière** (nouveau) | distance ±0,26, air 0,60, corps 0,58, aigu −0,55, élévation 0,10 |
| `CONVERGE`, `DIVERGE`, `GATHER`, `DISPERSION` | convergence / divergence / rassemblement / dispersion | distance, air, côtés opposés |
| `DEPTH`, `ORIENTATION`, `ALTERNATE`, `HOLD` | profondeur, changement d'orientation, alternance rapide G↔D, maintien | — |

Chaque geste est normalisé, commence et finit à 0 (`env = sin²(πp)`), avec azimut de valeur moyenne nulle sur le cycle. Les gestes sont **synchronisés aux sections/transitions** par le scheduler (et par le score quand il est suivi).

## 2. Directeur `SmartSpatialDirectorV031`

### 2.1 Vitesses et durées

| Paramètre | V030 | V031 |
|---|---|---|
| Slew orbite / largeur / air (par tick 64 ms) | 0,040 / 0,040 / 0,025 | **0,055 / 0,055 / 0,040** |
| Slew azimut corps / aigu | 0,140 / 0,160 | **0,240 / 0,260** |
| Slew élévation / distance / côté | 0,040 / 0,040 / 0,50 dB | **0,070 / 0,060 / 0,80 dB** |
| Fondu de geste | 350 ms | **220 ms** |
| Cooldown priorité / score | 1 800 / 2 200 ms | **1 400 / 1 800 ms** |
| Durée priorité DIR / CINE / DREAM | 3,0–4,2 / 2,0–3,1 / 2,6–3,8 s | **2,6–3,7 / 1,3–2,15 / 1,8–2,85 s** |
| Durée normale DIR / CINE / DREAM | 4,8–7,8 / 2,8–4,8 / 3,4–6,2 s | **3,8–6,1 / 1,7–3,15 / 2,3–4,35 s** |

### 2.2 Trois identités réellement distinctes

| | DIRECTOR | CINEMATIC | DREAMSCAPE |
|---|---|---|---|
| Vocabulaire | balayages, arc, cercles, convergence/divergence, profondeur, ellipse, maintien — **jamais** le répertoire spectaculaire | balayages, arc, convergence/divergence, rassemblement/dispersion, alternance, orientation, orbite complète, huit, spirale montante, avant/arrière | orbites complètes, ellipse, spirales (montante, descendante, classique), huit, avant/arrière, profondeur, dispersion |
| Amplitude de geste `gScale` | 0,76 (×0,88 si voix) | **1,14** (×0,82 si voix) | 0,96 (×0,82 si voix) |
| Plafonds orbite / az corps / az aigu / az air | 0,68 / 0,52 / 0,78 / 0,86 | 0,90 / 1,00 / 1,00 / 1,00 | 0,86 / 0,94 / 1,00 / 1,00 |
| Base orbite / largeur / air | 0,62 / 0,44 / 0,11 | **0,82 / 0,50 / 0,25** | 0,78 / 0,46 / 0,33 |
| Base élévation max | 0,18 | **0,42** | 0,36 |
| Réverb Room (profondeur) | 0–0,24 (max drop/climax) | 0–0,78 | 0–0,95 |
| Durées | les plus longues et posées | les plus courtes et rapides | intermédiaires, organiques |
| Mapping de section | ARC/ORBIT_CW/HOLD | DISPERSION, ALTERNATE, GATHER, FIGURE8, CONVERGE, ORIENTATION | ORBIT_FULL/ELLIPSE, FIGURE8/ELLIPSE, SPIRAL, SPIRAL_UP, DEPTH |

`modeProfileName()` expose `DIRECTOR_PRECISION`, `CINEMATIC_AMPLITUDE`, `DREAMSCAPE_ORGANIC` ; `spatialIntensity` résume l'intensité combinée orbite/largeur/air/azimut.

## 3. Résultats mesurés (9 matériaux × 3 modes × 2 versions, 8 s, 48 kHz)

Source : [mode_differences_v031.csv](measurements/v031/mode_differences_v031.csv), [ab_v031.csv](measurements/v031/ab_v031.csv).

| Indicateur (moyenne 9 items) | v0.30 DIR / CINE / DREAM | v0.31 DIR / CINE / DREAM |
|---|---|---|
| Azimut moyen |az| | 0,063 / 0,157 / 0,144 | **0,072 / 0,163 / 0,149** |
| Azimut max moyen | 0,156 / 0,403 / 0,363 | **0,185 / 0,505 / 0,477** |
| Orbite moyenne | 0,552 / 0,653 / 0,726 | **0,594 / 0,786 / 0,760** |
| Largeur moyenne | 0,314 / 0,325 / 0,309 | **0,338 / 0,380 / 0,348** |
| Air moyen | 0,056 / 0,136 / 0,213 | **0,088 / 0,199 / 0,280** |
| Changements de geste / 8 s | 4,56 / 5,78 / 4,67 | **4,89 / 6,22 / 6,00** |
| Durée moyenne d'un geste (s) | 1,85 / 1,41 / 1,86 | 1,86 / **1,30** / **1,40** |

Exemples par matériau :
- `structured_track` : CINE az 0,176 → 0,173 (stable) mais orbite 0,664 → **0,805**, air 0,133 → **0,195**, 5 → **7** changements de geste ; DREAM az 0,169 → **0,179**, orbite 0,752 → 0,794, air 0,216 → **0,284** ; DIRECTOR az 0,080 → **0,090**, orbite 0,559 → 0,605.
- `calm_piano` : CINE az 0,110 → 0,112, orbite 0,656 → **0,779** ; DREAM az 0,099 → **0,119** ; DIRECTOR az 0,042 → 0,047.
- `dynamic_pop` : CINE az 0,167 → **0,188** ; `instrumental_groove` : CINE 0,092 → **0,125** ; `melancholic_nocturne` : CINE 0,113 → **0,151**.
- `powerful_bass` (sans voix) : CINE az 0,248 → 0,268, DREAM 0,239 → 0,275, DIRECTOR 0,109 → 0,142.

Différenciation des modes en V031 (moyennes 9 items) :
- **CINEMATIC vs DIRECTOR** : |az| 0,163 vs 0,072 (**×2,26**), az max 0,505 vs 0,185, orbite 0,786 vs 0,594, air 0,199 vs 0,088, gestes plus rapides (1,30 s vs 1,86 s) et vocabulaire propre (ALTERNATE, DISPERSION, GATHER, ORIENTATION, SPIRAL_UP…). Test dédié : CINEMATIC utilise ≥ 2 gestes exclusifs, DIRECTOR n'en utilise aucun, orbite CINE > DIRECTOR ×1,15.
- **DREAMSCAPE vs CINEMATIC** : même amplitude d'azimut (0,149 vs 0,163) mais **air 0,280 vs 0,199 (+41 %)**, orbite 0,760, vocabulaire plus organique (ORBIT_FULL, ELLIPSE, spirales, FIGURE8), gestes plus longs (1,40 s vs 1,30 s), 6,00 vs 6,22 changements. Le test vérifie ≥ 2 gestes organiques de plus que CINEMATIC et une couche air ≥ ×1,20.
- **DIRECTOR** reste maîtrisé : +14 % d'azimut, +8 % d'orbite, aucun geste spectaculaire, durées inchangées.

## 4. Évaluation honnête

- L'immersion **mesurée** augmente surtout par l'orbite (+7 à +21 %), l'air (+32 à +57 %), la largeur, la vitesse des gestes et la richesse des trajectoires ; l'azimut moyen augmente modérément (+3 à +14 % sur 9 items) car le garde-fou wet et le budget de gain limitent les crêtes.
- Sur `structured_track`, l'azimut CINEMATIC reste quasi égal à V030 ; le gain vient de l'orbite, de l'air et du rythme des gestes. **Aucune écoute humaine n'a été réalisée** : « perceptible en A/B » n'est pas prouvé, seulement soutenu par ces mesures et les WAV fournis.
- WAV A/B (48 kHz PCM 16 bits, niveau égalisé) : `docs/measurements/v031/wav/bench_*_v030_*` vs `bench_*_v031_*` (structured_track, hot_bass_voice, electronic_dense ; 21 fichiers).
