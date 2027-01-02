# Protection, true peak et distorsion V0.40

**Mesures JVM desktop uniquement** (estimateur 4× 12 taps, non certifié ITU-R BS.1770 ; aucun
Pixel 6a, aucune écoute). Les seuils de `TruePeakGuardV040` sont **inchangés** par rapport à V0.39 :
look-ahead 135 éch., attaque 0,6 ms, relâchement 15 ms, plancher 0,50, plafond d'étage 0,975,
seuil actif ≥ 0,05 dB.

## 1. Matrice A–J (`ab_configs_v040.csv`, 17 configurations, un seul facteur modifié)

Fixture commune : voix + kick + basses (signal de protection). « Réf. » = V0.40 complet.
`A39_full_v040` désigne l'étage V0.40 complet (nom de configuration conservé de la trame A–J).

| Config | TP estimé | Crête max | Clips | Δ voix dB | Δ basses dB | Lim. basses actif % / GR max | Garde TP actif % / touché % / GR max | Rider min dB | Sécurité indép. |
|---|---:|---:|---:|---:|---:|---:|---|---:|---:|
| **A39 complet V0.40** | **0,9752** | 0,9752 | 0 | +3,189 | −0,295 | 25,3 / −2,80 | 0,7 / 1,5 / −0,16 | −0,52 | 0 |
| A38 complet V0.38 | 0,9752 | 0,9752 | 0 | +3,198 | −0,282 | 24,7 / −2,72 | 0,7 / 1,5 / −0,16 | −0,51 | 0 |
| B sans limiteur basses | 0,9764 | 0,9764 | 0 | +3,164 | **−0,113** | 0,0 / 0,00 | **7,1 / 10,6 / −1,48** | −0,52 | 0 |
| C sans rider/AGC | 0,9799 | 0,9799 | 0 | +5,067 | −0,564 | 35,1 / −4,75 | 2,5 / 5,2 / −0,37 | 0,00 | 0 |
| D sans spatialisation | 0,9588 | 0,9588 | 0 | −0,108 | −0,116 | 10,9 / −0,81 | 0,0 / 0,0 / 0,00 | −0,15 | 0 |
| E sans balance | 0,9760 | 0,9760 | 0 | +3,216 | −0,296 | 25,9 / −2,55 | 0,4 / 0,9 / −0,12 | −0,51 | 0 |
| F sans garde TP ni sécurité | **0,9930** | 0,9930 | 0 | +3,191 | −0,291 | 25,3 / −2,80 | 0,0 / 0,0 / 0,00 | −0,52 | 0 |
| F + sécurité échantillon 0,95 | **0,9517** | 0,9500 | 0 | +3,189 | −0,309 | 25,3 / −2,80 | 0,0 / 0,0 / 0,00 | −0,52 | 1 |
| G garde TP seule | 0,9770 | 0,9754 | 0 | −0,010 | −0,060 | 0,0 / 0,00 | 2,2 / 4,1 / −0,38 | 0,00 | 0 |
| H limiteur basses seul | 0,9603 | 0,9603 | 0 | −0,005 | −0,122 | 11,8 / −0,87 | 0,0 / 0,0 / 0,00 | 0,00 | 0 |
| I rider seul | **1,0135** | 1,0135 | **5** | −0,107 | −0,042 | 0,0 / 0,00 | 0,0 / 0,0 / 0,00 | −0,15 | 0 |
| J1 low + TP | 0,9603 | 0,9603 | 0 | −0,005 | −0,122 | 11,8 / −0,87 | 0,0 / 0,0 / 0,00 | 0,00 | 0 |
| J2 rider + low | 0,9590 | 0,9590 | 0 | −0,107 | −0,116 | 10,9 / −0,81 | 0,0 / 0,0 / 0,00 | −0,15 | 0 |
| J3 spatial + balance sans protection | **1,2722** | 1,2722 | **201** | +5,073 | +0,131 | 0,0 / 0,00 | 0,0 / 0,0 / 0,00 | 0,00 | 0 |
| J4 spatial + balance + TP | 0,9773 | 0,9773 | 0 | +5,021 | −0,207 | 0,0 / 0,00 | 10,2 / 14,9 / −2,29 | 0,00 | 0 |
| J5 rest + TP | 0,9770 | 0,9754 | 0 | −0,010 | −0,060 | 0,0 / 0,00 | 2,2 / 4,1 / −0,38 | 0,00 | 0 |
| J6 low+rest+rider+TP sans spatial/balance | 0,9590 | 0,9590 | 0 | −0,107 | −0,116 | 10,9 / −0,81 | 0,0 / 0,0 / 0,00 | −0,15 | 0 |

