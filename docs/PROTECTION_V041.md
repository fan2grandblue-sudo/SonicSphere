# Protection audio et true peak — V0.41.0-alpha01

**Portée :** `TruePeakGuardV040` (réutilisé), limiteur rest look-ahead, limiteur bas dédié, rider RMS,
garde wet et morphée de largeur post-limiteur. Mesures JVM desktop, signaux synthétiques. Aucun
appareil, aucune écoute. L'estimateur true-peak 4× **n'est pas certifié ITU-R BS.1770**.

## 1. Protections en place (aucune supprimée)

| Protection | Rôle | V0.41 |
|---|---|---|
| Garde true-peak finale | Sécurité ultime de crête inter-échantillon | `TruePeakGuardV040` conservé, après la morphée de largeur ; TP estimé final ≤ 1,000 |
| Limiteur rest look-ahead 64 éch. | Écrête les pics du bus rest (dry + wet) | Conservé, gate crête/RMS, release lent |
| Limiteur bas dédié | Réduit uniquement les pics du bus bas, sans ducker la voix | Conservé (V0.37), déclenchement transitoire, release court |
| Rider RMS lent | Contrôle macro de niveau (τ 1,4 s) + makeup 1,8 s | Conservé |
| Garde wet hiérarchique | Baisse texture → haut → voix en dernier si headroom | Conservé |
| Balance `StereoBalanceV041` | Biais moteur uniquement, borné ±2,4 dB, slew 1,5 dB/s | Remplace contrepoids + servo redondant ; gel pendant mouvement |
| Morphée largeur post-limiteur | Restaure la largeur pendant les gestes SMART | Après limiteurs, avant garde TP ; gains M/S constants par bloc lissés (1,90 dB max), puissance L²+R² conservée en moyenne de bloc, mid plancher 75 % |

## 2. Précision de l'estimateur true-peak (`true_peak_estimator_v041.csv`)

Comparaison de l'estimateur 4× 12 taps à une référence 16× sinc (approximation, non certifiée
non plus) ; JVM.

| Signal | Crête échantillon | Estimateur 4× | Réf. 16× sinc | Erreur est./réf. (dB) |
|---|---:|---:|---:|---:|
| 1 kHz phase 45°, 0,95 | 0.95000 | 0.95000 | 0.95000 | 0.000 |
| 11,3 kHz, 0,90 | 0.90000 | 0.90000 | 0.90074 | −0.007 |
| 17 kHz, 0,80 | 0.79847 | 0.79847 | 0.80514 | **−0.072** (sous-estimation) |
| Two-tone 1+1,5 kHz chaud | 1.05668 | 1.05725 | 1.05722 | 0.000 |
| Signal chaud 1,04 (sample) | 0.81114 | 0.81491 | 0.81513 | −0.002 |
| Sortie garde 1 kHz 0,96 | 0.95000 | 0.95000 | 0.95000 | 0.000 |
| Sortie scène V0.41 1 kHz chaud | 0.93028 | 0.93028 | 0.93028 | 0.000 |
| Sortie chaîne V0.41 1 kHz chaud | 0.95805 | 0.95805 | 0.95816 | −0.001 |
- L'estimateur suit correctement les signaux <=11,3 kHz ; **à 17 kHz il sous-estime de 0,072 dB**
  par rapport à la référence 16×. La marge de sécurité du garde (plafond interne 0,95 mesuré en
  sortie de garde) absorbe cette incertitude sur les cas testés, mais **aucune garantie ITU** n'est
  apportée. Le garde ne doit pas être présenté comme certifié BS.1770.

## 3. Distorsion THD / IMD (`distortion_v041.csv`)

| Test | Condition | Niveau | THD (dB) | IMD (dB) | TP estimé |
|---|---|---:|---:|---:|---:|
| Garde | V0.40 1 kHz au-dessus plafond | 0.96 | −159.44 | — | 0.9578 |
| Garde | V0.37/V0.38 1 kHz au-dessus plafond | 0.96 | −159.44 | — | 0.9578 |
| Garde | Two-tone au-dessus plafond | 1.07 | — | −161.61 | 0.9554 |
| Garde | Two-tone bypass (unité) | 1.07 | — | −166.35 | 1.0573 |
| Étage V0.41 | 1 kHz chaud | 0.96 | −113.81 | — | 0.9361 |
| Étage V0.41 | 1 kHz bas | 0.25 | −111.20 | — | 0.3642 |
| Étage V0.41 | Two-tone chaud | 1.07 | — | −99.54 | 0.9246 |
| Étage V0.41 | Two-tone bas | 0.27 | — | −99.13 | 0.3628 |
| Chaîne V0.41 | 1 kHz chaud | 0.96 | −81.87 | — | 1.0184 |
| Chaîne V0.41 | 1 kHz bas | 0.25 | −80.46 | — | 0.6505 |
| Chaîne V0.41 | Two-tone chaud | 1.07 | — | −70.44 | 0.9725 |
| Chaîne V0.41 | Two-tone bas | 0.27 | — | −81.91 | 0.7767 |
| Chaîne V0.40 (réf.) | 1 kHz chaud | 0.96 | −83.26 | — | 1.0238 |
| Chaîne V0.40 (réf.) | 1 kHz bas | 0.25 | −81.70 | — | 0.5610 |
| Chaîne V0.40 (réf.) | Two-tone chaud | 1.07 | — | −71.46 | 0.9387 |
| Chaîne V0.40 (réf.) | Two-tone bas | 0.27 | — | −83.91 | 0.6724 |

- Le garde seul reste très propre (THD/IMD < −159 dB).
- Étage V0.41 : meilleur que V0.40 en THD/IMD (THD chaud −113,81 vs −109,76 ; THD bas −111,20
  vs −105,19 ; IMD chaud −99,54 vs −96,55 ; IMD bas −99,13 vs −93,58) grâce au cœur sec exact et
  au panner par canal.
