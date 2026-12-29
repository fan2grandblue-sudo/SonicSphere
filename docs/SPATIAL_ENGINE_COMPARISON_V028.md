# Comparaison des moteurs spatiaux — v0.28.0-alpha01

**Date :** 29 décembre 2026 (UTC) · **Banc :** `V028AbComparisonTest` — 20 matériaux × 11 configurations = 220 rendus, 48 kHz, 25 WAV, 5 CSV dans [docs/measurements/v028/](measurements/v028/README.md).
**Voir aussi :** [AUDIT_V028.md](AUDIT_V028.md) · [SMART_ARCHITECTURE_V028.md](SMART_ARCHITECTURE_V028.md) · [AB_COMPARISONS_V028.md](AB_COMPARISONS_V028.md).
**Aucune écoute humaine** : les chiffres décrivent le signal, pas la perception.

## 1. Ce que fait chaque ancien mode (pipeline réellement exécuté)

Tous passent par `EngineCore` → `Modes.paramsFor(mode)` → couches `Unit` de `com.sonicsphere.core.dsp` → `limiter` 0,97 → sortie. Aucun n'a de gardien ni de protection vocale. `SpatialUnit` : ILD equal-power, ITD ≤ 0,45 ms, ombre de tête one-pole, distance + absorption de l'air ; en mode orbite il fait tourner **tout le signal qui lui est envoyé** (basses comprises).

