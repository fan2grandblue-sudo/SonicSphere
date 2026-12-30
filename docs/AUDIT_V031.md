# Audit technique préalable — Sonic Sphere v0.31

Date : 30 décembre 2026 (UTC). Référence : v0.30.0-alpha01 publiée (`main` `7a801c4`), branche de travail `v0.31.0-alpha01`.
Les anciens fichiers V030 et antérieurs n'ont pas été modifiés ; V031 vit dans de nouveaux fichiers et remplace V030 uniquement dans le câblage `EngineHub` → `SmartEngine` → `EngineCore`.

## 1. Chemin audio réel en v0.30

`EngineHub` construit `SmartEngine` avec `enableSpatialV030 = true`. À chaque tick de contrôle (64 ms), `SmartEngine` appelle `SmartSpatialSystemV030.update()` :

`DetectorSnapshot` + `AnalysisMetrics` + `MusicalContextV024` → `MusicAnalysisEngineV030` (intelligence) → `SmartSpatialDirectorV030` (direction artistique, gestes) → `AudioQualityGuardianV030` (gardien technique) → `SpatialDirectiveV030`.

Le directeur pousse la directive dans `EngineCore.setMusicSpatialV030()`. Le thread audio exécute alors, dans l'ordre (`EngineCore.process`) :

1. couches spatiales utilisateur ;
2. **`MusicSpatialStageV030.process()`** (étape 2b, avant espace/stéréo/dynamique) ;
3. étages espace/stéréo/dynamique, **limiteur look-ahead 0,97** (prédictif quand V030 est actif) ;
4. sortie.

Boucle de retour : `EngineHub` relit `engine.musicSpatialTelemetryV030()` et l'injecte dans `smart.spatialTelemetryV030`, lu au tick suivant par le directeur et le gardien. La télémétrie est donc **retardée d'un tick** (64 ms), ce qui est acceptable pour des paramètres lents mais pas pour un garde-fou censé anticiper un pic.

Le score `SSSCORE 2` (`SpatialScoreAnalyzerV030`, `SpatialScoreV030`) est chargé pour le morceau courant et suivi par `ScoreFollower` ; il n'agit que comme **indice non contraignant** quand la section temps réel est incertaine ou concordante.

## 2. Composants V030 audités

### 2.1 `MusicSpatialStageV030`

