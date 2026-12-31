# Limites V0.33 (honnêtes)

## Validation

- **Aucune écoute humaine.** Les critères perceptifs (spatialisation plus perceptible, voix stable,
  modes distincts, naturel) ne sont **pas** déclarés validés à l'oreille : seules des mesures de
  banc JVM desktop 48 kHz sont fournies.
- **Aucun test Pixel 6a, Android 16, émulateur ou test instrumenté.** Performances, mémoire (RSS),
  chauffe, autonomie, latence réelle et compatibilité 16 Ko non mesurées sur appareil.
- **UI non vue** (aucun nouvel écran ; le panneau SMART continue d'afficher la télémétrie V030–V033
  via les mêmes hooks), **lint non relancé**, YouTube/Musicolet et morceaux commerciaux non testés
  (« I Really Want to Stay at Your House », « Hikaru Nara », « Black Sorrow » non disponibles).

## Voix

- **Pas vocal max** : 2,20 / 2,77 / 3,27 dB (DIR / CINE / DREAM), soit +0,34 / +0,03 / +0,17 dB
  au-dessus de V0.32 (1,86 / 2,74 / 3,11) et +0,38 / +0,35 / +0,50 au-dessus de V0.30. La V0.33
  n'atteint pas la référence V0.32 sur ce critère : compromis assumé avec des gestes plus amples
  et la suppression de la modulation `midWetScale` (protection statique). Les tests bornent à
  V0.32 + 0,35 dB et V0.30 + 0,55 dB par mode.
- **Pire rendu bande voix** : min −0,28 / −0,32 / −0,33 dB (V0.32 −0,37 / −0,42 / −0,43 ; V0.30
  −0,12 / −0,19 / −0,25) — la moyenne et le p05 sont supérieurs à V0.30, mais le pire rendu isolé
  de la bande voix reste 0,08–0,16 dB sous V0.30.
- **Matériaux denses/compressés** : en p05 CINEMATIC, `compressed_mix` −6,43 (V0.30 −5,31),
  `electronic_dense` −3,76 (V0.30 −3,19), `sudden_transitions` −2,02 (V0.30 −1,60), `voice_only`
  −0,16 (V0.30 +0,04) restent sous V0.30 ; la moyenne par mode, elle, bat V0.30 et V0.32.

## Balance

- **DREAMSCAPE biais résiduel** : signaux centrés |biais| 1,50 dB (`centered`) / 1,43
  (`correlated_strong`), V0.32 1,47 / 1,44. Le contre-poids est borné à ±2 dB et n'agit que sur le
  wet ; le biais propre du mode n'est pas annulé. `centered` DREAMSCAPE sort à −1,07 dB.
- Le contre-poids ne corrige pas un déséquilibre porté par le dry (choix de ne pas toucher
  l'image originale).
- Pans durs : entrée 160 dB, sortie 14–20 dB du même côté — la scène ajoute du wet dans l'oreille
  opposée (jamais de recentrage ni d'inversion).
- `balance_v033.csv` : les signaux sont synthétiques (10 signaux de 6 s) ; pas de vraie voix ni de
  vrais instruments.

## Spatialisation

- **Profondeur et élévation simulées** : absorption d'air sur l'aigu, gain de distance, bascule
  spectrale ; aucune HRTF mesurée, aucun modèle de salle réel, pas de convolution.
- Sur la directive isolée d'orbite pure, la V0.32 atteint une excursion un peu plus forte
  (10,04 vs 8,21 dB) ; l'avantage V0.33 (+30 à +36 %) est mesuré sur les directives complètes du
  directeur et les matériaux réels.
- Les mesures finales de pan/side dépendent du matériau : le side augmente aussi parce que le side
  boost de base est plus élevé (3,2/5,8/6,0 dB) ; la séparation « mouvement » / « largeur » n'est
  pas perceptive.
- CINEMATIC et DREAMSCAPE restent proches en énergie side (23,4 vs 25,2 %) ; la distinction repose
  surtout sur largeur, corrélation, vocabulaire et durée des gestes.

## Protecteur et distorsion

- **IMD 80 Hz + 1 kHz** : −57,0 dB en V0.33 contre −64,3 (V0.32) et −63,0 (V0.30) — dégradation de
  6–7 dB sur cette paire, causée par la protection vocale statique (le wet n'est plus ducké) et la
  normalisation de puissance τ 40 ms du moteur binaural. Le pire cas IMD global reste meilleur
  qu'en V0.32 (−57,0 vs −45,1 dB).
- **Pire cas `compressed_mix`** : crête pré-limiteur 1,805 FS, GR limiteur max 5,40 dB, GR moyenne
  3,50 dB (V0.32 : 1,702 / 4,89 / 3,27 ; V0.30 : 2,030 / 6,42 / 4,54). La V0.33 travaille donc un
  peu plus que V0.32 sur ce matériau (dry core plus présent), moins que V0.30.
- **True-peak estimé** : 1,0453 au pire (V0.32 1,0493 ; V0.30 1,0718). Le limiteur final est un
  limiteur en échantillons à 0,97 : les crêtes interéchant dépassent 1,0 FS sur les mixes
  « brickwall » ; l'estimation 4× n'est pas une certification BS.1770.
- Le limiteur reste partage un gain stéréo unique ; plancher −9,1 dB (0,35) ; au-delà le limiteur
  final agit.
- `wet_guard` actif 29–38 % des blocs (V0.32 27–32 %) : le garde-fou de crête intervient un peu
  plus souvent (wet plus fort) mais ne touche jamais voix ni aigu.

## Basses

- Δ sub −0,38 / −0,40 / −0,43 dB, Δ 60–180 Hz −0,34 / −0,37 / −0,36 dB : toujours une légère
  baisse (crossover, dry core < 1 quand le wet est plein), mieux qu'en V0.30 et V0.32 sur 60–180.
- Tasseur de basses : les bursts tenus sont tassés sur leurs ~100–150 premiers ms puis relâchés
  (choix assumé) ; pas de limiteur sur le bus basse dans l'étage (le limiteur final agit si
  besoin).

## Divers

- **Aucune dépendance ajoutée** ; recherche open source documentaire (licences à revérifier avant
  toute intégration future).
- **Aucune séparation de sources** ; l'analyse musicale reste heuristique (`MusicAnalysisEngineV030`).
- **WAV** : 36 fichiers pour 6 items seulement (pas les 16 × 4 × 3 rendus).
- Banc JVM desktop : performances et mémoire non transposables au Pixel 6a.
- `V033StageTest` et `V033BalanceTest` utilisent des signaux synthétiques ; les matériaux du banc
  sont des substituts synthétiques, pas des morceaux commerciaux.
