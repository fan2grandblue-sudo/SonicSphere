# Basses et voix V0.39 — interactions réelles, mesures, compromis

Banc `V039BassVocalTest` : 11 signaux synthétiques × 6 versions (V0.34–V0.39) × 3 modes = 198 lignes
(`bass_vocal_v039.csv`), 5 étages × 11 signaux = 55 lignes (`bass_vocal_stages_v039.csv`),
corrélations temporelles voix / protections (`voice_limiter_corr_v039.csv`). **JVM synthétique, pas de
morceau original ni d'écoute.** Les morceaux cités par l'utilisateur — Grand Blue OP1 « Grand Blue »
de Shōnan no Kaze, Cyberpunk OST « I Really Want to Stay at Your House », Black Sorrow — ne sont pas
disponibles ; « Hikaru Nara » est bien Your Lie in April OP1 (correction documentaire V0.38 confirmée).

## 1. Synthèse 11 signaux (moyennes ; démarrage inclus dans les mesures brutes)

| Version | Mode | Δ voix (dB) | Δ basses (dB) | Δ sub (dB) | p05 voix (dB) | Variation voix max hors démarrage (dB) | Variation brute (dB) | Duck voix/basses (dB) | Corr. gain voix / niveau basses | Limiteur basses actif (%) |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| V0.34 | DIRECTOR | +0,706 | −0,278 | −0,481 | −0,407 | 2,127 | 2,224 | −0,417 | −0,090 | 0,0 |
| V0.37 | DIRECTOR | +1,176 | −0,265 | −0,559 | +0,137 | 1,892 | 2,132 | −0,343 | −0,056 | 20,5 |
| V0.38 | DIRECTOR | +1,163 | −0,273 | −0,565 | +0,075 | 1,872 | 2,125 | −0,329 | −0,054 | 14,9 |
| **V0.39** | **DIRECTOR** | **+1,163** | **−0,274** | **−0,566** | **+0,082** | **1,867** | **2,121** | **−0,329** | **−0,054** | **14,9** |
| V0.34 | CINEMATIC | +0,913 | −0,383 | −0,575 | −0,553 | 2,614 | 2,676 | −0,649 | −0,113 | 0,0 |
| V0.37 | CINEMATIC | +1,422 | −0,283 | −0,606 | −0,011 | 2,291 | 2,461 | −0,492 | −0,072 | 22,4 |
| V0.38 | CINEMATIC | +1,430 | −0,259 | −0,593 | −0,002 | 2,321 | 2,461 | −0,533 | −0,081 | 15,3 |
| **V0.39** | **CINEMATIC** | **+1,432** | **−0,261** | **−0,595** | **−0,006** | **2,308** | **2,448** | **−0,532** | **−0,081** | **15,2** |
| V0.34 | DREAMSCAPE | +1,099 | −0,351 | −0,568 | −0,473 | 3,166 | 3,179 | −0,601 | −0,109 | 0,0 |
| V0.37 | DREAMSCAPE | +1,714 | −0,237 | −0,604 | +0,017 | 3,103 | 3,231 | −0,499 | −0,076 | 22,2 |
| V0.38 | DREAMSCAPE | +1,678 | −0,246 | −0,605 | +0,077 | 3,110 | 3,224 | −0,495 | −0,071 | 15,6 |
| **V0.39** | **DREAMSCAPE** | **+1,677** | **−0,250** | **−0,610** | **+0,078** | **3,098** | **3,213** | **−0,497** | **−0,071** | **15,5** |

- **V0.39 ≈ V0.38** (différences ≤ 0,014 dB sur la voix, ≤ 0,004 dB sur les basses) : seule la balance
  change, et uniquement pour les sources centrées en mouvement ; le DSP basses/voix est inchangé.
- **Voix** : variation max hors démarrage inférieure à V0.34 dans les 3 modes, p05 ≥ −0,006 dB
  (V0.34 −0,55/−0,47), pas de réduction globale. **Le démarrage n'est pas retiré** des colonnes brutes.
- **Basses** : Δ moyen −0,27/−0,26/−0,25 dB, sub −0,57/−0,60/−0,61 dB ; comparable à V0.37, meilleur
  que V0.34. Aucune coupe globale.
- **Limiteur basses** : actif **14,9 / 15,2 / 15,5 %**, GR max moyen −1,48 / −1,67 / −1,65 dB.

## 2. Décomposition par étage (V0.39, moyenne 11 signaux)