- **Chaîne complète V0.41** (directeur SMART réel CINEMATIC, test `V036Chain`) : THD chaud
  −81,87 dB (vs −83,26 V0.40, +1,4 dB), THD bas −80,46 (vs −81,70, +1,2 dB), IMD chaud −70,44
  (vs −71,46, +1,0 dB), IMD bas −81,91 (vs −83,91, +2,0 dB). La morphée M/S à puissance égale est
  appliquée avec des **gains constants par bloc** (période 5,3 ms, lissage 20 ms) : il n'y a plus
  de racine carrée par échantillon (une version antérieure tombait à −45 dB de THD, défaut corrigé).
  La modulation lente du gain mid pendant les gestes crée des raies latérales mesurées par le
  THD/IMD ; la régression vs V0.40 est faible (−1 à −2 dB) mais mesurable, documentée comme compromis.
- **TP de la chaîne V0.41** : 1,0184 sur `chain_thd hot_1k` (vs 1,0238 V0.40) et 0,9725 / 0,6505 /
  0,7767 pour les autres cas. La scène complète A41 est ≤ 1,000 et sans écrêtage ; le dépassement
  de 1,0184 en sortie de `V036Chain` (harnais de test avec directeur SMART) existe aussi en V0.40
  et n'est pas couvert par une assertion de crête : **limite ouverte**, à investiguer (le harnais
  ajoute probablement un étage de gain/fondu après la garde ; non confirmé ici).

## 4. Matrice A/B 20 configurations A–L (`ab_configs_v041.csv`)

Chaque configuration ne change qu'une variable par rapport à la scène complète (sauf paires
explicites) ; signaux du banc de protection, JVM. Le tableau complet est dans
`SUMMARY_V041.md` (généré) et le CSV. Points clés :

- **A41 complet V0.41** : TP 0,9798, crête 0,9798, 0 écrêtage, voice delta +3,66 dB, bass −0,28,
  step 0,86, p05 +3,02, duck −0,41, limiteur bas actif 26,0 % (GR max −2,83), garde TP active 0,9 %.
- **A39/A38 (V0.40/V0.38)** : TP 0,9752/0,9752, duck −0,38/−0,38, step 0,88/0,89.
- **B sans limiteur bas** : low_lim 0 %, bass −0,11 (vs −0,28), duck −0,59 (vs −0,41), garde TP
  active 7,4 % (vs 0,9 %), TP 0,9777 : le limiteur bas n'est pas la sécurité true-peak ; sans lui
  ducking et charge de garde augmentent.
- **C sans rider** : voice +5,59 dB, step 1,28, duck −0,67, low lim 35,7 % (−5,12 dB), garde 4,2 %,
  TP 0,9800 : le rider stabilise le niveau et réduit la charge des protections.
- **D sans spatialisation** : side 0,1 %, duck +0,02, step 0,16, low lim 10,9 %, TP 0,9588.
  **E sans balance** : side 1,6 %, duck −0,39, TP 0,9799, balance err 0,16. Le ducking vient de la
  spatialisation, pas des protections seules.
- **F sans garde TP** : TP **1,0037**, **1 échantillon écrêté** sans sécurité ; 0,9516 avec sécurité
  indépendante (sample-peak 0,95, `safety_applied=1`). La garde reste nécessaire : J3
  (spatial+balance sans protection) atteint TP **1,3116**, crête 1,3116, **263 échantillons
  écrêtés**. J4 (+ garde TP) ramène à TP 0,9773, 0 écrêtage (duck −1,05, step 1,40, garde 10,9 % :
  interaction réelle).
- **G garde TP seule** : TP 0,9770, garde active 2,2 % ; **H limiteur bas seul** : TP 0,9603, low
  lim 11,8 % (−0,87 dB) ; **I rider seul** : TP 1,0135, crête 1,0135, **5 échantillons écrêtés**
  → le rider n'est pas une protection de crête.
- **K sans directive spatiale V0.41** : TP 0,9588, duck +0,02 ; **L sans réverbération** : TP
  0,9752, duck −0,26 (vs −0,41), step 0,38 (vs 0,86) : la réverbération contribue au ducking et aux
  variations vocales.

**Correction second audit** : la première version du test laissait `v41=false` par défaut, si bien
que B–L testaient la scène V0.40 (seules A41/K/L utilisaient V0.41). Le défaut est corrigé
(`v41=true` par défaut ; A39/A38 explicitement `v41=false`) et les 20 configurations ont été
relancées sur la scène V0.41 ; les chiffres ci-dessus sont ceux de cette relance (2 tests PASS).
Les attributions causales B/C/D/F comparent désormais A41.

## 5. Timeline (`peak_guard_timeline_v041.csv`)

800 points (10 ms, 0–8 s) sur signal synthétique voix + kick + basses : énergie basses, gain du
limiteur bas (dB), gain de la garde TP (dB), déclencheurs low/TP. Utilisée pour vérifier que le
limiteur bas réagit aux transitoires et que la garde TP reste bornée ; graphique dans
`docs/measurements/v041/charts/peak_guard_timeline_v041.svg` (si généré) et données CSV.

## 6. Limites

Estimateur non certifié (sous-estimation HF mesurée −0,072 dB à 17 kHz), tests synthétiques, pas
d'écoute ni de mesure in situ. La non-linéarité de la morphée de largeur ajoute de l'IMD en chaîne
chaude (documentée ci-dessus) ; c'est un risque à évaluer à l'écoute. La perte vocale de 2,57 dB par
le garde TP sur `compressed_mix` reste un défaut non résolu (voir `BASS_VOCAL_V041.md`).
