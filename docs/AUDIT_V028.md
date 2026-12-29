# Audit v0.28 — « SONIC SPHERE V0.28 — AUDIBLE SPATIALIZATION BREAKTHROUGH »

**Date :** 29 décembre 2026 (UTC) · **Branche :** `v0.28.0-alpha01` (depuis `main` `047e014`) · **Statut :** pré-release de test, **non validée à l'écoute**.
**Documents liés :** [DSP_DIAGNOSTICS_V028.md](DSP_DIAGNOSTICS_V028.md) · [SPATIAL_ENGINE_COMPARISON_V028.md](SPATIAL_ENGINE_COMPARISON_V028.md) · [SMART_ARCHITECTURE_V028.md](SMART_ARCHITECTURE_V028.md) · [AB_COMPARISONS_V028.md](AB_COMPARISONS_V028.md) · [TEST_REPORT_V028.md](TEST_REPORT_V028.md).

> **Portée et honnêteté.** Cet audit s'appuie sur (1) la lecture du code réellement exécuté en v0.27 (`MusicSpatialStageV027`, `SmartSpatialDirectorV027`, `AudioQualityGuardianV027`, `EngineCore`, `Modes.paramsFor`, `SpatialUnit`, `ImmersiveUnit`, `ReverbUnit`) et en v0.28 ; (2) le banc v0.27 (14 matériaux, 24 kHz) ; (3) le **nouveau banc v0.28** (`V028AbComparisonTest`, 20 matériaux × 11 configurations, 48 kHz, `docs/measurements/v028/`). **Aucune écoute humaine n'a été faite** ; « Hikaru Nara » et « I Really Want to Stay at Your House » ne sont pas disponibles et **n'ont pas été testés** ; aucun Pixel 6a / Android 16. Les chiffres disent ce que le signal devient, **pas** ce que l'oreille perçoit : les critères d'acceptation « à l'écoute » restent **non validés** (voir §6).

## 1. Constat de départ

Le retour utilisateur sur v0.27 est un échec du critère principal : spatialisation sans intensité, trois modes quasi indistinguables, mouvements annoncés inaudibles, anciens presets beaucoup plus puissants. Les mesures v0.27 expliquent ce constat sans le contredire :

| Mesure v0.27 (14 matériaux, 24 kHz) | DIRECTOR | CINEMATIC | DREAMSCAPE | Ancien 8D |
|---|---|---|---|---|
| Gain de side moyen | +0,44 pt | +1,42 pt | +1,80 pt | +9,0 pt (v0.28) |
| Balayage d'équilibre L/R (large bande) | 6,3 dB | 8,4 dB | 9,6 dB | 22–23 dB |
| ITD appliqué max corps / aigu | **0 / 0 µs** | 75 / 205 µs | 196 / 299 µs | orbite propre |
| Azimut appliqué max corps / aigu | **0 / 0** | 0,28 / 0,63 | 0,72 / 0,92 | — |
| Résidu niveau égalisé entre modes | dir\|cin −12,3 dB · dir\|dre −10,7 dB · cin\|dre −9,5 dB | | | |
| Veto du gardien (moyenne / max) | 0,97 / 5,3 % | 0,91 / 5,3 % | 0,89 / 5,9 % | 0 % |

Autrement dit : en v0.27, **DIRECTOR était immobile** (azimut et ITD nuls), **le côté n'était pas élargi** (au mieux +1,8 pt), et les trois modes ne différaient que par des quantités internes faibles. Les résidus entre modes « paraissaient » bons (−10 dB) parce qu'ils mesuraient des petites différences de mélange, pas une spatialisation audible.

## 2. Audit des anciens modes (refait au banc v0.28, 48 kHz, 20 matériaux)

Détail du pipeline et des algorithmes : [SPATIAL_ENGINE_COMPARISON_V028.md](SPATIAL_ENGINE_COMPARISON_V028.md). Synthèse mesurée (moyennes sur 20 matériaux, `ab_summary_v028.csv`) :

