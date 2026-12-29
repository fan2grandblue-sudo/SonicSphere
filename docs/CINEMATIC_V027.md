# CINEMATIC v0.27 — immersion intense et changements de perspective

**Date :** 29 décembre 2026 (UTC) · Code : `SmartSpatialDirectorV027.kt` (identité `CINEMATIC`) · Données : [measurements/v027/](measurements/v027/README.md).

## 1. Intention

CINEMATIC n'est pas « DIRECTOR en plus large » : en plus d'une scène nettement plus large, plus profonde et sans sec résiduel, il **change la perspective** au cours du morceau :
- **balancement latéral lent** (`sin(2π·0,045·t)`, période ~22 s, sinusoïdal — pas d'alternance gauche/droite mécanique) : le plan aigu (> 1,4 kHz) s'incline jusqu'à **±0,75** d'azimut et le corps/voix suit doucement jusqu'à **±0,32** (×0,60 sous protection vocale), avec l'ITD/ombre de tête correspondants de `SpatialUnit` ;
- **respiration de perspective** (0,040 Hz) sur distance, élévation, largeur, réflexions, pilotée par l'activité musicale ;
- **transitions par moment** : BUILD ouvre et rapproche progressivement, DROP élargit et approfondit, BREAK concentre, avec les azimuts corps/aigu adaptés à l'énergie.

## 2. Directives (mesurées sur les 14 matériaux)

| Paramètre | Valeur |
|---|---|
| `orbitMix` | 0,43–0,82 (0,58 + 0,24·énergie en BUILD ; 0,82 sur pop/électro/rock/mono) |
| `wideMix` | 0,42–0,82 (0,56 + 0,28·énergie en BUILD) |
| Sec résiduel `dry` | **0,00** (0,24 pour `calm_piano` seulement) |
| Azimut corps (cap 0,32 ; voix ×0,60) | **0,05–0,28 appliqué** (min `calm_piano` 0,05, max 0,28 sur les titres énergiques) |
| Azimut aigu (cap 0,75 ; voix ×0,60) | **0,12–0,63 appliqué** (min `calm_piano` 0,12, max 0,63) |
| ITD | corps 14–75 µs, aigu **39–205 µs** |
| Distance / élévation | 0,37–0,60 / 0,07–0,10 |
| Réverb | −14,8…−9,3 dB (+2,6 dB de wet `ReverbUnit`), sans basses |
| Largeur Immersive / air / réflexions | 0,76–0,94 / 0,48–0,66 / 0,50–0,72 |

## 3. Effet mesuré (14 matériaux)

| Indicateur | CINEMATIC | Référence DIRECTOR |
|---|---|---|
| ΔRMS | −1,11…+0,96 dB | −0,44…+1,12 |
| Δ side moyen | **+1,42 pt** (max +4,61) | +0,44 pt |
| Δ low / sub 20–100 | −0,62…+0,92 / **−0,81…+0,02 dB** | −0,61…+0,71 / −0,83…+0,02 |
| Δ bande corps | −0,41…+1,27 dB | −0,10…+1,33 |
| Balayage d'équilibre L/R (moyenne) | **8,4 dB** (aigu 8,1) | 6,3 dB (aigu 6,0) ; origine 5,2 |
| Corrélation de sortie | 0,07…1,00 | 0,02…1,00 |
| Crête / true-peak | −15,68…−0,26 dBFS / ≤ +0,11 dBTP | ≤ −0,26 / +0,11 |
| Gardien | neutre 1,1–13,1 % ; veto moyen **0,91 %** (max 5,3 %) | 0,97 % |
| Peak trim min | 0,35 (3 masters 0 dBFS) | 0,35 |
| Coût | 113,2 µs/bloc moyen | 123,7 µs/bloc |

- **Plus large que DIRECTOR** : le `wideMix` demandé est supérieur à celui de DIRECTOR sur 14/14 matériaux (test `V027BenchQcTest`), l'orbite demandée aussi ; le Δ side est supérieur sur 9/14 (les 5 autres : pièces calmes ou déjà très larges où DIRECTOR est déjà à son plafond).
- **Plus « mobile »** : le balayage d'équilibre dépasse l'origine de ≥ 2 dB sur 6/14, l'aigu fait 2,4–15,7 dB de balayage (contre 1,4–14,8 pour DIRECTOR), et l'ITD aigu atteint 205 µs là où DIRECTOR reste à 0.

## 4. Limites

- Sur les pièces calmes (`calm_piano`), le mouvement est volontairement réduit (azimut corps 0,05, aigu 0,12, ITD aigu 39 µs).
- Les mouvements restent lents (0,040–0,045 Hz) : ce n'est pas une orbite ; le rythme est porté par les transitions de moment (build/drop/break) dont l'effet dépend de la détection de moment v0.26.
- Aucune écoute humaine : la perception de « perspective qui change » n'est pas vérifiée.
