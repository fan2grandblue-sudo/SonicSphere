# Protection des crêtes V0.32 — le limiteur en dernier recours

## 1. Problème

En V030/V031, les crêtes pré-limiteur dépassaient largement 1,0 FS (V030 : moyenne 0,999 / 1,035 / 1,043 FS, max 2,03 FS ; V031 : 0,918 / 0,951 / 0,948 FS, max 1,762 FS) et le limiteur moteur (look-ahead 0,97 FS) faisait le gros du travail : GR max moyenne 1,605 / 1,761 / 1,803 dB en V030, 1,173 / 1,267 / 1,264 dB en V031, avec des pointes à 6,42 dB (V030) et 5,18 dB (V031).

## 2. Chaîne de protection V032 (ordre réel dans l'étage, avant le limiteur)

| Niveau | Mécanisme | Portée | Réglages |
|---|---|---|---|
| 1 | **Garde-fou wet ciblé** | couche wet seulement (texture → high → mid voix) | déclencheur 1,06 FS, attaque 10 ms, relâche 180 ms, planchers 0,55 / 0,90 / 0,88, dry fixe, n'agit que si le pic baisse |
| 2 | **Trim de crête lent du reste** | reste sans basses | plafond 0,86 FS, plancher 0,55, attaque τ 20 ms, relâche τ 500 ms |
| 3 | **Tasseur de basses sélectif** | bus basses seulement | 0,88 FS, plancher 0,82, crête > 2,2 × RMS lente, relâche 20 ms |
| 4 | **Protecteur de crête look-ahead du bus reste** | reste sans basses, jamais le low | plafond **0,84 FS**, look-ahead **32 échantillons** (0,67 ms à 48 kHz), attaque linéaire sur 32 échantillons avant chaque pic, relâche **30 ms** par échantillon (`1 − exp(−1/(sr·0,030))`), **gain stéréo partagé**, 0 allocation |
| 5 | **Limiteur moteur** | mix complet | look-ahead 0,97 FS, inchangé ; `predictiveAttack` activé aussi pour V032 |

Le protecteur de crête (niveau 4) calcule pour chaque échantillon `need = 0,84 / max(|L|, |R|)` si le pic dépasse 0,84, propage une rampe linéaire sur les 32 échantillons qui précèdent, puis applique une enveloppe à relâche 30 ms. Il ne s'applique qu'au bus reste (`dry + orbite + texture`, après makeup et rider) ; le low est ajouté ensuite. Aucun trim soutenu n'est appliqué par ce protecteur.

### Télémétrie

