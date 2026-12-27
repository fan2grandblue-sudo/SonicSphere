# Catalogue des modes V0.8 — 24 modes spécifiés + 10 outils complémentaires

> Version **0.8.0-alpha01**. 32 modes statiques réels dans `Modes.kt` + 2 modes Intelligence
> (#23, #24). Chaque fiche reprend les champs affichés dans l'application (objectif, cas
> d'usage, fonctionnement, voix, dynamique, limites). Les tests d'identité sont dans
> `V080ModeCatalogueTest`, `ModeDistinctnessTest`, `ModeCatalogTest` et `V080DspSignalTest`.
> **Statut :** implémenté, compilé, tests JVM réussis ; **aucune validation à l'écoute réelle**.

## Organigramme par familles (ordre d'affichage)

| Famille | Modes |
|---|---|
| **Spatial** | #1 Stereo Reference (`ORIGINAL`), #2 3D Spatial (`SPATIAL_3D`), #3 4D Motion (`MOTION_4D`), #4 8D Orbit (`ORBIT_8D`), #5 16D Multilayer (`MULTILAYER_16D`), + Binaural / Headphone 3D, Ambisonics FOA |
| **Immersion** | #6 360° Immersive (Atmos-inspired) (`IMMERSIVE_360`) |
| **Ambient / Space** | #7 Reverb / Room, #8 Concert / Live, #9 Cinema, #10 Gaming, #11 Horizon, #12 Ambient / Enveloppant, #13 Focus, #14 Night / Low-level |
| **Music** | #15 Music, #16 Vocal Clarity, #17 Instrumental, #18 Bass Enhancement, + Graphic EQ, Adaptive Bass, Treble / Detail, Dialogue / Podcast, Crossfeed, Stereo Widening |
| **Adaptive** | #19 Headphone Adapt, #20 Adaptive Audio, #21 Custom |
| **Protection** | #22 Peak Guard (`LIMITER`), + Compressor / Dynamic Range, Loudness Balance |
| **Intelligence** | #23 SMART Balanced, #24 SMART Immersive (panneau Modes + page SMART) |

> Renommages v0.7.4 conservés : `ORIGINAL` = « Stereo Reference », `IMMERSIVE_360` = « 360°
> Immersive (Atmos-inspired) » (non certifié Dolby), `LIMITER` = « Peak Guard ».

---

## A. Spatial (1–5)

### 1. Stereo Reference (`ORIGINAL`)
- **Objectif / cas d'usage :** référence A/B, test de transparence, comparaison avant/après.
- **Traitement :** bypass réel (aucune couche). **Spatial :** aucun. **Dynamique :** aucune ;
  limiteur de sécurité contourné (sortie bit-exacte, latence 0). **Voix :** strictement identique
  à la source. **Limites :** ne protège ni ne corrige quoi que ce soit.
- **Tests :** `V080DspSignalTest.bypassIsZeroLatencyAndPhaseExact` (latence 0, erreur < 1e-4,
  canal muet sans fuite) ; `EngineCoreTest.bypassReturnsExactInputAfterCrossfade`.

### 2. 3D Spatial (`SPATIAL_3D`)
- **Objectif / cas d'usage :** élargir la scène sans mouvement ; casque ou enceintes.
- **Traitement :** `SPATIAL_3D` (focus 0,25 ; width 0,6 ; depth 0,25 ; elevation 0 ; HRTF 0,35 ;
  stereoKeep 0,75) + `CROSSFEED` 25 % (niveau 0,3). **Spatial :** placement statique, aucun LFO.
  **Dynamique :** aucune ; limiteur maître 0,97. **Voix :** centre préservé (75 % du côté
  conservé). **Limites :** pas de mouvement ; léger crossfeed.
- **Tests :** `stereoWidthAndChannelSeparationAreReal` (le canal opposé reçoit 0,019 contre 0
  pour la référence, pas d'échange de canaux), `phaseLatencyAndMonoCentreArePreserved`.

### 3. 4D Motion (`MOTION_4D`)
- **Objectif / cas d'usage :** morceaux lents à modérés, léger déplacement.
- **Traitement :** `ORBIT_4D` (vitesse 0,11 ; rayon 0,7 ; profondeur 0,3 ; élévation 0,2) +
  `HAAS_SPACE` 12 % (15 ms). **Spatial :** mouvement lent. **Dynamique :** aucune ; limiteur 0,97.
  **Voix :** non isolée ; Voice Anchor (SMART) peut geler la trajectoire. **Limites :** mouvement
  permanent si utilisé hors SMART.
- **Tests :** `ModeDistinctnessTest` (signature et réponse mesurée distinctes), `V0731StabilizationTest`.

### 4. 8D Orbit (`ORBIT_8D`)
- **Objectif / cas d'usage :** écoute immersive au casque, démonstrations, pop/électro.
- **Traitement :** `ORBIT_8D` (vitesse 0,18 ; rayon 1,0 ; profondeur 0,4 ; élévation 0,25) +
  `REVERB` 10 % (room 0,7 ; damping 0,5 ; preDelay 35 ms) + `CROSSFEED` 15 %. **Spatial :** orbite
  marquée. **Dynamique :** aucune ; limiteur 0,97. **Voix :** non isolée ; Voice Anchor possible.
  **Limites :** mouvement à réserver aux contenus qui le supportent.
- **Tests :** `modeSwitchingIsClickFree` (bascule Reference ↔ 8D sans clic), `ModeDistinctnessTest`.

### 5. 16D Multilayer (`MULTILAYER_16D`)
- **Objectif / cas d'usage :** casques, ambiances et musiques denses.
- **Traitement :** 4 couches `LAYER_16D` (mix 0,32 / 0,25 / 0,18 / 0,16 ; vitesses 0,07 / 0,13 /
  0,21 / 0,31) + `REVERB` 8 %. **Spatial :** quatre trajectoires indépendantes (pas 16 dimensions
  physiques). **Dynamique :** aucune ; limiteur 0,97. **Voix :** non isolée ; Voice Anchor
  possible. **Limites :** coût CPU le plus élevé du catalogue ; 4 producteurs spatiaux (maximum
  imposé).
- **Tests :** `ModeCatalogTest` (≤ 4 producteurs spatiaux), `ModeDistinctnessTest`.

### Compléments Spatial
- **Binaural / Headphone 3D (`BINAURAL`) :** `BINAURAL` (HRTF 1,0 ; width 0,72 ; stereoKeep 0,72 ;
  distance 0,3) + `REVERB` 8 % ; ITD/ombre de tête locaux, voix centrale peu déplacée.
- **Ambisonics FOA (`AMBISONICS`) :** `AMBISONICS` (rotation 0,05 ; angle 1,1 rad ; binaural) +
  `REVERB` 12 % ; deux ondes planes ±45°, centre conservé à rotation nulle.

## B. Immersion (6)

### 6. 360° Immersive (Atmos-inspired) (`IMMERSIVE_360`)
- **Objectif / cas d'usage :** cinéma, jeux, musique : champ large et enveloppant.
- **Traitement :** `IMMERSIVE` (width 0,85 ; air 0,45 ; reflections 0,4) + `CROSSFEED` 8 % +
  `REVERB` 6 % (preDelay 24 ms). **Spatial :** médiums/aigus latéraux élargis, graves < 220 Hz
  intacts, réflexions découplées. **Dynamique :** compensation de gain sur le côté, lift ≤ +2,4 dB,
  limiteur 0,97. **Voix :** centre et graves intacts. **Limites :** inspiré Atmos, **non certifié
  Dolby**, pas de rendu objet.
- **Tests :** `stereoWidthAndChannelSeparationAreReal` (largeur réelle, somme mono conservée),
  `ModeDistinctnessTest`.

## C. Ambient / Space (7–14)

### 7. Reverb / Room (`REVERB`)
- **Objectif / cas d'usage :** simuler une pièce sur un enregistrement sec.
- **Traitement :** `REVERB` 35 % (room 0,72 ; damping 0,38 ; width 1,0 ; preDelay 12 ms) — seul
  mode dont la réverbération est le cœur. **Spatial :** queue de réverbération. **Dynamique :**
  aucune ; limiteur 0,97. **Voix :** non traitée spécifiquement (l'envoi réverbère aussi la voix).
  **Limites :** 35 % = maximum conseillé ; peut noyer un mix dense.
- **Tests :** `frequencyResponseAndGainOfKeyModes`, `silenceAndTransientsAreStableInEveryMode`
  (pas d'auto-oscillation).

### 8. Concert / Live (`CONCERT`)
- **Objectif / cas d'usage :** albums live, concerts, acoustique.
- **Traitement :** `SPATIAL_3D` 55 % (width 0,7) + `REVERB` 22 % (room 0,78 ; damping 0,3) +
  `STEREO_WIDENING` 35 % (×1,35 ; graves mono 150 Hz) + `VOCAL_CLARITY` 25 %. **Dynamique :**
  aucune ; limiteur 0,97. **Voix :** clarté 25 %, centre préservé. **Limites :** pas de vraie
  réverbération de salle mesurée.
- **Tests :** `V080DspSignalTest.smartPlanAmbienceLayerIsOptionalAndBounded` (plan SMART sur
  CONCERT), `ModeDistinctnessTest`.

### 9. Cinema (`CINEMA`)
- **Objectif / cas d'usage :** films, séries, dialogues.
- **Traitement :** `SPATIAL_3D` 60 % + `IMMERSIVE` 35 % + `DIALOGUE` 50 % + `COMPRESSOR` 50 %
  (3:1 ; seuil −24 dB ; makeup +2 dB) + `REVERB` 16 %. **Dynamique :** compression 3:1.
  **Voix :** EQ dialogue et compression pour l'intelligibilité. **Limites :** compression audible
  sur mix déjà dense.
- **Tests :** `frequencyResponseAndGainOfKeyModes`, `ModeDistinctnessTest`.

### 10. Gaming (`GAMING`)
- **Objectif / cas d'usage :** jeux, repérage des pas/effets.
- **Traitement :** `BINAURAL` 75 % (HRTF 0,9 ; distance 0,25) + `TREBLE_DETAIL` 50 % (air 2,
  presence 4) + `COMPRESSOR` 45 % (2,5:1 ; −24 dB ; attaque 8 ms) + `CROSSFEED` 20 %.
  **Spatial :** direction binaurale, sans réverbération. **Dynamique :** compression douce.
  **Voix :** aucun boost spécifique. **Limites :** pas de moteur audio 3D objet.
- **Tests :** `ModeDistinctnessTest`, `EngineCoreTest.allModesRenderFiniteOutputWithoutOverflow`.

### 11. Horizon (`HORIZON`)
- **Objectif / cas d'usage :** ambiances, paysages sonores.
- **Traitement :** `BINAURAL` 55 % (HRTF 0,4 ; distance, gain −1 dB) + `HAAS_SPACE` 10 % (24 ms) +
  `REVERB` 16 % (damping 0,72) + `CROSSFEED` 20 %. **Dynamique :** aucune ; limiteur 0,97.
  **Voix :** centre conservé, crossfeed pour la lisibilité. **Limites :** identité proche
  d'Ambient mais plus aérée (Haas + damping sec).
- **Tests :** `ModeDistinctnessTest` (distinct d'AMBIENT et REVERB).

### 12. Ambient / Enveloppant (`AMBIENT`)
- **Objectif / cas d'usage :** méditation, fond sonore au casque.
- **Traitement :** `IMMERSIVE` 60 % (width 0,72 ; air 0,35) + `SPATIAL_3D` 35 % (width 0,45) +
  `REVERB` 16 %. **Spatial :** enveloppement statique, aucun LFO. **Dynamique :** aucune.
  **Voix :** non isolée, centre stable. **Limites :** peut adoucir les transitoires.
- **Tests :** `ModeDistinctnessTest`.

### 13. Focus (`FOCUS`)
- **Objectif / cas d'usage :** podcasts, musique avec voix, écoute prolongée.
- **Traitement :** `IMMERSIVE` 35 % (width 0,32 ; air 0,2) + `SPATIAL_3D` 25 % (width 0,18) +
  `VOCAL_CLARITY` 40 % (presence 2 ; warmth 0,4) + `COMPRESSOR` 25 % (2:1 ; −24 dB ; attaque
  25 ms) + `CROSSFEED` 30 %. **Voix :** priorité au centre, clarté 40 %. **Dynamique :**
  compression douce. **Limites :** pas de réduction de bruit.
- **Tests :** `ModeDistinctnessTest`, `RealMusicDspTest`.

### 14. Night / Low-level (`NIGHT`)
- **Objectif / cas d'usage :** écoute nocturne, faible volume.
- **Traitement :** `NIGHT` (compression + réduction) + `LOUDNESS_BALANCE` 45 % (cible −22 dBFS ;
  max +5 dB) + `CROSSFEED` 25 % + `LIMITER` plafond 0,85. **Dynamique :** écarts réduits, plafond
  0,85 (le plus bas du catalogue). **Voix :** ramenée au premier plan. **Limites :** écrase
  légèrement les plus grands écarts dynamiques.
- **Tests :** `EngineCoreTest` (plafond du limiteur de couche), `V074RegressionTest` (silence).

## D. Music (15–18)

### 15. Music (`MUSIC`) — **nouveau V0.8**
- **Objectif / cas d'usage :** écoute musicale quotidienne équilibrée, casque ou haut-parleurs.
- **Traitement :** `CUSTOM_EQ` (10 bandes : +1 dB 31/62 Hz ; +0,5 dB 1 kHz ; +1 dB 2 kHz ;
  +0,75 dB 4 kHz ; +1,5 dB 8 kHz ; +1 dB 16 kHz) + `STEREO_WIDENING` 25 % (×1,25 ; graves mono
  < 150 Hz ; protection mono) + `CROSSFEED` 20 % (niveau 0,25) + `LOUDNESS_BALANCE` 30 % (cible
  −19 dBFS ; renfort max +3 dB). **Spatial :** image légèrement élargie, aucun mouvement.
  **Dynamique :** loudness lent borné ±3 dB ; limiteur maître 0,97. **Voix :** centre préservé,
  pas de boost vocal. **Limites :** non neutre (courbe + élargissement) ; utiliser Stereo
  Reference pour l'A/B strict. Différent de VOCAL (pas de présence 2,8 kHz) et d'INSTRUMENTAL
  (pas de coupe bas-médium ni de compression).
- **Tests :** `V080ModeCatalogueTest.newMusicModesHaveRealGraphsAndAreNotDuplicates`,
  `V080DspSignalTest.newMusicModesProduceDistinctMeasuredOutputs` (écart mesuré > 0,03 vs
  référence), `frequencyResponseAndGainOfKeyModes` (gain borné ±5 dB), `newModesSupport44100Hz`.

### 16. Vocal Clarity (`VOCAL`)
- **Objectif / cas d'usage :** musique vocale, karaoké, podcasts musicaux.
- **Traitement :** `VOCAL_CLARITY` (presence 3,5 ; warmth 1,0 ; deharsh 0,6) : présence 2,8 kHz
  +3,5 dB, chaleur 250 Hz, anti-agressivité 6,5 kHz. **Dynamique :** aucune ; limiteur 0,97.
  **Voix :** cœur du mode. **Limites :** pas de séparation voix/accompagnement.
- **Tests :** `frequencyResponseAndGainOfKeyModes` (présence 2,8 kHz > médium), `ModeDistinctnessTest`.

### 17. Instrumental (`INSTRUMENTAL`) — **nouveau V0.8**
- **Objectif / cas d'usage :** jazz, classique, musique de chambre, BO instrumentales.
- **Traitement :** `CUSTOM_EQ` (−1,5 dB 250 Hz ; +1,5 dB 2 kHz ; +1,5 dB 4 kHz ; +1 dB 8 kHz) +
  `STEREO_WIDENING` 45 % (×1,4 ; graves mono < 140 Hz ; protection mono) + `COMPRESSOR` 30 %
  (1,8:1 ; seuil −18 dB ; attaque lente 30 ms ; release 250 ms ; knee 8 dB ; makeup 0 dB).
  **Spatial :** image élargie, graves mono, centre inchangé. **Dynamique :** compression
  transparente à attaque lente (transitoires préservés). **Voix :** aucun traitement vocal
  spécifique. **Limites :** pas de séparation de sources réelle ; sur un titre vocal, aucun
  traitement voix n'est appliqué. Différent de MUSIC (coupe 250 Hz + compression, pas de
  loudness ni de crossfeed).
- **Tests :** `newMusicModesProduceDistinctMeasuredOutputs` (coupe 250 Hz mesurée < −0,4 dB ;
  écart vs MUSIC > 0,02), `phaseLatencyAndMonoCentreArePreserved` (graves mono > 0,98),
  `newModesSupport44100Hz`.

### 18. Bass Enhancement (`BASS`)
- **Objectif / cas d'usage :** petits haut-parleurs, musique manquant de basses.
- **Traitement :** `BASS_ENHANCE` (boost 5,5 dB, max +9 dB ; harmoniques 0,35 filtrées > 75 Hz).
  **Dynamique :** limiteur maître 0,97. **Voix :** aucun effet > 120 Hz. **Limites :** ne crée
  pas de sous-grave absent ; peut charger les petits HP.
- **Tests :** `frequencyResponseAndGainOfKeyModes` (80 Hz > médium + 2 dB).

## E. Adaptive (19–21)

### 19. Headphone Adapt (`HEADPHONE_ADAPT`)
- **Objectif / cas d'usage :** bascule casque/haut-parleur selon la sortie détectée.
- **Traitement :** `BINAURAL` 60 % (HRTF 0,85 ; width 0,7) + `CROSSFEED` 45 % + `STEREO_WIDENING`
  30 % + `COMPRESSOR` 25 % (2:1) ; sur haut-parleur : BINAURAL remplacé par `SPATIAL_3D` 50 %,
  crossfeed réduit à 5 %, widening ×1,35, + `BASS_ENHANCE` 35 % (3 dB).
  **Voix :** non isolée ; crossfeed retiré sur haut-parleur. **Limites :** ne connaît pas la
  réponse fréquentielle exacte du casque sans profil fiable ; aucune mesure automatique de casque.
- **Tests :** `V074RegressionTest` (routage casque/haut-parleur), `ModeDistinctnessTest`.

### 20. Adaptive Audio (`ADAPTIVE`)
- **Objectif / cas d'usage :** sources aux niveaux très variables.
- **Traitement :** `ADAPTIVE` (amount 0,6 ; maxBoost 5 dB) + `SPATIAL_3D` 35 %. **Dynamique :**
  renfort jusqu'à +5 dB sur passages faibles, retour à 0 dB sur passages forts (enveloppe 25 ms) ;
  limiteur 0,97. **Voix :** non isolée. **Limites :** indépendant de la compréhension musicale de
  SMART ; ne remplace pas SMART.
- **Tests :** `ModeDistinctnessTest`, `AutomationPersistenceTest`.

### 21. Custom (`CUSTOM`)
- **Objectif / cas d'usage :** construire une configuration sur mesure (éditeur MIX/Studio/profils).
- **Traitement :** les couches du profil utilisateur, dans l'ordre du graphe
  (tonal → spatial → espace → stéréo → dynamique → limiteur). **Voix / dynamique :** dépendent
  des couches ; le détecteur de conflits signale les risques sans bloquer ; limiteur global 0,97
  toujours actif. **Limites :** aucune couche par défaut.
- **Tests :** `ProfilesTest`, `ModeCatalogTest`, `V080ModeCatalogueTest`.

## F. Protection (22)

### 22. Peak Guard (`LIMITER`) — indépendant des effets créatifs
- **Objectif / cas d'usage :** protection des crêtes avant enregistrement, diffusion ou écoute forte.
- **Traitement :** couche `LIMITER` seule (plafond 0,89 réglable jusqu'à 0,98 ; release 120 ms ;
  préécoute 64 échantillons ; écrêtage de sécurité au plafond). **Spatial :** aucun.
  **Dynamique :** limitateur transparent sous le seuil. **Voix :** transparente sous le seuil ;
  aucun traitement tonal. **Limites :** ne restaure pas un signal déjà écrêté à la source.
- **Tests :** `V080DspSignalTest.peakGuardProtectsWithoutColouringQuietMaterial` (crête réduite
  à ≤ 0,92 ; gain < 0,5 dB sur signal calme ; canaux corrélés > 0,999) ; `allModesStayFiniteAndBoundedOnHotSignal`.

## Compléments Music / Protection (hors 24, conservés)
- **Graphic EQ (`EQUALIZER`)** : `CUSTOM_EQ` 10 bandes sur mesure.
- **Adaptive Bass (`ADAPTIVE_BASS`)** : `ADAPTIVE_BASS` (maxBoost 6 dB, target 0,35, lent 0,4–0,8 s).
- **Treble / Detail (`TREBLE`)** : `TREBLE_DETAIL` (air 3,5 ; presence 2).
- **Dialogue / Podcast (`DIALOGUE`)** : `DIALOGUE` 0,7 + `COMPRESSOR` 55 % (2,5:1 ; −22 dB) +
  `SPATIAL_3D` 22 % (centre).
- **Crossfeed (`CROSSFEED`)** : `CROSSFEED` niveau 0,55 (retard 320 µs, coupe-bas 700 Hz).
- **Stereo Widening (`WIDENING`)** : `STEREO_WIDENING` (×1,6 ; graves mono 150 Hz ; protection mono).
- **Compressor (`COMPRESSOR`)** : `COMPRESSOR` 4:1, seuil −20 dB, knee 6 dB, makeup +3 dB.
- **Loudness Balance (`LOUDNESS`)** : `LOUDNESS_BALANCE` (cible −19 dBFS, max +6 dB, gelé sous le silence).

## G. Intelligence (23–24)

### 23. SMART Balanced (`SmartPersonality.BALANCED`)
- **Objectif :** fidélité, naturel, capacité à ne rien faire.
- **Fonctionnement :** directeur discret ; profils statiques/peu mobiles ; intensité plafonnée à
  85 % ; profondeur ≤ 0,55, largeur ≤ 0,45, diffusion ≤ 0,32 ; **aucune réverbération
  d'ambiance** ; sous Voice Anchor, largeur ×0,35. Ne change rien si profil, contenu et section
  sont stables (`intervene=false`).
- **Cas d'usage :** écoute quotidienne, masters équilibrés, fond sonore.
- **Limites / tests :** estimations heuristiques sans ML ; `V080SmartDirectorTest`
  (`balancedAndImmersiveAreDistinctAndReproducible`, `directorKnowsHowToDoNothingOnAStableSignal`).

### 24. SMART Immersive (`SmartPersonality.IMMERSIVE`)
- **Objectif :** spectacle maîtrisé, ampleur, mise en valeur des moments musicaux.
- **Fonctionnement :** mêmes mesures ; profils 360/8D/4D selon énergie et section ; profondeur
  ≤ 0,85, largeur ≤ 0,75, diffusion ≤ 0,65 ; intensité jusqu'à 95 % en montée/climax ; couche
  `smart_ambience` (REVERB courte, mix ≤ 8 %) dosée par la diffusion ; transitions conseillées
  650 ms ; sous Voice Anchor, largeur ×0,35 et ambiance ×0,4 ; 0 % sous clipping/silence.
- **Cas d'usage :** casque, musiques immersives, films, jeux.
- **Limites / tests :** ne doit pas devenir une démonstration d'effets ; hystérésis 1,5 s / durée
  minimale 6 s / anti-oscillation ; `V080SmartDirectorTest`
  (`directorsStaysCalmOnContrastingSectionsAndHandlesClipping`), `V080DspSignalTest.smartPlanAmbienceLayerIsOptionalAndBounded`.

## Protections transverses (tous les modes sauf Stereo Reference)
- Limiteur maître de sécurité (plafond 0,97 ; 0,85 pour Night ; préécoute 64 échantillons).
- Fondu sans clic au changement de plan (4 ms) et lissage des paramètres par blocs.
- Nettoyage NaN/Inf, sortie bornée à ±1,0 (vérifié sur les 32 modes dans
  `V080DspSignalTest.allModesStayFiniteAndBoundedOnHotSignal`).
