# Performance et ressources V0.38 (JVM desktop uniquement)

**Avertissement** : ces chiffres proviennent d'une VM partagée OpenJDK 17 (48 kHz, blocs 256), pas d'un
Pixel 6a ni d'Android 16. Le tas JVM n'est pas le RSS Android. Aucune mesure ART/GPU/chauffe.

## Débit (`performance_v038.csv`, 16 items × 132 s audio par version/mode)

| Version | DIRECTOR (× temps réel) | CINEMATIC | DREAMSCAPE | Pire item |
|---|---|---|---|---|
| V0.34 | 31,5 | 33,2 | 35,8 | 14,4 / 21,0 / 23,1 |
| V0.35 | 13,0 | 12,7 | 12,9 | 11,9 / 11,8 / 12,0 |
| V0.36 | 33,4 | 33,1 | 36,5 | 23,7 / 21,2 / 25,3 |
| V0.37 | 32,8 | 31,2 | 33,7 | 18,5 / 21,2 / 24,5 |
| **V0.38** | **20,1** | **19,9** | **20,1** | **14,9 / 17,3 / 15,7** |

Rapport V0.38/V0.37 : débit 0,612× / 0,638× / 0,596× ; temps thread CPU (`ab_summary`/journal) 0,613× / 0,637× / 0,594× (moyenne 0,615×). **La V0.38 est mesurée ~38 % plus lente que la V0.37 sur ce passage**, tout en restant
19,9–20,1× temps réel (pire item 14,9×). Cause exacte non isolée : surcoût du directeur V0.38
(accents/respiration, états supplémentaires), du servo plus rapide, et/ou seuil de compilation JIT de
`MusicSpatialStageV038` ; aucune preuve de laquelle domine. Aucune optimisation n'a été ajoutée pour
masquer ce chiffre, et aucune conclusion mobile n'en est tirée.

## Mémoire (`memory_v038.csv`)

- Tas JVM : 51,9 → 52,2 Mo sur 240 rendus (+0,3 Mo), mesure de tas et non de RSS. Pas de fuite
  détectée sur ce banc ; pas de mesure longue durée Android.
- Latence de chaîne : 263 échantillons = 5,479 ms (inchangée).
- Thread audio : code DSP sans allocation, sans verrou, sans I/O (revue de code ; pas de profileur
  d'allocations Android).

## Coûts par composant

| Composant | Coût / statut V0.38 |
|---|---|
| TruePeakGuardV038 | File monotone O(1), convolution sautée sous borne sûre ; même DSP que V0.37 |
| Limiteur basses | Look-ahead 64 avant recombinaison ; enveloppe 1/50 ms |
| StereoBalanceV038 | τ plus courts (0,80/0,25 s), calcul par bloc ; négligeable devant le DSP |
| SpatialEngineV038 / MusicSpatialStageV038 | Boucles extraites (correctif V0.36 conservé) ; directeur enrichi |
| Prélecture / préanalyse | JVM : 22–347 ms pour 3,7–30 s d'audio (`preanalysis_v038.csv`) ; non exécuté sur Android |
| Analyse musicale | Heuristique existante, pas de nouveau modèle |

## Limites

- La régression de débit JVM V0.38 vs V0.37 est réelle sur ce passage et non expliquée par une mesure
  fine ; elle doit être réévaluée sur appareil ou avec un profileur JVM dédié.
- Aucune mesure de surchauffe, de batterie, de latence AudioTrack réelle ni de RSS Android.
