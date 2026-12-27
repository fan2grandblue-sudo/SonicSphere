# Latence des visualisations — v0.7.3-alpha01

## État réel

Aucune correction de la latence des particules n'a été implémentée dans cette version. Le sujet a été audité mais n'a pas pu être isolé sans appareil : la chaîne n'a pas été modifiée et aucune mesure réelle n'a été effectuée.

## Chaîne existante (rappel)

1. `EngineCore` analyse le bloc traité (FFT), normalise et publie `spectrumA/B` avec `spectrumSeq` (48 bandes).
2. `PlasmaScreen` lit les données via le pont et met à jour la WebView ; fréquence dépendante du cycle de rendu et du mode d'économie d'énergie (hub à 5 Hz en mode énergie).
3. `bridge.js` transmet au canvas ; les six styles appliquent leurs propres lissages.

## Hypothèses à vérifier sur appareil (non confirmées)

| Étage | Ce qu'il faut mesurer | Méthode |
|---|---|---|
| PCM → analyse | taille de bloc FFT, hop, âge de la dernière trame | horodater `spectrumSeq` et les trames |
| Analyse → bridge | intervalle entre publications et lectures réelles | journaliser les timestamps côté `PlasmaScreen` |
| Bridge → canvas | temps de traitement JS et images par seconde | `performance.now()` dans `bridge.js` |
| Lissage | constante de temps des particules | comparer attaque d'un kick et réponse visuelle |
| Thread principal | contention UI/WebView | traces Perfetto/Systrace |

## Pistes (non implémentées)

- Réduire la taille de bloc d'analyse et publier à chaque hop plutôt qu'au cycle de trame.
- Supprimer tout lissage supplémentaire sur l'attaque des basses et conserver un lissage lent séparé.
- Vérifier que le mode « écran non visible » coupe bien analyse et rendu (optimisation V0.7.2 préservée).

## Validation

NON VÉRIFIÉE. Aucune conclusion de performance ne doit être tirée de cette version.
