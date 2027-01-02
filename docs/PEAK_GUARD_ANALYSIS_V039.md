# Protection des crêtes, true peak et distorsion V0.39

## 1. Chaîne de protection (inchangée dans son DSP)

1. **Limiteur basses** : look-ahead 64 éch. avant recombinaison, plafond 0,94, porte de crête 2,00,
   plancher 0,50, enveloppe 1/50 ms ; domination `|l| > 0,85·|r|` conservée V0.38 (essai de
   relaxation rejeté, voir AUDIT D3).
2. **Rest limiter** : look-ahead 64 éch.
3. **TruePeakGuardV039** : copie V0.38 — estimateur 4× 12 taps, look-ahead 135 éch., attaque 0,6 ms,
   relâchement 15 ms, plancher 0,50, plafond d'étage 0,975 sous limiteur moteur 0,97 ; compteur actif
   ≥ 0,05 dB, `touched` (seuil 0,999) conservé ; **ajout V0.39** : getter `lastBlockMinGain()` (diagnostic,
   aucun effet audio).
4. **Rider/AGC** : stabilisation de niveau (pas une protection de crête).
5. **Limiteur final moteur** look-ahead 64 + sécurité de sortie.

## 2. Configurations A–J (`ab_configs_v039.csv`, 17 configs, signal chaud normalisé)

Chaque configuration ne change qu'une variable par rapport à A39 (référence V0.39 complète), sauf les
combinaisons J explicitement étiquetées. Signal identique, niveau identique, état initial identique.

| Config | Description | TP estimé | Crête max | Écrêt. | Δ voix | Δ basses | Voix step | p05 | Duck | Lim. basses actif / max | Garde TP actif / touché / max | Side % |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| A39 | scène complète V0.39 | 0,9752 | 0,9752 | 0 | +3,199 | −0,283 | 0,889 | 2,536 | −0,381 | 24,8 % / −2,72 | 0,7 / 1,5 / −0,15 | 1,42 |
| A38 | scène complète V0.38 | 0,9752 | 0,9752 | 0 | +3,198 | −0,282 | 0,889 | 2,536 | −0,382 | 24,7 % / −2,72 | 0,7 / 1,5 / −0,16 | 1,41 |
| B | sans limiteur basses | 0,9764 | 0,9764 | 0 | +3,174 | −0,110 | 0,888 | 2,445 | −0,541 | 0 % | 7,0 / 10,7 / −1,45 | 1,38 |
| C | sans rider/AGC | 0,9816 | 0,9816 | 0 | +5,073 | −0,550 | 1,330 | 3,714 | −0,645 | 34,9 % / −4,68 | 2,9 / 5,8 / −0,39 | 1,83 |
| D | sans spatialisation | 0,9588 | 0,9588 | 0 | −0,108 | −0,116 | 0,157 | −0,230 | +0,023 | 10,9 % / −0,81 | 0 / 0 / 0 | 0,14 |
| E | sans correction de balance | 0,9760 | 0,9760 | 0 | +3,216 | −0,296 | 0,921 | 2,569 | −0,373 | 25,9 % / −2,55 | 0,4 / 0,9 / −0,12 | 1,90 |
| F | sans garde TP, sans sécurité | 0,9925 | 0,9925 | 0 | +3,200 | −0,278 | 0,889 | 2,536 | −0,375 | 24,8 % / −2,72 | 0 / 0 / 0 | 1,42 |
| F+sécu. | F + sécurité indépendante 0,95 | 0,9511 | 0,9500 | 0 | +3,198 | −0,299 | 0,889 | 2,536 | −0,391 | 24,8 % / −2,72 | 0 / 0 / 0 | 1,42 |
| G | garde TP seule | 0,9770 | 0,9754 | 0 | −0,010 | −0,060 | 0,167 | −0,129 | −0,005 | 0 % | 2,2 / 4,1 / −0,38 | 0,14 |
| H | limiteur basses seul | 0,9603 | 0,9603 | 0 | −0,005 | −0,122 | 0,166 | −0,129 | +0,014 | 11,8 % / −0,87 | 0 / 0 / 0 | 0,14 |
| I | rider seul | **1,0135** | 1,0135 | **5** | −0,107 | −0,042 | 0,157 | −0,230 | +0,029 | 0 % | 0 / 0 / 0 | 0,14 |
| J1 | limiteur basses + garde TP | 0,9603 | 0,9603 | 0 | −0,005 | −0,122 | 0,166 | −0,129 | +0,014 | 11,8 % / −0,87 | 0 / 0 / 0 | 0,14 |
| J2 | rider + limiteur basses | 0,9590 | 0,9590 | 0 | −0,107 | −0,116 | 0,157 | −0,230 | +0,023 | 10,9 % / −0,81 | 0 / 0 / 0 | 0,14 |
| J3 | spatial + balance, **sans protection** | **1,2700** | **1,2700** | **203** | +5,080 | +0,133 | 1,320 | 3,714 | −0,591 | 0 % | 0 / 0 / 0 | 1,72 |
| J4 | spatial + balance + garde TP | 0,9773 | 0,9773 | 0 | +5,028 | −0,204 | 1,408 | 3,714 | −0,989 | 0 % | 10,2 / 14,9 / −2,28 | 1,76 |
| J5 | rest limiter + garde TP | 0,9770 | 0,9754 | 0 | −0,010 | −0,060 | 0,167 | −0,129 | −0,005 | 0 % | 2,2 / 4,1 / −0,38 | 0,14 |
| J6 | low + rest + rider + TP, sans spatial/balance | 0,9590 | 0,9590 | 0 | −0,107 | −0,116 | 0,157 | −0,230 | +0,023 | 10,9 % / −0,81 | 0 / 0 / 0 | 0,14 |

