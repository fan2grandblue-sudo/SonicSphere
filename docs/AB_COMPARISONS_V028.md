# Comparaisons A/B — v0.28.0-alpha01

**Date :** 29 décembre 2026 (UTC) · **Banc :** `V028AbComparisonTest` (JVM, 48 kHz, blocs de 256, ticks 64 ms) → [`docs/measurements/v028/`](measurements/v028/README.md).
**Contrôle :** `V028BenchQcTest` (10 tests) relit les 5 CSV et les 25 WAV livrés. **Aucune écoute humaine** n'a été faite.

## 1. Protocole

- **20 matériaux** : 12 profils synthétiques générés à 48 kHz (voix seule, voix + accompagnement, piano, guitare, cordes, batterie/percussions, orchestre crescendo, électro dansante, mix très large, mix centré, basses lourdes, transitions dynamiques) + 8 extraits réels libres du corpus v0.21 (24 kHz suréchantillonnés ×2 à 48 kHz) : piano calme, nocturne mélancolique, orchestre épique, orchestre dynamique, chœur, électro dense, électro très large, électro large en retrait. **Aucun morceau commercial** ; **« Hikaru Nara » et « I Really Want to Stay at Your House » ne sont pas disponibles et n'ont pas été testés.**
- **11 configurations par matériau** : `original`, 7 anciens modes réels (`3d`, `4d`, `8d`, `16d`, `atmos_360` = `IMMERSIVE_360`, `reverb_room`, `binaural`) via `EngineCore` + `Modes.paramsFor`, et `director`, `cinematic`, `dreamscape` via `SmartEngine(enableSpatialV028 = true)` → `EngineCore` → `MusicSpatialStageV028`. **220 rendus.**
- Même extrait, même fenêtre d'analyse (2,5 s → 10,0 s pour les synthétiques, 2,5 s → 12,0 s pour les extraits réels), **même niveau source** (pas de normalisation par variante). Les niveaux de sortie sont ce que le moteur produit.
- **Comparaison A — niveau de sortie identique** : résidu de différence entre deux signaux après égalisation de leur RMS (`ab_modes_v028.csv`), plus Δ side, largeur, corrélation, balayages, ΔRMS.
- **Comparaison B — intensité de traitement comparable** : les anciens 4D/8D sont réglés à intensité 0,40 / 0,60 / 0,80 / 1,00 (`Modes.paramsFor` avec intensité réduite), sur 4 matériaux (`voice_band`, `electro_dance`, `orchestra_crescendo`, `piano_solo`) ; pour chaque triplet (matériau, ancien mode, style SMART), la ligne dont le balayage L/R est le plus proche du style est marquée `best_match_for` (`ab_intensity_v028.csv`, 96 lignes, 24 meilleurs appariements).

## 2. Livrables (`docs/measurements/v028/`)

| Fichier | Contenu |
|---|---|
| `ab_summary_v028.csv` | 220 lignes × 73 colonnes : niveaux, ΔRMS, Δ side, Δ largeur, Δ low 20–180 Hz, **Δ sub 20–100 Hz**, Δ high 2,5–10 kHz, Δ voix 300–3400 Hz, Δ corps 180 Hz–1,4 kHz, balayages (large, aigu 2,5–8 kHz, corps, bas 40–180 Hz), saut max, zero-run, ticks actif/neutre/veto, demandes max du directeur, télémétrie appliquée, µs/bloc |
| `ab_modes_v028.csv` | 340 lignes = 20 matériaux × 17 paires : résidus brut, **égalisé en niveau** (large, low, mid, high), % de trames > 1 dB (dont bande voix), Δ side, largeur, corrélation, balayages, Δ low/corps/aigu/RMS |
| `motion_v028.csv` | 9 504 lignes = 20 matériaux × 11 configurations × 40–50 fenêtres de 0,25 s : équilibre L/R (large, aigu, corps, bas), side %, corrélation, ITD corps et aigu (µs) |
| `ab_intensity_v028.csv` | 96 lignes : anciens 4D/8D × 4 intensités × 4 matériaux × 3 styles (balayage, side, largeur, ΔRMS, corrélation, ratio, meilleur appariement) |
| `performance_v028.csv` | 220 lignes : µs/bloc, facteur temps réel, nombre de blocs |
| `wav/*.wav` | **25 WAV PCM 16 bits, 48 kHz, stéréo** : 22 clips de 7,50 s (`voice_band` et `electro_dance` × 11 configurations, à partir de 2,5 s) + 3 clips d'appariement de 8,00 s (`voice_band_<A>_then_<B>_level_matched.wav` : 4 s de A puis 4 s de B, B ramené au RMS de A, fondus de 10 ms) |
| `README.md` | sources, configurations, niveaux, résultats, limites |

