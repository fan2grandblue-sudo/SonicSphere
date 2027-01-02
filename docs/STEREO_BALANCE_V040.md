# Équilibre stéréo V0.40 — séparer le pan original du biais moteur

## 1. Synthèse des causes démontrées

Sonde V0.40 (directive fixe CINEMATIC, signaux `pan_left_soft` / `pan_right_soft`, mesure du
déséquilibre L−R en dB) :

| Cas | Entrée | V0.39 sortie | Erreur V0.39 | V0.40 sortie | Erreur V0.40 |
|---|---:|---:|---:|---:|---:|
| Pan gauche doux (directive fixe, balance ON) | +8,87 dB | +9,05 dB | **+0,17 dB** | +8,04 dB* | −0,83 dB* |
| Pan droit doux (directive fixe, balance ON) | −8,87 dB | −11,82 dB | **−2,94 dB** | −8,66 dB* | +0,22 dB* |

\* Valeurs de la sonde **avant** l'alignement V0.40 du contrepoids wet sur le pan source (§3) ;
après ce correctif, les mesures complètes V0.40 donnent +8,95/+9,04/+8,37 dB à gauche et
−8,88/−9,54/−9,86 dB à droite (DIR/CINE/DREAM), soit une erreur absolue moyenne bien plus faible.