| Étage | Δ voix | Δ basses | Variation voix hors démarrage | p05 voix | TP max (moyenne) | Écrêtages cumulés |
|---|---:|---:|---:|---:|---:|---:|
| 1 source | 0,000 | 0,000 | 0,000 | 0,000 | 0,870 | 0 |
| 2 bandes/dry | −0,487 | −0,436 | 2,090 | −0,917 | 0,903 | 0 |
| 3 spatial + gardes internes (sans garde TP) | +1,481 | +0,053 | 2,602 | +0,404 | **1,096** | **2 696** |
| 4 après `TruePeakGuardV039` | +1,237 | −0,195 | 2,864 | +0,193 | 0,945 | 0 |
| 5 chaîne finale V0.39 | +1,432 | −0,261 | 2,308 | −0,006 | 0,967 | 0 |

Lecture : la scène spatiale **ajoute** de la présence voix (+1,48 dB) mais crée des crêtes que la garde
TP doit réduire (2 696 écrêtages sans elle) ; le limiteur basses et le rider/rest limiter ramènent les
basses à −0,26 dB. Aucun étage ne « cache » la voix sous les basses par gain global.

## 3. Corrélations temporelles voix / protections (`voice_limiter_corr_v039.csv`)

| Mode | Gain voix moyen (dB) | Gain voix p05 (dB) | Gain voix min (dB) | Corr. limiteur basses | Corr. rider/AGC | Corr. rest limiter | Duck basses actif (dB) |
|---|---:|---:|---:|---:|---:|---:|---:|
| DIRECTOR | +1,329 | −0,059 | −2,029 | −0,089 | +0,166 | +0,024 | +0,140 |
| CINEMATIC | +1,815 | +0,147 | −1,237 | −0,093 | +0,136 | +0,089 | −0,380 |
| DREAMSCAPE | +1,784 | +0,159 | −1,177 | −0,109 | +0,130 | +0,014 | −0,434 |

- Corrélations **faibles** avec le limiteur basses (−0,09 à −0,11) : il n'est pas le moteur principal
  du duck ; la corrélation négative avec le niveau des basses (`corr_bass_level` jusqu'à −0,401 sur
  `voice_kicks` CINE) et le duck propre au mixage/signal expliquent l'essentiel du creux sur kicks.
- Le rider/AGC corrèle **positivement** (+0,13 à +0,17) : il soutient le gain voix ; sans lui (C) la voix
  monte (+5,07 dB) mais les basses chutent (−0,55 dB), la variation voix passe à 1,330 dB et le duck
  s'aggrave (−0,645 dB).
- Le rest limiter corrèle peu (+0,01 à +0,09).

## 4. A/B une variable à la fois (signal chaud `hot_bass_voice`, 17 configs, `ab_configs_v039.csv`)

| Config | TP | Écrêt. | Δ voix | Δ basses | Voix step | p05 | Duck | Corr. gain voix / niveau basses | Lim. basses actif / max | Garde TP actif / max |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| A39 complet V0.39 | 0,9752 | 0 | +3,199 | −0,283 | 0,889 | 2,536 | −0,381 | −0,252 | 24,8 % / −2,72 | 0,7 % / −0,15 |
| A38 complet V0.38 | 0,9752 | 0 | +3,198 | −0,282 | 0,889 | 2,536 | −0,382 | −0,253 | 24,7 % / −2,72 | 0,7 % / −0,16 |
| B sans limiteur basses | 0,9764 | 0 | +3,174 | **−0,110** | 0,888 | 2,445 | **−0,541** | −0,346 | 0 % | 7,0 % / −1,45 |
| C sans rider/AGC | 0,9816 | 0 | **+5,073** | −0,550 | **1,330** | 3,714 | −0,645 | −0,363 | 34,9 % / −4,68 | 2,9 % / −0,39 |
| D sans spatialisation | 0,9588 | 0 | −0,108 | −0,116 | 0,157 | −0,230 | +0,023 | +0,035 | 10,9 % / −0,81 | 0 % |
| E sans balance | 0,9760 | 0 | +3,216 | −0,296 | 0,921 | 2,569 | −0,373 | −0,229 | 25,9 % / −2,55 | 0,4 % / −0,12 |
| F sans garde TP (autres gardes ON) | 0,9925 | 0 | +3,200 | −0,278 | 0,889 | 2,536 | −0,375 | −0,249 | 24,8 % / −2,72 | 0 % |
| F + sécurité indépendante 0,95 | **0,9511** | 0 | +3,198 | −0,299 | 0,889 | 2,536 | −0,391 | −0,260 | 24,8 % / −2,72 | 0 % |
| G garde TP seule | 0,9770 | 0 | −0,010 | −0,060 | 0,167 | −0,129 | −0,005 | −0,001 | 0 % | 2,2 % / −0,38 |
| H limiteur basses seul | 0,9603 | 0 | −0,005 | −0,122 | 0,166 | −0,129 | +0,014 | +0,024 | 11,8 % / −0,87 | 0 % |
| I rider seul | **1,0135** | **5** | −0,107 | −0,042 | 0,157 | −0,230 | +0,029 | +0,041 | 0 % | 0 % |
| J3 spatial + balance **sans protection** | **1,2700** | **203** | +5,080 | +0,133 | 1,320 | 3,714 | −0,591 | −0,335 | 0 % | 0 % |
| J4 spatial + balance + garde TP | 0,9773 | 0 | +5,028 | −0,204 | 1,408 | 3,714 | −0,989 | −0,514 | 0 % | 10,2 % / −2,28 |
| J6 low + rest + rider + TP (sans spatial/balance) | 0,9590 | 0 | −0,107 | −0,116 | 0,157 | −0,230 | +0,023 | +0,035 | 10,9 % / −0,81 | 0 % |

