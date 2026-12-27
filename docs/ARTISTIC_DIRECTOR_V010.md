# Directeur artistique — évolutions v0.10.0-alpha01

**Date :** 27 décembre 2026 · **Base :** [ARTISTIC_DIRECTOR_V090.md](ARTISTIC_DIRECTOR_V090.md)
(v0.9 : niveaux A/B/C/D, 7 atmosphères, 9 couches, plafonds, Voice Anchor, lissage, hystérésis,
repli). **Fichiers :** `core/smart/ArtisticDirector.kt`, `SmartEngine.kt`, `ui/SmartScreen.kt`.
**Tests :** `V010ArtisticDirectorTest` (4 nouveaux), `V090ArtisticDirectorTest` (14, inchangés).

## 1. Ce qui change en v0.10

### 1.1 SMART Balanced : un objectif propre, pas un Immersive réduit

En v0.9, Balanced réutilisait les mêmes formules de cibles qu'Immersive avec un facteur global
× 0,42 (et un `buildLayers` distinct). La mission exige deux objectifs artistiques réellement
différents. En v0.10, **`ArtisticDirector.compose` calcule les cibles de Balanced par ses propres
formules** :

| Cible | Balanced (fidélité / naturel / discrétion) | Immersive (expression / espace / évolution) |
|---|---|---|
| Profondeur | `0,06 + 0,14·dynamique + 0,10·calme + 0,05·montée − 0,06·énergie` | formule complète, + anticipation |
| Largeur | `0,05 + 0,08·side + 0,05·dynamique − 0,06·basses` | formule complète, + anticipation |
| Enveloppement | `0,04 + 0,09·dynamique + 0,05·calme + 0,04·tension` | formule complète, + anticipation |
| Ambiance | `0,06 + 0,12·calme + 0,10·dynamique + 0,05·calme(atm.) − 0,04·énergie` | formule complète |
| Relief / air / chaleur | **0** (aucune coloration, aucun élargissement) | selon contexte, sous plafonds |
| Mouvement | **0 Hz** | ≤ 0,18 mix, ≤ 0,10 Hz |
| Dynamique | préservée (`rawDyn`, identique) | préservée |
| Proximité | `0,10 + 0,28·voix + 0,10·calme − 0,08·énergie` (voix rapprochée) | formule complète |

Conséquence testée : sur un même passage, Immersive a `relief > 0`, `air > 0`, `mouvement > 0`,
tandis que Balanced a `relief = air = chaleur = mouvement = 0` avec `dynamique` identique et un
espace réduit. **Ce n'est pas un scalaire commun** : certains paramètres sont nuls, d'autres non.
`buildLayers(BALANCED)` reste limité à `SPATIAL_3D` (≤ 0,12) et `REVERB` (≤ 0,03), jamais de
mouvement, crossfeed, clarté vocale ou shaping.

### 1.2 Anticipation des montées (Immersive)

Nouveau champ `ArtisticIntent.anticipation` (0..1) :

```
anticipation = clamp01(0,55·max(tendance, 0) + 0,35·nouveauté + 0,10·tension)
             × (1,0 en BUILD/CLIMAX ; 0,6 en couplet/refrain ; 0,35 ailleurs)
             × (0,5 sous Voice Anchor)
             0 en silence ou clipping
```

Quand elle est active, elle ajoute une ouverture **progressive et bornée** avant application des
facteurs de sécurité : `+0,10·anticipation` à la profondeur, `+0,05` à la largeur, `+0,08` à la
diffusion et à l'enveloppement ; le paramètre `depth` de `art_space` gagne `+0,08·anticipation`
(plafonné à 0,85). Les autres plafonds v0.9 sont inchangés (spatial ≤ 0,85, `IMMERSIVE` ≤ 0,32,
`REVERB` ≤ 0,10, mouvement ≤ 0,18 et ≤ 0,10 Hz, voix ≤ 2,4 dB, air/chaleur ≤ 3 dB).

L'anticipation est **lissée** dans `ArtisticState.step` à la même vitesse que les autres cibles
(0,12/s en Immersive × 0,45–0,65 selon le paramètre), **mise à 0** au silence/clipping, **réduite**
sous Voice Anchor, **conservée** par `hold()` sur analyse invalide et remise à 0 par `reset()`.
Balanced ne l'utilise pas pour ouvrir l'espace (ses couches restent dans ses bornes propres).

### 1.3 Continuité et protection (inchangées, revalidées)

Lissage par paramètre, hystérésis par couche, limitation de vitesse, repli sur la configuration
précédente si l'analyse est invalide, non-intervention (`actif = false` → décroissance douce
0,985), silence → retour au neutre, clipping → cibles × 0,30/0,35 et mouvement nul. Les tests v0.9
de lissage, d'hystérésis, de repli, d'audit DSP et de commutation de plans restent verts.

## 2. Interface

- Carte « Direction artistique » : ligne « Anticipation de la montée », texte Balanced corrigé
  (objectif propre de fidélité), mention IA explicite (aucun modèle ML embarqué).
- Aucune nouvelle animation, aucun jargon DSP supplémentaire.

## 3. Tests (`V010ArtisticDirectorTest`, 4)

1. `balancedPursuesItsOwnFidelityObjectiveNotAScaledImmersive` : objectif propre (relief/air/
   chaleur/mouvement nuls, dynamique identique, espace < 60 % d'Immersive, couches limitées,
   voix rapprochée sous Voice Anchor).
2. `anticipationOpensSpaceOnRisingBuildsAndIsBounded` : montée → anticipation > 0,5 et profondeur/
   largeur/diffusion/enveloppement supérieurs à un passage plat ; plafonds respectés ; Voice Anchor
   réduit, clipping/silence annulent ; mouvement nul sous Voice Anchor.
3. `anticipationSmoothingIsRateLimitedHeldAndReset` : montée progressive sans saut, `hold()`
   conserve la valeur, non-intervention ne fait que décroître, `reset()` remet à 0.
4. `asyncModelHypothesesAreBoundedLabelledAndHonest` : hypothèses asynchrones filtrées, fusion
   bornée (somme 1, max ≤ 0,78), libellé honnête, `aiAvailable` vrai seulement avec un résultat réel.

## 4. Limites

Comme en v0.9 : **aucune écoute réelle** n'a été faite, ni sur Pixel 6a. La pertinence artistique
de l'anticipation et la différence perçue Balanced/Immersive restent à valider avec
[LISTENING_PROTOCOL_V010.md](LISTENING_PROTOCOL_V010.md). Les tests JVM valident les bornes et la
continuité numérique, pas le plaisir d'écoute.
