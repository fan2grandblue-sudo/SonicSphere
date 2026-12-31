# Comparaisons A/B V0.30 → V0.32 → V0.33 → V0.34

Mesures **desktop JVM** (48 kHz, blocs de 256) via `V034Chain` : chaîne réelle `SmartEngine` +
`EngineCore`, 16 matériaux synthétiques, 3 modes SMART, 4 versions. `v031` n'est pas dans le banc
V0.34 (comparé en V0.31/V0.32 ; le banc V0.34 compare v030, v032, v033, v034 comme spécifié §9).
**Aucune écoute humaine, aucun Pixel 6a.** Chiffres : `docs/measurements/v034/ab_v034.csv`
(192 lignes). Synthèse reproductible : `python3 scripts/analysis_v034.py`.

## 1. Synthèse voix / espace / protection (moyenne 16 items)

| Indicateur | DIRECTOR v33 → v34 | CINEMATIC v33 → v34 | DREAMSCAPE v33 → v34 | v0.30 (DIR/CINE/DREAM) |
|---|---|---|---|---|
| Voix p05 (dB) | −0,639 → **−0,566** | −0,838 → **−0,566** | −0,781 → **−0,571** | −0,830 / −1,012 / −1,114 |
| Pas vocal max 1 s (dB) | 2,199 → 2,343 (+0,14) | 2,769 → 3,123 (+0,35) | 3,274 → 3,502 (+0,23) | 1,821 / 2,424 / 2,774 |
| Pan excursion (dB) | 6,69 → 6,68 | 8,37 → 8,01 (−4,3 %) | 7,96 → 7,77 (−2,4 %) | 4,63 / 5,91 / 6,17 |
| Vitesse pan (dB/s) | 49,9 → 50,4 | 51,0 → 50,5 | 48,4 → 48,2 | 41,1 / 42,4 / 43,6 |
| Side sortie (%) | 18,66 → **19,22** | 23,42 → **25,57** | 25,24 → **26,50** | 16,29 / 19,24 / 20,41 |
| Corrélation | 0,628 → **0,616** | 0,532 → **0,489** | 0,495 → **0,469** | 0,676 / 0,616 / 0,594 |
| Excursion de largeur (pt) | 35,0 → **35,6** | 41,5 → **43,2** | 44,2 → **45,8** | 30,9 / 38,7 / 41,2 |
| `az_abs` moyen | 0,190 → 0,204 | 0,451 → 0,444 | 0,462 → 0,454 | 0,065 / 0,169 / 0,151 |
| Biais final signé (dB) | −0,026 → −0,017 | −0,039 → −0,066 | −0,030 → −0,033 | −0,024 / −0,189 / −0,189 |
| Erreur abs. balance (dB) | 0,444 → 0,443 | 0,661 → **0,544** | 0,669 → 0,672 | 0,155 / 0,427 / 0,471 |
| GR limiteur moyenne (dB) | 0,376 → 0,389 | 0,396 → 0,412 | 0,406 → 0,416 | 0,471 / 0,496 / 0,487 |
| GR limiteur max moyenne (dB) | 1,141 → 1,219 | 1,137 → 1,248 | 1,224 → 1,331 | 1,605 / 1,761 / 1,803 |
| True-peak estimé moyen | 0,795 → 0,806 | 0,808 → 0,827 | 0,816 → 0,824 | 0,774 / 0,785 / 0,790 |

Lecture honnête :
- **Voix** : le p05 (bas de niveau vocal) progresse fortement (+0,07 à +0,27 dB vs v0.33, +0,26 à
  +0,54 dB vs v0.30), grâce au **gain dry lissé** (τ 3 s) et au side boost symétrique. En
  revanche, le **pas vocal maximal** augmente (+0,14/+0,35/+0,23 dB vs v0.33) : les gestes V0.34
  sont plus amples et la dynamique globale du morceau varie davantage. C'est une régression
  résiduelle assumée, chiffrée ici et dans `LIMITS_V034.md`.