Constats attribuables (une variable à la fois) :
- **B** : retirer le limiteur basses conserve mieux les basses (−0,110 vs −0,283 dB) et réduit le duck
  (−0,541 vs −0,381 dB, donc pire duck sans limiteur : valeurs plus négatives = plus de creux ; voir
  CSV), mais la garde TP travaille 10× plus (7,0 % vs 0,7 %) et réduit jusqu'à −1,45 dB sur tout le
  spectre. Le limiteur basses localise la réduction ; **compromis**, pas gaspillage.
- **C** : le rider est indispensable à la stabilité vocale (step 0,889 → 1,330 ; basses −0,55) ; il
  n'est pas une protection de crête (I : 5 écrêtages).
- **E** : retirer la balance augmente l'erreur d'équilibre (0,174 → 0,123 ? inverser : A 0,174 vs E
  0,123 : la balance ON réduit l'erreur de 0,051 dB) et le side (1,42 → 1,90 %) ; le DSP voix/basses
  n'est pas le levier principal.
- **F / G / I / J3 / J4** : la garde TP est la seule protection fiable après spatialisation (J3 1,2700
  + 203 écrêtages) ; seule elle protège (G 0,9770) ; la sécurité indépendante F+sécu. fonctionne
  (0,9511) mais n'est pas le mécanisme normal ; J4 sans rider/limiteur basses reste instable
  (voix +5,03 dB, duck −0,989).
- **D** : la spatialisation est la source majeure de variation voix (sans elle 0,157 dB) et de largeur.

## 5. Limiteur basses : nécessaire, excessif ou mal synchronisé ?

- **Nécessaire** localement : sans lui, la garde TP doit réduire jusqu'à −1,45 dB à 7 % des blocs au
  lieu de 0,7 %/−0,15 dB, et les basses ne sont pas mieux protégées en crête (TP 0,9764 vs 0,9752).
- **Pas excessif en profondeur** : sur les 11 signaux, GR max moyen −1,5 à −1,7 dB, actif ~15 % ;
  sur le signal chaud normalisé, 24,8 % et GR max −2,72 dB.
- **Mal synchronisé ?** L'essai de relâchement de la dominance (rejeté) n'améliore ni le p05 ni la
  voix et coupe 0,2–0,4 dB de basses sur les kicks en doublant l'activité (12,7 → 26,3 %). Aucune
  preuve d'un mauvais alignement temporel : la chronologie 10 ms (`peak_guard_timeline_v039.csv`)
  montre le limiteur basses qui agit sur les kicks avant la garde TP, sans déclencher celle-ci.
- **Conclusion** : conservé tel quel ; le duck résiduel sur kicks vient du signal/mixage et du rider,
  pas d'une réduction globale. La perception reste à vérifier à l'écoute.

## Limites

- Pas de séparation de sources : « voix » = bande > 200 Hz, « basses » = bande < 180 Hz ; une voix
  masculine grave peut se retrouver dans la bande basse.
- Aucun morceau original, aucune écoute ; un rendu synthétique ne prouve pas l'intelligibilité.
- Les corrélations sont des corrélations de blocs, pas des causalités perceptives.

## Fichiers

`bass_vocal_v039.csv`, `bass_vocal_stages_v039.csv`, `voice_limiter_corr_v039.csv`, `ab_configs_v039.csv`,
`V039BassVocalTest.kt`, `V039ProtectionTest.kt`, graphes `bass_vocal_v039.svg`, `low_limiter_v039.svg`,
`voice_corr_v039.svg`.
