# SMART Immersive et SMART Balanced — Sonic Sphere v0.9.0-alpha01

**Date :** 27 décembre 2026 · Voir aussi [ARTISTIC_DIRECTOR_V090.md](ARTISTIC_DIRECTOR_V090.md)

## 1. Ce qui change par rapport à v0.8

En v0.8, SMART Immersive pilotait surtout un changement de profil spatial (3D/4D/8D/360 selon la
section) avec une couche d'ambiance ≤ 8 %. En v0.9, **SMART Immersive devient un directeur
artistique continu** : `ArtisticDirector` analyse l'atmosphère probable du morceau et construit
lui-même une **combinaison de couches DSP** adaptée au contexte, dont l'intensité évolue
lentement. Les presets et les profils statiques ne sont plus le mécanisme de décision en
Immersive. Les presets spatiaux restent disponibles et inchangés dans le catalogue.

## 2. Deux personnalités clairement distinctes

| | SMART Balanced | SMART Immersive |
|---|---|---|
| Philosophie | Fidélité, naturalité, discrétion, cohérence | Immersion enveloppante, expression accompagnée |
| Source du plan | `AutomationStack.smartPlan` v0.8 conservé | `AutomationStack.artisticPlan` (nouvelles couches) |
| Intervention du directeur | possible mais très atténuée (× 0,42) | complète, sous plafonds |
| Mouvement spatial | **aucun** (mouvement forcé à 0) | orbital lent possible (≤ 0,18, ≤ 0,10 Hz) |
| Réverbération | ≤ 0,03, seulement si pertinent | ≤ 0,10, supprimée sous Voice Anchor / silence / clipping |
| Spatial 3D | ≤ 0,12 | ≤ 0,46 (total spatial ≤ 0,85) |
| Enveloppement | aucun | ≤ 0,32 |
| Changements | lents (0,05/s), discrets | lents (0,12/s), jamais brusques |
| Silence / incertitude | ne rien faire | ne rien faire |

Les tests `balancedIsSubtleFaithfulAndClearlyDistinctFromImmersive` et
`directorCanDeliberatelyDoNothing` vérifient cette distinction et le droit de ne rien faire.

## 3. Ce que fait SMART Immersive à chaque cycle

1. **Analyse (niveau A, réutilisée)** : mesures `SmartMetrics` + mémoire (`MusicMemory`) : énergie,
   dynamique, basses, percussivité, tempo, brillance, largeur, voix, tension, nouveauté.
2. **Compréhension (niveau B)** : sept atmosphères probabilistes (Contemplative, Aérienne, Intense,
   Intime, Ludique / dansante, Ample / expansive, Chaleureuse), avec confiance et incertitude.
   Aucun modèle ML : c'est une estimation DSP, affichée comme hypothèse.
3. **Intention (niveau C)** : si la confiance est suffisante, si le SMART Director juge une
   intervention utile et si le signal n'est ni silencieux ni écrêté, `ArtisticDirector.compose`
   produit des cibles : profondeur, largeur, proximité, diffusion, ambiance, enveloppement,
   relief, air, chaleur, dynamique, mouvement.
4. **Couches DSP (`buildLayers`)** :

| Couche | Type | Effet recherché | Plafond |
|---|---|---|---|
| `art_space` | `SPATIAL_3D` | profondeur / placement | mix ≤ 0,46 |
| `art_envelop` | `IMMERSIVE` | enveloppement | mix ≤ 0,32 |
| `art_ambience` | `REVERB` | diffusion aérienne douce | mix ≤ 0,10 |
| `art_relief` | `HAAS_SPACE` | relief doux sans agressivité | borné par la cible |
| `art_motion` | `ORBIT_4D` | flottement / mouvement lent | mix ≤ 0,18, ≤ 0,10 Hz |
| `art_proximity` | `CROSSFEED` | passage intime plus proche | mix ≤ 0,46 (total spatial ≤ 0,85) |
| `art_voice` | `VOCAL_CLARITY` | intelligibilité | ≤ 2,4 dB |
| `art_air` | `TREBLE_DETAIL` | ouverture / flottement | ≤ 3 dB |
| `art_warmth` | `BASS_ENHANCE` | profondeur contemplative | ≤ 3 dB, `lowRatio < 0,32` |

   Aucun compresseur, aucun loudness, aucune normalisation, aucun élargissement stéréo
   (`STEREO_WIDENING`), aucun `ORBIT_8D`/`LAYER_16D` n'est ajouté par le directeur. Les couches
   rapides Bass/Clarity/Space de l'utilisateur restent respectées par `artisticPlan`.
