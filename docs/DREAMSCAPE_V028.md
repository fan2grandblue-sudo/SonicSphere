# DREAMSCAPE v0.28 — « exploration spatiale : orbite organique, focus mobile, élévation »

**Date :** 29 décembre 2026 (UTC) · **Style :** `AtmosphereStyle.DREAMSCAPE` → `SmartSpatialDirectorV028` → `MusicSpatialStageV028`.
**Voir aussi :** [SMART_ARCHITECTURE_V028.md](SMART_ARCHITECTURE_V028.md) · [CINEMATIC_V028.md](CINEMATIC_V028.md) · [DIRECTOR_V028.md](DIRECTOR_V028.md) · [AB_COMPARISONS_V028.md](AB_COMPARISONS_V028.md) · [mesures](../measurements/v028/README.md).

## 1. Intention

Mobilité plus libre que CINEMATIC : orbite du corps/voix et de la bande aiguë sur **deux trajectoires organiques distinctes** (ratio doré), changements de distance (Depth Journey), élévation réelle de la demande, focus qui évolue (la bande aiguë tourne plus vite et plus loin que le corps), enveloppement maximal (side boost 4,6 dB, réverbération la plus présente). La voix y **bouge modérément** (×0,55) — jamais verrouillée au centre — et les basses restent immobiles.

## 2. Paramètres par moment musical (directeur)

| Moment | Orbite | Largeur | Distance | Largeur (Immersive) | Air | Réflexions | Profondeur | Azimut max |
|---|---|---|---|---|---|---|---|---|
| CHORUS / INSTRUMENTAL | 0,66 | 0,34 | 0,60 | 0,90 | 0,56 | 0,60 | 0,86 | **1,00** |
| VERSE / RESUME / INTRO | 0,64 | 0,34 | 0,52 | 0,84 | 0,52 | 0,56 | 0,76 | 0,88 |
| BUILD (e) | 0,58 + 0,08e | 0,34 + 0,04e | 0,44 + 0,20e | 0,78 + 0,12e | 0,48 + 0,10e | 0,50 + 0,12e | 0,56 + 0,32e | 0,70 + 0,30e |
| DROP | 0,68 | 0,32 | 0,68 | 0,94 | 0,60 | 0,64 | 0,96 | 0,98 |
| BREAK / PHRASE_END | 0,56 | 0,40 | 0,54 | 0,76 | 0,48 | 0,52 | 0,66 | 0,72 |
| CALM | 0,52 | 0,44 | 0,38 | 0,68 | 0,40 | 0,44 | 0,48 | 0,46 |
| Voix protégée | ×0,97 | ×0,95 | — | — | — | — | — | corps ×0,55 · aigu ×0,90 |

- **Trajectoires** (`ORBIT_HZ = 0,125`, période 8 s ; `s1, s2, s3` = 3 sinusoïdes à 0,125 Hz déphasées, `s2` suit un pas doré par rapport à `s1`, `s3` à un autre déphasage ; `u = dreamPhase`) :
  - azimut corps `= azMax · (0,72·s1 + 0,28·s2) · (0,55 si voix)` ;
  - azimut aigu `= azMax · (0,58·s3 + 0,42·s2) · (0,90 si voix)` — trajectoire distincte (Focus Rotation, sans séparation de sources) ;
  - distance `= dist · (0,76 + 0,16·s2 + 0,08·cos(2π·u + 0,6))` (Depth Journey : ±24 % autour de la distance de base) ;
  - élévation `= 0,20 · s3` ; largeur `× (0,86 + 0,14·s3)` ; air `× (0,86 − 0,14·s2)` ; réflexions `× (0,86 + 0,14·s1)` ; profondeur `+ 0,06·s2` ;
  - `wideScale` (source large) : azimut × (0,80 + 0,20·wideScale).
