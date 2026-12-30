# Voice-First Protection — architecture et résultats (v0.31)

## 1. Hiérarchie appliquée

| Priorité | Élément | Traitement V031 |
|---|---|---|
| 1 | **Voix** (noyau sec + bande 180–1400 Hz) | Jamais ciblée en premier. Le noyau sec (dry `dryG·scene`) reste séparé de la couche spatiale wet jusqu'au mix final. Les gestes sont légèrement tempérés quand la voix est présente (`voiceMoveScale` : 0,88 DIRECTOR, 0,82 CINEMATIC/DREAMSCAPE). |
| 2 | **Basses** (bande < 180 Hz) | Aucun boost, aucune coupure statique (`bassTrimDb = 0`). Seul un **tasseur de transitoires** local agit sur les crêtes de la bande basse : plafond 0,88 FS, plancher 0,80 (−1,94 dB max), relâche 120 ms. |
| 3 | **Reste du mix** | `restTrim` lent (plafond 0,86 FS, plancher 0,55, attaque 20 ms / relâche 500 ms), `restMakeup` borné 0,70–1,10, rider RMS 0,80–1,05. En dernier recours seulement (wet au plancher et pic > 1,03 FS), un trim de noyau borné à 1,00 (désactivé par défaut, voir §4). |
| 4 | **Effets spatiaux / immersifs** (orbite, largeur, air, reverb wet) | **Variable d'ajustement n°1** : le garde-fou de saturation réduit d'abord le wet, par blocs, avec un plancher de 0,5 (−6 dB max théorique) et une rampe linéaire par échantillon pour éviter tout clic. |

## 2. Implémentation audio (thread audio, 0 allocation)

Dans `MusicSpatialStageV031.process()` :

1. Séparation dry / wet après le calcul des 3 couches spatiales : `dryRestL/R = dryG·scene`, `wetRestL/R = appOrbit·(orbM+orbH) + appWide·wide + appAir·orbA (+ reverb wet)`.
2. Tasseur basses : mesure le pic de `lowOut` par bloc ; si > 0,88 FS, gain = `0,88/pic` borné à 0,80 ; descente immédiate (le pic du bloc est déjà connu), remontée lissée 120 ms. Gain appliqué aux deux canaux basses uniquement.
3. Garde-fou wet : recherche dichotomique (7 itérations, fonction `mixPeakV031` sans allocation) du `spaceTrim` minimal dans `[0,5 ; 1]` tel que le pic du mélange complet reste ≤ **1,03 FS** (voir [SATURATION_GUARD_V031.md](SATURATION_GUARD_V031.md)). Descente immédiate, remontée lissée 120 ms, rampe linéaire intra-bloc.
4. Rider RMS résout l'énergie de sortie = énergie d'entrée avec le low réellement tassé et le wet réellement réduit ; le noyau sec n'est pas recalculé par le garde-fou wet.
5. Télémétrie : `wetGuardGainDb`, `wetGuardActiveBlocks`, `wetGuardMaxReductionDb`, `coreGuardGainDb`, `bassGuardGainDb`, `bassGuardActiveBlocks`, `bassGuardMaxReductionDb`, `preLimiterPeak`, `estimatedPeak`, `bodyDeltaDb`, `bassBandDeltaDb`.

## 3. Protection « contrôle » : `VoiceFirstProtectionV031`

Classe de contrôle (thread contrôle uniquement, diagnostic et direction). Elle lit la télémétrie V031 et le drapeau `voiceProtect` du directeur (ancre voix ou présence vocale > 0,42), jamais un isolement de source :

