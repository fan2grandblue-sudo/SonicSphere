# Protection des crêtes, true peak et distorsion V0.38

## Chaîne de protection

1. **Limiteur basses** : look-ahead 64 éch. avant recombinaison, plafond somme 0,94, porte de crête 2,00,
   plancher 0,50, attaque 1 ms, relâchement 50 ms ; agit canal par canal localement.
2. **Rest limiter** : look-ahead 64 éch., au-dessus du plancher de sécurité.
3. **TruePeakGuardV038** : estimateur 4× 12 taps, 3 phases inter-échantillons, look-ahead 128 + 7 =
   135 éch., attaque 0,6 ms, relâchement 15 ms, plancher 0,50, plafond d'étage 0,975 sous le limiteur
   moteur 0,97. **Nouveauté V0.38** : compteur « actif » seulement si réduction ≥ 0,05 dB
   (`ACTIVE_REDUCTION_DB`), l'ancien seuil 0,999 est conservé dans `tp_guard_touched_pct`.
4. **Limiteur final moteur** look-ahead 64 + sécurité de sortie.

Un true peak estimé < 1,0 n'est pas une garantie universelle : l'estimateur est une fenêtre de 12 taps
à 4×, pas un suréchantillonnage infini ; les mesures restent sous 0,9803 en A/B et 0,9802 sur le banc.

## Comparaison complète V0.34 → V0.38 (`ab_summary_v038.csv`, 16 items)

| Version | True peak max (A/B) | Voix hors démarrage DIR/CINE/DREAM (dB) | Basses Δ DIR/CINE/DREAM (dB) | Garde TP active (%) | Touchée (%) | Limiteur basses actif (%) |
|---|---|---|---|---|---|---|
| V0.34 | 1,0532 | 2,231 / 3,065 / 3,396 | −0,216 / −0,214 / −0,216 | 0 | 0 | 0 |
| V0.35 | — (voir V0.35) | 2,180 / 3,028 / 3,314 | −0,209 / −0,190 / −0,181 | ~37–41 (ancienne métrique) | — | 0 |
| V0.36 | 0,9693 | 1,966 / 2,853 / 3,198 | −0,064 / −0,021 / −0,014 | 18,0 / 18,8 / 18,4 | — | 0 |
| V0.37 | 0,9803 | 1,949 / 3,030 / 3,264 | −0,130 / −0,078 / −0,053 | 16,3 / 17,5 / 17,3 | non mesuré (0) | 18,5 / 21,0 / 20,4 |
| **V0.38** | **0,9802** | **1,983 / 3,046 / 3,278** | **−0,128 / −0,052 / −0,041** | **15,1 / 16,2 / 15,9** | **16,3 / 17,6 / 17,3** | **12,9 / 13,9 / 13,6** |

La colonne V0.37 « active » utilisait l'ancien seuil 0,999 ; en appliquant le seuil honnête 0,05 dB aux
mêmes blocs, V0.37 est proche de V0.38. La baisse réelle de sollicitation vient surtout du limiteur
basses (−5,6 à −7,1 points) et de la chaîne ; voir [AUDIT_V038.md](AUDIT_V038.md) D3/D4.

## Banc Peak Guard V0.38 (`peak_guard_ab_v038.csv`, `V038PeakGuardTest`, 2 tests)

Signal de test : mix chaud normalisé à 1,04 en crête (A = référence non traitée, true peak 1,0445, 6
échantillons écrêtés).

