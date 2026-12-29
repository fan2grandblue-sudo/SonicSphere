# DIRECTOR v0.28 — « naturel, mais réellement spatial et légèrement mobile »

**Date :** 29 décembre 2026 (UTC) · **Style :** `AtmosphereStyle.DIRECTOR` → `SmartSpatialDirectorV028` → `MusicSpatialStageV028`.
**Voir aussi :** [SMART_ARCHITECTURE_V028.md](SMART_ARCHITECTURE_V028.md) · [AUDIT_V028.md](AUDIT_V028.md) · [AB_COMPARISONS_V028.md](AB_COMPARISONS_V028.md) · [mesures](../measurements/v028/README.md).

## 1. Intention

Préserver le caractère du morceau tout en donnant une **profondeur et une présence réellement mesurables**, avec une **légère mobilité** (pas de rotation spectaculaire). En v0.27, DIRECTOR était totalement immobile (azimut 0, ITD 0 µs) et n'ouvrait le côté que de +0,44 pt : c'était le mode « quasi neutre » dénoncé par l'utilisateur. En v0.28, DIRECTOR n'est plus neutre : la scène est ouverte (+2,83 pt de côté en moyenne), la bande aiguë balance à 0,060 Hz, le corps suit à faible amplitude, et les basses ne bougent pas.

## 2. Paramètres (directeur)

| Moment / condition | Orbite | Largeur | Distance | Largeur (Immersive) | Air | Réflexions | Profondeur |
|---|---|---|---|---|---|---|---|
| CALM | 0,50 | 0,42 | 0,28 | 0,80 | 0,48 | 0,52 | 0,42 |
| Voix protégée | 0,55 | 0,42 | 0,32 | 0,88 | 0,54 | 0,60 | 0,52 |
| Refrain / passage fort (`chorusLike`, source non large) | 0,60 | 0,40 | 0,38 | 1,00 | 0,66 | 0,72 | 0,72 |
| Instrumental | 0,58 | 0,40 | 0,36 | 0,96 | 0,62 | 0,68 | 0,64 |
| Défaut (couplet, etc.) | 0,56 | 0,42 | 0,33 | 0,92 | 0,58 | 0,64 | 0,56 |
| Source dense et déjà large | orbite ≤ 0,54 | ≤ 0,42 | — | — | — | — | — |

- Atténuations pour source large : `orbitAtten = 0,72 + 0,28·wideScale`, `wideAtten = 0,55 + 0,45·wideScale` (`wideScale` 0,22–1 selon `sideMidRatio`).
- **Mouvement** : `ds = sin(2π·0,060·t)` (période 16,7 s), `ds2 = sin(2π·0,060·t + 0,5)`.
  - azimut corps `= 0,22 · ds · (0,75 + 0,25·wideScale)` (×0,70 si voix protégée) ;
  - azimut aigu `= 0,42 · ds2 · (0,75 + 0,25·wideScale)` ;
  - distance `= base + 0,07·ds2` (la perspective respire de ±0,07) ; élévation `= 0,05·ds`.
- **Side boost** : 2,8 dB. **Réverbération** demandée : −12,0 dB (wet `ReverbUnit` = −12,0 + 0,9 = −11,1 dB, sans basses). **Basses** : coupure seulement (Bass Intelligence), jamais de boost.
- Plafonds : orbite ≤ 0,62, largeur ≤ 0,46, azimut corps ≤ 0,24, azimut aigu ≤ 0,46, side ≤ 9 dB.

## 3. Ce que l'étage en fait (mesuré, 20 matériaux, `ab_summary_v028.csv`)