Les WAV sont de **vrais rendus du moteur** (même code que l'application, JVM) ; aucun signal synthétique ne simule un résultat spatial. `voice_band` et `electro_dance` contiennent l'original, les 7 anciens modes et les 3 styles SMART, au même niveau source.

## 3. Résultats — comparaison A (niveau égalisé)

### 3.1 Trois styles SMART contre l'original (moyenne 20 matériaux)

| Paire | Résidu brut | Résidu niveau égalisé | Δ side | Δ largeur | Balayage A → B | Trames > 1 dB |
|---|---|---|---|---|---|---|
| original \| DIRECTOR | +0,19 dB | +0,06 dB | **+2,83 pt** | +31,1 dB | 3,32 → 5,88 dB (+2,56) | 3,71 % |
| original \| CINEMATIC | +0,28 dB | +0,12 dB | **+4,18 pt** | +32,5 dB | 3,32 → 7,13 dB (+3,80) | 3,78 % |
| original \| DREAMSCAPE | +0,47 dB | +0,30 dB | **+5,04 pt** | +33,3 dB | 3,32 → 7,56 dB (+4,24) | 4,33 % |

Un résidu brut **positif** signifie que le signal change réellement ; un résidu « niveau égalisé » proche de 0 dB contre l'original est attendu (même niveau global) mais le contenu spatial diffère (Δ side, ITD, balayages).

### 3.2 Entre styles SMART

| Paire | Résidu niveau égalisé (moyenne [min ; max]) | ≤ −5,5 dB | Trames > 1 dB (moy. / max) | Δ side | Δ balayage | Δ balayage corps / aigu | Δ largeur | Δ côté > 0 |
|---|---|---|---|---|---|---|---|---|
| DIRECTOR \| CINEMATIC | **−10,69 dB** [−18,86 ; −6,27] | **20/20** | 1,49 % / 8,70 % | +1,35 pt | +1,24 dB | +1,61 / +0,35 dB | +1,42 dB | 18/20 |
| DIRECTOR \| DREAMSCAPE | **−11,15 dB** [−21,03 ; −5,56] | **20/20** | 1,61 % / 11,10 % | +2,21 pt | +1,68 dB | +1,53 / +0,61 dB | +2,17 dB | 19/20 |
| CINEMATIC \| DREAMSCAPE | **−10,10 dB** [−17,87 ; −4,57] | **17/20** | 1,05 % / 5,60 % | +0,86 pt | +0,44 dB | **−0,08** / +0,26 dB | +0,75 dB | 15/20 |

- `orchestra_crescendo` est le seul matériau où CINEMATIC et DREAMSCAPE restent sous −5 dB (−4,57 dB) : sur un crescendo centré, les deux styles appliquent des azimuts du même ordre (0,60 vs 0,40) et la différence vient surtout du side/élévation.
- **CINEMATIC vs DREAMSCAPE** : le corps de DREAMSCAPE balance un peu **moins** (−0,08 dB) et son ITD corps est légèrement inférieur (195 vs 203 µs) ; la différence est portée par le side (+0,86 pt), l'aigu (+0,26 dB), l'élévation, la réverbération et la trajectoire (0,125 Hz vs 0,068 Hz). C'est une différence **réelle mais fine** en amplitude : voir la limite §6.

### 3.3 Anciens modes (moyenne 20 matériaux)

| Config | Δ side | Balayage | ΔRMS | Δ sub | Corrélation | Lecture |
|---|---|---|---|---|---|---|
| 4d | +7,87 pt | 21,97 dB | −2,95 dB | −2,08 dB | 0,49 | très puissant, perte de niveau et de grave |
| 8d | +9,13 pt | 23,11 dB | −3,01 dB | −2,20 dB | 0,43 | idem, plus marqué |
| 16d | +0,49 pt | 11,24 dB | −3,68 dB | −2,64 dB | 0,78 | 4 couches, gros coût en niveau |
| atmos_360 | +2,48 pt | 4,20 dB | −2,85 dB | −2,47 dB | 0,69 | largeur statique, -2,9 dB |
| reverb_room | +2,45 pt | 5,56 dB | **+0,97 dB** | **+0,39 dB** | 0,69 | queue, pas de spatialisation |
| 3d | −0,20 pt | 3,84 dB | −0,67 dB | −0,14 dB | 0,80 | quasi neutre |
| binaural | −1,93 pt | 3,86 dB | −1,98 dB | −1,49 dB | 0,87 | plus étroit |

## 4. Résultats — comparaison B (intensité de traitement comparable)

Anciens 4D/8D par intensité (moyennes sur 24 lignes chacun : 4 matériaux × 3 styles × 2 modes) :

| Intensité | Balayage | ΔRMS | Side | Largeur | Corr. |
|---|---|---|---|---|---|
| 0,40 | 6,73 dB | −1,39 dB | 1,78 % | −14,6 dB | 0,93 |
| 0,60 | 11,25 dB | −2,09 dB | 3,65 % | −11,1 dB | 0,86 |
| 0,80 | 17,53 dB | −2,76 dB | 7,08 % | −8,0 dB | 0,73 |
| 1,00 | 25,95 dB | −3,30 dB | 12,54 % | −5,1 dB | 0,51 |

Meilleurs appariements (24 lignes ; intensité 0,40 dans 23 cas, 0,60 dans 1 cas) :

| Style | Balayage ancien → SMART | Ratio | ΔRMS ancien → SMART | Side ancien → SMART | Largeur ancien → SMART | Corr. ancien → SMART |
|---|---|---|---|---|---|---|
| DIRECTOR | 6,73 → 4,16 dB | 0,62 | −1,39 → **−0,09** | 1,78 → 2,29 % | −14,6 → −13,6 dB | 0,93 → 0,91 |
| CINEMATIC | 7,23 → 6,50 dB | **0,89** | −1,46 → **−0,12** | 2,00 → **4,26 %** | −14,1 → −10,8 dB | 0,93 → 0,83 |
| DREAMSCAPE | 6,73 → 6,97 dB | **1,03** | −1,39 → **−0,17** | 1,78 → **5,35 %** | −14,6 → −9,7 dB | 0,93 → 0,79 |

Détail par matériau (extrait, `best_match_for`) :

| Matériau | Ancien → style | Balayage ancien → SMART | ΔRMS ancien → SMART | Side ancien → SMART |
|---|---|---|---|---|
| `voice_band` | 8D@0,60 → CINEMATIC | 10,9 → 9,2 dB | −1,73 → +0,01 | 3,1 → 4,6 % |
| `voice_band` | 4D@0,40 → DREAMSCAPE | 6,8 → 7,9 dB | −1,20 → −0,03 | 1,4 → 6,7 % |
| `piano_solo` | 8D@0,40 → CINEMATIC | 7,2 → 6,6 dB | −1,00 → −0,09 | 1,5 → 5,5 % |
| `piano_solo` | 4D@0,40 → DREAMSCAPE | 6,5 → 7,6 dB | −0,87 → −0,19 | 1,1 → 7,0 % |
| `orchestra_crescendo` | 8D@0,40 → DIRECTOR | 6,5 → 6,1 dB | −2,46 → 0,00 | 1,2 → 1,2 % |
| `electro_dance` | 4D@0,40 → CINEMATIC | 5,4 → 3,0 dB | −0,87 → −0,37 | 2,7 → 5,5 % |

Lecture : à balayage comparable, CINEMATIC et DREAMSCAPE offrent **plus de côté et plus de largeur** que les anciens modes réglés à 0,40–0,60, **sans perdre de niveau** ; sur `electro_dance`, leur balayage reste inférieur (3,0 dB contre 5,4 dB) tout en étant plus large (+3,4 dB). DIRECTOR reste en dessous du balayage ancien (ratio 0,62) : c'est le style volontairement naturel.

## 5. Protocole d'écoute proposé (utilisateur, casque)

1. Écouter d'abord `wav/voice_band_original.wav`, puis chaque `voice_band_<config>.wav` (même extrait, même niveau source, 7,5 s).
2. Comparer `voice_band_4d.wav`, `voice_band_8d.wav` (anciens) à `voice_band_director.wav`, `voice_band_cinematic.wav`, `voice_band_dreamscape.wav`.
3. Écouter les 3 paires niveau égalisé : `voice_band_director_then_cinematic_level_matched.wav`, `voice_band_director_then_dreamscape_level_matched.wav`, `voice_band_cinematic_then_dreamscape_level_matched.wav` (A 4 s, silence de 10 ms, B 4 s au même RMS) et noter : le mouvement est-il perçu ? les deux moitiés diffèrent-elles ? la voix reste-t-elle intelligible ? les basses bougent-elles ?
4. Refaire de même avec `electro_dance_*.wav`.
5. Noter 1–5 : intensité spatiale, mouvement perçu, naturel, intelligibilité de la voix, basses ; et si possible à l'aveugle (ordre inconnu).

## 6. Limites

1. **Aucune écoute humaine** : les chiffres ne remplacent pas l'écoute ; les critères « perceptible », « différenciable », « mobilité perçue » restent **non validés**.
2. **DREAMSCAPE vs CINEMATIC** : résidu moyen −10,10 dB (17/20 sous −5,5 dB), mais différences d'amplitude faibles (balayage corps −0,08 dB, ITD corps −8 µs) ; la distinction repose sur le side, l'aigu, l'élévation, la réverbération et la trajectoire.
3. **DIRECTOR vs 4D/8D à pleine intensité** : 4D/8D restent bien plus spectaculaires (balayage 22–26 dB contre 5,9–7,6 dB) mais perdent 3 dB et 2,2 dB de sub.
4. **Extraits réels** : issus du corpus libre v0.21 à 24 kHz, suréchantillonnés ×2 (pas de contenu utile au-dessus de 12 kHz) ; les 2 chansons de référence ne sont **pas testées**.
5. `atmos_360` = `IMMERSIVE_360` (pas de vrai Dolby Atmos).
6. Mesures JVM hors temps réel sur VM partagée ; true-peak estimé (Hermite ×4) ; pas de HRTF mesurée.
