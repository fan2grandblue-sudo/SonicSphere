# Comparaisons A/B et mesures v0.30

Toutes les mesures sont issues de `V030AbComparisonTest`, `V030BenchQcTest`, `V030StabilityTest` sur
JVM desktop (48 kHz), sans écoute humaine ni appareil. Les CSV et WAV sont dans
`docs/measurements/v030/` (65 WAV PCM 48 kHz). Les sources sont les mêmes pour chaque paire et les
écarts de niveau sont reportés (RMS, sous-basses, bande voix) pour ne pas confondre volume et
spatialisation. **Un chiffre plus élevé n'est pas automatiquement meilleur** : un azimut max élevé peut
être un mouvement trop brusque, un GR élevé signifie que le limiteur travaille.

## 1. Versions v0.27 / v0.28 / v0.29 / v0.30 — 10 matériaux × 6 configurations (60 rendus)
`ab_versions_v030.csv` ; même lit, même style DREAMSCAPE pour v27/28/v29, trois styles v30.

| Config | az max moyen [min–max] | side boost moy. dB | réverb off % (min–moy–max) | dropouts réverb | écrêtage | \|Δ balance\| max dB | GR limiteur max dB |
|---|---|---|---|---|---|---|---|
| v027_dreamscape | 0,626 [0,213–0,806] | 0 (non instrumenté) | 0 / 21,1 / 96 | 6 | 0 | 0,58 | 0,27 |
| v028_dreamscape | 0,497 [0,002–0,928] | 0 / 3,22 / 4,59 | 0 / 20,9 / 100 | 3 | 0 | 0,60 | 0,27 |
| v029_dreamscape | 0,627 [0,346–0,988] | 2,99 / 3,63 / 4,43 | **0 / 0 / 0** | 0 | 0 | 0,93 | 6,60 |
| v030 DIRECTOR | **0,165** [0,077–0,214] | 0,38 / 1,79 / 2,68 | 0 / 29,8 / 100 | 0 | 0 | **0,32** | 6,40 |
| v030 CINEMATIC | 0,436 [0,251–0,482] | 0,58 / 2,93 / 4,69 | 0 / 21,0 / 70 | 0 | 0 | 0,49 | 6,30 |
| v030 DREAMSCAPE | 0,374 [0,281–0,435] | 0,69 / 3,48 / 5,10 | 0 / 20,8 / 70 | 0 | 0 | 0,46 | 6,42 |

Interprétation : v0.27/v0.28 avaient déjà des azimuts max élevés mais des dropouts de réverbération
(6 et 3) et un side boost nul/non mesuré pour v27 ; v0.29 avait la spatialisation mais **aucune**
extinction de réverbération (off 0 %, jusqu'à 6 dropouts ? ici 0 dropout pour v29 mais queue coupée
ailleurs, cf. `tail_v030.csv`) et un déséquilibre jusqu'à 0,93 dB. v0.30 réduit l'azimut max de
DIRECTOR (gestes naturels) tout en gardant CINÉMATIQUE/DREAMSCAPE amples, avec 0 dropout, 0 écrêtage,
|Δ balance| ≤ 0,49 dB (et côté source, sans compensation).
Limites des comparaisons : v27/v28 n'exposent pas `usable_pct`/`side_db` de la même façon ; le banc
compare des styles DREAMSCAPE pour les versions, donc v27/v28/v29 ne sont pas comparés à DIRECTOR.

