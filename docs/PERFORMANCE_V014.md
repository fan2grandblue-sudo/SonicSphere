# PERFORMANCES (V0.14)

## Mesures JVM (PC, pas appareil)

- Tests unitaires : 431 tests, 0 échec (51 suites + V014SmartStabilityTest 2).
- Correctif SMART Immersive : aucun fondu vers zéro lors d'un ajout/retrait de couche ; pas max échantillon < 0,06 FS lors de 300 blocs de bascules (~3,2 s).
- Télémetrie engine ajoutée : `planSwaps`, `swapFades`, `limiterResets`, `maxBlockNanos`.

## Mesures non réalisées (appareil requis)

Underruns AudioTrack, latence, CPU, RAM, énergie, température, stabilité prolongée. Aucune valeur inventée.

## Protocole Pixel 6a Android 16

Voir SMART_STABILITY_V014.md §Protocole appareil. Relever `maxBlockNanos`, `avgBlockNanos`, `swapFades`, `limiterResets`, underruns AudioTrack et charge CPU.