| Config | Mode | Unités et paramètres (réels) | Trajectoire | Ce qui produit la sensation |
|---|---|---|---|---|
| `3d` | `SPATIAL_3D` | `SpatialUnit` 0,60 (focus 0, statique) + `ImmersiveUnit` 0,65 + `ReverbUnit` 0,10 + `CrossfeedUnit` 0,25 | aucune | placement statique + enveloppe ; sur sources mono, +24 dB de largeur normalisée mais **−0,20 pt de side** et −0,67 dB : peu perceptible |
| `4d` | `MOTION_4D` | `SpatialUnit` orbite **0,11 Hz**, rayon 0,70, HRTF 0,55 + `HaasUnit` 0,12 + limiteur | rotation lente du mix entier | bascule L/R de **22 dB** (moyenne), side +7,9 pt, corrélation 0,49 ; basses tournent aussi (−2,08 dB de sub) et le niveau baisse de 2,95 dB |
| `8d` | `ORBIT_8D` | `SpatialUnit` orbite **0,18 Hz**, rayon 1,0, HRTF 0,65 + `ReverbUnit` 0,10 + `CrossfeedUnit` 0,15 | rotation plus marquée | bascule **23 dB**, side +9,1 pt, corrélation 0,43 ; sub −2,20 dB, niveau −3,01 dB |
| `16d` | `MULTILAYER_16D` | 4 × `SpatialUnit` (0,07 / 0,13 / 0,21 / 0,31 Hz ; mix 32 / 25 / 18 / 16 %) + `ReverbUnit` 0,08 | 4 couches simultanées | bascule 11,2 dB, perte de niveau **−3,68 dB**, sub −2,64 dB, side +0,5 pt seulement |
| `atmos_360` | `IMMERSIVE_360` | `ImmersiveUnit` 1,0 (largeur 0,85, air 0,45, réflexions 0,40 ; graves < 220 Hz au centre) + `CrossfeedUnit` 0,08 + `ReverbUnit` 0,06 | aucune | largeur/air statiques : side +2,5 pt, bascule 4,2 dB ; **−2,85 dB**, sub −2,47 dB. **Seul moteur « Atmos » du dépôt (non certifié Dolby)** |
| `reverb_room` | `REVERB` | `ReverbUnit` 0,35 (room 0,72, damping 0,38, prédélai 18 ms) | aucune | queue : +0,97 dB de niveau (non maîtrisé sur les voix : +0,77 dB voix en moyenne, jusqu'à +2,75 dB en v0.27), side +2,45 pt |
| `binaural` | `BINAURAL` | `SpatialUnit` 1,0 (focus 0, HRTF 1,0, pan centre) + `ReverbUnit` 0,08 | aucune | source virtuelle devant, ITD/ombre de tête ; **plus étroit** (−1,93 pt), −1,98 dB |
| `dolby_atmos` / `360` | — | **aucun mode distinct** : `atmos_360` = `IMMERSIVE_360` | | |

## 2. Ce que fait SMART v0.28 (même moteurs, pilotés autrement)

```
scène LR4 > 180 Hz ─┬─ mid  (180 Hz–1,4 kHz) → SpatialUnit orbitMid  (az corps 0,15–0,61 · ITD ≤ 276 µs · STEREO_KEEP 0,84)
                    ├─ high (> 1,4 kHz)      → SpatialUnit orbitHigh (az aigu 0,22–0,78 · ITD ≤ 352 µs · STEREO_KEEP 0,84)
                    ├─ ImmersiveUnit wide    (largeur 0,68–1,0 · air 0,40–0,72 · réflexions 0,44–0,78)
                    └─ ReverbUnit            (wet −13,7…−7,3 dB selon style, sans basses)
low LR4 < 180 Hz ──→ lowOut (Bass Intelligence : coupure seule, LP2 100 Hz ≤ 1,5 dB) ─────────────────────┐
rest = mix en puissance + side boost (+2,8 / +4,2 / +4,6 dB) + reverb → auto-level → rider exact → peak guard → lowOut + g·rest
```

Différences avec les anciens modes :

| Point | Anciens 4D/8D/16D | SMART v0.28 |
|---|---|---|
| Basses | tournent et s'élargissent avec le mix → sub −2,1…−2,6 dB | **hors moteurs, hors side, hors rider** → sub −0,40 à −0,47 dB en moyenne, jamais boosté |
| Niveau | perte assumée de 3,0–3,7 dB | **rider exact + auto-level** → −0,25 à −0,33 dB en moyenne (min −1,37 dB sur masters 0 dBFS) |
| Côté | side +7,9…+9,1 pt (4D/8D) | **+2,83 / +4,18 / +5,04 pt** selon style, ciblé sur la couche sans basses |
| Mouvement | orbite du mix entier à 0,11–0,18 Hz, basses comprises | azimut corps + aigu séparés, **traversant 0 sur 20/20 matériaux**, 0,060 Hz (DIR), 0,068 Hz + 2ᵉ harmonique (CINE), 0,125 Hz en ratio doré (DREAM) |
| Voix | aucune protection | protection ×0,55 / ×0,90 (voix mobile, jamais verrouillée) |
| Gardien | aucun | `AudioQualityGuardianV028` : veto 0,06 / 0,80 / 1,37 % |
| Réverb | fixe | −12,0 / −9,1 / −8,1 dB de demande moyenne (sans basses) |

## 3. Comparaison mesurée (20 matériaux, moyennes ; détail `ab_summary_v028.csv`)

| Config | Δ side (pt) | Largeur (dB) | Balayage (dB) | Corps (dB) | Aigu (dB) | ΔRMS (dB) | Δ sub (dB) | Corr. | Veto | Actif |
|---|---|---|---|---|---|---|---|---|---|---|
| original | 0,00 | 0 | 3,32 | 5,28 | 3,67 | 0,00 | 0,00 | 0,79 | — | — |
| 3d | −0,20 | +24,35 | 3,84 | 4,43 | 3,24 | −0,67 | −0,14 | 0,80 | — | — |
| **4d** | **+7,87** | +36,18 | **21,97** | 18,65 | 18,30 | **−2,95** | **−2,08** | 0,49 | — | — |
| **8d** | **+9,13** | +36,95 | **23,11** | 21,09 | 20,89 | **−3,01** | **−2,20** | 0,43 | — | — |
| 16d | +0,49 | +29,95 | 11,24 | 9,72 | 13,50 | −3,68 | −2,64 | 0,78 | — | — |
| atmos_360 | +2,48 | +25,49 | 4,20 | 4,64 | 3,55 | −2,85 | −2,47 | 0,69 | — | — |
| reverb_room | +2,45 | +30,41 | 5,56 | 5,90 | 3,98 | +0,97 | +0,39 | 0,69 | — | — |
| binaural | −1,93 | +22,93 | 3,86 | 4,10 | 2,96 | −1,98 | −1,49 | 0,87 | — | — |
| **DIRECTOR** | **+2,83** | +31,09 | 5,88 | 6,21 | 9,78 | −0,25 | −0,40 | 0,68 | 0,06 % | 97,3 % |
| **CINEMATIC** | **+4,18** | +32,51 | 7,13 | 7,82 | 10,13 | −0,29 | −0,40 | 0,62 | 0,80 % | 96,6 % |
| **DREAMSCAPE** | **+5,04** | +33,25 | 7,56 | 7,74 | 10,39 | −0,33 | −0,47 | 0,59 | 1,37 % | 96,0 % |

## 4. Récupérer la capacité des anciens modes sans leurs défauts — comparaison B

La comparaison A (niveau de sortie égalisé, ci-dessus) montre que SMART ne doit pas sa spatialisation à une baisse de niveau. La comparaison B (intensité de traitement comparable) règle les anciens 4D/8D à intensité 0,40 / 0,60 / 0,80 / 1,00 et cherche, pour chaque matériau (4 : `voice_band`, `electro_dance`, `orchestra_crescendo`, `piano_solo`), le réglage le plus proche du balayage de chaque style (`ab_intensity_v028.csv`, 96 lignes, 24 « meilleurs appariements »).

| Anciens 4D/8D à intensité | Balayage (dB) | ΔRMS (dB) | Side (%) | Largeur (dB) | Corr. |
|---|---|---|---|---|---|
| 0,40 | 6,73 | −1,39 | 1,78 | −14,6 | 0,93 |
| 0,60 | 11,25 | −2,09 | 3,65 | −11,1 | 0,86 |
| 0,80 | 17,53 | −2,76 | 7,08 | −8,0 | 0,73 |
| 1,00 | 25,95 | −3,30 | 12,54 | −5,1 | 0,51 |

| Style SMART (meilleur appariement) | Intensité ancienne retenue | Balayage ancien → SMART | Ratio | ΔRMS ancien → SMART | Side ancien → SMART | Largeur ancien → SMART | Corr. ancien → SMART |
|---|---|---|---|---|---|---|---|
| **DIRECTOR** | 0,40 sur 8/8 | 6,73 → 4,16 dB | **0,62** | −1,39 → **−0,09** | 1,78 → 2,29 % | −14,6 → −13,6 dB | 0,93 → 0,91 |
| **CINEMATIC** | 0,40 sur 7/8, 0,60 sur 1/8 | 7,23 → 6,50 dB | **0,89** | −1,46 → **−0,12** | 2,00 → **4,26 %** | −14,1 → −10,8 dB | 0,93 → 0,83 |
| **DREAMSCAPE** | 0,40 sur 8/8 | 6,73 → 6,97 dB | **1,03** | −1,39 → **−0,17** | 1,78 → **5,35 %** | −14,6 → −9,7 dB | 0,93 → 0,79 |

Lecture honnête :
- **CINEMATIC et DREAMSCAPE** récupèrent le balayage d'un 4D/8D « à 40 % » (ratio 0,89 et 1,03), avec **plus de side** (+2,3 et +3,6 pt), **plus de largeur** (+3,3 et +4,9 dB), **plus de mouvement de l'aigu** (ITD aigu 294 / 299 µs contre un balayage large monotone) et **sans perdre 1,4 dB**.
- **DIRECTOR** est volontairement plus léger (ratio 0,62, side +0,5 pt seulement) : sa signature est « naturel mais réel », pas « aussi fort que 4D ».
- À **pleine intensité** (1,00), 4D/8D restent beaucoup plus spectaculaires en balayage (26 dB contre 7–8 dB) — mais avec −3,3 dB de niveau, −2,2 dB de sub (mesuré à part sur le banc A), une corrélation de 0,51 et des basses qui tournent. SMART ne copie pas ce geste.

## 5. Limites de la comparaison

1. **Pas d'écoute** : rien ne garantit que « plus de side + plus d'ITD + mouvement traversant 0 » s'entend comme une scène 3D ; c'est l'hypothèse de travail, étayée par le fait que les anciens modes doivent leur audibilité aux mêmes familles d'indices (orbite/ITD, side, bascule).
2. **`atmos_360`** n'est pas Dolby Atmos ; aucun décodage Atmos n'existe dans le dépôt.
3. Les 4D/8D « à intensité 0,40 » sont des réglages internes (`Modes.paramsFor` avec intensité réduite), pas des presets exposés à l'utilisateur.
4. Les 20 matériaux sont 12 profils synthétiques et 8 extraits libres (v0.21) ; **« Hikaru Nara » et « I Really Want to Stay at Your House » n'ont pas été testés** (indisponibles).
5. Les chiffres « ITD » des anciens modes ne sont pas exposés par leur télémétrie (`motion_v028.csv` : 0 pour 4d/8d) : ils utilisent leur propre orbite `SpatialUnit`, non instrumentée ici.
