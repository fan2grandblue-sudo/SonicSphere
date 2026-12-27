# Sonic Sphere v0.7.1-alpha01 — Validation de la spatialisation

Date: 26/12/2026. Tests : `app/src/test/java/com/sonicsphere/core/engine/SpatialValidationTest.kt`
(6 tests, JVM, 48 kHz, `EngineCore` seul). Les modes 3D/4D/8D/16D/360 existants **n'ont pas été
reconstruits** ni modifiés : ce document mesure ce qu'ils font réellement.

## 1. Ce que sont les modes (rappel honnête)

Tous les modes produisent une **sortie stéréo binaurale** (2 canaux), pas un rendu multi-enceintes
ou objet. Les noms sont des étiquettes de configurations algorithmiques :

| Mode | Comportement mesuré / décrit | Mouvement | Profondeur |
|---|---|---|---|
| 3D | élargissement stéréo, ombrage type HRTF simplifies, centre stable | non | légère (filtres, pas de réverbération active) |
| 4D | panoramique lent + mouvement de profondeur, réverbération | oui, lent | moyenne (réverbération/Haas) |
| 8D | orbite autour de la tête (panoramique tournant + réverbération) | oui, marqué | forte |
| 16D | plusieurs couches spatiales simultanées (blend de SpatialUnits) | faible/moyen | multicouche |
| 360 | immersion « enveloppante » (Ambisonics simplifié + lift + réflexions) | non (centre stable) | enveloppante |

« 16D » ne signifie **pas** 16 haut-parleurs ni 16 sources discrètes : c'est un empilement de
couches de spatialisation binaurale. « 360 » n'est pas un format Atmos : c'est un rendu stéréo
enveloppant. Aucune revendication au-delà de ce qui est mesuré ci-dessous.

## 2. Différences entre modes sur le même signal

Signal stéréo de 2 s (deux tons + largeur), écart absolu moyen des sorties (échelle 0–1) :

| Paire | Écart moyen | Paire | Écart moyen |
|---|---|---|---|
| 3D vs 4D | 0,0478 | 4D vs 8D | 0,0226 |
| 3D vs 8D | 0,0641 | 4D vs 16D | 0,0214 |
| 3D vs 16D | 0,0425 | 4D vs 360 | 0,1186 |
| 3D vs 360 | 0,0995 | 8D vs 16D | 0,0337 |
| — | — | 8D vs 360 | 0,1261 |
| — | — | 16D vs 360 | 0,1194 |

Toutes les paires diffèrent de façon mesurable (écart ≥ 0,021) ; 360 se distingue le plus
(0,099–0,126), 4D/8D/16D sont plus proches entre eux mais non identiques. Les tests existants
`ModeDistinctnessTest` restent verts.

## 3. Tableau comparatif (entrée stéréo : RMS 0,1797, side/mid 0,876, balance 0,486)

`balance` = part d'énergie gauche / (gauche + droite), 0,5 = centré. `side/mid` = énergie
latérale / énergie centrale (largeur). `corr mono` = corrélation de la sortie mono additionnée
avec l'entrée mono.

| Mode | Gain | Peak | side/mid stéréo | balance moyenne | variance balance | plage balance | corr mono | side/mid mono |
|---|---|---|---|---|---|---|---|---|
| 3D | −4,50 dB | 0,283 | 0,494 | 0,488 | ~0 | 0,000 | 1,000 | 0,000 |
| 4D | −7,24 dB | 0,306 | 0,753 | 0,752 | 0,00328 | 0,180 | 0,987 | 0,719 |
| 8D | −8,45 dB | 0,361 | 1,021 | 0,914 | 0,00011 | 0,044 | 0,994 | 1,118 |
| 16D | −8,40 dB | 0,255 | 0,423 | 0,618 | 0,00094 | 0,100 | 0,998 | 0,219 |
| 360 | −0,82 dB | 0,441 | 1,548 | 0,520 | ~0 | 0,006 | 1,000 | 0,278 |

Lecture :

- **Largeur** : 3D et 16D resserrent la latéralité (side/mid < entrée), 360 l'augmente fortement
  (0,494 → 1,548), 4D et 8D la déploient. Aucun mode ne sature (peak ≤ 0,44 sur ce signal).
- **Mouvement** : 4D (variance 3,3·10⁻³, plage 0,180) et 16D (9,4·10⁻⁴, plage 0,100) font varier
  la balance ; 8D a une variance faible sur ce signal large bande (0,00011) mais une position
  moyenne décalée (0,914) et une corrélation mono dégradée ; 3D et 360 gardent un centre fixe
  (plage ≤ 0,006).
- **Niveau** : 4D/8D/16D atténuent de 7–8,5 dB sur ce contenu (ombrage, crossfeed, mélange) ;
  360 reste proche de l'entrée (−0,82 dB). Ce n'est pas une normalisation automatique.
- **Séparation** : aucune valeur de séparation ne descend sous zéro ; les modes restent des
  effets binauriaux et non des canaux discrets.

## 4. Stabilité et crêtes (signal musical synthétique, 2 s)

| Mode | Stéréo : peak / RMS / gain | Mono : peak / RMS / gain |
|---|---|---|
| 3D | 0,278 / 0,107 / −4,50 dB | 0,283 / 0,199 / −3,05 dB |
| 4D | 0,297 / 0,074 / −7,68 dB | 0,306 / 0,148 / −5,60 dB |
| 8D | 0,318 / 0,061 / −9,37 dB | 0,361 / 0,125 / −7,10 dB |
| 16D | 0,225 / 0,068 / −8,42 dB | 0,255 / 0,140 / −6,09 dB |
| 360 | 0,441 / 0,163 / −0,85 dB | 0,349 / 0,191 / −3,41 dB |