| Config (mode réel) | Chaîne exécutée | Δ side | Balayage | ΔRMS | Δ sub 20–100 Hz | Corr. | Ce qui se voit |
|---|---|---|---|---|---|---|---|
| `3d` (`SPATIAL_3D`) | `SpatialUnit` 0,60 statique + `ImmersiveUnit` 0,65 + `ReverbUnit` 0,10 + `CrossfeedUnit` 0,25 | **−0,20 pt** | 3,8 dB | −0,67 dB | −0,14 dB | 0,80 | quasi rien de plus que l'original (le seul « élargissement » mesuré est +24 dB de largeur normalisée sur les sources mono) |
| `4d` (`MOTION_4D`) | `SpatialUnit` en orbite 0,11 Hz (rayon 0,70, HRTF 0,55) + `HaasUnit` 0,12 + limiteur 0,97 | **+7,87 pt** | **22,0 dB** | **−2,95 dB** | **−2,08 dB** | 0,49 | rotation lente du **mix entier**, basses comprises |
| `8d` (`ORBIT_8D`) | `SpatialUnit` en orbite 0,18 Hz (rayon 1,0, HRTF 0,65) + `ReverbUnit` 0,10 + `CrossfeedUnit` 0,15 | **+9,13 pt** | **23,1 dB** | **−3,01 dB** | **−2,20 dB** | 0,43 | idem, plus marqué |
| `16d` (`MULTILAYER_16D`) | 4 × `SpatialUnit` (0,07/0,13/0,21/0,31 Hz, mix 32/25/18/16 %) + `ReverbUnit` 0,08 | +0,49 pt | 11,2 dB | −3,68 dB | −2,64 dB | 0,78 | 4 couches, mais perte de niveau |
| `atmos_360` (`IMMERSIVE_360`) | `ImmersiveUnit` 1,0 + `CrossfeedUnit` 0,08 + `ReverbUnit` 0,06 | +2,48 pt | 4,2 dB | −2,85 dB | −2,47 dB | 0,69 | largeur + air, **statique** |
| `reverb_room` (`REVERB`) | `ReverbUnit` 0,35 (room 0,72, damping 0,38, prédélai 18 ms) | +2,45 pt | 5,6 dB | **+0,97 dB** | **+0,39 dB** | 0,69 | queue, pas de mouvement |
| `binaural` (`BINAURAL`) | `SpatialUnit` 1,0 (HRTF 1,0, pan centre) + `ReverbUnit` 0,08 | −1,93 pt | 3,9 dB | −1,98 dB | −1,49 dB | 0,87 | plus étroit |

**Réponse à la question centrale (pourquoi les anciens modes sont perceptibles) :** ils appliquent un **geste spatial massif, non compensé** — rotation du morceau entier (orbite + ITD + ombre de tête, **basses incluses**), side porté de 5,3 % à 13–14,5 %, balayage d'équilibre de 22–23 dB, corrélation abaissée à 0,43–0,49 — **au prix d'une baisse de niveau de 3 dB et d'un creusement du sub de 2,1–2,2 dB**. `3D`, `360/Atmos` et `Reverb` ne sont pas « puissants » : ils perdent du niveau (2,5–2,9 dB) pour +2,5 pt de side.

## 3. Audit de la chaîne v0.27 → causes réelles (mesurées sur le code et par sondes)

Chaque cause a été reproduite par une sonde JVM (`V028TraceTest`, supprimé depuis) avant d'être corrigée. Détail des corrections : [DSP_DIAGNOSTICS_V028.md](DSP_DIAGNOSTICS_V028.md).