5. **Exécution (niveau D)** : `ArtisticState.step` lisse les cibles (0,12/s, `dt ≤ 0,25 s`), applique
   une zone morte et une hystérésis par couche, et transmet le plan au moteur existant
   (`EngineCore`) sans jamais bloquer le thread audio.

## 4. Savoir ne rien faire

Le directeur n'intervient pas, et l'explique, dans les cas suivants :

- **incertitude** : confiance < 0,30 → « compréhension trop incertaine : le directeur ne modifie rien » ;
- **aucune nouvelle intervention justifiée** (section stable, peu de nouveauté, ou décision du SMART
  Director `intervene = false`) → « intention maintenue » : les cibles précédentes sont conservées
  à 98,5 % et ne poursuivent pas les nouvelles cibles ;
- **silence** : cibles relâchées à 0 ;
- **clipping** : cibles × 0,35, mouvement 0, intervention suspendue ;
- **voix** (`voiceAnchor`) : largeur, ambience, enveloppement et mouvement réduits, proximité
  augmentée, présence vocale limitée à 2,4 dB ;
- **analyse invalide** : configuration précédente conservée (`held = true`).

## 5. Exemples d'intention (illustratifs, non validés à l'écoute)

| Atmosphère probable | Intention typique |
|---|---|
| Contemplative | profondeur, réverbération douce, enveloppement modéré, air |
| Aérienne | air, diffusion, mouvement lent (≤ 0,10 Hz), relief léger |
| Intense | largeur, relief, dynamique, sans excès ni agression |
| Intime | proximité, réduction de la largeur, de l'ambiance et de l'enveloppement |
| Ample / expansive | profondeur, largeur, enveloppement progressif |
| Chaleureuse | warmth, moins d'air |
| Ludique / dansante | mouvement et relief modérés |

## 6. Sécurité, stabilité, transitions

- Lissage 0,12/s en Immersive, 0,05/s en Balanced ; jamais de saut de cible.
- Hystérésis par couche ; zone morte 0,003.
- Vitesse de mouvement plafonnée à 0,10 Hz ; mouvement gelé sur pause/silence (`freezeMotion`).
- Analyse invalide → maintien de la configuration précédente ; retour automatique à un comportement
  sûr en cas de NaN/entrées dégénérées.
- Clipping → intervention réduite, jamais aggravée.
- Audit JVM : crêtes sous le limiteur (≤ 0,9702), deux canaux audibles, pas de perte de canal,
  pas de centre qui disparaît, niveau de sortie borné (0,35× à 2,2× l'entrée), commutation de
  plans sans discontinuité (delta max < 1,2, RMS de bloc jamais effondré).
- `bypass` (A/B) et `masterIntensity` respectés dans `artisticPlan`.

## 7. Interface

- **Modes** : #23 SMART Balanced / #24 SMART Immersive inchangés dans le catalogue.
- **SMART** : carte « Direction artistique » (hypothèses, confiance, incertitude, intervention ou
  veille, cibles, couches, mention « IA : aucun modèle embarqué »).
- **Plasma / bridge** : champs `smartAtmosphere`, `smartAtmosphereConfidence`, `smartUncertainty`,
  `smartArtisticActive`, `smartArtisticHeld`, `smartArtisticLayers`, `smartArtisticReason`,
  `smartAiAvailable`, `smartEstimator`.
- **Overlay et Display** : inchangés (pas de régression ajoutée).

## 8. Limites et non-vérifié

- **Aucune écoute réelle** : ni le rendu WebView, ni l'overlay, ni l'effet perçu n'ont été validés
  sur appareil. Les tests JVM prouvent la sécurité numérique et la cohérence, pas le plaisir
  d'écoute.
- Les atmosphères sont des hypothèses heuristiques (pas de ML) ; leur pertinence musicale reste à
  évaluer avec [LISTENING_PROTOCOL_V090.md](LISTENING_PROTOCOL_V090.md).
- Les seuils (confiance 0,30, pentes, plafonds) sont réglés par conception et tests synthétiques ;
  ils pourront être ajustés après écoute comparative.
- Le son source capturé continue d'être joué par l'application source : la copie traitée s'ajoute.
