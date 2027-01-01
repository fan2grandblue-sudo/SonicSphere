# Mouvements et gestes spatiaux V0.37

## 1. Objectif

Retrouver des mouvements ponctuels perceptibles (trajectoires, gestes, alternances) sans
réintroduire d'instabilité de voix ni de recul des basses.

## 2. Leviers V0.37

- **Directeur `SmartSpatialDirectorV037`** : même moteur d'analyse V0.35, mais
  `OBSERVATION_MS = 0` et scène de démarrage active immédiate (`startupDirective`) au lieu d'une
  attente de 700 ms + plancher 0,65 + neutre.
- **Amplitude des gestes** `gScale` : 0,78 (DIRECTOR), 1,26 (CINEMATIC), 1,12 (DREAMSCAPE)
  contre 0,60 / 1,12 / 0,98 dans le commentaire d'origine V0.35 (valeurs V0.37 mesurées dans le code).
- **Scènes de base plus ouvertes** : `baseOrbit` 0,675 / 0,96 / 0,90 ; `baseSide` 4,1 / 8,6 / 8,10 dB ;
  `baseAirMix` 0,10 / 0,32 / 0,24.
- **Mouvement voix** : réduction maximale ramenée à 30 % (`VOICE_MOTION_MAX_REDUCTION = 0.30`),
  panoramique voix 40 ms, ITD voix 0.
- **Étage** : `effDist` couplé à l'azimut à 0,22 (au lieu de 0,35) pour que la distance n'annule
  pas les excursions latérales.

## 3. Résultats mesurés (16 items × 3 modes)

| Indicateur | V0.34 | V0.35 | V0.36 | **V0.37** |
|---|---|---|---|---|
| Gestes distincts DIR / CINE / DREAM | 4,06 / 6,69 / 5,56 | 4,06 / 7,50 / 5,63 | 4,06 / 7,50 / 5,63 | **4,06 / 7,50 / 5,63** |
| Nombre de gestes DIR / CINE / DREAM | 5,38 / 8,19 / 6,69 | 5,38 / 9,25 / 7,06 | 5,38 / 9,25 / 7,06 | **5,38 / 9,31 / 7,06** |
| Durée moyenne geste DIR / CINE / DREAM (s) | 1,65 / 1,03 / 1,27 | 1,65 / 0,91 / 1,19 | 1,65 / 0,91 / 1,19 | **1,65 / 0,90 / 1,19** |
| Excursion panoramique DIR / CINE / DREAM (dB) | 6,68 / 8,01 / 7,77 | 6,88 / 7,96 / 7,64 | 6,27 / 7,83 / 7,30 | **6,82 / 8,28 / 7,82** |
| Azimut |abs| DIR / CINE / DREAM | 0,204 / 0,444 / 0,454 | 0,211 / 0,431 / 0,432 | 0,211 / 0,431 / 0,432 | **0,240 / 0,441 / 0,439** |
| Vitesse panoramique (dB/s) CINE | 50,49 | 50,07 | 49,99 | **50,00** |

- Les gestes CINEMATIC sont plus nombreux (9,31 contre 5,38 DIRECTOR) et plus amples,
  DREAMSCAPE garde des gestes plus longs (1,19 s contre 0,90 s CINE).
- L'excursion panoramique A/B remonte au-dessus de V0.35 en CINEMATIC (+0,32 dB) et DREAMSCAPE
  (+0,18 dB) ; DIRECTOR reste à −0,05 dB de V0.35.
- Le mouvement stéréo du banc équilibre est conservé : 34,28 / 36,06 / 33,91 dB (V0.36 :
  33,83 / 35,06 / 34,01 dB).

## 4. Contrepartie stabilité voix

La voix reste stable (variation max hors démarrage A/B : 1,95 / 3,03 / 3,26 dB en V0.37 contre
1,97 / 2,85 / 3,20 en V0.36 et 2,23 / 3,07 / 3,40 en V0.34) : CINEMATIC est 0,18 dB au-dessus de
V0.36, DREAMSCAPE 0,07 dB au-dessus, mais les deux restent sous V0.34. C'est le prix de gestes
plus amples avec voix présente.

## 5. Limites

- Les gestes ne sont pas écoutés ; seules les métriques (nombre, durée, excursion, azimut) sont
  mesurées sur signaux synthétiques.
- La durée de geste CINEMATIC (0,90 s) est proche du plancher de 0,85 s ; sur un morceau réel très
  chargé, le cooldown de 1,4 s peut espacer davantage les gestes.