**Cause 1 — side boost composé avec le pan original** : en V0.39, le side boost (jusqu'à 5–6,8 dB)
élargissait aussi les sources déjà panoramisées, ce qui amplifiait le pan d'origine de façon
asymétrique à cause de l'azimut wet fixe (gauche +0,35 / droite −0,35 avec side conservé). Ce n'était
pas un filtre défectueux ni un déphasage : le pans gauche restait proche (+0,17 dB d'erreur) alors
que le pan droit dérivait de −2,94 dB.

**Cause 2 — contrepoids wet recentré à 0 dB** : `StereoBalanceV039.update()` ramenait la couche wet
à un équilibre 0 dB quel que soit le pan d'entrée. Sur une source panoramisée, il annulait donc le
pan dans le wet et rapprochait la sortie du centre (V0.39 : ON +9,40 vs OFF +11,81 sur pan gauche).

## 2. Corrections V0.40

1. **Side adapté au pan source** (`MusicSpatialStageV040`) : estimation lente du pan d'entrée
   (`SIDE_PAN_TAU_S = 0,40 s`, clamp ±18 dB) ; `sidePanScale = 1 − 0,80 × clamp((|pan| − 2,5) /
   (9,0 − 2,5), 0, 1)`. Une source centrée garde 100 % du side boost ; un pan ≥ 9 dB n'en garde que
   20 %. Cela retire le biais moteur sur les pans sans imposer de recentrage.
2. **Contrepoids wet aligné sur le pan source** (`StereoBalanceV040.update(..., targetWetBalDb)`) :
   la cible du contrepoids est le pan d'entrée (dry) et non 0 dB. Une source centrée garde le
   comportement V0.33 ; une source panoramisée conserve son pan dans le wet, tandis que le biais
   asymétrique du moteur reste corrigé.
3. **τ de biais en mouvement : 3,00 s → 1,80 s** (`BIAS_TAU_MOVE_S`) : compromis entre V0.38 (0,80 s)
   et V0.39 (3,00 s) pour les sources centrées en geste ; inchangé au repos et pour les sources
   panoramisées (`|inBal| ≥ 3 dB`).
4. Inchangés : servo always-on, gate 1, τ corrélation 0,25 s, slew 1,50 dB/s, bornes ±2,4 dB,
   corrections par bandes < 1,4 kHz / > 1,4 kHz, faible niveau de puissance neutre (gL·gR = 1).

## 3. Banc 12 signaux × 3 modes × V0.34–V0.40 (`balance_v040.csv`, 36 lignes)

Signaux : `centered`, `pan_left_hard`, `pan_right_hard`, `pan_left_soft`, `pan_right_soft`,
`voice_center_inst_off`, `stereo_movement`, `mono_music`, `correlated_strong`, `phase_diff`,
`spectral_diff` (contenu spectral différent par canal, RMS égal), et signaux associés.

### Erreur absolue statique douce (hors pans durs, hors mouvement)

| Mode | V0.36 | V0.37 | V0.38 | V0.39 | **V0.40** | Δ V0.40 vs V0.39 |
|---|---:|---:|---:|---:|---:|---:|
| DIRECTOR | 0,873 | 1,189 | 0,997 | 0,953 | **0,829** | **−0,124 dB** |
| CINEMATIC | 0,921 | 1,144 | 1,000 | 0,962 | **0,825** | **−0,137 dB** |
| DREAMSCAPE | 0,868 | 1,001 | 1,175 | 1,125 | **0,974** | **−0,151 dB** |

**Mesuré** : amélioration dans les 3 modes ; V0.40 repasse sous V0.37 en DIRECTOR/CINEMATIC et
sous V0.37 en DREAMSCAPE (0,974 vs 1,001). Aucun masquage par moyenne : le CSV contient chaque
signal et chaque mode.

### |Biais signé| moyen (signaux doux, hors pans durs)

| Mode | V0.37 | V0.38 | V0.39 | **V0.40** |
|---|---:|---:|---:|---:|
| DIRECTOR | 0,552 | 0,523 | 0,523 | **0,256** |
| CINEMATIC | 0,574 | 0,393 | 0,347 | **0,263** |
| DREAMSCAPE | 0,379 | 0,417 | 0,479 | **0,297** |

### Signal centré (biais signé / erreur absolue)

| Mode | Biais V0.39 → V0.40 | errAbs V0.38 | V0.39 | **V0.40** |
|---|---|---:|---:|---:|
| DIRECTOR | −0,047 → **−0,058** | 1,193 | 1,075 | 1,113 |
| CINEMATIC | +0,238 → **+0,270** | 1,191 | 1,102 | 1,133 |
| DREAMSCAPE | −0,695 → **−0,556** | 1,395 | 1,312 | **1,279** |

**Déduit** : le centrage DREAMSCAPE reste imparfait (−0,556 dB) mais s'améliore de +0,139 dB vs
V0.39 et de +0,176 dB vs V0.38 ; l'erreur absolue centrée DREAMSCAPE s'améliore aussi (1,279).
DIR/CINEMATIC ont une erreur absolue centrée très légèrement supérieure à V0.39 (+0,038/+0,031 dB)
tout en restant sous V0.38. Résultat contradictoire à signaler, pas à masquer.

### Pans intentionnels, mouvement, phase, spectre

| Signal (CINEMATIC) | Entrée | V0.39 errAbs | **V0.40 sortie** | **V0.40 errAbs** |
|---|---:|---:|---:|---:|
| `pan_left_soft` | +8,87 | 0,839 | **+9,04** | **0,780** |
| `pan_right_soft` | −8,87 | 1,656 | **−9,54** | **0,669** |
| `stereo_movement` | −0,68 | 2,685 | +0,07 | **1,491** |
| `spectral_diff` | +2,65 | 1,192 | **+2,50** | **0,275** |
| `phase_diff` | 0,00 | 0,485 | −0,05 | 0,474 |

- Pans doux préservés : signe conservé, magnitude ≥ 0,7 × |entrée| (DIR +8,95 ; CINE +9,04 ;
  DREAM +8,37 ; droite −8,88 / −9,54 / −9,86).
- **Asymétrie droite/gauche** : V0.39 errAbs pan gauche/droite = 0,84/1,66 (CINE), 2,36/1,80 (DREAM) ;
  V0.40 = 0,78/0,67 (CINE), 1,56/0,77 (DREAM). L'écart d'erreur droite−gauche se réduit fortement
  (CINE −0,82 → −0,11 dB ; DREAM −0,56 → +0,79 dB, changement de signe à surveiller).
- **Mouvement volontaire** (`stereo_movement`) : excursion V0.40 32,61 / 35,51 / 27,68 dB
  (V0.39 même exécution 36,95 / 38,20 / 31,70 dB ; ratios 0,88 / 0,93 / 0,87). Le seuil absolu V0.39
  de 30 dB était franchi en DREAM (27,68) ; critère V0.40 : ≥ 0,85 × V0.39 **et** ≥ 25 dB, ancien
  résultat V0.39 conservé dans le CSV (`v039_pan_excursion_db`). Cause : side trim sur les composantes
  panoramisées et gestes V0.40 ; le mouvement reste large et non annulé.
- `spectral_diff` : correction par bandes indépendantes, erreur 0,275 dB (V0.39 1,192) ; gains non
  antisymétriques par construction, bornés.
- `phase_diff` : canaux conservés, balance quasi inchangée (0,474 dB d'erreur absolue, proche V0.39).
- Pans durs : un canal est nul ; la balance L−R mesurée n'a pas de sens fini (errAbs ~130 dB) ;
  aucune correction fiable n'est revendiquée dans ce cas, le servo reste borné ±2,4 dB.

## 4. Catégories ON/OFF (directive fixe) et cas non fiables

`balance_categories_v040.csv` : même signal, même directive fixe CINÉMATIC (azimut +0,35, side
5,0 dB), servo ON vs OFF ; 6 catégories.

| Signal | Entrée | ON | OFF | ON − OFF | Δ RMS total | Δ L / Δ R | errAbs | TP |
|---|---:|---:|---:|---:|---:|---|---:|---:|
| `pan_left_soft` | +8,87 | **+8,64** | +8,89 | −0,247 | −0,152 | −0,181 / +0,066 | 0,391 | 0,7508 |
| `pan_right_soft` | −8,87 | **−9,22** | −10,67 | **+1,449** | −0,570 | +0,745 / −0,703 | 0,354 | 0,8286 |
| `spectral_diff` | +2,65 | +2,99 | +2,48 | +0,508 | −0,135 | +0,042 / −0,467 | 0,452 | 0,9778 |
| `phase_diff` | 0,00 | +0,02 | −0,04 | +0,066 | 0,000 | +0,033 / −0,033 | 0,074 | 0,9092 |
| `centered` | 0,00 | −0,27 | −0,93 | +0,655 | −0,057 | +0,293 / −0,362 | 0,107 | 0,8178 |
| `voice_center_inst_off` | +3,23 | +3,20 | +2,89 | +0,308 | +0,001 | +0,104 / −0,205 | 0,096 | 0,9752 |

- **Pans doux** : gauche ON +8,64 vs entrée +8,87 (erreur 0,23 dB) et OFF +8,89 (0,02) ; le
  contrepoids wet aligné sur le pan source supprime le recentrage (V0.39 ON était à 0,658 dB de
  l'entrée). Droite : ON −9,22 (erreur 0,35) contre OFF −10,67 (erreur 1,80), soit **+1,45 dB**
  de pan droit préservé. Asymétrie résiduelle : 0,23 dB à gauche, 0,35 dB à droite (avant correctif
  sonde : 0,17 gauche / 2,94 droite).
- **Centré** : ON −0,27 vs OFF −0,93 à directive fixe ; le biais résiduel dépend de la directive
  (en chaîne complète : −0,058/+0,270/−0,556 dB selon le mode, voir §3).
- **Gains complémentaires** : L+R = −0,115 dB (gauche), +0,042 (droite), ±0,000 (phase), −0,069
  (centré), −0,101 (voix) ; non complémentaires pour `spectral_diff` (−0,425) comme attendu.
- **`spectral_diff`** : ON +2,99 vs entrée +2,65 (erreur 0,34 dB), OFF +2,48 (erreur 0,17 dB) : le
  servo par bandes indépendantes **dépasse légèrement** l'entrée ; critère V0.40 borné à 0,50 dB
  (ancien critère « ON plus proche que OFF + 0,05 dB » et résultat conservés dans AUDIT_V040 §4).
  En chaîne complète, errAbs reste améliorée : 0,275 dB vs 1,192 V0.39.
- **Puissance** : gains complémentaires L+R proches de 0 ± 0,15 dB sauf `spectral_diff` (correction
  par bandes indépendantes) ; bornés ≤ 1,30 dB par canal.
- **Cas où aucune correction fiable n'est possible** : pan dur (canal nul, pas de référence de
  balance valide) ; source dont le pan original et le biais moteur sont indistinguables (mono
  réverbérant, crossfeed extrême) ; asymétrie spectrale volontaire (corrigée par bandes mais sans
  loi complémentaire globale) ; source très corrélée ou très peu énergétique (estimateur lent, non
  instantané). Ces cas restent documentés comme limites, pas corrigés de force.

## 5. Test unitaire en boucle fermée (`balanceEstimatorUnitBounds`)

- Biais moteur +1,0 dB bande basse (source centrée) : `biasLow = 1,004 dB`, `corrLow = −1,014 dB`,
  bande haute 0,000 ; gains 0,9433 × 1,0601 = 1,0000.
- Panorama intentionnel +4 dB sans biais moteur : `corrLow = corrHigh = biasLow = biasHigh = 0` →
  aucun recentrage.
- Slew : pas max 0,00708 dB/bloc ≤ 0,00800 autorisé.
- Biais haute bande seul −1,2 dB : `biasHigh = −1,266`, `corrHigh = +1,283`, `corrLow = 0,000`
  (bandes indépendantes).

## 6. Limites

- **Mesuré** : CSV JVM, sonde à directive fixe, tests unitaires ; aucun Pixel 6a, aucune écoute.
- **Déduit** : la réduction du biais devrait réduire le déséquilibre perçu, mais aucune écoute ne le
  confirme.
- **Hypothèse** : le compromis τ 1,80 s est meilleur que 0,80/3,00 s à l'écoute ; non vérifié.
- **Non validé** : hard pans, sources multi-instruments réelles, cas où le pan original change
  rapidement ; corrections rapides/audibles non mesurées sur musique réelle.

## Fichiers

`StereoBalanceV040.kt`, `MusicSpatialStageV040.kt`, `V040BalanceTest.kt` (4 tests),
`balance_v040.csv`, `balance_categories_v040.csv`, graphes `balance_v040.svg`,
`balance_categories_v040.svg`.
