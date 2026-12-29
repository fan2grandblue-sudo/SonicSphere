# Traitement des basses — v0.28.0-alpha01

**Date :** 29 décembre 2026 (UTC) · **Objet :** comment les basses sont traitées en v0.28 : indépendantes, jamais élargies, jamais déplacées, jamais boostées.
**Voir aussi :** [DSP_DIAGNOSTICS_V028.md](DSP_DIAGNOSTICS_V028.md) · [SMART_ARCHITECTURE_V028.md](SMART_ARCHITECTURE_V028.md) · [SPATIAL_ENGINE_COMPARISON_V028.md](SPATIAL_ENGINE_COMPARISON_V028.md) · [mesures](../measurements/v028/README.md).
**Aucune écoute humaine.**

## 1. Chaîne des basses dans `MusicSpatialStageV028`

```
entrée ──► HP4 180 Hz (2 biquads HP) ─────► scène ──► split aigu 1,4 kHz, moteurs spatiaux, side boost, réverb
        └─► LP4 180 Hz (2 biquads LP) ──┐
            LP2 100 Hz (mesure) ────────┴─► lowOut = LP4(180)·x + (bassF − 1)·LP2(100)·x      (bassF = 10^(curBassDb/20), curBassDb ∈ [−1,5 ; 0] dB)
sortie = lowOut + g · rest          (g = rider RMS × peak guard ; rest = couche spatiale sans basses)
```