| Indicateur | Moyenne | Plage [min ; max] |
|---|---|---|
| Δ side | **+2,83 pt** | +0,25 (`drums_perc`) ; +6,71 (`dynamic_orchestra`) |
| Side de sortie | 8,15 % | (source 5,32 %) |
| Gain de largeur normalisée | +31,1 dB | +4,8 (`drums_perc`) ; +229,6 (`voice_solo`, source mono) |
| Balayage L/R large bande | 5,88 dB | 0,9 (`wide_mix`, source déjà large) ; 10,9 |
| Balayage corps / aigu | 6,21 / 9,78 dB | — |
| Orbite demandée → appliquée | 0,46–0,60 → 0,42–0,60 | — |
| Largeur demandée → appliquée | 0,36–0,42 → 0,34–0,42 | — |
| Azimut appliqué corps / aigu (max) | 0,18 / 0,39 | 0,12–0,21 / 0,34–0,42 |
| ITD max corps / aigu | **85 / 177 µs** | 55–96 / 155–187 µs |
| ITD : span crête-à-crête (mouvement 0,25 s) | 162 / 342 µs | 107–190 / 281–363 µs |
| Azimut / ITD traversant 0 | **20/20** matériaux | — |
| Side boost appliqué | 2,8 dB | 2,64–2,80 dB |
| Dry (part du sec dans le mix en puissance) | 0,69–0,85 | — |
| Réverb. demandée | −12,0 dB | −13,7…−10,5 dB |
| Distance demandée | 0,42 | 0,39–0,45 |
| Élévation demandée | 0,05 | — |
| ΔRMS | −0,25 dB | −1,29 (`electronic_dense`) ; +0,14 (`calm_piano`) |
| Δ sub 20–100 Hz | −0,40 dB | −0,94 ; +0,01 |
| Δ corps 180 Hz–1,4 kHz | −0,15 dB | −1,34 ; +0,73 |
| Δ voix | +0,09 dB | −1,06 ; +1,43 |
| Corrélation de sortie | 0,68 | −0,05 ; 0,98 |
| Veto du gardien | **0,06 %** | max 1,10 % (`melancholic_nocturne`) |
| Actif | **97,3 %** | min 89,2 % (`drums_perc`) |
| Neutre (dont fins de silence) | 2,7 % | max 10,8 % (`drums_perc`) |

## 4. Exemples par matériau

| Matériau | Δ side | Balayage | ITD corps / aigu (max) | ΔRMS | Δ sub | Veto |
|---|---|---|---|---|---|---|
| `voice_solo` | +1,13 pt | 6,0 dB | 68 / 180 µs | −0,86 dB | −0,77 dB | 0 % |
| `voice_band` | +1,89 pt | 3,7 dB | 92 / 180 µs | +0,04 dB | −0,28 dB | 0 % |
| `piano_solo` | +1,60 pt | 3,3 dB | 96 / 177 µs | −0,07 dB | −0,29 dB | 0 % |
| `drums_perc` | +0,25 pt | 6,4 dB | 93 / 172 µs | −0,46 dB | −0,69 dB | 0 % |
| `electro_dance` | +1,62 pt | 3,5 dB | 96 / 179 µs | −0,31 dB | −0,73 dB | 0 % |
| `heavy_bass` | +0,26 pt | 3,1 dB | 96 / 179 µs | −0,63 dB | −0,76 dB | 0 % |
| `wide_mix` (source 19,2 % side) | +3,64 pt | 0,9 dB | 83 / 157 µs | +0,05 dB | −0,07 dB | 0 % |
| `centered_mix` (mono) | +1,74 pt | 4,9 dB | 96 / 182 µs | +0,03 dB | −0,76 dB | 0 % |
| `dynamic_orchestra` | +6,71 pt | — | — | −0,01 dB | −0,13 dB | 0 % |
| `melancholic_nocturne` | +5,26 pt | — | — | +0,12 dB | −0,22 dB | 1,1 % |

## 5. Protections qui s'appliquent

- **Voix** : azimut corps ×0,70 (la voix bouge encore de ±0,15 ; ITD 55–96 µs), aigu ×1, orbite/largeur inchangées. La voix n'est jamais coupée ni verrouillée au centre.
- **Source déjà large** : orbite, largeur et azimut réduits (`wideScale`), pour ne pas sur-élargir un mix qui l'est déjà (`wide_mix` : +3,64 pt de side, 0,9 dB de balayage).
- **Porte de silence** : −68 dBFS pendant 600 ms → neutre (pas de traitement dans les silences).
- **Peak guard** : sur `voice_solo` (crête source 0,89) et `piano_solo`, ramène la crête à 0,985 FS (trim min 0,80–0,92) → ΔRMS −0,86 dB pour `voice_solo`.
- **Bass Intelligence** : coupure −0,7 à −0,9 dB sur `heavy_bass`, `drums_perc`, `electro_dance`, `centered_mix` ; jamais de boost.

## 6. Écarts avec CINEMATIC et DREAMSCAPE, et limites

- DIRECTOR est **plus léger** que CINEMATIC et DREAMSCAPE en side (+2,83 vs +4,18 / +5,04 pt), azimut, ITD et balayage ; il reste **très au-dessus** de l'original (side ×1,5, largeur +31 dB, ITD 85/177 µs, mouvement 162/342 µs crête-à-crête traversant 0 sur 20/20).
- **Non validé à l'écoute** : aucune écoute humaine n'a été faite. Les chiffres montrent que DIRECTOR n'est plus immobile ni neutre ; ils ne prouvent pas que le mouvement est *perçu* comme naturel.
- « Hikaru Nara » et « I Really Want to Stay at Your House » **non testés** (indisponibles).
