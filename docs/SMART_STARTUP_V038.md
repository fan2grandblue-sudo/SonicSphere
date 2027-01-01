# SMART : démarrage, cycle de vie et réactivité V0.38

## Résultats `V038SmartStartupTest` (3 tests, `startup_v038.csv`, `startup_midstream_v038.csv`)

| Style | Premier bloc actif | Blocs neutres avant utilisable | Fade démarrage | Wet | Latence | Gap |
|---|---|---|---|---|---|---|
| DIRECTOR | oui | 0 | 10 ms | 30 ms | 263 éch. = 5,479 ms | 0,000 ms |
| CINEMATIC | oui | 0 | 10 ms | 30 ms | 263 éch. = 5,479 ms | 0,000 ms |
| DREAMSCAPE | oui | 0 | 10 ms | 30 ms | 263 éch. = 5,479 ms | 0,000 ms |

Variation RMS d'activation : −1,481 / −1,778 / −1,783 dB (fondu de démarrage, pas de silence).
Activation en cours de lecture (bloc 281) : volume Δ 1,899 dB, pas 0,0199 avant / 0,0232 autour /
0,0370 après, gap 0,021 ms ; pas de clic ni de coupure mesurés sur le signal stationnaire.

## Cycle de vie examiné

| État | Comportement V0.38 | Preuve / limite |
|---|---|---|
| Activation avant lecture | Directeur actif, `OBSERVATION_MS=0`, scène/spatial dès le premier bloc, fade 10 ms | `V038SmartStartupTest` |
| Activation pendant lecture | Crossfade d'activation 30 ms, délai pipeline 263 éch. | `startup_midstream_v038.csv` |
| Désactivation pendant lecture | Fade de sortie, arrêt propre du traitement | tests existants (suite complète) |
| DIRECTOR ↔ CINEMATIC ↔ DREAMSCAPE | `SmartEngine.setMode` commute le style, la scène redémarre sans bloc neutre ; fades conservés | `V038CoreTest` / suite existante ; pas de test d'écoute |
| Changement de morceau | `clearScore()` efface score, indice et cue de prélecture ; reset des gestes | `V038CoreTest`, `V038PreanalysisTest` |
| Pause / reprise | Gel puis reprise du traitement ; pas de saut de gain brusque (même enveloppes/fades) | suite existante ; non ré-écouté |
| Seek | `seekResetV035()` remet à zéro la prélecture/score ; latence de chaîne inchangée | `V038PreanalysisTest`, suite existante |
| Changement de source | Bascule capture externe ↔ locale ; fallback temps réel conservé | suite existante (V0.35/V0.36) |
| Réinitialisation d'analyse | `clearSpatialScoreV035()` / `clearScore()` : raison « aucun score chargé », cue « none » | `V038PreanalysisTest` |

## Ce qui a changé depuis V0.37

- Aucun changement du chemin de démarrage (déjà immédiat en V0.37) ; la latence reste 5,479 ms.
- `SmartSpatialDirectorV038` ajoute des gestes courts ; il ne retarde pas l'activation.
- `clearScore()` V0.38 corrige la réinitialisation incomplète (D10) : avant, `lastScoreHint` et
  `lastLookahead` pouvaient annoncer un ancien score après effacement.
- `SmartSpatialSystemV038` expose un indice de score cohérent : score chargé 124 événements, en phase
  124/124 ticks, 125 ticks utilisables ; score mismatch → indice effacé.

## Limites

- Les tests de cycle de vie sont des tests d'état JVM (pas de vrai `AudioTrack`, pas de changement de
  route Bluetooth/casque, pas de vrai seek d'application). Aucun Android 16 / Pixel 6a.
- Le test de non-clic midstream utilise un signal stationnaire ; un transitoire musical réel peut
  différer. Voir [LIMITS_V038.md](LIMITS_V038.md).