- **Espace** : side +0,56 à +2,15 pts, corrélation −0,012 à −0,043, excursion de largeur +0,6 à
  +1,7 pt, azimut moyen ≥ v0.33, **excursion de pan en dB légèrement inférieure en CINE/DREAM**
  (−4,3 % / −2,4 %) : l'image plus large et plus diffuse dilue mécaniquement l'écart de niveau
  L/R par fenêtre. Les croisements gauche/droite réels augmentent (CINE 12,6 vs 11,6 ; DIR 9,4 vs
  8,4) et les gestes sont plus variés (6,6 vs 6,0 en CINE ; 5,4 vs 5,0 en DREAM ; 4,0 vs 3,9 en DIR).
- **Balance** : biais amélioré en DIR/CINE, quasi identique en DREAM (voir §3).
- **Protection** : GR moyenne ≤ v0.30 partout, GR max ≤ v0.30 partout, 0 écrêtage dur.

## 2. Pires cas V0.34 (48 rendus)

| Indicateur | Pire | Moyenne | Commentaire |
|---|---|---|---|
| Voix p05 | −6,32 dB | −0,567 dB | `electronic_dense` (matériau saturé) ; V0.33 −7,0 |
| Pas vocal max | 8,65 dB | 2,989 dB | `sudden_transitions` (transition brutale dans l'entrée) |
| True-peak estimé | **1,0532** | 0,819 | `fast_percussion` DIRECTOR (V0.33 1,0453 sur `compressed_mix`) |
| Crête pré-limiteur | 1,792 | 0,980 | `compressed_mix` |
| GR max | 5,33 dB | 1,266 dB | `compressed_mix` (V0.30 6,42 ; V0.33 5,40) |
| GR moyenne | 3,53 dB | 0,406 dB | `compressed_mix` (V0.30 4,54 ; V0.33 3,54) |
| Crête de sortie | 0,9698 | 0,805 | plafond limiteur 0,97 respecté |
| Écrêtage dur | 0 | 0 | aucun |
| Rest limiter réduction max | **−7,07 dB** | −1,26 | `electronic_dense` CINEMATIC (V0.33 −6,09) |
| Wet guard min | −2,61 dB | −0,72 | texture seule (voix/aigu jamais réduits : 1,000) |
| Trim wet voix / aigu | 1,000 / 1,000 | — | jamais réduits |
| Dry core moyen | 0,900 | 0,919 | plancher 0,83 respecté |
| Tasseur basses actif | 66,7 % | 7,4 % | `powerful_bass` transitoire ; moyenne < 15 % |
| Δ sub / Δ 60–180 Hz | −4,04 / −3,75 dB | −0,33 / −0,22 | `compressed_mix` / `powerful_bass` ; moyenne ≥ v0.30 − 0,02 |
| Voice motion guard min | 0,865 | 0,888 | jamais < 0,80 |
| Ticks exploitables | 100 % | 100 % | 192/192 |

## 3. Balance adaptative (10 signaux, 3 modes — `balance_v034.csv`)

Agrégats sur les 8 signaux à deux canaux (les 2 pans durs `pan_left_hard`/`pan_right_hard`, à
canal muet, sont vérifiés séparément pour la conservation du côté) :

| Mode | \|biais\| moyen v0.33 → v0.34 | Erreur abs. 1 s v0.33 → v0.34 | Pan excursion v0.33 → v0.34 | Correction max |
|---|---|---|---|---|
| DIRECTOR | 0,493 → **0,452 dB** | 1,175 → 1,236 dB (+0,061) | 10,58 → 10,58 dB | 2,30 dB |
| CINEMATIC | 0,474 → **0,278 dB** | 1,477 → **1,295 dB** | 13,35 → 12,89 dB | 2,04 dB |
| DREAMSCAPE | 0,836 → **0,721 dB** | 1,357 → **1,318 dB** | 11,86 → 11,54 dB | 2,23 dB |

- Signal centré : sortie DIR −0,09 → −0,22 ; CINE −0,23 → −0,18 ; DREAM **−1,07 → −0,88 dB**
  (le déséquilibre résiduel DREAM est réduit mais pas éliminé : −1,32 dB de biais moyen).
- Pan doux gauche (entrée +8,87 dB) : DIR 10,54 → 10,16 ; CINE 10,24 → 9,88 ; DREAM 9,00 → 8,69.
  Le panoramique volontaire est conservé (signe et amplitude), avec un léger recentrage
  uniquement dû à l'élargissement/dilution, pas d'annulation.
- `stereo_movement` : excursion CINE 31,56 dB, DREAM 28,66 dB, DIR 31,51 dB ; le mouvement
  original n'est pas annulé. Pans durs : signe conservé.
- Les corrections finales par bande restent ≤ 2,4 dB (max observé 2,30 dB) et la pente ≤ 0,60 dB/s.

## 4. Spatialisation (8 items × v0.33/v0.34 × 3 modes — `spatial_v034.csv`)

| Indicateur | DIRECTOR | CINEMATIC | DREAMSCAPE |
|---|---|---|---|
| Pan excursion (dB) | 9,01 → 8,96 | 10,91 → 10,29 | 10,19 → 10,03 |
| Vitesse pan (dB/s) | 73,7 → 74,4 | 73,1 → 71,7 | 67,4 → 67,1 |
| Croisements G/D (moy.) | 8,4 → **9,4** | 11,6 → **12,6** | 11,6 → 11,5 |
| Side moyen (%) | 19,11 → **19,56** | 27,67 → **30,22** | 31,02 → **32,59** |
| Excursion side (pt) | 33,4 → **34,3** | 43,3 → **46,0** | 46,8 → **49,8** |
| Corrélation moyenne | 0,640 → **0,631** | 0,463 → **0,408** | 0,389 → **0,355** |
| Excursion largeur (pt) | 34,0 → **34,2** | 45,0 → **48,1** | 47,7 → **50,8** |
| `az_abs` / `az_high_abs` / `az_air_abs` | 0,187/0,322/0,320 (v33 0,170/0,309/0,310) | 0,431/0,442/0,418 (v33 0,432/0,440/0,400) | 0,445/0,448/0,454 (v33 0,443/0,444/0,458) |
| Écart-type distance / élévation | 0,192 / 0,021 (v33 0,193/0,018) | 0,211 / 0,027 (v33 0,218/0,025) | 0,201 / 0,062 (v33 0,208/0,048) |
| Gestes distincts / exécutions / durée moy. | 4,0 / 4,8 / 1,79 s (v33 3,9/4,6/1,83) | 6,6 / 7,9 / 1,04 s (v33 6,0/7,2/1,13) | 5,4 / 6,5 / 1,27 s (v33 5,0/5,8/1,49) |
| Trajectoires distinctes (set global du mode) | 3,1 en moyenne par item | 5,6 | 4,4 |

Différences entre modes (v0.34, signal final) :
- **DIRECTOR** : plus étroit (side 19,2 %, corr 0,616), gestes longs (1,79 s), azimut modéré
  (0,204), 4,8 gestes par item ; naturel et stable.
- **CINEMATIC** : le plus large après DREAM ? side 25,6 %, corr 0,489, largeur +43,2 pt,
  gestes les plus courts (1,04 s), le plus de croisements (12,6) et de gestes distincts (6,6),
  `RAPID_*`, `CONVERGE_OPEN`, `DEPTH_PUSH/PULL`.
- **DREAMSCAPE** : le plus large (side 26,5 %, corr 0,469, largeur +45,8 pt), le plus
  d'élévation (eStd 0,062 vs 0,027 CINE / 0,021 DIR) et de profondeur, gestes moyens 1,27 s,
  `ORGANIC`, `SPIRAL_IN/OUT`, orbites.

## 5. Distorsion (étage seul — `distortion_v034.csv`)

| Test | v0.30 | v0.32 | v0.33 | v0.34 |
|---|---|---|---|---|
| THD 440 Hz, 0,35 FS | −69,43 | −69,13 | −72,30 | **−72,80 dB** |
| THD 440 Hz, 0,90 FS | −69,33 | −54,90 | −71,84 | **−71,83 dB** |
| THD 440 Hz, 0,98 FS | −69,36 | −54,91 | −71,40 | **−71,37 dB** |
| IMD 1,00+1,35 kHz, 0,30 | −70,51 | −73,21 | −68,50 | −69,12 dB |
| IMD 1,00+1,35 kHz chaud 0,42 | −70,61 | −45,06 | −67,62 | **−67,58 dB** |
| IMD 80 Hz+1 kHz, 0,30 | −62,95 | −64,23 | −57,03 | −57,04 dB |
| IMD 80 Hz+1 kHz chaud 0,45 | −62,96 | −64,24 | −57,04 | −57,08 dB |
| Signal complexe (mix), pire IMD | — | — | −57,06 | −57,06 dB |

V0.34 conserve les gains THD/IMD de V0.33 (écarts < 0,06 dB). La limite connue de la paire
80 Hz + 1 kHz (−57 dB vs −63 dB en V0.30) reste présente, inchangée par rapport à V0.33.

## 6. Prélecture (profils — `lookahead_profiles_v034.csv`)

Signal 6 s, 48 kHz, blocs de 256, source externe simulée (aucun appel Android) :

| Profil | Latence réelle | Futur bufferisé | Mémoire | Amorçage | CPU (ms pour 6 s, JVM) | Facteur temps réel |
|---|---|---|---|---|---|---|
| OFF | 0 ms | 0 | 2 MiB | 0 | 22,58 | 265,7× |
| 0,5 s | 500 ms | 500 ms / 24 000 éch. | 2 MiB | 24 000 éch. | 7,32 | 819,2× |
| **1,0 s (recommandé)** | 1 000 ms | 1 000 ms / 48 000 éch. | 2 MiB | 48 000 éch. | 2,52 | 2 376,9× |
| 2,0 s | 2 000 ms | 2 000 ms / 96 000 éch. | 2 MiB | 96 000 éch. | 1,86 | 3 225,2× |
| 3,0 s | 3 000 ms | 3 000 ms / 144 000 éch. | 2 MiB | 144 000 éch. | 1,66 | 3 606,8× |

Interprétation : la latence réelle est exactement D (aucun échantillon non capturé), le coût
mémoire est fixe (2 MiB), aucun underrun. Les valeurs CPU basses avec D grand reflètent la
fraction de secondes réellement traitées après l'amorçage dans le test ; elles ne sont **pas**
transposables au Pixel 6a. Le test dédié vérifie aussi : OFF bit-exact, flush → temps réel
immédiat, réarm, repli sans coupure, pause/reprise, seek, changement de piste, buffer vide/plein.

## 7. Performance et mémoire (JVM)

- Débit (`performance_v034.csv`) : **19,6× / 20,0× / 21,4×** temps réel (v0.33 20,7/22,3/22,6× ;
  v0.30 21,4/23,2/23,8×) ; pire item 11,4× / 12,1× / 15,5×. Surcoût ≈ 4–6 % vs v0.33 (étage
  plus riche : 27 gestes, servo de balance final, garde de mouvement voix, anneau de prélecture).
- Mémoire (`memory_v034.csv`) : tas JVM +107,8 Mo sur 192 rendus (JVM desktop ; **pas** la RSS
  Android). Anneau de prélecture : 2 MiB fixes.
- Aucune allocation dans le thread audio (tableaux préalloués, `@Volatile` pour l'état).

## 8. Protocole d'écoute recommandé (non exécuté ici — aucun Pixel 6a)

1. Installer l'APK, vérifier le SHA-256, activer SMART (un mode à la fois), prélecture 1 s.
2. Source locale WAV : vérifier que la timeline/cues se chargent (préanalyse hors ligne).
3. Source externe (YouTube/Musicolet) : vérifier la latence de 1 s, la fluidité au seek/pause et
   le repli si la capture est refusée (DRM).
4. Comparer à l'oreille DIRECTOR / CINEMATIC / DREAMSCAPE sur : voix seule, voix+basses,
   électronique dense, percussions rapides, morceau compressé, transition soudaine.
5. Consigner : pompage vocal, déplacement de la voix, stabilité des basses, naturel de l'image,
   amplitude perçue des mouvements, gêne éventuelle liée à la latence de prélecture.
