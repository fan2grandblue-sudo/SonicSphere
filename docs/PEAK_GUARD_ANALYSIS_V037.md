# Analyse Peak Guard V0.37

Fichiers : `docs/measurements/v037/peak_guard_ab_v037.csv`, `peak_guard_timeline_v037.csv`,
`wav/pg_original.wav`, `pg_A.wav` … `pg_E.wav`, graphiques `charts/peak_guard_timeline_v037.svg`
et `charts/peak_guard_ab_v037.svg`.

## 1. Question initiale

TruePeakGuardV036 était-il la cause du ducking de la voix et de la perte de basses ?
Le banc isole 5 configurations sur le même signal représentatif (voix + basses, 48 kHz) :

| Config | Contenu |
|---|---|
| A | original, aucun traitement, aucune garde |
| B | TruePeakGuardV037 seul sur l'original |
| C | étage spatial V0.36 sans garde (tap pré-garde) |
| D | chaîne V0.36 complète (TruePeakGuardV036 pleine bande) |
| E | chaîne V0.37 complète (limiteur basses look-ahead + garde finale) |

## 2. Résultats mesurés (JVM desktop, signal synthétique)

| Config | Δ voix | Variation voix | Δ basses | TP estimé | Pic max | Garde max | Garde actif | Déclenchements | Corr. basses/gain | Limiteur basses actif | Limiteur max |
|---|---|---|---|---|---|---|---|---|---|---|---|
| A original | réf. | 0,000 | 0,000 | 0,9953 | 0,9950 | 0 | 0,0 % | 0 | — | 0 % | 0 |
| B garde seule | −0,066 | 0,123 | −0,015 | 0,9504 | 0,9501 | −0,401 dB | 1,1 % | 21 | 0,220 | 0 % | 0 |
| C spatial sans garde | — | 3,381 | +3,049 | >1 (crête non protégée) | 1,1090 | — | — | — | — | — | — |
| D V0.36 complète | +3,356 | 0,863 | −0,033 | 0,9512 | 0,9508 | **−1,334 dB** | **4,7 %** | **111** | 0,392 | 0 % | 0 |
| E V0.37 complète | +3,376 | 0,864 | −0,102 | **0,9751** | 0,9743 | **−0,101 dB** | **0,1 %** | **0** | 0,091 | **15,8 %** | **−1,807 dB** |

Lecture :
- En C, sans garde, la crête dépasse 1,0 (pic 1,109) : une protection reste indispensable.
- En D, la garde pleine bande réduit jusqu'à −1,334 dB et reste active 4,7 % du temps avec 111
  déclenchements : elle réagit aux crêtes de basses et abaisse la voix avec elles.
- En E, le limiteur basses traite les crêtes de basses en amont (−1,807 dB max, 15,8 % actif) et
  la garde finale n'intervient presque plus (0,1 %, −0,101 dB) tout en gardant la crête vraie à
  0,9751 < 1,0.

## 3. Distorsion et basses soutenues

- Test de distorsion 1 kHz : THD V0.36 = V0.37 = **−70,94 dB** (aucune dégradation).
- Basses soutenues : Δ basses **+0,018 dB**, limiteur basses actif **0 %** (aucun pompage sur
  les basses tenues).

## 4. Chronologie (`peak_guard_timeline_v037.csv`)

Résolution 10 ms sur 6 s : énergie basses, énergie voix, gain limiteur basses, gain garde V0.36/V0.37,
déclenchements. Le graphique `peak_guard_timeline_v037.svg` montre les déclenchements V0.36 (21)
concentrés sur les attaques de basses, alors que la garde V0.37 reste quasi inactive et que le
limiteur basses agit sur ces mêmes attaques.

## 5. Décision et limites

- Plafond de l'étage V0.37 porté de 0,950 à **0,975**, sous le limiteur final du moteur (0,97).
  C'est ce changement de plafond, avec le limiteur basses, qui explique la chute de sollicitation
  de la garde en E : il est documenté explicitement, sans le masquer.
- Marge sous 1,0 réduite : TP max mesuré 0,9751 sur ce banc et **0,9803** sur le banc A/B
  (contre 0,9512 en V0.36). Aucun hard clip mesuré ; le limiteur moteur reste à 0,97 en écrêtage
  d'échantillon (GR max 0,035 dB en A/B).
- Le compromis basses est légèrement plus marqué en E (Δ basses −0,102 dB contre −0,033 dB en D)
  sur ce signal, mais la voix n'est plus duckée par la garde (variation voix 0,864 contre 0,863).
- Banc synthétique uniquement ; aucune écoute réelle.