**Constats :**
- **La spatialisation seule dépasse** : J3 true peak 1,2700 et **203 écrêtages** ; au niveau de l'étage
  spatial + gardes internes sans garde TP (11 signaux du banc basses/voix), 2 696 écrêtages cumulés et
  TP moyen 1,096 (`bass_vocal_stages_v039.csv`). La garde TP n'est pas optionnelle.
- **Garde TP seule** : ramène 0,9925 → 0,9770 sans écrêtage (J4 : 1,2700 → 0,9773, 10,2 % actif,
  GR max −2,28 dB).
- **Le rider seul n'est pas une protection de crête** : TP 1,0135, 5 écrêtages. Il reste nécessaire à
  la stabilité (C sans rider : voix step 1,330 vs 0,889, basses −0,550).
- **F + sécurité indépendante** : fonctionne (0,9511, 0 écrêtage) mais réduit tout le signal à 0,95 ;
  ce n'est qu'un filet de secours, pas la protection normale (A39 0,9752 avec seulement 1,5 % touché).
- **J4** : sans rider ni limiteur basses, la garde TP protège la crête mais la voix reste instable
  (+5,03 dB, duck −0,989) → les protections sont complémentaires, pas interchangeables.
- **A39 ≈ A38** : la correction de balance V0.39 ne change pas la protection (TP identique 0,9752,
  écart voix/basses 0,001 dB).
- **Aucun écrêtage** dans les 288 rendus A/B V0.39 ; true peak max **0,9804** (V0.38 : 0,9802 ; V0.34 :
  1,0532).

## 3. THD et IMD séparées (`distortion_v039.csv`, 13 mesures)

| Test | Condition | Niveau | THD (dB) | IMD (dB) | TP | Note |
|---|---|---:|---:|---:|---:|---|
| Garde TP V0.39 | 1 kHz au-dessus du plafond | 0,96 | **−159,44** | — | 0,9578 | réduction de gain pure, plancher flottant |
| Garde TP V0.38 | idem | 0,96 | −159,44 | — | 0,9578 | identique |
| Garde TP V0.37 | idem | 0,96 | −159,44 | — | 0,9578 | identique |
| Garde TP V0.39 | deux tons 1 000+1 500 Hz au-dessus du plafond | 1,07 | — | **−161,61** | 0,9554 | produits 500/2 000/2 500 Hz |
| Garde TP V0.39 | deux tons, bypass (même latence, gain 1) | 1,07 | — | −166,35 | 1,0573 | plancher de mesure |
| Étage complet V0.39 | 1 kHz chaud, directive fixe | 0,96 | **−109,76** | — | 0,9297 | plein régime |
| Étage complet V0.39 | 1 kHz bas, région linéaire | 0,25 | −105,19 | — | 0,3508 | région linéaire |
| Étage complet V0.39 | deux tons chauds | 1,07 | — | **−96,55** | 0,9246 | |
| Étage complet V0.39 | deux tons bas | 0,27 | — | −93,58 | 0,3482 | |
| Chaîne V0.39 | 1 kHz chaud, SMART complète | 0,96 | **−83,10** | — | 1,0249 | avant limiteur final ? voir CSV (TP estimé local) |
| Chaîne V0.39 | 1 kHz bas, linéaire | 0,25 | −81,72 | — | 0,5603 | |
| Chaîne V0.39 | deux tons chauds | 1,07 | — | **−71,60** | 0,9386 | |
| Chaîne V0.39 | deux tons bas | 0,27 | — | −83,93 | 0,6718 | |

