# STABILITÉ SMART IMMERSIVE (V0.14)

## Correctif

Voir AUDIT_V014.md. Résumé : le fondu vers zéro et le reset du limiteur ne sont plus déclenchés par l'ajout/retrait d'effets ; les mixes sont lissés par rampe d'échantillons ; l'état des effets est conservé.

## Mesures JVM comparaison avant/après

Mesures reproductibles par tests unitaires JVM (pas des mesures appareil).

| Cas | Avant (v0.13) | Après (v0.14) |
|---|---|---|
| Changement de plan 360 → 8D+widener, pas max échantillon | 0,07 FS (fondu à zéro) | 0,01 FS (rampe continue) |
| Changement de plan 8D → 8D+EQ boost, pas max | 0,03 FS | 0,03 FS |
| Changement de plan 8D → bypass, pas max | 0,01 FS | 0,01 FS |
| Bascule de couches SMART Immersive (300 blocs, changement toutes ~43 ms) | fondu vers zéro + reset limiteur par bascule | `swapFades = 0`, `limiterResets = 0`, aucun bloc silencieux |
| Pass max échantillon pendant bascules | — | < 0,06 FS |

Tests : `V014SmartStabilityTest` (2 tests) et `V051RegressionTest.processingPathChangesAreFadedOnASmoothSignal`.

## Protocole appareil (à exécuter sur Pixel 6a Android 16)

1. Lecture locale sans SMART (référence).
2. SMART Balanced.
3. SMART Immersive, session prolongée (> 10 min), changements musicaux importants.
4. Passages répétés de modes, activation/désactivation d'effets.
5. Mesurer : underruns, durée max/moyenne DSP (`avgBlockNanos`, `lastBlockNanos`, `maxBlockNanos`), CPU, mémoire, nombre de plans appliqués, `swapFades`, `limiterResets`, interruptions.
6. Enregistrement de référence et analyse des discontinuités/pics/silences.

Critère : aucune coupure ni grésillement audible pendant la session.

## Statut

Correction implémentée et testée en JVM. **Non validée sur appareil** : aucun Pixel 6a disponible. Aucun résultat physique n'est inventé.
