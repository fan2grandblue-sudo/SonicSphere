# Audit du moteur spatial v0.23, cause exacte et corrections v0.24

**Objet :** points 1 à 4 de la documentation V0.24 — audit de l'ancien moteur spatial, cause exacte de la spatialisation inaudible, corrections apportées, fonctionnement du nouveau traitement spatial.

**Version :** `0.24.0-alpha01` (versionCode 31) · **Date :** 28 décembre 2026.
**Nature des données :** mesures **hors temps réel en JVM** ; **aucune écoute humaine, aucun test Pixel 6a / Android 16, aucun test instrumenté ni émulateur**. Les mesures v0.23 restent dans [docs/measurements/v023/](measurements/v023/) et n'ont pas été modifiées. Voir [TEST_PROTOCOL_V024.md](TEST_PROTOCOL_V024.md).

---

## 1. Audit de l'ancien moteur spatial (v0.23)

### 1.1 Chaîne inspectée

| Étage | Fichier v0.23 | Rôle dans la spatialisation |
|---|---|---|
| Analyse | `core/smart/MusicEventDetectorV023` | Détecte les événements musicaux (RISE, DROP, BREAK, RESUME, CUT, PHRASE_END, ACCENT, TRANSITION). Ne calcule aucun gain spatial. |
| Décision | `core/stage/CinematicDirectorV023` / `CinematicStageSystem` | Choisit scène, son, mouvement, gain de cue. **Aucun champ de gain spatial** dans `StageCueSpec` v0.23. |
| Transport | `service/EngineHub` | File `stageCueQueue` (≤ 32) : appelle `engine.triggerStageCue(soundOrdinal, movementOrdinal, gain, phase, seed)`. |
| Moteur | `core/engine/EngineCore` | Anneau SPSC → `SpatialStageV023.trigger/render` ; mélange `mixStageBeforeLimiter` avant le limiteur ; télémétrie. |
| Scène | `core/stage/SpatialStageV023` | 8 voix, un `SpatialUnit` par voix, un `ReverbUnit` partagé, plafond de bus 0,34 / 0,32. |
| Panneur | `core/spatial/SpatialUnit` (v0.22) | Panneur **HRTF-lite** : pan égal-puissance borné à `PAN_LIMIT = 0.9`, ITD ≤ 0,45 ms, ombre de tête légère, distance ≤ 4,5 dB. |
| Trajectoires | `core/stage/MovementLibrary` | 41 mouvements ; azimut, élévation, distance, spread, gain. |
| Mixage | `EngineCore.mixStageBeforeLimiter` | Priorité musique : duck, headroom, plafond RMS du bus de scène. |
| Présets | `ArtisticDirector` (`art_motion`) | Seul chemin de « mouvement de la musique » : preset ORBIT_4D, mix ≤ 0,24, souvent bloqué. |
| Réglages | `SmartConfig` | Défauts v0.23 : `BALANCED`, `atmosphereEnabled = false`, `atmosphereStyle = DIRECTOR`. |

### 1.2 Ce que l'audit a trouvé, étape par étape

1. **Où le gain spatial est calculé : nulle part.** En v0.23, il n'existe aucun gain spatial explicite. Le déplacement d'un cue est le produit implicite : `MovementTrajectories.pose()` → `x = sin(azimut)` → `SpatialUnit.process(mono, panL, panR, x, elev, dist, width)` → `pan = x × width × 0,9 × PAN_BED`. Le seul « gain » est le gain de cue (volume). Le diagnostic v0.23 ne montre d'ailleurs aucun gain spatial : il montre le mouvement choisi et le niveau du bus.
2. **Amplitude de mouvement trop faible dès la conception.** Les trajectoires v0.23 bornent l'excursion latérale de la plupart des mouvements à **0,12–0,55** ; `SpatialStageV023` passe en plus un `width` réduit. Avec `PAN_LIMIT = 0,9` et le panneau v0.22, un cue atteint au mieux **≈ 3–9 dB d'ILD**, **≤ 0,45 ms d'ITD** et **≤ 4,5 dB d'atténuation de distance**. C'est mesurable au laboratoire, mais faible à l'oreille, surtout masqué par de la musique.
3. **Le bus de scène est coupé sur musique forte.** `EngineCore.mixStageBeforeLimiter` (v0.23) :
   - `musicPeak ≥ 0,97` → la marge de sécurité est forcée à 1 et **`peakGain = 0`** ;
   - `musicAfter ≥ duckLimit (0,9555)` → **`peakGain = 0`** : le bus de scène est **entièrement mis à zéro** (pas atténué : muet) tant que la musique reste au-dessus du seuil après duck ;
   - le RMS du bus est en plus plafonné à **0,42 × RMS musique**.
   
   Sur les morceaux forts (électro dense, extraits masterisés près de 0 dBFS), ce garde-fou se déclenche et **aucun cue n'est audible**, même quand le directeur en a déclenché et que `stageCuePlayed` l'a compté.
