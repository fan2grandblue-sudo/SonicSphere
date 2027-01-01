# Équilibre stéréo V0.37

Fichiers : `docs/measurements/v037/balance_v037.csv`,
`balance_stages_v037.csv`, `balance_stages_summary_v037.csv`, graphiques
`charts/balance_v037.svg`, `charts/balance_stages_v037.svg`.

## 1. Diagnostic V0.36

- Le servo d'équilibre final utilisait une porte liée au mouvement ; en V0.36 il restait proche
  des constantes V0.35 (`BIAS_TAU=2.0 s`, `CORR_TAU=0.5 s`, `FINAL_SLEW=1.0 dB/s`, `FINAL_MAX=2.4 dB`).
- Résidus : biais centré DREAMSCAPE −0,798 dB, CINEMATIC −0,304 dB, DIRECTOR −0,478 dB.
- Le mouvement stéréo était toutefois mieux préservé qu'en V0.35.

## 2. Choix V0.37

- Constantes du servo restaurées à l'identique V0.36 (`BIAS_TAU_S=2.00`, `CORR_TAU_S=0.50`,
  `FINAL_SLEW_DB_S=1.00`, `FINAL_MAX_DB=2.4`).
- Porte finale `quietGate = 1` : servo **toujours actif** (plus de gel lié au mouvement).
- Le servo travaille en **out − in** : il corrige le biais induit par le moteur, pas le pan
  intentionnel de la source. Vérifié par `V037BalanceStagesTest` (10 signaux, CINEMATIC).

## 3. Résultats banc équilibre (10 signaux × 3 modes)

| Mode | Biais centré V0.35 / V0.36 / **V0.37** (dB) | Erreur absolue statique V0.35 / V0.36 / **V0.37** (dB) | Excursion panoramique V0.35 / V0.36 / **V0.37** (dB) | Mouvement stéréo V0.36 / **V0.37** (dB) |
|---|---|---|---|---|
| DIRECTOR | −0,556 / −0,478 / **−0,570** | 1,269 / 1,060 / **1,232** | 13,18 / 11,85 / **12,40** | 33,83 / **34,28** |
| CINEMATIC | −0,679 / −0,304 / **−0,330** | 1,251 / 1,201 / **1,238** | 14,37 / 13,46 / **13,61** | 35,06 / **36,06** |
| DREAMSCAPE | −1,149 / −0,798 / **−0,163** | 1,283 / 1,196 / **1,226** | 13,78 / 13,68 / **13,69** | 34,01 / **33,91** |

Biais absolu moyen (hors pans durs) :

| Mode | V0.35 | V0.36 | **V0.37** |
|---|---|---|---|
| DIRECTOR | 0,368 | 0,409 | **0,479** |
| CINEMATIC | 0,516 | 0,482 | **0,444** |
| DREAMSCAPE | 0,647 | 0,477 | **0,415** |

- DREAMSCAPE est nettement amélioré (biais centré −0,163 contre −0,798 en V0.36, −1,149 en V0.35).
- CINEMATIC est proche de V0.36 (biais centré −0,330 vs −0,304 ; biais absolu moyen meilleur 0,444
  vs 0,482 ; erreur statique 1,238 vs 1,201).
- DIRECTOR est le point faible : biais centré −0,570 vs −0,556 en V0.35 (limite du test : 0,576) et
  −0,478 en V0.36 ; erreur statique 1,232 vs 1,060 en V0.36. C'est un résidu borné, documenté,
  causé par la scène DIRECTOR plus discrète et le servo toujours actif.

## 4. Audit par étage (`V037BalanceStagesTest`, CINEMATIC)

Étages mesurés : original → split basses → split dry → mélange spatial avant équilibre/RMS →
pré-garde TP → sortie étage après TP → chaîne finale.

- Pic étage après TP max : **0,9527** ; pic final max : **0,9698** ; aucun dépassement > 1,0.
- Ratio d'excursion panoramique sortie/entrée (hors pans durs) : moyenne **3,55** (la spatialisation
  ajoute du mouvement) ; les deux pans durs conservent leur signe et une latéralisation ≥ 16 dB.
- Pans durs : entrée ~160,59 dB (canal opposé quasi nul) → sortie 16,57 / −16,36 dB (CINEMATIC),
  identique à V0.36 à ±1,5 dB près. L'ambiance wet remplit le canal opposé : ce n'est pas un
  recentrage du pan, mais une conséquence de la réverbération/largeur.
- Signaux doux : `pan_left_soft` 10,04 dB, `centered` −0,27 dB, `mono_music` −0,23 dB.

## 5. Limites

- Le biais centré DIRECTOR (0,570 dB) et CINEMATIC (0,330 dB) restent supérieurs à V0.35/V0.36 selon
  le mode ; DIRECTOR est 0,014 dB sous la borne du test (0,576), sans marge confortable.
- Les mesures sont des moyennes sur 10 signaux synthétiques ; un morceau réel asymétrique en
  permanence pourrait solliciter davantage le servo borné à 2,4 dB.