### Ce que la matrice démontre

- **Mesuré** : la garde true-peak reste **indispensable** — J3 sans protection atteint 1,2722 avec
  201 écrêtages ; I (rider seul) atteint 1,0135 avec 5 écrêtages ; F sans garde TP atteint 0,9930.
- **Mesuré** : retirer le limiteur basses (B) laisse davantage de basses (−0,113 vs −0,295 dB) mais
  reporte la charge sur la garde TP (7,1 % / −1,48 dB vs 0,7 % / −0,16 dB) et augmente le ducking
  voix/basses (−0,541 vs −0,381 dB) : le limiteur basses reste utile et sa porte d'onset V0.40
  n'augmente pas la charge de la garde TP sur cette fixture (0,7 % comme V0.38/V0.39, GR max
  −2,80 vs −2,72 dB) tout en coupant un peu moins de basses (−0,295 vs −0,282 dB, +0,013).
- **Mesuré** : sans rider (C), la voix monte +5,067 dB mais les basses sont coupées −0,564 dB et le
  limiteur basses travaille 35,1 % / −4,75 dB : le rider est conservé.
- **Mesuré** : la sécurité indépendante à 0,95 (F+sécurité) ramène le TP à 0,9517 (crête 0,9500)
  sans écrêtage, mais coupe les basses −0,309 dB ; elle reste une protection de repli, pas un
  remplacement de la garde TP.
- **Mesuré** : A39 V0.40 ≈ A38 V0.38 sur cette fixture (TP 0,9752, voix +3,189 vs +3,198, basses
  −0,295 vs −0,282, garde TP 0,7 %/1,5 %/−0,16) — la porte d'onset ne change pas le comportement
  de protection sur ce mélange voix+kick+basses.

## 2. Chronologie (`peak_guard_timeline_v040.csv`, 800 points, 10 ms)

Signal synthétique voix + kick + basses, 8 s : **196 blocs sur 800** déclenchent le limiteur
basses (gain min −2,368 dB, moyen −0,108 dB sur les 800 blocs) ; la garde true-peak est touchée sur
**800/800** blocs (gain min −7,675 dB, moyen −6,221 dB). La garde TP travaille fort sur ce signal
très chaud ; c'est la protection attendue, pas un pompage global du limiteur basses (gain moyen
−0,11 dB).

## 3. Distorsion harmonique et d'intermodulation (`distortion_v040.csv`, 13 mesures)

| Condition | THD (dB) | IMD (dB) | TP estimé | Note |
|---|---:|---:|---:|---|
| Garde TP seule, 1 kHz au-dessus du plafond | **−159,44** | — | 0,9578 | plancher flottant |
| Garde TP seule, deux tons 1 kHz + 1,5 kHz | — | **−161,61** | 0,9554 | produits 500/2000/2500 Hz |
| Garde TP seule, deux tons bypass | — | −166,35 | 1,0573 | même latence, gain unité |
| Étage V0.40, 1 kHz chaud | −109,76 | — | 0,9297 | directive fixe |
| Étage V0.40, 1 kHz bas niveau | −105,19 | — | 0,3508 | région linéaire |
| Étage V0.40, deux tons chauds | — | −96,55 | 0,9246 | 1 kHz + 1,5 kHz |
| Étage V0.40, deux tons bas niveau | — | −93,58 | 0,3482 | région linéaire |
| Chaîne complète V0.40, 1 kHz chaud | **−83,26** | — | 1,0238 | TP estimé avant limiteur final |
| Chaîne complète V0.40, 1 kHz bas niveau | **−81,70** | — | 0,5610 | région linéaire |
| Chaîne complète V0.40, deux tons chauds | — | **−71,46** | 0,9387 | 1 kHz + 1,5 kHz |
| Chaîne complète V0.40, deux tons bas niveau | — | **−83,91** | 0,6724 | région linéaire |

