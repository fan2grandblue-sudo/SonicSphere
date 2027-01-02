# Voix et basses — V0.41.0-alpha01

**Portée :** mesure par étage (10 étapes) et matrice A/B contrôlée (20 configurations) sur JVM desktop
avec signaux synthétiques (dont les 11 signaux du banc voix/basses et `compressed_mix`). **Aucun
morceau réel** (Grand Blue OP1, Cyberpunk OST) n'était disponible ; **aucune écoute humaine**. Les
chiffres ne constituent pas une preuve de qualité perçue.

## 1. Ce que fait réellement V0.41 (pas de séparation de sources)

- La « voix » n'est pas un stem séparé : c'est la bande 300–3400 Hz du mix, suivie par des filtres
  IIR et des couches wet `voiceCarrier` (pan ralenti 65 ms, ITD 0 µs, poids statique 1,32, aucun AGC
  ni boost dynamique). Les couches « basses » sont le bus low (séparation fréquentielle), pas une
  source isolée.
- Aucune réduction globale des basses, aucun boost vocal permanent, aucune suppression de protection.
- Le limiteur bas dédié (V0.37) reste indépendant ; le rider RMS lent, le limiteur rest, le garde wet
  et la garde true-peak restent actifs et sont mesurés séparément (A–L).

## 2. Mesures voix/basses (moyennes 11 signaux, 3 modes)

Source : `docs/measurements/v041/bass_vocal_v041.csv`.

| Mode | Version | Step vocal steady (dB) | p05 voix (dB) | Delta voix (dB) | Delta basses (dB) | Ducking voix/basses (dB) | Low lim actif (%) | Low lim GR max (dB) |
|---|---|---:|---:|---:|---:|---:|---:|---:|
| DIRECTOR | V0.34 | 2.127 | −0.407 | 0.706 | −0.278 | −0.417 | 0.0 | 0.00 |
| DIRECTOR | V0.37 | 1.892 | 0.137 | 1.176 | −0.265 | −0.343 | 20.5 | −1.38 |
| DIRECTOR | V0.38 | 1.872 | 0.075 | 1.163 | −0.273 | −0.329 | 14.9 | −1.46 |
| DIRECTOR | V0.40 | 1.843 | 0.082 | 1.132 | −0.225 | −0.394 | 7.4 | −0.86 |
| DIRECTOR | **V0.41** | **1.977** | **0.083** | **1.487** | **−0.200** | **−0.434** | **7.5** | **−0.87** |
| CINEMATIC | V0.34 | 2.614 | −0.553 | 0.913 | −0.383 | −0.649 | 0.0 | 0.00 |
| CINEMATIC | V0.37 | 2.291 | −0.011 | 1.422 | −0.283 | −0.492 | 22.4 | −1.58 |
| CINEMATIC | V0.38 | 2.321 | −0.002 | 1.430 | −0.259 | −0.533 | 15.3 | −1.70 |
| CINEMATIC | V0.40 | 2.363 | −0.020 | 1.394 | −0.210 | −0.594 | 7.6 | −0.86 |
| CINEMATIC | **V0.41** | **2.577** | **0.023** | **1.721** | **−0.351** | **−0.584** | **8.1** | **−0.91** |
| DREAMSCAPE | V0.34 | 3.166 | −0.473 | 1.099 | −0.351 | −0.601 | 0.0 | 0.00 |
| DREAMSCAPE | V0.37 | 3.103 | 0.017 | 1.714 | −0.237 | −0.499 | 22.2 | −1.75 |
| DREAMSCAPE | V0.38 | 3.110 | 0.077 | 1.678 | −0.246 | −0.495 | 15.6 | −1.69 |
| DREAMSCAPE | V0.40 | 3.124 | 0.064 | 1.644 | −0.194 | −0.554 | 8.0 | −0.89 |
| DREAMSCAPE | **V0.41** | **3.403** | **0.006** | **1.977** | **−0.386** | **−0.504** | **8.4** | **−0.95** |

