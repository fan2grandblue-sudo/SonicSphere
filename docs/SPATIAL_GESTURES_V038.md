# Gestes spatiaux et intelligence musicale V0.38

## Directeur (`SmartSpatialDirectorV037/V038`)

Le directeur combine les indices existants (énergie, événements rythmiques `ACCENT`, sections, confiance)
et les gestes de la bibliothèque V0.35/V0.37 (panoramiques gauche→droite / droite→gauche, alternances,
orbites, spirales, profondeur, convergence, dispersion, HOLD). V0.38 ajoute :

| Mécanisme | Condition | Durée | Modes |
|---|---|---|---|
| Geste ponctuel ACCENT | `event=ACCENT`, `confidence ≥ 0,40`, nouveau `eventSerial`, cooldown 1,3 s | DIRECTOR 700–950 ms ; CINEMATIC 600–850 ms (DREAM 650–950 ms, désactivé) | DIRECTOR, CINEMATIC |
| Amplitude d'accent | échelle ×0,85 (`accentUntilMs`, corrigé après second audit : appliquée pendant toute la durée du geste) | pendant le geste | DIRECTOR, CINEMATIC |
| Respiration HOLD | après ≥ 2 gestes de fond hors HOLD, `gestureKind != HOLD` | DIRECTOR 1 100–1 800 ms ; CINEMATIC 650–1 150 ms | DIRECTOR, CINEMATIC uniquement |
| DREAMSCAPE | vocabulaire organique V0.37 conservé (HOLD V0.37 inclus) | — | DREAMSCAPE |

**Décision D7** : les accents et la respiration ont d'abord été activés aussi en DREAMSCAPE. La mesure a
montré une erreur statique d'équilibre 1,456 dB (> 1,234 + 0,20) et une voix hors démarrage +0,080 dB
contre V0.37. Ils sont donc désactivés en DREAMSCAPE ; après correction : erreur 1,372 dB, voix +0,014 dB.

## Effet mesuré (banc A/B 16 items, `ab_summary_v038.csv`)

| Mode | Gestes V0.37 → V0.38 | Trajectoires V0.37 → V0.38 | Durée moy. V0.37 → V0.38 (s) | Pan V0.37 → V0.38 (dB) | `|az|` V0.37 → V0.38 |
|---|---|---|---|---|---|
| DIRECTOR | 5,38 → **6,19** | 3,38 → **4,19** | 1,65 → **1,41** | 6,82 → **7,13** | 0,240 → 0,224 |
| CINEMATIC | 9,31 → **9,94** | 6,50 → **6,94** | 0,90 → **0,84** | 8,28 → 8,22 | 0,441 → 0,382 |
| DREAMSCAPE | 7,06 → **7,13** | 4,63 → **5,19** | 1,19 → **1,10** | 7,82 → **7,95** | 0,439 → 0,397 |

La baisse de `|az|` moyen et de la vitesse CINEMATIC (68,35 vs 70,09 dB/s) vient des pauses de
respiration : moins de temps en mouvement permanent, plus de gestes courts. C'est un choix documenté,
pas une progression artificielle ; l'excursion panoramique reste ≥ V0.37 (sauf CINEMATIC −0,06 dB).

## Intelligence musicale

- Les événements et indices proviennent de l'analyse existante (`SmartSpatialSystemV038`, `MusicIntelligence`).
  Aucun nouveau classifieur ni modèle n'est ajouté ; une prédiction incertaine reste incertaine (seuil de
  confiance 0,40 pour les accents, pas de déclenchement aléatoire).
- La préanalyse V0.35 alimente le système via `SpatialScoreCacheV035` ; voir [PREANALYSIS_V038.md](PREANALYSIS_V038.md).
  Le score chargé est vérifié en phase avec les ticks (124/124) et `clearScore()` efface score et indices.
- Limite : aucune compréhension sémantique réelle (paroles, émotion, famille d'instrument précise) ;
  les indices sont heuristiques et les tests le disent.

## Fichiers

- `SmartSpatialDirectorV038.kt`, `SpatialEngineV038.kt`, `V038SpatialTest.kt`, `V038AbComparisonTest.kt`.
- `docs/measurements/v038/spatial_v038.csv`, `ab_summary_v038.csv`, WAV et graphiques.