## 2. Trois modes SMART v0.30 — 10 matériaux (`modes_v030.csv`)
| Mode | az max [min–moy–max] | side boost [min–moy–max] dB | réverb off % [min–moy–max] | réverb moy. dB [min–max] | side sortie % [min–moy–max] | gestes distincts [min–moy–max] | durée moy. geste s | GR max dB |
|---|---|---|---|---|---|---|---|---|
| DIRECTOR | 0,08–0,17–0,21 | 0,38–1,79–2,68 | 0–29,8–100 | −60,0…−19,1 | 0,1–20,2–51,2 | 3–4,1–6 | 1,14–1,83–2,67 | 6,40 |
| CINEMATIC | 0,25–0,44–0,48 | 0,58–2,93–4,69 | 0–21,0–70 | −50,1…−12,2 | 0,3–23,6–52,4 | 4–4,8–6 | 1,14–1,48–1,72 | 6,30 |
| DREAMSCAPE | 0,28–0,37–0,43 | 0,69–3,48–5,10 | 0–20,8–70 | −49,9…−9,4 | 0,4–25,0–52,5 | 3–3,8–5 | 1,14–1,92–2,67 | 6,42 |

Extrait structuré 12 s : DIRECTOR azAbs 0,062 / azMax 0,210 / side 2,22 dB / réverb off 6,7 % ;
CINÉMATIQUE 0,141 / 0,478 / 3,86 / 4,3 % ; DREAMSCAPE 0,135 / 0,421 / 4,48 / 4,3 % ; gestes distincts
6 / 6 / 5, changements 5 / 6 / 4. Test `V030AbComparisonTest` : pour chaque matériau az max
CINÉMATIQUE et DREAMSCAPE > DIRECTOR + 0,04 ; side boost CINÉMATIQUE > DIRECTOR + 0,3 dB sur
`hot_bass_voice`, `brickwall_pop`, `structured_track` ; gestes structurés ≥ 4 distincts, 2–20
changements. **Interprétation** : la différenciation DIRECTOR vs les deux autres est nette en
paramètres et sortie ; CINÉMATIQUE vs DREAMSCAPE diffèrent surtout par le side (+0,55 dB), la reverb
(−1,3 dB de moyenne), l'air (0,146 vs 0,154 mesuré sur structured) et la durée des gestes plus longue
en DREAMSCAPE — écart plus fin, **à confirmer à l'écoute**.

## 3. Reverb Room ON vs OFF — DREAMSCAPE, 5 matériaux (`reverb_ab_v030.csv`)
Les colonnes `delta_*_vs_on_db` sont **OFF moins ON** (une valeur négative = OFF est plus bas que ON).

| Matériau | ΔRMS total OFF/ON dB | Δsub dB | Δvoix dB | p05 voix ON / OFF | pas voix ON / OFF dB | couplage voix/basses ON / OFF | GR ON / OFF dB | diff RMS vs ON dB |
|---|---|---|---|---|---|---|---|---|
| structured_track | −0,19 | 0,00 | −0,46 | −0,38 / −0,43 | 5,35 / 2,71 | 0,31 / 0,17 | 0,00 / 0,00 | −35,2 |
| hot_bass_voice | −0,07 | −0,02 | −0,22 | −0,26 / −0,34 | 2,28 / 1,35 | −0,35 / −0,25 | 2,28 / 2,15 | −27,8 |
| calm_piano | −0,01 | 0,00 | −0,03 | −0,23 / −0,23 | 0,73 / 0,59 | −0,25 / −0,28 | 0,00 / 0,00 | −56,8 |
| melancholic_nocturne | +0,02 | +0,01 | +0,02 | −0,60 / −0,60 | 1,33 / 1,33 | 0,40 / 0,42 | 0,00 / 0,00 | −51,0 |
| compressed_mix | +0,11 | +0,09 | +0,24 | −5,87 / −5,40 | 3,05 / 3,05 | −0,36 / −0,36 | 6,42 / 6,62 | −27,4 |

Réverbération off forcée : 100 % des ticks, moyenne −60 dB. Interprétation : aucune preuve que la
reverb soit la cause du pompage voix/basses (couplage et p05 quasi identiques ON/OFF, Δ sub ≤ 0,09 dB,
Δ GR ≤ 0,20 dB). En revanche, sur `structured_track`, ON augmente les pas de voix (5,35 vs 2,71 dB)
et `hot_bass_voice` (2,28 vs 1,35) : interaction secondaire réelle entre reverb/mix spatial et bande
voix, réduite par le gate et la montée/descente lentes mais pas éliminée.