`restLimiterMeanDb` (GR moyen cumulé), `restLimiterActivePct` (% blocs actifs), `restLimiterMaxReductionDb` (pire GR), `preLimiterPeak` (= pic de sortie d'étage), `preLimiterLowPeak`, `preLimiterRestPeak`, `preLimiterOrbitPeak`, `preLimiterTexturePeak`, `estimatedPeak` (estimation inter-échantillon par moyenne des échantillons consécutifs), `peakOverUnityBlocks`, `blocks`.

## 3. Résultats mesurés (moyenne 16 items, sauf pires cas)

| Indicateur | V030 DIR / CINE / DREAM | V031 DIR / CINE / DREAM | V032 DIR / CINE / DREAM |
|---|---|---|---|
| Crête pré-limiteur moyenne (pire bloc par rendu) | 0,999 / 1,035 / 1,043 FS | 0,918 / 0,951 / 0,948 FS | **0,883 / 0,907 / 0,908 FS** |
| Crête pré-limiteur max globale | 2,03 FS | 1,762 FS | **1,703 FS** |
| GR limiteur moyenne | 0,471 / 0,496 / 0,487 dB | 0,270 / 0,256 / 0,261 dB | 0,311 / 0,333 / 0,333 dB |
| GR limiteur max moyenne | 1,605 / 1,761 / 1,803 dB | 1,173 / 1,267 / 1,264 dB | **0,931 / 1,036 / 1,015 dB** |
| GR limiteur max globale | 6,42 dB | 5,18 dB | **4,89 dB** |
| Crête de sortie max | 0,970 FS | 0,970 FS | 0,970 FS |
| Écrêtage dur | 0 | 0 | **0** |
| Protecteur reste : GR moyen | — | — | −0,041 / −0,073 / −0,069 dB |
| Protecteur reste : actif | — | — | 11,2 / 14,7 / 13,7 % des blocs |
| Protecteur reste : pire GR | — | — | −6,15 dB (`electronic_dense` DREAMSCAPE) |
| GR limiteur max (pire rendu) | — | — | 4,89 dB (`compressed_mix` DREAMSCAPE) |

Bilan : les crêtes pré-limiteur baissent encore de 0,03 à 0,04 FS en moyenne par rapport à V031 (−0,13 à −0,15 FS vs V030), la GR max du limiteur baisse de ~0,24 dB en moyenne et de 0,29 dB au pire, et la GR **moyenne** augmente légèrement vs V031 (+0,04 / +0,08 / +0,07 dB) car le garde-fou wet, beaucoup plus léger, laisse au limiteur un peu plus de crêtes qu'en V031 — tout en restant sous V030 (−0,16 dB).

### Cas chauds

- `compressed_mix` DREAMSCAPE : crête pré-limiteur max 1,703 FS, GR limiteur max 4,89 dB, GR moyenne 3,27 dB (max des 144 rendus), protecteur reste actif 99,2 % des blocs, garde-fou wet −2,13 dB. C'est un master saturé : les protections font leur travail mais le limiteur reste très sollicité.
- `electronic_dense` DREAMSCAPE : pire GR du protecteur reste (−6,15 dB) sur un pic isolé.

## 4. Banc de distorsion mesurable (étage seul, directive fixe, 48 kHz)

`V032DistortionTest` (5 s, 2 s de préchauffage, 3 s analysées ; THD = harmoniques 2–10 ; IMD = produits 2f1−f2, 2f2−f1, f1+f2, f2−f1, 3f1−2f2, 3f2−2f1 ; `thdn_db` = puissance hors fondamentale, dominé par la dérive lente de l'AGC, pas une distorsion harmonique) :

| Cas | V030 | V031 | V032 |
|---|---|---|---|
| Sinus 440 Hz, amplitude 0,35 — THD | −69,43 dB | −69,34 dB | −69,13 dB |
| Sinus 440 Hz, amplitude 0,90 — THD | −69,33 dB | −66,70 dB | **−54,90 dB** |
| Deux tons 1,00 + 1,35 kHz, 0,30 chacun — IMD | −70,51 dB | −70,03 dB | −73,21 dB |
| Deux tons 1,00 + 1,35 kHz, 0,42 chacun — IMD | −70,61 dB | −67,37 dB | **−45,06 dB** |
| Deux tons 80 Hz + 1 kHz, 0,30 chacun — IMD | −62,95 dB | −62,17 dB | −64,28 dB |
| Deux tons 80 Hz + 1 kHz, 0,45 chacun — IMD | −62,96 dB | −62,11 dB | −64,28 dB |
| Crête de sortie d'étage, sinus 0,90 | 1,163 FS | 0,900 FS | 0,900 FS |

Au niveau modéré, l'étage est linéaire à la précision du flottant sur les trois versions (THD/IMD < −62 dB). Au niveau chaud (sinus 0,90 ou deux tons 0,42), le protecteur look-ahead du bus reste crée une modulation de gain douce : THD 440 Hz −54,9 dB (0,0018 % de puissance harmonique, contre −66,7 dB en V031), IMD 1 kHz+1,35 kHz −45,1 dB (contre −67,4 dB), alors que la crête de sortie reste à 0,900 FS (V030 : 1,163 FS, non écrêté à ce stade). Aucun échantillon non fini. Le fichier complet est `docs/measurements/v032/distortion_v032.csv`.

## 5. Limites

- La protection n'est pas transparente à 100 % sur les crêtes fortes : elle ajoute une distorsion mesurable très faible (−55 à −45 dB) sur des signaux tenus chauds, là où V030 laissait la crête au-delà de 1,0 FS (le limiteur moteur l'aurait ensuite écrêtée/limitée).
- `estimatedPeak` reste une estimation (moyenne de deux échantillons consécutifs) : ce n'est pas un true-peak normalisé (pas de suréchantillonnage).
- Masters saturés : protecteur reste quasi continu (99,2 % des blocs sur `compressed_mix`), GR limiteur moyenne jusqu'à 3,27 dB. Le limiteur n'est pas éliminé, il reste le dernier recours.
