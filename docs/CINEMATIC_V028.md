# CINEMATIC v0.28 — « immersion intense : large, profond, bascule latérale marquée »

**Date :** 29 décembre 2026 (UTC) · **Style :** `AtmosphereStyle.CINEMATIC` → `SmartSpatialDirectorV028` → `MusicSpatialStageV028`.
**Voir aussi :** [SMART_ARCHITECTURE_V028.md](SMART_ARCHITECTURE_V028.md) · [DIRECTOR_V028.md](DIRECTOR_V028.md) · [DREAMSCAPE_V028.md](DREAMSCAPE_V028.md) · [AB_COMPARISONS_V028.md](AB_COMPARISONS_V028.md) · [mesures](../measurements/v028/README.md).

## 1. Intention

Scène nettement plus large et plus profonde que DIRECTOR, **déplacements perceptibles**, changements de perspective entre moments musicaux, enveloppement (side boost + réverbération), transitions marquées (montée → drop → refrain → break). CINEMATIC utilise les mêmes moteurs que les anciens 4D/8D mais **sans** faire tourner les basses, **sans** perdre 3 dB et **sans** élargir à outrance.

## 2. Paramètres par moment musical (directeur)

| Moment | Orbite | Largeur | Distance | Élévation | Immersive (largeur / air / réflexions / profondeur) | Azimut corps max | Azimut aigu max |
|---|---|---|---|---|---|---|---|
| BUILD (e = montée 0–1) | 0,58 + 0,08e | 0,36 + 0,04e | 0,50 − 0,16e | 0,05 + 0,12e | 0,80+0,20e / 0,50+0,22e / 0,52+0,26e / 0,48+0,40e | 0,34 + 0,40e | 0,58 + 0,42e |
| DROP | 0,66 | 0,34 | 0,68 | 0,18 | 0,98 / 0,72 / 0,78 / 0,96 | **0,80** | **1,00** |
| CHORUS | 0,64 | 0,36 | 0,58 + 0,12·souffle | 0,12·souffle | 0,96 / 0,68 / 0,72+0,06·souffle / 0,86 | 0,62 | 0,88 |
| INSTRUMENTAL | 0,64 | 0,36 | 0,54 + 0,10·souffle | 0,10·souffle | 0,94 / 0,66 / 0,70 / 0,82 | 0,68 | 0,92 |
| VERSE | 0,60 | 0,36 | 0,46 + 0,10·souffle | 0,09·souffle | 0,88 / 0,60 / 0,64 / 0,72 | 0,44 | 0,68 |
| RESUME | 0,62 | 0,36 | 0,50 | 0,08 | 0,90 / 0,62 / 0,66 / 0,76 | 0,48 | 0,72 |
| PHRASE_END | 0,58 | 0,36 | 0,46 | 0,05 | 0,84 / 0,58 / 0,62 / 0,66 | 0,36 | 0,58 |
| BREAK | 0,52 | 0,44 | 0,30 | 0,02 | 0,72 / 0,46 / 0,50 / 0,40 | 0,24 | 0,42 |
| CALM | 0,52 | 0,44 | 0,34 | 0,02 | 0,78 / 0,50 / 0,54 / 0,44 | 0,24 | 0,40 |
| INTRO / TRANSITION | 0,58 | 0,38 | 0,44 | 0,05 | 0,80 / 0,50 / 0,56 / 0,58 | 0,34 | 0,52 |
| **Voix protégée** | ×0,92 | ×0,94 | — | — | — | **×0,55** | **×0,88** |

- **Trajectoire** : `cs = sin(2π·0,068·t)` (période 14,7 s), atténuation `perspAtten = 0,80 + 0,20·wideScale`.
  - azimut corps `= azBodyMax · cs · perspAtten` ;
  - azimut aigu `= (azHighMax · cs + 0,12 · sin(4π·cinePhase)) · perspAtten` — l'aigu suit le corps **et** porte une seconde harmonique (l'horizon aigu déborde le corps) ;
  - souffle de distance/élévation à 0,050 Hz : `breath = sin(2π·0,050·t)`, `breathS = sin(2π·0,050·t + 1,1)`.
- **Side boost** : 4,2 dB. **Réverbération** demandée : −15,6…−8,2 dB (moyenne −9,1 dB), unité `ReverbUnit` à −9,1 + 2,6 = −6,5 dB, sans basses. **Basses** : coupure seule.
- Plafonds : orbite ≤ 0,68, largeur ≤ 0,46, azimut corps ≤ 0,80, azimut aigu ≤ 1,00, side ≤ 9 dB.

## 3. Ce que l'étage en fait (mesuré, 20 matériaux, `ab_summary_v028.csv`)