| # | Défaut v0.27 | Preuve | Correction v0.28 |
|---|---|---|---|
| 1 | **Faux crossover « HP8 180 Hz »** : 4 biquads HP identiques cascadeés au lieu d'un LR4 | −9,4 dB à 196 Hz sur la fondamentale voix, +2,4 dB vers 300 Hz ; `low = entrée − scène` culminait à **1,10 FS pour 0,88 FS d'entrée** ; les fondamentales voix partaient dans la voie de basses | **LR4 180 Hz** : scène = 2 biquads HP, bas = 2 biquads LP, somme plate |
| 2 | **Mix additif avec remplacement partiel** (`dry = 1 − orbite − largeur`, somme 1,5–1,7) et couches wet 3–5 dB sous leur envoi | Rider RMS saturé à son plafond 1,30 ; perte de niveau sur les masters forts ; toute la compensation reposait sur le rider | **Mix en puissance** : `wetP = orb² + largeur²`, `dryG = sqrt(1 − wetP)`, poids normalisés si `wetP > 1` |
| 3 | **Niveau de la couche spatiale dépendant de la corrélation** | `dry + wet` s'additionnent de façon cohérente près du centre (+2 à +3 dB) : sur `heavy_bass`, la voix montait de **+4,3 dB** et le corps de +3,0 dB (bascule d'égalisation) ; le rider, aveugle car le total est dominé par les basses, ne corrigeait pas | **Auto-level du « rest »** : la couche spatiale complète (sec + orbite + largeur + réverb + side boost) est ramenée au RMS de la scène (gain borné 0,3–3,0, τ 120 ms) |
| 4 | **Rider RMS inexact** (rapport `inSceneRms / restRms`, ignorant la phase entre `low` LR4 et `rest`) | Perte de 1–2 dB sur les matériaux à énergie proche de 180 Hz | **Rider exact** : racine positive de `lowTot + 2g·crossTot + g²·restTot = inTot2`, borné 0,65–1,45, τ 0,25 s |
| 5 | **Le côté n'était pas traité** | +0,44 pt de side en DIRECTOR v0.27 | **Étage de largeur** : le side `(L−R)/2` de la couche **sans basses** est multiplié par +2,8 / +4,2 / +4,6 dB (max appliqué mesuré 2,64–4,60 dB) |
| 6 | **Cibles latérales trop basses** (azimut corps 0,28–0,32 max) et absence de mouvement en DIRECTOR | ITD corps ≤ 75 µs en CINEMATIC, 0 en DIRECTOR ; azimut 0 en DIRECTOR | Voix ×0,55 (corps) / ×0,90 (aigu) au lieu de ×0,58/×0,85 mais **plafonds relevés** : DIRECTOR az corps 0,22 (×0,70 voix) / aigu 0,42 ; CINEMATIC corps ≤ 0,80 / aigu ≤ 1,0 ; DREAMSCAPE ≤ 1,0. DIRECTOR reçoit un balancement réel à 0,060 Hz |
| 7 | **Directeur qui se taisait** : `!valid && (silence || silenceMs ≥ 1500 || rmsDb < −55)` | Passages calmes et batteries espacées neutralisés **40 à 70 % du temps** ; 62–110 ticks trimés sur 221 en v0.27 ; mesures sur le bruit de fond / la queue de réverb | **Porte de silence dédiée** : `quietMs` n'incrémente que sous **−68 dBFS**, neutre seulement après **600 ms** continus ; sinon la scène reste active |
| 8 | **Faux vetos du gardien** | Sauts de samples sur des transitoires de bruit amplifiés → veto (et non le gardien lateral) ; RMS/corps mesurés sur les fins de phrase | Saut **relatif à la source** : `maxJump > max(1,8 ; 1,5·inJump + 0,20)` ; deltas RMS/corps/basses mesurés sur les blocs de programme uniquement (`inRms > 0,10 × enveloppe 8 s`) |
| 9 | **Peak trim qui pompait** | `low` et `rest` partagent 180–300 Hz : le trim de `rest` seul sautait de 1,00 à 0,40 selon l'azimut | **Peak guard lisse sur le mix réel** : attaque 6 ms / relâche 220 ms, plancher 0,30, plafond dur 0,998 par bisection |
| 10 | **Mode `atmos_360`** | Le dépôt n'a aucun moteur Atmos : `IMMERSIVE_360` couvre « Dolby Atmos » et « 360 » (non certifié Dolby) | Conservé tel quel, documenté comme non-Dolby |

