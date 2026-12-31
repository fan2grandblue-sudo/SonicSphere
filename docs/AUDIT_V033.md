# Audit V0.33 — V0.30, V0.31, V0.32 et causes mesurées

**Mission :** *Adaptive Stereo Balance, True Spatial Immersion & Audio Fidelity* (Sonic_Sphere_Mission_V0.33).
Cet audit s'appuie sur le code des étages V030/V031/V032, sur les mesures publiées de ces versions
(`docs/measurements/v030..v032/`) et sur les auto-diagnostics rejoués avant la calibration V0.33
(mesures de banc JVM desktop 48 kHz, aucun Pixel 6a, aucune écoute humaine).

## 1. État livré de V0.30 / V0.31 / V0.32

| Version | Voix p05 (DIR / CINE / DREAM) | Pas voix max (dB) | GR limiteur moy (dB) | Crête pré-lim. max | Wet pire | Reste pire |
|---|---|---|---|---|---|---|
| v0.30 | −0,830 / −1,012 / −1,114 | 1,82 / 2,42 / 2,77 | 0,47 / 0,50 / 0,49 | 2,03 FS | — | — |
| v0.31 | −1,209 / −1,829 / −2,065 | 1,96 / 3,19 / 3,61 | 0,27 / 0,26 / 0,26 | 1,762 FS | −6,02 dB | — |
| v0.32 | −1,011 / −1,115 / −1,096 | 1,86 / 2,74 / 3,11 | 0,31 / 0,33 / 0,33 | 1,703 FS | −2,13 dB | −6,15 dB |

Fichiers V030/V031/V032 : **inchangés** en V0.33 (git diff vide). Le câblage `EngineCore` /
`SmartEngine` / `EngineHub` reçoit un étage V033 additionnel (`enableSpatialV033`), activé dans
`EngineHub` à la place de V032 (`enableSpatialV032 = false`).

## 2. Diagnostic 1 — focus artificiel gauche/droite

Auto-diagnostic rejoué sur les signaux de balance (10 signaux, 4 versions, 3 modes) :

- **Cause principale : signaux déphasés / stéréo large.** L'unité binaurale V030–V032 utilise un
  ITD et une ombre de tête appliqués sur la bande médiane ; un signal dont les canaux sont déphasés
  (quadrature) produit une asymétrie de puissance L/R que rien ne compense. Résultat V0.32 : biais
  moyen jusqu'à **1,25 dB** sur un signal centré en DREAMSCAPE, **1,47 dB** de |biais| moyen.
- **Cause secondaire : directivité des gestes.** Les gestes azimutaux du directeur V031/V032 n'ont
  pas de moyenne exactement nulle (m1/m2 biaisés, gestes interrompus) : un fragment de morceau
  reçoit un azimut moyen non nul, donc un côté préféré persistant.
- **Ce que V0.33 change :**
  1. `StereoBalanceV033` : estimateur lent de la balance **des couches wet uniquement**, mesurée
     après le side boost (`wetL2/wetR2`), mis à jour seulement quand le pan est calme
     (|az| < 0,30 sur les trois couches, τ 2,0 s ; estimation τ 1,2 s ; correction τ 0,5 s ;
     slew ≤ 0,80 dB/s ; borné **±2,0 dB** ; paire de gains **power-neutral** `10^(+corr/40)` /
     `10^(−corr/40)`). Il ne s'applique qu'au wet, jamais au dry, et revient à 0 quand il n'y a
     plus de wet (réversible).
  2. **Soustraction du biais à la source** dans l'étage : moyenne lente (τ 2,0 s) de la commande
     d'azimut par couche, bornée ±0,60, soustraite avant le moteur binaural. Un geste symétrique
     complet (moyenne nulle) n'est pas touché ; seul le résidu d'un geste partiel/interrompu est
     annulé. La télémétrie `tAz` publie l'azimut réellement appliqué.
  3. Directeur V033 : gestes `m1/m2` à moyenne nulle, côté de base et enveloppes revus (voir
     `MODES_V033.md`).

## 3. Diagnostic 2 — spatialisation trop faible

Mesures V0.32 sur le signal final (moyenne 16 items, 3 modes) : excursion de pan **5,01 / 6,13 /
6,12 dB**, vitesse **43,4 / 41,0 / 41,1 dB/s**, side **16,6 / 20,4 / 21,6 %**, corrélation
**0,669 / 0,591 / 0,568**, `az_abs` **0,08 / 0,17 / 0,16**, |biais| de balance 0,44–0,67 dB.
Causes : plafonds d'azimut et de largeur du directeur V032, dry fixe élevé (wet capé par
`1 − wetEff`), budget wet plafonné, side boost limité. V0.33 : voir `SPATIALIZATION_V033.md` et
`MODES_V033.md`.