| Indicateur | Moyenne | Plage [min ; max] |
|---|---|---|
| Δ side | **+4,18 pt** | +0,30 (`drums_perc`) ; +11,15 (`voice_choir`) |
| Side de sortie | 9,50 % | — |
| Gain de largeur normalisée | +32,5 dB | +4,0 ; +231,1 |
| Balayage L/R large bande | 7,13 dB | 1,3 (`wide_mix`) ; 14,3 |
| Balayage corps / aigu | 7,82 / 10,13 dB | — |
| Orbite demandée → appliquée | 0,43–0,64 → 0,39–0,64 | — |
| Largeur demandée → appliquée | 0,33–0,44 → 0,29–0,42 | — |
| Azimut appliqué corps / aigu (max) | **0,43 / 0,59** | 0,11–0,61 / 0,39–0,74 |
| ITD max corps / aigu | **203 / 294 µs** | 49–276 / 174–333 µs |
| ITD : span crête-à-crête (0,25 s) | 364 / 493 µs | 95–521 / 336–597 µs |
| Azimut / ITD traversant 0 | **20/20** matériaux | — |
| Side boost appliqué | 4,2 dB | 3,54–4,20 dB |
| Dry | 0,68–0,86 | — |
| Réverb. demandée | −9,1 dB | −15,6…−8,2 dB |
| Distance demandée | 0,67 | 0,52–0,70 |
| Élévation demandée | 0,11 | 0,06–0,12 |
| ΔRMS | −0,29 dB | −1,35 ; +0,08 |
| Δ sub 20–100 Hz | −0,40 dB | −1,06 ; +0,14 |
| Δ corps | −0,21 dB | −1,44 ; +0,66 |
| Δ voix | −0,01 dB | −1,26 ; +1,47 |
| Corrélation de sortie | 0,62 | −0,12 ; 0,98 |
| Veto du gardien | **0,80 %** | max 5,90 % (`melancholic_nocturne`) |
| Actif | **96,6 %** | min 89,2 % (`drums_perc`) |

## 4. Exemples par matériau

| Matériau | Δ side | Balayage | Az corps / aigu (max) | ITD corps / aigu | ΔRMS | Veto |
|---|---|---|---|---|---|---|
| `voice_solo` | +1,57 pt | 6,5 dB | 0,32 / 0,60 | 146 / 272 µs | −1,00 dB | 0 % |
| `voice_band` | +4,27 pt | 9,2 dB | 0,42 / 0,68 | 187 / 308 µs | +0,01 dB | 0 % |
| `piano_solo` | +5,28 pt | 6,6 dB | 0,56 / 0,70 | 254 / 314 µs | −0,09 dB | 0 % |
| `orchestra_crescendo` | +1,43 pt | 7,2 dB | 0,60 / 0,71 | 272 / 319 µs | −0,02 dB | 0 % |
| `electro_dance` | +3,21 pt | 3,0 dB | 0,57 / 0,70 | 255 / 315 µs | −0,37 dB | 0 % |
| `wide_mix` (source 19,2 %) | +3,62 pt | 1,9 dB | 0,49 / 0,58 | 223 / 263 µs | +0,02 dB | 2,5 % |
| `centered_mix` (mono) | +4,22 pt | 7,5 dB | 0,61 / 0,74 | 276 / 331 µs | −0,13 dB | 0 % |
| `heavy_bass` | +0,42 pt | 2,4 dB | 0,57 / 0,71 | 256 / 319 µs | −0,67 dB | 0 % |
| `voice_choir` | +11,15 pt | — | 0,33 / 0,41 | 147 / 304 µs | +0,02 dB | 0 % |
| `melancholic_nocturne` | +5,45 pt | — | 0,48 / — | — | +0,04 dB | 5,9 % |

## 5. CINEMATIC vs DIRECTOR (mesuré sur 20 matériaux)

| Critère | DIRECTOR | CINEMATIC | Écart |
|---|---|---|---|
| Δ side moyen | +2,83 pt | **+4,18 pt** | +1,35 pt ; CINEMATIC > DIRECTOR sur 18/20 |
| Balayage corps / aigu | 6,21 / 9,78 dB | **7,82 / 10,13 dB** | +1,61 / +0,35 dB |
| Orbite demandée | 0,58 (moy.) | 0,62 (moy.) | +0,04 ; 19/20 |
| Azimut appliqué corps (max) | 0,12–0,21 | 0,11–0,61 | > sur **19/20** (`calm_piano` 0,110 vs 0,123) |
| Azimut aigu (max) | 0,34–0,42 | 0,39–0,74 | > sur **20/20** |
| ITD corps (max) | 55–96 µs | 49–276 µs | > sur **19/20** (`calm_piano` 49 vs 55 µs) |
| ITD aigu (max) | 155–187 µs | 174–333 µs | > sur **20/20** (+19 µs min) |
| Span ITD corps / aigu | 162 / 342 µs | **364 / 493 µs** | +202 / +151 µs |
| Side boost | 2,8 dB | **4,2 dB** | +1,4 dB |
| Distance demandée | 0,39–0,45 | 0,52–0,70 | > sur 20/20 |
| Réverb. demandée | −12,0 dB | −9,1 dB | +2,9 dB ; plus profonde sur 18/20 |
| Résidu niveau égalisé dir\|cin | — | **−10,69 dB** [−18,86 ; −6,27] | ≤ −5,5 dB sur 20/20 |
| Veto moyen | 0,06 % | 0,80 % | max 5,9 % |

## 6. Protections, limites

- **Voix** : le balancement du corps est réduit ×0,55 (az appliqué jusqu'à 0,32 sur `voice_solo`, 0,42 sur `voice_band`), l'aigu reste large (±0,60–0,68) ; la voix n'est jamais immobile ni coupée.
- **Sources larges** : `wideScale` réduit orbite/largeur/azimut (`wide_mix` : 0,49 / 0,58, +3,62 pt de side).
- **Masters 0 dBFS** : peak guard (trim min 0,68–0,86) → ΔRMS −0,87…−1,35 dB sur `electronic_dense`, `wide_stereo_electronic`, `wide_decay_stereo`.
- **Vetos** : `melancholic_nocturne` 5,9 % (fins de notes, corrélation), `wide_decay_stereo` 4,3 %, `wide_mix` 2,5 %, `calm_piano` 3,2 %.
- **Non validé à l'écoute** : aucune écoute humaine. « Hikaru Nara » et « I Really Want to Stay at Your House » non testés.