4. **Télémétrie fausse.** `recordStageAfterLimiter` écrivait `stageOutPeak = stageBedPeak` (niveau *avant* application du gain de mixage). Un cue pouvait donc afficher une crête non nulle alors que le bus était muet dans la sortie.
5. **Le seul mouvement « SMART » de la musique est marginal.** Le mouvement de la musique (`ArtisticDirector`, `art_motion` ORBIT_4D) est limité à un mix ≤ 0,24 et désactivé dès que la voix est détectée ou que la confiance est faible : **≈ 1–2 dB** perçus, et jamais sur les morceaux denses.
6. **Défauts et rareté.** Style par défaut `DIRECTOR`, `atmosphereEnabled = false` : en pratique, sans réglage manuel, aucune scène n'est jouée. Les scènes v0.23 sont espacées et les cues sont rares ; l'impression globale est donc « rien ne bouge ».
7. **Défaut de synthèse connexe (hors spatialisation).** `VoiceSynth.pluck()` v0.23 utilisait une rétroaction sur un tampon de 4096 échantillons : la fréquence de la « corde » valait ≈ `sampleRate / 4096` ≈ **12 Hz**, pas la note demandée. `HARP_PLUCK`, `PLUCKED_STRING` et `ARPEGGIO` étaient donc cassés (sons graves/bourdonnants au lieu de cordes pincées). Ce défaut est corrigé en v0.24 (voir [SOUND_LIBRARY_V024.md](SOUND_LIBRARY_V024.md)).

### 1.3 Pourquoi ces causes se cumulaient

Un cue audible exige que **toute** la chaîne le laisse passer : décision → transport → synthèse → panneur → mixage → limiteur. En v0.23 :
- la décision produit un mouvement de faible amplitude ;
- le panneur v0.22 applique une limite de panoramique et une ITD faibles ;
- le mixage annule le bus dès que la musique est chaude ;
- la télémétrie masque cette annihilation ;
- et par défaut le style actif est `DIRECTOR` sans scène.

Augmenter le volume du bus ou la réverbération n'aurait réglé aucun de ces points : le problème n'était pas le volume, mais **l'absence de gain spatial dédié, une amplitude de mouvement trop faible, et un garde-fou de mixage qui mettait le bus à zéro**.

---

## 2. Cause exacte retenue

La spatialisation SMART v0.23 était inaudible parce que **cinq causes se cumulaient** :

| # | Cause exacte | Preuve dans le code v0.23 |
|---|---|---|
| C1 | Aucun gain spatial explicite ; l'excursion réelle d'un cue est limitée à 0,12–0,55 et le panneur v0.22 à `PAN_LIMIT = 0,9` (ILD ≈ 3–9 dB, ITD ≤ 0,45 ms, distance ≤ 4,5 dB). | `MovementLibrary.kt`, `SpatialUnit.kt`, `SpatialStageV023.kt` |
| C2 | **Mise à zéro du bus de scène** sur musique forte : `peakGain = 0` quand `musicPeak ≥ 0,97` ou `musicAfter ≥ 0,9555` ; RMS du bus plafonné à 0,42 × musique. | `EngineCore.kt` `mixStageBeforeLimiter` (v0.23) |
| C3 | Télémétrie trompeuse : `stageOutPeak = stageBedPeak`, donc un cue « rendu » pouvait être muet dans la sortie. | `EngineCore.kt` `recordStageAfterLimiter` (v0.23) |
| C4 | Le seul mouvement de la musique (`art_motion`, ORBIT_4D, mix ≤ 0,24, souvent bloqué) donne ≈ 1–2 dB. | `ArtisticDirector.kt`, `SmartEngine.kt` |
| C5 | Défauts : style `DIRECTOR`, `atmosphereEnabled = false` ; cues rares et espacés. | `SmartConfig` |

S'y ajoute un défaut de qualité sans rapport avec l'espace : `VoiceSynth.pluck()` (fréquence ≈ 12 Hz) cassait trois sons à cordes pincées.

---

## 3. Corrections apportées en v0.24

### 3.1 Vue d'ensemble des changements