Aucun dépassement, aucun NaN/Inf, aucun mode ne s'approche du plafond 0,97 sur ce contenu.

## 5. Transitions de mode

Basculement successif 3D → 4D → 8D → 16D → 360 pendant un signal continu (fondu de plan 4 ms /
64 échantillons / 4 ms, voir `DSP_VALIDATION_V071.md` §1) :

- saut maximal dans les zones de basculement : **0,0219** (sur un peak de sortie 0,318), soit
  environ 7 % de la crête — pas de discontinuité audible attendue, pas de clic numérique ;
- hors zones de basculement, le saut max (0,100) correspond au début/fin du signal de test ;
- le signal reste borné (peak 0,318) et centré.

## 6. Centre et compatibilité mono

- **Centre** : 3D moyenne 0,488 (référence 0,486, écart 0,003, variance nulle) ; 360 moyenne
  0,520 (écart 0,035, variance nulle). Le centre est stable en 3D et 360 ; 4D/8D/16D déplacent
  volontairement le centre (mouvement).
- **Mono** : corrélation avec l'entrée mono ≥ 0,987 pour tous les modes ; 3D et 360 ≈ 1,000.
  Limite déjà relevée en 8D : sur un contenu riche en basses, la sommation mono perd ≈ 11 dB de
  grave et la corrélation L/R large bande devient négative (voir `DSP_VALIDATION_V071.md` §7) ;
  4D perd ≈ 7 dB. 3D, 16D et 360 restent compatibles mono.

## 7. Limites par mode

| Mode | Limites |
|---|---|
| 3D | pas de mouvement ; gain négatif (~−4 dB) sur contenu large ; profondeur limitée |
| 4D | atténuation ~−7 à −10 dB ; balance qui dérive (mouvement lent) ; mono −6,9 dB sur basses |
| 8D | atténuation ~−8 à −12 dB ; grave non centré, sommation mono −11 dB et corrélation négative sur basses ; variance de balance faible sur bruit large bande |
| 16D | le plus coûteux (≈ 1,5× le 3D en CPU JVM) ; atténuation ~−8,4 dB ; movement modéré ; pas 16 canaux réels |
| 360 | niveau plus élevé (+2,9 dB sur bruit blanc, −0,8 dB sur signal musical) ; traîne de réverbération/halo (≤ 0,008 à 0,9 s) ; côté « large » peut sembler artificiel sur enceinte |

Recommandation d'usage (sans écoute réelle) : casque pour 4D/8D/16D, 3D/360 pour un rendu plus
sage, 360 pour un rendu large ; ne pas promettre un rendu « 16 enceintes » ni « Atmos ».

## 8. HRTF — étude des bibliothèques open source et décision

Le moteur actuel utilise une **HRTF analytique simplifiée** (filtres d'ombrage, ITD/ILD, délais
de Haas, réverbérations), sans jeu de données HRTF mesuré. Aucune écoute réelle n'étant possible
dans cette session, l'intégration d'une bibliothèque HRTF n'a pas été faite. Étude :

| Candidat | Licence (vérifiée) | Android | Maintenance | Évaluation |
|---|---|---|---|---|
| **Steam Audio** (Valve) | Apache-2.0 | oui (armv7/arm64/x86/x64), SDK C++ avec HRTF + import SOFA | active (v4.8.1, 2026) | meilleur candidat pour un backend HRTF/SOFA ; mais SDK natif complet (plusieurs Mo par ABI), moteur objet/ambisonique surdimensionné pour un lecteur stéréo, et bénéfice non démontrable sans écoute |
| **libmysofa** (Symonics/hoene) | BSD-3-Clause (LICENSE du dépôt) | C, compilation NDK à faire | active (r552, 2026) | simple lecteur de fichiers SOFA ; ne fournit ni jeu de données ni moteur de rendu ; il faudrait écrire la convolution HRTF |
| **libspatialaudio** (VideoLAN) | LGPL-2.1+ ou licence commerciale | C++, NDK | active | rendu Ambisonics/binaural avec HRTF MIT ou SOFA ; LGPL impose des obligations (bibliothèque dynamique, code source, réédition) ; plus lourd |
| **Resonance Audio** (Google) | Apache-2.0 | via Google VR SDK (obsolète) | archivé/inactif (~2018) | écarter : non maintenu, intégration Android obsolète |

**Décision v0.7.1** : aucune nouvelle dépendance HRTF. Raisons : (1) pas de bénéfice mesurable
sans validation à l'écoute ni appareil ; (2) ajout de bibliothèques natives (ABI multiples,
taille APK, obligations de licence) pour un rendu stéréo grand public ; (3) règle du projet :
pas de dépendance sans bénéfice démontrable. Piste pour une version ultérieure : backend
optionnel Steam Audio (Apache-2.0) derrière l'interface `SpatialUnit`, avec un jeu de données
HRTF compatible et des tests d'écoute comparatifs avant adoption.

## 9. Réserves

Mesures JVM uniquement, sans écoute réelle ni appareil physique. Les notions de « profondeur »
et de « perception » sont déduites des métriques (balance, side/mid, corrélation, réverbération
résiduelle) et non d'un test d'écoute.
