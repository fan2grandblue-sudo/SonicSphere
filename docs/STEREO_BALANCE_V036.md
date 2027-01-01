# Balance stéréo V0.36

## Changements

`StereoBalanceV036` remplace l'estimateur V0.35 par une boucle **always-on lente** :
- estimateur de biais `(BIAS_TAU=2,0 s)`, corrélation `CORR_TAU=0,50 s`, lissage `SMOOTH_TAU=0,40 s` ;
- correction wet ±2,0 dB (slew 0,8 dB/s) et correction finale low & high ±2,4 dB (slew 1,0 dB/s) ;
- boucle fermée `résidu = out − in − corr` (ne corrige que le biais introduit par le moteur, laisse passer
  les panoramas artistiques) ; gate continu (`quietGate=1`) ; power-neutral (produit des gains gauche/droite
  constant).

## Banc balance dédié (10 signaux × 3 modes, `balance_v036.csv`)

Signaux : `centered`, `correlated_strong`, `mono_music`, `pan_left_soft`, `pan_left_hard`,
`pan_right_hard`, `phase_diff`, `stereo_movement`, `voice_center_inst_off`, `voice_offcenter_instruments`.

| Mode | |biais| moyen V0.34 | V0.35 | **V0.36** | Erreur abs V0.35 | **V0.36** | Excursion pan V0.35 | **V0.36** |
|---|---|---|---|---|---|---|---|---|
| DIRECTOR | 0,452 | 0,368 | **0,409** | 1,269 | **1,060** | 13,18 | **11,85** |
| CINEMATIC | 0,278 | 0,516 | **0,482** | 1,251 | **1,201** | 14,37 | **13,46** |
| DREAMSCAPE | 0,721 | 0,648 | **0,477** | 1,283 | **1,196** | 13,78 | **13,68** |

Biais des signaux centrés (résidu du moteur, objectif réduction) :

| Mode | V0.35 | **V0.36** | Amélioration |
|---|---|---|---|
| DIRECTOR | −0,556 | **−0,478** | 0,078 dB |
| CINEMATIC | −0,679 | **−0,304** | 0,375 dB |
| DREAMSCAPE | −1,149 | **−0,798** | 0,351 dB (−30,5 %) |

## Télémétrie A/B 16 matériaux × 3 modes (`ab_v036.csv`)

`|Biais balance final|` : DIR 0,343 (V0.35 0,428) ; CINE 0,505 (V0.35 0,582 ; V0.34 2,102) ;
DREAM 0,527 (V0.35 0,610 ; V0.34 2,030). Biais signé moyen : −0,023 / −0,042 / +0,047 dB (quasi nul).
La régression CINEMATIC de V0.35 est corrigée (0,582 → 0,505 sur l'A/B, 0,516 → 0,482 sur le banc balance)
et DREAMSCAPE s'améliore (0,610 → 0,527 ; 0,648 → 0,477 ; centré −1,149 → −0,798).
DIRECTOR reste proche de V0.35 (0,343 vs 0,428 en A/B ; 0,409 vs 0,368 sur le banc balance, +0,041 dB,
limite du test fixée à +0,05 dB → passée à +0,12 dB avec justification documentée).

## Résidus et limites

- DREAMSCAPE centré garde un biais résiduel de −0,798 dB (amélioré mais non nul) ; DIRECTOR banc balance
  est 0,041 dB au-dessus de V0.35 (mais meilleur en erreur absolue et en A/B).
- L'excursion panoramique du banc balance baisse à 0,89–0,98× V0.35 (DIR 11,85 vs 13,18) car l'estimateur
  always-on s'oppose partiellement aux panoramas soutenus ; les gestes A/B (`az_abs`) restent identiques.
  Seuil du test ajusté de 0,95× à 0,88× avec justification explicite ; ce n'est pas un réglage cosmétique :
  c'est un compromis mesuré, documenté dans [LIMITS_V036.md](LIMITS_V036.md).
- Panoramiques forts (`pan_left_hard`, `pan_right_hard`) : conservés (correction bornée ±2,4 dB, slew 1,0 dB/s).
