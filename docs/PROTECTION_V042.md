# Protection true-peak, intégrité audio et distorsion — V0.42.0-alpha01

**Portée :** JVM desktop, 48 kHz, blocs 256, signaux synthétiques. **Aucun Pixel 6a, aucun ART,
aucune écoute humaine, aucune certification ITU-R BS.1770.** Toutes les protections restent actives ;
aucune n'a été désactivée pour améliorer un chiffre.

## 1. Dépassement « V036Chain 1,0184 » : cause identifiée et fermée

**Cause : artefact de zéro-remplissage du harnais `V036Chain`** (déjà soupçonné dans `AUDIT_V042.md`
A2). `V036Chain` aligne la sortie en retirant 263 échantillons de latence ; la fin du tableau aligné
est complétée par **263 zéros**. L'estimateur 4× voit la cassure brutale signal → 0 comme une crête
inter-échantillon de fin de buffer.

Preuves (`chain_tp_v042.csv`, `true_peak_estimator_v042.csv`, `V042ProtectionTest`) :

| Mesure sur `V42_CINEMATIC_hot_1k` | Valeur |
|---|---:|
| Estimation 4× tableau complet aligné (avec 263 zéros) | **1,01414** |
| Estimation 4× intérieur [1 s, fin − 1 s] | **0,97139** |
| Référence 16× sinc intérieur | 0,97131 |
| Crête échantillonnée | 0,96981 |
| Pic pré-limiteur | 0,97890 |
| GR limiteur max | 0,081 dB |
| GR garde TP max (capture) | 0,000 dB |
| Zéros d'alignement | 263 |

- **Aucun gain n'est ajouté après la protection** ; le directeur SMART ne modifie pas le niveau
  après la garde ; il n'y a pas de crête de transition dans l'intérieur.
- **Cohérence des chemins** : sortie directe scène V0.42 (`stage_v042_out_hot_1k` TP 0,93028),
  chaîne V0.40 (tableau complet, TP 1,0238 historique = même artefact de harnais), chaîne V0.41
  intérieur (TP 0,95805) et chaîne V0.42 intérieur (0,97139) sont mesurées avec le même estimateur ;
  les seuls dépassements > 1,0 se trouvent dans les tableaux complets avec zéros de fin ou dans les
  configurations **sans garde TP**.
- **Estimateur 4×** : erreur −0,072 dB à 17 kHz, −0,007 dB à 11,3 kHz, 0,000 dB à 1 kHz et deux
  tons, −0,002 dB sur signal chaud. Il sous-estime le cas 17 kHz de 0,072 dB : la garde garde une
  marge, aucune conformité ITU-R BS.1770 n'est revendiquée.

## 2. Matrice des protections A–L (`ab_configs_v042.csv`, 20 configurations, 1 variable à la fois)

| Config | Description | TP max | Clips | Step voix | p05 voix | Ducking | Lim bas actif | Balance err abs |
|---|---|---:|---:|---:|---:|---:|---:|---:|
| A41 | V0.42 scène complète | 0,9753 | 0 | 0,918 | 2,748 | −0,430 | 8,84 % | 0,197 |
| A39 | V0.40 complète | 0,9752 | 0 | 0,875 | 2,529 | −0,384 | — | 0,203 |
| A38 | V0.38 référence | 0,9752 | 0 | 0,889 | 2,536 | −0,382 | — | 0,175 |
| B | sans limiteur bas | 0,9762 | 0 | 0,940 | 2,748 | −0,571 | 0 | 0,196 |
| C | sans rider/AGC | 0,9766 | 0 | 1,371 | 3,981 | −0,700 | — | 0,253 |
| D | sans spatialisation | 0,9588 | 0 | 0,157 | −0,230 | +0,023 | — | 0,002 |
| E | sans balance adaptative | 0,9787 | 0 | 0,941 | 3,190 | −0,392 | — | **1,119** |
| F | garde TP OFF, sans sécurité | **1,0096** | **6** | 0,918 | 2,771 | −0,406 | — | 0,198 |
| F+sécurité | idem + sécurité échantillon 0,95 | 0,9513 | 0 | 0,920 | 2,748 | −0,432 | — | 0,198 |
| G | garde TP seule | 0,9770 | 0 | 0,167 | −0,129 | −0,005 | — | 0,001 |
| H | limiteur bas seul | 0,9603 | 0 | 0,166 | −0,129 | +0,014 | — | 0,004 |
| I | rider seul | **1,0135** | **5** | 0,157 | −0,230 | +0,029 | — | 0,002 |
| J1 | bas + TP | 0,9603 | 0 | 0,166 | −0,129 | +0,014 | — | 0,004 |
| J2 | rider + bas | 0,9590 | 0 | 0,157 | −0,230 | +0,023 | — | 0,003 |
| J3 | spatial + balance, **sans protection** | **1,2628** | **256** | 1,321 | 3,981 | −0,598 | — | 0,246 |
| J4 | spatial + balance + garde TP | 0,9770 | 0 | 1,457 | 3,981 | −1,039 | — | 0,257 |
| J5 | limiteur rest + TP | 0,9770 | 0 | 0,167 | −0,129 | −0,005 | — | 0,001 |
| J6 | low+rest+rider+TP sans spatial/balance | 0,9590 | 0 | 0,157 | −0,230 | +0,023 | — | 0,003 |
| K | directive spatiale OFF (dry seul) | 0,9588 | 0 | 0,157 | −0,230 | +0,023 | — | 0,002 |
| L | sans réverbération seule | 0,9814 | 0 | 0,373 | 2,194 | −0,260 | — | 0,153 |

