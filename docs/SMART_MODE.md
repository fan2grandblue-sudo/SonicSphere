# Mode SMART — analyse locale et décision expliquée

SMART analyse **localement** le signal réellement accessible (entrée pré-DSP du moteur) et choisit un traitement adapté. **Aucun audio ne quitte l'appareil** (aucune permission réseau). L'approche est volontairement déterministe et légère : mesures DSP, règles pondérées, machine à états avec hystérésis et anti-oscillation. Aucun modèle de machine learning n'est embarqué.

Code : `app/src/main/java/com/sonicsphere/core/smart/SmartEngine.kt` (`SignalAnalyzer`, `AnalysisMetrics`, `SmartConfig`, `SmartDecision`, `SmartEngine`).

## 1. Analyseur de signal (`SignalAnalyzer`)

- Appelé sur le thread audio avec des blocs de 256 échantillons (`analyze(l, r, frames)`), **sans allocation**.
- Fenêtre FFT de **4096** échantillons (fenêtre de Hann), hop de **2048** échantillons (≈ 42,7 ms à 48 kHz, nouvelle mesure toutes les ~43 ms).
- Publication par **double tampon** : l'analyseur écrit dans un `AnalysisMetrics` inactif puis bascule une référence `@Volatile`.

### Mesures publiées (`AnalysisMetrics`)