## 4. Décisions d'architecture v0.28

| Décision | Justification |
|---|---|
| **Nouvel étage `MusicSpatialStageV028`** (étape 2b d'`EngineCore`, avant le limiteur 0,97 inchangé ; v0.27 conservé intact) | Ne pas casser v0.27 ; comparaison directe des deux étages ; 0 allocation, stéréo en place, passthrough bit-exact à l'arrêt |
| **Réutiliser les moteurs existants** : `SpatialUnit` ×2 (corps 180 Hz–1,4 kHz ; aigu > 1,4 kHz, `STEREO_KEEP` 0,84, `HRTF` 1,0, ITD ≤ 0,45 ms), `ImmersiveUnit` (largeur/air/réflexions), `ReverbUnit` (sans basses, wet = `reverbDb` + 0,9/2,6/2,9 dB) | Ce sont les algorithmes des anciens modes ; v0.28 les pilote plus fort et plus proprement |
| **Tout le morceau hors basses** est spatialisé (scène LR4 > 180 Hz) ; basses = `lowOut` séparé (LP4 180 + coupure Bass Intelligence ≤ 1,5 dB sur LP2 100 Hz, jamais de boost) | La voix et les instruments reçoivent ILD/ITD/ombre de tête ; les basses restent indépendantes |
| **Side boost sur la couche sans basses** (2,8 / 4,2 / 4,6 dB, max 9) | Récupérer la largeur des 4D/8D sans toucher au grave |
| **Directeur v0.28** : DIRECTOR orbite 0,46–0,60, largeur 0,36–0,42, side 2,8 dB, az corps ≤ 0,22 (voix ×0,70) / aigu 0,42, 0,060 Hz ; CINEMATIC orbite 0,52–0,66, largeur 0,36–0,44, side 4,2 dB, az corps ≤ 0,80 / aigu ≤ 1,0 (voix ×0,55 / ×0,88), balancement 0,068 Hz + 2ᵉ harmonique aigu, souffle 0,050 Hz, distance 0,46–0,70, élévation ≤ 0,18 ; DREAMSCAPE orbite 0,52–0,68, largeur 0,32–0,44, side 4,6 dB, az ≤ 1,0 (voix ×0,55 / ×0,90, jamais verrouillée), deux sinusoïdes en ratio doré 0,125 Hz, élévation 0,20, distance 0,47–0,60 | Trois signatures distinctes en **quantités appliquées** : DIRECTOR naturel mais mobile, CINEMATIC ample et basculant, DREAMSCAPE mobile et enveloppant |
| **Gardien v0.28** (nouvelle classe) : seuils `RMS 2,2 / corps 3,5 / basses 1,8 dB`, side souple 28 % / dur 44 %, corrélation souple 0,18 / plancher 0,00, marges 7/13 et 0,12/0,25, dérive 4,0/6,5 dB (seulement si |az| ≤ 0,12), saut relatif à la source, veto 450 ms, 3 souples → neutre 450 ms ; **un drapeau de largeur seul ne veto jamais** | Protéger sans neutraliser : veto moyen 0,06 / 0,80 / 1,37 %, max 1,1 / 5,9 / 11,7 % (20 matériaux) |
| **Télémétrie honnête** : demandé (directeur) → appliqué (étage) → mesuré (sortie réelle) | « Actif » n'est plus confondu avec « audible » |

## 5. Résultats mesurés v0.28 (banc 20 matériaux, 48 kHz)

| Indicateur (moyenne 20 matériaux) | v0.27 (14 matériaux) | **v0.28 DIRECTOR** | **v0.28 CINEMATIC** | **v0.28 DREAMSCAPE** | 4D / 8D v0.28 |
|---|---|---|---|---|---|
| Δ side (pt) | +0,44 / +1,42 / +1,80 | **+2,83** [0,25 ; 6,71] | **+4,18** [0,30 ; 11,15] | **+5,04** [0,30 ; 11,85] | +7,87 / +9,13 |
| Largeur normalisée (gain) | — | +31,1 dB | +32,5 dB | +33,3 dB | +36,2 / +37,0 dB |
| Balayage L/R large bande | 6,3 / 8,4 / 9,6 dB | 5,88 dB | 7,13 dB | 7,56 dB | 21,97 / 23,11 dB |
| ITD max corps / aigu (moyenne) | 0 / 0 · 75 / 205 · 196 / 299 µs | **85 / 177 µs** | **203 / 294 µs** | **195 / 299 µs** | (orbite interne) |
| ITD traversant 0 (corps / aigu) | — | 20/20 · 20/20 | 20/20 · 20/20 | 20/20 · 20/20 | — |
| ΔRMS | −1,11…+1,12 dB | −0,25 dB [−1,29 ; +0,14] | −0,29 dB [−1,35 ; +0,08] | −0,33 dB [−1,37 ; +0,04] | **−2,95 / −3,01 dB** |
| Δ sub 20–100 Hz | −0,83…+0,02 dB | −0,40 dB [−0,94 ; +0,01] | −0,40 dB [−1,06 ; +0,14] | −0,47 dB [−1,06 ; 0,00] | **−2,08 / −2,20 dB** |
| Corrélation mono | — | 0,68 | 0,62 | 0,59 | 0,49 / 0,43 |
| Résidu niveau égalisé dir\|cin / dir\|dre / cin\|dre | −12,3 / −10,7 / −9,5 dB | **−10,69 / −11,15 / −10,10 dB** | | | |
| Veto moyen / max | 0,97 / 5,3 % | 0,06 / 1,10 % | 0,80 / 5,90 % | 1,37 / 11,70 % | — |
| Actif (minimum par matériau) | ≥ 86,9 % | 89,2 % | 89,2 % | 87,2 % | — |

Lecture : **SMART v0.28 rend réellement le geste spatial** — side ×1,4 à ×1,9 par rapport à v0.27, ITD et azimuts non nuls dans les trois modes (y compris DIRECTOR), mouvements qui traversent 0 sur les 20 matériaux — **sans** la perte de niveau ni le creusement du grave des 4D/8D, et sans bascule d'égalisation (corps −1,48…+0,73 dB, voix −1,27…+1,49 dB, sub ≥ −1,06 dB, jamais boosté).

## 6. Critères d'acceptation bloquants — état honnête

| Critère | Preuve mesurée | Statut |
|---|---|---|
| 1. Spatialisation perceptible vs original | Δ side +2,83 / +4,18 / +5,04 pt, +31–33 dB de largeur, swing +2,6 / +3,8 / +4,2 dB, ITD réels, résidu brut +0,19 / +0,28 / +0,47 dB | **Mesures : oui. Écoute : non testée → non validé** |
| 2. Trois modes différenciables à l'écoute | résidus niveau égalisé **−10,69 / −11,15 / −10,10 dB** (≤ −5,5 dB sur 20/20, 20/20, 17/20) ; mais DREAM ↔ CINEMATIC restent proches en amplitude (balayage corps 7,74 vs 7,82 dB, ITD corps 195 vs 203 µs) et ne diffèrent nettement que par le side (+0,86 pt), l'aigu (+0,26 dB de swing), l'élévation (0,20 vs 0,11), la réverbération (−8,1 vs −9,1 dB) et la trajectoire (0,125 Hz composite vs 0,068 Hz) | **Partiel — non validé sans écoute** |
| 3. Capacités des anciens modes comprises et exploitées | à intensité comparable (anciens 4D/8D à 0,40–0,60) : CINEMATIC balayage 6,50 vs 7,23 dB (ratio 0,89), DREAMSCAPE 6,97 vs 6,73 dB (1,03), side +4,26 / +5,35 vs 2,00 / 1,78 pt, largeur +3,3 / +4,9 dB, **sans** la perte de 1,4 dB ; DIRECTOR reste volontairement plus léger (ratio 0,62, side 2,29 vs 1,78 pt) | **Oui pour CINE/DREAM ; DIRECTOR assumé plus doux ; non validé à l'écoute** |
| 4. Mobilité réellement perceptible | ITD corps/aigu jusqu'à 96/187 (DIR), 276/331 (CINE), 241/352 µs (DREAM) ; azimut appliqué 0,21/0,42, 0,61/0,74, 0,54/0,78 ; traversées de zéro 20/20 ; spans moyens 162/342, 364/493, 330/500 µs | **Mesures : oui. Perception : non testée** |
| 5. Qualité musicale | ΔRMS ≥ −1,37 dB (masters 0 dBFS : peak guard, trim min 0,59–0,82) ; sub ≥ −1,06 dB, jamais boosté ; corps −1,48…+0,73 dB ; voix −1,27…+1,49 dB ; crête ≤ −0,26 dBFS ; TP estimé ≤ −0,05 dBTP ; corrélation ≥ −0,12 ; saut ≤ 1,94 ; aucun ajout de silence | **Mesures : oui. Écoute : non testée** |
| 6. Preuves | 25 WAV 48 kHz PCM16 + 5 CSV + README dans `docs/measurements/v028/`, 20 matériaux, 2 comparaisons (A niveau égalisé, B intensité comparable) | **Fourni** — les WAV sont de vrais rendus du moteur ; « Hikaru Nara » / « I Really Want to Stay at Your House » **non testés** |

## 7. Limites déclarées

1. **Aucune écoute humaine** : toutes les affirmations d'audibilité sont des **hypothèses étayées par des mesures**, pas des faits perçus.
2. **DREAMSCAPE vs CINEMATIC** : l'écart d'amplitude est faible (le corps de DREAMSCAPE balance même un peu moins : 7,74 vs 7,82 dB, et l'ITD corps 195 vs 203 µs) ; la distinction repose sur le side, l'aigu, l'élévation, la réverbération, la distance et la forme de la trajectoire. C'est le point le plus fragile du critère 2.
3. **DIRECTOR vs 4D/8D à pleine intensité** : DIRECTOR reste très loin du balayage brut des 4D/8D (5,9 vs 22–23 dB) ; c'est voulu, mais un utilisateur habitué à 8D peut le trouver encore discret.
4. **Masters à 0 dBFS** (`electronic_dense`, `wide_stereo_electronic`) : le peak guard réduit le gain (ΔRMS −0,87 à −1,37 dB, `trimMin` 0,59–0,82) — protection nécessaire, mais la scène est un peu plus discrète sur ces masters.
5. **Pas de HRTF mesurée ni de séparation de sources** : le « focus mobile » est une rotation de plan (aigu > 1,4 kHz vs corps/voix) ; pas d'avant/arrière réel revendiqué.
6. **« Dolby Atmos »** : aucun moteur Atmos dans le dépôt ; `atmos_360` = `IMMERSIVE_360` (non certifié Dolby).
7. **Non fait** : écoute humaine, Pixel 6a / Android 16, tests instrumentés, émulateur, UI non vue, `lintDebug` non relancé, chansons commerciales non testées.
8. **Publication** : PR GitHub attendue en HTTP 403 (jeton sans `pull_requests: write`) → merge `--no-ff` sur `main` comme v0.26/v0.27.
