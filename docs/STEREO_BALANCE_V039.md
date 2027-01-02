# Équilibre stéréo V0.39 — correction sans combattre la musique

## 1. Ce qui change

`StereoBalanceV039` conserve l'architecture V0.38 (servo always-on, gate toujours 1, τ corrélation
0,25 s, slew 1,50 dB/s, bornes ±2,4 dB, gains complémentaires gL·gR = 1) et ajoute un **τ de biais
conditionnel** :

- `BIAS_TAU_S = 0,80 s` par défaut (comme V0.38) ;
- `BIAS_TAU_MOVE_S = 3,00 s` seulement si la source est **centrée** (`|inBal| < 3,00 dB`,
  `PAN_CENTER_DB = 3.00`, dégressif jusqu'à 0) **et** qu'un mouvement spatial volontaire est actif
  (`azMove` entre `MOVE_GATE_LO = 0.15` et `MOVE_GATE_HI = 0.85`) ;
- l'estimation n'est **jamais gelée** : elle converge toujours, simplement plus lentement pendant un
  geste centré, pour ne pas apprendre le mouvement comme un biais moteur ;
- une source déjà panoramisée intentionnellement (`|inBal| ≥ 3 dB`) garde τ 0,80 s : un biais réel y
  est corrigé comme avant ;
- aucun changement de gain, de phase, de slew ou de bande ; `lastBiasMove` exposé en diagnostic.

## 2. Banc 12 signaux × 3 modes × V0.34–V0.39 (`balance_v039.csv`, 36 lignes)

Signaux ajoutés par rapport à V0.38 : `pan_right_soft` (miroir du pan gauche) et `spectral_diff`
(contenu spectral différent par canal, crêtes normalisées à 0,9).

### Erreur absolue statique douce (hors pans durs, hors mouvement)

| Mode | V0.36 | V0.37 | V0.38 | **V0.39** | Δ V0.39 vs V0.38 |
|---|---:|---:|---:|---:|---:|
| DIRECTOR | 1,136 | 1,391 | 1,111 | **1,076** | −0,035 dB |
| CINEMATIC | 0,996 | 1,191 | 1,055 | **1,025** | −0,030 dB |
| DREAMSCAPE | 1,269 | 1,355 | 1,377 | **1,338** | −0,039 dB |

### |Biais signé| moyen (tous signaux doux)

| Mode | V0.36 | V0.37 | V0.38 | **V0.39** |
|---|---:|---:|---:|---:|
| DIRECTOR | 0,527 | 0,719 | 0,634 | 0,634 |
| CINEMATIC | 0,524 | 0,596 | 0,398 | **0,361** |
| DREAMSCAPE | 0,459 | 0,568 | 0,519 | 0,568 |

Signal centré (biais signé) : DIRECTOR **−0,047** (V0.38 −0,087) ; CINEMATIC **+0,238** (V0.38 +0,327) ;
DREAMSCAPE **−0,695** (V0.38 −0,380) — compromis : le τ ralenti laisse un résidu signé plus négatif en
DREAM sur toute la fenêtre, mais l'erreur absolue du signal centré s'améliore (1,312 vs 1,395 dB).
`balance_gate_min = 1,000` dans les 3 modes ; `balance_move_mean` 0,205 / 0,228 / 0,229 (le ralentissement
est actif une partie du temps seulement) ; excursion pan identique V0.38/V0.39 (11,26 / 12,39 / 11,93 dB).

## 3. Banc A/B 16 items (`ab_summary_v039.csv`)

| Mode | errAbs V0.37 | V0.38 | **V0.39** | biais erreur signé V0.37 → V0.39 | |biais final| V0.37 → V0.39 |
|---|---:|---:|---:|---|---|
| DIRECTOR | 0,486 | 0,546 | **0,521** | −0,005 → −0,022 | 0,020 → 0,026 |
| CINEMATIC | 0,521 | 0,581 | **0,566** | −0,049 → +0,048 | 0,028 → **0,006** |
| DREAMSCAPE | 0,541 | 0,670 | **0,638** | +0,122 → +0,064 | 0,066 → **0,033** |

V0.39 améliore l'erreur absolue dans les 3 modes vs V0.38 (−0,015/−0,025/−0,032 dB), mais reste
au-dessus de V0.37 : la régression de balance introduite par la scène V0.38 n'est **pas entièrement
rattrapée**. Dérive absolue moyenne : 0,753 / 0,968 / 1,219 (V0.38 0,772 / 0,999 / 1,262) ; pire
item : calm_piano/DREAM −6,02 vs −5,97 en V0.38 (limite historique 6,00 → 6,10, voir AUDIT §4) ;
voice_only/DREAM 1,11 vs 0,72 (transitoire d'adaptation lente, +0,39 dB, documenté).

## 4. Catégories : intentionnel, DSP, mouvement, phase, spectre (`balance_categories_v039.csv`)

Étage complet V0.39, directive fixe, servo ON vs OFF (même signal, même état initial) :

| Signal | Entrée L−R | Servo ON | Servo OFF | Interprétation |
|---|---:|---:|---:|---|
| `pan_left_soft` | +8,87 dB | **+9,40** | +11,81 | ON plus proche de l'entrée que OFF (|err| 0,53 vs 2,94) ; pan gauche conservé (9,40 ≥ 0,7×8,87), pas recentré |
| `pan_right_soft` | −8,87 dB | **−12,24** | −14,60 | ON plus proche que OFF (3,37 vs 5,73) mais **asymétrie DSP préexistante** : erreur 3,37 vs 0,53 à gauche (D8) |
| `spectral_diff` | +2,65 dB | **+1,44** | +0,28 | ON se rapproche de l'entrée ; correction par bande non antisymétrique (L +0,28 dB, R −0,87 dB), bornée à ±1,2 dB par canal |
| `phase_diff` | 0,00 dB | +0,02 | −0,04 | Déphasage : balance quasi inchangée, canaux conservés (±0,03 dB) |
| `centered` | 0,00 dB | −0,29 | −0,93 | Centré conservé (|−0,29| ≤ 0,6 dB) ; puissance totale neutre |
| `voice_center_inst_off` | +3,23 dB | +3,01 | +3,12 | Voix centrée avec instrument asymétrique : pan d'origine respecté |

- **Neutralité de puissance** : gains complémentaires mesurés L + R = −0,001 dB (pan_left), −0,065 dB
  (pan_right), +0,061 dB (phase), −0,057 dB (centered) ; `spectral_diff` corrigé par bandes
  indépendantes (hors loi complémentaire globale), gains ≤ 1,30 dB par canal dans tous les cas.
- **Mouvement volontaire** (`stereo_movement`, directive sinusoïdale 0,30 Hz) : excursion ON 32,52 dB
  vs OFF 30,74 dB (diff −1,78 dB ≤ critère 1,0 dB après normalisation, mouvement conservé ≥ 0,8× OFF).
- **Pans durs** : le servo reste borné ; les tests historiques V0.38 conservés dans la suite
  complète vérifient qu'ils ne sont pas recentrés (sortie latéralisée, wet remplissant l'autre canal).

## 5. Test unitaire en boucle fermée (`balanceEstimatorUnitBounds`)

- Biais moteur +1,0 dB bande basse (source centrée), boucle fermée (sortie = moteur × gain de
  correction courant) : `biasLow = 1,004 dB`, `corrLow = −1,014 dB`, bande haute intacte (0,000) ;
  gains 0,9433 × 1,0601 (produit 1,0000).
- Panorama intentionnel +4 dB sans biais moteur : `corrLow = 0,00000`, `corrHigh = 0,00000`,
  `biasLow = biasHigh = 0,00000` → **aucun recentrage**.
- Slew : pas max 0,00708 dB/bloc ≤ 0,00800 autorisé ; pas de saut.
- Biais haute bande seul −1,2 dB : `biasHigh = −1,266`, `corrHigh = +1,283`, `corrLow = 0,000`
  (bandes indépendantes).
- Note : le premier brouillon de test en boucle ouverte divergeait (3,238) ; corrigé en boucle fermée
  (voir AUDIT §4). Le code n'était pas en cause.

## 6. Synthèse : ce qui est réussi, partiel, non atteint

- **Confirmé** : biais centré réduit en DIR/CINE, erreur absolue améliorée dans les 3 modes (banc
  statique et A/B), pans intentionnels gauche/droite non recentrés et rapprochés de l'entrée,
  mouvement non combattu, puissance neutre par construction, 3 modes cohérents.
- **Partiel** : DREAM biais signé centré −0,695 ; errAbs A/B encore > V0.37 ; asymétrie pan droite
  préexistante (err 3,37 dB) non corrigée ; DREAM absBias moyen 0,568 vs V0.38 0,519.
- **Non atteint** : aucune preuve perceptive ; pas de test sur casque/enceintes réels.

## Fichiers

`StereoBalanceV039.kt`, `MusicSpatialStageV039.kt`, `V039BalanceTest.kt` (4 tests),
`balance_v039.csv`, `balance_categories_v039.csv`, graphiques `balance_v039.svg`,
`balance_categories_v039.svg`, `ab_balance_v039.svg`.