| Config | Description | TP estimé | Crête | Hard clip | Δ voix | Δ basses | Voix step | Lim. basses actif / max | Garde TP actif / touché / max | Side % | Err. balance |
|---|---|---|---|---|---|---|---|---|---|---|---|
| A | original | 1,0445 | 1,0400 | 6 | 0,000 | 0,000 | 0,000 | 0 / 0 | 0 / 0,1 / 0 | 0,14 | 0,000 |
| B | sans protection finale ni sécurité | 0,9933 | 0,9933 | 0 | +3,200 | −0,278 | 0,889 | 24,7 / −2,72 | 0 / 0 / 0 | 1,41 | 0,175 |
| Bs | B + sécurité indépendante 0,95 | 0,9511 | 0,9500 | 0 | +3,198 | −0,298 | 0,889 | 24,7 / −2,72 | 0 / 0 / 0 | 1,41 | 0,175 |
| C | sans limiteur basses | 0,9764 | 0,9764 | 0 | +3,173 | −0,110 | 0,887 | 0 / 0 | 7,0 / 10,7 / −1,46 | 1,37 | 0,170 |
| D | sans rider/AGC | 0,9817 | 0,9817 | 0 | +5,073 | −0,549 | 1,330 | 34,9 / −4,68 | 2,9 / 5,8 / −0,39 | 1,82 | 0,228 |
| E | sans spatialisation | 0,9588 | 0,9588 | 0 | −0,108 | −0,116 | 0,157 | 10,9 / −0,81 | 0 / 0 / 0 | 0,14 | 0,002 |
| F | spatial sans balance | 0,9760 | 0,9760 | 0 | +3,216 | −0,296 | 0,921 | 25,9 / −2,55 | 0,4 / 0,9 / −0,12 | 1,90 | 0,123 |
| G | limiteur basses seul | 0,9603 | 0,9603 | 0 | −0,005 | −0,122 | 0,166 | 11,8 / −0,87 | 0 / 0 / 0 | 0,14 | 0,004 |
| G | rest limiter seul | 1,0185 | 1,0185 | 6 | −0,005 | −0,039 | 0,167 | 0 / 0 | 0 / 0 / 0 | 0,14 | 0,000 |
| G | rider seul | 1,0135 | 1,0135 | 5 | −0,107 | −0,042 | 0,157 | 0 / 0 | 0 / 0 / 0 | 0,14 | 0,002 |
| G | balance seule | 1,0186 | 1,0186 | 6 | −0,005 | −0,039 | 0,167 | 0 / 0 | 0 / 0 / 0 | 0,14 | 0,001 |
| G | garde TP seule | 0,9770 | 0,9754 | 0 | −0,010 | −0,060 | 0,167 | 0 / 0 | 2,2 / 4,1 / −0,38 | 0,14 | 0,001 |
| G | spatialisation seule | 1,2689 | 1,2689 | 205 | +5,088 | +0,130 | 1,354 | 0 / 0 | 0 / 0 / 0 | 2,32 | 0,151 |
| G | bass tamer seul | 1,0185 | 1,0185 | 6 | −0,005 | −0,039 | 0,167 | 0 / 0 | 0 / 0 / 0 | 0,14 | 0,000 |
| H | spatial + garde TP | 0,9802 | 0,9802 | 0 | +5,036 | −0,205 | 1,450 | 0 / 0 | 10,3 / 15,0 / −2,27 | 2,37 | 0,159 |
| H | scène complète sans TP | 0,9933 | 0,9933 | 0 | +3,200 | −0,278 | 0,889 | 24,7 / −2,72 | 0 / 0 / 0 | 1,41 | 0,175 |
| H | scène complète V0.38 | 0,9752 | 0,9752 | 0 | +3,198 | −0,282 | 0,889 | 24,7 / −2,72 | 0,7 / 1,5 / −0,16 | 1,41 | 0,175 |
| H | chaîne V0.37 | 0,9752 | 0,9698 | 0 | +3,744 | −0,395 | 1,353 | 0 / 0 | 0 / 0,1 / 0 | 5,73 | 0,673 |
| H | chaîne V0.38 | 0,9770 | 0,9698 | 0 | +3,720 | −0,387 | 1,425 | 0 / 0 | 0 / 0,1 / 0 | 5,07 | 0,725 |

Constats :

- **La spatialisation seule** dépasse 1,27 de true peak avec 205 échantillons écrêtés : sans protection
  finale, la sortie est dangereuse. La garde TP seule suffit à ramener le pic sous 0,98 sans clipper.
- **Le limiteur basses** réduit localement (11,8 % actif, max −0,87 dB) et évite que la garde TP et le
  rest limiter ne travaillent à sa place ; sans lui, la garde TP s'active à 7 % et réduit jusqu'à −1,46 dB
  (vs 0 % / 0 dB avec). Il n'est donc pas décoratif.
- **Le rider/AGC** est le plus gros consommateur de marge locale (sans lui : voix +5,07 dB, basses −0,55,
  limiteur basses 34,9 %, GR max −4,68 dB) : il reste nécessaire pour la stabilité.
- **Sans protection finale** (B) : true peak 0,9933 mais 0 clip sur ce signal ; la sécurité indépendante
  (Bs) ramène à 0,9511. Sur d'autres signaux, B n'est pas sûr (G spatial seul 1,2689).
- **Chaîne complète H V0.38 vs V0.37** : voix +3,720 vs +3,744 ; basses −0,387 vs −0,395 ; stable 1,425
  vs 1,353 (+0,072, tolérance +0,10 documentée) ; side 5,07 vs 5,73 ; balance 0,725 vs 0,673.

**Distorsion** : mesure THD du banc Peak Guard : V0.37 −70,94 dB, V0.38 −70,94 dB (aucune détérioration) ;
basses soutenues Δ 0,018 dB, limiteur basses actif 0,0 %, TP 0,8032. L'IMD n'a pas été mesurée séparément
dans ce banc (limite).

## Fichiers

- `docs/measurements/v038/peak_guard_ab_v038.csv`, `peak_guard_timeline_v038.csv`, WAV `pg_*`.
- `V038PeakGuardTest.kt` (2 tests), graphique `protection_v038.svg`.
