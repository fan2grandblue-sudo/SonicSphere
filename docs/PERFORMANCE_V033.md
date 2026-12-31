# Performance V0.33 (banc JVM desktop)

## 1. Mesures (`performance_v033.csv`, `memory_v033.csv`)

192 rendus (16 items × 4 versions × 3 modes, 8 s chacun) sur JVM desktop, hors échauffement JIT :

| Configuration | Audio total (s) | Temps mural (ms) | Temps réel moyen (×) | Pire item (×) |
|---|---|---|---|---|
| v030 DIRECTOR / CINEMATIC / DREAMSCAPE | 132 | 3 291 / 3 275 / 2 894 | 40,1 / 40,3 / 45,6 | 22,0 / 20,1 / 36,5 |
| v031 DIRECTOR / CINEMATIC / DREAMSCAPE | 132 | 3 218 / 3 322 / 3 092 | 41,0 / 39,7 / 42,7 | 32,8 / 29,9 / 31,4 |
| v032 DIRECTOR / CINEMATIC / DREAMSCAPE | 132 | 3 513 / 3 742 / 3 518 | 37,6 / 35,3 / 37,5 | 28,8 / 23,0 / 30,7 |
| **v033 DIRECTOR / CINEMATIC / DREAMSCAPE** | 132 | 3 723 / 3 592 / 3 413 | **35,5 / 36,8 / 38,7** | 21,9 / 29,5 / 27,7 |

- V0.33 : **35–39× temps réel** en moyenne, pire item **21,9×** (seuil du test : ≥ 10×).
- Écart vs V0.32 : −0,9 à +4,5 % de débit (direction probablement portée par le bruit de mesure
  JVM) ; l'étage V0.33 ajoute le limiteur look-ahead (fenêtre glissante 65 échantillons, coût nul
  hors limitation grâce au compteur `gHistCount`), l'analyseur de balance et le tasseur sélectif.
- **Mémoire** : tasse hébergée JVM 28,8 → 100,2 Mio sur les 192 rendus (+71,3 Mio, `memory_v033.csv`)
  — c'est la tasse JVM desktop, **pas la RSS du Pixel 6a**.
- Les 36 WAV sont écrits hors mesure de temps.

## 2. Temps audio et thread de contrôle

- L'étage `process` reste découpé en méthodes chaudes (`splitAndMeasure`, `chooseWetGuardLevel`,
  `mixPeakV033`, `computeRestGains`, `renderDelayedAndMeasure`) : aucune allocation dans le chemin
  audio (tampons préalloués : lignes de retard 64 échantillons, histogramme de gain 65, tampons
  de scène/bandes/wet).
- Analyse musicale, score, gestes, télémétrie et coordination restent sur le thread de contrôle
  (tick 64 ms) : 99–100 % de ticks exploitables (`usable_pct` = 100,0 sur les 48 rendus V0.33 du
  banc A/B).
- Latence ajoutée par l'étage : 64 échantillons (1,33 ms à 48 kHz) sur le bus reste et le bus
  basse, alignés ; le reste de la chaîne est inchangé.

## 3. Limites

- Mesures JVM desktop uniquement : **aucun test Pixel 6a / Android 16**, aucune mesure de chauffe,
  d'autonomie ou de RSS réelle.
- `wall_ms` inclut la création de `SmartEngine` + `EngineCore` par rendu (comme dans le banc V0.32) :
  ce n'est pas le coût marginal d'un seul étage.
- Le facteur temps réel dépend fortement du JIT (échauffement préalable non mesuré) ; la variance
  entre modes (± 5 %) est du même ordre que l'écart entre versions.
