# SMART ARTISTIC ATMOSPHERE — V0.16

L'architecture v0.15 est conservée (bus d'ambiance indépendant, directeur, hystérésis, protection voix, headroom, crossfade, arrêt immédiat). v0.16 la relie à la vraie IA musicale locale et fait évoluer la direction artistique.

## 1. De l'IA musicale au plan d'ambiance

- `EmotionAtmosphereBridge` : table **40 émotions → 7 atmosphères** (WARM, PLAYFUL, INTENSE, EXPANSIVE, INTIMATE, CONTEMPLATIVE, AERIAL). Les 7 atmosphères sont des cibles de la bibliothèque v0.15 (4 textures procédurales).
- La table est une **heuristique bornée** de Sonic Sphere : poids ×0,75, plafonnés par le style ; ce n'est pas une sortie du modèle.
- `AtmosphereCue` ne contient que des valeurs issues du modèle : valence, arousal, confiance, humeur, top émotions, horodatage ; sans modèle valide → `NaN`/0 et le directeur s'abstient.
- `ArtisticDirector.estimate` accepte désormais l'analyse réelle : hypothèses d'atmosphère dérivées de l'émotion prédite, modulation des paramètres artistiques plafonnée à **±0,05** pour ne pas dégrader le morceau ; champs `emotionValence/Arousal/Mood/Confidence` propagés dans `ArtisticIntent`/`ArtisticState`.
- L'estimateur affiche « Analyse hybride locale (CLAP2-M + emotion42 + DSP probabiliste) » quand le modèle est disponible ; sinon il garde l'estimation DSP existante, explicitement non-IA.

## 2. Conductor (dynamique temporelle)

`AtmosphereConductor` transforme les cibles en niveaux continus :
- **Montée** : constante de temps τ = 2,5 s (98 % de la cible en ~10 s).
- **Retrait progressif** : τ = 3,0 s (~12 s pour retirer une texture).
- **Arrêt immédiat** : silence, clipping ou arrêt de lecture → niveaux remis à zéro.
- **Abstention / retrait sans modèle** : aucune nouvelle cible ; les niveaux retombent progressivement.
- Styles : `DIRECTOR` (enrichissement discret), `CINEMATIC` (ambiances plus présentes), `DREAMSCAPE` (liberté créative) ; plafonds `maxBedLevel` par style.
- Sortie : `AtmospherePlanSummary` (style, cibles `TextureTarget`, peak, confiance, phase « montée »/« retrait »/« abstention », raison, `eventPending`, **`appliedToAudio=false`**).

## 3. Intégration et interface

- `SmartEngine` expose `lastEmotion`, `lastAtmospherePlan`, et `SmartDecision.atmospherePlan` ; `EngineHub` publie `musicAi` dans `HubState`.
- `SmartScreen` : carte « IA musicale locale — CLAP2-M + emotion42 » avec état du moteur, valence/arousal, humeur, top émotions, confiance, plan d'ambiance en **prévisualisation**, bouton Réessayer, et toggles mis à jour.
- **Aucune activation audio globale** : `appliedToAudio=false` toujours ; le mixeur d'ambiance n'est pas branché sur la lecture (décision v0.15 maintenue faute de validation d'écoute).

## 4. Tests

- `AtmosphereV016BridgeTest` (7 tests) : mapping 40 émotions, bornes des poids, cue sans modèle, montée/retrait, arrêt immédiat silence/clipping, abstention, styles, `appliedToAudio=false`.
- `V016SmartMusicAiTest` (4 tests) : intégration SmartEngine/ArtisticDirector (modulation bornée, mode sans modèle, plan en prévisualisation).
- `MusicAiAnalyzerTest` (16 tests) : cadence, cache, timeout, annulation, reprise, hystérésis, confiance, silence.

## 5. Limites

- Aucune écoute réelle des ambiances ; aucune validation Pixel 6a.
- La qualité artistique des 7 atmosphères reste à évaluer à l'oreille avant toute activation.
- Le mapping émotion → atmosphère est arbitraire et documenté comme tel ; il faudra l'ajuster avec des écoutes A/B.