- Crossover **LR4 180 Hz** (2 biquads passe-haut pour la scène, 2 passe-bas pour les basses, somme plate) et split aigu **HP4 1,4 kHz**. Basses : `lowOut = LP4(180) + (bassF−1)·LP2(100)`, `bassTrimDb = 0` en pratique (aucun boost, aucune atténuation statique).
- **3 `SpatialUnit`** : corps (`STEREO_KEEP_MID 0.84`, ITD max 0,45 ms), aigu (`0.84`, ITD 0,45 ms), air contre-phase (`0.90`, ITD 0,45 ms). `SpatialUnit` est dans `core/spatial/Spatial.kt` (V030, non modifié).
- Mix : `wetP = orb² + larg² + air²`, `dryG = sqrt(1 − wetP)`, normalisation `wetNorm`.
- `restTrim` : trim de crête de la couche sans basses, plafond 1,06, plancher 0,55, attaque 20 ms / relâche 500 ms.
- `restMakeup` : auto-niveau RMS de la couche spatiale sur mémoire longue 1,5 s, bornes 0,70–1,50, τ 0,8 s.
- Rider RMS exact (énergie de sortie = énergie d'entrée), bornes 0,86–1,20, τ 0,5 s, porte de programme.
- `ReverbUnit` : wet seulement, gate par section/mode (`roomDepthFor`), −60 dB = off, queue tenue à l'arrêt, reset après silence.
- Aucun plafond dur interne : la sortie flottante peut dépasser 1,0 et c'est le limiteur qui garantit 0,97.

### 2.2 `SmartSpatialDirectorV030`

- **15 gestes** : `HOLD`, `SWEEP_LR`, `SWEEP_RL`, `ARC`, `ORBIT_CW`, `ORBIT_CCW`, `SPIRAL`, `FIGURE8`, `CONVERGE`, `DIVERGE`, `GATHER`, `DISPERSION`, `DEPTH`, `ORIENTATION`, `ALTERNATE`. Enveloppe `sin²(πp)`, fondu 350 ms, shape sans composante continue sur l'azimut.
- Scheduler : déclencheurs de transition/section/score, priorités, cooldown 1,8 s (priorité) / 2,2 s (score), durées 2,8–7,8 s (CINE), 3,4–8,2 s (DREAM), 4,8–8,8 s (DIRECTOR).
- Plages V030 : DIRECTOR orbite ≤ 0,60, az corps ≤ 0,34, aigu ≤ 0,62 ; CINE orbite ≤ 0,74, az ≤ 1,00 ; DREAM orbite ≤ 0,78, az corps ≤ 0,86.
- Protection voix V030 : `voiceProtect` (ancre voix ou présence > 0,42) réduit les mix orbite/largeur et l'az corps (×0,45), mais **pas l'azimut aigu/air**.
- Reverb Room : DIRECTOR 0–0,28, CINE 0–0,82, DREAM 0–0,92 selon section.

### 2.3 `AudioQualityGuardianV030`

Gardien **technique uniquement** : urgence seulement si sortie non finie ou > 2,5 FS ; les drapeaux musicaux (largeur, corps, basses) sont diagnostiques et ne réduisent pas la scène. Trim plancher 0,70. Sur le banc V030 : 0 % de trim, 0 % de veto.

### 2.4 `Limiter` (`Dynamics.kt`)

Limiteur look-ahead avec `predictiveAttack` activé par `EngineCore` quand V030 est actif. Il n'écrête pas (`clampedSamples = 0`) mais peut réduire fortement les masters déjà saturés (GR max mesuré V030 : 5,37 / 5,82 / 6,09 dB selon le mode sur le panneau V031 rejoué ; 6,58 dB sur le panneau V030 complet).

### 2.5 Intelligence musicale et SSSCORE2

`MusicAnalysisEngineV030` (14 sections + UNKNOWN, 10 transitions, 11 émotions, 8 instruments) est conservé tel quel en V031 : il est déjà jugé fiable et suffisamment testé. Le score `SSSCORE 2` (checksum FNV-1a 64, import v1) reste le même format ; V031 le consomme via `SmartSpatialSystemV031.loadScore()`.

## 3. Limites architecturales identifiées (causes de l'immersion insuffisante)

1. **Plafond d'excursion du `SpatialUnit`** : `PAN_BED = 0,25`, `PAN_LIMIT = 0,90`, ITD max 0,45 ms, head shadow 18 → 6 kHz, atténuation de distance max ≈ −4,5 dB. À pan maximal, l'oreille opposée conserve ≈ 33 % du mid : l'image reste collée au centre. Un simple gain de mix ne change pas ce plafond.
2. **Lit de mixage dry/wet** : `dryG = sqrt(1 − wetP)` laisse une composante centrale non spatialisée qui masque le déplacement ; avec des gestes de faible amplitude, l'azimut appliqué reste petit (moyenne |az| V030 : 0,06–0,16).
3. **Amplitudes et vitesses bridées par le directeur** : plages d'azimut corps 0,34 / 0,86 / 1,00, slew 0,14–0,16 par tick (≈ 2,2/s), gestes de 2,8–8,8 s, cooldowns 1,8–2,2 s. Les gestes rapides et les trajectoires riches (orbite complète, spirales, ellipse, avant/arrière) n'existent pas ou sont trop lents.
4. **Répertoire partagé** : les trois modes puisent dans les mêmes 15 gestes avec des pondérations proches ; DIRECTOR et CINEMATIC partagent balayages, arc, convergence, divergence, profondeur, orientation.
5. **Garde-fou absent au niveau de l'étage** : V030 n'a aucun garde-fou de saturation *avant* le limiteur ; le `restTrim` agit sur 20 ms et le limiteur encaisse le reste. Quand le limiteur réduit 4–6 dB, la dynamique et la voix payent.
6. **Protection voix non hiérarchique** : V030 réduit des paramètres de mix (orbite, largeur, corps) mais 1) pas l'air/aigu, 2) pas les transitoires de basses, 3) pas de priorité explicite « wet d'abord, voix ensuite ». La voix peut fluctuer quand les basses et la spatialisation s'additionnent.
7. **Basses non tassées à l'étage** : `bassTrimDb = 0` est conservé (règle : ne pas baisser les basses), mais aucune gestion des crêtes de basses n'existe avant le limiteur ; sur les masters chauds, les crêtes basses + reste déclenchent le limiteur.
8. **Télémétrie incomplète** : ni crête pré-limiteur, ni pic inter-échantillon estimé, ni gain de garde wet/basses, ni blocs d'intervention. Le garde-fou V031 devait donc être instrumenté.