## 4. Diagnostic 3 — distorsion du protecteur V0.32

Le protecteur de crêtes V0.32 (plafond 0,84 FS, 32 échantillons, **rampe linéaire**, relâche 30 ms
par échantillon) grave une dent de scie de gain à la fréquence des cycles chauds :
THD 440 Hz à 0,90 FS = **−54,9 dB** (V0.31 −66,7), IMD 1,00 + 1,35 kHz à 0,42 = **−45,1 dB**
(V0.32, V0.31 −67,4). V0.33 remplace ce protecteur par un **limiteur look-ahead lisse** sur le bus
reste (voir `PROTECTOR_V033.md`) : plafond 0,92 FS, 64 échantillons d'avance, attaque one-pole
0,5 ms, relâche one-pole 120 ms, **porte de crête** (le limiteur ne travaille pas sur les signaux
tenus ordinaires), basses jamais touchées.

## 5. Diagnostic 4 — voix et basses

- Voix V0.32 : p05 −1,011 / −1,115 / −1,096 dB, sous V0.30 (DIRECTOR −0,181, CINEMATIC −0,103,
  DREAMSCAPE +0,018). Cause : modulation `midWetScale = 1 − 0,30·voiceSafe` et `voiceSafe` dans
  le profil binaural (ITD, distance) + garde-fou wet qui pouvait toucher high/voix.
- V0.33 rend la protection vocale **statique** : `midWetScale = 1` constant, poids wet voix et
  aigu jamais réduits par le garde-fou de crête (seule la texture est duckée), profil binaural
  d'origine restauré, dry core renforcé (`sqrt(1 − wetEff + 0,10)` borné à 1, plancher 0,84).
- Basses V0.32 : Δ sub −0,39/−0,41/−0,43 dB, Δ 60–180 Hz −0,47/−0,53/−0,52 dB, tasseur actif
  7,6 %. V0.33 : tasseur 0,88/0,84, crête > 2,40, relâche 20 ms, bande basse seule ; Δ sub
  −0,38/−0,40/−0,43 dB, Δ 60–180 −0,34/−0,37/−0,36 dB, actif 7,4 %.

## 6. Architecture V0.33 (nouveaux fichiers uniquement)

| Fichier | Rôle |
|---|---|
| `core/stage/MusicSpatialStageV033.kt` | Étage final : split LR4 180 Hz, scène mid/high/air, wet capé 0,40, dry core `sqrt(1−wetEff+0,10)`, side boost dry+wet, contre-poids balance, garde-fou wet ciblé (texture seule), tasseur de basses transitoire, trim de reste 0,90, limiteur look-ahead 64 éch. du bus reste, télémétrie complète |
| `core/stage/SpatialEngineV033.kt` | `BinauralExpansionUnitV033` (ITD 0,45/0,65 ms, power matching 0,85–1,18, `PAN_LIMIT` 0,985, `PAN_BED` 0,03, plafonds oreille proche 1,22/1,34, profils mid/high/air) |
| `core/stage/StereoBalanceV033.kt` | Analyseur balance wet + contre-poids progressif, borné, power-neutral, réversible |
| `core/stage/SmartSpatialDirectorV033.kt` | Directeur 3 modes, 20 gestes à moyenne nulle, `gScale` 0,66/1,02/0,97, `baseSide` 3,2/5,8/6,0 dB, gestes side ×1,3 |
| `core/stage/AudioQualityGuardianV033.kt` | Télémétrie `StageTelemetryV033` (voix, wet, reste, basses, balance, couches) + sécurité technique |
| `core/stage/ProtectionCoordinatorV033.kt` | Propriétaire unique par tick (sécurité > trim > saturation > voix > vigilance > aucun) |
| `core/stage/SaturationGuardV033.kt`, `VoiceFirstProtectionV033.kt` | Rapports de surveillance, seuils documentés |
| `engine/EngineCore.kt`, `smart/SmartEngine.kt`, `service/EngineHub.kt` | Câblage (modifiés) : étape 2b V033, `enableSpatialV033`, `EngineHub` active V033 |

Aucun fichier V030/V031/V032 modifié ; aucune dépendance ajoutée ; aucun son ajouté ; aucune
permission ajoutée.