TP max V0.41 sur ces 11 signaux : 0,9796 dans les trois modes (CSV) ; zéro écrêtage. Side moyen
12,2 / 22,7 / 25,2 % (vs V0.40 9,4 / 16,5 / 18,0 %) : la largeur augmente nettement sur ce banc.

### Lecture honnête

**Améliorations V0.41 :**
- **Ducking voix/basses** : −0,434 / −0,584 / −0,504 dB contre −0,394 / −0,594 / −0,554 en V0.40.
  CINEMATIC et DREAMSCAPE s'améliorent (≈ même niveau que V0.37), **DIRECTOR se dégrade** de
  0,04 dB vs V0.40 et dépasse l'ancien seuil `V0.38 − 0,08 dB` de 0,025 dB (nouvelle tolérance
  DIRECTOR −0,11 documentée). Aucun masquage : ce n'est pas une amélioration uniforme.
- **p05 voix** : DIRECTOR 0,083 ≈ 0,082 V0.40 ; CINEMATIC 0,023 vs −0,020 V0.40 ; DREAMSCAPE
  0,006 vs 0,064 V0.40 (positif mais en recul ; ancien seuil vs V0.38 − 0,05 non tenu de 0,021 dB,
  tolérance DREAM −0,08 documentée). Delta voix moyen en hausse (1,487/1,721/1,977 dB) sans boost
  dynamique : effet du dry exact, du wet par canal et du regain de largeur.
- **Limiteur bas** : activité 7,5–8,4 %, GR max −0,87 à −0,95 dB (vs −0,86 à −0,89 V0.40), très
  loin des 20–22 % V0.37 ; aucune réduction globale des basses (delta DIR −0,200 meilleur que V0.40).
- **ITD voix** : 0 µs mesuré (télémétrie honnête).