- **THD et IMD sont mesurées séparément** (mono-ton pour THD, deux tons 1 000+1 500 Hz pour IMD,
  produits 500/2 000/2 500 Hz) ; la garde TP n'ajoute pas de distorsion mesurable (valeurs au plancher
  numérique flottant : −159 dB n'est pas une preuve absolue de transparence).
- La chaîne complète chauffe la distorsion (−83 dB THD, −71,6 dB IMD) : valeurs faibles mais non nulles,
  dominées par le limiteur final/les gains ; aucun écrêtage dur.
- **Limite** : mesure fenêtrée sur tonalités synthétiques, pas de test IMD musical large bande, pas de
  mesure Android.

## 4. Limites du calcul true peak (`true_peak_estimator_v039.csv`)

L'estimateur utilisé par la garde est un suréchantillonnage **4× à 12 taps** (3 phases
inter-échantillons). Comparé à une référence hors ligne 16× sinc sur 8 signaux :

| Signal | Crête échantillonnée | Estimateur 4× 12 taps | Référence 16× sinc | Erreur est. vs réf (dB) | Réf. vs crête éch. (dB) |
|---|---:|---:|---:|---:|---:|
| 1 kHz phase 45°, 0,95 | 0,95000 | 0,95000 | 0,95000 | 0,000 | 0,000 |
| 11,3 kHz, 0,90 | 0,90000 | 0,90000 | 0,90074 | −0,007 | +0,007 |
| **17 kHz, 0,80** | 0,79847 | 0,79847 | 0,80514 | **−0,072** | +0,072 |
| deux tons chauds | 1,0567 | 1,0573 | 1,0572 | +0,000 | +0,004 |
| signal chaud en entrée | 0,8111 | 0,8149 | 0,8151 | −0,002 | +0,043 |
| sortie garde 1 kHz 0,96 | 0,9500 | 0,9500 | 0,9500 | 0,000 | 0,000 |
| sortie étage chaud 1 kHz | 0,9284 | 0,9284 | 0,9284 | 0,000 | 0,000 |
| sortie chaîne chaude 1 kHz | 0,9213 | 0,9220 | 0,9220 | −0,000 | +0,007 |

- **La crête échantillonnée sous-estime** le vrai pic inter-échantillons de +0,007 à +0,072 dB sur ces
  signaux (jusqu'à +0,043 dB sur le signal chaud large bande).
- L'estimateur 4× suit la référence à ≤ 0,007 dB sauf à 17 kHz (**−0,072 dB** : sous-estimation near
  Nyquist). Ce n'est **pas un true-peak certifié** (pas de norme ITU-R BS.1770 / filtre 192 kHz) ; le
  plafond 0,975 et la marge mesurée ~0,9804 laissent ~0,02 de marge, pas une garantie universelle.
- Les chiffres `true_peak_est` de tous les CSV sont des estimations 4×, jamais présentées comme crête
  échantillonnée ni comme true peak certifié.

## Fichiers

`TruePeakGuardV039.kt`, `V039ProtectionTest.kt` (2 tests), `ab_configs_v039.csv`,
`peak_guard_timeline_v039.csv` (800 lignes, 10 ms), `distortion_v039.csv`,
`true_peak_estimator_v039.csv`, WAV `pg39_*`, graphes `protection_v039.svg`,
`peak_guard_timeline_v039.svg`, `distortion_v039.svg`.