Comparaison V0.39 : chaîne THD −83,10/−81,72 dB, IMD −71,60/−83,93 dB ; étage THD −109,76/−105,19,
IMD −96,55/−93,58 ; garde −159,44/−161,61. **Mesuré** : V0.40 est équivalent à V0.39 à ±0,16 dB
près (bruit de mesure), aucune dégradation de distorsion introduite par les correctifs V0.40. La
distorsion de la chaîne complète (−83 dB THD, −71,5 dB IMD en deux tons chauds) est faible mais non
nulle : elle vient des protections dynamiques (limiteur, garde, rider), pas d'un ajout V0.40.

## 4. Estimateur true peak (`true_peak_estimator_v040.csv`, 8 signaux)

Estimateur 4× 12 taps comparé à une référence 16× sinc :

| Signal | Crête échantillon | Estimateur 4× | Référence 16× | Erreur est./réf. |
|---|---:|---:|---:|---:|
| 1 kHz phase 45°, 0,95 | 0,95000 | 0,95000 | 0,95000 | 0,000 dB |
| 11,3 kHz, 0,90 | 0,90000 | 0,90000 | 0,90074 | −0,007 dB |
| **17 kHz, 0,80** | 0,79847 | 0,79847 | 0,80514 | **−0,072 dB** |
| Deux tons chauds | 1,05668 | 1,05725 | 1,05722 | 0,000 dB |
| Signal chaud 1,04 | 0,81114 | 0,81491 | 0,81513 | −0,002 dB |
| Sortie garde 1 kHz 0,96 | 0,95000 | 0,95000 | 0,95000 | 0,000 dB |
| Sortie étage 1 kHz chaud | 0,92843 | 0,92843 | 0,92843 | 0,000 dB |
| Sortie chaîne 1 kHz chaud | 0,92126 | 0,92199 | 0,92201 | −0,000 dB |

**Limite** : l'estimateur sous-estime jusqu'à 0,072 dB à 17 kHz ; ce n'est pas un true-peak
certifié BS.1770. Les tests vérifient TP estimé ≤ 1,000, pas une conformité normative.

## 5. Limites et non-validé

- **Mesuré** : JVM desktop, fixtures synthétiques, 4× 12 taps ; THD/IMD par FFT mais plancher
  flottant parfois atteint (−159 dB).
- **Non testé** : Pixel 6a, Android 16, AudioTrack, hauts-parleurs/casque, musique réelle ; aucun
  écoute.
- **Non validé** : l'impact perceptif de la réduction TP jusqu'à −2,28 dB (J4) ou de la garde sur
  maître compressé (crête pré-garde 1,82) n'est pas évalué à l'oreille.
- **Déduit** : la garde TP à latence fixe reste la protection la plus sûre parmi les combinaisons
  mesurées ; la sécurité échantillon seule est trop grossière.

## Fichiers

`V040ProtectionTest.kt` (2 tests), `TruePeakGuardV040.kt`, `ab_configs_v040.csv`,
`peak_guard_timeline_v040.csv`, `distortion_v040.csv`, `true_peak_estimator_v040.csv`, graphes
`protection_v040.svg`, `peak_guard_timeline_v040.svg`, `distortion_v040.svg`.