- Indicateur conservateur : bande 180–1400 Hz significative (`bodyDeltaDb`, ratio d'énergie) ou `voiceProtect` → voix « détectée » avec confiance plafonnée ; en cas de doute, la protection est appliquée (conservatrice).
- Zone cible : `bodyDeltaDb ∈ [−1,5 ; +2,5] dB`, pas maximal ≤ 4,5 dB.
- Alerte wet si le garde-fou réduit le wet de plus de 1,5 dB ; alerte basses si le tasseur agit de plus de −0,3 dB.
- Le rapport (`VoiceReportV031`) expose `voiceDetected`, `voiceConfidence`, `voiceBandDeltaDb`, `wetGuardDb`, `bassGuardDb`, `voiceSafe`, `bassSafe`, `action`, `reason`.
- **Aucune prétention de séparation de sources** : le noyau sec contient toute la musique sans basses, pas seulement la voix. La « protection voix » est une priorité de mixage (wet d'abord) et un tempérament des gestes, pas un isolement.

Le directeur enrichit `SpatialDirectiveV031` de `voiceAction` ; `SaturationGuardV031` croise `bodyDeltaDb`, `bassBandDeltaDb`, les réductions wet/basses et la GR limiteur.

## 4. Résultats mesurés (JVM 48 kHz, 9 matériaux × 3 modes, 8 s)

Source : [docs/measurements/v031/ab_v031.csv](measurements/v031/ab_v031.csv), [guard_summary_v031.csv](measurements/v031/guard_summary_v031.csv).

| Indicateur (moyenne 9 items) | v0.30 DIR / CINE / DREAM | v0.31 DIR / CINE / DREAM |
|---|---|---|
| Voix p05 (gain bande 300–3400 Hz, dB) | −0,64 / −0,85 / −0,87 | **−0,97 / −1,54 / −1,83** |
| Pas vocal max moyen (dB) | 1,67 / 2,47 / 2,78 | 1,83 / 3,44 / 3,55 |
| Pas vocal max (pire item, dB) | 4,27 / 4,12 / 4,78 | 4,09 / 5,72 / 5,25 |
| Δ bande corps (dB) | +0,02 / +0,02 / +0,06 | −0,18 / −0,20 / +0,02 |
| Réduction wet active (% blocs) | 0 / 0 / 0 | 18,1 / 21,1 / 20,4 |
| Réduction wet : moyenne des minima par item / pire item (dB) | 0 / 0 / 0 | −1,75 / −1,82 / −1,91 ; pire **−6,02** (plancher 0,5) |
| Tasseur basses actif (% blocs, moyenne / pire) | 0 / 0 / 0 | 12,8 (moyenne) ; pire 82,4 sur `brickwall_pop` |

- Le garde-fou wet est **borné à −6,02 dB** (plancher 0,5) ; il atteint ce plancher sur `brickwall_pop` et `electronic_dense` (masters saturés) mais reste autour de −4,5 dB au pire sur `hot_bass_voice`. Il n'agit que sur la couche wet et ne supprime jamais totalement la spatialisation.
- **Point faible assumé** : en CINEMATIC et DREAMSCAPE, la voix varie un peu plus qu'en v0.30 (p05 −1,54/−1,83 vs −0,85/−0,87 dB ; pas max 5,7/5,3 dB). La cause est le mouvement plus ample et plus rapide (orbite, aigu, air) qui déplace de l'énergie hors de la bande 300–3400 Hz, pas une réduction du noyau sec. C'est dans les seuils de sécurité V030 (`voice_step_max < 9 dB`, `voice_p05 > −6,5 dB`) mais **pas encore au niveau de stabilité vocale de V030** : à confirmer/ajuster à l'écoute.
- Cas extrêmes : `electronic_dense` atteint `voice_band_delta_min ≈ −3,7 dB` en CINEMATIC (pire cas du panneau) ; `hot_bass_voice` reste entre −0,05 (DIRECTOR) et −2,48 dB (CINÉMATIQUE) sans baisse artificielle liée aux basses (le tasseur basses n'agit que sur `lowOut`). `brickwall_pop` (master saturé) : le garde-fou wet agit 76,8 % du temps (pire −6,02 dB) ; la voix (p05 −2,93/−3,18/−4,14 dB) reste dans les seuils de sécurité mais est nettement plus variable, la spatialisation est fortement réduite pour protéger la stabilité — limite documentée.

## 5. Basses : ce qui a changé

- Aucune atténuation statique, aucun boost (`bassTrimDb = 0`, `lowOut = LP4(180) + (bassF−1)·LP2(100)`, `bassF = 1`).
- Tasseur de crêtes : plafond 0,88 FS, plancher 0,80 (−1,94 dB), relâche 120 ms, descente immédiate, appliqué uniquement à la bande basse. But : empêcher qu'une crête basse + reste du mix ne déclenche une réduction de 4–6 dB du limiteur sur tout le morceau.
- Effet mesuré : Δ sub moyen −0,2 dB (quasi inchangé), bande basse jamais coupée ; GR limiteur max réduite de 5,37/5,82/6,09 dB (v0.30) à 3,48/3,99/3,91 dB (v0.31) sur le panneau.
- Risque résiduel : sur `brickwall_pop`, le tasseur agit 82,4 % des blocs (crêtes de basses fréquemment > 0,88 FS), avec un minimum de −1,92 dB. Ce n'est pas une coupure statique mais l'effet cumulé sur un master saturé reste à écouter. Sur `powerful_bass` il agit 29,6 % (min −0,66 dB), sur `hot_bass_voice` 3,2 % (min −0,34 dB), ailleurs 0 %.