## 4. SMART v0.30 vs anciens presets (`presets_v030.csv`, 2 matériaux)
| Preset | hot_bass : moyenne / abs moy. / max / dérive dB | structured : moyenne / abs moy. / max / dérive dB | side sortie % (hot / struct) | ΔRMS dB | crête | écrêtage |
|---|---|---|---|---|---|---|
| 3D | 0,09 / 0,09 / 0,11 / 0,02 | 0,13 / 0,16 / 0,45 / −0,38 | 0,3 / 4,2 | +0,19 / +0,21 | 0,97 / 0,39 | 0 |
| 4D | −0,26 / 7,06 / 9,77 / 16,85 | −1,23 / 5,87 / 9,45 / −2,81 | 12,8 / 18,4 | −1,99 / −2,14 | 0,97 / 0,35 | 0 |
| 8D | −2,07 / 7,23 / 10,29 / 0,78 | +0,63 / 5,84 / 9,71 / +5,82 | 15,6 / 20,6 | −1,75 / −2,04 | 0,97 / 0,38 | 0 |
| 16D | −1,74 / 1,74 / 3,55 / 0,96 | −0,02 / 2,62 / 6,15 / 8,31 | 1,8 / 9,3 | −2,27 / −2,27 | 0,91 / 0,36 | 0 |
| atmos_360 | 0,15 / 0,15 / 0,17 / 0,03 | 0,06 / 0,12 / 0,19 / −0,09 | 0,2 / 7,5 | −1,25 / −1,72 | 0,97 / 0,34 | 0 |
| SMART DIRECTOR | −0,05 / 0,09 / 0,29 / 0,06 | 0,09 / 0,18 / 0,78 / −0,04 | 0,2 / 9,0 | −0,06 / +0,15 | 0,97 / 0,42 | 0 |
| SMART CINEMATIC | −0,09 / 0,24 / 0,49 / 0,70 | −0,34 / 0,48 / 1,12 / 0,62 | 1,5 / 15,1 | −0,14 / +0,26 | 0,97 / 0,43 | 0 |
| SMART DREAMSCAPE | −0,36 / 0,42 / 0,91 / −0,21 | −0,38 / 0,61 / 1,68 / 0,48 | 3,5 / 17,8 | −0,11 / +0,32 | 0,97 / 0,45 | 0 |

Interprétation : les anciens 4D/8D/16D restent **plus spectaculaires** (|balance| max 9–10 dB) mais
perdent 1,8–2,3 dB de niveau et déséquilibrent fortement (dérive jusqu'à 16,85 dB en 4D sur basses
chaudes) ; SMART v0.30 reste équilibré (|moyenne| ≤ 0,38 dB, max 1,68 dB, dérive ≤ 0,70 dB) avec un
side boost réel (jusqu'à +17,8 % de side) et sans perte de niveau notable. 3D et atmos_360 sont
quasi statiques (mouvement ≤ 0,45 dB) : ce sont des effets de largeur/lit, pas des trajectoires.
Tous les anciens presets restent rendus, finis, sans écrêtage ; **aucun n'a été supprimé**.

## 5. Fichiers WAV et reproductibilité
`docs/measurements/v030/wav/` contient 67 fichiers PCM 48 kHz : sources, paires avant/après
(`before_after_*`), rendus par mode/version, `bench_*`, `reverb_*`, `preset_*`. `scripts/analysis_v030.py`
recalcule les statistiques principales des CSV (équilibre, crêtes, GR, reverb) ; `V030BenchQcTest`
vérifie l'intégrité du banc (3 tests). Les niveaux ne sont pas réégalisés entre fichiers : comparer à
l'oreille en tenant compte des ΔRMS indiqués.