| Élément | v0.23 | v0.24 |
|---|---|---|
| Gain spatial par cue | inexistant | **`StageCueSpec.spatialGain`** (0–1), décidé par le directeur, transmis par `EngineHub` → `EngineCore.triggerStageCue(..., spatialGain)` → anneau SPSC → voix. **Gain effectif = `spatialGain × force du style`** (CINEMATIC 0,92 ; DREAMSCAPE 1,0 ; défaut 0,85). |
| Panneur | `SpatialUnit` (v0.22) | **`SpatialPannerV024`** : panoramique égal-puissance pleine échelle avec plancher d'oreille lointaine 7 %, ITD **0,70 ms**, ombre de tête 18 kHz → 1,6 kHz, distance **−11 dB** + filtre d'air 17 kHz → 2,2 kHz, indice d'élévation, indice arrière (LP 3 kHz + réflexion croisée 7 ms). `spatial = 0` → **copie mono exacte**. Lissage 10 ms. |
| Trajectoires | 41 mouvements, excursions 0,12–0,55 | **47 mouvements** (`MovementTrajectoriesV024`) : les 41 + 6 nouveaux (STONE_IN_WATER, CIRCULAR_PROPAGATION, SURROUND_SWEEP, CONVERGENCE_SPIRAL, SPHERE_FRONT_TO_BACK, SPHERE_BACK_TO_FRONT) ; azimut **pleine échelle −1..+1**, élévation, distance, spread, gain 0,55–1, indice arrière. |
| Moteur de scène | `SpatialStageV023` | **`SpatialStageV024`** (interface `StageBus`) : 47 mouvements, gain spatial par voix, plafonds 0,42 (CINE) / 0,40 (DREAM) / 0,36 (défaut), télémétrie `lastSpatialGainRequested`, `lastSpatialGainApplied`, `lastSpatialEnergyPct`, `lastPanSwing`, `lastExcursion`, `lastMaxIldDb`, `lastBalanceDb`. |
| Mixage | headroom annulait le bus ; RMS ≤ 0,42 × musique | **`mixStageV024`** : enveloppe de crête musique (attaque 4 ms / release 250 ms) ; duck lié ≤ 2,5 dB (DREAM) / 2,0 dB (CINE) / 1,5 dB (défaut), attaque 10 ms / release 280 ms ; plafond RMS relatif 0,55 (CINE) / 0,60 (DREAM) / 0,45 (défaut) avec AGC 60 ms / 300 ms, **minimum 0,10** ; garde-fou de crête résiduel qui **n'atténue que la scène** (jamais zéro, plancher 0,10), headroom 0,985. |
| Télémétrie | `stageOutPeak = stageBedPeak` | **`stageOutPeak = stageAppliedPeak`** (crête réellement envoyée au mixage). |
| Compatibilité | — | `EngineCore` garde les deux étages (`stageOld` / `stageNew`) ; `setLegacyStageV023(true)` et `SmartEngine(sr, legacyStageV023 = true)` rejouent l'étage de scène et le directeur v0.23 (`V023StageTest` 10/10, `V023AbComparisonTest` 1/1 verts). Limite : la synthèse partagée des sons a été retravaillée en v0.24, donc rejouer le banc A/B v0.23 donne de légers écarts sur le bus et la sortie (Δ RMS jusqu'à 0,25 dB sur un cas) ; les CSV/WAV publiés dans `docs/measurements/v023/` sont conservés tels quels et font foi pour v0.23. Le chemin DIRECTOR v0.22 n'est pas modifié. |
| Diagnostics | mouvement, son, niveau du bus | profil musical, contexte, compatibilité, son, raison du choix, raison du refus, mouvement, **gain spatial demandé / appliqué**, énergie spatiale mesurée, ILD max, équilibre, niveau de sortie, moteur, état du bus (voir [SMART_CINEMATIC_DIRECTOR_V024.md](SMART_CINEMATIC_DIRECTOR_V024.md)). |

### 3.2 Ce que fait concrètement le nouveau traitement spatial

Pour chaque voix, à chaque sous-bloc de 64 échantillons :

