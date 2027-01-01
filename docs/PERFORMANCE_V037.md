# Performance CPU et mémoire V0.37

Fichiers : `docs/measurements/v037/performance_v037.csv`, `memory_v037.csv`, graphique
`charts/performance_v037.svg`. Mesures **JVM desktop Linux x86_64, OpenJDK 17, VM partagée**,
pas Android.

## 1. Débit temps réel — passage final dans la suite JVM complète (16 items × 3 modes)

| Version | Mode | Audio total | Mur total | Temps réel moyen | Pire item |
|---|---|---|---|---|---|
| V0.34 | DIRECTOR / CINEMATIC / DREAMSCAPE | 132,0 s chacun | 4,107 / 4,315 / 4,239 s | 32,1× / 30,6× / 31,1× | 25,7× / 19,2× / 23,5× |
| V0.35 | DIRECTOR / CINEMATIC / DREAMSCAPE | 132,0 s chacun | 12,565 / 12,805 / 12,457 s | 10,5× / 10,3× / 10,6× | 8,7× / 7,1× / 9,1× |
| V0.36 | DIRECTOR / CINEMATIC / DREAMSCAPE | 132,0 s chacun | 4,169 / 4,336 / 4,560 s | 31,7× / 30,4× / 28,9× | 26,6× / 21,7× / 19,4× |
| **V0.37** | DIRECTOR / CINEMATIC / DREAMSCAPE | 132,0 s chacun | 5,245 / 5,659 / 4,957 s | **25,2× / 23,3× / 26,6×** | **14,1× / 14,5× / 20,2×** |

- V0.37 reste **23–27× temps réel** (pire item 14,1×) sur JVM desktop, même après 25 minutes de
  suite complète.
- Rapport V0.37 / V0.36 des temps **thread CPU** (mesure `ThreadMXBean`, moins sensible aux
  désordonnancements de la VM partagée) :
  - passage final en suite complète : 0,792× / 0,768× / 0,920× (moyenne 0,823×) ;
  - passages isolés : 0,927–1,047× selon mode (moyenne **0,941× à 1,003×**) ; temps mural isolé
    mesuré entre 23,8× et 35,2× selon la charge de la VM.
  - La fréquence CPU de la VM partagée varie pendant les 27 minutes de suite (le même binaire
    V0.37 passe de 32,4× à 15,9× en mur selon la charge) : le rapport CPU n'est donc pas utilisé
    comme seuil bloquant dans le test, seuls le plancher temps réel ≥ 1,10× et la cohérence des
    mesures sont vérifiés. Les chiffres ci-dessus sont reportés sans les masquer.
- Coût ajouté : limiteur basses look-ahead 64 échantillons (dominance + crête + gains) et taps de
  diagnostic ; le reste de l'étage V0.37 est de même nature que V0.36.

## 2. Mémoire

- Passage final (suite complète, CSV) : 192 rendus A/B, tas JVM utilisé **206,9 Mo** au début,
  **241,2 Mo** à la fin (delta **+34,4 Mo**), mesure de tas JVM partagé par 134 classes de tests,
  **pas** une RSS Android.
- Passage isolé : 47,5 Mo → 43,8 Mo (delta −3,7 Mo après GC).
- Aucune allocation par échantillon ajoutée : tableaux préalloués (anneau bypass 2×512 floats,
  taps de diagnostic plafonnés à `SNAP_SIZE`).

## 3. Limites

- Ces chiffres ne sont **pas** une mesure Pixel 6a / Android 16 : pas de RSS Android, pas de
  profileur AOT/ART, pas de test de charge thermique mobile.
- La VM est partagée : les temps muraux et thread CPU varient fortement (rapports V0.37/V0.36
  observés de 0,58× à 1,05× selon le moment). La marge théorique mobile (25× / 5 ≈ 5× temps réel)
  n'est pas mesurée.
- Le pic mémoire Android réel (AudioTrack + tampons + UI) n'est pas couvert.