## 4. Régressions et acquis v0.27 → v0.30

| Version | Acquis | Limites / régressions |
|---|---|---|
| v0.27 | Premier SMART unifié, 32 modes, directeurs | Spatialisation peu intense ; mix additif sous-niveau |
| v0.28 | `MusicSpatialStageV028` LR4 180 Hz, `SpatialUnit` + aigu, mix en puissance, side/makeup/rider, 3 identités mesurées | Trim global et clamps qui pompaient voix/basses ; veto-neutre ; réverb coupée ; pas de gardien hiérarchique |
| v0.29 | Stabilité (plus de trim global, réverb stable, queue tenue), intelligence 3 niveaux, SSSCORE 1 | Spatialisation encore discrète ; 10 gestes ; modes proches ; pas de garde-fou de saturation à l'étage |
| v0.30 | 3e couche air, 15 gestes zéro-centrés, Reverb off réel, limiteur prédictif, intelligence 14 sections, SSSCORE 2, gardien technique | Plafonds `SpatialUnit` et amplitudes toujours trop discrets ; modes CINE/DREAM proches ; GR limiteur encore 5–6 dB sur masters chauds ; pas de protection voix/basses hiérarchique |

**Conservé en V031** : crossover LR4 180 Hz et split HP4 1,4 kHz, passthrough bit-exact à l'arrêt, aucun son ajouté, basses sans boost/cut statique, Reverb Room réellement éteignable avec queue tenue, limiteur prédictif, intelligence V030, format SSSCORE 2, anciens presets 3D/4D/8D/16D/360 intacts.

## 5. Décisions d'architecture V031

- **Nouveaux fichiers seulement** : `MusicSpatialStageV031.kt`, `SpatialEngineV031.kt` (`BinauralExpansionUnitV031`), `SmartSpatialDirectorV031.kt`, `AudioQualityGuardianV031.kt`, `VoiceFirstProtectionV031.kt`, `SaturationGuardV031.kt`. Anciens fichiers V030 inchangés.
- **Unité binaurale élargie** : `PAN_BED 0,06`, `PAN_LIMIT 0,985`, ITD max 0,65 ms, head shadow 15,5 → 3,5 kHz, absorption d'air 19 → 4,2 kHz, atténuation de distance max ≈ −5,3 dB, élévation ±0,55, lissage 22 ms. Ce n'est **pas** une HRTF mesurée ; aucun son n'est ajouté.
- **Étage** : séparation explicite **noyau sec** / **couche wet spatiale** (orbite + largeur + air + reverb) avant le mix final ; garde-fou de saturation qui réduit d'abord le wet, puis (si nécessaire) le reste du mix, en gardant les basses et le noyau voix comme priorités ; `restTrim` plafond 0,86, `restMakeup` max 1,10, rider max 1,05 ; tueur de transitoires de basses borné (−1,94 dB max, relâche 120 ms) ; constantes de temps de paramètres 90 ms.
- **Directeur** : 20 gestes (+ `ORBIT_FULL`, `ELLIPSE`, `SPIRAL_UP`, `SPIRAL_DOWN`, `FRONT_BACK`), vocabulaires et pondérations distincts par mode, vitesses et plages relevées, durées raccourcies, protection voix qui tempère aussi les gestes, champs de diagnostic supplémentaires (`modeProfile`, `spatialIntensity`, `wetGuardDb`, `bassGuardDb`, `saturationStatus`, `voiceAction`).
- **Câblage** : `EngineHub` active `enableSpatialV031 = true` et désactive V030 ; `EngineCore` ajoute `setMusicSpatialV031`, la branche de traitement prioritaire `d31` et active le limiteur prédictif si V030 **ou** V031 est en attente (les chemins ≤ V029 gardent le limiteur historique).
- **Version** : `versionCode 38`, `versionName 0.31.0-alpha01`.