| Champ | Calcul |
|---|---|
| `rmsDb`, `peak` | RMS et crête du hop (dBFS / linéaire) |
| `crestDb` | `20·log10(pic / RMS)` |
| `dynamicSpreadDb` | écart-type des 64 dernières valeurs RMS (dB) |
| `lowRatio`, `midRatio`, `highRatio` | part de puissance < 250 Hz, 250 Hz–4 kHz, > 4 kHz |
| `voiceBandRatio` | part de puissance 300–3 400 Hz |
| `spectralCentroidHz` | barycentre du spectre pondéré par la puissance |
| `spectralFlux`, `fluxAverage` | flux spectral positif normalisé (somme des accroissements de magnitude / somme des magnitudes), moyenne lissée ×0,9 |
| `transient` | flux > 1,8 × moyenne + 0,015 et RMS > −42 dBFS |
| `tempoBpm`, `tempoConfidence` | onsets (flux, réfractaire 160 ms), médiane des 4+ derniers intervalles, repli dans 60–190 BPM, régularité (coefficient de variation) et consistance (±20 % de la médiane) |
| `syllableRateHz` | demi-fréquence des passages au-dessus de moyenne + 25 % de l'enveloppe (28 Hz, OnePole) sur 64 hops |
| `voiceScore` | 0,45·score de bande voix (0,42→0,75) + 0,35·profondeur de modulation (0,12→0,52) + 0,20·plausibilité syllabique (1,2–9 Hz) × score de bande ; nul sous −48 dBFS |
| `silenceMs` | durée continue sous −55 dBFS RMS |
| `clipping` | > max(2, hop/500) échantillons ≥ 0,985 dans le hop |
| `weakSignal` | RMS entre −55 et −40 dBFS sans clipping |
| `bandShareDb` | part d'énergie de 10 bandes d'octave (31 Hz à 16 kHz, mêmes bandes que l'EQ graphique), en dB par rapport à la puissance totale ; −90 en silence — utilisé par Auto EQ |

### Ce que l'analyseur ne fait pas

- Pas de reconnaissance musicale, pas de détection de genre fiable, pas de séparation voix/instruments, pas de transcription.
- `tempoBpm` est une **estimation** ; `tempoConfidence` la nuance. L'interface affiche toujours la confiance.
- `voiceScore` est une **heuristique** (dominance 300–3 400 Hz + modulation syllabique) ; elle peut se tromper (ex. instrument solo dans la même bande).

## 2. Règles de décision (`SmartEngine.evaluate`)

Les règles sont évaluées dans l'ordre ; la première applicable produit une décision candidate avec une **explication** en français et une **confiance** 0…1. La sensibilité (`sensitivity` 0…1, défaut 0,5) décale certains seuils (±4 dB, ±0,08 sur les seuils de score).

| Priorité | Condition | Profil(s) choisi(s) | Intensité | Explication type |
|---|---|---|---|---|
| 1 | `silenceMs ≥ 1500` ou RMS < −55 dBFS (+décalage) | profil par défaut (`SPATIAL_3D`, `CONCERT` ou `NIGHT`) + `freezeMotion` | 0,35 | « Silence ou pause détecté : mouvement gelé, retour progressif au neutre » |
| 2 | `clipping` ou crête ≥ 0,999 | `NIGHT` > `LIMITER` > `SPATIAL_3D`, `clippingWarning` | 0,40 | « Signal saturé détecté (crêtes ≥ 99 %) : traitements aggravants évités, intensité réduite » |
| 3 | `voiceScore ≥ 0,55 − (sens−0,5)·0,16` et (confiance tempo < 0,55 ou basses < 0,22) et dynamique > 3 dB | stable (spread < 7 dB et crest < 14) → `DIALOGUE` > `VOCAL` > `FOCUS` ; sinon `VOCAL` > `DIALOGUE` > `FOCUS` | 0,75 / 0,70 | « Voix dominante estimée (énergie 300–3 400 Hz, modulation syllabique) : priorité dialogue » |
| 4 | RMS < −40 dBFS (+décalage) et ≥ −55 | `LOUDNESS` > `NIGHT` > défaut, `weakSignal` | 0,60 | « Signal faible (−46 dBFS) : Loudness Balance borné, sans hausse excessive » |
| 5 | RMS > −14 dBFS (+décalage) et (crest < 10,5 ou tempo fiable avec basses > 0,20) | `ORBIT_8D` > `MOTION_4D` > `CONCERT` | 0,85 | « Passage énergique détecté (≈ 124 BPM) : dynamique spatiale augmentée » |
| 6 | `tempoConfidence ≥ 0,5 − (sens−0,5)·0,2`, BPM ≥ 60, basses > 0,16 | `MOTION_4D` > `ORBIT_8D` > `CONCERT` | 0,75 | « Pulsation rythmique estimée à ≈ 120 BPM (confiance 78 %) : mouvement 4D » |
| 7 | spectre large (low > 0,12, mid > 0,30, high > 0,06), spread > 8 dB, crest > 12 dB, pas de tempo fiable | `IMMERSIVE_360` > `CONCERT` | 0,72 | « Contenu large et dynamique, peu rythmique : largeur et profondeur immersives, détails préservés » |
| 8 | sinon | `SPATIAL_3D` > `AMBIENT` > `CONCERT` | 0,50–0,65 | « Ambiance calme et stable : 3D doux, mouvements lents » ou « Musique modérée : 3D spatial équilibré » |

Les modes de secours (`pick(...)`) respectent les catégories activées par l'utilisateur (`SmartConfig.enabledProfiles`). Le profil par défaut tient compte des profils autorisés.

## 3. Machine à états, hystérésis et anti-oscillation

`EngineHub` appelle `smart.tick(nowMs)` à chaque tick de contrôle (50 ms) ; `SmartEngine` est aussi testable seul (horloge en millisecondes injectée).

- **Premier tick valide** : la décision candidate est appliquée immédiatement (« Première décision »).
- **Même profil que la décision courante** : l'explication, la confiance, l'intensité et les métriques sont mises à jour en place ; pas d'entrée d'historique sauf changement de classe de contenu ou d'avertissement.
- **Nouveau profil candidat** : il doit rester **stable** pendant `holdMs` (défaut 1 200 ms) **et** `minDwellMs` (défaut 4 500 ms) doit s'être écoulé depuis le dernier changement **et** sa confiance doit atteindre `minConfidence` (défaut 0,45). Pendant l'attente, la décision courante est conservée et l'explication indique « évolution possible vers … ».
- **Urgence** : un avertissement de clipping, une entrée ou une sortie de silence s'appliquent après 250 ms de stabilité seulement.
- **Anti-oscillation** : si 3 changements ou plus ont eu lieu dans les 20 dernières secondes, le maintien exigé augmente de `holdMs` et la confiance minimale de `0,08 × (recent − 2)`.
- **Pause d'adaptation d'intensité** : `adaptiveIntensity = false` fige l'intensité ; sinon l'intensité de la décision courante se rapproche de la cible (facteur 0,25 par tick).
- **Verrouillage** (`locked = true`, éventuellement `lockedProfile = X`) : le profil est conservé ; les métriques et explications continuent d'être mises à jour ; en cas de clipping, l'intensité est plafonnée à 0,45.
- **Historique local** : `SmartEngine.history` conserve jusqu'à `historyLimit` (défaut 40) événements `SmartEvent` (horodatage, profil, classe de contenu, raison, confiance). Effaçable (`clearHistory`).

## 4. Application des décisions dans le moteur

- Le profil de la décision est compilé avec `Modes.adaptForRoute()` et les couches spatiales mobiles sont figées (`speed = 0`, `rhythm = 0`) si `freezeMotion`.
- L'intensité de la décision multiplie les mixes des couches (bornée à 1) ; l'intensité globale de l'utilisateur reste appliquée par `EngineParams.masterIntensity`.
- L'analyse porte sur le signal **pré-DSP** : la décision ne dépend pas des traitements déjà appliqués.

## 5. Configuration (`SmartConfig`)

| Champ | Défaut | Rôle |
|---|---|---|
| `sensitivity` | 0,5 | décale les seuils (0 = prudent, 1 = sensible) |
| `enabledProfiles` | 11 profils (3D, 4D, 8D, Immersive, Vocal, Dialogue, Concert, Cinema, Night, Bass, Loudness) | catégories que SMART peut choisir |
| `minConfidence` | 0,45 | confiance minimale pour changer de profil |
| `holdMs` | 1 200 ms | stabilité minimale d'un candidat |
| `minDwellMs` | 4 500 ms | temps minimal entre deux changements |
| `locked` / `lockedProfile` | false / null | verrouillage manuel |
| `adaptiveIntensity` | true | ajustement continu de l'intensité |
| `historyLimit` | 40 | taille de l'historique |

## 6. Limites et honnêteté

- Les estimations (voix, tempo, type de contenu) sont **incertaines** ; l'interface affiche la confiance et n'affirme jamais une certitude.
- SMART ne distingue pas fiablement un film d'une musique orchestrale ou d'un jeu vidéo : la classe « Film/vidéo » du cahier des charges n'est pas une classe distincte ; `CINEMA` reste sélectionnable manuellement ou via les catégories.
- Aucun apprentissage automatique local n'a été ajouté : aucun gain démontrable n'aurait pu être mesuré sans corpus ni appareil.
- Les seuils sont heuristiques et réglables par la sensibilité ; ils ont été validés sur des signaux synthétiques (voir `docs/TESTING.md`), pas sur un grand corpus musical.