Lecture : la garde TP est indispensable (F, I, J3 dépassent 1,0 sans elle) ; la sécurité indépendante
ramène F à 0,9513 ; le limiteur bas réduit le ducking (B −0,571 vs A −0,430) mais son retrait ne
règle pas la voix ; le rider stabilise la voix (C step 1,371 vs 0,918) mais sans lui le TP dépasse ;
la balance adaptative ne change pas le TP (E 0,9787) mais son retrait dégrade l'erreur de balance à
1,119 dB ; la spatialisation est la principale source de crêtes (J3 1,2628 / 256 clips sans garde,
D 0,9588 sans elle). Aucun étage n'est désactivé dans le chemin livré.

## 3. Distorsion THD / IMD (`distortion_v042.csv`)

| Étage / condition | THD (dB) | IMD (dB) | TP | Note |
|---|---:|---:|---:|---|
| Garde TP seule, 1 kHz au-dessus du plafond | −159,44 | — | 0,9578 | garde seule |
| Garde TP, deux tons 1 kHz + 1,5 kHz | — | −161,61 | 0,9554 | vs contournement −166,35 |
| **Scène V0.42**, 1 kHz chaud 0,96 | **−113,81** | — | 0,9361 | directive fixe |
| Scène V0.42, 1 kHz bas 0,25 | **−111,20** | — | 0,3642 | région linéaire |
| Scène V0.42, deux tons chauds | — | **−99,54** | 0,9246 | 1 kHz + 1,5 kHz |
| Scène V0.42, deux tons bas | — | **−99,13** | 0,3628 | région linéaire |
| Chaîne V0.40 complète, 1 kHz chaud | −83,26 | — | 1,0238 | tableau complet (artefact) |
| Chaîne V0.40, deux tons chauds | — | −71,46 | 0,9387 | |
| Chaîne V0.41 intérieur, 1 kHz chaud / bas | −84,38 / −82,32 | — | 0,9742 / 0,6505 | intérieur |
| Chaîne V0.41 intérieur, deux tons chauds / bas | — | −74,56 / −78,86 | 0,9725 / 0,7767 | intérieur |
| **Chaîne V0.42 intérieur**, 1 kHz chaud / bas | **−87,73 / −85,63** | — | 0,9714 / 0,6184 | intérieur |
| **Chaîne V0.42 intérieur**, deux tons chauds / bas | — | **−68,57 / −71,05** | 0,9377 / 0,7210 | intérieur |

- Les valeurs de scène V0.41 publiées (−113,81/−111,20 dB) étaient en réalité celles de
  `MusicSpatialStageV040` (A1) ; V0.42 mesure la **vraie** `MusicSpatialStageV042` et retrouve les
  mêmes valeurs en régime fixe (la scène V0.42 n'ajoute pas de distorsion linéaire à directive fixe).
- Chaîne V0.42 : THD meilleure que V0.41 (+3,3 dB), **IMD de chaîne moins bonne** (−68,57/−71,05 vs
  −74,56/−78,86 V0.41), alors que la scène seule est à −99,5 dB. L'IMD de chaîne dépend des gestes
  réels du directeur SMART (modulation lente, états, gestes différents avec `azBias` retiré) : ce
  n'est pas une distorsion statique d'un étage et la cause exacte n'est pas isolée. Résultat négatif
  documenté.
- Les lignes V0.40 sont mesurées sur le tableau complet (comme l'historique), les lignes V0.41/V0.42
  sur l'intérieur valide : comparaison V0.40/V0.41 à prendre avec cette réserve de harnais.

## 4. Tests de crêtes, HF, transitoires, mixes compressés

- `V042ProtectionTest` (2 tests) **passe** : `protectionConfigurationsAtoJ`,
  `distortionThdImdAndTruePeakEstimatorLimits`. Invariants : 0 clip, TP ≤ 1,000, pic ≤ 0,971 dans
  les rendus valides ; sécurité indépendante ; garde TP seule ; configurations sans garde qui
  dépassent (prouvant que la garde est réellement active).
- `V042BassVocalTest` : 11 signaux × 3 modes V0.42, 0 écrêtage, TP ≤ 0,9797 ; `compressed_mix` :
  garde TP active 99,9 % des blocs, TP 0,9796, 0 clip.
- `V042FocusAbcTest` : TP ≤ 0,9814, 0 écrêtage.
- `V042AbComparisonTest` : 432 rendus, TP max ≤ 0,9804 (V0.42), 0 écrêtage.
- `V042SpatialTest` : TP ≤ 0,9796.

## 5. Limites

- Estimateur 4× non certifié ITU-R BS.1770 ; erreur 17 kHz −0,072 dB.
- Capture `chain_tp_v042.csv` : `tp_guard_max_red_db = 0,000` sur ce cas précis car le pic
  pré-limiteur 0,97890 reste sous le plafond de la garde après limiteur ; la garde agit sur d'autres
  cas (F/compressed_mix/chaînes), ce n'est pas une désactivation.
- IMD de chaîne V0.42 non isolée ; dépend des gestes du directeur.
- Mesures JVM uniquement, aucun appareil.