- **Séparation LR4 180 Hz** : `scène` (HP) + `low` (LP) = toute-passe plate (pas de trou ni de bosse de raccord ; l'ancien « HP8 » v0.27 avait −9,4 dB à 196 Hz et +2,4 dB vers 300 Hz).
- **`lowOut` n'entre dans aucun moteur** : ni `SpatialUnit`, ni `ImmersiveUnit`, ni `ReverbUnit`, ni side boost, ni auto-level. Il est seulement **coupé** (Bass Intelligence, `bassTrimDb ∈ [−1,5 ; 0]` ou 0 ; toute demande positive est ramenée à 0 : `coerceIn(−1,5, 0)`).
- La coupure est appliquée à la **bande LP2 100 Hz** : `lowOut = LP4(180) + (bassF−1)·LP2(100)`. Le grave profond (20–100 Hz) est coupé, la zone 100–180 Hz reste au niveau de la source.
- **Le rider RMS et le peak guard n'agissent que sur `g·rest`** : les basses ne sont ni compressées, ni pompées par la compensation de niveau.
- **Mesure** : bande sub 20–100 Hz (HP 20 + LP2 100 sur l'entrée et sur la sortie), bande basse 20–180 Hz ; télémétrie `bassBandDeltaDb` (même LP2 100 sur la sortie) pour le gardien (limite 1,8 dB).

## 2. Ce que le directeur demande

- **Bass Intelligence** (analyse locale) peut demander une coupure `bassTrimDb` négative quand le contenu est à basses excessives ; jamais de boost.
- Banc v0.28 : `max_bass_req = 0,000` sur les 60 rendus SMART (20 matériaux × 3 styles) ; `tel_peak_trim_min` moyen 0,95 / 0,95 / 0,93 (le peak guard n'est pas un outil de basses).
- Vérifié par `V028StageTest.crossoverKeepsVoiceFundamentalsBalancedAndBassTrimCutsOnly` :
  - ton 196 Hz + 60 Hz, demande `bassTrimDb = −1,2` → coupure mesurée **−1,07 dB** sur la bande 20–100 Hz raide (une mesure à un seul LP2 donne −0,66 dB car la fondamentale 196 Hz fuit dans la bande) ;
  - demande positive `+3,0 dB` → appliquée **0,000 dB** (mesuré −0,01 dB) ;
  - scène lourde (orbite 0,9, largeur 0,5, azimut 0,9, side +6 dB, réverb −8 dB) → basses **−0,04 dB** (indépendantes de la scène).

## 3. Résultats mesurés (20 matériaux, `ab_summary_v028.csv`)

| Indicateur | DIRECTOR | CINEMATIC | DREAMSCAPE | Anciens 4D / 8D | Anciens 16D / atmos_360 |
|---|---|---|---|---|---|
| Δ sub 20–100 Hz moyen | **−0,40 dB** | **−0,40 dB** | **−0,47 dB** | −2,08 / −2,20 dB | −2,64 / −2,47 dB |
| Δ sub plage | −0,94 ; +0,01 | −1,06 ; +0,14 | −1,06 ; 0,00 | — | — |
| Δ low 20–180 Hz moyen | −0,52 dB | −0,55 dB | −0,65 dB | −2,06 / −2,15 dB | −2,58 / −4,23 dB |
| Δ low plage | −1,11 ; −0,06 | −1,22 ; −0,10 | −1,36 ; −0,13 | — | — |
| Boost de sub (> 0 dB) | non (max +0,01) | non (max +0,14, `piano_solo`) | non (max 0,00) | oui, pertes | pertes |
| Écart inter-modes du Δ sub (par matériau) | ≤ **0,71 dB** (`piano_solo` : −0,29 / +0,14 / −0,57 ; `voice_solo` 0,68) | | | | |

**Lecture :**
- Les basses ne sont **jamais augmentées** : maximum mesuré +0,14 dB (`piano_solo` CINEMATIC, matériau sans vrai sub ; pied du crossover dans la mesure LP2 100), +0,01 dB sur `heavy_bass`/`drums_perc`.
- Les baisses de −0,7 à −1,06 dB apparaissent sur les matériaux à basses dominantes (`heavy_bass` −0,76/−0,79/−0,78, `drums_perc` −0,69, `electro_dance` −0,73/−0,75/−0,74, `centered_mix` −0,76/−0,77/−0,76, `wide_stereo_electronic` −0,94/−1,06/−1,03) : c'est la **coupure Bass Intelligence** (jamais un effet du mix spatial). Sur les autres matériaux, le Δ sub est entre −0,6 et +0,1 dB (pied du crossover 180 Hz dans la mesure 20–100 Hz).
- Les trois styles partagent **presque la même basse** : écart inter-modes ≤ 0,71 dB, dû uniquement au pied du crossover (la couche spatiale > 180 Hz contribue un peu à la mesure LP2 100 sur les matériaux pauvres en sub). Le chemin basse (`lowOut`) est, lui, identique pour les trois styles.
- `delta_low_db` (20–180 Hz) est toujours **négatif ou nul** (−1,36…−0,06 dB) : la zone 100–180 Hz n'est pas renforcée.
- À titre de comparaison, les anciens modes 4D/8D/16D/atmos_360 **creusent** le sub de −2,08 à −2,64 dB en moyenne (et jusqu'à −2,64 dB), parce qu'ils font tourner et élargissent les basses avec le mix ; SMART ne le fait pas.

## 4. Effet sur le niveau global

La coupure de basses sur un matériau dominé par le grave abaisse le RMS total, et le rider ne peut pas compenser avec la petite scène médium-aigu :

| Matériau | Δ sub | ΔRMS DIR / CINE / DREAM |
|---|---|---|
| `heavy_bass` | −0,76 / −0,79 / −0,78 dB | −0,63 / −0,67 / −0,66 dB |
| `drums_perc` | −0,69 dB | −0,46 / −0,46 / −0,47 dB |
| `electro_dance` | −0,73 / −0,75 / −0,74 dB | −0,31 / −0,37 / −0,38 dB |
| `centered_mix` | −0,76 / −0,77 / −0,76 dB | +0,03 / −0,13 / −0,07 dB |

Le gardien (limite basses 1,8 dB, RMS 2,2 dB) n'est jamais déclenché par les basses sur le banc (max `tel_bass_delta_absmax_db` = 1,28 / 1,47 / 1,51 dB, valeurs lissées internes).

## 5. Limites

1. **Pas de gestion « élargir / déplacer / approfondir les basses »** : la v0.28 garde les basses au centre, hors moteurs. C'est un choix assumé (qualité, compatibilité mono, pas de perte de sub) ; la mission l'autorisait (« le moteur peut choisir de les maintenir au centre »).
2. La mesure « sub 20–100 Hz » inclut le pied du crossover 180 Hz de la couche spatiale ; d'où l'écart inter-modes ≤ 0,71 dB sur `piano_solo` alors que `lowOut` est identique.
3. Aucune écoute : on ne sait pas si la coupure ≤ 1,5 dB est perçue comme un manque sur `heavy_bass` ; elle n'est déclenchée que sur les contenus à basses dominantes.
4. « Hikaru Nara » et « I Really Want to Stay at Your House » **non testés**.
