# Banc A/B v0.29 — stabilité, modes, gestes, performance

**Générateurs :** `V029StabilityTest` (stabilité + queue de réverb.) et `V029AbComparisonTest` (banc A/B), relus par `V029BenchQcTest`. **48 kHz**, blocs de 256, ticks 64 ms, pré-roll 1 s, JVM desktop. **Aucune écoute humaine.**

## 1. Matériaux (10) et configurations (6)

- **5 synthétiques de stress** : `structured_track` (36 s, structure connue : intro / couplet / montée / refrain / break / reprise), `hot_bass_voice` (12 s : sub + kick lourd à 0,999 FS + voix centrée), `brickwall_pop` (12 s : master écrasé 0,999 FS, kick + voix), `bass_drop_voice` (12 s : drop de basses + voix), `dynamic_pop` (16 s : passages calmes/forts + voix).
- **5 extraits libres** (24 kHz ×2 → 48 kHz) : `electronic_dense` (12 s, master 0 dBFS), `wide_stereo_electronic` (12 s, 0 dBFS), `melancholic_nocturne` (12 s), `dynamic_orchestra` (12 s), `calm_piano` (12 s).
- **Configurations** : `v028_director/cinematic/dreamscape` (chaîne complète avec `MusicSpatialStageV028` + gardien + directeur v0.28) et `v029_*` (même chaîne avec les fichiers `*V029`), via `EngineCore` → `SmartEngine` → `EngineHub` (le même chemin que l'application), plus les originaux (référence).

## 2. Fichiers (`docs/measurements/v029/`)

| Fichier | Contenu |
|---|---|
| `ab_summary_v029.csv` | 70 lignes = 10 originaux + 10 matériaux × 6 configs ; 34 colonnes (ΔRMS, Δsub, Δcorps, Δvoix, p05/p95/min voix, pas max, oscillations, corrélation voix/basses, pas RMS, Δ dynamique, écrêtage, crête, GR limiteur, crête d'étage, neutre %, trim %, veto %, coupures rév., délai de récup., rév. min/max, usable %, sections, transitions, gestes) |
| `stability_v029.csv` | 22 lignes = 11 matériaux × v028/v029 (les 10 du banc + `reverb_tail`) |
| `tail_v029.csv` | 2 lignes : queue de réverb. après pause 0,15–3,0 s, v028 vs v029 |
| `modes_v029.csv` | 70 lignes = 10 matériaux × 7 configs : side boost moyen, Δ side, corrélation sortie, |az| moyen/max, orbite/largeur moyennes, réverb moyenne/plage, changements et types de gestes, durée moyenne, sections, transitions |
| `gestures_structured_track_v029.csv` | 1 690 lignes : timeline 36 s × 3 styles × tick 64 ms (geste, section, transition, azimut appliqué, side, orbite, largeur, réverb) |
| `performance_v029.csv` | 6 lignes : 148 s audio par config, ms réels, facteur temps réel moyen/min |
| `score_example.ssscore` | Spatial Score 16 s (12 événements) |
| `wav/` | 23 WAV PCM 16 bits 48 kHz stéréo : 6 paires avant/après (`before_after_*`), 8 WAV de banc (`bench_structured_track_*`), 3 paires de styles (`bench_hot_bass_voice_*`) |

Analyse : `python3 scripts/analysis_v029.py`.

## 3. Résultats du banc A/B (10 matériaux × 3 styles × 2 versions)

| Config | Écrêtage | Neutre max | Veto max | Coupures rév. | Délai récup. rév. | Usable min | ΔRMS [min..max] | Δsub [min..max] | Voix p05 min | Δ dyn. moy | GR limiteur max | Trim moy |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| v028_director | 0 | 13,8 % | 53,7 % | 0 | 0 | 0 %* | −1,30…+0,09 | −0,93…−0,12 | −2,36 | −0,76 | 0,3 dB | 12,0 % |
| v028_cinematic | 0 | 38,8 % | 60,6 % | 1 | 0 | 0 %* | −1,31…+0,15 | −1,02…−0,14 | −2,80 | −0,68 | 0,3 dB | 13,5 % |
| v028_dreamscape | 0 | 40,4 % | 64,9 % | 3 | 0 | 0 %* | −1,35…+0,11 | −1,00…−0,19 | −3,05 | −0,73 | 0,3 dB | 17,2 % |
| **v029_director** | **0** | **0,5 %** | **0,0 %** | **0** | **0** | **99,5 %** | −1,55…+0,09 | −1,59…−0,11 | −2,78 | −0,89 | 5,0 dB | 16,9 % |
| **v029_cinematic** | **0** | **0,5 %** | **0,0 %** | **0** | **0** | **99,5 %** | −1,52…+0,07 | −1,93…−0,12 | −3,22 | −1,04 | 5,0 dB | 21,0 % |
| **v029_dreamscape** | **0** | **0,5 %** | **0,0 %** | **0** | **0** | **99,5 %** | −1,55…+0,08 | −1,82…−0,17 | −3,38 | −0,98 | 5,2 dB | 24,4 % |

\* `usable_pct` n'existe pas en v0.28 (intelligence v0.29 non branchée) : 0 = non instrumenté, pas une mesure de qualité.

Crête finale ≤ 0,970–0,971 dans toutes les configs (limiteur 0,97). Réverbération en v0.29 : toujours dans −22…−5,5 dB (min mesuré −17,0 sur `bass_drop_voice`/`melancholic_nocturne` CINEMATIC, max −6,6 sur `bass_drop_voice` CINEMATIC), zéro coupure, zéro délai de récupération. En v0.28 : `dynamic_pop`, `structured_track`, `bass_drop_voice` (CINEMATIC/DREAMSCAPE) perdaient la réverbération (1 + 3 coupures), jusqu'à −60 dB.

### 3.1 Par matériau (v0.29)

| Matériau | Style | ΔRMS | Δsub | Δvoix | p05 | Pas voix | Corr. voix/basses | Δ dyn. | GR max | Trim | Neutre | Réverb. |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| structured_track | DIR / CINÉ / DREAM | −0,59 / −0,60 / −0,60 | −0,93 / −0,94 / −0,94 | +0,91 / +0,77 / +0,80 | −0,06 / −0,33 / −0,33 | 1,46 / 3,83 / 3,5 | 0,61 / 0,38 / 0,37 | −1,17 / −1,13 / −1,17 | 0 / 0 / 0 | 0 / 7,3 / 6,7 | 0,18 | −16,0…−13,7 / −17…−6,6 / −17…−6,6 |
| hot_bass_voice | DIR / CINÉ / DREAM | −0,51 / −0,55 / −0,57 | −0,86 / −0,90 / −0,92 | +0,75 / +0,67 / +0,63 | +0,22 / +0,21 / +0,12 | 1,04 / 1,29 / 1,27 | −0,43 / −0,51 / −0,48 | −0,61 / −0,78 / −0,63 | 1,38 / 1,45 / 1,83 | 0 | 0,53 | −16…−15,5 / −14,9…−11,3 / −14…−10,7 |
| brickwall_pop | DIR / CINÉ / DREAM | −1,55 / −1,52 / −1,53 | −1,59 / −1,55 / −1,58 | −0,41 / −0,66 / −0,65 | −1,48 / −1,56 / −1,47 | 2,25 / 2,09 / 2,25 | −0,70 / −0,63 / −0,69 | −1,83 / −1,68 / −1,75 | 3,40 / 3,00 / 3,44 | 0 | 0,53 | −13,5…−12,8 / −12,3…−11,5 / −12,4…−10,6 |
| bass_drop_voice | DIR / CINÉ / DREAM | −0,41 / −0,43 / −0,43 | −0,64 | +0,71 / +0,59 / +0,58 | −0,26 / −0,62 / −0,60 | 1,44 / 1,94 / 1,93 | −0,19 / −0,33 / −0,32 | −1,47 / −1,55 / −1,54 | 0 | 0 | 0,53 | −15,5…−13,7 / −17…−6,6 / −17…−6,6 |
| dynamic_pop | DIR / CINÉ / DREAM | −0,52 / −0,54 / −0,54 | −0,83 | +0,74 / +0,59 / +0,58 | −0,09 / −0,57 / −0,61 | 1,60 / 4,08 / 4,05 | 0,48 / 0,22 / 0,20 | −1,07 / −1,32 / −1,31 | 0,13 / 0 / 0 | 1,6 / 13,6 / 14,1 | 0,40 | −15,5…−13,7 / −17…−6,6 / −17…−6,6 |
| electronic_dense | DIR / CINÉ / DREAM | −1,27 / −1,38 / −1,37 | −0,70 | −1,01 / −1,20 / −1,20 | −2,78 / −3,22 / −3,23 | 6,36 / 7,06 / 7,00 | −0,27 / −0,30 / −0,29 | −2,40 / −3,28 / −3,13 | 5,00 / 5,02 / 5,00 | 0 | 0,53 | −16…−15,5 / −16…−11,3 / −16…−11,3 |
| wide_stereo_electronic | DIR / CINÉ / DREAM | −1,06 / −1,27 / −1,29 | −1,58 / −1,93 / −1,88 | −0,24 / −0,49 / −0,44 | −1,09 / −1,45 / −1,45 | 1,50 / 1,17 / 1,2 | −0,10 / −0,20 / −0,20 | −0,14 / −0,04 / −0,02 | 2,95 / 3,37 / 3,14 | 0 / 15,4 / 15,6 | 0,53 | −11,9…−11 / −9,8…−9,1 / −9,8…−9 |
| melancholic_nocturne | DIR / CINÉ / DREAM | +0,09 / +0,05 / +0,06 | −0,27 / −0,32 / −0,29 | +0,27 / +0,12 / +0,15 | −0,37 / −0,53 / −0,56 | 1,40 / 2,12 / 1,8 | 0,24 / 0,23 / 0,24 | +0,16 / −0,08 / −0,05 | 0 | 72,9 / 78,2 / 80,1 | 0,53 | −16…−13,7 / −17…−6,6 / −17…−6,6 |
| dynamic_orchestra | DIR / CINÉ / DREAM | +0,03 / +0,04 / +0,05 | −0,11 / −0,14 / −0,12 | +0,20 / +0,17 / +0,18 | −0,33 / −0,42 / −0,40 | 1,08 / 2,31 / 2,2 | −0,25 / −0,13 / −0,12 | −0,31 / −0,60 / −0,55 | 0 | 0 | 0,53 | −16…−13,7 / −17…−12,5 / −17…−12,4 |
| calm_piano | DIR / CINÉ / DREAM | +0,06 / +0,07 / +0,07 | −0,31 / −0,12 / −0,15 | +0,18 / +0,21 / +0,20 | −0,21 / −0,40 / −0,38 | 0,67 / 1,08 / 1,0 | −0,14 / −0,17 / −0,17 | −0,10 / −0,20 / −0,15 | 0 | 94,2 / 94,5 / 93,9 | 0,53 | −16…−13,7 / −17…−6,6 / −17…−6,6 |

(Lecture : les cellules « DIR / CINÉ / DREAM » donnent les trois styles dans l'ordre ; le CSV contient toutes les valeurs exactes. Quelques valeurs intermédiaires sont arrondies.)

Points saillants :

- **Neutre** : 0,18–0,53 % sur tous les matériaux (uniquement le pré-roll / la porte de silence) contre 8–40 % en v0.28 ; **veto 0** partout ;
- **`melancholic_nocturne`** : v0.28 40 % neutre + 52,8 % veto + réverb à −60 dB → v0.29 0,8 % neutre, 0 veto, réverb −13,4…−11,6, mais trim 78–80 % ;
- **`electronic_dense`** (master réel 0 dBFS le plus dur) : GR limiteur 5,0 dB, ΔRMS −1,27…−1,38, voix p05 −2,78…−3,23, Δ dyn. −2,4…−3,3 : c'est le cas le plus coûteux, honnêtement signalé ;
- **`calm_piano`** : trim ~94 % (scène très réduite), mais plus de neutre ni de veto.

## 4. Modes et gestes (`modes_v029.csv`)

### 4.1 Moyennes par style (10 matériaux)

| Style | Side boost | Δ side | |az| moyen | |az| max | Corr. sortie | Réverb. moy. | Changements de gestes (12 s) | Types de gestes | Durée moy. d'un geste |
|---|---|---|---|---|---|---|---|---|---|
| **DIRECTOR** | 2,25 dB | +2,59 pt | 0,071 | 0,148 | 0,65 | −14,5 dB | 4,1 | 2,7 | 4,5 s |
| **CINEMATIC** | 3,33 dB | +4,00 pt | 0,180 | 0,518 | 0,59 | −12,5 dB | 4,8 | 3,6 | 3,1 s |
| **DREAMSCAPE** | 3,71 dB | +4,62 pt | 0,235 | 0,658 | 0,57 | −10,9 dB | 3,7 | 2,6 | 4,4 s |

- **Différences auditives** : CINEMATIC et DREAMSCAPE élargissent plus que DIRECTOR (Δ side +4,00 / +4,62 vs +2,59 pt), bougent plus (|az| max 0,518 / 0,658 vs 0,148), et DREAMSCAPE a la réverbération la plus présente (−10,9 vs −12,5 vs −14,5 dB).
- **Par matériau** : side boost CINEMATIC > DIRECTOR sur 10/10 ; |az| max DREAMSCAPE > DIRECTOR sur 10/10 ; |az| max CINEMATIC > DIRECTOR sur 10/10 ; Δ side DREAMSCAPE > 0 sur 10/10 (0,11 pt sur `brickwall_pop` à 10,0 pt sur `melancholic_nocturne`).
- **Variété des gestes** : sur les matériaux de 12 s, 1 à 5 types par style (DIRECTOR 1–5, CINEMATIC 3–5, DREAMSCAPE 2–4 selon le matériau — un matériau de 12 s ne laisse pas toujours le temps à plusieurs gestes en DIRECTOR, ex. `brickwall_pop` : 1 geste de 12 s) ; sur `structured_track` 36 s : DIRECTOR 4 types, CINEMATIC 5, DREAMSCAPE 4.
- **Jamais de rotation mécanique permanente** : durée moyenne d'un geste 3,1–4,5 s sur 12 s ; 2,0–12,0 s par matériau ; pas max de l'azimut appliqué < 0,35 par tick (test d'intelligence) ; gestes prioritaires sur transitions avec cooldown 1,8 s et garde `nowMs − gStartMs ≥ 1,2 s`.

### 4.2 Timeline sur `structured_track` (36 s, `gestures_structured_track_v029.csv`)

- **DIRECTOR** — 7 changements : balayage droite → gauche (7,6 s) → divergence (10,4 s) → balayage droite → gauche (1,9 s) → convergence (3,5 s) → tenue (2,4 s) → divergence (1,9 s) → tenue (3,7 s) → convergence (4,3 s).
- **CINEMATIC** — 8 changements : arc (3,8 s) → divergence (1,9 s) → changement d'orientation (1,9 s) → divergence (10,4 s) → changement d'orientation (1,9 s) → convergence (3,8 s) → balayage droite → gauche (2,0 s) → changement d'orientation (1,9 s) → convergence (8,0 s).
- **DREAMSCAPE** — 5 changements : voyage de profondeur (5,9 s) → spirale (12,0 s) → voyage de profondeur (5,4 s) → huit (2,3 s) → arc (1,9 s) → voyage de profondeur (8,0 s).

Les 3 styles suivent le DROP (divergence/spirale/huit vers 8,5–12 s : fenêtre du drop du morceau synthétique) et le BREAK (convergence/tenue/profondeur vers 28–33 s) — testé par `V029IntelligenceTest.gesturesAreSlowModeDependentAndFollowTransitions`. Les durées de 1,9 s sont des gestes **prioritaires** déclenchés par une transition (cooldown 1,8 s) : ils sont courts mais restent ≥ 1,9 s.

## 5. Performance (`performance_v029.csv`, JVM desktop, 10 matériaux × 148 s audio)

| Config | Audio total | Temps réel écoulé | Facteur moyen | Pire matériau |
|---|---|---|---|---|
| v028_director | 148 s | 4 170 ms | 35,5× | 26,9× |
| v028_cinematic | 148 s | 3 886 ms | 38,1× | 29,2× |
| v028_dreamscape | 148 s | 3 993 ms | 37,1× | 30,3× |
| **v029_director** | 148 s | 4 275 ms | **34,6×** | 22,9× |
| **v029_cinematic** | 148 s | 4 181 ms | **35,4×** | 28,6× |
| **v029_dreamscape** | 148 s | 3 972 ms | **37,3×** | 27,6× |

La v0.29 est ≈ 3–9 % plus lente que la v0.28 sur JVM desktop (analyse musicale + gestes en plus) ; toujours > 22× temps réel sur VM partagée. **Aucune mesure sur appareil.**

## 6. Limites

1. **Aucune écoute** : les « différences auditives » sont des différences **mesurées** (side, azimut, réverb), pas une preuve perceptive.
2. 5 des 10 matériaux sont synthétiques ; « Hikaru Nara », « Black Sorrow », « Cyberpunk OST » non disponibles, non testés.
3. Mesures JVM hors temps réel sur VM partagée ; facteur temps réel non représentatif d'un Pixel 6a.
4. Les 12 s ne permettent pas d'évaluer les gestes longs (6–11 s) ni les enchaînements de sections ; seul `structured_track` fait 36 s.
5. Le libellé `verse`/`build` du classifieur heuristique reste approximatif ; le break du morceau synthétique est détecté avec ~2 s de retard.
6. `trim` élevé sur matériaux calmes (72–94 %) : scène réduite, non écoutée.
7. Les WAV sont des rendus JVM du même code que l'APK (symbole `MusicSpatialStageV029` vérifié dans le dex), pas des captures d'appareil.