- **Side boost** : 4,6 dB. **Réverbération** demandée : −11,1…−7,3 dB (moyenne −8,1 dB), unité `ReverbUnit` à −8,1 + 2,9 = −5,2 dB, sans basses. **Basses** : coupure seule.
- Plafonds : orbite ≤ 0,72, largeur ≤ 0,46, azimut ≤ 1,00, side ≤ 9 dB.

## 3. Ce que l'étage en fait (mesuré, 20 matériaux, `ab_summary_v028.csv`)

| Indicateur | Moyenne | Plage [min ; max] |
|---|---|---|
| Δ side | **+5,04 pt** | +0,30 (`drums_perc`) ; +11,85 (`voice_choir`) |
| Side de sortie | 10,36 % | — |
| Gain de largeur normalisée | +33,25 dB | +4,0 ; +232,8 |
| Balayage L/R large bande | 7,56 dB | 1,3 (`wide_mix`) ; 14,6 (`piano_solo`) |
| Balayage corps / aigu | 7,74 / 10,39 dB | — |
| Orbite demandée → appliquée | 0,45–0,66 → 0,40–0,66 | — |
| Largeur demandée → appliquée | 0,31–0,44 → 0,28–0,42 | — |
| Azimut appliqué corps / aigu (max) | **0,36 / 0,45** | 0,18–0,54 / 0,22–0,78 |
| ITD max corps / aigu | **195 / 299 µs** | 83–241 / 99–352 µs |
| ITD : span crête-à-crête (0,25 s) | 330 / 500 µs | 116–405 / 120–602 µs |
| Azimut / ITD traversant 0 | **20/20** matériaux (corps et aigu) | — |
| Side boost appliqué | 4,6 dB | 3,77–4,60 dB |
| Dry | 0,67–0,86 | — |
| Réverb. demandée | −8,1 dB | −11,1…−7,3 dB |
| Distance demandée | 0,58 | 0,47–0,60 |
| Élévation demandée | **0,20** | 0,20 (constant, modulé par `s3` dans l'étage) |
| ΔRMS | −0,33 dB | −1,37 ; +0,04 |
| Δ sub 20–100 Hz | −0,47 dB | −1,06 ; 0,00 |
| Δ corps | −0,26 dB | −1,48 ; +0,69 |
| Δ voix | 0,00 dB | −1,27 ; +1,49 |
| Corrélation de sortie | 0,59 | −0,11 ; 0,98 |
| Veto du gardien | **1,37 %** | max **11,70 %** (`melancholic_nocturne`, 22/188 ticks) |
| Actif | **96,0 %** | min 87,2 % (`melancholic_nocturne`) |

## 4. Exemples par matériau

| Matériau | Δ side | Balayage | Az corps / aigu | ITD corps / aigu | ΔRMS | Veto |
|---|---|---|---|---|---|---|
| `voice_solo` | +2,29 pt | 7,4 dB | 0,36 / 0,69 | 161 / 309 µs | −1,34 dB | 4,5 % |
| `voice_band` | +6,39 pt | 7,9 dB | 0,50 / 0,73 | 226 / 328 µs | −0,03 dB | 0 % |
| `piano_solo` | +6,73 pt | 7,6 dB | 0,47 / 0,74 | 212 / 335 µs | −0,19 dB | 0 % |
| `strings_ensemble` | +4,97 pt | 9,4 dB | 0,45 / 0,69 | 204 / 311 µs | −0,02 dB | 0 % |
| `electro_dance` | +3,32 pt | 3,1 dB | 0,47 / 0,76 | 213 / 342 µs | −0,38 dB | 0 % |
| `wide_mix` | +3,60 pt | 1,9 dB | 0,47 / 0,61 | 213 / 276 µs | +0,02 dB | 3,2 % |
| `heavy_bass` | +0,42 pt | 4,1 dB | 0,46 / 0,76 | 209 / 342 µs | −0,66 dB | 0 % |
| `voice_choir` | +11,85 pt | — | 0,41 / — | — | −0,01 dB | 0,5 % |
| `melancholic_nocturne` | +5,37 pt | — | 0,54 / — | — | +0,02 dB | **11,7 %** |

## 5. DREAMSCAPE vs CINEMATIC — ce qui diffère vraiment

| Critère | CINEMATIC | DREAMSCAPE | Lecture |
|---|---|---|---|
| Δ side moyen | +4,18 pt | **+5,04 pt** | +0,86 pt ; DREAM > CINE sur 15/20 |
| Side boost | 4,2 dB | **4,6 dB** | > sur 20/20 |
| Balayage corps / aigu | **7,82** / 10,13 dB | 7,74 / **10,39 dB** | corps : DREAM **−0,08 dB** (DREAM > CINE sur 7/20 seulement) ; aigu +0,26 dB (8/20) |
| Azimut appliqué corps (max) | 0,11–0,61 | 0,18–0,54 | DREAM > CINE sur 11/20 (`orchestra_crescendo` 0,40 vs 0,60) |
| Azimut aigu (max) | 0,39–0,74 | 0,22–0,78 | > sur 15/20 |
| ITD corps (max) | 49–276 µs | 83–241 µs | DREAM > CINE sur 11/20 |
| ITD aigu (max) | 174–333 µs | 99–352 µs | > sur 15/20 |
| Span ITD corps / aigu | 364 / 493 µs | 330 / 500 µs | corps −34 µs, aigu +7 µs |
| Élévation demandée | 0,06–0,12 | **0,20** | > sur 20/20 |
| Distance demandée | 0,67 | 0,58 | DREAM plus proche/enveloppant (Depth Journey ±24 %) |
| Réverb. demandée | −9,1 dB | **−8,1 dB** | > sur 19/20 |
| Fréquence de trajectoire | 0,068 Hz (+ 2ᵉ harmonique aigu) | **0,125 Hz** (deux sinusoïdes, ratio doré) | plus rapide, plus organique |
| Résidu niveau égalisé cin\|dre | — | **−10,10 dB** [−17,87 ; −4,57] | ≤ −5,5 dB sur 17/20 (`orchestra_crescendo` −4,57) |
| Veto moyen / max | 0,80 / 5,90 % | 1,37 / 11,70 % | DREAM paie ses mouvements plus amples |

**Honnêteté sur le critère 2 :** DREAMSCAPE et CINEMATIC ne diffèrent **pas** par une amplitude globale plus forte (le corps de DREAMSCAPE balance même un peu moins que celui de CINEMATIC). Leurs signatures mesurées sont : plus de side (+0,86 pt), un aigu plus mobile (+0,26 dB de balayage, jusqu'à 0,78/352 µs), une élévation 2× plus demandée, une réverbération plus présente, une distance plus courte et une trajectoire composite plus rapide (0,125 Hz). Le résidu niveau égalisé moyen (−10,10 dB, 17/20 sous −5,5 dB) est du même ordre que dir|cin (−10,69 dB) mais repose sur des différences plus fines : **c'est le point le plus fragile de la mission, non validé sans écoute**.

## 6. Protections, limites

- **Voix** : azimut corps ×0,55 (la voix bouge de ±0,36–0,50, ITD jusqu'à 226 µs), orbite ×0,97, largeur ×0,95 ; aigu ×0,90. Aucune immobilisation.
- **Vetos** : `melancholic_nocturne` 11,7 % — cause : corrélation / largeur sur les fins de notes d'un nocturne déjà très large (source 15,2 % side, corrélation 0,39) avec side boost 4,6 dB ; le gardien neutralise par courtes périodes (22 ticks de 64 ms sur 188). Effet : le mouvement est brevement suspendu dans ces fins de notes ; le reste du morceau reste actif (87,2 %).
- **Masters 0 dBFS** : peak guard (trim min 0,59–0,78) → ΔRMS −0,94…−1,37 dB.
- **Non validé à l'écoute** ; « Hikaru Nara » et « I Really Want to Stay at Your House » non testés.
