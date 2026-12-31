# Spatialisation V0.33 — mouvements, orbites, convergence, profondeur (§3)

## 1. Ce qui change dans la chaîne

- **Budget wet** : `WET_POWER_CAP = 0,40` (au lieu de `1 − dry²` avec dry figé), dry core
  `dryBase = sqrt((1 − wetEff + 0,10).clamp(0,1))` (jusqu'à 1,0 ; plancher 0,84 quand le wet est
  plein). Le noyau sec reste présent à niveau constant ≥ 0,84 : la voix n'est plus portée par le
  seul wet.
- **Side boost** appliqué séparément au dry et au wet, plafonné à 9 dB (`SIDE_BOOST_MAX_DB`),
  base 3,2 / 5,8 / 6,0 dB + contribution des gestes ×1,3 (max 7,5 dB).
- **Moteur binaural** (`BinauralExpansionUnitV033`) : ITD max 0,45 ms (profil mid/voix) et
  0,65 ms (high/air), `PAN_LIMIT = 0,985`, `PAN_BED = 0,03`, power matching borné 0,85–1,18
  (τ 40 ms), plafonds d'oreille proche 1,22 (voix) / 1,34 (ouvert), conservation stéréo 0,84
  (mid, high) / 0,90 (air). Un diffuseur allpass a été essayé puis **retiré** (effet négatif sur
  la stabilité vocale sans gain mesurable de spatialisation).
- **Directeur** (`SmartSpatialDirectorV033`) : 20 gestes à moyenne nulle (voir `MODES_V033.md`),
  slew d'azimut 0,420/0,450 par tick de 50 ms (contre 0,14–0,26 en V031/V032), amplitudes
  d'azimut maximales inchangées mais enveloppes plus amples (`gScale` 0,66 / 1,02 / 0,97) et
  gestes side ×1,3 ; la réduction des mouvements en présence de voix passe de 0,82 à 0,94–0,96.
- **Biais d'azimut** : moyenne lente (τ 2 s, ±0,60) soustraite → les gestes ne laissent pas de
  côté préféré résiduel.

## 2. Mesures dans le signal final — 16 matériaux, 3 modes (banc A/B)

Moyenne 16 items, V0.32 → V0.33 (DIR / CINE / DREAM) :

| Indicateur | DIRECTOR | CINEMATIC | DREAMSCAPE |
|---|---|---|---|
| Excursion de pan (dB) | 5,01 → **6,69** (+34 %) | 6,13 → **8,37** (+36 %) | 6,12 → **7,96** (+30 %) |
| Vitesse de pan (dB/s) | 43,4 → **49,9** (+15 %) | 41,0 → **51,0** (+24 %) | 41,1 → **48,4** (+18 %) |
| Énergie side (%) | 16,6 → **18,7** | 20,4 → **23,4** | 21,6 → **25,2** |
| Corrélation L/R | 0,669 → **0,627** | 0,591 → **0,532** | 0,568 → **0,495** |
| `az_abs` (commande appliquée) | 0,08 → **0,19** | 0,17 → **0,45** | 0,16 → **0,46** |
| Excursion de largeur (pt) | 32,0 → **35,0** | 41,3 → **41,5** | 42,7 → **44,2** |

Sous-ensemble 4 items (`structured_track`, `electronic_dense`, `voice_only`,
`instrumental_groove`), V0.32 → V0.33 : pan excursion 10,1 → 12,9 dB (CINEMATIC), 9,3 → 12,3 dB
(DREAMSCAPE) ; side 18,9 → 22,4 % / 20,4 → 25,7 % ; corrélation 0,748 → 0,678 / 0,728 → 0,619.

## 3. Tests cinématiques de l'étage (`V033SpatialTest`, signaux synthétiques)

| Mouvement | Mesure V0.33 | Critère du test |
|---|---|---|
| **Orbite circulaire** (az body/high/air = cos/sin 0,45 Hz, ±0,85) | excursion **8,21 dB**, vitesse **37,6 dB/s**, **10** croisements gauche/droite | ≥ 4 dB, ≥ 10 dB/s, ≥ 4 croisements |
| Référence scène fermée (même matériau) | pan d'origine transmis (écart < 0,35 dB à l'entrée, vitesse < 10 % + 0,5) | pas de pan ajouté |
| **Convergence / dispersion** (largeur + air + side en sinus 0,25 Hz) | corrélation side/commande **0,714**, excursion side **72,8 pt** | ≥ 0,70, ≥ 5 pt |
| **Profondeur simulée** (distance 0,20 ↔ 0,90 à 0,25 Hz) | aigu 4–10 kHz : **−0,36 dB** loin vs près | ≤ −0,15 dB |
| Basses sous profondeur | gain sub 20–60 Hz : près +0,09 dB, loin +0,29 dB (Δ 0,21 dB) | |Δ| ≤ 0,25 dB |
| **Élévation simulée** (+0,4 vs −0,4) | bascule aigu **+0,14 dB** | |Δ| ≥ 0,03 dB |

Note honnête : sur la directive isolée d'orbite pure, la V0.32 atteint une excursion un peu plus
forte (10,04 vs 8,21 dB) car son azimut n'est pas recentré par la soustraction de biais ; sur les
matériaux réels et les directives complètes du directeur, la V0.33 est supérieure de +30 à +36 %
(§2). La profondeur et l'élévation sont **simulées** (absorption d'air sur l'aigu, gain de
distance, bascule spectrale d'élévation) — aucune HRTF mesurée, aucun modèle de salle réel.

## 4. Intelligence musicale et Spatial Score (§4)

- `MusicAnalysisEngineV030` conservé (pré-analyse + temps réel), 99–100 % de ticks exploitables.
- `V033SpatialTest.spatialScorePreanalysisIsFollowedByV033` : un `SpatialScoreV030` pré-analysé
  (SECTION VERSE/CHORUS, TRANSITION BUILD_UP/DROP, GESTURE SPIRAL/ALTERNATE/GATHER) est chargé
  via `SmartEngine.loadSpatialScoreV033` ; le directeur V033 suit les événements (ticks en
  synchronisation, gestes DROP/ALTERNATE/GATHER observés, score conservé et transmis).
- Aucun traitement lourd sur le thread audio : l'analyse, le score et les gestes restent sur le
  thread de contrôle (tick 64 ms) ; l'étage audio ne fait que des boucles bornées sans allocation
  (voir `PERFORMANCE_V033.md`).