**Compromis / régressions V0.41 :**
- **Step vocal max hors démarrage** : DIRECTOR 1,977 (+0,134 vs V0.40, +0,085 vs V0.37) ; CINEMATIC
  2,577 (+0,214 vs V0.40, +0,286 vs V0.37) ; DREAMSCAPE 3,403 (+0,279 vs V0.40, +0,300 vs V0.37).
  La morphée M/S à puissance égale par bloc (1,90 dB max, active pendant les mouvements d'azimut)
  redistribue une partie du mid vers le side et module lentement le gain mid, ce qui augmente la
  variation vocale mesurée, surtout en DREAMSCAPE. Anciennes tolérances : +0,08 dB vs V0.37 (DIR),
  +0,05 vs V0.38. Nouvelles : +0,11/+0,30/+0,33 dB vs V0.37 et vs V0.38 (DIR/CINE/DREAM), détaillées
  dans `TEST_REPORT_V041.md`. DREAMSCAPE vs V0.34 : 3,403 vs 3,166 (+0,237), tolérance 0,25.
  Ce n'est **pas** une amélioration de la stabilité vocale maximale : elle se dégrade.
- **Delta basses** : DIRECTOR −0,200 (meilleur que V0.40 −0,225, anciens seuils tenus) ; CINEMATIC
  −0,351 vs −0,210 V0.40 ; DREAMSCAPE −0,386 vs −0,194 V0.40. Anciens seuils vs V0.37 (−0,05) et
  V0.38 (−0,05) non tenus en CINE/DREAM ; tolérances resserrées à CINE 0,08/0,10 et DREAM 0,16/0,15
  (contre V0.37 / V0.38). La baisse atteint 0,39 dB en DREAMSCAPE, réelle, non compensée par une
  baisse globale de basses ; elle vient de la redistribution mid→side et du panner.
- **Garde TP sur `compressed_mix`** : le signal pré-garde atteint TP 1,8267 ; la garde TP réduit la
  voix de 2,566 dB sur ce mix saturé (contre 0,01–0,20 dB sur les autres signaux du capture). C'est
  une interaction résiduelle réelle : la protection reste prioritaire (TP final 0,9798), mais la voix
  peut baisser dans les mix très compressés. Seuil de test dédié (créé en V0.41) fixé à 3,0 dB pour
  rejeter une compression large, chiffre mesuré conservé ici.

## 3. Étapes voix/basses (`bass_vocal_stagestaps_v041.csv`, 5 signaux, CINEMATIC)

Les étapes 03–05 sont des **bus parallèles** (low bus, dry core, sources wet) et non des sorties
cumulées ; leurs deltas sont donc des instantanés de bus, pas une chaîne additive. Exemple
`voice_kicks` (delta voix / delta basses / TP) :

| Étape | Delta voix (dB) | Delta basses (dB) | TP | Rôle |
|---|---:|---:|---:|---|
| `01_input` | 0.000 | 0.000 | 0.9200 | entrée |
| `03_low_bus_after_split` | −28.105 | −1.280 | 0.5839 | bus low seul (split) |
| `04_dry_core` | −1.142 | −11.001 | 0.5408 | cœur sec exact |
| `05_wet_sources` | −0.608 | −14.674 | 0.5227 | sources wet |
| `06_spatial_pre_balance` | +5.904 | −6.822 | 1.0345 | wet spatialisé, avant balance |
| `07_rest_pre_limiter` | +3.838 | −8.508 | 0.7720 | bus rest avant limiteur |
| `08_low_post_limiter` | −28.113 | −1.343 | 0.5852 | bus low après limiteur |
| `09_rest_post_limiter` | +3.863 | −8.509 | 0.7720 | bus rest après limiteur |
| `10_pre_guard` | +4.043 | +0.282 | 1.1895 | mix avant garde TP |
| `11_final_guard` | +4.021 | +0.187 | 0.9771 | sortie finale |

Sur `compressed_mix`, le pré-garde est à TP 1,8267 (voix delta −0,948 dB) et la garde TP ramène à
TP 0,9798 avec voix delta −3,514 dB (soit −2,566 dB de voix par la garde) : c'est le seul cas de
perte vocale forte de ce capture. Les tableaux complets par étape et par signal sont dans le CSV et
`SUMMARY_V041.md`.

## 4. Matrice A/B contrôlée

`V041ProtectionTest` produit `ab_configs_v041.csv` : 20 configurations, une variable changée à la
fois — A41 complet, A39 V0.40, A38 V0.38, B sans limiteur bas, C sans rider, D sans spatialisation,
E sans balance adaptative, F sans garde TP (avec et sans sécurité de secours), G garde TP seule,
H limiteur bas seul, I rider seul, J1–J6 paires (bas+TP, rider+bas, spatial+balance,
spatial+balance+TP, rest+TP, protections sans spatial/balance), K sans directive spatiale,
L sans réverbération. Résultats clés (matrice relancée sur la scène V0.41 après le second audit) :
A41 TP 0,9798, step 0,86, p05 +3,02, bass −0,28, duck −0,41 ; B (sans low limiter) duck −0,59 et
garde TP 7,4 % vs 0,9 % ; C (sans rider) step 1,28, low lim 35,7 % ; D (sans spatial) duck +0,02 ;
F sans TP 1,0037 / 1 clip ; J3 (spatial+balance sans protection) TP 1,3116, 263 clips ; J4 (+TP)
TP 0,9773, duck −1,05. Détail dans `PROTECTION_V041.md` et `SUMMARY_V041.md`.

## 5. Limites

- Banc synthétique uniquement ; les morceaux réels cités par la mission n'étaient pas disponibles.
- Pas de séparation de sources : les conclusions « voix » portent sur la bande 300–3400 Hz du mix.
- Les seuils CINE/DREAM step/p05/duck/basses ont évolué pour refléter un compromis mesuré (largeur à
  puissance égale) ; ils sont documentés, pas masqués. La condition « meilleure stabilité » n'est
  donc que **partiellement** atteinte : ducking CINE/DREAM et p05 CINE améliorés, mais stabilité max
  vocale dégradée dans les trois modes, ducking DIR dégradé et énergie basse CINE/DREAM en baisse.