1. `MovementTrajectoriesV024.pose(mouvement, p, phase, out)` calcule azimut, élévation, distance, spread, gain et indice arrière.
2. `x = sin(azimut)` donne la position latérale (−1 = gauche, +1 = droite) ; `spatialAmount = spatialGain × forceStyle`.
3. `SpatialPannerV024.process(mono, panL, panR, n, x, élévation, distance, arrière, spatialAmount)` :
   - `pan = x × spatialAmount` ; gain oreille proche `sqrt((1 ± pan)/2)` avec **plancher de 7 %** pour l'oreille lointaine (pas de silence d'un côté) ;
   - **ITD** : 0,70 ms × |pan|, appliqué à la seule oreille lointaine (ligne à retard de 64 échantillons max, lue par interpolation linéaire) ;
   - **ombre de tête** : filtre passe-bas sur l'oreille lointaine, coupure 18 kHz − 16,4 kHz × |pan| (≈ 1,6 kHz à pan = 1) ;
   - **distance** : `10^(−0,55 × dist)` (−11 dB à dist = 1) et filtre d'air 17 kHz → 2,2 kHz sur les deux oreilles ;
   - **élévation** : basculement spectral (plus d'aigus vers le haut, moins vers le bas) — indice simulé, pas une vraie élévation HRTF ;
   - **arrière** : mélange 55 % d'une version filtrée à 3 kHz + réflexion croisée retardée de 7 ms — **indice arrière simulé**, pas une mesure HRTF ;
   - `spatialAmount → 0` : sortie = copie mono exacte (L = R = entrée, gain unitaire) ; lissage 10 ms de toutes les cibles ; sortie bornée à ±1.
4. Synthèse (`VoiceSynth` v0.24), envoi de réverbération (indépendant de la musique), `ReverbUnit` partagé avec pre-delay 24 ms (CINE) / 38 ms (DREAM) et width 0,96.
5. Plafond doux du bus (genou à 80 % du plafond, `tanh` sur les 20 % restants).
6. `mixStageV024` ajoute le bus à la musique avant le limiteur, avec les règles de priorité musique ci-dessus.

### 3.3 Preuves de non-régression et de gain réel

- `V024StageTest` vérifie le panneur (ILD, ITD, ombre de tête, distance, arrière, élévation, sans clic), la télémétrie (gain demandé / appliqué, énergie spatiale, excursion, ILD), la non-extinction sur musique chaude, les 47 trajectoires, les refus et l'anti-répétition.
- `V024BenchQcTest` mesure le panneur statique (`panner_v024.csv`) et 14 mouvements rendus par le vrai étage à 48 kHz, spatialisation activée **et** désactivée (`spatial_movements.csv`), avec WAV.
- `V024AbComparisonTest` compare, sur 8 extraits réels et 7 mixes de référence, ORIGINAL / DIRECTOR / CINÉMATIQUE / DREAMSCAPE avec spatialisation activée et désactivée (`ab_summary.csv`, `ab_events.csv`).
- Les chiffres mesurés et ce qu'ils prouvent (ou non) sont dans [AB_COMPARISONS_V024.md](AB_COMPARISONS_V024.md) et [docs/measurements/v024/README.md](measurements/v024/README.md).

---

## 4. Limites honnêtes du nouveau traitement spatial

- **Pas de HRTF complète.** Le panneur v0.24 est un **HRTF-lite paramétrique** : ILD, ITD, ombre de tête, distance, indice d'élévation, indice arrière simulé. Aucun jeu de données HRTF mesuré (CIPIC, KEMAR, etc.) n'est utilisé ; **aucune prétention au binaural 3D mesuré**.
- **Avant / arrière et hauteur sont des indices spectraux simulés**, pas des directions réellement restituées : la perception dépend des écouteurs et de l'auditeur.
- **Le banc A/B sous-échantillonne à 24 kHz** (comme la banque v0.21) : les filtres d'air et d'ombre de tête sont bornés par Nyquist (12 kHz). Le panneur réel tourne à 48 kHz (`V024BenchQcTest` mesure à 48 kHz).
- **Aucune écoute humaine n'a été faite.** Les tests JVM démontrent des différences mesurables dans les échantillons, pas la perception. Le protocole [TEST_PROTOCOL_V024.md](TEST_PROTOCOL_V024.md) reste à exécuter sur Pixel 6a / Android 16 avec écouteurs stéréo.
- **Le garde-fou du mixage n'est pas supprimé, il est déplacé** : la musique garde sa priorité ; le bus de scène n'est plus mis à zéro, mais son niveau relatif (duck ≤ 2,5 dB, plafond RMS 0,55–0,60 × musique) reste une décision d'ingénierie, vérifiée par mesures, pas une garantie d'inaudibilité ou d'audibilité subjective.
- **Extrait commercial absent** : « I Really Want to Stay at Your House » n'est pas distribuable ; le contexte « électronique + voix + basses » est testé avec un **substitut synthétique** clairement identifié (`electronic_voice_bass`), plus les extraits réels `electronic_dense` et `wide_stereo_electronic`. Voir [OPEN_SOURCE_V024.md](OPEN_SOURCE_V024.md).
